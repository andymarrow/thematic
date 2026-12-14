package app.thematic.net

import android.os.Build
import app.thematic.BuildConfig
import app.thematic.character.Packs
import app.thematic.character.Wilds
import app.thematic.core.Settings
import app.thematic.core.Store
import org.json.JSONArray
import org.json.JSONObject

/**
 * How Floofs is used, for the people who run it (supabase/insights.sql).
 *
 * The phone checks in when the app opens (at most every half hour) and once a day while characters
 * are out: its made-up id ([Pass.device]), the app version, the make and Android version, which
 * characters are in the squad and which look is on. Nothing else. Only an admin can read the totals.
 */
object Insights {
    private const val GAP = 30 * 60_000L
    @Volatile private var openedAt = 0L
    @Volatile private var outDay = -1L
    /** Tests switch the check-in off, so they never reach a real server. */
    @Volatile var quiet = false

    /** The squad as the server keeps it: each character and the squad it comes from. */
    fun squadOf(s: Settings): JSONArray = JSONArray().apply {
        for (sl in s.squad.take(12)) {
            val p = if (Wilds.isWild(sl.memberId)) "wild" else Packs.packOf(sl.memberId)?.id ?: ""
            put(JSONObject().put("m", sl.memberId).put("p", p))
        }
    }

    internal fun args(what: String, s: Settings): JSONObject = JSONObject()
        .put("phone", Pass.device())
        .put("what", what)
        .put("ver", BuildConfig.VERSION_NAME)
        .put("squad", squadOf(s))
        .put("look", s.theme)
        .put("maker", Build.MANUFACTURER ?: JSONObject.NULL)
        .put("model", Build.MODEL ?: JSONObject.NULL)
        .put("sdk", Build.VERSION.SDK_INT)
        .put("live", s.live)

    /** The app came to the front. Quiet on failure. */
    suspend fun opened() {
        if (quiet) return
        val now = System.currentTimeMillis()
        if (now - openedAt < GAP) return
        openedAt = now
        ping("open")
    }

    /** Characters are out on the phone: once a day. */
    suspend fun out() {
        val day = System.currentTimeMillis() / 86_400_000L
        if (day == outDay) return
        if (ping("out")) outDay = day
    }

    private suspend fun ping(what: String): Boolean {
        if (quiet || !Supa.ready || Pass.device().isEmpty()) return false
        return runCatching { Supa.rpc("app_ping", args(what, Store.settings.value), signedIn = Supa.session.value != null) }.isSuccess
    }

    // ─────────────── reading (admins) ───────────────

    data class Count(val id: String, val n: Int, val extra: String = "", val gold: Int = 0)
    data class Day(val d: String, val active: Int, val opens: Int, val out: Int, val phones: Int, val signups: Int, val passes: Int,
                   val visits: Int, val visitors: Int, val downloads: Int, val found: Int, val battles: Int)
    data class Totals(val accounts: Int, val collectors: Int, val phones: Int, val phonesAlone: Int, val passes: Int, val paid: Int,
                      val waiting: Int, val today: Int, val week: Int, val month: Int, val creatures: Int, val friendships: Int, val wishesOpen: Int)
    data class Retention(val d1: Int?, val d7: Int?, val d30: Int?, val d1Of: Int, val d7Of: Int, val d30Of: Int)
    data class Overview(
        val span: Int, val from: String, val to: String, val totals: Totals,
        val now: Map<String, Int>, val before: Map<String, Int>, val days: List<Day>,
        val packs: List<Count>, val members: List<Count>, val looks: List<Count>, val versions: List<Count>,
        val makers: List<Count>, val androids: List<Count>, val pages: List<Count>, val sources: List<Count>,
        val species: List<Count>, val retention: Retention,
    )

    suspend fun overview(span: Int): Overview = overviewOf(Supa.rpc("insights_overview", JSONObject().put("span", span)) as JSONObject)

    data class Person(val id: String, val handle: String?, val name: String?, val email: String?, val joined: Long?, val seen: Long?,
                      val days30: Int, val pass: Boolean, val creatures: Int, val battles: Int, val pack: String?)

