package app.thematic.desktop

import java.io.ByteArrayOutputStream
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * The desktop's message bus (D-Bus), which Linux panels and desktops use to talk to apps: the tray icon and its
 * menu, notifications, "the screen is locked". Just the parts Floofs needs, written here rather than taken from a
 * library: one connection to the person's own session bus, calls with replies, signals, and objects of Floofs' own
 * that the panel can call (the tray icon).
 *
 * Values: Byte (y), Boolean (b), Int (i, u), Long (x, t), Double (d), String (s), [Path] (o), [Sig] (g),
 * [Variant] (v), ByteArray (ay), List (arrays and structs), Map (dictionaries).
 */
class Bus private constructor(private val ch: SocketChannel) {
    data class Path(val p: String)
    data class Sig(val s: String)
    data class Variant(val sig: String, val value: Any?)

    /** A message: a call, a reply, an error or a signal. */
    class Msg(
        val type: Int, val serial: Int, val path: String?, val iface: String?, val member: String?, val error: String?,
        val replyTo: Int, val dest: String?, val sender: String?, val sig: String, val body: List<Any?>,
    )

    /** What an object of Floofs' own answers: a reply (its signature and values) or an error name. */
    class Answer(val sig: String, val values: List<Any?>, val error: String? = null)

    private val serial = AtomicInteger(0)
    private val pending = ConcurrentHashMap<Int, CompletableFuture<Msg>>()
    private val signals = CopyOnWriteArrayList<(Msg) -> Unit>()
    private val heard = java.util.concurrent.Executors.newSingleThreadExecutor { r -> Thread(r, "floofs-bus-signals").also { it.isDaemon = true } }
    private val objects = ConcurrentHashMap<String, (Msg) -> Answer?>()
    @Volatile private var open = true
    var name: String = ""
        private set

    // ---------------------------------------------------------------- calls and signals

    /** Calls a method and waits for its reply (null when it failed, or took longer than [timeoutMs]). */
    fun call(dest: String, path: String, iface: String, member: String, sig: String = "", vararg args: Any?, timeoutMs: Long = 2000): Msg? {
        val s = serial.incrementAndGet()
        val f = CompletableFuture<Msg>()
        pending[s] = f
        if (!send(1, 0, s, path, iface, member, dest, null, 0, sig, args.toList())) { pending.remove(s); return null }
        val r = runCatching { f.get(timeoutMs, TimeUnit.MILLISECONDS) }.getOrNull()
        pending.remove(s)
        if (r != null && r.type == 3) {
            // "not here" answers are expected while finding the way (KWin 5 or 6, GNOME or KDE): only others are news
            val quiet = listOf("UnknownMethod", "ServiceUnknown", "UnknownObject", "NotSupported", "UnknownInterface").any { r.error?.endsWith(it) == true }
            if (!quiet) Log.w("bus: $member: ${r.error} ${r.body.firstOrNull() ?: ""}")
            return null
        }
        return r
    }

    /** Calls a method without waiting for a reply. */
    fun tell(dest: String, path: String, iface: String, member: String, sig: String = "", vararg args: Any?) {
        send(1, 2 /* no reply expected */, serial.incrementAndGet(), path, iface, member, dest, null, 0, sig, args.toList())
    }

    /** Sends a signal from one of Floofs' objects. */
    fun emit(path: String, iface: String, member: String, sig: String = "", vararg args: Any?) {
        send(4, 0, serial.incrementAndGet(), path, iface, member, null, null, 0, sig, args.toList())
    }

    /** Listens to signals matching [rule] (the bus's match rule syntax). */
    fun listen(rule: String, f: (Msg) -> Unit) {
        signals += f
        tell("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "AddMatch", "s", rule)
    }

    /** Puts one of Floofs' objects on the bus at [path]; [f] answers its calls (null: "no such method"). */
    fun export(path: String, f: (Msg) -> Answer?) { objects[path] = f }

    fun unexport(path: String) { objects.remove(path) }

    /** Asks for a well-known name (true when Floofs has it). */
    fun own(n: String): Boolean {
        val r = call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "RequestName", "su", n, 4 /* do not queue */)
        val code = (r?.body?.firstOrNull() as? Number)?.toInt() ?: return false
        return code == 1 || code == 4
    }

