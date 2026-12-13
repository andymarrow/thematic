package app.thematic

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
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
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Every screen, top to bottom, in every look: each line of text is measured against what's really
 * drawn behind it. Text you can't read (contrast under 3:1) fails the test. Screenshots of every
 * screenful go to screenshots/look-<theme>-<screen>-<n>.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class DarkLooksTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val found = linkedMapOf<String, String>()
    private var theme = ""
    private var screen = ""

    private fun advance(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 } }

    private fun nodes(m: SemanticsMatcher, unmerged: Boolean = false): List<SemanticsNode> =
        rule.onAllNodes(m, useUnmergedTree = unmerged).fetchSemanticsNodes(atLeastOneRootRequired = false)

    private fun grab(): Bitmap {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        return bmp
    }

    private fun ratio(a: Color, b: Color): Float {
        val la = a.luminance(); val lb = b.luminance()
        return (max(la, lb) + 0.05f) / (min(la, lb) + 0.05f)
    }

    /** The colour most of the box is painted in, leaving out pixels close to the text colour. */
    private fun background(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int, ink: Color): Color? {
        val counts = HashMap<Int, Int>()
        val ir = (ink.red * 255).toInt(); val ig = (ink.green * 255).toInt(); val ib = (ink.blue * 255).toInt()
        var total = 0
        for (y in max(0, t) until min(bmp.height, b)) for (x in max(0, l) until min(bmp.width, r)) {
            val p = bmp.getPixel(x, y)
            val pr = p shr 16 and 255; val pg = p shr 8 and 255; val pb = p and 255
            if (abs(pr - ir) + abs(pg - ig) + abs(pb - ib) < 90) continue
            val key = (pr shr 3 shl 10) or (pg shr 3 shl 5) or (pb shr 3)
            counts[key] = (counts[key] ?: 0) + 1
            total++
        }
        val best = counts.maxByOrNull { it.value } ?: return null
        if (best.value < total * 0.3f) return null // a busy picture behind it: not judged here
        val k = best.key
        return Color(((k shr 10 and 31) shl 3) + 4, ((k shr 5 and 31) shl 3) + 4, ((k and 31) shl 3) + 4)
    }

    /** Whether the words are really on screen: some pixels in the box are painted in their colour. */
    private fun drawn(bmp: Bitmap, l: Int, t: Int, r: Int, b: Int, ink: Color): Boolean {
        val ir = (ink.red * 255).toInt(); val ig = (ink.green * 255).toInt(); val ib = (ink.blue * 255).toInt()
        var hit = 0; var all = 0
        for (y in max(0, t) until min(bmp.height, b)) for (x in max(0, l) until min(bmp.width, r)) {
            val p = bmp.getPixel(x, y)
            all++
            if (abs((p shr 16 and 255) - ir) + abs((p shr 8 and 255) - ig) + abs((p and 255) - ib) < 40) hit++
        }
        return hit >= max(6, all / 100)
    }

    /** Check every line of text on screen now. */
    private fun inspect(bmp: Bitmap) {
        val screenH = bmp.height
        val tabTop = nodes(androidx.compose.ui.test.hasContentDescription("Packs", ignoreCase = true)).firstOrNull()?.boundsInRoot?.top ?: screenH.toFloat()
        val barTop = tabTop - 14f * rule.activity.resources.displayMetrics.density
        // the squad's pinned live preview covers whatever scrolls underneath it
        val strip = nodes(androidx.compose.ui.test.hasTestTag("squad-strip"), unmerged = true).firstOrNull()
        for (n in nodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), unmerged = true)) {
            val chain = generateSequence(n) { it.parent }.toList()
            if (chain.any { SemanticsProperties.Disabled in it.config }) continue // a button you can't press yet
            if (strip != null && strip.id !in chain.map { it.id } && n.boundsInRoot.overlaps(strip.boundsInRoot)) continue
            val res = mutableListOf<TextLayoutResult>()
            try { n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(res) } catch (_: Throwable) {}
            val r = res.firstOrNull() ?: continue
            val txt = r.layoutInput.text.text.replace("\n", " ").trim()
            if (txt.count { it.isLetterOrDigit() } < 2) continue // emoji and symbols draw their own colours
            val c = r.layoutInput.style.color
            if (!c.isSpecified) continue
            val b = n.boundsInRoot
            if (b.top < 0 || b.bottom > barTop || b.left < 0 || b.right > bmp.width || b.height < 4) continue
            val bg = background(bmp, b.left.toInt() - 2, b.top.toInt() - 2, b.right.toInt() + 2, b.bottom.toInt() + 2, c) ?: continue
            val ink = c.compositeOver(bg)
            if (!drawn(bmp, b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt(), ink)) continue // still fading in, or covered
            val k = ratio(ink, bg)
            if (k < 3f) {
                val key = "$theme | $screen | ${txt.take(48)}"
                if (key !in found) found[key] = "%.1f:1  text #%06X on #%06X".format(k, ink.toArgb24(), bg.toArgb24())
            }
        }
    }

    private fun Color.toArgb24() = ((red * 255).toInt() shl 16) or ((green * 255).toInt() shl 8) or (blue * 255).toInt()

    private fun save(bmp: Bitmap, k: Int) {
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "look-$theme-${screen.replace(' ', '_')}-$k.png")).use { small.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    /** Down the page a screenful at a time, checking and photographing each. */
    private fun walk(name: String) {
        screen = name
        var k = 0
        var bmp = grab(); inspect(bmp); save(bmp, k++)
        while (k < 14) {
            val list = nodes(hasScrollAction()).filter { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }.maxByOrNull { it.boundsInRoot.height } ?: break
            val range = list.config[SemanticsProperties.VerticalScrollAxisRange]
            val before = range.value()
            try {
                rule.onNode(SemanticsMatcher("id ${list.id}") { it.id == list.id }).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, list.boundsInRoot.height * 0.7f) }
            } catch (_: Throwable) { break }
            advance(1600)
            val after = nodes(SemanticsMatcher("id ${list.id}") { it.id == list.id }).firstOrNull()?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value() ?: break
            if (abs(after - before) < 2f) break
            bmp = grab(); inspect(bmp); save(bmp, k++)
        }
    }

    private fun installFakeApps() {
        val pm = org.robolectric.Shadows.shadowOf(rule.activity.packageManager)
        for ((pkg, label) in listOf("com.whatsapp" to "WhatsApp", "com.spotify.music" to "Spotify", "org.telegram.messenger" to "Telegram", "com.instagram.android" to "Instagram")) {
            val ai = android.content.pm.ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; name = label }
            pm.installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = ai })
            val ri = android.content.pm.ResolveInfo().apply {
                activityInfo = android.content.pm.ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = ai; nonLocalizedLabel = label }
                nonLocalizedLabel = label
            }
            pm.addResolveInfoForIntent(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), ri)
        }
        app.thematic.core.InstalledApps.get(rule.activity).refresh()
    }

    private fun tab(label: String) { rule.onAllNodesWithContentDescription(label, ignoreCase = true).onFirst().performClick(); advance(1500) }
    private fun back() { rule.activity.onBackPressedDispatcher.onBackPressed(); advance(1200) }

    private fun click(text: String): Boolean {
        val n = nodes(androidx.compose.ui.test.hasText(text, substring = true, ignoreCase = true)).firstOrNull() ?: return false
        return try { rule.onNode(SemanticsMatcher("id ${n.id}") { it.id == n.id }).performClick(); advance(1500); true } catch (_: Throwable) { false }
    }

    private fun everyScreen(t: String) {
        theme = t
        Store.init(rule.activity)
        // the first-run pages too, in this look
        Store.update { it.copy(onboarded = false, squad = emptyList(), packId = null, themePicked = true, theme = t, deviceScanned = false, live = false, atHome = app.thematic.engine.AtHome.SPOTS) }
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(2500)
        var step = 0
        walk("Intro ${step++}")
        for (label in listOf("Let's set it up", "Looks right", "Done", "Pick my first pack")) {
            advance(6000)
            if (click(label)) walk("Intro ${step++}")
        }
        Store.update { it.copy(onboarded = true, deviceScanned = true) }
        Store.wearPack("midnight")
        advance(2500)
        tab("Packs"); walk("Packs")
        Store.openRoute.value = "pack/midnight"; advance(2500); walk("Pack page"); back()
        tab("Squad"); walk("Squad")
        // who lives where, down to the app
        installFakeApps()
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(3); advance(800)
        val change = nodes(androidx.compose.ui.test.hasText("Change", ignoreCase = true)).getOrNull(2)
        if (change != null) {
            rule.onNode(SemanticsMatcher("id ${change.id}") { it.id == change.id }).performClick(); advance(1200)
            if (click("App icons")) walk("Which app")
        }
        if (click("Add a friend")) { advance(1200); walk("Add a friend"); back() }
        tab("World"); walk("World")
        tab("Care"); walk("Care")
        Store.openRoute.value = "care/midnight.mochi"; advance(2500); walk("Care page"); back()
        tab("Settings"); walk("Settings")
        val f = File(dir, "look-contrast.txt")
        f.appendText("==== $t\n" + found.entries.joinToString("\n") { "${it.key}  ${it.value}" } + "\n")
        println("LOOK $t\n" + found.entries.joinToString("\n") { "LOOK ${it.key}  ${it.value}" })
        assertTrue("text you can't read in $t:\n" + found.entries.joinToString("\n") { "${it.key}  ${it.value}" }, found.isEmpty())
    }

    @Test fun arcade() = everyScreen("arcade")
    @Test fun street() = everyScreen("street")
    @Test fun sweet() = everyScreen("sweet")
    @Test fun paper() = everyScreen("paper")
}
