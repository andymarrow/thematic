package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.geometry.Offset
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.character.Wilds
import app.thematic.core.Settings
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.Insights
import app.thematic.net.Pass
import app.thematic.net.Supa
import app.thematic.ui.App
import app.thematic.ui.Sheets
import app.thematic.ui.ThematicTheme
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.sin

/** How Floofs is used: the phone's check-in, and the admin's overview, people list and person page. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class InsightsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private lateinit var server: FakeHttp
    private val seen = CopyOnWriteArrayList<String>()
    @Volatile private var boGifted = false

    private fun fixture(name: String) = javaClass.classLoader!!.getResource("insights/$name.json")!!.readText()
    private fun advance(ms: Long) = repeat(((ms + 15) / 16).toInt()) { rule.mainClock.advanceTimeBy(16) }
    private fun settle(until: () -> Boolean) {
        val end = System.currentTimeMillis() + 8000
        while (!until() && System.currentTimeMillis() < end) { Thread.sleep(30); Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); advance(64) }
        advance(400)
    }
    private fun shot(name: String) {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tagged(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) { rule.onAllNodesWithTag(tag, useUnmergedTree = true).onFirst().performSemanticsAction(SemanticsActions.OnClick) { it() }; advance(900) }
    private fun signIn() = Supa.setSession(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 3600, "7b0e7f0e-1111-4222-8333-444455556666"))

    // ─────────────── a busy month, made up ───────────────

    private val ann = "00000000-0000-0000-0000-00000000000a"
    private val bo = "00000000-0000-0000-0000-00000000000b"

    private fun overview(span: Int): String {
        val today = LocalDate.now(ZoneOffset.UTC)
        fun wave(i: Int, base: Double, amp: Double) = (base + amp * sin(i / 3.0) + i * base / 40).toInt().coerceAtLeast(0)
        val days = JSONArray()
        for (i in 0 until span) {
            days.put(JSONObject().put("d", today.minusDays((span - 1 - i).toLong()).toString())
                .put("active", wave(i, 40.0, 9.0)).put("opens", wave(i, 130.0, 30.0)).put("out", wave(i, 30.0, 6.0))
                .put("phones", wave(i, 6.0, 3.0)).put("signups", wave(i, 3.0, 2.0)).put("passes", if (i % 4 == 0) 1 else 0)
                .put("visits", wave(i, 210.0, 60.0)).put("visitors", wave(i, 70.0, 20.0)).put("downloads", wave(i, 12.0, 5.0))
                .put("found", wave(i, 25.0, 8.0)).put("battles", wave(i, 18.0, 7.0)))
        }
        fun sum(k: String) = (0 until days.length()).sumOf { days.getJSONObject(it).optInt(k) }
        val now = JSONObject()
        for (k in listOf("opens", "phones", "signups", "passes", "visits", "visitors", "downloads", "found", "battles")) now.put(k, sum(k))
        now.put("active", 212).put("checkouts", 21).put("trades", 14).put("wishes", 9)
        val before = JSONObject()
        for (k in now.keys()) before.put(k, (now.getInt(k) * (if (k == "battles") 1.2 else 0.8)).toInt())
        fun counts(vararg p: Pair<String, Int>, n: String = "phones") = JSONArray().apply { for ((id, c) in p) put(JSONObject().put("id", id).put(n, c)) }
        val members = JSONArray().apply {
            val ms = Packs.byId("midnight")!!.members + Packs.byId("catcafe")!!.members.take(2) + Packs.byId("goodboys")!!.members.take(2)
            ms.forEachIndexed { i, m -> put(JSONObject().put("id", m.id).put("pack", Packs.packOf(m.id)!!.id).put("phones", 60 - i * 7)) }
        }
        val species = JSONArray().apply {
            Wilds.all.filterIndexed { i, _ -> i % 5 == 0 }.take(8).forEachIndexed { i, w ->
                put(JSONObject().put("id", w.id).put("tier", w.tier.ordinal).put("owned", 90 - i * 9).put("gold", if (i % 3 == 0) 2 else 0))
            }
        }
        return JSONObject()
            .put("span", span).put("from", today.minusDays(span - 1L).toString()).put("to", today.toString())
            .put("totals", JSONObject().put("accounts", 1284).put("collectors", 1102).put("phones", 2310).put("phones_alone", 1026)
                .put("passes", 87).put("paid", 81).put("waiting", 1).put("today", 52).put("week", 188).put("month", 412)
                .put("creatures", 9120).put("friendships", 455).put("wishes_open", 6))
            .put("now", now).put("before", before).put("days", days)
            .put("packs", counts("midnight" to 88, "catcafe" to 71, "goodboys" to 52, "wild" to 40, "pond" to 22, "bits" to 18, "garage" to 9, "habesha" to 4))
            .put("members", members)
            .put("looks", counts("sweet" to 120, "arcade" to 64, "street" to 21, "paper" to 7))
            .put("versions", counts("0.8.5" to 140, "0.8.4" to 52, "0.8.3" to 20))
            .put("makers", counts("Samsung" to 96, "Google" to 41, "Xiaomi" to 33, "Tecno" to 22, "Oppo" to 12, "Infinix" to 8))
            .put("androids", JSONArray().apply { for ((s, c) in listOf(35 to 61, 34 to 70, 33 to 44, 31 to 20, 29 to 11, 27 to 6)) put(JSONObject().put("sdk", s).put("phones", c)) })
            .put("pages", counts("index" to 3100, "download" to 920, "pricing" to 610, "get" to 380, "u" to 240, "checkout" to 21, "pay" to 30, n = "views"))
            .put("sources", counts("" to 1900, "google.com" to 840, "instagram.com" to 410, "t.co" to 120, "tiktok.com" to 95, n = "views"))
            .put("species", species)
            .put("retention", JSONObject().put("d1", 46).put("d7", 31).put("d30", 18).put("d1_of", 1980).put("d7_of", 1500).put("d30_of", 900))
            .toString()
    }

    private val people = """[
        {"id":"$ann","handle":"ann","name":"Ann Example","email":"ann@example.com","joined":"2026-10-02T09:00:00+00:00","seen":"2026-12-14T08:00:00+00:00","days30":24,"pass":true,"creatures":41,"battles":63,"pack":"midnight"},
        {"id":"$bo","handle":"bo_builds","name":null,"email":"bo@example.com","joined":"2026-11-20T09:00:00+00:00","seen":"2026-12-12T08:00:00+00:00","days30":9,"pass":false,"creatures":7,"battles":2,"pack":"catcafe"},
        {"id":"00000000-0000-0000-0000-00000000000c","handle":null,"name":null,"email":"quiet@example.com","joined":"2026-12-01T09:00:00+00:00","seen":null,"days30":0,"pass":false,"creatures":0,"battles":0,"pack":null}
    ]"""

    private fun person(id: String): String {
        val today = LocalDate.now(ZoneOffset.UTC)
        val days = JSONArray()
        for (i in 0..90) if ((i * 7) % 5 != 0) days.put(JSONObject().put("d", today.minusDays(i.toLong()).toString()).put("opens", (i * 13) % 9).put("out", i % 3 != 0))
        val midnight = Packs.byId("midnight")!!.members
        val wilds = Wilds.all.filter { it.tier.ordinal >= 1 }.take(6)
        val j = JSONObject(fixture("person"))
        return j.put("id", id).put("handle", if (id == ann) "ann" else "bo_builds").put("name", if (id == ann) "Ann Example" else JSONObject.NULL)
            .put("email", if (id == ann) "ann@example.com" else "bo@example.com")
            .put("pass", when {
                id == ann -> JSONObject().put("on", true).put("since", "2026-11-03T10:00:00+00:00").put("source", "polar").put("ref", "x").put("ended", JSONObject.NULL)
                boGifted -> JSONObject().put("on", true).put("since", "2026-12-15T10:00:00+00:00").put("source", "gift").put("ref", JSONObject.NULL).put("ended", JSONObject.NULL)
                else -> JSONObject.NULL
            })
            .put("days", days)
            .put("active", JSONObject().put("days", 74).put("days30", 24).put("opens", 380).put("first", "2026-10-02").put("last", today.toString()))
            .put("packs", JSONArray().put(JSONObject().put("id", "midnight").put("days", 60)).put(JSONObject().put("id", "wild").put("days", 31)).put(JSONObject().put("id", "catcafe").put("days", 12)))
            .put("members", JSONArray().apply { midnight.forEachIndexed { i, m -> put(JSONObject().put("id", m.id).put("pack", "midnight").put("days", 60 - i * 9)) } })
            .put("looks", JSONArray().put(JSONObject().put("id", "arcade").put("days", 50)).put(JSONObject().put("id", "sweet").put("days", 24)))
            .put("phones", JSONArray().put(JSONObject().put("maker", "Samsung").put("model", "Galaxy A15").put("sdk", 34).put("ver", "0.8.5")
                .put("first", "2026-10-02T09:00:00+00:00").put("last", "2026-12-14T08:00:00+00:00").put("look", "arcade")
                .put("squad", JSONArray().apply { midnight.take(3).forEach { put(JSONObject().put("m", it.id).put("p", "midnight")) } })))
            .put("collection", JSONObject().put("total", 41).put("gold", 3).put("kinds", 22).put("found", 37).put("firsts", 2)
                .put("tiers", JSONArray().put(JSONObject().put("tier", 0).put("n", 28)).put(JSONObject().put("tier", 1).put("n", 9)).put(JSONObject().put("tier", 2).put("n", 3)).put(JSONObject().put("tier", 3).put("n", 1)))
                .put("top", JSONArray().apply { wilds.forEachIndexed { i, w -> put(JSONObject().put("id", w.id).put("tier", w.tier.ordinal).put("n", 3 - i % 3).put("gold", if (i == 0) 1 else 0).put("form", i % 2)) } }))
            .put("battles", JSONObject().put("total", 63).put("wins", 38).put("wild", 40).put("friendly", 9)
                .put("recent", JSONArray()
                    .put(JSONObject().put("at", "2026-12-14T07:00:00+00:00").put("wild", false).put("friendly", true).put("won", true).put("started", true).put("foe", bo).put("foe_handle", "bo_builds"))
                    .put(JSONObject().put("at", "2026-12-13T07:00:00+00:00").put("wild", true).put("friendly", false).put("won", false).put("started", true).put("foe", JSONObject.NULL).put("foe_handle", JSONObject.NULL)))
                .put("foes", JSONArray().put(JSONObject().put("id", bo).put("handle", "bo_builds").put("n", 12).put("wins", 7))))
            .put("trades", JSONObject().put("done", 6).put("open", 1).put("said_no", 2).put("partners", JSONArray().put(JSONObject().put("id", bo).put("handle", "bo_builds").put("n", 4))))
            .put("friends", JSONArray().put(JSONObject().put("id", bo).put("handle", "bo_builds").put("since", "2026-11-21T09:00:00+00:00")))
            .put("notes", JSONArray().put(JSONObject().put("at", "2026-12-10T09:00:00+00:00").put("kind", "wish").put("body", "A sleepy sloth in a scarf, please.")))
            .toString()
    }

    @Before fun setUp() {
        server = FakeHttp { _, path, _, body, reply ->
            seen += "$path $body"
            when (path) {
                "/rest/v1/rpc/my_pass" -> reply(200, """{"on":true,"admin":true}""")
                "/rest/v1/rpc/app_ping" -> reply(204, "")
                "/rest/v1/rpc/insights_overview" -> reply(200, overview(JSONObject(body).optInt("span", 30)))
                "/rest/v1/rpc/insights_people" -> reply(200, if (JSONObject(body).optString("q").isNotEmpty()) "[${JSONArray(people).getJSONObject(1)}]" else people)
                "/rest/v1/rpc/insights_person" -> reply(200, person(JSONObject(body).getString("person")))
                "/rest/v1/rpc/pass_give" -> {
                    val give = JSONObject(body).getBoolean("give")
                    boGifted = give
                    reply(200, """{"how":"${if (give) "given" else "ended"}"}""")
                }
                else -> reply(404, """{"message":"no"}""")
            }
        }
        Store.init(rule.activity); Account.init(rule.activity)
        Supa.base = "http://127.0.0.1:${server.port}"; Supa.key = "test-key"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        Supa.setSession(null)
        Sheets.close()
    }

    @After fun tearDown() {
        server.close(); Supa.setSession(null); Pass.use(true); Sheets.close(); Insights.quiet = true; Supa.base = ""
        Store.update { Settings(onboarded = true) }
    }

    private fun start(theme: String) {
        signIn()
        Pass.use(on = true, admin = true)
        Store.update { Settings(onboarded = true, themePicked = true, theme = theme, deviceScanned = true, live = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        advance(1500)
        tap("insights-row")
        settle { tagged("hero-value") }
    }

    // ─────────────── what the server sends, read the way the app reads it ───────────────

    @Test fun readsWhatTheDatabaseSends() {
        // these three files are what supabase/insights.sql returned for the SQL tests' made-up week
        val o = Insights.overviewOf(JSONObject(fixture("overview")))
        assertEquals(7, o.span); assertEquals(7, o.days.size)
        assertEquals(4, o.totals.phones); assertEquals("one account was deleted at the end", 3, o.totals.phonesAlone); assertEquals(4, o.totals.today)
        assertEquals(9, o.now["opens"]); assertEquals(1, o.now["downloads"]); assertEquals(4, o.days.last().active)
        assertTrue(o.members.any { it.id == "midnight.luna" && it.n == 2 && it.extra == "midnight" })
        assertTrue(o.sources.any { it.id == "google.com" && it.n == 2 })
        assertTrue(o.makers.any { it.id == "Google" })
        assertTrue(o.androids.isNotEmpty() && o.androids.all { it.id.toIntOrNull() != null })

        val list = JSONArray(fixture("people")).let { a -> List(a.length()) { Insights.personOf(a.getJSONObject(it)) } }
        assertTrue(list.size >= 5)
        assertTrue(list.any { it.handle == "ann" && it.days30 == 2 && it.joined != null })

        val p = Insights.detailOf(JSONObject(fixture("person")))
        assertEquals("ann", p.handle); assertEquals(2, p.activeDays); assertEquals(5, p.opens)
        assertEquals("Pixel 8", p.phones.single().model); assertEquals("midnight", p.packs.first().id)
        assertEquals(2, p.days.size); assertTrue(p.outDays.isNotEmpty())
        assertNull(p.passSince)
    }

    @Test fun thePhoneChecksInQuietly() {
        Insights.quiet = false
        Store.update { Settings(onboarded = true, theme = "arcade", live = true, squad = listOf(SquadSlot("midnight.mochi", Spot.BATTERY), SquadSlot(Wilds.all.first().id, Spot.CLOCK))) }
        runBlocking { Insights.opened(); Insights.opened() }
        val pings = seen.filter { it.startsWith("/rest/v1/rpc/app_ping") }
        assertEquals("once, however often the app opens in half an hour", 1, pings.size)
        val j = JSONObject(pings.single().substringAfter(' '))
        assertEquals("open", j.getString("what"))
        assertEquals(Pass.device(), j.getString("phone"))
        assertEquals(BuildConfig.VERSION_NAME, j.getString("ver"))
        assertEquals("arcade", j.getString("look"))
        assertEquals(35, j.getInt("sdk"))
        assertTrue(j.getBoolean("live"))
        val squad = j.getJSONArray("squad")
        assertEquals("midnight.mochi", squad.getJSONObject(0).getString("m")); assertEquals("midnight", squad.getJSONObject(0).getString("p"))
        assertEquals("a collected creature counts as collected", "wild", squad.getJSONObject(1).getString("p"))
        // nothing that names the person: no email, no name, no apps
        assertFalse(j.has("email")); assertFalse(j.has("name")); assertFalse(j.toString().contains("@"))

        runBlocking { Insights.out(); Insights.out() }
        assertEquals("characters out: once a day", 1, seen.count { it.startsWith("/rest/v1/rpc/app_ping") && it.contains("\"what\":\"out\"") })

        Insights.quiet = true
        runBlocking { Insights.out() }
        assertEquals(2, seen.count { it.startsWith("/rest/v1/rpc/app_ping") })
    }

    @Test fun onlyTheAdminSeesInsights() {
        signIn()
        Pass.use(on = true, admin = false)
        Store.update { Settings(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2000)
        rule.onAllNodesWithContentDescription("Settings").onFirst().performClick()
        advance(1500)
        assertFalse(tagged("insights-row"))
    }

    @Test fun theOverview() = overviewIn("sweet")
    @Test fun theOverviewInArcade() = overviewIn("arcade")
    @Test fun theOverviewInStreet() = overviewIn("street")
    @Test fun theOverviewInPaper() = overviewIn("paper")

    private fun overviewIn(theme: String) {
        start(theme)
        assertTrue(has("Active phones")); assertTrue(has("212"))
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/insights_overview") && it.contains("\"span\":30") })
        shot("insights-$theme-1")
        // finger on the chart: the day's number
        rule.onNodeWithTag("line-chart", useUnmergedTree = true).performTouchInput { down(Offset(centerX + 120f, centerY - 60f)); moveBy(Offset(-40f, 0f)) }
        settle { tagged("chart-tip") }
        assertTrue("the day's number shows under the finger", tagged("chart-tip"))
        if (theme == "sweet" || theme == "street") shot("insights-$theme-finger")
        rule.onNodeWithTag("line-chart", useUnmergedTree = true).performTouchInput { up() }
        settle { !tagged("chart-tip") }
        assertFalse("and goes when the finger lifts", tagged("chart-tip"))
        // a figure below picks what the chart shows
        tap("metric-visitors")
        assertTrue(has("New visitors"))
        rule.onNodeWithTag("insights-list").performScrollToIndex(2)
        advance(600)
        shot("insights-$theme-2")
        rule.onNodeWithTag("insights-list").performScrollToIndex(4)
        advance(600)
        shot("insights-$theme-3")
        rule.onNodeWithTag("insights-list").performScrollToIndex(7)
        advance(900)
        shot("insights-$theme-4")
        rule.onNodeWithTag("insights-list").performScrollToIndex(10)
        advance(900)
        shot("insights-$theme-5")
        rule.onNodeWithTag("insights-list").performScrollToIndex(0)
        advance(600)
        tap("span-7")
        // wait for the answer, not just the question
        settle { has("vs the week before") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/insights_overview") && it.contains("\"span\":7") })
        assertTrue(has("vs the week before"))
    }

    @Test fun peopleAndOnePerson() {
        start("sweet")
        tap("insights-people")
        settle { tagged("person-$ann") }
        assertTrue(has("@ann")); assertTrue(has("quiet@example.com"))
        shot("insights-people")
        tap("sort-collection")
        settle { seen.any { it.contains("\"sort\":\"collection\"") } }
        rule.onNodeWithTag("people-search", useUnmergedTree = true).performTextInput("bo")
        advance(500)
        // wait for the answer, not just the question
        settle { seen.any { it.contains("\"q\":\"bo\"") } && !tagged("person-$ann") }
        assertFalse("search narrows the list", tagged("person-$ann"))
        tap("person-$bo")
        settle { tagged("person-list") && has("Galaxy A15") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/insights_person") && it.contains(bo) })
        assertTrue(has("Midnight Mews")); assertTrue(has("Days in the app"))
        shot("insights-person-1")
        rule.onNodeWithTag("person-list").performScrollToIndex(4)
        advance(900)
        shot("insights-person-2")
        rule.onNodeWithTag("person-list").performScrollToIndex(7)
        advance(900)
        shot("insights-person-3")
        // the people they play with are a tap away
        tap("friend-$bo")
        settle { seen.count { it.startsWith("/rest/v1/rpc/insights_person") } >= 2 }
    }

    @Test fun givingSomeoneThePass() {
        start("sweet")
        tap("insights-people")
        settle { tagged("person-$bo") }
        tap("person-$bo")
        settle { tagged("person-give") }
        assertFalse("no pass yet", tagged("person-pass"))
        tap("person-give")
        settle { tagged("person-pass") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/pass_give") && it.contains("\"who\":\"bo_builds\"") && it.contains("\"give\":true") })
        assertTrue(has("Pass · gift")); assertTrue(has("Take the pass back"))
        assertFalse("done says so by itself", tagged("person-give-said"))
        shot("insights-person-gift")
        tap("person-give")
        settle { !tagged("person-pass") }
        assertTrue(seen.any { it.startsWith("/rest/v1/rpc/pass_give") && it.contains("\"give\":false") })
        assertTrue(has("Give the pass"))
        // a paid pass ends only with a refund: no button
        tap("person-back")
        settle { tagged("person-$ann") }
        tap("person-$ann")
        settle { has("Pass · paid") }
        assertFalse(tagged("person-give"))
    }
}
