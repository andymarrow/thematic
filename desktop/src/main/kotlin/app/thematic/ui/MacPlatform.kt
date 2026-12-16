package app.thematic.ui

import androidx.compose.ui.graphics.nativeCanvas
import androidx.savedstate.read

/** The drawing code's canvas, from a Compose canvas (on the Mac, the Skia canvas Compose draws with). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = android.graphics.Canvas(nativeCanvas, 0, 0)

/** The phone's `arguments?.getString(key)` on a page's navigation arguments. */
fun androidx.savedstate.SavedState.getString(key: String): String? = read { getStringOrNull(key) }

/** This copy runs on a Mac. */
const val IS_MAC = true

/** The words for this device: the Mac's. */
fun onMac(@Suppress("UNUSED_PARAMETER") phone: String, mac: String): String = mac

/** The Mac's own switches: little sounds when you play with them. */
@androidx.compose.runtime.Composable
fun MacToggles() {
    ToggleRow("🔈", "Little sounds", app.thematic.desktop.MacPrefs.sounds) { v -> app.thematic.desktop.MacPrefs.switchSounds(v) }
}
