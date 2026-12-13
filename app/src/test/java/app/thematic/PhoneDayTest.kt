package app.thematic

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.RectF
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import app.thematic.core.Store
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Mode
import app.thematic.engine.Perch
import app.thematic.engine.PhoneEvent
import app.thematic.system.AnchorScanner
import app.thematic.system.Bridge
import app.thematic.system.Stage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Out on a real phone, all day: what people actually do while the squad is out. Every frame is
 * watched for things a person would call a glitch (someone jumping across the screen, flickering in
 * and out, broken positions), and after each step everyone has to settle back where they live.
 * Also checks the frame rhythm is even at 60, 90 and 120 Hz.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class PhoneDayTest {
    private var stage: Stage? = null
    private var clock = 1_000_000_000L
    private var vsync = 16_666_667L
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val log = mutableListOf<String>()

    @After fun tidy() {
        stage?.stop()
        shadowOf(Looper.getMainLooper()).idle()
        Store.update { it.copy(atHome = AtHome.SPOTS, batterySaver = false, scale = 1f, disabled = emptySet(), nightMode = true) }
    }

    // ------------------------------------------------------------------ the watcher

    private val lastX = HashMap<String, Float>()
    private val lastY = HashMap<String, Float>()
    private val lastVis = HashMap<String, Float>()
    private val lastHow = HashMap<String, String>()
    private val visUp = HashMap<String, Boolean>()
    private val flips = HashMap<String, Int>()
    private val jumps = mutableListOf<String>()
    private var broken = 0
    private var phase = ""

    private fun watch(s: Stage) {
        val dp = s.world.dp
        for (p in s.engine.pets) {
            if (p.x.isNaN() || p.y.isNaN() || p.vis.isNaN() || p.size.isNaN()) broken++
            val seen = p.mode != Mode.HIDDEN && p.vis > 0.3f && !s.world.hideAll
            val px = lastX[p.id]; val py = lastY[p.id]
            if (px != null && py != null && seen && p.mode != Mode.DRAG && hypot(p.x - px, p.y - py) > 40f * dp)
                jumps += "$phase: ${p.member.name} jumped ${(hypot(p.x - px, p.y - py) / dp).toInt()}dp (${lastHow[p.id]} -> ${p.mode} ${p.surface}) ${(px / dp).toInt()},${(py / dp).toInt()} -> ${(p.x / dp).toInt()},${(p.y / dp).toInt()}"
            lastX[p.id] = p.x; lastY[p.id] = p.y; lastHow[p.id] = "${p.mode} ${p.surface}"
            val v0 = lastVis[p.id]
            if (v0 != null && abs(p.vis - v0) > 0.002f) {
                val up = p.vis > v0
                if (visUp[p.id] != null && visUp[p.id] != up) flips[p.id] = (flips[p.id] ?: 0) + 1
                visUp[p.id] = up
            }
            lastVis[p.id] = p.vis
        }
    }

    private fun frames(ms: Long, each: () -> Unit = {}) {
        val l = shadowOf(Looper.getMainLooper())
        var left = ms * 1_000_000L
        while (left > 0) {
            l.idleFor(Duration.ofNanos(vsync)); left -= vsync
            clock += vsync
            stage?.frameAt(clock)
            stage?.let { watch(it) }
            each()
        }
    }

    /** Wait (up to [maxMs]) until everyone is back where they live, sitting still and fully there. */
    private fun settle(s: Stage, maxMs: Long = 12_000): Boolean {
        var t = 0L
        val dp = s.world.dp
        while (t < maxMs) {
            frames(100); t += 100
            if (s.engine.meet == null && s.engine.pets.all {
                    it.mode == Mode.PERCH && !it.travel && it.vis >= 0.99f && it.homeValid &&
                        hypot(it.x - it.homeX, it.y - it.homeY) < 12f * dp
                }) { log += "$phase: settled in ${t}ms"; return true }
        }
        log += "$phase: NOT settled after ${maxMs}ms: " + s.engine.pets.joinToString { "${it.member.name}/${it.mode}${if (it.travel) "T" else ""}/vis${(it.vis * 100).toInt()}/${(hypot(it.x - it.homeX, it.y - it.homeY) / dp).toInt()}dp" }
        return false
    }

    private fun allGone(s: Stage) = s.engine.pets.all { it.mode == Mode.HIDDEN || it.vis < 0.05f }

    private fun waitGone(s: Stage, maxMs: Long = 2000): Boolean {
        var t = 0L
        while (t < maxMs) { frames(50); t += 50; if (allGone(s)) { log += "$phase: gone in ${t}ms"; return true } }
        log += "$phase: still showing after ${maxMs}ms: " + s.engine.pets.joinToString { "${it.member.name}/${it.mode}/vis${(it.vis * 100).toInt()}" }
        return false
    }

    // ------------------------------------------------------------------ the phone

    private fun status(s: Stage): List<Anchor> {
        val dp = s.world.dp; val sb = s.profile.statusBarPx.toFloat(); val w = s.world.width
        return listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(w - 40 * dp, sb * 0.3f, w - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(w - 80 * dp, sb * 0.3f, w - 64 * dp, sb * 0.7f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(w - 60 * dp, sb * 0.3f, w - 46 * dp, sb * 0.7f)),
        )
    }

    private fun icons(s: Stage, page: Int, shift: Float = 0f): List<Anchor> {
        val dp = s.world.dp
        return (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp + shift; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:pg$page-$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "pkg.page$page.app$i", "App $i")
        }
    }

    private fun home(s: Stage, page: Int = 0, shade: Boolean = false, keyboard: Int? = null) {
        s.onScan(AnchorScanner.Result(status(s), true, s.profile.statusBarPx, icons(s, page), keyboard, true, "launcher", shade))
    }

    private fun inApp(s: Stage, pkg: String) {
        s.onForeground(pkg)
        s.onScan(AnchorScanner.Result(status(s), true, s.profile.statusBarPx, emptyList(), null, false, pkg))
    }

    private fun broadcast(action: String) {
        ctx.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun newStage(): Stage {
        val s = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        s.manualFrames = true
        s.isLaunchable = { true }
        s.isHome = { it == "launcher" }
        stage = s
        s.start()
        s.world.knowsForeground = true
        s.engine.spontaneousMeets = false // visits on their own would make "settled" a moving target
        return s
    }

    // ------------------------------------------------------------------ the day

    @Test
    fun aDayOnThePhone() {
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(atHome = AtHome.SPOTS, live = true, hideOnLockScreen = false, inApps = app.thematic.engine.InApps.HIDE, batterySaver = false, scale = 1f) }
        val s = newStage()
        val results = LinkedHashMap<String, Boolean>()
        fun step(name: String, ok: () -> Boolean) { phase = name; results[name] = ok() }

        step("morning: home screen") { home(s); settle(s) }
        step("swipe to the next page") {
            val dp = s.world.dp
            for (k in 1..6) { s.onScan(AnchorScanner.Result(status(s), true, s.profile.statusBarPx, icons(s, 0, -k * 60f * dp), null, true, "launcher")); frames(48) }
            home(s, page = 1)
            settle(s)
        }
        step("open WhatsApp") { inApp(s, "com.whatsapp"); waitGone(s) }
        step("back home") { home(s, page = 1); settle(s) }
        step("pull down the shade") { home(s, page = 1, shade = true); waitGone(s) }
        step("shade back up") { home(s, page = 1); settle(s) }
        step("search with the keyboard") {
            home(s, page = 1, keyboard = (s.world.height * 0.62f).toInt()); frames(3000)
            home(s, page = 1); frames(1000); settle(s)
        }
        step("a message comes in") { s.onNotification("com.whatsapp", false); frames(1500); settle(s, 15_000) }
        step("plug in to charge") { s.event(PhoneEvent.PowerConnected); frames(1500); settle(s, 15_000) }
        step("shake the phone") { s.event(PhoneEvent.Shake); frames(1500); settle(s, 25_000) }
        step("turn sideways for a video") {
            RuntimeEnvironment.setQualifiers("+land")
            s.onConfigurationChanged(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            waitGone(s)
        }
        step("back upright") {
            RuntimeEnvironment.setQualifiers("+port")
            s.onConfigurationChanged(); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(500))
            home(s, page = 1)
            settle(s, 15_000)
        }
        step("battery saver on") { Store.update { it.copy(batterySaver = true) }; frames(2000); settle(s) }
        step("make them bigger") { Store.update { it.copy(scale = 1.4f, batterySaver = false) }; frames(1000); settle(s) }
        step("free roam for a while") { Store.update { it.copy(atHome = AtHome.FREE) }; frames(30_000); true }
        step("back to their spots") { Store.update { it.copy(atHome = AtHome.SPOTS) }; settle(s, 25_000) }
        step("pick another pack") { Store.wearPack("heroes"); frames(1500); home(s, page = 1); settle(s, 15_000) }
        step("get together from the app") {
            Store.appInFront.value = true; frames(800)
            Bridge.poke(app.thematic.ui.togetherPoke())
            Store.appInFront.value = false; home(s, page = 1)
            var met = false
            frames(8000) { if (s.engine.meet != null) met = true }
            met && settle(s, 40_000)
        }
        step("screen off for the night, then unlock") {
            val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            broadcast(Intent.ACTION_SCREEN_OFF); shadowOf(km).setKeyguardLocked(true)
            frames(1000)
            clock += 8L * 3600L * 1_000_000_000L
            broadcast(Intent.ACTION_SCREEN_ON); frames(1000)
            shadowOf(km).setKeyguardLocked(false); broadcast(Intent.ACTION_USER_PRESENT)
            home(s, page = 1)
            settle(s)
        }

        println("DAY " + log.joinToString("\nDAY "))
        println("DAY jumps: ${jumps.take(12)}")
        println("DAY flicker: ${flips.filterValues { it > 0 }}")
        println("DAY results: $results")
        assertEquals("positions never break", 0, broken)
        assertTrue("every step ends with everyone where they belong: ${results.filterValues { !it }.keys}", results.values.all { it })
        assertTrue("nobody jumps across the screen: ${jumps.take(5)}", jumps.isEmpty())
        // a fade can turn round a few times in a day (hide, show, hide...), never flicker on and off
        val flickery = flips.filterValues { it > 24 }
        assertTrue("nobody flickers: $flickery", flickery.isEmpty())
    }

    // ------------------------------------------------------------------ the rhythm

    /** Frames at an even beat whatever the screen: no 2-3-2-3 judder, moving at full speed, resting calmer. */
    @Test
    fun evenRhythmAtAnyRefreshRate() {
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(atHome = AtHome.SPOTS, live = true, batterySaver = false, scale = 1f) }
        val report = StringBuilder()
        // one character, so "nothing going on" really happens now and then
        val mochi = app.thematic.character.Packs.member("midnight.mochi")!!
        Store.update { it.copy(squad = listOf(app.thematic.core.SquadSlot(mochi.id, app.thematic.character.Spot.BATTERY))) }
        for (hz in listOf(60, 90, 120)) {
            vsync = 1_000_000_000L / hz
            val s = newStage()
            home(s)
            settle(s)
            // resting with nothing else going on (no little stretches or dances, nobody asleep): breathing only
            Store.update { it.copy(disabled = app.thematic.engine.Act.entries.toSet(), nightMode = false) }
            s.event(PhoneEvent.Night(false))
            frames(4000)
            val rest = gaps(s, 6000)
            if (rest.first.isEmpty()) println("CALM? fx/acts: " + s.engine.pets.joinToString { "${it.member.name}:${it.mode}/${it.act}/vis${it.vis}" } + " busy=${s.engine.isBusy()}")
            Store.update { it.copy(disabled = emptySet()) }
            // moving: someone being dragged around
            val p = s.engine.pets.first { it.perch == Perch.HANG }
            s.engine.pickUp(p, p.x, p.y)
            var k = 0
            val move = gaps(s, 3000) { k++; s.engine.dragTo(p, s.world.width / 2f + 120f * s.world.dp * kotlin.math.sin(k / 20f), s.world.height * 0.4f) }
            s.engine.release(p, 0f, 0f)
            val calm = rest.first; val busy = rest.second + move.second
            report.append("${hz}Hz calm gaps=$calm busy gaps=$busy\n")
            if (calm.values.sum() >= 10) {
                val usual = calm.filterValues { it * 10 >= calm.values.sum() }.keys
                assertTrue("$hz Hz calm: one even beat $calm", usual.size == 1)
                assertTrue("$hz Hz calm: about 24-30 fps (${hz / usual.first()})", hz / usual.first() in 20..31)
            }
            assertTrue("$hz Hz moving: one even beat $busy", busy.keys.size == 1)
            assertTrue("$hz Hz moving: full speed (${hz / busy.keys.first()} fps)", hz / busy.keys.first() >= 55)
            s.stop(); shadowOf(Looper.getMainLooper()).idle(); stage = null
        }
        println("RHYTHM\n$report")
    }

    /**
     * Gaps (in display frames) between world steps over [ms]: (while calm, while busy), each a count per
     * gap size. Gaps that straddle a change between calm and busy don't count.
     */
    private fun gaps(s: Stage, ms: Long, each: () -> Unit = {}): Pair<Map<Int, Int>, Map<Int, Int>> {
        var steps0 = s.engine.steps
        var since = 0
        val calm = HashMap<Int, Int>(); val busy = HashMap<Int, Int>()
        var lastBusy: Boolean? = null
        frames(ms) {
            each()
            since++
            if (s.engine.steps != steps0) {
                val b = s.engine.isBusy()
                if (lastBusy == b) (if (b) busy else calm).merge(since, 1, Int::plus)
                lastBusy = b
                since = 0; steps0 = s.engine.steps
            }
        }
        return calm to busy
    }
}
