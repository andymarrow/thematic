package app.thematic.ui

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/*
 * The "blind box" pack card. Every pack is the front of a little toy box: the top edge is die-cut in the pack's
 * own shape (cat ears, a roof, a café awning...), the four friends stand in a window with their heads popping out,
 * and the front flap of the box hides their feet. Each theme changes only the material of the box.
 *
 * Everything here is built once per card size and then drawn as a handful of paths: no blur, no live effects.
 */

/** The die-cut shape along the top edge of a pack's box. */
enum class Topper { CAT, FOX, BUNNY, BEAR, FROG, ROOF, AWNING, GHOST, CROWN, STAR, CAR, SPIKES, PEAKS, DOME, BALL, HOOP, STUDS, SCALLOP }

fun topperOf(packId: String): Topper = when (packId) {
    "midnight", "bits" -> Topper.CAT
    "foxden" -> Topper.FOX
    "bakery" -> Topper.BUNNY
    "bears" -> Topper.BEAR
    "pond" -> Topper.FROG
    "street", "pixeltown" -> Topper.ROOF
    "cafe" -> Topper.AWNING
    "spooky" -> Topper.GHOST
    "court" -> Topper.CROWN
    "heroes", "pixelstars" -> Topper.STAR
    "garage" -> Topper.CAR
    "dino" -> Topper.SPIKES
    "arctic" -> Topper.PEAKS
    "habesha" -> Topper.DOME
    "kickabout" -> Topper.BALL
    "hoops" -> Topper.HOOP
    "blocks" -> Topper.STUDS
    else -> Topper.SCALLOP
}

/** How high the topper stands at [t] (0..1 across the top edge), in units of the base topper height. */
fun Topper.heightAt(t: Float): Float {
    fun peak(c: Float, w: Float, p: Float): Float { val d = abs(t - c) / w; return if (d >= 1f) 0f else 1f - d.pow(p) }
    fun round(c: Float, w: Float): Float { val d = (t - c) / w; return if (abs(d) >= 1f) 0f else sqrt(1f - d * d) }
    fun flat(a: Float, b: Float) = if (t in a..b) 1f else 0f
    fun scallops(n: Int): Float { val k = t * n; val d = (k - k.toInt() - 0.5f) * 2f; return sqrt(max(0f, 1f - d * d)) }
    return when (this) {
        Topper.CAT -> max(peak(0.2f, 0.15f, 1.3f), peak(0.8f, 0.15f, 1.3f)) * 1.1f
        Topper.FOX -> max(peak(0.17f, 0.15f, 1.0f), peak(0.83f, 0.15f, 1.0f)) * 1.4f
        Topper.BUNNY -> max(round(0.37f, 0.085f), round(0.63f, 0.085f)) * 1.75f
        Topper.BEAR -> max(round(0.2f, 0.12f), round(0.8f, 0.12f)) * 0.95f
        Topper.FROG -> max(round(0.3f, 0.13f), round(0.7f, 0.13f)) * 1.05f
        Topper.ROOF -> max(peak(0.5f, 0.5f, 1f) * 1.3f, flat(0.7f, 0.79f) * 1.25f)
        Topper.AWNING -> scallops(6) * 0.6f
        Topper.SCALLOP -> scallops(5) * 0.5f
        Topper.GHOST -> max(round(0.5f, 0.36f) * 1.1f, max(round(0.12f, 0.1f), round(0.88f, 0.1f)) * 0.55f)
        Topper.CROWN -> maxOf(peak(0.5f, 0.12f, 1f) * 1.4f, max(peak(0.28f, 0.11f, 1f), peak(0.72f, 0.11f, 1f)) * 1.1f,
            max(peak(0.08f, 0.08f, 1f), peak(0.92f, 0.08f, 1f)) * 0.7f)
        Topper.STAR -> max(peak(0.5f, 0.2f, 0.62f) * 1.55f, max(peak(0.27f, 0.11f, 0.62f), peak(0.73f, 0.11f, 0.62f)) * 0.75f)
        Topper.CAR -> (if (t < 0.24f || t > 0.76f) 0f else min(1f, min(t - 0.24f, 0.76f - t) / 0.09f)) * 1.0f
        Topper.SPIKES -> maxOf(peak(0.22f, 0.1f, 1f) * 0.7f, peak(0.42f, 0.11f, 1f), peak(0.62f, 0.11f, 1f), peak(0.81f, 0.09f, 1f) * 0.7f)
        Topper.PEAKS -> max(peak(0.36f, 0.3f, 1f) * 1.3f, peak(0.7f, 0.24f, 1f) * 0.9f)
        Topper.DOME -> max(round(0.5f, 0.3f) * 0.85f, round(0.5f, 0.05f) * 1.3f)
        Topper.BALL -> round(0.73f, 0.15f) * 1.2f
        Topper.HOOP -> max(flat(0.3f, 0.7f) * 0.8f, flat(0.44f, 0.56f) * 1.2f)
        Topper.STUDS -> maxOf(flat(0.1f, 0.24f), flat(0.32f, 0.46f), flat(0.54f, 0.68f), flat(0.76f, 0.9f)) * 0.5f
    }
}

