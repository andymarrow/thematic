package app.thematic.desktop

import app.thematic.engine.Engine
import app.thematic.engine.Pet
import com.sun.jna.Memory
import com.sun.jna.NativeLong
import com.sun.jna.Pointer
import com.sun.jna.ptr.IntByReference
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The floofs on Linux: each floof, or each group of floofs touching, in its own small see-through X window that the
 * window manager leaves alone (no title bar, never in the panel or Alt+Tab, never takes the focus), above the
 * other windows, exactly as on Windows (the same grouping and drawing: [WinStage.parts], [WinStage.group]).
 *
 * - Clicks: each window takes clicks only where a floof is painted (its "input shape"); anywhere else, the click
 *   goes to the window below, as if the floof's window weren't there.
 * - With nothing blending the screen (a plain X11 desktop with its effects off), a see-through window would show
 *   black where it's clear: then the window's own outline is cut to the floof's shape.
 * - Staying in front: when another window comes to the front, the floofs step back in front of it, at once, never
 *   on a timer; but never over a menu that just opened, and never over a locked screen: then they hide.
 *
 * The windows live on a small thread of their own, with their own connection to X: it makes them, hears the clicks
 * and what the other windows do, and puts the pixels the app's thread painted on screen.
 */
object LinuxStage {
    private const val MAX_WINDOWS = 16
    /** Windows grow and shrink in steps of this many pixels, so a walking floof's window isn't resized every frame. */
    private const val STEP = 16

    // ---------------------------------------------------------------- the windows' own thread

    private var s: XConn? = null
    private var wake = NativeLong(0)
    private var visual: Pointer? = null
    private var depth = 24
    private var colormap = NativeLong(0)
    private var gc: Pointer? = null
    @Volatile private var started = false
    @Volatile var composited = true
        private set
    private var shapes = false
    private val tasks = ConcurrentLinkedQueue<Runnable>()
    private val ours = ConcurrentHashMap.newKeySet<Long>()

    /** The app's own connection (used only from the app's thread): the pointer, and waking the windows' thread. */
    private var mine: XConn? = null
    private val wakeEv = Memory(X.EVENT_SIZE)

    /** What the windows heard: a press or a release of the main button, in screen pixels. */
    class Press(val down: Boolean, val x: Int, val y: Int, val at: Long)
    val presses = ConcurrentLinkedQueue<Press>()
    /** Called (on the windows' thread) when something was pressed, so the app can look sooner than it planned to. */
    @Volatile var onPress: (() -> Unit)? = null
    /** Called (on the windows' thread) when the other windows moved or changed, so the screen is read again soon. */
    @Volatile var onDesk: (() -> Unit)? = null
    /** Counts what the other windows did (moved, opened, closed, the front one changed). */
    @Volatile var changes = 0L
        private set

    /** The main button is held down on a floof (the pointer is then followed with what X reports). */
    @Volatile private var down = false
    @Volatile private var px = 0
    @Volatile private var py = 0
    /** The window the press landed on: X keeps sending it the pointer until the button is let go, so it stays. */
    @Volatile private var grip = 0L

    /**
     * A window that isn't the window manager's, and where it is: a menu or a tooltip ([POPUP]), a screen locker
     * ([LOCKER]: the floofs hide), a program's own window the window manager doesn't frame ([NAMED]: an older game
     * or player over the whole screen hides them too), or something with no name at all ([OTHER]). The floofs stay
     * under any of them they overlap while it's open (a menu that doesn't say it's a menu is still in front).
     */
    private class Loose(var l: Int, var t: Int, var r: Int, var b: Int, var mapped: Boolean, var kind: Int = 0)
    private val loose = HashMap<Long, Loose>()
    private const val POPUP = 1
    private const val LOCKER = 2
    private const val OTHER = 3
    private const val NAMED = 4
    /** Draws nothing (takes input only: the window manager's guard window, its screen-edge strips): never counts. */
    private const val IGNORE = 5
    /** What screen lockers call themselves (i3lock, xsecurelock, slock, light-locker, xscreensaver, the desktops' own). */
    private val lockers = listOf("lock", "screensaver", "xscreensaver", "kscreenlocker")
    private val popupTypes = listOf(
        "_NET_WM_WINDOW_TYPE_POPUP_MENU", "_NET_WM_WINDOW_TYPE_DROPDOWN_MENU", "_NET_WM_WINDOW_TYPE_MENU",
        "_NET_WM_WINDOW_TYPE_TOOLTIP", "_NET_WM_WINDOW_TYPE_COMBO", "_NET_WM_WINDOW_TYPE_NOTIFICATION",
    )

    /**
     * Menus, calendars and tooltips the desktop draws itself, which aren't X windows (Cinnamon's, told by its helper):
     * floofs overlapping one aren't drawn while it's open. Screen pixels: left, top, right, bottom.
     */
    @Volatile var shellPopups: List<IntArray> = emptyList()

    /**
     * The window in front, and its title bar (screen pixels: left, top, right, bottom), so that a floof hanging from
     * the bar over it steps behind it rather than covering its buttons. [frame]: its frame window (0: not an X window
     * Floofs can stack against; the floof is left out instead).
     */
    class Front(val frame: Long, val l: Int, val t: Int, val r: Int, val b: Int)
    @Volatile var front: Front? = null

    /** Docks that come and go over the screen's bottom (not the floofs' floor): the floofs stay under them. */
    class Dock(val frame: Long, val l: Int, val t: Int, val r: Int, val b: Int)
    @Volatile var docks: List<Dock> = emptyList()

    /** The compositor came or went: every window is painted again in the new way. */
    @Volatile private var repaintAll = false
    private var cmAt = 0L
    /** The window that owns the compositor's selection when the floofs' windows were made (0: none). */
    private var cmOwner = 0L
    private var screenW = 0
    private var screenH = 0
    /** The whole X screen's width in pixels (0 before it's known). */
    val width get() = screenW
    /** A locked screen (or a screen saver) is up: the floofs hide until it's gone. */
    @Volatile var covered = false
        private set
    /** xscreensaver has blanked or locked the screen. */
    private var saver = false

