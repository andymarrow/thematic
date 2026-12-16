package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.unit.dp
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.character.Packs
import app.thematic.mall.Aisle
import app.thematic.mall.Closet
import app.thematic.ui.App
import app.thematic.ui.Tabs
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** The Mall on a phone: try on, wear, the moves shelf; and seven tabs that still fit a small phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h760dp-xxhdpi")
class MallShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "mall-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long, realMs: Long = 0) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 }
        // the tiles' little pictures are drawn on a background thread
        if (realMs > 0) { Thread.sleep(realMs); rule.mainClock.advanceTimeBy(32) }
    }

    @Test
    fun mallOnAPhone() {
        Store.init(rule.activity)
        val gang = Packs.byId("midnight")!!.members.take(3)
        Store.update { it.copy(onboarded = true, themePicked = true, live = true, squad = gang.map { m -> SquadSlot(m.id, m.spot) }) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)

        // seven tabs, every one of them on the screen of a small phone
        assertEquals(7, Tabs.all.size)
        val width = rule.onRoot().getBoundsInRoot().right
        for (t in Tabs.all) {
            if (t.id == "collect" && !app.thematic.net.Account.available) continue
            val b = rule.onAllNodesWithContentDescription(t.label).onFirst().getBoundsInRoot()
            assertTrue("${t.label} fits (${b.right} of $width)", b.right <= width && b.left >= 0.dp)
        }

        rule.onAllNodesWithContentDescription("Mall").onFirst().performClick()
        advance(1200, realMs = 2500)
        shot("01-hats")

        // try a bucket hat on everyone, then wear it
        rule.onNodeWithTag("piece-bucket").performClick()
        advance(800, realMs = 600)
        shot("02-try")
        rule.onNodeWithTag("mall-wear").performClick()
        advance(400)
        assertEquals("bucket", Closet.choiceOf(null, Aisle.HATS)?.id)

        // the shoes shelf, then the moves: a free one plays on the stage
        rule.onNodeWithTag("mall-shelves").performScrollToIndex(Aisle.FEET.ordinal)
        advance(100)
        rule.onNodeWithTag("shelf-feet").performClick()
        advance(800, realMs = 1500)
        shot("03-shoes")
        rule.onNodeWithTag("mall-shelves").performScrollToIndex(Aisle.values().size)
        advance(100)
        rule.onNodeWithTag("shelf-moves").performClick()
        advance(600)
        // the first everyday move, in the first row of tiles
        val first = app.thematic.mall.Catalog.moves.first { it.shelf == app.thematic.mall.Shelf.EVERYDAY }
        rule.onNodeWithTag("move-${first.id}").performClick()
        advance(900)
        shot("04-moves")
        rule.onNodeWithTag("mall").assertExists()
        Closet.wear(Closet.EVERYONE, Aisle.HATS, null)
    }
}
