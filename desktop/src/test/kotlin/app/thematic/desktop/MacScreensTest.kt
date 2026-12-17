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

/** The real app in a Mac-sized window: first run, then every tab. Pictures in build/screens/mac-ui-*.png. */
@OptIn(ExperimentalTestApi::class)
class MacScreensTest {
    companion object {
        init {
            // a clean, private place for this run's settings
            val home = File("build/test-home").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(1200)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/mac-ui-$name.png"))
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

    /** The den after a while: the floofs have roamed; none is cut off or over the buttons. */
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
