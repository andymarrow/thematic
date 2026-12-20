package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.mall.Aisle
import app.thematic.mall.Closet
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The Mall's fitting room puts a whole look together: a hat, a top and a scarf at once, worn on the floofs in one go,
 * then undone. On a laptop's short window (1280 x 650) and in a narrow one (the phone's layout). Pictures in
 * build/screens/look-*.png.
 */
@OptIn(ExperimentalTestApi::class)
class MallLookTest {
    companion object {
        init {
            System.setProperty("floofs.os", "linux")
            val home = File("build/test-home-look").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        mainClock.advanceTimeBy(1200)
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/look-$name.png"))
    }

    private fun SemanticsNodeInteractionsProvider.tapLabel(t: String): Boolean {
        val n = onAllNodesWithContentDescription(t).fetchSemanticsNodes()
        if (n.isEmpty()) return false
        onAllNodesWithContentDescription(t)[0].performClick(); return true
    }

    private fun DesktopComposeUiTest.settle(n: Int = 3) = repeat(n) { mainClock.advanceTimeBy(400); Thread.sleep(500) }

    private fun DesktopComposeUiTest.start() {
        Store.init(MacContext)
        Store.overlayMode.value = "accessibility"
        // nothing from the Mall on anyone yet
        Closet.restore(emptyMap())
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
    }

    /** Found by name (a scroll here would wait for the den's floofs to sit still), then clicked. */
    private fun DesktopComposeUiTest.pick(piece: String) {
        onNodeWithTag("mall-search").performTextClearance()
        onNodeWithTag("mall-search").performTextInput(piece)
        mainClock.advanceTimeBy(300)
        onNodeWithTag("piece-$piece").performClick()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("mall-search").performTextClearance()
        mainClock.advanceTimeBy(300)
    }

    private fun DesktopComposeUiTest.wearAndUndo(prefix: String) {
        // a hat, a top and a scarf, all on the stage at once; nothing on the floofs on the screen yet
        pick("beanie"); pick("hoodie"); pick("scarf")
        settle()
        for (p in listOf("beanie", "hoodie", "scarf")) onNodeWithTag("look-$p").assertExists()
        assertTrue(Closet.worn.isEmpty(), "trying is only trying: ${Closet.worn}")
        shot("$prefix-1-three")

        // the scarf again: off the stage, back on
        pick("scarf")
        onNodeWithTag("look-scarf").assertDoesNotExist()
        pick("scarf")

        // wear the lot
        onNodeWithTag("mall-wear").performClick()
        mainClock.advanceTimeBy(300)
        val everyone = Closet.worn[Closet.EVERYONE].orEmpty()
        assertEquals("beanie", everyone[Aisle.HATS]?.id)
        assertEquals("hoodie", everyone[Aisle.TOPS]?.id)
        assertEquals("scarf", everyone[Aisle.NECK]?.id)
        onNodeWithTag("mall-worn").assertExists()
        onNodeWithTag("worn-beanie", useUnmergedTree = true).assertExists()
        // the button says so for a moment
        shot("$prefix-2-worn")

        // undo: what they wore before
        mainClock.advanceTimeBy(2000)
        onNodeWithTag("mall-undo").performClick()
        mainClock.advanceTimeBy(300)
        assertTrue(Closet.worn.isEmpty(), "undone: ${Closet.worn}")
        onNodeWithTag("look-beanie").assertDoesNotExist()
        settle(2)
        shot("$prefix-3-undone")
    }

    @Test
    fun laptop() = runDesktopComposeUiTest(1280, 650) {
        start()
        if (!tapLabel("Mall")) return@runDesktopComposeUiTest
        settle(6)
        shot("laptop-0-open")
        wearAndUndo("laptop")
    }

    @Test
    fun narrow() = runDesktopComposeUiTest(700, 900) {
        start()
        if (!tapLabel("Mall")) return@runDesktopComposeUiTest
        settle(6)
        shot("narrow-0-open")
        // one shelf at a time: the hat from the first, then the top and the scarf from theirs
        // (the look's chips come in above the shelves: everything settles before the next click)
        onNodeWithTag("piece-beanie").performClick()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("shelf-tops").performClick()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("piece-hoodie").performClick()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("shelf-neck").performClick()
        mainClock.advanceTimeBy(300)
        onNodeWithTag("piece-scarf").performClick()
        settle()
        for (p in listOf("beanie", "hoodie", "scarf")) onNodeWithTag("look-$p").assertExists()
        shot("narrow-1-three")
        onNodeWithTag("mall-wear").performClick()
        mainClock.advanceTimeBy(300)
        val everyone = Closet.worn[Closet.EVERYONE].orEmpty()
        assertEquals(setOf("beanie", "hoodie", "scarf"), everyone.values.map { it.id }.toSet())
        settle(2)
        shot("narrow-2-worn")
        Closet.restore(emptyMap())
    }
}
