package app.thematic.world

import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.character.Prop
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.FxKind
import app.thematic.engine.Meet
import app.thematic.engine.Mode
import app.thematic.engine.Perch
import app.thematic.engine.Pet
import app.thematic.engine.Social
import app.thematic.engine.Surf
import app.thematic.engine.Together
import app.thematic.engine.World
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.random.Random

/** What someone is up to in their day. */
enum class Doing(val label: String) {
    ASLEEP("Asleep"), WAKING("Waking up"), BREAKFAST("Having breakfast"), WORK("At work"), LUNCH("Lunch break"),
    FREE("Free time"), DINNER("Dinner"), EVENING("Evening out"), HEADING("Heading home"),
}

/** From [start] (minutes after midnight, may run past 1440) they're [doing] at [place]. */
class Block(val start: Int, val doing: Doing, val place: Place)

/** One stretch of the street: a place, where it starts and ends (px), its doors and the spots to stand on. */
class Lot(val place: Place, val x0: Float, val x1: Float) {
    val cx get() = (x0 + x1) * 0.5f
    val w get() = x1 - x0
    val stands = ArrayList<Stand>()
    val doors = ArrayList<Float>()
    var openedDay = -1L
    /** Awake and indoors (lit windows at night) / asleep indoors. */
    var awakeIn = 0
    var asleepIn = 0
}

/** A spot to stand on: [row] 0 is the back of the path, 2 the front. */
class Stand(val lot: Lot, val x: Float, val row: Int) { var who: Folk? = null }

/** A speech bubble in progress. */
class Say(val text: String, val dur: Float) { var t = 0f; var lines: List<String>? = null; var bw = 0f }

/** One thing that happened, for the town news. */
class News(val text: String, val emoji: String, val place: Place, val minute: Int, val ids: List<String>, val good: Boolean)

/** Someone who lives in Pocketville. */
class Folk(val member: Member, val bio: Bio, val pet: Pet, val seed: Int, val idx: Int) {
    val id get() = member.id
    val name get() = member.name
    var blocks: List<Block> = emptyList()
    var block: Block? = null
    var doing = Doing.FREE
    var lot: Lot? = null
    var stand: Stand? = null
    var tx = 0f; var ty = 0f
    var goingIn = false            // walking to a door to go inside
    var settled = false
    var inside = false
    var insideLot: Lot? = null
    var fade = 1f                  // 0..1 out of the door
    var meet: Encounter? = null
    var rest = 0f                  // after a meet-up: a breather before the next one
    var actCd = 0f
    var sayCd = 0f
    var say: Say? = null
    var passCd = 0f
    var turnCd = 0f
    val speedK: Float = when (member.personality) {
        Personality.ENERGETIC -> 1.35f; Personality.SLEEPY -> 0.8f; Personality.PLAYFUL -> 1.15f
        Personality.GRUMPY -> 0.95f; Personality.SHY -> 0.9f; Personality.CURIOUS -> 1.05f; Personality.SWEET -> 1f
    }
    /** A personal sideways step on the path so two walkers never line up exactly. */
    val laneNudge = ((seed % 7) - 3) * 0.9f
    var walkDir = 0f
    var visible = false
}

/** Two people doing something together (or squaring up). */
class Encounter(val a: Folk, val b: Folk, val kind: Together, val tie: Tie?, val text: String, val place: Place) {
    var phase = 0          // 0 coming together, 1 doing it, 2 the aftermath, 3 done
    var t = 0f
    var dur = 5f
    var step = 0
    var stepT = 0f
    var cx = 0f
    var gap = 0f
    var y = 0f
    var hidden = false
    var good = true
    // football
    var bx = 0f; var by = 0f; var fx0 = 0f; var fx1 = 0f; var flyT = -1f; var holder = 0; var kicks = 0; var spin = 0f
    // tag
    var it = 1; var runDir = 1f
    // cooking / coffee
    var pour = 0f
    val meet: Meet = Meet(a.pet, b.pet, kind, 0f, 0f)
    fun other(f: Folk) = if (f === a) b else a
    val bad get() = tie != null && !tie.good
}

/** Bonds by member, from the town's story bible. */
object Ties {
    private val byMember: Map<String, List<Bond>> by lazy {
        val m = HashMap<String, MutableList<Bond>>()
        for (b in Bible.bonds) { m.getOrPut(b.a) { ArrayList() }.add(b); m.getOrPut(b.b) { ArrayList() }.add(b) }
        m
    }
    private val pairs: Map<String, Bond> by lazy { Bible.bonds.associateBy { key(it.a, it.b) } }
    fun key(a: String, b: String) = if (a < b) "$a|$b" else "$b|$a"
    fun of(id: String): List<Bond> = byMember[id].orEmpty()
    fun between(a: String, b: String): Bond? = pairs[key(a, b)]
    fun otherOf(b: Bond, id: String) = if (b.a == id) b.b else b.a
    /** How this tie reads from [id]'s side ("Looks up to" / "Looked up to by"). */
    fun label(b: Bond, id: String): String = if (b.tie == Tie.MENTOR && b.b == id) "Looked up to by" else b.tie.label
    fun bio(id: String): Bio? = Bible.bios[id]
}

/**
 * Pocketville: every character living their day along one long street. Time follows the real clock
 * (or runs fast). Each person keeps their own schedule from their story, walks to work, meets friends,
 * squares up to rivals, and heads home to sleep.
 */
class Town(val dp: Float, apps: Engine.AppInfoSource, seed: Int = 7, members: List<Member>? = null) {
    val rnd = Random(seed)
    val engine = Engine(World(), apps)
    val lots: List<Lot>
    val width: Float
    val folks: List<Folk>
    val byId: Map<String, Folk>
    val encounters = ArrayList<Encounter>()
    val news = ArrayDeque<News>()
    var newsVersion = 0; private set

    /** Minutes since the epoch, local time. */
    var clock = 0.0
    val minuteOfDay get() = (((clock % 1440.0) + 1440.0) % 1440.0).toFloat()
    val day get() = floor(clock / 1440.0).toLong()
    var fast = false
    /** Seconds of town life so far. */
    var time = 0f; private set
    /** -1..1: the breeze right now (positive blows towards the right). */
    var wind = 0.3f; private set
    var gust = 0f; private set

    // vertical layout (px), set by [layout]
    var height = 0f; private set
    var groundY = 0f; private set
    var backY = 0f; private set
    var streetY = 0f; private set
    var frontY = 0f; private set

    private val n: Int
    private val bonds: Array<Bond?>
    /** When each pair may get together again (town seconds). */
    private val pairUntil: FloatArray
    fun bond(a: Folk, b: Folk): Bond? = bonds[a.idx * n + b.idx]
    private fun cooling(a: Folk, b: Folk) = time < pairUntil[a.idx * n + b.idx]
    private fun cool(a: Folk, b: Folk, s: Float) { pairUntil[a.idx * n + b.idx] = time + s; pairUntil[b.idx * n + a.idx] = time + s }
    private var socialT = 0f
    private var soloNewsCd = 0f
    private var lastClockMin = -1

    init {
        engine.world.statusBarH = 0f
        engine.world.dp = dp
        engine.config = Engine.Config(scale = 1f)
        engine.fx.scale = 1f
        var x = 0f
        lots = Place.entries.map { pl ->
            val w = WIDTH_DP.getValue(pl) * dp
            Lot(pl, x, x + w).also { lot ->
                x += w
                for (d in doorsOf(pl)) lot.doors.add(lot.x0 + d * w)
                // back of the path: shoulder to shoulder; the front: a few, so the path stays clear
                val margin = 22f * dp
                var sx = lot.x0 + margin
                while (sx < lot.x1 - margin) { lot.stands.add(Stand(lot, sx, 0)); sx += 52f * dp }
                sx = lot.x0 + margin + 38f * dp
                while (sx < lot.x1 - margin) { lot.stands.add(Stand(lot, sx, 2)); sx += 104f * dp }
            }
        }
        width = x
        engine.world.width = width
        val cast = members ?: Packs.all.flatMap { it.members }
        val list = ArrayList<Folk>()
        cast.distinctBy { it.id }.forEach { m ->
            val bio = Bible.bios[m.id] ?: return@forEach
            val pet = Pet(m, list.size)
            pet.look = Store.outfitOf(m)?.let { app.thematic.character.Outfits.dress(m.look, it) } ?: m.look
            pet.mode = Mode.PERCH; pet.perch = Perch.SIT; pet.stance = Perch.SIT
            pet.homeSurf = Surf.FLOOR; pet.vis = 1f; pet.appear = 1f
            pet.hunger = 85f; pet.joy = 80f; pet.energy = 85f
            val f = Folk(m, bio, pet, (m.id.hashCode() and 0x7fffffff), list.size)
            f.blocks = schedule(bio, f.seed)
            list.add(f)
        }
        folks = list
        byId = folks.associateBy { it.id }
        engine.pets.addAll(folks.map { it.pet })
        n = folks.size
        bonds = arrayOfNulls(n * n)
        pairUntil = FloatArray(n * n)
        for (b in Bible.bonds) {
            val fa = byId[b.a] ?: continue; val fb = byId[b.b] ?: continue
            bonds[fa.idx * n + fb.idx] = b; bonds[fb.idx * n + fa.idx] = b
        }
    }

