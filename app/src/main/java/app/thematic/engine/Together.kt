package app.thematic.engine

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import app.thematic.character.Personality
import app.thematic.world.Tie
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Things two friends do together when they're free to roam. */
enum class Together(val label: String, val emoji: String) {
    FOOTBALL("Football", "⚽"),
    COOK("Cooking", "🍲"),
    HUG("Hugs", "🤗"),
    SCUFFLE("Play fight", "💥"),
    TAG("Tag", "🏃"),
    DANCE("Dance-off", "💃"),
    HIGHFIVE("High five", "✋"),
    NAP("Nap", "💤"),
    CHAT("Chat", "💬"),
    COFFEE("Coffee", "☕"),
}

/** Who likes doing what, and how friends get along. */
object Social {
    private val likes: Map<Personality, Map<Together, Int>> = mapOf(
        Personality.PLAYFUL to mapOf(Together.FOOTBALL to 4, Together.TAG to 4, Together.HIGHFIVE to 3, Together.DANCE to 2, Together.HUG to 1, Together.CHAT to 1, Together.SCUFFLE to 1),
        Personality.ENERGETIC to mapOf(Together.FOOTBALL to 4, Together.TAG to 4, Together.SCUFFLE to 3, Together.DANCE to 2, Together.HIGHFIVE to 2),
        Personality.SLEEPY to mapOf(Together.NAP to 5, Together.HUG to 2, Together.COFFEE to 3, Together.CHAT to 1),
        Personality.CURIOUS to mapOf(Together.COOK to 4, Together.CHAT to 4, Together.COFFEE to 2, Together.FOOTBALL to 1, Together.TAG to 1),
        Personality.SHY to mapOf(Together.CHAT to 3, Together.NAP to 2, Together.COFFEE to 3, Together.HUG to 1),
        Personality.GRUMPY to mapOf(Together.SCUFFLE to 4, Together.COFFEE to 3, Together.COOK to 2, Together.CHAT to 1),
        Personality.SWEET to mapOf(Together.HUG to 5, Together.COOK to 3, Together.COFFEE to 2, Together.HIGHFIVE to 1, Together.DANCE to 1),
    )

    /** One line about how a personality behaves with friends (care page). */
    fun blurb(p: Personality): String = when (p) {
        Personality.PLAYFUL -> "Always up for a game. Loves football, tag and a good high five."
        Personality.ENERGETIC -> "Can't sit still. Races everyone, starts play fights, never says no to football."
        Personality.SLEEPY -> "Naps anywhere, best with a friend to lean on. Gets up for coffee."
        Personality.CURIOUS -> "Asks about everything. Cooks odd soups and loves a long chat."
        Personality.SHY -> "Quiet at first. Opens up over coffee and little chats, and hugs close friends."
        Personality.GRUMPY -> "Grumbles, but secretly loves company. Up for a play fight or a strong coffee."
        Personality.SWEET -> "Gives the best hugs. Cooks for friends and shares every snack."
    }

    fun favourites(p: Personality): List<Together> =
        likes[p].orEmpty().entries.sortedByDescending { it.value }.take(3).map { it.key }

    /** How well two personalities click before they've done anything together (0..100). */
    fun spark(a: Personality, b: Personality): Int {
        val la = likes[a].orEmpty(); val lb = likes[b].orEmpty()
        var shared = 0
        for ((k, v) in la) shared += minOf(v, lb[k] ?: 0)
        return (22 + shared * 5).coerceIn(15, 60)
    }

    /** Where two characters start, from their story (best friends, family, beef...) or, for strangers, how they click. */
    fun start(tie: Tie?, a: Personality, b: Personality): Int = when (tie) {
        Tie.BEST_FRIENDS -> 85
        Tie.FAMILY -> 75
        Tie.FRIENDS -> 60
        Tie.MENTOR -> 55
        Tie.RIVALS -> 30
        Tie.BEEF -> 15
        null -> spark(a, b)
    }

