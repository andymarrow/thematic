package app.thematic.desktop

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import app.thematic.character.Member
import app.thematic.engine.Portrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** Plain system colours: the window, the grouped rows, the text, one accent. */
private object Ui {
    val window = Color(0xFFF5F5F7)
    val group = Color(0xFFFFFFFF)
    val line = Color(0xFFE3E3E8)
    val ink = Color(0xFF1D1D1F)
    val soft = Color(0xFF6E6E73)
    val accent = Color(0xFFF2467D)
    val title = TextStyle(color = ink, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    val label = TextStyle(color = ink, fontSize = 13.sp)
    val small = TextStyle(color = soft, fontSize = 11.sp, textAlign = TextAlign.Center)
    val button = TextStyle(color = ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun SettingsWindow(app: Floofs, onClose: () -> Unit) {
    val d = app.display
    val w = 600f; val h = 640f
    val state = rememberWindowState(
        position = WindowPosition((d.box.l + (d.box.w - w) / 2f).dp, (d.box.t + (d.box.h - h) / 2.6f).dp),
        size = DpSize(w.dp, h.dp),
    )
    Window(onCloseRequest = onClose, title = "Floofs", state = state, resizable = false) {
        LaunchedEffect(Unit) { AppKit.activate(); window.toFront() }
        Settings(app, onDone = onClose)
    }
}

@Composable
fun Settings(app: Floofs, onDone: () -> Unit) {
    var squad by remember { mutableStateOf(app.squadMembers().map { it.id }) }
    var size by remember { mutableStateOf(app.prefs.size) }
    var atLogin by remember { mutableStateOf(LoginItem.on()) }
    var trusted by remember { mutableStateOf(MacScreen.trusted()) }
    val faces = remember { mutableStateMapOf<String, ImageBitmap>() }
    val all = remember { FreeOnMac.members() }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.Default) {
            for (m in all) runCatching {
                val bmp = Portrait.snap(m, 144, 144, typeface = Fonts.fredoka)
                faces[m.id] = bmp.asImage().toComposeImageBitmap()
            }
        }
    }
    LaunchedEffect(trusted) { while (!trusted) { delay(1500); trusted = MacScreen.trusted() } }

    Column(Modifier.fillMaxSize().background(Ui.window).padding(horizontal = 24.dp, vertical = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText("Your floofs", style = Ui.title, modifier = Modifier.weight(1f))
            BasicText("${squad.size} of ${FreeOnMac.FRIENDS}", style = Ui.label.copy(color = Ui.soft))
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ui.group).border(1.dp, Ui.line, RoundedCornerShape(10.dp))) {
            LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize().padding(10.dp)) {
                items(all, key = { it.id }) { m ->
                    val on = m.id in squad
                    val full = squad.size >= FreeOnMac.FRIENDS
                    Friend(m, faces[m.id], on, enabled = on || !full) {
                        squad = if (on) squad - m.id else squad + m.id
                        if (squad.isNotEmpty()) app.setSquad(squad)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Group {
            Line("Size") {
                Segments(listOf("Small" to 1.15f, "Medium" to 1.5f, "Large" to 1.95f), size) { size = it; app.setSize(it) }
            }
            Divider()
            Line("Open when you log in") {
                Toggle(atLogin) { atLogin = it; LoginItem.set(it) }
            }
            if (!trusted && isMac) {
                Divider()
                Line("Let them find your Dock and menu bar") {
                    Button("Allow") { MacScreen.askForAccess() }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Button("Done", primary = true, onClick = onDone)
        }
    }
}

@Composable
private fun Friend(m: Member, face: ImageBitmap?, on: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier.padding(6.dp).alpha(if (enabled) 1f else 0.4f).clickable(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(Color(0xFFF2F2F5))
                .border(if (on) 2.dp else 1.dp, if (on) Ui.accent else Ui.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (face != null) Image(face, m.name, Modifier.size(64.dp))
        }
        Spacer(Modifier.height(6.dp))
        BasicText(m.name, style = Ui.small.copy(color = if (on) Ui.ink else Ui.soft), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Ui.group).border(1.dp, Ui.line, RoundedCornerShape(10.dp))) { content() }
}

@Composable
private fun Divider() = Box(Modifier.fillMaxWidth().padding(start = 14.dp).height(1.dp).background(Ui.line))

@Composable
private fun Line(label: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicText(label, style = Ui.label, modifier = Modifier.weight(1f))
        control()
    }
}

@Composable
private fun Segments(options: List<Pair<String, Float>>, value: Float, onPick: (Float) -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(7.dp)).background(Color(0xFFE8E8ED)).padding(2.dp)) {
        for ((label, v) in options) {
            val on = kotlin.math.abs(v - value) < 0.01f
            Box(
                Modifier.clip(RoundedCornerShape(6.dp)).background(if (on) Color.White else Color.Transparent)
                    .border(if (on) 1.dp else 0.dp, if (on) Ui.line else Color.Transparent, RoundedCornerShape(6.dp))
                    .clickable { onPick(v) }.padding(horizontal = 12.dp, vertical = 4.dp),
            ) { BasicText(label, style = Ui.label.copy(fontSize = 12.sp)) }
        }
    }
}

@Composable
private fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    Box(
        Modifier.width(38.dp).height(22.dp).clip(CircleShape).background(if (on) Ui.accent else Color(0xFFD9D9DE))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onChange(!on) }
            .padding(2.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White)) }
}

@Composable
private fun Button(label: String, primary: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(7.dp)).background(if (primary) Ui.accent else Color.White)
            .border(1.dp, if (primary) Ui.accent else Ui.line, RoundedCornerShape(7.dp))
            .clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 6.dp),
    ) { BasicText(label, style = Ui.button.copy(color = if (primary) Color.White else Ui.ink)) }
}

/** Opening at login: a small launch agent that opens the app when the person logs in. */
object LoginItem {
    private val plist get() = File(System.getProperty("user.home"), "Library/LaunchAgents/app.thematic.mac.plist")

    private fun bundle(): String? = ProcessHandle.current().info().command().orElse(null)
        ?.let { c -> c.indexOf(".app/").takeIf { it > 0 }?.let { c.substring(0, it + 4) } }

    fun on(): Boolean = isMac && plist.exists()

    fun set(on: Boolean) {
        if (!isMac) return
        runCatching {
            if (!on) { plist.delete(); return }
            val app = bundle() ?: "/Applications/Floofs.app"
            plist.parentFile.mkdirs()
            plist.writeText(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                  <key>Label</key><string>app.thematic.mac</string>
                  <key>ProgramArguments</key><array><string>/usr/bin/open</string><string>-a</string><string>$app</string></array>
                  <key>RunAtLoad</key><true/>
                </dict>
                </plist>
                """.trimIndent() + "\n",
            )
        }.onFailure { Log.w("login item: $it") }
    }
}
