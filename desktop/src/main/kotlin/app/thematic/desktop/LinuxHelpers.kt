package app.thematic.desktop

import org.json.JSONObject
import kotlin.math.roundToInt
import java.io.File
import kotlin.concurrent.thread

/**
 * KDE and GNOME on Wayland: Floofs (an X program there) sees only other X programs' windows, so a tiny helper inside
 * the desktop sends it where every window is, which one is in front and whether it fills the screen (boxes only,
 * never titles or contents):
 * - KDE: a script of Floofs' own (resources/kwin/floofs.js) that KDE's window manager runs when Floofs asks, at once,
 *   with nothing to switch on; it goes away with the session.
 * - GNOME: a small add-on (resources/gnome/) Floofs puts in place and switches on; GNOME starts it at the next log
 *   in. It does nothing while Floofs isn't running.
 * Both send their own coordinates and the size of the whole screen in them; Floofs scales them to X's pixels.
 */
object LinuxHelpers {
    private const val NAME = "app.thematic.floofs"
    private const val PLUGIN = "floofs"

    class Window(val id: String, val box: Box, val cls: String, val dock: Boolean, val full: Boolean, val min: Boolean, val here: Boolean, val front: Boolean)
    /** [screen]: the whole screen's size in the helper's own coordinates (null: they're X's pixels already). */
    class Snapshot(val windows: List<Window>, val area: Box?, val screen: Box?, val at: Long)

    /** The latest look from KDE (null until the first, or off KDE's Wayland desktop). */
    @Volatile var latest: Snapshot? = null
        private set
    @Volatile private var started = false

    private val desktop = (System.getenv("XDG_CURRENT_DESKTOP") ?: "").uppercase()
    private val wayland = System.getenv("XDG_SESSION_TYPE") == "wayland" || System.getenv("WAYLAND_DISPLAY") != null
    /** KDE's Plasma on Wayland (on X11, Floofs sees everything by itself). */
    private val kde get() = realLinux && wayland && "KDE" in desktop
    /** GNOME on Wayland (Ubuntu, Fedora...). */
    private val gnome get() = realLinux && wayland && "GNOME" in desktop
    /** Cinnamon (Linux Mint): its panel's menus are drawn by Cinnamon itself, above every program's windows. */
    private val cinnamon get() = realLinux && "CINNAMON" in desktop
    val wanted: Boolean get() = kde || gnome || cinnamon
    /**
     * GNOME on Wayland, its helper not running (the first session after installing, until the next log in): Floofs
     * can't see the windows there, nor where one fills the screen under the top bar.
     */
    val blind: Boolean get() = gnome && latest == null

    /** Something changed: look again (set by the app). */
    @Volatile var onChange: (() -> Unit)? = null

    fun start() {
        if (started || !wanted) return
        started = true
        thread(name = "floofs-kde", isDaemon = true) { runCatching { load() }.onFailure { Log.w("kde: $it") } }
    }