    suspend fun people(q: String, sort: String, skip: Int = 0, lim: Int = 50): List<Person> {
        val a = Supa.rpc("insights_people", JSONObject().put("q", q).put("sort", sort).put("lim", lim).put("skip", skip)) as? JSONArray ?: return emptyList()
        return List(a.length()) { personOf(a.getJSONObject(it)) }
    }

    data class Phone(val maker: String?, val model: String?, val sdk: Int?, val ver: String?, val first: Long?, val last: Long?, val squad: List<String>, val look: String?)
    data class Fight(val at: Long?, val wild: Boolean, val friendly: Boolean, val won: Boolean, val started: Boolean, val foe: String?, val foeHandle: String?)
    data class Other(val id: String, val handle: String?, val n: Int, val wins: Int = 0, val since: Long? = null)
    data class Note(val at: Long?, val wish: Boolean, val body: String)
    data class Detail(
        val id: String, val email: String?, val name: String?, val joined: Long?, val signedIn: Long?, val handle: String?,
        val public: Boolean, val boxes: Int, val admin: Boolean,
        val passOn: Boolean, val passSince: Long?, val passSource: String?, val passEnded: Long?,
        val phones: List<Phone>, val days: Map<String, Int>, val outDays: Set<String>,
        val activeDays: Int, val days30: Int, val opens: Int, val firstDay: String?, val lastDay: String?,
        val packs: List<Count>, val members: List<Count>, val looks: List<Count>,
        val owned: Int, val gold: Int, val kinds: Int, val found: Int, val firsts: Int, val tiers: List<Count>, val top: List<Count>,
        val fights: Int, val wins: Int, val wildFights: Int, val friendlyFights: Int, val recent: List<Fight>, val foes: List<Other>,
        val tradesDone: Int, val tradesOpen: Int, val saidNo: Int, val partners: List<Other>, val friends: List<Other>,
        val asks: Int, val blocked: Int, val blockedBy: Int, val reported: Int, val reportedBy: Int, val notes: List<Note>,
    )

    suspend fun person(id: String): Detail = detailOf(Supa.rpc("insights_person", JSONObject().put("person", id)) as JSONObject)

