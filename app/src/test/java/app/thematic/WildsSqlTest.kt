package app.thematic

import app.thematic.battle.Moves
import app.thematic.character.Wilds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The server keeps its own list of creatures and powers (it rolls the boxes and runs the battles).
 * This checks that list matches the app's, line for line. If it fails, the right lines are written to
 * app/build/sql/ to paste over the block between the markers.
 */
class WildsSqlTest {
    private val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "supabase").isDirectory }

    private fun block(file: String, name: String): String {
        val s = File(root, "supabase/$file").readText()
        val a = s.indexOf("-- $name:begin"); val b = s.indexOf("-- $name:end")
        assertTrue("markers for $name in $file", a >= 0 && b > a)
        return s.substring(s.indexOf('\n', a) + 1, b)
    }

    private fun num(d: Double) = if (d == Math.floor(d)) "%.1f".format(java.util.Locale.ROOT, d) else d.toString()

    private fun check(file: String, name: String, want: String) {
        val have = block(file, name)
        if (have != want) {
            File(root, "app/build/sql").mkdirs()
            File(root, "app/build/sql/$name.sql").writeText(want)
        }
        assertEquals("$file: the $name list is out of step with the app (see app/build/sql/$name.sql)", want, have)
    }

    @Test
    fun creaturesMatch() {
        val rows = Wilds.all.joinToString(",\n", postfix = "\n") { w ->
            "  ('${w.id}', ${w.tier.rank}, '${w.element.name.lowercase()}', ${w.pep}, ${w.pow10}, ${w.pace}, '${Moves.of(w).id}')"
        }
        val want = "insert into private.species (kind, tier, element, pep, pow10, pace, move) values\n" + rows +
            "on conflict (kind) do update set tier = excluded.tier, element = excluded.element, pep = excluded.pep,\n" +
            "  pow10 = excluded.pow10, pace = excluded.pace, move = excluded.move;\n"
        check("collect.sql", "creatures", want)
    }

    @Test
    fun movesMatch() {
        val rows = Moves.all.distinctBy { it.id }.joinToString(",\n", postfix = "\n") { m ->
            "  ('${m.id}', ${m.hits}, ${num(m.mult)}, ${m.sure}, ${m.status?.let { "'${it.key}'" } ?: "null"}, " +
                "${num(m.guard)}, ${m.guardN}, ${num(m.evade)}, ${m.evadeN}, ${num(m.heal)}, ${num(m.buff)}, ${m.buffN}, ${m.lucky}, ${m.shift})"
        }
        val want = "insert into private.moves (id, hits, mult, sure, status, guard, guard_n, evade, evade_n, heal, buff, buff_n, lucky, shift) values\n" +
            rows + "on conflict (id) do update set hits = excluded.hits, mult = excluded.mult, sure = excluded.sure, status = excluded.status,\n" +
            "  guard = excluded.guard, guard_n = excluded.guard_n, evade = excluded.evade, evade_n = excluded.evade_n, heal = excluded.heal,\n" +
            "  buff = excluded.buff, buff_n = excluded.buff_n, lucky = excluded.lucky, shift = excluded.shift;\n"
        check("battle.sql", "moves", want)
    }
}
