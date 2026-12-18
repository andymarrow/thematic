package app.thematic.desktop

import com.sun.jna.NativeLong
import com.sun.jna.ptr.IntByReference
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Builds a [Desk] on Linux, ten times a second, from what every Linux desktop tells X programs (the window
 * manager's EWMH properties): the main screen, the panels, the windows front to back, which one is in front and
 * whether it fills the screen; and the battery and network from the system.
 *
 * Panels are found two ways: as panel windows (Xfce, MATE, KDE on X11, Budgie) or, where the desktop draws them
 * itself and they aren't windows at all (GNOME's top bar and Ubuntu's dock, Cinnamon, KDE on Wayland), as the strips
 * along the screen's edges that windows are kept out of (the "work area").
 *
 * - A panel along the bottom only (Mint, KDE, Zorin): the floofs sit on its top edge, as on a Windows taskbar.
 * - A bar along the top (Ubuntu, Fedora, Xfce, elementary): it's a menu bar; the floofs hang from it, as on a Mac,
 *   and a dock along the bottom, if there is one, is their floor.
 * - A dock down the side (Ubuntu's): their world starts beside it, so they never walk across it.
 */
class LinuxProbe {
    private var x: XConn? = null
    private var failed = false
    private var wantAt = 0L
    private var scaleAt = 0L
    private var scale = 1f
    private var battAt = 0L
    private var batt: Pair<Int, Boolean>? = null
    private var netAt = 0L
    private var online = true
    private val kinds = HashMap<Long, Info>()
    private var lastWins: List<Win>? = null

    /** A window moved since the last look: look again soon, so whoever rides it keeps up. */
    @Volatile var moving = false
        private set

    /** What Floofs knows about the screen just now: where the floofs' world starts on it (pixels), and its scale. */
    @Volatile var origin: IntArray = intArrayOf(0, 0)
        private set
    /** A Wayland desktop, Floofs one of its X programs. */
    private val wayland = System.getenv("WAYLAND_DISPLAY").orEmpty().isNotEmpty() || System.getenv("XDG_SESSION_TYPE") == "wayland"
    @Volatile var latest: Desk? = null
        private set

    /** A window's lasting facts, read once (and again if it changes its mind). */
    private class Info(val type: Set<Long>, val cls: String, val gtk: LongArray?, val at: Long)

    private fun conn(): XConn? {
        if (x == null && !failed) {
            x = XConn.open()
            if (x == null) { failed = true; Log.w("linux: no X display ($" + "DISPLAY=${System.getenv("DISPLAY")})") }
        }
        return x
    }

    /** The desktop Linux says it's running: "GNOME", "ubuntu:GNOME", "KDE", "X-Cinnamon", "XFCE", "MATE"... */
    val desktop: String = (System.getenv("XDG_CURRENT_DESKTOP") ?: System.getenv("DESKTOP_SESSION") ?: "").uppercase()
    /** A desktop whose top bar has its clock in the middle (GNOME, Ubuntu, elementary, COSMIC). */
    private val clockInMiddle = listOf("GNOME", "UBUNTU", "PANTHEON", "COSMIC", "UNITY").any { it in desktop }

    fun read(@Suppress("UNUSED_PARAMETER") s: Display): Desk {
        val c = conn() ?: return fallback(s)
        val now = System.currentTimeMillis()
        if (now - scaleAt > 2000) { scaleAt = now; scale = scaleOf(c) }
        val k = scale
        val mon = monitor(c)
        val ml = mon[0]; val mt = mon[1]; val mr = mon[0] + mon[2]; val mb = mon[1] + mon[3]

        val cur = c.long(c.root, "_NET_CURRENT_DESKTOP") ?: 0L
        val stacking = c.longs(c.root, "_NET_CLIENT_LIST_STACKING") ?: c.longs(c.root, "_NET_CLIENT_LIST") ?: LongArray(0)
        val active = c.long(c.root, "_NET_ACTIVE_WINDOW") ?: 0L

        val dockType = c.atom("_NET_WM_WINDOW_TYPE_DOCK").toLong()
        val desktopType = c.atom("_NET_WM_WINDOW_TYPE_DESKTOP").toLong()
        val skipTypes = setOf(dockType, desktopType) + listOf(
            "_NET_WM_WINDOW_TYPE_NOTIFICATION", "_NET_WM_WINDOW_TYPE_TOOLTIP", "_NET_WM_WINDOW_TYPE_SPLASH",
            "_NET_WM_WINDOW_TYPE_DROPDOWN_MENU", "_NET_WM_WINDOW_TYPE_POPUP_MENU", "_NET_WM_WINDOW_TYPE_MENU",
            "_NET_WM_WINDOW_TYPE_COMBO", "_NET_WM_WINDOW_TYPE_DND",
        ).map { c.atom(it).toLong() }
        val hidden = c.atom("_NET_WM_STATE_HIDDEN").toLong()
        val full = c.atom("_NET_WM_STATE_FULLSCREEN").toLong()

        // panels drawn as windows of their own
        var topPx = 0; var bottomBox: IntArray? = null; var leftPx = 0; var rightPx = 0
        val wins = ArrayList<Win>()
        var fullScreen = false
        var frontApp: String? = null
        val icons = ArrayList<DockIcon>()
        val seen = HashSet<Long>()
        var bottomFrame = 0L
        var frontBox: LinuxStage.Front? = null
        // a panel window: along which edge, and how far in (pixels)
        fun panel(l: Int, t: Int, r: Int, b: Int, frame: Long = 0L) {
            val w = r - l; val h = b - t
            if (w < 8 || h < 8 || r <= ml || l >= mr || b <= mt || t >= mb) return
            when {
                w >= h * 2 && t <= mt + 2 && b < mt + mon[3] / 4 -> topPx = max(topPx, b - mt)
                // along the bottom: the widest one (a panel across the screen, rather than a small dock over it)
                w >= h * 2 && b >= mb - 2 && t > mb - mon[3] / 4 ->
                    if (bottomBox.let { o -> o == null || r - l > o[2] - o[0] }) { bottomBox = intArrayOf(l, t, r, mb); bottomFrame = frame }
                h >= w * 2 && l <= ml + 2 && r < ml + mon[2] / 4 -> leftPx = max(leftPx, r - ml)
                h >= w * 2 && r >= mr - 2 && l > mr - mon[2] / 4 -> rightPx = max(rightPx, mr - l)
            }
        }
        // front to back
        for (i in stacking.indices.reversed()) {
            val id = stacking[i]
            seen += id
            val w = NativeLong(id)
            val info = kinds[id]?.takeIf { now - it.at < 5000 } ?: Info(
                c.atomSet(w, "_NET_WM_WINDOW_TYPE"),
                c.text(w, "WM_CLASS", 512)?.split('\u0000')?.lastOrNull { it.isNotBlank() }.orEmpty(),
                c.longs(w, "_GTK_FRAME_EXTENTS", 4)?.takeIf { it.size == 4 },
                now,
            ).also { kinds[id] = it }
            val g = c.rootGeometry(w) ?: continue
            if (dockType in info.type) { panel(g[0], g[1], g[0] + g[2], g[1] + g[3], c.topLevel(w).toLong()); continue }
            if (info.type.any { it in skipTypes }) continue
            val desk = c.long(w, "_NET_WM_DESKTOP")
            if (desk != null && desk != cur && desk != 0xFFFFFFFFL) continue
            val state = c.atomSet(w, "_NET_WM_STATE")
            if (hidden in state) continue
            // the window's frame (its title bar and borders) around it; or, for a window that draws its own frame and
            // shadow (GTK apps), the part inside the shadow
            var l = g[0]; var t = g[1]; var r = g[0] + g[2]; var b = g[1] + g[3]
            val fe = c.longs(w, "_NET_FRAME_EXTENTS", 4)
            if (fe != null && fe.size == 4) { l -= fe[0].toInt(); r += fe[1].toInt(); t -= fe[2].toInt(); b += fe[3].toInt() }
            info.gtk?.let { e -> l += e[0].toInt(); r -= e[1].toInt(); t += e[2].toInt(); b -= e[3].toInt() }
            if (r - l < 40 || b - t < 40) continue
            if (id == active) {
                frontApp = info.cls.ifBlank { null }
                // a window that says it fills the screen, or one that covers it with no frame (a game, a film)
                fullScreen = full in state || (l <= ml && t <= mt && r >= mr && b >= mb && (fe == null || fe.all { it == 0L }))
                // its title bar: the frame's top (or, drawn by the app itself, its top 46 points)
                val bar = maxOf(fe?.getOrNull(2)?.toInt() ?: 0, (40 * k).roundToInt())
                // under Wayland the X stacking of the floofs' windows means nothing (the desktop keeps them above
                // every window): a hanger over the title bar is left out rather than stepped behind it
                frontBox = LinuxStage.Front(if (wayland) 0L else c.topLevel(w).toLong(), l, t, r, t + bar)
            }
            // where its button is on the panel (panels that say so: Xfce, MATE, KDE on X11, Cinnamon)
            c.longs(w, "_NET_WM_ICON_GEOMETRY", 4)?.takeIf { it.size == 4 && it[2] > 4 && it[3] > 4 }?.let { ig ->
                val box = Box(ig[0] / k, ig[1] / k, (ig[0] + ig[2]) / k, (ig[1] + ig[3]) / k)
                if (icons.none { it.box == box }) icons += DockIcon("x:${info.cls.ifBlank { id.toString() }}", info.cls, box)
            }
            wins += Win(id, info.cls, Box(l / k, t / k, r / k, b / k))
        }
        if (kinds.size > seen.size + 64) kinds.keys.retainAll(seen)

        // KDE and GNOME on Wayland: the desktop's helper says where every window is (Floofs, an X program there, sees
        // only the other X programs' windows); its coordinates scale to X's pixels by the screen's size in each
        val help = LinuxHelpers.latest
        if (help != null) {
            val f = help.screen?.let { sc -> X.lib.XDisplayWidth(c.d, c.screen) / sc.w } ?: 1f
            fun px(v: Float) = (v * f).roundToInt()
            wins.clear(); icons.clear(); frontApp = null; fullScreen = false; frontBox = null
            for (w in help.windows.asReversed()) {
                val l = px(w.box.l); val t = px(w.box.t); val r = px(w.box.r); val b = px(w.box.b)
                if (w.dock) { panel(l, t, r, b); continue }
                if (w.min || !w.here || r - l < 40 || b - t < 40) continue
                if (w.front) {
                    frontApp = w.cls.ifBlank { null }
                    fullScreen = w.full || (l <= ml && t <= mt && r >= mr && b >= mb)
                    // not an X window: floofs over its title bar are left out rather than stacked behind it
                    frontBox = LinuxStage.Front(0L, l, t, r, t + (46 * k).roundToInt())
                }
                wins += Win(w.id.hashCode().toLong(), w.cls, Box(l / k, t / k, r / k, b / k))
            }
        }

        // panels the desktop draws itself: the strips windows are kept out of
        var gapBottom = 0
        work(c, cur, mon)?.let { wa ->
            val gt = wa[1] - mt; val gb = mb - (wa[1] + wa[3]); val gl = wa[0] - ml; val gr = mr - (wa[0] + wa[2])
            if (gt in 1 until mon[3] / 4) topPx = max(topPx, gt)
            if (gb in 1 until mon[3] / 4) gapBottom = gb
            if (gb in 1 until mon[3] / 4 && bottomBox == null) bottomBox = intArrayOf(ml, mb - gb, mr, mb)
            if (gl in 1 until mon[2] / 4) leftPx = max(leftPx, gl)
            if (gr in 1 until mon[2] / 4) rightPx = max(rightPx, gr)
        }
        // a small dock that windows may go under (it hides and shows itself, like Xfce's): not the floofs' floor
        // (they'd stand in the air beside it); the floor is the screen's edge, and the floofs go under the dock
        // when it shows
        val floating = ArrayList<LinuxStage.Dock>()
        bottomBox?.let { bb ->
            if (bb[2] - bb[0] < mon[2] * 0.6f && gapBottom < (bb[3] - bb[1]) / 2) {
                floating += LinuxStage.Dock(bottomFrame, bb[0], bb[1], bb[2], bb[3])
                bottomBox = null
            }
        }
        // GNOME, its helper not running yet: its top bar hides while a window fills the screen
        if (LinuxHelpers.topBarHidden && topPx > 0) fullScreen = true
        LinuxStage.docks = floating
        LinuxStage.front = if (fullScreen) null else frontBox

        // the floofs' world: the screen beside any side dock
        val sl = ml + leftPx; val sr = mr - rightPx
        origin = intArrayOf(sl, mt)
        LinuxStage.spill = intArrayOf(leftPx, rightPx)
        LinuxStage.barCut = if (topPx > 0) mt + topPx else 0
        val screen = Box(sl / k, mt / k, sr / k, mb / k)
        val top = topPx / k
        val bottom = bottomBox?.let { Box(max(it[0], sl) / k, it[1] / k, min(it[2], sr) / k, it[3] / k) }?.takeIf { it.w > 40f }
        // no bar along the top (a panel along the bottom, or none at all): nothing up there to hang from; the floofs
        // sit on the panel, or on the screen's bottom edge. The same on GNOME until its helper runs: a window filling
        // the screen there has its buttons right under the bar, where the floofs would hang, and Floofs can't see it
        val blind = LinuxHelpers.blind
        val below = top <= 0f || blind

        if (now - battAt > 20_000) { battAt = now; batt = battery() }
        if (now - netAt > 5_000) { netAt = now; online = online() }

        val items = ArrayList<MenuItem>()
        if (top > 0f && !blind) {
            val h = top
            // a bar this thin has no room to nap on (a floof there would lose its ears off the top of the screen):
            // the floofs who live by its clock, Wi-Fi and battery hang under them instead
            items += MenuItem(BarItem.OTHER, Box(screen.l, screen.t, screen.r, screen.t + h))
            if (clockInMiddle) {
                val cx = (ml + mon[2] / 2f) / k
                items += MenuItem(BarItem.CLOCK, Box(cx - h * 2.1f, screen.t, cx + h * 2.1f, screen.t + h))
                // the system menu at the right end: Wi-Fi, sound, battery, the power button
                val r = mr / k - h * 0.35f
                items += MenuItem(BarItem.WIFI, Box(r - h * 3.1f, screen.t, r - h * 2.4f, screen.t + h))
                if (batt != null) items += MenuItem(BarItem.BATTERY, Box(r - h * 1.6f, screen.t, r - h * 0.9f, screen.t + h))
            } else {
                val r = mr / k - h * 0.2f
                items += MenuItem(BarItem.CLOCK, Box(r - h * 3f, screen.t, r, screen.t + h))
                items += MenuItem(BarItem.WIFI, Box(r - h * 4.1f, screen.t, r - h * 3.3f, screen.t + h))
                if (batt != null) items += MenuItem(BarItem.BATTERY, Box(r - h * 5.1f, screen.t, r - h * 4.3f, screen.t + h))
            }
        } else if (bottom != null && bottom.w > screen.w * 0.6f) {
            // a panel across the bottom: the menu button at its start, the clock at its end, the tray beside it
            val h = bottom.h
            val r = bottom.r - h * 0.2f
            items += MenuItem(BarItem.CLOCK, Box(r - h * 1.8f, bottom.t, r, bottom.b))
            if (batt != null) items += MenuItem(BarItem.BATTERY, Box(r - h * 2.7f, bottom.t, r - h * 2.0f, bottom.b))
            items += MenuItem(BarItem.WIFI, Box(r - h * 3.5f, bottom.t, r - h * 2.8f, bottom.b))
            items += MenuItem(BarItem.START, Box(bottom.l + h * 0.1f, bottom.t, bottom.l + h * 0.9f, bottom.b))
        }

        moving = lastWins != null && wins != lastWins && wins.size == lastWins?.size
        lastWins = wins

        // a small dock floating over the bottom edge: seats along its top, like the Mac's Dock (one per icon's
        // width), and the floor in front of it kept clear
        val seats = ArrayList<DockIcon>(); val keepOut = ArrayList<Box>()
        for ((i, f) in floating.withIndex()) {
            val b = Box(max(f.l, sl) / k, f.t / k, min(f.r, sr) / k, f.b / k)
            if (b.w < 40f) continue
            keepOut += b
            val n = (b.w / b.h).toInt().coerceIn(1, 12)
            val w = b.w / n
            for (j in 0 until n) seats += DockIcon("float$i-$j", "", Box(b.l + j * w, b.t, b.l + (j + 1) * w, b.b))
        }
        val d = Desk(
            screen = screen, scale = k,
            keepOut = keepOut,
            menuBar = top,
            // no panel along the bottom: keep the floor a point up from the edge
            dock = bottom ?: Box(screen.l, screen.b - 1f, screen.r, screen.b),
            dockIcons = if (bottom != null) icons.filter { bottom.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) && it.box.w < bottom.w / 2 }
                else seats,
            barItems = items,
            windows = wins,
            frontApp = frontApp,
            fullScreen = fullScreen,
            battery = batt?.first, charging = batt?.second ?: false,
            online = online,
            trayBelow = below,
        )
        latest = d
        return d
    }

    /** No X display (or no Linux): an empty screen, so nothing breaks. */
    private fun fallback(s: Display): Desk = Desk(screen = s.box, scale = s.scale, menuBar = 0f, dock = null)

    /** The main screen: left, top, width, height in pixels. */
    private fun monitor(c: XConn): IntArray {
        X.randr?.let { rr ->
            runCatching {
                val n = IntByReference()
                val p = rr.XRRGetMonitors(c.d, c.root, 1, n)
                if (p != null) try {
                    // XRRMonitorInfo, 56 bytes: name 0, primary 8, automatic 12, noutput 16, x 20, y 24, width 28, height 32
                    var best: IntArray? = null
                    for (i in 0 until n.value) {
                        val o = i * 56L
                        val m = intArrayOf(p.getInt(o + 20), p.getInt(o + 24), p.getInt(o + 28), p.getInt(o + 32))
                        if (p.getInt(o + 8) != 0) return m
                        if (best == null || (m[0] == 0 && m[1] == 0)) best = m
                    }
                    best?.let { return it }
                } finally { rr.XRRFreeMonitors(p) }
            }
        }
        return intArrayOf(0, 0, X.lib.XDisplayWidth(c.d, c.screen), X.lib.XDisplayHeight(c.d, c.screen))
    }

    /** The part of the main screen windows may use: left, top, width, height (GNOME and Cinnamon say it per screen). */
    private fun work(c: XConn, cur: Long, mon: IntArray): IntArray? {
        c.longs(c.root, "_GTK_WORKAREAS_D$cur")?.let { a ->
            for (i in 0 until a.size / 4) {
                val r = intArrayOf(a[i * 4].toInt(), a[i * 4 + 1].toInt(), a[i * 4 + 2].toInt(), a[i * 4 + 3].toInt())
                if (r[0] >= mon[0] && r[1] >= mon[1] && r[0] + r[2] <= mon[0] + mon[2] && r[1] + r[3] <= mon[1] + mon[3]) return r
            }
        }
        val a = c.longs(c.root, "_NET_WORKAREA") ?: return null
        val i = cur.toInt().coerceIn(0, (a.size / 4 - 1).coerceAtLeast(0))
        if (a.size < i * 4 + 4) return null
        // one rectangle for all the screens together: the part of it on the main screen
        val l = max(a[i * 4].toInt(), mon[0]); val t = max(a[i * 4 + 1].toInt(), mon[1])
        val r = min((a[i * 4] + a[i * 4 + 2]).toInt(), mon[0] + mon[2]); val b = min((a[i * 4 + 1] + a[i * 4 + 3]).toInt(), mon[1] + mon[3])
        return if (r > l && b > t) intArrayOf(l, t, r - l, b - t) else null
    }

    companion object {
        /**
         * Pixels per point, the way the desktop tells programs: its window scale (GNOME, Cinnamon and Xfce say it in
         * their settings for programs), or its text size for X programs (Xft.dpi: 96 is 1x, 144 is 1.5x, 192 is 2x;
         * KDE says it this way) without GNOME's "large text" on top, or GDK_SCALE if someone set it; at least 1.
         */
        internal fun scaleOf(c: XConn): Float {
            val xs = c.xsettings()
            val ws = (xs["Gdk/WindowScalingFactor"] as? Int)?.toFloat() ?: 0f
            val res = c.text(c.root, "RESOURCE_MANAGER", 1 shl 20, '\n').orEmpty()
            val dpi = res.lineSequence().firstOrNull { it.startsWith("Xft.dpi:") }?.substringAfter(':')?.trim()?.toFloatOrNull()
                ?: (xs["Xft/DPI"] as? Int)?.takeIf { it > 0 }?.let { it / 1024f } ?: 0f
            val text = (xs["Gdk/UnscaledDPI"] as? Int)?.takeIf { it > 0 }?.let { it / 1024f / 96f }?.takeIf { it in 0.5f..3f } ?: 1f
            val gdk = System.getenv("GDK_SCALE")?.toFloatOrNull() ?: 0f
            val fromDpi = if (dpi >= 72f) ((dpi / text / 96f) * 4f).roundToInt() / 4f else 0f
            return maxOf(ws, fromDpi, gdk, 1f).coerceAtMost(4f)
        }

        /** The battery, if this computer has one: its level and whether it's plugged in. */
        fun battery(): Pair<Int, Boolean>? = runCatching {
            val all = File("/sys/class/power_supply").listFiles().orEmpty()
            fun read(f: File, n: String) = runCatching { File(f, n).readText().trim() }.getOrNull()
            // the computer's own (a wireless mouse's or headset's battery says "Device")
            val bats = all.filter { read(it, "type") == "Battery" && read(it, "scope") != "Device" && read(it, "present") != "0" }
            if (bats.isEmpty()) return@runCatching null
            val levels = bats.mapNotNull { read(it, "capacity")?.toIntOrNull() }
            if (levels.isEmpty()) return@runCatching null
            val mains = all.filter { read(it, "type") == "Mains" || read(it, "type") == "USB" }.any { read(it, "online") == "1" }
            val charging = mains || bats.any { read(it, "status") == "Charging" }
            levels.average().roundToInt().coerceIn(0, 100) to charging
        }.getOrNull()

        /** Connected: the system has a way out (a default route). */
        fun online(): Boolean = runCatching {
            File("/proc/net/route").readLines().drop(1).any { it.split(Regex("\\s+")).getOrNull(1) == "00000000" } ||
                File("/proc/net/ipv6_route").readLines().any { it.startsWith("00000000000000000000000000000000 00") && !it.trimEnd().endsWith(" lo") }
        }.getOrDefault(true)
    }
}
