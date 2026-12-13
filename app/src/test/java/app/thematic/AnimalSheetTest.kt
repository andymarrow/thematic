package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.AnimalRenderer
import app.thematic.character.ArtStyle
import app.thematic.character.Breed
import app.thematic.character.BreedBook
import app.thematic.character.Eyes
import app.thematic.character.Look
import app.thematic.character.Mouth
import app.thematic.character.Pose
import app.thematic.character.Species
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Draws every real animal in its main postures so the art can be judged by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AnimalSheetTest {

    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private val poses: List<Pair<String, (Pose) -> Unit>> = listOf(
        "sit" to { p -> p.blush = 0.6f },
        "happy" to { p -> p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG; p.blush = 1f },
        "paw" to { p -> p.armR = 140f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.CAT },
        "loaf" to { p -> p.legsHidden = true; p.eyes = Eyes.CLOSED; p.earDroop = 0.2f },
        "walk" to { p -> p.walk = 1.2f; p.walkAmt = 1f; p.lookX = 1f },
        "hang" to { p -> p.gripL = true; p.gLX = -0.2f; p.gLY = -1.05f; p.gripR = true; p.gRX = 0.2f; p.gRY = -1.05f; p.dangle = 1f; p.eyes = Eyes.WIDE; p.mouth = Mouth.OPEN; p.earDroop = 0.2f },
        "fall" to { p -> p.dangle = 0.6f; p.armL = 150f; p.armR = 130f; p.eyes = Eyes.X; p.mouth = Mouth.OPEN },
        "love" to { p -> p.eyes = Eyes.HEART; p.mouth = Mouth.TONGUE; p.blush = 1f },
    )

    private fun sheet(name: String, breeds: List<Breed>, style: ArtStyle, cell: Int = 220) {
        val r = AnimalRenderer()
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = 0xFF2B2235.toInt() }
        val bmp = Bitmap.createBitmap(cell * poses.size, cell * breeds.size + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        poses.forEachIndexed { i, (n, _) -> c.drawText(n, i * cell + 10f, 22f, label) }
        breeds.forEachIndexed { row, b ->
            val look = Look(Species.CAT, b.base, b.dark, style = style)
            poses.forEachIndexed { i, (_, f) ->
                val p = Pose()
                f(p)
                r.draw(c, look, b, p, i * cell + cell / 2f, 30f + row * cell + cell * 0.9f, cell * 0.72f, 1.3f, false)
            }
            c.drawText(b.name, 6f, 30f + row * cell + 20f, label)
        }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderCats() {
        val cats = BreedBook.cats
        sheet("animals-cats-a", cats.take(6), ArtStyle.STICKER)
        sheet("animals-cats-b", cats.drop(6), ArtStyle.STICKER)
    }

    @Test
    fun renderStyles() {
        val few = listOf(BreedBook.gingerTabby, BreedBook.tuxedo, BreedBook.calico)
        sheet("animals-line", few, ArtStyle.LINE)
        sheet("animals-soft", few, ArtStyle.SOFT)
    }

    /** One big cat, to judge fur, face and texture up close. */
    @Test
    fun renderCloseUp() {
        val r = AnimalRenderer()
        val bmp = Bitmap.createBitmap(1400, 700, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        listOf(BreedBook.gingerTabby, BreedBook.calico).forEachIndexed { i, b ->
            val p = Pose().apply { blush = 0.6f }
            r.draw(c, Look(Species.CAT, b.base, b.dark), b, p, 350f + i * 700f, 660f, 680f, 1.3f, false)
        }
        FileOutputStream(File(dir, "animals-close.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