    /** What these two do now: things both enjoy, a bit more cuddly the closer they are. Beef is beef. */
    fun pick(a: Personality, b: Personality, bond: Int, rnd: Random = Random, tie: Tie? = null): Together {
        when (tie) {
            // they don't hug. They square up, bicker, or try to out-dance each other
            Tie.BEEF -> return weighted(rnd, Together.SCUFFLE to 6, Together.CHAT to 3, Together.DANCE to 1)
            // everything's a contest
            Tie.RIVALS -> if (rnd.nextFloat() < 0.7f) return weighted(rnd, Together.FOOTBALL to 4, Together.DANCE to 3, Together.TAG to 2, Together.SCUFFLE to 2, Together.CHAT to 1)
            Tie.BEST_FRIENDS, Tie.FAMILY -> if (rnd.nextFloat() < 0.3f) return weighted(rnd, Together.HUG to 3, Together.COOK to 2, Together.NAP to 1, Together.COFFEE to 1)
            else -> {}
        }
        val la = likes[a].orEmpty(); val lb = likes[b].orEmpty()
        val w = Together.entries.associateWith { k ->
            var v = (la[k] ?: 0) + (lb[k] ?: 0)
            if (k == Together.HUG) v += if (bond >= 60) 3 else if (bond < 30) -2 else 0
            // shy ones don't hug people they barely know
            if (k == Together.HUG && (a == Personality.SHY || b == Personality.SHY) && bond < 50) -1 else v.coerceAtLeast(0) + 1
        }.filterValues { it > 0 }
        val total = w.values.sum()
        var r = rnd.nextInt(total)
        for ((k, v) in w) { if (r < v) return k; r -= v }
        return Together.CHAT
    }

    private fun weighted(rnd: Random, vararg w: Pair<Together, Int>): Together {
        var r = rnd.nextInt(w.sumOf { it.second })
        for ((k, v) in w) { if (r < v) return k; r -= v }
        return w.first().first
    }

    /** How the two of them are, from their bond and their play fights. */
    fun relation(bond: Int, fights: Int, times: Int): String = when {
        times == 0 -> "Just met"
        fights >= 3 && bond < 70 -> "Playful rivals"
        bond >= 85 -> "Best friends"
        bond >= 60 -> "Good friends"
        bond >= 35 -> "Friends"
        else -> "Getting to know each other"
    }

    val chatTopics = listOf("⚽", "🍕", "☕", "🎵", "🌙", "💖", "😂", "✨", "📱", "🐟", "🍩", "❓")
}

/** One meet-up in progress: who, what, where, and the little bits of state the activity needs. */
class Meet(val a: Pet, val b: Pet, val kind: Together, var cx: Float, val gap: Float) {
    var phase = 0            // 0 walking over, 1 doing it, 2 the aftermath
    var t = 0f               // time in the phase
    var dur = 0f
    var step = 0
    var stepT = 0f
    var forced = false
    // football
    var bx = 0f; var by = 0f; var bvx = 0f; var bvy = 0f; var spin = 0f
    var ball = 0             // 0 at someone's feet, 1 flying, 2 rolling away (a goal)
    var holder = 0           // 0 = a, 1 = b
    var kicks = 0; var scoreA = 0; var scoreB = 0
    var goalShot = false
    // tag
    var it = 1               // who's "it" (chasing): 0 = a, 1 = b
    var runDir = -1f
    // their story: friends, family, rivals, beef (null for two who just met)
    var tie: Tie? = null
    val bad get() = tie?.good == false
    // shared outcome
    var good = true
    var story: String? = null
    fun other(p: Pet) = if (p === a) b else a
}

/** Draws the things a meet-up needs: a ball, a soup pot, a coffee pot, the play-fight cloud. */
class TogetherPainter {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val path = Path()
    private val r = RectF()
    private val ink = 0xFF3A2A33.toInt()

