package app.thematic.character

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Shader
import java.util.IdentityHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real animals (cats, dogs, capybaras...) drawn like a cut-out puppet: each body part is a shape in
 * its own frame, put in place every frame by a little skeleton. Edges get fur tufts, fills get a
 * hand-drawn grain, and markings (stripes, patches, points, masks) are painted inside the shapes.
 *
 * Same frame as [CharacterRenderer]: units, feet at (0, 0), up is negative y, [Pose] drives it.
 * Natural little motions (breathing, ear flicks, slow blinks, the tail tip) live here, so every
 * screen that shows an animal gets them for free.
 */
class AnimalRenderer {

    // ------------------------------------------------------------------ paints & pools
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pm = PathMeasure()
    private val pt = FloatArray(2)
    private val tn = FloatArray(2)
    private val mx = Matrix()
    private val rect = RectF()

    private val pool = ArrayList<Path>()
    private var poolIdx = 0
    private fun path(): Path {
        if (poolIdx >= pool.size) pool.add(Path())
        return pool[poolIdx++].also { it.reset() }
    }

    private class Piece {
        var path: Path? = null
        var color = 0
        var tag = 0
        var ink = true
        var grain = true
        var hide: Path? = null   // the part of this piece that is behind something
        var edge: Path? = null   // the smooth shape under the fur: the sticker's die-cut follows this
        var pad = 0f             // how far the fur reaches past it
    }
    private val pieces = ArrayList<Piece>()
    private val piecePool = ArrayList<Piece>()
    private var pieceIdx = 0
    private fun add(p: Path, color: Int, tag: Int = 0, ink: Boolean = true, grain: Boolean = true, hide: Path? = null) {
        if (pieceIdx >= piecePool.size) piecePool.add(Piece())
        val pc = piecePool[pieceIdx++]
        pc.path = p; pc.color = color; pc.tag = tag; pc.ink = ink; pc.grain = grain; pc.hide = hide
        pc.edge = null; pc.pad = 0f
        for (i in 0 until furN) if (furOut[i] === p) { pc.edge = furIn[i]; pc.pad = furA[i]; break }
        pieces.add(pc)
        if (tag == T_TAIL) tailOk = true
    }
    private var tailOk = false

    // fur outlines made this frame, and the smooth shapes they grew from
    private val furOut = arrayOfNulls<Path>(48)
    private val furIn = arrayOfNulls<Path>(48)
    private val furA = FloatArray(48)
    private var furN = 0
    private fun grew(out: Path, src: Path, amp: Float) {
        if (out === src || furN >= furOut.size) return
        furOut[furN] = out; furIn[furN] = src; furA[furN] = amp; furN++
    }

    // ------------------------------------------------------------------ natural motion
    private class Motion {
        var last = Float.NaN
        var rng = 1
        var earL = 0f; var earR = 0f
        var flickL = 0f; var flickR = 0f
        var nextL = 3f; var nextR = 5.5f
        var tip = 0f; var tipV = 0f; var nextTip = 2.5f
        var slow = 0f; var nextSlow = 8f
        var headX = 0f; var headY = 0f; var headVX = 0f; var headVY = 0f
        var prevTilt = 0f; var prevLift = 0f
        var whisker = 0f; var nextWhisker = 4f
        // little things animals do when nothing else is going on
        var act = 0; var actT = 0f; var actDur = 0f; var nextAct = 5f; var actSide = 1f
        fun rand(): Float { rng = rng * 1103515245 + 12345; return ((rng ushr 8) and 0xFFFF) / 65535f }
    }
    private val motions = IdentityHashMap<Pose, Motion>()

    /** For pictures and tests: freeze an idle moment ([act] is GROOM..PANT, [at] 0..1 through it). */
    internal fun rehearse(pose: Pose, b: Breed, act: Int, at: Float) {
        val m = Motion().also { it.rng = b.seed }
        m.act = act
        m.actDur = 2f
        m.actT = at * 2f
        m.actSide = 1f
        motions[pose] = m
    }

    private fun pickIdle(b: Breed, m: Motion): Int {
        val r = m.rand()
        return when (b.kind) {
            Kind.CAT -> if (r < 0.5f) GROOM else if (r < 0.75f) YAWN else TILT
            Kind.DOG -> if (r < 0.4f) TILT else if (r < 0.8f) PANT else YAWN
            Kind.RED_PANDA, Kind.OTTER -> if (r < 0.4f) GROOM else if (r < 0.7f) TILT else YAWN
            Kind.HAMSTER, Kind.BUNNY -> if (r < 0.6f) NOSE else if (r < 0.8f) TILT else YAWN
            Kind.CAPYBARA -> if (r < 0.5f) NOSE else YAWN
        }
    }

    private fun motion(pose: Pose, breed: Breed, time: Float): Motion {
        var m = motions[pose]
        if (m == null) {
            if (motions.size > 48) motions.clear()
            m = Motion().also { it.rng = breed.seed * 7919 + System.identityHashCode(pose) }
            motions[pose] = m
        }
        val dt = if (m.last.isNaN()) 0f else (time - m.last).coerceIn(0f, 0.1f)
        m.last = time
        if (dt <= 0f) return m
        // one ear flicks now and then, on its own (cats and dogs do this all day)
        m.nextL -= dt; m.nextR -= dt
        if (m.nextL <= 0f) { m.flickL = 0.32f; m.nextL = 3.5f + m.rand() * 7f }
        if (m.nextR <= 0f) { m.flickR = 0.32f; m.nextR = 4f + m.rand() * 8f }
        m.flickL = max(0f, m.flickL - dt); m.flickR = max(0f, m.flickR - dt)
        // the tail tip has a mind of its own
        m.nextTip -= dt
        if (m.nextTip <= 0f) { m.tipV += (if (m.rand() < 0.5f) -1f else 1f) * (3f + 4f * m.rand()); m.nextTip = 1.5f + m.rand() * 4f }
        m.tipV += (-26f * m.tip - 4.5f * m.tipV) * dt
        m.tip = (m.tip + m.tipV * dt).coerceIn(-1.2f, 1.2f)
        // a slow blink: the cat way of saying "I trust you"
        m.nextSlow -= dt
        if (m.nextSlow <= 0f) { m.slow = 1.6f; m.nextSlow = 9f + m.rand() * 12f }
        m.slow = max(0f, m.slow - dt)
        m.nextWhisker -= dt
        if (m.nextWhisker <= 0f) { m.whisker = 0.25f; m.nextWhisker = 3f + m.rand() * 6f }
        m.whisker = max(0f, m.whisker - dt)
        if (m.act == 0) {
            m.nextAct -= dt
            if (m.nextAct <= 0f) {
                m.act = pickIdle(breed, m)
                m.actT = 0f
                m.actDur = when (m.act) { GROOM -> 3.4f; TILT -> 2.2f; YAWN -> 2.4f; NOSE -> 1.6f; PANT -> 4f; else -> 2f }
                m.actSide = if (m.rand() < 0.5f) -1f else 1f
            }
        } else {
            m.actT += dt
            if (m.actT >= m.actDur) { m.act = 0; m.nextAct = 6f + m.rand() * 10f }
        }
        // the head lags a beat behind the body (follow-through)
        val dTilt = pose.tilt - m.prevTilt; val dLift = pose.lift - m.prevLift
        m.prevTilt = pose.tilt; m.prevLift = pose.lift
        m.headVX += (-dTilt * 0.004f) / max(dt, 0.008f) * 0.02f
        m.headVY += (dLift * 0.6f) / max(dt, 0.008f) * 0.02f
        m.headVX += (-140f * m.headX - 13f * m.headVX) * dt
        m.headVY += (-140f * m.headY - 13f * m.headVY) * dt
        m.headX = (m.headX + m.headVX * dt).coerceIn(-0.04f, 0.04f)
        m.headY = (m.headY + m.headVY * dt).coerceIn(-0.04f, 0.04f)
        return m
    }

    // ------------------------------------------------------------------ texture
    companion object {
        private var grainBmp: Bitmap? = null
        /** Crayon tooth: sparse little flecks, tiled. Made once, shared by every animal. */
        private fun grainBitmap(): Bitmap {
            grainBmp?.let { return it }
            val n = 96
            val b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val px = IntArray(n * n)
            var s = 1234567
            fun r(): Int { s = s * 1103515245 + 12345; return (s ushr 8) and 0xFFFF }
            for (i in 0 until 900) {
                val x = r() % n; val y = r() % n
                val len = 1 + r() % 3
                val a = 40 + r() % 120
                for (k in 0 until len) {
                    val xx = (x + k) % n; val yy = (y + (if (k == 2) 1 else 0)) % n
                    px[yy * n + xx] = (a shl 24) or 0xFFFFFF
                }
            }
            b.setPixels(px, 0, n, 0, 0, n, n)
            grainBmp = b
            return b
        }

        const val T_BODY = 1
        const val T_HEAD = 2
        const val T_LEG = 3
        const val T_TAIL = 4
        const val T_EAR = 5
        const val T_FOOT = 6
        const val T_INNER = 7
        const val T_MUZZLE = 8
        const val T_BIB = 9
        const val T_WEAR = 30
        const val T_BELL = 31
        const val T_WING = 40      // 40..43
        const val T_CLOUD = 44
        const val T_BOLT = 45
        const val T_FLOWER = 46

        const val GROOM = 1
        const val TILT = 2
        const val YAWN = 3
        const val NOSE = 4
        const val PANT = 5

        const val SIT = 0
        const val LOAF = 1
        const val HANG = 2
        const val DANGLE = 3
        const val WALK = 4
    }

    private val scratch = Pose()
    private var groomK = 0f
    private var tiltK = 0f
    private var noseK = 0f

    /** Nothing else going on: let them groom, tilt their head, yawn, wiggle a nose or pant. */
    private fun idle(p: Pose, b: Breed, mo: Motion): Pose {
        groomK = 0f; tiltK = 0f; noseK = 0f
        val calm = !p.gripL && !p.gripR && p.dangle < 0.05f && p.walkAmt < 0.3f && !p.legsHidden && p.prop == Prop.NONE &&
            !p.holding && p.armL in -10f..40f && p.armR in -10f..40f && p.eyes == Eyes.OPEN && abs(p.tilt) < 20f &&
            p.lift < 0.01f && p.alpha > 0.9f
        if (!calm) {
            if (mo.act != 0) { mo.act = 0; mo.nextAct = max(mo.nextAct, 4f) }
            return p
        }
        if (mo.act == 0) return p
        val t = mo.actT
        val k = (min(1f, t / 0.4f) * min(1f, (mo.actDur - t) / 0.4f)).coerceIn(0f, 1f)
        val ease = k * k * (3f - 2f * k)
        val q = scratch
        q.copyFrom(p)
        when (mo.act) {
            GROOM -> {
                groomK = ease
                tiltK = 0.35f * ease
                if (ease > 0.6f) { q.eyes = Eyes.CLOSED; q.mouth = Mouth.TONGUE }
            }
            TILT -> { tiltK = ease * mo.actSide; q.earWiggle = 0f; q.lookY = 0.2f * ease }
            YAWN -> {
                if (ease > 0.3f) q.mouth = Mouth.YAWN
                if (ease > 0.55f) q.eyes = Eyes.CLOSED
                q.squash -= 0.06f * ease
                q.lookY -= 0.6f * ease
            }
            NOSE -> { noseK = ease; if (b.kind == Kind.CAPYBARA && ease > 0.3f) q.mouth = Mouth.NOM }
            PANT -> { if (ease > 0.25f) q.mouth = Mouth.BIG }
        }
        return q
    }

