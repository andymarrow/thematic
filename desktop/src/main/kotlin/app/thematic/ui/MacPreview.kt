package app.thematic.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.thematic.desktop.BarItem
import app.thematic.desktop.Box as DBox
import app.thematic.desktop.Desk
import app.thematic.desktop.DeskMap
import app.thematic.desktop.DockIcon
import app.thematic.desktop.MenuItem
import app.thematic.desktop.Win
import app.thematic.engine.World

/**
 * The previews on a Mac show a pretend Mac: a menu bar with Wi-Fi, the battery and the clock to hang from, the
 * notch, two windows to ride, the Dock to sit on. Laid out in points like a 14-inch MacBook set to larger text,
 * scaled to fit the preview; the floofs are drawn a little bigger than life so they read in a small picture.
 */
private object Pretend {
    const val W = 1147f
    const val H = 745f
    const val MENU = 37f
    const val GROW = 2.2f
    val notch = DBox(498f, 0f, 649f, MENU)
    val dockIcons = (0 until 9).map { i -> DockIcon("app$i", "App $i", DBox(334f + i * 54f, 686f, 380f + i * 54f, 732f)) }
    val dock = DBox(324f, 678f, 824f, 740f)
    val windows = listOf(Win(2, "Notes", DBox(650f, 290f, 1010f, 620f)), Win(1, "Safari", DBox(110f, 110f, 740f, 540f)))
    val bar = listOf(
        MenuItem(BarItem.WIFI, DBox(938f, 0f, 966f, MENU)),
        MenuItem(BarItem.BATTERY, DBox(976f, 0f, 1012f, MENU)),
        MenuItem(BarItem.CLOCK, DBox(1022f, 0f, 1132f, MENU)),
    )
    // the menu bar strip on the Squad page: only the top of the screen, a window just under it
    val stripWindows = listOf(Win(1, "Safari", DBox(110f, 110f, 1040f, 700f)))

    fun desk(strip: Boolean) = Desk(
        screen = DBox(0f, 0f, W, if (strip) 200f else H), scale = 1f, menuBar = MENU,
        dock = if (strip) null else dock, dockIcons = if (strip) emptyList() else dockIcons, barItems = bar, notch = notch,
        windows = if (strip) stripWindows else windows,
    )
}

/**
 * The previews on Windows show a pretend Windows 11 laptop: windows with their buttons on the right, the taskbar
 * along the bottom with the app buttons in the middle and, at the right-hand end, Wi-Fi, volume, battery and the
 * clock (time over date). Same size as the pretend Mac, so every preview keeps its shape.
 */
private object PretendWin {
    const val W = 1147f
    const val H = 745f
    const val BAR = 48f
    val taskbar = DBox(0f, H - BAR, W, H)
    val buttons = (0 until 9).map { i -> val x = W / 2f - 9 * 22f + i * 44f; DockIcon("app$i", "App $i", DBox(x + 2f, H - 44f, x + 42f, H - 4f)) }
    val wifi = DBox(916f, H - 40f, 940f, H - 8f)
    val volume = DBox(940f, H - 40f, 964f, H - 8f)
    val battery = DBox(964f, H - 40f, 992f, H - 8f)
    val clock = DBox(1000f, H - 44f, 1080f, H - 4f)
    val windows = listOf(Win(2, "Notepad", DBox(650f, 270f, 1010f, 600f)), Win(1, "Edge", DBox(110f, 90f, 740f, 520f)))
    val stripWindows = listOf(Win(1, "Edge", DBox(120f, H - 172f, 780f, H)))

