package app.thematic.desktop

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.Channels
import java.nio.channels.SelectionKey
import java.nio.channels.Selector
import java.nio.channels.SocketChannel
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * niri: what it tells programs that ask, on its socket ($NIRI_SOCKET). A question is one line of JSON, the answer one
 * line back, and the connection stays open for the next; a second connection, once asked for the "event stream",
 * announces what happens (a window opened, moved, closed; the workspace changed; the overview opened).
 *
 * The floofs' map of the screen is built from Hyprland's answers ([HyprProbe]), so niri's are put in Hyprland's shape
 * here ([NiriAsk]). niri doesn't say where its bars are (that comes from the floofs' layer, [WlStage.workArea]), nor
 * where the pointer is (no answer: the floofs know it only over themselves), and up to its 26.04 release not where
 * the tiled windows are (worked out from their sizes when they all fit on the screen).
 */
internal object Niri {
    /** The event the overview opening or closing is announced as (Hyprland has no such thing). */
    const val OVERVIEW = "niri-overview"

    private val path: File? = System.getenv("NIRI_SOCKET")?.takeIf { it.startsWith("/") }?.let { File(it) }

    /** Floofs runs on niri (and can ask it things). */
    val on: Boolean by lazy { realLinux && path?.exists() == true && !System.getenv("WAYLAND_DISPLAY").isNullOrBlank() }

    /** The overview is open (the floofs step out of sight, as for a window filling the screen). */
    @Volatile var overview = false
        private set

    // ---------------------------------------------------------------- questions

    private var ch: SocketChannel? = null
    private var sel: Selector? = null
    private val pending = ByteArrayOutputStream()
    private var saidFail = false

    /**
     * One request (a line of JSON: "\"Windows\"", {"Action":...}) on the connection kept for questions; niri's
     * answer line, or null if it didn't answer within [timeoutMs] (the connection is then made anew: a late answer
     * mustn't be taken for the next one's).
     */
    @Synchronized fun request(json: String, timeoutMs: Long = 400): String? {
        val p = path ?: return null
        val end = System.currentTimeMillis() + timeoutMs
        return runCatching {
            val c = ch ?: SocketChannel.open(StandardProtocolFamily.UNIX).also { n ->
                n.connect(UnixDomainSocketAddress.of(p.toPath()))
                n.configureBlocking(false)
                ch = n; sel = Selector.open(); pending.reset()
            }
            val s = sel!!
            val out = ByteBuffer.wrap((json + "\n").toByteArray())
            c.register(s, SelectionKey.OP_WRITE)
            while (out.hasRemaining()) {
                val left = end - System.currentTimeMillis()
                if (left <= 0) error("no room to ask")
                s.select(left); s.selectedKeys().clear()
                c.write(out)
            }
            c.register(s, SelectionKey.OP_READ)
            val buf = ByteBuffer.allocate(64 * 1024)
            var line: String? = null
            while (line == null) {
                val bytes = pending.toByteArray()
                val nl = bytes.indexOf('\n'.code.toByte())
                if (nl >= 0) {
                    pending.reset(); pending.write(bytes, nl + 1, bytes.size - nl - 1)
                    line = String(bytes, 0, nl, Charsets.UTF_8)
                    continue
                }
                val left = end - System.currentTimeMillis()
                if (left <= 0) error("no answer in time")
                if (s.select(left) == 0) continue
                s.selectedKeys().clear()
                val n = c.read(buf)
                if (n < 0) error("niri hung up")
                pending.write(buf.array(), 0, buf.position()); buf.clear()
                if (pending.size() > 32 shl 20) error("answer too long")
            }
            line
        }.onSuccess {
            if (saidFail) { saidFail = false; Log.w("niri: answering again") }
        }.onFailure {
            if (!saidFail) { saidFail = true; Log.w("niri: no answer to ${json.take(60)}: $it") }
            runCatching { ch?.close() }; runCatching { sel?.close() }; ch = null; sel = null
        }.getOrNull()
    }

    private val asker: NiriAsk by lazy {
        NiriAsk({ request(it) }, workArea = { WlStage.workArea }, screen = { WlStage.screenName }, room = { WlStage.room },
            roomAtTop = { WlStage.roomAtTop }, roomY = { WlStage.roomY }, ourPid = ProcessHandle.current().pid(), config = { NiriConfig.now() })
    }

