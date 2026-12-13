package app.thematic.marketing

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.Engine
import app.thematic.engine.World
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/**
 * A believable Android home screen for marketing films: status bar (clock, notification dots, camera
 * hole, wifi, signal, battery), a clock widget, eight apps, a dock and a search pill, all drawn flat with
 * generic glyphs (no real app icons). The engine draws the characters on top, as on a real phone.
 */
class PhoneSet {
    private val fonts = File(System.getProperty("user.dir"), "src/main/res/font")
    val head: Typeface = Typeface.createFromFile(File(fonts, "fredoka_semibold.ttf"))
    val body: Typeface = Typeface.createFromFile(File(fonts, "nunito_extrabold.ttf"))

    // ------------------------------------------------------------------ the phone
    val W = 1080f; val H = 2400f
    /** Which home-screen page: the apps shuffle and the page dots move, so a swipe reads as a new page. */
    var page = 0
    var pages = 1
    /** More engines drawn on the same screen (two scenes at once: one engine runs one get-together). */
    var extra: List<Engine> = emptyList()
    private val wallpaper = 0xFF2E2742.toInt()
    private val icons = listOf(
        "Messages" to 0xFF7BC4A4, "Camera" to 0xFF6F7FD8, "Music" to 0xFFEF7A8D, "Photos" to 0xFFF4C150,
        "Clock" to 0xFF5DB7C4, "Maps" to 0xFF8FC46A, "Calendar" to 0xFFE8836B, "Notes" to 0xFFB79CE0,
    )
    private val dock = listOf("Phone" to 0xFF7BC4A4, "Chat" to 0xFF6FA8DC, "Browser" to 0xFFF2A65A, "Settings" to 0xFF9AA0B5)

    private fun iconRect(i: Int): RectF {
        val col = i % 4; val row = i / 4
        val x = 92f + col * 250f; val y = 1330f + row * 300f
        return RectF(x, y, x + 150f, y + 150f)
    }
    private fun dockRect(i: Int): RectF { val x = 92f + i * 250f; val y = 1990f; return RectF(x, y, x + 150f, y + 150f) }

