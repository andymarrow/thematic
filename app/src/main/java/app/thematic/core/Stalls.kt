package app.thematic.core

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Writes down in the debug report whenever the app's drawing thread is held up for half a second or
 * more while the app is open (the moments a screen can't scroll or freezes on an old frame). A note
 * is posted to that thread four times a second from a quiet side thread; one that arrives late means
 * the thread was busy. Costs nothing worth measuring.
 */
object Stalls {
    private var thread: Thread? = null
    private val main = Handler(Looper.getMainLooper())
    private var lastEnd = 0L
    /** Hold-ups seen since the app was opened. */
    @Volatile var count = 0
        private set
    @Volatile var worstMs = 0L
        private set

    fun start() {
        // tests run on a made-up clock: every note would look late
        if (thread != null || android.os.Build.FINGERPRINT == "robolectric") return
        thread = Thread({
            try {
                while (!Thread.currentThread().isInterrupted) {
                    val sent = SystemClock.uptimeMillis()
                    main.post { landed(sent) }
                    Thread.sleep(250)
                }
            } catch (_: InterruptedException) {}
        }, "floofs-stalls").apply { isDaemon = true; start() }
    }

    fun stop() {
        thread?.interrupt(); thread = null
    }

    private fun landed(sent: Long) {
        val now = SystemClock.uptimeMillis()
        val late = now - sent
        // one entry per hold-up: the notes that queued behind it arrive late too
        if (late < 500 || sent < lastEnd) return
        lastEnd = now
        count++
        if (late > worstMs) worstMs = late
        Diag.count("stall")
        Diag.log("app held up ${late} ms")
    }
}
