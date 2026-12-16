package app.thematic.desktop

import app.thematic.engine.Cue
import app.thematic.engine.Pet
import app.thematic.character.Species
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.log10
import kotlin.random.Random

/**
 * The floofs' little sounds on a Mac. Most answer your own hand (a poke, a pick-up, a fling and its landing, petting,
 * a double-click hop, a trick or new clothes in the Mall); a few, softer and rare, come by themselves (a big jump
 * landing, a move they show off, hello when you come back), never while you type, and never while you're away.
 * All stay short and quiet, and change pitch a touch each time so they never sound like a machine.
 * Settings: off, only when you play, or all; and how loud.
 */
object MacSound {
    /** On unless switched off in Settings. */
    @Volatile var on = true
    /** The ones that come by themselves too (Settings: "All sounds"). */
    @Volatile var byThemselves = true
    /** 0..1, on top of the files' own (already quiet) level. */
    @Volatile var volume = 0.8f

    private const val RATE = 44100f
    private val PITCHES = floatArrayOf(0.94f, 0.97f, 1f, 1.03f, 1.06f)
    private val names = listOf("poke", "poke2", "grab", "fling", "land", "love", "meow", "hop", "sparkle", "wear")
    private val pcm = HashMap<String, ShortArray>()
    private val clips = HashMap<String, Array<Clip?>>()
    private val last = HashMap<String, Long>()
    private var recent = LongArray(8)
    private var ri = 0
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "floofs-sound").apply { isDaemon = true } }
    @Volatile private var ready = false
    /** When you last had a hand on each floof: the landing that follows is yours. */
    private val handledAt = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Pet, Long>())
    @Volatile private var lastOwn = 0L

    /** You just let go of [p] (or flung it). */
    fun handled(p: Pet) { handledAt[p] = System.currentTimeMillis() }

    /** A sound that comes by itself, softer than one you cause, and only now and then. */
    fun byItself(name: String, strength: Float, pitch: Float = 1f) = play(name, strength * 0.6f, pitch, own = true)

    /** Loads the sounds in the background; until then (or if the Mac has no audio) nothing plays. */
    fun init() {
        worker.execute {
            runCatching {
                for (n in names) {
                    val s = javaClass.getResourceAsStream("/sounds/$n.wav") ?: continue
                    val ais = AudioSystem.getAudioInputStream(s.buffered())
                    val bytes = ais.readAllBytes()
                    pcm[n] = ShortArray(bytes.size / 2) { i -> ((bytes[2 * i + 1].toInt() shl 8) or (bytes[2 * i].toInt() and 0xFF)).toShort() }
                }
                ready = true
            }.onFailure { Log.w("sounds unavailable: ${it.message}") }
        }
    }

    /** The engine's moments, turned into sounds. */
    fun cue(p: Pet, cue: Cue, strength: Float) {
        when (cue) {
            Cue.POKE -> play(if (Random.nextFloat() < 0.6f) "poke" else "poke2", strength, bigness(p))
            Cue.GRAB -> { handled(p); play("grab", strength, bigness(p)) }
            Cue.FLING -> { handled(p); play("fling", strength) }
            Cue.LAND -> {
                val yours = System.currentTimeMillis() - (handledAt[p] ?: 0L) < 4000L
                if (yours) play("land", strength, bigness(p) * 0.92f, gap = 140)
                else if (strength >= 0.5f) byItself("land", strength, bigness(p) * 0.92f)
            }
            Cue.LOVE -> {
                play("love", strength)
                // a cat that's loved sometimes says so, quietly
                if (p.look.species == Species.CAT && Random.nextFloat() < 0.35f) play("meow", 0.8f, bigness(p), delay = 260)
            }
            Cue.HOP -> play("hop", strength, bigness(p))
            Cue.SPARKLE -> play("sparkle", strength)
            Cue.WEAR -> play("wear", strength)
        }
    }

    /** Little ones squeak higher, big ones lower. */
    private fun bigness(p: Pet): Float = (1.08f - (p.size / (p.homeSize.takeIf { it > 0f } ?: p.size) - 1f) * 0.12f).coerceIn(0.9f, 1.1f)

    /** One sound, at a strength 0..1, slightly re-pitched; never the same one twice within [gap] ms, never more than 8 a second. */
    fun play(name: String, strength: Float = 1f, pitch: Float = 1f, gap: Int = 90, delay: Int = 0, own: Boolean = false) {
        if (!on || !ready || volume <= 0f) return
        val now = System.currentTimeMillis()
        if (own) {
            // by themselves: at most one every 40 seconds, never while you type, never to an empty room
            if (!byThemselves || now - lastOwn < 40_000L) return
            if (MacScreen.sinceKey() < 2.5 || MacScreen.sinceInput() > 120.0) return
            lastOwn = now
        }
        if (now - (last[name] ?: 0L) < gap) return
        if (now - recent[ri] < 1000L) return
        last[name] = now; recent[ri] = now; ri = (ri + 1) % recent.size
        val pi = PITCHES.indices.random()
        val k = (PITCHES[pi] * pitch).coerceIn(0.85f, 1.15f)
        val gain = (volume * strength.coerceIn(0.15f, 1f)).coerceIn(0.01f, 1f)
        worker.execute {
            if (delay > 0) Thread.sleep(delay.toLong())
            runCatching { start(name, pi, k, gain) }.onFailure { Log.w("sound $name: ${it.message}") }
        }
    }

    private fun start(name: String, pi: Int, k: Float, gain: Float) {
        val src = pcm[name] ?: return
        val pool = clips.getOrPut("$name#$pi") { arrayOfNulls(2) }
        // a clip of this sound at this pitch that isn't playing, else a new one, else the first starts over
        var i = pool.indexOfFirst { it != null && !it.isRunning }
        if (i < 0) i = pool.indexOfFirst { it == null }
        if (i < 0) i = 0
        val c = pool[i] ?: clipOf(resample(src, k)).also { pool[i] = it }
        if (c.isRunning) c.stop()
        (c.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl)?.let { g ->
            g.value = (20f * log10(gain)).coerceIn(g.minimum, g.maximum)
        }
        c.framePosition = 0
        c.start()
    }

    private fun clipOf(data: ShortArray): Clip {
        val bytes = ByteArray(data.size * 2)
        for (j in data.indices) { val v = data[j].toInt(); bytes[2 * j] = v.toByte(); bytes[2 * j + 1] = (v shr 8).toByte() }
        val c = AudioSystem.getClip()
        c.open(AudioInputStream(ByteArrayInputStream(bytes), AudioFormat(RATE, 16, 1, true, false), data.size.toLong()))
        return c
    }

    /** Plays the samples [k] times faster (higher and shorter) or slower: plain linear interpolation. */
    private fun resample(src: ShortArray, k: Float): ShortArray {
        if (k == 1f) return src
        val n = (src.size / k).toInt().coerceAtLeast(1)
        return ShortArray(n) { i ->
            val x = i * k
            val a = x.toInt().coerceAtMost(src.size - 1)
            val b = (a + 1).coerceAtMost(src.size - 1)
            val f = x - a
            (src[a] * (1f - f) + src[b] * f).toInt().toShort()
        }
    }
}
