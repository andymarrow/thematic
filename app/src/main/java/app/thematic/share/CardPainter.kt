package app.thematic.share

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import app.thematic.character.CharacterRenderer
import app.thematic.character.Colors
import app.thematic.character.Eyes
import app.thematic.character.Member
import app.thematic.character.Mouth
import app.thematic.character.Pack
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.character.Pose
import app.thematic.character.Prop
import app.thematic.core.Memory
import app.thematic.engine.Engine
import app.thematic.engine.Portrait
import app.thematic.engine.Together
import app.thematic.engine.TogetherPainter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** The two shapes people post in: a full-screen story and a tall feed post. */
enum class CardSize(val w: Int, val h: Int, val label: String) {
    STORY(1080, 1920, "Story"),
    POST(1080, 1350, "Post"),
}

/** Something worth celebrating. */
enum class Win { STREAK, LEVEL, BEST_FRIENDS }

/** Everything that can be shared, as a picture. */
sealed class ShareCard {
    /** A short file name, no spaces. */
    abstract val file: String

    /** One floof as a numbered collectible card. [soul]: the result of "find your soul floof". */
    data class Character(val member: Member, val level: Int = 1, val days: Int = 1, val soul: Boolean = false) : ShareCard() {
        override val file get() = "floofs-${member.name}"
    }

    /** Two friends caught doing something together, as a polaroid. */
    data class Moment(val a: Member, val b: Member, val kind: Together, val text: String, val time: Long) : ShareCard() {
        override val file get() = "floofs-${a.name}-${b.name}"
    }

    /** A streak, a level, a best friend: a rosette with the floof who earned it. */
    data class Achievement(val win: Win, val value: Int, val member: Member, val other: Member? = null, val time: Long) : ShareCard() {
        override val file get() = "floofs-${win.name.lowercase()}-$value"
    }

    /** Someone's collection: their name, how many they've found, and their six best. [best] pairs each
     *  creature with its tier's colour; [tiers] counts what they have of each tier, commonest first. */
    data class Collection(val handle: String, val best: List<Pair<Member, Int>>, val found: Int, val total: Int, val tiers: List<Pair<String, Int>>, val colors: List<Int>) : ShareCard() {
        override val file get() = "floofs-$handle"
    }

    /** One of a floof's memories, as a polaroid. */
    data class Keepsake(val member: Member, val memory: Memory, val time: Long) : ShareCard() {
        override val file get() = "floofs-${member.name}-${memory.id}"
    }
}

/** The app's own fonts, loaded once by whoever paints. */
class CardFonts(val display: Typeface, val displayMedium: Typeface, val body: Typeface, val bold: Typeface) {
    companion object {
        val fallback = CardFonts(
            Typeface.create(Typeface.DEFAULT, Typeface.BOLD), Typeface.DEFAULT,
            Typeface.DEFAULT, Typeface.create(Typeface.DEFAULT, Typeface.BOLD),
        )
    }
}

/**
 * Paints share cards. Flat colour, real paper grain, one accent per card, the characters drawn
 * fresh at full size (never a blown-up screenshot), and a small "floofs" mark. Nothing glows.
 */
class CardPainter(private val fonts: CardFonts = CardFonts.fallback) {
    private val rr = CharacterRenderer()
    private val things = TogetherPainter()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val r = RectF()

