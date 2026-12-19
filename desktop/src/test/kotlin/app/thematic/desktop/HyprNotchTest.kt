package app.thematic.desktop

import java.io.File
import java.time.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Where the Notch plugin draws the time, the Wi-Fi and the battery, worked out from its QML (Notch.qml, Ear.qml,
 * StatusItem.qml, BatteryIcon.qml, Bar.qml) and checked against its own screenshot, and where the floofs stand: on a
 * screen 1440 points wide, the time "7:52 AM" 53.6 wide.
 */
class HyprNotchTest {
    private val w = 1440f
    private val at = LocalDateTime.of(2026, 12, 19, 7, 52)

    private fun notch(prefs: String): HyprNotch {
        val dir = createTempDir("mike-notch")
        File(dir, "prefs.json").writeText(prefs)
        File(dir, "notch.json").writeText("""{"height": 34}""")
        return HyprNotch(dir) { t, size -> if (t == "7:52 AM" && size == 13f) 53.6f else HyprNotch.guess(t, size) }.also { it.refresh(0L) }
    }

    private fun mid(n: HyprNotch, item: BarItem, s: HyprNotch.Shows): Float? = n.place(item, w, s)?.let { (it[0] + it[1]) / 2f }

    private val onBattery = HyprNotch.Shows(battery = true, bolt = false, time = at)
    private val charging = HyprNotch.Shows(battery = true, bolt = true, time = at)
    private val noBattery = HyprNotch.Shows(battery = false, bolt = false, time = at)

    @Test fun attached() {
        val n = notch("""{"notchStyle": "attached"}""")
        for (s in listOf(onBattery, charging, noBattery)) assertEquals(734.0f, mid(n, BarItem.CLOCK, s)!!, 0.1f)
        assertEquals(1360.8f, mid(n, BarItem.WIFI, onBattery)!!, 0.1f)
        assertEquals(1411.5f, mid(n, BarItem.BATTERY, onBattery)!!, 0.1f)
        assertEquals(1351.3f, mid(n, BarItem.WIFI, charging)!!, 0.1f)
        assertEquals(1406.8f, mid(n, BarItem.BATTERY, charging)!!, 0.1f)
        // a desktop PC: no battery, and no spacing for one either
        assertEquals(1396.8f, mid(n, BarItem.WIFI, noBattery)!!, 0.1f)
        assertNull(n.place(BarItem.BATTERY, w, noBattery))
    }

    @Test fun floatingAndUnified() {
        val f = notch("""{"notchStyle": "floating"}""")
        assertEquals(42f, f.height)
        assertEquals(734.0f, mid(f, BarItem.CLOCK, onBattery)!!, 0.1f)
        assertEquals(1352.8f, mid(f, BarItem.WIFI, onBattery)!!, 0.1f)
        assertEquals(1403.5f, mid(f, BarItem.BATTERY, onBattery)!!, 0.1f)
        val u = notch("""{"notchStyle": "unified"}""")
        assertEquals(34f, u.height)
        assertEquals(1338.8f, mid(u, BarItem.WIFI, onBattery)!!, 0.1f)
        assertEquals(1389.5f, mid(u, BarItem.BATTERY, onBattery)!!, 0.1f)
    }

    @Test fun fullScreenModeHasNoCorners() {
        // windows under the notch: the corners hide and everything is in the notch, left, middle, then right
        val n = notch("""{"windowsUnderNotch": true}""")
        assertTrue(!n.cornersOn("DP-1", listOf("DP-1")))
        val s = HyprNotch.Shows(battery = true, bolt = false, corners = false, time = at) { 5 }
        assertEquals(731.7f, mid(n, BarItem.CLOCK, s)!!, 0.1f)
        assertEquals(776.0f, mid(n, BarItem.WIFI, s)!!, 0.1f)
        assertEquals(824.6f, mid(n, BarItem.BATTERY, s)!!, 0.1f)
    }

    @Test fun cornersOnOneScreen() {
        val n = notch("""{"cornerScreen": "DP-1"}""")
        assertTrue(n.cornersOn("DP-1", listOf("DP-1", "HDMI-A-1")))
        assertTrue(!n.cornersOn("HDMI-A-1", listOf("DP-1", "HDMI-A-1")))
        // the chosen screen isn't plugged in: every screen has them
        assertTrue(n.cornersOn("HDMI-A-1", listOf("HDMI-A-1")))
    }

    @Test fun theirOwnLayout() {
        // the time moved to the right corner, after the battery; Wi-Fi alone in the notch
        val n = notch("""{"layout": {"left": ["workspaces"], "center": ["wifi"], "right": ["battery", "clock"]}}""")
        assertEquals(720f, mid(n, BarItem.WIFI, onBattery)!!, 0.1f)
        assertEquals(1440f - 16f - 53.6f / 2f, mid(n, BarItem.CLOCK, onBattery)!!, 0.1f)
        assertEquals(1440f - 16f - 53.6f - 11f - 12.5f, mid(n, BarItem.BATTERY, onBattery)!!, 0.1f)
    }

    @Test fun aCornerOpen() {
        val n = notch("""{"notchStyle": "attached"}""")
        // the pointer on the right corner: it opens (312 wide, as tall as the layer allows), over the floofs under it
        val open = n.cornersOpen(w, 320f, floatArrayOf(1400f, 20f), onBattery, 0L)
        assertEquals(1, open.size)
        assertTrue(open[0][0] <= 1440f - 312f && open[0][2] >= 1440f && open[0][3] >= 260f, open[0].toList().toString())
        // the pointer over the windows, the layer at its closed height: nothing open
        assertTrue(n.cornersOpen(w, 48f, floatArrayOf(1400f, 300f), onBattery, 0L).isEmpty())
        // the layer still tall for a moment after the notch closed, the pointer elsewhere: nothing open
        assertTrue(n.cornersOpen(w, 320f, floatArrayOf(700f, 500f), onBattery, 0L).isEmpty())
        // the battery crossing 15% unplugged: the corner with it opens by itself for six seconds
        n.battery(16, false, 0L); n.battery(15, false, 1_000L)
        assertEquals(1, n.cornersOpen(w, 320f, null, onBattery, 2_000L).size)
        assertTrue(n.cornersOpen(w, 320f, null, onBattery, 8_000L).isEmpty())
    }

    @Test fun theOpenNotch() {
        val dir = createTempDir("mike-notch")
        File(dir, "notch.json").writeText("""{"height": 222}""")
        val n = HyprNotch(dir).also { it.refresh(0L) }
        // 840 wide, on a big screen too
        val b = n.open(2560f)!!
        assertEquals(840f, b[2] - b[0], 0.5f)
        File(dir, "notch.json").writeText("""{"height": 74}""")
        assertEquals(440f, n.open(2560f)!!.let { it[2] - it[0] }, 0.5f)
    }
}