    /** Everything is laid out against the bottom edge, so a shorter preview (the strip on the Squad page) shows
     *  the taskbar and the bottom of a window, never the top of the screen. [tall] is the preview's height. */
    fun desk(strip: Boolean, tall: Float): Desk {
        val dy = H - tall
        fun up(b: DBox) = DBox(b.l, b.t - dy, b.r, b.b - dy)
        return Desk(
            screen = DBox(0f, 0f, W, tall), scale = 1f, menuBar = 0f,
            dock = up(taskbar),
            // the first of the middle group is the Start button, the camera floof's seat
            barItems = listOf(MenuItem(BarItem.WIFI, up(wifi)), MenuItem(BarItem.BATTERY, up(battery)), MenuItem(BarItem.CLOCK, up(clock)), MenuItem(BarItem.START, up(buttons[0].box))),
            dockIcons = buttons.drop(1).map { it.copy(box = up(it.box)) },
            windows = (if (strip) stripWindows else windows).map { it.copy(box = up(it.box)) },
            trayBelow = true,
        )
    }
}

private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
private val text = Paint(Paint.ANTI_ALIAS_FLAG).also { it.textAlign = Paint.Align.RIGHT }

/** Lays the pretend Mac out on a w×h preview. Returns true (the phone's version of this does nothing). */
fun macMockLayout(world: World, w: Float, h: Float, strip: Boolean): Boolean {
    if (app.thematic.desktop.isLinux) {
        val k = w / PretendLinux.W
        val sized = PretendLinux.desk(strip, h / k).copy(scale = k)
        DeskMap.apply(sized, world, dpScale = Pretend.GROW)
        world.shelves = DeskMap.shelfAnchors(sized)
        world.version++
        return true
    }
    if (app.thematic.desktop.isWindows) {
        val k = w / PretendWin.W
        val sized = PretendWin.desk(strip, h / k).copy(scale = k)
        DeskMap.apply(sized, world, dpScale = Pretend.GROW)
        world.shelves = DeskMap.shelfAnchors(sized)
        world.version++
        return true
    }
    val d = Pretend.desk(strip)
    val k = w / Pretend.W
    DeskMap.apply(d.copy(scale = k, screen = d.screen.copy(b = h / k)), world, dpScale = Pretend.GROW)
    world.shelves = DeskMap.shelfAnchors(d.copy(scale = k, screen = d.screen.copy(b = h / k)))
    world.version++
    return true
}

