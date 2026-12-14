package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.ui.App
import app.thematic.ui.OwnSize
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** Choosing how many characters come along and how big each one is, the way someone using the app would. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class SizeUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun advance(ms: Long) = repeat(((ms + 15) / 16).toInt()) { rule.mainClock.advanceTimeBy(16) }
    private fun shot(name: String) {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun pick(id: String) {
        val at = Packs.all.first { p -> p.members.any { it.id == id } }.members.indexOfFirst { it.id == id }
        rule.onNodeWithTag("gang-row", useUnmergedTree = true).performScrollToIndex(at)
        advance(400)
        rule.onNodeWithTag("pick-$id", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick) { it() }
        advance(400)
    }

    private fun start(theme: String = "sweet") {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = theme, deviceScanned = true, live = false, scale = 1f) }
        Store.wearPack("midnight")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
    }

    @Test fun theSliderGoesFromHalfToTenTimes() {
        assertEquals(Engine.MIN_GROW, OwnSize.at(0f), 0.001f)
        assertEquals(Engine.MAX_GROW, OwnSize.at(1f), 0.001f)
        assertEquals(1f, OwnSize.at(OwnSize.where(1f)), 0f)
        assertEquals("Usual", OwnSize.label(1f)); assertEquals("2.5×", OwnSize.label(2.5f)); assertEquals("10×", OwnSize.label(10f)); assertEquals("0.5×", OwnSize.label(0.5f))
        var last = 0f
        for (i in 0..100) { val v = OwnSize.at(i / 100f); assertTrue(v >= last); last = v }
    }

    @Test fun oneCharacterMadeHuge() {
        start()
        val who = Packs.byId("midnight")!!.members[0]
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(1500)
        rule.onNodeWithTag("size-${who.id}", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick) { it() }
        advance(1500)
        rule.onNodeWithTag("size-phone", useUnmergedTree = true).assertExists()
        shot("size-usual")
        val slider = rule.onNodeWithContentDescription("${who.name}'s size", useUnmergedTree = true)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        advance(4000)
        assertEquals(Engine.MAX_GROW, Store.settings.value.squad.first { it.memberId == who.id }.size, 0.001f)
        assertTrue(rule.onAllNodesWithText("10×").fetchSemanticsNodes().isNotEmpty())
        shot("size-huge")
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0.55f) }
        advance(4000)
        shot("size-big")
        // the others kept theirs
        assertTrue(Store.settings.value.squad.filter { it.memberId != who.id }.all { it.size == 1f })
        rule.onAllNodesWithText("Reset").onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }
        advance(800)
        assertEquals(1f, Store.settings.value.squad.first { it.memberId == who.id }.size, 0f)
    }

    @Test fun onlySomeOfAPackAndAMixOfPacks() {
        start()
        val pack = Packs.all.first { it.id != "midnight" }
        fun open() {
            Store.openRoute.value = "pack/${pack.id}"
            advance(2500)
            rule.onNodeWithTag("pack-page", useUnmergedTree = true).performScrollToIndex(4)
            advance(600)
        }
        open()
        // everyone but the first two stays behind
        for (m in pack.members.drop(2)) pick(m.id)
        pick(pack.members[0].id); pick(pack.members[0].id) // off and on again
        advance(1200)
        shot("pack-pick-two")
        assertTrue("the button says how many", rule.onAllNodesWithText("Wear these 2", substring = true).fetchSemanticsNodes().isNotEmpty())
        // next to the four already out
        rule.onNodeWithTag("add-to-squad", useUnmergedTree = true).performClick()
        advance(1500)
        assertEquals(Packs.byId("midnight")!!.members.map { it.id } + pack.members.take(2).map { it.id }, Store.settings.value.squad.map { it.memberId })
        // or only one of them, instead of everyone
        open()
        for (m in pack.members.drop(1)) pick(m.id)
        advance(600)
        assertTrue(rule.onAllNodesWithText("Wear just ${pack.members[0].name}", substring = true).fetchSemanticsNodes().isNotEmpty())
        rule.onNodeWithTag("wear", useUnmergedTree = true).performClick()
        advance(1500)
        assertEquals(listOf(pack.members[0].id), Store.settings.value.squad.map { it.memberId })
        // coming back to the page, it remembers who is out; and the last one can't be sent away too
        open()
        assertTrue(rule.onAllNodesWithContentDescription("${pack.members[1].name} is staying", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        pick(pack.members[0].id)
        assertTrue(rule.onAllNodesWithContentDescription("${pack.members[0].name} is coming", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun theSquadTakesEight() {
        start()
        val ids = Packs.all.flatMap { it.members }.map { it.id }.distinct().take(12)
        Store.addToSquad(ids)
        assertEquals(Store.SQUAD_MAX, Store.settings.value.squad.size)
        assertEquals(Store.SQUAD_MAX, Store.settings.value.squad.map { it.memberId }.distinct().size)
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(2500)
        shot("squad-eight")
    }
}
