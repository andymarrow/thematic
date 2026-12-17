package app.thematic.desktop

import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.BaseTSD
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.ShellAPI
import com.sun.jna.platform.win32.Shell32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions

/*
 * Windows: what Floofs reads from the screen (the windows, the taskbar, the battery, how long you've been away) and
 * the few things it asks of Windows (its see-through layer, the title bar's colour, opening at sign-in). Windows needs
 * no permission for any of this. Every call is a no-op elsewhere, and every failure is caught: Floofs carries on.
 *
 * Coordinates: Windows reports physical pixels; Java (and Floofs' desk) works in points, pixels divided by the
 * display's scale (1.5 at 150%). [toPoints] converts.
 */

internal interface Dwm : StdCallLibrary {
    fun DwmGetWindowAttribute(hwnd: WinDef.HWND, attr: Int, value: Pointer, size: Int): Int
    fun DwmSetWindowAttribute(hwnd: WinDef.HWND, attr: Int, value: Pointer, size: Int): Int
    /** Waits for the screen's next frame: smooth motion at the display's own pace, like a Mac's frame clock. */
    fun DwmFlush(): Int

    companion object {
        val lib: Dwm by lazy { Native.load("dwmapi", Dwm::class.java, W32APIOptions.DEFAULT_OPTIONS) }
        const val EXTENDED_FRAME_BOUNDS = 9
        const val CLOAKED = 14
        const val USE_IMMERSIVE_DARK_MODE = 20
        const val WINDOW_CORNER_PREFERENCE = 33
        const val BORDER_COLOR = 34
        const val CAPTION_COLOR = 35
        const val TEXT_COLOR = 36
    }
}

internal interface User32x : StdCallLibrary {
    fun IsIconic(hwnd: WinDef.HWND): Boolean
    fun IsZoomed(hwnd: WinDef.HWND): Boolean
    fun GetShellWindow(): WinDef.HWND?
    fun GetLayeredWindowAttributes(hwnd: WinDef.HWND, key: IntByReference?, alpha: com.sun.jna.ptr.ByteByReference?, flags: IntByReference?): Boolean

