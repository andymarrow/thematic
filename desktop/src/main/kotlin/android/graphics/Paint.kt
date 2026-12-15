package android.graphics

import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.GradientStyle
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PaintStrokeJoin
import org.jetbrains.skia.PathUtils

class Typeface internal constructor(@JvmField internal val sk: org.jetbrains.skia.Typeface?, val style: Int) {
    val isBold: Boolean get() = style and BOLD != 0
    val isItalic: Boolean get() = style and ITALIC != 0

    companion object {
        const val NORMAL = 0
        const val BOLD = 1
        const val ITALIC = 2
        const val BOLD_ITALIC = 3

        private fun match(family: String?, style: Int, weight: Int = if (style and BOLD != 0) 700 else 400): Typeface {
            val fs = FontStyle(weight, 5, if (style and ITALIC != 0) org.jetbrains.skia.FontSlant.ITALIC else org.jetbrains.skia.FontSlant.UPRIGHT)
            val tf = runCatching { FontMgr.default.matchFamilyStyle(family ?: "Helvetica Neue", fs) }.getOrNull()
                ?: runCatching { FontMgr.default.legacyMakeTypeface(family ?: "", fs) }.getOrNull()
            return Typeface(tf, style)
        }

        @JvmField val DEFAULT: Typeface = match(null, NORMAL)
        @JvmField val DEFAULT_BOLD: Typeface = match(null, BOLD)
        @JvmField val SANS_SERIF: Typeface = DEFAULT
        @JvmField val SERIF: Typeface = match("Times New Roman", NORMAL)
        @JvmField val MONOSPACE: Typeface = match("Menlo", NORMAL)

        @JvmStatic fun create(family: String?, style: Int): Typeface = match(family, style)
        @JvmStatic fun create(family: Typeface?, style: Int): Typeface {
            if (family?.sk == null) return if (style and BOLD != 0) DEFAULT_BOLD else DEFAULT
            if (family.style == style) return family
            return Typeface(family.sk, style)
        }
        @JvmStatic fun create(family: Typeface?, weight: Int, italic: Boolean): Typeface =
            Typeface(family?.sk ?: match(null, if (weight >= 600) BOLD else NORMAL, weight).sk, (if (weight >= 600) BOLD else 0) or (if (italic) ITALIC else 0))

        /** Desktop: a font shipped inside the app. */
        @JvmStatic fun fromBytes(bytes: ByteArray): Typeface =
            Typeface(FontMgr.default.makeFromData(org.jetbrains.skia.Data.makeFromBytes(bytes, 0, bytes.size), 0), NORMAL)
    }
}

open class Shader {
    enum class TileMode { CLAMP, REPEAT, MIRROR, DECAL }

    internal var local: Matrix? = null
    internal var version = 0
    private var made: org.jetbrains.skia.Shader? = null
    private var madeVersion = -1

    fun setLocalMatrix(m: Matrix?) { local = if (m == null || m.isIdentity) null else Matrix(m); version++ }
    fun getLocalMatrix(out: Matrix): Boolean { val l = local; if (l == null) { out.reset(); return false }; out.set(l); return true }

    internal open fun make(): org.jetbrains.skia.Shader? = null
    internal open fun stale() = false
    internal fun sk(): org.jetbrains.skia.Shader? {
        if (made == null || madeVersion != version || stale()) { made = make(); madeVersion = version }
        return made
    }

    internal fun tile(t: TileMode) = when (t) {
        TileMode.CLAMP -> FilterTileMode.CLAMP
        TileMode.REPEAT -> FilterTileMode.REPEAT
        TileMode.MIRROR -> FilterTileMode.MIRROR
        TileMode.DECAL -> FilterTileMode.DECAL
    }
    internal fun style(t: TileMode) = GradientStyle(tile(t), true, local?.sk() ?: org.jetbrains.skia.Matrix33.IDENTITY)
}

class LinearGradient(
    private val x0: Float, private val y0: Float, private val x1: Float, private val y1: Float,
    private val colors: IntArray, private val positions: FloatArray?, private val mode: TileMode,
) : Shader() {
    constructor(x0: Float, y0: Float, x1: Float, y1: Float, c0: Int, c1: Int, mode: TileMode) :
        this(x0, y0, x1, y1, intArrayOf(c0, c1), null, mode)
    override fun make() = org.jetbrains.skia.Shader.makeLinearGradient(x0, y0, x1, y1, colors, positions, style(mode))
}

