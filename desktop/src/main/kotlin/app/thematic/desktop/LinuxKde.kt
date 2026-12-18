package app.thematic.desktop

import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * KDE on Wayland: Floofs (an X program there) sees only other X programs' windows, so it asks KDE's window manager to
 * run a tiny script of Floofs' own (resources/kwin/floofs.js) that sends it where every window and panel is, which
 * one is in front and whether it fills the screen. Nothing to switch on; the script goes away with the session.
 * Boxes are in KDE's own points, which are Floofs' points too (KDE sets X programs' scale to its own).
 */
object LinuxKde {
    private const val NAME = "app.thematic.floofs"
    private const val PLUGIN = "floofs"

    class Window(val id: String, val box: Box, val cls: String, val dock: Boolean, val full: Boolean, val min: Boolean, val here: Boolean, val front: Boolean)
    class Snapshot(val windows: List<Window>, val area: Box?, val at: Long)

    /** The latest look from KDE (null until the first, or off KDE's Wayland desktop). */
    @Volatile var latest: Snapshot? = null
        private set
    @Volatile private var started = false

    /** KDE's Plasma on Wayland: where the script is needed (on X11, Floofs sees everything by itself). */
    val wanted: Boolean get() = realLinux &&
        (System.getenv("XDG_CURRENT_DESKTOP") ?: "").uppercase().contains("KDE") &&
        (System.getenv("XDG_SESSION_TYPE") == "wayland" || System.getenv("WAYLAND_DISPLAY") != null)

    /** Something changed: look again (set by the app). */
    @Volatile var onChange: (() -> Unit)? = null

    fun start() {
        if (started || !wanted) return
        started = true
        thread(name = "floofs-kde", isDaemon = true) { runCatching { load() }.onFailure { Log.w("kde: $it") } }
    }

    private fun load() {
        val b = Bus.session() ?: return
        if (!b.own(NAME)) Log.w("kde: couldn't take the name $NAME")
        b.export("/KWin") { m ->
            if (m.member == "Windows") {
                runCatching { take(m.body.firstOrNull() as? String ?: "") }.onFailure { Log.w("kde: windows: $it") }
                Bus.Answer("", emptyList())
            } else null
        }
        // the script, where KWin can read it
        val dir = System.getenv("XDG_RUNTIME_DIR")?.let { File(it, "floofs") }?.takeIf { it.mkdirs() || it.isDirectory } ?: android.content.Dirs.root
        val file = File(dir, "floofs-kwin.js")
        file.writeBytes(LinuxKde::class.java.getResourceAsStream("/kwin/floofs.js")!!.use { it.readBytes() })
        val kwin = "org.kde.KWin"
        // one copy only: an earlier Floofs' script (a crash, say) goes first
        b.call(kwin, "/Scripting", "org.kde.kwin.Scripting", "unloadScript", "s", PLUGIN)
        val id = (b.call(kwin, "/Scripting", "org.kde.kwin.Scripting", "loadScript", "ss", file.absolutePath, PLUGIN)?.body?.firstOrNull() as? Number)?.toInt()
        if (id == null || id < 0) { Log.w("kde: KWin didn't take the script"); return }
        // KWin 6 names the script /Scripting/Script<id>; KWin 5 /<id>
        val ran = b.call(kwin, "/Scripting/Script$id", "org.kde.kwin.Script", "run") != null ||
            b.call(kwin, "/$id", "org.kde.kwin.Script", "run") != null
        Log.w("kde: window script ${if (ran) "running" else "loaded but not running"} ($id)")
    }

    private fun take(json: String) {
        val o = JSONObject(json)
        val arr = o.optJSONArray("windows")
        val out = ArrayList<Window>()
        if (arr != null) for (i in 0 until arr.length()) {
            val w = arr.getJSONObject(i)
            val x = w.optDouble("x").toFloat(); val y = w.optDouble("y").toFloat()
            out += Window(
                w.optString("id"), Box(x, y, x + w.optDouble("w").toFloat(), y + w.optDouble("h").toFloat()), w.optString("cls"),
                w.optBoolean("dock"), w.optBoolean("full"), w.optBoolean("min"), w.optBoolean("here", true), w.optBoolean("front"),
            )
        }
        val area = o.optJSONObject("area")?.let { a ->
            val x = a.optDouble("x").toFloat(); val y = a.optDouble("y").toFloat()
            Box(x, y, x + a.optDouble("w").toFloat(), y + a.optDouble("h").toFloat())
        }
        latest = Snapshot(out, area, System.currentTimeMillis())
        onChange?.invoke()
    }

    /** On quitting: take the script back out of KDE's window manager. */
    fun stop() {
        if (!started) return
        runCatching { Bus.session()?.call("org.kde.KWin", "/Scripting", "org.kde.kwin.Scripting", "unloadScript", "s", PLUGIN, timeoutMs = 500) }
    }
}
