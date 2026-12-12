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
import kotlin.math.hypot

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
    private var frameSkip = 0
    private var frameNo = 0L
    private var saveT = 0f

    // stage origin on screen (to map screen coordinates into the canvas)
    private var ox = 0
    private var oy = 0

    // what the scanner told us
    private var liveStatus: List<Anchor> = emptyList()
    private var statusSeen = false
    private var fullscreen = false
    private var ownApp = false
    private var locked = false

    init {
        val tf = ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)
        engine.setTypeface(tf)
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
        measureWorld()
        applySettings(Store.settings.value)
        scope.launch { Store.settings.collectLatest { applySettings(it) } }
        hub.start()
        restoreNeeds()
        Bridge.stage = this
        Store.serviceRunning.value = true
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
        if (running || !attached) return
        running = true
        lastFrame = 0L
        if (!manualFrames) Choreographer.getInstance().postFrameCallback(frame)
    }

    private fun pause() {
        running = false
        if (!manualFrames) Choreographer.getInstance().removeFrameCallback(frame)
    }

    /** Tests drive frames by hand instead of through Choreographer. */
    var manualFrames = false
    fun frameAt(nanos: Long) { if (running) frame.doFrame(nanos) }

    private fun onScreen(on: Boolean) {
        screenOn = on
        if (on) { refreshLock(); resume() } else { pause(); saveNeeds() }
    }

    private fun refreshLock() {
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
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
        if (hub.nightEnabled != s.nightMode) { hub.nightEnabled = s.nightMode; hub.refreshNight() }
        if (squadChanged) {
            saveNeeds()
            engine.setSquad(s.squad.mapNotNull { sl -> sl.member?.let { it to sl.spot } })
            restoreNeeds()
            syncPads()
        }
        if (calChanged) pushStatus()
        updateHidden()
        world.version++
    }

    private fun restoreNeeds() {
        for (p in engine.pets) {
            val n = Store.needs(p.id)
            p.hunger = n[0]; p.energy = n[1]; p.joy = n[2]
        }
    }

    private fun saveNeeds() {
        for (p in engine.pets) Store.saveNeeds(p.id, p.hunger, p.energy, p.joy)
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

    private fun pushStatus() {
        val dp = world.dp
        val dx = settings.calStatusX * dp; val dy = settings.calStatusY * dp
        val base = if (liveStatus.any { it.kind == AnchorKind.BATTERY || it.kind == AnchorKind.CLOCK }) liveStatus
        else profile.estimateAnchors(world.width, world.statusBarH)
        world.statusAnchors = base.map { a ->
            val r = RectF(a.rect); r.offset(dx - ox, dy - oy); a.copy(rect = r)
        }
        world.version++
    }

    /** Results from [AnchorScanner]. Screen coordinates. */
    fun onScan(res: AnchorScanner.Result) {
        if (res.statusBarFound) {
            statusSeen = true
            if (res.status.isNotEmpty()) liveStatus = res.status
            fullscreen = false
            if (res.statusBarBottom > world.statusBarH * 0.6f && res.statusBarBottom < world.statusBarH * 1.6f) world.statusBarH = res.statusBarBottom.toFloat()
        } else if (statusSeen) {
            // we've seen the status bar before; now it's gone -> immersive / fullscreen
            fullscreen = res.keyboardTop == null
        }
        pushStatus()
        val iconDy = settings.calIconY * world.dp
        val onHome = res.launcherVisible && settings.onAppIcons
        world.onHomeScreen = res.launcherVisible
        val icons = if (onHome) res.icons.map { a -> val r = RectF(a.rect); r.offset(-ox.toFloat(), iconDy - oy); a.copy(rect = r) } else emptyList()
        if (icons.map { it.id } != world.appIcons.map { it.id } || icons.zip(world.appIcons).any { (a, b) -> abs(a.rect.top - b.rect.top) > 4f }) {
            world.appIcons = icons
            world.version++
        }
        val kb = res.keyboardTop?.let { (it - oy).toFloat() }
        if (kb != world.keyboardTop) { engine.onEvent(PhoneEvent.Keyboard(kb)) }
        updateHidden()
    }

    private fun updateHidden() {
        val hide = ownApp || (fullscreen && settings.hideInFullscreen) || (locked && settings.hideOnLockScreen) || !settings.live
        if (hide != world.hideAll) { world.hideAll = hide; world.version++ }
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
        if (e is PhoneEvent.Battery || e is PhoneEvent.Shake || e is PhoneEvent.Notification) resume()
    }

    fun onForeground(pkg: String) {
        if (pkg == lastPkg) return
        lastPkg = pkg
        val own = pkg == ctx.packageName
        if (own != ownApp) { ownApp = own; updateHidden() }
        if (own) return
        if (pkg in apps.homePackages) {
            world.onHomeScreen = true; world.foregroundPkg = null
            engine.onEvent(PhoneEvent.HomeScreen)
            return
        }
        if (pkg == "com.android.systemui" || pkg.contains("inputmethod") || pkg.contains("keyboard")) return
        world.onHomeScreen = false
        world.appIcons = emptyList()
        world.version++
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

    // ---------------------------------------------------------------- frame loop

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(nanos: Long) {
            if (!running) return
            if (!manualFrames) Choreographer.getInstance().postFrameCallback(this)
            // battery saver: ~30 fps, idle: ~40 fps, busy: full rate
            val busy = engine.isBusy()
            val skip = when {
                settings.batterySaver -> if (busy) 1 else 2
                !busy -> 1
                else -> 0
            }
            if (frameSkip < skip) { frameSkip++; return }
            frameSkip = 0
            val dt = if (lastFrame == 0L) 1f / 60f else (nanos - lastFrame) / 1e9f
            lastFrame = nanos
            if (!screenOn) return
            engine.step(dt)
            view.invalidate()
            frameNo++
            if (frameNo % 3 == 0L) syncPads()
            saveT += dt
            if (saveT > 30f) { saveT = 0f; saveNeeds() }
        }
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
            engine.draw(canvas)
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
            val visible = p.mode != Mode.HIDDEN && !world.hideAll && p.appear > 0.5f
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
        val v = View(ctx)
        val lp = baseParams(1, 1)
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
            if (dragging) return
            val b = pet.bounds
            var top = b.top
            // never cover the status bar under a hanging character (keeps pull-down working)
            if (pet.perch == app.thematic.engine.Perch.HANG && pet.mode == Mode.PERCH) top = kotlin.math.max(top, world.statusBarH)
            val x = (b.left + ox).toInt(); val y = (top + oy).toInt()
            val w = b.width().toInt().coerceAtLeast(24); val h = (b.bottom - top).toInt().coerceAtLeast(24)
            if (!added) {
                lp.x = x; lp.y = y; lp.width = w; lp.height = h
                try { wm.addView(v, lp); added = true } catch (_: Throwable) {}
                return
            }
            if (abs(lp.x - x) > 2 || abs(lp.y - y) > 2 || abs(lp.width - w) > 2 || abs(lp.height - h) > 2) {
                lp.x = x; lp.y = y; lp.width = w; lp.height = h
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
    fun pets(): List<Pet> = stage?.engine?.pets?.toList() ?: emptyList()
}
