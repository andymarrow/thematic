package app.thematic.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.WindowManager
import app.thematic.MainActivity
import app.thematic.R
import app.thematic.core.Store

/**
 * Fallback host for when Accessibility isn't allowed: a regular "display over
 * other apps" overlay. Characters still live on screen, react to the phone and
 * can be poked, but positions come from the device profile instead of live
 * scanning, and they draw just under the status bar icons.
 */
class OverlayService : Service() {
    private var stage: Stage? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        startForegroundNotice()
        if (ThematicAccessibilityService.instance != null || !Settings.canDrawOverlays(this)) { stopSelf(); return }
        // a proper window context so window metrics and overlays behave on Android 11+
        val wctx = if (Build.VERSION.SDK_INT >= 30) {
            val dm = getSystemService(android.hardware.display.DisplayManager::class.java)
            createWindowContext(dm.getDisplay(android.view.Display.DEFAULT_DISPLAY), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        } else this
        val s = Stage(wctx, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        stage = s
        s.start()
        Store.overlayMode.value = "overlay"
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { stopSelf(); return START_NOT_STICKY }
        return START_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        stage?.onConfigurationChanged()
    }

    override fun onDestroy() {
        stage?.stop(); stage = null
        if (Store.overlayMode.value == "overlay") Store.overlayMode.value = null
        super.onDestroy()
    }

    private fun startForegroundNotice() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Characters on screen", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            })
        }
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notif)
            .setContentTitle("Your squad is out and about")
            .setContentText("Tap to open Thematic")
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Send them home", stop).build())
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(7, n)
    }

    companion object {
        private const val CHANNEL = "stage"
        const val ACTION_STOP = "app.thematic.STOP"

        fun start(ctx: Context) {
            if (ThematicAccessibilityService.instance != null) return
            if (!Settings.canDrawOverlays(ctx)) return
            val i = Intent(ctx, OverlayService::class.java)
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
        }

        fun stop(ctx: Context) { ctx.stopService(Intent(ctx, OverlayService::class.java)) }
    }
}
