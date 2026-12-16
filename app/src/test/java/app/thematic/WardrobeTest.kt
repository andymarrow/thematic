package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.CharacterRenderer
import app.thematic.character.Eyes
import app.thematic.character.Hat
import app.thematic.character.Mouth
import app.thematic.character.Outfits
import app.thematic.character.Packs
import app.thematic.character.Pose
import app.thematic.character.Season
import app.thematic.character.Species
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

/** The v0.4 packs (people, cars, houses, cups) and the seasonal wardrobe, drawn big enough to judge. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WardrobeTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = 0xFF2B2235.toInt() }

    private val poses: List<Pair<String, (Pose) -> Unit>> = listOf(
        "idle" to { p -> p.blush = 0.8f },
        "happy" to { p -> p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG; p.armL = 150f; p.armR = 150f; p.squash = -0.1f },
        "hang" to { p -> p.armL = 172f; p.armR = 168f; p.armLenL = 0.45f; p.armLenR = 0.45f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.CAT; p.squash = -0.12f; p.dangle = 0.8f },
        "walk" to { p -> p.walk = 1.2f; p.walkAmt = 1f; p.lookX = 1f; p.armL = 35f; p.armR = 5f },
        "fly" to { p -> p.tilt = 24f; p.armL = 160f; p.armR = 40f; p.wind = -1f; p.windUp = 0.8f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.BIG },
        "sleep" to { p -> p.eyes = Eyes.CLOSED; p.squash = 0.3f; p.legsHidden = true; p.hat = Hat.NIGHTCAP },
    )

    private fun save(name: String, bmp: Bitmap) = FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test
    fun newPacks() {
        val r = CharacterRenderer()
        val packs = Packs.all.filter { it.isNew }
        assertEquals(12, packs.size)
        val cell = 190
        val rows = packs.sumOf { it.members.size }
        val bmp = Bitmap.createBitmap(cell * poses.size + 140, cell * rows + 34, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFF6EC.toInt())
        poses.forEachIndexed { i, (n, _) -> c.drawText(n, 140f + i * cell + 10f, 24f, label) }
        var row = 0
        for (pack in packs) for (m in pack.members) {
            val y0 = 34f + row * cell
            c.drawRect(0f, y0, bmp.width.toFloat(), y0 + cell - 4f, Paint().apply { color = (pack.color and 0x00FFFFFF) or 0x66000000 })
            c.drawText(m.name, 10f, y0 + 30f, label)
            poses.forEachIndexed { i, (_, f) ->
                val p = Pose(); f(p)
                r.draw(c, m.look, p, 140f + i * cell + cell / 2f, y0 + cell * 0.8f, cell * 0.55f, 1.3f + i)
            }
            row++
        }
        save("wardrobe-1-packs", bmp)
        // the new packs are the real animals
        val species = packs.flatMap { it.members }.map { it.look.species }.toSet()
        assertTrue(species.containsAll(listOf(Species.CAT, Species.DOG)))
        // the bodies added in 0.4 and 0.5 are still in the line-up
        val all = Packs.allMembers.map { it.look.species }.toSet()
        assertTrue(all.containsAll(listOf(Species.CAR, Species.HOUSE, Species.CUP, Species.PERSON, Species.BLOCK)))
        assertTrue(Packs.all.any { it.style == app.thematic.character.ArtStyle.PIXEL })
    }

    @Test
    fun outfits() {
        val r = CharacterRenderer()
        val models = listOf("midnight.mochi", "bears.cocoa", "pond.peachy", "heroes.zap", "garage.bubbles", "cafe.taro").map { Packs.member(it)!! }
        val cell = 170
        val bmp = Bitmap.createBitmap(150 + cell * models.size, 34 + cell * Outfits.all.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFF6EC.toInt())
        for ((j, o) in Outfits.all.withIndex()) {
            val y0 = 34f + j * cell
            if (j % 2 == 0) c.drawRect(0f, y0, bmp.width.toFloat(), y0 + cell, Paint().apply { color = 0x14000000 })
            c.drawText("${o.name}", 8f, y0 + 30f, label)
            c.drawText(o.season.label, 8f, y0 + 56f, label)
            for ((i, m) in models.withIndex()) {
                val look = Outfits.dress(m.look, o)
                val p = Pose(); p.blush = 0.8f; p.armL = 30f; p.armR = 30f
                r.draw(c, look, p, 150f + i * cell + cell / 2f, y0 + cell * 0.84f, cell * 0.5f, 2f + i)
            }
        }
        save("wardrobe-2-outfits", bmp)
    }

    @Test
    fun seasons() {
        fun day(m: Int, d: Int) = Calendar.getInstance().apply { set(2026, m, d) }
        assertEquals(Season.CHRISTMAS, Outfits.seasonOn(day(Calendar.DECEMBER, 12)))
        assertEquals(Season.CHRISTMAS, Outfits.seasonOn(day(Calendar.JANUARY, 3)))
        assertEquals(Season.HALLOWEEN, Outfits.seasonOn(day(Calendar.OCTOBER, 31)))
        assertEquals(null, Outfits.seasonOn(day(Calendar.MARCH, 3)))
        // the same character always gets the same seasonal outfit; a pick wins; "none" means plain
        val m = Packs.member("midnight.mochi")!!
        val a = Outfits.pick(m, emptyMap(), Season.CHRISTMAS)
        assertNotNull(a)
        assertEquals(a, Outfits.pick(m, emptyMap(), Season.CHRISTMAS))
        assertEquals("hero", Outfits.pick(m, mapOf(m.id to "hero"), Season.CHRISTMAS)!!.id)
        assertEquals(null, Outfits.pick(m, mapOf(m.id to Outfits.NONE), Season.CHRISTMAS))
        assertTrue(Outfits.hasCape(Outfits.dress(m.look, Outfits.byId("hero"))))
        assertTrue(Outfits.hasCape(Packs.member("heroes.zap")!!.look))
    }
}
