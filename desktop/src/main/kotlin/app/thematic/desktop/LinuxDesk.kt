package app.thematic.desktop

import java.io.File
import kotlin.concurrent.thread

/**
 * Floofs' place on a Linux desktop: its icon in the panel's tray (with the panel's own menu), its entry in the app
 * menu and floofs:// links from the browser, the note when its window closes, and knowing when the screen is
 * locked. Everything through the desktop's message bus ([Bus]), the way Linux apps do it; a desktop without a tray
 * (GNOME without its tray extension) just has no icon, and opening Floofs from the app menu brings the window back.
 */
object LinuxDesk {
    private const val ITEM = "/StatusNotifierItem"
    private const val MENU = "/MenuBar"
    private const val WATCHER = "org.kde.StatusNotifierWatcher"

    private var bus: Bus? = null
    private var itemName: String? = null
    @Volatile private var lines: () -> List<Any?> = { emptyList() }
    private var onOpen: () -> Unit = {}
    private var revision = 1
    @Volatile private var shown = false
    @Volatile private var state = "not started"

    /** The screen is locked or the screen saver is on (the desktop said so): the floofs hide. */
    @Volatile var locked = false
        private set

    fun trayState(): String = state

    /** At start: the links from the browser and the app menu entry (for the one-file download), and the lock. */
    fun install() {
        if (!realLinux) return
        thread(name = "floofs-desk", isDaemon = true) {
            runCatching { links() }.onFailure { Log.w("linux links: $it") }
            runCatching { watchLock() }.onFailure { Log.w("linux lock: $it") }
        }
    }

    // ---------------------------------------------------------------- the tray

    /** Puts the icon in the panel's tray; its menu shows [lines] (from [trayLines]). */
    fun tray(lines: () -> List<Any?>, onOpen: () -> Unit) {
        this.lines = lines; this.onOpen = onOpen
        if (!realLinux) return
        thread(name = "floofs-tray", isDaemon = true) { runCatching { showTray() }.onFailure { state = "failed: $it"; Log.w("tray: $it") } }
    }

    /** The menu's lines changed (a tick, "Hide" and "Bring them back"): the panel reads them again. */
    fun trayChanged() {
        val b = bus ?: return
        if (!shown) return
        revision++
        b.emit(MENU, "com.canonical.dbusmenu", "LayoutUpdated", "ui", revision, 0)
    }

    fun untray() {
        val b = bus ?: return
        if (!shown) return
        shown = false
        b.unexport(ITEM); b.unexport(MENU)
        itemName?.let { b.release(it) }
    }

    private fun showTray() {
        val b = Bus.session() ?: run { state = "no session bus"; return }
        bus = b
        b.export(ITEM, ::item)
        b.export(MENU, ::menu)
        val name = "org.kde.StatusNotifierItem-${ProcessHandle.current().pid()}-1"
        if (b.own(name)) itemName = name
        // the panel can restart (or start after Floofs): say hello again whenever its tray comes back
        b.listen("type='signal',sender='org.freedesktop.DBus',interface='org.freedesktop.DBus',member='NameOwnerChanged',arg0='$WATCHER'") { m ->
            if (m.member == "NameOwnerChanged" && m.body.getOrNull(0) == WATCHER && (m.body.getOrNull(2) as? String).orEmpty().isNotEmpty()) register(b)
        }
        register(b)
    }

    private fun register(b: Bus) {
        if (!b.hasOwner(WATCHER)) { state = "no tray on this panel"; shown = false; visible.value = false; return }
        val r = b.call(WATCHER, "/StatusNotifierWatcher", WATCHER, "RegisterStatusNotifierItem", "s", itemName ?: b.name)
        shown = r != null
        val host = b.property(WATCHER, "/StatusNotifierWatcher", WATCHER, "IsStatusNotifierHostRegistered") == true
        visible.value = shown && host
        state = if (shown) "in the tray${if (host) "" else " (no panel showing it yet)"}" else "the tray said no"
        Log.w("tray: $state")
    }

