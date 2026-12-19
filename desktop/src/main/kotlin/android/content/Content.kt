// The few android.content types the phone's screens use, for the Mac. Settings are kept in small JSON files,
// links open in the browser, the clipboard is the Mac's.
package android.content

import android.content.pm.PackageManager
import android.content.res.Resources
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

open class Context {
    open val applicationContext: Context get() = this
    open val packageName: String get() = "app.thematic"
    open val filesDir: File get() = Dirs.files
    open val cacheDir: File get() = Dirs.cache
    open val resources: Resources get() = Resources.system
    open val packageManager: PackageManager get() = PackageManager.instance
    open val contentResolver: ContentResolver get() = ContentResolver
    open val mainLooper: android.os.Looper get() = android.os.Looper.getMainLooper()

    open fun getSharedPreferences(name: String, mode: Int): SharedPreferences = Prefs.of(name)
    open fun startActivity(intent: Intent) = Intents.open(intent)
    open fun getSystemService(name: String): Any? = when (name) {
        CLIPBOARD_SERVICE -> ClipboardManager
        POWER_SERVICE -> android.os.PowerManager
        WINDOW_SERVICE -> android.view.WindowManager.instance
        else -> null
    }
    open fun getString(id: Int): String = app.thematic.R.text(id)
    open fun checkSelfPermission(permission: String): Int = PackageManager.PERMISSION_GRANTED
    open fun getExternalFilesDir(type: String?): File? = Dirs.files
    open fun getDir(name: String, mode: Int): File = File(Dirs.files, name).also { it.mkdirs() }

    companion object {
        const val MODE_PRIVATE = 0
        const val CLIPBOARD_SERVICE = "clipboard"
        const val POWER_SERVICE = "power"
        const val WINDOW_SERVICE = "window"
        const val SENSOR_SERVICE = "sensor"
        const val VIBRATOR_SERVICE = "vibrator"
        const val ACCESSIBILITY_SERVICE = "accessibility"
        const val NOTIFICATION_SERVICE = "notification"
    }
}

/**
 * Where the computer app keeps its things: ~/Library/Application Support/Floofs on a Mac, %APPDATA%\Floofs on Windows,
 * ~/.local/share/floofs on Linux (or wherever XDG_DATA_HOME points).
 */
object Dirs {
    val root: File by lazy {
        val home = System.getProperty("user.home")
        val os = System.getProperty("os.name").orEmpty().lowercase()
        when {
            os.contains("mac") -> File(home, "Library/Application Support/Floofs")
            os.startsWith("windows") -> File(System.getenv("APPDATA") ?: home, "Floofs")
            os.contains("linux") -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.startsWith("/") } ?: "$home/.local/share", "floofs")
            else -> File(home, ".floofs")
        }.also { it.mkdirs() }
    }
    val files: File by lazy { File(root, "files").also { it.mkdirs() } }
    val cache: File by lazy { File(root, "cache").also { it.mkdirs() } }
    val prefs: File by lazy { File(root, "prefs").also { it.mkdirs() } }
}

object ContentResolver

interface SharedPreferences {
    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }

    fun interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(prefs: SharedPreferences, key: String?)
    }

    val all: Map<String, *>
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener)
    fun unregisterOnSharedPreferenceChangeListener(l: OnSharedPreferenceChangeListener)
}

/** One JSON file per preferences name, written in the background after each change. */
class Prefs private constructor(private val file: File) : SharedPreferences {
    private val map = ConcurrentHashMap<String, Any>()
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<SharedPreferences.OnSharedPreferenceChangeListener>()

    init {
        runCatching {
            if (file.exists()) {
                val j = JSONObject(file.readText())
                for (k in j.keys()) {
                    val v = j.get(k)
                    map[k] = when (v) {
                        is JSONObject -> when (v.optString("t")) {
                            "set" -> v.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                            "long" -> v.getLong("v")
                            "float" -> v.getDouble("v").toFloat()
                            "int" -> v.getInt("v")
                            else -> v.toString()
                        }
                        else -> v
                    }
                }
            }
        }
    }

