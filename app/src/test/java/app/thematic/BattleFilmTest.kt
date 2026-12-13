package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import app.thematic.battle.Battle
import app.thematic.battle.BattleShow
import app.thematic.engine.Engine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Films a battle on the stage, frame by frame, and checks it plays to the end the log says. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class BattleFilmTest {
    private val dir = File("screenshots").apply { mkdirs() }
    private val noApps = object : Engine.AppInfoSource { override fun icon(pkg: String) = null; override fun label(pkg: String) = null }
    private val palette = BattleShow.Palette(paper = 0xFFFBF5EC.toInt(), ink = 0xFF2B2320.toInt(), soft = 0xFF9C8F82.toInt(), accent = 0xFFF0A93B.toInt(), card = 0xFFFFFFFF.toInt())
    private val font by lazy { runCatching { ResourcesCompat.getFont(ApplicationProvider.getApplicationContext(), R.font.fredoka_semibold) }.getOrNull() }

    private fun pick(id: String, form: Int = 1) = Battle.Pick("wild.$id", form, false)

    private fun show(seed: Long, a: List<Battle.Pick>, b: List<Battle.Pick>): Pair<BattleShow, Battle.Result> {
        val r = Battle.run(seed, a, b)
        val s = BattleShow(a, b, r.log, 0, noApps, palette)
        s.layout(720, 860, 2f, font)
        return s to r
    }

    @Test
    fun film() {
        val a = listOf(pick("nimbus", 2), pick("comet"), pick("cobble"))
        val b = listOf(pick("squall", 2), pick("icicle", 2), pick("marigold"))
        val (s, r) = show(7, a, b)
        println("battle: ${r.log.size} events, ${r.rounds} rounds, winner ${r.winner}, about ${BattleShow.length(r.log).toInt()} s")
        val cols = 5; val rows = 8
        val cw = 720; val ch = 860
        val film = Bitmap.createBitmap(cols * cw, rows * ch, Bitmap.Config.ARGB_8888)
        val fc = Canvas(film)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 30f; color = 0xFF2B2320.toInt() }
        val frame = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val c = Canvas(frame)
        val dt = 1f / 30f
        var n = 0; var time = 0f; var nextShot = 0.6f
        while (!s.done && time < 400f) {
            s.step(dt); time += dt
            if (time >= nextShot && n < cols * rows) {
                s.draw(c, paper = true)
                fc.drawBitmap(frame, (n % cols) * cw.toFloat(), (n / cols) * ch.toFloat(), null)
                fc.drawText("%.1f s".format(time), (n % cols) * cw + 16f, (n / cols) * ch + 840f, label)
                n++; nextShot += 0.45f
            }
        }
        FileOutputStream(File(dir, "battle-01-film.png")).use { Bitmap.createScaledBitmap(film, film.width / 2, film.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("played in ${"%.1f".format(time)} s")
        assertTrue("the battle plays to the end", s.done)
        assertEquals("the stage shows the log's winner", r.winner, s.winner)
        // and the end, as the player sees it
        s.draw(c, paper = true)
        FileOutputStream(File(dir, "battle-02-end.png")).use { frame.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyPowerPlaysWithoutTrouble() {
        // every creature takes the stage once against a sturdy one, at double speed
        val all = app.thematic.character.Wilds.all
        for ((k, w) in all.withIndex()) {
            val a = listOf(Battle.Pick(w.id, 1, false))
            val b = listOf(Battle.Pick(all[(k + 7) % all.size].id, 1, false))
            val (s, r) = show(k.toLong(), a, b)
            s.speed = 2f
            var time = 0f
            while (!s.done && time < 200f) { s.step(1f / 30f); time += 1f / 30f }
            assertTrue("${w.name}'s battle ends", s.done)
            assertEquals("${w.name}: right winner", r.winner, s.winner)
        }
    }

    @Test
    fun skipGoesStraightToTheEnd() {
        val (s, r) = show(3, listOf(pick("toffee"), pick("halo"), pick("posy")), listOf(pick("acorn"), pick("splash"), pick("nyx")))
        repeat(90) { s.step(1f / 30f) }
        s.skip()
        var time = 0f
        while (!s.done && time < 10f) { s.step(1f / 30f); time += 1f / 30f }
        assertTrue("over within a few seconds of skipping", s.done && time < 4f)
        assertEquals(r.winner, s.winner)
        val bmp = Bitmap.createBitmap(720, 860, Bitmap.Config.ARGB_8888)
        s.draw(Canvas(bmp), paper = true)
        FileOutputStream(File(dir, "battle-03-skipped.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
