package app.thematic.desktop

import com.sun.jna.Callback
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.util.concurrent.ConcurrentHashMap

/**
 * The few parts of the system's Wayland library (libwayland-client) Floofs needs to draw its floofs in a layer of
 * their own on desktops that offer one (Hyprland, sway and the others built the same way), the way their bars and
 * notifications are drawn.
 */
internal interface WlLib : Library {
    fun wl_display_connect(name: String?): Pointer?
    fun wl_display_disconnect(display: Pointer)
    fun wl_display_get_fd(display: Pointer): Int
    fun wl_display_roundtrip(display: Pointer): Int
    fun wl_display_dispatch_pending(display: Pointer): Int
    fun wl_display_prepare_read(display: Pointer): Int
    fun wl_display_read_events(display: Pointer): Int
    fun wl_display_cancel_read(display: Pointer)
    fun wl_display_flush(display: Pointer): Int
    fun wl_display_get_error(display: Pointer): Int
    fun wl_proxy_marshal_array_constructor_versioned(proxy: Pointer, opcode: Int, args: Pointer?, iface: Pointer?, version: Int): Pointer?
    fun wl_proxy_marshal_array(proxy: Pointer, opcode: Int, args: Pointer?)
    fun wl_proxy_add_dispatcher(proxy: Pointer, f: WlDispatcher, data: Pointer?, user: Pointer?): Int
    fun wl_proxy_destroy(proxy: Pointer)
    fun wl_proxy_get_version(proxy: Pointer): Int
}

/** Called by the library for every event an object of ours receives. */
internal interface WlDispatcher : Callback {
    fun invoke(impl: Pointer?, target: Pointer?, opcode: Int, msg: Pointer?, args: Pointer?): Int
}

/** The C library calls the floofs' layer needs: shared memory for its pixels, and waiting on the connection. */
internal interface WlC : Library {
    fun memfd_create(name: String, flags: Int): Int
    fun ftruncate(fd: Int, length: Long): Int
    fun mmap(addr: Pointer?, length: Long, prot: Int, flags: Int, fd: Int, offset: Long): Pointer?
    fun munmap(addr: Pointer, length: Long): Int
    fun close(fd: Int): Int
    fun poll(fds: Pointer, n: Long, timeout: Int): Int
    fun pipe(fds: IntArray): Int
    fun read(fd: Int, buf: ByteArray, n: Long): Long
    fun write(fd: Int, buf: ByteArray, n: Long): Long
    fun memcpy(dst: Pointer, src: Pointer, n: Long): Pointer?
}

internal object Wl {
    val lib: WlLib? = runCatching { Native.load("wayland-client", WlLib::class.java) }.getOrNull()
    val c: WlC? = runCatching { Native.load("c", WlC::class.java) }.getOrNull()
    private val native: NativeLibrary? = runCatching { NativeLibrary.getInstance("wayland-client") }.getOrNull()

    /** Native memory the interfaces below point into: kept for as long as the app runs. */
    private val keep = ArrayList<Any>()

    private fun cstr(s: String): Memory = Memory(s.toByteArray().size + 1L).also { it.setString(0, s, "UTF-8"); keep += it }

    /** One of the library's own interfaces (wl_compositor, wl_surface...). */
    fun core(name: String): Pointer? = runCatching { native?.getGlobalVariableAddress("${name}_interface") }.getOrNull()

    /** The newest version of an interface the library knows (an older library knows fewer events). */
    fun versionOf(iface: Pointer): Int = iface.getInt(8)

    /** A request or event: its name, its argument letters ("no?ous"), and the interface of each object argument. */
    class Msg(val name: String, val sig: String, vararg val types: Pointer?)

    /** Room for an interface, filled in later with [fill] (interfaces point at each other). */
    fun newInterface(): Memory = Memory(40).also { it.clear(); keep += it }

    fun fill(at: Memory, name: String, version: Int, methods: List<Msg>, events: List<Msg>) {
        at.setPointer(0, cstr(name))
        at.setInt(8, version)
        at.setInt(12, methods.size)
        at.setPointer(16, messages(methods))
        at.setInt(24, events.size)
        at.setPointer(32, messages(events))
    }