    override val all: Map<String, *> get() = HashMap(map)
    override fun getString(key: String, defValue: String?) = map[key] as? String ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?) = (map[key] as? Set<String>) ?: defValues
    override fun getInt(key: String, defValue: Int) = (map[key] as? Number)?.toInt() ?: defValue
    override fun getLong(key: String, defValue: Long) = (map[key] as? Number)?.toLong() ?: defValue
    override fun getFloat(key: String, defValue: Float) = (map[key] as? Number)?.toFloat() ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = map[key] as? Boolean ?: defValue
    override fun contains(key: String) = map.containsKey(key)
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { listeners += l }
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener) { listeners -= l }

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val puts = LinkedHashMap<String, Any?>()
        private var wipe = false
        override fun putString(key: String, value: String?) = also { puts[key] = value }
        override fun putStringSet(key: String, values: Set<String>?) = also { puts[key] = values?.toSet() }
        override fun putInt(key: String, value: Int) = also { puts[key] = value }
        override fun putLong(key: String, value: Long) = also { puts[key] = value }
        override fun putFloat(key: String, value: Float) = also { puts[key] = value }
        override fun putBoolean(key: String, value: Boolean) = also { puts[key] = value }
        override fun remove(key: String) = also { puts[key] = null }
        override fun clear() = also { wipe = true }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() {
            if (wipe) map.clear()
            for ((k, v) in puts) if (v == null) map.remove(k) else map[k] = v
            save()
            for ((k, _) in puts) for (l in listeners) runCatching { l.onSharedPreferenceChanged(this@Prefs, k) }
        }
    }

    private fun save() {
        val snapshot = HashMap(map)
        writer.execute {
            runCatching {
                val j = JSONObject()
                for ((k, v) in snapshot) j.put(k, when (v) {
                    is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                    is Long -> JSONObject().put("t", "long").put("v", v)
                    is Float -> JSONObject().put("t", "float").put("v", v.toDouble())
                    is Int -> JSONObject().put("t", "int").put("v", v)
                    else -> v
                })
                val tmp = File(file.parentFile, file.name + ".tmp")
                tmp.writeText(j.toString())
                tmp.renameTo(file)
            }
        }
    }

    companion object {
        private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "prefs").also { it.isDaemon = true } }
        private val open = ConcurrentHashMap<String, Prefs>()
        fun of(name: String): Prefs = open.getOrPut(name) { Prefs(File(Dirs.prefs, "$name.json")) }
        /** Waits (at most [ms]) for what's being saved to be written. */
        fun settle(ms: Long) { runCatching { writer.submit {}.get(ms, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    }
}

class ComponentName(val packageName: String, val className: String) {
    constructor(ctx: Context, cls: Class<*>) : this(ctx.packageName, cls.name)
}

open class Intent() {
    var action: String? = null
    var data: Uri? = null
    var type: String? = null
    var flags = 0
    var component: ComponentName? = null
    var `package`: String? = null
    val categories = LinkedHashSet<String>()
    val extras = HashMap<String, Any?>()

    constructor(action: String?) : this() { this.action = action }
    constructor(action: String?, data: Uri?) : this() { this.action = action; this.data = data }
    constructor(ctx: Context, cls: Class<*>) : this() { component = ComponentName(ctx, cls) }

    fun addCategory(c: String) = also { categories += c }
    fun addFlags(f: Int) = also { flags = flags or f }
    fun setFlags(f: Int) = also { flags = f }
    fun setPackage(p: String?) = also { `package` = p }
    fun setClassName(pkg: String, cls: String) = also { component = ComponentName(pkg, cls) }
    fun setDataAndType(d: Uri?, t: String?) = also { data = d; type = t }
    fun setType(t: String?) = also { type = t }
    fun setData(d: Uri?) = also { data = d }
    fun putExtra(key: String, value: Any?) = also { extras[key] = value }
    fun getStringExtra(key: String): String? = extras[key] as? String
    fun hasExtra(key: String) = extras.containsKey(key)
    fun removeExtra(key: String) { extras.remove(key) }

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val ACTION_MAIN = "android.intent.action.MAIN"
        const val ACTION_SEND = "android.intent.action.SEND"
        const val ACTION_SENDTO = "android.intent.action.SENDTO"
        const val CATEGORY_HOME = "android.intent.category.HOME"
        const val CATEGORY_LAUNCHER = "android.intent.category.LAUNCHER"
        const val CATEGORY_BROWSABLE = "android.intent.category.BROWSABLE"
        const val CATEGORY_DEFAULT = "android.intent.category.DEFAULT"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val EXTRA_STREAM = "android.intent.extra.STREAM"
        const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        const val FLAG_ACTIVITY_CLEAR_TOP = 0x04000000
        const val FLAG_GRANT_READ_URI_PERMISSION = 1
        fun createChooser(target: Intent, title: CharSequence?): Intent = target
    }
}

/** What "opening" an intent means on a Mac: web and mail links open in their apps; phone settings pages do nothing. */
object Intents {
    /** The Mac app replaces this to handle shares (see app.thematic.desktop). */
    var onShare: ((Intent) -> Unit)? = null
    /** Told when a web link couldn't be opened in any browser (Linux: see [app.thematic.desktop.LinuxDesk.openLink]). */
    var onFail: ((String) -> Unit)? = null

    fun open(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND) { onShare?.invoke(intent); return }
        // the app's "turn on Accessibility" buttons: macOS's own prompt and its Privacy & Security page
        if (intent.action == "floofs.mac.accessibility") { if (app.thematic.desktop.isMac) app.thematic.desktop.MacScreen.askForAccess(); return }
        val u = intent.data?.toString() ?: return
        if (!(u.startsWith("http://") || u.startsWith("https://") || u.startsWith("mailto:"))) return
        // Linux: the desktop's own opener (Java's opens links only on some GNOME setups, and quietly does nothing elsewhere)
        if (app.thematic.desktop.isLinux) { app.thematic.desktop.LinuxDesk.openLink(u) { onFail?.invoke(u) }; return }
        runCatching {
            if (Desktop.isDesktopSupported()) {
                val d = Desktop.getDesktop()
                if (u.startsWith("mailto:") && d.isSupported(Desktop.Action.MAIL)) d.mail(URI(u)) else d.browse(URI(u))
            } else ProcessBuilder("open", u).start()
        }
    }
}

class ClipData private constructor(val label: CharSequence?, val text: CharSequence?) {
    companion object {
        fun newPlainText(label: CharSequence?, text: CharSequence?) = ClipData(label, text)
    }
}

object ClipboardManager {
    fun setPrimaryClip(clip: ClipData) {
        runCatching { Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(clip.text?.toString().orEmpty()), null) }
    }
}

class ContentValues {
    private val m = HashMap<String, Any?>()
    fun put(key: String, value: String?) { m[key] = value }
    fun put(key: String, value: Int?) { m[key] = value }
    fun put(key: String, value: Long?) { m[key] = value }
    fun put(key: String, value: Boolean?) { m[key] = value }
    fun clear() = m.clear()
}
