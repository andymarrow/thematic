package app.thematic.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.thematic.core.Store

/** Brings the fallback overlay back after a reboot (Accessibility restarts by itself). */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Store.init(ctx)
        val s = Store.settings.value
        if (s.live && s.squad.isNotEmpty() && !ThematicAccessibilityService.isEnabled(ctx)) {
            try { OverlayService.start(ctx) } catch (_: Throwable) {}
        }
    }
}
