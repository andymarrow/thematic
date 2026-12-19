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

    private fun monitors(scale: Double = 1.8, transform: Int = 0, ws: Int = 1, special: Int = 0, reserved: String = "0, 26, 0, 0") = """
        [{"id": 0, "name": "eDP-1", "description": "Laptop screen", "width": 2880, "height": 1800, "refreshRate": 120.0,
          "x": 0, "y": 0, "activeWorkspace": {"id": $ws, "name": "$ws"}, "specialWorkspace": {"id": $special, "name": "special:scratch"},
          "reserved": [$reserved], "scale": $scale, "transform": $transform, "focused": true, "dpmsStatus": true,
          "vrr": false, "disabled": false}]
    """.trimIndent()

    private fun layers(bottomBar: Boolean = false, barY: Int = 974, more2: String = "", more3: String = "") = """
        {"eDP-1": {"levels": {
          "0": [{"address": "0x5a1", "x": 0, "y": 0, "w": 1600, "h": 1000, "namespace": "wallpaper", "pid": 900}],
          "1": [],
          "2": [${if (bottomBar) """{"address": "0x5a2", "x": 0, "y": $barY, "w": 1600, "h": 26, "namespace": "waybar", "pid": 901}"""
                 else """{"address": "0x5a2", "x": 0, "y": 0, "w": 1600, "h": 26, "namespace": "waybar", "pid": 901}"""},
                {"address": "0x5a3", "x": 1180, "y": 36, "w": 400, "h": 90, "namespace": "notifications", "pid": 902, "alpha": 1.0},
                {"address": "0x5a4", "x": 0, "y": 0, "w": 1600, "h": 1000, "namespace": "floofs", "pid": 4242},
                {"address": "0x5a5", "x": 0, "y": 740, "w": 1600, "h": 260, "namespace": "omarchy-dock", "pid": 903, "alpha": 1.0},
                {"address": "0x5a6", "x": 600, "y": 300, "w": 400, "h": 300, "namespace": "walker", "pid": 904, "alpha": 0.0}$more2],
          "3": [$more3]}}}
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

    private class Asked(val answers: MutableMap<String, String>, val lua: Boolean = false) {
        val dispatched = ArrayList<String>()
        fun ask(cmd: String): String? {
            if (cmd.startsWith("dispatch ")) {
                val d = cmd.removePrefix("dispatch ")
                dispatched += d
                // Hyprland with a Lua config takes only Lua (src/ipc/s1/Commands.cpp, 0.57)
                return if (!lua || d.startsWith("hl.dsp.")) "ok"
                else "error: [string \"return hl.dispatch(setfloating ...)\"]\n\n → Note: dispatch in lua is a shorthand for hl.dispatch(...), your syntax might need to be updated."
            }
            return answers[cmd]
        }
    }

    private fun probe(clients: List<String>, mons: String = monitors(), lay: String = layers(), lua: Boolean = false, room: Int = 0): Pair<HyprProbe, Asked> {
        val a = Asked(mutableMapOf(
            "j/monitors" to mons, "j/layers" to lay, "j/clients" to clients.joinToString(",", "[", "]"),
            "j/getoption xwayland:force_zero_scaling" to """{"option": "xwayland:force_zero_scaling", "int": 1, "set": true}""",
            "j/cursorpos" to """{"x": 820, "y": 300}""",
        ), lua)
        val p = HyprProbe({ a.ask(it) }, { room })
        p.ourPid = 4242
        p.hangGraceMs = 0L; p.dropGraceMs = 0L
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
        // tiles right under the bar: hanging from it would cover their tabs and buttons, so the floofs sit below
        assertTrue(d.trayBelow)
        assertTrue(d.barItems.isEmpty(), "${d.barItems}")
        assertEquals(47, p.barCut)
        assertTrue(p.xZero)
        // in front: the floating window; the tile with another right above it isn't somewhere to sit
        val apps = d.windows.map { it.app }
        assertEquals("pavucontrol", apps.first())
        assertTrue("Alacritty" in apps && "chromium" in apps)
        assertFalse("obsidian" in apps, "a tile pressed under another isn't a seat: $apps")
        assertTrue(p.floating)
        assertEquals("pavucontrol", d.frontApp)
        // the notification: the floofs step aside under it (in the layer's pixels); not their own layer, not the
        // dock (it reaches high above its icons for its menus), not a launcher faded out
        assertEquals(1, p.popups.size, p.popups.joinToString { it.toList().toString() })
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
        val d = probe(tiles, lay = layers(bottomBar = true), mons = monitors(reserved = "0, 0, 0, 26")).first.read(display)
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
    fun hangOnlyWhereNothingIsUnderTheBar() {
        // an empty workspace but for a floating window lower down: the bar is clear, the floofs hang from it
        val d = probe(listOf(floater)).first.read(display)
        assertFalse(d.trayBelow)
        // Waybar's own settings aren't here: the clock in the middle, the battery and Wi-Fi at the right end
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertTrue(clock.l < 800f && clock.r > 800f, "clock $clock")
        d.barItems.firstOrNull { it.kind == BarItem.WIFI }?.let { assertTrue(it.box.l > 1400f, "wifi ${it.box}") }
        // a floating window right under the bar: they come down
        assertTrue(probe(listOf(client("0x4001", "kitty", 300, 40, 600, 400, floating = true, focus = 0))).first.read(display).trayBelow)
        // with a moment's grace each way, so passing through a workspace doesn't send them up and down
        val (p, _) = probe(tiles)
        p.dropGraceMs = 600L; p.hangGraceMs = 2500L
        assertTrue(p.read(display).trayBelow)
    }

    @Test
    fun luaHyprlandFloatsItsOwnWay() {
        val (p, asked) = probe(tiles + client("0x1005", "Floofs", 802, 515, 788, 475, focus = 4, pid = 4242), lua = true)
        p.read(display)
        assertEquals("setfloating address:0x1005", asked.dispatched.first())
        // floated (Lua knows "enable", not "set"), then its own size, in the middle (it would keep the tile's size,
        // around the tile's middle)
        assertEquals(listOf(
            "hl.dsp.window.float({ action = \"enable\", window = \"address:0x1005\" })",
            "hl.dsp.window.resize({ x = 1300, y = 838, window = \"address:0x1005\" })",
            "hl.dsp.window.center({ window = \"address:0x1005\" })",
        ), asked.dispatched.drop(1))
    }

    // the floofs' own room, 40 points along the bottom, where Hyprland put it
    private val roomLayer = """, {"address": "0x5b1", "x": 0, "y": 960, "w": 1600, "h": 40, "namespace": "floofs-room", "pid": 4242}"""

    @Test
    fun theirOwnRoomAlongTheBottom() {
        // an empty workspace but for a floating window: with a room of their own the floofs never hang from the bar,
        // even when nothing is under it; they live on the floor, the clock, battery and Wi-Fi ones too
        val d = probe(listOf(floater), lay = layers(more2 = roomLayer), mons = monitors(reserved = "0, 26, 0, 40"), room = 40).first.read(display)
        assertTrue(d.trayBelow)
        assertEquals(26f, d.menuBar)
        // the room isn't a bar along the bottom: the floor is the screen's edge
        assertEquals(999f, assertNotNull(d.dock).t)
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertEquals(999f, clock.t)
        assertTrue(clock.l < 800f && clock.r > 800f, "clock $clock")
        // a room asked for but not placed yet: the same
        val d2 = probe(tiles, mons = monitors(reserved = "0, 26, 0, 40"), room = 40).first.read(display)
        assertTrue(d2.trayBelow); assertEquals(999f, assertNotNull(d2.dock).t)
    }

    @Test
    fun roomOverABarAlongTheBottom() {
        // the bar was there first: Hyprland keeps it at the edge and puts the room just above it; the floofs stand
        // on the bar, in their room
        val above = roomLayer.replace("\"y\": 960", "\"y\": 934")
        val (p, _) = probe(tiles, lay = layers(bottomBar = true, more2 = above), mons = monitors(reserved = "0, 0, 0, 66"), room = 40)
        val d = p.read(display)
        assertEquals(974f, assertNotNull(d.dock).t)
        assertTrue(d.barItems.any { it.kind == BarItem.CLOCK && it.box.t == 974f })
        assertFalse(p.roomUnderBar)
        // the bar opened again after the room (a new look), and Hyprland put the room under it: the room is made anew
        val (q, _) = probe(tiles, lay = layers(bottomBar = true, barY = 934, more2 = roomLayer), mons = monitors(reserved = "0, 0, 0, 66"), room = 40)
        val e = q.read(display)
        assertTrue(q.roomUnderBar)
        // (meanwhile the bar is a bar, not something open over the floofs)
        assertEquals(1, q.popups.size)
        assertTrue(e.trayBelow)
    }

    @Test
    fun omarchy4NotificationColumn() {
        // Omarchy 4 keeps one see-through layer down the right for its notifications, there all the time: not a popup
        val column = """{"address": "0x5c1", "x": 1010, "y": 0, "w": 590, "h": 1000, "namespace": "omarchy-notifications", "pid": 905, "alpha": 1.0}"""
        val (p, _) = probe(tiles, lay = layers(more3 = column))
        p.read(display)
        assertEquals(1, p.popups.size, p.popups.joinToString { it.toList().toString() })
    }

    @Test
    fun specialWorkspaceByName() {
        // Hyprland 0.57: a special workspace has a name and no number
        val mons = monitors().replace("\"specialWorkspace\": {\"id\": 0, \"name\": \"special:scratch\"}", "\"specialWorkspace\": {\"name\": \"special:scratchpad\"}")
        val scratch = client("0x3002", "scratch", 300, 300, 800, 500, floating = true, focus = 6).replace("\"workspace\": {\"id\": 1, \"name\": \"1\"}", "\"workspace\": {\"name\": \"special:scratchpad\"}")
        val d = probe(tiles + scratch, mons = mons).first.read(display)
        assertEquals("scratch", d.windows.first().app)
    }

    @Test
    fun aSlowAnswerKeepsTheWindows() {
        val (p, asked) = probe(tiles + floater)
        assertEquals(3, p.read(display).windows.size)
        // Hyprland busy for a moment: no answer in time; the windows are where they were, not gone
        asked.answers.remove("j/clients")
        assertEquals(3, p.read(display).windows.size)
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