    fun start(): Boolean {
        if (started || !realLinux) return started
        val ready = CompletableFuture<Boolean>()
        thread(name = "floofs-x", isDaemon = true) {
            val c = XConn.open()
            if (c == null) { ready.complete(false); return@thread }
            runCatching { setUp(c) }.onFailure { Log.w("linux stage: ${it.stackTraceToString().take(1500)}"); ready.complete(false); return@thread }
            s = c
            ready.complete(true)
            loop(c)
        }
        started = runCatching { ready.get(5, TimeUnit.SECONDS) }.getOrDefault(false)
        Log.w("floof windows ${if (started) "ready" else "not ready"} (blended ${composited}, shapes $shapes, depth $depth)")
        return started
    }

    private fun setUp(c: XConn) {
        val x = X.lib
        shapes = X.ext?.let { e -> runCatching { e.XShapeQueryExtension(c.d, IntByReference(), IntByReference()) != 0 }.getOrDefault(false) } ?: false
        // the windows are made for whoever blends the screen now: a compositor that starts after this (at log in,
        // a few seconds behind Floofs) is a new one, and the floofs move into fresh windows for it
        cmOwner = c.compositor()
        composited = cmOwner != 0L
        screenW = x.XDisplayWidth(c.d, c.screen); screenH = x.XDisplayHeight(c.d, c.screen)
        // a 32-bit window (its pixels carry how see-through they are), with its own colours
        val vi = Memory(64)
        if (x.XMatchVisualInfo(c.d, c.screen, 32, X.TrueColor, vi) != 0) {
            visual = vi.getPointer(0); depth = 32
        } else {
            x.XMatchVisualInfo(c.d, c.screen, 24, X.TrueColor, vi)
            visual = vi.getPointer(0); depth = 24
        }
        colormap = x.XCreateColormap(c.d, c.root, visual!!, X.AllocNone)
        // a window nobody sees, for the app's thread to knock on
        wake = x.XCreateWindow(c.d, c.root, -10, -10, 1, 1, 0, 0, 2 /* InputOnly */, null, NativeLong(0), null)
        ours += wake.toLong()
        // the windows coming and going, the root's properties, and the root itself (the screen's size)
        x.XSelectInput(c.d, c.root, NativeLong(X.SubstructureNotifyMask or X.PropertyChangeMask or X.StructureNotifyMask))
        x.XFlush(c.d)
    }

    private fun loop(c: XConn) {
        val ev = XEv()
        while (true) {
            runCatching {
                X.lib.XNextEvent(c.d, ev.m)
                var raise = false
                do {
                    raise = heard(c, ev) or raise
                } while (X.lib.XPending(c.d) > 0 && X.lib.XNextEvent(c.d, ev.m) == 0)
                while (true) { val t = tasks.poll() ?: break; runCatching { t.run() }.onFailure { Log.w("x task: $it") } }
                if (raise) raiseAll(c)
                X.lib.XFlush(c.d)
            }.onFailure { Log.w("x loop: $it"); Thread.sleep(50) }
        }
    }

    /** One thing X said. Returns true when the floofs should step back in front. */
    private fun heard(c: XConn, ev: XEv): Boolean {
        when (ev.type) {
            X.ButtonPress -> if (ev.button == 1) {
                down = true; grip = ev.window; px = ev.xRoot; py = ev.yRoot
                presses += Press(true, ev.xRoot, ev.yRoot, System.currentTimeMillis()); onPress?.invoke()
            }
            X.ButtonRelease -> if (ev.button == 1 && down) {
                down = false; px = ev.xRoot; py = ev.yRoot
                presses += Press(false, ev.xRoot, ev.yRoot, System.currentTimeMillis()); onPress?.invoke()
            }
            X.MotionNotify -> { px = ev.xRoot; py = ev.yRoot }
            X.CreateNotify -> if (ev.createOverride && ev.cfgWindow !in ours) {
                loose[ev.cfgWindow] = Loose(ev.cfgX, ev.cfgY, ev.cfgX + ev.cfgW, ev.cfgY + ev.cfgH, false)
            }
            X.ConfigureNotify -> {
                val w = ev.cfgWindow
                if (w in ours) return false
                // the screen itself changed size (a monitor plugged in, a new resolution)
                if (w == c.root.toLong()) { screenW = ev.cfgW; screenH = ev.cfgH; checkCovered(c); changed(); return true }
                if (ev.cfgOverride) {
                    val e = loose[w] ?: Loose(0, 0, 0, 0, false).also { loose[w] = it }
                    e.l = ev.cfgX; e.t = ev.cfgY; e.r = ev.cfgX + ev.cfgW; e.b = ev.cfgY + ev.cfgH
                    if (e.mapped && e.kind != LOCKER && e.kind != IGNORE) underPopup(c, w, e)
                    if (e.mapped && e.kind == NAMED) checkCovered(c)
                    return false
                }
                changed()
                return true
            }
            X.MapNotify -> {
                val w = ev.mapWindow
                if (w in ours) return false
                if (ev.mapOverride) {
                    val e = loose[w] ?: Loose(0, 0, 0, 0, false).also { loose[w] = it }
                    e.mapped = true
                    // menus are often the same window shown again: look at what it is every time
                    e.kind = kindOf(c, w)
                    if (e.kind == LOCKER || e.kind == NAMED) checkCovered(c)
                    if (e.kind != LOCKER && e.kind != IGNORE) underPopup(c, w, e)
                    return false
                }
                changed(); return true
            }
            X.UnmapNotify -> {
                val w = ev.mapWindow
                if (w in ours) return false
                loose[w]?.let { e ->
                    e.mapped = false
                    if (e.kind == LOCKER || e.kind == NAMED) checkCovered(c)
                    // a menu closed: the floofs it was over step back up
                    return e.kind != LOCKER && e.kind != IGNORE
                }
                changed(); return false
            }
            X.DestroyNotify -> { val k = loose.remove(ev.mapWindow)?.kind; if (k == LOCKER || k == NAMED) checkCovered(c) }
            X.PropertyNotify -> if (ev.window == c.root.toLong()) {
                // xscreensaver says on the root window when it blanks or locks the screen (it has no other way)
                if (ev.propAtom == c.atom("_SCREENSAVER_STATUS").toLong()) {
                    val st = c.longs(c.root, "_SCREENSAVER_STATUS", 3)?.firstOrNull() ?: 0L
                    val on = st != 0L && (st == c.atom("BLANK").toLong() || st == c.atom("LOCK").toLong())
                    if (on != saver) { saver = on; checkCovered(c) }
                    return false
                }
                changed(); return true
            }
        }
        return false
    }

