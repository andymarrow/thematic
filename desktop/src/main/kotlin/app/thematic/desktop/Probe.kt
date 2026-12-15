package app.thematic.desktop

import java.awt.GraphicsConfiguration
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One display as AWT sees it: where it is (points), its menu bar and Dock insets, and pixels per point. */
data class Display(val box: Box, val top: Float, val bottom: Float, val left: Float, val right: Float, val scale: Float) {
    companion object {
        fun of(gc: GraphicsConfiguration): Display {
            val b = gc.bounds
            val ins = Toolkit.getDefaultToolkit().getScreenInsets(gc)
            return Display(
                Box(b.x.toFloat(), b.y.toFloat(), (b.x + b.width).toFloat(), (b.y + b.height).toFloat()),
                ins.top.toFloat(), ins.bottom.toFloat(), ins.left.toFloat(), ins.right.toFloat(),
                gc.defaultTransform.scaleX.toFloat().coerceAtLeast(1f),
            )
        }

        fun main(): Display = of(GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration)
    }
}

/** Builds a [Desk] from what macOS reports. Cheap parts every call; the Dock and menu bar every two seconds. */
class Probe {
    private var axAt = 0L
    private var dock: List<DockIcon> = emptyList()
    private var bar: List<MenuItem> = emptyList()

    fun read(s: Display): Desk {
        val now = System.currentTimeMillis()
        if (now - axAt > 2000) {
            axAt = now
            dock = runCatching { MacScreen.dockIcons() }.getOrDefault(emptyList()).filter { s.box.contains(it.box.l + it.box.w / 2, it.box.t + it.box.h / 2) }
            bar = runCatching { MacScreen.barItems() }.getOrDefault(emptyList()).filter { s.box.contains(it.box.l + it.box.w / 2, it.box.t + 1f) }
        }
        val raw = MacScreen.windows()
        val menuBar = if (s.top > 0f) s.top else 24f
        val inBar = raw.filter { it.layer == 25 && it.box.t <= s.box.t + 2f && it.box.b <= s.box.t + menuBar + 2f && s.box.contains(it.box.l + 1f, it.box.t + 1f) }
        val items = if (bar.isNotEmpty()) {
            bar + inBar.filter { w -> bar.none { b -> overlap(b.box, w.box) } }.map { MenuItem(BarItem.OTHER, it.box) }
        } else guess(inBar)
        val wins = raw.filter { w ->
            w.layer == 0 && w.alpha > 0.1 && w.box.w > 40f && w.box.h > 40f && w.owner != "Window Server" && w.owner != "Dock" &&
                s.box.contains(w.box.l + w.box.w / 2, w.box.t + 8f)
        }.map { Win(it.id, it.owner, it.box) }
        val dockBox = when {
            dock.isNotEmpty() && s.bottom > 0f -> Box(dock.minOf { it.box.l } - 8f, s.box.b - s.bottom, dock.maxOf { it.box.r } + 8f, s.box.b)
            s.bottom > 0f -> Box(s.box.l, s.box.b - s.bottom, s.box.r, s.box.b)
            else -> null
        }
        // MacBooks with a camera notch have a taller menu bar on the built-in screen
        val notch = if (menuBar >= 30f && s.box.l == 0f && s.box.t == 0f) {
            val cx = (s.box.l + s.box.r) / 2f
            Box(cx - 95f, s.box.t, cx + 95f, s.box.t + menuBar)
        } else null
        val batt = MacScreen.battery()
        return Desk(
            screen = s.box, scale = s.scale, menuBar = menuBar, dock = dockBox,
            dockIcons = dock, barItems = items, notch = notch, windows = wins,
            frontApp = wins.firstOrNull()?.app,
            fullScreen = wins.firstOrNull()?.box?.near(s.box, 2f) == true,
            battery = batt?.first, charging = batt?.second ?: false, online = MacScreen.online(),
        )
    }

    private fun overlap(a: Box, b: Box) = a.l < b.r && b.l < a.r && a.t < b.b && b.t < a.b

    /**
     * Without the Accessibility permission the menu bar items have no names. Control Center's own items, from the
     * right: the clock (the wide one), the Control Center button, then usually the battery and the Wi-Fi.
     */
    private fun guess(inBar: List<MacScreen.RawWin>): List<MenuItem> {
        val cc = inBar.filter { it.owner == "Control Center" || it.owner == "ControlCenter" }.sortedByDescending { it.box.l }
        val clock = cc.firstOrNull { it.box.w > 60f }
        val rest = cc.filter { it !== clock }
        return inBar.map { w ->
            val kind = when {
                w === clock -> BarItem.CLOCK
                rest.size >= 2 && w === rest[1] -> BarItem.BATTERY
                rest.size >= 3 && w === rest[2] -> BarItem.WIFI
                else -> BarItem.OTHER
            }
            MenuItem(kind, w.box)
        }
    }
}

/** The person's choices, kept in ~/Library/Application Support/Floofs. */
class Prefs(private val file: File = defaultFile()) {
    var squad: List<String> = emptyList()
    var size: Float = 1.5f
    var welcomed: Boolean = false
    var hiddenUntil: Long = 0L

    init { load() }

    private fun load() {
        val j = runCatching { JSONObject(file.readText()) }.getOrNull() ?: return
        squad = j.optJSONArray("squad")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        size = j.optDouble("size", 1.5).toFloat()
        welcomed = j.optBoolean("welcomed", false)
        hiddenUntil = j.optLong("hiddenUntil", 0L)
    }

    fun save() {
        runCatching {
            file.parentFile.mkdirs()
            file.writeText(JSONObject().put("squad", JSONArray(squad)).put("size", size.toDouble()).put("welcomed", welcomed)
                .put("hiddenUntil", hiddenUntil).toString(2))
        }.onFailure { Log.w("prefs: $it") }
    }

    companion object {
        fun defaultFile(): File {
            val home = System.getProperty("user.home")
            val dir = if (isMac) File(home, "Library/Application Support/Floofs") else File(home, ".floofs")
            return File(dir, "settings.json")
        }
    }
}
