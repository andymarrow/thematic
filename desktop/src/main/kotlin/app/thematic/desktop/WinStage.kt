package app.thematic.desktop

import app.thematic.engine.Engine
import app.thematic.engine.Pet
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinGDI
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import com.sun.jna.win32.W32APIOptions
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Picture
import org.jetbrains.skia.PictureRecorder
import org.jetbrains.skia.RTreeFactory
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot

internal interface User32s : StdCallLibrary {
    fun SetPropW(h: WinDef.HWND, name: WString, data: Pointer?): Boolean
    fun LoadCursorW(inst: WinDef.HINSTANCE?, name: Pointer): WinDef.HCURSOR?
    fun SetCursor(c: WinDef.HCURSOR?): WinDef.HCURSOR?
    fun SetCapture(h: WinDef.HWND): WinDef.HWND?
    fun ReleaseCapture(): Boolean
    fun AllowSetForegroundWindow(pid: Int): Boolean
    fun WindowFromPoint(pt: WinDef.POINT.ByValue): WinDef.HWND?

    companion object {
        val lib: User32s by lazy { Native.load("user32", User32s::class.java, W32APIOptions.DEFAULT_OPTIONS) }
    }
}

/** What reading the screen costs, for the build's launch check. */
object WinCost {
    @Volatile private var probeNs = 0L
    @Volatile private var probes = 0
    @Volatile private var barNs = 0L
    @Volatile private var bars = 0
    fun probe(ns: Long) { probeNs += ns; probes++ }
    fun taskbar(ns: Long) { barNs += ns; bars++ }
    fun say() = "a look at the screen takes ${"%.2f".format(probeNs / 1e6 / probes.coerceAtLeast(1))} ms ($probes looks), " +
        "reading the taskbar ${"%.1f".format(barNs / 1e6 / bars.coerceAtLeast(1))} ms ($bars reads)"
}

/**
 * The floofs on Windows: each floof, or each group of floofs touching, in its own small see-through window that
 * never takes the focus, never shows in the taskbar or Alt+Tab, and stays above other windows.
 *
 * Why not one window over the whole screen, as on a Mac: on Windows that means redrawing and blending the whole
 * screen every frame through the graphics card (about 130 MB at 4K, and a blank screen on cards it can't use), and
 * Windows can mistake it for a full-screen game and drop the taskbar behind it. Small layered windows cost what the
 * floofs cost, need no graphics card, and let every click on a clear pixel through to the window below by themselves.
 *
 * Drawing: each floof, bubble and particle is recorded as a picture, which also tells exactly where it draws; things
 * that touch are grouped, and each group is painted into its window's pixels and handed to Windows in one call
 * (UpdateLayeredWindow), position and size included. All of it runs on the app's own thread, like the Mac's overlay;
 * the windows themselves live on a small thread of their own that only passes the clicks along.
 */
object WinStage {
    private const val WM_APP = 0x8000
    private const val WM_SETCURSOR = 0x0020
    private const val WM_MOUSEACTIVATE = 0x0021
    private const val WM_LBUTTONDOWN = 0x0201
    private const val WM_LBUTTONUP = 0x0202
    private const val MA_NOACTIVATE = 3
    private const val WS_POPUP = 0x80000000.toInt()
    private const val WS_EX_TOPMOST = 0x00000008
    private const val WS_EX_TRANSPARENT = 0x00000020
    private const val WS_EX_TOOLWINDOW = 0x00000080
    private const val WS_EX_LAYERED = 0x00080000
    private const val WS_EX_NOACTIVATE = 0x08000000
    private const val GWL_EXSTYLE = -20
    private const val SWP_NOSIZE = 0x0001
    private const val SWP_NOMOVE = 0x0002
    private const val SWP_NOACTIVATE = 0x0010
    private const val SWP_NOOWNERZORDER = 0x0200
    private const val SW_HIDE = 0
    private const val SW_SHOWNOACTIVATE = 4
    private const val MAX_WINDOWS = 16
    private const val CLASS = "FloofsFloof"
    /** Groups closer than this share a window: each window adds 2 pixels of room on every side, plus rounding. */
    private const val GAP = 8f

    private val TOPMOST = WinDef.HWND(Pointer.createConstant(-1))

    // ---------------------------------------------------------------- the windows' own thread

