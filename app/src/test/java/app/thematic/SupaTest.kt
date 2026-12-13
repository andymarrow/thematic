package app.thematic

import android.net.Uri
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import app.thematic.net.Account
import app.thematic.net.Supa
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList

/** The app's side of sign-in and the database doors, against a stand-in Supabase. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SupaTest {
    private lateinit var server: FakeHttp
    private val seen = CopyOnWriteArrayList<String>()
    private var challenge = ""
    private var access = "access-1"
    private var refreshOk = true
    private var expireNext = false
    private var now = 1_000_000L

    @Before fun setUp() {
        server = FakeHttp { method, path, headers, body, reply ->
            val auth = headers["authorization"]
            seen += "$method $path auth=${auth ?: "-"} key=${headers["apikey"]}"
            fun tokens() = JSONObject().put("access_token", access).put("refresh_token", "refresh-$access")
                .put("expires_in", 3600).put("user", JSONObject().put("id", "user-1")).toString()
            when {
                path.startsWith("/auth/v1/token?grant_type=pkce") -> {
                    val j = JSONObject(body)
                    val v = j.getString("code_verifier")
                    val hashed = Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(v.toByteArray()),
                        Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
                    if (j.getString("auth_code") == "good-code" && hashed == challenge) reply(200, tokens())
                    else reply(400, """{"error":"invalid_grant","error_description":"bad code"}""")
                }
                path.startsWith("/auth/v1/token?grant_type=refresh_token") ->
                    if (refreshOk) { access = "access-2"; reply(200, tokens()) }
                    else reply(400, """{"error_code":"refresh_token_not_found","msg":"Invalid Refresh Token"}""")
                path.startsWith("/auth/v1/logout") -> reply(204, "")
                path == "/rest/v1/rpc/me" -> when {
                    auth != "Bearer $access" || expireNext -> { expireNext = false; reply(401, """{"code":"PGRST303","message":"JWT expired"}""") }
                    else -> reply(200, """{"handle":"ann","public":true,"boxes":2,"next_box":"2026-12-14T08:00:00.123456+00:00","epic_within":7,"secret_within":44,"owned":3,"asks":1,"offers":0,"now":"2026-12-13T20:00:00+00:00"}""")
                }
                path == "/rest/v1/rpc/open_box" -> reply(400, """{"code":"P0001","details":null,"hint":null,"message":"no_boxes"}""")
                path == "/rest/v1/rpc/collection_of" ->
                    if (auth == null) reply(200, """{"handle":"bob","since":"2026-12-01T10:00:00+00:00","creatures":[{"id":7,"kind":"wild.nimbus","tier":3,"gold":true,"form":2,"serial":12,"got_at":"2026-12-02T10:00:00+00:00","trades":1}]}""")
                    else reply(500, "{}")
                path == "/rest/v1/rpc/boom" -> reply(500, """{"code":"XX000","message":"internal"}""")
                else -> reply(404, "{}")
            }
        }
        Supa.init(ApplicationProvider.getApplicationContext())
        Supa.base = "http://127.0.0.1:${server.port}"
        Supa.key = "test-key"
        Supa.clock = { now }
        Supa.forget()
    }

    @After fun tearDown() { server.close(); Supa.forget() }

    private fun signIn() = runBlocking {
        val i = Supa.signInIntent()
        val u = i.data!!
        challenge = u.getQueryParameter("code_challenge")!!
        Supa.finish(Uri.parse("floofs://auth?code=good-code"))
    }

    @Test fun signInUsesTheBrowserAndAProofKey() {
        val u = Supa.signInIntent().data!!
        assertEquals("/auth/v1/authorize", u.path)
        assertEquals("google", u.getQueryParameter("provider"))
        assertEquals("floofs://auth", u.getQueryParameter("redirect_to"))
        assertEquals("s256", u.getQueryParameter("code_challenge_method"))
        assertTrue(u.getQueryParameter("code_challenge")!!.matches(Regex("[A-Za-z0-9_-]{43}")))
        signIn()
        val s = Supa.session.value!!
        assertEquals("access-1", s.access)
        assertEquals("user-1", s.user)
        assertEquals(now + 3600, s.expiresAt)
        assertTrue(seen.any { it.startsWith("POST /auth/v1/token?grant_type=pkce auth=- key=test-key") })
    }

    @Test fun aWrongCodeOrAnErrorDoesNotSignIn() = runBlocking {
        challenge = Supa.signInIntent().data!!.getQueryParameter("code_challenge")!!
        for (u in listOf("floofs://auth?code=other", "floofs://auth?error=access_denied&error_description=no",
                         "floofs://auth#error=server_error", "floofs://auth")) {
            try { Supa.finish(Uri.parse(u)); fail("signed in with $u") } catch (f: Supa.Fail) { }
        }
        assertNull(Supa.session.value)
        assertTrue(Supa.isReturn(Uri.parse("floofs://auth?code=x")))
        assertTrue(!Supa.isReturn(Uri.parse("https://auth?code=x")))
    }

    @Test fun callsCarryTheKeyAndTheSession() = runBlocking {
        signIn()
        val me = Account.me(Supa.rpc("me") as JSONObject)
        assertEquals("ann", me.handle)
        assertEquals(2, me.boxes)
        assertEquals(java.time.Instant.parse("2026-12-14T08:00:00.123Z").toEpochMilli(), me.nextBox)
        assertTrue(seen.last().endsWith("auth=Bearer access-1 key=test-key"))
    }

    @Test fun theDatabaseSaysWhatWentWrongInOneWord() = runBlocking {
        signIn()
        try { Supa.rpc("open_box"); fail() } catch (f: Supa.Fail) { assertEquals("no_boxes", f.key) }
        try { Supa.rpc("boom"); fail() } catch (f: Supa.Fail) { assertEquals("server", f.key) }
        Supa.base = "http://127.0.0.1:1"
        try { Supa.rpc("me"); fail() } catch (f: Supa.Fail) { assertEquals("offline", f.key) }
    }

    @Test fun anOldSessionIsRenewedQuietly() = runBlocking {
        signIn()
        now += 3700                                         // the hour is up
        Supa.rpc("me")
        assertEquals("access-2", Supa.session.value!!.access)
        assertTrue(seen.any { it.startsWith("POST /auth/v1/token?grant_type=refresh_token") })
        assertTrue(seen.last().contains("Bearer access-2"))
        // and if the server turns one down mid-way, renew once and try again
        expireNext = true
        access = "access-3"
        assertNotNull(Supa.rpc("me"))
        assertTrue(seen.last().contains("Bearer access-2"))
    }

    @Test fun aRevokedSessionSignsOut() = runBlocking {
        signIn()
        now += 3700
        refreshOk = false
        try { Supa.rpc("me"); fail() } catch (f: Supa.Fail) { assertEquals("signed_out", f.key) }
        assertNull(Supa.session.value)
    }

    @Test fun visitorsCanLookAtSharedCollections() = runBlocking {
        Account.init(ApplicationProvider.getApplicationContext())
        val shown = Account.collectionOf("bob")
        assertEquals("bob", shown.handle)
        val c = shown.creatures.single()
        assertEquals("wild.nimbus", c.kind)
        assertEquals(3, c.tier)
        assertTrue(c.gold)
        assertEquals(2, c.form)
        assertTrue(seen.last().contains("auth=- key=test-key"))
    }

    @Test fun serverTimesRead() {
        val t = java.time.Instant.parse("2026-12-13T20:04:05.123Z").toEpochMilli()
        assertEquals(t, Account.time("2026-12-13T20:04:05.123456+00:00"))
        assertEquals(t, Account.time("2026-12-13 20:04:05.123456+00"))
        assertEquals(t, Account.time(t))
        assertNull(Account.time(JSONObject.NULL))
    }
}

/** Just enough HTTP/1.1 for the tests: one request per connection. */
class FakeHttp(
    private val handle: (method: String, path: String, headers: Map<String, String>, body: String, reply: (Int, String) -> Unit) -> Unit,
) : AutoCloseable {
    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val port get() = socket.localPort

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val c = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { serve(c) }
            }
        }
    }

    private fun serve(c: Socket) = c.use {
        val inp = c.getInputStream().buffered()
        fun line(): String {
            val b = StringBuilder()
            while (true) { val x = inp.read(); if (x < 0 || x == '\n'.code) break; if (x != '\r'.code) b.append(x.toChar()) }
            return b.toString()
        }
        val (method, path) = line().split(' ').let { it[0] to it[1] }
        val headers = HashMap<String, String>()
        while (true) { val h = line(); if (h.isEmpty()) break; val i = h.indexOf(':'); headers[h.substring(0, i).trim().lowercase()] = h.substring(i + 1).trim() }
        val n = headers["content-length"]?.toInt() ?: 0
        val body = ByteArray(n).also { var o = 0; while (o < n) { val r = inp.read(it, o, n - o); if (r < 0) break; o += r } }.decodeToString()
        handle(method, path, headers, body) { code, text ->
            val b = text.toByteArray()
            val out = c.getOutputStream()
            out.write(("HTTP/1.1 $code X\r\nContent-Type: application/json\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n").toByteArray())
            out.write(b); out.flush()
        }
    }

    override fun close() = socket.close()
}
