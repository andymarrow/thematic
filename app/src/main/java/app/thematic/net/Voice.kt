package app.thematic.net

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.thematic.character.Member
import app.thematic.character.Personality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Base64
import kotlin.math.sqrt

/**
 * Talking with a floof out loud (an experiment, for the people the admin picks: people.sql). The app asks the
 * database for a pass good for one conversation (voice_ticket: the database asks Google with the key it keeps, and
 * locks the floof, its voice and how it listens into the pass), then talks with Google's Gemini Live over a
 * WebSocket: the microphone goes out as 16 kHz sound, the floof's voice comes back as 24 kHz sound, and its mouth
 * opens as wide as its voice is loud at the moment it's heard.
 */
object Voice {
    /** This account may talk with its floofs (and there's a key to do it with). Asked again after signing in. */
    var on by mutableStateOf(false)
        private set
    private var askedFor: String? = null

    /**
     * The call on screen, ended when the phone app is left (Android quiets the microphone of an app in the
     * background, so the floof would be talking to no one). The computer app keeps talking in its window.
     */
    @Volatile var onAppLeft: (() -> Unit)? = null

    /** The phone's or the computer's microphone and speaker; null where there are none (the tests set their own). */
    @Volatile var audio: (() -> VoiceAudio?)? = null

    /** Asks the server whether this account may talk (once per account; [again] asks anyway). */
    suspend fun check(again: Boolean = false) {
        val who = Supa.session.value?.user
        if (who == null) { on = false; askedFor = null; return }
        if (!again && askedFor == who) return
        askedFor = who
        on = runCatching { (Supa.rpc("my_voice") as? JSONObject)?.optBoolean("on") == true }.getOrDefault(false)
    }

    class Ticket(val token: String, val url: String, val model: String, val minutes: Int)

    /** A pass for one conversation with [m]. [alt]: the model a free Gemini key may use. */
    suspend fun ticket(m: Member, alt: Boolean): Ticket {
        val j = Supa.rpc("voice_ticket", JSONObject().put("floof", m.name).put("kind", kindOf(m))
            .put("mood", moodOf(m.personality)).put("alt", alt)) as? JSONObject ?: throw Supa.Fail("server")
        return Ticket(j.getString("token"), j.getString("url"), j.optString("model"), j.optInt("minutes", 5).coerceIn(1, 15))
    }

    /** What animal it is, in plain words ("cat", "red panda", "bunny"). */
    fun kindOf(m: Member): String = (m.look.breed?.kind?.name ?: m.look.species.name).lowercase().replace('_', ' ')

    fun moodOf(p: Personality): String = when (p) {
        Personality.PLAYFUL -> "playful"; Personality.SLEEPY -> "sleepy"; Personality.CURIOUS -> "curious"
        Personality.SHY -> "shy"; Personality.ENERGETIC -> "hyper"; Personality.GRUMPY -> "grumpy"; Personality.SWEET -> "sweet"
    }
}

/** A microphone and a speaker for talking: the phone's and the computers' own (PhoneVoice, DeskVoice). */
interface VoiceAudio {
    /** Starts listening: 16 kHz mono 16-bit little-endian sound, about 40 ms at a time. False: no microphone (or not allowed). */
    fun startMic(onChunk: (ByteArray) -> Unit): Boolean
    fun stopMic()
    /** Plays 24 kHz mono 16-bit little-endian sound, after what's already playing. */
    fun play(pcm: ByteArray)
    /** Drops what hasn't been heard yet, at once (someone spoke over it). */
    fun flush()
    /** How many of the sounds handed to [play] have been heard (frames, since it started; [flush] doesn't rewind it). */
    fun heard(): Long
    fun close()
    /**
     * The microphone would hear the speaker (no echo cancelling here, as on a computer): it's left out while the floof
     * talks, or the floof would hear itself and stop.
     */
    val oneWay: Boolean
}

