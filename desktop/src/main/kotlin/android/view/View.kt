// The phone screen the previews imagine: a typical tall phone with a hole-punch camera. On a Mac the phone code
// asks these to describe "the device"; the answers only shape the little phone drawn in the previews.
package android.view

import android.graphics.Point
import android.graphics.Rect

class WindowManager private constructor() {
    val currentWindowMetrics = WindowMetrics()
    val maximumWindowMetrics = WindowMetrics()
    @Suppress("DEPRECATION") val defaultDisplay = Display()

    companion object { val instance = WindowManager() }

    class LayoutParams {
        companion object {
            const val TYPE_ACCESSIBILITY_OVERLAY = 2032
            const val TYPE_APPLICATION_OVERLAY = 2038
        }
    }
}

class WindowMetrics {
    val bounds = Rect(0, 0, 1080, 2400)
    val windowInsets = WindowInsets()
    val density = 2.75f
}

class Insets(@JvmField val left: Int, @JvmField val top: Int, @JvmField val right: Int, @JvmField val bottom: Int)

class DisplayCutout {
    val boundingRects: List<Rect> = listOf(Rect(510, 30, 570, 90))
}

class RoundedCorner(val radius: Int) {
    companion object {
        const val POSITION_TOP_LEFT = 0
        const val POSITION_TOP_RIGHT = 1
        const val POSITION_BOTTOM_RIGHT = 2
        const val POSITION_BOTTOM_LEFT = 3
    }
}

class WindowInsets {
    val displayCutout: DisplayCutout? = DisplayCutout()
    fun getInsets(type: Int): Insets = when (type) {
        Type.statusBars() -> Insets(0, 118, 0, 0)
        Type.navigationBars() -> Insets(0, 0, 0, 63)
        else -> Insets(0, 0, 0, 0)
    }
    fun getRoundedCorner(position: Int): RoundedCorner? = RoundedCorner(110)

    object Type {
        @JvmStatic fun statusBars() = 1
        @JvmStatic fun navigationBars() = 2
        @JvmStatic fun systemBars() = 3
        @JvmStatic fun ime() = 8
        @JvmStatic fun displayCutout() = 128
    }
}

class Display {
    val refreshRate: Float = 120f
    val cutout: DisplayCutout? = DisplayCutout()
    fun getRealSize(p: Point) { p.x = 1080; p.y = 2400 }
    val width = 1080
    val height = 2400
}

open class View {
    open fun invalidate() {}
    open fun postInvalidateOnAnimation() {}
    open fun performHapticFeedback(@Suppress("UNUSED_PARAMETER") type: Int): Boolean = false
    companion object { val root = View() }
}

object HapticFeedbackConstants {
    const val LONG_PRESS = 0
    const val CONFIRM = 16
    const val CLOCK_TICK = 4
    const val KEYBOARD_TAP = 3
}
