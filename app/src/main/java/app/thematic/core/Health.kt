package app.thematic.core

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.FrameMetrics
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.compose.runtime.mutableIntStateOf
import java.lang.ref.WeakReference

/**
 * Tells when a stretch of trouble is bad enough to act on: the app was held up for a fifth of the
 * last half minute. One slow moment (opening a heavy screen) never counts.
 */
class StallWindow(private val spanMs: Long = 30_000, private val limitMs: Long = 6_000) {
    private val at = ArrayDeque<Long>()
    private val ms = ArrayDeque<Long>()
    fun add(now: Long, heldMs: Long): Boolean {
        at.addLast(now); ms.addLast(heldMs)
        while (at.isNotEmpty() && now - at.first() > spanMs) { at.removeFirst(); ms.removeFirst() }
        return ms.sum() >= limitMs
    }
    fun clear() { at.clear(); ms.clear() }
}

/**
 * Tells when the screen has stopped showing what the app draws. A dot in the corner changes shade
 * every few seconds, and a moment later its colour is read back from the screen. Once that has been
 * seen to work on this phone, three reads in a row that didn't change mean the picture is stuck.
 */
class StaleWatch(private val need: Int = 3) {
    private var last = -1
    private var works = false
    private var stale = 0
    /** [level] is what the dot looks like on screen now; true when the screen is stuck. */
    fun seen(level: Int): Boolean {
        val before = last
        last = level
        if (before < 0) return false
        if (kotlin.math.abs(level - before) >= 3) { works = true; stale = 0; return false }
        if (!works) return false
        stale++
        return stale >= need
    }
    fun clear() { last = -1; stale = 0 }
}

/**
 * Tells when drawing has turned slow and stays slow: frames are counted five seconds at a time, and
 * a stretch is bad when half of them took far too long. [add] answers 1 at the first bad stretch
 * (worth a look at what the app is busy with) and 2 after four in a row (worth a repair).
 */
class SlowWatch(private val spanNs: Long = 5_000_000_000L, private val need: Int = 4) {
    private var start = Long.MIN_VALUE
    private var frames = 0
    private var slow = 0
    private var bad = 0
    fun add(nowNs: Long, tookNs: Long): Int {
        if (start == Long.MIN_VALUE) start = nowNs
        frames++
        if (tookNs > 50_000_000L) slow++
        if (nowNs - start < spanNs) return 0
        val isBad = frames >= 8 && slow * 2 >= frames
        start = nowNs; frames = 0; slow = 0
        if (!isBad) { bad = 0; return 0 }
        bad++
        return when (bad) { 1 -> 1; need -> { bad = 0; 2 }; else -> 0 }
    }
    fun clear() { start = Long.MIN_VALUE; frames = 0; slow = 0; bad = 0 }
}

/**
 * Looks after the app while it's open. It notices two things going wrong, the app being held up and
 * the screen no longer showing new frames, writes down what it saw (kept for the next report), and
 * repairs the screen the way leaving the app and coming back does.
 */
object Health {
    private const val STUCK = "screen stopped changing"

    /** The corner dot's shade, 0..2 ([dotShift] levels apart). */
    val shade = mutableIntStateOf(0)
    const val dotShift = 6

    private val main = Handler(Looper.getMainLooper())
    private var thread: HandlerThread? = null
    private var side: Handler? = null
    private var act = WeakReference<Activity>(null)

    // hold-ups
    @Volatile private var waiting = 0L          // when the oldest note still on its way was sent
    @Volatile private var where: String? = null // what the app was doing while it was held up
    private var lastEnd = 0L
    private val stalls = StallWindow()

    // the screen
    private val stale = StaleWatch()
    private var beats = 0

    // slow stretches
    private val slowly = SlowWatch()
    @Volatile private var sampling = 0
    private val busy = HashMap<String, Int>()

    // repairs
    private var lastFix = 0L
    private var fixes = 0
    /** Repairs made since the app was opened. */
    @Volatile var repaired = 0
        private set

    // frames, for the report
    private var frames = 0; private var slow = 0; private var dropped = 0
    private var uiNs = 0L; private var drawNs = 0L; private var worstNs = 0L
    private var metrics: Window.OnFrameMetricsAvailableListener? = null
    private var minutes = 0

