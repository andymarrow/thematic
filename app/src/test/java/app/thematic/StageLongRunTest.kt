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
import app.thematic.engine.Mode
import app.thematic.system.AnchorScanner
import app.thematic.system.Stage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The phone stays on a long time, the screen goes off, and you come back later: the characters
 * should carry on exactly as before. No fast-forwarded or frozen animations, no flicker, no jumping
 * about, however long the overlay has been running.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class StageLongRunTest {
    private var stage: Stage? = null
    private var clock = 1_000_000_000L
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After fun tidy() {
        stage?.stop()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun frames(ms: Long, every: Long = 16, each: () -> Unit = {}) {
        val l = shadowOf(Looper.getMainLooper())
        var left = ms
        while (left > 0) {
            l.idleFor(Duration.ofMillis(every)); left -= every
            clock += every * 1_000_000L + (if (every == 16L) 666_667L else 0L)
            stage?.frameAt(clock)
            each()
        }
    }

    private fun home(stage: Stage) {
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val w = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(w - 40 * dp, sb * 0.3f, w - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(w - 80 * dp, sb * 0.3f, w - 64 * dp, sb * 0.7f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(w - 60 * dp, sb * 0.3f, w - 46 * dp, sb * 0.7f)),
        )
        val icons = (0 until 8).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 480 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i:$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
    }

    private fun broadcast(action: String) {
        ctx.sendBroadcast(Intent(action))
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun comesBackCalmAfterALongTime() {
        Store.init(ctx)
        Store.wearPack("midnight")
        Store.update { it.copy(atHome = app.thematic.engine.AtHome.SPOTS, live = true) }
        val s = Stage(ctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        s.manualFrames = true
        stage = s
        s.start()
        home(s)
        frames(6000)

        // days of screen-on time later (the service has been up since the last update)
        s.engine.fastForward(4 * 24 * 3600.0)
        frames(3000)

        // screen off for an hour, then on, locked, and unlocked
        val km = ctx.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        broadcast(Intent.ACTION_SCREEN_OFF)
        shadowOf(km).setKeyguardLocked(true)
        frames(2000)
        clock += 3600L * 1_000_000_000L
        broadcast(Intent.ACTION_SCREEN_ON)
        frames(1500)
        shadowOf(km).setKeyguardLocked(false)
        broadcast(Intent.ACTION_USER_PRESENT)
        home(s)

        // now watch closely for 20 seconds
        val dp = s.world.dp
        val pets = s.engine.pets
        val modeFlips = IntArray(pets.size)
        val visFlips = IntArray(pets.size)
        val jumps = IntArray(pets.size)
        val lastMode = pets.map { it.mode }.toMutableList()
        val lastVisUp = BooleanArray(pets.size) { true }
        val lastVis = pets.map { it.vis }.toFloatArray()
        val lastX = pets.map { it.x }.toFloatArray(); val lastY = pets.map { it.y }.toFloatArray()
        var t0 = s.engine.time; var steps0 = s.engine.steps
        var stalls = 0; var animated = 0f; var real = 0f; var frameNo = 0
        frames(20_000) {
            frameNo++
            val t = s.engine.time
            if (frameNo > 60) {             // first second: let them settle in after unlocking
                val d = (t - t0).let { if (it < -1000f) it + 3600f else it }   // the hourly wrap
                // resting characters run at 24 fps, so not every display frame steps the world
                if (s.engine.steps != steps0 && d <= 0f) stalls++
                animated += d; real += 1f / 60f
            }
            t0 = t; steps0 = s.engine.steps
            pets.forEachIndexed { i, p ->
                if (p.mode != lastMode[i]) { modeFlips[i]++; lastMode[i] = p.mode }
                val up = p.vis >= lastVis[i]
                if (abs(p.vis - lastVis[i]) > 0.001f && up != lastVisUp[i]) { visFlips[i]++; lastVisUp[i] = up }
                lastVis[i] = p.vis
                if (p.mode != Mode.HIDDEN && hypot(p.x - lastX[i], p.y - lastY[i]) > 40f * dp) jumps[i]++
                lastX[i] = p.x; lastY[i] = p.y
            }
        }
        val rate = animated / real
        println("LONGRUN clock rate=${"%.3f".format(rate)} stalls=$stalls modeFlips=${modeFlips.toList()} visFlips=${visFlips.toList()} jumps=${jumps.toList()} vis=${pets.map { "%.2f".format(it.vis) }} modes=${pets.map { it.mode }}")
        assertTrue("animations run at real speed after days on ($rate)", rate in 0.95f..1.05f)
        assertTrue("animations never freeze ($stalls stalled frames)", stalls == 0)
        assertTrue("nobody flickers in and out (${visFlips.toList()})", visFlips.all { it <= 2 })
        assertTrue("nobody teleports about (${jumps.toList()})", jumps.all { it <= 1 })
        assertTrue("everyone is back (${pets.map { it.vis }})", pets.all { it.vis > 0.95f })
    }
}
