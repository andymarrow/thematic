package app.thematic

import android.Manifest
import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.Supa
import app.thematic.net.Voice
import app.thematic.net.VoiceAudio
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.net.ServerSocket

/**
 * Talking with a floof, on the phone: the microphone button on a floof's page only for someone picked, and the call
 * screen at phone size. Pictures in build/shots/talk-*.png. (The conversation itself is tested on the computer, with a
 * stand-in for Google: TalkTest.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class TalkUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private lateinit var server: FakeHttp
    // Google, stood in for by a door that opens and never answers: the call stays at "Calling…"
    private val quiet = ServerSocket(0)
    @Volatile private var allowed = true

    @Before fun setUp() {
        server = FakeHttp { _, path, _, _, reply ->
            when (path) {
                "/rest/v1/rpc/my_voice" -> reply(200, """{"on":$allowed}""")
                "/rest/v1/rpc/voice_ticket" -> reply(200, """{"token":"auth_tokens/x","url":"ws://127.0.0.1:${quiet.localPort}/ws","model":"models/gemini-live-1","minutes":5}""")
                else -> reply(200, "null")
            }
        }
        Thread { runCatching { while (true) quiet.accept() } }.apply { isDaemon = true }.start()
        val ctx = rule.activity
        Store.init(ctx); Account.init(ctx)
        Supa.base = "http://127.0.0.1:${server.port}"; Supa.key = "test-key"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        shadowOf(ctx.application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        Voice.audio = {
            object : VoiceAudio {
                override val oneWay = false
                override fun startMic(onChunk: (ByteArray) -> Unit) = true
                override fun stopMic() {}
                override fun play(pcm: ByteArray) {}
                override fun flush() {}
                override fun heard() = 0L
                override fun close() {}
            }
        }
        Care.resetForTests()
        val squad = listOf("catcafe.biscuit", "catcafe.socks").map { Packs.member(it)!! }
        Store.update { it.copy(onboarded = true, themePicked = true, live = true, theme = "sweet", squad = squad.map { m -> SquadSlot(m.id, m.spot) }) }
    }

    @After fun tearDown() { server.close(); quiet.close(); Supa.setSession(null); Voice.audio = null }

    // (the app asks once per account: each test is someone new)
    private fun signIn(who: String) = Supa.setSession(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 3600, who))

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "talk-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16; if (left % 160 == 0L) Thread.sleep(8) }
    }

    private fun has(t: String) = rule.onAllNodes(hasTestTag(t)).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun pickedPeopleCanCall() {
        signIn("picked-1")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        Store.openRoute.value = "care/catcafe.biscuit"
        repeat(8) { advance(400); rule.waitForIdle() }
        assertTrue("the microphone button, for someone picked", has("talk-open"))
        shot("01-care-page")
        rule.onAllNodes(hasTestTag("talk-open")).onFirst().performClick()
        repeat(6) { advance(400); rule.waitForIdle() }
        assertTrue(has("talk-line")); assertTrue(has("talk-end"))
        shot("02-calling")
        rule.onAllNodes(hasTestTag("talk-end")).onFirst().performClick()
        repeat(4) { advance(400); rule.waitForIdle() }
        assertTrue("back on its page", has("talk-open"))
    }

    @Test
    fun noButtonForEveryoneElse() {
        allowed = false
        signIn("someone-2")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        Store.openRoute.value = "care/catcafe.biscuit"
        repeat(8) { advance(400); rule.waitForIdle() }
        assertTrue(has("care") || has("share"))
        assertTrue("no microphone for someone not picked", !has("talk-open"))
    }
}
