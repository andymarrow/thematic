package app.thematic.desktop

import java.io.File

/**
 * Opening at login: a small launch agent that opens the app when the person logs in (on Linux, an entry in the
 * desktop's autostart folder, which every Linux desktop reads).
 */
object LoginItem {
    private val plist get() = File(System.getProperty("user.home"), "Library/LaunchAgents/app.thematic.mac.plist")
    private val autostart get() = File(System.getenv("XDG_CONFIG_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.config"), "autostart/app.thematic.floofs.desktop")

    private fun bundle(): String? = ProcessHandle.current().info().command().orElse(null)
        ?.let { c -> c.indexOf(".app/").takeIf { it > 0 }?.let { c.substring(0, it + 4) } }

    fun on(): Boolean = if (isWindows) WinScreen.opensAtSignIn() else if (isLinux) realLinux && autostart.exists() else isMac && plist.exists()

    fun set(on: Boolean) {
        if (isWindows) { WinScreen.openAtSignIn(on); return }
        if (isLinux) { linux(on); return }
        if (!isMac) return
        runCatching {
            if (!on) { plist.delete(); return }
            val app = bundle() ?: "/Applications/Floofs.app"
            plist.parentFile.mkdirs()
            plist.writeText(
                """
                <?xml version="1.0" encoding="UTF-8"?>
                <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
                <plist version="1.0">
                <dict>
                  <key>Label</key><string>app.thematic.mac</string>
                  <key>ProgramArguments</key><array><string>/usr/bin/open</string><string>-a</string><string>$app</string></array>
                  <key>RunAtLoad</key><true/>
                </dict>
                </plist>
                """.trimIndent() + "\n",
            )
        }.onFailure { Log.w("login item: $it") }
    }

    private fun linux(on: Boolean) {
        if (!realLinux) return
        runCatching {
            if (!on) { autostart.delete(); return }
            val exe = LinuxDesk.launcher() ?: run { Log.w("login item: don't know where Floofs is"); return }
            autostart.parentFile.mkdirs()
            autostart.writeText(
                """
                [Desktop Entry]
                Type=Application
                Name=Floofs
                Comment=Tiny animals that live on your desktop
                Exec="${exe.replace("\"", "\\\"")}" --login
                TryExec=$exe
                Icon=app.thematic.floofs
                Terminal=false
                X-GNOME-Autostart-enabled=true
                """.trimIndent() + "\n",
            )
        }.onFailure { Log.w("login item: $it") }
    }
}
