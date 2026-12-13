package app.thematic

import app.thematic.battle.Battle
import app.thematic.battle.Battle.Pick
import app.thematic.character.Tier
import app.thematic.character.Wilds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * The battle numbers, checked over many thousands of simulated battles:
 * rarer wins more often but never always, growing up matters, and no power is simply the best.
 */
class BattleBalanceTest {
    private val r = Random(7)
    private fun of(t: Tier) = Wilds.all.filter { it.tier == t }

    private fun rate(n: Int, a: () -> List<Pick>, b: () -> List<Pick>): Double {
        var won = 0
        repeat(n) { i ->
            // both seats, so going first never counts
            val x = a(); val y = b()
            val res = if (i % 2 == 0) Battle.run(r.nextLong(), x, y).winner == 0 else Battle.run(r.nextLong(), y, x).winner == 1
            if (res) won++
        }
        return won.toDouble() / n
    }

    private fun one(t: Tier, form: Int = 1) = { listOf(Pick(of(t).random(r).id, form, false)) }
    private fun three(vararg t: Tier, form: Int = 1) = { t.map { Pick(of(it).random(r).id, form, false) } }

    @Test
    fun sameSeedSameBattle() {
        val a = listOf(Pick("wild.mochi", 0, false), Pick("wild.clem", 2, false), Pick("wild.button", 1, false))
        val b = listOf(Pick("wild.nimbus", 0, true), Pick("wild.noodle", 1, false), Pick("wild.flurry", 1, false))
        for (seed in listOf(1L, 99L, 123456789L, -5L)) {
            assertEquals(Battle.toJson(Battle.run(seed, a, b).log), Battle.toJson(Battle.run(seed, a, b).log))
        }
    }

    @Test
    fun rarerWinsMoreButNotAlways() {
        val n = 6000
        val rc = rate(n, one(Tier.RARE), one(Tier.COMMON))
        val er = rate(n, one(Tier.EPIC), one(Tier.RARE))
        val ec = rate(n, one(Tier.EPIC), one(Tier.COMMON))
        val sc = rate(n, one(Tier.SECRET), one(Tier.COMMON))
        val se = rate(n, one(Tier.SECRET), one(Tier.EPIC))
        val grownUpset = rate(n, one(Tier.COMMON, 2), one(Tier.EPIC, 0))
        val team = rate(n / 2, three(Tier.SECRET, Tier.COMMON, Tier.COMMON), three(Tier.COMMON, Tier.COMMON, Tier.COMMON))
        val teamAll = rate(n / 2, three(Tier.SECRET, Tier.SECRET, Tier.SECRET), three(Tier.COMMON, Tier.COMMON, Tier.COMMON))
        val rounds = List(2000) { Battle.run(r.nextLong(), three(Tier.RARE, Tier.COMMON, Tier.EPIC)(), three(Tier.RARE, Tier.COMMON, Tier.EPIC)()).rounds }.sorted()
        println("rare v common %.2f, epic v rare %.2f, epic v common %.2f, secret v common %.2f, secret v epic %.2f".format(rc, er, ec, sc, se))
        println("mighty common v little epic %.2f; secret+2 commons v 3 commons %.2f; 3 secrets v 3 commons %.2f".format(grownUpset, team, teamAll))
        println("rounds: median ${rounds[rounds.size / 2]}, 10% ${rounds[rounds.size / 10]}, 90% ${rounds[rounds.size * 9 / 10]}")
        assertTrue("rare beats common more often", rc in 0.53..0.72)
        assertTrue("epic beats rare more often", er in 0.53..0.72)
        assertTrue("secret beats common most of the time, not always", sc in 0.68..0.9)
        assertTrue("growing up matters: a mighty common can take a little epic", grownUpset in 0.38..0.65)
        assertTrue("a secret lifts a team", team in 0.55..0.8)
        assertTrue("three secrets nearly always", teamAll in 0.78..0.97)
        assertTrue("battles are short", rounds[rounds.size / 2] in 9..18)
    }

    @Test
    fun noPowerIsSimplyBest() {
        // each creature against everyone else in its own tier: nobody far ahead or far behind
        val report = ArrayList<Pair<String, Double>>()
        for (t in Tier.entries) {
            val group = of(t)
            for (w in group) {
                var won = 0; var n = 0
                for (o in group) if (o !== w) repeat(160) { i ->
                    val x = listOf(Pick(w.id, 1, false)); val y = listOf(Pick(o.id, 1, false))
                    if (i % 2 == 0) { if (Battle.run(r.nextLong(), x, y).winner == 0) won++ }
                    else { if (Battle.run(r.nextLong(), y, x).winner == 1) won++ }
                    n++
                }
                report += "${t.label.padEnd(7)} ${w.name.padEnd(10)} ${app.thematic.battle.Moves.of(w).word.padEnd(12)} ${w.element.label.padEnd(7)}" to won.toDouble() / n
            }
        }
        report.sortedBy { it.second }.forEach { println("%s %.2f".format(it.first, it.second)) }
        val bad = report.filter { it.second !in 0.36..0.64 }
        assertTrue("out of balance: $bad", bad.isEmpty())
    }
}
