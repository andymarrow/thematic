package app.thematic.desktop

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.NativeLongByReference
import com.sun.jna.ptr.PointerByReference
import java.io.File

/*
 * The X Window System, the parts Floofs uses on Linux. Every Linux desktop runs X programs: directly on an X11
 * session (Mint, Xfce, MATE...), through Xwayland on a Wayland one (Ubuntu, Fedora, KDE): one way of drawing the
 * floofs for every Linux.
 *
 * Declared by hand rather than with JNA's own X11 binding, which gets several of them wrong (it writes a C Bool
 * "true" as -1, so creating a window fails; its error event has two fields swapped) and lacks others. Structures are
 * read and written at their byte offsets on a 64-bit Linux (x86_64 and arm64 lay them out the same way), the only
 * kind Floofs runs on.
 */

internal interface Xlib : Library {
    fun XOpenDisplay(name: String?): Pointer?
    fun XCloseDisplay(d: Pointer): Int
    fun XDefaultScreen(d: Pointer): Int
    fun XRootWindow(d: Pointer, screen: Int): NativeLong
    fun XDisplayWidth(d: Pointer, screen: Int): Int
    fun XDisplayHeight(d: Pointer, screen: Int): Int
    fun XConnectionNumber(d: Pointer): Int
    fun XInternAtom(d: Pointer, name: String, onlyIfExists: Int): NativeLong
    fun XGetWindowProperty(
        d: Pointer, w: NativeLong, prop: NativeLong, offset: NativeLong, length: NativeLong, delete: Int, reqType: NativeLong,
        actualType: NativeLongByReference, actualFormat: IntByReference, nItems: NativeLongByReference,
        bytesAfter: NativeLongByReference, data: PointerByReference,
    ): Int
    fun XChangeProperty(d: Pointer, w: NativeLong, prop: NativeLong, type: NativeLong, format: Int, mode: Int, data: Pointer, n: Int): Int
    fun XFree(p: Pointer): Int
    fun XGetSelectionOwner(d: Pointer, selection: NativeLong): NativeLong
    fun XGetWindowAttributes(d: Pointer, w: NativeLong, attrs: Pointer): Int
    fun XMatchVisualInfo(d: Pointer, screen: Int, depth: Int, cls: Int, info: Pointer): Int
    fun XCreateColormap(d: Pointer, w: NativeLong, visual: Pointer, alloc: Int): NativeLong
    fun XCreateWindow(
        d: Pointer, parent: NativeLong, x: Int, y: Int, w: Int, h: Int, border: Int, depth: Int, cls: Int,
        visual: Pointer?, mask: NativeLong, attrs: Pointer?,
    ): NativeLong
    fun XDestroyWindow(d: Pointer, w: NativeLong): Int
    fun XMapWindow(d: Pointer, w: NativeLong): Int
    fun XMapRaised(d: Pointer, w: NativeLong): Int
    fun XUnmapWindow(d: Pointer, w: NativeLong): Int
    fun XRaiseWindow(d: Pointer, w: NativeLong): Int
    fun XMoveWindow(d: Pointer, w: NativeLong, x: Int, y: Int): Int
    fun XMoveResizeWindow(d: Pointer, w: NativeLong, x: Int, y: Int, width: Int, height: Int): Int
    fun XStoreName(d: Pointer, w: NativeLong, name: String): Int
    fun XCreateGC(d: Pointer, drawable: NativeLong, mask: NativeLong, values: Pointer?): Pointer?
    fun XFreeGC(d: Pointer, gc: Pointer): Int
    fun XCreateImage(d: Pointer, visual: Pointer, depth: Int, format: Int, offset: Int, data: Pointer, w: Int, h: Int, pad: Int, bytesPerLine: Int): Pointer?
    fun XPutImage(d: Pointer, drawable: NativeLong, gc: Pointer, image: Pointer, sx: Int, sy: Int, dx: Int, dy: Int, w: Int, h: Int): Int
    fun XClearArea(d: Pointer, w: NativeLong, x: Int, y: Int, width: Int, height: Int, exposures: Int): Int
    fun XFlush(d: Pointer): Int
    fun XSync(d: Pointer, discard: Int): Int
    fun XPending(d: Pointer): Int
    fun XNextEvent(d: Pointer, ev: Pointer): Int
    fun XSelectInput(d: Pointer, w: NativeLong, mask: NativeLong): Int
    fun XSendEvent(d: Pointer, w: NativeLong, propagate: Int, mask: NativeLong, ev: Pointer): Int
    fun XQueryPointer(
        d: Pointer, w: NativeLong, root: NativeLongByReference, child: NativeLongByReference,
        rootX: IntByReference, rootY: IntByReference, winX: IntByReference, winY: IntByReference, mask: IntByReference,
    ): Int
    fun XGetGeometry(
        d: Pointer, drawable: NativeLong, root: NativeLongByReference, x: IntByReference, y: IntByReference,
        w: IntByReference, h: IntByReference, border: IntByReference, depth: IntByReference,
    ): Int
    fun XTranslateCoordinates(d: Pointer, src: NativeLong, dst: NativeLong, sx: Int, sy: Int, dx: IntByReference, dy: IntByReference, child: NativeLongByReference): Int
    fun XSetErrorHandler(h: XErrors.Handler?): Pointer?
    fun XSetIOErrorHandler(h: XErrors.Gone?): Pointer?
    fun XConfigureWindow(d: Pointer, w: NativeLong, mask: Int, changes: Pointer): Int
    fun XChangeWindowAttributes(d: Pointer, w: NativeLong, mask: NativeLong, attrs: Pointer): Int
    fun XQueryTree(d: Pointer, w: NativeLong, root: NativeLongByReference, parent: NativeLongByReference, children: PointerByReference, n: IntByReference): Int
}