/** Paints the pretend Mac under the floofs. Returns true (the phone's version of this does nothing). */
@Suppress("UNUSED_PARAMETER")
fun macMockDraw(c: Canvas, world: World, battery: Int, charging: Boolean, night: Boolean, strip: Boolean, typeface: Typeface?, wall: Int): Boolean {
    if (app.thematic.desktop.isWindows) return winMockDraw(c, world, battery, charging, night, strip, typeface, wall)
    if (app.thematic.desktop.isLinux) return linuxMockDraw(c, world, battery, charging, night, strip, typeface, wall)
    val w = world.width; val h = world.height
    val k = w / Pretend.W
    fun r(b: DBox) = RectF(b.l * k, b.t * k, b.r * k, b.b * k)
    // a flat wallpaper in the look's colour, darker at night
    pen.color = if (night) 0xFF20213A.toInt() else wall
    c.drawRect(0f, 0f, w, h, pen)
    // windows, back to front
    for (win in (if (strip) Pretend.stripWindows else Pretend.windows).reversed()) {
        val b = r(win.box)
        pen.color = if (night) 0xFF2C2C36.toInt() else 0xFFFBFAF8.toInt()
        c.drawRoundRect(b, 10f * k, 10f * k, pen)
        pen.color = if (night) 0xFF34343F.toInt() else 0xFFEDEBE7.toInt()
        c.drawRoundRect(RectF(b.left, b.top, b.right, b.top + 30f * k), 10f * k, 10f * k, pen)
        c.drawRect(RectF(b.left, b.top + 16f * k, b.right, b.top + 30f * k), pen)
        pen.color = if (night) 0xFF262630.toInt() else 0xFFF1EFEB.toInt()
        if (win.app == "Notes") c.drawRect(RectF(b.left, b.top + 30f * k, b.left + b.width() * 0.3f, b.bottom - 10f * k), pen)
        else c.drawRoundRect(RectF(b.centerX() - 150f * k, b.top + 7f * k, b.centerX() + 150f * k, b.top + 23f * k), 6f * k, 6f * k, pen)
        val dots = intArrayOf(0xFFFF5F57.toInt(), 0xFFFEBC2E.toInt(), 0xFF28C840.toInt())
        for ((i, col) in dots.withIndex()) { pen.color = col; c.drawCircle(b.left + (16f + i * 20f) * k, b.top + 15f * k, 6f * k, pen) }
    }
    // the menu bar
    pen.color = if (night) 0xE61C1C22.toInt() else 0xEBF4F4F6.toInt()
    c.drawRect(0f, 0f, w, Pretend.MENU * k, pen)
    pen.color = 0xFF000000.toInt()
    c.drawRoundRect(r(Pretend.notch), 9f * k, 9f * k, pen)
    c.drawRect(r(Pretend.notch.copy(b = 10f)), pen)
    val ink = if (night) 0xFFF2F2F2.toInt() else 0xFF1D1D1F.toInt()
    text.color = ink; text.textSize = 14f * k; text.typeface = typeface ?: Typeface.DEFAULT_BOLD
    val now = java.time.LocalTime.now()
    c.drawText("%d:%02d".format(now.hour % 12 + if (now.hour % 12 == 0) 12 else 0, now.minute), Pretend.bar[2].box.r * k - 6f * k, Pretend.MENU * k * 0.7f, text)
    // battery: an outline with the charge inside
    val bb = r(Pretend.bar[1].box)
    val bx = RectF(bb.left + 4f * k, bb.top + 12f * k, bb.right - 6f * k, bb.bottom - 12f * k)
    pen.style = Paint.Style.STROKE; pen.strokeWidth = 1.4f * k; pen.color = ink
    c.drawRoundRect(bx, 3f * k, 3f * k, pen)
    pen.style = Paint.Style.FILL
    pen.color = if (charging) 0xFF34C759.toInt() else ink
    c.drawRoundRect(RectF(bx.left + 2f * k, bx.top + 2f * k, bx.left + 2f * k + (bx.width() - 4f * k) * battery.coerceIn(5, 100) / 100f, bx.bottom - 2f * k), 1.5f * k, 1.5f * k, pen)
    // Wi-Fi: three arcs
    val wb = r(Pretend.bar[0].box)
    pen.style = Paint.Style.STROKE; pen.strokeCap = Paint.Cap.ROUND; pen.strokeWidth = 1.8f * k; pen.color = ink
    for (i in 0..2) {
        val rad = (4f + i * 4f) * k
        c.drawArc(RectF(wb.centerX() - rad, wb.bottom - 11f * k - rad, wb.centerX() + rad, wb.bottom - 11f * k + rad), 225f, 90f, false, pen)
    }
    pen.style = Paint.Style.FILL; pen.strokeCap = Paint.Cap.BUTT
    if (strip) return true
    // the Dock
    pen.color = if (night) 0x99343440.toInt() else 0xB3FFFFFF.toInt()
    c.drawRoundRect(r(Pretend.dock), 18f * k, 18f * k, pen)
    val tints = intArrayOf(0xFF4C8DFF.toInt(), 0xFFFF9F0A.toInt(), 0xFF34C759.toInt(), 0xFFFF375F.toInt(), 0xFF5E5CE6.toInt(), 0xFF64D2FF.toInt())
    for ((i, ic) in Pretend.dockIcons.withIndex()) {
        pen.color = tints[i % tints.size]
        c.drawRoundRect(r(ic.box), 12f * k, 12f * k, pen)
    }
    return true
}

/** A Mac screen with the floofs on it, in a thin dark bezel: the previews' Mac. */
@Composable
fun MacScreenPreview(rig: PreviewRig, modifier: Modifier, width: Dp, interactive: Boolean) {
    val bezel = (width.value * 0.018f).coerceAtLeast(3f).dp
    Box(modifier.size(width, width / 1.54f).clip(RoundedCornerShape(width * 0.03f)).background(Color(0xFF141418)).padding(bezel)) {
        EngineView(
            rig.engine,
            Modifier.fillMaxSize().clip(RoundedCornerShape(width * 0.014f)),
            interactive = interactive,
            maxFps = 60,
            onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
            background = {
                val e = rig.engine
                drawIntoCanvas { rig.mock.draw(it.asAndroid(), e.battery, e.charging, e.connected, e.night, e.airplane) }
            },
        )
    }
}

