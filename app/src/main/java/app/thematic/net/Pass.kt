package app.thematic.net

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.thematic.BuildConfig
import app.thematic.character.Outfits
import app.thematic.character.Packs
import app.thematic.character.Wilds
import app.thematic.core.Settings
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.ui.IS_DESKTOP
import app.thematic.ui.IS_LINUX
import app.thematic.ui.IS_WINDOWS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * The pass: paid once on the website, and everything in the app is open.
 *
 * Without it, plenty still is: seven squads, a handful of outfits, two looks, four friends out at once
 * at up to twice their size, and all of care, the world, boxes, battles and trading. Whatever someone
 * already had on before there was a pass stays theirs ([Settings.kept]); a lock only ever stops a new choice.
 *
 * The pass belongs to the account. The server says who has one (supabase/extras.sql); the last answer
 * is kept on the phone so it holds offline. And locks only exist while the website says the pass is
 * on sale: the same note there says which app version is the newest.
 */
object Pass {
    const val PRICE = "$4.99"
    const val SITE = "https://floofs-world.miheretab.space"
    const val FREE_FRIENDS = 4
    const val FREE_SIZE = 2f

    // the Mac's Night Coders is free too (the phone doesn't have that pack yet)
    val freePacks = setOf("midnight", "catcafe", "goodboys", "pond", "bits", "garage", "nightcoders")
    val freeOutfits = setOf("santa", "sweater", "pumpkin", "cupid", "party", "chef", "gabi", "kit")
    val freeLooks = setOf("sweet", "arcade")

    /** The signed-in account has the pass. Read [has] to decide what's open. */
    var on by mutableStateOf(false)
        private set
    /** The signed-in account may read what people send in. */
    var admin by mutableStateOf(false)
        private set

    /**
     * The pass is on sale: the website says so (see [look]). Until it does, nothing is locked,
     * so nobody ever meets a lock with no way to open it.
     */
    var selling by mutableStateOf(false)
        private set
    /** A newer app is on the website: its version name, or null. */
    var newer by mutableStateOf<String?>(null)
        private set

    private var sp: SharedPreferences? = null
    private var checkedAt = 0L
    private var lookedAt = 0L

    /** Which app the website's version line is for: the phone's, the Mac's ("mac"), Windows' ("windows") or Linux' ("linux"). */
    private val LINE = if (IS_LINUX) "linux" else if (IS_WINDOWS) "windows" else "mac"
    private val NEWER = if (IS_DESKTOP) LINE + "Newer" else "newer"
    private val NEWER_CODE = if (IS_DESKTOP) LINE + "NewerCode" else "newerCode"

    /** Where the website says whether the pass is on sale and which app version is the latest. */
    var shopUrl = "$SITE/app.json"

    /** Everything is open: they have the pass, they run Floofs, or there's nowhere to buy one. */
    val has: Boolean get() = on || admin || !Supa.ready || !selling

    fun init(ctx: Context) {
        if (sp != null) return
        val p = ctx.applicationContext.getSharedPreferences("floofs_pass", Context.MODE_PRIVATE)
        sp = p
        val who = Supa.session.value?.user
        val mine = !who.isNullOrEmpty() && p.getString("user", null) == who
        on = mine && p.getBoolean("on", false)
        admin = mine && p.getBoolean("admin", false)
        selling = p.getBoolean("selling", false)
        newer = p.getString(NEWER, null)?.takeIf { p.getInt(NEWER_CODE, 0) > BuildConfig.VERSION_CODE }
    }

    /**
     * Reads the website's little note: is the pass on sale, and is there a newer app?
     * Twice a day at most; a failure changes nothing.
     */
    suspend fun look(force: Boolean = false) {
        if (!Supa.ready) return
        val now = System.currentTimeMillis()
        if (!force && now - lookedAt < 12 * 3600_000L) return
        lookedAt = now
        val j = withContext(Dispatchers.IO) {
            runCatching {
                val c = URL(shopUrl).openConnection() as HttpURLConnection
                try {
                    c.connectTimeout = 8000; c.readTimeout = 8000; c.useCaches = false
                    if (c.responseCode == 200) JSONObject(c.inputStream.use { it.readBytes().decodeToString() }) else null
                } finally { c.disconnect() }
            }.getOrNull()
        } ?: run { lookedAt = now - 11 * 3600_000L; return }   // try again in an hour
        // the Mac has its own line in the note: "mac": { "version", "code" }
        val app = if (IS_DESKTOP) j.optJSONObject(LINE) ?: JSONObject() else j
        val code = app.optInt("code", 0)
        val name = app.optString("version").takeIf { it.isNotBlank() && code > BuildConfig.VERSION_CODE }
        selling = j.optBoolean("selling", false)
        newer = name
        sp?.edit()?.putBoolean("selling", selling)?.putString(NEWER, name)?.putInt(NEWER_CODE, code)?.apply()
    }