    private fun changed() { changes++; onDesk?.invoke() }

    /** A menu or tooltip (by the type it says it is), a screen locker (by its name), or neither. */
    private fun kindOf(c: XConn, w: Long): Int {
        val win = NativeLong(w)
        if (c.inputOnly(win)) return IGNORE
        val types = c.atomSet(win, "_NET_WM_WINDOW_TYPE")
        if (popupTypes.any { c.atom(it).toLong() in types }) return POPUP
        val cls = c.wmClass(win)
        if (cls.isNotEmpty() && lockers.any { it in cls }) return LOCKER
        // the compositor's own layer and other helpers have no name; a game or a player does
        if (cls.isNotEmpty() || !c.text(win, "WM_NAME", 256).isNullOrEmpty()) return NAMED
        return OTHER
    }

    /** A screen locker is up, or xscreensaver has blanked the screen: the floofs hide. */
    private fun checkCovered(c: XConn) {
        // a program's own window over the whole screen counts once it's in front of the window that was (a window
        // the desktop keeps at the bottom doesn't)
        val fr = front?.frame ?: 0L
        val order = if (fr != 0L) c.stack() else null
        val now = saver || loose.entries.any { (w, it) ->
            it.mapped && (it.kind == LOCKER || it.kind == NAMED && it.l <= 0 && it.t <= 0 && it.r >= screenW && it.b >= screenH &&
                (order == null || order.indexOf(w) > order.indexOf(fr)))
        }
        if (now != covered) { covered = now; Log.w(if (now) "screen locked: floofs hide" else "screen unlocked"); onPress?.invoke() }
    }

    private val changes40 = Memory(40)

    /** Puts floof window [sl] right under window [sibling] (both the root's children). */
    private fun stackBelow(c: XConn, sl: Slot, sibling: Long) {
        changes40.clear()
        changes40.setLong(24, sibling)
        changes40.setInt(32, X.Below)
        X.lib.XConfigureWindow(c.d, sl.xid, X.CWSibling or X.CWStackMode, changes40)
    }

    private fun overlaps(sl: Slot, l: Int, t: Int, r: Int, b: Int) = l < sl.x + sl.w && sl.x < r && t < sl.y + sl.h && sl.y < b

    /** A menu opened (or moved): every floof under it goes under it (and under any other open menu it overlaps). */
    private fun underPopup(c: XConn, w: Long, e: Loose) {
        var order: LongArray? = null
        for (sl in slots) if (sl.shown && overlaps(sl, e.l, e.t, e.r, e.b)) place(c, sl, order ?: c.stack().also { order = it })
    }

    /** Anything open that isn't the window manager's (a menu, a tooltip) that floofs go under. */
    private fun openOnes() = loose.values.any { it.mapped && it.kind != LOCKER && it.kind != IGNORE }

    /**
     * The lowest open window that isn't the window manager's and that [sl] overlaps (a menu with its submenu open:
     * under both), or 0. [order]: the root's children, bottom to top, when already asked for.
     */
    private fun lowestOver(c: XConn, sl: Slot, order: LongArray?): Long {
        var only = 0L; var n = 0
        for ((w, o) in loose) if (o.mapped && o.kind != LOCKER && o.kind != IGNORE && overlaps(sl, o.l, o.t, o.r, o.b)) { only = w; n++ }
        if (n <= 1) return only
        val stack = order ?: c.stack()
        for (w in stack) loose[w]?.let { o -> if (o.mapped && o.kind != LOCKER && o.kind != IGNORE && overlaps(sl, o.l, o.t, o.r, o.b)) return w }
        return only
    }

    /**
     * Where a floof window goes in the stack: under an open menu or tooltip it overlaps; behind the window in front
     * when it hangs over its title bar; under a dock that comes and goes; otherwise in front of everything.
     */
    private fun place(c: XConn, sl: Slot, order: LongArray? = null) {
        val t = target(c, sl, order)
        sl.under = t
        if (t != 0L) stackBelow(c, sl, t) else X.lib.XRaiseWindow(c.d, sl.xid)
    }

    /** The window [sl] goes just under (see [place]), or 0: in front of everything. */
    private fun target(c: XConn, sl: Slot, order: LongArray?): Long {
        val under = lowestOver(c, sl, order)
        if (under != 0L) return under
        if (sl.behind != 0L) return sl.behind
        return docks.firstOrNull { d -> d.frame != 0L && overlaps(sl, d.l, d.t, d.r, d.b) }?.frame ?: 0L
    }

    /** Back in front of the other windows (each where it belongs: see [place]), unless the screen is locked. */
    private fun raiseAll(c: XConn) {
        if (covered || LinuxDesk.locked) return
        var order: LongArray? = null
        for (sl in slots) if (sl.shown) place(c, sl, order ?: (if (loose.values.count { it.mapped && it.kind != LOCKER && it.kind != IGNORE } > 1) c.stack() else null).also { order = it })
    }

    /**
     * The compositor came or went (switched on or off in the desktop's settings, restarted): with one, the floofs'
     * windows blend; without one, each window is cut to the floofs' shape and shows nothing where it's clear.
     */
    private fun follow(c: XConn) {
        val now = System.currentTimeMillis()
        // a compositor that has just started: once it has settled, the floofs move into fresh windows once more
        // (one starting up can miss windows made in its first moments, Xfce's does)
        if (settleAt != 0L && now >= settleAt) {
            settleAt = 0L
            if (c.compositor() == cmOwner && composited) { fresh(c); Log.w("the screen settled: floofs painted anew") }
        }
        if (now - cmAt < 2000) return
        cmAt = now
        // who blends the screen, not just whether anyone does: a compositor that restarts quickly (a desktop
        // replacing itself, a setting turned off and on) is a new one too
        val owner = c.compositor()
        if (owner == cmOwner) return
        cmOwner = owner
        composited = owner != 0L
        // a compositor that starts finds the windows already there on its own terms, and some never draw them
        // (Xfce's); new windows are what every compositor knows to draw: the floofs move into fresh ones
        fresh(c)
        if (composited) settleAt = now + SETTLE_MS
        Log.w("the screen ${if (composited) "blends windows now" else "stopped blending windows"}: floofs painted the new way")
    }

