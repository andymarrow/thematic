package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import app.thematic.character.Packs
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine
import app.thematic.engine.InApps
import app.thematic.engine.PhoneEvent
import app.thematic.engine.World
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class EngineSceneTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }

    private fun world(home: Boolean): World = World().apply {
        width = 1080f; height = 2400f; dp = 2.75f; statusBarH = 110f; navBarH = 60f
        cutout = RectF(505f, 30f, 575f, 100f)
        statusAnchors = listOf(
            Anchor("clock", AnchorKind.CLOCK, RectF(70f, 35f, 190f, 90f)),
            Anchor("notifs", AnchorKind.NOTIFS, RectF(205f, 40f, 300f, 88f)),
            Anchor("wifi", AnchorKind.WIFI, RectF(820f, 42f, 870f, 88f)),
            Anchor("signal", AnchorKind.SIGNAL, RectF(880f, 42f, 925f, 88f)),
            Anchor("battery", AnchorKind.BATTERY, RectF(940f, 45f, 1010f, 85f)),
        )
        val pk = listOf("com.instagram.android", "com.facebook.katana", "com.anthropic.claude", "com.google.android.gm",
            "com.whatsapp", "com.spotify.music", "com.google.android.youtube", "com.zhiliaoapp.musically")
        appIcons = pk.mapIndexed { i, p ->
            val col = i % 4; val row = i / 4
            val x = 95f + col * 250f; val y = 1500f + row * 300f
            Anchor("app:$p", AnchorKind.APP_ICON, RectF(x, y, x + 150f, y + 150f), p, p.substringAfterLast('.'))
        }
        onHomeScreen = home
    }

    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    private fun phone(c: Canvas, w: World) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, w.height, 0xFFB8C6FF.toInt(), 0xFFFFD6E8.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.width, w.height, p)
        p.shader = null
        p.color = 0xFF1B1B2F.toInt(); p.textSize = 44f
        c.drawText("9:41", 75f, 80f, p)
        c.drawCircle(530f + 10f, 65f, 32f, p)
        for (a in w.statusAnchors) {
            if (a.kind == AnchorKind.CLOCK) continue
            p.color = 0xFF1B1B2F.toInt()
            if (a.kind == AnchorKind.NOTIFS) { for (i in 0..2) c.drawCircle(a.rect.left + 15f + i * 32f, a.rect.centerY(), 11f, p); continue }
            c.drawRoundRect(a.rect, 8f, 8f, p)
        }
        if (w.onHomeScreen) for (a in w.appIcons) {
            p.color = listOf(0xFFE1306C, 0xFF1877F2, 0xFFD97757, 0xFFEA4335, 0xFF25D366, 0xFF1DB954, 0xFFFF0033, 0xFF111111)[w.appIcons.indexOf(a)].toInt()
            c.drawRoundRect(a.rect, 40f, 40f, p)
        } else {
            p.color = 0xFFFFFFFF.toInt(); c.drawRect(0f, w.statusBarH, w.width, w.height, p)
            p.color = 0xFFEDEDED.toInt()
            for (i in 0..5) c.drawRoundRect(RectF(40f, 200f + i * 330f, 1040f, 480f + i * 330f), 30f, 30f, p)
        }
    }

    private fun shot(name: String, e: Engine) {
        val w = e.world
        val bmp = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        phone(c, w)
        e.draw(c)
        val small = Bitmap.createScaledBitmap(bmp, 540, 1200, true)
        FileOutputStream(File(dir, "scene-$name.png")).use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // also a crop of the status bar at full res
        val top = Bitmap.createBitmap(bmp, 0, 0, 1080, 420)
        FileOutputStream(File(dir, "scene-$name-top.png")).use { top.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun scenes() {
        val w = world(home = true)
        val e = Engine(w, noIcons)
        val pack = Packs.byId("midnight")!!
        e.setSquad(pack.members.map { it to it.spot } + Packs.byId("dino")!!.members.last().let { listOf(it to it.spot) })
        repeat(150) { e.step(1f / 60f) }
        shot("home", e)
        e.onEvent(PhoneEvent.PowerConnected)
        e.onEvent(PhoneEvent.Notification("com.whatsapp", "WhatsApp", AppCategory.MESSAGING))
        repeat(40) { e.step(1f / 60f) }
        shot("events", e)
        e.onEvent(PhoneEvent.Shake)
        repeat(30) { e.step(1f / 60f) }
        shot("shake", e)
        repeat(400) { e.step(1f / 60f) }
        shot("after", e)
        // inside an app, with each "When you open an app" choice
        w.knowsForeground = true
        w.onHomeScreen = false; w.version++
        e.onEvent(PhoneEvent.AppOpened("com.anthropic.claude", "Claude", AppCategory.AI))
        repeat(120) { e.step(1f / 60f) }
        shot("inapp-hide", e)
        e.config = e.config.copy(inApps = InApps.STATUS_BAR); w.version++
        repeat(120) { e.step(1f / 60f) }
        shot("inapp-statusbar", e)
        e.config = e.config.copy(inApps = InApps.FOLLOW); w.version++
        repeat(120) { e.step(1f / 60f) }
        shot("inapp", e)
        e.onEvent(PhoneEvent.Battery(12, false))
        e.setGravity(0.5f, 0.86f)
        repeat(80) { e.step(1f / 60f) }
        shot("lowbatt", e)
        // back home, then the phone is held on its side: the icon-sitter slips off once and waits, upset
        w.onHomeScreen = true; w.version++
        e.setGravity(0f, 1f); repeat(240) { e.step(1f / 60f) }
        repeat(200) { e.setGravity(0.93f, 0.36f); e.step(1f / 60f) }
        shot("tilted", e)
    }
}