    fun lotOf(p: Place) = lots[p.ordinal]
    fun lotAt(x: Float): Lot = lots.firstOrNull { x < it.x1 } ?: lots.last()

    /** Fit the town to a view [h] px tall. */
    fun layout(h: Float) {
        if (h == height) return
        height = h
        groundY = h * 0.6f
        backY = groundY + 14f * dp
        streetY = groundY + 38f * dp
        frontY = groundY + 64f * dp
        engine.world.height = h
        engine.world.navBarH = 0f
        for (f in folks) { if (f.stand != null) { f.ty = rowY(f.stand!!.row); if (f.settled) f.pet.y = f.ty } }
    }

    fun rowY(row: Int) = when (row) { 0 -> backY; 1 -> streetY; else -> frontY }

    /** Characters further back are a little smaller. */
    fun unitAt(y: Float): Float {
        val k = ((y - backY) / max(1f, frontY - backY)).coerceIn(-0.4f, 1.2f)
        return (42f + 10f * k) * dp
    }

    /** Put everyone where their day says they are right now (first open, or after a long gap). */
    fun settleAll() {
        for (l in lots) for (s in l.stands) s.who = null
        encounters.clear()
        for (f in folks) {
            f.meet = null; f.pet.meet = null; f.say = null
            val b = blockAt(f, minuteOfDay)
            f.block = b; f.doing = b.doing
            val home = lotOf(f.bio.home)
            if (b.doing == Doing.ASLEEP || b.doing == Doing.HEADING && rnd.nextFloat() < 0.5f) {
                goInside(f, home, asleep = b.doing == Doing.ASLEEP)
            } else {
                f.inside = false; f.insideLot = null; f.fade = 1f
                val st = findStand(lotOf(b.place), f)
                place(f, st)
            }
            f.actCd = rnd.nextFloat() * 4f
            f.sayCd = 6f + rnd.nextFloat() * 30f
            f.rest = rnd.nextFloat() * 6f
        }
        recountInside()
    }

    // ------------------------------------------------------------------
    // The day
    // ------------------------------------------------------------------

    private fun schedule(bio: Bio, seed: Int): List<Block> {
        val r = Random(seed)
        fun j(n: Int) = r.nextInt(-n, n + 1)
        val w = bio.wake * 60 + j(20)
        var s = bio.sleep * 60 + j(20)
        if (s <= w) s += 1440
        val out = ArrayList<Block>()
        fun add(at: Int, d: Doing, p: Place) { if (at < s && (out.isEmpty() || at > out.last().start)) out.add(Block(at, d, p)) }
        val treats = listOf(Place.BAKERY, Place.CAFE, Place.BUNA_HOUSE)
        add(w, Doing.WAKING, bio.home)
        add(w + 35 + j(10), Doing.BREAKFAST, if (r.nextFloat() < 0.45f) bio.home else treats[r.nextInt(treats.size)])
        add(w + 80 + j(15), Doing.WORK, bio.work)
        val lunch = 12 * 60 + j(25)
        if (lunch > w + 150 && lunch < s - 240) {
            add(lunch, Doing.LUNCH, if (r.nextFloat() < 0.35f) bio.hangout else treats[r.nextInt(treats.size)])
            add(lunch + 50 + j(10), Doing.WORK, bio.work)
        }
        val free = max(17 * 60 + j(30), w + 7 * 60)
        add(free, Doing.FREE, bio.hangout)
        val dinner = 19 * 60 + j(25)
        if (dinner > free + 50) add(dinner, Doing.DINNER, if (r.nextFloat() < 0.6f) bio.home else treats[r.nextInt(treats.size)])
        add(max(dinner + 60, free + 70) + j(10), Doing.EVENING, if (r.nextFloat() < 0.5f) Place.SQUARE else bio.hangout)
        add(s - 30, Doing.HEADING, bio.home)
        out.add(Block(s, Doing.ASLEEP, bio.home))
        return out
    }

    fun blockAt(f: Folk, minute: Float): Block {
        val first = f.blocks.first().start
        var m = minute.toInt()
        while (m < first) m += 1440
        while (m >= first + 1440) m -= 1440
        var cur = f.blocks.first()
        for (b in f.blocks) if (b.start <= m) cur = b
        return cur
    }

    /** What's next on their day (for their card). */
    fun nextBlock(f: Folk): Block? {
        val cur = f.block ?: return null
        val i = f.blocks.indexOf(cur)
        return f.blocks.getOrNull(i + 1) ?: f.blocks.firstOrNull()
    }

    private fun onBlock(f: Folk, b: Block) {
        if (f.meet != null) return           // finish what we're doing first
        f.block = b; f.doing = b.doing
        val home = lotOf(f.bio.home)
        when (b.doing) {
            Doing.ASLEEP, Doing.HEADING -> {
                if (f.inside && f.insideLot === home) { recountInside(); return }
                if (f.inside) comeOut(f)
                walkToDoor(f, home)
            }
            else -> {
                val lot = lotOf(b.place)
                if (f.inside) comeOut(f)
                if (f.stand?.lot === lot && !f.goingIn) {
                    f.actCd = min(f.actCd, 1f)
                } else {
                    release(f)
                    val st = findStand(lot, f)
                    target(f, st)
                }
                if (b.doing == Doing.WORK && lot.openedDay != day && lot.place == f.bio.work) {
                    lot.openedDay = day
                    soloNews(f, "${f.name} is opening up at ${lot.place.label}", lot.place.emoji, lot.place)
                }
            }
        }
        recountInside()
    }

    // ------------------------------------------------------------------
    // Getting around
    // ------------------------------------------------------------------

    /** The best free spot at [lot] for [f]: near friends, away from beef, spilling into the next lots when full. */
    private fun findStand(lot: Lot, f: Folk): Stand? {
        var best: Stand? = null; var bestScore = Float.MAX_VALUE
        for (d in 0..3) {
            for (side in if (d == 0) intArrayOf(0) else intArrayOf(-1, 1)) {
                val l = lots.getOrNull(lot.place.ordinal + d * side) ?: continue
                for (s in l.stands) {
                    if (s.who != null) continue
                    var score = d * 2000f + abs(s.x - lot.cx) * 0.15f + rnd.nextFloat() * 60f * dp + (if (s.row == 2) 25f * dp else 0f)
                    for (o in l.stands) {
                        val w = o.who ?: continue
                        val dist = abs(o.x - s.x)
                        if (dist > 140f * dp) continue
                        val bond = bond(f, w) ?: continue
                        score += if (bond.tie.good) -50f * dp else 45f * dp
                    }
                    if (score < bestScore) { bestScore = score; best = s }
                }
            }
            if (best != null) return best
        }
        return null
    }

    private fun place(f: Folk, st: Stand?) {
        release(f)
        val p = f.pet
        if (st != null) { st.who = f; f.stand = st; f.lot = st.lot; p.x = st.x; p.y = rowY(st.row); f.tx = p.x; f.ty = p.y }
        else { val lot = lotOf(f.block?.place ?: f.bio.home); f.lot = lot; p.x = lot.cx; p.y = streetY; f.tx = p.x; f.ty = p.y }
        p.size = unitAt(p.y); p.targetSize = p.size
        p.facing = if (rnd.nextBoolean()) 1f else -1f
        p.mode = Mode.PERCH; p.lastX = Float.NaN
        f.settled = true; f.goingIn = false
    }