class RadialGradient(
    private val cx: Float, private val cy: Float, private val r: Float,
    private val colors: IntArray, private val positions: FloatArray?, private val mode: TileMode,
) : Shader() {
    constructor(cx: Float, cy: Float, r: Float, c0: Int, c1: Int, mode: TileMode) : this(cx, cy, r, intArrayOf(c0, c1), null, mode)
    override fun make() = org.jetbrains.skia.Shader.makeRadialGradient(cx, cy, r, colors, positions, style(mode))
}

class BitmapShader(private val bitmap: Bitmap, private val tx: TileMode, private val ty: TileMode) : Shader() {
    private var seen = -1
    override fun stale() = seen != bitmap.generation
    override fun make(): org.jetbrains.skia.Shader {
        seen = bitmap.generation
        return bitmap.image().makeShader(tile(tx), tile(ty), Canvas.LINEAR, local?.sk() ?: org.jetbrains.skia.Matrix33.IDENTITY)
    }
}

open class Xfermode internal constructor(internal val mode: PorterDuff.Mode)
class PorterDuffXfermode(mode: PorterDuff.Mode) : Xfermode(mode)

class PorterDuff {
    enum class Mode {
        CLEAR, SRC, DST, SRC_OVER, DST_OVER, SRC_IN, DST_IN, SRC_OUT, DST_OUT, SRC_ATOP, DST_ATOP, XOR,
        DARKEN, LIGHTEN, MULTIPLY, SCREEN, ADD, OVERLAY;

        internal fun sk(): BlendMode = when (this) {
            CLEAR -> BlendMode.CLEAR; SRC -> BlendMode.SRC; DST -> BlendMode.DST; SRC_OVER -> BlendMode.SRC_OVER
            DST_OVER -> BlendMode.DST_OVER; SRC_IN -> BlendMode.SRC_IN; DST_IN -> BlendMode.DST_IN
            SRC_OUT -> BlendMode.SRC_OUT; DST_OUT -> BlendMode.DST_OUT; SRC_ATOP -> BlendMode.SRC_ATOP
            DST_ATOP -> BlendMode.DST_ATOP; XOR -> BlendMode.XOR; DARKEN -> BlendMode.DARKEN; LIGHTEN -> BlendMode.LIGHTEN
            MULTIPLY -> BlendMode.MULTIPLY; SCREEN -> BlendMode.SCREEN; ADD -> BlendMode.PLUS; OVERLAY -> BlendMode.OVERLAY
        }
    }
}

open class ColorFilter internal constructor() {
    internal open fun sk(): org.jetbrains.skia.ColorFilter? = null
}

class PorterDuffColorFilter(private val color: Int, private val mode: PorterDuff.Mode) : ColorFilter() {
    private val made by lazy { org.jetbrains.skia.ColorFilter.makeBlend(color, mode.sk()) }
    override fun sk() = made
}

