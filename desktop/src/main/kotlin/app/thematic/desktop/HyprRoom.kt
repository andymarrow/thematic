package app.thematic.desktop

import android.graphics.RectF
import app.thematic.engine.Act
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/**
 * Hyprland: how tall the floofs' own room must be ([WlStage.askRoom]), so the windows tiled beside it never meet an
 * ear, an antler or a hat. Measured from the floofs themselves: each one standing or sitting on the floor is drawn on
 * the side and its height found. Decided once, as soon as every floof out has been measured (a few seconds), and then
 * kept: the windows move once, not whenever a floof stretches or holds up a sign. Measured anew only when the squad or
 * a size in the app changes (the room is in points, so the screen's scale doesn't change it).
 */
internal class HyprRoom {
    /** For each floof: how tall its drawing is standing (feet to the tip of its ears or hat), in its size's units. */
    private val reach = HashMap<String, Float>()
    private var squad = ""
    private var looks = 0
    private var decided = -1
    private val box = RectF()
    private var bmp: Bitmap? = null
    private var surf: Surface? = null
    private var sw = 0
    private var sh = 0

    /**
     * The room wanted now, in points (0: none; nobody out, or all tucked away; -1: not measured yet, ask nothing).
     * [k]: the screen's pixels per point. Called about once a second.
     */
    fun want(life: Life, k: Float): Int {
        val engine = life.engine
        val pets = engine.pets
        if (!life.live || life.hidden || pets.isEmpty()) return 0
        val sig = "${life.size}|" + pets.joinToString(",") { "${it.id}:${it.grow}" }
        if (sig != squad) { squad = sig; reach.clear(); looks = 0; decided = -1 }
        if (decided >= 0) return decided
        looks++
        for (p in pets) {
            if (p.id in reach || !standing(p)) continue
            val tall = runCatching { measure(life, p) }.getOrNull() ?: continue
            reach[p.id] = tall / p.size
        }
        // every floof out measured, or ten looks gone by (one off on a window, falling: its body and three quarters
        // more, for ears and hats)
        if (pets.any { it.id !in reach } && looks < 10) return -1
        val px = pets.maxOf { p ->
            (reach[p.id] ?: (engine.heightOf(p) / p.giftScale.coerceAtLeast(0.2f) / p.size.coerceAtLeast(1f) * 1.75f)) * p.targetSize
        }
        // (a little clear of the windows' edge, past the gap Hyprland leaves anyway; in whole steps of 4 points)
        decided = (ceil((px / k + 2f) / 4f).toInt() * 4).coerceIn(24, 200)
        return decided
    }

    /** Standing or sitting on the floor as usual (or on the clock or the battery there): no stretch, sign, balloon or growing gift, its size settled. */
    private fun standing(p: Pet): Boolean =
        p.vis >= 0.95f && (p.surface == Surf.FLOOR || p.surface == Surf.ICON) && (p.mode == Mode.WALK || p.mode == Mode.PERCH && p.act in CALM) &&
            p.balloon <= 0f && abs(p.giftScale - 1f) < 0.02f && p.targetSize > 0f && abs(p.size - p.targetSize) <= p.targetSize * 0.02f

    /**
     * How tall [p]'s drawing is right now, in the screen's pixels (null: nothing drawn). Its lowest edge stands on the
     * floor (see [DeskFeet]), so this is the room it takes. (Its soft shadow on the floor is too faint to count.)
     */
    private fun measure(life: Life, p: Pet): Float? {
        life.engine.visualBounds(p, box)
        val w = ceil(box.width()).toInt() + 4; val h = ceil(box.height()).toInt() + 4
        if (w <= 4 || h <= 4 || w > 2000 || h > 2000) return null
        if (w > sw || h > sh || surf == null) {
            surf?.close(); bmp?.close()
            sw = max(w, sw); sh = max(h, sh)
            surf = Surface.makeRasterN32Premul(sw, sh)
            bmp = Bitmap().also { it.allocPixels(ImageInfo.makeN32Premul(sw, sh)) }
        }
        val s = surf!!; val c = s.canvas
        c.clear(0)
        c.save()
        c.translate(-box.left + 2f, -box.top + 2f)
        life.engine.drawPet(android.graphics.Canvas(c, sw, sh), p)
        c.restore()
        val b = bmp!!
        if (!s.readPixels(b, 0, 0)) return null
        val px = b.readPixels() ?: return null
        val row = sw * 4
        // the first and the last rows with something to see in them (alpha is byte 3 of each pixel)
        fun seen(y: Int): Boolean {
            var i = y * row + 3; val end = y * row + w * 4
            while (i < end) { if ((px[i].toInt() and 0xff) > 40) return true; i += 4 }
            return false
        }
        val rows = minOf(h, sh)
        val top = (0 until rows).firstOrNull(::seen) ?: return null
        val bottom = (rows - 1 downTo top).first(::seen)
        return (bottom - top + 1).toFloat()
    }

    private companion object {
        val CALM = setOf(Act.IDLE, Act.SLEEP, Act.BORED, Act.THINK, Act.READ, Act.SIP, Act.TYPE, Act.CHAT)
    }
}
