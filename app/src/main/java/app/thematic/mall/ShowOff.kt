package app.thematic.mall

import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Perch
import kotlin.random.Random

/**
 * Now and then (every two to four minutes) someone shows off a move they learned in the Mall: a floof sitting still
 * where it lives, never one on its way somewhere, hanging on, meeting a friend or asleep, and only while you're about.
 */
class ShowOff(private val engine: Engine) {
    private var wait = 70f + Random.nextFloat() * 60f

    /** [about]: someone is using the phone or the Mac. The move that started, if one did. */
    fun step(dt: Float, about: Boolean): MoveDef? {
        wait -= dt
        if (wait > 0f) return null
        wait = 100f + Random.nextFloat() * 140f
        if (!about) return null
        val moves = Closet.learned.mapNotNull { Catalog.move(it) }.filter { Closet.open(it) }
        if (moves.isEmpty()) return null
        val who = engine.pets.filter {
            it.mode == Mode.PERCH && it.act == Act.IDLE && it.stayFor <= 0f && it.vis >= 0.99f && !it.travel &&
                it.stance == Perch.SIT && it.meet == null
        }
        // nobody free just now (on the move, hanging on, with a friend): try again in a few seconds
        val p = who.randomOrNull() ?: run { wait = 6f + Random.nextFloat() * 8f; return null }
        val m = moves.random()
        return if (engine.doMove(p, m)) m else null
    }
}
