package app.thematic.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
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
class HyprProbe(private val ask: (String) -> String? = { Hypr.ask(it) }) {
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
    /** Floating windows are out (Hyprland doesn't say when one is dragged: they're looked at more often). */
    @Volatile var floating = false
        private set
    /** Layers open over everything (a notification, a launcher), in the screen's pixels: the floofs step aside under them. */
    @Volatile var popups: List<IntArray> = emptyList()
        private set
    /** The bar's lower edge along the top, in the screen's pixels (0: none): floofs hanging from it start below it. */
    @Volatile var barCut = 0
        private set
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
    private var netAt = 0L
    private var online = true
    @Volatile private var stale = true
    private var lastFloating: List<Win>? = null
    private val floated = HashSet<String>()
    private var bar: BarLayout? = null
    private var lastSeats = -1
    private var lastClients: JSONArray? = null
    private var movingUntil = 0L
    /** The floofs may hang from the bar now (nothing right under it), and since when the other way has been true. */
    private var hangOk = false
    private var hangSince = 0L
    /** How long the bar must stay clear before the floofs go up to hang from it, and full before they come down. */
    internal var hangGraceMs = 2500L
    internal var dropGraceMs = 600L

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
        event == "scale" || event == "mode" || event.startsWith("workspacev2")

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
        // no answer in time (Hyprland busy for a moment): the windows are where they were, not gone
        val clients = array("clients")?.also { lastClients = it } ?: lastClients ?: return latest ?: Desk(screen = Box(0f, 0f, m.w, m.h), scale = k, menuBar = 0f, dock = null)

        // the bars: layers along an edge (Waybar and the like), and what floats over everything
        var top = 0f; var bottom: Box? = null; var left = 0f; var right = 0f
        val over = ArrayList<IntArray>()
        val mine = layers?.optJSONObject(m.name)?.optJSONObject("levels")
        for (level in listOf("1", "2", "3")) {
            val a = mine?.optJSONArray(level) ?: continue
            for (i in 0 until a.length()) {
                val l = a.optJSONObject(i) ?: continue
                val ns = l.optString("namespace")
                if (ns == WlStage.NAMESPACE) continue
                // see-through right now (faded out), or a dock: Omarchy 4's reaches high above its icons for its menus
                // and keeps no room of its own (windows go under it, and it hides once one is open): not a popup
                if (l.has("alpha") && l.optDouble("alpha", 1.0) <= 0.01) continue
                if (ns.contains("dock", ignoreCase = true)) continue
                val x = l.optDouble("x", 0.0).toFloat() - m.x; val y = l.optDouble("y", 0.0).toFloat() - m.y
                val w = l.optDouble("w", 0.0).toFloat(); val h = l.optDouble("h", 0.0).toFloat()
                if (w < 4f || h < 4f) continue
                val barLike = ns.contains("bar", ignoreCase = true) || ns.contains("panel", ignoreCase = true)
                when {
                    // along the top or the bottom, across most of the screen: a bar (it may float a little off the edge)
                    w >= m.w * 0.45f && h <= max(64f, m.h * 0.12f) && y <= 24f && level != "3" -> top = max(top, y + h)
                    w >= m.w * 0.45f && h <= max(64f, m.h * 0.12f) && y + h >= m.h - 24f && level != "3" ->
                        if (bottom == null || w > bottom.w) bottom = Box(x, y, x + w, m.h)
                    // down a side
                    h >= m.h * 0.45f && w <= max(80f, m.w * 0.1f) && x <= 24f && level != "3" && barLike -> left = max(left, x + w)
                    h >= m.h * 0.45f && w <= max(80f, m.w * 0.1f) && x + w >= m.w - 24f && level != "3" && barLike -> right = max(right, m.w - x)
                    // a notification, a launcher, a menu of the desktop's own, open over the screen (one that covers
                    // nearly all of it, a screenshot's selection, say, dims everything anyway: left alone)
                    level != "1" && !(w >= m.w * 0.9f && h >= m.h * 0.9f) ->
                        over += intArrayOf(((x) * k).toInt(), ((y) * k).toInt(), ((x + w) * k).roundToInt() + 1, ((y + h) * k).roundToInt() + 1)
                }
            }
        }
        // the room Hyprland keeps for the bars is exact (their own height and margins): it wins over the layers'
        // outlines, which may hold more than the bar (a shadow, a backdrop)
        val rt = m.reserved.getOrElse(1) { 0 }; val rb = m.reserved.getOrElse(3) { 0 }
        if (rt in 8..(m.h * 0.15f).toInt()) top = rt.toFloat()
        if (rb in 8..(m.h * 0.15f).toInt()) bottom = Box(0f, m.h - rb, m.w, m.h)
        popups = over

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
        for (c in ordered) {
            val b = boxOf(c) ?: continue
            if (b.w < 40f || b.h < 40f) continue
            if (full(c)) fullScreen = true
            if (c.optInt("focusHistoryID", 99) == 0) frontApp = c.optString("class").ifBlank { null }
            if (!c.optBoolean("floating")) tiles += b
            val id = c.optString("address").removePrefix("0x").toLongOrNull(16) ?: c.optString("address").hashCode().toLong()
            wins += Win(id, c.optString("class").ifBlank { c.optString("initialClass") }, b) to (if (c.optBoolean("floating")) 1 else 0)
        }
        // a tile's top edge with another tile right above it (a few points of gap): floofs sitting there would cover
        // that one's last lines, so it isn't somewhere to sit; floating windows and tiles with room above them are
        val room = 56f
        val seats = wins.filter { (w, fl) ->
            if (fl == 1) return@filter true
            val b = w.box
            val above = tiles.filter { o -> o != b && o.b <= b.t + 2f && o.b > b.t - room && o.r > b.l && o.l < b.r }
            val blocked = above.sumOf { o -> (min(o.r, b.r) - max(o.l, b.l)).toDouble() }
            blocked < b.w * 0.4f
        }.map { it.first }
        if (seats.size != lastSeats) { lastSeats = seats.size; Log.w("hyprland: ${wins.size} windows here, ${seats.size} to sit on (${seats.joinToString { it.app }})") }
        val floats = wins.filter { it.second == 1 }.map { it.first }
        // (still "moving" for a moment after the last change: a drag's steps come further apart than the looks)
        if (lastFloating != null && floats != lastFloating && floats.size == lastFloating?.size) movingUntil = now + 400L
        moving = now < movingUntil
        lastFloating = floats
        floating = floats.isNotEmpty()

