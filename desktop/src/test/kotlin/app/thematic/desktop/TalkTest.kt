package app.thematic.desktop

import app.thematic.character.Packs
import app.thematic.net.Talk
import app.thematic.net.Voice
import app.thematic.net.VoiceAudio
import app.thematic.net.WebSock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Talking with a floof, against a stand-in for Google's Gemini Live (the same messages, over a real WebSocket on this
 * machine): it connects with the pass, greets, sends the microphone as 16 kHz sound, plays the floof's voice, opens
 * its mouth as loud as the voice is when it's heard, keeps the microphone out while it talks on a computer, stops
 * when spoken over, and tries the other model once when the first turns it away.
 */
class TalkTest {

    private val member = Packs.all.first().members.first()

    private fun talk(live: FakeLive, audio: FakeAudio, scope: CoroutineScope, alts: MutableList<Boolean> = mutableListOf()) = Talk(
        member, scope, audio,
        ticketFor = { alt -> alts += alt; Voice.Ticket("auth_tokens/t-$alt", "ws://127.0.0.1:${live.port}/ws/live", if (alt) "models/gemini-4-live" else "models/gemini-live-1", 1) },
        socket = { url, l -> WebSock.connect(url, l).let { ws -> object : Talk.Sender { override fun send(text: String) = ws.send(text); override fun close() = ws.close() } } },
    )

    private fun waitFor(ms: Long = 5000, what: String, cond: () -> Boolean) {
        val until = System.currentTimeMillis() + ms
        while (!cond()) { if (System.currentTimeMillis() > until) throw AssertionError("never: $what"); Thread.sleep(20) }
    }

