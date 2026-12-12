package app.thematic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import app.thematic.core.InstalledApps
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine
import app.thematic.engine.World

/** A pretend app for the preview phone (real icon if installed, a drawn one if not). */
data class MockApp(val pkg: String, val label: String, val color: Int, val color2: Int, val glyph: String)

val MOCK_APPS = listOf(
    MockApp("com.instagram.android", "Instagram", 0xFFFEDA75.toInt(), 0xFFD62976.toInt(), "◎"),
    MockApp("com.anthropic.claude", "Claude", 0xFFD97757.toInt(), 0xFFC2603F.toInt(), "✳"),
    MockApp("com.facebook.katana", "Facebook", 0xFF1877F2.toInt(), 0xFF0E5FCC.toInt(), "f"),
    MockApp("com.whatsapp", "WhatsApp", 0xFF25D366.toInt(), 0xFF1AAE53.toInt(), "✆"),
    MockApp("com.google.android.youtube", "YouTube", 0xFFFF0033.toInt(), 0xFFD9002B.toInt(), "▶"),
    MockApp("com.spotify.music", "Spotify", 0xFF1DB954.toInt(), 0xFF121212.toInt(), "≋"),
    MockApp("com.google.android.gm", "Gmail", 0xFFFFFFFF.toInt(), 0xFFF1F1F1.toInt(), "M"),
    MockApp("com.zhiliaoapp.musically", "TikTok", 0xFF111111.toInt(), 0xFF25F4EE.toInt(), "♪"),
    MockApp("com.pinterest", "Pinterest", 0xFFE60023.toInt(), 0xFFB8001C.toInt(), "P"),
    MockApp("com.snapchat.android", "Snapchat", 0xFFFFFC00.toInt(), 0xFFF2E600.toInt(), "☺"),
    MockApp("com.google.android.apps.maps", "Maps", 0xFF34A853.toInt(), 0xFF4285F4.toInt(), "⌖"),
    MockApp("com.android.camera", "Camera", 0xFF4A4060.toInt(), 0xFF2B2235.toInt(), "◉"),
)

/** App info for previews: the user's real icons where possible. */
class MockAppSource(private val real: InstalledApps?) : Engine.AppInfoSource {
    private val made = HashMap<String, Bitmap>()
    override fun icon(pkg: String): Bitmap? = real?.icon(pkg) ?: made.getOrPut(pkg) { drawIcon(MOCK_APPS.firstOrNull { it.pkg == pkg } ?: MockApp(pkg, pkg, 0xFFB9A4FF.toInt(), 0xFF8E7BE0.toInt(), "•"), 144) }
    override fun label(pkg: String): String? = MOCK_APPS.firstOrNull { it.pkg == pkg }?.label ?: real?.label(pkg)

    companion object {
        fun drawIcon(a: MockApp, size: Int): Bitmap {
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, size.toFloat(), size.toFloat(), 0f, a.color2, a.color, Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), size * 0.26f, size * 0.26f, p)
            p.shader = null
            val light = (android.graphics.Color.red(a.color) * 0.3 + android.graphics.Color.green(a.color) * 0.59 + android.graphics.Color.blue(a.color) * 0.11) > 190
            p.color = if (light) 0xFF2B2235.toInt() else 0xFFFFFFFF.toInt()
            p.textAlign = Paint.Align.CENTER
            p.textSize = size * 0.52f
            p.typeface = Typeface.DEFAULT_BOLD
            c.drawText(a.glyph, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2f, p)
            return b
        }
    }
}

/**
 * The pretend phone used by previews. Lays out a status bar, a home screen
 * grid and a dock in "phone dp" so characters look the right size.
 */
class MockPhone(val apps: List<MockApp>, private val iconSource: Engine.AppInfoSource) {
    val world = World()
    var home = true
    var appOpen: MockApp? = null
    var keyboard = false
    /** Short preview: status bar, one row of apps and a floor. No clock widget, no dock. */
    var strip = false
    var wallTop = 0xFFFFD6E8.toInt()
    var wallBottom = 0xFFB8C6FF.toInt()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    private val path = Path()
    var typeface: Typeface? = null