    private var tid = 0
    private val tasks = ConcurrentLinkedQueue<Runnable>()
    @Volatile private var started = false
    private var arrow: WinDef.HCURSOR? = null

    /** What the windows heard: a press or a release of the main button, in screen pixels. */
    class Press(val down: Boolean, val x: Int, val y: Int, val at: Long)
    val presses = ConcurrentLinkedQueue<Press>()
    /** Called (on the windows' thread) when something was pressed, so the app can look sooner than it planned to. */
    @Volatile var onPress: (() -> Unit)? = null

    private val proc = object : WinUser.WindowProc {
        override fun callback(h: WinDef.HWND, msg: Int, wp: WinDef.WPARAM, lp: WinDef.LPARAM): WinDef.LRESULT = when (msg) {
            WM_MOUSEACTIVATE -> WinDef.LRESULT(MA_NOACTIVATE.toLong())
            WM_SETCURSOR -> { User32s.lib.SetCursor(arrow); WinDef.LRESULT(1) }
            WM_LBUTTONDOWN -> {
                User32s.lib.SetCapture(h)
                presses += press(true); onPress?.invoke(); WinDef.LRESULT(0)
            }
            WM_LBUTTONUP -> {
                User32s.lib.ReleaseCapture()
                presses += press(false); onPress?.invoke(); WinDef.LRESULT(0)
            }
            else -> User32.INSTANCE.DefWindowProc(h, msg, wp, lp)
        }
    }

    private fun press(down: Boolean): Press {
        val pt = WinDef.POINT()
        User32.INSTANCE.GetCursorPos(pt)
        return Press(down, pt.x, pt.y, System.currentTimeMillis())
    }

    fun start() {
        if (started || !realWindows) return
        started = true
        val ready = CompletableFuture<Boolean>()
        thread(name = "floofs-windows", isDaemon = true) {
            runCatching {
                tid = Kernel32.INSTANCE.GetCurrentThreadId()
                arrow = User32s.lib.LoadCursorW(null, Pointer.createConstant(32512)) // IDC_ARROW
                val wc = WinUser.WNDCLASSEX()
                wc.hInstance = Kernel32.INSTANCE.GetModuleHandle(null)
                wc.lpfnWndProc = proc
                wc.lpszClassName = CLASS
                wc.hCursor = arrow
                User32.INSTANCE.RegisterClassEx(wc)
                ready.complete(true)
                val msg = WinUser.MSG()
                while (User32.INSTANCE.GetMessage(msg, null, 0, 0) > 0) {
                    if (msg.hWnd == null && msg.message == WM_APP) {
                        while (true) { val t = tasks.poll() ?: break; runCatching { t.run() }.onFailure { Log.w("windows task: $it") } }
                    } else {
                        User32.INSTANCE.TranslateMessage(msg)
                        User32.INSTANCE.DispatchMessage(msg)
                    }
                }
            }.onFailure { Log.w("windows thread: ${it.stackTraceToString().take(1500)}"); ready.complete(false) }
        }
        val ok = runCatching { ready.get(5, TimeUnit.SECONDS) }.getOrDefault(false)
        Log.w("floof windows ${if (ok) "ready" else "not ready"}")
    }

    /** Runs [f] on the windows' thread (windows are made there, so their clicks arrive there) and waits for it. */
    private fun <T> onThread(f: () -> T): T? {
        val r = CompletableFuture<T>()
        tasks += Runnable { r.complete(runCatching(f).getOrNull()) }
        User32.INSTANCE.PostThreadMessage(tid, WM_APP, WinDef.WPARAM(0), WinDef.LPARAM(0))
        return runCatching { r.get(2, TimeUnit.SECONDS) }.getOrNull()
    }

    // ---------------------------------------------------------------- one window and its pixels

    private class Slot(val hwnd: WinDef.HWND) {
        var dc: WinDef.HDC? = null
        var bmp: WinDef.HBITMAP? = null
        var surface: Surface? = null
        var capW = 0; var capH = 0
        var shown = false
        var clickable = true
        var key = -1

