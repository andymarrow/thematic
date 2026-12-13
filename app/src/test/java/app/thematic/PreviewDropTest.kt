package app.thematic

import android.graphics.Bitmap
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.World
import app.thematic.ui.MOCK_APPS
import app.thematic.ui.MockPhone
import app.thematic.ui.pinRow
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Pick a character up in a little scene (a pack card, the care room, the squad's phone), fling it
 * about and let go: it has to make its own way back to its spot at its normal size, every time.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PreviewDropTest {
    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    private fun pinned(w: Int, h: Int, sizeDp: Float, baseline: Float, members: Int): Engine {
        val e = Engine(World(), noIcons)
        val pack = Packs.byId("midnight")!!
        e.setSquad(pack.members.take(members).map { it to Spot.ROAM })
        e.pinSize = 1f; e.pins = emptyList(); e.config = Engine.Config(scale = 1f)
        e.pinRow(w, h, 2.75f, sizeDp, baseline)
        return e
    }

    private fun run(e: Engine, s: Float) { var t = 0f; while (t < s) { e.step(1f / 30f); t += 1f / 30f } }

    private fun throwAround(e: Engine, label: String, dp: Float) {
        run(e, 3f)
        for ((i, p) in e.pets.withIndex()) {
            val homeX = p.homeX; val homeY = p.homeY; val size = p.homeSize
            for ((tx, ty, vx, vy) in listOf(
                floatArrayOf(e.world.width * 0.05f, e.world.height * 0.1f, 0f, 0f),
                floatArrayOf(e.world.width * 0.95f, e.world.height * 0.5f, -2500f, -1800f),
                floatArrayOf(e.world.width * 0.5f, 2f, 3000f, 2500f),
                floatArrayOf(-40f, e.world.height + 40f, 0f, 0f),
            ).map { it.toList() }) {
                e.pickUp(p, p.x, p.y - p.size * 0.5f)
                repeat(12) { k -> e.dragTo(p, p.x + (tx - p.x) * (k + 1) / 12f, p.y + (ty - p.y) * (k + 1) / 12f); e.step(1f / 60f) }
                e.release(p, vx, vy)
                var minSize = Float.MAX_VALUE
                var t = 0f
                while (t < 14f) { e.step(1f / 30f); t += 1f / 30f; if (p.mode != Mode.DRAG) minSize = minOf(minSize, p.size) }
                val where = "$label ${p.member.name} dropped at (${tx.toInt()},${ty.toInt()})"
                assertTrue("$where: never came home (${p.mode}, ${(hypot(p.x - homeX, p.y - homeY) / dp).toInt()}dp away, travel=${p.travel})",
                    p.mode == Mode.PERCH && hypot(p.x - homeX, p.y - homeY) < 6f * dp)
                assertTrue("$where: still holding a balloon", p.balloon < 0.05f)
                assertTrue("$where: came back at ${(p.size / size * 100).toInt()}% size", abs(p.size - size) < size * 0.05f)
                assertTrue("$where: shrank to ${(minSize / size * 100).toInt()}% on the way", minSize > size * 0.85f)
            }
            if (i >= 1) break
        }
    }

    @Test fun careRoom() = throwAround(pinned(1078, 852, 112f, 852 * 0.84f, 1), "care room", 2.75f)

    @Test fun packCard() = throwAround(pinned(450, 330, 34f, 300f, 4), "pack card", 2.75f)

    @Test fun squadTile() = throwAround(pinned(470, 300, 54f, 300f - 12f * 2.75f, 1), "squad tile", 2.75f)

    @Test
    fun squadPhone() {
        val mock = MockPhone(MOCK_APPS, noIcons)
        mock.strip = true
        val e = Engine(mock.world, noIcons)
        e.setSquad(Packs.byId("midnight")!!.members.map { it to it.spot })
        mock.layout(1078f, 535f)
        // the strip phone keeps the real overlay's rules, so only check they all get back and keep their size
        run(e, 3f)
        for (p in e.pets) {
            val size = p.homeSize
            e.pickUp(p, p.x, p.y)
            repeat(10) { k -> e.dragTo(p, 540f, 300f + k * 10f); e.step(1f / 60f) }
            e.release(p, 0f, 0f)
            // dropped onto a friend they may stop for a chat, or wander over to visit one, first (and
            // once home they may set off again later): within two minutes they must get home
            var t = 0f
            fun home() = hypot(p.x - p.homeX, p.y - p.homeY) < 6f * mock.world.dp && p.balloon < 0.05f
            fun settled() = abs(p.size - p.homeSize) < p.homeSize * 0.08f
            while (t < 120f && !(home() && settled())) { run(e, 0.5f); t += 0.5f }
            assertTrue("squad phone ${p.member.name}: never came home (${p.mode}, ${hypot(p.x - p.homeX, p.y - p.homeY).toInt()}px away, travel=${p.travel}, balloon=${p.balloon})", home())
            assertTrue("squad phone ${p.member.name}: came back at ${(p.size / size * 100).toInt()}% size", settled())
        }
    }
}
