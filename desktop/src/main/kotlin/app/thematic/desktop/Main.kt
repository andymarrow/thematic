package app.thematic.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.thematic.character.Member
import app.thematic.character.Packs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import java.awt.MouseInfo
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot

private const val OVERLAY = "Floofs overlay"

fun main() {
    // a menu bar app: no Dock icon, and a menu bar icon that follows light and dark
    System.setProperty("apple.awt.UIElement", "true")
    System.setProperty("apple.awt.enableTemplateImages", "true")
    Log.w("start macOS ${System.getProperty("os.version")} java ${System.getProperty("java.version")}")
    Thread.setDefaultUncaughtExceptionHandler { _, e -> Log.w("crash: ${e.stackTraceToString().take(4000)}") }
    application { FloofsApp() }
}

/** Everything the app holds while it runs. */
class Floofs {
    val prefs = Prefs()
    val display = Display.main()
    val life = Life()
    private val probe = Probe()
    private val latest = AtomicReference<Desk?>(null)
    private var applied: Desk? = null
    private var sinceUpdate = 0f

    var dragging = false
    var settingsOpen = false
    private var through = true

    init {
        Log.w("display ${display.box} scale ${display.scale} menu bar ${display.top} dock ${display.bottom}")
        life.size = prefs.size
        life.setSquad(squadMembers())
        life.hidden = prefs.hiddenUntil > System.currentTimeMillis()
    }

    fun squadMembers(): List<Member> {
        val picked = prefs.squad.mapNotNull { Packs.member(it) }.filter { FreeOnMac.allows(it) }
        return picked.ifEmpty { Life.starterSquad() }
    }

    fun setSquad(ids: List<String>) {
        prefs.squad = ids; prefs.save()
        life.setSquad(squadMembers())
    }

    fun setSize(s: Float) { prefs.size = s; prefs.save(); life.size = s }

    /** What Floofs sees and what everyone is doing, for when something looks wrong on a real Mac. */
    fun report(): String = buildString {
        appendLine("Floofs for Mac report")
        appendLine("macOS ${System.getProperty("os.version")} (${System.getProperty("os.arch")}), java ${System.getProperty("java.version")}")
        appendLine("display ${display.box} scale ${display.scale} insets top ${display.top} bottom ${display.bottom}")
        appendLine("can see the Dock and menu bar: ${MacScreen.trusted()}")
        applied?.let { d ->
            appendLine("menu bar ${d.menuBar}, notch ${d.notch}, dock ${d.dock} with ${d.dockIcons.size} icons")
            appendLine("menu bar items: " + d.barItems.joinToString { "${it.kind}@${it.box.l.toInt()}-${it.box.r.toInt()}" })
            appendLine("windows: " + d.windows.take(8).joinToString { "${it.app} ${it.box.l.toInt()},${it.box.t.toInt()} ${it.box.w.toInt()}x${it.box.h.toInt()}" })
            appendLine("shelves: ${DeskMap.shelves(d).size}, front ${d.frontApp}, full screen ${d.fullScreen}, battery ${d.battery} ${if (d.charging) "charging" else ""}")
        }
        appendLine("hidden ${life.hidden}, size ${life.size}")
        for (p in life.engine.pets) appendLine("${p.member.name}/${p.spot}: ${p.mode} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} -> ${p.homeSurf} ${p.act}")
        appendLine("--- log")
        runCatching { java.io.File(System.getProperty("user.home"), "Library/Logs/Floofs.log").readLines().takeLast(40).forEach { appendLine(it) } }
    }

    fun copyReport() {
        runCatching {
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(report()), null)
        }.onFailure { Log.w("report: $it") }
    }

    fun hideForAnHour(hide: Boolean) {
        prefs.hiddenUntil = if (hide) System.currentTimeMillis() + 3_600_000L else 0L
        prefs.save()
        life.hidden = hide
    }

    /** Runs on a background thread: a fresh look at the screen, ten times a second. */
    suspend fun probeLoop() = withContext(Dispatchers.IO) {
        while (isActive) {
            runCatching { latest.set(probe.read(display)) }.onFailure { Log.w("probe: $it") }
            delay(100)
        }
    }

    /** One frame: take in the latest look at the screen and the pointer, step the floofs. Returns the wait (s). */
    fun tick(dt: Float): Float {
        sinceUpdate += dt
        val d = latest.get()
        if (d != null && d !== applied) { life.update(d, sinceUpdate); applied = d; sinceUpdate = 0f }
        if (life.hidden && prefs.hiddenUntil in 1..System.currentTimeMillis()) hideForAnHour(false)
        MouseInfo.getPointerInfo()?.location?.let { m ->
            val x = (m.x - display.box.l) * display.scale
            val y = (m.y - display.box.t) * display.scale
            life.pointer(x, y, dt)
            val over = dragging || life.petAt(x, y) != null
            if (over == through) { through = !over; AppKit.passClicks(OVERLAY, through) }
        }
        return life.frame(dt)
    }
}

