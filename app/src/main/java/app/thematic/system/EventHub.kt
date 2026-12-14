package app.thematic.system

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import app.thematic.engine.Engine
import app.thematic.engine.PhoneEvent
import java.util.Calendar
import kotlin.math.sqrt

/**
 * Listens to the phone: battery, power, network, screen, music, headphones,
 * motion (tilt + shake), the hour chime and night time. Everything becomes a
 * [PhoneEvent] or a gravity update for the engine.
 */
class EventHub(
    private val ctx: Context,
    private val onEvent: (PhoneEvent) -> Unit,
    private val onGravity: (Float, Float) -> Unit,
    private val onScreen: (Boolean) -> Unit,
) : SensorEventListener {

    private val main = Handler(Looper.getMainLooper())
    private val sensors = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val audio = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager

    var motionEnabled = true
        set(v) { field = v; if (screenOn) updateSensors() }
    /** Someone is out on the screen to feel tilts and shakes (no sensor while everyone is tucked away). */
    var motionWanted = true
        set(v) { if (field != v) { field = v; updateSensors() } }
    var shakeEnabled = true
    var tiltEnabled = true
    var nightEnabled = true

    private var started = false
    private var screenOn = true
    private var lastLevel = -1
    private var lastCharging: Boolean? = null
    private var lastMusic = false
    private var lastPhones = false
    private var lastHour = -1
    private var lastNight: Boolean? = null
    private var connected: Boolean? = null
    private var sensorOn = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_BATTERY_CHANGED -> battery(i)
                Intent.ACTION_POWER_CONNECTED -> onEvent(PhoneEvent.PowerConnected)
                Intent.ACTION_POWER_DISCONNECTED -> onEvent(PhoneEvent.PowerDisconnected)
                Intent.ACTION_SCREEN_ON -> { screenOn = true; onScreen(true); onEvent(PhoneEvent.ScreenOn); updateSensors() }
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; onScreen(false); onEvent(PhoneEvent.ScreenOff); updateSensors() }
                Intent.ACTION_USER_PRESENT -> onEvent(PhoneEvent.Unlocked)
                Intent.ACTION_AIRPLANE_MODE_CHANGED -> onEvent(PhoneEvent.Airplane(i.getBooleanExtra("state", false)))
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> onEvent(PhoneEvent.PowerSave(pm.isPowerSaveMode))
                Intent.ACTION_HEADSET_PLUG, AudioManager.ACTION_AUDIO_BECOMING_NOISY -> main.postDelayed({ checkAudio() }, 600)
                Intent.ACTION_TIME_TICK, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> clock()
            }
        }
    }

    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { main.post { netCheck() } }
        override fun onLost(network: Network) { main.postDelayed({ netCheck() }, 800) }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { main.post { netCheck() } }
    }

    private val poll = object : Runnable {
        override fun run() {
            if (!started) return
            if (screenOn) checkAudio()
            main.postDelayed(this, 2500)
        }
    }

    fun start() {
        if (started) return
        started = true
        screenOn = pm.isInteractive
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(receiver, f, Context.RECEIVER_EXPORTED)
        else ctx.registerReceiver(receiver, f)
        try { cm.registerDefaultNetworkCallback(net) } catch (_: Throwable) {}
        netCheck()
        val airplane = Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        if (airplane) onEvent(PhoneEvent.Airplane(true))
        if (pm.isPowerSaveMode) onEvent(PhoneEvent.PowerSave(true))
        clock()
        checkAudio()
        main.postDelayed(poll, 2500)
        updateSensors()
    }

    fun stop() {
        if (!started) return
        started = false
        try { ctx.unregisterReceiver(receiver) } catch (_: Throwable) {}
        try { cm.unregisterNetworkCallback(net) } catch (_: Throwable) {}
        main.removeCallbacksAndMessages(null)
        if (sensorOn) { sensors.unregisterListener(this); sensorOn = false }
    }

    private fun battery(i: Intent) {
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        val pct = if (level >= 0 && scale > 0) level * 100 / scale else 50
        if (pct != lastLevel || charging != lastCharging) {
            lastLevel = pct; lastCharging = charging
            onEvent(PhoneEvent.Battery(pct, charging))
        }
    }

    private fun netCheck() {
        val caps = try { cm.getNetworkCapabilities(cm.activeNetwork) } catch (_: Throwable) { null }
        val ok = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        if (ok != connected) {
            connected = ok
            onEvent(PhoneEvent.Network(ok, wifi))
        }
    }

    private fun checkAudio() {
        val m = try { audio.isMusicActive } catch (_: Throwable) { false }
        if (m != lastMusic) { lastMusic = m; onEvent(PhoneEvent.Music(m)) }
        val phones = try {
            audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    (Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
            }
        } catch (_: Throwable) { false }
        if (phones != lastPhones) { lastPhones = phones; onEvent(PhoneEvent.Headphones(phones)) }
    }

    private fun clock() {
        val cal = Calendar.getInstance()
        val h = cal.get(Calendar.HOUR_OF_DAY)
        if (lastHour >= 0 && h != lastHour) onEvent(PhoneEvent.Hour(h))
        lastHour = h
        val night = nightEnabled && Engine.isNight(h)
        if (night != lastNight) { lastNight = night; onEvent(PhoneEvent.Night(night)) }
    }

    fun refreshNight() { lastNight = null; clock() }

    // ---------------------------------------------------------------- motion

    private fun updateSensors() {
        val want = started && screenOn && motionEnabled && motionWanted
        if (want && !sensorOn) {
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                // 25 readings a second is plenty for tilt and shakes (GAME rate is ~50, twice the wake-ups)
                sensors.registerListener(this, it, 40_000, main)
                sensorOn = true
            }
        } else if (!want && sensorOn) {
            sensors.unregisterListener(this); sensorOn = false
        }
    }

    private var shakeHits = 0
    private var shakeWindow = 0L
    private var lastShake = 0L
    private var rotation = 0

    /** Display rotation so gravity stays right in landscape too. */
    fun setRotation(r: Int) { rotation = r }

    override fun onSensorChanged(e: SensorEvent) {
        val ax = e.values[0]; val ay = e.values[1]; val az = e.values[2]
        // screen space: x right, y down. Device x right, y up.
        val (sx, sy) = when (rotation) {
            1 -> -ay to -ax
            2 -> ax to ay
            3 -> ay to ax
            else -> -ax to ay
        }
        // Gravity reading in screen space: when held upright, ay≈+9.8 → pets hang "down" (sy>0)
        // lying flat on a table: no clear "down", so keep them hanging normally
        if (sqrt(sx * sx + sy * sy) < 3.2f || !tiltEnabled) onGravity(0f, 1f) else onGravity(sx, sy)
        val g = sqrt(ax * ax + ay * ay + az * az) / SensorManager.GRAVITY_EARTH
        val now = System.currentTimeMillis()
        if (g > 2.3f) {
            if (now - shakeWindow > 700) { shakeWindow = now; shakeHits = 0 }
            shakeHits++
            if (shakeHits >= 3 && now - lastShake > 1500 && shakeEnabled) {
                lastShake = now; shakeHits = 0
                onEvent(PhoneEvent.Shake)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
