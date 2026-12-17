package app.thematic.desktop

import com.sun.jna.Native
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

internal interface Shell32x : StdCallLibrary {
    fun SHQueryUserNotificationState(state: IntByReference): Int

    companion object {
        val lib: Shell32x by lazy { Native.load("shell32", Shell32x::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    }
}

/**
 * Builds a [Desk] on Windows, ten times a second: the windows, the taskbar along the bottom with its buttons and the
 * tray (clock, Wi-Fi, battery) as seats, the battery level, and whether something is playing full screen.
 *
 * - Taskbar at the bottom (the usual): its buttons are the Dock, its tray the floofs' clock and battery ([Desk.trayBelow]).
 * - Taskbar at the top: it's a menu bar; the floofs hang from its clock and battery, as on a Mac.
 * - On a side, or hiding itself: no seats; the floofs walk the bottom of the screen and the windows (keeping clear
 *   of the strip that brings an auto-hidden taskbar back).
 * - Maximised windows are left alone (their top is the top of the screen); minimised ones don't count.
 */
class WinProbe {
    private var lastIds: Set<Long>? = null
    private var lastWins: List<Win>? = null
    /** A window moved since the last look: look again soon, so whoever rides it keeps up. */
    var moving = false
        private set
    private var taskbarAt = 0L
    private var bar: WinScreen.Bar? = null

    fun read(s: Display): Desk {
        val now = System.currentTimeMillis()
        // every two seconds; every look when it hides itself (it slides up and down with the pointer)
        if (now - taskbarAt > 2000 || bar?.autoHide == true) { taskbarAt = now; bar = WinScreen.taskbar(s.scale) }
        val tb = bar?.takeIf { !it.autoHide && s.box.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) }
        // a taskbar that hides itself, slid up into view just now
        WinStage.barOver = bar?.let { it.autoHide && it.box.t < s.box.b - 6f && it.box.b > s.box.t + 6f } ?: false
        val bottom = tb != null && tb.box.w > tb.box.h && tb.box.t > s.box.t + s.box.h / 2
        val top = tb != null && tb.box.w > tb.box.h && tb.box.b < s.box.t + s.box.h / 2
        // anywhere but along the top (at the bottom, on a side, hiding itself), the taskbar is below the floofs:
        // nothing up there to hang from
        val below = !top
        val reading = WinTaskbar.latest
        val batt = WinScreen.battery()
        fun box(i: WinTaskbar.Item) = Box(i.l / s.scale, i.t / s.scale, i.r / s.scale, i.b / s.scale)

        val dockIcons = if (bottom) reading?.buttons.orEmpty().map { DockIcon(it.id, it.name, box(it)) }.filter { s.box.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) } else emptyList()
        val tray = ArrayList<MenuItem>()
        if (tb != null && (bottom || top)) {
            reading?.wifi?.let { tray += MenuItem(BarItem.WIFI, box(it)) }
            // a battery only on a PC that has one, and never the bell or the clock taken for it
            if (batt != null) reading?.battery?.takeIf { it != reading.notifs && it != reading.clock }?.let { tray += MenuItem(BarItem.BATTERY, box(it)) }
            val clock = reading?.clock?.let(::box) ?: WinScreen.clock10(s.scale)
            clock?.let { tray += MenuItem(BarItem.CLOCK, it) }
            reading?.notifs?.let { tray += MenuItem(BarItem.NOTIFS, box(it)) }
            if (bottom) reading?.start?.let { tray += MenuItem(BarItem.START, box(it)) }
        }

        val raw = WinScreen.windows(s.scale)
        val work = Box(s.box.l, s.box.t + if (top) tb!!.box.h else 0f, s.box.r, s.box.b - if (bottom) tb!!.box.h else 0f)
        // every window, maximised ones too: they hide what's behind them (and with their top at the top of the
        // screen they are never a seat themselves)
        val wins = raw.filter { w -> w.box.w > 40f && w.box.h > 40f && s.box.contains(w.box.l + w.box.w / 2, w.box.t + 8f) }
            .map { Win(it.hwnd, it.app, it.box) }
        // apps opened or closed: Windows 11 moves its middle group (Start included), so read the taskbar now
        val ids = raw.mapTo(HashSet()) { it.hwnd }
        if (lastIds != null && ids != lastIds) WinTaskbar.soon()
        lastIds = ids
        moving = wins != lastWins && lastWins != null && wins.size == lastWins?.size
        lastWins = wins

        val front = WinScreen.front()
        val frontRaw = raw.firstOrNull { it.hwnd == front }
        val state = runCatching { IntByReference().also { Shell32x.lib.SHQueryUserNotificationState(it) }.value }.getOrDefault(5)
        // a film, a game or a presentation filling the screen; or the front window covering the whole display
        // a maximised window with a title bar isn't a film or a game, even when the taskbar hides itself
        val fullScreen = state in 2..4 || (frontRaw != null && frontRaw.box.near(s.box, 2f) && !(frontRaw.zoomed && frontRaw.caption))
        return Desk(
            screen = s.box, scale = s.scale,
            menuBar = if (top) tb!!.box.h else 0f,
            // an auto-hidden or side taskbar: keep the floor a few points up, clear of the strip that brings it back
            dock = if (bottom) tb!!.box else Box(s.box.l, s.box.b - 3f, s.box.r, s.box.b),
            dockIcons = dockIcons,
            barItems = tray,
            windows = wins,
            frontApp = frontRaw?.app,
            fullScreen = fullScreen,
            battery = batt?.first, charging = batt?.second ?: false,
            online = true,
            trayBelow = below,
        )
    }
}
