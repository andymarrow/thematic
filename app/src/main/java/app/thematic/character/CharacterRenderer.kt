package app.thematic.character

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Draws chibi characters procedurally. Coordinates are in character units with the
 * origin at the bottom-centre (between the feet) and y pointing down, so the body
 * spans roughly y = -h..0. One unit is `size` pixels on screen.
 */
class CharacterRenderer {

    private data class Geo(
        val w: Float, val h: Float, val kTop: Float, val kBot: Float, val sideY: Float,
        val eyeY: Float, val eyeX: Float, val eyeScale: Float = 1f,
    )

    // Chibi proportions: roughly as tall as wide (never a wide loaf), big low-set eyes,
    // the widest point low on the body so they sit heavy and cute.
    private fun geo(s: Species) = when (s) {
        Species.CAT -> Geo(0.90f, 0.84f, 0.64f, 0.86f, 0.44f, 0.54f, 0.175f, 1.06f)
        Species.BUNNY -> Geo(0.80f, 0.88f, 0.58f, 0.84f, 0.44f, 0.56f, 0.155f, 1.06f)
        Species.BEAR -> Geo(0.88f, 0.86f, 0.60f, 0.84f, 0.46f, 0.54f, 0.165f, 1.06f)
        Species.FROG -> Geo(0.94f, 0.80f, 0.62f, 0.88f, 0.42f, 0.10f, 0.23f, 1.05f)
        Species.GHOST -> Geo(0.80f, 0.98f, 0.58f, 0.80f, 0.50f, 0.46f, 0.15f, 1.04f)
        Species.BLOB -> Geo(0.90f, 0.78f, 0.60f, 0.90f, 0.38f, 0.56f, 0.165f, 1.06f)
        Species.DINO -> Geo(0.84f, 0.92f, 0.62f, 0.84f, 0.46f, 0.50f, 0.16f, 1.04f)
        Species.PENGUIN -> Geo(0.78f, 0.98f, 0.56f, 0.80f, 0.48f, 0.44f, 0.14f, 1.04f)
        Species.FOX -> Geo(0.88f, 0.84f, 0.64f, 0.86f, 0.44f, 0.54f, 0.17f, 1.06f)
        Species.AXOLOTL -> Geo(0.90f, 0.80f, 0.64f, 0.88f, 0.44f, 0.52f, 0.20f, 1.04f)
        Species.CHICK -> Geo(0.84f, 0.86f, 0.56f, 0.84f, 0.46f, 0.50f, 0.15f, 1.04f)
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val bmpPaint = Paint().apply { isFilterBitmap = false }
    private val m = Matrix()
    private val rect = RectF()

    // Path pool so we never allocate while animating.
    private val pool = ArrayList<Path>()
    private var poolIdx = 0
    private fun path(): Path {
        if (poolIdx >= pool.size) pool.add(Path())
        return pool[poolIdx++].also { it.reset() }
    }

    /** A silhouette piece: fill colour + whether it gets the ink outline. */
    private class Piece(var path: Path? = null, var color: Int = 0, var ink: Boolean = true)

    private val back = ArrayList<Piece>()
    private val front = ArrayList<Piece>()
    private val piecePool = ArrayList<Piece>()
    private var pieceIdx = 0
    private fun piece(p: Path, color: Int, ink: Boolean = true): Piece {
        if (pieceIdx >= piecePool.size) piecePool.add(Piece())
        return piecePool[pieceIdx++].also { it.path = p; it.color = color; it.ink = ink }
    }

    private var pixBmp: Bitmap? = null
    private var pixCanvas: Canvas? = null
    private val pixSrc = Rect()
    private val pixDst = RectF()

    /** How far above the feet the paws reach when the arms point straight up. */
    fun hangReach(look: Look, pose: Pose): Float {
        val g = geo(look.species)
        return g.h * 0.36f + 0.09f + max(pose.armLenL, pose.armLenR)
    }

    fun bodyHeight(species: Species) = geo(species).h
    fun bodyWidth(species: Species) = geo(species).w

    fun draw(c: Canvas, look: Look, pose: Pose, x: Float, y: Float, size: Float, time: Float) {
        if (pose.alpha <= 0.01f || size < 2f) return
        if (look.style == ArtStyle.PIXEL) drawPixel(c, look, pose, x, y, size, time)
        else drawVector(c, look, pose, x, y, size, time, pixel = false)
    }

    private fun drawPixel(c: Canvas, look: Look, pose: Pose, x: Float, y: Float, size: Float, time: Float) {
        val ppu = 30 // pixels per unit at native resolution
        val wPx = (ppu * 2.2f).toInt()
        val hPx = (ppu * 2.2f).toInt()
        var b = pixBmp
        if (b == null || b.width != wPx || b.height != hPx) {
            b = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
            pixBmp = b; pixCanvas = Canvas(b)
        }
        val pc = pixCanvas!!
        pc.drawColor(0, PorterDuff.Mode.CLEAR)
        val ox = wPx / 2f
        val oy = hPx * 0.78f
        // snap the pose so it moves in whole pixels
        drawVector(pc, look, pose, ox.toInt().toFloat(), oy.toInt().toFloat(), ppu.toFloat(), time, pixel = true)
        val scale = size / ppu
        pixSrc.set(0, 0, wPx, hPx)
        val left = x - ox * scale
        val top = y - oy * scale
        pixDst.set(left, top, left + wPx * scale, top + hPx * scale)
        bmpPaint.alpha = (pose.alpha * 255).toInt()
        c.drawBitmap(b, pixSrc, pixDst, bmpPaint)
    }

    private fun drawVector(
        c: Canvas, look: Look, pose: Pose, x: Float, y: Float, size: Float, time: Float, pixel: Boolean,
    ) {
        poolIdx = 0; pieceIdx = 0
        back.clear(); front.clear()
        val aa = !pixel
        fill.isAntiAlias = aa; line.isAntiAlias = aa
        val g = geo(look.species)
        val style = look.style
        val inked = true
        val soft = style == ArtStyle.SOFT && !pixel
        val ow = when {
            pixel -> 0.055f
            style == ArtStyle.STICKER -> 0.042f
            style == ArtStyle.LINE -> 0.026f
            else -> 0.022f
        }
        val ink = if (style == ArtStyle.LINE) 0xFF5B4636.toInt() else look.outline
        val bodyCol = look.body
        val hw = g.w / 2f
        val top = -g.h

        val save = c.save()
        c.translate(x, y)
        c.scale(size, size)
        if (pose.shiver > 0f) c.translate(sin(time * 70f) * 0.012f * pose.shiver, 0f)
        c.translate(0f, -pose.lift)
        c.rotate(pose.tilt, 0f, -pose.pivotY)
        val sq = pose.squash.coerceIn(-0.8f, 0.8f)
        // volume-preserving squash & stretch (wider means shorter, never just fatter)
        val sx = 1f + sq * 0.3f
        c.scale(sx * pose.facing, 1f / sx)
        val alphaLayer = pose.alpha < 0.99f
        if (alphaLayer) c.saveLayerAlpha(-2f, -2.5f, 2f, 1f, (pose.alpha * 255).toInt())

        // ---------- build silhouette ----------
        buildTail(look, g, pose, time)
        buildEars(look, g, pose, time)
        val body = path()
        if (look.species == Species.GHOST) ghostBody(body, g, time) else blob(body, 0f, 0f, g.w, g.h, g.kTop, g.kBot, g.sideY)
        if (pose.chub > 0.01f) {
            // overfed: a rounder belly (the face stays the same size, which reads as chubby cheeks)
            chubM.setScale(1f + 0.24f * pose.chub, 1f - 0.04f * pose.chub, 0f, 0f)
            body.transform(chubM)
        }
        back.add(piece(body, bodyCol))
        if (!pose.legsHidden) buildFeet(look, g, pose)
        buildArms(look, g, pose)
        buildHat(look, g, pose, time)

        // ---------- halo / shadow (sticker) ----------
        if (style == ArtStyle.STICKER && !pixel) {
            val border = 0.05f
            line.strokeWidth = ow + border * 2f
            c.save(); c.translate(0.025f, 0.04f)
            fill.color = 0x33000000; line.color = 0x33000000
            for (p in back) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            for (p in front) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            c.restore()
            fill.color = 0xFFFFFFFF.toInt(); line.color = 0xFFFFFFFF.toInt()
            for (p in back) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            for (p in front) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
        } else if (style == ArtStyle.SOFT && !pixel) {
            // soft contact shadow under the body
            fill.color = 0x22000000
            rect.set(-hw * 0.8f, -0.05f, hw * 0.8f, 0.05f)
            if (!pose.legsHidden) c.drawOval(rect, fill)
        }

        // ---------- back pieces + body ----------
        for (i in back.indices) {
            val p = back[i]
            fill.color = p.color
            c.drawPath(p.path!!, fill)
            if (soft && p.path === body) softShade(c, body, g, bodyCol)
            if (inked && p.ink) { line.color = if (soft) tonal(p.color) else ink; line.strokeWidth = ow; c.drawPath(p.path!!, line) }
            if (p.path === body) {
                drawMarkings(c, look, g, body, pose, ink, ow, inked)
                if (pose.dirt > 0.03f) drawDirt(c, body, g, pose)
                drawFace(c, look, g, pose, time, ink, ow, pixel)
            }
        }

        // ---------- prop (in front of body, behind paws) ----------
        if (pose.prop != Prop.NONE) {
            val holdY = -g.h * 0.24f
            val ps = when {
                pose.prop == Prop.SIGN -> if (pixel) 0.42f else 0.36f
                pixel -> 0.34f
                else -> 0.3f
            }
            PropPainter.draw(
                c, pose.prop, 0f, holdY, ps, pose.propTint, pose.propIcon, pose.propText, time,
                pose.facing, ink = if (soft) 0xFF5A4A66.toInt() else ink, ow = if (soft) 0.022f else ow * 0.8f, aa = aa,
                unitPx = size,
            )
        }

        for (p in front) {
            fill.color = p.color
            c.drawPath(p.path!!, fill)
            if (inked && p.ink) { line.color = if (soft) tonal(p.color) else ink; line.strokeWidth = ow; c.drawPath(p.path!!, line) }
        }
        drawHatDetails(c, look, g, pose, ink, ow, inked)

        if (pose.sweat > 0.05f) drawSweat(c, g, pose, time, ink, ow, inked)
        if (pose.dirt > 0.6f) drawStink(c, g, pose, time)

        if (alphaLayer) c.restore()
        c.restoreToCount(save)
    }

    private val chubM = android.graphics.Matrix()

    // smudge spots: x (fraction of width), y (fraction of height above the feet), radius
    private val smudges = arrayOf(
        floatArrayOf(-0.30f, 0.20f, 0.10f), floatArrayOf(0.27f, 0.13f, 0.08f), floatArrayOf(0.05f, 0.06f, 0.07f),
        floatArrayOf(-0.38f, 0.44f, 0.065f), floatArrayOf(0.37f, 0.40f, 0.06f), floatArrayOf(-0.10f, 0.30f, 0.05f),
    )

    /** Grubby: soft brown smudges on the body, more of them the dirtier they are. */
    private fun drawDirt(c: Canvas, body: Path, g: Geo, pose: Pose) {
        val d = pose.dirt
        c.save()
        c.clipPath(body)
        val n = (1 + d * 5.5f).toInt().coerceAtMost(smudges.size)
        for (i in 0 until n) {
            val s = smudges[i]
            val k = ((d * 6f - i) / 1.5f).coerceIn(0.35f, 1f)
            fill.color = Colors.alpha(0xFF7A5A40.toInt(), (0.22f + 0.28f * d) * k)
            val r = s[2] * (0.8f + 0.5f * d)
            val cx = s[0] * g.w * (1f + 0.24f * pose.chub); val cy = -s[1] * g.h
            rect.set(cx - r * 1.35f, cy - r, cx + r * 1.35f, cy + r)
            c.drawOval(rect, fill)
            // a little speck beside it
            c.drawCircle(cx + r * 1.6f, cy - r * 0.6f, r * 0.28f, fill)
        }
        c.restore()
    }

    /** Really grubby: wavy stink lines and a fly doing laps. */
    private fun drawStink(c: Canvas, g: Geo, pose: Pose, time: Float) {
        val k = ((pose.dirt - 0.6f) / 0.4f).coerceIn(0f, 1f)
        line.color = Colors.alpha(0xFF8FA36A.toInt(), 0.85f * k)
        line.strokeWidth = 0.022f
        line.strokeCap = Paint.Cap.ROUND
        for (i in -1..1) {
            val p = path()
            val x0 = i * g.w * 0.22f
            val y0 = -g.h - 0.04f - ((time * 0.25f + i * 0.33f) % 1f) * 0.12f
            p.moveTo(x0, y0)
            p.cubicTo(x0 + 0.05f, y0 - 0.05f, x0 - 0.05f, y0 - 0.1f, x0, y0 - 0.15f)
            c.drawPath(p, line)
        }
        // the fly
        val a = time * 5f
        val fx = cos(a) * g.w * 0.55f; val fy = -g.h * 0.85f + sin(a * 1.7f) * 0.08f
        fill.color = Colors.alpha(0xFF2B2235.toInt(), k)
        c.drawCircle(fx, fy, 0.022f, fill)
        fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.7f * k)
        rect.set(fx - 0.03f, fy - 0.04f + sin(time * 60f) * 0.006f, fx, fy - 0.012f); c.drawOval(rect, fill)
        rect.set(fx, fy - 0.04f - sin(time * 60f) * 0.006f, fx + 0.03f, fy - 0.012f); c.drawOval(rect, fill)
    }

