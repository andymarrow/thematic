package app.thematic.desktop

import app.thematic.net.VoiceAudio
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

// Stand-ins for talking with a floof: Google's Gemini Live (a real WebSocket on this machine, the same messages), and
// a microphone and speaker that play in real time.

/** Google, stood in for: one connection at a time; what the app says arrives in [said]. */
internal class FakeLive(val refuseFirst: Boolean = false) : AutoCloseable {
    val server = ServerSocket(0)
    val said = LinkedBlockingQueue<JSONObject>()
    val paths = LinkedBlockingQueue<String>()
    @Volatile var out: OutputStream? = null
    @Volatile var conns = 0
    val port get() = server.localPort

    init {
        Thread({
            while (!server.isClosed) {
                val s = runCatching { server.accept() }.getOrNull() ?: break
                conns++
                Thread({ serve(s, refuseFirst && conns == 1) }, "fake-live").apply { isDaemon = true }.start()
            }
        }, "fake-live-accept").apply { isDaemon = true }.start()
    }

    private fun serve(s: Socket, refuse: Boolean) {
        val input = s.getInputStream(); val o = s.getOutputStream()
        val head = StringBuilder()
        while (!head.endsWith("\r\n\r\n")) head.append(input.read().toChar())
        paths += head.lineSequence().first().split(" ")[1]
        val key = head.lineSequence().first { it.startsWith("Sec-WebSocket-Key:", true) }.substringAfter(":").trim()
        val accept = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray()))
        o.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n".toByteArray()); o.flush()
        if (refuse) {
            // a free key on the first model: turned away right after the setup
            readFrame(input)
            o.write(byteArrayOf(0x88.toByte(), 2, 0x03, 0xF0.toByte())); o.flush()    // 1008
            s.close(); return
        }
        out = o
        while (true) {
            val f = readFrame(input) ?: break
            if (f.first == 8) { runCatching { o.write(byteArrayOf(0x88.toByte(), 0)); o.flush() }; break }
            if (f.first == 1) said += JSONObject(String(f.second, Charsets.UTF_8))
        }
        runCatching { s.close() }
    }

    private fun readFrame(i: InputStream): Pair<Int, ByteArray>? {
        val b0 = i.read(); if (b0 < 0) return null
        val b1 = i.read()
        var n = (b1 and 0x7F).toLong()
        if (n == 126L) n = ((i.read() shl 8) or i.read()).toLong()
        else if (n == 127L) { n = 0; repeat(8) { n = (n shl 8) or i.read().toLong() } }
        val mask = ByteArray(4) { i.read().toByte() }
        val d = ByteArray(n.toInt()); var got = 0
        while (got < d.size) got += i.read(d, got, d.size - got)
        for (k in d.indices) d[k] = (d[k].toInt() xor mask[k and 3].toInt()).toByte()
        return (b0 and 0x0F) to d
    }

    fun send(j: String) {
        val d = j.toByteArray(); val o = out!!
        synchronized(o) {
            val h = ByteArrayOutputStream()
            h.write(0x81)
            when { d.size < 126 -> h.write(d.size); d.size < 65536 -> { h.write(126); h.write(d.size shr 8); h.write(d.size and 0xFF) }
                else -> { h.write(127); for (k in 7 downTo 0) h.write(((d.size.toLong() shr (8 * k)) and 0xFF).toInt()) } }
            o.write(h.toByteArray()); o.write(d); o.flush()
        }
    }

    fun next(timeoutS: Long = 5, want: (JSONObject) -> Boolean): JSONObject {
        val until = System.currentTimeMillis() + timeoutS * 1000
        while (System.currentTimeMillis() < until) {
            val j = said.poll(200, TimeUnit.MILLISECONDS) ?: continue
            if (want(j)) return j
        }
        throw AssertionError("nothing like that from the app")
    }

    override fun close() { runCatching { server.close() } }
}

/** A speaker that plays in real time, and a microphone that hears a steady hum. */
internal class FakeAudio(override val oneWay: Boolean) : VoiceAudio {
    @Volatile var written = 0L
    @Volatile var startedAt = 0L
    @Volatile var flushedAt = -1L
    @Volatile var skip = 0L
    @Volatile var micOn = false
    @Volatile var closed = false
    var flushes = 0
    override fun startMic(onChunk: (ByteArray) -> Unit): Boolean {
        micOn = true
        Thread({
            var t = 0
            while (micOn) {
                val c = ByteArray(1280)
                for (k in 0 until 640) { val v = (4000 * sin(2 * PI * 220 * (t + k) / 16000.0)).toInt(); c[2 * k] = v.toByte(); c[2 * k + 1] = (v shr 8).toByte() }
                t += 640
                onChunk(c); Thread.sleep(40)
            }
        }, "fake-mic").apply { isDaemon = true }.start()
        return true
    }
    override fun stopMic() { micOn = false }
    override fun play(pcm: ByteArray) { if (startedAt == 0L) startedAt = System.currentTimeMillis(); written += pcm.size / 2 }
    override fun flush() { flushes++; skip = written - playedRaw() }
    private fun playedRaw(): Long = if (startedAt == 0L) 0 else ((System.currentTimeMillis() - startedAt) * 24L).coerceAtMost(written)
    override fun heard(): Long = minOf(written, playedRaw() + skip)
    override fun close() { closed = true }
}


/** [ms] of a floof's voice, [loud] (of 32767) as a 180 Hz hum, 24 kHz, as base64. */
internal fun voice(ms: Int, loud: Int): String {
    val n = 24 * ms
    val b = ByteArray(n * 2)
    for (k in 0 until n) { val v = (loud * sin(2 * PI * 180 * k / 24000.0)).toInt(); b[2 * k] = v.toByte(); b[2 * k + 1] = (v shr 8).toByte() }
    return Base64.getEncoder().encodeToString(b)
}

