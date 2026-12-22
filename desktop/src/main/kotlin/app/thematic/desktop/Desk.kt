package app.thematic.desktop

import android.graphics.RectF
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.World
import kotlin.math.max
import kotlin.math.min

/** A rectangle in screen points (global, top-left origin, as macOS reports windows). */
data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
    val w get() = r - l
    val h get() = b - t
    fun contains(x: Float, y: Float) = x >= l && x < r && y >= t && y < b
    fun near(o: Box, slack: Float) = kotlin.math.abs(l - o.l) <= slack && kotlin.math.abs(t - o.t) <= slack &&
        kotlin.math.abs(r - o.r) <= slack && kotlin.math.abs(b - o.b) <= slack
}

/** What sits in the menu bar, or on Windows in the taskbar's tray (and its Start button, the camera floof's seat). */
enum class BarItem { BATTERY, WIFI, CLOCK, NOTIFS, START, OTHER }

data class MenuItem(val kind: BarItem, val box: Box)
data class DockIcon(val id: String, val label: String, val box: Box)
/** A window: [box] where it is (or only the part of it that may be sat on), [frame] the whole window when not all of it. */
/**
 * A window: [box] the part of its top a floof may use (with [frame] the whole window when that's less), [room] how much
 * room there is above it for a floof, in points (0: as much as one needs; less, and the floofs perched there are small).
 */
data class Win(val id: Long, val app: String, val box: Box, val frame: Box? = null, val room: Float = 0f)

/** Everything Floofs knows about one display at a moment. Points, global coordinates. */
data class Desk(
    val screen: Box,
    /** Pixels per point (2 on a Retina display). */
    val scale: Float,
    val menuBar: Float,
    /** The visible Dock, when it sits along the bottom. */
    val dock: Box?,
    val dockIcons: List<DockIcon> = emptyList(),
    val barItems: List<MenuItem> = emptyList(),
    val notch: Box? = null,
    /** Ordinary app windows on this display, front to back. */
    val windows: List<Win> = emptyList(),
    val frontApp: String? = null,
    val fullScreen: Boolean = false,
    val battery: Int? = null,
    val charging: Boolean = false,
    val online: Boolean = true,
    /**
     * Windows: no menu bar up top; the clock, battery and Wi-Fi ([barItems]) are in the taskbar along the bottom
     * ([dock], with its buttons in [dockIcons]), and the floofs who live on them sit on top of them.
     */
    val trayBelow: Boolean = false,
    /**
     * Linux: stretches of the bottom edge in front of a small dock that floats there (Xfce's): the floofs walk
     * behind it and sit on top of it ([dockIcons]), but never settle behind it, where they'd be out of sight and
     * out of reach.
     */
    val keepOut: List<Box> = emptyList(),
    /** The floor is a strip high up the screen, the windows below it (see [app.thematic.engine.World.floorUp]). */
    val floorUp: Boolean = false,
    /** The top of the floofs' own room along the bottom (points; 0: none), see [app.thematic.engine.World.roomTop]. */
    val roomTop: Float = 0f,
)

/** Turns what the Mac reports into the engine's world: pixels, relative to the display's top-left corner. */
object DeskMap {

    /**
     * Window tops worth standing on: wide enough, below the menu bar, and mostly not hidden behind other windows.
     * [headroom] (points): room a floof needs above a window top (Windows: no menu bar keeps windows down, and a
     * floof on one right at the top of the screen would lose its head).
     */
    fun shelves(d: Desk, headroom: Float = 0f): List<Win> {
        val out = ArrayList<Win>()
        val wins = d.windows
        for ((i, w) in wins.withIndex()) {
            if (w.box.w < 160f || w.box.h < 90f) continue
            if (w.box.t < d.screen.t + (if (w.room > 0f) 0f else d.menuBar + max(6f, headroom)) || w.box.t > d.screen.b - 60f) continue
            if (w.box.near(d.screen, 2f)) continue
            // how much of the top edge is covered by windows in front of it
            val y = w.box.t
            val l = max(w.box.l, d.screen.l)
            val r = min(w.box.r, d.screen.r)
            if (r - l < 160f) continue
            val cover = ArrayList<FloatArray>()
            for (j in 0 until i) {
                val f = wins[j].box
                if (f.t <= y && f.b > y && f.r > l && f.l < r) cover += floatArrayOf(max(f.l, l), min(f.r, r))
            }
            if (covered(cover) > (r - l) * 0.4f) continue
            out += w
        }
        return out
    }

    private fun covered(spans: MutableList<FloatArray>): Float {
        if (spans.isEmpty()) return 0f
        spans.sortBy { it[0] }
        var total = 0f
        var a = spans[0][0]; var b = spans[0][1]
        for (k in 1 until spans.size) {
            val s = spans[k]
            if (s[0] > b) { total += b - a; a = s[0]; b = s[1] } else b = max(b, s[1])
        }
        return total + (b - a)
    }

