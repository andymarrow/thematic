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
    private val animal = AnimalRenderer().also { a -> a.hats = AnimalRenderer.HatPainter { c, cx, top, w, rot -> animalHat(c, cx, top, w, rot) } }
    private var hatLook: Look? = null
    private var hatPose: Pose? = null
    private var hatTime = 0f
    private var hatPixel = false

    /** The wardrobe's hats, sized onto an animal's head (the hat art is drawn for the round chibi head). */
    private fun animalHat(c: Canvas, cx: Float, top: Float, width: Float, rot: Float) {
        val look = hatLook ?: return
        val pose = hatPose ?: return
        val hat = pose.hat ?: look.hat
        if (hat == Hat.NONE) return
        if (hat == Hat.EARMUFFS && look.breed != null) { animalMuffs(c, look, cx, top, width, rot); return }
        val g = geo(Species.CAT)
        poolIdx = 0; pieceIdx = 0
        back.clear(); front.clear()
        c.save()
        c.translate(cx, top)
        c.rotate(rot)
        val k = width / (g.w * 0.8f)
        c.scale(k, k)
        c.translate(0f, g.h)
        buildHat(look, g, pose, hatTime)
        val style = look.style
        val ow = when { hatPixel -> 0.055f; style == ArtStyle.STICKER -> 0.03f; style == ArtStyle.LINE -> 0.024f; else -> 0.02f }
        val ink = if (style == ArtStyle.LINE) 0xFF5B4636.toInt() else look.outline
        val soft = style == ArtStyle.SOFT && !hatPixel
        if (style == ArtStyle.STICKER && !hatPixel) {
            line.strokeWidth = ow + 0.07f
            fill.color = 0xFFFFFFFF.toInt(); line.color = 0xFFFFFFFF.toInt()
            for (p in back) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            for (p in front) { c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
        }
        for (list in arrayOf(back, front)) for (p in list) {
            fill.color = p.color
            c.drawPath(p.path!!, fill)
            if (p.ink) { line.color = if (soft) tonal(p.color) else ink; line.strokeWidth = ow; c.drawPath(p.path!!, line) }
        }
        drawHatDetails(c, look, g, pose, ink, ow, true)
        c.restore()
    }

    /** Earmuffs on a real animal: over the base of standing ears, or over the floppy ones at the sides. */
    private fun animalMuffs(c: Canvas, look: Look, cx: Float, top: Float, w: Float, rot: Float) {
        val ears = look.breed?.ears
        val hang = ears == Ears.DROP || ears == Ears.FLOP || ears == Ears.FLUFFY || ears == Ears.LOP || ears == Ears.FOLD
        val ex = if (hang) w * 0.5f else w * 0.35f
        val ey = if (hang) w * 0.34f else w * 0.08f
        val rad = w * 0.125f
        val sticker = look.style == ArtStyle.STICKER && !hatPixel
        val ink = if (look.style == ArtStyle.LINE) 0xFF5B4636.toInt() else look.outline
        val ow = w * if (hatPixel) 0.06f else 0.03f
        c.save()
        c.translate(cx, top)
        c.rotate(rot)
        val band = Path().apply { moveTo(-ex, ey); quadTo(0f, -w * if (hang) 0.32f else 0.2f, ex, ey) }
        val oldCap = line.strokeCap
        line.strokeCap = Paint.Cap.ROUND
        if (sticker) {
            line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = w * 0.05f + w * 0.09f
            c.drawPath(band, line)
            fill.color = 0xFFFFFFFF.toInt()
            for (s in intArrayOf(-1, 1)) c.drawCircle(s * ex, ey, rad + w * 0.05f, fill)
        }
        line.color = Colors.darken(look.hatColor, 0.3f); line.strokeWidth = w * 0.05f
        c.drawPath(band, line)
        for (s in intArrayOf(-1, 1)) {
            fill.color = look.hatColor; c.drawCircle(s * ex, ey, rad, fill)
            fill.color = Colors.mix(look.hatColor, 0xFFFFFFFF.toInt(), 0.45f); c.drawCircle(s * ex - rad * 0.28f, ey - rad * 0.3f, rad * 0.32f, fill)
            if (look.style != ArtStyle.SOFT || hatPixel) { line.color = ink; line.strokeWidth = ow; c.drawCircle(s * ex, ey, rad, line) }
        }
        line.strokeCap = oldCap
        c.restore()
    }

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
        // a tiny human: one round head-body, face low, hair on top
        Species.PERSON -> Geo(0.84f, 0.92f, 0.62f, 0.86f, 0.46f, 0.55f, 0.16f, 1.04f)
        // front-on bubble car: headlights for eyes, the bumper smiles
        Species.CAR -> Geo(1.0f, 0.78f, 0.6f, 0.9f, 0.4f, 0.59f, 0.24f, 0.98f)
        // a cottage: the face lives in the upper wall, under the roof
        Species.HOUSE -> Geo(0.8f, 0.98f, 0.6f, 0.9f, 0.4f, 0.61f, 0.15f, 1.0f)
        // a café cup: the face is on the sleeve
        Species.CUP -> Geo(0.8f, 0.94f, 0.6f, 0.9f, 0.4f, 0.53f, 0.14f, 1.0f)
        // a toy block: the cube is head and body, raised on short noodle legs
        Species.BLOCK -> Geo(0.86f, 0.96f, 0.6f, 0.9f, 0.4f, 0.43f, 0.17f, 1.02f)
        // real animals: only the overall size matters here (AnimalRenderer draws them)
        Species.DOG, Species.OTTER -> Geo(0.8f, 0.86f, 0.6f, 0.86f, 0.44f, 0.54f, 0.17f, 1.04f)
        Species.CAPYBARA -> Geo(0.86f, 0.8f, 0.6f, 0.86f, 0.44f, 0.54f, 0.17f, 1.04f)
        Species.RED_PANDA -> Geo(0.8f, 0.86f, 0.6f, 0.86f, 0.44f, 0.54f, 0.17f, 1.04f)
        Species.HAMSTER -> Geo(0.76f, 0.74f, 0.6f, 0.86f, 0.44f, 0.54f, 0.17f, 1.04f)
    }

    /** Skip the sticker outline's hidden insides (see drawVector); off only to compare pictures in a test. */
    var solid = true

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

    // Path.op (boolean shape maths) is the priciest thing in a frame and its inputs barely ever
    // change, so keep the results: hair caps, helmets and car bodies are built once per shape.
    private val opCache = HashMap<Long, Path>()
    private fun opKey(vararg f: Float, tag: Int): Long {
        var h = 1125899906842597L + tag
        for (v in f) h = 31 * h + v.toRawBits()
        return h
    }
    private inline fun cachedOp(key: Long, out: Path, build: (Path) -> Unit) {
        val hit = opCache[key]
        if (hit != null) { out.set(hit); return }
        build(out)
        if (opCache.size > 96) opCache.clear()
        opCache[key] = Path(out)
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

    // One pixel sheet per character. The screen draws a picture of a bitmap later than the code asks
    // for it, so a single shared sheet (redrawn for each friend) showed the last friend four times.
    private class PixSheet(val bmp: Bitmap, val canvas: Canvas)
    private val pixSheets = java.util.IdentityHashMap<Pose, PixSheet>()
    private val pixSrc = Rect()
    private val pixDst = RectF()

    /** How far above the feet the paws reach when the arms point straight up. */
    fun hangReach(look: Look, pose: Pose): Float {
        val g = geo(look.species)
        return g.h * 0.36f + 0.09f + max(pose.armLenL, pose.armLenR)
    }

    /**
     * Hanging: the grip sits this far above the feet. Both paws hold the same bar a little above the
     * head, arms stretched long like a chibi doing a dead hang (body pear-shaped underneath).
     */
    fun hangLength(look: Look): Float = if (look.breed != null) 1.06f else geo(look.species).h + 0.2f

    /** Where the shoulders are (units above the feet), for reach checks. */
    fun shoulderHeight(look: Look): Float = if (look.breed != null) 0.33f else geo(look.species).h * 0.36f

    /**
     * Screen point -> the body's own unit coordinates (the exact inverse of the draw transform), so the
     * engine can pin a paw to a real place on screen (a bar, a wall, a camera ring) whatever the body does.
     */
    fun toLocal(pose: Pose, x: Float, y: Float, size: Float, px: Float, py: Float, out: FloatArray) {
        val u = (px - x) / size
        val v = (py - y) / size + pose.lift + pose.pivotY
        val t = Math.toRadians(pose.tilt.toDouble())
        val c = kotlin.math.cos(t).toFloat(); val s = kotlin.math.sin(t).toFloat()
        val ru = u * c + v * s
        val rv = -u * s + v * c - pose.pivotY
        val sq = pose.squash.coerceIn(-0.8f, 0.8f)
        val sx = 1f + sq * 0.3f
        out[0] = ru / (sx * pose.facing)
        out[1] = rv * sx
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
        var sheet = pixSheets[pose]
        if (sheet == null || sheet.bmp.width != wPx || sheet.bmp.height != hPx) {
            if (pixSheets.size >= 24) pixSheets.clear()
            val nb = Bitmap.createBitmap(wPx, hPx, Bitmap.Config.ARGB_8888)
            sheet = PixSheet(nb, Canvas(nb))
            pixSheets[pose] = sheet
        }
        val b = sheet.bmp
        val pc = sheet.canvas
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
        look.breed?.let {
            hatLook = look; hatPose = pose; hatTime = time; hatPixel = pixel
            animal.draw(c, look, it, pose, x, y, size, time, pixel)
            hatLook = null; hatPose = null
            return
        }
        poolIdx = 0; pieceIdx = 0
        back.clear(); front.clear()
        val aa = !pixel
        fill.isAntiAlias = aa; line.isAntiAlias = aa
        val g = geo(look.species)
        blockBottom = if (pose.legsHidden) -0.01f else -0.17f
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
        buildBackWear(look, g, pose, time)
        val body = path()
        when (look.species) {
            Species.GHOST -> ghostBody(body, g, time)
            Species.CAR -> carBody(body)
            Species.HOUSE -> houseBody(body)
            Species.CUP -> cupBody(body)
            Species.BLOCK -> blockBody(body, g)
            else -> blob(body, 0f, 0f, g.w, g.h, g.kTop, g.kBot, g.sideY)
        }
        if (pose.chub > 0.01f) {
            // overfed: a rounder belly (the face stays the same size, which reads as chubby cheeks)
            chubM.setScale(1f + 0.24f * pose.chub, 1f - 0.04f * pose.chub, 0f, 0f)
            body.transform(chubM)
        }
        bodyIdx = back.size
        back.add(piece(body, bodyCol))
        buildFrontWear(look, g, pose, time)
        if (!pose.legsHidden) buildFeet(look, g, pose)
        buildArms(look, g, pose)
        buildHat(look, g, pose, time)

        // ---------- halo / shadow (sticker) ----------
        if (style == ArtStyle.STICKER && !pixel) {
            val border = 0.05f
            line.strokeWidth = ow + border * 2f
            // a solid piece is painted over its own inside later, and the outline is wider than the shadow's
            // offset: only see-through pieces need their inside filled here (a third of the drawing time saved)
            c.save(); c.translate(0.025f, 0.04f)
            fill.color = 0x33000000; line.color = 0x33000000
            for (p in back) { if (!solid || p.color ushr 24 != 0xFF) c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            for (p in front) { if (!solid || p.color ushr 24 != 0xFF) c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            c.restore()
            fill.color = 0xFFFFFFFF.toInt(); line.color = 0xFFFFFFFF.toInt()
            for (p in back) { if (!solid || p.color ushr 24 != 0xFF) c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
            for (p in front) { if (!solid || p.color ushr 24 != 0xFF) c.drawPath(p.path!!, fill); c.drawPath(p.path!!, line) }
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
                if (look.wear.isNotEmpty()) drawSheet(c, look, g, time, ink, ow, inked)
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
        drawWearDetails(c, look, g, pose, time, ink)

        if (pose.sweat > 0.05f) drawSweat(c, g, pose, time, ink, ow, inked)
        if (pose.dirt > 0.6f) drawStink(c, g, pose, time)

        if (alphaLayer) c.restore()
        c.restoreToCount(save)
    }

    private val chubM = android.graphics.Matrix()

    /** Clothes whose sleeves colour the arms of the little people. */
    private val SLEEVED = setOf(Wear.KIT, Wear.SUIT, Wear.MEDALS, Wear.KEMIS, Wear.YUKATA, Wear.HANBOK, Wear.AGBADA, Wear.LEHENGA, Wear.SWEATER,
        Wear.HOODIE, Wear.PUFFER, Wear.RAINCOAT)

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
        if (look.species == Species.CAR) { buildWheels(look, g, pose); return }
        val footCol = when {
            look.species == Species.PENGUIN || look.species == Species.CHICK -> 0xFFFFA94D.toInt()
            look.species == Species.PERSON -> Colors.darken(look.mark, 0.05f)
            look.species == Species.HOUSE || look.species == Species.CUP -> Colors.darken(look.body, 0.3f)
            look.marking == Marking.PANDA || look.marking == Marking.SOCKS -> look.mark
            else -> look.body
        }
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val phase = if (side == -1) pose.walk else pose.walk + PI.toFloat()
            val lift = pose.walkAmt * 0.07f * max(0f, sin(phase))
            if (look.species == Species.BLOCK) {
                // noodle legs from under the cube down to the feet, tucked behind the body
                val fx = s * hw * 0.42f + pose.walkAmt * 0.03f * cos(phase) + if (pose.dangle > 0.01f) pose.legSwing else 0f
                val leg = path()
                rect.set(fx - 0.045f, blockBottom - 0.06f, fx + 0.045f, -0.02f - lift + 0.05f * pose.dangle)
                leg.addRoundRect(rect, 0.045f, 0.045f, Path.Direction.CW)
                back.add(bodyIdx++, piece(leg, Colors.darken(look.body, 0.18f)))
            }
            val f = path()
            if (pose.dangle > 0.01f) {
                // hanging loose: toes point down, feet drift a little behind the swing and kick softly
                val d = pose.dangle
                val fx = s * hw * (0.42f - 0.1f * d) + pose.legSwing * (1f + 0.3f * s) + pose.walkAmt * 0.025f * cos(phase)
                val drop = 0.05f * d + pose.walkAmt * 0.04f * sin(phase)
                rect.set(fx - 0.08f, -0.06f + drop, fx + 0.08f, 0.06f + drop)
            } else {
                val fx = s * hw * 0.42f + pose.walkAmt * 0.03f * cos(phase)
                rect.set(fx - 0.09f, -0.06f - lift, fx + 0.09f, 0.04f - lift)
            }
            val shoe = look.worn(Wear.SNEAKERS) ?: look.worn(Wear.BOOTS)
            if (shoe != null && look.species != Species.HOUSE && look.species != Species.CUP) {
                // a little shoe: the foot in the shoe's colour, a pale sole, boots a cuff up the ankle
                if (shoe.wear == Wear.BOOTS) {
                    val cuff = path(); val r2 = RectF(rect.left + 0.02f, rect.top - 0.07f, rect.right - 0.02f, rect.centerY())
                    cuff.addRoundRect(r2, 0.04f, 0.04f, Path.Direction.CW)
                    front.add(piece(cuff, shoe.color))
                    val band = path(); band.addRect(RectF(r2.left, r2.top, r2.right, r2.top + 0.03f), Path.Direction.CW)
                    front.add(piece(band, shoe.color2, ink = false))
                }
                f.addOval(rect, Path.Direction.CW)
                front.add(piece(f, shoe.color))
                val sole = path(); sole.addRoundRect(RectF(rect.left + 0.005f, rect.bottom - 0.035f, rect.right - 0.005f, rect.bottom + 0.004f), 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(sole, shoe.color2, ink = false))
                continue
            }
            f.addOval(rect, Path.Direction.CW)
            front.add(piece(f, footCol))
        }
    }

    /** Cars roll on two chunky tyres instead of feet. */
    private fun buildWheels(look: Look, g: Geo, pose: Pose) {
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val drop = if (pose.dangle > 0.01f) 0.04f * pose.dangle else 0f
            val bob = pose.walkAmt * 0.012f * sin(pose.walk * 2f + side)
            val t = path()
            rect.set(s * 0.34f - 0.1f, -0.19f + drop + bob, s * 0.34f + 0.1f, 0.0f + drop + bob)
            t.addRoundRect(rect, 0.07f, 0.07f, Path.Direction.CW)
            front.add(piece(t, 0xFF3B3340.toInt()))
            val hub = path()
            rect.set(s * 0.34f - 0.045f, -0.13f + drop + bob, s * 0.34f + 0.045f, -0.06f + drop + bob)
            hub.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
            front.add(piece(hub, 0xFFD8DEE6.toInt(), ink = false))
        }
        @Suppress("UNUSED_VARIABLE") val unused = look to g
    }

    private fun shoulder(g: Geo, side: Float, out: FloatArray) {
        out[0] = side * g.w / 2f * 0.8f
        out[1] = -g.h * 0.36f
    }

    private val tmp = FloatArray(2)
    private var bodyIdx = 0

    private fun buildArms(look: Look, g: Geo, pose: Pose) {
        if (look.species == Species.BLOB) return
        val pawCol = when {
            look.marking == Marking.PANDA || look.marking == Marking.SOCKS -> look.mark
            else -> look.body
        }
        val dressed = look.species == Species.PERSON || look.species == Species.BLOCK
        val armCol = when {
            !dressed -> look.body
            look.wears(Wear.TANK) -> look.body
            else -> look.wear.firstOrNull { it.wear in SLEEVED }?.color ?: if (look.species == Species.PERSON) look.accent else look.body
        }
        val gloves = look.worn(Wear.GLOVES)
        val r0 = when (look.species) {
            Species.CAR, Species.HOUSE, Species.CUP -> 0.05f
            Species.BEAR -> 0.068f
            Species.CHICK, Species.PENGUIN -> 0.058f
            Species.GHOST -> 0.06f
            else -> 0.062f
        }
        for (side in intArrayOf(-1, 1)) {
            val s = side.toFloat()
            val ang = if (side == -1) pose.armL else pose.armR
            val extra = if (side == -1) pose.armLenL else pose.armLenR
            val grip = if (side == -1) pose.gripL else pose.gripR
            shoulder(g, s, tmp)
            var px: Float; var py: Float
            if (grip) {
                // the paw is pinned to something on screen: a stretchy noodle arm reaches it
                px = if (side == -1) pose.gLX else pose.gRX
                py = if (side == -1) pose.gLY else pose.gRY
            } else {
                val len = 0.09f + extra
                val rad = Math.toRadians(ang.toDouble()).toFloat()
                px = tmp[0] + s * sin(rad) * len
                py = tmp[1] + cos(rad) * len
            }
            val dx = px - tmp[0]; val dy = py - tmp[1]
            val l = kotlin.math.sqrt(dx * dx + dy * dy)
            // reaching up past the head or across the body: the arm goes behind, the paw shows
            val behind = grip && side != pose.gripFront && (py < -g.h * 0.62f || px * s < -0.05f)
            val into = front
            if ((grip && l > 0.06f) || (!grip && extra > 0.03f)) {
                val arm = path()
                // a touch thinner when stretched long, so it reads as stretch, not a fat tube
                val aw = r0 * (if (l > 0.35f) 0.68f else 0.78f)
                rect.set(-aw, 0f, aw, l)
                arm.addRoundRect(rect, aw, aw, Path.Direction.CW)
                val a = Math.toDegrees(kotlin.math.atan2(-dx.toDouble(), dy.toDouble())).toFloat()
                m.setRotate(a); m.postTranslate(tmp[0], tmp[1])
                arm.transform(m)
                if (behind) back.add(bodyIdx++, piece(arm, armCol)) else into.add(piece(arm, armCol))
            }
            val paw = path()
            if (look.species == Species.PENGUIN) {
                rect.set(-0.05f, -0.03f, 0.05f, 0.15f)
                paw.addOval(rect, Path.Direction.CW)
                m.setRotate(-s * (ang * 0.8f) - s * 8f); m.postTranslate(px, py - 0.06f)
                paw.transform(m)
            } else {
                paw.addCircle(px, py, r0, Path.Direction.CW)
            }
            if (gloves != null) { paw.reset(); paw.addCircle(px, py, r0 * 1.5f, Path.Direction.CW) }
            val pc = piece(paw, when {
                gloves != null -> gloves.color
                look.species == Species.PENGUIN -> look.body
                else -> pawCol
            })
            // a paw holding on above the head stays visible (it's in front of the ears, behind nothing)
            if (behind && py > -g.h * 0.9f) back.add(bodyIdx++, pc) else into.add(pc)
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
            else -> buildNewHat(hat, look, g, pose, time)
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
            Hat.GELE -> {
                line.color = Colors.darken(look.hatColor, 0.22f); line.strokeWidth = 0.016f
                for (k in -3..3) {
                    val x = k * hw * 0.26f
                    val p = path(); p.moveTo(x * 0.5f, top + 0.06f); p.quadTo(x * 1.05f, top - 0.14f, x * 1.18f, top - 0.33f + abs(k) * 0.03f)
                    c.drawPath(p, line)
                }
            }
            Hat.KUFI -> {
                fill.color = Colors.lighten(look.hatColor, 0.45f)
                for (k in -2..2) c.drawCircle(k * hw * 0.24f, top - 0.005f, 0.018f, fill)
                line.color = Colors.lighten(look.hatColor, 0.45f); line.strokeWidth = 0.012f
                c.drawLine(-hw * 0.6f, top + 0.05f, hw * 0.6f, top + 0.05f, line)
            }
            Hat.HEADBAND -> {
                line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 0.012f
                val y = top + (if (look.species == Species.BLOCK) 0.17f else 0.142f)
                c.drawLine(-hw * 0.6f, y, hw * 0.6f, y, line)
            }
            Hat.SPACE -> {
                // the visor glint
                line.color = 0xCCFFFFFF.toInt(); line.strokeWidth = 0.022f
                val eyeY = top + g.h * g.eyeY
                rect.set(-hw * 0.7f, eyeY - 0.2f, hw * 0.7f, eyeY + 0.26f)
                c.drawArc(rect, 200f, 50f, false, line)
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
        drawSpeciesDetails(c, look, g, ink, ow)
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
        if (look.species != Species.CAR && look.species != Species.HOUSE && look.species != Species.CUP) when (look.marking) {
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
        if (look.wear.isNotEmpty()) drawBodyWear(c, look, g, pose, ink, ow)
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
            drawBeak(c, mx, my - 0.015f, pose.mouth, time, faceInk, pose.talk)
        } else {
            drawMouth(c, pose.mouth, mx, my, faceInk, time, wide = look.species == Species.FROG || look.species == Species.AXOLOTL, talk = pose.talk)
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

    private fun drawMouth(c: Canvas, mouth: Mouth, mx: Float, my: Float, ink: Int, time: Float, wide: Boolean, talk: Float = 0f) {
        line.color = ink
        line.strokeWidth = 0.018f
        val k = if (wide) 1.6f else 1f
        if (talk > 0.04f) {
            // talking out loud: a round mouth, as open as the voice is loud
            fill.color = 0xFF8C3B4A.toInt()
            val w = (0.026f + 0.02f * talk) * k
            val bottom = my + 0.008f + 0.075f * talk
            rect.set(mx - w, my - 0.01f, mx + w, bottom)
            c.drawOval(rect, fill)
            // the tongue, once it's open enough to see
            if (talk > 0.3f) {
                fill.color = 0xFFF28B9B.toInt()
                val tw = w * 0.62f; val th = (bottom - my) * 0.42f
                rect.set(mx - tw, bottom - th * 1.5f, mx + tw, bottom - 0.004f)
                c.drawOval(rect, fill)
                rect.set(mx - w, my - 0.01f, mx + w, bottom)
            }
            line.strokeWidth = 0.012f; c.drawOval(rect, line)
            return
        }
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

    private fun drawBeak(c: Canvas, mx: Float, my: Float, mouth: Mouth, time: Float, ink: Int, talk: Float = 0f) {
        val open = when {
            talk > 0.04f -> 0.3f + 0.7f * talk
            mouth == Mouth.OPEN || mouth == Mouth.BIG || mouth == Mouth.YAWN -> 1f
            mouth == Mouth.NOM -> if (sin(time * 14f) > 0f) 1f else 0f
            else -> 0f
        }
        fill.color = 0xFFFFA94D.toInt()
        line.color = ink; line.strokeWidth = 0.014f
        val top = path()
        top.moveTo(mx - 0.05f, my); top.quadTo(mx, my - 0.04f, mx + 0.05f, my); top.lineTo(mx, my + 0.035f); top.close()
        c.drawPath(top, fill); c.drawPath(top, line)
        if (open > 0f) {
            val bot = path()
            // (the lower half drops as far as it's open)
            bot.moveTo(mx - 0.035f, my + 0.035f); bot.lineTo(mx + 0.035f, my + 0.035f); bot.lineTo(mx, my + 0.035f + 0.04f * open); bot.close()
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

    // ======================================================================
    // v0.4: new bodies (people, cars, houses, cups) and the wardrobe
    // ======================================================================

    private val opA = Path()
    private val opB = Path()

    /** Half the width of the "head" a hat sits on (cars and houses have narrow tops). */
    private fun headHalf(look: Look, g: Geo) = when (look.species) {
        Species.CAR -> 0.3f
        Species.HOUSE -> 0.26f
        Species.CUP -> 0.4f
        else -> g.w / 2f
    }

    /** Just under the mouth: where scarves, collars and bow ties go. */
    private fun neckY(look: Look, g: Geo): Float {
        val top = -g.h
        val mouth = if (look.species == Species.FROG) top + g.h * 0.46f else top + g.h * g.eyeY + 0.085f
        return mouth + 0.05f
    }

    /** A bubble car seen from the front: a rounded body with a domed cabin on top. */
    private fun carBody(p: Path) = cachedOp(opKey(tag = 1), p) { carBodyOp(it) }

    private fun carBodyOp(p: Path) {
        opA.reset(); opB.reset()
        rect.set(-0.5f, -0.48f, 0.5f, -0.05f)
        opA.addRoundRect(rect, 0.16f, 0.16f, Path.Direction.CW)
        opB.moveTo(-0.37f, -0.42f)
        opB.lineTo(-0.29f, -0.68f)
        opB.quadTo(-0.27f, -0.78f, -0.16f, -0.78f)
        opB.lineTo(0.16f, -0.78f)
        opB.quadTo(0.27f, -0.78f, 0.29f, -0.68f)
        opB.lineTo(0.37f, -0.42f)
        opB.close()
        p.op(opA, opB, Path.Op.UNION)
    }

    /** Bottom of the toy block's cube: its legs show below (it sits right down when they're tucked away). */
    private var blockBottom = -0.17f

    /** A toy block: one rounded cube for head and body. */
    private fun blockBody(p: Path, g: Geo) {
        rect.set(-g.w / 2f, -g.h, g.w / 2f, blockBottom)
        p.addRoundRect(rect, 0.11f, 0.11f, Path.Direction.CW)
    }

    /** A cottage: walls and a gable; the roof band goes on top as its own piece. */
    private fun houseBody(p: Path) {
        p.moveTo(-0.36f, 0f); p.lineTo(0.36f, 0f)
        p.quadTo(0.4f, 0f, 0.4f, -0.04f)
        p.lineTo(0.4f, -0.58f); p.lineTo(0.05f, -0.94f)
        p.quadTo(0f, -0.99f, -0.05f, -0.94f)
        p.lineTo(-0.4f, -0.58f); p.lineTo(-0.4f, -0.04f)
        p.quadTo(-0.4f, 0f, -0.36f, 0f)
        p.close()
    }

    /** A take-away cup: wider at the top, rounded at the bottom. */
    private fun cupBody(p: Path) {
        p.moveTo(-0.4f, -0.8f); p.lineTo(0.4f, -0.8f)
        p.lineTo(0.335f, -0.09f)
        p.quadTo(0.325f, 0f, 0.24f, 0f)
        p.lineTo(-0.24f, 0f)
        p.quadTo(-0.325f, 0f, -0.335f, -0.09f)
        p.close()
    }

    /** Things that sit behind the body: capes, cloaks, swords, tall collars, long hair, antlers. Call before the body. */
    private fun buildBackWear(look: Look, g: Geo, pose: Pose, time: Float) {
        val hw = g.w / 2f
        val top = -g.h
        var at = 0
        // a hoodie's hood, down: a soft rim showing round the back of the head and shoulders
        look.worn(Wear.HOODIE)?.let { w ->
            val ny = neckY(look, g)
            val hood = path(); rect.set(-hw * 0.98f, ny - 0.36f, hw * 0.98f, ny + 0.12f)
            hood.addOval(rect, Path.Direction.CW)
            back.add(at++, piece(hood, Colors.darken(w.color, 0.08f)))
        }
        // species parts that live behind the body
        when (look.species) {
            Species.HOUSE -> {
                val ch = path()
                rect.set(0.17f, -1.0f, 0.3f, -0.66f)
                ch.addRect(rect, Path.Direction.CW)
                back.add(at++, piece(ch, Colors.darken(look.accent, 0.18f)))
                val cap = path()
                rect.set(0.145f, -1.04f, 0.325f, -0.98f)
                cap.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW)
                back.add(at++, piece(cap, Colors.darken(look.accent, 0.3f)))
            }
            Species.CUP -> if (look.hat != Hat.WHIP) {
                // the straw, then the domed lid it pokes through
                val st = path()
                rect.set(-0.04f, -0.5f, 0.04f, 0f)
                st.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                m.setRotate(12f); m.postTranslate(0.1f, -0.74f)
                st.transform(m)
                back.add(at++, piece(st, look.mark))
                val dome = path()
                rect.set(-0.37f, -1.02f, 0.37f, -0.66f)
                dome.addArc(rect, 180f, 180f)
                dome.close()
                back.add(at++, piece(dome, Colors.lighten(look.accent, 0.55f)))
            }
            Species.CAR -> {
                // side mirrors: little ears
                for (side in intArrayOf(-1, 1)) {
                    val mi = path()
                    rect.set(-0.07f, -0.045f, 0.07f, 0.045f)
                    mi.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                    m.setRotate(side * -18f); m.postTranslate(side * 0.42f, -0.5f)
                    mi.transform(m)
                    back.add(at++, piece(mi, look.body))
                }
            }
            else -> {}
        }
        // hair behind the head
        if (!look.wears(Wear.SHEET)) when (look.hair) {
            Hair.LONG -> {
                val h = path()
                rect.set(-hw * 1.04f, top + 0.06f, hw * 1.04f, -g.h * 0.16f)
                h.addRoundRect(rect, hw * 0.9f, hw * 0.9f, Path.Direction.CW)
                back.add(at++, piece(h, look.hairColor))
            }
            Hair.PIGTAILS -> for (side in intArrayOf(-1, 1)) {
                val t = path()
                rect.set(-0.085f, 0f, 0.085f, 0.3f)
                t.addOval(rect, Path.Direction.CW)
                val sway = sin(time * 2.4f + side) * 5f
                m.setRotate(side * (-28f) + sway); m.postTranslate(side * (hw * 0.86f), top + g.h * 0.3f)
                t.transform(m)
                back.add(at++, piece(t, look.hairColor))
                val tie = path(); tie.addCircle(side * (hw * 0.86f), top + g.h * 0.3f, 0.045f, Path.Direction.CW)
                back.add(at++, piece(tie, look.accent))
            }
            Hair.BUN -> {
                val b = path(); b.addCircle(0f, top - 0.02f, 0.12f, Path.Direction.CW)
                back.add(at++, piece(b, look.hairColor))
            }
            Hair.CURLY -> for (i in 0 until 5) {
                val a = (PI.toFloat() * (0.1f + 0.2f * i))
                val c = path(); c.addCircle(-cos(a) * hw * 0.95f, top + 0.2f - sin(a) * 0.2f, 0.13f, Path.Direction.CW)
                back.add(at++, piece(c, look.hairColor))
            }
            else -> {}
        }
        for (w in look.wear) when (w.wear) {
            Wear.CAPE, Wear.CLOAK -> {
                val long = w.wear == Wear.CLOAK
                val sh = -g.h * 0.55f
                val wave = sin(time * 3.2f) * 0.025f
                val up = pose.windUp.coerceIn(0f, 1f)
                val trail = pose.wind.coerceIn(-1f, 1f) * 0.32f
                val flare = (if (long) hw * 1.25f else hw * 1.42f) + up * 0.12f
                val hem = (if (long) 0.035f else -0.02f) - up * (g.h * 0.45f)
                // at rest it hangs and flares; in flight (windUp) the hem swings out behind like a flag
                val dir = if (pose.wind < 0f) -1f else 1f
                val far = dir * (hw * 1.9f + 0.25f)
                fun lx(a: Float, b: Float) = a + (b - a) * up
                val rX = lx(flare + trail, if (dir < 0) far * 0.9f else far)
                val rY = lx(hem + wave, if (dir < 0) sh - 0.04f + wave else sh + 0.42f - wave)
                val mX = lx(trail, far * 0.95f + wave)
                val mY = lx(hem + wave * 0.5f, sh + 0.2f)
                val lX = lx(-flare + trail, if (dir < 0) far else far * 0.9f)
                val lY = lx(hem - wave, if (dir < 0) sh + 0.42f + wave else sh - 0.04f - wave)
                val c = path()
                c.moveTo(-hw * 0.6f, sh)
                c.lineTo(hw * 0.6f, sh)
                c.quadTo(lx(flare * 0.85f + trail * 0.4f, (hw * 0.6f + rX) / 2f), lx(sh * 0.45f, (sh + rY) / 2f - 0.05f), rX, rY)
                c.quadTo((rX + mX) / 2f + dir * 0.03f, (rY + mY) / 2f + 0.05f - wave, mX, mY)
                c.quadTo((mX + lX) / 2f + dir * 0.03f, (mY + lY) / 2f + 0.05f + wave, lX, lY)
                c.quadTo(lx(-flare * 0.85f + trail * 0.4f, (-hw * 0.6f + lX) / 2f), lx(sh * 0.45f, (sh + lY) / 2f + 0.05f), -hw * 0.6f, sh)
                c.close()
                back.add(at++, piece(c, w.color))
                if (long && w.color2 != w.color) {
                    // a witch's cloak: little stars on the edges that show
                    for ((k, f) in floatArrayOf(0.85f, 0.55f).withIndex()) for (side in intArrayOf(-1, 1)) {
                        val st = path()
                        star(st, side * (flare * 0.86f) + trail * f, hem - 0.08f - k * 0.2f, 0.035f)
                        back.add(at++, piece(st, w.color2, ink = false))
                    }
                }
            }
            Wear.SWORD -> {
                // slung across the back: the hilt pokes up over the right shoulder, the tip out at the left hip
                val blade = path()
                blade.moveTo(-0.035f, -0.5f); blade.lineTo(0.035f, -0.5f); blade.lineTo(0.035f, 0.5f); blade.lineTo(0f, 0.58f); blade.lineTo(-0.035f, 0.5f); blade.close()
                val guard = path(); rect.set(-0.11f, -0.54f, 0.11f, -0.49f); guard.addRoundRect(rect, 0.025f, 0.025f, Path.Direction.CW)
                val grip = path(); rect.set(-0.026f, -0.68f, 0.026f, -0.53f); grip.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW)
                grip.addCircle(0f, -0.7f, 0.038f, Path.Direction.CW)
                m.setRotate(42f); m.postTranslate(0f, -g.h * 0.5f)
                blade.transform(m); guard.transform(m); grip.transform(m)
                back.add(at++, piece(blade, w.color))
                back.add(at++, piece(grip, 0xFF6B4A3A.toInt()))
                back.add(at++, piece(guard, w.color2))
            }
            Wear.VAMPIRE -> for (side in intArrayOf(-1, 1)) {
                val s = side.toFloat()
                val o = path()
                o.moveTo(s * hw * 0.5f, -g.h * 0.5f)
                o.lineTo(s * hw * 1.12f, -g.h * 0.98f)
                o.quadTo(s * hw * 0.98f, -g.h * 0.72f, s * hw * 1.02f, -g.h * 0.42f)
                o.close()
                back.add(at++, piece(o, w.color))
                val i = path()
                i.moveTo(s * hw * 0.62f, -g.h * 0.52f)
                i.lineTo(s * hw * 1.02f, -g.h * 0.86f)
                i.quadTo(s * hw * 0.92f, -g.h * 0.68f, s * hw * 0.95f, -g.h * 0.48f)
                i.close()
                back.add(at++, piece(i, w.color2, ink = false))
            }
            else -> {}
        }
    }

    /** A soft five-point star. */
    private fun star(p: Path, cx: Float, cy: Float, r: Float) {
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val a = -PI.toFloat() / 2f + i * PI.toFloat() / 5f
            val x = cx + cos(a) * rr; val y = cy + sin(a) * rr
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
    }

    /** Pieces that sit on the body but over the face's surroundings: hair, roofs, lids, skirts, scarves. Call after the body. */
    private fun buildFrontWear(look: Look, g: Geo, pose: Pose, time: Float) {
        val hw = g.w / 2f
        val top = -g.h
        val eyeY = top + g.h * g.eyeY
        when (look.species) {
            Species.HOUSE -> {
                val r = path()
                r.moveTo(-0.53f, -0.49f); r.lineTo(0f, -1.02f); r.lineTo(0.53f, -0.49f)
                r.lineTo(0.43f, -0.39f); r.lineTo(0f, -0.82f); r.lineTo(-0.43f, -0.39f)
                r.close()
                back.add(piece(r, look.accent))
                if (look.marking == Marking.SPOTS) {
                    // snow on the roof
                    val sn = path()
                    sn.moveTo(-0.55f, -0.5f); sn.lineTo(0f, -1.05f); sn.lineTo(0.55f, -0.5f)
                    sn.quadTo(0.5f, -0.44f, 0.44f, -0.47f)
                    sn.quadTo(0.36f, -0.5f, 0.3f, -0.6f)
                    sn.quadTo(0.16f, -0.74f, 0.08f, -0.84f)
                    sn.quadTo(0f, -0.9f, -0.1f, -0.82f)
                    sn.quadTo(-0.22f, -0.68f, -0.34f, -0.58f)
                    sn.quadTo(-0.44f, -0.46f, -0.55f, -0.5f)
                    sn.close()
                    back.add(piece(sn, 0xFFFFFFFF.toInt()))
                }
            }
            Species.CUP -> {
                val lid = path()
                rect.set(-0.45f, -0.86f, 0.45f, -0.75f)
                lid.addRoundRect(rect, 0.05f, 0.05f, Path.Direction.CW)
                back.add(piece(lid, look.accent))
            }
            else -> {}
        }
        if (look.hair != Hair.NONE && !look.wears(Wear.SHEET)) {
            // the hair cap: the head's own outline, a touch bigger, above a hairline with bangs
            val hp = path()
            cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, eyeY, top, hw, tag = 100 + look.hair.ordinal), hp) { hp ->
                opA.reset(); opB.reset()
                blob(opA, 0f, 0.02f, g.w * 1.07f, g.h * 1.06f, g.kTop, g.kBot, g.sideY)
                // the fringe stops well above the eyes: the face is the star
                val fringe = eyeY - 0.17f
                val side = when (look.hair) {
                    Hair.BOB, Hair.LONG, Hair.CURLY -> eyeY + 0.06f
                    Hair.PIGTAILS -> eyeY - 0.04f
                    else -> eyeY - 0.08f
                }
                opB.moveTo(-1f, top - 0.6f); opB.lineTo(1f, top - 0.6f); opB.lineTo(1f, side)
                opB.lineTo(hw * 0.78f, side)
                opB.quadTo(hw * 0.76f, fringe + 0.02f, hw * 0.6f, fringe)
                if (look.hair == Hair.SPIKY) {
                    for (i in 0 until 4) {
                        val x0 = hw * 0.6f - i * hw * 0.3f
                        opB.lineTo(x0 - hw * 0.15f, fringe + 0.055f)
                        opB.lineTo(x0 - hw * 0.3f, fringe)
                    }
                } else {
                    for (i in 0 until 3) {
                        val x0 = hw * 0.6f - i * hw * 0.4f
                        opB.quadTo(x0 - hw * 0.2f, fringe + 0.075f, x0 - hw * 0.4f, fringe)
                    }
                }
                opB.quadTo(-hw * 0.76f, fringe + 0.02f, -hw * 0.78f, side)
                opB.lineTo(-1f, side); opB.close()
                hp.op(opA, opB, Path.Op.INTERSECT)
                if (look.hair == Hair.SPIKY) {
                    // a few spikes on top
                    for (i in -1..1) {
                        val sp = path()
                        sp.moveTo(i * 0.16f - 0.09f, top + 0.05f); sp.lineTo(i * 0.2f, top - 0.13f + abs(i) * 0.04f); sp.lineTo(i * 0.16f + 0.09f, top + 0.05f); sp.close()
                        hp.op(sp, Path.Op.UNION)
                    }
                }
            }
            back.add(piece(hp, look.hairColor))
        }
        val ny = neckY(look, g)
        for (w in look.wear) when (w.wear) {
            Wear.SKIRT -> {
                val waist = -g.h * 0.2f
                val sk = path()
                sk.moveTo(-hw * 0.95f, waist)
                sk.quadTo(0f, waist + 0.03f, hw * 0.95f, waist)
                sk.quadTo(hw * 1.12f, waist * 0.4f, hw * 1.18f, 0.02f)
                for (i in 0 until 4) {
                    val x0 = hw * 1.18f - i * hw * 0.59f
                    sk.quadTo(x0 - hw * 0.295f, 0.075f, x0 - hw * 0.59f, 0.02f)
                }
                sk.quadTo(-hw * 1.12f, waist * 0.4f, -hw * 0.95f, waist)
                sk.close()
                back.add(piece(sk, w.color))
                bow(0f, waist + 0.01f, 0.09f, w.color2, back)
            }
            Wear.SCARF, Wear.BELL -> {
                val thick = if (w.wear == Wear.SCARF) 0.1f else 0.055f
                val band = path()
                rect.set(-hw * 0.98f, ny, hw * 0.98f, ny + thick)
                band.addRoundRect(rect, thick / 2f, thick / 2f, Path.Direction.CW)
                back.add(piece(band, w.color))
                if (w.wear == Wear.SCARF) {
                    val sway = sin(time * 2.6f) * 3f + pose.wind * 18f
                    val tail = path()
                    rect.set(-0.055f, 0f, 0.055f, 0.24f)
                    tail.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                    m.setRotate(-8f + sway); m.postTranslate(hw * 0.42f, ny + thick * 0.6f)
                    tail.transform(m)
                    back.add(piece(tail, w.color))
                    if (w.color2 != w.color) {
                        for (k in 0 until 2) {
                            val st = path()
                            rect.set(-0.055f, 0.08f + k * 0.07f, 0.055f, 0.11f + k * 0.07f)
                            st.addRect(rect, Path.Direction.CW)
                            st.transform(m)
                            back.add(piece(st, w.color2, ink = false))
                        }
                    }
                    val knot = path(); knot.addCircle(hw * 0.42f, ny + thick * 0.5f, 0.06f, Path.Direction.CW)
                    back.add(piece(knot, Colors.darken(w.color, 0.12f)))
                } else {
                    val bell = path(); bell.addCircle(0f, ny + thick + 0.04f, 0.055f, Path.Direction.CW)
                    back.add(piece(bell, w.color2))
                }
            }
            Wear.BOWTIE -> bow(0f, ny + 0.03f, 0.1f, w.color, back)
            Wear.KEMIS -> {
                // the skirt falls to the ankles with a broad tibeb hem
                val waist = -g.h * 0.2f
                val sk = path()
                sk.moveTo(-hw * 0.96f, waist); sk.quadTo(0f, waist + 0.02f, hw * 0.96f, waist)
                sk.lineTo(hw * 1.1f, 0.03f); sk.quadTo(0f, 0.065f, -hw * 1.1f, 0.03f); sk.close()
                back.add(piece(sk, w.color))
                val hem = path()
                hem.moveTo(-hw * 1.07f, -0.03f); hem.quadTo(0f, 0.0f, hw * 1.07f, -0.03f)
                hem.lineTo(hw * 1.1f, 0.03f); hem.quadTo(0f, 0.065f, -hw * 1.1f, 0.03f); hem.close()
                back.add(piece(hem, w.color2, ink = false))
                for (k in -3..3) back.add(piece(diamond(k * hw * 0.3f, 0.012f + 0.006f * (1f - abs(k) / 3f), 0.02f), w.color3, ink = false))
                val strip = path(); rect.set(-0.055f, waist, 0.055f, -0.028f); strip.addRect(rect, Path.Direction.CW)
                back.add(piece(strip, w.color2, ink = false))
                for (k in 0 until 3) back.add(piece(diamond(0f, waist + 0.035f + k * 0.045f, 0.018f), w.color3, ink = false))
            }
            Wear.NETELA -> buildHood(look, g, w.color, w.color2, w.color3, front, shoulders = true)
            Wear.SHAMMA -> buildDrape(look, g, w.color, w.color2, w.color3, thick = 0.15f, border = true)
            Wear.GABI -> buildDrape(look, g, w.color, w.color2, w.color3, thick = 0.22f, border = false)
            Wear.YUKATA -> bow(hw * 0.62f, ny + 0.19f, 0.075f, w.color2, back)
            Wear.HANBOK -> {
                // chima: a full skirt from high under the arms
                val hi = ny + 0.09f
                val sk = path()
                sk.moveTo(-hw * 0.9f, hi); sk.quadTo(0f, hi - 0.03f, hw * 0.9f, hi)
                sk.quadTo(hw * 1.2f, hi * 0.4f, hw * 1.26f, 0.04f); sk.quadTo(0f, 0.08f, -hw * 1.26f, 0.04f)
                sk.quadTo(-hw * 1.2f, hi * 0.4f, -hw * 0.9f, hi); sk.close()
                back.add(piece(sk, w.color2))
                // otgoreum: the long ribbon bow
                val sway = sin(time * 2.2f) * 2f + pose.wind * 10f
                for ((k, len) in floatArrayOf(0.2f, 0.26f).withIndex()) {
                    val rb = path(); rect.set(-0.025f, 0f, 0.025f, len); rb.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW)
                    m.setRotate(6f + k * 10f + sway); m.postTranslate(0.07f, ny + 0.08f); rb.transform(m)
                    back.add(piece(rb, w.color3))
                }
                val knot = path(); knot.addCircle(0.07f, ny + 0.08f, 0.032f, Path.Direction.CW)
                back.add(piece(knot, w.color3))
            }
            Wear.LEHENGA -> {
                val waist = -g.h * 0.2f
                val sk = path()
                sk.moveTo(-hw * 0.95f, waist); sk.quadTo(0f, waist + 0.03f, hw * 0.95f, waist)
                sk.quadTo(hw * 1.2f, waist * 0.4f, hw * 1.28f, 0.04f); sk.quadTo(0f, 0.08f, -hw * 1.28f, 0.04f)
                sk.quadTo(-hw * 1.2f, waist * 0.4f, -hw * 0.95f, waist); sk.close()
                back.add(piece(sk, w.color))
                val hem = path()
                hem.moveTo(-hw * 1.22f, -0.01f); hem.quadTo(0f, 0.03f, hw * 1.22f, -0.01f)
                hem.lineTo(hw * 1.28f, 0.04f); hem.quadTo(0f, 0.08f, -hw * 1.28f, 0.04f); hem.close()
                back.add(piece(hem, w.color3, ink = false))
                for (k in -2..2) back.add(piece(dot(k * hw * 0.38f, waist * 0.45f, 0.018f), w.color3, ink = false))
            }
            Wear.AGBADA -> {
                // the wide robe falls from the shoulders past the hands
                val r = path()
                r.moveTo(-hw * 0.72f, ny - 0.01f); r.quadTo(0f, ny + 0.04f, hw * 0.72f, ny - 0.01f)
                r.quadTo(hw * 1.32f, ny + 0.02f, hw * 1.42f, -0.02f); r.quadTo(0f, 0.04f, -hw * 1.42f, -0.02f)
                r.quadTo(-hw * 1.32f, ny + 0.02f, -hw * 0.72f, ny - 0.01f); r.close()
                back.add(piece(r, w.color))
                // the embroidered chest panel
                val pnl = path()
                pnl.moveTo(-0.13f, ny + 0.0f); pnl.lineTo(0.13f, ny + 0.0f); pnl.lineTo(0.09f, ny + 0.2f); pnl.quadTo(0f, ny + 0.26f, -0.09f, ny + 0.2f); pnl.close()
                back.add(piece(pnl, w.color2))
                for (k in 0 until 3) back.add(piece(diamond(0f, ny + 0.05f + k * 0.055f, 0.022f), w.color3, ink = false))
            }
            Wear.KILT -> {
                val waist = -g.h * 0.17f
                val k = path()
                k.moveTo(-hw * 0.98f, waist); k.lineTo(hw * 0.98f, waist); k.lineTo(hw * 1.06f, -0.03f); k.lineTo(-hw * 1.06f, -0.03f); k.close()
                back.add(piece(k, w.color))
                // tartan: a few crossing stripes
                for (x in floatArrayOf(-0.26f, -0.08f, 0.1f, 0.28f)) {
                    val st = path(); rect.set(x - 0.018f, waist + 0.005f, x + 0.018f, -0.035f); st.addRect(rect, Path.Direction.CW)
                    back.add(piece(st, w.color2, ink = false))
                }
                val hs = path(); rect.set(-hw * 1.0f, (waist - 0.03f) / 2f - 0.015f, hw * 1.0f, (waist - 0.03f) / 2f + 0.015f); hs.addRect(rect, Path.Direction.CW)
                back.add(piece(hs, w.color2, ink = false))
                val th = path(); rect.set(-hw * 1.0f, (waist - 0.03f) / 2f - 0.004f, hw * 1.0f, (waist - 0.03f) / 2f + 0.004f); th.addRect(rect, Path.Direction.CW)
                back.add(piece(th, w.color3, ink = false))
                // the sporran
                val sp = path(); rect.set(-0.07f, waist + 0.01f, 0.07f, waist + 0.12f); sp.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                back.add(piece(sp, 0xFF6B4A3A.toInt()))
                val flap = path(); rect.set(-0.07f, waist + 0.01f, 0.07f, waist + 0.045f); flap.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW)
                back.add(piece(flap, 0xFFE9E4DA.toInt()))
            }
            Wear.FIESTA -> {
                // three ruffled tiers, each a ribbon colour
                val waist = -g.h * 0.2f
                val cols = intArrayOf(w.color, w.color2, w.color3)
                for (t in 2 downTo 0) {
                    val y0 = waist + (0.04f - waist) * t / 3f
                    val y1 = waist + (0.04f - waist) * (t + 1) / 3f + 0.01f
                    val wd = hw * (1.0f + 0.12f * (t + 1))
                    val tier = path()
                    tier.moveTo(-wd + 0.05f, y0); tier.lineTo(wd - 0.05f, y0); tier.lineTo(wd, y1)
                    val n = 5
                    for (i in 0 until n) {
                        val x0 = wd - i * 2f * wd / n
                        tier.quadTo(x0 - wd / n, y1 + 0.03f, x0 - 2f * wd / n, y1)
                    }
                    tier.close()
                    back.add(piece(tier, cols[t]))
                }
            }
            Wear.MEDALS -> for (side in intArrayOf(-1, 1)) {
                val ep = path(); rect.set(-0.08f, -0.028f, 0.08f, 0.028f); ep.addRoundRect(rect, 0.025f, 0.025f, Path.Direction.CW)
                m.setRotate(side * 22f); m.postTranslate(side * hw * 0.78f, -g.h * 0.4f); ep.transform(m)
                back.add(piece(ep, 0xFFFFC93C.toInt()))
            }
            else -> {}
        }
    }

    private fun diamond(cx: Float, cy: Float, d: Float): Path {
        val p = path(); p.moveTo(cx, cy - d); p.lineTo(cx + d, cy); p.lineTo(cx, cy + d); p.lineTo(cx - d, cy); p.close(); return p
    }

    private fun dot(cx: Float, cy: Float, r: Float): Path = path().also { it.addCircle(cx, cy, r, Path.Direction.CW) }

    /**
     * A hood over the head and (with [shoulders]) down over them, open for the face, with a
     * woven border round the opening: the netela, or a space suit's hood.
     */
    private fun buildHood(look: Look, g: Geo, col: Int, rimCol: Int, rimCol2: Int, into: ArrayList<Piece>, shoulders: Boolean) {
        val top = -g.h
        val hw = g.w / 2f
        val eyeY = top + g.h * g.eyeY
        val ny = neckY(look, g)
        val fcy = eyeY + 0.03f; val frx = hw * 0.8f; val fry = 0.25f
        val bottom = if (shoulders) ny + 0.12f else ny + 0.02f
        val shell = path()
        cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, eyeY, bottom, tag = 300), shell) { sh ->
            opA.reset(); opB.reset()
            blob(opA, 0f, 0.03f, g.w * 1.1f, g.h * 1.08f, g.kTop, g.kBot, g.sideY)
            rect.set(-2f, top - 2f, 2f, bottom); opB.addRect(rect, Path.Direction.CW)
            sh.op(opA, opB, Path.Op.INTERSECT)
            opB.reset(); rect.set(-frx, fcy - fry, frx, fcy + fry); opB.addOval(rect, Path.Direction.CW)
            sh.op(opB, Path.Op.DIFFERENCE)
        }
        into.add(piece(shell, col))
        for ((k, rw) in floatArrayOf(0.055f, 0.02f).withIndex()) {
            val rim = path()
            cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, eyeY, bottom, rw, tag = 301), rim) { r ->
                opA.reset(); opB.reset()
                rect.set(-frx - rw, fcy - fry - rw, frx + rw, fcy + fry + rw); opA.addOval(rect, Path.Direction.CW)
                rect.set(-frx, fcy - fry, frx, fcy + fry); opB.addOval(rect, Path.Direction.CW)
                r.op(opA, opB, Path.Op.DIFFERENCE)
                opB.reset(); rect.set(-2f, top - 2f, 2f, bottom); opB.addRect(rect, Path.Direction.CW)
                r.op(opB, Path.Op.INTERSECT)
            }
            into.add(piece(rim, if (k == 0) rimCol else rimCol2, ink = false))
        }
    }

    /** A shawl round the shoulders (shamma, gabi), dipping at the neck, maybe with a woven border. */
    private fun buildDrape(look: Look, g: Geo, col: Int, borderCol: Int, motif: Int, thick: Float, border: Boolean) {
        val ny = neckY(look, g)
        val y0 = ny - 0.035f; val y1 = ny + thick
        val shell = path()
        cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, ny, thick, tag = 310), shell) { sh ->
            opA.reset(); opB.reset()
            blob(opA, 0f, 0.02f, g.w * 1.1f, g.h * 1.05f, g.kTop, g.kBot, g.sideY)
            rect.set(-2f, y0, 2f, y1); opB.addRect(rect, Path.Direction.CW)
            sh.op(opA, opB, Path.Op.INTERSECT)
            // the neckline
            opB.reset(); rect.set(-0.15f, y0 - 0.06f, 0.15f, ny + 0.06f); opB.addOval(rect, Path.Direction.CW)
            sh.op(opB, Path.Op.DIFFERENCE)
        }
        back.add(piece(shell, col))
        if (border) {
            val band = path()
            cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, ny, thick, tag = 311), band) { b ->
                opA.reset(); opB.reset()
                blob(opA, 0f, 0.02f, g.w * 1.1f, g.h * 1.05f, g.kTop, g.kBot, g.sideY)
                rect.set(-2f, y1 - 0.05f, 2f, y1); opB.addRect(rect, Path.Direction.CW)
                b.op(opA, opB, Path.Op.INTERSECT)
            }
            back.add(piece(band, borderCol, ink = false))
            val hw = g.w / 2f
            for (k in -3..3) back.add(piece(diamond(k * hw * 0.28f, y1 - 0.025f, 0.016f), motif, ink = false))
        }
    }

    /** A little bow (two wings and a knot) added to [into]. */
    private fun bow(cx: Float, cy: Float, s: Float, col: Int, into: ArrayList<Piece>) {
        val l = path(); l.moveTo(cx, cy); l.lineTo(cx - s, cy - s * 0.6f); l.lineTo(cx - s * 0.92f, cy + s * 0.6f); l.close()
        val r = path(); r.moveTo(cx, cy); r.lineTo(cx + s, cy - s * 0.6f); r.lineTo(cx + s * 0.92f, cy + s * 0.6f); r.close()
        val k = path(); k.addCircle(cx, cy, s * 0.32f, Path.Direction.CW)
        into.add(piece(l, col)); into.add(piece(r, col)); into.add(piece(k, Colors.darken(col, 0.15f)))
    }

    /** Species details painted on the body (clipped to it): windshields, doors, sleeves, suits. */
    private fun drawSpeciesDetails(c: Canvas, look: Look, g: Geo, ink: Int, ow: Float) {
        val top = -g.h
        val hw = g.w / 2f
        val eyeY = top + g.h * g.eyeY
        when (look.species) {
            Species.CAR -> {
                // windshield with a glint
                val ws = path()
                ws.moveTo(-0.3f, -0.45f); ws.lineTo(-0.23f, -0.69f); ws.quadTo(-0.22f, -0.72f, -0.18f, -0.72f)
                ws.lineTo(0.18f, -0.72f); ws.quadTo(0.22f, -0.72f, 0.23f, -0.69f); ws.lineTo(0.3f, -0.45f); ws.close()
                fill.color = 0xFFBFE6FF.toInt(); c.drawPath(ws, fill)
                line.color = ink; line.strokeWidth = ow * 0.8f; c.drawPath(ws, line)
                line.color = 0xCCFFFFFF.toInt(); line.strokeWidth = 0.025f
                c.drawLine(-0.16f, -0.5f, -0.08f, -0.66f, line)
                if (look.marking == Marking.BELLY) {
                    // racing stripes over the roof and down the front
                    fill.color = look.mark
                    rect.set(-0.1f, -0.8f, -0.04f, 0f); c.drawRect(rect, fill)
                    rect.set(0.04f, -0.8f, 0.1f, 0f); c.drawRect(rect, fill)
                    fill.color = 0xFFBFE6FF.toInt()
                }
                if (look.marking == Marking.TABBY) {
                    // a checker band along the body
                    for (i in -5..4) {
                        fill.color = if (i % 2 == 0) 0xFF2B2235.toInt() else 0xFFFFFFFF.toInt()
                        rect.set(i * 0.1f, -0.5f, i * 0.1f + 0.1f, -0.45f); c.drawRect(rect, fill)
                    }
                }
                // headlights (the eyes sit in them)
                for (side in intArrayOf(-1, 1)) {
                    fill.color = 0xFFFFE9A8.toInt()
                    c.drawCircle(side * g.eyeX, eyeY, 0.105f, fill)
                    line.color = Colors.darken(look.body, 0.25f); line.strokeWidth = 0.02f
                    c.drawCircle(side * g.eyeX, eyeY, 0.105f, line)
                }
                // chrome bumper and a plate
                fill.color = 0xFFD8DEE6.toInt()
                rect.set(-0.52f, -0.15f, 0.52f, -0.06f); c.drawRoundRect(rect, 0.04f, 0.04f, fill)
                line.color = ink; line.strokeWidth = ow * 0.7f; c.drawRoundRect(rect, 0.04f, 0.04f, line)
                fill.color = 0xFFFFFFFF.toInt()
                rect.set(-0.08f, -0.14f, 0.08f, -0.07f); c.drawRoundRect(rect, 0.015f, 0.015f, fill)
                c.drawRoundRect(rect, 0.015f, 0.015f, line)
            }
            Species.HOUSE -> {
                when (look.marking) {
                    Marking.TABBY -> {
                        // log-cabin planks
                        line.color = Colors.darken(look.body, 0.18f); line.strokeWidth = 0.018f
                        var y = -0.08f
                        while (y > -0.6f) { c.drawLine(-0.4f, y, 0.4f, y, line); y -= 0.1f }
                    }
                    Marking.BELLY -> {
                        // a few bricks
                        fill.color = Colors.darken(look.body, 0.12f)
                        for ((x, y) in listOf(-0.3f to -0.52f, 0.22f to -0.46f, -0.26f to -0.12f, 0.27f to -0.18f)) {
                            rect.set(x - 0.06f, y - 0.025f, x + 0.06f, y + 0.025f); c.drawRoundRect(rect, 0.015f, 0.015f, fill)
                        }
                    }
                    else -> {}
                }
                // round attic window in the gable
                fill.color = 0xFFFFE9A8.toInt(); c.drawCircle(0f, -0.62f, 0.06f, fill)
                line.color = ink; line.strokeWidth = ow * 0.7f; c.drawCircle(0f, -0.62f, 0.06f, line)
                c.drawLine(0f, -0.68f, 0f, -0.56f, line); c.drawLine(-0.06f, -0.62f, 0.06f, -0.62f, line)
                // the door (not the mouth)
                fill.color = look.mark
                rect.set(-0.1f, -0.24f, 0.1f, 0.02f)
                c.drawRoundRect(rect, 0.1f, 0.1f, fill)
                rect.set(-0.1f, -0.14f, 0.1f, 0.02f); c.drawRect(rect, fill)
                line.color = ink; line.strokeWidth = ow * 0.8f
                val d = path()
                d.moveTo(-0.1f, 0.02f); d.lineTo(-0.1f, -0.14f); d.quadTo(-0.1f, -0.24f, 0f, -0.24f)
                d.quadTo(0.1f, -0.24f, 0.1f, -0.14f); d.lineTo(0.1f, 0.02f)
                c.drawPath(d, line)
                fill.color = 0xFFFFC93C.toInt(); c.drawCircle(0.055f, -0.1f, 0.018f, fill)
            }
            Species.CUP -> {
                if (look.marking == Marking.SPOTS) {
                    // tapioca pearls
                    fill.color = 0xFF4A2C2A.toInt()
                    val px = floatArrayOf(-0.24f, -0.12f, 0f, 0.12f, 0.24f, -0.18f, -0.06f, 0.06f, 0.18f)
                    for ((i, x) in px.withIndex()) c.drawCircle(x, if (i < 5) -0.06f else -0.15f, 0.05f, fill)
                }
                if (look.marking == Marking.TABBY) {
                    // fizz
                    fill.color = 0x99FFFFFF.toInt()
                    for ((x, y) in listOf(-0.2f to -0.15f, 0.18f to -0.12f, 0.05f to -0.2f, -0.12f to -0.66f, 0.2f to -0.7f)) c.drawCircle(x, y, 0.025f, fill)
                }
                // the sleeve with the face on it
                fill.color = if (look.mark == look.body) 0xFFE9D3B0.toInt() else Colors.lighten(look.mark, 0.65f)
                rect.set(-0.5f, -0.6f, 0.5f, -0.25f); c.drawRect(rect, fill)
                line.color = Colors.darken(fill.color, 0.2f); line.strokeWidth = 0.018f
                c.drawLine(-0.5f, -0.6f, 0.5f, -0.6f, line); c.drawLine(-0.5f, -0.25f, 0.5f, -0.25f, line)
            }
            Species.BLOCK -> {
                // three-tone plastic: a lighter top face, a darker right side, one shiny highlight
                fill.color = Colors.lighten(look.body, 0.3f)
                rect.set(-hw, top, hw, top + 0.1f); c.drawRect(rect, fill)
                fill.color = Colors.darken(look.body, 0.14f)
                rect.set(hw - 0.09f, top + 0.1f, hw, blockBottom); c.drawRect(rect, fill)
                fill.color = Colors.darken(look.body, 0.08f)
                rect.set(-hw, blockBottom - 0.07f, hw - 0.09f, blockBottom); c.drawRect(rect, fill)
                fill.color = 0x99FFFFFF.toInt()
                rect.set(-hw + 0.07f, top + 0.15f, -hw + 0.12f, top + 0.36f); c.drawRoundRect(rect, 0.025f, 0.025f, fill)
                c.drawCircle(-hw + 0.095f, top + 0.41f, 0.022f, fill)
                // a stud-free top edge line, so it reads as a cube and not a box of tissues
                line.color = Colors.darken(look.body, 0.2f); line.strokeWidth = 0.014f
                c.drawLine(-hw, top + 0.1f, hw, top + 0.1f, line)
            }
            Species.PERSON -> {
                // the outfit: a top in the accent colour with a soft neckline
                val suit = path()
                suit.moveTo(-1f, -g.h * 0.32f)
                suit.quadTo(0f, -g.h * 0.16f, 1f, -g.h * 0.32f)
                suit.lineTo(1f, 0.3f); suit.lineTo(-1f, 0.3f); suit.close()
                fill.color = look.accent; c.drawPath(suit, fill)
                line.color = Colors.darken(look.accent, 0.25f); line.strokeWidth = 0.02f
                val nl = path(); nl.moveTo(-1f, -g.h * 0.32f); nl.quadTo(0f, -g.h * 0.16f, 1f, -g.h * 0.32f)
                c.drawPath(nl, line)
            }
            else -> {}
        }
        @Suppress("UNUSED_VARIABLE") val unused = hw
    }

    /** Clothes painted onto the body (clipped): sweaters, aprons, sashes, masks, emblems. */
    /** Hoodie, puffer, tee and raincoat on a round body (drawn inside the body's outline). */
    private fun topWear(c: Canvas, w: Worn, g: Geo, ny: Float) {
        val hw = g.w / 2f
        val sw = path()
        sw.moveTo(-1f, ny); sw.quadTo(0f, ny + 0.06f, 1f, ny); sw.lineTo(1f, 0.3f); sw.lineTo(-1f, 0.3f); sw.close()
        fill.color = w.color; c.drawPath(sw, fill)
        val dark = Colors.darken(w.color, 0.18f)
        when (w.wear) {
            Wear.HOODIE -> {
                // the pocket across the tummy and two drawstrings
                fill.color = Colors.darken(w.color, 0.08f)
                rect.set(-hw * 0.5f, -0.2f, hw * 0.5f, -0.06f); c.drawRoundRect(rect, 0.05f, 0.05f, fill)
                line.color = dark; line.strokeWidth = 0.012f; c.drawRoundRect(rect, 0.05f, 0.05f, line)
                line.color = w.color2; line.strokeWidth = 0.016f
                for (s in intArrayOf(-1, 1)) c.drawLine(s * 0.05f, ny + 0.04f, s * 0.06f, ny + 0.15f, line)
                fill.color = w.color2; for (s in intArrayOf(-1, 1)) c.drawCircle(s * 0.06f, ny + 0.16f, 0.016f, fill)
                fill.color = dark; rect.set(-1f, -0.05f, 1f, 0.3f); c.drawRect(rect, fill)
            }
            Wear.PUFFER -> {
                // quilted rows and a zip down the middle
                line.color = dark; line.strokeWidth = 0.014f
                var y = ny + 0.09f
                while (y < -0.02f) { val q = path(); q.moveTo(-1f, y); q.quadTo(0f, y + 0.035f, 1f, y); c.drawPath(q, line); y += 0.1f }
                line.color = w.color2; line.strokeWidth = 0.02f; c.drawLine(0f, ny + 0.04f, 0f, 0f, line)
                fill.color = Colors.darken(w.color, 0.1f); rect.set(-1f, -0.045f, 1f, 0.3f); c.drawRect(rect, fill)
            }
            Wear.TEE -> {
                fill.color = w.color2; c.drawCircle(0f, (ny - 0.02f) / 2f + 0.02f, 0.06f, fill)
                fill.color = w.color; c.drawCircle(0f, (ny - 0.02f) / 2f + 0.02f, 0.03f, fill)
                line.color = dark; line.strokeWidth = 0.022f
                val nl = path(); nl.moveTo(-0.12f, ny + 0.01f); nl.quadTo(0f, ny + 0.08f, 0.12f, ny + 0.01f); c.drawPath(nl, line)
            }
            Wear.RAINCOAT -> {
                // a glossy streak, toggles down the front, a darker hem
                fill.color = Colors.alpha(0xFFFFFFFF.toInt(), 0.28f); rect.set(-hw * 0.62f, ny + 0.04f, -hw * 0.5f, -0.1f); c.drawRoundRect(rect, 0.03f, 0.03f, fill)
                fill.color = w.color2
                var y = ny + 0.08f
                while (y < -0.05f) { rect.set(-0.035f, y - 0.012f, 0.035f, y + 0.012f); c.drawRoundRect(rect, 0.012f, 0.012f, fill); y += 0.08f }
                fill.color = dark; rect.set(-1f, -0.04f, 1f, 0.3f); c.drawRect(rect, fill)
            }
            else -> {}
        }
    }

    private fun drawBodyWear(c: Canvas, look: Look, g: Geo, pose: Pose, ink: Int, ow: Float) {
        val top = -g.h
        val hw = g.w / 2f
        val eyeY = top + g.h * g.eyeY
        val ny = neckY(look, g)
        for (w in look.wear) when (w.wear) {
            Wear.HOODIE, Wear.PUFFER, Wear.TEE, Wear.RAINCOAT -> topWear(c, w, g, ny)
            Wear.SWEATER -> {
                val sw = path()
                sw.moveTo(-1f, ny); sw.quadTo(0f, ny + 0.06f, 1f, ny); sw.lineTo(1f, 0.3f); sw.lineTo(-1f, 0.3f); sw.close()
                fill.color = w.color; c.drawPath(sw, fill)
                // ribbed collar & hem
                line.color = Colors.darken(w.color, 0.2f); line.strokeWidth = 0.035f
                val nl = path(); nl.moveTo(-1f, ny + 0.015f); nl.quadTo(0f, ny + 0.075f, 1f, ny + 0.015f); c.drawPath(nl, line)
                fill.color = Colors.darken(w.color, 0.15f); rect.set(-1f, -0.06f, 1f, 0.3f); c.drawRect(rect, fill)
                // a row of stitched diamonds and dots
                fill.color = w.color2
                val y = (ny + 0.06f + -0.06f) / 2f
                var x = -hw
                while (x <= hw) {
                    val d = path()
                    d.moveTo(x, y - 0.04f); d.lineTo(x + 0.035f, y); d.lineTo(x, y + 0.04f); d.lineTo(x - 0.035f, y); d.close()
                    c.drawPath(d, fill)
                    c.drawCircle(x + 0.06f, y, 0.013f, fill)
                    x += 0.12f
                }
            }
            Wear.APRON -> {
                fill.color = w.color
                rect.set(-hw * 0.55f, ny + 0.02f, hw * 0.55f, 0.05f); c.drawRoundRect(rect, 0.05f, 0.05f, fill)
                line.color = w.color2; line.strokeWidth = 0.02f
                rect.set(-hw * 0.3f, -0.17f, hw * 0.3f, -0.06f); c.drawRoundRect(rect, 0.02f, 0.02f, line)
                line.color = w.color; line.strokeWidth = 0.03f
                c.drawLine(-hw * 0.5f, ny + 0.03f, -hw * 0.75f, -g.h * 0.75f, line)
                c.drawLine(hw * 0.5f, ny + 0.03f, hw * 0.75f, -g.h * 0.75f, line)
            }
            Wear.SASH -> {
                val s = path()
                s.moveTo(-hw * 1.1f, ny + 0.05f); s.lineTo(-hw * 1.1f, ny + 0.15f); s.lineTo(hw * 1.1f, 0.02f); s.lineTo(hw * 1.1f, -0.08f); s.close()
                fill.color = w.color; c.drawPath(s, fill)
                fill.color = 0xFFFFC93C.toInt(); c.drawCircle(-hw * 0.45f, ny + 0.1f, 0.035f, fill)
            }
            Wear.MASK -> {
                fill.color = w.color
                rect.set(-hw * 1.1f, eyeY - 0.075f, hw * 1.1f, eyeY + 0.06f); c.drawRect(rect, fill)
                // eye holes the eyes look out of
                fill.color = Colors.lighten(look.body, 0.25f)
                for (side in intArrayOf(-1, 1)) {
                    rect.set(side * g.eyeX - 0.07f, eyeY - 0.055f, side * g.eyeX + 0.07f, eyeY + 0.045f)
                    c.drawOval(rect, fill)
                }
            }
            Wear.KIT, Wear.TANK -> {
                val tank = w.wear == Wear.TANK
                val bottom = if (look.species == Species.BLOCK) blockBottom else 0f
                val waist = bottom - (if (tank) 0.42f else 0.3f) * (bottom - ny)
                // shirt
                fill.color = w.color
                rect.set(-1f, ny, 1f, waist); c.drawRect(rect, fill)
                if (tank) {
                    // arm holes show the shoulders
                    fill.color = look.body
                    for (sd in intArrayOf(-1, 1)) { rect.set(sd * hw * 0.9f - 0.12f, ny - 0.04f, sd * hw * 0.9f + 0.12f, ny + 0.12f); c.drawOval(rect, fill) }
                    line.color = w.color2; line.strokeWidth = 0.028f
                    val nl = path(); nl.moveTo(-hw * 0.45f, ny - 0.01f); nl.quadTo(0f, ny + 0.16f, hw * 0.45f, ny - 0.01f); c.drawPath(nl, line)
                } else {
                    // a V collar in the trim colour
                    fill.color = w.color2
                    val v = path(); v.moveTo(-0.09f, ny - 0.01f); v.lineTo(0f, ny + 0.07f); v.lineTo(0.09f, ny - 0.01f); v.close(); c.drawPath(v, fill)
                    fill.color = look.body
                    val v2 = path(); v2.moveTo(-0.06f, ny - 0.02f); v2.lineTo(0f, ny + 0.04f); v2.lineTo(0.06f, ny - 0.02f); v2.close(); c.drawPath(v2, fill)
                }
                // shorts
                fill.color = w.color2
                rect.set(-1f, waist, 1f, 1f); c.drawRect(rect, fill)
                line.color = Colors.darken(w.color2, 0.25f); line.strokeWidth = 0.016f
                c.drawLine(-1f, waist, 1f, waist, line)
                c.drawLine(0f, waist + 0.02f, 0f, bottom, line)
                // a star roundel, never a number or a real club's crest
                val bx = if (tank) 0f else hw * 0.36f
                val by = (ny + waist) / 2f + 0.01f
                fill.color = if (tank) w.color2 else 0xFFFFFFFF.toInt(); c.drawCircle(bx, by, 0.045f, fill)
                fill.color = if (tank) w.color else w.color2
                val st = path(); star(st, bx, by + 0.003f, 0.032f); c.drawPath(st, fill)
            }
            Wear.SUIT -> {
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                // white shirt in the V, the tie down the middle
                fill.color = 0xFFFAFAF7.toInt()
                val v = path(); v.moveTo(-0.13f, ny - 0.02f); v.lineTo(0f, ny + 0.17f); v.lineTo(0.13f, ny - 0.02f); v.close(); c.drawPath(v, fill)
                fill.color = w.color2
                val t = path(); t.moveTo(-0.025f, ny); t.lineTo(0.025f, ny); t.lineTo(0.035f, ny + 0.12f); t.lineTo(0f, ny + 0.16f); t.lineTo(-0.035f, ny + 0.12f); t.close(); c.drawPath(t, fill)
                line.color = Colors.darken(w.color, 0.35f); line.strokeWidth = 0.016f
                c.drawLine(-0.13f, ny - 0.02f, -0.02f, ny + 0.19f, line); c.drawLine(0.13f, ny - 0.02f, 0.02f, ny + 0.19f, line)
                fill.color = Colors.darken(w.color, 0.35f); c.drawCircle(0f, ny + 0.22f, 0.014f, fill)
            }
            Wear.MEDALS -> {
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                // stand collar, gold buttons, a belt and a row of ribbons
                fill.color = Colors.darken(w.color, 0.18f)
                rect.set(-0.12f, ny - 0.02f, 0.12f, ny + 0.03f); c.drawRoundRect(rect, 0.02f, 0.02f, fill)
                fill.color = 0xFFFFC93C.toInt()
                for (k in 0 until 3) c.drawCircle(0f, ny + 0.07f + k * 0.06f, 0.014f, fill)
                fill.color = Colors.darken(w.color, 0.4f); rect.set(-1f, -0.08f, 1f, -0.045f); c.drawRect(rect, fill)
                fill.color = 0xFFFFC93C.toInt(); rect.set(-0.03f, -0.085f, 0.03f, -0.04f); c.drawRect(rect, fill)
                val ribbons = intArrayOf(0xFFD7263D.toInt(), 0xFF2E6FB0.toInt(), 0xFFFFC93C.toInt(), 0xFF3F9E5A.toInt())
                for ((k, col) in ribbons.withIndex()) {
                    fill.color = col
                    rect.set(-hw * 0.62f + (k % 2) * 0.065f, ny + 0.06f + (k / 2) * 0.035f, -hw * 0.62f + (k % 2) * 0.065f + 0.06f, ny + 0.088f + (k / 2) * 0.035f)
                    c.drawRect(rect, fill)
                }
                fill.color = 0xFFFFC93C.toInt(); c.drawCircle(-hw * 0.55f, ny + 0.16f, 0.026f, fill)
            }
            Wear.KEMIS -> {
                // white cotton, colour only in the tibeb: a strip down the front and round the neck
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                tibeb(c, -0.055f, ny + 0.03f, 0.055f, 1f, w.color2, w.color3, vertical = true)
                line.color = w.color2; line.strokeWidth = 0.022f
                val nl = path(); nl.moveTo(-0.11f, ny - 0.005f); nl.quadTo(0f, ny + 0.06f, 0.11f, ny - 0.005f); c.drawPath(nl, line)
            }
            Wear.YUKATA -> {
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                // a soft print, the crossed collar (left over right) and the obi
                fill.color = Colors.alpha(Colors.lighten(w.color, 0.55f), 0.8f)
                for ((dx, dy) in listOf(-0.22f to 0.05f, 0.18f to 0.1f, -0.05f to 0.2f, 0.28f to 0.24f, -0.3f to 0.22f)) c.drawCircle(dx, ny + dy, 0.022f, fill)
                fill.color = Colors.lighten(w.color, 0.7f)
                val col = path(); col.moveTo(-0.16f, ny - 0.02f); col.lineTo(0.1f, ny + 0.17f); col.lineTo(0.16f, ny + 0.13f); col.lineTo(-0.08f, ny - 0.02f); col.close(); c.drawPath(col, fill)
                val col2 = path(); col2.moveTo(0.16f, ny - 0.02f); col2.lineTo(0.04f, ny + 0.08f); col2.lineTo(0.0f, ny + 0.05f); col2.lineTo(0.08f, ny - 0.02f); col2.close(); c.drawPath(col2, fill)
                val obiTop = ny + 0.15f
                fill.color = w.color2; rect.set(-1f, obiTop, 1f, obiTop + 0.085f); c.drawRect(rect, fill)
                fill.color = w.color3; rect.set(-1f, obiTop + 0.035f, 1f, obiTop + 0.05f); c.drawRect(rect, fill)
            }
            Wear.HANBOK -> {
                // jeogori: a short jacket with a white collar band; the skirt is its own piece
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                fill.color = 0xFFFFFFFF.toInt()
                val col = path(); col.moveTo(-0.12f, ny - 0.02f); col.lineTo(0.06f, ny + 0.1f); col.lineTo(0.1f, ny + 0.07f); col.lineTo(-0.06f, ny - 0.02f); col.close(); c.drawPath(col, fill)
            }
            Wear.LEHENGA -> {
                fill.color = w.color
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                // the dupatta across the chest, gold edged
                val d = path()
                d.moveTo(-hw * 1.1f, ny + 0.02f); d.lineTo(-hw * 1.1f, ny + 0.12f); d.lineTo(hw * 1.1f, ny + 0.26f); d.lineTo(hw * 1.1f, ny + 0.16f); d.close()
                fill.color = w.color2; c.drawPath(d, fill)
                line.color = w.color3; line.strokeWidth = 0.02f
                c.drawLine(-hw * 1.1f, ny + 0.12f, hw * 1.1f, ny + 0.26f, line)
                fill.color = w.color3
                for (k in 0 until 4) c.drawCircle(-hw * 0.7f + k * hw * 0.48f, ny + 0.085f + k * 0.034f, 0.014f, fill)
            }
            Wear.KILT, Wear.FIESTA -> {
                // a white shirt above the skirt
                fill.color = if (w.wear == Wear.KILT) 0xFFF6F3EC.toInt() else 0xFFFFFBF2.toInt()
                rect.set(-1f, ny - 0.01f, 1f, 1f); c.drawRect(rect, fill)
                if (w.wear == Wear.FIESTA) {
                    // embroidered flowers round the neckline
                    for ((k, x) in floatArrayOf(-0.12f, -0.04f, 0.04f, 0.12f).withIndex()) {
                        fill.color = if (k % 2 == 0) w.color else w.color3
                        c.drawCircle(x, ny + 0.035f + abs(x) * 0.15f, 0.018f, fill)
                    }
                }
            }
            Wear.EMBLEM_BOLT, Wear.EMBLEM_STAR, Wear.EMBLEM_HEART -> {
                // on a little human it's a chest badge on the suit; on animals it sits on the tummy
                val cy = if (look.species == Species.PERSON) -g.h * 0.12f else -g.h * 0.16f
                val er = if (look.species == Species.PERSON) 0.075f else 0.085f
                fill.color = w.color2; c.drawCircle(0f, cy, er, fill)
                line.color = ink; line.strokeWidth = ow * 0.7f; c.drawCircle(0f, cy, er, line)
                fill.color = w.color
                val gp = path()
                when (w.wear) {
                    Wear.EMBLEM_BOLT -> { gp.moveTo(0.02f, cy - 0.06f); gp.lineTo(-0.035f, cy + 0.01f); gp.lineTo(0f, cy + 0.01f); gp.lineTo(-0.02f, cy + 0.06f); gp.lineTo(0.04f, cy - 0.01f); gp.lineTo(0.005f, cy - 0.01f); gp.close() }
                    Wear.EMBLEM_STAR -> star(gp, 0f, cy + 0.005f, 0.06f)
                    else -> { gp.moveTo(0f, cy + 0.05f); gp.cubicTo(-0.08f, cy - 0.005f, -0.04f, cy - 0.065f, 0f, cy - 0.025f); gp.cubicTo(0.04f, cy - 0.065f, 0.08f, cy - 0.005f, 0f, cy + 0.05f); gp.close() }
                }
                c.drawPath(gp, fill)
            }
            else -> {}
        }
        @Suppress("UNUSED_VARIABLE") val unused = pose
    }

    /**
     * Tibeb, the woven border of Ethiopian cotton: a band in [band] with a chain of little
     * diamonds in [motif] down (or along) it.
     */
    private fun tibeb(c: Canvas, l: Float, t: Float, r: Float, b: Float, band: Int, motif: Int, vertical: Boolean) {
        fill.color = band
        rect.set(l, t, r, b); c.drawRect(rect, fill)
        fill.color = motif
        if (vertical) {
            val cx = (l + r) / 2f; val d = (r - l) * 0.34f
            var y = t + d * 1.3f
            while (y < b) {
                val dp = path(); dp.moveTo(cx, y - d); dp.lineTo(cx + d, y); dp.lineTo(cx, y + d); dp.lineTo(cx - d, y); dp.close()
                c.drawPath(dp, fill)
                y += d * 2.6f
            }
            line.color = motif; line.strokeWidth = 0.008f
            c.drawLine(l + 0.008f, t, l + 0.008f, b, line); c.drawLine(r - 0.008f, t, r - 0.008f, b, line)
        } else {
            val cy = (t + b) / 2f; val d = (b - t) * 0.34f
            var x = l + d * 1.3f
            while (x < r) {
                val dp = path(); dp.moveTo(x, cy - d); dp.lineTo(x + d, cy); dp.lineTo(x, cy + d); dp.lineTo(x - d, cy); dp.close()
                c.drawPath(dp, fill)
                x += d * 2.6f
            }
        }
    }

    /** The bedsheet ghost: drawn over the body (not clipped), the face then goes on top. */
    private fun drawSheet(c: Canvas, look: Look, g: Geo, time: Float, ink: Int, ow: Float, inked: Boolean) {
        val w = look.worn(Wear.SHEET) ?: return
        val hw = g.w / 2f + 0.05f
        val top = -g.h - 0.05f
        val wave = sin(time * 3f) * 0.02f
        val s = path()
        s.moveTo(-hw, -g.h * 0.45f)
        s.cubicTo(-hw, top - 0.02f, hw, top - 0.02f, hw, -g.h * 0.45f)
        s.lineTo(hw + 0.04f, -0.05f)
        for (i in 0 until 4) {
            val x0 = hw + 0.04f - i * (2f * hw + 0.08f) / 4f
            s.quadTo(x0 - (2f * hw + 0.08f) / 8f, 0.04f + if (i % 2 == 0) wave else -wave, x0 - (2f * hw + 0.08f) / 4f, -0.05f)
        }
        s.close()
        fill.color = w.color; c.drawPath(s, fill)
        if (inked) { line.color = ink; line.strokeWidth = ow; c.drawPath(s, line) }
        // dark eye holes behind the eyes
        val eyeY = -g.h + g.h * g.eyeY
        fill.color = 0xFF2B2235.toInt()
        for (side in intArrayOf(-1, 1)) {
            rect.set(side * g.eyeX - 0.06f, eyeY - 0.07f, side * g.eyeX + 0.06f, eyeY + 0.06f)
            c.drawOval(rect, fill)
        }
    }

    /** Hats from the v0.4 wardrobe. Returns true if it drew one. */
    /** A heart centred on (cx, cy), about [r] across each lobe. */
    private fun heart(p: Path, cx: Float, cy: Float, r: Float) {
        p.moveTo(cx, cy + r * 0.85f)
        p.cubicTo(cx - r * 1.3f, cy + r * 0.05f, cx - r * 0.75f, cy - r * 0.95f, cx, cy - r * 0.35f)
        p.cubicTo(cx + r * 0.75f, cy - r * 0.95f, cx + r * 1.3f, cy + r * 0.05f, cx, cy + r * 0.85f)
        p.close()
    }

    private fun buildNewHat(hat: Hat, look: Look, g: Geo, pose: Pose, time: Float): Boolean {
        val top = -g.h
        val hw = headHalf(look, g)
        when (hat) {
            Hat.SANTA -> {
                val b = hw * 0.82f
                val y0 = top + 0.1f
                val flop = sin(time * 2f) * 0.02f
                val cone = path()
                cone.moveTo(-b, y0)
                cone.quadTo(-0.06f, top - 0.44f, 0.2f, top - 0.36f)
                cone.quadTo(0.38f, top - 0.3f, b + 0.06f + flop, top - 0.12f)
                cone.quadTo(0.26f, top - 0.16f, b, y0)
                cone.close()
                val band = path()
                rect.set(-b - 0.04f, y0 - 0.06f, b + 0.04f, y0 + 0.05f)
                band.addRoundRect(rect, 0.055f, 0.055f, Path.Direction.CW)
                val pom = path(); pom.addCircle(b + 0.06f + flop, top - 0.12f, 0.065f, Path.Direction.CW)
                m.setRotate(-12f, 0f, top)
                cone.transform(m); band.transform(m); pom.transform(m)
                front.add(piece(cone, look.hatColor)); front.add(piece(band, 0xFFFFFFFF.toInt())); front.add(piece(pom, 0xFFFFFFFF.toInt()))
            }
            Hat.ELF -> {
                val b = hw * 0.78f
                val y0 = top + 0.08f
                val cone = path()
                cone.moveTo(-b, y0)
                cone.quadTo(-0.08f, top - 0.3f, 0.04f, top - 0.44f)
                cone.quadTo(0.16f, top - 0.5f, 0.2f, top - 0.38f)
                cone.quadTo(0.1f, top - 0.36f, 0.06f, top - 0.26f)
                cone.quadTo(b * 0.6f, top - 0.06f, b, y0)
                cone.close()
                front.add(piece(cone, look.hatColor))
                val brim = path()
                brim.moveTo(-b - 0.04f, y0 - 0.05f); brim.lineTo(b + 0.04f, y0 - 0.05f)
                val n = 6
                for (i in 0..n) {
                    val x = b + 0.04f - i * (2f * b + 0.08f) / n
                    brim.lineTo(x, if (i % 2 == 0) y0 + 0.07f else y0 + 0.01f)
                }
                brim.close()
                front.add(piece(brim, 0xFFD7263D.toInt()))
                val bell = path(); bell.addCircle(0.2f, top - 0.36f, 0.05f, Path.Direction.CW)
                front.add(piece(bell, 0xFFFFC93C.toInt()))
            }
            Hat.ANTLERS -> {
                // behind the head
                line.strokeWidth = 0.055f
                for (side in intArrayOf(-1, 1)) {
                    val s = side.toFloat()
                    val src = path()
                    src.moveTo(s * hw * 0.42f, top + 0.08f)
                    src.quadTo(s * hw * 0.5f, top - 0.14f, s * hw * 0.95f, top - 0.3f)
                    src.moveTo(s * hw * 0.55f, top - 0.08f); src.lineTo(s * hw * 0.35f, top - 0.22f)
                    src.moveTo(s * hw * 0.78f, top - 0.22f); src.lineTo(s * hw * 0.72f, top - 0.38f)
                    val dst = path()
                    @Suppress("DEPRECATION") line.getFillPath(src, dst)
                    back.add(0, piece(dst, look.hatColor))
                }
            }
            Hat.WITCH -> {
                val brim = path()
                rect.set(-hw * 1.32f, top + 0.02f, hw * 1.32f, top + 0.15f)
                brim.addOval(rect, Path.Direction.CW)
                front.add(piece(brim, look.hatColor))
                val cone = path()
                cone.moveTo(-hw * 0.6f, top + 0.08f)
                cone.quadTo(-0.12f, top - 0.26f, 0.0f, top - 0.42f)
                cone.quadTo(0.08f, top - 0.54f, 0.28f, top - 0.48f)
                cone.quadTo(0.1f, top - 0.4f, 0.12f, top - 0.26f)
                cone.quadTo(hw * 0.5f, top - 0.02f, hw * 0.6f, top + 0.08f)
                cone.close()
                front.add(piece(cone, look.hatColor))
                val band = path()
                band.moveTo(-hw * 0.6f, top + 0.08f); band.lineTo(-hw * 0.53f, top - 0.0f)
                band.lineTo(hw * 0.53f, top - 0.0f); band.lineTo(hw * 0.6f, top + 0.08f); band.close()
                front.add(piece(band, 0xFFFFC93C.toInt()))
            }
            Hat.PUMPKIN -> {
                val p = path()
                rect.set(-hw * 0.78f, top - 0.2f, hw * 0.78f, top + 0.1f)
                p.addOval(rect, Path.Direction.CW)
                front.add(piece(p, look.hatColor))
                val stem = path(); rect.set(-0.025f, top - 0.29f, 0.03f, top - 0.16f)
                stem.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW)
                front.add(piece(stem, 0xFF4E8A3A.toInt()))
                val leaf = path()
                leaf.moveTo(0.02f, top - 0.24f); leaf.quadTo(0.1f, top - 0.33f, 0.17f, top - 0.25f); leaf.quadTo(0.09f, top - 0.2f, 0.02f, top - 0.24f); leaf.close()
                front.add(piece(leaf, 0xFF6CC86A.toInt()))
            }
            Hat.TIARA -> {
                val p = path()
                val y0 = top + 0.1f
                val w = 0.21f
                p.moveTo(-w, y0); p.lineTo(-w, y0 - 0.08f); p.lineTo(-w * 0.55f, y0 - 0.04f)
                p.lineTo(-w * 0.3f, y0 - 0.13f); p.lineTo(0f, y0 - 0.21f); p.lineTo(w * 0.3f, y0 - 0.13f)
                p.lineTo(w * 0.55f, y0 - 0.04f); p.lineTo(w, y0 - 0.08f); p.lineTo(w, y0); p.close()
                front.add(piece(p, 0xFFFFD45C.toInt()))
                val gem = path(); gem.addCircle(0f, y0 - 0.085f, 0.045f, Path.Direction.CW)
                front.add(piece(gem, look.hatColor))
            }
            Hat.ROSES -> {
                for (i in 0 until 5) {
                    val a = PI.toFloat() * (0.15f + 0.175f * i)
                    val x = -cos(a) * hw * 0.82f
                    val y = top + 0.13f - sin(a) * 0.15f
                    val lf = path()
                    rect.set(x - 0.06f, y - 0.025f, x + 0.06f, y + 0.025f)
                    lf.addOval(rect, Path.Direction.CW)
                    m.setRotate(30f + i * 25f, x, y); lf.transform(m)
                    front.add(piece(lf, 0xFF6CC86A.toInt(), ink = false))
                    val r = path(); r.addCircle(x, y, 0.05f, Path.Direction.CW)
                    front.add(piece(r, if (i % 2 == 0) look.hatColor else Colors.lighten(look.hatColor, 0.35f)))
                }
            }
            Hat.HELMET -> {
                val eyeY = top + g.h * g.eyeY
                val hp = path()
                cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, eyeY, top, tag = 2), hp) { hp ->
                opA.reset(); opB.reset()
                    blob(opA, 0f, 0.02f, g.w * 1.09f, g.h * 1.07f, g.kTop, g.kBot, g.sideY)
                    rect.set(-1f, top - 0.6f, 1f, eyeY - 0.1f)
                    opB.addRect(rect, Path.Direction.CW)
                    hp.op(opA, opB, Path.Op.INTERSECT)
                }
                front.add(piece(hp, look.hatColor))
                // a ridge and a plume
                val ridge = path(); rect.set(-0.03f, top - 0.04f, 0.03f, eyeY - 0.1f)
                ridge.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(ridge, Colors.darken(look.hatColor, 0.15f)))
                val plume = path()
                val sw = sin(time * 3f) * 0.02f
                plume.moveTo(0f, top - 0.02f)
                plume.quadTo(-0.05f, top - 0.24f, -0.22f + sw, top - 0.2f)
                plume.quadTo(-0.12f, top - 0.12f, 0f, top - 0.02f)
                plume.close()
                front.add(piece(plume, 0xFFE0464E.toInt()))
            }
            Hat.WHIP -> {
                // whipped cream swirl
                val ys = floatArrayOf(-0.8f, -0.9f, -0.98f)
                val rs = floatArrayOf(0.36f, 0.26f, 0.15f)
                for (i in 0 until 3) {
                    val w = path()
                    rect.set(-rs[i], ys[i] - 0.09f, rs[i], ys[i] + 0.05f)
                    w.addOval(rect, Path.Direction.CW)
                    front.add(piece(w, 0xFFFFFBF2.toInt()))
                }
                val tip = path()
                tip.moveTo(-0.05f, -1.02f); tip.quadTo(0f, -1.12f, 0.07f, -1.1f); tip.quadTo(0.04f, -1.04f, 0.05f, -1.0f); tip.close()
                front.add(piece(tip, 0xFFFFFBF2.toInt()))
            }
            Hat.EARMUFFS -> {
                for (side in intArrayOf(-1, 1)) {
                    val cup = path(); cup.addCircle(side * (g.w / 2f * 0.98f), -g.h * 0.6f, 0.095f, Path.Direction.CW)
                    front.add(piece(cup, look.hatColor))
                }
            }
            Hat.HEADBAND -> {
                val y0 = top + (if (look.species == Species.BLOCK) 0.13f else 0.1f)
                val hb = path()
                if (look.species == Species.BLOCK) {
                    rect.set(-hw - 0.01f, y0, hw + 0.01f, y0 + 0.08f); hb.addRect(rect, Path.Direction.CW)
                } else cachedOp(opKey(g.w, g.h, g.kTop, g.kBot, g.sideY, y0, tag = 320), hb) { h ->
                    opA.reset(); opB.reset()
                    blob(opA, 0f, 0.015f, g.w * 1.04f, g.h * 1.03f, g.kTop, g.kBot, g.sideY)
                    rect.set(-2f, y0, 2f, y0 + 0.085f); opB.addRect(rect, Path.Direction.CW)
                    h.op(opA, opB, Path.Op.INTERSECT)
                }
                front.add(piece(hb, look.hatColor))
            }
            Hat.CHEF -> {
                for ((x, y, r) in listOf(Triple(-0.13f, top - 0.14f, 0.13f), Triple(0.13f, top - 0.14f, 0.13f), Triple(0f, top - 0.22f, 0.15f))) {
                    val puff = path(); puff.addCircle(x, y, r, Path.Direction.CW)
                    front.add(piece(puff, look.hatColor))
                }
                val band = path(); rect.set(-hw * 0.62f, top - 0.08f, hw * 0.62f, top + 0.08f)
                band.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                front.add(piece(band, look.hatColor))
            }
            Hat.CAP -> {
                // a peaked dress cap: wide crown, dark band, shiny visor, gold badge
                val crown = path(); rect.set(-hw * 0.88f, top - 0.15f, hw * 0.88f, top + 0.04f)
                crown.addOval(rect, Path.Direction.CW)
                front.add(piece(crown, look.hatColor))
                val band = path(); rect.set(-hw * 0.66f, top - 0.04f, hw * 0.66f, top + 0.09f)
                band.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(band, Colors.darken(look.hatColor, 0.45f)))
                val visor = path(); rect.set(-hw * 0.62f, top + 0.04f, hw * 0.62f, top + 0.15f)
                visor.addArc(rect, 0f, 180f); visor.close()
                front.add(piece(visor, 0xFF2B2235.toInt()))
                val badge = path(); star(badge, 0f, top - 0.04f, 0.05f)
                front.add(piece(badge, 0xFFFFC93C.toInt()))
            }
            Hat.HARDHAT -> {
                val dome = path(); rect.set(-hw * 0.8f, top - 0.16f, hw * 0.8f, top + 0.2f)
                dome.addArc(rect, 180f, 180f); dome.close()
                front.add(piece(dome, look.hatColor))
                val brim = path(); rect.set(-hw * 0.98f, top - 0.0f, hw * 0.98f, top + 0.065f)
                brim.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(brim, look.hatColor))
                val ridge = path(); rect.set(-0.035f, top - 0.16f, 0.035f, top + 0.0f)
                ridge.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(ridge, Colors.darken(look.hatColor, 0.12f)))
            }
            Hat.SPACE -> {
                // a space suit hood with a ring round the face, and a little antenna light
                buildHood(look, g, look.hatColor, 0xFFB9C3D3.toInt(), 0xFFFF8A3D.toInt(), front, shoulders = true)
                val stalk = path(); rect.set(-0.015f, top - 0.2f, 0.015f, top - 0.02f)
                stalk.addRect(rect, Path.Direction.CW)
                front.add(piece(stalk, 0xFFB9C3D3.toInt()))
                val bulb = path(); bulb.addCircle(0f, top - 0.22f, 0.04f, Path.Direction.CW)
                front.add(piece(bulb, if (sin(time * 4f) > 0f) 0xFFFF5A6E.toInt() else 0xFFFFB3BE.toInt()))
            }
            Hat.KUFI -> {
                val k = path(); rect.set(-hw * 0.64f, top - 0.1f, hw * 0.64f, top + 0.1f)
                k.addRoundRect(rect, 0.06f, 0.06f, Path.Direction.CW)
                front.add(piece(k, look.hatColor))
            }
            Hat.GELE -> {
                // a tall pleated wrap that fans out above the head
                val gw = path()
                gw.moveTo(-hw * 0.86f, top + 0.12f)
                gw.quadTo(-hw * 1.2f, top - 0.12f, -hw * 0.95f, top - 0.3f)
                gw.quadTo(-hw * 0.5f, top - 0.42f, 0f, top - 0.36f)
                gw.quadTo(hw * 0.5f, top - 0.46f, hw * 1.02f, top - 0.32f)
                gw.quadTo(hw * 1.24f, top - 0.1f, hw * 0.86f, top + 0.12f)
                gw.quadTo(0f, top + 0.02f, -hw * 0.86f, top + 0.12f)
                gw.close()
                front.add(piece(gw, look.hatColor))
            }
            Hat.FLOWER_CROWN -> {
                // a ring of flowers over the top of the head (Adey Abeba, if yellow)
                val n = 5
                for (i in 0 until n) {
                    val a = PI.toFloat() * (1.12f + 0.76f * i / (n - 1))
                    val cx = cos(a) * hw * 0.86f
                    val cy = top + 0.24f + sin(a) * 0.27f
                    if (i % 2 == 0) {
                        val lf = path(); rect.set(cx - 0.02f, cy - 0.11f, cx + 0.04f, cy - 0.02f); lf.addOval(rect, Path.Direction.CW)
                        front.add(piece(lf, 0xFF5EA35A.toInt()))
                    }
                    // one merged flower shape, so it gets one clean outline instead of a knot of circles
                    val pt = path()
                    cachedOp(opKey(cx, cy, tag = 330), pt) { fl ->
                        for (k in 0 until 5) {
                            val b = k * 2f * PI.toFloat() / 5f - PI.toFloat() / 2f
                            opA.reset(); opA.addCircle(cx + cos(b) * 0.04f, cy + sin(b) * 0.04f, 0.036f, Path.Direction.CW)
                            if (k == 0) fl.set(opA) else fl.op(opA, Path.Op.UNION)
                        }
                    }
                    front.add(piece(pt, look.hatColor))
                    val ctr = path(); ctr.addCircle(cx, cy, 0.022f, Path.Direction.CW)
                    front.add(piece(ctr, 0xFFC2701E.toInt(), ink = false))
                }
            }
            Hat.BUCKET -> {
                // a soft bucket hat: a rounded crown, a floppy brim, a darker band
                val crown = path(); rect.set(-hw * 0.7f, top - 0.2f, hw * 0.7f, top + 0.14f)
                crown.addRoundRect(rect, 0.12f, 0.12f, Path.Direction.CW)
                front.add(piece(crown, look.hatColor))
                val band = path(); rect.set(-hw * 0.7f, top + 0.02f, hw * 0.7f, top + 0.08f); band.addRect(rect, Path.Direction.CW)
                front.add(piece(band, Colors.darken(look.hatColor, 0.22f), ink = false))
                val brim = path()
                brim.moveTo(-hw * 1.04f, top + 0.15f); brim.quadTo(0f, top + 0.04f, hw * 1.04f, top + 0.15f)
                brim.quadTo(hw * 0.9f, top + 0.24f, 0f, top + 0.21f); brim.quadTo(-hw * 0.9f, top + 0.24f, -hw * 1.04f, top + 0.15f)
                brim.close()
                front.add(piece(brim, Colors.darken(look.hatColor, 0.06f)))
            }
            Hat.BERET -> {
                // a flat round beret, tipped to one side, with a little stalk
                m.setRotate(-10f, 0f, top)
                val b = path(); rect.set(-hw * 0.98f, top - 0.15f, hw * 0.86f, top + 0.08f); b.addOval(rect, Path.Direction.CW); b.transform(m)
                front.add(piece(b, look.hatColor))
                val nub = path(); rect.set(-0.02f, top - 0.21f, 0.03f, top - 0.13f); nub.addRoundRect(rect, 0.02f, 0.02f, Path.Direction.CW); nub.transform(m)
                front.add(piece(nub, Colors.darken(look.hatColor, 0.2f)))
            }
            Hat.TOP_HAT -> {
                val tube = path(); rect.set(-hw * 0.5f, top - 0.36f, hw * 0.5f, top + 0.05f); tube.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(tube, look.hatColor))
                val band = path(); rect.set(-hw * 0.5f, top - 0.07f, hw * 0.5f, top + 0.0f); band.addRect(rect, Path.Direction.CW)
                front.add(piece(band, if (Colors.luminance(look.hatColor) < 0.3f) 0xFFE2465F.toInt() else Colors.darken(look.hatColor, 0.35f), ink = false))
                val brim = path(); rect.set(-hw * 0.84f, top + 0.0f, hw * 0.84f, top + 0.08f); brim.addRoundRect(rect, 0.04f, 0.04f, Path.Direction.CW)
                front.add(piece(brim, look.hatColor))
            }
            Hat.STRAW -> {
                // a wide straw sun hat; the ribbon takes the colour
                val straw = 0xFFF2D58A.toInt()
                val brim = path(); rect.set(-hw * 1.18f, top - 0.02f, hw * 1.18f, top + 0.15f); brim.addOval(rect, Path.Direction.CW)
                front.add(piece(brim, straw))
                val crown = path(); rect.set(-hw * 0.6f, top - 0.22f, hw * 0.6f, top + 0.12f); crown.addArc(rect, 180f, 180f); crown.close()
                front.add(piece(crown, straw))
                val rib = path(); rect.set(-hw * 0.6f, top - 0.03f, hw * 0.6f, top + 0.03f); rib.addRect(rect, Path.Direction.CW)
                front.add(piece(rib, look.hatColor, ink = false))
            }
            Hat.HALO -> {
                // a ring floating over the head, bobbing gently
                val y = top - 0.17f + sin(time * 2.2f) * 0.015f
                val ring = path(); rect.set(-hw * 0.56f, y - 0.055f, hw * 0.56f, y + 0.055f); ring.addOval(rect, Path.Direction.CW)
                val hole = path(); rect.set(-hw * 0.4f, y - 0.025f, hw * 0.4f, y + 0.025f); hole.addOval(rect, Path.Direction.CW)
                ring.op(hole, Path.Op.DIFFERENCE)
                front.add(piece(ring, look.hatColor))
            }
            Hat.BUNNY_EARS -> {
                // a headband with two tall bunny ears
                for (s in intArrayOf(-1, 1)) {
                    m.setRotate(s * 14f); m.postTranslate(s * hw * 0.34f, top + 0.05f)
                    val e = path(); rect.set(-0.055f, -0.3f, 0.055f, 0.0f); e.addRoundRect(rect, 0.055f, 0.055f, Path.Direction.CW); e.transform(m)
                    front.add(piece(e, look.hatColor))
                    val inner = path(); rect.set(-0.024f, -0.25f, 0.024f, -0.05f); inner.addRoundRect(rect, 0.024f, 0.024f, Path.Direction.CW); inner.transform(m)
                    front.add(piece(inner, 0xFFFFC2D1.toInt(), ink = false))
                }
                val band = path(); rect.set(-hw * 0.72f, top - 0.0f, hw * 0.72f, top + 0.06f); band.addRoundRect(rect, 0.03f, 0.03f, Path.Direction.CW)
                front.add(piece(band, Colors.darken(look.hatColor, 0.12f)))
            }
            else -> return false
        }
        return true
    }

    /** Line work for the new hats and the wardrobe (fringes, ribs, bands). */
    private fun drawWearDetails(c: Canvas, look: Look, g: Geo, pose: Pose, time: Float, ink: Int) {
        val top = -g.h
        val hw = headHalf(look, g)
        when (pose.hat ?: look.hat) {
            Hat.PUMPKIN -> {
                line.color = Colors.darken(look.hatColor, 0.25f); line.strokeWidth = 0.018f
                for (x in floatArrayOf(-0.33f, 0f, 0.33f)) {
                    val r = path(); r.moveTo(x * hw * 1.5f, top - 0.19f); r.quadTo(x * hw * 2.1f, top - 0.05f, x * hw * 1.5f, top + 0.09f)
                    c.drawPath(r, line)
                }
            }
            Hat.EARMUFFS -> {
                line.color = Colors.darken(look.hatColor, 0.3f); line.strokeWidth = 0.04f
                rect.set(-g.w / 2f * 0.98f, top - 0.1f, g.w / 2f * 0.98f, top + 0.6f)
                c.drawArc(rect, 200f, 140f, false, line)
            }
            else -> {}
        }
        // chimney smoke
        if (look.species == Species.HOUSE) {
            for (k in 0 until 3) {
                val t = ((time * 0.35f + k / 3f) % 1f)
                fill.color = Colors.alpha(0xFFE7E3EC.toInt(), 0.7f * (1f - t))
                c.drawCircle(0.24f + sin(t * 5f + k) * 0.04f, -1.08f - t * 0.32f, 0.035f + t * 0.05f, fill)
            }
        }
        val eyeY = top + g.h * g.eyeY
        look.worn(Wear.SHADES)?.let { w ->
            fill.color = w.color
            for (side in intArrayOf(-1, 1)) {
                rect.set(side * g.eyeX - 0.085f, eyeY - 0.06f, side * g.eyeX + 0.085f, eyeY + 0.05f)
                c.drawRoundRect(rect, 0.035f, 0.035f, fill)
                line.color = ink; line.strokeWidth = 0.014f; c.drawRoundRect(rect, 0.035f, 0.035f, line)
            }
            line.color = ink; line.strokeWidth = 0.018f
            c.drawLine(-g.eyeX + 0.08f, eyeY - 0.03f, g.eyeX - 0.08f, eyeY - 0.03f, line)
            fill.color = 0x88FFFFFF.toInt()
            for (side in intArrayOf(-1, 1)) c.drawCircle(side * g.eyeX - 0.035f, eyeY - 0.025f, 0.016f, fill)
        }
        for (kind in arrayOf(Wear.HEART_SHADES, Wear.STAR_SHADES)) look.worn(kind)?.let { w ->
            for (side in intArrayOf(-1, 1)) {
                val lens = path()
                val cx = side * g.eyeX; val cy = eyeY - 0.005f
                if (kind == Wear.HEART_SHADES) heart(lens, cx, cy, 0.09f) else star(lens, cx, cy, 0.1f)
                fill.color = w.color; c.drawPath(lens, fill)
                line.color = ink; line.strokeWidth = 0.014f; c.drawPath(lens, line)
                fill.color = 0x88FFFFFF.toInt(); c.drawCircle(cx - 0.03f, cy - 0.025f, 0.014f, fill)
            }
            line.color = ink; line.strokeWidth = 0.016f
            c.drawLine(-g.eyeX + 0.07f, eyeY - 0.02f, g.eyeX - 0.07f, eyeY - 0.02f, line)
        }
        look.worn(Wear.BANDANA)?.let { w ->
            val ny = neckY(look, g)
            val k = path()
            k.moveTo(-g.w * 0.3f, ny + 0.005f); k.quadTo(0f, ny + 0.05f, g.w * 0.3f, ny + 0.005f)
            k.lineTo(0f, ny + 0.2f); k.close()
            fill.color = w.color; c.drawPath(k, fill)
            fill.color = w.color2
            for ((dx, dy) in listOf(-0.07f to 0.05f, 0.07f to 0.05f, 0f to 0.11f, -0.03f to 0.035f, 0.035f to 0.085f)) c.drawCircle(dx, ny + dy, 0.012f, fill)
            line.color = ink; line.strokeWidth = 0.014f; c.drawPath(k, line)
            fill.color = Colors.darken(w.color, 0.15f); c.drawCircle(g.w * 0.28f, ny + 0.01f, 0.03f, fill)
        }
        look.worn(Wear.LEI)?.let { w ->
            val ny = neckY(look, g)
            for (k in 0..8) {
                val t = k / 8f
                val x = (t - 0.5f) * g.w * 0.66f
                val y = ny + 0.02f + (1f - (2f * t - 1f) * (2f * t - 1f)) * 0.09f
                fill.color = if (k % 2 == 0) w.color else w.color2
                for (p in 0 until 4) {
                    val a = p * PI.toFloat() / 2f + k
                    c.drawCircle(x + cos(a) * 0.016f, y + sin(a) * 0.016f, 0.017f, fill)
                }
                fill.color = 0xFFFFE27A.toInt(); c.drawCircle(x, y, 0.009f, fill)
            }
        }
        look.worn(Wear.GLASSES)?.let { w ->
            line.color = w.color; line.strokeWidth = 0.016f
            for (side in intArrayOf(-1, 1)) c.drawCircle(side * g.eyeX, eyeY, 0.075f, line)
            c.drawLine(-g.eyeX + 0.072f, eyeY - 0.01f, g.eyeX - 0.072f, eyeY - 0.01f, line)
        }
        look.worn(Wear.CHAIN)?.let { w ->
            val ny = neckY(look, g)
            fill.color = w.color
            for (k in 0..8) {
                val t = k / 8f
                val x = (t - 0.5f) * g.w * 0.62f
                val y = ny + 0.01f + (1f - (2f * t - 1f) * (2f * t - 1f)) * 0.1f
                c.drawCircle(x, y, 0.017f, fill)
            }
            c.drawCircle(0f, ny + 0.14f, 0.038f, fill)
            line.color = Colors.darken(w.color, 0.3f); line.strokeWidth = 0.01f; c.drawCircle(0f, ny + 0.14f, 0.038f, line)
            fill.color = 0xAAFFFFFF.toInt(); c.drawCircle(-0.012f, ny + 0.128f, 0.01f, fill)
        }
        look.worn(Wear.GABI)?.let { w ->
            val ny = neckY(look, g)
            line.color = Colors.darken(w.color, 0.12f); line.strokeWidth = 0.014f
            for (x in floatArrayOf(-0.28f, -0.17f, 0.2f, 0.3f)) c.drawLine(x, ny + 0.02f, x * 1.12f, ny + 0.19f, line)
        }
        look.worn(Wear.SCARF)?.let { w ->
            // fringe on the scarf's tail
            val ny = neckY(look, g)
            val sway = sin(time * 2.6f) * 3f + pose.wind * 18f
            c.save(); c.translate(g.w / 2f * 0.42f, ny + 0.06f); c.rotate(-8f + sway)
            line.color = Colors.darken(w.color, 0.15f); line.strokeWidth = 0.016f
            for (x in floatArrayOf(-0.035f, 0f, 0.035f)) c.drawLine(x, 0.24f, x, 0.29f, line)
            c.restore()
        }
        @Suppress("UNUSED_VARIABLE") val unused = ink
    }

}
