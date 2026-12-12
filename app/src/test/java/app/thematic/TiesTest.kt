package app.thematic

import android.graphics.Bitmap
import android.graphics.RectF
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Social
import app.thematic.engine.Together
import app.thematic.engine.World
import app.thematic.world.Bible
import app.thematic.world.Tie
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.random.Random

/**
 * Characters know each other: friends and family get on, rivals compete, beef is beef. On the real phone,
 * even on their own spots, they notice each other, never sit inside one another, hop over whoever is in
 * the way, and when you drop one next to another, something happens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TiesTest {
    private val dt = 1f / 60f
    private val dp = 2.75f

    private fun world(): World = World().apply {
        width = 1080f; height = 2400f; this.dp = this@TiesTest.dp; statusBarH = 96f; navBarH = 60f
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

    private fun pair(tie: Tie) = Bible.bonds.first { it.tie == tie && Packs.member(it.a) != null && Packs.member(it.b) != null }

    private fun engine(a: String, b: String, sa: Spot = Spot.ROAM, sb: Spot = Spot.ROAM): Engine {
        val e = Engine(world(), noIcons)
        e.config = Engine.Config(atHome = AtHome.SPOTS)
        e.setSquad(listOf(Packs.member(a)!! to sa, Packs.member(b)!! to sb))
        repeat(150) { e.step(dt) }
        // keep them where they are for the test (no wandering off on their own)
        for (p in e.pets) { p.think = 600f; p.roam = null }
        repeat(150) { e.step(dt) }
        // wait until both have actually got back to their spots (a balloon ride home can take a while)
        var k = 0
        while (k++ < 60 * 30 && e.pets.any { it.mode != Mode.PERCH || it.travel || it.vis < 1f || e.meet != null }) e.step(dt)
        return e
    }

    @Test
    fun beefIsBeef() {
        val beef = Bible.bonds.filter { it.tie == Tie.BEEF }
        assertTrue("the town has beef", beef.size >= 10)
        val rnd = Random(3)
        repeat(400) {
            val k = Social.pick(Personality.SWEET, Personality.SWEET, 15, rnd, Tie.BEEF)
            assertTrue("no hugs or naps with someone you can't stand ($k)", k != Together.HUG && k != Together.NAP && k != Together.COOK)
        }
        assertEquals(85, Social.start(Tie.BEST_FRIENDS, Personality.SHY, Personality.GRUMPY))
        assertEquals(15, Social.start(Tie.BEEF, Personality.SWEET, Personality.SWEET))
    }

    /** Drop one next to the one they can't stand, on their own spots: they glare, and usually it kicks off. */
    @Test
    fun droppedNextToBeef() {
        val b = pair(Tie.BEEF)
        var scuffles = 0; var sulks = 0; var bad = 0
        repeat(6) { trial ->
            val e = engine(b.a, b.b)
            var story: Boolean? = null
            e.onTogether = { _, _, _, _, good -> story = good }
            val p = e.pets[0]; val q = e.pets[1]
            val before = "p=${p.mode}/${p.act} at ${(p.x / dp).toInt()} q=${q.mode}/${q.act} at ${(q.x / dp).toInt()} meet=${e.meet?.kind}"
            p.x = (q.x + 30f * dp).coerceAtMost(1000f); p.y = q.y - 160f * dp
            e.fall(p, 0f, 0f)
            var sawSulk = false; var kind: Together? = null
            var landed = ""
            for (i in 0 until 60 * 40) {
                val was = p.mode
                e.step(dt)
                if (was == Mode.FALL && p.mode != Mode.FALL && landed.isEmpty())
                    landed = "gap=${((p.x - q.x) / dp).toInt()}dp dy=${((p.y - q.y) / dp).toInt()}dp q=${q.mode}/${q.act} travel=${q.travel} p=${p.act}"
                if (p.act == Act.SULK || q.act == Act.SULK) sawSulk = true
                if (kind == null) kind = e.meet?.kind
                if (story != null) break
            }
            if (sawSulk) sulks++
            if (kind == Together.SCUFFLE) scuffles++
            if (story == false) bad++
            println("TIES beef trial $trial: sulk=$sawSulk kind=$kind story=$story landed $landed | before $before")
        }
        assertTrue("they glare at each other ($sulks/6)", sulks >= 5)
        assertTrue("it kicks off now and then ($scuffles/6)", scuffles >= 1)
        assertTrue("beef never ends well ($bad)", bad >= 2)
    }

    /** Best friends dropped together hug it out. */
    @Test
    fun droppedNextToBestFriend() {
        val b = pair(Tie.BEST_FRIENDS)
        var hugs = 0
        repeat(5) {
            val e = engine(b.a, b.b)
            val p = e.pets[0]; val q = e.pets[1]
            p.x = (q.x + 30f * dp).coerceAtMost(1000f); p.y = q.y - 160f * dp
            e.fall(p, 0f, 0f)
            for (i in 0 until 60 * 4) { e.step(dt); if (e.meet != null) break }
            if (e.meet?.kind == Together.HUG) hugs++
        }
        assertTrue("best friends hug ($hugs/5)", hugs >= 2)
    }

    /** Two on the same bit of floor shuffle apart instead of sitting inside each other. */
    @Test
    fun personalSpace() {
        val b = pair(Tie.FRIENDS)
        val e = engine(b.a, b.b)
        val p = e.pets[0]; val q = e.pets[1]
        // nobody wanders off during the test
        p.setAct(Act.SLEEP, 999f); q.setAct(Act.SLEEP, 999f)
        q.homeX = p.homeX + 4f * dp; q.x = q.homeX
        repeat(60 * 4) { e.step(dt) }
        val gap = abs(p.x - q.x) / dp
        println("TIES personal space gap=${gap}dp")
        assertTrue("they made room (${gap}dp apart)", gap >= 28f)
    }

    /** On the way home, whoever is sitting on the floor in the way gets hopped over, not walked through. */
    @Test
    fun hopsOverWhoeverIsInTheWay() {
        val b = pair(Tie.FRIENDS)
        // a low row of apps just above the floor, on the right
        val w = world().apply {
            appIcons = listOf(600f, 850f).mapIndexed { i, x ->
                Anchor("app:x$i", AnchorKind.APP_ICON, RectF(x, 2180f, x + 150f, 2330f), "x$i", "x$i")
            }
        }
        val e = Engine(w, noIcons)
        e.config = Engine.Config(atHome = AtHome.SPOTS)
        e.setSquad(listOf(Packs.member(b.a)!! to Spot.APPS, Packs.member(b.b)!! to Spot.ROAM))
        repeat(150) { e.step(dt) }
        for (p in e.pets) { p.think = 600f; p.roam = null }
        val walker = e.pets[0]; val sitter = e.pets[1]
        // the sitter dozes on the floor between the walker and its app; the walker is dropped far to the left
        // let them finish any stroll first, then sit the sitter down between the walker and its app
        var k = 0
        while (k++ < 60 * 30 && e.pets.any { it.mode != Mode.PERCH || it.travel }) e.step(dt)
        sitter.homeX = 165f * dp; sitter.x = sitter.homeX
        repeat(60 * 2) { e.step(dt) }
        assertTrue("sitter is at its spot (${sitter.mode} ${sitter.x / dp})", sitter.mode == Mode.PERCH && abs(sitter.x - 165f * dp) < 6f * dp)
        sitter.setAct(Act.SLEEP, 999f)
        walker.x = 40f * dp; walker.y = 1900f
        e.fall(walker, 0f, 0f)
        var through = 0; var hops = 0; var lastMode = walker.mode
        for (i in 0 until 60 * 20) {
            e.step(dt)
            val onFloor = abs(walker.y - sitter.y) < 6f * dp
            if (walker.mode == Mode.WALK && onFloor && abs(walker.x - sitter.x) < 12f * dp && sitter.mode == Mode.PERCH) through++
            if (walker.mode == Mode.JUMP && lastMode == Mode.WALK && abs(walker.x - sitter.x) < 60f * dp) hops++
            if (walker.mode != lastMode) println("TIES walker ${walker.mode} at ${(walker.x / dp).toInt()},${(walker.y / dp).toInt()} sitter ${(sitter.x / dp).toInt()},${(sitter.y / dp).toInt()} ${sitter.mode}")
            lastMode = walker.mode
        }
        println("TIES hop: through=$through hops=$hops walker=(${walker.x / dp}, ${walker.y / dp}) home=(${walker.homeX / dp}) sitter=${sitter.x / dp}")
        assertEquals("never walks through someone", 0, through)
        assertTrue("hopped over them ($hops)", hops >= 1)
        assertTrue("and still got home", abs(walker.x - walker.homeX) < 10f * dp)
    }

    /** A filmstrip for the report: dropped next to the one they can't stand. */
    @Test
    fun beefStrip() {
        val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
        val b = pair(Tie.BEEF)
        for (seed in 0 until 8) {
            val e = engine(b.a, b.b)
            val p = e.pets[0]; val q = e.pets[1]
            p.x = (q.x + 30f * dp).coerceAtMost(1000f); p.y = q.y - 160f * dp
            e.fall(p, 0f, 0f)
            val frames = ArrayList<android.graphics.Bitmap>()
            var t = 0f; var next = 0.5f; var kind: Together? = null
            while (t < 16f && frames.size < 6) {
                e.step(dt); t += dt
                if (kind == null) kind = e.meet?.kind
                if (t >= next) { frames += crop(e, (p.x + q.x) / 2f); next += 2.4f }
            }
            if (kind != Together.SCUFFLE) continue
            val out = android.graphics.Bitmap.createBitmap(frames.size * 330, 200, android.graphics.Bitmap.Config.ARGB_8888)
            val c = android.graphics.Canvas(out)
            for ((i, f) in frames.withIndex()) c.drawBitmap(android.graphics.Bitmap.createScaledBitmap(f, 330, 200, true), i * 330f, 0f, null)
            FileOutputStream(File(dir, "ties-beef.png")).use { out.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            return
        }
    }

    private fun crop(e: Engine, cx: Float): android.graphics.Bitmap {
        val w = e.world
        val full = android.graphics.Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), android.graphics.Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(full)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.shader = android.graphics.LinearGradient(0f, 0f, 0f, w.height, 0xFF2E3A5C.toInt(), 0xFF8C9BD6.toInt(), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.width, w.height, paint)
        e.draw(c)
        val floor = w.height - w.navBarH
        val left = (cx - 330f).toInt().coerceIn(0, w.width.toInt() - 660)
        return android.graphics.Bitmap.createBitmap(full, left, (floor - 380f).toInt(), 660, 400)
    }
}
