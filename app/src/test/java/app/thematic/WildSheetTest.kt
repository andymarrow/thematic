package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.AnimalRenderer
import app.thematic.character.Eyes
import app.thematic.character.Mouth
import app.thematic.character.Pose
import app.thematic.character.Wild
import app.thematic.character.Wilds
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Every creature from the boxes, in each form and in the air, so the art can be judged by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class WildSheetTest {

    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private class Cell(val name: String, val form: Int, val gold: Boolean = false, val time: Float = 1.3f, val f: (Pose) -> Unit)

    private val cells = listOf(
        Cell("little", 0) { p -> p.blush = 0.8f },
        Cell("grown", 1) { p -> p.blush = 0.6f },
        Cell("mighty", 2) { p -> p.eyes = Eyes.HAPPY; p.mouth = Mouth.BIG },
        Cell("walk", 1) { p -> p.walk = 1.2f; p.walkAmt = 1f; p.lookX = 1f },
        Cell("wings up", 1) { p -> p.walkAmt = 1f; p.fly = 1f; p.flapAmt = 1f; p.flap = 0f; p.lookX = 1f },
        Cell("wings down", 1) { p -> p.walkAmt = 1f; p.fly = 1f; p.flapAmt = 1f; p.flap = 2.4f; p.lookX = 1f },
        Cell("glide", 2) { p -> p.walkAmt = 1f; p.fly = 1f; p.flapAmt = 0f; p.eyes = Eyes.HAPPY },
        Cell("hover", 1) { p -> p.fly = 1f; p.flapAmt = 1f; p.flap = 1f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.CAT },
        Cell("hang", 1) { p -> p.gripL = true; p.gLX = -0.2f; p.gLY = -1.05f; p.gripR = true; p.gRX = 0.2f; p.gRY = -1.05f; p.dangle = 1f },
        Cell("gift", 1, time = 2.0f) { p -> p.gift = 0.6f; p.eyes = Eyes.SPARKLE; p.mouth = Mouth.BIG },
        Cell("gold", 1, gold = true) { p -> p.blush = 0.6f },
    )

    private fun sheet(name: String, wilds: List<Wild>, cell: Int = 220) {
        val r = AnimalRenderer()
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 20f; color = 0xFF2B2235.toInt() }
        val bmp = Bitmap.createBitmap(cell * cells.size, cell * wilds.size + 30, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(0xFFF6F1EA.toInt())
        cells.forEachIndexed { i, cl -> c.drawText(cl.name, i * cell + 10f, 22f, label) }
        wilds.forEachIndexed { row, w ->
            cells.forEachIndexed { i, cl ->
                val m = Wilds.preview(w.id, cl.form, cl.gold)!!
                val p = Pose()
                cl.f(p)
                val y = 30f + row * cell + cell * 0.86f - (if (p.fly > 0f && p.walkAmt > 0.5f) cell * 0.12f else 0f)
                r.draw(c, m.look, m.look.breed!!, p, i * cell + cell / 2f, y, cell * 0.6f, cl.time, false)
            }
            c.drawText("${w.name} · ${w.tier.label}", 6f, 30f + row * cell + 20f, label)
        }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun renderWilds() {
        val all = Wilds.all
        sheet("wilds-common", all.filter { it.tier.rank == 0 })
        sheet("wilds-rare", all.filter { it.tier.rank == 1 })
        sheet("wilds-epic", all.filter { it.tier.rank >= 2 })
    }
}