    /** When the floofs move into fresh windows again after a compositor started (0: not waiting). */
    @Volatile private var settleAt = 0L
    private const val SETTLE_MS = 2500L

    /** Every floof window swapped for a new one (painted again on the next frame). */
    private fun fresh(c: XConn) {
        val x = X.lib
        for (sl in slots) {
            val nw = window(c) ?: continue
            val old = sl.xid
            sl.xid = nw
            x.XDestroyWindow(c.d, old)
            ours -= old.toLong()
            if (grip == old.toLong()) grip = nw.toLong()
            sl.shown = false; sl.x = Int.MIN_VALUE; sl.y = Int.MIN_VALUE; sl.w = 0; sl.h = 0
            sl.inputKey = 0; sl.boundKey = 0; sl.behind = 0L; sl.under = 0L
        }
        repaintAll = true
    }

    /** Runs [f] on the windows' thread and waits for it (at most a moment). */
    private fun <T> onThread(f: (XConn) -> T): T? {
        val c = s ?: return null
        val r = CompletableFuture<T>()
        tasks += Runnable { r.complete(runCatching { f(c) }.onFailure { Log.w("x: $it") }.getOrNull()) }
        knock()
        return runCatching { r.get(2, TimeUnit.SECONDS) }.getOrNull()
    }

    /** Wakes the windows' thread (it sleeps until X has something for it). */
    private fun knock() {
        val a = mine ?: XConn.open()?.also { mine = it } ?: return
        wakeEv.clear()
        wakeEv.setInt(0, X.ClientMessage)
        wakeEv.setLong(32, wake.toLong())
        wakeEv.setLong(40, a.atom("FLOOFS_WAKE").toLong())
        wakeEv.setInt(48, 32)
        X.lib.XSendEvent(a.d, wake, 0, NativeLong(0), wakeEv)
        X.lib.XFlush(a.d)
    }

    /** The pointer, in screen pixels, as X last saw it (from the app's thread). */
    fun pointer(): IntArray? = if (down) intArrayOf(px, py, 0x100) else (mine ?: XConn.open()?.also { mine = it })?.pointer()

    // ---------------------------------------------------------------- one window and its pixels

    private class Slot(@Volatile var xid: NativeLong) {
        var mem: Memory? = null
        var image: Pointer? = null
        var surface: Surface? = null
        var capW = 0; var capH = 0
        // set on the windows' thread, read on the app's
        @Volatile var shown = false
        var key = -1
        // where it is and how big, in screen pixels (as last told to X)
        @Volatile var x = Int.MIN_VALUE
        @Volatile var y = Int.MIN_VALUE
        @Volatile var w = 0
        @Volatile var h = 0
        var inputKey = 0
        var boundKey = 0
        /** The window it's stacked right under (the window in front, whose title bar it hangs over), or 0. */
        var behind = 0L
        /** The window it was last put right under (an open menu, the window in front, a dock), or 0: in front of all. */
        var under = 0L
        /** What the app's thread wants [behind] to be. */
        var wantBehind = 0L
        /** When its pixels were last painted (System.nanoTime). */
        var paintedAt = 0L
        /** Which of the desktop's popups it was painted under (0: none). */
        var overKey = 0

        /** Pixels for at least [w] x [h], kept and reused; grown in steps so a walking floof doesn't reallocate. */
        fun fit(w: Int, h: Int): Boolean {
            if (w <= capW && h <= capH && surface != null) return true
            val cw = maxOf(capW, ((w + 63) / 64) * 64); val ch = maxOf(capH, ((h + 63) / 64) * 64)
            val m = Memory(cw.toLong() * ch * 4)
            val img = onThread { c -> X.lib.XCreateImage(c.d, visual!!, depth, X.ZPixmap, 0, m, cw, ch, 32, cw * 4) } ?: return false
            free()
            mem = m; image = img; capW = cw; capH = ch
            // Skia's 32-bit pixels on Linux are BGRA, premultiplied: what a 32-bit X window takes, byte for byte
            surface = Surface.makeRasterDirect(ImageInfo.makeN32Premul(cw, ch), Pointer.nativeValue(m), cw * 4)
            return true
        }

        fun free() {
            surface?.close(); surface = null
            // the picture's pixels are Floofs' own: only the description goes back to X
            image?.let { img -> img.setPointer(16, null); onThread { X.lib.XFree(img) } }; image = null
            mem = null
            capW = 0; capH = 0
        }
    }

    // added to on the app's thread, read on the windows' thread too (stepping back in front)
    private val slots = java.util.concurrent.CopyOnWriteArrayList<Slot>()

    private fun newSlot(): Slot? = onThread { c -> window(c)?.let { Slot(it) } }?.also { slots += it }

    /** A new floof window: see-through, never managed by the desktop, taking no clicks until painted. */
    private fun window(c: XConn): NativeLong? {
        val x = X.lib
        val a = Memory(X.ATTR_SIZE).also { it.clear() }
        // blended: clear where nothing is painted; not blended: nothing at all (rather than black) until painted
        a.setLong(X.ATTR_BACK_PIXEL, 0)
        a.setLong(X.ATTR_BACK_PIXMAP, 0)
        a.setLong(X.ATTR_BORDER_PIXEL, 0)
        a.setInt(X.ATTR_OVERRIDE, 1)
        a.setLong(X.ATTR_EVENT_MASK, X.ButtonPressMask or X.ButtonReleaseMask or X.PointerMotionMask)
        a.setLong(X.ATTR_COLORMAP, colormap.toLong())
        val back = if (composited) X.CWBackPixel else X.CWBackPixmap
        val mask = back or X.CWBorderPixel or X.CWOverrideRedirect or X.CWEventMask or X.CWColormap
        val w = x.XCreateWindow(c.d, c.root, -100, -100, STEP, STEP, 0, depth, X.InputOutput, visual, NativeLong(mask), a)
        if (w.toLong() == 0L) return null
        ours += w.toLong()
        x.XStoreName(c.d, w, "Floofs")
        // "a picture being dragged": what desktops leave without a shadow or a fade
        val type = Memory(8).also { it.setLong(0, c.atom("_NET_WM_WINDOW_TYPE_DND").toLong()) }
        x.XChangeProperty(c.d, w, c.atom("_NET_WM_WINDOW_TYPE"), NativeLong(X.XA_ATOM), 32, X.PropModeReplace, type, 1)
        val cls = "floofs\u0000Floofs\u0000".toByteArray()
        val cm = Memory(cls.size.toLong()).also { it.write(0, cls, 0, cls.size) }
        x.XChangeProperty(c.d, w, c.atom("WM_CLASS"), NativeLong(X.XA_STRING), 8, X.PropModeReplace, cm, cls.size)
        val pid = Memory(8).also { it.setLong(0, ProcessHandle.current().pid()) }
        x.XChangeProperty(c.d, w, c.atom("_NET_WM_PID"), NativeLong(X.XA_CARDINAL), 32, X.PropModeReplace, pid, 1)
        // a drawing context is tied to the screen and depth, not the window: it outlives the first one
        if (gc == null) gc = x.XCreateGC(c.d, w, NativeLong(0), null)
        // nothing takes clicks until a floof is painted there (and, not blended, nothing shows)
        if (shapes) X.ext!!.XShapeCombineRectangles(c.d, w, X.ShapeInput, 0, 0, null, 0, X.ShapeSet, X.Unsorted)
        if (shapes && !composited) X.ext!!.XShapeCombineRectangles(c.d, w, X.ShapeBounding, 0, 0, null, 0, X.ShapeSet, X.Unsorted)
        return w
    }