/** On the Mac, for now, the phone's free set: its free packs and up to four friends at once. */
object FreeOnMac {
    val packs = setOf("midnight", "catcafe", "goodboys", "pond", "bits", "garage")
    const val FRIENDS = 4
    fun allows(m: Member) = Packs.all.any { it.id in packs && it.members.any { x -> x.id == m.id } }
    fun members(): List<Member> = Packs.all.filter { it.id in packs }.flatMap { it.members }
}

@Composable
fun ApplicationScope.FloofsApp() {
    val app = remember { Floofs().also { Log.w("floofs ready: ${it.life.engine.pets.size} friends") } }
    var settings by remember { mutableStateOf(!app.prefs.welcomed) }
    var hidden by remember { mutableStateOf(app.life.hidden) }

    Overlay(app)

    Tray(
        icon = remember { BitmapPainter(pawIcon()) },
        tooltip = "Floofs",
        menu = {
            Item("Call them over", onClick = { app.life.callThemOver() })
            Item("Snack time", onClick = { app.life.feedAll() })
            Item(if (hidden) "Bring them back" else "Hide for an hour", onClick = { hidden = !hidden; app.hideForAnHour(hidden) })
            Separator()
            Item("Settings…", onClick = { settings = true })
            Item("Copy report", onClick = { app.copyReport() })
            Separator()
            Item("Quit Floofs", onClick = ::exitApplication)
        },
    )

    app.settingsOpen = settings
    if (settings) SettingsWindow(app, onClose = {
        settings = false
        if (!app.prefs.welcomed) { app.prefs.welcomed = true; app.prefs.save() }
    })
}

@Composable
private fun Overlay(app: Floofs) {
    val d = app.display
    val state = rememberWindowState(position = WindowPosition(d.box.l.dp, d.box.t.dp), size = DpSize(d.box.w.dp, d.box.h.dp))
    Window(
        onCloseRequest = {}, title = OVERLAY, state = state, undecorated = true, transparent = true,
        resizable = false, focusable = false, alwaysOnTop = true,
    ) {
        var frame by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            Log.w("overlay window shown")
            delay(200)
            AppKit.makeOverlay(window.windowHandle, OVERLAY)
        }
        LaunchedEffect(Unit) { app.probeLoop() }
        LaunchedEffect(Unit) {
            var last = System.nanoTime()
            var levelT = 0f
            while (isActive) {
                val now = System.nanoTime()
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f)
                last = now
                val wait = runCatching { app.tick(dt) }.onFailure { Log.w("tick: ${it.stackTraceToString().take(2000)}") }.getOrDefault(0.1f)
                frame++
                levelT += dt
                if (levelT > 5f) { levelT = 0f; AppKit.keepOnTop(OVERLAY) }
                if (wait <= 1f / 45f) withFrameNanos { } else delay((wait * 1000f).toLong())
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val pet = app.life.petAt(down.position.x, down.position.y) ?: return@awaitEachGesture
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var at = down.position
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: break
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        at = ch.position
                        if (!dragging && hypot(at.x - down.position.x, at.y - down.position.y) > 10f * app.life.world.dp) {
                            dragging = true; app.dragging = true
                            app.life.pickUp(pet, at.x, at.y)
                        }
                        if (dragging) app.life.dragTo(pet, at.x, at.y)
                        ch.consume()
                        if (!ch.pressed) break
                    }
                    if (dragging) {
                        val v = vt.calculateVelocity()
                        app.life.release(pet, v.x, v.y)
                        dragging = false; app.dragging = false
                    } else if (at != Offset.Unspecified) {
                        val now = System.currentTimeMillis()
                        if (now - lastTap < 320) { app.life.doubleTap(pet); lastTap = 0L } else { app.life.tap(pet); lastTap = now }
                    }
                    if (!app.settingsOpen) AppKit.giveBack()
                }
            },
        ) {
            frame // redraw on every step
            drawIntoCanvas { c -> app.life.draw(android.graphics.Canvas(c.nativeCanvas, size.width.toInt(), size.height.toInt())) }
        }
    }
}

/** The menu bar icon: a paw, black on clear (macOS tints it for light and dark menu bars). */
private fun pawIcon(): androidx.compose.ui.graphics.ImageBitmap {
    val s = Surface.makeRasterN32Premul(44, 44)
    val p = Paint().also { it.isAntiAlias = true; it.color = 0xFF000000.toInt() }
    val c = s.canvas
    c.drawOval(org.jetbrains.skia.Rect.makeLTRB(12f, 20f, 32f, 38f), p)
    c.drawOval(org.jetbrains.skia.Rect.makeLTRB(5f, 12f, 13f, 22f), p)
    c.drawOval(org.jetbrains.skia.Rect.makeLTRB(13f, 5f, 21f, 16f), p)
    c.drawOval(org.jetbrains.skia.Rect.makeLTRB(23f, 5f, 31f, 16f), p)
    c.drawOval(org.jetbrains.skia.Rect.makeLTRB(31f, 12f, 39f, 22f), p)
    return s.makeImageSnapshot().toComposeImageBitmap()
}
