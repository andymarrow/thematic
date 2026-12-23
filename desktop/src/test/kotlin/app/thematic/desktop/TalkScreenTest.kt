package app.thematic.desktop

import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.test.DesktopComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runDesktopComposeUiTest
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.net.Supa
import app.thematic.net.Voice
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Talking with a floof, on screen: the microphone button on its page (only for someone picked), the call, the floof
 * talking with its mouth open and the last words of each, and why it can't when it can't. A stand-in for the
 * database (it says yes and hands out a pass) and one for Google (TalkFakes). Pictures in build/screens/talk-*.png.
 */
@OptIn(ExperimentalTestApi::class)
class TalkScreenTest {
    companion object {
        init {
            System.setProperty("floofs.os", "linux")
            val home = File("build/test-home-talk").apply { deleteRecursively(); mkdirs() }
            System.setProperty("user.home", home.absolutePath)
        }
    }

    private fun DesktopComposeUiTest.shot(name: String) {
        val img = onRoot().captureToImage().toAwtImage()
        File("build/screens").mkdirs()
        ImageIO.write(img, "png", File("build/screens/talk-$name.png"))
    }

    /** The database, stood in for: this account may talk, and a pass points at [live] (or [refuse] says why not). */
    private fun db(live: FakeLive, refuse: String? = null): HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { x ->
            val (code, body) = when (x.requestURI.path) {
                "/rest/v1/rpc/my_voice" -> 200 to """{"on": true}"""
                "/rest/v1/rpc/voice_ticket" -> if (refuse != null) 400 to """{"code":"P0001","message":"$refuse"}"""
                    else 200 to """{"token":"auth_tokens/screen","url":"ws://127.0.0.1:${live.port}/ws","model":"models/gemini-live-1","minutes":5}"""
                else -> 200 to "null"
            }
            val b = body.toByteArray()
            x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(code, b.size.toLong())
            x.responseBody.use { it.write(b) }
        }
        start()
    }

    private fun DesktopComposeUiTest.open(server: HttpServer): String {
        Supa.base = "http://127.0.0.1:${server.address.port}"; Supa.key = "test"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        Supa.setSession(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 3600, "7b0e7f0e-1111-4222-8333-444455556666"))
        Store.init(MacContext)
        val starter = Life.starterSquad()
        Store.update { s -> s.copy(onboarded = true, themePicked = true, live = true, squad = starter.map { SquadSlot(it.id, it.spot) }) }
        Voice.audio = { FakeAudio(oneWay = true) }
        mainClock.autoAdvance = false
        setContent { MacHost { ThematicTheme { App() } } }
        mainClock.advanceTimeBy(600)
        return starter.first().id
    }

    private fun DesktopComposeUiTest.wait(ms: Long, what: String, cond: () -> Boolean) {
        val until = System.currentTimeMillis() + ms
        while (!cond()) {
            if (System.currentTimeMillis() > until) throw AssertionError("never: $what")
            mainClock.advanceTimeBy(50); Thread.sleep(30)
        }
    }

    @Test
    fun aCallWithAFloof() = runDesktopComposeUiTest(1280, 760) {
        FakeLive().use { live ->
            val server = db(live)
            try {
                val id = open(server)
                // its page: the microphone button, for someone picked
                Store.openRoute.value = "care/$id"
                wait(5000, "the talk button") { runCatching { onNodeWithTag("talk-open").assertExists() }.isSuccess }
                // (the page slides in)
                repeat(20) { mainClock.advanceTimeBy(100); Thread.sleep(20) }
                shot("button")
                onNodeWithTag("talk-open").performClick()
                // calling: the pass, then Google
                repeat(20) { mainClock.advanceTimeBy(100); Thread.sleep(20) }
                shot("calling")
                live.next(8) { it.has("setup") }
                live.send("""{"setupComplete":{}}""")
                live.next { it.optJSONObject("realtimeInput")?.has("text") == true }
                wait(3000, "listening") { runCatching { onNodeWithTag("talk-line").assertExists() }.isSuccess && Voice.on }
                // the floof talks: its words, and its mouth open while it's heard
                live.send("""{"serverContent":{"inputTranscription":{"text":"Hi! What did you do today?"}}}""")
                live.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"data":"${voice(3000, 14000)}"}}]},"outputTranscription":{"text":"I napped on the clock, then I chased a sunbeam all the way to the window!"}}}""")
                repeat(12) { mainClock.advanceTimeBy(50); Thread.sleep(40) }
                shot("talking")
                // spoken over: a tap on the floof
                repeat(8) { mainClock.advanceTimeBy(50); Thread.sleep(40) }
                shot("talking-2")
                onNodeWithTag("talk-mic").performClick()
                mainClock.advanceTimeBy(300)
                shot("muted")
                onNodeWithTag("talk-end").performClick()
                mainClock.advanceTimeBy(600)
            } finally { server.stop(0) }
        }
    }

    @Test
    fun whenItCant() = runDesktopComposeUiTest(1280, 760) {
        FakeLive().use { live ->
            val server = db(live, refuse = "limit")
            try {
                val id = open(server)
                Store.openRoute.value = "talk/$id"
                wait(8000, "the reason") { runCatching { onNodeWithTag("talk-line").assertTextContains("tomorrow", substring = true) }.isSuccess }
                onNodeWithTag("talk-again").assertDoesNotExist()
                repeat(20) { mainClock.advanceTimeBy(100); Thread.sleep(20) }
                shot("limit")
                assertTrue(live.paths.poll(200, TimeUnit.MILLISECONDS) == null, "Google never asked")
            } finally { server.stop(0) }
        }
    }
}