    /** Lay everything out for a canvas of w×h pixels. */
    fun layout(w: Float, h: Float, phoneDpWide: Float = 340f) {
        val dp = w / phoneDpWide
        world.width = w; world.height = h; world.dp = dp
        world.statusBarH = 34f * dp
        world.navBarH = 14f * dp
        world.cutout = RectF(w / 2f - 7f * dp, 10f * dp, w / 2f + 7f * dp, 24f * dp)
        val cy = 17f * dp
        world.statusAnchors = listOf(
            Anchor("m:clock", AnchorKind.CLOCK, RectF(20f * dp, cy - 7f * dp, 56f * dp, cy + 7f * dp)),
            Anchor("m:notifs", AnchorKind.NOTIFS, RectF(62f * dp, cy - 6f * dp, 98f * dp, cy + 6f * dp)),
            Anchor("m:wifi", AnchorKind.WIFI, RectF(w - 92f * dp, cy - 6f * dp, w - 76f * dp, cy + 6f * dp)),
            Anchor("m:signal", AnchorKind.SIGNAL, RectF(w - 70f * dp, cy - 6f * dp, w - 56f * dp, cy + 6f * dp)),
            Anchor("m:battery", AnchorKind.BATTERY, RectF(w - 48f * dp, cy - 6f * dp, w - 22f * dp, cy + 6f * dp)),
        )
        relayoutIcons()
    }

    fun relayoutIcons() {
        val w = world.width; val h = world.height; val dp = world.dp
        val cols = 4
        val icon = 58f * dp
        val cellW = (w - 36f * dp) / cols
        val icons = ArrayList<Anchor>()
        if (home && strip) {
            apps.drop(4).take(4).forEachIndexed { i, a ->
                val cx = 18f * dp + cellW * (i + 0.5f)
                val top = world.statusBarH + 30f * dp
                icons += Anchor("m:${a.pkg}", AnchorKind.APP_ICON, RectF(cx - icon / 2f, top, cx + icon / 2f, top + icon), a.pkg, a.label)
            }
        } else if (home) {
            val gridApps = apps.drop(4).take(8)
            val top0 = h * 0.40f
            gridApps.forEachIndexed { i, a ->
                val col = i % cols; val row = i / cols
                val cx = 18f * dp + cellW * (col + 0.5f)
                val top = top0 + row * (icon + 34f * dp)
                icons += Anchor("m:${a.pkg}", AnchorKind.APP_ICON, RectF(cx - icon / 2f, top, cx + icon / 2f, top + icon), a.pkg, a.label)
            }
            // dock
            val dockTop = h - world.navBarH - icon - 22f * dp
            apps.take(4).forEachIndexed { i, a ->
                val cx = 18f * dp + cellW * (i + 0.5f)
                icons += Anchor("m:${a.pkg}", AnchorKind.APP_ICON, RectF(cx - icon / 2f, dockTop, cx + icon / 2f, dockTop + icon), a.pkg, a.label)
            }
        }
        world.appIcons = icons
        world.onHomeScreen = home
        world.keyboardTop = if (keyboard) h * 0.64f else null
        world.version++
    }

    fun openApp(a: MockApp?) {
        appOpen = a
        home = a == null
        if (home) keyboard = false
        relayoutIcons()
    }

    // ------------------------------------------------------------------ drawing

