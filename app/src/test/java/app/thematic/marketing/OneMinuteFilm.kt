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
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

/**
 * Marketing film "I put my phone down for one minute": five little friends (Rex the dino, Lily the frog,
 * Bamboo the panda, Peachy the axolotl, Momo the bunny) come down from their spots and play on the home
 * screen: football, a dance-off, a hug. Then you're back, and everyone waves "hi!" as if nothing happened.
 *
 * Everything on screen is the real engine. A director follows the action with a smooth camera and
 * speeds up the walking between scenes (2x), the way an editor would. Frames go to
 * shots.dir/film-oneminute/ (1080x1920, 30 fps) with cues.txt (scene times, kicks, goals) for the sound.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OneMinuteFilm {
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "film-oneminute").also { it.deleteRecursively(); it.mkdirs() }

    private class Cam(var fx: Float, var fy: Float, var z: Float)

    @Test
    fun film() {
        val set = PhoneSet()
        val w = set.world()
        val e = Engine(w, object : Engine.AppInfoSource {
            override fun icon(pkg: String): Bitmap? = null
            override fun label(pkg: String): String? = pkg
        })
        e.setTypeface(set.body)
        e.config = Engine.Config(scale = 1.5f)
        e.spontaneousMeets = false
        fun m(id: String) = Packs.member(id)!!
        val rex = m("dino.rex"); val momo = m("bakery.momo"); val lily = m("pond.lily"); val bamboo = m("bears.bamboo"); val peachy = m("pond.peachy")
        e.setSquad(listOf(rex to Spot.BATTERY, momo to Spot.CLOCK, lily to Spot.NOTIFICATIONS, bamboo to Spot.APPS, peachy to Spot.APPS))
        repeat(60 * 4) { e.step(1f / 60f) }   // settled on their spots before we roll
        fun pet(name: String): Pet = e.pets.first { it.member.name == name }

        val start = Engine::class.java.getDeclaredMethod("startMeet", Pet::class.java, Pet::class.java, Together::class.java, Boolean::class.javaPrimitiveType)
        start.isAccessible = true
        val plan = listOf(Triple(Together.FOOTBALL, "Rex", "Lily"), Triple(Together.DANCE, "Bamboo", "Peachy"))
        // the editor's cut: each scene plays its best bit, then wraps up with its own happy ending
        val wrap = Engine::class.java.getDeclaredMethod("after", Meet::class.java, Float::class.javaPrimitiveType, String::class.java)
        wrap.isAccessible = true
        var activeSince = -1f
        var firstGoal = -1f
        var next = 0
        var nextAt = 1.0f
        var lastMeet: Meet? = null
        var lastPhase = -1
        var kicks = 0; var goals = 0
        var finaleAt = -1f
        val cues = StringBuilder()

        val fps = 30
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val wide = Cam(540f, 1200f, 0.72f)
        val cam = Cam(540f, 420f, 1.45f)
        var speed = 1f
        var t = 0f
        var f = 0
        val floor = w.floorY()
        while (f < 30 * 40) {
            // ---------------------------------------------------------------- direct
            val mt = e.meet
            if (mt == null && lastMeet != null) { cues.append("end %.2f %s\n".format(t, lastMeet.kind)); lastMeet = null; nextAt = t + 0.4f }
            if (mt == null && next < plan.size && t >= nextAt) {
                val (kind, a, b) = plan[next]
                if (start.invoke(e, pet(a), pet(b), kind, true) as Boolean) { cues.append("start %.2f %s\n".format(t, kind)); next++ }
                else nextAt = t + 0.2f
            }
            if (mt != null) {
                if (mt !== lastMeet) { lastMeet = mt; lastPhase = -1; kicks = 0; goals = 0; activeSince = -1f; firstGoal = -1f }
                if (mt.phase != lastPhase) { cues.append("phase %.2f %s %d\n".format(t, mt.kind, mt.phase)); lastPhase = mt.phase; if (mt.phase == 1) activeSince = t }
                if (mt.phase == 1 && activeSince >= 0) {
                    val cut = when (mt.kind) { Together.FOOTBALL -> firstGoal >= 0 && t > firstGoal + 0.5f || t > activeSince + 7f; else -> t > activeSince + 4.2f }
                    if (cut) { wrap.invoke(e, mt, 2.2f, "played together"); cues.append("wrap %.2f\n".format(t)) }
                }
                if (mt.kicks != kicks) { cues.append("kick %.2f %.0f\n".format(t, mt.bx)); kicks = mt.kicks }
                if (mt.scoreA + mt.scoreB != goals) { cues.append("goal %.2f\n".format(t)); goals = mt.scoreA + mt.scoreB; if (firstGoal < 0) firstGoal = t }
            }
            if (finaleAt < 0 && next >= plan.size && e.meet == null && lastMeet == null && t >= nextAt) {
                finaleAt = t + 0.3f
            }
            if (finaleAt > 0 && t >= finaleAt && !cues.contains("hi ")) {
                e.onEvent(PhoneEvent.Unlocked); cues.append("hi %.2f\n".format(t))
            }
            if (finaleAt > 0 && t > finaleAt + 5.0f) break

            // ---------------------------------------------------------------- camera
            val target = when {
                t < 1.0f -> Cam(540f, 420f, 1.45f + 0.08f * t)
                mt != null && mt.phase >= 1 -> { val z = if (mt.kind == Together.FOOTBALL) 1.85f else 2.5f; Cam(mt.cx, floor - 290f / z, z) }
                mt != null -> {
                    val xs = listOf(mt.a.x, mt.b.x, mt.cx); val ys = listOf(mt.a.y, mt.b.y, floor)
                    val bw = xs.max() - xs.min() + 500f; val bh = ys.max() - ys.min() + 700f
                    Cam((xs.max() + xs.min()) / 2, (ys.max() + ys.min()) / 2, min(1.4f, max(0.72f, min(1080f / bw, 1500f / bh))))
                }
                finaleAt > 0 && t >= finaleAt - 0.3f -> Cam(540f, 1380f, 0.92f)
                else -> wide
            }
            val k = 1f - exp(-(1f / fps) * 2.6f)
            cam.fx += (target.fx - cam.fx) * k; cam.fy += (target.fy - cam.fy) * k
            cam.z = exp(ln(cam.z) + (ln(target.z) - ln(cam.z)) * k)

            // ---------------------------------------------------------------- shoot
            c.drawColor(0xFFF6EEE2.toInt())
            c.save()
            c.translate(470f, 960f)
            c.scale(cam.z, cam.z)
            // keep the phone's edge in frame when zoomed (never show past the screen sides)
            val half = 540f / cam.z
            val fx = if (cam.z > 1.0f) cam.fx.coerceIn(half - 40f, w.width - half + 40f) else cam.fx
            c.translate(-fx, -cam.fy)
            set.draw(c, e)
            c.restore()
            FileOutputStream(File(out, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

            // ---------------------------------------------------------------- time (2x while they walk over)
            val walking = (mt != null && mt.phase == 0) || (mt == null && next < plan.size && t > 1.0f)
            val want = if (walking) 2f else 1f
            speed += (want - speed) * (1f - exp(-(1f / fps) * 6f))
            val steps = speed * 2f
            var s = steps
            while (s > 0.01f) { val d = min(1f, s); e.step(d / 60f); s -= d }
            t += 1f / fps; f++
            if (f % 30 == 0) println("FILM t=%.1f speed=%.2f meet=%s ".format(t, speed, mt?.let { "${it.kind}/${it.phase}" }) + e.pets.joinToString { "${it.member.name}:${it.mode}/${it.act}" })
        }
        // cues are in film time; the speed ramp is baked into the frames
        File(out, "cues.txt").writeText(cues.toString())
        println("FILM frames=$f\n$cues")
    }
}
