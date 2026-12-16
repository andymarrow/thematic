package app.thematic.mall

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.thematic.character.Hat
import app.thematic.character.Look
import app.thematic.character.Member
import app.thematic.character.Worn
import app.thematic.engine.Engine
import app.thematic.net.Pass

/** What one floof (or everyone) wears from one shelf: a piece in one of its colours, or "nothing". */
data class Choice(val id: String, val way: Int = 0) {
    companion object { const val NONE = "none" }
}

/**
 * The Mall's wardrobe and dance card: who wears what (one floof, or "*" for everyone) and the moves they've learned.
 * Kept with the device's settings (the phone's "thematic", the Mac's own "floofs_mac"); worn on top of the outfits
 * from each floof's wardrobe.
 */
object Closet {
    const val EVERYONE = "*"
    private lateinit var sp: android.content.SharedPreferences

    /** target ("*" or a member id) -> shelf -> choice */
    var worn by mutableStateOf<Map<String, Map<Aisle, Choice>>>(emptyMap())
        private set
    /** Moves the floofs do of their own accord now and then, on top of what they always do. */
    var learned by mutableStateOf<Set<String>>(setOf("wiggle", "bow"))
        private set

    private var installed = false

    /** Called once at start-up (from Store.init), with where this device keeps its settings. */
    fun load(prefs: android.content.SharedPreferences) {
        sp = prefs
        worn = decode(sp.getString("closet", "") ?: "")
        learned = (sp.getString("learned", null) ?: "wiggle,bow").split(',').filter { Catalog.move(it) != null }.toSet()
        if (!installed) {
            installed = true
            // every engine (the desktop, the previews, the Mall's fitting room) dresses its floofs through here
            val base = Engine.dress
            Engine.dress = { m -> dress(base(m), m.id) }
        }
        Engine.dressVersion++
    }

    /** What [memberId] wears from [aisle]: their own pick, else everyone's, else nothing from the Mall. */
    fun choiceOf(memberId: String?, aisle: Aisle): Choice? =
        (memberId?.let { worn[it]?.get(aisle) }) ?: worn[EVERYONE]?.get(aisle)

    fun wear(target: String, aisle: Aisle, choice: Choice?) {
        val m = worn.toMutableMap()
        val shelf = (m[target] ?: emptyMap()).toMutableMap()
        if (choice == null) shelf.remove(aisle) else shelf[aisle] = choice
        if (shelf.isEmpty()) m.remove(target) else m[target] = shelf
        // something for everyone replaces each floof's own pick on that shelf
        if (target == EVERYONE) for (k in m.keys.toList()) if (k != EVERYONE) {
            val s = m[k]!!.toMutableMap(); s.remove(aisle); if (s.isEmpty()) m.remove(k) else m[k] = s
        }
        worn = m
        save()
        Engine.dressVersion++
    }

    fun teach(id: String, on: Boolean) {
        learned = if (on) learned + id else learned - id
        if (!::sp.isInitialized) return
        sp.edit().putString("learned", learned.joinToString(",")).apply()
    }

    /** Free pieces for everyone; the rest with the pass (or while nothing is on sale). */
    fun open(p: Piece) = p.free || Pass.has
    fun open(m: MoveDef) = m.free || Pass.has

    /** [look] with this floof's Mall clothes on (pieces that need the pass only while it's on). */
    fun dress(look: Look, memberId: String): Look {
        if (worn.isEmpty()) return look
        var l = look
        for (aisle in Aisle.values()) {
            val ch = choiceOf(memberId, aisle) ?: continue
            l = put(l, aisle, ch)
        }
        return l
    }

    /** [l] with one choice from [aisle] put on (or that shelf taken off). [trying]: in the fitting room, locked or not. */
    fun put(l: Look, aisle: Aisle, ch: Choice, trying: Boolean = false): Look {
        if (ch.id == Choice.NONE) {
            return if (aisle == Aisle.HATS) l.copy(hat = Hat.NONE)
            else l.copy(wear = l.wear.filter { Catalog.aisleOf(it.wear) != aisle })
        }
        val p = Catalog.piece(ch.id) ?: return l
        if ((!trying && !open(p)) || !Catalog.fits(p, l)) return l
        val w = p.ways.getOrElse(ch.way) { p.ways.first() }
        p.hat?.let { return l.copy(hat = it, hatColor = w.c1) }
        val wear = p.wear ?: return l
        val keep = l.wear.filter { Catalog.aisleOf(it.wear) != aisle && it.wear != wear }
        return l.copy(wear = keep + Worn(wear, w.c1, w.c2, w.c3))
    }

    /** Everything a floof can wear on top of its look, for the fitting room's chips. */
    fun wornBy(member: Member): List<Pair<Aisle, Choice>> =
        Aisle.values().mapNotNull { a -> choiceOf(member.id, a)?.let { a to it } }

    private fun save() { if (::sp.isInitialized) sp.edit().putString("closet", encode(worn)).apply() }

    private fun encode(m: Map<String, Map<Aisle, Choice>>): String =
        m.flatMap { (t, s) -> s.map { (a, c) -> "$t|${a.name}|${c.id}|${c.way}" } }.joinToString(";")

    private fun decode(s: String): Map<String, Map<Aisle, Choice>> {
        val out = HashMap<String, HashMap<Aisle, Choice>>()
        for (e in s.split(';')) {
            val p = e.split('|'); if (p.size != 4) continue
            val a = runCatching { Aisle.valueOf(p[1]) }.getOrNull() ?: continue
            if (p[2] != Choice.NONE && Catalog.piece(p[2]) == null) continue
            out.getOrPut(p[0]) { HashMap() }[a] = Choice(p[2], p[3].toIntOrNull() ?: 0)
        }
        return out
    }
}