/** Paints the pretend Windows laptop under the floofs. */
private fun winMockDraw(c: Canvas, world: World, battery: Int, charging: Boolean, night: Boolean, strip: Boolean, typeface: Typeface?, wall: Int): Boolean {
    val w = world.width; val h = world.height
    val k = w / PretendWin.W
    val dy = PretendWin.H - h / k
    fun r(b: DBox) = RectF(b.l * k, (b.t - dy) * k, b.r * k, (b.b - dy) * k)
    pen.color = if (night) 0xFF20213A.toInt() else wall
    c.drawRect(0f, 0f, w, h, pen)
    val glyph = if (night) 0xFFE8E8E8.toInt() else 0xFF3A3A3A.toInt()
    for (win in (if (strip) PretendWin.stripWindows else PretendWin.windows).reversed()) {
        val b = r(win.box)
        pen.color = if (night) 0xFF2B2B2B.toInt() else 0xFFFBFBFB.toInt()
        c.drawRoundRect(b, 8f * k, 8f * k, pen)
        pen.color = if (night) 0xFF202020.toInt() else 0xFFF0F0F0.toInt()
        c.drawRoundRect(RectF(b.left, b.top, b.right, b.top + 32f * k), 8f * k, 8f * k, pen)
        c.drawRect(RectF(b.left, b.top + 16f * k, b.right, b.top + 32f * k), pen)
        // minimise, maximise, close: thin glyphs on the right
        pen.color = glyph; pen.style = Paint.Style.STROKE; pen.strokeWidth = 1.2f * k
        val cy = b.top + 16f * k
        c.drawLine(b.right - 124f * k, cy, b.right - 114f * k, cy, pen)
        c.drawRect(RectF(b.right - 79f * k, cy - 5f * k, b.right - 69f * k, cy + 5f * k), pen)
        c.drawLine(b.right - 33f * k, cy - 5f * k, b.right - 23f * k, cy + 5f * k, pen)
        c.drawLine(b.right - 33f * k, cy + 5f * k, b.right - 23f * k, cy - 5f * k, pen)
        pen.style = Paint.Style.FILL
    }
    // the taskbar, full width along the bottom
    pen.color = if (night) 0xF21C1C1C.toInt() else 0xF2EEF1F5.toInt()
    c.drawRect(r(PretendWin.taskbar), pen)
    val tints = intArrayOf(0xFF0078D4.toInt(), 0xFFFFB900.toInt(), 0xFF107C10.toInt(), 0xFFE81123.toInt(), 0xFF5C2D91.toInt(), 0xFF00B7C3.toInt())
    for ((i, ic) in PretendWin.buttons.withIndex()) {
        val b = r(ic.box)
        pen.color = tints[i % tints.size]
        c.drawRoundRect(RectF(b.left + 7f * k, b.top + 7f * k, b.right - 7f * k, b.bottom - 7f * k), 6f * k, 6f * k, pen)
    }
    val ink = if (night) 0xFFF2F2F2.toInt() else 0xFF1B1B1B.toInt()
    // Wi-Fi arcs, a speaker, the battery
    val wb = r(PretendWin.wifi)
    pen.style = Paint.Style.STROKE; pen.strokeCap = Paint.Cap.ROUND; pen.strokeWidth = 1.6f * k; pen.color = ink
    for (i in 0..2) {
        val rad = (3f + i * 3.5f) * k
        c.drawArc(RectF(wb.centerX() - rad, wb.centerY() + 5f * k - rad, wb.centerX() + rad, wb.centerY() + 5f * k + rad), 225f, 90f, false, pen)
    }
    val vb = r(PretendWin.volume)
    c.drawRect(RectF(vb.centerX() - 6f * k, vb.centerY() - 3f * k, vb.centerX() - 2f * k, vb.centerY() + 3f * k), pen)
    c.drawArc(RectF(vb.centerX() - 3f * k, vb.centerY() - 6f * k, vb.centerX() + 5f * k, vb.centerY() + 6f * k), -50f, 100f, false, pen)
    val bb = r(PretendWin.battery)
    val bx = RectF(bb.left + 3f * k, bb.centerY() - 5f * k, bb.right - 6f * k, bb.centerY() + 5f * k)
    c.drawRoundRect(bx, 2f * k, 2f * k, pen)
    pen.style = Paint.Style.FILL; pen.strokeCap = Paint.Cap.BUTT
    pen.color = if (charging) 0xFF107C10.toInt() else ink
    c.drawRect(RectF(bx.left + 2f * k, bx.top + 2f * k, bx.left + 2f * k + (bx.width() - 4f * k) * battery.coerceIn(5, 100) / 100f, bx.bottom - 2f * k), pen)
    // the clock: time over date, right-aligned
    val cb = r(PretendWin.clock)
    val now = java.time.LocalDateTime.now()
    text.color = ink; text.typeface = typeface ?: Typeface.DEFAULT
    text.textSize = 12f * k
    c.drawText("%d:%02d %s".format(now.hour % 12 + if (now.hour % 12 == 0) 12 else 0, now.minute, if (now.hour < 12) "AM" else "PM"), cb.right - 6f * k, cb.centerY() - 2f * k, text)
    c.drawText("%d/%d/%d".format(now.monthValue, now.dayOfMonth, now.year), cb.right - 6f * k, cb.centerY() + 13f * k, text)
    return true
}

