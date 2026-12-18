package app.thematic.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.mac.CoreFoundation
import com.sun.jna.platform.mac.CoreFoundation.CFArrayRef
import com.sun.jna.platform.mac.CoreFoundation.CFBooleanRef
import com.sun.jna.platform.mac.CoreFoundation.CFDictionaryRef
import com.sun.jna.platform.mac.CoreFoundation.CFNumberRef
import com.sun.jna.platform.mac.CoreFoundation.CFStringRef
import com.sun.jna.ptr.PointerByReference
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue

/** Tests set floofs.os to "windows", "linux" or "mac" to see that system's screens; the real apps never do. */
private val pretendOs: String? = System.getProperty("floofs.os")

/** True when running on a Mac (everything in this file is a no-op elsewhere). */
val isMac: Boolean = pretendOs?.let { it == "mac" } ?: System.getProperty("os.name").orEmpty().lowercase().contains("mac")

/** True when running on Windows. */
val isWindows: Boolean = pretendOs?.let { it == "windows" } ?: System.getProperty("os.name").orEmpty().lowercase().startsWith("windows")

/** True only on a real Windows PC, where the Windows libraries can be called (false when a test pretends). */
val realWindows: Boolean = System.getProperty("os.name").orEmpty().lowercase().startsWith("windows")

/** True when running on Linux (any desktop: GNOME, KDE, Cinnamon, Xfce...). */
val isLinux: Boolean = pretendOs?.let { it == "linux" } ?: System.getProperty("os.name").orEmpty().lowercase().contains("linux")

/** True only on a real Linux computer, where its libraries can be called (false when a test pretends). */
val realLinux: Boolean = System.getProperty("os.name").orEmpty().lowercase().contains("linux")

/** A PC (Windows or Linux): no permissions to ask for, a panel or taskbar instead of a Dock, a tray icon. */
val isPc: Boolean get() = isWindows || isLinux

/** A tiny log next to the other apps' logs, for when something on a real Mac misbehaves. */
object Log {
    private val file: File? by lazy {
        when {
            isMac -> File(System.getProperty("user.home"), "Library/Logs/Floofs.log")
            isWindows -> File(System.getenv("LOCALAPPDATA") ?: System.getProperty("user.home"), "Floofs/Floofs.log")
            // the real app only (tests on a Linux build machine print instead)
            isLinux && pretendOs == null -> File(System.getenv("XDG_STATE_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.local/state"), "floofs/Floofs.log")
            else -> null
        }?.also { it.parentFile.mkdirs() }
    }
    /** Where the log is kept (the report shows its last lines). */
    val path: File? get() = file

    @Synchronized fun w(msg: String) {
        val line = "${java.time.LocalDateTime.now().withNano(0)} $msg\n"
        runCatching { file?.let { if (it.length() > 2_000_000) it.writeText(""); it.appendText(line) } }
        if (file == null) print(line)
    }
}

@Structure.FieldOrder("x", "y", "w", "h")
open class CGRect : Structure() {
    @JvmField var x = 0.0
    @JvmField var y = 0.0
    @JvmField var w = 0.0
    @JvmField var h = 0.0
}

internal interface CoreGraphics : Library {
    fun CGWindowListCopyWindowInfo(option: Int, relativeToWindow: Int): CFArrayRef?
    fun CGRectMakeWithDictionaryRepresentation(dict: CFDictionaryRef, rect: CGRect): Byte
    /** Seconds since the last event of a kind, from the whole session (no extra permission needed). */
    fun CGEventSourceSecondsSinceLastEventType(state: Int, type: Int): Double

    companion object {
        val lib: CoreGraphics by lazy { Native.load("CoreGraphics", CoreGraphics::class.java) }
        const val ON_SCREEN_ONLY = 1
        const val EXCLUDE_DESKTOP = 16
        const val COMBINED_SESSION = 0
        const val ANY_INPUT = -1 // kCGAnyInputEventType, ~0
        const val KEY_DOWN = 10
    }
}

