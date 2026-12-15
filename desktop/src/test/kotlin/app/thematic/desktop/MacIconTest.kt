package app.thematic.desktop

import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.engine.Portrait
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test

/** The app icon: Mochi on a flat cream tile, drawn by the same code as the floofs (build/icon/floofs-1024.png). */
class MacIconTest {
    @Test
    fun drawTheIcon() {
        val s = Surface.makeRasterN32Premul(1024, 1024)
        val c = s.canvas
        val p = Paint().also { it.isAntiAlias = true }
        // Apple's grid: an 824px tile in the middle of the 1024px canvas
        p.color = 0xFFFFF6EA.toInt()
        c.drawRRect(RRect.makeXYWH(100f, 100f, 824f, 824f, 186f), p)
        p.color = 0xFFF0E6DA.toInt(); p.mode = org.jetbrains.skia.PaintMode.STROKE; p.strokeWidth = 4f
        c.drawRRect(RRect.makeXYWH(102f, 102f, 820f, 820f, 184f), p)
        val mochi = Packs.byId("midnight")!!.members.first { it.name == "Mochi" }
        val face = Portrait.snap(mochi, 720, 720, fill = 0.72f, at = 0.4f, typeface = Fonts.fredoka)
        Canvas(c, 1024, 1024).drawBitmap(face, 128f, 160f, null)
        File("build/icon").mkdirs()
        File("build/icon/floofs-1024.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }
}