    fun apply(d: Desk, world: World, dpScale: Float = 1f) {
        val k = d.scale
        val ox = d.screen.l
        val oy = d.screen.t
        fun px(b: Box) = RectF((b.l - ox) * k, (b.t - oy) * k, (b.r - ox) * k, (b.b - oy) * k)
        world.width = d.screen.w * k
        world.height = d.screen.h * k
        world.dp = k * dpScale
        world.statusBarH = d.menuBar * k
        world.navBarH = d.dock?.let { max(0f, (d.screen.b - it.t) * k) } ?: 0f
        world.cutout = d.notch?.let { px(it) }
        val anchors = ArrayList<Anchor>()
        val extras = ArrayList<RectF>()
        for ((i, m) in d.barItems.withIndex()) {
            val kind = when (m.kind) {
                BarItem.BATTERY -> AnchorKind.BATTERY
                BarItem.WIFI -> AnchorKind.WIFI
                BarItem.CLOCK -> AnchorKind.CLOCK
                BarItem.NOTIFS -> AnchorKind.NOTIFS
                // no camera on a PC's screen: the camera floof keeps the Start button company instead
                BarItem.START -> AnchorKind.CAMERA
                BarItem.OTHER -> null
            }
            if (kind == null) extras += px(m.box) else anchors += Anchor("bar$i-${m.kind}", kind, px(m.box))
        }
        val dock = d.dockIcons.map { Anchor("dock:${it.id}", AnchorKind.APP_ICON, px(it.box), pkg = it.id, label = it.label) }
        world.trayBelow = d.trayBelow
        world.floorUp = d.floorUp
        world.roomTop = if (d.roomTop > 0f) (d.roomTop - oy) * k else 0f
        world.floorKeep = d.keepOut.map { floatArrayOf((it.l - ox) * k, (it.r - ox) * k) }
        world.footShift = if (d.trayBelow) DeskFeet::shift else null
        if (d.trayBelow) {
            // Windows: the tray is part of the taskbar; its clock, battery and Wi-Fi are seats like the app buttons.
            // A taskbar's icons sit inside it, a little below its top edge, unlike the Dock's: a floof on one would
            // sink into the taskbar. Each seat is the taskbar's top edge above its icon, level with the floor the
            // others stand on (a seat is its top plus 5; the floor line is 2 above the edge). Each floof's drawing
            // is then placed so its lowest edge meets the taskbar's edge exactly (DeskFeet).
            val edge = d.dock?.let { (it.t - oy) * k } ?: Float.NaN
            fun onEdge(a: Anchor): Anchor = if (edge.isNaN()) a else a.copy(rect = RectF(a.rect.left, edge - 7f * world.dp, a.rect.right, a.rect.bottom))
            world.statusAnchors = emptyList()
            world.statusExtras = emptyList()
            world.appIcons = dock.map(::onEdge) + anchors.map(::onEdge)
        } else {
            world.statusAnchors = anchors
            world.statusExtras = extras
            world.appIcons = dock
        }
        world.onHomeScreen = true
        world.knowsForeground = false
        world.hideAll = d.fullScreen
        world.landscape = false
    }

    fun shelfAnchors(d: Desk, headroom: Float = 0f): List<Anchor> {
        val k = d.scale
        return shelves(d, headroom).mapNotNull { w ->
            // only the part of the top that's on screen and not behind a window in front: its longest visible stretch
            val (l, r) = visibleTop(d, w) ?: return@mapNotNull null
            // (with the whole window, so a top that only got narrower or wider isn't taken for the window moving)
            val f = w.frame ?: w.box
            Anchor("win:${w.id}", AnchorKind.APP_ICON,
                RectF((l - d.screen.l) * k, (w.box.t - d.screen.t) * k, (r - d.screen.l) * k, (w.box.b - d.screen.t) * k),
                pkg = w.app, label = w.app,
                frame = RectF((f.l - d.screen.l) * k, (f.t - d.screen.t) * k, (f.r - d.screen.l) * k, (f.b - d.screen.t) * k),
                maxH = w.room * k)
        }
    }

    /** The longest stretch of [w]'s top edge that's on screen and not hidden behind a window in front of it. */
    private fun visibleTop(d: Desk, w: Win): Pair<Float, Float>? {
        val y = w.box.t
        val l = max(w.box.l, d.screen.l); val r = min(w.box.r, d.screen.r)
        val covers = ArrayList<FloatArray>()
        for (f in d.windows) {
            if (f === w || f.id == w.id) break // windows are front to back: only those before it are in front
            if (f.box.t <= y && f.box.b > y && f.box.r > l && f.box.l < r) covers += floatArrayOf(max(f.box.l, l), min(f.box.r, r))
        }
        covers.sortBy { it[0] }
        var best: Pair<Float, Float>? = null
        var x = l
        for (c in covers + listOf(floatArrayOf(r, r))) {
            if (c[0] - x > (best?.let { it.second - it.first } ?: 0f)) best = x to c[0]
            x = max(x, c[1])
        }
        return best?.takeIf { it.second - it.first >= 160f }
    }

    /** Whether anything the engine plans around changed (not just the windows). */
    fun sameLayout(a: Desk?, b: Desk): Boolean = a != null && a.screen == b.screen && a.scale == b.scale &&
        a.menuBar == b.menuBar && a.dock == b.dock && a.dockIcons == b.dockIcons && a.barItems == b.barItems && a.keepOut == b.keepOut &&
        a.notch == b.notch && a.fullScreen == b.fullScreen && a.trayBelow == b.trayBelow && a.floorUp == b.floorUp && a.roomTop == b.roomTop
}