    /** One of Hyprland's questions ("j/clients", "dispatch ..."), answered from niri's own answers, in Hyprland's words. */
    fun ask(cmd: String, timeoutMs: Long = 400): String? = runCatching { asker.answer(cmd) }
        .onFailure { Log.w("niri: $cmd: ${it.stackTraceToString().take(600)}") }.getOrNull()

    // ---------------------------------------------------------------- what happens

    @Volatile private var listening = false

    /**
     * Hears niri's announcements from now on, on a thread of its own, told on in Hyprland's words ("openwindow",
     * "movewindow"... and [OVERVIEW]). niri lets go of a listener that falls behind, so each line is only glanced at
     * here; it reconnects if niri ends the stream.
     */
    fun listen(onEvent: (String, String) -> Unit) {
        val p = path ?: return
        if (listening) return
        listening = true
        thread(name = "floofs-niri", isDaemon = true) {
            var said = false
            while (true) {
                runCatching {
                    SocketChannel.open(StandardProtocolFamily.UNIX).use { c ->
                        c.connect(UnixDomainSocketAddress.of(p.toPath()))
                        c.write(ByteBuffer.wrap("\"EventStream\"\n".toByteArray()))
                        val r = Channels.newReader(c, Charsets.UTF_8).buffered(256 * 1024)
                        r.readLine() ?: return@use
                        if (!said) { said = true; Log.w("niri: listening") }
                        while (true) {
                            val line = r.readLine() ?: break
                            val name = eventName(line) ?: continue
                            if (name == OVERVIEW) overview = line.contains("\"is_open\":true")
                            if (name == "configreloaded") NiriConfig.stale()
                            runCatching { onEvent(name, "") }
                        }
                    }
                }
                Thread.sleep(2000)
            }
        }
    }

    /** niri's event (the first key of its line) in Hyprland's words; null: nothing the floofs need. */
    internal fun eventName(line: String): String? {
        if (!line.startsWith("{\"")) return null
        val end = line.indexOf('"', 2)
        if (end < 0) return null
        return when (line.substring(2, end)) {
            "WindowOpenedOrChanged", "WindowsChanged" -> "openwindow"
            "WindowClosed" -> "closewindow"
            "WindowLayoutsChanged" -> "movewindow"
            "WindowFocusChanged" -> "activewindow"
            "WorkspaceActivated", "WorkspacesChanged", "WorkspaceActiveWindowChanged" -> "workspace"
            "OverviewOpenedOrClosed" -> OVERVIEW
            "ConfigLoaded" -> "configreloaded"
            else -> null
        }
    }
}

/**
 * niri's settings the floofs need to know where the tiled windows are (niri 26.04 and before doesn't say): the gaps
 * around them, the struts (room kept at the edges, as for a bar), and whether the column in use is kept in the middle.
 * Read from its settings file (and the files it includes); niri's own defaults otherwise.
 */
