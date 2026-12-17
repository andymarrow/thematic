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
    private var taskbarAt = 0L
    private var bar: WinScreen.Bar? = null

    fun read(s: Display): Desk {
        val now = System.currentTimeMillis()
        if (now - taskbarAt > 2000) { taskbarAt = now; bar = WinScreen.taskbar(s.scale) }
        val tb = bar?.takeIf { !it.autoHide && s.box.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) }
        val bottom = tb != null && tb.box.w > tb.box.h && tb.box.t > s.box.t + s.box.h / 2
        val top = tb != null && tb.box.w > tb.box.h && tb.box.b < s.box.t + s.box.h / 2
        val reading = WinTaskbar.latest
        fun box(i: WinTaskbar.Item) = Box(i.l / s.scale, i.t / s.scale, i.r / s.scale, i.b / s.scale)

        val dockIcons = if (bottom) reading?.buttons.orEmpty().map { DockIcon(it.id, it.name, box(it)) }.filter { s.box.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) } else emptyList()
        val tray = ArrayList<MenuItem>()
        if (tb != null && (bottom || top)) {
            reading?.wifi?.let { tray += MenuItem(BarItem.WIFI, box(it)) }
            reading?.battery?.let { tray += MenuItem(BarItem.BATTERY, box(it)) }
            val clock = reading?.clock?.let(::box) ?: WinScreen.clock10(s.scale)
            clock?.let { tray += MenuItem(BarItem.CLOCK, it) }
            reading?.notifs?.let { tray += MenuItem(BarItem.NOTIFS, box(it)) }
            reading?.start?.let { tray += MenuItem(BarItem.START, box(it)) }
        }

        val raw = WinScreen.windows(s.scale)
        val work = Box(s.box.l, s.box.t + if (top) tb!!.box.h else 0f, s.box.r, s.box.b - if (bottom) tb!!.box.h else 0f)
        val wins = raw.filter { w ->
            w.box.w > 40f && w.box.h > 40f && s.box.contains(w.box.l + w.box.w / 2, w.box.t + 8f) &&
                // maximised: its top is the top of the screen, nothing to stand on
                !(w.box.near(work, 3f) || (w.box.t <= work.t + 2f && w.box.w >= work.w - 4f))
        }.map { Win(it.hwnd, it.app, it.box) }

        val front = WinScreen.front()
        val frontRaw = raw.firstOrNull { it.hwnd == front }
        val state = runCatching { IntByReference().also { Shell32x.lib.SHQueryUserNotificationState(it) }.value }.getOrDefault(5)
        // a film, a game or a presentation filling the screen; or the front window covering the whole display
        val fullScreen = state in 2..4 || (frontRaw != null && frontRaw.box.near(s.box, 2f))
        val batt = WinScreen.battery()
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
            trayBelow = bottom,
        )
    }
}
