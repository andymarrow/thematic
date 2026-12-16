package app.thematic.desktop

import app.thematic.character.Personality
import app.thematic.character.Species
import app.thematic.core.Care
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.FxKind
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.character.Prop
import app.thematic.engine.Surf
import app.thematic.engine.World
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * What the floofs do on a Mac that they can't on a phone (docs/mac/brief-v4.md): you can rest the pointer on
 * them, they see it zip past, they know when you're typing, when you've been at it too long and when you've gone.
 *
 * - **Petting**: move the pointer gently over one and it leans in, eyes closed, hearts. A quick wiggle tickles.
 * - **The pointer is prey**: zip it past a playful one and it gives chase along its ledge; stop and it pounces.
 * - **Typing buddy**: type for a while and one comes to sit on the window you're typing in and types along.
 * - **Breaks**: after fifty busy minutes one holds up a little sign.
 * - **Away and back**: leave the Mac alone and they gather and nap; come back and they stretch and say hi.
 *
 * [idle] and [keys] are seconds since any input and since the last key press (swapped in tests).
 */
class Play(
    private val engine: Engine,
    private val world: World,
    private val idle: () -> Double = MacScreen::sinceInput,
    private val keys: () -> Double = MacScreen::sinceKey,
) {
    private val dp get() = world.dp

    // the pointer, in the display's pixels
    private var px = -1f
    private var py = -1f
    private var speed = 0f

    // what the Mac said lately (asked twice a second)
    private var askT = 0f
    private var sinceInput = 0.0
    private var sinceKey = 1e9

    fun step(dt: Float, desk: Desk?, x: Float, y: Float) {
        if (dt <= 0f) return
        if (x >= 0f && px >= 0f) speed += (hypot(x - px, y - py) / dt - speed) * 0.35f else speed = 0f
        px = x; py = y
        askT -= dt
        if (askT <= 0f) { askT = 0.5f; sinceInput = idle(); sinceKey = keys() }
        cool(dt)
        awayAndBack(dt)
        if (away) return
        petting(dt)
        chase(dt)
        typing(dt, desk)
        breaks(dt)
        pounced(dt)
    }

    private val cooldowns = HashMap<String, Float>()
    private fun cool(dt: Float) { for (k in cooldowns.keys.toList()) cooldowns[k] = cooldowns.getValue(k) - dt }
    private fun ready(key: String) = (cooldowns[key] ?: 0f) <= 0f
    private fun wait(key: String, s: Float) { cooldowns[key] = s }

    // ---- petting: the pointer resting and moving gently on someone ----

    private val rub = HashMap<String, Float>()

    private fun petting(dt: Float) {
        // a stroke that slips off the edge for a moment still counts: it fades, it doesn't reset
        for (k in rub.keys.toList()) rub[k] = rub.getValue(k) * (1f - (dt * 0.6f).coerceAtMost(1f))
        if (px < 0f) return
        val p = engine.petAt(px, py) ?: return
        if (p.mode == Mode.DRAG || p.mode == Mode.HIDDEN) return
        if (speed > 2200f * dp && ready("tickle:${p.id}")) {
            engine.perform(p, Act.GIGGLE, 1.4f)
            engine.sparkle(p, FxKind.SPARK, 4)
            wait("tickle:${p.id}", 4f)
            return
        }
        if (speed in 15f * dp..900f * dp) {
            rub[p.id] = (rub[p.id] ?: 0f) + speed * dt
            // being stroked, they stay put rather than wander off from under the pointer
            p.stayFor = maxOf(p.stayFor, 2f)
        }
        if ((rub[p.id] ?: 0f) > 90f * dp && ready("pet:${p.id}")) {
            rub[p.id] = 0f
            engine.perform(p, Act.LOVE, 1.8f)
            engine.sparkle(p, FxKind.HEART, 4)
            engine.onCue?.invoke(p, app.thematic.engine.Cue.LOVE, 0.8f)
            runCatching { Care.pat(p.id); Store.bump { it.copy(pets = it.pets + 1) } }
            wait("pet:${p.id}", 2.5f)
        }
    }

    // ---- the pointer is prey ----

    private var chaser: Pet? = null
    private var chaseT = 0f
    private var stillT = 0f
    private var leap: Pet? = null
    private var leapT = 0f

    private fun likesToChase(p: Pet) =
        p.member.personality == Personality.PLAYFUL || p.member.personality == Personality.ENERGETIC ||
            p.member.personality == Personality.CURIOUS || p.member.look.species == Species.CAT

    private fun chase(dt: Float) {
        val c = chaser
        if (c != null) {
            chaseT += dt
            val above = c.y - py
            if (px < 0f || chaseT > 6f || (c.mode != Mode.WALK && c.mode != Mode.PERCH) || above < -30f * dp || above > 240f * dp) {
                chaser = null; return
            }
            stillT = if (speed < 40f * dp) stillT + dt else 0f
            if (c.mode == Mode.WALK) engine.steerTo(c, px)
            else if (abs(px - c.x) > 50f * dp && speed > 60f * dp) engine.strollTo(c, px, run = true)
            // it stopped: pounce
            if (stillT > 0.35f && abs(px - c.x) < 170f * dp && above in 0f..160f * dp) {
                engine.pounce(c, px)
                leap = c; leapT = 0.6f
                chaser = null
            }
            return
        }
        if (!ready("chase") || px < 0f || speed < 700f * dp) return
        val cand = engine.pets.asSequence()
            .filter { engine.idleSitter(it) && likesToChase(it) && ready("chase:${it.id}") }
            .filter { abs(it.x - px) < 340f * dp && (it.y - py) in 0f..200f * dp }
            .minByOrNull { abs(it.x - px) } ?: return
        if (engine.strollTo(cand, px, run = true)) {
            chaser = cand; chaseT = 0f; stillT = 0f; cand.stayFor = 6f
            wait("chase", 10f); wait("chase:${cand.id}", 25f)
        }
    }

    /** After a pounce lands: a proud little play. */
    private fun pounced(dt: Float) {
        val p = leap ?: return
        leapT -= dt
        if (leapT > 0f) return
        leap = null
        if (p.mode == Mode.PERCH) { engine.perform(p, Act.PLAY, 1.6f); engine.sparkle(p, FxKind.STAR, 4) }
    }

    // ---- typing buddy ----

    private var typingT = 0f
    private var quietT = 0f
    private var buddy: Pet? = null
    private var buddyT = 0f
    private var buddyShelf: String? = null
    private var buddyAway = 0f

    private fun typing(dt: Float, desk: Desk?) {
        if (sinceKey < 1.5) { typingT += dt; quietT = 0f } else { quietT += dt; if (quietT > 6f) typingT = 0f }
        val b = buddy
        if (b != null) {
            if (quietT > 8f || b.mode == Mode.DRAG) { if (b.mode == Mode.PERCH) engine.perform(b, Act.STRETCH, 2f); b.stayFor = 0f; buddy = null; return }
            buddyT -= dt
            // keeps its seat on your window while you type
            b.stayFor = 10f
            // carried off or knocked down: let them go, someone else can come
            buddyAway = if (b.mode == Mode.PERCH && (b.surface != Surf.SHELF || b.surfId != buddyShelf)) buddyAway + dt else 0f
            if (buddyAway > 3f) { b.stayFor = 0f; buddy = null; wait("buddy", 5f); return }
            if (buddyT <= 0f && b.mode == Mode.PERCH && b.act != Act.TYPE) { engine.perform(b, Act.TYPE, 6f); buddyT = 5.5f }
            return
        }
        if (typingT < 25f || !ready("buddy")) return
        // nobody free right now (or no window to sit on): look again in a few seconds
        wait("buddy", 3f)
        // the window you're typing in: the front one, if it's a ledge they can sit on
        val front = desk?.windows?.firstOrNull() ?: return
        val shelf = world.shelf("win:${front.id}") ?: return
        val on = engine.pets.firstOrNull { it.surface == Surf.SHELF && it.surfId == shelf.id && engine.idleSitter(it) }
        val near = engine.pets.filter { engine.idleSitter(it) }
            .minByOrNull { abs(it.x - shelf.rect.centerX()) + abs(it.y - shelf.rect.top) }
        val pick = on ?: near ?: return
        if (pick !== on && (abs(pick.x - shelf.rect.centerX()) > 700f * dp || abs(pick.y - shelf.rect.top) > 600f * dp)) {
            // too far for one leap: walk over first, leap when close
            engine.strollTo(pick, shelf.rect.centerX())
            return
        }
        // a leap up (or down) onto the window you're using, which is their place while you type (someone already
        // up there settles in with a little hop on the spot)
        val tx = if (pick === on) pick.x else shelf.rect.left + shelf.rect.width() * (0.25f + Random.nextFloat() * 0.5f)
        if (!engine.leapOnto(pick, shelf.id, tx)) return
        buddy = pick; buddyT = 1.2f; buddyShelf = shelf.id; buddyAway = 0f
        wait("buddy", 90f)
    }

    // ---- a break ----

    private var busyT = 0f

    private fun breaks(dt: Float) {
        if (sinceInput < 90.0) busyT += dt
        if (busyT < 50f * 60f) return
        val p = buddy?.takeIf { it.mode == Mode.PERCH } ?: engine.pets.firstOrNull { engine.idleSitter(it) } ?: return
        busyT = 0f
        engine.perform(p, Act.STRETCH, 7f)
        p.setAct(Act.STRETCH, 7f, Prop.SIGN, text = "stretch?")
        engine.sparkle(p, FxKind.STAR, 3)
    }

    // ---- away and back ----

    private var away = false
    private var napIn = -1f

    private fun awayAndBack(dt: Float) {
        if (!away && sinceInput > 240.0) {
            away = true; busyT = 0f; chaser = null; buddy = null
            engine.getTogether()
            napIn = 6f
        }
        if (away) {
            if (napIn > 0f) {
                napIn -= dt
                if (napIn <= 0f) for (p in engine.pets) if (p.mode == Mode.PERCH && p.stance != app.thematic.engine.Perch.HANG) engine.perform(p, Act.SLEEP, 1800f)
            }
            if (sinceInput < 2.0) {
                away = false
                var first = true
                for (p in engine.pets) {
                    if (p.mode != Mode.PERCH) continue
                    if (first) { engine.perform(p, Act.WAVE, 2.6f); p.setAct(Act.WAVE, 2.6f, Prop.SIGN, text = "hi again!"); MacSound.byItself("love", 0.7f); first = false }
                    else engine.perform(p, Act.STRETCH, 1.6f)
                }
            }
        }
    }

    /** For the debug report: what they're up to with you. */
    fun state(): String = "away=$away typing=${typingT.toInt()}s busy=${(busyT / 60f).toInt()}min chaser=${chaser?.member?.name} buddy=${buddy?.member?.name} " +
        "speed=${(speed / dp).toInt()}dp/s over=${if (px >= 0f) engine.petAt(px, py)?.member?.name else null} rub=${rub.entries.joinToString { "${it.key}:${(it.value / dp).toInt()}" }}"
}