    // ======================================================================
    // Geometry
    // ======================================================================

    private fun blob(p: Path, cx: Float, bottom: Float, w: Float, h: Float, kTop: Float, kBot: Float, sideY: Float) {
        val l = cx - w / 2f
        val r = cx + w / 2f
        val top = bottom - h
        val sy = bottom - h * sideY
        p.moveTo(cx, bottom)
        p.cubicTo(cx + (r - cx) * kBot, bottom, r, sy + (bottom - sy) * kBot, r, sy)
        p.cubicTo(r, sy + (top - sy) * kTop, cx + (r - cx) * kTop, top, cx, top)
        p.cubicTo(cx - (cx - l) * kTop, top, l, sy + (top - sy) * kTop, l, sy)
        p.cubicTo(l, sy + (bottom - sy) * kBot, cx - (cx - l) * kBot, bottom, cx, bottom)
        p.close()
    }

    private fun ghostBody(p: Path, g: Geo, time: Float) {
        val hw = g.w / 2f
        val top = -g.h
        val sy = -g.h * 0.5f
        val k = g.kTop
        val wave = sin(time * 4f) * 0.025f
        p.moveTo(hw, sy)
        p.cubicTo(hw, sy + (top - sy) * k, hw * k, top, 0f, top)
        p.cubicTo(-hw * k, top, -hw, sy + (top - sy) * k, -hw, sy)
        p.lineTo(-hw - 0.02f, -0.05f)
        // scalloped hem
        val n = 4
        val seg = (g.w + 0.04f) / n
        var sx = -hw - 0.02f
        for (i in 0 until n) {
            val dip = if (i % 2 == 0) 0.07f + wave else 0.07f - wave
            p.quadTo(sx + seg / 2f, dip + 0.02f, sx + seg, -0.04f)
            sx += seg
        }
        p.lineTo(hw, sy)
        p.close()
    }

