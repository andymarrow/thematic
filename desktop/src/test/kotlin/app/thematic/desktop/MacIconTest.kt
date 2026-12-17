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

    /** Windows: no tile (Windows icons are the shape on a clear background), Mochi as big as the square allows. */
    @Test
    fun drawTheWindowsIcon() {
        val mochi = Packs.byId("midnight")!!.members.first { it.name == "Mochi" }
        val face = Portrait.snap(mochi, 512, 512, fill = 0.8f, at = 0.4f, typeface = Fonts.fredoka)
        val s = Surface.makeRasterN32Premul(512, 512)
        Canvas(s.canvas, 512, 512).drawBitmap(face, 0f, 0f, null)
        File("build/icon").mkdirs()
        File("build/icon/floofs-win-512.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }

    /**
     * The Windows installer's pictures (installer/windows/art, made into BMP files on the build machine): the tall
     * one beside the first and last pages, Mochi sitting at the bottom of the app's cream, and the small one at the
     * top of the page in between. Flat, no words. Two sizes each, for 100% and 200% screens.
     */
    @Test
    fun drawTheInstallerArt() {
        val mochi = Packs.byId("midnight")!!.members.first { it.name == "Mochi" }
        val dir = File("installer/windows/art").apply { mkdirs() }
        // drawn once and kept in the repository: delete them to draw them again
        if (File(dir, "wizard-328.png").exists()) return
        for (k in listOf(1, 2)) {
            val w = 164 * k; val h = 314 * k
            val s = Surface.makeRasterN32Premul(w, h)
            s.canvas.clear(0xFFFFF6EA.toInt())
            val face = Portrait.snap(mochi, w, w, fill = 0.72f, at = 0.42f, typeface = Fonts.fredoka)
            Canvas(s.canvas, w, h).drawBitmap(face, 0f, (h - w - 22 * k).toFloat(), null)
            File(dir, "wizard-$w.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
            val sw = 55 * k
            val small = Surface.makeRasterN32Premul(sw, sw)
            small.canvas.clear(0xFFFFFFFF.toInt())
            val head = Portrait.snap(mochi, sw, sw, fill = 0.86f, at = 0.42f, typeface = Fonts.fredoka)
            Canvas(small.canvas, sw, sw).drawBitmap(head, 0f, 0f, null)
            File(dir, "small-$sw.png").writeBytes(small.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
        }
    }
}