        /** Pixels for at least [w] x [h], kept and reused; grown in steps so a walking floof doesn't reallocate. */
        fun fit(w: Int, h: Int): Boolean {
            if (w <= capW && h <= capH && surface != null) return true
            free()
            val cw = ((w + 63) / 64) * 64; val ch = ((h + 63) / 64) * 64
            val bi = WinGDI.BITMAPINFO()
            bi.bmiHeader.biWidth = cw
            bi.bmiHeader.biHeight = -ch // top-down rows, like Skia
            bi.bmiHeader.biPlanes = 1
            bi.bmiHeader.biBitCount = 32
            bi.bmiHeader.biCompression = WinGDI.BI_RGB
            val bits = PointerByReference()
            val memDc = GDI32.INSTANCE.CreateCompatibleDC(null) ?: return false
            val b = GDI32.INSTANCE.CreateDIBSection(memDc, bi, WinGDI.DIB_RGB_COLORS, bits, null, 0)
            if (b == null || bits.value == null) { GDI32.INSTANCE.DeleteDC(memDc); return false }
            GDI32.INSTANCE.SelectObject(memDc, b)
            dc = memDc; bmp = b; capW = cw; capH = ch
            // Skia's native 32-bit order on Windows is BGRA, premultiplied: exactly what a layered window takes
            surface = Surface.makeRasterDirect(ImageInfo.makeN32Premul(cw, ch), Pointer.nativeValue(bits.value), cw * 4)
            return true
        }

        fun free() {
            surface?.close(); surface = null
            bmp?.let { GDI32.INSTANCE.DeleteObject(it) }; bmp = null
            dc?.let { GDI32.INSTANCE.DeleteDC(it) }; dc = null
            capW = 0; capH = 0
        }
    }

    private val slots = ArrayList<Slot>()

    private fun newSlot(): Slot? = onThread {
        val ex = WS_EX_LAYERED or WS_EX_TOOLWINDOW or WS_EX_NOACTIVATE or WS_EX_TOPMOST
        val h = User32.INSTANCE.CreateWindowEx(ex, CLASS, "Floofs", WS_POPUP, 0, 0, 1, 1, null, null, Kernel32.INSTANCE.GetModuleHandle(null), null)
            ?: return@onThread null
        // "I'm not a full-screen app": the taskbar never steps aside for a floof
        User32s.lib.SetPropW(h, WString("NonRudeHWND"), Pointer.createConstant(1))
        Slot(h)
    }?.also { slots += it }

    // ---------------------------------------------------------------- what to draw, where

    /** One thing on screen: its picture, where it draws, and its place in the drawing order. */
    internal class Part(val pic: Picture, val l: Float, val t: Float, val r: Float, val b: Float, val order: Int, val pet: Int)

    internal class Group(var l: Float, var t: Float, var r: Float, var b: Float, val parts: ArrayList<Part> = ArrayList()) {
        fun touches(o: Group, gap: Float) = l < o.r + gap && o.l < r + gap && t < o.b + gap && o.t < b + gap
        fun take(o: Group) { l = minOf(l, o.l); t = minOf(t, o.t); r = maxOf(r, o.r); b = maxOf(b, o.b); parts += o.parts }
        val area get() = (r - l) * (b - t)
    }

    private var screenW = 0f
    private var screenH = 0f

    private inline fun record(order: Int, pet: Int, out: ArrayList<Part>, draw: (android.graphics.Canvas) -> Unit) {
        val rec = PictureRecorder()
        val c = rec.beginRecording(Rect.makeLTRB(0f, 0f, screenW, screenH), RTreeFactory())
        draw(android.graphics.Canvas(c, screenW.toInt(), screenH.toInt()))
        val pic = rec.finishRecordingAsPicture()
        rec.close()
        val cr = pic.cullRect
        if (cr.right - cr.left < 0.5f || cr.bottom - cr.top < 0.5f) { pic.close(); return }
        out += Part(pic, cr.left, cr.top, cr.right, cr.bottom, order, pet)
    }

