package app.thematic.mall

import app.thematic.character.Eyes
import app.thematic.character.Mouth
import app.thematic.character.Pose
import app.thematic.engine.Engine
import app.thematic.engine.FxKind
import app.thematic.engine.Perch
import app.thematic.engine.Pet
import kotlin.math.PI
import kotlin.math.sin

/**
 * The Mall's dances and tricks, each a handful of key poses (arms, lean, lift, squash) the floof eases between,
 * on a loop or once through: the Mixamo idea, for floofs. Adding a move is adding a few lines here.
 * Everything happens where the floof is: nothing flies across the screen or gets in the way.
 */
class Choreo(private val engine: Engine) {

    /** One key pose at [t] (0..1 of the loop). Arms: 0 down, 90 out, 180 up. Lean in degrees, lift and len in body units. */
    private class K(
        val t: Float, val l: Float, val r: Float, val tilt: Float = 0f, val lift: Float = 0f, val sq: Float = 0f,
        val lenL: Float = 0f, val lenR: Float = 0f, val eyes: Eyes? = null, val mouth: Mouth? = null,
    )

    private class Dance(
        val loop: Float,
        val keys: List<K>,
        val eyes: Eyes = Eyes.HAPPY,
        val mouth: Mouth = Mouth.CAT,
        val once: Boolean = false,
        val hard: Boolean = false,      // snap from pose to pose (the robot)
        val step: Float = 0f,           // stepping on the spot, 0..1
        val flip: Boolean = false,      // turns round and round
        val shiver: Float = 0f,
        val fx: FxKind? = null,         // a little something every so often
        val fxAt: Float = -1f,          // ...or once, at this point of a once-through move
    )

