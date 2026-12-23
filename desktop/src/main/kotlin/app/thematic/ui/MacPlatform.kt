package app.thematic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.savedstate.read

/** The drawing code's canvas, from a Compose canvas (on the Mac, the Skia canvas Compose draws with). */
fun androidx.compose.ui.graphics.Canvas.asAndroid(): android.graphics.Canvas = android.graphics.Canvas(nativeCanvas, 0, 0)

/** The phone's `arguments?.getString(key)` on a page's navigation arguments. */
fun androidx.savedstate.SavedState.getString(key: String): String? = read { getStringOrNull(key) }

/** This copy is the computer app (a Mac, Windows or Linux). */
const val IS_DESKTOP = true

/** This copy runs on Windows. */
val IS_WINDOWS: Boolean = app.thematic.desktop.isWindows

/** This copy runs on Linux. */
val IS_LINUX: Boolean = app.thematic.desktop.isLinux

/** A PC, Windows or Linux: nothing to switch on first, a taskbar or panel instead of a Dock. */
val IS_PC: Boolean = IS_WINDOWS || IS_LINUX

/** The words for this device: the Mac's, or Windows' where they differ (Linux says them its own way, [linuxWords]). */
fun onMac(@Suppress("UNUSED_PARAMETER") phone: String, mac: String, win: String = mac): String =
    if (IS_LINUX) linuxWords(win) else if (IS_WINDOWS) win else mac

/**
 * Windows' words as Linux people say them: a computer rather than a PC, the panel rather than the taskbar (every
 * Linux desktop has one, along the top or the bottom), the menu button rather than Start.
 */
fun linuxWords(win: String): String = win
    .replace(PCS, "computer's")
    .replace(PC, "computer")
    .replace("Taskbar", "Panel").replace("taskbar", "panel")
    .replace(START, "Menu button").replace("Start button", "menu button")

private val START = Regex("^Start button")
private val PCS = Regex("""\bPC's\b""")
private val PC = Regex("""\bPC\b""")

/** A thin bar beside a long list, always there while the list goes on below: a mouse wheel's page shows it scrolls. */
@androidx.compose.runtime.Composable
fun ListScrollbar(state: androidx.compose.foundation.lazy.LazyListState, modifier: androidx.compose.ui.Modifier) {
    androidx.compose.foundation.VerticalScrollbar(
        androidx.compose.foundation.rememberScrollbarAdapter(state),
        modifier.testTag("scrollbar"),
        style = androidx.compose.foundation.ScrollbarStyle(
            minimalHeight = 48.dp, thickness = 6.dp, shape = Shapes.pill, hoverDurationMillis = 150,
            unhoverColor = Ink.ink.copy(alpha = 0.25f), hoverColor = Ink.ink.copy(alpha = 0.5f),
        ),
    )
}

/** The Mac's own settings: their little sounds (off, only when you play, or all) and how loud. */
@androidx.compose.runtime.Composable
fun MacToggles() {
    val prefs = app.thematic.desktop.MacPrefs
    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(top = 8.dp).testTag("mac-sounds")) {
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(if (prefs.sounds == app.thematic.desktop.Sounds.OFF) "🔇" else "🔈", style = Type.body); SpacerW(10.dp)
            Text("Sounds", style = Type.body, color = Ink.ink)
        }
        SpacerH(8.dp)
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.cream).padding(4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            for (s in app.thematic.desktop.Sounds.entries) {
                val on = s == prefs.sounds
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.weight(1f).height(40.dp).clip(Shapes.pill).background(if (on) Ink.ink else Ink.cream)
                        .squishy { prefs.pickSounds(s) }.testTag("sounds-${s.name.lowercase()}"),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { Text(s.title, style = Type.button, color = if (on) Ink.onInk else Ink.soft) }
            }
        }
        if (prefs.sounds != app.thematic.desktop.Sounds.OFF) {
            androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.padding(top = 4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("🔉", style = Type.body)
                FlatSlider(prefs.volume, androidx.compose.ui.Modifier.weight(1f), name = "Volume", onDone = { prefs.setVolume(prefs.volume, true) }) { v -> prefs.setVolume(v, false) }
            }
        }
        // a window filling the screen (as the phone's "inside apps"): stay, only the bar's, or step out of the way
        SpacerH(18.dp)
        androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("🖥", style = Type.body); SpacerW(10.dp)
            Text("When a window fills the screen", style = Type.body, color = Ink.ink)
        }
        SpacerH(8.dp)
        androidx.compose.foundation.layout.Row(
            androidx.compose.ui.Modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.cream).padding(4.dp),
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp),
        ) {
            for ((v, title) in listOf(
                app.thematic.engine.InApps.FOLLOW to "Stay",
                app.thematic.engine.InApps.STATUS_BAR to onMac("", "Menu bar only", "Taskbar only"),
                app.thematic.engine.InApps.HIDE to "Hide",
            )) {
                val on = v == prefs.inApps
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.weight(1f).height(40.dp).clip(Shapes.pill).background(if (on) Ink.ink else Ink.cream)
                        .squishy { prefs.pickInApps(v) }.testTag("inapps-${v.name.lowercase()}"),
                    contentAlignment = androidx.compose.ui.Alignment.Center,
                ) { Text(title, style = Type.button, color = if (on) Ink.onInk else Ink.soft) }
            }
        }
        // Linux without a tray in its panel: the only place left to put Floofs away
        if (app.thematic.desktop.isLinux && !app.thematic.desktop.LinuxDesk.inTray) {
            SpacerH(16.dp)
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxWidth().height(44.dp).clip(Shapes.pill).background(Ink.cream)
                    .squishy { app.thematic.desktop.LinuxDesk.quit() }.testTag("quit"),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) { Text("Quit Floofs", style = Type.button, color = Ink.ink) }
        }
    }
}

/** A little sound, if they're turned on in Settings. */
fun macSound(name: String, strength: Float) = app.thematic.desktop.MacSound.play(name, strength)

/** Asks for the microphone (talking with a floof): a computer asks by itself when it's first used, so this says yes. */
@androidx.compose.runtime.Composable
fun rememberMicAsk(): ((Boolean) -> Unit) -> Unit = { answer -> answer(true) }
