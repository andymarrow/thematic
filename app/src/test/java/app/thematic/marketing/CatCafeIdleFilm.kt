package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import app.thematic.character.AnimalRenderer
import app.thematic.character.Eyes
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

/**
 * Marketing film: the four Cat Café cats sitting together, doing their idle moments on cue.
 * Writes transparent 1080x1920 frames (30 fps) to shots.dir/film-catcafe/; marketing/catcafe.py
 * adds the paper, captions and encodes the mp4.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CatCafeIdleFilm {
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "film-catcafe").also { it.deleteRecursively(); it.mkdirs() }

    @Test
    fun film() {
        val fps = 30
        val secs = 10f
        val r = AnimalRenderer()
        val cats = listOf("biscuit", "socks", "patches", "pepper").map { Packs.member("catcafe.$it")!! }
        val poses = cats.map { Pose().apply { blush = 0.6f } }
        // 2 x 2, kept left of the right-hand button column; feet on two shelves
        val spots = listOf(310f to 1060f, 720f to 1060f, 310f to 1500f, 720f to 1500f)
        val size = 300f
        // cues: who does what, when
        val cues = listOf(
            Triple(0.2f, 0, AnimalRenderer.YAWN),
            Triple(1.4f, 1, AnimalRenderer.TILT),
            Triple(2.4f, 2, AnimalRenderer.GROOM),
            Triple(3.9f, 3, AnimalRenderer.TILT),
            Triple(5.2f, 1, AnimalRenderer.GROOM),
            Triple(5.6f, 3, AnimalRenderer.YAWN),
        )
        val done = BooleanArray(cues.size)
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val n = (fps * secs).toInt()
        for (f in 0 until n) {
            val t = f / fps.toFloat()
            for ((i, cue) in cues.withIndex()) if (!done[i] && t >= cue.first) {
                r.rehearse(poses[cue.second], cats[cue.second].look.breed!!, cue.third, 0f)
                done[i] = true
            }
            // the finale: Biscuit holds up a sign, everyone beams
            val hi = t >= 7.2f
            for ((i, p) in poses.withIndex()) {
                p.eyes = if (hi) Eyes.HAPPY else Eyes.OPEN
                p.mouth = if (hi) Mouth.CAT else Mouth.SMILE
                p.blush = if (hi) 1f else 0.6f
                if (i == 0) {
                    p.prop = if (hi) Prop.SIGN else Prop.NONE
                    p.propText = if (hi) "hi!" else null
                    p.holding = hi
                    p.armL = if (hi) -72f else 18f; p.armR = if (hi) -72f else 18f
                }
            }
            c.drawColor(Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
            for ((i, m) in cats.withIndex()) {
                val (x, y) = spots[i]
                r.draw(c, m.look, m.look.breed!!, poses[i], x, y, size, t, false)
            }
            FileOutputStream(File(out, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
