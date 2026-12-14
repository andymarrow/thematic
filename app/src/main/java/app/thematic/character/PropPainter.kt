package app.thematic.character

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Little hand-held items, drawn in character units around (cx, cy). */
object PropPainter {
    /**
     * Pens and scratch shapes. Each thread gets its own: the screen draws on the main thread while still
     * pictures (faces, memories, share cards) are drawn in the background, and two threads changing one
     * shape at once crash the whole app inside Android's drawing code.
     */
    private class Kit {
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bmp = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val r = RectF()
        val src = Rect()
        val p = Path()
    }
    private val kits = object : ThreadLocal<Kit>() { override fun initialValue() = Kit() }
    private val fill: Paint get() = kits.get()!!.fill
    private val line: Paint get() = kits.get()!!.line
    private val text: Paint get() = kits.get()!!.text
    private val bmp: Paint get() = kits.get()!!.bmp
    private val r: RectF get() = kits.get()!!.r
    private val src: Rect get() = kits.get()!!.src
    private val p: Path get() = kits.get()!!.p

    @Volatile var typeface: Typeface? = null

    fun draw(
        c: Canvas, prop: Prop, cx: Float, cy: Float, s: Float, tint: Int, icon: Bitmap?, label: String?,
        time: Float, facing: Float, ink: Int, ow: Float, aa: Boolean, unitPx: Float,
    ) {
        fill.isAntiAlias = aa; line.isAntiAlias = aa
        val save = c.save()
        c.translate(cx, cy)
        if (facing < 0f) c.scale(-1f, 1f)
        c.scale(s, s) // now 1 = prop size, centred on 0,0
        val w = ow / s
        line.strokeWidth = w
        line.color = ink
        when (prop) {
            Prop.NONE -> {}
            Prop.CAMERA -> camera(c, tint, icon, w)
            Prop.LETTER -> letter(c, tint, icon, w)
            Prop.HEART -> heart(c, 0f, 0f, 0.5f, if (tint != 0) tint else 0xFFFF4D6D.toInt(), true)
            Prop.POPCORN -> popcorn(c)
            Prop.PLUG -> plug(c, time)
            Prop.BATTERY -> battery(c, tint, time)
            Prop.BINOCULARS -> binoculars(c)
            Prop.PHONE -> phone(c, tint, icon)
            Prop.CONTROLLER -> controller(c, tint)
            Prop.BAG -> bag(c, tint)
            Prop.COFFEE -> coffee(c, time)
            Prop.BOOK -> book(c, tint)
            Prop.MAGNIFIER -> magnifier(c)
            Prop.PENCIL -> pencil(c)
            Prop.FISH -> fish(c)
            Prop.CARROT -> carrot(c)
            Prop.COOKIE -> cookie(c)
            Prop.ONIGIRI -> onigiri(c)
            Prop.STRAWBERRY -> strawberry(c)
            Prop.ICECREAM -> icecream(c)
            Prop.YARN -> yarn(c, tint)
            Prop.SIGN -> sign(c, label ?: "hi!", icon, unitPx * s)
            Prop.SPARKLE -> sparkle(c, if (tint != 0) tint else 0xFFFF9B54.toInt(), time)
            Prop.MUSIC -> note(c, tint)
            Prop.MAP -> map(c)
            Prop.CALENDAR -> calendar(c, tint)
            Prop.WRENCH -> wrench(c)
            Prop.COIN -> coin(c, time)
            Prop.PAINT -> palette(c)
            Prop.ALARM -> alarm(c, time)
            Prop.UMBRELLA -> umbrella(c, tint)
            Prop.FLAG -> flag(c, tint, time)
            Prop.BALL -> football(c, time)
            Prop.HOOPBALL -> hoopball(c, time)
            Prop.MIC -> mic(c)
            Prop.BRIEFCASE -> briefcase(c)
        }
        if (prop != Prop.NONE && prop != Prop.SIGN && prop != Prop.HEART && prop != Prop.SPARKLE) {
            // outline the main silhouette for sticker / line styles
        }
        c.restoreToCount(save)
    }

