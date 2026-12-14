package app.thematic.net

import android.content.Context
import android.content.SharedPreferences
import app.thematic.battle.Battle
import app.thematic.character.Wilds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

/**
 * The signed-in player: their name, boxes, creatures, friends and trades.
 * Everything comes from the server; the last copy is kept on the phone so the collection (and any
 * collected creature in the squad) still shows offline.
 */
object Account {
    data class Me(
        val handle: String?, val public: Boolean, val boxes: Int, val nextBox: Long?,
        val epicWithin: Int, val secretWithin: Int, val owned: Int, val asks: Int, val offers: Int,
    )

    data class Owned(
        val id: Long, val kind: String, val tier: Int, val gold: Boolean, val form: Int, val serial: Int,
        val foundBy: String?, val gotAt: Long, val trades: Int, val offered: Boolean, val growAt: Long?,
    ) {
        val wild get() = Wilds.wild(kind)
        fun canGrow(now: Long) = growAt != null && growAt <= now
    }

    data class Friend(val handle: String, val state: String, val since: Long, val owned: Int) {
        val isFriend get() = state == "friend"
        val asksYou get() = state == "asks_you"
    }

    data class Trade(
        val id: Long, val status: String, val mine: Boolean, val with: String?, val give: Owned?, val want: Owned?,
        val created: Long, val expires: Long,
    ) { val open get() = status == "open" }

    data class Shown(val handle: String, val since: Long, val creatures: List<Owned>)

    /** Who a battle is against: a player's team (met while they're away), or a wild one. */
    data class Foe(val handle: String?, val wild: Boolean, val team: List<Battle.Pick>)
    data class Match(val token: String, val foe: Foe, val chance: Double)
    data class Fought(val id: Long, val won: Boolean, val reward: String?, val log: List<Battle.Ev>, val mine: List<Battle.Pick>, val foe: Foe, val left: Int = 0)
    data class Past(val id: Long, val at: Long, val away: Boolean, val friendly: Boolean, val won: Boolean, val reward: String?, val foe: Foe, val mine: List<Battle.Pick>)
    data class Record(val wins: Int, val losses: Int, val past: List<Past>)

    private var sp: SharedPreferences? = null
    private val _me = MutableStateFlow<Me?>(null)
    private val _creatures = MutableStateFlow<List<Owned>>(emptyList())
    private val _friends = MutableStateFlow<List<Friend>>(emptyList())
    private val _trades = MutableStateFlow<List<Trade>>(emptyList())
    val me: StateFlow<Me?> = _me
    val creatures: StateFlow<List<Owned>> = _creatures
    val friends: StateFlow<List<Friend>> = _friends
    val trades: StateFlow<List<Trade>> = _trades

    val available get() = Supa.ready
    val signedIn get() = Supa.session.value != null

    fun init(ctx: Context) {
        Supa.init(ctx)
        if (sp != null) return
        sp = ctx.applicationContext.getSharedPreferences("floofs_collection", Context.MODE_PRIVATE)
        runCatching { sp?.getString("me", null)?.let { _me.value = me(JSONObject(it)) } }
        runCatching { sp?.getString("creatures", null)?.let { setCreatures(JSONArray(it), save = false) } }
        Wilds.variant = { id -> best(id)?.let { it.form to it.gold } }
        Pass.init(ctx)
    }

    /** The copy of a creature that shows in the squad: the most grown, golden first. */
    fun best(kind: String): Owned? =
        _creatures.value.filter { it.kind == kind }.maxWithOrNull(compareBy<Owned>({ it.form }, { it.gold }, { -it.serial }))

    fun owns(kind: String) = _creatures.value.any { it.kind == kind }
    fun ownedKinds(): Set<String> = _creatures.value.mapTo(HashSet()) { it.kind }

    // ─────────────── calls ───────────────

    suspend fun refresh() {
        if (!signedIn) return
        Pass.refresh()
        setMe(Supa.rpc("me") as JSONObject)
        setCreatures(Supa.rpc("my_creatures") as JSONArray)
    }

    suspend fun refreshSocial() {
        if (!signedIn) return
        _friends.value = (Supa.rpc("friends") as JSONArray).list { friend(it) }
        _trades.value = (Supa.rpc("my_trades") as JSONArray).list { trade(it) }
    }

    suspend fun claimHandle(h: String) = setMe(Supa.rpc("claim_handle", JSONObject().put("handle", h)) as JSONObject)

    suspend fun setPublic(on: Boolean) = setMe(Supa.rpc("set_public", JSONObject().put("share", on)) as JSONObject)

    /** Opens a box. Returns the creature and whether it's a first. */
    suspend fun openBox(): Pair<Owned, Boolean> {
        val r = Supa.rpc("open_box") as JSONObject
        val c = owned(r)
        r.optJSONObject("me")?.let { setMe(it) }
        _creatures.value = (listOf(c) + _creatures.value).sortedWith(order)
        save()
        return c to r.optBoolean("new")
    }