    private fun target(f: Folk, st: Stand?) {
        f.goingIn = false
        if (st != null) { st.who = f; f.stand = st; f.lot = st.lot; f.tx = st.x; f.ty = rowY(st.row) }
        else { val lot = lotOf(f.block?.place ?: f.bio.home); f.lot = lot; f.tx = lot.x0 + rnd.nextFloat() * lot.w; f.ty = streetY }
        f.settled = false
    }

    private fun release(f: Folk) { f.stand?.let { if (it.who === f) it.who = null }; f.stand = null }

    private fun doorX(f: Folk, lot: Lot): Float = if (lot.doors.isEmpty()) lot.cx else lot.doors[f.seed % lot.doors.size]

    private fun walkToDoor(f: Folk, lot: Lot) {
        release(f)
        f.lot = lot; f.tx = doorX(f, lot); f.ty = backY - 2f * dp; f.goingIn = true; f.settled = false
    }

    private fun goInside(f: Folk, lot: Lot, asleep: Boolean) {
        release(f)
        f.inside = true; f.insideLot = lot; f.lot = lot; f.goingIn = false; f.settled = false
        f.pet.x = doorX(f, lot); f.pet.y = backY - 2f * dp; f.fade = 0f; f.pet.vis = 0f
        f.pet.setAct(if (asleep) Act.SLEEP else Act.IDLE, 0f)
    }

    private fun comeOut(f: Folk) {
        val lot = f.insideLot ?: lotOf(f.bio.home)
        f.inside = false; f.insideLot = null
        f.pet.x = doorX(f, lot); f.pet.y = backY - 2f * dp; f.pet.lastX = Float.NaN
        f.fade = 0f
        f.pet.setAct(Act.STRETCH, 1.8f)
    }

    private fun recountInside() {
        for (l in lots) { l.awakeIn = 0; l.asleepIn = 0 }
        for (f in folks) {
            val l = f.insideLot ?: continue
            if (!f.inside) continue
            if (f.doing == Doing.ASLEEP) l.asleepIn++ else l.awakeIn++
        }
    }

    // ------------------------------------------------------------------
    // Step
    // ------------------------------------------------------------------

    /** Advance the town by [dt] seconds; only people between [viewL] and [viewR] (px) get posed. */
    fun step(dt: Float, viewL: Float, viewR: Float) {
        time += dt
        if (fast) clock += dt.toDouble()
        engine.stepPuppets(dt)
        // the breeze: a slow swell with gusts that come and go
        val base = 0.28f + 0.14f * sin(time * 0.07f) + 0.08f * sin(time * 0.23f + 1.3f)
        val g = sin(time * 0.31f) * sin(time * 0.11f + 0.7f)
        gust += ((if (g > 0.55f) (g - 0.55f) * 2.2f else 0f) - gust) * min(1f, dt * 1.5f)
        wind = base + gust

        val nowMin = minuteOfDay.toInt()
        if (nowMin != lastClockMin) {
            lastClockMin = nowMin
            for (f in folks) {
                val b = blockAt(f, minuteOfDay)
                if (b !== f.block) onBlock(f, b)
            }
        }
        soloNewsCd -= dt

        // a stroll, not a rush
        val walkSp = 30f * dp * (if (fast) 2.4f else 1f)
        val margin = 90f * dp
        for (f in folks) {
            val p = f.pet
            f.visible = !f.inside && p.x > viewL - margin && p.x < viewR + margin
            f.rest -= dt; f.passCd -= dt; f.turnCd -= dt
            f.say?.let { it.t += dt; if (it.t >= it.dur) f.say = null }
            if (f.inside) { f.sayCd -= dt; continue }
            if (f.fade < 1f) { f.fade = min(1f, f.fade + dt * 2.5f) }
            if (f.meet == null) move(f, dt, walkSp)
            p.vis = if (f.goingIn && !f.settled) fadeAtDoor(f) else f.fade
            p.size = unitAt(p.y); p.targetSize = p.size
        }
        avoidOnThePath()
        for (e in encounters.toList()) playEncounter(e, dt, walkSp)
        encounters.removeAll { it.phase >= 3 }

        socialT -= dt
        if (socialT <= 0f) { socialT = 0.5f; social(viewL, viewR) }
        for (f in folks) {
            if (f.inside) continue
            if (f.meet == null && f.settled) solo(f, dt, viewL, viewR)
            val p = f.pet
            if (f.visible) {
                engine.puppet(p, dt)
                // a breeze on capes and scarves; it pushes on everyone a little
                val po = p.pose
                po.wind = (po.wind + wind * 0.55f * po.facing).coerceIn(-1f, 1f)
                po.windUp = max(po.windUp, (abs(wind) - 0.2f).coerceAtLeast(0f) * 0.35f)
            } else {
                p.actT += dt
                if (p.actDur > 0f && p.actT >= p.actDur) p.setAct(Act.IDLE, 0f)
            }
        }
    }

    private fun fadeAtDoor(f: Folk): Float {
        val d = abs(f.pet.x - f.tx) + abs(f.pet.y - f.ty)
        return (d / (18f * dp)).coerceIn(0f, 1f) * f.fade
    }

    /** Walk towards (tx, ty): along the path, stepping in or out of the rows at either end. */
    private fun move(f: Folk, dt: Float, walkSp: Float) {
        val p = f.pet
        val dx = f.tx - p.x
        val far = abs(dx) > 26f * dp
        val dir = if (abs(dx) > 1f) sign(dx) else 0f
        val laneY = streetY + (if (dir > 0f) 5f else -5f) * dp + f.laneNudge * dp
        val wantY = if (far) laneY else f.ty
        val dy = wantY - p.y
        val sp = walkSp * f.speedK
        val arrived = abs(dx) < 1.5f * dp && abs(f.ty - p.y) < 1.5f * dp
        if (arrived) {
            p.x = f.tx; p.y = f.ty
            if (!f.settled) {
                f.settled = true
                p.mode = Mode.PERCH; p.kick(0.6f)
                if (f.goingIn) {
                    goInside(f, f.lot ?: lotOf(f.bio.home), asleep = f.doing == Doing.ASLEEP)
                    recountInside()
                } else {
                    p.facing = faceAt(f)
                    f.actCd = 0.6f + rnd.nextFloat() * 1.5f
                }
            }
            f.walkDir = 0f
            return
        }
        if (p.mode != Mode.WALK) { p.mode = Mode.WALK; p.modeT = 0f; if (p.act == Act.SLEEP || p.act == Act.SULK) p.setAct(Act.IDLE, 0f) }
        f.settled = false
        val stepX = sp * dt
        p.x += if (abs(dx) <= stepX) dx else dir * stepX
        val vy = sp * 0.75f * dt
        p.y += if (abs(dy) <= vy) dy else sign(dy) * vy
        if (dir != 0f) p.facing = dir
        f.walkDir = dir
        p.walkSpeed = sp
        p.walkPhase += dt * sp / (p.size * 0.12f)
    }

    /** Walkers going the same way don't walk through each other: the faster one passes in front. */
    private val walkers = ArrayList<Folk>()
    private fun avoidOnThePath() {
        walkers.clear()
        for (f in folks) if (!f.inside && !f.settled && f.meet == null && abs(f.pet.y - streetY) < 14f * dp) walkers.add(f)
        if (walkers.size < 2) return
        walkers.sortBy { it.pet.x }
        for (i in 1 until walkers.size) {
            val a = walkers[i - 1]; val b = walkers[i]
            if (b.pet.x - a.pet.x < 24f * dp && abs(b.pet.y - a.pet.y) < 8f * dp && a.walkDir == b.walkDir && a.walkDir != 0f) {
                // the one behind steps forward on the path (drawn in front) to get past
                val behind = if (a.walkDir > 0f) a else b
                behind.pet.y = min(behind.pet.y + 0.6f * dp, streetY + 15f * dp)
            }
        }
        // and nobody walks straight through a meet-up in the street: they go round the front
        for (w in walkers) for (e in encounters) {
            if (e.phase == 0 || e.phase >= 3) continue
            val half = e.gap * 0.5f + 34f * dp
            if (abs(w.pet.x - e.cx) < half && abs(w.pet.y - e.y) < 12f * dp) w.pet.y = min(w.pet.y + 1.2f * dp, e.y + 18f * dp)
        }
    }

