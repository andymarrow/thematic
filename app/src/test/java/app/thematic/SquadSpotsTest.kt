package app.thematic

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performScrollToIndex
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.InstalledApps
import app.thematic.core.Store
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.World
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

/** You decide who lives where: a spot for each friend, and even the exact app they sit on. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class SquadSpotsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun shot(name: String) {
        rule.mainClock.advanceTimeByFrame()
        val v = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        val small = Bitmap.createScaledBitmap(bmp, bmp.width / 3, bmp.height / 3, true)
        FileOutputStream(File(dir, "ui-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun advance(ms: Long) { var left = ms; while (left > 0) { rule.mainClock.advanceTimeBy(16); left -= 16 } }
    private fun click(text: String) = rule.onAllNodesWithText(text, substring = true, ignoreCase = true).onFirst().performClick()
    private fun tap(text: String) = rule.onAllNodesWithText(text).onFirst().performClick()

    private val fakeApps = listOf(
        "com.whatsapp" to "WhatsApp", "com.instagram.android" to "Instagram", "com.spotify.music" to "Spotify",
        "com.google.android.youtube" to "YouTube", "org.telegram.messenger" to "Telegram", "com.android.chrome" to "Chrome",
    )

    private fun installFakeApps() {
        val pm = shadowOf(rule.activity.packageManager)
        for ((pkg, label) in fakeApps) {
            val ai = ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label; name = label }
            pm.installPackage(PackageInfo().apply { packageName = pkg; applicationInfo = ai })
            val ri = ResolveInfo().apply {
                activityInfo = ActivityInfo().apply { packageName = pkg; name = "$pkg.Main"; applicationInfo = ai; nonLocalizedLabel = label }
                nonLocalizedLabel = label
            }
            pm.addResolveInfoForIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), ri)
        }
        InstalledApps.get(rule.activity).refresh()
    }

    /** Someone with their own app goes and sits on it, and whoever was borrowing it moves over. */
    @Test
    fun ownAppWins() {
        val noIcons = object : Engine.AppInfoSource {
            override fun icon(pkg: String): Bitmap? = null
            override fun label(pkg: String): String? = pkg
        }
        val w = World().apply {
            width = 1080f; height = 2340f; dp = 2.75f; statusBarH = 80f; navBarH = 60f; onHomeScreen = true
            appIcons = listOf("com.whatsapp", "com.spotify.music", "com.android.chrome", "org.telegram.messenger").mapIndexed { i, pkg ->
                val x = 90f + i * 240f; Anchor("app:$pkg:$i", AnchorKind.APP_ICON, RectF(x, 1500f, x + 160f, 1660f), pkg, pkg)
            }
        }
        val pack = Packs.byId("midnight")!!
        val a = pack.members[0]; val b = pack.members[1]
        val e = Engine(w, noIcons)
        // WhatsApp starts out as Mochi's own app
        e.config = Engine.Config(atHome = AtHome.SPOTS, homeApps = mapOf(a.id to "com.whatsapp"))
        e.setSquad(listOf(a to Spot.APPS, b to Spot.APPS))
        repeat(60 * 6) { e.step(1f / 60f) }
        val wa = w.appIcons.first { it.pkg == "com.whatsapp" }
        val pa = e.pets.first { it.id == a.id }; val pb = e.pets.first { it.id == b.id }
        println("SPOTS before: ${a.name} on ${pa.iconId}, ${b.name} on ${pb.iconId}")
        assertEquals("${a.name} sits on WhatsApp", wa.id, pa.iconId)
        // now WhatsApp is the other one's own app
        e.config = e.config.copy(homeApps = mapOf(b.id to "com.whatsapp"))
        w.version++
        repeat(60 * 12) { e.step(1f / 60f) }
        println("SPOTS after: ${a.name} on ${pa.iconId} at ${pa.x}, ${b.name} on ${pb.iconId} at ${pb.x} (WhatsApp at ${wa.rect.centerX()})")
        assertEquals("${b.name} sits on their own app", wa.id, pb.iconId)
        assertTrue("${a.name} moved to another app", pa.iconId != null && pa.iconId != wa.id)
        assertTrue("${b.name} actually got there", kotlin.math.abs(pb.x - wa.rect.centerX()) < 30f * w.dp)
    }

    /** On the squad page: open "Lives on", see every place at once, pick app icons, then pick an app. */
    @Test
    fun pickWhereTheyLive() {
        Store.init(rule.activity)
        Store.update { it.copy(onboarded = true, themePicked = true, theme = "sweet", live = true, atHome = AtHome.FREE) }
        Store.wearPack("midnight")
        installFakeApps()
        rule.mainClock.autoAdvance = false
        rule.setContent { ThematicTheme { App() } }
        advance(1500)
        rule.onAllNodesWithContentDescription("Squad").onFirst().performClick()
        advance(2000)
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(3)
        advance(800)
        // Tofu's card (the third): the top ones are tucked under the live preview
        val first = Store.settings.value.squad[2]
        rule.onNodeWithTag("lives-${first.memberId}", useUnmergedTree = true).performClick()
        advance(1200)
        shot("squad-21-where")
        tap("App icons")
        advance(1500)
        // scroll down like a thumb would, to the app grid
        rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.45f, durationMillis = 400) }
        advance(1500)
        shot("squad-22-which-app")
        rule.onAllNodesWithText("Telegram").onFirst().performClick()
        advance(1200)
        val now = Store.settings.value.squad.first { it.memberId == first.memberId }
        println("SPOTS picked: ${now.spot} ${now.app}")
        assertEquals(Spot.APPS, now.spot)
        assertEquals("org.telegram.messenger", now.app)
        assertEquals("org.telegram.messenger", Store.settings.value.engineConfig().homeApps[first.memberId])
        shot("squad-23-lives-on-telegram")
        rule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(1)
        advance(800)
        shot("squad-20-free-roam-note")
        click("Keep them in their spots")
        advance(600)
        assertEquals(AtHome.SPOTS, Store.settings.value.atHome)
        Store.update { s -> s.copy(squad = s.squad.map { it.copy(app = null, spot = Packs.member(it.memberId)!!.spot) }) }
    }
}
