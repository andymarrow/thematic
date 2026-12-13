package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import app.thematic.core.Store
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AppCategory
import app.thematic.engine.Mode
import app.thematic.engine.PhoneEvent
import app.thematic.system.AnchorScanner
import app.thematic.system.Bridge
import app.thematic.system.Stage
import org.junit.Assert.assertEquals
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowWindowManagerImpl
import java.io.File
import java.io.FileOutputStream
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class StageSmokeTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private var stage: Stage? = null
    private var clock = 1_000_000_000L

    /** Removing a window finishes on a later main-thread message: let it finish here, not in the next test. */
    @After fun tidy() {
        stage?.stop()
        shadowOf(Looper.getMainLooper()).idle()
        Store.update { it.copy(atHome = app.thematic.engine.AtHome.SPOTS) }
    }

    private fun run(ms: Long) {
        val l = shadowOf(Looper.getMainLooper())
        var left = ms
        while (left > 0) {
            l.idleFor(Duration.ofMillis(16)); left -= 16
            clock += 16_666_667L
            stage?.frameAt(clock)
        }
    }

    private fun shot(stage: Stage, name: String) {
        val w = stage.world
        val bmp = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFE8E0F5.toInt())
        val p = android.graphics.Paint()
        for (a in w.statusAnchors) { p.color = 0xFF2B2235.toInt(); c.drawRect(a.rect, p) }
        for (a in w.appIcons) { p.color = 0xFF9C7BF0.toInt(); c.drawRoundRect(a.rect, 30f, 30f, p) }
        stage.engine.draw(c)
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "stage-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun overlayHostRuns() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(atHome = app.thematic.engine.AtHome.SPOTS, live = true) }
        val stage = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage.manualFrames = true
        this.stage = stage
        stage.start()
        assertTrue(Store.serviceRunning.value)
        assertEquals(4, stage.engine.pets.size)
        run(1500)
        shot(stage, "1-start")

        // pretend the accessibility scanner found the real status bar + a home screen
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val W = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 40 * dp, sb * 0.3f, W - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(W - 80 * dp, sb * 0.3f, W - 64 * dp, sb * 0.7f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(W - 60 * dp, sb * 0.3f, W - 46 * dp, sb * 0.7f)),
        )
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i:$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), if (i == 0) "com.instagram.android" else "p$i", "App $i")
        }
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
        run(2500)
        shot(stage, "2-home")
        assertTrue(stage.engine.pets.any { it.iconId != null })

        stage.event(PhoneEvent.PowerConnected)
        stage.onNotification("com.whatsapp", ongoing = false)
        run(700)
        shot(stage, "3-events")

        // keyboard in an app
        stage.onForeground("com.whatsapp")
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), emptyList(), (stage.world.height * 0.6f).toInt(), false, "com.whatsapp"))
        repeat(20) { stage.onTyping(); run(80) }
        run(1200)
        shot(stage, "4-typing")


        // poke one through its touch pad window
        val wm = ctx.getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager
        @Suppress("DEPRECATION")
        val views = (shadowOf(wm) as ShadowWindowManagerImpl).views
        assertTrue("stage + pads added: ${views.size}", views.size >= 2)
        val pad = views.last()
        val t0 = SystemClock.uptimeMillis()
        val loc = IntArray(2); pad.getLocationOnScreen(loc)
        pad.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, 10f, 10f, 0))
        pad.dispatchTouchEvent(MotionEvent.obtain(t0, t0 + 60, MotionEvent.ACTION_UP, 10f, 10f, 0))
        run(300)

        // shake: everyone tumbles
        Bridge.send(PhoneEvent.Shake)
        run(250)
        assertTrue(stage.engine.pets.any { it.mode == Mode.FALL })
        shot(stage, "5-shake")
        run(4000)
        Store.update { it.copy(live = false) }
        run(300)
        assertTrue(stage.world.hideAll)
        stage.stop()
        assertTrue(!Store.serviceRunning.value)
        @Suppress("UNUSED_VARIABLE") val cat = AppCategory.OTHER
    }

    /** The v0.1 complaints: no reload when you hop into an app and back, or lock and unlock. */
    @Test
    fun appSwitchKeepsEveryoneInPlace() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(inApps = app.thematic.engine.InApps.HIDE, atHome = app.thematic.engine.AtHome.SPOTS, hideOnLockScreen = false) }
        val stage = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage.manualFrames = true
        stage.isLaunchable = { it != "com.oplus.screenshot" }
        stage.isHome = { it == "launcher" }
        this.stage = stage
        stage.start()
        stage.world.knowsForeground = true
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val W = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 40 * dp, sb * 0.3f, W - 18 * dp, sb * 0.7f)),
        )
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        val home = AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher")
        stage.onScan(home)
        run(2500)
        val pets = stage.engine.pets
        assertTrue("everyone visible on home", pets.all { it.mode != Mode.HIDDEN && it.vis > 0.99f })
        val homes = pets.map { it.homeX to it.homeY }

        // open an app: they step aside (default), quickly, and keep their spots
        stage.onForeground("com.whatsapp")
        run(400)
        assertTrue("hidden inside apps: ${pets.joinToString { "${it.id}:${it.mode}/${it.vis}" }} | ${Store.settings.value.atHome} ${Store.settings.value.batterySaver}", pets.all { it.mode == Mode.HIDDEN })
        // a screenshot preview popping up is not an app: nothing changes
        stage.onForeground("com.oplus.screenshot")
        run(300)
        assertTrue(pets.all { it.mode == Mode.HIDDEN })

        // back home: a soft fade-in exactly where they were, no jumping around
        stage.onForeground("launcher")
        stage.onScan(home)
        run(150)
        assertTrue("fading in, not popping", pets.any { it.mode == Mode.ENTER || it.vis in 0.01f..0.99f })
        run(900)
        assertTrue(pets.all { it.mode != Mode.HIDDEN && it.vis > 0.99f })
        pets.zip(homes).forEach { (p, h) -> assertEquals(h.first, p.homeX, 1f); assertEquals(h.second, p.homeY, 1f) }

        // one empty home-screen read mid-animation must not wipe the icons
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), emptyList(), null, true, "launcher"))
        run(300)
        assertEquals(8, stage.world.appIcons.size)

        // "Status bar only": battery & clock buddies stay inside apps, icon sitters wait at home
        Store.update { it.copy(inApps = app.thematic.engine.InApps.STATUS_BAR) }
        stage.onForeground("com.whatsapp")
        run(600)
        val sbSpots = setOf(app.thematic.character.Spot.BATTERY, app.thematic.character.Spot.SIGNAL, app.thematic.character.Spot.CLOCK, app.thematic.character.Spot.NOTIFICATIONS, app.thematic.character.Spot.CAMERA)
        assertTrue(pets.filter { it.spot in sbSpots }.all { it.mode != Mode.HIDDEN })
        assertTrue(pets.filter { it.spot !in sbSpots }.all { it.mode == Mode.HIDDEN })

        // fullscreen video: only after a second look agrees the status bar is gone
        Store.update { it.copy(inApps = app.thematic.engine.InApps.FOLLOW) }
        stage.onForeground("com.google.android.youtube")
        val gone = AnchorScanner.Result(emptyList(), false, 0, emptyList(), null, false, "com.google.android.youtube")
        stage.onScan(gone)
        run(100)
        assertTrue("one missing read isn't fullscreen", !stage.world.hideAll)
        run(800)
        stage.onScan(gone)
        run(400)
        assertTrue(stage.world.hideAll)
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), emptyList(), null, false, "com.google.android.youtube"))
        run(200)
        assertTrue(!stage.world.hideAll)
        stage.stop()
    }

    /**
     * The v0.2.0 complaint: on a real phone they "kept loading" for minutes. Real accessibility
     * reads are noisy, so replay the worst of it for 20 s and require that nobody fades out,
     * nobody keeps falling, and everyone ends up settled and fully visible.
     */
    /** Free roam, two friends in the middle of a game: opening an app still clears the screen at once. */
    @Test
    fun pokesFromTheAppPlayOnTheHomeScreen() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(atHome = app.thematic.engine.AtHome.SPOTS, live = true, reactNotifications = true, hideOnLockScreen = false) }
        val stage = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage.manualFrames = true
        stage.isLaunchable = { true }
        stage.isHome = { it == "launcher" }
        this.stage = stage
        stage.start()
        stage.world.knowsForeground = true
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val W = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 40 * dp, sb * 0.3f, W - 18 * dp, sb * 0.7f)),
        )
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        // the squad page is open: our own app is in front and everyone is hiding
        Store.appInFront.value = true
        run(1500)
        val before = Store.stats.value.notifications
        Bridge.poke { it.event(PhoneEvent.Notification("com.whatsapp", "WhatsApp", AppCategory.MESSAGING)) }
        Bridge.poke { it.event(PhoneEvent.PowerConnected) }
        run(2000)
        assertEquals("pokes wait while the app is open", 2, Bridge.pendingPokes())
        // home screen: they come out, settle, then react
        Store.appInFront.value = false
        stage.onForeground("launcher")
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
        run(500)
        assertEquals("nothing plays before they've settled in", 2, Bridge.pendingPokes())
        run(4000)
        assertEquals("both pokes played", 0, Bridge.pendingPokes())
        assertTrue("the message was delivered", Store.stats.value.notifications > before)
        // "Get together": back in the app, tap it, go home, and two of them meet up
        Store.appInFront.value = true
        stage.onForeground(ctx.packageName)
        run(1500)
        Bridge.poke(app.thematic.ui.togetherPoke())
        Store.appInFront.value = false
        stage.onForeground("launcher")
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
        var met: app.thematic.engine.Meet? = null
        for (i in 0 until 400) { run(16); if (stage.engine.meet != null) { met = stage.engine.meet; break } }
        println("SMOKE get together -> ${met?.a?.member?.name}+${met?.b?.member?.name} ${met?.kind} pending=${Bridge.pendingPokes()}")
        assertNotNull("tapping Get together brings two of them together on the home screen", met)
        stage.stop()
    }

    @Test
    fun freeRoamersHideInsideAppsToo() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(inApps = app.thematic.engine.InApps.HIDE, atHome = app.thematic.engine.AtHome.FREE, hideOnLockScreen = false) }
        val stage = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage.manualFrames = true
        stage.isLaunchable = { true }
        stage.isHome = { it == "launcher" }
        this.stage = stage
        stage.start()
        stage.world.knowsForeground = true
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val W = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 40 * dp, sb * 0.3f, W - 18 * dp, sb * 0.7f)),
        )
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        val home = AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher")
        stage.onScan(home)
        run(2500)
        val pets = stage.engine.pets
        var met = false
        repeat(6) { if (!met) { met = stage.engine.startTogether(); run(1500) } }
        assertTrue("two friends got together", met)
        run(1500)
        stage.onForeground("com.whatsapp")
        run(400)
        assertTrue("hidden inside apps: ${pets.joinToString { "${it.id}:${it.mode}/${it.vis}" }}", pets.all { it.mode == Mode.HIDDEN })
        run(3000)
        assertTrue("still hidden while the app is open", pets.all { it.mode == Mode.HIDDEN })
        stage.onForeground("launcher")
        stage.onScan(home)
        run(1500)
        assertTrue("back on the home screen: ${pets.joinToString { "${it.id}:${it.mode}/${it.vis}" }}", pets.all { it.mode != Mode.HIDDEN && it.vis > 0.99f })
        stage.stop()
    }

    @Test
    fun flakyPhoneSettlesOnce() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(inApps = app.thematic.engine.InApps.HIDE, atHome = app.thematic.engine.AtHome.SPOTS, hideOnLockScreen = false) }
        val stage = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage.manualFrames = true
        stage.isLaunchable = { true }
        stage.isHome = { it == "launcher" }
        this.stage = stage
        stage.start()
        stage.world.knowsForeground = true
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val W = stage.world.width
        fun status(i: Int): List<Anchor> {
            val jitter = (i % 3 - 1).toFloat()
            val out = arrayListOf(
                Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
                Anchor("sb:wifi", AnchorKind.WIFI, RectF(W - 80 * dp, sb * 0.3f, W - 64 * dp, sb * 0.7f)),
                Anchor("sb:signal", AnchorKind.SIGNAL, RectF(W - 60 * dp, sb * 0.3f, W - 46 * dp, sb * 0.7f)),
                // notification icons come and go
                Anchor("sb:notifs", AnchorKind.NOTIFS, RectF(58 * dp, sb * 0.3f, (if (i / 4 % 2 == 0) 78 else 128) * dp, sb * 0.7f)),
            )
            // the battery is missed on every other read, and sometimes reported at a bigger container
            when {
                i % 2 == 1 -> {}
                i % 5 == 0 -> out += Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 150 * dp, 0f, W - 8 * dp, sb))
                else -> out += Anchor("sb:battery", AnchorKind.BATTERY, RectF(W - 40 * dp + jitter, sb * 0.3f, W - 18 * dp + jitter, sb * 0.7f))
            }
            return out
        }
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        stage.onForeground("launcher")
        stage.onScan(AnchorScanner.Result(status(0), true, sb.toInt(), icons, null, true, "launcher"))
        run(2500)
        val pets = stage.engine.pets
        assertTrue("everyone visible on home", pets.all { it.mode != Mode.HIDDEN && it.vis > 0.99f })

        var fadeOuts = 0; var falls = 0
        val wasHidden = BooleanArray(pets.size) { pets[it].mode == Mode.HIDDEN }
        val wasFalling = BooleanArray(pets.size) { pets[it].mode == Mode.FALL }
        for (i in 1..66) {
            // the phone is held tilted the whole time
            repeat(5) { stage.engine.setGravity(0.8f, 0.6f) }
            val someIcons = if (i % 3 == 0) icons.take(5) else icons
            // sometimes the "active" window isn't the launcher even though the launcher is what you see
            val active = if (i % 4 == 0) "com.whatsapp" else "launcher"
            stage.onScan(AnchorScanner.Result(status(i), true, sb.toInt(), someIcons, null, true, active))
            repeat(300 / 16) {
                run(16)
                pets.forEachIndexed { k, p ->
                    val hidden = p.mode == Mode.HIDDEN
                    if (hidden && !wasHidden[k]) fadeOuts++
                    wasHidden[k] = hidden
                    val falling = p.mode == Mode.FALL
                    if (falling && !wasFalling[k]) falls++
                    wasFalling[k] = falling
                }
            }
        }
        assertEquals("nobody fades out on a noisy home screen", 0, fadeOuts)
        assertTrue("a tilted phone knocks an icon-sitter off once, not over and over: $falls falls", falls in 1..2)
        // held tilted: the icon-sitter stays down, upset, instead of climbing back and falling again
        val ginger = pets.first { it.spot == app.thematic.character.Spot.APPS }
        assertTrue("stranded while tilted", ginger.stranded && ginger.mode == Mode.PERCH && ginger.act == app.thematic.engine.Act.STUCK)
        repeat(10) { stage.engine.setGravity(0f, 1f) }
        // upright again: the stranded one walks and hops back up to its icon (a real trip, not a teleport)
        var waited = 0
        while (waited < 15000 && !pets.all { it.mode == Mode.PERCH && !it.travel && !it.stranded }) { run(250); waited += 250 }
        run(600)
        assertTrue("everyone settled and visible: " + pets.joinToString { "${it.member.name}:${it.mode}/${it.travel}/${it.vis}" }, pets.all { it.mode == Mode.PERCH && it.vis > 0.99f && !it.stranded })
        assertEquals("back on its icon", ginger.homeX, ginger.x, 3f * dp)

        // swipe to another home page: same grid, other apps. Nobody hides; the icon-sitter rides along in its cell
        val page2 = icons.mapIndexed { i, a -> a.copy(id = "app:q$i", pkg = "q$i", label = "Other $i") }
        val cellX = ginger.homeX; val cellY = ginger.homeY
        val before = "icon=${ginger.iconId} homeId=${ginger.homeId} mode=${ginger.mode} roam=${ginger.roam} x=${ginger.x} homeX=${ginger.homeX} y=${ginger.y} homeY=${ginger.homeY} others=" +
            pets.filter { it !== ginger }.joinToString { "${it.id}:${it.homeSurf}/${it.homeId}/${it.roam}" }
        stage.onScan(AnchorScanner.Result(status(0), true, sb.toInt(), page2, null, true, "launcher"))
        repeat(60) { run(16); assertTrue("nobody hides on a page swipe", pets.none { it.mode == Mode.HIDDEN }) }
        assertTrue(ginger.iconId!!.startsWith("app:q"))
        assertEquals("same cell after a page swipe; before: $before; after: icon=${ginger.iconId} homeX=${ginger.homeX}", cellX, ginger.homeX, 1f); assertEquals(cellY, ginger.homeY, 1f)
        // a page with fewer apps: hop to one of them, still never hidden
        // (a single partial read is not enough: icons get a few reads of grace)
        repeat(4) {
            stage.onScan(AnchorScanner.Result(status(0), true, sb.toInt(), listOf(page2[6].copy(id = "app:z", pkg = "z")), null, true, "launcher"))
            repeat(25) { run(16); assertTrue(pets.none { it.mode == Mode.HIDDEN }) }
        }
        repeat(60) { run(16); assertTrue(pets.none { it.mode == Mode.HIDDEN }) }
        assertEquals("app:z", ginger.iconId)
        stage.stop()
    }
}
