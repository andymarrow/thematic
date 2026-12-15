package app.thematic.ui

import androidx.compose.ui.graphics.nativeCanvas

/** The drawing code's canvas, from a Compose canvas (the Mac app has its own version of this file). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = nativeCanvas
