package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.character.PropPainter
import app.thematic.character.Prop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class FxKind { HEART, NOTE, Z, SPARK, STAR, BOLT, CONFETTI, PUFF, EXCLAIM, QUESTION, FLASH, CRUMB, SNOW, DOTS, FOOD, TEAR, BUBBLE, BALLOON, FLOWER, POOF, RING }

class Particle {
    var kind = FxKind.HEART
    var x = 0f; var y = 0f; var vx = 0f; var vy = 0f
    var life = 0f; var max = 1f
    var size = 10f
    var rot = 0f; var vr = 0f
    var color = 0
    var gravity = 0f
    var prop = Prop.NONE
    var target: Pet? = null
    val alive get() = life < max
}

/** A small speech bubble that pops above a character's head. */
class Bubble(
    var prop: Prop = Prop.NONE,
    var icon: Bitmap? = null,
    var text: String? = null,
    var tint: Int = 0,
    var life: Float = 0f,
    var max: Float = 3f,
)

/** Particles + bubbles. Everything is drawn in screen pixels. */
class Fx {
    private val items = ArrayList<Particle>()
    private val spare = ArrayList<Particle>()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val path = Path()
    private val rect = RectF()
    var typeface: Typeface? = null
        set(v) { field = v; if (v != null) text.typeface = v }

    val active get() = items.isNotEmpty()

    /** Particles follow the characters' size: tiny friends get tiny hearts (absolute sizes use [d]). */
    var scale = 1f
    fun d(px: Float) = px * scale

    fun spawn(kind: FxKind, x: Float, y: Float, size: Float, init: Particle.() -> Unit = {}): Particle {
        val p = if (spare.isNotEmpty()) spare.removeAt(spare.size - 1) else Particle()
        p.kind = kind; p.x = x; p.y = y; p.vx = 0f; p.vy = 0f; p.life = 0f; p.max = 1.2f
        p.size = size; p.rot = 0f; p.vr = 0f; p.color = 0; p.gravity = 0f; p.prop = Prop.NONE; p.target = null
        p.init()
        items.add(p)
        return p
    }

    fun burst(kind: FxKind, x: Float, y: Float, size: Float, n: Int, speed: Float, colors: IntArray? = null) {
        repeat(n) { i ->
            val a = Random.nextFloat() * 2f * PI.toFloat()
            val sp = speed * scale * (0.5f + Random.nextFloat() * 0.7f)
            spawn(kind, x, y, size * (0.7f + Random.nextFloat() * 0.6f)) {
                vx = cos(a) * sp; vy = sin(a) * sp - speed * scale * 0.4f
                gravity = if (kind == FxKind.CONFETTI || kind == FxKind.CRUMB) speed * scale * 2.2f else 0f
                vr = (Random.nextFloat() - 0.5f) * 8f
                rot = Random.nextFloat() * 6f
                max = 0.8f + Random.nextFloat() * 0.6f
                color = colors?.get(i % colors.size) ?: 0
            }
        }
    }

    fun step(dt: Float, onFoodArrive: (Particle) -> Unit) {
        var i = 0
        while (i < items.size) {
            val p = items[i]
            p.life += dt
            if (p.kind == FxKind.FOOD) {
                val t = p.target
                if (t != null) {
                    val tx = t.x; val ty = t.headY()
                    p.vy += 2600f * dt * (p.size / 60f)
                    p.x += (tx - p.x) * (1f - Math.pow(0.02, dt.toDouble()).toFloat())
                    p.y += p.vy * dt
                    p.rot += p.vr * dt
                    if (p.y >= ty) { onFoodArrive(p); p.life = p.max + 1f }
                }
            } else {
                p.vy += p.gravity * dt
                p.x += p.vx * dt; p.y += p.vy * dt
                p.rot += p.vr * dt
                if (p.kind == FxKind.BALLOON) p.x += sin(p.life * 2.4f) * p.size * 0.5f * dt
                if (p.kind == FxKind.Z || p.kind == FxKind.NOTE || p.kind == FxKind.HEART) {
                    p.vx *= 0.98f
                    p.x += sin(p.life * 5f) * p.size * 0.6f * dt
                }
            }
            if (!p.alive) { items.removeAt(i); spare.add(p) } else i++
        }
    }

