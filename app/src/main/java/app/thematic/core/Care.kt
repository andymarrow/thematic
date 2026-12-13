package app.thematic.core

import android.content.Context
import android.content.SharedPreferences
import app.thematic.character.Member
import app.thematic.character.Prop
import app.thematic.character.Species
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/*
 * Care: each character has a little life of its own.
 *
 *  food   0..100  goes down over the day; snacks fill it. Eating while already stuffed adds weight.
 *  clean  0..100  slowly gets grubby (faster after playing or a workout); a bath makes it 100.
 *  fun    0..100  drops when nobody plays; play, pats on the home screen and treats lift it.
 *  weight 0..100  under 25 is fit; over that they look chubby and a workout appears.
 *
 * Nothing ever dies or runs away: low states are shown as wishes, never as guilt.
 */

enum class Need(val emoji: String, val label: String, val hue: Long) {
    FOOD("🍓", "Food", 0xFFFF9F6B),
    CLEAN("🧼", "Bath", 0xFF5CC8FF),
    FUN("🧸", "Play", 0xFFFF6FA8),
    FIT("🏃", "Workout", 0xFF3DDC97),
}

enum class Snack(val emoji: String, val label: String, val prop: Prop, val food: Float, val weight: Float, val fun_: Float, val tag: String?) {
    BERRIES("🍓", "Berries", Prop.STRAWBERRY, 14f, 0f, 2f, "healthy"),
    RICE("🍙", "Rice ball", Prop.ONIGIRI, 26f, 2f, 3f, null),
    COOKIE("🍪", "Cookie", Prop.COOKIE, 18f, 6f, 10f, "treat"),
    ICECREAM("🍦", "Gelato", Prop.ICECREAM, 16f, 9f, 16f, "treat"),
    FISH("🐟", "Fish", Prop.FISH, 22f, 2f, 6f, null),
    CARROT("🥕", "Carrot", Prop.CARROT, 16f, 0f, 4f, "healthy");

    companion object {
        /** The tray for one character: their favourite first, then the usual four. */
        fun menu(s: Species): List<Snack> {
            val fav = entries.first { it.prop == Care.favourite(s) }
            return listOf(fav) + listOf(BERRIES, RICE, COOKIE, ICECREAM).filter { it != fav }
        }
    }
}

enum class Toy(val emoji: String, val label: String, val prop: Prop, val fun_: Float) {
    BALL("⚽", "Ball", Prop.NONE, 16f),
    YARN("🧶", "Yarn", Prop.YARN, 14f),
    MUSIC("🎵", "Dance", Prop.MUSIC, 12f),
}

/** One character's care state. [at] is when these numbers were true; [decayed] brings them up to now. */
data class CareState(
    val food: Float = 78f,
    val clean: Float = 92f,
    val fun_: Float = 74f,
    val weight: Float = 12f,
    val xp: Int = 0,
    val at: Long = 0L,
    val born: Long = 0L,
    val memories: Map<String, Long> = emptyMap(),
    val counts: Map<String, Int> = emptyMap(),
    /** XP earned today per action, for the soft daily cap. Key "day:action". */
    val todayXp: Map<String, Int> = emptyMap(),
) {
    val level get() = Care.level(xp)
    val chub get() = ((weight - 22f) / 55f).coerceIn(0f, 1f)
    val dirt get() = ((70f - clean) / 70f).coerceIn(0f, 1f)
    val chubby get() = weight >= 25f
    fun count(k: String) = counts[k] ?: 0

    fun value(n: Need) = when (n) {
        Need.FOOD -> food
        Need.CLEAN -> clean
        Need.FUN -> fun_
        Need.FIT -> 100f - weight.coerceIn(0f, 100f)
    }

    /** Words, in their own voice. Numbers only where they're a reward. */
    fun word(n: Need) = when (n) {
        Need.FOOD -> when { food < 20f -> "Starving!"; food < 45f -> "Peckish"; food < 88f -> "Full & happy"; else -> "Stuffed" }
        Need.CLEAN -> when { clean < 20f -> "Stinky!"; clean < 45f -> "A bit grubby"; clean < 80f -> "Clean enough"; else -> "Squeaky clean" }
        Need.FUN -> when { fun_ < 25f -> "So bored"; fun_ < 50f -> "Wants to play"; fun_ < 80f -> "Happy"; else -> "Bouncy" }
        Need.FIT -> when { weight < 25f -> "In shape"; weight < 55f -> "Chubby"; else -> "Very round" }
    }

    fun low(n: Need) = when (n) {
        Need.FOOD -> food < 45f
        Need.CLEAN -> clean < 45f
        Need.FUN -> fun_ < 50f
        Need.FIT -> weight >= 25f
    }

    /** The one thing they'd ask for right now. */
    fun wish(): Pair<Need?, String> = when {
        food < 25f -> Need.FOOD to "So hungry… snack?"
        clean < 25f -> Need.CLEAN to "I smell funny. Bath?"
        food < 45f -> Need.FOOD to "A little peckish"
        clean < 45f -> Need.CLEAN to "Bath time?"
        fun_ < 40f -> Need.FUN to "Play with me?"
        weight >= 55f -> Need.FIT to "Let's work out!"
        food >= 92f -> null to "Too full to move"
        weight >= 25f -> Need.FIT to "Feeling a bit round"
        fun_ > 80f && clean > 80f -> null to "Best day ever ✨"
        else -> null to "Life is good"
    }

    fun mostUrgent(): Need? {
        val order = listOf(Need.FOOD, Need.CLEAN, Need.FUN, Need.FIT)
        return order.filter { low(it) }.minByOrNull { if (it == Need.FIT) 60f else value(it) }
    }
}

