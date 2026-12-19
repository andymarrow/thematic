package app.thematic.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * niri's own answers, recorded on a real niri (26.04, the latest release, and its main branch of December 2026) on
 * a 1440 x 900 screen with Waybar along the top (30 points) and niri's default layout (gaps of 16, columns half the
 * screen wide), put in Hyprland's shape ([NiriAsk]) and read into the floofs' map of the screen by [HyprProbe].
 *
 * The scenes: "fits", two terminals side by side; "start", the Floofs window opened as a third column; "seat", the
 * second workspace with a floating window low on it; "front", the same with the Floofs window floating in front of
 * it; "full", a terminal filling the screen.
 */
class NiriTest {
    private val display = Display(Box(0f, 0f, 1440f, 900f), 0f, 0f, 0f, 0f, 1f)
    private val versions = listOf("26.04", "main")

    private fun answer(version: String, scene: String, what: String): String =
        javaClass.getResource("/niri/$version/$scene/$what.json")!!.readText().trim()

    /** A niri that answers from a recorded scene, and keeps the actions it's asked to do. */
    private class Recorded(val version: String, val scene: String, val read: (String, String, String) -> String) {
        val actions = ArrayList<String>()
        fun request(json: String): String? {
            if (json.startsWith("{\"Action\":")) { actions += json.removePrefix("{\"Action\":").removeSuffix("}"); return """{"Ok":"Handled"}""" }
            val what = json.trim('"')
            return runCatching { read(version, scene, what) }.getOrNull() ?: """{"Err":"error parsing request"}"""
        }
    }

    /** The bars leave 0, 30, 1440, 870 free; with the floofs' room (40 along the bottom), 0, 30, 1440, 830. */
    private fun probe(version: String, scene: String, room: Int = 0, overview: Boolean = false, roomY: Int = if (room > 0) 900 - room else -1):
        Triple<HyprProbe, NiriAsk, Recorded> {
        val n = Recorded(version, scene) { v, s, w -> answer(v, s, w) }
        val ask = NiriAsk({ n.request(it) }, workArea = { intArrayOf(0, 30, 1440, 870 - room) }, screen = { "winit" }, room = { room },
            roomAtTop = { false }, roomY = { roomY }, ourPid = 4242, config = { NiriConfig() })
        val p = HyprProbe({ ask.answer(it) }, { room }, { false }, HyprNotch(createTempDir("no-notch")), { overview })
        p.ourPid = 4242
        return Triple(p, ask, n)
    }

    private fun clients(ask: NiriAsk): List<JSONObject> = JSONArray(ask.answer("j/clients")!!).let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
    private fun box(c: JSONObject) = c.getJSONArray("at").let { at -> c.getJSONArray("size").let { s -> listOf(at.getInt(0), at.getInt(1), s.getInt(0), s.getInt(1)) } }

    @Test
    fun theScreenAndItsBar() {
        for (v in versions) {
            val (p, ask, _) = probe(v, "fits")
            val d = p.read(display)
            assertEquals(Box(0f, 0f, 1440f, 900f), d.screen, v)
            assertEquals(1f, d.scale, v)
            // Waybar along the top keeps 30 points: the bar, made up from what it leaves free, named as niri names it
            assertEquals(30f, d.menuBar, v)
            val bars = JSONObject(ask.answer("j/layers")!!).getJSONObject("winit").getJSONObject("levels").getJSONArray("2")
            assertEquals(1, bars.length(), "$v $bars")
            assertEquals("waybar", bars.getJSONObject(0).getString("namespace"))
            assertEquals(listOf(0, 0, 1440, 30), bars.getJSONObject(0).let { listOf(it.getInt("x"), it.getInt("y"), it.getInt("w"), it.getInt("h")) })
            // X programs see the screen in its own pixels; niri doesn't say where the pointer is
            assertTrue(p.xZero, v)
            assertNull(p.cursor(), v)
            assertNull(ask.answer("j/cursorpos"))
        }
    }

