package app.thematic.ui

import androidx.compose.ui.graphics.nativeCanvas

/** The drawing code's canvas, from a Compose canvas (the Mac app has its own version of this file). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = nativeCanvas

/** This copy runs on a Mac (the Mac app's version of this file says true). */
const val IS_MAC = false

/** The words for this device: the phone's here, the Mac's in the Mac app. */
fun onMac(phone: String, @Suppress("UNUSED_PARAMETER") mac: String): String = phone
