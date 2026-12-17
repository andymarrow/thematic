package app.thematic.desktop

import android.graphics.RectF
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.Settings
import app.thematic.core.SquadSlot
import app.thematic.engine.Act
import app.thematic.engine.Mode
import app.thematic.engine.Perch
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import org.jetbrains.skia.Data
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.Path
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Surface
import org.jetbrains.skia.Typeface
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.Test

/**
 * An independent review of Floofs on Windows (not a pass/fail suite): realistic Windows 10/11 desktops at several
 * sizes and scales, painted the way they look (taskbar glyphs, the clock's time over date, title bars with their
 * buttons on the right), the floofs run as the app runs them (a fresh look at the screen ten times a second), and
 * every sampled frame measured from the pixels: feet against the taskbar's edge or the window's top, cut by the
 * screen's edge, two floofs on top of each other, sitting on an edge hidden behind another window, hanging.
 *
 * Pictures and notes go to build/review/. Nothing here fails the build; read the printed findings and the pictures.
 */
object Lab {
    // ------------------------------------------------------------------ a PC

    data class Pc(
        val name: String, val pxW: Int, val pxH: Int, val scale: Float,
        val os: Int = 11,
        val bar: Float = if (os == 11) 48f else 40f,
        val apps: Int = 6,
        val battery: Boolean = true,
        /** The build machine's mistake: no battery, but the notification bell read as one. */
        val batteryOnBell: Boolean = false,
        val autoHide: Boolean = false,
        val top: Boolean = false,
        val dark: Boolean = os == 10,
        val trayApps: Int = 2,
    ) {
        val w get() = pxW / scale
        val h get() = pxH / scale
    }

    class Layout(
        val taskbar: Box?, val start: Box?, val search: Box?, val taskView: Box?, val apps: List<Box>,
        val chevron: Box?, val trayApps: List<Box>, val wifi: Box?, val volume: Box?, val battery: Box?,
        val lang: Box?, val clock: Box?, val bell: Box?, val sliver: Box?,
    )

    fun layout(pc: Pc): Layout {
        if (pc.autoHide) return Layout(null, null, null, null, emptyList(), null, emptyList(), null, null, null, null, null, null, null)
        val w = pc.w; val h = pc.h; val b = pc.bar
        val t0 = if (pc.top) 0f else h - b
        val t1 = t0 + b
        val bar = Box(0f, t0, w, t1)
        if (pc.os == 11) {
            // the middle group: Start, the search box, Task View, the apps (hit areas 44 x 40, 4 points in)
            val searchW = 226f
            val total = 44f + searchW + 44f + pc.apps * 44f
            var x = (w - total) / 2f
            val start = Box(x, t0 + 4f, x + 44f, t1 - 4f); x += 44f
            val search = Box(x + 4f, t0 + 8f, x + searchW - 4f, t1 - 8f); x += searchW
            val tv = Box(x, t0 + 4f, x + 44f, t1 - 4f); x += 44f
            val apps = (0 until pc.apps).map { i -> Box(x + i * 44f, t0 + 4f, x + i * 44f + 44f, t1 - 4f) }
            // the tray, from the right: show desktop, the bell, the clock, then Wi-Fi, volume, battery in one button
            // (the tray's items span the whole height of the taskbar: the build machine's reading)
            var r = w
            val sliver = Box(r - 12f, t0, r, t1); r -= 12f
            val bell = Box(r - 28f, t0, r, t1); r -= 28f
            val clock = Box(r - 74f, t0, r, t1); r -= 74f
            val batt = if (pc.battery) Box(r - 28f, t0, r, t1).also { r -= 28f } else null
            val vol = Box(r - 28f, t0, r, t1); r -= 28f
            val wifi = Box(r - 28f, t0, r, t1); r -= 28f
            r -= 4f
            val tray = (0 until pc.trayApps).map { i -> Box(r - (i + 1) * 32f, t0, r - i * 32f, t1) }.reversed()
            r -= pc.trayApps * 32f
            val chev = Box(r - 24f, t0, r, t1)
            return Layout(bar, start, search, tv, apps, chev, tray, wifi, vol, batt, null, clock, bell, sliver)
        }
        // Windows 10: Start at the far left, the search box, Task View, then the apps, all full height
        var x = 0f
        val start = Box(x, t0, x + 48f, t1); x += 48f
        val search = Box(x, t0, x + 344f, t1); x += 344f
        val tv = Box(x, t0, x + 48f, t1); x += 48f
        val apps = (0 until pc.apps).map { i -> Box(x + i * 48f, t0, x + i * 48f + 48f, t1) }
        var r = w
        val sliver = Box(r - 5f, t0, r, t1); r -= 5f
        val bell = Box(r - 40f, t0, r, t1); r -= 40f
        val clock = Box(r - 76f, t0, r, t1); r -= 76f
        val lang = Box(r - 33f, t0, r, t1); r -= 33f
        val vol = Box(r - 24f, t0, r, t1); r -= 24f
        val wifi = Box(r - 24f, t0, r, t1); r -= 24f
        val batt = if (pc.battery) Box(r - 24f, t0, r, t1).also { r -= 24f } else null
        val tray = (0 until pc.trayApps).map { i -> Box(r - (i + 1) * 24f, t0, r - i * 24f, t1) }.reversed()
        r -= pc.trayApps * 24f
        val chev = Box(r - 24f, t0, r, t1)
        return Layout(bar, start, search, tv, apps, chev, tray, wifi, vol, batt, lang, clock, bell, sliver)
    }

    /** A window as Windows has it, front to back. [maxed]: maximised (fills the work area). */
    data class RWin(val id: Long, val app: String, val box: Box, val maxed: Boolean = false)

    fun maximised(pc: Pc, id: Long, app: String): RWin {
        val l = layout(pc)
        val t = if (pc.top && l.taskbar != null) l.taskbar.b else 0f
        val b = if (!pc.top && l.taskbar != null) l.taskbar.t else pc.h
        return RWin(id, app, Box(0f, t, pc.w, b), maxed = true)
    }

    /** Exactly WinProbe.read's filtering: windows whose top middle is on screen, maximised ones dropped. */
    fun probeWindows(pc: Pc, real: List<RWin>): List<Win> {
        val s = Box(0f, 0f, pc.w, pc.h)
        val l = layout(pc)
        val tb = l.taskbar
        val top = tb != null && pc.top
        val bottom = tb != null && !pc.top
        val work = Box(s.l, s.t + if (top) tb!!.h else 0f, s.r, s.b - if (bottom) tb!!.h else 0f)
        // round 2 (WinProbe at 4c65c03): every window, maximised ones too
        @Suppress("UNUSED_VARIABLE") val unused = work
        return real.filter { w -> w.box.w > 40f && w.box.h > 40f && s.contains(w.box.l + w.box.w / 2, w.box.t + 8f) }
            .map { Win(it.id, it.app, it.box) }
    }

    /** The Desk WinProbe would build for this PC and these windows. */
    fun desk(pc: Pc, real: List<RWin>, fullScreen: Boolean = false): Desk {
        val l = layout(pc)
        val s = Box(0f, 0f, pc.w, pc.h)
        val bottom = l.taskbar != null && !pc.top
        val top = l.taskbar != null && pc.top
        val tray = ArrayList<MenuItem>()
        if (l.taskbar != null) {
            l.wifi?.let { tray += MenuItem(BarItem.WIFI, it) }
            // round 2: a battery only on a PC that has one, never the bell (the build machine's misreading is dropped)
            if (l.battery != null && pc.battery) tray += MenuItem(BarItem.BATTERY, l.battery)
            l.clock?.let { tray += MenuItem(BarItem.CLOCK, it) }
            l.bell?.let { tray += MenuItem(BarItem.NOTIFS, it) }
            if (bottom) l.start?.let { tray += MenuItem(BarItem.START, it) }
        }
        val wins = probeWindows(pc, real)
        return Desk(
            screen = s, scale = pc.scale,
            menuBar = if (top) l.taskbar!!.h else 0f,
            dock = if (bottom) l.taskbar else Box(s.l, s.b - 3f, s.r, s.b),
            dockIcons = if (bottom) l.apps.mapIndexed { i, b -> DockIcon("b$i", "App $i", b) } else emptyList(),
            barItems = tray,
            windows = wins, frontApp = real.firstOrNull()?.app,
            // round 2: a maximised window with a title bar is never full screen
            fullScreen = fullScreen || (real.firstOrNull()?.let { it.box.near(s, 2f) && !it.maxed } == true),
            battery = if (pc.battery) 72 else null, charging = false,
            // round 2: the taskbar anywhere but along the top (bottom, side, hiding itself) is below the floofs
            trayBelow = !top,
        )
    }

    // ------------------------------------------------------------------ painting the PC

    private fun loadFont(vararg paths: String): Typeface? {
        for (p in paths) {
            val f = File(p)
            if (!f.exists()) continue
            val tf = runCatching { FontMgr.default.makeFromData(Data.makeFromBytes(f.readBytes()), 0) }.getOrNull()
            if (tf != null) return tf
        }
        return null
    }