/** Shapes: which pixels of a window take clicks (and, with nothing blending the screen, which pixels show). */
internal interface Xext : Library {
    fun XShapeQueryExtension(d: Pointer, event: IntByReference, error: IntByReference): Int
    fun XShapeCombineRectangles(d: Pointer, w: NativeLong, kind: Int, x: Int, y: Int, rects: Pointer?, n: Int, op: Int, ordering: Int)
    fun XShapeCombineMask(d: Pointer, w: NativeLong, kind: Int, x: Int, y: Int, mask: NativeLong, op: Int)
}

/** Screens: where each monitor is and which one is the main one. */
internal interface Xrandr : Library {
    fun XRRGetMonitors(d: Pointer, w: NativeLong, active: Int, n: IntByReference): Pointer?
    fun XRRFreeMonitors(m: Pointer)
}

/** How long since anyone touched the keyboard or the mouse. */
internal interface Xss : Library {
    fun XScreenSaverQueryExtension(d: Pointer, event: IntByReference, error: IntByReference): Int
    fun XScreenSaverAllocInfo(): Pointer?
    fun XScreenSaverQueryInfo(d: Pointer, w: NativeLong, info: Pointer): Int
}

/** The C library: to end the program at once when the screen itself has gone, and to give back freed memory. */
internal interface LibC : Library {
    fun _exit(code: Int)
    fun malloc_trim(pad: NativeLong): Int
}

internal object X {
    val lib: Xlib by lazy { Native.load("libX11.so.6", Xlib::class.java) }
    val c: LibC by lazy { Native.load("c", LibC::class.java) }
    val ext: Xext? by lazy { optional("libXext.so.6", Xext::class.java) }
    val randr: Xrandr? by lazy { optional("libXrandr.so.2", Xrandr::class.java) }
    val ss: Xss? by lazy { optional("libXss.so.1", Xss::class.java) }