    fun start(a: Activity) {
        act = WeakReference(a)
        // never leave the window hidden, whatever a repair was in the middle of
        a.window.peekDecorView()?.let { if (it.visibility != View.VISIBLE) it.visibility = View.VISIBLE }
        // tests run on a made-up clock: every note would look late
        if (thread != null || Build.FINGERPRINT == "robolectric") return
        val t = HandlerThread("floofs-health").apply { isDaemon = true; start() }
        thread = t
        val h = Handler(t.looper)
        side = h
        waiting = 0L; where = null; stalls.clear(); stale.clear(); slowly.clear(); sampling = 0; beats = 0
        h.post(ping)
        h.postDelayed(vitals, 60_000)
        main.postDelayed(beat, 4_000)
        try {
            val l = Window.OnFrameMetricsAvailableListener { _, m, drops -> frame(m, drops) }
            a.window.addOnFrameMetricsAvailableListener(l, h)
            metrics = l
        } catch (_: Exception) {}
    }

    private var stops = 0

    fun stop(a: Activity) {
        stops++
        metrics?.let { try { a.window.removeOnFrameMetricsAvailableListener(it) } catch (_: Exception) {} }
        metrics = null
        main.removeCallbacks(beat)
        thread?.quitSafely(); thread = null; side = null
    }

    // ---- hold-ups ----

    private val ping = object : Runnable {
        override fun run() {
            val h = side ?: return
            val now = SystemClock.uptimeMillis()
            val w = waiting
            if (w == 0L) { waiting = now; main.post { landed(now) } }
            // still not through after a good half second: look at what the app is busy with, once
            else if (now - w >= 600 && where == null) where = busyWith()
            // drawing has turned slow: note what the app is doing, a couple of dozen times, and keep the tally
            if (sampling > 0) {
                val at = busyAt()
                busy[at] = (busy[at] ?: 0) + 1
                if (--sampling == 0) {
                    Diag.keep("slow frames, busy in: " + busy.entries.sortedByDescending { it.value }.take(4).joinToString(" | ") { "${it.key} x${it.value}" } + " · ${vitalsLine()}")
                    busy.clear()
                }
            }
            h.postDelayed(this, 250)
        }
    }

    // the top of what it's doing, and further down the first places that are this app's own
    private fun busyWith(): String = try {
        val st = Looper.getMainLooper().thread.stackTrace
        val ours = st.drop(8).filter { it.className.startsWith("app.thematic") }.take(8)
        (st.take(8) + ours).joinToString(" < ") {
            it.className.substringAfterLast('.') + "." + it.methodName + ":" + it.lineNumber
        }
    } catch (_: Exception) { "?" }

    // one line: where it is right now, and the nearest place that is this app's own
    private fun busyAt(): String = try {
        val st = Looper.getMainLooper().thread.stackTrace
        fun name(e: StackTraceElement) = e.className.substringAfterLast('.') + "." + e.methodName + ":" + e.lineNumber
        val top = st.firstOrNull()?.let(::name) ?: "?"
        val ours = st.firstOrNull { it.className.startsWith("app.thematic") }?.let(::name)
        if (ours == null || ours == top) top else "$top < $ours"
    } catch (_: Exception) { "?" }

    private fun landed(sent: Long) {
        val now = SystemClock.uptimeMillis()
        val late = now - sent
        val at = where
        waiting = 0L; where = null
        if (late < 500 || sent < lastEnd) return
        lastEnd = now
        Diag.count("stall")
        Diag.keep("app held up $late ms" + if (at != null) " in $at" else "")
        if (stalls.add(now, late)) { stalls.clear(); trouble("held up again and again") }
    }

    // ---- the screen ----

    private val beat = object : Runnable {
        override fun run() {
            val a = act.get() ?: return
            main.postDelayed(this, 4_000)
            if (!a.hasWindowFocus()) { stale.clear(); return }
            shade.intValue = (shade.intValue + 1) % 3
            val asked = SystemClock.uptimeMillis()
            // two frames for the new shade to be drawn, a moment for it to reach the screen, then look
            val ch = Choreographer.getInstance()
            ch.postFrameCallback { ch.postFrameCallback { main.postDelayed({ look(a, asked) }, 150) } }
        }
    }

    private fun look(a: Activity, asked: Long) {
        val h = side ?: return
        // looked too late to tell (the app was busy): no verdict this time
        if (SystemClock.uptimeMillis() - asked > 1_500 || !a.hasWindowFocus()) return
        val v = a.window.peekDecorView() ?: return
        if (!v.isAttachedToWindow || v.width < 8 || v.visibility != View.VISIBLE) return
        try {
            val bmp = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
            PixelCopy.request(a.window, Rect(0, 0, 2, 2), bmp, { r ->
                if (r == PixelCopy.SUCCESS) {
                    beats++
                    if (stale.seen(bmp.getPixel(0, 0) and 0xff)) { stale.clear(); trouble(STUCK) }
                }
                bmp.recycle()
            }, h)
        } catch (_: Exception) {}
    }

