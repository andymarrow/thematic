package android.net

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

/** A link, read the way Android reads one (floofs://auth?code=… included). */
class Uri private constructor(private val s: String) {
    private val u: URI? = runCatching { URI(s) }.getOrNull()

    val scheme: String? get() = u?.scheme ?: s.substringBefore(':', "").ifEmpty { null }
    val host: String? get() = u?.host ?: u?.rawAuthority ?: s.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#').ifEmpty { null }
    val path: String? get() = u?.path
    val encodedPath: String? get() = u?.rawPath
    val query: String? get() = u?.query
    val encodedQuery: String? get() = u?.rawQuery
    val fragment: String? get() = u?.fragment ?: s.substringAfter('#', "").ifEmpty { null }
    val encodedFragment: String? get() = u?.rawFragment
    val lastPathSegment: String? get() = path?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null }
    val pathSegments: List<String> get() = path?.split('/')?.filter { it.isNotEmpty() }.orEmpty()

    fun getQueryParameter(key: String): String? {
        val q = s.substringAfter('?', "").substringBefore('#')
        if (q.isEmpty()) return null
        for (pair in q.split('&')) {
            val k = pair.substringBefore('=')
            if (URLDecoder.decode(k, "UTF-8") == key) return URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8")
        }
        return null
    }

    fun buildUpon(): Builder = Builder(s)
    override fun toString() = s
    override fun equals(other: Any?) = other is Uri && other.s == s
    override fun hashCode() = s.hashCode()

    class Builder(private var base: String = "") {
        private val params = ArrayList<Pair<String, String>>()
        fun scheme(v: String) = also { base = "$v://" + base.substringAfter("://", base) }
        fun authority(v: String) = also { base = base.substringBefore("://") + "://" + v }
        fun appendPath(p: String) = also { base = base.trimEnd('/') + "/" + encode(p) }
        fun path(p: String) = also { base = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore('/') + p }
        fun appendQueryParameter(k: String, v: String?) = also { params += k to (v ?: "") }
        fun build(): Uri {
            if (params.isEmpty()) return Uri(base)
            val q = params.joinToString("&") { encode(it.first) + "=" + encode(it.second) }
            return Uri(base + (if (base.contains('?')) "&" else "?") + q)
        }
    }

    companion object {
        @JvmField val EMPTY = Uri("")
        @JvmStatic fun parse(s: String) = Uri(s)
        @JvmStatic fun fromFile(f: java.io.File) = Uri(f.toURI().toString())
        @JvmStatic fun encode(s: String?): String = if (s == null) "" else URLEncoder.encode(s, "UTF-8").replace("+", "%20")
        @JvmStatic fun decode(s: String?): String = if (s == null) "" else URLDecoder.decode(s, "UTF-8")
    }
}