/** The material a theme makes the box out of. */
enum class Material { CANDY, CARTRIDGE, DROP, MAILER }

fun materialOf(p: Palette): Material = when (p.id) {
    "arcade" -> Material.CARTRIDGE
    "street" -> Material.DROP
    "paper" -> Material.MAILER
    else -> Material.CANDY
}

/** Box geometry for one card size. [whole] is body and topper as one outline. */
class BoxGeo(val whole: Path, val topper: Path, val window: Path, val win: Rect, val bodyTop: Float, val seal: Path?)

/**
 * Builds the box once per size. [bodyTop] is where the box's top edge sits (the topper rises above it),
 * [winTop]/[winBottom] bound the window, [stepped] quantises the topper to a 4dp pixel grid.
 */
fun buildBox(
    size: Size, dp: Float, topper: Topper, mat: Material, stepped: Boolean,
    bodyTop: Float, winTop: Float, winBottom: Float, winInset: Float,
): BoxGeo {
    val w = size.width; val h = size.height
    val body = Path()
    when (mat) {
        Material.CARTRIDGE -> {
            val big = 10f * dp; val small = 4f * dp
            body.moveTo(small, bodyTop); body.lineTo(w - big, bodyTop); body.lineTo(w, bodyTop + big)
            body.lineTo(w, h - small); body.lineTo(w - small, h); body.lineTo(big, h); body.lineTo(0f, h - big)
            body.lineTo(0f, bodyTop + small); body.close()
        }
        else -> {
            val r = when (mat) { Material.CANDY -> 24f; Material.MAILER -> 16f; else -> 6f } * dp
            body.addRoundRect(RoundRect(0f, bodyTop, w, h, CornerRadius(r)))
        }
    }
    // the die-cut top, sampled from the topper's height profile
    val inset = when (mat) { Material.CANDY -> 18f; Material.MAILER -> 13f; Material.CARTRIDGE -> 11f; Material.DROP -> 7f } * dp
    val th = 16f * dp
    val x0 = inset; val x1 = w - inset; val span = x1 - x0
    val top = Path()
    top.moveTo(x0, bodyTop + 1f)
    if (stepped) {
        val step = 4f * dp
        var x = x0
        while (x < x1 - 0.5f) {
            val nx = min(x + step, x1)
            val hh = (topper.heightAt(((x + nx) / 2f - x0) / span) * th / step).roundToInt() * step
            top.lineTo(x, bodyTop - hh); top.lineTo(nx, bodyTop - hh)
            x = nx
        }
    } else {
        val n = max(8, (span / (1.2f * dp)).toInt())
        for (i in 0..n) top.lineTo(x0 + span * i / n, bodyTop - topper.heightAt(i.toFloat() / n) * th)
    }
    top.lineTo(x1, bodyTop + 1f); top.close()
    val whole = Path().apply { op(body, top, PathOperation.Union) }

    // the window
    val win = Rect(winInset, winTop, w - winInset, winBottom)
    val window = Path()
    when (mat) {
        Material.CARTRIDGE -> {
            val c = 6f * dp
            window.moveTo(win.left + c, win.top); window.lineTo(win.right - c, win.top); window.lineTo(win.right, win.top + c)
            window.lineTo(win.right, win.bottom - c); window.lineTo(win.right - c, win.bottom); window.lineTo(win.left + c, win.bottom)
            window.lineTo(win.left, win.bottom - c); window.lineTo(win.left, win.top + c); window.close()
        }
        Material.DROP -> window.addRoundRect(RoundRect(win, CornerRadius(3f * dp)))
        else -> {
            val arch = CornerRadius(if (mat == Material.CANDY) 30f * dp else 22f * dp)
            val foot = CornerRadius(if (mat == Material.CANDY) 8f * dp else 0f)
            window.addRoundRect(RoundRect(win, arch, arch, foot, foot))
        }
    }

    // Street: a crimped foil seal across the top of the bag
    val seal = if (mat == Material.DROP) Path().apply {
        val band = 7f * dp; val tooth = 5f * dp
        moveTo(0f, bodyTop - th * 2f)
        lineTo(w, bodyTop - th * 2f)
        lineTo(w, bodyTop + band)
        var x = w; var down = false
        while (x > 0f) { x -= tooth / 2f; lineTo(max(0f, x), bodyTop + band + if (down) 0f else tooth * 0.6f); down = !down }
        close()
    } else null
    return BoxGeo(whole, top, window, win, bodyTop, seal)
}

