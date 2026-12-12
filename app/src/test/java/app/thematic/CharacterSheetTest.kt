package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.CharacterRenderer
import app.thematic.character.Eyes
import app.thematic.character.Hat
import app.thematic.character.Mouth
import app.thematic.character.Packs
import app.thematic.character.Pose
import app.thematic.character.Prop
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CharacterSheetTest {

    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private val poses: List<Pair<String, (Pose) -> Unit>> = listOf(
        "idle" to { p -> p.blush = 0.8f },
        "happy" to { p -> p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG; p.armL = 150f; p.armR = 150f; p.squash = -0.1f },
        "sleep" to { p -> p.eyes = Eyes.CLOSED; p.mouth = Mouth.SMILE; p.squash = 0.3f; p.legsHidden = true; p.earDroop = 0.6f; p.hat = Hat.NIGHTCAP },
        "hang" to { p -> p.armL = 172f; p.armR = 168f; p.armLenL = 0.45f; p.armLenR = 0.45f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.CAT; p.squash = -0.12f },
        "letter" to { p -> p.holding = true; p.armL = -72f; p.armR = -72f; p.armLenL = 0.16f; p.armLenR = 0.16f; p.prop = Prop.LETTER; p.eyes = Eyes.OPEN; p.mouth = Mouth.OPEN },
        "dizzy" to { p -> p.eyes = Eyes.DIZZY; p.mouth = Mouth.WAVY; p.tilt = 12f },
        "love" to { p -> p.eyes = Eyes.HEART; p.mouth = Mouth.CAT; p.blush = 1f },
        "walk" to { p -> p.walk = 1.2f; p.walkAmt = 1f; p.lookX = 1f; p.armL = 35f; p.armR = 5f },
        "tired" to { p -> p.eyes = Eyes.TIRED; p.mouth = Mouth.FROWN; p.sweat = 1f; p.earDroop = 0.8f; p.squash = 0.15f },
        "sign" to { p -> p.holding = true; p.armL = -60f; p.armR = -60f; p.armLenL = 0.12f; p.armLenR = 0.12f; p.prop = Prop.SIGN; p.propText = "feed me!" },
    )

    @Test
    fun renderSheets() {
        val r = CharacterRenderer()
        val packs = Packs.all
        val cell = 150
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; color = 0xFF2B2235.toInt() }
        packs.chunked(3).forEachIndexed { sheetIdx, group ->
            val rows = group.sumOf { it.members.size }
            val bmp = Bitmap.createBitmap(cell * poses.size, cell * rows + 30, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            c.drawColor(0xFFFFF6EC.toInt())
            poses.forEachIndexed { i, (name, _) -> c.drawText(name, i * cell + 10f, 22f, label) }
            var row = 0
            for (pack in group) {
                for (mem in pack.members) {
                    val bg = Paint().apply { color = (pack.color and 0x00FFFFFF) or 0x55000000 }
                    c.drawRect(0f, 30f + row * cell, bmp.width.toFloat(), 30f + (row + 1) * cell - 4f, bg)
                    poses.forEachIndexed { i, (_, f) ->
                        val p = Pose()
                        f(p)
                        val x = i * cell + cell / 2f
                        val y = 30f + row * cell + cell * 0.78f
                        r.draw(c, mem.look, p, x, y, cell * 0.58f, 1.3f)
                    }
                    c.drawText(mem.name, 6f, 30f + row * cell + 18f, label)
                    row++
                }
            }
            FileOutputStream(File(dir, "characters-$sheetIdx.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** The v0.5 outfits on a few different bodies, big enough to judge the details. */
    @Test
    fun renderOutfits() {
        val r = CharacterRenderer()
        val ids = setOf("kit", "hoops", "chef", "boss", "cool", "astronaut", "builder") +
            app.thematic.character.Outfits.all.filter { it.season.ordinal >= app.thematic.character.Season.GENNA.ordinal }.map { it.id }
        val outfits = app.thematic.character.Outfits.all.filter { it.id in ids }
        val bodies = listOf("court.lumi", "habesha.abel", "midnight.mochi", "bears.cocoa", "blocks.brick", "pixeltown.gran")
            .mapNotNull { Packs.member(it) }
            .map { m -> m.look.copy(hat = app.thematic.character.Hat.NONE, wear = emptyList()) }
        val cell = 190
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = 0xFF2B2235.toInt() }
        val bmp = Bitmap.createBitmap(cell * bodies.size + 160, cell * outfits.size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFF6EC.toInt())
        outfits.forEachIndexed { row, o ->
            if (row % 2 == 1) c.drawRect(0f, row * cell.toFloat(), bmp.width.toFloat(), (row + 1) * cell.toFloat(), Paint().apply { color = 0x14000000 })
            c.drawText(o.name, 8f, row * cell + cell / 2f, label)
            bodies.forEachIndexed { i, look ->
                val p = Pose()
                if (i == 1) { p.walk = 1.2f; p.walkAmt = 1f }
                if (i == 3) { p.armL = 150f; p.armR = 150f; p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG }
                r.draw(c, app.thematic.character.Outfits.dress(look, o), p, 160 + i * cell + cell / 2f, row * cell + cell * 0.84f, cell * 0.6f, 1.3f)
            }
        }
        FileOutputStream(File(dir, "outfits-world.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
