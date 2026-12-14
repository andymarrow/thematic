package app.thematic

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.pm.ResolveInfo
import android.content.pm.ServiceInfo
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.thematic.core.QuietA11y
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * With only Floofs' own accessibility service on, Compose stops keeping an accessibility picture of
 * Floofs' screens (nobody reads it). Any other service, or a screen reader, keeps it on.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class A11yQuietTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    companion object {
        fun ours(pkg: String, name: String = "app.thematic.system.ThematicAccessibilityService") = AccessibilityServiceInfo().also { info ->
            val ri = ResolveInfo().apply { serviceInfo = ServiceInfo().apply { packageName = pkg; this.name = name } }
            AccessibilityServiceInfo::class.java.getDeclaredField("mResolveInfo").apply { isAccessible = true }.set(info, ri)
        }
    }

    private fun servicesSeenByCompose(): Int {
        val v = generateSequence(listOf(rule.activity.window.decorView)) { level ->
            level.flatMap { (it as? android.view.ViewGroup)?.let { g -> (0 until g.childCount).map(g::getChildAt) } ?: emptyList() }.ifEmpty { null }
        }.flatten().first { it.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView" }
        val d = v.javaClass.getDeclaredField("composeAccessibilityDelegate").apply { isAccessible = true }.get(v)
        return (d.javaClass.getDeclaredField("enabledServices").apply { isAccessible = true }.get(d) as List<*>).size
    }

    private fun start(vararg services: AccessibilityServiceInfo, reader: Boolean = false) {
        val am = rule.activity.getSystemService(AccessibilityManager::class.java)
        shadowOf(am).setEnabled(true)
        shadowOf(am).setTouchExplorationEnabled(reader)
        shadowOf(am).setEnabledAccessibilityServiceList(services.toList())
        rule.setContent { Column { Text("hello"); Text("there") } }
        rule.waitForIdle()
        assertTrue("Compose sees the services before", servicesSeenByCompose() > 0)
        QuietA11y.start(rule.activity)
        rule.waitForIdle()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        rule.waitForIdle()
    }

    @Test fun onlyOursGoesQuiet() {
        start(ours(rule.activity.packageName))
        assertEquals(0, servicesSeenByCompose())
        assertTrue(QuietA11y.quiet)
        QuietA11y.stop()
    }

    @Test fun anotherServiceKeepsItOn() {
        start(ours(rule.activity.packageName), ours("com.example.passwords", "com.example.passwords.Fill"))
        assertEquals(2, servicesSeenByCompose())
        assertFalse(QuietA11y.quiet)
        QuietA11y.stop()
    }

    @Test fun aScreenReaderKeepsItOn() {
        start(ours(rule.activity.packageName), reader = true)
        assertEquals(1, servicesSeenByCompose())
        assertFalse(QuietA11y.quiet)
        QuietA11y.stop()
    }
}
