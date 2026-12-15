package app.thematic.net

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.util.Base64
import app.thematic.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * The app's only line to the internet: Supabase sign-in and the database doors in supabase/collect.sql.
 *
 * Sign-in is the browser kind (PKCE): the phone's browser shows Google's own page, Supabase sends
 * the person back to floofs://auth?code=…, and the code is swapped here for a session. No password
 * or Google token ever passes through the app.
 *
 * With no project set in local.properties, [ready] is false and nothing here ever runs.
 */
object Supa {
    const val REDIRECT = "floofs://auth"

    /** Thrown for every failure. [key] is one of the words the database raises (see collect.sql),
     *  or "offline", "signed_out", "server". */
    class Fail(val key: String, cause: Throwable? = null) : Exception(key, cause)

    data class Session(val access: String, val refresh: String, val expiresAt: Long, val user: String)

    /** Swap-able for tests. */
    var base: String = BuildConfig.SUPABASE_URL.trim().trimEnd('/')
    var key: String = BuildConfig.SUPABASE_KEY.trim()
    val ready: Boolean get() = base.startsWith("https://") || (base.startsWith("http://127.0.0.1") && key.isNotEmpty())

    private var sp: SharedPreferences? = null
    private val _session = MutableStateFlow<Session?>(null)
    val session: StateFlow<Session?> = _session
    private val refreshing = Mutex()
    var clock: () -> Long = { System.currentTimeMillis() / 1000 }

    fun init(ctx: Context) {
        if (sp != null) return
        // kept apart from everything else and out of backups (see res/xml/backup_rules.xml)
        sp = ctx.applicationContext.getSharedPreferences("floofs_account", Context.MODE_PRIVATE)
        _session.value = load()
    }

    private fun load(): Session? {
        val p = sp ?: return null
        val a = p.getString("access", null) ?: return null
        val r = p.getString("refresh", null) ?: return null
        return Session(a, r, p.getLong("expires", 0), p.getString("user", "") ?: "")
    }

    private fun save(s: Session?) {
        _session.value = s
        sp?.edit()?.apply {
            if (s == null) { remove("access"); remove("refresh"); remove("expires"); remove("user") }
            else { putString("access", s.access); putString("refresh", s.refresh); putLong("expires", s.expiresAt); putString("user", s.user) }
        }?.apply()
    }

    // ─────────────── sign in ───────────────