    fun draw(c: Canvas, battery: Int, charging: Boolean, connected: Boolean, night: Boolean, airplane: Boolean) {
        val w = world.width; val h = world.height; val dp = world.dp
        // wallpaper or app
        if (home || appOpen == null) {
            val t = if (night) 0xFF2E2547.toInt() else wallTop
            val b = if (night) 0xFF151022.toInt() else wallBottom
            paint.shader = LinearGradient(0f, 0f, 0f, h, t, b, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, paint)
            paint.shader = null
            drawBlobs(c, w, h, dp, night)
            // big clock widget
            if (!strip) {
            text.typeface = typeface; text.textAlign = Paint.Align.CENTER
            text.color = if (night) 0xEEFFFFFF.toInt() else 0xEE2B2235.toInt()
            text.textSize = 64f * dp
            c.drawText(if (night) "23:41" else "9:41", w / 2f, h * 0.2f, text)
            text.textSize = 13f * dp
            text.color = if (night) 0xAAFFFFFF.toInt() else 0x992B2235.toInt()
            c.drawText(if (night) "sleepy time" else "Saturday, 12 December", w / 2f, h * 0.2f + 22f * dp, text)
            }
            for (a in world.appIcons) drawAppIcon(c, a, dp, night)
        } else {
            drawAppScreen(c, appOpen!!, w, h, dp)
        }
        if (keyboard) drawKeyboard(c, w, h, dp)
        drawStatusBar(c, w, dp, battery, charging, connected, night || (!home && dark(appOpen)), airplane)
        // home indicator
        if (strip) return
        paint.color = if (night) 0x88FFFFFF.toInt() else 0x552B2235
        r.set(w / 2f - 50f * dp, h - 8f * dp, w / 2f + 50f * dp, h - 4.5f * dp)
        c.drawRoundRect(r, 4f * dp, 4f * dp, paint)
    }

    private fun dark(a: MockApp?) = a != null && (a.pkg.contains("musically") || a.pkg.contains("spotify") || a.pkg.contains("youtube"))

    private fun drawBlobs(c: Canvas, w: Float, h: Float, dp: Float, night: Boolean) {
        paint.color = if (night) 0x22FFFFFF else 0x33FFFFFF
        c.drawCircle(w * 0.15f, h * 0.3f, 70f * dp, paint)
        c.drawCircle(w * 0.95f, h * 0.55f, 90f * dp, paint)
        c.drawCircle(w * 0.4f, h * 0.92f, 60f * dp, paint)
        if (night) {
            paint.color = 0xCCFFFFFF.toInt()
            for (i in 0 until 14) c.drawCircle(((i * 97) % 100) / 100f * w, ((i * 61) % 100) / 100f * h * 0.6f + h * 0.05f, (1f + (i % 3)) * dp * 0.8f, paint)
        }
    }

    private fun drawAppIcon(c: Canvas, a: Anchor, dp: Float, night: Boolean) {
        val bmp = a.pkg?.let { iconSource.icon(it) }
        if (bmp != null) {
            c.drawBitmap(bmp, null, a.rect, bmpPaint)
        } else {
            paint.color = 0xFFB9A4FF.toInt(); c.drawRoundRect(a.rect, 14f * dp, 14f * dp, paint)
        }
        val inDock = !strip && a.rect.bottom > world.height - 120f * dp
        if (!inDock) {
            text.typeface = typeface; text.textAlign = Paint.Align.CENTER
            text.textSize = 10.5f * dp
            text.color = if (night) 0xEEFFFFFF.toInt() else 0xEE2B2235.toInt()
            c.drawText(a.label ?: "", a.rect.centerX(), a.rect.bottom + 14f * dp, text)
        }
    }