    private fun buildTail(look: Look, g: Geo, pose: Pose, time: Float) {
        val sway = pose.tail
        val hw = g.w / 2f
        when (look.species) {
            Species.CAT -> {
                val src = path()
                src.moveTo(hw * 0.72f, -0.1f)
                src.cubicTo(hw + 0.16f, -0.08f, hw + 0.2f + sway * 0.05f, -0.36f, hw + 0.08f + sway * 0.12f, -0.5f + abs(sway) * 0.04f)
                val dst = path()
                line.strokeWidth = 0.095f
                @Suppress("DEPRECATION")
                line.getFillPath(src, dst)
                back.add(piece(dst, if (look.marking == Marking.TABBY) look.body else look.body))
            }
            Species.FOX -> {
                val t = path()
                rect.set(-0.13f, -0.3f, 0.13f, 0.02f)
                t.addOval(rect, Path.Direction.CW)
                m.setRotate(-38f + sway * 14f, 0f, 0f)
                m.postTranslate(hw + 0.02f, -0.12f)
                t.transform(m)
                back.add(piece(t, look.body))
                val tip = path()
                rect.set(-0.08f, -0.31f, 0.08f, -0.16f)
                tip.addOval(rect, Path.Direction.CW)
                tip.transform(m)
                back.add(piece(tip, 0xFFFFFBF5.toInt()))
            }
            Species.BUNNY -> {
                val t = path(); t.addCircle(hw * 0.92f, -0.14f, 0.085f, Path.Direction.CW)
                back.add(piece(t, Colors.lighten(look.body, 0.5f)))
            }
            Species.BEAR -> {
                val t = path(); t.addCircle(hw * 0.95f, -0.16f, 0.06f, Path.Direction.CW)
                back.add(piece(t, look.body))
            }
            Species.DINO -> {
                val t = path()
                t.moveTo(hw * 0.6f, -0.04f)
                t.quadTo(hw + 0.14f, -0.02f, hw + 0.23f, -0.09f + sway * 0.05f)
                t.quadTo(hw + 0.09f, -0.22f, hw * 0.55f, -0.36f)
                t.close()
                back.add(piece(t, look.body))
            }
            Species.AXOLOTL -> {
                val t = path()
                rect.set(-0.15f, -0.065f, 0.15f, 0.065f)
                t.addOval(rect, Path.Direction.CW)
                m.setRotate(-24f + sway * 12f, 0f, 0f)
                m.postTranslate(hw + 0.02f, -0.15f)
                t.transform(m)
                back.add(piece(t, look.accent))
            }
            Species.PENGUIN -> {
                val t = path()
                t.moveTo(hw * 0.7f, -0.1f)
                t.lineTo(hw + 0.12f, -0.05f + sway * 0.02f)
                t.lineTo(hw * 0.8f, -0.26f)
                t.close()
                back.add(piece(t, look.body))
            }
            else -> {}
        }
    }

