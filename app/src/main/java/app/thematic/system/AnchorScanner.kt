package app.thematic.system

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.graphics.RectF
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.thematic.core.InstalledApps
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind

/**
 * Reads where things really are on this phone, using the accessibility tree:
 *  - SystemUI status bar: clock, battery, Wi-Fi, signal, notification icons
 *  - the launcher: every app icon on the visible home screen page (+ dock)
 *  - the keyboard window
 * Works across Pixel, One UI, HyperOS, ColorOS & friends because it matches on
 * view ids *and* content descriptions, then falls back to geometry.
 */
class AnchorScanner(private val apps: InstalledApps) {

    class Result(
        val status: List<Anchor>,
        val statusBarFound: Boolean,
        val statusBarBottom: Int,
        val icons: List<Anchor>,
        val keyboardTop: Int?,
        val launcherVisible: Boolean,
        val activePkg: String?,
        /** The notification shade / quick settings is pulled down (a big SystemUI window). */
        val shadeOpen: Boolean = false,
    )

    private val r = Rect()
    private val timeRx = Regex("^\\d{1,2}[:.]\\d{2}(\\s?[AaPp][Mm])?$")

    fun scan(svc: AccessibilityService, screenW: Int, screenH: Int, statusBarH: Int, dp: Float): Result {
        val windows: List<AccessibilityWindowInfo> = try { svc.windows } catch (_: Throwable) { emptyList() }
        val status = ArrayList<Anchor>()
        var sbFound = false
        var sbBottom = statusBarH
        val icons = ArrayList<Anchor>()
        var kbTop: Int? = null
        var launcherVisible = false
        var activePkg: String? = null
        var shade = false
        val home = apps.homePackages

        for (w in windows) {
            when (w.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> {
                    w.getBoundsInScreen(r)
                    if (r.height() > 80 * dp && r.top > screenH / 3) kbTop = r.top
                }
                AccessibilityWindowInfo.TYPE_SYSTEM -> {
                    val root = w.root ?: continue
                    try {
                        if (root.packageName?.toString() != "com.android.systemui") continue
                        w.getBoundsInScreen(r)
                        // the pulled-down shade (Android 12+: its own window; older: the status bar window grows)
                        if (r.height() > screenH * 0.42f && r.width() > screenW * 0.6f) shade = true
                        // the status bar window: hugs the top, as wide as the screen and not very tall
                        else if (r.top <= 0 && r.width() >= screenW * 0.9f && r.height() in 1..(statusBarH * 3)) {
                            sbFound = true
                            sbBottom = r.bottom.coerceAtMost(statusBarH * 2)
                            collectStatus(root, status, statusBarH, screenW, dp, 0)
                        }
                    } finally { recycle(root) }
                }
                AccessibilityWindowInfo.TYPE_APPLICATION -> {
                    val root = w.root ?: continue
                    try {
                        val pkg = root.packageName?.toString()
                        // only the window you're actually using says what's in front; never guess from z-order
                        if (w.isActive || w.isFocused) activePkg = pkg
                        if (pkg != null && pkg in home) {
                            launcherVisible = launcherVisible || w.isActive || w.isFocused
                            collectIcons(root, icons, screenW, screenH, dp, 0)
                        }
                    } finally { recycle(root) }
                }
            }
        }
        return Result(
            status = dedupe(status), statusBarFound = sbFound, statusBarBottom = sbBottom,
            icons = icons.distinctBy { it.id }, keyboardTop = kbTop, launcherVisible = launcherVisible,
            activePkg = activePkg, shadeOpen = shade,
        )
    }

    private fun recycle(n: AccessibilityNodeInfo) {
        @Suppress("DEPRECATION")
        if (android.os.Build.VERSION.SDK_INT < 33) try { n.recycle() } catch (_: Throwable) {}
    }

    // ---------------------------------------------------------------- status bar

    private fun kindOf(n: AccessibilityNodeInfo): AnchorKind? {
        val id = n.viewIdResourceName?.substringAfter(":id/")?.lowercase() ?: ""
        val desc = n.contentDescription?.toString()?.lowercase()?.replace('\u2011', '-')?.replace('\u2010', '-') ?: ""
        val text = n.text?.toString()?.trim() ?: ""
        if (id.contains("keyguard") || id.contains("date") || id.contains("qs_") || id.contains("quick")) return null
        return when {
            id == "clock" || id.endsWith("_clock") || id.startsWith("clock") || (text.isNotEmpty() && timeRx.matches(text)) -> AnchorKind.CLOCK
            id.contains("battery") || desc.contains("battery") || desc.contains("배터리") || desc.contains("batterie") || desc.contains("batería") -> AnchorKind.BATTERY
            id.contains("wifi") || desc.contains("wi-fi") || desc.contains("wifi") || desc.contains("wlan") || desc.contains("wi fi") -> AnchorKind.WIFI
            id.contains("mobile") || id.contains("signal") || id.contains("sim") || desc.contains("signal") || desc.contains("bars") ||
                desc.contains("phone") && desc.contains("bar") || desc.contains("5g") || desc.contains("lte") || desc.contains("4g") -> AnchorKind.SIGNAL
            id.contains("notification_icon") || id.contains("notificationicons") || id == "notifications" -> AnchorKind.NOTIFS
            else -> null
        }
    }

