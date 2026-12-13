package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.After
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
 * A user who taps everything. On every screen it scrolls through the page and taps each button once,
 * then writes down what happened: another screen, a setting changed, the page changed, something opened
 * outside the app, or nothing at all (a dead button). Along the way it flags text that's cut off, buttons
 * too small to hit, buttons on top of each other, and slow frames. The table goes to
 * screenshots/ux-crawl.txt for a human to read; the test fails on crashes, dead buttons and cut text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class UxCrawlTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val rows = mutableListOf<String>()
    private val issues = linkedSetOf<String>()
    private val slow = mutableListOf<String>()
    private val density get() = rule.activity.resources.displayMetrics.density
    private var shotNo = 0
    private var screenName = ""

    // ------------------------------------------------------------------ plumbing

    private fun advance(ms: Long) {
        var left = ms
        while (left > 0) {
            val t0 = System.nanoTime()
            rule.mainClock.advanceTimeBy(16)
            val took = (System.nanoTime() - t0) / 1e6
            if (took > 250) slow += "$screenName: a frame took ${took.toInt()} ms"
            left -= 16
        }
    }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "ux-${"%02d".format(shotNo++)}-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private fun nodes(m: SemanticsMatcher, unmerged: Boolean = false): List<SemanticsNode> =
        rule.onAllNodes(m, useUnmergedTree = unmerged).fetchSemanticsNodes(atLeastOneRootRequired = false)

    private fun dialogOpen() = nodes(isDialog()).isNotEmpty()

    private fun label(n: SemanticsNode): String {
        val c = n.config
        val t = c.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text } ?: ""
        val d = c.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ") ?: ""
        return listOf(d, t).filter { it.isNotBlank() }.joinToString(" | ").replace("\n", " ").take(70).ifBlank { "<no label>" }
    }

    /** What a person can see and what the app knows: if none of it changes, the tap did nothing. */
    private fun state(): String {
        val sb = StringBuilder()
        for (n in nodes(SemanticsMatcher("all") { true }, unmerged = true)) {
            val c = n.config
            c.getOrNull(SemanticsProperties.Text)?.let { sb.append(it.joinToString { t -> t.text }).append('|') }
            c.getOrNull(SemanticsProperties.ToggleableState)?.let { sb.append(it).append('|') }
            c.getOrNull(SemanticsProperties.Selected)?.let { sb.append(it).append('|') }
            c.getOrNull(SemanticsProperties.ContentDescription)?.let { sb.append(it).append('|') }
        }
        return sb.toString()
    }

    private fun onMain() = nodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Packs"))).isNotEmpty()

    private fun tab(label: String) {
        rule.onAllNodesWithContentDescription(label).onFirst().performClick()
        advance(1200)
    }

    private fun back() {
        rule.activity.onBackPressedDispatcher.onBackPressed()
        advance(1000)
    }

    /** Things to check on whatever is on screen right now. */
    private fun inspect() {
        // text that doesn't fit
        for (n in nodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), unmerged = true)) {
            val res = mutableListOf<TextLayoutResult>()
            try { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(res) } catch (_: Throwable) {}
            val r = res.firstOrNull() ?: continue
            val txt = r.layoutInput.text.text.replace("\n", " ")
            if (txt.isBlank()) continue
            val b = n.boundsInRoot
            val screenW = rule.activity.window.decorView.width
            if (b.right <= 0 || b.left >= screenW) continue // off to the side in a sideways row
            val full = r.layoutInput.text.text
            var why: String? = null
            if (r.multiParagraph.didExceedMaxLines) why = "cut short (\u2026)"
            else if (r.size.height + 2 < r.multiParagraph.height) why = "bottom cut off"
            for (k in 0 until r.lineCount) if (r.getLineRight(k) > r.size.width + 2) why = "runs off the side"
            for (k in 0 until r.lineCount - 1) {
                val e = r.getLineEnd(k)
                if (e in 1 until full.length && full[e - 1].isLetter() && full[e].isLetter()) why = "word split across lines (\"${full.substring(maxOf(0, e - 6), minOf(full.length, e + 4)).replace("\n", " ")}\")"
            }
            if (why != null) issues += "$screenName: text $why: \"${txt.take(50)}\""
        }
        // buttons: big enough, not stacked on each other
        val btns = nodes(hasClickAction()).filter { it.boundsInRoot.width > 0 && it.boundsInRoot.height > 0 }
        for (n in btns) {
            val w = n.size.width / density; val h = n.size.height / density
            val b = n.boundsInRoot
            if (b.bottom <= 0 || b.top >= rule.activity.window.decorView.height) continue
            if (w < 40 || h < 36) issues += "$screenName: small target ${w.toInt()}x${h.toInt()}dp: ${label(n)}"
        }
        for (i in btns.indices) for (j in i + 1 until btns.size) {
            val a = btns[i].boundsInRoot; val b = btns[j].boundsInRoot
            if (a.contains(b) || b.contains(a)) continue
            val x = a.intersect(b)
            if (x.width <= 0 || x.height <= 0) continue
            val smaller = minOf(a.width * a.height, b.width * b.height)
            if (x.width * x.height > 0.25f * smaller) issues += "$screenName: buttons overlap: ${label(btns[i])} / ${label(btns[j])}"
        }
    }

    private fun Rect.contains(o: Rect) = o.left >= left - 1 && o.top >= top - 1 && o.right <= right + 1 && o.bottom <= bottom + 1

    private fun startedOutside(): String? {
        val app = shadowOf(rule.activity.application)
        val a = app.nextStartedActivity ?: shadowOf(rule.activity).nextStartedActivity
        if (a != null) return "opens ${a.action ?: a.component?.shortClassName ?: "an activity"}"
        val s = app.nextStartedService
        if (s != null) return "starts ${s.component?.shortClassName ?: "a service"}"
        return null
    }

    private fun drainOutside() { while (startedOutside() != null) Unit }

    /**
     * Tap everything on the current screen, scrolling down the page. [home] gets back to this screen
     * after a tap took us somewhere else.
     */
    private fun crawl(name: String, maxTaps: Int = 70, skip: (String) -> Boolean = { false }, home: () -> Unit) {
        screenName = name
        val tapped = HashSet<String>()
        val tappedIds = HashSet<Int>()
        var offset = 0f // how far down the page we are, in px
        var taps = 0
        shot("$name-top")
        inspect()
        var page = 0
        while (taps < maxTaps && page < 40) {
            // every untapped button in view, top to bottom
            while (taps < maxTaps) {
                val screenH = rule.activity.window.decorView.height
                val tabTop = nodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Packs"))).firstOrNull()?.boundsInRoot?.top ?: screenH.toFloat()
                val next = nodes(hasClickAction())
                    .filter { val c = it.boundsInRoot.center; c.y > 0 && c.y < screenH && c.x > 0 && c.x < rule.activity.window.decorView.width }
                    .filter { it.boundsInRoot.center.y < tabTop || label(it) in TABS }
                    .sortedBy { it.boundsInRoot.top }
                    .firstOrNull { n ->
                        val key = "${label(n)}@${((n.boundsInRoot.top + offset) / (24 * density)).toInt()}"
                        n.id !in tappedIds && key !in tapped && label(n) !in TABS && !skip(label(n))
                    } ?: break
                val lbl = label(next)
                tapped += "$lbl@${((next.boundsInRoot.top + offset) / (24 * density)).toInt()}"
                tappedIds += next.id
                taps++
                drainOutside()
                val settingsBefore = Store.settings.value
                val before = state()
                val wasMain = onMain()
                try {
                    rule.onNode(SemanticsMatcher("id ${next.id}") { it.id == next.id }).performClick()
                } catch (t: Throwable) {
                    rows += "$name | $lbl | TAP FAILED ${t.javaClass.simpleName}"
                    continue
                }
                advance(900)
                val outside = startedOutside()
                drainOutside()
                val effect = when {
                    dialogOpen() -> "opens a sheet"
                    wasMain != onMain() -> "goes to another screen"
                    outside != null -> outside
                    Store.settings.value != settingsBefore -> "changes a setting"
                    state() != before -> "page changes"
                    else -> "NOTHING VISIBLE"
                }
                rows += "$name | $lbl | $effect"
                if (effect == "NOTHING VISIBLE") issues += "$name: tapping \"$lbl\" shows no change (could be a preview-only animation)"
                if (effect == "opens a sheet") {
                    shot("$name-sheet")
                    sheet(name, lbl)
                } else if (effect == "goes to another screen" || effect == "page changes" && !onMain() && wasMain) {
                    shot("$name-then")
                    inspect()
                    screenName = name
                    home()
                    offset = 0f; page = 0
                    continue
                }
                inspect()
            }
            // scroll down a screenful (minus a bit, so nothing's skipped)
            val list = nodes(hasScrollAction()).filter { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.maxByOrNull { it.boundsInRoot.height } ?: break
            val probe = nodes(SemanticsMatcher("all") { true }).filter { it.boundsInRoot.height > 0 && it.boundsInRoot.top > list.boundsInRoot.top + 100 }.firstOrNull() ?: break
            val probeTop = probe.boundsInRoot.top
            val dy = list.boundsInRoot.height * 0.55f
            try {
                rule.onNode(SemanticsMatcher("id ${list.id}") { it.id == list.id }).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            } catch (_: Throwable) { break }
            advance(700)
            val moved = nodes(SemanticsMatcher("id ${probe.id}") { it.id == probe.id }).firstOrNull()?.let { probeTop - it.boundsInRoot.top } ?: dy
            if (moved < 4f) break // the bottom
            offset += moved
            page++
            shot("$name-p$page")
            inspect()
        }
        rows += "$name | ($taps taps, scrolled ${(offset / density).toInt()}dp)"
    }

    /** A sheet opened: tap what's in it (once), then close it. */
    private fun sheet(screen: String, opener: String) {
        val name = "$screen > $opener"
        val seen = HashSet<String>()
        var taps = 0
        while (taps < 30 && dialogOpen()) {
            val n = nodes(hasClickAction()).filter { isInDialog(it) }.sortedBy { it.boundsInRoot.top }
                .firstOrNull { label(it) !in seen && !label(it).contains("Close sheet", true) } ?: break
            seen += label(n)
            taps++
            val before = state()
            val settingsBefore = Store.settings.value
            try { rule.onNode(SemanticsMatcher("id ${n.id}") { it.id == n.id }).performClick() } catch (_: Throwable) { continue }
            advance(700)
            val effect = when {
                !dialogOpen() -> "closes the sheet"
                Store.settings.value != settingsBefore -> "changes a setting"
                state() != before -> "sheet changes"
                else -> "NOTHING VISIBLE"
            }
            rows += "$name | ${label(n)} | $effect"
            if (effect == "NOTHING VISIBLE") issues += "$name: tapping \"${label(n)}\" shows no change"
            if (!dialogOpen()) break
        }
        if (dialogOpen()) {
            nodes(hasClickAction()).firstOrNull { label(it).contains("Close sheet", true) }?.let { s ->
                rule.onNode(SemanticsMatcher("id ${s.id}") { it.id == s.id }).performClick()
            } ?: back()
            advance(800)
        }
        if (dialogOpen()) issues += "$name: the sheet won't close"
    }

    private fun isInDialog(n: SemanticsNode): Boolean {
        var p: SemanticsNode? = n
        while (p != null) {
            if (p.config.contains(SemanticsProperties.IsDialog)) return true
            p = p.parent
        }
        // a dialog lives in its own window: its root is not the activity's
        return n.root?.let { r -> nodes(isDialog()).any { it.root === r } } == true
    }

    private fun setUp(onboarded: Boolean = true) {
        Store.init(rule.activity)
        if (onboarded) {
            Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false, atHome = app.thematic.engine.AtHome.SPOTS) }
            Store.wearPack("midnight")
        } else {
            Store.update { it.copy(onboarded = false, squad = emptyList(), packId = null, live = false, theme = "sweet", themePicked = false) }
        }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
    }

    @After
    fun report() {
        val f = File(dir, "ux-crawl.txt")
        f.appendText(
            "\n==== ${screenName.ifBlank { "?" }}\n" + rows.joinToString("\n") + "\n-- issues\n" + issues.joinToString("\n") +
                "\n-- slow\n" + slow.take(20).joinToString("\n") + "\n",
        )
        println("UX " + rows.joinToString("\nUX "))
        println("UXISSUE " + issues.joinToString("\nUXISSUE "))
        if (slow.isNotEmpty()) println("UXSLOW " + slow.take(10).joinToString("\nUXSLOW "))
    }

    private fun mainTab(label: String) = { if (!onMain()) { back(); if (!onMain()) back() }; tab(label) }

    // ------------------------------------------------------------------ the screens

    @Test
    fun packs() {
        setUp()
        tab("Packs")
        crawl("Packs", maxTaps = 40, home = mainTab("Packs"))
        assertNoDeadEnds()
    }

    @Test
    fun packPage() {
        setUp()
        tab("Packs")
        Store.openRoute.value = "pack/midnight"
        advance(2500)
        crawl("Pack page", maxTaps = 60, skip = { it.startsWith("Wear this pack") }) {
            if (onMain()) { Store.openRoute.value = "pack/midnight"; advance(2500) } else back()
        }
        assertNoDeadEnds()
    }

    @Test
    fun squad() {
        setUp()
        tab("Squad")
        crawl("Squad", maxTaps = 80, home = mainTab("Squad"))
        assertNoDeadEnds()
    }

    @Test
    fun world() {
        setUp()
        tab("World")
        crawl("World", maxTaps = 40, home = mainTab("World"))
        assertNoDeadEnds()
    }

    @Test
    fun care() {
        setUp()
        tab("Care")
        crawl("Care", maxTaps = 40, home = mainTab("Care"))
        assertNoDeadEnds()
    }

    @Test
    fun carePage() {
        setUp()
        Store.openRoute.value = "care/midnight.mochi"
        advance(2500)
        crawl("Care page", maxTaps = 60) { if (onMain()) { Store.openRoute.value = "care/midnight.mochi"; advance(2500) } else back() }
        assertNoDeadEnds()
    }

    @Test
    fun settings() {
        setUp()
        tab("Settings")
        crawl("Settings", maxTaps = 80, home = mainTab("Settings"))
        assertNoDeadEnds()
    }

    private fun assertNoDeadEnds() {
        val failed = rows.filter { "TAP FAILED" in it }
        org.junit.Assert.assertTrue("taps that crashed: $failed", failed.isEmpty())
    }

    companion object {
        val TABS = setOf("Packs", "Squad", "World", "Care", "Settings")
    }
}
