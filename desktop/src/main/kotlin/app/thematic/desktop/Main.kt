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
    // Windows and Linux: one Floofs at a time. Opening it again, or a floofs:// link from the browser, goes to the
    // one running.
    if (isPc && !WinLink.claim(args) { link ->
            javax.swing.SwingUtilities.invokeLater { if (link != null) Floofs.link(link) else Floofs.show() }
        }) return
    if (realLinux && System.getenv("_JAVA_AWT_WM_NONREPARENTING") == null) {
        // Hyprland, sway and the other tiling desktops put no frame around an X window: without this, Java guesses
        // one that isn't there, and the Floofs window shows a black band at its bottom and right, or its content
        // runs past its edge, and doesn't follow a resize. (Set in the process's own environment, before Java's
        // window toolkit first looks.)
        // (niri: X programs come through xwayland-satellite, started by niri only once one connects)
        val wm = if (!System.getenv("HYPRLAND_INSTANCE_SIGNATURE").isNullOrBlank()) "Hyprland" else if (Niri.on) "xwayland-satellite" else XConn.wmName()
        if (wm != null && noFrames(wm)) {
            Log.w("linux: no window frames ($wm)")
            runCatching { com.sun.jna.NativeLibrary.getInstance("c").getFunction("setenv").invokeInt(arrayOf("_JAVA_AWT_WM_NONREPARENTING", "1", 1)) }
        }
    }
    if (isLinux) {
        // the app's windows say they're Floofs (Java would call them "app-thematic-desktop-MainKt"): the panel
        // and the dock then show Floofs' own name and icon for them
        runCatching {
            val tk = java.awt.Toolkit.getDefaultToolkit()
            tk.javaClass.getDeclaredField("awtAppClassName").also { it.isAccessible = true }.set(tk, "Floofs")
        }.onFailure { Log.w("linux: window class: $it") }
    }
    if (isMac) {
        System.setProperty("apple.awt.enableTemplateImages", "true")
        System.setProperty("apple.awt.application.name", "Floofs")
    }
    Log.w("start Floofs ${app.thematic.BuildConfig.VERSION_NAME} on ${android.os.Build.DISPLAY} (${System.getProperty("os.arch")}) java ${System.getProperty("java.version")} pid ${ProcessHandle.current().pid()}")
    Thread.setDefaultUncaughtExceptionHandler { _, e -> Log.w("crash: ${e.stackTraceToString().take(4000)}") }
    // Hyprland (Omarchy) and niri: the floofs in a layer of their own, like the bar (windows there get blur, shadows
    // and slides; niri would keep X windows inside the Floofs window); anywhere else, or if that can't be opened,
    // their own small X windows
    if (isLinux && Hypr.on) {
        val screen = runCatching { Floofs.hyprProbe.read(Floofs.display); Floofs.hyprProbe.monitor?.name }.getOrNull()
        Log.w("${Hypr.kind}: on screen ${screen ?: "?"}")
        // the Floofs window opens floating in the middle, not as a tile first (niri takes no rules from outside: it
        // opens it floating as a window that can't change its size, see AppWindow)
        if (Hypr.kind == "hyprland") runCatching { Floofs.hyprProbe.floatRule() }
        // (niri doesn't say where its bars are: the layer finds out)
        WlStage.measureWork = Hypr.kind == "niri"
        WlStage.start(screen)
    }
    Floofs.start()
    if (isWindows) {
        WinScreen.registerLinks()
        WinTaskbar.start()
        WinStage.start()
        // opened at sign-in: out on the desktop, the window stays closed
        if ("--login" in args) Floofs.windowOpen.value = false
        args.firstOrNull { it.startsWith("floofs:") }?.let { Floofs.link(it) }
    }
    if (isLinux) {
        LinuxDesk.install()
        if (!WlStage.on) LinuxStage.start()
        if (!Hypr.on) LinuxHelpers.start()
        // opened at log in: out on the desktop, the window stays closed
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
    val linuxProbe by lazy { LinuxProbe() }
    val hyprProbe by lazy { HyprProbe(seatRoom = { life.headroom() }) }
    private val macProbe by lazy { Probe() }
    /** Hyprland: the floofs are in their layer (also while it opens again after the connection ended). */
    val wl: Boolean get() = isLinux && WlStage.chosen && !WlStage.gaveUp
    private var fellBack = false
    private val probe: (Display) -> Desk = { d ->
        if (isWindows) winProbe.read(d) else if (wl) hyprProbe.read(d) else if (isLinux) linuxProbe.read(d) else macProbe.read(d)
    }

    /** The layer couldn't be opened again: the floofs go back to their own X windows (once). */
    private fun fallBack() {
        if (fellBack || !isLinux || !WlStage.gaveUp) return
        fellBack = true
        hyprProbe.stopCursor()
        LinuxStage.start()
    }

    private var roomAt = 0L
    private var roomAgainAt = 0L
    private var roomAgain = 0
    private var roomRightSince = 0L
    private val roomSize = HyprRoom()

    /**
     * Hyprland: the floofs' room along the bottom (see [WlStage.askRoom]) as tall as the tallest of them standing
     * ([HyprRoom]); none while they're tucked away or none are out, so the windows have the whole screen. Looked at
     * every second or so.
     */
    private fun keepRoom() {
        val now = System.currentTimeMillis()
        if (now - roomAt < 1000L || !WlStage.on) return
        roomAt = now
        val k = hyprProbe.latest?.scale ?: return
        // (a dock has the bottom edge: no room, the floofs stand along the bottom over the windows)
        val want = if (hyprProbe.dockBelow) 0 else roomSize.want(life, k).takeIf { it >= 0 } ?: return
        // a bar opened after the room and went to the edge, with the room between it and the windows: the room is made
        // anew (twice at most: should Hyprland keep it there, it stays, and the floofs stand by the bar)
        // (counted afresh once the room has been where it should for half a minute: a shell restarted again later)
        if (hyprProbe.roomMisplaced || WlStage.room == 0) roomRightSince = 0L
        else if (roomRightSince == 0L) roomRightSince = now
        else if (now - roomRightSince > 30_000L) roomAgain = 0
        val again = want > 0 && hyprProbe.roomMisplaced && roomAgain < 2 && now - roomAgainAt > 5_000L
        if (again) { roomAgain++; roomAgainAt = now; Log.w("${Hypr.kind}: the floofs' room is between the bar and the edge: made again") }
        WlStage.askRoom(want, again = again)
        WlStage.overDock(hyprProbe.dockBelow)
    }
    /** Linux: something on the desktop changed (a window moved, opened, closed): look again now. */
    private val deskWake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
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
        // talking with the floofs: the computer's microphone and speaker
        app.thematic.net.Voice.audio = { DeskVoice() }
        // signing in: no browser could be opened (it says so, rather than "Signing in…" for ever); and the browser
        // opened but nothing came back for a few minutes (closed, or signed in elsewhere): the button again
        android.content.Intents.onFail = { u ->
            Log.w("link: couldn't open ${u.substringBefore('?')}")
            if ("/auth/v1/authorize" in u) SignIn.state.value = SignIn.State.Failed("no_browser")
        }
        scope.launch {
            var since = 0L
            SignIn.state.collect { s ->
                if (s is SignIn.State.Waiting) {
                    since = System.currentTimeMillis()
                    Log.w("sign in: the browser is open, waiting for it to come back")
                    launch {
                        delay(180_000L)
                        if (SignIn.state.value is SignIn.State.Waiting && System.currentTimeMillis() - since >= 179_000L) {
                            Log.w("sign in: nothing came back from the browser")
                            SignIn.state.value = SignIn.State.Idle
                        }
                    }
                }
            }
        }
        MacPrefs.load()
        // a window filling the screen: as the person chose (not on Hyprland or niri, where the windows always fill it
        // and the floofs keep to their own room or walk along the bottom)
        if (!(isLinux && Hypr.on)) life.inAppsMode = { MacPrefs.inApps }
        MacSound.init()
        runCatching { app.thematic.core.Diag.attach(ctx.filesDir, (if (isWindows) "win-" else if (isLinux) "linux-" else "mac-") + app.thematic.BuildConfig.VERSION_NAME) }
        Store.serviceRunning.value = true
        // Windows and Linux let any app see the taskbar or panel and the windows: nothing to switch on
        if (isPc) Store.overlayMode.value = "accessibility"
        // the build's launch check on a fresh Windows or Linux: a starter squad out, then asked where clicks land
        if (isPc && System.getenv("FLOOFS_CHECK") == "1") {
            if (!Store.settings.value.onboarded) Store.update { s ->
                s.copy(onboarded = true, themePicked = true, live = true, squad = Life.starterSquad().map { app.thematic.core.SquadSlot(it.id, it.spot) })
            }
            scope.launch {
                delay(30_000)
                // on the app's own thread, where the floofs live
                javax.swing.SwingUtilities.invokeLater {
                    val ox = (display.box.l * display.scale).roundToInt(); val oy = (display.box.t * display.scale).roundToInt()
                    runCatching {
                        if (wl) WlStage.selfCheck(life, hyprProbe.origin[0], hyprProbe.origin[1])
                        else if (isLinux) LinuxStage.selfCheck(life, linuxProbe.origin[0], linuxProbe.origin[1]) else WinStage.selfCheck(life, ox, oy)
                    }.onFailure { Log.w("check: $it") }
                    Log.w("check: ${report().lines().take(12).joinToString(" | ")}")
                }
                // a moment later the window closes, so the build can see and measure the floofs on their own
                delay(8_000)
                javax.swing.SwingUtilities.invokeLater { windowOpen.value = false; Log.w("check: window closed") }
            }
            // the build's tour (FLOOFS_TOUR=1): where each floof is, every second (or FLOOFS_TOUR_MS), so it can pick one up
            if (System.getenv("FLOOFS_TOUR") == "1") scope.launch {
                val every = System.getenv("FLOOFS_TOUR_MS")?.toLongOrNull()?.coerceIn(50L, 5000L) ?: 1000L
                WinStage.verbose = true; LinuxStage.verbose = true; WlStage.verbose = true
                val f = if (isLinux) java.io.File(Log.path?.parentFile ?: android.content.Dirs.root, "tour.txt")
                    else java.io.File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Floofs/tour.txt")
                val r = android.graphics.RectF()
                while (true) {
                    delay(every)
                    javax.swing.SwingUtilities.invokeLater {
                        val (ox, oy) = origin()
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

    /** Where the floofs' world starts on screen, in pixels (on Linux, beside a dock down the side). */
    private fun origin(): Pair<Int, Int> =
        if (wl) hyprProbe.origin.let { it[0] to it[1] }
        else if (isLinux) linuxProbe.origin.let { it[0] to it[1] }
        else (display.box.l * display.scale).roundToInt() to (display.box.t * display.scale).roundToInt()

    /** What Floofs sees and what everyone is doing, for when something looks wrong on a real Mac. */
    fun report(): String = buildString {
        appendLine(if (isWindows) "Floofs for Windows report" else if (isLinux) "Floofs for Linux report" else "Floofs for Mac report")
        appendLine("${android.os.Build.DISPLAY} (${System.getProperty("os.arch")}), java ${System.getProperty("java.version")}, ${app.thematic.BuildConfig.VERSION_NAME}")
        appendLine("display ${display.box} scale ${display.scale} insets top ${display.top} bottom ${display.bottom}")
        if (isWindows) {
            appendLine("taskbar ${WinScreen.taskbar(display.scale)}, floof windows ${WinStage.describe()}")
            WinTaskbar.latest?.let { r -> appendLine("taskbar buttons ${r.buttons.size}, clock ${r.clock != null}, wifi ${r.wifi != null}, battery ${r.battery != null}") }
                ?: appendLine("taskbar buttons: not read yet")
        } else if (isLinux) {
            if (wl) appendLine("desktop ${if (Hypr.kind == "niri") "niri" else "Hyprland"} (${linuxProbe.desktop.ifBlank { "?" }}), floofs' ${WlStage.describe()}, " +
                "screen ${hyprProbe.monitor?.name} at ${hyprProbe.monitor?.scale}x, X programs at its pixels ${hyprProbe.xZero}")
            else appendLine("desktop ${linuxProbe.desktop.ifBlank { "?" }}, session ${System.getenv("XDG_SESSION_TYPE") ?: "?"}, floof windows ${LinuxStage.describe()}, covered ${LinuxStage.covered}")
            appendLine("tray ${LinuxDesk.trayState()}")
        } else appendLine("can see the Dock and menu bar: ${MacScreen.trusted()}")
        appendLine("signed in: ${Supa.session.value != null}, pass: ${Pass.has}")
        applied?.let { d ->
            if (isWindows) appendLine("taskbar ${d.dock} with ${d.dockIcons.size} buttons, tray below ${d.trayBelow}")
            else if (isLinux) appendLine("screen ${d.screen} scale ${d.scale}, top bar ${d.menuBar}, bottom ${d.dock} with ${d.dockIcons.size} buttons, sit on it ${d.trayBelow}")
            else appendLine("menu bar ${d.menuBar}, notch ${d.notch}, dock ${d.dock} with ${d.dockIcons.size} icons")
            appendLine((if (isWindows) "tray: " else if (isLinux) "panel items: " else "menu bar items: ") + d.barItems.joinToString { "${it.kind}@${it.box.l.toInt()}-${it.box.r.toInt()}" })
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
            if (isLinux) {
                // Linux says when the windows change: look then (at most 30 times a second), or every second anyway
                val layered = wl
                // Hyprland says nothing while a floating window is dragged: while one moves, looked at every frame
                if (layered && hyprProbe.moving) { delay(16L); continue }
                delay(if (!layered && linuxProbe.moving) 33L else 50L)
                // Hyprland says nothing while a floating window is dragged: looked at a few times a second then
                kotlinx.coroutines.withTimeoutOrNull(when {
                    layered && hyprProbe.floating -> 150L
                    MacScreen.sinceInput() > 60.0 -> 2000L
                    else -> 1000L
                }) { deskWake.receive() }
                continue
            }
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
        // Windows and Linux: the floofs' own windows heard the clicks; turn them into taps and drags
        val (ox, oy) = origin()
        if (isWindows) WinStage.handle(life, ox, oy)
        if (wl) {
            keepRoom()
            WlStage.handle(life, ox, oy)
            WlStage.pointer(hyprProbe, hyprProbe.latest?.scale ?: 1f)?.let { m -> life.pointer((m[0] - ox).toFloat(), (m[1] - oy).toFloat(), dt) }
        } else if (isLinux) {
            LinuxStage.handle(life, ox, oy)
            LinuxStage.pointer()?.let { m -> life.pointer((m[0] - ox).toFloat(), (m[1] - oy).toFloat(), dt) }
        } else MouseInfo.getPointerInfo()?.location?.let { m ->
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
        if (wl) {
            WlStage.render(life.engine, life.world.width, life.world.height, ox, oy, hyprProbe.latest?.scale ?: 1f,
                hyprProbe.popups, hyprProbe.barCut, hyprProbe.monitor?.name, hyprProbe.fxCut, hyprProbe.fxFloor)
            if (WlStage.holding) return minOf(wait, 1f / 60f)
            // the layer isn't on screen (locked, the screen asleep): a few looks a second are plenty
            if (WlStage.asleep || !WlStage.on) return maxOf(wait, 0.25f)
        } else if (isLinux) {
            fallBack()
            LinuxStage.render(life.engine, life.world.width, life.world.height, ox, oy)
            if (LinuxStage.holding) return minOf(wait, 1f / 60f)
        }
        return wait
    }

    /**
     * Linux: the floofs' clock, as on Windows: each step moves and paints them, then waits as long as they asked, or
     * less when one is clicked. Frames come at the screen's usual pace (60 a second) when they're busy.
     */
    suspend fun linuxLoop() {
        val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
        LinuxStage.onPress = { wake.trySend(Unit) }
        LinuxStage.onDesk = { deskWake.trySend(Unit) }
        LinuxHelpers.onChange = { deskWake.trySend(Unit) }
        if (wl) {
            WlStage.onPress = { wake.trySend(Unit) }
            WlStage.onChange = { hyprProbe.poke(); deskWake.trySend(Unit) }
            val niri = Hypr.kind == "niri"
            Hypr.onEvent = { e, _ ->
                // (niri: its overview opening or closing too)
                if (hyprProbe.matters(e) || e == Niri.OVERVIEW) { hyprProbe.poke(); deskWake.trySend(Unit) }
                // Hyprland read its settings again: the rule that floats the Floofs window went with them
                if (e.startsWith("configreloaded") && !niri) scope.launch(Dispatchers.IO) { hyprProbe.floatRule() }
            }
            // where the cursor is, for the floofs who chase it: a few times a second, fewer when nobody's about (niri
            // doesn't say: the floofs know it only while it's over one of them)
            if (!niri) hyprProbe.watchCursor { if (WlStage.asleep) 1000L else if (MacScreen.sinceInput() > 60.0) 500L else 120L }
            Hypr.listen()
        }
        var last = System.nanoTime()
        while (kotlinx.coroutines.currentCoroutineContext().isActive) {
            val now = System.nanoTime()
            val dt = ((now - last) / 1e9f).coerceIn(0f, 0.25f)
            last = now
            val wait = runCatching { tick(dt) }.onFailure { Log.w("tick: ${it.stackTraceToString().take(2000)}") }.getOrDefault(0.1f)
            // the next frame is due a frame's time after this one began, not after its work is done
            val spent = (System.nanoTime() - now) / 1_000_000L
            if (wait <= 1f / 45f) delay((16L - spent).coerceAtLeast(2L))
            else kotlinx.coroutines.withTimeoutOrNull(((wait * 1000f).toLong() - spent).coerceAtLeast(2L)) { wake.receive() }
        }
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

    if (isLinux) {
        LaunchedEffect(Unit) { Floofs.probeLoop() }
        LaunchedEffect(Unit) { Floofs.linuxLoop() }
        DisposableEffect(Unit) {
            LinuxDesk.quit = { LinuxDesk.untray(); LinuxHelpers.stop(); exitApplication() }
            LinuxDesk.tray(lines = {
                trayLines(
                    tucked = tucked, atLogin = atLogin,
                    onOpen = { Floofs.show() },
                    onCall = { Floofs.life.callThemOver() },
                    onSnack = { Bridge.feedAll() },
                    onTuck = { tucked = !tucked; Floofs.tuck(tucked) },
                    onLogin = { atLogin = !atLogin; LoginItem.set(atLogin) },
                    onReport = { Floofs.copyReport() },
                    onExit = { LinuxDesk.quit() },
                )
            }, onOpen = { Floofs.show() })
            onDispose { LinuxDesk.untray() }
        }
        LaunchedEffect(tucked, atLogin) { LinuxDesk.trayChanged() }
    } else if (isWindows) {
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
        if (isLinux) { LinuxDesk.firstClose(); LinuxDesk.closed() }
    })
}

/** The Floofs app itself, in a Mac window. */
@Composable
private fun AppWindow(onClose: () -> Unit) {
    val d = Floofs.display
    // Linux: Java counts in whole steps of the desktop's scale; the window is as big as the scale asks
    val z = remember { if (isLinux) linuxZoom(d.scale) else 1f }
    // Hyprland: the size and place it's given there (between the bar and the floofs' room; Java's own idea of the
    // screen knows neither), so the two never race
    val hb = remember { if (Floofs.wl) Floofs.hyprProbe.windowBox() else null }
    // (Linux: well inside the room the desktop leaves. GNOME maximizes a new window that covers more than 80% of it,
    // and then there's no window top for the floofs to sit on or be dropped onto)
    val freeW = d.box.w; val freeH = d.box.h - d.top - d.bottom
    val w = hb?.let { it[2] * z } ?: if (isLinux) minOf(1300f * z, freeW * 0.86f) else minOf(1300f * z, d.box.w - 100f)
    val h = hb?.let { it[3] * z } ?: if (isLinux) minOf(900f * z, freeH * 0.8f) else minOf(900f * z, freeH - 40f)
    val state = rememberWindowState(
        position = if (hb != null) WindowPosition((d.box.l + hb[0] * z).dp, (d.box.t + hb[1] * z).dp)
            else WindowPosition((d.box.l + (d.box.w - w) / 2f).dp, (d.box.t + d.top + (d.box.h - d.top - d.bottom - h) / 2f).dp),
        size = DpSize(w.dp, h.dp),
    )
    // niri takes no rules from outside, but opens a window that can't change its size floating: so the Floofs window
    // opens that way there (never as a tile first), and can change its size again once it floats (told to X
    // directly: Java would take the window off the screen and put it back, a new window to niri)
    val fixedFirst = remember { (Hypr.kind == "niri" && hb != null).also { if (it) Floofs.hyprProbe.ownSizeLocked = true } }
    Window(onCloseRequest = onClose, title = "Floofs", state = state, icon = remember { BitmapPainter(appIcon()) }, resizable = !fixedFirst) {
        LaunchedEffect(Unit) {
            if (isMac) {
                // the den goes right up under the traffic lights: a see-through title bar, no title
                window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
            }
            // (on a small Linux screen it may be a little shorter, so it never comes to fill the screen; on Hyprland and
            // niri never bigger than its place, between the bar and the floofs' room)
            val minH = if (hb != null) minOf(600f * z, h) else if (isLinux) minOf(600f * z, maxOf(500f * z, h)) else 600f * z
            val minW = if (hb != null) minOf(860f * z, w) else 860f * z
            window.minimumSize = java.awt.Dimension(minW.toInt().coerceAtMost(d.box.w.toInt()), minH.toInt().coerceAtMost(d.box.h.toInt()))
            if (fixedFirst) launch {
                try {
                    // (once niri has it floating: never before it has seen it, or it would open it as a tile)
                    delay(700)
                    val until = System.currentTimeMillis() + 8000L
                    while (!Floofs.hyprProbe.ownFloats && System.currentTimeMillis() < until) delay(150)
                    val k = window.graphicsConfiguration?.defaultTransform?.scaleX ?: 1.0
                    val n = withContext(Dispatchers.IO) {
                        XConn.open()?.let { c -> runCatching { c.freeSize(ProcessHandle.current().pid(), "floofs", (minW * k).toInt(), (minH * k).toInt()) }.getOrDefault(0).also { c.close() } } ?: 0
                    }
                    Log.w("${Hypr.kind}: the Floofs window can change its size (${if (Floofs.hyprProbe.ownFloats) "floating" else "not floating yet"}, $n)")
                } finally {
                    // (then put in its place, at its size)
                    Floofs.hyprProbe.ownSizeLocked = false
                }
            }
            if (isMac) AppKit.activate()
            window.toFront()
            if (isLinux) { delay(1500); LinuxDesk.drawnBy(window.renderApi) }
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
        // a Mac screen is seen from further away than a phone: everything a little bigger. Linux: Java only scales
        // windows in whole steps; the desktop's own setting (1.25, 1.5...) makes up the rest
        val base = LocalDensity.current
        val extra = remember(base.density) { if (isLinux) linuxZoom(base.density) else 1f }
        CompositionLocalProvider(LocalDensity provides Density(base.density * UI_ZOOM * extra, base.fontScale)) {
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

/** Linux: how much more than Java's own scale ([javaScale]) the desktop's scale setting asks for. */
private fun linuxZoom(javaScale: Float): Float {
    // Hyprland: X programs are drawn at the screen's own pixels where it says so (Omarchy does), and scaled up by
    // Hyprland (a little blurred) where it doesn't
    val want = if (Floofs.wl) (if (Floofs.hyprProbe.xZero) Floofs.hyprProbe.latest?.scale ?: 1f else 1f)
        else Floofs.linuxProbe.latest?.scale ?: runCatching { XConn.open()?.let { c -> LinuxProbe.scaleOf(c).also { c.close() } } }.getOrNull() ?: 1f
    return (want / javaScale.coerceAtLeast(1f)).coerceIn(1f, 3f)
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
        Floofs::class.java.getResourceAsStream(if (isPc) "/Floofs-win.png" else "/Floofs.png")!!.use { org.jetbrains.skia.Image.makeFromEncoded(it.readBytes()).toComposeImageBitmap() }
    }.getOrElse { pawIcon() }
