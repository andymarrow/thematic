package app.thematic.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.Density
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.Pass
import app.thematic.net.SignIn
import app.thematic.net.Supa
import app.thematic.system.Bridge
import app.thematic.system.Stage
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import app.thematic.ui.Themes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Surface
import java.awt.Desktop
import java.awt.MouseInfo
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.hypot
import kotlin.math.roundToInt

private const val OVERLAY = "Floofs overlay"

/** How much bigger the app's screens are drawn on a Mac than on a phone. */
private const val UI_ZOOM = 1.1f

fun main(args: Array<String>) {
    // Windows: one Floofs at a time. Opening it again, or a floofs:// link from the browser, goes to the one running.
    if (isWindows && !WinLink.claim(args) { link ->
            javax.swing.SwingUtilities.invokeLater { if (link != null) Floofs.link(link) else Floofs.show() }
        }) return
    if (isMac) {
        System.setProperty("apple.awt.enableTemplateImages", "true")
        System.setProperty("apple.awt.application.name", "Floofs")
    }
    Log.w("start Floofs ${app.thematic.BuildConfig.VERSION_NAME} on ${android.os.Build.DISPLAY} (${System.getProperty("os.arch")}) java ${System.getProperty("java.version")} pid ${ProcessHandle.current().pid()}")
    Thread.setDefaultUncaughtExceptionHandler { _, e -> Log.w("crash: ${e.stackTraceToString().take(4000)}") }
    Floofs.start()
    if (isWindows) {
        WinScreen.registerLinks()
        WinTaskbar.start()
        WinStage.start()
        // opened at sign-in: out on the desktop, the window stays closed
        if ("--login" in args) Floofs.windowOpen.value = false
        args.firstOrNull { it.startsWith("floofs:") }?.let { Floofs.link(it) }
    }
    application { FloofsApp() }
}

/** Everything the app holds while it runs. */
object Floofs {
    val display by lazy { Display.main() }
    val life by lazy { Life() }
    private val winProbe by lazy { WinProbe() }
    private val probe: (Display) -> Desk by lazy { if (isWindows) winProbe::read else Probe()::read }
    private val latest = AtomicReference<Desk?>(null)
    private var applied: Desk? = null
    private var sinceUpdate = 0f
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The Floofs window is open (the floofs on the desktop stay either way). */
    val windowOpen = MutableStateFlow(true)
    /** Counts "come to the front" requests (opening Floofs again while its window is already open). */
    val raise = MutableStateFlow(0)

    fun show() { windowOpen.value = true; raise.value++ }
    var dragging = false
    private var through = true
    private var hiddenUntil = 0L

