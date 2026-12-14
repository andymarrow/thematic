package app.thematic

import app.thematic.core.Diag
import app.thematic.core.SlowWatch
import app.thematic.core.StaleWatch
import app.thematic.core.StallWindow
import app.thematic.ui.PreviewClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** The app looking after itself: when it decides something is wrong, and what it keeps for the report. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HealthTest {
    @Test fun oneSlowMomentIsNotTrouble() {
        val w = StallWindow()
        assertFalse(w.add(1_000, 900))
        assertFalse(w.add(9_000, 1_200))
        // a heavy screen now and then, minutes apart, never adds up
        var t = 60_000L
        repeat(20) { assertFalse(w.add(t, 2_500)); t += 45_000 }
    }

    @Test fun heldUpAgainAndAgainIsTrouble() {
        val w = StallWindow()
        assertFalse(w.add(1_000, 2_000))
        assertFalse(w.add(6_000, 2_000))
        assertTrue(w.add(11_000, 2_500))
    }

    @Test fun aScreenThatKeepsChangingIsFine() {
        val s = StaleWatch()
        var level = 200
        repeat(500) { level = if (level >= 212) 200 else level + 6; assertFalse(s.seen(level)) }
    }

    @Test fun aStuckScreenIsNoticedOnTheThirdLook() {
        val s = StaleWatch()
        for (l in intArrayOf(200, 206, 212, 200, 206)) assertFalse(s.seen(l))
        assertFalse(s.seen(206)); assertFalse(s.seen(206))
        assertTrue(s.seen(207))
    }

    @Test fun oneMissedLookIsForgiven() {
        val s = StaleWatch()
        for (l in intArrayOf(200, 206, 206, 212, 200, 200, 200, 206)) assertFalse(s.seen(l))
    }

    @Test fun aPhoneWhereTheDotNeverReadsBackIsLeftAlone() {
        // some screens might not hand the colour back faithfully: then the watch never fires at all
        val s = StaleWatch()
        repeat(200) { assertFalse(s.seen(31)) }
    }

    @Test fun slowDrawingIsLookedAtThenRepairedOnlyIfItLasts() {
        val w = SlowWatch()
        var t = 0L
        fun run(seconds: Int, tookMs: Long): List<Int> {
            val out = ArrayList<Int>()
            repeat(seconds * 10) { t += 100_000_000L; val r = w.add(t, tookMs * 1_000_000L); if (r != 0) out += r }
            return out
        }
        // quick frames, for as long as you like: nothing
        assertTrue(run(120, 9).isEmpty())
        // one bad stretch: a look, no repair
        assertEquals(listOf(1), run(6, 120))
        assertTrue(run(30, 9).isEmpty())
        // bad for twenty seconds on end: a look, then a repair
        assertEquals(listOf(1, 2), run(21, 120))
    }

    @Test fun aFewSlowFramesAmongQuickOnesAreNothing() {
        val w = SlowWatch()
        var t = 0L
        repeat(3000) { i -> t += 33_000_000L; assertEquals(0, w.add(t, if (i % 5 == 0) 90_000_000L else 8_000_000L)) }
    }

    @Test fun keptLinesSurviveAndTheFileStaysSmall() {
        val dir = File(System.getProperty("java.io.tmpdir"), "floofs-health-${System.nanoTime()}").apply { mkdirs() }
        val f = File(dir, "report.txt")
        repeat(3_000) { Diag.append(f, "12-14 10:00:00 0.8.3  app held up ${500 + it} ms in Somewhere.doing:12\n") }
        assertTrue("file grew to ${f.length()}", f.length() < 45_000)
        val text = f.readText()
        assertTrue(text.endsWith("held up 3499 ms in Somewhere.doing:12\n"))
        assertTrue("starts on a whole line", text.startsWith("12-14 "))
        Diag.attach(dir, "0.8.3")
        Diag.keep("repair: screen rebuilt (test)")
        Diag.flush()
        assertTrue(Diag.report("header").contains("kept:"))
        assertTrue(Diag.report("header").trimEnd().endsWith("repair: screen rebuilt (test)"))
        dir.deleteRecursively()
    }

    @Test fun previewsEaseOffWhenNobodyTouchesAndComeStraightBack() {
        PreviewClock.reset()
        var n = 1_000_000_000L
        fun run(seconds: Int) { repeat(seconds * 60) { n += 16_666_667L; PreviewClock.frame(n) } }
        run(40); assertEquals(30, PreviewClock.cap)
        run(10); assertEquals(15, PreviewClock.cap)
        PreviewClock.touch(); run(1); assertEquals(30, PreviewClock.cap)
        run(44); assertEquals(30, PreviewClock.cap)
        run(2); assertEquals(15, PreviewClock.cap)
        PreviewClock.reset()
    }
}