    private fun stroke(c: Canvas, path: Path) = c.drawPath(path, line)

    private fun rr(c: Canvas, l: Float, t: Float, rgt: Float, b: Float, rad: Float, col: Int, outline: Boolean = true) {
        r.set(l, t, rgt, b)
        fill.color = col
        c.drawRoundRect(r, rad, rad, fill)
        if (outline) c.drawRoundRect(r, rad, rad, line)
    }

    private fun circ(c: Canvas, x: Float, y: Float, rad: Float, col: Int, outline: Boolean = true) {
        fill.color = col
        c.drawCircle(x, y, rad, fill)
        if (outline) c.drawCircle(x, y, rad, line)
    }

    private fun drawIcon(c: Canvas, icon: Bitmap, l: Float, t: Float, rgt: Float, b: Float, round: Float) {
        r.set(l, t, rgt, b)
        src.set(0, 0, icon.width, icon.height)
        val s = c.save()
        p.reset(); p.addRoundRect(r, round, round, Path.Direction.CW)
        c.clipPath(p)
        c.drawBitmap(icon, src, r, bmp)
        c.restoreToCount(s)
    }

    private fun camera(c: Canvas, tint: Int, icon: Bitmap?, w: Float) {
        val body = if (tint != 0) tint else 0xFF4A4060.toInt()
        rr(c, -0.5f, -0.32f, 0.5f, 0.36f, 0.12f, body)
        rr(c, -0.22f, -0.44f, 0.04f, -0.3f, 0.05f, Colors.darken(body, 0.2f))
        circ(c, 0f, 0.03f, 0.25f, 0xFFFFFFFF.toInt())
        circ(c, 0f, 0.03f, 0.15f, 0xFF2B2235.toInt(), false)
        fill.color = 0xCCFFFFFF.toInt(); c.drawCircle(0.05f, -0.03f, 0.05f, fill)
        circ(c, 0.36f, -0.2f, 0.05f, 0xFFFFE27A.toInt(), false)
    }

    private fun letter(c: Canvas, tint: Int, icon: Bitmap?, w: Float) {
        rr(c, -0.52f, -0.34f, 0.52f, 0.34f, 0.06f, 0xFFFFFFFF.toInt())
        p.reset(); p.moveTo(-0.5f, -0.3f); p.lineTo(0f, 0.06f); p.lineTo(0.5f, -0.3f); stroke(c, p)
        if (icon != null) {
            circ(c, 0f, 0.06f, 0.2f, 0xFFFFFFFF.toInt())
            drawIcon(c, icon, -0.16f, -0.1f, 0.16f, 0.22f, 0.08f)
        } else {
            heart(c, 0f, 0.08f, 0.16f, if (tint != 0) tint else 0xFFFF4D6D.toInt(), true)
        }
    }

    fun heart(c: Canvas, x: Float, y: Float, s: Float, col: Int, outline: Boolean) {
        p.reset()
        p.moveTo(x, y + s * 0.8f)
        p.cubicTo(x - s * 1.4f, y - s * 0.1f, x - s * 0.6f, y - s * 1.05f, x, y - s * 0.35f)
        p.cubicTo(x + s * 0.6f, y - s * 1.05f, x + s * 1.4f, y - s * 0.1f, x, y + s * 0.8f)
        p.close()
        fill.color = col
        c.drawPath(p, fill)
        if (outline) c.drawPath(p, line)
        fill.color = 0xAAFFFFFF.toInt()
        c.drawCircle(x - s * 0.38f, y - s * 0.38f, s * 0.14f, fill)
    }

