package app.thematic.desktop

import com.sun.jna.Function
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.OleAuto
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WTypes
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The taskbar's buttons and the tray's clock, Wi-Fi and battery, read through Windows' UI Automation (the same thing
 * screen readers use; it needs no permission). docs/windows/brief.md has the sources for every number here.
 *
 * Everything runs on one background thread of its own (UI Automation asks for that), once every two seconds, as a
 * single request that brings back every element under the taskbar with the few things Floofs needs cached. Windows
 * 11's taskbar and Windows 10's are told apart by what's found, not by version number. Anything that fails leaves
 * the last good reading in place; nothing found means the floofs simply walk along the taskbar.
 */
object WinTaskbar {
    /** One taskbar app button or tray item, in physical pixels. */
    data class Item(val id: String, val name: String, val cls: String, val l: Int, val t: Int, val r: Int, val b: Int)

    /** What the last reading found: app buttons left to right, and the tray's clock, Wi-Fi, battery, notifications. */
    data class Reading(val buttons: List<Item>, val clock: Item?, val wifi: Item?, val battery: Item?, val notifs: Item?, val start: Item? = null)

    @Volatile var latest: Reading? = null
        private set

    private val worker = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "floofs-taskbar").apply { isDaemon = true } }
    private var uia: Pointer? = null
    private var started = false
    private var failures = 0

    fun start() {
        if (!realWindows || started) return
        started = true
        worker.execute { runCatching { Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_MULTITHREADED) } }
        worker.scheduleWithFixedDelay({ runCatching { read() }.onFailure { Log.w("taskbar read: $it") } }, 200, 2000, TimeUnit.MILLISECONDS)
    }

    // ---------------------------------------------------------------- raw COM

    private val CLSID8 = Guid.CLSID("{E22AD333-B25F-460C-83D0-0581107395C9}")
    private val CLSID = Guid.CLSID("{FF48DBA4-60EF-4201-AA87-54103EEF594E}")
    private val IID = Guid.IID("{30CBE57D-D9D0-452A-AB13-7AC5AC4825EE}")
    private val IID2 = Guid.IID("{34723AFF-0C9D-49D0-9896-7AB52DF8CD8A}")

    // vtable slots (IUnknown's three counted), checked against uiautomationclient.h
    private const val QUERY_INTERFACE = 0
    private const val RELEASE = 2
    private const val UIA_ELEMENT_FROM_HANDLE = 6
    private const val UIA_CREATE_CACHE_REQUEST = 20
    private const val UIA_CREATE_TRUE_CONDITION = 21
    private const val UIA2_PUT_CONNECTION_TIMEOUT = 61
    private const val UIA2_PUT_TRANSACTION_TIMEOUT = 63
    private const val EL_FIND_ALL_BUILD_CACHE = 8
    private const val EL_CACHED_CONTROL_TYPE = 53
    private const val EL_CACHED_NAME = 55
    private const val EL_CACHED_AUTOMATION_ID = 61
    private const val EL_CACHED_CLASS_NAME = 62
    private const val EL_CACHED_IS_OFFSCREEN = 70
    private const val EL_CACHED_BOUNDING_RECTANGLE = 75
    private const val ARR_LENGTH = 3
    private const val ARR_ELEMENT = 4
    private const val CR_ADD_PROPERTY = 3

    private const val TREE_DESCENDANTS = 4
    private const val P_BOUNDING_RECTANGLE = 30001
    private const val P_CONTROL_TYPE = 30003
    private const val P_NAME = 30005
    private const val P_AUTOMATION_ID = 30011
    private const val P_CLASS_NAME = 30012
    private const val P_IS_OFFSCREEN = 30022
    private const val T_BUTTON = 50000

    private fun call(obj: Pointer, slot: Int, vararg args: Any?): Int {
        val fn = Function.getFunction(obj.getPointer(0).getPointer(slot.toLong() * Native.POINTER_SIZE), Function.ALT_CONVENTION)
        return fn.invokeInt(arrayOf<Any?>(obj, *args))
    }

    private fun release(p: Pointer?) { if (p != null) runCatching { call(p, RELEASE) } }

    private fun bstr(obj: Pointer, slot: Int): String {
        val out = PointerByReference()
        if (call(obj, slot, out) != 0 || out.value == null) return ""
        val b = WTypes.BSTR(out.value)
        return try { b.value.orEmpty() } finally { OleAuto.INSTANCE.SysFreeString(b) }
    }

    private fun automation(): Pointer? {
        uia?.let { return it }
        val out = PointerByReference()
        var hr = Ole32.INSTANCE.CoCreateInstance(CLSID8, null, WTypes.CLSCTX_INPROC_SERVER, IID, out).toInt()
        if (hr != 0) hr = Ole32.INSTANCE.CoCreateInstance(CLSID, null, WTypes.CLSCTX_INPROC_SERVER, IID, out).toInt()
        if (hr != 0 || out.value == null) { Log.w("taskbar: no UI Automation (0x${Integer.toHexString(hr)})"); return null }
        val a = out.value
        // a reply within a second or the reading is skipped (the default wait is 20 seconds)
        runCatching {
            val two = PointerByReference()
            if (call(a, QUERY_INTERFACE, IID2.pointer, two) == 0 && two.value != null) {
                call(two.value, UIA2_PUT_CONNECTION_TIMEOUT, 1000)
                call(two.value, UIA2_PUT_TRANSACTION_TIMEOUT, 1000)
                release(two.value)
            }
        }
        uia = a
        Log.w("taskbar: UI Automation ready")
        return a
    }

    // ---------------------------------------------------------------- one reading

    private class Raw(val name: String, val id: String, val cls: String, val type: Int, val l: Int, val t: Int, val r: Int, val b: Int)

    private var readAt = 0L

    /** Read the taskbar again in a moment (apps opened or closed and Windows 11 slid its buttons, Start included). */
    fun soon() {
        if (!started) return
        runCatching { worker.schedule({ readAt = 0L; runCatching { read() }.onFailure { Log.w("taskbar read: $it") } }, 350, TimeUnit.MILLISECONDS) }
    }

    private fun read() {
        // reading the taskbar costs about a tenth of a second: every four seconds while someone's at the computer
        // (a new app's button gets its floof soon enough), every fifteen when nobody is
        val now = System.currentTimeMillis()
        if (now - readAt < (if (WinScreen.sinceInput() > 60.0) 15_000 else 3_900)) return
        readAt = now
        val t0 = System.nanoTime()
        try { readNow() } finally { WinCost.taskbar(System.nanoTime() - t0) }
    }

    private fun readNow() {
        val bar = User32.INSTANCE.FindWindow("Shell_TrayWnd", null) ?: return
        val a = automation() ?: return
        val root = PointerByReference()
        if (call(a, UIA_ELEMENT_FROM_HANDLE, bar.pointer, root) != 0 || root.value == null) { fail("taskbar element"); return }
        val cond = PointerByReference()
        val cache = PointerByReference()
        val arr = PointerByReference()
        val all = ArrayList<Raw>()
        try {
            if (call(a, UIA_CREATE_TRUE_CONDITION, cond) != 0) return
            if (call(a, UIA_CREATE_CACHE_REQUEST, cache) != 0) return
            for (p in intArrayOf(P_NAME, P_AUTOMATION_ID, P_CLASS_NAME, P_CONTROL_TYPE, P_BOUNDING_RECTANGLE, P_IS_OFFSCREEN)) call(cache.value, CR_ADD_PROPERTY, p)
            if (call(root.value, EL_FIND_ALL_BUILD_CACHE, TREE_DESCENDANTS, cond.value, cache.value, arr) != 0 || arr.value == null) { fail("find"); return }
            val n = IntByReference().also { call(arr.value, ARR_LENGTH, it) }.value
            for (i in 0 until n.coerceAtMost(400)) {
                val el = PointerByReference()
                if (call(arr.value, ARR_ELEMENT, i, el) != 0 || el.value == null) continue
                try {
                    val off = IntByReference().also { call(el.value, EL_CACHED_IS_OFFSCREEN, it) }.value
                    if (off != 0) continue
                    val rc = WinDef.RECT()
                    if (call(el.value, EL_CACHED_BOUNDING_RECTANGLE, rc) != 0) continue
                    rc.read()
                    if (rc.right - rc.left < 4 || rc.bottom - rc.top < 4) continue
                    val type = IntByReference().also { call(el.value, EL_CACHED_CONTROL_TYPE, it) }.value
                    all += Raw(bstr(el.value, EL_CACHED_NAME), bstr(el.value, EL_CACHED_AUTOMATION_ID), bstr(el.value, EL_CACHED_CLASS_NAME), type, rc.left, rc.top, rc.right, rc.bottom)
                } finally { release(el.value) }
            }
        } finally {
            release(arr.value); release(cache.value); release(cond.value); release(root.value)
        }
        val reading = classify(all)
        if (reading.buttons.isNotEmpty() || reading.clock != null || latest == null) {
            if (latest == null || failures > 0) Log.w("taskbar: ${reading.buttons.size} buttons, clock ${reading.clock != null}, wifi ${reading.wifi != null}, battery ${reading.battery != null}")
            latest = reading
        }
        failures = 0
    }

    private fun fail(what: String) {
        if (failures++ % 30 == 0) Log.w("taskbar: no $what")
        // the taskbar was restarted (Explorer crashed or updated): start again with a fresh connection
        if (failures % 5 == 0) { release(uia); uia = null }
    }

    private val timeRx = Regex("\\d{1,2}[:.\u2236]\\d{2}")

    private fun item(r: Raw) = Item(r.id.ifEmpty { r.name }, r.name, r.cls, r.l, r.t, r.r, r.b)

    private fun inside(r: Raw, h: WinDef.HWND?): Boolean {
        h ?: return false
        val w = WinDef.RECT()
        if (!User32.INSTANCE.GetWindowRect(h, w)) return false
        val cx = (r.l + r.r) / 2; val cy = (r.t + r.b) / 2
        return cx in w.left until w.right && cy in w.top until w.bottom
    }

    /** Sorts what was found into app buttons and the tray's clock, Wi-Fi, battery and notifications. */
    private fun classify(all: List<Raw>): Reading {
        val win11 = all.any { it.cls.startsWith("Taskbar.") }
        val bar = User32.INSTANCE.FindWindow("Shell_TrayWnd", null)
        val tray10 = bar?.let { User32.INSTANCE.FindWindowEx(it, null, "TrayNotifyWnd", null) }
        val list10 = bar?.let { User32.INSTANCE.FindWindowEx(it, null, "ReBarWindow32", null) }
            ?.let { User32.INSTANCE.FindWindowEx(it, null, "MSTaskSwWClass", null) }
            ?.let { User32.INSTANCE.FindWindowEx(it, null, "MSTaskListWClass", null) }
        val buttons = if (win11) all.filter { it.cls == "Taskbar.TaskListButtonAutomationPeer" }
        else all.filter { it.type == T_BUTTON && inside(it, list10) }
        val tray = if (win11) all.filter { it.cls.startsWith("SystemTray.") && it.id != "NotifyItemIcon" && !it.cls.contains("ShowDesktop") && !it.name.startsWith("Show hidden") }
        else all.filter { it.type == T_BUTTON && inside(it, tray10) }
        fun named(vararg words: String) = tray.firstOrNull { t -> words.any { t.name.lowercase().contains(it) } }
        var clock = tray.firstOrNull { timeRx.containsMatchIn(it.name) }
        var wifi = named("wi-fi", "wifi", "network", "internet", "ethernet", "wlan", "connected")
        var battery = named("batter", "charging", "remaining", "plugged")
        val notifs = named("notification")?.takeIf { it !== clock }
        // names in another language: the quick-settings button's parts in order (network, volume, battery)
        if (win11 && (wifi == null || battery == null)) {
            val omni = tray.filter { it.cls.contains("OmniButton") }.sortedBy { it.l }
            if (wifi == null) wifi = omni.firstOrNull()
            if (battery == null && omni.size >= 3) battery = omni.last()
        }
        // the Start button: first of the middle group on Windows 11, at the far left on Windows 10
        val start = all.firstOrNull { it.id == "StartButton" || it.cls == "Start" }
        // Windows 10's clock is a window of its own; else the widest tray item at the right-hand end
        if (clock == null && !win11) clock = tray.maxByOrNull { it.r }?.takeIf { it.r - it.l > 40 }
        return Reading(
            buttons.sortedBy { it.l }.map(::item),
            clock?.let(::item), wifi?.let(::item), battery?.let(::item), notifs?.let(::item), start?.let(::item),
        )
    }
}
