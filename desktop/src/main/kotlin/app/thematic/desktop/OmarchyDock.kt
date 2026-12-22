package app.thematic.desktop

import org.json.JSONObject
import java.io.File
import kotlin.math.floor
import kotlin.math.max

/**
 * Omarchy 4's dock (its shell's dock plugin, `shell/plugins/dock/DockWindow.qml`): a layer along the bottom, as wide
 * as the screen and 200 points tall (room for its menus), keeping no room of its own, with its icons in one row in
 * the middle of its bottom edge. Hyprland says only where the layer is. Where the icons are is worked out the way the
 * dock lays them out, from Omarchy's own settings:
 * - how many apps are pinned, where the dock is and when it's out: `~/.config/omarchy/shell.json` ("dock": position,
 *   visibility, pinned), else Omarchy's defaults (`$OMARCHY_PATH/config/omarchy/shell.json`);
 * - how big the theme makes things: `shell.toml`'s `[font] base-size` and `[spacing]` (the theme's, in
 *   `~/.local/state/omarchy/current/theme`, then the person's own in `~/.config/omarchy`).
 *
 * One slot per app (the apps button, the pinned apps, then running apps that aren't pinned), each an icon 36 points
 * across at the stock text size and 6 points of room on each side; the row is a slot tall plus a 3-point gap at the
 * screen's edge. Everything grows with the text size.
 */
object OmarchyDock {
    const val NAMESPACE = "omarchy-dock"
    /** Omarchy's own pinned apps (its stock shell.json): what to go by when no settings can be read. */
    private const val STOCK_PINNED = 8

    data class Settings(
        val position: String = "bottom",
        /** "always", "first-app" (out until the workspace has a window: Omarchy's choice), "hidden" or "off". */
        val visibility: String = "first-app",
        val pinned: List<String> = emptyList(),
        val pinnedKnown: Boolean = false,
        val fontBase: Int = 12,
        val spacingScale: Float = 1f,
        val spacingWithFont: Boolean = true,
        val xs: Float? = null,
        val md: Float? = null,
    ) {
        val pinnedCount get() = if (pinnedKnown) pinned.size else STOCK_PINNED
    }

    /** JavaScript's Math.round, which the dock's sizes go through. */
    private fun jsRound(v: Float): Int = floor(v + 0.5f).toInt()

    private fun fontScale(s: Settings): Float = max(1f / 12f, s.fontBase / 12f)

    private fun space(s: Settings, px: Float, override: Float?): Int {
        if (override != null && override >= 0f) return jsRound(override)
        val n = px * s.spacingScale * (if (s.spacingWithFont) fontScale(s) else 1f)
        return if (n <= 0f) 0 else max(1, jsRound(n))
    }

    /** One slot's size (an icon and the room around it), in points. */
    fun slot(s: Settings): Int = jsRound(36f * fontScale(s)) + space(s, 6f, s.md) * 2

    /** The gap between the icons and the screen's edge, in points. */
    fun gap(s: Settings): Int = space(s, 3f, s.xs)

    /**
     * Where the row of icons is while the dock is out along the bottom: [slots] slots across the middle of the
     * [layer]'s bottom edge, a slot and the gap tall. (A dock along another edge: null; the floofs don't meet it.)
     */
    fun row(layer: Box, s: Settings, slots: Int): Box? {
        if (s.position != "bottom" || slots <= 0) return null
        val w = (slots * slot(s)).toFloat(); val h = (slot(s) + gap(s)).toFloat()
        val l = layer.l + floor((layer.w - w) / 2f)
        return Box(l, layer.b - h, l + w, layer.b)
    }

    /**
     * Whether the icons are out: always (but for a maximized window, which hides it), until the workspace has a window
     * ("first-app"), or only while the pointer is at the edge ("hidden": taken as away). A window filling the screen
     * covers it either way.
     */
    fun out(s: Settings, occupied: Boolean, maximized: Boolean, fullScreen: Boolean): Boolean = when {
        fullScreen -> false
        s.visibility == "always" -> !maximized
        s.visibility == "first-app" -> !occupied && !maximized
        else -> false
    }

