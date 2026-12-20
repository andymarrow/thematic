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
 * are painted again and handed over; the rest of a picture is copied from the one before. Clicks reach the layer only
 * where a floof is drawn (its "input region"); everywhere else they go to whatever is below, as if it weren't there.
 * While the desktop doesn't show the layer (a locked screen, the screen asleep, a window filling it), nothing is
 * painted: the desktop says when it shows a picture ("frame done"), and stops saying it then.
 *
 * Everything said to the desktop goes out from a small thread of its own ("floofs-wl"); the app's thread paints into
 * the shared pixels. If the connection to the desktop ends, the layer opens again on a new one.
 */
object WlStage {
    const val NAMESPACE = "floofs"
    private const val LAYER_TOP = 2
    private const val LAYER_OVERLAY = 3
    /** The level the floofs' layer is on (see [overDock]). */
    @Volatile private var level = LAYER_TOP
    private const val ANCHOR_ALL = 15
    private const val BTN_LEFT = 0x110
    /** The click area while a floof is held: bigger than any screen (the desktop cuts it to the layer). */
    private const val HELD_REGION = 1 shl 15
    private const val SHAPE_DEFAULT = 1
    /** A picture handed over and not shown within this long: the desktop isn't showing the layer. */
    private const val UNSEEN_NS = 400_000_000L
    /** Clicks are taken in cells of this many points (a floof's outline, to within a few points). */
    private const val CELL = 3

    /** The app draws the floofs here: from the first time the layer opens until it gives up on it for good. */
    @Volatile var chosen = false
        private set
    /** The layer is open and working right now. */
    @Volatile var on = false
        private set
    /** The connection ended and couldn't be made again: the app falls back to its X windows. */
    @Volatile var gaveUp = false
        private set
    /** The desktop isn't showing the layer just now: nothing is painted (the app's clock can slow down). */
    @Volatile var asleep = false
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

    private class Global(val name: Int, val iface: String, val version: Int)
    private class Out(val proxy: Pointer, val global: Int, val version: Int) { @Volatile var name: String? = null }
    private val outs = java.util.concurrent.CopyOnWriteArrayList<Out>()
    @Volatile private var ready = false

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
    /** The screen the floofs' layer was opened on (null: the desktop's choice). */
    private var layerOut: Out? = null
    /** The screen the app wants the floofs on. */
    @Volatile private var wantScreen: String? = null
    /** The scale the desktop would like the layer drawn at (0: it didn't say). */
    @Volatile var preferred = 0.0
        private set
    /**
     * The floofs' own room: a strip along the bottom of the screen that Hyprland keeps free of windows, the way it keeps
     * room for the bar. On Hyprland the windows fill the screen as tiles, so anywhere else the floofs would cover
     * something (a terminal's prompt, a browser's tabs); in their room they cover nothing. A see-through layer of its
     * own that only asks for the room ("exclusive zone"); the floofs are drawn in the main layer. It is one of the
     * layers over the windows, as a bar is: Hyprland makes room for those in the order they opened, so a bar along the
     * bottom that was there first keeps its place at the edge and the floofs' room is just above it.
     */
    private var roomSurface: Pointer? = null
    private var roomLayer: Pointer? = null
    private var roomViewport: Pointer? = null
    private var roomBuf: Buf? = null
    @Volatile private var roomAsked = 0
    @Volatile private var roomAskedTop = false
    @Volatile private var roomAskedMargin = 0
    @Volatile private var roomAskedLevel = 2
    /** The level the room was made on. */
    @Volatile private var roomLevelNow = 2
    /** How tall the room Hyprland keeps for the floofs is now, in points (0: none yet). */
    @Volatile var room = 0
        private set
    /** The room is along the top, under the bar (a dock has the bottom edge), not along the bottom. */
    @Volatile var roomAtTop = false
        private set
    /** Told when the desktop changes the scale it would like the floofs drawn at, or the room (the screen is read again). */
    @Volatile var onChange: (() -> Unit)? = null

    /**
     * niri says nothing of where its bars are, so the layer finds out from niri itself (set before [start]; never on
     * Hyprland, which says). A see-through layer on the background level, anchored to all four edges and keeping no
     * room of its own, is given the size of what the bars leave free (the "work area"), and given it again whenever a
     * bar comes, goes or changes. Where that is comes from two tiny pop-ups of a see-through dot in the screen's
     * corner, asked for far off up-left and far off down-right: niri slides pop-ups of the background level into the
     * work area and says where they ended up. One more, of the floofs' room (on the top level: slid into the screen),
     * says where the room is.
     */
    @Volatile var measureWork = false
    /** The screen the floofs' layer is on ("eDP-1"; null: the desktop's choice). */
    val screenName: String? get() = onScreen
    /** What the bars leave free on the floofs' screen, in points from its top-left (left, top, width, height); null: not known. */
    @Volatile var workArea: IntArray? = null
        private set
    /** The top of the floofs' room, in points from the screen's top (-1: no room, or not known yet). */
    @Volatile var roomY = -1
        private set
    private var wmBase: Pointer? = null
    private var sizeSurface: Pointer? = null
    private var sizeLayer: Pointer? = null
    private var sizeViewport: Pointer? = null
    private var cornerSurface: Pointer? = null
    private var cornerLayer: Pointer? = null
    private var probeBuf: Buf? = null
    private var cornerReady = false
    /** Pop-ups asked for and not answered yet (in look [measureGen], asked at [measureAt]); another look wanted once they are. */
    private var measuring = 0
    private var measureGen = 0
    private var measureAt = 0L
    private var measureAgain = false
    private val measured = HashMap<String, IntArray>()
    /** Pop-ups asked for and not done with yet (pop-up, its xdg surface, its surface). */
    private val pops = ArrayList<Array<Pointer>>()
    /** The work area's size as the size probe was given it (0: not yet): the pop-ups' answer must agree with it. */
    private var sizeW = 0
    private var sizeH = 0
    private var saidDisagree = false
    /** The picture asked to be told about when shown, and when it was handed over (0: none waiting). */
    @Volatile private var frameCb: Pointer? = null
    @Volatile private var frameAskedAt = 0L

    private val tasks = ConcurrentLinkedQueue<Runnable>()
    private val wakeFds = IntArray(2) { -1 }
    /** Held while the app's thread paints, and while the pixels are taken away: never both at once. */
    private val paint = Any()

    // ---------------------------------------------------------------- start