    /** The phone's start-up, on the Mac: settings, account, pass, look; and the links back from the browser. */
    fun start() {
        val ctx = MacContext
        Store.init(ctx)
        Account.init(ctx)
        MacPrefs.load()
        MacSound.init()
        runCatching { app.thematic.core.Diag.attach(ctx.filesDir, (if (isWindows) "win-" else "mac-") + app.thematic.BuildConfig.VERSION_NAME) }
        Store.serviceRunning.value = true
        // Windows lets any app see the taskbar and the windows: nothing to switch on
        if (isWindows) Store.overlayMode.value = "accessibility"
        // the build's launch check on a fresh Windows: a starter squad out, then Windows asked where clicks land
        if (isWindows && System.getenv("FLOOFS_CHECK") == "1") {
            if (!Store.settings.value.onboarded) Store.update { s ->
                s.copy(onboarded = true, themePicked = true, live = true, squad = Life.starterSquad().map { app.thematic.core.SquadSlot(it.id, it.spot) })
            }
            scope.launch {
                delay(30_000)
                // on the app's own thread, where the floofs live
                javax.swing.SwingUtilities.invokeLater {
                    val ox = (display.box.l * display.scale).roundToInt(); val oy = (display.box.t * display.scale).roundToInt()
                    runCatching { WinStage.selfCheck(life, ox, oy) }.onFailure { Log.w("check: $it") }
                    Log.w("check: ${report().lines().take(12).joinToString(" | ")}")
                }
                // a moment later the window closes, so the build can see and measure the floofs on their own
                delay(8_000)
                javax.swing.SwingUtilities.invokeLater { windowOpen.value = false; Log.w("check: window closed") }
            }
            // the build's tour of Windows (FLOOFS_TOUR=1): where each floof is, every second, so it can pick one up
            if (System.getenv("FLOOFS_TOUR") == "1") scope.launch {
                WinStage.verbose = true
                val f = java.io.File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Floofs/tour.txt")
                val r = android.graphics.RectF()
                while (true) {
                    delay(1000)
                    javax.swing.SwingUtilities.invokeLater {
                        val ox = (display.box.l * display.scale).roundToInt(); val oy = (display.box.t * display.scale).roundToInt()
                        val lines = life.engine.pets.map { p ->
                            life.engine.visualBounds(p, r)
                            "${p.member.name} ${ox + r.centerX().roundToInt()} ${oy + r.centerY().roundToInt()} ${p.mode} ${p.surface} ${p.act}"
                        }
                        runCatching { f.writeText(lines.joinToString("\n") + "\n") }
                    }
                }
            }
        }
        // "accessibility" when macOS lets them see the Dock and menu bar, "overlay" (still out, on the windows) otherwise
        if (isMac) scope.launch {
            while (true) {
                val ok = MacScreen.trusted()
                Store.overlayMode.value = if (ok) "accessibility" else "overlay"
                // switched on for an earlier version but not this one: macOS wants it switched on again, so ask once
                if (MacPrefs.accessAfterUpdate(ok)) MacScreen.askForAccess(open = false)
                delay(2000)
            }
        }
        Themes.current = Themes.of(Store.settings.value.theme)
        scope.launch { Store.settings.collect { s -> val t = Themes.of(s.theme); if (t !== Themes.current) Themes.current = t } }
        // Floofs' own test runs on build machines aren't people, so they don't check in
        if (System.getenv("FLOOFS_CHECK") == "1" || System.getenv("FLOOFS_QUIET") == "1" ||
            java.io.File(System.getProperty("user.home"), ".floofs-quiet").exists()) app.thematic.net.Insights.quiet = true
        scope.launch { runCatching { Pass.look(); Pass.refreshIfStale(); app.thematic.net.Insights.opened() } }
        if (isMac) runCatching {
            val d = Desktop.getDesktop()
            if (d.isSupported(Desktop.Action.APP_OPEN_URI)) d.setOpenURIHandler { e -> link(e.uri.toString()) }
            if (d.isSupported(Desktop.Action.APP_EVENT_REOPENED)) d.addAppEventListener(object : java.awt.desktop.AppReopenedListener {
                override fun appReopened(e: java.awt.desktop.AppReopenedEvent?) { windowOpen.value = true }
            })
        }.onFailure { Log.w("desktop events: $it") }
        Log.w("display ${display.box} scale ${display.scale} menu bar ${display.top} dock ${display.bottom}")
    }

    /** floofs://auth (back from signing in) and floofs://unlocked (back from paying), as on the phone. */
    fun link(s: String) {
        Log.w("link ${s.substringBefore('?')}")
        val uri = android.net.Uri.parse(s)
        show()
        if (Supa.isReturn(uri)) {
            if (!app.thematic.ui.Unlock.showing) Store.openRoute.value = "tab:collect"
            scope.launch { runCatching { SignIn.finish(uri) }.onFailure { Log.w("sign in: $it") } }
        }
        if (Pass.isReturn(uri)) {
            scope.launch { for (i in 0 until 6) { if (runCatching { Pass.refresh() }.getOrDefault(false)) break; delay(4000) } }
            if (Store.settings.value.onboarded) app.thematic.ui.Unlock.show()
        }
    }

    fun tuck(hide: Boolean) {
        hiddenUntil = if (hide) System.currentTimeMillis() + 3_600_000L else 0L
        life.hidden = hide
    }