    /**
     * One of X's extra libraries, loaded from where it is, or null when it isn't on this computer (the screen saver's
     * is missing from some small installs). Only a file that's there is loaded: an old glibc (2.31, Ubuntu 20.04) can
     * crash reporting why a library it was asked for couldn't be found.
     */
    private fun <T : Library> optional(name: String, type: Class<T>): T? {
        val path = libDirs().map { File(it, name) }.firstOrNull { it.isFile }
            ?: return null.also { Log.w("x: no $name here") }
        return runCatching { Native.load(path.path, type) }.onFailure { Log.w("x: can't load $path: $it") }.getOrNull()
    }

    /** Where libraries are: what the program was told, what the system lists (ld.so.conf), and the usual folders. */
    private fun libDirs(): List<String> {
        val out = LinkedHashSet<String>()
        System.getenv("LD_LIBRARY_PATH")?.split(':')?.filter { it.startsWith("/") }?.let { out += it }
        runCatching {
            val confs = listOf(File("/etc/ld.so.conf")) + (File("/etc/ld.so.conf.d").listFiles { f -> f.name.endsWith(".conf") }?.sortedBy { it.name } ?: emptyList())
            for (f in confs) if (f.isFile) f.readLines().map { it.substringBefore('#').trim() }.filter { it.startsWith("/") }.forEach { out += it }
        }
        out += listOf("/usr/lib/x86_64-linux-gnu", "/lib/x86_64-linux-gnu", "/usr/lib/aarch64-linux-gnu", "/lib/aarch64-linux-gnu",
            "/usr/lib64", "/lib64", "/usr/lib", "/lib", "/usr/local/lib", "/run/current-system/sw/lib")
        return out.toList()
    }

    // event types
    const val ButtonPress = 4
    const val ButtonRelease = 5
    const val MotionNotify = 6
    const val CreateNotify = 16
    const val DestroyNotify = 17
    const val UnmapNotify = 18
    const val MapNotify = 19
    const val ReparentNotify = 21
    const val ConfigureNotify = 22
    const val PropertyNotify = 28
    const val ClientMessage = 33

    // event masks
    const val ButtonPressMask = 1L shl 2
    const val ButtonReleaseMask = 1L shl 3
    const val PointerMotionMask = 1L shl 6
    const val StructureNotifyMask = 1L shl 17
    const val SubstructureNotifyMask = 1L shl 19
    const val PropertyChangeMask = 1L shl 22

    // window attributes (XSetWindowAttributes, 112 bytes; the value mask says which are set)
    const val CWBackPixmap = 1L shl 0
    const val CWBackPixel = 1L shl 1
    const val CWBorderPixel = 1L shl 3
    const val CWOverrideRedirect = 1L shl 9
    const val CWEventMask = 1L shl 11
    const val CWColormap = 1L shl 13
    const val ATTR_SIZE = 112L
    const val ATTR_BACK_PIXMAP = 0L
    const val ATTR_BACK_PIXEL = 8L
    const val ATTR_BORDER_PIXEL = 24L
    const val ATTR_EVENT_MASK = 72L
    const val ATTR_OVERRIDE = 88L
    const val ATTR_COLORMAP = 96L

    // shapes
    const val ShapeBounding = 0
    const val ShapeInput = 2
    const val ShapeSet = 0
    const val Unsorted = 0
    const val YXBanded = 3

    const val InputOutput = 1
    const val TrueColor = 4
    const val ZPixmap = 2
    const val AllocNone = 0
    const val PropModeReplace = 0
    const val XA_ATOM = 4L
    const val XA_CARDINAL = 6L
    const val XA_STRING = 31L
    const val XA_WINDOW = 33L
    const val AnyPropertyType = 0L
    const val EVENT_SIZE = 192L

    // restacking (XWindowChanges, 40 bytes: sibling at 24, stack_mode at 32)
    const val CWSibling = 1 shl 5
    const val CWStackMode = 1 shl 6
    const val Below = 1
}

/**
 * X reports a mistake (a window that just closed, mostly) long after the call that made it, and its own handler
 * quits the whole program. Floofs' handler writes it down and carries on; mistakes on connections that aren't
 * Floofs' own (the app's window, drawn by Java) go to the handler that was there before.
 */
