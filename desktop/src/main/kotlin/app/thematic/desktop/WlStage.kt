package app.thematic.desktop

import app.thematic.engine.Engine
import app.thematic.engine.Pet
import com.sun.jna.Memory
import com.sun.jna.Pointer
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The floofs on Hyprland (and other desktops built the same way): drawn in a layer of their own over the whole
 * screen, the way the bar and the notifications are drawn, rather than in windows. Hyprland gives windows blur,
 * shadows, a little see-through and a slide whenever they move; a layer gets none of that, so the floofs look as
 * they do everywhere else, and they are drawn at the screen's own scale, sharp at 1.25x or 1.5x.
 *
 * The layer is opened once and never moves or changes size: the floofs move inside it. Only the parts that changed
 * are painted again and handed over. Clicks reach the layer only where a floof is drawn (its "input region");
 * everywhere else they go to whatever is below, as if the layer weren't there.
 *
 * Everything said to the desktop happens on a small thread of its own ("floofs-wl"); the app's thread paints into the
 * shared pixels and hands them over.
 */
object WlStage {
    const val NAMESPACE = "floofs"
    private const val LAYER_TOP = 2
    private const val ANCHOR_ALL = 15
    private const val BTN_LEFT = 0x110
    private const val SHAPE_DEFAULT = 1

    /** The layer is open and working. */
    @Volatile var on = false
        private set

    private var d: Pointer? = null
    private var registry: Pointer? = null
    private var compositor: Pointer? = null
    private var compositorV = 1
    private var shm: Pointer? = null
    private var layerShell: Pointer? = null
    private var layerShellV = 1
    private var viewporter: Pointer? = null
    private var fracManager: Pointer? = null
    private var cursorManager: Pointer? = null
    private var seat: Pointer? = null
    private var seatV = 1
    private var pointerDev: Pointer? = null
    private var cursorDev: Pointer? = null

    private class Out(val proxy: Pointer) { var name: String? = null }
    private val outs = ArrayList<Out>()

    private var surface: Pointer? = null
    private var layer: Pointer? = null
    private var viewport: Pointer? = null
    private var frac: Pointer? = null
    /** The layer's size in points, as the desktop gave it. */
    @Volatile private var cfgW = 0
    @Volatile private var cfgH = 0
    @Volatile private var configured = false
    @Volatile private var closed = false
    /** The screen the layer is on ("eDP-1"; null: the desktop's choice). */
    @Volatile private var onScreen: String? = null
    /** The scale the desktop would like the layer drawn at (0: it didn't say). */
    @Volatile var preferred = 0.0
        private set

    private val tasks = ConcurrentLinkedQueue<Runnable>()
    private val wakeFds = IntArray(2) { -1 }

    // ---------------------------------------------------------------- start

    /** Opens the layer on the screen called [screen] (Hyprland's name for it). False where this desktop can't. */
    fun start(screen: String?): Boolean {
        if (on) return true
        if (!Wl.ready) { Log.w("wayland: no Wayland library here"); return false }
        val ready = CompletableFuture<Boolean>()
        thread(name = "floofs-wl", isDaemon = true) {
            val ok = runCatching { setUp(screen) }.onFailure { Log.w("wayland: ${it.stackTraceToString().take(1500)}") }.getOrDefault(false)
            ready.complete(ok)
            if (ok) loop()
        }
        on = runCatching { ready.get(6, TimeUnit.SECONDS) }.getOrDefault(false)
        Log.w("floofs' layer ${if (on) "ready: ${cfgW}x$cfgH points on ${onScreen ?: "the desktop's screen"}" else "not ready"}")
        return on
    }

    private class Global(val name: Int, val iface: String, val version: Int)

