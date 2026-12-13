package app.thematic

import app.thematic.ui.PreviewClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every preview steps on shared beats, so a page redraws its little scenes together. */
class PreviewClockTest {
    @Test
    fun slowerRatesStepOnFramesTheFasterOnesUse() {
        assertEquals(60, PreviewClock.snap(60)); assertEquals(30, PreviewClock.snap(24)); assertEquals(15, PreviewClock.snap(12))
        // a 120 Hz screen for ten minutes, starting at an odd boot time
        var n = 987_654_321_123L
        val last = IntArray(3) { -1 }.map { Long.MIN_VALUE }.toLongArray()
        val rates = intArrayOf(60, 30, 15)
        var steps15 = 0
        repeat(120 * 600) {
            val stepped = BooleanArray(3) { i -> PreviewClock.slot(n, rates[i]).let { s -> (s != last[i]).also { last[i] = s } } }
            if (stepped[2]) { steps15++; assertTrue("15 fps stepped on a frame 30 fps skipped", stepped[1]) }
            if (stepped[1]) assertTrue("30 fps stepped on a frame 60 fps skipped", stepped[0])
            n += 8_333_333L
        }
        assertTrue("15 fps ran at $steps15 steps in 10 minutes", steps15 in 8990..9010)
    }

    /** A busy scene and a calm one on the same page step on exactly the same frames. */
    @Test
    fun calmAndBusyScenesStepTogether() {
        PreviewClock.reset()
        var n = 123_456_789_000L
        var lastA = Long.MIN_VALUE; var lastB = Long.MIN_VALUE
        var together = 0; var apart = 0
        repeat(60 * 60) { i ->
            // A is busy for a while, then calm; B is always calm
            val a = PreviewClock.slot(n, PreviewClock.rate(n, if (i < 1800) 24 else 12))
            val b = PreviewClock.slot(n, PreviewClock.rate(n, 12))
            val sa = a != lastA; val sb = b != lastB
            lastA = a; lastB = b
            if (sa && sb) together++ else if (sa || sb) apart++
            n += 16_666_667L
        }
        assertTrue("calm and busy scenes step together ($together together, $apart apart)", apart <= 2 && together > 1300)
    }
}
