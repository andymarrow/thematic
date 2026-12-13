package app.thematic

import android.graphics.Bitmap
import androidx.activity.BackEventCompat
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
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
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.lifecycle.Lifecycle
import app.thematic.core.Store
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * Tries hard to leave the app in a broken-looking state: tabs tapped faster than they can animate,
 * the widget opening a page mid-switch, back pressed (and back swipes started and abandoned) at every
 * moment of a page change, the app sent away and brought back halfway through, the look changed
 * mid-animation, and all of it at random. After each burst the app is left alone for a moment and
 * must then show exactly one screen, solid (its words really drawn) and in place (not shifted).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class GlitchStressTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val problems = mutableListOf<String>()
    private var checks = 0

    private val pages = setOf("onboard", "setup", "main", "pack", "care")

    private fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(16) }
    private fun advance(ms: Long) = frames(((ms + 15) / 16).toInt())

    private fun nodes(m: SemanticsMatcher, unmerged: Boolean = true): List<SemanticsNode> =
        rule.onAllNodes(m, useUnmergedTree = unmerged).fetchSemanticsNodes(atLeastOneRootRequired = false)

    private fun tagged(f: (String) -> Boolean) = nodes(SemanticsMatcher("tag") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let(f) == true })
    private fun tag(n: SemanticsNode) = n.config[SemanticsProperties.TestTag]

    private fun start(theme: String = "sweet") {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = theme, deviceScanned = true, live = false) }
        Store.wearPack("midnight")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
    }

    private fun grab(): Bitmap {
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        return bmp
    }

    private fun near(p: Int, c: Color, tol: Int): Boolean =
        abs((p shr 16 and 255) - (c.red * 255).toInt()) + abs((p shr 8 and 255) - (c.green * 255).toInt()) + abs((p and 255) - (c.blue * 255).toInt()) < tol

    /** The colour most of the box is painted in, leaving out pixels close to the text colour. */
    private fun background(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int, ink: Color): Color? {
        val counts = HashMap<Int, Int>()
        var total = 0
        for (y in max(0, t) until min(bmp.height, b)) for (x in max(0, l) until min(bmp.width, r)) {
            val p = bmp.getPixel(x, y)
            if (near(p, ink, 90)) continue
            val key = ((p shr 16 and 255) shr 3 shl 10) or ((p shr 8 and 255) shr 3 shl 5) or ((p and 255) shr 3)
            counts[key] = (counts[key] ?: 0) + 1
            total++
        }
        val best = counts.maxByOrNull { it.value } ?: return null
        if (best.value < total * 0.3f) return null
        val k = best.key
        return Color(((k shr 10 and 31) shl 3) + 4, ((k shr 5 and 31) shl 3) + 4, ((k and 31) shl 3) + 4)
    }

    /** Left alone for [ms], the app must show one screen, solid and in place. */
    private fun settledAndSolid(what: String, ms: Long = 2500, shot: String? = null) {
        advance(ms)
        checks++
        val shown = tagged { it in pages }
        val tabs = tagged { it.startsWith("tab-") }
        val bad = mutableListOf<String>()
        if (shown.size != 1) bad += "screens on top of each other: ${shown.map(::tag)}"
        if (shown.singleOrNull()?.let(::tag) == "main" && tabs.size != 1) bad += "tabs on top of each other: ${tabs.map(::tag)}"
        val root = rule.activity.window.decorView
        val top = (if (shown.singleOrNull()?.let(::tag) == "main") tabs.singleOrNull() else shown.singleOrNull())
        if (top != null) {
            val b = top.boundsInRoot
            if (abs(b.left) > 1f || abs(b.top) > 1f || abs(b.width - root.width) > 1f || abs(b.height - root.height) > 1f)
                bad += "${tag(top)} not in place: $b"
            // its words are really on screen in their own colour, not a faint ghost
            val bmp = grab()
            val tabTop = nodes(androidx.compose.ui.test.hasContentDescription("Packs", ignoreCase = true), unmerged = false).firstOrNull()?.boundsInRoot?.top ?: bmp.height.toFloat()
            var seen = 0; var solid = 0
            for (n in nodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))) {
                if (generateSequence(n) { it.parent }.none { it.id == top.id }) continue
                val res = mutableListOf<TextLayoutResult>()
                try { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(res) } catch (_: Throwable) {}
                val r = res.firstOrNull() ?: continue
                if (r.layoutInput.text.text.count { it.isLetter() } < 3) continue
                val c = r.layoutInput.style.color
                if (!c.isSpecified || c.alpha < 0.9f) continue
                val nb = n.boundsInRoot
                if (nb.top < 0 || nb.bottom > tabTop - 40f || nb.left < 0 || nb.right > bmp.width || nb.height < 4) continue
                val bg = background(bmp, nb.left.toInt() - 2, nb.top.toInt() - 2, nb.right.toInt() + 2, nb.bottom.toInt() + 2, c) ?: continue
                val ink = c.compositeOver(bg)
                if (near(ink.rgb(), bg, 60)) continue // a word that's meant to be quiet
                seen++
                var hit = 0
                for (y in nb.top.toInt() until nb.bottom.toInt()) for (x in nb.left.toInt() until nb.right.toInt()) if (near(bmp.getPixel(x, y), ink, 40)) hit++
                if (hit >= 6) solid++
            }
            if (seen == 0) bad += "${tag(top)}: no words to look at"
            else if (solid < seen * 0.6f) bad += "${tag(top)} faded: only $solid of $seen lines drawn"
            if (bad.isNotEmpty() || shot != null) {
                val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
                FileOutputStream(File(dir, "glitch-${shot ?: problems.size}.png")).use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
            }
        }
        if (bad.isNotEmpty()) problems += "$what -> ${bad.joinToString("; ")}"
        // and the app still answers: back from a page really goes back (no press swallowed)
        val here = onPage()
        if (here.size == 1 && here[0] != "main" && here[0] != "onboard") {
            checks++
            rule.activity.onBackPressedDispatcher.onBackPressed(); advance(1200)
            if (onPage() != listOf("main")) problems += "$what -> back from ${here[0]} didn't go back (now ${onPage()})"
        }
    }

    private fun Color.rgb(): Int = (((red * 255).toInt()) shl 16) or (((green * 255).toInt()) shl 8) or (blue * 255).toInt()

    private val tabNames = listOf("Packs", "Squad", "World", "Care", "Settings")
    private fun tapTab(i: Int) {
        try { rule.onAllNodesWithContentDescription(tabNames[i], ignoreCase = true).onFirst().performClick() } catch (_: Throwable) {}
    }
    private fun onPage() = tagged { it in pages }.map(::tag)
    private fun back() { if (onPage() != listOf("main")) rule.activity.onBackPressedDispatcher.onBackPressed() }
    private fun scroll(up: Boolean) {
        try {
            rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput {
                if (up) swipeUp(startY = bottom * 0.75f, endY = bottom * 0.3f, durationMillis = 120)
                else swipeDown(startY = bottom * 0.3f, endY = bottom * 0.75f, durationMillis = 120)
            }
        } catch (_: Throwable) {}
    }
    private fun away(ms: Long) {
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        advance(ms)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
    }

    private fun finish(name: String) {
        val report = "$name: $checks checks, ${problems.size} problems\n" + problems.joinToString("\n")
        File(dir, "glitch-stress.txt").appendText("==== $report\n")
        println("GLITCH $report")
        assertTrue("the app was left looking broken:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    @Test fun tabsFasterThanTheyCanAnimate() {
        start()
        val rnd = Random(7)
        val gaps = intArrayOf(0, 1, 1, 2, 3, 5, 8, 12, 20, 40)
        repeat(12) { burst ->
            repeat(18) { tapTab(rnd.nextInt(5)); frames(gaps[rnd.nextInt(gaps.size)]) }
            settledAndSolid("burst $burst")
        }
        // every pair, interrupted at every moment
        for (a in 0..4) for (b in 0..4) if (a != b) for (k in intArrayOf(0, 1, 3, 8)) {
            tapTab(a); frames(k); tapTab(b); frames(1); tapTab(a); frames(k); tapTab(b)
            settledAndSolid("$a->$b->$a->$b every $k frames", 1200)
        }
        finish("tabs")
    }

    @Test fun pagesOpenedAndClosedMidSwitch() {
        start()
        val id = Store.settings.value.squad.first().member!!.id
        for (from in 0..4) for (k in intArrayOf(0, 1, 2, 5, 12)) {
            tapTab(from); advance(900)
            tapTab((from + 2) % 5); frames(k)
            Store.openRoute.value = "tab:care"; frames(k)
            settledAndSolid("widget opens Care $k frames into a tab switch from $from", 1500)
            tapTab(from); frames(k)
            Store.openRoute.value = "care/$id"; frames(k)
            back(); frames(k)
            settledAndSolid("care page opened and closed $k frames apart from tab $from", 1500)
            Store.openRoute.value = "pack/midnight"; frames(k)
            back(); frames(k / 2); tapTab((from + 1) % 5)
            settledAndSolid("pack page closed $k frames in, then a tab, from $from", 1500)
        }
        // back pressed at every moment of a page opening, and again during the close
        for (k in intArrayOf(0, 1, 2, 3, 5, 8, 13, 21)) {
            Store.openRoute.value = "care/$id"; frames(k); back(); frames(k / 3)
            Store.openRoute.value = "pack/midnight"; frames(k); back()
            settledAndSolid("back $k frames into a page", 1500, shot = if (k == 2) "back-2-frames" else null)
        }
        // open a pack from its card (the card grows into the page), back at every moment
        tapTab(0); advance(1500)
        for (k in intArrayOf(0, 2, 5, 9, 15, 30)) {
            val card = nodes(androidx.compose.ui.test.hasText("No.", substring = true, ignoreCase = true), unmerged = false).firstOrNull()
                ?: nodes(androidx.compose.ui.test.hasClickAction(), unmerged = false).firstOrNull { it.boundsInRoot.top > 600f }
            if (card != null) {
                try { rule.onNode(SemanticsMatcher("id") { it.id == card.id }).performClick() } catch (_: Throwable) {}
                frames(k); back()
                settledAndSolid("card opened then back $k frames in", 1500)
            }
        }
        finish("pages")
    }

    @Test fun backPressedTwiceWhileLeavingAPage() {
        start()
        val id = Store.settings.value.squad.first().member!!.id
        var tried = 0
        for (k in intArrayOf(1, 2, 3, 5, 8, 12)) for (route in listOf("care/$id", "pack/midnight")) {
            Store.openRoute.value = route; advance(1200)
            rule.activity.onBackPressedDispatcher.onBackPressed(); frames(k)
            // the second press lands while the page is still sliding away
            if (onPage().size > 1) { tried++; rule.activity.onBackPressedDispatcher.onBackPressed() }
            settledAndSolid("back twice, $k frames apart, leaving $route", 1500)
            // then pages still open on top of the main screen, and back still leaves them
            Store.openRoute.value = if (route.startsWith("care")) "pack/midnight" else "care/$id"
            settledAndSolid("a page opened after back twice from $route", 1500)
        }
        finish("double back")
        assertTrue("never caught a page mid-slide ($tried times)", tried >= 6)
    }

    @Test fun backSwipesStartedAndLetGo() {
        start()
        val id = Store.settings.value.squad.first().member!!.id
        val d = rule.activity.onBackPressedDispatcher
        for (route in listOf("care/$id", "pack/midnight")) for (k in intArrayOf(0, 2, 6, 20)) {
            Store.openRoute.value = route; frames(k)
            // a back swipe that's abandoned halfway: the page must come back solid
            d.dispatchOnBackStarted(BackEventCompat(10f, 900f, 0f, BackEventCompat.EDGE_LEFT))
            for (p in 1..12) { d.dispatchOnBackProgressed(BackEventCompat(10f + p * 30f, 900f, p / 24f, BackEventCompat.EDGE_LEFT)); frames(1) }
            d.dispatchOnBackCancelled()
            settledAndSolid("$route: back swipe let go after $k frames", 1500)
            // and one that goes all the way
            d.dispatchOnBackStarted(BackEventCompat(10f, 900f, 0f, BackEventCompat.EDGE_LEFT))
            for (p in 1..10) { d.dispatchOnBackProgressed(BackEventCompat(10f + p * 40f, 900f, p / 12f, BackEventCompat.EDGE_LEFT)); frames(1) }
            d.onBackPressed()
            settledAndSolid("$route: back swipe finished", 1500)
        }
        finish("back swipes")
    }

    @Test fun sentAwayAndBackMidAnimation() {
        start()
        val id = Store.settings.value.squad.first().member!!.id
        for (k in intArrayOf(0, 1, 2, 4, 8, 16)) {
            tapTab(4); advance(900)
            tapTab(3); frames(k); away(3000)
            settledAndSolid("away $k frames into Settings -> Care", 1500)
            // the widget is tapped while the app is away
            tapTab(4); advance(900)
            rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
            Store.openRoute.value = "tab:care"
            advance(500)
            rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
            settledAndSolid("widget tapped while away, Settings -> Care", 1500)
            Store.openRoute.value = "care/$id"; frames(k); away(2000)
            settledAndSolid("away $k frames into opening a care page")
            back(); frames(k); away(2000)
            settledAndSolid("away $k frames into closing a care page")
        }
        finish("away")
    }

    @Test fun lookChangedMidAnimation() {
        start()
        val looks = listOf("arcade", "paper", "street", "sweet")
        for ((i, look) in looks.withIndex()) for (k in intArrayOf(0, 3, 10)) {
            tapTab((i + 1) % 5); frames(k)
            Store.update { it.copy(theme = look) }; frames(k)
            tapTab((i + 3) % 5)
            settledAndSolid("look $look $k frames into a tab switch", 1500)
        }
        finish("looks")
    }

    @Test fun everythingAtOnce() {
        start()
        val id = Store.settings.value.squad.first().member!!.id
        val rnd = Random(2024)
        val log = ArrayDeque<String>()
        fun did(a: String) { log.addLast(a); if (log.size > 30) log.removeFirst() }
        try {
            repeat(16) { round ->
                repeat(14) {
                    when (rnd.nextInt(10)) {
                        0, 1, 2 -> rnd.nextInt(5).let { t -> did("tab $t"); tapTab(t) }
                        3 -> { did("care page"); Store.openRoute.value = "care/$id" }
                        4 -> { did("pack page"); Store.openRoute.value = "pack/midnight" }
                        5 -> { did("widget"); Store.openRoute.value = "tab:care" }
                        6 -> { did("back"); back() }
                        7 -> rnd.nextBoolean().let { up -> did("scroll ${if (up) "up" else "down"}"); scroll(up) }
                        8 -> if (rnd.nextInt(3) == 0) rnd.nextLong(100, 1500).let { ms -> did("away $ms ms"); away(ms) } else { did("wait 10"); frames(10) }
                        else -> rnd.nextInt(1, 30).let { n -> did("wait $n"); frames(n) }
                    }
                    rnd.nextInt(0, 6).let { n -> did("+$n"); frames(n) }
                }
                did("-- check round $round")
                settledAndSolid("chaos round $round (last moves: ${log.takeLast(12).joinToString(", ")})")
            }
        } catch (t: Throwable) {
            throw AssertionError("stuck after: ${log.joinToString(", ")}", t)
        }
        finish("chaos")
    }
}