    /** Opens the layer on the screen called [screen] (Hyprland's name for it). False where this desktop can't. */
    fun start(screen: String?): Boolean {
        if (on) return true
        if (!Wl.ready) { Log.w("wayland: no Wayland library here"); return false }
        wantScreen = screen
        val result = CompletableFuture<Boolean>()
        thread(name = "floofs-wl", isDaemon = true) {
            val ok = runCatching { setUp(screen) }.onFailure { Log.w("wayland: ${it.stackTraceToString().take(1500)}") }.getOrDefault(false)
            if (!ok) cleanUp()
            result.complete(ok)
            if (ok) loop()
        }
        on = runCatching { result.get(6, TimeUnit.SECONDS) }.getOrDefault(false)
        if (on) chosen = true
        Log.w("floofs' layer ${if (on) "ready: ${cfgW}x$cfgH points on ${onScreen ?: "the desktop's screen"}" else "not ready"}")
        return on
    }

    private fun bind(g: Global, iface: Pointer, max: Int): Pointer? {
        val v = minOf(g.version, max, Wl.versionOf(iface))
        return Wl.make(registry!!, 0, iface, v, g.name, g.iface, v, null)
    }

    private fun addOutput(g: Global) {
        val iface = Wl.core("wl_output") ?: return
        val v = minOf(g.version, 4, Wl.versionOf(iface))
        val p = bind(g, iface, 4) ?: return
        val o = Out(p, g.name, v); outs += o
        // (its name, "eDP-1", comes as an event: version 4 and later)
        Wl.listen(p) { op, a -> if (op == 4) o.name = Wl.str(a, 0) }
    }

    private fun removeOutput(global: Int) {
        val o = outs.firstOrNull { it.global == global } ?: return
        outs -= o
        if (o.version >= 3) Wl.destroy(o.proxy, 0) else Wl.drop(o.proxy)
    }