    fun paint(card: ShareCard, size: CardSize): Bitmap {
        val bmp = Bitmap.createBitmap(size.w, size.h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        when (card) {
            is ShareCard.Character -> character(c, card, size)
            is ShareCard.Moment -> polaroid(c, size, pal(card.a), pal(card.b), card.time, card.kind.label, card.text, "${card.a.name} & ${card.b.name}") { cr ->
                pair(c, card.a, card.b, card.kind, cr)
            }
            is ShareCard.Keepsake -> polaroid(c, size, pal(card.member), pal(card.member), card.time, card.memory.title, card.memory.told(card.member.name), card.member.name) { cr ->
                val img = Portrait.snap(
                    card.member, cr.width().toInt(), cr.height().toInt(), card.memory.act, card.memory.prop,
                    chub = if (card.memory.id == "chubby") 0.7f else 0f, fill = 0.66f, typeface = fonts.display,
                )
                c.drawBitmap(img, cr.left, cr.top + cr.height() * 0.02f, null)
            }
            is ShareCard.Achievement -> achievement(c, card, size)
            is ShareCard.Collection -> collection(c, card, size)
        }
        grain(c, size)
        return bmp
    }

    // ------------------------------------------------------------------ colour

    private class Pal(val bg: Int, val accent: Int, val deep: Int, val window: Int)

    // a creature from a box keeps its own colours on cards (see the tier styling), not a stand-in pack
    private fun packOf(m: Member): Pack? = Packs.packOf(m.id)?.takeIf { it.members.isNotEmpty() }

    private fun pal(m: Member): Pal {
        val p = packOf(m)
        val glow = p?.glow ?: 0xFFE0866A.toInt()
        val card = p?.color ?: 0xFFF3E3D3.toInt()
        val bg = if (Colors.luminance(card) > 0.62f) card else Colors.mix(glow, PAPER, 0.8f)
        val deep = Colors.mix(glow, INK, 0.3f)
        return Pal(bg, glow, deep, Colors.mix(bg, glow, 0.12f))
    }

    // ------------------------------------------------------------------ character card

    private fun character(c: Canvas, card: ShareCard.Character, size: CardSize) {
        val m = card.member
        val p = pal(m)
        c.drawColor(p.bg)
        val story = size == CardSize.STORY
        // the card itself is laid out once at 900×1340 and scaled into the format
        val cw = 900f; val ch = 1340f
        val scale = if (story) 1f else 1220f / ch
        val left = (size.w - cw * scale) / 2f
        val top = if (story) 330f else (size.h - ch * scale) / 2f
        if (story) {
            text(c, if (card.soul) "MY SOUL FLOOF" else "MEET MY FLOOF", size.w / 2f, 200f, fonts.bold, 30f, alpha(INK, 0.55f), spacing = 0.22f)
            text(c, if (card.soul) "It's ${m.name}." else "This is ${m.name}.", size.w / 2f, 282f, fonts.display, 68f, INK)
        }
        c.save()
        c.translate(left, top)
        c.scale(scale, scale)
        shadow(c, RectF(0f, 0f, cw, ch), 56f)
        fill.color = p.accent
        r.set(0f, 0f, cw, ch); c.drawRoundRect(r, 56f, 56f, fill)
        // inner panel
        val pr = RectF(26f, 26f, cw - 26f, ch - 26f)
        fill.color = CREAM; c.drawRoundRect(pr, 34f, 34f, fill)
        // top line: number and pack
        val (no, total) = number(m)
        text(c, "No. %03d".format(no), pr.left + 40f, pr.top + 64f, fonts.bold, 26f, alpha(INK, 0.55f), align = Paint.Align.LEFT, spacing = 0.12f)
        text(c, (packOf(m)?.name ?: "Floofs").uppercase(), pr.right - 40f, pr.top + 64f, fonts.bold, 26f, p.deep, align = Paint.Align.RIGHT, spacing = 0.16f)
        // the art window
        val win = RectF(pr.left + 34f, pr.top + 96f, pr.right - 34f, pr.top + 96f + 610f)
        fill.color = p.window; c.drawRoundRect(win, 26f, 26f, fill)
        c.save()
        path.reset(); path.addRoundRect(win, 26f, 26f, Path.Direction.CW); c.clipPath(path)
        halftone(c, win, Colors.mix(p.window, p.accent, 0.22f))
        // a soft floor band under their feet
        fill.color = Colors.mix(p.window, p.accent, 0.14f)
        c.drawRect(win.left, win.bottom - 118f, win.right, win.bottom, fill)
        drawMember(c, m, portraitPose(m), win.centerX(), win.bottom - 70f, 440f, 600f)
        c.restore()
        // personality, pinned to the window's corner like a sticker
        pill(c, m.personality.label, win.left + 28f, win.bottom - 30f, p.accent, onAccent(p.accent))
        // name and kind
        var y = win.bottom + 108f
        text(c, m.name, pr.left + 40f, y, fonts.display, fit(m.name, fonts.display, 96f, pr.width() - 260f), INK, align = Paint.Align.LEFT)
        level(c, card.level, pr.right - 40f, y - 34f, p)
        y += 52f
        text(c, kindLine(m), pr.left + 42f, y, fonts.bold, 32f, alpha(INK, 0.6f), align = Paint.Align.LEFT)
        // three little meters, in paws
        y += 40f
        line.color = alpha(INK, 0.12f); line.strokeWidth = 3f
        c.drawLine(pr.left + 40f, y, pr.right - 40f, y, line)
        y += 58f
        for ((label, v) in stats(m)) {
            text(c, label, pr.left + 42f, y, fonts.bold, 34f, INK, align = Paint.Align.LEFT)
            for (i in 0 until 5) paw(c, pr.right - 64f - (4 - i) * 62f, y - 12f, 22f, if (i < v) p.accent else alpha(INK, 0.1f))
            y += 57f
        }
        // their line, in their own words
        wrap(c, "“${m.bio}”", pr.left + 40f, y - 30f, pr.width() - 80f, fonts.displayMedium, 32f, alpha(INK, 0.78f), 2, Layout.Alignment.ALIGN_NORMAL)
        // footer
        val fy = pr.bottom - 38f
        mark(c, pr.left + 40f, fy, 38f, p.deep, Paint.Align.LEFT)
        val together = if (card.days <= 1) "New friend" else "${card.days} days together"
        text(c, together, pr.right - 40f, fy, fonts.bold, 26f, alpha(INK, 0.5f), align = Paint.Align.RIGHT)
        c.restore()
        if (story) text(c, "1 of $total to collect in Floofs", size.w / 2f, top + ch + 132f, fonts.bold, 30f, alpha(INK, 0.5f), spacing = 0.04f)
    }

    // ------------------------------------------------------------------ a collection

    private fun collection(c: Canvas, card: ShareCard.Collection, size: CardSize) {
        val accent = card.best.firstOrNull()?.second ?: 0xFF9C8F82.toInt()
        c.drawColor(Colors.mix(accent, PAPER, 0.86f))
        val story = size == CardSize.STORY
        val cw = 900f; val ch = 1340f
        val scale = if (story) 1f else 1220f / ch
        val left = (size.w - cw * scale) / 2f
        val top = if (story) 330f else (size.h - ch * scale) / 2f
        if (story) {
            text(c, "MY COLLECTION", size.w / 2f, 200f, fonts.bold, 30f, alpha(INK, 0.55f), spacing = 0.22f)
            text(c, "${card.found} of ${card.total} found", size.w / 2f, 282f, fonts.display, 68f, INK)
        }
        c.save()
        c.translate(left, top)
        c.scale(scale, scale)
        fill.color = accent
        r.set(0f, 0f, cw, ch); c.drawRoundRect(r, 56f, 56f, fill)
        val pr = RectF(26f, 26f, cw - 26f, ch - 26f)
        fill.color = CREAM; c.drawRoundRect(pr, 34f, 34f, fill)
        // who, and how far along
        text(c, "@${card.handle}", pr.left + 40f, pr.top + 104f, fonts.display, fit("@${card.handle}", fonts.display, 76f, pr.width() - 300f), INK, align = Paint.Align.LEFT)
        text(c, "${card.found}/${card.total}", pr.right - 40f, pr.top + 100f, fonts.display, 56f, alpha(INK, 0.5f), align = Paint.Align.RIGHT)
        // the six best, two rows of three
        val gx = pr.left + 34f; val gy = pr.top + 150f
        val gap = 18f
        val tw = (pr.width() - 68f - gap * 2) / 3f; val th = 404f
        for (i in 0 until 6) {
            val col = i % 3; val row = i / 3
            val box = RectF(gx + col * (tw + gap), gy + row * (th + gap), gx + col * (tw + gap) + tw, gy + row * (th + gap) + th)
            val got = card.best.getOrNull(i)
            fill.color = if (got != null) Colors.mix(got.second, CREAM, 0.84f) else alpha(INK, 0.04f)
            c.drawRoundRect(box, 26f, 26f, fill)
            if (got == null) continue
            val (m, tc) = got
            drawMember(c, m, Pose().apply { blush = 0.8f; eyes = Eyes.HAPPY; mouth = Mouth.SMILE }, box.centerX(), box.bottom - 74f, 250f, tw - 36f, dressed = false)
            text(c, m.name, box.centerX(), box.bottom - 24f, fonts.bold, fit(m.name, fonts.bold, 32f, tw - 30f), INK)
            fill.color = tc; c.drawCircle(box.left + 26f, box.top + 26f, 9f, fill)
        }
        // how many of each
        var y = gy + th * 2 + gap + 96f
        line.color = alpha(INK, 0.12f); line.strokeWidth = 3f
        c.drawLine(pr.left + 40f, y - 66f, pr.right - 40f, y - 66f, line)
        val cols = card.tiers.size.coerceAtLeast(1)
        val colW = (pr.width() - 80f) / cols
        card.tiers.forEachIndexed { i, (label, n) ->
            val cx = pr.left + 40f + colW * (i + 0.5f)
            text(c, "$n", cx, y, fonts.display, 64f, card.colors.getOrElse(i) { INK })
            text(c, label.uppercase(), cx, y + 44f, fonts.bold, 24f, alpha(INK, 0.55f), spacing = 0.12f)
        }
        y += 44f
        val fy = pr.bottom - 38f
        mark(c, pr.left + 40f, fy, 38f, Colors.mix(accent, INK, 0.3f), Paint.Align.LEFT)
        text(c, "${card.total} to find", pr.right - 40f, fy, fonts.bold, 26f, alpha(INK, 0.5f), align = Paint.Align.RIGHT)
        c.restore()
    }

    private fun number(m: Member): Pair<Int, Int> {
        var i = 0; var at = 0
        for (p in Packs.all) for (x in p.members) { i++; if (x.id == m.id) at = i }
        return at to i
    }

    private fun kindLine(m: Member): String {
        val b = m.look.breed
        val what = b?.name ?: m.look.species.label
        return "$what  ·  ${m.personality.label}"
    }

    /** Cuddles, chaos and naps, out of five: from who they are. */
    private fun stats(m: Member): List<Pair<String, Int>> {
        val (cud, chaos, naps) = when (m.personality) {
            Personality.SWEET -> Triple(5, 1, 3)
            Personality.PLAYFUL -> Triple(4, 4, 2)
            Personality.SLEEPY -> Triple(4, 1, 5)
            Personality.CURIOUS -> Triple(3, 3, 2)
            Personality.SHY -> Triple(3, 1, 3)
            Personality.ENERGETIC -> Triple(3, 5, 1)
            Personality.GRUMPY -> Triple(2, 3, 4)
        }
        return listOf("Cuddles" to cud, "Chaos" to chaos, "Naps" to naps)
    }

    private fun portraitPose(m: Member): Pose = Pose().apply {
        blush = 0.8f
        when (m.personality) {
            Personality.SWEET -> { eyes = Eyes.HAPPY; mouth = Mouth.BIG; blush = 1f }
            Personality.PLAYFUL -> { eyes = Eyes.SPARKLE; mouth = Mouth.TONGUE; armR = 140f }
            Personality.SLEEPY -> { eyes = Eyes.CLOSED; mouth = Mouth.CAT; legsHidden = m.look.breed != null }
            Personality.CURIOUS -> { eyes = Eyes.SPARKLE; mouth = Mouth.CAT; lookX = 0.6f; lookY = -0.3f }
            Personality.SHY -> { eyes = Eyes.OPEN; mouth = Mouth.SMILE; blush = 1f; lookX = -0.6f; lookY = 0.3f }
            Personality.ENERGETIC -> { eyes = Eyes.STAR; mouth = Mouth.BIG; armL = 160f; armR = 160f }
            Personality.GRUMPY -> { eyes = Eyes.TIRED; mouth = Mouth.FLAT; blush = 0.3f }
        }
    }

    private fun level(c: Canvas, lv: Int, right: Float, cy: Float, p: Pal) {
        val s = "LV $lv"
        tp.typeface = fonts.bold; tp.textSize = 30f; tp.letterSpacing = 0.1f
        val w = tp.measureText(s) + 44f
        r.set(right - w, cy - 30f, right, cy + 30f)
        line.color = p.deep; line.strokeWidth = 4f
        c.drawRoundRect(r, 30f, 30f, line)
        text(c, s, r.centerX(), cy + 11f, fonts.bold, 30f, p.deep, spacing = 0.1f)
    }

    // ------------------------------------------------------------------ polaroids

    private fun polaroid(c: Canvas, size: CardSize, pa: Pal, pb: Pal, time: Long, title: String, caption: String, names: String, art: (RectF) -> Unit) {
        val story = size == CardSize.STORY
        c.drawColor(pa.bg)
        val date = SimpleDateFormat("EEEE  ·  d MMM", Locale.getDefault()).format(Date(time)).uppercase()
        val pw = 900f; val ph = 1130f
        val scale = if (story) 1f else 0.84f
        val cx = size.w / 2f
        val top = if (story) 440f else 218f
        text(c, date, cx, if (story) 236f else 88f, fonts.bold, 30f, alpha(INK, 0.55f), spacing = 0.2f)
        text(c, title, cx, if (story) 330f else 168f, fonts.display, if (story) 80f else 66f, INK)
        c.save()
        c.translate(cx, top + ph * scale / 2f)
        c.scale(scale, scale)
        c.rotate(-2.2f)
        c.translate(-pw / 2f, -ph / 2f)
        shadow(c, RectF(0f, 0f, pw, ph), 10f)
        fill.color = 0xFFFFFDF8.toInt()
        r.set(0f, 0f, pw, ph); c.drawRoundRect(r, 10f, 10f, fill)
        val photo = RectF(46f, 46f, pw - 46f, 46f + 808f)
        // a little room: wall, floor, a window with the day outside
        c.save()
        c.clipRect(photo)
        fill.color = Colors.mix(pa.window, pb.window, 0.5f); c.drawRect(photo, fill)
        val floorY = photo.top + photo.height() * 0.7f
        fill.color = Colors.mix(Colors.mix(pa.accent, pb.accent, 0.5f), PAPER, 0.55f)
        c.drawRect(photo.left, floorY, photo.right, photo.bottom, fill)
        line.color = alpha(INK, 0.08f); line.strokeWidth = 4f
        c.drawLine(photo.left, floorY, photo.right, floorY, line)
        window(c, photo.left + photo.width() * 0.08f, photo.top + photo.height() * 0.08f, photo.width() * 0.22f, photo.height() * 0.28f, Colors.mix(pa.window, 0xFFFFFFFF.toInt(), 0.5f))
        art(RectF(photo.left, photo.top + photo.height() * 0.04f, photo.right, photo.bottom - photo.height() * 0.07f))
        c.restore()
        // the caption, written on the white
        wrap(c, caption, pw / 2f - 370f, photo.bottom + 50f, 740f, fonts.displayMedium, 42f, INK, 2, Layout.Alignment.ALIGN_CENTER)
        text(c, names.uppercase(), pw / 2f, ph - 50f, fonts.bold, 26f, alpha(INK, 0.45f), spacing = 0.18f)
        // a strip of tape holding it up
        tape(c, pw / 2f, -6f, 250f, 64f, pa.accent)
        c.restore()
        mark(c, cx, size.h - if (story) 130f else 44f, if (story) 50f else 40f, pa.deep, Paint.Align.CENTER)
    }

    private fun window(c: Canvas, x: Float, y: Float, w: Float, h: Float, sky: Int) {
        r.set(x, y, x + w, y + h)
        fill.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(r, 14f, 14f, fill)
        r.inset(12f, 12f)
        fill.color = sky; c.drawRoundRect(r, 6f, 6f, fill)
        line.color = 0xFFFFFFFF.toInt(); line.strokeWidth = 10f
        c.drawLine(r.centerX(), r.top, r.centerX(), r.bottom, line)
        c.drawLine(r.left, r.centerY(), r.right, r.centerY(), line)
        // the sill
        fill.color = 0xFFFFFFFF.toInt()
        r.set(x - 14f, y + h - 6f, x + w + 14f, y + h + 12f); c.drawRoundRect(r, 6f, 6f, fill)
    }

    private fun tape(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, col: Int) {
        c.save()
        c.rotate(3.5f, cx, cy)
        path.reset()
        val l = cx - w / 2f; val rt = cx + w / 2f
        path.moveTo(l, cy - h / 2f)
        path.lineTo(rt, cy - h / 2f)
        // torn ends
        var yy = cy - h / 2f
        var k = 0
        while (yy < cy + h / 2f) { yy += h / 6f; path.lineTo(rt + if (k % 2 == 0) -8f else 0f, min(yy, cy + h / 2f)); k++ }
        path.lineTo(l, cy + h / 2f)
        yy = cy + h / 2f; k = 0
        while (yy > cy - h / 2f) { yy -= h / 6f; path.lineTo(l + if (k % 2 == 0) 8f else 0f, max(yy, cy - h / 2f)); k++ }
        path.close()
        fill.color = alpha(Colors.mix(col, PAPER, 0.35f), 0.82f)
        c.drawPath(path, fill)
        c.restore()
    }

    // ------------------------------------------------------------------ two friends together

    private fun pair(c: Canvas, a: Member, b: Member, kind: Together, box: RectF) {
        val floor = box.bottom - box.height() * 0.05f
        val h = box.height() * 0.5f
        val cx = box.centerX()
        val pa = Pose().apply { facing = 1f; blush = 0.9f }
        val pb = Pose().apply { facing = -1f; blush = 0.9f }
        var gap = h * 0.5f
        var hearts = false
        when (kind) {
            Together.HUG -> {
                gap = h * 0.3f
                pa.tilt = 9f; pb.tilt = -9f
                pa.armR = 118f; pb.armL = 118f; pa.armL = 30f; pb.armR = 30f
                pa.eyes = Eyes.HAPPY; pb.eyes = Eyes.HAPPY; pa.mouth = Mouth.CAT; pb.mouth = Mouth.CAT
                pa.blush = 1f; pb.blush = 1f
                hearts = true
            }
            Together.SCUFFLE -> {
                // a dust cloud with paws flying, and both heads popping out of the top
                val col = { m: Member -> Engine.dress(m).body }
                val cy = floor - h * 0.4f
                pa.eyes = Eyes.ANGRY; pa.mouth = Mouth.OPEN
                pb.eyes = Eyes.WIDE; pb.mouth = Mouth.BIG
                pa.armL = 150f; pb.armR = 150f
                val pop = { m: Member, p: Pose, x: Float, lean: Float ->
                    c.save(); c.rotate(lean, x, floor - h * 0.44f)
                    drawMember(c, m, p, x, floor - h * 0.44f, h * 0.9f, h * 0.9f, 0)
                    c.restore()
                }
                pop(b, pb, cx + h * 0.27f, 18f)
                pop(a, pa, cx - h * 0.27f, -18f)
                things.cloud(c, cx, cy, h * 1.12f, 1.7f, col(a), col(b))
                sparkle(c, cx - h * 0.86f, floor - h * 0.8f, h * 0.08f, 0xFFF2C14E.toInt())
                sparkle(c, cx + h * 0.88f, floor - h * 0.6f, h * 0.06f, 0xFFF2C14E.toInt())
                text(c, "!", cx, floor - h * 1.3f, fonts.display, h * 0.2f, INK)
                return
            }
            Together.NAP -> {
                gap = h * 0.3f
                pa.legsHidden = true; pb.legsHidden = true
                pa.eyes = Eyes.CLOSED; pb.eyes = Eyes.CLOSED; pa.mouth = Mouth.CAT; pb.mouth = Mouth.CAT
                pa.tilt = 7f; pb.tilt = -7f
                text(c, "z", cx + h * 0.28f, floor - h * 1.02f, fonts.display, h * 0.12f, alpha(INK, 0.5f))
                text(c, "z", cx + h * 0.4f, floor - h * 1.16f, fonts.display, h * 0.16f, alpha(INK, 0.6f))
            }
            Together.HIGHFIVE -> {
                gap = h * 0.36f
                pa.armR = 150f; pb.armL = 150f
                pa.eyes = Eyes.HAPPY; pb.eyes = Eyes.HAPPY; pa.mouth = Mouth.BIG; pb.mouth = Mouth.BIG
                pa.tilt = 5f; pb.tilt = -5f
                sparkle(c, cx, floor - h * 1.12f, h * 0.1f, 0xFFF2C14E.toInt())
            }
            Together.DANCE -> {
                pa.armL = 160f; pa.armR = 120f; pb.armR = 160f; pb.armL = 120f
                pa.tilt = -8f; pb.tilt = 8f
                pa.eyes = Eyes.HAPPY; pb.eyes = Eyes.SPARKLE; pa.mouth = Mouth.BIG; pb.mouth = Mouth.TONGUE
                note(c, cx - h * 0.05f, floor - h * 1.08f, h * 0.1f)
                note(c, cx + h * 0.16f, floor - h * 0.92f, h * 0.075f)
            }
            Together.FOOTBALL -> {
                gap = h * 0.62f
                pa.walk = 1.1f; pa.walkAmt = 1f; pa.eyes = Eyes.SPARKLE; pa.mouth = Mouth.BIG
                pb.eyes = Eyes.WIDE; pb.mouth = Mouth.OPEN; pb.armL = 120f; pb.armR = 120f
                things.ball(c, cx, floor - h * 0.5f, h * 0.11f, 0.6f, floor)
                line.color = alpha(INK, 0.25f); line.strokeWidth = h * 0.018f
                for (i in 0..2) c.drawLine(cx - h * 0.3f, floor - h * (0.42f + i * 0.08f), cx - h * 0.16f, floor - h * (0.44f + i * 0.08f), line)
            }
            Together.COOK -> {
                gap = h * 0.55f
                things.pot(c, cx, floor, h * 0.8f, 0.4f, spoon = true, soup = 0xFFF0A040.toInt())
                pa.eyes = Eyes.HAPPY; pa.mouth = Mouth.OPEN; pb.eyes = Eyes.SPARKLE; pb.mouth = Mouth.NOM
                steam(c, cx, floor - h * 0.42f, h)
            }
            Together.COFFEE -> {
                gap = h * 0.38f
                pa.prop = Prop.COFFEE; pb.prop = Prop.COFFEE
                pa.holding = true; pb.holding = true; pa.armL = -72f; pa.armR = -72f; pb.armL = -72f; pb.armR = -72f
                pa.eyes = Eyes.HAPPY; pb.eyes = Eyes.CLOSED; pa.mouth = Mouth.CAT; pb.mouth = Mouth.CAT
            }
            Together.CHAT -> {
                gap = h * 0.42f
                pa.mouth = Mouth.OPEN; pa.eyes = Eyes.SPARKLE; pa.armR = 100f
                pb.mouth = Mouth.SMILE; pb.lookX = -1f; pb.eyes = Eyes.OPEN
                bubble(c, cx - h * 0.1f, floor - h * 1.2f, h * 0.36f)
            }
            Together.TAG -> {
                gap = h * 0.6f
                pa.walk = 0.6f; pa.walkAmt = 1f; pb.walk = 2.2f; pb.walkAmt = 1f; pb.facing = 1f
                pa.eyes = Eyes.SPARKLE; pa.mouth = Mouth.BIG; pb.eyes = Eyes.WIDE; pb.mouth = Mouth.OPEN
            }
        }
        // the closer one is drawn second, so in a hug their arm goes over
        val wide = if (pa.walkAmt > 0f) h * 1.25f else h * 0.95f
        drawMember(c, b, pb, cx + gap, floor, h, wide)
        drawMember(c, a, pa, cx - gap, floor, h, wide)
        if (hearts) {
            heart(c, cx, floor - h * 1.14f, h * 0.09f, 0xFFE8506E.toInt())
            heart(c, cx + h * 0.2f, floor - h * 1.28f, h * 0.06f, 0xFFF08AA0.toInt())
        }
    }

    // ------------------------------------------------------------------ achievements

    private fun achievement(c: Canvas, card: ShareCard.Achievement, size: CardSize) {
        val story = size == CardSize.STORY
        val p = pal(card.member)
        c.drawColor(NIGHT)
        val cx = size.w / 2f
        val date = SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(Date(card.time)).uppercase()
        text(c, date, cx, if (story) 200f else 90f, fonts.bold, 28f, alpha(PAPER, 0.5f), spacing = 0.22f)
        val bcy = if (story) 640f else 450f
        val rad = if (story) 270f else 230f
        // ribbon tails behind the rosette
        ribbon(c, cx - rad * 0.38f, bcy + rad * 0.5f, -14f, rad, p.accent)
        ribbon(c, cx + rad * 0.38f, bcy + rad * 0.5f, 14f, rad, Colors.mix(p.accent, PAPER, 0.35f))
        rosette(c, cx, bcy, rad)
        // what's on the medal
        val (big, small) = when (card.win) {
            Win.STREAK -> "${card.value}" to if (card.value == 1) "DAY STREAK" else "DAY STREAK"
            Win.LEVEL -> "${card.value}" to "LEVEL"
            Win.BEST_FRIENDS -> "" to "BEST FRIENDS"
        }
        if (big.isNotEmpty()) text(c, big, cx, bcy + rad * 0.24f, fonts.display, fit(big, fonts.display, rad * 0.86f, rad * 1.3f), INK)
        else heart(c, cx, bcy - rad * 0.06f, rad * 0.3f, 0xFFE8506E.toInt())
        text(c, small, cx, bcy + rad * 0.52f, fonts.bold, rad * 0.11f, alpha(INK, 0.65f), spacing = 0.18f)
        sparkle(c, cx + rad * 1.12f, bcy - rad * 0.72f, rad * 0.1f, GOLD)
        sparkle(c, cx - rad * 1.16f, bcy - rad * 0.2f, rad * 0.07f, GOLD)
        // the one who earned it
        val feet = if (story) 1400f else 1010f
        val h = if (story) 400f else 300f
        fill.color = alpha(0xFF000000.toInt(), 0.25f)
        if (card.win == Win.BEST_FRIENDS && card.other != null) {
            val pa = Pose().apply { facing = 1f; tilt = 9f; armR = 118f; eyes = Eyes.HAPPY; mouth = Mouth.CAT; blush = 1f }
            val pb = Pose().apply { facing = -1f; tilt = -9f; armL = 118f; eyes = Eyes.HAPPY; mouth = Mouth.CAT; blush = 1f }
            drawMember(c, card.other, pb, cx + h * 0.36f, feet, h, shadowCol = alpha(0xFF000000.toInt(), 0.3f))
            drawMember(c, card.member, pa, cx - h * 0.36f, feet, h, shadowCol = alpha(0xFF000000.toInt(), 0.3f))
        } else {
            val pose = Pose().apply { eyes = Eyes.HAPPY; mouth = Mouth.BIG; armL = 160f; armR = 160f; blush = 1f }
            drawMember(c, card.member, pose, cx, feet, h, shadowCol = alpha(0xFF000000.toInt(), 0.3f))
        }
        val head = when (card.win) {
            Win.STREAK -> "${card.value} days of looking after my floofs"
            Win.LEVEL -> "${card.member.name} reached level ${card.value}"
            Win.BEST_FRIENDS -> "${card.member.name} & ${card.other?.name} are best friends"
        }
        val sub = when (card.win) {
            Win.STREAK -> "${card.member.name} says thank you"
            Win.LEVEL -> "Fed, washed, played with and very loved"
            Win.BEST_FRIENDS -> "They found each other on my phone"
        }
        val bottom = wrap(c, head, cx - 440f, feet + if (story) 84f else 60f, 880f, fonts.display, if (story) 62f else 50f, PAPER, 2, Layout.Alignment.ALIGN_CENTER)
        text(c, sub, cx, bottom + if (story) 62f else 50f, fonts.bold, if (story) 32f else 28f, alpha(PAPER, 0.6f))
        if (story) mark(c, cx, size.h - 110f, 50f, alpha(PAPER, 0.7f), Paint.Align.CENTER)
    }

    private fun rosette(c: Canvas, cx: Float, cy: Float, rad: Float) {
        val n = 26
        fill.color = GOLD_DEEP
        for (i in 0 until n) {
            val a = i * 2f * PI.toFloat() / n
            c.drawCircle(cx + cos(a) * rad * 0.9f, cy + sin(a) * rad * 0.9f, rad * 0.14f, fill)
        }
        c.drawCircle(cx, cy, rad * 0.92f, fill)
        fill.color = GOLD
        for (i in 0 until n) {
            val a = i * 2f * PI.toFloat() / n
            c.drawCircle(cx + cos(a) * rad * 0.86f, cy + sin(a) * rad * 0.86f, rad * 0.13f, fill)
        }
        c.drawCircle(cx, cy, rad * 0.88f, fill)
        fill.color = 0xFFFFF6E2.toInt(); c.drawCircle(cx, cy, rad * 0.74f, fill)
        line.color = GOLD; line.strokeWidth = rad * 0.018f
        c.drawCircle(cx, cy, rad * 0.68f, line)
    }

    private fun ribbon(c: Canvas, x: Float, y: Float, ang: Float, rad: Float, col: Int) {
        val w = rad * 0.42f; val len = rad * 1.05f
        c.save()
        c.rotate(ang, x, y)
        path.reset()
        path.moveTo(x - w / 2f, y - rad * 0.3f)
        path.lineTo(x + w / 2f, y - rad * 0.3f)
        path.lineTo(x + w / 2f, y + len)
        path.lineTo(x, y + len - w * 0.42f)
        path.lineTo(x - w / 2f, y + len)
        path.close()
        fill.color = col; c.drawPath(path, fill)
        fill.color = alpha(0xFF000000.toInt(), 0.08f)
        c.drawRect(x + w * 0.18f, y - rad * 0.3f, x + w / 2f, y + len - w * 0.2f, fill)
        c.restore()
    }

    // ------------------------------------------------------------------ drawing bits

    private val probe = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
    private val probePx = IntArray(360 * 360)

    /** Where a character actually draws, in units around its feet: hats, ears and tails included. */
    private fun bounds(look: app.thematic.character.Look, pose: Pose): RectF {
        probe.eraseColor(0)
        val s0 = 100f; val fx = 180f; val fy = 260f
        rr.draw(Canvas(probe), look, pose, fx, fy, s0, 1.3f)
        probe.getPixels(probePx, 0, 360, 0, 0, 360, 360)
        var x0 = 360; var y0 = 360; var x1 = -1; var y1 = -1
        for (y in 0 until 360) {
            val row = y * 360
            for (x in 0 until 360) if ((probePx[row + x] ushr 24) > 24) {
                if (x < x0) x0 = x; if (x > x1) x1 = x
                if (y < y0) y0 = y; if (y > y1) y1 = y
            }
        }
        if (x1 < 0) return RectF(-0.5f, -1f, 0.5f, 0f)
        return RectF((x0 - fx) / s0, (y0 - fy) / s0, (x1 + 1 - fx) / s0, (y1 + 1 - fy) / s0)
    }

    /**
     * [m] drawn as big as fits in [maxW]×[maxH], centred on [x], standing on [feetY]: every kind of
     * floof comes out the same size on a card, whatever its hat or tail.
     */
    private fun drawMember(c: Canvas, m: Member, pose: Pose, x: Float, feetY: Float, maxH: Float, maxW: Float = maxH, shadowCol: Int = alpha(INK, 0.1f), dressed: Boolean = true) {
        val look = if (dressed) Engine.dress(m) else m.look
        val b = bounds(look, pose)
        val s = min(maxH / b.height(), maxW / b.width())
        val px = x - b.centerX() * s
        val py = feetY - b.bottom * s
        fill.color = shadowCol
        val sw = min(b.width(), 0.9f) * s * 0.46f
        r.set(x - sw, feetY - s * 0.04f, x + sw, feetY + s * 0.04f)
        c.drawOval(r, fill)
        rr.draw(c, look, pose, px, py, s, 1.3f)
    }

    private fun pill(c: Canvas, s: String, x: Float, bottom: Float, bg: Int, fg: Int) {
        tp.typeface = fonts.bold; tp.textSize = 30f; tp.letterSpacing = 0.04f
        val w = tp.measureText(s) + 52f
        r.set(x, bottom - 58f, x + w, bottom)
        fill.color = bg; c.drawRoundRect(r, 29f, 29f, fill)
        text(c, s, r.centerX(), bottom - 18f, fonts.bold, 30f, fg, spacing = 0.04f)
    }

    private fun mark(c: Canvas, x: Float, y: Float, size: Float, col: Int, align: Paint.Align) {
        // the word, with a little paw for the dot
        text(c, "floofs", x, y, fonts.display, size, col, align = align)
    }

    private fun paw(c: Canvas, x: Float, y: Float, s: Float, col: Int) {
        fill.color = col
        r.set(x - s * 0.62f, y - s * 0.18f, x + s * 0.62f, y + s * 0.72f); c.drawOval(r, fill)
        c.drawCircle(x - s * 0.66f, y - s * 0.42f, s * 0.24f, fill)
        c.drawCircle(x - s * 0.24f, y - s * 0.78f, s * 0.26f, fill)
        c.drawCircle(x + s * 0.24f, y - s * 0.78f, s * 0.26f, fill)
        c.drawCircle(x + s * 0.66f, y - s * 0.42f, s * 0.24f, fill)
    }

    private fun heart(c: Canvas, x: Float, y: Float, s: Float, col: Int) {
        path.reset()
        path.moveTo(x, y + s * 0.9f)
        path.cubicTo(x - s * 1.6f, y - s * 0.1f, x - s * 0.9f, y - s * 1.25f, x, y - s * 0.45f)
        path.cubicTo(x + s * 0.9f, y - s * 1.25f, x + s * 1.6f, y - s * 0.1f, x, y + s * 0.9f)
        fill.color = col; c.drawPath(path, fill)
    }

    private fun sparkle(c: Canvas, x: Float, y: Float, s: Float, col: Int) {
        path.reset()
        path.moveTo(x, y - s)
        path.quadTo(x + s * 0.14f, y - s * 0.14f, x + s, y)
        path.quadTo(x + s * 0.14f, y + s * 0.14f, x, y + s)
        path.quadTo(x - s * 0.14f, y + s * 0.14f, x - s, y)
        path.quadTo(x - s * 0.14f, y - s * 0.14f, x, y - s)
        fill.color = col; c.drawPath(path, fill)
    }

    private fun note(c: Canvas, x: Float, y: Float, s: Float) {
        fill.color = INK; line.color = INK; line.strokeWidth = s * 0.18f
        r.set(x - s * 0.5f, y - s * 0.3f, x + s * 0.2f, y + s * 0.2f); c.drawOval(r, fill)
        c.drawLine(x + s * 0.12f, y - s * 0.05f, x + s * 0.12f, y - s * 1.3f, line)
        c.drawLine(x + s * 0.12f, y - s * 1.3f, x + s * 0.6f, y - s * 1.0f, line)
    }

    private fun steam(c: Canvas, x: Float, y: Float, h: Float) {
        line.color = alpha(0xFFFFFFFF.toInt(), 0.9f); line.strokeWidth = h * 0.02f
        for (i in -1..1) {
            path.reset()
            val sx = x + i * h * 0.08f
            path.moveTo(sx, y)
            path.cubicTo(sx - h * 0.04f, y - h * 0.08f, sx + h * 0.04f, y - h * 0.14f, sx, y - h * 0.22f)
            c.drawPath(path, line)
        }
    }

    private fun bubble(c: Canvas, x: Float, y: Float, w: Float) {
        val h = w * 0.6f
        r.set(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
        fill.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(r, h / 2f, h / 2f, fill)
        path.reset(); path.moveTo(x - w * 0.24f, r.bottom - 2f); path.lineTo(x - w * 0.4f, r.bottom + h * 0.4f); path.lineTo(x - w * 0.04f, r.bottom - 2f); path.close()
        c.drawPath(path, fill)
        fill.color = INK
        for (i in -1..1) c.drawCircle(x + i * w * 0.2f, y, w * 0.055f, fill)
    }

    private fun halftone(c: Canvas, box: RectF, col: Int) {
        fill.color = col
        val step = 34f
        var row = 0
        var y = box.top + step / 2f
        while (y < box.bottom) {
            var x = box.left + step / 2f + if (row % 2 == 0) 0f else step / 2f
            // dots grow towards the top: light at the floor, a little pattern in the sky
            val k = 1f - ((y - box.top) / box.height())
            val rad = 2.2f + 3.2f * k
            while (x < box.right) { c.drawCircle(x, y, rad, fill); x += step }
            y += step; row++
        }
    }

    private fun shadow(c: Canvas, rect: RectF, rad: Float) {
        val sp = Paint(Paint.ANTI_ALIAS_FLAG)
        sp.color = 0x2A1A1020
        sp.maskFilter = BlurMaskFilter(26f, BlurMaskFilter.Blur.NORMAL)
        r.set(rect.left + 6f, rect.top + 22f, rect.right - 6f, rect.bottom + 22f)
        c.drawRoundRect(r, rad, rad, sp)
    }

    private var grainShader: BitmapShader? = null
    /** A whisper of paper grain over everything, so it reads as printed rather than rendered. */
    private fun grain(c: Canvas, size: CardSize) {
        val sh = grainShader ?: run {
            val n = 160
            val g = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val rnd = Random(7)
            val px = IntArray(n * n) {
                val v = rnd.nextFloat()
                when {
                    v < 0.06f -> 0x10000000
                    v < 0.12f -> 0x12FFFFFF
                    v < 0.14f -> 0x1C000000
                    else -> 0
                }
            }
            g.setPixels(px, 0, n, 0, 0, n, n)
            BitmapShader(g, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also { grainShader = it }
        }
        val gp = Paint()
        gp.shader = sh
        c.drawRect(0f, 0f, size.w.toFloat(), size.h.toFloat(), gp)
    }

    // ------------------------------------------------------------------ text

    private fun text(c: Canvas, s: String, x: Float, y: Float, tf: Typeface, size: Float, col: Int, align: Paint.Align = Paint.Align.CENTER, spacing: Float = 0f) {
        tp.typeface = tf; tp.textSize = size; tp.color = col; tp.textAlign = align; tp.letterSpacing = spacing
        c.drawText(s, x, y, tp)
        tp.textAlign = Paint.Align.LEFT; tp.letterSpacing = 0f
    }

    /** The biggest size up to [max] at which [s] fits in [width]. */
    private fun fit(s: String, tf: Typeface, max: Float, width: Float): Float {
        tp.typeface = tf; tp.textSize = max; tp.letterSpacing = 0f
        val w = tp.measureText(s)
        return if (w <= width) max else max * width / w
    }

    private fun wrap(c: Canvas, s: String, x: Float, top: Float, width: Float, tf: Typeface, size: Float, col: Int, maxLines: Int, align: Layout.Alignment): Float {
        tp.typeface = tf; tp.textSize = size; tp.color = col; tp.textAlign = Paint.Align.LEFT; tp.letterSpacing = 0f
        val lay = StaticLayout.Builder.obtain(s, 0, s.length, tp, width.toInt())
            .setAlignment(align).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.08f).setIncludePad(false).build()
        c.save(); c.translate(x, top); lay.draw(c); c.restore()
        return top + lay.height
    }

    private fun onAccent(col: Int) = if (Colors.luminance(col) > 0.62f) INK else 0xFFFFFFFF.toInt()

    companion object {
        const val INK = 0xFF2B2235.toInt()
        const val PAPER = 0xFFFFFBF4.toInt()
        const val CREAM = 0xFFFFFAF2.toInt()
        const val NIGHT = 0xFF241E33.toInt()
        const val GOLD = 0xFFF4C150.toInt()
        const val GOLD_DEEP = 0xFFDC9B2E.toInt()

        fun alpha(col: Int, a: Float): Int = ((Colors.a(col) * a).toInt().coerceIn(0, 255) shl 24) or (col and 0xFFFFFF)
    }
}