    private fun popcorn(c: Canvas) {
        for ((i, x) in floatArrayOf(-0.25f, 0f, 0.25f, -0.12f, 0.12f).withIndex()) {
            circ(c, x, -0.3f - (if (i > 2) 0.14f else 0f), 0.15f, 0xFFFFF6D8.toInt())
        }
        p.reset(); p.moveTo(-0.4f, -0.24f); p.lineTo(0.4f, -0.24f); p.lineTo(0.3f, 0.48f); p.lineTo(-0.3f, 0.48f); p.close()
        fill.color = 0xFFFFFFFF.toInt(); c.drawPath(p, fill)
        val s = c.save(); c.clipPath(p)
        fill.color = 0xFFFF5A6E.toInt()
        for (x in floatArrayOf(-0.32f, -0.04f, 0.24f)) { r.set(x, -0.3f, x + 0.13f, 0.6f); c.drawRect(r, fill) }
        c.restoreToCount(s)
        stroke(c, p)
    }

    private fun plug(c: Canvas, time: Float) {
        // cable goes up and out of frame towards the battery icon
        val cable = Path()
        cable.moveTo(0f, -0.2f)
        cable.cubicTo(0.1f, -0.8f, -0.4f, -1.2f, 0.1f + sin(time * 3f) * 0.05f, -2.4f)
        val lw = line.strokeWidth
        line.strokeWidth = 0.14f; line.color = 0xFF2B2235.toInt(); c.drawPath(cable, line)
        line.strokeWidth = 0.08f; line.color = 0xFFF5F5F5.toInt(); c.drawPath(cable, line)
        line.strokeWidth = lw; line.color = 0xFF2B2235.toInt()
        rr(c, -0.2f, -0.2f, 0.2f, 0.25f, 0.06f, 0xFFF5F5F5.toInt())
        rr(c, -0.13f, 0.25f, -0.06f, 0.42f, 0.02f, 0xFFFFC93C.toInt())
        rr(c, 0.06f, 0.25f, 0.13f, 0.42f, 0.02f, 0xFFFFC93C.toInt())
        bolt(c, 0f, 0.02f, 0.12f)
    }

    private fun bolt(c: Canvas, x: Float, y: Float, s: Float) {
        p.reset()
        p.moveTo(x + s * 0.2f, y - s); p.lineTo(x - s * 0.5f, y + s * 0.1f); p.lineTo(x, y + s * 0.1f)
        p.lineTo(x - s * 0.2f, y + s); p.lineTo(x + s * 0.5f, y - s * 0.1f); p.lineTo(x, y - s * 0.1f); p.close()
        fill.color = 0xFFFFC93C.toInt(); c.drawPath(p, fill)
    }

    private fun battery(c: Canvas, tint: Int, time: Float) {
        rr(c, -0.28f, -0.4f, 0.28f, 0.45f, 0.08f, 0xFFFFFFFF.toInt())
        rr(c, -0.1f, -0.5f, 0.1f, -0.4f, 0.03f, 0xFFFFFFFF.toInt())
        val lvl = if (tint != 0) 0.3f else 0.8f
        fill.color = if (tint != 0) tint else 0xFF7ED37F.toInt()
        r.set(-0.2f, 0.37f - 0.7f * lvl, 0.2f, 0.37f); c.drawRoundRect(r, 0.04f, 0.04f, fill)
    }

    private fun binoculars(c: Canvas) {
        rr(c, -0.42f, -0.3f, -0.06f, 0.3f, 0.12f, 0xFF4A4060.toInt())
        rr(c, 0.06f, -0.3f, 0.42f, 0.3f, 0.12f, 0xFF4A4060.toInt())
        rr(c, -0.1f, -0.15f, 0.1f, 0.05f, 0.04f, 0xFF4A4060.toInt())
        circ(c, -0.24f, 0.26f, 0.15f, 0xFF8FD3FF.toInt())
        circ(c, 0.24f, 0.26f, 0.15f, 0xFF8FD3FF.toInt())
    }

