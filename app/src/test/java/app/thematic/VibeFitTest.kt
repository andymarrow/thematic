package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.thematic.core.Store
import app.thematic.ui.ThematicTheme
import app.thematic.ui.ThemePickerPage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * "Pick your vibe" on real phones: the status and navigation bars take 40–80dp off the screen,
 * and many people use bigger text. The card names must never land on the little preview.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class VibeFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun bounds(tag: String): Rect? {
        val n = rule.onAllNodesWithTag(tag).fetchSemanticsNodes()
        return n.firstOrNull()?.boundsInRoot
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "vibe-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun namesNeverLandOnThePreview() {
        Store.init(rule.activity)
        rule.mainClock.autoAdvance = false
        Store.update { it.copy(theme = "sweet", themePicked = false) }
        var height by mutableStateOf(850)
        var fontScale by mutableStateOf(1f)
        rule.setContent {
            val d = LocalDensity.current
            val apps = androidx.compose.runtime.remember { app.thematic.ui.MockAppSource(app.thematic.core.InstalledApps.get(rule.activity)) }
            CompositionLocalProvider(LocalDensity provides Density(d.density, fontScale), app.thematic.ui.LocalApps provides apps) {
                ThematicTheme { Box(Modifier.requiredHeight(height.dp)) { ThemePickerPage {} } }
            }
        }
        val problems = mutableListOf<String>()
        // the full screen, a phone minus its bars, a small phone; normal and big text
        for ((h, fs) in listOf(850 to 1f, 790 to 1f, 760 to 1.15f, 720 to 1.3f, 640 to 1f, 640 to 1.3f)) {
            height = h; fontScale = fs
            repeat(30) { rule.mainClock.advanceTimeBy(16) }
            for (id in listOf("sweet", "arcade", "street", "paper")) {
                val card = bounds("vibe-card-$id") ?: continue
                val name = bounds("vibe-name-$id") ?: continue
                val mock = bounds("vibe-mock-$id")
                if (mock != null && mock.height > 1f && mock.bottom > name.top + 1f)
                    problems += "${h}dp ×$fs: $id name (top ${name.top.toInt()}) lands on its preview (bottom ${mock.bottom.toInt()})"
                if (name.top < card.top || name.bottom > card.bottom + 1f)
                    problems += "${h}dp ×$fs: $id name outside its card"
            }
            shot("${h}-${(fs * 100).toInt()}")
        }
        println("VIBE " + problems.joinToString("\n"))
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        rule.onNodeWithTag("vibe-card-sweet")
    }
}