internal class NiriConfig(val gaps: Float = 16f, val struts: FloatArray = FloatArray(4), val centered: Boolean = false, val centerSingle: Boolean = false) {
    companion object {
        @Volatile private var cached: NiriConfig? = null
        @Volatile private var readAt = 0L

        /** Read again at the next look (niri read its settings anew). */
        fun stale() { readAt = 0L }

        fun now(): NiriConfig {
            val t = System.currentTimeMillis()
            cached?.let { if (t - readAt < 30_000L) return it }
            readAt = t
            return (runCatching { read(file()) }.getOrNull() ?: NiriConfig()).also { cached = it }
        }

        private fun file(): File? {
            System.getenv("NIRI_CONFIG")?.takeIf { it.isNotBlank() }?.let { return File(it) }
            val home = System.getenv("XDG_CONFIG_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.config")
            return listOf(File(home, "niri/config.kdl"), File("/etc/niri/config.kdl")).firstOrNull { it.isFile }
        }

        /** The settings in [f] and what it includes (the later ones win, as in niri). */
        internal fun read(f: File?): NiriConfig? {
            f ?: return null
            val text = StringBuilder()
            gather(f, text, 0)
            return parse(text.toString())
        }

        private fun gather(f: File, into: StringBuilder, depth: Int) {
            if (depth > 4 || !f.isFile) return
            for (line in plain(f.readText()).lines()) {
                val m = Regex("^\\s*include\\s+\"([^\"]+)\"").find(line)
                if (m != null) {
                    val name = m.groupValues[1].replaceFirst(Regex("^~/"), System.getProperty("user.home") + "/")
                    gather(File(name).let { if (it.isAbsolute) it else File(f.parentFile, name) }, into, depth + 1)
                } else into.append(line).append('\n')
            }
        }

        /** KDL without its comments (//, /* */) and without the parts switched off with "/-". */
        internal fun plain(s: String): String {
            val out = StringBuilder(s.length)
            var i = 0; var inStr = false
            var skipDepth = -1; var depth = 0
            fun emit(c: Char) { if (skipDepth < 0) out.append(c) }
            while (i < s.length) {
                val ch = s[i]
                if (inStr) {
                    emit(ch)
                    if (ch == '\\' && i + 1 < s.length) { emit(s[i + 1]); i += 2; continue }
                    if (ch == '"') inStr = false
                    i++; continue
                }
                when {
                    ch == '"' -> { inStr = true; emit(ch); i++ }
                    ch == '/' && s.getOrNull(i + 1) == '/' -> { while (i < s.length && s[i] != '\n') i++ }
                    ch == '/' && s.getOrNull(i + 1) == '*' -> { i += 2; while (i < s.length && !(s[i] == '*' && s.getOrNull(i + 1) == '/')) i++; i += 2 }
                    ch == '/' && s.getOrNull(i + 1) == '-' -> {
                        // the next node is switched off: up to the end of its line, or of its { } block
                        i += 2
                        var j = i
                        while (j < s.length && s[j] != '\n' && s[j] != '{' && s[j] != ';') j++
                        if (j < s.length && s[j] == '{') { skipDepth = depth; depth++; i = j + 1 } else i = j
                    }
                    ch == '{' -> { emit(ch); depth++; i++ }
                    ch == '}' -> { depth--; if (skipDepth == depth) { skipDepth = -1; i++; continue }; emit(ch); i++ }
                    else -> { emit(ch); i++ }
                }
            }
            return out.toString()
        }

        /** The layout's gaps, struts and centring, from settings text with no comments. */
        internal fun parse(text: String): NiriConfig {
            var gaps = 16f; val struts = FloatArray(4); var centered = false; var single = false
            val layout = blocks(text, "layout")
            for (b in layout) {
                Regex("(?m)^\\s*gaps\\s+([0-9.]+)").findAll(b.top).lastOrNull()?.let { gaps = it.groupValues[1].toFloatOrNull() ?: gaps }
                Regex("(?m)^\\s*center-focused-column\\s+\"(\\w[\\w-]*)\"").findAll(b.top).lastOrNull()?.let { centered = it.groupValues[1] == "always" }
                if (Regex("(?m)^\\s*always-center-single-column(\\s+true)?\\s*;?\\s*$").containsMatchIn(b.top)) single = true
                for (s in blocks(b.inner, "struts")) for ((i, side) in listOf("left", "top", "right", "bottom").withIndex()) {
                    Regex("\\b$side\\s+(-?[0-9.]+)").findAll(s.inner).lastOrNull()?.let { struts[i] = it.groupValues[1].toFloatOrNull() ?: 0f }
                }
            }
            return NiriConfig(gaps, struts, centered, single)
        }

        private class Block(val inner: String, val top: String)

        /**
         * Each "[name] { ... }" block at the top of [text] (not one inside another block: niri's per-screen and
         * per-workspace "layout" are for those only): its whole inside, and its inside without nested blocks.
         */
        private fun blocks(text: String, name: String): List<Block> {
            val res = ArrayList<Block>()
            val re = Regex("(?m)^\\s*${Regex.escape(name)}\\s*\\{")
            // how deep in braces each place is (strings skipped)
            val level = IntArray(text.length + 1)
            var d = 0; var inStr = false; var k = 0
            while (k < text.length) {
                level[k] = d
                val c = text[k]
                if (inStr) { if (c == '\\') { k++; if (k < text.length) level[k] = d } else if (c == '"') inStr = false }
                else if (c == '"') inStr = true else if (c == '{') d++ else if (c == '}') d--
                k++
            }
            for (m in re.findAll(text)) {
                if (level[m.range.first] != 0) continue
                var i = m.range.last + 1; var depth = 1
                val inner = StringBuilder(); val top = StringBuilder()
                while (i < text.length && depth > 0) {
                    val c = text[i]
                    if (c == '{') depth++
                    if (c == '}') { depth--; if (depth == 0) break }
                    inner.append(c)
                    if (depth == 1 && c != '}') top.append(c) else if (c == '{' && depth == 2) top.append('\n')
                    i++
                }
                res += Block(inner.toString(), top.toString().replace(';', '\n'))
            }
            return res
        }
    }
}