    private fun setUp(screen: String?): Boolean {
        val lib = Wl.lib!!
        val dp = lib.wl_display_connect(null) ?: run { Log.w("wayland: can't reach the desktop"); return false }
        d = dp
        val globals = ArrayList<Global>()
        val reg = Wl.make(dp, 1, Wl.core("wl_registry")!!, 1, null) ?: return false
        registry = reg
        Wl.listen(reg) { op, a ->
            if (op == 0) globals += Global(Wl.int(a, 0), Wl.str(a, 1).orEmpty(), Wl.int(a, 2))
        }
        lib.wl_display_roundtrip(dp)
        fun bind(g: Global, iface: Pointer, max: Int): Pointer? {
            val v = minOf(g.version, max, Wl.versionOf(iface))
            return Wl.make(reg, 0, iface, v, g.name, g.iface, v, null)
        }
        for (g in globals) when (g.iface) {
            "wl_compositor" -> { compositorV = minOf(g.version, 4); compositor = bind(g, Wl.core("wl_compositor")!!, 4) }
            "wl_shm" -> shm = bind(g, Wl.core("wl_shm")!!, 1)
            "zwlr_layer_shell_v1" -> { layerShellV = minOf(g.version, 4); layerShell = bind(g, Wl.layerShell, 4) }
            "wp_viewporter" -> viewporter = bind(g, Wl.viewporter, 1)
            "wp_fractional_scale_manager_v1" -> fracManager = bind(g, Wl.fractionalManager, 1)
            "wp_cursor_shape_manager_v1" -> cursorManager = bind(g, Wl.cursorManager, 1)
            "wl_seat" -> if (seat == null) {
                seatV = minOf(g.version, 5, Wl.versionOf(Wl.core("wl_seat")!!))
                seat = bind(g, Wl.core("wl_seat")!!, 5)
            }
            "wl_output" -> bind(g, Wl.core("wl_output")!!, 4)?.let { p ->
                val o = Out(p); outs += o
                // (its name, "eDP-1", comes as an event: version 4 and later)
                Wl.listen(p) { op, a -> if (op == 4) o.name = Wl.str(a, 0) }
            }
        }
        if (compositor == null || shm == null || layerShell == null || viewporter == null) {
            Log.w("wayland: this desktop has no layers for programs (compositor ${compositor != null}, shm ${shm != null}, " +
                "layers ${layerShell != null}, viewporter ${viewporter != null})")
            return false
        }
        seat?.let { s -> Wl.listen(s) { op, a -> if (op == 0) seatCaps(Wl.int(a, 0)) } }
        lib.wl_display_roundtrip(dp)
        // a pipe the app's thread writes a byte to, to wake this thread for its tasks
        if (Wl.c!!.pipe(wakeFds) != 0) return false
        open(screen)
        var n = 0
        while (!configured && !closed && n++ < 20) lib.wl_display_roundtrip(dp)
        return configured
    }