/** What an action did, so the UI can celebrate it. */
data class CareResult(
    val xp: Int = 0,
    val leveledTo: Int? = null,
    val memories: List<Memory> = emptyList(),
    val note: String? = null,
)

data class Memory(val id: String, val emoji: String, val title: String, val story: String, val hint: String, val act: app.thematic.engine.Act, val prop: Prop = Prop.NONE) {
    fun told(name: String) = story.replace("{name}", name)
}

/** One of today's three goals. */
data class Goal(val id: String, val text: String, val emoji: String, val need: Int, val xp: Int, val memberId: String? = null)

data class Progress(
    val streak: Int = 0,
    val best: Int = 0,
    val lastDay: Long = -1L,
    val freezes: Int = 0,
    /** Days (epoch day) with care, and days saved by a freeze. Recent ones only. */
    val days: Set<Long> = emptySet(),
    val frozen: Set<Long> = emptySet(),
    val goalDay: Long = -1L,
    val goals: List<Goal> = emptyList(),
    val goalProgress: Map<String, Int> = emptyMap(),
    val goalDone: Set<String> = emptySet(),
)

object Care {
    // per hour
    const val FOOD_DECAY = 4.5f
    const val CLEAN_DECAY = 2.6f
    const val FUN_DECAY = 3.5f
    const val WEIGHT_BURN = 0.6f

    val MEMORIES = listOf(
        Memory("first_snack", "🍓", "First snack", "{name} ate it in one bite, then stared at you for more.", "Feed them once", app.thematic.engine.Act.EAT, Prop.STRAWBERRY),
        Memory("first_bath", "🧼", "First bath", "{name} pretended to hate it for exactly four seconds.", "Give them a bath", app.thematic.engine.Act.GIGGLE),
        Memory("playtime", "🎾", "Playtime", "{name} chased the ball, missed it, and acted like that was the plan.", "Play together", app.thematic.engine.Act.PLAY),
        Memory("chubby", "🍰", "Getting round", "Too many treats. {name} says it's just fluff.", "Feed them while they're full…", app.thematic.engine.Act.EAT, Prop.ICECREAM),
        Memory("back_in_shape", "💪", "Back in shape", "Ten jumps later, {name} feels light as a feather.", "Finish a workout", app.thematic.engine.Act.CELEBRATE),
        Memory("tumble", "🙃", "The great tumble", "You held your phone sideways. {name} fell off and cried a little. Then laughed about it.", "Hold your phone sideways…", app.thematic.engine.Act.DIZZY),
        Memory("charge", "🔌", "Charging buddies", "{name} hugged the battery the whole time you were plugged in.", "Charge your phone", app.thematic.engine.Act.CHARGE, Prop.PLUG),
        Memory("delivery", "💌", "Special delivery", "{name} carried your notification like it was treasure.", "Get a notification", app.thematic.engine.Act.DELIVER, Prop.LETTER),
        Memory("night_owl", "🌙", "Night owl", "You were both up way too late. {name} won't tell anyone.", "Use your phone after midnight", app.thematic.engine.Act.YAWN),
        Memory("shake", "🌀", "Shaken up", "You shook the phone. {name} saw stars for a while.", "Shake your phone", app.thematic.engine.Act.DIZZY),
        Memory("pats", "🤗", "Pat pat pat", "Twenty pats on the home screen. {name} keeps count.", "Pat them on your home screen", app.thematic.engine.Act.LOVE),
        Memory("best_friends", "💖", "Best friends", "Level 5. {name} now waits for you when you unlock the phone.", "Reach level 5", app.thematic.engine.Act.LOVE, Prop.HEART),
        Memory("playdate", "🤝", "First playdate", "{name} met a friend down on the home screen and they didn't stop playing.", "Turn on Free roam and wait…", app.thematic.engine.Act.HUG),
        Memory("champion", "🏆", "Champion", "{name} won at football and did a little lap of honour.", "Win a football game", app.thematic.engine.Act.CELEBRATE),
    )
    fun memory(id: String) = MEMORIES.firstOrNull { it.id == id }

