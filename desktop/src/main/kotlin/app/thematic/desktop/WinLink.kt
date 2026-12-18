package app.thematic.desktop

import java.io.File
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.channels.FileLock
import kotlin.concurrent.thread

/**
 * One Floofs at a time on Windows and Linux. Opening Floofs again (the Start menu or the app menu, a floofs:// link
 * from the browser after signing in or paying) starts a second copy: it finds the first through a lock file and a
 * port on this computer only, hands over the link (or just "show yourself"), and quits before showing anything.
 */
object WinLink {
    private val dir by lazy {
        val home = System.getProperty("user.home")
        when {
            realWindows -> File(System.getenv("LOCALAPPDATA") ?: home, "Floofs")
            // Linux: the session's own folder (only this person can open it; emptied when they log out)
            else -> System.getenv("XDG_RUNTIME_DIR")?.let { File(it) }?.takeIf { it.isDirectory }?.let { File(it, "floofs") }
                ?: File(android.content.Dirs.root, "run")
        }.also { it.mkdirs() }
    }
    private var lock: FileLock? = null
    /** Held for as long as Floofs runs: the installer looks for it to ask people to close Floofs before updating. */
    @Suppress("unused") private var mutex: com.sun.jna.platform.win32.WinNT.HANDLE? = null

    /** True when this is the only Floofs; false when another one took [args] and this copy should quit now. */
    fun claim(args: Array<String>, onArrive: (String?) -> Unit): Boolean {
        if (!realWindows && !realLinux) return true
        val held = runCatching { RandomAccessFile(File(dir, "running.lock"), "rw").channel.tryLock() }.getOrNull()
        if (held == null) {
            // the other copy is running: let it come to the front, pass the link along, then step aside
            if (realWindows) runCatching { User32s.lib.AllowSetForegroundWindow(-1) }
            runCatching {
                val port = File(dir, "running.port").readText().trim().toInt()
                Socket(InetAddress.getLoopbackAddress(), port).use { s ->
                    s.getOutputStream().bufferedWriter().use { it.write(args.firstOrNull() ?: "show"); it.newLine() }
                }
            }.onFailure { Log.w("second copy: couldn't reach the first: $it") }
            return false
        }
        lock = held
        if (realWindows) mutex = runCatching { com.sun.jna.platform.win32.Kernel32.INSTANCE.CreateMutex(null, false, "app.thematic.floofs") }.getOrNull()
        runCatching {
            val server = ServerSocket(0, 4, InetAddress.getLoopbackAddress())
            File(dir, "running.port").writeText(server.localPort.toString())
            thread(isDaemon = true, name = "floofs-links") {
                while (true) {
                    runCatching {
                        server.accept().use { s ->
                            val line = s.getInputStream().bufferedReader().readLine()?.trim().orEmpty()
                            onArrive(line.takeIf { it.startsWith("floofs:") })
                        }
                    }
                }
            }
        }.onFailure { Log.w("links: $it") }
        return true
    }
}
