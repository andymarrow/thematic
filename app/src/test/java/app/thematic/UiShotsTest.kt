package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class UiShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String, full: Boolean = false) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        if (full) FileOutputStream(File(dir, "full-$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "ui-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 }
    }

    private fun tab(label: String) {
        rule.onAllNodesWithContentDescription(label).onFirst().performClick()
    }

    /** Where a pack's card sits in the Sweet gallery: two header rows, then new packs first. */
    private fun cardIndex(id: String) = 2 + app.thematic.character.Packs.all.sortedBy { if (it.isNew) 50 else 99 }.indexOfFirst { it.id == id }

    private fun click(text: String) {
        rule.onAllNodesWithText(text, substring = true, ignoreCase = true).onFirst().performClick()
    }

    @Test
    fun screens() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = false, squad = emptyList(), packId = null, live = false, theme = "sweet", themePicked = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
        shot("00-vibe")
        click("Street")
        advance(1200)
        shot("00-vibe-street")
        click("Sweet")
        advance(800)
        click("Use Sweet")
        advance(3000)
        shot("01-welcome")
        click("Let's set it up")
        advance(4500)
        shot("02-scan")
        click("Looks right")
        advance(1500)
        shot("03-perms")
        click("Pick my first pack")
        advance(2500)
        shot("04-gallery")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(5)
        advance(1500)
        shot("05-gallery-scrolled")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(cardIndex("midnight"))
        advance(600)
        click("Midnight Mews")
        advance(2500)
        shot("06-detail")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(2)
        advance(600)
        click("Plug in")
        advance(900)
        click("Notification")
        advance(700)
        shot("08-detail-sim")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(1)
        advance(300)
        shot("07-detail-events")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(4)
        advance(1500)
        shot("09-detail-moves")
        click("Wear this pack")
        advance(500)
        shot("10-wear")
        advance(2500)
        shot("11-setup")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1000)
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1500)
        tab("Squad")
        advance(2000)
        shot("12-squad")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(6)
        advance(1200)
        shot("13-squad-more")
        tab("Care")
        advance(2000)
        shot("14-care")
        tab("Settings")
        advance(2000)
        shot("15-settings")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(5)
        advance(1200)
        shot("16-settings-where")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(7)
        advance(1500)
        shot("17-settings-wardrobe")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(11)
        advance(1200)
        shot("18-settings-perms")
        // the new packs
        tab("Packs")
        advance(1500)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(cardIndex("heroes"))
        advance(600)
        click("Pocket Heroes")
        advance(2500)
        shot("19-heroes")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1200)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(3)
        advance(1500)
        shot("20-gallery-new")
    }

    /** The blind-box pack cards in every theme, top of the list and further down. */
    @Test
    fun boxes() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", live = true) }
        Store.wearPack("midnight")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        for (t in listOf("sweet", "arcade", "street", "paper")) {
            Store.update { it.copy(theme = t) }
            advance(400)
            tab("Packs")
            advance(2400)
            shot("box-$t-1")
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(8)
            advance(1500)
            shot("box-$t-2")
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(16)
            advance(1500)
            shot("box-$t-3")
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
            advance(600)
        }
    }

    /** The main screens in every theme, to compare side by side. */
    @Test
    fun themes() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", live = true) }
        Store.wearPack("midnight")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        for (t in listOf("arcade", "street", "paper", "sweet")) {
            Store.update { it.copy(theme = t) }
            advance(400)
            tab("Packs")
            advance(2200)
            shot("t-$t-1-gallery")
            click("Midnight Mews")
            advance(2200)
            shot("t-$t-2-detail")
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(2)
            advance(900)
            shot("t-$t-3-size")
            rule.activity.onBackPressedDispatcher.onBackPressed()
            advance(1200)
            tab("Squad")
            advance(1500)
            shot("t-$t-4-squad")
            tab("Settings")
            advance(1500)
            shot("t-$t-5-settings")
            tab("Care")
            advance(1500)
            shot("t-$t-6-care")
        }
    }
}
