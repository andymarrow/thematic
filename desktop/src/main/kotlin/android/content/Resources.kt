package android.content.res

import android.util.DisplayMetrics

/** The phone's screen as the previews imagine it: a typical tall phone (1080 x 2400 at 2.75x). */
class Resources private constructor() {
    val displayMetrics = DisplayMetrics().also {
        it.widthPixels = 1080; it.heightPixels = 2400; it.density = 2.75f; it.densityDpi = 440; it.scaledDensity = 2.75f
    }
    val configuration = Configuration()

    fun getIdentifier(name: String, type: String, pkg: String): Int = when (name) {
        "status_bar_height" -> 1
        "navigation_bar_height" -> 2
        else -> 0
    }
    fun getDimensionPixelSize(id: Int): Int = when (id) { 1 -> 63; 2 -> 0; else -> 0 }
    fun getString(id: Int): String = app.thematic.R.text(id)

    class Configuration {
        var fontScale = 1f
        var uiMode = 0x10
    }

    companion object {
        private val one = Resources()
        val system: Resources get() = one
    }
}