    /**
     * Whether [app] (a window's class) is one of the pinned apps, as near as can be told from outside: the dock knows
     * apps by their desktop entry, windows by their class, and a pinned "omarchy-browser" is whichever browser is
     * the default. Not told apart, a running app counts as a slot of its own: the row is then taken as wider than it
     * may be, never narrower.
     */
    fun pinned(s: Settings, app: String): Boolean {
        val a = app.lowercase().removeSuffix(".desktop")
        if (a.isEmpty()) return true
        return s.pinned.any { p ->
            val q = p.lowercase().removeSuffix(".desktop").removePrefix("org.omarchy.")
            q == a || q.endsWith(".$a") || a.endsWith(".$q")
        }
    }

    // ---------------------------------------------------------------- Omarchy's settings

    fun read(home: String = System.getProperty("user.home"), omarchyPath: String? = System.getenv("OMARCHY_PATH")): Settings {
        val root = omarchyPath?.takeIf { it.startsWith("/") } ?: "$home/.local/share/omarchy"
        val user = json(File(home, ".config/omarchy/shell.json"))?.optJSONObject("dock")
        val stock = json(File(root, "config/omarchy/shell.json"))?.optJSONObject("dock")
        fun pick(key: String): Any? = user?.opt(key)?.takeIf { it != JSONObject.NULL } ?: stock?.opt(key)?.takeIf { it != JSONObject.NULL }
        val position = (pick("position") as? String)?.trim()?.lowercase()?.takeIf { it in setOf("top", "bottom", "left", "right") } ?: "bottom"
        val vis = (pick("visibility") as? String)?.trim()?.lowercase()?.takeIf { it in setOf("always", "first-app", "hidden", "off") }
            ?: if (pick("autohide") == true) "hidden" else "first-app"
        val list = (user?.optJSONArray("pinned") ?: stock?.optJSONArray("pinned"))
        val pinned = list?.let { a -> (0 until a.length()).map { a.optString(it).trim().removeSuffix(".desktop") }.filter { it.isNotEmpty() }.distinct() }
        val toml = HashMap<String, String>()
        toml += toml(File(home, ".local/state/omarchy/current/theme/shell.toml"))
        toml += toml(File(home, ".config/omarchy/shell.toml"))
        fun bool(v: String?, d: Boolean) = when (v?.lowercase()) { "true" -> true; "false" -> false; else -> d }
        return Settings(
            position = position, visibility = vis, pinned = pinned.orEmpty(), pinnedKnown = pinned != null,
            fontBase = toml["font.base-size"]?.toIntOrNull()?.coerceAtLeast(1) ?: 12,
            spacingScale = toml["spacing.scale"]?.toFloatOrNull()?.takeIf { it >= 0f } ?: 1f,
            spacingWithFont = bool(toml["spacing.scale-with-font"], true),
            xs = toml["spacing.xs"]?.toFloatOrNull(), md = toml["spacing.md"]?.toFloatOrNull(),
        )
    }

    private fun json(f: File): JSONObject? = runCatching { if (f.isFile) JSONObject(f.readText()) else null }.getOrNull()

    /** shell.toml as "section.key" to its value (quotes and comments taken off), the way the shell reads it. */
    internal fun toml(f: File): Map<String, String> {
        if (!f.isFile) return emptyMap()
        val out = HashMap<String, String>()
        var section = ""
        for (raw in runCatching { f.readLines() }.getOrDefault(emptyList())) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            if (line.startsWith("[") && line.endsWith("]")) { section = line.substring(1, line.length - 1).trim(); continue }
            val eq = line.indexOf('=')
            if (eq <= 0 || section.isEmpty()) continue
            var v = line.substring(eq + 1).trim()
            v = if (v.startsWith("\"")) v.substring(1).substringBefore('"') else v.substringBefore('#').trim()
            out["$section.${line.substring(0, eq).trim()}"] = v
        }
        return out
    }
}
