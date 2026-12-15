// The handful of android.graphics types the floofs are drawn with, rebuilt on Skia so the phone's drawing
// code runs unchanged on the Mac. Only what the shared code uses is here; behaviour follows Android's.
package android.graphics

import kotlin.math.max
import kotlin.math.min

open class RectF(
    @JvmField var left: Float = 0f,
    @JvmField var top: Float = 0f,
    @JvmField var right: Float = 0f,
    @JvmField var bottom: Float = 0f,
) {
    constructor(r: RectF) : this(r.left, r.top, r.right, r.bottom)
    constructor(r: Rect) : this(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())

    fun width() = right - left
    fun height() = bottom - top
    fun centerX() = (left + right) * 0.5f
    fun centerY() = (top + bottom) * 0.5f
    val isEmpty: Boolean get() = left >= right || top >= bottom
    fun set(l: Float, t: Float, r: Float, b: Float) { left = l; top = t; right = r; bottom = b }
    fun set(r: RectF) = set(r.left, r.top, r.right, r.bottom)
    fun set(r: Rect) = set(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat())
    fun setEmpty() = set(0f, 0f, 0f, 0f)
    fun offset(dx: Float, dy: Float) { left += dx; right += dx; top += dy; bottom += dy }
    fun offsetTo(x: Float, y: Float) { right += x - left; bottom += y - top; left = x; top = y }
    fun inset(dx: Float, dy: Float) { left += dx; right -= dx; top += dy; bottom -= dy }
    fun contains(x: Float, y: Float) = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom
    fun contains(r: RectF) = !isEmpty && left <= r.left && top <= r.top && right >= r.right && bottom >= r.bottom
    fun intersects(l: Float, t: Float, r: Float, b: Float) = left < r && l < right && top < b && t < bottom
    fun intersect(l: Float, t: Float, r: Float, b: Float): Boolean {
        if (!intersects(l, t, r, b)) return false
        left = max(left, l); top = max(top, t); right = min(right, r); bottom = min(bottom, b); return true
    }
    fun intersect(r: RectF) = intersect(r.left, r.top, r.right, r.bottom)
    fun union(l: Float, t: Float, r: Float, b: Float) {
        if (l >= r || t >= b) return
        if (isEmpty) { set(l, t, r, b); return }
        left = min(left, l); top = min(top, t); right = max(right, r); bottom = max(bottom, b)
    }
    fun union(r: RectF) = union(r.left, r.top, r.right, r.bottom)
    fun union(x: Float, y: Float) { left = min(left, x); top = min(top, y); right = max(right, x); bottom = max(bottom, y) }
    fun sort() {
        if (left > right) { val t = left; left = right; right = t }
        if (top > bottom) { val t = top; top = bottom; bottom = t }
    }
    fun round(dst: Rect) = dst.set(Math.round(left), Math.round(top), Math.round(right), Math.round(bottom))
    fun roundOut(dst: Rect) = dst.set(Math.floor(left.toDouble()).toInt(), Math.floor(top.toDouble()).toInt(),
        Math.ceil(right.toDouble()).toInt(), Math.ceil(bottom.toDouble()).toInt())

    internal fun sk() = org.jetbrains.skia.Rect.makeLTRB(left, top, right, bottom)
    override fun toString() = "RectF($left, $top, $right, $bottom)"
    override fun equals(other: Any?) = other is RectF && other.left == left && other.top == top && other.right == right && other.bottom == bottom
    override fun hashCode() = ((left.hashCode() * 31 + top.hashCode()) * 31 + right.hashCode()) * 31 + bottom.hashCode()
}

class Rect(
    @JvmField var left: Int = 0,
    @JvmField var top: Int = 0,
    @JvmField var right: Int = 0,
    @JvmField var bottom: Int = 0,
) {
    constructor(r: Rect) : this(r.left, r.top, r.right, r.bottom)

    fun width() = right - left
    fun height() = bottom - top
    fun centerX() = (left + right) shr 1
    fun centerY() = (top + bottom) shr 1
    fun exactCenterX() = (left + right) * 0.5f
    fun exactCenterY() = (top + bottom) * 0.5f
    val isEmpty: Boolean get() = left >= right || top >= bottom
    fun set(l: Int, t: Int, r: Int, b: Int) { left = l; top = t; right = r; bottom = b }
    fun set(r: Rect) = set(r.left, r.top, r.right, r.bottom)
    fun setEmpty() = set(0, 0, 0, 0)
    fun offset(dx: Int, dy: Int) { left += dx; right += dx; top += dy; bottom += dy }
    fun inset(dx: Int, dy: Int) { left += dx; right -= dx; top += dy; bottom -= dy }
    fun contains(x: Int, y: Int) = left < right && top < bottom && x >= left && x < right && y >= top && y < bottom

    internal fun sk() = org.jetbrains.skia.Rect.makeLTRB(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())
    override fun toString() = "Rect($left, $top, $right, $bottom)"
}

