package app.thematic.engine

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** What a character is standing on, holding or travelling along. */
/** SHELF: the top edge of a window on a computer screen. */
enum class Surf { FLOOR, ICON, KEYS, WALL, CEIL, STRIP, AIR, SHELF }

/** Something you can stand on: the floor, the top of an app icon, the keyboard, a window's top. Screen px. */
class Ledge(val surf: Surf, val id: String?, val y: Float, val l: Float, val r: Float) {
    fun clampX(x: Float) = x.coerceIn(l, max(l, r))
    fun same(surf: Surf, id: String?) = this.surf == surf && this.id == id
}

/** Where a character is headed: a ledge spot, a hold under the status bar (CEIL) or a seat in it (STRIP). */
data class Goal(val surf: Surf, val x: Float, val y: Float, val id: String? = null)

/** The next thing to do on the way somewhere. */
sealed class Step {
    /** Walk along the ledge you're on to x. */
    data class Walk(val x: Float) : Step()
    /** Hop onto another ledge, landing at x. */
    data class Hop(val to: Ledge, val x: Float) : Step()
    /** Jump up and grab the underside of the status bar at x. */
    data class Leap(val x: Float) : Step()
    /** Climb the screen edge (-1 left, 1 right) up to the status bar. */
    data class Climb(val side: Int) : Step()
    /** No way there on foot: float (or fly) there. */
    data object Fly : Step()
    /** Already there. */
    data object Arrived : Step()
}

/**
 * Plans routes across the home screen like a small platformer: walk along the floor and icon tops,
 * hop between them (up to a sensible height), leap for the status bar when it's close, or climb a
 * screen edge to reach it. A tiny Dijkstra over a few dozen ledges: cheap enough to re-plan at every step.
 */
object Nav {

    class Limits(
        val dp: Float,
        val width: Float,
        val ceilY: Float,
        /** How high the paws reach above the feet when standing with arms up. */
        val reach: Float,
        val maxRise: Float = 150f * dp,
        val maxGap: Float = 130f * dp,
        val edge: Float,
    )

    private const val NONE = -1

    fun plan(from: Ledge, x: Float, goal: Goal, ledges: List<Ledge>, lim: Limits): Step {
        val dp = lim.dp
        // already on the goal ledge?
        if (from.same(goal.surf, goal.id)) {
            val gx = from.clampX(goal.x)
            return if (abs(gx - x) < 3f * dp) Step.Arrived else Step.Walk(gx)
        }
        val n = ledges.size
        val start = ledges.indexOfFirst { it === from }.takeIf { it >= 0 } ?: return Step.Fly
        val cost = FloatArray(n) { Float.MAX_VALUE }
        val entry = FloatArray(n)
        val prev = IntArray(n) { NONE }
        val done = BooleanArray(n)
        cost[start] = 0f; entry[start] = x
        var bestGoal = Float.MAX_VALUE
        var bestFrom = NONE
        var bestEnd: Step? = null       // the final move (leap / climb / walk) from bestFrom
        val toCeil = goal.surf == Surf.CEIL || goal.surf == Surf.STRIP
        while (true) {
            var a = NONE; var ac = Float.MAX_VALUE
            for (i in 0 until n) if (!done[i] && cost[i] < ac) { a = i; ac = cost[i] }
            if (a == NONE || ac >= bestGoal) break
            done[a] = true
            val A = ledges[a]; val ax = entry[a]
            // finish from here?
            if (!toCeil && A.same(goal.surf, goal.id)) {
                val c = ac + abs(A.clampX(goal.x) - ax)
                if (c < bestGoal) { bestGoal = c; bestFrom = a; bestEnd = Step.Walk(A.clampX(goal.x)) }
            }
            if (toCeil) {
                // leap up and grab the bar when it's within a jump
                val need = (A.y - lim.reach) - lim.ceilY
                if (need <= lim.maxRise * 0.9f) {
                    val xa = A.clampX(goal.x)
                    val grab = goal.x.coerceIn(xa - lim.maxGap * 0.4f, xa + lim.maxGap * 0.4f)
                    val c = ac + abs(xa - ax) + 50f * dp + max(0f, need) * 0.8f + abs(grab - goal.x) * 1.3f
                    if (c < bestGoal) { bestGoal = c; bestFrom = a; bestEnd = if (abs(xa - ax) > 3f * dp) Step.Walk(xa) else Step.Leap(grab) }
                }
                // or climb a screen edge from the floor
                if (A.surf == Surf.FLOOR || A.surf == Surf.KEYS) for (side in intArrayOf(-1, 1)) {
                    val foot = if (side < 0) A.l else A.r
                    val wallX = if (side < 0) lim.edge else lim.width - lim.edge
                    val c = ac + abs(foot - ax) + (A.y - lim.ceilY) * 1.15f + abs(wallX - goal.x) * 1.3f + 30f * dp
                    if (c < bestGoal) { bestGoal = c; bestFrom = a; bestEnd = if (abs(foot - ax) > 3f * dp) Step.Walk(foot) else Step.Climb(side) }
                }
            }
            // hop to another ledge
            for (b in 0 until n) {
                if (b == a || done[b]) continue
                val B = ledges[b]
                val xa = A.clampX(B.clampX(ax))
                val xb = B.clampX(xa)
                val gap = abs(xb - xa)
                val rise = A.y - B.y
                val ok = if (rise > 0f) rise <= lim.maxRise && gap <= lim.maxGap && hypot(gap, rise) <= lim.maxRise * 1.3f
                else gap <= lim.maxGap * 1.2f
                if (!ok) continue
                val c = ac + abs(xa - ax) + 40f * dp + hypot(gap, rise) * 0.6f + max(0f, rise) * 0.4f
                if (c < cost[b]) { cost[b] = c; entry[b] = xb; prev[b] = a }
            }
        }
        if (bestFrom == NONE) return Step.Fly
        if (bestFrom == start) return bestEnd ?: Step.Fly
        // walk the chain back to the first hop out of `start`
        var node = bestFrom
        while (prev[node] != start && prev[node] != NONE) node = prev[node]
        if (prev[node] == NONE) return Step.Fly
        val B = ledges[node]
        val xa = from.clampX(B.clampX(x))
        if (abs(xa - x) > 3f * dp) return Step.Walk(xa)
        return Step.Hop(B, entry[node])
    }
}