    private fun phone(c: Canvas, tint: Int, icon: Bitmap?) {
        rr(c, -0.3f, -0.5f, 0.3f, 0.5f, 0.1f, 0xFF2B2235.toInt())
        rr(c, -0.24f, -0.42f, 0.24f, 0.42f, 0.06f, if (tint != 0) tint else 0xFF8FD3FF.toInt(), false)
        if (icon != null) drawIcon(c, icon, -0.17f, -0.17f, 0.17f, 0.17f, 0.06f)
    }

    private fun controller(c: Canvas, tint: Int) {
        rr(c, -0.55f, -0.25f, 0.55f, 0.28f, 0.22f, if (tint != 0) tint else 0xFF9C7BF0.toInt())
        fill.color = 0xFF2B2235.toInt()
        r.set(-0.38f, -0.04f, -0.18f, 0.04f); c.drawRect(r, fill)
        r.set(-0.32f, -0.1f, -0.24f, 0.1f); c.drawRect(r, fill)
        circ(c, 0.25f, -0.06f, 0.06f, 0xFFFF5A6E.toInt(), false)
        circ(c, 0.37f, 0.06f, 0.06f, 0xFFFFC93C.toInt(), false)
    }

    private fun bag(c: Canvas, tint: Int) {
        p.reset(); p.moveTo(-0.18f, -0.24f); p.cubicTo(-0.18f, -0.6f, 0.18f, -0.6f, 0.18f, -0.24f); stroke(c, p)
        rr(c, -0.4f, -0.26f, 0.4f, 0.48f, 0.08f, if (tint != 0) tint else 0xFFFFA94D.toInt())
    }

    private fun coffee(c: Canvas, time: Float) {
        p.reset(); p.addCircle(0.36f, 0.05f, 0.14f, Path.Direction.CW); stroke(c, p)
        rr(c, -0.34f, -0.24f, 0.34f, 0.44f, 0.1f, 0xFFFFFFFF.toInt())
        fill.color = 0xFFA9744F.toInt(); r.set(-0.26f, -0.18f, 0.26f, -0.06f); c.drawRoundRect(r, 0.04f, 0.04f, fill)
        val lw = line.strokeWidth
        line.strokeWidth = 0.05f; line.color = 0x88B0A0A0.toInt()
        for (i in 0..1) {
            val x = -0.1f + i * 0.2f
            p.reset(); p.moveTo(x, -0.3f)
            p.quadTo(x + 0.08f * sin(time * 4f + i), -0.42f, x, -0.55f)
            stroke(c, p)
        }
        line.strokeWidth = lw; line.color = 0xFF2B2235.toInt()
    }

    private fun book(c: Canvas, tint: Int) {
        val col = if (tint != 0) tint else 0xFF7FB2FF.toInt()
        p.reset(); p.moveTo(0f, -0.25f); p.lineTo(-0.5f, -0.35f); p.lineTo(-0.5f, 0.3f); p.lineTo(0f, 0.4f); p.close()
        fill.color = 0xFFFFFFFF.toInt(); c.drawPath(p, fill); stroke(c, p)
        p.reset(); p.moveTo(0f, -0.25f); p.lineTo(0.5f, -0.35f); p.lineTo(0.5f, 0.3f); p.lineTo(0f, 0.4f); p.close()
        fill.color = 0xFFFFFFFF.toInt(); c.drawPath(p, fill); stroke(c, p)
        fill.color = col
        r.set(-0.4f, -0.15f, -0.1f, -0.1f); c.drawRect(r, fill)
        r.set(0.1f, -0.15f, 0.4f, -0.1f); c.drawRect(r, fill)
    }

    private fun magnifier(c: Canvas) {
        val lw = line.strokeWidth
        line.strokeWidth = 0.14f; c.drawLine(0.18f, 0.18f, 0.45f, 0.45f, line); line.strokeWidth = lw
        circ(c, -0.06f, -0.06f, 0.32f, 0xCC8FD3FF.toInt())
        fill.color = 0xAAFFFFFF.toInt(); c.drawCircle(-0.16f, -0.16f, 0.08f, fill)
    }

