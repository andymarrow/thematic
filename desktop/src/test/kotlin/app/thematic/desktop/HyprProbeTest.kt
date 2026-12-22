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
        val asked = ArrayList<String>()
        fun ask(cmd: String): String? {
            asked += cmd
            // (Lua's own command; hyprlang Hyprland's "keyword" for settings and rules)
            if (cmd.startsWith("eval ")) return if (lua) "ok" else "eval is only supported with the lua config manager"
            if (cmd.startsWith("keyword ")) return if (lua) "unknown request" else "ok"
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

    private fun probe(clients: List<String>, mons: String = monitors(), lay: String = layers(), lua: Boolean = false, room: Int = 0,
                      roomTop: Boolean = false, notch: HyprNotch = HyprNotch(createTempDir("no-notch"))): Pair<HyprProbe, Asked> {
        val a = Asked(mutableMapOf(
            "j/monitors" to mons, "j/layers" to lay, "j/clients" to clients.joinToString(",", "[", "]"),
            "j/getoption xwayland:force_zero_scaling" to """{"option": "xwayland:force_zero_scaling", "int": 1, "set": true}""",
            "j/cursorpos" to """{"x": 820, "y": 300}""",
        ), lua)
        val p = HyprProbe({ a.ask(it) }, { room }, { roomTop }, notch)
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
        // on Hyprland the floofs never hang from the bar (the tiles are right under it): all on the floor, the clock,
        // battery and Wi-Fi ones below where those are on the bar
        assertTrue(d.trayBelow)
        assertEquals(999f, assertNotNull(d.dock).t)
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertTrue(clock.l < 800f && clock.r > 800f && clock.t == 999f, "clock $clock")
        assertEquals(47, p.barCut)
        assertTrue(p.xZero)
        // nowhere to sit: a tile's top is right under the bar or another tile, and above the floating window is a
        // tile's work
        assertTrue(d.windows.isEmpty(), "${d.windows.map { it.app }}")
        assertTrue(p.floating)
        assertEquals("pavucontrol", d.frontApp)
        // the notification: the floofs step aside under it (in the layer's pixels); not their own layer, not a
        // launcher faded out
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
        val d = probe(listOf(away, scratch)).first.read(display)
        assertFalse(d.windows.any { it.app == "away" })
        assertFalse(d.windows.any { it.app == "scratch" })
        // the scratchpad open over the workspace: its window is in front
        val d2 = probe(listOf(away, scratch), mons = monitors(special = -98)).first.read(display)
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
    fun neverHangingEvenOnAnEmptyWorkspace() {
        // an empty workspace but for a floating window lower down: the bar is clear, and still they stay down (a
        // window opening under the bar would have them falling through it)
        val d = probe(listOf(floater)).first.read(display)
        assertTrue(d.trayBelow)
        // Waybar's own settings aren't here: the clock in the middle, the battery and Wi-Fi at the right end
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertTrue(clock.l < 800f && clock.r > 800f, "clock $clock")
        d.barItems.firstOrNull { it.kind == BarItem.WIFI }?.let { assertTrue(it.box.l > 1400f, "wifi ${it.box}") }
        // nothing but the desktop above the floating window: somewhere to sit
        assertEquals(listOf("pavucontrol"), d.windows.map { it.app })
        // one right under the bar: not (no room above it)
        assertTrue(probe(listOf(client("0x4001", "kitty", 300, 40, 600, 400, floating = true, focus = 0))).first.read(display).windows.isEmpty())
    }

    @Test
    fun luaHyprlandFloatsItsOwnWay() {
        val (p, asked) = probe(tiles + client("0x1005", "Floofs", 802, 515, 788, 475, focus = 4, pid = 4242), lua = true)
        p.read(display)
        // floated (Lua knows "enable", not "set"), then its own size, in the middle between the bar and the floofs'
        // room (it would keep the tile's size, around the tile's middle), leaving room above it for a floof to sit
        // on it (78 points: a floof's 72, and a little more, 20 of them the window's own margin)
        assertEquals(listOf(
            "hl.dsp.window.float({ action = \"enable\", window = \"address:0x1005\" })",
            "hl.dsp.window.resize({ x = 1300, y = 780, window = \"address:0x1005\" })",
            // (to the very place: Hyprland's "center" would use the room it keeps now, before the floofs' room)
            "hl.dsp.window.move({ x = 150, y = 104, window = \"address:0x1005\" })",
        ), asked.dispatched)
        // and from the start next time: a rule for this session, in Lua
        p.floatRule()
        assertTrue(asked.asked.any { it.startsWith("eval hl.window_rule({ name = \"floofs-window\", match = { class = \"^(Floofs)$\" }, float = true, center = true })") }, "${asked.asked}")
        // hyprlang Hyprland: its own words
        val (q, asked2) = probe(tiles)
        q.read(display); q.floatRule()
        assertTrue("keyword windowrule float on, match:class ^(Floofs)$" in asked2.asked, "${asked2.asked}")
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
        assertFalse(p.roomMisplaced)
        // the bar opened again after the room (a new look), and Hyprland put the room under it: the room is made anew
        val (q, _) = probe(tiles, lay = layers(bottomBar = true, barY = 934, more2 = roomLayer), mons = monitors(reserved = "0, 0, 0, 66"), room = 40)
        val e = q.read(display)
        assertTrue(q.roomMisplaced)
        // (meanwhile the bar is a bar, not something open over the floofs)
        assertEquals(1, q.popups.size)
        assertTrue(e.trayBelow)
    }

    @Test
    fun aDockAlongTheBottomMeansNoRoom() {
        // Omarchy 4's dock along the bottom (it keeps no room of its own; the pointer at the bottom edge brings it
        // back, and a room there would push it up): the floofs keep no room, they stand on the screen's bottom edge
        // over the windows (as on a Mac); floating windows are seats by the usual rules
        val dock = """, {"address": "0x5d1", "x": 0, "y": 740, "w": 1600, "h": 260, "namespace": "omarchy-dock", "pid": 906, "alpha": 1.0}"""
        val (p, _) = probe(tiles + floater, lay = layers(more2 = dock))
        val d = p.read(display)
        assertTrue(p.dockBelow)
        assertEquals(999f, assertNotNull(d.dock).t)
        assertFalse(d.floorUp)
        assertEquals(0f, d.roomTop)
        assertEquals(0, p.fxCut)
        // the clock floof on the floor, under the clock
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertTrue(clock.l < 800f && clock.r > 800f && clock.t == 999f, "clock $clock")
        // ...also when a room along the bottom lifted it first (the room then goes)
        val lifted = dock.replace("\"y\": 740", "\"y\": 644")
        val (q, _) = probe(tiles, lay = layers(more2 = lifted + roomLayer), mons = monitors(reserved = "0, 26, 0, 96"), room = 96)
        q.read(display)
        assertTrue(q.dockBelow)
        // the Floofs window: under the bar, room above it for a floof, nothing kept for a room below it
        val box = assertNotNull(p.windowBox())
        assertTrue(box[1] > 26f + 60f && box[1] + box[3] <= 1000f - 20f, "window ${box.toList()}")
        // a dock down a side leaves the bottom edge alone; a narrow one on the overlay level (nwg-dock) along the bottom doesn't
        val side = """, {"address": "0x5d3", "x": 0, "y": 26, "w": 220, "h": 974, "namespace": "omarchy-dock", "pid": 906}"""
        val (sd, _) = probe(tiles, lay = layers(more2 = side))
        sd.read(display)
        assertFalse(sd.dockBelow)
        val nwg = """{"address": "0x5d4", "x": 600, "y": 930, "w": 400, "h": 70, "namespace": "nwg-dock", "pid": 907}"""
        val (nd, _) = probe(tiles, lay = layers(more3 = nwg))
        nd.read(display)
        assertTrue(nd.dockBelow)
        // Omarchy 4's grid of apps (a "dock" layer over the whole screen, for a moment) isn't a dock along the bottom
        val grid = """, {"address": "0x5d2", "x": 0, "y": 0, "w": 1600, "h": 1000, "namespace": "omarchy-dock-apps", "pid": 906}"""
        val (g, _) = probe(tiles, lay = layers(more3 = grid.removePrefix(", ")))
        g.read(display)
        assertFalse(g.dockBelow)
    }

    @Test
    fun notInFrontOfTheDocksIcons() {
        // Omarchy 4's dock out on an empty workspace: its icons in a row in the middle of the bottom edge (9 slots of
        // 48 points: the apps button and Omarchy's eight pinned apps). A click there is for an app, and the floofs are
        // drawn above the dock: they keep off the row (and a slot past each end, where its menus open), and the clock
        // floof sits beside it rather than under the clock
        val home = createTempDir("floofs-home")
        val old = System.getProperty("user.home")
        try {
            System.setProperty("user.home", home.absolutePath)
            val dock = """, {"address": "0x5d1", "x": 0, "y": 740, "w": 1600, "h": 260, "namespace": "omarchy-dock", "pid": 906, "alpha": 1.0}"""
            val (p, _) = probe(emptyList(), lay = layers(more2 = dock))
            val d = p.read(display)
            assertEquals(listOf(Box(536f, 949f, 1064f, 1000f)), d.keepOut)
            for (it in d.barItems) assertTrue(it.box.r <= 536f || it.box.l >= 1064f, "${it.kind} at ${it.box}")
            assertTrue(d.barItems.isNotEmpty())
            // apps running on other workspaces that aren't pinned get slots of their own: a wider row
            val (q, _) = probe(listOf(client("0x2001", "obsidian", 10, 36, 787, 954, ws = 2), client("0x2002", "pavucontrol", 802, 36, 788, 954, ws = 3)),
                lay = layers(more2 = dock))
            assertEquals(listOf(Box(488f, 949f, 1112f, 1000f)), q.read(display).keepOut)
            // a window on this workspace: Omarchy tucks the dock away, and the floor is the floofs' again
            val (w, _) = probe(tiles, lay = layers(more2 = dock))
            val dw = w.read(display)
            assertTrue(dw.keepOut.isEmpty())
            val clock = dw.barItems.first { it.kind == BarItem.CLOCK }.box
            assertTrue(clock.l < 800f && clock.r > 800f, "clock $clock")
            // ...unless it's set to stay out: then it's in the way with windows too
            File(home, ".config/omarchy").mkdirs()
            File(home, ".config/omarchy/shell.json").writeText("""{"dock": {"visibility": "always", "pinned": ["chromium", "Alacritty"]}}""")
            val (a, _) = probe(tiles, lay = layers(more2 = dock))
            // (3 slots, the open apps all pinned but obsidian: 4)
            assertEquals(listOf(Box(656f, 949f, 944f, 1000f)), a.read(display).keepOut)
            // a dock as big as its icons (nwg-dock): its layer is the row
            val nwg = """{"address": "0x5d4", "x": 600, "y": 930, "w": 400, "h": 70, "namespace": "nwg-dock", "pid": 907}"""
            val (n, _) = probe(emptyList(), lay = layers(more3 = nwg))
            assertEquals(listOf(Box(552f, 930f, 1048f, 1000f)), n.read(display).keepOut)
        } finally {
            System.setProperty("user.home", old)
            home.deleteRecursively()
        }
    }

    @Test
    fun sparklesEndAtTheRoomsTop() {
        val (p, _) = probe(tiles, lay = layers(more2 = roomLayer), mons = monitors(reserved = "0, 26, 0, 40"), room = 40)
        p.read(display)
        assertEquals(1728, p.fxCut)
    }

    @Test
    fun theNotchPlugin() {
        // Omarchy's Notch plugin in place of the bar: an overlay layer the width of the screen, as tall as its open
        // notch now and then; it keeps 34 points at the top (none in its "full screen" mode)
        val dir = createTempDir("mike-notch")
        File(dir, "prefs.json").writeText("""{"notchStyle": "attached", "layout": {"left": ["workspaces", "media"], "center": ["agents", "clock", "privacy"], "right": ["wifi", "bluetooth", "battery"]}}""")
        File(dir, "notch.json").writeText("""{"height": 34}""")
        val bar = """{"address": "0x5e1", "x": 0, "y": 0, "w": 1600, "h": 62, "namespace": "mike-notch", "pid": 908}"""
        val noWaybar = { s: String -> s.replace(""""namespace": "waybar"""", """"namespace": "wallpaper-ish"""").replace(""""h": 26, "namespace": "wallpaper-ish"""", """"h": 1, "namespace": "wallpaper-ish"""") }
        val (p, _) = probe(tiles, lay = noWaybar(layers(more3 = bar)), mons = monitors(reserved = "0, 34, 0, 0"), notch = HyprNotch(dir))
        val d = p.read(display)
        assertEquals(34f, d.menuBar)
        assertEquals(1, p.popups.size, "the notch itself isn't over anything: ${p.popups.map { it.toList() }}")
        // the time in the notch after Claude's mark (18 wide, 10 apart): 14 right of the middle, whatever its own width;
        // Wi-Fi, Bluetooth and the battery (if this computer has one) in the right corner, 16 points in from the edge
        val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
        assertEquals(814f, (clock.l + clock.r) / 2f, 0.5f)
        val wifi = d.barItems.first { it.kind == BarItem.WIFI }.box
        val batt = LinuxProbe.battery()?.let { 11f + if (HyprNotch.bolt()) 34.5f else 25f } ?: 0f
        assertEquals(1600f - 16f - batt - 14f * 0.62f - 11f - 7.5f, (wifi.l + wifi.r) / 2f, 0.5f)
        // open (hovered): the floofs step aside under it, like under a notification
        File(dir, "notch.json").writeText("""{"height": 222}""")
        p.read(display)
        assertTrue(p.popups.any { it[0] <= (800 - 420) * 1.8f + 2 && it[2] >= (800 + 420) * 1.8f - 2 && it[3] >= 222 * 1.8f - 2 }, "${p.popups.map { it.toList() }}")
        // with a dock along the bottom: no room at all, the floofs on the bottom edge
        File(dir, "notch.json").writeText("""{"height": 34}""")
        val dock = """, {"address": "0x5d1", "x": 0, "y": 740, "w": 1600, "h": 260, "namespace": "omarchy-dock", "pid": 906, "alpha": 1.0}"""
        val (q, _) = probe(tiles, lay = noWaybar(layers(more2 = dock, more3 = bar)), mons = monitors(reserved = "0, 34, 0, 0"), notch = HyprNotch(dir))
        val qd = q.read(display)
        assertTrue(q.dockBelow)
        assertFalse(qd.floorUp)
        assertEquals(999f, assertNotNull(qd.dock).t)
        // floating, the bar is 8 points below the edge
        File(dir, "prefs.json").writeText("""{"notchStyle": "floating"}""")
        val (f, _) = probe(tiles, lay = noWaybar(layers(more3 = bar)), mons = monitors(reserved = "0, 42, 0, 0"), notch = HyprNotch(dir))
        assertEquals(42f, f.read(display).menuBar)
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
        val d = probe(listOf(scratch), mons = mons).first.read(display)
        assertEquals("scratch", d.windows.first().app)
    }

    @Test
    fun aSlowAnswerKeepsTheWindows() {
        val (p, asked) = probe(listOf(floater))
        assertEquals(1, p.read(display).windows.size)
        // Hyprland busy for a moment: no answer in time; the windows are where they were, not gone
        asked.answers.remove("j/clients")
        assertEquals(1, p.read(display).windows.size)
    }

    @Test
    fun noSeatBehindAWindowInFront() {
        // a floating window in front (used last) over pavucontrol's top: pavucontrol isn't somewhere to sit, the one in
        // front is (nothing above it)
        val kitty = client("0x4002", "kitty", 400, 300, 700, 500, floating = true, focus = 0)
        val behind = floater.replace("\"focusHistoryID\": 0", "\"focusHistoryID\": 1")
        assertEquals(listOf("kitty"), probe(listOf(kitty, behind)).first.read(display).windows.map { it.app })
        // over part of its top only: the rest of it is
        val small = client("0x4003", "kitty", 300, 300, 400, 300, floating = true, focus = 0)
        val d = probe(listOf(small, behind)).first.read(display)
        val pav = d.windows.first { it.app == "pavucontrol" }
        assertEquals(Box(700f, 420f, 1020f, 780f), pav.box)
        // (the whole window goes with it: the free part only got narrower, the window didn't move)
        assertEquals(Box(500f, 420f, 1020f, 780f), pav.frame)
        // nor where a window in front reaches into the room above it (a floof there would be drawn over that window)
        val low = client("0x4004", "kitty", 450, 150, 700, 240, floating = true, focus = 0)
        assertEquals(listOf("kitty"), probe(listOf(low, behind)).first.read(display).windows.map { it.app })
    }

    @Test
    fun theFloofsWindowIsASeat() {
        // floating over the tiles where Floofs put it (room left above it), the window in use: the floofs' own
        // window, somewhere to sit (another floating window over the tiles isn't: the room above it is someone's work)
        val ours = client("0x1005", "Floofs", 150, 104, 1300, 780, floating = true, focus = 0, pid = 4242)
        val other = client("0x1006", "kitty", 150, 104, 1300, 780, floating = true, focus = 0)
        assertEquals(listOf("Floofs"), probe(tiles + ours).first.read(display).windows.map { it.app })
        assertTrue(probe(tiles + other).first.read(display).windows.isEmpty())
        // gone back to a tile: above the Floofs window is that tile's work, so not somewhere to sit any more (the
        // floofs on it hop down)
        val idle = ours.replace("\"focusHistoryID\": 0", "\"focusHistoryID\": 4")
        val inUse = tiles.map { it.replace("\"focusHistoryID\": 1", "\"focusHistoryID\": 0") }
        assertTrue(probe(inUse + idle).first.read(display).windows.isEmpty())
        // with only the desktop above it, it is, in use or not
        assertEquals(listOf("Floofs"), probe(listOf(idle)).first.read(display).windows.map { it.app })
        // and where only part of the room above it is a tile's: that part's not
        val narrow = client("0x1001", "Alacritty", 10, 36, 600, 954, focus = 0)
        val part = probe(listOf(narrow, idle)).first.read(display).windows.single()
        assertEquals(Box(610f, 104f, 1450f, 884f), part.box)
        // right under the bar: not even ours (no room for a floof's head)
        assertTrue(probe(tiles + ours.replace("\"at\": [150, 104]", "\"at\": [150, 46]")).first.read(display).windows.isEmpty())
    }

    @Test
    fun bigFloofsNeedMoreRoom() {
        // XL floofs (122 points of room above a window top): no seat where a window in front comes down within that,
        // and no lowering of the Floofs window for a seat they couldn't use
        val front = client("0x4005", "kitty", 400, 200, 700, 140, floating = true, focus = 0)
        val behind = floater.replace("\"focusHistoryID\": 0", "\"focusHistoryID\": 1")
        fun probeXl(clients: List<String>, mons: String = monitors(), room: Int = 0): HyprProbe {
            val a = mapOf("j/monitors" to mons, "j/layers" to layers(), "j/clients" to clients.joinToString(",", "[", "]"))
            return HyprProbe({ a[it] }, { room }, { false }, HyprNotch(createTempDir("no-notch")), { false }, { 122f }).also { it.ourPid = 4242 }
        }
        // (M floofs: the 80 points between kitty's bottom and pavucontrol's top are enough)
        assertEquals(listOf("kitty", "pavucontrol"), probe(listOf(front, behind)).first.read(display).windows.map { it.app })
        assertEquals(listOf("kitty"), probeXl(listOf(front, behind)).read(display).windows.map { it.app })
        // 1280 x 800 points with a 150-point room: no room for XL floofs above the window and it 500 tall: not lowered,
        // in the middle between the bar and the room
        val small = monitors(scale = 1.0).replace("\"width\": 2880, \"height\": 1800", "\"width\": 1280, \"height\": 800")
        val p = probeXl(tiles, mons = small, room = 150)
        p.read(display)
        val b = assertNotNull(p.windowBox())
        assertEquals(46f, b[1]); assertEquals(584f, b[3])
    }

    @Test
    fun theFloofsWindowFitsSmallScreens() {
        // a 1080p laptop at 1.5 (1280 x 720 points), and 960 x 600 points: between the bar and the floofs' room (96
        // before it's there), on the screen, still 500 tall where it can be
        for ((w, h) in listOf(1280 to 720, 960 to 600, 1600 to 1000)) {
            val mons = monitors(scale = 1.0).replace("\"width\": 2880, \"height\": 1800", "\"width\": $w, \"height\": $h")
            val (p, _) = probe(tiles, mons = mons)
            p.read(display)
            val b = assertNotNull(p.windowBox(), "$w x $h")
            assertTrue(b[0] >= 0f && b[0] + b[2] <= w, "$w x $h: ${b.toList()}")
            assertTrue(b[1] >= 26f + 20f && b[1] + b[3] <= h - 96f, "$w x $h: ${b.toList()}")
            assertTrue(b[3] >= minOf(500f, h - 26f - 96f - 40f), "$w x $h: ${b.toList()}")
        }
    }

    @Test
    fun perchesOnTilesUnderTheBar() {
        // Omarchy's Waybar: the workspaces at the left, the clock in the middle, icons at the right. Tiled windows
        // right under it: their tops are perches where the bar above is empty, small (only the bar's height above)
        val home = createTempDir("floofs-home")
        val old = System.getProperty("user.home")
        try {
            File(home, ".config/waybar").mkdirs()
            File(home, ".config/waybar/config.jsonc").writeText("""
                { "modules-left": ["custom/omarchy", "hyprland/workspaces"],
                  "modules-center": ["clock", "custom/update", "custom/screenrecording-indicator"],
                  "modules-right": ["group/tray-expander", "bluetooth", "network", "pulseaudio", "cpu", "battery"] }
            """.trimIndent())
            System.setProperty("user.home", home.absolutePath)
            if (System.getenv("XDG_CONFIG_HOME") != null) return
            val (p, _) = probe(tiles)
            val d = p.read(display)
            val perches = d.windows.filter { it.room > 0f }
            assertEquals(listOf("Alacritty", "chromium"), perches.map { it.app })
            for (w in perches) {
                assertEquals(36f, w.room)
                assertEquals(36f, w.box.t)
                // never under the workspaces (left), the clock (middle) or the icons (right)
                assertTrue(w.box.l > 200f && w.box.r < 1380f && !(w.box.l < 880f && w.box.r > 720f), "perch ${w.box}")
            }
            // the engine gets them with how tall a floof sitting there may be
            val anchors = DeskMap.shelfAnchors(d)
            assertEquals(2, anchors.count { it.maxH > 0f })
            assertEquals(36f * d.scale, anchors.first { it.maxH > 0f }.maxH, 0.5f)
            // no Waybar settings at all: not known where the bar is busy, so no perches
            File(home, ".config/waybar/config.jsonc").delete()
            val (q, _) = probe(tiles)
            assertTrue(q.read(display).windows.none { it.room > 0f })
        } finally {
            System.setProperty("user.home", old)
            home.deleteRecursively()
        }
    }

    @Test
    fun waybarsOwnSettings() {
        // no settings of the person's own: Waybar's, in /etc/xdg (its stock bar: the clock at the right end)
        val home = createTempDir("floofs-home"); val etc = createTempDir("floofs-etc")
        val old = System.getProperty("user.home")
        try {
            File(etc, "waybar").mkdirs()
            File(etc, "waybar/config.jsonc").writeText("""
                // -*- mode: jsonc -*-
                { "modules-left": ["sway/workspaces", "sway/mode"], "modules-center": ["sway/window"],
                  "modules-right": ["pulseaudio", "network", "cpu", "memory", "battery", "clock", "tray"] }
            """.trimIndent())
            System.setProperty("user.home", home.absolutePath)
            if (System.getenv("XDG_CONFIG_HOME") != null) return
            val lay = assertNotNull(HyprProbe.BarLayout.read(listOf(etc.absolutePath)))
            val clock = assertNotNull(lay.place(BarItem.CLOCK, 0f, 1600f, 26f))
            assertTrue(clock[0] > 1400f, "clock at the right end: ${clock.toList()}")
            // the person's own win over the system's
            File(home, ".config/waybar").mkdirs()
            File(home, ".config/waybar/config").writeText("""{ "modules-center": ["clock"] }""")
            val mine = assertNotNull(HyprProbe.BarLayout.read(listOf(etc.absolutePath)))
            assertTrue(assertNotNull(mine.place(BarItem.CLOCK, 0f, 1600f, 26f)).let { it[0] < 800f && it[1] > 800f })
        } finally {
            System.setProperty("user.home", old)
            home.deleteRecursively(); etc.deleteRecursively()
        }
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