    fun release(n: String) {
        call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "ReleaseName", "s", n)
    }

    /** Whether someone owns [n] just now. */
    fun hasOwner(n: String): Boolean {
        val r = call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "NameHasOwner", "s", n)
        return r?.body?.firstOrNull() == true
    }

    /** A property of someone else's object. */
    fun property(dest: String, path: String, iface: String, prop: String): Any? {
        val r = call(dest, path, "org.freedesktop.DBus.Properties", "Get", "ss", iface, prop) ?: return null
        return (r.body.firstOrNull() as? Variant)?.value
    }

    fun close() { open = false; runCatching { ch.close() } }

    // ---------------------------------------------------------------- the wire

    private val writeLock = Any()

    private fun send(type: Int, flags: Int, s: Int, path: String?, iface: String?, member: String?, dest: String?, error: String?, replyTo: Int, sig: String, args: List<Any?>): Boolean {
        if (!open) return false
        return runCatching {
            val body = W()
            if (sig.isNotEmpty()) write(body, sig, args)
            val h = W()
            h.byte('l'.code); h.byte(type); h.byte(flags); h.byte(1)
            h.u32(body.size); h.u32(s)
            val fields = ArrayList<List<Any?>>()
            path?.let { fields += listOf(1.toByte(), Variant("o", Path(it))) }
            iface?.let { fields += listOf(2.toByte(), Variant("s", it)) }
            member?.let { fields += listOf(3.toByte(), Variant("s", it)) }
            error?.let { fields += listOf(4.toByte(), Variant("s", it)) }
            if (replyTo != 0) fields += listOf(5.toByte(), Variant("u", replyTo))
            dest?.let { fields += listOf(6.toByte(), Variant("s", it)) }
            if (sig.isNotEmpty()) fields += listOf(8.toByte(), Variant("g", Sig(sig)))
            write(h, "a(yv)", listOf(fields))
            h.pad(8)
            val all = ByteBuffer.allocate(h.size + body.size)
            all.put(h.bytes()); all.put(body.bytes()); all.flip()
            synchronized(writeLock) { while (all.hasRemaining()) ch.write(all) }
            true
        }.onFailure { if (open) Log.w("bus: send $member: $it") }.getOrDefault(false)
    }

    private fun reader() {
        val head = ByteBuffer.allocate(16)
        while (open) {
            val m = runCatching { readOne(head) }.onFailure { if (open) Log.w("bus: read: $it") }.getOrNull()
            if (m == null) { open = false; break }
            runCatching { dispatch(m) }.onFailure { Log.w("bus: ${m.member}: ${it.stackTraceToString().take(800)}") }
        }
        for (f in pending.values) f.cancel(false)
    }

    private fun readFully(b: ByteBuffer) { while (b.hasRemaining()) if (ch.read(b) < 0) throw java.io.EOFException() }

    private fun readOne(head: ByteBuffer): Msg {
        head.clear(); readFully(head); head.flip()
        val order = if (head.get(0) == 'l'.code.toByte()) ByteOrder.LITTLE_ENDIAN else ByteOrder.BIG_ENDIAN
        head.order(order)
        val bodyLen = head.getInt(4); val fieldsLen = head.getInt(12)
        val rest = ((fieldsLen + 7) / 8) * 8 + bodyLen
        val all = ByteBuffer.allocate(16 + rest).order(order)
        all.put(head.array(), 0, 16)
        val tail = ByteBuffer.allocate(rest)
        readFully(tail)
        all.put(tail.array()); all.flip()
        val r = R(all)
        r.pos = 12
        val fields = read(r, "a(yv)").firstOrNull() as? List<*> ?: emptyList<Any?>()
        val fm = HashMap<Int, Any?>()
        for (f in fields) { val l = f as List<*>; fm[(l[0] as Byte).toInt()] = (l[1] as Variant).value }
        r.align(8)
        val sig = (fm[8] as? Sig)?.s ?: ""
        val body = if (sig.isNotEmpty() && bodyLen > 0) read(r, sig) else emptyList()
        return Msg(
            all.get(1).toInt(), all.getInt(8), (fm[1] as? Path)?.p, fm[2] as? String, fm[3] as? String, fm[4] as? String,
            (fm[5] as? Number)?.toInt() ?: 0, fm[6] as? String, fm[7] as? String, sig, body,
        )
    }

    private fun dispatch(m: Msg) {
        when (m.type) {
            2, 3 -> pending[m.replyTo]?.complete(m)
            // on a thread of their own: a listener may call the bus and wait for the answer, which only this
            // thread can read (the tray registering again when the panel restarts, say)
            4 -> heard.execute { for (f in signals) runCatching { f(m) }.onFailure { Log.w("bus: signal ${m.member}: $it") } }
            1 -> {
                val noReply = false
                val a: Answer? = when {
                    m.iface == "org.freedesktop.DBus.Peer" && m.member == "Ping" -> Answer("", emptyList())
                    m.iface == "org.freedesktop.DBus.Introspectable" && m.member == "Introspect" && objects[m.path] == null ->
                        Answer("s", listOf(introspectTree(m.path ?: "/")))
                    else -> objects[m.path]?.invoke(m)
                }
                if (noReply) return
                val sender = m.sender ?: return
                if (a == null) send(3, 1, serial.incrementAndGet(), null, null, null, sender, "org.freedesktop.DBus.Error.UnknownMethod", m.serial, "s", listOf("no ${m.member} here"))
                else if (a.error != null) send(3, 1, serial.incrementAndGet(), null, null, null, sender, a.error, m.serial, "s", listOf(a.error))
                else send(2, 1, serial.incrementAndGet(), null, null, null, sender, null, m.serial, a.sig, a.values)
            }
        }
    }

    /** For a path above Floofs' objects: just the names of the nodes below it. */
    private fun introspectTree(path: String): String {
        val kids = objects.keys.filter { it.startsWith(if (path == "/") "/" else "$path/") && it != path }
            .map { it.removePrefix(if (path == "/") "/" else "$path/").substringBefore('/') }.toSet()
        return "<!DOCTYPE node PUBLIC \"-//freedesktop//DTD D-BUS Object Introspection 1.0//EN\" \"http://www.freedesktop.org/standards/dbus/1.0/introspect.dtd\">\n<node>" +
            kids.joinToString("") { "<node name=\"$it\"/>" } + "</node>"
    }

    // ---------------------------------------------------------------- writing values

    private class W {
        private val o = ByteArrayOutputStream()
        val size get() = o.size()
        fun bytes(): ByteArray = o.toByteArray()
        fun pad(n: Int) { while (o.size() % n != 0) o.write(0) }
        fun byte(v: Int) = o.write(v)
        fun u32(v: Int) { pad(4); o.write(v and 0xff); o.write((v shr 8) and 0xff); o.write((v shr 16) and 0xff); o.write((v ushr 24) and 0xff) }
        fun u64(v: Long) { pad(8); for (i in 0 until 8) o.write(((v shr (8 * i)) and 0xff).toInt()) }
        fun raw(b: ByteArray) = o.write(b)
        /** Writes a length now, to be filled in later: returns where. */
        fun lenSlot(): Int { pad(4); val at = o.size(); u32(0); return at }
        fun fill(at: Int, v: Int) {
            val b = o.toByteArray()
            b[at] = (v and 0xff).toByte(); b[at + 1] = ((v shr 8) and 0xff).toByte(); b[at + 2] = ((v shr 16) and 0xff).toByte(); b[at + 3] = ((v ushr 24) and 0xff).toByte()
            o.reset(); o.write(b)
        }
    }

    private fun write(w: W, sig: String, values: List<Any?>) {
        var i = 0; var k = 0
        while (i < sig.length) { val e = end(sig, i); put(w, sig.substring(i, e), values.getOrNull(k)); k++; i = e }
    }

    private fun put(w: W, t: String, v: Any?) {
        when (t[0]) {
            'y' -> { w.byte(((v as? Number)?.toInt() ?: 0) and 0xff) }
            'b' -> w.u32(if (v == true) 1 else 0)
            'n', 'q' -> { w.pad(2); val x = (v as Number).toInt(); w.byte(x and 0xff); w.byte((x shr 8) and 0xff) }
            'i', 'u', 'h' -> w.u32((v as Number).toInt())
            'x', 't' -> w.u64((v as Number).toLong())
            'd' -> w.u64(java.lang.Double.doubleToRawLongBits((v as Number).toDouble()))
            's', 'o' -> {
                val b = (if (v is Path) v.p else v.toString()).toByteArray(Charsets.UTF_8)
                w.u32(b.size); w.raw(b); w.byte(0)
            }
            'g' -> { val b = (if (v is Sig) v.s else v.toString()).toByteArray(); w.byte(b.size); w.raw(b); w.byte(0) }
            'v' -> { val x = v as Variant; put(w, "g", Sig(x.sig)); put(w, x.sig, x.value) }
            'a' -> {
                val el = t.substring(1)
                val at = w.lenSlot()
                w.pad(alignOf(el[0]))
                val start = w.size
                when {
                    el == "y" && v is ByteArray -> w.raw(v)
                    el[0] == '{' && v is Map<*, *> -> for ((key, value) in v) put(w, el, listOf(key, value))
                    else -> for (x in (v as? List<*>).orEmpty()) put(w, el, x)
                }
                w.fill(at, w.size - start)
            }
            '(', '{' -> {
                w.pad(8)
                val inner = t.substring(1, t.length - 1)
                write(w, inner, v as List<Any?>)
            }
            else -> error("can't write $t")
        }
    }

    // ---------------------------------------------------------------- reading values

    private class R(val b: ByteBuffer) {
        var pos = 0
        fun align(n: Int) { pos = (pos + n - 1) / n * n }
        fun u8(): Int = b.get(pos++).toInt() and 0xff
        fun i16(): Int { align(2); val v = b.getShort(pos).toInt(); pos += 2; return v }
        fun i32(): Int { align(4); val v = b.getInt(pos); pos += 4; return v }
        fun i64(): Long { align(8); val v = b.getLong(pos); pos += 8; return v }
        fun bytes(n: Int): ByteArray { val a = ByteArray(n); for (k in 0 until n) a[k] = b.get(pos + k); pos += n; return a }
    }

    private fun read(r: R, sig: String): List<Any?> {
        val out = ArrayList<Any?>()
        var i = 0
        while (i < sig.length) { val e = end(sig, i); out += get(r, sig.substring(i, e)); i = e }
        return out
    }

    private fun get(r: R, t: String): Any? = when (t[0]) {
        'y' -> r.u8().toByte()
        'b' -> r.i32() != 0
        'n' -> r.i16()
        'q' -> r.i16() and 0xffff
        'i', 'h' -> r.i32()
        'u' -> r.i32().toLong() and 0xffffffffL
        'x', 't' -> r.i64()
        'd' -> java.lang.Double.longBitsToDouble(r.i64())
        's' -> { val n = r.i32(); val s = String(r.bytes(n), Charsets.UTF_8); r.pos++; s }
        'o' -> { val n = r.i32(); val s = String(r.bytes(n), Charsets.UTF_8); r.pos++; Path(s) }
        'g' -> { val n = r.u8(); val s = String(r.bytes(n)); r.pos++; Sig(s) }
        'v' -> { val s = (get(r, "g") as Sig).s; Variant(s, get(r, s)) }
        'a' -> {
            val n = r.i32()
            val el = t.substring(1)
            r.align(alignOf(el[0]))
            val stop = r.pos + n
            if (el == "y") r.bytes(n)
            else if (el[0] == '{') {
                val m = LinkedHashMap<Any?, Any?>()
                while (r.pos < stop) { val kv = get(r, el) as List<*>; m[kv[0]] = kv[1] }
                m
            } else {
                val l = ArrayList<Any?>()
                while (r.pos < stop) l += get(r, el)
                l
            }
        }
        '(', '{' -> { r.align(8); read(r, t.substring(1, t.length - 1)) }
        else -> error("can't read $t")
    }

    companion object {
        /** Where one complete type in a signature ends. */
        internal fun end(s: String, i: Int): Int = when (s[i]) {
            'a' -> end(s, i + 1)
            '(', '{' -> {
                val close = if (s[i] == '(') ')' else '}'
                var j = i + 1
                while (s[j] != close) j = end(s, j)
                j + 1
            }
            else -> i + 1
        }

        private fun alignOf(c: Char): Int = when (c) {
            'y', 'g', 'v' -> 1
            'n', 'q' -> 2
            'x', 't', 'd', '(', '{' -> 8
            else -> 4
        }

        @Volatile private var session: Bus? = null
        private var tried = false

        /** The person's own session bus (null when there's none: no desktop, or a build machine). */
        @Synchronized fun session(): Bus? {
            session?.let { if (it.open) return it }
            if (tried && session == null) return null
            tried = true
            session = runCatching { connect() }.onFailure { Log.w("bus: no session bus: $it") }.getOrNull()
            return session
        }

        private fun uid(): Long = runCatching {
            File("/proc/self/status").readLines().first { it.startsWith("Uid:") }.split(Regex("\\s+"))[1].toLong()
        }.getOrDefault(0L)

        /** Another bus at [address] (the accessibility bus, say); null when it can't be reached. */
        fun open(address: String): Bus? = runCatching { connect(address) }.onFailure { Log.w("bus: can't open $address: $it") }.getOrNull()

        private fun connect(other: String? = null): Bus {
            if (!realLinux) error("not Linux")
            val addr = other ?: System.getenv("DBUS_SESSION_BUS_ADDRESS").orEmpty()
            val paths = addr.split(';').mapNotNull { a ->
                if (!a.startsWith("unix:")) return@mapNotNull null
                a.removePrefix("unix:").split(',').firstOrNull { it.startsWith("path=") }?.removePrefix("path=")
            }.toMutableList()
            // the usual place on every systemd Linux, for when the address says "abstract" (Java can't open those)
            if (other == null) {
                System.getenv("XDG_RUNTIME_DIR")?.let { paths += "$it/bus" }
                paths += "/run/user/${uid()}/bus"
            }
            val path = paths.firstOrNull { File(it).exists() } ?: error("no bus socket (address '$addr')")
            val ch = SocketChannel.open(StandardProtocolFamily.UNIX)
            ch.connect(UnixDomainSocketAddress.of(path))
            // say who we are: this computer knows the connection's owner, so the bus just checks it
            val hex = uid().toString().toByteArray().joinToString("") { "%02x".format(it) }
            fun line(s: String) { val b = ByteBuffer.wrap(s.toByteArray()); while (b.hasRemaining()) ch.write(b) }
            fun answer(): String {
                val sb = StringBuilder(); val one = ByteBuffer.allocate(1)
                while (true) { one.clear(); if (ch.read(one) < 0) error("bus closed"); val c = one.get(0).toInt().toChar(); if (c == '\n') break; sb.append(c) }
                return sb.toString().trim()
            }
            line("\u0000AUTH EXTERNAL $hex\r\n")
            val ok = answer()
            if (!ok.startsWith("OK")) error("bus said $ok")
            line("BEGIN\r\n")
            val bus = Bus(ch)
            thread(name = "floofs-bus", isDaemon = true) { bus.reader() }
            val hello = bus.call("org.freedesktop.DBus", "/org/freedesktop/DBus", "org.freedesktop.DBus", "Hello") ?: error("no hello")
            bus.name = hello.body.firstOrNull() as? String ?: ""
            Log.w("bus: connected as ${bus.name}")
            return bus
        }
    }
}
