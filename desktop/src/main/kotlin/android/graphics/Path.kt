package android.graphics

import org.jetbrains.skia.PathDirection
import org.jetbrains.skia.PathFillMode
import org.jetbrains.skia.PathOp
import org.jetbrains.skia.RRect

class Path() {
    enum class Direction { CW, CCW }
    enum class FillType { WINDING, EVEN_ODD, INVERSE_WINDING, INVERSE_EVEN_ODD }
    enum class Op { DIFFERENCE, INTERSECT, UNION, XOR, REVERSE_DIFFERENCE }

    @JvmField internal var sk = org.jetbrains.skia.Path()
    // Skia has no relative moves on this side, so the pen is tracked here.
    private var lx = 0f
    private var ly = 0f
    private var sx = 0f
    private var sy = 0f

    constructor(src: Path?) : this() { if (src != null) set(src) }

    var fillType: FillType
        get() = when (sk.fillMode) {
            PathFillMode.WINDING -> FillType.WINDING
            PathFillMode.EVEN_ODD -> FillType.EVEN_ODD
            PathFillMode.INVERSE_WINDING -> FillType.INVERSE_WINDING
            PathFillMode.INVERSE_EVEN_ODD -> FillType.INVERSE_EVEN_ODD
        }
        set(v) {
            sk.fillMode = when (v) {
                FillType.WINDING -> PathFillMode.WINDING
                FillType.EVEN_ODD -> PathFillMode.EVEN_ODD
                FillType.INVERSE_WINDING -> PathFillMode.INVERSE_WINDING
                FillType.INVERSE_EVEN_ODD -> PathFillMode.INVERSE_EVEN_ODD
            }
        }

    val isEmpty: Boolean get() = sk.isEmpty
    val isInverseFillType: Boolean get() = fillType == FillType.INVERSE_WINDING || fillType == FillType.INVERSE_EVEN_ODD

    fun toggleInverseFillType() {
        fillType = when (fillType) {
            FillType.WINDING -> FillType.INVERSE_WINDING
            FillType.EVEN_ODD -> FillType.INVERSE_EVEN_ODD
            FillType.INVERSE_WINDING -> FillType.WINDING
            FillType.INVERSE_EVEN_ODD -> FillType.EVEN_ODD
        }
    }

    fun reset() { val f = sk.fillMode; sk.reset(); sk.fillMode = PathFillMode.WINDING; if (f != PathFillMode.WINDING) Unit; lx = 0f; ly = 0f; sx = 0f; sy = 0f }
    fun rewind() { sk.rewind(); lx = 0f; ly = 0f; sx = 0f; sy = 0f }
    fun set(src: Path) {
        if (src === this) return
        sk = org.jetbrains.skia.Path().also { it.addPath(src.sk, false); it.fillMode = src.sk.fillMode }
        lx = src.lx; ly = src.ly; sx = src.sx; sy = src.sy
    }
    fun incReserve(extra: Int) = Unit

