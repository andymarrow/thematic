package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import app.thematic.character.Hat
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.Engine
import app.thematic.engine.Pet
import app.thematic.engine.PhoneEvent
import app.thematic.engine.Together
import app.thematic.engine.World
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.random.Random

/**
 * Close-ups for the "meet Mochi" reel, drawn by the real engine on a cream stage (no phone, big and sharp):
 *  battery/  Mochi swings from a big battery like it's a tree; at fifteen percent she panics.
 *  hug/      her big sister Sesame comes over and hugs her calm.
 *  family/   all four Midnight Mews on little cushions, waving hi (the end card).
 * They wear the same Christmas antlers as on the maker's phone. 1080x1920, 30 fps, in shots.dir/film-mochi/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MochiFilm {
    private val root = File(System.getProperty("shots.dir") ?: "build/shots", "film-mochi").also { it.deleteRecursively(); it.mkdirs() }
    private val set = PhoneSet()
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val INK = 0xFF2B2235.toInt()
    private val grain: Bitmap by lazy {
        val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val r = Random(7)
        val px = IntArray(1080 * 1920) {
            val v = (r.nextFloat() - 0.5f) * 7f
            val c = { base: Int -> (base + v).toInt().coerceIn(0, 255) }
            (0xFF shl 24) or (c(246) shl 16) or (c(238) shl 8) or c(226)
        }
        b.setPixels(px, 0, 1080, 0, 0, 1080, 1920); b
    }

    private fun mew(id: String): Member = Packs.member(id)!!.let { it.copy(look = it.look.copy(hat = Hat.ANTLERS, hatColor = 0xFF8A5A3B.toInt())) }

    private fun engine(w: World, squad: List<Pair<Member, Spot>>, scale: Float = 1f) = Engine(w, object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }).apply {
        setTypeface(set.body); config = Engine.Config(scale = scale); spontaneousMeets = false
        setSquad(squad)
    }

    private fun stage(): World = World().apply {
        width = 1080f; height = 2400f; dp = 2.75f; statusBarH = 110f; navBarH = 60f
        onHomeScreen = true
    }

    /** Film [secs] with a fixed camera: world point (fx, fy) at frame (470, cy), zoom z. */
    private fun film(name: String, e: Engine, secs: Float, fx: Float, fy: Float, z: Float, cy: Float = 960f,
                     scenery: (Canvas) -> Unit = {}, each: (Float) -> Unit = {}) {
        val dir = File(root, name).also { it.mkdirs() }
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val n = (secs * 30).toInt()
        for (f in 0 until n) {
            each(f / 30f)
            c.drawBitmap(grain, 0f, 0f, null)
            c.save(); c.translate(470f, cy); c.scale(z, z); c.translate(-fx, -fy)
            scenery(c); e.draw(c)
            c.restore()
            FileOutputStream(File(dir, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            e.step(1f / 60f); e.step(1f / 60f)
        }
    }

    private fun battery(c: Canvas, r: RectF, level: Int, charging: Boolean) {
        line.color = INK; line.strokeWidth = 5f
        fill.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(r, 9f, 9f, fill)
        c.drawRoundRect(r, 9f, 9f, line)
        fill.color = INK; c.drawRoundRect(RectF(r.right + 2f, r.centerY() - 7f, r.right + 9f, r.centerY() + 7f), 3f, 3f, fill)
        val inner = RectF(r.left + 6f, r.top + 6f, r.left + 6f + (r.width() - 12f) * (level / 100f).coerceIn(0.08f, 1f), r.bottom - 6f)
        fill.color = when { charging -> 0xFF7EDC8A.toInt(); level <= 20 -> 0xFFFF5A6E.toInt(); else -> 0xFF8FD694.toInt() }
        c.drawRoundRect(inner, 5f, 5f, fill)
    }

    private fun floor(c: Canvas, w: World) {
        fill.color = 0xFFEADBC6.toInt()
        c.drawRect(-2000f, w.floorY() + 2f, 3000f, w.floorY() + 400f, fill)
        line.color = INK; line.strokeWidth = 3f
        c.drawLine(-2000f, w.floorY() + 2f, 3000f, w.floorY() + 2f, line)
    }

    @Test
    fun film() {
        // ---------------------------------------------------------------- battery: the tree, then the panic
        run {
            val w = stage()
            val br = RectF(500f, 46f, 580f, 86f)
            w.statusAnchors = listOf(Anchor("battery", AnchorKind.BATTERY, br))
            val e = engine(w, listOf(mew("midnight.mochi") to Spot.BATTERY))
            var level = 80
            e.onEvent(PhoneEvent.Battery(level, false))
            repeat(60 * 3) { e.step(1f / 60f) }
            val cues = StringBuilder()
            film("battery", e, 9.0f, 540f, 170f, 4.2f, 900f, { battery(it, br, level, false) }) { t ->
                if (level == 80 && t >= 5.0f) { level = 15; e.onEvent(PhoneEvent.Battery(15, false)); cues.append("panic %.2f\n".format(t)) }
            }
            File(root, "battery/cues.txt").writeText(cues.toString())
        }
        // ---------------------------------------------------------------- hug: Sesame comes to calm her down
        run {
            val w = stage()
            val e = engine(w, listOf(mew("midnight.mochi") to Spot.ROAM, mew("midnight.sesame") to Spot.ROAM))
            repeat(60 * 2) { e.step(1f / 60f) }
            val start = Engine::class.java.getDeclaredMethod("startMeet", Pet::class.java, Pet::class.java, Together::class.java, Boolean::class.javaPrimitiveType).apply { isAccessible = true }
            check(start.invoke(e, e.pets[0], e.pets[1], Together.HUG, true) as Boolean)
            val m = e.meet!!
            var t = 0f
            while (m.phase == 0 && t < 60f) { e.step(1f / 60f); t += 1f / 60f }
            film("hug", e, 5.4f, m.cx, w.floorY() - 70f, 4.0f, 1040f, { floor(it, w) })
        }
        // ---------------------------------------------------------------- family: the four Midnight Mews say hi
        run {
            val w = stage()
            val y = 1500f
            w.appIcons = (0 until 4).map { i ->
                val x = 300f + i * 112f
                Anchor("app:$i", AnchorKind.APP_ICON, RectF(x, y, x + 100f, y + 100f), "app.c$i", "c$i")
            }
            val ids = listOf("midnight.sesame", "midnight.mochi", "midnight.tofu", "midnight.ginger")
            val e = engine(w, ids.map { mew(it) to Spot.APPS },)
            e.config = e.config.copy(homeApps = ids.mapIndexed { i, id -> id to "app.c$i" }.toMap())
            e.setSquad(ids.map { mew(it) to Spot.APPS })
            repeat(60 * 4) { e.step(1f / 60f) }
            val cushions = listOf(0xFFF7C6D0, 0xFFC9E4F5, 0xFFF9E1A8, 0xFFCDEBC6).map { it.toInt() }
            film("family", e, 6.0f, 518f, 1470f, 2.3f, 1250f, { c ->
                for ((i, a) in w.appIcons.withIndex()) {
                    fill.color = cushions[i]
                    val r = RectF(a.rect.left - 6f, a.rect.top - 2f, a.rect.right + 6f, a.rect.top + 46f)
                    c.drawRoundRect(r, 22f, 22f, fill)
                    line.color = INK; line.strokeWidth = 3f; c.drawRoundRect(r, 22f, 22f, line)
                }
            }) { t -> if (t in 0.7f..0.74f) e.onEvent(PhoneEvent.Unlocked) }
        }
    }
}