    /** The browser page that signs the person in. provider: "google" (or "facebook" once switched on). */
    fun signInIntent(provider: String = "google"): Intent {
        val verifier = b64(ByteArray(48).also { SecureRandom().nextBytes(it) })
        sp?.edit()?.putString("verifier", verifier)?.apply()
        val challenge = b64(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()))
        val u = "$base/auth/v1/authorize?provider=${enc(provider)}&redirect_to=${enc(REDIRECT)}" +
            "&code_challenge=$challenge&code_challenge_method=s256"
        return Intent(Intent.ACTION_VIEW, Uri.parse(u)).addCategory(Intent.CATEGORY_BROWSABLE)
    }

    fun isReturn(uri: Uri?): Boolean = uri != null && uri.scheme == "floofs" && uri.host == "auth"

    /** Finishes signing in from the floofs://auth?code=… the browser came back with. */
    suspend fun finish(uri: Uri) {
        val q = uri.getQueryParameter("error_description") ?: uri.getQueryParameter("error")
            ?: frag(uri, "error_description") ?: frag(uri, "error")
        if (q != null) throw Fail("sign_in_failed")
        val code = uri.getQueryParameter("code") ?: throw Fail("sign_in_failed")
        val verifier = sp?.getString("verifier", null) ?: throw Fail("sign_in_failed")
        val body = JSONObject().put("auth_code", code).put("code_verifier", verifier)
        val r = call("POST", "/auth/v1/token?grant_type=pkce", body, null) as? JSONObject ?: throw Fail("server")
        sp?.edit()?.remove("verifier")?.apply()
        save(sessionOf(r))
    }

    /** Signs out on this phone. */
    suspend fun signOut() {
        val s = _session.value
        save(null)
        if (s != null) runCatching { call("POST", "/auth/v1/logout?scope=local", JSONObject(), s.access) }
    }

    /** Forgets the session without telling the server (after the account was deleted). */
    fun forget() = save(null)

    /** Tests sign in without a browser. */
    internal fun use(s: Session?) = save(s)

    private fun sessionOf(r: JSONObject): Session {
        val access = r.optString("access_token")
        val refresh = r.optString("refresh_token")
        if (access.isEmpty() || refresh.isEmpty()) throw Fail("server")
        val exp = r.optLong("expires_at", 0).takeIf { it > 0 } ?: (clock() + r.optLong("expires_in", 3600))
        val user = r.optJSONObject("user")?.optString("id").orEmpty()
        return Session(access, refresh, exp, user)
    }

    private suspend fun fresh(force: Boolean = false): Session = refreshing.withLock {
        val s = _session.value ?: throw Fail("signed_out")
        if (!force && s.expiresAt - 60 > clock()) return s
        val r = try {
            call("POST", "/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", s.refresh), null) as? JSONObject
        } catch (f: Fail) {
            // the server turned the session down: it was revoked, or the account is gone
            if (f.key == "bad_request" || f.key == "unauthorized") { save(null); throw Fail("signed_out") }
            throw f
        } ?: throw Fail("server")
        sessionOf(r).also { save(it) }
    }

    // ─────────────── database doors ───────────────

    /** Calls public.<name>(args) and returns its JSON (JSONObject, JSONArray, a plain value or null). */
    suspend fun rpc(name: String, args: JSONObject = JSONObject(), signedIn: Boolean = true): Any? {
        if (!ready) throw Fail("offline")
        if (!signedIn) return call("POST", "/rest/v1/rpc/$name", args, null)
        val s = fresh()
        return try {
            call("POST", "/rest/v1/rpc/$name", args, s.access)
        } catch (f: Fail) {
            if (f.key != "unauthorized") throw f
            call("POST", "/rest/v1/rpc/$name", args, fresh(force = true).access)
        }
    }

    private suspend fun call(method: String, path: String, body: JSONObject?, bearer: String?): Any? = withContext(Dispatchers.IO) {
        val c = try { URL(base + path).openConnection() as HttpURLConnection } catch (e: IOException) { throw Fail("offline", e) }
        try {
            c.requestMethod = method
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.useCaches = false
            c.setRequestProperty("apikey", key)
            c.setRequestProperty("Accept", "application/json")
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            if (code in 200..299) return@withContext parse(text)
            throw Fail(errorKey(code, text))
        } catch (f: Fail) {
            throw f
        } catch (e: IOException) {
            throw Fail("offline", e)
        } finally {
            c.disconnect()
        }
    }

    /** The database raises plain words (taken, no_boxes, …); everything else becomes a general word. */
    internal fun errorKey(code: Int, text: String): String {
        val j = runCatching { JSONObject(text) }.getOrNull()
        val msg = j?.optString("message").orEmpty()
        val pgCode = j?.optString("code").orEmpty()
        return when {
            pgCode == "P0001" && msg.matches(Regex("[a-z_]{2,24}")) -> msg
            code == 401 || pgCode == "PGRST301" || pgCode == "PGRST303" -> "unauthorized"
            // a function this app knows but the database doesn't have yet (its SQL not run since an update)
            pgCode == "PGRST202" -> "missing"
            code == 400 && (j?.has("error") == true || j?.has("error_code") == true) -> "bad_request"
            code == 429 -> "busy"
            else -> "server"
        }
    }

    private fun parse(text: String): Any? {
        if (text.isBlank()) return null
        return JSONTokener(text).nextValue().let { if (it == JSONObject.NULL) null else it }
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun frag(uri: Uri, name: String): String? =
        uri.fragment?.split('&')?.map { it.split('=', limit = 2) }?.firstOrNull { it[0] == name }?.getOrNull(1)

    /** For tests: a session that's already there. */
    internal fun setSession(s: Session?) = save(s)

    fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
}
