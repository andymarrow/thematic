package app.thematic.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Builds a [Desk] on Hyprland from what Hyprland says (see [Hypr]): the screen the floofs live on, its bar (Waybar or
 * another, a layer of its own along an edge), the windows on the workspace being looked at, front to back, and the
 * layers that open over everything for a moment (notifications, launchers), which the floofs step aside under.
 *
 * Points here are Hyprland's own (layout points), counted from the screen's top-left corner; the floofs' layer is
 * drawn at the screen's scale, so a point is [Desk.scale] of its pixels.
 */
class HyprProbe(
    private val ask: (String) -> String? = { Hypr.ask(it) },
    /** How tall the floofs' own room is now, in points (0: none; see [WlStage.askRoom]). */
    private val ownRoom: () -> Int = { WlStage.room },
    /** The floofs' room is along the top, under the bar (not along the bottom). */
    private val ownRoomAtTop: () -> Boolean = { WlStage.roomAtTop },
    /** Omarchy's Notch plugin, when its bar is there (see [HyprNotch]). */
    private val notch: HyprNotch = HyprNotch(),
    /** niri's overview is open: the floofs step out of sight, as for a window filling the screen. */
    private val covered: () -> Boolean = { Niri.overview },
    /** Room a floof needs above a window top to sit on it, in points (the engine's own, by the floofs' size). */
    private val seatRoom: () -> Float = { 72f },
) {
    /** The screen the floofs live on. [w], [h]: its size in points. */
    class Mon(val id: Int, val name: String, val x: Float, val y: Float, val w: Float, val h: Float, val scale: Float,
              val ws: Int, val special: Int, val reserved: IntArray, val wsName: String = "", val specialName: String = "")

    @Volatile var latest: Desk? = null
        private set
    @Volatile var monitor: Mon? = null
        private set
    /** Where the floofs' world starts on the screen, in its pixels (beside a bar down the side). */
    @Volatile var origin: IntArray = intArrayOf(0, 0)
        private set
    /** A floating window moved since the last look: look again soon, so whoever rides it keeps up. */
    @Volatile var moving = false
        private set
    /** The Floofs window is floating (niri opens it so: it's then made resizable again). */
    @Volatile var ownFloats = false
        private set
    /** The Floofs window can't change its size yet (niri, while it opens): it's put in its place once it can. */
    @Volatile var ownSizeLocked = false
    /** Floating windows are out (Hyprland doesn't say when one is dragged: they're looked at more often). */
    @Volatile var floating = false
        private set
    /** Layers open over everything (a notification, a launcher), in the screen's pixels: the floofs step aside under them. */
    @Volatile var popups: List<IntArray> = emptyList()
        private set
    /** The bar's lower edge along the top, in the screen's pixels (0: none): floofs hanging from it start below it. */
    @Volatile var barCut = 0
        private set
    /** A bar opened after the floofs' room, and Hyprland put the room between it and the screen's edge: made anew. */
    @Volatile var roomMisplaced = false
        private set
    /**
     * A dock has the bottom edge (Omarchy 4's: the pointer there brings it back, and a room there would push it up):
     * the floofs keep no room then. They stand along the bottom over the windows, as on a Mac, and can be put anywhere.
     */
    @Volatile var dockBelow = false
        private set
    /** The top of the floofs' room, in the screen's pixels (0: none): sparkles end there. */
    @Volatile var fxCut = 0
        private set
    /** The floor of the floofs' room when it is high up the screen, in its pixels (0: none): sparkles end there too. */
    @Volatile var fxFloor = 0
        private set
    private var dockSeenAt = 0L
    /** X programs draw at the screen's own pixels here (Omarchy's choice): the Floofs window is scaled by Floofs. */
    @Volatile var xZero = false
        private set

    private var mons: JSONArray? = null
    private var layers: JSONObject? = null
    private var monAt = 0L
    private var layersAt = 0L
    private var optAt = 0L
    private var battAt = 0L
    private var batt: Pair<Int, Boolean>? = null
    private var notchBolt = false
    private var cornersWere = 0
    private var netAt = 0L
    private var online = true
    @Volatile private var stale = true
    private var lastFloating: List<Win>? = null
    private val floated = HashSet<String>()
    private var bar: BarLayout? = null
    private var lastSeats: String? = null
    private var lastPerches = ""
    private var lastDockRow = ""
    private var dockSettings: OmarchyDock.Settings? = null
    private var dockSetAt = 0L
    private var lastClients: JSONArray? = null
    private var clientsAt = 0L
    private var movingUntil = 0L

    private companion object { const val NONE = -99_999 }

    /** The window is on the special workspace (the scratchpad) open over this screen: by its number, or its name. */
    private fun inSpecial(c: JSONObject, m: Mon): Boolean {
        val wo = c.optJSONObject("workspace") ?: return false
        if (m.special != 0 && wo.optInt("id", Int.MIN_VALUE) == m.special) return true
        return m.specialName.isNotEmpty() && wo.optString("name") == m.specialName
    }
    /** The Floofs window's process (this one). */
    internal var ourPid = ProcessHandle.current().pid()
    private var barAt = 0L

    private fun array(what: String): JSONArray? = ask("j/$what")?.trim()?.takeIf { it.startsWith("[") }?.let { runCatching { JSONArray(it) }.getOrNull() }
    private fun obj(what: String): JSONObject? = ask("j/$what")?.trim()?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun dispatch(args: String): Boolean = ask("dispatch $args")?.trim() == "ok"

    /** Something changed (an announcement from Hyprland): the screens and layers are read again at the next look. */
    fun poke() { stale = true }

    /** Hyprland's announcements that change what the floofs see. */
    fun matters(event: String): Boolean = event.startsWith("openwindow") || event.startsWith("closewindow") ||
        event.startsWith("movewindow") || event.startsWith("workspace") || event.startsWith("focusedmon") ||
        event.startsWith("fullscreen") || event.startsWith("changefloatingmode") || event.startsWith("openlayer") ||
        event.startsWith("closelayer") || event.startsWith("monitor") || event.startsWith("activespecial") ||
        event.startsWith("activewindow") || event.startsWith("moveworkspace") || event.startsWith("pin") ||
        event.startsWith("minimized") || event.startsWith("togglegroup") || event.startsWith("configreloaded") ||
        event.startsWith("workspacev2")

    fun read(@Suppress("UNUSED_PARAMETER") s: Display): Desk {
        val now = System.currentTimeMillis()
        val fresh = stale
        stale = false
        if (fresh || mons == null || now - monAt > 2000) { array("monitors")?.let { mons = it }; monAt = now }
        if (fresh || layers == null || now - layersAt > 1500) { obj("layers")?.let { layers = it }; layersAt = now }
        if (now - optAt > 10_000) {
            optAt = now
            obj("getoption xwayland:force_zero_scaling")?.let { o -> xZero = o.optInt("int", 0) != 0 || o.optBoolean("bool", false) }
        }
        val m = pick(mons) ?: return latest ?: Desk(screen = Box(0f, 0f, 1280f, 800f), scale = 1f, menuBar = 0f, dock = null)
        monitor = m
        val k = m.scale
        // no answer in time (Hyprland busy for a moment): the windows are where they were, not gone. While a window
        // is dragged (looked at every frame) only it is asked about, the full list a few times a second
        val clients = (if (now < movingUntil && now - clientsAt < 250L) lastClients?.let { withActive(it) } else null)
            ?: array("clients")?.also { lastClients = it; clientsAt = now }
            ?: lastClients ?: return latest ?: Desk(screen = Box(0f, 0f, m.w, m.h), scale = k, menuBar = 0f, dock = null)

        // the floofs' own room (along the bottom, or along the top under the bar), where Hyprland put it: the other
        // layers go around it
        val own = ownRoom()
        val roomOn = own > 0
        val ownTop = roomOn && ownRoomAtTop()
        val mine = layers?.optJSONObject(m.name)?.optJSONObject("levels")
        var roomBox: Box? = null
        if (roomOn) for (level in listOf("1", "2", "3")) {
            val a = mine?.optJSONArray(level) ?: continue
            for (i in 0 until a.length()) {
                val l = a.optJSONObject(i) ?: continue
                if (l.optString("namespace") != WlStage.NAMESPACE + "-room") continue
                val y = l.optDouble("y", 0.0).toFloat() - m.y
                roomBox = Box(0f, y, m.w, y + l.optDouble("h", 0.0).toFloat())
            }
        }
        // where bars along the top and the bottom end up: at the screen's edges, or past the room when the room is
        // at that edge (a bar that opened after it)
        val topEdge = roomBox?.takeIf { ownTop && it.t <= 2f }?.b ?: 0f
        val floorEdge = roomBox?.takeIf { !ownTop && it.b >= m.h - 2f }?.t ?: m.h

        // the bars: layers along an edge (Waybar and the like), a dock, and what opens over everything
        var top = 0f; var bottom: Box? = null; var left = 0f; var right = 0f
        var barH = 0f
        var dockHere = false
        var dockLayer: Box? = null; var dockNs = ""
        var notchBar = false
        var notchY = 0f
        var notchH = 0f
        val over = ArrayList<IntArray>()
        for (level in listOf("1", "2", "3")) {
            val a = mine?.optJSONArray(level) ?: continue
            for (i in 0 until a.length()) {
                val l = a.optJSONObject(i) ?: continue
                val ns = l.optString("namespace")
                if (ns.startsWith(WlStage.NAMESPACE)) continue
                val x = l.optDouble("x", 0.0).toFloat() - m.x; val y = l.optDouble("y", 0.0).toFloat() - m.y
                val w = l.optDouble("w", 0.0).toFloat(); val h = l.optDouble("h", 0.0).toFloat()
                if (w < 4f || h < 4f) continue
                // the Notch plugin's bar (as tall as the open notch while it's open: its own files say the rest)
                if (ns == HyprNotch.NAMESPACE) { if (y + h > 2f) { notchBar = true; notchY = y; notchH = y + h }; continue }
                // a dock (Omarchy 4's) keeps no room of its own and reaches high above its icons for its menus: not
                // something open over the floofs. Along the bottom, the bottom edge is its own (pushing the pointer
                // there brings it back): the floofs' room goes along the top, under the bar, instead. (Not a layer
                // of a dock's that covers the screen for a moment: Omarchy 4's grid of apps, its move preview.)
                if (ns.contains("dock", ignoreCase = true) && (ns == "omarchy-dock" || h < m.h * 0.5f)) {
                    // (along the bottom: wider than tall, reaching the bottom edge; one down a side leaves it alone)
                    if (w >= m.w * 0.1f && w > h && y + h >= floorEdge - 24f - (if (roomOn && !ownTop) own else 0)) {
                        dockHere = true
                        if (dockLayer == null) { dockLayer = Box(x, y, x + w, y + h); dockNs = ns }
                    }
                    continue
                }
                // see-through right now (faded out): nothing
                if (l.has("alpha") && l.optDouble("alpha", 1.0) <= 0.01) continue
                val barLike = ns.contains("bar", ignoreCase = true) || ns.contains("panel", ignoreCase = true)
                when {
                    // along the top or the bottom, across most of the screen: a bar (it may float a little off the edge)
                    w >= m.w * 0.45f && h <= max(64f, m.h * 0.12f) && y <= topEdge + 24f && level != "3" -> { top = max(top, y + h); barH = max(barH, h) }
                    w >= m.w * 0.45f && h <= max(64f, m.h * 0.12f) && y + h >= floorEdge - 24f && level != "3" ->
                        if (bottom == null || w > bottom.w) bottom = Box(x, y, x + w, y + h)
                    // down a side
                    h >= m.h * 0.45f && w <= max(80f, m.w * 0.1f) && x <= 24f && level != "3" && barLike -> left = max(left, x + w)
                    h >= m.h * 0.45f && w <= max(80f, m.w * 0.1f) && x + w >= m.w - 24f && level != "3" && barLike -> right = max(right, m.w - x)
                    // a notification, a launcher, a menu of the desktop's own, open over the screen. Not one that
                    // spans most of the screen's height or width: that's a place things appear in (Omarchy 4's
                    // column for its notifications, always there, see-through but for the cards), or one that dims
                    // everything anyway (a screenshot's selection)
                    level != "1" && w < m.w * 0.8f && h < m.h * 0.8f ->
                        over += intArrayOf(((x) * k).toInt(), ((y) * k).toInt(), ((x + w) * k).roundToInt() + 1, ((y + h) * k).roundToInt() + 1)
                }
            }
        }
        // the room Hyprland keeps for the bars is exact (their own height and margins): it wins over the layers'
        // outlines, which may hold more than the bar (a shadow, a backdrop). (It holds the floofs' room too: along
        // the top that is taken off; along the bottom the bar's outline is used.)
        val rt = m.reserved.getOrElse(1) { 0 } - (if (ownTop) own else 0); val rb = m.reserved.getOrElse(3) { 0 }
        if (rt in 8..(m.h * 0.15f).toInt() && topEdge == 0f) top = rt.toFloat()
        var shows: HyprNotch.Shows? = null
        if (notchBar) {
            // the Notch: its closed height (it keeps none in its "full screen" mode), and the notch while open (or
            // showing a toast) is over whatever's under it, like a notification; so is a corner while it's open
            notch.refresh(now)
            top = max(top, notch.height); barH = notch.height
            val names = (0 until (mons?.length() ?: 0)).mapNotNull { mons?.optJSONObject(it)?.optString("name") }
            val sh = HyprNotch.Shows(batt != null, batt != null && notchBolt, notch.cornersOn(m.name, names)) { wsDots(m) }
            shows = sh
            val corners = notch.cornersOpen(m.w, notchH, lastCursor(), sh, now)
            if (corners.size != cornersWere) { cornersWere = corners.size; Log.w("notch: ${corners.size} corner(s) open (pointer ${lastCursor()?.toList()}, layer $notchH)") }
            val boxes = listOfNotNull(notch.open(m.w)) + corners
            for (b in boxes) over += intArrayOf((b[0] * k).toInt(), (b[1] * k).toInt(), (b[2] * k).roundToInt() + 1, (b[3] * k).roundToInt() + 1)
        }
        if (!roomOn && rb in 8..(m.h * 0.15f).toInt()) bottom = Box(0f, m.h - rb, m.w, m.h)
        popups = over
        // a bar that opened after the room went to the edge, with the room between it and the windows: made again
        roomMisplaced = roomBox != null && (if (ownTop) (topEdge > 0f && top > topEdge + 2f) || (notchBar && notchY > 2f && notchY >= roomBox.b - 2f)
            else bottom != null && bottom.b <= roomBox.t + 2f)
        if (dockHere) dockSeenAt = now
        // (until a minute after it was last seen: one that hides itself now and then doesn't make the room come and go)
        dockBelow = dockSeenAt > 0L && now - dockSeenAt < 60_000L

        // the windows on the workspace being looked at (and the special one, if it's open over it), front to back
        val wins = ArrayList<Pair<Win, Int>>()
        var fullScreen = false
        var frontApp: String? = null
        val shown = ArrayList<JSONObject>()
        for (i in 0 until clients.length()) {
            val c = clients.optJSONObject(i) ?: continue
            if (!c.optBoolean("mapped", true) || c.optBoolean("hidden", false)) continue
            val wo = c.optJSONObject("workspace")
            val ws = wo?.optInt("id", Int.MIN_VALUE) ?: Int.MIN_VALUE
            val wn = wo?.optString("name").orEmpty()
            val here = ws == m.ws || (wn.isNotEmpty() && wn == m.wsName) || inSpecial(c, m) ||
                (c.optBoolean("pinned") && c.optInt("monitor", -1) == m.id)
            if (!here) continue
            shown += c
        }
        val keep = dockRow(dockLayer, dockNs, clients, m, now)
        fun boxOf(c: JSONObject): Box? {
            val at = c.optJSONArray("at") ?: return null; val sz = c.optJSONArray("size") ?: return null
            val l = at.optDouble(0, 0.0).toFloat() - m.x; val t = at.optDouble(1, 0.0).toFloat() - m.y
            return Box(l, t, l + sz.optDouble(0, 0.0).toFloat(), t + sz.optDouble(1, 0.0).toFloat())
        }
        fun full(c: JSONObject): Boolean = when (val f = c.opt("fullscreen")) {
            is Boolean -> f
            is Number -> f.toInt() >= 2
            else -> false
        }
        // in front: a window filling the screen, then the special workspace's, the pinned ones, the floating ones
        // (the one used last first), then the tiles (side by side: their order doesn't matter)
        val ordered = shown.sortedWith(compareBy<JSONObject>(
            { if (full(it)) 0 else 1 },
            { if (inSpecial(it, m)) 0 else 1 },
            { if (it.optBoolean("pinned")) 0 else 1 },
            { if (it.optBoolean("floating")) 0 else 1 },
            { it.optInt("focusHistoryID", 99) },
        ))
        val tiles = ArrayList<Box>()
        val ours = HashSet<Long>()
        var inUse = Long.MIN_VALUE
        for (c in ordered) {
            val b = boxOf(c) ?: continue
            if (b.w < 40f || b.h < 40f) continue
            if (full(c)) fullScreen = true
            if (c.optInt("focusHistoryID", 99) == 0) frontApp = c.optString("class").ifBlank { null }
            if (!c.optBoolean("floating")) tiles += b
            val id = c.optString("address").removePrefix("0x").toLongOrNull(16) ?: c.optString("address").hashCode().toLong()
            if (c.optLong("pid", -1L) == ourPid) ours += id
            if (c.optInt("focusHistoryID", 99) == 0) inUse = id
            wins += Win(id, c.optString("class").ifBlank { c.optString("initialClass") }, b) to (if (c.optBoolean("floating")) 1 else 0)
        }
        // somewhere to sit: a floating window with nothing but the desktop above it. Never a tile (right under the bar
        // or under another tile: a floof there would cover its tabs or another's last lines), nor a floating window
        // over the tiles (the room above it is someone's work). The Floofs window (the floofs' own) where it has only
        // the desktop above it, and anywhere along its top while it's the window in use (gone back to a tile, the
        // floofs on it hop down). Only the part of a top that no window in front of it covers, nor reaches over the
        // room above it (a floof there would be drawn over that window). The room above: as tall as a floof needs.
        val clear = max(64f, seatRoom())
        val seats = wins.withIndex().mapNotNull { (i, wf) ->
            val (w, fl) = wf
            if (fl != 1) return@mapNotNull null
            val b = w.box
            if (b.t - clear < top) return@mapNotNull null
            val above = tiles.filter { o -> o.r > b.l && o.l < b.r && o.b > b.t - clear && o.t < b.t }
            if (above.isNotEmpty() && w.id !in ours) return@mapNotNull null
            val front = (0 until i).map { wins[it].first.box }.filter { f -> f.r > b.l && f.l < b.r && f.b > b.t - clear && f.t < b.t }
            val (l, r) = clearStretch(b.l, b.r, if (w.id == inUse) front else front + above) ?: return@mapNotNull null
            if (l == b.l && r == b.r) w else w.copy(box = Box(l, b.t, r, b.b), frame = b)
        }
        val seatsNow = seats.joinToString { it.app }
        if (seatsNow != lastSeats) { lastSeats = seatsNow; Log.w("$who: ${wins.size} windows here, ${seats.size} to sit on ($seatsNow)") }
        val floats = wins.filter { it.second == 1 }.map { it.first }
        // (still "moving" for a moment after the last change: a drag's steps come further apart than the looks)
        if (lastFloating != null && floats != lastFloating && floats.size == lastFloating?.size) movingUntil = now + 400L
        moving = now < movingUntil
        lastFloating = floats
        floating = floats.isNotEmpty()

        // (more often while the battery runs low under the Notch: it opens a corner as it crosses 15% and 5%)
        val lowNow = notchBar && batt?.let { it.first <= 17 && !notchBolt } == true
        if (now - battAt > (if (lowNow) 3_000 else 20_000)) {
            battAt = now; batt = LinuxProbe.battery()
            // (the Notch shows the bolt as UPower says: charging, or full on the charger)
            notchBolt = batt != null && HyprNotch.bolt()
            notch.battery(batt?.first, notchBolt, now)
        }
        if (now - netAt > 5_000) { netAt = now; online = LinuxProbe.online() }
        if (bar == null || now - barAt > 30_000) { barAt = now; bar = BarLayout.read() }

        // On Hyprland the windows fill the screen as tiles, pressed right under the bar: a floof hanging from it would
        // cover their tabs and buttons, and one on the floor their last lines. So the floofs never hang there: they
        // live in their own room along the bottom, and before it is given, on its floor all the same. Their world stays
        // the whole screen (one can be carried anywhere, and jumps up out of its room): only the floor moves. When a
        // dock has the bottom edge there's no room: they stand along the bottom over the windows, as on a Mac.
        val bot = bottom?.let { Box(max(it.l, left), it.t, min(it.r, m.w - right), it.b) }?.takeIf { it.w > 40f }
        val screen = Box(left, 0f, m.w - right, m.h)
        origin = intArrayOf((left * k).roundToInt(), 0)
        barCut = if (top > 0f) (top * k).roundToInt() else 0
        val floor: Box
        var roomTop = 0f
        // (the room's floor only when it's along the bottom: one still along the top, about to move down, isn't)
        val f = (roomBox?.takeIf { !ownTop }?.b ?: bot?.t ?: m.h).coerceAtMost(m.h - 1f)
        floor = Box(screen.l, f, screen.r, max(f + 1f, bot?.b ?: m.h))
        if (roomOn && !ownTop) roomTop = roomBox?.t ?: (f - own)
        fxCut = (roomTop * k).roundToInt(); fxFloor = 0
        // the clock, battery and Wi-Fi floofs on the floor, below where those are on the bar
        val items = ArrayList<MenuItem>()
        val lay = bar ?: BarLayout.DEFAULT
        // (the bar's own height: the room Hyprland keeps for it, not a taller see-through backdrop of its)
        val ih = if (rt in 8..(m.h * 0.15f).toInt() && topEdge == 0f) rt.toFloat() else if (barH > 0f) barH else if (top > 0f) top else bot?.h ?: 26f
        fun placeOf(item: BarItem): FloatArray? = shows?.let { notch.place(item, m.w, it) } ?: if (notchBar) null else lay.place(item, floor.l, floor.r, ih)
        placeOf(BarItem.CLOCK)?.let { items += MenuItem(BarItem.CLOCK, Box(it[0], floor.t, it[1], floor.b)) }
        placeOf(BarItem.WIFI)?.let { items += MenuItem(BarItem.WIFI, Box(it[0], floor.t, it[1], floor.b)) }
        if (batt != null) placeOf(BarItem.BATTERY)?.let { items += MenuItem(BarItem.BATTERY, Box(it[0], floor.t, it[1], floor.b)) }
        // (not in front of the dock's icons while it's out: beside them, on the side they're nearer)
        if (keep != null) besideDock(items, keep, floor)
        // windows tiled right under the bar: their tops are perches too, where the bar above them is empty (never over
        // the clock, the workspaces or the icons); there's only the bar's height above them, so a floof perched there
        // is small, its head over the bar
        val busy = (shows?.let { notch.busy(m.w, it) } ?: if (notchBar) null else bar?.busy(floor.l, floor.r, ih))
            ?.map { Box(it[0] - 14f, 0f, it[1] + 14f, top) }
        val perches = if (busy == null || top < 26f) emptyList() else wins.withIndex().mapNotNull { (i, wf) ->
            val (w, fl) = wf
            val b = w.box
            if (fl != 0 || b.t > top + 40f || b.t < top - 2f || seats.any { it.id == w.id }) return@mapNotNull null
            val front = (0 until i).map { wins[it].first.box }.filter { f -> f.r > b.l && f.l < b.r && f.b > 0f && f.t < b.t }
            val (l, r) = clearStretch(b.l, b.r, busy + front) ?: return@mapNotNull null
            w.copy(box = Box(l, b.t, r, b.b), frame = b, room = b.t)
        }
        val perchesNow = perches.joinToString { it.app }
        if (perchesNow != lastPerches) { lastPerches = perchesNow; Log.w("$who: perches on ${perches.size} window tops under the bar ($perchesNow)") }
        val d = Desk(
            screen = screen, scale = k,
            menuBar = top,
            dock = floor,
            barItems = items,
            windows = seats + perches,
            frontApp = frontApp,
            fullScreen = fullScreen || covered(),
            battery = batt?.first, charging = batt?.second ?: false,
            online = online,
            trayBelow = true,
            keepOut = listOfNotNull(keep),
            roomTop = roomTop,
        )
        latest = d
        floatOurs(clients, m)
        return d
    }

    /**
     * Where a dock's icons are while it's out along the bottom ([layer], its layer there, [ns] its name), widened by
     * a slot at each end (its menus open above the icons, a little wider than one): the floofs keep off it. A click
     * there is for an app, and the floofs' layer is above the dock's (see [WlStage.overDock]). Omarchy 4's dock
     * reaches across the whole screen, so its row is worked out from its settings ([OmarchyDock]); another dock's
     * layer as big as its icons (nwg-dock and the like) is its row. Null: no dock out.
     */
    private fun dockRow(layer: Box?, ns: String, clients: JSONArray, m: Mon, now: Long): Box? {
        layer ?: return null.also { lastDockRow = "" }
        var pad = 48f
        val row: Box? = if (ns == OmarchyDock.NAMESPACE) {
            if (dockSettings == null || now - dockSetAt > 30_000L) { dockSettings = OmarchyDock.read(); dockSetAt = now }
            val s = dockSettings ?: return null
            var occupied = false; var maximized = false; var full = false
            val running = HashSet<String>()
            for (i in 0 until clients.length()) {
                val c = clients.optJSONObject(i) ?: continue
                val wo = c.optJSONObject("workspace")
                val ws = wo?.optInt("id", Int.MIN_VALUE) ?: Int.MIN_VALUE
                val fs = c.optInt("fullscreen", if (c.optBoolean("fullscreen")) 2 else 0)
                if (ws == m.ws) { occupied = true; if (fs == 1) maximized = true; if (fs >= 2) full = true }
                // running apps the dock shows besides the pinned ones: windows on ordinary workspaces, or minimized
                val cls = c.optString("class").ifBlank { c.optString("initialClass") }
                if ((ws >= 1 || wo?.optString("name") == "special:minimized") && !OmarchyDock.pinned(s, cls)) running += cls.lowercase()
            }
            pad = OmarchyDock.slot(s).toFloat()
            if (!OmarchyDock.out(s, occupied, maximized, full)) null
            else OmarchyDock.row(layer, s, 1 + s.pinnedCount + running.size)
        } else layer.takeIf { it.w < m.w * 0.8f && it.h < m.h * 0.3f }
        val keep = row?.let { Box(max(0f, it.l - pad), it.t, min(m.w, it.r + pad), it.b) }
        val said = keep?.let { "${it.l.roundToInt()}..${it.r.roundToInt()}" }.orEmpty()
        if (said != lastDockRow) {
            lastDockRow = said
            Log.w(if (keep == null) "$who: the dock's icons away" else "$who: the dock's icons out: the floofs keep off $said")
        }
        return keep
    }

    /** Bar items on the floor in front of the dock's icons ([keep]) move beside them, on the nearer side. */
    private fun besideDock(items: MutableList<MenuItem>, keep: Box, floor: Box) {
        var leftAt = keep.l; var rightAt = keep.r
        for ((i, it) in items.withIndex()) {
            val b = it.box
            if (b.r <= keep.l || b.l >= keep.r) continue
            val toLeft = (b.l + b.r) / 2f - keep.l < keep.r - (b.l + b.r) / 2f
            val nb = if ((toLeft && leftAt - b.w >= floor.l) || rightAt + b.w > floor.r) Box(leftAt - b.w, b.t, leftAt, b.b).also { leftAt -= b.w }
                else Box(rightAt, b.t, rightAt + b.w, b.b).also { rightAt += b.w }
            items[i] = it.copy(box = nb)
        }
    }

    /** The longest stretch of [l]..[r] that none of [over] reaches across (at least 160 points), or null. */
    private fun clearStretch(l: Float, r: Float, over: List<Box>): Pair<Float, Float>? {
        if (over.isEmpty()) return l to r
        // (only what reaches into l..r: one wholly to a side of it cuts nothing)
        val cuts = over.map { floatArrayOf(max(it.l, l), min(it.r, r)) }.filter { it[0] < it[1] }.sortedBy { it[0] }
        var best: Pair<Float, Float>? = null
        var x = l
        for (c in cuts + listOf(floatArrayOf(r, r))) {
            if (c[0] - x > (best?.let { it.second - it.first } ?: 0f)) best = x to c[0]
            x = max(x, c[1])
        }
        return best?.takeIf { it.second - it.first >= 160f }
    }

    /** The desktop's name for the log ("hyprland", "niri"). */
    private val who: String get() = Hypr.kind.ifEmpty { "hyprland" }

    /**
     * How many workspace dots the Notch shows on [m] (its own rule): the first five of the screen's block of ten,
     * any other of the block that exists, and the screen's visitors from other blocks.
     */
    private fun wsDots(m: Mon): Int {
        val now = System.currentTimeMillis()
        if (now - dotsAt < 3_000L) return dots
        dotsAt = now
        val all = array("workspaces") ?: return dots
        val block = if (m.ws > 0) (m.ws - 1) / 10 else 0
        val ids = HashSet((1..5).map { block * 10 + it })
        for (i in 0 until all.length()) {
            val w = all.optJSONObject(i) ?: continue
            val id = w.optInt("id", 0)
            if (id <= 0) continue
            if ((id - 1) / 10 == block || w.optString("monitor") == m.name) ids += id
        }
        dots = ids.size
        return dots
    }
    private var dots = 5
    private var dotsAt = 0L

    /** [base] with the window in use now as Hyprland has it this moment (null: no answer, or it isn't in [base]). */
    private fun withActive(base: JSONArray): JSONArray? {
        val a = obj("activewindow") ?: return null
        val addr = a.optString("address").ifBlank { return null }
        val out = JSONArray()
        var found = false
        for (i in 0 until base.length()) {
            val c = base.optJSONObject(i) ?: continue
            if (c.optString("address") == addr) { out.put(a); found = true } else out.put(c)
        }
        return if (found) out.also { lastClients = it } else null
    }

    /** The screen to live on: the one already chosen while it's there, else the one in use, else the first. */
    private fun pick(a: JSONArray?): Mon? {
        a ?: return null
        val all = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { !it.optBoolean("disabled", false) }
        if (all.isEmpty()) return null
        val o = all.firstOrNull { it.optString("name") == monitor?.name } ?: all.firstOrNull { it.optBoolean("focused") } ?: all.first()
        val scale = o.optDouble("scale", 1.0).toFloat().takeIf { it in 0.25f..8f } ?: 1f
        val rot = o.optInt("transform", 0) % 2 == 1
        val pw = o.optDouble("width", 1280.0).toFloat(); val ph = o.optDouble("height", 800.0).toFloat()
        val res = o.optJSONArray("reserved")?.let { r -> IntArray(4) { r.optInt(it, 0) } } ?: IntArray(4)
        return Mon(
            o.optInt("id", 0), o.optString("name"), o.optDouble("x", 0.0).toFloat(), o.optDouble("y", 0.0).toFloat(),
            (if (rot) ph else pw) / scale, (if (rot) pw else ph) / scale, scale,
            o.optJSONObject("activeWorkspace")?.optInt("id", NONE) ?: NONE, o.optJSONObject("specialWorkspace")?.optInt("id", 0) ?: 0, res,
            o.optJSONObject("activeWorkspace")?.optString("name").orEmpty(), o.optJSONObject("specialWorkspace")?.optString("name").orEmpty(),
        )
    }

    /** Hyprland reads a Lua config (0.55 on, all of 0.57, Omarchy 4), and wants its commands in Lua (null: not known yet). */
    @Volatile private var lua: Boolean? = null
    private fun isLua(): Boolean = lua ?: ask("eval return 1")?.trim()?.let { r -> (r == "ok").also { lua = it } } ?: false

    /**
     * Where the Floofs window goes, in points on the floofs' screen (left, top, width, height): its own size (as on
     * the other desktops: 1300 x 900 points, less on a small screen), in the middle between the bar and the floofs'
     * room (kept clear before the room is there too), never into either, nor off the screen. With the room along the
     * bottom, room is left above it for a floof to sit on its top ([seatRoom]), if it can still be 500 points tall
     * then. Null: no screen yet, or too small for it.
     */
    fun windowBox(): FloatArray? {
        val m = monitor ?: return null
        val room = (ownRoom().takeIf { it > 0 } ?: 96).toFloat()
        val rt = m.reserved.getOrElse(1) { 0 }.toFloat(); val rb = m.reserved.getOrElse(3) { 0 }.toFloat()
        val top = rt
        val bottom = if (dockBelow) rb else max(rb, room)
        // (20 points clear of the bar and of the room; above it, as much more as a floof needs to sit on it, if the
        // window can still be 500 tall: none where it can't, no gap a floof couldn't use)
        val free = m.h - top - bottom - 40f
        val need = max(64f, seatRoom()) + 6f - 20f
        val seat = if (free - need < 500f) 0f else need
        val w = minOf(1300f, m.w - 100f); val h = minOf(900f, free - seat)
        if (w < 300f || h < 300f) return null
        val y = top + seat + ((m.h - top - seat - bottom) - h) / 2f
        return floatArrayOf(((m.w - w) / 2f).roundToInt().toFloat(), y.roundToInt().toFloat(), w.roundToInt().toFloat(), h.roundToInt().toFloat())
    }

    /**
     * A rule (for this session of Hyprland) that floats the Floofs window from the moment it opens, in the middle,
     * rather than as a tile that then jumps. Asked again after Hyprland reads its settings anew.
     */
    fun floatRule() {
        val ok = if (isLua()) {
            ask("eval hl.window_rule({ name = \"floofs-window\", match = { class = \"^(Floofs)$\" }, float = true, center = true })")?.trim() == "ok"
        } else {
            // Hyprland's own words: 0.53 on, then the older form
            (ask("keyword windowrule float on, match:class ^(Floofs)$")?.trim() == "ok" &&
                ask("keyword windowrule center on, match:class ^(Floofs)$")?.trim() == "ok") ||
                (ask("keyword windowrulev2 float, class:^(Floofs)$")?.trim() == "ok" &&
                    ask("keyword windowrulev2 center, class:^(Floofs)$")?.trim() == "ok")
        }
        Log.w("$who: the Floofs window ${if (ok) "floats from the start" else "is floated once it opens"}")
    }

    /** Windows of ours: until when their size and place are looked at, and how often they were put right. */
    private val placing = HashMap<String, Long>()
    private val fixes = HashMap<String, Int>()
    /** Windows of ours moved to their place while they couldn't change size yet (niri). */
    private val movedEarly = HashSet<String>()
    /** The screen's size in points at the last look (another one: its scale changed). */
    private var screenWas: Pair<Float, Float>? = null

    /**
     * The Floofs window floats in the middle of the screen at its own size, rather than being squeezed into a tile
     * (once for each window: put back into a tile by hand, it stays there). For a few seconds after it opens its size
     * and place are looked at, and put right (twice at most) if a request of its own came after Hyprland's. On niri,
     * where it opens floating at a size it can't change yet, it's moved to its place on the first look that sees it.
     * When the screen's size in points changes (its scale), one that no longer fits is put in its place again.
     */
    private fun floatOurs(clients: JSONArray, m: Mon) {
        val pid = ourPid
        val now = System.currentTimeMillis()
        var mine = false
        val screen = m.w to m.h
        val rescaled = screenWas != null && screenWas != screen
        screenWas = screen
        for (i in 0 until clients.length()) {
            val c = clients.optJSONObject(i) ?: continue
            if (c.optLong("pid", -1L) != pid) continue
            val addr = c.optString("address")
            if (addr.isBlank()) continue
            mine = true
            if (c.optBoolean("floating")) ownFloats = true
            if (ownSizeLocked) {
                // (only its place, at once: its size follows once it can change it)
                if (c.optBoolean("floating") && movedEarly.add(addr)) windowBox()?.let { b ->
                    dispatch("movewindowpixel exact ${(m.x + b[0]).roundToInt()} ${(m.y + b[1]).roundToInt()},address:$addr")
                }
                continue
            }
            if (rescaled && addr in floated && c.optBoolean("floating") && !fits(c, m)) { placing[addr] = now + 3000L; fixes.remove(addr) }
            if (addr !in floated) {
                floated += addr
                placing[addr] = now + 3000L
                if (!c.optBoolean("floating")) {
                    if (floatNow(addr)) place(addr, m) else placing.remove(addr)
                    continue
                }
            }
            val until = placing[addr] ?: continue
            val n = fixes[addr] ?: 0
            // (the floofs' room not made yet: when it comes, niri moves a floating window along, keeping its place
            // in what's free, a little up: looked at until then too)
            val roomComing = ownRoom() == 0 && !dockBelow && now < until + 12_000L
            // (looked at for a few seconds, a little longer while it isn't right yet)
            if (now > until && (n == 0 || now > until + 12_000L) && !roomComing) { placing.remove(addr); fixes.remove(addr); continue }
            if (!c.optBoolean("floating")) continue
            val want = windowBox() ?: continue
            val at = c.optJSONArray("at") ?: continue; val sz = c.optJSONArray("size") ?: continue
            val x = at.optDouble(0, 0.0).toFloat() - m.x; val y = at.optDouble(1, 0.0).toFloat() - m.y
            val w = sz.optDouble(0, 0.0).toFloat(); val h = sz.optDouble(1, 0.0).toFloat()
            // (higher than its place at all: no room above it for a floof)
            val off = abs(w - want[2]) > 8f || abs(h - want[3]) > 8f || abs(x - want[0]) > 8f || abs(y - want[1]) > 8f || y < want[1] - 2f
            // right once: from then on it's the person's to move and size, never put back
            if (!off) { if (!roomComing) { placing.remove(addr); fixes.remove(addr) }; continue }
            if (n < 3) { fixes[addr] = n + 1; place(addr, m) }
        }
        if (!mine) ownFloats = false
    }

    /** Window [c] is on the screen, clear of the floofs' room along the bottom. */
    private fun fits(c: JSONObject, m: Mon): Boolean {
        val at = c.optJSONArray("at") ?: return true; val sz = c.optJSONArray("size") ?: return true
        val x = at.optDouble(0, 0.0).toFloat() - m.x; val y = at.optDouble(1, 0.0).toFloat() - m.y
        val bottom = max(m.reserved.getOrElse(3) { 0 }.toFloat(), if (dockBelow) 0f else ownRoom().toFloat())
        return x >= -1f && y >= -1f && x + sz.optDouble(0, 0.0).toFloat() <= m.w + 1f && y + sz.optDouble(1, 0.0).toFloat() <= m.h - bottom + 1f
    }

    /** Floats window [addr] (Hyprland's own words, or its Lua form): false if Hyprland wouldn't. */
    private fun floatNow(addr: String): Boolean {
        if (isLua()) {
            val ok = ask("dispatch hl.dsp.window.float({ action = \"enable\", window = \"address:$addr\" })")?.trim()?.startsWith("ok") == true
            Log.w(if (ok) "$who: the Floofs window floats (Lua)" else "$who: the Floofs window stays tiled (Lua)")
            return ok
        }
        val reply = ask("dispatch setfloating address:$addr")?.trim()
        if (reply != "ok") {
            // (a Lua config after all: it says so)
            if (reply != null && (reply.contains("hl.dispatch") || reply.contains("lua", ignoreCase = true))) { lua = true; return floatNow(addr) }
            Log.w("$who: the Floofs window stays tiled (${reply?.lineSequence()?.firstOrNull()?.take(120)})")
            return false
        }
        Log.w("$who: the Floofs window floats")
        return true
    }

    /** Window [addr] at [windowBox]'s size and place (a window floated from a tile keeps the tile's size). */
    private fun place(addr: String, m: Mon) {
        val b = windowBox() ?: return
        val w = b[2].roundToInt(); val h = b[3].roundToInt()
        if (lua == true) {
            val win = "window = \"address:$addr\""
            ask("dispatch hl.dsp.window.resize({ x = $w, y = $h, $win })")
            // (to the very place, as below: "center" would use the room Hyprland keeps now, before the floofs' room)
            ask("dispatch hl.dsp.window.move({ x = ${(m.x + b[0]).roundToInt()}, y = ${(m.y + b[1]).roundToInt()}, $win })")
            return
        }
        dispatch("resizewindowpixel exact $w $h,address:$addr")
        dispatch("movewindowpixel exact ${(m.x + b[0]).roundToInt()} ${(m.y + b[1]).roundToInt()},address:$addr")
    }

    @Volatile private var cursorNow: FloatArray? = null
    /** The cursor is wanted from Hyprland (not while it's over a floof: the floofs' layer says where it is then). */
    @Volatile var cursorWanted = true
    @Volatile private var watching = false

    /**
     * Asks Hyprland where the cursor is, on a thread of its own ([every]: how long to wait between questions), so a
     * busy Hyprland never holds up the floofs or the Floofs window. [lastCursor] is the latest answer.
     */
    fun watchCursor(every: () -> Long) {
        if (watching) return
        watching = true
        kotlin.concurrent.thread(name = "floofs-hypr-cursor", isDaemon = true) {
            while (watching) {
                if (cursorWanted) cursorNow = runCatching { cursor() }.getOrNull()
                Thread.sleep(every().coerceIn(30L, 5000L))
            }
        }
    }

    fun lastCursor(): FloatArray? = cursorNow

    /** No more questions about the cursor (the floofs went back to their own windows, which know where it is). */
    fun stopCursor() { watching = false }

    /** Where the cursor is on the floofs' screen, in points (null: on another screen, or Hyprland didn't say). */
    fun cursor(): FloatArray? {
        val m = monitor ?: return null
        val o = obj("cursorpos") ?: return null
        val x = o.optDouble("x", Double.NaN).toFloat() - m.x; val y = o.optDouble("y", Double.NaN).toFloat() - m.y
        if (x.isNaN() || y.isNaN() || x < 0f || y < 0f || x > m.w || y > m.h) return null
        return floatArrayOf(x, y)
    }

    /**
     * Which side of the bar its clock, network and battery are on, from Waybar's own settings (Omarchy: the clock in
     * the middle, the network and the battery at the right end), so the floofs who live by them hang there. A bar
     * that isn't Waybar: the clock in the middle, the battery at the right end.
     */
    class BarLayout(private val sides: Map<BarItem, Pair<Char, Int>>, private val units: Map<Char, Float> = emptyMap()) {
        /**
         * Where the bar shows something, between [l] and [r], its items [h] tall (left, right, in points): its left
         * end, its middle and its right end, about as wide as their modules; null if not known (no Waybar settings).
         */
        fun busy(l: Float, r: Float, h: Float): List<FloatArray>? {
            if (units.isEmpty()) return null
            val mw = h * 1.3f
            val out = ArrayList<FloatArray>()
            units['l']?.let { u -> out += floatArrayOf(l, l + h * 0.3f + u * mw) }
            units['c']?.let { u -> val c = (l + r) / 2f; out += floatArrayOf(c - u * mw / 2f, c + u * mw / 2f) }
            units['r']?.let { u -> out += floatArrayOf(r - h * 0.3f - u * mw, r) }
            return out
        }

        /** Where [item] is along the bar, in points (left, right), between [l] and [r]; null if the bar hasn't one. */
        fun place(item: BarItem, l: Float, r: Float, h: Float): FloatArray? {
            val (side, i) = sides[item] ?: return null
            val mw = h * 1.3f
            return when (side) {
                'c' -> ((l + r) / 2f).let { c -> if (item == BarItem.CLOCK) floatArrayOf(c - h * 1.6f, c + h * 1.6f) else floatArrayOf(c - mw / 2f, c + mw / 2f) }
                'r' -> (r - h * 0.3f - i * mw).let { e -> floatArrayOf(e - mw * (if (item == BarItem.CLOCK) 2.2f else 1f), e) }
                else -> (l + h * 0.3f + i * mw).let { s -> floatArrayOf(s, s + mw * (if (item == BarItem.CLOCK) 2.2f else 1f)) }
            }
        }

        companion object {
            private val DEFAULT_SIDES = mapOf(BarItem.CLOCK to ('c' to 0), BarItem.BATTERY to ('r' to 0), BarItem.WIFI to ('r' to 2))
            val DEFAULT = BarLayout(DEFAULT_SIDES)

            /**
             * Waybar's settings: the person's own, else the system's (Waybar's own, in /etc/xdg, or where
             * XDG_CONFIG_DIRS says), as Waybar itself looks for them.
             */
            fun read(dirs: List<String> = configDirs()): BarLayout? = runCatching {
                val home = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.config")
                val f = (listOf(home) + dirs).flatMap { d -> listOf("waybar/config.jsonc", "waybar/config", "waybar/config.json").map { File(d, it) } }
                    .firstOrNull { it.isFile } ?: return@runCatching null
                val text = jsonc(f.readText())
                val o = text.trim().let { if (it.startsWith("[")) JSONArray(it).optJSONObject(0) else JSONObject(it) } ?: return@runCatching null
                val found = HashMap<BarItem, Pair<Char, Int>>()
                val units = HashMap<Char, Float>()
                for ((side, key) in listOf('l' to "modules-left", 'c' to "modules-center", 'r' to "modules-right")) {
                    val a = o.optJSONArray(key) ?: continue
                    // a group of modules counts as one (Omarchy's tray sits in one that opens on a click)
                    val names = (0 until a.length()).map { a.optString(it) }
                    // how wide each end is, in modules (the workspaces and the clock are wider than an icon)
                    if (names.isNotEmpty()) units[side] = names.sumOf { n ->
                        when {
                            n.contains("workspaces") || n.contains("taskbar") -> 5.0
                            n == "clock" || n.startsWith("clock#") || n.contains("window") || n.contains("mpris") -> 2.4
                            else -> 1.0
                        }
                    }.toFloat()
                    val ordered = if (side == 'r') names.asReversed() else names
                    for ((i, n) in ordered.withIndex()) {
                        val kind = when {
                            n == "clock" || n.startsWith("clock#") -> BarItem.CLOCK
                            n == "battery" || n.startsWith("battery#") || n == "upower" -> BarItem.BATTERY
                            n == "network" || n.startsWith("network#") -> BarItem.WIFI
                            else -> null
                        } ?: continue
                        if (kind !in found) found[kind] = side to i
                    }
                }
                if (found.isEmpty() && units.isEmpty()) null else BarLayout(found.ifEmpty { DEFAULT_SIDES }, units)
            }.getOrNull()

            /** Where the system keeps settings for everyone ($XDG_CONFIG_DIRS, /etc/xdg when unset). */
            fun configDirs(): List<String> = (System.getenv("XDG_CONFIG_DIRS")?.takeIf { it.isNotBlank() } ?: "/etc/xdg")
                .split(':').filter { it.startsWith("/") }

            /** Waybar's settings allow comments: they're taken out, strings left alone. */
            internal fun jsonc(s: String): String {
                val out = StringBuilder(s.length)
                var i = 0; var inStr = false
                while (i < s.length) {
                    val ch = s[i]
                    if (inStr) {
                        out.append(ch)
                        if (ch == '\\' && i + 1 < s.length) { out.append(s[i + 1]); i += 2; continue }
                        if (ch == '"') inStr = false
                        i++; continue
                    }
                    when {
                        ch == '"' -> { inStr = true; out.append(ch); i++ }
                        ch == '/' && s.getOrNull(i + 1) == '/' -> { while (i < s.length && s[i] != '\n') i++ }
                        ch == '/' && s.getOrNull(i + 1) == '*' -> { i += 2; while (i < s.length && !(s[i] == '*' && s.getOrNull(i + 1) == '/')) i++; i += 2 }
                        else -> { out.append(ch); i++ }
                    }
                }
                // a comma left before a closing bracket (allowed there, not in JSON)
                return out.toString().replace(Regex(",(\\s*[}\\]])"), "$1")
            }
        }
    }
}
