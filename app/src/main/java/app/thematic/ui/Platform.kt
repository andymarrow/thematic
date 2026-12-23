package app.thematic.ui

import androidx.compose.ui.graphics.nativeCanvas

/** The drawing code's canvas, from a Compose canvas (the Mac app has its own version of this file). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = nativeCanvas

/** This copy is the computer app, on a Mac, Windows or Linux (the computer app's version of this file says true). */
const val IS_DESKTOP = false

/** This copy runs on Windows (the computer app decides when it starts). */
const val IS_WINDOWS = false

/** This copy runs on Linux (the computer app decides when it starts). */
const val IS_LINUX = false

/** A PC, Windows or Linux (the computer app decides when it starts). */
const val IS_PC = false

/** The words for this device: the phone's here; the Mac's or Windows' ([win], when it differs) in the computer app. */
fun onMac(phone: String, @Suppress("UNUSED_PARAMETER") mac: String, @Suppress("UNUSED_PARAMETER") win: String = mac): String = phone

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

/** A thin bar beside a long list on the computer, so it plainly goes on below; a phone's lists need none. */
@androidx.compose.runtime.Composable
fun ListScrollbar(
    @Suppress("UNUSED_PARAMETER") state: androidx.compose.foundation.lazy.LazyListState,
    @Suppress("UNUSED_PARAMETER") modifier: androidx.compose.ui.Modifier,
) {}

/** The Mac's own switches (little sounds); the phone has none. */
@androidx.compose.runtime.Composable
fun MacToggles() {}

/** A little sound on the Mac (when its owner turned them on); the phone has none. */
@Suppress("UNUSED_PARAMETER")
fun macSound(name: String, strength: Float) {}

/**
 * Asks for the microphone (talking with a floof): the answer comes to the function handed in, true when it may be
 * used. Asks Android only the first time; the computer app's version of this file just says yes (the computer asks
 * by itself when the microphone is first used).
 */
@androidx.compose.runtime.Composable
fun rememberMicAsk(): ((Boolean) -> Unit) -> Unit {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val waiting = androidx.compose.runtime.remember { arrayOfNulls<(Boolean) -> Unit>(1) }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { ok -> waiting[0]?.invoke(ok); waiting[0] = null }
    return androidx.compose.runtime.remember(launcher) {
        { answer: (Boolean) -> Unit ->
            if (androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED) answer(true)
            else { waiting[0] = answer; launcher.launch(android.Manifest.permission.RECORD_AUDIO) }
        }
    }
}
