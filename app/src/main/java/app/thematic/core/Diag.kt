package app.thematic.core

import android.os.SystemClock
import java.util.Locale

/**
 * A tiny in-memory flight recorder for the overlay: what the scanner saw, which app was in front,
 * when characters hid or hopped. Lets a tester copy one report instead of describing a glitch.
 * Nothing leaves the phone unless the user copies it.
 */
/** Tests flip this so a caught bug still fails them. */
object BuildFlags { @Volatile var strict = false }

object Diag {
    private const val MAX = 180
    private val lines = ArrayDeque<String>()
    private val counts = LinkedHashMap<String, Int>()
    private val t0 = SystemClock.elapsedRealtime()

    /** Live state of the overlay (set by the host while it runs). */
    @Volatile var state: () -> String = { "overlay not running" }

    /** Whether the overlay's see-through layer is on the screen ("on", "off", or "none" with no overlay running). */
    @Volatile var layer = "none"

    @Synchronized fun log(msg: String) {
        val t = (SystemClock.elapsedRealtime() - t0) / 1000f
        lines.addLast(String.format(Locale.US, "%7.1f  %s", t, msg))
        while (lines.size > MAX) lines.removeFirst()
    }

    @Synchronized fun count(key: String) { counts[key] = (counts[key] ?: 0) + 1 }

    // The few lines worth having after the app was closed (a hold-up, a screen that stopped
    // changing, a repair): kept in a small file, so a report copied later still has them.
    @Volatile private var kept: java.io.File? = null
    @Volatile private var tag = ""
    private val writer by lazy {
        java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "floofs-report").apply { isDaemon = true } }
    }
    private const val KEEP_BYTES = 40_000L

    /** Where [keep] writes, and what to mark each line with (the app's version). */
    fun attach(dir: java.io.File, version: String) { kept = java.io.File(dir, "report.txt"); tag = version }

    /** [log], and still there the next time the app is opened. */
    fun keep(msg: String) {
        log(msg)
        val f = kept ?: return
        val line = java.text.SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(java.util.Date()) + " " + tag + "  " + msg + "\n"
        writer.execute { append(f, line) }
    }

    internal fun append(f: java.io.File, line: String) {
        try {
            // an old half is dropped once the file is full: the newest lines are the ones that matter
            if (f.length() > KEEP_BYTES) {
                val all = f.readText()
                val cut = all.indexOf('\n', all.length / 2)
                f.writeText(if (cut < 0) "" else all.substring(cut + 1))
            }
            f.appendText(line)
        } catch (_: Exception) {}
    }

    /** Waits for lines still on their way to the file (tests). */
    internal fun flush() { try { writer.submit { }.get() } catch (_: Exception) {} }

    /** How many times [guard] caught something (tests check it stays at 0). */
    @Volatile var caught = 0
        private set

    /**
     * Runs one piece of the overlay. A bug in it gets written down instead of crashing the app:
     * the overlay shares a process with the Accessibility service, and a crash there makes
     * Android flag the service or switch it off.
     */
    inline fun guard(tag: String, block: () -> Unit) {
        try { block() } catch (e: Exception) { caught(tag, e) } catch (e: StackOverflowError) { caught(tag, e) }
    }

    fun caught(tag: String, e: Throwable) {
        caught++
        count("caught:$tag")
        val n = synchronized(this) { counts["caught:$tag"] ?: 0 }
        if (n <= 3) log("caught in $tag: ${e.javaClass.simpleName}: ${e.message} @ ${e.stackTrace.firstOrNull()}")
        if (BuildFlags.strict) throw e
    }

    @Synchronized fun report(header: String): String = buildString {
        appendLine(header)
        appendLine()
        appendLine("state: ${try { state() } catch (t: Throwable) { "?" }}")
        appendLine()
        appendLine("counts: " + counts.entries.joinToString(", ") { "${it.key}=${it.value}" })
        appendLine()
        lines.forEach { appendLine(it) }
        val before = try { kept?.takeIf { it.exists() }?.readText() } catch (_: Exception) { null }
        if (!before.isNullOrBlank()) {
            appendLine()
            appendLine("kept:")
            append(before.takeLast(12_000))
        }
    }
}
