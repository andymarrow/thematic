package app.thematic

import android.graphics.Bitmap
import android.graphics.RectF
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Perch
import app.thematic.engine.World
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Battery, Wi-Fi and signal sit about 16dp apart; a character is about 40dp wide. Three of them
 * hanging off that corner must hang side by side, not in a heap on top of each other.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class StatusBarRoomTest {
    private val dp = 2.75f

    private fun world(): World = World().apply {
        width = 1080f; height = 2400f; this.dp = this@StatusBarRoomTest.dp; statusBarH = 96f; navBarH = 60f
        statusAnchors = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(60f, 28f, 172f, 74f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(820f, 34f, 862f, 68f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(872f, 34f, 914f, 68f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(936f, 34f, 1018f, 68f)),
        )
        onHomeScreen = true
    }

    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    @Test
    fun hangersHangSideBySide() {
        for (scale in listOf(1f, 1.4f)) {
            val e = Engine(world(), noIcons)
            e.config = Engine.Config(scale = scale)
            e.spontaneousMeets = false
            val m = Packs.byId("midnight")!!.members
            e.setSquad(listOf(m[0] to Spot.BATTERY, m[1] to Spot.BATTERY, m[2] to Spot.SIGNAL))
            repeat(60 * 10) { e.step(1f / 60f) }
            val hs = e.pets.filter { it.mode == Mode.PERCH && it.stance == Perch.HANG }.sortedBy { it.x }
            assertTrue("all three hang (scale $scale): ${e.pets.map { "${it.member.name}/${it.mode}/${it.stance}" }}", hs.size == 3)
            if (scale == 1f) save(e)
            // visualBounds is a generous circle (r * 1.75 + 6dp) around the body: get the body back from it
            val r = hs.map { p -> RectF().also { e.visualBounds(p, it) }.let { b -> (b.width() / 2f - 6f * dp) / 1.75f } }
            for (i in 1 until hs.size) {
                val gap = hs[i].x - hs[i - 1].x
                val need = (r[i - 1] + r[i]) * 0.85f
                println("ROOM scale=$scale ${hs[i - 1].member.name}|${hs[i].member.name} ${(gap / dp).toInt()}dp apart, bodies ${(r[i - 1] * 2 / dp).toInt()}+${(r[i] * 2 / dp).toInt()}dp wide")
                assertTrue("${hs[i - 1].member.name} and ${hs[i].member.name} hang side by side, not on top of each other (scale $scale)", gap >= need)
            }
            // the one on the battery still holds the battery
            val bat = e.world.statusAnchors.first { it.kind == AnchorKind.BATTERY }.rect
            assertTrue("someone still holds the battery", hs.any { abs(it.x - bat.centerX()) < bat.width() })
        }
    }

    private fun save(e: Engine) {
        val w = e.world
        val bmp = Bitmap.createBitmap(w.width.toInt(), 420, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        c.drawColor(0xFF3A4670.toInt())
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        p.color = 0xFFEDE6F7.toInt()
        for (a in w.statusAnchors) c.drawRoundRect(a.rect, 8f, 8f, p)
        e.draw(c)
        val crop = Bitmap.createBitmap(bmp, 540, 0, 540, 420)
        val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
        FileOutputStream(File(dir, "statusbar-room.png")).use { crop.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