internal object XErrors {
    interface Handler : Callback { fun invoke(d: Pointer, e: Pointer): Int }

    private val ours = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()
    private var before: Function? = null
    @Volatile private var count = 0
    @Volatile private var installed = false
    @Volatile var lastCode = 0
        private set

    private val handler = object : Handler {
        override fun invoke(d: Pointer, e: Pointer): Int {
            if (Pointer.nativeValue(d) !in ours) return runCatching { before?.invokeInt(arrayOf(d, e)) ?: 0 }.getOrDefault(0)
            // XErrorEvent: type 0, display 8, resourceid 16, serial 24, error_code 32, request_code 33, minor_code 34
            val code = e.getByte(32).toInt() and 0xff
            val req = e.getByte(33).toInt() and 0xff
            lastCode = code
            // BadWindow (3), BadDrawable (9), BadMatch on a closed window (8): windows come and go between two looks
            if (count++ < 40 && code != 3 && code != 9) Log.w("x: error $code on request $req (resource 0x${java.lang.Long.toHexString(e.getLong(16))})")
            return 0
        }
    }

    @Synchronized fun adopt(d: Pointer) {
        ours += Pointer.nativeValue(d)
        if (!installed) {
            installed = true
            before = X.lib.XSetErrorHandler(handler)?.let { Function.getFunction(it) }
        }
        guard()
    }

    interface Gone : Callback { fun invoke(d: Pointer): Int }

    private val ending = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * The screen itself went away (logging out, the desktop's X server ending): every connection notices at once,
     * each on its own thread, and X's own way out (exit() from all of them together) crashes and leaves a crash
     * file in the home folder. The first to notice writes down what was being saved and ends Floofs at once;
     * the others wait here for that.
     */
    private val gone = object : Gone {
        override fun invoke(d: Pointer): Int {
            if (ending.compareAndSet(false, true)) {
                runCatching { Log.w("the screen went away: Floofs closes") }
                runCatching { android.content.Prefs.settle(800) }
                X.c._exit(0)
            }
            while (true) runCatching { Thread.sleep(60_000) }
        }
    }
    @Volatile private var guarded = false

    /** Floofs' own way out when the screen goes (for every connection, Java's own windows' too). */
    @Synchronized fun guard() {
        if (!realLinux) return
        // Java sets its own when it starts its windows (it returns, and X then calls exit()): this one goes over it
        runCatching { X.c; X.lib.XSetIOErrorHandler(gone) }.onSuccess { if (!guarded) { guarded = true; Log.w("x: ready for the screen going away") } }
    }

    fun drop(d: Pointer) { ours -= Pointer.nativeValue(d) }
}

/**
 * One connection to the X server, used by one thread only (X connections are not shared between threads here):
 * the floofs' windows have one, reading the desktop another, the app's own thread a third.
 */
internal class XConn private constructor(val d: Pointer) {
    val screen = X.lib.XDefaultScreen(d)
    val root: NativeLong = X.lib.XRootWindow(d, screen)
    private val atoms = HashMap<String, NativeLong>()

    // scratch for property reads (one thread per connection, so they can be reused)
    private val aType = NativeLongByReference()
    private val aFormat = IntByReference()
    private val nItems = NativeLongByReference()
    private val after = NativeLongByReference()
    private val data = PointerByReference()

    fun atom(name: String): NativeLong = atoms.getOrPut(name) { X.lib.XInternAtom(d, name, 0) }

    /** A property of 32-bit items (X hands them over as C longs: 8 bytes each). Null when it isn't there. */
    fun longs(w: NativeLong, prop: String, max: Long = 4096): LongArray? {
        val st = X.lib.XGetWindowProperty(d, w, atom(prop), NativeLong(0), NativeLong(max), 0, NativeLong(X.AnyPropertyType), aType, aFormat, nItems, after, data)
        val p = data.value
        if (st != 0 || p == null) return null
        try {
            if (aFormat.value != 32) return null
            val n = nItems.value.toInt()
            return LongArray(n) { p.getLong(it * 8L) }
        } finally { X.lib.XFree(p) }
    }

