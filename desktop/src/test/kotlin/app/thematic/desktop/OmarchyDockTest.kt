package app.thematic.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Where Omarchy 4's dock has its icons, worked out the way the dock lays them out (shell/plugins/dock/DockWindow.qml):
 * one 48-point slot per app at the stock text size (a 36-point icon, 6 points of room each side), in a row 51 points
 * tall in the middle of its layer's bottom edge, the apps button first.
 */
class OmarchyDockTest {

    @Test
    fun stockSizes() {
        val s = OmarchyDock.Settings()
        assertEquals(48, OmarchyDock.slot(s))
        assertEquals(3, OmarchyDock.gap(s))
        // Omarchy's own eight pinned apps when nothing says otherwise, and the apps button: 9 slots
        assertEquals(8, s.pinnedCount)
        val row = assertNotNull(OmarchyDock.row(Box(0f, 740f, 1600f, 1000f), s, 1 + s.pinnedCount))
        assertEquals(Box(584f, 949f, 1016f, 1000f), row)
        // along another edge: not in the floofs' way
        assertNull(OmarchyDock.row(Box(0f, 26f, 220f, 1000f), s.copy(position = "left"), 9))
    }

    @Test
    fun biggerTextBiggerDock() {
        // `omarchy display text size` writes [font] base-size: everything grows with it (14: 42-point icons, 7 of room)
        val s = OmarchyDock.Settings(fontBase = 14)
        assertEquals(56, OmarchyDock.slot(s))
        assertEquals(4, OmarchyDock.gap(s))
        // spacing that doesn't follow the text, or pinned by the theme
        assertEquals(42 + 12, OmarchyDock.slot(s.copy(spacingWithFont = false)))
        assertEquals(42 + 20, OmarchyDock.slot(s.copy(md = 10f)))
    }

    @Test
    fun whenItsOut() {
        val first = OmarchyDock.Settings()
        assertTrue(OmarchyDock.out(first, occupied = false, maximized = false, fullScreen = false))
        assertFalse(OmarchyDock.out(first, occupied = true, maximized = false, fullScreen = false))
        val always = first.copy(visibility = "always")
        assertTrue(OmarchyDock.out(always, occupied = true, maximized = false, fullScreen = false))
        assertFalse(OmarchyDock.out(always, occupied = true, maximized = true, fullScreen = false))
        assertFalse(OmarchyDock.out(always, occupied = true, maximized = false, fullScreen = true))
        assertFalse(OmarchyDock.out(first.copy(visibility = "hidden"), occupied = false, maximized = false, fullScreen = false))
    }

    @Test
    fun omarchysOwnSettings() {
        val home = createTempDir("floofs-home"); val omarchy = createTempDir("omarchy")
        try {
            // nothing of the person's own: Omarchy's defaults
            File(omarchy, "config/omarchy").mkdirs()
            File(omarchy, "config/omarchy/shell.json").writeText("""
                {"version": 1, "dock": {"position": "bottom", "background": "auto",
                 "pinned": ["folio", "omarchy-browser", "omarchy-terminal", "omarchy-agent", "omacalc", "omawrite", "cliamp", "Game Vibes"]}}
            """.trimIndent())
            val stock = OmarchyDock.read(home.absolutePath, omarchy.absolutePath)
            assertEquals("first-app", stock.visibility)
            assertEquals(8, stock.pinnedCount)
            assertEquals(12, stock.fontBase)
            // the person's own: three pinned, always out, a bigger text size (theme, then their own override)
            File(home, ".config/omarchy").mkdirs()
            File(home, ".config/omarchy/shell.json").writeText("""{"dock": {"visibility": "always", "pinned": ["firefox.desktop", "kitty", "kitty"]}}""")
            File(home, ".local/state/omarchy/current/theme").mkdirs()
            File(home, ".local/state/omarchy/current/theme/shell.toml").writeText("""
                # a theme
                [spacing]
                scale = 1.0   # rem
                scale-with-font = true

                [font]
                base-size = 13
            """.trimIndent())
            File(home, ".config/omarchy/shell.toml").writeText("[font]\nbase-size = 14\n")
            val mine = OmarchyDock.read(home.absolutePath, omarchy.absolutePath)
            assertEquals("always", mine.visibility)
            assertEquals(listOf("firefox", "kitty"), mine.pinned)
            assertEquals(14, mine.fontBase)
            assertEquals("bottom", mine.position)
            // a window of a pinned app is in its pinned slot; another app gets one of its own
            assertTrue(OmarchyDock.pinned(mine, "firefox"))
            assertTrue(OmarchyDock.pinned(mine, "Kitty"))
            assertFalse(OmarchyDock.pinned(mine, "obsidian"))
            assertTrue(OmarchyDock.pinned(stock, "org.omarchy.omacalc"))
            // the old setting: hidden
            File(home, ".config/omarchy/shell.json").writeText("""{"dock": {"autohide": true}}""")
            assertEquals("hidden", OmarchyDock.read(home.absolutePath, omarchy.absolutePath).visibility)
            // nothing readable at all: Omarchy's stock dock
            val none = OmarchyDock.read(createTempDir("empty").absolutePath, "/nowhere")
            assertEquals(OmarchyDock.Settings(), none)
        } finally {
            home.deleteRecursively(); omarchy.deleteRecursively()
        }
    }
}