    /**
     * Groups whatever overlaps (or nearly), so no two windows overlap and each pixel has one owner; with more groups
     * than windows, the closest groups are joined.
     */
    internal fun group(parts: List<Part>): List<Group> {
        val gs = ArrayList<Group>(parts.size)
        for (p in parts) gs += Group(p.l, p.t, p.r, p.b).also { it.parts += p }
        var merged = true
        while (merged) {
            merged = false
            loop@ for (i in gs.indices) for (j in i + 1 until gs.size) {
                if (gs[i].touches(gs[j], GAP)) { gs[i].take(gs[j]); gs.removeAt(j); merged = true; break@loop }
            }
        }
        while (gs.size > MAX_WINDOWS) {
            var bi = 0; var bj = 1; var best = Float.MAX_VALUE
            for (i in gs.indices) for (j in i + 1 until gs.size) {
                val a = gs[i]; val b = gs[j]
                val joined = (maxOf(a.r, b.r) - minOf(a.l, b.l)) * (maxOf(a.b, b.b) - minOf(a.t, b.t)) - a.area - b.area
                if (joined < best) { best = joined; bi = i; bj = j }
            }
            gs[bi].take(gs[bj]); gs.removeAt(bj)
            // a join can make it touch a third: settle again
            var again = true
            while (again) { again = false; loop@ for (i in gs.indices) for (j in i + 1 until gs.size) if (gs[i].touches(gs[j], GAP)) { gs[i].take(gs[j]); gs.removeAt(j); again = true; break@loop } }
        }
        return gs
    }

    /** Everything the engine would draw this frame, one picture each, in its drawing order. */
    internal fun parts(engine: Engine, w: Float, h: Float): List<Part> {
        screenW = w; screenH = h
        val parts = ArrayList<Part>()
        val pets = engine.pets
        for (i in pets.indices) {
            val p = pets[i]
            val shift = onTheEdge(engine, p)
            record(0, i, parts) { c ->
                if (shift != 0f) { c.save(); c.translate(0f, shift) }
                engine.drawPet(c, p)
                if (shift != 0f) c.restore()
            }
        }
        record(1, -1, parts) { engine.drawMeet(it) }
        for (i in pets.indices) { val p = pets[i]; record(2, -1, parts) { engine.drawBubbleOf(it, p) } }
        for (i in 0 until engine.fx.count) record(3, -1, parts) { engine.fx.drawOne(it, i) }
        return parts
    }

    /**
     * On the taskbar, a floof's lowest drawn edge should meet the taskbar's top edge exactly: the taskbar is solid, so
     * a few points too low reads as sinking into it, too high as floating. How far a drawing reaches below the feet
     * depends on its style (measured: sticker about 4 points with its white border, line art and soft about 1.3,
     * pixel 0); the floor line suits sticker, the others come down to it.
     */
    internal fun onTheEdge(engine: Engine, p: Pet): Float {
        val w = engine.world
        if (!w.trayBelow || (p.mode != app.thematic.engine.Mode.PERCH && p.mode != app.thematic.engine.Mode.WALK)) return 0f
        if (p.surface != app.thematic.engine.Surf.FLOOR && p.surface != app.thematic.engine.Surf.ICON) return 0f
        return w.dp * when (p.member.look.style) {
            app.thematic.character.ArtStyle.STICKER -> 0f
            app.thematic.character.ArtStyle.LINE, app.thematic.character.ArtStyle.SOFT -> 2.5f
            else -> 4f
        }
    }

    /** The window's rectangle for a group, in the floofs' pixels: the group plus a little room, kept on screen. */
    internal fun frameOf(g: Group, w: Float, h: Float): IntArray {
        val l = floor(g.l - 2f).toInt().coerceAtLeast(0)
        val t = floor(g.t - 2f).toInt().coerceAtLeast(0)
        val r = ceil(g.r + 2f).toInt().coerceAtMost(w.toInt())
        val b = ceil(g.b + 2f).toInt().coerceAtMost(h.toInt())
        return intArrayOf(l, t, r, b)
    }

    /** Paints a group into a canvas whose top-left is the group's window's top-left. */
    internal fun drawGroup(c: org.jetbrains.skia.Canvas, g: Group, f: IntArray) {
        c.save()
        c.clipRect(Rect.makeWH((f[2] - f[0]).toFloat(), (f[3] - f[1]).toFloat()))
        c.clear(0)
        c.translate(-f[0].toFloat(), -f[1].toFloat())
        for (p in g.parts.sortedWith(compareBy({ it.order }, { it.pet }))) c.drawPicture(p.pic)
        c.restore()
    }

    private var raisedAt = 0L
    private var drawNanos = 0L
    private var drawFrames = 0

