package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import app.thematic.character.AnimalRenderer
import app.thematic.character.CharacterRenderer
import app.thematic.character.Eyes
import app.thematic.character.Member
import app.thematic.character.Mouth
import app.thematic.character.Packs
import app.thematic.character.Pose
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Story scenes for "every friend, on every screen": how we got from our first friend to Floofs.
 * Flat illustration, no gradients; every animal and floof is drawn by the app's own renderers.
 *   fire/     night, a campfire, Blue the husky asleep beside it        ("we made our first friend")
 *   window/   a sunny windowsill, Biscuit grooming and yawning          ("they moved into our homes")
 *   pocket/   a little pocket gadget, Byte the pixel cat on its screen  ("we carried them in our pockets")
 *   screens/  a desk of glowing, empty screens; Biscuit outside them    ("…and our friends got left behind")
 *   march/    the evolution of a friend: husky, cat, pixel cat, Mochi walk in and say hi (the end card)
 * 1080x1920, 30 fps, in shots.dir/film-evolution/<scene>/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EvolutionFilm {
    private val root = File(System.getProperty("shots.dir") ?: "build/shots", "film-evolution").also { it.deleteRecursively(); it.mkdirs() }
    private val r = CharacterRenderer()
    private val animals = AnimalRenderer()
    private val f = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val INK = 0xFF2B2235.toInt()
    private val CREAM = 0xFFF6EEE2.toInt()
    private val NIGHT = 0xFF241E33.toInt()

    private fun m(id: String): Member = Packs.member(id)!!

    private fun scene(name: String, secs: Float, draw: (Canvas, Float) -> Unit) {
        val dir = File(root, name).also { it.mkdirs() }
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        for (i in 0 until (secs * 30).toInt()) {
            draw(c, i / 30f)
            FileOutputStream(File(dir, "f%04d.png".format(i))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun paper(c: Canvas, col: Int) {
        c.drawColor(col)
        // a fine, fixed grain so flat colour reads as paper
        val rnd = Random(3); f.color = if (col == NIGHT) 0x10FFFFFF else 0x0C2B2235
        repeat(2600) { c.drawCircle(rnd.nextFloat() * 1080f, rnd.nextFloat() * 1920f, 1.2f, f) }
    }

    // ------------------------------------------------------------------ fire
    private fun flame(c: Canvas, x: Float, y: Float, w: Float, h: Float, col: Int) {
        val p = Path().apply {
            moveTo(x, y - h)
            cubicTo(x + w * 0.2f, y - h * 0.55f, x + w * 0.62f, y - h * 0.35f, x + w * 0.5f, y - h * 0.08f)
            cubicTo(x + w * 0.42f, y + h * 0.04f, x - w * 0.42f, y + h * 0.04f, x - w * 0.5f, y - h * 0.08f)
            cubicTo(x - w * 0.62f, y - h * 0.35f, x - w * 0.2f, y - h * 0.55f, x, y - h)
            close()
        }
        f.color = col; c.drawPath(p, f)
    }

    @Test
    fun film() {
        val blue = m("goodboys.blue"); val biscuit = m("catcafe.biscuit"); val byte = m("bits.byte"); val mochi = m("midnight.mochi")

        // ---------------------------------------------------------------- 1. the first friend
        val stars = List(46) { Triple(Random(it).nextFloat() * 1080f, Random(it + 99).nextFloat() * 1050f, Random(it + 7).nextFloat()) }
        val bluePose = Pose().apply { legsHidden = true; eyes = Eyes.CLOSED; blush = 0.4f; earDroop = 0.25f }
        scene("fire", 5.4f) { c, t ->
            paper(c, NIGHT)
            for ((x, y, k) in stars) { f.color = 0xFFF4E8C8.toInt(); f.alpha = (150 + 100 * sin(t * 2f + k * 20f)).toInt().coerceIn(40, 255); c.drawCircle(x, y, 2.2f + k * 2f, f) }
            f.alpha = 255
            // moon
            f.color = 0xFFF4E8C8.toInt(); c.drawCircle(820f, 330f, 70f, f); f.color = NIGHT; c.drawCircle(850f, 310f, 64f, f)
            // the hill and the ground
            f.color = 0xFF2F2843.toInt(); c.drawOval(RectF(-300f, 1180f, 1400f, 1900f), f)
            f.color = 0xFF1B1626.toInt(); c.drawRect(0f, 1420f, 1080f, 1920f, f)
            // warm light on the ground (one flat, see-through disc)
            f.color = 0x22F4C150; c.drawOval(RectF(80f, 1330f, 820f, 1530f), f)
            // logs
            f.color = 0xFF6B4A35.toInt()
            c.save(); c.rotate(-14f, 360f, 1420f); c.drawRoundRect(RectF(240f, 1396f, 480f, 1436f), 20f, 20f, f); c.restore()
            c.save(); c.rotate(14f, 360f, 1420f); c.drawRoundRect(RectF(240f, 1396f, 480f, 1436f), 20f, 20f, f); c.restore()
            // the fire, flickering
            val fl = { a: Float, b: Float -> 1f + 0.08f * sin(t * a) + 0.05f * sin(t * b) }
            flame(c, 360f, 1410f, 190f * fl(9f, 23f), 260f * fl(11f, 17f), 0xFFE0553D.toInt())
            flame(c, 362f, 1410f, 140f * fl(13f, 7f), 200f * fl(8f, 19f), 0xFFF08A4B.toInt())
            flame(c, 358f, 1410f, 80f * fl(10f, 29f), 120f * fl(15f, 5f), 0xFFF4C150.toInt())
            // sparks
            for (k in 0 until 7) {
                val ph = (t * 0.6f + k * 0.143f) % 1f
                f.color = 0xFFF4C150.toInt(); f.alpha = (255 * (1f - ph)).toInt()
                c.drawCircle(360f + sin(k * 7f + t * 3f) * 40f * ph, 1300f - ph * 420f, 5f * (1f - ph * 0.6f), f)
            }
            f.alpha = 255
            // Blue, asleep and breathing, warm on the fire side
            bluePose.squash = 0.04f * sin(t * 2.2f)
            r.draw(c, blue.look, bluePose, 690f, 1438f, 330f, t)
        }

        // ---------------------------------------------------------------- 2. they moved into our homes
        val bisPose = Pose().apply { blush = 0.6f }
        val breed = biscuit.look.breed!!
        scene("window", 5.4f) { c, t ->
            paper(c, CREAM)
            // the window
            f.color = 0xFFCFE6F2.toInt(); c.drawRect(180f, 330f, 900f, 1170f, f)
            f.color = 0xFFFFFFFF.toInt(); c.drawCircle(720f, 520f, 70f, f)       // a cloud's puff
            c.drawCircle(640f, 540f, 56f, f); c.drawCircle(790f, 545f, 50f, f); c.drawRect(600f, 540f, 840f, 590f, f)
            f.color = 0xFFF4C150.toInt(); c.drawCircle(330f, 470f, 64f, f)        // the sun
            s.color = INK; s.strokeWidth = 14f; c.drawRect(180f, 330f, 900f, 1170f, s)
            s.strokeWidth = 10f; c.drawLine(540f, 330f, 540f, 1170f, s); c.drawLine(180f, 750f, 900f, 750f, s)
            // sunlight on the wall: two flat, pale stripes
            f.color = 0x14F4C150
            c.drawPath(Path().apply { moveTo(180f, 1170f); lineTo(900f, 1170f); lineTo(1080f, 1760f); lineTo(360f, 1760f); close() }, f)
            // the sill
            f.color = 0xFFD9B48A.toInt(); c.drawRoundRect(RectF(130f, 1170f, 950f, 1222f), 14f, 14f, f)
            s.strokeWidth = 6f; c.drawRoundRect(RectF(130f, 1170f, 950f, 1222f), 14f, 14f, s)
            // a little pot plant
            f.color = 0xFFE8836B.toInt(); c.drawPath(Path().apply { moveTo(760f, 1172f); lineTo(870f, 1172f); lineTo(855f, 1070f); lineTo(775f, 1070f); close() }, f)
            f.color = 0xFF8FC46A.toInt()
            for (k in -1..1) { c.save(); c.rotate(k * 24f + sin(t * 1.3f + k) * 3f, 815f, 1070f); c.drawOval(RectF(795f, 950f, 835f, 1072f), f); c.restore() }
            // Biscuit: a groom, then a yawn, then the slow blink cats save for people they trust
            when {
                t < 0.05f -> animals.rehearse(bisPose, breed, AnimalRenderer.GROOM, 0f)
                t in 2.9f..2.94f -> animals.rehearse(bisPose, breed, AnimalRenderer.YAWN, 0f)
            }
            animals.draw(c, biscuit.look, breed, bisPose, 420f, 1172f, 400f, t, false)
        }

        // ---------------------------------------------------------------- 3. we carried them in our pockets
        val bytePose = Pose().apply { blush = 0.7f }
        scene("pocket", 5.4f) { c, t ->
            paper(c, CREAM)
            // a table top
            f.color = 0xFFEADBC6.toInt(); c.drawRect(0f, 1500f, 1080f, 1920f, f)
            s.color = INK; s.strokeWidth = 5f; c.drawLine(0f, 1500f, 1080f, 1500f, s)
            // the gadget: a rounded little console with a ring for your keys, three buttons and a tiny screen
            val dev = RectF(250f, 640f, 830f, 1500f)
            s.strokeWidth = 18f; c.drawCircle(540f, 600f, 60f, s)
            f.color = 0xFFB79CE0.toInt(); c.drawRoundRect(dev, 150f, 150f, f)
            s.strokeWidth = 8f; c.drawRoundRect(dev, 150f, 150f, s)
            val scr = RectF(330f, 770f, 750f, 1150f)
            f.color = 0xFFC9D8B6.toInt(); c.drawRoundRect(scr, 26f, 26f, f); c.drawRoundRect(scr, 26f, 26f, s)
            for (k in 0..2) { f.color = 0xFFF4C150.toInt(); c.drawCircle(420f + k * 120f, 1310f, 40f, f); c.drawCircle(420f + k * 120f, 1310f, 40f, s) }
            // Byte, hopping on the little screen
            val hop = abs(sin(t * PI.toFloat() * 1.2f))
            bytePose.lift = hop * 0.18f; bytePose.squash = if (hop < 0.12f) 0.18f else -0.05f
            bytePose.eyes = if ((t * 1.2f).toInt() % 3 == 2) Eyes.HAPPY else Eyes.OPEN
            c.save(); c.clipRect(scr)
            r.draw(c, byte.look, bytePose, 540f, 1110f, 220f, t)
            c.restore()
        }

        // ---------------------------------------------------------------- 4. screens everywhere, our friends left outside
        val sadPose = Pose().apply { eyes = Eyes.SAD; mouth = Mouth.FLAT; blush = 0.3f; earDroop = 0.5f }
        scene("screens", 5.4f) { c, t ->
            paper(c, CREAM)
            f.color = 0xFFEADBC6.toInt(); c.drawRect(0f, 1460f, 1080f, 1920f, f)
            s.color = INK; s.strokeWidth = 5f; c.drawLine(0f, 1460f, 1080f, 1460f, s)
            fun screen(rect: RectF, rad: Float, frame: Float) {
                f.color = 0xFF2B2235.toInt(); c.drawRoundRect(RectF(rect.left - frame, rect.top - frame, rect.right + frame, rect.bottom + frame), rad + frame, rad + frame, f)
                f.color = 0xFFDCEAF5.toInt(); c.drawRoundRect(rect, rad, rad, f)
                f.color = 0xFFC4D8EA.toInt()
                val h = rect.height() / 7f
                for (k in 1..4) c.drawRoundRect(RectF(rect.left + rect.width() * 0.12f, rect.top + h * k, rect.left + rect.width() * (0.4f + 0.12f * (k % 3)), rect.top + h * k + h * 0.45f), h * 0.2f, h * 0.2f, f)
            }
            // a monitor on a stand, a laptop, a tablet, a phone
            f.color = INK; c.drawRect(340f, 1180f, 420f, 1440f, f); c.drawRoundRect(RectF(270f, 1430f, 490f, 1462f), 10f, 10f, f)
            screen(RectF(110f, 620f, 650f, 1180f), 18f, 16f)
            screen(RectF(640f, 1080f, 980f, 1310f), 12f, 12f)
            f.color = INK; c.drawRoundRect(RectF(600f, 1322f, 1020f, 1350f), 10f, 10f, f)
            c.drawPath(Path().apply { moveTo(628f, 1322f); lineTo(992f, 1322f); lineTo(980f, 1310f); lineTo(640f, 1310f); close() }, f)
            screen(RectF(770f, 700f, 900f, 960f), 16f, 9f)
            // a blinking cursor on the big screen
            if ((t * 2f).toInt() % 2 == 0) { f.color = INK; c.drawRect(470f, 700f, 478f, 750f, f) }
            // Biscuit, outside the screens, looking up at them
            sadPose.lookX = -0.6f; sadPose.lookY = -0.6f
            animals.draw(c, biscuit.look, breed, sadPose, 190f, 1462f, 260f, t, false)
        }

        // ---------------------------------------------------------------- 5. the march: the evolution of a friend
        val cast = listOf(blue to 250f, biscuit to 240f, byte to 170f, mochi to 190f)
        val poses = cast.map { Pose().apply { blush = 0.7f } }
        scene("march", 10.5f) { c, t ->
            paper(c, CREAM)
            f.color = 0xFFEADBC6.toInt(); c.drawRect(0f, 1380f, 1080f, 1920f, f)
            s.color = INK; s.strokeWidth = 5f; c.drawLine(0f, 1380f, 1080f, 1380f, s)
            val walkFor = 4.0f
            for ((i, pair) in cast.withIndex()) {
                val (mem, size) = pair
                val p = poses[i]
                val endX = 150f + i * 235f
                val k = (t / walkFor).coerceIn(0f, 1f)
                val ease = 1f - (1f - k) * (1f - k)
                val x = -260f - (3 - i) * 210f + (endX + 260f + (3 - i) * 210f) * ease
                val walking = k < 1f
                p.walkAmt = if (walking) 1f else (p.walkAmt - 1f / 30f * 3f).coerceAtLeast(0f)
                p.walk = t * 9f + i
                p.lookX = if (walking) 1f else 0f
                p.facing = 1f
                if (!walking && t > walkFor + 0.5f) { p.eyes = Eyes.HAPPY; p.mouth = if (mem.look.breed != null) Mouth.CAT else Mouth.BIG; p.armR = if (t > walkFor + 0.9f) 150f + 20f * sin(t * 9f + i) else 18f }
                r.draw(c, mem.look, p, x, 1380f, size, t)
            }
        }
    }
}