    val ui: Typeface? by lazy {
        loadFont("/usr/share/fonts/opentype/inter/Inter-Regular.otf", "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
    }
    val uiBold: Typeface? by lazy {
        loadFont("/usr/share/fonts/opentype/inter/Inter-SemiBold.otf", "/usr/share/fonts/opentype/inter/Inter-Bold.otf",
            "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf") ?: ui
    }

    private val appTints = longArrayOf(0xFFFFB900, 0xFF0078D4, 0xFF107C10, 0xFFE81123, 0xFF5C2D91, 0xFF00B7C3, 0xFFCA5010, 0xFF038387)

    fun paint(c: org.jetbrains.skia.Canvas, pc: Pc, real: List<RWin>, wallpaper: Int = 0xFF4F86C6.toInt()) {
        val k = pc.scale
        val p = Paint().also { it.isAntiAlias = true }
        fun r(b: Box) = Rect.makeLTRB(b.l * k, b.t * k, b.r * k, b.b * k)
        p.color = wallpaper; c.drawRect(Rect.makeWH(pc.pxW.toFloat(), pc.pxH.toFloat()), p)
        // a couple of desktop icons on the left, as on most PCs
        for (i in 0 until 3) {
            p.color = 0x55FFFFFF; c.drawRRect(RRect.makeLTRB(14f * k, (14f + i * 86f) * k, 62f * k, (62f + i * 86f) * k, 6f * k), p)
        }
        val title = Font(ui, 12f * k)
        for (w in real.reversed()) {
            val b = r(w.box)
            val rad = if (pc.os == 11 && !w.maxed) 8f * k else 0f
            val dark = w.app == "Terminal"
            // shadow-free, flat: body, title bar, buttons on the right
            p.color = if (pc.os == 10) 0xFF1883D7.toInt() else 0xFFB8B8B8.toInt()
            c.drawRRect(RRect.makeLTRB(b.left - 1f, b.top - 1f, b.right + 1f, b.bottom + 1f, rad), p)
            p.color = if (dark) 0xFF0C0C0C.toInt() else 0xFFFFFFFF.toInt()
            c.drawRRect(RRect.makeLTRB(b.left, b.top, b.right, b.bottom, rad), p)
            val th = (if (pc.os == 11) 32f else 30f) * k
            p.color = when { dark -> 0xFF202020.toInt(); pc.os == 11 -> 0xFFF3F3F3.toInt(); else -> 0xFFFFFFFF.toInt() }
            c.drawRRect(RRect.makeLTRB(b.left, b.top, b.right, b.top + th, rad, rad, 0f, 0f), p)
            val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF1A1A1A.toInt()
            p.color = appColor(w.app); c.drawRRect(RRect.makeXYWH(b.left + 10f * k, b.top + th / 2f - 8f * k, 16f * k, 16f * k, 3f * k), p)
            p.color = ink; c.drawString(w.app + if (w.maxed) " (maximised)" else "", b.left + 34f * k, b.top + th / 2f + 4.5f * k, title, p)
            // caption buttons: 46 points wide each, glyphs a single point thick
            val g = Paint().also { it.isAntiAlias = true; it.color = ink; it.mode = PaintMode.STROKE; it.strokeWidth = 1f * k }
            val cy = b.top + th / 2f
            val bx = b.right - 46f * k * 3f
            c.drawLine(bx + 18f * k, cy, bx + 28f * k, cy, g)
            c.drawRect(Rect.makeLTRB(bx + 46f * k + 18f * k, cy - 5f * k, bx + 46f * k + 28f * k, cy + 5f * k), g)
            c.drawLine(bx + 92f * k + 18f * k, cy - 5f * k, bx + 92f * k + 28f * k, cy + 5f * k, g)
            c.drawLine(bx + 92f * k + 18f * k, cy + 5f * k, bx + 92f * k + 28f * k, cy - 5f * k, g)
            // some content: lines of text
            p.color = if (dark) 0xFF3A3A3A.toInt() else 0xFFE6E6E6.toInt()
            var y = b.top + th + 18f * k
            var n = 0
            while (y < b.bottom - 14f * k && n < 60) {
                c.drawRRect(RRect.makeXYWH(b.left + 18f * k, y, (b.width - 36f * k) * (0.45f + ((n * 37) % 50) / 100f), 7f * k, 3f * k), p)
                y += 18f * k; n++
            }
        }
        val l = layout(pc)
        val tb = l.taskbar ?: run {
            // an auto-hidden taskbar: a sliver peeks out at the bottom
            p.color = 0x55000000; c.drawRect(Rect.makeLTRB(0f, pc.pxH - 2f * k, pc.pxW.toFloat(), pc.pxH.toFloat()), p)
            return
        }
        val dark = pc.dark
        val ink = if (dark) 0xFFFFFFFF.toInt() else 0xFF1B1B1B.toInt()
        p.color = if (dark) 0xFF1C1C1C.toInt() else 0xFFEEF0F4.toInt()
        c.drawRect(r(tb), p)
        p.color = if (dark) 0xFF2E2E2E.toInt() else 0xFFD6D9DE.toInt()
        val edge = if (pc.top) tb.b else tb.t
        c.drawRect(Rect.makeLTRB(0f, edge * k - 0.5f * k, pc.pxW.toFloat(), edge * k + 0.5f * k), p)
        // Start: the four squares
        l.start?.let { s ->
            val cx = (s.l + s.r) / 2f * k; val cy = (s.t + s.b) / 2f * k; val q = 8.5f * k; val gap = 1f * k
            p.color = if (pc.os == 11) 0xFF1F8FE5.toInt() else ink
            for ((dx, dy) in listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)) {
                val x0 = if (dx < 0) cx - gap / 2f - q else cx + gap / 2f
                val y0 = if (dy < 0) cy - gap / 2f - q else cy + gap / 2f
                c.drawRect(Rect.makeXYWH(x0, y0, q, q), p)
            }
        }
        l.search?.let { s ->
            val sb = r(s)
            if (pc.os == 11) {
                p.color = if (dark) 0xFF2B2B2B.toInt() else 0xFFFFFFFF.toInt(); c.drawRRect(RRect.makeLTRB(sb.left, sb.top, sb.right, sb.bottom, sb.height / 2f), p)
                p.color = 0xFF6E6E6E.toInt(); c.drawString("Search", sb.left + 38f * k, sb.bottom - sb.height / 2f + 5f * k, Font(ui, 14f * k), p)
                val g = Paint().also { it.isAntiAlias = true; it.color = ink; it.mode = PaintMode.STROKE; it.strokeWidth = 1.4f * k }
                c.drawCircle(sb.left + 20f * k, sb.top + sb.height / 2f - 1.5f * k, 6f * k, g)
                c.drawLine(sb.left + 24.5f * k, sb.top + sb.height / 2f + 3f * k, sb.left + 28f * k, sb.top + sb.height / 2f + 6.5f * k, g)
            } else {
                p.color = 0xFF3C3C3C.toInt(); c.drawRect(sb, p)
                p.color = 0xFFCFCFCF.toInt(); c.drawString("Type here to search", sb.left + 40f * k, sb.bottom - sb.height / 2f + 5f * k, Font(ui, 14f * k), p)
            }
        }
        l.taskView?.let { s ->
            val cx = (s.l + s.r) / 2f * k; val cy = (s.t + s.b) / 2f * k
            p.color = if (dark) 0xFFBFBFBF.toInt() else 0xFF3A3A3A.toInt()
            c.drawRRect(RRect.makeXYWH(cx - 10f * k, cy - 8f * k, 14f * k, 12f * k, 2f * k), p)
            p.color = if (dark) 0xFF8F8F8F.toInt() else 0xFF9A9A9A.toInt()
            c.drawRRect(RRect.makeXYWH(cx - 4f * k, cy - 3f * k, 14f * k, 12f * k, 2f * k), p)
        }
        for ((i, a) in l.apps.withIndex()) {
            val cx = (a.l + a.r) / 2f * k; val cy = (tb.t + tb.b) / 2f * k
            p.color = appTints[i % appTints.size].toInt()
            c.drawRRect(RRect.makeXYWH(cx - 12f * k, cy - 12f * k, 24f * k, 24f * k, 5f * k), p)
            if (i % 3 != 2) { // running: the little line under it
                p.color = if (dark) 0xFF9A9A9A.toInt() else 0xFF7A7A7A.toInt()
                val ly = if (pc.os == 11) tb.b * k - 5f * k else tb.b * k - 2f * k
                c.drawRRect(RRect.makeXYWH(cx - (if (i == 0) 8f else 3f) * k, ly - 1.5f * k, (if (i == 0) 16f else 6f) * k, 3f * k, 1.5f * k), p)
            }
        }
        val g = Paint().also { it.isAntiAlias = true; it.color = ink; it.mode = PaintMode.STROKE; it.strokeWidth = 1.2f * k; it.strokeCap = org.jetbrains.skia.PaintStrokeCap.ROUND }
        val mid = (tb.t + tb.b) / 2f * k
        l.chevron?.let { s -> val cx = (s.l + s.r) / 2f * k; c.drawLine(cx - 4f * k, mid + 2f * k, cx, mid - 2f * k, g); c.drawLine(cx, mid - 2f * k, cx + 4f * k, mid + 2f * k, g) }
        for ((i, s) in l.trayApps.withIndex()) {
            val cx = (s.l + s.r) / 2f * k
            p.color = appTints[(i + 3) % appTints.size].toInt(); c.drawRRect(RRect.makeXYWH(cx - 8f * k, mid - 8f * k, 16f * k, 16f * k, 3f * k), p)
        }
        l.wifi?.let { s ->
            val cx = (s.l + s.r) / 2f * k
            for (j in 0..2) { val rad = (3f + j * 3.5f) * k; c.drawArc(cx - rad, mid + 6f * k - rad, cx + rad, mid + 6f * k + rad, 225f, 90f, false, g) }
        }
        l.volume?.let { s ->
            val cx = (s.l + s.r) / 2f * k
            c.drawRect(Rect.makeLTRB(cx - 7f * k, mid - 3f * k, cx - 3f * k, mid + 3f * k), g)
            c.drawLine(cx - 3f * k, mid - 3f * k, cx + 1f * k, mid - 7f * k, g); c.drawLine(cx - 3f * k, mid + 3f * k, cx + 1f * k, mid + 7f * k, g)
            c.drawLine(cx + 1f * k, mid - 7f * k, cx + 1f * k, mid + 7f * k, g)
            c.drawArc(cx - 1f * k, mid - 5f * k, cx + 7f * k, mid + 5f * k, -60f, 120f, false, g)
        }
        l.battery?.let { s ->
            val cx = (s.l + s.r) / 2f * k
            c.drawRRect(RRect.makeXYWH(cx - 9f * k, mid - 5f * k, 16f * k, 10f * k, 2f * k), g)
            p.color = ink; c.drawRect(Rect.makeXYWH(cx - 7f * k, mid - 3f * k, 9f * k, 6f * k), p)
            c.drawRect(Rect.makeXYWH(cx + 7.5f * k, mid - 2f * k, 1.5f * k, 4f * k), p)
        }
        l.lang?.let { s -> p.color = ink; c.drawString("ENG", s.l * k + 4f * k, mid + 4f * k, Font(ui, 11f * k), p) }
        l.clock?.let { s ->
            val f = Font(ui, 12f * k)
            p.color = ink
            val t1 = "11:41 AM"; val t2 = "12/17/2026"
            if (pc.os == 11) {
                // right-aligned, time over date
                c.drawString(t1, s.r * k - 6f * k - f.measureTextWidth(t1), mid - 3f * k, f, p)
                c.drawString(t2, s.r * k - 6f * k - f.measureTextWidth(t2), mid + 13f * k, f, p)
            } else {
                c.drawString(t1, (s.l + s.r) / 2f * k - f.measureTextWidth(t1) / 2f, mid - 3f * k, f, p)
                c.drawString(t2, (s.l + s.r) / 2f * k - f.measureTextWidth(t2) / 2f, mid + 13f * k, f, p)
            }
        }
        l.bell?.let { s ->
            val cx = (s.l + s.r) / 2f * k
            if (pc.os == 11) {
                val path = Path().moveTo(cx - 6f * k, mid + 4f * k).lineTo(cx - 5f * k, mid - 2f * k).cubicTo(cx - 5f * k, mid - 8f * k, cx + 5f * k, mid - 8f * k, cx + 5f * k, mid - 2f * k).lineTo(cx + 6f * k, mid + 4f * k).closePath()
                c.drawPath(path, g); c.drawLine(cx - 2f * k, mid + 7f * k, cx + 2f * k, mid + 7f * k, g)
            } else {
                c.drawRect(Rect.makeXYWH(cx - 7f * k, mid - 7f * k, 14f * k, 12f * k), g)
            }
        }
        l.sliver?.let { s -> p.color = if (dark) 0xFF555555.toInt() else 0xFFC8C8C8.toInt(); c.drawRect(Rect.makeLTRB(s.l * k, s.t * k + 6f * k, s.l * k + 1f, s.b * k - 6f * k), p) }
    }