    /** Face whoever's close by (a friend first), else the middle of the place. */
    private fun faceAt(f: Folk): Float {
        val p = f.pet
        var best: Folk? = null; var bd = 90f * dp
        for (o in folks) {
            if (o === f || o.inside || !o.settled) continue
            val d = abs(o.pet.x - p.x)
            if (d < bd && d > 4f * dp) {
                val bond = bond(f, o)
                if (bond != null && !bond.tie.good) continue
                bd = d; best = o
            }
        }
        if (best != null) return sign(best.pet.x - p.x)
        val lot = f.lot ?: return p.facing
        return if (abs(lot.cx - p.x) < 8f * dp) p.facing else sign(lot.cx - p.x)
    }

    // ------------------------------------------------------------------
    // On their own
    // ------------------------------------------------------------------

    private fun solo(f: Folk, dt: Float, viewL: Float, viewR: Float) {
        val p = f.pet
        f.actCd -= dt; f.sayCd -= dt
        if (f.turnCd <= 0f) { f.turnCd = 5f + rnd.nextFloat() * 7f; if (p.act == Act.IDLE) p.facing = faceAt(f) }
        if (f.actCd <= 0f && (p.act == Act.IDLE || p.actDur <= 0f)) {
            val (act, prop, dur) = pickSolo(f)
            p.setAct(act, dur, prop)
            if (act == Act.CELEBRATE || act == Act.SPIN) p.kick(0.8f)
            // and then just be for a while: look around, breathe, enjoy the day
            f.actCd = dur + 4f + rnd.nextFloat() * 7f
        }
        if (f.sayCd <= 0f) {
            f.sayCd = 45f + rnd.nextFloat() * 65f
            if (f.bio.lines.isNotEmpty()) trySay(f, f.bio.lines[rnd.nextInt(f.bio.lines.size)], 3.6f)
        }
    }

    private fun nobodyTalkingNear(f: Folk): Boolean =
        folks.none { it !== f && it.say != null && abs(it.pet.x - f.pet.x) < 240f * dp }

    /** Say something if nobody close by is already talking (bubbles never pile up). */
    private fun trySay(f: Folk, text: String, dur: Float) { if (f.visible && nobodyTalkingNear(f)) f.say = Say(text, dur) }

    private data class Solo(val act: Act, val prop: Prop, val dur: Float)

    private fun pickSolo(f: Folk): Solo {
        val pl = f.lot?.place ?: f.bio.work
        val r = rnd.nextFloat()
        fun s(a: Act, pr: Prop = Prop.NONE, d: Float = 4f + rnd.nextFloat() * 3f) = Solo(a, pr, d)
        // a pinch of personality first
        if (r < 0.15f) return when (f.member.personality) {
            Personality.SLEEPY -> if (rnd.nextFloat() < 0.5f) s(Act.YAWN, d = 2f) else s(Act.SLEEP, d = 9f)
            Personality.ENERGETIC -> if (rnd.nextFloat() < 0.5f) s(Act.WORKOUT) else s(Act.SPIN, d = 1.6f)
            Personality.GRUMPY -> s(Act.BORED)
            Personality.SHY -> s(Act.PEEK, d = 3f)
            Personality.SWEET -> s(Act.WAVE, d = 2f)
            Personality.CURIOUS -> s(Act.THINK, Prop.MAGNIFIER)
            Personality.PLAYFUL -> s(Act.GIGGLE, d = 2f)
        }
        val list: List<Solo> = when (f.doing) {
            Doing.WAKING -> listOf(s(Act.STRETCH, d = 2.2f), s(Act.YAWN, d = 2f), s(Act.SIP, Prop.COFFEE), s(Act.WAVE, d = 2f))
            Doing.BREAKFAST, Doing.LUNCH, Doing.DINNER -> listOf(
                s(Act.EAT, listOf(Prop.COOKIE, Prop.ONIGIRI, Prop.STRAWBERRY).random(rnd)), s(Act.SIP, Prop.COFFEE),
                s(Act.EAT, if (pl == Place.CAFE) Prop.ICECREAM else Prop.COOKIE), s(Act.STUFFED, d = 2.5f),
            )
            Doing.EVENING -> if (pl == Place.SQUARE) listOf(s(Act.DANCE, Prop.MUSIC), s(Act.SIP, Prop.COFFEE), s(Act.THINK), s(Act.GIGGLE, d = 2f))
                else placeActs(pl, ::s)
            else -> placeActs(pl, ::s)
        }
        return list[rnd.nextInt(list.size)]
    }

    private fun placeActs(pl: Place, s: (Act, Prop, Float) -> Solo): List<Solo> {
        fun d() = 4f + rnd.nextFloat() * 3f
        return when (pl) {
            Place.POND -> listOf(s(Act.THINK, Prop.NONE, 6f), s(Act.CELEBRATE, Prop.FISH, 2.5f), s(Act.READ, Prop.BOOK, d()), s(Act.SLEEP, Prop.NONE, 8f))
            Place.WOODS -> listOf(s(Act.SEARCH, Prop.BINOCULARS, d()), s(Act.READ, Prop.MAP, d()), s(Act.EAT, Prop.CARROT, d()), s(Act.STRETCH, Prop.NONE, 2.2f))
            Place.CABIN -> listOf(s(Act.SIP, Prop.COFFEE, d()), s(Act.READ, Prop.BOOK, d()), s(Act.EAT, Prop.ONIGIRI, d()), s(Act.YAWN, Prop.NONE, 2f))
            Place.COZY_STREET -> listOf(s(Act.READ, Prop.LETTER, d()), s(Act.WAVE, Prop.NONE, 2f), s(Act.PLAY, Prop.YARN, d()), s(Act.SIP, Prop.COFFEE, d()))
            Place.BAKERY -> listOf(s(Act.STIR, Prop.NONE, d()), s(Act.TASTE, Prop.NONE, 1.6f), s(Act.EAT, Prop.COOKIE, d()), s(Act.DELIVER, Prop.BAG, 2.5f))
            Place.CAFE -> listOf(s(Act.POUR, Prop.NONE, 2.5f), s(Act.SIP, Prop.COFFEE, d()), s(Act.EAT, Prop.ICECREAM, d()), s(Act.DELIVER, Prop.COFFEE, 2.5f))
            Place.SQUARE -> listOf(s(Act.DANCE, Prop.MUSIC, d()), s(Act.SIGN, Prop.SIGN, d()), s(Act.POSE, Prop.CAMERA, 2.5f), s(Act.WAVE, Prop.NONE, 2f))
            Place.BUNA_HOUSE -> listOf(s(Act.POUR, Prop.NONE, 2.5f), s(Act.SIP, Prop.COFFEE, d()), s(Act.EAT, Prop.POPCORN, d()), s(Act.CHAT, Prop.NONE, 3f))
            Place.LIBRARY -> listOf(s(Act.READ, Prop.BOOK, 7f), s(Act.THINK, Prop.NONE, d()), s(Act.READ, Prop.PENCIL, d()), s(Act.READ, Prop.MAP, d()))
            Place.PITCH -> listOf(s(Act.PLAY, Prop.BALL, d()), s(Act.WORKOUT, Prop.NONE, d()), s(Act.CELEBRATE, Prop.NONE, 2f), s(Act.STRETCH, Prop.NONE, 2.2f))
            Place.COURT -> listOf(s(Act.PLAY, Prop.HOOPBALL, d()), s(Act.WORKOUT, Prop.NONE, d()), s(Act.SPIN, Prop.NONE, 1.6f), s(Act.CELEBRATE, Prop.NONE, 2f))
            Place.GARAGE -> listOf(s(Act.PLAY, Prop.WRENCH, d()), s(Act.THINK, Prop.NONE, d()), s(Act.WORKOUT, Prop.NONE, d()), s(Act.READ, Prop.MAP, d()))
            Place.BUILD_YARD -> listOf(s(Act.PLAY, Prop.WRENCH, d()), s(Act.SIGN, Prop.SIGN, d()), s(Act.THINK, Prop.MAP, d()), s(Act.CELEBRATE, Prop.NONE, 2f))
            Place.DAYCARE -> listOf(s(Act.PLAY, Prop.BALL, d()), s(Act.DANCE, Prop.NONE, d()), s(Act.GIGGLE, Prop.NONE, 2f), s(Act.EAT, Prop.STRAWBERRY, d()), s(Act.SLEEP, Prop.NONE, 8f))
            Place.ARCADE -> listOf(s(Act.PLAY, Prop.CONTROLLER, 6f), s(Act.CELEBRATE, Prop.NONE, 2f), s(Act.PLAY, Prop.COIN, d()), s(Act.SAD, Prop.NONE, 2f))
            Place.STUDIO -> listOf(s(Act.DANCE, Prop.MIC, d()), s(Act.POSE, Prop.CAMERA, 2.5f), s(Act.DANCE, Prop.MUSIC, d()), s(Act.READ, Prop.PAINT, d()))
            Place.HQ -> listOf(s(Act.WORKOUT, Prop.NONE, d()), s(Act.POSE, Prop.NONE, 2.5f), s(Act.SEARCH, Prop.BINOCULARS, d()), s(Act.READ, Prop.MAP, d()))
            Place.CASTLE -> listOf(s(Act.POSE, Prop.NONE, 2.5f), s(Act.READ, Prop.BOOK, d()), s(Act.SPIN, Prop.NONE, 1.6f), s(Act.DANCE, Prop.NONE, d()))
            Place.ICE_RINK -> listOf(s(Act.SPIN, Prop.NONE, 1.8f), s(Act.DANCE, Prop.NONE, d()), s(Act.SHIVER, Prop.NONE, 2.5f), s(Act.CELEBRATE, Prop.NONE, 2f))
            Place.HOLLOW -> listOf(s(Act.PEEK, Prop.NONE, 3f), s(Act.SURPRISED, Prop.NONE, 1.8f), s(Act.READ, Prop.BOOK, d()), s(Act.THINK, Prop.NONE, d()))
            Place.OBSERVATORY -> listOf(s(Act.SEARCH, Prop.BINOCULARS, d()), s(Act.THINK, Prop.MAGNIFIER, d()), s(Act.READ, Prop.MAP, d()), s(Act.READ, Prop.CALENDAR, d()))
        }
    }

