package app.thematic.desktop

import org.json.JSONObject
import java.io.File
import kotlin.math.max
import kotlin.math.min

/**
 * The Notch plugin for Omarchy 4 (github.com/mikaelendale/omarchy-notch): it replaces the top bar with a notch in the
 * middle and a corner on each side, and keeps its settings in ~/.local/state/mike-notch. Its layer ("mike-notch") is
 * on the overlay level, the width of the screen, and as tall as the open notch while it's open; the room it keeps at
 * the top is the closed notch's height (34 points, and 8 more when it floats), or none in its "full screen" mode.
 *
 * Read from its own files: where the time, the Wi-Fi and the battery are (the left corner, the notch or the right
 * corner, in which order), how it hangs (attached, floating, unified), and how far down the notch reaches now
 * (closed, a toast, or open). Sizes are the plugin's own (Notch.qml, Ear.qml, StatusItem.qml).
 */
class HyprNotch(private val home: File = File(System.getProperty("user.home"), ".local/state/mike-notch")) {
    private var prefsAt = 0L
    private var zones: Map<String, List<String>> = DEFAULT
    private var floating = false

    /** The plugin's settings again, every few seconds (its editor can change them any time). */
    fun refresh(now: Long) {
        if (now - prefsAt < 5_000L) return
        prefsAt = now
        val p = runCatching { JSONObject(File(home, "prefs.json").readText()) }.getOrNull()
        floating = p?.optString("notchStyle") == "floating"
        val lay = p?.optJSONObject("layout")
        zones = if (lay == null) DEFAULT else listOf("left", "center", "right").associateWith { z ->
            lay.optJSONArray(z)?.let { a -> (0 until a.length()).map { a.optString(it) } } ?: emptyList()
        }.takeIf { it.values.any { l -> l.isNotEmpty() } } ?: DEFAULT
    }

    /** Space between the top edge and the bar when it floats (points). */
    val gap: Float get() = if (floating) 8f else 0f

    /** The closed bar's height from the top edge (points): what the floofs stand below. */
    val height: Float get() = gap + CLOSED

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
        // a toast is 440 wide and 74 tall; open, it's at least 840 wide (as wide as its cards need)
        val nw = if (r <= gap + ALERT_H + 4f) ALERT_W else min(w - 40f, max(OPEN_W, w * 0.5f))
        return floatArrayOf((w - nw) / 2f, 0f, (w + nw) / 2f, r)
    }

    /** Where [item] is along the top on a screen [w] points wide (left, right), or null if it isn't shown. */
    fun place(item: BarItem, w: Float): FloatArray? {
        val id = when (item) { BarItem.CLOCK -> "clock"; BarItem.WIFI -> "wifi"; BarItem.BATTERY -> "battery"; else -> return null }
        val inset = if (floating) 8f else 0f
        for ((zone, all) in zones) {
            if (id !in all) continue
            // (items with nothing to show take no room, and no spacing either)
            val ids = all.filter { it == id || (WIDE[it] ?: 20f) > 0f }
            val i = ids.indexOf(id)
            val widths = ids.map { WIDE[it] ?: 20f }
            val spacing = if (zone == "center") 10f else 11f
            // the corners: from the screen's side edge in (16 points of padding); the notch: centred
            var x = when (zone) {
                "left" -> inset + EDGE_PAD
                "right" -> w - inset - EDGE_PAD - widths.sum() - spacing * (ids.size - 1)
                else -> (w - widths.sum() - spacing * (ids.size - 1)) / 2f
            }
            for (k in 0 until i) x += widths[k] + spacing
            return floatArrayOf(x, x + widths[i])
        }
        return null
    }

    companion object {
        const val NAMESPACE = "mike-notch"
        private const val CLOSED = 34f
        private const val ALERT_W = 440f
        private const val ALERT_H = 74f
        private const val OPEN_W = 840f
        private const val EDGE_PAD = 16f
        private val DEFAULT = mapOf("left" to listOf("workspaces", "media"), "center" to listOf("agents", "clock", "privacy"),
            "right" to listOf("wifi", "bluetooth", "battery"))
        /**
         * Each item's width in the closed bar (points): icons at their size, the time as "8:38 PM". Items that show
         * only now and then (the agents' mark, the privacy dots) count as nothing: the time is then in the middle.
         */
        private val WIDE = mapOf("wifi" to 16f, "bluetooth" to 10f, "battery" to 32f, "volume" to 16f, "clock" to 58f,
            "date" to 70f, "speed" to 56f, "agents" to 0f, "privacy" to 0f, "workspaces" to 70f, "media" to 0f)
    }
}