    @Test
    fun theRoomAlongTheBottom() {
        val home = createTempDir("floofs-home")
        val old = System.getProperty("user.home")
        try {
            // Waybar's own settings: the clock in the middle, the network a few modules in from the right, the battery last
            File(home, ".config/waybar").mkdirs()
            File(home, ".config/waybar/config.jsonc").writeText("""
                { "position": "top", "modules-left": ["niri/workspaces"], "modules-center": ["clock"],
                  "modules-right": ["network", "pulseaudio", "cpu", "battery"] }
            """.trimIndent())
            System.setProperty("user.home", home.absolutePath)
            for (v in versions) {
                val (p, ask, _) = probe(v, "seat", room = 40)
                val d = p.read(display)
                // the floofs live in their room along the bottom: its floor is the screen's edge, the sparkles end at its top
                assertTrue(d.trayBelow, v)
                assertFalse(d.floorUp, v)
                assertEquals(899f, assertNotNull(d.dock).t, v)
                assertEquals(860, p.fxCut, v)
                assertFalse(p.roomMisplaced, v)
                val mon = JSONArray(ask.answer("j/monitors")!!).getJSONObject(0)
                assertEquals(listOf(0, 30, 0, 40), mon.getJSONArray("reserved").let { r -> (0 until 4).map { r.getInt(it) } }, v)
                if (System.getenv("XDG_CONFIG_HOME") != null) continue
                // the clock floof below the clock, the Wi-Fi one below the network, at the right end
                val clock = d.barItems.first { it.kind == BarItem.CLOCK }.box
                assertTrue(clock.l < 720f && clock.r > 720f && clock.t == 899f, "$v clock $clock")
                val wifi = d.barItems.first { it.kind == BarItem.WIFI }.box
                assertTrue(wifi.l > 1250f && wifi.t == 899f, "$v wifi $wifi")
            }
        } finally {
            System.setProperty("user.home", old)
            home.deleteRecursively()
        }
    }

    @Test
    fun aRoomNiriPutAtTheEdgeIsMadeAgain() {
        // Waybar along the bottom (30), and the floofs' room (40): niri puts whichever came first at the edge
        fun with(roomY: Int): HyprProbe {
            val n = Recorded("26.04", "seat") { v, s, w -> answer(v, s, w) }
            val ask = NiriAsk({ n.request(it) }, workArea = { intArrayOf(0, 0, 1440, 830) }, screen = { "winit" }, room = { 40 },
                roomAtTop = { false }, roomY = { roomY }, ourPid = 4242)
            return HyprProbe({ ask.answer(it) }, { 40 }, { false }, HyprNotch(createTempDir("no-notch")), { false }).also { it.read(display) }
        }
        // the bar first: the room just above it, the floofs stand on the bar
        val p = with(830)
        assertFalse(p.roomMisplaced)
        assertEquals(870f, assertNotNull(p.latest?.dock).t)
        // the bar opened again after the room: niri put it inside, the room at the edge: the room is made anew
        assertTrue(with(860).roomMisplaced)
    }

    @Test
    fun aFloatingWindowIsASeat() {
        for (v in versions) {
            val (p, _, _) = probe(v, "seat", room = 40)
            val d = p.read(display)
            // the floating window low on the second workspace, nothing above it but the desktop
            assertEquals(listOf("pavu"), d.windows.map { it.app }, v)
            assertEquals(Box(500f, 420f, 900f, 720f), d.windows.first().box, v)
            assertTrue(p.floating, v)
            assertFalse(d.fullScreen, v)
        }
    }

    @Test
    fun tiledWindowsWhereNiriPutsThem() {
        // two columns side by side: niri main says where they are; 26.04 doesn't, and the same is worked out
        val main = clients(probe("main", "fits").second).associate { it.getString("class") to box(it) }
        val old = clients(probe("26.04", "fits").second).associate { it.getString("class") to box(it) }
        assertEquals(listOf(16, 46, 696, 838), main["termA"])
        assertEquals(listOf(728, 46, 696, 838), main["termB"])
        assertEquals(main, old)
        // three columns don't fit: on main the first is scrolled off the screen; on 26.04 each is taken to fill the
        // screen's free part, so nothing under one is taken for a seat
        val m = clients(probe("main", "start").second).associateBy { it.getString("class") }
        assertTrue(m.getValue("termA").getBoolean("hidden"))
        assertEquals(listOf(16, 46, 696, 838), box(m.getValue("termB")))
        assertEquals(listOf(728, 46, 696, 838), box(m.getValue("Floofs")))
        for (c in clients(probe("26.04", "start").second)) {
            assertFalse(c.getBoolean("hidden"), "$c")
            assertEquals(listOf(16, 46, 1408, 838), box(c))
        }
        // the window on the other workspace isn't on the screen
        assertTrue(clients(probe("main", "seat").second).first { it.getString("class") == "termB" }.getBoolean("hidden"))
    }

