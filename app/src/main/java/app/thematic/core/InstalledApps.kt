package app.thematic.core

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine

data class AppEntry(val pkg: String, val label: String, val category: AppCategory)

/** Installed launcher apps, their labels, categories and (cached) icon bitmaps. */
class InstalledApps(ctx: Context) : Engine.AppInfoSource {
    private val pm: PackageManager = ctx.applicationContext.packageManager
    private val icons = object : LruCache<String, Bitmap>(48) {}
    private val missing = HashSet<String>()
    @Volatile private var list: List<AppEntry>? = null
    @Volatile private var byLabel: Map<String, String> = emptyMap()
    val homePackage: String? by lazy {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            ?.takeIf { it != "android" }
    }
    val homePackages: Set<String> by lazy {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        // Settings registers a "fallback home" on many phones: it's not your launcher
        pm.queryIntentActivities(i, 0).mapNotNull { it.activityInfo?.packageName }
            .filter { it != "com.android.settings" && !it.endsWith(".provision") }.toSet()
    }

    private val activities = HashMap<String, Boolean>()

    /** Is pkg/cls a real activity (not a toast, dialog or floating view)? Cached. */
    fun isActivity(pkg: String, cls: String?): Boolean {
        if (cls.isNullOrEmpty()) return false
        val key = "$pkg/$cls"
        return synchronized(activities) {
            activities.getOrPut(key) {
                try { pm.getActivityInfo(android.content.ComponentName(pkg, cls), 0); true } catch (_: Throwable) { false }
            }
        }
    }

    fun all(): List<AppEntry> {
        list?.let { return it }
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val res = pm.queryIntentActivities(i, 0)
        val out = res.mapNotNull { ri ->
            val ai = ri.activityInfo?.applicationInfo ?: return@mapNotNull null
            val label = ri.loadLabel(pm)?.toString() ?: return@mapNotNull null
            AppEntry(ai.packageName, label, AppCategory.of(ai.packageName, androidCategory(ai)))
        }.distinctBy { it.pkg }.sortedBy { it.label.lowercase() }
        list = out
        byLabel = out.associate { it.label.lowercase().trim() to it.pkg }
        return out
    }

    fun refresh() { list = null; all() }

    fun pkgForLabel(label: CharSequence?): String? {
        if (label.isNullOrBlank()) return null
        if (list == null) all()
        val l = label.toString().lowercase().trim()
        return byLabel[l] ?: byLabel[l.removeSuffix(".").trim()]
    }

    fun isInstalled(pkg: String) = all().any { it.pkg == pkg }

    private val launchable = HashMap<String, Boolean>()

    /** Real apps you open from the launcher (not screenshot UIs, dialogs or system overlays). */
    fun isLaunchable(pkg: String): Boolean = launchable.getOrPut(pkg) {
        all().any { it.pkg == pkg } || try { pm.getLaunchIntentForPackage(pkg) != null } catch (_: Throwable) { false }
    }

    fun category(pkg: String): AppCategory {
        val ai = try { pm.getApplicationInfo(pkg, 0) } catch (_: Throwable) { null }
        return AppCategory.of(pkg, ai?.let { androidCategory(it) } ?: -1)
    }

    private fun androidCategory(ai: ApplicationInfo): Int =
        if (android.os.Build.VERSION.SDK_INT >= 26) ai.category else -1

    override fun icon(pkg: String): Bitmap? {
        icons.get(pkg)?.let { return it }
        if (pkg in missing) return null
        val d = try { pm.getApplicationIcon(pkg) } catch (_: Throwable) { null }
        if (d == null) { missing += pkg; return null }
        val b = toBitmap(d, 144)
        icons.put(pkg, b)
        return b
    }

    override fun label(pkg: String): String? =
        all().firstOrNull { it.pkg == pkg }?.label ?: try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Throwable) { null }

    companion object {
        @Volatile private var inst: InstalledApps? = null
        fun get(ctx: Context): InstalledApps = inst ?: synchronized(this) { inst ?: InstalledApps(ctx).also { inst = it } }

        fun toBitmap(d: Drawable, size: Int): Bitmap {
            if (d is BitmapDrawable && d.bitmap != null && d.bitmap.width == size) return d.bitmap
            val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            d.setBounds(0, 0, size, size)
            d.draw(c)
            return b
        }
    }
}
