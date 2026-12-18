package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import androidx.compose.ui.semantics.getOrNull

/**
 * The same app as on a Mac, as it looks on Linux (its words, its pretend Linux desktop in the previews). Pictures in
 * build/screens/lin-ui-*.png. Every screen is also read for words that belong to another system (a Mac, a PC,
 * Windows, a taskbar, the Dock...): Linux people see their own.
 */
@OptIn(ExperimentalTestApi::class)
class LinuxScreensTest {
    companion object {
        init {
            // Linux' screens, drawn here: only Floofs' own choices change, nothing is asked of the desktop itself
            System.setProperty("floofs.os", "linux")
            // a clean, private place for this run's settings
            val home = File("build/test-home-linux").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(1200)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/lin-ui-$name.png"))
        wordsCheck(name)
    }

    /** Words that would tell a Linux person they're looking at another system's app. */
    private val foreign = listOf(
        Regex("""\bMac\b"""), Regex("macOS"), Regex("""\bPC\b"""), Regex("Windows"), Regex("(?i)taskbar"), Regex("""\bDock\b"""),
        Regex("(?i)menu bar"), Regex("Start button"), Regex("Accessibility"), Regex("Finder"), Regex("System Settings"),
    )

    private fun DesktopComposeUiTest.wordsCheck(name: String) {
        val texts = ArrayList<String>()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.forEach { texts += it.text }
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.forEach { texts += it }
            n.children.forEach(::walk)
        }
        walk(onRoot(useUnmergedTree = true).fetchSemanticsNode())
        val bad = texts.filter { t -> foreign.any { it.containsMatchIn(t) } }.distinct()
        kotlin.test.assertTrue(bad.isEmpty(), "$name shows another system's words: $bad")
    }

    private fun SemanticsNodeInteractionsProvider.tapText(t: String): Boolean {
        val n = onAllNodesWithText(t, substring = true).fetchSemanticsNodes()
        if (n.isEmpty()) return false
        onAllNodesWithText(t, substring = true)[0].performClick(); return true
    }

    private fun SemanticsNodeInteractionsProvider.tapLabel(t: String): Boolean {
        val n = onAllNodesWithContentDescription(t).fetchSemanticsNodes()
        if (n.isEmpty()) return false
        onAllNodesWithContentDescription(t)[0].performClick(); return true
    }

    @Test
    fun firstRun() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        Store.update { it.copy(onboarded = false, themePicked = false) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        shot("01-vibe")
        for (i in 2..6) {
            val moved = tapText("Use ") || tapText("Next") || tapText("Continue") || tapText("Let's go") || tapText("Start")
            if (!moved) break
            shot("0$i-onboarding")
        }
    }

    @Test
    fun everyTab() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        // what Floofs sets when it starts on Linux: nothing to switch on, the panel and windows are seen
        Store.overlayMode.value = "accessibility"
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        shot("10-packs")
        for ((i, tab) in listOf("Squad", "Collect", "World", "Care", "Settings").withIndex()) {
            if (tapLabel(tab)) shot("1${i + 1}-${tab.lowercase()}")
        }
        // one friend's care page
        if (tapLabel("Care")) { mainClock.advanceTimeBy(600); val first = Store.settings.value.squad.firstOrNull()?.member?.name; if (first != null && tapText(first)) shot("17-care-detail") }
    }

    /** The den after a while: the floofs have roamed; none hangs from the top, none is cut off or over the buttons. */
    @Test
    fun denAfterAWhile() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        for (i in 1..6) {
            repeat(15) { mainClock.advanceTimeBy(1000) }
            shot("22-den-${i * 15}s")
        }
    }

    @Test
    fun mall() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
        if (!tapLabel("Mall")) return@runDesktopComposeUiTest
        // the tiles' little pictures are drawn in the background
        repeat(6) { mainClock.advanceTimeBy(400); Thread.sleep(700) }
        shot("18-mall")
        onNodeWithTag("piece-bucket").performClick()
        repeat(3) { mainClock.advanceTimeBy(300); Thread.sleep(300) }
        shot("19-mall-try")
        onNodeWithTag("mall-wear").performClick()
        mainClock.advanceTimeBy(400)
        println("mall: worn ${app.thematic.mall.Closet.worn}")
        // find a move by name, then pick it: they do it on the stage
        onNodeWithTag("mall-search").performTextInput("flip")
        mainClock.advanceTimeBy(400)
        onNodeWithTag("move-backflip").performClick()
        mainClock.advanceTimeBy(700)
        shot("20-mall-move")
    }

    @Test
    // a tall window, so the sounds are on screen without scrolling (a scroll waits for the den's floofs to sit still)
    fun soundSettings() = runDesktopComposeUiTest(1180, 1500) {
        Store.init(MacContext)
        // nobody has chosen yet: no sounds
        MacContext.getSharedPreferences("floofs_mac", 0).edit().remove("sound_mode").commit()
        MacPrefs.load()
        kotlin.test.assertEquals(Sounds.OFF, MacPrefs.sounds)
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
        if (!tapLabel("Settings")) return@runDesktopComposeUiTest
        mainClock.advanceTimeBy(600)
        onNodeWithTag("sounds-play").performClick()
        mainClock.advanceTimeBy(400)
        kotlin.test.assertEquals(Sounds.PLAY, MacPrefs.sounds)
        shot("21-settings-sounds")
        onNodeWithTag("sounds-all").performClick()
        mainClock.advanceTimeBy(200)
        kotlin.test.assertEquals(Sounds.ALL, MacPrefs.sounds)
    }

    @Test
    fun packPage() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        Store.update { s -> s.copy(onboarded = true, themePicked = true) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(800)
        val opened = tapText("Cat Caf")
        println("pack page opened: $opened")
        shot("16-pack")
    }
}

/** Linux' words, from Windows' own, and the spots' names on Linux. */
class LinuxWordsTest {
    companion object { init { System.setProperty("floofs.os", "linux") } }

    @Test
    fun words() {
        kotlin.test.assertTrue(app.thematic.ui.IS_LINUX && app.thematic.ui.IS_PC && !app.thematic.ui.IS_WINDOWS)
        kotlin.test.assertEquals("Who's moving into\nyour computer?", app.thematic.ui.onMac("", "Who's moving into\nyour Mac?", "Who's moving into\nyour PC?"))
        kotlin.test.assertEquals("your computer's new\ntiny roommates", app.thematic.ui.onMac("", "", "your PC's new\ntiny roommates"))
        kotlin.test.assertEquals("On your panel and windows", app.thematic.ui.onMac("", "", "On your taskbar and windows"))
        kotlin.test.assertEquals("Panel apps", app.thematic.character.Spot.APPS.label)
        kotlin.test.assertEquals("Sits on your apps on the panel", app.thematic.character.Spot.APPS.blurb)
        kotlin.test.assertEquals("Menu button", app.thematic.character.Spot.CAMERA.label)
        kotlin.test.assertEquals("Keeps the menu button company", app.thematic.character.Spot.CAMERA.blurb)
        kotlin.test.assertEquals("Linux PC", android.os.Build.MODEL)
        // a word that only looks like one is left alone
        kotlin.test.assertEquals("PCB and EPCOT", app.thematic.ui.linuxWords("PCB and EPCOT"))
    }
}
