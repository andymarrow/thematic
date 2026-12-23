package app.thematic.net

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * A small WebSocket client (RFC 6455), the same on the phone and the computers, so talking with the floofs needs no
 * extra library: text messages out, text (or binary, read as text) messages in, pings answered, closing said both
 * ways. wss:// checks the server's certificate and name as a browser would.
 */
class WebSock private constructor(private val socket: Socket, private val input: InputStream, private val out: OutputStream) {

    interface Listener {
        fun onMessage(text: String)
        /** The connection ended: [code] as the server said it (1006 when it just went away), and why. */
        fun onClose(code: Int, reason: String)
    }

    @Volatile var open = true
        private set
    private val rnd = SecureRandom()
    private val writing = Any()

    companion object {
        private const val GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"
        /** Biggest message taken in (a few seconds of audio, as text, is far smaller). */
        private const val MAX = 16 shl 20

        /** Opens [url] (ws:// or wss://) and starts reading on a thread of its own. Throws when it can't connect. */
        fun connect(url: String, listener: Listener, timeoutMs: Int = 12_000): WebSock {
            val u = URI(url)
            val secure = when (u.scheme) { "wss" -> true; "ws" -> false; else -> throw IllegalArgumentException("not a websocket address") }
            val host = u.host ?: throw IllegalArgumentException("no host")
            val port = if (u.port > 0) u.port else if (secure) 443 else 80
            val raw = Socket()
            raw.connect(InetSocketAddress(host, port), timeoutMs)
            raw.soTimeout = timeoutMs
            raw.tcpNoDelay = true
            val socket: Socket = if (secure) {
                val s = (SSLSocketFactory.getDefault() as SSLSocketFactory).createSocket(raw, host, port, true) as SSLSocket
                runCatching { s.sslParameters = s.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" } }
                s.startHandshake()
                if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, s.session)) { s.close(); throw javax.net.ssl.SSLException("wrong host") }
                s
            } else raw
            try {
                val input = BufferedInputStream(socket.getInputStream(), 1 shl 16)
                val out = socket.getOutputStream()
                val key = ByteArray(16).also { SecureRandom().nextBytes(it) }.let { Base64.getEncoder().encodeToString(it) }
                val path = (u.rawPath?.ifEmpty { "/" } ?: "/") + (u.rawQuery?.let { "?$it" } ?: "")
                val hostHeader = if ((secure && port == 443) || (!secure && port == 80)) host else "$host:$port"
                out.write(("GET $path HTTP/1.1\r\nHost: $hostHeader\r\nUpgrade: websocket\r\nConnection: Upgrade\r\n" +
                    "Sec-WebSocket-Key: $key\r\nSec-WebSocket-Version: 13\r\nUser-Agent: Floofs\r\n\r\n").toByteArray(Charsets.ISO_8859_1))
                out.flush()
                val head = readHead(input)
                val status = head.lineSequence().firstOrNull().orEmpty()
                if (!status.matches(Regex("HTTP/1\\.[01] 101.*"))) throw java.io.IOException("refused: " + status.take(60))
                val want = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-1").digest((key + GUID).toByteArray(Charsets.ISO_8859_1)))
                val accept = head.lineSequence().drop(1).map { it.split(":", limit = 2) }.filter { it.size == 2 }
                    .firstOrNull { it[0].trim().equals("Sec-WebSocket-Accept", true) }?.get(1)?.trim()
                if (accept != want) throw java.io.IOException("not a websocket")
                socket.soTimeout = 0
                val ws = WebSock(socket, input, out)
                Thread({ ws.read(listener) }, "floofs-websocket").apply { isDaemon = true }.start()
                return ws
            } catch (e: Exception) {
                runCatching { socket.close() }
                throw e
            }
        }

        private fun readHead(input: InputStream): String {
            val b = ByteArrayOutputStream()
            var last4 = 0
            while (true) {
                val c = input.read()
                if (c < 0) throw java.io.EOFException("closed")
                b.write(c)
                last4 = (last4 shl 8) or c
                if (last4 == 0x0D0A0D0A) break
                if (b.size() > 16384) throw java.io.IOException("too long")
            }
            return b.toString("ISO-8859-1")
        }
    }

    /** Sends a text message. False when the connection is gone. */
    fun send(text: String): Boolean = frame(0x1, text.toByteArray(Charsets.UTF_8))

    /** Says goodbye and closes (the reading thread tells the listener). */
    fun close(code: Int = 1000) {
        if (!open) return
        frame(0x8, byteArrayOf((code shr 8).toByte(), code.toByte()))
        open = false
        // (the server answers and closes; if it doesn't, in a moment we do)
        Thread({ Thread.sleep(1500); runCatching { socket.close() } }, "floofs-websocket-close").apply { isDaemon = true }.start()
    }

    private fun frame(op: Int, data: ByteArray): Boolean = synchronized(writing) {
        if (!open && op != 0x8) return false
        try {
            val n = data.size
            val head = ByteArrayOutputStream(14)
            head.write(0x80 or op)
            when {
                n < 126 -> head.write(0x80 or n)
                n < 65536 -> { head.write(0x80 or 126); head.write(n shr 8); head.write(n and 0xFF) }
                else -> { head.write(0x80 or 127); for (i in 7 downTo 0) head.write(((n.toLong() shr (8 * i)) and 0xFF).toInt()) }
            }
            val mask = ByteArray(4).also { rnd.nextBytes(it) }
            head.write(mask)
            val body = ByteArray(n) { (data[it].toInt() xor mask[it and 3].toInt()).toByte() }
            out.write(head.toByteArray()); out.write(body); out.flush()
            true
        } catch (e: Exception) {
            open = false
            false
        }
    }

    private fun read(l: Listener) {
        var code = 1006; var why = ""
        val msg = ByteArrayOutputStream()
        try {
            while (true) {
                val b0 = input.read(); if (b0 < 0) break
                val b1 = input.read(); if (b1 < 0) break
                val fin = b0 and 0x80 != 0
                val op = b0 and 0x0F
                var len = (b1 and 0x7F).toLong()
                if (len == 126L) len = ((need() shl 8) or need()).toLong()
                else if (len == 127L) { len = 0; repeat(8) { len = (len shl 8) or need().toLong() } }
                val masked = b1 and 0x80 != 0
                val mask = if (masked) ByteArray(4) { need().toByte() } else null
                if (len > MAX) throw java.io.IOException("too big")
                val data = ByteArray(len.toInt())
                var got = 0
                while (got < data.size) { val r = input.read(data, got, data.size - got); if (r < 0) throw java.io.EOFException(); got += r }
                if (mask != null) for (i in data.indices) data[i] = (data[i].toInt() xor mask[i and 3].toInt()).toByte()
                when (op) {
                    0x0, 0x1, 0x2 -> {
                        msg.write(data)
                        if (msg.size() > MAX) throw java.io.IOException("too big")
                        if (fin) { val text = msg.toString("UTF-8"); msg.reset(); l.onMessage(text) }
                    }
                    0x8 -> {
                        if (data.size >= 2) { code = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF); why = String(data, 2, data.size - 2, Charsets.UTF_8) }
                        else code = 1005
                        if (open) frame(0x8, data.copyOf(minOf(2, data.size)))
                        break
                    }
                    0x9 -> frame(0xA, data)
                    else -> {}
                }
            }
        } catch (e: Exception) {
            if (why.isEmpty()) why = e.message.orEmpty()
        }
        open = false
        runCatching { socket.close() }
        l.onClose(code, why)
    }

    private fun need(): Int { val c = input.read(); if (c < 0) throw java.io.EOFException(); return c }
}