    private fun appColor(app: String): Int = when (app) {
        "Edge" -> 0xFF0F7BD8.toInt(); "Notepad" -> 0xFF4A9FE0.toInt(); "Explorer" -> 0xFFFFC83D.toInt(); "Floofs" -> 0xFF2B2235.toInt()
        "Terminal" -> 0xFF3A3A3A.toInt(); "Word" -> 0xFF2B579A.toInt(); else -> 0xFF8A8A8A.toInt()
    }

    /** The clock's text on the taskbar (where the time and date are drawn), in points. */
    fun clockText(pc: Pc): Box? {
        val l = layout(pc); val s = l.clock ?: return null; val tb = l.taskbar ?: return null
        val mid = (tb.t + tb.b) / 2f
        return Box(s.l + 6f, mid - 13f, s.r - 6f, mid + 16f)
    }

    // ------------------------------------------------------------------ the floofs, as the app runs them

    fun squadOf(vararg spots: Spot, animals: Boolean = false): List<Member> {
        val all = Packs.allMembers.filter { (it.look.breed != null) == animals || !animals }
        val used = HashSet<String>()
        return spots.map { s -> (all.firstOrNull { it.spot == s && it.id !in used } ?: all.first { it.id !in used }).also { used += it.id } }
    }

    fun settings(members: List<Member>, scale: Float = 1f) = Settings().copy(
        onboarded = true, themePicked = true, live = true, scale = scale,
        squad = members.map { SquadSlot(it.id, it.spot) },
    )

    /** A running app: a fresh look at the screen ten times a second, frames at 60 a second. */
    class Run(val pc: Pc, var real: List<RWin>, squad: List<Member>, scale: Float = 1f, var idle: Double = 0.0, val mac: Boolean = false) {
        val life = Life(idle = { idle }, keys = { 1e9 })
        var t = 0f
        private var sinceLook = 0f
        private var lastWins: List<Win>? = null
        /** As Floofs.probeLoop at 4c65c03: a window moving, the next look comes three times as soon. */
        private var lookEvery = 0.1f
        var fullScreen = false
        var desk = if (mac) FakeMac.desk(real.map { Win(it.id, it.app, it.box) }) else desk(pc, real)
        val notes = ArrayList<String>()
        val k get() = pc.scale
        /** Runs after every frame, whoever steps the run (so a motion check sees every frame). */
        var onFrame: ((Run) -> Unit)? = null

        init {
            life.engine.note = { s -> notes += "%.1fs %s".format(t, s) }
            life.apply(settings(squad, scale))
            repeat(6) { life.frame(1f / 60f) }
            look(0.1f)
        }

        fun look(dt: Float) {
            desk = if (mac) FakeMac.desk(real.map { Win(it.id, it.app, it.box) }).copy(fullScreen = fullScreen) else desk(pc, real, fullScreen)
            if (!mac) { val moving = lastWins != null && desk.windows != lastWins && desk.windows.size == lastWins!!.size; lookEvery = if (moving) 0.033f else 0.1f; lastWins = desk.windows }
            life.update(desk, dt)
        }

        /** Steps [s] seconds; [each] runs after every frame. */
        fun go(s: Float, each: (Run) -> Unit = {}) {
            val dt = 1f / 60f
            var left = s
            while (left > 1e-4f) {
                sinceLook += dt
                if (sinceLook >= lookEvery - 1e-4f) { look(sinceLook); sinceLook = 0f }
                life.frame(dt)
                t += dt; left -= dt
                onFrame?.invoke(this)
                each(this)
            }
        }

        val pets get() = life.engine.pets
    }

    // ------------------------------------------------------------------ pictures

    fun shot(run: Run, overlay: ((org.jetbrains.skia.Canvas) -> Unit)? = null): Image {
        val s = Surface.makeRasterN32Premul(run.pc.pxW, run.pc.pxH)
        if (run.mac) FakeMac.paint(s.canvas, run.desk) else paint(s.canvas, run.pc, run.real)
        if (run.mac) run.life.draw(android.graphics.Canvas(s.canvas, s.width, s.height))
        else {
            // exactly what the floof windows show on Windows (WinStage: each floof shifted onto the taskbar's edge by style)
            val parts = WinStage.parts(run.life.engine, s.width.toFloat(), s.height.toFloat())
            for (pt in parts.sortedWith(compareBy({ it.order }, { it.pet }))) s.canvas.drawPicture(pt.pic)
            parts.forEach { it.pic.close() }
        }
        overlay?.invoke(s.canvas)
        return s.makeImageSnapshot()
    }