    private fun messages(ms: List<Msg>): Pointer? {
        if (ms.isEmpty()) return null
        val a = Memory(24L * ms.size).also { keep += it }
        for ((i, m) in ms.withIndex()) {
            val n = m.sig.count { it != '?' && !it.isDigit() }
            val types = Memory(8L * maxOf(1, n)).also { it.clear(); keep += it }
            for (j in 0 until n) types.setPointer(8L * j, m.types.getOrNull(j))
            a.setPointer(24L * i, cstr(m.name))
            a.setPointer(24L * i + 8, cstr(m.sig))
            a.setPointer(24L * i + 16, types)
        }
        return a
    }

    // ---------------------------------------------------------------- the interfaces the library doesn't have

    val layerShell = newInterface()
    val layerSurface = newInterface()
    val viewporter = newInterface()
    val viewport = newInterface()
    val fractionalManager = newInterface()
    val fractional = newInterface()
    val cursorManager = newInterface()
    val cursorDevice = newInterface()
    val wmBase = newInterface()
    val positioner = newInterface()
    val xdgSurface = newInterface()
    val xdgPopup = newInterface()

    /** False where the system has no Wayland library, or one too old to name its own interfaces. */
    val ready: Boolean = lib != null && c != null && runCatching {
        val surface = core("wl_surface")!!; val output = core("wl_output")!!; val pointer = core("wl_pointer")!!
        // zwlr_layer_shell_v1: a surface on one of the screen's layers (behind or in front of the windows)
        fill(layerShell, "zwlr_layer_shell_v1", 4, listOf(
            Msg("get_layer_surface", "no?ous", layerSurface, surface, output, null, null),
            Msg("destroy", "3"),
        ), emptyList())
        fill(layerSurface, "zwlr_layer_surface_v1", 4, listOf(
            Msg("set_size", "uu"), Msg("set_anchor", "u"), Msg("set_exclusive_zone", "i"), Msg("set_margin", "iiii"),
            Msg("set_keyboard_interactivity", "u"), Msg("get_popup", "o", null), Msg("ack_configure", "u"), Msg("destroy", ""),
            Msg("set_layer", "2u"),
        ), listOf(Msg("configure", "uuu"), Msg("closed", "")))
        // wp_viewporter: a buffer of any size shown at the surface's size (sharp drawing at 1.25x, 1.5x...)
        fill(viewporter, "wp_viewporter", 1, listOf(Msg("destroy", ""), Msg("get_viewport", "no", viewport, surface)), emptyList())
        fill(viewport, "wp_viewport", 1, listOf(Msg("destroy", ""), Msg("set_source", "ffff"), Msg("set_destination", "ii")), emptyList())
        // wp_fractional_scale_v1: the scale the screen would like the surface drawn at
        fill(fractionalManager, "wp_fractional_scale_manager_v1", 1,
            listOf(Msg("destroy", ""), Msg("get_fractional_scale", "no", fractional, surface)), emptyList())
        fill(fractional, "wp_fractional_scale_v1", 1, listOf(Msg("destroy", "")), listOf(Msg("preferred_scale", "u")))
        // wp_cursor_shape_v1: the ordinary arrow over a floof, without loading a cursor theme
        fill(cursorManager, "wp_cursor_shape_manager_v1", 1, listOf(
            Msg("destroy", ""), Msg("get_pointer", "no", cursorDevice, pointer), Msg("get_tablet_tool_v2", "no", cursorDevice, null),
        ), emptyList())
        fill(cursorDevice, "wp_cursor_shape_device_v1", 1, listOf(Msg("destroy", ""), Msg("set_shape", "uu")), emptyList())
        // xdg_shell, only its popups (niri): a popup is slid into the room the bars leave, and says where it ended up
        fill(wmBase, "xdg_wm_base", 1, listOf(
            Msg("destroy", ""), Msg("create_positioner", "n", positioner), Msg("get_xdg_surface", "no", xdgSurface, surface), Msg("pong", "u"),
        ), listOf(Msg("ping", "u")))
        fill(positioner, "xdg_positioner", 1, listOf(
            Msg("destroy", ""), Msg("set_size", "ii"), Msg("set_anchor_rect", "iiii"), Msg("set_anchor", "u"), Msg("set_gravity", "u"),
            Msg("set_constraint_adjustment", "u"), Msg("set_offset", "ii"),
        ), emptyList())
        fill(xdgSurface, "xdg_surface", 1, listOf(
            Msg("destroy", ""), Msg("get_toplevel", "n", null), Msg("get_popup", "n?oo", xdgPopup, xdgSurface, positioner),
            Msg("set_window_geometry", "iiii"), Msg("ack_configure", "u"),
        ), listOf(Msg("configure", "u")))
        fill(xdgPopup, "xdg_popup", 1, listOf(Msg("destroy", ""), Msg("grab", "ou", null, null)),
            listOf(Msg("configure", "iiii"), Msg("popup_done", "")))
        true
    }.onFailure { Log.w("wayland: $it") }.getOrDefault(false)