    // ------------------------------------------------------------------
    // Together
    // ------------------------------------------------------------------

    private fun free(f: Folk) = !f.inside && f.settled && f.meet == null && f.rest <= 0f && f.say == null
    private fun sociable(d: Doing) = d != Doing.ASLEEP && d != Doing.HEADING

    private fun social(viewL: Float, viewR: Float) {
        // people standing near each other: friends do something, rivals square up, neighbours chat
        // calm, not chaotic: one thing at a time in any stretch of street
        if (encounters.size < 10) for (f in folks) {
            if (!free(f) || !sociable(f.doing)) continue
            if (rnd.nextFloat() > (if (f.visible) 0.035f else 0.02f)) continue
            if (encounters.any { abs(it.cx - f.pet.x) < 300f * dp }) continue
            var pick: Folk? = null; var pickBond: Bond? = null; var bestW = 0f
            for (o in folks) {
                if (o === f || !free(o) || !sociable(o.doing)) continue
                val d = abs(o.pet.x - f.pet.x)
                if (d > 200f * dp) continue
                if (cooling(f, o)) continue
                // at work people only get together with the people they work with
                if ((f.doing == Doing.WORK || o.doing == Doing.WORK) && f.lot !== o.lot) continue
                val bond = bond(f, o)
                val w = (if (bond == null) 0.6f else if (bond.tie.good) 5f else 3.5f) * (1f - d / (240f * dp)) * (0.6f + rnd.nextFloat())
                if (w > bestW) { bestW = w; pick = o; pickBond = bond }
            }
            val o = pick ?: continue
            if (pickBond == null && rnd.nextFloat() < 0.6f) continue
            start(f, o, pickBond)
        }
        // people walking past someone they know
        for (w in folks) {
            if (w.inside || w.settled || w.meet != null || w.passCd > 0f || w.goingIn) continue
            for (s in folks) {
                if (s === w || !free(s) || s.passCd > 0f) continue
                if (abs(s.pet.x - w.pet.x) > 24f * dp) continue
                val bond = bond(w, s) ?: continue
                w.passCd = 12f; s.passCd = 12f
                s.pet.facing = sign(w.pet.x - s.pet.x).let { if (it == 0f) 1f else it }
                if (bond.tie.good) {
                    s.pet.setAct(Act.WAVE, 1.6f); w.pet.setAct(Act.WAVE, 1.6f)
                    trySay(s, hello(w), 2.2f)
                } else {
                    s.pet.setAct(Act.SULK, 2.2f, text = if (bond.tie == Tie.BEEF) "💢" else "😤")
                    // sometimes it doesn't end with a look
                    if (bond.tie == Tie.BEEF && rnd.nextFloat() < 0.15f && !cooling(w, s) && encounters.size < 10 && encounters.none { abs(it.cx - s.pet.x) < 300f * dp }) {
                        start(s, w, bond, Together.SCUFFLE)
                    } else if (soloNewsCd <= 0f && rnd.nextFloat() < 0.4f) {
                        soloNews(s, "${s.name} gave ${w.name} a look on ${(s.lot ?: lotAt(s.pet.x)).place.label}", "😒", lotAt(s.pet.x).place, listOf(s.id, w.id), good = false)
                    }
                }
                break
            }
        }
    }

    private fun hello(o: Folk): String {
        val m = minuteOfDay
        val first = o.name.substringBefore(' ')
        return when {
            m < 11 * 60 && m > 4 * 60 -> listOf("Morning, $first!", "Hi $first!", "Up early, $first?").random(rnd)
            m > 20 * 60 || m < 4 * 60 -> listOf("Night, $first!", "Hey $first!", "Late one, $first?").random(rnd)
            else -> listOf("Hey $first!", "Hi $first!", "Yo $first!", "Oh hi $first!").random(rnd)
        }
    }

    /** [a] and [b] get together: what they do comes from their story, or it's a neighbourly chat. */
    fun start(a: Folk, b: Folk, bond: Bond?, force: Together? = null): Encounter? {
        if (a.meet != null || b.meet != null || a.inside || b.inside) return null
        val scenes = bond?.scenes.orEmpty().filter { force == null || it.kind == force }
        val scene = if (scenes.isNotEmpty()) scenes[rnd.nextInt(scenes.size)] else null
        val kind = force ?: scene?.kind ?: if (bond == null) listOf(Together.CHAT, Together.CHAT, Together.HIGHFIVE, Together.COFFEE).random(rnd)
            else Social.pick(a.member.personality, b.member.personality, if (bond.tie.good) 70 else 20, rnd)
        val pl = (a.lot ?: lotAt(a.pet.x)).place
        val text = scene?.text ?: when {
            bond == null && kind == Together.COFFEE -> "${a.name} and ${b.name} shared a coffee at ${pl.label}"
            bond == null && kind == Together.HIGHFIVE -> "${a.name} and ${b.name} high-fived at ${pl.label}"
            bond == null -> "${a.name} and ${b.name} got chatting at ${pl.label}"
            kind == Together.SCUFFLE -> "${a.name} and ${b.name} got into it again"
            else -> "${a.name} and ${b.name}: ${kind.label.lowercase()} at ${pl.label}"
        }
        // left one is "a"
        val (l, r) = if (a.pet.x <= b.pet.x) a to b else b to a
        val e = Encounter(l, r, kind, bond?.tie, text, pl)
        e.gap = when (kind) {
            Together.FOOTBALL -> 120f * dp
            Together.HUG, Together.NAP -> 44f * dp
            Together.SCUFFLE -> 76f * dp
            Together.COOK, Together.COFFEE -> 70f * dp
            else -> 54f * dp
        }
        var cx = (l.pet.x + r.pet.x) * 0.5f
        // keep clear of other meet-ups
        for (o in encounters) if (abs(o.cx - cx) < (o.gap + e.gap) * 0.5f + 40f * dp) cx = o.cx + sign(cx - o.cx + 0.1f) * ((o.gap + e.gap) * 0.5f + 44f * dp)
        e.cx = cx.coerceIn(e.gap, width - e.gap)
        e.y = streetY
        e.dur = when (kind) {
            Together.CHAT -> 7f; Together.HUG -> 2.6f; Together.HIGHFIVE -> 1.1f; Together.COFFEE -> 2f; Together.COOK -> 3.5f
            Together.DANCE -> 5f; Together.FOOTBALL -> 9f; Together.TAG -> 7f; Together.NAP -> 9f; Together.SCUFFLE -> 0.6f
        }
        for (f in listOf(l, r)) {
            f.meet = e; f.say = null
            f.pet.meet = e.meet; f.pet.meetLean = 0f; f.pet.meetLift = 0f; f.pet.meetHidden = false
            f.pet.setAct(Act.IDLE, 0f)
        }
        encounters.add(e)
        cool(a, b, 80f + rnd.nextFloat() * 60f)
        return e
    }

