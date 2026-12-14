package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Engine
import app.thematic.engine.World
import app.thematic.ui.pinRow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * The app left open on the pack gallery for hours: the little scenes in the cards must look as
 * calm at the end as they did at the start (no faces flicking every frame).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PreviewLongRunTest {
    private val density = 3f
    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    /** The same set-up as a pack card's scene (see rememberPinnedEngine). */
    private fun card(packId: String): Engine = Engine(World(), noIcons).apply {
        val ms = Packs.byId(packId)!!.members
        setSquad(ms.map { it to Spot.ROAM })
        pinSize = 1f
        pins = emptyList()
        config = Engine.Config(scale = 1f)
        pets.forEachIndexed { i, p -> p.hunger = 90f; p.joy = 80f; p.think = 0.6f + i * 0.9f }
        pinRow(170 * 3, 90 * 3, density, 34f, 84f * density)
    }

    private fun frame(e: Engine, bmp: Bitmap): IntArray {
        bmp.eraseColor(0xFFFFFFFF.toInt())
        e.draw(Canvas(bmp))
        val px = IntArray(bmp.width * bmp.height)
        bmp.getPixels(px, 0, bmp.width, 0, 0, bmp.width, bmp.height)
        return px
    }

    private fun diff(a: IntArray, b: IntArray): Int {
        var n = 0
        for (i in a.indices) {
            val x = a[i]; val y = b[i]
            if (abs((x shr 16 and 255) - (y shr 16 and 255)) + abs((x shr 8 and 255) - (y shr 8 and 255)) + abs((x and 255) - (y and 255)) > 60) n++
        }
        return n
    }

    /** Pixels that change a lot from one frame to the next, averaged over 3 seconds at 30 fps. */
    private fun churn(e: Engine, bmp: Bitmap, label: String, save: String? = null): Float {
        var prev = frame(e, bmp)
        var sum = 0L
        val strip = if (save != null) Bitmap.createBitmap(bmp.width, bmp.height * 6, Bitmap.Config.ARGB_8888) else null
        for (i in 0 until 90) {
            e.step(1f / 30f)
            val cur = frame(e, bmp)
            sum += diff(prev, cur)
            prev = cur
            if (strip != null && i < 6) Canvas(strip).drawBitmap(bmp, 0f, (i * bmp.height).toFloat(), null)
        }
        if (strip != null) {
            val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
            FileOutputStream(File(dir, "$save.png")).use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val c = sum / 90f
        println("PREVIEW $label churn=${c.toInt()} px/frame  acts=${e.pets.map { "${it.member.name}:${it.act}/${it.mode}" }}")
        return c
    }

    @Test
    fun calmAfterHoursOnTheGallery() {
        val bmp = Bitmap.createBitmap(170 * 3, 90 * 3, Bitmap.Config.ARGB_8888)
        for (pack in listOf("blocks", "hoops")) {
            val e = card(pack)
            repeat(30 * 20) { e.step(1f / 30f) }
            // the middle of five looks, ten seconds apart: one lively moment (a jump, a dance) isn't "busier after hours"
            fun typical(label: String, save: String?): Float =
                (0 until 5).map { k -> churn(e, bmp, "$label #$k", if (k == 0) save else null).also { repeat(30 * 10) { e.step(1f / 30f) } } }.sorted()[2]
            val start = typical("$pack start", "preview-$pack-start")
            var worst = 0f
            for (hour in 1..4) {
                repeat(30 * 3600 - 90 * 5 - 300 * 5) { e.step(1f / 30f) }
                val c = typical("$pack after ${hour}h", if (hour == 4) "preview-$pack-4h" else null)
                worst = maxOf(worst, c)
            }
            // a scene that starts out quiet may well have someone dancing later (a dance alone is a few
            // thousand pixels a frame); what must never happen is a scene getting jittery: far over that
            assertTrue("$pack: as calm after hours as at the start (start $start, worst $worst px/frame)", worst < maxOf(start * 2.5f + 400f, 4500f))
        }
    }
}
