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

private val pen = Paint(Paint.ANTI_ALIAS_FLAG)
private val text = Paint(Paint.ANTI_ALIAS_FLAG).also { it.textAlign = Paint.Align.RIGHT }

/** Lays the pretend Mac out on a w×h preview. Returns true (the phone's version of this does nothing). */
fun macMockLayout(world: World, w: Float, h: Float, strip: Boolean): Boolean {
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