    /** Walk [f] towards x on the street during a meet-up; true when there. */
    private fun go(f: Folk, x: Float, y: Float, dt: Float, sp: Float): Boolean {
        val p = f.pet
        val dx = x - p.x; val dy = y - p.y
        if (abs(dx) < 1.5f * dp && abs(dy) < 1.5f * dp) {
            p.x = x; p.y = y
            if (p.mode == Mode.WALK) { p.mode = Mode.PERCH; p.kick(0.5f) }
            return true
        }
        if (p.mode != Mode.WALK) { p.mode = Mode.WALK; p.modeT = 0f }
        val st = sp * dt
        p.x += if (abs(dx) <= st) dx else sign(dx) * st
        p.y += if (abs(dy) <= st * 0.75f) dy else sign(dy) * st * 0.75f
        if (abs(dx) > 1f) p.facing = sign(dx)
        p.walkSpeed = sp
        p.walkPhase += dt * sp / (p.size * 0.12f)
        return false
    }

    private fun faceEach(e: Encounter) { e.a.pet.facing = 1f; e.b.pet.facing = -1f }

    private fun playEncounter(e: Encounter, dt: Float, walkSp: Float) {
        val a = e.a; val b = e.b; val pa = a.pet; val pb = b.pet
        e.t += dt
        val fx = engine.fx
        val s = unitAt(e.y)
        val show = a.visible || b.visible
        when (e.phase) {
            0 -> {
                val ia = go(a, e.cx - e.gap / 2f, e.y, dt, walkSp * a.speedK * 1.1f)
                val ib = go(b, e.cx + e.gap / 2f, e.y, dt, walkSp * b.speedK * 1.1f)
                if ((ia && ib) || e.t > 25f) {
                    pa.x = e.cx - e.gap / 2f; pb.x = e.cx + e.gap / 2f; pa.y = e.y; pb.y = e.y
                    pa.mode = Mode.PERCH; pb.mode = Mode.PERCH
                    faceEach(e)
                    e.phase = 1; e.t = 0f; e.step = 0
                    begin(e)
                    post(e)
                }
            }
            1 -> playing(e, dt, s, show)
            2 -> if (e.t > e.dur) {
                e.phase = 3
                for (f in listOf(a, b)) {
                    f.meet = null; f.pet.meet = null; f.pet.meetLean = 0f; f.pet.meetLift = 0f; f.pet.meetHidden = false
                    f.rest = 25f + rnd.nextFloat() * 20f
                    f.actCd = 2f + rnd.nextFloat() * 2f
                    // back to where they were standing (or somewhere new if it's time to move on)
                    val cur = blockAt(f, minuteOfDay)
                    if (cur !== f.block) { f.block = null; onBlock(f, cur) }
                    else {
                        val st = f.stand
                        if (st != null) { f.tx = st.x; f.ty = rowY(st.row); f.settled = false }
                        else target(f, findStand(f.lot ?: lotAt(f.pet.x), f))
                    }
                }
            }
        }
        if (!show) return
        // little extras while it plays
        if (e.phase == 1 && e.kind == Together.COOK && e.step == 0 && rnd.nextFloat() < dt * 3f)
            fx.spawn(FxKind.PUFF, e.cx + (rnd.nextFloat() - 0.5f) * s * 0.3f, e.y - s * 0.5f, s * 0.12f) { vy = -40f * dp; vx = wind * 20f * dp; max = 1.1f; color = 0xFFFFFFFF.toInt() }
    }

    /** First beat of each kind. */
    private fun begin(e: Encounter) {
        val pa = e.a.pet; val pb = e.b.pet
        when (e.kind) {
            Together.CHAT -> { pa.setAct(Act.CHAT, 1.8f); e.stepT = 1.8f; trySay(e.a, e.a.bio.lines.randomOrNull(rnd) ?: "Hey!", 2.6f) }
            Together.DANCE -> { pa.setAct(Act.DANCE, 99f); pb.setAct(Act.DANCE, 99f) }
            Together.COFFEE -> { pa.setAct(Act.POUR, 99f); pb.setAct(Act.IDLE, 0f) }
            Together.COOK -> { pa.setAct(Act.STIR, 99f); pb.setAct(Act.THINK, 99f) }
            Together.NAP -> { pa.setAct(Act.SLEEP, 99f); pb.setAct(Act.SLEEP, 99f) }
            Together.FOOTBALL -> { e.holder = 0; e.bx = pa.x + 14f * dp; e.by = e.y; e.flyT = -1f; pa.setAct(Act.PLAY, 99f); pb.setAct(Act.PLAY, 99f) }
            Together.TAG -> { e.it = 1; e.runDir = -1f; pa.setAct(Act.CHASE, 99f); pb.setAct(Act.CHASE, 99f) }
            Together.SCUFFLE -> { pa.setAct(Act.WORKOUT, 99f); pb.setAct(Act.WORKOUT, 99f) }
            else -> {}
        }
    }

    private fun post(e: Encounter) {
        addNews(News(e.text, if (e.bad && e.kind == Together.SCUFFLE) "💥" else e.kind.emoji, e.place, minuteOfDay.toInt(), listOf(e.a.id, e.b.id), !e.bad))
    }

    private fun after(e: Encounter, dur: Float) { e.phase = 2; e.t = 0f; e.dur = dur }