    fun draw(c: Canvas) {
        for (p in items) drawParticle(c, p)
    }

    /** How many particles are out, and one of them on its own (for a host that gives each its own little window). */
    val count get() = items.size
    fun drawOne(c: Canvas, i: Int) { items.getOrNull(i)?.let { drawParticle(c, it) } }

    private fun fade(p: Particle): Float {
        val t = p.life / p.max
        val inT = (p.life / 0.12f).coerceAtMost(1f)
        return (if (t > 0.65f) (1f - (t - 0.65f) / 0.35f) else 1f) * inT
    }

    private fun drawParticle(c: Canvas, p: Particle) {
        val a = fade(p).coerceIn(0f, 1f)
        val s = p.size
        val ink = (0xFF2B2235.toInt() and 0x00FFFFFF) or ((a * 255).toInt() shl 24)
        when (p.kind) {
            FxKind.HEART -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.rot * 6f); c.scale(s, s)
                fill.color = withA(if (p.color != 0) p.color else 0xFFFF4D6D.toInt(), a)
                heartPath(); c.drawPath(path, fill)
                stroke.color = ink; stroke.strokeWidth = 0.09f; c.drawPath(path, stroke)
                c.restore()
            }
            FxKind.NOTE -> {
                c.save(); c.translate(p.x, p.y); c.rotate(sin(p.life * 6f) * 15f)
                fill.color = withA(if (p.color != 0) p.color else 0xFF9C7BF0.toInt(), a)
                c.drawCircle(-s * 0.25f, s * 0.35f, s * 0.28f, fill)
                stroke.color = fill.color; stroke.strokeWidth = s * 0.12f
                c.drawLine(0f, s * 0.35f, 0f, -s * 0.5f, stroke)
                c.drawLine(0f, -s * 0.5f, s * 0.35f, -s * 0.3f, stroke)
                c.restore()
            }
            FxKind.Z -> {
                text.textSize = s
                text.color = withA(0xFF6C5CE7.toInt(), a)
                c.save(); c.translate(p.x, p.y); c.rotate(-12f)
                c.drawText("z", 0f, 0f, text)
                c.restore()
            }
            FxKind.SPARK, FxKind.STAR -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.rot * 30f)
                val col = if (p.color != 0) p.color else if (p.kind == FxKind.STAR) 0xFFFFC93C.toInt() else 0xFFFFE27A.toInt()
                fill.color = withA(col, a)
                star(if (p.kind == FxKind.STAR) 5 else 4, s * 0.5f, s * (if (p.kind == FxKind.STAR) 0.22f else 0.12f))
                c.drawPath(path, fill)
                if (p.kind == FxKind.STAR) { stroke.color = ink; stroke.strokeWidth = s * 0.06f; c.drawPath(path, stroke) }
                c.restore()
            }
            FxKind.BOLT -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.rot * 10f); c.scale(s, s)
                path.reset()
                path.moveTo(0.1f, -0.5f); path.lineTo(-0.25f, 0.05f); path.lineTo(0f, 0.05f)
                path.lineTo(-0.1f, 0.5f); path.lineTo(0.25f, -0.05f); path.lineTo(0f, -0.05f); path.close()
                fill.color = withA(0xFFFFC93C.toInt(), a); c.drawPath(path, fill)
                stroke.color = ink; stroke.strokeWidth = 0.06f; c.drawPath(path, stroke)
                c.restore()
            }
            FxKind.CONFETTI -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.rot * 40f)
                fill.color = withA(if (p.color != 0) p.color else 0xFFFF6B8B.toInt(), a)
                rect.set(-s * 0.3f, -s * 0.15f, s * 0.3f, s * 0.15f)
                c.drawRoundRect(rect, s * 0.08f, s * 0.08f, fill)
                c.restore()
            }
            FxKind.CRUMB -> {
                fill.color = withA(if (p.color != 0) p.color else 0xFFE0A86B.toInt(), a)
                c.drawCircle(p.x, p.y, s * 0.2f, fill)
            }
            FxKind.POOF -> {
                // a cartoon poof: a puff, a ring of little clouds, then dots that shrink away
                val t = p.life / p.max
                val ringR = s * (0.18f + 0.62f * sqrt(t))
                val blob = s * 0.2f * (if (t < 0.12f) t / 0.12f else 1f - 0.85f * ((t - 0.12f) / 0.88f))
                val inkA = (0.45f * (1f - t)).coerceIn(0f, 1f)
                stroke.color = withA(0xFF2B2235.toInt(), inkA); stroke.strokeWidth = max(1f, s * 0.025f)
                fill.color = 0xFFFBF8F3.toInt()
                if (t < 0.35f) {
                    val cr = s * 0.32f * (1f - t / 0.35f)
                    c.drawCircle(p.x, p.y, cr, fill); c.drawCircle(p.x, p.y, cr, stroke)
                }
                val n = 7
                for (i in 0 until n) {
                    val ang = p.rot + i * 2f * PI.toFloat() / n
                    val bx = p.x + cos(ang) * ringR; val by = p.y + sin(ang) * ringR * 0.82f
                    val br = blob * (0.8f + 0.35f * ((i * 37) % 5) / 4f)
                    if (br > 0.4f) { c.drawCircle(bx, by, br, fill); c.drawCircle(bx, by, br, stroke) }
                }
            }
            FxKind.RING -> {
                // a ripple along the ground: a flat ring that spreads and fades
                val t = p.life / p.max
                val r = s * (0.4f + 3.2f * t)
                stroke.color = withA(0xFF2B2235.toInt(), 0.45f * (1f - t)); stroke.strokeWidth = max(1f, s * 0.05f * (1f - t * 0.5f))
                rect.set(p.x - r, p.y - r * 0.16f, p.x + r, p.y + r * 0.16f)
                c.drawOval(rect, stroke)
            }
            FxKind.PUFF -> {
                // a soft dust wisp: small, translucent, no hard outline
                val t = p.life / p.max
                fill.color = withA(0xFFF4F0FA.toInt(), a * 0.55f * (1f - t))
                val r = s * (0.22f + t * 0.3f)
                c.drawCircle(p.x, p.y, r, fill)
            }
            FxKind.FLOWER -> {
                // a little flower pops up from the ground, then wilts away
                val t = p.life / p.max
                val grow = Companion.easeOutBack((t / 0.18f).coerceAtMost(1f))
                c.save(); c.translate(p.x, p.y); c.scale(s * grow, s * grow)
                fill.color = withA(if (p.color != 0) p.color else 0xFFFFF4F0.toInt(), a)
                for (k in 0 until 5) {
                    val an = k * 1.2566f - 1.5708f
                    c.drawCircle(cos(an) * 0.2f, sin(an) * 0.2f, 0.17f, fill)
                }
                stroke.color = withA(0xFF8E6E5A.toInt(), a * 0.7f); stroke.strokeWidth = 0.05f
                for (k in 0 until 5) {
                    val an = k * 1.2566f - 1.5708f
                    c.drawCircle(cos(an) * 0.2f, sin(an) * 0.2f, 0.17f, stroke)
                }
                fill.color = withA(0xFFF6C443.toInt(), a)
                c.drawCircle(0f, 0f, 0.11f, fill)
                c.restore()
            }
            FxKind.SNOW -> {
                fill.color = withA(0xFFFFFFFF.toInt(), a)
                c.drawCircle(p.x, p.y, s * 0.18f, fill)
            }
            FxKind.TEAR -> {
                // a little teardrop that falls from the eye
                c.save(); c.translate(p.x, p.y); c.scale(s, s)
                path.reset()
                path.moveTo(0f, -0.32f)
                path.cubicTo(0.16f, -0.08f, 0.2f, 0.06f, 0.2f, 0.12f)
                path.cubicTo(0.2f, 0.26f, -0.2f, 0.26f, -0.2f, 0.12f)
                path.cubicTo(-0.2f, 0.06f, -0.16f, -0.08f, 0f, -0.32f)
                fill.color = withA(0xFF7CC8FF.toInt(), a); c.drawPath(path, fill)
                fill.color = withA(0xFFFFFFFF.toInt(), a * 0.8f); c.drawCircle(-0.06f, 0.08f, 0.05f, fill)
                c.restore()
            }
            FxKind.BUBBLE -> {
                // a soap bubble: thin rim, rainbow-ish sheen, a white glint; pops at the end
                val pop = ((p.life / p.max - 0.85f) / 0.15f).coerceIn(0f, 1f)
                val r = s * 0.5f * (1f + pop * 0.3f)
                fill.color = withA(0xFFDDF4FF.toInt(), a * 0.35f * (1f - pop)); c.drawCircle(p.x, p.y, r, fill)
                stroke.color = withA(0xFF8FD3FF.toInt(), a * (1f - pop)); stroke.strokeWidth = r * 0.12f
                c.drawCircle(p.x, p.y, r, stroke)
                stroke.color = withA(0xFFFFB8E0.toInt(), a * 0.6f * (1f - pop)); stroke.strokeWidth = r * 0.08f
                rect.set(p.x - r * 0.82f, p.y - r * 0.82f, p.x + r * 0.82f, p.y + r * 0.82f)
                c.drawArc(rect, 20f, 70f, false, stroke)
                fill.color = withA(0xFFFFFFFF.toInt(), a * 0.9f * (1f - pop)); c.drawCircle(p.x - r * 0.35f, p.y - r * 0.38f, r * 0.17f, fill)
            }
            FxKind.BALLOON -> {
                // a balloon let go of: drifts up and away, string trailing
                val col = if (p.color != 0) p.color else 0xFFFF6B8B.toInt()
                val rx = s * 0.5f; val ry = s * 0.6f
                stroke.color = withA(0xFF6B5A7A.toInt(), a); stroke.strokeWidth = s * 0.04f
                path.reset(); path.moveTo(p.x, p.y + ry)
                path.quadTo(p.x + sin(p.life * 4f) * s * 0.3f, p.y + ry + s * 0.6f, p.x - sin(p.life * 3f) * s * 0.2f, p.y + ry + s * 1.2f)
                c.drawPath(path, stroke)
                fill.color = withA(col, a)
                rect.set(p.x - rx, p.y - ry, p.x + rx, p.y + ry)
                c.drawOval(rect, fill)
                stroke.color = withA(darker(col), a); stroke.strokeWidth = s * 0.05f
                c.drawOval(rect, stroke)
                fill.color = withA(0xFFFFFFFF.toInt(), a * 0.55f)
                rect.set(p.x - rx * 0.55f, p.y - ry * 0.7f, p.x - rx * 0.15f, p.y - ry * 0.15f)
                c.drawOval(rect, fill)
            }
            FxKind.EXCLAIM, FxKind.QUESTION, FxKind.DOTS -> {
                val pop = (p.life / 0.18f).coerceAtMost(1f)
                val sc = 0.6f + 0.4f * pop + 0.12f * sin(p.life * 10f) * (1f - pop)
                c.save(); c.translate(p.x, p.y); c.scale(sc, sc)
                fill.color = withA(0xFFFFFFFF.toInt(), a)
                rect.set(-s * 0.5f, -s * 0.55f, s * 0.5f, s * 0.45f)
                c.drawRoundRect(rect, s * 0.3f, s * 0.3f, fill)
                stroke.color = ink; stroke.strokeWidth = s * 0.07f
                c.drawRoundRect(rect, s * 0.3f, s * 0.3f, stroke)
                text.textSize = s * 0.72f
                text.color = withA(if (p.kind == FxKind.EXCLAIM) 0xFFFF4D6D.toInt() else 0xFF6C5CE7.toInt(), a)
                val str = when (p.kind) { FxKind.EXCLAIM -> "!"; FxKind.QUESTION -> "?"; else -> "…" }
                c.drawText(str, 0f, s * 0.22f, text)
                c.restore()
            }
            FxKind.FLASH -> {
                val t = p.life / p.max
                fill.color = withA(0xFFFFFFFF.toInt(), (1f - t) * 0.85f)
                c.drawCircle(p.x, p.y, s * (0.4f + t * 1.6f), fill)
                fill.color = withA(0xFFFFF4B0.toInt(), (1f - t))
                star(4, s * (0.6f + t), s * 0.12f)
                c.save(); c.translate(p.x, p.y); c.drawPath(path, fill); c.restore()
            }
            FxKind.FOOD -> {
                c.save(); c.translate(p.x, p.y); c.rotate(p.rot * 20f)
                PropPainter.draw(c, p.prop, 0f, 0f, s, 0, null, null, p.life, 1f, 0xFF2B2235.toInt(), s * 0.05f, true, 1f)
                c.restore()
            }
        }
    }

    fun drawBubble(c: Canvas, b: Bubble, x: Float, y: Float, s: Float, time: Float) {
        val pop = (b.life / 0.22f).coerceAtMost(1f)
        val out = if (b.max - b.life < 0.25f) ((b.max - b.life) / 0.25f).coerceAtLeast(0f) else 1f
        val k = easeOutBack(pop) * out
        if (k <= 0.01f) return
        val w = if (b.text != null && b.prop == Prop.NONE && b.icon == null) s * (0.5f + 0.18f * b.text!!.length) else s * 1.1f
        val h = s * 1.0f
        c.save()
        c.translate(x, y - h * 0.5f + sin(time * 3f) * s * 0.03f)
        c.scale(k, k, 0f, h * 0.5f)
        rect.set(-w / 2f, -h / 2f, w / 2f, h / 2f)
        // tail
        path.reset(); path.moveTo(-s * 0.12f, h / 2f - 1f); path.lineTo(0f, h / 2f + s * 0.18f); path.lineTo(s * 0.12f, h / 2f - 1f); path.close()
        fill.color = 0x26000000
        c.save(); c.translate(s * 0.03f, s * 0.05f); c.drawRoundRect(rect, h * 0.42f, h * 0.42f, fill); c.restore()
        fill.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(rect, h * 0.42f, h * 0.42f, fill)
        c.drawPath(path, fill)
        stroke.color = 0xFF2B2235.toInt(); stroke.strokeWidth = s * 0.055f
        c.drawRoundRect(rect, h * 0.42f, h * 0.42f, stroke)
        when {
            b.icon != null && b.prop == Prop.NONE -> {
                val ic = b.icon!!
                rect.set(-s * 0.32f, -s * 0.32f, s * 0.32f, s * 0.32f)
                c.drawBitmap(ic, null, rect, fill)
            }
            b.prop != Prop.NONE -> {
                PropPainter.draw(c, b.prop, 0f, 0f, s * 0.7f, b.tint, b.icon, b.text, time, 1f, 0xFF2B2235.toInt(), s * 0.04f, true, 1f)
            }
            b.text != null -> {
                text.textSize = s * 0.42f
                text.color = 0xFF2B2235.toInt()
                c.drawText(b.text!!, 0f, s * 0.15f, text)
            }
        }
        c.restore()
    }

    private fun heartPath() {
        path.reset()
        path.moveTo(0f, 0.4f)
        path.cubicTo(-0.7f, -0.05f, -0.3f, -0.52f, 0f, -0.18f)
        path.cubicTo(0.3f, -0.52f, 0.7f, -0.05f, 0f, 0.4f)
        path.close()
    }

    private fun star(points: Int, outer: Float, inner: Float) {
        path.reset()
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outer else inner
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / points
            val px = cos(a) * r; val py = sin(a) * r
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
    }

    private fun darker(c: Int): Int = app.thematic.character.Colors.darken(c, 0.35f)

    private fun withA(c: Int, a: Float): Int {
        val base = (c ushr 24) and 0xFF
        return (c and 0x00FFFFFF) or (((base * a).toInt().coerceIn(0, 255)) shl 24)
    }

    companion object {
        fun easeOutCubic(t: Float): Float { val x = 1f - t.coerceIn(0f, 1f); return 1f - x * x * x }

        fun easeOutBack(t: Float): Float {
            val c1 = 1.70158f; val c3 = c1 + 1f
            val x = t - 1f
            return 1f + c3 * x * x * x + c1 * x * x
        }
    }
}
