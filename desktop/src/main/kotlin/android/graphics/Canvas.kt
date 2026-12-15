package android.graphics

import org.jetbrains.skia.ClipMode
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.RRect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.SurfaceProps

class Bitmap private constructor(w: Int, h: Int, val config: Config) {
    enum class Config { ALPHA_8, RGB_565, ARGB_4444, ARGB_8888, RGBA_F16, HARDWARE }

    val width = w.coerceAtLeast(1)
    val height = h.coerceAtLeast(1)
    var density = 160
    var isRecycled = false
        private set

    @JvmField internal val sk = org.jetbrains.skia.Bitmap().also {
        it.allocPixels(ImageInfo.makeN32(width, height, ColorAlphaType.PREMUL))
        it.erase(0)
    }

    /** Bumped on every change; images made from the pixels are rebuilt when it moves. */
    internal var generation = 0
    private var img: Image? = null
    private var imgGen = -1

    internal fun touched() { generation++ }
    internal fun image(): Image {
        val i = img
        if (i != null && imgGen == generation) return i
        sk.notifyPixelsChanged()
        return Image.makeFromBitmap(sk).also { img?.close(); img = it; imgGen = generation }
    }

    fun eraseColor(c: Int) { sk.erase(c); touched() }
    fun getPixel(x: Int, y: Int): Int = sk.getColor(x, y)
    fun setPixel(x: Int, y: Int, color: Int) {
        Canvas(this).drawRect(x.toFloat(), y.toFloat(), x + 1f, y + 1f, Paint().also { it.color = color; it.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) })
    }
    fun getPixels(out: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        for (j in 0 until h) for (i in 0 until w) out[offset + j * stride + i] = sk.getColor(x + i, y + j)
    }
    fun setPixels(src: IntArray, offset: Int, stride: Int, x: Int, y: Int, w: Int, h: Int) {
        val c = Canvas(this)
        val p = Paint().also { it.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
        for (j in 0 until h) for (i in 0 until w) {
            p.color = src[offset + j * stride + i]
            c.drawRect((x + i).toFloat(), (y + j).toFloat(), x + i + 1f, y + j + 1f, p)
        }
    }
    enum class CompressFormat { PNG, JPEG, WEBP }

    /** Encodes the picture (PNG or JPEG) into [out]. */
    fun compress(format: CompressFormat, quality: Int, out: java.io.OutputStream): Boolean {
        val fmt = if (format == CompressFormat.JPEG) org.jetbrains.skia.EncodedImageFormat.JPEG else org.jetbrains.skia.EncodedImageFormat.PNG
        val data = image().encodeToData(fmt, quality) ?: return false
        out.write(data.bytes)
        return true
    }

    fun hasAlpha() = true
    fun recycle() { isRecycled = true; img?.close(); img = null }
    fun copy(config: Config, mutable: Boolean): Bitmap = createBitmap(width, height, config).also {
        Canvas(it).drawBitmap(this, 0f, 0f, null)
    }
    val byteCount: Int get() = width * height * 4
    val allocationByteCount: Int get() = byteCount

    /** Desktop: the pixels as a Skia image, for drawing outside the shared code. */
    fun asImage(): Image = image()

    companion object {
        @JvmStatic fun createBitmap(w: Int, h: Int, config: Config): Bitmap = Bitmap(w, h, config)
        @JvmStatic fun createBitmap(src: Bitmap, x: Int, y: Int, w: Int, h: Int): Bitmap = createBitmap(w, h, Config.ARGB_8888).also {
            Canvas(it).drawBitmap(src, Rect(x, y, x + w, y + h), RectF(0f, 0f, w.toFloat(), h.toFloat()), null)
        }
        @JvmStatic fun createScaledBitmap(src: Bitmap, w: Int, h: Int, filter: Boolean): Bitmap = createBitmap(w, h, Config.ARGB_8888).also {
            Canvas(it).drawBitmap(src, null, RectF(0f, 0f, w.toFloat(), h.toFloat()), Paint().also { p -> p.isFilterBitmap = filter })
        }
    }
}

/**
 * Android's Canvas on a Skia canvas. On screen it wraps the canvas Compose hands out; on a [Bitmap] it draws into
 * the bitmap's pixels.
 */