        // On Hyprland the windows are tiles pressed right under the bar: a floof hanging from it would cover their
        // tabs, address bars and buttons, and take their clicks. So the floofs hang from the bar only while nothing
        // is right under it (an empty workspace, a floating window lower down); otherwise they sit along the bottom.
        // (A moment's grace each way, so passing through a workspace doesn't send them up and down.)
        val under = top > 0f && wins.any { (w, _) -> w.box.t < top + 64f && w.box.b > top && w.box.r > 0f && w.box.l < m.w }
        val wantHang = top > 0f && !under
        if (wantHang != hangOk) {
            if (hangSince == 0L) hangSince = now
            if (now - hangSince >= (if (wantHang) hangGraceMs else dropGraceMs)) { hangOk = wantHang; hangSince = 0L }
        } else hangSince = 0L
        val hang = top > 0f && hangOk

        // the floofs' world: the screen beside any bar down a side
        val screen = Box(left, 0f, m.w - right, m.h)
        origin = intArrayOf((left * k).roundToInt(), 0)
        barCut = if (top > 0f) (top * k).roundToInt() else 0

        if (now - battAt > 20_000) { battAt = now; batt = LinuxProbe.battery() }
        if (now - netAt > 5_000) { netAt = now; online = LinuxProbe.online() }
        if (bar == null || now - barAt > 30_000) { barAt = now; bar = BarLayout.read() }

        val items = ArrayList<MenuItem>()
        val bot = bottom?.let { Box(max(it.l, screen.l), it.t, min(it.r, screen.r), it.b) }?.takeIf { it.w > 40f }
        val lay = bar ?: BarLayout.DEFAULT
        if (hang) {
            val h = top
            items += MenuItem(BarItem.OTHER, Box(screen.l, 0f, screen.r, h))
            lay.place(BarItem.CLOCK, screen.l, screen.r, h)?.let { items += MenuItem(BarItem.CLOCK, Box(it[0], 0f, it[1], h)) }
            lay.place(BarItem.WIFI, screen.l, screen.r, h)?.let { items += MenuItem(BarItem.WIFI, Box(it[0], 0f, it[1], h)) }
            if (batt != null) lay.place(BarItem.BATTERY, screen.l, screen.r, h)?.let { items += MenuItem(BarItem.BATTERY, Box(it[0], 0f, it[1], h)) }
        } else if (bot != null && bot.w > screen.w * 0.6f) {
            // a bar along the bottom: the floofs sit on it, the clock, battery and Wi-Fi ones where those are
            val h = bot.h
            lay.place(BarItem.CLOCK, bot.l, bot.r, h)?.let { items += MenuItem(BarItem.CLOCK, Box(it[0], bot.t, it[1], bot.b)) }
            lay.place(BarItem.WIFI, bot.l, bot.r, h)?.let { items += MenuItem(BarItem.WIFI, Box(it[0], bot.t, it[1], bot.b)) }
            if (batt != null) lay.place(BarItem.BATTERY, bot.l, bot.r, h)?.let { items += MenuItem(BarItem.BATTERY, Box(it[0], bot.t, it[1], bot.b)) }
        }
        val d = Desk(
            screen = screen, scale = k,
            menuBar = top,
            dock = bot ?: Box(screen.l, screen.b - 1f, screen.r, screen.b),
            barItems = items,
            windows = seats,
            frontApp = frontApp,
            fullScreen = fullScreen,
            battery = batt?.first, charging = batt?.second ?: false,
            online = online,
            trayBelow = !hang,
        )
        latest = d
        floatOurs(clients, m)
        return d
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