    /** Level n starts at 15·n·(n−1) XP: 0, 30, 90, 180, 300, 450… */
    fun level(xp: Int): Int = floor((1.0 + sqrt(1.0 + 4.0 * xp / 15.0)) / 2.0).toInt().coerceAtLeast(1)
    fun xpFor(level: Int): Int = 15 * level * (level - 1)

    fun day(now: Long): Long = Math.floorDiv(now + java.util.TimeZone.getDefault().getOffset(now), 86_400_000L)

    // ------------------------------------------------------------------ store

    private lateinit var sp: SharedPreferences
    private val _version = MutableStateFlow(0)
    /** Bumps on every change, so screens and the widget can refresh. */
    val version: StateFlow<Int> = _version.asStateFlow()
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()
    private val cache = HashMap<String, CareState>()
    var clock: () -> Long = { System.currentTimeMillis() }
    /** Called after any change (the widget listens). */
    var onChanged: (() -> Unit)? = null

    fun init(ctx: Context) {
        if (::sp.isInitialized) return
        sp = ctx.applicationContext.getSharedPreferences("care", Context.MODE_PRIVATE)
        _progress.value = readProgress()
    }

    val ready get() = ::sp.isInitialized

    /** Current state with time applied (doesn't save). */
    fun get(id: String, now: Long = clock()): CareState = decayed(raw(id, now), now)

    @Synchronized
    private fun raw(id: String, now: Long): CareState = cache.getOrPut(id) {
        val s = if (ready) sp.getString("c.$id", null) else null
        s?.let { parse(it) } ?: CareState(at = now, born = now)
    }

    fun decayed(c: CareState, now: Long): CareState {
        val h = ((now - c.at) / 3_600_000f).coerceIn(0f, 96f)
        if (h <= 0f) return c
        return c.copy(
            food = (c.food - FOOD_DECAY * h).coerceAtLeast(0f),
            clean = (c.clean - CLEAN_DECAY * h).coerceAtLeast(0f),
            fun_ = (c.fun_ - FUN_DECAY * h).coerceAtLeast(0f),
            // they burn it off slowly while they're not stuffed
            weight = if (c.food < 70f) (c.weight - WEIGHT_BURN * h).coerceAtLeast(0f) else c.weight,
            at = now,
        )
    }

    private fun put(id: String, c: CareState) {
        synchronized(this) { cache[id] = c }
        if (ready) sp.edit().putString("c.$id", write(c)).apply()
        _version.value++
        onChanged?.invoke()
    }

    // ------------------------------------------------------------------ actions

    private fun gain(c: CareState, action: String, xp: Int, cap: Int, now: Long): Pair<CareState, Int> {
        val key = "${day(now)}:$action"
        val today = c.todayXp.filterKeys { it.startsWith("${day(now)}:") }
        val used = today[key] ?: 0
        val got = min(xp, max(0, cap - used))
        return c.copy(xp = c.xp + got, todayXp = today + (key to used + got)) to got
    }

    private fun finish(id: String, before: CareState, after0: CareState, xp: Int, newMemories: List<String>, note: String?, now: Long, careDay: Boolean = true): CareResult {
        var after = after0
        val unlocked = ArrayList<Memory>()
        for (mId in newMemories) if (mId !in after.memories) {
            after = after.copy(memories = after.memories + (mId to now))
            memory(mId)?.let { unlocked += it }
        }
        if (after.level >= 5 && "best_friends" !in after.memories) {
            after = after.copy(memories = after.memories + ("best_friends" to now)); memory("best_friends")?.let { unlocked += it }
        }
        put(id, after)
        if (careDay) markCareDay(now)
        val lv = if (after.level > before.level) after.level else null
        return CareResult(xp, lv, unlocked, note)
    }