    fun save(img: Image, name: String) {
        val f = File("build/review/$name.png")
        f.parentFile.mkdirs()
        f.writeBytes(img.encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }

    fun crop(img: Image, l: Int, t: Int, r: Int, b: Int, zoom: Float = 1f): Image {
        val ll = l.coerceIn(0, img.width - 1); val tt = t.coerceIn(0, img.height - 1)
        val rr = r.coerceIn(ll + 1, img.width); val bb = b.coerceIn(tt + 1, img.height)
        val w = ((rr - ll) * zoom).roundToInt(); val h = ((bb - tt) * zoom).roundToInt()
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.drawImageRect(img, Rect.makeLTRB(ll.toFloat(), tt.toFloat(), rr.toFloat(), bb.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()),
            if (zoom >= 2f) SamplingMode.DEFAULT else FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
        return s.makeImageSnapshot()
    }

    /** Frames side by side, each scaled to [cellW] wide, with a caption under each. */
    fun sheet(frames: List<Pair<Image, String>>, cols: Int, cellW: Int): Image {
        val aspect = frames.first().first.height.toFloat() / frames.first().first.width
        val cellH = (cellW * aspect).roundToInt()
        val capH = 34
        val rows = (frames.size + cols - 1) / cols
        val s = Surface.makeRasterN32Premul(cols * (cellW + 6) + 6, rows * (cellH + capH + 6) + 6)
        s.canvas.clear(0xFFFFFFFF.toInt())
        val f = Font(ui, 13f)
        val p = Paint().also { it.color = 0xFF222222.toInt(); it.isAntiAlias = true }
        for ((i, fr) in frames.withIndex()) {
            val x = 6 + (i % cols) * (cellW + 6); val y = 6 + (i / cols) * (cellH + capH + 6)
            s.canvas.drawImageRect(fr.first, Rect.makeWH(fr.first.width.toFloat(), fr.first.height.toFloat()), Rect.makeXYWH(x.toFloat(), y.toFloat(), cellW.toFloat(), cellH.toFloat()),
                FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
            val lines = fr.second.chunked(cellW / 7)
            for ((j, ln) in lines.take(2).withIndex()) s.canvas.drawString(ln, x.toFloat(), (y + cellH + 14 + j * 15).toFloat(), f, p)
        }
        return s.makeImageSnapshot()
    }

    // ------------------------------------------------------------------ measuring a floof from its pixels

    class Mask(val l: Int, val t: Int, val w: Int, val h: Int, val a: BooleanArray) {
        /** Opaque bounds in screen pixels (may reach past the screen: then the screen cuts it). */
        var bl = Int.MAX_VALUE; var bt = Int.MAX_VALUE; var br = Int.MIN_VALUE; var bb = Int.MIN_VALUE
        var count = 0
        init {
            for (y in 0 until h) for (x in 0 until w) if (a[y * w + x]) {
                count++
                bl = min(bl, l + x); br = max(br, l + x + 1); bt = min(bt, t + y); bb = max(bb, t + y + 1)
            }
        }
        fun at(x: Int, y: Int): Boolean { val i = x - l; val j = y - t; return i in 0 until w && j in 0 until h && a[j * w + i] }
        /** The lowest opaque row in a narrow band around [cx] (the feet), screen pixels. */
        fun feet(cx: Float, band: Int): Int {
            var best = Int.MIN_VALUE
            for (y in 0 until h) for (x in max(0, (cx - l).toInt() - band) until min(w, (cx - l).toInt() + band)) if (a[y * w + x]) best = max(best, t + y + 1)
            return best
        }
    }

    private val tmp = RectF()

    fun mask(run: Run, p: Pet, alphaMin: Int = 96): Mask? {
        if (p.mode == Mode.HIDDEN || p.vis < 0.9f) return null
        run.life.engine.visualBounds(p, tmp)
        val l = tmp.left.toInt() - 4; val t = tmp.top.toInt() - 4
        val w = (tmp.width() + 8).toInt().coerceAtLeast(1); val h = (tmp.height() + 8).toInt().coerceAtLeast(1)
        val s = Surface.makeRasterN32Premul(w, h)
        s.canvas.translate(-l.toFloat(), -t.toFloat())
        // (the engine places each floof on the taskbar's edge itself now: DeskFeet)
        run.life.engine.drawPet(android.graphics.Canvas(s.canvas, run.pc.pxW, run.pc.pxH), p)
        val bm = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(w, h); s.readPixels(it, 0, 0) }
        val px = bm.readPixels() ?: return null
        val a = BooleanArray(w * h) { i -> (px[i * 4 + 3].toInt() and 0xFF) >= alphaMin }
        return Mask(l, t, w, h, a).takeIf { it.count > 0 }
    }

    /** What's wrong with this frame, measured from the pixels. One line per problem. */
    fun check(run: Run, where: String): List<String> {
        val out = ArrayList<String>()
        val k = run.pc.scale
        val W = run.pc.pxW; val H = run.pc.pxH
        val l = layout(run.pc)
        val masks = HashMap<Pet, Mask>()
        for (p in run.pets) mask(run, p)?.let { masks[p] = it }
        val e = run.life.engine
        for ((p, m) in masks) {
            val who = "${p.member.name}/${p.spot}"
            val cut = ArrayList<String>()
            if (m.bl < 0) cut += "left ${-m.bl}px"
            if (m.br > W) cut += "right ${m.br - W}px"
            if (m.bt < 0) cut += "top ${-m.bt}px"
            if (m.bb > H) cut += "bottom ${m.bb - H}px"
            if (cut.isNotEmpty()) out += "$where CUT $who by the screen's edge (${cut.joinToString()}) ${p.mode} on ${p.surface}"
            val settled = (p.mode == Mode.PERCH || p.mode == Mode.WALK) && p.getUp <= 0f && (p.stance == Perch.SIT || p.stance == Perch.NAP)
            if (!settled) continue
            val feet = m.feet(p.x, (8f * k).toInt()).takeIf { it != Int.MIN_VALUE } ?: m.bb
            when (p.surface) {
                Surf.FLOOR, Surf.ICON -> if (!run.mac) {
                    val tb = l.taskbar
                    val edge = if (tb != null && !run.pc.top) tb.t * k else H.toFloat() - 3f * k
                    val gap = (feet - edge) / k
                    val tol = if (p.mode == Mode.WALK) 3f else 1.5f
                    if (gap > tol) out += "$where SUNK $who ${"%.1f".format(gap)}pt into the taskbar (${p.member.look.style} ${p.mode} ${p.stance} on ${p.surface} ${p.surfId ?: ""})"
                    if (gap < -tol) out += "$where FLOATING $who ${"%.1f".format(-gap)}pt above the taskbar (${p.member.look.style} ${p.mode} ${p.stance} on ${p.surface} ${p.surfId ?: ""}) act=${p.act} feetY-floor=${"%.1f".format((p.y - run.life.world.floorY()) / k)}pt modeT=${"%.2f".format(p.modeT)} travel=${p.travel}"
                    clockText(run.pc)?.let { ct ->
                        var hit = 0
                        for (y in (ct.t * k).toInt() until (ct.b * k).toInt()) for (x in (ct.l * k).toInt() until (ct.r * k).toInt()) if (m.at(x, y)) hit++
                        if (hit > 6 * k * k) out += "$where COVERS-CLOCK $who covers ${(hit / (k * k)).toInt()} sq pt of the clock's time/date text"
                    }
                }
                Surf.SHELF -> {
                    val s = run.life.world.shelf(p.surfId)
                    if (s == null) out += "$where IN-AIR $who on a window that's gone (${p.surfId})"
                    else {
                        val gap = (feet - s.rect.top) / k
                        if (abs(gap) > 3f) out += "$where OFF-EDGE $who feet ${"%.1f".format(gap)}pt from its window's top"
                        // is the edge under them visible, or behind a window in front?
                        val id = p.surfId!!.removePrefix("win:").toLong()
                        val idx = run.real.indexOfFirst { it.id == id }
                        val x = p.x / k; val y = s.rect.top / k
                        val front = run.real.take(max(0, idx)).firstOrNull { it.box.l <= x && it.box.r >= x && it.box.t <= y + 1f && it.box.b > y }
                        if (front != null) out += "$where HIDDEN-EDGE $who sits on ${p.surfId}'s top at x=${x.toInt()}pt, which is behind ${front.app}${if (front.maxed) " (maximised)" else ""}"
                    }
                }
                else -> {}
            }
        }
        // two floofs drawn on top of each other
        val list = masks.entries.toList()
        for (i in list.indices) for (j in i + 1 until list.size) {
            val a = list[i].value; val b = list[j].value
            val il = max(a.bl, b.bl); val ir = min(a.br, b.br); val it = max(a.bt, b.bt); val ib = min(a.bb, b.bb)
            if (il >= ir || it >= ib) continue
            var both = 0
            for (y in it until ib) for (x in il until ir) if (a.at(x, y) && b.at(x, y)) both++
            val share = both.toFloat() / min(a.count, b.count)
            if (share > 0.04f) out += "$where OVERLAP ${list[i].key.member.name} and ${list[j].key.member.name}: ${(share * 100).toInt()}% of the smaller one (${list[i].key.mode}/${list[j].key.mode})"
        }
        for (p in run.pets) if (p.stance == Perch.HANG || p.surface == Surf.CEIL) out += "$where HANG ${p.member.name} ${p.mode} on ${p.surface}"
        return out
    }

    /** Motion problems, every frame: jumps in position, hanging, paws far from the body. */
    class Motion(val run: Run) {
        private val last = HashMap<Pet, FloatArray>()
        val found = ArrayList<String>()
        fun step() {
            val dp = run.life.world.dp
            for (p in run.pets) {
                val prev = last[p]
                last[p] = floatArrayOf(p.x, p.y, p.vis)
                if (p.mode == Mode.HIDDEN || p.vis < 0.95f || prev == null || prev[2] < 0.95f) continue
                val d = hypot(p.x - prev[0], p.y - prev[1])
                if (p.mode != Mode.DRAG && p.mode != Mode.FALL && p.mode != Mode.JUMP && d > 25f * dp)
                    found += "%.2fs JUMPED %s %.0fpt in one frame (%s on %s)".format(run.t, p.member.name, d / dp, p.mode, p.surface)
                if (p.stance == Perch.HANG || p.surface == Surf.CEIL) found += "%.2fs HANG %s %s".format(run.t, p.member.name, p.mode)
                for (paw in arrayOf(p.pawL, p.pawR)) if (paw.on) {
                    val reach = hypot(paw.x - p.x, paw.y - (p.y - run.life.engine.heightOf(p) * 0.7f))
                    if (reach > run.life.engine.heightOf(p) * 1.6f) found += "%.2fs STRETCHED %s paw %.0fpt from its body (%s)".format(run.t, p.member.name, reach / dp, p.mode)
                }
                if (p.x < -10f * dp || p.x > run.life.world.width + 10f * dp || p.y < 0f || p.y > run.life.world.height + 5f * dp)
                    found += "%.2fs OFFSCREEN %s at %.0f,%.0f".format(run.t, p.member.name, p.x / dp, p.y / dp)
            }
        }
        fun summary(): List<String> {
            val byKind = found.groupBy { it.split(' ').getOrNull(1) + " " + it.split(' ').getOrNull(2) }
            return byKind.map { (k, v) -> "${v.size}x $k, first: ${v.first()}" }
        }
    }

    fun describe(run: Run): String = run.pets.joinToString("; ") { p ->
        "${p.member.name}/${p.spot} ${p.mode} ${p.stance} on ${p.surface}${p.surfId?.let { "($it)" } ?: ""} at ${(p.x / run.k).toInt()},${(p.y / run.k).toInt()} act ${p.act}"
    }

    fun dayOut(run: Run, name: String, sheetName: String, total: Float = 200f) {
        val motion = Motion(run)
        run.onFrame = { motion.step() }
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        val all = ArrayList<String>()
        var samples = 0
        var shotT = 0f
        val events = mutableListOf<Pair<Float, () -> Unit>>(
            60f to { say("${"%.1f".format(run.t)}s call them over: ${run.life.callThemOver()}") },
            90f to { run.life.feedAll(); say("${"%.1f".format(run.t)}s snack time") },
            120f to { run.fullScreen = true; say("${"%.1f".format(run.t)}s a film goes full screen") },
            126f to { run.fullScreen = false; say("${"%.1f".format(run.t)}s back from full screen") },
            140f to { run.idle = 900.0; say("${"%.1f".format(run.t)}s nobody at the computer") },
            175f to { run.idle = 0.0; say("${"%.1f".format(run.t)}s back at the computer") },
        )
        // how long each overlapping pair stays overlapped (consecutive samples)
        val pairRun = HashMap<String, Int>(); val pairLongest = HashMap<String, Int>()
        while (run.t < total) {
            while (events.isNotEmpty() && run.t >= events.first().first) events.removeAt(0).second()
            run.go(0.25f) 
            samples++
            if (samples % 2 == 0) {
                val found = check(run, "[" + name + " " + "%.1f".format(run.t) + "s]")
                all += found
                val now = found.filter { it.contains(" OVERLAP ") }.map { it.substringAfter("OVERLAP ").substringBefore(":") }.toSet()
                for (k in pairRun.keys.toList()) if (k !in now) pairRun.remove(k)
                for (k in now) { val n = (pairRun[k] ?: 0) + 1; pairRun[k] = n; pairLongest[k] = max(pairLongest[k] ?: 0, n) }
            }
            if (run.t - shotT >= 8.33f) {
                shotT = run.t
                frames += shot(run) to "%.0fs %s".format(run.t, run.pets.joinToString(" ") { "${it.member.name.take(4)}:${it.mode.name.take(4)}/${it.surface.name.take(4)}" })
            }
        }
        say("== $name: problems seen at ${samples / 2} sampled moments (every 0.5s over ${total.toInt()}s):")
        val byKind = all.groupBy { it.substringAfter("] ").substringBefore(' ') }
        for ((kind, lines) in byKind.entries.sortedByDescending { it.value.size }) {
            say("  ${lines.size}x $kind")
            // what kind of moments: the mode/surface words in the line
            val detail = lines.groupBy { l ->
                when (kind) {
                    "CUT" -> Regex("\\((\\w+) \\d+px.*\\) (\\w+) on (\\w+)").find(l)?.let { "${it.groupValues[1]} ${it.groupValues[2]} on ${it.groupValues[3]}" } ?: "?"
                    "OVERLAP" -> (Regex("\\((\\w+)/(\\w+)\\)").find(l)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" } ?: "?") + " " +
                        (Regex(": (\\d+)%").find(l)?.groupValues?.get(1)?.toInt()?.let { if (it < 10) "<10%" else if (it < 25) "10-25%" else if (it < 50) "25-50%" else ">50%" } ?: "")
                    "SUNK", "FLOATING" -> Regex("\\((\\w+) (\\w+) (\\w+) on (\\w+)").find(l)?.let { "${it.groupValues[1]} ${it.groupValues[2]} ${it.groupValues[3]} on ${it.groupValues[4]}" } ?: "?"
                    else -> ""
                }
            }
            for ((d, ls) in detail.entries.sortedByDescending { it.value.size }) say("     ${ls.size}x $d   e.g. ${ls.first()}")
        }
        if (pairLongest.isNotEmpty()) say("  overlapping pairs, longest unbroken stretch (in 0.5s samples): " + pairLongest.entries.sortedByDescending { it.value }.take(8).joinToString { "${it.key}=${it.value}" })
        motion.summary().forEach { say("  motion: $it") }
        save(sheet(frames, 4, 560), sheetName)
    }

    val report = StringBuilder()
    fun say(s: String) { println(s); report.appendLine(s) }
    fun flush(name: String) { File("build/review").mkdirs(); File("build/review/$name.txt").writeText(report.toString()); report.setLength(0) }
}

class WinReviewTest {
    companion object {
        init {
            // as on a real PC: Floofs' Windows-only choices (headroom above window tops) apply
            System.setProperty("floofs.os", "windows")
            val home = File("build/test-home-winreview-scenes").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }
    private val k11 = listOf(
        Lab.Pc("1366x768 100% laptop", 1366, 768, 1f, apps = 5),
        Lab.Pc("1920x1080 125% laptop", 1920, 1080, 1.25f, apps = 7),
        Lab.Pc("1920x1080 150% laptop", 1920, 1080, 1.5f, apps = 6),
        Lab.Pc("2560x1440 175% desktop (no battery)", 2560, 1440, 1.75f, apps = 9, battery = false),
        Lab.Pc("2880x1800 200% laptop", 2880, 1800, 2f, apps = 6),
        Lab.Pc("3840x2160 150% desktop (no battery)", 3840, 2160, 1.5f, apps = 12, battery = false),
        Lab.Pc("1024x768 100% build machine (bell read as battery)", 1024, 768, 1f, apps = 4, battery = false, batteryOnBell = true, trayApps = 1),
    )
    private val k10 = listOf(
        Lab.Pc("Win10 1920x1080 100%", 1920, 1080, 1f, os = 10, apps = 8),
        Lab.Pc("Win10 1366x768 100% small taskbar", 1366, 768, 1f, os = 10, bar = 30f, apps = 6),
        Lab.Pc("Win10 1920x1080 125% many buttons", 1920, 1080, 1.25f, os = 10, apps = 16, trayApps = 5),
    )

    private val twoWindows = listOf(
        Lab.RWin(21, "Notepad", Box(0f, 0f, 0f, 0f)), // placed per PC below
    )

    private fun windowsFor(pc: Lab.Pc): List<Lab.RWin> = listOf(
        Lab.RWin(21, "Notepad", Box(pc.w * 0.55f, pc.h * 0.40f, pc.w * 0.55f + 460f, pc.h * 0.40f + 300f)),
        Lab.RWin(22, "Edge", Box(pc.w * 0.08f, pc.h * 0.14f, pc.w * 0.08f + 820f, pc.h * 0.14f + 520f)),
    )

    /** Everyone's seat on every kind of PC: the starter squad and a full squad of eight with every spot. */
    @Test
    fun seatsOnEveryPc() {
        val starter = Life.starterSquad()
        val full = Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.SIGNAL, Spot.CAMERA, Spot.NOTIFICATIONS, Spot.APPS, Spot.ROAM, Spot.ROAM)
        val trays = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        val wholes = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        for (pc in k11 + k10) for ((sq, label) in listOf(starter to "starter", full to "eight")) {
            val run = Lab.Run(pc, windowsFor(pc), sq)
            val motion = Lab.Motion(run)
            run.onFrame = { motion.step() }
            run.go(25f) 
            val found = Lab.check(run, "[${pc.name} / $label @25s]")
            val img = Lab.shot(run)
            val tag = pc.name.replace(Regex("[^A-Za-z0-9]+"), "-") + "-" + label
            Lab.save(img, "seats-$tag")
            val k = pc.scale
            val bar = Lab.layout(pc).taskbar
            if (bar != null) {
                // the right-hand end of the taskbar, where the tray floofs live, at 2x
                val tray = Lab.crop(img, (pc.pxW - 420 * k).toInt(), ((bar.t - 90f) * k).toInt(), pc.pxW, pc.pxH, 2f / k)
                trays += tray to "${pc.name} / $label"
                Lab.save(tray, "seats-$tag-tray")
            }
            wholes += img to "${pc.name} / $label"
            Lab.say("== ${pc.name} / $label: ${Lab.describe(run)}")
            found.forEach { Lab.say("  $it") }
            motion.summary().forEach { Lab.say("  motion: $it") }
        }
        Lab.save(Lab.sheet(trays, 2, 840), "sheet-seats-trays")
        Lab.save(Lab.sheet(wholes.filterIndexed { i, _ -> i % 2 == 1 }, 3, 640), "sheet-seats-whole-eight")
        Lab.save(Lab.sheet(wholes.filterIndexed { i, _ -> i % 2 == 0 }, 3, 640), "sheet-seats-whole-starter")
        Lab.flush("seats")
    }

    // ------------------------------------------------------------------ windows: ride, maximise, snap, resize, minimise, shake, close

    private fun sitOn(run: Lab.Run, p: Pet, winId: Long, frac: Float): Boolean {
        val e = run.life.engine
        var tries = 0
        while (!e.idleSitter(p) && tries++ < 40) run.go(0.25f)
        val s = run.life.world.shelf("win:$winId") ?: return false
        val ok = e.leapOnto(p, s.id, s.rect.left + s.rect.width() * frac)
        run.go(1.6f)
        return ok
    }

    private fun riders(run: Lab.Run) = run.pets.filter { it.surface == Surf.SHELF }.joinToString { "${it.member.name}@${it.surfId}" }

    @Test
    fun windowsRideMaximiseSnapShakeClose() {
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f, apps = 6)
        val notepad = Lab.RWin(21, "Notepad", Box(700f, 300f, 1150f, 620f))
        val edge = Lab.RWin(22, "Edge", Box(90f, 110f, 760f, 560f))
        val squad = Lab.squadOf(Spot.CLOCK, Spot.ROAM, Spot.ROAM, Spot.ROAM, Spot.ROAM)
        val run = Lab.Run(pc, listOf(notepad, edge), squad)
        val motion = Lab.Motion(run)
        run.onFrame = { motion.step() }
        run.go(6f)
        val roamers = run.pets.filter { it.spot == Spot.ROAM }
        sitOn(run, roamers[0], 22, 0.3f); sitOn(run, roamers[1], 22, 0.7f); sitOn(run, roamers[2], 21, 0.5f)
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        fun snap(label: String) {
            val found = Lab.check(run, "[%.1fs %s]".format(run.t, label))
            frames += Lab.shot(run) to "%.1fs %s".format(run.t, label)
            Lab.say("== %.1fs %s: riders %s".format(run.t, label, riders(run)))
            found.forEach { Lab.say("  $it") }
        }
        snap("three on windows")
        // drag Notepad 240pt to the right over a second; how far behind its window is the rider, frame by frame?
        val rider = roamers[2]
        var worstLag = 0f
        var sumLag = 0f; var n = 0
        val x0 = rider.x / pc.scale - notepad.box.l
        for (i in 1..60) {
            val dx = i * 4f
            run.real = listOf(notepad.copy(box = notepad.box.copy(l = notepad.box.l + dx, r = notepad.box.r + dx)), edge)
            run.go(1f / 60f) 
            if (rider.surface == Surf.SHELF) {
                val lag = (notepad.box.l + dx + x0) - rider.x / pc.scale
                worstLag = max(worstLag, abs(lag)); sumLag += abs(lag); n++
            }
            if (i == 30) snap("Notepad being dragged right (half way)")
        }
        Lab.say("riding a window dragged at 240pt/s: the rider trails its spot on the window by up to ${"%.1f".format(worstLag)}pt (mean ${"%.1f".format(sumLag / max(1, n))}pt) over $n frames")
        run.go(1.5f) 
        val np2 = run.real[0]
        snap("Notepad dropped at its new place")
        // Edge to the front, maximised: WinProbe leaves maximised windows out altogether
        run.real = listOf(Lab.maximised(pc, 22, "Edge"), np2)
        run.go(0.2f) 
        snap("Edge maximised in front (0.2s)")
        run.go(6f) 
        snap("Edge maximised in front (6s later)")
        run.go(20f) 
        snap("Edge maximised in front (26s later)")
        // restored
        run.real = listOf(edge, np2)
        run.go(6f) 
        sitOn(run, roamers[0], 22, 0.4f)
        snap("Edge restored")
        // snapped to the left half (Win+Left), in front
        run.real = listOf(edge.copy(box = Box(0f, 0f, pc.w / 2f, pc.h - 48f)), np2)
        run.go(0.3f) 
        snap("Edge snapped to the left half")
        run.go(5f) 
        // Notepad gets narrower under its rider
        sitOn(run, roamers[2], 21, 0.85f)
        snap("rider near Notepad's right end")
        for (i in 1..30) {
            val r = np2.box.r - i * 8f
            run.real = listOf(run.real[0], np2.copy(box = np2.box.copy(r = r)))
            run.go(1f / 30f) 
        }
        snap("Notepad resized narrower")
        run.go(3f) 
        // minimise Notepad (gone from the list)
        sitOn(run, roamers[1], 21, 0.4f)
        val beforeMin = run.real
        run.real = listOf(run.real[0])
        run.go(0.25f) 
        snap("Notepad minimised (0.25s)")
        run.go(4f) 
        // back, then shaken left and right
        run.real = beforeMin
        run.go(3f) 
        sitOn(run, roamers[1], 21, 0.5f)
        val base = run.real[1]
        for (i in 1..12) {
            val dx = if (i % 2 == 0) 0f else 60f
            run.real = listOf(run.real[0], base.copy(box = base.box.copy(l = base.box.l + dx, r = base.box.r + dx)))
            run.go(0.1f) 
            if (i == 7) snap("Notepad shaken")
        }
        run.go(0.4f) 
        snap("after the shake")
        run.go(4f) 
        // close Edge with someone on it
        run.real = listOf(edge, base)
        run.go(4f) 
        sitOn(run, roamers[0], 22, 0.5f)
        run.real = listOf(base)
        run.go(0.2f) 
        snap("Edge closed (0.2s)")
        run.go(3f) 
        snap("Edge closed (3s)")
        motion.summary().forEach { Lab.say("  motion: $it") }
        Lab.save(Lab.sheet(frames, 3, 640), "sheet-windows")
        frames.forEachIndexed { i, f -> Lab.save(f.first, "windows-%02d".format(i)) }
        Lab.flush("windows")
    }

    /** A window right under the top of the screen (Floofs' own window opens 20pt from the top on most laptops). */
    @Test
    fun windowNearTheTopOfTheScreen() {
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        for (pc in listOf(Lab.Pc("1024x768 100% (the build machine)", 1024, 768, 1f, apps = 4), Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f))) {
            val h = pc.h - 48f
            val appH = min(900f, h - 40f)
            val appW = min(1300f, pc.w - 100f)
            // as AppWindow places it: centred in the work area
            val floofs = Lab.RWin(31, "Floofs", Box((pc.w - appW) / 2f, (h - appH) / 2f, (pc.w + appW) / 2f, (h + appH) / 2f))
            val term = Lab.RWin(32, "Terminal", Box(25f, 26f, 1055f, 654f))
            val run = Lab.Run(pc, listOf(floofs, term), Life.starterSquad())
            run.go(5f)
            val r = run.pets.filter { it.spot == Spot.ROAM }
            sitOn(run, r[0], 31, 0.5f)
            run.go(2f)
            val found = Lab.check(run, "[${pc.name}]")
            Lab.say("== ${pc.name}: Floofs window top at ${floofs.box.t}pt; riders ${riders(run)}")
            found.forEach { Lab.say("  $it") }
            val img = Lab.shot(run)
            frames += Lab.crop(img, 0, 0, pc.pxW, (pc.pxH * 0.3f).toInt(), 1f) to "${pc.name}: Floofs' window opens ${floofs.box.t.toInt()}pt from the top"
        }
        Lab.save(Lab.sheet(frames, 1, 1400), "sheet-top-window")
        Lab.flush("top-window")
    }

    /** A window whose top edge is partly behind the one in front (35%: still counted as a shelf). */
    @Test
    fun partlyCoveredWindowEdge() {
        val pc = Lab.Pc("1920x1080 125%", 1920, 1080, 1.25f, apps = 7)
        val front = Lab.RWin(41, "Notepad", Box(820f, 120f, 1300f, 560f))
        val back = Lab.RWin(42, "Edge", Box(200f, 200f, 1060f, 700f))
        val squad = Lab.squadOf(Spot.ROAM, Spot.ROAM, Spot.ROAM, Spot.ROAM, Spot.ROAM, Spot.ROAM)
        val run = Lab.Run(pc, listOf(front, back), squad)
        run.go(4f)
        var hidden = 0; var onBack = 0; var samples = 0
        var firstShot: org.jetbrains.skia.Image? = null
        // put two of them on the covered part, as a leap or a roam would
        val sh = run.life.world.shelf("win:42")!!
        for ((i, p) in run.pets.take(2).withIndex()) {
            var tries = 0
            while (!run.life.engine.idleSitter(p) && tries++ < 40) run.go(0.25f)
            run.life.engine.leapOnto(p, sh.id, (900f + i * 90f) * pc.scale)
            run.go(1.5f)
        }
        val forced = Lab.check(run, "[forced onto the covered part]")
        forced.forEach { Lab.say("  $it") }
        firstShot = Lab.shot(run)
        // and how often it happens by itself over five minutes
        run.go(30f)
        repeat(600) {
            run.go(0.5f)
            samples++
            for (p in run.pets) if (p.surface == Surf.SHELF && p.surfId == "win:42" && p.mode == Mode.PERCH) {
                onBack++
                if (p.x / pc.scale > front.box.l && p.x / pc.scale < front.box.r) {
                    if (hidden == 0) Lab.save(Lab.crop(Lab.shot(run), 0, 0, pc.pxW, (pc.pxH * 0.6f).toInt()), "covered-edge-natural")
                    hidden++
                }
            }
        }
        Lab.say("over 5 minutes, ${run.pets.size} roamers: $onBack floof-samples sitting on Edge's top, $hidden of them on the part hidden behind Notepad")
        Lab.save(Lab.crop(firstShot!!, 0, 0, pc.pxW, (pc.pxH * 0.6f).toInt()), "covered-edge")
        Lab.flush("covered-edge")
    }

    // ------------------------------------------------------------------ drag and throw: what WinStage's trail measures

    /** WinStage.handle/finish, the same arithmetic as the code under review (round 2: times since the press). */
    private fun winStageVelocity(samples: List<FloatArray>, t0: Long): FloatArray {
        val trail = ArrayDeque<FloatArray>()
        val first = samples.first()
        val since = t0 + first[2].toLong()
        fun t(at: Long) = (at - since).toFloat()
        trail.addLast(floatArrayOf(first[0], first[1], 0f))
        for (s in samples.drop(1)) {
            val now = t0 + s[2].toLong()
            trail.addLast(floatArrayOf(s[0], s[1], t(now)))
            while (trail.size > 2 && t(now) - trail.first()[2] > 120f) trail.removeFirst()
        }
        val a = trail.first(); val b = trail.last()
        val dt = ((b[2] - a[2]) / 1000f).coerceAtLeast(0.016f)
        return floatArrayOf((b[0] - a[0]) / dt, (b[1] - a[1]) / dt, dt, trail.size.toFloat())
    }

    @Test
    fun dragAndDropOntoAWindow() {
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f)
        val notepad = Lab.RWin(21, "Notepad", Box(700f, 300f, 1150f, 620f))
        val now = System.currentTimeMillis()
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        for (how in listOf("as on a Mac (the last 100ms)", "as WinStage measures it")) {
            val run = Lab.Run(pc, listOf(notepad), Lab.squadOf(Spot.ROAM, Spot.ROAM))
            run.go(6f)
            val p = run.pets.first { run.life.engine.idleSitter(it) || true }
            var tries = 0
            while (!run.life.engine.idleSitter(p) && tries++ < 40) run.go(0.25f)
            val k = pc.scale
            val sx = p.x; val sy = p.y - run.life.engine.heightOf(p) * 0.5f
            // a slow, careful carry up onto Notepad's top over 1.2 s, held still for a moment, then let go
            val tx = (notepad.box.l + 200f) * k; val ty = (notepad.box.t - 40f) * k
            run.life.pickUp(p, sx, sy)
            val samples = ArrayList<FloatArray>()
            val steps = 72
            for (i in 0..steps) {
                val u = i / steps.toFloat()
                val e = u * u * (3f - 2f * u)
                val x = sx + (tx - sx) * e; val y = sy + (ty - sy) * e
                samples += floatArrayOf(x, y, i * 1000f / 60f)
                run.life.dragTo(p, x, y)
                run.go(1f / 60f)
            }
            for (i in 1..12) { samples += floatArrayOf(tx, ty, (steps + i) * 1000f / 60f); run.go(1f / 60f) }
            val v = if (how.startsWith("as WinStage")) winStageVelocity(samples, now).also {
                Lab.say("WinStage's trail at release: ${it[3].toInt()} points over ${"%.3f".format(it[2])}s -> throw ${(hypot(it[0], it[1]) / k).toInt()}pt/s (engine caps at 5200 x dp)")
            } else floatArrayOf(0f, 0f)
            run.life.release(p, v[0], v[1])
            run.go(0.25f)
            frames += Lab.shot(run) to "$how: 0.25s after letting go"
            run.go(1.5f)
            frames += Lab.shot(run) to "$how: 1.75s after: ${p.mode} on ${p.surface}"
            Lab.say("== drop $how: ${p.member.name} ended ${p.mode} on ${p.surface} ${p.surfId ?: ""} at ${(p.x / k).toInt()},${(p.y / k).toInt()}, act ${p.act}")
        }
        // the precision itself
        val t = System.currentTimeMillis()
        Lab.say("currentTimeMillis()=$t as Float=${t.toFloat().toLong()} (off by ${t - t.toFloat().toLong()} ms); consecutive frames ${t + 16} -> ${(t + 16).toFloat().toLong()}; Float step here = ${Math.ulp(t.toFloat())} ms")
        Lab.save(Lab.sheet(frames, 2, 900), "sheet-drag-drop")
        Lab.flush("drag")
    }