    /** Asks the server. Returns whether the pass is on; a failure leaves things as they were. */
    suspend fun refresh(): Boolean {
        val who = Supa.session.value?.user
        if (who.isNullOrEmpty()) { set(null, false, false); return false }
        checkedAt = System.currentTimeMillis()
        val r = try { Supa.rpc("my_pass") as? JSONObject } catch (f: Supa.Fail) {
            if (f.key == "signed_out") set(null, false, false)
            return on
        } ?: return on
        set(who, r.optBoolean("on"), r.optBoolean("admin"))
        return on
    }

    /** Asks again when it's been a while (a few minutes without the pass, a day with it). */
    suspend fun refreshIfStale() {
        if (!Supa.ready || Supa.session.value == null) return
        val gap = System.currentTimeMillis() - checkedAt
        if (gap > (if (on) 24 * 3600_000L else 5 * 60_000L)) refresh()
    }

    /** Signed out: the pass goes with the account. */
    fun clear() = set(null, false, false)

    private fun set(who: String?, on: Boolean, admin: Boolean) {
        this.on = on; this.admin = admin
        sp?.edit()?.putString("user", who)?.putBoolean("on", on)?.putBoolean("admin", admin)?.apply()
    }

    /** Tests decide. */
    internal fun use(on: Boolean, admin: Boolean = false, selling: Boolean = true, newer: String? = null) {
        this.on = on; this.admin = admin; this.selling = selling; this.newer = newer
    }

    /** A made-up id for this phone, only so one phone can't flood the inbox. */
    fun device(): String {
        val p = sp ?: return ""
        return p.getString("device", null) ?: UUID.randomUUID().toString().also { p.edit().putString("device", it).apply() }
    }

    // ─────────────── what's open ───────────────

    fun packOpen(id: String, s: Settings = Store.settings.value) = has || id in freePacks || "pack:$id" in s.kept

    /** A character may come along: from an open squad, or collected from a box. */
    fun memberOpen(id: String, s: Settings = Store.settings.value) =
        has || Wilds.isWild(id) || (Packs.packOf(id)?.let { packOpen(it.id, s) } ?: true)

    fun outfitOpen(id: String?, s: Settings = Store.settings.value) =
        has || id == null || id == Outfits.NONE || id in freeOutfits || "outfit:$id" in s.kept

    fun lookOpen(id: String, s: Settings = Store.settings.value) = has || id in freeLooks || "look:$id" in s.kept

    val friendsMax: Int get() = if (has) Store.SQUAD_MAX else FREE_FRIENDS
    val sizeMax: Float get() = if (has) Engine.MAX_GROW else FREE_SIZE

    /** What someone had on before there was a pass: theirs to keep. */
    fun keepsOf(s: Settings): Set<String> = buildSet {
        s.packId?.let { add("pack:$it") }
        for (sl in s.squad) Packs.packOf(sl.memberId)?.let { add("pack:${it.id}") }
        for (o in s.outfits.values) if (o != Outfits.NONE) add("outfit:$o")
        if (s.themePicked) add("look:${s.theme}")
    }

    // ─────────────── paying ───────────────

    /** The website's checkout, for the signed-in account. Null when nobody is signed in. */
    fun payIntent(): Intent? {
        val who = Supa.session.value?.user?.takeIf { it.isNotEmpty() } ?: return null
        return Intent(Intent.ACTION_VIEW, Uri.parse("$SITE/pay?u=${Uri.encode(who)}")).addCategory(Intent.CATEGORY_BROWSABLE)
    }

    /** The website's page for giving the pass to someone else (they get a link). Signed in or not: it asks there. */
    fun giftIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("$SITE/gift")).addCategory(Intent.CATEGORY_BROWSABLE)

    /** floofs://unlocked: the website sends people back here once they've paid. */
    fun isReturn(uri: Uri?): Boolean = uri != null && uri.scheme == "floofs" && uri.host == "unlocked"
}
