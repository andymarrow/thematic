package app.thematic.ui

import androidx.compose.ui.graphics.nativeCanvas

/** The drawing code's canvas, from a Compose canvas (the Mac app has its own version of this file). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = nativeCanvas

/** This copy runs on a Mac (the Mac app's version of this file says true). */
const val IS_MAC = false

/** The words for this device: the phone's here, the Mac's in the Mac app. */
fun onMac(phone: String, @Suppress("UNUSED_PARAMETER") mac: String): String = phone

/** The Mac lays out its own pretend desktop in the previews (the phone uses Mock.kt's home screen). */
fun macMockLayout(world: app.thematic.engine.World, w: Float, h: Float, strip: Boolean): Boolean = false

/** The Mac paints its own pretend desktop in the previews. */
fun macMockDraw(
    c: android.graphics.Canvas, world: app.thematic.engine.World, battery: Int, charging: Boolean, night: Boolean,
    strip: Boolean, typeface: android.graphics.Typeface?, wall: Int,
): Boolean = false

/** The Mac's preview frame (a laptop screen); never shown on the phone. */
@androidx.compose.runtime.Composable
fun MacScreenPreview(rig: PreviewRig, modifier: androidx.compose.ui.Modifier, width: androidx.compose.ui.unit.Dp, interactive: Boolean) {}

/** The Mac's den around the app's pages (squad strip and paper tabs); the phone shows the pages as they are. */
@androidx.compose.runtime.Composable
fun MacDen(
    @Suppress("UNUSED_PARAMETER") show: Boolean, @Suppress("UNUSED_PARAMETER") items: List<Tabs.Item>,
    @Suppress("UNUSED_PARAMETER") selId: String, @Suppress("UNUSED_PARAMETER") onSelect: (String) -> Unit,
    content: @androidx.compose.runtime.Composable () -> Unit,
) = content()

/** The Mac's own switches (little sounds); the phone has none. */
@androidx.compose.runtime.Composable
fun MacToggles() {}

/** A little sound on the Mac (when its owner turned them on); the phone has none. */
@Suppress("UNUSED_PARAMETER")
fun macSound(name: String, strength: Float) {}