internal interface AppServices : Library {
    fun AXIsProcessTrusted(): Byte
    fun AXIsProcessTrustedWithOptions(options: CFDictionaryRef?): Byte
    fun AXUIElementCreateApplication(pid: Int): Pointer?
    fun AXUIElementCopyAttributeValue(element: Pointer, attribute: CFStringRef, value: PointerByReference): Int
    fun AXUIElementSetMessagingTimeout(element: Pointer, seconds: Float): Int
    fun AXValueGetValue(value: Pointer, type: Int, out: Pointer): Byte

    companion object {
        val lib: AppServices by lazy { Native.load("ApplicationServices", AppServices::class.java) }
        const val CG_POINT = 1
        const val CG_SIZE = 2
    }
}

/** Core Foundation strings made once and kept (they're used as dictionary keys and attribute names). */
private object Keys {
    private val made = HashMap<String, CFStringRef>()
    @Synchronized fun of(s: String): CFStringRef = made.getOrPut(s) { CFStringRef.createCFString(s) }
}

/** What macOS tells us about windows, the Dock and the menu bar. */
object MacScreen {
    private val cf get() = CoreFoundation.INSTANCE

    private fun string(p: Pointer?): String? = p?.let { runCatching { CFStringRef(it).stringValue() }.getOrNull() }
    private fun number(p: Pointer?): Double? = p?.let { runCatching { CFNumberRef(it).doubleValue() }.getOrNull() }

    class RawWin(val id: Long, val owner: String, val pid: Int, val layer: Int, val box: Box, val alpha: Double)

    /** Every on-screen window, front to back (all layers: the menu bar's items are windows too). */
    fun windows(): List<RawWin> {
        if (!isMac) return emptyList()
        val arr = runCatching { CoreGraphics.lib.CGWindowListCopyWindowInfo(CoreGraphics.ON_SCREEN_ONLY or CoreGraphics.EXCLUDE_DESKTOP, 0) }
            .getOrNull() ?: return emptyList()
        val out = ArrayList<RawWin>()
        try {
            val n = arr.count
            val rect = CGRect()
            for (i in 0 until n) {
                val d = CFDictionaryRef(arr.getValueAtIndex(i) ?: continue)
                val layer = number(d.getValue(Keys.of("kCGWindowLayer")))?.toInt() ?: continue
                val id = number(d.getValue(Keys.of("kCGWindowNumber")))?.toLong() ?: continue
                val owner = string(d.getValue(Keys.of("kCGWindowOwnerName"))).orEmpty()
                val pid = number(d.getValue(Keys.of("kCGWindowOwnerPID")))?.toInt() ?: 0
                val alpha = number(d.getValue(Keys.of("kCGWindowAlpha"))) ?: 1.0
                val b = d.getValue(Keys.of("kCGWindowBounds")) ?: continue
                if (CoreGraphics.lib.CGRectMakeWithDictionaryRepresentation(CFDictionaryRef(b), rect).toInt() == 0) continue
                rect.read()
                out += RawWin(id, owner, pid, layer, Box(rect.x.toFloat(), rect.y.toFloat(), (rect.x + rect.w).toFloat(), (rect.y + rect.h).toFloat()), alpha)
            }
        } finally {
            runCatching { cf.CFRelease(arr) }
        }
        return out
    }

    /** Has the person let Floofs see other apps (System Settings > Privacy & Security > Accessibility)? */
    /** Seconds since you last touched the keyboard, the pointer or the trackpad. */
    fun sinceInput(): Double = if (realWindows) WinScreen.sinceInput() else if (realLinux && isLinux) LinuxIdle.sinceInput() else if (!isMac) 0.0 else
        runCatching { CoreGraphics.lib.CGEventSourceSecondsSinceLastEventType(CoreGraphics.COMBINED_SESSION, CoreGraphics.ANY_INPUT) }.getOrDefault(0.0)

    /** Seconds since you last pressed a key. */
    fun sinceKey(): Double = if (realWindows) WinScreen.sinceKey() else if (realLinux && isLinux) LinuxIdle.sinceKey() else if (!isMac) 1e9 else
        runCatching { CoreGraphics.lib.CGEventSourceSecondsSinceLastEventType(CoreGraphics.COMBINED_SESSION, CoreGraphics.KEY_DOWN) }.getOrDefault(1e9)

    fun trusted(): Boolean = isMac && runCatching { AppServices.lib.AXIsProcessTrusted().toInt() != 0 }.getOrDefault(false)

