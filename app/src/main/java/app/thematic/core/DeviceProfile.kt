package app.thematic.core

import android.content.Context
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

/** Where the selfie camera sits, which changes where characters can go. */
enum class CutoutShape(val label: String) {
    NONE("No cut-out"),
    PUNCH_CENTER("Centre punch-hole"),
    PUNCH_LEFT("Left punch-hole"),
    PUNCH_RIGHT("Right punch-hole"),
    PILL("Pill cut-out"),
    WATERDROP("Waterdrop notch"),
    NOTCH("Wide notch"),
}

/**
 * Everything we know about the phone: brand, Android skin and where the status
 * bar things usually live on it. Live accessibility scanning refines this; the
 * profile is the fallback and the source of the calibration defaults.
 */
data class DeviceProfile(
    val manufacturer: String,
    val brand: String,
    val model: String,
    val androidVersion: String,
    val sdk: Int,
    val skin: String,
    val skinVersion: String?,
    val widthPx: Int,
    val heightPx: Int,
    val density: Float,
    val statusBarPx: Int,
    val navBarPx: Int,
    val cutout: RectF?,
    val cutoutShape: CutoutShape,
    val cornerRadiusPx: Int,
    val refreshRate: Float,
    /** -1 clock on the left, 1 on the right, 0 centre */
    val clockSide: Int,
    val tips: List<String>,
    /** Swiping the app away force-stops it here, which also switches its Accessibility service off. */
    val killsOnSwipe: Boolean = false,
) {
    val prettyName: String
        get() {
            val b = brand.replaceFirstChar { it.uppercase() }
            return if (model.startsWith(b, ignoreCase = true)) model else "$b $model"
        }
    val skinLabel: String get() = if (skinVersion.isNullOrBlank()) skin else "$skin $skinVersion"
    val statusBarDp: Int get() = (statusBarPx / density).toInt()
    val screenInches: Float
        get() {
            val w = widthPx / (density * 160f) ; val h = heightPx / (density * 160f)
            return kotlin.math.sqrt(w * w + h * h)
        }

    /** Best guess positions of status icons when live scanning isn't available. */
    fun estimateAnchors(width: Float = widthPx.toFloat(), sbH: Float = statusBarPx.toFloat()): List<Anchor> {
        val dp = density
        val iconH = 16f * dp
        val cy = (sbH * 0.52f).coerceAtLeast(iconH / 2f + 2f * dp)
        val top = cy - iconH / 2f
        val bottom = cy + iconH / 2f
        val edge = max(16f * dp, cornerRadiusPx * 0.45f)
        val out = ArrayList<Anchor>()
        if (clockSide == 1) {
            // clock on the right (some EMUI builds), icons on the left
            out += Anchor("est:clock", AnchorKind.CLOCK, RectF(width - edge - 42f * dp, top, width - edge, bottom))
            out += Anchor("est:battery", AnchorKind.BATTERY, RectF(width - edge - 72f * dp, top + 2f * dp, width - edge - 50f * dp, bottom - 2f * dp))
            out += Anchor("est:signal", AnchorKind.SIGNAL, RectF(edge, top, edge + 16f * dp, bottom))
            out += Anchor("est:wifi", AnchorKind.WIFI, RectF(edge + 20f * dp, top, edge + 37f * dp, bottom))
            out += Anchor("est:notifs", AnchorKind.NOTIFS, RectF(edge + 44f * dp, top, edge + 90f * dp, bottom))
        } else {
            val clockL = if (clockSide == 0) width / 2f - 21f * dp else edge
            out += Anchor("est:clock", AnchorKind.CLOCK, RectF(clockL, top, clockL + 42f * dp, bottom))
            out += Anchor("est:battery", AnchorKind.BATTERY, RectF(width - edge - 24f * dp, top + 2f * dp, width - edge, bottom - 2f * dp))
            out += Anchor("est:signal", AnchorKind.SIGNAL, RectF(width - edge - 44f * dp, top, width - edge - 29f * dp, bottom))
            out += Anchor("est:wifi", AnchorKind.WIFI, RectF(width - edge - 64f * dp, top, width - edge - 48f * dp, bottom))
            if (clockSide != 0) out += Anchor("est:notifs", AnchorKind.NOTIFS, RectF(clockL + 48f * dp, top, clockL + 96f * dp, bottom))
        }
        return out
    }

    private fun max(a: Float, b: Float) = if (a > b) a else b

    companion object {
        @Volatile private var cached: DeviceProfile? = null

        fun get(ctx: Context): DeviceProfile = cached ?: detect(ctx).also { cached = it }

        /** Tests pretend to be another phone. */
        fun resetForTests() { cached = null }

        fun detect(ctx: Context): DeviceProfile {
            val res = ctx.resources
            val dm: DisplayMetrics = res.displayMetrics
            val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            var w = dm.widthPixels
            var h = dm.heightPixels
            var cut: RectF? = null
            var corner = 0
            var sb = dimen(ctx, "status_bar_height")
            var nav = dimen(ctx, "navigation_bar_height")
            if (Build.VERSION.SDK_INT >= 30) {
                val m = wm.currentWindowMetrics
                w = m.bounds.width(); h = m.bounds.height()
                val ins = m.windowInsets
                val sbi = ins.getInsets(android.view.WindowInsets.Type.statusBars()).top
                if (sbi > 0) sb = sbi
                val nb = ins.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom
                nav = nb
                ins.displayCutout?.boundingRects?.firstOrNull { it.top < h / 4 }?.let { cut = RectF(it) }
                if (Build.VERSION.SDK_INT >= 31) {
                    ins.getRoundedCorner(android.view.RoundedCorner.POSITION_TOP_LEFT)?.let { corner = it.radius }
                }
            } else {
                @Suppress("DEPRECATION")
                val real = android.graphics.Point().also { wm.defaultDisplay.getRealSize(it) }
                w = real.x; h = real.y
                if (Build.VERSION.SDK_INT >= 29) {
                    @Suppress("DEPRECATION")
                    wm.defaultDisplay.cutout?.boundingRects?.firstOrNull { it.top < h / 4 }?.let { cut = RectF(it) }
                }
            }
            if (w > h) { val t = w; w = h; h = t } // always describe portrait
            val shape = shapeOf(cut, w, dm.density)
            @Suppress("DEPRECATION")
            val refresh = try { wm.defaultDisplay.refreshRate } catch (_: Throwable) { 60f }

            val man = Build.MANUFACTURER.orEmpty()
            val brand = Build.BRAND.orEmpty()
            val (skin, ver) = skinOf(man.lowercase(), brand.lowercase())
            val side = when {
                skin.startsWith("EMUI") && (ver?.substringBefore('.')?.toIntOrNull() ?: 0) < 10 -> 1
                else -> -1
            }
            val tips = tipsFor(skin, Build.VERSION.SDK_INT)
            return DeviceProfile(
                manufacturer = man, brand = brand, model = Build.MODEL.orEmpty(),
                androidVersion = Build.VERSION.RELEASE.orEmpty(), sdk = Build.VERSION.SDK_INT,
                skin = skin, skinVersion = ver,
                widthPx = w, heightPx = h, density = dm.density,
                statusBarPx = if (sb > 0) sb else (24 * dm.density).toInt(),
                navBarPx = nav, cutout = cut, cutoutShape = shape, cornerRadiusPx = corner,
                refreshRate = refresh, clockSide = side, tips = tips,
                killsOnSwipe = skin in SWIPE_KILLERS || skin.contains("Funtouch") || skin.contains("Origin"),
            )
        }

        private fun dimen(ctx: Context, name: String): Int {
            val id = ctx.resources.getIdentifier(name, "dimen", "android")
            return if (id > 0) ctx.resources.getDimensionPixelSize(id) else 0
        }

        private fun shapeOf(c: RectF?, w: Int, density: Float): CutoutShape {
            if (c == null || c.width() <= 0f) return CutoutShape.NONE
            val cw = c.width() / density
            val cx = c.centerX() / w
            return when {
                cw > 120f -> CutoutShape.NOTCH
                cw > 60f -> if (c.height() / density > 28f) CutoutShape.NOTCH else CutoutShape.PILL
                cw > 34f && c.top <= 1f -> CutoutShape.WATERDROP
                cx < 0.3f -> CutoutShape.PUNCH_LEFT
                cx > 0.7f -> CutoutShape.PUNCH_RIGHT
                else -> CutoutShape.PUNCH_CENTER
            }
        }

        private fun prop(key: String): String? = try {
            val p = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
            val out = BufferedReader(InputStreamReader(p.inputStream)).use { it.readLine() }
            p.waitFor(400, TimeUnit.MILLISECONDS)
            out?.trim()?.takeIf { it.isNotEmpty() }
        } catch (_: Throwable) { null }

        private fun skinOf(man: String, brand: String): Pair<String, String?> {
            fun any(vararg s: String) = s.any { man.contains(it) || brand.contains(it) }
            return when {
                any("samsung") -> {
                    val v = prop("ro.build.version.oneui")?.toIntOrNull()
                    "One UI" to v?.let { "${it / 10000}.${(it / 100) % 100}" }
                }
                any("xiaomi", "redmi", "poco") -> {
                    val hyper = prop("ro.mi.os.version.name")
                    if (hyper != null) "HyperOS" to hyper.removePrefix("OS")
                    else "MIUI" to prop("ro.miui.ui.version.name")?.removePrefix("V")
                }
                any("oneplus") -> (if (prop("ro.build.version.oplusrom") != null) "OxygenOS" else "OxygenOS") to
                    (prop("ro.build.version.oplusrom") ?: prop("ro.oxygen.version"))?.removePrefix("V")
                any("realme") -> "realme UI" to prop("ro.build.version.realmeui")?.removePrefix("V")
                any("oppo") -> "ColorOS" to (prop("ro.build.version.oplusrom") ?: prop("ro.build.version.opporom"))?.removePrefix("V")
                any("vivo", "iqoo") -> (prop("ro.vivo.os.name") ?: "Funtouch OS") to prop("ro.vivo.os.version")
                any("honor") -> "MagicOS" to (prop("ro.build.version.magic") ?: prop("ro.build.version.emui"))?.substringAfterLast('_')
                any("huawei") -> "EMUI" to prop("ro.build.version.emui")?.substringAfterLast('_')
                any("google") -> "Pixel UI" to null
                any("motorola", "lenovo") -> "My UX" to null
                any("nothing") -> "Nothing OS" to prop("ro.build.version.nothing")
                any("sony") -> "Xperia UI" to null
                any("asus") -> "ZenUI" to null
                any("tecno") -> "HiOS" to prop("ro.tranos.version")
                any("infinix") -> "XOS" to prop("ro.tranos.version")
                any("itel") -> "itel OS" to null
                any("nokia", "hmd") -> "Stock Android" to null
                any("fairphone") -> "Fairphone OS" to null
                else -> "Android" to null
            }
        }

        private val SWIPE_KILLERS = setOf("ColorOS", "OxygenOS", "realme UI", "HyperOS", "MIUI", "EMUI", "MagicOS", "HiOS", "XOS", "itel OS")

        /** Where to stop the system from switching Thematic off, in this phone's own words. */
        fun keepAliveSteps(skin: String, hiddenFromRecents: Boolean = false): List<String> = when {
            skin == "ColorOS" || skin == "OxygenOS" || skin == "realme UI" -> listOf(
                "Open your recent apps, pull Thematic's card down (or tap ⋮) and choose Lock.",
                "Settings → Apps → App management → Thematic → Battery usage: turn on Allow background activity and Allow auto launch.",
            )
            skin == "HyperOS" || skin == "MIUI" -> listOf(
                "Open your recent apps, press and hold Thematic's card and tap the lock.",
                "Settings → Apps → Thematic: turn on Autostart, and set Battery saver to No restrictions.",
            )
            skin.contains("Funtouch") || skin.contains("Origin") -> listOf(
                "Open your recent apps and pull Thematic's card down to lock it.",
                "Settings → Battery → Background power consumption: allow Thematic.",
            )
            skin == "EMUI" || skin == "MagicOS" -> listOf(
                "Open your recent apps and pull Thematic's card down to lock it.",
                "Settings → Battery → App launch → Thematic → Manage manually: turn on all three switches.",
            )
            skin == "HiOS" || skin == "XOS" || skin == "itel OS" -> listOf(
                "Open your recent apps and lock Thematic's card.",
                "Phone Master → App management → Auto-start: allow Thematic.",
            )
            else -> listOf("Settings → Apps → Thematic → Battery: choose Unrestricted.")
        }.filter { !hiddenFromRecents || !it.contains("recent apps") } // nothing to lock when it isn't there

        private fun tipsFor(skin: String, sdk: Int): List<String> {
            val t = ArrayList<String>()
            if (sdk >= 33) t += "Android ${if (sdk >= 35) "15" else if (sdk >= 34) "14" else "13"} blocks Accessibility for sideloaded apps until you tap ⋮ → \"Allow restricted settings\" in App info."
            when {
                skin.startsWith("One UI") -> t += "Samsung: add Thematic to Settings → Battery → Background usage limits → Never sleeping apps."
                skin == "HyperOS" || skin == "MIUI" -> {
                    t += "Xiaomi: turn on Autostart and set Battery saver to \"No restrictions\" for Thematic."
                    t += "Xiaomi: allow \"Display pop-up windows while running in background\" in Other permissions."
                }
                skin == "ColorOS" || skin == "OxygenOS" || skin == "realme UI" ->
                    t += "Lock Thematic in Recents (pull its card down) and allow Auto launch, or the system may stop it."
                skin.contains("Funtouch") || skin.contains("Origin") -> t += "vivo: allow Background power consumption & Autostart for Thematic."
                skin == "EMUI" || skin == "MagicOS" -> t += "Set App launch → Thematic → Manage manually and enable all three switches."
                skin == "HiOS" || skin == "XOS" -> t += "Add Thematic to the Phone Master whitelist so the characters keep running."
            }
            return t
        }
    }
}

fun Rect.toRectF() = RectF(this)