    fun long(w: NativeLong, prop: String): Long? = longs(w, prop, 1)?.firstOrNull()

    /** A text property (UTF8_STRING or STRING), with the items of a list joined by [sep]. */
    fun text(w: NativeLong, prop: String, max: Long = 65536, sep: Char = '\u0000'): String? {
        val st = X.lib.XGetWindowProperty(d, w, atom(prop), NativeLong(0), NativeLong(max / 4), 0, NativeLong(X.AnyPropertyType), aType, aFormat, nItems, after, data)
        val p = data.value
        if (st != 0 || p == null) return null
        try {
            if (aFormat.value != 8) return null
            val n = nItems.value.toInt()
            val bytes = p.getByteArray(0, n)
            return String(bytes, Charsets.UTF_8).trimEnd('\u0000').replace('\u0000', sep)
        } finally { X.lib.XFree(p) }
    }

    /** A property's raw bytes (8-bit items). */
    fun bytes(w: NativeLong, prop: String, max: Long = 65536): ByteArray? {
        val st = X.lib.XGetWindowProperty(d, w, atom(prop), NativeLong(0), NativeLong(max / 4), 0, NativeLong(X.AnyPropertyType), aType, aFormat, nItems, after, data)
        val p = data.value
        if (st != 0 || p == null) return null
        try {
            if (aFormat.value != 8) return null
            return p.getByteArray(0, nItems.value.toInt())
        } finally { X.lib.XFree(p) }
    }

    /**
     * The desktop's settings for programs (XSETTINGS: what GNOME, Cinnamon, Xfce and MATE tell every app, like the
     * window scale), as name to value (Int or String). Empty when no settings daemon runs.
     */
    fun xsettings(): Map<String, Any> {
        val owner = X.lib.XGetSelectionOwner(d, atom("_XSETTINGS_S$screen"))
        if (owner.toLong() == 0L) return emptyMap()
        val b = bytes(owner, "_XSETTINGS_SETTINGS", 1 shl 20) ?: return emptyMap()
        return runCatching {
            val buf = java.nio.ByteBuffer.wrap(b).order(if (b[0].toInt() == 1) java.nio.ByteOrder.BIG_ENDIAN else java.nio.ByteOrder.LITTLE_ENDIAN)
            val n = buf.getInt(8)
            var at = 12
            val out = HashMap<String, Any>()
            fun pad(x: Int) = (x + 3) and 3.inv()
            repeat(n) {
                val type = b[at].toInt()
                val len = buf.getShort(at + 2).toInt() and 0xffff
                val name = String(b, at + 4, len, Charsets.UTF_8)
                at += 4 + pad(len) + 4
                when (type) {
                    0 -> { out[name] = buf.getInt(at); at += 4 }
                    1 -> { val sl = buf.getInt(at); out[name] = String(b, at + 4, sl, Charsets.UTF_8); at += 4 + pad(sl) }
                    2 -> at += 8
                    else -> return@runCatching out
                }
            }
            out
        }.getOrDefault(emptyMap())
    }

    /** The atoms of an atom-list property, by name (asked for once per name). */
    fun atomSet(w: NativeLong, prop: String): Set<Long> = longs(w, prop, 64)?.toSet() ?: emptySet()

    /** Where a window's own area is, on the whole screen, in pixels: left, top, width, height. */
    fun rootGeometry(w: NativeLong): IntArray? {
        val r = NativeLongByReference(); val x = IntByReference(); val y = IntByReference()
        val ww = IntByReference(); val hh = IntByReference(); val b = IntByReference(); val dep = IntByReference()
        if (X.lib.XGetGeometry(d, w, r, x, y, ww, hh, b, dep) == 0) return null
        val dx = IntByReference(); val dy = IntByReference(); val child = NativeLongByReference()
        if (X.lib.XTranslateCoordinates(d, w, root, 0, 0, dx, dy, child) == 0) return null
        return intArrayOf(dx.value, dy.value, ww.value, hh.value)
    }