/** Repeating dot / line tiles, made once per colour and size. */
object Tiles {
    private val cache = HashMap<Long, ShaderBrush>()

    private fun key(kind: Int, color: Color, px: Int) = (color.value.toLong() * 31 + kind) * 1009 + px

    /** Polka dots: one dot per tile, every other row shifted (hex grid). */
    fun dots(color: Color, cellPx: Int, dotPx: Float): ShaderBrush = cache.getOrPut(key(1, color, cellPx * 100 + dotPx.toInt())) {
        val size = max(2, cellPx)
        val img = ImageBitmap(size, size)
        val c = androidx.compose.ui.graphics.Canvas(img)
        val paint = Paint().apply { this.color = color; isAntiAlias = true }
        c.drawCircle(Offset(size / 4f, size / 4f), dotPx / 2f, paint)
        c.drawCircle(Offset(size * 3f / 4f, size * 3f / 4f), dotPx / 2f, paint)
        ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated))
    }

    /** Horizontal scanlines: a 1px line every [gapPx]. */
    fun scanlines(color: Color, gapPx: Int): ShaderBrush = cache.getOrPut(key(2, color, gapPx)) {
        val g = max(2, gapPx)
        val img = ImageBitmap(1, g)
        val c = androidx.compose.ui.graphics.Canvas(img)
        c.drawRect(Rect(0f, 0f, 1f, 1f), Paint().apply { this.color = color })
        ShaderBrush(ImageShader(img, TileMode.Repeated, TileMode.Repeated))
    }
}

/** Pastel holo foil, used only on the Street bag's seal and topper. */
fun foil(w: Float, h: Float): Brush = Brush.linearGradient(
    listOf(Color(0xFFFF9AD5), Color(0xFFFFF59A), Color(0xFF9AFFD9), Color(0xFF9AD5FF), Color(0xFFC9A4FF), Color(0xFFFF9AD5)),
    start = Offset(0f, h * 0.4f), end = Offset(w, -h * 0.2f),
)

/** Colours of one box, worked out from the theme and the pack colour. */
class BoxColors(val body: Color, val window: Color, val shadow: Color?, val outline: Color?, val pattern: ShaderBrush?, val rim: Color?)

fun boxColors(mat: Material, pack: Color, dp: Float, isNew: Boolean): BoxColors = when (mat) {
    Material.CANDY -> BoxColors(
        body = pack, window = lerp(pack, Color.White, 0.55f),
        shadow = lerp(pack, Color.Black, 0.25f).copy(alpha = 0.35f), outline = null,
        pattern = Tiles.dots(lerp(pack, Color.Black, 0.3f).copy(alpha = 0.10f), (14 * dp).roundToInt(), 4f * dp),
        rim = Color.White,
    )
    Material.CARTRIDGE -> BoxColors(
        body = Ink.card, window = lerp(pack, Ink.card, 0.68f), shadow = null, outline = Ink.accent.copy(alpha = 0.5f),
        pattern = Tiles.scanlines(Ink.accent.copy(alpha = 0.09f), (4 * dp).roundToInt()), rim = Ink.accent.copy(alpha = 0.85f),
    )
    Material.DROP -> BoxColors(
        body = Ink.card, window = lerp(pack, Ink.card, 0.78f), shadow = if (isNew) Ink.accent else null, outline = Ink.line,
        pattern = null, rim = null,
    )
    Material.MAILER -> BoxColors(
        body = Ink.card, window = pack, shadow = Ink.line, outline = Ink.line,
        pattern = Tiles.dots(Ink.ink.copy(alpha = 0.13f), (8 * dp).roundToInt(), 2.4f * dp), rim = Ink.line,
    )
}

