package app.thematic

import android.os.Looper
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.thematic.core.Health
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.TimeUnit

/**
 * The screen repair (what the app does to itself when its picture gets stuck) must leave everything
 * as it was: the same tab showing, the window back on screen, and the characters on the phone told
 * the app is open again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class RepairTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun advance(ms: Long) = repeat(((ms + 15) / 16).toInt()) { rule.mainClock.advanceTimeBy(16) }
    private fun tags(): List<String> = rule.onAllNodes(SemanticsMatcher("tag") { it.config.getOrNull(SemanticsProperties.TestTag) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false).map { it.config[SemanticsProperties.TestTag] }

    @Test fun repairLeavesTheAppAsItWas() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false) }
        Store.wearPack("midnight")
        Store.appInFront.value = true
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
        rule.onAllNodesWithContentDescription("World").onFirst().performClick()
        advance(1500)
        assertTrue("on World before: ${tags()}", "tab-world" in tags())

        val decor = rule.activity.window.decorView
        rule.runOnUiThread { Health.rebuild(rule.activity) }
        assertEquals(View.INVISIBLE, decor.visibility)
        shadowOf(Looper.getMainLooper()).idleFor(400, TimeUnit.MILLISECONDS)
        advance(1500)
        assertEquals(View.VISIBLE, decor.visibility)
        assertTrue("the phone's characters know the app is open", Store.appInFront.value)
        assertTrue("on World after: ${tags()}", "tab-world" in tags())
        assertEquals(1, tags().count { it.startsWith("tab-") })

        // and it still works: another tab opens
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(1500)
        assertTrue("on Squad after: ${tags()}", "tab-squad" in tags())
        Store.appInFront.value = false
    }
}
