package app.thematic.system

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.WindowManager
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.character.Spot
import app.thematic.core.DeviceProfile
import app.thematic.core.Care
import app.thematic.core.Diag
import app.thematic.core.InstalledApps
import app.thematic.core.Settings
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.PhoneEvent
import app.thematic.engine.World
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** The longest piece of calm time stepped at once (see the frame loop). */
private const val CALM_STEP = 1f / 30f

/**
 * Hosts the engine on top of the whole phone: a full-screen, touch-through
 * canvas plus one small touchable "pad" window under each character so you can
 * poke, drag and fling them without blocking the apps underneath.
 */
class Stage(
    private val ctx: Context,
    private val windowType: Int,
    private val a11y: AccessibilityService?,
) {
    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    val apps = InstalledApps.get(ctx)
    val profile = DeviceProfile.get(ctx)
    val world = World()
    val engine = Engine(world, apps)
    private val hub = EventHub(ctx, ::event, engine::setGravity, ::onScreen)
    private var settings = Store.settings.value

    private val view = StageView(ctx)
    private val pads = HashMap<String, Pad>()
    private var attached = false
    private var running = false
    private var screenOn = true
    private var lastFrame = 0L
    private var lastVsync = 0L
    private var vsyncNs = 16_666_667L
    private var longVsyncs = 0
    /** The next frame was asked for after a sleep (see [nextIn]). */
    private var asleep = false
    /** The next frame was asked for by the frame before it, for the very next refresh (so the gap between them is one refresh). */
    private var backToBack = false
    private var frameNo = 0L
    private var saveT = 0f
    private var careT = 0f

    // stage origin on screen (to map screen coordinates into the canvas)
    private var ox = 0
    private var oy = 0

    // what the scanner told us
    private var liveStatus: List<Anchor> = emptyList()
    private var statusSeen = false
    private var fullscreen = false
    private var ownApp = false
    private var locked = false
    private var shade = false
    /**
     * Backup host (no accessibility): Android only lets touches through a full-screen overlay that's at most
     * 80% opaque, which made everyone look see-through. So here each character is drawn in its own small
     * window at full opacity, and the full-screen layer only carries bubbles and sparkles.
     */
    private val solo = windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY && Build.VERSION.SDK_INT >= 31
    // characters wait for the first real look at the screen, then fade in once (no flicker)
    private var warm = a11y == null
    private var sbMissingSince = 0L
    private var emptyIconScans = 0
    private var drewEmpty = false
    /** The full-screen layer is taken off the screen while nobody's out (see the frame loop). */
    var layerOff = false
        private set
    // per-kind memory of the status bar: one odd read never moves or hides anyone
    private val statusMemo = LinkedHashMap<AnchorKind, Anchor>()
    private val statusPending = HashMap<AnchorKind, Anchor>()
    private val statusMiss = HashMap<AnchorKind, Int>()
    // home-screen icons that blinked out of a single read stay a little longer
    private val iconMiss = HashMap<String, Int>()
    private val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager

    /** Moves learned in the Mall, shown off now and then on the home screen. */
    private val showOff = app.thematic.mall.ShowOff(engine)

    init {
        val tf = ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)
        engine.setTypeface(tf)
        engine.choreo = app.thematic.mall.Choreo(engine)::pose
    }

    // ---------------------------------------------------------------- lifecycle

    fun start() {
        if (attached) return
        val lp = baseParams(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            // untrusted overlays must be ≤ 0.8 opaque for touches to pass through (Android 12+)
            if (windowType == WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY && Build.VERSION.SDK_INT >= 31) alpha = 0.8f
            title = "ThematicStage"
        }
        try { wm.addView(view, lp) } catch (t: Throwable) { return }
        attached = true
        world.knowsForeground = a11y != null
        world.onHomeScreen = true
        main.postDelayed({ if (!warm) { warm = true; updateHidden() } }, 1500)
        measureWorld()
        applySettings(Store.settings.value)
        scope.launch { Store.settings.collectLatest { applySettings(it) } }
        // our own app is in front: known from its lifecycle, never guessed from window events
        scope.launch {
            Store.appInFront.collect { front ->
                if (front != ownApp) {
                    ownApp = front; Diag.log("own app ${if (front) "opened" else "closed"}"); updateHidden()
                    // nothing was read while the app was open: look at the screen again now
                    if (!front) requestScan?.invoke()
                }
            }
        }
        engine.note = { Diag.log(it); Diag.count(it.substringBefore(' ')) }
        Care.init(ctx)
        engine.onCare = ::onCare
        engine.bondOf = { a, b -> bondStart(a, b).let { st -> Care.bond(a, b, st).value } }
        engine.onTogether = { a, b, kind, text, good ->
            Diag.log("together: $text")
            try { Care.together(a.member, b.member, kind, text, good, bondStart(a.id, b.id)) } catch (_: Throwable) {}
        }
        Diag.state = ::describe
        hub.start()
        restoreNeeds()
        Bridge.stage = this
        Store.serviceRunning.value = true
        // once a day while characters are out, the phone says so (net/Insights.kt)
        scope.launch {
            while (true) {
                if (Store.settings.value.live) runCatching { app.thematic.net.Insights.out() }
                kotlinx.coroutines.delay(3 * 3600_000L)
            }
        }
        resume()
    }

    fun stop() {
        if (!attached) return
        saveNeeds()
        pause()
        hub.stop()
        scope.cancel()
        pads.values.forEach { it.remove() }
        pads.clear()
        try { wm.removeView(view) } catch (_: Throwable) {}
        attached = false
        if (Bridge.stage === this) Bridge.stage = null
        Store.serviceRunning.value = false
    }

    private fun resume() {
        if (!attached) return
        if (running) { wake(); return }
        running = true
        lastFrame = 0L; lastVsync = 0L; backToBack = false
        readRefresh()
        nextIn(0L)
    }

    private fun pause() {
        running = false
        if (!manualFrames) Choreographer.getInstance().removeFrameCallback(frame)
    }

    /**
     * Asks for the next frame. Between frames the app sleeps: [delayMs] is how long nothing needs
     * doing (a calm squad needs 15 pictures a second, nobody out needs a look a few times a second),
     * so the phone isn't woken on every one of the screen's 60 or 120 refreshes just to skip them.
     */
    private fun nextIn(delayMs: Long) {
        if (manualFrames || !running) return
        val ch = Choreographer.getInstance()
        ch.removeFrameCallback(frame)
        if (delayMs <= 0L) { asleep = false; ch.postFrameCallback(frame) } else { asleep = true; ch.postFrameCallbackDelayed(frame, delayMs) }
    }

    /** Something happened: look again on the very next frame rather than at the end of a long sleep. */
    private fun wake() {
        if (asleep && running && !manualFrames) { nextIn(0L); backToBack = false }
    }

    /** Start from what the screen says its refresh rate is; frames that follow each other then fine-tune it. */
    private fun readRefresh() {
        val r = try {
            @Suppress("DEPRECATION") (if (Build.VERSION.SDK_INT >= 30) view.display else wm.defaultDisplay)?.refreshRate ?: 0f
        } catch (_: Throwable) { 0f }
        if (r in 20f..250f) vsyncNs = (1e9 / r).toLong()
    }

    /** Tests drive frames by hand instead of through Choreographer. */
    var manualFrames = false
    /** How many times a touch pad window has been moved (each move costs the system a window relayout). */
    var padMoves = 0L
    /** Overridable for tests (Robolectric has no launcher apps). */
    var isLaunchable: (String) -> Boolean = { apps.isLaunchable(it) }
    var isHome: (String) -> Boolean = { it in apps.homePackages }
    fun frameAt(nanos: Long) { if (running) frame.doFrame(nanos) }

    private fun onScreen(on: Boolean) {
        screenOn = on
        if (on) { refreshLock(); resume() } else {
            pause(); saveNeeds()
            if (settings.hideOnLockScreen) {
                // nobody is looking: hide instantly so they don't fade out on the lock screen
                locked = true; updateHidden(); engine.hideNow(); view.invalidate()
            }
        }
    }

    private fun refreshLock() {
        locked = km.isKeyguardLocked
        updateHidden()
    }

    // ---------------------------------------------------------------- settings

    private fun applySettings(s: Settings) {
        val squadChanged = s.squad != settings.squad || engine.pets.isEmpty()
        val calChanged = s.calStatusX != settings.calStatusX || s.calStatusY != settings.calStatusY || s.calIconY != settings.calIconY
        settings = s
        engine.config = s.engineConfig()
        hub.shakeEnabled = s.shakeToScatter
        hub.tiltEnabled = s.tiltPhysics
        hub.motionEnabled = s.shakeToScatter || s.tiltPhysics
        if (hub.nightEnabled != s.nightMode) { hub.nightEnabled = s.nightMode; hub.refreshNight() }
        if (squadChanged) {
            saveNeeds()
            engine.setSizes(s.squad.associate { it.memberId to it.size })
            engine.setSquad(s.squad.mapNotNull { sl -> sl.member?.let { it to sl.spot } })
            restoreNeeds()
            syncPads()
        }
        if (calChanged) pushStatus()
        updateHidden()
        world.version++
        resume()
    }

    private fun restoreNeeds() {
        for (p in engine.pets) {
            val n = Store.needs(p.id)
            p.hunger = n[0]; p.energy = n[1]; p.joy = n[2]
        }
        syncCare()
    }

    private fun saveNeeds() {
        for (p in engine.pets) Store.saveNeeds(p.id, p.hunger, p.energy, p.joy)
    }

    // ---------------------------------------------------------------- care

    /** Something happened out on the phone: it counts towards their care and may become a memory. */
    private fun onCare(p: Pet, what: String) {
        if (!Care.ready) return
        when (what) {
            "eat" -> Care.ateOnPhone(p.id)
            "pat" -> Care.pat(p.id)
            else -> Care.remember(p.id, what)
        }
        syncCare(p)
    }

    /** Care is the source of truth for food, fun, dirt and weight; the overlay shows it. */
    private fun syncCare(only: Pet? = null) {
        if (!Care.ready) return
        for (p in engine.pets) {
            if (only != null && p !== only) continue
            val c = Care.get(p.id)
            p.hunger = c.food; p.joy = c.fun_; p.dirt = c.dirt; p.chub = c.chub
        }
    }

    // ---------------------------------------------------------------- world

    private fun measureWorld() {
        val dm = ctx.resources.displayMetrics
        var w: Int; var h: Int
        if (Build.VERSION.SDK_INT >= 30) {
            val b = wm.currentWindowMetrics.bounds; w = b.width(); h = b.height()
        } else {
            val p = android.graphics.Point()
            @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p); w = p.x; h = p.y
        }
        world.width = w.toFloat(); world.height = h.toFloat()
        world.dp = dm.density
        world.landscape = w > h
        world.statusBarH = profile.statusBarPx.toFloat()
        world.navBarH = profile.navBarPx.toFloat()
        world.cutout = if (!world.landscape) profile.cutout?.let { RectF(it) } else null
        @Suppress("DEPRECATION")
        hub.setRotation(try { wm.defaultDisplay.rotation } catch (_: Throwable) { 0 })
        pushStatus()
        world.version++
    }

    fun onConfigurationChanged() {
        measureWorld()
        main.postDelayed({ measureWorld(); requestScan?.invoke() }, 400)
    }

    /** Set by the accessibility service so the stage can ask for a re-scan. */
    var requestScan: (() -> Unit)? = null

    /**
     * Set by the accessibility service: which phone events are worth hearing about right now
     * (home screen, someone out inside apps, they react to typing, our own app in front).
     */
    var onNeeds: ((home: Boolean, outInApps: Boolean, typing: Boolean, own: Boolean) -> Unit)? = null

    private fun tellNeeds() {
        val out = settings.live && settings.inApps != app.thematic.engine.InApps.HIDE
        onNeeds?.invoke(world.onHomeScreen, out, out && settings.inApps == app.thematic.engine.InApps.FOLLOW, ownApp)
    }

    private fun pushStatus() {
        val dp = world.dp
        val dx = settings.calStatusX * dp; val dy = settings.calStatusY * dp
        val base = if (liveStatus.any { it.kind == AnchorKind.BATTERY || it.kind == AnchorKind.CLOCK }) liveStatus
        else profile.estimateAnchors(world.width, world.statusBarH)
        val next = base.map { a ->
            val r = RectF(a.rect); r.offset(dx - ox, dy - oy); a.copy(rect = r)
        }
        val same = next.size == world.statusAnchors.size && next.zip(world.statusAnchors).all { (a, b) ->
            a.kind == b.kind && abs(a.rect.left - b.rect.left) < 1f && abs(a.rect.top - b.rect.top) < 1f &&
                abs(a.rect.right - b.rect.right) < 1f && abs(a.rect.bottom - b.rect.bottom) < 1f
        }
        if (!same) { world.statusAnchors = next; world.version++ }
    }

    /**
     * Merge a fresh status-bar read into what we know. A kind that's missing from one read is kept;
     * a kind that moved has to be seen in its new place twice in a row before anyone follows it.
     */
    private fun mergeStatus(fresh: List<Anchor>) {
        val dp = world.dp
        val seen = HashSet<AnchorKind>()
        for (a in fresh) {
            if (a.kind == AnchorKind.STATUS_ICON || a.kind in seen) continue
            // a whole-bar container isn't an icon
            if (a.kind != AnchorKind.NOTIFS && a.rect.width() > world.width * 0.25f) continue
            seen += a.kind
            statusMiss[a.kind] = 0
            val old = statusMemo[a.kind]
            fun near(x: Anchor?, y: Anchor) = x != null && abs(x.rect.centerX() - y.rect.centerX()) <= 3f * dp &&
                abs(x.rect.centerY() - y.rect.centerY()) <= 3f * dp && abs(x.rect.width() - y.rect.width()) <= 4f * dp
            when {
                old == null -> { statusMemo[a.kind] = a; Diag.log("status +${a.kind}") }
                near(old, a) -> statusPending.remove(a.kind)
                near(statusPending[a.kind], a) -> {
                    statusMemo[a.kind] = a; statusPending.remove(a.kind)
                    Diag.log("status ${a.kind} moved ${((a.rect.centerX() - old.rect.centerX()) / dp).toInt()}dp")
                }
                else -> statusPending[a.kind] = a
            }
        }
        for (k in statusMemo.keys.toList()) if (k !in seen) {
            val m = (statusMiss[k] ?: 0) + 1
            statusMiss[k] = m
            if (m >= 8) { statusMemo.remove(k); Diag.log("status -$k") }
        }
        if (fresh.none { it.kind != AnchorKind.STATUS_ICON }) Diag.count("emptyStatusRead")
        liveStatus = statusMemo.values.toList()
    }

    /** Results from [AnchorScanner]. Screen coordinates. */
    fun onScan(res: AnchorScanner.Result) {
        Diag.count("scan")
        val active = res.activePkg
        when {
            // the launcher is what you're looking at: you're home, whatever else claims to be active
            res.launcherVisible -> if (active != null && isHome(active)) onForeground(active) else homeFromScan()
            active != null && active != "com.android.systemui" -> onForeground(active)
        }
        // the lock screen has its own status bar and hides the launcher: keep what we know
        val keyguard = try { km.isKeyguardLocked } catch (_: Throwable) { false }
        // the notification shade / quick settings is down: step out of the way (and out of its touches)
        val sh = res.shadeOpen && !keyguard && settings.hideInShade
        if (sh != shade) { shade = sh; Diag.log(if (sh) "shade open" else "shade closed") }
        if (!keyguard && !shade) {
            if (res.statusBarFound) {
                statusSeen = true
                sbMissingSince = 0L
                if (res.status.isNotEmpty()) mergeStatus(res.status)
                updateExtras(res)
                fullscreen = false
                if (res.statusBarBottom > world.statusBarH * 0.6f && res.statusBarBottom < world.statusBarH * 1.6f) world.statusBarH = res.statusBarBottom.toFloat()
            } else if (statusSeen && !world.onHomeScreen && res.keyboardTop == null) {
                // the status bar vanished inside an app: only call it fullscreen once a second look agrees
                val now = SystemClock.uptimeMillis()
                if (sbMissingSince == 0L) {
                    sbMissingSince = now
                    main.postDelayed({ requestScan?.invoke() }, 900)
                } else if (now - sbMissingSince >= 700) fullscreen = true
            }
            pushStatus()
            updateIcons(res)
        }
        val kb = res.keyboardTop?.let { (it - oy).toFloat() }
        if (kb != world.keyboardTop) { engine.onEvent(PhoneEvent.Keyboard(kb)); resume() }
        warm = true
        updateHidden()
    }

    /** Notification icons and other little status-bar things nobody should sit on. */
    private fun updateExtras(res: AnchorScanner.Result) {
        val extras = res.status.filter { it.kind == AnchorKind.STATUS_ICON }.map { a -> RectF(a.rect).also { it.offset(-ox.toFloat(), -oy.toFloat()) } }
        val same = extras.size == world.statusExtras.size && extras.zip(world.statusExtras).all { (a, b) -> abs(a.left - b.left) < 2f && abs(a.right - b.right) < 2f }
        if (!same) { world.statusExtras = extras; world.version++ }
    }

    private fun updateIcons(res: AnchorScanner.Result) {
        if (!settings.onAppIcons) {
            if (world.appIcons.isNotEmpty()) { world.appIcons = emptyList(); world.version++ }
            return
        }
        // only trust scans that actually show the home screen; one empty read (mid-animation) isn't enough
        if (!(res.launcherVisible || (world.onHomeScreen && res.icons.isNotEmpty()))) return
        if (res.icons.isEmpty() && ++emptyIconScans < 2) return
        emptyIconScans = 0
        val iconDy = settings.calIconY * world.dp
        val fresh = res.icons.map { a -> val r = RectF(a.rect); r.offset(-ox.toFloat(), iconDy - oy); a.copy(rect = r) }
        val freshIds = fresh.map { it.id }.toSet()
        val dp = world.dp
        // an old icon whose cell now holds a different app is really gone (new page); one that simply
        // wasn't in this read (half-drawn, animating) stays for a few more reads
        // an icon that slid off the screen (page swipe) is gone, however many reads it missed
        val missing = world.appIcons.filter { it.id !in freshIds && it.rect.right > 0f && it.rect.left < world.width }
        val replaced = missing.count { o -> fresh.any { f -> abs(f.rect.centerX() - o.rect.centerX()) < 12f * dp && abs(f.rect.centerY() - o.rect.centerY()) < 12f * dp } }
        val newPage = fresh.isEmpty() || replaced >= 2
        freshIds.forEach { iconMiss.remove(it) }
        val kept = if (newPage) emptyList() else missing.filter { o ->
            val occupied = fresh.any { f -> abs(f.rect.centerX() - o.rect.centerX()) < 12f * dp && abs(f.rect.centerY() - o.rect.centerY()) < 12f * dp }
            val n = (iconMiss[o.id] ?: 0) + 1
            iconMiss[o.id] = n
            !occupied && n < 4
        }
        if (newPage) { iconMiss.clear(); if (world.appIcons.isNotEmpty()) Diag.log("home page changed: ${fresh.size} icons") }
        val icons = fresh + kept
        val same = icons.size == world.appIcons.size && icons.zip(world.appIcons).all { (a, b) ->
            a.id == b.id && abs(a.rect.top - b.rect.top) <= 4f && abs(a.rect.left - b.rect.left) <= 4f
        }
        if (!same) { world.appIcons = icons; world.version++ }
    }

    private fun updateHidden() {
        tellNeeds()
        val hide = !warm || ownApp || shade || (fullscreen && settings.hideInFullscreen) || (locked && settings.hideOnLockScreen) || !settings.live
        if (hide != world.hideAll) {
            world.hideAll = hide; world.version++; resume()
            Diag.log(if (hide) "hide all (warm=$warm own=$ownApp full=$fullscreen locked=$locked live=${settings.live})" else "show all")
        }
    }

    /** One-paragraph snapshot of what the overlay believes right now (debug report). */
    private fun describe(): String = buildString {
        append("home=${world.onHomeScreen} hideAll=${world.hideAll} own=$ownApp full=$fullscreen locked=$locked shade=$shade solo=$solo warm=$warm layer=${if (layerOff) "off" else "on"} dormant=${engine.isDormant()} ")
        append("last=$lastPkg sbH=${world.statusBarH.toInt()} tilt=${engine.tiltHeld}\n")
        append("status: " + world.statusAnchors.joinToString { "${it.kind}@${it.rect.centerX().toInt()},${it.rect.centerY().toInt()} w${it.rect.width().toInt()}" } + "\n")
        append("icons: ${world.appIcons.size} " + world.appIcons.take(6).joinToString { it.pkg ?: it.id } + "\n")
        append("extras: ${world.statusExtras.size} cutout=${world.cutout?.let { "${it.left.toInt()}..${it.right.toInt()}" }}\n")
        append("pets: " + engine.pets.joinToString { "${it.member.name}/${it.spot}/${it.mode}/${it.surface}->${it.homeSurf}${if (it.travel) "/trip" else ""}/vis${(it.vis * 100).toInt()}/home${if (it.homeValid) "ok" else "-"}${if (it.stranded) "/stranded" else ""}" })
    }

    // ---------------------------------------------------------------- events

    private var lastPkg: String? = null
    private var lastNotif = 0L
    private var scrollPkg: String? = null
    private var scrollStart = 0L
    private var scrollLast = 0L
    private var lastNudge = 0L

    fun event(e: PhoneEvent) {
        when (e) {
            is PhoneEvent.Notification -> if (!settings.reactNotifications) return else Store.bump { it.copy(notifications = it.notifications + 1) }
            PhoneEvent.PowerConnected -> Store.bump { it.copy(charges = it.charges + 1) }
            PhoneEvent.Shake -> Store.bump { it.copy(shakes = it.shakes + 1) }
            PhoneEvent.Unlocked -> { locked = false; updateHidden() }
            else -> {}
        }
        engine.onEvent(e)
        resume()
    }

    private fun homeFromScan() {
        if (!world.onHomeScreen) {
            Diag.log("home (launcher visible in scan)")
            lastPkg = null
            goHome()
        }
    }

    private fun goHome() {
        world.foregroundPkg = null
        if (!world.onHomeScreen) {
            world.onHomeScreen = true; fullscreen = false; sbMissingSince = 0L
            world.version++
            updateHidden()
            engine.onEvent(PhoneEvent.HomeScreen)
            resume()
        }
    }

    fun onForeground(pkg: String) {
        if (pkg == lastPkg) return
        // our own screens: the activity lifecycle already says so (window events from our overlay don't count)
        if (pkg == ctx.packageName) return
        val home = isHome(pkg)
        // screenshot previews, permission dialogs, keyboards and other overlays aren't "apps":
        // leave the squad exactly where it is
        if (!home && (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard") || !isLaunchable(pkg))) {
            Diag.count("fgIgnored")
            return
        }
        Diag.log("front: $pkg${if (home) " (home)" else ""}")
        lastPkg = pkg
        if (home) { goHome(); return }
        if (world.onHomeScreen) { world.onHomeScreen = false; world.version++; tellNeeds(); resume() }
        val cat = apps.category(pkg)
        event(PhoneEvent.AppOpened(pkg, apps.label(pkg), cat))
    }

    fun onNotification(pkg: String, ongoing: Boolean) {
        if (ongoing || pkg == ctx.packageName || pkg == "android" || pkg == "com.android.systemui") return
        val now = SystemClock.uptimeMillis()
        if (now - lastNotif < 3500) return
        lastNotif = now
        event(PhoneEvent.Notification(pkg, apps.label(pkg), apps.category(pkg)))
    }

    fun onTyping() = engine.onEvent(PhoneEvent.Typing)

    fun onAppTapped(label: String?) {
        val pkg = apps.pkgForLabel(label) ?: return
        engine.onEvent(PhoneEvent.AppTapped(pkg))
    }

    fun onScroll(pkg: String, dy: Float) {
        engine.onEvent(PhoneEvent.Scrolling(dy))
        if (!settings.doomscrollNudge) return
        val now = SystemClock.uptimeMillis()
        val cat = apps.category(pkg)
        val feedy = cat == AppCategory.SOCIAL || cat == AppCategory.PHOTO_SOCIAL || cat == AppCategory.VIDEO
        if (!feedy) { scrollPkg = null; return }
        if (pkg != scrollPkg || now - scrollLast > 90_000) { scrollPkg = pkg; scrollStart = now }
        scrollLast = now
        if (now - scrollStart > 20 * 60_000 && now - lastNudge > 25 * 60_000) {
            lastNudge = now
            engine.onEvent(PhoneEvent.Doomscroll)
        }
    }

    private fun bondStart(a: String, b: String): Int {
        val pa = engine.pets.firstOrNull { it.id == a }?.member?.personality ?: return 40
        val pb = engine.pets.firstOrNull { it.id == b }?.member?.personality ?: return 40
        return app.thematic.engine.Social.start(app.thematic.world.Ties.between(a, b)?.tie, pa, pb)
    }

    // ---------------------------------------------------------------- pokes from the app

    private var outFor = 0f
    private var pokeGap = 0f

    /**
     * "Poke the real ones" asks for a reaction while our own app is in front, where everyone hides.
     * The pokes wait here and play once the squad is out on the home screen and has settled in.
     */
    private fun playPokes(dt: Float) {
        val out = !ownApp && !world.hideAll && engine.pets.any { it.mode == Mode.PERCH && it.vis >= 0.99f }
        outFor = if (out) outFor + dt else 0f
        pokeGap -= dt
        if (outFor < 0.8f || pokeGap > 0f) return
        val poke = Bridge.nextPoke() ?: return
        poke(this)
        pokeGap = 1.6f
    }

    // ---------------------------------------------------------------- frame loop

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            if (!running) return
            asleep = false
            // How long one display frame really is right now (phones drop from 120 to 60 Hz and back on
            // their own). Only two frames in a row say so; a gap after a sleep is many refreshes long.
            if (lastVsync != 0L && backToBack) {
                val d = nanos - lastVsync
                if (d in 4_000_000L..(vsyncNs * 3 / 2)) { vsyncNs = (vsyncNs * 7 + d) / 8; longVsyncs = 0 }
                else if (d in 4_000_000L..50_000_000L && ++longVsyncs > 30) { vsyncNs = d; longVsyncs = 0 }
            }
            lastVsync = nanos
            backToBack = false
            val dormant = engine.isDormant()
            val every = refreshesPer(wantFps())
            val due = lastFrame + every * vsyncNs - vsyncNs / 2
            if (lastFrame != 0L && nanos < due) { later(sleepFor(due)); return }
            val dt = if (lastFrame == 0L) 1f / 60f else (nanos - lastFrame) / 1e9f
            lastFrame = nanos
            if (!screenOn) { later(sleepFor(lastFrame + every * vsyncNs - vsyncNs / 2)); return }
            Diag.guard("frame") {
                // Calm frames are far apart, but nobody should start a walk or a jump with a 1/15 s leap:
                // step calm time in small pieces and stop at the piece where someone starts to move, so the
                // move is drawn from where it began (the few milliseconds left over are simply skipped).
                // Nobody out: nothing to draw, one step.
                if (dormant || engine.isBusy()) engine.step(dt) else {
                    var left = dt
                    while (left > 0.0005f) {
                        val s = min(left, CALM_STEP); engine.step(s); left -= s
                        if (engine.isBusy()) break
                    }
                }
                if (!dormant || !drewEmpty) { view.invalidate(); drewEmpty = dormant }
                // Everyone tucked away (inside Floofs, in an app they hide in, on the lock screen): take the
                // empty full-screen layer off the screen, so the phone isn't laying a see-through window
                // over whatever you're using on every frame. It's back the moment anyone comes out again.
                val off = dormant && world.hideAll
                if (off != layerOff) { layerOff = off; Diag.layer = if (off) "off" else "on"; view.visibility = if (off) View.GONE else View.VISIBLE }
                // the tilt sensor only runs while someone is out to feel it
                hub.motionWanted = !dormant
                frameNo++
                if (solo || frameNo % 3 == 0L) syncPads()
                saveT += dt
                if (saveT > 30f) { saveT = 0f; saveNeeds() }
                careT += dt
                if (careT > 5f) { careT = 0f; syncCare() }
                playPokes(dt)
                showOff.step(dt, about = !ownApp && !world.hideAll && !locked)
            }
            // what the engine looks like now decides how soon the next frame is wanted
            val next = refreshesPer(wantFps())
            later(if (next <= 1) 0L else sleepFor(lastFrame + next * vsyncNs - vsyncNs / 2))
            if (frameNo % 120 == 0L && !backToBack) readRefresh()
        }

        /** The next frame, asked for from inside this one. */
        private fun later(ms: Long) { nextIn(ms); backToBack = ms <= 0L }
    }

    /**
     * Frame budget: moving at least 55 fps (every frame on 60 and 90 Hz, every other on 120), just
     * breathing 15, all asleep 8, battery saver 24/10, nobody on screen a few looks a second and no
     * drawing, our own app in front 2.
     */
    private fun wantFps(): Float {
        val busy = engine.isBusy()
        return when {
            engine.isDormant() -> if (ownApp) 2f else 4f
            settings.batterySaver -> if (busy) 24f else 10f
            busy -> 55f
            engine.pets.all { it.mode == Mode.HIDDEN || it.act == Act.SLEEP } -> 8f
            else -> 15f
        }
    }

    /** Always a whole number of display frames apart, so the rhythm is even (24 fps on a 60 Hz screen would be 2-3-2-3 apart: a visible stutter). */
    private fun refreshesPer(fps: Float) = max(1, floor(1e9 / fps / vsyncNs + 0.05).toInt())

    /** Milliseconds from now until [dueNanos] (frame-clock time), less a little so the frame lands on that refresh. */
    private fun sleepFor(dueNanos: Long): Long {
        val ms = (dueNanos - System.nanoTime()) / 1_000_000L - 2L
        return ms.coerceIn(0L, 1_000L)
    }

    @SuppressLint("ViewConstructor")
    private inner class StageView(c: Context) : View(c) {
        private val loc = IntArray(2)
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            getLocationOnScreen(loc)
            if (loc[0] != ox || loc[1] != oy) {
                ox = loc[0]; oy = loc[1]
                pushStatus()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val sc = canvas.save()
            Diag.guard("draw") { if (solo) engine.drawOverlays(canvas) else engine.draw(canvas) }
            canvas.restoreToCount(sc)
        }
    }

    // ---------------------------------------------------------------- touch pads

    private fun baseParams(w: Int, h: Int) = WindowManager.LayoutParams(
        w, h, windowType,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= 30) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        else if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private fun syncPads() {
        val alive = HashSet<String>()
        for (p in engine.pets) {
            // drawing pads show fades too; touch-only pads only exist for someone you can see
            val visible = if (solo) p.mode != Mode.HIDDEN && p.vis > 0.01f else p.mode != Mode.HIDDEN && !world.hideAll && p.vis > 0.5f
            if (!visible) continue
            alive += p.id
            val pad = pads.getOrPut(p.id) { Pad(p) }
            pad.pet = p
            pad.follow()
        }
        val dead = pads.keys - alive
        for (k in dead) pads.remove(k)?.remove()
    }

    @SuppressLint("ClickableViewAccessibility")
    private inner class Pad(var pet: Pet) {
        val lp = baseParams(1, 1)
        private val vb = RectF()
        val v = object : View(ctx) {
            override fun onDraw(c: Canvas) {
                if (!solo) return
                val sc = c.save()
                c.translate((ox - lp.x).toFloat(), (oy - lp.y).toFloat())
                Diag.guard("pad") { engine.drawPet(c, pet) }
                c.restoreToCount(sc)
            }
        }
        var added = false
        private var downX = 0f; private var downY = 0f
        private var downT = 0L
        private var dragging = false
        private var statusPet = false
        private var vt: VelocityTracker? = null
        private var lastTapT = 0L
        private var grabDx = 0f; private var grabDy = 0f
        private val longPress = Runnable { if (!dragging) beginDrag(downX, downY) }

        init {
            v.setOnTouchListener { _, e -> onTouch(e); true }
            v.contentDescription = pet.member.name
        }

        fun follow() {
            if (solo) v.invalidate()
            if (dragging && !solo) return
            val b = if (solo) vb.also { engine.visualBounds(pet, it) } else pet.bounds
            var top = b.top
            // never cover the status bar under a hanging character (keeps pull-down working); the backup
            // host sits under the status bar anyway, so there it can draw the paws on the bar
            if (!solo && pet.stance == app.thematic.engine.Perch.HANG && pet.mode == Mode.PERCH) top = kotlin.math.max(top, world.statusBarH)
            var x = (b.left + ox).toInt(); var y = (top + oy).toInt()
            var w = b.width().toInt().coerceAtLeast(24); var h = (b.bottom - top).toInt().coerceAtLeast(24)
            // Someone made huge must not swallow every touch on the screen. Their middle still answers
            // a poke; where the pad is also their picture (backup mode), touches go straight through.
            val most = (120f * world.dp).toInt().coerceAtLeast(48)
            if (!solo) {
                if (w > most) { x += (w - most) / 2; w = most }
                if (h > most) { y += (h - most) / 2; h = most }
            } else {
                val through = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                val want = if (w > most * 2 || h > most * 2) lp.flags or through else lp.flags and through.inv()
                if (want != lp.flags) { lp.flags = want; if (added) try { wm.updateViewLayout(v, lp) } catch (_: Throwable) {} }
            }
            if (!added) {
                lp.x = x; lp.y = y; lp.width = w; lp.height = h
                try { wm.addView(v, lp); added = true } catch (_: Throwable) {}
                return
            }
            val slack = if (solo) 1 else (3f * world.dp).toInt().coerceAtLeast(2)
            if (abs(lp.x - x) > slack || abs(lp.y - y) > slack || abs(lp.width - w) > slack || abs(lp.height - h) > slack) {
                lp.x = x; lp.y = y; lp.width = w; lp.height = h
                padMoves++
                try { wm.updateViewLayout(v, lp) } catch (_: Throwable) {}
            }
        }

        fun remove() {
            main.removeCallbacks(longPress)
            if (added) try { wm.removeView(v) } catch (_: Throwable) {}
            added = false
        }

        private fun sx(e: MotionEvent) = e.rawX - ox
        private fun sy(e: MotionEvent) = e.rawY - oy

        private fun beginDrag(x: Float, y: Float) {
            dragging = true
            grabDx = 0f; grabDy = 0f
            engine.pickUp(pet, x, y)
            Store.bump { it.copy(pets = it.pets + 1) }
            v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
        }

        private fun onTouch(e: MotionEvent) {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = sx(e); downY = sy(e); downT = SystemClock.uptimeMillis()
                    dragging = false
                    statusPet = pet.y < world.statusBarH * 1.7f && pet.spot != Spot.BATTERY && pet.spot != Spot.SIGNAL
                    vt?.recycle(); vt = VelocityTracker.obtain(); vt?.addMovement(e)
                    main.postDelayed(longPress, if (statusPet) 320L else 220L)
                    resume()
                }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    val x = sx(e); val y = sy(e)
                    val moved = hypot(x - downX, y - downY)
                    if (!dragging && moved > 10f * world.dp) {
                        main.removeCallbacks(longPress)
                        if (statusPet && y - downY > abs(x - downX) && a11y != null) {
                            // swiping down on a status-bar buddy still opens your notifications
                            a11y.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS)
                            pet.setAct(Act.WAVE, 1.4f)
                            downT = 0L
                            return
                        }
                        beginDrag(x, y)
                    }
                    if (dragging) engine.dragTo(pet, x, y)
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(longPress)
                    vt?.addMovement(e)
                    if (dragging) {
                        vt?.computeCurrentVelocity(1000)
                        engine.release(pet, vt?.xVelocity ?: 0f, vt?.yVelocity ?: 0f)
                        dragging = false
                    } else if (downT != 0L && SystemClock.uptimeMillis() - downT < 400) {
                        val now = SystemClock.uptimeMillis()
                        if (now - lastTapT < 320) { engine.doubleTap(pet); lastTapT = 0L } else { engine.tap(pet); lastTapT = now }
                        Store.bump { it.copy(pets = it.pets + 1) }
                    }
                    vt?.recycle(); vt = null
                }
                MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPress)
                    if (dragging) { engine.release(pet, 0f, 0f); dragging = false }
                    vt?.recycle(); vt = null
                }
            }
        }
    }
}

/** In-process link between the app UI and whichever overlay host is running. */
object Bridge {
    @Volatile var stage: Stage? = null
    fun send(e: PhoneEvent) { stage?.event(e) }
    fun feedAll() { stage?.engine?.feedAll(); app.thematic.core.Store.bump { it.copy(feeds = it.feeds + 1) } }

    private val pokes = ArrayDeque<(Stage) -> Unit>()

    /** Play [action] on the real characters as soon as they're out on the home screen (see Stage.playPokes). */
    fun poke(action: (Stage) -> Unit) = synchronized(pokes) {
        while (pokes.size >= 4) pokes.removeFirst()
        pokes.addLast(action)
    }

    fun nextPoke(): ((Stage) -> Unit)? = synchronized(pokes) { pokes.removeFirstOrNull() }
    fun pendingPokes(): Int = synchronized(pokes) { pokes.size }
    fun pets(): List<Pet> = stage?.engine?.pets?.toList() ?: emptyList()
}