class ColorMatrix() {
    @JvmField val array = floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f)

    constructor(src: FloatArray) : this() { src.copyInto(array, 0, 0, 20) }
    constructor(src: ColorMatrix) : this(src.array)

    fun set(src: FloatArray) { src.copyInto(array, 0, 0, 20) }
    fun set(src: ColorMatrix) = set(src.array)
    fun reset() = set(floatArrayOf(1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
    fun setScale(r: Float, g: Float, b: Float, a: Float) { reset(); array[0] = r; array[6] = g; array[12] = b; array[18] = a }
    fun setSaturation(sat: Float) {
        reset()
        val inv = 1 - sat; val r = 0.213f * inv; val g = 0.715f * inv; val b = 0.072f * inv
        array[0] = r + sat; array[1] = g; array[2] = b
        array[5] = r; array[6] = g + sat; array[7] = b
        array[10] = r; array[11] = g; array[12] = b + sat
    }
    fun setConcat(a: ColorMatrix, b: ColorMatrix) {
        val out = FloatArray(20)
        for (j in 0 until 20 step 5) for (i in 0 until 4) {
            out[j + i] = a.array[j] * b.array[i] + a.array[j + 1] * b.array[i + 5] + a.array[j + 2] * b.array[i + 10] + a.array[j + 3] * b.array[i + 15]
        }
        for (j in 0 until 20 step 5) {
            out[j + 4] = a.array[j] * b.array[4] + a.array[j + 1] * b.array[9] + a.array[j + 2] * b.array[14] + a.array[j + 3] * b.array[19] + a.array[j + 4]
        }
        set(out)
    }
    fun postConcat(post: ColorMatrix) = setConcat(post, ColorMatrix(this))
    fun preConcat(pre: ColorMatrix) = setConcat(ColorMatrix(this), pre)
}

class ColorMatrixColorFilter(matrix: FloatArray) : ColorFilter() {
    constructor(cm: ColorMatrix) : this(cm.array)

    // Android's offsets are 0..255, Skia's are 0..1.
    private val made = org.jetbrains.skia.ColorFilter.makeMatrix(org.jetbrains.skia.ColorMatrix(*FloatArray(20) { i ->
        if (i % 5 == 4) matrix[i] / 255f else matrix[i]
    }))
    override fun sk() = made
}

open class PathEffect internal constructor() {
    internal open fun sk(): org.jetbrains.skia.PathEffect? = null
}

class DashPathEffect(intervals: FloatArray, phase: Float) : PathEffect() {
    private val made = org.jetbrains.skia.PathEffect.makeDash(intervals.copyOf(), phase)
    override fun sk() = made
}

open class Paint() {
    enum class Style { FILL, STROKE, FILL_AND_STROKE }
    enum class Cap { BUTT, ROUND, SQUARE }
    enum class Join { MITER, ROUND, BEVEL }
    enum class Align { LEFT, CENTER, RIGHT }

    class FontMetrics {
        @JvmField var top = 0f
        @JvmField var ascent = 0f
        @JvmField var descent = 0f
        @JvmField var bottom = 0f
        @JvmField var leading = 0f
    }

    @JvmField internal val sk = org.jetbrains.skia.Paint().also { it.isAntiAlias = false }

    constructor(flags: Int) : this() { this.flags = flags }
    constructor(src: Paint?) : this() { if (src != null) set(src) }

    var flags: Int = 0
        set(v) {
            field = v
            sk.isAntiAlias = v and ANTI_ALIAS_FLAG != 0
        }

    var isAntiAlias: Boolean
        get() = flags and ANTI_ALIAS_FLAG != 0
        set(v) { flags = if (v) flags or ANTI_ALIAS_FLAG else flags and ANTI_ALIAS_FLAG.inv() }
    var isFilterBitmap: Boolean
        get() = flags and FILTER_BITMAP_FLAG != 0
        set(v) { flags = if (v) flags or FILTER_BITMAP_FLAG else flags and FILTER_BITMAP_FLAG.inv() }
    var isDither: Boolean
        get() = flags and DITHER_FLAG != 0
        set(v) { flags = if (v) flags or DITHER_FLAG else flags and DITHER_FLAG.inv() }
    var isFakeBoldText: Boolean = false

    var color: Int
        get() = sk.color
        set(v) { sk.color = v }
    var alpha: Int
        get() = sk.alpha
        set(v) { sk.alpha = v.coerceIn(0, 255) }

    fun setARGB(a: Int, r: Int, g: Int, b: Int) { color = (a shl 24) or (r shl 16) or (g shl 8) or b }

    var style: Style = Style.FILL
        set(v) {
            field = v
            sk.mode = when (v) { Style.FILL -> PaintMode.FILL; Style.STROKE -> PaintMode.STROKE; Style.FILL_AND_STROKE -> PaintMode.STROKE_AND_FILL }
        }
    var strokeWidth: Float
        get() = sk.strokeWidth
        set(v) { sk.strokeWidth = v }
    var strokeMiter: Float
        get() = sk.strokeMiter
        set(v) { sk.strokeMiter = v }
    var strokeCap: Cap = Cap.BUTT
        set(v) {
            field = v
            sk.strokeCap = when (v) { Cap.BUTT -> PaintStrokeCap.BUTT; Cap.ROUND -> PaintStrokeCap.ROUND; Cap.SQUARE -> PaintStrokeCap.SQUARE }
        }
    var strokeJoin: Join = Join.MITER
        set(v) {
            field = v
            sk.strokeJoin = when (v) { Join.MITER -> PaintStrokeJoin.MITER; Join.ROUND -> PaintStrokeJoin.ROUND; Join.BEVEL -> PaintStrokeJoin.BEVEL }
        }

    var shader: Shader? = null
    var colorFilter: ColorFilter? = null
        set(v) { field = v; sk.colorFilter = v?.sk() }
    var xfermode: Xfermode? = null
        set(v) { field = v; sk.blendMode = v?.mode?.sk() ?: BlendMode.SRC_OVER }
    var pathEffect: PathEffect? = null
        set(v) { field = v; sk.pathEffect = v?.sk() }
    var maskFilter: MaskFilter? = null
        set(v) { field = v; sk.maskFilter = v?.sk() }

    var textSize: Float = 12f
    var typeface: Typeface? = null
    var textAlign: Align = Align.LEFT
    var letterSpacing: Float = 0f
    var textScaleX: Float = 1f

    private var shadowR = 0f
    private var shadowDx = 0f
    private var shadowDy = 0f
    private var shadowC = 0

    fun setShadowLayer(radius: Float, dx: Float, dy: Float, shadowColor: Int) {
        shadowR = radius; shadowDx = dx; shadowDy = dy; shadowC = shadowColor
        sk.imageFilter = if (radius <= 0f) null else org.jetbrains.skia.ImageFilter.makeDropShadow(dx, dy, radius / 2f, radius / 2f, shadowColor, null, null)
    }
    fun clearShadowLayer() = setShadowLayer(0f, 0f, 0f, 0)

    fun set(src: Paint) {
        flags = src.flags; color = src.color; style = src.style; strokeWidth = src.strokeWidth; strokeMiter = src.strokeMiter
        strokeCap = src.strokeCap; strokeJoin = src.strokeJoin; shader = src.shader; colorFilter = src.colorFilter
        xfermode = src.xfermode; pathEffect = src.pathEffect; textSize = src.textSize; typeface = src.typeface
        textAlign = src.textAlign; letterSpacing = src.letterSpacing; textScaleX = src.textScaleX; isFakeBoldText = src.isFakeBoldText
        setShadowLayer(src.shadowR, src.shadowDx, src.shadowDy, src.shadowC)
    }

    fun reset() {
        flags = 0; color = 0xFF000000.toInt(); style = Style.FILL; strokeWidth = 0f; strokeMiter = 4f; strokeCap = Cap.BUTT
        strokeJoin = Join.MITER; shader = null; colorFilter = null; xfermode = null; pathEffect = null; textSize = 12f
        typeface = null; textAlign = Align.LEFT; letterSpacing = 0f; textScaleX = 1f; isFakeBoldText = false; clearShadowLayer()
    }

    /** The Skia paint, with the shader brought up to date. */
    internal fun skia(): org.jetbrains.skia.Paint {
        sk.shader = shader?.sk()
        return sk
    }

    private var font: Font? = null
    private var fontTf: Typeface? = null
    private var fontSize = -1f
    private var fontBold = false
    internal fun font(): Font {
        val tf = typeface ?: Typeface.DEFAULT
        val bold = isFakeBoldText || (tf.isBold && tf.sk?.isBold == false)
        val f = font
        if (f != null && fontTf === tf && fontSize == textSize && fontBold == bold) return f
        return Font(tf.sk, textSize).also {
            it.isEmboldened = bold
            it.isSubpixel = true
            it.edging = org.jetbrains.skia.FontEdging.ANTI_ALIAS
            font = it; fontTf = tf; fontSize = textSize; fontBold = bold
        }
    }

    fun measureText(text: String): Float = if (text.isEmpty()) 0f else font().measureTextWidth(text) + letterSpacing * textSize * text.length
    fun measureText(text: String, start: Int, end: Int): Float = measureText(text.substring(start, end))
    fun measureText(text: CharSequence, start: Int, end: Int): Float = measureText(text.subSequence(start, end).toString())

    fun getTextBounds(text: String, start: Int, end: Int, bounds: Rect) {
        val s = text.substring(start, end)
        if (s.isEmpty()) { bounds.set(0, 0, 0, 0); return }
        val r = font().measureText(s, null)
        bounds.set(Math.floor(r.left.toDouble()).toInt(), Math.floor(r.top.toDouble()).toInt(), Math.ceil(r.right.toDouble()).toInt(), Math.ceil(r.bottom.toDouble()).toInt())
    }
    fun getTextBounds(text: CharSequence, start: Int, end: Int, bounds: Rect) = getTextBounds(text.toString(), start, end, bounds)

    val fontMetrics: FontMetrics get() = FontMetrics().also { getFontMetrics(it) }
    fun getFontMetrics(fm: FontMetrics?): Float {
        val m = font().metrics
        if (fm != null) { fm.top = m.top; fm.ascent = m.ascent; fm.descent = m.descent; fm.bottom = m.bottom; fm.leading = m.leading }
        return m.descent - m.ascent + m.leading
    }
    val fontSpacing: Float get() = getFontMetrics(null)
    fun ascent(): Float = font().metrics.ascent
    fun descent(): Float = font().metrics.descent

    /** The outline a stroke (or fill) of [src] with this paint covers. */
    fun getFillPath(src: Path, dst: Path): Boolean {
        val out = PathUtils.fillPathWithPaint(src.sk, skia())
        dst.rewind()
        dst.sk = out
        return style != Style.STROKE || strokeWidth > 0f
    }

    companion object {
        const val ANTI_ALIAS_FLAG = 1
        const val FILTER_BITMAP_FLAG = 2
        const val DITHER_FLAG = 4
        const val FAKE_BOLD_TEXT_FLAG = 32
    }
}
