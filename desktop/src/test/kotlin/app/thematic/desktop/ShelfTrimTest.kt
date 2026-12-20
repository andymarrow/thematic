package app.thematic.desktop

import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * A window's top that only partly can be sat on (the rest behind a window in front, as Hyprland and niri report it):
 * when only that free part changes, the window didn't move, so nobody on it moves with it. One still on the free
 * part stays put; one now behind the window in front walks back onto the free part, or hops down when there's no
 * room for them there. When the window really moves, they ride along as before.
 */
class ShelfTrimTest {
    private fun run(life: Life, d: Desk, seconds: Float, each: (() -> Unit)? = null) {
        var t = 0f; val dt = 1f / 60f
        while (t < seconds) { life.update(d, dt); life.frame(dt); each?.invoke(); t += dt }
    }

    /** One floof sitting on Safari's top (140..980 at 160 points, behind Notes) at about [xPts], its place for now. */
    private fun sitAt(xPts: Float): Triple<Life, Desk, Pet> {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeMac.desk()
        life.update(d, 0.016f)
        // (one of the starter squad's roamers: the others have their own spot on the bar)
        life.setSquad(Life.starterSquad().filter { it.name == "Tofu" })
        run(life, d, 2f)
        val p = life.engine.pets.first()
        var tries = 0
        while (!life.engine.leapOnto(p, "win:12", xPts * d.scale) && tries++ < 40) run(life, d, 0.25f)
        run(life, d, 2.5f)
        assertEquals(Surf.SHELF, p.surface, "on Safari (${p.mode} at ${p.x / d.scale})")
        assertTrue(abs(p.x / d.scale - xPts) < 40f, "where it leapt: ${p.x / d.scale}")
        return Triple(life, d, p)
    }

    /** The desk with Safari's free part of its top [l]..[r] (the whole window still where it was). */
    private fun trimmed(d: Desk, l: Float, r: Float): Desk {
        val win = d.windows[1]
        return FakeMac.desk(listOf(d.windows[0], win.copy(box = win.box.copy(l = l, r = r), frame = win.box)))
    }

    @Test
    fun onTheFreePartNobodyMoves() {
        // the left of Safari's top now behind a window in front: the floof on the rest stays exactly where it was
        for (x in listOf(640f, 834f)) {
            val (life, d, p) = sitAt(x)
            val x0 = p.x
            run(life, trimmed(d, 440f, 980f), 0.5f)
            assertEquals(Surf.SHELF, p.surface, "at $x: still on Safari (${p.mode})")
            assertTrue(abs(p.x - x0) < 1f, "at $x: didn't move (${x0 / d.scale} -> ${p.x / d.scale})")
            // and back to the whole top: still nothing moves
            run(life, d, 0.5f)
            assertTrue(abs(p.x - x0) < 1f, "at $x, whole top again: didn't move (${x0 / d.scale} -> ${p.x / d.scale})")
        }
    }

    @Test
    fun behindTheWindowInFrontTheyWalkBackOrHopDown() {
        // the right of Safari's top now behind a window in front, the floof just inside that part: no jump, it walks
        // onto the free part and stays on Safari
        // (the free part ends 8 points left of wherever it landed: only just inside the covered part)
        val (life, d, p) = sitAt(650f)
        val edge = p.x / d.scale - 8f
        val t = trimmed(d, 140f, edge)
        var last = p.x; var biggest = 0f
        run(life, t, 3f) { biggest = maxOf(biggest, abs(p.x - last)); last = p.x }
        assertEquals(Surf.SHELF, p.surface, "still on Safari (${p.mode})")
        assertTrue(p.x / d.scale < edge, "on the free part: ${p.x / d.scale} (ends at $edge)")
        assertTrue(biggest < 30f * d.scale, "walked, didn't jump: biggest step ${biggest / d.scale} points")
        // its home there is on the free part too
        if (p.homeSurf == Surf.SHELF) assertTrue(p.homeX / d.scale < edge, "home on the free part: ${p.homeX / d.scale}")
        // well inside the covered part (walking out would cross the window in front): it hops down instead
        val (life3, d3, w) = sitAt(860f)
        run(life3, trimmed(d3, 140f, 640f), 1.5f)
        assertTrue(!(w.surface == Surf.SHELF && w.surfId == "win:12" && w.x / d3.scale > 640f), "not left over the window in front (${w.mode} ${w.surface} ${w.surfId} at ${w.x / d3.scale})")
        assertTrue(w.surfId != "win:12" || w.mode != Mode.WALK, "didn't walk across under the window in front (${w.mode} ${w.surface})")
        // too little left free to sit on (under 160 points, no seat at all): it hops down (onto Notes, below, or the
        // floor)
        val (life2, d2, q) = sitAt(860f)
        run(life2, trimmed(d2, 900f, 980f), 1.5f)
        assertTrue(!(q.surface == Surf.SHELF && q.surfId == "win:12"), "off Safari (${q.mode} ${q.surface} ${q.surfId})")
    }

    @Test
    fun whenTheWindowMovesTheyRideAlong() {
        // a real move: the whole window and its free top 60 points right, the floof with it
        val (life, d, p) = sitAt(600f)
        val x0 = p.x
        val win = d.windows[1]
        val moved = win.box.copy(l = win.box.l + 60f, r = win.box.r + 60f)
        life.update(FakeMac.desk(listOf(d.windows[0], win.copy(box = moved))), 1f / 60f)
        assertEquals(60f * d.scale, p.x - x0, 1f)
        // and moved with only part of its top free: by the window's move, not the free part's
        val (life2, d2, q) = sitAt(600f)
        val y0 = q.x
        life2.update(FakeMac.desk(listOf(d2.windows[0], win.copy(box = moved.copy(l = moved.l + 200f), frame = moved))), 1f / 60f)
        assertEquals(60f * d2.scale, q.x - y0, 1f)
    }
}