    fun ball(c: Canvas, x: Float, y: Float, rad: Float, spin: Float, floorY: Float) {
        // shadow shrinks as the ball rises
        val h = ((floorY - y) / (rad * 8f)).coerceIn(0f, 1f)
        fill.color = 0x22000000; r.set(x - rad * (1f - h * 0.5f), floorY - rad * 0.22f, x + rad * (1f - h * 0.5f), floorY + rad * 0.22f); c.drawOval(r, fill)
        fill.color = 0xFFFFFFFF.toInt(); c.drawCircle(x, y, rad, fill)
        fill.color = ink
        // a pentagon in the middle and patches round the edge, turning with the spin
        path.reset()
        for (i in 0 until 5) {
            val a = spin + i * 2f * PI.toFloat() / 5f
            val px = x + cos(a) * rad * 0.34f; val py = y + sin(a) * rad * 0.34f
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close(); c.drawPath(path, fill)
        for (i in 0 until 5) {
            val a = spin + PI.toFloat() / 5f + i * 2f * PI.toFloat() / 5f
            c.drawCircle(x + cos(a) * rad * 0.86f, y + sin(a) * rad * 0.86f, rad * 0.2f, fill)
        }
        line.color = ink; line.strokeWidth = rad * 0.16f; c.drawCircle(x, y, rad, line)
    }

    fun pot(c: Canvas, x: Float, floorY: Float, s: Float, t: Float, spoon: Boolean, soup: Int) {
        val w = s * 0.62f; val h = s * 0.4f
        fill.color = 0x22000000; r.set(x - w * 0.6f, floorY - h * 0.06f, x + w * 0.6f, floorY + h * 0.1f); c.drawOval(r, fill)
        // handles
        line.color = ink; line.strokeWidth = s * 0.05f
        c.drawLine(x - w * 0.5f, floorY - h * 0.78f, x - w * 0.64f, floorY - h * 0.8f, line)
        c.drawLine(x + w * 0.5f, floorY - h * 0.78f, x + w * 0.64f, floorY - h * 0.8f, line)
        // body
        fill.color = 0xFF5B6B8C.toInt()
        r.set(x - w * 0.5f, floorY - h, x + w * 0.5f, floorY); c.drawRoundRect(r, w * 0.16f, w * 0.16f, fill)
        fill.color = 0xFF7D8FB3.toInt(); r.set(x - w * 0.42f, floorY - h * 0.82f, x - w * 0.3f, floorY - h * 0.2f); c.drawRoundRect(r, w * 0.05f, w * 0.05f, fill)
        line.strokeWidth = s * 0.035f; r.set(x - w * 0.5f, floorY - h, x + w * 0.5f, floorY); c.drawRoundRect(r, w * 0.16f, w * 0.16f, line)
        // soup surface
        fill.color = soup; r.set(x - w * 0.48f, floorY - h * 1.08f, x + w * 0.48f, floorY - h * 0.9f); c.drawOval(r, fill)
        line.strokeWidth = s * 0.03f; c.drawOval(r, line)
        if (spoon) {
            val a = t * 5f
            val sx = x + cos(a) * w * 0.22f; val sy = floorY - h * 1.0f + sin(a) * h * 0.05f
            line.color = 0xFFB07A4A.toInt(); line.strokeWidth = s * 0.045f
            c.drawLine(sx, sy, sx + w * 0.18f, sy - h * 0.95f, line)
        }
    }

    fun jebena(c: Canvas, x: Float, floorY: Float, s: Float, pour: Float, cupX: Float) {
        // a round clay coffee pot with a long neck, and two little cups
        val rad = s * 0.17f
        val cy = floorY - rad
        fill.color = 0x22000000; r.set(x - rad * 1.1f, floorY - rad * 0.18f, x + rad * 1.1f, floorY + rad * 0.18f); c.drawOval(r, fill)
        c.save()
        c.rotate(pour * 38f, x, floorY)
        fill.color = 0xFF3B2A26.toInt(); c.drawCircle(x, cy, rad, fill)
        r.set(x - rad * 0.28f, cy - rad * 2.1f, x + rad * 0.28f, cy - rad * 0.6f); c.drawRoundRect(r, rad * 0.2f, rad * 0.2f, fill)
        line.color = 0xFF3B2A26.toInt(); line.strokeWidth = rad * 0.22f
        c.drawLine(x + rad * 0.7f, cy - rad * 0.3f, x + rad * 1.35f, cy - rad * 1.0f, line) // spout
        line.strokeWidth = rad * 0.16f
        path.reset(); path.moveTo(x - rad * 0.3f, cy - rad * 1.7f); path.quadTo(x - rad * 1.3f, cy - rad * 1.2f, x - rad * 0.8f, cy - rad * 0.4f); c.drawPath(path, line)
        // a woven grass stopper and a gold band
        fill.color = 0xFFE5B85C.toInt(); c.drawCircle(x, cy - rad * 2.15f, rad * 0.3f, fill)
        r.set(x - rad * 0.95f, cy - rad * 0.12f, x + rad * 0.95f, cy + rad * 0.12f); c.drawRect(r, fill)
        c.restore()
        if (pour > 0.6f) {
            line.color = 0xFF6B3E26.toInt(); line.strokeWidth = rad * 0.14f
            c.drawLine(cupX, floorY - s * 0.36f, cupX, floorY - rad * 0.55f, line)
        }
        // a little cup (sini) with a green band
        val ux = cupX
        fill.color = 0xFFFFFFFF.toInt(); r.set(ux - rad * 0.42f, floorY - rad * 0.55f, ux + rad * 0.42f, floorY); c.drawRoundRect(r, rad * 0.15f, rad * 0.15f, fill)
        fill.color = 0xFF2FA36B.toInt(); r.set(ux - rad * 0.42f, floorY - rad * 0.34f, ux + rad * 0.42f, floorY - rad * 0.24f); c.drawRect(r, fill)
        line.color = ink; line.strokeWidth = rad * 0.08f; r.set(ux - rad * 0.42f, floorY - rad * 0.55f, ux + rad * 0.42f, floorY); c.drawRoundRect(r, rad * 0.15f, rad * 0.15f, line)
    }

    /** The cartoon play-fight cloud: puffs that boil, with paws, stars and the odd "!" poking out. */
    fun cloud(c: Canvas, x: Float, y: Float, s: Float, t: Float, colA: Int, colB: Int) {
        val rad = s * 0.62f
        // limbs first, poking out from behind the puffs
        line.strokeWidth = s * 0.085f
        for (i in 0 until 6) {
            val a = i * 1.05f + sin(t * (7f + i)) * 0.6f
            val len = rad * (1.1f + 0.25f * sin(t * 11f + i * 2f))
            val ex = x + cos(a) * len; val ey = y + sin(a) * len * 0.75f
            line.color = if (i % 2 == 0) colA else colB
            c.drawLine(x + cos(a) * rad * 0.5f, y + sin(a) * rad * 0.4f, ex, ey, line)
            fill.color = line.color; c.drawCircle(ex, ey, s * 0.07f, fill)
        }
        fill.color = 0xFFF4EFE8.toInt()
        line.color = 0xFFB9AFA3.toInt(); line.strokeWidth = s * 0.03f
        for (i in 0 until 7) {
            val a = i * 2f * PI.toFloat() / 7f + t * 0.8f
            val pr = rad * (0.42f + 0.08f * sin(t * 13f + i * 1.7f))
            val px = x + cos(a) * rad * 0.5f; val py = y + sin(a) * rad * 0.34f
            c.drawCircle(px, py, pr, line)
        }
        for (i in 0 until 7) {
            val a = i * 2f * PI.toFloat() / 7f + t * 0.8f
            val pr = rad * (0.42f + 0.08f * sin(t * 13f + i * 1.7f))
            c.drawCircle(x + cos(a) * rad * 0.5f, y + sin(a) * rad * 0.34f, pr, fill)
        }
        c.drawCircle(x, y, rad * 0.55f, fill)
    }
}
