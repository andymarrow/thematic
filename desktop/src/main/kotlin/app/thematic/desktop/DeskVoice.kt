package app.thematic.desktop

import app.thematic.net.Talk
import app.thematic.net.VoiceAudio
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import javax.sound.sampled.TargetDataLine

/**
 * The computer's microphone and speaker, for talking with a floof (Java's own sound: the same on a Mac, Windows and
 * Linux). A computer doesn't take its own speaker out of what the microphone hears, so the conversation leaves the
 * microphone out while the floof talks ([oneWay]).
 */
class DeskVoice : VoiceAudio {
    override val oneWay = true

    private val inFormat = AudioFormat(Talk.IN_RATE.toFloat(), 16, 1, true, false)
    private val outFormat = AudioFormat(Talk.OUT_RATE.toFloat(), 16, 1, true, false)
    @Volatile private var mic: TargetDataLine? = null
    @Volatile private var line: SourceDataLine? = null
    private val queue = LinkedBlockingQueue<ByteArray>()
    private val lock = Any()
    @Volatile private var toLine = 0L       // frames handed to the line
    @Volatile private var dropped = 0L      // frames let go of without being heard
    @Volatile private var closed = false
    private var player: Thread? = null

    override fun startMic(onChunk: (ByteArray) -> Unit): Boolean {
        val m = runCatching { AudioSystem.getTargetDataLine(inFormat).also { it.open(inFormat, 1280 * 8); it.start() } }
            .onFailure { Log.w("talk: no microphone: $it") }.getOrNull() ?: return false
        mic = m
        Thread({
            val buf = ByteArray(1280)                  // 40 ms
            while (!closed && mic === m) {
                var got = 0
                while (got < buf.size && !closed) { val r = m.read(buf, got, buf.size - got); if (r <= 0) break; got += r }
                if (got == buf.size) onChunk(buf.copyOf())
                else if (!closed) Thread.sleep(10)
            }
        }, "floofs-mic").apply { isDaemon = true }.start()
        return true
    }

    override fun stopMic() {
        val m = mic ?: return
        mic = null
        runCatching { m.stop(); m.close() }
    }

    override fun play(pcm: ByteArray) {
        if (closed) return
        if (line == null) synchronized(lock) {
            if (line == null) {
                val l = runCatching { AudioSystem.getSourceDataLine(outFormat).also { it.open(outFormat, Talk.OUT_RATE / 5 * 2); it.start() } }
                    .onFailure { Log.w("talk: no speaker: $it") }.getOrNull() ?: return
                line = l
                player = Thread({ playLoop(l) }, "floofs-speaker").apply { isDaemon = true; start() }
            }
        }
        queue.put(pcm)
    }

    private fun playLoop(l: SourceDataLine) {
        while (!closed) {
            val b = runCatching { queue.poll(200, TimeUnit.MILLISECONDS) }.getOrNull() ?: continue
            synchronized(lock) { toLine += b.size / 2 }
            l.write(b, 0, b.size)
        }
    }

    override fun flush() {
        synchronized(lock) {
            val l = line
            var q = 0L
            while (true) { val b = queue.poll() ?: break; q += b.size / 2 }
            val pos = l?.longFramePosition ?: 0L
            l?.flush()
            dropped += q + (toLine - pos).coerceAtLeast(0)
            // (the line starts counting again where it was let go)
            toLine = pos
        }
    }

    override fun heard(): Long = (line?.longFramePosition ?: 0L).coerceAtMost(toLine) + dropped

    override fun close() {
        closed = true
        stopMic()
        line?.let { runCatching { it.stop(); it.close() } }
        line = null
        queue.clear()
    }
}
