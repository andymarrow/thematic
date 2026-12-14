package app.thematic.system

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import app.thematic.core.Diag
import app.thematic.core.Store

/**
 * The main host. Accessibility lets the characters:
 *  - draw *above* the status bar (TYPE_ACCESSIBILITY_OVERLAY),
 *  - read where the battery / clock / signal / app icons actually are,
 *  - know which app is open, when notifications land, when you type or scroll.
 */
class ThematicAccessibilityService : AccessibilityService() {

    private var stage: Stage? = null
    private var scanner: AnchorScanner? = null
    private val main = Handler(Looper.getMainLooper())
    private var lastScan = 0L
    private var scanQueued = false
    private var homePkgs: Set<String> = emptySet()
    private var lastHomeScroll = 0L
    /** How many times the screen has been read (tests check none happen while Floofs is open). */
    var scans = 0
        private set
    // a real debounce: read the home screen once the page has stopped moving
    private val settleScan = Runnable { scan() }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Store.init(this)
        instance = this
        // remember it was on: if a later launch finds it off, the phone switched it off (and we can say how to stop that)
        if (!Store.settings.value.a11yWanted) Store.update { it.copy(a11yWanted = true) }
        KeepOn.applyRecents(this)
        // the accessibility host wins over the fallback overlay service
        stopService(Intent(this, OverlayService::class.java))
        // connected again without being torn down first: never run two stages (two loops, doubled characters)
        stage?.stop(); stage = null
        main.removeCallbacksAndMessages(null)
        val s = Stage(this, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, this)
        stage = s
        scanner = AnchorScanner(s.apps)
        homePkgs = s.apps.homePackages
        s.requestScan = { scheduleScan(0) }
        s.onNeeds = ::listenFor
        s.start()
        Store.overlayMode.value = "accessibility"
        scheduleScan(300)
    }

    // a crash in here would take the whole service down, and some phones then switch it off for good
    override fun onAccessibilityEvent(e: AccessibilityEvent?) { Diag.guard("event") { handle(e) } }

    private fun handle(e: AccessibilityEvent?) {
        e ?: return
        val s = stage ?: return
        // While Floofs itself is open the squad is hidden, so there's nothing to look at: reading the screen
        // here would only hold up the app's own drawing (this runs on the same thread). Leaving the app
        // asks for a fresh look straight away (see Stage). Which app comes up next still counts: leaving
        // Floofs for another app announces that app a moment before Floofs is gone.
        if (Store.appInFront.value && e.eventType != AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED &&
            e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        // window add/remove events usually carry no package: the shade opening is one of them
        if (e.eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED && e.packageName == null) { scheduleScan(40); return }
        val pkg = e.packageName?.toString() ?: return
        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                // only a real activity coming to the front is "an app opened": toasts, popups,
                // floating windows and our own overlay windows fire this event too
                if (pkg != "com.android.systemui" && pkg != packageName &&
                    (pkg in homePkgs || s.apps.isActivity(pkg, e.className?.toString()))) s.onForeground(pkg)
                scheduleScan(if (pkg == "com.android.systemui") 0 else 120)
            }
            // the shade being pulled down shows up as SystemUI windows changing: look right away
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> scheduleScan(if (pkg == "com.android.systemui") 0 else 150)
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // the status bar ticks every second; only re-read it now and then
                val now = SystemClock.uptimeMillis()
                if (pkg == "com.android.systemui" && now - lastScan > 2500) scheduleScan(400)
                else if (pkg in homePkgs && now - lastScan > 700) scheduleScan(350)
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                if (pkg in homePkgs) {
                    lastHomeScroll = SystemClock.uptimeMillis()
                    main.removeCallbacks(settleScan)
                    main.postDelayed(settleScan, 450)
                }
                else s.onScroll(pkg, (e.scrollDeltaY.takeIf { it != 0 } ?: 1).toFloat())
            }
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED -> {
                val n = e.parcelableData as? Notification
                if (n != null) {
                    val ongoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0 ||
                        n.category == Notification.CATEGORY_PROGRESS || n.category == Notification.CATEGORY_TRANSPORT
                    s.onNotification(pkg, ongoing)
                } else s.onNotification(pkg, false)
            }
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> s.onTyping()
            AccessibilityEvent.TYPE_VIEW_CLICKED -> if (pkg in homePkgs) {
                val label = e.text?.firstOrNull()?.toString() ?: e.contentDescription?.toString()
                s.onAppTapped(label)
            }
        }
    }

    private var listening = -1

    /**
     * Only ask Android for what's needed right now. Every app on the phone sends its screen changes,
     * scrolls, typing and taps to any service that asks for them, on every change, which costs the whole
     * phone battery. They're only worth it on the home screen, or in apps where someone stays out
     * ([app.thematic.engine.InApps]; the scrolling nudge is only seen there too); which app is in front,
     * windows and notifications are always wanted.
     */
    private fun listenFor(home: Boolean, outInApps: Boolean, typing: Boolean, own: Boolean) {
        var m = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or AccessibilityEvent.TYPE_WINDOWS_CHANGED or
            AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
        if (!own && (home || outInApps)) m = m or AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED or AccessibilityEvent.TYPE_VIEW_SCROLLED
        if (!own && home) m = m or AccessibilityEvent.TYPE_VIEW_CLICKED
        if (!own && !home && typing) m = m or AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED
        if (m == listening) return
        listening = m
        try {
            val info = serviceInfo ?: return
            info.eventTypes = m
            serviceInfo = info
            Diag.log("listening for ${Integer.toBinaryString(m)}")
        } catch (t: Throwable) { Diag.caught("listen", t) }
    }

    private fun scheduleScan(delay: Long) {
        if (scanQueued || Store.appInFront.value) return
        scanQueued = true
        val since = SystemClock.uptimeMillis() - lastScan
        val wait = maxOf(delay, (if (delay == 0L) 160L else 280L) - since).coerceAtLeast(0L)
        main.postDelayed({ scanQueued = false; scan() }, wait)
    }

    private fun scan() {
        val s = stage ?: return
        val sc = scanner ?: return
        if (Store.appInFront.value) return
        if (SystemClock.uptimeMillis() - lastHomeScroll < 380) { scheduleScan(420); return }
        lastScan = SystemClock.uptimeMillis()
        scans++
        val w = s.world
        val res = try {
            sc.scan(this, w.width.toInt(), w.height.toInt(), s.profile.statusBarPx, w.dp)
        } catch (_: Throwable) { return }
        Diag.guard("scan") { s.onScan(res) }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        stage?.onConfigurationChanged()
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    private fun teardown() {
        stage?.stop(); stage = null
        main.removeCallbacksAndMessages(null)
        if (instance === this) instance = null
        if (Store.overlayMode.value == "accessibility") Store.overlayMode.value = null
    }

    companion object {
        @Volatile var instance: ThematicAccessibilityService? = null

        fun isEnabled(ctx: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val me = "${ctx.packageName}/${ThematicAccessibilityService::class.java.name}"
            val short = "${ctx.packageName}/.system.ThematicAccessibilityService"
            return enabled.split(':').any { it.equals(me, true) || it.equals(short, true) }
        }
    }
}