    /** The window's ancestor that is a child of the root (its frame, for a window the window manager framed). */
    fun topLevel(w: NativeLong): NativeLong {
        var cur = w
        val r = NativeLongByReference(); val p = NativeLongByReference(); val ch = PointerByReference(); val n = IntByReference()
        repeat(8) {
            if (X.lib.XQueryTree(d, cur, r, p, ch, n) == 0) return cur
            ch.value?.let { X.lib.XFree(it) }
            if (p.value.toLong() == root.toLong() || p.value.toLong() == 0L) return cur
            cur = p.value
        }
        return cur
    }

    /**
     * Lets the program's own windows of class [cls] (process [pid]) be sized again, from [minW] x [minH] pixels up:
     * their size hints ("WM_NORMAL_HINTS") lose the fixed size, keeping the rest. Done here rather than through Java,
     * which would take the window off the screen and put it back (a new window to niri). Returns how many.
     */
    fun freeSize(pid: Long, cls: String, minW: Int, minH: Int): Int {
        var n = 0
        for (id in stack()) {
            val w = NativeLong(id)
            if (cls !in wmClass(w).split(' ')) continue
            val p = long(w, "_NET_WM_PID")
            if (p != null && p != pid) continue
            val h = longs(w, "WM_NORMAL_HINTS", 18) ?: continue
            if (h.size < 18 || (h[0] and 32L) == 0L) continue
            val m = Memory(18 * 8L)
            for (i in 0 until 18) m.setLong(i * 8L, h[i])
            // flags: no maximum (32), the minimum (16) as given
            m.setLong(0, (h[0] and 32L.inv()) or 16L)
            m.setLong(5 * 8L, minW.toLong()); m.setLong(6 * 8L, minH.toLong())
            m.setLong(7 * 8L, 0L); m.setLong(8 * 8L, 0L)
            X.lib.XChangeProperty(d, w, atom("WM_NORMAL_HINTS"), atom("WM_SIZE_HINTS"), 32, 0, m, 18)
            n++
        }
        X.lib.XFlush(d)
        return n
    }

    /** The root's children, bottom to top (the stacking order). */
    fun stack(): LongArray {
        val r = NativeLongByReference(); val p = NativeLongByReference(); val ch = PointerByReference(); val n = IntByReference()
        if (X.lib.XQueryTree(d, root, r, p, ch, n) == 0) return LongArray(0)
        val ptr = ch.value ?: return LongArray(0)
        val out = LongArray(n.value) { ptr.getLong(it * 8L) }
        X.lib.XFree(ptr)
        return out
    }

    /** A window that takes input only and draws nothing (a guard window, a screen-edge strip), or one that's gone. */
    fun inputOnly(w: NativeLong): Boolean {
        val m = Memory(136)
        if (X.lib.XGetWindowAttributes(d, w, m) == 0) return true
        // XWindowAttributes.class (LP64): after x, y, width, height, border_width, depth, visual, root
        return m.getInt(40) == 2
    }

    /** The window's class (WM_CLASS: the program's name, and its class), lowercased and joined. */
    fun wmClass(w: NativeLong): String = text(w, "WM_CLASS", 512, ' ')?.lowercase() ?: ""

    /** Whether a program blends the screen (a compositor): see-through windows look see-through only then. */
    fun composited(): Boolean = compositor() != 0L

    /** The window that holds the compositor's selection (0 when nothing blends the screen). */
    fun compositor(): Long = X.lib.XGetSelectionOwner(d, atom("_NET_WM_CM_S$screen")).toLong()