    fun world() = World().apply {
        width = W; height = H; dp = 2.75f; statusBarH = 110f; navBarH = 60f
        cutout = RectF(505f, 30f, 575f, 100f)
        statusAnchors = listOf(
            Anchor("clock", AnchorKind.CLOCK, RectF(60f, 38f, 190f, 88f)),
            Anchor("notifs", AnchorKind.NOTIFS, RectF(210f, 44f, 300f, 84f)),
            Anchor("wifi", AnchorKind.WIFI, RectF(770f, 44f, 812f, 86f)),
            Anchor("signal", AnchorKind.SIGNAL, RectF(822f, 44f, 862f, 86f)),
            Anchor("battery", AnchorKind.BATTERY, RectF(950f, 47f, 1012f, 83f)),
        )
        appIcons = icons.indices.map { i -> Anchor("app:$i", AnchorKind.APP_ICON, iconRect(i), "app.${icons[i].first.lowercase()}", icons[i].first) } +
            dock.indices.map { i -> Anchor("dock:$i", AnchorKind.APP_ICON, dockRect(i), "app.${dock[i].first.lowercase()}", dock[i].first) }
        onHomeScreen = true
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    private fun glyph(c: Canvas, name: String, r: RectF) {
        val cx = r.centerX(); val cy = r.centerY(); val u = r.width() / 150f
        p.color = 0xFFFFFFFF.toInt(); s.color = 0xFFFFFFFF.toInt(); s.strokeWidth = 11f * u
        when (name) {
            "Messages", "Chat" -> {
                c.drawRoundRect(RectF(cx - 42 * u, cy - 34 * u, cx + 42 * u, cy + 26 * u), 22 * u, 22 * u, p)
                val t = Path().apply { moveTo(cx - 24 * u, cy + 18 * u); lineTo(cx - 34 * u, cy + 44 * u); lineTo(cx - 4 * u, cy + 22 * u); close() }
                c.drawPath(t, p)
            }
            "Camera" -> {
                c.drawRoundRect(RectF(cx - 46 * u, cy - 28 * u, cx + 46 * u, cy + 36 * u), 16 * u, 16 * u, p)
                c.drawRoundRect(RectF(cx - 20 * u, cy - 40 * u, cx + 20 * u, cy - 20 * u), 6 * u, 6 * u, p)
                p.color = icons[1].second.toInt(); c.drawCircle(cx, cy + 4 * u, 20 * u, p)
                p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy + 4 * u, 10 * u, p)
            }
            "Music" -> {
                c.drawCircle(cx - 14 * u, cy + 26 * u, 17 * u, p)
                c.drawRect(cx - 1 * u, cy - 40 * u, cx + 3 * u + 7 * u, cy + 26 * u, p)
                c.drawPath(Path().apply { moveTo(cx + 2 * u, cy - 40 * u); lineTo(cx + 36 * u, cy - 26 * u); lineTo(cx + 36 * u, cy - 10 * u); lineTo(cx + 2 * u, cy - 22 * u); close() }, p)
            }
            "Photos" -> for (k in 0 until 4) {
                val a = Math.toRadians(45.0 + k * 90.0)
                c.drawCircle(cx + cos(a).toFloat() * 20 * u, cy + sin(a).toFloat() * 20 * u, 19 * u, p)
            }
            "Clock" -> {
                c.drawCircle(cx, cy, 40 * u, s)
                c.drawLine(cx, cy, cx, cy - 26 * u, s); c.drawLine(cx, cy, cx + 18 * u, cy + 8 * u, s)
            }
            "Maps" -> {
                c.drawCircle(cx, cy - 12 * u, 30 * u, p)
                c.drawPath(Path().apply { moveTo(cx - 26 * u, cy + 2 * u); lineTo(cx, cy + 44 * u); lineTo(cx + 26 * u, cy + 2 * u); close() }, p)
                p.color = icons[5].second.toInt(); c.drawCircle(cx, cy - 12 * u, 12 * u, p)
            }
            "Calendar" -> {
                c.drawRoundRect(RectF(cx - 40 * u, cy - 36 * u, cx + 40 * u, cy + 40 * u), 12 * u, 12 * u, p)
                p.color = icons[6].second.toInt(); p.typeface = head; p.textSize = 46 * u; p.textAlign = Paint.Align.CENTER
                c.drawText("13", cx, cy + 28 * u, p); p.textAlign = Paint.Align.LEFT
                c.drawRect(cx - 40 * u, cy - 22 * u, cx + 40 * u, cy - 16 * u, p)
            }
            "Notes" -> {
                c.drawRoundRect(RectF(cx - 34 * u, cy - 42 * u, cx + 34 * u, cy + 42 * u), 10 * u, 10 * u, p)
                s.color = icons[7].second.toInt(); s.strokeWidth = 7 * u
                for (k in 0 until 3) c.drawLine(cx - 20 * u, cy - 18 * u + k * 18 * u, cx + 20 * u, cy - 18 * u + k * 18 * u, s)
            }
            "Phone" -> {
                s.strokeWidth = 22 * u
                c.drawArc(RectF(cx - 36 * u, cy - 36 * u, cx + 36 * u, cy + 36 * u), 100f, 160f, false, s)
                c.drawCircle(cx - 4 * u, cy + 38 * u, 14 * u, p); c.drawCircle(cx - 4 * u, cy - 38 * u, 14 * u, p)
            }
            "Browser" -> {
                c.drawCircle(cx, cy, 40 * u, s)
                s.strokeWidth = 7 * u
                c.drawOval(RectF(cx - 16 * u, cy - 40 * u, cx + 16 * u, cy + 40 * u), s)
                c.drawLine(cx - 40 * u, cy, cx + 40 * u, cy, s)
            }
            "Settings" -> {
                for (k in 0 until 8) {
                    c.save(); c.rotate(k * 45f, cx, cy); c.drawRoundRect(RectF(cx - 9 * u, cy - 44 * u, cx + 9 * u, cy - 24 * u), 4 * u, 4 * u, p); c.restore()
                }
                c.drawCircle(cx, cy, 30 * u, p)
                p.color = dock[3].second.toInt(); c.drawCircle(cx, cy, 13 * u, p)
            }
        }
        p.color = 0xFFFFFFFF.toInt()
    }

