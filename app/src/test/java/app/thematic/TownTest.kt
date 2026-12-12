package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.world.Bible
import app.thematic.world.Doing
import app.thematic.world.Place
import app.thematic.world.Town
import app.thematic.world.TownPainter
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class TownTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String) = null
        override fun label(pkg: String) = null
    }

    private fun town(minute: Int, seed: Int = 7): Town {
        Store.init(ApplicationProvider.getApplicationContext())
        val t = Town(3f, noIcons, seed)
        t.fast = true
        t.clock = 20_000.0 * 1440.0 + minute
        t.layout(780f * 3f)
        t.settleAll()
        return t
    }

    @Test
    fun everyoneHasAStoryAndTies() {
        val members = Packs.all.flatMap { it.members }.map { it.id }.distinct()
        val missing = members.filter { it !in Bible.bios }
        assertTrue("no story for: $missing", missing.isEmpty())
        for (b in Bible.bonds) {
            assertTrue("bond with unknown id: ${b.a} / ${b.b}", b.a in Bible.bios && b.b in Bible.bios && b.a != b.b)
            assertTrue("bond ${b.a}–${b.b} has no scenes", b.scenes.isNotEmpty())
        }
        val pairs = Bible.bonds.map { if (it.a < it.b) it.a + it.b else it.b + it.a }
        assertEquals("a pair is listed twice", pairs.size, pairs.toSet().size)
        val lonely = members.filter { id -> Bible.bonds.none { (it.a == id || it.b == id) && it.tie.good } }
        assertTrue("nobody to love: $lonely", lonely.isEmpty())
        for (bio in Bible.bios.values) {
            assertTrue("${bio.id}: say something", bio.lines.size >= 3)
            assertTrue("${bio.id}: hours", bio.wake in 0..23 && bio.sleep in 0..23)
        }
    }

    @Test
    fun aDayInTown() {
        val t = town(8 * 60 + 40)
        val w = 360f * 3f
        var met = 0; var squared = 0
        val seenKinds = HashSet<String>()
        // a few hours, fast: people commute, work, meet, and nobody stands inside anybody
        repeat(60 * 30 * 3) { i ->
            val focus = t.folks[(i / 300) % t.folks.size].pet.x
            t.step(1f / 30f, focus - w / 2f, focus + w / 2f)
            for (e in t.encounters) if (e.phase == 1 && e.t < 1f / 29f) { met++; if (e.bad) squared++; seenKinds.add(e.kind.name) }
            if (i % 300 == 0) {
                for (f in t.folks) {
                    val p = f.pet
                    assertTrue("${f.id} lost: x=${p.x} y=${p.y}", p.x.isFinite() && p.y.isFinite() && p.x >= -50f && p.x <= t.width + 50f)
                    if (!f.settled || f.inside || f.meet != null) continue
                    for (o in t.folks) {
                        if (o === f || !o.settled || o.inside || o.meet != null) continue
                        if (abs(o.pet.y - p.y) < 2f && abs(o.pet.x - p.x) < 30f * 3f) {
                            throw AssertionError("${f.id} and ${o.id} stand inside each other at ${p.x}")
                        }
                    }
                }
            }
        }
        println("TOWN: met=$met squared=$squared kinds=$seenKinds news=${t.news.size}")
        t.news.take(12).forEach { println("TOWN NEWS: ${it.emoji} ${it.text} @ ${it.place.label}") }
        assertTrue("people should get together (met=$met)", met >= 10)
        assertTrue("the news should have stories", t.news.size >= 5)
    }

    @Test
    fun nightOwlsAndSleepers() {
        val t = town(3 * 60)
        val asleep = t.folks.count { it.inside && it.doing == Doing.ASLEEP }
        val up = t.folks.count { !it.inside }
        println("TOWN 3am: asleep=$asleep up=$up")
        assertTrue("most of town sleeps at 3am", asleep > t.folks.size / 2)
        val noon = town(12 * 60 + 30)
        assertTrue("most of town is up at lunch", noon.folks.count { !it.inside } > noon.folks.size * 2 / 3)
    }

    @Test
    fun shots() {
        val times = listOf("0700-morning" to 7 * 60 + 5, "1230-noon" to 12 * 60 + 30, "1800-dusk" to 18 * 60 + 25, "2130-night" to 21 * 60 + 30)
        val w = 1080; val h = 2340
        for ((name, mn) in times) {
            val t = town(mn)
            val painter = TownPainter(3f, null)
            val spots = listOf(Place.SQUARE, Place.COZY_STREET, Place.BUNA_HOUSE, Place.PITCH, Place.CASTLE, Place.POND, Place.ARCADE, Place.HOLLOW)
            for ((k, pl) in spots.withIndex()) {
                if (k >= 4 && name != "1230-noon" && name != "2130-night") continue
                val cam = (t.lotOf(pl).cx - w / 2f).coerceIn(0f, t.width - w)
                repeat(150) { t.step(1f / 30f, cam, cam + w) }
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                painter.draw(Canvas(bmp), t, cam, w.toFloat(), h.toFloat(), null, 1f / 30f)
                val small = Bitmap.createScaledBitmap(bmp, w / 2, h / 2, true)
                FileOutputStream(File(dir, "town-$name-${pl.name.lowercase()}.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }
}
