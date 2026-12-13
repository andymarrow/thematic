package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.character.Spot
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Social
import app.thematic.engine.Together
import app.thematic.engine.World
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Two friends meet on the home screen and do something together. Every activity is played start to
 * finish, filmed as a strip, and has to end with both friends free again and a line for the story log.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TogetherTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val dt = 1f / 60f

    private fun world(): World = World().apply {
        width = 1080f; height = 2400f; dp = 2.75f; statusBarH = 96f; navBarH = 60f
        statusAnchors = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(60f, 28f, 172f, 74f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(936f, 34f, 1018f, 68f)),
        )
        val pk = listOf("com.instagram.android", "com.whatsapp", "com.spotify.music", "com.google.android.youtube")
        appIcons = pk.mapIndexed { i, p ->
            val x = 95f + i * 250f; val y = 1500f
            Anchor("app:$p", AnchorKind.APP_ICON, RectF(x, y, x + 150f, y + 150f), p, p.substringAfterLast('.'))
        }
        onHomeScreen = true
    }

    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    private fun phone(c: Canvas, w: World) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, w.height, 0xFF2E3A5C.toInt(), 0xFF8C9BD6.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.width, w.height, p)
        p.shader = null
        val cols = listOf(0xFFE1306C, 0xFF25D366, 0xFF1DB954, 0xFFFF0033)
        for ((i, a) in w.appIcons.withIndex()) { p.color = cols[i].toInt(); c.drawRoundRect(a.rect, 48f, 48f, p) }
    }

    private fun crop(e: Engine, cx: Float): Bitmap {
        val w = e.world
        val full = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(full)
        phone(c, w)
        e.draw(c)
        val floor = w.height - w.navBarH
        val left = (cx - 330f).toInt().coerceIn(0, w.width.toInt() - 660)
        val top = (floor - 380f).toInt()
        return Bitmap.createBitmap(full, left, top, 660, 400)
    }

    private fun duo(a: String, b: String): Engine {
        val e = Engine(world(), noIcons)
        e.config = Engine.Config(atHome = AtHome.FREE)
        e.setSquad(listOf(Packs.member(a)!! to Spot.BATTERY, Packs.member(b)!! to Spot.CLOCK))
        repeat(120) { e.step(dt) }
        return e
    }

    private fun save(name: String, bmp: Bitmap) {
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun everyActivityPlaysOut() {
        val kinds = Together.entries
        val shots = 5
        val sheet = Bitmap.createBitmap(shots * 330, kinds.size * 220, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        val label = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 26f; isFakeBoldText = true }
        val pairs = listOf("midnight.ginger" to "midnight.mochi", "bears.cocoa" to "bakery.puff", "heroes.zap" to "garage.zoom")
        for ((row, kind) in kinds.withIndex()) {
            val (ia, ib) = pairs[row % pairs.size]
            val e = duo(ia, ib)
            var told: String? = null
            e.onTogether = { _, _, k, text, _ -> assertEquals(kind, k); told = text }
            assertTrue("$kind starts", e.startTogether(kind))
            val m = e.meet!!
            // walk over (status bar folk climb down first)
            var t = 0f
            while (m.phase == 0 && t < 40f && e.meet != null) { e.step(dt); t += dt }
            if (m.phase != 1) println("$kind stuck: meet=${e.meet} " + e.pets.joinToString { p -> "${p.member.name} mode=${p.mode} travel=${p.travel} x=${p.x.toInt()},${p.y.toInt()} home=${p.homeX.toInt()},${p.homeY.toInt()} ${p.homeSurf} roam=${p.roam}" })
            assertEquals("$kind: both arrived", 1, m.phase)
            // film the activity
            var k = 0
            val total = 14f
            var tt = 0f
            val every = 1.4f
            var next = 0.3f
            while (e.meet != null && tt < 30f) {
                e.step(dt); tt += dt
                if (tt >= next && k < shots) {
                    val b = Bitmap.createScaledBitmap(crop(e, m.cx), 330, 200, true)
                    sc.drawBitmap(b, k * 330f, row * 220f, null)
                    k++; next += if (kind == Together.FOOTBALL || kind == Together.NAP) total / shots else every
                }
            }
            sc.drawText("${kind.emoji} ${kind.label}", 10f, row * 220f + 214f, label)
            assertNull("$kind finishes", e.meet)
            assertNotNull("$kind tells a story", told)
            assertTrue("$kind: both free again", e.pets.all { it.meet == null && !it.meetHidden })
            println("$kind: $told")
        }
        save("together-sheet", sheet)
    }

    @Test
    fun personalitiesPickTheirThings() {
        val r = Random(7)
        val sleepy = (0 until 400).map { Social.pick(Personality.SLEEPY, Personality.SLEEPY, 50, r) }
        assertTrue("sleepy friends nap", sleepy.count { it == Together.NAP } > sleepy.count { it == Together.FOOTBALL } * 3)
        val sporty = (0 until 400).map { Social.pick(Personality.ENERGETIC, Personality.PLAYFUL, 50, r) }
        assertTrue("hyper + playful play football or tag", sporty.count { it == Together.FOOTBALL || it == Together.TAG } > 120)
        val shy = (0 until 400).map { Social.pick(Personality.SHY, Personality.SWEET, 20, r) }
        assertEquals("shy ones don't hug strangers", 0, shy.count { it == Together.HUG })
    }

    @Test
    fun freeRoamMeetsUpOnItsOwn() {
        val e = duo("midnight.ginger", "midnight.mochi")
        var stories = 0
        e.onTogether = { _, _, _, _, _ -> stories++ }
        var t = 0f
        while (t < 600f) { e.step(1f / 30f); t += 1f / 30f }
        assertTrue("two playful cats found something to do in 10 minutes ($stories)", stories >= 2)
        // on their spots they mostly stay put: a visit now and then, then straight back up
        val s = Engine(world(), noIcons)
        s.config = Engine.Config(atHome = AtHome.SPOTS)
        s.setSquad(listOf(Packs.member("midnight.ginger")!! to Spot.BATTERY, Packs.member("midnight.mochi")!! to Spot.CLOCK))
        var n = 0
        s.onTogether = { _, _, _, _, _ -> n++ }
        t = 0f
        while (t < 300f) { s.step(1f / 30f); t += 1f / 30f }
        // visits are spaced 96 to 240 s apart for two playful ones (Engine: nextMeetAt), so 1 to 3 in 5 minutes
        assertTrue("on their spots they only pop down now and then ($n in 5 min)", n in 1..3)
        while (t < 360f && (s.meet != null || s.pets.any { it.mode != Mode.PERCH || it.travel })) { s.step(1f / 30f); t += 1f / 30f }
        for (p in s.pets) assertTrue("${p.member.name} is back on its spot", hypot(p.x - p.homeX, p.y - p.homeY) < 30f * 2.75f)
    }
}