    // ---------------------------------------------------------------- painting

    private var drawNanos = 0L
    private var drawFrames = 0
    private var paintNanos = 0L
    private var shapeNanos = 0L
    private var showNanos = 0L
    private var saidOut = false
    private var hiddenAll = false

    /** How often a group of still floofs is painted (nanoseconds between pictures); a group all asleep, fewer. */
    internal const val CALM_NS = 100_000_000L
    internal const val SLEEP_NS = 200_000_000L
    /**
     * Floofs walking, climbing, floating, or playing where they sit: half the pictures a second of something quick
     * (a jump, a fall, a throw, one held), which gets them all.
     */
    internal const val PACE_NS = 24_000_000L
    private val QUICK = setOf(app.thematic.engine.Mode.JUMP, app.thematic.engine.Mode.FALL, app.thematic.engine.Mode.DRAG,
        app.thematic.engine.Mode.MANTLE, app.thematic.engine.Mode.ENTER)
    /** How far (pixels) a floof that stays in place may shift inside its window before it's painted again early. */
    internal const val DRIFT = 4

    private fun still(p: app.thematic.engine.Pet) = p.mode == app.thematic.engine.Mode.HIDDEN ||
        (p.mode == app.thematic.engine.Mode.PERCH && (p.act == app.thematic.engine.Act.IDLE || p.act == app.thematic.engine.Act.SLEEP) && p.vis >= 1f)

    /** Everyone in the group sits still (a "z" or a heart drifting up from them is slow enough to come along). */
    internal fun calm(engine: Engine, g: WinStage.Group): Boolean {
        var any = false
        for (part in g.parts) if (part.pet >= 0) { any = true; if (engine.pets.getOrNull(part.pet)?.let(::still) != true) return false }
        return any
    }

    /** Nobody in the group does anything quick, or fades in or out. */
    internal fun steady(engine: Engine, g: WinStage.Group): Boolean {
        for (part in g.parts) if (part.pet >= 0) {
            val p = engine.pets.getOrNull(part.pet) ?: return false
            if (p.mode in QUICK || p.mode != app.thematic.engine.Mode.HIDDEN && p.vis < 1f) return false
        }
        return true
    }

    /** Everyone in the group stays where they are (whatever they're doing there). */
    internal fun inPlace(engine: Engine, g: WinStage.Group): Boolean {
        var any = false
        for (part in g.parts) if (part.pet >= 0) {
            any = true
            val p = engine.pets.getOrNull(part.pet) ?: return false
            if (!(p.mode == app.thematic.engine.Mode.HIDDEN || (p.mode == app.thematic.engine.Mode.PERCH && p.vis >= 1f))) return false
        }
        return any
    }

    /** Everyone in the group is asleep. */
    internal fun asleep(engine: Engine, g: WinStage.Group): Boolean =
        g.parts.filter { it.pet >= 0 }.let { ps -> ps.isNotEmpty() && ps.all { engine.pets.getOrNull(it.pet)?.act == app.thematic.engine.Act.SLEEP } }

    /** Someone in the group hangs from the bar along the top. */
    internal fun hangs(engine: Engine, g: WinStage.Group): Boolean =
        g.parts.any { it.pet >= 0 && engine.pets.getOrNull(it.pet)?.surface == app.thematic.engine.Surf.CEIL }

    /** One window's update for the windows' thread: where, how big, its pixels, and which of them take clicks. */
    private class Op(val slot: Slot, val x: Int, val y: Int, val w: Int, val h: Int, val input: Memory?, val inputN: Int, val bound: Memory?, val boundN: Int,
                     /** Painted for a screen that blends windows (or not): the compositor may have changed since. */
                     val blended: Boolean)

