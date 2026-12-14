package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.character.Packs
import app.thematic.engine.Engine
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Leaves the app open on every screen for minutes of simulated time, like someone who walks away
 * from their phone, and checks that nothing piles up: engines, steps per frame, memory, frame cost.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class SoakTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val log = StringBuilder()
    private var simMs = 0L
    private var bmp: Bitmap? = null

    private fun say(s: String) { log.appendLine(s); println(s) }

    /** Run [ms] of frames, drawing the whole window every frame like the real phone does. */
    private fun run(ms: Long, draw: Boolean = true): Long {
        val t0 = System.nanoTime()
        var left = ms
        while (left > 0) {
            rule.mainClock.advanceTimeBy(16)
            if (draw) {
                val v = rule.activity.window.decorView
                val b = bmp ?: Bitmap.createBitmap(v.width / 3, v.height / 3, Bitmap.Config.ARGB_8888).also { bmp = it }
                val c = android.graphics.Canvas(b); c.scale(1 / 3f, 1 / 3f); v.draw(c)
            }
            left -= 16; simMs += 16
        }
        return (System.nanoTime() - t0) / 1_000_000
    }

    private fun heapMb(): Long {
        repeat(3) { System.gc(); Thread.sleep(30) }
        val r = Runtime.getRuntime()
        return (r.totalMemory() - r.freeMemory()) / (1024 * 1024)
    }

    /** Engines that are on screen right now advance with the clock; one stepped twice a frame races ahead. */
    private fun checkEngines(where: String, before: Map<Engine, Pair<Long, Double>>, simSpan: Float) {
        val now = synchronized(Engine.alive) { Engine.alive.keys.toList() }
        for (e in now) {
            val (s0, t0) = before[e] ?: continue
            val steps = e.steps - s0
            val frames = simSpan * 60f
            if (steps > 0) {
                say("  $where engine ${e.pets.joinToString { it.id.substringAfter('.') }}: ${steps} steps in ${frames.toInt()} frames, time +${"%.1f".format(e.clock - t0)}s")
                assertTrue("$where: an engine stepped ${steps} times in ${frames.toInt()} frames (racing)", steps <= frames * 1.1f + 2)
                // Cards in a list rest once they're drawn and only wake for a turn or a touch: they step in
                // spurts on purpose. Slow motion is a step that moves less time than the frame it's drawn in.
                if (steps >= frames * 0.5f) assertTrue("$where: an engine fell behind the clock (slow motion): +${e.clock - t0}s in ${simSpan}s", e.clock - t0 >= simSpan * 0.8f)
                else assertTrue("$where: an engine moved in slow motion while awake: +${e.clock - t0}s in $steps steps", (e.clock - t0) / steps >= 0.8 / 60)
            }
        }
    }

    private fun snapshot() = synchronized(Engine.alive) { Engine.alive.keys.associateWith { it.steps to it.clock } }

    private fun stay(where: String, seconds: Int) {
        val blocks = seconds / 30
        val costs = ArrayList<Long>()
        val snap = snapshot()
        repeat(blocks) { costs += run(30_000) }
        checkEngines(where, snap, seconds.toFloat())
        say("$where: ms per 30s block ${costs.joinToString()} | engines alive ${Engine.aliveCount()} | heap ${heapMb()} MB")
        if (costs.size >= 4) {
            val first = costs.take(2).average(); val last = costs.takeLast(2).average()
            assertTrue("$where gets slower the longer it stays open (${first.toInt()} → ${last.toInt()} ms)", last < first * 1.6 + 200)
        }
    }

    private fun tab(label: String) { rule.onAllNodesWithContentDescription(label).onFirst().performClick(); run(1500) }

    @Test
    fun leftOpenForAWhile() {
        Store.init(rule.activity)
        val pack = Packs.byId("midnight")!!
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", live = false, packId = pack.id, squad = pack.members.map { m -> SquadSlot(m.id, m.spot) }) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        run(3000)
        val heap0 = heapMb()
        say("start: engines alive ${Engine.aliveCount()} | heap $heap0 MB")

        stay("Packs", 180)
        tab("Squad"); stay("Squad", 180)
        tab("Care"); stay("Care", 120)
        tab("Settings"); stay("Settings", 120)
        tab("Packs")
        rule.onAllNodesWithText("Midnight Mews", substring = true).onFirst().performClick(); run(2500)
        stay("Pack page", 180)
        rule.activity.onBackPressedDispatcher.onBackPressed(); run(2000)
        // go round the tabs a few times: nothing should pile up
        repeat(4) { tab("Squad"); tab("Care"); tab("Settings"); tab("Packs") }
        stay("Packs again", 120)

        val heap1 = heapMb()
        val alive = Engine.aliveCount()
        say("end: engines alive $alive | heap $heap1 MB (started at $heap0 MB) | simulated ${simMs / 1000}s")
        File(dir, "soak.txt").writeText(log.toString())
        assertTrue("engines pile up: $alive alive", alive < 40)
        assertTrue("memory grows: $heap0 → $heap1 MB", heap1 < heap0 + 60)
    }
}
