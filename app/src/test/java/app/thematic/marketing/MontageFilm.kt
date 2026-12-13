package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Engine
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

/**
 * Marketing montage "what my phone does when I look away": eight pairs of friends, each doing one thing
 * together on its own home-screen page (football, dance-off, cooking, high five, coffee, play fight, hug,
 * nap), then the whole gang waving "hi!". Every clip is the real engine: the walk over is run off camera,
 * then the activity is filmed from a fixed camera so the edit can swipe between pages on the beat.
 *
 * Writes shots.dir/film-montage/<nn>-<kind>/f0000.png.. (1080x1920, 30 fps) and cues.txt per clip
 * (kicks, in clip time). marketing/montage/make.py cuts them together.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MontageFilm {
    private val root = File(System.getProperty("shots.dir") ?: "build/shots", "film-montage").also { it.deleteRecursively(); it.mkdirs() }

    private val scenes = listOf(
        Triple(Together.FOOTBALL, "dino.rex", "pond.lily"),
        Triple(Together.DANCE, "bears.bamboo", "pond.peachy"),
        Triple(Together.COOK, "bakery.puff", "bears.honey"),
        Triple(Together.HIGHFIVE, "pond.sunny", "dino.pip"),
        Triple(Together.COFFEE, "cafe.taro", "cafe.matcha"),
        Triple(Together.SCUFFLE, "spooky.gloop", "spooky.jelly"),
        Triple(Together.HUG, "bakery.momo", "bears.cocoa"),
        Triple(Together.NAP, "arctic.waddle", "arctic.pebble"),
    )

    private fun engine(set: PhoneSet): Engine {
        val e = Engine(set.world(), object : Engine.AppInfoSource {
            override fun icon(pkg: String): Bitmap? = null
            override fun label(pkg: String): String? = pkg
        })
        e.setTypeface(set.body)
        e.config = Engine.Config(scale = 1.5f)
        e.spontaneousMeets = false
        return e
    }

    private fun shoot(dir: File, set: PhoneSet, e: Engine, secs: Float, fx: Float, fy: Float, z: Float, each: (Int) -> Unit = {}) {
        dir.mkdirs()
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val n = (secs * 30).toInt()
        for (f in 0 until n) {
            each(f)
            c.drawColor(0xFFF6EEE2.toInt())
            c.save(); c.translate(470f, 960f); c.scale(z, z); c.translate(-fx, -fy)
            set.draw(c, e)
            c.restore()
            FileOutputStream(File(dir, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            e.step(1f / 60f); e.step(1f / 60f)
        }
    }

    @Test
    fun film() {
        val start = Engine::class.java.getDeclaredMethod("startMeet", Pet::class.java, Pet::class.java, Together::class.java, Boolean::class.javaPrimitiveType)
        start.isAccessible = true
        for ((i, sc) in scenes.withIndex()) {
            val (kind, a, b) = sc
            val set = PhoneSet().apply { page = i % 4; pages = 4 }
            val e = engine(set)
            e.setSquad(listOf(Packs.member(a)!! to Spot.APPS, Packs.member(b)!! to Spot.APPS))
            repeat(60 * 3) { e.step(1f / 60f) }
            check(start.invoke(e, e.pets[0], e.pets[1], kind, true) as Boolean) { "$kind did not start" }
            val m = e.meet!!
            var t = 0f
            while (m.phase == 0 && t < 60f) { e.step(1f / 60f); t += 1f / 60f }   // the walk over, off camera
            val floor = e.world.floorY()
            val z = if (kind == Together.FOOTBALL) 1.5f else 2.3f
            val fx = m.cx.coerceIn(540f / z - 40f, 1080f - 540f / z + 40f)
            val cues = StringBuilder()
            var kicks = m.kicks
            val dir = File(root, "%02d-%s".format(i, kind.name.lowercase()))
            shoot(dir, set, e, 3.4f, fx, floor - 290f / z, z) { f ->
                if (m.kicks != kicks) { kicks = m.kicks; cues.append("kick %.2f %.0f\n".format(f / 30f, m.bx)) }
            }
            File(dir, "cues.txt").writeText(cues.toString())
            println("MONTAGE $kind walked ${"%.1f".format(t)}s, phase now ${m.phase}")
        }
        // the finale: the whole gang on their spots, then you're back and everyone waves
        val set = PhoneSet().apply { page = 0; pages = 4 }
        val e = engine(set)
        fun m(id: String) = Packs.member(id)!!
        e.setSquad(listOf(m("dino.rex") to Spot.BATTERY, m("bakery.momo") to Spot.CLOCK, m("pond.lily") to Spot.NOTIFICATIONS,
            m("bears.bamboo") to Spot.APPS, m("pond.peachy") to Spot.APPS, m("spooky.gloop") to Spot.APPS))
        repeat(60 * 4) { e.step(1f / 60f) }
        shoot(File(root, "99-finale"), set, e, 4.0f, 540f, 1010f, 0.62f) { f -> if (f == 6) e.onEvent(PhoneEvent.Unlocked) }
    }
}