    private fun pencil(c: Canvas) {
        c.save(); c.rotate(-40f)
        rr(c, -0.1f, -0.5f, 0.1f, 0.3f, 0.03f, 0xFFFFC93C.toInt())
        p.reset(); p.moveTo(-0.1f, 0.3f); p.lineTo(0.1f, 0.3f); p.lineTo(0f, 0.52f); p.close()
        fill.color = 0xFFF6D6B0.toInt(); c.drawPath(p, fill); stroke(c, p)
        rr(c, -0.1f, -0.58f, 0.1f, -0.48f, 0.03f, 0xFFFF8FA3.toInt())
        c.restore()
    }

    private fun fish(c: Canvas) {
        p.reset()
        p.moveTo(-0.45f, 0f)
        p.quadTo(-0.1f, -0.36f, 0.25f, 0f)
        p.quadTo(-0.1f, 0.36f, -0.45f, 0f)
        p.close()
        p.moveTo(0.2f, 0f); p.lineTo(0.48f, -0.22f); p.lineTo(0.48f, 0.22f); p.close()
        fill.color = 0xFF8FC9FF.toInt(); c.drawPath(p, fill); stroke(c, p)
        circ(c, -0.26f, -0.04f, 0.04f, 0xFF2B2235.toInt(), false)
    }

    private fun carrot(c: Canvas) {
        c.save(); c.rotate(-30f)
        p.reset(); p.moveTo(-0.16f, -0.3f); p.lineTo(0.16f, -0.3f); p.lineTo(0f, 0.5f); p.close()
        fill.color = 0xFFFF9A3C.toInt(); c.drawPath(p, fill); stroke(c, p)
        for (a in floatArrayOf(-25f, 0f, 25f)) {
            c.save(); c.rotate(a, 0f, -0.3f)
            rr(c, -0.04f, -0.56f, 0.04f, -0.3f, 0.04f, 0xFF6CC86A.toInt())
            c.restore()
        }
        c.restore()
    }

    private fun cookie(c: Canvas) {
        circ(c, 0f, 0f, 0.4f, 0xFFE0A86B.toInt())
        fill.color = 0xFF6B4A3A.toInt()
        for ((x, y) in listOf(-0.15f to -0.12f, 0.14f to -0.05f, -0.02f to 0.17f, 0.18f to 0.18f, -0.2f to 0.12f)) c.drawCircle(x, y, 0.05f, fill)
    }

    private fun onigiri(c: Canvas) {
        p.reset()
        p.moveTo(0f, -0.45f)
        p.cubicTo(0.18f, -0.45f, 0.5f, 0.2f, 0.42f, 0.32f)
        p.cubicTo(0.3f, 0.45f, -0.3f, 0.45f, -0.42f, 0.32f)
        p.cubicTo(-0.5f, 0.2f, -0.18f, -0.45f, 0f, -0.45f)
        p.close()
        fill.color = 0xFFFFFFFF.toInt(); c.drawPath(p, fill); stroke(c, p)
        rr(c, -0.2f, 0.08f, 0.2f, 0.4f, 0.03f, 0xFF2E4A3A.toInt(), false)
    }

    private fun strawberry(c: Canvas) {
        p.reset(); p.moveTo(-0.36f, -0.2f); p.quadTo(0f, -0.38f, 0.36f, -0.2f); p.quadTo(0.3f, 0.3f, 0f, 0.48f); p.quadTo(-0.3f, 0.3f, -0.36f, -0.2f); p.close()
        fill.color = 0xFFFF5A6E.toInt(); c.drawPath(p, fill); stroke(c, p)
        fill.color = 0xFFFFF1A8.toInt()
        for ((x, y) in listOf(-0.15f to -0.05f, 0.12f to -0.08f, 0f to 0.12f, -0.12f to 0.22f, 0.13f to 0.2f)) c.drawCircle(x, y, 0.03f, fill)
        p.reset(); p.moveTo(-0.22f, -0.24f); p.lineTo(-0.08f, -0.3f); p.lineTo(0f, -0.42f); p.lineTo(0.08f, -0.3f); p.lineTo(0.22f, -0.24f); p.lineTo(0f, -0.2f); p.close()
        fill.color = 0xFF6CC86A.toInt(); c.drawPath(p, fill)
    }

