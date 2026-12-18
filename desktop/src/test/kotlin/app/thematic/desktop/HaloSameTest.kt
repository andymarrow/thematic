package app.thematic.desktop

import app.thematic.character.ArtStyle
import app.thematic.character.Hat
import app.thematic.character.Species
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The sticker outline skips the insides of solid pieces (they're painted over later): every floof must look the
 * same, pixel for pixel give or take rounding, with and without that saving, at phone and desktop sizes.
 */
class HaloSameTest {
    @Test
    fun samePictures() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeWin.desk()
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad())
        val dt = 1f / 60f
        repeat(120) { life.update(d, dt); life.frame(dt) }
        val engine = life.engine
        val r = engine.renderer
        val hats = listOf(Hat.NONE, Hat.ANTLERS, Hat.SANTA, Hat.CROWN, Hat.PARTY)
        val species = Species.entries.filter { it != Species.GHOST }
        var worst = 0; var differing = 0L; var checked = 0
        for ((n, sp) in species.withIndex()) for (size in listOf(28f, 64f, 140f)) {
            val p = engine.pets[n % engine.pets.size]
            val keep = p.look; val keepSize = p.size
            p.size = size
            p.look = keep.copy(species = sp, breed = null, style = ArtStyle.STICKER, hat = hats[n % hats.size])
            val a = Surface.makeRasterN32Premul(400, 400); val b = Surface.makeRasterN32Premul(400, 400)
            for ((s, solid) in listOf(a to false, b to true)) {
                r.solid = solid
                val c = s.canvas
                c.clear(0)
                c.save(); c.translate(200f - p.x, 300f - p.y)
                c.scale(1f, 1f)
                engine.drawPet(android.graphics.Canvas(c, 400, 400), p)
                c.restore()
            }
            r.solid = true
            p.look = keep; p.size = keepSize
            val pa = a.makeImageSnapshot().peekPixels()!!.buffer.bytes
            val pb = b.makeImageSnapshot().peekPixels()!!.buffer.bytes
            for (i in pa.indices) {
                val dd = kotlin.math.abs((pa[i].toInt() and 0xff) - (pb[i].toInt() and 0xff))
                if (dd > 2) differing++
                if (dd > worst) worst = dd
            }
            checked++
        }
        println("HALO $checked pictures: worst channel difference $worst, bytes off by more than 2: $differing")
        assertTrue(worst <= 8 && differing < 200, "the outline looks different: worst $worst, $differing bytes")
    }
}
