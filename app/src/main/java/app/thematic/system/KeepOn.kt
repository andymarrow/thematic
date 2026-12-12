package app.thematic.system

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import app.thematic.core.DeviceProfile
import app.thematic.core.Diag
import app.thematic.core.Store

/**
 * Keeps Accessibility switched on.
 *
 * Android switches an app's Accessibility service off whenever that app is force-stopped. Stock
 * Android doesn't force-stop an app you swipe out of Recents, but ColorOS, MIUI/HyperOS, Funtouch,
 * EMUI and friends do. So on those phones, closing Thematic from Recents used to cost you the switch.
 *
 *  - Keep the app out of Recents on those phones, so there's no card to swipe away.
 *  - Notice when it got switched off anyway, and take you straight back to the right switch.
 *  - With WRITE_SECURE_SETTINGS granted once over adb, put the switch back by ourselves.
 */
object KeepOn {

    fun component(ctx: Context) = ComponentName(ctx, ThematicAccessibilityService::class.java)

    /** It was on before and now it isn't: something switched it off. */
    fun switchedOff(ctx: Context): Boolean =
        Store.settings.value.a11yWanted && !ThematicAccessibilityService.isEnabled(ctx)

    /** Hiding from Recents is on, either picked or automatic (phones that kill on swipe, once Accessibility is on). */
    fun hidesFromRecents(ctx: Context): Boolean =
        Store.settings.value.hideFromRecents
            ?: (DeviceProfile.get(ctx).killsOnSwipe && (Store.settings.value.a11yWanted || ThematicAccessibilityService.isEnabled(ctx)))

    fun applyRecents(ctx: Context) {
        val want = hidesFromRecents(ctx)
        try {
            ctx.getSystemService(ActivityManager::class.java)?.appTasks?.forEach { it.setExcludeFromRecents(want) }
        } catch (e: Exception) { Diag.caught("recents", e) }
    }

    fun applyRecents(a: Activity) = applyRecents(a as Context)

    /** The Accessibility list, with Thematic's row highlighted where the phone supports it. */
    fun settingsIntent(ctx: Context): Intent {
        val key = component(ctx).flattenToString()
        return Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            .putExtra(":settings:fragment_args_key", key)
            .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun appInfoIntent(ctx: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Granted only by `adb shell pm grant app.thematic android.permission.WRITE_SECURE_SETTINGS`. */
    fun canRestore(ctx: Context): Boolean =
        ctx.checkSelfPermission(android.Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    const val ADB_GRANT = "adb shell pm grant app.thematic android.permission.WRITE_SECURE_SETTINGS"

    /** Puts our service back in the enabled list if it fell out. Returns true if it did. */
    fun restore(ctx: Context): Boolean {
        if (!Store.settings.value.a11yWanted || ThematicAccessibilityService.isEnabled(ctx) || !canRestore(ctx)) return false
        return try {
            val cr = ctx.contentResolver
            val me = component(ctx).flattenToString()
            val now = Settings.Secure.getString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            val list = now.split(':').filter { it.isNotBlank() && !it.equals(me, true) } + me
            Settings.Secure.putString(cr, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, list.joinToString(":"))
            Settings.Secure.putInt(cr, Settings.Secure.ACCESSIBILITY_ENABLED, 1)
            Diag.log("accessibility was off: switched it back on")
            true
        } catch (e: Exception) { Diag.caught("restore", e); false }
    }

    /** "Don't show me this": they turned it off on purpose. */
    fun forget() = Store.update { it.copy(a11yWanted = false) }
}
