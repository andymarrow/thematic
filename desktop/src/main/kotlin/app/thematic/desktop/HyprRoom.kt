package app.thematic.desktop

import android.graphics.RectF
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Surface
import kotlin.math.ceil
import kotlin.math.max

/**
 * Hyprland: how tall the floofs' own room along the bottom of the screen must be ([WlStage.askRoom]), so the windows
 * tiled above it never meet an ear, an antler or a hat. Measured from the floofs themselves: now and then each one
 * standing on the floor is drawn on the side and its height found. The room only grows while the squad stays the
 * same (a floof stretching or dancing counts); it is measured anew when the squad or a size changes.
 */
internal class HyprRoom {
    /** For each floof: the tallest its drawing has been standing (feet to the tip of its ears or hat), in its size's units. */
    private val reach = HashMap<String, Float>()
    private var squad = ""
    private val box = RectF()
    private var bmp: Bitmap? = null
    private var surf: Surface? = null
    private var sw = 0
    private var sh = 0
    private var looks = 0

    /**
     * The room wanted now, in points (0: none; nobody out, or all tucked away; -1: not measured yet, ask nothing).
     * [k]: the screen's pixels per point.
     */
    fun want(life: Life, k: Float): Int {
        val engine = life.engine
        val pets = engine.pets
        if (!life.live || life.hidden || pets.isEmpty()) return 0
        val sig = "${life.size}|" + pets.joinToString(",") { "${it.id}:${it.grow}" }
        if (sig != squad) { squad = sig; reach.clear(); looks = 0 }
        looks++
        for (p in pets) {
            if (p.vis < 0.95f || p.surface != Surf.FLOOR || (p.mode != Mode.WALK && p.mode != Mode.PERCH)) continue
            if (p.targetSize <= 0f || kotlin.math.abs(p.size - p.targetSize) > p.targetSize * 0.02f) continue
            val tall = runCatching { measure(life, p) }.getOrNull() ?: continue
            reach[p.id] = max(reach[p.id] ?: 0f, tall / p.size)
        }
        // (the first few seconds out, while they come in: measured first, so the windows move once)
        if (reach.isEmpty() && looks < 5) return -1
        // not measured yet (off on a window, falling): the body's height and three quarters more, for ears and hats
        val px = pets.maxOf { p ->
            val s = max(p.targetSize, p.size)
            (reach[p.id] ?: (engine.heightOf(p) / p.giftScale.coerceAtLeast(0.2f) / p.size.coerceAtLeast(1f) * 1.75f)) * s
        }
        // (a little clear of the windows' edge, past the gap Hyprland leaves anyway; in steps of 4, so a small change doesn't move every window)
        return (ceil((px / k + 2f) / 4f).toInt() * 4).coerceIn(24, 200)
    }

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
}
