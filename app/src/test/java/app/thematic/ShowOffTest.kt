package app.thematic

import android.graphics.RectF
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.mall.Closet
import app.thematic.system.AnchorScanner
import app.thematic.system.Stage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/** On the phone's home screen, the moves they learned in the Mall come out now and then, and always end. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class ShowOffTest {
    private var stage: Stage? = null
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After fun tidy() {
        stage?.stop(); stage = null
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun learnedMovesShowOnTheHomeScreen() {
        Store.init(ctx)
        val gang = Packs.byId("midnight")!!.members.take(4)
        Store.update { it.copy(squad = gang.map { m -> SquadSlot(m.id, m.spot) }, live = true, onboarded = true) }
        // free dances only (no pass in this test), so every show-off is a move of its own
        for (m in app.thematic.mall.Catalog.moves.filter { it.id != "wiggle" && it.id != "bow" }) Closet.teach(m.id, false)
        Closet.teach("wiggle", true); Closet.teach("bow", true)
        val s = Stage(ctx, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        s.manualFrames = true
        stage = s
        s.start()
        val dp = s.world.dp
        val sb = s.profile.statusBarPx.toFloat()
        val w = s.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(w - 40 * dp, sb * 0.3f, w - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(w - 80 * dp, sb * 0.3f, w - 64 * dp, sb * 0.7f)),
        )
        val icons = (0 until 12).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 300 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i:$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        s.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
        val l = shadowOf(Looper.getMainLooper())
        var clock = 1_000_000_000L
        var moves = 0
        var longest = 0f
        val inMove = FloatArray(s.engine.pets.size)
        val wasMoving = BooleanArray(s.engine.pets.size)
        for (frame in 0 until 330 * 60) {
            l.idleFor(Duration.ofMillis(16)); clock += 16_666_667L
            s.frameAt(clock)
            s.engine.pets.forEachIndexed { i, p ->
                val moving = p.act == Act.MOVE
                if (moving && !wasMoving[i]) { moves++; println("${frame / 60}s: ${p.member.name} shows off ${p.moveId}") }
                inMove[i] = if (moving) inMove[i] + 1f / 60f else 0f
                longest = maxOf(longest, inMove[i])
                wasMoving[i] = moving
            }
        }
        println("moves shown: $moves, longest ${"%.1f".format(longest)}s")
        assertTrue("a learned move came out in five and a half minutes", moves >= 1)
        assertTrue("every move ends (longest ${longest}s)", longest < 12f)

    }
}