    fun screen(c: Canvas, e: Engine, battery: Int, charging: Boolean, letter: Boolean) {
        p.color = wallpaper; c.drawRect(0f, 0f, W, H, p)
        // a few soft dots on the wallpaper, flat
        p.color = 0xFF3A3253.toInt()
        for ((x, y, r) in listOf(Triple(140f, 820f, 70f), Triple(930f, 1100f, 110f), Triple(780f, 640f, 40f), Triple(260f, 1180f, 34f))) c.drawCircle(x, y, r, p)
        // status bar
        p.color = 0xFFFFFFFF.toInt(); p.typeface = body; p.textSize = 44f
        c.drawText("11:47", 64f, 80f, p)
        if (letter) { p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF(214f, 50f, 250f, 78f), 6f, 6f, p) }
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(276f, 64f, 7f, p)
        p.color = 0xFF000000.toInt(); c.drawCircle(540f, 65f, 33f, p)
        // wifi
        s.color = 0xFFFFFFFF.toInt(); s.strokeWidth = 6f
        for (k in 0 until 3) c.drawArc(RectF(791f - 12f - k * 11f, 74f - 12f - k * 11f, 791f + 12f + k * 11f, 74f + 12f + k * 11f), 225f, 90f, false, s)
        c.drawCircle(791f, 76f, 5f, p.apply { color = 0xFFFFFFFF.toInt() })
        // signal bars
        for (k in 0 until 4) c.drawRoundRect(RectF(826f + k * 10f, 80f - (k + 1) * 8f, 832f + k * 10f, 82f), 2f, 2f, p)
        // battery: % then the pill
        p.textSize = 40f; p.textAlign = Paint.Align.RIGHT
        c.drawText("$battery%", 938f, 79f, p); p.textAlign = Paint.Align.LEFT
        val b = RectF(950f, 49f, 1004f, 81f)
        s.strokeWidth = 4f; c.drawRoundRect(b, 8f, 8f, s)
        c.drawRoundRect(RectF(1006f, 58f, 1012f, 72f), 2f, 2f, p)
        val lvl = (battery / 100f).coerceIn(0.06f, 1f)
        p.color = when { charging -> 0xFF7EDC8A.toInt(); battery <= 15 -> 0xFFFF5A6E.toInt(); else -> 0xFFFFFFFF.toInt() }
        c.drawRoundRect(RectF(b.left + 5f, b.top + 5f, b.left + 5f + (b.width() - 10f) * lvl, b.bottom - 5f), 4f, 4f, p)
        if (charging) {
            p.color = 0xFFFFFFFF.toInt()
            c.drawPath(Path().apply { moveTo(981f, 52f); lineTo(968f, 68f); lineTo(978f, 68f); lineTo(973f, 79f); lineTo(988f, 62f); lineTo(978f, 62f); close() }, p)
        }
        // clock widget
        p.color = 0xFFFFFFFF.toInt(); p.typeface = head; p.textSize = 230f; p.textAlign = Paint.Align.CENTER
        c.drawText("11:47", W / 2, 640f, p)
        p.typeface = body; p.textSize = 48f; p.color = 0xFFE9E3F5.toInt()
        c.drawText("Sunday, December 13", W / 2, 730f, p)
        // apps
        p.textSize = 36f
        for (i in icons.indices) {
            val ic = icons[(i + page * 3) % icons.size]
            val r = iconRect(i); p.color = ic.second.toInt(); c.drawRoundRect(r, 46f, 46f, p); glyph(c, ic.first, r)
            p.color = 0xFFFFFFFF.toInt(); p.typeface = body; p.textSize = 36f; p.textAlign = Paint.Align.CENTER
            c.drawText(ic.first, r.centerX(), r.bottom + 52f, p)
        }
        for ((i, ic) in dock.withIndex()) { val r = dockRect(i); p.color = ic.second.toInt(); c.drawRoundRect(r, 46f, 46f, p); glyph(c, ic.first, r) }
        // page dots
        if (pages > 1) for (k in 0 until pages) {
            p.color = if (k == page) 0xFFFFFFFF.toInt() else 0x66FFFFFF
            c.drawCircle(W / 2 + (k - (pages - 1) / 2f) * 30f, 1950f, if (k == page) 9f else 7f, p)
        }
        // search pill and gesture bar
        p.color = 0xFF453C5E.toInt(); c.drawRoundRect(RectF(80f, 2190f, 1000f, 2300f), 55f, 55f, p)
        p.color = 0xFFB9B0CF.toInt(); p.textSize = 40f; p.textAlign = Paint.Align.LEFT; c.drawText("Search", 150f, 2259f, p)
        s.color = 0xFFB9B0CF.toInt(); s.strokeWidth = 7f; c.drawCircle(920f, 2245f, 20f, s)
        p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF(430f, 2362f, 650f, 2372f), 5f, 5f, p)
        p.textAlign = Paint.Align.LEFT
        e.draw(c)
        for (x in extra) x.draw(c)
    }

    fun phoneBody(c: Canvas) {
        p.color = 0xFF17131F.toInt(); c.drawRoundRect(RectF(-34f, -34f, W + 34f, H + 34f), 150f, 150f, p)
        // side buttons
        c.drawRoundRect(RectF(W + 26f, 520f, W + 44f, 700f), 8f, 8f, p)
        c.drawRoundRect(RectF(W + 26f, 780f, W + 44f, 900f), 8f, 8f, p)
    }


    /** The whole phone at the canvas's current transform: body, then the screen clipped to its corners. */
    fun draw(c: Canvas, e: Engine, battery: Int = 76, charging: Boolean = false, letter: Boolean = false) {
        phoneBody(c)
        c.save(); c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, W, H), 120f, 120f, Path.Direction.CW) })
        screen(c, e, battery, charging, letter)
        c.restore()
    }
}