class PointF(@JvmField var x: Float = 0f, @JvmField var y: Float = 0f) {
    fun set(x: Float, y: Float) { this.x = x; this.y = y }
}

/** A 3x3 matrix stored like Skia's (and Android's): [scaleX, skewX, transX, skewY, scaleY, transY, p0, p1, p2]. */
class Matrix() {
    @JvmField internal val m = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    constructor(src: Matrix?) : this() { if (src != null) set(src) }

    val isIdentity: Boolean get() = m[0] == 1f && m[1] == 0f && m[2] == 0f && m[3] == 0f && m[4] == 1f && m[5] == 0f && m[6] == 0f && m[7] == 0f && m[8] == 1f

    fun reset() { m[0] = 1f; m[1] = 0f; m[2] = 0f; m[3] = 0f; m[4] = 1f; m[5] = 0f; m[6] = 0f; m[7] = 0f; m[8] = 1f }
    fun set(src: Matrix?) { if (src == null) reset() else src.m.copyInto(m) }
    fun getValues(out: FloatArray) { m.copyInto(out, 0, 0, 9) }
    fun setValues(v: FloatArray) { v.copyInto(m, 0, 0, 9) }

    private fun load(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) {
        m[0] = a; m[1] = b; m[2] = c; m[3] = d; m[4] = e; m[5] = f; m[6] = 0f; m[7] = 0f; m[8] = 1f
    }

    fun setTranslate(dx: Float, dy: Float) = load(1f, 0f, dx, 0f, 1f, dy)
    fun setScale(sx: Float, sy: Float) = load(sx, 0f, 0f, 0f, sy, 0f)
    fun setScale(sx: Float, sy: Float, px: Float, py: Float) = load(sx, 0f, px - sx * px, 0f, sy, py - sy * py)
    fun setRotate(deg: Float) = setRotate(deg, 0f, 0f)
    fun setRotate(deg: Float, px: Float, py: Float) {
        val r = Math.toRadians(deg.toDouble()); val c = Math.cos(r).toFloat(); val s = Math.sin(r).toFloat()
        load(c, -s, px - c * px + s * py, s, c, py - s * px - c * py)
    }
    fun setSkew(kx: Float, ky: Float) = load(1f, kx, 0f, ky, 1f, 0f)
    fun setConcat(a: Matrix, b: Matrix) { val r = mul(a.m, b.m); r.copyInto(m) }

    // post: this = other * this   pre: this = this * other
    private fun post(o: FloatArray) { mul(o, m).copyInto(m) }
    private fun pre(o: FloatArray) { mul(m, o).copyInto(m) }
    private fun t(dx: Float, dy: Float) = floatArrayOf(1f, 0f, dx, 0f, 1f, dy, 0f, 0f, 1f)
    private fun s(sx: Float, sy: Float, px: Float, py: Float) = floatArrayOf(sx, 0f, px - sx * px, 0f, sy, py - sy * py, 0f, 0f, 1f)
    private fun r(deg: Float, px: Float, py: Float): FloatArray {
        val a = Math.toRadians(deg.toDouble()); val c = Math.cos(a).toFloat(); val sn = Math.sin(a).toFloat()
        return floatArrayOf(c, -sn, px - c * px + sn * py, sn, c, py - sn * px - c * py, 0f, 0f, 1f)
    }