    /** The tray icon's own properties and what a click does. */
    private fun item(m: Bus.Msg): Bus.Answer? {
        val props = mapOf(
            "Category" to Bus.Variant("s", "ApplicationStatus"),
            "Id" to Bus.Variant("s", "floofs"),
            "Title" to Bus.Variant("s", "Floofs"),
            "Status" to Bus.Variant("s", "Active"),
            "WindowId" to Bus.Variant("i", 0),
            "IconName" to Bus.Variant("s", ""),
            "IconPixmap" to Bus.Variant("a(iiay)", pixmaps),
            "OverlayIconName" to Bus.Variant("s", ""),
            "OverlayIconPixmap" to Bus.Variant("a(iiay)", emptyList<Any>()),
            "AttentionIconName" to Bus.Variant("s", ""),
            "AttentionIconPixmap" to Bus.Variant("a(iiay)", emptyList<Any>()),
            "AttentionMovieName" to Bus.Variant("s", ""),
            "IconThemePath" to Bus.Variant("s", ""),
            "ToolTip" to Bus.Variant("(sa(iiay)ss)", listOf("", emptyList<Any>(), "Floofs", "")),
            "ItemIsMenu" to Bus.Variant("b", false),
            "Menu" to Bus.Variant("o", Bus.Path(MENU)),
        )
        return when (m.member) {
            "Get" -> props[m.body.getOrNull(1)]?.let { Bus.Answer("v", listOf(it)) } ?: Bus.Answer("", emptyList(), "org.freedesktop.DBus.Error.UnknownProperty")
            "GetAll" -> Bus.Answer("a{sv}", listOf(props))
            "Activate", "SecondaryActivate" -> { javax.swing.SwingUtilities.invokeLater { onOpen() }; Bus.Answer("", emptyList()) }
            "ContextMenu", "Scroll" -> Bus.Answer("", emptyList())
            "Introspect" -> Bus.Answer("s", listOf(ITEM_XML))
            else -> null
        }
    }

    /** The panel's menu for the icon (com.canonical.dbusmenu): the same lines as on Windows, drawn by the panel. */
    private fun menu(m: Bus.Msg): Bus.Answer? {
        val ls = runCatching { lines() }.getOrDefault(emptyList())
        fun props(i: Int): Map<String, Bus.Variant> {
            val l = ls.getOrNull(i - 1)
            if (l == null) return mapOf("type" to Bus.Variant("s", "separator"))
            val line = l as Line
            val p = LinkedHashMap<String, Bus.Variant>()
            // a single underscore marks a shortcut letter in menus: none here
            p["label"] = Bus.Variant("s", line.label.replace("_", "__"))
            p["enabled"] = Bus.Variant("b", true)
            p["visible"] = Bus.Variant("b", true)
            line.ticked?.let { t -> p["toggle-type"] = Bus.Variant("s", "checkmark"); p["toggle-state"] = Bus.Variant("i", if (t) 1 else 0) }
            return p
        }
        fun node(i: Int): List<Any?> = listOf(i, props(i), emptyList<Any>())
        val root = listOf(0, mapOf("children-display" to Bus.Variant("s", "submenu")), (1..ls.size).map { Bus.Variant("(ia{sv}av)", node(it)) })
        return when (m.member) {
            "GetLayout" -> {
                val parent = (m.body.getOrNull(0) as? Number)?.toInt() ?: 0
                Bus.Answer("u(ia{sv}av)", listOf(revision, if (parent == 0) root else node(parent)))
            }
            "GetGroupProperties" -> {
                val ids = (m.body.getOrNull(0) as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }.orEmpty()
                val pick = if (ids.isEmpty()) (1..ls.size).toList() else ids
                Bus.Answer("a(ia{sv})", listOf(pick.filter { it in 1..ls.size }.map { listOf(it, props(it)) }))
            }
            "GetProperty" -> {
                val id = (m.body.getOrNull(0) as? Number)?.toInt() ?: 0
                val v = props(id)[m.body.getOrNull(1) as? String] ?: Bus.Variant("s", "")
                Bus.Answer("v", listOf(v))
            }
            "Event" -> {
                val id = (m.body.getOrNull(0) as? Number)?.toInt() ?: 0
                if (m.body.getOrNull(1) == "clicked") click(ls, id)
                Bus.Answer("", emptyList())
            }
            "EventGroup" -> {
                for (e in (m.body.getOrNull(0) as? List<*>).orEmpty()) {
                    val l = e as? List<*> ?: continue
                    if (l.getOrNull(1) == "clicked") click(ls, (l[0] as Number).toInt())
                }
                Bus.Answer("ai", listOf(emptyList<Int>()))
            }
            "AboutToShow" -> Bus.Answer("b", listOf(false))
            "AboutToShowGroup" -> Bus.Answer("aiai", listOf(emptyList<Int>(), emptyList<Int>()))
            "Get" -> menuProps[m.body.getOrNull(1)]?.let { Bus.Answer("v", listOf(it)) } ?: Bus.Answer("", emptyList(), "org.freedesktop.DBus.Error.UnknownProperty")
            "GetAll" -> Bus.Answer("a{sv}", listOf(menuProps))
            "Introspect" -> Bus.Answer("s", listOf(MENU_XML))
            else -> null
        }
    }