    /**
     * Paints the floofs. [originX], [originY]: where the floofs' world starts, in screen pixels. Runs on the app's
     * thread, right after the floofs moved; the windows' thread then shows it, and this waits for that (the pixels
     * are reused for the next frame).
     */
    fun render(engine: Engine, w: Float, h: Float, originX: Int, originY: Int) {
        if (!started) return
        if (covered || LinuxDesk.locked) { hideAll(); return }
        hiddenAll = false
        val t0 = System.nanoTime()
        val parts = WinStage.parts(engine, w, h)
        val groups = WinStage.group(parts)
        val used = HashSet<Slot>()
        val plan = ArrayList<Pair<WinStage.Group, Slot>>()
        val keyOf = { g: WinStage.Group -> g.parts.filter { it.pet >= 0 }.minOfOrNull { it.pet } ?: (1000 + g.parts.first().order) }
        val waiting = ArrayList<WinStage.Group>()
        for (g in groups) {
            val k = keyOf(g)
            val sl = slots.firstOrNull { it.key == k && it !in used }
            if (sl != null) { used += sl; plan += g to sl } else waiting += g
        }
        for (g in waiting) {
            val sl = slots.firstOrNull { it !in used } ?: (if (slots.size < MAX_WINDOWS) newSlot() else null) ?: continue
            used += sl; sl.key = keyOf(g); plan += g to sl
        }
        val ops = ArrayList<Op>(plan.size)
        val t1 = System.nanoTime()
        val now = System.nanoTime()
        val fresh = repaintAll
        if (fresh) repaintAll = false
        val popups = shellPopups
        val fr = front
        val cut = barCut
        for ((g, sl) in plan) {
            val f = frameOf(g, w, h)
            // hanging from the bar up top: nothing of them over the bar itself (antlers and hats would hide the
            // clock): they hang from behind its lower edge
            val hanger = hangs(engine, g)
            if (hanger && cut > 0) f[1] = maxOf(f[1], cut - originY).coerceAtMost(f[3])
            val l = originX + f[0]; val t = originY + f[1]; val r = originX + f[2]; val b = originY + f[3]
            if (b - t < 2) { used -= sl; continue }
            // under one of the desktop's own menus, tooltips or banners (drawn by the desktop, under every window):
            // the part of the floof under it isn't drawn (or clicked) while it's open, so it shows over the floof
            // as over any window; a floof wholly under one (the overview, say) isn't drawn at all
            val over = if (popups.isEmpty()) emptyList() else popups.filter { p -> p[0] < r && l < p[2] && p[1] < b && t < p[3] }
            if (over.any { p -> p[0] <= l && p[1] <= t && p[2] >= r && p[3] >= b }) { used -= sl; continue }
            val overKey = over.fold(over.size) { k, p -> k * 31 + p.contentHashCode() }
            // hanging from the bar over the title bar of the window in front: behind that window (or, where it
            // isn't an X window, left out), so its buttons stay clear
            var behind = 0L
            if (fr != null && fr.l < r && l < fr.r && fr.t < b && t < fr.b && hanger) {
                // (where the screen is blended, the compositor may go on showing it on top until the window is
                // touched, Xfce's does: left out there too)
                if (fr.frame == 0L || composited) { used -= sl; continue }
                behind = fr.frame
            }
            sl.wantBehind = behind
            // a group of floofs sitting still (sleeping, or just breathing) doesn't need all 60 pictures a second
            // while a friend elsewhere runs about: a few are plenty (sleepers fewer), and cost a fraction
            // (and one walking or playing where it sits, half of them: its window a moment behind is fine)
            val gap = when {
                !steady(engine, g) -> 0L
                !inPlace(engine, g) || !calm(engine, g) -> PACE_NS
                asleep(engine, g) -> SLEEP_NS
                else -> CALM_NS
            }
            // (breathing moves a sleeper's outline by a pixel or two: still where it was, as long as it fits)
            if (!fresh && sl.shown && now - sl.paintedAt < gap && behind == sl.behind && overKey == sl.overKey && (gap == PACE_NS ||
                abs(l - sl.x) <= DRIFT && abs(t - sl.y) <= DRIFT &&
                originX + g.l - 1f >= sl.x && maxOf(originY + g.t - 1f, t.toFloat()) >= sl.y && originX + g.r + 1f <= sl.x + sl.w && originY + g.b + 1f <= sl.y + sl.h)) continue
            paint(g, sl, f, originX, originY, over)?.let { ops += it; sl.paintedAt = now; sl.overKey = overKey }
        }
        for (p in parts) p.pic.close()
        val drop = slots.filter { it !in used && it.shown }
        val t2 = System.nanoTime()
        if (ops.isNotEmpty() || drop.isNotEmpty() || settleAt in 1..System.currentTimeMillis()) onThread { c -> show(c, ops, drop) }
        paintNanos += t2 - t1; showNanos += System.nanoTime() - t2
        if (!saidOut && ops.isNotEmpty()) { saidOut = true; Log.w("floofs out in ${ops.size} windows") }
        drawNanos += System.nanoTime() - t0; drawFrames++
    }

    /**
     * Room, in pixels, the floofs' windows may take beyond their world on the left and the right: a side dock's
     * width, so a floof at the dock's edge isn't cut along it (it overlaps the dock a little instead).
     */
    @Volatile var spill: IntArray = intArrayOf(0, 0)

    /** The lower edge of the bar along the top (screen pixels), or 0 without one: hangers aren't drawn above it. */
    @Volatile var barCut = 0

    private fun frameOf(g: WinStage.Group, w: Float, h: Float): IntArray {
        val s = spill
        return intArrayOf(
            // a little room all round: a sleeper's breath fits without moving its window
            kotlin.math.floor(g.l - 4f).toInt().coerceAtLeast(-s[0]), kotlin.math.floor(g.t - 4f).toInt().coerceAtLeast(0),
            kotlin.math.ceil(g.r + 4f).toInt().coerceAtMost(w.toInt() + s[1]), kotlin.math.ceil(g.b + 4f).toInt().coerceAtMost(h.toInt()),
        )
    }

    private fun paint(g: WinStage.Group, sl: Slot, f: IntArray, originX: Int, originY: Int, over: List<IntArray> = emptyList()): Op? {
        // the window's size in steps: a floof that breathes or walks keeps the same window
        val w = ((f[2] - f[0] + STEP - 1) / STEP) * STEP
        val h = ((f[3] - f[1] + STEP - 1) / STEP) * STEP
        if (w <= 0 || h <= 0) return null
        if (!sl.fit(w, h)) return null
        val frame = intArrayOf(f[0], f[1], f[0] + w, f[1] + h)
        val surf = sl.surface!!
        WinStage.drawGroup(surf.canvas, g, frame)
        // the parts under the desktop's own popups: see-through (and so not clicked either)
        if (over.isNotEmpty()) {
            val c = surf.canvas
            val wx = originX + frame[0]; val wy = originY + frame[1]
            for (p in over) {
                c.save()
                c.clipRect(Rect.makeLTRB((p[0] - wx).toFloat(), (p[1] - wy).toFloat(), (p[2] - wx).toFloat(), (p[3] - wy).toFloat()))
                c.clear(0)
                c.restore()
            }
        }
        surf.flushAndSubmit()
        val mem = sl.mem!!
        val ts = System.nanoTime()
        // which pixels take clicks: the floofs themselves (a bubble or a sparkle lets clicks through)
        var input: Memory? = null; var inN = 0
        val pets = g.parts.filter { it.order == 0 }
        if (pets.isNotEmpty()) {
            val runs = Runs(w, h)
            for (p in pets) runs.scan(mem, sl.capW, w, h, (p.l - frame[0]).toInt() - 1, (p.t - frame[1]).toInt() - 1, (p.r - frame[0]).toInt() + 2, (p.b - frame[1]).toInt() + 2, 24)
            input = runs.rects(); inN = runs.n
        }
        // nothing blending the screen: the window itself is cut to the floofs' shape (and their edges made solid)
        var bound: Memory? = null; var bN = 0
        val blended = composited
        if (!blended) {
            val runs = Runs(w, h)
            runs.scan(mem, sl.capW, w, h, 0, 0, w, h, 110)
            solid(mem, sl.capW, w, h)
            bound = runs.rects(); bN = runs.n
        }
        shapeNanos += System.nanoTime() - ts
        return Op(sl, originX + frame[0], originY + frame[1], w, h, input, inN, bound, bN, blended)
    }