    private val tints = HashMap<Int, ColorFilter>()
    private fun tint(c: Int): ColorFilter = tints.getOrPut(c) { if (tints.size > 64) tints.clear(); PorterDuffColorFilter(c, PorterDuff.Mode.SRC_IN) }
    private val grainShader by lazy { BitmapShader(grainBitmap(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT) }

    // ------------------------------------------------------------------ geometry helpers
    /** A pseudo-random number in [0, 1) that never changes for the same inputs (stable fur). */
    private fun h(seed: Int, i: Int): Float {
        var x = seed * 374761393 + i * 668265263
        x = (x xor (x ushr 13)) * 1274126177
        x = x xor (x ushr 16)
        return (x and 0xFFFFFF) / 16777216f
    }

    /** Where fur sticks out more (cheeks, chest, tail) and where it lies flat. */
    private fun interface Mask { fun at(x: Float, y: Float, nx: Float, ny: Float): Float }

    /**
     * Fur: walk round a smooth outline and pull out little pointed tufts along the outward normal,
     * swept a touch downwards like real fur lies. The same seed gives the same tufts every frame.
     */
    private val fxs = FloatArray(400)
    private val fys = FloatArray(400)
    private val fnx = FloatArray(400)
    private val fny = FloatArray(400)

    /**
     * Fur: follow a smooth outline and pull out little pointed flicks along the outward normal,
     * swept down the way fur lies. Flicks come in small clumps where the [mask] says fur sticks out
     * (cheeks, chest, tail) and the outline stays clean elsewhere. Same seed, same fur, every frame.
     */
    private fun furry(src: Path, amp: Float, step: Float, seed: Int, mask: Mask? = null, sweep: Float = 0.35f, lock: Float = 0.45f): Path {
        if (amp < 0.002f) return src
        pm.setPath(src, true)
        val len = pm.length
        if (len <= 0f) return src
        // tufts closer than a few pixels apart can't be seen, only paid for
        val n = (len / max(step, 3.2f / unitPx)).toInt().coerceIn(12, fxs.size - 1)
        var area = 0f
        for (i in 0 until n) {
            pm.getPosTan(len * i / n, pt, tn)
            fxs[i] = pt[0]; fys[i] = pt[1]; fnx[i] = tn[1]; fny[i] = -tn[0]
        }
        for (i in 0 until n) { val k = (i + 1) % n; area += fxs[i] * fys[k] - fxs[k] * fys[i] }
        // y points down, so a positive shoelace area runs clockwise on screen: (ty, -tx) points out
        val sgn = if (area >= 0f) 1f else -1f
        val out = path()
        out.moveTo((fxs[0] + fxs[1]) / 2f, (fys[0] + fys[1]) / 2f)
        for (q in 1..n) {
            val i = q % n
            val k = (q + 1) % n
            val mx0 = (fxs[i] + fxs[k]) / 2f; val my0 = (fys[i] + fys[k]) / 2f
            val nx = fnx[i] * sgn; val ny = fny[i] * sgn
            val m = mask?.at(fxs[i], fys[i], nx, ny) ?: 1f
            // clumps: a slow noise decides where tufts grow, a fast one how long each is
            val clump = 0.5f + 0.5f * sin(i * 0.9f + seed * 1.7f) * sin(i * 0.37f + seed)
            val r = h(seed, i)
            var tl = amp * m * (0.25f + 0.75f * clump) * (0.5f + 0.8f * r)
            // broad locks need gaps between them or they line up like saw teeth
            if (lock > 0.6f && h(seed + 11, i) < 0.32f) tl *= 0.15f
            if (tl < 0.006f) {
                out.quadTo(fxs[i], fys[i], mx0, my0)
            } else {
                // a flick: out to a point, swept a little downwards and to one side, then back
                val side = (h(seed + 3, i) - 0.5f) * 0.6f
                val tx = fxs[i] + nx * tl + (-ny) * tl * side
                val ty = fys[i] + ny * tl + nx * tl * side + sweep * tl * 0.6f
                val pv = (i + n - 1) % n
                val pmx = (fxs[pv] + fxs[i]) / 2f; val pmy = (fys[pv] + fys[i]) / 2f
                // base of the flick: a little before and after this sample point
                val ax = fxs[i] + (pmx - fxs[i]) * lock; val ay = fys[i] + (pmy - fys[i]) * lock
                val bx = fxs[i] + (mx0 - fxs[i]) * lock; val by = fys[i] + (my0 - fys[i]) * lock
                out.lineTo(ax, ay)
                out.quadTo(ax + nx * tl * 0.55f, ay + ny * tl * 0.55f, tx, ty)
                out.quadTo(bx + nx * tl * 0.25f, by + ny * tl * 0.25f, bx, by)
                out.lineTo(mx0, my0)
            }
        }
        out.close()
        grew(out, src, amp * 1.3f)
        return out
    }

    /** A tapered tube through points (legs, tails), round at both ends. */
    private fun tube(xs: FloatArray, ys: FloatArray, n: Int, w0: Float, w1: Float, out: Path, tipRound: Boolean = true) {
        // left side forward, right side back
        val lx = FloatArray(n); val ly = FloatArray(n); val rx = FloatArray(n); val ry = FloatArray(n)
        for (i in 0 until n) {
            val i0 = max(0, i - 1); val i1 = min(n - 1, i + 1)
            var dx = xs[i1] - xs[i0]; var dy = ys[i1] - ys[i0]
            val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f)
            dx /= l; dy /= l
            val t = i / (n - 1f)
            val w = (w0 + (w1 - w0) * t) / 2f
            lx[i] = xs[i] - dy * w; ly[i] = ys[i] + dx * w
            rx[i] = xs[i] + dy * w; ry[i] = ys[i] - dx * w
        }
        out.moveTo(lx[0], ly[0])
        for (i in 1 until n) {
            val cx = (lx[i - 1] + lx[i]) / 2f; val cy = (ly[i - 1] + ly[i]) / 2f
            out.quadTo(lx[i - 1], ly[i - 1], cx, cy)
        }
        out.lineTo(lx[n - 1], ly[n - 1])
        // round tip
        val w1h = w1 / 2f
        if (tipRound) {
            var dx = xs[n - 1] - xs[n - 2]; var dy = ys[n - 1] - ys[n - 2]
            val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f); dx /= l; dy /= l
            out.cubicTo(lx[n - 1] + dx * w1h * 1.3f, ly[n - 1] + dy * w1h * 1.3f, rx[n - 1] + dx * w1h * 1.3f, ry[n - 1] + dy * w1h * 1.3f, rx[n - 1], ry[n - 1])
        } else out.lineTo(rx[n - 1], ry[n - 1])
        for (i in n - 2 downTo 0) {
            val cx = (rx[i + 1] + rx[i]) / 2f; val cy = (ry[i + 1] + ry[i]) / 2f
            out.quadTo(rx[i + 1], ry[i + 1], cx, cy)
        }
        out.lineTo(rx[0], ry[0])
        // round base
        var dx = xs[1] - xs[0]; var dy = ys[1] - ys[0]
        val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-5f); dx /= l; dy /= l
        val w0h = w0 / 2f
        out.cubicTo(rx[0] - dx * w0h * 1.3f, ry[0] - dy * w0h * 1.3f, lx[0] - dx * w0h * 1.3f, ly[0] - dy * w0h * 1.3f, lx[0], ly[0])
        out.close()
    }

    private val txs = FloatArray(16)
    private val tys = FloatArray(16)

    /** A leg from (x0,y0) to the paw at (x1,y1): a soft tapered tube. */
    private fun leg(x0: Float, y0: Float, x1: Float, y1: Float, w0: Float, w1: Float, bend: Float = 0f): Path {
        val p = path()
        val n = 5
        val dx = x1 - x0; val dy = y1 - y0
        val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
        val nx = -dy / l; val ny = dx / l
        for (i in 0 until n) {
            val t = i / (n - 1f)
            val b = sin(t * PI.toFloat()) * bend
            txs[i] = x0 + dx * t + nx * b; tys[i] = y0 + dy * t + ny * b
        }
        tube(txs, tys, n, w0, w1, p)
        return p
    }

    private fun oval(cx: Float, cy: Float, rx: Float, ry: Float): Path {
        val p = path(); rect.set(cx - rx, cy - ry, cx + rx, cy + ry); p.addOval(rect, Path.Direction.CW); return p
    }

    /** Draws a hat on an animal's head: canvas in body space, head-top centre, head width, rotation. */
    fun interface HatPainter { fun paint(c: Canvas, cx: Float, top: Float, width: Float, rot: Float) }
    var hats: HatPainter? = null
    private val hatPt = FloatArray(2)

    // ------------------------------------------------------------------ public measures
    /** Height of the sitting body to the top of the head (not the ears). */
    fun bodyHeight(b: Breed): Float = when (b.kind) {
        Kind.HAMSTER -> 0.7f
        Kind.CAPYBARA -> 0.82f
        else -> 0.84f
    }

    // ------------------------------------------------------------------ drawing
    private var ow = 0.022f
    private var style = ArtStyle.STICKER
    private var pixel = false
    private var grainOn = true
    private var unitPx = 100f

    fun draw(c: Canvas, look: Look, b: Breed, pose: Pose, x: Float, y: Float, size: Float, time: Float, pixel: Boolean) {
        poolIdx = 0; pieceIdx = 0; pieces.clear(); furN = 0; wingN = 0; tailOk = false
        this.pixel = pixel
        style = look.style
        unitPx = size
        grainOn = !pixel && size > 40f && style != ArtStyle.PIXEL
        fill.isAntiAlias = !pixel; line.isAntiAlias = !pixel
        ow = when {
            pixel -> 0.05f
            style == ArtStyle.STICKER -> max(0.019f, 1.5f / size)
            style == ArtStyle.LINE -> max(0.016f, 1.2f / size)
            else -> max(0.01f, 0.9f / size)   // soft: a faint pencil edge so pale fur never melts into the page
        }
        val mo = motion(pose, b, time)
        val pose = idle(pose, b, mo)

        val save = c.save()
        c.translate(x, y)
        c.scale(size, size)
        if (pose.shiver > 0f) c.translate(sin(time * 70f) * 0.012f * pose.shiver, 0f)
        c.translate(0f, -pose.lift)
        c.rotate(pose.tilt, 0f, -pose.pivotY)
        val sq = pose.squash.coerceIn(-0.8f, 0.8f)
        val sx = 1f + sq * 0.3f
        c.scale(sx * pose.facing, 1f / sx)
        val alphaLayer = pose.alpha < 0.99f
        if (alphaLayer) c.saveLayerAlpha(-2f, -2.6f, 2f, 1.2f, (pose.alpha * 255).toInt())

        val posture = when {
            pose.gripL || pose.gripR || (pose.dangle > 0.5f && pose.armL > 150f && pose.armR > 150f) -> HANG
            pose.dangle > 0.3f -> DANGLE
            pose.walkAmt > 0.5f -> WALK
            pose.legsHidden -> LOAF
            else -> SIT
        }
        this.look = look
        if (pose.shape > 0) {
            // Shapeshift: a bread loaf, a teapot or a cloud, still with its own face and colours
            shapeBody(c, b, pose, time)
            if (alphaLayer) c.restore()
            c.restoreToCount(save)
            return
        }
        build(b, look, pose, mo, time, posture)
        if (b.cloudy) cloud(b, pose, time)

        // Vanish: everything fades to a whisper inside its own layer; a dotted outline stays
        val ghost = pose.ghost.coerceIn(0f, 1f)
        val ghostLayer = ghost > 0.01f
        if (ghostLayer) c.saveLayerAlpha(-2.2f, -2.8f, 2.2f, 1.3f, ((1f - 0.94f * ghost) * 255).toInt())
        // Stone: everything inside turns to smooth grey pebble
        val stone = pose.stone.coerceIn(0f, 1f)
        val stoneLayer = stone > 0.01f
        if (stoneLayer) c.saveLayer(-2.2f, -2.8f, 2.2f, 1.3f, stonePaint(stone))

        // ---------- sticker halo: a white die-cut border round everything ----------
        if (style == ArtStyle.STICKER && !pixel) {
            // a real die-cut runs smooth round the fur, not into every tuft: cut along the shape
            // under the fur, far enough out to clear the longest tuft. Parts that sit inside the
            // outline (inner ears, bibs) never reach the edge, so they're left out.
            val border = 0.045f
            for (pass in 0..1) {
                if (pass == 0) { c.save(); c.translate(0.02f, 0.035f); fill.color = 0x2A000000; line.color = 0x2A000000 }
                else { fill.color = 0xFFFFFFFF.toInt(); line.color = 0xFFFFFFFF.toInt() }
                for (p in pieces) {
                    if (p.tag == T_INNER || p.tag == T_BIB) continue
                    val e = p.edge ?: p.path!!
                    line.strokeWidth = (border + p.pad) * 2f + ow
                    c.drawPath(e, fill); c.drawPath(e, line)
                }
                if (pass == 0) c.restore()
            }
        } else if (style == ArtStyle.SOFT && !pixel && posture != HANG && posture != DANGLE) {
            fill.color = 0x1E000000
            rect.set(-0.34f, -0.035f, 0.34f, 0.035f)
            c.drawOval(rect, fill)
        }

        for (p in pieces) {
            val hid = p.hide
            if (hid != null) { c.save(); c.clipOutPath(hid) }
            fill.color = p.color
            c.drawPath(p.path!!, fill)
            if (p.grain && grainOn && p.tag != T_FOOT && p.tag != T_INNER) grain(c, if (unitPx < 140f) p.edge ?: p.path!! else p.path!!, p.color)
            decorate(c, p, b, look, pose, mo, time, posture)
            if (p.ink && ow > 0f) {
                line.color = when (style) {
                    ArtStyle.LINE -> 0xFF5B4636.toInt()
                    ArtStyle.SOFT -> Colors.alpha(edge(p.color), if (Colors.luminance(p.color) > 0.75f) 0.4f else 0.22f)
                    else -> edge(p.color)
                }
                line.strokeWidth = ow
                c.drawPath(p.path!!, line)
            }
            if (hid != null) c.restore()
        }
        if (stoneLayer) { c.restore(); stoneShine(c, b, stone, posture) }
        if (ghostLayer) { c.restore(); ghostOutline(c, ghost, time) }
        if (b.gift != Gift.NONE) {
            giftOverlay(c, b, pose, time, posture); giftOverlay2(c, b, pose, time, posture)
            giftOverlay3(c, b, pose, time, posture); giftOverlay4(c, b, pose, time, posture)
        }
        if (look.aura > 0 && pose.shape == 0 && unitPx >= 24f) aura(c, b, look, time, posture)
        // something to hold: paws round it (sitting), or carried in the mouth (walking)
        if (pose.prop != Prop.NONE) {
            val px: Float; val py: Float
            when (posture) {
                WALK -> { headMatrix(0f, 0f, 0f); hatPt[0] = 0f; hatPt[1] = hh * 1.05f; mx.mapPoints(hatPt); px = hatPt[0]; py = hatPt[1] }
                HANG, DANGLE -> { px = 0f; py = -0.42f }
                LOAF -> { px = 0f; py = -0.12f }
                else -> { px = 0f; py = if (b.kind == Kind.CAPYBARA || b.kind == Kind.HAMSTER || b.kind == Kind.BUNNY) torsoTop * 0.6f else -0.27f }
            }
            val ps = when { pose.prop == Prop.SIGN -> if (pixel) 0.4f else 0.34f; pixel -> 0.32f; else -> 0.28f }
            PropPainter.draw(
                c, pose.prop, px, py, ps, pose.propTint, pose.propIcon, pose.propText, time, pose.facing,
                ink = 0xFF3B2A26.toInt(), ow = if (ow > 0f) ow * 0.9f else 0.018f, aa = !pixel, unitPx = size,
            )
            // the front paws go back over it, so it's held
            if (posture != WALK) for (p in pieces) if ((p.tag == T_FOOT + 10 || p.tag == T_FOOT + 11) && pawUp[p.tag - T_FOOT - 10]) {
                fill.color = p.color
                c.drawPath(p.path!!, fill)
                decorate(c, p, b, look, pose, mo, time, posture)
                if (ow > 0f) { line.color = edge(p.color); line.strokeWidth = ow; c.drawPath(p.path!!, line) }
            }
        }
        // a hat (seasonal outfits, the wardrobe) sits on the head, whatever the animal is doing
        hats?.let { hp ->
            headMatrix(0f, 0f, 0f)
            hatPt[0] = 0f; hatPt[1] = -hh * 1.04f
            mx.mapPoints(hatPt)
            hp.paint(c, hatPt[0], hatPt[1], hw * 2f * hScale, hRot)
        }
        if (alphaLayer) c.restore()
        c.restoreToCount(save)
    }

    /** The outline is a deep tone of the fur itself, like a pencil line in the same colour family. */
    private fun edge(c: Int): Int {
        val lum = Colors.luminance(c)
        return if (lum < 0.25f) Colors.mix(c, 0xFF0E0C12.toInt(), 0.7f) else Colors.mix(c, 0xFF3B2A26.toInt(), 0.66f)
    }

    private fun grain(c: Canvas, p: Path, col: Int) {
        mx.setScale(1.15f / unitPx, 1.15f / unitPx)
        grainShader.setLocalMatrix(mx)
        grainPaint.shader = grainShader
        val lum = Colors.luminance(col)
        grainPaint.colorFilter = tint(Colors.mix(col, if (lum > 0.5f) 0xFF3A2E2A.toInt() else 0xFFFFFFFF.toInt(), 0.35f))
        grainPaint.alpha = if (lum > 0.5f) 70 else 55
        c.drawPath(p, grainPaint)
        // a second, lighter pass offset half a tile: crayon highlights (too fine to see when small)
        if (unitPx < 140f) { grainPaint.shader = null; grainPaint.colorFilter = null; return }
        mx.postTranslate(0.37f, 0.23f)
        grainShader.setLocalMatrix(mx)
        grainPaint.colorFilter = tint(Colors.mix(col, 0xFFFFFFFF.toInt(), 0.5f))
        grainPaint.alpha = 40
        c.drawPath(p, grainPaint)
        grainPaint.shader = null; grainPaint.colorFilter = null
    }

    // ------------------------------------------------------------------ the skeleton
    // filled by build() for decorate()
    private var hx = 0f; private var hy = 0f; private var hRot = 0f; private var hScale = 1f
    private var hw = 0.25f; private var hh = 0.19f
    private var bodyPath: Path? = null
    private var headPath: Path? = null
    private var chestY = -0.34f
    private var haunchW = 0.3f
    private var torsoTop = -0.5f
    private val legTop = FloatArray(4); private val legTopY = FloatArray(4)
    private val pawX = FloatArray(4); private val pawY = FloatArray(4)
    private val pawUp = BooleanArray(4)

    private fun coatAmp(b: Breed) = when (b.coat) {
        Coat.BALD -> 0f
        Coat.SHORT -> 0.016f + 0.012f * b.fluff
        Coat.FLUFFY -> 0.024f + 0.012f * b.fluff
        Coat.LONG -> 0.03f + 0.016f * b.fluff
        Coat.CURLY -> 0.02f
    }
    private fun furStep(b: Breed) = if (b.coat == Coat.LONG) 0.04f else if (b.coat == Coat.FLUFFY) 0.03f else 0.024f
    private fun furLock(b: Breed) = if (b.coat == Coat.LONG) 0.95f else if (b.coat == Coat.FLUFFY) 0.7f else 0.45f

    /** How much of the body outline gets fur (short coats: only the chest and shoulders). */
    private fun coatAll(b: Breed) = when (b.coat) {
        Coat.SHORT, Coat.BALD -> 0.15f
        Coat.FLUFFY -> 0.45f
        else -> 0.8f
    }

    private var hanging = false

    private fun build(b: Breed, look: Look, pose: Pose, mo: Motion, time: Float, posture: Int) {
        hanging = posture == HANG || posture == DANGLE
        val ch = 0.86f + 0.3f * b.chonk
        val breath = sin(time * 1.65f + b.seed) * (if (posture == WALK) 0.004f else 0.009f)
        val amp = coatAmp(b)
        val tailUp = when {
            posture == WALK -> 1f
            pose.eyes == Eyes.HAPPY || pose.eyes == Eyes.SPARKLE || pose.mouth == Mouth.BIG || pose.eyes == Eyes.HEART -> 1f
            pose.eyes == Eyes.WIDE -> 0.8f
            else -> 0f
        }
        val happy = tailUp > 0.5f && pose.eyes != Eyes.WIDE
        wag = if (b.kind == Kind.DOG) (if (happy) sin(time * 15f) else sin(time * 2.2f) * 0.12f) else 0f
        val blob = b.kind == Kind.CAPYBARA || b.kind == Kind.HAMSTER || b.kind == Kind.BUNNY
        when (posture) {
            SIT, LOAF -> if (b.kind == Kind.CAPYBARA) { if (posture == SIT) buildCapy(b, pose, mo, time, breath, amp) else buildLoaf(b, pose, mo, time, 0.86f + 0.3f * 0.55f, breath, amp) }
                else if (blob) buildBlob(b, pose, mo, time, ch, breath, amp, posture)
                else if (posture == SIT) buildSit(b, pose, mo, time, ch, breath, amp, if (b.kind == Kind.CAT) tailUp else 0f)
                else buildLoaf(b, pose, mo, time, ch, breath, amp)
            HANG, DANGLE -> buildHang(b, pose, mo, time, ch, breath, amp, posture)
            WALK -> buildWalk(b, pose, mo, time, ch, breath, amp)
        }
    }

    private fun bodyCol(b: Breed) = when (b.fur) {
        Fur.CALICO -> b.base
        else -> b.base
    }

    /** Paws: white socks, dark points or the coat colour. */
    private fun shoe(): Worn? = look?.let { it.worn(Wear.SNEAKERS) ?: it.worn(Wear.BOOTS) }

    private fun pawCol(b: Breed, front: Boolean) = shoe()?.color ?: if (b.kind == Kind.OTTER) b.dark else when (b.fur) {
        Fur.TUXEDO, Fur.MITTED, Fur.BICOLOR, Fur.URAJIRO, Fur.HUSKY, Fur.TRICOLOR, Fur.BLAZE -> b.light
        Fur.POINTS -> b.dark
        Fur.PANDA_FACE -> b.dark
        else -> b.base
    }

    private fun legCol(b: Breed) = when (b.fur) {
        Fur.POINTS, Fur.PANDA_FACE -> b.dark
        Fur.URAJIRO, Fur.HUSKY -> b.light
        else -> b.base
    }

    // ---------------- sitting, seen from the front: the pose people love most
    private fun buildSit(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, breath: Float, amp: Float, tailUp: Float) {
        val sw = 0.15f * ch
        val hwB = 0.31f * ch
        haunchW = hwB
        val neckY = -0.5f
        torsoTop = neckY
        chestY = -0.34f
        val body = path()
        body.moveTo(-sw, neckY)
        body.cubicTo(-sw * 1.18f, -0.37f, -0.2f * ch, -0.28f, -hwB * 0.92f, -0.17f)
        body.cubicTo(-hwB * 1.1f, -0.085f, -hwB * 1.02f, -0.004f, -hwB * 0.68f, 0f)
        body.lineTo(hwB * 0.68f, 0f)
        body.cubicTo(hwB * 1.02f, -0.004f, hwB * 1.1f, -0.085f, hwB * 0.92f, -0.17f)
        body.cubicTo(0.2f * ch, -0.28f, sw * 1.18f, -0.37f, sw, neckY)
        body.cubicTo(sw * 0.5f, neckY - 0.07f, -sw * 0.5f, neckY - 0.07f, -sw, neckY)
        body.close()
        mx.setScale(1f + breath, 1f + breath * 0.7f, 0f, 0f)
        body.transform(mx)
        val all = coatAll(b)
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 1, Mask { _, y, _, _ ->
            when {
                y > -0.03f -> 0f
                y < -0.36f -> 0.9f          // the shoulders under the cheeks
                else -> all
            }
        }, lock = furLock(b))
        bodyPath = fb

        // the tail: a raised one waves behind, a resting one wraps round the feet
        val behindTail = tailUp > 0.5f || b.tail == Tail.CURL
        if (b.winged) frontWings(b, pose, time, sw * 0.7f, -0.37f)
        if (behindTail) tail(b, pose, mo, time, ch, tailUp, SIT)?.let { add(it, tailColor(b), T_TAIL) }
        add(fb, bodyCol(b), T_BODY)

        // hind feet peeking out at the sides
        for (s in intArrayOf(-1, 1)) {
            val f = oval(s * hwB * 0.72f, -0.028f, 0.066f, 0.03f)
            add(f, pawCol(b, false), T_FOOT)
        }
        if (!behindTail) tail(b, pose, mo, time, ch, tailUp, SIT)?.let { add(it, tailColor(b), T_TAIL, hide = behind(fb, -0.07f)) }

        // front legs: straight columns, unless the engine lifts a paw
        frontLegs(b, pose, mo, ch, -0.33f, 0.3f, 0.1f, SIT)
        addBib(b, SIT)

        head(b, pose, mo, time, 0f + mo.headX, -0.615f + breath * 0.35f + mo.headY, pose.lookX * 2f + tiltK * 14f)
        if (groomK > 0.02f) groomPaw(b, time, ch)
    }

    /** Grooming: the right paw comes up to the mouth for a lick, then wipes over the face. */
    private fun groomPaw(b: Breed, time: Float, ch: Float) {
        val i = 1
        val k = groomK
        val sx0 = 0.078f * ch; val sy0 = -0.33f
        val restX = 0.086f * ch; val restY = -0.032f
        headMatrix(0f, 0f, 0f)
        hatPt[0] = 0.035f; hatPt[1] = hh * 0.7f + sin(time * 9f) * 0.012f
        mx.mapPoints(hatPt)
        val px = restX + (hatPt[0] - restX) * k
        val py = restY + (hatPt[1] - restY) * k
        legTop[i] = sx0; legTopY[i] = sy0; pawX[i] = px; pawY[i] = py; pawUp[i] = true
        add(leg(sx0, sy0, px, py + 0.02f, 0.1f, 0.088f), legCol(b), T_LEG)
        add(oval(px, py, 0.056f, 0.052f), pawCol(b, true), T_FOOT + 10 + i)
    }

    private fun frontLegs(b: Breed, pose: Pose, mo: Motion, ch: Float, shoulderY: Float, len: Float, w: Float, posture: Int) {
        for (side in intArrayOf(-1, 1)) {
            if (side == 1 && groomK > 0.02f && posture == SIT) continue
            val s = side.toFloat()
            val i = if (side == -1) 0 else 1
            val sx0 = s * 0.078f * ch
            val ang = if (side == -1) pose.armL else pose.armR
            val grip = if (side == -1) pose.gripL else pose.gripR
            var px: Float; var py: Float
            val raised: Boolean
            if (grip) {
                px = if (side == -1) pose.gLX else pose.gRX
                py = if (side == -1) pose.gLY else pose.gRY
                raised = true
            } else if (b.kind == Kind.OTTER && posture == SIT && ang <= 40f) {
                // otters sit up with their little hands together at the chest
                px = s * 0.035f; py = shoulderY + 0.07f
                raised = true
            } else if (posture == DANGLE && ang > 140f && pose.splay < 0.01f) {
                // floating on a string, reaching for something: one paw stays up, out beside the head
                px = s * 0.28f * ch; py = -0.98f
                raised = true
            } else if ((pose.holding && ang <= 40f) || ang < -20f) {
                // paws come together in front of the chest round whatever they hold
                val a = Math.toRadians(ang.coerceIn(-90f, 40f).toDouble()).toFloat()
                val l = len * 0.92f + (if (side == -1) pose.armLenL else pose.armLenR) * 0.6f
                px = sx0 + s * sin(a) * l
                py = shoulderY + cos(a) * l
                raised = true
            } else if (posture == DANGLE) {
                if (pose.splay > 0.01f) {
                    // falling: legs spread out and down like a little parachute, paws fluttering a touch
                    val f = pose.splay.coerceIn(0f, 1f)
                    val flutter = ((ang - 120f) / 40f).coerceIn(-1f, 1f) * 0.02f
                    px = sx0 + s * (0.04f + 0.16f * f) * ch
                    py = shoulderY + len * (0.9f - 0.34f * f) + flutter
                } else {
                    // picked up or carried: the front legs just hang, a little apart, and sway with the body
                    val sway = ((ang - 15f) / 30f).coerceIn(-1f, 1f) * 0.012f + pose.legSwing * 0.25f
                    px = sx0 + s * 0.012f + sway
                    py = shoulderY + len * 0.94f
                }
                raised = true
            } else if (ang > 40f) {
                // a paw raised the way cats really do it: up in front, toward you, then beside the cheek,
                // with the toe beans showing. Never a stiff leg swung out to the side.
                val r = ((ang - 40f) / 125f).coerceIn(0f, 1f)
                val e = r * r * (3f - 2f * r)
                px = s * (0.1f + 0.165f * e) * ch
                py = -0.08f - 0.52f * e
                raised = true
            } else {
                px = s * 0.086f * ch; py = -0.032f
                raised = false
            }
            legTop[i] = sx0; legTopY[i] = shoulderY; pawX[i] = px; pawY[i] = py; pawUp[i] = raised
            val lp = leg(sx0, shoulderY, px, py, w, w * 0.86f)
            // a resting front leg grows out of the chest: no hard outline, just the contour lines
            add(lp, legCol(b), if (raised) T_LEG else T_LEG + 20 + i, ink = raised)
            val near = if (raised && posture == SIT && !grip && ang > 40f) 1f + 0.22f * sin(((ang - 40f) / 125f).coerceIn(0f, 1f) * PI.toFloat()) else 1f
            val paw = if (raised) oval(px, py, 0.056f * near, 0.052f * near) else oval(px, py, 0.062f, 0.038f)
            add(paw, pawCol(b, true), T_FOOT + 10 + i)
        }
    }

    // ---------------- round bodies: a capybara barrel, a hamster ball, a bunny bun
    private fun buildBlob(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, breath: Float, amp: Float, posture: Int) {
        val capy = b.kind == Kind.CAPYBARA
        val ham = b.kind == Kind.HAMSTER
        val w = (if (capy) 0.34f else if (ham) 0.3f else 0.3f) * ch * (if (posture == LOAF) 1.08f else 1f)
        val top = (if (capy) -0.56f else if (ham) -0.5f else -0.54f) * (if (posture == LOAF) 0.8f else 1f)
        haunchW = w
        torsoTop = top
        chestY = top * 0.55f
        val body = path()
        body.moveTo(-w * 0.78f, 0f)
        body.cubicTo(-w * 1.08f, -0.02f, -w * 1.08f, top * 0.55f, -w * 0.88f, top * 0.8f)
        body.cubicTo(-w * 0.66f, top * 1.02f, w * 0.66f, top * 1.02f, w * 0.88f, top * 0.8f)
        body.cubicTo(w * 1.08f, top * 0.55f, w * 1.08f, -0.02f, w * 0.78f, 0f)
        body.close()
        mx.setScale(1f + breath * 1.3f, 1f + breath, 0f, 0f)
        body.transform(mx)
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 5, Mask { _, y, _, _ -> if (y > -0.03f) 0f else coatAll(b) + 0.2f }, lock = furLock(b))
        bodyPath = fb
        tail(b, pose, mo, time, ch, 0f, posture)?.let { add(it, tailColor(b), T_TAIL) }
        if (b.winged) frontWings(b, pose, time, w * 0.5f, top * 0.78f)
        add(fb, bodyCol(b), T_BODY)
        // a pale tummy
        if (!capy && look?.wears(Wear.SWEATER) != true) {
            val bel = path()
            rect.set(-w * 0.5f, top * 0.6f, w * 0.5f, -0.012f)
            bel.addOval(rect, Path.Direction.CW)
            add(furry(bel, 0.012f, 0.02f, b.seed + 5, sweep = 0.6f), b.light, T_BIB, ink = false)
        }
        // big hind feet for a bunny, little ones otherwise
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val i = if (side == -1) 2 else 3
            val fw = if (b.kind == Kind.BUNNY) 0.1f else 0.06f
            pawX[i] = s * w * 0.66f; pawY[i] = -0.026f; pawUp[i] = false
            add(oval(s * w * 0.66f, -0.026f, fw, 0.03f), pawCol(b, false), T_FOOT + 10 + i)
        }
        // front paws: tucked at the chest (hamster, bunny) or short legs on the ground (capybara)
        val armL = pose.armL; val armR = pose.armR
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val i = if (side == -1) 0 else 1
            val ang = if (side == -1) armL else armR
            val up = ang > 40f || pose.holding
            if (capy && !up) {
                val x0 = s * 0.12f
                legTop[i] = x0; legTopY[i] = top * 0.45f; pawX[i] = x0; pawY[i] = -0.03f; pawUp[i] = false
                add(leg(x0, top * 0.45f, x0, -0.03f, 0.1f, 0.09f), legCol(b), T_LEG + 20 + i, ink = false)
                add(oval(x0, -0.03f, 0.058f, 0.032f), pawCol(b, true), T_FOOT + 10 + i)
            } else {
                val sx0 = s * w * 0.42f; val sy0 = top * 0.62f
                val px: Float; val py: Float
                if (up && (ang < -20f || (pose.holding && ang <= 40f))) {
                    // little hands together round what they hold
                    val a = Math.toRadians(ang.coerceIn(-90f, 40f).toDouble()).toFloat()
                    px = sx0 + s * sin(a) * 0.16f; py = sy0 + cos(a) * 0.16f
                } else if (up) {
                    // a little hand comes up beside the cheek
                    val r = ((ang - 40f) / 125f).coerceIn(0f, 1f)
                    val e = r * r * (3f - 2f * r)
                    px = s * (0.075f + 0.225f * e); py = top * (0.74f + 0.28f * e)
                } else { px = s * 0.075f; py = top * 0.74f }
                legTop[i] = sx0; legTopY[i] = sy0; pawX[i] = px; pawY[i] = py; pawUp[i] = true
                if (up) add(leg(sx0, sy0, px, py, 0.075f, 0.065f), legCol(b), T_LEG)
                add(oval(px, py, 0.034f, 0.028f), if (ham) 0xFFF3B3B8.toInt() else pawCol(b, true), T_FOOT)
            }
        }
        val hy = if (posture == LOAF) top - 0.02f else top - (if (capy) 0.02f else 0.03f)
        head(b, pose, mo, time, mo.headX, hy + breath * 0.4f + mo.headY, tiltK * 12f)
    }

    // ---------------- capybaras: a calm pear with short sturdy legs and a big gentle head
    private fun buildCapy(b: Breed, pose: Pose, mo: Motion, time: Float, breath: Float, amp: Float) {
        val baby = b.head > 1.05f    // a baby: a shorter body under a bigger head
        val k = (0.95f + 0.1f * b.chonk) * (if (baby) 0.94f else 1f)
        val hip = 0.29f * k          // half-width at the haunches: the same family as the cats, never a box
        val sh = 0.19f * k           // the shoulders are narrower, so the head reads as the widest thing
        val top = if (baby) -0.44f else -0.52f
        haunchW = hip
        torsoTop = top
        chestY = -0.34f
        val body = path()
        body.moveTo(-sh, top)
        body.cubicTo(-sh * 1.2f, -0.4f, -hip * 0.98f, -0.3f, -hip, -0.15f)
        body.cubicTo(-hip * 1.02f, -0.06f, -hip * 0.94f, -0.004f, -hip * 0.7f, 0f)
        body.lineTo(hip * 0.7f, 0f)
        body.cubicTo(hip * 0.94f, -0.004f, hip * 1.02f, -0.06f, hip, -0.15f)
        body.cubicTo(hip * 0.98f, -0.3f, sh * 1.2f, -0.4f, sh, top)
        body.cubicTo(sh * 0.5f, top - 0.05f, -sh * 0.5f, top - 0.05f, -sh, top)
        body.close()
        mx.setScale(1f + breath, 1f + breath * 0.7f, 0f, 0f)
        body.transform(mx)
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 6, Mask { _, y, _, _ -> if (y > -0.03f) 0f else 0.55f }, lock = furLock(b))
        bodyPath = fb
        add(fb, bodyCol(b), T_BODY)
        // hind feet tucked at the sides
        for (side in intArrayOf(-1, 1)) {
            val i = if (side == -1) 2 else 3
            pawX[i] = side * hip * 0.72f; pawY[i] = -0.026f; pawUp[i] = false
            add(oval(side * hip * 0.72f, -0.026f, 0.062f, 0.03f), pawCol(b, false), T_FOOT + 10 + i)
        }
        // short, sturdy front legs, a little apart
        if (baby) frontLegs(b, pose, mo, 1.02f, -0.26f, 0.23f, 0.1f, SIT)
        else frontLegs(b, pose, mo, 1.08f, -0.31f, 0.28f, 0.108f, SIT)
        head(b, pose, mo, time, mo.headX, (if (baby) -0.53f else -0.6f) + breath * 0.35f + mo.headY, pose.lookX * 2f + tiltK * 12f)
        if (groomK > 0.02f) groomPaw(b, time, 1.08f)
    }

    // ---------------- loafing / napping: legs tucked, a warm bread shape
    private fun buildLoaf(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, breath: Float, amp: Float) {
        val w = 0.36f * ch
        haunchW = w
        torsoTop = -0.4f
        chestY = -0.22f
        val body = path()
        body.moveTo(-w, 0f)
        body.cubicTo(-w * 1.06f, -0.2f, -w * 0.62f, -0.4f, 0f, -0.41f)
        body.cubicTo(w * 0.62f, -0.4f, w * 1.06f, -0.2f, w, 0f)
        body.close()
        mx.setScale(1f + breath * 1.2f, 1f + breath, 0f, 0f)
        body.transform(mx)
        val all = coatAll(b)
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 2, Mask { _, y, _, _ -> if (y > -0.03f) 0f else if (y < -0.3f) 0.7f else all }, lock = furLock(b))
        bodyPath = fb
        if (b.winged) frontWings(b, pose, time, w * 0.4f, -0.28f)
        add(fb, bodyCol(b), T_BODY)
        // paw tips peek out in front
        for (side in intArrayOf(-1, 1)) {
            val i = if (side == -1) 0 else 1
            pawX[i] = side * 0.075f; pawY[i] = -0.02f; pawUp[i] = false
            legTop[i] = pawX[i]; legTopY[i] = -0.1f
            add(oval(side * 0.075f, -0.022f, 0.055f, 0.03f), pawCol(b, true), T_FOOT + 10 + i)
        }
        tail(b, pose, mo, time, ch, 0f, LOAF)?.let { add(it, tailColor(b), T_TAIL, hide = behind(fb, -0.075f)) }
        addBib(b, LOAF)
        head(b, pose, mo, time, mo.headX, -0.43f + breath * 0.5f + mo.headY, tiltK * 10f)
    }

    // ---------------- hanging from the paws ("hang in there"): head between the arms, legs loose
    private fun buildHang(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, breath: Float, amp: Float, posture: Int) {
        val swing = pose.legSwing
        val bw = 0.165f * ch
        haunchW = bw * 1.25f
        torsoTop = -0.6f
        chestY = -0.46f
        val body = path()
        body.moveTo(-bw * 0.9f, -0.6f)
        body.cubicTo(-bw * 1.2f, -0.46f, -bw * 1.3f, -0.3f, -bw * 0.95f + swing * 0.3f, -0.16f)
        body.cubicTo(-bw * 0.5f + swing * 0.5f, -0.08f, bw * 0.5f + swing * 0.5f, -0.08f, bw * 0.95f + swing * 0.3f, -0.16f)
        body.cubicTo(bw * 1.3f, -0.3f, bw * 1.2f, -0.46f, bw * 0.9f, -0.6f)
        body.cubicTo(bw * 0.4f, -0.66f, -bw * 0.4f, -0.66f, -bw * 0.9f, -0.6f)
        body.close()
        val all = coatAll(b)
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 3, Mask { _, y, _, ny -> if (ny > 0.7f) 0.9f else if (y < -0.45f) 0.8f else all }, lock = furLock(b))
        bodyPath = fb
        tail(b, pose, mo, time, ch, 0f, HANG)?.let { add(it, tailColor(b), T_TAIL) }
        // back legs dangle from the hips, swinging a beat behind the body
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val i = if (side == -1) 2 else 3
            val hx0 = s * bw * 0.62f + swing * 0.4f
            val kick = sin(time * 2.2f + s * 1.3f) * 0.012f
            val fx = s * bw * 0.72f + swing * 1.5f + kick
            val fy = -0.02f + abs(kick)
            legTop[i] = hx0; legTopY[i] = -0.22f; pawX[i] = fx; pawY[i] = fy; pawUp[i] = false
            add(leg(hx0, -0.22f, fx, fy, 0.11f, 0.08f), legCol(b), T_LEG)
            add(oval(fx, fy, 0.052f, 0.036f), pawCol(b, false), T_FOOT + 10 + i)
        }
        if (b.winged) frontWings(b, pose, time, bw * 0.6f, -0.48f)
        add(fb, bodyCol(b), T_BODY)
        addBib(b, HANG)
        if (posture == HANG) {
            // front legs reach up and out to the hold, the head sits between them
            for (side in intArrayOf(-1, 1)) {
                val s = side.toFloat()
                val i = if (side == -1) 0 else 1
                val sx0 = s * 0.11f * ch
                val gx = if (side == -1 && pose.gripL) pose.gLX else if (side == 1 && pose.gripR) pose.gRX else s * 0.2f
                val gy = if (side == -1 && pose.gripL) pose.gLY else if (side == 1 && pose.gripR) pose.gRY else -1.04f
                legTop[i] = sx0; legTopY[i] = -0.56f; pawX[i] = gx; pawY[i] = gy; pawUp[i] = true
                add(leg(sx0, -0.56f, gx, gy + 0.02f, 0.1f, 0.082f, s * 0.02f), legCol(b), T_LEG)
                add(oval(gx, gy, 0.056f, 0.05f), pawCol(b, true), T_FOOT + 10 + i)
            }
        } else {
            frontLegs(b, pose, mo, ch, -0.55f, 0.3f, 0.095f, DANGLE)
        }
        head(b, pose, mo, time, mo.headX * 0.5f, -0.7f + mo.headY, 0f, 0.96f)
    }

    // ---------------- walking, seen from the side (the head still looks at you)
    private fun buildWalk(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, breath: Float, amp: Float) {
        // on a wall the legs bend and the body hugs it, the way a cat goes up a tree
        val legL = 0.24f * b.legs * (1f - 0.3f * pose.headLevel)
        val half = 0.27f * b.long
        val th = 0.135f * (0.92f + 0.2f * b.chonk)
        val ty = -(legL + th * 0.9f)
        val ph = pose.walk
        val bob = abs(sin(ph)) * 0.012f
        haunchW = half
        torsoTop = ty - th
        chestY = ty
        val body = path()
        body.moveTo(-half - 0.04f, ty + 0.01f - bob)
        body.cubicTo(-half - 0.04f, ty - th * 1.05f - bob, -half * 0.55f, ty - th * 1.08f - bob, 0f, ty - th * 0.98f - bob)
        body.cubicTo(half * 0.6f, ty - th * 0.95f - bob, half + 0.06f, ty - th * 1.0f - bob, half + 0.06f, ty - 0.01f - bob)
        body.cubicTo(half + 0.06f, ty + th * 0.9f - bob, half * 0.5f, ty + th * 1.05f - bob, 0f, ty + th * 1.02f - bob)
        body.cubicTo(-half * 0.6f, ty + th * 1.05f - bob, -half - 0.04f, ty + th * 0.9f - bob, -half - 0.04f, ty + 0.01f - bob)
        body.close()
        val fb = furry(body, amp, furStep(b), b.seed * 13 + 4, Mask { _, _, _, ny -> if (ny < -0.5f) 0.5f else 1f }, lock = furLock(b))
        bodyPath = fb
        val stride = 0.075f * (1f - pose.fly)
        // phases: far hind, far front go behind the body
        val phases = floatArrayOf(0f, PI.toFloat() * 0.5f, PI.toFloat(), PI.toFloat() * 1.5f)
        val xsLeg = floatArrayOf(-half * 0.62f, half * 0.7f, -half * 0.62f, half * 0.7f)
        // wings: in the air they beat (the far one shows above the back), on the ground they lie folded along it
        val fly = if (b.winged) pose.fly else 0f
        val wx = -half * 0.05f; val wy = ty - th * 0.86f - bob
        val r = raise(pose)
        if (fly > 0.01f) sideWing(b, wx + 0.015f, wy - 0.01f, r * 0.94f + 0.03f, fly, true)
        tail(b, pose, mo, time, ch, 1f - 0.5f * fly, WALK)?.let { add(it, tailColor(b), T_TAIL) }
        for (pass in 0..1) {
            if (pass == 1) add(fb, bodyCol(b), T_BODY)
            for (k in 0..3) {
                val far = k == 0 || k == 1
                if ((pass == 0) != far) continue
                val f = ph + phases[k]
                val hind = k == 0 || k == 2
                val hx0 = xsLeg[k] + (if (far) 0.025f else 0f)
                val hy0 = ty + th * 0.4f - bob
                // flying: front paws fold up under the chest, back legs trail out behind
                val tuckX = if (hind) -0.17f else 0.07f
                val tuckY = hy0 + (if (hind) 0.085f else 0.1f) + sin(time * 2.1f + k) * 0.008f
                val gx = xsLeg[k] + sin(f) * stride + (if (far) 0.025f else 0f)
                val lift = max(0f, cos(f)) * 0.045f
                val fx = gx + (hx0 + tuckX - gx) * fly
                val fy = (-0.025f - lift) + (tuckY - (-0.025f - lift)) * fly
                val col = if (far) Colors.darken(legCol(b), 0.12f) else legCol(b)
                legTop[k] = hx0; legTopY[k] = hy0; pawX[k] = fx; pawY[k] = fy + 0.005f; pawUp[k] = false
                add(leg(hx0, hy0, fx, fy, if (hind) 0.12f else 0.1f, 0.078f, if (hind) -0.025f else 0.012f), col, T_LEG)
                add(oval(fx + 0.012f, fy + 0.003f, 0.05f, 0.03f), if (far) Colors.darken(pawCol(b, !hind), 0.1f) else pawCol(b, !hind), T_FOOT + 10 + k)
            }
        }
        if (b.winged) {
            if (fly > 0.01f) sideWing(b, wx, wy, r, fly, false)
            else sideWing(b, wx + 0.02f, wy + 0.02f, 0f, 0f, false)
        }
        // on a wall the head comes forward over the shoulders and stays level, so the face looks at you upright
        val lv = pose.headLevel
        val level = -pose.tilt * pose.facing * lv
        head(b, pose, mo, time, half + 0.02f + 0.07f * lv + mo.headX, ty - th - 0.13f + 0.1f * lv - bob + mo.headY, -6f * (1f - lv) + level, 0.94f)
    }


    // ------------------------------------------------------------------ gifts: wings, clouds, flowers, stars
    private var wingN = 0
    private val wingLine = arrayOfNulls<Path>(4)
    private val wingTipArea = arrayOfNulls<Path>(4)
    private val wingFar = BooleanArray(4)

    private fun sstep(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * (3f - 2f * x) }

    /** Wings grow with the creature: small on a little one, grand on a mighty one. */
    private fun wingSize(): Float = when (look?.form ?: 1) { 0 -> 0.42f; 2 -> 0.56f; else -> 0.46f }

    /** 0 = wings down, 1 = wings up. The downstroke is the quick one; gliding holds them out. */
    private fun raise(pose: Pose): Float {
        val tp = (2.0 * PI).toFloat()
        val ph = (((pose.flap % tp) + tp) % tp) / tp
        val beat = if (ph < 0.38f) 1f - sstep(ph / 0.38f) else sstep((ph - 0.38f) / 0.62f)
        return 0.45f + (beat - 0.45f) * pose.flapAmt.coerceIn(0f, 1f)
    }

    /** One wing, root at the origin, reaching along +x; the leading edge is up (-y), feathers below. */
    private fun wingShape(out: Path) {
        // long and tapering, about three times as long as it is deep: a wing, not a fan
        out.moveTo(0f, 0.05f)
        out.cubicTo(0.04f, -0.11f, 0.26f, -0.2f, 0.52f, -0.19f)
        out.cubicTo(0.76f, -0.18f, 0.96f, -0.11f, 1.02f, -0.02f)
        lobe(out, 1.02f, -0.02f, 0.82f, 0.07f, 0.06f)
        lobe(out, 0.82f, 0.07f, 0.62f, 0.11f, 0.055f)
        lobe(out, 0.62f, 0.11f, 0.42f, 0.125f, 0.05f)
        lobe(out, 0.42f, 0.125f, 0.22f, 0.115f, 0.045f)
        out.cubicTo(0.12f, 0.11f, 0.03f, 0.095f, 0f, 0.05f)
        out.close()
    }

    /** A rounded feather end bulging out from the trailing edge. */
    private fun lobe(out: Path, x0: Float, y0: Float, x1: Float, y1: Float, bulge: Float) {
        val dx = x1 - x0; val dy = y1 - y0; val l = sqrt(dx * dx + dy * dy)
        val nx = dy / l; val ny = -dx / l
        out.cubicTo(x0 + dx * 0.08f + nx * bulge, y0 + dy * 0.08f + ny * bulge, x0 + dx * 0.82f + nx * bulge, y0 + dy * 0.82f + ny * bulge, x1, y1)
    }

    private fun addWing(b: Breed, rx: Float, ry: Float, angle: Float, len: Float, thick: Float, mirror: Boolean, far: Boolean) {
        val s = wingSize()
        mx.reset()
        mx.postScale(len * s, thick * s)
        mx.postRotate(angle)
        if (mirror) mx.postScale(-1f, 1f)
        mx.postTranslate(rx, ry)
        val local = path(); wingShape(local)
        val w = path(); local.transform(mx, w)
        val i = wingN.coerceAtMost(3)
        // the covert line and the gaps between the long feathers
        val ln = path()
        ln.moveTo(0.07f, 0.0f); ln.cubicTo(0.26f, -0.1f, 0.56f, -0.12f, 0.88f, -0.06f)
        ln.moveTo(0.82f, 0.07f); ln.lineTo(0.74f, -0.055f)
        ln.moveTo(0.62f, 0.11f); ln.lineTo(0.55f, -0.07f)
        ln.moveTo(0.42f, 0.125f); ln.lineTo(0.36f, -0.06f)
        val lw = path(); ln.transform(mx, lw); wingLine[i] = lw
        // the long outer feathers can be a different colour
        if (b.wingTip != b.wing) {
            val tip = path()
            tip.moveTo(0.4f, -0.105f); tip.cubicTo(0.56f, -0.12f, 0.72f, -0.1f, 0.88f, -0.06f)
            tip.lineTo(1.3f, -0.08f); tip.lineTo(1.3f, 0.5f); tip.lineTo(0.4f, 0.5f); tip.close()
            val tw = path(); tip.transform(mx, tw); wingTipArea[i] = tw
        } else wingTipArea[i] = null
        wingFar[i] = far
        add(w, if (far) Colors.darken(b.wing, 0.13f) else b.wing, T_WING + i, grain = false)
        wingN++
    }

    /** Seen from the front: wings behind the shoulders, folded up and out, with a ruffle now and then.
     *  Hovering ([Pose.fly] while sitting) they open and beat. */
    private fun frontWings(b: Breed, pose: Pose, time: Float, sx: Float, sy: Float) {
        val spread = pose.fly.coerceIn(0f, 1f)
        val ph = ((time + b.seed * 1.7f) % 7.5f)
        val ruffle = if (ph < 0.7f) sin(ph / 0.7f * PI.toFloat()) * (0.6f + 0.4f * sin(ph * 38f)) else 0f
        val r = raise(pose)
        val ang = (-30f - ruffle * 12f) * (1f - spread) + (-6f - 60f * r) * spread
        val len = (0.84f + ruffle * 0.08f) * (1f - spread) + (0.88f + 0.12f * r) * spread
        for (side in intArrayOf(1, -1)) addWing(b, side * sx, sy, ang, len, 1f, side < 0, false)
    }

    /** Seen from the side: [r] 0 down .. 1 up while flying ([fly] > 0); folded along the back otherwise. */
    private fun sideWing(b: Breed, rx: Float, ry: Float, r: Float, fly: Float, far: Boolean) {
        val fa = -176f; val fl = 0.86f; val ft = 0.56f
        val aa = -182f + 76f * r + (if (far) 15f else 0f)
        val al = (0.95f + 0.2f * r) * (if (far) 0.9f else 1f); val at = 0.92f + 0.08f * r
        val f = fly.coerceIn(0f, 1f)
        // the side view mirrors the wing so the leading edge faces forward
        addWing(b, rx, ry, fa + (aa - fa) * f, fl + (al - fl) * f, -(ft + (at - ft) * f), false, far)
    }

    private fun wingMarks(c: Canvas, p: Piece, b: Breed, i: Int) {
        val tip = wingTipArea[i]
        if (tip != null) {
            c.save(); c.clipPath(p.path!!)
            fill.color = if (wingFar[i]) Colors.darken(b.wingTip, 0.13f) else b.wingTip
            c.drawPath(tip, fill)
            c.restore()
        }
        if (unitPx > 34f) {
            line.color = Colors.alpha(edge(p.color), 0.5f); line.strokeWidth = ow * 0.85f
            wingLine[i]?.let { c.drawPath(it, line) }
        }
    }

    private var cloudX = 0f; private var cloudY = 0f; private var cloudW = 0.2f

    /** A small cloud of its own, floating over the head. It gathers and darkens before thunder. */
    private fun cloud(b: Breed, pose: Pose, time: Float) {
        val z = pose.gift.coerceIn(0f, 1f)
        val gather = if (b.gift == Gift.THUNDER) sstep(z / 0.5f) * (1f - sstep((z - 0.78f) / 0.22f)) else 0f
        val base = when (look?.form ?: 1) { 0 -> 0.14f; 2 -> 0.22f; else -> 0.18f }
        val w = base * (1f + 0.22f * gather)
        headMatrix(0f, 0f, 0f)
        hatPt[0] = 0f; hatPt[1] = -hh * 1.05f
        mx.mapPoints(hatPt)
        cloudW = w
        cloudX = hatPt[0] + sin(time * 0.62f + b.seed) * 0.035f * (1f - gather) + 0.36f * gather
        cloudY = hatPt[1] - 0.16f - w * 0.5f + sin(time * 1.05f) * 0.014f
        val h = w * 0.72f
        val cp = path()
        val x = cloudX; val y = cloudY + h * 0.5f
        cp.moveTo(x - w * 0.86f, y)
        cp.cubicTo(x - w * 1.22f, y, x - w * 1.18f, y - h * 0.78f, x - w * 0.68f, y - h * 0.66f)
        cp.cubicTo(x - w * 0.62f, y - h * 1.32f, x + w * 0.02f, y - h * 1.42f, x + w * 0.12f, y - h * 0.9f)
        cp.cubicTo(x + w * 0.38f, y - h * 1.24f, x + w * 0.98f, y - h * 1.08f, x + w * 0.84f, y - h * 0.46f)
        cp.cubicTo(x + w * 1.24f, y - h * 0.4f, x + w * 1.2f, y, x + w * 0.86f, y)
        cp.close()
        val calm = if (b.gift == Gift.THUNDER) 0xFFC5CDD9.toInt() else 0xFFDCE4EE.toInt()
        val storm = 0xFF6E798C.toInt()
        val strike = b.gift == Gift.THUNDER && z > 0.52f && z < 0.72f
        val col = if (strike && sin(time * 47f) > 0.2f) 0xFFF4F1E4.toInt() else Colors.mix(calm, storm, gather)
        add(cp, col, T_CLOUD, grain = false)
    }

    private fun cloudMarks(c: Canvas, b: Breed, pose: Pose, time: Float) {
        // a flat, slightly darker belly, the way clouds are lit from above
        val h = cloudW * 0.72f
        val by = cloudY + h * 0.5f
        fill.color = 0x1A1E2A3C
        c.drawRect(cloudX - cloudW * 1.4f, by - h * 0.32f, cloudX + cloudW * 1.4f, by + 0.01f, fill)
    }

    private val bolt = Path()

    private fun giftOverlay(c: Canvas, b: Breed, pose: Pose, time: Float, posture: Int) {
        val z = pose.gift.coerceIn(0f, 1f)
        when (b.gift) {
            Gift.THUNDER -> {
                val by = cloudY + cloudW * 0.36f
                if (z > 0.52f && z < 0.72f && sin(time * 47f) > -0.4f) {
                    // one bolt from the cloud to the ground beside it, never at anyone
                    val x0 = cloudX + cloudW * 0.2f; val x1 = max(0.5f, cloudX + 0.12f)
                    val n = 5
                    bolt.reset(); bolt.moveTo(x0, by)
                    for (k in 1..n) {
                        val t = k / n.toFloat()
                        val zig = if (k == n) 0f else (if (k % 2 == 0) -1f else 1f) * 0.05f
                        bolt.lineTo(x0 + (x1 - x0) * t + zig, by + (-0.01f - by) * t)
                    }
                    line.strokeWidth = 0.05f; line.color = 0xFF3B2A26.toInt(); c.drawPath(bolt, line)
                    line.strokeWidth = 0.028f; line.color = 0xFFFFD84A.toInt(); c.drawPath(bolt, line)
                }
                if (z > 0.56f && z < 0.94f) {
                    // a moment of static: tiny sparks dance on the fur
                    line.strokeWidth = max(0.012f, ow); line.color = 0xFFFFC93A.toInt()
                    val k = ((time * 9f).toInt())
                    for (i in 0..2) {
                        val a = (h(b.seed + k, i) * 2f - 1f) * 2.2f - PI.toFloat() / 2f
                        val rr = 0.3f + 0.08f * h(b.seed + k, i + 7)
                        val sx = cos(a) * rr; val sy = torsoTop * 0.7f + sin(a) * rr
                        c.drawLine(sx, sy, sx + 0.025f, sy - 0.03f, line)
                        c.drawLine(sx + 0.025f, sy - 0.03f, sx + 0.01f, sy - 0.035f, line)
                        c.drawLine(sx + 0.01f, sy - 0.035f, sx + 0.035f, sy - 0.07f, line)
                    }
                }
            }
            Gift.RAIN -> {
                // a gentle shower when the gift is on, the odd drop otherwise
                val by = cloudY + cloudW * 0.4f
                val heavy = z > 0.05f
                line.strokeWidth = max(0.014f, ow); line.color = 0xFF7FB2E5.toInt()
                val n = if (heavy) 5 else 1
                for (i in 0 until n) {
                    val sp = if (heavy) 1.6f else 0.45f
                    val t = ((time * sp + h(b.seed, i)) % 1f)
                    if (!heavy && t > 0.5f) continue
                    val dx = cloudX + (h(b.seed, i + 3) - 0.5f) * cloudW * 1.5f
                    val dy = by + t * (if (heavy) 0.5f else 0.3f)
                    line.alpha = ((1f - t) * 255).toInt()
                    c.drawLine(dx, dy, dx - 0.008f, dy + 0.04f, line)
                }
                line.alpha = 255
            }
            Gift.GLOW -> {
                // a little crescent moon in the fur of its forehead, glowing softly (brightest at night)
                val k = (0.6f + 0.4f * z) * (0.9f + 0.1f * sin(time * 2.2f))
                c.save(); c.translate(hx, hy); c.rotate(hRot); c.scale(hScale, hScale)
                val mx0 = 0f; val my0 = -hh * 0.42f
                fill.color = Colors.alpha(0xFFFFE9A8.toInt(), 0.28f * k)
                c.drawCircle(mx0, my0, 0.085f, fill)
                fill.color = Colors.alpha(0xFFFFF4CC.toInt(), 0.95f * k)
                c.drawCircle(mx0, my0, 0.045f, fill)
                // the bite out of it, in the fur colour
                fill.color = b.base
                c.drawCircle(mx0 + 0.022f, my0 - 0.012f, 0.037f, fill)
                c.restore()
            }
            Gift.FROST -> {
                // a few snowflakes always drift down round it; more, and frosty breath, when the gift is on
                val n = if (z > 0.05f) 5 else 2
                line.color = 0xFF9CCBEA.toInt(); line.strokeWidth = max(0.008f, ow * 0.7f)
                for (i in 0 until n) {
                    val t = ((time * 0.22f + h(b.seed, i + 20)) % 1f)
                    val fx = (h(b.seed, i + 30) - 0.5f) * 0.9f + sin(time * 1.3f + i) * 0.04f
                    val fy = torsoTop - 0.45f + t * 0.6f
                    line.alpha = (sin(t * PI.toFloat()) * 255).toInt()
                    flake(c, fx, fy, 0.022f + 0.008f * h(b.seed, i), time * 0.8f + i)
                }
                line.alpha = 255
                if (z > 0.05f) frostBreath(c, z, time)
            }
            Gift.BUBBLES -> {
                // bubbles float up from its mouth: one now and then, a stream when the gift is on
                headMatrix(0f, 0f, 0f)
                hatPt[0] = hw * 0.1f; hatPt[1] = hh * 0.75f
                mx.mapPoints(hatPt)
                val n = if (z > 0.05f) 4 else 1
                val sp = if (z > 0.05f) 0.8f else 0.3f
                for (i in 0 until n) {
                    val t = ((time * sp + i / n.toFloat()) % 1f)
                    val bx = hatPt[0] + 0.05f + t * 0.12f + sin(time * 3f + i * 2f) * 0.025f
                    val by = hatPt[1] - t * 0.7f
                    val r = 0.022f + 0.03f * t
                    val a = if (t < 0.15f) t / 0.15f else 1f - (t - 0.15f) / 0.85f * 0.6f
                    fill.color = Colors.alpha(0xFFDDF1FF.toInt(), 0.45f * a)
                    c.drawPath(oval(bx, by, r, r), fill)
                    line.color = Colors.alpha(0xFF7FB8E0.toInt(), a); line.strokeWidth = max(0.008f, ow * 0.8f)
                    c.drawCircle(bx, by, r, line)
                    fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.9f * a)
                    c.drawPath(oval(bx - r * 0.35f, by - r * 0.35f, r * 0.22f, r * 0.18f), fill)
                }
            }
            else -> {}
        }
    }

    private fun flake(c: Canvas, x: Float, y: Float, r: Float, rot: Float) {
        for (k in 0..2) {
            val a = rot + k * PI.toFloat() / 3f
            val dx = cos(a) * r; val dy = sin(a) * r
            c.drawLine(x - dx, y - dy, x + dx, y + dy, line)
        }
    }

    private fun frostBreath(c: Canvas, z: Float, time: Float) {
        run {
                // frosty breath: little puffs from the mouth that grow and fade
                headMatrix(0f, 0f, 0f)
                hatPt[0] = hw * 0.15f; hatPt[1] = hh * 0.82f
                mx.mapPoints(hatPt)
                for (i in 0..2) {
                    val t = ((time * 1.4f + i / 3f) % 1f)
                    fill.color = Colors.alpha(0xFFF2F8FF.toInt(), (1f - t) * 0.85f * z)
                    val r = 0.02f + 0.05f * t
                    c.drawPath(oval(hatPt[0] + 0.04f + t * 0.16f, hatPt[1] + 0.02f - t * 0.05f, r, r * 0.8f), fill)
                }
        }
    }

    private fun giftOverlay2(c: Canvas, b: Breed, pose: Pose, time: Float, posture: Int) {
        val z = pose.gift.coerceIn(0f, 1f)
        when (b.gift) {
            Gift.SPARKS -> if (tailOk) {
                // embers at the tail tip, flickering
                val tx = tailX[8]; val ty2 = tailY[8]
                for (i in 0..1) {
                    val f = 0.6f + 0.4f * sin(time * (9f + i * 4f) + i)
                    fill.color = Colors.alpha(if (i == 0) 0xFFFF8A2A.toInt() else 0xFFFFD36A.toInt(), f * (0.7f + 0.3f * z))
                    c.drawPath(oval(tx + (i - 0.5f) * 0.03f, ty2 - 0.02f * i, 0.034f - i * 0.01f, 0.034f - i * 0.01f), fill)
                }
                // a spark or two jumping off the tail tip
                val n = if (z > 0.05f) 3 else 1
                for (i in 0 until n) {
                    val t = ((time * 1.1f + i / n.toFloat()) % 1f)
                    fill.color = Colors.alpha(0xFFFFB347.toInt(), 1f - t)
                    sparkle(c, tailX[8] + (h(b.seed, i + (time * 1.1f).toInt()) - 0.5f) * 0.12f, tailY[8] - t * 0.18f, 0.02f * (1f - t * 0.5f))
                }
            }
            Gift.BREEZE -> {
                // a leaf or two blown round it, a little whirl when the gift is on
                for (i in 0..(if (z > 0.05f) 2 else 0)) {
                    val a = time * 2.4f + i * 2.1f
                    val lx = cos(a) * 0.42f; val ly = torsoTop * 0.6f + sin(a) * 0.12f - i * 0.05f
                    leaf(c, lx, ly, a * 1.3f, if (i == 1) 0xFFE0A13A.toInt() else 0xFF8DBF5A.toInt(), max(z, 0.85f))
                }
            }
            else -> {}
        }
    }

    private fun leaf(c: Canvas, x: Float, y: Float, rot: Float, col: Int, a: Float) {
        c.save(); c.translate(x, y); c.rotate(Math.toDegrees(rot.toDouble()).toFloat())
        fill.color = Colors.alpha(col, a); c.drawPath(oval(0f, 0f, 0.04f, 0.018f), fill)
        line.color = Colors.alpha(Colors.darken(col, 0.35f), a); line.strokeWidth = max(0.006f, ow * 0.6f)
        c.drawLine(-0.036f, 0f, 0.036f, 0f, line)
        c.restore()
    }

    // ------------------------------------------------------------------ the newer gifts
    private val ghostPath = Path()

    /** Vanish: the shape of the animal as a dotted line, slowly crawling round, like a stencil. */
    private fun ghostOutline(c: Canvas, z: Float, time: Float) {
        ghostPath.reset()
        var first = true
        for (p in pieces) {
            if (p.tag == T_INNER || p.tag == T_BIB || p.tag == T_CLOUD) continue
            val e = p.edge ?: p.path ?: continue
            if (first) { ghostPath.set(e); first = false } else ghostPath.op(e, Path.Op.UNION)
        }
        if (first) return
        val w = max(0.017f, 1.5f / unitPx)
        line.pathEffect = android.graphics.DashPathEffect(floatArrayOf(w * 2.4f, w * 2.1f), -time * 0.05f)
        line.strokeCap = Paint.Cap.ROUND
        line.strokeWidth = w * 2.1f; line.color = Colors.alpha(0xFF3B2A26.toInt(), 0.3f * z); c.drawPath(ghostPath, line)
        line.strokeWidth = w; line.color = Colors.alpha(0xFFFFFFFF.toInt(), z); c.drawPath(ghostPath, line)
        line.pathEffect = null
        line.strokeCap = Paint.Cap.BUTT
        // a few specks drifting up off it, like dust in a sunbeam
        for (i in 0..2) {
            val t = (time * 0.7f + i / 3f) % 1f
            fill.color = Colors.alpha(0xFFFFFFFF.toInt(), z * (1f - t) * 0.9f)
            c.drawCircle((i - 1) * 0.16f + sin(time * 2f + i) * 0.03f, torsoTop * 0.6f - t * 0.35f, 0.012f * (1f - t * 0.5f), fill)
        }
    }

    /** Where the middle of the body is, for things that surround it (shield, rings). */
    private fun bodyMid(b: Breed, posture: Int): Float = when (posture) {
        WALK -> -0.34f
        HANG, DANGLE -> -0.48f
        LOAF -> -0.24f
        else -> -bodyHeight(b) * 0.52f
    }

    private fun easeBack(x: Float): Float { val k = x.coerceIn(0f, 1f) - 1f; return 1f + k * k * (2.7f * k + 1.7f) }

    /** Shield, Lift, Echo, Freeze time, Quake and Heal: drawn round the animal while the gift is on. */
    private fun giftOverlay3(c: Canvas, b: Breed, pose: Pose, time: Float, posture: Int) {
        val z = pose.gift.coerceIn(0f, 1f)
        if (z <= 0f) return
        when (b.gift) {
            Gift.SHIELD -> {
                // a round bubble pops up (a little overshoot), wobbles while it holds, pops into dashes
                val cy = bodyMid(b, posture)
                val r0 = if (posture == WALK) 0.6f else 0.56f + 0.04f * ((look?.form ?: 1) - 1)
                val col = 0xFF5BA8DC.toInt()
                line.strokeCap = Paint.Cap.ROUND
                if (z < 0.86f) {
                    val k = z / 0.14f
                    val r = r0 * (if (k < 1f) easeBack(k) else 1f + 0.018f * sin(time * 6f))
                    fill.color = Colors.alpha(0xFFBFE4F8.toInt(), 0.22f); c.drawCircle(0f, cy, r, fill)
                    line.color = col; line.strokeWidth = max(0.02f, 2f / unitPx); c.drawCircle(0f, cy, r, line)
                    line.color = 0xE6FFFFFF.toInt(); line.strokeWidth = max(0.026f, 2.4f / unitPx)
                    rect.set(-r * 0.74f, cy - r * 0.74f, r * 0.74f, cy + r * 0.74f)
                    c.drawArc(rect, 200f, 46f, false, line)
                } else {
                    val t = (z - 0.86f) / 0.14f
                    val r = r0 * (1f + 0.35f * t)
                    line.color = Colors.alpha(col, 1f - t); line.strokeWidth = max(0.02f, 2f / unitPx)
                    rect.set(-r, cy - r, r, cy + r)
                    for (i in 0..5) c.drawArc(rect, i * 60f + 15f, 16f, false, line)
                }
                line.strokeCap = Paint.Cap.BUTT
            }
            Gift.LIFT -> {
                // a ball of yarn rises off the paw and hangs in the air, turning; two little swirl marks under it
                val up = sstep(z / 0.18f) * (1f - sstep((z - 0.84f) / 0.12f))
                val drop = sstep((z - 0.84f) / 0.12f)
                val bx = if (posture == WALK) 0.32f else 0.4f
                val by = torsoTop * 0.55f - 0.34f * up + 0.3f * drop + sin(time * 2.6f) * 0.025f * up
                val r = 0.12f
                val rot = time * 1.8f
                fill.color = 0xFFE88AA4.toInt(); c.drawCircle(bx, by, r, fill)
                line.color = edge(0xFFE88AA4.toInt()); line.strokeWidth = max(0.012f, ow)
                c.drawCircle(bx, by, r, line)
                // the wound strands
                line.strokeWidth = max(0.008f, ow * 0.6f); line.color = 0xFFC9607F.toInt()
                for (k in 0..2) {
                    val a = rot + k * 1.05f
                    rect.set(bx - r * 0.75f, by - r * 0.32f, bx + r * 0.75f, by + r * 0.32f)
                    c.save(); c.rotate(Math.toDegrees(a.toDouble()).toFloat(), bx, by); c.drawArc(rect, 200f, 140f, false, line); c.restore()
                }
                if (up > 0.6f) {
                    line.color = Colors.alpha(0xFF3B2A26.toInt(), 0.45f * up); line.strokeWidth = max(0.01f, ow * 0.7f)
                    line.strokeCap = Paint.Cap.ROUND
                    for (k in 0..1) {
                        val sw = (time * 3f + k * 0.5f) % 1f
                        rect.set(bx - 0.11f, by + r + 0.03f + k * 0.035f, bx + 0.11f, by + r + 0.08f + k * 0.035f)
                        c.drawArc(rect, 20f + sw * 40f, 110f, false, line)
                    }
                    line.strokeCap = Paint.Cap.BUTT
                }
            }
            Gift.ECHO -> if (z > 0.24f && z < 0.86f) {
                // one big meow, drawn as rings coming off both sides of the head
                headMatrix(0f, 0f, 0f); hatPt[0] = 0f; hatPt[1] = hh * 0.35f; mx.mapPoints(hatPt)
                val cx = hatPt[0]; val cy = hatPt[1]
                val env = sstep((z - 0.24f) / 0.08f) * (1f - sstep((z - 0.74f) / 0.12f))
                line.strokeCap = Paint.Cap.ROUND
                val sw = max(0.022f, 2.2f / unitPx)
                for (k in 0..2) {
                    val ph = (time * 1.9f + k / 3f) % 1f
                    val r = hw * hScale * (1.1f + ph * 1.6f)
                    rect.set(cx - r, cy - r, cx + r, cy + r)
                    // a dark edge under a white line, so it reads on any wallpaper
                    for (pass in 0..1) {
                        line.strokeWidth = if (pass == 0) sw * 1.9f else sw
                        line.color = if (pass == 0) Colors.alpha(0xFF3B2A26.toInt(), env * (1f - ph) * 0.35f)
                                     else Colors.alpha(0xFFFFFFFF.toInt(), env * (1f - ph))
                        if (posture == WALK) c.drawArc(rect, -32f, 64f, false, line)
                        else { c.drawArc(rect, -30f, 60f, false, line); c.drawArc(rect, 150f, 60f, false, line) }
                    }
                }
                line.strokeCap = Paint.Cap.BUTT
            }
            Gift.STILL -> {
                // a little clock over its head: the hands whizz, stop dead while time stands still, then go on
                // beside the head (clear of hats and ears)
                headMatrix(0f, 0f, 0f); hatPt[0] = hw * 1.55f; hatPt[1] = -hh * 0.95f; mx.mapPoints(hatPt)
                val pop = easeBack(z / 0.12f) * (1f - sstep((z - 0.88f) / 0.1f))
                if (pop <= 0.01f) return
                val cx = hatPt[0] + 0.04f; val cy = hatPt[1] - 0.06f
                val r = 0.1f * pop
                fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy, r, fill)
                line.color = 0xFF3B2A26.toInt(); line.strokeWidth = max(0.012f, ow); c.drawCircle(cx, cy, r, line)
                line.strokeWidth = max(0.007f, ow * 0.5f)
                for (k in 0..3) { val a = k * PI.toFloat() / 2f; c.drawLine(cx + cos(a) * r * 0.72f, cy + sin(a) * r * 0.72f, cx + cos(a) * r * 0.88f, cy + sin(a) * r * 0.88f, line) }
                val stopped = z > 0.24f && z < 0.8f
                val turn = if (stopped) 0.3f else time * 9f
                line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = max(0.012f, ow * 0.9f)
                c.drawLine(cx, cy, cx + sin(turn) * r * 0.6f, cy - cos(turn) * r * 0.6f, line)
                c.drawLine(cx, cy, cx + sin(turn * 0.25f + 2f) * r * 0.42f, cy - cos(turn * 0.25f + 2f) * r * 0.42f, line)
                line.strokeCap = Paint.Cap.BUTT
            }
            Gift.QUAKE -> if (z > 0.38f && z < 0.82f) {
                // the stomp: a few cracks run out from its feet
                val k = sstep((z - 0.38f) / 0.08f) * (1f - sstep((z - 0.7f) / 0.12f))
                line.color = Colors.alpha(0xFF3B2A26.toInt(), 0.7f * k); line.strokeWidth = max(0.012f, ow)
                line.strokeCap = Paint.Cap.ROUND
                for (sd in -1..1 step 2) {
                    bolt.reset(); bolt.moveTo(sd * 0.16f, 0f)
                    bolt.lineTo(sd * 0.26f, 0.015f); bolt.lineTo(sd * 0.33f, -0.01f); bolt.lineTo(sd * (0.33f + 0.12f * k), 0.012f)
                    c.drawPath(bolt, line)
                }
                line.strokeCap = Paint.Cap.BUTT
            }
            Gift.HEAL -> {
                // soft plus-shaped twinkles rising round it
                for (i in 0..3) {
                    val t = (time * 0.8f + i / 4f) % 1f
                    val x = (i - 1.5f) * 0.17f + sin(time * 1.7f + i) * 0.03f
                    val y = bodyMid(b, posture) + 0.25f - t * 0.6f
                    fill.color = Colors.alpha(if (i % 2 == 0) 0xFF79CFA6.toInt() else 0xFFF29BB0.toInt(), z * (1f - t))
                    val r = 0.022f * (1f - t * 0.4f)
                    rect.set(x - r * 0.32f, y - r, x + r * 0.32f, y + r); c.drawRoundRect(rect, r * 0.3f, r * 0.3f, fill)
                    rect.set(x - r, y - r * 0.32f, x + r, y + r * 0.32f); c.drawRoundRect(rect, r * 0.3f, r * 0.3f, fill)
                }
            }
            else -> {}
        }
    }

    /** Rare ones look rare: two motes of their element drift round an epic; a secret twinkles too. */
    private fun aura(c: Canvas, b: Breed, look: Look, time: Float, posture: Int) {
        val cy = bodyMid(b, posture) - 0.05f
        val col = look.auraColor
        for (i in 0..1) {
            val a = time * 0.9f + i * PI.toFloat()
            val x = cos(a) * 0.5f
            val y = cy + sin(a) * 0.16f - 0.12f + sin(time * 1.7f + i * 2f) * 0.04f
            // behind the body on the far side of the orbit: fainter
            val k = if (sin(a) < 0f) 0.45f else 1f
            fill.color = Colors.alpha(col, 0.28f * k); c.drawCircle(x, y, 0.038f, fill)
            fill.color = Colors.alpha(Colors.mix(col, 0xFFFFFFFF.toInt(), 0.55f), 0.95f * k); c.drawCircle(x, y, 0.018f, fill)
        }
        if (look.aura >= 2) for (i in 0..2) {
            val ph = (time * 0.45f + i / 3f) % 1f
            val tw = sin(ph * PI.toFloat())
            val x = (i - 1) * 0.36f + sin(i * 2.1f) * 0.08f
            val y = cy - 0.42f - ph * 0.22f + (i % 2) * 0.12f
            fill.color = Colors.alpha(if (i == 1) col else 0xFFFFE9A8.toInt(), 0.9f * tw)
            sparkle(c, x, y, 0.035f * (0.6f + 0.4f * tw))
        }
    }

    private val stonePaints = arrayOfNulls<Paint>(9)

    /** A layer paint that turns colours to pebble grey, [k] of the way (cached in a few steps). */
    private fun stonePaint(k: Float): Paint {
        val i = (k * 8f + 0.5f).toInt().coerceIn(0, 8)
        stonePaints[i]?.let { return it }
        val t = i / 8f
        val g = floatArrayOf(0.15f, 0.295f, 0.055f)
        val off = floatArrayOf(95f, 97f, 101f)
        val m = FloatArray(20)
        for (r in 0..2) {
            for (col in 0..2) m[r * 5 + col] = (if (r == col) 1f - t else 0f) + t * g[col]
            m[r * 5 + 4] = t * off[r]
        }
        m[18] = 1f
        return Paint().apply { colorFilter = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(m)) }.also { stonePaints[i] = it }
    }

    /** A polished pebble catches the light: one soft highlight and a couple of specks. */
    private fun stoneShine(c: Canvas, b: Breed, k: Float, posture: Int) {
        val cy = bodyMid(b, posture)
        line.strokeCap = Paint.Cap.ROUND
        line.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.7f * k); line.strokeWidth = max(0.022f, 2f / unitPx)
        rect.set(-0.3f, cy - 0.3f, 0.3f, cy + 0.3f)
        c.drawArc(rect, 200f, 50f, false, line)
        line.strokeCap = Paint.Cap.BUTT
        fill.color = Colors.alpha(0xFF6E6A66.toInt(), 0.5f * k)
        c.drawCircle(0.12f, cy + 0.08f, 0.012f, fill); c.drawCircle(-0.06f, cy + 0.15f, 0.009f, fill)
    }

    private val heart = Path()
    private fun heartAt(c: Canvas, x: Float, y: Float, s: Float) {
        heart.reset()
        heart.moveTo(x, y + s * 0.9f)
        heart.cubicTo(x - s * 1.6f, y - s * 0.1f, x - s * 0.9f, y - s * 1.25f, x, y - s * 0.45f)
        heart.cubicTo(x + s * 0.9f, y - s * 1.25f, x + s * 1.6f, y - s * 0.1f, x, y + s * 0.9f)
        heart.close()
        c.drawPath(heart, fill)
        line.color = 0xFF3B2A26.toInt(); line.strokeWidth = max(0.008f, ow * 0.7f)
        c.drawPath(heart, line)
    }

    /** Lucky clover, Fireflies, Charm and Starfall. */
    private fun giftOverlay4(c: Canvas, b: Breed, pose: Pose, time: Float, posture: Int) {
        val z = pose.gift.coerceIn(0f, 1f)
        if (z <= 0f) return
        when (b.gift) {
            Gift.CLOVER -> {
                // pops up over its head (a little overshoot), spins to a stop, then floats up and fades
                val pop = easeBack((z - 0.1f) / 0.14f)
                if (z < 0.1f) return
                val leave = sstep((z - 0.74f) / 0.24f)
                headMatrix(0f, 0f, 0f); hatPt[0] = 0f; hatPt[1] = -hh * 1.3f; mx.mapPoints(hatPt)
                val cx = hatPt[0]; val cy = hatPt[1] - 0.12f - 0.25f * leave + sin(time * 2.4f) * 0.015f
                val spin = 360f * (1f - sstep((z - 0.1f) / 0.36f)) * 2f
                val r = 0.05f * pop
                c.save(); c.rotate(spin, cx, cy)
                c.saveLayerAlpha(cx - 0.3f, cy - 0.3f, cx + 0.3f, cy + 0.35f, ((1f - leave) * 255).toInt())
                line.color = 0xFF3E8F50.toInt(); line.strokeWidth = max(0.014f, ow); line.strokeCap = Paint.Cap.ROUND
                c.drawLine(cx, cy, cx + 0.03f * pop, cy + 0.12f * pop, line)
                line.strokeCap = Paint.Cap.BUTT
                for (i in 0..3) {
                    c.save(); c.rotate(i * 90f, cx, cy)
                    // a heart-shaped leaf pointing out from the middle
                    fill.color = if (i % 2 == 0) 0xFF5DB36A.toInt() else 0xFF6BC078.toInt()
                    heart.reset()
                    val lx = cx; val ly = cy - r * 1.15f
                    heart.moveTo(lx, cy)
                    heart.cubicTo(lx - r * 1.5f, ly + r * 0.3f, lx - r * 1.1f, ly - r * 0.9f, lx, ly - r * 0.25f)
                    heart.cubicTo(lx + r * 1.1f, ly - r * 0.9f, lx + r * 1.5f, ly + r * 0.3f, lx, cy)
                    heart.close()
                    c.drawPath(heart, fill)
                    line.color = 0xFF2F6B3C.toInt(); line.strokeWidth = max(0.008f, ow * 0.7f); c.drawPath(heart, line)
                    c.restore()
                }
                c.restore()
                c.restore()
                // a glint beside it
                if (z in 0.3f..0.7f) {
                    fill.color = Colors.alpha(0xFFFFE9A8.toInt(), 0.9f * (0.5f + 0.5f * sin(time * 9f)))
                    sparkle(c, cx + 0.14f, cy - 0.08f, 0.03f)
                }
            }
            Gift.FIREFLIES -> {
                // five fireflies come in from far off, circle it, then drift away
                val come = sstep(z / 0.24f)
                val go = sstep((z - 0.76f) / 0.24f)
                val cy = bodyMid(b, posture) - 0.08f
                for (i in 0..4) {
                    val a = time * (1.3f + 0.12f * i) + i * 1.2566f
                    val rr = 0.62f + 0.1f * sin(time * 1.7f + i) + (1f - come) * 1.3f + go * 1.2f
                    val x = cos(a) * rr
                    val y = cy + sin(a) * rr * 0.5f + sin(time * 3.1f + i * 2f) * 0.05f - go * 0.4f
                    val blink = 0.55f + 0.45f * sin(time * 5f + i * 1.9f)
                    val al = (1f - go) * come.coerceAtLeast(0.2f)
                    fill.color = Colors.alpha(0xFFF4EE7E.toInt(), 0.35f * blink * al); c.drawCircle(x, y, 0.06f, fill)
                    fill.color = Colors.alpha(0xFF4B3A2E.toInt(), al); c.drawCircle(x - 0.012f, y - 0.006f, 0.012f, fill)
                    fill.color = Colors.alpha(0xFFFFF7B8.toInt(), (0.6f + 0.4f * blink) * al); c.drawCircle(x + 0.008f, y + 0.004f, 0.016f, fill)
                }
            }
            Gift.CHARM -> if (z > 0.14f) {
                // a little trail of hearts floats out ahead of it and up
                headMatrix(0f, 0f, 0f); hatPt[0] = hw * 0.7f; hatPt[1] = -hh * 0.2f; mx.mapPoints(hatPt)
                for (i in 0..2) {
                    val t = ((z - 0.14f) * 1.7f - i * 0.22f)
                    if (t < 0f || t > 1f) continue
                    val x = hatPt[0] + 0.1f + t * 0.6f
                    val y = hatPt[1] - t * 0.42f + sin(t * 9f + i) * 0.04f
                    fill.color = Colors.alpha(0xFFF28BB0.toInt(), 1f - t * t)
                    val al = (1f - t * t)
                    if (al > 0.05f) heartAt(c, x, y, (0.035f + 0.025f * t) * (0.6f + 0.4f * min(1f, t * 4f)))
                }
            }
            Gift.STARFALL -> {
                // a star gathers at the raised paw, then a shower of little stars arcs out ahead and comes down
                val px = 0.3f; val py = torsoTop * 0.55f - 0.2f
                if (z < 0.3f) {
                    val k = sstep(z / 0.25f)
                    fill.color = Colors.alpha(0xFF8E8FE6.toInt(), 0.35f * k); c.drawCircle(px, py, 0.07f * k, fill)
                    fill.color = 0xFFFFE9A8.toInt(); sparkle(c, px, py, 0.05f * k * (0.9f + 0.1f * sin(time * 20f)))
                }
                if (z in 0.26f..0.75f) for (i in 0..5) {
                    val t = ((z - 0.26f) / 0.36f - i * 0.05f).coerceIn(0f, 1f)
                    if (t <= 0f || t >= 1f) continue
                    val dist = 0.6f + 0.18f * i
                    for (k in 2 downTo 0) {
                        val tt = (t - k * 0.04f).coerceAtLeast(0f)
                        val xx = px + (dist - px) * tt
                        val yy = py + (0f - py) * tt - 0.95f * 4f * tt * (1f - tt)
                        fill.color = if (k == 0) (if (i % 2 == 0) 0xFFFFE9A8.toInt() else 0xFFB9BBF5.toInt()) else Colors.alpha(0xFF8E8FE6.toInt(), 0.5f - 0.15f * k)
                        sparkle(c, xx, yy, if (k == 0) 0.065f else 0.03f)
                    }
                }
            }
            else -> {}
        }
    }

    private val shapeP = Path()
    private val ears = Path()
    private val shapeQ = Path()

    /** Shapeshift: the animal as a bread loaf (1), a teapot (2) or a cloud (3), with its face and ears. */
    private fun shapeBody(c: Canvas, b: Breed, pose: Pose, time: Float) {
        val ink = 0xFF3B2A26.toInt()
        val sw = max(0.02f, 1.6f / unitPx)
        shapeP.reset(); shapeQ.reset()
        var faceY = -0.28f
        var top = -0.5f
        val main: Int
        when (pose.shape) {
            1 -> {
                // a loaf: flat bottom, domed top, scored crust
                main = 0xFFD9964F.toInt()
                rect.set(-0.42f, -0.62f, 0.42f, -0.18f); shapeP.addRoundRect(rect, 0.2f, 0.2f, Path.Direction.CW)
                rect.set(-0.44f, -0.34f, 0.44f, 0f); shapeQ.addRoundRect(rect, 0.07f, 0.07f, Path.Direction.CW)
                shapeP.op(shapeQ, Path.Op.UNION)
                top = -0.6f; faceY = -0.22f
            }
            2 -> {
                // a teapot: round pot, spout ahead, handle behind, lid on top
                main = b.base
                rect.set(-0.36f, -0.6f, 0.36f, -0.02f); shapeP.addOval(rect, Path.Direction.CW)
                shapeQ.moveTo(0.28f, -0.32f); shapeQ.quadTo(0.5f, -0.3f, 0.56f, -0.52f)
                shapeQ.lineTo(0.62f, -0.5f); shapeQ.quadTo(0.56f, -0.2f, 0.3f, -0.16f); shapeQ.close()
                shapeP.op(shapeQ, Path.Op.UNION)
                top = -0.66f; faceY = -0.3f
            }
            else -> {
                // a puffy cloud
                main = Colors.mix(b.light, 0xFFFFFFFF.toInt(), 0.5f)
                for ((cx, cy, r) in listOf(Triple(-0.24f, -0.2f, 0.2f), Triple(0f, -0.34f, 0.27f), Triple(0.25f, -0.22f, 0.2f), Triple(-0.06f, -0.14f, 0.18f), Triple(0.12f, -0.14f, 0.16f))) {
                    shapeQ.reset(); shapeQ.addCircle(cx, cy, r, Path.Direction.CW); shapeP.op(shapeQ, Path.Op.UNION)
                }
                top = -0.6f; faceY = -0.28f
            }
        }
        // its ears on top, so you can still tell who it is
        val earC = b.base
        ears.reset()
        for (sd in intArrayOf(-1, 1)) {
            val ex = sd * 0.17f
            ears.moveTo(ex - 0.08f, top + 0.06f); ears.lineTo(ex + sd * 0.02f, top - 0.12f); ears.lineTo(ex + 0.08f, top + 0.06f); ears.close()
        }
        // sticker halo
        if (style == ArtStyle.STICKER && !pixel) {
            fill.color = 0xFFFFFFFF.toInt(); line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 0.09f + sw
            c.drawPath(ears, fill); c.drawPath(ears, line); c.drawPath(shapeP, fill); c.drawPath(shapeP, line)
            if (pose.shape == 2) { rect.set(-0.62f, -0.48f, -0.22f, -0.14f); c.drawArc(rect, 90f, 180f, false, line) }
        }
        line.strokeWidth = sw
        fill.color = earC; c.drawPath(ears, fill); line.color = edge(earC); c.drawPath(ears, line)
        if (pose.shape == 2) {
            // handle
            line.color = main; line.strokeWidth = 0.06f
            rect.set(-0.56f, -0.46f, -0.24f, -0.16f); c.drawArc(rect, 90f, 180f, false, line)
            line.color = edge(main); line.strokeWidth = sw
        }
        fill.color = main; c.drawPath(shapeP, fill)
        line.color = edge(main); c.drawPath(shapeP, line)
        when (pose.shape) {
            1 -> {
                // the scored top, a little darker
                line.color = Colors.mix(main, ink, 0.45f); line.strokeCap = Paint.Cap.ROUND; line.strokeWidth = max(0.016f, sw)
                for (i in -1..1) c.drawLine(i * 0.16f - 0.05f, -0.52f, i * 0.16f + 0.05f, -0.44f, line)
                line.strokeCap = Paint.Cap.BUTT
            }
            2 -> {
                // the lid and its knob, in the lighter coat colour
                fill.color = b.light
                rect.set(-0.2f, -0.66f, 0.2f, -0.56f); c.drawOval(rect, fill); line.color = edge(b.light); c.drawOval(rect, line)
                c.drawCircle(0f, -0.69f, 0.035f, fill); c.drawCircle(0f, -0.69f, 0.035f, line)
            }
            else -> {}
        }
        // the face
        val blink = pose.blink > 0.5f || pose.eyes == Eyes.CLOSED
        fill.color = 0xFF221C26.toInt()
        for (sd in intArrayOf(-1, 1)) {
            val ex = sd * 0.11f
            if (blink || pose.eyes == Eyes.HAPPY) {
                line.color = 0xFF221C26.toInt(); line.strokeWidth = max(0.016f, sw); line.strokeCap = Paint.Cap.ROUND
                rect.set(ex - 0.035f, faceY - 0.03f, ex + 0.035f, faceY + 0.02f); c.drawArc(rect, 200f, 140f, false, line)
                line.strokeCap = Paint.Cap.BUTT
            } else {
                rect.set(ex - 0.028f, faceY - 0.04f, ex + 0.028f, faceY + 0.03f); c.drawOval(rect, fill)
            }
        }
        fill.color = Colors.alpha(0xFFF29BB0.toInt(), 0.7f)
        for (sd in intArrayOf(-1, 1)) { rect.set(sd * 0.2f - 0.04f, faceY + 0.03f, sd * 0.2f + 0.04f, faceY + 0.07f); c.drawOval(rect, fill) }
        line.color = 0xFF221C26.toInt(); line.strokeWidth = max(0.012f, sw * 0.8f); line.strokeCap = Paint.Cap.ROUND
        rect.set(-0.04f, faceY + 0.02f, 0f, faceY + 0.06f); c.drawArc(rect, 0f, 180f, false, line)
        rect.set(0f, faceY + 0.02f, 0.04f, faceY + 0.06f); c.drawArc(rect, 0f, 180f, false, line)
        line.strokeCap = Paint.Cap.BUTT
    }

    /** Tiny stars scattered in the coat, each twinkling on its own beat. */
    private fun stars(c: Canvas, clip: Path, b: Breed, time: Float, n: Int) {
        if (unitPx < 28f) return
        clip.computeBounds(rect, false)
        val more = if ((look?.form ?: 1) == 2) 1.6f else if ((look?.form ?: 1) == 0) 0.6f else 1f
        c.save(); c.clipPath(clip)
        val cnt = (n * more).toInt()
        for (i in 0 until cnt) {
            val x = rect.left + rect.width() * (0.12f + 0.76f * h(b.seed * 7 + n, i))
            val y = rect.top + rect.height() * (0.15f + 0.7f * h(b.seed * 11 + n, i + 40))
            val tw = 0.5f + 0.5f * sin(time * (1.3f + h(b.seed, i) * 1.6f) + i * 2.3f)
            val r = 0.014f + 0.014f * h(b.seed, i + 90)
            fill.color = Colors.alpha(0xFFFFF1B8.toInt(), 0.45f + 0.55f * tw)
            sparkle(c, x, y, r * (1.1f + 0.4f * tw))
        }
        c.restore()
    }

    private val spark = Path()
    private fun sparkle(c: Canvas, x: Float, y: Float, r: Float) {
        spark.reset()
        spark.moveTo(x, y - r)
        spark.quadTo(x, y, x + r, y); spark.quadTo(x, y, x, y + r)
        spark.quadTo(x, y, x - r, y); spark.quadTo(x, y, x, y - r)
        spark.close()
        c.drawPath(spark, fill)
    }

    /** Bloom: flowers grow in the fur on top of the head, more as it grows up. */
    private fun bloomCrown(b: Breed, pose: Pose) {
        val hat = pose.hat ?: look?.hat
        if (hat != null && hat != Hat.NONE) return
        val n = when (look?.form ?: 1) { 0 -> 1; 2 -> 5; else -> 3 }
        for (i in 0 until n) {
            val u = if (n == 1) 0f else (i / (n - 1f)) * 2f - 1f
            val fx = u * hw * 0.62f
            val fy = -hh * (0.98f - 0.16f * u * u)
            headMatrix(u * 18f, fx, fy)
            val pr = if (i % 2 == 0) 0.024f else 0.02f
            val petals = path()
            for (k in 0 until 5) {
                val a = k * 72f * PI.toFloat() / 180f - PI.toFloat() / 2f
                petals.addOval(RectF(cos(a) * pr * 1.15f - pr, sin(a) * pr * 1.15f - pr, cos(a) * pr * 1.15f + pr, sin(a) * pr * 1.15f + pr), Path.Direction.CW)
            }
            val pw = path(); petals.transform(mx, pw)
            add(pw, if (i % 2 == 0) 0xFFFFF4F0.toInt() else 0xFFFFC2CF.toInt(), T_FLOWER, grain = false)
            val ctr = path(); oval(0f, 0f, pr * 0.62f, pr * 0.62f).transform(mx, ctr)
            add(ctr, 0xFFF6C443.toInt(), T_FLOWER, ink = false, grain = false)
        }
    }

    // ------------------------------------------------------------------ tail
    private fun tailColor(b: Breed) = when (b.fur) {
        Fur.POINTS, Fur.MITTED -> b.dark
        Fur.BICOLOR -> b.dark
        else -> b.base
    }

    private val tailX = FloatArray(12)
    private val tailY = FloatArray(12)
    private val hideOp = Path()
    private val hideRect = Path()

    /** The part of [body] above [y]: what a tail lying on the floor disappears behind. */
    private fun behind(body: Path, y: Float): Path {
        hideRect.reset()
        hideRect.addRect(-2f, -3f, 2f, y, Path.Direction.CW)
        val out = path()
        out.op(body, hideRect, Path.Op.INTERSECT)
        return out
    }

    private var wag = 0f

    private fun tail(b: Breed, pose: Pose, mo: Motion, time: Float, ch: Float, up: Float, posture: Int): Path? {
        if (b.tail == Tail.TINY) return null
        if (b.tail == Tail.STUB && posture != WALK) return null
        val n = 9
        val sway = (pose.tail * 0.6f + mo.tip * 0.4f).coerceIn(-1f, 1f)
        val tw = mo.tip
        if (b.tail == Tail.COTTON) {
            // a bunny's cotton puff
            val px = if (posture == WALK) -0.3f * b.long else 0.26f
            val py = if (posture == WALK) -0.3f else -0.1f
            return furry(oval(px, py, 0.07f, 0.065f), 0.02f, 0.025f, b.seed + 91, sweep = 0.3f, lock = 0.9f)
        }
        if (b.tail == Tail.CURL && posture != HANG && posture != DANGLE) {
            // curled up over the back: a fluffy loop that bounces as they move
            val cx: Float; val cy: Float
            if (posture == WALK) { cx = -0.22f * b.long; cy = torsoTop - 0.07f } else { cx = 0.25f * ch; cy = -0.36f + (if (posture == LOAF) 0.08f else 0f) }
            val r = 0.08f + wag * 0.006f
            for (i in 0 until n) {
                val t = i / (n - 1f)
                val a = (if (posture == WALK) 0.3f else 2.6f) - t * 4.6f
                val rr = r * (1f - 0.35f * t)
                tailX[i] = cx + cos(a) * rr * (if (posture == WALK) -1f else 1f)
                tailY[i] = cy + sin(a) * rr - 0.01f * t
            }
            val p = path()
            tailN = n; tailW = 0.05f
            tube(tailX, tailY, n, 0.085f, 0.05f, p)
            val a = coatAmp(b) * 0.7f + 0.008f
            return furry(p, a, 0.034f, b.seed * 17 + posture, sweep = 0.2f, lock = 0.95f)
        }
        when {
            (posture == SIT || posture == LOAF) && up > 0.5f -> {
                // raised like a question mark behind the shoulder, the tip curling with the mood
                val pts = floatArrayOf(
                    0.2f, -0.2f, 0.34f, -0.28f, 0.4f, -0.42f, 0.41f, -0.56f, 0.39f, -0.68f,
                    0.35f, -0.78f, 0.29f, -0.84f, 0.23f, -0.85f, 0.2f, -0.81f,
                )
                for (i in 0 until n) {
                    val t = i / (n - 1f)
                    tailX[i] = pts[i * 2] * (0.9f + 0.1f * ch) + sway * 0.05f * t * t + sin(time * 1.8f) * 0.012f * t
                    tailY[i] = pts[i * 2 + 1]
                }
            }
            posture == SIT || posture == LOAF -> {
                // resting: out from behind the right haunch, along the floor, tip curled up
                val w = haunchW
                val pts = floatArrayOf(
                    0.55f, -0.26f, 0.86f, -0.2f, 1.04f, -0.11f, 1.04f, -0.04f, 0.88f, -0.02f,
                    0.66f, -0.022f, 0.46f, -0.03f, 0.33f, -0.055f, 0.31f, -0.1f,
                )
                for (i in 0 until n) {
                    val t = i / (n - 1f)
                    tailX[i] = pts[i * 2] * w + (if (i >= n - 2) tw * 0.025f else 0f)
                    tailY[i] = pts[i * 2 + 1] - (if (i == n - 1) max(0f, tw) * 0.02f else 0f)
                    if (posture == LOAF) tailY[i] += 0.004f
                    // a dog sweeps the floor with it
                    if (i >= 3) { val k = (i - 3) / (n - 4f); tailX[i] += wag * 0.07f * k; tailY[i] -= abs(wag) * 0.035f * k * k }
                }
            }
            posture == HANG || posture == DANGLE -> for (i in 0 until n) {
                // hanging straight down between the legs, swinging behind the body
                val t = i / (n - 1f)
                tailX[i] = 0.05f + 0.04f * t + (pose.legSwing * 1.8f + sin(time * 1.7f) * 0.03f) * t * t
                tailY[i] = -0.2f + 0.34f * t - 0.04f * t * t * (1f + tw)
            }
            else -> for (i in 0 until n) {
                // walking: up and back, a soft S that sways with each step
                val t = i / (n - 1f)
                val bx = -0.27f * b.long - 0.02f
                val by = -(0.24f * b.legs + 0.22f)
                tailX[i] = bx - 0.1f * t - 0.06f * sin(t * 3f) + sin(time * 2.4f + t * 2f) * 0.03f * t + sway * 0.04f * t + wag * 0.08f * t
                tailY[i] = by - 0.36f * t + 0.1f * t * t
            }
        }
        val p = path()
        val (w0, w1) = when (b.tail) {
            Tail.PLUME -> 0.1f to 0.11f
            Tail.RINGED -> 0.13f to 0.1f
            Tail.OTTER -> 0.12f to 0.04f
            Tail.WHIP -> 0.06f to 0.03f
            Tail.STUB -> 0.075f to 0.07f
            else -> 0.07f to 0.058f
        }
        val count = if (b.tail == Tail.STUB) 3 else n
        tailN = count; tailW = w1
        tube(tailX, tailY, count, w0, w1, p)
        val a = if (b.tail == Tail.PLUME) coatAmp(b) * 0.65f + 0.008f else coatAmp(b) * 0.6f
        return furry(p, a, if (b.tail == Tail.PLUME) 0.036f else 0.024f, b.seed * 17 + posture,
            Mask { _, _, _, _ -> if (b.tail == Tail.PLUME) 1f else coatAll(b) + 0.2f }, sweep = 0.2f, lock = if (b.tail == Tail.PLUME) 0.95f else 0.45f)
    }

    // ------------------------------------------------------------------ head
    // right half of the head, as quads: control, point (in head widths/heights); k = cheek fluff
    private val headQ = FloatArray(48)

    /** The head with its cheek ruff: three soft flicks of fur on each side below the eyes. */
    private fun headOutline(b: Breed, out: Path) {
        if (b.kind == Kind.CAPYBARA) {
            // a soft long face: a rounded forehead, full cheeks, then a big blunt snout
            out.moveTo(0f, -hh)
            out.cubicTo(hw * 0.62f, -hh, hw * 0.92f, -hh * 0.86f, hw * 0.97f, -hh * 0.36f)
            out.cubicTo(hw * 1.02f, hh * 0.08f, hw * 1.0f, hh * 0.42f, hw * 0.9f, hh * 0.68f)
            out.cubicTo(hw * 0.8f, hh * 0.98f, hw * 0.5f, hh * 1.1f, 0f, hh * 1.1f)
            out.cubicTo(-hw * 0.5f, hh * 1.1f, -hw * 0.8f, hh * 0.98f, -hw * 0.9f, hh * 0.68f)
            out.cubicTo(-hw * 1.0f, hh * 0.42f, -hw * 1.02f, hh * 0.08f, -hw * 0.97f, -hh * 0.36f)
            out.cubicTo(-hw * 0.92f, -hh * 0.86f, -hw * 0.62f, -hh, 0f, -hh)
            out.close()
            return
        }
        val coatK = when (b.coat) { Coat.BALD -> 0f; Coat.SHORT -> 0.62f; Coat.FLUFFY -> 0.95f; else -> 1.25f }
        val k = when (b.kind) {
            Kind.DOG -> when (b.coat) { Coat.SHORT, Coat.BALD -> 0.22f; Coat.FLUFFY -> 0.8f; else -> 1.25f }
            Kind.RED_PANDA -> 1.3f
            Kind.HAMSTER -> 0.85f
            Kind.OTTER -> 0.3f
            Kind.BUNNY -> 0.5f
            else -> coatK * (if (b.flat > 0.5f) 1.15f else 1f)
        }
        val chin = when {
            b.kind == Kind.CAT && b.ears == Ears.BIG && b.fur == Fur.POINTS -> 0.8f
            b.kind == Kind.HAMSTER -> 1.18f
            b.kind == Kind.OTTER -> 1.1f
            b.kind == Kind.DOG -> 0.94f + 0.1f * b.flat
            b.flat > 0.5f -> 1.08f
            else -> 1f
        }
        val longFace = if (b.kind == Kind.DOG) 1f + 0.16f * b.muzzle else 1f
        val q = floatArrayOf(
            0.55f, -1.0f, 0.82f, -0.72f,
            1.02f, -0.48f, 0.99f, -0.12f,
            1.0f + 0.07f * k, 0.06f, 1.0f + 0.16f * k, 0.24f + 0.06f * k,
            1.0f, 0.18f, 0.97f, 0.3f,
            1.0f + 0.08f * k, 0.4f, 1.0f + 0.12f * k, 0.58f + 0.05f * k,
            0.93f, 0.52f, 0.86f, 0.6f,
            0.87f + 0.04f * k, 0.7f, 0.84f + 0.07f * k, 0.86f + 0.03f * k,
            0.74f, 0.8f, 0.6f, 0.86f,
            0.32f, 1.02f, 0f, 1.0f,
        )
        val n = q.size / 4
        for (i in 0 until n) {
            val cy = q[i * 4 + 1]; val py = q[i * 4 + 3]
            headQ[i * 4] = q[i * 4] * hw * (if (cy > 0.5f) chin else 1f)
            headQ[i * 4 + 1] = cy * hh * (if (cy > 0.3f) longFace else 1f)
            headQ[i * 4 + 2] = q[i * 4 + 2] * hw * (if (py > 0.5f) chin else 1f)
            headQ[i * 4 + 3] = py * hh * (if (py > 0.3f) longFace else 1f)
        }
        out.moveTo(0f, -hh)
        for (i in 0 until n) out.quadTo(headQ[i * 4], headQ[i * 4 + 1], headQ[i * 4 + 2], headQ[i * 4 + 3])
        // the left half: the same quads mirrored and walked backwards
        for (i in n - 1 downTo 0) {
            val px = if (i == 0) 0f else -headQ[(i - 1) * 4 + 2]
            val py = if (i == 0) -hh else headQ[(i - 1) * 4 + 3]
            out.quadTo(-headQ[i * 4], headQ[i * 4 + 1], px, py)
        }
        out.close()
    }

    private fun headShape(b: Breed, out: Path) {
        val w = hw; val hgt = hh
        val chin = when {
            b.kind == Kind.CAT && b.ears == Ears.BIG && b.fur == Fur.POINTS -> 0.75f  // wedge
            b.flat > 0.5f -> 1.08f
            else -> 1f
        }
        out.moveTo(0f, -hgt)
        out.cubicTo(w * 0.56f, -hgt, w * 0.92f, -hgt * 0.78f, w * 0.98f, -hgt * 0.16f)
        out.cubicTo(w * 1.03f, hgt * 0.28f, w * 0.86f * chin, hgt * 0.72f, w * 0.52f * chin, hgt * 0.9f)
        out.cubicTo(w * 0.28f * chin, hgt * 1.0f, -w * 0.28f * chin, hgt * 1.0f, -w * 0.52f * chin, hgt * 0.9f)
        out.cubicTo(-w * 0.86f * chin, hgt * 0.72f, -w * 1.03f, hgt * 0.28f, -w * 0.98f, -hgt * 0.16f)
        out.cubicTo(-w * 0.92f, -hgt * 0.78f, -w * 0.56f, -hgt, 0f, -hgt)
        out.close()
    }

    private fun headMatrix(rot: Float, ex: Float, ey: Float, flip: Float = 1f) {
        mx.reset()
        mx.postScale(flip, 1f)
        mx.postRotate(rot)
        mx.postTranslate(ex, ey)
        mx.postScale(hScale, hScale)
        mx.postRotate(hRot)
        mx.postTranslate(hx, hy)
    }

    private fun hangingEars(b: Breed) = b.ears == Ears.DROP || b.ears == Ears.FLOP || b.ears == Ears.FLUFFY ||
        b.ears == Ears.LOP || b.ears == Ears.ROSE || b.ears == Ears.FOLD

    private var look: Look? = null
    private val headM = Matrix()

    /** Collars, bells, scarves and bow ties: the pet versions of the wardrobe. */
    private fun neckwear(look: Look?) {
        val l = look ?: return
        val bell = l.worn(Wear.BELL); val scarf = l.worn(Wear.SCARF); val bow = l.worn(Wear.BOWTIE)
        val ny = hh * 0.86f
        val nw = hw * 0.62f
        l.worn(Wear.HOODIE)?.let { h ->
            val band = path()
            band.moveTo(-nw * 1.12f, ny - 0.03f)
            band.quadTo(0f, ny + 0.05f, nw * 1.12f, ny - 0.03f)
            band.lineTo(nw * 1.1f, ny + 0.045f)
            band.quadTo(0f, ny + 0.12f, -nw * 1.1f, ny + 0.045f)
            band.close()
            headMatrix(0f, 0f, 0f)
            val b2 = path(); band.transform(mx, b2); add(b2, Colors.darken(h.color, 0.06f), T_WEAR, grain = false)
        }
        l.worn(Wear.BANDANA)?.let { k ->
            val tri = path()
            tri.moveTo(-nw * 1.02f, ny - 0.005f); tri.quadTo(0f, ny + 0.05f, nw * 1.02f, ny - 0.005f)
            tri.lineTo(0f, ny + 0.17f); tri.close()
            headMatrix(0f, 0f, 0f)
            val t2 = path(); tri.transform(mx, t2); add(t2, k.color, T_WEAR, grain = false)
            for ((dx, dy) in listOf(-0.05f to 0.04f, 0.05f to 0.04f, 0f to 0.095f)) {
                val d = path(); oval(dx, ny + dy, 0.011f, 0.011f).transform(mx, d); add(d, k.color2, T_WEAR, ink = false, grain = false)
            }
        }
        l.worn(Wear.LEI)?.let { k ->
            headMatrix(0f, 0f, 0f)
            for (i in 0..8) {
                val t = i / 8f
                val x = (t - 0.5f) * nw * 2.1f
                val y = ny + 0.005f + (1f - (2f * t - 1f) * (2f * t - 1f)) * 0.06f
                val f = path(); oval(x, y, 0.03f, 0.028f).transform(mx, f); add(f, if (i % 2 == 0) k.color else k.color2, T_WEAR, grain = false)
            }
        }
        l.worn(Wear.CHAIN)?.let { k ->
            headMatrix(0f, 0f, 0f)
            for (i in 0..8) {
                val t = i / 8f
                val x = (t - 0.5f) * nw * 1.9f
                val y = ny + 0.01f + (1f - (2f * t - 1f) * (2f * t - 1f)) * 0.07f
                val f = path(); oval(x, y, 0.013f, 0.013f).transform(mx, f); add(f, k.color, T_WEAR, ink = false, grain = false)
            }
            val pend = path(); oval(0f, ny + 0.1f, 0.028f, 0.028f).transform(mx, pend); add(pend, k.color, T_WEAR, grain = false)
        }
        if (bell == null && scarf == null && bow == null) return
        if (scarf != null) {
            // a knitted scarf wrapped under the chin, one end hanging down the chest
            val band = path()
            band.moveTo(-nw * 1.05f, ny - 0.01f)
            band.quadTo(0f, ny + 0.06f, nw * 1.05f, ny - 0.01f)
            band.lineTo(nw * 1.08f, ny + 0.055f)
            band.quadTo(0f, ny + 0.135f, -nw * 1.08f, ny + 0.055f)
            band.close()
            val tailP = path()
            tailP.moveTo(nw * 0.3f, ny + 0.07f)
            tailP.lineTo(nw * 0.7f, ny + 0.06f)
            tailP.lineTo(nw * 0.76f, ny + 0.24f)
            tailP.lineTo(nw * 0.36f, ny + 0.24f)
            tailP.close()
            headMatrix(0f, 0f, 0f)
            val t2 = path(); tailP.transform(mx, t2); add(t2, scarf.color2, T_WEAR, grain = false)
            val b2 = path(); band.transform(mx, b2); add(b2, scarf.color, T_WEAR, grain = false)
        }
        if (bell != null || bow != null) {
            val band = path()
            band.moveTo(-nw, ny - 0.02f)
            band.quadTo(0f, ny + 0.035f, nw, ny - 0.02f)
            band.lineTo(nw, ny + 0.012f)
            band.quadTo(0f, ny + 0.068f, -nw, ny + 0.012f)
            band.close()
            headMatrix(0f, 0f, 0f)
            val b2 = path(); band.transform(mx, b2); add(b2, (bell ?: bow)!!.color, T_WEAR, grain = false)
            if (bell != null) {
                val bp = oval(0f, ny + 0.075f, 0.036f, 0.034f)
                val b3 = path(); bp.transform(mx, b3); add(b3, 0xFFF2C641.toInt(), T_BELL, grain = false)
            }
            if (bow != null) {
                val bw = path()
                bw.moveTo(0f, ny + 0.05f)
                bw.lineTo(-0.06f, ny + 0.02f); bw.lineTo(-0.06f, ny + 0.085f); bw.close()
                bw.moveTo(0f, ny + 0.05f)
                bw.lineTo(0.06f, ny + 0.02f); bw.lineTo(0.06f, ny + 0.085f); bw.close()
                val b3 = path(); bw.transform(mx, b3); add(b3, bow.color2, T_WEAR, grain = false)
            }
        }
    }

    private fun head(b: Breed, pose: Pose, mo: Motion, time: Float, cx: Float, cy: Float, rot: Float, scale: Float = 1f) {
        hScale = b.head * scale
        val flatK = if (b.flat > 0.5f) 1.05f else 1f
        when (b.kind) {
            Kind.CAPYBARA -> { hw = 0.208f; hh = 0.212f }
            Kind.OTTER -> { hw = 0.215f; hh = 0.165f }
            Kind.HAMSTER -> { hw = 0.25f; hh = 0.18f }
            Kind.DOG -> { hw = 0.235f * (0.94f + 0.12f * b.chonk) * flatK; hh = 0.19f * flatK }
            else -> { hw = 0.245f * (0.92f + 0.16f * b.chonk) * flatK; hh = 0.19f * flatK }
        }
        hx = cx; hy = cy
        hRot = rot + pose.lookX * 3f
        val amp = coatAmp(b)

        val droop = if (hanging) max(pose.earDroop, 0.62f) else pose.earDroop
        val flickL = if (mo.flickL > 0f) sin(mo.flickL / 0.32f * PI.toFloat()) else 0f
        val flickR = if (mo.flickR > 0f) sin(mo.flickR / 0.32f * PI.toFloat()) else 0f
        val wig = pose.earWiggle * 8f

        // standing ears go behind the head
        if (!hangingEars(b)) for (side in intArrayOf(-1, 1)) {
            val flick = if (side == -1) flickL else flickR
            standingEar(b, side, droop, flick, wig)
        }

        // the head itself
        val hp = path()
        headOutline(b, hp)
        val all = coatAll(b)
        // long coats get a little more fluff all round; the cheek ruff is already in the outline
        val fh = if (b.coat == Coat.LONG || b.coat == Coat.FLUFFY) furry(hp, amp * 0.6f, 0.02f, b.seed * 31 + 5, Mask { x, y, _, _ ->
            when {
                y > -hh * 0.1f && y < hh * 0.9f && abs(x) > hw * 0.8f -> 0f
                y >= hh * 0.8f -> 0.8f
                else -> all * 0.5f
            }
        }, sweep = 0.7f, lock = furLock(b)) else hp
        headMatrix(0f, 0f, 0f)
        headM.set(mx)
        neckwear(look)
        val head = path()
        headMatrix(0f, 0f, 0f)
        fh.transform(mx, head)
        if (fh !== hp) { val hs = path(); hp.transform(mx, hs); grew(head, hs, amp * 0.6f * 1.3f * hScale) }
        headPath = head
        add(head, headColor(b), T_HEAD)
        if (b.yuzu) yuzu(pose)
        if (b.gift == Gift.BLOOM) bloomCrown(b, pose)

        // hanging and folded ears sit in front, swinging a beat behind the head
        if (hangingEars(b)) for (side in intArrayOf(-1, 1)) {
            val flick = if (side == -1) flickL else flickR
            hangingEar(b, side, droop, flick, wig, mo, time)
        }
    }

    /** A yuzu balanced on top of the head, a leaf on top; it makes way for any hat. */
    private fun yuzu(pose: Pose) {
        val hat = pose.hat ?: look?.hat
        if (hat != null && hat != Hat.NONE) return
        headMatrix(0f, 0f, -hh * 1.0f)
        val fruit = path(); oval(0f, -0.05f, 0.064f, 0.058f).transform(mx, fruit)
        add(fruit, 0xFFF3A93B.toInt(), T_WEAR, grain = false)
        val leaf = path()
        leaf.moveTo(0f, -0.104f)
        leaf.cubicTo(0.018f, -0.142f, 0.052f, -0.146f, 0.07f, -0.13f)
        leaf.cubicTo(0.05f, -0.104f, 0.022f, -0.098f, 0f, -0.104f)
        leaf.close()
        val l2 = path(); leaf.transform(mx, l2)
        add(l2, 0xFF6E9A4B.toInt(), T_WEAR, grain = false)
    }

    private fun standingEar(b: Breed, side: Int, droop: Float, flick: Float, wig: Float) {
        val s = side.toFloat()
        val sizeK = b.earSize
        // base width, height, roundness of the tip, and where it sits on the head
        var eb = 0.086f; var eh = 0.145f; var round = 0f
        var ex = s * hw * 0.58f; var ey = -hh * 0.7f; var lean = 20f
        when (b.ears) {
            Ears.BIG -> { eb = 0.1f; eh = 0.19f }
            Ears.SMALL -> { eb = 0.072f; eh = 0.1f; round = 0.3f }
            Ears.TUFT -> { eb = 0.088f; eh = 0.16f }
            Ears.PRICK -> { eb = 0.094f; eh = 0.15f; round = 0.35f; ex = s * hw * 0.6f; lean = 16f }
            Ears.BAT -> { eb = 0.11f; eh = 0.17f; round = 0.85f; ex = s * hw * 0.62f; lean = 26f }
            Ears.ROUND -> {
                eb = 0.058f; eh = 0.062f; round = 1f
                if (b.kind == Kind.OTTER) { ex = s * hw * 0.86f; ey = -hh * 0.45f; lean = 50f } else { ex = s * hw * 0.66f; ey = -hh * 0.82f; lean = 24f }
            }
            Ears.PANDA -> { eb = 0.1f; eh = 0.125f; round = 0.9f; ex = s * hw * 0.66f; ey = -hh * 0.66f; lean = 30f }
            else -> {}
        }
        val ebs = eb * sizeK; val ehs = eh * sizeK
        val ear = path()
        ear.moveTo(-ebs, 0.02f)
        ear.cubicTo(-ebs * 0.9f, -ehs * 0.42f, -ebs * (0.4f + 0.5f * round), -ehs * (0.95f + 0.05f * round), -ebs * 0.04f * (1f - round), -ehs)
        ear.cubicTo(ebs * (0.3f + 0.55f * round), -ehs * (0.98f + 0.02f * round), ebs * (0.86f + 0.1f * round), -ehs * 0.5f, ebs, 0.02f)
        ear.close()
        val rot0 = s * (lean + droop * 55f + flick * 22f + wig * s)
        headMatrix(rot0, ex, ey)
        val e2 = path()
        ear.transform(mx, e2)
        val earCol = earColor(b)
        add(e2, earCol, T_EAR)
        // inner ear (a red panda's ear is the other way round: white fur round a dark middle)
        val inner = path()
        val k = if (b.ears == Ears.ROUND) 0.55f else 0.6f
        inner.moveTo(-ebs * k, 0.0f)
        inner.cubicTo(-ebs * k * 0.86f, -ehs * 0.38f, -ebs * (0.25f + 0.3f * round), -ehs * 0.8f, -ebs * 0.02f, -ehs * 0.84f)
        inner.cubicTo(ebs * (0.2f + 0.35f * round), -ehs * 0.82f, ebs * k * 0.84f, -ehs * 0.42f, ebs * k, 0.0f)
        inner.close()
        val i2 = path()
        inner.transform(mx, i2)
        add(i2, b.innerEar, T_INNER, ink = false, grain = false)
        if (b.ears == Ears.TUFT) {
            // lynx tips
            val tuft = path()
            tuft.moveTo(-ebs * 0.12f, -ehs * 0.92f)
            tuft.quadTo(-ebs * 0.05f, -ehs * 1.25f, ebs * 0.1f, -ehs * 1.42f)
            tuft.quadTo(ebs * 0.04f, -ehs * 1.2f, ebs * 0.14f, -ehs * 0.92f)
            tuft.close()
            val t2 = path(); tuft.transform(mx, t2)
            add(t2, earCol, T_EAR, ink = false)
        }
    }

    private fun hangingEar(b: Breed, side: Int, droop: Float, flick: Float, wig: Float, mo: Motion, time: Float) {
        val s = side.toFloat()
        val sizeK = b.earSize
        val ear = path()
        var ex = s * hw * 0.78f; var ey = -hh * 0.62f
        // ears swing a little behind the head's own movement
        // positive turns clockwise, so -s swings the bottom of either ear outwards
        var rot = -s * (5f + flick * 9f - droop * 3f) + wig * 2f - mo.headX * 400f
        when (b.ears) {
            Ears.FOLD -> {
                val e = 0.075f * sizeK
                ear.moveTo(-e, 0.01f)
                ear.cubicTo(-e * 0.8f, -0.07f, e * 0.8f, -0.08f, e, 0.0f)
                ear.cubicTo(e * 0.4f, 0.035f, -e * 0.4f, 0.035f, -e, 0.01f)
                ear.close()
                ex = s * hw * 0.5f; ey = -hh * 0.84f; rot = s * (14f + droop * 30f)
                headMatrix(rot, ex, ey)
            }
            Ears.ROSE -> {
                // a pug's little folded-over ears
                val e = 0.07f * sizeK
                ear.moveTo(-e * 0.6f, 0.01f)
                ear.cubicTo(-e * 0.1f, -e * 0.9f, e * 1.0f, -e * 0.8f, e * 1.4f, e * 0.25f)
                ear.cubicTo(e * 1.0f, e * 0.6f, e * 0.4f, e * 0.6f, 0f, e * 0.45f)
                ear.cubicTo(-e * 0.4f, e * 0.35f, -e * 0.6f, e * 0.2f, -e * 0.6f, 0.01f)
                ear.close()
                ex = s * hw * 0.66f; ey = -hh * 0.8f
                headMatrix(rot * 0.5f + s * 8f, ex, ey, s)
            }
            Ears.FLOP -> {
                // a golden's soft triangle, folded over at the top
                val L = 0.17f * sizeK
                ear.moveTo(-0.045f, -0.01f)
                ear.cubicTo(0.03f, -0.045f, 0.095f, -0.015f, 0.105f, 0.04f)
                ear.cubicTo(0.11f, 0.1f, 0.075f, L * 0.82f, 0.03f, L)
                ear.cubicTo(0f, L * 1.03f, -0.03f, L * 0.8f, -0.05f, L * 0.48f)
                ear.cubicTo(-0.06f, 0.1f, -0.055f, 0.02f, -0.045f, -0.01f)
                ear.close()
                ex = s * hw * 0.8f; ey = -hh * 0.64f
                headMatrix(rot, ex, ey, s)
            }
            else -> {
                // long hanging ears: beagles, dachshunds, cavaliers, lop bunnies
                val L = when (b.ears) { Ears.FLUFFY -> 0.3f; Ears.LOP -> 0.33f; else -> 0.27f } * sizeK
                val W = if (b.ears == Ears.LOP) 0.095f else 0.1f
                ex = s * hw * 0.86f; ey = -hh * 0.52f
                ear.moveTo(-0.035f, -0.012f)
                ear.cubicTo(0.02f, -0.045f, W * 0.85f, -0.03f, W * 0.95f, 0.05f)
                ear.cubicTo(W * 1.05f, 0.15f, W * 0.95f, L * 0.84f, W * 0.55f, L)
                ear.cubicTo(W * 0.25f, L * 1.07f, -W * 0.3f, L * 1.05f, -W * 0.42f, L * 0.9f)
                ear.cubicTo(-W * 0.55f, L * 0.6f, -W * 0.5f, 0.1f, -0.035f, -0.012f)
                ear.close()
                if (b.ears == Ears.LOP) { ex = s * hw * 0.62f; ey = -hh * 0.9f; rot -= s * 24f }
                rot += sin(time * 1.3f + s) * 1.5f
                headMatrix(rot, ex, ey, s)
            }
        }
        val e2 = path()
        val src = if (b.ears == Ears.FLUFFY) furry(ear, 0.03f, 0.03f, b.seed + side * 7, sweep = 0.6f, lock = 0.95f) else ear
        src.transform(mx, e2)
        if (src !== ear) { val es = path(); ear.transform(mx, es); grew(e2, es, 0.03f * 1.3f) }
        add(e2, earColor(b), T_EAR)
    }

    private fun headColor(b: Breed) = b.base
    private fun earColor(b: Breed) = when (b.fur) {
        Fur.POINTS, Fur.MITTED, Fur.CALICO, Fur.MASK -> b.dark
        Fur.PANDA_FACE -> b.light
        Fur.BICOLOR -> if (b.kind == Kind.CAT) b.dark else b.base
        else -> b.base
    }

    // ------------------------------------------------------------------ decoration (markings + face)
    private fun decorate(c: Canvas, p: Piece, b: Breed, look: Look, pose: Pose, mo: Motion, time: Float, posture: Int) {
        // markings are clipped to the shape; when small, the smooth shape under the fur does the
        // same job for far less (the tufts are a pixel or two)
        val clip = if (unitPx < 140f) p.edge ?: p.path!! else p.path!!
        when (p.tag) {
            T_BODY -> { bodyMarks(c, clip, b, posture); sweater(c, clip, posture); if (b.starry) stars(c, clip, b, time, 10) }
            T_HEAD -> {
                c.save()
                c.translate(hx, hy); c.rotate(hRot); c.scale(hScale, hScale)
                headMarks(c, b)
                face(c, b, pose, mo, time)
                c.restore()
            }
            T_TAIL -> { tailMarks(c, clip, b); if (b.starry) stars(c, clip, b, time, 3) }
            in T_WING..(T_WING + 3) -> wingMarks(c, p, b, p.tag - T_WING)
            T_CLOUD -> cloudMarks(c, b, pose, time)
            T_BIB -> if (unitPx > 60f) bibStrokes(c, b)
            T_BELL -> {
                // the bell's slot and shine
                c.save(); c.concat(headM)
                line.color = 0xFF8A6A1E.toInt(); line.strokeWidth = 0.008f
                val y = hh * 0.86f + 0.075f
                c.drawLine(-0.022f, y + 0.008f, 0.022f, y + 0.008f, line)
                fill.color = 0xCCFFFFFF.toInt()
                c.drawPath(oval(-0.012f, y - 0.014f, 0.009f, 0.006f), fill)
                c.restore()
            }
            T_LEG -> legMarks(c, p.path!!, b)
            T_LEG + 20, T_LEG + 21 -> { legMarks(c, p.path!!, b); legLines(c, b, p.tag - T_LEG - 20) }
            in (T_FOOT + 10)..(T_FOOT + 13) -> {
                val i = p.tag - T_FOOT - 10
                val sh = shoe()
                if (sh != null) {
                    // a shoe: a pale sole along the bottom of the paw
                    c.save(); c.clipPath(p.path!!)
                    fill.color = sh.color2; c.drawRect(pawX[i] - 0.1f, pawY[i] + 0.012f, pawX[i] + 0.1f, pawY[i] + 0.1f, fill)
                    c.restore()
                } else if (i < 2 && pawUp[i]) beans(c, pawX[i], pawY[i], b)
                else toes(c, pawX[i], pawY[i], b, i)
            }
        }
    }

    private fun softFur(c: Canvas, col: Int, alpha: Float, xs: FloatArray) {
        // xs = [x0,y0,x1,y1, ...] short strokes
        line.color = Colors.alpha(col, alpha)
        line.strokeWidth = 0.012f
        var i = 0
        while (i + 3 < xs.size) { c.drawLine(xs[i], xs[i + 1], xs[i + 2], xs[i + 3], line); i += 4 }
    }

    /** Hoodie, puffer, tee or raincoat on an animal: the coat over the chest and back, each with its own details. */
    private fun top(c: Canvas, body: Path, posture: Int, w: Worn) {
        c.save()
        c.clipPath(body)
        val dark = Colors.darken(w.color, 0.16f)
        val detail = unitPx > 60f
        if (posture == WALK) {
            val x0 = -haunchW * 0.12f
            fill.color = w.color; c.drawRect(x0, -2f, 2f, 1f, fill)
            fill.color = dark; c.drawRect(x0, -2f, x0 + 0.035f, 1f, fill)
            if (w.wear == Wear.PUFFER && detail) { line.color = dark; line.strokeWidth = 0.01f; var x = x0 + 0.1f; while (x < 0.6f) { c.drawLine(x, -2f, x, 1f, line); x += 0.08f } }
        } else {
            val hem = when (posture) { SIT -> -0.15f; LOAF -> -0.17f; else -> -0.3f }
            fill.color = w.color; c.drawRect(-2f, -2f, 2f, hem, fill)
            fill.color = dark; c.drawRect(-2f, hem - 0.035f, 2f, hem, fill)
            val by = if (posture == SIT || posture == LOAF) chestY + 0.02f else chestY + 0.04f
            when (w.wear) {
                Wear.HOODIE -> {
                    fill.color = Colors.darken(w.color, 0.08f); c.drawRoundRect(-0.11f, by + 0.02f, 0.11f, by + 0.1f, 0.03f, 0.03f, fill)
                    line.color = dark; line.strokeWidth = 0.008f; c.drawRoundRect(-0.11f, by + 0.02f, 0.11f, by + 0.1f, 0.03f, 0.03f, line)
                }
                Wear.PUFFER -> if (detail) {
                    line.color = dark; line.strokeWidth = 0.01f
                    var y = by - 0.06f
                    while (y < hem - 0.04f) { c.drawLine(-2f, y, 2f, y, line); y += 0.06f }
                    line.color = w.color2; line.strokeWidth = 0.014f; c.drawLine(0f, -2f, 0f, hem, line)
                }
                Wear.TEE -> {
                    fill.color = w.color2; c.drawCircle(0f, by + 0.02f, 0.045f, fill)
                    fill.color = w.color; c.drawCircle(0f, by + 0.02f, 0.022f, fill)
                }
                Wear.RAINCOAT -> {
                    fill.color = w.color2
                    var y = by - 0.04f
                    while (y < hem - 0.04f) { c.drawRoundRect(-0.025f, y - 0.009f, 0.025f, y + 0.009f, 0.009f, 0.009f, fill); y += 0.06f }
                    fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.25f); c.drawRoundRect(-0.2f, by - 0.08f, -0.16f, hem - 0.06f, 0.02f, 0.02f, fill)
                }
                else -> {}
            }
        }
        c.restore()
    }

    /** A knitted holiday sweater: the coat's colour over the chest, a pale patterned band, a ribbed hem. */
    private fun sweater(c: Canvas, body: Path, posture: Int) {
        val l = look ?: return
        l.wear.firstOrNull { it.wear == Wear.HOODIE || it.wear == Wear.PUFFER || it.wear == Wear.TEE || it.wear == Wear.RAINCOAT }?.let { top(c, body, posture, it); return }
        val sw = l.worn(Wear.SWEATER) ?: return
        c.save()
        c.clipPath(body)
        val rib = Colors.darken(sw.color, 0.16f)
        val detail = unitPx > 60f
        if (posture == WALK) {
            // seen from the side: it covers the front of the body, the hem round the middle
            val x0 = -haunchW * 0.12f
            fill.color = sw.color; c.drawRect(x0, -2f, 2f, 1f, fill)
            fill.color = rib; c.drawRect(x0, -2f, x0 + 0.04f, 1f, fill)
            fill.color = sw.color2; c.drawRect(x0 + 0.1f, -2f, x0 + 0.16f, 1f, fill)
            if (detail) { fill.color = sw.color; for (k in 0..6) c.drawPath(oval(x0 + 0.13f, torsoTop + k * 0.045f, 0.012f, 0.012f), fill) }
        } else {
            val hem = when (posture) { SIT -> -0.15f; LOAF -> -0.17f; else -> -0.3f }
            fill.color = sw.color; c.drawRect(-2f, -2f, 2f, hem, fill)
            fill.color = rib; c.drawRect(-2f, hem - 0.04f, 2f, hem, fill)
            if (detail) {
                line.color = Colors.darken(sw.color, 0.3f); line.strokeWidth = 0.008f
                var x = -0.4f
                while (x < 0.4f) { c.drawLine(x, hem - 0.036f, x, hem - 0.004f, line); x += 0.03f }
            }
            // the pale band across the chest, with little knitted diamonds
            val by = if (posture == SIT || posture == LOAF) chestY + 0.02f else chestY + 0.04f
            fill.color = sw.color2; c.drawRect(-2f, by - 0.035f, 2f, by + 0.035f, fill)
            if (detail) {
                fill.color = sw.color
                var x = -0.36f
                while (x < 0.4f) {
                    val d = path()
                    d.moveTo(x, by - 0.02f); d.lineTo(x + 0.018f, by); d.lineTo(x, by + 0.02f); d.lineTo(x - 0.018f, by); d.close()
                    c.drawPath(d, fill)
                    x += 0.06f
                }
            }
        }
        c.restore()
    }

    private fun bodyMarks(c: Canvas, body: Path, b: Breed, posture: Int) {
        c.save()
        c.clipPath(body)
        val w = haunchW
        when (b.fur) {
            Fur.TABBY -> {
                fill.color = Colors.alpha(b.dark, 0.85f)
                if (posture == WALK) {
                    for (k in 0..4) {
                        val x = -w * 0.7f + k * w * 0.33f
                        stripe(c, x, torsoTop - 0.02f, x - 0.03f, torsoTop + 0.13f, 0.05f)
                    }
                } else {
                    // curved stripes on the haunches and flanks
                    for (s in intArrayOf(-1, 1)) {
                        for (k in 0..2) {
                            val y = -0.12f - k * 0.075f
                            stripe(c, s * w * 1.05f, y, s * w * 0.55f, y + 0.035f, 0.042f - k * 0.006f)
                        }
                        stripe(c, s * 0.19f, torsoTop + 0.08f, s * 0.11f, torsoTop + 0.1f, 0.035f)
                    }
                }
            }
            Fur.CALICO, Fur.TORTIE -> {
                val sd = b.seed
                patch(c, -w * 0.55f, -0.15f, 0.2f, 0.15f, b.third, sd)
                patch(c, w * 0.6f, -0.28f, 0.16f, 0.13f, b.dark, sd + 3)
                patch(c, w * 0.2f, -0.05f, 0.1f, 0.07f, b.third, sd + 5)
                if (posture == WALK) patch(c, 0f, torsoTop + 0.02f, 0.2f, 0.09f, b.dark, sd + 9)
            }
            Fur.SPOTS -> {
                for (k in 0 until 12) {
                    val x = (h(b.seed, k) - 0.5f) * w * 2f
                    val y = -0.04f - h(b.seed + 1, k) * (abs(torsoTop) - 0.05f)
                    rosette(c, x, y, 0.028f + 0.012f * h(b.seed + 2, k), b)
                }
            }
            Fur.POINTS, Fur.MITTED -> {
                // the body is a touch darker along the back
                fill.color = Colors.alpha(b.dark, 0.18f)
                c.drawPath(oval(0f, torsoTop + 0.05f, w * 0.9f, 0.12f), fill)
            }
            else -> {}
        }
        if (posture == WALK) {
            val bc = bibColor(b)
            if (bc != 0) { fill.color = bc; c.drawPath(oval(haunchW * 0.4f, chestY + 0.1f, 0.17f, 0.055f), fill) }
        }
        // haunch crease: shows the thigh under the fur (front sit only)
        if (posture == SIT) {
            line.color = Colors.alpha(edge(b.base), 0.3f)
            line.strokeWidth = 0.011f
            for (s in intArrayOf(-1, 1)) {
                val pth = path()
                pth.moveTo(s * w * 0.5f, -0.035f)
                pth.quadTo(s * w * 0.4f, -0.16f, s * w * 0.66f, -0.22f)
                c.drawPath(pth, line)
            }
        }
        c.restore()
    }

    /** The chest: white, cream, a lighter ruff, or just the coat (to hide where coloured legs join). */
    private fun bibColor(b: Breed): Int = when (b.fur) {
        Fur.PANDA_FACE -> b.dark
        Fur.MASK -> Colors.mix(b.base, 0xFFFFFFFF.toInt(), 0.2f)
        Fur.DALMATIAN -> 0
        Fur.TUXEDO, Fur.CALICO, Fur.MITTED, Fur.BICOLOR, Fur.URAJIRO, Fur.HUSKY, Fur.TRICOLOR, Fur.BLAZE, Fur.TABBY, Fur.SPOTS -> b.light
        else -> when {
            b.coat == Coat.LONG || b.coat == Coat.FLUFFY -> Colors.mix(b.base, 0xFFFFFFFF.toInt(), 0.22f)
            legCol(b) != b.base -> b.base
            else -> 0
        }
    }

    /** The chest ruff, laid over the tops of the front legs so they grow out of the fur. */
    private fun addBib(b: Breed, posture: Int) {
        val col = bibColor(b)
        if (col == 0 || look?.wears(Wear.SWEATER) == true) return
        val ry = when (posture) { LOAF -> 0.11f; SIT -> 0.165f; else -> 0.19f }
        val rx = 0.122f * (0.9f + 0.2f * b.chonk)
        val bp = path()
        // a shield: round at the top, a soft point of fur at the bottom
        val top = chestY - ry * 0.9f; val bot = chestY + ry
        bp.moveTo(0f, top)
        bp.cubicTo(rx * 0.9f, top, rx * 1.1f, chestY - ry * 0.2f, rx * 0.8f, chestY + ry * 0.45f)
        bp.cubicTo(rx * 0.55f, bot - ry * 0.15f, rx * 0.2f, bot, 0f, bot)
        bp.cubicTo(-rx * 0.2f, bot, -rx * 0.55f, bot - ry * 0.15f, -rx * 0.8f, chestY + ry * 0.45f)
        bp.cubicTo(-rx * 1.1f, chestY - ry * 0.2f, -rx * 0.9f, top, 0f, top)
        bp.close()
        val fl = 0.016f + coatAmp(b) * 0.7f
        val fbp = furry(bp, fl, 0.02f, b.seed * 5 + 9, Mask { _, y, _, _ -> if (y < chestY - ry * 0.3f) 0f else 1f }, sweep = 1.1f)
        add(fbp, col, T_BIB, ink = false)
    }

    private fun bibStrokes(c: Canvas, b: Breed) {
        val col = bibColor(b)
        line.color = Colors.alpha(Colors.darken(col, 0.3f), 0.3f)
        line.strokeWidth = 0.008f
        for (k in 0..2) {
            val x = (k - 1) * 0.04f
            val y0 = chestY + 0.01f + (k % 2) * 0.03f
            c.drawLine(x, y0, x + 0.003f, y0 + 0.03f, line)
        }
    }

    private fun stripe(c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, w: Float) {
        val p = path()
        val dx = x1 - x0; val dy = y1 - y0
        val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f)
        val nx = -dy / l; val ny = dx / l
        p.moveTo(x0 + nx * w / 2f, y0 + ny * w / 2f)
        p.quadTo((x0 + x1) / 2f + nx * w * 0.2f, (y0 + y1) / 2f + ny * w * 0.2f, x1, y1)
        p.quadTo((x0 + x1) / 2f - nx * w * 0.2f, (y0 + y1) / 2f - ny * w * 0.2f, x0 - nx * w / 2f, y0 - ny * w / 2f)
        p.close()
        c.drawPath(p, fill)
    }

    private fun patch(c: Canvas, x: Float, y: Float, rx: Float, ry: Float, col: Int, seed: Int) {
        val p = path()
        val n = 7
        for (i in 0..n) {
            val a = i * 2f * PI.toFloat() / n
            val r = 0.75f + 0.45f * h(seed, i % n)
            val px = x + cos(a) * rx * r; val py = y + sin(a) * ry * r
            if (i == 0) p.moveTo(px, py) else {
                val am = (i - 0.5f) * 2f * PI.toFloat() / n
                val rm = 0.8f + 0.5f * h(seed + 11, i % n)
                p.quadTo(x + cos(am) * rx * rm * 1.05f, y + sin(am) * ry * rm * 1.05f, px, py)
            }
        }
        p.close()
        fill.color = col
        c.drawPath(furry(p, 0.01f, 0.02f, seed * 3, sweep = 0.3f), fill)
    }

    private fun rosette(c: Canvas, x: Float, y: Float, r: Float, b: Breed) {
        fill.color = b.dark
        c.drawPath(oval(x, y, r * 1.15f, r), fill)
        fill.color = b.third
        c.drawPath(oval(x + r * 0.1f, y + r * 0.05f, r * 0.62f, r * 0.55f), fill)
    }

    private var tailN = 0
    private var tailW = 0.07f

    private fun tailMarks(c: Canvas, tail: Path, b: Breed) {
        val ringed = b.fur == Fur.TABBY || b.tail == Tail.RINGED
        val tipped = b.fur == Fur.TUXEDO || b.fur == Fur.TRICOLOR || b.fur == Fur.BLAZE
        if ((!ringed && !tipped) || tailN < 3) return
        c.save(); c.clipPath(tail)
        if (ringed) {
            fill.color = if (b.kind == Kind.RED_PANDA) b.third else Colors.alpha(b.dark, 0.9f)
            // rings across the tail, closer together towards the tip, the tip itself dark
            var t = 0.28f
            while (t < 0.98f) {
                val f = t * (tailN - 1); val i = f.toInt().coerceAtMost(tailN - 2); val u = f - i
                val x = tailX[i] + (tailX[i + 1] - tailX[i]) * u; val y = tailY[i] + (tailY[i + 1] - tailY[i]) * u
                var dx = tailX[i + 1] - tailX[i]; var dy = tailY[i + 1] - tailY[i]
                val l = sqrt(dx * dx + dy * dy).coerceAtLeast(1e-4f); dx /= l; dy /= l
                val half = tailW * 0.9f
                stripe(c, x - dy * half - dx * 0.008f, y + dx * half - dy * 0.008f, x + dy * half + dx * 0.008f, y - dx * half + dy * 0.008f, 0.028f)
                t += 0.19f
            }
        }
        // a dipped tip
        val i = tailN - 1
        fill.color = if (tipped) b.light else if (ringed) Colors.alpha(b.dark, 0.9f) else 0
        if (fill.color != 0) c.drawPath(oval(tailX[i], tailY[i], tailW * 0.9f, tailW * 0.9f), fill)
        c.restore()
    }

    /** Tabby legs get two soft bars across. */
    private fun legMarks(c: Canvas, leg: Path, b: Breed) {
        if (b.fur != Fur.TABBY) return
        c.save(); c.clipPath(leg)
        val bounds = rect
        leg.computeBounds(bounds, true)
        fill.color = Colors.alpha(b.dark, 0.75f)
        val x0 = bounds.left - 0.02f; val x1 = bounds.right + 0.02f
        val h0 = bounds.height()
        for (k in 1..2) {
            val y = bounds.top + h0 * (0.18f + 0.22f * k)
            stripe(c, x0, y, x1, y + 0.012f, 0.028f)
        }
        c.restore()
    }

    /** A front leg resting under the chest: a line down its inner side and the lower outer side. */
    private fun legLines(c: Canvas, b: Breed, i: Int) {
        val s = if (i == 0) -1f else 1f
        val x0 = legTop[i]; val y0 = legTopY[i]; val x1 = pawX[i]; val y1 = pawY[i]
        val hw2 = 0.048f
        line.color = Colors.alpha(edge(legCol(b)), 0.8f)
        line.strokeWidth = max(ow * 0.85f, 0.012f)
        val inner = path()
        val ys = y0 + 0.11f
        inner.moveTo(x0 - s * hw2 + (x1 - x0) * 0.35f, ys)
        inner.quadTo(x1 - s * hw2 * 0.9f, (ys + y1) / 2f, x1 - s * hw2 * 0.85f, y1 - 0.025f)
        c.drawPath(inner, line)
        val outer = path()
        val yo = y1 - 0.15f
        outer.moveTo(x1 + s * hw2 * 1.02f, yo)
        outer.quadTo(x1 + s * hw2 * 1.05f, (yo + y1) / 2f, x1 + s * hw2 * 0.95f, y1 - 0.025f)
        c.drawPath(outer, line)
    }

    /** Toe lines on a paw resting on the ground. */
    private fun toes(c: Canvas, x: Float, y: Float, b: Breed, i: Int) {
        line.color = Colors.alpha(edge(pawCol(b, i < 2)), 0.55f)
        line.strokeWidth = 0.01f
        c.drawLine(x - 0.016f, y + 0.008f, x - 0.016f, y + 0.03f, line)
        c.drawLine(x + 0.016f, y + 0.008f, x + 0.016f, y + 0.03f, line)
    }

    /** A raised paw shows its toe beans. */
    private fun beans(c: Canvas, x: Float, y: Float, b: Breed) {
        val bean = if (Colors.luminance(pawCol(b, true)) < 0.25f) 0xFF5A4650.toInt() else 0xFFF49AA8.toInt()
        fill.color = bean
        c.drawPath(oval(x, y + 0.012f, 0.024f, 0.019f), fill)
        for (k in -1..1) c.drawPath(oval(x + k * 0.022f, y - 0.022f - (if (k == 0) 0.006f else 0f), 0.011f, 0.012f), fill)
    }

    // ------------------------------------------------------------------ head markings
    private fun headMarks(c: Canvas, b: Breed) {
        val hp = headLocal
        hp.reset(); headShape(b, hp)
        c.save(); c.clipPath(hp)
        val w = hw; val hgt = hh
        when (b.fur) {
            Fur.TABBY -> {
                fill.color = Colors.alpha(b.dark, 0.9f)
                // the forehead "M"
                stripe(c, -0.05f, -hgt * 1.02f, -0.04f, -hgt * 0.42f, 0.026f)
                stripe(c, 0f, -hgt * 1.02f, 0f, -hgt * 0.5f, 0.03f)
                stripe(c, 0.05f, -hgt * 1.02f, 0.04f, -hgt * 0.42f, 0.026f)
                // cheek stripes from the outer eye corners
                for (s in intArrayOf(-1, 1)) {
                    stripe(c, s * w * 0.62f, 0.0f, s * w * 1.05f, -0.02f, 0.022f)
                    stripe(c, s * w * 0.7f, 0.05f, s * w * 1.05f, 0.06f, 0.018f)
                }
            }
            Fur.TUXEDO -> {
                // white muzzle and chin, a soft inverted V
                fill.color = b.light
                val p = path()
                p.moveTo(0f, -0.01f)
                p.cubicTo(-0.05f, 0.02f, -0.13f, 0.08f, -0.15f, hgt * 1.1f)
                p.lineTo(0.15f, hgt * 1.1f)
                p.cubicTo(0.13f, 0.08f, 0.05f, 0.02f, 0f, -0.01f)
                p.close()
                c.drawPath(furry(p, 0.008f, 0.02f, b.seed + 21), fill)
            }
            Fur.CALICO -> {
                patch(c, -w * 0.6f, -hgt * 0.65f, 0.13f, 0.1f, b.third, b.seed + 31)
                patch(c, w * 0.62f, -hgt * 0.7f, 0.11f, 0.09f, b.dark, b.seed + 37)
            }
            Fur.POINTS, Fur.MITTED -> {
                // the mask: darkest on the nose, spreading out round the eyes like a soft heart
                val mitted = b.fur == Fur.MITTED
                val col = if (mitted) Colors.mix(b.base, b.dark, 0.5f) else Colors.mix(b.base, b.dark, 0.75f)
                fill.color = col
                val mp = path()
                mp.moveTo(0f, -hgt * 0.38f)
                mp.cubicTo(w * 0.28f, -hgt * 0.42f, w * 0.62f, -hgt * 0.2f, w * 0.6f, hgt * 0.22f)
                mp.cubicTo(w * 0.58f, hgt * 0.62f, w * 0.3f, hgt * 0.86f, 0f, hgt * 0.88f)
                mp.cubicTo(-w * 0.3f, hgt * 0.86f, -w * 0.58f, hgt * 0.62f, -w * 0.6f, hgt * 0.22f)
                mp.cubicTo(-w * 0.62f, -hgt * 0.2f, -w * 0.28f, -hgt * 0.42f, 0f, -hgt * 0.38f)
                mp.close()
                c.drawPath(furry(mp, 0.012f, 0.02f, b.seed + 41, sweep = 0.2f), fill)
                fill.color = Colors.mix(col, b.dark, 0.5f)
                c.drawPath(oval(0f, hgt * 0.42f, w * 0.26f, hgt * 0.3f), fill)
                if (mitted) {
                    // the ragdoll's white blaze down the nose to the chin
                    fill.color = b.light
                    val p = path()
                    p.moveTo(0f, -hgt * 0.1f)
                    p.cubicTo(-0.02f, 0.02f, -0.06f, hgt * 0.5f, -0.085f, hgt * 1.05f)
                    p.lineTo(0.085f, hgt * 1.05f)
                    p.cubicTo(0.06f, hgt * 0.5f, 0.02f, 0.02f, 0f, -hgt * 0.1f)
                    p.close()
                    c.drawPath(p, fill)
                }
            }
            Fur.URAJIRO, Fur.BICOLOR -> {
                // cream cheeks and chin (shiba, corgi, hamster, otter)
                fill.color = b.light
                val p = path()
                p.moveTo(-w * 1.1f, -hgt * 0.02f)
                p.cubicTo(-w * 0.75f, hgt * 0.1f, -w * 0.4f, -hgt * 0.08f, 0f, -hgt * 0.12f)
                p.cubicTo(w * 0.4f, -hgt * 0.08f, w * 0.75f, hgt * 0.1f, w * 1.1f, -hgt * 0.02f)
                p.lineTo(w * 1.1f, hgt * 1.4f); p.lineTo(-w * 1.1f, hgt * 1.4f); p.close()
                c.drawPath(furry(p, 0.01f, 0.02f, b.seed + 61, sweep = 0.4f), fill)
            }
            Fur.HUSKY -> {
                // a white face under a dark cap with a widow's peak
                fill.color = b.light
                c.drawRect(-w * 1.3f, -hgt * 1.3f, w * 1.3f, hgt * 1.4f, fill)
                fill.color = b.base
                val p = path()
                p.moveTo(-w * 1.3f, -hgt * 0.02f)
                p.quadTo(-w * 0.62f, -hgt * 0.62f, -w * 0.16f, -hgt * 0.4f)
                p.lineTo(0f, -hgt * 0.08f)
                p.lineTo(w * 0.16f, -hgt * 0.4f)
                p.quadTo(w * 0.62f, -hgt * 0.62f, w * 1.3f, -hgt * 0.02f)
                p.lineTo(w * 1.3f, -hgt * 1.4f); p.lineTo(-w * 1.3f, -hgt * 1.4f); p.close()
                c.drawPath(p, fill)
            }
            Fur.TRICOLOR, Fur.BLAZE -> {
                // a white blaze from the forehead down to the muzzle
                fill.color = b.light
                val p = path()
                p.moveTo(-0.018f, -hgt * 1.1f)
                p.lineTo(0.018f, -hgt * 1.1f)
                p.cubicTo(0.022f, -hgt * 0.4f, 0.05f, hgt * 0.1f, w * 0.5f, hgt * 0.5f)
                p.lineTo(w * 0.5f, hgt * 1.4f); p.lineTo(-w * 0.5f, hgt * 1.4f); p.lineTo(-w * 0.5f, hgt * 0.5f)
                p.cubicTo(-0.05f, hgt * 0.1f, -0.022f, -hgt * 0.4f, -0.018f, -hgt * 1.1f)
                p.close()
                c.drawPath(p, fill)
            }
            Fur.PANDA_FACE -> {
                // red panda: white muzzle and cheeks, white brow spots, dark tear lines
                fill.color = b.light
                val p = path()
                p.moveTo(-w * 1.1f, hgt * 0.15f)
                p.cubicTo(-w * 0.7f, hgt * 0.3f, -w * 0.45f, hgt * 0.12f, -w * 0.25f, hgt * 0.22f)
                p.cubicTo(-w * 0.12f, hgt * 0.05f, w * 0.12f, hgt * 0.05f, w * 0.25f, hgt * 0.22f)
                p.cubicTo(w * 0.45f, hgt * 0.12f, w * 0.7f, hgt * 0.3f, w * 1.1f, hgt * 0.15f)
                p.lineTo(w * 1.1f, hgt * 1.4f); p.lineTo(-w * 1.1f, hgt * 1.4f); p.close()
                c.drawPath(furry(p, 0.012f, 0.02f, b.seed + 71, sweep = 0.4f), fill)
                for (sd in intArrayOf(-1, 1)) c.drawPath(oval(sd * w * 0.42f, -hgt * 0.48f, 0.04f, 0.026f), fill)
                fill.color = Colors.mix(b.base, b.dark, 0.55f)
                for (sd in intArrayOf(-1, 1)) stripe(c, sd * w * 0.44f, hgt * 0.1f, sd * w * 0.36f, hgt * 0.62f, 0.04f)
            }
            Fur.DALMATIAN -> {
                fill.color = b.dark
                for (k in 0 until 7) {
                    val x = (h(b.seed + 80, k) - 0.5f) * w * 1.8f
                    val y = -hgt * 0.95f + h(b.seed + 81, k) * hgt * 1.6f
                    if (abs(x) < w * 0.55f && y > -hgt * 0.2f && y < hgt * 0.3f) continue
                    c.drawPath(oval(x, y, 0.02f, 0.017f), fill)
                }
            }
            Fur.SPOTS -> {
                for (k in 0 until 6) {
                    val x = (h(b.seed + 50, k) - 0.5f) * w * 1.6f
                    val y = -hgt * 0.9f + h(b.seed + 51, k) * hgt * 0.5f
                    fill.color = b.dark
                    c.drawPath(oval(x, y, 0.016f, 0.013f), fill)
                }
            }
            else -> {}
        }
        if (b.wrinkles) {
            line.color = Colors.alpha(edge(b.base), 0.35f)
            line.strokeWidth = 0.01f
            for (k in 0..2) {
                val y = -hgt * 0.75f + k * 0.03f
                val p = path(); p.moveTo(-0.07f + k * 0.01f, y); p.quadTo(0f, y - 0.018f, 0.07f - k * 0.01f, y)
                c.drawPath(p, line)
            }
        }
        // a few soft fur strokes at the cheeks (hand-drawn feel)
        if (b.coat != Coat.BALD && unitPx > 60f) {
            line.color = Colors.alpha(edge(b.base), 0.22f)
            line.strokeWidth = 0.008f
            for (s in intArrayOf(-1, 1)) {
                c.drawLine(s * w * 0.86f, hgt * 0.2f, s * w * 0.95f, hgt * 0.32f, line)
                c.drawLine(s * w * 0.8f, hgt * 0.38f, s * w * 0.86f, hgt * 0.5f, line)
            }
        }
        c.restore()
    }

    private val headLocal = Path()

    // ------------------------------------------------------------------ face
    /** Glasses and sunglasses on an animal's face: round specs, shades, hearts or stars over the eyes. */
    private fun specs(c: Canvas, fx: Float, ex: Float, ey: Float, er: Float, ink: Int) {
        val l = look ?: return
        val w = l.worn(Wear.GLASSES) ?: l.worn(Wear.SHADES) ?: l.worn(Wear.HEART_SHADES) ?: l.worn(Wear.STAR_SHADES) ?: return
        val r = er * 1.7f
        for (s in intArrayOf(-1, 1)) {
            val cx = fx + s * ex; val cy = ey
            val lens = path()
            when (w.wear) {
                Wear.HEART_SHADES -> {
                    lens.moveTo(cx, cy + r * 0.85f)
                    lens.cubicTo(cx - r * 1.3f, cy + r * 0.05f, cx - r * 0.75f, cy - r * 0.95f, cx, cy - r * 0.35f)
                    lens.cubicTo(cx + r * 0.75f, cy - r * 0.95f, cx + r * 1.3f, cy + r * 0.05f, cx, cy + r * 0.85f)
                    lens.close()
                }
                Wear.STAR_SHADES -> {
                    for (k in 0 until 10) {
                        val a = -PI.toFloat() / 2f + k * PI.toFloat() / 5f
                        val rr = if (k % 2 == 0) r * 1.15f else r * 0.55f
                        if (k == 0) lens.moveTo(cx + cos(a) * rr, cy + sin(a) * rr) else lens.lineTo(cx + cos(a) * rr, cy + sin(a) * rr)
                    }
                    lens.close()
                }
                Wear.SHADES -> { rect.set(cx - r * 1.05f, cy - r * 0.75f, cx + r * 1.05f, cy + r * 0.7f); lens.addRoundRect(rect, r * 0.4f, r * 0.4f, Path.Direction.CW) }
                else -> lens.addCircle(cx, cy, r, Path.Direction.CW)
            }
            if (w.wear == Wear.GLASSES) {
                line.color = w.color; line.strokeWidth = 0.011f; c.drawPath(lens, line)
            } else {
                fill.color = w.color; c.drawPath(lens, fill)
                line.color = ink; line.strokeWidth = 0.008f; c.drawPath(lens, line)
                fill.color = 0x88FFFFFF.toInt(); c.drawCircle(cx - r * 0.35f, cy - r * 0.3f, r * 0.18f, fill)
            }
        }
        line.color = if (w.wear == Wear.GLASSES) w.color else ink; line.strokeWidth = 0.01f
        c.drawLine(fx - ex + r * 0.9f, ey - r * 0.2f, fx + ex - r * 0.9f, ey - r * 0.2f, line)
    }

    private fun face(c: Canvas, b: Breed, pose: Pose, mo: Motion, time: Float) {
        val fx = (pose.lookX * 0.024f).coerceIn(-0.03f, 0.03f)
        val fy = (pose.lookY * 0.012f).coerceIn(-0.016f, 0.016f)
        val flat = b.flat
        val ex = when (b.kind) {
            Kind.CAPYBARA -> 0.104f
            Kind.OTTER -> 0.088f
            Kind.HAMSTER -> 0.098f
            else -> (0.1f + 0.02f * flat) * (hw / 0.245f)
        }
        val ey = when (b.kind) {
            Kind.CAPYBARA -> -hh * 0.3f + fy
            Kind.DOG -> -0.012f + fy
            Kind.OTTER -> -0.01f + fy
            else -> 0.008f + fy
        }
        val er = 0.054f * b.eyeSize * (1f + 0.08f * flat)
        val ink = 0xFF221C26.toInt()

        // muzzle pads + chin
        val my = 0.085f + fy - flat * 0.012f
        val muzzleCol = when (b.fur) {
            Fur.TUXEDO, Fur.CALICO, Fur.MITTED, Fur.URAJIRO, Fur.HUSKY, Fur.BLAZE -> b.light
            Fur.POINTS -> Colors.mix(b.dark, 0xFFFFFFFF.toInt(), 0.1f)
            else -> Colors.mix(b.base, 0xFFFFFFFF.toInt(), if (Colors.luminance(b.base) < 0.3f) 0.08f else 0.28f)
        }
        when (b.kind) {
            Kind.DOG -> dogMuzzle(c, b, fx, fy, if (b.fur == Fur.MASK) b.dark else muzzleCol)
            Kind.CAPYBARA -> {}
            Kind.OTTER, Kind.HAMSTER -> {
                fill.color = if (b.kind == Kind.OTTER) b.light else muzzleCol
                for (s in intArrayOf(-1, 1)) c.drawPath(oval(fx + s * 0.036f, my + 0.02f, 0.044f, 0.032f), fill)
            }
            else -> {
                fill.color = muzzleCol
                for (s in intArrayOf(-1, 1)) c.drawPath(oval(fx + s * 0.03f, my + 0.022f, 0.036f, 0.027f), fill)
            }
        }

        // cheeks
        val blush = pose.blush.coerceIn(0f, 1f)
        if (blush > 0.05f && Colors.luminance(b.base) > 0.2f) {
            fill.color = Colors.alpha(0xFFFF8E9E.toInt(), 0.32f * blush)
            for (s in intArrayOf(-1, 1)) c.drawPath(oval(fx + s * (ex + 0.05f), ey + 0.06f, 0.04f, 0.02f), fill)
        }

        // eyes
        val lid = max(pose.blink, if (mo.slow > 0f && pose.eyes == Eyes.OPEN) sin(mo.slow / 1.6f * PI.toFloat()) * 0.62f else 0f)
        for (s in intArrayOf(-1, 1)) eye(c, b, pose, fx + s * ex, ey, er, s.toFloat(), lid, ink, time)
        specs(c, fx, ex, ey, er, ink)
        if (b.brows) {
            // the little tan "eyebrow" dots of shibas, rottweilers and dobermanns
            fill.color = if (b.fur == Fur.URAJIRO || b.fur == Fur.HUSKY) b.light else b.third
            for (s in intArrayOf(-1, 1)) c.drawPath(oval(fx + s * (ex + 0.008f), ey - er * 1.75f, 0.024f, 0.015f), fill)
        }
        if (noseK > 0f) { c.translate(0f, sin(time * 30f) * 0.005f * noseK) }
        if (b.kind == Kind.DOG) { dogNoseMouth(c, b, pose, fx, fy, ink, time); return }
        if (b.kind == Kind.CAPYBARA) { capyNoseMouth(c, b, pose, fx, fy, ink, time); return }

        // nose
        val ny = my - 0.012f
        fill.color = b.nose
        val np = path()
        val nw = 0.026f * (1f + 0.2f * flat)
        np.moveTo(fx - nw, ny - 0.012f)
        np.quadTo(fx, ny - 0.02f, fx + nw, ny - 0.012f)
        np.quadTo(fx + nw * 0.9f, ny + 0.002f, fx, ny + 0.014f)
        np.quadTo(fx - nw * 0.9f, ny + 0.002f, fx - nw, ny - 0.012f)
        np.close()
        c.drawPath(np, fill)
        fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.5f)
        c.drawPath(oval(fx - nw * 0.35f, ny - 0.01f, nw * 0.3f, 0.004f), fill)

        // mouth
        line.color = Colors.alpha(ink, 0.85f)
        line.strokeWidth = 0.011f
        val mtop = ny + 0.014f
        // (talking out loud: open as wide as the voice is loud)
        when (if (pose.talk > 0.04f) Mouth.OPEN else pose.mouth) {
            Mouth.OPEN, Mouth.BIG, Mouth.YAWN, Mouth.NOM -> {
                val big = if (pose.talk > 0.04f) 0.45f + 0.8f * pose.talk
                    else when (pose.mouth) { Mouth.YAWN -> 1.6f; Mouth.BIG -> 1.25f; Mouth.NOM -> 0.8f + 0.3f * abs(sin(time * 12f)); else -> 1f }
                val mp = path()
                mp.moveTo(fx - 0.03f * big, mtop + 0.012f)
                mp.quadTo(fx, mtop + 0.005f, fx + 0.03f * big, mtop + 0.012f)
                mp.quadTo(fx + 0.024f * big, mtop + 0.05f * big, fx, mtop + 0.056f * big)
                mp.quadTo(fx - 0.024f * big, mtop + 0.05f * big, fx - 0.03f * big, mtop + 0.012f)
                mp.close()
                fill.color = 0xFF7A3443.toInt()
                c.drawPath(mp, fill)
                fill.color = 0xFFF38C9C.toInt()
                c.drawPath(oval(fx, mtop + 0.042f * big, 0.018f * big, 0.012f * big), fill)
                c.drawLine(fx, mtop - 0.004f, fx, mtop + 0.008f, line)
            }
            Mouth.TONGUE -> {
                wmouth(c, fx, mtop)
                fill.color = 0xFFF38C9C.toInt()
                c.drawPath(oval(fx + 0.006f, mtop + 0.03f, 0.013f, 0.016f), fill)
            }
            Mouth.FROWN -> {
                c.drawLine(fx, mtop - 0.004f, fx, mtop + 0.01f, line)
                val p = path(); p.moveTo(fx - 0.026f, mtop + 0.026f); p.quadTo(fx, mtop + 0.008f, fx + 0.026f, mtop + 0.026f)
                c.drawPath(p, line)
            }
            Mouth.FLAT, Mouth.WAVY -> {
                c.drawLine(fx, mtop - 0.004f, fx, mtop + 0.01f, line)
                c.drawLine(fx - 0.022f, mtop + 0.016f, fx + 0.022f, mtop + 0.016f, line)
            }
            Mouth.NONE -> {}
            else -> wmouth(c, fx, mtop)
        }

        // whiskers: two a side, they twitch now and then
        if (b.kind == Kind.CAT || b.kind == Kind.OTTER || b.kind == Kind.HAMSTER || b.kind == Kind.BUNNY) {
            val tw = if (mo.whisker > 0f) sin(mo.whisker / 0.25f * PI.toFloat() * 2f) * 0.008f else 0f
            val dark = Colors.luminance(b.base) < 0.3f
            line.color = if (dark) 0xB3EDE7F0.toInt() else Colors.alpha(ink, 0.38f)
            line.strokeWidth = 0.006f
            for (s in intArrayOf(-1, 1)) {
                for (k in 0..1) {
                    val y0 = my + 0.014f + k * 0.016f
                    val p = path()
                    p.moveTo(fx + s * 0.07f, y0)
                    p.quadTo(fx + s * 0.15f, y0 - 0.008f + tw, fx + s * 0.22f, y0 - 0.012f + k * 0.022f + tw)
                    c.drawPath(p, line)
                }
            }
        }
    }

    // ---------------- dogs: a muzzle you can boop, a big nose, a happy panting tongue
    private var mzY = 0f; private var mzRX = 0f; private var mzRY = 0f

    private fun dogMuzzle(c: Canvas, b: Breed, fx: Float, fy: Float, col: Int) {
        val m = b.muzzle
        mzRX = hw * (0.4f + 0.05f * (1f - m)) * (1f + 0.1f * b.flat)
        mzRY = hh * (0.32f + 0.18f * m) * (1f - 0.25f * b.flat)
        mzY = hh * (0.4f + 0.14f * m - 0.12f * b.flat) + fy * 0.5f
        val p = path()
        val x = fx * 0.6f; val t = mzY - mzRY; val btm = mzY + mzRY
        // a soft rounded square: the bridge of the nose up top, the chin below
        p.moveTo(x, t)
        p.cubicTo(x + mzRX * 0.7f, t, x + mzRX, mzY - mzRY * 0.6f, x + mzRX, mzY)
        p.cubicTo(x + mzRX, mzY + mzRY * 0.75f, x + mzRX * 0.55f, btm, x, btm)
        p.cubicTo(x - mzRX * 0.55f, btm, x - mzRX, mzY + mzRY * 0.75f, x - mzRX, mzY)
        p.cubicTo(x - mzRX, mzY - mzRY * 0.6f, x - mzRX * 0.7f, t, x, t)
        p.close()
        fill.color = col
        c.drawPath(p, fill)
        if (b.wrinkles) {
            line.color = Colors.alpha(edge(col), 0.45f)
            line.strokeWidth = 0.009f
            for (s in intArrayOf(-1, 1)) {
                val w = path()
                w.moveTo(x + s * mzRX * 0.3f, t + mzRY * 0.1f)
                w.quadTo(x + s * mzRX * 0.75f, mzY - mzRY * 0.3f, x + s * mzRX * 0.62f, mzY + mzRY * 0.2f)
                c.drawPath(w, line)
            }
        }
    }

    private fun dogNoseMouth(c: Canvas, b: Breed, pose: Pose, fx: Float, fy: Float, ink: Int, time: Float) {
        val x = fx * 0.8f
        val nw = 0.034f * (1f + 0.18f * b.flat) * (0.9f + 0.2f * b.muzzle)
        val nh = nw * 0.68f
        val ny = mzY - mzRY * (0.55f - 0.15f * b.flat)
        // the nose: a rounded triangle, a shine on top
        fill.color = b.nose
        val np = path()
        np.moveTo(x - nw, ny - nh * 0.55f)
        np.cubicTo(x - nw * 0.6f, ny - nh * 1.05f, x + nw * 0.6f, ny - nh * 1.05f, x + nw, ny - nh * 0.55f)
        np.cubicTo(x + nw * 1.05f, ny + nh * 0.1f, x + nw * 0.3f, ny + nh * 0.75f, x, ny + nh * 0.8f)
        np.cubicTo(x - nw * 0.3f, ny + nh * 0.75f, x - nw * 1.05f, ny + nh * 0.1f, x - nw, ny - nh * 0.55f)
        np.close()
        c.drawPath(np, fill)
        fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.55f)
        c.drawPath(oval(x - nw * 0.3f, ny - nh * 0.55f, nw * 0.32f, nh * 0.16f), fill)

        line.color = Colors.alpha(ink, 0.85f)
        line.strokeWidth = 0.011f
        val mt = ny + nh * 0.8f
        val mw = min(mzRX * 0.62f, 0.07f)
        val mb = mt + min(0.034f, mzRY * 0.55f)
        when (if (pose.talk > 0.04f) Mouth.OPEN else pose.mouth) {
            Mouth.OPEN, Mouth.BIG, Mouth.YAWN, Mouth.NOM -> {
                // mouth open, tongue out: the happiest face a dog can make (talking: as wide as the voice is loud)
                val big = if (pose.talk > 0.04f) 0.45f + 0.75f * pose.talk
                    else when (pose.mouth) { Mouth.YAWN -> 1.35f; Mouth.BIG -> 1.12f; Mouth.NOM -> 0.75f + 0.25f * abs(sin(time * 12f)); else -> 1f }
                val pant = if (pose.talk > 0.04f) 0f else sin(time * 9f) * 0.004f
                val mp = path()
                mp.moveTo(x - mw * big, mt + 0.006f)
                mp.quadTo(x, mt + 0.016f, x + mw * big, mt + 0.006f)
                mp.cubicTo(x + mw * big * 0.9f, mb + 0.03f * big, x - mw * big * 0.9f, mb + 0.03f * big, x - mw * big, mt + 0.006f)
                mp.close()
                fill.color = 0xFF6E2E3A.toInt()
                c.drawPath(mp, fill)
                // the tongue hangs out past the chin
                val tw = mw * 0.55f * big
                val ty = mb + 0.04f * big + pant
                val tg = path()
                tg.moveTo(x - tw, mt + 0.02f)
                tg.lineTo(x + tw, mt + 0.02f)
                tg.cubicTo(x + tw * 1.05f, ty - 0.01f, x + tw * 0.6f, ty + 0.012f, x, ty + 0.012f)
                tg.cubicTo(x - tw * 0.6f, ty + 0.012f, x - tw * 1.05f, ty - 0.01f, x - tw, mt + 0.02f)
                tg.close()
                fill.color = 0xFFF2849A.toInt()
                c.drawPath(tg, fill)
                line.strokeWidth = 0.007f
                line.color = Colors.alpha(0xFFB84F66.toInt(), 0.7f)
                c.drawLine(x, mt + 0.03f, x, ty - 0.006f, line)
                line.color = Colors.alpha(ink, 0.85f)
                line.strokeWidth = 0.011f
                c.drawLine(x, ny + nh * 0.6f, x, mt + 0.008f, line)
            }
            Mouth.FROWN, Mouth.FLAT, Mouth.WAVY -> {
                c.drawLine(x, ny + nh * 0.6f, x, mt + 0.012f, line)
                val p = path(); p.moveTo(x - mw * 0.8f, mt + 0.026f); p.quadTo(x, mt + 0.008f, x + mw * 0.8f, mt + 0.026f)
                c.drawPath(p, line)
            }
            Mouth.NONE -> {}
            else -> {
                // a little smile under the nose (and a blep of tongue if asked)
                c.drawLine(x, ny + nh * 0.6f, x, mt + 0.008f, line)
                if (pose.mouth == Mouth.TONGUE) {
                    fill.color = 0xFFF2849A.toInt()
                    c.drawPath(oval(x + 0.004f, mt + 0.028f, 0.016f, 0.02f), fill)
                }
                val p = path()
                p.moveTo(x - mw, mt - 0.004f)
                p.quadTo(x - mw * 0.5f, mt + 0.026f, x, mt + 0.008f)
                p.quadTo(x + mw * 0.5f, mt + 0.026f, x + mw, mt - 0.004f)
                c.drawPath(p, line)
            }
        }
    }

    // ---------------- capybaras: the calmest face in the world
    private fun capyNoseMouth(c: Canvas, b: Breed, pose: Pose, fx: Float, fy: Float, ink: Int, time: Float) {
        val x = fx * 0.6f
        val sy = hh * 0.6f
        // the big blunt snout: a slightly darker pad with two nostrils
        fill.color = Colors.mix(b.base, b.dark, 0.24f)
        c.drawPath(oval(x, sy + hh * 0.06f, hw * 0.66f, hh * 0.42f), fill)
        line.color = Colors.alpha(ink, 0.8f)
        line.strokeWidth = 0.012f
        for (s in intArrayOf(-1, 1)) {
            val p = path()
            p.moveTo(x + s * 0.03f, sy - 0.02f)
            p.quadTo(x + s * 0.042f, sy - 0.004f, x + s * 0.032f, sy + 0.008f)
            c.drawPath(p, line)
        }
        line.strokeWidth = 0.01f
        when (if (pose.talk > 0.04f) Mouth.OPEN else pose.mouth) {
            Mouth.OPEN, Mouth.BIG, Mouth.YAWN, Mouth.NOM -> {
                fill.color = 0xFF6E2E3A.toInt()
                val open = when { pose.talk > 0.04f -> 0.006f + 0.022f * pose.talk; pose.mouth == Mouth.NOM -> abs(sin(time * 10f)) * 0.01f; else -> 0.008f }
                c.drawPath(oval(x, sy + 0.05f, 0.026f, 0.016f + open), fill)
            }
            else -> {
                c.drawLine(x, sy + 0.012f, x, sy + 0.034f, line)
                val p = path(); p.moveTo(x - 0.036f, sy + 0.04f); p.quadTo(x, sy + 0.058f, x + 0.036f, sy + 0.04f)
                c.drawPath(p, line)
            }
        }
    }

    private fun wmouth(c: Canvas, fx: Float, mtop: Float) {
        c.drawLine(fx, mtop - 0.004f, fx, mtop + 0.008f, line)
        val p = path()
        p.moveTo(fx - 0.032f, mtop + 0.004f)
        p.quadTo(fx - 0.016f, mtop + 0.024f, fx, mtop + 0.008f)
        p.quadTo(fx + 0.016f, mtop + 0.024f, fx + 0.032f, mtop + 0.004f)
        c.drawPath(p, line)
    }

    private fun eye(c: Canvas, b: Breed, pose: Pose, x: Float, y: Float, r: Float, s: Float, lid: Float, ink: Int, time: Float) {
        line.color = ink
        when (pose.eyes) {
            Eyes.CLOSED -> {
                line.strokeWidth = 0.013f
                val p = path(); p.moveTo(x - r * 0.95f, y - r * 0.05f); p.quadTo(x, y + r * 0.6f, x + r * 0.95f, y - r * 0.05f)
                c.drawPath(p, line); return
            }
            Eyes.HAPPY -> {
                line.strokeWidth = 0.014f
                val p = path(); p.moveTo(x - r * 0.9f, y + r * 0.25f); p.quadTo(x, y - r * 0.75f, x + r * 0.9f, y + r * 0.25f)
                c.drawPath(p, line); return
            }
            Eyes.X -> {
                line.strokeWidth = 0.013f
                c.drawLine(x - r * 0.6f, y - r * 0.6f, x + r * 0.6f, y + r * 0.6f, line)
                c.drawLine(x - r * 0.6f, y + r * 0.6f, x + r * 0.6f, y - r * 0.6f, line); return
            }
            Eyes.DIZZY -> {
                line.strokeWidth = 0.01f
                val p = path()
                var a = time * 8f * s
                var rr = 0.004f
                p.moveTo(x, y)
                for (k in 0..18) { a += 0.6f; rr += r * 0.05f; p.lineTo(x + cos(a) * rr, y + sin(a) * rr) }
                c.drawPath(p, line); return
            }
            Eyes.WINK -> if (s > 0f) {
                line.strokeWidth = 0.014f
                val p = path(); p.moveTo(x - r * 0.9f, y + r * 0.25f); p.quadTo(x, y - r * 0.75f, x + r * 0.9f, y + r * 0.25f)
                c.drawPath(p, line); return
            }
            else -> {}
        }
        val wide = pose.eyes == Eyes.WIDE || pose.eyes == Eyes.SPARKLE || pose.eyes == Eyes.HEART || pose.eyes == Eyes.STAR
        val rx = r * (if (wide) 1.08f else 1f)
        val ry = r * (if (wide) 1.08f else 0.96f)
        var cover = lid
        if (pose.eyes == Eyes.TIRED) cover = max(cover, 0.45f)
        if (pose.eyes == Eyes.SAD) cover = max(cover, 0.18f)
        if (cover > 0.92f) {
            line.strokeWidth = 0.012f
            val p = path(); p.moveTo(x - rx, y + ry * 0.2f); p.quadTo(x, y + ry * 0.55f, x + rx, y + ry * 0.2f)
            c.drawPath(p, line); return
        }
        c.save()
        val top = y - ry + cover * 2f * ry
        c.clipRect(x - rx * 1.5f, top, x + rx * 1.5f, y + ry * 1.5f)
        c.rotate(-s * 7f, x, y)
        // eye white rim (just a sliver) and iris
        val eyeP = oval(x, y, rx, ry)
        fill.color = Colors.mix(b.iris, 0xFFFFFFFF.toInt(), 0.15f)
        c.drawPath(eyeP, fill)
        fill.color = Colors.darken(b.iris, 0.22f)
        c.drawPath(oval(x, y + ry * 0.12f, rx * 0.86f, ry * 0.8f), fill)
        fill.color = b.iris
        c.drawPath(oval(x, y + ry * 0.18f, rx * 0.72f, ry * 0.62f), fill)
        // pupil: big and round reads as happy/cute; a slit for grumpy; hearts and stars for joy
        val px = x + (pose.lookX * 0.012f).coerceIn(-0.012f, 0.012f)
        val py = y + (pose.lookY * 0.008f).coerceIn(-0.008f, 0.008f)
        fill.color = 0xFF17131B.toInt()
        when (pose.eyes) {
            Eyes.HEART -> {
                fill.color = 0xFFE8435F.toInt()
                val hp = path()
                val k = rx * 0.62f
                hp.moveTo(px, py + k * 0.8f)
                hp.cubicTo(px - k * 1.3f, py - k * 0.1f, px - k * 0.6f, py - k * 1.1f, px, py - k * 0.35f)
                hp.cubicTo(px + k * 0.6f, py - k * 1.1f, px + k * 1.3f, py - k * 0.1f, px, py + k * 0.8f)
                hp.close(); c.drawPath(hp, fill)
            }
            Eyes.ANGRY -> c.drawPath(oval(px, py, rx * 0.2f, ry * 0.78f), fill)
            Eyes.DOT -> c.drawPath(oval(px, py, rx * 0.3f, ry * 0.32f), fill)
            else -> {
                val big = if (wide) 0.72f else 0.6f
                c.drawPath(oval(px, py, rx * big * 0.86f, ry * big * 1.05f), fill)
            }
        }
        // shine
        fill.color = 0xFFFFFFFF.toInt()
        c.drawPath(oval(x - rx * 0.32f, y - ry * 0.34f, rx * 0.27f, ry * 0.27f), fill)
        fill.color = 0xDDFFFFFF.toInt()
        c.drawPath(oval(x + rx * 0.34f, y + ry * 0.36f, rx * 0.12f, ry * 0.12f), fill)
        if (pose.eyes == Eyes.SPARKLE || pose.eyes == Eyes.STAR) c.drawPath(oval(x + rx * 0.1f, y - ry * 0.5f, rx * 0.1f, ry * 0.1f), fill)
        c.restore()
        // the lid: a soft dark rim hugging the top of the eye (a straight lid when half closed)
        line.color = ink
        line.strokeWidth = 0.012f
        if (cover > 0.04f) {
            c.drawLine(x - rx * 0.98f, top, x + rx * 0.98f, top, line)
        } else {
            rect.set(x - rx * 1.01f, y - ry * 1.01f, x + rx * 1.01f, y + ry * 1.01f)
            c.save(); c.rotate(-s * 7f, x, y)
            c.drawArc(rect, 192f, 156f, false, line)
            c.restore()
        }
        if (pose.eyes == Eyes.SAD) {
            line.strokeWidth = 0.01f
            c.drawLine(x - s * rx * 0.9f, y - ry * 1.35f, x + s * rx * 0.6f, y - ry * 1.55f, line)
        }
        if (pose.eyes == Eyes.ANGRY) {
            line.strokeWidth = 0.012f
            c.drawLine(x - s * rx, y - ry * 1.5f, x + s * rx * 0.8f, y - ry * 1.05f, line)
        }
    }
}