    private fun playing(e: Encounter, dt: Float, s: Float, show: Boolean) {
        val a = e.a; val b = e.b; val pa = a.pet; val pb = b.pet; val fx = engine.fx
        when (e.kind) {
            Together.CHAT -> {
                e.stepT -= dt
                if (e.stepT <= 0f) {
                    // take turns talking; the listener nods along
                    e.step++
                    val talker = if (e.step % 2 == 0) a else b
                    val listener = e.other(talker)
                    talker.pet.setAct(Act.CHAT, 1.8f); listener.pet.setAct(if (rnd.nextFloat() < 0.3f) Act.GIGGLE else Act.IDLE, 1.2f)
                    listener.say = null
                    if (rnd.nextFloat() < 0.3f) trySay(talker, if (e.bad) listOf("Whatever.", "Hmph.", "Sure…", "If you say so.").random(rnd) else talker.bio.lines.randomOrNull(rnd) ?: "…", 2.4f)
                    e.stepT = 1.8f + rnd.nextFloat() * 0.6f
                }
                if (e.t > e.dur) {
                    if (e.bad) { pa.setAct(Act.SULK, 1.8f); pb.setAct(Act.SULK, 1.8f); pa.facing = -1f; pb.facing = 1f }
                    else { pa.setAct(Act.WAVE, 1.6f); pb.setAct(Act.WAVE, 1.6f) }
                    after(e, 1.8f)
                }
            }
            Together.HUG -> {
                val close = (e.t / 0.6f).coerceAtMost(1f)
                val hw = s * 0.36f
                pa.x = e.cx - e.gap / 2f + (e.gap / 2f - hw) * close
                pb.x = e.cx + e.gap / 2f - (e.gap / 2f - hw) * close
                pa.meetLean = 9f * close; pb.meetLean = -9f * close
                pa.setAct(Act.HUG, 99f); pb.setAct(Act.HUG, 99f)
                if (show && rnd.nextFloat() < dt * 2.5f) fx.spawn(FxKind.HEART, e.cx + (rnd.nextFloat() - 0.5f) * s * 0.4f, pa.headY() - s * 0.1f, s * 0.2f) { vy = -55f * dp; max = 1.2f }
                if (e.t > e.dur) {
                    pa.meetLean = 0f; pb.meetLean = 0f
                    pa.x = e.cx - e.gap / 2f; pb.x = e.cx + e.gap / 2f
                    pa.setAct(Act.LOVE, 1.6f); pb.setAct(Act.LOVE, 1.6f)
                    after(e, 1.6f)
                }
            }
            Together.HIGHFIVE -> {
                val u = (e.t / e.dur).coerceIn(0f, 1f)
                val crouch = if (u < 0.3f) sin(u / 0.3f * PI.toFloat()) else 0f
                val jump = if (u in 0.3f..0.9f) sin((u - 0.3f) / 0.6f * PI.toFloat()) else 0f
                for (p in listOf(pa, pb)) { p.squash = 0.18f * crouch - 0.12f * jump; p.meetLift = 0.42f * jump }
                pa.x = e.cx - e.gap / 2f * (1f - 0.25f * jump); pb.x = e.cx + e.gap / 2f * (1f - 0.25f * jump)
                if (e.step == 0 && u > 0.6f) {
                    e.step = 1
                    pa.setAct(Act.HIGHFIVE, 0.5f); pb.setAct(Act.HIGHFIVE, 0.5f)
                    if (show) fx.burst(FxKind.SPARK, e.cx, pa.headY() - s * 0.55f, s * 0.16f, 8, 160f * dp)
                }
                if (e.t > e.dur) {
                    for (p in listOf(pa, pb)) { p.meetLift = 0f; p.kick(0.6f) }
                    pa.setAct(Act.GIGGLE, 1.4f); pb.setAct(Act.GIGGLE, 1.4f)
                    after(e, 1.4f)
                }
            }
            Together.COFFEE -> {
                e.pour = if (e.step == 0) (e.t / e.dur).coerceIn(0f, 1f) else 0f
                if (e.step == 0 && e.t > e.dur) {
                    e.step = 1; e.t = 0f
                    pa.setAct(Act.SIP, 99f, Prop.COFFEE); pb.setAct(Act.SIP, 99f, Prop.COFFEE)
                } else if (e.step == 1 && e.t > 4.5f) {
                    if (e.bad) { pa.setAct(Act.BORED, 2f); pb.setAct(Act.SULK, 2f) }
                    else { pa.setAct(Act.LOVE, 1.8f); pb.setAct(Act.GIGGLE, 1.8f) }
                    after(e, 2f)
                }
            }
            Together.COOK -> {
                if (e.step == 0 && e.t > e.dur) {
                    e.step = 1; e.t = 0f
                    pa.setAct(Act.PLAY, 99f); pb.setAct(Act.TASTE, 99f)
                } else if (e.step == 1 && e.t > 1.3f) {
                    e.good = if (e.bad) rnd.nextFloat() < 0.3f else rnd.nextFloat() < 0.75f
                    if (e.good) {
                        pb.setAct(Act.LOVE, 2.6f); pa.setAct(Act.CELEBRATE, 2.2f)
                        if (show) fx.burst(FxKind.HEART, pb.headX(), pb.headY(), s * 0.2f, 4, 70f * dp)
                    } else {
                        pb.setAct(Act.SURPRISED, 2.2f, text = "🌶️"); pa.setAct(Act.GIGGLE, 2.2f)
                        if (show) fx.burst(FxKind.PUFF, pb.headX(), pb.headY() - s * 0.2f, s * 0.25f, 5, 60f * dp)
                    }
                    after(e, 2.6f)
                }
            }
            Together.DANCE -> {
                if (show && rnd.nextFloat() < dt * 2f) fx.spawn(FxKind.NOTE, e.cx + (rnd.nextFloat() - 0.5f) * e.gap, pa.headY(), s * 0.22f) { vy = -50f * dp; max = 1.4f; color = listOf(0xFF9C7BF0.toInt(), 0xFFFF6B8B.toInt(), 0xFF58C1FF.toInt()).random() }
                if (e.t > e.dur) {
                    if (e.bad) { pa.setAct(Act.POSE, 1.8f); pb.setAct(Act.SULK, 1.8f) }   // rivals: somebody won
                    else { pa.setAct(Act.CELEBRATE, 1.6f); pb.setAct(Act.CELEBRATE, 1.6f) }
                    after(e, 1.8f)
                }
            }
            Together.NAP -> {
                pa.meetLean = 10f; pb.meetLean = -10f
                pa.x = e.cx - s * 0.33f; pb.x = e.cx + s * 0.33f
                if (e.t > e.dur) {
                    pa.meetLean = 0f; pb.meetLean = 0f; pa.x = e.cx - e.gap / 2f; pb.x = e.cx + e.gap / 2f
                    pa.setAct(Act.STRETCH, 2f); pb.setAct(Act.YAWN, 2f)
                    after(e, 2f)
                }
            }
            Together.FOOTBALL -> football(e, dt, s, show)
            Together.TAG -> {
                val runner = if (e.it == 0) b else a
                val chaser = if (e.it == 0) a else b
                val sp = 1.25f * s * (if (runner.member.personality == Personality.ENERGETIC) 1.3f else 1f)
                val lo = e.cx - 110f * dp; val hi = e.cx + 110f * dp
                runner.pet.x += e.runDir * sp * dt
                if (runner.pet.x < lo || runner.pet.x > hi) { runner.pet.x = runner.pet.x.coerceIn(lo, hi); e.runDir = -e.runDir }
                runner.pet.facing = e.runDir
                val toward = sign(runner.pet.x - chaser.pet.x).let { if (it == 0f) 1f else it }
                chaser.pet.x += toward * sp * 1.12f * dt
                chaser.pet.facing = toward
                for (p in listOf(pa, pb)) { p.walkPhase += dt * sp / (p.size * 0.12f) }
                if (abs(runner.pet.x - chaser.pet.x) < s * 0.45f && e.stepT <= 0f) {
                    e.it = 1 - e.it; e.stepT = 1.2f
                    runner.pet.setAct(Act.CHASE, 99f, text = "tag!"); chaser.pet.setAct(Act.CHASE, 99f)
                    runner.pet.kick(0.8f)
                    e.runDir = if (chaser.pet.x >= runner.pet.x) 1f else -1f
                }
                e.stepT -= dt
                if (e.t > e.dur) {
                    pa.setAct(Act.GIGGLE, 1.8f); pb.setAct(Act.GIGGLE, 1.8f)
                    after(e, 1.8f)
                }
            }
            Together.SCUFFLE -> when (e.step) {
                0 -> {
                    // a running start at each other
                    val u = (e.t / e.dur).coerceAtMost(1f)
                    pa.x = e.cx - e.gap / 2f * (1f - u * 0.8f); pb.x = e.cx + e.gap / 2f * (1f - u * 0.8f)
                    if (e.t > e.dur) {
                        e.step = 1; e.t = 0f; e.hidden = true
                        pa.meetHidden = true; pb.meetHidden = true
                        if (show) fx.burst(FxKind.PUFF, e.cx, e.y - s * 0.4f, s * 0.3f, 6, 120f * dp)
                    }
                }
                1 -> {
                    if (show && rnd.nextFloat() < dt * 6f) fx.spawn(FxKind.STAR, e.cx + (rnd.nextFloat() - 0.5f) * s * 1.2f, e.y - s * (0.3f + rnd.nextFloat() * 0.6f), s * 0.16f) {
                        vx = (rnd.nextFloat() - 0.5f) * 160f * dp; vy = -90f * dp; gravity = 260f * dp; max = 0.7f
                    }
                    if (show && rnd.nextFloat() < dt * 1.5f) fx.spawn(FxKind.EXCLAIM, e.cx + (rnd.nextFloat() - 0.5f) * s, e.y - s * 1.0f, s * 0.2f) { vy = -40f * dp; max = 0.6f }
                    if (e.t > 3.2f) {
                        e.step = 2; e.t = 0f; e.hidden = false
                        pa.meetHidden = false; pb.meetHidden = false
                        pa.x = e.cx - e.gap / 2f; pb.x = e.cx + e.gap / 2f
                        pa.setAct(Act.DIZZY, 99f); pb.setAct(Act.DIZZY, 99f)
                        pa.kick(1.2f); pb.kick(1.2f)
                        if (show) fx.burst(FxKind.PUFF, e.cx, e.y - s * 0.4f, s * 0.3f, 5, 90f * dp)
                    }
                }
                else -> if (e.t > 1.6f) {
                    // friends make up; rivals might; beef never does
                    val makeUp = when (e.tie) { null -> true; Tie.BEEF -> false; Tie.RIVALS -> rnd.nextFloat() < 0.4f; else -> true }
                    if (makeUp) {
                        pa.setAct(Act.HUG, 1.8f); pb.setAct(Act.HUG, 1.8f)
                        pa.x = e.cx - s * 0.36f; pb.x = e.cx + s * 0.36f
                    } else {
                        pa.setAct(Act.SULK, 2.6f, text = "hmph"); pb.setAct(Act.SULK, 2.6f)
                        pa.facing = -1f; pb.facing = 1f
                    }
                    after(e, 2.6f)
                }
            }
        }
    }

