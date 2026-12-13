package app.thematic.battle

import app.thematic.character.Element
import app.thematic.character.Gift
import app.thematic.character.Kind
import app.thematic.character.Wild
import app.thematic.character.Wilds
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Battles: three on three, one pair on stage at a time, and nobody presses anything once it starts.
 * Every creature boops, and every few turns uses its own power instead.
 *
 * The server runs exactly the same rules (supabase/battle.sql) from its own seed and decides who won;
 * the phone only plays back what happened. BattleParityTest checks both give the same battle for the
 * same seed, number for number, so keep the two in step: same order of dice, same sums, same rounding.
 */
enum class Status(val key: String) {
    SOGGY("soggy"),    // its next two goes hit a quarter softer
    CHILLY("chilly"),  // its next two goes come second, and a little softer
    SLEEPY("sleepy"),  // may nod off instead of its next go
    DIZZY("dizzy"),    // its next two boops may miss
    TOASTY("toasty"),  // a little pep off at the end of the next three rounds
    HUSHED("hushed"),  // its power comes two goes later
    STILL("still");    // misses its next go altogether

    companion object { fun of(k: String?) = entries.firstOrNull { it.key == k } }
}

/**
 * What a creature does with its power. Every one is worth about one and a half boops, so no power is
 * simply better; they're different ways to win.
 */
data class Move(
    val id: String,
    val word: String,
    val hits: Int = 1, val mult: Double = 1.0, val sure: Boolean = false, val status: Status? = null,
    val guard: Double = 0.0, val guardN: Int = 0,
    val evade: Double = 0.0, val evadeN: Int = 0,
    val heal: Double = 0.0,
    val buff: Double = 0.0, val buffN: Int = 0,
    val lucky: Boolean = false,
    val shift: Int = 0,
)

object Moves {
    // commons: what the animal itself would do
    val POUNCE = Move("pounce", "Pounce", mult = 1.6)
    val ROMP = Move("romp", "Romp", hits = 2, mult = 0.8)
    val THUMP = Move("thump", "Thump", sure = true, status = Status.DIZZY)
    val PUFF = Move("puff", "Puff up", guard = 0.5, guardN = 1)
    val SPLASH = Move("splash", "Splash", status = Status.SOGGY)
    val CHILL = Move("chill", "Chill", heal = 0.15)
    val STAND = Move("stand", "Stand tall", buff = 1.4, buffN = 2)

    private val byGift: Map<Gift, Move> = mapOf(
        Gift.GLOW to Move("glow", "Glow", mult = 1.1, status = Status.DIZZY),
        Gift.BUBBLES to Move("bubbles", "Bubbles", guard = 0.5, guardN = 1),
        Gift.BLOOM to Move("bloom", "Bloom", heal = 0.15),
        Gift.FROST to Move("frost", "Frost", status = Status.CHILLY, mult = 1.2),
        Gift.SPARKS to Move("sparks", "Sparks", mult = 1.3, status = Status.TOASTY),
        Gift.BREEZE to Move("breeze", "Breeze", mult = 1.4, status = Status.HUSHED),
        Gift.RAIN to Move("rain", "Rain", mult = 1.3, status = Status.SOGGY),
        Gift.FLY to Move("fly", "Fly", evade = 0.6, evadeN = 1),
        Gift.BLINK to Move("blink", "Blink", mult = 1.4, sure = true),
        Gift.THUNDER to Move("thunder", "Thunder", mult = 1.5, status = Status.HUSHED),
        Gift.VANISH to Move("vanish", "Vanish", mult = 0.8, evade = 0.45, evadeN = 2),
        Gift.TELEPORT to Move("teleport", "Teleport", mult = 1.2, evade = 0.5, evadeN = 1),
        Gift.GIANT to Move("giant", "Giant", buff = 1.3, buffN = 2),
        Gift.TINY to Move("tiny", "Tiny", evade = 0.3, evadeN = 2),
        Gift.SHIELD to Move("shield", "Shield", guard = 0.5, guardN = 1),
        Gift.ZOOM to Move("zoom", "Zoom", hits = 2, mult = 0.8),
        Gift.COPIES to Move("copies", "Copies", hits = 3, mult = 0.5),
        Gift.QUAKE to Move("quake", "Quake", sure = true, status = Status.DIZZY),
        Gift.HEAL to Move("heal", "Heal", heal = 0.15),
        Gift.LIFT to Move("lift", "Lift", mult = 1.4, sure = true),
        Gift.ECHO to Move("echo", "Echo", mult = 1.4, status = Status.HUSHED),
        Gift.STILL to Move("still", "Freeze time", mult = 0.6, status = Status.STILL),
        Gift.CLOVER to Move("clover", "Lucky", mult = 1.1, lucky = true),
        Gift.FIREFLIES to Move("fireflies", "Fireflies", hits = 3, mult = 0.5),
        Gift.CHARM to Move("charm", "Charm", mult = 1.1, status = Status.SLEEPY),
        Gift.STRETCH to Move("stretch", "Stretch", mult = 1.4, sure = true),
        Gift.FLOAT to Move("float", "Moon hop", evade = 0.6, evadeN = 1),
        Gift.STONE to Move("stone", "Stone", hits = 0, guard = 0.8, guardN = 2),
        Gift.STARFALL to Move("starfall", "Starfall", mult = 1.4, lucky = true),
        Gift.SHAPESHIFT to Move("shapeshift", "Shapeshift", mult = 1.4, shift = 3),
    )

