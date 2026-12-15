package android.app

import android.content.Context

/** The one window of the Mac app, seen by the phone code as its activity. */
open class Activity : Context() {
    open fun finish() {}
    open fun recreate() {}
    val isFinishing: Boolean get() = false
}
