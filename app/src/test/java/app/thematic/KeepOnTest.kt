package app.thematic

import android.graphics.Bitmap
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.core.Diag
import app.thematic.core.DeviceProfile
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.system.KeepOn
import app.thematic.system.ThematicAccessibilityService
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowBuild
import java.io.File
import java.io.FileOutputStream

/** "Every time I close the app, Accessibility is gone": what we do about it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class KeepOnTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    @After fun tidy() { DeviceProfile.resetForTests() }

    private fun oppo() {
        ShadowBuild.setManufacturer("OPPO"); ShadowBuild.setBrand("OPPO"); ShadowBuild.setModel("CPH2581")
        DeviceProfile.resetForTests()
    }

    private fun setEnabled(on: Boolean) {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Settings.Secure.putString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            if (on) KeepOn.component(ctx).flattenToString() else "com.other/.Svc",
        )
    }

    @Test
    fun noticesItGotSwitchedOffAndPutsItBack() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.update { it.copy(a11yWanted = false, hideFromRecents = null) }
        setEnabled(false)
        assertFalse("never turned on: nothing to complain about", KeepOn.switchedOff(ctx))

        setEnabled(true)
        Store.update { it.copy(a11yWanted = true) }   // what onServiceConnected does
        assertFalse(KeepOn.switchedOff(ctx))

        setEnabled(false)                              // the phone force-stopped us
        assertTrue(KeepOn.switchedOff(ctx))
        assertFalse("can't without the adb grant", KeepOn.restore(ctx))

        shadowOf(ctx).grantPermissions(android.Manifest.permission.WRITE_SECURE_SETTINGS)
        assertTrue(KeepOn.restore(ctx))
        assertTrue(ThematicAccessibilityService.isEnabled(ctx))
        val list = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        assertTrue("other services are kept: $list", list.contains("com.other/.Svc"))
        assertEquals(1, Settings.Secure.getInt(ctx.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED))
        assertFalse(KeepOn.switchedOff(ctx))
        assertFalse("already on: nothing to do", KeepOn.restore(ctx))

        setEnabled(false)
        KeepOn.forget()                                 // "I turned it off myself"
        assertFalse(KeepOn.switchedOff(ctx))
        assertFalse(KeepOn.restore(ctx))
    }

    @Test
    fun phonesThatKillOnSwipeStayOutOfRecents() {
        val ctx = ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        oppo()
        val p = DeviceProfile.get(ctx)
        assertEquals("ColorOS", p.skin)
        assertTrue(p.killsOnSwipe)
        Store.update { it.copy(a11yWanted = true, hideFromRecents = null) }
        assertTrue(KeepOn.hidesFromRecents(ctx))
        Store.update { it.copy(hideFromRecents = false) }
        assertFalse("their choice wins", KeepOn.hidesFromRecents(ctx))
        // nothing to lock in Recents once it isn't there
        assertTrue(DeviceProfile.keepAliveSteps("ColorOS", false).any { "Recents" in it })
        assertFalse(DeviceProfile.keepAliveSteps("ColorOS", true).any { "Recents" in it })

        ShadowBuild.setManufacturer("Google"); ShadowBuild.setBrand("google"); ShadowBuild.setModel("Pixel 8")
        DeviceProfile.resetForTests()
        Store.update { it.copy(hideFromRecents = null) }
        assertFalse("stock Android doesn't force-stop on swipe", DeviceProfile.get(ctx).killsOnSwipe)
        assertFalse(KeepOn.hidesFromRecents(ctx))
    }

    @Test
    fun aBugInTheOverlayIsCaughtNotFatal() {
        val before = Diag.caught
        Diag.guard("test") { listOf<Int>()[3] }
        Diag.guard("test") { throw IllegalStateException("boom") }
        assertEquals(before + 2, Diag.caught)
        assertTrue(Diag.report("x").contains("caught in test"))
    }

    @Test
    fun squadAndSettingsShowTheWayBack() {
        oppo()
        Store.init(rule.activity)
        setEnabled(false)
        val pack = Packs.all.first()
        Store.update {
            it.copy(
                onboarded = true, themePicked = true, theme = "sweet", live = true, a11yWanted = true, hideFromRecents = null,
                packId = pack.id, squad = pack.members.take(3).map { m -> SquadSlot(m.id, app.thematic.character.Spot.BATTERY) },
            )
        }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(2000)
        shot("keepon-squad")
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        advance(1500)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(12)
        advance(1200)
        shot("keepon-settings")
    }

    private fun advance(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 } }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "ui-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