    /**
     * The Floofs window floats in the middle of the screen at its own size, rather than being squeezed into a tile
     * (once for each window: put back into a tile by hand, it stays there).
     */
    private fun floatOurs(clients: JSONArray, m: Mon) {
        val pid = ourPid
        for (i in 0 until clients.length()) {
            val c = clients.optJSONObject(i) ?: continue
            if (c.optLong("pid", -1L) != pid) continue
            val addr = c.optString("address")
            if (addr.isBlank() || addr in floated) continue
            floated += addr
            if (c.optBoolean("floating")) continue
            // Hyprland's own words (0.53/0.54, or a hyprlang config); Hyprland with a Lua config (0.55 on, all of
            // 0.57, Omarchy 4) wants its Lua form, and floats a window in the middle by itself
            val reply = ask("dispatch setfloating address:$addr")?.trim()
            if (reply != "ok") {
                val lua = reply != null && (reply.contains("hl.dispatch") || reply.contains("lua", ignoreCase = true))
                if (lua && ask("dispatch hl.dsp.window.float({ action = \"set\", window = \"address:$addr\" })")?.trim()?.startsWith("ok") == true) {
                    Log.w("hyprland: the Floofs window floats (Lua)")
                } else Log.w("hyprland: the Floofs window stays tiled (${reply?.lineSequence()?.firstOrNull()?.take(120)})")
                continue
            }
            // its own size (as on the other desktops: 1300 x 900 points, less on a small screen), in the middle of the
            // screen below the bar (a window floated from a tile would otherwise keep the tile's size)
            val top = m.reserved.getOrElse(1) { 0 }.toFloat(); val bottom = m.reserved.getOrElse(3) { 0 }.toFloat()
            val w = minOf(1300f, m.w - 100f); val h = minOf(900f, m.h - top - bottom - 40f)
            if (w > 300f && h > 300f) {
                dispatch("resizewindowpixel exact ${w.roundToInt()} ${h.roundToInt()},address:$addr")
                val x = m.x + (m.w - w) / 2f; val y = m.y + top + ((m.h - top - bottom) - h) / 2f
                dispatch("movewindowpixel exact ${x.roundToInt()} ${max(y, m.y + top).roundToInt()},address:$addr")
            }
            Log.w("hyprland: the Floofs window floats")
        }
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
            while (true) {
                if (cursorWanted) cursorNow = runCatching { cursor() }.getOrNull()
                Thread.sleep(every().coerceIn(30L, 5000L))
            }
        }
    }

    fun lastCursor(): FloatArray? = cursorNow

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
    class BarLayout(private val sides: Map<BarItem, Pair<Char, Int>>) {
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
            val DEFAULT = BarLayout(mapOf(BarItem.CLOCK to ('c' to 0), BarItem.BATTERY to ('r' to 0), BarItem.WIFI to ('r' to 2)))

            fun read(): BarLayout? = runCatching {
                val home = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.config")
                val f = listOf("waybar/config.jsonc", "waybar/config", "waybar/config.json").map { File(home, it) }.firstOrNull { it.isFile } ?: return@runCatching null
                val text = jsonc(f.readText())
                val o = text.trim().let { if (it.startsWith("[")) JSONArray(it).optJSONObject(0) else JSONObject(it) } ?: return@runCatching null
                val found = HashMap<BarItem, Pair<Char, Int>>()
                for ((side, key) in listOf('l' to "modules-left", 'c' to "modules-center", 'r' to "modules-right")) {
                    val a = o.optJSONArray(key) ?: continue
                    // a group of modules counts as one (Omarchy's tray sits in one that opens on a click)
                    val names = (0 until a.length()).map { a.optString(it) }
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
                if (found.isEmpty()) null else BarLayout(found)
            }.getOrNull()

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