    private fun drawStatusBar(c: Canvas, w: Float, dp: Float, battery: Int, charging: Boolean, connected: Boolean, light: Boolean, airplane: Boolean) {
        val ink = if (light) 0xFFFFFFFF.toInt() else 0xFF2B2235.toInt()
        text.typeface = typeface; text.textAlign = Paint.Align.LEFT
        text.color = ink; text.textSize = 13.5f * dp
        val clock = world.status(AnchorKind.CLOCK)!!.rect
        c.drawText("9:41", clock.left, clock.centerY() + 5f * dp, text)
        // notification dots
        val n = world.status(AnchorKind.NOTIFS)!!.rect
        paint.color = ink
        for (i in 0..2) {
            r.set(n.left + i * 12f * dp, n.centerY() - 4.5f * dp, n.left + i * 12f * dp + 9f * dp, n.centerY() + 4.5f * dp)
            c.drawRoundRect(r, 2.5f * dp, 2.5f * dp, paint)
        }
        // camera hole
        paint.color = 0xFF0E0B14.toInt()
        world.cutout?.let { c.drawCircle(it.centerX(), it.centerY(), it.width() / 2f, paint) }
        paint.color = ink
        // wifi (fan)
        val wf = world.status(AnchorKind.WIFI)!!.rect
        if (airplane) {
            text.textSize = 12f * dp; c.drawText("✈", wf.left, wf.bottom, text)
        } else {
            paint.alpha = if (connected) 255 else 70
            path.reset()
            path.moveTo(wf.centerX(), wf.bottom)
            path.lineTo(wf.left, wf.top + 3f * dp)
            path.quadTo(wf.centerX(), wf.top - 3f * dp, wf.right, wf.top + 3f * dp)
            path.close()
            c.drawPath(path, paint)
            paint.alpha = 255
        }
        // signal bars
        val sg = world.status(AnchorKind.SIGNAL)!!.rect
        for (i in 0..3) {
            val bw = sg.width() / 4.6f
            val x = sg.left + i * bw * 1.2f
            val bh = sg.height() * (0.35f + i * 0.22f)
            paint.alpha = if (airplane || (!connected && i > 0)) 70 else 255
            r.set(x, sg.bottom - bh, x + bw, sg.bottom)
            c.drawRoundRect(r, 1.2f * dp, 1.2f * dp, paint)
        }
        paint.alpha = 255
        // battery
        val bt = world.status(AnchorKind.BATTERY)!!.rect
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.4f * dp
        r.set(bt.left, bt.top + 1f * dp, bt.right - 3f * dp, bt.bottom - 1f * dp)
        c.drawRoundRect(r, 3f * dp, 3f * dp, paint)
        paint.style = Paint.Style.FILL
        r.set(bt.right - 2.5f * dp, bt.centerY() - 2.5f * dp, bt.right - 0.5f * dp, bt.centerY() + 2.5f * dp)
        c.drawRoundRect(r, 1f * dp, 1f * dp, paint)
        val lvl = battery.coerceIn(0, 100) / 100f
        paint.color = when {
            charging -> 0xFF4CD964.toInt()
            battery <= 20 -> 0xFFFF3B30.toInt()
            else -> ink
        }
        r.set(bt.left + 2f * dp, bt.top + 3f * dp, bt.left + 2f * dp + (bt.width() - 7f * dp) * lvl, bt.bottom - 3f * dp)
        c.drawRoundRect(r, 1.5f * dp, 1.5f * dp, paint)
        if (charging) {
            text.textAlign = Paint.Align.CENTER; text.textSize = 10f * dp; text.color = if (light) 0xFF2B2235.toInt() else 0xFFFFFFFF.toInt()
            c.drawText("⚡", bt.centerX() - 1.5f * dp, bt.bottom - 2f * dp, text)
        }
    }

