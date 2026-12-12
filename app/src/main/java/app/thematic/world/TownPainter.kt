package app.thematic.world

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import app.thematic.engine.Together
import app.thematic.engine.TogetherPainter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Draws Pocketville: a sky that follows the real clock, faded far hills, a tree line, every place on the street,
 * the people, and the little things that make it feel alive (wind in the trees, smoke, flags, fireflies, lamps).
 * Layers and colours follow research notes 8 (parallax 0 / 0.04 / 0.15 / 0.35 / 0.65 / 1 / 1.25).
 */
class TownPainter(private val dp: Float, typeface: Typeface?) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; this.typeface = typeface ?: Typeface.DEFAULT_BOLD }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tintPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY) }
    private val sky = Paint()
    private val path = Path()
    private val r = RectF()
    private val m = Matrix()
    private val props = TogetherPainter()
    private val windowGlow = RadialGradient(0f, 0f, 1f, intArrayOf(0xFFFFF1C2.toInt(), 0xFFFFD66E.toInt(), 0x00EBAC4E), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
    private val halo = RadialGradient(0f, 0f, 1f, intArrayOf(0x88FFE9A8.toInt(), 0x00FFE9A8), null, Shader.TileMode.CLAMP)
    private lateinit var c: Canvas
    private lateinit var town: Town

    // this frame
    private var t = 0f
    private var minute = 0f
    private var zen = 0; private var mid = 0; private var hor = 0; private var tint = -1
    private var night = 0f
    private var lampsOn = false
    private var G = 0f
    private var camX = 0f
    private var vw = 0f
    private var vh = 0f
    private val busy = IntArray(Place.entries.size)

    // things that glow after the night tint: windows (l, t, r, b), lamps (x, y), little lights (x, y, radius, colour)
    private val wins = FloatArray(4 * 160); private var nWins = 0
    private val lamps = FloatArray(2 * 40); private var nLamps = 0
    private val dots = FloatArray(4 * 120); private var nDots = 0

    private var skyKey = -1
    private val leaves = ArrayList<Leaf>()
    private class Leaf(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, var vr: Float, var life: Float, val max: Float, val color: Int)
    private var birdT = 20f
    private var birdX = 0f; private var birdY = 0f; private var birdDir = 1f; private var birdN = 0

    // ------------------------------------------------------------------
    // Colour
    // ------------------------------------------------------------------

    private fun mix(a: Int, b: Int, k: Float): Int {
        val u = k.coerceIn(0f, 1f)
        val aa = (a ushr 24) and 255; val ar = (a shr 16) and 255; val ag = (a shr 8) and 255; val ab = a and 255
        val ba = (b ushr 24) and 255; val br = (b shr 16) and 255; val bg = (b shr 8) and 255; val bb = b and 255
        return ((aa + (ba - aa) * u).toInt() shl 24) or ((ar + (br - ar) * u).toInt() shl 16) or ((ag + (bg - ag) * u).toInt() shl 8) or (ab + (bb - ab) * u).toInt()
    }

    private fun mul(a: Int, b: Int): Int {
        val ar = (a shr 16) and 255; val ag = (a shr 8) and 255; val ab = a and 255
        val br = (b shr 16) and 255; val bg = (b shr 8) and 255; val bb = b and 255
        return (a and 0xFF000000.toInt()) or ((ar * br / 255) shl 16) or ((ag * bg / 255) shl 8) or (ab * bb / 255)
    }

    private fun alpha(cl: Int, a: Float) = (cl and 0x00FFFFFF) or ((((cl ushr 24) and 255) * a.coerceIn(0f, 1f)).toInt() shl 24)
    private fun dark(cl: Int, k: Float) = mix(cl, (cl and 0xFF000000.toInt()) or 0x1E1428, k)

    /** A far-away colour: pulled towards the horizon, then lit like the sky. */
    private fun far(cl: Int, k: Float) = mul(mix(cl, hor, k), tint)

    private fun hash(i: Int): Float {
        var x = i * 374761393 + 668265263
        x = (x xor (x ushr 13)) * 1274126177
        return ((x xor (x ushr 16)) and 0xFFFFFF) / 16777215f
    }

    // sky keys: minute, zenith, middle, horizon, scenery tint
    private val keys = arrayOf(
        intArrayOf(0, 0xFF0B102A.toInt(), 0xFF1C2758.toInt(), 0xFF2B386C.toInt(), 0xFF5A62B0.toInt()),
        intArrayOf(4 * 60 + 40, 0xFF0B102A.toInt(), 0xFF1C2758.toInt(), 0xFF2B386C.toInt(), 0xFF5A62B0.toInt()),
        intArrayOf(5 * 60 + 50, 0xFF8277C7.toInt(), 0xFFB194D8.toInt(), 0xFFFAC4C1.toInt(), 0xFFB8A8D8.toInt()),
        intArrayOf(6 * 60 + 40, 0xFF94C3D5.toInt(), 0xFFDBC29E.toInt(), 0xFFFEB27D.toInt(), 0xFFFFE6CC.toInt()),
        intArrayOf(8 * 60 + 30, 0xFF6EC1F2.toInt(), 0xFF9ED6F7.toInt(), 0xFFDDF2FB.toInt(), 0xFFFFFFFF.toInt()),
        intArrayOf(16 * 60 + 30, 0xFF6EC1F2.toInt(), 0xFF9ED6F7.toInt(), 0xFFDDF2FB.toInt(), 0xFFFFFFFF.toInt()),
        intArrayOf(17 * 60 + 40, 0xFF8B789F.toInt(), 0xFFD6887C.toInt(), 0xFFFFA53A.toInt(), 0xFFFFE6CC.toInt()),
        intArrayOf(18 * 60 + 30, 0xFF493368.toInt(), 0xFF934973.toInt(), 0xFFF27839.toInt(), 0xFFD29BC0.toInt()),
        intArrayOf(19 * 60 + 10, 0xFF3C427C.toInt(), 0xFF6268A1.toInt(), 0xFFD4897D.toInt(), 0xFF9C98D8.toInt()),
        intArrayOf(20 * 60 + 30, 0xFF122160.toInt(), 0xFF3F43A8.toInt(), 0xFF7C6BCC.toInt(), 0xFF6A70C0.toInt()),
        intArrayOf(23 * 60 + 30, 0xFF0B102A.toInt(), 0xFF1C2758.toInt(), 0xFF2B386C.toInt(), 0xFF5A62B0.toInt()),
        intArrayOf(24 * 60, 0xFF0B102A.toInt(), 0xFF1C2758.toInt(), 0xFF2B386C.toInt(), 0xFF5A62B0.toInt()),
    )

    private fun skyAt(mn: Float) {
        var i = 0
        while (i < keys.size - 2 && keys[i + 1][0] <= mn) i++
        val a = keys[i]; val b = keys[i + 1]
        val k = ((mn - a[0]) / max(1, b[0] - a[0])).coerceIn(0f, 1f)
        val e = k * k * (3f - 2f * k)
        zen = mix(a[1], b[1], e); mid = mix(a[2], b[2], e); hor = mix(a[3], b[3], e); tint = mix(a[4], b[4], e)
        // how dark it is (0 day .. 1 night), from the tint's brightness
        val lum = (((tint shr 16) and 255) + ((tint shr 8) and 255) + (tint and 255)) / 765f
        night = ((1f - lum) / 0.45f).coerceIn(0f, 1f)
        lampsOn = mn >= 18 * 60 + 40 || mn < 6 * 60 + 20
    }

    /** Short name of the time of day, for the clock chip. */
    fun phase(mn: Float): String = when {
        mn < 5 * 60 -> "🌙"; mn < 7 * 60 -> "🌅"; mn < 17 * 60 + 30 -> "☀️"; mn < 19 * 60 + 30 -> "🌇"; else -> "🌙"
    }

    /** The sky's middle colour right now (the screen tints its cards with it). */
    fun skyMid(mn: Float): Int { skyAt(mn); return mid }

    // ------------------------------------------------------------------
    // Frame
    // ------------------------------------------------------------------

    private fun prep(canvas: Canvas, town: Town, camX: Float, w: Float, h: Float) {
        c = canvas; this.town = town
        t = town.time; minute = town.minuteOfDay; G = town.groundY; this.camX = camX; vw = w; vh = h
        skyAt(minute)
    }

    /** Everything far away: sky, sun or moon, clouds, hills and the tree line (the screen may soften it like a lens). */
    fun drawBackdrop(canvas: Canvas, town: Town, camX: Float, w: Float, h: Float, dt: Float) {
        prep(canvas, town, camX, w, h)
        drawSky()
        drawSunMoon()
        drawClouds(0.04f, G * 0.18f, G * 0.42f, 1.15f, 7, 2.2f)
        drawRidge()
        drawClouds(0.22f, G - 128f * dp, G - 92f * dp, 0.9f, 5, 4f)
        drawHills()
        drawBirds(dt)
        drawTreeLine()
    }

    /** The street and its people, lit like the hour, then the lights and the words on top. */
    fun drawStreet(canvas: Canvas, town: Town, camX: Float, w: Float, h: Float, selected: String?, dt: Float) {
        prep(canvas, town, camX, w, h)
        nWins = 0; nLamps = 0; nDots = 0
        busy.fill(0)
        for (f in town.folks) if (!f.inside && f.settled) f.stand?.lot?.let { busy[it.place.ordinal]++ }
        val tinted = tint != -1 && tint != 0xFFFFFFFF.toInt()
        val save = if (tinted) c.saveLayer(0f, 0f, w, h, null) else c.save()
        c.translate(-camX, 0f)
        drawLawn()
        for (lot in town.lots) if (lot.x1 + 140f * dp > camX && lot.x0 - 140f * dp < camX + w) drawPlace(lot)
        drawPath()
        for (lot in town.lots) if (lot.x1 + 40f * dp > camX && lot.x0 - 40f * dp < camX + w) drawPathThings(lot)
        drawPeople(selected)
        drawSnow()
        drawLeaves(dt)
        drawForeground()
        if (tinted) {
            // the hour's light on everything drawn in this layer (and only there: the sky has its own colours)
            tintPaint.color = mix(tint, 0xFFFFFFFF.toInt(), 0.12f)
            c.drawRect(camX, 0f, camX + w, h, tintPaint)
        }
        c.restoreToCount(save)
        // a soft fall-off at the very bottom, like the edge of a lens
        fill.shader = bottomShade(h); c.drawRect(0f, h * 0.82f, w, h, fill); fill.shader = null

        // light, after the tint
        c.save(); c.translate(-camX, 0f)
        drawGlows()
        town.engine.fx.draw(c)
        for (f in town.folks) if (f.visible && f.meet?.hidden != true) town.engine.drawPuppetBubble(c, f.pet)
        for (f in town.folks) if (f.visible) f.say?.let { speech(f, it) }
        town.byId[selected]?.let { if (it.visible) nameTag(it) }
        c.restore()
    }

    /** Both, in one go (tests and small previews). */
    fun draw(canvas: Canvas, town: Town, camX: Float, w: Float, h: Float, selected: String?, dt: Float) {
        drawBackdrop(canvas, town, camX, w, h, dt)
        drawStreet(canvas, town, camX, w, h, selected, dt)
    }

    private var shadeH = -1f
    private var shade: LinearGradient? = null
    private fun bottomShade(h: Float): LinearGradient {
        if (shade == null || shadeH != h) { shadeH = h; shade = LinearGradient(0f, h * 0.82f, 0f, h, 0x00000000, 0x2A1E1428, Shader.TileMode.CLAMP) }
        return shade!!
    }

    // ------------------------------------------------------------------
    // Sky and far away
    // ------------------------------------------------------------------

    private fun drawSky() {
        val key = (minute * 4f).toInt() * 31 + G.toInt()
        if (key != skyKey) {
            skyKey = key
            sky.shader = LinearGradient(0f, 0f, 0f, G, intArrayOf(zen, mid, hor), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, vw, vh, sky)
        if (night > 0.05f) {
            // stars: fixed in the sky, drifting a touch with the view, each twinkling at its own pace
            val n = 70
            for (i in 0 until n) {
                val sx = ((hash(i) * vw * 3f - camX * 0.02f) % vw + vw) % vw
                val sy = hash(i + 500) * G * 0.7f
                val tw = 0.7f + 0.3f * sin(t * (1.2f + hash(i + 900) * 1.6f) + i)
                fill.color = alpha(0xFFFFF6D8.toInt(), night * tw * (0.4f + 0.6f * hash(i + 77)))
                val rr = (0.7f + hash(i + 300) * 1.1f) * dp
                if (hash(i + 1234) > 0.93f) star4(sx, sy, rr * 2.6f) else c.drawCircle(sx, sy, rr, fill)
            }
        }
    }

    private fun star4(x: Float, y: Float, s: Float) {
        path.reset()
        path.moveTo(x, y - s); path.quadTo(x, y, x + s, y); path.quadTo(x, y, x, y + s); path.quadTo(x, y, x - s, y); path.quadTo(x, y, x, y - s)
        c.drawPath(path, fill)
    }

    private fun drawSunMoon() {
        val day = minute in (6f * 60f)..(18f * 60f + 40f)
        val u = if (day) (minute - 360f) / (760f) else (((minute - 1120f) + 1440f) % 1440f) / 680f
        val x = vw * (0.12f + 0.76f * u.coerceIn(0f, 1f))
        val y = G * 0.86f - G * 0.62f * sin(u.coerceIn(0f, 1f) * PI.toFloat())
        val rad = 20f * dp
        if (day) {
            glow.shader = halo; m.setScale(rad * 3.2f, rad * 3.2f); m.postTranslate(x, y); halo.setLocalMatrix(m)
            c.drawCircle(x, y, rad * 3.2f, glow); glow.shader = null
            fill.color = mix(0xFFFFE9A8.toInt(), 0xFFFFB27D.toInt(), 1f - sin(u * PI.toFloat()).coerceIn(0f, 1f))
            c.drawCircle(x, y, rad, fill)
        } else {
            fill.color = alpha(0xFFFFF6D8.toInt(), 0.18f * night); c.drawCircle(x, y, rad * 2f, fill)
            fill.color = 0xFFFFF3C4.toInt(); c.drawCircle(x, y, rad, fill)
            // a crescent: the sky takes a bite out of it
            fill.color = mix(zen, mid, 0.4f); c.drawCircle(x + rad * 0.55f, y - rad * 0.3f, rad * 0.86f, fill)
            // and it's asleep
            line.color = 0xFF8A7A5A.toInt(); line.strokeWidth = 1.6f * dp
            r.set(x - rad * 0.72f, y - rad * 0.05f, x - rad * 0.34f, y + rad * 0.3f); c.drawArc(r, 20f, 140f, false, line)
            fill.color = 0x55FF9DB0; c.drawCircle(x - rad * 0.5f, y + rad * 0.45f, rad * 0.14f, fill)
        }
    }

    private fun drawClouds(k: Float, y0: Float, y1: Float, scale: Float, n: Int, speed: Float) {
        val span = vw * 2.2f
        val base = mix(0xFFFFFFFF.toInt(), mid, 0.18f)
        val under = mix(base, hor, 0.35f)
        for (i in 0 until n) {
            val seed = i * 7 + (k * 100).toInt()
            val drift = t * speed * dp * (0.6f + town.wind)
            val x = ((hash(seed) * span + drift - camX * k) % span + span) % span - vw * 0.5f
            val y = y0 + (y1 - y0) * hash(seed + 1)
            val s = (22f + 26f * hash(seed + 2)) * dp * scale
            fill.color = mul(under, tint); cloud(x, y + s * 0.12f, s)
            fill.color = mul(base, tint); cloud(x, y, s)
        }
    }

    private fun cloud(x: Float, y: Float, s: Float) {
        c.drawCircle(x - s * 0.7f, y + s * 0.1f, s * 0.45f, fill)
        c.drawCircle(x - s * 0.15f, y - s * 0.2f, s * 0.62f, fill)
        c.drawCircle(x + s * 0.5f, y, s * 0.5f, fill)
        r.set(x - s * 1.1f, y + s * 0.05f, x + s * 0.95f, y + s * 0.5f); c.drawRoundRect(r, s * 0.25f, s * 0.25f, fill)
    }

    private fun drawRidge() {
        val k = 0.15f
        fill.color = far(0xFF9CCFB8.toInt(), 0.65f)
        path.reset(); path.moveTo(0f, vh)
        var x = 0f
        val step = 10f * dp
        while (x <= vw + step) {
            val wx = (x + camX * k) / dp
            val y = G - 150f * dp - (34f * sin(wx * 0.006f) + 22f * sin(wx * 0.017f + 1.1f) + 10f * sin(wx * 0.041f)) * dp
            path.lineTo(x, y); x += step
        }
        path.lineTo(vw, vh); path.close()
        c.drawPath(path, fill)
        // a snowy peak far behind the castle end of town
        fill.color = far(0xFFFFFFFF.toInt(), 0.5f)
        val px = town.lotOf(Place.CASTLE).cx * k - camX * k + vw * 0.5f
        if (px > -200f * dp && px < vw + 200f * dp) {
            path.reset(); path.moveTo(px - 70f * dp, G - 150f * dp); path.lineTo(px, G - 250f * dp); path.lineTo(px + 80f * dp, G - 140f * dp); path.close()
            fill.color = far(0xFF8FB9C9.toInt(), 0.55f); c.drawPath(path, fill)
            path.reset(); path.moveTo(px - 26f * dp, G - 212f * dp); path.lineTo(px, G - 250f * dp); path.lineTo(px + 30f * dp, G - 208f * dp)
            path.lineTo(px + 12f * dp, G - 214f * dp); path.lineTo(px, G - 204f * dp); path.lineTo(px - 12f * dp, G - 214f * dp); path.close()
            fill.color = far(0xFFFFFFFF.toInt(), 0.35f); c.drawPath(path, fill)
        }
    }

    private fun drawHills() {
        val k = 0.35f
        val col = far(0xFF7DC08A.toInt(), 0.4f)
        fill.color = col
        path.reset(); path.moveTo(0f, vh)
        var x = 0f
        val step = 8f * dp
        while (x <= vw + step) {
            val wx = (x + camX * k) / dp
            val y = G - 78f * dp - (26f * sin(wx * 0.011f + 0.4f) + 14f * sin(wx * 0.027f + 2f)) * dp
            path.lineTo(x, y); x += step
        }
        path.lineTo(vw, vh); path.close()
        c.drawPath(path, fill)
        line.color = mix(col, 0xFF1E1428.toInt(), 0.25f); line.strokeWidth = 1.2f * dp
        c.drawPath(path, line)
        // a few far cottages on the hills; at night some windows are lit
        val spacing = 260f * dp
        val first = floor((camX * k) / spacing).toInt() - 1
        for (i in first..first + (vw / spacing).toInt() + 2) {
            if (hash(i + 4000) < 0.45f) continue
            val hx = i * spacing + hash(i + 4100) * spacing * 0.6f - camX * k
            val wx = (hx + camX * k) / dp
            val hy = G - 78f * dp - (26f * sin(wx * 0.011f + 0.4f) + 14f * sin(wx * 0.027f + 2f)) * dp + 4f * dp
            val s = 12f * dp
            fill.color = far(listOf(0xFFF6D6C8.toInt(), 0xFFE9E0F7.toInt(), 0xFFFFF0C8.toInt())[i.mod(3)], 0.35f)
            c.drawRect(hx - s, hy - s * 1.1f, hx + s, hy, fill)
            fill.color = far(0xFFD98C7A.toInt(), 0.35f)
            path.reset(); path.moveTo(hx - s * 1.2f, hy - s * 1.05f); path.lineTo(hx, hy - s * 2f); path.lineTo(hx + s * 1.2f, hy - s * 1.05f); path.close(); c.drawPath(path, fill)
            if (night > 0.3f && hash(i + 4200) < 0.6f) addDot(hx - s * 0.4f + camX, hy - s * 0.55f, 1.8f * dp, 0xFFFFD66E.toInt())
        }
    }

    private fun drawTreeLine() {
        val k = 0.65f
        val col = far(0xFF5FA36B.toInt(), 0.18f)
        val edge = mix(col, 0xFF1E1428.toInt(), 0.3f)
        val spacing = 30f * dp
        val first = floor((camX * k) / spacing).toInt() - 2
        val base = G - 26f * dp
        for (i in first..first + (vw / spacing).toInt() + 4) {
            val x = i * spacing + (hash(i + 6000) - 0.5f) * 14f * dp - camX * k
            val rad = (16f + 14f * hash(i + 6100)) * dp
            val sway = swayAt(x + camX, i) * 0.6f
            val top = base - rad * 0.9f - 10f * dp * hash(i + 6200)
            fill.color = edge; c.drawCircle(x + sway * rad * 0.5f, top, rad + 1.2f * dp, fill)
            fill.color = col; c.drawCircle(x + sway * rad * 0.5f, top, rad, fill)
        }
        fill.color = col; c.drawRect(0f, base - 6f * dp, vw, vh, fill)
    }

    private fun drawBirds(dt: Float) {
        if (minute < 6 * 60 || minute > 19 * 60) return
        birdT -= dt
        if (birdT <= 0f && birdN == 0) {
            birdN = 3 + (hash((t * 10).toInt()) * 3).toInt()
            birdDir = if (hash((t * 7).toInt()) > 0.5f) 1f else -1f
            birdX = if (birdDir > 0) -60f * dp else vw + 60f * dp
            birdY = G * (0.2f + 0.3f * hash((t * 3).toInt()))
            birdT = 40f + 50f * hash((t * 13).toInt())
        }
        if (birdN == 0) return
        birdX += birdDir * vw / 10f * dt
        line.color = mul(0xFF3A3550.toInt(), tint); line.strokeWidth = 1.6f * dp
        for (i in 0 until birdN) {
            val bx = birdX - birdDir * i * 18f * dp - (i % 2) * 6f * dp
            val by = birdY + (i % 3) * 9f * dp + sin(t * 2f + i) * 3f * dp
            val flap = sin(t * 18f + i * 1.7f)
            val s = 6f * dp
            path.reset(); path.moveTo(bx - s, by - flap * s * 0.6f); path.quadTo(bx - s * 0.4f, by - s * 0.5f, bx, by); path.quadTo(bx + s * 0.4f, by - s * 0.5f, bx + s, by - flap * s * 0.6f)
            c.drawPath(path, line)
        }
        if (birdX < -vw * 0.6f || birdX > vw * 1.6f) birdN = 0
    }

    /** The breeze at x: a steady lean, a flutter, and gusts that roll along the street. */
    private fun swayAt(x: Float, seed: Int): Float {
        val flutter = 0.15f * sin(t * 1.5f + seed * 0.7f) + 0.08f * sin(t * 3.7f + x * 0.01f / dp)
        val roll = town.gust * (0.55f + 0.45f * sin(t * 1.1f - x / (160f * dp)))
        return town.wind * 0.45f + flutter + roll
    }

    // ------------------------------------------------------------------
    // The street (world px; canvas already shifted by camX)
    // ------------------------------------------------------------------

    private val INK = 0xFF3A2A33.toInt()
    private fun ink(wd: Float = 2f) { line.color = INK; line.strokeWidth = wd * dp; line.shader = null }

    private fun drawLawn() {
        val l = camX - 10f; val rr = camX + vw + 10f
        for (lot in town.lots) {
            if (lot.x1 < l || lot.x0 > rr) continue
            fill.color = when (lot.place) {
                Place.CASTLE, Place.ICE_RINK -> 0xFFEAF3FA.toInt()
                Place.HOLLOW -> 0xFF9BB58A.toInt()
                else -> 0xFFA8D67E.toInt()
            }
            c.drawRect(lot.x0 - 1f, G - 34f * dp, lot.x1 + 1f, G + 4f * dp, fill)
        }
    }

    private fun pathColor(p: Place): Int = when (p) {
        Place.POND, Place.WOODS, Place.CABIN, Place.OBSERVATORY -> 0xFFE6CFA3.toInt()
        Place.HOLLOW -> 0xFFD3C2DE.toInt()
        Place.BUILD_YARD -> 0xFFDCCFB8.toInt()
        Place.PITCH -> 0xFFA9D98A.toInt()
        Place.COURT -> 0xFFEFAE8E.toInt()
        Place.ICE_RINK -> 0xFFDDF1FB.toInt()
        Place.CASTLE -> 0xFFF2F6FB.toInt()
        Place.GARAGE -> 0xFFCFC8D2.toInt()
        Place.BUNA_HOUSE -> 0xFFF1CDB0.toInt()
        Place.DAYCARE -> 0xFFC4E6D9.toInt()
        Place.SQUARE -> 0xFFEBD8CC.toInt()
        else -> 0xFFF0D9C4.toInt()
    }

    private val blends = HashMap<Int, LinearGradient>()

    private fun drawPath() {
        val top = G; val bot = G + 76f * dp
        val l = camX - 10f; val rr = camX + vw + 10f
        for (lot in town.lots) {
            if (lot.x1 < l || lot.x0 > rr) continue
            fill.color = pathColor(lot.place)
            c.drawRect(lot.x0 - 1f, top, lot.x1 + 1f, bot, fill)
            // a soft hand-over into the next place
            val next = town.lots.getOrNull(lot.place.ordinal + 1)
            if (next != null && pathColor(next.place) != pathColor(lot.place)) {
                val g = blends.getOrPut(lot.place.ordinal) {
                    LinearGradient(lot.x1 - 26f * dp, 0f, lot.x1 + 26f * dp, 0f, pathColor(lot.place), pathColor(next.place), Shader.TileMode.CLAMP)
                }
                fill.shader = g; c.drawRect(lot.x1 - 26f * dp, top, lot.x1 + 26f * dp, bot, fill); fill.shader = null
            }
            pathTexture(lot, top, bot)
        }
        // the kerb: the line everybody stands above
        fill.color = 0x22000000; c.drawRect(l, top, rr, top + 3f * dp, fill)
        fill.color = 0xFFC9A98E.toInt(); c.drawRect(l, bot - 1f, rr, bot + 4f * dp, fill)
        fill.color = 0xFF9FD07C.toInt(); c.drawRect(l, bot + 4f * dp, rr, vh, fill)
        fill.color = 0xFF8CC36C.toInt(); c.drawRect(l, bot + 4f * dp + (vh - bot) * 0.55f, rr, vh, fill)
    }

    private fun pathTexture(lot: Lot, top: Float, bot: Float) {
        val col = pathColor(lot.place)
        line.shader = null
        when (lot.place) {
            Place.COZY_STREET, Place.BAKERY, Place.CAFE, Place.LIBRARY, Place.ARCADE, Place.STUDIO, Place.HQ, Place.SQUARE, Place.BUNA_HOUSE -> {
                line.color = dark(col, 0.12f); line.strokeWidth = 1f * dp
                var y = top + 18f * dp
                var row = 0
                while (y < bot - 4f * dp) { c.drawLine(lot.x0, y, lot.x1, y, line); y += 22f * dp; row++ }
                var x = lot.x0 + 14f * dp
                while (x < lot.x1) {
                    for (k in 0 until 4) {
                        val yy = top + 18f * dp + k * 22f * dp
                        val ox = if (k % 2 == 0) 0f else 15f * dp
                        if (yy + 22f * dp <= bot) c.drawLine(x + ox, yy, x + ox, min(bot, yy + 22f * dp), line)
                    }
                    x += 30f * dp
                }
            }
            Place.PITCH -> {
                fill.color = 0xFF9CD07C.toInt()
                var x = lot.x0; var i = 0
                while (x < lot.x1) { if (i % 2 == 0) c.drawRect(x, top, min(lot.x1, x + 28f * dp), bot, fill); x += 28f * dp; i++ }
                fill.color = 0xEEFFFFFF.toInt(); c.drawRect(lot.x0, bot - 8f * dp, lot.x1, bot - 5f * dp, fill)
            }
            Place.COURT -> {
                line.color = 0xEEFFFFFF.toInt(); line.strokeWidth = 2.5f * dp
                c.drawLine(lot.x0 + 12f * dp, bot - 8f * dp, lot.x1 - 12f * dp, bot - 8f * dp, line)
                r.set(lot.x0 + lot.w * 0.25f, top + 8f * dp, lot.x0 + lot.w * 0.65f, bot + 20f * dp); c.drawArc(r, 180f, 180f, false, line)
            }
            Place.ICE_RINK -> {
                line.color = 0x99FFFFFF.toInt(); line.strokeWidth = 1.4f * dp
                for (i in 0 until 7) {
                    val x = lot.x0 + hash(i + 70) * lot.w; val y = top + 10f * dp + hash(i + 80) * (bot - top - 20f * dp)
                    c.drawLine(x, y, x + 26f * dp, y - 3f * dp, line)
                }
            }
            else -> {
                fill.color = dark(col, 0.18f)
                for (i in 0 until (lot.w / (26f * dp)).toInt()) {
                    val x = lot.x0 + hash(lot.place.ordinal * 97 + i) * lot.w
                    val y = top + 6f * dp + hash(lot.place.ordinal * 89 + i) * (bot - top - 12f * dp)
                    r.set(x - 2.4f * dp, y - 1.4f * dp, x + 2.4f * dp, y + 1.4f * dp); c.drawOval(r, fill)
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Building kit
    // ------------------------------------------------------------------

    private fun box(l: Float, t: Float, rr: Float, b: Float, color: Int, rad: Float = 3f * dp, w: Float = 2f) {
        r.set(l, t, rr, b); fill.color = color; c.drawRoundRect(r, rad, rad, fill); ink(w); c.drawRoundRect(r, rad, rad, line)
    }

    /** A gable roof from l to rr sitting on [base], [h] tall, with a little overhang and a few tile rows. */
    private fun gable(l: Float, rr: Float, base: Float, h: Float, color: Int, rows: Int = 2) {
        val o = 8f * dp
        path.reset(); path.moveTo(l - o, base); path.lineTo((l + rr) / 2f, base - h); path.lineTo(rr + o, base); path.close()
        fill.color = color; c.drawPath(path, fill)
        if (rows > 0) {
            c.save(); c.clipPath(path)
            line.color = dark(color, 0.22f); line.strokeWidth = 1.4f * dp
            for (i in 1..rows) { val y = base - h * i / (rows + 1f); c.drawLine(l - o, y, rr + o, y, line) }
            c.restore()
        }
        ink(); c.drawPath(path, line)
    }

    private fun window(cx: Float, cy: Float, w: Float, h: Float, lit: Boolean, arch: Boolean = false, frame: Int = 0xFFFFFFFF.toInt()) {
        val l = cx - w / 2f; val t = cy - h / 2f
        r.set(l, t, l + w, t + h)
        fill.color = frame
        val rad = if (arch) w / 2f else 2.5f * dp
        c.drawRoundRect(r, rad, rad, fill)
        r.inset(2.2f * dp, 2.2f * dp)
        fill.color = if (lit && night > 0.1f) 0xFFFFE7A6.toInt() else if (night > 0.5f) 0xFF5D6E99.toInt() else 0xFFBFE4F2.toInt()
        c.drawRoundRect(r, rad * 0.8f, rad * 0.8f, fill)
        if (!(lit && night > 0.1f)) {
            line.color = 0x88FFFFFF.toInt(); line.strokeWidth = 2f * dp
            c.drawLine(r.left + r.width() * 0.25f, r.bottom - r.height() * 0.25f, r.left + r.width() * 0.6f, r.top + r.height() * 0.2f, line)
        } else if (nWins < wins.size / 4) {
            wins[nWins * 4] = r.left; wins[nWins * 4 + 1] = r.top; wins[nWins * 4 + 2] = r.right; wins[nWins * 4 + 3] = r.bottom; nWins++
        }
        line.color = dark(frame, 0.25f); line.strokeWidth = 1.2f * dp
        c.drawLine(cx, r.top, cx, r.bottom, line); c.drawLine(r.left, cy, r.right, cy, line)
        ink(1.6f); r.set(l, t, l + w, t + h); c.drawRoundRect(r, rad, rad, line)
    }

    private fun door(cx: Float, base: Float, w: Float, h: Float, color: Int, round: Boolean = false) {
        r.set(cx - w / 2f, base - h, cx + w / 2f, base)
        fill.color = color
        val rad = if (round) w / 2f else 3f * dp
        c.drawRoundRect(r, rad, rad, fill)
        path.reset(); r.set(cx - w / 2f, base - h, cx + w / 2f, base); c.drawRoundRect(r, rad, rad, fill)
        fill.color = 0xFFFFD36B.toInt(); c.drawCircle(cx + w * 0.28f, base - h * 0.45f, 1.8f * dp, fill)
        ink(); c.drawRoundRect(r, rad, rad, line)
        // a doormat
        fill.color = dark(color, 0.3f); r.set(cx - w * 0.6f, base - 1.5f * dp, cx + w * 0.6f, base + 2.5f * dp); c.drawRoundRect(r, 2f * dp, 2f * dp, fill)
    }

    private fun sign(cx: Float, cy: Float, label: String, bg: Int, fg: Int = INK, size: Float = 11f) {
        text.textSize = size * dp
        val tw = text.measureText(label)
        r.set(cx - tw / 2f - 8f * dp, cy - size * 0.95f * dp, cx + tw / 2f + 8f * dp, cy + size * 0.55f * dp)
        fill.color = bg; c.drawRoundRect(r, 5f * dp, 5f * dp, fill)
        ink(1.6f); c.drawRoundRect(r, 5f * dp, 5f * dp, line)
        text.color = fg; c.drawText(label, cx, cy + size * 0.12f * dp, text)
    }

    /** A striped, scalloped awning whose hem flutters in the breeze. */
    private fun awning(l: Float, rr: Float, y: Float, h: Float, c1: Int, c2: Int) {
        val n = max(3, ((rr - l) / (16f * dp)).toInt())
        val sw = (rr - l) / n
        val flap = swayAt(l, 3)
        for (i in 0 until n) {
            val x = l + i * sw
            val wob = sin(t * 7f + i * 0.9f) * 1.2f * dp * (0.4f + flap)
            path.reset(); path.moveTo(x, y); path.lineTo(x + sw, y); path.lineTo(x + sw, y + h + wob)
            path.quadTo(x + sw / 2f, y + h + sw * 0.55f + wob, x, y + h + wob); path.close()
            fill.color = if (i % 2 == 0) c1 else c2; c.drawPath(path, fill)
            ink(1.6f); c.drawPath(path, line)
        }
        fill.color = dark(c1, 0.25f); c.drawRect(l - 3f * dp, y - 3f * dp, rr + 3f * dp, y + 2f * dp, fill)
    }

    private fun chimney(x: Float, top: Float, w: Float, h: Float, color: Int, seed: Int, smoke: Boolean = true) {
        box(x - w / 2f, top, x + w / 2f, top + h, color, 1.5f * dp)
        box(x - w / 2f - 2f * dp, top - 4f * dp, x + w / 2f + 2f * dp, top + 2f * dp, dark(color, 0.15f), 1.5f * dp)
        if (smoke) smoke(x, top - 6f * dp, seed)
    }

    private fun smoke(x: Float, y: Float, seed: Int, n: Int = 5, life: Float = 3.5f) {
        val col = mix(0xFFFFFFFF.toInt(), mid, 0.25f)
        for (i in 0 until n) {
            val age = ((t + seed * 0.37f + i * life / n) % life)
            val k = age / life
            val px = x + age * town.wind * 10f * dp + sin(age * 2f + i) * 2.5f * dp
            val py = y - age * 14f * dp
            val rad = (3f + k * 9f) * dp
            fill.color = alpha(col, 0.65f * (1f - k)); c.drawCircle(px, py, rad, fill)
        }
    }

    /** A round tree: a trunk that bends from the root and a canopy that leans and lags with the wind. */
    private fun tree(x: Float, base: Float, h: Float, rad: Float, leaf: Int, seed: Int, trunk: Int = 0xFF9C6B4E.toInt()) {
        val sw = swayAt(x, seed)
        val lean = sw * 0.09f
        val topX = x + lean * h; val topY = base - h
        path.reset(); path.moveTo(x - 4f * dp, base); path.quadTo(x - 3f * dp + lean * h * 0.35f, base - h * 0.5f, topX - 2.5f * dp, topY)
        path.lineTo(topX + 2.5f * dp, topY); path.quadTo(x + 3f * dp + lean * h * 0.35f, base - h * 0.5f, x + 4f * dp, base); path.close()
        fill.color = trunk; c.drawPath(path, fill); ink(1.6f); c.drawPath(path, line)
        // canopy: blobs that lag one behind the other
        val lag = sin(t * 2.6f + seed) * 1.6f * dp * (0.4f + sw)
        val cx = topX; val cy = topY - rad * 0.35f
        fill.color = INK
        c.drawCircle(cx - rad * 0.55f, cy + rad * 0.15f, rad * 0.62f + 2f * dp, fill)
        c.drawCircle(cx + rad * 0.5f + lag, cy + rad * 0.1f, rad * 0.66f + 2f * dp, fill)
        c.drawCircle(cx + lag * 0.5f, cy - rad * 0.35f, rad * 0.72f + 2f * dp, fill)
        fill.color = leaf
        c.drawCircle(cx - rad * 0.55f, cy + rad * 0.15f, rad * 0.62f, fill)
        c.drawCircle(cx + rad * 0.5f + lag, cy + rad * 0.1f, rad * 0.66f, fill)
        c.drawCircle(cx + lag * 0.5f, cy - rad * 0.35f, rad * 0.72f, fill)
        // shade low-left, light high-right
        fill.color = dark(leaf, 0.14f); c.drawCircle(cx - rad * 0.6f, cy + rad * 0.3f, rad * 0.4f, fill)
        fill.color = mix(leaf, 0xFFFFFFFF.toInt(), 0.3f); c.drawCircle(cx + rad * 0.15f + lag * 0.5f, cy - rad * 0.6f, rad * 0.22f, fill)
        if (town.gust > 0.35f && leaves.size < 40 && hash((t * 60).toInt() + seed) < 0.02f) {
            leaves.add(Leaf(cx + rad * 0.8f, cy, (70f + 80f * hash(seed + (t * 10).toInt())) * dp * town.wind, -10f * dp, 0f, 6f, 0f, 3f, leaf))
        }
    }

    private fun pine(x: Float, base: Float, h: Float, leaf: Int, seed: Int, snow: Boolean = false) {
        val sw = swayAt(x, seed) * 0.05f
        box(x - 3f * dp, base - h * 0.22f, x + 3f * dp, base, 0xFF8A5D43.toInt(), 1f * dp, 1.4f)
        for (i in 0 until 3) {
            val yb = base - h * (0.18f + i * 0.24f)
            val wdt = h * (0.36f - i * 0.08f)
            val tip = yb - h * 0.36f
            val off = sw * (base - tip)
            path.reset(); path.moveTo(x - wdt, yb); path.quadTo(x + off * 0.5f, yb - h * 0.08f, x + wdt, yb); path.lineTo(x + off, tip); path.close()
            fill.color = leaf; c.drawPath(path, fill); ink(1.6f); c.drawPath(path, line)
            if (snow) {
                fill.color = 0xFFFFFFFF.toInt()
                path.reset(); path.moveTo(x + off - wdt * 0.35f, tip + h * 0.12f); path.lineTo(x + off, tip); path.lineTo(x + off + wdt * 0.35f, tip + h * 0.12f); path.close(); c.drawPath(path, fill)
            }
        }
    }

    private fun bush(x: Float, base: Float, rad: Float, color: Int) {
        fill.color = INK
        c.drawCircle(x - rad * 0.6f, base - rad * 0.5f, rad * 0.6f + 1.6f * dp, fill); c.drawCircle(x + rad * 0.5f, base - rad * 0.5f, rad * 0.65f + 1.6f * dp, fill); c.drawCircle(x, base - rad * 0.85f, rad * 0.7f + 1.6f * dp, fill)
        fill.color = color
        c.drawCircle(x - rad * 0.6f, base - rad * 0.5f, rad * 0.6f, fill); c.drawCircle(x + rad * 0.5f, base - rad * 0.5f, rad * 0.65f, fill); c.drawCircle(x, base - rad * 0.85f, rad * 0.7f, fill)
        fill.color = color; c.drawRect(x - rad * 1.1f, base - rad * 0.5f, x + rad * 1.1f, base, fill)
    }

    private fun flowers(x0: Float, x1: Float, base: Float, seed: Int) {
        val cols = intArrayOf(0xFFFF8FA8.toInt(), 0xFFFFD36B.toInt(), 0xFFB79CFF.toInt(), 0xFFFFFFFF.toInt())
        var x = x0; var i = 0
        while (x < x1) {
            val sw = swayAt(x, seed + i) * 2f * dp
            line.color = 0xFF5E9E52.toInt(); line.strokeWidth = 1.4f * dp
            val h = (8f + 6f * hash(seed + i)) * dp
            c.drawLine(x, base, x + sw, base - h, line)
            fill.color = cols[(hash(seed * 3 + i) * cols.size).toInt().coerceAtMost(cols.size - 1)]
            c.drawCircle(x + sw, base - h, 2.6f * dp, fill)
            fill.color = 0xFFFFE38A.toInt(); c.drawCircle(x + sw, base - h, 1f * dp, fill)
            x += (7f + 5f * hash(seed + i * 5)) * dp; i++
        }
    }

    private fun fence(x0: Float, x1: Float, base: Float, color: Int = 0xFFFFFFFF.toInt(), h: Float = 18f * dp) {
        fill.color = color
        c.drawRect(x0, base - h * 0.7f, x1, base - h * 0.55f, fill); c.drawRect(x0, base - h * 0.35f, x1, base - h * 0.2f, fill)
        var x = x0
        while (x <= x1) {
            path.reset(); path.moveTo(x - 3f * dp, base); path.lineTo(x - 3f * dp, base - h + 3f * dp); path.lineTo(x, base - h); path.lineTo(x + 3f * dp, base - h + 3f * dp); path.lineTo(x + 3f * dp, base); path.close()
            fill.color = color; c.drawPath(path, fill); ink(1.3f); c.drawPath(path, line)
            x += 11f * dp
        }
    }

    private fun lamp(x: Float, base: Float, h: Float = 74f * dp) {
        box(x - 2.2f * dp, base - h, x + 2.2f * dp, base, 0xFF4A4060.toInt(), 1f * dp, 1.4f)
        box(x - 5f * dp, base - 6f * dp, x + 5f * dp, base, 0xFF4A4060.toInt(), 1.5f * dp, 1.4f)
        val gy = base - h - 6f * dp
        fill.color = if (lampsOn) 0xFFFFF0B8.toInt() else 0xFFF4F1EA.toInt()
        c.drawCircle(x, gy, 6.5f * dp, fill); ink(1.6f); c.drawCircle(x, gy, 6.5f * dp, line)
        box(x - 5f * dp, gy - 9f * dp, x + 5f * dp, gy - 5f * dp, 0xFF4A4060.toInt(), 1.5f * dp, 1.4f)
        if (lampsOn && nLamps < lamps.size / 2) { lamps[nLamps * 2] = x; lamps[nLamps * 2 + 1] = gy; nLamps++ }
    }

    private fun bench(x: Float, base: Float, color: Int = 0xFFC98B5E.toInt()) {
        box(x - 22f * dp, base - 13f * dp, x + 22f * dp, base - 9f * dp, color, 1.5f * dp, 1.5f)
        box(x - 22f * dp, base - 24f * dp, x + 22f * dp, base - 19f * dp, color, 1.5f * dp, 1.5f)
        box(x - 18f * dp, base - 9f * dp, x - 15f * dp, base, 0xFF4A4060.toInt(), 1f * dp, 1.2f)
        box(x + 15f * dp, base - 9f * dp, x + 18f * dp, base, 0xFF4A4060.toInt(), 1f * dp, 1.2f)
    }

    /** A flag waving from the top of a pole: the wave runs from the pole to the tip. */
    private fun flag(x: Float, top: Float, len: Float, color: Int, pole: Float = 0f) {
        if (pole > 0f) { line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2f * dp; c.drawLine(x, top, x, top + pole, line) }
        val k = 1f + town.gust * 0.6f
        val hgt = len * 0.6f
        path.reset(); path.moveTo(x, top)
        for (i in 1..8) { val u = i / 8f; path.lineTo(x + len * u, top + sin(2f * PI.toFloat() * (t * k / 0.7f) - u * 2f * PI.toFloat()) * 3f * dp * u * k) }
        for (i in 8 downTo 0) { val u = i / 8f; path.lineTo(x + len * u, top + hgt + sin(2f * PI.toFloat() * (t * k / 0.7f) - u * 2f * PI.toFloat()) * 3f * dp * u * k) }
        path.close()
        fill.color = color; c.drawPath(path, fill); ink(1.4f); c.drawPath(path, line)
    }

    private fun bunting(x0: Float, y0: Float, x1: Float, y1: Float, seed: Int) {
        val sag = 16f * dp
        line.color = 0xFF6E6680.toInt(); line.strokeWidth = 1.2f * dp
        path.reset(); path.moveTo(x0, y0); path.quadTo((x0 + x1) / 2f, (y0 + y1) / 2f + sag * 2f, x1, y1); c.drawPath(path, line)
        val cols = intArrayOf(0xFFFF8FA8.toInt(), 0xFFFFD36B.toInt(), 0xFF7FD6C2.toInt(), 0xFFB79CFF.toInt())
        val n = max(3, (abs(x1 - x0) / (16f * dp)).toInt())
        for (i in 1 until n) {
            val u = i / n.toFloat()
            val bx = x0 + (x1 - x0) * u
            val by = (1 - u) * (1 - u) * y0 + 2 * (1 - u) * u * ((y0 + y1) / 2f + sag * 2f) + u * u * y1
            val sw = sin(t * 5f + i + seed) * 2.5f * dp * (0.5f + town.wind)
            path.reset(); path.moveTo(bx - 5f * dp, by); path.lineTo(bx + 5f * dp, by); path.lineTo(bx + sw, by + 11f * dp); path.close()
            fill.color = cols[i % cols.size]; c.drawPath(path, fill)
        }
    }

    // ------------------------------------------------------------------
    // The places
    // ------------------------------------------------------------------

    private fun winShare(lot: Lot, home: Boolean): Float {
        if (night < 0.15f) return 0f
        val mn = minute
        var s = when {
            mn >= 19 * 60 && mn < 22 * 60 -> 0.45f
            mn >= 22 * 60 && mn < 23 * 60 + 30 -> 0.3f
            mn >= 23 * 60 + 30 || mn < 60 -> 0.2f
            mn < 5 * 60 -> 0.08f
            mn < 7 * 60 + 30 -> 0.25f
            else -> 0.35f
        }
        if (home) { if (lot.awakeIn > 0) s = max(s, 0.8f) else if (lot.asleepIn > 0) s = min(s, 0.06f) }
        else if (busy[lot.place.ordinal] > 0) s = max(s, 0.85f)
        return s * ((night - 0.15f) / 0.5f).coerceIn(0f, 1f)
    }

    private fun lit(lot: Lot, i: Int, home: Boolean) = hash(lot.place.ordinal * 131 + i) < winShare(lot, home)

    private fun drawPlace(lot: Lot) {
        val x0 = lot.x0; val W = lot.w; val b = G + 2f * dp
        fun u(k: Float) = x0 + W * k
        when (lot.place) {
            Place.POND -> {
                // a willow, the pond with lilies and reeds, a little jetty, and the boathouse
                willow(u(0.1f), b, 120f * dp)
                val pl = u(0.2f); val pr = u(0.64f)
                r.set(pl, b - 26f * dp, pr, b + 8f * dp); fill.color = 0xFF7CC6E0.toInt(); c.drawOval(r, fill)
                r.set(pl + 8f * dp, b - 22f * dp, pr - 8f * dp, b + 2f * dp); fill.color = 0xFF96D6EA.toInt(); c.drawOval(r, fill)
                ink(); r.set(pl, b - 26f * dp, pr, b + 8f * dp); c.drawOval(r, line)
                // ripples
                for (i in 0 until 2) {
                    val age = (t + i * 1.25f) % 2.5f
                    val rx = u(0.36f + 0.12f * i)
                    line.color = alpha(0xFFFFFFFF.toInt(), 0.7f * (1f - age / 2.5f)); line.strokeWidth = 1.4f * dp
                    r.set(rx - age * 12f * dp, b - 12f * dp - age * 2f * dp, rx + age * 12f * dp, b - 12f * dp + age * 2f * dp); c.drawOval(r, line)
                }
                for (i in 0 until 4) {
                    val lx = u(0.25f + i * 0.1f) + sin(t * 0.6f + i) * 2f * dp
                    val ly = b - 8f * dp - (i % 2) * 7f * dp
                    fill.color = 0xFF6DBB6A.toInt(); r.set(lx - 9f * dp, ly - 3.5f * dp, lx + 9f * dp, ly + 3.5f * dp); c.drawOval(r, fill)
                    fill.color = 0xFF96D6EA.toInt(); path.reset(); path.moveTo(lx, ly); path.lineTo(lx + 9f * dp, ly - 2f * dp); path.lineTo(lx + 9f * dp, ly + 2f * dp); path.close(); c.drawPath(path, fill)
                    if (i == 1) { fill.color = 0xFFFF9DB8.toInt(); c.drawCircle(lx - 2f * dp, ly - 4f * dp, 4f * dp, fill); fill.color = 0xFFFFE38A.toInt(); c.drawCircle(lx - 2f * dp, ly - 4f * dp, 1.5f * dp, fill) }
                }
                reeds(pl + 4f * dp, b - 2f * dp, 5, 11)
                reeds(pr - 30f * dp, b - 2f * dp, 4, 12)
                // jetty
                box(u(0.55f), b - 16f * dp, u(0.68f), b - 11f * dp, 0xFFC98B5E.toInt(), 1.5f * dp)
                for (k in 0 until 3) box(u(0.56f + k * 0.05f), b - 11f * dp, u(0.56f + k * 0.05f) + 4f * dp, b + 2f * dp, 0xFF9C6B4E.toInt(), 1f * dp, 1.2f)
                // boathouse
                val hx = u(0.78f)
                box(hx - 34f * dp, b - 70f * dp, hx + 34f * dp, b, 0xFFF4D9B5.toInt())
                gable(hx - 34f * dp, hx + 34f * dp, b - 70f * dp, 36f * dp, 0xFF7FB7A8.toInt())
                window(hx - 20f * dp, b - 46f * dp, 16f * dp, 16f * dp, lit(lot, 0, true))
                door(hx, b, 22f * dp, 36f * dp, 0xFF7C9CC9.toInt(), round = true)
                flowers(hx + 14f * dp, hx + 34f * dp, b, 3)
                tree(u(0.95f), b, 66f * dp, 26f * dp, 0xFF86C46B.toInt(), 5)
            }
            Place.WOODS -> {
                pine(u(0.06f), b, 120f * dp, 0xFF4E9A6A.toInt(), 1)
                tree(u(0.16f), b, 80f * dp, 30f * dp, 0xFF6AB06F.toInt(), 2)
                // the big trunk house
                val hx = u(0.3f)
                fill.color = 0xFF9C6B4E.toInt()
                path.reset(); path.moveTo(hx - 44f * dp, b); path.quadTo(hx - 34f * dp, b - 40f * dp, hx - 32f * dp, b - 120f * dp)
                path.lineTo(hx + 32f * dp, b - 120f * dp); path.quadTo(hx + 34f * dp, b - 40f * dp, hx + 44f * dp, b); path.close()
                c.drawPath(path, fill); ink(); c.drawPath(path, line)
                line.color = dark(0xFF9C6B4E.toInt(), 0.2f); line.strokeWidth = 1.4f * dp
                for (k in 0 until 4) c.drawLine(hx - 20f * dp + k * 13f * dp, b - 12f * dp, hx - 22f * dp + k * 13f * dp, b - 100f * dp, line)
                val sw = swayAt(hx, 9) * 4f * dp
                fill.color = INK; c.drawCircle(hx + sw, b - 140f * dp, 60f * dp, fill)
                fill.color = 0xFF5FAE6A.toInt(); c.drawCircle(hx + sw, b - 140f * dp, 58f * dp, fill)
                fill.color = 0xFF4E9A5C.toInt(); c.drawCircle(hx - 30f * dp + sw, b - 120f * dp, 24f * dp, fill)
                fill.color = 0xFF8FD08A.toInt(); c.drawCircle(hx + 18f * dp + sw, b - 168f * dp, 16f * dp, fill)
                window(hx, b - 78f * dp, 18f * dp, 18f * dp, lit(lot, 0, true), arch = true, frame = 0xFFE9C7A0.toInt())
                door(hx, b, 24f * dp, 38f * dp, 0xFF6FA36B.toInt(), round = true)
                chimney(hx + 24f * dp, b - 110f * dp, 7f * dp, 16f * dp, 0xFF8A8597.toInt(), 4)
                mushrooms(u(0.47f), b)
                pine(u(0.55f), b, 100f * dp, 0xFF3F8E5E.toInt(), 3)
                // a burrow under a grassy mound
                val mx = u(0.72f)
                r.set(mx - 50f * dp, b - 52f * dp, mx + 50f * dp, b + 40f * dp); fill.color = 0xFF8FCB6E.toInt(); c.drawArc(r, 180f, 180f, true, fill)
                ink(); c.drawArc(r, 180f, 180f, false, line)
                door(mx, b, 26f * dp, 30f * dp, 0xFFE58F6B.toInt(), round = true)
                window(mx + 28f * dp, b - 22f * dp, 13f * dp, 13f * dp, lit(lot, 1, true), arch = true)
                flowers(mx - 46f * dp, mx - 18f * dp, b, 8)
                pine(u(0.9f), b, 130f * dp, 0xFF4E9A6A.toInt(), 6)
            }
            Place.CABIN -> {
                pine(u(0.08f), b, 110f * dp, 0xFF3F8E5E.toInt(), 2)
                // firewood
                for (k in 0 until 6) { val lx = u(0.2f) + (k % 3) * 11f * dp + (k / 3) * 5f * dp; val ly = b - 6f * dp - (k / 3) * 10f * dp; fill.color = 0xFFB07A55.toInt(); c.drawCircle(lx, ly, 5.5f * dp, fill); ink(1.3f); c.drawCircle(lx, ly, 5.5f * dp, line); fill.color = 0xFFE9C7A0.toInt(); c.drawCircle(lx, ly, 2.5f * dp, fill) }
                val hx = u(0.55f)
                box(hx - 70f * dp, b - 80f * dp, hx + 70f * dp, b, 0xFFB98256.toInt())
                line.color = dark(0xFFB98256.toInt(), 0.25f); line.strokeWidth = 1.4f * dp
                for (k in 1 until 7) c.drawLine(hx - 70f * dp, b - k * 11.5f * dp, hx + 70f * dp, b - k * 11.5f * dp, line)
                for (k in 1 until 7) { fill.color = 0xFFD4A27A.toInt(); c.drawCircle(hx - 70f * dp, b - k * 11.5f * dp + 5f * dp, 4.5f * dp, fill); c.drawCircle(hx + 70f * dp, b - k * 11.5f * dp + 5f * dp, 4.5f * dp, fill) }
                chimney(hx + 40f * dp, b - 128f * dp, 14f * dp, 40f * dp, 0xFFA89F9A.toInt(), 1)
                gable(hx - 70f * dp, hx + 70f * dp, b - 80f * dp, 52f * dp, 0xFFC0504D.toInt(), 3)
                window(hx - 40f * dp, b - 44f * dp, 22f * dp, 22f * dp, lit(lot, 0, true))
                window(hx + 40f * dp, b - 44f * dp, 22f * dp, 22f * dp, lit(lot, 1, true))
                door(hx, b, 26f * dp, 44f * dp, 0xFF7A4E36.toInt())
                lamp(u(0.9f), b)
            }
            Place.COZY_STREET -> {
                val walls = intArrayOf(0xFFF7C6CF.toInt(), 0xFFCFEFD9.toInt(), 0xFFDCCEF2.toInt())
                val roofs = intArrayOf(0xFFD9775F.toInt(), 0xFF6C8DC2.toInt(), 0xFF4FA89A.toInt())
                val doors = intArrayOf(0xFF4FA89A.toInt(), 0xFFE58F6B.toInt(), 0xFFF2C14E.toInt())
                for (k in 0 until 3) {
                    val hx = lot.doors[k]
                    val hw = 52f * dp; val hh = (84f + 14f * (k % 2)) * dp
                    if (k == 1) chimney(hx + 26f * dp, b - hh - 50f * dp, 11f * dp, 30f * dp, 0xFFC97C6B.toInt(), 7)
                    box(hx - hw, b - hh, hx + hw, b, walls[k])
                    gable(hx - hw, hx + hw, b - hh, 46f * dp + k * 4f * dp, roofs[k], 2)
                    window(hx - 28f * dp, b - hh + 30f * dp, 20f * dp, 22f * dp, lit(lot, k * 3, true))
                    window(hx + 28f * dp, b - hh + 30f * dp, 20f * dp, 22f * dp, lit(lot, k * 3 + 1, true))
                    // flower box
                    box(hx - 40f * dp, b - hh + 42f * dp, hx - 16f * dp, b - hh + 47f * dp, 0xFFC98B5E.toInt(), 1f * dp, 1.2f)
                    flowers(hx - 38f * dp, hx - 18f * dp, b - hh + 42f * dp, k * 11)
                    door(hx, b, 24f * dp, 40f * dp, doors[k])
                    if (k < 2) { fence(hx + hw + 6f * dp, lot.doors[k + 1] - hw - 6f * dp, b); lamp((hx + lot.doors[k + 1]) / 2f, b) }
                }
                // a mailbox
                box(u(0.31f) - 6f * dp, b - 30f * dp, u(0.31f) + 6f * dp, b - 20f * dp, 0xFFE05A5A.toInt(), 3f * dp, 1.4f)
                box(u(0.31f) - 1.5f * dp, b - 20f * dp, u(0.31f) + 1.5f * dp, b, 0xFF6E6680.toInt(), 1f * dp, 1.2f)
            }
            Place.BAKERY -> {
                val hx = lot.doors[0]
                chimney(hx + 46f * dp, b - 150f * dp, 13f * dp, 30f * dp, 0xFFC97C6B.toInt(), 2)
                box(hx - 92f * dp, b - 124f * dp, hx + 92f * dp, b, 0xFFFFF1DC.toInt())
                // a scalloped roof edge
                box(hx - 98f * dp, b - 132f * dp, hx + 98f * dp, b - 118f * dp, 0xFFE9849B.toInt(), 4f * dp)
                window(hx - 40f * dp, b - 98f * dp, 22f * dp, 22f * dp, lit(lot, 0, false), arch = true)
                window(hx + 40f * dp, b - 98f * dp, 22f * dp, 22f * dp, lit(lot, 1, false), arch = true)
                sign(hx, b - 66f * dp, "Bakery", 0xFFFFE2EA.toInt(), INK, 13f)
                awning(hx - 88f * dp, hx + 88f * dp, b - 56f * dp, 12f * dp, 0xFFE9849B.toInt(), 0xFFFFFFFF.toInt())
                // display windows with bread
                for (s in intArrayOf(-1, 1)) {
                    val wx = hx + s * 54f * dp
                    box(wx - 28f * dp, b - 38f * dp, wx + 28f * dp, b - 6f * dp, if (lit(lot, 2, false)) 0xFFFFE7A6.toInt() else 0xFFFFF7EC.toInt())
                    fill.color = 0xFFD9A25E.toInt(); r.set(wx - 20f * dp, b - 18f * dp, wx - 4f * dp, b - 10f * dp); c.drawOval(r, fill)
                    r.set(wx + 2f * dp, b - 20f * dp, wx + 20f * dp, b - 10f * dp); c.drawOval(r, fill)
                    fill.color = 0xFFF0C27B.toInt(); r.set(wx - 10f * dp, b - 30f * dp, wx + 10f * dp, b - 21f * dp); c.drawArc(r, 180f, 180f, true, fill)
                }
                door(hx, b, 26f * dp, 42f * dp, 0xFFE9849B.toInt())
            }
            Place.CAFE -> {
                val hx = lot.doors[0] + 12f * dp
                box(hx - 84f * dp, b - 118f * dp, hx + 84f * dp, b, 0xFFBFE8DC.toInt())
                box(hx - 90f * dp, b - 126f * dp, hx + 90f * dp, b - 114f * dp, 0xFF4FA89A.toInt(), 2f * dp)
                window(hx - 36f * dp, b - 92f * dp, 24f * dp, 24f * dp, lit(lot, 0, false))
                window(hx + 36f * dp, b - 92f * dp, 24f * dp, 24f * dp, lit(lot, 1, false))
                sign(hx, b - 62f * dp, "Boba Café", 0xFFFFFFFF.toInt(), INK, 12f)
                awning(hx - 80f * dp, hx + 80f * dp, b - 52f * dp, 12f * dp, 0xFF4FA89A.toInt(), 0xFFFFFFFF.toInt())
                window(hx - 52f * dp, b - 22f * dp, 30f * dp, 24f * dp, lit(lot, 2, false))
                window(hx + 52f * dp, b - 22f * dp, 30f * dp, 24f * dp, lit(lot, 3, false))
                door(lot.doors[0], b, 24f * dp, 40f * dp, 0xFFFFFFFF.toInt())
                // a table and umbrella out front
                val ux = u(0.08f)
                val sw = swayAt(ux, 4) * 3f
                c.save(); c.rotate(sw, ux, b - 6f * dp)
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2f * dp; c.drawLine(ux, b - 6f * dp, ux, b - 66f * dp, line)
                path.reset(); path.moveTo(ux - 30f * dp, b - 56f * dp); path.quadTo(ux, b - 82f * dp, ux + 30f * dp, b - 56f * dp); path.close()
                fill.color = 0xFFFFB27D.toInt(); c.drawPath(path, fill); ink(1.6f); c.drawPath(path, line)
                c.restore()
                box(ux - 14f * dp, b - 22f * dp, ux + 14f * dp, b - 18f * dp, 0xFFFFFFFF.toInt(), 1.5f * dp, 1.4f)
                box(ux - 2f * dp, b - 18f * dp, ux + 2f * dp, b, 0xFF6E6680.toInt(), 1f * dp, 1.2f)
                // boba on the table
                box(ux - 4f * dp, b - 31f * dp, ux + 4f * dp, b - 22f * dp, 0xFFF3D9B8.toInt(), 2f * dp, 1.2f)
            }
            Place.SQUARE -> {
                // a clock tower that keeps the town's real time
                val hx = lot.doors[0]
                tree(u(0.1f), b, 70f * dp, 28f * dp, 0xFF7CC06A.toInt(), 12)
                box(hx - 34f * dp, b - 168f * dp, hx + 34f * dp, b, 0xFFF3E3C8.toInt())
                box(hx - 40f * dp, b - 176f * dp, hx + 40f * dp, b - 164f * dp, 0xFFE2CBA8.toInt())
                // belfry and spire
                box(hx - 26f * dp, b - 214f * dp, hx + 26f * dp, b - 176f * dp, 0xFFF3E3C8.toInt())
                r.set(hx - 14f * dp, b - 208f * dp, hx + 14f * dp, b - 180f * dp); fill.color = 0xFF5E557A.toInt(); c.drawRoundRect(r, 14f * dp, 14f * dp, fill)
                val bell = sin(t * 1.3f) * 6f
                c.save(); c.rotate(bell, hx, b - 204f * dp)
                fill.color = 0xFFF2C14E.toInt(); path.reset(); path.moveTo(hx - 9f * dp, b - 186f * dp); path.quadTo(hx - 8f * dp, b - 204f * dp, hx, b - 204f * dp); path.quadTo(hx + 8f * dp, b - 204f * dp, hx + 9f * dp, b - 186f * dp); path.close(); c.drawPath(path, fill)
                ink(1.4f); c.drawPath(path, line); c.restore()
                path.reset(); path.moveTo(hx - 34f * dp, b - 214f * dp); path.lineTo(hx, b - 262f * dp); path.lineTo(hx + 34f * dp, b - 214f * dp); path.close()
                fill.color = 0xFF4FA89A.toInt(); c.drawPath(path, fill); ink(); c.drawPath(path, line)
                flag(hx, b - 278f * dp, 22f * dp, 0xFFFF8FA8.toInt(), pole = 18f * dp)
                clockFace(hx, b - 128f * dp, 24f * dp)
                window(hx, b - 78f * dp, 16f * dp, 22f * dp, lit(lot, 0, false), arch = true)
                door(hx, b, 30f * dp, 46f * dp, 0xFF7A4E36.toInt(), round = true)
                bunting(u(0.06f), b - 96f * dp, hx - 34f * dp, b - 150f * dp, 1)
                bunting(hx + 34f * dp, b - 150f * dp, u(0.94f), b - 96f * dp, 2)
                lamp(u(0.06f), b, 90f * dp); lamp(u(0.94f), b, 90f * dp)
                fountain(u(0.27f), b)
                bench(u(0.74f), b)
                tree(u(0.86f), b, 66f * dp, 24f * dp, 0xFF8FCB6E.toInt(), 13)
            }
            Place.BUNA_HOUSE -> {
                // a round house with a straw cone roof; buna is served outside on little stools
                val hx = lot.doors[0]
                bush(u(0.12f), b, 20f * dp, 0xFF5FA36B.toInt())
                fill.color = 0xFFD94A4A.toInt(); for (k in 0 until 6) c.drawCircle(u(0.12f) - 12f * dp + hash(k + 300) * 24f * dp, b - 10f * dp - hash(k + 310) * 22f * dp, 2.2f * dp, fill)
                box(hx - 66f * dp, b - 78f * dp, hx + 66f * dp, b, 0xFFE8A87C.toInt(), 10f * dp)
                // a painted band of little triangles
                val cols = intArrayOf(0xFF4FA36B.toInt(), 0xFFF2C14E.toInt(), 0xFFD9584A.toInt())
                var tx = hx - 60f * dp; var k = 0
                while (tx < hx + 56f * dp) { fill.color = cols[k % 3]; path.reset(); path.moveTo(tx, b - 46f * dp); path.lineTo(tx + 5f * dp, b - 56f * dp); path.lineTo(tx + 10f * dp, b - 46f * dp); path.close(); c.drawPath(path, fill); tx += 11f * dp; k++ }
                fill.color = 0xFFD9B26F.toInt()
                path.reset(); path.moveTo(hx - 82f * dp, b - 70f * dp); path.quadTo(hx - 30f * dp, b - 104f * dp, hx, b - 150f * dp); path.quadTo(hx + 30f * dp, b - 104f * dp, hx + 82f * dp, b - 70f * dp)
                path.quadTo(hx, b - 62f * dp, hx - 82f * dp, b - 70f * dp); path.close()
                c.drawPath(path, fill)
                c.save(); c.clipPath(path); line.color = dark(0xFFD9B26F.toInt(), 0.25f); line.strokeWidth = 1.3f * dp
                for (i in -6..6) c.drawLine(hx, b - 150f * dp, hx + i * 16f * dp, b - 60f * dp, line)
                c.restore(); ink(); c.drawPath(path, line)
                box(hx - 3f * dp, b - 166f * dp, hx + 3f * dp, b - 146f * dp, 0xFFF2C14E.toInt(), 2f * dp, 1.4f)
                c.drawCircle(hx, b - 168f * dp, 4f * dp, fill.apply { color = 0xFFF2C14E.toInt() })
                window(hx - 40f * dp, b - 30f * dp, 18f * dp, 18f * dp, lit(lot, 0, false), arch = true, frame = 0xFFFFF1DC.toInt())
                window(hx + 40f * dp, b - 30f * dp, 18f * dp, 18f * dp, lit(lot, 1, false), arch = true, frame = 0xFFFFF1DC.toInt())
                door(hx, b, 26f * dp, 42f * dp, 0xFF7A4E36.toInt(), round = true)
                sign(hx, b - 106f * dp + 22f * dp, "Buna", 0xFFFFF1DC.toInt(), INK, 12f)
                // incense: a thin curl that leans with the wind
                val ix = u(0.86f)
                box(ix - 6f * dp, b - 12f * dp, ix + 6f * dp, b, 0xFFB07A55.toInt(), 2f * dp, 1.4f)
                line.color = alpha(0xFFFFFFFF.toInt(), 0.7f); line.strokeWidth = 1.5f * dp
                path.reset(); path.moveTo(ix, b - 12f * dp)
                for (i in 1..10) { val yy = b - 12f * dp - i * 4f * dp; path.lineTo(ix + sin(t * 2f + i * 0.7f) * 3f * dp + town.wind * i * 1.5f * dp, yy) }
                c.drawPath(path, line)
                // little stools
                for (s in 0 until 2) box(u(0.72f) + s * 18f * dp - 6f * dp, b - 9f * dp, u(0.72f) + s * 18f * dp + 6f * dp, b, 0xFFC98B5E.toInt(), 2f * dp, 1.3f)
            }
            Place.LIBRARY -> {
                val hx = lot.doors[0]
                tree(u(0.08f), b, 76f * dp, 26f * dp, 0xFF7CC06A.toInt(), 21)
                box(hx - 76f * dp, b - 12f * dp, hx + 76f * dp, b, 0xFFE2D8EA.toInt(), 2f * dp)
                box(hx - 68f * dp, b - 104f * dp, hx + 68f * dp, b - 12f * dp, 0xFFEDE3F5.toInt())
                for (k in 0 until 4) { val cx = hx - 54f * dp + k * 36f * dp; if (k == 1 || k == 2) continue; box(cx - 6f * dp, b - 100f * dp, cx + 6f * dp, b - 12f * dp, 0xFFFFFFFF.toInt(), 2f * dp, 1.4f) }
                window(hx - 30f * dp, b - 58f * dp, 18f * dp, 32f * dp, lit(lot, 0, false), arch = true)
                window(hx + 30f * dp, b - 58f * dp, 18f * dp, 32f * dp, lit(lot, 1, false), arch = true)
                path.reset(); path.moveTo(hx - 80f * dp, b - 104f * dp); path.lineTo(hx, b - 140f * dp); path.lineTo(hx + 80f * dp, b - 104f * dp); path.close()
                fill.color = 0xFFB79CFF.toInt(); c.drawPath(path, fill); ink(); c.drawPath(path, line)
                // an open book on the pediment
                fill.color = 0xFFFFFFFF.toInt(); path.reset(); path.moveTo(hx - 14f * dp, b - 112f * dp); path.quadTo(hx - 7f * dp, b - 118f * dp, hx, b - 114f * dp); path.quadTo(hx + 7f * dp, b - 118f * dp, hx + 14f * dp, b - 112f * dp)
                path.lineTo(hx + 14f * dp, b - 120f * dp); path.quadTo(hx + 7f * dp, b - 126f * dp, hx, b - 122f * dp); path.quadTo(hx - 7f * dp, b - 126f * dp, hx - 14f * dp, b - 120f * dp); path.close()
                c.drawPath(path, fill); ink(1.3f); c.drawPath(path, line)
                door(hx, b - 12f * dp, 22f * dp, 40f * dp, 0xFF6C5A9E.toInt(), round = true)
                sign(hx, b - 94f * dp, "Library", 0xFFFFFFFF.toInt(), INK, 10f)
                lamp(u(0.93f), b)
                // a stack of books by the steps
                val bc = intArrayOf(0xFFE05A5A.toInt(), 0xFF4FA89A.toInt(), 0xFFF2C14E.toInt())
                for (i in 0 until 3) box(u(0.8f) - 12f * dp + i * 1.5f * dp, b - 6f * dp - i * 6f * dp, u(0.8f) + 12f * dp - i * 1.5f * dp, b - i * 6f * dp, bc[i], 1.5f * dp, 1.2f)
            }
            Place.PITCH -> {
                // the field sits behind the path: stripes, two goals, corner flags and a floodlight
                fill.color = 0xFF96CC74.toInt(); c.drawRect(x0, b - 34f * dp, x0 + W, b, fill)
                fill.color = 0xFF8BC46A.toInt(); var sx = x0; var i = 0
                while (sx < x0 + W) { if (i % 2 == 0) c.drawRect(sx, b - 34f * dp, sx + 30f * dp, b, fill); sx += 30f * dp; i++ }
                line.color = 0xEEFFFFFF.toInt(); line.strokeWidth = 2f * dp; c.drawLine(u(0.6f), b - 34f * dp, u(0.6f), b, line)
                r.set(u(0.6f) - 30f * dp, b - 26f * dp, u(0.6f) + 30f * dp, b - 6f * dp); c.drawOval(r, line)
                goal(u(0.3f), b, 1f); goal(u(0.93f), b, -1f)
                flag(u(0.22f), b - 40f * dp, 12f * dp, 0xFFFFD36B.toInt(), pole = 40f * dp)
                // clubhouse
                val hx = lot.doors[0]
                box(hx - 30f * dp, b - 62f * dp, hx + 30f * dp, b, 0xFFFFFFFF.toInt())
                box(hx - 36f * dp, b - 70f * dp, hx + 36f * dp, b - 58f * dp, 0xFF4F8FC2.toInt(), 2f * dp)
                door(hx, b, 20f * dp, 34f * dp, 0xFF4F8FC2.toInt())
                flag(hx + 20f * dp, b - 106f * dp, 18f * dp, 0xFF4F8FC2.toInt(), pole = 36f * dp)
                // floodlight
                val fx = u(0.45f)
                box(fx - 2.5f * dp, b - 150f * dp, fx + 2.5f * dp, b, 0xFF8A8597.toInt(), 1f * dp, 1.3f)
                box(fx - 16f * dp, b - 160f * dp, fx + 16f * dp, b - 148f * dp, 0xFF5E557A.toInt(), 2f * dp, 1.4f)
                if (lampsOn && minute > 17 * 60 && minute < 22 * 60 + 30) { addDot(fx - 8f * dp, b - 154f * dp, 4f * dp, 0xFFFFFFFF.toInt()); addDot(fx + 8f * dp, b - 154f * dp, 4f * dp, 0xFFFFFFFF.toInt()) }
            }
            Place.COURT -> {
                // a chain-link fence, a hoop with a swaying net, bleachers and a locker hut
                line.color = 0xFF9A93A8.toInt(); line.strokeWidth = 1f * dp
                val ft = b - 76f * dp
                var gx = x0 + 6f * dp
                while (gx < x0 + W - 4f * dp) { c.drawLine(gx, ft, gx + 10f * dp, b, line); c.drawLine(gx + 10f * dp, ft, gx, b, line); gx += 10f * dp }
                for (k in 0..4) box(u(0.02f + k * 0.18f) - 2f * dp, ft - 4f * dp, u(0.02f + k * 0.18f) + 2f * dp, b, 0xFF6E6680.toInt(), 1f * dp, 1.2f)
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2.5f * dp; c.drawLine(x0, ft, x0 + W * 0.75f, ft, line)
                val hx = u(0.42f)
                box(hx - 3f * dp, b - 130f * dp, hx + 3f * dp, b, 0xFF5E557A.toInt(), 1f * dp, 1.4f)
                box(hx - 26f * dp, b - 150f * dp, hx + 26f * dp, b - 116f * dp, 0xFFFFFFFF.toInt(), 3f * dp)
                box(hx - 10f * dp, b - 138f * dp, hx + 10f * dp, b - 124f * dp, 0xFFFFFFFF.toInt(), 1f * dp, 1.6f)
                line.color = 0xFFE8643C.toInt(); line.strokeWidth = 3f * dp; c.drawLine(hx - 12f * dp, b - 122f * dp, hx + 12f * dp, b - 122f * dp, line)
                val ns = swayAt(hx, 31) * 3f * dp
                line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 1.2f * dp
                for (k in 0..3) { val nx = hx - 11f * dp + k * 7.3f * dp; c.drawLine(nx, b - 122f * dp, hx - 6f * dp + k * 4f * dp + ns, b - 104f * dp, line) }
                for (k in 0 until 3) box(u(0.6f) + k * 6f * dp, b - 12f * dp - k * 12f * dp, u(0.8f), b - k * 12f * dp, 0xFFC98B5E.toInt(), 1.5f * dp, 1.3f)
                val lx = lot.doors[0]
                box(lx - 22f * dp, b - 58f * dp, lx + 22f * dp, b, 0xFFF4B183.toInt())
                box(lx - 26f * dp, b - 64f * dp, lx + 26f * dp, b - 56f * dp, 0xFF5E557A.toInt(), 2f * dp)
                door(lx, b, 18f * dp, 32f * dp, 0xFF5E557A.toInt())
            }
            Place.GARAGE -> {
                val hx = u(0.55f)
                box(x0 + 30f * dp, b - 110f * dp, x0 + W - 24f * dp, b, 0xFFB9C6D6.toInt())
                box(x0 + 24f * dp, b - 118f * dp, x0 + W - 18f * dp, b - 106f * dp, 0xFF6E7F99.toInt(), 2f * dp)
                sign(hx, b - 92f * dp, "Tiny Garage", 0xFFF2C14E.toInt(), INK, 12f)
                // the big door, rolled half up, a warm light inside at night
                val gl = hx - 46f * dp; val gr = hx + 46f * dp
                box(gl, b - 74f * dp, gr, b, if (lit(lot, 0, false)) 0xFFFFE7A6.toInt() else 0xFF4A4060.toInt(), 2f * dp)
                box(gl, b - 74f * dp, gr, b - 40f * dp, 0xFFDCE3EC.toInt(), 2f * dp)
                line.color = 0xFF9AA6B8.toInt(); line.strokeWidth = 1.2f * dp
                for (k in 1 until 4) c.drawLine(gl, b - 74f * dp + k * 8.5f * dp, gr, b - 74f * dp + k * 8.5f * dp, line)
                // a little car peeking out
                fill.color = 0xFFE05A5A.toInt(); r.set(hx - 30f * dp, b - 26f * dp, hx + 34f * dp, b - 8f * dp); c.drawRoundRect(r, 8f * dp, 8f * dp, fill); ink(1.6f); c.drawRoundRect(r, 8f * dp, 8f * dp, line)
                fill.color = 0xFF2B2235.toInt(); c.drawCircle(hx - 16f * dp, b - 7f * dp, 6f * dp, fill); c.drawCircle(hx + 20f * dp, b - 7f * dp, 6f * dp, fill)
                door(lot.doors[0], b, 20f * dp, 38f * dp, 0xFF6E7F99.toInt())
                window(lot.doors[0], b - 76f * dp, 18f * dp, 16f * dp, lit(lot, 1, false))
                // tyres and a drum
                for (k in 0 until 3) { fill.color = 0xFF3A3550.toInt(); r.set(u(0.9f) - 14f * dp, b - 10f * dp - k * 9f * dp, u(0.9f) + 14f * dp, b - k * 9f * dp); c.drawOval(r, fill); fill.color = 0xFF6E6680.toInt(); r.inset(8f * dp, 2.5f * dp); c.drawOval(r, fill) }
                box(u(0.08f) - 10f * dp, b - 26f * dp, u(0.08f) + 10f * dp, b, 0xFF4F8FC2.toInt(), 3f * dp)
            }
            Place.BUILD_YARD -> {
                // a crane with a hook that swings in the wind, toy bricks, cones and a site hut
                val cx = u(0.3f)
                line.color = 0xFFF2C14E.toInt(); line.strokeWidth = 3f * dp
                c.drawLine(cx - 8f * dp, b, cx - 8f * dp, b - 210f * dp, line); c.drawLine(cx + 8f * dp, b, cx + 8f * dp, b - 210f * dp, line)
                line.strokeWidth = 1.6f * dp
                var y = b
                while (y > b - 210f * dp) { c.drawLine(cx - 8f * dp, y, cx + 8f * dp, y - 14f * dp, line); y -= 14f * dp }
                line.strokeWidth = 3f * dp; c.drawLine(cx - 40f * dp, b - 210f * dp, cx + 120f * dp, b - 210f * dp, line)
                box(cx - 46f * dp, b - 218f * dp, cx - 26f * dp, b - 202f * dp, 0xFF8A8597.toInt(), 2f * dp)
                box(cx - 10f * dp, b - 226f * dp, cx + 12f * dp, b - 210f * dp, 0xFFF2C14E.toInt(), 2f * dp)
                val hookX = cx + 96f * dp
                val swing = (swayAt(hookX, 41) * 6f + sin(t * 0.9f) * 3f)
                c.save(); c.rotate(swing, hookX, b - 210f * dp)
                line.color = 0xFF4A4060.toInt(); line.strokeWidth = 1.4f * dp; c.drawLine(hookX, b - 210f * dp, hookX, b - 130f * dp, line)
                brick(hookX, b - 112f * dp, 0xFF4FA89A.toInt(), 2)
                c.restore()
                for (k in 0 until 3) brick(u(0.55f) + (k % 2) * 14f * dp, b - k * 16f * dp, intArrayOf(0xFFE05A5A.toInt(), 0xFF4F8FC2.toInt(), 0xFFF2C14E.toInt())[k], 3)
                brick(u(0.08f), b, 0xFF7FC06A.toInt(), 2)
                for (k in 0 until 2) { val kx = u(0.44f) + k * 20f * dp; fill.color = 0xFFF28B3C.toInt(); path.reset(); path.moveTo(kx - 6f * dp, b); path.lineTo(kx, b - 18f * dp); path.lineTo(kx + 6f * dp, b); path.close(); c.drawPath(path, fill); ink(1.3f); c.drawPath(path, line); fill.color = 0xFFFFFFFF.toInt(); c.drawRect(kx - 3.5f * dp, b - 10f * dp, kx + 3.5f * dp, b - 7f * dp, fill) }
                val hx = lot.doors[0]
                box(hx - 36f * dp, b - 56f * dp, hx + 36f * dp, b, 0xFFF4F1EA.toInt())
                box(hx - 40f * dp, b - 62f * dp, hx + 40f * dp, b - 54f * dp, 0xFFF28B3C.toInt(), 2f * dp)
                window(hx + 20f * dp, b - 34f * dp, 16f * dp, 14f * dp, lit(lot, 0, true))
                door(hx - 8f * dp, b, 18f * dp, 34f * dp, 0xFFF28B3C.toInt())
            }
            Place.DAYCARE -> {
                // a slide, a sandbox, the crayon-coloured house and a swing that moves in the breeze
                val sx = u(0.1f)
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2f * dp
                c.drawLine(sx - 14f * dp, b, sx - 14f * dp, b - 50f * dp, line); c.drawLine(sx - 4f * dp, b, sx - 4f * dp, b - 50f * dp, line)
                for (k in 1..4) c.drawLine(sx - 14f * dp, b - k * 10f * dp, sx - 4f * dp, b - k * 10f * dp, line)
                fill.color = 0xFFFF8FA8.toInt(); path.reset(); path.moveTo(sx - 4f * dp, b - 50f * dp); path.quadTo(sx + 20f * dp, b - 40f * dp, sx + 34f * dp, b - 4f * dp); path.lineTo(sx + 40f * dp, b - 4f * dp); path.quadTo(sx + 24f * dp, b - 46f * dp, sx - 4f * dp, b - 56f * dp); path.close(); c.drawPath(path, fill); ink(1.5f); c.drawPath(path, line)
                val hx = lot.doors[0]
                box(hx - 74f * dp, b - 92f * dp, hx + 74f * dp, b, 0xFFFFE8A3.toInt())
                path.reset(); r.set(hx - 82f * dp, b - 120f * dp, hx + 82f * dp, b - 70f * dp); path.addArc(r, 180f, 180f); path.close()
                fill.color = 0xFFE05A5A.toInt(); c.drawPath(path, fill); ink(); c.drawPath(path, line)
                // a rainbow over the door
                val rc = intArrayOf(0xFFE05A5A.toInt(), 0xFFF2C14E.toInt(), 0xFF7FC06A.toInt(), 0xFF4F8FC2.toInt())
                for (k in 0 until 4) { line.color = rc[k]; line.strokeWidth = 4f * dp; val rr = (30f - k * 4.5f) * dp; r.set(hx - rr, b - 46f * dp - rr, hx + rr, b - 46f * dp + rr); c.drawArc(r, 180f, 180f, false, line) }
                window(hx - 50f * dp, b - 56f * dp, 20f * dp, 20f * dp, lit(lot, 0, false), arch = true)
                window(hx + 50f * dp, b - 56f * dp, 20f * dp, 20f * dp, lit(lot, 1, false), arch = true)
                door(hx, b, 24f * dp, 38f * dp, 0xFF4F8FC2.toInt(), round = true)
                sign(hx, b - 96f * dp, "Dino Daycare", 0xFFFFFFFF.toInt(), INK, 10f)
                // swing
                val wx = u(0.86f)
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2.5f * dp
                c.drawLine(wx - 26f * dp, b, wx - 18f * dp, b - 70f * dp, line); c.drawLine(wx + 26f * dp, b, wx + 18f * dp, b - 70f * dp, line); c.drawLine(wx - 20f * dp, b - 70f * dp, wx + 20f * dp, b - 70f * dp, line)
                val ang = sin(t * 1.4f) * (6f + 14f * swayAt(wx, 51).coerceIn(0f, 1f))
                c.save(); c.rotate(ang, wx, b - 70f * dp)
                line.strokeWidth = 1.2f * dp; c.drawLine(wx - 8f * dp, b - 70f * dp, wx - 8f * dp, b - 22f * dp, line); c.drawLine(wx + 8f * dp, b - 70f * dp, wx + 8f * dp, b - 22f * dp, line)
                box(wx - 11f * dp, b - 24f * dp, wx + 11f * dp, b - 19f * dp, 0xFFF2C14E.toInt(), 1.5f * dp, 1.3f)
                c.restore()
            }
            Place.ARCADE -> {
                val hx = lot.doors[0]
                box(hx - 84f * dp, b - 130f * dp, hx + 84f * dp, b, 0xFF4B3A75.toInt())
                // marquee bulbs chase round the sign
                box(hx - 70f * dp, b - 122f * dp, hx + 70f * dp, b - 84f * dp, 0xFF2E2350.toInt(), 6f * dp)
                for (k in 0 until 14) {
                    val bx = hx - 64f * dp + k * 10f * dp
                    val on = ((t * 6f).toInt() + k) % 3 == 0
                    fill.color = if (on) 0xFFFFE38A.toInt() else 0xFF8A7A5A.toInt()
                    c.drawCircle(bx, b - 118f * dp, 2f * dp, fill); c.drawCircle(bx, b - 88f * dp, 2f * dp, fill)
                    if (on && night > 0.3f) { addDot(bx, b - 118f * dp, 2.5f * dp, 0xFFFFE38A.toInt()); addDot(bx, b - 88f * dp, 2.5f * dp, 0xFFFFE38A.toInt()) }
                }
                text.textSize = 20f * dp
                val flick = if (sin(t * 23f) > 0.97f) 0.4f else 1f
                text.color = alpha(0xFFFF6FB5.toInt(), flick); c.drawText("ARCADE", hx, b - 96f * dp, text)
                if (night > 0.2f) addDot(hx, b - 103f * dp, 40f * dp, alpha(0xFFFF6FB5.toInt(), 0.25f * flick))
                // a pixel invader, original and friendly
                val ix = hx; val iy = b - 74f * dp; val px = 4f * dp
                fill.color = 0xFF7FE3C9.toInt()
                val rows = arrayOf("0010100", "0111110", "1101011", "1111111", "0100010")
                val bob = if (sin(t * 3f) > 0f) 0f else px * 0.5f
                for (ry in rows.indices) for (rx in 0 until 7) if (rows[ry][rx] == '1') c.drawRect(ix - 3.5f * px + rx * px, iy + ry * px + bob, ix - 2.5f * px + rx * px, iy + (ry + 1) * px + bob, fill)
                if (night > 0.3f) addDot(ix, iy + 2.5f * px, 22f * dp, 0x337FE3C9)
                window(hx - 54f * dp, b - 34f * dp, 30f * dp, 30f * dp, true)
                window(hx + 54f * dp, b - 34f * dp, 30f * dp, 30f * dp, true)
                door(hx, b, 26f * dp, 40f * dp, 0xFF7FE3C9.toInt())
                lamp(u(0.04f), b)
            }
            Place.STUDIO -> {
                val hx = lot.doors[0]
                box(hx - 80f * dp, b - 118f * dp, hx + 80f * dp, b, 0xFF6B5A8E.toInt())
                // a big star on the roof
                fill.color = 0xFFF2C14E.toInt()
                path.reset()
                for (i in 0 until 10) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val rr = if (i % 2 == 0) 26f * dp else 11f * dp; val px = hx + cos(a) * rr; val py = b - 146f * dp + sin(a) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                path.close(); c.drawPath(path, fill); ink(); c.drawPath(path, line)
                if (night > 0.3f) addDot(hx, b - 146f * dp, 30f * dp, 0x33FFE38A)
                // ON AIR
                val onAir = minute > 9 * 60 && minute < 23 * 60
                box(hx - 26f * dp, b - 108f * dp, hx + 26f * dp, b - 92f * dp, if (onAir) 0xFFE05A5A.toInt() else 0xFF7A4E5A.toInt(), 3f * dp)
                text.textSize = 9f * dp; text.color = 0xFFFFFFFF.toInt(); c.drawText("ON AIR", hx, b - 97f * dp, text)
                if (onAir && night > 0.2f) addDot(hx, b - 100f * dp, 26f * dp, 0x44E05A5A)
                window(hx - 46f * dp, b - 70f * dp, 24f * dp, 24f * dp, lit(lot, 0, false))
                window(hx + 46f * dp, b - 70f * dp, 24f * dp, 24f * dp, lit(lot, 1, false))
                // a red carpet to the door
                fill.color = 0xFFD94A4A.toInt(); c.drawRect(hx - 13f * dp, b - 2f * dp, hx + 13f * dp, b + 30f * dp, fill)
                door(hx, b, 26f * dp, 42f * dp, 0xFF2E2350.toInt())
                lamp(u(0.06f), b); lamp(u(0.94f), b)
            }
            Place.HQ -> {
                val hx = lot.doors[0]
                box(hx - 80f * dp, b - 150f * dp, hx + 80f * dp, b, 0xFFDCEBFA.toInt())
                for (row in 0 until 3) for (col in 0 until 4) {
                    if (row == 2 && (col == 1 || col == 2)) continue
                    window(hx - 54f * dp + col * 36f * dp, b - 128f * dp + row * 38f * dp, 24f * dp, 26f * dp, lit(lot, row * 4 + col, false), frame = 0xFF9DB7D6.toInt())
                }
                // emblem: a star on a shield
                fill.color = 0xFF4F8FC2.toInt(); path.reset(); path.moveTo(hx - 16f * dp, b - 178f * dp); path.lineTo(hx + 16f * dp, b - 178f * dp); path.lineTo(hx + 16f * dp, b - 164f * dp); path.quadTo(hx + 14f * dp, b - 150f * dp, hx, b - 142f * dp); path.quadTo(hx - 14f * dp, b - 150f * dp, hx - 16f * dp, b - 164f * dp); path.close()
                c.drawPath(path, fill); ink(); c.drawPath(path, line)
                fill.color = 0xFFF2C14E.toInt(); path.reset()
                for (i in 0 until 10) { val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f; val rr = if (i % 2 == 0) 9f * dp else 4f * dp; val px = hx + cos(a) * rr; val py = b - 162f * dp + sin(a) * rr; if (i == 0) path.moveTo(px, py) else path.lineTo(px, py) }
                path.close(); c.drawPath(path, fill)
                // a dish that slowly scans the sky, and a blinking light on the mast
                val dx = hx + 56f * dp
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2f * dp; c.drawLine(dx, b - 150f * dp, dx, b - 168f * dp, line)
                c.save(); c.rotate(sin(t * 0.2f) * 25f - 20f, dx, b - 168f * dp)
                r.set(dx - 14f * dp, b - 178f * dp, dx + 14f * dp, b - 160f * dp); fill.color = 0xFFFFFFFF.toInt(); c.drawArc(r, 0f, 180f, true, fill); ink(1.4f); c.drawArc(r, 0f, 180f, true, line)
                c.restore()
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 1.6f * dp; c.drawLine(hx - 60f * dp, b - 150f * dp, hx - 60f * dp, b - 190f * dp, line)
                if ((t % 1.6f) < 0.25f) { fill.color = 0xFFE05A5A.toInt(); c.drawCircle(hx - 60f * dp, b - 192f * dp, 3f * dp, fill); addDot(hx - 60f * dp, b - 192f * dp, 6f * dp, 0xFFE05A5A.toInt()) }
                box(hx - 18f * dp, b - 44f * dp, hx + 18f * dp, b, 0xFFBFE4F2.toInt(), 2f * dp)
                line.color = 0xFF9DB7D6.toInt(); line.strokeWidth = 1.4f * dp; c.drawLine(hx, b - 44f * dp, hx, b, line)
                flag(u(0.06f), b - 110f * dp, 20f * dp, 0xFFE05A5A.toInt(), pole = 110f * dp)
            }
            Place.CASTLE -> {
                // the Frost Castle: towers with cone roofs, pennants, icicles, snowy pines
                pine(u(0.04f), b, 96f * dp, 0xFF5A9E8A.toInt(), 3, snow = true)
                val hx = lot.doors[0]
                val wall = 0xFFD9EEFB.toInt(); val roof = 0xFF8EC9F0.toInt()
                for (s in intArrayOf(-1, 1)) {
                    val tx = hx + s * 92f * dp
                    box(tx - 22f * dp, b - 170f * dp, tx + 22f * dp, b, wall)
                    path.reset(); path.moveTo(tx - 28f * dp, b - 170f * dp); path.lineTo(tx, b - 222f * dp); path.lineTo(tx + 28f * dp, b - 170f * dp); path.close()
                    fill.color = roof; c.drawPath(path, fill); ink(); c.drawPath(path, line)
                    flag(tx, b - 238f * dp, 18f * dp, 0xFFB79CFF.toInt(), pole = 16f * dp)
                    window(tx, b - 128f * dp, 14f * dp, 22f * dp, lit(lot, 5 + s, false), arch = true)
                }
                box(hx - 70f * dp, b - 120f * dp, hx + 70f * dp, b, wall)
                for (k in 0 until 6) box(hx - 70f * dp + k * 25f * dp, b - 132f * dp, hx - 58f * dp + k * 25f * dp, b - 118f * dp, wall, 1.5f * dp)
                // icicles
                fill.color = 0xFFFFFFFF.toInt()
                for (k in 0 until 9) { val ix = hx - 64f * dp + k * 16f * dp; path.reset(); path.moveTo(ix - 3f * dp, b - 120f * dp); path.lineTo(ix + 3f * dp, b - 120f * dp); path.lineTo(ix, b - 108f * dp - hash(k + 900) * 6f * dp); path.close(); c.drawPath(path, fill) }
                // a snowflake emblem
                line.color = 0xFF8EC9F0.toInt(); line.strokeWidth = 2.4f * dp
                for (k in 0 until 3) { val a = k * PI.toFloat() / 3f; c.drawLine(hx - cos(a) * 12f * dp, b - 86f * dp - sin(a) * 12f * dp, hx + cos(a) * 12f * dp, b - 86f * dp + sin(a) * 12f * dp, line) }
                window(hx - 44f * dp, b - 60f * dp, 16f * dp, 24f * dp, lit(lot, 0, false), arch = true)
                window(hx + 44f * dp, b - 60f * dp, 16f * dp, 24f * dp, lit(lot, 1, false), arch = true)
                door(hx, b, 34f * dp, 52f * dp, 0xFF6C8DC2.toInt(), round = true)
                pine(u(0.95f), b, 110f * dp, 0xFF5A9E8A.toInt(), 9, snow = true)
            }
            Place.ICE_RINK -> {
                // boards round the ice, string lights, a snowman, the skate hut
                box(x0 + 6f * dp, b - 24f * dp, u(0.78f), b, 0xFFFFFFFF.toInt(), 2f * dp)
                fill.color = 0xFF4F8FC2.toInt(); c.drawRect(x0 + 6f * dp, b - 14f * dp, u(0.78f), b - 10f * dp, fill)
                for (k in 0..4) {
                    val px = u(0.04f + k * 0.18f)
                    box(px - 2f * dp, b - 96f * dp, px + 2f * dp, b - 24f * dp, 0xFF6E6680.toInt(), 1f * dp, 1.2f)
                    if (k < 4) {
                        val nx = u(0.04f + (k + 1) * 0.18f)
                        line.color = 0xFF4A4060.toInt(); line.strokeWidth = 1.2f * dp
                        path.reset(); path.moveTo(px, b - 94f * dp); path.quadTo((px + nx) / 2f, b - 76f * dp, nx, b - 94f * dp); c.drawPath(path, line)
                        for (q in 1..5) {
                            val u2 = q / 6f
                            val bx = px + (nx - px) * u2
                            val by = (1 - u2) * (1 - u2) * (b - 94f * dp) + 2 * (1 - u2) * u2 * (b - 76f * dp) + u2 * u2 * (b - 94f * dp) + 3f * dp
                            val col = intArrayOf(0xFFFF8FA8.toInt(), 0xFFFFE38A.toInt(), 0xFF7FE3C9.toInt(), 0xFFB79CFF.toInt())[(q + k) % 4]
                            fill.color = col; c.drawCircle(bx, by, 2.6f * dp, fill)
                            if (lampsOn) addDot(bx, by, 3f * dp, col)
                        }
                    }
                }
                // snowman
                val sx = u(0.14f) + 0f
                fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(sx, b - 12f * dp, 13f * dp, fill); ink(1.6f); c.drawCircle(sx, b - 12f * dp, 13f * dp, line)
                fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(sx, b - 32f * dp, 9f * dp, fill); c.drawCircle(sx, b - 32f * dp, 9f * dp, line)
                fill.color = INK; c.drawCircle(sx - 3f * dp, b - 34f * dp, 1.3f * dp, fill); c.drawCircle(sx + 3f * dp, b - 34f * dp, 1.3f * dp, fill)
                fill.color = 0xFFF28B3C.toInt(); path.reset(); path.moveTo(sx, b - 32f * dp); path.lineTo(sx + 8f * dp, b - 30f * dp); path.lineTo(sx, b - 29f * dp); path.close(); c.drawPath(path, fill)
                fill.color = 0xFFE05A5A.toInt(); c.drawRect(sx - 9f * dp, b - 25f * dp, sx + 9f * dp, b - 22f * dp, fill)
                val scarf = sin(t * 4f) * 2f * dp + town.wind * 4f * dp
                path.reset(); path.moveTo(sx + 5f * dp, b - 24f * dp); path.lineTo(sx + 13f * dp + scarf, b - 20f * dp); path.lineTo(sx + 12f * dp + scarf, b - 16f * dp); path.lineTo(sx + 4f * dp, b - 21f * dp); path.close(); c.drawPath(path, fill)
                val hx = lot.doors[0]
                box(hx - 28f * dp, b - 60f * dp, hx + 28f * dp, b, 0xFFE8A87C.toInt())
                gable(hx - 28f * dp, hx + 28f * dp, b - 60f * dp, 26f * dp, 0xFFFFFFFF.toInt(), 0)
                door(hx, b, 18f * dp, 32f * dp, 0xFF7A4E36.toInt())
                window(hx, b - 46f * dp, 14f * dp, 12f * dp, lit(lot, 0, true))
            }
            Place.HOLLOW -> {
                // a crooked little house, glowing pumpkins, a bare tree and one very polite ghost
                val hx = lot.doors[0]
                c.save(); c.skew(-0.06f, 0f); c.translate((b) * 0.06f, 0f)
                box(hx - 56f * dp, b - 110f * dp, hx + 56f * dp, b, 0xFF8A6FB3.toInt())
                path.reset(); path.moveTo(hx - 66f * dp, b - 110f * dp); path.lineTo(hx - 6f * dp, b - 176f * dp); path.lineTo(hx + 66f * dp, b - 110f * dp); path.close()
                fill.color = 0xFF4B3A75.toInt(); c.drawPath(path, fill); ink(); c.drawPath(path, line)
                window(hx + 26f * dp, b - 76f * dp, 20f * dp, 20f * dp, night > 0.2f || lit(lot, 0, true), arch = true, frame = 0xFFD8C8F0.toInt())
                window(hx - 6f * dp, b - 134f * dp, 14f * dp, 14f * dp, lit(lot, 1, true), arch = true, frame = 0xFFD8C8F0.toInt())
                c.restore()
                door(hx, b, 22f * dp, 40f * dp, 0xFF4B3A75.toInt(), round = true)
                fence(u(0.02f), u(0.18f), b, 0xFF9C8CB8.toInt(), 22f * dp)
                for (k in 0 until 3) pumpkin(u(0.62f) + k * 18f * dp, b, (9f + 3f * (k % 2)) * dp, k)
                bareTree(u(0.86f), b)
                // the ghost
                val gx = u(0.7f) + sin(t * 0.5f) * 30f * dp; val gy = b - 110f * dp + sin(t * 1.6f) * 6f * dp
                fill.color = alpha(0xFFFFFFFF.toInt(), 0.92f)
                path.reset(); path.moveTo(gx - 12f * dp, gy + 14f * dp); path.lineTo(gx - 12f * dp, gy); path.quadTo(gx - 12f * dp, gy - 14f * dp, gx, gy - 14f * dp); path.quadTo(gx + 12f * dp, gy - 14f * dp, gx + 12f * dp, gy)
                path.lineTo(gx + 12f * dp, gy + 14f * dp); path.lineTo(gx + 6f * dp, gy + 10f * dp); path.lineTo(gx, gy + 14f * dp); path.lineTo(gx - 6f * dp, gy + 10f * dp); path.close()
                c.drawPath(path, fill); ink(1.4f); c.drawPath(path, line)
                fill.color = INK; c.drawCircle(gx - 4f * dp, gy - 2f * dp, 1.6f * dp, fill); c.drawCircle(gx + 4f * dp, gy - 2f * dp, 1.6f * dp, fill)
                fill.color = 0x66FF9DB0; c.drawCircle(gx - 7f * dp, gy + 2f * dp, 2f * dp, fill); c.drawCircle(gx + 7f * dp, gy + 2f * dp, 2f * dp, fill)
                lamp(u(0.46f), b, 64f * dp)
            }
            Place.OBSERVATORY -> {
                // a hill with a dome that opens at night; the telescope tracks across the sky
                r.set(x0 - 20f * dp, b - 70f * dp, x0 + W + 20f * dp, b + 70f * dp); fill.color = 0xFF8FCB6E.toInt(); c.drawArc(r, 180f, 180f, true, fill); ink(); c.drawArc(r, 180f, 180f, false, line)
                val hx = lot.doors[0]
                box(hx - 50f * dp, b - 120f * dp, hx + 50f * dp, b - 24f * dp + 24f * dp, 0xFFB7C3E0.toInt())
                r.set(hx - 56f * dp, b - 172f * dp, hx + 56f * dp, b - 64f * dp); fill.color = 0xFFEEF2F7.toInt(); c.drawArc(r, 180f, 180f, true, fill); ink(); c.drawArc(r, 180f, 180f, true, line)
                val open = night > 0.4f
                val ta = (if (open) -60f + sin(t * 0.05f) * 25f else -80f)
                c.save(); c.rotate(ta + 90f, hx, b - 120f * dp)
                box(hx - 7f * dp, b - 120f * dp - 64f * dp, hx + 7f * dp, b - 120f * dp, 0xFF5E557A.toInt(), 3f * dp)
                c.restore()
                fill.color = if (open) 0xFF2E2350.toInt() else 0xFFCBD3E3.toInt(); r.set(hx - 8f * dp, b - 170f * dp, hx + 8f * dp, b - 122f * dp); c.drawRect(r, fill)
                door(hx, b, 24f * dp, 40f * dp, 0xFF6C5A9E.toInt(), round = true)
                window(hx - 32f * dp, b - 70f * dp, 14f * dp, 14f * dp, lit(lot, 0, true), arch = true)
                window(hx + 32f * dp, b - 70f * dp, 14f * dp, 14f * dp, lit(lot, 1, true), arch = true)
                // a weather vane that turns with the wind
                val vx = u(0.18f)
                line.color = 0xFF6E6680.toInt(); line.strokeWidth = 2f * dp; c.drawLine(vx, b - 40f * dp, vx, b - 96f * dp, line)
                val spin = t * (2f + 6f * town.wind)
                for (k in 0 until 4) { val a = spin + k * PI.toFloat() / 2f; line.color = 0xFFF2C14E.toInt(); line.strokeWidth = 2.4f * dp; c.drawLine(vx, b - 96f * dp, vx + cos(a) * 12f * dp, b - 96f * dp + sin(a) * 4f * dp, line) }
                bush(u(0.85f), b - 10f * dp, 16f * dp, 0xFF6AB06F.toInt())
            }
        }
    }

    private fun clockFace(x: Float, y: Float, rad: Float) {
        fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(x, y, rad, fill); ink(); c.drawCircle(x, y, rad, line)
        fill.color = INK
        for (i in 0 until 12) { val a = i * PI.toFloat() / 6f; c.drawCircle(x + sin(a) * rad * 0.8f, y - cos(a) * rad * 0.8f, (if (i % 3 == 0) 1.6f else 0.9f) * dp, fill) }
        val mn = minute
        val ha = ((mn / 60f) % 12f) / 12f * 2f * PI.toFloat()
        val ma = ((mn % 60f) / 60f) * 2f * PI.toFloat()
        line.color = INK; line.strokeWidth = 2.6f * dp; c.drawLine(x, y, x + sin(ha) * rad * 0.48f, y - cos(ha) * rad * 0.48f, line)
        line.strokeWidth = 1.8f * dp; c.drawLine(x, y, x + sin(ma) * rad * 0.72f, y - cos(ma) * rad * 0.72f, line)
        fill.color = 0xFFE05A5A.toInt(); c.drawCircle(x, y, 2f * dp, fill)
    }

    private fun fountain(x: Float, b: Float) {
        // water arcs: drops ride a parabola, the basin catches them
        r.set(x - 40f * dp, b - 18f * dp, x + 40f * dp, b + 2f * dp); fill.color = 0xFFE2CBA8.toInt(); c.drawRoundRect(r, 8f * dp, 8f * dp, fill); ink(); c.drawRoundRect(r, 8f * dp, 8f * dp, line)
        r.set(x - 34f * dp, b - 20f * dp, x + 34f * dp, b - 12f * dp); fill.color = 0xFF96D6EA.toInt(); c.drawOval(r, fill)
        box(x - 5f * dp, b - 44f * dp, x + 5f * dp, b - 16f * dp, 0xFFE2CBA8.toInt(), 2f * dp, 1.6f)
        box(x - 14f * dp, b - 48f * dp, x + 14f * dp, b - 42f * dp, 0xFFE2CBA8.toInt(), 3f * dp, 1.6f)
        for (s in intArrayOf(-1, 1)) for (i in 0 until 6) {
            val u = ((t * 0.9f + i / 6f) % 1f)
            val px = x + s * u * 28f * dp + town.wind * u * 4f * dp
            val py = b - 50f * dp - sin(u * PI.toFloat()) * 18f * dp + u * 32f * dp
            fill.color = alpha(0xFFBFE9F7.toInt(), 0.95f); c.drawCircle(px, py, 2.4f * dp, fill)
        }
        fill.color = 0xFFBFE9F7.toInt(); c.drawCircle(x, b - 54f * dp + sin(t * 8f) * 1.5f * dp, 3.4f * dp, fill)
    }

    private fun willow(x: Float, b: Float, h: Float) {
        tree(x, b, h * 0.6f, 0f, 0xFF86C46B.toInt(), 0)
        val sw = swayAt(x, 77)
        fill.color = 0xFF86C46B.toInt()
        c.drawCircle(x + sw * 4f * dp, b - h * 0.7f, h * 0.32f, fill)
        line.strokeWidth = 2.2f * dp
        for (i in 0 until 14) {
            val sx = x - h * 0.3f + i * h * 0.045f + sw * 4f * dp
            val len = h * (0.3f + 0.25f * hash(i + 700))
            val tip = sw * 10f * dp * (0.6f + hash(i + 710)) + sin(t * 2f + i) * 2f * dp
            line.color = if (i % 2 == 0) 0xFF6DB05A.toInt() else 0xFF8FCB6E.toInt()
            path.reset(); path.moveTo(sx, b - h * 0.78f); path.quadTo(sx + tip * 0.3f, b - h * 0.6f, sx + tip, b - h * 0.78f + len); c.drawPath(path, line)
        }
    }

    private fun reeds(x: Float, b: Float, n: Int, seed: Int) {
        for (i in 0 until n) {
            val rx = x + i * 6f * dp
            val h = (22f + 12f * hash(seed + i)) * dp
            val sw = swayAt(rx, seed + i) * 6f * dp
            line.color = 0xFF5E9E52.toInt(); line.strokeWidth = 1.6f * dp
            path.reset(); path.moveTo(rx, b); path.quadTo(rx + sw * 0.3f, b - h * 0.5f, rx + sw, b - h); c.drawPath(path, line)
            if (i % 2 == 0) { fill.color = 0xFF9C6B4E.toInt(); r.set(rx + sw - 2f * dp, b - h - 2f * dp, rx + sw + 2f * dp, b - h + 7f * dp); c.drawRoundRect(r, 2f * dp, 2f * dp, fill) }
        }
    }

    private fun mushrooms(x: Float, b: Float) {
        for (i in 0 until 3) {
            val mx = x + i * 14f * dp; val s = (7f + 3f * (i % 2)) * dp
            box(mx - s * 0.3f, b - s * 1.2f, mx + s * 0.3f, b, 0xFFFFF1DC.toInt(), s * 0.2f, 1.2f)
            r.set(mx - s, b - s * 2f, mx + s, b - s * 0.6f); fill.color = 0xFFE05A5A.toInt(); c.drawArc(r, 180f, 180f, true, fill); ink(1.3f); c.drawArc(r, 180f, 180f, true, line)
            fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(mx - s * 0.4f, b - s * 1.5f, s * 0.15f, fill); c.drawCircle(mx + s * 0.3f, b - s * 1.6f, s * 0.12f, fill)
        }
    }

    private fun goal(x: Float, b: Float, dir: Float) {
        line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 3f * dp
        c.drawLine(x, b, x, b - 40f * dp, line); c.drawLine(x, b - 40f * dp, x + dir * 22f * dp, b - 34f * dp, line); c.drawLine(x + dir * 22f * dp, b - 34f * dp, x + dir * 26f * dp, b, line)
        line.color = 0x99FFFFFF.toInt(); line.strokeWidth = 1f * dp
        val ns = swayAt(x, 61) * 2f * dp
        for (k in 1 until 5) c.drawLine(x + dir * k * 5f * dp, b - 39f * dp + k * 1.3f * dp, x + dir * k * 5.8f * dp + ns, b, line)
        for (k in 1 until 4) c.drawLine(x, b - k * 10f * dp, x + dir * 24f * dp + ns, b - k * 8.5f * dp, line)
    }

    private fun brick(x: Float, b: Float, color: Int, studs: Int) {
        val w = studs * 12f * dp
        box(x - w / 2f, b - 14f * dp, x + w / 2f, b, color, 2f * dp)
        for (k in 0 until studs) box(x - w / 2f + 3f * dp + k * 12f * dp, b - 18f * dp, x - w / 2f + 9f * dp + k * 12f * dp, b - 13f * dp, mix(color, 0xFFFFFFFF.toInt(), 0.15f), 1.5f * dp, 1.2f)
    }

    private fun pumpkin(x: Float, b: Float, s: Float, k: Int) {
        r.set(x - s, b - s * 1.6f, x + s, b); fill.color = 0xFFF28B3C.toInt(); c.drawOval(r, fill); ink(1.4f); c.drawOval(r, line)
        line.color = 0xFFD9702A.toInt(); line.strokeWidth = 1.2f * dp; r.set(x - s * 0.45f, b - s * 1.6f, x + s * 0.45f, b); c.drawOval(r, line)
        box(x - 1.5f * dp, b - s * 1.9f, x + 1.5f * dp, b - s * 1.5f, 0xFF5E9E52.toInt(), 1f * dp, 1f)
        if (night > 0.3f) {
            fill.color = 0xFFFFD66E.toInt()
            c.drawCircle(x - s * 0.35f, b - s * 0.95f, s * 0.14f, fill); c.drawCircle(x + s * 0.35f, b - s * 0.95f, s * 0.14f, fill)
            r.set(x - s * 0.35f, b - s * 0.75f, x + s * 0.35f, b - s * 0.4f); c.drawArc(r, 0f, 180f, true, fill)
            addDot(x, b - s * 0.8f, s * 1.6f, 0x55FFB24E)
        }
    }

    private fun bareTree(x: Float, b: Float) {
        val sw = swayAt(x, 88)
        line.color = 0xFF5E4A6E.toInt()
        fun branch(x0: Float, y0: Float, len: Float, ang: Float, depth: Int) {
            val a = ang + sw * 0.08f * (4 - depth)
            val x1 = x0 + sin(a) * len; val y1 = y0 - cos(a) * len
            line.strokeWidth = (1.2f + depth * 1.3f) * dp
            c.drawLine(x0, y0, x1, y1, line)
            if (depth > 0) { branch(x1, y1, len * 0.7f, a - 0.5f, depth - 1); branch(x1, y1, len * 0.65f, a + 0.45f, depth - 1) }
        }
        branch(x, b, 54f * dp, -0.05f, 3)
    }

    // ------------------------------------------------------------------
    // On the path
    // ------------------------------------------------------------------

    private fun drawPathThings(lot: Lot) {
        // the sandwich board outside the bakery, a planter here and there
        val b = G + 6f * dp
        when (lot.place) {
            Place.BAKERY -> {
                val x = lot.x0 + lot.w * 0.86f
                box(x - 12f * dp, b - 26f * dp, x + 12f * dp, b - 2f * dp, 0xFF3A3550.toInt(), 2f * dp, 1.4f)
                text.textSize = 6f * dp; text.color = 0xFFFFFFFF.toInt(); c.drawText("buns!", x, b - 12f * dp, text)
            }
            Place.DAYCARE -> {
                // sandbox
                val x = lot.x0 + lot.w * 0.32f
                box(x - 24f * dp, b - 10f * dp, x + 24f * dp, b, 0xFFC98B5E.toInt(), 2f * dp)
                fill.color = 0xFFF5DFA6.toInt(); r.set(x - 21f * dp, b - 13f * dp, x + 21f * dp, b - 7f * dp); c.drawOval(r, fill)
                box(x + 6f * dp, b - 20f * dp, x + 14f * dp, b - 11f * dp, 0xFFE05A5A.toInt(), 1.5f * dp, 1.2f)
            }
            else -> {}
        }
    }

    // ------------------------------------------------------------------
    // People
    // ------------------------------------------------------------------

    private val order = ArrayList<Folk>()

    private fun drawPeople(selected: String?) {
        order.clear()
        for (f in town.folks) if (f.visible && f.pet.vis > 0.01f) order.add(f)
        order.sortBy { it.pet.y }
        var propsDone = false; var frontDone = false
        val e0 = town.encounters
        for (f in order) {
            val p = f.pet
            if (!propsDone && p.y >= town.streetY - 3f * dp) { propsDone = true; encounterProps(e0, false) }
            if (!frontDone && p.y > town.streetY + 10f * dp) { frontDone = true; encounterProps(e0, true) }
            // a soft contact shadow; a ring under whoever you're following
            val hw = p.size * 0.36f
            r.set(p.x - hw, p.y - hw * 0.18f, p.x + hw, p.y + hw * 0.18f)
            fill.color = alpha(0xFF1E1428.toInt(), 0.18f * p.vis); c.drawOval(r, fill)
            if (f.id == selected) {
                line.color = 0xFFFFD36B.toInt(); line.strokeWidth = 2.5f * dp
                r.inset(-6f * dp, -3f * dp); c.drawOval(r, line)
            }
            if (f.meet?.hidden == true) continue
            town.engine.drawPuppet(c, p, bubble = false)
        }
        if (!propsDone) encounterProps(e0, false)
        if (!frontDone) encounterProps(e0, true)
    }

    private fun encounterProps(list: List<Encounter>, front: Boolean) {
        for (e in list) {
            if (e.phase != 1 && !(e.phase == 2 && e.kind == Together.SCUFFLE)) continue
            if (e.cx < camX - 200f * dp || e.cx > camX + vw + 200f * dp) continue
            val s = town.unitAt(e.y)
            if (!front) when (e.kind) {
                Together.COOK -> props.pot(c, e.cx, e.y, s, t, e.step == 0, 0)
                Together.COFFEE -> props.jebena(c, e.cx, e.y, s, e.pour, e.b.pet.x)
                else -> {}
            } else when (e.kind) {
                Together.FOOTBALL -> props.ball(c, e.bx, e.by, s * 0.13f, e.spin, e.y)
                Together.SCUFFLE -> if (e.hidden) props.cloud(c, e.cx, e.y - s * 0.45f, s, t, e.a.pet.look.body, e.b.pet.look.body)
                else -> {}
            }
        }
    }

    private fun drawSnow() {
        val cl = town.lotOf(Place.CASTLE); val ir = town.lotOf(Place.ICE_RINK)
        if (ir.x1 < camX || cl.x0 > camX + vw) return
        fill.color = 0xEEFFFFFF.toInt()
        for (i in 0 until 50) {
            val x = cl.x0 + hash(i + 2000) * (ir.x1 - cl.x0) + sin(t * 0.8f + i) * 8f * dp + town.wind * 20f * dp
            val y = ((hash(i + 2100) * vh + t * (18f + 14f * hash(i + 2200)) * dp) % (G + 80f * dp))
            if (x < camX - 10f || x > camX + vw + 10f) continue
            c.drawCircle(x, y, (1.2f + hash(i + 2300) * 1.6f) * dp, fill)
        }
    }

    private fun drawLeaves(dt: Float) {
        val it = leaves.iterator()
        while (it.hasNext()) {
            val l = it.next()
            l.life += dt
            if (l.life >= l.max) { it.remove(); continue }
            l.x += l.vx * dt; l.y += l.vy * dt + sin(l.life * 5.7f) * 0.4f * dp
            l.vy = min(l.vy + 18f * dp * dt, 26f * dp)
            l.rot += l.vr * dt
            val a = if (l.max - l.life < 0.8f) (l.max - l.life) / 0.8f else 1f
            fill.color = alpha(l.color, a)
            c.save(); c.rotate(l.rot * 57f, l.x, l.y)
            r.set(l.x - 3.5f * dp, l.y - 1.8f * dp, l.x + 3.5f * dp, l.y + 1.8f * dp); c.drawOval(r, fill)
            c.restore()
        }
    }

    /** Little wooden signposts where one place meets the next, pointing both ways. */
    private fun signposts() {
        val base = G + 116f * dp
        for (i in 0 until town.lots.size - 1) {
            val a = town.lots[i]; val b = town.lots[i + 1]
            val x = a.x1
            if (x < camX - 80f * dp || x > camX + vw + 80f * dp) continue
            box(x - 2.5f * dp, base - 46f * dp, x + 2.5f * dp, base, 0xFFB07A55.toInt(), 1.5f * dp, 1.4f)
            text.textSize = 9f * dp
            arrowBoard(x, base - 40f * dp, "${a.place.emoji} ${a.place.label}", -1f, 0xFFF4D9B5.toInt())
            arrowBoard(x, base - 24f * dp, "${b.place.label} ${b.place.emoji}", 1f, 0xFFFFE9C2.toInt())
        }
    }

    private fun arrowBoard(x: Float, y: Float, label: String, dir: Float, color: Int) {
        val tw = text.measureText(label) + 14f * dp
        val h = 13f * dp
        val x0 = if (dir > 0) x - 4f * dp else x + 4f * dp
        val x1 = x0 + dir * tw
        path.reset(); path.moveTo(x0, y - h / 2f); path.lineTo(x1, y - h / 2f); path.lineTo(x1 + dir * 6f * dp, y); path.lineTo(x1, y + h / 2f); path.lineTo(x0, y + h / 2f); path.close()
        fill.color = color; c.drawPath(path, fill); ink(1.3f); c.drawPath(path, line)
        text.color = INK; c.drawText(label, (x0 + x1) / 2f, y + 3.2f * dp, text)
    }

    private fun drawForeground() {
        signposts()
        // sparse tufts and flowers in front, moving a bit faster than the street (1.25)
        val k = 1.25f
        val spacing = 150f * dp
        val bot = G + 80f * dp
        val shift = camX * (k - 1f)
        val first = floor((camX + shift) / spacing).toInt() - 1
        for (i in first..first + (vw / spacing).toInt() + 2) {
            val x = i * spacing + hash(i + 8000) * spacing * 0.7f - shift
            val y = bot + (vh - bot) * (0.15f + 0.5f * hash(i + 8100))
            val sw = swayAt(x, i)
            line.color = if (i % 3 == 0) 0xFF6DB05A.toInt() else 0xFF7FC06A.toInt(); line.strokeWidth = 2.4f * dp
            for (j in -2..2) {
                val h = (12f + 6f * hash(i * 5 + j + 8200)) * dp
                path.reset(); path.moveTo(x + j * 3f * dp, y); path.quadTo(x + j * 4f * dp, y - h * 0.6f, x + j * 6f * dp + sw * 4f * dp + 2f * dp, y - h); c.drawPath(path, line)
            }
            if (hash(i + 8300) > 0.6f) flowers(x + 10f * dp, x + 30f * dp, y, i)
        }
    }

    // ------------------------------------------------------------------
    // Light (after the tint)
    // ------------------------------------------------------------------

    private fun addDot(x: Float, y: Float, rad: Float, color: Int) {
        if (nDots >= dots.size / 4) return
        dots[nDots * 4] = x; dots[nDots * 4 + 1] = y; dots[nDots * 4 + 2] = rad; dots[nDots * 4 + 3] = Float.fromBits(color)
        nDots++
    }

    private fun drawGlows() {
        if (night <= 0.05f && nDots == 0) return
        val k = night
        // windows: a warm centre, an amber edge, and a soft halo
        for (i in 0 until nWins) {
            val l = wins[i * 4]; val tp = wins[i * 4 + 1]; val rr = wins[i * 4 + 2]; val bt = wins[i * 4 + 3]
            val cx = (l + rr) / 2f; val cy = (tp + bt) / 2f; val rad = max(rr - l, bt - tp)
            glow.shader = halo; glow.alpha = (255 * 0.6f * k).toInt()
            m.setScale(rad * 1.6f, rad * 1.6f); m.postTranslate(cx, cy); halo.setLocalMatrix(m)
            c.drawCircle(cx, cy, rad * 1.6f, glow)
            glow.shader = windowGlow; glow.alpha = (255 * k).toInt()
            m.setScale(rad * 0.75f, rad * 0.75f); m.postTranslate(cx, cy); windowGlow.setLocalMatrix(m)
            c.save(); r.set(l, tp, rr, bt); c.clipRect(r); c.drawRect(r, glow); c.restore()
        }
        // street lamps: globe, halo, a pool of light on the path
        for (i in 0 until nLamps) {
            val x = lamps[i * 2]; val y = lamps[i * 2 + 1]
            val flick = if (minute in (18f * 60f + 40f)..(18f * 60f + 41f)) (if (sin(t * 40f) > 0f) 1f else 0.3f) else 1f
            glow.shader = halo; glow.alpha = (255 * k * flick).toInt()
            m.setScale(30f * dp, 30f * dp); m.postTranslate(x, y); halo.setLocalMatrix(m)
            c.drawCircle(x, y, 30f * dp, glow)
            glow.shader = null
            fill.color = alpha(0xFFFFD66E.toInt(), 0.22f * k * flick)
            r.set(x - 46f * dp, G + 18f * dp, x + 46f * dp, G + 42f * dp); c.drawOval(r, fill)
            fill.color = alpha(0xFFFFD66E.toInt(), 0.08f * k * flick)
            path.reset(); path.moveTo(x - 5f * dp, y + 4f * dp); path.lineTo(x + 5f * dp, y + 4f * dp); path.lineTo(x + 40f * dp, G + 30f * dp); path.lineTo(x - 40f * dp, G + 30f * dp); path.close(); c.drawPath(path, fill)
            fill.color = alpha(0xFFFFF6D8.toInt(), k * flick); c.drawCircle(x, y, 4f * dp, fill)
        }
        glow.shader = null
        // little lights
        for (i in 0 until nDots) {
            val x = dots[i * 4]; val y = dots[i * 4 + 1]; val rad = dots[i * 4 + 2]; val col = dots[i * 4 + 3].toBits()
            val a = ((col ushr 24) and 255) / 255f
            if (rad > 8f * dp) {
                glow.shader = halo; glow.alpha = (255 * a * max(k, 0.3f)).toInt()
                m.setScale(rad, rad); m.postTranslate(x, y); halo.setLocalMatrix(m)
                c.drawCircle(x, y, rad, glow); glow.shader = null
            } else {
                fill.color = alpha(col or 0xFF000000.toInt(), 0.35f * max(k, 0.4f)); c.drawCircle(x, y, rad * 2.2f, fill)
                fill.color = alpha(col or 0xFF000000.toInt(), max(k, 0.5f)); c.drawCircle(x, y, rad * 0.7f, fill)
            }
        }
        // fireflies over the nature end of town and the hollow
        if (minute > 20 * 60 + 30 || minute < 4 * 60) for (lot in town.lots) {
            if (lot.place != Place.POND && lot.place != Place.WOODS && lot.place != Place.CABIN && lot.place != Place.HOLLOW && lot.place != Place.OBSERVATORY) continue
            if (lot.x1 < camX || lot.x0 > camX + vw) continue
            for (i in 0 until 10) {
                val seed = lot.place.ordinal * 40 + i
                val x = lot.x0 + hash(seed) * lot.w + sin(t * 0.4f + i) * 18f * dp
                val y = G - 10f * dp - hash(seed + 7) * 60f * dp + sin(t * 0.7f + i * 2f) * 8f * dp
                val blink = ((sin(t * PI.toFloat() + hash(seed + 9) * 6f) + 1f) / 2f).let { it * it }
                fill.color = alpha(0xFFD8F56A.toInt(), 0.3f * blink); c.drawCircle(x, y, 6f * dp, fill)
                fill.color = alpha(0xFFFFF6A8.toInt(), blink); c.drawCircle(x, y, 1.6f * dp, fill)
            }
        }
        // the studio's searchlights sweep the evening sky
        val st = town.lotOf(Place.STUDIO)
        if (night > 0.4f && minute > 19 * 60 && st.x1 > camX - 300f * dp && st.x0 < camX + vw + 300f * dp) {
            for (s in intArrayOf(-1, 1)) {
                val bx = st.cx + s * 60f * dp; val by = G - 118f * dp
                val a = s * (0.35f + 0.25f * sin(t * 0.5f + s))
                fill.color = alpha(0xFFFFF6D8.toInt(), 0.10f * night)
                path.reset(); path.moveTo(bx - 4f * dp, by); path.lineTo(bx + 4f * dp, by)
                path.lineTo(bx + sin(a) * 420f * dp + 30f * dp, by - cos(a) * 420f * dp); path.lineTo(bx + sin(a) * 420f * dp - 30f * dp, by - cos(a) * 420f * dp); path.close()
                c.drawPath(path, fill)
            }
        }
    }

    // ------------------------------------------------------------------
    // Words
    // ------------------------------------------------------------------

    private fun speech(f: Folk, s: Say) {
        val p = f.pet
        text.textSize = 11.5f * dp
        if (s.lines == null) {
            val maxW = 150f * dp
            val words = s.text.split(' ')
            val out = ArrayList<String>(); var cur = ""
            for (wd in words) {
                val tryS = if (cur.isEmpty()) wd else "$cur $wd"
                if (text.measureText(tryS) > maxW && cur.isNotEmpty()) { out.add(cur); cur = wd } else cur = tryS
            }
            if (cur.isNotEmpty()) out.add(cur)
            val lines = if (out.size > 3) out.take(3).toMutableList().also { it[2] = it[2] + "…" } else out
            s.lines = lines
            s.bw = lines.maxOf { text.measureText(it) }
        }
        val lines = s.lines!!
        val pop = (s.t / 0.18f).coerceAtMost(1f)
        val out = if (s.dur - s.t < 0.25f) ((s.dur - s.t) / 0.25f).coerceAtLeast(0f) else 1f
        val k = (if (pop < 1f) 0.6f + 0.4f * pop else 1f) * out
        if (k <= 0.02f) return
        val lh = 14f * dp
        val bw = s.bw + 18f * dp; val bh = lines.size * lh + 10f * dp
        val hx = p.x; val top = p.y - p.size * 1.08f - 12f * dp
        val bx = hx.coerceIn(camX + bw / 2f + 6f * dp, camX + vw - bw / 2f - 6f * dp)
        c.save(); c.scale(k, k, hx, top)
        r.set(bx - bw / 2f, top - bh, bx + bw / 2f, top)
        fill.color = 0x26000000; c.save(); c.translate(1.5f * dp, 2f * dp); c.drawRoundRect(r, 12f * dp, 12f * dp, fill); c.restore()
        fill.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(r, 12f * dp, 12f * dp, fill)
        path.reset(); path.moveTo(hx - 6f * dp, top - 1f); path.lineTo(hx, top + 7f * dp); path.lineTo(hx + 6f * dp, top - 1f); path.close(); c.drawPath(path, fill)
        ink(1.6f); c.drawRoundRect(r, 12f * dp, 12f * dp, line)
        path.reset(); path.moveTo(hx - 6f * dp, top); path.lineTo(hx, top + 7f * dp); path.lineTo(hx + 6f * dp, top); c.drawPath(path, line)
        fill.color = 0xFFFFFFFF.toInt(); c.drawRect(hx - 5f * dp, top - 2.2f * dp, hx + 5f * dp, top + 0.6f * dp, fill)
        text.color = INK
        for ((i, ln) in lines.withIndex()) c.drawText(ln, bx, top - bh + 5f * dp + lh * (i + 0.78f), text)
        c.restore()
    }

    private fun nameTag(f: Folk) {
        if (f.say != null) return
        val p = f.pet
        text.textSize = 11f * dp
        val label = f.name
        val tw = text.measureText(label) + 16f * dp
        val y = p.y - p.size * 1.08f - 8f * dp
        r.set(p.x - tw / 2f, y - 18f * dp, p.x + tw / 2f, y)
        fill.color = 0xEE2B2235.toInt(); c.drawRoundRect(r, 9f * dp, 9f * dp, fill)
        text.color = 0xFFFFFFFF.toInt(); c.drawText(label, p.x, y - 5f * dp, text)
    }
}
