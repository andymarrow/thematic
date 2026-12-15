package android.provider

import android.content.Context

/** Phone settings pages: there are none on a Mac, and the overlay is always allowed. */
object Settings {
    const val ACTION_ACCESSIBILITY_SETTINGS = "android.settings.ACCESSIBILITY_SETTINGS"
    const val ACTION_MANAGE_OVERLAY_PERMISSION = "android.settings.action.MANAGE_OVERLAY_PERMISSION"
    const val ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS = "android.settings.REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"
    const val ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS = "android.settings.IGNORE_BATTERY_OPTIMIZATION_SETTINGS"
    const val ACTION_APP_NOTIFICATION_SETTINGS = "android.settings.APP_NOTIFICATION_SETTINGS"
    const val ACTION_APPLICATION_DETAILS_SETTINGS = "android.settings.APPLICATION_DETAILS_SETTINGS"
    const val EXTRA_APP_PACKAGE = "android.provider.extra.APP_PACKAGE"

    @JvmStatic fun canDrawOverlays(@Suppress("UNUSED_PARAMETER") ctx: Context?): Boolean = true

    object Secure {
        const val ENABLED_ACCESSIBILITY_SERVICES = "enabled_accessibility_services"
        @JvmStatic fun getString(@Suppress("UNUSED_PARAMETER") cr: Any?, @Suppress("UNUSED_PARAMETER") name: String): String? = null
    }
}

object MediaStore {
    object Images {
        object Media {
            const val DISPLAY_NAME = "_display_name"
            const val MIME_TYPE = "mime_type"
            const val RELATIVE_PATH = "relative_path"
            const val IS_PENDING = "is_pending"
        }
    }
    object MediaColumns {
        const val DISPLAY_NAME = "_display_name"
        const val MIME_TYPE = "mime_type"
        const val RELATIVE_PATH = "relative_path"
    }
}
