package app.thematic.desktop

import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * The Notch plugin for Omarchy 4 (github.com/mikaelendale/omarchy-notch): it replaces the top bar with a notch in the
 * middle and a corner on each side, and keeps its settings in ~/.local/state/mike-notch. Its layer ("mike-notch") is
 * on the overlay level, the width of the screen, and taller while something of it is open; the room it keeps at the
 * top is the closed notch's height (34 points, and 8 more when it floats), or none in its "full screen" mode.
 *
 * Read from its own files: where the time, the Wi-Fi and the battery are (the left corner, the notch or the right
 * corner, in which order), how it hangs (attached, floating, unified, "full screen"), and how far down the notch
 * reaches now (closed, a toast, or open). Sizes are the plugin's own, from its QML (Notch.qml, Ear.qml,
 * StatusItem.qml, BatteryIcon.qml, Bar.qml).
 */
class HyprNotch(
    private val home: File = File(System.getProperty("user.home"), ".local/state/mike-notch"),
    /** How wide a text is in the plugin's font (Adwaita Sans, DemiBold) at [size] pixels; null: not known here. */
    private val textWidth: (String, Float) -> Float? = ::adwaitaWidth,
) {
    private var prefsAt = Long.MIN_VALUE / 2
    private var zones: Map<String, List<String>> = DEFAULT
    private var style = "attached"
    private var under = false
    private var cornerScreen = ""

    /** The plugin's settings again, every few seconds (its editor can change them any time). */
    fun refresh(now: Long) {
        if (now - prefsAt < 5_000L) return
        prefsAt = now
        val p = runCatching { JSONObject(File(home, "prefs.json").readText()) }.getOrNull()
        style = p?.optString("notchStyle")?.takeIf { it == "floating" || it == "unified" } ?: "attached"
        under = p?.optBoolean("windowsUnderNotch", false) == true
        cornerScreen = p?.optString("cornerScreen").orEmpty()
        val lay = p?.optJSONObject("layout")
        zones = if (lay == null) DEFAULT else listOf("left", "center", "right").associateWith { z ->
            lay.optJSONArray(z)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        }.takeIf { it.values.any { l -> l.isNotEmpty() } } ?: DEFAULT
    }

    /** Space between the top edge and the bar when it floats (points). */
    val gap: Float get() = if (style == "floating") 8f else 0f

    /** The closed bar's height from the top edge (points): what the floofs stand below. */
    val height: Float get() = gap + CLOSED

    /** The layer's height while nothing of it is open (points). */
    val compact: Float get() = gap + CLOSED + 14f

    /** How far down the notch reaches right now (points; [height] while it's closed). */
    fun reach(): Float = runCatching { JSONObject(File(home, "notch.json").readText()).optDouble("height", 0.0).toFloat() }
        .getOrNull()?.takeIf { it > 0f } ?: height

    /**
     * The open notch (or its toast) on a screen [w] points wide, as a box (left, top, right, bottom), or null while
     * it's closed: what opens over the floofs under it.
     */
    fun open(w: Float): FloatArray? {
        val r = reach()
        if (r <= height + 4f) return null
        // a toast is 440 wide and 74 tall; open, it's 840 wide (its cards'), or the screen less 40 on a small one
        val nw = if (r <= gap + ALERT_H + 4f) ALERT_W else min(w - 40f, OPEN_W)
        return floatArrayOf((w - nw) / 2f, 0f, (w + nw) / 2f, r)
    }

    /**
     * What the bar shows right now that moves things along it: a battery or not ([battery]), its bolt while
     * charging ([bolt]), how many workspace dots there are ([dots], asked for only when they share a row with the
     * time, the Wi-Fi or the battery), and whether this screen has the corners ([corners]; see [cornersOn]).
     */
    class Shows(val battery: Boolean, val bolt: Boolean, val corners: Boolean = true, val time: LocalDateTime = LocalDateTime.now(), val dots: () -> Int = { 5 })

    /** Whether the screen called [monitor] has the two corners (not in "full screen" mode; one screen of a few, if so set). */
    fun cornersOn(monitor: String?, monitors: Collection<String>): Boolean =
        !under && (cornerScreen.isEmpty() || cornerScreen !in monitors || cornerScreen == monitor)

    /** Where [item] is along the top on a screen [w] points wide (left, right), or null if it isn't shown. */
    fun place(item: BarItem, w: Float, s: Shows): FloatArray? {
        val id = when (item) { BarItem.CLOCK -> "clock"; BarItem.WIFI -> "wifi"; BarItem.BATTERY -> "battery"; else -> return null }
        for ((zone, all) in rows(s)) {
            if (id !in all) continue
            val r = row(zone, all, w, s, open = false)
            val i = r.ids.indexOf(id).takeIf { it >= 0 } ?: return null
            return floatArrayOf(r.x[i], r.x[i] + r.w[i])
        }
        return null
    }

    /**
     * What the closed bar shows, along a screen [w] points wide: the notch in the middle and each corner with its items
     * (left, right, in points). Elsewhere along the top the bar is empty.
     */
    fun busy(w: Float, s: Shows): List<FloatArray> {
        val out = ArrayList<FloatArray>()
        val inset = if (style == "floating") 8f else 0f
        val flare = if (style == "floating") 0f else FLARE
        for ((zone, all) in rows(s)) {
            val r = row(zone, all, w, s, open = false)
            when (zone) {
                "left" -> if (r.ids.isNotEmpty()) out += floatArrayOf(0f, max(CLOSED + 12f, r.total + EDGE_PAD + INNER_PAD) + inset + flare + r.extra)
                "right" -> if (r.ids.isNotEmpty()) out += floatArrayOf(w - (max(CLOSED + 12f, r.total + EDGE_PAD + INNER_PAD) + inset + flare + r.extra), w)
                else -> { val half = max(CLOSED + 12f, r.total + 2f * INNER_PAD) / 2f + flare; out += floatArrayOf(w / 2f - half, w / 2f + half) }
            }
        }
        return out
    }

    /**
     * The corners open right now, as boxes (left, top, right, bottom) on a screen [w] points wide, the layer being
     * [layerH] tall: what hangs over the floofs under them. A corner opens while the pointer ([cursor], points) is
     * on it, and by itself for a few seconds when the battery runs low.
     */
    fun cornersOpen(w: Float, layerH: Float, cursor: FloatArray?, s: Shows, now: Long): List<FloatArray> {
        if (!s.corners) return emptyList()
        val out = ArrayList<FloatArray>()
        val tall = layerH > compact + 4f
        val notchOpen = reach() > height + 4f
        val inset = if (style == "floating") 8f else 0f
        val flare = if (style == "floating") 0f else FLARE
        for (zone in listOf("left", "right")) {
            val items = zones[zone].orEmpty()
            val low = now < lowUntil && s.battery && "battery" in items
            val c0 = cursor
            // (nothing to work out unless the pointer is up there, or the corner has opened by itself)
            if (!low && (c0 == null || notchOpen || (!tall && c0[1] > height + flare))) continue
            val r = row(zone, items, w, s, open = false)
            if (r.ids.isEmpty()) continue
            // closed, from the side edge: its items, padded; open, 312 wide (344 with the music)
            val closedW = max(CLOSED + 12f, r.total + EDGE_PAD + INNER_PAD) + inset + flare + r.extra
            val openW = (if ("media" in zones[zone].orEmpty()) 344f else 312f) + inset + flare
            val bottom = max(height + flare, layerH - 40f)
            val box = if (zone == "left") floatArrayOf(0f, 0f, openW, bottom) else floatArrayOf(w - openW, 0f, w, bottom)
            val c = cursor
            val onClosed = c != null && c[1] <= height + flare && (if (zone == "left") c[0] <= closedW else c[0] >= w - closedW)
            val onOpen = c != null && tall && c[1] <= bottom && c[0] >= box[0] && c[0] <= box[2]
            if (low || (!notchOpen && (onClosed || onOpen))) out += box
        }
        return out
    }

    private var lastLevel = -1
    private var lowUntil = 0L

    /**
     * The battery now ([level] percent, [bolt]: shown charging): crossing 15% or 5% unplugged, the plugin opens the
     * corner with the battery for six seconds.
     */
    fun battery(level: Int?, bolt: Boolean, now: Long) {
        if (level == null) { lastLevel = -1; return }
        val was = lastLevel
        if (!bolt && was > 0 && ((was > 15 && level <= 15) || (was > 5 && level <= 5))) lowUntil = now + 6_000L
        if (bolt) lowUntil = 0L
        lastLevel = level
    }

    // ---- the rows of items, as the plugin lays them out

    /** The rows: the left corner, the notch and the right corner; with no corners, all of them in the notch. */
    private fun rows(s: Shows): Map<String, List<String>> =
        if (s.corners) zones else mapOf("center" to zones["left"].orEmpty() + zones["center"].orEmpty() + zones["right"].orEmpty())

    private class Row(val ids: List<String>, val x: List<Float>, val w: List<Float>, val total: Float, val extra: Float)

    /** One row: the items with something to show (others take no room, and no spacing either), where each one is. */
    private fun row(zone: String, all: List<String>, w: Float, s: Shows, open: Boolean): Row {
        val ids = ArrayList<String>(); val ws = ArrayList<Float>()
        for (id in all) { val iw = width(id, s); if (iw > 0f) { ids += id; ws += iw } }
        val spacing = if (zone == "center") 10f else 11f
        val total = ws.sum() + spacing * (ids.size - 1).coerceAtLeast(0)
        val inset = if (style == "floating") 8f else 0f
        // (unified: the corners sit 22 further in, while nothing is open)
        val extra = if (style == "unified" && !open) 22f else 0f
        var x = when (zone) {
            "left" -> inset + extra + EDGE_PAD
            "right" -> w - inset - extra - EDGE_PAD - total
            else -> (w - total) / 2f
        }
        val xs = ArrayList<Float>()
        for (iw in ws) { xs += x; x += iw + spacing }
        return Row(ids, xs, ws, total, extra)
    }

    /** One item's width in the closed bar (points), from the plugin's QML. */
    private fun width(id: String, s: Shows): Float = when (id) {
        // Claude's mark, always there (an agent at work or waiting on you makes it wider: not known here)
        "agents" -> 18f
        "clock" -> text(CLOCK.format(s.time).replace("am", "AM").replace("pm", "PM"), 13f)
        "date" -> text(DATE.format(s.time), 13f)
        "wifi" -> 15f
        "volume" -> 15f
        "bluetooth" -> 14f * 0.62f
        // 25 wide, and a bolt after it while charging; none at all on a computer with no battery
        "battery" -> if (!s.battery) 0f else if (s.bolt) 25f + 25f * 0.3f + 25f * 0.08f else 25f
        // a dot for each workspace, the one you're on a short bar
        "workspaces" -> s.dots().let { n -> if (n <= 0) 0f else 16f + 12f * (n - 1) }
        "speed" -> 56f
        // only while music plays, or something uses the microphone or camera
        "media", "privacy" -> 0f
        // a widget of Omarchy's placed on the bar: its own width (not known here)
        else -> if (id.startsWith("w:")) 20f else 0f
    }

    private fun text(t: String, size: Float): Float = textWidth(t, size) ?: guess(t, size)

    companion object {
        const val NAMESPACE = "mike-notch"
        private const val CLOSED = 34f
        private const val ALERT_W = 440f
        private const val ALERT_H = 74f
        private const val OPEN_W = 840f
        private const val EDGE_PAD = 16f
        private const val INNER_PAD = 16f
        private const val FLARE = 12f
        private val DEFAULT = mapOf("left" to listOf("workspaces", "media"), "center" to listOf("agents", "clock", "privacy"),
            "right" to listOf("wifi", "bluetooth", "battery"))
        // the plugin's: "h:mm AP" (7:52 AM) and "ddd d MMM" (Sat 19 Dec)
        private val CLOCK = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
        private val DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

        /**
         * Whether the plugin draws the bolt by the battery: charging, or full while on the charger (UPower's words,
         * read here from the same place it reads them).
         */
        fun bolt(): Boolean = runCatching {
            val all = File("/sys/class/power_supply").listFiles().orEmpty()
            fun read(f: File, n: String) = runCatching { File(f, n).readText().trim() }.getOrNull()
            val bats = all.filter { read(it, "type") == "Battery" && read(it, "scope") != "Device" }
            val mains = all.filter { read(it, "type") == "Mains" || read(it, "type") == "USB" }.any { read(it, "online") == "1" }
            bats.any { read(it, "status") == "Charging" } || (mains && bats.isNotEmpty() && bats.all { read(it, "status") == "Full" })
        }.getOrDefault(false)

        /** A text's width in the plugin's font at [size] pixels, measured when the font is on this computer. */
        fun adwaitaWidth(t: String, size: Float): Float? = runCatching {
            val tf = org.jetbrains.skia.FontMgr.default.matchFamilyStyle("Adwaita Sans", org.jetbrains.skia.FontStyle(600, 5, org.jetbrains.skia.FontSlant.UPRIGHT))
                ?.takeIf { it.familyName.equals("Adwaita Sans", ignoreCase = true) } ?: return null
            // (its digits all as wide, as the plugin asks for: the width of a 0)
            org.jetbrains.skia.Font(tf, size).measureTextWidth(t.map { if (it.isDigit()) '0' else it }.joinToString(""))
        }.getOrNull()

        /** Its width from the letters' usual widths in that font (13 px: "7:52 AM" is 53.6), when it isn't here. */
        fun guess(t: String, size: Float): Float = t.sumOf { c ->
            when {
                c.isDigit() -> 8.0; c == ':' -> 3.9; c == ' ' -> 3.6; c.isUpperCase() -> 11.05; else -> 7.3
            }
        }.toFloat() * size / 13f
    }
}