    private fun bump(c: CareState, k: String) = c.copy(counts = c.counts + (k to c.count(k) + 1))

    fun feed(m: Member, snack: Snack, now: Long = clock()): CareResult {
        val before = get(m.id, now)
        val stuffed = before.food >= 88f
        val fav = favourite(m.look.species) == snack.prop
        var c = before.copy(
            food = (before.food + snack.food).coerceAtMost(100f),
            fun_ = (before.fun_ + snack.fun_ + if (fav) 6f else 0f).coerceAtMost(100f),
            weight = (before.weight + snack.weight + if (stuffed) 9f else 0f).coerceAtMost(100f),
        )
        c = bump(c, "feeds")
        val (c2, xp) = gain(c, "feed", if (stuffed) 0 else 4, 16, now)
        val mem = arrayListOf("first_snack")
        if (!before.chubby && c2.chubby) mem += "chubby"
        val note = when {
            stuffed -> "Too full! That one went straight to the tummy"
            fav -> "Favourite snack!"
            snack.tag == "healthy" -> "Healthy choice"
            else -> null
        }
        val r = finish(m.id, before, c2, xp, mem, note, now)
        goalStep("feed", m.id, now)
        if (snack.tag == "healthy") goalStep("healthy", m.id, now)
        return r
    }

    /** A bath, after the scrub-and-rinse on the care page. */
    fun wash(m: Member, now: Long = clock()): CareResult {
        val before = get(m.id, now)
        var c = before.copy(clean = 100f, fun_ = (before.fun_ + 4f).coerceAtMost(100f))
        c = bump(c, "washes")
        val (c2, xp) = gain(c, "wash", if (before.clean < 80f) 12 else 2, 24, now)
        val r = finish(m.id, before, c2, xp, listOf("first_bath"), if (before.clean < 30f) "Sparkling again!" else null, now)
        goalStep("wash", m.id, now)
        return r
    }

    fun play(m: Member, toy: Toy, now: Long = clock()): CareResult {
        val before = get(m.id, now)
        var c = before.copy(
            fun_ = (before.fun_ + toy.fun_).coerceAtMost(100f),
            clean = (before.clean - 3f).coerceAtLeast(0f),
            food = (before.food - 2f).coerceAtLeast(0f),
            weight = (before.weight - 0.8f).coerceAtLeast(0f),
        )
        c = bump(c, "plays")
        val (c2, xp) = gain(c, "play", 4, 20, now)
        val r = finish(m.id, before, c2, xp, listOf("playtime"), null, now)
        goalStep("play", m.id, now)
        return r
    }

    /** A finished workout of [reps] jumps. */
    fun workout(m: Member, reps: Int, now: Long = clock()): CareResult {
        val before = get(m.id, now)
        var c = before.copy(
            weight = (before.weight - reps * 1.6f).coerceAtLeast(0f),
            fun_ = (before.fun_ + 6f).coerceAtMost(100f),
            clean = (before.clean - 12f).coerceAtLeast(0f),
            food = (before.food - 6f).coerceAtLeast(0f),
        )
        c = bump(c, "workouts")
        val (c2, xp) = gain(c, "workout", if (before.chubby) 15 else 5, 30, now)
        val mem = if (before.chubby && !c2.chubby) listOf("back_in_shape") else emptyList()
        val r = finish(m.id, before, c2, xp, mem, if (mem.isNotEmpty()) "Back in shape!" else "Sweaty! Maybe a bath later", now)
        goalStep("workout", m.id, now)
        return r
    }

    /** A pat on the home screen (from the overlay). Small, capped, still counts. */
    fun pat(id: String, now: Long = clock()) {
        val before = get(id, now)
        val (c, xp) = gain(bump(before.copy(fun_ = (before.fun_ + 3f).coerceAtMost(100f)), "pats"), "pat", 1, 10, now)
        val mem = if (c.count("pats") >= 20) listOf("pats") else emptyList()
        finishById(id, before, c, xp, mem, now)
        goalStep("pat", id, now)
    }