    fun moveTo(x: Float, y: Float) { sk.moveTo(x, y); lx = x; ly = y; sx = x; sy = y }
    fun rMoveTo(dx: Float, dy: Float) = moveTo(lx + dx, ly + dy)
    fun lineTo(x: Float, y: Float) { sk.lineTo(x, y); lx = x; ly = y }
    fun rLineTo(dx: Float, dy: Float) = lineTo(lx + dx, ly + dy)
    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) { sk.quadTo(x1, y1, x2, y2); lx = x2; ly = y2 }
    fun rQuadTo(dx1: Float, dy1: Float, dx2: Float, dy2: Float) = quadTo(lx + dx1, ly + dy1, lx + dx2, ly + dy2)
    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) { sk.cubicTo(x1, y1, x2, y2, x3, y3); lx = x3; ly = y3 }
    fun rCubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) =
        cubicTo(lx + x1, ly + y1, lx + x2, ly + y2, lx + x3, ly + y3)
    fun close() { sk.closePath(); lx = sx; ly = sy }

    private fun pen() {
        val p = sk.lastPt
        lx = p.x; ly = p.y
    }

    fun arcTo(oval: RectF, startAngle: Float, sweepAngle: Float, forceMoveTo: Boolean) {
        sk.arcTo(oval.sk(), startAngle, sweepAngle, forceMoveTo); pen()
    }
    fun arcTo(oval: RectF, startAngle: Float, sweepAngle: Float) = arcTo(oval, startAngle, sweepAngle, false)
    fun arcTo(l: Float, t: Float, r: Float, b: Float, startAngle: Float, sweepAngle: Float, forceMoveTo: Boolean) =
        arcTo(RectF(l, t, r, b), startAngle, sweepAngle, forceMoveTo)

    fun addArc(oval: RectF, startAngle: Float, sweepAngle: Float) { sk.addArc(oval.sk(), startAngle, sweepAngle); pen() }
    fun addArc(l: Float, t: Float, r: Float, b: Float, startAngle: Float, sweepAngle: Float) = addArc(RectF(l, t, r, b), startAngle, sweepAngle)

    private fun dir(d: Direction) = if (d == Direction.CW) PathDirection.CLOCKWISE else PathDirection.COUNTER_CLOCKWISE

    fun addCircle(x: Float, y: Float, radius: Float, d: Direction) { sk.addCircle(x, y, radius, dir(d)); pen() }
    fun addOval(oval: RectF, d: Direction) { sk.addOval(oval.sk(), dir(d), 1); pen() }
    fun addOval(l: Float, t: Float, r: Float, b: Float, d: Direction) = addOval(RectF(l, t, r, b), d)
    fun addRect(rect: RectF, d: Direction) { sk.addRect(rect.sk(), dir(d), 0); pen() }
    fun addRect(l: Float, t: Float, r: Float, b: Float, d: Direction) = addRect(RectF(l, t, r, b), d)
    fun addRoundRect(rect: RectF, rx: Float, ry: Float, d: Direction) {
        sk.addRRect(RRect.makeLTRB(rect.left, rect.top, rect.right, rect.bottom, rx, ry), dir(d), if (d == Direction.CW) 6 else 7); pen()
    }
    fun addRoundRect(l: Float, t: Float, r: Float, b: Float, rx: Float, ry: Float, d: Direction) = addRoundRect(RectF(l, t, r, b), rx, ry, d)
    fun addRoundRect(rect: RectF, radii: FloatArray, d: Direction) {
        sk.addRRect(RRect.makeComplexLTRB(rect.left, rect.top, rect.right, rect.bottom, radii.copyOf(8)), dir(d), if (d == Direction.CW) 6 else 7); pen()
    }
    fun addRoundRect(l: Float, t: Float, r: Float, b: Float, radii: FloatArray, d: Direction) = addRoundRect(RectF(l, t, r, b), radii, d)

    fun addPath(src: Path) { sk.addPath(src.sk, false); pen() }
    fun addPath(src: Path, dx: Float, dy: Float) { sk.addPath(src.sk, dx, dy, false); pen() }
    fun addPath(src: Path, matrix: Matrix) { sk.addPath(src.sk, matrix.sk(), false); pen() }

    fun offset(dx: Float, dy: Float) { sk.offset(dx, dy, null); lx += dx; ly += dy; sx += dx; sy += dy }
    fun offset(dx: Float, dy: Float, dst: Path?) {
        if (dst == null || dst === this) { offset(dx, dy); return }
        dst.set(this); dst.offset(dx, dy)
    }
    fun transform(matrix: Matrix) { sk.transform(matrix.sk(), true); pen() }
    fun transform(matrix: Matrix, dst: Path?) {
        if (dst == null || dst === this) { transform(matrix); return }
        dst.set(this); dst.transform(matrix)
    }

    @Suppress("UNUSED_PARAMETER")
    fun computeBounds(bounds: RectF, exact: Boolean) {
        if (sk.isEmpty) { bounds.set(0f, 0f, 0f, 0f); return }
        val b = sk.bounds
        bounds.set(b.left, b.top, b.right, b.bottom)
    }

    private fun skOp(op: Op) = when (op) {
        Op.DIFFERENCE -> PathOp.DIFFERENCE
        Op.INTERSECT -> PathOp.INTERSECT
        Op.UNION -> PathOp.UNION
        Op.XOR -> PathOp.XOR
        Op.REVERSE_DIFFERENCE -> PathOp.REVERSE_DIFFERENCE
    }

    fun op(path: Path, op: Op): Boolean = op(this, path, op)
    fun op(a: Path, b: Path, op: Op): Boolean {
        val r = org.jetbrains.skia.Path.makeCombining(a.sk, b.sk, skOp(op)) ?: return false
        sk = r; pen(); return true
    }
}

class PathMeasure() {
    private var m: org.jetbrains.skia.PathMeasure? = null
    private var closedForced = false

    constructor(path: Path?, forceClosed: Boolean) : this() { setPath(path, forceClosed) }

    fun setPath(path: Path?, forceClosed: Boolean) {
        closedForced = forceClosed
        m = if (path == null) null else org.jetbrains.skia.PathMeasure(path.sk, forceClosed, 1f)
    }

    val length: Float get() = m?.length ?: 0f

    fun getPosTan(distance: Float, pos: FloatArray?, tan: FloatArray?): Boolean {
        val pm = m ?: return false
        val d = distance.coerceIn(0f, pm.length)
        val p = pm.getPosition(d) ?: return false
        if (pos != null) { pos[0] = p.x; pos[1] = p.y }
        if (tan != null) { val t = pm.getTangent(d); if (t != null) { tan[0] = t.x; tan[1] = t.y } }
        return true
    }

    fun getSegment(startD: Float, stopD: Float, dst: Path, startWithMoveTo: Boolean): Boolean {
        // Not needed by the floofs; kept for completeness with a straight-line approximation.
        val pm = m ?: return false
        val a = startD.coerceIn(0f, pm.length); val b = stopD.coerceIn(0f, pm.length)
        if (a >= b) return false
        val steps = 24
        for (i in 0..steps) {
            val p = pm.getPosition(a + (b - a) * i / steps) ?: continue
            if (i == 0 && startWithMoveTo) dst.moveTo(p.x, p.y) else dst.lineTo(p.x, p.y)
        }
        return true
    }

    val isClosed: Boolean get() = m?.isClosed ?: false
    fun nextContour(): Boolean = m?.nextContour() ?: false
}