    // ---------------------------------------------------------------- requests and events

    /** Each thread's room for a request's arguments (requests are sent one at a time: it's reused). */
    private val argRoom = ThreadLocal.withInitial { Memory(8L * 8) }

    /** The arguments of one request, 8 bytes each: Int, Pointer, String or null (an absent object, a new one's slot). */
    fun args(vararg a: Any?): Memory? {
        if (a.isEmpty()) return null
        val m = if (a.size <= 8) argRoom.get() else Memory(8L * a.size)
        m.clear(8L * a.size)
        val strings = ArrayList<Memory>()
        for ((i, v) in a.withIndex()) when (v) {
            null -> m.setPointer(8L * i, null)
            is Int -> m.setInt(8L * i, v)
            is Pointer -> m.setPointer(8L * i, v)
            is String -> m.setPointer(8L * i, Memory(v.toByteArray().size + 1L).also { it.setString(0, v, "UTF-8"); strings += it })
            else -> error("argument $v")
        }
        // (the strings must live until the request is sent: they're kept with the arguments)
        argStrings.set(strings)
        return m
    }
    private val argStrings = ThreadLocal<List<Memory>>()

    /** A request that makes a new object of [iface]. */
    fun make(proxy: Pointer, opcode: Int, iface: Pointer, version: Int, vararg a: Any?): Pointer? =
        lib!!.wl_proxy_marshal_array_constructor_versioned(proxy, opcode, args(*a), iface, version)

    /** A request that makes nothing. */
    fun send(proxy: Pointer, opcode: Int, vararg a: Any?) = lib!!.wl_proxy_marshal_array(proxy, opcode, args(*a))

    /** A request that destroys the object, then forgets it here too. */
    fun destroy(proxy: Pointer?, opcode: Int) {
        proxy ?: return
        send(proxy, opcode)
        forget(proxy)
        lib!!.wl_proxy_destroy(proxy)
    }

    /** An object with no destroy request of its own (wl_output, wl_callback): just forgotten here. */
    fun drop(proxy: Pointer?) {
        proxy ?: return
        forget(proxy)
        lib!!.wl_proxy_destroy(proxy)
    }

    private val handlers = ConcurrentHashMap<Long, (Int, Pointer) -> Unit>()

    private val dispatcher = object : WlDispatcher {
        override fun invoke(impl: Pointer?, target: Pointer?, opcode: Int, msg: Pointer?, args: Pointer?): Int {
            if (target == null) return 0
            val h = handlers[Pointer.nativeValue(target)] ?: return 0
            runCatching { h(opcode, args ?: Pointer.NULL) }.onFailure { Log.w("wayland event $opcode: $it") }
            return 0
        }
    }

    /** Hears every event [proxy] gets: (opcode, arguments 8 bytes each). */
    fun listen(proxy: Pointer, h: (Int, Pointer) -> Unit) {
        handlers[Pointer.nativeValue(proxy)] = h
        lib!!.wl_proxy_add_dispatcher(proxy, dispatcher, null, null)
    }

    private fun forget(proxy: Pointer) { handlers.remove(Pointer.nativeValue(proxy)) }

    /** A connection ended: every object of it is gone. */
    fun forgetAll() = handlers.clear()

    fun int(args: Pointer, i: Int): Int = args.getInt(8L * i)
    fun ptr(args: Pointer, i: Int): Pointer? = args.getPointer(8L * i)
    fun str(args: Pointer, i: Int): String? = ptr(args, i)?.getString(0, "UTF-8")
    /** A Wayland fixed-point number. */
    fun fixed(args: Pointer, i: Int): Double = args.getInt(8L * i) / 256.0
}
