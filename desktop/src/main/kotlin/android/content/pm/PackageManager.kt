package android.content.pm

import android.content.Intent
import android.graphics.drawable.Drawable

/** No phone apps on a Mac: every lookup finds nothing, and asking is always allowed. */
class PackageManager private constructor() {
    class NameNotFoundException(msg: String = "") : Exception(msg)

    fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo> = emptyList()
    fun queryIntentActivities(intent: Intent, flags: ResolveInfoFlags): List<ResolveInfo> = emptyList()
    fun resolveActivity(intent: Intent, flags: Int): ResolveInfo? = null
    fun getLaunchIntentForPackage(pkg: String): Intent? = null
    fun getApplicationInfo(pkg: String, flags: Int): ApplicationInfo = throw NameNotFoundException(pkg)
    fun getApplicationLabel(info: ApplicationInfo): CharSequence = info.packageName
    fun getApplicationIcon(pkg: String): Drawable = throw NameNotFoundException(pkg)
    fun getApplicationIcon(info: ApplicationInfo): Drawable = throw NameNotFoundException(info.packageName)
    fun getPackageInfo(pkg: String, flags: Int): PackageInfo = PackageInfo()
    fun getInstalledApplications(flags: Int): List<ApplicationInfo> = emptyList()
    fun hasSystemFeature(name: String): Boolean = false
    fun getActivityInfo(component: android.content.ComponentName, flags: Int): ActivityInfo = throw NameNotFoundException(component.className)

    class ResolveInfoFlags private constructor(val value: Long) {
        companion object { fun of(v: Long) = ResolveInfoFlags(v) }
    }

    companion object {
        val instance = PackageManager()
        const val PERMISSION_GRANTED = 0
        const val PERMISSION_DENIED = -1
        const val MATCH_DEFAULT_ONLY = 0x10000
        const val MATCH_ALL = 0x20000
        const val GET_META_DATA = 0x80
    }
}

open class ApplicationInfo {
    var packageName: String = ""
    var flags: Int = 0
    var category: Int = -1
    var enabled: Boolean = true
    companion object {
        const val FLAG_SYSTEM = 1
        const val FLAG_UPDATED_SYSTEM_APP = 0x80
    }
}

class ActivityInfo {
    var packageName: String = ""
    var name: String = ""
    var applicationInfo: ApplicationInfo = ApplicationInfo()
}

class ResolveInfo {
    var activityInfo: ActivityInfo? = ActivityInfo()
    fun loadLabel(pm: PackageManager): CharSequence = activityInfo?.packageName.orEmpty()
}

class PackageInfo {
    var versionName: String? = System.getProperty("floofs.version") ?: "1.0"
    var packageName: String = "app.thematic"
}