    /**
     * Paints the floofs. [originX], [originY]: where the floofs' screen starts, in screen pixels (0, 0 on the main
     * display). Runs on the app's thread, right after the floofs moved.
     */
    fun render(engine: Engine, w: Float, h: Float, originX: Int, originY: Int) {
        if (!started || tid == 0) return
        val t0 = System.nanoTime()
        screenW = w; screenH = h
        val parts = parts(engine, w, h)
        val groups = group(parts)
        // keep each group in the window it had (by its first floof), so a moving floof doesn't hop between windows
        val used = HashSet<Slot>()
        val plan = ArrayList<Pair<Group, Slot>>()
        val keyOf = { g: Group -> g.parts.filter { it.pet >= 0 }.minOfOrNull { it.pet } ?: (1000 + g.parts.first().order) }
        val waiting = ArrayList<Group>()
        for (g in groups) {
            val k = keyOf(g)
            val s = slots.firstOrNull { it.key == k && it !in used }
            if (s != null) { used += s; plan += g to s } else waiting += g
        }
        for (g in waiting) {
            val s = slots.firstOrNull { it !in used } ?: newSlot() ?: continue
            used += s; s.key = keyOf(g); plan += g to s
        }

        for ((g, s) in plan) paint(g, s, originX, originY)
        if (!saidOut && plan.isNotEmpty()) { saidOut = true; Log.w("floofs out in ${plan.size} windows") }
        // only then hide the windows nobody needs, so for one frame two may show the same floof, never none
        for (s in slots) if (s !in used && s.shown) { User32.INSTANCE.ShowWindow(s.hwnd, SW_HIDE); s.shown = false; s.key = -1 }
        for (p in parts) p.pic.close()
        drawNanos += System.nanoTime() - t0; drawFrames++

        // the taskbar comes to the front of the "always on top" windows when it's clicked: step back in front of it
        val now = System.currentTimeMillis()
        if (now - raisedAt > 750) {
            raisedAt = now
            for (s in slots) if (s.shown) User32.INSTANCE.SetWindowPos(s.hwnd, TOPMOST, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOACTIVATE or SWP_NOOWNERZORDER)
        }
    }

    private fun paint(g: Group, s: Slot, originX: Int, originY: Int) {
        val f = frameOf(g, screenW, screenH)
        val l = f[0]; val t = f[1]
        val w = f[2] - l; val h = f[3] - t
        if (w <= 0 || h <= 0) return
        if (!s.fit(w, h)) return
        drawGroup(s.surface!!.canvas, g, f)

        // a group of only particles or a bubble lets clicks through: nobody to pick up there
        val clickable = g.parts.any { it.order == 0 }
        if (clickable != s.clickable) {
            val ex = User32.INSTANCE.GetWindowLong(s.hwnd, GWL_EXSTYLE)
            User32.INSTANCE.SetWindowLong(s.hwnd, GWL_EXSTYLE, if (clickable) ex and WS_EX_TRANSPARENT.inv() else ex or WS_EX_TRANSPARENT)
            s.clickable = clickable
        }
        val blend = WinUser.BLENDFUNCTION().apply {
            BlendOp = WinUser.AC_SRC_OVER.toByte(); BlendFlags = 0; SourceConstantAlpha = 255.toByte(); AlphaFormat = WinUser.AC_SRC_ALPHA.toByte()
        }
        val ok = User32.INSTANCE.UpdateLayeredWindow(
            s.hwnd, null, WinDef.POINT(originX + l, originY + t), WinUser.SIZE(w, h), s.dc,
            WinDef.POINT(0, 0), 0, blend, WinUser.ULW_ALPHA,
        )
        if (!ok) { Log.w("floof window: update failed (${Kernel32.INSTANCE.GetLastError()})"); return }
        if (!s.shown) {
            User32.INSTANCE.ShowWindow(s.hwnd, SW_SHOWNOACTIVATE)
            User32.INSTANCE.SetWindowPos(s.hwnd, TOPMOST, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOACTIVATE or SWP_NOOWNERZORDER)
            s.shown = true
        }
    }

    private var saidOut = false

