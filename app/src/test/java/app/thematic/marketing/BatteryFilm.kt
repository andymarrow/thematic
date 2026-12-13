package app.thematic.marketing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.character.Hat
import app.thematic.character.Packs
import app.thematic.character.Wear
import app.thematic.character.Worn
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.PhoneEvent
import app.thematic.engine.World
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Marketing film "8% battery": the Cat Café cats living on an Android home screen, driven by the real
 * engine. Battery at 8% (Biscuit hangs on by one paw), plug in (power party), a message arrives
 * (Patches carries it), the phone is shaken (everyone falls), they walk home.
 *
 * A virtual camera moves over the phone, so close-ups stay sharp (everything is drawn, nothing scaled up).
 * Frames: shots.dir/film-battery/f0000.png.. at 1080x1920, 30 fps. Cue times go to cues.txt for the edit.
 * marketing/battery.py adds captions, voice, music and sound.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class BatteryFilm {
    private val out = File(System.getProperty("shots.dir") ?: "build/shots", "film-battery").also { it.deleteRecursively(); it.mkdirs() }
    private val fonts = File(System.getProperty("user.dir"), "src/main/res/font")
    private val head = Typeface.createFromFile(File(fonts, "fredoka_semibold.ttf"))
    private val body = Typeface.createFromFile(File(fonts, "nunito_extrabold.ttf"))

    // ------------------------------------------------------------------ the phone
    private val W = 1080f; private val H = 2400f
    private val wallpaper = 0xFF2E2742.toInt()
    private val icons = listOf(
        "Messages" to 0xFF7BC4A4, "Camera" to 0xFF6F7FD8, "Music" to 0xFFEF7A8D, "Photos" to 0xFFF4C150,
        "Clock" to 0xFF5DB7C4, "Maps" to 0xFF8FC46A, "Calendar" to 0xFFE8836B, "Notes" to 0xFFB79CE0,
    )
    private val dock = listOf("Phone" to 0xFF7BC4A4, "Chat" to 0xFF6FA8DC, "Browser" to 0xFFF2A65A, "Settings" to 0xFF9AA0B5)

    private fun iconRect(i: Int): RectF {
        val col = i % 4; val row = i / 4
        val x = 92f + col * 250f; val y = 1330f + row * 300f
        return RectF(x, y, x + 150f, y + 150f)
    }
    private fun dockRect(i: Int): RectF { val x = 92f + i * 250f; val y = 1990f; return RectF(x, y, x + 150f, y + 150f) }

    private fun world() = World().apply {
        width = W; height = H; dp = 2.75f; statusBarH = 110f; navBarH = 60f
        cutout = RectF(505f, 30f, 575f, 100f)
        statusAnchors = listOf(
            Anchor("clock", AnchorKind.CLOCK, RectF(60f, 38f, 190f, 88f)),
            Anchor("notifs", AnchorKind.NOTIFS, RectF(210f, 44f, 300f, 84f)),
            Anchor("wifi", AnchorKind.WIFI, RectF(770f, 44f, 812f, 86f)),
            Anchor("signal", AnchorKind.SIGNAL, RectF(822f, 44f, 862f, 86f)),
            Anchor("battery", AnchorKind.BATTERY, RectF(950f, 47f, 1012f, 83f)),
        )
        appIcons = icons.indices.map { i -> Anchor("app:$i", AnchorKind.APP_ICON, iconRect(i), "app.${icons[i].first.lowercase()}", icons[i].first) } +
            dock.indices.map { i -> Anchor("dock:$i", AnchorKind.APP_ICON, dockRect(i), "app.${dock[i].first.lowercase()}", dock[i].first) }
        onHomeScreen = true
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }

    private fun glyph(c: Canvas, name: String, r: RectF) {
        val cx = r.centerX(); val cy = r.centerY(); val u = r.width() / 150f
        p.color = 0xFFFFFFFF.toInt(); s.color = 0xFFFFFFFF.toInt(); s.strokeWidth = 11f * u
        when (name) {
            "Messages", "Chat" -> {
                c.drawRoundRect(RectF(cx - 42 * u, cy - 34 * u, cx + 42 * u, cy + 26 * u), 22 * u, 22 * u, p)
                val t = Path().apply { moveTo(cx - 24 * u, cy + 18 * u); lineTo(cx - 34 * u, cy + 44 * u); lineTo(cx - 4 * u, cy + 22 * u); close() }
                c.drawPath(t, p)
            }
            "Camera" -> {
                c.drawRoundRect(RectF(cx - 46 * u, cy - 28 * u, cx + 46 * u, cy + 36 * u), 16 * u, 16 * u, p)
                c.drawRoundRect(RectF(cx - 20 * u, cy - 40 * u, cx + 20 * u, cy - 20 * u), 6 * u, 6 * u, p)
                p.color = icons[1].second.toInt(); c.drawCircle(cx, cy + 4 * u, 20 * u, p)
                p.color = 0xFFFFFFFF.toInt(); c.drawCircle(cx, cy + 4 * u, 10 * u, p)
            }
            "Music" -> {
                c.drawCircle(cx - 14 * u, cy + 26 * u, 17 * u, p)
                c.drawRect(cx - 1 * u, cy - 40 * u, cx + 3 * u + 7 * u, cy + 26 * u, p)
                c.drawPath(Path().apply { moveTo(cx + 2 * u, cy - 40 * u); lineTo(cx + 36 * u, cy - 26 * u); lineTo(cx + 36 * u, cy - 10 * u); lineTo(cx + 2 * u, cy - 22 * u); close() }, p)
            }
            "Photos" -> for (k in 0 until 4) {
                val a = Math.toRadians(45.0 + k * 90.0)
                c.drawCircle(cx + cos(a).toFloat() * 20 * u, cy + sin(a).toFloat() * 20 * u, 19 * u, p)
            }
            "Clock" -> {
                c.drawCircle(cx, cy, 40 * u, s)
                c.drawLine(cx, cy, cx, cy - 26 * u, s); c.drawLine(cx, cy, cx + 18 * u, cy + 8 * u, s)
            }
            "Maps" -> {
                c.drawCircle(cx, cy - 12 * u, 30 * u, p)
                c.drawPath(Path().apply { moveTo(cx - 26 * u, cy + 2 * u); lineTo(cx, cy + 44 * u); lineTo(cx + 26 * u, cy + 2 * u); close() }, p)
                p.color = icons[5].second.toInt(); c.drawCircle(cx, cy - 12 * u, 12 * u, p)
            }
            "Calendar" -> {
                c.drawRoundRect(RectF(cx - 40 * u, cy - 36 * u, cx + 40 * u, cy + 40 * u), 12 * u, 12 * u, p)
                p.color = icons[6].second.toInt(); p.typeface = head; p.textSize = 46 * u; p.textAlign = Paint.Align.CENTER
                c.drawText("13", cx, cy + 28 * u, p); p.textAlign = Paint.Align.LEFT
                c.drawRect(cx - 40 * u, cy - 22 * u, cx + 40 * u, cy - 16 * u, p)
            }
            "Notes" -> {
                c.drawRoundRect(RectF(cx - 34 * u, cy - 42 * u, cx + 34 * u, cy + 42 * u), 10 * u, 10 * u, p)
                s.color = icons[7].second.toInt(); s.strokeWidth = 7 * u
                for (k in 0 until 3) c.drawLine(cx - 20 * u, cy - 18 * u + k * 18 * u, cx + 20 * u, cy - 18 * u + k * 18 * u, s)
            }
            "Phone" -> {
                s.strokeWidth = 22 * u
                c.drawArc(RectF(cx - 36 * u, cy - 36 * u, cx + 36 * u, cy + 36 * u), 100f, 160f, false, s)
                c.drawCircle(cx - 4 * u, cy + 38 * u, 14 * u, p); c.drawCircle(cx - 4 * u, cy - 38 * u, 14 * u, p)
            }
            "Browser" -> {
                c.drawCircle(cx, cy, 40 * u, s)
                s.strokeWidth = 7 * u
                c.drawOval(RectF(cx - 16 * u, cy - 40 * u, cx + 16 * u, cy + 40 * u), s)
                c.drawLine(cx - 40 * u, cy, cx + 40 * u, cy, s)
            }
            "Settings" -> {
                for (k in 0 until 8) {
                    c.save(); c.rotate(k * 45f, cx, cy); c.drawRoundRect(RectF(cx - 9 * u, cy - 44 * u, cx + 9 * u, cy - 24 * u), 4 * u, 4 * u, p); c.restore()
                }
                c.drawCircle(cx, cy, 30 * u, p)
                p.color = dock[3].second.toInt(); c.drawCircle(cx, cy, 13 * u, p)
            }
        }
        p.color = 0xFFFFFFFF.toInt()
    }

    private fun screen(c: Canvas, e: Engine, battery: Int, charging: Boolean, letter: Boolean) {
        p.color = wallpaper; c.drawRect(0f, 0f, W, H, p)
        // a few soft dots on the wallpaper, flat
        p.color = 0xFF3A3253.toInt()
        for ((x, y, r) in listOf(Triple(140f, 820f, 70f), Triple(930f, 1100f, 110f), Triple(780f, 640f, 40f), Triple(260f, 1180f, 34f))) c.drawCircle(x, y, r, p)
        // status bar
        p.color = 0xFFFFFFFF.toInt(); p.typeface = body; p.textSize = 44f
        c.drawText("11:47", 64f, 80f, p)
        if (letter) { p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF(214f, 50f, 250f, 78f), 6f, 6f, p) }
        p.color = 0xFFFFFFFF.toInt(); c.drawCircle(276f, 64f, 7f, p)
        p.color = 0xFF000000.toInt(); c.drawCircle(540f, 65f, 33f, p)
        // wifi
        s.color = 0xFFFFFFFF.toInt(); s.strokeWidth = 6f
        for (k in 0 until 3) c.drawArc(RectF(791f - 12f - k * 11f, 74f - 12f - k * 11f, 791f + 12f + k * 11f, 74f + 12f + k * 11f), 225f, 90f, false, s)
        c.drawCircle(791f, 76f, 5f, p.apply { color = 0xFFFFFFFF.toInt() })
        // signal bars
        for (k in 0 until 4) c.drawRoundRect(RectF(826f + k * 10f, 80f - (k + 1) * 8f, 832f + k * 10f, 82f), 2f, 2f, p)
        // battery: % then the pill
        p.textSize = 40f; p.textAlign = Paint.Align.RIGHT
        c.drawText("$battery%", 938f, 79f, p); p.textAlign = Paint.Align.LEFT
        val b = RectF(950f, 49f, 1004f, 81f)
        s.strokeWidth = 4f; c.drawRoundRect(b, 8f, 8f, s)
        c.drawRoundRect(RectF(1006f, 58f, 1012f, 72f), 2f, 2f, p)
        val lvl = (battery / 100f).coerceIn(0.06f, 1f)
        p.color = when { charging -> 0xFF7EDC8A.toInt(); battery <= 15 -> 0xFFFF5A6E.toInt(); else -> 0xFFFFFFFF.toInt() }
        c.drawRoundRect(RectF(b.left + 5f, b.top + 5f, b.left + 5f + (b.width() - 10f) * lvl, b.bottom - 5f), 4f, 4f, p)
        if (charging) {
            p.color = 0xFFFFFFFF.toInt()
            c.drawPath(Path().apply { moveTo(981f, 52f); lineTo(968f, 68f); lineTo(978f, 68f); lineTo(973f, 79f); lineTo(988f, 62f); lineTo(978f, 62f); close() }, p)
        }
        // clock widget
        p.color = 0xFFFFFFFF.toInt(); p.typeface = head; p.textSize = 230f; p.textAlign = Paint.Align.CENTER
        c.drawText("11:47", W / 2, 640f, p)
        p.typeface = body; p.textSize = 48f; p.color = 0xFFE9E3F5.toInt()
        c.drawText("Sunday, December 13", W / 2, 730f, p)
        // apps
        p.textSize = 36f
        for ((i, ic) in icons.withIndex()) {
            val r = iconRect(i); p.color = ic.second.toInt(); c.drawRoundRect(r, 46f, 46f, p); glyph(c, ic.first, r)
            p.color = 0xFFFFFFFF.toInt(); p.typeface = body; p.textSize = 36f; p.textAlign = Paint.Align.CENTER
            c.drawText(ic.first, r.centerX(), r.bottom + 52f, p)
        }
        for ((i, ic) in dock.withIndex()) { val r = dockRect(i); p.color = ic.second.toInt(); c.drawRoundRect(r, 46f, 46f, p); glyph(c, ic.first, r) }
        // search pill and gesture bar
        p.color = 0xFF453C5E.toInt(); c.drawRoundRect(RectF(80f, 2190f, 1000f, 2300f), 55f, 55f, p)
        p.color = 0xFFB9B0CF.toInt(); p.textSize = 40f; p.textAlign = Paint.Align.LEFT; c.drawText("Search", 150f, 2259f, p)
        s.color = 0xFFB9B0CF.toInt(); s.strokeWidth = 7f; c.drawCircle(920f, 2245f, 20f, s)
        p.color = 0xFFFFFFFF.toInt(); c.drawRoundRect(RectF(430f, 2362f, 650f, 2372f), 5f, 5f, p)
        p.textAlign = Paint.Align.LEFT
        e.draw(c)
    }

    // ------------------------------------------------------------------ the camera
    /** focus point on the phone screen, zoom, and where that point lands in the 1080x1920 frame. */
    private data class Cam(val fx: Float, val fy: Float, val z: Float, val ox: Float, val oy: Float)
    private fun ease(x: Float) = (x * x * (3 - 2 * x)).coerceIn(0f, 1f)
    private fun mix(a: Cam, b: Cam, k: Float) = Cam(a.fx + (b.fx - a.fx) * k, a.fy + (b.fy - a.fy) * k, a.z * Math.pow((b.z / a.z).toDouble(), k.toDouble()).toFloat(), a.ox + (b.ox - a.ox) * k, a.oy + (b.oy - a.oy) * k)

    private val close = Cam(925f, 230f, 4.0f, 470f, 860f)
    private val mid = Cam(410f, 300f, 1.6f, 470f, 820f)
    private val full = Cam(540f, 1200f, 0.72f, 470f, 1030f)
    private val low = Cam(540f, 1900f, 1.0f, 470f, 1000f)
    private val end = Cam(540f, 1200f, 0.62f, 470f, 1150f)
    // (time, camera): held between keys, eased moves between them
    private val keys = listOf(0f to close, 2.9f to close.copy(z = 4.3f), 4.4f to close.copy(z = 4.6f), 5.4f to mid,
        7.9f to mid.copy(z = 1.7f), 8.8f to full, 10.6f to full, 11.6f to low, 13.9f to low.copy(fy = 1850f), 15.0f to end, 99f to end)

    private fun cam(t: Float): Cam {
        for (i in 0 until keys.size - 1) {
            val (t0, a) = keys[i]; val (t1, b) = keys[i + 1]
            if (t < t1) return mix(a, b, ease((t - t0) / (t1 - t0)))
        }
        return keys.last().second
    }

    private fun phoneBody(c: Canvas) {
        p.color = 0xFF17131F.toInt(); c.drawRoundRect(RectF(-34f, -34f, W + 34f, H + 34f), 150f, 150f, p)
        // side buttons
        c.drawRoundRect(RectF(W + 26f, 520f, W + 44f, 700f), 8f, 8f, p)
        c.drawRoundRect(RectF(W + 26f, 780f, W + 44f, 900f), 8f, 8f, p)
    }

    @Test
    fun film() {
        val fps = 30
        val secs = 18f
        val w = world()
        val e = Engine(w, object : Engine.AppInfoSource {
            override fun icon(pkg: String): Bitmap? = null
            override fun label(pkg: String): String? = pkg
        })
        e.setTypeface(body)
        e.config = Engine.Config(scale = 1.7f)
        fun dressed(id: String, hat: Hat, color: Int, wear: List<Worn> = emptyList()) = Packs.member(id)!!.let { m ->
            m.copy(look = m.look.copy(hat = hat, hatColor = color, wear = wear))
        }
        val red = 0xFFD8443C.toInt()
        val squad = listOf(
            dressed("catcafe.biscuit", Hat.SANTA, red),
            dressed("catcafe.socks", Hat.ANTLERS, 0xFF8A5A3B.toInt(), listOf(Worn(Wear.BELL, red))),
            dressed("catcafe.patches", Hat.NONE, red, listOf(Worn(Wear.SCARF, 0xFF3F8F5A.toInt(), 0xFFE9E2D0.toInt()))),
            dressed("catcafe.pepper", Hat.EARMUFFS, red),
        )
        e.setSquad(squad.map { it to it.spot })
        var battery = 9
        var charging = false
        e.onEvent(PhoneEvent.Battery(battery, false))
        repeat(60 * 3) { e.step(1f / 60f) }
        battery = 8; e.onEvent(PhoneEvent.Battery(8, false))
        repeat(60 * 3) { e.step(1f / 60f) }

        val cues = StringBuilder()
        var letter = false
        val events = listOf(
            3.0f to { charging = true; e.onEvent(PhoneEvent.PowerConnected); e.onEvent(PhoneEvent.Battery(battery, true)); cues.append("plug 3.0\n") },
            5.9f to { letter = true; e.onEvent(PhoneEvent.Notification("app.messages", "Messages", AppCategory.MESSAGING)); cues.append("message 5.9\n") },
            9.2f to { e.onEvent(PhoneEvent.Shake); cues.append("shake 9.2\n") },
        )
        val fired = BooleanArray(events.size)
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val n = (secs * fps).toInt()
        var homeAt = -1f
        val lastY = HashMap<String, Float>(); val lastDy = HashMap<String, Float>(); val lastMode = HashMap<String, Mode>()
        for (f in 0 until n) {
            val t = f / fps.toFloat()
            for ((i, ev) in events.withIndex()) if (!fired[i] && t >= ev.first) { ev.second(); fired[i] = true }
            if (charging && f % 45 == 0 && battery < 12) battery++
            // shake: the phone itself jolts for 0.8 s
            val sk = if (t in 8.9f..9.7f) (1f - (t - 8.9f) / 0.8f) else 0f
            c.drawColor(0xFFF6EEE2.toInt())
            val k = cam(t)
            c.save()
            c.translate(k.ox + sin(t * 61f) * 26f * sk, k.oy + cos(t * 47f) * 18f * sk)
            c.rotate(sin(t * 38f) * 5f * sk)
            c.scale(k.z, k.z)
            c.translate(-k.fx, -k.fy)
            phoneBody(c)
            c.save(); c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, W, H), 120f, 120f, Path.Direction.CW) })
            screen(c, e, battery, charging, letter)
            c.restore()
            c.restore()
            FileOutputStream(File(out, "f%04d.png".format(f))).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            e.step(1f / 60f); e.step(1f / 60f)
            // sound cues: a bounce is a fall that turns upward; a landing is a fall that ends
            for (q in e.pets) {
                val id = q.member.name
                val dy = q.y - (lastY[id] ?: q.y)
                val was = lastMode[id]
                if (q.mode == Mode.FALL && (lastDy[id] ?: 0f) > 2f && dy < -2f) cues.append("bounce %.2f %s %.0f\n".format(t, id, q.x))
                if (was == Mode.FALL && q.mode != Mode.FALL) cues.append("land %.2f %s %.0f\n".format(t, id, q.x))
                if (was != Mode.CLIMB && q.mode == Mode.CLIMB) cues.append("climb %.2f %s\n".format(t, id))
                lastY[id] = q.y; lastDy[id] = dy; lastMode[id] = q.mode
            }
            if (t > 9.5f && homeAt < 0 && e.pets.all { it.mode == Mode.PERCH && !it.travel && hypot(it.x - it.homeX, it.y - it.homeY) < 12f * w.dp }) {
                homeAt = t; cues.append("home %.2f\n".format(t))
            }
            if (f % 15 == 0) println("FILM t=%.1f ".format(t) + e.pets.joinToString { "${it.member.name}:${it.mode}/${it.act}" })
        }
        File(out, "cues.txt").writeText(cues.toString())
        println("FILM cues:\n$cues")
    }
}
