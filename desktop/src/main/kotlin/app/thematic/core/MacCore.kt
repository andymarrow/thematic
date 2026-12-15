package app.thematic.core

import android.app.Activity
import androidx.compose.runtime.mutableIntStateOf

/** The phone checks its own screen is still drawing; a Mac window needs no such check. */
object Health {
    val shade = mutableIntStateOf(0)
    const val dotShift = 6
    fun start(@Suppress("UNUSED_PARAMETER") a: Activity) {}
    fun stop(@Suppress("UNUSED_PARAMETER") a: Activity) {}
}