    /**
     * For the build's launch check only (FLOOFS_CHECK=1): asks Windows itself where a click would land, on each
     * floof and on empty spots, and writes the answers to the log.
     */
    fun selfCheck(life: Life, originX: Int, originY: Int) {
        val ours = slots.filter { it.shown }.map { Pointer.nativeValue(it.hwnd.pointer) }.toSet()
        fun at(x: Float, y: Float): Long? = User32s.lib.WindowFromPoint(WinDef.POINT.ByValue(originX + x.toInt(), originY + y.toInt()))?.let { Pointer.nativeValue(it.pointer) }
        Log.w("check: ${ours.size} floof windows showing")
        var onFloof = 0; var tried = 0
        val r = android.graphics.RectF()
        for (p in life.engine.pets) {
            if (p.mode == app.thematic.engine.Mode.HIDDEN || p.vis < 0.9f) continue
            life.engine.visualBounds(p, r)
            tried++
            if (at(r.centerX(), r.centerY()) in ours) onFloof++
        }
        Log.w("check: a click on a floof lands on it: $onFloof of $tried")
        var through = 0; var spots = 0
        val w = life.world.width; val h = life.world.height
        for (i in 1..4) for (j in 1..3) {
            val x = w * i / 5f; val y = h * j / 4f
            if (life.petAt(x, y) != null || life.engine.pets.any { p -> life.engine.visualBounds(p, r); r.contains(x, y) }) continue
            spots++
            if (at(x, y) !in ours) through++
        }
        Log.w("check: a click elsewhere goes to the window under it: $through of $spots")
        Log.w("check: drawing the floofs takes ${"%.2f".format(drawNanos / 1e6 / drawFrames.coerceAtLeast(1))} ms a frame ($drawFrames frames so far); ${WinCost.say()}")
        for (p in life.engine.pets) Log.w("check: ${p.member.name}/${p.spot} ${p.mode} ${p.stance} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} ${p.homeId} act ${p.act}")
    }

    /** How many floof windows are showing, and how big they are (for the report). */
    fun describe(): String = slots.filter { it.shown }.let { sh -> "${sh.size} of ${slots.size} windows" }

    // ---------------------------------------------------------------- taps and drags

    private class Hold(val pet: Pet, val x0: Float, val y0: Float, val since: Long) {
        var dragging = false
        /** x, y and the time in milliseconds since the press: small numbers a Float holds exactly (the clock's
         *  milliseconds since 1970 don't: a whole throw would fall into one rounding step). */
        val trail = ArrayDeque<FloatArray>()
        fun t(at: Long) = (at - since).toFloat()
    }

    private var hold: Hold? = null
    private var lastTap = 0L

    /** The build's tour writes what happens to the log. */
    @Volatile var verbose = false

    /** True while a floof is held: the app then draws often, so the floof follows the pointer smoothly. */
    val holding get() = hold != null

    /**
     * Turns the presses the windows heard into taps, double taps and drags, as the Mac's overlay does. While a floof
     * is held, the pointer is followed from here (it can move faster than the floof's window).
     */
    fun handle(life: Life, originX: Int, originY: Int) {
        while (true) {
            val p = presses.poll() ?: break
            val x = (p.x - originX).toFloat(); val y = (p.y - originY).toFloat()
            if (p.down) {
                val pet = life.petAt(x, y)
                if (verbose) Log.w("tour: pressed at ${p.x},${p.y}: ${pet?.member?.name ?: "nobody"}")
                if (pet == null) continue
                hold = Hold(pet, x, y, p.at).also { it.trail.addLast(floatArrayOf(x, y, 0f)) }
            } else finish(life, p.at)
        }
        val h = hold ?: return
        val pt = WinDef.POINT()
        User32.INSTANCE.GetCursorPos(pt)
        val x = (pt.x - originX).toFloat(); val y = (pt.y - originY).toFloat()
        val now = System.currentTimeMillis()
        h.trail.addLast(floatArrayOf(x, y, h.t(now)))
        while (h.trail.size > 2 && h.t(now) - h.trail.first()[2] > 120f) h.trail.removeFirst()
        if (!h.dragging && hypot(x - h.x0, y - h.y0) > 10f * life.world.dp) {
            h.dragging = true; Floofs.dragging = true
            life.pickUp(h.pet, x, y)
        }
        if (h.dragging) life.dragTo(h.pet, x, y)
        // the release went to another window (the button is up and we never heard it): let go here
        val button = if (User32.INSTANCE.GetSystemMetrics(23) != 0) 0x02 else 0x01 // SM_SWAPBUTTON: the main button
        if (User32.INSTANCE.GetAsyncKeyState(button).toInt() and 0x8000 == 0 && h.t(now) - h.trail.first()[2] > 60f) finish(life, now)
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

    @Suppress("unused") private val keep = WinNT.HANDLE::class
}