    private fun football(e: Encounter, dt: Float, s: Float, show: Boolean) {
        val pa = e.a.pet; val pb = e.b.pet
        val r = s * 0.13f
        val feet = e.y - r
        e.spin += dt * 6f
        if (e.flyT < 0f) {
            // at someone's feet: a little dribble, then a kick
            val h = if (e.holder == 0) pa else pb
            e.bx = h.x + h.facing * s * 0.3f; e.by = feet
            e.stepT += dt
            if (e.stepT > 0.7f + rnd.nextFloat() * 0.5f) {
                e.stepT = 0f
                h.setAct(Act.KICK, 0.45f)
                e.flyT = 0f; e.fx0 = e.bx
                val to = if (e.holder == 0) pb else pa
                e.fx1 = to.x + to.facing * s * 0.3f
                e.kicks++
            }
        } else {
            e.flyT += dt / 0.75f
            val u = e.flyT.coerceAtMost(1f)
            e.bx = e.fx0 + (e.fx1 - e.fx0) * u
            e.by = feet - sin(u * PI.toFloat()) * s * (if (e.kicks % 3 == 0) 0.9f else 0.4f)
            e.spin += dt * 10f
            if (u >= 1f) {
                e.flyT = -1f; e.holder = 1 - e.holder
                val h = if (e.holder == 0) pa else pb
                h.kick(0.4f)
                if (e.kicks % 4 == 0 && show) engine.fx.burst(FxKind.SPARK, e.bx, e.by, s * 0.12f, 5, 100f * dp)
            }
        }
        if (e.t > e.dur && e.flyT < 0f) {
            pa.setAct(Act.CELEBRATE, 1.6f); pb.setAct(if (e.bad) Act.SULK else Act.GIGGLE, 1.6f)
            after(e, 1.8f)
        }
    }

    // ------------------------------------------------------------------
    // News
    // ------------------------------------------------------------------

    private fun soloNews(f: Folk, text: String, emoji: String, place: Place, ids: List<String> = listOf(f.id), good: Boolean = true) {
        if (soloNewsCd > 0f) return
        soloNewsCd = 20f
        addNews(News(text, emoji, place, minuteOfDay.toInt(), ids, good))
    }

    private fun addNews(n: News) {
        if (news.firstOrNull()?.text == n.text) return
        news.addFirst(n)
        while (news.size > 40) news.removeLast()
        newsVersion++
    }

    // ------------------------------------------------------------------
    // For the screen
    // ------------------------------------------------------------------

    /** Who's under a touch at (x, y) in town px, front-most first. */
    fun folkAt(x: Float, y: Float): Folk? {
        var best: Folk? = null; var bestY = -1f
        for (f in folks) {
            if (f.inside || f.meet?.hidden == true || !f.visible) continue
            val p = f.pet
            val hw = max(p.size * 0.5f, 22f * dp)
            if (x < p.x - hw || x > p.x + hw) continue
            if (y > p.y + 8f * dp || y < p.y - p.size * 1.1f - 10f * dp) continue
            if (p.y > bestY) { bestY = p.y; best = f }
        }
        return best
    }

    /** What they're doing right now, for their card. */
    fun activity(f: Folk): String {
        val e = f.meet
        if (e != null) {
            val o = e.other(f).name
            return when (e.kind) {
                Together.SCUFFLE -> if (e.bad) "Squaring up to $o" else "Play fighting with $o"
                Together.CHAT -> if (e.bad) "Bickering with $o" else "Chatting with $o"
                Together.COOK -> "Cooking with $o"
                Together.COFFEE -> "Coffee with $o"
                Together.FOOTBALL -> "Football with $o"
                Together.TAG -> "Playing tag with $o"
                Together.HUG -> "Hugging $o"
                Together.HIGHFIVE -> "High five with $o"
                Together.DANCE -> if (e.bad) "Dance-off against $o" else "Dancing with $o"
                Together.NAP -> "Napping next to $o"
            }
        }
        if (f.inside) return if (f.doing == Doing.ASLEEP) "Asleep at home 💤" else "Indoors at home"
        val lot = f.lot ?: lotAt(f.pet.x)
        if (!f.settled) return if (f.goingIn) "Walking home" else "On the way to ${lot.place.label}"
        val act = f.pet.act
        val what = if (act == Act.IDLE) f.doing.label else act.label
        return "$what · ${lot.place.label}"
    }

    /** Everyone up and about right now. */
    fun awakeCount() = folks.count { !(it.inside && it.doing == Doing.ASLEEP) }

    fun follow(f: Folk): Float = f.pet.x

    companion object {
        /** How wide each place is along the street (dp). */
        val WIDTH_DP: Map<Place, Int> = mapOf(
            Place.POND to 380, Place.WOODS to 320, Place.CABIN to 280, Place.COZY_STREET to 460, Place.BAKERY to 260,
            Place.CAFE to 260, Place.SQUARE to 400, Place.BUNA_HOUSE to 300, Place.LIBRARY to 250, Place.PITCH to 460,
            Place.COURT to 320, Place.GARAGE to 280, Place.BUILD_YARD to 300, Place.DAYCARE to 300, Place.ARCADE to 280,
            Place.STUDIO to 270, Place.HQ to 280, Place.CASTLE to 380, Place.ICE_RINK to 340, Place.HOLLOW to 320,
            Place.OBSERVATORY to 320,
        )

        /** Doors along a place (0..1 across it): where people go in to sleep. Matches the painter. */
        fun doorsOf(p: Place): FloatArray = when (p) {
            Place.POND -> floatArrayOf(0.78f)
            Place.WOODS -> floatArrayOf(0.3f, 0.72f)
            Place.CABIN -> floatArrayOf(0.5f)
            Place.COZY_STREET -> floatArrayOf(0.17f, 0.5f, 0.83f)
            Place.BAKERY -> floatArrayOf(0.5f)
            Place.CAFE -> floatArrayOf(0.5f)
            Place.SQUARE -> floatArrayOf(0.5f)
            Place.BUNA_HOUSE -> floatArrayOf(0.5f)
            Place.LIBRARY -> floatArrayOf(0.5f)
            Place.PITCH -> floatArrayOf(0.12f)
            Place.COURT -> floatArrayOf(0.85f)
            Place.GARAGE -> floatArrayOf(0.3f)
            Place.BUILD_YARD -> floatArrayOf(0.75f)
            Place.DAYCARE -> floatArrayOf(0.5f)
            Place.ARCADE -> floatArrayOf(0.5f)
            Place.STUDIO -> floatArrayOf(0.5f)
            Place.HQ -> floatArrayOf(0.5f)
            Place.CASTLE -> floatArrayOf(0.5f)
            Place.ICE_RINK -> floatArrayOf(0.88f)
            Place.HOLLOW -> floatArrayOf(0.4f)
            Place.OBSERVATORY -> floatArrayOf(0.5f)
        }
    }
}
