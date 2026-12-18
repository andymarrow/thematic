package app.thematic.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import kotlinx.coroutines.flow.MutableStateFlow
import java.awt.MouseInfo
import java.awt.SystemTray
import java.awt.TrayIcon
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.awt.image.BaseMultiResolutionImage
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

/**
 * Floofs by the clock on Windows. As Windows' own guidance asks: a click opens Floofs; a right-click shows a short
 * menu, "Open Floofs" first and in bold, "Exit" last, ticks for what's switched on. The menu is drawn like Windows 11's
 * own (light or dark with the taskbar, rounded by Windows itself), not the old grey menus Java would show.
 */
object WinTray {
    /** Where the menu should open (screen points), or null when it's closed. */
    val menuAt = MutableStateFlow<IntArray?>(null)
    private var icon: TrayIcon? = null

    fun install(onOpen: () -> Unit) {
        if (icon != null || !runCatching { SystemTray.isSupported() }.getOrDefault(false)) return
        val img = picture() ?: return
        val t = TrayIcon(img, "Floofs")
        t.isImageAutoSize = true
        t.addMouseListener(object : MouseAdapter() {
            override fun mouseReleased(e: MouseEvent) {
                when (e.button) {
                    MouseEvent.BUTTON1 -> { menuAt.value = null; onOpen() }
                    MouseEvent.BUTTON3 -> {
                        // where the pointer is now, in the same points the windows use
                        val p = MouseInfo.getPointerInfo()?.location ?: return
                        menuAt.value = if (menuAt.value != null) null else intArrayOf(p.x, p.y)
                    }
                }
            }
        })
        runCatching { SystemTray.getSystemTray().add(t); icon = t }.onFailure { Log.w("tray: $it") }
    }

    /** Closing the window doesn't close Floofs: said once, the first time. */
    fun firstClose() {
        val i = icon ?: return
        if (!Floofs.life.anyOut || !MacPrefs.once("closed_note")) return
        runCatching { i.displayMessage("Your floofs are still out", "Open Floofs from Start any time.", TrayIcon.MessageType.NONE) }
    }

    fun remove() {
        icon?.let { i -> runCatching { SystemTray.getSystemTray().remove(i) } }
        icon = null
    }

    /**
     * The tray picture from Floofs.ico: Windows picks the size it needs (16 points at 100%, 24 at 150%, 32 at
     * 200%), and those small sizes were drawn for their size rather than shrunk from a big one.
     */
    private fun picture(): java.awt.Image? = runCatching {
        val bytes = WinTray::class.java.getResourceAsStream("/Floofs.ico")!!.use { it.readBytes() }
        val n = (bytes[4].toInt() and 0xFF) or ((bytes[5].toInt() and 0xFF) shl 8)
        fun int(at: Int) = (bytes[at].toInt() and 0xFF) or ((bytes[at + 1].toInt() and 0xFF) shl 8) or
            ((bytes[at + 2].toInt() and 0xFF) shl 16) or ((bytes[at + 3].toInt() and 0xFF) shl 24)
        val sizes = ArrayList<BufferedImage>()
        for (i in 0 until n) {
            val e = 6 + i * 16
            val len = int(e + 8); val off = int(e + 12)
            ImageIO.read(ByteArrayInputStream(bytes, off, len))?.let { if (it.width <= 64) sizes += it }
        }
        sizes.sortBy { it.width }
        if (sizes.isEmpty()) null else BaseMultiResolutionImage(*sizes.toTypedArray())
    }.onFailure { Log.w("tray picture: $it") }.getOrNull()
}

/** One line of the menu (Linux hands the same lines to its panel's own menu). */
internal class Line(val label: String, val bold: Boolean = false, val ticked: Boolean? = null, val act: () -> Unit)