    /** The layer itself: on the top layer (over the windows, under anything that fills the screen), on [screen]. */
    private fun open(screen: String?) {
        val out = outs.firstOrNull { screen != null && it.name == screen }
        onScreen = if (out != null) screen else null
        configured = false; closed = false
        val s = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null)!!
        surface = s
        val l = Wl.make(layerShell!!, 0, Wl.layerSurface, layerShellV, null, s, out?.proxy, LAYER_TOP, NAMESPACE)!!
        layer = l
        Wl.listen(l) { op, a ->
            when (op) {
                0 -> {
                    cfgW = Wl.int(a, 1); cfgH = Wl.int(a, 2)
                    Wl.send(l, 6, Wl.int(a, 0))
                    configured = true
                    viewport?.let { v -> if (cfgW > 0 && cfgH > 0) Wl.send(v, 2, cfgW, cfgH) }
                }
                1 -> { closed = true; Log.w("wayland: the desktop closed the floofs' layer (its screen went away?)") }
            }
        }
        // the whole screen, over any bar's room (the floofs hang under the bar, they don't push it aside), no keys
        Wl.send(l, 1, ANCHOR_ALL)
        Wl.send(l, 2, -1)
        Wl.send(l, 4, 0)
        Wl.send(l, 0, 0, 0)
        viewport = Wl.make(viewporter!!, 1, Wl.viewport, 1, null, s)
        frac = fracManager?.let { m -> Wl.make(m, 1, Wl.fractional, 1, null, s) }?.also { f ->
            Wl.listen(f) { op, a -> if (op == 0) preferred = (Wl.int(a, 0).toLong() and 0xffffffffL) / 120.0 }
        }
        // nothing takes clicks yet
        region(emptyList())
        Wl.send(s, 6)
        Wl.lib!!.wl_display_flush(d!!)
    }

    private fun close() {
        Wl.destroy(frac, 0); frac = null
        Wl.destroy(viewport, 0); viewport = null
        Wl.destroy(layer, 7); layer = null
        Wl.destroy(surface, 0); surface = null
        for (b in bufs) freeBuf(b)
        bufs.clear()
        configured = false
    }

    private fun seatCaps(caps: Int) {
        if (caps and 1 == 0 || pointerDev != null) return
        val p = Wl.make(seat!!, 0, Wl.core("wl_pointer")!!, seatV, null) ?: return
        pointerDev = p
        cursorDev = cursorManager?.let { m -> Wl.make(m, 1, Wl.cursorDevice, 1, null, p) }
        Wl.listen(p) { op, a ->
            val k = pixelScale
            when (op) {
                0 -> {
                    inside = true
                    px = (Wl.fixed(a, 2) * k).roundToInt(); py = (Wl.fixed(a, 3) * k).roundToInt()
                    // the ordinary arrow over a floof (without this, whatever the cursor last was would stay)
                    cursorDev?.let { c -> Wl.send(c, 1, Wl.int(a, 0), SHAPE_DEFAULT) }
                }
                1 -> inside = false
                2 -> { px = (Wl.fixed(a, 1) * k).roundToInt(); py = (Wl.fixed(a, 2) * k).roundToInt() }
                3 -> if (Wl.int(a, 2) == BTN_LEFT) {
                    val pressed = Wl.int(a, 3) == 1
                    if (pressed || down) {
                        down = pressed
                        presses += Press(pressed, px, py, System.currentTimeMillis()); onPress?.invoke()
                    }
                }
            }
        }
    }

    // ---------------------------------------------------------------- the layer's own thread

    private fun loop() {
        val lib = Wl.lib!!; val c = Wl.c!!
        val dp = d!!
        val fd = lib.wl_display_get_fd(dp)
        val pfd = Memory(16)
        val buf = ByteArray(64)
        while (true) {
            while (lib.wl_display_prepare_read(dp) != 0) lib.wl_display_dispatch_pending(dp)
            lib.wl_display_flush(dp)
            pfd.setInt(0, fd); pfd.setShort(4, 1.toShort()); pfd.setShort(6, 0.toShort())
            pfd.setInt(8, wakeFds[0]); pfd.setShort(12, 1.toShort()); pfd.setShort(14, 0.toShort())
            val n = c.poll(pfd, 2, 1000)
            if (n > 0 && (pfd.getShort(6).toInt() and 1) != 0) {
                if (lib.wl_display_read_events(dp) < 0) { lost(); return }
            } else lib.wl_display_cancel_read(dp)
            if (lib.wl_display_dispatch_pending(dp) < 0) { lost(); return }
            if (n > 0 && (pfd.getShort(14).toInt() and 1) != 0) c.read(wakeFds[0], buf, buf.size.toLong())
            while (true) { val t = tasks.poll() ?: break; runCatching { t.run() }.onFailure { Log.w("wayland task: $it") } }
            lib.wl_display_flush(dp)
            if (lib.wl_display_get_error(dp) != 0) { lost(); return }
        }
    }

    private fun lost() {
        Log.w("wayland: the connection to the desktop ended (error ${d?.let { Wl.lib!!.wl_display_get_error(it) }})")
        on = false
    }

    private fun <T> onThread(f: () -> T): T? {
        if (!on) return null
        val done = CompletableFuture<T?>()
        tasks += Runnable { done.complete(runCatching(f).onFailure { Log.w("wayland: $it") }.getOrNull()) }
        knock()
        return runCatching { done.get(2, TimeUnit.SECONDS) }.getOrNull()
    }

    private fun post(f: () -> Unit) {
        tasks += Runnable(f)
        knock()
    }

    private fun knock() { if (wakeFds[1] >= 0) Wl.c!!.write(wakeFds[1], byteArrayOf(1), 1) }

    // ---------------------------------------------------------------- the pixels

    /** One picture's worth of shared pixels: the desktop reads them until it says it's done ("release"). */
    private class Buf(val proxy: Pointer, val mem: Pointer, val bytes: Long, val w: Int, val h: Int, val surf: Surface) {
        @Volatile var busy = false
        /** Where these pixels are behind the picture on screen (painted since into the other buffer). */
        val stale = ArrayList<IntArray>()
    }
    private val bufs = ArrayList<Buf>()

    private fun newBuf(w: Int, h: Int): Buf? {
        val c = Wl.c!!
        val bytes = w.toLong() * h * 4
        val fd = c.memfd_create("floofs", 1 /* MFD_CLOEXEC */)
        if (fd < 0) return null
        try {
            if (c.ftruncate(fd, bytes) != 0) return null
            val mem = c.mmap(null, bytes, 3, 1, fd, 0) ?: return null
            if (Pointer.nativeValue(mem) == -1L) return null
            val pool = Wl.make(shm!!, 0, Wl.core("wl_shm_pool")!!, 1, null, fd, bytes.toInt()) ?: return null
            val p = Wl.make(pool, 0, Wl.core("wl_buffer")!!, 1, null, 0, w, h, w * 4, 0 /* ARGB8888 */) ?: return null
            Wl.destroy(pool, 1)
            val surf = Surface.makeRasterDirect(ImageInfo.makeN32Premul(w, h), Pointer.nativeValue(mem), w * 4)
            val b = Buf(p, mem, bytes, w, h, surf)
            Wl.listen(p) { op, _ -> if (op == 0) b.busy = false }
            return b
        } finally { c.close(fd) }
    }

    private fun freeBuf(b: Buf) {
        runCatching { b.surf.close() }
        Wl.destroy(b.proxy, 0)
        Wl.c!!.munmap(b.mem, b.bytes)
    }

    /** Pixels per point the floofs are drawn at (the screen's scale). */
    @Volatile private var pixelScale = 1f

    /** What takes clicks now (points), and sets it on the layer (on its thread). */
    private fun region(rects: List<IntArray>) {
        val r = Wl.make(compositor!!, 1, Wl.core("wl_region")!!, compositorV, null) ?: return
        for (x in rects) Wl.send(r, 1, x[0], x[1], x[2] - x[0], x[3] - x[1])
        Wl.send(surface!!, 5, r)
        Wl.destroy(r, 0)
    }

    // ---------------------------------------------------------------- painting (the app's thread)

    /** A group of floofs as last painted: where (the layer's pixels), when, and what of it takes clicks (points). */
    private class G {
        var rect: IntArray? = null
        var paintedAt = 0L
        var overKey = 0
        var clicks: List<IntArray> = emptyList()
    }
    private val gs = HashMap<Int, G>()
    private var lastRegion: List<IntArray>? = null
    private var shownW = 0
    private var shownH = 0
    private var drawNanos = 0L
    private var drawFrames = 0
    private var saidOut = false

    /**
     * Paints the floofs and hands the picture over. [k]: pixels per point; [originX], [originY]: where the floofs'
     * world starts on the layer, in its pixels; [popups]: what is open over the screen (layer pixels), [barCut]: the
     * bar's lower edge (hangers start below it).
     */
    fun render(engine: Engine, w: Float, h: Float, originX: Int, originY: Int, k: Float, popups: List<IntArray>, barCut: Int, screen: String?) {
        if (!on) return
        if (closed || (screen != null && screen != onScreen && outs.any { it.name == screen })) {
            // its screen went away, or the floofs moved to another: the layer opens again there
            onThread { close(); open(screen); var n = 0; while (!configured && !closed && n++ < 20) Wl.lib!!.wl_display_roundtrip(d!!) }
            gs.clear(); lastRegion = null; shownW = 0; shownH = 0
            return
        }
        if (!configured || cfgW <= 0 || cfgH <= 0) return
        val t0 = System.nanoTime()
        pixelScale = k
        val bw = (cfgW * k).roundToInt(); val bh = (cfgH * k).roundToInt()
        if (bw != shownW || bh != shownH) {
            // a new size (or scale): fresh pixels, everything painted again
            onThread { for (b in bufs) freeBuf(b); bufs.clear(); repeat(2) { newBuf(bw, bh)?.let { bufs += it } } }
            shownW = bw; shownH = bh
            gs.clear(); lastRegion = null
            if (bufs.isEmpty()) return
            // (the first picture in them covers the whole layer)
            for (o in bufs) o.stale += intArrayOf(0, 0, bw, bh)
            Log.w("floofs' layer drawn at ${bw}x$bh pixels (${"%.2f".format(k)}x)")
        }
        val hide = LinuxDesk.locked
        val parts = if (hide) emptyList() else WinStage.parts(engine, w, h)
        val groups = WinStage.group(parts)
        val now = System.nanoTime()

        // where each group is now
        class Now(val g: WinStage.Group, val r: IntArray, val overKey: Int)
        val cur = HashMap<Int, Now>()
        for (g in groups) {
            val key = g.parts.filter { it.pet >= 0 }.minOfOrNull { it.pet } ?: (1000 + g.parts.first().order + cur.size)
            val r = intArrayOf(
                (floor(g.l - 4f).toInt() + originX).coerceIn(0, bw), (floor(g.t - 4f).toInt() + originY).coerceIn(0, bh),
                (ceil(g.r + 4f).toInt() + originX).coerceIn(0, bw), (ceil(g.b + 4f).toInt() + originY).coerceIn(0, bh),
            )
            // hanging from the bar up top: nothing of them over the bar itself (they hang from behind its edge)
            if (barCut > 0 && LinuxStage.hangs(engine, g)) r[1] = maxOf(r[1], barCut).coerceAtMost(r[3])
            if (r[2] - r[0] < 2 || r[3] - r[1] < 2) continue
            val over = popups.filter { p -> overlaps(p, r) }
            // wholly under something open over the screen: not drawn at all
            if (over.any { p -> p[0] <= r[0] && p[1] <= r[1] && p[2] >= r[2] && p[3] >= r[3] }) continue
            cur[key] = Now(g, r, over.fold(over.size) { a, p -> a * 31 + p.contentHashCode() })
        }

        // what has to be painted again
        val dirty = ArrayList<IntArray>()
        val redraw = HashSet<Int>()
        for ((key, n) in cur) {
            val st = gs[key]
            val last = st?.rect
            val gap = when {
                !LinuxStage.steady(engine, n.g) -> 0L
                !LinuxStage.inPlace(engine, n.g) || !LinuxStage.calm(engine, n.g) -> LinuxStage.PACE_NS
                LinuxStage.asleep(engine, n.g) -> LinuxStage.SLEEP_NS
                else -> LinuxStage.CALM_NS
            }
            val still = last != null && st.overKey == n.overKey && now - st.paintedAt < gap &&
                (gap == LinuxStage.PACE_NS || (abs(last[0] - n.r[0]) <= LinuxStage.DRIFT && abs(last[1] - n.r[1]) <= LinuxStage.DRIFT &&
                    n.r[0] >= last[0] - 1 && n.r[1] >= last[1] - 1 && n.r[2] <= last[2] + 1 && n.r[3] <= last[3] + 1))
            if (still) continue
            redraw += key
            dirty += n.r
            if (last != null && !last.contentEquals(n.r)) dirty += last
        }
        val gone = gs.keys.filter { it !in cur }
        for (key in gone) gs[key]?.rect?.let { dirty += it }
        if (dirty.isEmpty()) { for (p in parts) p.pic.close(); return }
        // a group touched by a change is painted again whole (half of one an older picture would show a seam)
        fun spread(area: MutableList<IntArray>) {
            var grew = true
            while (grew) {
                grew = false
                for ((key, n) in cur) if (key !in redraw && area.any { overlaps(it, n.r) }) { redraw += key; area += n.r; dirty += n.r; grew = true }
            }
        }
        spread(dirty)
        // (both pictures still with the desktop: this one is skipped, the next one catches up)
        val b = bufs.firstOrNull { !it.busy } ?: run { for (p in parts) p.pic.close(); return }
        val area = ArrayList<IntArray>(dirty).also { it += b.stale }
        spread(area)
        // overlapping pieces joined into one (each floof is then drawn once, not once for every piece it's in)
        val pieces = merge(area)

        // paint
        val c = b.surf.canvas
        for (r in pieces) {
            c.save()
            c.clipRect(Rect.makeLTRB(r[0].toFloat(), r[1].toFloat(), r[2].toFloat(), r[3].toFloat()))
            c.clear(0)
            for (n in cur.values) if (overlaps(n.r, r)) {
                c.save()
                c.clipRect(Rect.makeLTRB(n.r[0].toFloat(), n.r[1].toFloat(), n.r[2].toFloat(), n.r[3].toFloat()))
                c.translate(originX.toFloat(), originY.toFloat())
                for (p in n.g.parts.sortedWith(compareBy({ it.order }, { it.pet }))) c.drawPicture(p.pic)
                c.restore()
            }
            // under a notification or a launcher: see-through (and not clicked either)
            for (p in popups) if (overlaps(p, r)) {
                c.save()
                c.clipRect(Rect.makeLTRB(p[0].toFloat(), p[1].toFloat(), p[2].toFloat(), p[3].toFloat()))
                c.clear(0)
                c.restore()
            }
            c.restore()
        }
        b.surf.flushAndSubmit()
        for (p in parts) p.pic.close()
        for (key in gone) gs.remove(key)

        // what takes clicks: the floofs themselves, as painted (a bubble or a sparkle lets clicks through)
        for (key in redraw) {
            val n = cur[key] ?: continue
            val st = gs.getOrPut(key) { G() }
            st.rect = n.r; st.paintedAt = now; st.overKey = n.overKey
            st.clicks = clicksOf(b, n.g, originX, originY, k, n.r)
        }
        val all = gs.values.flatMap { it.clicks }
        val newRegion = if (all == lastRegion) null else all
        if (newRegion != null) lastRegion = newRegion

        for (o in bufs) if (o !== b) { o.stale += dirty; if (o.stale.size > 64) { o.stale.clear(); o.stale += intArrayOf(0, 0, bw, bh) } }
        b.stale.clear()
        b.busy = true
        val damage = pieces
        post {
            val s = surface ?: return@post
            Wl.send(s, 1, b.proxy, 0, 0)
            for (r in damage) {
                if (compositorV >= 4) Wl.send(s, 9, r[0], r[1], r[2] - r[0], r[3] - r[1])
                else Wl.send(s, 2, floor(r[0] / k).toInt(), floor(r[1] / k).toInt(), ceil((r[2] - r[0]) / k).toInt() + 1, ceil((r[3] - r[1]) / k).toInt() + 1)
            }
            if (newRegion != null) region(newRegion)
            Wl.send(s, 6)
        }
        if (!saidOut && cur.isNotEmpty()) { saidOut = true; Log.w("floofs out in their layer (${cur.size} groups)") }
        drawNanos += System.nanoTime() - t0; drawFrames++
    }

    private fun overlaps(a: IntArray, b: IntArray) = a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3]

    /** Rectangles that overlap (or nearly touch) joined into their bounding rectangle, until none do. */
    private fun merge(rects: List<IntArray>): List<IntArray> {
        val out = ArrayList<IntArray>()
        for (r in rects) if (r[2] > r[0] && r[3] > r[1]) out += r.copyOf()
        var joined = true
        while (joined) {
            joined = false
            loop@ for (i in out.indices) for (j in i + 1 until out.size) {
                val a = out[i]; val b = out[j]
                if (a[0] <= b[2] + 8 && b[0] <= a[2] + 8 && a[1] <= b[3] + 8 && b[1] <= a[3] + 8) {
                    out[i] = intArrayOf(minOf(a[0], b[0]), minOf(a[1], b[1]), maxOf(a[2], b[2]), maxOf(a[3], b[3]))
                    out.removeAt(j); joined = true; break@loop
                }
            }
        }
        return out
    }

    /** The parts of a group's floofs that take clicks, in points: runs of drawn pixels, row by row, joined up. */
    private fun clicksOf(b: Buf, g: WinStage.Group, ox: Int, oy: Int, k: Float, clip: IntArray): List<IntArray> {
        val out = ArrayList<IntArray>()
        val row = ByteArray(b.w * 4)
        for (p in g.parts) {
            if (p.order != 0) continue
            val l = maxOf(clip[0], floor(p.l).toInt() + ox - 2); val r = minOf(clip[2], ceil(p.r).toInt() + ox + 2)
            val t = maxOf(clip[1], floor(p.t).toInt() + oy - 2); val bt = minOf(clip[3], ceil(p.b).toInt() + oy + 2)
            if (r <= l || bt <= t) continue
            // one row of points at a time, read from the middle of its pixels
            val open = HashMap<Long, IntArray>()
            var ly = floor(t / k).toInt()
            val end = ceil(bt / k).toInt()
            while (ly < end) {
                val y = ((ly + 0.5f) * k).toInt()
                val spans = HashSet<Long>()
                if (y in t until bt) {
                    b.mem.read(y.toLong() * b.w * 4 + l * 4L, row, 0, (r - l) * 4)
                    var x = 0
                    while (x < r - l) {
                        if ((row[x * 4 + 3].toInt() and 0xff) >= 24) {
                            val x0 = x
                            while (x < r - l && (row[x * 4 + 3].toInt() and 0xff) >= 24) x++
                            val lx0 = floor((l + x0) / k).toInt(); val lx1 = ceil((l + x) / k).toInt()
                            val id = (lx0.toLong() shl 32) or (lx1.toLong() and 0xffffffffL)
                            spans += id
                            val o = open[id]
                            if (o != null && o[3] == ly) o[3] = ly + 1 else open[id] = intArrayOf(lx0, ly, lx1, ly + 1).also { out += it }
                        } else x++
                    }
                }
                open.keys.retainAll(spans)
                ly++
            }
        }
        return out
    }

    // ---------------------------------------------------------------- the pointer

    @Volatile private var inside = false
    @Volatile private var down = false
    @Volatile private var px = 0
    @Volatile private var py = 0

    /** A press or a release of the main button on a floof, in the layer's pixels. */
    class Press(val down: Boolean, val x: Int, val y: Int, val at: Long)
    val presses = ConcurrentLinkedQueue<Press>()
    /** Called (on the layer's thread) when something was pressed, so the app looks sooner than it planned to. */
    @Volatile var onPress: (() -> Unit)? = null

    private var cursorAt = 0L
    private var cursor: IntArray? = null

    /**
     * Where the pointer is, in the layer's pixels: from the layer itself while it's over a floof (or holding one), from
     * Hyprland otherwise (a few times a second). Null: not on the floofs' screen.
     */
    fun pointer(probe: HyprProbe, k: Float): IntArray? {
        if (down || inside) return intArrayOf(px, py, if (down) 0x100 else 0)
        val now = System.currentTimeMillis()
        if (now - cursorAt > 80) {
            cursorAt = now
            cursor = probe.cursor()?.let { intArrayOf((it[0] * k).roundToInt(), (it[1] * k).roundToInt(), 0) }
        }
        return cursor
    }

    // ---------------------------------------------------------------- taps and drags (as on the other desktops)

    private class Hold(val pet: Pet, val x0: Float, val y0: Float, val since: Long) {
        var dragging = false
        val trail = ArrayDeque<FloatArray>()
        fun t(at: Long) = (at - since).toFloat()
    }
    private var hold: Hold? = null
    private var lastTap = 0L
    @Volatile var verbose = false

    /** True while a floof is held: the app then draws often, so it follows the pointer smoothly. */
    val holding get() = hold != null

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

    // ---------------------------------------------------------------- the report and the build's check

    fun describe(): String = "layer ${cfgW}x$cfgH points on ${onScreen ?: "?"}, drawn at ${shownW}x$shownH, ${bufs.size} buffers, " +
        "asked scale ${"%.2f".format(preferred)}, pointer ${pointerDev != null}, arrow ${cursorDev != null}"

    /** For the build's launch check: each floof is drawn, and a click at its middle would reach it. */
    fun selfCheck(life: Life, originX: Int, originY: Int) {
        val k = pixelScale
        val region = lastRegion.orEmpty()
        var drawn = 0; var clickable = 0; var tried = 0
        val r = android.graphics.RectF()
        val b = bufs.firstOrNull { true }
        for (p in life.engine.pets) {
            if (p.mode == app.thematic.engine.Mode.HIDDEN || p.vis < 0.9f) continue
            life.engine.visualBounds(p, r)
            tried++
            val x = originX + r.centerX().toInt(); val y = originY + r.centerY().toInt()
            if (region.any { q -> x / k >= q[0] && x / k < q[2] && y / k >= q[1] && y / k < q[3] }) clickable++
            if (bufs.any { bb -> x in 0 until bb.w && y in 0 until bb.h && (bb.mem.getByte(y.toLong() * bb.w * 4 + x * 4L + 3).toInt() and 0xff) > 0 }) drawn++
        }
        Log.w("check: floofs' layer: ${describe()}")
        Log.w("check: a floof is drawn: $drawn of $tried; takes clicks at its middle: $clickable of $tried (${region.size} click areas)")
        val n = drawFrames.coerceAtLeast(1)
        Log.w("check: drawing the floofs takes ${"%.2f".format(drawNanos / 1e6 / n)} ms a frame ($drawFrames frames so far)")
        for (p in life.engine.pets) Log.w("check: ${p.member.name}/${p.spot} ${p.mode} ${p.stance} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} ${p.homeId} act ${p.act}")
        if (b == null) Log.w("check: no pixels yet")
    }
}