class Canvas private constructor(
    @JvmField internal var sk: org.jetbrains.skia.Canvas,
    private var w: Int,
    private var h: Int,
    private var target: Bitmap?,
) {
    constructor() : this(org.jetbrains.skia.Canvas(org.jetbrains.skia.Bitmap(), SurfaceProps()), 0, 0, null)
    constructor(bitmap: Bitmap) : this(org.jetbrains.skia.Canvas(bitmap.sk, SurfaceProps()), bitmap.width, bitmap.height, bitmap)

    /** Desktop: draw onto a Skia canvas (the screen) of this size. */
    constructor(skia: org.jetbrains.skia.Canvas, width: Int, height: Int) : this(skia, width, height, null)

    fun setBitmap(bitmap: Bitmap?) {
        if (bitmap == null) { target = null; return }
        sk = org.jetbrains.skia.Canvas(bitmap.sk, SurfaceProps()); w = bitmap.width; h = bitmap.height; target = bitmap
    }

    val width: Int get() = w
    val height: Int get() = h
    val isHardwareAccelerated: Boolean get() = false
    var density: Int = 160

    private fun dirty() { target?.touched() }

    fun save(): Int = sk.save()
    fun restore() { sk.restore() }
    fun restoreToCount(n: Int) { sk.restoreToCount(n) }
    val saveCount: Int get() = sk.saveCount

    fun saveLayer(bounds: RectF?, paint: Paint?): Int =
        if (bounds == null) sk.saveLayer(null, paint?.skia()) else sk.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, paint?.skia())
    fun saveLayer(bounds: RectF?, paint: Paint?, @Suppress("UNUSED_PARAMETER") flags: Int): Int = saveLayer(bounds, paint)
    fun saveLayer(l: Float, t: Float, r: Float, b: Float, paint: Paint?): Int = sk.saveLayer(l, t, r, b, paint?.skia())
    fun saveLayer(l: Float, t: Float, r: Float, b: Float, paint: Paint?, @Suppress("UNUSED_PARAMETER") flags: Int): Int = saveLayer(l, t, r, b, paint)
    fun saveLayerAlpha(bounds: RectF?, alpha: Int): Int {
        val p = org.jetbrains.skia.Paint().also { it.alpha = alpha.coerceIn(0, 255) }
        return if (bounds == null) sk.saveLayer(null, p) else sk.saveLayer(bounds.left, bounds.top, bounds.right, bounds.bottom, p)
    }
    fun saveLayerAlpha(bounds: RectF?, alpha: Int, @Suppress("UNUSED_PARAMETER") flags: Int): Int = saveLayerAlpha(bounds, alpha)
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int): Int = saveLayerAlpha(RectF(l, t, r, b), alpha)
    fun saveLayerAlpha(l: Float, t: Float, r: Float, b: Float, alpha: Int, @Suppress("UNUSED_PARAMETER") flags: Int): Int = saveLayerAlpha(RectF(l, t, r, b), alpha)

    fun translate(dx: Float, dy: Float) { sk.translate(dx, dy) }
    fun scale(sx: Float, sy: Float) { sk.scale(sx, sy) }
    fun scale(sx: Float, sy: Float, px: Float, py: Float) { sk.translate(px, py); sk.scale(sx, sy); sk.translate(-px, -py) }
    fun rotate(deg: Float) { sk.rotate(deg) }
    fun rotate(deg: Float, px: Float, py: Float) { sk.rotate(deg, px, py) }
    fun skew(sx: Float, sy: Float) { sk.skew(sx, sy) }
    fun concat(m: Matrix?) { if (m != null) sk.concat(m.sk()) }
    fun setMatrix(m: Matrix?) { if (m == null) sk.resetMatrix() else sk.setMatrix(m.sk()) }
    fun getMatrix(out: Matrix) { out.setValues(sk.localToDeviceAsMatrix33.mat) }
    val matrix: Matrix get() = Matrix().also { getMatrix(it) }

    fun clipRect(r: RectF): Boolean { sk.clipRect(r.sk(), ClipMode.INTERSECT, true); return true }
    fun clipRect(r: Rect): Boolean { sk.clipRect(r.sk(), ClipMode.INTERSECT, true); return true }
    fun clipRect(l: Float, t: Float, r: Float, b: Float): Boolean = clipRect(RectF(l, t, r, b))
    fun clipRect(l: Int, t: Int, r: Int, b: Int): Boolean = clipRect(RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()))
    fun clipPath(p: Path): Boolean { sk.clipPath(p.sk, ClipMode.INTERSECT, true); return true }
    fun clipOutPath(p: Path): Boolean { sk.clipPath(p.sk, ClipMode.DIFFERENCE, true); return true }
    fun clipOutRect(r: RectF): Boolean { sk.clipRect(r.sk(), ClipMode.DIFFERENCE, true); return true }
    fun clipOutRect(l: Float, t: Float, r: Float, b: Float): Boolean = clipOutRect(RectF(l, t, r, b))
    fun quickReject(@Suppress("UNUSED_PARAMETER") r: RectF): Boolean = false

    fun drawColor(color: Int) { sk.drawPaint(org.jetbrains.skia.Paint().also { it.color = color }); dirty() }
    fun drawColor(color: Int, mode: PorterDuff.Mode) {
        if (mode == PorterDuff.Mode.CLEAR) sk.clear(0) else sk.drawPaint(org.jetbrains.skia.Paint().also { it.color = color; it.blendMode = mode.sk() })
        dirty()
    }
    fun drawARGB(a: Int, r: Int, g: Int, b: Int) = drawColor((a shl 24) or (r shl 16) or (g shl 8) or b)
    fun drawRGB(r: Int, g: Int, b: Int) = drawARGB(255, r, g, b)
    fun drawPaint(paint: Paint) { sk.drawPaint(paint.skia()); dirty() }

    fun drawPath(p: Path, paint: Paint) { sk.drawPath(p.sk, paint.skia()); dirty() }
    fun drawCircle(cx: Float, cy: Float, r: Float, paint: Paint) { sk.drawCircle(cx, cy, r, paint.skia()); dirty() }
    fun drawOval(r: RectF, paint: Paint) { sk.drawOval(r.sk(), paint.skia()); dirty() }
    fun drawOval(l: Float, t: Float, r: Float, b: Float, paint: Paint) { sk.drawOval(org.jetbrains.skia.Rect.makeLTRB(l, t, r, b), paint.skia()); dirty() }
    fun drawRect(r: RectF, paint: Paint) { sk.drawRect(r.sk(), paint.skia()); dirty() }
    fun drawRect(r: Rect, paint: Paint) { sk.drawRect(r.sk(), paint.skia()); dirty() }
    fun drawRect(l: Float, t: Float, r: Float, b: Float, paint: Paint) { sk.drawRect(org.jetbrains.skia.Rect.makeLTRB(l, t, r, b), paint.skia()); dirty() }
    fun drawRoundRect(r: RectF, rx: Float, ry: Float, paint: Paint) = drawRoundRect(r.left, r.top, r.right, r.bottom, rx, ry, paint)
    fun drawRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, paint: Paint) {
        sk.drawRRect(RRect.makeLTRB(l, t, r, b, rx, ry), paint.skia()); dirty()
    }
    fun drawArc(oval: RectF, start: Float, sweep: Float, useCenter: Boolean, paint: Paint) =
        drawArc(oval.left, oval.top, oval.right, oval.bottom, start, sweep, useCenter, paint)
    fun drawArc(l: Float, t: Float, r: Float, b: Float, start: Float, sweep: Float, useCenter: Boolean, paint: Paint) {
        sk.drawArc(l, t, r, b, start, sweep, useCenter, paint.skia()); dirty()
    }
    fun drawLine(x0: Float, y0: Float, x1: Float, y1: Float, paint: Paint) { sk.drawLine(x0, y0, x1, y1, paint.skia()); dirty() }
    fun drawLines(pts: FloatArray, paint: Paint) { sk.drawLines(pts, paint.skia()); dirty() }
    fun drawLines(pts: FloatArray, offset: Int, count: Int, paint: Paint) = drawLines(pts.copyOfRange(offset, offset + count), paint)
    fun drawPoint(x: Float, y: Float, paint: Paint) { sk.drawPoint(x, y, paint.skia()); dirty() }
    fun drawPoints(pts: FloatArray, paint: Paint) { sk.drawPoints(pts, paint.skia()); dirty() }

    fun drawText(text: String, x: Float, y: Float, paint: Paint) {
        if (text.isEmpty()) return
        val font = paint.font()
        val dx = when (paint.textAlign) {
            Paint.Align.LEFT -> 0f
            Paint.Align.CENTER -> -paint.measureText(text) / 2f
            Paint.Align.RIGHT -> -paint.measureText(text)
        }
        if (paint.letterSpacing == 0f) sk.drawString(text, x + dx, y, font, paint.skia())
        else {
            var cx = x + dx
            val gap = paint.letterSpacing * paint.textSize
            for (ch in text) { val s = ch.toString(); sk.drawString(s, cx, y, font, paint.skia()); cx += font.measureTextWidth(s) + gap }
        }
        dirty()
    }
    fun drawText(text: String, start: Int, end: Int, x: Float, y: Float, paint: Paint) = drawText(text.substring(start, end), x, y, paint)
    fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) = drawText(text.subSequence(start, end).toString(), x, y, paint)

    private fun sampling(paint: Paint?): SamplingMode = if (paint != null && !paint.isFilterBitmap) NEAREST else LINEAR

    fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) {
        val img = bitmap.image()
        sk.drawImageRect(img, org.jetbrains.skia.Rect.makeWH(bitmap.width.toFloat(), bitmap.height.toFloat()),
            org.jetbrains.skia.Rect.makeXYWH(left, top, bitmap.width.toFloat(), bitmap.height.toFloat()), sampling(paint), paint?.skia(), true)
        dirty()
    }
    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {
        val img = bitmap.image()
        val s = src?.sk() ?: org.jetbrains.skia.Rect.makeWH(bitmap.width.toFloat(), bitmap.height.toFloat())
        sk.drawImageRect(img, s, dst.sk(), sampling(paint), paint?.skia(), true)
        dirty()
    }
    fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) = drawBitmap(bitmap, src, RectF(dst), paint)
    fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint?) {
        save(); concat(matrix); drawBitmap(bitmap, 0f, 0f, paint); restore()
    }

    companion object {
        const val ALL_SAVE_FLAG = 0x1F
        internal val NEAREST: SamplingMode = FilterMipmap(FilterMode.NEAREST, MipmapMode.NONE)
        internal val LINEAR: SamplingMode = FilterMipmap(FilterMode.LINEAR, MipmapMode.NONE)
    }
}