    /** Eating on the home screen (tap a hungry one, snack time). */
    fun ateOnPhone(id: String, now: Long = clock()) {
        val before = get(id, now)
        val stuffed = before.food >= 88f
        val c = bump(before.copy(food = (before.food + 20f).coerceAtMost(100f), weight = (before.weight + 2f + if (stuffed) 9f else 0f).coerceAtMost(100f)), "feeds")
        finishById(id, before, c, 0, listOf("first_snack"), now)
    }

    /** Things that happened out on the phone that make a memory. */
    fun remember(id: String, memoryId: String, now: Long = clock()) {
        val before = get(id, now)
        if (memoryId in before.memories) return
        finishById(id, before, before, 0, listOf(memoryId), now, careDay = false)
    }

    private fun finishById(id: String, before: CareState, after: CareState, xp: Int, mem: List<String>, now: Long, careDay: Boolean = true) {
        var a = after
        for (mId in mem) if (mId !in a.memories) a = a.copy(memories = a.memories + (mId to now))
        put(id, a)
        if (careDay && xp > 0) markCareDay(now)
    }

    /** Each species has a favourite snack: a little extra joy. */
    fun favourite(s: Species): Prop = when (s) {
        Species.CAT, Species.PENGUIN, Species.OTTER -> Prop.FISH
        Species.BUNNY, Species.HAMSTER -> Prop.CARROT
        Species.BEAR, Species.DOG -> Prop.COOKIE
        Species.FROG, Species.AXOLOTL, Species.CAPYBARA, Species.RED_PANDA -> Prop.STRAWBERRY
        Species.DINO, Species.FOX -> Prop.ONIGIRI
        else -> Prop.ICECREAM
    }

    // ------------------------------------------------------------------ streak

    fun markCareDay(now: Long = clock()) {
        val p = _progress.value
        val today = day(now)
        if (p.lastDay == today) return
        var streak = p.streak
        var freezes = p.freezes
        val frozen = p.frozen.toMutableSet()
        val gap = if (p.lastDay < 0) 1L else today - p.lastDay
        when {
            gap == 1L -> streak += 1
            gap > 1L && freezes >= gap - 1 -> {
                // earned freezes quietly cover the missed days
                for (d in p.lastDay + 1 until today) frozen += d
                freezes -= (gap - 1).toInt()
                streak += 1
            }
            else -> streak = 1
        }
        // a freeze for each weekly milestone, never more than two banked
        if (streak > 0 && streak % 7 == 0) freezes = min(2, freezes + 1)
        val keep = today - 40
        val np = p.copy(
            streak = streak, best = max(p.best, streak), lastDay = today, freezes = freezes,
            days = (p.days + today).filter { it >= keep }.toSet(), frozen = frozen.filter { it >= keep }.toSet(),
        )
        saveProgress(np)
    }

    /** The streak as you'd see it today (a missed yesterday shows as broken until you care again). */
    fun streakNow(now: Long = clock()): Int {
        val p = _progress.value
        val gap = day(now) - p.lastDay
        return if (p.lastDay < 0 || gap > 1 + p.freezes) 0 else p.streak
    }

    // ------------------------------------------------------------------ goals

    /** Three kind goals for today, the reward shown up front. Picked the same way all day. */
    fun goals(squad: List<Member>, now: Long = clock()): List<Goal> {
        val today = day(now)
        val p = _progress.value
        if (p.goalDay == today && p.goals.isNotEmpty()) return p.goals
        if (squad.isEmpty()) return emptyList()
        val r = java.util.Random(today * 31 + 7)
        val pick = squad[r.nextInt(squad.size)]
        val anyChubby = squad.any { get(it.id, now).chubby }
        val pool = arrayListOf(
            Goal("wash", "Give someone a bath", "🧼", 1, 15),
            Goal("healthy", "Feed ${pick.name} something healthy", "🍓", 1, 10, pick.id),
            Goal("play", "Play with 2 friends", "🎾", 2, 15),
            Goal("pat", "Pat a friend on your home screen", "🤗", 3, 10),
            Goal("feed", "Feed everyone once", "🍙", squad.size.coerceAtMost(4), 20),
        )
        if (anyChubby) pool += Goal("workout", "Do a workout together", "🏃", 1, 20)
        pool.shuffle(r)
        // a workout goal goes first when someone needs it
        val chosen = (pool.filter { it.id == "workout" } + pool.filter { it.id != "workout" }).take(3)
        saveProgress(p.copy(goalDay = today, goals = chosen, goalProgress = emptyMap(), goalDone = emptySet()))
        return chosen
    }

