package android.graphics.drawable

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect

open class Drawable {
    val bounds = Rect()
    open val intrinsicWidth: Int get() = 0
    open val intrinsicHeight: Int get() = 0
    fun setBounds(l: Int, t: Int, r: Int, b: Int) = bounds.set(l, t, r, b)
    open fun draw(c: Canvas) {}
}

class BitmapDrawable(val bitmap: Bitmap) : Drawable() {
    override val intrinsicWidth get() = bitmap.width
    override val intrinsicHeight get() = bitmap.height
    override fun draw(c: Canvas) = c.drawBitmap(bitmap, null, bounds, null)
}

class ColorDrawable(val color: Int) : Drawable()
