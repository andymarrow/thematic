package app.thematic.desktop

import android.graphics.Canvas
import app.thematic.character.Hat
import app.thematic.character.Look
import app.thematic.character.Packs
import app.thematic.character.Wear
import app.thematic.character.Worn
import app.thematic.engine.Portrait
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test

/** The Mall's new pieces on every kind of floof, side by side (build/screens/mall-wardrobe.png), to look at. */
class WardrobeShotsTest {
    private fun dress(l: Look, hat: Hat, hatColor: Long, vararg w: Worn) = l.copy(hat = hat, hatColor = hatColor.toInt(), wear = w.toList())
    private fun w(wear: Wear, c: Long, c2: Long = c) = Worn(wear, c.toInt(), c2.toInt())

    @Test
    fun newPacks() {
        val packs = listOf("nightcoders", "pixelstudio", "jobsquad", "greenthumbs").mapNotNull { Packs.byId(it) }
        kotlin.test.assertEquals(4, packs.size, "the Mac's new packs are there")
        val cell = 220
        val s = Surface.makeRasterN32Premul(cell * 4, cell * packs.size)
        val c = Canvas(s.canvas, s.width, s.height)
        s.canvas.clear(0xFFF6F3EE.toInt())
        packs.forEachIndexed { r, p ->
            p.members.forEachIndexed { k, m ->
                val bmp = Portrait.snap(m, cell, cell, fill = 0.7f, at = 0.4f, typeface = Fonts.fredoka)
                c.drawBitmap(bmp, (k * cell).toFloat(), (r * cell).toFloat(), null)
            }
        }
        File("build/screens").mkdirs()
        File("build/screens/mall-packs.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }

    @Test
    fun newPiecesOnEveryone() {
        val ids = listOf("midnight.mochi", "bears.honey", "heroes.nova", "catcafe.biscuit", "goodboys.buddy", "chillclub.yuzu")
        val who = ids.mapNotNull { id -> Packs.member(id) ?: Packs.allMembers.firstOrNull { it.id.startsWith(id.substringBefore('.') + ".") } }
        val looks: List<(Look) -> Look> = listOf(
            { l -> l },
            { l -> dress(l, Hat.BUCKET, 0xFF7FB8FF, w(Wear.HOODIE, 0xFFFF8FB1, 0xFFFFFFFF), w(Wear.SNEAKERS, 0xFF5B8CFF, 0xFFFFFFFF)) },
            { l -> dress(l, Hat.BERET, 0xFFE2465F, w(Wear.PUFFER, 0xFF2F6FB0, 0xFFFFC93C), w(Wear.BOOTS, 0xFF8A5A3B, 0xFFF3E9DC)) },
            { l -> dress(l, Hat.TOP_HAT, 0xFF2A2433, w(Wear.TEE, 0xFF7ED3A8, 0xFFFFFFFF), w(Wear.HEART_SHADES, 0xFFFF5C8A)) },
            { l -> dress(l, Hat.STRAW, 0xFFFF8A3D, w(Wear.RAINCOAT, 0xFFFFD23F, 0xFF2B2235), w(Wear.BANDANA, 0xFFE2465F, 0xFFFFFFFF)) },
            { l -> dress(l, Hat.HALO, 0xFFFFC93C, w(Wear.LEI, 0xFFFF5C8A, 0xFFFFD84D), w(Wear.STAR_SHADES, 0xFFFFC93C)) },
            { l -> dress(l, Hat.BUNNY_EARS, 0xFFFFFFFF, w(Wear.GLASSES, 0xFF2B2235), w(Wear.CHAIN, 0xFFFFC93C)) },
        )
        val cell = 220
        val s = Surface.makeRasterN32Premul(cell * looks.size, cell * who.size)
        val c = Canvas(s.canvas, s.width, s.height)
        s.canvas.clear(0xFFF6F3EE.toInt())
        who.forEachIndexed { r, m ->
            looks.forEachIndexed { k, f ->
                val bmp = Portrait.snap(m.copy(look = f(m.look)), cell, cell, fill = 0.7f, at = 0.4f, typeface = Fonts.fredoka)
                c.drawBitmap(bmp, (k * cell).toFloat(), (r * cell).toFloat(), null)
            }
        }
        File("build/screens").mkdirs()
        File("build/screens/mall-wardrobe.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }
}