    suspend fun grow(id: Long): Owned {
        val c = owned(Supa.rpc("grow", JSONObject().put("id", id)) as JSONObject)
        _creatures.value = _creatures.value.map { if (it.id == id) c else it }
        save()
        return c
    }

    suspend fun collectionOf(handle: String): Shown {
        val r = Supa.rpc("collection_of", JSONObject().put("handle", handle), signedIn = signedIn) as JSONObject
        return Shown(r.optString("handle"), time(r.opt("since")) ?: 0, r.optJSONArray("creatures").list { owned(it) })
    }

    suspend fun friendAsk(handle: String) { _friends.value = (Supa.rpc("friend_ask", JSONObject().put("handle", handle)) as JSONArray).list { friend(it) } }
    suspend fun friendAnswer(handle: String, yes: Boolean) {
        _friends.value = (Supa.rpc("friend_answer", JSONObject().put("handle", handle).put("yes", yes)) as JSONArray).list { friend(it) }
        if (yes) refresh()
    }
    suspend fun friendRemove(handle: String) { _friends.value = (Supa.rpc("friend_remove", JSONObject().put("handle", handle)) as JSONArray).list { friend(it) } }
    suspend fun block(handle: String) { Supa.rpc("block", JSONObject().put("handle", handle)); refreshSocial() }
    suspend fun report(handle: String, reason: String) { Supa.rpc("report", JSONObject().put("handle", handle).put("reason", reason)) }

    suspend fun offer(give: Long, want: Long): Trade {
        val t = trade(Supa.rpc("trade_offer", JSONObject().put("give", give).put("want", want)) as JSONObject)
        refreshSocial(); refresh()
        return t
    }
    suspend fun answer(id: Long, yes: Boolean): Trade {
        val t = trade(Supa.rpc("trade_answer", JSONObject().put("id", id).put("yes", yes)) as JSONObject)
        refreshSocial(); refresh()
        return t
    }
    suspend fun cancel(id: Long) { Supa.rpc("trade_cancel", JSONObject().put("id", id)); refreshSocial(); refresh() }

    // ─────────────── battles ───────────────

    /** The three last picked for battles (creature ids), kept on the phone. */
    var lineup: List<Long>
        get() = sp?.getString("lineup", null)?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty()
            .filter { id -> _creatures.value.any { it.id == id } }
        set(v) { sp?.edit()?.putString("lineup", v.joinToString(","))?.apply(); _lineupSet.value++ }
    private val _lineupSet = MutableStateFlow(0)
    /** Changes each time the three are picked again. */
    val lineupSet: StateFlow<Int> = _lineupSet

    /** The three to battle with: the last ones picked, topped up with the strongest. */
    fun team(): List<Owned> {
        val mine = _creatures.value
        val picked = lineup.mapNotNull { id -> mine.firstOrNull { it.id == id } }
        val rest = mine.filter { c -> picked.none { it.id == c.id } }
            .sortedWith(compareByDescending<Owned> { it.tier }.thenByDescending { it.form }.thenByDescending { it.gold })
        return (picked + rest).distinctBy { it.kind }.take(3).let { if (it.size < 3) (picked + rest).take(3) else it }
    }

    suspend fun battleFind(ids: List<Long>): Match {
        val r = Supa.rpc("battle_find", JSONObject().put("lineup", JSONArray(ids))) as JSONObject
        lineup = ids
        return Match(r.optString("token"), foe(r.optJSONObject("foe")), r.optDouble("chance", 0.5))
    }

    suspend fun battleStart(token: String): Fought = fought(Supa.rpc("battle_start", JSONObject().put("token", token)) as JSONObject)

    suspend fun battleFriend(handle: String, ids: List<Long>): Fought {
        lineup = ids
        return fought(Supa.rpc("battle_friend", JSONObject().put("handle", handle).put("lineup", JSONArray(ids))) as JSONObject)
    }

    suspend fun battles(): Record {
        val r = Supa.rpc("my_battles") as JSONObject
        val tm = r.optJSONObject("team")
        return Record(tm?.optInt("wins") ?: 0, tm?.optInt("losses") ?: 0, r.optJSONArray("battles").list { b ->
            Past(b.optLong("id"), time(b.opt("at")) ?: 0, b.optBoolean("away"), b.optBoolean("friendly"), b.optBoolean("won"),
                b.str("reward"), foe(b.optJSONObject("foe")), picks(b.optJSONArray("mine")))
        })
    }

