package app.thematic.desktop

import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.engine.Portrait
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every kind of floof opens its mouth as wide as its voice is loud: shut, half open, wide open, side by side, for a
 * sticker animal, a real cat, a real dog, a small-snouted one and a bird. Picture in build/screens/talk-mouths.png.
 */
class TalkMouthTest {
    @Test
    fun mouthsOpenWithTheVoice() {
        val all = Packs.all.flatMap { it.members }
        val picks = listOfNotNull(
            all.firstOrNull { it.look.breed == null && it.look.species.name == "CAT" },
            all.firstOrNull { it.look.breed?.kind?.name == "CAT" },
            all.firstOrNull { it.look.breed?.kind?.name == "DOG" },
            all.firstOrNull { it.look.breed?.kind?.name == "HAMSTER" },
            all.firstOrNull { it.look.species.name in setOf("BIRD", "DUCK", "PENGUIN", "CHICK", "OWL") },
        ).distinctBy { it.id }
        assertTrue(picks.size >= 4, "found ${picks.map { it.id }}")
        val cell = 220
        val levels = listOf(0f, 0.5f, 1f)
        val s = Surface.makeRasterN32Premul(cell * levels.size, cell * picks.size)
        val c = Canvas(s.canvas, s.width, s.height)
        s.canvas.clear(0xFFF6F3EE.toInt())
        for ((r, m) in picks.withIndex()) {
            val px = levels.map { t -> Portrait.snap(m, cell, cell, fill = 0.7f, at = 0.4f, talk = t, typeface = Fonts.fredoka) }
            px.forEachIndexed { k, b -> c.drawBitmap(b, (k * cell).toFloat(), (r * cell).toFloat(), null) }
            // the open mouth changes the face; shut it looks as it always did
            fun differ(a: android.graphics.Bitmap, b: android.graphics.Bitmap): Int {
                var n = 0
                for (y in 0 until cell step 2) for (x in 0 until cell step 2) if (a.getPixel(x, y) != b.getPixel(x, y)) n++
                return n
            }
            val open = differ(px[0], px[2])
            assertTrue(open > 20, "${m.id}: the mouth opens ($open pixels changed)")
        }
        File("build/screens").mkdirs()
        File("build/screens/talk-mouths.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }
}