    /**
     * Ask macOS to show its "allow Floofs" prompt, and open the right page of System Settings ([open] false: the
     * prompt only). Floofs isn't signed by a known developer yet, so macOS ties the switch to one exact build: after an
     * update the switch still shows on but no longer counts. So when Floofs isn't allowed, its old entry is cleared
     * first, and the switch people then see is the real one.
     */
    fun askForAccess(open: Boolean = true) {
        if (!isMac) return
        Thread({
            if (!trusted()) forgetOldAccess()
            prompt()
            if (open) runCatching { ProcessBuilder("open", "x-apple.systempreferences:com.apple.preference.security?Privacy_Accessibility").start() }
        }, "floofs-access").apply { isDaemon = true }.start()
    }

    /** Clears Floofs' own Accessibility entry (only ever Floofs'), as `tccutil reset Accessibility app.thematic.mac`. */
    private fun forgetOldAccess() {
        runCatching {
            val p = ProcessBuilder("/usr/bin/tccutil", "reset", "Accessibility", BUNDLE_ID).redirectErrorStream(true).start()
            val done = p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS)
            Log.w("access: old entry cleared ${if (done) "exit ${p.exitValue()}" else "(still running)"}")
            Thread.sleep(400)
        }.onFailure { Log.w("access: couldn't clear the old entry: $it") }
    }

    private const val BUNDLE_ID = "app.thematic.mac"

    private fun prompt() {
        runCatching {
            val cfLib = NativeLibrary.getInstance("CoreFoundation")
            val dict = cf.CFDictionaryCreateMutable(null, CoreFoundation.CFIndex(1),
                cfLib.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks"), cfLib.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks"))
            val yes = CFBooleanRef(cfLib.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0))
            val key = runCatching {
                CFStringRef(NativeLibrary.getInstance("ApplicationServices").getGlobalVariableAddress("kAXTrustedCheckOptionPrompt").getPointer(0))
            }.getOrElse { Keys.of("AXTrustedCheckOptionPrompt") }
            cf.CFDictionarySetValue(dict, key, yes)
            val ok = AppServices.lib.AXIsProcessTrustedWithOptions(dict)
            Log.w("ask access: macOS asked, trusted=$ok")
            cf.CFRelease(dict)
        }.onFailure { Log.w("ask access: $it") }
    }

    private fun attr(el: Pointer, name: String): Pointer? {
        val ref = PointerByReference()
        val err = runCatching { AppServices.lib.AXUIElementCopyAttributeValue(el, Keys.of(name), ref) }.getOrDefault(-1)
        return if (err == 0) ref.value else null
    }

    private fun release(p: Pointer?) { if (p != null) runCatching { cf.CFRelease(CoreFoundation.CFTypeRef(p)) } }

    /** A text attribute of an accessibility element (the copy is released here). */
    private fun text(el: Pointer, name: String): String? {
        val v = attr(el, name) ?: return null
        return try { string(v) } finally { release(v) }
    }

    private fun frame(el: Pointer): Box? {
        val pos = attr(el, "AXPosition") ?: return null
        val size = attr(el, "AXSize") ?: run { release(pos); return null }
        try {
            val pt = Memory(16); val sz = Memory(16)
            if (AppServices.lib.AXValueGetValue(pos, AppServices.CG_POINT, pt).toInt() == 0) return null
            if (AppServices.lib.AXValueGetValue(size, AppServices.CG_SIZE, sz).toInt() == 0) return null
            val x = pt.getDouble(0).toFloat(); val y = pt.getDouble(8).toFloat()
            return Box(x, y, x + sz.getDouble(0).toFloat(), y + sz.getDouble(8).toFloat())
        } finally { release(pos); release(size) }
    }

    private fun children(el: Pointer): List<Pointer> {
        val arr = attr(el, "AXChildren") ?: return emptyList()
        val a = CFArrayRef(arr)
        return (0 until a.count).mapNotNull { a.getValueAtIndex(it) }.also { list -> list.forEach { cf.CFRetain(CoreFoundation.CFTypeRef(it)) }; release(arr) }
    }

    private val pids = HashMap<String, Long>()

    private fun pidOf(path: String): Int? {
        pids[path]?.let { known -> if (ProcessHandle.of(known).map { it.isAlive }.orElse(false)) return known.toInt() }
        return runCatching {
            ProcessHandle.allProcesses().filter { h -> h.info().command().orElse("").endsWith(path) }.findFirst().orElse(null)?.pid()
        }.getOrNull()?.also { pids[path] = it }?.toInt()
    }

    /** The Dock's app icons, where they are. Needs the Accessibility permission. */
    fun dockIcons(): List<DockIcon> {
        if (!trusted()) return emptyList()
        val pid = pidOf("/Dock.app/Contents/MacOS/Dock") ?: return emptyList()
        val app = AppServices.lib.AXUIElementCreateApplication(pid) ?: return emptyList()
        val out = ArrayList<DockIcon>()
        try {
            AppServices.lib.AXUIElementSetMessagingTimeout(app, 0.25f)
            for (list in children(app)) {
                if (text(list, "AXRole") == "AXList") for (item in children(list)) {
                    val sub = text(item, "AXSubrole").orEmpty()
                    if (sub == "AXSeparatorDockItem") { release(item); continue }
                    val title = text(item, "AXTitle").orEmpty()
                    frame(item)?.let { if (it.w > 8f && it.h > 8f) out += DockIcon(title.ifEmpty { "item${out.size}" }, title, it) }
                    release(item)
                }
                release(list)
            }
        } catch (t: Throwable) { Log.w("dock: $t") } finally { release(app) }
        return out
    }

    /** Battery, Wi-Fi and the clock in the menu bar, by what they are. Needs the Accessibility permission. */
    fun barItems(): List<MenuItem> {
        if (!trusted()) return emptyList()
        val pid = pidOf("/ControlCenter.app/Contents/MacOS/ControlCenter") ?: return emptyList()
        val app = AppServices.lib.AXUIElementCreateApplication(pid) ?: return emptyList()
        val out = ArrayList<MenuItem>()
        try {
            AppServices.lib.AXUIElementSetMessagingTimeout(app, 0.25f)
            val bar = attr(app, "AXExtrasMenuBar") ?: return emptyList()
            val seen = StringBuilder()
            for (item in children(bar)) {
                val id = (text(item, "AXIdentifier") ?: "").lowercase()
                val desc = (text(item, "AXDescription") ?: "").lowercase()
                val title = (text(item, "AXTitle") ?: "").lowercase()
                val kind = when {
                    "battery" in id || "battery" in desc -> BarItem.BATTERY
                    "wifi" in id || "wi-fi" in desc || "wifi" in desc -> BarItem.WIFI
                    // the clock goes by different names; it always shows a time
                    "clock" in id || "clock" in desc || TIME.containsMatchIn(desc) || TIME.containsMatchIn(title) -> BarItem.CLOCK
                    else -> BarItem.OTHER
                }
                frame(item)?.let { out += MenuItem(kind, it); seen.append("$kind[$id|$desc] ") }
                release(item)
            }
            release(bar)
            // still no clock: it's the wide item furthest right, where macOS always puts it
            if (out.none { it.kind == BarItem.CLOCK }) {
                out.filter { it.kind == BarItem.OTHER && it.box.w >= 50f }.maxByOrNull { it.box.r }?.let { c ->
                    out[out.indexOf(c)] = c.copy(kind = BarItem.CLOCK); seen.append("(clock = furthest right)")
                }
            }
            val sig = seen.toString()
            if (sig != lastBar) { lastBar = sig; Log.w("menu bar: $sig") }
        } catch (t: Throwable) { Log.w("menu bar: $t") } finally { release(app) }
        return out
    }

    private val TIME = Regex("\\b\\d{1,2}[:.]\\d{2}\\b")
    private var lastBar = ""

    private var lastBattery = 0L
    private var battery: Pair<Int, Boolean>? = null

    /** Battery level and whether it's plugged in, from `pmset` (checked every half minute). */
    fun battery(): Pair<Int, Boolean>? {
        if (!isMac) return null
        val now = System.currentTimeMillis()
        if (now - lastBattery < 30_000 && lastBattery != 0L) return battery
        lastBattery = now
        battery = runCatching {
            val p = ProcessBuilder("pmset", "-g", "batt").redirectErrorStream(true).start()
            val text = p.inputStream.bufferedReader().readText(); p.waitFor()
            val pct = Regex("(\\d+)%").find(text)?.groupValues?.get(1)?.toInt() ?: return@runCatching null
            val ac = text.contains("AC Power") || text.contains("charging;") && !text.contains("discharging")
            pct to ac
        }.getOrNull()
        return battery
    }

    fun online(): Boolean = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().toList().any { n ->
            n.isUp && !n.isLoopback && !n.isVirtual && n.inetAddresses.toList().any { a -> !a.isLoopbackAddress && !a.isLinkLocalAddress }
        }
    }.getOrDefault(true)
}

