package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import app.thematic.character.CharacterRenderer
import app.thematic.character.Packs
import app.thematic.character.Pose
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** How long one character takes to draw, per pack member (software canvas, so relative numbers). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class RenderCostTest {
    @Test
    fun drawCostPerCharacter() {
        val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
        val r = CharacterRenderer()
        val bmp = Bitmap.createBitmap(220, 220, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pose = Pose()
        val rows = ArrayList<Pair<String, Double>>()
        val all = Packs.all.flatMap { it.members }
        // warm up every character, so the first ones measured aren't paying for the JIT
        repeat(3) { for ((i, m) in all.withIndex()) repeat(40) { k -> r.draw(c, m.look, pose, 110f, 190f, 90f, (i + k) * 0.016f) } }
        for (m in all) {
            val n = 300
            val t0 = System.nanoTime()
            for (i in 0 until n) {
                pose.reset(); pose.squash = 0.03f * (i % 7); pose.blink = if (i % 40 == 0) 1f else 0f
                r.draw(c, m.look, pose, 110f, 190f, 90f, i * 0.016f)
            }
            rows += "${m.id} (${m.look.species}, ${m.look.style})" to (System.nanoTime() - t0) / 1e6 / n
        }
        rows.sortByDescending { it.second }
        val avg = rows.map { it.second }.average()
        val txt = buildString {
            appendLine("average %.3f ms per character".format(avg))
            for ((k, v) in rows) appendLine("%.3f  %s".format(v, k))
        }
        File(dir, "render-cost.txt").writeText(txt)
        println(txt)
    }
}
