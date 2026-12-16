package app.thematic.desktop

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.World
import app.thematic.mall.Catalog
import app.thematic.mall.Choreo
import app.thematic.mall.Shelf
import app.thematic.mall.Steps
import app.thematic.mall.doMove
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every Mall move, done by a round floof and a real animal, caught a little way in (build/screens/mall-moves.png):
 * to look at, and to check each one starts and plays out without getting stuck.
 */
class MallMovesTest {
    private val noApps = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    @Test
    fun everyMoveOnTwoKindsOfFloof() {
        val round = Packs.member("midnight.mochi")!!
        val animal = Packs.allMembers.first { it.look.breed != null }
        val moves = Catalog.moves
        val cellW = 150; val cellH = 170
        val cols = 12
        val rows = (moves.size + cols - 1) / cols
        val s = Surface.makeRasterN32Premul(cellW * 2 * cols, cellH * rows)
        s.canvas.clear(0xFFF6F3EE.toInt())
        val c = Canvas(s.canvas, s.width, s.height)
        val label = Paint().apply { color = 0xFF2B2235.toInt(); textSize = 13f; isAntiAlias = true; typeface = Fonts.fredoka }
        var stuck = 0
        moves.forEachIndexed { i, m ->
            val e = Engine(World(), noApps)
            e.setTypeface(Fonts.fredoka)
            e.choreo = Choreo(e)::pose
            e.setSquad(listOf(round to Spot.ROAM, animal to Spot.ROAM))
            val w = cellW * 2; val h = cellH
            e.world.width = w.toFloat(); e.world.height = h.toFloat(); e.world.dp = h / 170f
            e.world.statusBarH = 0f; e.world.onHomeScreen = false
            e.pinSize = h * 0.42f
            e.pins = listOf(w * 0.27f to h * 0.82f, w * 0.73f to h * 0.82f)
            e.config = Engine.Config(scale = 1f)
            e.world.version++
            repeat(40) { e.step(1f / 30f) }
            for (p in e.pets) { p.hunger = 90f; p.joy = 85f; p.energy = 90f; p.think = 999f; p.facing = 1f }
            val started = e.pets.map { e.doMove(it, m) }
            // a little way in: a third of a dance, the middle of a trick
            val at = when (val st = m.steps) { is Steps.Trick -> 1.2f; is Steps.Dance -> st.dur * 0.3f; is Steps.Does -> 0.6f }
            var t = 0f
            while (t < at) { e.step(1f / 30f); t += 1f / 30f }
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            e.draw(Canvas(b))
            val x = (i % cols) * w; val y = (i / cols) * h
            c.drawBitmap(b, x.toFloat(), y.toFloat(), null)
            c.drawText(m.name + if (m.shelf == Shelf.RARE) " (rare)" else "", x + 8f, y + 16f, label)
            // it plays out and they're back to themselves afterwards
            repeat((Choreo.durationOf(m) * 30 + 120).toInt()) { e.step(1f / 30f) }
            if (started.any { it } && e.pets.any { it.act == Act.MOVE || it.act == Act.GIFT }) stuck++
        }
        File("build/screens").mkdirs()
        File("build/screens/mall-moves.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
        assertTrue(stuck == 0, "$stuck moves never finished")
    }
}
