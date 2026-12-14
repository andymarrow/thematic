package app.thematic.core

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager

/**
 * Compose keeps an accessibility picture of the whole screen up to date, and sends every change, as
 * soon as any accessibility service is switched on: rebuilt and compared several times a second while
 * anything scrolls or moves. On most phones the only service on is Floofs' own, which never reads
 * Floofs' own screens, so all of that ran for nobody, on the same thread that answers your fingers.
 *
 * While Floofs' service is the only one on and nothing reads the screen out loud, that work is
 * skipped. TalkBack, Voice Assistant or any other service switched on brings it straight back.
 */
object QuietA11y {
    private val main = Handler(Looper.getMainLooper())
    @Volatile var quiet = false
        private set

    private var am: AccessibilityManager? = null
    private var act: java.lang.ref.WeakReference<Activity>? = null
    private val state = AccessibilityManager.AccessibilityStateChangeListener { later() }
    private val touch = AccessibilityManager.TouchExplorationStateChangeListener { later() }

    fun start(a: Activity) {
        act = java.lang.ref.WeakReference(a)
        val m = a.getSystemService(AccessibilityManager::class.java) ?: return
        if (am !== m) {
            am?.let { old -> try { old.removeAccessibilityStateChangeListener(state); old.removeTouchExplorationStateChangeListener(touch) } catch (_: Exception) {} }
            am = m
            try { m.addAccessibilityStateChangeListener(state); m.addTouchExplorationStateChangeListener(touch) } catch (_: Exception) {}
        }
        later()
    }

    fun stop() {
        main.removeCallbacks(run)
        act = null
    }

    // after Compose has heard about the same change (it resets its list then)
    private fun later() { main.removeCallbacks(run); main.post(run) }

    private val run = Runnable { act?.get()?.let { apply(it) } }

    /** Only Floofs' own service is on, and nothing is reading the screen. */
    fun onlyOurs(a: Activity): Boolean {
        val m = am ?: return false
        if (!m.isEnabled || m.isTouchExplorationEnabled) return false
        val list = try { m.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK) } catch (_: Exception) { return false }
        return list.isNotEmpty() && list.all { it.resolveInfo?.serviceInfo?.packageName == a.packageName }
    }

    private var tries = 0

    private fun apply(a: Activity) {
        if (!onlyOurs(a)) { if (quiet) { quiet = false; Diag.log("screen picture for readers: on") }; return }
        val view = find(a.window?.peekDecorView())
        // the screen isn't up yet (Compose fills in its list as it goes up): look again in a moment
        if (view == null || !view.isAttachedToWindow) {
            if (tries++ < 20) { main.removeCallbacks(run); main.postDelayed(run, 250) }
            return
        }
        tries = 0
        try {
            val d = field(view.javaClass, "composeAccessibilityDelegate")?.get(view) ?: return
            val f = field(d.javaClass, "enabledServices") ?: return
            val now = f.get(d) as? List<*>
            if (now.isNullOrEmpty()) { quiet = true; return }
            f.set(d, emptyList<AccessibilityServiceInfo>())
            if (!quiet) Diag.log("screen picture for readers: off (only Floofs' own service is on)")
            quiet = true
        } catch (e: Exception) { Diag.caught("quietA11y", e) }
    }

    private fun field(c: Class<*>, name: String): java.lang.reflect.Field? {
        var k: Class<*>? = c
        while (k != null) {
            try { return k.getDeclaredField(name).also { it.isAccessible = true } } catch (_: NoSuchFieldException) {}
            k = k.superclass
        }
        return null
    }

    private fun find(v: View?): View? {
        if (v == null) return null
        if (v.javaClass.name == "androidx.compose.ui.platform.AndroidComposeView") return v
        if (v is ViewGroup) for (i in 0 until v.childCount) find(v.getChildAt(i))?.let { return it }
        return null
    }
}