/**
 * niri's answers ([request]: one request line in, its answer line out) put in the shape of Hyprland's, for
 * [HyprProbe]: the screens, the windows, the bars (made up from what the bars leave free, [workArea], since niri
 * doesn't say where they are), and its commands for the Floofs window.
 *
 * [workArea] is on the screen called [screen] (the floofs' one), in points from its top-left corner; [roomY]: where
 * the floofs' own room is ([WlStage.roomY]).
 */
internal class NiriAsk(
    private val request: (String) -> String?,
    private val workArea: () -> IntArray? = { null },
    private val screen: () -> String? = { null },
    private val room: () -> Int = { 0 },
    private val roomAtTop: () -> Boolean = { false },
    private val roomY: () -> Int = { -1 },
    private val ourPid: Long = ProcessHandle.current().pid(),
    private val config: () -> NiriConfig = { NiriConfig() },
) {
    /** A screen as niri has it, in points: [x], [y] where it is among the others. */
    private class Out(val idx: Int, val name: String, val x: Float, val y: Float, val w: Float, val h: Float, val scale: Float)

    private var outs: List<Out> = emptyList()
    private var outsAt = 0L
    /** What was last said in the log about each workspace's tiles. */
    private val saidTiles = HashMap<Long, String>()

    /** niri's answer to [what] ("Windows"), the part inside {"Ok":{"Windows": ...}}; null: an error or no answer. */
    private fun get(what: String): Any? {
        val line = request("\"$what\"")?.trim() ?: return null
        val o = runCatching { JSONObject(line) }.getOrNull() ?: return null
        val ok = o.opt("Ok") as? JSONObject ?: return null
        return ok.opt(what)
    }

    private fun act(action: String): Boolean = request("{\"Action\":$action}")?.contains("\"Ok\"") == true

    /**
     * The screens: asked again every 2 seconds (or now, [fresh]); null when niri didn't answer (asked [fresh]) or
     * never has (the last answer is kept otherwise). Never made up from part of an answer.
     */
    private fun outputs(fresh: Boolean = false): List<Out>? {
        val now = System.currentTimeMillis()
        if (!fresh && outs.isNotEmpty() && now - outsAt < 2000L) return outs
        val o = get("Outputs") as? JSONObject ?: return if (fresh || outs.isEmpty()) null else outs
        val res = ArrayList<Out>()
        for (name in o.keySet().sorted()) {
            val l = o.optJSONObject(name)?.optJSONObject("logical") ?: continue
            res += Out(res.size, name, l.optDouble("x", 0.0).toFloat(), l.optDouble("y", 0.0).toFloat(), l.optDouble("width", 0.0).toFloat(),
                l.optDouble("height", 0.0).toFloat(), l.optDouble("scale", 1.0).toFloat().takeIf { it in 0.25f..8f } ?: 1f)
        }
        outs = res; outsAt = now
        return res
    }

    /** What the bars leave free on [o], in points from its corner (left, top, width, height): known on the floofs' screen only. */
    private fun freeOn(o: Out): FloatArray {
        val wa = workArea()
        val s = screen()
        if (wa != null && (s == null || s == o.name) && wa[2] > 0 && wa[3] > 0) return floatArrayOf(wa[0].toFloat(), wa[1].toFloat(), wa[2].toFloat(), wa[3].toFloat())
        return floatArrayOf(0f, 0f, o.w, o.h)
    }

    fun answer(cmd: String): String? {
        val c = cmd.trim()
        return when {
            c == "j/monitors" -> monitors()?.toString()
            c == "j/clients" -> clients()?.toString()
            c == "j/activewindow" -> clients()?.let { a -> (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.optInt("focusHistoryID") == 0 } ?: JSONObject() }?.toString()
            c == "j/workspaces" -> workspaces()?.toString()
            c == "j/layers" -> layers()?.toString()
            // niri doesn't say where the pointer is
            c == "j/cursorpos" -> null
            // X programs see the screen in its own pixels (xwayland-satellite)
            c.startsWith("j/getoption xwayland:force_zero_scaling") -> """{"option": "xwayland:force_zero_scaling", "int": 1, "set": true}"""
            c.startsWith("dispatch ") -> dispatch(c.removePrefix("dispatch ").trim())
            // (no rules nor settings from outside: niri keeps them in its settings file)
            else -> "unknown request"
        }
    }

    private fun focusedOutput(ws: JSONArray?): String? {
        ws ?: return null
        for (i in 0 until ws.length()) ws.optJSONObject(i)?.takeIf { it.optBoolean("is_focused") }?.let { return it.optString("output").ifBlank { null } }
        return null
    }

    /** The screens in Hyprland's words; null (the last answer stands) unless niri answered both questions. */
    private fun monitors(): JSONArray? {
        val os = outputs(fresh = true)?.takeIf { it.isNotEmpty() } ?: return null
        val ws = get("Workspaces") as? JSONArray ?: return null
        val focused = focusedOutput(ws)
        val a = JSONArray()
        for (o in os) {
            val active = (0 until ws.length()).mapNotNull { ws.optJSONObject(it) }.firstOrNull { it.optString("output") == o.name && it.optBoolean("is_active") }
            val f = freeOn(o)
            a.put(JSONObject()
                .put("id", o.idx).put("name", o.name).put("x", o.x.roundToInt()).put("y", o.y.roundToInt())
                // (Hyprland gives the size in the screen's pixels, unturned: niri's points are already turned)
                .put("width", (o.w * o.scale).roundToInt()).put("height", (o.h * o.scale).roundToInt())
                .put("scale", o.scale.toDouble()).put("transform", 0).put("focused", o.name == focused)
                .put("activeWorkspace", JSONObject().put("id", active?.optLong("id") ?: -99_999).put("name", active?.optString("name")?.takeIf { it.isNotEmpty() && it != "null" } ?: ""))
                .put("specialWorkspace", JSONObject().put("id", 0).put("name", ""))
                .put("reserved", JSONArray(listOf(f[0].roundToInt(), f[1].roundToInt(), (o.w - f[0] - f[2]).roundToInt(), (o.h - f[1] - f[3]).roundToInt())))
                .put("disabled", false))
        }
        return a
    }

    private fun workspaces(): JSONArray? {
        val ws = get("Workspaces") as? JSONArray ?: return null
        val a = JSONArray()
        for (i in 0 until ws.length()) {
            val w = ws.optJSONObject(i) ?: continue
            a.put(JSONObject().put("id", w.optLong("id")).put("name", w.optString("name").takeIf { it.isNotEmpty() && it != "null" } ?: "")
                .put("monitor", w.optString("output")).put("windows", 0))
        }
        return a
    }

    /** The windows in Hyprland's words: where they are on the screen (null where niri doesn't say and it can't be worked out). */
    private fun clients(): JSONArray? {
        val wins = get("Windows") as? JSONArray ?: return null
        val ws = get("Workspaces") as? JSONArray ?: return null
        val os = outputs()?.takeIf { it.isNotEmpty() } ?: return null
        val wsById = HashMap<Long, JSONObject>()
        for (i in 0 until ws.length()) ws.optJSONObject(i)?.let { wsById[it.optLong("id")] = it }
        val all = (0 until wins.length()).mapNotNull { wins.optJSONObject(it) }
        // (the most recently used first, after the one in use)
        val order = all.filter { !it.optBoolean("is_focused") }
            .sortedByDescending { w -> w.optJSONObject("focus_timestamp")?.let { it.optLong("secs") * 1_000_000_000L + it.optLong("nanos") } ?: -1L }
        val rank = HashMap<Long, Int>()
        order.forEachIndexed { i, w -> rank[w.optLong("id")] = if (w.optJSONObject("focus_timestamp") == null) 99 else i + 1 }
        val boxes = HashMap<Long, FloatArray?>()
        for ((wsId, group) in all.groupBy { it.optLong("workspace_id", -1L) }) {
            val w = wsById[wsId] ?: continue
            val o = os.firstOrNull { it.name == w.optString("output") } ?: continue
            boxes.putAll(placeOn(group, w, o))
        }
        val a = JSONArray()
        for (win in all) {
            val id = win.optLong("id")
            val w = wsById[win.optLong("workspace_id", -1L)] ?: continue
            val o = os.firstOrNull { it.name == w.optString("output") } ?: continue
            val b = boxes[id]
            val shown = w.optBoolean("is_active") && b != null
            val app = win.optString("app_id").takeIf { it != "null" }.orEmpty()
            val lay = win.optJSONObject("layout")
            val tile = lay?.optJSONArray("tile_size")
            val box = b ?: floatArrayOf(0f, 0f, 0f, 0f)
            // (filling the screen: as big as it, and where it is: not a full-screen column scrolled half away)
            val full = shown && tile != null && abs(tile.optDouble(0) - o.w) < 1.5 && abs(tile.optDouble(1) - o.h) < 1.5 &&
                abs(box[0]) < 1.5f && abs(box[1]) < 1.5f && abs(box[2] - o.w) < 1.5f && abs(box[3] - o.h) < 1.5f
            a.put(JSONObject()
                .put("address", "0x" + id.toString(16)).put("mapped", true).put("hidden", !shown)
                .put("at", JSONArray(listOf((o.x + box[0]).roundToInt(), (o.y + box[1]).roundToInt())))
                .put("size", JSONArray(listOf(box[2].roundToInt(), box[3].roundToInt())))
                .put("workspace", JSONObject().put("id", w.optLong("id")).put("name", w.optString("name").takeIf { it.isNotEmpty() && it != "null" } ?: ""))
                .put("floating", win.optBoolean("is_floating")).put("pinned", false).put("monitor", o.idx)
                .put("class", app).put("initialClass", app).put("title", win.optString("title").takeIf { it != "null" }.orEmpty())
                // the Floofs window comes through xwayland-satellite, whose own number niri gives for every X window
                .put("pid", if (app == "Floofs") ourPid else win.optLong("pid", -1L)).put("xwayland", false)
                .put("fullscreen", if (full) 2 else 0)
                .put("focusHistoryID", if (win.optBoolean("is_focused")) 0 else rank[id] ?: 99))
        }
        return a
    }

    /**
     * Where each window of workspace [w] (on screen [o]) is, in points from the screen's corner (left, top, width,
     * height); null: not on the screen, or not known. niri says it for floating windows, and after its 26.04 release
     * for the tiled ones too; up to then the tiled ones are worked out when their columns all fit on the screen side
     * by side (they then stand in a row from the left edge), and otherwise all said to fill the screen's free part
     * (nothing taken for a seat under them).
     */
    private fun placeOn(group: List<JSONObject>, w: JSONObject, o: Out): Map<Long, FloatArray?> {
        val res = HashMap<Long, FloatArray?>()
        val tiled = ArrayList<JSONObject>()
        var told = false
        for (win in group) {
            val lay = win.optJSONObject("layout")
            val id = win.optLong("id")
            val pos = lay?.optJSONArray("tile_pos_in_workspace_view")
            val size = lay?.optJSONArray("tile_size")
            if (win.optBoolean("is_floating")) {
                res[id] = if (pos != null && size != null) floatArrayOf(pos.optDouble(0).toFloat(), pos.optDouble(1).toFloat(), size.optDouble(0).toFloat(), size.optDouble(1).toFloat()) else null
                continue
            }
            if (pos != null) told = true
            tiled += win
        }
        if (tiled.isEmpty()) return res
        if (told) {
            // niri says where the tiles are (null: scrolled off the screen)
            for (win in tiled) {
                val lay = win.optJSONObject("layout")!!
                val pos = lay.optJSONArray("tile_pos_in_workspace_view"); val size = lay.optJSONArray("tile_size")
                res[win.optLong("id")] = if (pos != null && size != null) floatArrayOf(pos.optDouble(0).toFloat(), pos.optDouble(1).toFloat(), size.optDouble(0).toFloat(), size.optDouble(1).toFloat()) else null
            }
            return res
        }
        val f = freeOn(o)
        val cfg = config()
        val g = cfg.gaps
        // the part the tiles go in: what the bars leave, less the struts
        val l = f[0] + cfg.struts[0]; val t = f[1] + cfg.struts[1]
        val r = f[0] + f[2] - cfg.struts[2]; val b = f[1] + f[3] - cfg.struts[3]
        val wide = floatArrayOf(l + g, t + g, (r - l - 2 * g).coerceAtLeast(0f), (b - t - 2 * g).coerceAtLeast(0f))
        val active = w.optLong("active_window_id", -1L)
        // one filling the screen: niri shows it when it's the one in use (otherwise it can't be known where it is)
        for (win in tiled) {
            val size = win.optJSONObject("layout")?.optJSONArray("tile_size") ?: continue
            if (abs(size.optDouble(0) - o.w) < 1.5 && abs(size.optDouble(1) - o.h) < 1.5) {
                if (win.optLong("id") == active) { for (x in tiled) res[x.optLong("id")] = null; res[win.optLong("id")] = floatArrayOf(0f, 0f, o.w, o.h); return res }
            }
        }
        // the columns, left to right, each as wide as its widest tile
        val cols = tiled.mapNotNull { win -> win.optJSONObject("layout")?.optJSONArray("pos_in_scrolling_layout")?.let { it.optInt(0) to win } }
            .groupBy({ it.first }, { it.second }).toSortedMap()
        val widths = cols.values.map { c -> c.maxOf { it.optJSONObject("layout")?.optJSONArray("tile_size")?.optDouble(0) ?: 0.0 }.toFloat() }
        val total = widths.sum() + g * (widths.size + 1)
        // (every tile in a column: niri before 25.08 says nothing of tiles at all)
        val fits = cols.isNotEmpty() && cols.values.sumOf { it.size } == tiled.size && total <= r - l + 1f && !(cfg.centered && cols.size > 1)
        val key = "${cols.size}:$fits"
        if (saidTiles.put(w.optLong("id"), key) != key) Log.w("niri: tiles in ${cols.size} column(s) on workspace ${w.optLong("id")}, ${if (fits) "side by side from the left" else "not all on the screen: taken to fill it"}")
        if (!fits) {
            for (win in tiled) res[win.optLong("id")] = wide
            return res
        }
        // (a single column kept in the middle where niri is told to)
        var x = if (cols.size == 1 && (cfg.centered || cfg.centerSingle)) l + (r - l - widths[0]) / 2f else l + g
        for ((ci, col) in cols.values.withIndex()) {
            val tiles = col.sortedBy { it.optJSONObject("layout")?.optJSONArray("pos_in_scrolling_layout")?.optInt(1) ?: 0 }
            val heights = tiles.map { it.optJSONObject("layout")?.optJSONArray("tile_size")?.optDouble(1)?.toFloat() ?: 0f }
            // (tabs: all as tall as the column, one shown at a time, in the same place)
            val tabbed = tiles.size > 1 && heights.sum() + g * (tiles.size - 1) > b - t - 2 * g + 2f
            var y = t + g
            for ((i, win) in tiles.withIndex()) {
                val size = win.optJSONObject("layout")?.optJSONArray("tile_size")
                val tw = size?.optDouble(0)?.toFloat() ?: widths[ci]
                res[win.optLong("id")] = floatArrayOf(x, y, tw, heights[i])
                if (!tabbed) y += heights[i] + g
            }
            x += widths[ci] + g
        }
        return res
    }

    /**
     * The bars, made up from what they leave free on the floofs' screen (niri says which layers there are, not where):
     * a bar along each edge that keeps room, named after one of niri's layers, and the floofs' own room where it is.
     */
    private fun layers(): JSONObject? {
        val os = outputs() ?: return null
        val s = screen()
        val o = os.firstOrNull { it.name == s } ?: os.firstOrNull() ?: return null
        val wa = workArea()?.takeIf { s == null || s == o.name }
        val levels = JSONObject().put("0", JSONArray()).put("1", JSONArray()).put("2", JSONArray()).put("3", JSONArray())
        val res = JSONObject().put(o.name, JSONObject().put("levels", levels))
        wa ?: return res
        // (no answer: none made up, the last answer stands)
        val names = (get("Layers") as? JSONArray ?: return null).let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }
            .filter { it.optString("output") == o.name && !it.optString("namespace").startsWith(WlStage.NAMESPACE) }
            .filter { it.optString("layer") != "Background" }
            .map { it.optString("namespace") }.toMutableList()
        fun take(prefer: (String) -> Boolean): String {
            val n = names.firstOrNull(prefer) ?: names.firstOrNull() ?: return "bar"
            names.remove(n); return n
        }
        val barish = { n: String -> n.contains("bar", true) || n.contains("panel", true) }
        val bars = levels.getJSONArray("2")
        var n = 0
        fun bar(x: Float, y: Float, w: Float, h: Float, ns: String) {
            if (w < 4f || h < 4f) return
            bars.put(JSONObject().put("address", "0x" + (0xba0 + n++).toString(16)).put("x", (o.x + x).roundToInt()).put("y", (o.y + y).roundToInt())
                .put("w", w.roundToInt()).put("h", h.roundToInt()).put("namespace", ns).put("pid", 0))
        }
        val top = wa[1].toFloat(); val bottom = (wa[1] + wa[3]).toFloat()
        val r = room().toFloat()
        // the floofs' room: where niri put it (or, not known yet, next to what's free)
        val rTop = roomAtTop()
        val ry = when {
            r <= 0f -> -1f
            roomY() >= 0 -> roomY().toFloat()
            rTop -> top - r
            else -> bottom
        }
        fun band(a: Float, b: Float, prefer: (String) -> Boolean) {
            if (b - a < 4f) return
            if (ry >= 0f && ry < b && ry + r > a) {
                // the room in this band: the bar(s) on either side of it
                if (ry - a >= 4f) bar(0f, a, o.w, ry - a, take(prefer))
                if (b - (ry + r) >= 4f) bar(0f, ry + r, o.w, b - (ry + r), take(prefer))
            } else bar(0f, a, o.w, b - a, take(prefer))
        }
        band(0f, top, barish)
        band(bottom, o.h, { it.contains("dock", true) || barish(it) })
        // down the sides (named as a bar or a panel: one down a side is told from a window's edge by its name)
        fun side(x: Float, w: Float) { if (w >= 4f) bar(x, top, w, bottom - top, take(barish).takeIf(barish) ?: "panel") }
        side(0f, wa[0].toFloat())
        val right = (wa[0] + wa[2]).toFloat()
        side(right, o.w - right)
        if (ry >= 0f) bars.put(JSONObject().put("address", "0xf100f5").put("x", o.x.roundToInt()).put("y", (o.y + ry).roundToInt())
            .put("w", o.w.roundToInt()).put("h", r.roundToInt()).put("namespace", WlStage.NAMESPACE + "-room").put("pid", ourPid))
        return res
    }

    /** Hyprland's commands for the Floofs window, done by niri's own: "ok", or why not. */
    private fun dispatch(args: String): String {
        val id = Regex("address:0x([0-9a-fA-F]+)").find(args)?.groupValues?.get(1)?.toLongOrNull(16) ?: return "error: no window"
        val name = args.substringBefore(' ')
        val nums = args.substringAfter(' ').substringBefore(',').trim().split(Regex("\\s+"))
        return when (name) {
            "setfloating" -> if (act("{\"MoveWindowToFloating\":{\"id\":$id}}")) "ok" else "error: niri said no"
            "resizewindowpixel" -> {
                val w = nums.getOrNull(1)?.toIntOrNull(); val h = nums.getOrNull(2)?.toIntOrNull()
                if (nums.firstOrNull() != "exact" || w == null || h == null) return "error: exact sizes only"
                if (act("{\"SetWindowWidth\":{\"id\":$id,\"change\":{\"SetFixed\":$w}}}") && act("{\"SetWindowHeight\":{\"id\":$id,\"change\":{\"SetFixed\":$h}}}")) "ok" else "error: niri said no"
            }
            "movewindowpixel" -> {
                val x = nums.getOrNull(1)?.toFloatOrNull(); val y = nums.getOrNull(2)?.toFloatOrNull()
                if (nums.firstOrNull() != "exact" || x == null || y == null) return "error: exact places only"
                // (niri counts from the corner of what the bars leave free on the window's screen)
                val wins = get("Windows") as? JSONArray; val ws = get("Workspaces") as? JSONArray
                val wsId = wins?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { it.optLong("id") == id }?.optLong("workspace_id", -1L) }
                val outName = ws?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) }.firstOrNull { it.optLong("id") == wsId }?.optString("output") }
                val os = outputs() ?: return "error: no screen"
                val o = os.firstOrNull { it.name == outName } ?: os.firstOrNull() ?: return "error: no screen"
                val f = freeOn(o)
                val nx = x - o.x - f[0]; val ny = y - o.y - f[1]
                if (act("{\"MoveFloatingWindow\":{\"id\":$id,\"x\":{\"SetFixed\":$nx},\"y\":{\"SetFixed\":$ny}}}")) "ok" else "error: niri said no"
            }
            else -> "error: unknown dispatcher"
        }
    }
}
