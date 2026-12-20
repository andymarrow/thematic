package app.thematic

import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Outfits
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.character.Wilds
import app.thematic.core.Settings
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.net.Account
import app.thematic.net.Notes
import app.thematic.net.Pass
import app.thematic.net.Supa
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** What's free, what the pass opens, what people keep, and how the app learns who has paid. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PassTest {
    private lateinit var server: FakeHttp
    private val seen = CopyOnWriteArrayList<String>()
    private var pass = """{"on":false,"since":null,"admin":false}"""
    private var passCode = 200
    private var notesToday = 0
    @Volatile private var shop: String? = null
    @Volatile private var giveMissing = false
    @Volatile private var picsMissing = false

    @Before fun setUp() {
        server = FakeHttp { _, path, headers, body, reply ->
            seen += "$path auth=${headers["authorization"] ?: "-"} $body"
            when (path) {
                "/rest/v1/rpc/my_pass" -> reply(passCode, if (passCode == 200) pass else """{"code":"PGRST202","message":"Could not find the function"}""")
                "/rest/v1/rpc/note_send" ->
                    if (picsMissing && JSONObject(body).has("pics")) reply(404, """{"code":"PGRST202","message":"Could not find the function public.note_send"}""")
                    else if (++notesToday > 5) reply(400, """{"code":"P0001","message":"limit"}""") else reply(204, "")
                "/rest/v1/rpc/notes_list" -> reply(200, """[{"id":9,"kind":"wish","body":"A sloth","app":"0.8.4","at":"2026-12-14T08:00:00+00:00","done":false,"from":"ann","pass":true,"pics":[31,32]},
                    {"id":4,"kind":"feedback","body":"Too loud","app":null,"at":"2026-12-13T08:00:00+00:00","done":true,"from":null,"pass":false}]""")
                "/rest/v1/rpc/inbox_counts" -> reply(200, """{"open":1,"wishes":1,"players":12,"passes":3}""")
                "/rest/v1/rpc/pass_gift" -> reply(204, "")
                "/rest/v1/rpc/pass_give" ->
                    if (giveMissing) reply(404, """{"code":"PGRST202","message":"Could not find the function public.pass_give"}""")
                    else reply(200, if (JSONObject(body).getString("who").lowercase().contains("friend")) """{"how":"waiting"}""" else """{"how":"given"}""")
                "/app.json" -> if (shop == null) reply(500, "oops") else reply(200, shop!!)
                else -> reply(404, "{}")
            }
        }
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        Store.init(ctx); Account.init(ctx)
        Supa.base = "http://127.0.0.1:${server.port}"; Supa.key = "test-key"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        Supa.setSession(null)
        Pass.use(false)
        Store.update { Settings(onboarded = true) }
    }

    @After fun tearDown() { server.close(); Supa.setSession(null); Pass.use(true); Store.update { Settings(onboarded = true) } }

    private fun signIn(user: String = "user-1") = Supa.setSession(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 3600, user))

    @Test fun plentyIsFree() {
        assertFalse(Pass.has)
        for (id in Pass.freePacks) { assertNotNull("$id is a real pack", Packs.byId(id)); assertTrue(Pass.packOpen(id)) }
        for (id in Pass.freeOutfits) assertNotNull("$id is a real outfit", Outfits.byId(id))
        assertEquals("everyone's first pack is free", "midnight", Packs.all.first { it.id in Pass.freePacks && it.id == "midnight" }.id)
        assertTrue(Pass.outfitOpen(null)); assertTrue(Pass.outfitOpen(Outfits.NONE)); assertTrue(Pass.outfitOpen("party"))
        assertTrue(Pass.lookOpen("sweet")); assertTrue(Pass.lookOpen("arcade"))
        assertEquals(4, Pass.friendsMax); assertEquals(2f, Pass.sizeMax, 0f)
        // a whole pack fits in a free squad
        assertTrue(Packs.all.all { it.members.size <= Pass.FREE_FRIENDS })
        // creatures from boxes are never behind the pass
        assertTrue(Pass.memberOpen(Wilds.all.first().id))
    }

    @Test fun noLocksUntilThePassIsOnSale() = runBlocking {
        Pass.use(on = false, selling = false)
        assertTrue("nowhere to buy one: everything is open", Pass.has)
        assertTrue(Packs.all.all { Pass.packOpen(it.id) }); assertEquals(Store.SQUAD_MAX, Pass.friendsMax)
        Pass.shopUrl = "http://127.0.0.1:${server.port}/app.json"
        // the website can't be read: nothing changes
        Pass.look(force = true)
        assertFalse(Pass.selling); assertNull(Pass.newer)
        // on sale, and the same app version as this one
        shop = """{"selling":true,"version":"${BuildConfig.VERSION_NAME}","code":${BuildConfig.VERSION_CODE}}"""
        Pass.look(force = true)
        assertTrue(Pass.selling); assertFalse(Pass.has); assertNull("this is the newest", Pass.newer)
        assertFalse(Pass.packOpen("chillclub"))
        // a newer Mac app is out: the phone doesn't care
        shop = """{"selling":true,"version":"${BuildConfig.VERSION_NAME}","code":${BuildConfig.VERSION_CODE},"mac":{"version":"9.9.9","code":999999}}"""
        Pass.look(force = true)
        assertNull("the Mac's line is the Mac's", Pass.newer)
        // a newer app is out
        shop = """{"selling":true,"version":"9.9.9","code":${BuildConfig.VERSION_CODE + 1}}"""
        Pass.look(force = true)
        assertEquals("9.9.9", Pass.newer)
        // sales switched off again: the locks go
        shop = """{"selling":false,"version":"9.9.9","code":${BuildConfig.VERSION_CODE + 1}}"""
        Pass.look(force = true)
        assertTrue(Pass.has)
        assertTrue("only the address is asked for, nothing about the person", seen.filter { it.startsWith("/app.json") }.all { it == "/app.json auth=- " })
    }

    @Test fun theRestWaitsForThePass() {
        val locked = Packs.all.filter { !Pass.packOpen(it.id) }
        assertEquals(Packs.all.size - Pass.freePacks.size, locked.size)
        assertTrue(locked.size >= 20)
        assertFalse(Pass.memberOpen(Packs.byId("chillclub")!!.members.first().id))
        assertFalse(Pass.outfitOpen("royal")); assertFalse(Pass.lookOpen("street")); assertFalse(Pass.lookOpen("paper"))
        Pass.use(true)
        assertTrue(Packs.all.all { Pass.packOpen(it.id) })
        assertTrue(Outfits.all.all { Pass.outfitOpen(it.id) })
        assertEquals(Store.SQUAD_MAX, Pass.friendsMax); assertEquals(Engine.MAX_GROW, Pass.sizeMax, 0f)
    }

    @Test fun whatSomeoneHadBeforeStaysTheirs() {
        val capy = Packs.byId("chillclub")!!.members
        val hero = Packs.byId("heroes")!!.members.first()
        val before = Settings(
            packId = "chillclub", squad = capy.map { SquadSlot(it.id, it.spot) } + SquadSlot(hero.id, Spot.ROAM, size = 6f),
            outfits = mapOf(capy[0].id to "royal", capy[1].id to Outfits.NONE), theme = "street", themePicked = true, onboarded = true,
        )
        val kept = Pass.keepsOf(before)
        assertEquals(setOf("pack:chillclub", "pack:heroes", "outfit:royal", "look:street"), kept)
        val s = before.copy(kept = kept)
        assertTrue(Pass.packOpen("chillclub", s)); assertTrue(Pass.packOpen("heroes", s)); assertFalse(Pass.packOpen("court", s))
        assertTrue(Pass.outfitOpen("royal", s)); assertFalse(Pass.outfitOpen("knight", s))
        assertTrue(Pass.lookOpen("street", s)); assertFalse(Pass.lookOpen("paper", s))
        // someone new keeps nothing but what's free
        assertEquals(emptySet<String>(), Pass.keepsOf(Settings()))
    }

    @Test fun aFifthFriendNeedsThePass() {
        Store.wearPack("midnight")
        assertEquals(4, Store.settings.value.squad.size)
        Store.addToSquad(Packs.byId("pond")!!.members.map { it.id })
        assertEquals("no room without the pass", 4, Store.settings.value.squad.size)
        Pass.use(true)
        Store.addToSquad(Packs.byId("pond")!!.members.map { it.id })
        assertEquals(8, Store.settings.value.squad.size)
        // losing the pass takes nobody away
        Pass.use(false)
        assertEquals(8, Store.settings.value.squad.size)
    }

    @Test fun theServerSaysWhoHasPaid() = runBlocking {
        assertFalse("signed out: no pass, and nothing is asked", Pass.refresh())
        assertTrue(seen.isEmpty())
        assertNull(Pass.payIntent())
        signIn()
        assertFalse(Pass.refresh())
        pass = """{"on":true,"since":"2026-12-14T08:00:00+00:00","admin":true}"""
        assertTrue(Pass.refresh())
        assertTrue(Pass.on); assertTrue(Pass.admin); assertTrue(Pass.has)
        assertTrue(seen.last().startsWith("/rest/v1/rpc/my_pass auth=Bearer access-1"))
        // a server that hasn't been set up for passes yet, or no internet: what was known stands
        passCode = 404
        assertTrue(Pass.refresh())
        server.close()
        assertTrue(Pass.refresh())
        // signing out leaves the pass with the account
        Account.clear()
        assertFalse(Pass.on); assertFalse(Pass.admin)
    }

    @Test fun payingHappensOnTheWebsiteForThisAccount() {
        signIn("7b0e7f0e-1111-4222-8333-444455556666")
        val u = Pass.payIntent()!!.data!!
        assertEquals("floofs-world.miheretab.space", u.host)
        assertEquals("/pay", u.path)
        assertEquals("7b0e7f0e-1111-4222-8333-444455556666", u.getQueryParameter("u"))
        assertEquals("only the account id goes along", setOf("u"), u.queryParameterNames)
        assertTrue(Pass.isReturn(android.net.Uri.parse("floofs://unlocked")))
        assertFalse(Pass.isReturn(android.net.Uri.parse("floofs://auth?code=1")))
        assertFalse(Supa.isReturn(android.net.Uri.parse("floofs://unlocked")))
    }

    @Test fun anyoneCanWriteInSignedInOrNot() = runBlocking {
        Notes.send(wish = true, body = "  A sleepy sloth in a scarf  ", version = "0.8.4")
        val sent = seen.last()
        assertTrue(sent, sent.startsWith("/rest/v1/rpc/note_send auth=- "))
        val j = JSONObject(sent.substringAfter("auth=- "))
        assertEquals("wish", j.getString("kind")); assertEquals("A sleepy sloth in a scarf", j.getString("body")); assertEquals("0.8.4", j.getString("app"))
        val device = j.getString("device")
        assertTrue(device.length >= 32)
        signIn()
        Notes.send(wish = false, body = "x".repeat(5000), version = "0.8.4")
        val j2 = JSONObject(seen.last().substringAfter("auth=Bearer access-1 "))
        assertEquals("feedback", j2.getString("kind")); assertEquals(Notes.MAX, j2.getString("body").length)
        assertEquals("the same phone both times", device, j2.getString("device"))
        repeat(3) { Notes.send(true, "more", "0.8.4") }
        try { Notes.send(true, "one too many", "0.8.4"); fail("should have been turned down") } catch (f: Supa.Fail) { assertEquals("limit", f.key) }
        assertEquals("That's plenty for today. Try again tomorrow.", app.thematic.ui.wishSorry("limit"))
    }

    @Test fun picturesGoWithTheNote() = runBlocking {
        val a = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 1, 2, 3)
        Notes.send(wish = true, body = "", version = "1.3.0", pics = listOf(a, a, a, a))
        val j = JSONObject(seen.last().substringAfter("auth=- "))
        val pics = j.getJSONArray("pics")
        assertEquals("three at most", 3, pics.length())
        assertEquals("/9j/AQID", pics.getString(0))
        assertEquals("", j.getString("body"))
        // no pictures: the same call as before, so older servers take it
        Notes.send(wish = true, body = "A hat", version = "1.3.0")
        assertFalse(JSONObject(seen.last().substringAfter("auth=- ")).has("pics"))
        // a server that hasn't had notes_pics.sql: the words still go
        picsMissing = true
        Notes.send(wish = true, body = "A hat like this", version = "1.3.0", pics = listOf(a))
        assertEquals("A hat like this", JSONObject(seen.last().substringAfter("auth=- ")).getString("body"))
        assertFalse(JSONObject(seen.last().substringAfter("auth=- ")).has("pics"))
        try { Notes.send(true, "", "1.3.0", listOf(a)); fail("nothing to send without the pictures") } catch (f: Supa.Fail) { assertEquals("missing", f.key) }
    }

    @Test fun theInboxReadsWhatTheServerSends() = runBlocking {
        signIn()
        val notes = Notes.list(openOnly = true)
        assertEquals(2, notes.size)
        assertTrue(notes[0].wish); assertEquals("A sloth", notes[0].body); assertEquals("ann", notes[0].from); assertTrue(notes[0].pass); assertTrue(notes[0].at > 0)
        assertFalse(notes[1].wish); assertNull(notes[1].from); assertNull(notes[1].app); assertTrue(notes[1].done)
        assertEquals(listOf(31L, 32L), notes[0].pics); assertEquals("older servers send none", emptyList<Long>(), notes[1].pics)
        assertEquals(Notes.Counts(1, 1, 12, 3), Notes.counts())
        Notes.gift("@Ann ", true)
        assertEquals("ann", JSONObject(seen.last().substringAfter("access-1 ")).getString("handle"))
    }

    @Test fun whoeverRunsFloofsHasEverythingAndGivesThePass() = runBlocking {
        Pass.use(on = false, admin = false, selling = true)
        assertFalse("a player without the pass meets the locks", Pass.has)
        Pass.use(on = false, admin = true, selling = true)
        assertTrue("whoever runs Floofs never does", Pass.has)
        signIn()
        // by email, even before they have an account
        assertEquals("waiting", Notes.give(" New@Friend.com ", true))
        val j = JSONObject(seen.last().substringAfter("access-1 "))
        assertEquals("New@Friend.com", j.getString("who")); assertTrue(j.getBoolean("give"))
        assertEquals("It's theirs once they sign in with new@friend.com.", app.thematic.ui.passWords("waiting", "New@Friend.com"))
        // by Floofs name
        assertEquals("given", Notes.give("@ann", true))
        assertEquals("@ann has the pass.", app.thematic.ui.passWords("given", "@ann"))
        assertEquals("@ann paid for it, so it stays.", app.thematic.ui.passWords("paid", "ann"))
        // a database that hasn't had its update yet: names still work the old way, emails say what's missing
        giveMissing = true
        assertEquals("ended", Notes.give("@Ann", false))
        assertTrue(seen.last().startsWith("/rest/v1/rpc/pass_gift"))
        try { Notes.give("new@friend.com", true); fail("needs the update") } catch (f: Supa.Fail) { assertEquals("missing", f.key) }
    }
}
