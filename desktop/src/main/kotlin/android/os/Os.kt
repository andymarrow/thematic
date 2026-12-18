package android.os

import java.io.File
import javax.swing.SwingUtilities

/** A Mac, a Windows PC or a Linux PC, described the way the phone code asks about a device. */
object Build {
    private val win = app.thematic.desktop.isWindows
    private val linux = app.thematic.desktop.isLinux
    @JvmField val MANUFACTURER = if (win || linux) "PC" else "Apple"
    @JvmField val BRAND = if (win) "Windows" else if (linux) "Linux" else "Apple"
    @JvmField val MODEL = if (win) "Windows PC" else if (linux) "Linux PC" else "Mac"
    @JvmField val DEVICE = if (win) "windows" else if (linux) "linux" else "mac"
    @JvmField val PRODUCT = DEVICE
    @JvmField val HARDWARE = System.getProperty("os.arch").orEmpty()
    @JvmField val FINGERPRINT = (if (win) "microsoft/windows/" else if (linux) "linux/${distro()}/" else "apple/mac/") + System.getProperty("os.version")
    @JvmField val DISPLAY = if (win) "Windows " + System.getProperty("os.version") else if (linux) distro() else "macOS " + System.getProperty("os.version")

    /** "Ubuntu 24.04.1 LTS", "Linux Mint 22", "Fedora Linux 43 (Workstation Edition)": what /etc/os-release calls it. */
    private fun distro(): String = runCatching {
        File("/etc/os-release").readLines().firstOrNull { it.startsWith("PRETTY_NAME=") }
            ?.substringAfter('=')?.trim()?.trim('"')?.takeIf { it.isNotBlank() }
    }.getOrNull() ?: ("Linux " + System.getProperty("os.version"))

    object VERSION {
        @JvmField val SDK_INT = 36
        @JvmField val RELEASE = System.getProperty("os.version").orEmpty()
        @JvmField val INCREMENTAL = ""
    }

    object VERSION_CODES {
        const val O = 26; const val P = 28; const val Q = 29; const val R = 30; const val S = 31; const val S_V2 = 32
        const val TIRAMISU = 33; const val UPSIDE_DOWN_CAKE = 34; const val VANILLA_ICE_CREAM = 35; const val BAKLAVA = 36
    }
}

object SystemClock {
    private val start = System.nanoTime()
    @JvmStatic fun uptimeMillis(): Long = (System.nanoTime() - start) / 1_000_000L
    @JvmStatic fun elapsedRealtime(): Long = uptimeMillis()
    @JvmStatic fun elapsedRealtimeNanos(): Long = System.nanoTime() - start
}

/** The Mac's main thread is the AWT event thread, which Compose for Desktop also uses. */
class Looper private constructor() {
    companion object {
        private val main = Looper()
        @JvmStatic fun getMainLooper(): Looper = main
        @JvmStatic fun myLooper(): Looper? = if (SwingUtilities.isEventDispatchThread()) main else null
    }
}

open class Handler(@Suppress("UNUSED_PARAMETER") looper: Looper = Looper.getMainLooper()) {
    private val timer = java.util.Timer("handler", true)
    private val pending = java.util.concurrent.ConcurrentHashMap<Runnable, java.util.TimerTask>()

    fun post(r: Runnable): Boolean { SwingUtilities.invokeLater(r); return true }
    fun postDelayed(r: Runnable, delayMs: Long): Boolean {
        val task = object : java.util.TimerTask() { override fun run() { pending.remove(r); SwingUtilities.invokeLater(r) } }
        pending[r]?.cancel()
        pending[r] = task
        timer.schedule(task, delayMs.coerceAtLeast(0L))
        return true
    }
    fun removeCallbacks(r: Runnable) { pending.remove(r)?.cancel() }
    fun removeCallbacksAndMessages(@Suppress("UNUSED_PARAMETER") token: Any?) { pending.values.forEach { it.cancel() }; pending.clear() }
}

object PowerManager {
    fun isIgnoringBatteryOptimizations(@Suppress("UNUSED_PARAMETER") pkg: String): Boolean = true
    val isPowerSaveMode: Boolean get() = false
    val isInteractive: Boolean get() = true
}

object Environment {
    const val DIRECTORY_PICTURES = "Pictures"
    const val DIRECTORY_DOWNLOADS = "Downloads"
    @JvmStatic fun getExternalStoragePublicDirectory(type: String): File = File(System.getProperty("user.home"), type)
}

class Bundle {
    private val m = HashMap<String, Any?>()
    fun putString(k: String, v: String?) { m[k] = v }
    fun getString(k: String): String? = m[k] as? String
}