    /** What Floofs sees and what everyone is doing, for when something looks wrong on a real Mac. */
    fun report(): String = buildString {
        appendLine(if (isWindows) "Floofs for Windows report" else "Floofs for Mac report")
        appendLine("${android.os.Build.DISPLAY} (${System.getProperty("os.arch")}), java ${System.getProperty("java.version")}, ${app.thematic.BuildConfig.VERSION_NAME}")
        appendLine("display ${display.box} scale ${display.scale} insets top ${display.top} bottom ${display.bottom}")
        if (isWindows) {
            appendLine("taskbar ${WinScreen.taskbar(display.scale)}, floof windows ${WinStage.describe()}")
            WinTaskbar.latest?.let { r -> appendLine("taskbar buttons ${r.buttons.size}, clock ${r.clock != null}, wifi ${r.wifi != null}, battery ${r.battery != null}") }
                ?: appendLine("taskbar buttons: not read yet")
        } else appendLine("can see the Dock and menu bar: ${MacScreen.trusted()}")
        appendLine("signed in: ${Supa.session.value != null}, pass: ${Pass.has}")
        applied?.let { d ->
            if (isWindows) appendLine("taskbar ${d.dock} with ${d.dockIcons.size} buttons, tray below ${d.trayBelow}")
            else appendLine("menu bar ${d.menuBar}, notch ${d.notch}, dock ${d.dock} with ${d.dockIcons.size} icons")
            appendLine((if (isWindows) "tray: " else "menu bar items: ") + d.barItems.joinToString { "${it.kind}@${it.box.l.toInt()}-${it.box.r.toInt()}" })
            appendLine("windows: " + d.windows.take(8).joinToString { "${it.app} ${it.box.l.toInt()},${it.box.t.toInt()} ${it.box.w.toInt()}x${it.box.h.toInt()}" })
            appendLine("shelves: ${DeskMap.shelves(d).size}, front ${d.frontApp}, full screen ${d.fullScreen}, battery ${d.battery} ${if (d.charging) "charging" else ""}")
        }
        appendLine("out ${life.live}, tucked ${life.hidden}, size ${life.size}")
        for (p in life.engine.pets) appendLine("${p.member.name}/${p.spot}: ${p.mode} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} -> ${p.homeSurf} ${p.act}")
        appendLine("--- log")
        runCatching { Log.path?.readLines()?.takeLast(40)?.forEach { appendLine(it) } }
    }

    fun copyReport() {
        runCatching {
            java.awt.Toolkit.getDefaultToolkit().systemClipboard.setContents(java.awt.datatransfer.StringSelection(report()), null)
        }.onFailure { Log.w("report: $it") }
    }

    /** A fresh look at the screen, ten times a second, on a background thread. */
    suspend fun probeLoop() = withContext(Dispatchers.IO) {
        while (isActive) {
            val t0 = System.nanoTime()
            runCatching { latest.set(probe(display)) }.onFailure { Log.w("probe: $it") }
            WinCost.probe(System.nanoTime() - t0)
            // Windows: a window moving, look three times as often (whoever rides it keeps up); nobody at the computer
            // for a minute, nothing moves the windows: look less often
            delay(when {
                isWindows && winProbe.moving -> 33L
                isWindows && MacScreen.sinceInput() > 60.0 -> 400L
                else -> 100L
            })
        }
    }

    /** One frame on the desktop: the latest look at the screen, the pointer, the app's requests. Returns the wait (s). */
    fun tick(dt: Float): Float {
        sinceUpdate += dt
        val d = latest.get()
        if (d != null && d !== applied) { life.update(d, sinceUpdate); applied = d; sinceUpdate = 0f }
        if (life.hidden && hiddenUntil in 1..System.currentTimeMillis()) tuck(false)
        // "Get together", "Snack" and the rest from the Squad page play on the floofs out here
        Bridge.stage?.let { st -> Bridge.nextPoke()?.let { runCatching { it(st) } } }
        // Windows: the floofs' own windows heard the clicks; turn them into taps and drags
        val ox = (display.box.l * display.scale).roundToInt(); val oy = (display.box.t * display.scale).roundToInt()
        if (isWindows) WinStage.handle(life, ox, oy)
        MouseInfo.getPointerInfo()?.location?.let { m ->
            val x = (m.x - display.box.l) * display.scale
            val y = (m.y - display.box.t) * display.scale
            life.pointer(x, y, dt)
            // on a Mac the one big layer has to be told when to let clicks through; Windows' small ones know by themselves
            if (isMac) {
                val over = dragging || life.petAt(x, y) != null
                if (over == through) { through = !over; AppKit.passClicks(OVERLAY, through) }
            }
        }
        val wait = life.frame(dt)
        if (isWindows) {
            WinStage.render(life.engine, life.world.width, life.world.height, ox, oy)
            if (WinStage.holding) return minOf(wait, 1f / 60f)
        }
        return wait
    }

