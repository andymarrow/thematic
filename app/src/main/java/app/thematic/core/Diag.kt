package app.thematic.core

import android.os.SystemClock
import java.util.Locale

/**
 * A tiny in-memory flight recorder for the overlay: what the scanner saw, which app was in front,
 * when characters hid or hopped. Lets a tester copy one report instead of describing a glitch.
 * Nothing leaves the phone unless the user copies it.
 */
object Diag {
    private const val MAX = 180
    private val lines = ArrayDeque<String>()
    private val counts = LinkedHashMap<String, Int>()
    private val t0 = SystemClock.elapsedRealtime()

    /** Live state of the overlay (set by the host while it runs). */
    @Volatile var state: () -> String = { "overlay not running" }

    @Synchronized fun log(msg: String) {
        val t = (SystemClock.elapsedRealtime() - t0) / 1000f
        lines.addLast(String.format(Locale.US, "%7.1f  %s", t, msg))
        while (lines.size > MAX) lines.removeFirst()
    }

    @Synchronized fun count(key: String) { counts[key] = (counts[key] ?: 0) + 1 }

    @Synchronized fun report(header: String): String = buildString {
        appendLine(header)
        appendLine()
        appendLine("state: ${try { state() } catch (t: Throwable) { "?" }}")
        appendLine()
        appendLine("counts: " + counts.entries.joinToString(", ") { "${it.key}=${it.value}" })
        appendLine()
        lines.forEach { appendLine(it) }
    }
}
