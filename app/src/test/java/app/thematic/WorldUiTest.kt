package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.Pocketville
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class WorldUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "world-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 } }

    private fun at(h: Int, m: Int) { Pocketville.testClock = 20_000.0 * 1440.0 + h * 60 + m }

    @Test
    fun worldTab() {
        at(12, 30)
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, theme = "sweet", themePicked = true) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        rule.onAllNodesWithContentDescription("World").onFirst().performClick()
        advance(6000)
        shot("01-town")
        // tap someone standing in view
        val d = rule.activity.resources.displayMetrics.density
        val cam = Pocketville.camX
        val town = Pocketville.get(d, object : app.thematic.engine.Engine.AppInfoSource { override fun icon(pkg: String) = null; override fun label(pkg: String) = null })
        println("WORLD: clock=${town.minuteOfDay} time=${town.time} up=${town.awakeCount()} vis=${town.folks.count { it.visible }} out=${town.folks.count { !it.inside }} cam=$cam w=${town.width}")
        val f = town.folks.firstOrNull { it.visible && it.settled && it.meet == null && it.pet.x - cam > 60 * d && it.pet.x - cam < 330 * d }
        assertTrue("someone should be in view", f != null)
        val x = f!!.pet.x - cam; val y = f.pet.y - f.pet.size * 0.4f
        rule.onRoot().performTouchInput { click(Offset(x, y)) }
        advance(2500)
        shot("02-card")
    }

    @Test
    fun worldAtNight() {
        at(23, 40)
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, theme = "sweet", themePicked = true) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        rule.onAllNodesWithContentDescription("World").onFirst().performClick()
        advance(5000)
        shot("03-night")
    }
}