/**
 * One conversation with a floof. [start] it; watch [state], [you] and [them] (the last things said, as words), and
 * [mouth] (0..1, how open its mouth is now); [end] it. [socket] connects (tests stand in for Google there).
 */
class Talk(
    private val member: Member,
    private val scope: CoroutineScope,
    private val audio: VoiceAudio,
    private val ticketFor: suspend (alt: Boolean) -> Voice.Ticket = { Voice.ticket(member, it) },
    private val socket: (String, WebSock.Listener) -> Sender = { url, l -> WebSock.connect(url, l).let { ws -> object : Sender { override fun send(text: String) = ws.send(text); override fun close() = ws.close() } } },
) {
    enum class State { CONNECTING, LISTENING, TALKING, ENDED }
    /** Why it ended without a goodbye: "mic", "not_allowed", "no_key", "limit", "slow_down", "offline", "lost". */
    var problem by mutableStateOf<String?>(null)
        private set
    var state by mutableStateOf(State.CONNECTING)
        private set
    var you by mutableStateOf("")
        private set
    var them by mutableStateOf("")
        private set
    var muted by mutableStateOf(false)
    /** Seconds left. */
    var left by mutableStateOf(0)
        private set

    interface Sender { fun send(text: String): Boolean; fun close() }

    private var sock: Sender? = null
    @Volatile private var ready = false
    @Volatile private var ended = false
    private var job: Job? = null
    private var tried = false
    // the floof's voice: how much was handed to the speaker, and how loud each 20 ms of it was (for the mouth)
    private val levels = FloatArray(LEVELS)
    @Volatile private var written = 0L
    private var dropUntil = 0L          // frames after a flush: an answer cut short isn't drawn
    private var shownMouth = 0f
    @Volatile private var voiceAt = 0L           // when its voice was last being heard
    private var newTurn = true
    private var youNew = true

    companion object {
        const val IN_RATE = 16_000
        const val OUT_RATE = 24_000
        private const val BLOCK = OUT_RATE / 50          // 20 ms
        private const val LEVELS = 3000                  // a minute of blocks
        /** The floof greets first. */
        private const val HELLO = "(The person just opened a chat with you. Say a short, happy hello in your own way.)"
    }

    fun start() {
        job = scope.launch(Dispatchers.IO) { connect(alt = false) }
    }

    private suspend fun connect(alt: Boolean) {
        val t = try {
            ticketFor(alt)
        } catch (f: Supa.Fail) {
            finish(when (f.key) { "not_allowed", "no_key", "limit", "slow_down", "offline" -> f.key; else -> "lost" }); return
        } catch (e: Exception) {
            finish("lost"); return
        }
        left = t.minutes * 60
        ready = false
        try {
            sock = socket(t.url + "?access_token=" + t.token, object : WebSock.Listener {
                override fun onMessage(text: String) = heard(text)
                override fun onClose(code: Int, reason: String) = closed(code, reason, alt)
            })
        } catch (e: Exception) {
            finish("offline"); return
        }
        // (the pass already holds the whole setup; Google wants this first all the same)
        sock?.send(JSONObject().put("setup", JSONObject().put("model", t.model)).toString())
        // ten seconds to be ready, else it didn't work
        for (i in 0 until 100) { if (ready || ended) break; delay(100) }
        if (!ready && !ended) { sock?.close(); if (!ended) finish("lost") }
    }

    private fun closed(code: Int, reason: String, alt: Boolean) {
        if (ended) return
        // turned away before it began (a free key may not use the first model): once more with the other
        if (!ready && !alt && !tried) { tried = true; scope.launch(Dispatchers.IO) { connect(alt = true) }; return }
        finish(if (ready) null else "lost")
    }

    private fun heard(text: String) {
        val j = runCatching { JSONObject(text) }.getOrNull() ?: return
        if (j.has("setupComplete")) { began(); return }
        if (j.has("goAway")) { finish(null); return }
        val sc = j.optJSONObject("serverContent") ?: return
        if (sc.optBoolean("interrupted")) { audio.flush(); dropUntil = written; newTurn = true }
        sc.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
            for (i in 0 until parts.length()) {
                val d = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                val pcm = runCatching { Base64.getDecoder().decode(d.optString("data")) }.getOrNull() ?: continue
                if (pcm.size <= 4 && pcm.all { it == 0.toByte() }) continue
                speak(pcm)
            }
        }
        sc.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
            them = (if (newTurn) "" else them) + it; newTurn = false; youNew = true
        }
        sc.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let {
            you = ((if (youNew) "" else you) + it).takeLast(240); youNew = false
        }
        if (sc.optBoolean("turnComplete")) newTurn = true
    }

    private fun began() {
        if (ready) return
        ready = true
        state = State.LISTENING
        sock?.send(JSONObject().put("realtimeInput", JSONObject().put("text", HELLO)).toString())
        val ok = audio.startMic { chunk -> mic(chunk) }
        if (!ok) { finish("mic"); return }
        // the time it may last
        scope.launch {
            while (!ended && left > 0) { delay(1000); left-- }
            if (!ended) finish(null)
        }
    }

    private fun mic(chunk: ByteArray) {
        if (ended || !ready) return
        // muted, or (where the microphone would hear the speaker) while the floof talks: silence goes out instead, so
        // Google still hears the conversation going on
        val hush = muted || (audio.oneWay && speaking(400))
        val out = if (hush) ByteArray(chunk.size) else chunk
        val data = Base64.getEncoder().encodeToString(out)
        sock?.send("""{"realtimeInput":{"audio":{"data":"$data","mimeType":"audio/pcm;rate=$IN_RATE"}}}""")
    }

    private fun speak(pcm: ByteArray) {
        // how loud each 20 ms is, kept by where it falls in everything played
        val samples = pcm.size / 2
        var i = 0
        while (i < samples) {
            val n = minOf(BLOCK, samples - i)
            var sum = 0.0
            for (k in 0 until n) {
                val s = ((pcm[2 * (i + k) + 1].toInt() shl 8) or (pcm[2 * (i + k)].toInt() and 0xFF)).toShort().toDouble()
                sum += s * s
            }
            levels[(((written + i) / BLOCK) % LEVELS).toInt()] = sqrt(sum / n).toFloat()
            i += n
        }
        written += samples
        audio.play(pcm)
        state = State.TALKING
    }

    /** The floof's voice is being heard (or was, less than [tail] ms ago). */
    private fun speaking(tail: Long): Boolean {
        val now = System.currentTimeMillis()
        if (audio.heard() < written - BLOCK) { voiceAt = now; return true }
        return now - voiceAt < tail
    }

    /** How open the mouth is now (0..1): as loud as the 20 ms being heard right now, quick to open, slower to close. */
    fun mouth(): Float {
        if (ended) return 0f
        val at = audio.heard()
        val target = if (at >= written || at < dropUntil) 0f else {
            val rms = levels[((at / BLOCK) % LEVELS).toInt()]
            // speech sits around 1000-8000 out of 32768: below a whisper it's shut, loud is wide open
            ((rms - 500f) / 5500f).coerceIn(0f, 1f)
        }
        shownMouth = if (target > shownMouth) shownMouth + (target - shownMouth) * 0.6f else shownMouth + (target - shownMouth) * 0.3f
        if (state == State.TALKING && at >= written && !speaking(300)) state = State.LISTENING
        return if (shownMouth < 0.03f) 0f else shownMouth
    }

    /** Stops the floof mid-sentence (a tap on it). */
    fun hush() { audio.flush(); dropUntil = written }

    fun end() = finish(null)

    private fun finish(why: String?) {
        if (ended) return
        ended = true
        if (why != null) problem = why
        state = State.ENDED
        runCatching { audio.stopMic() }
        runCatching { sock?.close() }
        runCatching { audio.close() }
        job?.cancel()
    }

    /** The floof's voice as the speaker has it, in frames (tests). */
    internal val handedOut get() = written
}
