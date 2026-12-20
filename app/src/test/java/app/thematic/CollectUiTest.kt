package app.thematic

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performClick
import app.thematic.battle.Battle
import app.thematic.character.Tier
import app.thematic.character.Wilds
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.Supa
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/**
 * The collecting screens as a signed-in player sees them: a pretend server answers with a small
 * collection, two friends, a swap, and a battle the phone really plays.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class CollectUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File("screenshots").apply { mkdirs() }
    private lateinit var server: FakeHttp
    /** Written by the pretend server's thread, read by the test's: keep it thread-safe. */
    private val calls = java.util.concurrent.CopyOnWriteArrayList<String>()

    private fun owned(id: Long, kind: String, form: Int = 1, gold: Boolean = false, serial: Int = 40) = JSONObject()
        .put("id", id).put("kind", kind).put("tier", Wilds.wild(kind)!!.tier.ordinal).put("gold", gold).put("form", form)
        .put("serial", serial).put("found_by", if (id % 3 == 0L) "mika" else JSONObject.NULL)
        .put("got_at", "2026-12-0${1 + id % 8}T10:00:00+00:00").put("trades", 0).put("offered", false).put("grow_at", JSONObject.NULL)

    private fun pick(kind: String, form: Int = 1) = JSONObject().put("kind", kind).put("form", form).put("gold", false)

    // a small collection: most commons, a few rares, one epic, no secret yet
    private val kinds by lazy {
        val by = Wilds.all.groupBy { it.tier }
        by[Tier.COMMON]!!.take(9).map { it.id } + by[Tier.RARE]!!.take(4).map { it.id } + by[Tier.EPIC]!!.take(1).map { it.id }
    }
    private val mine by lazy {
        JSONArray().apply {
            kinds.forEachIndexed { i, k -> put(owned(100L + i, k, form = if (i == 10) 2 else 1, gold = i == 11, serial = 12 + i * 7)) }
            put(owned(200, kinds[0], serial = 301))
        }
    }
    private val me = JSONObject().put("handle", "sam").put("public", true).put("boxes", 2)
        .put("next_box", "2026-12-14T08:00:00+00:00").put("epic_within", 7).put("secret_within", 44)
        .put("owned", 15).put("asks", 1).put("offers", 1).put("now", "2026-12-13T20:00:00+00:00")

    private val epic by lazy { Wilds.all.first { it.tier == Tier.EPIC && it.id != kinds.last() }.id }
    private val rare by lazy { Wilds.all.filter { it.tier == Tier.RARE }[5].id }

    private val fight by lazy {
        val a = listOf(Battle.Pick(kinds[12], 1, false), Battle.Pick(kinds[10], 2, false), Battle.Pick(kinds[13], 1, false))
        val b = listOf(Battle.Pick(rare, 1, false), Battle.Pick(kinds[2], 1, false), Battle.Pick(kinds[5], 2, false))
        // a seed where the player wins, so the happy end is in the pictures
        val seed = (1L..400L).first { Battle.run(it, a, b).winner == 0 }
        Triple(a, b, Battle.run(seed, a, b))
    }

    @Before fun setUp() {
        server = FakeHttp { method, path, _, _, reply ->
            calls += "$method $path"
            val (a, b, r) = fight
            fun team(p: List<Battle.Pick>) = JSONArray().apply { p.forEach { put(pick(it.kind, it.form)) } }
            when (path) {
                "/rest/v1/rpc/me" -> reply(200, me.toString())
                "/rest/v1/rpc/my_creatures" -> reply(200, mine.toString())
                "/rest/v1/rpc/friends" -> reply(200, JSONArray()
                    .put(JSONObject().put("handle", "mika").put("state", "friend").put("since", "2026-12-01T10:00:00+00:00").put("owned", 23))
                    .put(JSONObject().put("handle", "jo_b").put("state", "friend").put("since", "2026-12-05T10:00:00+00:00").put("owned", 9))
                    .put(JSONObject().put("handle", "lena").put("state", "asks_you").put("since", "2026-12-13T10:00:00+00:00").put("owned", 4))
                    .toString())
                "/rest/v1/rpc/my_trades" -> reply(200, JSONArray()
                    .put(JSONObject().put("id", 5).put("status", "open").put("mine", false).put("with", "mika")
                        .put("give", owned(900, rare, serial = 77)).put("want", owned(111, kinds[11]))
                        .put("created_at", "2026-12-13T09:00:00+00:00").put("expires_at", "2026-12-16T09:00:00+00:00"))
                    .put(JSONObject().put("id", 4).put("status", "done").put("mine", true).put("with", "jo_b")
                        .put("give", owned(103, kinds[3])).put("want", owned(901, kinds[9]))
                        .put("created_at", "2026-12-11T09:00:00+00:00").put("expires_at", "2026-12-14T09:00:00+00:00"))
                    .toString())
                "/rest/v1/rpc/my_battles" -> reply(200, JSONObject()
                    .put("team", JSONObject().put("picks", team(a)).put("wins", 7).put("losses", 3))
                    .put("battles", JSONArray()
                        .put(JSONObject().put("id", 31).put("at", "2026-12-13T18:00:00+00:00").put("away", false).put("friendly", false)
                            .put("won", true).put("reward", "box").put("foe", JSONObject().put("handle", JSONObject.NULL).put("wild", true).put("team", team(b))).put("mine", team(a)))
                        .put(JSONObject().put("id", 30).put("at", "2026-12-13T12:00:00+00:00").put("away", true).put("friendly", false)
                            .put("won", false).put("reward", JSONObject.NULL).put("foe", JSONObject().put("handle", "mika").put("wild", false).put("team", team(b.reversed()))).put("mine", team(a)))
                        .put(JSONObject().put("id", 29).put("at", "2026-12-12T12:00:00+00:00").put("away", false).put("friendly", true)
                            .put("won", true).put("reward", JSONObject.NULL).put("foe", JSONObject().put("handle", "jo_b").put("wild", false).put("team", team(listOf(b[1], b[2], a[0])))).put("mine", team(a))))
                    .toString())
                "/rest/v1/rpc/battle_find" -> reply(200, JSONObject().put("token", "t-1").put("chance", 0.47)
                    .put("foe", JSONObject().put("handle", JSONObject.NULL).put("wild", true).put("team", team(b))).toString())
                "/rest/v1/rpc/battle_start" -> reply(200, JSONObject().put("id", 32).put("won", r.winner == 0).put("rounds", r.rounds)
                    .put("reward", "box").put("log", JSONArray(Battle.toJson(r.log))).put("mine", team(a))
                    .put("foe", JSONObject().put("handle", JSONObject.NULL).put("wild", true).put("team", team(b))).put("me", me).toString())
                "/rest/v1/rpc/open_box" -> reply(200, owned(300, epic, serial = 4).put("new", true).put("me", JSONObject(me.toString()).put("boxes", 1)).toString())
                "/rest/v1/rpc/collection_of" -> reply(200, JSONObject().put("handle", "mika").put("since", "2026-12-01T10:00:00+00:00")
                    .put("creatures", JSONArray().apply {
                        Wilds.all.filter { it.tier != Tier.SECRET }.shuffled(java.util.Random(4)).take(14).forEachIndexed { i, w -> put(owned(500L + i, w.id)) }
                        put(owned(520, rare))
                    }).toString())
                else -> reply(404, "{}")
            }
        }
        Supa.init(rule.activity)
        Supa.base = "http://127.0.0.1:${server.port}"
        Supa.key = "test-key"
        Supa.clock = { System.currentTimeMillis() / 1000 }
        Supa.use(Supa.Session("access-1", "refresh-1", System.currentTimeMillis() / 1000 + 86_400, "user-1"))
        Account.init(rule.activity)
        Account.clear()
        Account.lineup = listOf(112L, 110L, 113L)
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, theme = "sweet", themePicked = true, live = false) }
    }

    @After fun tearDown() {
        app.thematic.ui.Sheets.close()
        Supa.forget()
        Account.clear()
        Supa.base = ""
        server.close()
    }

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            rule.mainClock.advanceTimeBy(16); left -= 16
            if (left % 160 == 0L) { Thread.sleep(2); shadowOf(Looper.getMainLooper()).idle() }
        }
    }

    /** Waits (in app time and real time) for the pretend server's answers to land on screen. */
    private fun until(what: String, ms: Long = 8000, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (!ok()) {
            if (System.currentTimeMillis() >= end) throw AssertionError("waited for $what; calls: $calls")
            Thread.sleep(15); shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(32)
        }
    }

    /** Pictures of creatures are drawn off the main thread: give them real time to land. */
    private fun settle() {
        repeat(30) { Thread.sleep(50); shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(48) }
    }

    private fun has(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun desc(d: String) = rule.onAllNodesWithContentDescription(d).fetchSemanticsNodes().isNotEmpty()
    private fun click(text: String) = rule.onAllNodesWithText(text, substring = true).onFirst().performClick()
    private fun tap(d: String) = rule.onAllNodesWithContentDescription(d).onFirst().performClick()

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true)
        FileOutputStream(File(dir, "collect-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun collectingBattlingAndSwapping() {
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        assertTrue("the Collect tab is there once the app can sign in", desc("Collect"))
        tap("Collect")
        until("the collection") { has("of ${Wilds.all.size}") }
        advance(1500)
        settle()
        shot("01-home")

        // one of yours
        rule.onNodeWithTag("collect").performScrollToKey(kinds[10])
        advance(600)
        shot("01b-rares")
        tap(Wilds.wild(kinds[10])!!.name)
        advance(1500)
        shot("02-creature")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(600)
        rule.onNodeWithTag("collect").performScrollToIndex(0)
        advance(400)

        // a box: three taps, then the lid comes off
        click("Open")
        advance(800)
        shot("03-box")
        tap("Box"); advance(400)
        shot("03b-box-one-tap")
        repeat(2) { tap("Box"); advance(400) }
        until("the box's creature") { has(Wilds.wild(epic)!!.name) }
        advance(2200)
        shot("04-box-open")
        click("Keep")
        advance(800)
        rule.onNodeWithTag("collect").performScrollToIndex(0)
        advance(400)

        // the team and a battle
        tap("Your team")
        advance(1200)
        settle()
        shot("05-team")
        click("Done")
        advance(600)
        click("Battle")
        until("the battle page") { has("Find a match") }
        // the first time: what a battle is, as a picture, and one button
        until("the battle's picture guide") { has("OK") }
        advance(5200)
        settle()
        shot("06a-battle-intro")
        click("OK")
        advance(600)
        until("the last battles") { has("Recent") }
        advance(1200)
        settle()
        shot("06-arena")
        click("Find a match")
        until("a match") { has("Wild team") && has("vs") }
        settle()
        shot("07-match")
        rule.onAllNodesWithText("Battle").onLast().performClick()
        until("the battle") { desc("Battle") }
        advance(9000)
        shot("08-fight")
        tap("Faster")
        advance(4000)
        shot("09-fight-later")
        click("Skip")
        advance(3500)
        until("the end") { has("You won!") || has("So close") }
        advance(600)
        shot("10-result")
        click("Done")
        advance(600)
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(900)

        // friends, an ask, a swap
        tap("Friends")
        until("friends") { has("@mika") && has("You give") }
        advance(1200)
        settle()
        shot("11-friends")
        click("@jo_b")
        until("a friend's collection") { has("of ${Wilds.all.size}") }
        advance(1500)
        settle()
        shot("12-friend")
        rule.onNodeWithTag("friend-grid").performScrollToKey(520L)
        advance(400)
        tap(Wilds.wild(rare)!!.name)
        advance(1200)
        settle()
        shot("13-offer")
    }

    /** The collection card someone posts: their name, how many, their six best. */
    @Test
    fun collectionCard() {
        val ctx = rule.activity
        val fonts = app.thematic.share.CardFonts(
            androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)!!,
            androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.fredoka_medium)!!,
            androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.nunito_semibold)!!,
            androidx.core.content.res.ResourcesCompat.getFont(ctx, R.font.nunito_extrabold)!!,
        )
        val owned = (0 until mine.length()).map { Account.owned(mine.getJSONObject(it)) } + Account.owned(owned(300, epic, form = 2, gold = true))
        val card = app.thematic.ui.collectionCard("sam", owned)
        assertTrue("six best, rarest first", card.best.size == 6 && card.best.first().first.name == Wilds.wild(epic)!!.name)
        for (size in app.thematic.share.CardSize.entries) {
            val bmp = app.thematic.share.CardPainter(fonts).paint(card, size)
            FileOutputStream(File(dir, "collect-14-card-${size.name.lowercase()}.png")).use {
                Bitmap.createScaledBitmap(bmp, bmp.width / 2, bmp.height / 2, true).compress(Bitmap.CompressFormat.PNG, 100, it)
            }
        }
    }

    @Test
    fun signedOut() {
        Supa.forget()
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        tap("Collect")
        advance(2500)
        assertTrue(has("Sign in with Google"))
        shot("00-sign-in")
    }
}