    // ─────────────── parsing ───────────────

    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
    private fun JSONObject.intOrNull(k: String): Int? = if (isNull(k) || !has(k)) null else optInt(k)
    private fun JSONObject.time(k: String): Long? = Account.time(opt(k))
    private fun <T> JSONArray?.each(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else List(length()) { f(getJSONObject(it)) }

    private fun counts(a: JSONArray?, n: String = "phones") = a.each {
        Count(it.str("id") ?: it.optInt("sdk").toString(), it.optInt(n), it.str("pack") ?: it.str("tier") ?: "", it.optInt("gold"))
    }

    private fun numbers(j: JSONObject?): Map<String, Int> =
        if (j == null) emptyMap() else j.keys().asSequence().associateWith { j.optInt(it) }

    internal fun overviewOf(j: JSONObject): Overview {
        val t = j.optJSONObject("totals") ?: JSONObject()
        val r = j.optJSONObject("retention") ?: JSONObject()
        return Overview(
            span = j.optInt("span"), from = j.optString("from"), to = j.optString("to"),
            totals = Totals(
                t.optInt("accounts"), t.optInt("collectors"), t.optInt("phones"), t.optInt("phones_alone"), t.optInt("passes"),
                t.optInt("paid"), t.optInt("waiting"), t.optInt("today"), t.optInt("week"), t.optInt("month"),
                t.optInt("creatures"), t.optInt("friendships"), t.optInt("wishes_open"),
            ),
            now = numbers(j.optJSONObject("now")), before = numbers(j.optJSONObject("before")),
            days = j.optJSONArray("days").each {
                Day(it.optString("d"), it.optInt("active"), it.optInt("opens"), it.optInt("out"), it.optInt("phones"), it.optInt("signups"),
                    it.optInt("passes"), it.optInt("visits"), it.optInt("visitors"), it.optInt("downloads"), it.optInt("found"), it.optInt("battles"))
            },
            packs = counts(j.optJSONArray("packs")), members = counts(j.optJSONArray("members")), looks = counts(j.optJSONArray("looks")),
            versions = counts(j.optJSONArray("versions")), makers = counts(j.optJSONArray("makers")), androids = counts(j.optJSONArray("androids")),
            pages = counts(j.optJSONArray("pages"), "views"), sources = counts(j.optJSONArray("sources"), "views"),
            species = counts(j.optJSONArray("species"), "owned"),
            retention = Retention(r.intOrNull("d1"), r.intOrNull("d7"), r.intOrNull("d30"), r.optInt("d1_of"), r.optInt("d7_of"), r.optInt("d30_of")),
        )
    }

    internal fun personOf(j: JSONObject) = Person(
        id = j.optString("id"), handle = j.str("handle"), name = j.str("name"), email = j.str("email"),
        joined = j.time("joined"), seen = j.time("seen"), days30 = j.optInt("days30"), pass = j.optBoolean("pass"),
        creatures = j.optInt("creatures"), battles = j.optInt("battles"), pack = j.str("pack"),
    )

    internal fun detailOf(j: JSONObject): Detail {
        val pass = j.optJSONObject("pass")
        val act = j.optJSONObject("active") ?: JSONObject()
        val col = j.optJSONObject("collection") ?: JSONObject()
        val bat = j.optJSONObject("battles") ?: JSONObject()
        val tr = j.optJSONObject("trades") ?: JSONObject()
        val days = j.optJSONArray("days").each { it }
        fun others(a: JSONArray?) = a.each { Other(it.optString("id"), it.str("handle"), it.optInt("n"), it.optInt("wins"), it.time("since")) }
        return Detail(
            id = j.optString("id"), email = j.str("email"), name = j.str("name"), joined = j.time("joined"), signedIn = j.time("signed_in"),
            handle = j.str("handle"), public = j.optBoolean("public"), boxes = j.optInt("boxes"), admin = j.optBoolean("admin"),
            passOn = pass?.optBoolean("on") == true, passSince = pass?.time("since"), passSource = pass?.str("source"), passEnded = pass?.time("ended"),
            phones = j.optJSONArray("phones").each { p ->
                Phone(p.str("maker"), p.str("model"), p.intOrNull("sdk"), p.str("ver"), p.time("first"), p.time("last"),
                    p.optJSONArray("squad").each { it.optString("m") }.filter { it.isNotEmpty() }, p.str("look"))
            },
            days = days.associate { it.optString("d") to it.optInt("opens") },
            outDays = days.filter { it.optBoolean("out") }.map { it.optString("d") }.toSet(),
            activeDays = act.optInt("days"), days30 = act.optInt("days30"), opens = act.optInt("opens"),
            firstDay = act.str("first"), lastDay = act.str("last"),
            packs = counts(j.optJSONArray("packs"), "days"), members = counts(j.optJSONArray("members"), "days"), looks = counts(j.optJSONArray("looks"), "days"),
            owned = col.optInt("total"), gold = col.optInt("gold"), kinds = col.optInt("kinds"), found = col.optInt("found"), firsts = col.optInt("firsts"),
            tiers = col.optJSONArray("tiers").each { Count(it.optString("tier"), it.optInt("n")) },
            top = col.optJSONArray("top").each { Count(it.optString("id"), it.optInt("n"), it.optInt("form").toString(), it.optInt("gold")) },
            fights = bat.optInt("total"), wins = bat.optInt("wins"), wildFights = bat.optInt("wild"), friendlyFights = bat.optInt("friendly"),
            recent = bat.optJSONArray("recent").each {
                Fight(it.time("at"), it.optBoolean("wild"), it.optBoolean("friendly"), it.optBoolean("won"), it.optBoolean("started"), it.str("foe"), it.str("foe_handle"))
            },
            foes = others(bat.optJSONArray("foes")),
            tradesDone = tr.optInt("done"), tradesOpen = tr.optInt("open"), saidNo = tr.optInt("said_no"), partners = others(tr.optJSONArray("partners")),
            friends = others(j.optJSONArray("friends")),
            asks = j.optInt("asks"), blocked = j.optInt("blocked"), blockedBy = j.optInt("blocked_by"),
            reported = j.optInt("reported"), reportedBy = j.optInt("reported_by"),
            notes = j.optJSONArray("notes").each { Note(it.time("at"), it.optString("kind") == "wish", it.optString("body")) },
        )
    }
}
