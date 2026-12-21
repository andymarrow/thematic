package app.thematic.desktop

import android.graphics.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test

/**
 * Marketing footage: the Midnight Mews living on a computer, driven by the real desktop engine ([Life]).
 *   mac/  a laptop with a menu bar and a Dock: floofs on the clock, battery and Dock, then they meet up.
 *   win/  a laptop with a taskbar: floofs on the tray and the taskbar's buttons, then they meet up.
 * The desktops are drawn flat and generic (no company logos; app icons are plain coloured tiles).
 * Frames: build/film-desktop/<scene>/f0000.png, 30 fps, at the desk's own pixel size.
 */
class DesktopFilm {
    private val out = File("build/film-desktop").also { it.deleteRecursively(); it.mkdirs() }
    private val tiles = listOf(0xFF7BC4A4, 0xFF6F7FD8, 0xFFEF7A8D, 0xFFF4C150, 0xFF5DB7C4, 0xFF8FC46A, 0xFFE8836B, 0xFFB79CE0).map { it.toInt() }

    private fun paintMac(c: org.jetbrains.skia.Canvas, d: Desk) {
        val k = d.scale
        val p = Paint().also { it.isAntiAlias = true }
        p.color = 0xFF3A3253.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.screen.h * k), p)
        p.color = 0xFF453C5E.toInt(); c.drawCircle(1150f * k, 260f * k, 210f * k, p); c.drawCircle(260f * k, 700f * k, 150f * k, p)
        for (w in d.windows.reversed()) {
            val r = Rect.makeLTRB(w.box.l * k, w.box.t * k, w.box.r * k, w.box.b * k)
            p.color = 0xFFF7F3EC.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, 20f), p)
            p.color = 0xFFECE6DC.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.top + 56f, 20f, 20f, 0f, 0f), p)
            for ((i, col) in listOf(0xFFFF5F57, 0xFFFEBC2E, 0xFF28C840).withIndex()) { p.color = col.toInt(); c.drawCircle(r.left + 30f + i * 36f, r.top + 28f, 12f, p) }
            p.color = 0xFFE3DCCF.toInt()
            for (j in 0 until 5) c.drawRRect(RRect.makeLTRB(r.left + 50f, r.top + 100f + j * 70f, r.left + 50f + (r.right - r.left - 100f) * (0.5f + 0.1f * (j % 3)), r.top + 130f + j * 70f, 10f), p)
        }
        p.color = 0xEEF6F1EA.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.menuBar * k), p)
        d.notch?.let { n -> p.color = 0xFF000000.toInt(); c.drawRRect(RRect.makeLTRB(n.l * k, 0f, n.r * k, n.b * k, 0f, 0f, 24f, 24f), p) }
        p.color = 0xFF2B2235.toInt()
        val font = Font(Fonts.fredoka, 24f)
        c.drawString("Floofs    File    Edit    View", 40f * k, d.menuBar * k * 0.66f, font, p)
        for (m in d.barItems) when (m.kind) {
            BarItem.CLOCK -> c.drawString("Mon 21 Dec  10:24", m.box.l * k + 8f, d.menuBar * k * 0.66f, font, p)
            BarItem.BATTERY -> { p.mode = org.jetbrains.skia.PaintMode.STROKE; p.strokeWidth = 3f
                c.drawRRect(RRect.makeLTRB(m.box.l * k + 6f, 22f, m.box.l * k + 58f, 50f, 7f), p); p.mode = org.jetbrains.skia.PaintMode.FILL
                c.drawRRect(RRect.makeLTRB(m.box.l * k + 11f, 27f, m.box.l * k + 44f, 45f, 4f), p) }
            BarItem.WIFI -> c.drawString("◠", m.box.l * k + 8f, d.menuBar * k * 0.7f, font, p)
            else -> c.drawCircle(m.box.l * k + 24f, d.menuBar * k * 0.5f, 7f, p)
        }
        d.dock?.let { b ->
            p.color = 0xB3F6F1EA.toInt(); c.drawRRect(RRect.makeLTRB(b.l * k, b.t * k, b.r * k, (b.b - 4f) * k, 36f), p)
            for ((i, ic) in d.dockIcons.withIndex()) {
                p.color = tiles[i % tiles.size]
                c.drawRRect(RRect.makeLTRB(ic.box.l * k, ic.box.t * k, ic.box.r * k, ic.box.b * k, 24f), p)
                p.color = 0xFFFFFFFF.toInt()
                val cx = (ic.box.l + ic.box.r) / 2 * k; val cy = (ic.box.t + ic.box.b) / 2 * k
                c.drawRRect(RRect.makeLTRB(cx - 18f, cy - 18f, cx + 18f, cy + 18f, 7f), p)
            }
        }
    }

    private fun paintWin(c: org.jetbrains.skia.Canvas, d: Desk) {
        val k = d.scale
        val p = Paint().also { it.isAntiAlias = true }
        p.color = 0xFF8FB0D6.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.screen.h * k), p)
        p.color = 0xFFA4C0E0.toInt(); c.drawCircle(980f * k, 200f * k, 230f * k, p); c.drawCircle(180f * k, 560f * k, 160f * k, p)
        for (w in d.windows.reversed()) {
            val r = Rect.makeLTRB(w.box.l * k, w.box.t * k, w.box.r * k, w.box.b * k)
            p.color = 0xFFF9F9F9.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, 12f), p)
            p.color = 0xFFEDEDED.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.top + 48f, 12f, 12f, 0f, 0f), p)
            p.color = 0xFF5A5A5A.toInt()
            for ((i, g) in listOf("—", "▢", "✕").withIndex()) c.drawString(g, r.right - 150f + i * 50f, r.top + 32f, Font(Fonts.fredoka, 22f), p)
            p.color = 0xFFE4E7EB.toInt()
            for (j in 0 until 4) c.drawRRect(RRect.makeLTRB(r.left + 40f, r.top + 90f + j * 64f, r.left + 40f + (r.right - r.left - 80f) * (0.5f + 0.12f * (j % 3)), r.top + 118f + j * 64f, 8f), p)
        }
        d.dock?.let { b ->
            p.color = 0xF2EEF1F5.toInt(); c.drawRect(Rect.makeLTRB(b.l * k, b.t * k, b.r * k, b.b * k), p)
            for ((i, ic) in d.dockIcons.withIndex()) {
                p.color = tiles[i % tiles.size]
                c.drawRRect(RRect.makeLTRB((ic.box.l + 6f) * k, (ic.box.t + 6f) * k, (ic.box.r - 6f) * k, (ic.box.b - 6f) * k, 9f), p)
            }
            p.color = 0xFF1B1B1B.toInt()
            for (m in d.barItems) when (m.kind) {
                BarItem.CLOCK -> { c.drawString("10:24", (m.box.l + 14f) * k, (m.box.t + 17f) * k, Font(Fonts.fredoka, 19f), p)
                    c.drawString("21/12/2026", (m.box.l + 2f) * k, (m.box.t + 33f) * k, Font(Fonts.fredoka, 19f), p) }
                BarItem.START -> { p.color = 0xFF2B2235.toInt(); val cx = (m.box.l + m.box.r) / 2 * k; val cy = (m.box.t + m.box.b) / 2 * k
                    c.drawCircle(cx, cy, 15f, p); p.color = 0xFFF4C150.toInt(); c.drawCircle(cx, cy, 7f, p); p.color = 0xFF1B1B1B.toInt() }
                else -> c.drawCircle((m.box.l + 12f) * k, (m.box.t + 20f) * k, 6f, p)
            }
        }
    }

    private fun film(name: String, d: Desk, paint: (org.jetbrains.skia.Canvas, Desk) -> Unit, secs: Float, meetAt: Float) {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad())
        var t = 0f
        while (t < 5f) { life.update(d, 1f / 60f); life.frame(1f / 60f); t += 1f / 60f }
        val dir = File(out, name).also { it.mkdirs() }
        val sfc = Surface.makeRasterN32Premul((d.screen.w * d.scale).toInt(), (d.screen.h * d.scale).toInt())
        var met = false
        for (f in 0 until (secs * 30).toInt()) {
            val ft = f / 30f
            if (!met && ft >= meetAt) { met = true; life.callThemOver() }
            paint(sfc.canvas, d)
            life.draw(Canvas(sfc.canvas, sfc.width, sfc.height))
            File(dir, "f%04d.png".format(f)).writeBytes(sfc.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
            repeat(2) { life.update(d, 1f / 60f); life.frame(1f / 60f) }
        }
    }

    @Test
    fun film() {
        film("mac", FakeMac.desk(battery = 64), ::paintMac, 5.2f, 1.2f)
        film("win", FakeWin.desk(battery = 72), ::paintWin, 5.2f, 1.2f)
    }
}