    @Test
    fun fullScreenAndTheOverviewHideThem() {
        for (v in versions) {
            assertTrue(probe(v, "full").first.read(display).fullScreen, v)
            assertFalse(probe(v, "fits").first.read(display).fullScreen, v)
            // niri's overview: the floofs step out of sight as for a window filling the screen
            assertTrue(probe(v, "seat", overview = true).first.read(display).fullScreen, v)
        }
    }

    @Test
    fun theFloofsWindowFloatsInTheMiddle() {
        for (v in versions) {
            val (p, ask, n) = probe(v, "start")
            p.read(display)
            val id = clients(ask).first { it.getString("class") == "Floofs" }.getString("address").removePrefix("0x").toLong(16)
            // floated, at its own size (1300 wide, between the bar and the room kept for the floofs, room left above it
            // for a floof to sit on it), in the middle; niri counts the place from the corner of what the bars leave
            // free (30 points below the screen's top)
            assertEquals(listOf(
                "{\"MoveWindowToFloating\":{\"id\":$id}}",
                "{\"SetWindowWidth\":{\"id\":$id,\"change\":{\"SetFixed\":1300}}}",
                "{\"SetWindowHeight\":{\"id\":$id,\"change\":{\"SetFixed\":676}}}",
                "{\"MoveFloatingWindow\":{\"id\":$id,\"x\":{\"SetFixed\":70.0},\"y\":{\"SetFixed\":78.0}}}",
            ), n.actions, v)
            // once: not again at the next look
            p.read(display)
            assertEquals(1, n.actions.count { it.startsWith("{\"MoveWindowToFloating\"") }, v)
            // no rules from outside, nor Lua
            assertFalse(ask.answer("eval return 1") == "ok")
            assertFalse(ask.answer("keyword windowrule float on, match:class ^(Floofs)$") == "ok")
        }
    }

    @Test
    fun noSeatBehindTheFloofsWindow() {
        for (v in versions) {
            // the Floofs window in front of the floating window, where Floofs puts it: the floofs sit on it (their
            // own window, room left above it), not on the one behind it
            val (p, _, _) = probe(v, "front", room = 40)
            val d = p.read(display)
            assertEquals(listOf("Floofs"), d.windows.map { it.app }, v)
            assertEquals(Box(70f, 128f, 1370f, 784f), d.windows.first().box, v)
            // and it's the engine's seat too (room for a floof's head below the bar)
            assertEquals(listOf("Floofs"), DeskMap.shelves(d, 72f).map { it.app }, v)
        }
    }

    @Test
    fun theFloofsWindowGoesToItsPlaceAtOnce() {
        for (v in versions) {
            // niri opens it floating at a size it can't change yet: moved to its place on the first look all the same,
            // then sized once it can be
            val (p, ask, n) = probe(v, "front")
            p.ownSizeLocked = true
            p.read(display)
            val id = clients(ask).first { it.getString("class") == "Floofs" }.getString("address").removePrefix("0x").toLong(16)
            assertEquals(listOf("{\"MoveFloatingWindow\":{\"id\":$id,\"x\":{\"SetFixed\":70.0},\"y\":{\"SetFixed\":78.0}}}"), n.actions, v)
            p.read(display)
            assertEquals(1, n.actions.size, "$v: once")
            p.ownSizeLocked = false
            p.read(display)
            assertTrue(n.actions.any { it.contains("SetWindowHeight") && it.contains("676") }, "$v: ${n.actions}")
        }
    }

    @Test
    fun aSlowNiriKeepsTheScreenAsItWas() {
        for (v in versions) {
            // the floating window is somewhere to sit; then niri doesn't answer one question for a look (busy, or
            // stopped for a moment): nothing made up from the rest, the screen and its windows stay as they were
            var failing = ""
            val n = Recorded(v, "seat") { ver, s, w -> if (w == failing) error("no answer") else answer(ver, s, w) }
            val ask = NiriAsk({ n.request(it) }, workArea = { intArrayOf(0, 30, 1440, 830) }, screen = { "winit" }, room = { 40 },
                roomY = { 860 }, ourPid = 4242)
            val p = HyprProbe({ ask.answer(it) }, { 40 }, { false }, HyprNotch(createTempDir("no-notch")), { false })
            assertEquals(listOf("pavu"), p.read(display).windows.map { it.app }, v)
            for (what in listOf("Workspaces", "Outputs", "Windows", "Layers")) {
                failing = what
                p.poke()
                assertEquals(listOf("pavu"), p.read(display).windows.map { it.app }, "$v without $what")
                assertEquals(30f, p.latest?.menuBar, "$v without $what")
                assertNull(ask.answer(if (what == "Layers") "j/layers" else if (what == "Windows") "j/clients" else "j/monitors"), "$v without $what")
                failing = ""
            }
        }
    }