/** Objective-C calls into AppKit, always made on the main thread. */
object AppKit {
    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val send by lazy { objc.getFunction("objc_msgSend") }

    private fun cls(name: String): Pointer = objc.getFunction("objc_getClass").invokePointer(arrayOf(name))
    private fun sel(name: String): Pointer = objc.getFunction("sel_registerName").invokePointer(arrayOf(name))
    private fun ptr(recv: Pointer, s: String, vararg a: Any): Pointer? = send.invokePointer(arrayOf(recv, sel(s), *a))
    private fun long(recv: Pointer, s: String, vararg a: Any): Long = send.invokeLong(arrayOf(recv, sel(s), *a))
    private fun void(recv: Pointer, s: String, vararg a: Any) { send.invokeVoid(arrayOf(recv, sel(s), *a)) }

    // ---- the main thread ----

    private interface Dispatch : Library { fun dispatch_async_f(queue: Pointer, context: Pointer?, work: Work) }
    interface Work : Callback { fun invoke(context: Pointer?) }

    private val dispatch by lazy { Native.load("System", Dispatch::class.java) }
    private val mainQueue by lazy { NativeLibrary.getInstance("System").getGlobalVariableAddress("_dispatch_main_q") }
    private val jobs = ConcurrentLinkedQueue<() -> Unit>()
    private val drain = object : Work {
        override fun invoke(context: Pointer?) {
            while (true) { val j = jobs.poll() ?: break; runCatching(j).onFailure { Log.w("appkit: $it") } }
        }
    }

