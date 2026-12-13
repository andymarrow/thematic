package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.CareState
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Together
import app.thematic.ui.App
import app.thematic.ui.Soul
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** The soul floof quiz and every way into a share card, walked through and photographed. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class ShareUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val day = 86_400_000L

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "shareui-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Frames, with a little real time for pictures drawn off the main thread to arrive. */
    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16; if (left % 160 == 0L) Thread.sleep(8) }
    }

    private fun tag(t: String) = rule.onAllNodes(hasTestTag(t)).onFirst()

    /** Close the share sheet and check it's gone. */
    private fun close() {
        tag("share-close").performClick()
        advance(600); rule.waitForIdle(); advance(400)
        assertTrue("the sheet closes", rule.onAllNodes(hasTestTag("share-sheet")).fetchSemanticsNodes().isEmpty())
    }

    private fun member(id: String) = Packs.member(id)!!

    private fun seed() {
        Store.init(rule.activity)
        Care.resetForTests()
        val now = System.currentTimeMillis()
        for (k in 9 downTo 1) { Care.clock = { now - k * day }; Care.markCareDay() }
        Care.clock = { now }
        Care.markCareDay()
        val squad = listOf("catcafe.biscuit", "catcafe.socks", "chillclub.momo").map(::member)
        Store.update { it.copy(onboarded = true, themePicked = true, live = true, theme = "sweet", squad = squad.map { m -> SquadSlot(m.id, m.spot) }) }
        val born = now - 23 * day
        Care.setForTests(squad[0].id, CareState(food = 80f, clean = 90f, fun_ = 80f, weight = 12f, xp = 260, at = now, born = born,
            memories = mapOf("first_snack" to now - 8 * day, "playtime" to now - 2 * day)))
        Care.together(squad[0], squad[1], Together.SCUFFLE, "Biscuit and Socks had a play fight… then made up", good = true, start = 60, now = now - 3_600_000L)
        Care.together(squad[0], squad[2], Together.NAP, "Biscuit and Momo napped in a heap", good = true, start = 60, now = now - 600_000L)
    }

    @Test
    fun soulQuizMatchesAreStableAndVaried() {
        val seen = HashSet<String>()
        val all = Soul.questions.map { it.answers.indices.toList() }
        // every single-answer-repeated run, plus a spread of mixes
        for (i in 0 until 4) seen += Soul.match(List(5) { i }).id
        for (a in 0 until 4) for (b in 0 until 4) for (c in 0 until 4) seen += Soul.match(listOf(a, b, c, (a + b) % 4, (b + c) % 4)).id
        assertTrue("quiz lands on lots of different floofs (got ${seen.size})", seen.size >= 12)
        assertEquals(Soul.match(listOf(0, 1, 2, 3, 0)).id, Soul.match(listOf(0, 1, 2, 3, 0)).id)
        assertTrue(all.size == 5)
    }

    @Test
    fun shareFlow() {
        seed()
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
        shot("01-packs-banner")

        // the quiz
        tag("soul-banner").performClick()
        advance(1200)
        shot("02-quiz-q1")
        val picks = listOf(0, 1, 0, 0, 0)
        picks.forEachIndexed { q, i ->
            tag("soul-$q-$i").performClick()
            advance(700)
            if (q == 2) shot("03-quiz-q4")
        }
        // the card is drawn off the main thread, then turns over
        repeat(6) { advance(800); rule.waitForIdle() }
        shot("04-quiz-result")
        tag("soul-share").performClick()
        advance(1200); rule.waitForIdle(); advance(2500)
        tag("share-sheet").assertIsDisplayed()
        shot("05-share-soul")
        rule.onAllNodesWithText("Post").onFirst().performClick()
        advance(4000)
        shot("06-share-soul-post")
        close()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1500); rule.waitForIdle(); advance(500)

        // a character's own card, from their page
        rule.onAllNodesWithContentDescription("Care").onFirst().performClick()
        advance(2000)
        shot("07-care-tab")
        tag("share-streak").performClick()
        advance(2500)
        shot("08-share-streak")
        close()
        rule.onAllNodesWithText("Biscuit").onFirst().performClick()
        advance(2500)
        shot("09-care-page")
        tag("share").performClick()
        advance(2500)
        shot("10-share-character")
        close()

        // a moment from "Lately"
        for (k in 0 until 14) {
            val y = rule.onAllNodesWithText("Lately").fetchSemanticsNodes().firstOrNull()?.positionInRoot?.y
            if (y != null && y < rule.activity.window.decorView.height * 0.3f) break
            rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.75f, endY = bottom * 0.35f, durationMillis = 400) }
            advance(900)
        }
        advance(800)
        shot("11-lately")
        rule.onAllNodesWithText("had a play fight", substring = true).onFirst().performClick()
        advance(1200); rule.waitForIdle(); advance(3000)
        shot("12-share-moment")
        close()
    }
}
