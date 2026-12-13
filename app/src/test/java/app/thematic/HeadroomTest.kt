package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import app.thematic.character.Outfits
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.World
import app.thematic.ui.Headroom
import app.thematic.ui.pinRow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Little scenes in the app clip to their own box, so every box needs room above the line the
 * characters stand on for the tallest of them: bunny ears, a wizard's hat, a Santa hat, arms up.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class HeadroomTest {

    private val density = 3f
    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    /** Highest pixel above the floor line, as a share of the character size, over a few seconds of life. */
    private fun tallest(memberId: String, outfit: app.thematic.character.Outfit?): Float {
        val m = Packs.member(memberId)!!
        val keep = Engine.dress
        Engine.dress = { Outfits.dress(it.look, outfit) }
        try {
            val e = Engine(World(), noIcons)
            e.setSquad(listOf(m to Spot.ROAM))
            val w = 240; val h = 360
            val sizeDp = 44f; val base = 300f
            e.pinRow(w * 3, h * 3, density, sizeDp, base * density)
            val bmp = Bitmap.createBitmap(w * 3, h * 3, Bitmap.Config.ARGB_8888)
            var top = Int.MAX_VALUE
            val acts = listOf(Act.IDLE, Act.WAVE, Act.LOVE, Act.SURPRISED, Act.GIGGLE)
            for ((k, a) in acts.withIndex()) {
                e.pets[0].setAct(a, 2f)
                repeat(40) { i ->
                    e.step(1f / 30f)
                    if (i % 8 == 7) {
                        bmp.eraseColor(0)
                        e.drawPet(Canvas(bmp), e.pets[0])
                        top = minOf(top, firstOpaqueRow(bmp))
                    }
                }
                if (k == 0) e.pets[0].think = 600f
            }
            return (base * density - top) / (sizeDp * density)
        } finally { Engine.dress = keep }
    }

    private fun firstOpaqueRow(b: Bitmap): Int {
        val row = IntArray(b.width)
        for (y in 0 until b.height) {
            b.getPixels(row, 0, b.width, 0, y, b.width, 1)
            if (row.any { (it ushr 24) > 40 }) return y
        }
        return Int.MAX_VALUE
    }

    @Test
    fun everyoneFitsUnderTheCeiling() {
        val hats = listOf<app.thematic.character.Outfit?>(null) + Outfits.all.filter { it.hat != null }
        var worst = 0f; var who = ""
        for (pack in Packs.all) for (m in pack.members) {
            // plain, plus the tallest hats on the tallest of each pack
            val fits = if (m === pack.members.first()) hats else listOf(null)
            for (o in fits) {
                val r = tallest(m.id, o)
                if (r > worst) { worst = r; who = "${m.id} in ${o?.id ?: "plain"}" }
            }
        }
        println("HEADROOM tallest ${"%.2f".format(worst)}× size: $who (app allows ${Headroom.RATIO}×)")
        assertTrue("$who stands ${"%.2f".format(worst)}× their size tall; previews leave ${Headroom.RATIO}×", worst <= Headroom.RATIO)
    }
}