    @Test
    fun aFullScreenColumnScrolledAwayHidesNothing() {
        // niri 26.04: termA fills the screen, but the column in use is termB's (termA's scrolled half off the screen):
        // not a window filling the screen (niri says nothing of where it is)
        val n = Recorded("26.04", "full") { v, s, w ->
            val a = answer(v, s, w)
            if (w == "Workspaces") a.replace("\"is_active\":true,\"is_focused\":true,\"active_window_id\":2", "\"is_active\":true,\"is_focused\":true,\"active_window_id\":3")
            else if (w == "Windows") a.replace("\"is_focused\":true", "\"is_focused\":false") else a
        }
        val ask = NiriAsk({ n.request(it) }, workArea = { intArrayOf(0, 30, 1440, 870) }, screen = { "winit" }, ourPid = 4242)
        assertTrue(answer("26.04", "full", "Workspaces").contains("\"active_window_id\":2"))
        val p = HyprProbe({ ask.answer(it) }, { 0 }, { false }, HyprNotch(createTempDir("no-notch")), { false })
        assertFalse(p.read(display).fullScreen)
        // and when it's the one in use: it is
        assertTrue(probe("26.04", "full").first.read(display).fullScreen)
    }

    @Test
    fun niriSettings() {
        val dir = createTempDir("niri-config")
        File(dir, "layout.kdl").writeText("""
            layout {
                // gaps 40
                gaps 12
                /-struts { left 300; }
                struts {
                    left 64
                    top 8
                }
                center-focused-column "never"
                always-center-single-column
                focus-ring { width 4; }
            }
        """.trimIndent())
        File(dir, "config.kdl").writeText("""
            /* niri's settings, abridged */
            input { keyboard { xkb { layout "us"; } } }
            layout { gaps 20; }
            include "layout.kdl"
            /-layout {
                gaps 99
            }
        """.trimIndent())
        val c = assertNotNull(NiriConfig.read(File(dir, "config.kdl")))
        assertEquals(12f, c.gaps)
        // a screen's or a workspace's own layout (niri 25.11 on) is for that one only, not the rest
        File(dir, "config.kdl").appendText("""

            output "eDP-1" {
                layout { gaps 40; }
            }
            workspace "chat" {
                layout { gaps 4; }
            }
        """.trimIndent())
        assertEquals(12f, assertNotNull(NiriConfig.read(File(dir, "config.kdl"))).gaps)
        assertEquals(listOf(64f, 8f, 0f, 0f), c.struts.toList())
        assertFalse(c.centered)
        assertTrue(c.centerSingle)
        // nothing there: niri's own
        assertEquals(16f, NiriConfig.parse("layout { }").gaps)
        dir.deleteRecursively()
    }

    @Test
    fun niriEventsInHyprlandsWords() {
        assertEquals("openwindow", app.thematic.desktop.Niri.eventName("""{"WindowOpenedOrChanged":{"window":{"id":5,"title":"Floofs"}}}"""))
        assertEquals("closewindow", app.thematic.desktop.Niri.eventName("""{"WindowClosed":{"id":5}}"""))
        assertEquals("movewindow", app.thematic.desktop.Niri.eventName("""{"WindowLayoutsChanged":{"changes":[[5,{}]]}}"""))
        assertEquals("workspace", app.thematic.desktop.Niri.eventName("""{"WorkspaceActivated":{"id":2,"focused":true}}"""))
        assertEquals(app.thematic.desktop.Niri.OVERVIEW, app.thematic.desktop.Niri.eventName("""{"OverviewOpenedOrClosed":{"is_open":true}}"""))
        assertNull(app.thematic.desktop.Niri.eventName("""{"KeyboardLayoutSwitched":{"idx":0}}"""))
        // every one matters to the map of the screen
        val p = HyprProbe({ null })
        for (e in listOf("openwindow", "closewindow", "movewindow", "activewindow", "workspace", "configreloaded")) assertTrue(p.matters(e), e)
    }
}