    private fun setUp(screen: String?): Boolean {
        val lib = Wl.lib!!
        ready = false
        val dp = lib.wl_display_connect(null) ?: run { Log.w("wayland: can't reach the desktop"); return false }
        d = dp
        val globals = ArrayList<Global>()
        val reg = Wl.make(dp, 1, Wl.core("wl_registry")!!, 1, null) ?: return false
        registry = reg
        Wl.listen(reg) { op, a ->
            when (op) {
                0 -> Global(Wl.int(a, 0), Wl.str(a, 1).orEmpty(), Wl.int(a, 2)).let { g ->
                    // a screen plugged in later: known from then on
                    if (ready && g.iface == "wl_output") addOutput(g) else globals += g
                }
                1 -> removeOutput(Wl.int(a, 0))
            }
        }
        lib.wl_display_roundtrip(dp)
        for (g in globals) when (g.iface) {
            "wl_compositor" -> { compositorV = minOf(g.version, 4); compositor = bind(g, Wl.core("wl_compositor")!!, 4) }
            "wl_shm" -> shm = bind(g, Wl.core("wl_shm")!!, 1)
            "zwlr_layer_shell_v1" -> { layerShellV = minOf(g.version, 4); layerShell = bind(g, Wl.layerShell, 4) }
            "wp_viewporter" -> viewporter = bind(g, Wl.viewporter, 1)
            "wp_fractional_scale_manager_v1" -> fracManager = bind(g, Wl.fractionalManager, 1)
            "wp_cursor_shape_manager_v1" -> cursorManager = bind(g, Wl.cursorManager, 1)
            "xdg_wm_base" -> if (measureWork) wmBase = bind(g, Wl.wmBase, 1)?.also { w -> Wl.listen(w) { op, a -> if (op == 0) Wl.send(w, 3, Wl.int(a, 0)) } }
            "wl_seat" -> if (seat == null) {
                seatV = minOf(g.version, 5, Wl.versionOf(Wl.core("wl_seat")!!))
                seat = bind(g, Wl.core("wl_seat")!!, 5)
            }
            "wl_output" -> addOutput(g)
        }
        ready = true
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

    /**
     * Over a dock along the bottom ([on]): the floofs stand along the bottom edge there, and a dock showing itself
     * (Omarchy 4's, while no window is open) on the same level would be in front of them and take their clicks. So
     * the layer goes up to the overlay level then, back to the top one otherwise.
     */
    fun overDock(on: Boolean) {
        val want = if (on) LAYER_OVERLAY else LAYER_TOP
        if (want == level) return
        level = want
        post {
            val l = layer ?: return@post
            if (layerShellV < 2) return@post
            Wl.send(l, 8, want)
            surface?.let { Wl.send(it, 6) }
            Log.w("wayland: the floofs' layer on the ${if (on) "overlay" else "top"} level")
        }
    }

    /** The layer itself: on the top layer (over the windows, under anything that fills the screen), on [screen]. */
    private fun open(screen: String?) {
        val out = outs.firstOrNull { screen != null && it.name == screen }
        layerOut = out
        onScreen = if (out != null) screen else null
        configured = false; closed = false
        frameCb = null
        val s = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null)!!
        surface = s
        val l = Wl.make(layerShell!!, 0, Wl.layerSurface, layerShellV, null, s, out?.proxy, level, NAMESPACE)!!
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
            Wl.listen(f) { op, a ->
                if (op == 0) {
                    val v = (Wl.int(a, 0).toLong() and 0xffffffffL) / 120.0
                    if (v != preferred) { preferred = v; onChange?.invoke() }
                }
            }
        }
        // nothing takes clicks yet
        region(emptyList())
        Wl.send(s, 6)
        if (measureWork) runCatching { openProbes(out) }.onFailure { Log.w("wayland: the work area: $it") }
        Wl.lib!!.wl_display_flush(d!!)
    }

    /** Closes the layer (on this thread), the pixels with it. */
    private fun close() {
        closeRoom()
        closeProbes()
        Wl.destroy(frac, 0); frac = null
        Wl.destroy(viewport, 0); viewport = null
        Wl.destroy(layer, 7); layer = null
        frameCb?.let { Wl.drop(it) }; frameCb = null
        Wl.destroy(surface, 0); surface = null
        synchronized(paint) { for (b in bufs) freeBuf(b, alive = true); bufs.clear(); lastBuf = null }
        configured = false
    }

    /**
     * Asks Hyprland for a room [points] tall along the bottom of the floofs' screen, or along the top under the bar
     * ([top]: a dock has the bottom edge) (0: none). [again]: made anew, so Hyprland places it after the layers there
     * now (a bar that opened after it). From the app's thread.
     */
    fun askRoom(points: Int, top: Boolean = false, again: Boolean = false, margin: Int = 0, level: Int = 2) {
        if (!on || (points == roomAsked && top == roomAskedTop && margin == roomAskedMargin && level == roomAskedLevel && !again)) return
        roomAsked = points; roomAskedTop = top; roomAskedMargin = margin; roomAskedLevel = level
        post {
            runCatching {
                // (another edge or level: a new room there; the same, a new size: the room grows or shrinks in place)
                if (again || (roomLayer != null && (top != roomAtTop || level != roomLevelNow))) closeRoom()
                roomAsked = points; roomAskedTop = top; roomAskedMargin = margin; roomAskedLevel = level
                roomNow(points, top, margin, level)
            }.onFailure { Log.w("wayland: the floofs' room: $it") }
        }
    }

    private fun roomNow(points: Int, top: Boolean, margin: Int, level: Int) {
        if (points <= 0) { closeRoom(); return }
        val existing = roomLayer
        if (existing != null) {
            Wl.send(existing, 0, 0, points); Wl.send(existing, 2, points)
            Wl.send(existing, 3, if (top) margin else 0, 0, 0, 0)
            Wl.send(roomSurface!!, 6)
            return
        }
        // (on the floofs' own screen: the one their layer was opened on)
        val out = layerOut?.takeIf { it in outs }
        val s = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null) ?: return
        // (on the bar's own level: top, with Waybar and Omarchy's bar, or overlay, with the Notch's)
        val l = Wl.make(layerShell!!, 0, Wl.layerSurface, layerShellV, null, s, out?.proxy, level.coerceIn(2, 3), "$NAMESPACE-room")
        if (l == null) { Wl.destroy(s, 0); return }
        roomSurface = s
        roomLayer = l
        roomAtTop = top
        roomLevelNow = level
        roomViewport = Wl.make(viewporter!!, 1, Wl.viewport, 1, null, s)
        // (a single see-through pixel, stretched over the room: nothing to see, nothing to click)
        roomBuf = roomBuf ?: newBuf(1, 1)
        Wl.listen(l) { op, a ->
            when (op) {
                0 -> {
                    val w = Wl.int(a, 1); val h = Wl.int(a, 2)
                    Wl.send(l, 6, Wl.int(a, 0))
                    if (w > 0 && h > 0) {
                        roomViewport?.let { v -> Wl.send(v, 2, w, h) }
                        roomBuf?.let { b ->
                            Wl.send(s, 1, b.proxy, 0, 0)
                            if (compositorV >= 4) Wl.send(s, 9, 0, 0, 1, 1) else Wl.send(s, 2, 0, 0, w, h)
                        }
                        if (room != h) { room = h; onChange?.invoke() }
                    }
                    Wl.send(s, 6)
                    if (measureWork) measure()
                }
                1 -> closeRoom()
            }
        }
        // along the bottom (or the top), the whole width: windows are kept out of it
        Wl.send(l, 1, if (top) 13 /* top, left, right */ else 14 /* bottom, left, right */)
        Wl.send(l, 0, 0, points)
        Wl.send(l, 2, points)
        // (along the top under a bar that keeps no room of its own: below it, not under it)
        if (top && margin > 0) Wl.send(l, 3, margin, 0, 0, 0)
        Wl.send(l, 4, 0)
        val r = Wl.make(compositor!!, 1, Wl.core("wl_region")!!, compositorV, null)
        if (r != null) { Wl.send(s, 5, r); Wl.destroy(r, 0) }
        Wl.send(s, 6)
        Log.w("${Hypr.kind.ifEmpty { "hyprland" }}: the floofs' room along the ${if (top) "top, under the bar" else "bottom"}, $points points")
    }

    private fun closeRoom() {
        // (a pop-up of the room goes before it: the look is given up and made again)
        if (measureWork && pops.isNotEmpty()) { dropPops(); measureAgain = true }
        Wl.destroy(roomViewport, 0); roomViewport = null
        Wl.destroy(roomLayer, 7); roomLayer = null
        Wl.destroy(roomSurface, 0); roomSurface = null
        roomBuf?.let { freeBuf(it, alive = true) }; roomBuf = null
        val had = room > 0
        room = 0; roomAsked = 0; roomAtTop = false; roomAskedMargin = 0; roomAskedLevel = 2
        if (measureWork) roomY = -1
        if (had) onChange?.invoke()
    }

    // ---------------------------------------------------------------- what the bars leave free (niri)

    /** The two see-through probes on [out] (the floofs' screen), on the background level (on this thread). */
    private fun openProbes(out: Out?) {
        if (wmBase == null || layerShell == null) return
        val buf = probeBuf ?: newBuf(1, 1) ?: return
        probeBuf = buf
        // what the bars leave free: its size (anchored to all four edges, keeping no room, the size left to niri)
        val s = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null) ?: return
        val l = Wl.make(layerShell!!, 0, Wl.layerSurface, layerShellV, null, s, out?.proxy, 0, "$NAMESPACE-probe") ?: run { Wl.destroy(s, 0); return }
        sizeSurface = s; sizeLayer = l
        sizeViewport = Wl.make(viewporter!!, 1, Wl.viewport, 1, null, s)
        Wl.listen(l) { op, a ->
            when (op) {
                0 -> {
                    val w = Wl.int(a, 1); val h = Wl.int(a, 2)
                    Wl.send(l, 6, Wl.int(a, 0))
                    sizeW = w; sizeH = h
                    if (w > 0 && h > 0) {
                        sizeViewport?.let { v -> Wl.send(v, 2, w, h) }
                        Wl.send(s, 1, buf.proxy, 0, 0)
                        if (compositorV >= 4) Wl.send(s, 9, 0, 0, 1, 1) else Wl.send(s, 2, 0, 0, w, h)
                    }
                    Wl.send(s, 6)
                    measure()
                }
                1 -> closeProbes()
            }
        }
        Wl.send(l, 1, ANCHOR_ALL)
        Wl.send(l, 0, 0, 0)
        Wl.send(l, 2, 0)
        Wl.send(l, 4, 0)
        noClicks(s)
        Wl.send(s, 6)
        // a dot in the screen's corner, over any bar's room, whose pop-ups say where the work area is
        val cs = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null) ?: return
        val cl = Wl.make(layerShell!!, 0, Wl.layerSurface, layerShellV, null, cs, out?.proxy, 0, "$NAMESPACE-probe") ?: run { Wl.destroy(cs, 0); return }
        cornerSurface = cs; cornerLayer = cl
        Wl.listen(cl) { op, a ->
            when (op) {
                0 -> {
                    Wl.send(cl, 6, Wl.int(a, 0))
                    Wl.send(cs, 1, buf.proxy, 0, 0)
                    if (compositorV >= 4) Wl.send(cs, 9, 0, 0, 1, 1) else Wl.send(cs, 2, 0, 0, 1, 1)
                    Wl.send(cs, 6)
                    cornerReady = true
                    measure()
                }
                1 -> closeProbes()
            }
        }
        Wl.send(cl, 1, 1 or 4 /* top, left */)
        Wl.send(cl, 0, 1, 1)
        Wl.send(cl, 2, -1)
        Wl.send(cl, 4, 0)
        noClicks(cs)
        Wl.send(cs, 6)
    }

    private fun noClicks(s: Pointer) {
        val r = Wl.make(compositor!!, 1, Wl.core("wl_region")!!, compositorV, null) ?: return
        Wl.send(s, 5, r); Wl.destroy(r, 0)
    }

    private fun closeProbes() {
        dropPops()
        Wl.destroy(sizeViewport, 0); sizeViewport = null
        Wl.destroy(sizeLayer, 7); sizeLayer = null
        Wl.destroy(sizeSurface, 0); sizeSurface = null
        Wl.destroy(cornerLayer, 7); cornerLayer = null
        Wl.destroy(cornerSurface, 0); cornerSurface = null
        cornerReady = false
        // (answers still on their way are from this screen: not taken for the next one's)
        measureGen++; measuring = 0; measureAgain = false; measured.clear(); sizeW = 0; sizeH = 0
        if (workArea != null) { workArea = null; onChange?.invoke() }
    }

    /**
     * Looks again where the work area and the floofs' room are (on this thread): pop-ups 1 point across, asked for
     * 100000 points off; their answers come in [pop]'s handlers. One look at a time.
     */
    private fun measure() {
        val corner = cornerLayer ?: return
        if (!cornerReady || wmBase == null) return
        // (one look at a time; one niri never answered is given up on after a few seconds)
        if (measuring > 0 && System.currentTimeMillis() - measureAt < 3000L) { measureAgain = true; return }
        measured.clear()
        dropPops()
        measuring = 0; measureGen++; measureAt = System.currentTimeMillis()
        pop(corner, "first", -100_000)
        pop(corner, "last", 100_000)
        roomLayer?.let { pop(it, "room", -100_000) }
    }

    /** One pop-up of layer [parent], asked for [off] points right and down of its corner; where it went is kept as [key]. */
    private fun pop(parent: Pointer, key: String, off: Int) {
        val base = wmBase ?: return
        val s = Wl.make(compositor!!, 0, Wl.core("wl_surface")!!, compositorV, null) ?: return
        val pos = Wl.make(base, 1, Wl.positioner, 1, null) ?: run { Wl.destroy(s, 0); return }
        Wl.send(pos, 1, 1, 1)
        Wl.send(pos, 2, 0, 0, 1, 1)
        Wl.send(pos, 3, 5 /* top left */)
        Wl.send(pos, 4, 8 /* bottom right */)
        Wl.send(pos, 5, 1 or 2 /* slide x, slide y */)
        Wl.send(pos, 6, off, off)
        val xs = Wl.make(base, 2, Wl.xdgSurface, 1, null, s) ?: run { Wl.destroy(pos, 0); Wl.destroy(s, 0); return }
        val p = Wl.make(xs, 2, Wl.xdgPopup, 1, null, null, pos) ?: run { Wl.destroy(xs, 0); Wl.destroy(pos, 0); Wl.destroy(s, 0); return }
        Wl.send(parent, 5, p)
        Wl.destroy(pos, 0)
        measuring++
        val gen = measureGen
        val rec = arrayOf(p, xs, s)
        pops += rec
        var at: IntArray? = null
        // its answer (or niri dismissing it before it gave one: no answer, the look carries on)
        fun answered() {
            if (!pops.remove(rec)) return
            Wl.destroy(p, 0); Wl.destroy(xs, 0); Wl.destroy(s, 0)
            if (gen != measureGen) return
            at?.let { measured[key] = it }
            if (--measuring == 0) done()
        }
        Wl.listen(p) { op, a -> if (op == 0) at = intArrayOf(Wl.int(a, 0), Wl.int(a, 1)) else if (op == 1) answered() }
        Wl.listen(xs) { op, _ -> if (op == 0) answered() }
        Wl.send(s, 6)
    }

    /** Lets go of the pop-ups still out (on this thread): their answers, if any come, are no longer wanted. */
    private fun dropPops() {
        for (r in pops) { Wl.destroy(r[0], 0); Wl.destroy(r[1], 0); Wl.destroy(r[2], 0) }
        if (pops.isNotEmpty()) { pops.clear(); measureGen++; measuring = 0 }
    }

    /** A look that never finished (its pop-ups weren't answered), or one asked for meanwhile: tried again (this thread). */
    private fun lookAgain() {
        if ((measuring > 0 || measureAgain) && System.currentTimeMillis() - measureAt > 3000L) { measureAgain = false; measure() }
    }

    /**
     * All pop-ups answered: the work area and the room's place, told to the app if they changed. The pop-ups' work
     * area must be as big as the size probe's: if not (niri slid them into another part than the one it keeps free
     * of bars), the last good answer stands (none yet: the probe's size, the bars taken to be along the top).
     */
    private fun done() {
        val a = measured["first"]; val b = measured["last"]
        var wa = if (a != null && b != null && b[0] >= a[0] && b[1] >= a[1]) intArrayOf(a[0], a[1], b[0] + 1 - a[0], b[1] + 1 - a[1]) else null
        val sw = sizeW; val sh = sizeH
        if (wa != null && sw > 0 && sh > 0 && (abs(wa[2] - sw) > 1 || abs(wa[3] - sh) > 1)) {
            val keep = workArea ?: if (wa[2] >= sw && wa[3] >= sh) intArrayOf(wa[0], wa[1] + wa[3] - sh, sw, sh) else null
            if (!saidDisagree) { saidDisagree = true; Log.w("wayland: the pop-ups say ${wa.toList()} is free, the probe ${sw}x$sh: taken ${keep?.toList()}") }
            wa = keep
        }
        val ry = measured["room"]?.let { -it[1] } ?: -1
        val changed = !(wa contentEquals workArea) || ry != roomY
        workArea = wa; roomY = if (roomLayer != null) ry else -1
        if (changed) { Log.w("wayland: the bars leave ${wa?.toList()} free, the floofs' room at $roomY"); onChange?.invoke() }
        if (measureAgain) { measureAgain = false; measure() }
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
                        // held: the whole layer takes the pointer until it's let go (see [region])
                        surface?.let { sf -> region(lastRegion.orEmpty()); Wl.send(sf, 6) }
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
            while (lib.wl_display_prepare_read(dp) != 0) if (lib.wl_display_dispatch_pending(dp) < 0) { lost(); return }
            lib.wl_display_flush(dp)
            pfd.setInt(0, fd); pfd.setShort(4, 1.toShort()); pfd.setShort(6, 0.toShort())
            pfd.setInt(8, wakeFds[0]); pfd.setShort(12, 1.toShort()); pfd.setShort(14, 0.toShort())
            val n = c.poll(pfd, 2, 1000)
            val ev = pfd.getShort(6).toInt()
            if (n > 0 && (ev and 1) != 0) {
                if (lib.wl_display_read_events(dp) < 0) { lost(); return }
            } else lib.wl_display_cancel_read(dp)
            // (the desktop hung up: POLLHUP or POLLERR)
            if (n > 0 && (ev and 0x18) != 0 && (ev and 1) == 0) { lost(); return }
            if (lib.wl_display_dispatch_pending(dp) < 0) { lost(); return }
            if (n > 0 && (pfd.getShort(14).toInt() and 1) != 0) c.read(wakeFds[0], buf, buf.size.toLong())
            while (true) { val t = tasks.poll() ?: break; runCatching { t.run() }.onFailure { Log.w("wayland task: $it") } }
            if (measureWork) lookAgain()
            lib.wl_display_flush(dp)
            if (lib.wl_display_get_error(dp) != 0) { lost(); return }
        }
    }

    /** The connection ended: everything of it let go, and a new one tried, a few times; then the X windows. */
    private fun lost() {
        Log.w("wayland: the connection to the desktop ended (error ${d?.let { Wl.lib!!.wl_display_get_error(it) }}): opening the layer again")
        on = false
        cleanUp()
        thread(name = "floofs-wl-again", isDaemon = true) {
            for (attempt in 1..6) {
                Thread.sleep(1000L * attempt)
                if (start(wantScreen)) { Log.w("wayland: the floofs' layer is back"); return@thread }
            }
            gaveUp = true; chosen = false
            Log.w("wayland: the desktop's layer couldn't be opened again: the floofs go back to windows")
        }
    }

    /** Lets go of a connection and everything made on it (its objects die with it: only our own memory is freed). */
    private fun cleanUp() {
        synchronized(paint) {
            for (b in bufs) freeBuf(b, alive = false); bufs.clear(); lastBuf = null
            clearGroups(); lastRegion = null; shownW = 0; shownH = 0
        }
        tasks.clear()
        d?.let { runCatching { Wl.lib!!.wl_display_disconnect(it) } }
        d = null; registry = null; compositor = null; shm = null; layerShell = null; viewporter = null; fracManager = null
        cursorManager = null; seat = null; pointerDev = null; cursorDev = null; surface = null; layer = null; viewport = null
        frac = null; frameCb = null; configured = false; closed = false; ready = false
        roomSurface = null; roomLayer = null; roomViewport = null; roomBuf?.let { b -> runCatching { b.surf.close() }; Wl.c!!.munmap(b.mem, b.bytes) }
        roomBuf = null; roomAsked = 0; room = 0; roomAtTop = false; layerOut = null
        wmBase = null; sizeSurface = null; sizeLayer = null; sizeViewport = null; cornerSurface = null; cornerLayer = null
        probeBuf?.let { b -> runCatching { b.surf.close() }; Wl.c!!.munmap(b.mem, b.bytes) }
        probeBuf = null; cornerReady = false; measuring = 0; measureGen++; measureAgain = false; measured.clear(); workArea = null; roomY = -1
        pops.clear()
        sizeW = 0; sizeH = 0
        outs.clear()
        Wl.forgetAll()
        for (i in 0..1) { if (wakeFds[i] >= 0) Wl.c!!.close(wakeFds[i]); wakeFds[i] = -1 }
        inside = false; down = false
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
        /** Where these pixels are behind the last picture handed over (painted since into another buffer). */
        val stale = ArrayList<IntArray>()
    }
    private val bufs = ArrayList<Buf>()
    /** The buffer of the last picture handed over: the others catch up from it. */
    private var lastBuf: Buf? = null

    /** New shared pixels (all see-through), made from the app's thread (the library allows it). */
    private fun newBuf(w: Int, h: Int): Buf? {
        val c = Wl.c!!
        val bytes = w.toLong() * h * 4
        val fd = c.memfd_create("floofs", 1 /* MFD_CLOEXEC */)
        if (fd < 0) return null
        try {
            if (c.ftruncate(fd, bytes) != 0) return null
            val mem = c.mmap(null, bytes, 3, 1, fd, 0) ?: return null
            if (Pointer.nativeValue(mem) == -1L) return null
            val pool = Wl.make(shm!!, 0, Wl.core("wl_shm_pool")!!, 1, null, fd, bytes.toInt()) ?: run { c.munmap(mem, bytes); return null }
            val p = Wl.make(pool, 0, Wl.core("wl_buffer")!!, 1, null, 0, w, h, w * 4, 0 /* ARGB8888 */)
            Wl.destroy(pool, 1)
            if (p == null) { c.munmap(mem, bytes); return null }
            val surf = Surface.makeRasterDirect(ImageInfo.makeN32Premul(w, h), Pointer.nativeValue(mem), w * 4)
            val b = Buf(p, mem, bytes, w, h, surf)
            Wl.listen(p) { op, _ -> if (op == 0) b.busy = false }
            return b
        } finally { c.close(fd) }
    }

    /** Frees a buffer; [alive]: its connection still works (its Wayland object is destroyed too). */
    private fun freeBuf(b: Buf, alive: Boolean) {
        runCatching { b.surf.close() }
        if (alive) Wl.destroy(b.proxy, 0)
        Wl.c!!.munmap(b.mem, b.bytes)
    }

    /** Pixels per point the floofs are drawn at (the screen's scale). */
    @Volatile private var pixelScale = 1f

    /**
     * What takes clicks now (points), and sets it on the layer (on its thread). While a floof is held, all of the layer
     * does: Hyprland keeps the pointer on what was pressed only while some window has the keyboard, so on an empty
     * desktop (or with nothing open but Omarchy's dock) it hands the pointer to whatever is under it as soon as it
     * leaves the floof, and lets go of the button there: the floof would drop out of the hand.
     */
    private fun region(rects: List<IntArray>) {
        val r = Wl.make(compositor!!, 1, Wl.core("wl_region")!!, compositorV, null) ?: return
        if (down) Wl.send(r, 1, 0, 0, HELD_REGION, HELD_REGION)
        else for (x in rects) Wl.send(r, 1, x[0], x[1], x[2] - x[0], x[3] - x[1])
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
        /** Its own picture, kept until it's drawn again (room for [sw] x [sh] pixels). */
        var surf: Surface? = null
        var sw = 0
        var sh = 0
        /** Who is in it (one who walks off leaves the group: drawn again without them). */
        var who = ""
    }
    private val gs = HashMap<Int, G>()
    private fun whoOf(g: WinStage.Group): String = g.parts.filter { it.pet >= 0 }.map { it.pet }.distinct().sorted().joinToString(",")
    @Volatile private var lastRegion: List<IntArray>? = null
    private var shownW = 0
    private var shownH = 0
    private var drawNanos = 0L
    private var drawFrames = 0
    private var copiedRows = 0L
    private var regions = 0
    private var saidOut = false
    private var saidAsleep = false
    /** The next picture is handed over as wholly new (new pixels: nothing of the last one carries over). */
    private var damageAll = false
    private var scaleWaitSince = 0L
    /** When the click area was last handed over, and a newer one waiting its turn. */
    private var regionAt = 0L
    private var pendingRegion: List<IntArray>? = null

    /**
     * Paints the floofs and hands the picture over. [k]: pixels per point; [originX], [originY]: where the floofs'
     * world starts on the layer, in its pixels; [popups]: what is open over the screen (layer pixels), [barCut]: the
     * bar's lower edge (hangers start below it).
     */
    /**
     * Paints the floofs. [barCut] (the layer's pixels from its top, 0: none): nothing of a floof hanging from the bar
     * above it. [fxCut], [fxFloor]: sparkles, notes and the like aren't drawn above the one or below the other (the
     * floofs' room: its top, and its floor when it is high up the screen).
     */
    fun render(engine: Engine, w: Float, h: Float, originX: Int, originY: Int, k: Float, popups: List<IntArray>, barCut: Int,
               screen: String?, fxCut: Int = 0, fxFloor: Int = 0) {
        if (!on) return
        wantScreen = screen
        if (closed || (screen != null && screen != onScreen && outs.any { it.name == screen })) {
            // its screen went away, or the floofs moved to another: the layer opens again there (nothing painted
            // meanwhile: should that take longer than the wait below, nothing is handed to the old layer)
            configured = false
            onThread { close(); open(screen); var n = 0; while (!configured && !closed && n++ < 20) Wl.lib!!.wl_display_roundtrip(d!!) }
            clearGroups(); lastRegion = null; shownW = 0; shownH = 0
            return
        }
        if (!configured || cfgW <= 0 || cfgH <= 0) return
        // the last picture handed over not shown yet, long after: the desktop isn't showing the layer (locked, the
        // screen asleep, a window filling it). Nothing to paint until it is again.
        val waiting = frameCb != null && System.nanoTime() - frameAskedAt > UNSEEN_NS
        if (waiting != asleep) {
            asleep = waiting
            if (waiting && !saidAsleep) { saidAsleep = true; Log.w("floofs' layer: not on screen just now (nothing painted until it is)") }
        }
        if (waiting) return
        // the desktop asks for another scale than the screen was read at (it just changed): nothing is painted at
        // the old size while the screen is read again (a moment; never longer than a second and a half)
        val pref = preferred
        if (pref > 0.0 && abs(pref - k) > 0.01) {
            val now = System.nanoTime()
            if (scaleWaitSince == 0L) scaleWaitSince = now
            if (now - scaleWaitSince < 1_500_000_000L) return
        } else scaleWaitSince = 0L
        synchronized(paint) { if (on) paintNow(engine, w, h, originX, originY, k, popups, barCut, fxCut, fxFloor) }
    }

    private fun paintNow(engine: Engine, w: Float, h: Float, originX: Int, originY: Int, k: Float, popups: List<IntArray>, barCut: Int,
                         fxCut: Int, fxFloor: Int) {
        val t0 = System.nanoTime()
        pixelScale = k
        val bw = (cfgW * k).roundToInt(); val bh = (cfgH * k).roundToInt()
        if (bw != shownW || bh != shownH) {
            // a new size (or scale): fresh pixels, everything painted again; the old ones go once every picture
            // handed over before has gone out
            val old = ArrayList(bufs)
            bufs.clear(); lastBuf = null
            if (old.isNotEmpty()) post { synchronized(paint) { for (b in old) freeBuf(b, alive = true) } }
            newBuf(bw, bh)?.let { bufs += it } ?: return
            shownW = bw; shownH = bh
            clearGroups(); lastRegion = null
            damageAll = true
            Log.w("floofs' layer drawn at ${bw}x$bh pixels (${"%.2f".format(k)}x)")
        }
        val hide = LinuxDesk.locked
        val parts = if (hide) emptyList() else WinStage.parts(engine, w, h)
        try {
            paintParts(engine, parts, originX, originY, k, popups, barCut, fxCut, fxFloor, bw, bh)
        } finally {
            for (p in parts) p.pic.close()
        }
        drawNanos += System.nanoTime() - t0; drawFrames++
    }

    private fun paintParts(engine: Engine, parts: List<WinStage.Part>, originX: Int, originY: Int, k: Float, popups: List<IntArray>,
                           barCut: Int, fxCut: Int, fxFloor: Int, bw: Int, bh: Int) {
        val groups = WinStage.group(parts)
        val now = System.nanoTime()

        // where each group is now (a group of floofs by its first floof; one of only sparkles or notes by its place)
        class Now(val g: WinStage.Group, val r: IntArray, val overKey: Int)
        val cur = HashMap<Int, Now>()
        for (g in groups) {
            val mine = g.parts.filter { it.pet >= 0 }.minOfOrNull { it.pet }
            var key = mine ?: (100_000 + ((g.l + g.r) / 2f / 64f).toInt() * 1000 + ((g.t + g.b) / 2f / 64f).toInt())
            val r = intArrayOf(
                (floor(g.l - 4f).toInt() + originX).coerceIn(0, bw), (floor(g.t - 4f).toInt() + originY).coerceIn(0, bh),
                (ceil(g.r + 4f).toInt() + originX).coerceIn(0, bw), (ceil(g.b + 4f).toInt() + originY).coerceIn(0, bh),
            )
            // hanging from the bar up top: nothing of them over the bar itself (they hang from behind its edge)
            if (barCut > 0 && LinuxStage.hangs(engine, g)) r[1] = maxOf(r[1], barCut).coerceAtMost(r[3])
            // a note or a "z" drifting up out of the floofs' room: gone at its top, not over the windows or the bar
            // (nor below a room high up the screen: stars falling onto the windows)
            if (fxCut > 0 && mine == null) r[1] = maxOf(r[1], fxCut).coerceAtMost(r[3])
            if (fxFloor > 0 && mine == null) r[3] = minOf(r[3], fxFloor).coerceAtLeast(r[1])
            if (r[2] - r[0] < 2 || r[3] - r[1] < 2) continue
            val over = popups.filter { p -> overlaps(p, r) }
            // wholly under something open over the screen: not drawn at all
            if (over.any { p -> p[0] <= r[0] && p[1] <= r[1] && p[2] >= r[2] && p[3] >= r[3] }) continue
            if (mine != null && key in cur) continue
            // (two of only sparkles in the same place: both drawn)
            while (key in cur) key += 7_777_777
            cur[key] = Now(g, r, over.fold(over.size) { a, p -> a * 31 + p.contentHashCode() })
        }

        // which groups are drawn again (each into a picture of its own, kept until it's drawn again): the rest are
        // put back from their kept pictures wherever something next to them changed, never drawn again for it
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
            val still = last != null && st.surf != null && st.overKey == n.overKey && now - st.paintedAt < gap && st.who == whoOf(n.g) &&
                (gap == LinuxStage.PACE_NS || (abs(last[0] - n.r[0]) <= LinuxStage.DRIFT && abs(last[1] - n.r[1]) <= LinuxStage.DRIFT &&
                    n.r[0] >= last[0] - 1 && n.r[1] >= last[1] - 1 && n.r[2] <= last[2] + 1 && n.r[3] <= last[3] + 1))
            if (still) continue
            redraw += key
            dirty += n.r
            if (last != null && !last.contentEquals(n.r)) dirty += last
        }
        val gone = gs.keys.filter { it !in cur }
        for (key in gone) gs[key]?.rect?.let { dirty += it }
        if (dirty.isEmpty()) { flushRegion(); return }

        // a buffer the desktop is done with (a second one only when the first is still out)
        val b = bufs.firstOrNull { !it.busy } ?: (if (bufs.size < 2) newBuf(bw, bh)?.also { nb ->
            nb.stale += intArrayOf(0, 0, bw, bh); bufs += nb
        } else null) ?: return

        // the groups that changed, each drawn into its own picture
        for (key in redraw) {
            val n = cur[key] ?: continue
            val st = gs.getOrPut(key) { G() }
            val w = n.r[2] - n.r[0]; val h = n.r[3] - n.r[1]
            if (st.surf == null || st.sw < w || st.sh < h) {
                st.surf?.close()
                st.sw = ((w + 31) / 32) * 32; st.sh = ((h + 31) / 32) * 32
                st.surf = Surface.makeRasterN32Premul(st.sw, st.sh)
            }
            val gc = st.surf!!.canvas
            gc.clear(0)
            gc.save()
            gc.clipRect(Rect.makeWH(w.toFloat(), h.toFloat()))
            gc.translate((originX - n.r[0]).toFloat(), (originY - n.r[1]).toFloat())
            for (p in n.g.parts.sortedWith(compareBy({ it.order }, { it.pet }))) {
                // sparkles, notes and "z"s: only inside the floofs' room (not over the windows or the bar), even
                // right beside a floof
                // (and under a bar, a ball or a high five's sparkle too)
                if ((p.order == 3 || p.order == 1 && fxFloor > 0) && (fxCut > 0 || fxFloor > 0)) {
                    gc.save()
                    gc.clipRect(Rect.makeLTRB(-1e6f, if (fxCut > 0) (fxCut - originY).toFloat() else -1e6f, 1e6f, if (fxFloor > 0) (fxFloor - originY).toFloat() else 1e6f))
                    gc.drawPicture(p.pic)
                    gc.restore()
                } else gc.drawPicture(p.pic)
            }
            gc.restore()
            st.rect = n.r; st.paintedAt = now; st.overKey = n.overKey; st.who = whoOf(n.g)
        }
        for (key in gone) gs.remove(key)?.surf?.close()

        // overlapping pieces joined into one
        val pieces = merge(dirty)

        // catch up: what changed since these pixels were last handed over is copied from the last picture
        val from = lastBuf
        if (from != null && from !== b && b.stale.isNotEmpty()) {
            for (r in merge(b.stale)) copy(from, b, r)
        } else if (from == null && b.stale.isNotEmpty()) b.surf.canvas.clear(0)
        b.stale.clear()

        // put the pieces together from the groups' pictures
        val c = b.surf.canvas
        for (r in pieces) {
            c.save()
            c.clipRect(Rect.makeLTRB(r[0].toFloat(), r[1].toFloat(), r[2].toFloat(), r[3].toFloat()))
            c.clear(0)
            for ((key, _) in cur) {
                val st = gs[key] ?: continue
                val gr = st.rect ?: continue
                if (!overlaps(gr, r)) continue
                c.save()
                c.clipRect(Rect.makeLTRB(gr[0].toFloat(), gr[1].toFloat(), gr[2].toFloat(), gr[3].toFloat()))
                st.surf?.draw(c, gr[0], gr[1], null)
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

        // what takes clicks: the floofs themselves, as painted (a bubble or a sparkle lets clicks through)
        for (key in redraw) {
            val n = cur[key] ?: continue
            gs[key]?.clicks = clicksOf(b, n.g, originX, originY, k, n.r)
        }
        // (handed over only when it really changed, at most ten times a second unless a floof is held: a walking
        // floof's outline is a tenth of a second behind it at most)
        val all = gs.values.flatMap { it.clicks }
        val nowMs = System.currentTimeMillis()
        var newRegion: List<IntArray>? = null
        if (same(all, lastRegion)) pendingRegion = null
        else if (hold != null || nowMs - regionAt >= 100L) newRegion = all
        else pendingRegion = all
        if (newRegion != null) { lastRegion = newRegion; regions++; regionAt = nowMs; pendingRegion = null }

        for (o in bufs) if (o !== b) { o.stale += pieces; if (o.stale.size > 64) { o.stale.clear(); o.stale += intArrayOf(0, 0, bw, bh) } }
        b.busy = true
        lastBuf = b
        val damage = if (damageAll) listOf(intArrayOf(0, 0, bw, bh)) else pieces
        damageAll = false
        post {
            val sf = surface ?: return@post
            if (!on) return@post
            Wl.send(sf, 1, b.proxy, 0, 0)
            for (r in damage) {
                if (compositorV >= 4) Wl.send(sf, 9, r[0], r[1], r[2] - r[0], r[3] - r[1])
                else Wl.send(sf, 2, floor(r[0] / k).toInt(), floor(r[1] / k).toInt(), ceil((r[2] - r[0]) / k).toInt() + 1, ceil((r[3] - r[1]) / k).toInt() + 1)
            }
            if (newRegion != null) region(newRegion)
            // to be told when this picture is shown (not at all while the desktop isn't showing the layer)
            if (frameCb == null) Wl.make(sf, 3, Wl.core("wl_callback")!!, 1, null)?.let { cb ->
                frameCb = cb; frameAskedAt = System.nanoTime()
                Wl.listen(cb) { op, _ -> if (op == 0) { frameCb = null; Wl.drop(cb) } }
            }
            Wl.send(sf, 6)
        }
        if (!saidOut && cur.isNotEmpty()) { saidOut = true; Log.w("floofs out in their layer (${cur.size} groups)") }
    }

    /** Every group's kept picture let go of (a new size, a new layer). */
    private fun clearGroups() {
        for (g in gs.values) runCatching { g.surf?.close() }
        gs.clear()
    }

    /** A click area that waited its turn goes out once its turn comes, even if nothing else changed. */
    private fun flushRegion() {
        val pr = pendingRegion ?: return
        if (System.currentTimeMillis() - regionAt < 100L) return
        pendingRegion = null; lastRegion = pr; regions++; regionAt = System.currentTimeMillis()
        post { val sf = surface ?: return@post; if (on) { region(pr); Wl.send(sf, 6) } }
    }

    /** Copies one rectangle of pixels from one buffer to another (a row at a time). */
    private fun copy(from: Buf, to: Buf, r: IntArray) {
        val l = r[0].coerceIn(0, to.w); val rr = r[2].coerceIn(0, to.w)
        val t = r[1].coerceIn(0, to.h); val bb = r[3].coerceIn(0, to.h)
        if (rr <= l || bb <= t || from.w != to.w || from.h != to.h) return
        val n = (rr - l) * 4L
        val src = Pointer.nativeValue(from.mem); val dst = Pointer.nativeValue(to.mem)
        for (y in t until bb) {
            val off = y.toLong() * to.w * 4 + l * 4L
            Wl.c!!.memcpy(Pointer(dst + off), Pointer(src + off), n)
        }
        copiedRows += (bb - t)
    }

    private fun same(a: List<IntArray>, b: List<IntArray>?): Boolean {
        if (b == null || a.size != b.size) return false
        for (i in a.indices) if (!a[i].contentEquals(b[i])) return false
        return true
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

    /**
     * The parts of a group's floofs that take clicks, in points: cells of [CELL] points where a floof is drawn, row by
     * row, rows alike joined into one rectangle (a floof's outline in a dozen or so rectangles).
     */
    private fun clicksOf(b: Buf, g: WinStage.Group, ox: Int, oy: Int, k: Float, clip: IntArray): List<IntArray> {
        val out = ArrayList<IntArray>()
        val row = ByteArray(b.w * 4)
        for (p in g.parts) {
            if (p.order != 0) continue
            val l = maxOf(clip[0], floor(p.l).toInt() + ox - 2); val r = minOf(clip[2], ceil(p.r).toInt() + ox + 2)
            val t = maxOf(clip[1], floor(p.t).toInt() + oy - 2); val bt = minOf(clip[3], ceil(p.b).toInt() + oy + 2)
            if (r <= l || bt <= t) continue
            var openSpans: List<IntArray> = emptyList()
            val opened = ArrayList<IntArray>()
            var ly = (floor(t / k).toInt() / CELL) * CELL
            val end = ceil(bt / k).toInt()
            while (ly < end) {
                // the band's middle row of pixels
                val y = ((ly + CELL / 2f) * k).toInt().coerceIn(t, bt - 1)
                val spans = ArrayList<IntArray>()
                b.mem.read(y.toLong() * b.w * 4 + l * 4L, row, 0, (r - l) * 4)
                var x = 0
                while (x < r - l) {
                    if ((row[x * 4 + 3].toInt() and 0xff) >= 24) {
                        val x0 = x
                        while (x < r - l && (row[x * 4 + 3].toInt() and 0xff) >= 24) x++
                        val lx0 = (floor((l + x0) / k).toInt() / CELL) * CELL
                        val lx1 = ((ceil((l + x) / k).toInt() + CELL - 1) / CELL) * CELL
                        val prev = spans.lastOrNull()
                        if (prev != null && lx0 <= prev[1]) prev[1] = maxOf(prev[1], lx1) else spans += intArrayOf(lx0, lx1)
                    } else x++
                }
                // about the same spans as the band above (within two cells): those rectangles grow down (and a little
                // wider; a floof is round, and a few rectangles a floof are cheaper for the desktop than a staircase)
                if (opened.size == spans.size && spans.indices.all { i -> abs(openSpans[i][0] - spans[i][0]) <= 2 * CELL && abs(openSpans[i][1] - spans[i][1]) <= 2 * CELL }) {
                    for ((i, o) in opened.withIndex()) { o[3] = ly + CELL; o[0] = minOf(o[0], spans[i][0]); o[2] = maxOf(o[2], spans[i][1]) }
                } else {
                    opened.clear()
                    for (s in spans) intArrayOf(s[0], ly, s[1], ly + CELL).also { out += it; opened += it }
                    openSpans = spans
                }
                ly += CELL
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

    /**
     * Where the pointer is, in the layer's pixels: from the layer itself while it's over a floof (or holding one), from
     * Hyprland otherwise (asked on a thread of its own). Null: not on the floofs' screen.
     */
    fun pointer(probe: HyprProbe, k: Float): IntArray? {
        val mine = down || inside
        probe.cursorWanted = !mine
        if (mine) return intArrayOf(px, py, if (down) 0x100 else 0)
        return probe.lastCursor()?.let { intArrayOf((it[0] * k).roundToInt(), (it[1] * k).roundToInt(), 0) }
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
        "asked scale ${"%.2f".format(preferred)}, pointer ${pointerDev != null}, arrow ${cursorDev != null}, on screen ${!asleep}"

    /** For the build's launch check: each floof is drawn, and a click at its middle would reach it. */
    fun selfCheck(life: Life, originX: Int, originY: Int) {
        val k = pixelScale
        val region = lastRegion.orEmpty()
        var drawn = 0; var clickable = 0; var tried = 0
        val r = android.graphics.RectF()
        synchronized(paint) {
            val b = lastBuf
            for (p in life.engine.pets) {
                if (p.mode == app.thematic.engine.Mode.HIDDEN || p.vis < 0.9f) continue
                life.engine.visualBounds(p, r)
                tried++
                val x = originX + r.centerX().toInt(); val y = originY + r.centerY().toInt()
                if (region.any { q -> x / k >= q[0] && x / k < q[2] && y / k >= q[1] && y / k < q[3] }) clickable++
                if (b != null && x in 0 until b.w && y in 0 until b.h && (b.mem.getByte(y.toLong() * b.w * 4 + x * 4L + 3).toInt() and 0xff) > 0) drawn++
            }
        }
        Log.w("check: floofs' layer: ${describe()}")
        Log.w("check: a floof is drawn: $drawn of $tried; takes clicks at its middle: $clickable of $tried (${region.size} click areas)")
        val n = drawFrames.coerceAtLeast(1)
        Log.w("check: drawing the floofs takes ${"%.2f".format(drawNanos / 1e6 / n)} ms a frame ($drawFrames frames so far, " +
            "$regions click areas handed over, ${copiedRows / n} rows copied a frame)")
        for (p in life.engine.pets) Log.w("check: ${p.member.name}/${p.spot} ${p.mode} ${p.stance} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} ${p.homeId} act ${p.act}")
    }
}