    private val dances: Map<String, Dance> = mapOf(
        "wiggle" to Dance(0.8f, listOf(K(0f, 60f, 60f, tilt = -10f, sq = 0.05f), K(0.5f, 60f, 60f, tilt = 10f, sq = -0.03f), K(1f, 60f, 60f, tilt = -10f, sq = 0.05f)), fx = FxKind.NOTE),
        "sway" to Dance(2.2f, listOf(K(0f, 30f, 30f, tilt = -8f), K(0.5f, 42f, 42f, tilt = 8f), K(1f, 30f, 30f, tilt = -8f)), eyes = Eyes.CLOSED, mouth = Mouth.SMILE, fx = FxKind.NOTE),
        "robot" to Dance(1.6f, listOf(K(0f, 90f, 20f), K(0.25f, 90f, 90f, tilt = 4f), K(0.5f, 20f, 90f), K(0.75f, 90f, 90f, tilt = -4f), K(1f, 90f, 20f)), eyes = Eyes.OPEN, mouth = Mouth.FLAT, hard = true),
        "disco" to Dance(1.2f, listOf(K(0f, 10f, 150f, tilt = -7f), K(0.5f, 150f, 10f, tilt = 7f), K(1f, 10f, 150f, tilt = -7f)), eyes = Eyes.SPARKLE, mouth = Mouth.BIG, fx = FxKind.NOTE),
        "hula" to Dance(1f, listOf(K(0f, 115f, 65f, tilt = -6f), K(0.5f, 65f, 115f, tilt = 6f), K(1f, 115f, 65f, tilt = -6f)), mouth = Mouth.SMILE, step = 0.4f, fx = FxKind.FLOWER),
        "roof" to Dance(0.6f, listOf(K(0f, 150f, 150f), K(0.5f, 176f, 176f, lift = 0.03f, sq = -0.04f), K(1f, 150f, 150f)), mouth = Mouth.BIG),
        "jazz" to Dance(0.5f, listOf(K(0f, 96f, 96f, sq = 0.02f), K(0.5f, 84f, 84f, sq = -0.02f), K(1f, 96f, 96f, sq = 0.02f)), eyes = Eyes.SPARKLE, mouth = Mouth.BIG, shiver = 0.35f, fx = FxKind.SPARK),
        "bob" to Dance(0.5f, listOf(K(0f, 25f, 25f, sq = 0.07f), K(0.5f, 25f, 25f, sq = -0.02f), K(1f, 25f, 25f, sq = 0.07f)), eyes = Eyes.CLOSED, fx = FxKind.NOTE),
        "twirl" to Dance(0.8f, listOf(K(0f, 160f, 160f, lift = 0.02f), K(0.5f, 170f, 170f, lift = 0.05f), K(1f, 160f, 160f, lift = 0.02f)), eyes = Eyes.SPARKLE, mouth = Mouth.BIG, flip = true, fx = FxKind.SPARK),
        "armwave" to Dance(1f, listOf(K(0f, 125f, 55f), K(0.25f, 90f, 90f), K(0.5f, 55f, 125f), K(0.75f, 90f, 90f), K(1f, 125f, 55f)), mouth = Mouth.SMILE),
        "tap" to Dance(0.6f, listOf(K(0f, 30f, 30f, lift = 0.0f), K(0.5f, 40f, 40f, lift = 0.025f), K(1f, 30f, 30f)), mouth = Mouth.BIG, step = 1f, fx = FxKind.NOTE),
        // tricks: mostly once through
        "bow" to Dance(2.4f, listOf(K(0f, 20f, 20f), K(0.3f, 70f, 70f, tilt = 28f, sq = 0.04f, eyes = Eyes.CLOSED), K(0.7f, 70f, 70f, tilt = 28f, sq = 0.04f, eyes = Eyes.CLOSED), K(1f, 20f, 20f)), mouth = Mouth.SMILE, once = true, fx = FxKind.FLOWER, fxAt = 0.45f),
        "backflip" to Dance(1.3f, listOf(K(0f, 20f, 20f, sq = 0.12f), K(0.15f, 160f, 160f, lift = 0.22f, sq = -0.1f), K(0.75f, 160f, 160f, lift = 0.36f, tilt = -360f), K(0.9f, 60f, 60f, lift = 0.05f, tilt = -360f, sq = 0.1f), K(1f, 20f, 20f, tilt = -360f)), eyes = Eyes.SPARKLE, mouth = Mouth.BIG, once = true, fx = FxKind.STAR, fxAt = 0.92f),
        "jacks" to Dance(0.7f, listOf(K(0f, 15f, 15f, sq = 0.05f), K(0.5f, 168f, 168f, lift = 0.1f, sq = -0.06f), K(1f, 15f, 15f, sq = 0.05f)), mouth = Mouth.OPEN),
        "salute" to Dance(2f, listOf(K(0f, 20f, 20f), K(0.18f, 20f, 152f, lenR = -0.04f, eyes = Eyes.OPEN), K(0.8f, 20f, 152f, lenR = -0.04f, eyes = Eyes.OPEN), K(1f, 20f, 20f)), mouth = Mouth.SMILE, once = true),
        "peekaboo" to Dance(1.3f, listOf(K(0f, 150f, 150f, lenL = -0.05f, lenR = -0.05f, eyes = Eyes.CLOSED, mouth = Mouth.CAT), K(0.45f, 150f, 150f, lenL = -0.05f, lenR = -0.05f, eyes = Eyes.CLOSED, mouth = Mouth.CAT), K(0.6f, 55f, 55f, sq = -0.05f, eyes = Eyes.SPARKLE, mouth = Mouth.BIG), K(0.9f, 55f, 55f, eyes = Eyes.SPARKLE, mouth = Mouth.BIG), K(1f, 150f, 150f, eyes = Eyes.CLOSED)), eyes = Eyes.SPARKLE),
        "yoga" to Dance(3.6f, listOf(K(0f, 20f, 20f), K(0.25f, 176f, 176f, sq = -0.08f), K(0.5f, 176f, 176f, sq = -0.08f, tilt = 2f), K(0.75f, 176f, 176f, sq = -0.08f, tilt = -2f), K(1f, 20f, 20f)), eyes = Eyes.CLOSED, mouth = Mouth.SMILE, once = true),
        "boxing" to Dance(0.8f, listOf(K(0f, 75f, 75f), K(0.25f, 92f, 70f, lenL = 0.12f, tilt = -4f), K(0.5f, 75f, 75f), K(0.75f, 70f, 92f, lenR = 0.12f, tilt = 4f), K(1f, 75f, 75f)), eyes = Eyes.ANGRY, mouth = Mouth.FLAT, step = 0.5f),
        "kiss" to Dance(2.2f, listOf(K(0f, 20f, 20f), K(0.3f, 20f, 118f, lenR = -0.06f, eyes = Eyes.CLOSED, mouth = Mouth.CAT), K(0.5f, 20f, 100f, lenR = 0.12f, eyes = Eyes.WINK, mouth = Mouth.SMILE), K(1f, 20f, 20f)), once = true, fx = FxKind.HEART, fxAt = 0.5f),
        "sneeze" to Dance(1.8f, listOf(K(0f, 20f, 20f), K(0.5f, 35f, 35f, sq = -0.1f, tilt = -6f, eyes = Eyes.CLOSED, mouth = Mouth.OPEN), K(0.6f, 45f, 45f, sq = 0.18f, tilt = 10f, eyes = Eyes.CLOSED, mouth = Mouth.BIG), K(0.8f, 25f, 25f, eyes = Eyes.DIZZY, mouth = Mouth.WAVY), K(1f, 20f, 20f)), once = true, fx = FxKind.PUFF, fxAt = 0.6f),
        "meditate" to Dance(4.4f, listOf(K(0f, 20f, 20f), K(0.2f, 60f, 60f, lift = 0.12f), K(0.8f, 60f, 60f, lift = 0.12f), K(1f, 20f, 20f)), eyes = Eyes.CLOSED, mouth = Mouth.SMILE, once = true, fx = FxKind.SPARK),
    )

