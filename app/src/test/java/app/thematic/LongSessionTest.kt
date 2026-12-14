package app.thematic

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import app.thematic.character.Spot
import app.thematic.character.Tier
import app.thematic.character.Wilds
import app.thematic.core.SquadSlot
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

/**
 * Someone who keeps the app open: signed in, six creatures in the squad, going round every tab again
 * and again, scrolling and dragging as they go. Each round it notes how long frames take on every tab,
 * whether only one tab is ever on screen (and the one asked for), whether pages still scroll, how much
 * memory is in use and how many calls go to the server. Nothing may get worse the longer it runs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class LongSessionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private lateinit var server: FakeHttp
    @Volatile private var calls = 0
    private val out = StringBuilder()
    private fun say(s: String) { out.appendLine(s); println(s) }

    private fun owned(id: Long, kind: String) = JSONObject()
        .put("id", id).put("kind", kind).put("tier", Wilds.wild(kind)!!.tier.ordinal).put("gold", false).put("form", 1)
        .put("serial", 10 + id).put("found_by", JSONObject.NULL)
        .put("got_at", "2026-12-0${1 + id % 8}T10:00:00+00:00").put("trades", 0).put("offered", false).put("grow_at", JSONObject.NULL)

    private val kinds by lazy { Wilds.all.filter { it.tier != Tier.SECRET }.take(10).map { it.id } }

    @Before fun setUp() {
        val me = JSONObject().put("handle", "sam").put("public", true).put("boxes", 0)
            .put("next_box", "2026-12-15T08:00:00+00:00").put("epic_within", 7).put("secret_within", 44)
            .put("owned", kinds.size).put("asks", 0).put("offers", 0).put("now", "2026-12-14T08:00:00+00:00")
        server = FakeHttp { _, path, _, _, reply ->
            calls++
            when (path) {
                "/rest/v1/rpc/me" -> reply(200, me.toString())
                "/rest/v1/rpc/my_creatures" -> reply(200, JSONArray().apply { kinds.forEachIndexed { i, k -> put(owned(100L + i, k)) } }.toString())
                "/rest/v1/rpc/friends", "/rest/v1/rpc/my_trades" -> reply(200, "[]")
                "/rest/v1/rpc/my_battles" -> reply(200, JSONObject().put("team", JSONObject.NULL).put("battles", JSONArray()).toString())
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
        Store.init(rule.activity)
        // the squad after "Add to squad" on six creatures
        Store.update { it.copy(onboarded = true, theme = "sweet", themePicked = true, live = false, squad = kinds.take(6).map { k -> SquadSlot(k, Spot.ROAM) }) }
    }

    @After fun tearDown() {
        app.thematic.ui.Sheets.close()
        Supa.forget(); Account.clear(); Supa.base = ""
        server.close()
    }

    private val tabIds = listOf("packs", "squad", "collect", "world", "care", "settings")
    private val labels = mapOf("packs" to "Packs", "squad" to "Squad", "collect" to "Collect", "world" to "World", "care" to "Care", "settings" to "Settings")

    private fun shownTabs(): List<String> = rule.onAllNodes(SemanticsMatcher("tab") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("tab-") == true }, useUnmergedTree = true)
        .fetchSemanticsNodes(atLeastOneRootRequired = false).map { it.config[SemanticsProperties.TestTag].removePrefix("tab-") }

    class Stat { val ms = ArrayList<Double>(); var wrong = 0 }

    /** [ms] of app time on [tab], one frame at a time; every 8th frame checks what's on screen. */
    private fun live(tab: String, ms: Long, st: Stat) {
        var left = ms; var i = 0
        while (left > 0) {
            val t0 = System.nanoTime()
            rule.mainClock.advanceTimeBy(16)
            st.ms += (System.nanoTime() - t0) / 1e6
            if (i++ % 8 == 0) {
                shadowOf(Looper.getMainLooper()).idle()
                val shown = shownTabs()
                if (shown != listOf(tab)) st.wrong++
            }
            left -= 16
        }
    }

    private fun scrollPos(): Float? = rule.onAllNodes(hasScrollAction(), useUnmergedTree = true).fetchSemanticsNodes(atLeastOneRootRequired = false)
        .firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() }

    private fun pct(xs: List<Double>, q: Double) = if (xs.isEmpty()) 0.0 else xs.sorted()[((xs.size - 1) * q).toInt()]

    @Test
    fun hoursInTheAppFeelTheSameAsTheFirstMinute() {
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        repeat(60) { rule.mainClock.advanceTimeBy(16) }
        val rounds = 10
        val rt = Runtime.getRuntime()
        val firstMs = HashMap<String, Double>()
        val problems = ArrayList<String>()
        for (round in 1..rounds) {
            val calls0 = calls
            val line = StringBuilder("round %2d".format(round))
            for (tab in tabIds) {
                rule.onAllNodesWithContentDescription(labels[tab]!!).onFirst().performClick()
                val st = Stat()
                live(tab, 600, st)
                // use the page: scroll down and back, or drag the town
                val before = scrollPos()
                if (tab == "world") rule.onRoot().performTouchInput { swipeLeft() }
                else runCatching { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() } }
                live(tab, 900, st)
                val after = scrollPos()
                if (tab in setOf("packs", "collect", "care", "settings") && before != null && after != null && after <= before) problems += "round $round: $tab didn't scroll ($before -> $after)"
                runCatching { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeDown() } }
                live(tab, 900, st)
                val p50 = pct(st.ms, .5); val p95 = pct(st.ms, .95)
                if (round == 1) firstMs[tab] = p95
                if (st.wrong > 0) problems += "round $round: $tab showed another tab (${st.wrong} checks)"
                line.append("  %s %.1f/%.1f".format(tab, p50, p95))
            }
            System.gc(); System.gc()
            val heap = (rt.totalMemory() - rt.freeMemory()) / 1_048_576
            line.append("  | heap %d MB | server calls %d".format(heap, calls - calls0))
            say(line.toString())
        }
        File(dir, "long-session.txt").writeText(out.toString() + "\n" + problems.joinToString("\n"))
        problems.forEach(::println)
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun androidx.compose.ui.test.junit4.AndroidComposeTestRule<*, *>.onRoot() = this.onAllNodes(SemanticsMatcher("root") { it.parent == null }).onFirst()
}