    @Test
    fun aConversation() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        FakeLive().use { live ->
            val audio = FakeAudio(oneWay = true)
            val t = talk(live, audio, scope)
            t.start()
            // with the pass, and the setup first
            val setup = live.next { it.has("setup") }
            assertEquals("models/gemini-live-1", setup.getJSONObject("setup").getString("model"))
            assertTrue(live.paths.poll(2, TimeUnit.SECONDS)!!.endsWith("?access_token=auth_tokens/t-false"))
            assertEquals(Talk.State.CONNECTING, t.state)
            live.send("""{"setupComplete":{}}""")
            // it greets, then the microphone goes out as 16 kHz sound
            assertNotNull(live.next { it.optJSONObject("realtimeInput")?.has("text") == true })
            val a = live.next { it.optJSONObject("realtimeInput")?.has("audio") == true }.getJSONObject("realtimeInput").getJSONObject("audio")
            assertEquals("audio/pcm;rate=16000", a.getString("mimeType"))
            val pcm = Base64.getDecoder().decode(a.getString("data"))
            assertEquals(1280, pcm.size)
            assertTrue(pcm.any { it != 0.toByte() }, "the hum itself")
            assertEquals(Talk.State.LISTENING, t.state)

            // the floof answers: a second of loud voice, and its words
            live.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"${voice(1000, 12000)}"}}]},"outputTranscription":{"text":"Hi! I'm "}}}""")
            live.send("""{"serverContent":{"outputTranscription":{"text":"so happy you're here."}}}""")
            waitFor(what = "talking") { t.state == Talk.State.TALKING }
            waitFor(what = "the words") { t.them == "Hi! I'm so happy you're here." }
            // the mouth opens while it's heard
            var widest = 0f
            repeat(20) { widest = maxOf(widest, t.mouth()); Thread.sleep(20) }
            assertTrue(widest > 0.5f, "mouth open while it talks: $widest")
            // on a computer the microphone is left out meanwhile: silence goes out
            val hushed = live.next { it.optJSONObject("realtimeInput")?.has("audio") == true }
            assertTrue(Base64.getDecoder().decode(hushed.getJSONObject("realtimeInput").getJSONObject("audio").getString("data")).all { it == 0.toByte() }, "silence while it talks")
            // done talking: the mouth shuts, it listens again, and the hum goes out again
            waitFor(3000, "quiet") { audio.heard() >= audio.written }
            Thread.sleep(500)
            repeat(10) { t.mouth(); Thread.sleep(20) }
            assertEquals(0f, t.mouth(), "mouth shut when quiet")
            assertEquals(Talk.State.LISTENING, t.state)
            waitFor(what = "the hum again") {
                val j = live.said.poll(200, TimeUnit.MILLISECONDS)
                j?.optJSONObject("realtimeInput")?.optJSONObject("audio")?.let { Base64.getDecoder().decode(it.getString("data")).any { b -> b != 0.toByte() } } == true
            }
            // what you said, as words
            live.send("""{"serverContent":{"inputTranscription":{"text":"tell me a story"}}}""")
            waitFor(what = "your words") { t.you == "tell me a story" }

            // spoken over: what wasn't heard yet is dropped, and the mouth shuts at once
            live.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"data":"${voice(2000, 12000)}"}}]}}}""")
            waitFor(what = "talking again") { t.state == Talk.State.TALKING }
            Thread.sleep(150)
            live.send("""{"serverContent":{"interrupted":true}}""")
            waitFor(what = "flushed") { audio.flushes == 1 }
            repeat(10) { t.mouth(); Thread.sleep(20) }
            assertEquals(0f, t.mouth(), "an answer cut short isn't drawn")
            // a new answer starts its own words
            live.send("""{"serverContent":{"turnComplete":true}}""")
            live.send("""{"serverContent":{"outputTranscription":{"text":"Okay!"}}}""")
            waitFor(what = "new words") { t.them == "Okay!" }

            // the end: the microphone stops, the connection closes
            t.end()
            assertEquals(Talk.State.ENDED, t.state)
            assertTrue(!audio.micOn && audio.closed)
            assertEquals(null, t.problem)
        }
        scope.cancel()
    }

    @Test
    fun aFreeKeyTriesTheOtherModel() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        FakeLive(refuseFirst = true).use { live ->
            val alts = mutableListOf<Boolean>()
            val t = talk(live, FakeAudio(oneWay = false), scope, alts)
            t.start()
            // (the first setup went to the connection that turned it away)
            val setup = live.next(8) { it.has("setup") }
            assertEquals("models/gemini-4-live", setup.getJSONObject("setup").getString("model"))
            assertEquals(listOf(false, true), alts)
            live.send("""{"setupComplete":{}}""")
            waitFor(what = "listening") { t.state == Talk.State.LISTENING }
            // on a phone (echo cancelled) the microphone stays on while the floof talks
            live.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"data":"${voice(1000, 12000)}"}}]}}}""")
            waitFor(what = "talking") { t.state == Talk.State.TALKING }
            Thread.sleep(200)
            live.said.clear()
            val a = live.next { it.optJSONObject("realtimeInput")?.has("audio") == true }
            assertTrue(Base64.getDecoder().decode(a.getJSONObject("realtimeInput").getJSONObject("audio").getString("data")).any { it != 0.toByte() }, "the mic still goes out")
            t.end()
        }
        scope.cancel()
    }

    @Test
    fun whenItCantBegin() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        // no pass (not picked): it says why
        val audio = FakeAudio(oneWay = true)
        val t = Talk(member, scope, audio, ticketFor = { throw app.thematic.net.Supa.Fail("not_allowed") })
        t.start()
        waitFor(what = "ended") { t.state == Talk.State.ENDED }
        assertEquals("not_allowed", t.problem)
        // nobody there
        val dead = ServerSocket(0).also { it.close() }
        val u = Talk(member, scope, FakeAudio(oneWay = true),
            ticketFor = { Voice.Ticket("auth_tokens/x", "ws://127.0.0.1:${dead.localPort}/ws", "models/gemini-live-1", 1) })
        u.start()
        waitFor(what = "ended") { u.state == Talk.State.ENDED }
        assertEquals("offline", u.problem)
        scope.cancel()
    }
}