    private fun goalStep(kind: String, memberId: String, now: Long) {
        val p = _progress.value
        if (p.goalDay != day(now)) return
        val g = p.goals.firstOrNull { it.id == kind } ?: return
        if (g.id in p.goalDone) return
        if (g.memberId != null && g.memberId != memberId) return
        // "play with 2 friends" / "feed everyone" count different friends
        val distinct = kind == "play" || kind == "feed"
        val seenKey = "$kind@$memberId"
        if (distinct && seenKey in p.goalProgress) return
        val n = (p.goalProgress[kind] ?: 0) + 1
        var np = p.copy(goalProgress = p.goalProgress + (kind to n) + (if (distinct) mapOf(seenKey to 1) else emptyMap()))
        if (n >= g.need) {
            np = np.copy(goalDone = np.goalDone + kind)
            // the reward goes to whoever finished it
            val c = get(memberId, now)
            put(memberId, c.copy(xp = c.xp + g.xp))
        }
        saveProgress(np)
    }

    // ------------------------------------------------------------------ persistence

    private fun saveProgress(p: Progress) {
        _progress.value = p
        if (ready) {
            val o = JSONObject()
                .put("streak", p.streak).put("best", p.best).put("last", p.lastDay).put("freezes", p.freezes)
                .put("days", JSONArray(p.days.toList())).put("frozen", JSONArray(p.frozen.toList()))
                .put("goalDay", p.goalDay)
                .put("goals", JSONArray(p.goals.map { g -> JSONObject().put("id", g.id).put("text", g.text).put("emoji", g.emoji).put("need", g.need).put("xp", g.xp).put("m", g.memberId ?: "") }))
                .put("gp", JSONObject(p.goalProgress)).put("done", JSONArray(p.goalDone.toList()))
            sp.edit().putString("progress", o.toString()).apply()
        }
        _version.value++
        onChanged?.invoke()
    }

    private fun readProgress(): Progress {
        val s = sp.getString("progress", null) ?: return Progress()
        return try {
            val o = JSONObject(s)
            fun longs(a: JSONArray?) = (0 until (a?.length() ?: 0)).map { a!!.getLong(it) }.toSet()
            val ga = o.optJSONArray("goals")
            val goals = (0 until (ga?.length() ?: 0)).map { i ->
                val g = ga!!.getJSONObject(i)
                Goal(g.getString("id"), g.getString("text"), g.getString("emoji"), g.getInt("need"), g.getInt("xp"), g.optString("m").ifEmpty { null })
            }
            val gp = o.optJSONObject("gp")
            val done = o.optJSONArray("done")
            Progress(
                o.optInt("streak"), o.optInt("best"), o.optLong("last", -1L), o.optInt("freezes"),
                longs(o.optJSONArray("days")), longs(o.optJSONArray("frozen")), o.optLong("goalDay", -1L), goals,
                gp?.keys()?.asSequence()?.associateWith { gp.getInt(it) } ?: emptyMap(),
                (0 until (done?.length() ?: 0)).map { done!!.getString(it) }.toSet(),
            )
        } catch (_: Throwable) { Progress() }
    }

    private fun write(c: CareState): String = JSONObject()
        .put("f", c.food.toDouble()).put("c", c.clean.toDouble()).put("u", c.fun_.toDouble()).put("w", c.weight.toDouble())
        .put("xp", c.xp).put("at", c.at).put("born", c.born)
        .put("mem", JSONObject(c.memories)).put("n", JSONObject(c.counts)).put("tx", JSONObject(c.todayXp))
        .toString()

    private fun parse(s: String): CareState? = try {
        val o = JSONObject(s)
        fun ints(j: JSONObject?) = j?.keys()?.asSequence()?.associateWith { j.getInt(it) } ?: emptyMap()
        val mem = o.optJSONObject("mem")
        CareState(
            o.optDouble("f", 78.0).toFloat(), o.optDouble("c", 92.0).toFloat(), o.optDouble("u", 74.0).toFloat(), o.optDouble("w", 12.0).toFloat(),
            o.optInt("xp"), o.optLong("at"), o.optLong("born"),
            mem?.keys()?.asSequence()?.associateWith { mem.getLong(it) } ?: emptyMap(),
            ints(o.optJSONObject("n")), ints(o.optJSONObject("tx")),
        )
    } catch (_: Throwable) { null }