    /** Shows the painted windows and hides the ones nobody needs (on the windows' thread). */
    private fun show(c: XConn, ops: List<Op>, drop: List<Slot>) {
        val x = X.lib
        follow(c)
        for (o in ops) {
            val sl = o.slot
            val img = sl.image ?: continue
            // painted before the compositor came or went: not blended now, such pixels would show as a box (the next
            // frame paints them anew); blended now, any outline from before goes (it would cut the floof for good)
            if (!composited && o.blended) { repaintAll = true; continue }
            if (composited && sl.boundKey != 0 && shapes) { X.ext!!.XShapeCombineMask(c.d, sl.xid, X.ShapeBounding, 0, 0, NativeLong(0), X.ShapeSet); sl.boundKey = 0 }
            // the outline first (not blended: so the window never shows as a box), then where it goes, then the
            // window itself, then its pixels (an unmapped window keeps none)
            if (shapes && o.bound != null && !composited) {
                val bk = key(o.bound, o.boundN)
                if (bk != sl.boundKey) { sl.boundKey = bk; X.ext!!.XShapeCombineRectangles(c.d, sl.xid, X.ShapeBounding, 0, 0, o.bound, o.boundN, X.ShapeSet, X.YXBanded) }
            }
            if (o.x != sl.x || o.y != sl.y || o.w != sl.w || o.h != sl.h) {
                if (o.w != sl.w || o.h != sl.h) x.XMoveResizeWindow(c.d, sl.xid, o.x, o.y, o.w, o.h) else x.XMoveWindow(c.d, sl.xid, o.x, o.y)
                sl.x = o.x; sl.y = o.y; sl.w = o.w; sl.h = o.h
            }
            var restack = !sl.shown || sl.behind != sl.wantBehind
            sl.behind = sl.wantBehind
            // walked (or was dropped) into a menu that's open, or behind a dock, or out again: under it, or back up
            if (!restack && (sl.under != 0L || openOnes() || docks.isNotEmpty())) restack = target(c, sl, null) != sl.under
            if (!sl.shown) { x.XMapWindow(c.d, sl.xid); sl.shown = true }
            if (restack) place(c, sl)
            x.XPutImage(c.d, sl.xid, gc!!, img, 0, 0, 0, 0, o.w, o.h)
            if (shapes) {
                val ik = key(o.input, o.inputN)
                if (ik != sl.inputKey) { sl.inputKey = ik; X.ext!!.XShapeCombineRectangles(c.d, sl.xid, X.ShapeInput, 0, 0, o.input, o.inputN, X.ShapeSet, X.YXBanded) }
            }
        }
        for (sl in drop) {
            // the window the button went down on keeps the pointer until it's let go: emptied, not closed
            if (down && sl.xid.toLong() == grip) {
                if (shapes) {
                    X.ext!!.XShapeCombineRectangles(c.d, sl.xid, X.ShapeInput, 0, 0, null, 0, X.ShapeSet, X.Unsorted)
                    if (!composited) X.ext!!.XShapeCombineRectangles(c.d, sl.xid, X.ShapeBounding, 0, 0, null, 0, X.ShapeSet, X.Unsorted)
                }
                if (composited) x.XClearArea(c.d, sl.xid, 0, 0, 0, 0, 0)
                sl.inputKey = 0; sl.boundKey = 0
                continue
            }
            x.XUnmapWindow(c.d, sl.xid); sl.shown = false; sl.key = -1; sl.inputKey = 0; sl.boundKey = 0
        }
        x.XFlush(c.d)
    }

    private fun hideAll() {
        if (hiddenAll) return
        hiddenAll = true
        val shown = slots.filter { it.shown }
        if (shown.isNotEmpty()) onThread { c -> show(c, emptyList(), shown) }
    }

    private fun key(m: Memory?, n: Int): Int {
        if (m == null || n == 0) return 1
        var k = n
        for (i in 0 until n * 2) k = k * 31 + m.getInt(i * 4L)
        return k or 2
    }

    /** Turns see-through edges solid, for a screen that can't blend them (they'd show dark). */
    private fun solid(m: Memory, stride: Int, w: Int, h: Int) {
        val row = IntArray(w)
        for (y in 0 until h) {
            m.read(y.toLong() * stride * 4, row, 0, w)
            var any = false
            for (i in 0 until w) {
                val p = row[i]
                val a = p ushr 24
                if (a == 0 || a == 255) continue
                any = true
                val r = ((p shr 16) and 0xff) * 255 / a; val g = ((p shr 8) and 0xff) * 255 / a; val b = (p and 0xff) * 255 / a
                row[i] = (0xff shl 24) or (minOf(r, 255) shl 16) or (minOf(g, 255) shl 8) or minOf(b, 255)
            }
            if (any) m.write(y.toLong() * stride * 4, row, 0, w)
        }
    }

    /**
     * Runs of painted pixels, row by row, joined into rectangles the way X wants them (rows top to bottom, each row's
     * rectangles left to right, rows with the same runs merged).
     */
    private class Runs(val w: Int, h: Int) {
        private val rows = arrayOfNulls<java.util.BitSet>(h)
        private var maxY = 0
        var n = 0
            private set