    /** The pointer, in screen pixels (only as far as X knows: on Wayland, where it was last over an X window). */
    fun pointer(): IntArray? {
        val r = NativeLongByReference(); val c = NativeLongByReference()
        val rx = IntByReference(); val ry = IntByReference(); val wx = IntByReference(); val wy = IntByReference(); val m = IntByReference()
        if (X.lib.XQueryPointer(d, root, r, c, rx, ry, wx, wy, m) == 0) return null
        return intArrayOf(rx.value, ry.value, m.value)
    }

    fun close() { XErrors.drop(d); runCatching { X.lib.XCloseDisplay(d) } }

    companion object {
        /**
         * The name the window manager gives itself (_NET_WM_NAME of its check window), read before Java's window
         * toolkit starts, on a short connection of its own whose mistakes are ignored. Null when there's none.
         */
        fun wmName(): String? {
            if (!realLinux || System.getenv("DISPLAY").isNullOrBlank()) return null
            return runCatching {
                val d = X.lib.XOpenDisplay(null) ?: return null
                val quiet = object : XErrors.Handler { override fun invoke(d: Pointer, e: Pointer) = 0 }
                X.lib.XSetErrorHandler(quiet)
                try {
                    val c = XConn(d)
                    c.long(c.root, "_NET_SUPPORTING_WM_CHECK")?.let { c.text(NativeLong(it), "_NET_WM_NAME") }
                } finally {
                    runCatching { X.lib.XCloseDisplay(d) }
                    X.lib.XSetErrorHandler(null)   // back to Xlib's own, as Java expects to find it
                    java.lang.ref.Reference.reachabilityFence(quiet)
                }
            }.getOrNull()
        }

        /** A new connection to the screen Floofs runs on ($DISPLAY), or null when there's none. */
        fun open(): XConn? {
            if (!realLinux) return null
            val d = runCatching { X.lib.XOpenDisplay(null) }.onFailure { Log.w("x: can't load X: $it") }.getOrNull() ?: return null
            XErrors.adopt(d)
            return XConn(d)
        }
    }
}

/**
 * Whether the window manager called [wm] puts X windows on the screen as they are, with no frame window around
 * them: every Wayland desktop built on wlroots (sway, river, labwc, Wayfire...: "wlroots wm"), Hyprland ("Hyprland
 * :D"), niri (through xwayland-satellite), and the X tiling ones that don't frame (bspwm, dwm, xmonad, qtile,
 * spectrwm, LeftWM). GNOME, KDE, COSMIC, Cinnamon, Xfce, MATE, i3 and Openbox do frame their windows.
 */
internal fun noFrames(wm: String): Boolean {
    val n = wm.trim().lowercase()
    return n.startsWith("wlroots") || n.startsWith("hyprland") || n == "xwayland-satellite" ||
        n in setOf("bspwm", "dwm", "xmonad", "qtile", "spectrwm", "leftwm", "lg3d")
}

/** A scratch XEvent (192 bytes), read at its fields' offsets. */
internal class XEv {
    val m = Memory(X.EVENT_SIZE)
    val type get() = m.getInt(0)
    /** The window the event is about (XAnyEvent.window). */
    val window get() = m.getLong(32)
    // ButtonPress / ButtonRelease / MotionNotify
    val time get() = m.getLong(56)
    val xRoot get() = m.getInt(72)
    val yRoot get() = m.getInt(76)
    val state get() = m.getInt(80)
    val button get() = m.getInt(84)
    // ConfigureNotify (event 32, window 40, x 48, y 52, width 56, height 60, border 64, above 72, override 80)
    val cfgWindow get() = m.getLong(40)
    val cfgX get() = m.getInt(48)
    val cfgY get() = m.getInt(52)
    val cfgW get() = m.getInt(56)
    val cfgH get() = m.getInt(60)
    val cfgOverride get() = m.getInt(80) != 0
    // MapNotify / UnmapNotify (event 32, window 40, override 48 for MapNotify)
    val mapWindow get() = m.getLong(40)
    val mapOverride get() = m.getInt(48) != 0
    // CreateNotify (parent 32, window 40, x 48, y 52, width 56, height 60, border 64, override 68)
    val createOverride get() = m.getInt(68) != 0
    // PropertyNotify (window 32, atom 40)
    val propAtom get() = m.getLong(40)
    // ClientMessage (window 32, message_type 40, format 48, data 56)
    val msgType get() = m.getLong(40)
}

/**
 * How long since the person last used the keyboard or the pointer, and since they last typed. X keeps the first
 * (the screen saver's idle count); typing is input that came while the pointer stayed put with no button down, the
 * way Windows' Floofs tells them apart. Asked from several threads, so one connection behind a lock, and kept for a
 * quarter of a second.
 */
internal object LinuxIdle {
    private var c: XConn? = null
    private var info: Pointer? = null
    private var tried = false
    private var at = 0L
    private var idle = 0.0
    private var lastIdleMs = -1L
    private var lastX = Int.MIN_VALUE; private var lastY = Int.MIN_VALUE
    private var keyAt = 0L

