package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.thematic.character.Tier
import app.thematic.character.Wilds
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.ui.App
import app.thematic.ui.BattleIntro
import app.thematic.ui.BoxReveal
import app.thematic.ui.Sheets
import app.thematic.ui.ThematicTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Opening a box and the battle's picture guide, in a laptop's maximised window (1280 x 650 inside Linux Mint's
 * panel). The box answers with a made-up creature; nobody signs in. Pictures in build/screens/boxbattle-*.png.
 */
@OptIn(ExperimentalTestApi::class)
class BoxBattleShotsTest {
    companion object {
        init {
            System.setProperty("floofs.os", "linux")
            val home = File("build/test-home-boxbattle").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.settle(rounds: Int = 6) = repeat(rounds) { mainClock.advanceTimeBy(200); Thread.sleep(250) }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeByFrame()
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/boxbattle-$name.png"))
    }

    private fun SemanticsNodeInteractionsProvider.tap(label: String) {
        val n = onAllNodesWithContentDescription(label)
        assertTrue(n.fetchSemanticsNodes().isNotEmpty(), "there is a \"$label\"")
        n[0].performClick()
    }

    private fun SemanticsNodeInteractionsProvider.click(text: String) {
        val n = onAllNodesWithText(text, substring = true, ignoreCase = true)
        assertTrue(n.fetchSemanticsNodes().isNotEmpty(), "there is \"$text\"")
        n[0].performClick()
    }

    private fun DesktopComposeUiTest.start() {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        val two = Life.starterSquad().take(2)
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = two.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
    }

    @Test
    fun openingABox() = runDesktopComposeUiTest(1280, 650) {
        start()
        val w = Wilds.all.first { it.tier == Tier.EPIC }
        val found = Account.Owned(300, w.id, w.tier.ordinal, false, 1, 4, null, 0, 0, false, null)
        Sheets.show { BoxReveal(openBox = { found to true }) }
        settle(3)
        shot("1-box")
        // left alone, it wiggles by itself
        mainClock.advanceTimeBy(3100)
        shot("2-box-wiggles")
        tap("Box"); mainClock.advanceTimeBy(700)
        shot("3-one-tap")
        tap("Box"); mainClock.advanceTimeBy(500)
        tap("Box"); mainClock.advanceTimeBy(250)
        shot("4-opening")
        settle(10)
        shot("5-found")
        assertFalse(Store.settings.value.squad.any { it.memberId == w.id })
        click("Put on my screen")
        settle(2)
        shot("6-on-my-screen")
        assertTrue(Store.settings.value.squad.any { it.memberId == w.id }, "the creature found is out with the squad")
        // Esc leaves
        onNodeWithTag("reveal").performKeyInput { pressKey(Key.Escape) }
        mainClock.advanceTimeBy(300)
        assertNull(Sheets.current.value, "Esc closes the box page")
    }

    @Test
    fun battleIntro() = runDesktopComposeUiTest(1280, 650) {
        start()
        assertFalse(BattleIntro.seen(MacContext))
        Store.openRoute.value = "arena"
        settle(4)
        assertTrue(Sheets.current.value != null, "the first visit shows what a battle is")
        assertTrue(BattleIntro.seen(MacContext))
        // the loop: facing off, a power on its way, the end (theirs asleep, a box for yours)
        mainClock.advanceTimeBy(900)
        shot("7-intro-start")
        mainClock.advanceTimeBy(300)
        shot("8-intro-power")
        mainClock.advanceTimeBy(4200)
        shot("9-intro-won")
        click("OK")
        settle(3)
        assertNull(Sheets.current.value)
        shot("10-arena")
        // and again from the "?"
        tap("How battles go")
        mainClock.advanceTimeBy(5000)
        assertTrue(Sheets.current.value != null, "the \"?\" shows it again")
    }
}