/**
 * The previews on Linux show a pretend Linux desktop shaped like the person's own: a bar along the top with the
 * clock in the middle (Ubuntu, Fedora: GNOME), or a panel along the bottom with the menu button at its start and
 * the clock at its end (Mint, KDE, Zorin). Same size as the pretend Mac, so every preview keeps its shape.
 */
private object PretendLinux {
    const val W = 1147f
    const val H = 745f
    const val TOP = 32f
    const val PANEL = 44f

    /** The person's own desktop has its bar along the top (or nobody knows yet: Ubuntu's, the most common). */
    val topBar: Boolean get() = app.thematic.desktop.Floofs.linuxProbe.latest?.let { it.menuBar > 0f || !it.trayBelow } ?: true

    // a bar along the top: the clock in the middle, Wi-Fi, sound and the battery at the right-hand end
    val topClock = DBox(W / 2f - 60f, 0f, W / 2f + 60f, TOP)
    val topWifi = DBox(1040f, 0f, 1062f, TOP)
    val topVolume = DBox(1064f, 0f, 1086f, TOP)
    val topBattery = DBox(1088f, 0f, 1114f, TOP)

    // a panel along the bottom: the menu button, the apps from the left, then Wi-Fi, sound, the battery, the clock
    val panel = DBox(0f, H - PANEL, W, H)
    val menuButton = DBox(4f, H - 42f, 44f, H - 2f)
    val buttons = (0 until 6).map { i -> DockIcon("app$i", "App $i", DBox(52f + i * 44f, H - 42f, 92f + i * 44f, H - 2f)) }
    val wifi = DBox(966f, H - 40f, 988f, H - 4f)
    val volume = DBox(990f, H - 40f, 1012f, H - 4f)
    val battery = DBox(1014f, H - 40f, 1040f, H - 4f)
    val clock = DBox(1050f, H - 44f, 1140f, H)

    val windows = listOf(Win(2, "Text Editor", DBox(650f, 280f, 1010f, 610f)), Win(1, "Firefox", DBox(110f, 100f, 740f, 530f)))
    val stripTop = listOf(Win(1, "Firefox", DBox(110f, 100f, 1040f, 700f)))
    val stripBottom = listOf(Win(1, "Firefox", DBox(120f, H - 172f, 780f, H - PANEL)))

