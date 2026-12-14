package app.thematic

import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import app.thematic.core.Store
import app.thematic.system.Stage
import app.thematic.system.ThematicAccessibilityService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The phone service runs on the same thread that draws Floofs. Reading the screen means walking every
 * window, Floofs' own included, and while that happens the app can't draw or scroll. So while Floofs
 * is open nothing is read, however many screen events come in; closing it reads once, straight away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class InAppQuietTest {
    private var svc: ThematicAccessibilityService? = null

    @After fun tidy() {
        svc?.onUnbind(null); svc = null
        Store.appInFront.value = false
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun event(type: Int, pkg: String?, cls: String? = null) = AccessibilityEvent.obtain(type).apply {
        packageName = pkg; className = cls
    }

    @Test
    fun noScreenReadsWhileTheAppIsOpen() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        Store.init(ctx)
        Store.update { it.copy(live = true, onboarded = true) }
        Store.appInFront.value = true
        val s = Robolectric.setupService(ThematicAccessibilityService::class.java)
        svc = s
        ThematicAccessibilityService::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(s)
        // the squad's own frames aren't what's tested here (and the simulated display clock is slow)
        val stage = ThematicAccessibilityService::class.java.getDeclaredField("stage").apply { isAccessible = true }.get(s) as Stage
        stage.manualFrames = true
        val l = shadowOf(Looper.getMainLooper())
        l.idleFor(Duration.ofSeconds(2))

        // a busy minute inside Floofs: its own screen changing, windows coming and going, the status bar ticking
        repeat(60) { i ->
            s.onAccessibilityEvent(event(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, ctx.packageName))
            s.onAccessibilityEvent(event(AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED, "com.android.systemui"))
            s.onAccessibilityEvent(event(AccessibilityEvent.TYPE_WINDOWS_CHANGED, null))
            s.onAccessibilityEvent(event(AccessibilityEvent.TYPE_VIEW_SCROLLED, ctx.packageName))
            if (i % 10 == 0) s.onAccessibilityEvent(event(AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, ctx.packageName, "app.thematic.MainActivity"))
            l.idleFor(Duration.ofSeconds(1))
        }
        assertEquals("screen reads while Floofs was open", 0, s.scans)

        // leaving: one fresh look right away
        Store.appInFront.value = false
        l.idleFor(Duration.ofSeconds(1))
        assertEquals("screen reads right after leaving Floofs", 1, s.scans)
    }
}
