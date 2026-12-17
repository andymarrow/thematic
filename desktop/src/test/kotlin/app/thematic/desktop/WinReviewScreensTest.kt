package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/** Review: the Windows app's own screens where a Mac's words or a Mac's layout show through. Pictures in build/review/ui-*.png. */
@OptIn(ExperimentalTestApi::class)
class WinReviewScreensTest {
    companion object {
        init {
            System.setProperty("floofs.os", "windows")
            val home = File("build/test-home-winreview").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(900)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/review").mkdirs()
        ImageIO.write(img, "png", File("build/review/ui-$name.png"))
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

    /** Settings on Windows: is there an Accessibility card, and what does its Open button do? */
    @Test
    fun settingsAccessibilityCardOnWindows() = runDesktopComposeUiTest(1180, 820) {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = Life.starterSquad().map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
        if (!tapLabel("Settings")) return@runDesktopComposeUiTest
        shot("settings")
        val opened = tapText("Open")
        println("tapped Open on the Accessibility card: $opened")
        shot("settings-accessibility-open")
    }

    /** The den in a window the size the build machine opened (910 x 641 inside the title bar): frames over a few seconds. */
    @Test
    fun denInASmallWindow() = runDesktopComposeUiTest(910, 641) {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = Life.starterSquad().map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        for (i in 0 until 8) {
            repeat(6) { mainClock.advanceTimeBy(500); Thread.sleep(60) }
            shot("den-small-$i")
        }
    }
}