        fun scan(m: Memory, stride: Int, ww: Int, hh: Int, l0: Int, t0: Int, r0: Int, b0: Int, minAlpha: Int) {
            val l = l0.coerceIn(0, ww); val r = r0.coerceIn(0, ww); val t = t0.coerceIn(0, hh); val b = b0.coerceIn(0, hh)
            if (r <= l || b <= t) return
            val row = IntArray(r - l)
            for (y in t until minOf(b, rows.size)) {
                m.read((y.toLong() * stride + l) * 4, row, 0, r - l)
                var bits: java.util.BitSet? = rows[y]
                for (i in row.indices) if ((row[i] ushr 24) >= minAlpha) {
                    if (bits == null) { bits = java.util.BitSet(w); rows[y] = bits }
                    bits.set(l + i)
                }
                if (bits != null) maxY = maxOf(maxY, y + 1)
            }
        }

        fun rects(): Memory? {
            // XRectangle: x, y (short), width, height (unsigned short)
            val out = ArrayList<IntArray>()
            var y = 0
            while (y < maxY) {
                val bits = rows[y]
                if (bits == null || bits.isEmpty) { y++; continue }
                var y2 = y + 1
                while (y2 < maxY && rows[y2] == bits) y2++
                var i = bits.nextSetBit(0)
                while (i >= 0) {
                    val e = bits.nextClearBit(i)
                    out += intArrayOf(i, y, e - i, y2 - y)
                    i = bits.nextSetBit(e)
                }
                y = y2
            }
            n = out.size
            if (n == 0) return null
            val m = Memory(n * 8L)
            for ((k, r) in out.withIndex()) {
                m.setShort(k * 8L, r[0].toShort()); m.setShort(k * 8L + 2, r[1].toShort())
                m.setShort(k * 8L + 4, r[2].toShort()); m.setShort(k * 8L + 6, r[3].toShort())
            }
            return m
        }
    }

    /** How many floof windows are showing (for the report). */
    fun describe(): String = slots.filter { it.shown }.let { sh -> "${sh.size} of ${slots.size} windows, blended $composited, shapes $shapes, depth $depth" }

    /** For the build's launch check (FLOOFS_CHECK=1): which window X would give a click at each floof and elsewhere. */
    fun selfCheck(life: Life, originX: Int, originY: Int) {
        val shown = slots.filter { it.shown }
        Log.w("check: ${shown.size} floof windows showing (blended $composited)")
        fun hit(x: Int, y: Int): Boolean = shown.any { sl -> x >= sl.x && x < sl.x + sl.w && y >= sl.y && y < sl.y + sl.h }
        var onFloof = 0; var tried = 0
        val r = android.graphics.RectF()
        for (p in life.engine.pets) {
            if (p.mode == app.thematic.engine.Mode.HIDDEN || p.vis < 0.9f) continue
            life.engine.visualBounds(p, r)
            tried++
            if (hit(originX + r.centerX().toInt(), originY + r.centerY().toInt())) onFloof++
        }
        Log.w("check: a floof is inside its window: $onFloof of $tried")
        val n = drawFrames.coerceAtLeast(1)
        Log.w("check: drawing the floofs takes ${"%.2f".format(drawNanos / 1e6 / n)} ms a frame ($drawFrames frames so far): " +
            "painting ${"%.2f".format((paintNanos - shapeNanos) / 1e6 / n)}, click shapes ${"%.2f".format(shapeNanos / 1e6 / n)}, handing to X ${"%.2f".format(showNanos / 1e6 / n)}")
        for (p in life.engine.pets) Log.w("check: ${p.member.name}/${p.spot} ${p.mode} ${p.stance} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} ${p.homeId} act ${p.act}")
    }

    // ---------------------------------------------------------------- taps and drags

    private class Hold(val pet: Pet, val x0: Float, val y0: Float, val since: Long) {
        var dragging = false
        val trail = ArrayDeque<FloatArray>()
        fun t(at: Long) = (at - since).toFloat()
    }

    private var hold: Hold? = null
    private var lastTap = 0L

    /** The build's tour writes what happens to the log. */
    @Volatile var verbose = false

    /** True while a floof is held: the app then draws often, so the floof follows the pointer smoothly. */
    val holding get() = hold != null

    /** Turns the presses the windows heard into taps, double taps and drags, as on Windows and the Mac. */
    fun handle(life: Life, originX: Int, originY: Int) {
        while (true) {
            val p = presses.poll() ?: break
            val x = (p.x - originX).toFloat(); val y = (p.y - originY).toFloat()
            if (p.down) {
                val pet = life.petAt(x, y) ?: life.petDrawnAt(x, y)
                if (verbose) Log.w("tour: pressed at ${p.x},${p.y}: ${pet?.member?.name ?: "nobody"}")
                if (pet == null) continue
                hold = Hold(pet, x, y, p.at).also { it.trail.addLast(floatArrayOf(x, y, 0f)) }
            } else finish(life, p.at)
        }
        val h = hold ?: return
        val x = (px - originX).toFloat(); val y = (py - originY).toFloat()
        val now = System.currentTimeMillis()
        h.trail.addLast(floatArrayOf(x, y, h.t(now)))
        while (h.trail.size > 2 && h.t(now) - h.trail.first()[2] > 120f) h.trail.removeFirst()
        if (!h.dragging && hypot(x - h.x0, y - h.y0) > 10f * life.world.dp) {
            h.dragging = true; Floofs.dragging = true
            life.pickUp(h.pet, x, y)
        }
        if (h.dragging) life.dragTo(h.pet, x, y)
        // the release never came (the window went away under the pointer): let go here
        if (!down && h.t(now) - h.trail.first()[2] > 60f) finish(life, now)
    }

    private fun finish(life: Life, at: Long) {
        val h = hold ?: return
        hold = null
        if (verbose) Log.w("tour: let go of ${h.pet.member.name} (${if (h.dragging) "thrown" else "tapped"})")
        if (h.dragging) {
            val first = h.trail.first(); val last = h.trail.last()
            val dt = ((last[2] - first[2]) / 1000f).coerceAtLeast(0.016f)
            life.release(h.pet, (last[0] - first[0]) / dt, (last[1] - first[1]) / dt)
            Floofs.dragging = false
        } else {
            if (at - lastTap < 320) { life.doubleTap(h.pet); lastTap = 0L } else { life.tap(h.pet); lastTap = at }
        }
    }
}
