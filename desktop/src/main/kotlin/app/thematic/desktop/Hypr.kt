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

/**
 * Hyprland (Omarchy and the like): what it tells programs that ask. It has two sockets: one for questions (where the
 * screens, windows and layers are, where the pointer is), answered right away, and one that announces what happens
 * (a window opened, the workspace changed, a notification showed). Hyprland answers questions while everything else
 * waits, so each one is asked on a fresh connection that is closed straight after, with a short time limit.
 *
 * On niri the same questions go to [Niri], which answers them in Hyprland's words from niri's own answers.
 */
internal object Hypr {
    private val sig: String? = System.getenv("HYPRLAND_INSTANCE_SIGNATURE")?.takeIf { it.isNotBlank() && '/' !in it }

    /** Where Hyprland keeps its sockets (newer versions under XDG_RUNTIME_DIR, older ones under /tmp). */
    private val dir: File? by lazy {
        val s = sig ?: return@lazy null
        listOfNotNull(System.getenv("XDG_RUNTIME_DIR")?.takeIf { it.startsWith("/") }?.let { File(it, "hypr/$s") }, File("/tmp/hypr/$s"))
            .firstOrNull { File(it, ".socket.sock").exists() }
    }

    /** Floofs runs on Hyprland. */
    private val hyprland: Boolean by lazy { realLinux && dir != null && !System.getenv("WAYLAND_DISPLAY").isNullOrBlank() }
    /** Floofs runs on niri (asked through [Niri]). */
    private val niri: Boolean by lazy { dir == null && Niri.on }

    /** Floofs runs on a desktop it can ask things (Hyprland, or niri): the floofs go in a layer of their own there. */
    val on: Boolean by lazy { hyprland || niri }
    /** Which one, for the log: "hyprland", "niri", or "" (neither). */
    val kind: String by lazy { if (hyprland) "hyprland" else if (niri) "niri" else "" }

    /** One question ("j/clients", "dispatch ..."); the answer, or null if Hyprland didn't answer in time. */
    fun ask(cmd: String, timeoutMs: Long = 400): String? {
        if (niri) return Niri.ask(cmd, timeoutMs)
        val d = dir ?: return null
        return runCatching {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
                ch.configureBlocking(false)
                Selector.open().use { sel ->
                    val end = System.currentTimeMillis() + timeoutMs
                    // (a Hyprland too busy to take the call, its queue full: given up on in time, like a slow answer)
                    if (!ch.connect(UnixDomainSocketAddress.of(File(d, ".socket.sock").toPath()))) {
                        ch.register(sel, SelectionKey.OP_CONNECT)
                        while (!ch.finishConnect()) {
                            val left = end - System.currentTimeMillis()
                            if (left <= 0) return@runCatching null
                            sel.select(left); sel.selectedKeys().clear()
                        }
                    }
                    val out = ByteBuffer.wrap(cmd.toByteArray())
                    ch.register(sel, SelectionKey.OP_WRITE)
                    while (out.hasRemaining()) {
                        val left = end - System.currentTimeMillis()
                        if (left <= 0) return@runCatching null
                        sel.select(left); sel.selectedKeys().clear()
                        ch.write(out)
                    }
                    ch.register(sel, SelectionKey.OP_READ)
                    val got = ByteArrayOutputStream()
                    val buf = ByteBuffer.allocate(64 * 1024)
                    while (true) {
                        val left = end - System.currentTimeMillis()
                        if (left <= 0) return@runCatching null
                        if (sel.select(left) == 0) continue
                        sel.selectedKeys().clear()
                        val n = ch.read(buf)
                        if (n < 0) break
                        got.write(buf.array(), 0, buf.position()); buf.clear()
                        if (got.size() > 8 shl 20) break
                    }
                    got.toString(Charsets.UTF_8)
                }
            }
        }.onFailure { if (!saidFail) { saidFail = true; Log.w("hyprland: no answer to $cmd: $it") } }.getOrNull()
    }
    private var saidFail = false

    fun array(what: String): JSONArray? = ask("j/$what")?.trim()?.takeIf { it.startsWith("[") }?.let { runCatching { JSONArray(it) }.getOrNull() }
    fun obj(what: String): JSONObject? = ask("j/$what")?.trim()?.takeIf { it.startsWith("{") }?.let { runCatching { JSONObject(it) }.getOrNull() }

    /** Runs one of Hyprland's commands ("setfloating address:0x..."): true when it said ok. */
    fun dispatch(args: String): Boolean = ask("dispatch $args")?.trim() == "ok"

    /** What happened ("openwindow", "closelayer"...) and its details, as Hyprland announces it. */
    @Volatile var onEvent: ((String, String) -> Unit)? = null
    @Volatile private var listening = false

    /** Hears Hyprland's announcements from now on (a thread of its own; it reconnects if Hyprland restarts). */
    fun listen() {
        if (niri) { Niri.listen { e, data -> onEvent?.invoke(e, data) }; return }
        val d = dir ?: return
        if (listening) return
        listening = true
        thread(name = "floofs-hypr", isDaemon = true) {
            var said = false
            while (true) {
                runCatching {
                    SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
                        ch.connect(UnixDomainSocketAddress.of(File(d, ".socket2.sock").toPath()))
                        if (!said) { said = true; Log.w("hyprland: listening") }
                        val r = Channels.newReader(ch, Charsets.UTF_8).buffered()
                        while (true) {
                            val line = r.readLine() ?: break
                            val i = line.indexOf(">>")
                            if (i > 0) runCatching { onEvent?.invoke(line.substring(0, i), line.substring(i + 2)) }
                        }
                    }
                }
                Thread.sleep(2000)
            }
        }
    }
}