    @Volatile private var ranOnMain = false

    fun onMain(job: () -> Unit) {
        if (!isMac) return
        jobs.add(if (ranOnMain) job else ({ if (!ranOnMain) { ranOnMain = true; Log.w("appkit: main thread reached") }; job() }))
        runCatching { dispatch.dispatch_async_f(mainQueue, null, drain) }.onFailure { Log.w("dispatch: $it") }
    }

    private fun utf8(nsString: Pointer?): String? = nsString?.let { ptr(it, "UTF8String")?.getString(0) }

    private fun className(o: Pointer): String =
        runCatching { objc.getFunction("object_getClassName").invokeString(arrayOf(o), false) }.getOrNull() ?: "?"

    /**
     * The NSWindow with this title, from the app's own window list; failing that, the app's one borderless Java
     * window. (Only real windows are ever messaged: the handle Compose gives isn't always an Objective-C object, and
     * messaging anything else would crash the app.)
     */
    private fun nsWindow(title: String, awt: Long): Pointer? {
        val app = ptr(cls("NSApplication"), "sharedApplication") ?: run { Log.w("windows: no NSApp"); return null }
        val wins = ptr(app, "windows")
        val all = if (wins == null) emptyList() else (0 until long(wins, "count")).mapNotNull { ptr(wins, "objectAtIndex:", it) }
        all.firstOrNull { utf8(ptr(it, "title")) == title }?.let { Log.w("overlay: found by title"); return it }
        if (talk) Log.w("windows (${all.size}): " + all.joinToString { "${className(it)} '${utf8(ptr(it, "title"))}' style=${long(it, "styleMask")}" })
        all.firstOrNull { className(it).startsWith("AWTWindow") && (long(it, "styleMask") and 1L) == 0L }?.let { Log.w("overlay: found by kind"); return it }
        // straight from Java's own record of the window
        if (awt != 0L) {
            val o = Pointer(awt)
            val name = className(o)
            if (talk) Log.w("overlay: Java's window is a $name")
            if (name == "AWTWindow") return ptr(o, "nsWindow")
            if (name.startsWith("AWTWindow") || name.contains("Window")) return o
        }
        return null
    }