/** The tray's menu: opens above the pointer, closes when you pick something, click elsewhere or press Esc. */
@Composable
fun WinTrayMenu(at: IntArray, lines: List<Any?>, onClose: () -> Unit) {
    val light = remember { WinScreen.lightSystem() }
    val bg = if (light) Color(0xFFF9F9F9) else Color(0xFF2C2C2C)
    val ink = if (light) Color(0xFF1A1A1A) else Color(0xFFFFFFFF)
    val hover = if (light) Color(0x0F000000) else Color(0x15FFFFFF)
    val rule = if (light) Color(0xFFE5E5E5) else Color(0xFF3D3D3D)
    val items = lines.size
    val seps = lines.count { it == null }
    val w = 256
    val h = 8 + (items - seps) * 36 + seps * 9
    // above the pointer, its left edge at the pointer (flipped when that runs off the screen)
    val d = Floofs.display
    val x = (if (at[0] + w > d.box.r - 4f) at[0] - w else at[0]).coerceIn(d.box.l.toInt() + 4, (d.box.r - w - 4f).toInt())
    val y = (at[1] - h - 8).coerceAtLeast(d.box.t.toInt() + 4)
    Window(
        onPreviewKeyEvent = { e -> if (e.type == KeyEventType.KeyDown && e.key == Key.Escape) { onClose(); true } else false },
        onKeyEvent = { false },
        create = {
            ComposeWindow().apply {
                type = java.awt.Window.Type.UTILITY // no taskbar button
                isUndecorated = true
                isAlwaysOnTop = true
                isResizable = false
                title = "Floofs"
                setBounds(x, y, w, h)
            }
        },
        dispose = { it.dispose() },
        update = { },
    ) {
        DisposableEffect(Unit) {
            val l = object : WindowAdapter() { override fun windowLostFocus(e: WindowEvent?) { onClose() } }
            window.addWindowFocusListener(l)
            onDispose { window.removeWindowFocusListener(l) }
        }
        LaunchedEffect(Unit) {
            WinScreen.menuLook(window, bg.toArgb24(), rule.toArgb24())
            WinScreen.foreground(window)
            window.toFront(); window.requestFocus()
        }
        Column(Modifier.fillMaxSize().background(bg).padding(vertical = 4.dp)) {
            for (line in lines) {
                if (line == null) {
                    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(1.dp).background(rule))
                    continue
                }
                val l = line as Line
                val src = remember { MutableInteractionSource() }
                val hovered by src.collectIsHoveredAsState()
                Row(
                    Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 4.dp).clip(RoundedCornerShape(4.dp))
                        .background(if (hovered) hover else Color.Transparent)
                        .hoverable(src).clickable(interactionSource = src, indication = null) { onClose(); l.act() },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(36.dp), contentAlignment = Alignment.Center) {
                        if (l.ticked == true) Canvas(Modifier.width(12.dp).height(12.dp)) {
                            val s = size.width
                            drawLine(ink, Offset(s * 0.08f, s * 0.55f), Offset(s * 0.38f, s * 0.85f), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                            drawLine(ink, Offset(s * 0.38f, s * 0.85f), Offset(s * 0.95f, s * 0.15f), strokeWidth = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        }
                    }
                    Text(l.label, color = ink, fontSize = 14.sp, fontWeight = if (l.bold) FontWeight.SemiBold else FontWeight.Normal)
                    Spacer(Modifier.width(12.dp))
                }
            }
        }
    }
}

private fun Color.toArgb24(): Int =
    ((red * 255f + 0.5f).toInt() shl 16) or ((green * 255f + 0.5f).toInt() shl 8) or (blue * 255f + 0.5f).toInt()

/** Builds the menu's lines (null is a divider). */
fun trayLines(
    tucked: Boolean, atLogin: Boolean,
    onOpen: () -> Unit, onCall: () -> Unit, onSnack: () -> Unit, onTuck: () -> Unit, onLogin: () -> Unit, onReport: () -> Unit, onExit: () -> Unit,
): List<Any?> = listOf(
    Line("Open Floofs", bold = true, act = onOpen),
    null,
    Line("Call them over", act = onCall),
    Line("Snack time", act = onSnack),
    Line(if (tucked) "Bring them back" else "Hide for an hour", act = onTuck),
    null,
    Line(if (isLinux) "Open when I log in" else "Open when I sign in", ticked = atLogin, act = onLogin),
    Line("Copy report", act = onReport),
    null,
    Line(if (isLinux) "Quit" else "Exit", act = onExit),
)