    private fun icecream(c: Canvas) {
        p.reset(); p.moveTo(-0.26f, -0.02f); p.lineTo(0.26f, -0.02f); p.lineTo(0f, 0.52f); p.close()
        fill.color = 0xFFE7B57A.toInt(); c.drawPath(p, fill); stroke(c, p)
        circ(c, 0f, -0.18f, 0.27f, 0xFFFFB5C8.toInt())
        circ(c, 0f, -0.45f, 0.07f, 0xFFFF4D6D.toInt())
    }

    private fun yarn(c: Canvas, tint: Int) {
        val col = if (tint != 0) tint else 0xFFFF8FA3.toInt()
        circ(c, 0f, 0f, 0.38f, col)
        val lw = line.strokeWidth; line.strokeWidth = lw * 0.7f
        line.color = Colors.darken(col, 0.25f)
        for (i in 0..2) { r.set(-0.38f + i * 0.12f, -0.38f, 0.5f, 0.38f + i * 0.05f); c.drawArc(r, 110f, 120f, false, line) }
        line.strokeWidth = lw; line.color = 0xFF2B2235.toInt()
        p.reset(); p.moveTo(0.3f, 0.25f); p.quadTo(0.6f, 0.5f, 0.75f, 0.3f); stroke(c, p)
    }

    private fun sign(c: Canvas, label: String, icon: Bitmap?, pxPerUnit: Float) {
        val lw = line.strokeWidth
        line.strokeWidth = 0.09f; line.color = 0xFFA9744F.toInt(); c.drawLine(0f, 0.1f, 0f, 0.75f, line)
        line.strokeWidth = lw; line.color = 0xFF2B2235.toInt()
        val words = label.length
        val half = (0.28f + words * 0.07f).coerceIn(0.5f, 1.25f)
        rr(c, -half, -0.62f, half, 0.12f, 0.12f, 0xFFFFFBF2.toInt())
        if (icon != null) drawIcon(c, icon, -half + 0.1f, -0.5f, -half + 0.6f, 0f, 0.12f)
        val tx = if (icon != null) 0.25f else 0f
        // draw text in pixel space so glyphs stay crisp
        val s = c.save()
        val k = pxPerUnit.coerceAtLeast(1f)
        c.scale(1f / k, 1f / k)
        text.color = 0xFF2B2235.toInt()
        text.typeface = typeface ?: text.typeface
        text.textSize = 0.34f * k
        c.drawText(label, tx * k, -0.13f * k, text)
        c.restoreToCount(s)
    }

