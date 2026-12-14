package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.BuildFlags
import app.thematic.core.Diag
import app.thematic.core.InstalledApps
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.PhoneEvent
import app.thematic.system.AnchorScanner
import app.thematic.system.Stage
import app.thematic.ui.MOCK_APPS
import app.thematic.ui.MockAppSource
import app.thematic.ui.MockPhone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Characters made as big as they go (and as small), one at a time on every spot and all at once:
 * nothing may break, everyone must stay on the screen, and nobody may end up wider than it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class GiantTest {
    private var stage: Stage? = null
    private var clock = 1_000_000_000L
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before fun strict() { BuildFlags.strict = true }
    @After fun tidy() {
        BuildFlags.strict = false
        stage?.stop(); stage = null
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun home(stage: Stage) {
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val w = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(w - 40 * dp, sb * 0.3f, w - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(w - 80 * dp, sb * 0.3f, w - 64 * dp, sb * 0.7f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(w - 60 * dp, sb * 0.3f, w - 46 * dp, sb * 0.7f)),
        )
        val icons = (0 until 16).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 300 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i:$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
    }

    private fun check(e: Engine, what: String, w: Float, h: Float) {
        for (p in e.pets) {
            assertTrue("$what: ${p.member.name} is nowhere (${p.x}, ${p.y}, size ${p.size})", p.x.isFinite() && p.y.isFinite() && p.size.isFinite() && p.size > 0f)
            if (p.mode == Mode.HIDDEN || p.mode == Mode.DRAG) continue
            assertTrue("$what: ${p.member.name} is wider than the screen (${p.bounds.width()} of $w)", p.bounds.width() <= w * 1.05f)
            assertTrue("$what: ${p.member.name} left the screen (x ${p.x} of $w, y ${p.y} of $h, ${p.mode})", p.x > -w * 0.6f && p.x < w * 1.6f && p.y > -h * 0.6f && p.y < h * 1.6f)
        }
    }

    private fun onPhone(name: String, slots: List<SquadSlot>, atHome: AtHome, seconds: Int) {
        Store.init(ctx)
        Store.update { it.copy(squad = slots, atHome = atHome, live = true, onboarded = true, scale = 1.7f) }
        val s = Stage(ctx, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        s.manualFrames = true
        stage = s
        s.start()
        home(s)
        val l = shadowOf(Looper.getMainLooper())
        val bmp = Bitmap.createBitmap(s.world.width.toInt() / 4, s.world.height.toInt() / 4, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val before = Diag.caught
        val e = s.engine
        for (frame in 0 until seconds * 60) {
            l.idleFor(Duration.ofMillis(16)); clock += 16_666_667L
            s.frameAt(clock)
            if (frame % 6 == 0) { val sc = cv.save(); cv.scale(0.25f, 0.25f); e.draw(cv); cv.restoreToCount(sc) }
            if (frame % 30 == 0) check(e, name, s.world.width, s.world.height)
            // poked, double-tapped, carried and flung, shaken, a notification: everything a day brings
            val big = e.pets.first()
            when (frame) {
                600 -> e.tap(big)
                900 -> e.doubleTap(big)
                1200 -> e.pickUp(big, big.x, big.y - big.size * 0.3f)
                1230 -> e.dragTo(big, s.world.width * 0.5f, s.world.height * 0.4f)
                1260 -> e.release(big, 900f, -400f)
                2000 -> e.onEvent(PhoneEvent.Shake)
                2600 -> e.onEvent(PhoneEvent.Notification("p1", "App 1", app.thematic.engine.AppCategory.of("p1")))
            }
        }
        assertEquals("$name: something broke along the way", before, Diag.caught)
        s.stop(); stage = null
        l.idle()
    }

    private val four = Packs.all.flatMap { it.members }.take(4)

    @Test fun oneGiantOnEverySpot() {
        for (spot in Spot.values()) {
            val slots = listOf(SquadSlot(four[0].id, spot, size = Engine.MAX_GROW)) + four.drop(1).map { SquadSlot(it.id, it.spot) }
            onPhone("giant on ${spot.name}", slots, AtHome.SPOTS, 60)
        }
    }

    @Test fun giantsAndTinyOnesRoamingTogether() {
        val sizes = floatArrayOf(Engine.MAX_GROW, Engine.MIN_GROW, 4f, 1f)
        onPhone("mixed sizes roaming", four.mapIndexed { i, m -> SquadSlot(m.id, m.spot, size = sizes[i]) }, AtHome.FREE, 240)
        onPhone("everyone huge", four.map { SquadSlot(it.id, Spot.ROAM, size = Engine.MAX_GROW) }, AtHome.FREE, 120)
        onPhone("everyone huge at their spots", four.map { SquadSlot(it.id, it.spot, size = Engine.MAX_GROW) }, AtHome.SPOTS, 120)
    }

    @Test fun inTheLittlePreviewPhones() {
        val apps = MockAppSource(InstalledApps.get(ctx))
        for ((w, h, strip) in listOf(Triple(1000f, 560f, true), Triple(700f, 1512f, false), Triple(300f, 648f, false))) {
            val mock = MockPhone(MOCK_APPS, apps)
            mock.strip = strip
            val e = Engine(mock.world, apps)
            mock.layout(w, h)
            e.setSizes(mapOf(four[0].id to Engine.MAX_GROW, four[1].id to 5f, four[2].id to Engine.MIN_GROW))
            e.setSquad(four.map { it to it.spot })
            val bmp = Bitmap.createBitmap(w.toInt(), h.toInt(), Bitmap.Config.ARGB_8888)
            val cv = Canvas(bmp)
            for (frame in 0 until 90 * 30) {
                e.step(1f / 30f)
                if (frame % 5 == 0) e.draw(cv)
                if (frame % 15 == 0) check(e, "preview ${w.toInt()}x${h.toInt()}", w, h)
                // the size slider being dragged: sizes change while everyone is out
                if (frame % 40 == 0) e.setSizes(mapOf(four[0].id to 0.5f + (frame % 400) / 400f * 9.5f, four[1].id to 5f, four[2].id to Engine.MIN_GROW))
            }
        }
    }

    @Test fun sizesAreRememberedTheOldWayToo() {
        val a = SquadSlot("x", Spot.ROAM); val b = SquadSlot("x", Spot.APPS, "com.app"); val c = SquadSlot("x", Spot.ROAM, null, 3.5f); val d = SquadSlot("x", Spot.APPS, "com.app", 0.5f)
        assertEquals("x@ROAM", Store.slotText(a))
        assertEquals("x@APPS@com.app", Store.slotText(b))
        assertEquals("x@ROAM@@3.5", Store.slotText(c))
        assertEquals("x@APPS@com.app@0.5", Store.slotText(d))
        for (slot in listOf(a, b, c, d)) assertEquals(slot, Store.slotOf(Store.slotText(slot)))
        // nonsense in the saved text never becomes a broken size
        assertEquals(1f, Store.slotOf("x@ROAM@@NaN")!!.size)
        assertEquals(Engine.MAX_GROW, Store.slotOf("x@ROAM@@999")!!.size)
        assertEquals(1f, Store.slotOf("x@ROAM@@big")!!.size)
    }
}
