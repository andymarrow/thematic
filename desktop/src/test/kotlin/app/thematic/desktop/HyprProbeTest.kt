package app.thematic.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Hyprland's answers, in the shape Hyprland gives them (hyprctl -j), read into the floofs' map of the screen: an
 * Omarchy laptop at 1.8x with Waybar along the top, a notification open, tiles side by side, a floating window and
 * the Floofs window itself.
 */
class HyprProbeTest {
    private val display = Display(Box(0f, 0f, 2880f, 1800f), 0f, 0f, 0f, 0f, 1f)

    private fun monitors(scale: Double = 1.8, transform: Int = 0, ws: Int = 1, special: Int = 0) = """
        [{"id": 0, "name": "eDP-1", "description": "Laptop screen", "width": 2880, "height": 1800, "refreshRate": 120.0,
          "x": 0, "y": 0, "activeWorkspace": {"id": $ws, "name": "$ws"}, "specialWorkspace": {"id": $special, "name": "special:scratch"},
          "reserved": [0, 26, 0, 0], "scale": $scale, "transform": $transform, "focused": true, "dpmsStatus": true,
          "vrr": false, "disabled": false}]
    """.trimIndent()

    private fun layers(bottomBar: Boolean = false) = """
        {"eDP-1": {"levels": {
          "0": [{"address": "0x5a1", "x": 0, "y": 0, "w": 1600, "h": 1000, "namespace": "wallpaper", "pid": 900}],
          "1": [],
          "2": [${if (bottomBar) """{"address": "0x5a2", "x": 0, "y": 974, "w": 1600, "h": 26, "namespace": "waybar", "pid": 901}"""
                 else """{"address": "0x5a2", "x": 0, "y": 0, "w": 1600, "h": 26, "namespace": "waybar", "pid": 901}"""},
                {"address": "0x5a3", "x": 1180, "y": 36, "w": 400, "h": 90, "namespace": "notifications", "pid": 902},
                {"address": "0x5a4", "x": 0, "y": 0, "w": 1600, "h": 1000, "namespace": "floofs", "pid": 4242}],
          "3": []}}}
    """.trimIndent()

    private fun client(addr: String, cls: String, x: Int, y: Int, w: Int, h: Int, floating: Boolean = false, ws: Int = 1,
                       focus: Int = 1, full: String = "0", pid: Int = 1000) = """
        {"address": "$addr", "mapped": true, "hidden": false, "at": [$x, $y], "size": [$w, $h],
         "workspace": {"id": $ws, "name": "$ws"}, "floating": $floating, "pseudo": false, "monitor": 0, "class": "$cls",
         "title": "$cls", "initialClass": "$cls", "initialTitle": "$cls", "pid": $pid, "xwayland": false, "pinned": false,
         "fullscreen": $full, "fullscreenClient": 0, "grouped": [], "tags": [], "swallowing": "0x0", "focusHistoryID": $focus,
         "inhibitingIdle": false}
    """.trimIndent()

    // Omarchy's tiles: gaps of 10 outside and 5 inside, under a 26-point bar
    private val tiles = listOf(
        client("0x1001", "Alacritty", 10, 36, 787, 954, focus = 1),
        client("0x1002", "chromium", 802, 36, 788, 474, focus = 2),
        client("0x1003", "obsidian", 802, 515, 788, 475, focus = 3),
    )
    private val floater = client("0x1004", "pavucontrol", 500, 420, 520, 360, floating = true, focus = 0)

    private class Asked(val answers: Map<String, String>) {
        val dispatched = ArrayList<String>()
        fun ask(cmd: String): String? {
            if (cmd.startsWith("dispatch ")) { dispatched += cmd.removePrefix("dispatch "); return "ok" }
            return answers[cmd]
        }
    }

    private fun probe(clients: List<String>, mons: String = monitors(), lay: String = layers()): Pair<HyprProbe, Asked> {
        val a = Asked(mapOf(
            "j/monitors" to mons, "j/layers" to lay, "j/clients" to clients.joinToString(",", "[", "]"),
            "j/getoption xwayland:force_zero_scaling" to """{"option": "xwayland:force_zero_scaling", "int": 1, "set": true}""",
            "j/cursorpos" to """{"x": 820, "y": 300}""",
        ))
        val p = HyprProbe { a.ask(it) }
        p.ourPid = 4242
        return p to a
    }