    fun sparkle(c: Canvas, col: Int, time: Float) {
        val pulse = 1f + 0.12f * sin(time * 6f)
        p.reset()
        val n = 4
        for (i in 0 until n * 2) {
            val rad = (if (i % 2 == 0) 0.5f else 0.14f) * pulse
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / n
            val x = cos(a) * rad; val y = sin(a) * rad
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        fill.color = col; c.drawPath(p, fill); c.drawPath(p, line)
    }

    private fun note(c: Canvas, tint: Int) {
        val col = if (tint != 0) tint else 0xFF9C7BF0.toInt()
        circ(c, -0.18f, 0.3f, 0.16f, col)
        val lw = line.strokeWidth
        line.strokeWidth = 0.08f; line.color = col
        c.drawLine(-0.04f, 0.28f, -0.04f, -0.42f, line)
        p.reset(); p.moveTo(-0.04f, -0.42f); p.quadTo(0.3f, -0.3f, 0.32f, -0.05f); c.drawPath(p, line)
        line.strokeWidth = lw; line.color = 0xFF2B2235.toInt()
    }

    private fun map(c: Canvas) {
        p.reset(); p.moveTo(-0.5f, -0.3f); p.lineTo(-0.17f, -0.4f); p.lineTo(0.17f, -0.3f); p.lineTo(0.5f, -0.4f)
        p.lineTo(0.5f, 0.35f); p.lineTo(0.17f, 0.45f); p.lineTo(-0.17f, 0.35f); p.lineTo(-0.5f, 0.45f); p.close()
        fill.color = 0xFFEAF6D8.toInt(); c.drawPath(p, fill); stroke(c, p)
        p.reset(); p.moveTo(0.05f, 0.1f); p.cubicTo(-0.18f, -0.15f, -0.05f, -0.32f, 0.05f, -0.32f); p.cubicTo(0.15f, -0.32f, 0.28f, -0.15f, 0.05f, 0.1f); p.close()
        fill.color = 0xFFFF5A6E.toInt(); c.drawPath(p, fill)
        circ(c, 0.05f, -0.18f, 0.05f, 0xFFFFFFFF.toInt(), false)
    }

    private fun calendar(c: Canvas, tint: Int) {
        rr(c, -0.42f, -0.36f, 0.42f, 0.42f, 0.08f, 0xFFFFFFFF.toInt())
        rr(c, -0.42f, -0.36f, 0.42f, -0.12f, 0.08f, if (tint != 0) tint else 0xFFFF5A6E.toInt())
        fill.color = 0xFF2B2235.toInt()
        for (i in 0..2) for (j in 0..1) c.drawCircle(-0.22f + i * 0.22f, 0.04f + j * 0.18f, 0.04f, fill)
    }

    private fun wrench(c: Canvas) {
        c.save(); c.rotate(45f)
        rr(c, -0.07f, -0.2f, 0.07f, 0.5f, 0.06f, 0xFFB8C2D6.toInt())
        circ(c, 0f, -0.32f, 0.18f, 0xFFB8C2D6.toInt())
        fill.color = 0xFFFFFFFF.toInt(); r.set(-0.06f, -0.52f, 0.06f, -0.3f); c.drawRect(r, fill)
        c.restore()
    }

    private fun football(c: Canvas, time: Float) {
        c.save(); c.rotate(time * 40f % 360f)
        circ(c, 0f, 0f, 0.42f, 0xFFFFFFFF.toInt())
        // a pentagon in the middle and five patches peeking round the edge
        fill.color = 0xFF2B2235.toInt()
        p.reset()
        for (i in 0 until 5) {
            val a = (-PI / 2 + i * 2 * PI / 5).toFloat()
            val x = cos(a) * 0.15f; val y = sin(a) * 0.15f
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close(); c.drawPath(p, fill)
        for (i in 0 until 5) {
            val a = (PI / 2 + i * 2 * PI / 5).toFloat()
            c.drawCircle(cos(a) * 0.37f, sin(a) * 0.37f, 0.085f, fill)
        }
        c.restore()
    }

    private fun hoopball(c: Canvas, time: Float) {
        c.save(); c.rotate(time * 60f % 360f)
        circ(c, 0f, 0f, 0.42f, 0xFFF08A2B.toInt())
        val old = line.strokeWidth
        line.strokeWidth = old * 0.7f
        c.drawLine(-0.42f, 0f, 0.42f, 0f, line); c.drawLine(0f, -0.42f, 0f, 0.42f, line)
        r.set(-0.62f, -0.36f, -0.12f, 0.36f); c.drawArc(r, -60f, 120f, false, line)
        r.set(0.12f, -0.36f, 0.62f, 0.36f); c.drawArc(r, 120f, 120f, false, line)
        line.strokeWidth = old
        c.restore()
    }

    private fun mic(c: Canvas) {
        c.save(); c.rotate(-20f)
        rr(c, -0.08f, -0.05f, 0.08f, 0.5f, 0.07f, 0xFF2B2235.toInt())
        circ(c, 0f, -0.2f, 0.2f, 0xFFC9CED8.toInt())
        line.strokeWidth *= 0.6f
        c.drawLine(-0.13f, -0.24f, 0.13f, -0.24f, line); c.drawLine(-0.11f, -0.14f, 0.11f, -0.14f, line)
        line.strokeWidth /= 0.6f
        c.restore()
    }

    private fun briefcase(c: Canvas) {
        fill.color = 0x00000000
        r.set(-0.14f, -0.38f, 0.14f, -0.18f); c.drawRoundRect(r, 0.06f, 0.06f, line)
        rr(c, -0.46f, -0.24f, 0.46f, 0.3f, 0.07f, 0xFF7A4A2E.toInt())
        rr(c, -0.07f, -0.06f, 0.07f, 0.06f, 0.02f, 0xFFFFC93C.toInt())
    }

    private fun coin(c: Canvas, time: Float) {
        val sx = cos(time * 3f).let { if (kotlin.math.abs(it) < 0.15f) 0.15f else kotlin.math.abs(it) }
        c.save(); c.scale(sx, 1f)
        circ(c, 0f, 0f, 0.4f, 0xFFFFC93C.toInt())
        circ(c, 0f, 0f, 0.27f, 0xFFFFDD72.toInt(), false)
        c.restore()
    }

    private fun palette(c: Canvas) {
        p.reset(); r.set(-0.5f, -0.38f, 0.5f, 0.38f); p.addOval(r, Path.Direction.CW)
        fill.color = 0xFFF6D6B0.toInt(); c.drawPath(p, fill); stroke(c, p)
        for ((i, col) in intArrayOf(0xFFFF5A6E.toInt(), 0xFFFFC93C.toInt(), 0xFF7ED37F.toInt(), 0xFF7FB2FF.toInt()).withIndex()) {
            circ(c, -0.28f + i * 0.17f, -0.12f + (i % 2) * 0.12f, 0.07f, col, false)
        }
    }

    private fun alarm(c: Canvas, time: Float) {
        val shake = sin(time * 30f) * 6f
        c.save(); c.rotate(shake)
        circ(c, -0.26f, -0.32f, 0.12f, 0xFFFF5A6E.toInt())
        circ(c, 0.26f, -0.32f, 0.12f, 0xFFFF5A6E.toInt())
        circ(c, 0f, 0.02f, 0.38f, 0xFFFFFFFF.toInt())
        c.drawLine(0f, 0.02f, 0f, -0.18f, line); c.drawLine(0f, 0.02f, 0.14f, 0.08f, line)
        c.restore()
    }

    private fun umbrella(c: Canvas, tint: Int) {
        val lw = line.strokeWidth
        c.drawLine(0f, -0.3f, 0f, 0.5f, line)
        p.reset(); r.set(-0.6f, -0.62f, 0.6f, 0.0f); p.addArc(r, 180f, 180f); p.close()
        fill.color = if (tint != 0) tint else 0xFF7FB2FF.toInt(); c.drawPath(p, fill); stroke(c, p)
        line.strokeWidth = lw
    }

    private fun flag(c: Canvas, tint: Int, time: Float) {
        c.drawLine(-0.3f, -0.6f, -0.3f, 0.5f, line)
        p.reset(); p.moveTo(-0.3f, -0.6f)
        p.quadTo(0f, -0.7f + sin(time * 5f) * 0.06f, 0.4f, -0.55f)
        p.lineTo(0.4f, -0.15f)
        p.quadTo(0f, -0.25f + sin(time * 5f + 1f) * 0.06f, -0.3f, -0.2f)
        p.close()
        fill.color = if (tint != 0) tint else 0xFFFF5A6E.toInt(); c.drawPath(p, fill); stroke(c, p)
    }
}
