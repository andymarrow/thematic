package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeUp
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.CareState
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Screenshots of the care tab and a character's care page, in every mode. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class CareShotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val day = 86_400_000L

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "care-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 }
    }

    private fun click(text: String) {
        rule.onAllNodesWithText(text, substring = true, ignoreCase = true).onFirst().performClick()
    }

    private fun tap(text: String) {
        rule.onAllNodesWithText(text, substring = false, ignoreCase = true).onFirst().performClick()
    }

    /** Scroll by touch (an animated scroll never settles while the clock is paused) until [text] is near the top. */
    private fun bringUp(text: String) {
        for (i in 0 until 14) {
            // positionInRoot isn't clipped: bounds of something off-screen read as 0
            val top = rule.onAllNodesWithText(text).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
            if (top != null && top < rule.activity.window.decorView.height * 0.22f) break
            rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.35f, durationMillis = 400) }
            advance(900)
        }
        advance(800)
    }

    private fun member(name: String) = Packs.all.flatMap { it.members }.first { it.name == name }

    /** A squad with a story: one hungry, one grubby and round, one bored, one doing great. */
    private fun seed() {
        Store.init(rule.activity)
        Care.resetForTests()
        val now = System.currentTimeMillis()
        // five care days in a row, with one saved by a freeze
        for (k in 12 downTo 4) { Care.clock = { now - k * day }; Care.markCareDay() }
        Care.clock = { now - 2 * day }; Care.markCareDay()
        Care.clock = { now - 1 * day }; Care.markCareDay()
        Care.clock = { now }
        val squad = listOf("Mochi", "Peachy", "Puff", "Cocoa").map(::member)
        Store.update { it.copy(onboarded = true, themePicked = true, live = true, squad = squad.map { m -> SquadSlot(m.id, m.spot) }) }
        val born = now - 9 * day
        Care.setForTests(squad[0].id, CareState(food = 22f, clean = 84f, fun_ = 70f, weight = 10f, xp = 64, at = now, born = born,
            memories = mapOf("first_snack" to now - 8 * day, "charge" to now - 5 * day, "tumble" to now - 2 * day, "delivery" to now - 1 * day),
            counts = mapOf("feeds" to 23, "washes" to 6, "workouts" to 1)))
        Care.setForTests(squad[1].id, CareState(food = 92f, clean = 18f, fun_ = 55f, weight = 48f, xp = 150, at = now, born = born,
            memories = mapOf("first_snack" to now - 7 * day, "chubby" to now - day), counts = mapOf("feeds" to 31, "washes" to 2)))
        Care.setForTests(squad[2].id, CareState(food = 70f, clean = 66f, fun_ = 28f, weight = 14f, xp = 30, at = now, born = born))
        Care.setForTests(squad[3].id, CareState(food = 80f, clean = 95f, fun_ = 88f, weight = 8f, xp = 320, at = now, born = born))
    }

    @Test
    fun careFlow() {
        seed()
        Store.update { it.copy(theme = "sweet") }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        rule.onAllNodesWithContentDescription("Care").onFirst().performClick()
        advance(2500)
        shot("01-overview")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(5)
        advance(1500)
        shot("02-overview-squad")

        // Mochi: hungry → feed
        tap("Mochi")
        advance(2500)
        shot("03-detail-food")
        tap("Fish")
        advance(700)
        shot("04-feed-xp")
        advance(2600)

        // Peachy: grubby and round
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1200)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(5)
        advance(800)
        tap("Peachy")
        advance(2500)
        shot("05-detail-grubby")
        tap("Bath")
        advance(1200)
        shot("06-bath-start")
        // scrub across the body (stage centre is ~ (196dp, 250dp) from the top of the page)
        val d = rule.activity.resources.displayMetrics.density
        repeat(14) { i ->
            rule.onRoot().performTouchInput {
                val y = (232f + (i % 4) * 10f) * d
                down(Offset(150f * d, y))
                repeat(8) { k -> moveTo(Offset((150f + (k + 1) * 12f) * d, y + (k % 2) * 6f * d)) }
                repeat(8) { k -> moveTo(Offset((246f - (k + 1) * 12f) * d, y - (k % 2) * 6f * d)) }
                up()
            }
            advance(120)
            if (i == 6) shot("07-bath-scrubbing")
        }
        advance(400)
        shot("08-bath-soapy")
        tap("Rinse")
        advance(900)
        shot("09-bath-rinse")
        advance(2600)
        shot("10-memory-unlocked")
        tap("Keep it")
        advance(800)
        tap("Workout")
        advance(1200)
        repeat(4) { tap("Jump!"); advance(520) }
        advance(100)
        shot("11-workout")
        rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom - 40f, endY = top + 40f, durationMillis = 300) }
        advance(2500)
        shot("12-memories")
        rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom - 40f, endY = top + 40f, durationMillis = 300) }
        advance(1500)
        shot("13-about")
    }

    /** A character's personality, their friends in the squad and what they got up to together. */
    @Test
    fun friends() {
        seed()
        Store.update { it.copy(theme = "sweet", atHome = app.thematic.engine.AtHome.FREE) }
        val (mochi, peachy, puff, cocoa) = listOf("Mochi", "Peachy", "Puff", "Cocoa").map(::member)
        val now = System.currentTimeMillis()
        val start = { a: app.thematic.character.Member, b: app.thematic.character.Member -> app.thematic.engine.Social.spark(a.personality, b.personality) }
        fun did(a: app.thematic.character.Member, b: app.thematic.character.Member, k: app.thematic.engine.Together, text: String, ago: Long, good: Boolean = true) =
            Care.together(a, b, k, text, good, start(a, b), now - ago)
        repeat(6) { did(mochi, peachy, app.thematic.engine.Together.HUG, "Mochi and Peachy had a big hug", (40 - it) * 3_600_000L) }
        did(mochi, peachy, app.thematic.engine.Together.COOK, "Peachy cooked soup for Mochi. Mochi loved it!", 26 * 60_000L)
        repeat(3) { did(mochi, puff, app.thematic.engine.Together.SCUFFLE, "Mochi and Puff had a play fight… then made up", (30 - it) * 3_600_000L) }
        did(mochi, puff, app.thematic.engine.Together.FOOTBALL, "Mochi beat Puff 2–1 at football", 2 * 3_600_000L)
        did(cocoa, mochi, app.thematic.engine.Together.COFFEE, "Cocoa made coffee for Mochi ☕", 4 * 60_000L)
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        Store.openRoute.value = "care/${mochi.id}"
        advance(2500)
        bringUp("Their story")
        rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipe(Offset(centerX, bottom * 0.3f), Offset(centerX, bottom * 0.62f), 900) }
        advance(1200)
        shot("12-story")
        bringUp("Friends & rivals")
        shot("12b-ties")
        bringUp("Personality & friends")
        // back down a little so the whole trait card shows
        rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipe(Offset(centerX, bottom * 0.3f), Offset(centerX, bottom * 0.42f), 700) }
        advance(1200)
        shot("14-friends")
        bringUp("Lately")
        shot("15-lately")
    }

    /** The care tab and a care page in every theme. */
    @Test
    fun careThemes() {
        seed()
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1200)
        for (t in listOf("arcade", "street", "paper", "sweet")) {
            Store.update { it.copy(theme = t) }
            advance(300)
            rule.onAllNodesWithContentDescription("Care").onFirst().performClick()
            advance(2000)
            shot("t-$t-1-overview")
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(5)
            advance(800)
            tap("Peachy")
            advance(2200)
            shot("t-$t-2-detail")
            rule.activity.onBackPressedDispatcher.onBackPressed()
            advance(1200)
            rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(0)
            advance(400)
        }
    }

    /** The home-screen widget, inflated from its RemoteViews, on a wallpaper, light and dark. */
    @Test
    fun widget() {
        seed()
        val ctx = rule.activity
        val dm = ctx.resources.displayMetrics
        val outs = ArrayList<Bitmap>()
        for ((theme, wall) in listOf("sweet" to intArrayOf(0xFF8EC5FF.toInt(), 0xFFF7B7D2.toInt()), "street" to intArrayOf(0xFF1D2B3A.toInt(), 0xFF4B3B6B.toInt()))) {
            Store.update { it.copy(theme = theme) }
            val rv = app.thematic.system.SquadWidget.views(ctx)
            val parent = android.widget.FrameLayout(ctx)
            val v = rv.apply(ctx, parent)
            val w = (340 * dm.density).toInt(); val h = (176 * dm.density).toInt()
            v.measure(android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY), android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, h)
            val pad = (26 * dm.density).toInt()
            val out = Bitmap.createBitmap(w + pad * 2, h + pad * 2, Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(out)
            val paint = android.graphics.Paint().apply {
                shader = android.graphics.LinearGradient(0f, 0f, out.width.toFloat(), out.height.toFloat(), wall[0], wall[1], android.graphics.Shader.TileMode.CLAMP)
            }
            c.drawRect(0f, 0f, out.width.toFloat(), out.height.toFloat(), paint)
            c.translate(pad.toFloat(), pad.toFloat())
            v.draw(c)
            outs += out
        }
        val all = Bitmap.createBitmap(outs[0].width, outs.sumOf { it.height }, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(all)
        var y = 0f
        outs.forEach { c.drawBitmap(it, 0f, y, null); y += it.height }
        val small = Bitmap.createScaledBitmap(all, all.width / 2, all.height / 2, true)
        FileOutputStream(File(dir, "care-widget.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