    fun of(w: Wild): Move = byGift[w.gift] ?: when (w.breed.kind) {
        Kind.CAT -> POUNCE
        Kind.DOG -> ROMP
        Kind.BUNNY -> THUMP
        Kind.HAMSTER -> PUFF
        Kind.OTTER -> SPLASH
        Kind.CAPYBARA -> CHILL
        Kind.RED_PANDA -> STAND
    }

    val all: List<Move> get() = listOf(POUNCE, ROMP, THUMP, PUFF, SPLASH, CHILL, STAND) + byGift.values
}

/** Dice that roll the same on the phone and on the server: Park and Miller's "minimal standard". */
class Dice(seed: Long) {
    private var s: Long = 1 + Math.floorMod(seed, 2147483646L)
    fun next(): Double { s = s * 48271L % 2147483647L; return s / 2147483647.0 }
}

object Battle {
    const val ROUNDS = 24
    const val SPARKLE_ROUND = 6
    val TIER = doubleArrayOf(1.0, 1.045, 1.085, 1.14)
    val FORM = doubleArrayOf(1.0, 1.03, 1.06)
    const val GOLD = 1.01

    /** One creature as it goes into a battle. */
    data class Pick(val kind: String, val form: Int, val gold: Boolean)

    data class Hit(val d: Int, val miss: Boolean, val lucky: Boolean, val block: Int)

    sealed class Ev {
        data class In(val s: Int, val i: Int) : Ev()
        data class Up(val s: Int) : Ev()
        data class Act(val s: Int, val gift: Boolean, val hits: List<Hit>, val heal: Int, val st: Status?, val pep: IntArray) : Ev()
        data class Skip(val s: Int, val why: Status) : Ev()
        data class Tick(val s: Int, val d: Int, val pep: IntArray) : Ev()
        data class Nap(val s: Int) : Ev()
        data class End(val w: Int, val r: Int) : Ev()
    }

    data class Result(val winner: Int, val rounds: Int, val log: List<Ev>)

    /** Multiplier for a creature's tier, growth and coat. */
    fun mult(tier: Int, form: Int, gold: Boolean): Double {
        var m = TIER[tier] * FORM[form]
        m *= if (gold) GOLD else 1.0
        return m
    }

    /** How strong a team looks, for matching it with another (not used in the battle itself). */
    fun score(team: List<Pick>): Int = team.sumOf { p ->
        val w = Wilds.wild(p.kind) ?: return@sumOf 0
        floor(100.0 * mult(w.tier.rank, p.form, p.gold) + 0.5).toInt()
    }