    @Synchronized private fun look() {
        val now = System.currentTimeMillis()
        if (now - at < 250) return
        at = now
        if (!tried) {
            tried = true
            c = XConn.open()
            // the screen saver's count, where X has it (Xwayland often hasn't: then the desktop is asked instead)
            info = c?.let { conn -> X.ss?.let { s ->
                runCatching { if (s.XScreenSaverQueryExtension(conn.d, IntByReference(), IntByReference()) != 0) s.XScreenSaverAllocInfo() else null }.getOrNull()
            } }
            if (info == null) Log.w("idle: asking the desktop (${busIdle()?.let { "it answers" } ?: "no answer"})")
        }
        val conn = c ?: return
        val inf = info
        val ms: Long = if (inf != null) {
            if (X.ss!!.XScreenSaverQueryInfo(conn.d, conn.root, inf) == 0) return
            // XScreenSaverInfo: window 0, state 8, kind 12, til_or_since 16, idle 24 (milliseconds)
            inf.getLong(24)
        } else busIdle() ?: return
        idle = ms / 1000.0
        val p = conn.pointer()
        if (p != null) {
            val fresh = lastIdleMs >= 0 && ms < lastIdleMs
            val still = p[0] == lastX && p[1] == lastY
            val buttons = p[2] and (0x100 or 0x200 or 0x400) != 0
            if (fresh && still && !buttons) keyAt = now - ms
            lastX = p[0]; lastY = p[1]
        }
        lastIdleMs = ms
    }

    private var busWay = -1

    /** Milliseconds since the last input, from the desktop itself: GNOME's idle monitor, or KDE's screen saver. */
    private fun busIdle(): Long? {
        val b = Bus.session() ?: return null
        if (busWay == -1) busWay = when {
            b.hasOwner("org.gnome.Mutter.IdleMonitor") -> 1
            b.hasOwner("org.freedesktop.ScreenSaver") -> 2
            else -> 0
        }
        return when (busWay) {
            1 -> (b.call("org.gnome.Mutter.IdleMonitor", "/org/gnome/Mutter/IdleMonitor/Core", "org.gnome.Mutter.IdleMonitor", "GetIdletime", timeoutMs = 300)
                ?.body?.firstOrNull() as? Number)?.toLong()
            // KDE answers in milliseconds, as GNOME does
            2 -> (b.call("org.freedesktop.ScreenSaver", "/ScreenSaver", "org.freedesktop.ScreenSaver", "GetSessionIdleTime", timeoutMs = 300)
                ?.body?.firstOrNull() as? Number)?.toLong().also { if (it == null) busWay = 0 }
            else -> null
        }
    }

    fun sinceInput(): Double { look(); return idle }

    fun sinceKey(): Double { look(); return if (keyAt == 0L) 1e9 else (System.currentTimeMillis() - keyAt) / 1000.0 }
}