/** Box, window and topper: drawn behind the characters. */
fun DrawScope.drawBox(g: BoxGeo, mat: Material, col: BoxColors, dp: Float) {
    // shadow: a soft duplicate (candy), a hard ink block (mailer), a lime block for new drops
    col.shadow?.let { s ->
        when (mat) {
            Material.CANDY -> translate(0f, 4f * dp) { drawPath(g.whole, s) }
            Material.MAILER -> translate(4f * dp, 4f * dp) { drawPath(g.whole, s) }
            else -> translate(3f * dp, 3f * dp) { drawPath(g.whole, s) }
        }
    }
    drawPath(g.whole, col.body)
    if (mat == Material.DROP) {
        val f = foil(size.width, size.height * 0.4f)
        drawPath(g.topper, f)
        g.seal?.let { clipPath(g.whole) { drawPath(it, f) } }
    }
    col.outline?.let { drawPath(g.whole, it, style = Stroke(if (mat == Material.MAILER) 2f * dp else if (mat == Material.CARTRIDGE) 1.5f * dp else 1f * dp)) }
    // window
    drawPath(g.window, col.window)
    col.pattern?.let { drawPath(g.window, it) }
    if (mat == Material.CANDY || mat == Material.CARTRIDGE) {
        // one diagonal glare stripe, like light on a plastic blister
        clipPath(g.window) {
            val w = g.win.width; val x = g.win.left + w * 0.64f; val t = g.win.top; val b = g.win.bottom
            val slant = (b - t) * 0.55f
            val glare = Path().apply {
                moveTo(x, t); lineTo(x + 16f * dp, t); lineTo(x + 16f * dp - slant, b); lineTo(x - slant, b); close()
            }
            drawPath(glare, Color.White.copy(alpha = if (mat == Material.CANDY) 0.22f else 0.06f))
        }
    }
    col.rim?.let { drawPath(g.window, it, style = Stroke(when (mat) { Material.CANDY -> 3f; Material.MAILER -> 2f; else -> 1.5f } * dp)) }
}

/** The front flap of the box: covers the characters' feet so they stand *inside* the window. */
fun DrawScope.drawLip(g: BoxGeo, mat: Material, col: BoxColors, dp: Float, depth: Float) {
    val edge = if (col.outline != null && mat == Material.MAILER) 2f * dp else if (col.outline != null) 1.5f * dp else 0f
    clipPath(g.whole) {
        drawRect(col.body, topLeft = Offset(edge, g.win.bottom), size = Size(size.width - edge * 2, depth))
    }
    // the window's bottom rim sits on the flap
    col.rim?.let { if (mat != Material.CANDY) drawLine(it, Offset(g.win.left, g.win.bottom), Offset(g.win.right, g.win.bottom), strokeWidth = if (mat == Material.MAILER) 2f * dp else 1.5f * dp) }
    if (mat == Material.CANDY) drawLine(Color.White, Offset(g.win.left + 6f * dp, g.win.bottom), Offset(g.win.right - 6f * dp, g.win.bottom), strokeWidth = 3f * dp)
}

/** A 14-point starburst, for the NEW sticker. */
fun starburst(c: Offset, r: Float, points: Int = 14, inner: Float = 0.8f): Path = Path().apply {
    for (i in 0 until points * 2) {
        val a = Math.PI * i / points - Math.PI / 2
        val rr = if (i % 2 == 0) r else r * inner
        val x = c.x + (rr * Math.cos(a)).toFloat(); val y = c.y + (rr * Math.sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/** A static barcode, different (but stable) for each pack. */
fun DrawScope.barcode(seed: Int, color: Color) {
    var s = seed.toLong() and 0x7fffffff
    var x = 0f
    val unit = size.width / 64f
    while (x < size.width) {
        s = (s * 1103515245 + 12345) and 0x7fffffff
        val bar = unit * (1 + (s % 3).toInt())
        val gap = unit * (1 + ((s / 3) % 2).toInt())
        drawRect(color, topLeft = Offset(x, 0f), size = Size(min(bar, size.width - x), size.height))
        x += bar + gap
    }
}