    private fun load() {
        val b = Bus.session() ?: return
        b.export("/KWin") { m ->
            when (m.member) {
                "Windows" -> {
                    runCatching { take(m.body.firstOrNull() as? String ?: "") }.onFailure { Log.w("helper: windows: $it") }
                    Bus.Answer("", emptyList())
                }
                "Popups" -> {
                    runCatching { popups(m.body.firstOrNull() as? String ?: "[]") }.onFailure { Log.w("helper: popups: $it") }
                    Bus.Answer("", emptyList())
                }
                else -> null
            }
        }
        // the helpers find Floofs by this name (and GNOME's starts sending when it appears)
        if (!b.own(NAME)) Log.w("helper: couldn't take the name $NAME")
        if (cinnamon) { runCatching { cinnamonAddOn() }.onFailure { Log.w("cinnamon: $it") }; return }
        if (gnome) {
            thread(name = "floofs-gnome-bar", isDaemon = true) { runCatching { Thread.sleep(3000); if (latest == null) watchTopBar() }.onFailure { Log.w("gnome: top bar: $it") } }
            runCatching { gnomeAddOn() }.onFailure { Log.w("gnome: $it") }
            return
        }
        // the script, where KWin can read it
        val dir = System.getenv("XDG_RUNTIME_DIR")?.let { File(it, "floofs") }?.takeIf { it.mkdirs() || it.isDirectory } ?: android.content.Dirs.root
        val file = File(dir, "floofs-kwin.js")
        file.writeBytes(LinuxHelpers::class.java.getResourceAsStream("/kwin/floofs.js")!!.use { it.readBytes() })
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

    private var saidPopups = false

    /**
     * The desktop's own menus, tooltips and banners: Cinnamon's in screen pixels (it runs on X: its coordinates are
     * X's), as a list; GNOME's with the size of its screen, which scales them to X's pixels.
     */
    private fun popups(json: String) {
        val t = json.trimStart()
        val o = if (t.startsWith("{")) JSONObject(t) else null
        val a = o?.optJSONArray("popups") ?: org.json.JSONArray(t)
        val f = o?.optJSONObject("screen")?.optDouble("w", 0.0)?.takeIf { it > 0.0 }?.let { w -> LinuxStage.width.takeIf { it > 0 }?.let { it / w } } ?: 1.0
        LinuxStage.shellPopups = (0 until a.length()).map { i -> a.getJSONArray(i).let { r -> IntArray(4) { (r.getDouble(it) * f).roundToInt() } } }
        if (!saidPopups) { saidPopups = true; Log.w("helper: the desktop tells where its menus are") }
        onChange?.invoke()
    }

    /** Cinnamon: puts the add-on in place and switches it on; Cinnamon starts it at once. */
    private fun cinnamonAddOn() {
        val dir = File(System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.local/share"), "cinnamon/extensions/$UUID")
        dir.mkdirs()
        var changed = false
        for (n in listOf("extension.js", "metadata.json")) {
            val body = LinuxHelpers::class.java.getResourceAsStream("/cinnamon/$n")!!.use { String(it.readBytes()) }
            File(dir, n).let { if (!it.exists() || it.readText() != body) { it.writeText(body); changed = true } }
        }
        val list = run("gsettings", "get", "org.cinnamon", "enabled-extensions")
        if (list != null && UUID !in list) {
            val items = Regex("""'([^']*)'""").findAll(list).map { it.groupValues[1] }.toList() + UUID
            run("gsettings", "set", "org.cinnamon", "enabled-extensions", items.joinToString(", ", "[", "]") { "'$it'" })
        } else if (changed) {
            // a newer Floofs brought a newer helper: Cinnamon swaps it in without a restart
            Bus.session()?.call("org.Cinnamon", "/org/Cinnamon", "org.Cinnamon", "ReloadXlet", "ss", UUID, "EXTENSION")
        }
        Log.w("cinnamon: helper in place")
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
        fun box(a: JSONObject?) = a?.let {
            val x = it.optDouble("x", 0.0).toFloat(); val y = it.optDouble("y", 0.0).toFloat()
            Box(x, y, x + it.optDouble("w").toFloat(), y + it.optDouble("h").toFloat())
        }
        val first = latest == null
        latest = Snapshot(out, box(o.optJSONObject("area")), box(o.optJSONObject("screen"))?.takeIf { it.w > 0f && it.h > 0f }, System.currentTimeMillis())
        if (first) Log.w("helper: the desktop sends where its ${out.size} windows are")
        onChange?.invoke()
    }

    /**
     * GNOME before its helper runs (the first session after installing): GNOME hides its top bar while a window fills
     * the screen, and says so to its accessibility service; this reads it twice a second. True while it's hidden.
     */
    @Volatile var topBarHidden = false
        private set

    private fun watchTopBar() {
        val b = Bus.session() ?: return
        val addr = b.call("org.a11y.Bus", "/org/a11y/bus", "org.a11y.Bus", "GetAddress")?.body?.firstOrNull() as? String ?: return
        val a11y = Bus.open(addr) ?: return
        val acc = "org.a11y.atspi.Accessible"
        fun kids(dest: String, path: String): List<Pair<String, String>> =
            (a11y.call(dest, path, acc, "GetChildren", timeoutMs = 1000)?.body?.firstOrNull() as? List<*>).orEmpty()
                .mapNotNull { (it as? List<*>)?.let { kv -> (kv[0] as? String ?: return@mapNotNull null) to ((kv[1] as? Bus.Path)?.p ?: return@mapNotNull null) } }
        fun name(dest: String, path: String) = a11y.property(dest, path, acc, "Name") as? String ?: ""
        fun box(dest: String, path: String): List<Int>? =
            (a11y.call(dest, path, "org.a11y.atspi.Component", "GetExtents", "u", 0, timeoutMs = 1000)?.body?.firstOrNull() as? List<*>)
                ?.map { (it as Number).toInt() }
        // the Shell, then within it the bar along the top of the screen
        val shell = kids("org.a11y.atspi.Registry", "/org/a11y/atspi/accessible/root").firstOrNull { (d, p) -> name(d, p) == "gnome-shell" }
            ?: run { Log.w("gnome: no Shell to ask about the top bar"); return }
        var bar: Pair<String, String>? = null
        fun walk(node: Pair<String, String>, depth: Int) {
            if (bar != null || depth > 6) return
            val e = box(node.first, node.second)
            if (e != null && e[1] == 0 && e[3] in 20..80 && e[2] > 600) { bar = node; return }
            for (k in kids(node.first, node.second).take(40)) walk(k, depth + 1)
        }
        walk(shell, 0)
        val top = bar ?: run { Log.w("gnome: top bar not found"); return }
        Log.w("gnome: watching the top bar for full-screen windows")
        while (latest == null) {
            val st = (a11y.call(top.first, top.second, acc, "GetState", timeoutMs = 1000)?.body?.firstOrNull() as? List<*>)
                ?.firstOrNull() as? Number
            // SHOWING is state 25
            val hidden = st != null && (st.toLong() and (1L shl 25)) == 0L
            if (hidden != topBarHidden) { topBarHidden = hidden; onChange?.invoke() }
            Thread.sleep(500)
        }
        topBarHidden = false
        a11y.close()
    }

    private const val UUID = "floofs@floofs-world.miheretab.space"

    /**
     * GNOME: puts the add-on in place for this GNOME (its format changed with GNOME 45) and switches it on. GNOME
     * starts it at the next log in; from then on Floofs sees every window there too.
     */
    private fun gnomeAddOn() {
        val ver = runCatching {
            ProcessBuilder("gnome-shell", "--version").redirectErrorStream(true).start().inputStream.bufferedReader().readText()
        }.getOrDefault("").let { Regex("""(\d+)""").find(it)?.value?.toIntOrNull() } ?: run { Log.w("gnome: no version"); return }
        val esm = ver >= 45
        fun res(n: String) = LinuxHelpers::class.java.getResourceAsStream("/gnome/$n")!!.use { String(it.readBytes()) }
        val js = res(if (esm) "head45.js" else "head42.js") + res("helper-body.js") + res(if (esm) "tail45.js" else "tail42.js")
        val meta = """{"uuid": "$UUID", "name": "Floofs", "description": "Lets your floofs see where your windows are.", """ +
            """"url": "https://floofs-world.miheretab.space", "shell-version": ["$ver"]}""" + "\n"
        val dir = File(System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.local/share"), "gnome-shell/extensions/$UUID")
        dir.mkdirs()
        val changed = File(dir, "extension.js").let { !it.exists() || it.readText() != js } || File(dir, "metadata.json").let { !it.exists() || it.readText() != meta }
        if (changed) { File(dir, "extension.js").writeText(js); File(dir, "metadata.json").writeText(meta) }
        // switched on for GNOME: in its list of add-ons to start
        val list = run("gsettings", "get", "org.gnome.shell", "enabled-extensions")
        if (list != null && UUID !in list) {
            val items = Regex("""'([^']*)'""").findAll(list).map { it.groupValues[1] }.toList() + UUID
            run("gsettings", "set", "org.gnome.shell", "enabled-extensions", items.joinToString(", ", "[", "]") { "'$it'" })
        }
        // already known to this session (installed before this log in): start it now
        run("gnome-extensions", "enable", UUID)
        Log.w("gnome: helper ${if (changed) "put in place" else "in place"} for GNOME $ver; ${if (latest == null) "waiting for it" else "running"}")
        // the first time: GNOME starts the helper only at the next log in, so say once that more is coming
        if (latest == null) {
            Thread.sleep(8000)
            if (latest == null && MacPrefs.once("gnome_note")) LinuxDesk.notify("Floofs", "Your floofs will find all your windows after you next log in.")
        }
    }

    private fun run(vararg cmd: String): String? = runCatching {
        val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
        val out = p.inputStream.bufferedReader().readText()
        if (p.waitFor() == 0) out.trim() else null
    }.getOrNull()

    /** On quitting: take the script back out of KDE's window manager. */
    fun stop() {
        if (!started || !kde) return
        runCatching { Bus.session()?.call("org.kde.KWin", "/Scripting", "org.kde.kwin.Scripting", "unloadScript", "s", PLUGIN, timeoutMs = 500) }
    }
}