    /** The AppKit window under a Java window, from Java's own peer (0 when it can't be read). */
    fun awtHandle(w: java.awt.Window): Long = runCatching {
        val peer = java.awt.Component::class.java.getDeclaredField("peer").apply { isAccessible = true }.get(w) ?: return 0L
        val pw = peer.javaClass.getMethod("getPlatformWindow").apply { isAccessible = true }.invoke(peer) ?: return 0L
        var c: Class<*>? = pw.javaClass
        while (c != null) {
            val f = runCatching { c.getDeclaredField("ptr") }.getOrNull()
            if (f != null) { f.isAccessible = true; return f.getLong(pw) }
            c = c.superclass
        }
        0L
    }.onFailure { Log.w("java window: $it") }.getOrDefault(0L)

    private val windows = java.util.concurrent.ConcurrentHashMap<String, Pointer>()
    private var attempts = 0
    /** Whether this attempt writes to the log (the first ones, then one in twenty). */
    private var talk = true

    /** Whether the window with this title has been found and set up. */
    fun ready(title: String) = windows.containsKey(title)

    /**
     * Turn a borderless see-through window into the floofs' layer: above the menu bar and the Dock (but under
     * menus), on every Space and next to full-screen apps, never in the window cycle, no shadow, clicks pass through.
     */
    fun makeOverlay(title: String, awt: Long = 0L) = onMain {
        if (windows.containsKey(title)) return@onMain
        attempts++
        talk = attempts <= 45 || attempts % 20 == 0
        if (talk) Log.w("overlay: setting up")
        val w = nsWindow(title, awt) ?: run { if (talk) Log.w("overlay: no NSWindow for '$title'"); return@onMain }
        windows[title] = w
        void(w, "setLevel:", 26L)
        // canJoinAllSpaces | stationary | ignoresCycle | fullScreenAuxiliary
        void(w, "setCollectionBehavior:", (1L shl 0) or (1L shl 4) or (1L shl 6) or (1L shl 8))
        void(w, "setHasShadow:", false)
        void(w, "setIgnoresMouseEvents:", true)
        // found it: no name from now on, so it never turns up in Spotlight or the Window menu as "Floofs overlay"
        runCatching { ptr(cls("NSString"), "string")?.let { void(w, "setTitle:", it) }; void(w, "setExcludedFromWindowsMenu:", true) }
        Log.w("overlay ready")
    }

    /** Let the pointer through (true) or catch it because it's on a floof (false). */
    fun passClicks(title: String, through: Boolean) = onMain {
        windows[title]?.let { void(it, "setIgnoresMouseEvents:", through) }
    }

    /** Bring Floofs to the front, so a window it opens isn't hidden behind the app you're in. */
    fun activate() = onMain {
        ptr(cls("NSApplication"), "sharedApplication")?.let { void(it, "activateIgnoringOtherApps:", true) }
    }

    /** After playing with a floof, give the keyboard back to the app you were in. */
    fun giveBack() = onMain {
        ptr(cls("NSApplication"), "sharedApplication")?.let { void(it, "deactivate") }
    }

    /** Keep the overlay's level: AppKit can lower it again when windows are reordered. */
    fun keepOnTop(title: String) = onMain { windows[title]?.let { void(it, "setLevel:", 26L) } }

    /** An AppKit rectangle (points, origin at the bottom left of the main display). */
    @Structure.FieldOrder("x", "y", "w", "h")
    class NSRect(@JvmField var x: Double = 0.0, @JvmField var y: Double = 0.0, @JvmField var w: Double = 0.0, @JvmField var h: Double = 0.0) :
        Structure(), Structure.ByValue

    /**
     * Put the window over the whole display, menu bar included. macOS moves a new window down below the menu bar
     * when it first appears; once the window sits above the menu bar it may go back up. [l], [t], [w], [h]: the
     * display in Java's points (origin at the top left of the main display).
     */
    fun cover(title: String, l: Float, t: Float, w: Float, h: Float, mainH: Float) = onMain {
        val win = windows[title] ?: return@onMain
        val r = NSRect(l.toDouble(), (mainH - t - h).toDouble(), w.toDouble(), h.toDouble())
        send.invokeVoid(arrayOf(win, sel("setFrame:display:"), r, true))
    }
}
