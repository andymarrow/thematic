package android.graphics

/** android.graphics.Color's helpers: colours are ARGB ints, as on the phone. */
object Color {
    const val BLACK = 0xFF000000.toInt()
    const val WHITE = 0xFFFFFFFF.toInt()
    const val TRANSPARENT = 0
    const val RED = 0xFFFF0000.toInt()
    const val GREEN = 0xFF00FF00.toInt()
    const val BLUE = 0xFF0000FF.toInt()
    const val GRAY = 0xFF888888.toInt()
    const val LTGRAY = 0xFFCCCCCC.toInt()
    const val DKGRAY = 0xFF444444.toInt()
    const val YELLOW = 0xFFFFFF00.toInt()

    @JvmStatic fun alpha(c: Int) = (c ushr 24) and 0xFF
    @JvmStatic fun red(c: Int) = (c shr 16) and 0xFF
    @JvmStatic fun green(c: Int) = (c shr 8) and 0xFF
    @JvmStatic fun blue(c: Int) = c and 0xFF
    @JvmStatic fun argb(a: Int, r: Int, g: Int, b: Int) = (a.coerceIn(0, 255) shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)
    @JvmStatic fun argb(a: Float, r: Float, g: Float, b: Float) = argb((a * 255f + 0.5f).toInt(), (r * 255f + 0.5f).toInt(), (g * 255f + 0.5f).toInt(), (b * 255f + 0.5f).toInt())
    @JvmStatic fun rgb(r: Int, g: Int, b: Int) = argb(255, r, g, b)
    @JvmStatic fun parseColor(s: String): Int {
        val h = s.removePrefix("#")
        return when (h.length) {
            6 -> (0xFF000000 or h.toLong(16)).toInt()
            8 -> h.toLong(16).toInt()
            else -> throw IllegalArgumentException("Unknown color $s")
        }
    }

    @JvmStatic fun colorToHSV(c: Int, hsv: FloatArray) {
        val r = red(c) / 255f; val g = green(c) / 255f; val b = blue(c) / 255f
        val max = maxOf(r, g, b); val min = minOf(r, g, b); val d = max - min
        var h = when {
            d == 0f -> 0f
            max == r -> 60f * (((g - b) / d) % 6f)
            max == g -> 60f * ((b - r) / d + 2f)
            else -> 60f * ((r - g) / d + 4f)
        }
        if (h < 0f) h += 360f
        hsv[0] = h; hsv[1] = if (max == 0f) 0f else d / max; hsv[2] = max
    }
    @JvmStatic fun HSVToColor(hsv: FloatArray): Int = HSVToColor(255, hsv)
    @JvmStatic fun HSVToColor(alpha: Int, hsv: FloatArray): Int {
        val h = ((hsv[0] % 360f) + 360f) % 360f; val s = hsv[1].coerceIn(0f, 1f); val v = hsv[2].coerceIn(0f, 1f)
        val c = v * s; val x = c * (1f - Math.abs((h / 60f) % 2f - 1f)); val m = v - c
        val (r, g, b) = when ((h / 60f).toInt()) {
            0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x)
            3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
        }
        return argb(alpha, ((r + m) * 255f + 0.5f).toInt(), ((g + m) * 255f + 0.5f).toInt(), ((b + m) * 255f + 0.5f).toInt())
    }
}

class Point(@JvmField var x: Int = 0, @JvmField var y: Int = 0) {
    fun set(x: Int, y: Int) { this.x = x; this.y = y }
}

open class MaskFilter internal constructor() {
    internal open fun sk(): org.jetbrains.skia.MaskFilter? = null
}

class BlurMaskFilter(private val radius: Float, private val style: Blur) : MaskFilter() {
    enum class Blur { NORMAL, SOLID, OUTER, INNER }
    private val made by lazy {
        org.jetbrains.skia.MaskFilter.makeBlur(when (style) {
            Blur.NORMAL -> org.jetbrains.skia.FilterBlurMode.NORMAL
            Blur.SOLID -> org.jetbrains.skia.FilterBlurMode.SOLID
            Blur.OUTER -> org.jetbrains.skia.FilterBlurMode.OUTER
            Blur.INNER -> org.jetbrains.skia.FilterBlurMode.INNER
        }, radius / 2f, true)
    }
    override fun sk() = made
}