    /** [tall] is the preview's height: a short one (the Squad page's strip) keeps the bar it hangs from in view. */
    fun desk(strip: Boolean, tall: Float): Desk {
        if (topBar) return Desk(
            screen = DBox(0f, 0f, W, tall), scale = 1f, menuBar = TOP,
            dock = DBox(0f, tall - 1f, W, tall),
            barItems = listOf(MenuItem(BarItem.WIFI, topWifi), MenuItem(BarItem.BATTERY, topBattery), MenuItem(BarItem.CLOCK, topClock)),
            windows = if (strip) stripTop else windows,
        )
        val dy = H - tall
        fun up(b: DBox) = DBox(b.l, b.t - dy, b.r, b.b - dy)
        return Desk(
            screen = DBox(0f, 0f, W, tall), scale = 1f, menuBar = 0f,
            dock = up(panel),
            barItems = listOf(MenuItem(BarItem.WIFI, up(wifi)), MenuItem(BarItem.BATTERY, up(battery)), MenuItem(BarItem.CLOCK, up(clock)), MenuItem(BarItem.START, up(menuButton))),
            dockIcons = buttons.map { it.copy(box = up(it.box)) },
            windows = (if (strip) stripBottom else windows).map { it.copy(box = up(it.box)) },
            trayBelow = true,
        )
    }
}

