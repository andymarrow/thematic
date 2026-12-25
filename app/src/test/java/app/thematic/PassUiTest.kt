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
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import app.thematic.character.Packs
import app.thematic.core.Settings
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.Pass
import app.thematic.net.Supa
import app.thematic.ui.App
import app.thematic.ui.Sheets
import app.thematic.ui.ThematicTheme
import app.thematic.ui.Unlock
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArrayList

/** The pass, the wish form and the inbox, the way someone using the app meets them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class PassUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private lateinit var server: FakeHttp
    private val seen = CopyOnWriteArrayList<String>()
    @Volatile private var pass = """{"on":false,"admin":false}"""

    private fun advance(ms: Long) = repeat(((ms + 15) / 16).toInt()) { rule.mainClock.advanceTimeBy(16) }
    /** Lets a call to the stand-in server come back. */
    private fun settle(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 8000
        while (!until() && System.currentTimeMillis() < end) { Thread.sleep(30); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); advance(64) }
        advance(300)
    }
    private fun shot(name: String) {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }; advance(900) }
    private fun signIn() = Supa.setSession(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 3600, "7b0e7f0e-1111-4222-8333-444455556666"))

    @Before fun setUp() {
        server = FakeHttp { _, path, _, body, reply ->
            seen += "$path $body"
            when (path) {
                "/rest/v1/rpc/my_pass" -> reply(200, pass)
                "/rest/v1/rpc/note_send" -> reply(204, "")
                "/rest/v1/rpc/notes_list" -> reply(200, """[{"id":9,"kind":"wish","body":"A sleepy sloth in a scarf, please. One that hangs from the clock.","app":"0.8.4","at":"2026-12-14T08:00:00+00:00","done":false,"from":"ann","pass":true},
                    {"id":4,"kind":"feedback","body":"The cats are a bit small on my tablet.","app":"0.8.3","at":"2026-12-13T08:00:00+00:00","done":false,"from":null,"pass":false}]""")
                "/rest/v1/rpc/inbox_counts" -> reply(200, """{"open":2,"wishes":1,"players":12,"passes":3}""")
                "/rest/v1/rpc/note_done", "/rest/v1/rpc/note_delete", "/rest/v1/rpc/pass_gift" -> reply(204, "")
                "/rest/v1/rpc/pass_give" -> reply(200, """{"how":"waiting"}""")
                else -> reply(404, "{}")
            }
        }
        Store.init(rule.activity); Account.init(rule.activity)
        Supa.base = "http://127.0.0.1:${server.port}"; Supa.key = "test-key"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        Supa.setSession(null)
        Pass.use(false)
        Sheets.close()
    }

    @After fun tearDown() { server.close(); Supa.setSession(null); Pass.use(true); Sheets.close(); Store.update { Settings(onboarded = true) } }

    private fun start(theme: String = "sweet") {
        Store.update { Settings(onboarded = true, themePicked = true, theme = theme, deviceScanned = true, live = false) }
        Store.wearPack("midnight")
        Store.update { it.copy(live = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
    }

    @Test fun aLockedPackAsksForThePassAndChangesNothing() {
        start()
        assertTrue("locked packs are marked on the shelf", tagged("pass-tag"))
        shot("pass-gallery")
        Store.openRoute.value = "pack/chillclub"
        advance(2500)
        assertTrue(has("Unlock this pack"))
        shot("pass-pack-locked")
        val before = Store.settings.value.squad
        tap("wear")
        assertTrue("the sheet is up", Unlock.showing)
        assertTrue(has("Unlock everything")); assertTrue("signed out: sign in first", tagged("pass-sign-in"))
        assertEquals(before, Store.settings.value.squad)
        shot("pass-sheet-signed-out")
        // signed in: the price, and the way to the website
        signIn()
        settle { tagged("pass-buy") }
        assertTrue(has("$4.99, once"))
        shot("pass-sheet")
        // or for someone else: the website's gift page
        assertTrue("a way to give it", tagged("pass-gift"))
        tap("pass-gift")
        assertEquals("/gift", Shadows.shadowOf(rule.activity).nextStartedActivity.data!!.path)
        tap("pass-buy")
        val went = Shadows.shadowOf(rule.activity).nextStartedActivity
        assertEquals("/pay", went.data!!.path)
        assertEquals("7b0e7f0e-1111-4222-8333-444455556666", went.data!!.getQueryParameter("u"))
        // paid: the sheet says so, and the pack can be worn
        pass = """{"on":true,"admin":false}"""
        assertTrue(has("I've paid"))
        rule.onAllNodesWithText("I've paid", useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }
        settle { Pass.on }
        assertTrue(Pass.on)
        assertTrue(tagged("pass-on"))
        assertTrue("theirs already: give one to someone", tagged("pass-gift"))
        shot("pass-sheet-done")
        Sheets.close(); advance(600)
        assertTrue(has("Wear this pack"))
        tap("wear")
        assertEquals("chillclub", Store.settings.value.packId)
    }

    @Test fun aFreePackWearsWithoutAsking() {
        start()
        Store.openRoute.value = "pack/pond"
        advance(2500)
        assertTrue(has("Wear this pack"))
        tap("wear")
        assertFalse(Unlock.showing)
        assertEquals("pond", Store.settings.value.packId)
    }

    @Test fun whatTheyAlreadyWearIsNeverLocked() {
        Store.update { Settings(onboarded = true, themePicked = true, theme = "street", deviceScanned = true) }
        Store.wearPack("chillclub")
        Store.update { it.copy(live = false, kept = Pass.keepsOf(it)) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
        Store.openRoute.value = "pack/chillclub"
        advance(2500)
        assertFalse(has("Unlock this pack"))
        assertTrue(Pass.lookOpen("street")); assertTrue(Pass.packOpen("chillclub"))
    }

    @Test fun biggerThanTwiceAsksForThePass() {
        start()
        val who = Packs.byId("midnight")!!.members[0]
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(1500)
        assertTrue(has("Up to 4 friends"))
        rule.onNodeWithTag("size-${who.id}", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick) { it() }
        advance(1500)
        val slider = rule.onNodeWithContentDescription("${who.name}'s size", useUnmergedTree = true)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(app.thematic.ui.OwnSize.where(1.8f)) }
        advance(1500)
        assertEquals(1.8f, Store.settings.value.squad.first { it.memberId == who.id }.size, 0.06f)
        assertFalse(Unlock.showing)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        advance(1500)
        assertTrue("huge is for the pass", Unlock.showing)
        assertEquals("and the size stays where it was", 1.8f, Store.settings.value.squad.first { it.memberId == who.id }.size, 0.06f)
        Sheets.close(); advance(600)
        // a fifth friend asks too
        rule.onNodeWithTag("squad-page", useUnmergedTree = true).performScrollToIndex(6)
        advance(800)
        tap("add-friend")
        assertTrue(Unlock.showing)
    }

    @Test fun askingForACharacter() {
        start()
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        advance(1500)
        assertTrue(tagged("pass-card"))
        shot("pass-settings")
        tap("wish-row")
        advance(1200)
        rule.onNodeWithTag("wish-text", useUnmergedTree = true).performTextInput("A sleepy sloth in a scarf")
        advance(600)
        shot("wish-form")
        tap("wish-send")
        settle { has("Sent. Thank you!") }
        assertTrue(has("Sent. Thank you!"))
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/note_send") && it.contains("A sleepy sloth in a scarf") && it.contains("\"kind\":\"wish\"") })
        assertFalse("the inbox is not for everyone", tagged("inbox-row"))
        shot("wish-sent")
    }

    @Test fun theInboxForWhoeverRunsFloofs() {
        signIn()
        Pass.use(on = true, admin = true)
        pass = """{"on":true,"admin":true}"""
        start("arcade")
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        advance(1500)
        assertTrue(has("Everything's unlocked"))
        tap("inbox-row")
        advance(1500)
        settle { tagged("note-9") }
        assertTrue(has("A sleepy sloth in a scarf")); assertTrue(has("@ann")); assertTrue(has("2 to read"))
        shot("inbox")
        tap("note-done-9")
        settle { !tagged("note-9") }
        assertFalse("read ones leave the list", tagged("note-9"))
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/note_done") && it.contains("\"id\":9") })
        tap("note-delete-4")
        settle { !tagged("note-4") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/note_delete") && it.contains("\"id\":4") })
        assertTrue(has("Nothing new."))
        // the pass, for someone who hasn't even signed up yet
        rule.onNode(hasTestTag("inbox") and hasScrollAction()).performScrollToNode(hasTestTag("gift-name"))
        advance(600)
        rule.onNodeWithTag("gift-name", useUnmergedTree = true).performTextInput("Sam@Mail.com")
        advance(300)
        tap("gift-give")
        settle { has("It's theirs once they sign in with sam@mail.com.") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/pass_give") && it.contains("\"who\":\"sam@mail.com\"") })
        shot("inbox-gift")
    }
}