    companion object {
        val lib: User32x by lazy { Native.load("user32", User32x::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    }
}

internal interface Kernel32x : StdCallLibrary {
    @Structure.FieldOrder("ACLineStatus", "BatteryFlag", "BatteryLifePercent", "SystemStatusFlag", "BatteryLifeTime", "BatteryFullLifeTime")
    class PowerStatus : Structure() {
        @JvmField var ACLineStatus: Byte = 0
        @JvmField var BatteryFlag: Byte = 0
        @JvmField var BatteryLifePercent: Byte = 0
        @JvmField var SystemStatusFlag: Byte = 0
        @JvmField var BatteryLifeTime: Int = 0
        @JvmField var BatteryFullLifeTime: Int = 0
    }

    fun GetSystemPowerStatus(status: PowerStatus): Boolean

    companion object {
        val lib: Kernel32x by lazy { Native.load("kernel32", Kernel32x::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    }
}

/** One top-level window as Windows reports it, already in points. */
data class WinRaw(val hwnd: Long, val title: String, val cls: String, val app: String, val pid: Int, val box: Box, val zoomed: Boolean = false, val caption: Boolean = true)

object WinScreen {
    private const val GWL_EXSTYLE = -20
    private const val WS_EX_TOOLWINDOW = 0x00000080L
    private const val WS_EX_TRANSPARENT = 0x00000020L
    private const val WS_EX_LAYERED = 0x00080000L
    private const val WS_EX_APPWINDOW = 0x00040000L
    private const val WS_EX_NOREDIRECTIONBITMAP = 0x00200000L

    /** Classes that are never "a window to sit on": the desktop, the taskbars, Windows' own layers. */
    private val skipClasses = setOf(
        "Progman", "WorkerW", "Shell_TrayWnd", "Shell_SecondaryTrayWnd", "NotifyIconOverflowWindow",
        "Windows.UI.Core.CoreWindow", "ApplicationManager_DesktopShellWindow", "XamlExplorerHostIslandWindow",
        "TopLevelWindowForOverflowXamlIsland", "Xaml_WindowedPopupClass",
    )

    fun toPoints(r: WinDef.RECT, scale: Float) = Box(r.left / scale, r.top / scale, r.right / scale, r.bottom / scale)

    private fun cls(h: WinDef.HWND): String {
        val buf = CharArray(256)
        val n = User32.INSTANCE.GetClassName(h, buf, buf.size)
        return if (n > 0) String(buf, 0, n) else ""
    }

    private fun title(h: WinDef.HWND): String {
        val n = User32.INSTANCE.GetWindowTextLength(h)
        if (n <= 0) return ""
        val buf = CharArray(n + 1)
        User32.INSTANCE.GetWindowText(h, buf, buf.size)
        return String(buf).trimEnd('\u0000')
    }

    private fun cloaked(h: WinDef.HWND): Boolean = runCatching {
        val m = Memory(4)
        Dwm.lib.DwmGetWindowAttribute(h, Dwm.CLOAKED, m, 4) == 0 && m.getInt(0) != 0
    }.getOrDefault(false)

    /** The window's visible frame (without Windows 10/11's invisible resize border), in physical pixels. */
    private fun frame(h: WinDef.HWND): WinDef.RECT? {
        val r = WinDef.RECT()
        val ok = runCatching { Dwm.lib.DwmGetWindowAttribute(h, Dwm.EXTENDED_FRAME_BOUNDS, r.pointer, r.size()) == 0 }.getOrDefault(false)
        if (ok) { r.read(); return r }
        return if (User32.INSTANCE.GetWindowRect(h, r)) r else null
    }

    private val exeNames = HashMap<Int, String>()

    private fun exeOf(pid: Int): String = exeNames.getOrPut(pid) {
        ProcessHandle.of(pid.toLong()).flatMap { it.info().command() }.map { java.io.File(it).nameWithoutExtension }.orElse("")
    }.also { if (exeNames.size > 200) exeNames.clear() }

    /** The windows people use, front to back, in points: visible, not minimised, not a tool window. */
    fun windows(scale: Float): List<WinRaw> {
        if (!realWindows) return emptyList()
        val out = ArrayList<WinRaw>()
        runCatching {
            User32.INSTANCE.EnumWindows({ h, _ ->
                runCatching {
                    if (!User32.INSTANCE.IsWindowVisible(h) || User32x.lib.IsIconic(h)) return@runCatching
                    val c = cls(h)
                    if (c in skipClasses) return@runCatching
                    val ex = User32.INSTANCE.GetWindowLongPtr(h, GWL_EXSTYLE).toLong()
                    if (ex and WS_EX_TOOLWINDOW != 0L && ex and WS_EX_APPWINDOW == 0L) return@runCatching
                    // see-through layers other apps put over the screen: nothing to sit on
                    if (ex and WS_EX_TRANSPARENT != 0L) return@runCatching
                    if (ex and WS_EX_LAYERED != 0L) {
                        val a = com.sun.jna.ptr.ByteByReference(); val fl = IntByReference()
                        if (User32x.lib.GetLayeredWindowAttributes(h, null, a, fl) && fl.value and 0x2 != 0 && (a.value.toInt() and 0xFF) < 24) return@runCatching
                    }
                    if (cloaked(h)) return@runCatching
                    val t = title(h)
                    if (t.isEmpty()) return@runCatching
                    // Floofs' own window counts, as on a Mac (they sit on it, and it covers what's behind it); its
                    // floof windows and menu are tool windows, left out above
                    val pid = IntByReference().also { User32.INSTANCE.GetWindowThreadProcessId(h, it) }.value
                    val r = frame(h) ?: return@runCatching
                    val style = User32.INSTANCE.GetWindowLongPtr(h, -16).toLong() // GWL_STYLE
                    val caption = style and 0x00C00000L == 0x00C00000L // WS_CAPTION: a title bar
                    out += WinRaw(Pointer.nativeValue(h.pointer), t, c, exeOf(pid), pid, toPoints(r, scale), User32x.lib.IsZoomed(h), caption)
                }
                true
            }, null)
        }.onFailure { Log.w("windows: $it") }
        return out
    }

    /** The window you're using, if it's an app's (not the desktop or the taskbar). */
    fun front(): Long? = runCatching {
        if (!realWindows) return null
        val h = User32.INSTANCE.GetForegroundWindow() ?: return null
        if (cls(h) in skipClasses) null else Pointer.nativeValue(h.pointer)
    }.getOrNull()

    /** The taskbar: where it is (points), and whether it hides itself until the pointer comes near. */
    data class Bar(val box: Box, val autoHide: Boolean, val hwnd: Long)

    fun taskbar(scale: Float): Bar? = runCatching {
        if (!realWindows) return null
        val h = User32.INSTANCE.FindWindow("Shell_TrayWnd", null) ?: return null
        val r = WinDef.RECT()
        if (!User32.INSTANCE.GetWindowRect(h, r)) return null
        val abd = ShellAPI.APPBARDATA.ByReference().also { it.cbSize.setValue(it.size().toLong()) }
        val state = Shell32.INSTANCE.SHAppBarMessage(WinDef.DWORD(ShellAPI.ABM_GETSTATE.toLong()), abd).toInt()
        Bar(toPoints(r, scale), state and 0x1 != 0, Pointer.nativeValue(h.pointer)) // ABS_AUTOHIDE = 1
    }.onFailure { Log.w("taskbar: $it") }.getOrNull()

    /** Windows 10's clock is a window of its own in the taskbar (Windows 11's is drawn inside it). */
    fun clock10(scale: Float): Box? = runCatching {
        if (!realWindows) return null
        val bar = User32.INSTANCE.FindWindow("Shell_TrayWnd", null) ?: return null
        val tray = User32.INSTANCE.FindWindowEx(bar, null, "TrayNotifyWnd", null) ?: return null
        val clock = User32.INSTANCE.FindWindowEx(tray, null, "TrayClockWClass", null) ?: return null
        val r = WinDef.RECT()
        if (User32.INSTANCE.GetWindowRect(clock, r) && r.right > r.left) toPoints(r, scale) else null
    }.getOrNull()

    /** Seconds since the keyboard, mouse or touchpad was last used. */
    fun sinceInput(): Double = runCatching {
        if (!realWindows) return 0.0
        val li = WinUser.LASTINPUTINFO()
        if (!User32.INSTANCE.GetLastInputInfo(li)) return 0.0
        val now = Kernel32.INSTANCE.GetTickCount()
        ((now - li.dwTime).toLong() and 0xFFFFFFFFL) / 1000.0
    }.getOrDefault(0.0)

    private var lastTick = -1
    private var lastX = 0; private var lastY = 0
    private var keyAt = 0L

    /**
     * Seconds since a key was pressed, as far as Windows lets an app know without watching the keyboard: something
     * was used while the pointer stayed put and no mouse button was down. (A scroll wheel counts too; close enough.)
     */
    fun sinceKey(): Double = runCatching {
        if (!realWindows) return 1e9
        val li = WinUser.LASTINPUTINFO()
        if (!User32.INSTANCE.GetLastInputInfo(li)) return 1e9
        val pt = WinDef.POINT(); User32.INSTANCE.GetCursorPos(pt)
        val tick = li.dwTime
        if (lastTick != -1 && tick != lastTick && pt.x == lastX && pt.y == lastY) {
            val swap = User32.INSTANCE.GetSystemMetrics(23) != 0
            val pressed = User32.INSTANCE.GetAsyncKeyState(if (swap) 0x02 else 0x01).toInt() and 0x8000 != 0
            if (!pressed) keyAt = System.currentTimeMillis()
        }
        lastTick = tick; lastX = pt.x; lastY = pt.y
        if (keyAt == 0L) 1e9 else (System.currentTimeMillis() - keyAt) / 1000.0
    }.getOrDefault(1e9)

    /** Is the taskbar (and Start, and the tray) in light or dark? Windows' own setting, not the apps'. */
    fun lightSystem(): Boolean = runCatching {
        Advapi32Util.registryGetIntValue(WinReg.HKEY_CURRENT_USER, "Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize", "SystemUsesLightTheme") != 0
    }.getOrDefault(true)

    /** Battery percent and whether it's plugged in; null on a desktop PC without a battery. */
    fun battery(): Pair<Int, Boolean>? = runCatching {
        if (!realWindows) return null
        val s = Kernel32x.PowerStatus()
        if (!Kernel32x.lib.GetSystemPowerStatus(s)) return null
        val flag = s.BatteryFlag.toInt() and 0xFF
        val pct = s.BatteryLifePercent.toInt() and 0xFF
        if (flag and 128 != 0 || flag == 255 || pct > 100) null else pct to (s.ACLineStatus.toInt() == 1)
    }.getOrNull()

    // ---------------------------------------------------------------- Floofs' own windows

    fun hwnd(w: java.awt.Window): WinDef.HWND? = runCatching {
        if (!realWindows) return null
        val p = Native.getWindowPointer(w) ?: return null
        WinDef.HWND(p)
    }.onFailure { Log.w("hwnd: $it") }.getOrNull()

    private fun setInt(h: WinDef.HWND, attr: Int, v: Int): Boolean = runCatching {
        val m = Memory(4); m.setInt(0, v)
        Dwm.lib.DwmSetWindowAttribute(h, attr, m, 4) == 0
    }.getOrDefault(false)

    /**
     * The app window's title bar in the den's colour (Windows 11), with light or dark buttons to match; the title
     * text the same colour as the bar, so only the buttons show. [rgb]: 0xRRGGBB. Older Windows keeps its own.
     */
    fun titleBar(w: java.awt.Window, rgb: Int, dark: Boolean) {
        val h = hwnd(w) ?: return
        fun bgr(c: Int) = ((c and 0xFF) shl 16) or (c and 0xFF00) or ((c shr 16) and 0xFF)
        setInt(h, Dwm.USE_IMMERSIVE_DARK_MODE, if (dark) 1 else 0)
        setInt(h, Dwm.CAPTION_COLOR, bgr(rgb))
        setInt(h, Dwm.BORDER_COLOR, bgr(rgb))
        setInt(h, Dwm.TEXT_COLOR, bgr(rgb))
        // redraw the frame now, not at the next resize
        User32.INSTANCE.SetWindowPos(h, null, 0, 0, 0, 0, 0x0001 or 0x0002 or 0x0004 or 0x0010 or 0x0020) // NOSIZE|NOMOVE|NOZORDER|NOACTIVATE|FRAMECHANGED
    }

    /** A menu's look on Windows 11: rounded by Windows, with a one-pixel border in [border] (0xRRGGBB). */
    fun menuLook(w: java.awt.Window, bg: Int, border: Int) {
        val h = hwnd(w) ?: return
        fun bgr(c: Int) = ((c and 0xFF) shl 16) or (c and 0xFF00) or ((c shr 16) and 0xFF)
        setInt(h, Dwm.WINDOW_CORNER_PREFERENCE, 2) // round
        setInt(h, Dwm.BORDER_COLOR, bgr(border))
        setInt(h, Dwm.CAPTION_COLOR, bgr(bg))
    }

    /** Brings one of Floofs' windows to the front (allowed right after a click on Floofs' tray icon). */
    fun foreground(w: java.awt.Window) {
        val h = hwnd(w) ?: return
        runCatching { User32.INSTANCE.SetForegroundWindow(h) }
    }

    /** Waits for the next frame on screen; false when Windows can't say (the caller then sleeps instead). */
    fun nextFrame(): Boolean = realWindows && runCatching { Dwm.lib.DwmFlush() == 0 }.getOrDefault(false)

    // ---------------------------------------------------------------- opening at sign-in

    private const val RUN = "Software\\Microsoft\\Windows\\CurrentVersion\\Run"

    /** Floofs' own program file (Floofs.exe), when it runs from its install. */
    fun exe(): String? = System.getProperty("jpackage.app-path")?.takeIf { it.endsWith(".exe", ignoreCase = true) } ?: ProcessHandle.current().info().command().orElse(null)?.takeIf { it.endsWith(".exe", ignoreCase = true) && !it.endsWith("java.exe", ignoreCase = true) && !it.endsWith("javaw.exe", ignoreCase = true) }

    private const val APPROVED = "Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\StartupApproved\\Run"

    /** On when the Run entry is there and Task Manager's Startup page hasn't switched it off. */
    fun opensAtSignIn(): Boolean = realWindows && runCatching {
        Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, "Floofs") &&
            !runCatching { Advapi32Util.registryGetBinaryValue(WinReg.HKEY_CURRENT_USER, APPROVED, "Floofs").firstOrNull()?.toInt() == 3 }.getOrDefault(false)
    }.getOrDefault(false)

    fun openAtSignIn(on: Boolean) {
        if (!realWindows) return
        runCatching {
            if (on) {
                val exe = exe() ?: return
                // opened at sign-in: out on the desktop, the window stays closed
                Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, RUN, "Floofs", "\"$exe\" --login")
                // switched back on here after Task Manager switched it off: clear that too
                if (runCatching { Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, APPROVED, "Floofs") }.getOrDefault(false))
                    Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, APPROVED, "Floofs")
            } else if (Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, RUN, "Floofs")) {
                Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, RUN, "Floofs")
            }
        }.onFailure { Log.w("sign-in: $it") }
    }

    /**
     * floofs:// links (back from signing in and from paying) open Floofs: the browser starts Floofs.exe with the link,
     * and that second copy hands it to this one (see [WinLink]). Kept up to date on every start, for this user only.
     */
    fun registerLinks() {
        if (!realWindows) return
        val exe = exe() ?: return
        runCatching {
            val root = "Software\\Classes\\floofs"
            for (k in listOf(root, "$root\\shell", "$root\\shell\\open", "$root\\shell\\open\\command", "$root\\DefaultIcon")) {
                if (!Advapi32Util.registryKeyExists(WinReg.HKEY_CURRENT_USER, k)) Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, k)
            }
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, root, "", "URL:Floofs")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, root, "URL Protocol", "")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, "$root\\DefaultIcon", "", "\"$exe\",0")
            Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, "$root\\shell\\open\\command", "", "\"$exe\" \"%1\"")
        }.onFailure { Log.w("links: $it") }
    }

    @Suppress("unused") private val keep = BaseTSD.LONG_PTR::class
}