    // ---- repairs ----

    private fun trouble(why: String) {
        main.post {
            val a = act.get() ?: return@post
            val now = SystemClock.uptimeMillis()
            // Slow is written down, never "repaired": rebuilding a slow screen only made it blink, and
            // reopening the page looked like a crash. Only a picture that has really stopped changing is
            // rebuilt, once in a while at most.
            if (why != STUCK) { Diag.keep("slow: $why · ${vitalsLine()}"); return@post }
            if (now - lastFix < 10 * 60_000) { Diag.keep("not repaired ($why): rebuilt not long ago"); return@post }
            fixes++; repaired++; lastFix = now
            Diag.count("repair")
            Diag.keep("repair: screen rebuilt ($why) · ${vitalsLine()}")
            rebuild(a)
        }
    }

    /** What leaving the app and coming back does to its screen: let go of it and of what the phone cached to draw it, then start a fresh one. */
    internal fun rebuild(a: Activity) {
        try {
            val g = Class.forName("android.view.WindowManagerGlobal")
            val inst = g.getMethod("getInstance").invoke(null)
            g.getMethod("trimMemory", Int::class.javaPrimitiveType).invoke(inst, android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        } catch (_: Throwable) {}
        val d = a.window.peekDecorView() ?: return
        d.visibility = View.INVISIBLE
        // the characters on the phone hear "left" and "back" too, as they would for real
        val front = Store.appInFront.value
        if (front) Store.appInFront.value = false
        val then = stops
        main.postDelayed({
            // unless the app really was left in the meantime
            if (front && stops == then) Store.appInFront.value = true
            d.visibility = View.VISIBLE; d.requestLayout(); d.invalidate()
        }, 180)
    }

    // ---- what the report says ----

    private fun frame(m: FrameMetrics, drops: Int) {
        val total = m.getMetric(FrameMetrics.TOTAL_DURATION)
        when (slowly.add(SystemClock.elapsedRealtimeNanos(), total)) {
            1 -> if (sampling == 0) sampling = 24
            2 -> trouble("drawing stayed slow")
        }
        frames++; dropped += drops
        if (total > 50_000_000L) slow++
        if (total > worstNs) worstNs = total
        uiNs += m.getMetric(FrameMetrics.INPUT_HANDLING_DURATION) + m.getMetric(FrameMetrics.ANIMATION_DURATION) +
            m.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION) + m.getMetric(FrameMetrics.DRAW_DURATION)
        drawNs += m.getMetric(FrameMetrics.SYNC_DURATION) + m.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION) +
            m.getMetric(FrameMetrics.SWAP_BUFFERS_DURATION)
    }

    private val vitals = object : Runnable {
        override fun run() {
            val h = side ?: return
            val line = vitalsLine()
            // one a minute in the report; one in ten kept, so a long sitting shows how things drifted
            if (minutes++ % 10 == 0) Diag.keep(line) else Diag.log(line)
            frames = 0; slow = 0; dropped = 0; uiNs = 0; drawNs = 0; worstNs = 0
            h.postDelayed(this, 60_000)
        }
    }

    private fun vitalsLine(): String = try {
        val rt = Runtime.getRuntime()
        val mb = 1024 * 1024
        val n = maxOf(frames, 1)
        val heat = if (Build.VERSION.SDK_INT >= 29)
            (act.get()?.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.currentThermalStatus ?: -1 else -1
        "vitals mem ${(rt.totalMemory() - rt.freeMemory()) / mb}/${rt.maxMemory() / mb}+${android.os.Debug.getNativeHeapAllocatedSize() / mb}MB" +
            " fd ${java.io.File("/proc/self/fd").list()?.size ?: -1} thr ${java.io.File("/proc/self/task").list()?.size ?: -1} heat $heat" +
            " frames $frames slow $slow dropped $dropped worst ${worstNs / 1_000_000}ms ui ${uiNs / n / 100_000 / 10f} draw ${drawNs / n / 100_000 / 10f}ms" +
            " looks $beats layer ${Diag.layer}"
    } catch (_: Exception) { "vitals ?" }
}