    // ------------------------------------------------------------------ bubbles of the clock floof (it naps on the taskbar)

    @Test
    fun bubblesOfTheTaskbarFloofs() {
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f)
        val run = Lab.Run(pc, listOf(Lab.RWin(21, "Notepad", Box(700f, 300f, 1150f, 620f))), Life.starterSquad())
        run.go(12f)
        val clock = run.pets.first { it.spot == Spot.CLOCK }
        val batt = run.pets.first { it.spot == Spot.BATTERY }
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        fun bubbleBox(p: Pet): RectF? {
            val s = Surface.makeRasterN32Premul(pc.pxW, pc.pxH)
            run.life.engine.drawBubbleOf(android.graphics.Canvas(s.canvas, pc.pxW, pc.pxH), p)
            val bm = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(pc.pxW, pc.pxH); s.readPixels(it, 0, 0) }
            val px = bm.readPixels() ?: return null
            var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var r = -1; var b = -1
            for (y in 0 until pc.pxH) for (x in 0 until pc.pxW) if ((px[(y * pc.pxW + x) * 4 + 3].toInt() and 0xFF) > 40) { l = min(l, x); r = max(r, x); t = min(t, y); b = max(b, y) }
            return if (r < 0) null else RectF(l / pc.scale, t / pc.scale, r / pc.scale, b / pc.scale)
        }
        for ((label, act) in listOf<Pair<String, () -> Unit>>(
            "clock floof sulks at a friend (text bubble)" to { clock.setAct(Act.SULK, 3f, text = "💢") },
            "the hour strikes (clock floof)" to { run.life.engine.onEvent(app.thematic.engine.PhoneEvent.Hour(15)) },
            "battery floof unplugged" to { run.life.engine.onEvent(app.thematic.engine.PhoneEvent.Battery(72, true)); run.life.engine.onEvent(app.thematic.engine.PhoneEvent.PowerDisconnected) },
            "clock floof hungry" to { clock.hunger = 10f; clock.setAct(Act.HUNGRY, 5f, app.thematic.character.Prop.SIGN, text = "feed me!") },
        )) {
            act()
            run.go(0.5f)
            val who = if (label.startsWith("battery")) batt else clock
            val bb = bubbleBox(who)
            Lab.say("== $label: ${who.member.name} ${who.stance} at ${(who.x / pc.scale).toInt()},${(who.y / pc.scale).toInt()}, act ${who.act} prop ${who.actProp} text ${who.actText}; bubble at ${bb?.let { "${it.left.toInt()},${it.top.toInt()}-${it.right.toInt()},${it.bottom.toInt()}" } ?: "none"}")
            frames += Lab.shot(run) to label
            run.go(4f)
        }
        Lab.save(Lab.sheet(frames, 2, 900), "sheet-bubbles")
        Lab.flush("bubbles")
    }

    // ------------------------------------------------------------------ three minutes of a day, Windows next to a Mac

    @Test
    fun aDayOutOnWindowsAndOnAMac() {
        val squad = Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.SIGNAL, Spot.CAMERA, Spot.APPS, Spot.ROAM, Spot.ROAM, Spot.ROAM)
        val pc = Lab.Pc("1920x1080 125%", 1920, 1080, 1.25f, apps = 7)
        val wins = listOf(
            Lab.RWin(21, "Notepad", Box(880f, 330f, 1340f, 640f)),
            Lab.RWin(22, "Edge", Box(120f, 120f, 940f, 640f)),
            Lab.RWin(23, "Explorer", Box(600f, 60f, 1400f, 500f)),
        )
        Lab.dayOut(Lab.Run(pc, wins, squad), "Windows 1920x1080 125%", "sheet-day-windows")
        Lab.flush("day-windows")
    }

    // ------------------------------------------------------------------ taskbar hidden, on top; big floofs

    @Test
    fun autoHideTopTaskbarAndBigFloofs() {
        val wins = listOf(Lab.RWin(21, "Notepad", Box(700f, 300f, 1150f, 620f)), Lab.RWin(22, "Edge", Box(90f, 110f, 760f, 560f)))
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        val squad = Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.SIGNAL, Spot.CAMERA, Spot.ROAM, Spot.ROAM)
        for ((pc, scale) in listOf(
            Lab.Pc("auto-hide 1920x1080 150%", 1920, 1080, 1.5f, autoHide = true) to 1f,
            Lab.Pc("Win10 taskbar on top 1920x1080 100%", 1920, 1080, 1f, os = 10, top = true) to 1f,
            Lab.Pc("XL floofs 1366x768 100%", 1366, 768, 1f, apps = 5) to 1.7f,
            Lab.Pc("XL floofs 1920x1080 150%", 1920, 1080, 1.5f) to 1.7f,
            Lab.Pc("S floofs 3840x2160 150%", 3840, 2160, 1.5f, battery = false) to 0.8f,
        )) {
            val run = Lab.Run(pc, wins, squad, scale = scale)
            val motion = Lab.Motion(run)
            run.onFrame = { motion.step() }
            run.go(30f) 
            val found = Lab.check(run, "[${pc.name}]")
            Lab.say("== ${pc.name}: ${Lab.describe(run)}")
            found.forEach { Lab.say("  $it") }
            motion.summary().forEach { Lab.say("  motion: $it") }
            frames += Lab.shot(run) to pc.name
        }
        // auto-hide: a maximised window then covers the whole screen; WinProbe calls that full screen
        val pc = Lab.Pc("auto-hide 1920x1080 150%", 1920, 1080, 1.5f, autoHide = true)
        val run = Lab.Run(pc, listOf(Lab.maximised(pc, 22, "Edge")), squad)
        run.go(10f)
        Lab.say("== auto-hide taskbar + a maximised Edge: desk.fullScreen=${run.desk.fullScreen}, hidden: ${run.pets.count { it.mode == Mode.HIDDEN }} of ${run.pets.size}")
        frames += Lab.shot(run) to "auto-hide + maximised Edge: everyone hidden?"
        Lab.save(Lab.sheet(frames, 3, 640), "sheet-taskbar-variants")
        frames.forEachIndexed { i, f -> Lab.save(f.first, "variant-%02d".format(i)) }
        Lab.flush("variants")
    }

    // ------------------------------------------------------------------ close-ups: Start, an app button, the tray

    @Test
    fun closeUpsOfTheTaskbarSeats() {
        val shots = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        for (pc in listOf(
            Lab.Pc("Win11 1366x768 100%", 1366, 768, 1f, apps = 5),
            Lab.Pc("Win11 1920x1080 150%", 1920, 1080, 1.5f, apps = 6),
            Lab.Pc("Win10 1920x1080 100%", 1920, 1080, 1f, os = 10, apps = 8),
            Lab.Pc("Win10 1920x1080 125%", 1920, 1080, 1.25f, os = 10, apps = 8),
        )) {
            val squad = Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.CAMERA, Spot.ROAM)
            val run = Lab.Run(pc, emptyList(), squad)
            run.go(3f)
            val l = Lab.layout(pc)
            val roamer = run.pets.first { it.spot == Spot.ROAM }
            val b = l.apps[2]
            val k = pc.scale
            roamer.roam = app.thematic.engine.Goal(Surf.ICON, (b.l + b.r) / 2f * k, b.t * k + 5f * run.life.world.dp, "dock:b2"); roamer.roamT = 999f
            run.life.world.version++
            run.go(20f)
            val found = Lab.check(run, "[${pc.name}]")
            Lab.say("== ${pc.name}: ${Lab.describe(run)}"); found.forEach { Lab.say("  $it") }
            val img = Lab.shot(run)
            val bar = l.taskbar!!
            val y0 = ((bar.t - 70f) * k).toInt(); val y1 = (bar.b * k).toInt()
            val z = 3f / k
            l.start?.let { s -> shots += Lab.crop(img, ((s.l - 40f) * k).toInt(), y0, ((s.r + 60f) * k).toInt(), y1, z) to "${pc.name}: the camera floof on Start" }
            shots += Lab.crop(img, ((b.l - 50f) * k).toInt(), y0, ((b.r + 50f) * k).toInt(), y1, z) to "${pc.name}: a roamer on an app button"
            shots += Lab.crop(img, ((l.wifi!!.l - 120f) * k).toInt(), y0, pc.pxW, y1, z) to "${pc.name}: the tray"
        }
        Lab.save(Lab.sheet(shots, 3, 620), "sheet-closeups")
        Lab.flush("closeups")
    }

    // ------------------------------------------------------------------ call them over, snack time, away and back

    @Test
    fun callOverSnackAwayAndBack() {
        val pc = Lab.Pc("1920x1080 125%", 1920, 1080, 1.25f, apps = 7)
        val wins = listOf(Lab.RWin(21, "Notepad", Box(880f, 330f, 1340f, 640f)), Lab.RWin(22, "Edge", Box(120f, 120f, 940f, 640f)))
        val run = Lab.Run(pc, wins, Life.starterSquad())
        val motion = Lab.Motion(run)
        run.onFrame = { motion.step() }
        run.go(15f) 
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        fun take(label: String, crop: Boolean = true) {
            val img = Lab.shot(run)
            val k = pc.scale
            frames += (if (crop) Lab.crop(img, 0, ((pc.h - 260f) * k).toInt(), pc.pxW, pc.pxH, 1f) else img) to "%.1fs %s".format(run.t, label)
            Lab.check(run, "[%.1fs ".format(run.t) + label + "]").forEach { Lab.say("  $it") }
        }
        take("before")
        Lab.say("call them over -> ${run.life.callThemOver()}")
        repeat(8) { run.go(1.5f) ; take("called over") }
        run.life.feedAll()
        repeat(4) { run.go(0.6f) ; take("snack time", crop = it == 0) }
        run.idle = 900.0
        repeat(5) { run.go(8f) ; take("nobody at the PC") }
        run.idle = 0.0
        repeat(3) { run.go(1.2f) ; take("back") }
        Lab.say("== ${Lab.describe(run)}")
        motion.summary().forEach { Lab.say("  motion: $it") }
        Lab.save(Lab.sheet(frames.filter { it.first.height < 400 }, 2, 960), "sheet-callover")
        frames.filter { it.first.height >= 400 }.forEachIndexed { i, f -> Lab.save(f.first, "snack-$i") }
        Lab.flush("callover")
    }

    // ------------------------------------------------------------------ the tray menu under the floofs; Start moving when an app opens

    private fun shotOn(run: Lab.Run, painted: Lab.Pc, extra: (org.jetbrains.skia.Canvas) -> Unit = {}): org.jetbrains.skia.Image {
        val s = Surface.makeRasterN32Premul(painted.pxW, painted.pxH)
        Lab.paint(s.canvas, painted, run.real)
        extra(s.canvas)
        run.life.draw(android.graphics.Canvas(s.canvas, s.width, s.height))
        return s.makeImageSnapshot()
    }

    @Test
    fun trayMenuAndStartMoving() {
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        // 1. Floofs' own tray menu (WinTrayMenu: 256 x 287 points, above the pointer), opened from its icon in the tray.
        //    WinStage puts every floof window back on top of the "always on top" ones every 750 ms: the floofs end up over it.
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f, apps = 6)
        val run = Lab.Run(pc, emptyList(), Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.SIGNAL, Spot.ROAM))
        run.go(20f)
        val l = Lab.layout(pc)
        val icon = l.trayApps.first()
        val px = (icon.l + icon.r) / 2f; val py = (icon.t + icon.b) / 2f
        val w = 256f; val h = 8f + 7 * 36f + 3 * 9f
        val mx = if (px + w > pc.w - 4f) px - w else px
        val my = py - h - 8f
        val k = pc.scale
        val img = shotOn(run, pc) { c ->
            val p = Paint().also { it.isAntiAlias = true }
            p.color = 0xFFE5E5E5.toInt(); c.drawRRect(RRect.makeXYWH(mx * k - 1f, my * k - 1f, w * k + 2f, h * k + 2f, 8f * k), p)
            p.color = 0xFFF9F9F9.toInt(); c.drawRRect(RRect.makeXYWH(mx * k, my * k, w * k, h * k, 8f * k), p)
            val f = Font(Lab.ui, 14f * k); val fb = Font(Lab.uiBold, 14f * k)
            p.color = 0xFF1A1A1A.toInt()
            var y = my + 4f
            for (line in listOf("Open Floofs", null, "Call them over", "Snack time", "Hide for an hour", null, "Open when I sign in", "Copy report", null, "Exit")) {
                if (line == null) { p.color = 0xFFE5E5E5.toInt(); c.drawRect(Rect.makeXYWH(mx * k, (y + 4f) * k, w * k, 1f * k), p); p.color = 0xFF1A1A1A.toInt(); y += 9f; continue }
                c.drawString(line, (mx + 40f) * k, (y + 23f) * k, if (line == "Open Floofs") fb else f, p); y += 36f
            }
        }
        frames += Lab.crop(img, ((mx - 120f) * k).toInt(), ((my - 20f) * k).toInt(), pc.pxW, pc.pxH, 1f) to "Floofs' tray menu, as it is ~1s after opening: floofs re-raised on top"
        val menuBox = Box(mx, my, mx + w, my + h)
        val r = RectF()
        for (p in run.pets) {
            run.life.engine.visualBounds(p, r)
            val over = r.left / k < menuBox.r && r.right / k > menuBox.l && r.top / k < menuBox.b && r.bottom / k > menuBox.t
            if (over) Lab.say("tray menu: ${p.member.name}/${p.spot} at ${(p.x / k).toInt()},${(p.y / k).toInt()} overlaps the menu (menu ${menuBox.l.toInt()},${menuBox.t.toInt()}-${menuBox.r.toInt()},${menuBox.b.toInt()})")
        }
        // 2. Windows 11 centres its buttons: an app opening shifts Start (and every button) by half a button.
        //    Floofs reads the taskbar every 4 seconds (15 when you're away): until then the camera floof sits off Start.
        val before = Lab.Pc("1366x768 100%", 1366, 768, 1f, apps = 5)
        val after = before.copy(apps = 6)
        val r2 = Lab.Run(before, emptyList(), Lab.squadOf(Spot.CAMERA, Spot.CLOCK))
        r2.go(12f)
        val cam = r2.pets.first { it.spot == Spot.CAMERA }
        val sb = Lab.layout(before).start!!; val sa = Lab.layout(after).start!!
        Lab.say("Start button: ${sb.l.toInt()}-${sb.r.toInt()} with 5 apps, ${sa.l.toInt()}-${sa.r.toInt()} with 6; camera floof at ${(cam.x).toInt()}")
        fun startCrop(i: org.jetbrains.skia.Image) = Lab.crop(i, (sa.l - 80f).toInt(), (sa.t - 80f).toInt(), (sb.r + 260f).toInt(), 768, 3f)
        frames += startCrop(shotOn(r2, before)) to "Start with 5 apps: camera floof on it"
        r2.go(2f)
        frames += startCrop(shotOn(r2, after)) to "an app opened, 2s later: Start has moved, the floof hasn't (taskbar read every 4s)"
        // the reading arrives
        val motion = Lab.Motion(r2)
        r2.onFrame = { motion.step() }
        val x0 = cam.x
        r2.real = emptyList()
        val run2 = r2
        // swap the desk for the new layout from here on
        val newDesk = Lab.desk(after, emptyList())
        var t = 0f
        val track = ArrayList<String>()
        while (t < 3f) {
            run2.life.update(newDesk, 1f / 60f); run2.life.frame(1f / 60f); t += 1f / 60f; motion.step()
            if ((t * 60).toInt() % 10 == 0) track += "%.2fs %s x=%d vis=%.2f".format(t, cam.mode, cam.x.toInt(), cam.vis)
        }
        Lab.say("after the new reading the camera floof goes from x=${x0.toInt()} to ${cam.x.toInt()}: " + track.joinToString("; "))
        frames += startCrop(shotOn(run2, after)) to "after the new reading (3s)"
        motion.summary().forEach { Lab.say("  motion: $it") }
        Lab.save(Lab.sheet(frames, 2, 900), "sheet-traymenu-start")
        Lab.flush("traymenu-start")
    }

    /** The build machine's terminal (25..1055 on a 1024-wide screen): a window hanging off the side of the screen. */
    @Test
    fun windowPartlyOffTheScreen() {
        val pc = Lab.Pc("1024x768 100%", 1024, 768, 1f, apps = 4)
        val term = Lab.RWin(31, "Terminal", Box(330f, 200f, 1360f, 640f))
        val run = Lab.Run(pc, listOf(term), Lab.squadOf(Spot.ROAM, Spot.ROAM, Spot.ROAM, Spot.ROAM))
        run.go(5f)
        val sh = run.life.world.shelf("win:31")
        Lab.say("shelf for a window at 330..1360 on a 1024-wide screen: ${sh?.rect?.left?.toInt()}..${sh?.rect?.right?.toInt()} px")
        // one of them goes up there, then everyone lives normally for four minutes
        val p = run.pets.first()
        sitOn(run, p, 31, 0.3f)
        var off = 0; var cut = 0; var on = 0; var samples = 0
        var shot: org.jetbrains.skia.Image? = null
        repeat(480) {
            run.go(0.5f)
            samples++
            for (q in run.pets) if (q.surface == Surf.SHELF && q.mode != Mode.HIDDEN) {
                on++
                if (q.x > pc.w) off++
                val m = Lab.mask(run, q)
                if (m != null && m.br > pc.pxW) { cut++; if (shot == null) shot = Lab.shot(run) }
            }
        }
        Lab.say("4 minutes, 4 roamers: $on floof-samples on the terminal's top; $cut of them cut by the screen's right edge, $off with their middle past it")
        shot?.let { Lab.save(it, "offscreen-window") }
        Lab.flush("offscreen")
    }

    // ------------------------------------------------------------------ round 2: art styles on the taskbar, pops at take-off and landing

    private fun ofStyle(st: app.thematic.character.ArtStyle, spot: Spot? = null, not: Set<String> = emptySet()) =
        Packs.allMembers.first { it.look.style == st && it.id !in not && (spot == null || it.spot == spot) }

    @Test
    fun artStylesOnTheTaskbarWalkHopAndLand() {
        val styles = app.thematic.character.ArtStyle.values().toList()
        val used = HashSet<String>()
        val squad = ArrayList<Member>()
        // a clock and a battery floof in two different styles, and one roamer of every style
        squad += (Packs.allMembers.firstOrNull { it.spot == Spot.CLOCK && it.look.style == app.thematic.character.ArtStyle.PIXEL } ?: ofStyle(app.thematic.character.ArtStyle.PIXEL)).also { used += it.id }
        squad += (Packs.allMembers.firstOrNull { it.spot == Spot.BATTERY && it.look.style == app.thematic.character.ArtStyle.LINE } ?: ofStyle(app.thematic.character.ArtStyle.LINE)).also { used += it.id }
        for (st in styles) squad += ofStyle(st, null, used).also { used += it.id }
        Lab.say("squad: " + squad.joinToString { "${it.name} ${it.look.style} ${it.spot}" })
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f, apps = 6)
        val wins = listOf(Lab.RWin(21, "Notepad", Box(700f, 330f, 1150f, 620f)), Lab.RWin(22, "Edge", Box(90f, 150f, 760f, 560f)))
        val run = Lab.Run(pc, wins, squad)
        val e = run.life.engine
        val dp = run.life.world.dp
        val prev = HashMap<Pet, FloatArray>()
        val pops = HashMap<String, Int>()
        val popEx = HashMap<String, String>()
        val all = ArrayList<String>()
        var t = 0f
        run.go(3f)
        while (run.t < 150f) {
            run.go(1f / 60f) { r ->
                for (p in r.pets) {
                    val shift = DeskFeet.shift(e, p)
                    val pr = prev[p]
                    prev[p] = floatArrayOf(shift, p.y, p.mode.ordinal.toFloat(), p.vis)
                    if (pr == null || p.vis < 0.95f || pr[3] < 0.95f) continue
                    // the drawing jumps by the change of shift while the body itself barely moved
                    if (abs(shift - pr[0]) > 0.5f && abs(p.y - pr[1]) < 1.5f * dp) {
                        val key = "${p.member.look.style} ${Mode.values()[pr[2].toInt()]}->${p.mode} by ${"%.1f".format((shift - pr[0]) / dp)}pt"
                        pops[key] = (pops[key] ?: 0) + 1
                        popEx.putIfAbsent(key, "%.2fs %s on %s".format(r.t, p.member.name, p.surface))
                    }
                }
            }
            if ((run.t * 2f).toInt() != (t * 2f).toInt()) all += Lab.check(run, "[%.1fs]".format(run.t))
            t = run.t
        }
        Lab.say("== drawing pops (the floof's picture jumps while its body stays put), 147s, ${squad.size} floofs:")
        pops.entries.sortedByDescending { it.value }.forEach { Lab.say("  ${it.value}x ${it.key}   e.g. ${popEx[it.key]}") }
        val byKind = all.groupBy { it.substringAfter("] ").substringBefore(' ') }
        for ((k, v) in byKind) Lab.say("  $k ${v.size}x; e.g. ${v.take(3).joinToString(" | ")}")
        // a pixel floof on the taskbar leaps up onto Notepad: the frames around the take-off, 60 a second, close up
        val pix = run.pets.first { it.member.look.style == app.thematic.character.ArtStyle.PIXEL && it.spot != Spot.CLOCK }
        var tries = 0
        while (!(e.idleSitter(pix) && pix.surface == Surf.FLOOR) && tries++ < 240) run.go(0.25f)
        val k = pc.scale
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        fun grab(label: String) {
            val img = Lab.shot(run)
            val cx = pix.x; val cy = (Lab.layout(pc).taskbar!!.t * k)
            frames += Lab.crop(img, (cx - 70f * k).toInt(), (cy - 90f * k).toInt(), (cx + 70f * k).toInt(), (cy + 20f * k).toInt(), 4f / k) to label
        }
        if (pix.surface == Surf.FLOOR) {
            grab("sitting (PERCH, shifted ${DeskFeet.shift(e, pix) / dp}pt)")
            val ok = e.leapOnto(pix, "win:21", (900f) * k)
            Lab.say("leap onto Notepad: $ok")
            grab("frame 0 of the leap (JUMP crouch, shift ${DeskFeet.shift(e, pix) / dp}pt)")
            for (i in 1..4) { run.go(1f / 60f); grab("frame $i (${pix.mode}, shift ${DeskFeet.shift(e, pix) / dp}pt)") }
        }
        if (frames.isNotEmpty()) Lab.save(Lab.sheet(frames, 3, 420), "sheet-pixel-takeoff")
        Lab.save(Lab.shot(run), "art-styles-whole")
        Lab.flush("art-styles")
    }

    // ------------------------------------------------------------------ round 2: friends meeting on the taskbar

    @Test
    fun friendsMeetOnTheTaskbar() {
        val pc = Lab.Pc("1920x1080 125%", 1920, 1080, 1.25f, apps = 7)
        val frames = ArrayList<Pair<org.jetbrains.skia.Image, String>>()
        repeat(6) { attempt ->
            val run = Lab.Run(pc, emptyList(), Life.starterSquad() + Lab.squadOf(Spot.ROAM, Spot.ROAM))
            run.go(12f)
            val called = run.life.callThemOver()
            val pair = run.pets.filter { it.meet != null }
            val m = pair.firstOrNull()?.meet
            var phase1At = -1f; var dist1 = -1f
            var tt = 0f
            while (tt < 25f && m != null) {
                run.go(0.1f); tt += 0.1f
                if (m.phase == 1 && phase1At < 0f) {
                    phase1At = tt; dist1 = abs(m.a.x - m.b.x)
                    if (dist1 > 2.5f * m.gap) Lab.save(Lab.shot(run), "meet-far-apart-$attempt")
                }
                if (m.phase == 1 && tt - phase1At > 0.8f && frames.size < 12) {
                    val img = Lab.shot(run)
                    val k = pc.scale
                    val cx = (m.a.x + m.b.x) / 2f
                    frames += Lab.crop(img, (cx - 200f * k).toInt(), ((pc.h - 150f) * k).toInt(), (cx + 200f * k).toInt(), pc.pxH, 1.5f / k) to "${m.kind}: ${m.a.member.name}+${m.b.member.name} ${(abs(m.a.x - m.b.x) / k).toInt()}pt apart (meant ${(2 * m.gap / k).toInt()})"
                    break
                }
            }
            Lab.say("call #$attempt -> $called: ${m?.kind} ${m?.a?.member?.name}+${m?.b?.member?.name}; meant ${m?.let { (2 * it.gap / pc.scale).toInt() }}pt apart; " +
                "when it began they were ${if (dist1 >= 0) (dist1 / pc.scale).toInt() else -1}pt apart (after ${"%.1f".format(phase1At)}s)")
        }
        Lab.save(Lab.sheet(frames, 2, 700), "sheet-meet-taskbar")
        Lab.flush("meet-windows")
    }

    @Test
    fun bottomProfile() {
        val pc = Lab.Pc("1366x768 100% laptop", 1366, 768, 1f, apps = 5)
        val run = Lab.Run(pc, emptyList(), Life.starterSquad() + listOf(ofStyle(app.thematic.character.ArtStyle.PIXEL), ofStyle(app.thematic.character.ArtStyle.LINE), ofStyle(app.thematic.character.ArtStyle.SOFT)))
        run.go(20f)
        val edge = Lab.layout(pc).taskbar!!.t
        for (p in run.pets) {
            if (p.mode != Mode.PERCH) continue
            val m = Lab.mask(run, p, 1) ?: continue
            val e = run.life.engine
            val r = RectF(); e.visualBounds(p, r)
            val l = r.left.toInt() - 4; val t = r.top.toInt() - 4; val w = (r.width() + 8).toInt(); val h = (r.height() + 8).toInt()
            val s = Surface.makeRasterN32Premul(w, h)
            s.canvas.translate(-l.toFloat(), -t.toFloat())
            e.drawPet(android.graphics.Canvas(s.canvas, pc.pxW, pc.pxH), p)
            val bm = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(w, h); s.readPixels(it, 0, 0) }
            val px = bm.readPixels()!!
            val rows = StringBuilder()
            for (y in (edge - 6f).toInt()..(edge + 6f).toInt()) {
                val j = y - t; if (j !in 0 until h) continue
                var mx = 0; var n = 0
                for (i in 0 until w) { val a = px[(j * w + i) * 4 + 3].toInt() and 0xFF; mx = max(mx, a); if (a > 96) n++ }
                rows.append(" y${y - edge.toInt()}:max$mx/n$n")
            }
            Lab.say("${p.member.name} ${p.member.look.style} ${p.stance} on ${p.surface} feet y=${p.y - edge} shift=${DeskFeet.shift(e, p)}:$rows")
        }
        Lab.flush("bottom-profile")
    }

    // ------------------------------------------------------------------ round 2: walking along the taskbar's edge (floor 2dp higher)

    @Test
    fun walkingAlongTheTaskbar() {
        val pc = Lab.Pc("1920x1080 150%", 1920, 1080, 1.5f, apps = 6)
        val styles = app.thematic.character.ArtStyle.values().toList()
        val squad = styles.map { ofStyle(it) }
        val run = Lab.Run(pc, emptyList(), squad)
        run.go(8f)
        val k = pc.scale
        val edge = Lab.layout(pc).taskbar!!.t * k
        val e = run.life.engine
        for (p in run.pets) {
            var tries = 0
            while (!(e.idleSitter(p) && p.surface == Surf.FLOOR) && tries++ < 80) run.go(0.25f)
            if (p.surface != Surf.FLOOR) { Lab.say("${p.member.name}: never sat on the taskbar"); continue }
            val to = if (p.x > pc.pxW / 2f) p.x - 500f * k else p.x + 500f * k
            if (!e.strollTo(p, to)) { Lab.say("${p.member.name}: wouldn't stroll"); continue }
            val gaps = ArrayList<Float>()
            var n = 0
            while (p.mode == Mode.WALK && n++ < 400) {
                run.go(1f / 60f)
                val m = Lab.mask(run, p) ?: continue
                gaps += (m.feet(p.x, (14f * k).toInt()) - edge) / k
            }
            if (gaps.isEmpty()) continue
            Lab.say("${p.member.name} (${p.member.look.style}) walking along the taskbar ${gaps.size} frames: lowest drawn point from the edge min ${"%.1f".format(gaps.min())}pt max ${"%.1f".format(gaps.max())}pt " +
                "(negative = above the edge, a gap); frames with a gap of 1.5pt or more: ${gaps.count { it < -1.5f }}")
        }
        Lab.flush("walking")
    }
}
