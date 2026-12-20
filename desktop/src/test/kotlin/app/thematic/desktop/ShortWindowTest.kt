package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.test.DesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * The app in a short window: a laptop's 1280 x 720 screen with Linux Mint's panel along the bottom, the window
 * maximised (1280 x 650 inside it). Pictures in build/screens/short-*.png.
 */
@OptIn(ExperimentalTestApi::class)
class ShortWindowTest {
    companion object {
        init {
            System.setProperty("floofs.os", "linux")
            val home = File("build/test-home-short").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(1200)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/short-$name.png"))
    }

    private fun SemanticsNodeInteractionsProvider.tapLabel(t: String): Boolean {
        val n = onAllNodesWithContentDescription(t).fetchSemanticsNodes()
        if (n.isEmpty()) return false
        onAllNodesWithContentDescription(t)[0].performClick(); return true
    }

    private fun DesktopComposeUiTest.start() {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
    }

    @Test
    fun collectSigningIn() = runDesktopComposeUiTest(1280, 650) {
        start()
        app.thematic.net.SignIn.state.value = app.thematic.net.SignIn.State.Waiting
        if (tapLabel("Collect")) shot("collect-signing-in")
    }

    @Test
    fun mall() = runDesktopComposeUiTest(1280, 650) {
        start()
        if (!tapLabel("Mall")) return@runDesktopComposeUiTest
        repeat(6) { mainClock.advanceTimeBy(400); Thread.sleep(500) }
        shot("mall")
    }
}