    // ------------------------------------------------------------------ friends

    /** How two friends get on: closeness 0..100, how often they've played, how many play fights. */
    data class Bond(val value: Int, val times: Int = 0, val fights: Int = 0, val last: Long = 0L)
    /** One line of the "lately" log: something two friends did together. */
    data class StoryLine(val time: Long, val a: String, val b: String, val emoji: String, val text: String)

    private val bonds = HashMap<String, Bond>()
    private val stories = ArrayList<StoryLine>()
    private var friendsLoaded = false
    private fun pairKey(a: String, b: String) = if (a < b) "$a|$b" else "$b|$a"

    @Synchronized private fun loadFriends() {
        if (friendsLoaded || !ready) return
        friendsLoaded = true
        try {
            sp.getString("bonds", null)?.let { s ->
                val o = JSONObject(s)
                for (k in o.keys()) { val j = o.getJSONObject(k); bonds[k] = Bond(j.getInt("v"), j.optInt("n"), j.optInt("f"), j.optLong("t")) }
            }
            sp.getString("story", null)?.let { s ->
                val a = JSONArray(s)
                for (i in 0 until a.length()) { val j = a.getJSONObject(i); stories += StoryLine(j.getLong("t"), j.getString("a"), j.getString("b"), j.getString("e"), j.getString("x")) }
            }
        } catch (_: Throwable) { bonds.clear(); stories.clear() }
    }

    /** How close [a] and [b] are; [start] is used until they've done something together. */
    @Synchronized fun bond(a: String, b: String, start: Int = 40): Bond {
        loadFriends()
        return bonds[pairKey(a, b)] ?: Bond(start)
    }

    /** The story log, newest first, optionally only lines about one friend. */
    @Synchronized fun story(memberId: String? = null, max: Int = 30): List<StoryLine> {
        loadFriends()
        return stories.asReversed().asSequence().filter { memberId == null || it.a == memberId || it.b == memberId }.take(max).toList()
    }

    /** Two friends did something together on the phone: closer bond, a line in the story, a bit of fun. */
    fun together(a: Member, b: Member, kind: app.thematic.engine.Together, text: String, good: Boolean, start: Int, now: Long = clock()) {
        synchronized(this) {
            loadFriends()
            val k = pairKey(a.id, b.id)
            val old = bonds[k] ?: Bond(start)
            val gainBy = when {
                kind == app.thematic.engine.Together.SCUFFLE -> if (good) 2 else -3
                kind == app.thematic.engine.Together.HUG -> 7
                !good -> 2
                else -> 4
            }
            bonds[k] = Bond((old.value + gainBy).coerceIn(0, 100), old.times + 1, old.fights + if (kind == app.thematic.engine.Together.SCUFFLE) 1 else 0, now)
            stories += StoryLine(now, a.id, b.id, kind.emoji, text)
            while (stories.size > 60) stories.removeAt(0)
            if (ready) {
                val bo = JSONObject()
                for ((key, v) in bonds) bo.put(key, JSONObject().put("v", v.value).put("n", v.times).put("f", v.fights).put("t", v.last))
                val so = JSONArray()
                for (l in stories) so.put(JSONObject().put("t", l.time).put("a", l.a).put("b", l.b).put("e", l.emoji).put("x", l.text))
                sp.edit().putString("bonds", bo.toString()).putString("story", so.toString()).apply()
            }
        }
        for (m in listOf(a, b)) {
            val before = get(m.id, now)
            val c = bump(before.copy(fun_ = (before.fun_ + 6f).coerceAtMost(100f)), "together")
            val mem = ArrayList<String>()
            mem += "playdate"
            if (kind == app.thematic.engine.Together.FOOTBALL && text.startsWith(m.name + " beat")) mem += "champion"
            finishById(m.id, before, c, 0, mem, now, careDay = false)
        }
    }

    /** Tests and screenshots: set a state directly. */
    fun setForTests(id: String, c: CareState) = put(id, c)

    /** Tests only: as if the app had restarted. */
    fun forgetCacheForTests() { cache.clear(); if (ready) _progress.value = readProgress() }

    /** Tests only. */
    fun resetForTests() {
        cache.clear()
        synchronized(this) { bonds.clear(); stories.clear(); friendsLoaded = false }
        if (ready) sp.edit().clear().commit()
        _progress.value = Progress()
    }
}