    /**
     * Windows: the floofs' clock. Each step moves and paints them; then it waits as long as they asked (a sleeping
     * squad asks for a few frames a second, a busy one for the screen's own pace), or less when one is clicked.
     */
    suspend fun windowsLoop() {
        val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
        WinStage.onPress = { wake.trySend(Unit) }
        var last = System.nanoTime()
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val now = System.nanoTime()
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f)
            last = now
            val wait = runCatching { tick(dt) }.onFailure { Log.w("tick: ${it.stackTraceToString().take(2000)}") }.getOrDefault(0.1f)
            if (wait <= 1f / 45f) {
                // in step with the screen, like the Mac's frame clock (Windows' timers are too coarse for 60 a second)
                val paced = withContext(Dispatchers.IO) { WinScreen.nextFrame() }
                if (!paced) delay(8)
            } else kotlinx.coroutines.withTimeoutOrNull((wait * 1000f).toLong()) { wake.receive() }
        }
    }
}

@Composable
fun ApplicationScope.FloofsApp() {
    val settings by Store.settings.collectAsState()
    val open by Floofs.windowOpen.collectAsState()
    var tucked by remember { mutableStateOf(false) }
    var atLogin by remember { mutableStateOf(LoginItem.on()) }

    LaunchedEffect(settings) { Floofs.life.apply(settings) }
    LaunchedEffect(Unit) { Bridge.stage = Stage(Floofs.life.engine) }

    if (isWindows) {
        LaunchedEffect(Unit) { Floofs.probeLoop() }
        LaunchedEffect(Unit) { Floofs.windowsLoop() }
        DisposableEffect(Unit) {
            WinTray.install(onOpen = { Floofs.show() })
            onDispose { WinTray.remove() }
        }
        val menu by WinTray.menuAt.collectAsState()
        menu?.let { at ->
            WinTrayMenu(at, trayLines(
                tucked = tucked, atLogin = atLogin,
                onOpen = { Floofs.show() },
                onCall = { Floofs.life.callThemOver() },
                onSnack = { Bridge.feedAll() },
                onTuck = { tucked = !tucked; Floofs.tuck(tucked) },
                onLogin = { atLogin = !atLogin; LoginItem.set(atLogin) },
                onReport = { Floofs.copyReport() },
                onExit = { WinTray.remove(); exitApplication() },
            ), onClose = { WinTray.menuAt.value = null })
        }
    } else {
        Overlay()
        Tray(
            icon = remember { BitmapPainter(pawIcon()) },
            tooltip = "Floofs",
            menu = {
                Item("Open Floofs", onClick = { Floofs.windowOpen.value = true })
                Separator()
                Item("Call them over", onClick = { Floofs.life.callThemOver() })
                Item("Snack time", onClick = { Bridge.feedAll() })
                Item(if (tucked) "Bring them back" else "Hide for an hour", onClick = { tucked = !tucked; Floofs.tuck(tucked) })
                Separator()
                CheckboxItem("Open when I log in", atLogin, onCheckedChange = { atLogin = it; LoginItem.set(it) })
                Item("Copy report", onClick = { Floofs.copyReport() })
                Separator()
                Item("Quit Floofs", onClick = ::exitApplication)
            },
        )
    }

    if (open) AppWindow(onClose = {
        Floofs.windowOpen.value = false
        // Windows: the first time, say where Floofs went (it's still out on the desktop)
        if (isWindows) WinTray.firstClose()
    })
}

