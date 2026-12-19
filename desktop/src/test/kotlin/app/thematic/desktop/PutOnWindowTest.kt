package app.thematic.desktop

import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A floof carried onto a window's top and let go stays up there a good while (riding the window when it moves),
 * instead of hopping straight back down to its own spot; when the window closes it goes home. Every desktop shares
 * this (the engine), so a Windows screen and a Mac screen are both checked.
 */
class PutOnWindowTest {
    private val notepad = Lab.RWin(21, "Notepad", Box(700f, 300f, 1150f, 620f))

    private fun onWindow(run: Lab.Run, p: Pet) = (p.mode == Mode.PERCH || p.mode == Mode.WALK) && p.surface == Surf.SHELF && p.surfId == "win:21"

    private fun carryOnto(run: Lab.Run, p: Pet, x: Float, y: Float) {
        val sx = p.x; val sy = p.y - run.life.engine.heightOf(p) * 0.5f
        run.life.pickUp(p, sx, sy)
        for (i in 0..48) {
            val u = i / 48f
            run.life.dragTo(p, sx + (x - sx) * u, sy + (y - sy) * u)
            run.go(1f / 60f)
        }
        run.go(0.2f)
        run.life.release(p, 0f, 0f)
    }

    private fun check(run: Lab.Run, label: String) {
        run.go(8f)
        val engine = run.life.engine
        var tries = 0
        val p = run.pets.firstOrNull { engine.idleSitter(it) && it.surface != Surf.SHELF }
            ?: run { while (tries++ < 40 && run.pets.none { engine.idleSitter(it) }) run.go(0.25f); run.pets.first { engine.idleSitter(it) } }
        val win = run.life.world.shelf("win:21")!!.rect
        // held by the middle of its body, feet a little above the window's top
        carryOnto(run, p, win.centerX(), win.top - engine.heightOf(p) * 0.5f - 30f * run.life.world.dp)
        run.go(2f)
        Lab.say("$label: ${p.member.name} (${p.spot}) 2s after: ${p.mode} on ${p.surface} ${p.surfId}")
        assertTrue(onWindow(run, p), "$label: ${p.member.name} landed on the window (${p.mode} ${p.surface} ${p.surfId})")
        // it stays: half a minute later it's still up there (a hop or a turn on the spot is fine)
        var up = 0; var all = 0
        var said = false
        run.go(30f) { if (it.pets.contains(p)) { all++; if (onWindow(it, p) || p.mode == Mode.JUMP) up++ else if (!said) { said = true; Lab.say("  off at %.1fs: ${p.mode} ${p.surface} act ${p.act} travel ${p.travel} roam ${p.roam} home ${p.homeSurf} meet ${p.meet}".format(it.t)) } } }
        Lab.say("$label: on the window ${100 * up / all}% of the next 30 s")
        if (up < all * 0.95f) run.notes.takeLast(40).forEach { Lab.say("  $it") }
        assertTrue(up >= all * 0.95f, "$label: stayed on the window (${100 * up / all}% of 30 s)")
        // picked up again and put on the floor: it lives there now (not back up to the window)
        val wx = p.x
        carryOnto(run, p, wx - 500f * run.life.world.dp, run.life.world.floorY() - engine.heightOf(p) * 0.5f - 10f * run.life.world.dp)
        run.go(4f)
        Lab.say("$label: put on the floor: ${p.mode} on ${p.surface}, home ${p.homeSurf}")
        assertTrue(p.surface != Surf.SHELF && p.homeSurf != Surf.SHELF, "$label: stays off the window once put on the floor")
        // and back onto the window for the rest
        carryOnto(run, p, wx, win.top - engine.heightOf(p) * 0.5f - 30f * run.life.world.dp)
        run.go(2f)
        assertTrue(onWindow(run, p), "$label: back on the window")
        // the window moves: it rides along
        val x0 = p.x
        run.real = listOf(notepad.copy(box = Box(800f, 300f, 1250f, 620f)))
        run.go(1.5f)
        val moved = run.life.world.shelf("win:21")!!.rect.left - win.left
        assertTrue(onWindow(run, p), "$label: still on the moved window")
        assertTrue(abs(p.x - x0 - moved) < 0.3f * moved, "$label: rode along with it (${p.x - x0} px, the window ${moved} px)")
        // closed: down it goes, and home
        run.real = emptyList()
        run.go(20f)
        Lab.say("$label: window closed: ${p.mode} on ${p.surface}, home ${p.homeSurf}")
        assertTrue(p.surface != Surf.SHELF, "$label: off the closed window")
        // back to its own spot (wherever that is by now: the taskbar's battery, the floor, a roamer's next visit)
        assertTrue(p.homeSurf != Surf.SHELF, "$label: no longer living on the closed window")
    }

    @Test
    fun aFloofPutOnAWindowStaysThere() {
        check(Lab.Run(Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f), listOf(notepad), Life.starterSquad()), "Windows")
        repeat(4) { check(Lab.Run(Lab.Pc("1440x900 Mac", 1440, 900, 1f), listOf(notepad), Life.starterSquad(), mac = true), "Mac") }
        Lab.flush("put-on-window")
    }
}
