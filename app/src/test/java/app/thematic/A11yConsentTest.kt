package app.thematic

import android.content.Context
import android.graphics.Bitmap
import android.provider.Settings as AndroidSettings
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import app.thematic.core.Settings
import app.thematic.core.Store
import app.thematic.ui.A11yConsent
import app.thematic.ui.PermissionsPage
import app.thematic.ui.SheetHost
import app.thematic.ui.Sheets
import app.thematic.ui.ThematicTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Accessibility settings open only after the person has read what Floofs uses it for and agreed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w392dp-h850dp-xxhdpi")
class A11yConsentTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun advance(ms: Long) = repeat(((ms + 15) / 16).toInt()) { rule.mainClock.advanceTimeBy(16) }
    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }; idle() }
    private fun tapText(text: String) { rule.onAllNodesWithText(text).onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }; idle() }
    private fun idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); advance(600) }
    private fun opened() = Shadows.shadowOf(rule.activity).nextStartedActivity
    private fun shot(name: String) {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @After fun tearDown() { Sheets.close(); Store.update { Settings(onboarded = true) } }

    @Test fun asksOnceThenOpensSettings() {
        val ctx = rule.activity
        ctx.getSharedPreferences("thematic", Context.MODE_PRIVATE).edit().clear().commit()
        Store.update { Settings(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false) }
        rule.setContent { ThematicTheme { Box(Modifier.fillMaxSize()) { PermissionsPage(); SheetHost() } } }
        idle()

        tapText("Open Accessibility")
        assertTrue("what Floofs reads is shown first", tagged("a11y-disclosure"))
        assertNull("nothing opens before a yes", opened())
        shot("a11y-consent-sweet")

        tap("a11y-not-now")
        assertFalse(tagged("a11y-disclosure"))
        assertNull("not now means not now", opened())
        assertFalse(A11yConsent.agreed(ctx))

        tapText("Open Accessibility")
        tap("a11y-agree")
        assertEquals(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS, opened()?.action)
        assertTrue(A11yConsent.agreed(ctx))
        assertFalse(tagged("a11y-disclosure"))

        tapText("Open Accessibility")
        assertFalse("asked once is enough", tagged("a11y-disclosure"))
        assertEquals(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS, opened()?.action)
    }

    @Test fun readsWellInEveryLook() {
        rule.activity.getSharedPreferences("thematic", Context.MODE_PRIVATE).edit().clear().commit()
        Store.update { Settings(onboarded = true, themePicked = true, theme = "arcade", deviceScanned = true, live = false) }
        rule.setContent { ThematicTheme { Box(Modifier.fillMaxSize()) { PermissionsPage(); SheetHost() } } }
        idle()
        for (look in listOf("arcade", "street", "paper")) {
            Store.update { it.copy(theme = look) }
            idle()
            A11yConsent.open(rule.activity)
            idle()
            assertTrue(tagged("a11y-disclosure"))
            shot("a11y-consent-$look")
            Sheets.close()
            idle()
        }
    }
}