    private fun drawAppScreen(c: Canvas, a: MockApp, w: Float, h: Float, dp: Float) {
        val dark = dark(a)
        paint.color = if (dark) 0xFF101014.toInt() else 0xFFFFFFFF.toInt()
        c.drawRect(0f, 0f, w, h, paint)
        // header
        val bmp = iconSource.icon(a.pkg)
        r.set(16f * dp, 46f * dp, 46f * dp, 76f * dp)
        if (bmp != null) c.drawBitmap(bmp, null, r, bmpPaint)
        text.typeface = typeface; text.textAlign = Paint.Align.LEFT
        text.color = if (dark) 0xFFFFFFFF.toInt() else 0xFF2B2235.toInt(); text.textSize = 19f * dp
        c.drawText(a.label, 56f * dp, 68f * dp, text)
        val cat = AppCategory.of(a.pkg)
        val accent = a.color2
        // content cards that feel like that kind of app
        var y = 92f * dp
        val card = if (dark) 0xFF1E1E26.toInt() else 0xFFF4F1F6.toInt()
        when (cat) {
            AppCategory.PHOTO_SOCIAL, AppCategory.SOCIAL -> {
                // stories row
                for (i in 0 until 5) {
                    paint.shader = LinearGradient(0f, y, 0f, y + 52f * dp, a.color, accent, Shader.TileMode.CLAMP)
                    c.drawCircle(38f * dp + i * 66f * dp, y + 26f * dp, 26f * dp, paint)
                    paint.shader = null
                    paint.color = card; c.drawCircle(38f * dp + i * 66f * dp, y + 26f * dp, 22f * dp, paint)
                }
                y += 70f * dp
                for (i in 0 until 3) {
                    paint.color = card; r.set(0f, y, w, y + w * 0.9f); c.drawRect(r, paint)
                    paint.color = 0x22000000; c.drawCircle(w * 0.5f, y + w * 0.45f, w * 0.18f, paint)
                    y += w * 0.9f + 60f * dp
                }
            }
            AppCategory.MESSAGING -> {
                for (i in 0 until 8) {
                    val mine = i % 3 == 1
                    paint.color = if (mine) a.color else card
                    val bw = w * (0.45f + (i * 37 % 30) / 100f)
                    if (mine) r.set(w - 16f * dp - bw, y, w - 16f * dp, y + 44f * dp) else r.set(16f * dp, y, 16f * dp + bw, y + 44f * dp)
                    c.drawRoundRect(r, 18f * dp, 18f * dp, paint)
                    y += 56f * dp
                }
            }
            AppCategory.AI -> {
                paint.color = 0xFFFAF6F0.toInt(); c.drawRect(0f, 84f * dp, w, h, paint)
                for (i in 0 until 6) {
                    paint.color = if (i % 2 == 0) 0xFFEDE6DD.toInt() else 0x00000000
                    r.set(if (i % 2 == 0) w * 0.3f else 18f * dp, y, w - 18f * dp, y + (if (i % 2 == 0) 40f else 90f) * dp)
                    c.drawRoundRect(r, 14f * dp, 14f * dp, paint)
                    if (i % 2 == 1) { paint.color = 0xFFDCD3C8.toInt(); for (k in 0..3) { r.set(18f * dp, y + k * 20f * dp, w - (30f + k * 40f) * dp, y + k * 20f * dp + 9f * dp); c.drawRoundRect(r, 4f * dp, 4f * dp, paint) } }
                    y += (if (i % 2 == 0) 56f else 104f) * dp
                }
                paint.color = 0xFFFFFFFF.toInt(); r.set(14f * dp, h - 80f * dp, w - 14f * dp, h - 30f * dp); c.drawRoundRect(r, 24f * dp, 24f * dp, paint)
                paint.color = a.color; c.drawCircle(w - 40f * dp, h - 55f * dp, 15f * dp, paint)
            }
            else -> {
                for (i in 0 until 6) {
                    paint.color = card; r.set(16f * dp, y, w - 16f * dp, y + 120f * dp); c.drawRoundRect(r, 18f * dp, 18f * dp, paint)
                    paint.color = (accent and 0x00FFFFFF) or 0x55000000; r.set(28f * dp, y + 14f * dp, 120f * dp, y + 106f * dp); c.drawRoundRect(r, 12f * dp, 12f * dp, paint)
                    y += 134f * dp
                }
            }
        }
    }

    private fun drawKeyboard(c: Canvas, w: Float, h: Float, dp: Float) {
        val top = world.keyboardTop ?: return
        paint.color = 0xFFE9E4EE.toInt(); c.drawRect(0f, top, w, h, paint)
        paint.color = 0xFFFFFFFF.toInt()
        val rows = intArrayOf(10, 9, 7)
        val kh = 38f * dp
        for ((ri, n) in rows.withIndex()) {
            val kw = (w - 12f * dp) / 10f
            val off = (10 - n) * kw / 2f
            for (k in 0 until n) {
                r.set(6f * dp + off + k * kw + 2f * dp, top + 14f * dp + ri * (kh + 8f * dp), 6f * dp + off + (k + 1) * kw - 2f * dp, top + 14f * dp + ri * (kh + 8f * dp) + kh)
                c.drawRoundRect(r, 6f * dp, 6f * dp, paint)
            }
        }
        r.set(w * 0.25f, top + 14f * dp + 3 * (kh + 8f * dp), w * 0.75f, top + 14f * dp + 3 * (kh + 8f * dp) + kh)
        c.drawRoundRect(r, 6f * dp, 6f * dp, paint)
    }
}
