package app.thematic.net

import org.json.JSONArray
import org.json.JSONObject

/**
 * What people write in from Settings (a character they wish for, or anything else), and the inbox
 * the people who run Floofs read it in. Anyone can write, signed in or not; only an admin can read.
 */
object Notes {
    const val MAX = 600

    data class Note(val id: Long, val wish: Boolean, val body: String, val app: String?, val at: Long, val done: Boolean, val from: String?, val pass: Boolean)
    data class Counts(val open: Int, val wishes: Int, val players: Int, val passes: Int)

    /** Sends a note. Throws [Supa.Fail]: "limit" (five a day), "too_short", "offline"… */
    suspend fun send(wish: Boolean, body: String, version: String) {
        val args = JSONObject().put("kind", if (wish) "wish" else "feedback").put("body", body.trim().take(MAX))
            .put("device", Pass.device()).put("app", version)
        Supa.rpc("note_send", args, signedIn = Supa.session.value != null)
    }

    suspend fun list(openOnly: Boolean, before: Long? = null): List<Note> {
        val args = JSONObject().put("open_only", openOnly).put("before", before ?: JSONObject.NULL)
        val a = Supa.rpc("notes_list", args) as? JSONArray ?: return emptyList()
        return List(a.length()) { note(a.getJSONObject(it)) }
    }

    suspend fun done(id: Long, done: Boolean) { Supa.rpc("note_done", JSONObject().put("id", id).put("done", done)) }
    suspend fun delete(id: Long) { Supa.rpc("note_delete", JSONObject().put("id", id)) }

    suspend fun counts(): Counts {
        val j = Supa.rpc("inbox_counts") as JSONObject
        return Counts(j.optInt("open"), j.optInt("wishes"), j.optInt("players"), j.optInt("passes"))
    }

    /** Gives (or takes back) the pass by Floofs name. */
    suspend fun gift(handle: String, give: Boolean) {
        Supa.rpc("pass_gift", JSONObject().put("handle", handle.trim().removePrefix("@").lowercase()).put("give", give))
    }

    /**
     * Gives (or takes back) the pass: [who] is a Floofs name, an email or an account id. An email with no
     * account yet waits until someone signs up with it. Answers given, already, waiting, ended, none or paid
     * (a paid pass is only ever ended by a refund).
     */
    suspend fun give(who: String, give: Boolean): String {
        val w = who.trim()
        return try {
            (Supa.rpc("pass_give", JSONObject().put("who", w).put("give", give)) as? JSONObject)?.optString("how").orEmpty()
        } catch (f: Supa.Fail) {
            // the database hasn't had its update yet: names still work the old way
            if (f.key != "missing" || (w.contains('@') && !w.startsWith("@")) || w.length > 24) throw f
            gift(w, give)
            if (give) "given" else "ended"
        }
    }

    internal fun note(j: JSONObject) = Note(
        id = j.optLong("id"), wish = j.optString("kind") == "wish", body = j.optString("body"),
        app = if (j.isNull("app")) null else j.optString("app"), at = Account.time(j.opt("at")) ?: 0,
        done = j.optBoolean("done"), from = if (j.isNull("from")) null else j.optString("from"), pass = j.optBoolean("pass"),
    )
}