    /** The chance the first team wins, from the two scores (fitted on many simulated battles). */
    fun chance(a: List<Pick>, b: List<Pick>): Double = 1.0 / (1.0 + 10.0.pow(-(score(a) - score(b)) / 45.0))

    class Fighter(p: Pick) {
        val w: Wild = Wilds.wild(p.kind) ?: error("unknown creature ${p.kind}")
        val move = Moves.of(w)
        val elem: Element = w.element
        val tier = w.tier.rank
        val form = p.form.coerceIn(0, 2)
        val gold = p.gold
        private val m = mult(tier, form, gold)
        val maxPep = floor(w.pep * m + 0.5).toInt()
        val pow = w.pow10 / 10.0 * m
        val pace = w.pace
        var pep = maxPep
        var cd = 1
        var status: Status? = null; var statusLeft = 0; var dizzyN = 0
        var guard = 0.0; var guardN = 0
        var evade = 0.0; var evadeN = 0
        var buff = 0.0; var buffN = 0
        var luckyNext = false
        var shiftLeft = 0
        var sparkLeft = 0; var fluff = 0
    }

    fun run(seed: Long, a: List<Pick>, b: List<Pick>): Result {
        require(a.isNotEmpty() && b.isNotEmpty())
        val dice = Dice(seed)
        val teams = arrayOf(a.map { Fighter(it) }, b.map { Fighter(it) })
        val at = intArrayOf(0, 0)
        // the team's star: its rarest, most grown creature (the first of equals) sparkles up once
        val star = IntArray(2) { s ->
            var best = 0
            for (i in teams[s].indices) {
                val f = teams[s][i]; val g = teams[s][best]
                if (f.tier * 10 + f.form * 2 + (if (f.gold) 1 else 0) > g.tier * 10 + g.form * 2 + (if (g.gold) 1 else 0)) best = i
            }
            best
        }
        val used = BooleanArray(2)
        val log = ArrayList<Ev>()
        fun cur(s: Int) = teams[s][at[s]]
        fun peps() = intArrayOf(cur(0).pep, cur(1).pep)
        log += Ev.In(0, 0); log += Ev.In(1, 0)

        fun elemMult(me: Fighter, foe: Fighter): Double {
            var e = me.elem
            if (me.shiftLeft > 0 && foe.elem != Element.STAR) e = foe.elem.beatenBy!!
            return if (e.beats == foe.elem) 1.08 else if (foe.elem.beats == e) 0.93 else 1.0
        }

        fun hit(me: Fighter, foe: Fighter, mult: Double, sure: Boolean): Hit {
            var miss = false
            if (!sure) {
                if (foe.evadeN > 0) { foe.evadeN--; if (dice.next() < foe.evade) miss = true }
                if (!miss && me.dizzyN > 0) { me.dizzyN--; if (dice.next() < 0.3) miss = true }
                if (!miss && dice.next() < 0.1) miss = true
            }
            if (miss) return Hit(0, true, false, 0)
            val roll = 0.75 + 0.25 * dice.next()
            val lucky = if (me.luckyNext) { me.luckyNext = false; true } else dice.next() < 0.1
            var p = me.pow
            if (me.sparkLeft > 0) p *= 1.3
            if (me.buffN > 0) { p *= me.buff; me.buffN-- }
            if (me.status == Status.SOGGY) p *= 0.75
            if (me.status == Status.CHILLY) p *= 0.9
            val e = elemMult(me, foe)
            var d = floor(p * mult * e * roll * (if (lucky) 1.5 else 1.0) + 0.5).toInt()
            if (d < 1) d = 1
            var blocked = 0
            if (foe.guardN > 0) { blocked = floor(d * foe.guard + 0.5).toInt(); d -= blocked; foe.guardN-- }
            if (foe.fluff > 0) { val k = min(foe.fluff, d); foe.fluff -= k; d -= k; blocked += k }
            foe.pep = max(0, foe.pep - d)
            return Hit(d, false, lucky, blocked)
        }

        fun apply(f: Fighter, st: Status) {
            f.status = st
            f.statusLeft = if (st == Status.TOASTY) 3 else 2
            f.dizzyN = if (st == Status.DIZZY) 2 else 0
            if (st == Status.HUSHED) f.cd += 2
        }

        fun after(me: Fighter) {
            if (me.sparkLeft > 0) { me.sparkLeft--; if (me.sparkLeft == 0) me.fluff = 0 }
            if (me.shiftLeft > 0) me.shiftLeft--
            // a feeling lasts for its own next two goes, however slow or quick it is
            val st = me.status
            if (st != null && st != Status.TOASTY && st != Status.SLEEPY && st != Status.STILL) {
                me.statusLeft--
                if (me.statusLeft <= 0) { me.status = null; me.dizzyN = 0 }
            }
        }

        fun act(s: Int, me: Fighter, foe: Fighter) {
            if (me.status == Status.STILL) { me.status = null; log += Ev.Skip(s, Status.STILL); after(me); return }
            if (me.status == Status.SLEEPY) {
                me.status = null
                if (dice.next() < 0.5) { log += Ev.Skip(s, Status.SLEEPY); after(me); return }
            }
            val m = me.move
            val want = me.cd <= 0 && (m.heal <= 0.0 || me.pep < me.maxPep * 0.6)
            if (want) {
                var heal = 0
                if (m.heal > 0.0) {
                    heal = min(me.maxPep - me.pep, floor(me.maxPep * m.heal + 0.5).toInt())
                    me.pep += heal
                    me.status = null; me.dizzyN = 0
                }
                if (m.guardN > 0) { me.guard = m.guard; me.guardN = m.guardN }
                if (m.evadeN > 0) { me.evade = m.evade; me.evadeN = m.evadeN }
                if (m.shift > 0) me.shiftLeft = m.shift
                val hits = ArrayList<Hit>()
                var landed = false
                for (i in 0 until m.hits) {
                    if (foe.pep <= 0) break
                    val h = hit(me, foe, m.mult, m.sure)
                    hits += h
                    if (!h.miss) landed = true
                }
                var st: Status? = null
                if (m.status != null && landed && foe.pep > 0) { apply(foe, m.status); st = m.status }
                if (m.buffN > 0) { me.buff = m.buff; me.buffN = m.buffN }
                if (m.lucky) me.luckyNext = true
                me.cd = 2
                log += Ev.Act(s, true, hits, heal, st, peps())
            } else {
                val h = hit(me, foe, 1.0, false)
                if (me.cd > 0) me.cd--
                log += Ev.Act(s, false, listOf(h), 0, null, peps())
            }
            if (foe.pep <= 0) log += Ev.Nap(1 - s)
            after(me)
        }

        var winner = -1
        var round = 0
        while (round < ROUNDS) {
            round++
            for (s in 0..1) if (!used[s] && round >= SPARKLE_ROUND && at[s] == star[s]) {
                used[s] = true
                val f = cur(s); f.sparkLeft = 2; f.fluff = 20
                log += Ev.Up(s)
            }
            val f0 = cur(0); val f1 = cur(1)
            val p0 = f0.pace - (if (f0.status == Status.CHILLY) 15 else 0)
            val p1 = f1.pace - (if (f1.status == Status.CHILLY) 15 else 0)
            val first = if (p0 > p1) 0 else if (p1 > p0) 1 else if (dice.next() < 0.5) 0 else 1
            for (k in 0..1) {
                val s = if (k == 0) first else 1 - first
                val me = cur(s); val foe = cur(1 - s)
                if (me.pep <= 0 || foe.pep <= 0) continue
                act(s, me, foe)
            }
            // end of the round: toasty ones lose a little, feelings wear off
            for (s in 0..1) {
                val f = cur(s)
                if (f.pep > 0 && f.status == Status.TOASTY) {
                    val d = floor(f.maxPep * 0.05 + 0.5).toInt()
                    f.pep = max(0, f.pep - d)
                    log += Ev.Tick(s, d, peps())
                    if (f.pep <= 0) log += Ev.Nap(s)
                    f.statusLeft--
                    if (f.statusLeft <= 0) f.status = null
                }
            }
            // whoever is napping makes way for the next one
            val out = BooleanArray(2)
            for (s in 0..1) if (cur(s).pep <= 0) {
                if (at[s] + 1 >= teams[s].size) out[s] = true
                else { at[s]++; log += Ev.In(s, at[s]) }
            }
            if (out[0] || out[1]) {
                winner = if (out[0] && out[1]) (if (dice.next() < 0.5) 0 else 1) else if (out[0]) 1 else 0
                break
            }
        }
        if (winner < 0) {
            // out of time: the team with more pep left wins
            val sc = DoubleArray(2)
            for (s in 0..1) for (i in at[s] until teams[s].size) { val f = teams[s][i]; sc[s] += f.pep.toDouble() / f.maxPep }
            winner = if (sc[0] > sc[1]) 0 else if (sc[1] > sc[0]) 1 else if (dice.next() < 0.5) 0 else 1
        }
        log += Ev.End(winner, round)
        return Result(winner, round, log)
    }

