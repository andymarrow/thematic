package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.Spotlight
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Lists of little scenes rest and take turns: pictures to look at, and the turns really go round. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class RestShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "rest-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 } }

    @Test fun galleryAndCare() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false) }
        Store.wearPack("catcafe")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
        shot("gallery")
        val lit = HashSet<Int>()
        repeat(40) { advance(500); lit += Spotlight.lit.intValue }
        println("REST turns seen: $lit")
        assertTrue("turns go round the cards: $lit", lit.size >= 3)
        shot("gallery-later")
        rule.onAllNodesWithContentDescription("Care").onFirst().performClick()
        advance(3000)
        shot("care")
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(3000)
        shot("squad")
    }
}