    fun postTranslate(dx: Float, dy: Float): Boolean { post(t(dx, dy)); return true }
    fun postScale(sx: Float, sy: Float): Boolean { post(s(sx, sy, 0f, 0f)); return true }
    fun postScale(sx: Float, sy: Float, px: Float, py: Float): Boolean { post(s(sx, sy, px, py)); return true }
    fun postRotate(deg: Float): Boolean { post(r(deg, 0f, 0f)); return true }
    fun postRotate(deg: Float, px: Float, py: Float): Boolean { post(r(deg, px, py)); return true }
    fun postSkew(kx: Float, ky: Float): Boolean { post(floatArrayOf(1f, kx, 0f, ky, 1f, 0f, 0f, 0f, 1f)); return true }
    fun postConcat(o: Matrix): Boolean { post(o.m); return true }
    fun preTranslate(dx: Float, dy: Float): Boolean { pre(t(dx, dy)); return true }
    fun preScale(sx: Float, sy: Float): Boolean { pre(s(sx, sy, 0f, 0f)); return true }
    fun preScale(sx: Float, sy: Float, px: Float, py: Float): Boolean { pre(s(sx, sy, px, py)); return true }
    fun preRotate(deg: Float): Boolean { pre(r(deg, 0f, 0f)); return true }
    fun preRotate(deg: Float, px: Float, py: Float): Boolean { pre(r(deg, px, py)); return true }
    fun preConcat(o: Matrix): Boolean { pre(o.m); return true }

    fun mapPoints(pts: FloatArray) = mapPoints(pts, 0, pts, 0, pts.size / 2)
    fun mapPoints(dst: FloatArray, src: FloatArray) = mapPoints(dst, 0, src, 0, src.size / 2)
    fun mapPoints(dst: FloatArray, dstIndex: Int, src: FloatArray, srcIndex: Int, count: Int) {
        for (i in 0 until count) {
            val x = src[srcIndex + 2 * i]; val y = src[srcIndex + 2 * i + 1]
            var w = m[6] * x + m[7] * y + m[8]; if (w == 0f) w = 1f
            dst[dstIndex + 2 * i] = (m[0] * x + m[1] * y + m[2]) / w
            dst[dstIndex + 2 * i + 1] = (m[3] * x + m[4] * y + m[5]) / w
        }
    }
    fun mapRect(r: RectF): Boolean = mapRect(r, r)
    fun mapRect(dst: RectF, src: RectF): Boolean {
        val p = floatArrayOf(src.left, src.top, src.right, src.top, src.right, src.bottom, src.left, src.bottom)
        mapPoints(p)
        dst.set(min(min(p[0], p[2]), min(p[4], p[6])), min(min(p[1], p[3]), min(p[5], p[7])),
            max(max(p[0], p[2]), max(p[4], p[6])), max(max(p[1], p[3]), max(p[5], p[7])))
        return m[1] == 0f && m[3] == 0f
    }
    fun invert(out: Matrix): Boolean {
        val a = m
        val det = a[0] * (a[4] * a[8] - a[5] * a[7]) - a[1] * (a[3] * a[8] - a[5] * a[6]) + a[2] * (a[3] * a[7] - a[4] * a[6])
        if (det == 0f || det.isNaN()) return false
        val i = 1f / det
        out.m[0] = (a[4] * a[8] - a[5] * a[7]) * i; out.m[1] = (a[2] * a[7] - a[1] * a[8]) * i; out.m[2] = (a[1] * a[5] - a[2] * a[4]) * i
        out.m[3] = (a[5] * a[6] - a[3] * a[8]) * i; out.m[4] = (a[0] * a[8] - a[2] * a[6]) * i; out.m[5] = (a[2] * a[3] - a[0] * a[5]) * i
        out.m[6] = (a[3] * a[7] - a[4] * a[6]) * i; out.m[7] = (a[1] * a[6] - a[0] * a[7]) * i; out.m[8] = (a[0] * a[4] - a[1] * a[3]) * i
        return true
    }

    internal fun sk() = org.jetbrains.skia.Matrix33(*m)

    companion object {
        const val MSCALE_X = 0; const val MSKEW_X = 1; const val MTRANS_X = 2
        const val MSKEW_Y = 3; const val MSCALE_Y = 4; const val MTRANS_Y = 5
        internal fun mul(a: FloatArray, b: FloatArray): FloatArray {
            val r = FloatArray(9)
            for (row in 0..2) for (col in 0..2) r[row * 3 + col] = a[row * 3] * b[col] + a[row * 3 + 1] * b[3 + col] + a[row * 3 + 2] * b[6 + col]
            return r
        }
    }
}