    // ─────────────── the battle as JSON (the same shape the server sends) ───────────────

    fun toJson(log: List<Ev>): String = buildString {
        append('[')
        log.forEachIndexed { i, e ->
            if (i > 0) append(',')
            when (e) {
                is Ev.In -> append("""{"k":"in","s":${e.s},"i":${e.i}}""")
                is Ev.Up -> append("""{"k":"up","s":${e.s}}""")
                is Ev.Act -> {
                    append("""{"k":"act","s":${e.s},"g":${if (e.gift) 1 else 0},"h":[""")
                    e.hits.forEachIndexed { j, h ->
                        if (j > 0) append(',')
                        append("""{"d":${h.d},"m":${if (h.miss) 1 else 0},"l":${if (h.lucky) 1 else 0},"b":${h.block}}""")
                    }
                    append("""],"heal":${e.heal},"st":${e.st?.let { "\"${it.key}\"" } ?: "null"},"p":[${e.pep[0]},${e.pep[1]}]}""")
                }
                is Ev.Skip -> append("""{"k":"skip","s":${e.s},"why":"${e.why.key}"}""")
                is Ev.Tick -> append("""{"k":"tick","s":${e.s},"d":${e.d},"p":[${e.pep[0]},${e.pep[1]}]}""")
                is Ev.Nap -> append("""{"k":"nap","s":${e.s}}""")
                is Ev.End -> append("""{"k":"end","w":${e.w},"r":${e.r}}""")
            }
        }
        append(']')
    }

