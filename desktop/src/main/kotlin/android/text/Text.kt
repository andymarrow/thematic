package android.text

import android.graphics.Canvas
import android.graphics.Paint

open class TextPaint(flags: Int = 0) : Paint(flags)

object TextUtils {
    enum class TruncateAt { START, MIDDLE, END, MARQUEE }
    @JvmStatic fun isEmpty(s: CharSequence?) = s.isNullOrEmpty()
}

open class Layout {
    enum class Alignment { ALIGN_NORMAL, ALIGN_OPPOSITE, ALIGN_CENTER }
}

/** Word-wrapped text in a column, as the share cards use it: alignment, line spacing, a line limit with "…". */
class StaticLayout private constructor(
    private val text: String, private val paint: TextPaint, private val width: Int,
    private val align: Layout.Alignment, private val mult: Float, private val add: Float, private val maxLines: Int,
    private val ellipsize: TextUtils.TruncateAt?,
) : Layout() {
    private val lines = ArrayList<String>()
    private val lineH: Float

    init {
        val fm = paint.fontMetrics
        lineH = (fm.descent - fm.ascent) * mult + add
        for (para in text.split('\n')) breakPara(para)
        if (lines.size > maxLines) {
            val keep = lines.subList(0, maxLines).toMutableList()
            if (ellipsize != null) {
                var last = keep.last().trimEnd() + "…"
                while (last.length > 1 && paint.measureText(last) > width) last = last.dropLast(2).trimEnd() + "…"
                keep[keep.size - 1] = last
            }
            lines.clear(); lines.addAll(keep)
        }
    }

    private fun breakPara(p: String) {
        if (p.isEmpty()) { lines += ""; return }
        var line = ""
        for (word in p.split(' ')) {
            val tryLine = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(tryLine) <= width || line.isEmpty()) {
                if (line.isEmpty() && paint.measureText(word) > width) {
                    // a word longer than the column: cut it
                    var w = word
                    while (w.isNotEmpty()) {
                        var n = w.length
                        while (n > 1 && paint.measureText(w.substring(0, n)) > width) n--
                        lines += w.substring(0, n); w = w.substring(n)
                    }
                    line = ""
                } else line = tryLine
            } else { lines += line; line = word }
        }
        if (line.isNotEmpty()) lines += line
    }

    val lineCount: Int get() = lines.size
    val height: Int get() = Math.ceil((lines.size * lineH).toDouble()).toInt()
    fun getWidth() = width
    fun getLineWidth(i: Int): Float = paint.measureText(lines[i])

    fun draw(c: Canvas) {
        val fm = paint.fontMetrics
        val keep = paint.textAlign
        paint.textAlign = Paint.Align.LEFT
        for ((i, s) in lines.withIndex()) {
            val w = paint.measureText(s)
            val x = when (align) {
                Alignment.ALIGN_NORMAL -> 0f
                Alignment.ALIGN_CENTER -> (width - w) / 2f
                Alignment.ALIGN_OPPOSITE -> width - w
            }
            c.drawText(s, x, i * lineH - fm.ascent, paint)
        }
        paint.textAlign = keep
    }

    class Builder private constructor(private val text: CharSequence, private val paint: TextPaint, private val width: Int) {
        private var align = Alignment.ALIGN_NORMAL
        private var mult = 1f
        private var add = 0f
        private var maxLines = Int.MAX_VALUE
        private var ellipsize: TextUtils.TruncateAt? = null

        fun setAlignment(a: Alignment) = also { align = a }
        fun setLineSpacing(spacingAdd: Float, spacingMult: Float) = also { add = spacingAdd; mult = spacingMult }
        fun setMaxLines(n: Int) = also { maxLines = n }
        fun setEllipsize(e: TextUtils.TruncateAt?) = also { ellipsize = e }
        fun setIncludePad(@Suppress("UNUSED_PARAMETER") b: Boolean) = this
        fun build() = StaticLayout(text.toString(), paint, width, align, mult, add, maxLines, ellipsize)

        companion object {
            @JvmStatic fun obtain(text: CharSequence, start: Int, end: Int, paint: TextPaint, width: Int) =
                Builder(text.subSequence(start, end), paint, width)
        }
    }
}