    private fun buildEars(look: Look, g: Geo, pose: Pose, time: Float) {
        val top = -g.h
        val hw = g.w / 2f
        val droop = pose.earDroop
        val wig = pose.earWiggle
        when (look.species) {
            Species.CAT, Species.FOX -> {
                val tall = if (look.species == Species.FOX) 0.27f else 0.19f
                val spread = if (look.species == Species.FOX) 0.05f else 0f
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    val outer = path()
                    val bo = s * (hw * 0.88f + spread)
                    val bi = s * hw * 0.2f
                    val by = top + 0.14f
                    val tx = s * (hw * 0.62f + spread * 0.6f)
                    val ty = top - tall
                    earTri(outer, bo, by, tx, ty, bi, by, 0.05f)
                    val inner = path()
                    earTri(inner, bo * 0.86f + bi * 0.14f, by, tx * 0.95f + bi * 0.05f, ty + 0.07f, bi * 0.7f + bo * 0.3f, by, 0.03f)
                    val rot = s * (droop * 38f + wig * 9f)
                    m.setRotate(rot, (bo + bi) / 2f, by)
                    outer.transform(m); inner.transform(m)
                    val earCol = if (look.marking == Marking.PANDA) look.mark else look.body
                    back.add(piece(outer, earCol))
                    back.add(piece(inner, look.accent, ink = false))
                }
            }
            Species.BUNNY -> {
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    val outer = path()
                    rect.set(-0.085f, -0.5f, 0.085f, 0f)
                    outer.addOval(rect, Path.Direction.CW)
                    val inner = path()
                    rect.set(-0.04f, -0.42f, 0.04f, -0.08f)
                    inner.addOval(rect, Path.Direction.CW)
                    val flop = droop * (if (side == 1) 95f else 70f)
                    m.setRotate(s * (10f + flop + wig * 10f), 0f, 0f)
                    m.postTranslate(s * hw * 0.38f, top + 0.08f)
                    outer.transform(m); inner.transform(m)
                    back.add(piece(outer, look.body))
                    back.add(piece(inner, look.accent, ink = false))
                }
            }
            Species.BEAR -> {
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    val cx = s * hw * 0.68f
                    val cy = top + 0.08f - wig * 0.01f
                    val o = path(); o.addCircle(cx, cy, 0.125f, Path.Direction.CW)
                    val i = path(); i.addCircle(cx, cy + 0.01f, 0.065f, Path.Direction.CW)
                    val earCol = if (look.marking == Marking.PANDA) look.mark else look.body
                    back.add(piece(o, earCol))
                    back.add(piece(i, if (look.marking == Marking.PANDA) Colors.lighten(look.mark, 0.25f) else look.accent, ink = false))
                }
            }
            Species.FROG -> {
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    val o = path(); o.addCircle(s * g.eyeX, top + 0.04f, 0.17f, Path.Direction.CW)
                    back.add(piece(o, look.body))
                }
            }
            Species.BLOB -> {
                val t = path()
                t.moveTo(-0.1f, top + 0.06f)
                t.quadTo(-0.02f, top - 0.08f, 0.06f + sin(time * 3f) * 0.02f, top - 0.14f)
                t.quadTo(0.06f, top - 0.02f, 0.12f, top + 0.06f)
                t.close()
                back.add(piece(t, look.body))
            }
            Species.DINO -> {
                val spikes = floatArrayOf(-0.06f, top - 0.0f, 0f, 0.14f, top + 0.03f, 22f, 0.3f, top + 0.12f, 48f)
                var i = 0
                while (i < spikes.size) {
                    val sx = spikes[i]; val sy = spikes[i + 1]; val a = spikes[i + 2]
                    val t = path()
                    t.moveTo(-0.07f, 0.04f); t.lineTo(0f, -0.13f); t.lineTo(0.07f, 0.04f); t.close()
                    m.setRotate(a); m.postTranslate(sx, sy)
                    t.transform(m)
                    back.add(piece(t, look.accent))
                    i += 3
                }
            }
            Species.AXOLOTL -> {
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    for ((k, ang) in floatArrayOf(-62f, -92f, -122f).withIndex()) {
                        val fr = path()
                        rect.set(-0.04f, -0.2f, 0.04f, 0f)
                        fr.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                        val wob = sin(time * 3f + k) * 4f
                        m.setRotate(s * (ang + 90f + wob + wig * 6f))
                        m.postTranslate(s * hw * 0.84f, top + 0.2f + k * 0.07f)
                        fr.transform(m)
                        back.add(piece(fr, look.accent))
                    }
                }
            }
            else -> {}
        }
    }

    /** Rounded triangle used for cat/fox ears. */
    private fun earTri(p: Path, ax: Float, ay: Float, tx: Float, ty: Float, bx: Float, by: Float, r: Float) {
        val d1x = tx - ax; val d1y = ty - ay
        val l1 = kotlin.math.sqrt(d1x * d1x + d1y * d1y)
        val d2x = tx - bx; val d2y = ty - by
        val l2 = kotlin.math.sqrt(d2x * d2x + d2y * d2y)
        p.moveTo(ax, ay)
        p.lineTo(tx - d1x / l1 * r * 2f, ty - d1y / l1 * r * 2f)
        p.quadTo(tx, ty, tx - d2x / l2 * r * 2f, ty - d2y / l2 * r * 2f)
        p.lineTo(bx, by)
        p.close()
    }

    private fun buildFeet(look: Look, g: Geo, pose: Pose) {
        if (look.species == Species.GHOST || look.species == Species.BLOB) return
        val hw = g.w / 2f
        val footCol = when {
            look.species == Species.PENGUIN || look.species == Species.CHICK -> 0xFFFFA94D.toInt()
            look.marking == Marking.PANDA || look.marking == Marking.SOCKS -> look.mark
            else -> look.body
        }
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val phase = if (side == -1) pose.walk else pose.walk + PI.toFloat()
            val lift = pose.walkAmt * 0.07f * max(0f, sin(phase))
            val fx = s * hw * 0.42f + pose.walkAmt * 0.03f * cos(phase)
            val f = path()
            rect.set(fx - 0.09f, -0.06f - lift, fx + 0.09f, 0.04f - lift)
            f.addOval(rect, Path.Direction.CW)
            front.add(piece(f, footCol))
        }
    }

    private fun shoulder(g: Geo, side: Float, out: FloatArray) {
        out[0] = side * g.w / 2f * 0.8f
        out[1] = -g.h * 0.36f
    }

    private val tmp = FloatArray(2)

    private fun buildArms(look: Look, g: Geo, pose: Pose) {
        if (look.species == Species.BLOB) return
        val pawCol = when {
            look.marking == Marking.PANDA || look.marking == Marking.SOCKS -> look.mark
            else -> look.body
        }
        val r = when (look.species) {
            Species.BEAR -> 0.068f
            Species.CHICK, Species.PENGUIN -> 0.058f
            Species.GHOST -> 0.06f
            else -> 0.062f
        }
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val ang = if (side == -1) pose.armL else pose.armR
            val extra = if (side == -1) pose.armLenL else pose.armLenR
            shoulder(g, s, tmp)
            val len = 0.09f + extra
            val rad = Math.toRadians(ang.toDouble()).toFloat()
            val px = tmp[0] + s * sin(rad) * len
            val py = tmp[1] + cos(rad) * len
            if (extra > 0.03f) {
                val arm = path()
                val dx = px - tmp[0]; val dy = py - tmp[1]
                val l = kotlin.math.sqrt(dx * dx + dy * dy)
                rect.set(-r * 0.78f, 0f, r * 0.78f, l)
                arm.addRoundRect(rect, r * 0.78f, r * 0.78f, Path.Direction.CW)
                val a = Math.toDegrees(kotlin.math.atan2(-dx.toDouble(), dy.toDouble())).toFloat()
                m.setRotate(a); m.postTranslate(tmp[0], tmp[1])
                arm.transform(m)
                front.add(piece(arm, look.body))
            }
            val paw = path()
            if (look.species == Species.PENGUIN) {
                rect.set(-0.05f, -0.03f, 0.05f, 0.15f)
                paw.addOval(rect, Path.Direction.CW)
                m.setRotate(-s * (ang * 0.8f) - s * 8f); m.postTranslate(px, py - 0.06f)
                paw.transform(m)
            } else {
                paw.addCircle(px, py, r, Path.Direction.CW)
            }
            front.add(piece(paw, if (look.species == Species.PENGUIN) look.body else pawCol))
        }
    }

    private fun buildHat(look: Look, g: Geo, pose: Pose, time: Float) {
        val hat = pose.hat ?: look.hat
        val top = -g.h
        val hw = g.w / 2f
        when (hat) {
            Hat.NIGHTCAP -> {
                val p = path()
                p.moveTo(-hw * 0.62f, top + 0.12f)
                p.quadTo(-0.05f, top - 0.32f, hw * 0.95f + sin(time * 2f) * 0.03f, top - 0.12f)
                p.quadTo(hw * 0.3f, top - 0.02f, hw * 0.62f, top + 0.12f)
                p.quadTo(0f, top + 0.02f, -hw * 0.62f, top + 0.12f)
                p.close()
                front.add(piece(p, look.hatColor))
                val pom = path(); pom.addCircle(hw * 0.95f + sin(time * 2f) * 0.03f, top - 0.12f, 0.06f, Path.Direction.CW)
                front.add(piece(pom, 0xFFFFFFFF.toInt()))
            }
            Hat.PARTY -> {
                val p = path()
                p.moveTo(-0.13f, top + 0.04f); p.lineTo(0.04f, top - 0.3f); p.lineTo(0.15f, top + 0.04f); p.close()
                front.add(piece(p, look.hatColor))
                val pom = path(); pom.addCircle(0.04f, top - 0.31f, 0.045f, Path.Direction.CW)
                front.add(piece(pom, 0xFFFFD84D.toInt()))
            }
            Hat.CROWN -> {
                val p = path()
                val y0 = top + 0.03f
                p.moveTo(-0.17f, y0); p.lineTo(-0.19f, y0 - 0.16f); p.lineTo(-0.09f, y0 - 0.08f)
                p.lineTo(0f, y0 - 0.2f); p.lineTo(0.09f, y0 - 0.08f); p.lineTo(0.19f, y0 - 0.16f)
                p.lineTo(0.17f, y0); p.close()
                front.add(piece(p, 0xFFFFC93C.toInt()))
            }
            Hat.BOW -> {
                val bx = -hw * 0.5f; val by = top + 0.08f
                val l = path(); l.moveTo(bx, by); l.lineTo(bx - 0.14f, by - 0.08f); l.lineTo(bx - 0.13f, by + 0.08f); l.close()
                val r = path(); r.moveTo(bx, by); r.lineTo(bx + 0.14f, by - 0.08f); r.lineTo(bx + 0.13f, by + 0.08f); r.close()
                val k = path(); k.addCircle(bx, by, 0.04f, Path.Direction.CW)
                front.add(piece(l, look.hatColor)); front.add(piece(r, look.hatColor)); front.add(piece(k, Colors.darken(look.hatColor, 0.15f)))
            }
            Hat.HEADPHONES -> {
                for (side in intArrayOf(-1, 1)) {
                    val cup = path()
                    rect.set(-0.065f, -0.1f, 0.065f, 0.1f)
                    cup.addRoundRect(rect, 0.06f, 0.06f, Path.Direction.CW)
                    m.setTranslate(side * (hw * 0.96f), -g.h * 0.56f)
                    cup.transform(m)
                    front.add(piece(cup, look.hatColor))
                }
            }
            Hat.LEAF -> {
                val p = path()
                p.moveTo(0f, top + 0.02f)
                p.quadTo(-0.16f, top - 0.12f, -0.02f, top - 0.2f)
                p.quadTo(0.12f, top - 0.08f, 0f, top + 0.02f)
                p.close()
                front.add(piece(p, 0xFF6CC86A.toInt()))
            }
            Hat.FLOWER -> {
                val cx = hw * 0.45f; val cy = top + 0.08f
                for (i in 0 until 5) {
                    val a = i * 72f * (PI.toFloat() / 180f)
                    val pt = path(); pt.addCircle(cx + cos(a) * 0.055f, cy + sin(a) * 0.055f, 0.045f, Path.Direction.CW)
                    front.add(piece(pt, look.hatColor))
                }
                val c = path(); c.addCircle(cx, cy, 0.035f, Path.Direction.CW)
                front.add(piece(c, 0xFFFFD84D.toInt()))
            }
            Hat.GOGGLES -> {
                for (side in intArrayOf(-1, 1)) {
                    val lens = path(); lens.addCircle(side * 0.13f, top + 0.12f, 0.075f, Path.Direction.CW)
                    front.add(piece(lens, 0xFF8FD3FF.toInt()))
                }
            }
            Hat.BEANIE -> {
                val p = path()
                rect.set(-hw * 0.78f, top - 0.12f, hw * 0.78f, top + 0.3f)
                p.addArc(rect, 180f, 180f)
                p.lineTo(-hw * 0.78f, top + 0.09f)
                p.close()
                front.add(piece(p, look.hatColor))
                val band = path()
                rect.set(-hw * 0.82f, top + 0.04f, hw * 0.82f, top + 0.13f)
                band.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                front.add(piece(band, Colors.darken(look.hatColor, 0.12f)))
                val pom = path(); pom.addCircle(0f, top - 0.13f, 0.055f, Path.Direction.CW)
                front.add(piece(pom, 0xFFFFFFFF.toInt()))
            }
            Hat.NONE -> {}
        }
    }

    private fun drawHatDetails(c: Canvas, look: Look, g: Geo, pose: Pose, ink: Int, ow: Float, inked: Boolean) {
        val hat = pose.hat ?: look.hat
        val top = -g.h
        val hw = g.w / 2f
        when (hat) {
            Hat.HEADPHONES -> {
                line.color = Colors.darken(look.hatColor, 0.35f)
                line.strokeWidth = 0.045f
                rect.set(-hw * 0.96f, top - 0.12f, hw * 0.96f, top + 0.5f)
                c.drawArc(rect, 200f, 140f, false, line)
            }
            Hat.GOGGLES -> {
                line.color = 0xFF6B4A3A.toInt(); line.strokeWidth = 0.035f
                c.drawLine(-hw * 0.95f, top + 0.14f, -0.2f, top + 0.12f, line)
                c.drawLine(0.2f, top + 0.12f, hw * 0.95f, top + 0.14f, line)
                fill.color = 0xAAFFFFFF.toInt()
                c.drawCircle(-0.15f, top + 0.1f, 0.022f, fill); c.drawCircle(0.11f, top + 0.1f, 0.022f, fill)
            }
            Hat.PARTY -> {
                line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 0.025f
                c.drawLine(-0.08f, top - 0.04f, 0.1f, top - 0.04f, line)
                c.drawLine(-0.02f, top - 0.16f, 0.07f, top - 0.16f, line)
            }
            else -> {}
        }
    }

    // ======================================================================
    // Body details
    // ======================================================================

    private fun tonal(col: Int): Int = Colors.alpha(Colors.darken(col, if (Colors.luminance(col) > 0.85f) 0.22f else 0.38f), 0.75f)

    private fun softShade(c: Canvas, body: Path, g: Geo, col: Int) {
        val s = c.save()
        c.clipPath(body)
        fill.color = Colors.alpha(Colors.darken(col, 0.22f), 0.35f)
        rect.set(-g.w, -g.h * 0.34f, g.w, g.h * 0.5f)
        c.drawOval(rect, fill)
        fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.35f)
        rect.set(-g.w * 0.34f, -g.h * 0.96f, -g.w * 0.08f, -g.h * 0.8f)
        c.drawOval(rect, fill)
        c.restoreToCount(s)
    }

    private fun drawMarkings(c: Canvas, look: Look, g: Geo, body: Path, pose: Pose, ink: Int, ow: Float, inked: Boolean) {
        val top = -g.h
        val hw = g.w / 2f
        val s = c.save()
        c.clipPath(body)
        val eyeY = top + g.h * g.eyeY
        when (look.species) {
            Species.PENGUIN -> {
                fill.color = 0xFFFFFFFF.toInt()
                rect.set(-hw * 0.72f, eyeY - 0.16f, hw * 0.72f, 0.1f)
                c.drawOval(rect, fill)
            }
            Species.FROG, Species.DINO, Species.CHICK, Species.AXOLOTL -> {
                fill.color = look.accent.takeIf { look.species != Species.AXOLOTL } ?: Colors.lighten(look.body, 0.35f)
                rect.set(-hw * 0.56f, -g.h * 0.44f, hw * 0.56f, 0.12f)
                if (look.species != Species.CHICK && look.species != Species.AXOLOTL) c.drawOval(rect, fill)
            }
            else -> {}
        }
        when (look.marking) {
            Marking.BELLY -> {
                fill.color = look.mark
                rect.set(-hw * 0.5f, -g.h * 0.42f, hw * 0.5f, 0.08f)
                c.drawOval(rect, fill)
            }
            Marking.MUZZLE -> {
                fill.color = look.mark
                rect.set(-0.17f, eyeY + 0.02f, 0.17f, eyeY + 0.2f)
                c.drawOval(rect, fill)
            }
            Marking.TUXEDO -> {
                fill.color = look.mark
                rect.set(-0.18f, eyeY + 0.02f, 0.18f, eyeY + 0.19f)
                c.drawOval(rect, fill)
                val bib = path()
                bib.moveTo(-0.16f, -g.h * 0.32f); bib.quadTo(0f, -g.h * 0.36f, 0.16f, -g.h * 0.32f)
                bib.lineTo(0f, 0.02f); bib.close()
                c.drawPath(bib, fill)
            }
            Marking.PANDA -> {
                fill.color = look.mark
                for (side in intArrayOf(-1, 1)) {
                    val sx = side * g.eyeX
                    c.save()
                    c.rotate(side * -24f, sx, eyeY)
                    rect.set(sx - 0.085f, eyeY - 0.07f, sx + 0.085f, eyeY + 0.08f)
                    c.drawOval(rect, fill)
                    c.restore()
                }
            }
            Marking.TABBY -> {
                line.color = look.mark; line.strokeWidth = 0.035f
                c.drawLine(0f, top + 0.02f, 0f, top + 0.11f, line)
                c.drawLine(-0.08f, top + 0.03f, -0.07f, top + 0.09f, line)
                c.drawLine(0.08f, top + 0.03f, 0.07f, top + 0.09f, line)
                c.drawLine(-hw, -g.h * 0.42f, -hw + 0.1f, -g.h * 0.4f, line)
                c.drawLine(-hw, -g.h * 0.3f, -hw + 0.09f, -g.h * 0.29f, line)
                c.drawLine(hw, -g.h * 0.42f, hw - 0.1f, -g.h * 0.4f, line)
                c.drawLine(hw, -g.h * 0.3f, hw - 0.09f, -g.h * 0.29f, line)
            }
            Marking.SPOTS -> {
                fill.color = look.mark
                c.drawCircle(-hw * 0.55f, -g.h * 0.75f, 0.07f, fill)
                c.drawCircle(hw * 0.6f, -g.h * 0.62f, 0.05f, fill)
                c.drawCircle(hw * 0.35f, -g.h * 0.18f, 0.06f, fill)
                c.drawCircle(-hw * 0.75f, -g.h * 0.28f, 0.045f, fill)
            }
            Marking.SOCKS, Marking.NONE -> {}
        }
        if (look.species == Species.BLOB) {
            fill.color = 0x88FFFFFF.toInt()
            rect.set(-hw * 0.62f, -g.h * 0.82f, -hw * 0.3f, -g.h * 0.62f)
            c.drawOval(rect, fill)
        }
        c.restoreToCount(s)
    }

    private fun drawFace(c: Canvas, look: Look, g: Geo, pose: Pose, time: Float, ink: Int, ow: Float, pixel: Boolean) {
        val top = -g.h
        val eyeY = top + g.h * g.eyeY + pose.lookY * 0.02f
        val ex = g.eyeX
        val lx = pose.lookX * 0.03f
        val es = g.eyeScale * (if (pixel) 1.35f else 1f)
        val faceInk = if (look.style == ArtStyle.LINE) 0xFF5B4636.toInt() else look.faceInk

        // frog: white sclera on bumps
        if (look.species == Species.FROG) {
            for (side in intArrayOf(-1, 1)) {
                fill.color = 0xFFFFFFFF.toInt()
                c.drawCircle(side * ex, top + 0.04f, 0.1f, fill)
            }
        }

        // cheeks
        val blush = pose.blush.coerceIn(0f, 1f)
        if (blush > 0.02f) {
            fill.color = Colors.alpha(look.cheek, 0.45f + 0.4f * blush)
            val cy = if (look.species == Species.FROG) top + g.h * 0.5f else eyeY + 0.07f
            val cx = if (look.species == Species.FROG) g.w * 0.31f else ex + 0.085f
            for (side in intArrayOf(-1, 1)) {
                rect.set(side * cx - 0.05f, cy - 0.028f, side * cx + 0.05f, cy + 0.028f)
                c.drawOval(rect, fill)
            }
        }

        val eyesKind = if (pose.blink > 0.85f && pose.eyes in setOf(Eyes.OPEN, Eyes.SPARKLE, Eyes.DOT, Eyes.WIDE, Eyes.SAD)) Eyes.CLOSED else pose.eyes
        for (side in intArrayOf(-1, 1)) {
            val cx = side * ex + lx
            val cy = if (look.species == Species.FROG) top + 0.05f + pose.lookY * 0.02f else eyeY
            val kind = if (eyesKind == Eyes.WINK) (if (side == 1) Eyes.HAPPY else Eyes.OPEN) else eyesKind
            drawEye(c, kind, cx, cy, es, look.eye, faceInk, pose.blink, time, side, pixel)
        }

        // mouth / beak
        val my = if (look.species == Species.FROG) top + g.h * 0.46f else eyeY + 0.085f
        val mx = pose.lookX * 0.02f
        if (look.species == Species.CHICK || look.species == Species.PENGUIN) {
            drawBeak(c, mx, my - 0.015f, pose.mouth, time, faceInk)
        } else {
            drawMouth(c, pose.mouth, mx, my, faceInk, time, wide = look.species == Species.FROG || look.species == Species.AXOLOTL)
        }

        // whiskers for line-art cats
        if ((look.species == Species.CAT) && look.style == ArtStyle.LINE) {
            line.color = faceInk; line.strokeWidth = 0.012f
            for (side in intArrayOf(-1, 1)) {
                val wx = side * (g.w / 2f - 0.02f)
                c.drawLine(wx, eyeY + 0.05f, wx + side * 0.09f, eyeY + 0.03f, line)
                c.drawLine(wx, eyeY + 0.09f, wx + side * 0.09f, eyeY + 0.1f, line)
            }
        }
        // chick tuft
        if (look.species == Species.CHICK) {
            line.color = Colors.darken(look.body, 0.25f); line.strokeWidth = 0.03f
            val p = path()
            p.moveTo(0f, top + 0.01f); p.quadTo(-0.02f, top - 0.1f, 0.06f, top - 0.12f)
            p.moveTo(0f, top + 0.01f); p.quadTo(-0.08f, top - 0.07f, -0.1f, top - 0.02f)
            c.drawPath(p, line)
        }
    }

    private fun drawEye(
        c: Canvas, kind: Eyes, cx: Float, cy: Float, es: Float, eyeCol: Int, ink: Int,
        blink: Float, time: Float, side: Int, pixel: Boolean,
    ) {
        val w = 0.054f * es
        val h = 0.07f * es
        line.color = ink
        line.strokeWidth = 0.022f * es
        when (kind) {
            Eyes.OPEN, Eyes.SPARKLE, Eyes.SAD -> {
                val hh = h * (1f - blink.coerceIn(0f, 0.85f))
                fill.color = eyeCol
                rect.set(cx - w, cy - hh, cx + w, cy + hh)
                c.drawOval(rect, fill)
                if (!pixel || es > 1f) {
                    fill.color = 0xFFFFFFFF.toInt()
                    c.drawCircle(cx + w * 0.3f, cy - hh * 0.38f, w * 0.42f, fill)
                    if (kind == Eyes.SPARKLE) c.drawCircle(cx - w * 0.35f, cy + hh * 0.4f, w * 0.22f, fill)
                }
                if (kind == Eyes.SAD) {
                    line.strokeWidth = 0.018f
                    c.drawLine(cx - side * w * 1.1f, cy - h * 1.55f, cx + side * w * 0.9f, cy - h * 1.95f, line)
                    fill.color = 0xFF7CC8FF.toInt()
                    val ty = cy + h + 0.02f + ((time * 0.6f) % 1f) * 0.06f
                    c.drawCircle(cx + side * w * 0.6f, ty, 0.022f, fill)
                }
            }
            Eyes.DOT -> {
                fill.color = eyeCol
                c.drawCircle(cx, cy, w * 0.62f * (1f - blink * 0.8f), fill)
            }
            Eyes.HAPPY -> {
                val p = path()
                p.moveTo(cx - w, cy + h * 0.25f); p.quadTo(cx, cy - h * 1.2f, cx + w, cy + h * 0.25f)
                c.drawPath(p, line)
            }
            Eyes.CLOSED -> {
                val p = path()
                p.moveTo(cx - w, cy - h * 0.1f); p.quadTo(cx, cy + h * 0.9f, cx + w, cy - h * 0.1f)
                c.drawPath(p, line)
            }
            Eyes.TIRED -> {
                fill.color = eyeCol
                rect.set(cx - w, cy - h * 0.2f, cx + w, cy + h)
                c.drawArc(rect, 0f, 180f, true, fill)
                c.drawLine(cx - w * 1.15f, cy + h * 0.25f, cx + w * 1.15f, cy + h * 0.25f, line)
            }
            Eyes.WIDE -> {
                fill.color = 0xFFFFFFFF.toInt()
                c.drawCircle(cx, cy, h * 1.05f, fill)
                line.strokeWidth = 0.016f
                c.drawCircle(cx, cy, h * 1.05f, line)
                fill.color = eyeCol
                c.drawCircle(cx, cy, h * 0.5f, fill)
                fill.color = 0xFFFFFFFF.toInt()
                c.drawCircle(cx + h * 0.18f, cy - h * 0.18f, h * 0.18f, fill)
            }
            Eyes.DIZZY -> {
                val p = path()
                val turns = 2.2f
                val n = 26
                for (i in 0..n) {
                    val t = i / n.toFloat()
                    val a = t * turns * 2f * PI.toFloat() + time * 8f * side
                    val r = t * h * 1.05f
                    val px = cx + cos(a) * r
                    val py = cy + sin(a) * r
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                line.strokeWidth = 0.014f
                c.drawPath(p, line)
            }
            Eyes.X -> {
                c.drawLine(cx - w, cy - w, cx + w, cy + w, line)
                c.drawLine(cx - w, cy + w, cx + w, cy - w, line)
            }
            Eyes.ANGRY -> {
                val p = path()
                p.moveTo(cx - side * w, cy - h * 0.6f); p.lineTo(cx + side * w, cy); p.lineTo(cx - side * w, cy + h * 0.6f)
                c.drawPath(p, line)
            }
            Eyes.HEART -> {
                val s = h * 1.1f * (1f + 0.12f * sin(time * 10f))
                val p = path()
                p.moveTo(cx, cy + s * 0.75f)
                p.cubicTo(cx - s * 1.3f, cy - s * 0.1f, cx - s * 0.55f, cy - s * 1.0f, cx, cy - s * 0.35f)
                p.cubicTo(cx + s * 0.55f, cy - s * 1.0f, cx + s * 1.3f, cy - s * 0.1f, cx, cy + s * 0.75f)
                p.close()
                fill.color = 0xFFFF4D6D.toInt()
                c.drawPath(p, fill)
                fill.color = 0xCCFFFFFF.toInt()
                c.drawCircle(cx - s * 0.35f, cy - s * 0.35f, s * 0.14f, fill)
            }
            Eyes.STAR -> {
                val s = h * 1.25f
                val p = path()
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) s else s * 0.45f
                    val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f + sin(time * 4f) * 0.15f
                    val px = cx + cos(a) * r; val py = cy + sin(a) * r
                    if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                fill.color = 0xFFFFC93C.toInt()
                c.drawPath(p, fill)
                line.strokeWidth = 0.012f
                c.drawPath(p, line)
            }
            Eyes.WINK -> {}
        }
    }

    private fun drawMouth(c: Canvas, mouth: Mouth, mx: Float, my: Float, ink: Int, time: Float, wide: Boolean) {
        line.color = ink
        line.strokeWidth = 0.018f
        val k = if (wide) 1.6f else 1f
        val real = if (mouth == Mouth.NOM) (if (sin(time * 14f) > 0f) Mouth.CAT else Mouth.OPEN) else mouth
        when (real) {
            Mouth.SMILE -> {
                val p = path(); p.moveTo(mx - 0.03f * k, my); p.quadTo(mx, my + 0.035f, mx + 0.03f * k, my); c.drawPath(p, line)
            }
            Mouth.CAT -> {
                val p = path()
                p.moveTo(mx - 0.05f * k, my - 0.004f)
                p.quadTo(mx - 0.025f * k, my + 0.035f, mx, my)
                p.quadTo(mx + 0.025f * k, my + 0.035f, mx + 0.05f * k, my - 0.004f)
                c.drawPath(p, line)
            }
            Mouth.OPEN -> {
                fill.color = 0xFF8C3B4A.toInt()
                rect.set(mx - 0.026f, my - 0.012f, mx + 0.026f, my + 0.04f)
                c.drawOval(rect, fill); line.strokeWidth = 0.012f; c.drawOval(rect, line)
            }
            Mouth.YAWN -> {
                fill.color = 0xFF8C3B4A.toInt()
                rect.set(mx - 0.035f, my - 0.02f, mx + 0.035f, my + 0.07f)
                c.drawOval(rect, fill); line.strokeWidth = 0.012f; c.drawOval(rect, line)
            }
            Mouth.BIG -> {
                val p = path()
                p.moveTo(mx - 0.055f * k, my - 0.008f)
                p.quadTo(mx, my + 0.11f, mx + 0.055f * k, my - 0.008f)
                p.close()
                fill.color = 0xFF8C3B4A.toInt()
                c.drawPath(p, fill)
                val s = c.save(); c.clipPath(p)
                fill.color = 0xFFFF8FA3.toInt()
                c.drawCircle(mx, my + 0.065f, 0.035f, fill)
                c.restoreToCount(s)
                line.strokeWidth = 0.014f
                c.drawPath(p, line)
            }
            Mouth.FLAT -> c.drawLine(mx - 0.028f, my + 0.01f, mx + 0.028f, my + 0.01f, line)
            Mouth.FROWN -> {
                val p = path(); p.moveTo(mx - 0.03f, my + 0.02f); p.quadTo(mx, my - 0.012f, mx + 0.03f, my + 0.02f); c.drawPath(p, line)
            }
            Mouth.WAVY -> {
                val p = path()
                p.moveTo(mx - 0.045f, my + 0.01f)
                p.quadTo(mx - 0.03f, my - 0.01f, mx - 0.015f, my + 0.01f)
                p.quadTo(mx, my + 0.03f, mx + 0.015f, my + 0.01f)
                p.quadTo(mx + 0.03f, my - 0.01f, mx + 0.045f, my + 0.01f)
                c.drawPath(p, line)
            }
            Mouth.TONGUE -> {
                fill.color = 0xFFFF8FA3.toInt()
                rect.set(mx - 0.02f, my + 0.0f, mx + 0.02f, my + 0.05f)
                c.drawRoundRect(rect, 0.02f, 0.02f, fill)
                val p = path()
                p.moveTo(mx - 0.045f, my - 0.004f); p.quadTo(mx - 0.022f, my + 0.03f, mx, my)
                p.quadTo(mx + 0.022f, my + 0.03f, mx + 0.045f, my - 0.004f)
                c.drawPath(p, line)
            }
            Mouth.NOM, Mouth.NONE -> {}
        }
    }

    private fun drawBeak(c: Canvas, mx: Float, my: Float, mouth: Mouth, time: Float, ink: Int) {
        val open = when (mouth) {
            Mouth.OPEN, Mouth.BIG, Mouth.YAWN -> 1f
            Mouth.NOM -> if (sin(time * 14f) > 0f) 1f else 0f
            else -> 0f
        }
        fill.color = 0xFFFFA94D.toInt()
        line.color = ink; line.strokeWidth = 0.014f
        val top = path()
        top.moveTo(mx - 0.05f, my); top.quadTo(mx, my - 0.04f, mx + 0.05f, my); top.lineTo(mx, my + 0.035f); top.close()
        c.drawPath(top, fill); c.drawPath(top, line)
        if (open > 0f) {
            val bot = path()
            bot.moveTo(mx - 0.035f, my + 0.035f); bot.lineTo(mx + 0.035f, my + 0.035f); bot.lineTo(mx, my + 0.075f); bot.close()
            fill.color = 0xFFFF8F3D.toInt()
            c.drawPath(bot, fill); c.drawPath(bot, line)
        }
    }

    private fun drawSweat(c: Canvas, g: Geo, pose: Pose, time: Float, ink: Int, ow: Float, inked: Boolean) {
        val x = g.w / 2f * 0.7f
        val y = -g.h * 0.85f + ((time * 0.5f) % 1f) * 0.08f
        val p = path()
        p.moveTo(x, y - 0.07f)
        p.quadTo(x + 0.055f, y + 0.0f, x, y + 0.03f)
        p.quadTo(x - 0.055f, y + 0.0f, x, y - 0.07f)
        p.close()
        fill.color = Colors.alpha(0xFF8FD3FF.toInt(), pose.sweat)
        c.drawPath(p, fill)
        if (inked) { line.color = Colors.alpha(ink, pose.sweat); line.strokeWidth = ow * 0.6f; c.drawPath(p, line) }
    }
}