/** Paints the pretend Linux desktop under the floofs. */
@Suppress("UNUSED_PARAMETER")
private fun linuxMockDraw(c: Canvas, world: World, battery: Int, charging: Boolean, night: Boolean, strip: Boolean, typeface: Typeface?, wall: Int): Boolean {
    val w = world.width; val h = world.height
    val k = w / PretendLinux.W
    val top = PretendLinux.topBar
    val dy = if (top) 0f else PretendLinux.H - h / k
    fun r(b: DBox) = RectF(b.l * k, (b.t - dy) * k, b.r * k, (b.b - dy) * k)
    pen.color = if (night) 0xFF20213A.toInt() else wall
    c.drawRect(0f, 0f, w, h, pen)
    // windows, back to front: a plain title bar with the close button on the right
    val wins = if (strip) (if (top) PretendLinux.stripTop else PretendLinux.stripBottom) else PretendLinux.windows
    val glyph = if (night) 0xFFE8E8E8.toInt() else 0xFF3A3A3A.toInt()
    for (win in wins.reversed()) {
        val b = r(win.box)
        pen.color = if (night) 0xFF2E2E32.toInt() else 0xFFFAFAFA.toInt()
        c.drawRoundRect(b, 10f * k, 10f * k, pen)
        pen.color = if (night) 0xFF242428.toInt() else 0xFFEBEBEB.toInt()
        c.drawRoundRect(RectF(b.left, b.top, b.right, b.top + 38f * k), 10f * k, 10f * k, pen)
        c.drawRect(RectF(b.left, b.top + 20f * k, b.right, b.top + 38f * k), pen)
        pen.color = if (night) 0xFF3A3A40.toInt() else 0xFFDCDCDC.toInt()
        c.drawCircle(b.right - 22f * k, b.top + 19f * k, 10f * k, pen)
        pen.color = glyph; pen.style = Paint.Style.STROKE; pen.strokeWidth = 1.4f * k
        val cx = b.right - 22f * k; val cy = b.top + 19f * k
        c.drawLine(cx - 3.5f * k, cy - 3.5f * k, cx + 3.5f * k, cy + 3.5f * k, pen)
        c.drawLine(cx - 3.5f * k, cy + 3.5f * k, cx + 3.5f * k, cy - 3.5f * k, pen)
        pen.style = Paint.Style.FILL
    }
    val now = java.time.LocalDateTime.now()
    val wifiB: RectF; val volB: RectF; val batB: RectF
    val ink: Int
    if (top) {
        // the bar along the top: dark, whatever the time of day
        pen.color = 0xFF161618.toInt()
        c.drawRect(0f, 0f, w, PretendLinux.TOP * k, pen)
        ink = 0xFFF2F2F2.toInt()
        // where the open windows are: a small pill, then dots
        pen.color = ink
        c.drawRoundRect(RectF(14f * k, 12f * k, 34f * k, 20f * k), 4f * k, 4f * k, pen)
        c.drawCircle(42f * k, 16f * k, 3f * k, pen); c.drawCircle(52f * k, 16f * k, 3f * k, pen)
        text.color = ink; text.typeface = typeface ?: Typeface.DEFAULT_BOLD; text.textSize = 13f * k
        val tc = r(PretendLinux.topClock)
        text.textAlign = Paint.Align.CENTER
        c.drawText("%s %d  %d:%02d".format(now.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH), now.dayOfMonth, now.hour, now.minute), tc.centerX(), tc.centerY() + 4.5f * k, text)
        text.textAlign = Paint.Align.RIGHT
        wifiB = r(PretendLinux.topWifi); volB = r(PretendLinux.topVolume); batB = r(PretendLinux.topBattery)
    } else {
        // the panel along the bottom, full width
        pen.color = if (night) 0xF2202022.toInt() else 0xF2EFF0F1.toInt()
        c.drawRect(r(PretendLinux.panel), pen)
        ink = if (night) 0xFFF2F2F2.toInt() else 0xFF232627.toInt()
        // the menu button: a grid of dots
        val mb = r(PretendLinux.menuButton)
        pen.color = ink
        for (i in 0..2) for (j in 0..2) c.drawCircle(mb.centerX() + (i - 1) * 6f * k, mb.centerY() + (j - 1) * 6f * k, 1.8f * k, pen)
        val tints = intArrayOf(0xFF3D8FD1.toInt(), 0xFFF5A623.toInt(), 0xFF4CAF50.toInt(), 0xFFE5534B.toInt(), 0xFF7E57C2.toInt(), 0xFF26A69A.toInt())
        for ((i, ic) in PretendLinux.buttons.withIndex()) {
            val b = r(ic.box)
            pen.color = tints[i % tints.size]
            c.drawRoundRect(RectF(b.left + 8f * k, b.top + 8f * k, b.right - 8f * k, b.bottom - 8f * k), 6f * k, 6f * k, pen)
        }
        val cb = r(PretendLinux.clock)
        text.color = ink; text.typeface = typeface ?: Typeface.DEFAULT; text.textSize = 12f * k
        text.textAlign = Paint.Align.CENTER
        c.drawText("%d:%02d".format(now.hour, now.minute), cb.centerX(), cb.centerY() - 2f * k, text)
        c.drawText("%02d/%02d/%d".format(now.dayOfMonth, now.monthValue, now.year), cb.centerX(), cb.centerY() + 13f * k, text)
        text.textAlign = Paint.Align.RIGHT
        wifiB = r(PretendLinux.wifi); volB = r(PretendLinux.volume); batB = r(PretendLinux.battery)
    }
    // Wi-Fi arcs, a speaker, the battery
    pen.style = Paint.Style.STROKE; pen.strokeCap = Paint.Cap.ROUND; pen.strokeWidth = 1.6f * k; pen.color = ink
    for (i in 0..2) {
        val rad = (3f + i * 3.5f) * k
        c.drawArc(RectF(wifiB.centerX() - rad, wifiB.centerY() + 5f * k - rad, wifiB.centerX() + rad, wifiB.centerY() + 5f * k + rad), 225f, 90f, false, pen)
    }
    c.drawRect(RectF(volB.centerX() - 6f * k, volB.centerY() - 3f * k, volB.centerX() - 2f * k, volB.centerY() + 3f * k), pen)
    c.drawArc(RectF(volB.centerX() - 3f * k, volB.centerY() - 6f * k, volB.centerX() + 5f * k, volB.centerY() + 6f * k), -50f, 100f, false, pen)
    val bx = RectF(batB.left + 3f * k, batB.centerY() - 5f * k, batB.right - 6f * k, batB.centerY() + 5f * k)
    c.drawRoundRect(bx, 2f * k, 2f * k, pen)
    pen.style = Paint.Style.FILL; pen.strokeCap = Paint.Cap.BUTT
    pen.color = if (charging) 0xFF4CAF50.toInt() else ink
    c.drawRect(RectF(bx.left + 2f * k, bx.top + 2f * k, bx.left + 2f * k + (bx.width() - 4f * k) * battery.coerceIn(5, 100) / 100f, bx.bottom - 2f * k), pen)
    return true
}