    private fun collectStatus(n: AccessibilityNodeInfo, out: ArrayList<Anchor>, sbH: Int, screenW: Int, dp: Float, depth: Int) {
        if (depth > 18) return
        n.getBoundsInScreen(r)
        val inBar = r.top < sbH * 1.2f && r.bottom > 0 && r.height() > 2 && r.width() > 2 && r.height() <= sbH * 1.5f
        if (inBar && n.isVisibleToUser) {
            val k = kindOf(n)
            if (k != null) {
                out += Anchor("sb:${k.name}:${r.left}", k, RectF(r))
            } else if (n.childCount == 0 && r.width() < 40 * dp && r.height() < 30 * dp && (n.contentDescription != null || n.className?.contains("Image") == true)) {
                out += Anchor("sb:icon:${r.left}", AnchorKind.STATUS_ICON, RectF(r), label = n.contentDescription?.toString())
            }
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            try { collectStatus(c, out, sbH, screenW, dp, depth + 1) } finally { recycle(c) }
        }
    }

    /** Keep the tightest box per kind (containers often repeat the same description). */
    private fun dedupe(list: List<Anchor>): List<Anchor> {
        val out = ArrayList<Anchor>()
        for (k in AnchorKind.entries) {
            val of = list.filter { it.kind == k }
            if (of.isEmpty()) continue
            if (k == AnchorKind.STATUS_ICON) { out += of.take(8); continue }
            if (k == AnchorKind.NOTIFS) { out += of.maxBy { it.rect.width() }; continue }
            // smallest non-trivial box wins
            val best = of.filter { it.rect.width() >= 6f }.minByOrNull { it.rect.width() * it.rect.height() } ?: of.first()
            out += best.copy(id = "sb:${k.name.lowercase()}")
        }
        return out
    }

    // ---------------------------------------------------------------- launcher

    private fun collectIcons(n: AccessibilityNodeInfo, out: ArrayList<Anchor>, screenW: Int, screenH: Int, dp: Float, depth: Int) {
        if (depth > 22 || out.size > 40) return
        n.getBoundsInScreen(r)
        if (!n.isVisibleToUser || r.width() <= 0 || r.height() <= 0) return
        val text = n.text?.toString()
        val desc = n.contentDescription?.toString()
        val label = text ?: desc
        val small = r.width() < screenW * 0.4f && r.height() < 160 * dp && r.width() > 30 * dp && r.height() > 30 * dp
        if (small && label != null) {
            val pkg = apps.pkgForLabel(label) ?: apps.pkgForLabel(desc)
                ?: desc?.let { d -> apps.pkgForLabel(d.substringBefore(',').substringBefore('(')) }
            if (pkg != null && (n.isClickable || n.isLongClickable || n.parent?.isClickable == true)) {
                val icon = iconRect(r, hasLabel = !text.isNullOrBlank(), dp)
                if (icon.top > 0 && icon.bottom < screenH) {
                    out += Anchor("app:$pkg", AnchorKind.APP_ICON, icon, pkg, label)
                    return
                }
            }
        }
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            try { collectIcons(c, out, screenW, screenH, dp, depth + 1) } finally { recycle(c) }
        }
    }

    /** Launcher cells are icon + label; estimate the square icon graphic inside the cell. */
    private fun iconRect(cell: Rect, hasLabel: Boolean, dp: Float): RectF {
        val w = cell.width().toFloat(); val h = cell.height().toFloat()
        return if (!hasLabel || h < w * 1.05f) {
            val s = (kotlin.math.min(w, h) * 0.78f).coerceIn(36f * dp, 76f * dp)
            val cx = cell.exactCenterX(); val cy = cell.exactCenterY() - if (hasLabel) 10f * dp else 0f
            RectF(cx - s / 2f, cy - s / 2f, cx + s / 2f, cy + s / 2f)
        } else {
            val labelH = 22f * dp
            val avail = h - labelH
            val s = kotlin.math.min(w * 0.72f, avail * 0.92f).coerceIn(36f * dp, 76f * dp)
            val top = cell.top + kotlin.math.max(0f, (avail - s) * 0.55f)
            val cx = cell.exactCenterX()
            RectF(cx - s / 2f, top, cx + s / 2f, top + s)
        }
    }
}
