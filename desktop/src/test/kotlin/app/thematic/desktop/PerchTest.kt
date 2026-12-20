package app.thematic.desktop

import app.thematic.engine.Mode
import app.thematic.engine.Surf
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A window tiled right under the bar (Hyprland, niri): only the bar's height above its top. A floof perched there
 * sits small enough that its ears and hat stay on the screen.
 */
class PerchTest {
    @Test
    fun aFloofPerchedUnderTheBarIsSmall() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = Desk(
            screen = Box(0f, 0f, 1440f, 900f), scale = 1f, menuBar = 26f, dock = Box(0f, 899f, 1440f, 900f),
            windows = listOf(Win(1, "kitty", Box(300f, 36f, 900f, 880f), room = 36f)), trayBelow = true,
        )
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad())
        val dt = 1f / 60f
        repeat(300) { life.update(d, dt); life.frame(dt) }
        val p = life.engine.pets.first { life.engine.idleSitter(it) }
        val big = life.engine.heightOf(p)
        assertTrue(life.engine.leapOnto(p, "win:1", 600f), "leapt onto the window")
        repeat(600) { life.update(d, dt); life.frame(dt) }
        println("perched: ${p.mode} on ${p.surface} at y ${p.y}, height ${life.engine.heightOf(p)} (was $big)")
        assertTrue(p.surface == Surf.SHELF && (p.mode == Mode.PERCH || p.mode == Mode.WALK), "on the window: ${p.mode} ${p.surface}")
        assertTrue(life.engine.heightOf(p) * 1.6f <= 36f + 1f, "small enough for the room above: ${life.engine.heightOf(p)} (was $big)")
        assertTrue(p.y - life.engine.heightOf(p) * 1.6f >= -1f, "its head on the screen")
    }
}
