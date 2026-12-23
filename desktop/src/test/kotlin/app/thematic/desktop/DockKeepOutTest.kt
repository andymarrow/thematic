package app.thematic.desktop

import app.thematic.character.Spot
import app.thematic.engine.Mode
import app.thematic.engine.Surf
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Omarchy's dock out along the bottom, the floofs drawn over it: none of them sits in front of its icons
 * ([Desk.keepOut]). One dropped there walks off to the side; walking past is fine.
 */
class DockKeepOutTest {
    @Test
    fun nobodySitsInFrontOfTheDocksIcons() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        // a 1440 x 900 screen, the bar along the top, the dock's 9 icons in the middle of the bottom (504..936), and a
        // slot past each end kept clear
        val keep = Box(456f, 849f, 984f, 900f)
        val d = Desk(
            screen = Box(0f, 0f, 1440f, 900f), scale = 1f, menuBar = 26f, dock = Box(0f, 899f, 1440f, 900f),
            barItems = listOf(
                MenuItem(BarItem.CLOCK, Box(300f, 899f, 360f, 900f)),
                MenuItem(BarItem.WIFI, Box(1240f, 899f, 1270f, 900f)),
                MenuItem(BarItem.BATTERY, Box(1380f, 899f, 1410f, 900f)),
            ),
            trayBelow = true, keepOut = listOf(keep),
        )
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad())
        val dt = 1f / 60f
        fun sitting() = life.engine.pets.filter {
            it.mode == Mode.PERCH && (it.surface == Surf.FLOOR || it.surface == Surf.ICON) && it.x > keep.l && it.x < keep.r
        }.map { "${it.member.name} at ${it.x.toInt()} (${it.surface} ${it.act} meet=${it.meet != null} spot=${it.spot} home=${it.homeSurf}@${it.homeX.toInt()} roam=${it.roam?.let { g -> "${g.surf}@${g.x.toInt()}" }})" }
        repeat(60 * 40) { life.update(d, dt); life.frame(dt) }
        assertTrue(sitting().isEmpty(), "sitting in front of the dock's icons: ${sitting()}")

        // one that roams (with no spot of its own to go back to), put down right in front of them, walks off to a side
        // (waiting, if need be, for one to be sitting down rather than on its way somewhere)
        var wait = 0
        while (wait++ < 60 * 20 && life.engine.pets.none { it.spot == Spot.ROAM && it.mode == Mode.PERCH && it.meet == null }) {
            life.update(d, dt); life.frame(dt)
        }
        val p = life.engine.pets.first { it.spot == Spot.ROAM && it.mode == Mode.PERCH && it.meet == null }
        life.pickUp(p, p.x, p.y)
        for (i in 1..30) { life.dragTo(p, p.x + (720f - p.x) * i / 30f, 700f); life.update(d, dt); life.frame(dt) }
        life.release(p, 0f, 0f)
        var landed = false
        var off = -1
        for (f in 0 until 60 * 45) {
            life.update(d, dt); life.frame(dt)
            if (!landed && p.mode == Mode.PERCH && p.x > keep.l && p.x < keep.r) landed = true
            if (landed && p.x !in keep.l..keep.r && (p.mode == Mode.PERCH || p.mode == Mode.WALK)) { off = f; break }
        }
        println("${p.member.name}: landed in front ${landed}, off after ${off / 60f} s, now ${p.mode} at ${p.x.toInt()}")
        assertTrue(off >= 0 || !landed, "${p.member.name} still in front of the dock's icons: ${p.mode} at ${p.x}")
        repeat(60 * 20) { life.update(d, dt); life.frame(dt) }
        assertTrue(sitting().isEmpty(), "sitting in front of the dock's icons: ${sitting()}")
    }
}
