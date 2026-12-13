package app.thematic.battle

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.character.Element
import app.thematic.character.Gift
import app.thematic.character.Member
import app.thematic.character.Spot
import app.thematic.character.Wilds
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.FxKind
import app.thematic.engine.Pet
import app.thematic.engine.World
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * A battle played back on a little stage. The two creatures on stage face each other on one ground line;
 * each uses its own power (the very animation it does on the phone) and what it sends lands on the other.
 * Everything comes from the battle's log, which the server (or [Battle.run], for practice) decided:
 * this only shows it.
 *
 * Plain Android drawing so it can be filmed in tests; the battle screen hosts it.
 */
class BattleShow(
    left: List<Battle.Pick>,
    right: List<Battle.Pick>,
    private val log: List<Battle.Ev>,
    /** Which of the log's two sides is drawn on the left (the player's own). */
    private val leftSide: Int,
    apps: Engine.AppInfoSource,
    val palette: Palette,
) {
    /** The page's own colours: paper, ink, a quieter ink, the one accent, and card white. */
    data class Palette(val paper: Int, val ink: Int, val soft: Int, val accent: Int, val card: Int)

    val engine = Engine(World(), apps).apply {
        staged = true
        dressUp = false
        pins = emptyList()
        pinSize = 1f
        config = Engine.Config(scale = 1f)
    }

    /** 1 = normal, 2 = quick. */
    var speed = 1f
    var done = false; private set
    /** Who won, once it's over: 0 the left (the player), 1 the right. */
    var winner = -1; private set
    var rounds = 0; private set

    private var w = 1f; private var h = 1f; private var dp = 1f
    private var ground = 0f
    private var size = 1f
    private var t = 0f
    private var font: Typeface? = null

    // ─────────────── the two sides ───────────────

    private class Motion(val t0: Float, val dur: Float, val kind: Int, val amp: Float)

    private inner class Side(val i: Int, picks: List<Battle.Pick>) {
        val fighters = picks.map { Battle.Fighter(it) }
        val members: List<Member> = picks.mapIndexed { k, p ->
            val m = Wilds.preview(p.kind, p.form, p.gold) ?: error("unknown creature ${p.kind}")
            m.copy(id = "stage$i.$k.${m.id}")
        }
        val dir = if (i == 0) 1f else -1f
        var at = 0
        val napped = BooleanArray(picks.size)
        var out = false            // napping and gone from the stage
        var pep = 0                // as of the last thing that happened
        var shown = 0f             // the bar, easing towards pep
        var ghost = 0f             // the part just lost, lighter, before it drains
        var ghostHold = 0f
        var status: Status? = null; var statusLeft = 0
        var guardLeft = 0; var guardColor = 0
        var spark = 0
        val moves = ArrayList<Motion>()
        var dx = 0f; var dy = 0f; var sc = 1f; var alpha = 1f
        val cur get() = fighters[at]
        fun max() = cur.maxPep

        fun enter(k: Int) {
            at = k; out = false
            pep = fighters[k].maxPep; shown = pep.toFloat(); ghost = shown
            status = null; statusLeft = 0; guardLeft = 0; spark = 0
        }
    }

    private val sides: Array<Side> = arrayOf(Side(0, left), Side(1, right))
    private fun scr(s: Int) = if (s == leftSide) 0 else 1
    private fun pet(side: Int): Pet? = engine.pets.getOrNull(side)

    // ─────────────── the director: one event at a time, each a short beat ───────────────

    private class Cue(val at: Float, val state: Boolean, val run: () -> Unit)

    private var ei = 0
    private var beatT = 0f
    private var beatDur = 0f
    private val cues = ArrayList<Cue>()
    private var skipping = false
    /** Who's acting now (their spot gets the accent). */
    var actor = -1; private set

    init {
        sides[0].enter(0); sides[1].enter(0)
        cast()
    }

    /** Lay the stage out in a w×h box. */
    fun layout(width: Int, height: Int, density: Float, typeface: Typeface?) {
        w = width.toFloat(); h = height.toFloat(); dp = density; font = typeface
        engine.setTypeface(typeface)
        val wd = engine.world
        wd.width = w; wd.height = h; wd.dp = dp; wd.statusBarH = 0f; wd.onHomeScreen = false
        ground = h * 0.68f
        wd.navBarH = (h - ground - 2f * dp).coerceAtLeast(0f)
        size = min(w * 0.28f, ground * 0.36f)
        engine.pinSize = size
        engine.pins = listOf(w * 0.27f to ground, w * 0.73f to ground)
        wd.version++
        for (p in paints) p.textSize = 13f * dp
    }

    private fun cast() {
        engine.setSquad(listOf(sides[0].members[sides[0].at] to Spot.ROAM, sides[1].members[sides[1].at] to Spot.ROAM))
        engine.pets.forEach { it.hunger = 95f; it.joy = 90f; it.think = 999f }
    }

    fun step(dtIn: Float) {
        val dt = dtIn.coerceIn(0f, 0.1f) * speed
        t += dt
        if (!done) {
            if (ei == 0 && cues.isEmpty() && beatDur == 0f) next()
            beatT += dt
            runCues(beatT)
            if (beatT >= beatDur) next()
        }
        for (s in 0..1) {
            val p = pet(s) ?: continue
            if (p.act != Act.GIFT) { p.facing = sides[s].dir; p.lookTX = sides[s].dir * 0.6f }
            p.think = 999f
        }
        engine.step(dt)
        for (sd in sides) ease(sd, dt)
        bits.removeAll { t - it.t0 > it.dur }
    }

    private fun runCues(upTo: Float) {
        while (cues.isNotEmpty() && cues[0].at <= upTo) {
            val c = cues.removeAt(0)
            if (!skipping || c.state) c.run()
        }
    }

    private fun next() {
        runCues(Float.MAX_VALUE)
        if (ei >= log.size) { done = true; actor = -1; return }
        val e = log[ei++]
        beatT = 0f
        plan(e)
        cues.sortBy { it.at }
    }

    /** Straight to the end: everything still to come happens at once, then the winner's moment plays. */
    fun skip() {
        if (done) return
        skipping = true
        runCues(Float.MAX_VALUE)
        while (ei < log.size && log[ei] !is Battle.Ev.End) {
            val e = log[ei++]
            plan(e)
            cues.sortBy { it.at }
            runCues(Float.MAX_VALUE)
        }
        skipping = false
        for (sd in sides) { sd.shown = sd.pep.toFloat(); sd.ghost = sd.shown; sd.moves.clear() }
        bits.clear()
        cast()
        beatT = 0f; beatDur = 0f
        next()
    }

    private fun cue(at: Float, state: Boolean = false, run: () -> Unit) { cues += Cue(at, state, run) }

    private fun plan(e: Battle.Ev) {
        when (e) {
            is Battle.Ev.In -> planIn(e)
            is Battle.Ev.Up -> planUp(scr(e.s))
            is Battle.Ev.Act -> planAct(e)
            is Battle.Ev.Skip -> planSkip(scr(e.s), e.why)
            is Battle.Ev.Tick -> planTick(e)
            is Battle.Ev.Nap -> planNap(scr(e.s))
            is Battle.Ev.End -> planEnd(e)
        }
    }

    private fun planIn(e: Battle.Ev.In) {
        val s = scr(e.s); val sd = sides[s]
        if (e.i == 0) { beatDur = 0.45f; return }   // the first two are on stage from the start
        beatDur = 1.0f
        cue(0f, state = true) {
            sd.enter(e.i)
            cast()
            sd.moves.clear()
            sd.moves += Motion(t, 0.55f, SLIDE_IN, w * 0.22f)
        }
        cue(0.5f) { pet(s)?.kick(1.4f) }
    }

    private fun planUp(s: Int) {
        val sd = sides[s]
        beatDur = 1.2f
        actor = s
        cue(0f, state = true) { sd.spark = 2 }
        cue(0f) {
            pet(s)?.let { p -> engine.perform(p, Act.POSE, 1.3f); engine.sparkle(p, FxKind.STAR, 8) }
            pill(s, "Sparkle", palette.accent, 1.1f)
            sd.moves += Motion(t, 0.7f, PUFF, 0.08f)
        }
    }

    private fun startTurn(sd: Side) {
        // a sleepy or frozen one shakes it off as its go comes round
        if (sd.status == Status.SLEEPY || sd.status == Status.STILL) { sd.status = null; sd.statusLeft = 0 }
        pet(sd.i)?.still = false
    }

    /** What the battle does after each go (Battle.run's after). */
    private fun afterTurn(sd: Side) {
        if (sd.spark > 0) sd.spark--
        val st = sd.status
        if (st != null && st != Status.TOASTY && st != Status.SLEEPY && st != Status.STILL) {
            sd.statusLeft--
            if (sd.statusLeft <= 0) sd.status = null
        }
    }

    private fun planSkip(s: Int, why: Status) {
        val sd = sides[s]
        beatDur = 1.1f
        actor = s
        cue(0f, state = true) { startTurn(sd) }
        cue(0f) {
            val p = pet(s) ?: return@cue
            if (why == Status.STILL) { p.still = true; p.stillAt = engine.time; ring(s, 0xFFB7C3D6.toInt(), 0.9f) }
            else { engine.perform(p, Act.SLEEP, 1.0f); zzz(s) }
        }
        cue(1.0f) { pet(s)?.still = false }
        cue(1.05f, state = true) { afterTurn(sd) }
    }

    private fun planTick(e: Battle.Ev.Tick) {
        val s = scr(e.s); val sd = sides[s]
        beatDur = 0.8f
        cue(0f, state = true) {
            hurt(sd, e.pep[e.s])
            sd.statusLeft--
            if (sd.statusLeft <= 0) sd.status = null
        }
        cue(0f) {
            pet(s)?.kick(1.2f)
            val (x, y) = mid(s)
            burst(x, y, Element.EMBER, 5, 0.5f)
        }
    }

    private fun planNap(s: Int) {
        val sd = sides[s]
        beatDur = 1.3f
        cue(0f) { pet(s)?.let { engine.perform(it, Act.SLEEP, 6f) } }
        cue(0.55f) { sd.moves += Motion(t, 0.7f, NAP_OUT, 10f * dp) }
        cue(1.25f, state = true) { sd.napped[sd.at] = true; sd.out = true; sd.status = null; sd.guardLeft = 0; sd.spark = 0 }
    }

    private fun planEnd(e: Battle.Ev.End) {
        val s = scr(e.w)
        beatDur = 2.6f
        actor = -1
        cue(0f, state = true) { winner = s; rounds = e.r }
        cue(0.1f) {
            pet(s)?.let { p -> if (!sides[s].out) { engine.perform(p, Act.CELEBRATE, 3f); engine.confetti(p) } }
        }
    }

    private fun planAct(e: Battle.Ev.Act) {
        val s = scr(e.s); val f = 1 - s
        val sd = sides[s]; val fd = sides[f]
        val me = sd.cur
        actor = s
        cue(0f, state = true) { startTurn(sd) }
        val mv = me.move
        val gift = me.w.gift
        val elem = me.elem
        // hits land a moment after the move is made; the power's own show is longer than a boop
        val first: Float
        if (e.gift) {
            val common = gift == Gift.NONE
            first = if (common) 0.42f else 1.05f
            beatDur = (if (common) 1.35f else 2.05f) + 0.26f * max(0, e.hits.size - 1)
            cue(0f) { doMove(s, mv, gift, e.hits.size) }
            cue(0.12f) { pill(s, mv.word, elem.color, 1.3f) }
            if (e.heal > 0) cue(0.6f, state = true) { sd.pep = min(sd.max(), sd.pep + e.heal); sd.status = null; if (!skipping) heal(s) }
            if (mv.guardN > 0) cue(0.7f, state = true) { sd.guardLeft = mv.guardN; sd.guardColor = elem.color; if (!skipping) ring(s, elem.color, 0.6f) }
            if (mv.buffN > 0) cue(0.7f) { ticks(s, elem.color) }
        } else {
            first = 0.17f
            beatDur = 0.82f
            cue(0f) { sd.moves += Motion(t, 0.46f, LUNGE, (abs(posX(1) - posX(0)) * 0.24f)) }
        }
        var running = fd.pep
        e.hits.forEachIndexed { k, hit ->
            val at = first + k * 0.26f
            val after = if (hit.miss) running else max(0, running - hit.d)
            running = after
            if (e.gift && gift != Gift.NONE && elem != Element.ZAP) cue(at - 0.24f) { shot(s, elem, k) }
            cue(at, state = true) {
                if (!hit.miss && fd.guardLeft > 0) fd.guardLeft--
                if (hit.miss) { if (!skipping) dodge(f) } else hurt(fd, after)
                if (!skipping && !hit.miss) impact(s, f, e.gift, elem, hit)
            }
        }
        val lastHit = first + max(0, e.hits.size - 1) * 0.26f
        val st = e.st
        if (st != null) cue(lastHit + 0.3f, state = true) {
            fd.status = st; fd.statusLeft = if (st == Status.TOASTY) 3 else 2
            if (!skipping) feel(f, st)
        }
        // the log says exactly where both stand after the go
        cue(beatDur - 0.05f, state = true) {
            sd.pep = e.pep[e.s]; fd.pep = e.pep[1 - e.s]
            afterTurn(sd)
        }
    }

    /** The move itself, on the creature making it. */
    private fun doMove(s: Int, mv: Move, gift: Gift, hits: Int) {
        val sd = sides[s]
        val p = pet(s) ?: return
        val gap = abs(posX(1) - posX(0))
        if (gift != Gift.NONE) { engine.perform(p, Act.GIFT, 3f); return }
        when (mv.id) {
            "pounce" -> { sd.moves += Motion(t, 0.62f, LUNGE, gap * 0.42f); sd.moves += Motion(t, 0.5f, HOP, size * 0.45f) }
            "romp" -> { sd.moves += Motion(t, 0.4f, LUNGE, gap * 0.3f); sd.moves += Motion(t + 0.28f, 0.4f, LUNGE, gap * 0.3f) }
            "thump" -> { sd.moves += Motion(t, 0.45f, HOP, size * 0.5f); engine.perform(p, Act.PLAY, 1f) }
            "puff" -> { sd.moves += Motion(t, 1.1f, PUFF, 0.16f); p.kick(2f) }
            "splash" -> { engine.perform(p, Act.PLAY, 1.2f); sd.moves += Motion(t, 0.4f, LUNGE, gap * 0.12f) }
            "chill" -> engine.perform(p, Act.SIP, 1.6f)
            "stand" -> { engine.perform(p, Act.POSE, 1.4f); sd.moves += Motion(t, 1.0f, PUFF, 0.1f) }
            else -> sd.moves += Motion(t, 0.46f, LUNGE, gap * 0.24f)
        }
        if (hits > 1 && mv.id != "romp") sd.moves += Motion(t + 0.3f, 0.4f, LUNGE, gap * 0.18f)
    }

    private fun hurt(sd: Side, after: Int) {
        if (after < sd.pep) { sd.ghost = max(sd.ghost, sd.shown); sd.ghostHold = 0.32f }
        sd.pep = after
        if (skipping) { sd.shown = after.toFloat(); sd.ghost = sd.shown }
    }

    private fun ease(sd: Side, dt: Float) {
        sd.shown += (sd.pep - sd.shown) * min(1f, dt * 12f)
        if (sd.ghostHold > 0f) sd.ghostHold -= dt
        else sd.ghost += (sd.shown - sd.ghost) * min(1f, dt * 4f)
        if (sd.ghost < sd.shown) sd.ghost = sd.shown
        // where it's drawn: steps, hops and fades, all from its spot
        sd.dx = 0f; sd.dy = 0f; sd.sc = 1f
        var a = if (sd.out) 0f else 1f
        val it = sd.moves.iterator()
        while (it.hasNext()) {
            val m = it.next()
            val u = (t - m.t0) / m.dur
            if (u < 0f) continue
            if (u > 1f) { it.remove(); continue }
            when (m.kind) {
                LUNGE -> { val k = if (u < 0.3f) easeOut(u / 0.3f) else 1f - smooth((u - 0.3f) / 0.7f); sd.dx += sd.dir * m.amp * k }
                HOP -> sd.dy -= m.amp * 4f * u * (1f - u)
                RECOIL -> { val k = sin(PI.toFloat() * u) * (1f - u); sd.dx -= sd.dir * m.amp * k }
                DODGE -> { val k = sin(PI.toFloat() * u); sd.dx -= sd.dir * m.amp * k; sd.dy -= m.amp * 0.45f * k }
                PUFF -> sd.sc *= 1f + m.amp * sin(PI.toFloat() * u)
                SLIDE_IN -> { sd.dx -= sd.dir * m.amp * (1f - easeOut(u)); a *= easeOut(u) }
                NAP_OUT -> { a *= 1f - smooth(u); sd.dy += m.amp * u }
            }
        }
        sd.alpha = a
    }

    // ─────────────── where things are ───────────────

    private fun posX(s: Int) = pet(s)?.x ?: (if (s == 0) w * 0.27f else w * 0.73f)
    private fun bodyH(s: Int) = pet(s)?.let { engine.heightOf(it) } ?: size
    private fun mid(s: Int): Pair<Float, Float> {
        val sd = sides[s]
        return (posX(s) + sd.dx) to (ground + sd.dy - bodyH(s) * 0.55f)
    }

    // ─────────────── little effects of our own (two flat colours each, short-lived) ───────────────

    private class Bit(
        val kind: Int, val t0: Float, val dur: Float,
        val x: Float, val y: Float, val x2: Float = 0f, val y2: Float = 0f,
        val color: Int = 0, val size: Float = 0f, val n: Int = 0, val seed: Int = 0, val elem: Element? = null,
    )

    private val bits = ArrayList<Bit>()

    private fun pill(s: Int, word: String, color: Int, hold: Float) { pills[s] = Pill(word, color, t, hold) }
    private class Pill(val word: String, val color: Int, val t0: Float, val hold: Float)
    private val pills = arrayOfNulls<Pill>(2)

    private fun shot(s: Int, elem: Element, k: Int) {
        val (x0, y0) = mid(s); val (x1, y1) = mid(1 - s)
        bits += Bit(SHOT, t, 0.26f, x0 + sides[s].dir * size * 0.3f, y0 - size * 0.1f, x1, y1, elem.color, size * 0.13f, seed = k, elem = elem)
    }

    private fun impact(s: Int, f: Int, gift: Boolean, elem: Element, hit: Battle.Hit) {
        val p = pet(f)
        val (x, y) = mid(f)
        sides[f].moves += Motion(t, 0.32f, RECOIL, 6f * dp + (if (hit.lucky) 6f * dp else 0f))
        p?.kick(if (hit.lucky) 3f else 2f)
        if (p != null && p.act != Act.SLEEP && !p.still) engine.perform(p, Act.SURPRISED, 0.6f)
        if (gift) {
            when (elem) {
                Element.ZAP -> bits += Bit(BOLT, t - 0.05f, 0.48f, x, y, color = elem.color, size = bodyH(f) * 1.6f, seed = (t * 100).toInt())
                Element.FROST -> bits += Bit(SHARDS, t, 0.7f, x, ground, color = elem.color, size = size * 0.34f, n = 4)
                else -> {}
            }
            burst(x, y, elem, if (hit.lucky) 8 else 5, 0.45f)
        } else {
            bits += Bit(TICKS, t, 0.3f, x - sides[f].dir * size * 0.32f, y, color = palette.ink, size = size * 0.2f, seed = sides[s].i)
        }
        if (hit.lucky) bits += Bit(TWINKLE, t, 0.56f, x, y - bodyH(f) * 0.6f, color = 0xFFE3B72E.toInt(), size = size * 0.3f)
        if (hit.block > 0) ring(f, if (sides[f].guardColor != 0) sides[f].guardColor else palette.soft, 0.45f)
    }

    private fun burst(x: Float, y: Float, elem: Element, n: Int, dur: Float) {
        bits += Bit(BURST, t, dur, x, y, color = elem.color, size = size * 0.1f, n = n, seed = (t * 977).toInt(), elem = elem)
    }

    private fun dodge(f: Int) {
        sides[f].moves += Motion(t, 0.4f, DODGE, size * 0.3f)
        val (x, y) = mid(f)
        bits += Bit(WHOOSH, t, 0.4f, x - sides[f].dir * size * 0.5f, y, color = palette.soft, size = size * 0.6f)
    }

    private fun ring(s: Int, color: Int, dur: Float) {
        val (x, y) = mid(s)
        bits += Bit(RING, t, dur, x, y, color = color, size = max(engine.pets.getOrNull(s)?.let { engine.widthOf(it) } ?: size, bodyH(s)) * 0.75f)
    }

    private fun heal(s: Int) {
        val (x, y) = mid(s)
        for (k in 0..2) bits += Bit(PLUS, t + k * 0.12f, 0.7f, x + (k - 1) * size * 0.35f, y, color = 0xFF5FB46C.toInt(), size = size * 0.12f)
    }

    private fun ticks(s: Int, color: Int) {
        val (x, y) = mid(s)
        bits += Bit(UPTICKS, t, 0.5f, x, y - bodyH(s) * 0.55f, color = color, size = size * 0.18f)
    }

    private fun zzz(s: Int) {
        val (x, y) = mid(s)
        bits += Bit(ZZZ, t, 1.0f, x + sides[s].dir * size * 0.3f, y - bodyH(s) * 0.5f, color = palette.soft, size = size * 0.16f)
    }

    /** The one on the receiving end shows how it feels. */
    private fun feel(f: Int, st: Status) {
        val p = pet(f) ?: return
        when (st) {
            Status.SOGGY -> engine.rinse(p)
            Status.CHILLY -> engine.perform(p, Act.SHIVER, 1.2f)
            Status.SLEEPY -> { engine.perform(p, Act.YAWN, 1.2f); zzz(f) }
            Status.DIZZY -> engine.perform(p, Act.DIZZY, 1.2f)
            Status.TOASTY -> { val (x, y) = mid(f); burst(x, y, Element.EMBER, 4, 0.5f) }
            Status.HUSHED -> engine.perform(p, Act.SAD, 1.0f)
            Status.STILL -> { p.still = true; p.stillAt = engine.time }
        }
    }

    // ─────────────── drawing ───────────────

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val paints = listOf(text)
    private val dash = DashPathEffect(floatArrayOf(6f, 6f), 0f)
    private val path = Path()
    private val rect = RectF()

    /** The whole stage. [paper]: also fill the background (films); the screen has its own. */
    fun draw(c: Canvas, paper: Boolean = false) {
        if (paper) c.drawColor(palette.paper)
        // one ground line, a spot for each
        line.pathEffect = null; line.strokeWidth = 1.5f * dp; line.color = withAlpha(palette.ink, 0.18f)
        c.drawLine(w * 0.06f, ground, w * 0.94f, ground, line)
        for (s in 0..1) {
            val sd = sides[s]
            val sw = (pet(s)?.let { engine.widthOf(it) } ?: size) * 0.62f * sd.sc
            rect.set(posX(s) - sw, ground - sw * 0.16f, posX(s) + sw, ground + sw * 0.16f)
            fill.color = withAlpha(palette.ink, 0.06f * max(sd.alpha, 0.3f)); c.drawOval(rect, fill)
            line.strokeWidth = (if (actor == s) 2f else 1f) * dp
            line.color = if (actor == s) palette.accent else withAlpha(palette.ink, 0.22f)
            c.drawOval(rect, line)
        }
        // the creatures
        for (s in 0..1) {
            val sd = sides[s]; val p = pet(s) ?: continue
            if (sd.alpha <= 0.01f) continue
            val save = if (sd.alpha < 0.99f) c.saveLayerAlpha(null, (sd.alpha * 255).toInt()) else c.save()
            c.translate(sd.dx, sd.dy)
            if (sd.sc != 1f) c.scale(sd.sc, sd.sc, p.x, p.y)
            engine.drawPet(c, p)
            c.restoreToCount(save)
        }
        engine.drawOverlays(c)
        // shields and a sparkled-up glow, while they last
        for (s in 0..1) {
            val sd = sides[s]
            if (sd.out || sd.alpha < 0.5f) continue
            val (x, y) = mid(s)
            val r = max(pet(s)?.let { engine.widthOf(it) } ?: size, bodyH(s)) * 0.72f
            if (sd.guardLeft > 0) {
                line.pathEffect = null; line.strokeWidth = 2f * dp; line.color = withAlpha(sd.guardColor, 0.85f)
                c.drawCircle(x, y, r, line)
                line.color = withAlpha(0xFFFFFFFF.toInt(), 0.9f)
                rect.set(x - r * 0.8f, y - r * 0.8f, x + r * 0.8f, y + r * 0.8f)
                c.drawArc(rect, 200f, 50f, false, line)
            }
            if (sd.spark > 0) for (k in 0..2) {
                val a = t * 1.6f + k * 2.09f
                star(c, x + cos(a) * r * 0.95f, y + sin(a) * r * 0.55f, size * 0.07f, palette.accent)
            }
        }
        for (b in bits) drawBit(c, b)
        // a name and a bar under each, a mark for how it feels, the move's name above whoever makes it
        for (s in 0..1) drawStand(c, s)
        drawBench(c)
    }

    private fun drawStand(c: Canvas, s: Int) {
        val sd = sides[s]
        val x = posX(s)
        val bw = min(w * 0.34f, size * 1.7f); val bh = 9f * dp
        val top = ground + 22f * dp
        // the name
        text.color = withAlpha(palette.ink, if (sd.out) 0.35f else 0.9f); text.typeface = font; text.textSize = 13f * dp
        c.drawText(sd.cur.w.name, x, top - 6f * dp, text)
        // five pieces with gaps: no numbers, the lost part goes light, then drains
        val gap = 3f * dp
        val seg = (bw - gap * 4) / 5f
        val frac = (sd.shown / sd.max()).coerceIn(0f, 1f)
        val ghost = (sd.ghost / sd.max()).coerceIn(0f, 1f)
        for (k in 0 until 5) {
            val l = x - bw / 2 + k * (seg + gap)
            rect.set(l, top, l + seg, top + bh)
            fill.color = withAlpha(palette.ink, 0.08f); c.drawRoundRect(rect, bh / 2, bh / 2, fill)
            val segFrom = k / 5f; val segTo = (k + 1) / 5f
            val g = ((ghost - segFrom) / (segTo - segFrom)).coerceIn(0f, 1f)
            val f = ((frac - segFrom) / (segTo - segFrom)).coerceIn(0f, 1f)
            if (g > 0f) { rect.set(l, top, l + seg * g, top + bh); fill.color = withAlpha(palette.ink, 0.28f); c.drawRoundRect(rect, bh / 2, bh / 2, fill) }
            if (f > 0f) { rect.set(l, top, l + seg * f, top + bh); fill.color = if (frac < 0.3f) 0xFFE0785A.toInt() else palette.ink; c.drawRoundRect(rect, bh / 2, bh / 2, fill) }
        }
        // how it feels: a little mark beside the bar
        sd.status?.let { st -> if (!sd.out) mark(c, st, x + sd.dir * 0f + bw / 2 + 12f * dp, top + bh / 2) }
        // the move's name, above its head
        val pl = pills[s] ?: return
        val age = t - pl.t0
        if (age > pl.hold + 0.25f) { pills[s] = null; return }
        val pop = if (age < 0.16f) 0.85f + 0.15f * easeOut(age / 0.16f) else 1f
        val fade = if (age > pl.hold) 1f - (age - pl.hold) / 0.25f else 1f
        text.textSize = 14f * dp * pop
        val tw = text.measureText(pl.word)
        val ph = 26f * dp * pop
        val pw = tw + 34f * dp * pop
        val cy = ground + sd.dy - bodyH(s) * 1.45f - 18f * dp
        val cx = (x + sd.dx).coerceIn(pw / 2 + 6f * dp, w - pw / 2 - 6f * dp)
        rect.set(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2)
        fill.color = withAlpha(palette.card, fade); c.drawRoundRect(rect, ph / 2, ph / 2, fill)
        line.pathEffect = null; line.strokeWidth = 1f * dp; line.color = withAlpha(palette.ink, 0.5f * fade); c.drawRoundRect(rect, ph / 2, ph / 2, line)
        fill.color = withAlpha(pl.color, fade); c.drawCircle(rect.left + 13f * dp * pop, cy, 5f * dp * pop, fill)
        text.color = withAlpha(palette.ink, fade)
        c.drawText(pl.word, cx + 7f * dp * pop, cy + text.textSize * 0.35f, text)
    }

    /** Each team's three as dots along the top: whose turn, who's napping. */
    private fun drawBench(c: Canvas) {
        for (s in 0..1) {
            val sd = sides[s]
            val n = sd.fighters.size
            for (k in 0 until n) {
                val r = 6f * dp
                val x = if (s == 0) 18f * dp + k * 18f * dp else w - 18f * dp - k * 18f * dp
                val y = 18f * dp
                val col = sd.fighters[k].elem.color
                if (sd.napped[k]) {
                    line.pathEffect = null; line.strokeWidth = 1.2f * dp; line.color = withAlpha(palette.ink, 0.3f); c.drawCircle(x, y, r * 0.8f, line)
                } else {
                    fill.color = col; c.drawCircle(x, y, if (k == sd.at) r else r * 0.75f, fill)
                    if (k == sd.at) { line.strokeWidth = 1.5f * dp; line.color = palette.ink; c.drawCircle(x, y, r + 2.5f * dp, line) }
                }
            }
        }
    }

    private fun mark(c: Canvas, st: Status, x: Float, y: Float) {
        val r = 9f * dp
        fill.color = palette.card; c.drawCircle(x, y, r, fill)
        line.pathEffect = null; line.strokeWidth = 1f * dp; line.color = withAlpha(palette.ink, 0.4f); c.drawCircle(x, y, r, line)
        line.strokeWidth = 1.5f * dp
        when (st) {
            Status.SOGGY -> { fill.color = 0xFF3FA2CF.toInt(); drop(c, x, y + r * 0.15f, r * 0.5f) }
            Status.CHILLY -> { line.color = 0xFF79B4EA.toInt(); for (k in 0..2) { val a = k * PI.toFloat() / 3f; c.drawLine(x - cos(a) * r * 0.55f, y - sin(a) * r * 0.55f, x + cos(a) * r * 0.55f, y + sin(a) * r * 0.55f, line) } }
            Status.SLEEPY -> { text.textSize = r * 1.2f; text.color = palette.ink; c.drawText("z", x, y + r * 0.4f, text) }
            Status.DIZZY -> { line.color = 0xFF8A5BD6.toInt(); rect.set(x - r * 0.5f, y - r * 0.5f, x + r * 0.5f, y + r * 0.5f); c.drawArc(rect, 0f, 280f, false, line) }
            Status.TOASTY -> { fill.color = 0xFFEC8A45.toInt(); flame(c, x, y + r * 0.35f, r * 0.55f) }
            Status.HUSHED -> { fill.color = palette.ink; for (k in -1..1) c.drawCircle(x + k * r * 0.4f, y, r * 0.12f, fill) }
            Status.STILL -> { line.color = palette.ink; c.drawLine(x - r * 0.35f, y - r * 0.5f, x + r * 0.35f, y + r * 0.5f, line); c.drawLine(x + r * 0.35f, y - r * 0.5f, x - r * 0.35f, y + r * 0.5f, line); c.drawLine(x - r * 0.35f, y - r * 0.5f, x + r * 0.35f, y - r * 0.5f, line); c.drawLine(x - r * 0.35f, y + r * 0.5f, x + r * 0.35f, y + r * 0.5f, line) }
        }
    }

    private fun drawBit(c: Canvas, b: Bit) {
        val u = ((t - b.t0) / b.dur)
        if (u < 0f || u > 1f) return
        line.pathEffect = null
        when (b.kind) {
            SHOT -> {
                // a little piece of the power, arcing across
                val k = easeInOut(u)
                val x = b.x + (b.x2 - b.x) * k
                val y = b.y + (b.y2 - b.y) * k - sin(PI.toFloat() * k) * size * (0.25f + 0.1f * b.seed)
                piece(c, b.elem!!, x, y, b.size, t * 6f)
            }
            BURST -> {
                val shrink = 1f - easeIn(u)
                for (k in 0 until b.n) {
                    val a = (b.seed * 0.37f + k * 2f * PI.toFloat() / b.n)
                    val d = size * 0.55f * easeOut(u)
                    piece(c, b.elem!!, b.x + cos(a) * d, b.y + sin(a) * d * 0.8f - size * 0.15f * u, b.size * shrink, a + u * 3f)
                }
            }
            BOLT -> {
                // one zigzag from above, full by 160 ms, broken by 320, gone by 480
                val top = b.y - b.size
                val segs = 5
                path.reset(); path.moveTo(b.x + size * 0.1f, top)
                for (k in 1..segs) {
                    val yy = top + (b.y - top) * k / segs
                    val xx = b.x + (if (k % 2 == 0) -1f else 1f) * size * 0.12f * (1f - k / segs.toFloat() * 0.5f)
                    path.lineTo(xx, yy)
                }
                val a = if (u < 0.33f) 1f else 1f - (u - 0.33f) / 0.67f
                line.strokeWidth = 5f * dp; line.color = withAlpha(b.color, a)
                if (u > 0.5f) line.pathEffect = dash
                c.drawPath(path, line)
                line.strokeWidth = 2f * dp; line.color = withAlpha(0xFFFFFFFF.toInt(), a)
                c.drawPath(path, line)
                line.pathEffect = null
                for (sd in -1..1 step 2) {
                    line.strokeWidth = 2f * dp; line.color = withAlpha(b.color, a)
                    val fx = b.x + sd * size * 0.45f; val fy = b.y - size * 0.1f
                    c.drawLine(fx, fy, fx + sd * size * 0.08f, fy - size * 0.1f, line)
                    c.drawLine(fx + sd * size * 0.08f, fy - size * 0.1f, fx + sd * size * 0.02f, fy - size * 0.18f, line)
                }
            }
            SHARDS -> {
                // a few ice points come up out of the ground round its feet
                for (k in 0 until b.n) {
                    val off = (k - (b.n - 1) / 2f) * size * 0.32f
                    val grow = easeOut(((u * b.dur - k * 0.04f) / 0.2f).coerceIn(0f, 1f)) * (if (u > 0.75f) 1f - (u - 0.75f) / 0.25f else 1f)
                    val hgt = b.size * (0.7f + 0.3f * ((k * 7) % 3) / 2f) * grow
                    path.reset()
                    path.moveTo(b.x + off - b.size * 0.22f, b.y); path.lineTo(b.x + off + (k - 1.5f) * 2f * dp, b.y - hgt); path.lineTo(b.x + off + b.size * 0.22f, b.y); path.close()
                    fill.color = b.color; c.drawPath(path, fill)
                    path.reset()
                    path.moveTo(b.x + off - b.size * 0.04f, b.y); path.lineTo(b.x + off + (k - 1.5f) * 2f * dp, b.y - hgt); path.lineTo(b.x + off + b.size * 0.1f, b.y); path.close()
                    fill.color = 0xFFFFFFFF.toInt(); c.drawPath(path, fill)
                }
            }
            TICKS -> {
                line.strokeWidth = 2f * dp; line.color = withAlpha(b.color, 1f - u)
                for (k in -1..1) {
                    val a = PI.toFloat() + k * 0.6f + (if (b.seed == 0) 0f else PI.toFloat())
                    val r0 = b.size * (0.4f + u * 0.6f); val r1 = r0 + b.size * 0.6f * (1f - u)
                    c.drawLine(b.x + cos(a) * r0, b.y + sin(a) * r0, b.x + cos(a) * r1, b.y + sin(a) * r1, line)
                }
            }
            RING -> {
                val k = if (u < 0.3f) 1.08f * easeOut(u / 0.3f) else 1f + 0.08f * (1f - (u - 0.3f) / 0.7f)
                line.strokeWidth = 2f * dp; line.color = withAlpha(b.color, 1f - easeIn(u))
                c.drawCircle(b.x, b.y, b.size * k, line)
            }
            WHOOSH -> {
                line.strokeWidth = 2f * dp; line.color = withAlpha(b.color, 1f - u); line.pathEffect = dash
                rect.set(b.x - b.size * 0.5f, b.y - b.size * 0.6f, b.x + b.size * 0.5f, b.y + b.size * 0.6f)
                c.drawArc(rect, 120f + u * 60f, 120f, false, line)
                line.pathEffect = null
            }
            TWINKLE -> {
                val k = if (u < 0.4f) easeOut(u / 0.4f) else 1f - easeIn((u - 0.4f) / 0.6f)
                star(c, b.x, b.y, b.size * k, b.color)
            }
            PLUS -> {
                val y = b.y - size * 0.5f * easeOut(u)
                val s = b.size * (1f - easeIn(u))
                line.strokeWidth = 3f * dp; line.color = b.color
                c.drawLine(b.x - s, y, b.x + s, y, line); c.drawLine(b.x, y - s, b.x, y + s, line)
            }
            UPTICKS -> {
                line.strokeWidth = 2f * dp; line.color = withAlpha(b.color, 1f - u)
                for (k in -1..1) {
                    val x = b.x + k * b.size * 0.9f; val y = b.y - b.size * u
                    c.drawLine(x - b.size * 0.2f, y + b.size * 0.15f, x, y - b.size * 0.1f, line)
                    c.drawLine(x, y - b.size * 0.1f, x + b.size * 0.2f, y + b.size * 0.15f, line)
                }
            }
            ZZZ -> {
                text.typeface = font; text.color = withAlpha(b.color, 1f - u)
                for (k in 0..2) {
                    val ku = (u - k * 0.18f).coerceIn(0f, 1f)
                    if (ku <= 0f) continue
                    text.textSize = b.size * (0.8f + k * 0.35f)
                    c.drawText("z", b.x + k * b.size * 0.7f, b.y - ku * size * 0.5f - k * b.size, text)
                }
            }
        }
    }

    /** One small piece of an element: a drop, a flicker of flame, a flake, a petal, a swirl, a star. */
    private fun piece(c: Canvas, e: Element, x: Float, y: Float, r: Float, spin: Float) {
        if (r <= 0.5f) return
        when (e) {
            Element.SPLASH -> { fill.color = e.color; drop(c, x, y, r); fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(x - r * 0.3f, y + r * 0.1f, r * 0.22f, fill) }
            Element.EMBER -> { fill.color = e.color; flame(c, x, y, r); fill.color = 0xFFFFE3A3.toInt(); flame(c, x, y + r * 0.25f, r * 0.45f) }
            Element.FROST -> {
                line.strokeWidth = max(1.5f * dp, r * 0.28f); line.color = e.color
                for (k in 0..2) { val a = spin + k * PI.toFloat() / 3f; c.drawLine(x - cos(a) * r, y - sin(a) * r, x + cos(a) * r, y + sin(a) * r, line) }
            }
            Element.BLOOM -> {
                c.save(); c.rotate(spin * 57.3f, x, y)
                rect.set(x - r, y - r * 0.5f, x + r, y + r * 0.5f); fill.color = 0xFFF2A2B8.toInt(); c.drawOval(rect, fill)
                rect.set(x - r * 0.15f, y - r * 0.15f, x + r * 0.15f, y + r * 0.15f); fill.color = e.color; c.drawOval(rect, fill)
                c.restore()
            }
            Element.BREEZE -> {
                line.strokeWidth = max(1.5f * dp, r * 0.3f); line.color = e.color
                rect.set(x - r, y - r, x + r, y + r); c.drawArc(rect, spin * 57.3f, 230f, false, line)
            }
            Element.ZAP -> {
                line.strokeWidth = max(1.5f * dp, r * 0.3f); line.color = e.color
                c.drawLine(x - r * 0.3f, y - r, x + r * 0.2f, y - r * 0.1f, line); c.drawLine(x + r * 0.2f, y - r * 0.1f, x - r * 0.2f, y + r * 0.1f, line); c.drawLine(x - r * 0.2f, y + r * 0.1f, x + r * 0.3f, y + r, line)
            }
            Element.STAR -> star(c, x, y, r * 1.2f, e.color)
        }
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int) {
        if (r <= 0.5f) return
        path.reset()
        for (k in 0 until 8) {
            val a = k * PI.toFloat() / 4f - PI.toFloat() / 2f
            val rr = if (k % 2 == 0) r else r * 0.32f
            if (k == 0) path.moveTo(x + cos(a) * rr, y + sin(a) * rr) else path.lineTo(x + cos(a) * rr, y + sin(a) * rr)
        }
        path.close()
        fill.color = color; c.drawPath(path, fill)
    }

    private fun drop(c: Canvas, x: Float, y: Float, r: Float) {
        path.reset()
        path.moveTo(x, y - r * 1.6f)
        path.quadTo(x + r * 1.05f, y - r * 0.3f, x + r, y + r * 0.2f)
        path.arcTo(RectF(x - r, y - r * 0.8f, x + r, y + r * 1.2f), 0f, 180f)
        path.quadTo(x - r * 1.05f, y - r * 0.3f, x, y - r * 1.6f)
        path.close()
        c.drawPath(path, fill)
    }

    private fun flame(c: Canvas, x: Float, y: Float, r: Float) {
        path.reset()
        path.moveTo(x, y - r * 1.8f)
        path.cubicTo(x + r * 1.2f, y - r * 0.6f, x + r, y + r, x, y + r)
        path.cubicTo(x - r, y + r, x - r * 1.2f, y - r * 0.6f, x, y - r * 1.8f)
        path.close()
        c.drawPath(path, fill)
    }

    // ─────────────── bits ───────────────

    private fun withAlpha(c: Int, a: Float): Int = ((((c ushr 24) and 0xFF) * a.coerceIn(0f, 1f)).toInt() shl 24) or (c and 0xFFFFFF)
    private fun easeOut(u: Float) = 1f - (1f - u) * (1f - u) * (1f - u)
    private fun easeIn(u: Float) = u * u
    private fun easeInOut(u: Float) = if (u < 0.5f) 2f * u * u else 1f - 2f * (1f - u) * (1f - u)
    private fun smooth(u: Float) = u.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    /** How each team stands right now (for the screen around the stage). */
    fun team(side: Int): List<Pair<Battle.Fighter, Boolean>> = sides[side].fighters.mapIndexed { k, f -> f to sides[side].napped[k] }

    companion object {
        private const val LUNGE = 0
        private const val HOP = 1
        private const val RECOIL = 2
        private const val DODGE = 3
        private const val PUFF = 4
        private const val SLIDE_IN = 5
        private const val NAP_OUT = 6

        private const val SHOT = 0
        private const val BURST = 1
        private const val BOLT = 2
        private const val SHARDS = 3
        private const val TICKS = 4
        private const val RING = 5
        private const val WHOOSH = 6
        private const val TWINKLE = 7
        private const val PLUS = 8
        private const val UPTICKS = 9
        private const val ZZZ = 10

        /** About how long a battle takes to watch at normal speed, in seconds. */
        fun length(log: List<Battle.Ev>): Float = log.sumOf { e ->
            when (e) {
                is Battle.Ev.Act -> if (e.gift) 1.9 else 0.82
                is Battle.Ev.Nap -> 1.3
                is Battle.Ev.In -> 0.8
                is Battle.Ev.End -> 2.6
                else -> 1.0
            }
        }.toFloat()
    }
}