/** The Floofs app itself, in a Mac window. */
@Composable
private fun AppWindow(onClose: () -> Unit) {
    val d = Floofs.display
    val w = minOf(1300f, d.box.w - 100f)
    val h = minOf(900f, d.box.h - d.top - d.bottom - 40f)
    val state = rememberWindowState(
        position = WindowPosition((d.box.l + (d.box.w - w) / 2f).dp, (d.box.t + d.top + (d.box.h - d.top - d.bottom - h) / 2f).dp),
        size = DpSize(w.dp, h.dp),
    )
    Window(onCloseRequest = onClose, title = "Floofs", state = state, icon = remember { BitmapPainter(appIcon()) }) {
        LaunchedEffect(Unit) {
            if (isMac) {
                // the den goes right up under the traffic lights: a see-through title bar, no title
                window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
            }
            window.minimumSize = java.awt.Dimension(860, 600)
            if (isMac) AppKit.activate()
            window.toFront()
        }
        if (isWindows) {
            // Windows keeps its own title bar (so Snap and the edges work as people expect), painted in the den's
            // colour with no title on it, so it reads as one piece with the den, as on a Mac
            val top by app.thematic.ui.denTop
            LaunchedEffect(top) {
                if (top != Color.Unspecified) {
                    val rgb = ((top.red * 255f + 0.5f).toInt() shl 16) or ((top.green * 255f + 0.5f).toInt() shl 8) or (top.blue * 255f + 0.5f).toInt()
                    WinScreen.titleBar(window, rgb, dark = top.luminance() < 0.5f)
                }
            }
            val raise by Floofs.raise.collectAsState()
            LaunchedEffect(raise) { if (raise > 0) { WinScreen.foreground(window); window.toFront(); window.requestFocus() } }
        }
        // a Mac screen is seen from further away than a phone: everything a little bigger
        val base = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(base.density * UI_ZOOM, base.fontScale)) {
            MacHost {
                ThematicTheme {
                    Box(Modifier.fillMaxSize()) {
                        App()
                        Notice(Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
        }
    }
}

/** The phone's short messages ("They're on your screen"), shown at the bottom of the window. */
@Composable
private fun Notice(modifier: Modifier) {
    val text by android.widget.Toast.now.collectAsState()
    LaunchedEffect(text) { if (text != null) { delay(2600); android.widget.Toast.now.value = null } }
    val t = text ?: return
    Box(modifier.padding(bottom = 96.dp).clip(RoundedCornerShape(50)).background(Color(0xE6221B2E)).padding(horizontal = 18.dp, vertical = 10.dp)) {
        Text(t, color = Color.White)
    }
}

/** The see-through layer over the whole display where the floofs live. Clicks pass through except on a floof. */
@Composable
private fun Overlay() {
    val d = Floofs.display
    // On a Mac the layer starts as one pixel and only covers the screen once AppKit lets clicks through it: a
    // full-screen window before that would sit over every other window and catch all their clicks.
    val state = rememberWindowState(
        position = WindowPosition(d.box.l.dp, d.box.t.dp),
        size = if (isMac) DpSize(1.dp, 1.dp) else DpSize(d.box.w.dp, d.box.h.dp),
    )
    Window(
        onCloseRequest = {}, title = OVERLAY, state = state, undecorated = true, transparent = true,
        resizable = false, focusable = false, alwaysOnTop = true,
    ) {
        var frame by remember { mutableLongStateOf(0L) }
        // where this window really is against the display, in pixels: if macOS keeps it somewhere else (below the
        // menu bar, say), the floofs are drawn and caught where they really are on screen, not shifted with it
        val shift = remember { FloatArray(2) }
        LaunchedEffect(Unit) {
            Log.w("overlay window shown")
            if (!isMac) return@LaunchedEffect
            val handle = AppKit.awtHandle(window)
            Log.w("overlay: java handle ${if (handle != 0L) "read" else "missing"}")
            // quickly at first; then, if macOS is slow to hand the window over (a first start after installing,
            // say), keep looking every few seconds rather than leaving the floofs out of sight for good
            var tries = 0
            while (isActive) {
                tries++
                delay(if (tries <= 40) 150L else 3000L)
                if (tries == 41) Log.w("overlay: not found yet, still looking")
                AppKit.makeOverlay(OVERLAY, if (handle != 0L) handle else AppKit.awtHandle(window))
                delay(100)
                if (AppKit.ready(OVERLAY)) {
                    state.position = WindowPosition(d.box.l.dp, d.box.t.dp)
                    state.size = DpSize(d.box.w.dp, d.box.h.dp)
                    delay(300)
                    coverDisplay()
                    delay(300)
                    Log.w("overlay covers the screen at ${window.x},${window.y} ${window.width}x${window.height} (display ${d.box.l},${d.box.t} ${d.box.w}x${d.box.h})${if (tries > 40) " after $tries tries" else ""}")
                    return@LaunchedEffect
                }
            }
        }
        LaunchedEffect(Unit) { Floofs.probeLoop() }
        LaunchedEffect(Unit) {
            var last = System.nanoTime()
            var levelT = 0f
            while (isActive) {
                val now = System.nanoTime()
                val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f)
                last = now
                val wait = runCatching { Floofs.tick(dt) }.onFailure { Log.w("tick: ${it.stackTraceToString().take(2000)}") }.getOrDefault(0.1f)
                frame++
                levelT += dt
                if (levelT > 5f) { levelT = 0f; AppKit.keepOnTop(OVERLAY); if (AppKit.ready(OVERLAY)) coverDisplay() }
                if (AppKit.ready(OVERLAY)) { shift[0] = (window.x - d.box.l) * d.scale; shift[1] = (window.y - d.box.t) * d.scale }
                if (wait <= 1f / 45f) withFrameNanos { } else delay((wait * 1000f).toLong())
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(Unit) {
                var lastTap = 0L
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val life = Floofs.life
                    val sx = shift[0]; val sy = shift[1]
                    val pet = life.petAt(down.position.x + sx, down.position.y + sy) ?: return@awaitEachGesture
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var dragging = false
                    var at = down.position + Offset(sx, sy)
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull() ?: break
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        at = ch.position + Offset(sx, sy)
                        if (!dragging && hypot(at.x - down.position.x - sx, at.y - down.position.y - sy) > 10f * life.world.dp) {
                            dragging = true; Floofs.dragging = true
                            life.pickUp(pet, at.x, at.y)
                        }
                        if (dragging) life.dragTo(pet, at.x, at.y)
                        ch.consume()
                        if (!ch.pressed) break
                    }
                    if (dragging) {
                        val v = vt.calculateVelocity()
                        life.release(pet, v.x, v.y)
                        Floofs.dragging = false
                    } else if (at != Offset.Unspecified) {
                        val now = System.currentTimeMillis()
                        if (now - lastTap < 320) { life.doubleTap(pet); lastTap = 0L } else { life.tap(pet); lastTap = now }
                    }
                    if (!Floofs.windowOpen.value) AppKit.giveBack()
                }
            },
        ) {
            frame // redraw on every step
            translate(-shift[0], -shift[1]) {
                drawIntoCanvas { c -> Floofs.life.draw(android.graphics.Canvas(c.nativeCanvas, size.width.toInt(), size.height.toInt())) }
            }
        }
    }
}

/** The floofs' layer over the whole display, menu bar included, wherever macOS put it first. */
private fun coverDisplay() {
    val d = Floofs.display
    val main = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration.bounds }.getOrNull()
    val mainH = main?.height?.toFloat() ?: d.box.h
    AppKit.cover(OVERLAY, d.box.l, d.box.t, d.box.w, d.box.h, mainH)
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

/** The app icon, for the window (and on Windows its taskbar button): the Mac's tile, or Windows' plain Mochi. */
private fun appIcon(): androidx.compose.ui.graphics.ImageBitmap =
    runCatching {
        Floofs::class.java.getResourceAsStream(if (isWindows) "/Floofs-win.png" else "/Floofs.png")!!.use { org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }
    }.getOrElse { pawIcon() }
