package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.CharacterRenderer
import app.thematic.character.Packs
import app.thematic.character.Pose
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Casting sheet: every non-animal pack, to pick the stars of a reel. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ChibiSheet {
    @Test
    fun sheet() {
        val r = CharacterRenderer()
        val packs = Packs.all.filter { p -> p.members.none { it.look.breed != null } }
        val cell = 180
        val bmp = Bitmap.createBitmap(cell * 8, cell * ((packs.size + 1) / 2), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(0xFFF6F1EA.toInt())
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 18f; color = 0xFF2B2235.toInt() }
        packs.forEachIndexed { i, pack ->
            val ox = (i % 2) * cell * 4f; val oy = (i / 2) * cell.toFloat()
            c.drawText(pack.id, ox + 6f, oy + 20f, label)
            pack.members.forEachIndexed { k, m -> r.draw(c, m.look, Pose().apply { blush = 0.7f }, ox + k * cell + cell / 2f, oy + cell * 0.92f, cell * 0.62f, 1.3f) }
        }
        val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
        FileOutputStream(File(dir, "chibi-sheet.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
