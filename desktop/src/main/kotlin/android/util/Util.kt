package android.util

open class LruCache<K : Any, V : Any>(private var maxSize: Int) {
    private val map = LinkedHashMap<K, V>(0, 0.75f, true)
    private var size = 0

    protected open fun sizeOf(key: K, value: V): Int = 1
    protected open fun create(key: K): V? = null
    protected open fun entryRemoved(evicted: Boolean, key: K, oldValue: V, newValue: V?) {}

    @Synchronized fun get(key: K): V? {
        map[key]?.let { return it }
        val made = create(key) ?: return null
        put(key, made)
        return made
    }
    @Synchronized fun put(key: K, value: V): V? {
        size += sizeOf(key, value)
        val old = map.put(key, value)
        if (old != null) { size -= sizeOf(key, old); entryRemoved(false, key, old, value) }
        trimToSize(maxSize)
        return old
    }
    @Synchronized fun remove(key: K): V? {
        val old = map.remove(key) ?: return null
        size -= sizeOf(key, old)
        entryRemoved(false, key, old, null)
        return old
    }
    @Synchronized fun trimToSize(max: Int) {
        while (size > max && map.isNotEmpty()) {
            val e = map.entries.iterator().next()
            map.remove(e.key); size -= sizeOf(e.key, e.value)
            entryRemoved(true, e.key, e.value, null)
        }
    }
    @Synchronized fun evictAll() = trimToSize(-1)
    @Synchronized fun size() = size
    @Synchronized fun maxSize() = maxSize
    @Synchronized fun resize(max: Int) { maxSize = max; trimToSize(max) }
    @Synchronized fun snapshot(): Map<K, V> = LinkedHashMap(map)
}

object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val CRLF = 4
    const val URL_SAFE = 8

    @JvmStatic fun encodeToString(input: ByteArray, flags: Int): String {
        var e = if (flags and URL_SAFE != 0) java.util.Base64.getUrlEncoder() else java.util.Base64.getEncoder()
        if (flags and NO_PADDING != 0) e = e.withoutPadding()
        return e.encodeToString(input)
    }
    @JvmStatic fun encode(input: ByteArray, flags: Int): ByteArray = encodeToString(input, flags).toByteArray()
    @JvmStatic fun decode(str: String, flags: Int): ByteArray {
        val s = str.trim().replace("\n", "").replace("\r", "")
        return if (flags and URL_SAFE != 0 || s.contains('-') || s.contains('_')) java.util.Base64.getUrlDecoder().decode(s)
        else java.util.Base64.getDecoder().decode(s)
    }
    @JvmStatic fun decode(input: ByteArray, flags: Int): ByteArray = decode(String(input), flags)
}

class DisplayMetrics {
    @JvmField var widthPixels = 1080
    @JvmField var heightPixels = 2400
    @JvmField var density = 2.75f
    @JvmField var densityDpi = 440
    @JvmField var scaledDensity = 2.75f
    @JvmField var xdpi = 440f
    @JvmField var ydpi = 440f
}

object Log {
    @JvmStatic fun d(tag: String, msg: String): Int = 0
    @JvmStatic fun i(tag: String, msg: String): Int = 0
    @JvmStatic fun w(tag: String, msg: String): Int = 0
    @JvmStatic fun w(tag: String, msg: String, t: Throwable?): Int = 0
    @JvmStatic fun e(tag: String, msg: String): Int = 0
    @JvmStatic fun e(tag: String, msg: String, t: Throwable?): Int = 0
}