    /** Reads a battle the server sent back. */
    fun fromJson(a: org.json.JSONArray): List<Ev> = List(a.length()) { i ->
        val o = a.getJSONObject(i)
        val s = o.optInt("s")
        when (o.getString("k")) {
            "in" -> Ev.In(s, o.getInt("i"))
            "up" -> Ev.Up(s)
            "act" -> {
                val h = o.getJSONArray("h")
                val p = o.getJSONArray("p")
                Ev.Act(
                    s, o.optInt("g") == 1,
                    List(h.length()) { j -> h.getJSONObject(j).let { Hit(it.getInt("d"), it.optInt("m") == 1, it.optInt("l") == 1, it.optInt("b")) } },
                    o.optInt("heal"), Status.of(if (o.isNull("st")) null else o.optString("st")), intArrayOf(p.getInt(0), p.getInt(1)),
                )
            }
            "skip" -> Ev.Skip(s, Status.of(o.getString("why")) ?: Status.STILL)
            "tick" -> o.getJSONArray("p").let { p -> Ev.Tick(s, o.getInt("d"), intArrayOf(p.getInt(0), p.getInt(1))) }
            "nap" -> Ev.Nap(s)
            else -> Ev.End(o.optInt("w"), o.optInt("r"))
        }
    }
}
