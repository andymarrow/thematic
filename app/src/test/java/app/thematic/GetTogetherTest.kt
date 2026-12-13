package app.thematic

import android.graphics.Bitmap
import android.graphics.RectF
import app.thematic.character.Packs
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Together
import app.thematic.engine.World
import app.thematic.world.Bible
import app.thematic.world.Tie
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The user's own words: "even when I put them on the same place nothing happens". Putting two of
 * them together has to work wherever they live: hanging off the battery, napping on the clock,
 * sitting on an app. And left alone on their spots, they still visit each other now and then.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class GetTogetherTest {
    private val dt = 1f / 60f
    private val dp = 2.75f

    private fun world(): World = World().apply {
        width = 1080f; height = 2400f; this.dp = this@GetTogetherTest.dp; statusBarH = 96f; navBarH = 60f
        statusAnchors = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(60f, 28f, 172f, 74f)),
            Anchor("sb:notifs", AnchorKind.NOTIFS, RectF(200f, 30f, 330f, 72f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(800f, 34f, 850f, 68f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(860f, 34f, 910f, 68f)),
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

    /** The phone as a picture: wallpaper, the status bar icons, the apps and whoever's out. */
    private fun picture(e: Engine): Bitmap {
        val w = e.world
        val bmp = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, w.height, 0xFF2E3A5C.toInt(), 0xFF8C9BD6.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.width, w.height, paint)
        paint.shader = null
        paint.color = 0xFFEDE6F7.toInt()
        for (a in w.statusAnchors) c.drawRoundRect(a.rect, 10f, 10f, paint)
        paint.color = 0xFFB9A6E8.toInt()
        for (a in w.appIcons) c.drawRoundRect(a.rect, 40f, 40f, paint)
        e.draw(c)
        return bmp
    }

    /** Close-ups: each frame cropped to a square around where the pair is, side by side. */
    private fun strip(frames: List<Pair<Bitmap, android.graphics.PointF>>, name: String) {
        val box = 620; val out1 = 420
        val out = Bitmap.createBitmap(frames.size * out1 + 12 * (frames.size + 1), out1 + 24, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(out)
        c.drawColor(0xFFFAF6F0.toInt())
        var x = 12
        for ((b, at) in frames) {
            val l = (at.x - box / 2f).toInt().coerceIn(0, b.width - box)
            val t = (at.y - box * 0.62f).toInt().coerceIn(0, b.height - box)
            val crop = Bitmap.createBitmap(b, l, t, box, box)
            c.drawBitmap(Bitmap.createScaledBitmap(crop, out1, out1, true), x.toFloat(), 12f, null)
            x += out1 + 12
        }
        val dir = java.io.File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
        java.io.FileOutputStream(java.io.File(dir, "$name.png")).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** A pack with someone they have a story with, everyone on their own spots. */
    private fun midnight(): Engine {
        val e = Engine(world(), noIcons)
        e.config = Engine.Config(atHome = AtHome.SPOTS)
        val pack = Packs.byId("midnight")!!
        e.setSquad(pack.members.map { it to it.spot })
        repeat(60 * 8) { e.step(dt) }
        return e
    }

    /** Drag the clock napper over and drop it right on the one hanging off the battery. */
    @Test
    fun dropOneOntoAnotherOnTheStatusBar() {
        var stories = 0; var kinds = mutableListOf<Together>()
        repeat(4) { trial ->
            val e = midnight()
            e.spontaneousMeets = false
            var story: String? = null
            e.onTogether = { _, _, k, text, _ -> story = text; kinds += k }
            val battery = e.pets.first { it.spot == app.thematic.character.Spot.BATTERY }
            val mover = e.pets.first { it !== battery && it.spot != app.thematic.character.Spot.APPS }
            println("TOGETHER trial $trial: ${mover.member.name} (${mover.spot}, ${mover.mode}) onto ${battery.member.name} (${battery.stance}) tie=${Bible.bonds.firstOrNull { (it.a == mover.id && it.b == battery.id) || (it.b == mover.id && it.a == battery.id) }?.tie}")
            e.pickUp(mover, mover.x, mover.y - 20f)
            // a finger slides across the status bar
            for (i in 0..30) {
                val f = i / 30f
                e.dragTo(mover, mover.x + (battery.x - mover.x) * f * 0.3f, mover.y)
                e.step(dt)
            }
            e.dragTo(mover, battery.x, battery.y)
            repeat(12) { e.step(dt) }
            fun mid() = android.graphics.PointF((mover.x + battery.x) / 2f, (mover.y + battery.y) / 2f)
            val pics = if (trial == 0) mutableListOf(picture(e) to mid()) else null
            e.release(mover, 0f, 0f)
            e.step(dt)
            val m = e.meet
            assertTrue("dropping ${mover.member.name} onto ${battery.member.name} gets them together (trial $trial)", m != null && setOf(m.a, m.b) == setOf(mover, battery))
            var t = 0f
            var shot = 0
            while (t < 40f && story == null) {
                e.step(dt); t += dt
                if (pics != null && (shot == 0 && t > 2.5f || shot == 1 && t > 7f)) {
                    pics += picture(e) to mid(); shot++
                }
            }
            pics?.let { strip(it, "together-drop") }
            println("TOGETHER trial $trial: ${m?.kind} -> ${story ?: "nothing within 40 s"}")
            if (story != null) stories++
            // and afterwards both go back to their spots
            repeat(60 * 25) { e.step(dt) }
            for (p in listOf(mover, battery)) {
                println("TOGETHER   ${p.member.name} back: mode=${p.mode} at ${(p.x / dp).toInt()},${(p.y / dp).toInt()} home ${(p.homeX / dp).toInt()},${(p.homeY / dp).toInt()}")
                assertTrue("${p.member.name} gets back to their spot", p.mode != Mode.HIDDEN && hypot(p.x - p.homeX, p.y - p.homeY) < 30f * dp)
            }
        }
        assertTrue("they actually do something together, then it shows up as a story ($stories/4)", stories >= 3)
    }

    /** Left alone on their spots for a few minutes, they visit each other (and go back up after). */
    @Test
    fun spotDwellersVisitNowAndThen() {
        val e = midnight()
        val met = mutableListOf<String>()
        e.onTogether = { a, b, k, _, _ -> met += "${a.member.name}+${b.member.name} $k" }
        repeat(60 * 60 * 6) { e.step(dt) }      // six minutes on the home screen
        println("TOGETHER visits in 6 min: $met")
        assertTrue("on their spots they still see each other every few minutes (${met.size})", met.size in 1..5)
        // then they all settle back (the app-icon one may be hopping to another app, which is its home now)
        var settled = false
        var t = 0f
        while (t < 60f && !settled) {
            e.step(dt); t += dt
            settled = e.meet == null && e.pets.all { it.mode == Mode.PERCH && !it.travel && hypot(it.x - it.homeX, it.y - it.homeY) < 30f * dp }
        }
        if (!settled) println("TOGETHER not settled: " + e.pets.joinToString { "${it.member.name}:${it.spot}/${it.mode}${if (it.travel) "T" else ""} ${(it.x / dp).toInt()},${(it.y / dp).toInt()}->${(it.homeX / dp).toInt()},${(it.homeY / dp).toInt()}" })
        assertTrue("everyone goes back to their spot in the end", settled)
    }

    /** "Get together" from the app picks the pair with the strongest story. */
    @Test
    fun getTogetherPicksAStory() {
        val e = midnight()
        e.spontaneousMeets = false
        assertTrue("someone gets together", e.getTogether())
        val m = e.meet!!
        val tie = Bible.bonds.firstOrNull { (it.a == m.a.id && it.b == m.b.id) || (it.b == m.a.id && it.a == m.b.id) }?.tie
        println("TOGETHER get together: ${m.a.member.name}+${m.b.member.name} ${m.kind} tie=$tie")
        if (tie == Tie.BEEF) assertTrue("beef never hugs", m.kind != Together.HUG)
        var t = 0f
        while (t < 40f && e.meet != null) { e.step(dt); t += dt }
        assertTrue("it plays out within 40 s", e.meet == null)
        assertTrue("nobody fell off the world", e.pets.all { it.x in 0f..1080f && abs(it.y) < 2400f })
    }
}