    @Test
    fun omarchyLaptop() {
        val (p, asked) = probe(tiles + floater + client("0x1005", "Floofs", 802, 515, 788, 475, focus = 4, pid = 4242))
        val d = p.read(display)
        // the screen in Hyprland's points (2880 x 1800 pixels at 1.8x), the bar 26 points tall
        assertEquals(Box(0f, 0f, 1600f, 1000f), d.screen)
        assertEquals(1.8f, d.scale, 0.001f)
        assertEquals(26f, d.menuBar)
        assertFalse(d.trayBelow)
        assertEquals(47, p.barCut)
        assertTrue(p.xZero)
        // in front: the floating window; the tile with another right above it isn't somewhere to sit
        val apps = d.windows.map { it.app }
        assertEquals("pavucontrol", apps.first())
        assertTrue("Alacritty" in apps && "chromium" in apps)
        assertFalse("obsidian" in apps, "a tile pressed under another isn't a seat: $apps")
        assertTrue(p.floating)
        assertEquals("pavucontrol", d.frontApp)
        // Waybar's own settings aren't here: the clock in the middle, the battery and Wi-Fi at the right end
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertTrue(clock.l < 800f && clock.r > 800f, "clock $clock")
        d.barItems.firstOrNull { it.kind == BarItem.WIFI }?.let { assertTrue(it.box.l > 1400f, "wifi ${it.box}") }
        // the notification: the floofs step aside under it (in the layer's pixels); the floofs' own layer isn't one
        assertEquals(1, p.popups.size)
        val n = p.popups.first()
        assertEquals(1180 * 1.8f, n[0].toFloat(), 2f); assertEquals(36 * 1.8f, n[1].toFloat(), 2f)
        assertEquals(1580 * 1.8f, n[2].toFloat(), 3f); assertEquals(126 * 1.8f, n[3].toFloat(), 3f)
        // the Floofs window floats, in the middle under the bar
        assertTrue(asked.dispatched.any { it == "setfloating address:0x1005" }, "${asked.dispatched}")
        // ...once: it isn't floated again if it's put back in a tile
        p.read(display)
        assertEquals(1, asked.dispatched.count { it.startsWith("setfloating") })
        // the cursor, in points on this screen
        val c = assertNotNull(p.cursor())
        assertEquals(820f, c[0]); assertEquals(300f, c[1])
    }

    @Test
    fun fullScreenAndMaximised() {
        assertTrue(probe(tiles + client("0x2001", "mpv", 0, 0, 1600, 1000, focus = 0, full = "2")).first.read(display).fullScreen)
        // Hyprland's "maximise" (1) keeps the bar: not a reason to hide
        assertFalse(probe(tiles + client("0x2001", "mpv", 10, 36, 1580, 954, focus = 0, full = "1")).first.read(display).fullScreen)
        // older Hyprland said it as true or false
        assertTrue(probe(tiles + client("0x2001", "mpv", 0, 0, 1600, 1000, focus = 0, full = "true")).first.read(display).fullScreen)
    }

    @Test
    fun otherWorkspacesAndTheSpecialOne() {
        val away = client("0x3001", "away", 100, 400, 600, 400, floating = true, ws = 3, focus = 5)
        val scratch = client("0x3002", "scratch", 300, 300, 800, 500, floating = true, ws = -98, focus = 6)
        val d = probe(tiles + away + scratch).first.read(display)
        assertFalse(d.windows.any { it.app == "away" })
        assertFalse(d.windows.any { it.app == "scratch" })
        // the scratchpad open over the workspace: its window is in front
        val d2 = probe(tiles + away + scratch, mons = monitors(special = -98)).first.read(display)
        assertEquals("scratch", d2.windows.first().app)
    }

    @Test
    fun barAlongTheBottom() {
        val d = probe(tiles, lay = layers(bottomBar = true)).first.read(display)
        assertEquals(0f, d.menuBar)
        assertTrue(d.trayBelow)
        assertEquals(974f, assertNotNull(d.dock).t)
        assertTrue(d.barItems.any { it.kind == BarItem.CLOCK && it.box.t == 974f })
    }

    @Test
    fun turnedScreen() {
        val d = probe(tiles, mons = monitors(scale = 1.0, transform = 1)).first.read(display)
        assertEquals(1800f, d.screen.w); assertEquals(2880f, d.screen.h)
    }

    @Test
    fun waybarSettingsWithComments() {
        val home = createTempDir("floofs-home")
        val old = System.getProperty("user.home")
        try {
            File(home, ".config/waybar").mkdirs()
            File(home, ".config/waybar/config.jsonc").writeText("""
                // Omarchy's bar (abridged)
                {
                  "layer": "top", /* a comment */ "position": "top",
                  "modules-left": ["custom/omarchy", "hyprland/workspaces"],
                  "modules-center": ["clock", "custom/update"],
                  "modules-right": ["group/tray-expander", "bluetooth", "network", "pulseaudio", "cpu", "battery",],
                  "custom/omarchy": { "on-click": "xdg-open https://omarchy.org//manual" },
                }
            """.trimIndent())
            System.setProperty("user.home", home.absolutePath)
            if (System.getenv("XDG_CONFIG_HOME") != null) return
            val lay = assertNotNull(HyprProbe.BarLayout.read())
            val bat = assertNotNull(lay.place(BarItem.BATTERY, 0f, 1600f, 26f))
            val net = assertNotNull(lay.place(BarItem.WIFI, 0f, 1600f, 26f))
            val clock = assertNotNull(lay.place(BarItem.CLOCK, 0f, 1600f, 26f))
            assertTrue(bat[1] > 1580f && bat[0] > 1540f, "battery at the right end: ${bat.toList()}")
            assertTrue(net[1] < bat[0] && net[0] > 1450f, "network a few modules in: ${net.toList()}")
            assertTrue(clock[0] < 800f && clock[1] > 800f)
        } finally {
            System.setProperty("user.home", old)
            home.deleteRecursively()
        }
    }
}
