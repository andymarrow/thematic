package app.thematic

import app.thematic.engine.roomOnFloor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

/**
 * Personal space on the floor. Each perched character asks every frame where it should sit; the answer
 * must stay put once given, or a character squeezed between two others shuffles between them (turning
 * round several times a second: one of the "everyone's going crazy" moments with a big squad).
 */
class FloorRoomTest {
    @Test
    fun askingAgainGivesTheSameSpot() {
        val r = Random(7)
        val at = FloatArray(8); val need = FloatArray(8)
        var moved = 0
        repeat(20_000) {
            val n = 1 + r.nextInt(7)
            val lo = 40f; val hi = 1040f
            for (i in 0 until n) { at[i] = lo + r.nextFloat() * (hi - lo); need[i] = 90f + r.nextFloat() * 120f }
            val x = lo + r.nextFloat() * (hi - lo)
            val a = roomOnFloor(x, at, need, n, lo, hi)
            val b = roomOnFloor(a, at, need, n, lo, hi)
            assertEquals("from $x with ${at.take(n)}", a, b, 0f)
            assertTrue(a in lo..hi || a == x)
            if (a != x) moved++
        }
        assertTrue("it does make room when someone's in the way ($moved)", moved > 1000)
    }

    @Test
    fun freeFloorStaysWhereItIs() {
        val at = floatArrayOf(200f, 600f); val need = floatArrayOf(100f, 100f)
        assertEquals(400f, roomOnFloor(400f, at, need, 2, 40f, 1040f), 0f)
    }

    @Test
    fun squeezedInWithNoGapStaysSnug() {
        // a wall on each side and two friends filling the floor: nowhere free, so no shuffling at all
        val at = floatArrayOf(100f, 220f); val need = floatArrayOf(110f, 110f)
        val x = roomOnFloor(160f, at, need, 2, 60f, 260f)
        assertEquals(160f, x, 0f)
        assertEquals(160f, roomOnFloor(x, at, need, 2, 60f, 260f), 0f)
    }

    @Test
    fun movesToTheNearestFreeSide() {
        val at = floatArrayOf(500f); val need = floatArrayOf(100f)
        assertEquals(600f, roomOnFloor(520f, at, need, 1, 40f, 1040f), 0f)
        assertEquals(400f, roomOnFloor(480f, at, need, 1, 40f, 1040f), 0f)
        assertTrue(abs(roomOnFloor(500f, at, need, 1, 40f, 1040f) - 500f) == 100f)
    }
}
