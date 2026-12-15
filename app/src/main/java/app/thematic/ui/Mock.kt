package app.thematic.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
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
    /** The phone's own type (system chrome never uses the app's playful font, or it reads as a toy). */
    private val sysMedium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val sysRegular: Typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    private val sysBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val today: String = runCatching {
        java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("EEE, d MMM", java.util.Locale.getDefault()))
    }.getOrDefault("Sat, 12 Dec")

    /** Lay everything out for a canvas of w×h pixels. */
    fun layout(w: Float, h: Float, phoneDpWide: Float = 340f) {
        if (macMockLayout(world, w, h, strip)) return
        val dp = w / phoneDpWide
        world.width = w; world.height = h; world.dp = dp
        world.statusBarH = 30f * dp
        world.navBarH = 14f * dp
        val cy = 15f * dp
        world.cutout = RectF(w / 2f - 8.5f * dp, cy - 8.5f * dp, w / 2f + 8.5f * dp, cy + 8.5f * dp)
        world.statusAnchors = listOf(
            Anchor("m:clock", AnchorKind.CLOCK, RectF(18f * dp, cy - 6f * dp, 46f * dp, cy + 6f * dp)),
            Anchor("m:notifs", AnchorKind.NOTIFS, RectF(52f * dp, cy - 5.5f * dp, 90f * dp, cy + 5.5f * dp)),
            Anchor("m:wifi", AnchorKind.WIFI, RectF(w - 76f * dp, cy - 5.5f * dp, w - 61f * dp, cy + 5.5f * dp)),
            Anchor("m:signal", AnchorKind.SIGNAL, RectF(w - 57f * dp, cy - 5.5f * dp, w - 42f * dp, cy + 5.5f * dp)),
            Anchor("m:battery", AnchorKind.BATTERY, RectF(w - 38f * dp, cy - 5.5f * dp, w - 18f * dp, cy + 5.5f * dp)),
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
            val dockTop = h - world.navBarH - icon - 24f * dp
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

    // wallpaper tones (Material-style: one hue, many tones), cached per wallpaper and size
    private var wallKey = 0L
    private var wallShader: LinearGradient? = null
    private val blobShaders = arrayOfNulls<RadialGradient>(4)
    private var darkWall = true
    private var tone90 = 0
    private var tone30 = 0

    private fun mixc(a: Int, b: Int, t: Float): Int {
        val u = t.coerceIn(0f, 1f)
        fun ch(sh: Int) = ((((a shr sh) and 0xFF) * (1f - u) + ((b shr sh) and 0xFF) * u).toInt() and 0xFF) shl sh
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    private fun lum(c: Int) = (((c shr 16) and 0xFF) * 0.299f + ((c shr 8) and 0xFF) * 0.587f + (c and 0xFF) * 0.114f) / 255f

    private val hsv = FloatArray(3)

    /** The same hue, at a chosen saturation and brightness (how Material You makes a whole palette from one colour). */
    private fun tone(c: Int, sat: Float, value: Float, hueShift: Float = 0f): Int {
        android.graphics.Color.colorToHSV(c, hsv)
        hsv[0] = (hsv[0] + hueShift + 360f) % 360f
        hsv[1] = sat.coerceIn(0f, 1f); hsv[2] = value.coerceIn(0f, 1f)
        return android.graphics.Color.HSVToColor(hsv)
    }

    private fun prepWall(w: Float, h: Float, night: Boolean) {
        val key = (wallTop.toLong() * 31 + wallBottom) * 31 + w.toLong() * 7 + h.toLong() + if (night) 1 else 0
        if (key == wallKey && wallShader != null) return
        wallKey = key
        // one hue from the pack, made into a soft, vivid wallpaper: light at the top, deep at the bottom, with blobs
        android.graphics.Color.colorToHSV(wallBottom, hsv)
        val s0 = hsv[1].coerceAtLeast(0.32f)
        val v = if (night) 0.38f else 1f
        val top = tone(wallBottom, s0 * 0.45f, 0.93f * v, -12f)
        val mid = tone(wallBottom, s0 * 0.75f, 0.74f * v)
        val bot = tone(wallBottom, s0 * 0.9f, 0.46f * v, 14f)
        wallShader = LinearGradient(0f, 0f, 0f, h, intArrayOf(top, mid, bot), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val light = tone(wallBottom, s0 * 0.35f, 0.99f * v, -28f)
        val deep = tone(wallBottom, s0 * 1.05f, 0.42f * v, 30f)
        val blobs = arrayOf(
            floatArrayOf(0.08f, 0.6f, 0.62f), floatArrayOf(0.98f, 0.36f, 0.55f),
            floatArrayOf(0.5f, 1.02f, 0.62f), floatArrayOf(0.82f, 0.8f, 0.4f),
        )
        for ((i, bl) in blobs.withIndex()) {
            val col = if (i % 2 == 0) light else deep
            blobShaders[i] = RadialGradient(bl[0] * w, bl[1] * h, bl[2] * w,
                intArrayOf((col and 0x00FFFFFF) or 0x99000000.toInt(), (col and 0x00FFFFFF) or 0x44000000, col and 0x00FFFFFF),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        darkWall = lum(top) < 0.62f
        tone90 = if (night) tone(wallBottom, s0 * 0.5f, 0.3f) else tone(wallBottom, s0 * 0.22f, 0.97f)
        tone30 = if (night) tone(wallBottom, s0 * 0.35f, 0.85f) else tone(wallBottom, s0 * 0.9f, 0.36f)
    }

    fun draw(c: Canvas, battery: Int, charging: Boolean, connected: Boolean, night: Boolean, airplane: Boolean) {
        if (macMockDraw(c, world, battery, charging, night, strip, typeface, wallTop)) return
        val w = world.width; val h = world.height; val dp = world.dp
        prepWall(w, h, night)
        // wallpaper or app
        if (home || appOpen == null) {
            paint.shader = wallShader
            c.drawRect(0f, 0f, w, h, paint)
            for (sh in blobShaders) { paint.shader = sh; c.drawRect(0f, 0f, w, h, paint) }
            paint.shader = null
            if (night) drawStars(c, w, h, dp)
            if (!strip) {
                drawGlance(c, dp, night)
                drawClockWidget(c, w, h, dp, night)
                drawDock(c, w, h, dp)
            }
            for (a in world.appIcons) drawAppIcon(c, a, dp, night)
        } else {
            drawAppScreen(c, appOpen!!, w, h, dp)
        }
        if (keyboard) drawKeyboard(c, w, h, dp)
        val lightInk = if (home || appOpen == null) darkWall || night else dark(appOpen)
        drawStatusBar(c, w, dp, battery, charging, connected, lightInk, airplane)
        if (strip) return
        // the gesture handle
        paint.color = if (lightInk) 0xD9FFFFFF.toInt() else 0xB31B1B1F.toInt()
        r.set(w / 2f - 31f * dp, h - 7.5f * dp, w / 2f + 31f * dp, h - 5f * dp)
        c.drawRoundRect(r, 2f * dp, 2f * dp, paint)
    }

    private fun dark(a: MockApp?) = a != null && (a.pkg.contains("musically") || a.pkg.contains("spotify") || a.pkg.contains("youtube"))

    private fun drawStars(c: Canvas, w: Float, h: Float, dp: Float) {
        paint.color = 0x99FFFFFF.toInt()
        for (i in 0 until 16) c.drawCircle(((i * 97 + 13) % 100) / 100f * w, ((i * 61 + 7) % 100) / 100f * h * 0.55f + 40f * dp, (0.6f + (i % 3) * 0.45f) * dp, paint)
    }

    /** "At a glance": the date and the weather, small and quiet, top left. */
    private fun drawGlance(c: Canvas, dp: Float, night: Boolean) {
        val ink = if (darkWall || night) 0xF2FFFFFF.toInt() else 0xF21B1B1F.toInt()
        text.typeface = sysRegular; text.textAlign = Paint.Align.LEFT; text.color = ink
        text.textSize = 17f * dp
        text.setShadowLayer(1.2f * dp, 0f, 0.5f * dp, if (darkWall || night) 0x40000000 else 0)
        val y0 = world.statusBarH + 36f * dp
        c.drawText(today, 24f * dp, y0, text)
        // a little sun (or moon) and the temperature
        val sy = y0 + 18f * dp; val sx = 31f * dp
        paint.color = if (night) 0xFFE9E3FF.toInt() else 0xFFFFC94A.toInt()
        if (night) {
            c.drawCircle(sx, sy, 5.5f * dp, paint)
            paint.color = tone(wallBottom, 0.3f, 0.36f, -12f)
            c.drawCircle(sx + 2.8f * dp, sy - 2.2f * dp, 4.6f * dp, paint)
        } else {
            c.drawCircle(sx, sy, 4.2f * dp, paint)
            paint.strokeWidth = 1.4f * dp; paint.strokeCap = Paint.Cap.ROUND
            for (k in 0 until 8) {
                val a = k * Math.PI / 4
                val cs = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
                c.drawLine(sx + cs * 6.2f * dp, sy + sn * 6.2f * dp, sx + cs * 8f * dp, sy + sn * 8f * dp, paint)
            }
        }
        text.textSize = 13.5f * dp
        c.drawText(if (night) "14°  Clear" else "21°  Sunny", 43f * dp, sy + 4.8f * dp, text)
        text.clearShadowLayer()
    }

    /** The scalloped "cookie" clock widget, in the wallpaper's own tones. */
    private fun drawClockWidget(c: Canvas, w: Float, h: Float, dp: Float, night: Boolean) {
        val cx = w / 2f; val cy = world.statusBarH + 138f * dp; val rr = 50f * dp
        path.reset()
        val n = 288
        for (i in 0..n) {
            val th = i * 2.0 * Math.PI / n
            val rad = rr * (1f + 0.042f * Math.cos(12 * th).toFloat())
            val x = cx + rad * Math.cos(th).toFloat(); val y = cy + rad * Math.sin(th).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        paint.color = 0x22000000; c.save(); c.translate(0f, 2f * dp); c.drawPath(path, paint); c.restore()
        paint.color = tone90; c.drawPath(path, paint)
        // 9:41, with fat rounded hands
        paint.strokeCap = Paint.Cap.ROUND; paint.style = Paint.Style.STROKE
        fun hand(deg: Float, len: Float, width: Float, col: Int) {
            val a = Math.toRadians((deg - 90f).toDouble())
            paint.color = col; paint.strokeWidth = width
            c.drawLine(cx, cy, cx + (Math.cos(a) * len).toFloat(), cy + (Math.sin(a) * len).toFloat(), paint)
        }
        hand(41f * 6f, rr * 0.68f, 6.5f * dp, mixc(tone30, tone90, 0.25f))
        hand((9f + 41f / 60f) * 30f, rr * 0.44f, 9f * dp, tone30)
        paint.style = Paint.Style.FILL
        paint.color = mixc(tone90, 0xFFFFFFFF.toInt(), 0.5f); c.drawCircle(cx, cy, 3f * dp, paint)
        paint.color = tone30; c.drawCircle(cx, cy + rr * 0.8f, 2.6f * dp, paint)
    }

    /** One UI dock: a frosted glass plate with a bright inner rim and page dots above it. */
    private fun drawDock(c: Canvas, w: Float, h: Float, dp: Float) {
        val dock = world.appIcons.lastOrNull() ?: return
        val top = dock.rect.top - 11f * dp; val bot = dock.rect.bottom + 11f * dp
        r.set(12f * dp, top, w - 12f * dp, bot)
        val rad = (bot - top) * 0.42f
        paint.color = 0x14000000; paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f * dp
        c.drawRoundRect(r, rad, rad, paint)
        paint.style = Paint.Style.FILL
        paint.color = if (darkWall) 0x3DFFFFFF else 0x52FFFFFF
        c.drawRoundRect(r, rad, rad, paint)
        // the light catching the top edge of the glass
        paint.shader = LinearGradient(0f, top, 0f, top + rad, 0x80FFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f * dp
        r.inset(0.5f * dp, 0.5f * dp)
        c.drawRoundRect(r, rad, rad, paint)
        paint.shader = null; paint.style = Paint.Style.FILL
        // page dots
        val dy = top - 14f * dp
        for (i in 0 until 3) {
            paint.color = if (i == 0) (if (darkWall) 0xF2FFFFFF.toInt() else 0xE61B1B1F.toInt()) else (if (darkWall) 0x73FFFFFF else 0x591B1B1F)
            c.drawCircle(w / 2f + (i - 1) * 9f * dp, dy, 2.6f * dp, paint)
        }
    }

    private fun drawAppIcon(c: Canvas, a: Anchor, dp: Float, night: Boolean) {
        val bmp = a.pkg?.let { iconSource.icon(it) }
        // a soft shadow under each icon, like the real launcher
        paint.color = 0x1F000000
        r.set(a.rect.left + 1.5f * dp, a.rect.top + 2.5f * dp, a.rect.right - 1.5f * dp, a.rect.bottom + 2f * dp)
        c.drawRoundRect(r, a.rect.width() * 0.3f, a.rect.width() * 0.3f, paint)
        if (bmp != null) {
            c.drawBitmap(bmp, null, a.rect, bmpPaint)
        } else {
            paint.color = 0xFFB9A4FF.toInt(); c.drawRoundRect(a.rect, 14f * dp, 14f * dp, paint)
        }
        val inDock = !strip && a.rect.bottom > world.height - 120f * dp
        if (!inDock) {
            val light = darkWall || night
            text.typeface = sysRegular; text.textAlign = Paint.Align.CENTER
            text.textSize = 10.8f * dp
            text.color = if (light) 0xFFFFFFFF.toInt() else 0xFF1B1B1F.toInt()
            text.setShadowLayer(1.4f * dp, 0f, 0.6f * dp, if (light) 0x59000000 else 0)
            c.drawText(a.label ?: "", a.rect.centerX(), a.rect.bottom + 15f * dp, text)
            text.clearShadowLayer()
        }
    }

    private fun drawStatusBar(c: Canvas, w: Float, dp: Float, battery: Int, charging: Boolean, connected: Boolean, light: Boolean, airplane: Boolean) {
        val ink = if (light) 0xF2FFFFFF.toInt() else 0xFF1B1B1F.toInt()
        val cy = world.cutout?.centerY() ?: (15f * dp)
        text.typeface = sysMedium; text.textAlign = Paint.Align.LEFT
        text.color = ink; text.textSize = 12.5f * dp
        val clock = world.status(AnchorKind.CLOCK)!!.rect
        c.drawText("9:41", clock.left, cy + 4.4f * dp, text)
        // notification icons: little monochrome glyphs (a message, a mail, a photo)
        val n = world.status(AnchorKind.NOTIFS)!!.rect
        paint.color = ink
        var x = n.left
        // chat bubble
        r.set(x, cy - 4.6f * dp, x + 10f * dp, cy + 3.2f * dp); c.drawRoundRect(r, 3.4f * dp, 3.4f * dp, paint)
        path.reset(); path.moveTo(x + 2f * dp, cy + 2f * dp); path.lineTo(x + 1.2f * dp, cy + 5.4f * dp); path.lineTo(x + 5.2f * dp, cy + 2.6f * dp); path.close(); c.drawPath(path, paint)
        x += 15f * dp
        // mail
        paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.4f * dp; paint.strokeJoin = Paint.Join.ROUND
        r.set(x, cy - 4f * dp, x + 11f * dp, cy + 4f * dp); c.drawRoundRect(r, 1.5f * dp, 1.5f * dp, paint)
        path.reset(); path.moveTo(x + 0.8f * dp, cy - 3f * dp); path.lineTo(x + 5.5f * dp, cy + 0.6f * dp); path.lineTo(x + 10.2f * dp, cy - 3f * dp); c.drawPath(path, paint)
        x += 16f * dp
        // photo (a rounded square with a circle)
        r.set(x, cy - 4.6f * dp, x + 9.2f * dp, cy + 4.6f * dp); c.drawRoundRect(r, 2.8f * dp, 2.8f * dp, paint)
        c.drawCircle(x + 4.6f * dp, cy, 2.1f * dp, paint)
        paint.style = Paint.Style.FILL
        // the camera: a black hole with a faint ring and a lens glint
        world.cutout?.let { cut ->
            paint.color = 0xFF000000.toInt(); c.drawCircle(cut.centerX(), cut.centerY(), cut.width() / 2f, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1f * dp; paint.color = 0xFF1C1C22.toInt()
            c.drawCircle(cut.centerX(), cut.centerY(), cut.width() / 2f - 1.6f * dp, paint)
            paint.style = Paint.Style.FILL; paint.color = 0x993A5A7A.toInt()
            c.drawCircle(cut.centerX() - 2.2f * dp, cut.centerY() - 2.2f * dp, 1.3f * dp, paint)
        }
        paint.color = ink
        // wifi: a filled fan, like the real one
        val wf = world.status(AnchorKind.WIFI)!!.rect
        if (airplane) {
            text.typeface = sysRegular; text.textSize = 11.5f * dp; c.drawText("✈", wf.left, wf.bottom, text)
        } else {
            val rad = wf.height() * 1.05f
            r.set(wf.centerX() - rad, wf.bottom - rad, wf.centerX() + rad, wf.bottom + rad)
            paint.alpha = if (connected) 255 else 80
            c.drawArc(r, 225f, 90f, true, paint)
            paint.alpha = 255
        }
        // signal: a filled wedge, dimmer where there are no bars
        val sg = world.status(AnchorKind.SIGNAL)!!.rect
        path.reset(); path.moveTo(sg.left, sg.bottom); path.lineTo(sg.right, sg.bottom); path.lineTo(sg.right, sg.top); path.close()
        paint.alpha = 85; c.drawPath(path, paint)
        if (!airplane && connected) {
            paint.alpha = 255
            c.save(); c.clipRect(sg.left, sg.top, sg.left + sg.width() * 0.78f, sg.bottom); c.drawPath(path, paint); c.restore()
        }
        paint.alpha = 255
        // battery: a pill with the level inside it and the number on top
        val bt = world.status(AnchorKind.BATTERY)!!.rect
        val bodyR = bt.right - 2.4f * dp
        r.set(bt.left, bt.centerY() - 5.2f * dp, bodyR, bt.centerY() + 5.2f * dp)
        val pr = 3.4f * dp
        paint.alpha = 90; c.drawRoundRect(r, pr, pr, paint); paint.alpha = 255
        val lvl = battery.coerceIn(0, 100) / 100f
        paint.color = when { charging -> 0xFF34C759.toInt(); battery <= 20 -> 0xFFFF453A.toInt(); else -> ink }
        c.save(); c.clipRect(r.left, r.top, r.left + r.width() * lvl, r.bottom); c.drawRoundRect(r, pr, pr, paint); c.restore()
        paint.color = ink; paint.alpha = 140
        r.set(bodyR + 0.6f * dp, bt.centerY() - 2.2f * dp, bt.right, bt.centerY() + 2.2f * dp)
        c.drawRoundRect(r, 1f * dp, 1f * dp, paint); paint.alpha = 255
        text.typeface = sysBold; text.textAlign = Paint.Align.CENTER; text.textSize = 7.6f * dp
        text.color = if (light) 0xFF1B1B1F.toInt() else 0xFFFFFFFF.toInt()
        val mid = (bt.left + bodyR) / 2f
        if (charging) {
            // a little bolt instead of the number
            path.reset()
            path.moveTo(mid + 0.8f * dp, bt.centerY() - 4.2f * dp); path.lineTo(mid - 2.4f * dp, bt.centerY() + 0.6f * dp)
            path.lineTo(mid - 0.2f * dp, bt.centerY() + 0.6f * dp); path.lineTo(mid - 0.9f * dp, bt.centerY() + 4.2f * dp)
            path.lineTo(mid + 2.4f * dp, bt.centerY() - 0.8f * dp); path.lineTo(mid + 0.2f * dp, bt.centerY() - 0.8f * dp); path.close()
            paint.color = text.color; c.drawPath(path, paint)
        } else {
            c.drawText("${battery.coerceIn(0, 100)}", mid, bt.centerY() + 2.7f * dp, text)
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
