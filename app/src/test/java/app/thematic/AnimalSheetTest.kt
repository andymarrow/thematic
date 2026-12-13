package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.AnimalRenderer
import app.thematic.character.ArtStyle
import app.thematic.character.Breed
import app.thematic.character.BreedBook
import app.thematic.character.CharacterRenderer
import app.thematic.character.Hat
import app.thematic.character.Packs
import app.thematic.character.Wear
import app.thematic.character.Worn
import app.thematic.character.Eyes
import app.thematic.character.Look
import app.thematic.character.Mouth
import app.thematic.character.Pose
import app.thematic.character.Prop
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
        "fall" to { p -> p.dangle = 0.6f; p.splay = 1f; p.armL = 150f; p.armR = 110f; p.eyes = Eyes.WIDE; p.mouth = Mouth.OPEN },
        "carried" to { p -> p.dangle = 0.7f; p.armL = 20f; p.armR = 10f; p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG },
        "wall" to { p -> p.walk = 2f; p.walkAmt = 1f; p.headLevel = 1f; p.tilt = -90f; p.pivotY = 0.3f; p.lookY = -0.5f },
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
    fun renderDogs() {
        val dogs = BreedBook.dogs
        sheet("animals-dogs-a", dogs.take(6), ArtStyle.STICKER)
        sheet("animals-dogs-b", dogs.drop(6), ArtStyle.STICKER)
    }

    @Test
    fun renderCritters() {
        sheet("animals-critters", BreedBook.critters, ArtStyle.STICKER)
    }

    @Test
    fun renderStyles() {
        val few = listOf(BreedBook.gingerTabby, BreedBook.tuxedo, BreedBook.calico)
        sheet("animals-line", few, ArtStyle.LINE)
        sheet("animals-soft", few, ArtStyle.SOFT)
    }

    /** The wardrobe on animals: seasonal hats and neckwear must sit right on every kind of head. */
    @Test
    fun renderHats() {
        val r = CharacterRenderer()
        val who = listOf(BreedBook.gingerTabby, BreedBook.shiba, BreedBook.golden, BreedBook.pug, BreedBook.capybara, BreedBook.hamster, BreedBook.lopBunny)
        val outfits: List<Pair<Hat, List<Worn>>> = listOf(
            Hat.SANTA to emptyList(),
            Hat.ANTLERS to listOf(Worn(Wear.BELL, 0xFFD8443C.toInt())),
            Hat.ELF to listOf(Worn(Wear.SCARF, 0xFF3F8F5A.toInt(), 0xFFE9E2D0.toInt())),
            Hat.NIGHTCAP to emptyList(),
            Hat.CROWN to emptyList(),
            Hat.BOW to listOf(Worn(Wear.BOWTIE, 0xFF2B2235.toInt(), 0xFFE8435F.toInt())),
            Hat.BEANIE to emptyList(),
            Hat.PARTY to emptyList(),
        )
        val cell = 200
        val bmp = Bitmap.createBitmap(cell * outfits.size, cell * who.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        who.forEachIndexed { row, b ->
            outfits.forEachIndexed { i, (hat, wear) ->
                val look = Look(Species.CAT, b.base, b.dark, breed = b, hat = hat, hatColor = 0xFFD8443C.toInt(), wear = wear)
                r.draw(c, look, Pose().apply { blush = 0.6f }, i * cell + cell / 2f, row * cell + cell * 0.92f, cell * 0.66f, 1.3f)
            }
        }
        FileOutputStream(File(dir, "animals-hats.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The new packs as the gallery shows them, and the size they live at on a phone. */
    @Test
    fun renderPacks() {
        val r = CharacterRenderer()
        val packs = Packs.all.filter { p -> p.members.any { it.look.breed != null } }
        val cell = 170
        val small = 70
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; color = 0xFF2B2235.toInt() }
        val bmp = Bitmap.createBitmap(cell * 4 + small * 4 + 20, cell * packs.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        packs.forEachIndexed { row, pack ->
            val bg = Paint().apply { color = pack.color }
            c.drawRect(0f, row * cell.toFloat(), bmp.width.toFloat(), (row + 1) * cell - 4f, bg)
            c.drawText(pack.name, 8f, row * cell + 20f, label)
            pack.members.forEachIndexed { i, m ->
                r.draw(c, m.look, Pose().apply { blush = 0.6f }, i * cell + cell / 2f, row * cell + cell * 0.92f, cell * 0.6f, 1.3f)
                // phone size: about 26dp tall on a 2.6x screen
                r.draw(c, m.look, Pose().apply { blush = 0.6f }, cell * 4f + 20 + i * small + small / 2f, row * cell + cell * 0.7f, 64f, 1.3f)
            }
        }
        FileOutputStream(File(dir, "animals-packs.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Idle moments (grooming, head tilt, yawn, nose wiggle, panting) and things held in the paws. */
    @Test
    fun renderIdleAndProps() {
        val r = AnimalRenderer()
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = 0xFF2B2235.toInt() }
        val cols = listOf("groom", "tilt", "yawn", "nose", "pant", "letter", "cookie", "sign", "walk+fish", "balloon")
        val breeds = listOf(BreedBook.gingerTabby, BreedBook.shiba, BreedBook.golden, BreedBook.capybara, BreedBook.hamster, BreedBook.redPanda, BreedBook.lopBunny)
        val cell = 220
        val bmp = Bitmap.createBitmap(cell * cols.size, cell * breeds.size + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        cols.forEachIndexed { i, n -> c.drawText(n, i * cell + 10f, 22f, label) }
        breeds.forEachIndexed { row, b ->
            val look = Look(Species.CAT, b.base, b.dark, style = ArtStyle.STICKER)
            cols.forEachIndexed { i, n ->
                val p = Pose().apply { blush = 0.6f }
                when (n) {
                    "groom" -> r.rehearse(p, b, AnimalRenderer.GROOM, 0.5f)
                    "tilt" -> r.rehearse(p, b, AnimalRenderer.TILT, 0.5f)
                    "yawn" -> r.rehearse(p, b, AnimalRenderer.YAWN, 0.5f)
                    "nose" -> r.rehearse(p, b, AnimalRenderer.NOSE, 0.5f)
                    "pant" -> r.rehearse(p, b, AnimalRenderer.PANT, 0.5f)
                    "letter" -> { p.prop = Prop.LETTER; p.holding = true; p.armL = -72f; p.armR = -72f }
                    "cookie" -> { p.prop = Prop.COOKIE; p.holding = true; p.armL = -72f; p.armR = -72f; p.mouth = Mouth.NOM }
                    "sign" -> { p.prop = Prop.SIGN; p.propText = "hi!"; p.holding = true; p.armL = -72f; p.armR = -72f; p.eyes = Eyes.HAPPY }
                    "walk+fish" -> { p.prop = Prop.FISH; p.walk = 1.2f; p.walkAmt = 1f; p.lookX = 1f }
                    "balloon" -> { p.armR = 172f; p.armL = 25f; p.dangle = 1f; p.eyes = Eyes.SPARKLE }
                }
                r.draw(c, look, b, p, i * cell + cell / 2f, 30f + row * cell + cell * 0.9f, cell * 0.72f, 1.3f, false)
            }
            c.drawText(b.name, 6f, 30f + row * cell + 20f, label)
        }
        FileOutputStream(File(dir, "animals-idle.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Every animal member dressed the way the app dresses them for each season, at card and phone size. */
    @Test
    fun renderDressed() {
        val r = CharacterRenderer()
        val members = Packs.all.flatMap { it.members }.filter { it.look.breed != null }
        val seasons = listOf(app.thematic.character.Season.CHRISTMAS, app.thematic.character.Season.HALLOWEEN, app.thematic.character.Season.VALENTINE)
        val cell = 150
        val cols = 8
        val rows = (members.size + cols - 1) / cols
        for (season in seasons) {
            val bmp = Bitmap.createBitmap(cell * cols, cell * rows, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(0xFFDCE8D2.toInt())
            members.forEachIndexed { i, m ->
                val look = app.thematic.character.Outfits.dress(m.look, app.thematic.character.Outfits.pick(m, emptyMap(), season))
                r.draw(c, look, Pose().apply { blush = 0.6f }, (i % cols) * cell + cell / 2f, (i / cols) * cell + cell * 0.92f, cell * 0.6f, 1.3f)
            }
            FileOutputStream(File(dir, "animals-dressed-${season.name.lowercase()}.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** One big cat, to judge fur, face and texture up close. */
    @Test
    fun renderCloseUp() {
        val r = AnimalRenderer()
        val bmp = Bitmap.createBitmap(1400, 700, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        listOf(BreedBook.capybara, BreedBook.golden).forEachIndexed { i, b ->
            val p = Pose().apply { blush = 0.6f }
            r.draw(c, Look(Species.CAT, b.base, b.dark), b, p, 350f + i * 700f, 660f, 680f, 1.3f, false)
        }
        FileOutputStream(File(dir, "animals-close.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
