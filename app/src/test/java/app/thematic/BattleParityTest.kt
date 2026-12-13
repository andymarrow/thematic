package app.thematic

import app.thematic.battle.Battle
import app.thematic.character.Wilds
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.random.Random

/**
 * The server plays battles with its own copy of the rules (supabase/battle.sql). This writes 300 battles
 * as the app plays them to supabase/test/battles.sql; supabase/test/battle_test.sql then plays them on
 * the server and checks every one comes out the same, event for event.
 *
 * If the rules change here, this test rewrites the file and fails once, as a reminder to change
 * battle.sql to match and run the server tests.
 */
class BattleParityTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "supabase").isDirectory }

    private fun md5(s: String) = MessageDigest.getInstance("MD5").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private fun picksJson(t: List<Battle.Pick>) =
        t.joinToString(",", "[", "]") { """{"kind":"${it.kind}","form":${it.form},"gold":${it.gold}}""" }

    @Test
    fun fixturesAreCurrent() {
        val rnd = Random(20261213)
        val all = Wilds.all
        val seeds = listOf(0L, 1L, -1L, 2147483646L, 2147483647L, Long.MAX_VALUE, Long.MIN_VALUE, 281474976710655L)
        val rows = ArrayList<String>()
        for (n in 0 until 300) {
            fun team(): List<Battle.Pick> {
                val size = if (n % 10 == 9) 1 + rnd.nextInt(3) else 3
                return List(size) { k ->
                    // walk through every creature so each power is played many times
                    val w = if (k == 0) all[n % all.size] else all[rnd.nextInt(all.size)]
                    Battle.Pick(w.id, rnd.nextInt(if (w.tier.rank == 0) 2 else 3), rnd.nextInt(40) == 0)
                }
            }
            val a = team(); val b = team()
            val seed = if (n < seeds.size) seeds[n] else if (n % 3 == 0) rnd.nextLong() else rnd.nextLong(0, 1L shl 48)
            val res = Battle.run(seed, a, b)
            val log = Battle.toJson(res.log)
            rows += "  ($n, $seed, '${picksJson(a)}', '${picksJson(b)}', ${res.winner}, ${res.rounds}, '${md5(log)}'" +
                (if (n < 3) ", '$log')" else ", null)")
        }
        val want = "-- Made by BattleParityTest in the app: 300 battles as the phone plays them. Don't edit by hand.\n" +
            "insert into t.battles (no, seed, a, b, winner, rounds, md5, log) values\n" + rows.joinToString(",\n") + ";\n"
        val f = File(root, "supabase/test/battles.sql")
        val have = if (f.exists()) f.readText() else ""
        if (have != want) f.writeText(want)
        assertEquals("supabase/test/battles.sql was out of date and has been rewritten: run the server tests", want.length, have.length)
        assertEquals("supabase/test/battles.sql was out of date and has been rewritten: run the server tests", want, have)
    }
}
