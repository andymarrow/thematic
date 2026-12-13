package app.thematic

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.thematic.core.InstalledApps
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.World
import app.thematic.ui.EngineView
import app.thematic.ui.MockAppSource
import app.thematic.ui.ThematicTheme
import app.thematic.ui.pinRow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The little scenes sit inside scrolling pages. A swipe that happens to start on a character must
 * scroll the page (and leave the character alone); holding a character still for a moment picks it
 * up, and then the page stays put while you carry it; a quick tap still pokes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class HoldToPickTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun swipeScrollsHoldPicksUp() {
        val engine = Engine(World(), MockAppSource(InstalledApps.get(rule.activity))).apply {
            setSquad(Packs.all.first().members.take(1).map { it to Spot.ROAM })
            pinSize = 1f; pins = emptyList(); config = Engine.Config(scale = 1f)
        }
        val scroll = ScrollState(0)
        val density = rule.activity.resources.displayMetrics.density
        rule.mainClock.autoAdvance = false
        rule.setContent {
            ThematicTheme {
                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                    EngineView(engine, Modifier.fillMaxWidth().height(320.dp), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 90f, sz.height - 20f * density) })
                    Spacer(Modifier.height(3000.dp))
                }
            }
        }
        repeat(120) { rule.mainClock.advanceTimeBy(16) }
        val pet = engine.pets.first()
        fun spot(): Offset? {
            for (y in 0 until 320 * 3 step 12) for (x in 0 until 1176 step 12) if (engine.petAt(x.toFloat(), y.toFloat()) === pet) return Offset(x.toFloat(), y.toFloat())
            return null
        }
        val at = spot()
        assertNotNull("found the character on screen", at)

        // a swipe that starts right on the character: the page scrolls, the character stays put
        rule.onRoot().performTouchInput {
            down(at!!)
            for (i in 1..8) { advanceEventTime(16); moveTo(Offset(at.x, at.y - i * 40f)) }
            up()
        }
        repeat(30) { rule.mainClock.advanceTimeBy(16) }
        assertTrue("the page scrolled (${scroll.value})", scroll.value > 150)
        assertNotEquals("the character wasn't grabbed by the swipe", Mode.DRAG, pet.mode)

        rule.runOnUiThread { runBlocking { scroll.scrollTo(0) } }
        repeat(200) { rule.mainClock.advanceTimeBy(16) }
        val at2 = spot()
        assertNotNull("found the character again", at2)

        // hold still on it for a moment, then carry it: picked up, and the page doesn't move
        var carried = false
        rule.onRoot().performTouchInput {
            down(at2!!)
            advanceEventTime(400)
            moveTo(Offset(at2.x + 2f, at2.y))
            for (i in 1..8) { advanceEventTime(16); moveTo(Offset(at2.x + i * 30f, at2.y - i * 30f)) }
        }
        repeat(2) { rule.mainClock.advanceTimeBy(16) }
        carried = pet.mode == Mode.DRAG
        rule.onRoot().performTouchInput { up() }
        repeat(10) { rule.mainClock.advanceTimeBy(16) }
        assertTrue("holding the character picked it up", carried)
        assertEquals("the page stayed put while carrying", 0, scroll.value)
    }
}
