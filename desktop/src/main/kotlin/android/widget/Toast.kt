package android.widget

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** A short message at the bottom of the Floofs window (the Mac app shows [Toast.now]). */
class Toast private constructor(val text: CharSequence) {
    fun show() { now.value = text.toString(); shownAt = System.currentTimeMillis() }

    companion object {
        const val LENGTH_SHORT = 0
        const val LENGTH_LONG = 1
        val now = MutableStateFlow<String?>(null)
        var shownAt = 0L
        @JvmStatic fun makeText(ctx: Context?, text: CharSequence, duration: Int) = Toast(text)
        @JvmStatic fun makeText(ctx: Context?, resId: Int, duration: Int) = Toast(app.thematic.R.text(resId))
    }
}