    private val fired = java.util.WeakHashMap<Pet, Float>()

    /** Engine hook for [app.thematic.engine.Act.MOVE]: the pet's move at [at] seconds in. */
    fun pose(p: Pet, po: Pose, at: Float) {
        val d = dances[p.moveId] ?: return
        val u = if (d.once) (at / d.loop).coerceIn(0f, 1f) else (at / d.loop) % 1f
        // the two keys either side, eased between (or snapped, for the robot)
        var a = d.keys.first(); var b = d.keys.last()
        for (i in 0 until d.keys.size - 1) if (u >= d.keys[i].t && u <= d.keys[i + 1].t) { a = d.keys[i]; b = d.keys[i + 1]; break }
        val span = (b.t - a.t).coerceAtLeast(0.0001f)
        var k = ((u - a.t) / span).coerceIn(0f, 1f)
        k = if (d.hard) (if (k < 0.85f) 0f else 1f) else k * k * (3f - 2f * k)
        fun mix(x: Float, y: Float) = x + (y - x) * k
        val holding = p.stance == Perch.HANG || p.stance == Perch.CLING
        if (!holding) {
            po.armL = mix(a.l, b.l); po.armR = mix(a.r, b.r)
            po.armLenL = mix(a.lenL, b.lenL); po.armLenR = mix(a.lenR, b.lenR)
            po.lift += mix(a.lift, b.lift)
        }
        po.tilt += mix(a.tilt, b.tilt)
        if (kotlin.math.abs(mix(a.tilt, b.tilt)) > 40f) po.pivotY = 0.5f
        po.squash += mix(a.sq, b.sq)
        po.eyes = (if (k < 0.5f) a.eyes else b.eyes) ?: d.eyes
        po.mouth = (if (k < 0.5f) a.mouth else b.mouth) ?: d.mouth
        po.blush = 1f
        if (d.step > 0f && !holding) { po.walkAmt = d.step; po.walk = at * 14f }
        if (d.flip) po.facing = if (((at / d.loop) * 2f).toInt() % 2 == 0) 1f else -1f
        if (d.shiver > 0f) po.shiver = d.shiver
        // a little flourish
        val fx = d.fx ?: return
        if (d.fxAt >= 0f) {
            if (u >= d.fxAt && (fired[p] ?: -1f) < d.fxAt) {
                fired[p] = d.fxAt
                engine.fx.burst(fx, p.headX(), p.headY(), p.size * 0.16f, 6, p.size * 2.2f)
            }
            if (u < d.fxAt) fired[p] = -1f
        } else {
            val beat = ((at / d.loop) * 2f).toInt()
            if (beat != (fired[p] ?: -1f).toInt()) {
                fired[p] = beat.toFloat()
                if (beat % 2 == 0) engine.fx.spawn(fx, p.headX() + (sin(at * 7f) * 0.4f) * p.size, p.headY(), p.size * 0.2f) {
                    vy = -p.size * 0.9f; max = 1.3f
                }
            }
        }
    }

    fun has(id: String) = dances.containsKey(id)

    companion object {
        /** How long a move lasts on the desktop: a few loops of a dance, once through a trick. */
        fun durationOf(m: MoveDef): Float = when (val s = m.steps) {
            is Steps.Dance -> s.dur
            is Steps.Does -> s.dur
            is Steps.Trick -> 3.6f
        }
        @Suppress("unused") private val TAU = (2.0 * PI).toFloat()
    }
}

/** Plays a Mall move on a floof (in the fitting room or out on the desktop). False if it can't right now. */
fun Engine.doMove(p: Pet, m: MoveDef): Boolean = when (val s = m.steps) {
    is Steps.Does -> { perform(p, s.act, s.dur); true }
    is Steps.Dance -> { performMove(p, s.id, s.dur); true }
    is Steps.Trick -> performGift(p, s.gift)
}
