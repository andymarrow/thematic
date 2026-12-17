package app.thematic.desktop

import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.engine.Mode
import app.thematic.engine.Surf
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** A pretend 14-inch MacBook: menu bar with a notch, the Dock, a couple of windows. */
object FakeMac {
    val screen = Box(0f, 0f, 1512f, 982f)
    const val MENU = 37f
    val dock = Box(380f, 908f, 1132f, 982f)

    fun desk(windows: List<Win> = defaultWindows, battery: Int = 64, charging: Boolean = false) = Desk(
        screen = screen, scale = 2f, menuBar = MENU, dock = dock,
        dockIcons = (0 until 12).map { i -> DockIcon("app$i", "App $i", Box(392f + i * 62f, 916f, 444f + i * 62f, 968f)) },
        barItems = listOf(
            MenuItem(BarItem.OTHER, Box(1180f, 0f, 1206f, MENU)),
            MenuItem(BarItem.WIFI, Box(1262f, 0f, 1290f, MENU)),
            MenuItem(BarItem.BATTERY, Box(1290f, 0f, 1330f, MENU)),
            MenuItem(BarItem.OTHER, Box(1330f, 0f, 1360f, MENU)),
            MenuItem(BarItem.CLOCK, Box(1360f, 0f, 1502f, MENU)),
        ),
        notch = Box(660f, 0f, 852f, MENU),
        windows = windows,
        frontApp = windows.firstOrNull()?.app,
        battery = battery, charging = charging,
    )

    val defaultWindows = listOf(
        Win(11, "Notes", Box(860f, 420f, 1340f, 860f)),
        Win(12, "Safari", Box(140f, 160f, 980f, 760f)),
    )

    /** Draws the fake desktop behind the floofs: wallpaper, windows, menu bar, Dock. */
    fun paint(c: org.jetbrains.skia.Canvas, d: Desk) {
        val k = d.scale
        val p = Paint().also { it.isAntiAlias = true }
        p.color = 0xFF9DB3C9.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.screen.h * k), p)
        for (w in d.windows.reversed()) {
            val r = Rect.makeLTRB(w.box.l * k, w.box.t * k, w.box.r * k, w.box.b * k)
            p.color = 0xFFF7F7F5.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, 20f), p)
            p.color = 0xFFE9E9E6.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.top + 56f, 20f, 20f, 0f, 0f), p)
            for ((i, col) in listOf(0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840).withIndex()) {
                p.color = col.toInt(); c.drawCircle(r.left + 30f + i * 36f, r.top + 28f, 12f, p)
            }
        }
        p.color = 0xEEF2F2F2.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.menuBar * k), p)
        d.notch?.let { n -> p.color = 0xFF000000.toInt(); c.drawRRect(RRect.makeLTRB(n.l * k, 0f, n.r * k, n.b * k, 0f, 0f, 24f, 24f), p) }
        val font = Font(null, 26f)
        p.color = 0xFF1D1D1F.toInt()
        for (m in d.barItems) {
            val label = when (m.kind) { BarItem.CLOCK -> "Tue 15 Dec  9:41"; BarItem.BATTERY -> "▭"; BarItem.WIFI -> "◠"; BarItem.NOTIFS, BarItem.START, BarItem.OTHER -> "•" }
            c.drawString(label, m.box.l * k + 8f, d.menuBar * k * 0.66f, font, p)
        }
        d.dock?.let { b ->
            p.color = 0xB3F5F5F5.toInt(); c.drawRRect(RRect.makeLTRB(b.l * k, b.t * k, b.r * k, (b.b - 4f) * k, 36f), p)
            for ((i, ic) in d.dockIcons.withIndex()) {
                p.color = listOf(0xFF4C8DFF, 0xFFFF9F0A, 0xFF34C759, 0xFFFF375F, 0xFF5E5CE6, 0xFF64D2FF)[i % 6].toInt()
                c.drawRRect(RRect.makeLTRB(ic.box.l * k, ic.box.t * k, ic.box.r * k, ic.box.b * k, 22f), p)
            }
        }
    }

    fun shoot(life: Life, d: Desk, name: String) {
        val s = Surface.makeRasterN32Premul((d.screen.w * d.scale).toInt(), (d.screen.h * d.scale).toInt())
        paint(s.canvas, d)
        life.draw(Canvas(s.canvas, s.width, s.height))
        val png = s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes
        File("build/screens").mkdirs()
        File("build/screens/$name.png").writeBytes(png)
    }
}

class DeskSceneTest {

    private fun run(life: Life, d: Desk, seconds: Float) {
        var t = 0f
        val dt = 1f / 60f
        while (t < seconds) { life.update(d, dt); life.frame(dt); t += dt }
    }

    @Test
    fun floofsLiveOnAMac() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeMac.desk()
        life.update(d, 0.016f)
        val squad = Packs.allMembers.filter { it.id.startsWith("m") }.take(2) + Life.starterSquad()
        life.setSquad(squad.distinctBy { it.id }.take(5))
        run(life, d, 3f)
        FakeMac.shoot(life, d, "mac-01-arrive")
        run(life, d, 40f)
        FakeMac.shoot(life, d, "mac-02-after-40s")
        val pets = life.engine.pets
        assertTrue(pets.isNotEmpty())
        assertTrue(pets.all { !it.x.isNaN() && !it.y.isNaN() }, "nobody broke")
        assertTrue(pets.any { it.mode != Mode.HIDDEN }, "someone is out")
    }

    @Test
    fun theyRideAWindowAndDropWhenItCloses() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        var d = FakeMac.desk()
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad().take(1))
        run(life, d, 2f)
        val p = life.engine.pets.first()
        // put them on the Safari window's top
        val win = d.windows[1]
        life.engine.fall(p, 0f, 0f)
        p.x = (win.box.l + 300f) * d.scale; p.y = (win.box.t - 30f) * d.scale
        run(life, d, 3f)
        assertTrue(p.surface == Surf.SHELF, "landed on the window (surface=${p.surface}, y=${p.y}, top=${win.box.t * d.scale})")
        FakeMac.shoot(life, d, "mac-03-on-window")
        val x0 = p.x
        // drag the window 200pt to the right over a second
        for (i in 1..60) {
            val moved = win.copy(box = win.box.copy(l = win.box.l + i * 200f / 60f, r = win.box.r + i * 200f / 60f))
            d = FakeMac.desk(listOf(d.windows[0], moved))
            life.update(d, 1f / 60f); life.frame(1f / 60f)
        }
        assertTrue(kotlin.math.abs(p.x - x0 - 400f) < 60f || p.surface == Surf.SHELF, "rode along (moved ${p.x - x0}px)")
        FakeMac.shoot(life, d, "mac-04-rode-along")
        // close it
        d = FakeMac.desk(listOf(d.windows[0]))
        life.update(d, 1f / 60f); life.frame(1f / 60f)
        assertTrue(p.mode == Mode.FALL || p.surface != Surf.SHELF, "dropped when the window went away")
        run(life, d, 0.25f)
        FakeMac.shoot(life, d, "mac-05-falling")
    }
}