    private val menuProps = mapOf(
        "Version" to Bus.Variant("u", 3), "TextDirection" to Bus.Variant("s", "ltr"),
        "Status" to Bus.Variant("s", "normal"), "IconThemePath" to Bus.Variant("as", emptyList<String>()),
    )

    private fun click(ls: List<Any?>, id: Int) {
        val l = ls.getOrNull(id - 1) as? Line ?: return
        javax.swing.SwingUtilities.invokeLater { runCatching { l.act() }.onFailure { Log.w("tray menu: $it") } }
    }

    /** The icon at the sizes panels ask for, as the tray wants it: ARGB, most significant byte first. */
    private val pixmaps: List<List<Any?>> by lazy {
        runCatching {
            val img = javax.imageio.ImageIO.read(LinuxDesk::class.java.getResourceAsStream("/Floofs-win.png")!!)
            listOf(22, 32, 48, 64).map { s ->
                val small = java.awt.image.BufferedImage(s, s, java.awt.image.BufferedImage.TYPE_INT_ARGB)
                val g = small.createGraphics()
                g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC)
                g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY)
                g.drawImage(img, 0, 0, s, s, null); g.dispose()
                val out = java.nio.ByteBuffer.allocate(s * s * 4)
                for (y in 0 until s) for (x in 0 until s) out.putInt(small.getRGB(x, y))
                listOf(s, s, out.array())
            }
        }.onFailure { Log.w("tray picture: $it") }.getOrDefault(emptyList())
    }

    // ---------------------------------------------------------------- notes

    /**
     * The app's window was drawn by [api]: when the screen's graphics couldn't draw it (no working OpenGL, as in many
     * virtual machines), the next windows are drawn the way that worked straight away; every failed try at OpenGL
     * keeps tens of megabytes that never come back.
     */
    fun drawnBy(api: org.jetbrains.skiko.GraphicsApi) {
        // (drawn on the processor, the little scenes in the window step only as often as they need to)
        app.thematic.ui.PreviewClock.spare = api != org.jetbrains.skiko.GraphicsApi.OPENGL
        if (api == org.jetbrains.skiko.GraphicsApi.OPENGL || System.getProperty("skiko.renderApi") != null) return
        System.setProperty("skiko.renderApi", api.name)
        Log.w("window drawn by $api: the next ones too")
    }

    /** The app's window closed: what it used is handed back to the system once it's gone. */
    fun closed() {
        thread(isDaemon = true, name = "floofs-trim") {
            Thread.sleep(3000)
            System.gc()
            runCatching { X.c.malloc_trim(com.sun.jna.NativeLong(0)) }
        }
    }

    /** The first time the window closes: a note saying the floofs are still out, and how to come back. */
    fun firstClose() {
        // (only once there are floofs out to be "still out")
        if (!Floofs.life.anyOut || !MacPrefs.once("closed_note")) return
        val where = if (shown) "Click Floofs in your panel, or open Floofs from your apps." else "Open Floofs from your apps any time."
        thread(isDaemon = true) { notify("Your floofs are still out", where) }
    }

    /** A desktop notification (the desktop shows it its own way). */
    fun notify(title: String, body: String) {
        val b = Bus.session() ?: return
        b.call(
            "org.freedesktop.Notifications", "/org/freedesktop/Notifications", "org.freedesktop.Notifications", "Notify",
            "susssasa{sv}i", "Floofs", 0, iconFile()?.absolutePath ?: "", title, body, emptyList<String>(), emptyMap<String, Bus.Variant>(), 6000,
        )
    }

    // ---------------------------------------------------------------- the locked screen

    private fun watchLock() {
        val b = Bus.session() ?: return
        // each desktop's screen saver says when it starts and stops (GNOME, KDE and most others; Cinnamon; MATE; Xfce)
        val ifaces = listOf("org.freedesktop.ScreenSaver", "org.gnome.ScreenSaver", "org.cinnamon.ScreenSaver", "org.mate.ScreenSaver", "org.xfce.ScreenSaver")
        for (i in ifaces) b.listen("type='signal',interface='$i',member='ActiveChanged'") { m ->
            if (m.iface == i && m.member == "ActiveChanged") {
                val on = m.body.firstOrNull() == true
                if (on != locked) { locked = on; Log.w(if (on) "screen locked: floofs hide" else "screen unlocked"); LinuxStage.onPress?.invoke() }
            }
        }
    }

    // ---------------------------------------------------------------- the app menu and links

    /** The app's icon file (for notifications and the menu entry), copied out of the app once. */
    private fun iconFile(): File? = runCatching {
        val f = File(dataHome(), "icons/hicolor/256x256/apps/app.thematic.floofs.png")
        if (!f.exists()) {
            f.parentFile.mkdirs()
            LinuxDesk::class.java.getResourceAsStream("/Floofs-win.png")!!.use { i -> f.outputStream().use { i.copyTo(it) } }
        }
        f
    }.getOrNull()

    /**
     * The one-file download (an AppImage) installs nothing by itself: the first time it runs, it puts Floofs in the
     * app menu and makes it the one that opens floofs:// links (back from signing in or paying), as an installed
     * app would be. Moved somewhere else, it says where it is now the next time it runs. The packages (.deb, .rpm)
     * do this when they're installed.
     */
    /**
     * A program's path for a menu entry's Exec line: as it is, or quoted when it has a space or another character
     * the line treats specially (a plain path keeps working with the simplest link openers, which don't unquote).
     */
    fun execPath(path: String): String {
        if (path.none { it in " \t\n\"'\\><~|&;$*?#()`" }) return path
        val inner = path.replace("\\", "\\\\").replace("\"", "\\\"").replace("`", "\\`").replace("$", "\\$")
        // (the entry's own escaping doubles every backslash once more)
        return "\"" + inner.replace("\\", "\\\\") + "\""
    }

    /**
     * The one-file download's path for an Exec line without quotes: as it is, or a link to it in Floofs' own folder
     * when its name has a space (a browser's second download is "Floofs (1).AppImage"): the simplest link openers
     * can't run a quoted Exec, and the paid "unlocked" link would go nowhere.
     */
    fun plainPath(image: String): String {
        if (execPath(image) == image) return image
        return runCatching {
            val link = File(dataHome(), "floofs/Floofs.AppImage")
            if (execPath(link.absolutePath) != link.absolutePath) return image
            link.parentFile.mkdirs()
            val at = link.toPath()
            val to = java.nio.file.Paths.get(image)
            if (!(java.nio.file.Files.isSymbolicLink(at) && java.nio.file.Files.readSymbolicLink(at) == to)) {
                java.nio.file.Files.deleteIfExists(at)
                java.nio.file.Files.createSymbolicLink(at, to)
            }
            link.absolutePath
        }.getOrDefault(image)
    }

    private fun links() {
        val image = System.getenv("APPIMAGE")?.takeIf { it.endsWith(".AppImage", ignoreCase = true) || File(it).isFile }?.let { plainPath(it) } ?: return
        val apps = File(dataHome(), "applications").also { it.mkdirs() }
        val entry = File(apps, "app.thematic.floofs.desktop")
        val icon = iconFile()?.absolutePath ?: "app.thematic.floofs"
        val text = """
            [Desktop Entry]
            Type=Application
            Name=Floofs
            Comment=Tiny animals that live on your desktop
            Exec=${execPath(image)} %u
            Icon=$icon
            Terminal=false
            Categories=Game;Amusement;
            MimeType=x-scheme-handler/floofs;
            StartupWMClass=Floofs
        """.trimIndent() + "\n"
        if (entry.exists() && entry.readText() == text) return
        entry.writeText(text)
        run("update-desktop-database", apps.absolutePath)
        run("xdg-mime", "default", entry.name, "x-scheme-handler/floofs")
        Log.w("linux: app menu entry and links set up for $image")
    }

    /**
     * Opens a web or mail link in the person's own browser or mail app, the way their desktop does it (xdg-open,
     * then the desktops' own openers, then Java's). On a thread of its own: an opener can stay running while the
     * browser it started does. [failed]: nothing could open it.
     */
    fun openLink(u: String, failed: () -> Unit) {
        thread(isDaemon = true, name = "floofs-open") {
            for (cmd in listOf(listOf("xdg-open", u), listOf("gio", "open", u), listOf("kde-open", u), listOf("kde-open5", u), listOf("exo-open", u))) {
                val p = runCatching {
                    ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).also { b ->
                        // (the browser gets the desktop's own setting, not anything pointing into Floofs' own files)
                        val e = b.environment()
                        for (k in listOf("LD_LIBRARY_PATH", "LD_PRELOAD")) if (e[k]?.let { "floofs" in it.lowercase() || System.getenv("APPDIR")?.let { d -> d in it } == true } == true) e.remove(k)
                    }.start()
                }.getOrNull() ?: continue
                // (a quick "no" means it had nothing to open it with: the next one; still busy, or done: it's open)
                if (p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS) && p.exitValue() != 0) continue
                Log.w("linux: link opened by ${cmd[0]}")
                return@thread
            }
            val ok = runCatching {
                val d = java.awt.Desktop.getDesktop()
                if (u.startsWith("mailto:") && d.isSupported(java.awt.Desktop.Action.MAIL)) { d.mail(java.net.URI(u)); true }
                else if (d.isSupported(java.awt.Desktop.Action.BROWSE)) { d.browse(java.net.URI(u)); true } else false
            }.getOrDefault(false)
            if (!ok) { Log.w("linux: no way to open a link here"); failed() }
        }
    }

    /** The person's own folder for apps' shared things (~/.local/share, or wherever XDG_DATA_HOME says). */
    fun dataHome(): File = File(System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: (System.getProperty("user.home") + "/.local/share"))

    /** Is Floofs' icon in a tray on this panel (where its menu can quit Floofs)? */
    /** A panel shows the tray icon right now (Compose state: Settings offers Quit when it doesn't). */
    private val visible = androidx.compose.runtime.mutableStateOf(false)
    val inTray: Boolean get() = visible.value

    /** Quits Floofs the same way the tray's Quit does (set by Main). */
    @Volatile var quit: () -> Unit = { untray(); LinuxHelpers.stop(); kotlin.system.exitProcess(0) }

    /** Where Floofs is started from, for opening at log in: the one-file download, or the installed app. */
    fun launcher(): String? = System.getenv("APPIMAGE")?.takeIf { File(it).isFile }?.let { plainPath(it) }
        ?: ProcessHandle.current().info().command().orElse(null)?.takeIf { !it.endsWith("/java") && File(it).canExecute() }

    private fun run(vararg cmd: String) {
        runCatching { ProcessBuilder(*cmd).redirectErrorStream(true).start().also { it.inputStream.readAllBytes(); it.waitFor() } }
    }

    private const val ITEM_XML = """<!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN" "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
<node>
  <interface name="org.kde.StatusNotifierItem">
    <property name="Category" type="s" access="read"/>
    <property name="Id" type="s" access="read"/>
    <property name="Title" type="s" access="read"/>
    <property name="Status" type="s" access="read"/>
    <property name="WindowId" type="i" access="read"/>
    <property name="IconName" type="s" access="read"/>
    <property name="IconPixmap" type="a(iiay)" access="read"/>
    <property name="OverlayIconName" type="s" access="read"/>
    <property name="OverlayIconPixmap" type="a(iiay)" access="read"/>
    <property name="AttentionIconName" type="s" access="read"/>
    <property name="AttentionIconPixmap" type="a(iiay)" access="read"/>
    <property name="AttentionMovieName" type="s" access="read"/>
    <property name="IconThemePath" type="s" access="read"/>
    <property name="ToolTip" type="(sa(iiay)ss)" access="read"/>
    <property name="ItemIsMenu" type="b" access="read"/>
    <property name="Menu" type="o" access="read"/>
    <method name="ContextMenu"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
    <method name="Activate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
    <method name="SecondaryActivate"><arg name="x" type="i" direction="in"/><arg name="y" type="i" direction="in"/></method>
    <method name="Scroll"><arg name="delta" type="i" direction="in"/><arg name="orientation" type="s" direction="in"/></method>
    <signal name="NewTitle"/>
    <signal name="NewIcon"/>
    <signal name="NewAttentionIcon"/>
    <signal name="NewOverlayIcon"/>
    <signal name="NewToolTip"/>
    <signal name="NewStatus"><arg name="status" type="s"/></signal>
  </interface>
  <interface name="org.freedesktop.DBus.Properties">
    <method name="Get"><arg name="interface" type="s" direction="in"/><arg name="name" type="s" direction="in"/><arg name="value" type="v" direction="out"/></method>
    <method name="GetAll"><arg name="interface" type="s" direction="in"/><arg name="props" type="a{sv}" direction="out"/></method>
  </interface>
  <interface name="org.freedesktop.DBus.Introspectable">
    <method name="Introspect"><arg name="xml" type="s" direction="out"/></method>
  </interface>
</node>"""

    private const val MENU_XML = """<!DOCTYPE node PUBLIC "-//freedesktop//DTD D-BUS Object Introspection 1.0//EN" "http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd">
<node>
  <interface name="com.canonical.dbusmenu">
    <property name="Version" type="u" access="read"/>
    <property name="TextDirection" type="s" access="read"/>
    <property name="Status" type="s" access="read"/>
    <property name="IconThemePath" type="as" access="read"/>
    <method name="GetLayout"><arg type="i" name="parentId" direction="in"/><arg type="i" name="recursionDepth" direction="in"/><arg type="as" name="propertyNames" direction="in"/><arg type="u" name="revision" direction="out"/><arg type="(ia{sv}av)" name="layout" direction="out"/></method>
    <method name="GetGroupProperties"><arg type="ai" name="ids" direction="in"/><arg type="as" name="propertyNames" direction="in"/><arg type="a(ia{sv})" name="properties" direction="out"/></method>
    <method name="GetProperty"><arg type="i" name="id" direction="in"/><arg type="s" name="name" direction="in"/><arg type="v" name="value" direction="out"/></method>
    <method name="Event"><arg type="i" name="id" direction="in"/><arg type="s" name="eventId" direction="in"/><arg type="v" name="data" direction="in"/><arg type="u" name="timestamp" direction="in"/></method>
    <method name="EventGroup"><arg type="a(isvu)" name="events" direction="in"/><arg type="ai" name="idErrors" direction="out"/></method>
    <method name="AboutToShow"><arg type="i" name="id" direction="in"/><arg type="b" name="needUpdate" direction="out"/></method>
    <method name="AboutToShowGroup"><arg type="ai" name="ids" direction="in"/><arg type="ai" name="updatesNeeded" direction="out"/><arg type="ai" name="idErrors" direction="out"/></method>
    <signal name="ItemsPropertiesUpdated"><arg type="a(ia{sv})" name="updatedProps"/><arg type="a(ias)" name="removedProps"/></signal>
    <signal name="LayoutUpdated"><arg type="u" name="revision"/><arg type="i" name="parent"/></signal>
    <signal name="ItemActivationRequested"><arg type="i" name="id"/><arg type="u" name="timestamp"/></signal>
  </interface>
  <interface name="org.freedesktop.DBus.Properties">
    <method name="Get"><arg name="interface" type="s" direction="in"/><arg name="name" type="s" direction="in"/><arg name="value" type="v" direction="out"/></method>
    <method name="GetAll"><arg name="interface" type="s" direction="in"/><arg name="props" type="a{sv}" direction="out"/></method>
  </interface>
  <interface name="org.freedesktop.DBus.Introspectable">
    <method name="Introspect"><arg name="xml" type="s" direction="out"/></method>
  </interface>
</node>"""
}