    /** A past battle to watch again, the player on the left. */
    suspend fun battleLog(id: Long): Fought {
        val r = Supa.rpc("battle_log", JSONObject().put("id", id)) as JSONObject
        val left = r.optInt("left")
        val log = Battle.fromJson(r.optJSONArray("log") ?: JSONArray())
        val a = picks(r.optJSONArray("a")); val b = picks(r.optJSONArray("b"))
        val won = (log.lastOrNull() as? Battle.Ev.End)?.w == left
        return Fought(r.optLong("id"), won, null, log, if (left == 0) a else b, Foe(null, false, if (left == 0) b else a), left)
    }

    private fun fought(r: JSONObject): Fought {
        r.optJSONObject("me")?.let { setMe(it) }
        return Fought(r.optLong("id"), r.optBoolean("won"), r.str("reward"), Battle.fromJson(r.optJSONArray("log") ?: JSONArray()),
            picks(r.optJSONArray("mine")), foe(r.optJSONObject("foe")))
    }

    private fun foe(j: JSONObject?) = Foe(j?.str("handle"), j?.optBoolean("wild") ?: true, picks(j?.optJSONArray("team")))

    private fun picks(a: JSONArray?): List<Battle.Pick> = a.list { Battle.Pick(it.optString("kind"), it.optInt("form"), it.optBoolean("gold")) }
        .filter { Wilds.wild(it.kind) != null }

    suspend fun signOut() { Supa.signOut(); clear() }

    /** Deletes the account on the server, then everything here. */
    suspend fun deleteAccount() {
        Supa.rpc("delete_me")
        Supa.forget()
        clear()
    }

    fun clear() {
        Pass.clear()
        _me.value = null; _creatures.value = emptyList(); _friends.value = emptyList(); _trades.value = emptyList()
        sp?.edit()?.clear()?.apply()
    }

    // ─────────────── reading the server's JSON ───────────────

    private val order = compareByDescending<Owned> { it.tier }.thenByDescending { it.gotAt }

    private fun setMe(j: JSONObject) {
        _me.value = me(j)
        sp?.edit()?.putString("me", j.toString())?.apply()
    }

    private fun setCreatures(a: JSONArray, save: Boolean = true) {
        _creatures.value = a.list { owned(it) }.filter { Wilds.wild(it.kind) != null }.sortedWith(order)
        if (save) save()
    }

    private fun save() {
        val a = JSONArray()
        for (c in _creatures.value) a.put(JSONObject().put("id", c.id).put("kind", c.kind).put("tier", c.tier).put("gold", c.gold)
            .put("form", c.form).put("serial", c.serial).put("found_by", c.foundBy ?: JSONObject.NULL).put("got_at", c.gotAt)
            .put("trades", c.trades).put("offered", c.offered).put("grow_at", c.growAt ?: JSONObject.NULL))
        sp?.edit()?.putString("creatures", a.toString())?.apply()
    }

    internal fun me(j: JSONObject) = Me(
        handle = j.str("handle"), public = j.optBoolean("public", true), boxes = j.optInt("boxes"),
        nextBox = time(j.opt("next_box")), epicWithin = j.optInt("epic_within", 12), secretWithin = j.optInt("secret_within", 50),
        owned = j.optInt("owned"), asks = j.optInt("asks"), offers = j.optInt("offers"),
    )

    internal fun owned(j: JSONObject) = Owned(
        id = j.optLong("id"), kind = j.optString("kind"), tier = j.optInt("tier"), gold = j.optBoolean("gold"),
        form = j.optInt("form"), serial = j.optInt("serial"), foundBy = j.str("found_by"), gotAt = time(j.opt("got_at")) ?: 0,
        trades = j.optInt("trades"), offered = j.optBoolean("offered"), growAt = time(j.opt("grow_at")),
    )

    internal fun friend(j: JSONObject) = Friend(j.optString("handle"), j.optString("state"), time(j.opt("since")) ?: 0, j.optInt("owned"))

    internal fun trade(j: JSONObject) = Trade(
        id = j.optLong("id"), status = j.optString("status"), mine = j.optBoolean("mine"), with = j.str("with"),
        give = j.optJSONObject("give")?.let { owned(it) }, want = j.optJSONObject("want")?.let { owned(it) },
        created = time(j.opt("created_at")) ?: 0, expires = time(j.opt("expires_at")) ?: 0,
    )

    /** Server times are ISO text; the phone's own copy keeps milliseconds. */
    internal fun time(v: Any?): Long? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> v.toLong()
        is String -> runCatching { OffsetDateTime.parse(v).toInstant().toEpochMilli() }
            .recoverCatching { OffsetDateTime.parse(v.replace(' ', 'T').let { s -> if (Regex("[+-]\\d\\d$").containsMatchIn(s)) "$s:00" else s }).toInstant().toEpochMilli() }
            .getOrNull()
        else -> null
    }

    private fun JSONObject.str(k: String): String? = if (isNull(k)) null else optString(k).ifEmpty { null }
    private fun <T> JSONArray?.list(f: (JSONObject) -> T): List<T> = if (this == null) emptyList() else List(length()) { f(getJSONObject(it)) }
}
