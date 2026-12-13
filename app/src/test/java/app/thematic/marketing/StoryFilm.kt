package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Engine
import app.thematic.engine.Meet
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.PhoneEvent
import app.thematic.engine.Together
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Marketing film, one continuous story: "left my phone alone for one minute…"
 *  1. Everyone on their spots.            2. Rex lets go of the battery, falls, bounces off the apps, lands.
 *  3. Rex and Lily kick the ball, the camera follows it across the screen…
 *  4. …to Bamboo and Peachy's dance-off; music comes on and the whole screen joins the party.
 *  5. You're back (the screen lights up): everyone scrambles home, climbing walls, hopping icons.
 *  6. On their spots, they wave "hi!" like nothing happened.
 * Two engines share the screen (one get-together each), so football and the dance-off happen at once.
 * A director moves one smooth camera with the action; the scramble home runs at 2.2x.
 * Frames: shots.dir/film-story/ (1080x1920, 30 fps) and cues.txt for sound and captions.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StoryFilm {
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "film-story").also { it.deleteRecursively(); it.mkdirs() }

    private class Cam(var fx: Float, var fy: Float, var z: Float)

    @Test
    fun film() {
        val set = PhoneSet()
        fun engine(homeApps: Map<String, String>): Engine = Engine(set.world(), object : Engine.AppInfoSource {
            override fun icon(pkg: String): Bitmap? = null
            override fun label(pkg: String): String? = pkg
        }).apply {
            setTypeface(set.body)
            config = Engine.Config(scale = 1.5f, homeApps = homeApps)
            spontaneousMeets = false
        }
        fun m(id: String) = Packs.member(id)!!
        // A: the left side of the story (Rex on the battery, Lily on Messages, Momo asleep on the clock)
        val a = engine(mapOf("pond.lily" to "app.messages"))
        a.setSquad(listOf(m("dino.rex") to Spot.BATTERY, m("pond.lily") to Spot.APPS, m("bakery.momo") to Spot.CLOCK))
        // B: the right side (Bamboo on Notes, Peachy on Settings)
        val b = engine(mapOf("bears.bamboo" to "app.notes", "pond.peachy" to "app.settings"))
        b.setSquad(listOf(m("bears.bamboo") to Spot.APPS, m("pond.peachy") to Spot.APPS))
        set.extra = listOf(b)
        repeat(60 * 4) { a.step(1f / 60f); b.step(1f / 60f) }
        fun pet(e: Engine, n: String): Pet = e.pets.first { it.member.name == n }
        val rex = pet(a, "Rex"); val lily = pet(a, "Lily")
        val start = Engine::class.java.getDeclaredMethod("startMeet", Pet::class.java, Pet::class.java, Together::class.java, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
        val goHome = Engine::class.java.getDeclaredMethod("goHome", Pet::class.java).apply { isAccessible = true }
        val wrap = Engine::class.java.getDeclaredMethod("after", Meet::class.java, Float::class.javaPrimitiveType, String::class.java).apply { isAccessible = true }

        val cues = StringBuilder()
        fun cue(s: String, t: Float) { cues.append("%s %.2f\n".format(s, t)) }
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val w = a.world
        val floor = w.floorY()
        val cam = Cam(540f, 760f, 1.0f)
        var speed = 1f
        var t = 0f; var f = 0
        // story state
        var fell = -1f; var landed = -1f; var football: Meet? = null; var kickAt = -1f; var kicks = 0
        var dance: Meet? = null; var party = -1f; var back = -1f; var home = -1f; var hi = -1f
        var lastRexMode = rex.mode; var lastVy = 0f; var lastRexY = rex.y
        while (f < 30 * 40) {
            // ------------------------------------------------------------ the story
            if (fell < 0 && t >= 1.9f) { a.fall(rex, -520f * w.dp, -260f * w.dp); fell = t; cue("fall", t) }
            if (fell >= 0 && landed < 0) {
                val vy = rex.y - lastRexY
                if (rex.mode == Mode.FALL && lastVy > 1f && vy < -1f) cue("bounce", t)
                lastVy = vy; lastRexY = rex.y
                if (lastRexMode == Mode.FALL && rex.mode != Mode.FALL) { landed = t; cue("land", t) }
                lastRexMode = rex.mode
            }
            if (landed >= 0 && football == null && t > landed + 0.5f) {
                if (start.invoke(a, rex, lily, Together.FOOTBALL, true) as Boolean) { football = a.meet; cue("football", t) }
            }
            if (dance == null && t >= 4.2f) {
                if (start.invoke(b, pet(b, "Bamboo"), pet(b, "Peachy"), Together.DANCE, true) as Boolean) { dance = b.meet; cue("dance", t) }
            }
            football?.let { fm ->
                if (fm.kicks != kicks) { kicks = fm.kicks; cue("kick", t); if (kickAt < 0) kickAt = t }
                if (kickAt >= 0 && fm.phase == 1 && t > kickAt + 1.0f) wrap.invoke(a, fm, 1.2f, "played football")
            }
            if (party < 0 && kickAt >= 0 && t > kickAt + 2.6f && dance?.phase == 1) {
                party = t; cue("party", t)
                a.onEvent(PhoneEvent.Music(true)); b.onEvent(PhoneEvent.Music(true))
            }
            if (party >= 0 && back < 0 && t > party + 2.6f) {
                back = t; cue("back", t)
                a.onEvent(PhoneEvent.Music(false)); b.onEvent(PhoneEvent.Music(false))
                b.meet?.let { wrap.invoke(b, it, 0.1f, "danced") }
                a.meet?.let { wrap.invoke(a, it, 0.1f, "played") }
            }
            val all = a.pets + b.pets
            // the scramble: once the get-togethers have wrapped up, everyone heads straight home
            if (back >= 0 && home < 0 && t > back + 0.25f && t < back + 0.4f) {
                for ((e, p) in a.pets.map { a to it } + b.pets.map { b to it })
                    if (hypot(p.x - p.homeX, p.y - p.homeY) > 14f * w.dp && !p.travel) goHome.invoke(e, p)
            }
            if (back >= 0 && home < 0 && t > back + 1.5f && a.meet == null && b.meet == null &&
                all.all { it.mode == Mode.PERCH && !it.travel && hypot(it.x - it.homeX, it.y - it.homeY) < 14f * w.dp }) { home = t; cue("home", t) }
            if (back >= 0 && home < 0 && t > back + 9f) { home = t; cue("home", t) }   // never wait forever
            if (home >= 0 && hi < 0 && t > home + 0.3f) { hi = t; cue("hi", t); a.onEvent(PhoneEvent.Unlocked); b.onEvent(PhoneEvent.Unlocked) }
            if (hi >= 0 && t > hi + 3.6f) break

            // ------------------------------------------------------------ the camera
            val fm = football
            val target = when {
                hi >= 0 || (back >= 0 && t > back + 0.4f) -> Cam(540f, 1150f, 0.70f)
                party >= 0 -> Cam(540f, floor - 300f / 1.15f, 1.15f)
                kickAt >= 0 && t < kickAt + 1.1f && fm != null -> Cam(fm.bx, floor - 200f, 1.5f)
                kickAt >= 0 && dance != null -> Cam(dance.cx, floor - 240f / 1.9f, 1.9f)
                fm != null -> Cam(fm.cx, floor - 200f, 1.6f)
                fell >= 0 -> Cam(rex.x, max(rex.y - 120f, 500f), 1.35f)
                else -> Cam(540f, 700f, 1.0f + 0.05f * t)
            }
            val k = 1f - exp(-(1f / 30f) * (if (fell >= 0 && landed < 0) 4.5f else 2.8f))
            cam.fx += (target.fx - cam.fx) * k; cam.fy += (target.fy - cam.fy) * k
            cam.z = exp(ln(cam.z) + (ln(target.z) - ln(cam.z)) * k)

            c.drawColor(0xFFF6EEE2.toInt())
            c.save(); c.translate(470f, 960f); c.scale(cam.z, cam.z)
            val half = 540f / cam.z
            val fx = if (cam.z > 1.0f) cam.fx.coerceIn(half - 40f, w.width - half + 40f) else cam.fx
            c.translate(-fx, -cam.fy)
            set.draw(c, a)
            c.restore()
            FileOutputStream(File(out, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            // ------------------------------------------------------------ time: the scramble home runs fast
            val want = if (back >= 0 && home < 0) 2.2f else if (landed >= 0 && fm != null && fm.phase == 0) 1.6f else 1f
            speed += (want - speed) * (1f - exp(-(1f / 30f) * 6f))
            var s = speed * 2f
            while (s > 0.01f) { val d = min(1f, s); a.step(d / 60f); b.step(d / 60f); s -= d }
            t += 1f / 30f; f++
            if (f % 30 == 0) println("STORY t=%.1f speed=%.2f ".format(t, speed) + all.joinToString { "${it.member.name}:${it.mode}/${it.act}" })
        }
        File(out, "cues.txt").writeText(cues.toString())
        println("STORY frames=$f\n$cues")
    }
}
