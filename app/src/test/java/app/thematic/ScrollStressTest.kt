package app.thematic

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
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
import kotlin.math.abs

/**
 * Scrolling every page the way thumbs really do: a slow drag started anywhere on the screen (on a
 * card, a button, a character), a hard flick up and down, and then hands off for a while.
 * - A drag must move the page, wherever it starts.
 * - After the finger lifts, the page glides one way and stops: no reversing, no bits of it moving
 *   on their own while the rest scrolls.
 * - Left alone, nothing on the page moves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class ScrollStressTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val problems = linkedSetOf<String>()
    private var screen = ""

    private fun frames(n: Int) = repeat(n) { rule.mainClock.advanceTimeBy(16) }
    private fun advance(ms: Long) = frames(((ms + 15) / 16).toInt())

    private fun nodes(m: SemanticsMatcher, unmerged: Boolean = true): List<SemanticsNode> =
        rule.onAllNodes(m, useUnmergedTree = unmerged).fetchSemanticsNodes(atLeastOneRootRequired = false)

    private fun start() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", deviceScanned = true, live = false) }
        Store.wearPack("midnight")
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
    }

    private fun list(): SemanticsNode? =
        nodes(hasScrollAction(), unmerged = false).filter { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.maxByOrNull { it.boundsInRoot.height }

    private fun pos(): Float = list()?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke() ?: 0f
    private fun max(): Float = list()?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.maxValue?.invoke() ?: 0f

    /**
     * Where each line of words is now: what moves with the page. Keyed by the words and where they
     * sit across (lists reuse their rows, so node ids aren't stable); a line that shows up twice is
     * left out. The pinned strip on Squad is left out too.
     */
    private fun words(): Map<String, Float> {
        val strip = nodes(androidx.compose.ui.test.hasTestTag("squad-strip")).firstOrNull()
        val l = list() ?: return emptyMap()
        val inside = l.id
        val view = l.boundsInRoot
        val out = HashMap<String, Float>()
        val twice = HashSet<String>()
        for (n in nodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult))) {
            val chain = generateSequence(n) { it.parent }.toList()
            if (chain.none { it.id == inside }) continue // pinned above or below the list (tab bar, a header)
            if (strip != null && chain.any { it.id == strip.id }) continue
            val res = mutableListOf<TextLayoutResult>()
            try { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(res) } catch (_: Throwable) {}
            val txt = res.firstOrNull()?.layoutInput?.text?.text ?: continue
            if (txt.count { it.isLetter() } < 3) continue
            // where it really is (bounds are cut to what's showing, which shrinks at the edges)
            val at = n.positionInRoot
            if (at.y + n.size.height < view.top || at.y > view.bottom) continue // scrolled out of sight
            val k = txt + "|" + (at.x / 8f).toInt()
            if (k in out) twice += k
            out[k] = at.y
        }
        twice.forEach { out.remove(it) }
        return out
    }

    /** How far the page moved between two looks at it (the middle of how far each line moved). */
    private fun moved(a: Map<String, Float>, b: Map<String, Float>): Float? {
        val d = a.keys.filter { it in b }.map { b[it]!! - a[it]!! }.sorted()
        return if (d.size < 2) null else d[d.size / 2]
    }

    private fun drag(from: Offset, dy: Float, ms: Long) {
        rule.onRoot().performTouchInput {
            down(from)
            val steps = (ms / 16).toInt().coerceAtLeast(2)
            for (i in 1..steps) { advanceEventTime(16); moveTo(Offset(from.x, from.y + dy * i / steps)) }
            up()
        }
    }

    /** A slow drag started at points all over the page must move the page each time. */
    private fun dragsFromEverywhere() {
        val l = list() ?: return
        val b = l.boundsInRoot
        val w = rule.activity.window.decorView.width.toFloat()
        val travel = b.height * 0.22f
        var stuck = 0; var tried = 0
        for (fy in floatArrayOf(0.3f, 0.45f, 0.6f)) for (fx in floatArrayOf(0.12f, 0.3f, 0.5f, 0.7f, 0.88f)) {
            val y = b.top + b.height * fy
            if (y > b.bottom - 260f) continue // the tab bar
            val p = pos()
            val up = max() > p + 0.001f
            val before = words()
            drag(Offset(w * fx, y), if (up) -travel else travel, 260)
            advance(700)
            tried++
            val m = moved(before, words())
            val went = if (m != null) abs(m) >= 8f else abs(pos() - p) > 0.0001f
            if (!went) { stuck++; problems += "$screen: a drag from (${(fx * 100).toInt()}%, ${(fy * 100).toInt()}%) didn't move the page" }
            // don't leave a character dangling for the next drag
            advance(800)
        }
        println("SCROLL $screen drags: $tried tried, $stuck stuck")
    }

    /** A hard flick: after the finger lifts, the page keeps going the same way and nothing wobbles on its own. */
    private fun flick(up: Boolean, shot: String? = null) {
        val l = list() ?: return
        val b = l.boundsInRoot
        val x = rule.activity.window.decorView.width * 0.08f // the edge, clear of characters
        val dy = b.height * 0.35f * (if (up) -1 else 1)
        val y0 = if (up) b.top + b.height * 0.6f else b.top + b.height * 0.25f
        drag(Offset(x, y0), dy, 90)
        var prev = words()
        var reversed = 0; var wobble = 0; var moving = 0
        val odd = linkedSetOf<String>()
        for (f in 0 until 150) {
            frames(1)
            if (shot != null && f == 6) {
                val v = rule.activity.window.decorView
                val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                val small = android.graphics.Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
                java.io.FileOutputStream(File(dir, "scroll-$shot.png")).use { small.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }
            }
            val now = words()
            val common = now.keys.filter { it in prev }
            val med = moved(prev, now)
            if (med != null) {
                if (abs(med) > 0.5f) moving++
                if ((up && med > 3f) || (!up && med < -3f)) reversed++
                val off = common.filter { abs(now[it]!! - prev[it]!! - med) > 10f }
                if (off.isNotEmpty()) { wobble++; off.forEach { odd += it.substringBefore('|').take(30) } }
            }
            prev = now
        }
        if (reversed > 0) problems += "$screen: the page reversed on $reversed frames after a flick ${if (up) "up" else "down"}"
        if (wobble > 2) problems += "$screen: parts of the page moved on their own on $wobble frames during a flick ${if (up) "up" else "down"}: ${odd.take(6)}"
        println("SCROLL $screen flick ${if (up) "up" else "down"}: moving $moving frames, reversed $reversed, wobble $wobble")
    }

    /** Hands off: nothing on the page moves by itself (a minute ticking over, a nudge changing, ...). */
    private fun stillWhenLeftAlone(seconds: Int) {
        val l = list() ?: return
        // back to the top, then a little way down: things above what you're looking at can change size
        repeat(4) { flickTo(up = false) }
        rule.onRoot().performTouchInput { swipeUpSlowly(this) }
        advance(1500)
        val before = words()
        var jumps = 0
        val what = linkedSetOf<String>()
        repeat(seconds) {
            advance(1000)
            val now = words()
            val moved = now.keys.filter { it in before && abs(now[it]!! - before[it]!!) > 2f }
            if (moved.isNotEmpty()) { jumps++; moved.forEach { what += it.substringBefore('|').take(30) } }
        }
        if (jumps > 0) problems += "$screen: the page moved by itself while left alone ($jumps of $seconds seconds): ${what.take(6)}"
        println("SCROLL $screen still: $jumps of $seconds seconds moved")
        @Suppress("UNUSED_VARIABLE") val unused = l
    }

    private fun flickTo(up: Boolean) {
        val l = list() ?: return
        val b = l.boundsInRoot
        val x = rule.activity.window.decorView.width * 0.08f
        drag(Offset(x, if (up) b.top + b.height * 0.6f else b.top + b.height * 0.2f), b.height * 0.4f * (if (up) -1 else 1), 80)
        advance(1500)
    }

    private fun swipeUpSlowly(s: androidx.compose.ui.test.TouchInjectionScope) = with(s) {
        val x = width * 0.08f
        down(Offset(x, height * 0.6f))
        repeat(20) { advanceEventTime(16); moveTo(Offset(x, height * 0.6f - (it + 1) * height * 0.012f)) }
        advanceEventTime(400) // stop before lifting: no fling
        up()
    }

    private fun page(name: String, seconds: Int = 12) {
        screen = name
        advance(1500)
        dragsFromEverywhere()
        repeat(3) { flickTo(up = false) } // from the top
        flick(up = true, shot = "${name.replace(' ', '-').lowercase()}-midflick"); advance(1500)
        flick(up = true); advance(1500)
        flick(up = false); advance(1500)
        stillWhenLeftAlone(seconds)
    }

    private fun tab(label: String) { rule.onAllNodesWithContentDescription(label, ignoreCase = true).onFirst().performClick(); advance(1500) }

    private fun finish() {
        val report = problems.joinToString("\n")
        File(dir, "scroll-stress.txt").writeText(report + "\n")
        println("SCROLL problems:\n$report")
        assertTrue("scrolling isn't smooth:\n$report", problems.isEmpty())
    }

    @Test fun everyPageScrollsWhereverYouTouch() {
        start()
        tab("Packs"); page("Packs")
        tab("Squad"); page("Squad")
        tab("Care"); page("Care", seconds = 35)
        tab("Settings"); page("Settings")
        tab("World"); page("World")
        Store.openRoute.value = "pack/midnight"; advance(2000); page("Pack page")
        rule.activity.onBackPressedDispatcher.onBackPressed(); advance(1200)
        val id = Store.settings.value.squad.first().member!!.id
        Store.openRoute.value = "care/$id"; advance(2000); page("Care page")
        finish()
    }
}
