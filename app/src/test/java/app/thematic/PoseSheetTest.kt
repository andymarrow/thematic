package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.engine.Portrait
import app.thematic.engine.Together
import app.thematic.engine.still
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * Every trait and every favourite thing, drawn on a few different characters, the way the
 * personality card shows them. Saved to screenshots/poses.png to look over.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PoseSheetTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    @Test
    fun sheet() {
        val who = listOf("midnight", "pixeltown", "garage", "blocks", "habesha", "spooky").mapNotNull { id -> Packs.all.firstOrNull { it.id == id }?.members?.first() }
            .ifEmpty { Packs.all.take(4).map { it.members.first() } }
        val cells = Personality.entries.map { it.label to it.still() } + Together.entries.map { it.label to it.still() }
        val cell = 180
        val bmp = Bitmap.createBitmap(cell * cells.size, cell * who.size + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFFFF6EC.toInt())
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 17f; color = 0xFF2B2235.toInt() }
        cells.forEachIndexed { i, (name, _) -> c.drawText(name, i * cell + 8f, 22f, label) }
        var drawn = 0
        who.forEachIndexed { row, m ->
            cells.forEachIndexed { i, (_, pose) ->
                val b = Portrait.snap(m, cell, cell, pose.act, pose.prop, fill = 0.62f, at = pose.at, beside = pose.beside)
                c.drawBitmap(b, i * cell.toFloat(), 30f + row * cell, null)
                var ink = 0
                for (y in 0 until cell step 3) for (x in 0 until cell step 3) if (b.getPixel(x, y) ushr 24 > 0) ink++
                if (ink > 40) drawn++
            }
        }
        FileOutputStream(File(dir, "poses.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        assertTrue("every pose draws someone", drawn == cells.size * who.size)
    }
}
