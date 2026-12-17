package app.thematic.desktop

import android.graphics.RectF
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Surface
import kotlin.math.ceil

/**
 * Windows' taskbar is solid (a Mac's Dock is see-through): a floof sitting a few points too low reads as sinking into
 * it, a few too high as floating. How far a drawing reaches below the feet differs by art style, animal and size (a
 * sticker's white border, a line-art outline, a pixel floof's flat feet), so each floof is measured once, sitting as it
 * sits: drawn off screen, its lowest solid pixel found. On the taskbar it's then drawn so that pixel meets the edge.
 * The shift fades out over the first few points a floof rises, so hops and landings stay smooth.
 */
object DeskFeet {
    private val drops = HashMap<String, Float>()
    private val now = HashMap<String, Float>()
    private val at = HashMap<String, Double>()
    private var measuring = false

    /** How far down to draw [p] (pixels; negative is up). */
    fun shift(engine: Engine, p: Pet): Float {
        if (measuring) return 0f
        val w = engine.world
        if (!w.trayBelow || p.mode == Mode.HIDDEN || p.mode == Mode.DRAG) return 0f
        val dp = w.dp
        // feet on the taskbar's floor line (2 above its edge), or just above it on the way up or down
        val above = w.floorY() - p.y
        if (above < -3f * dp || above > 8f * dp) return 0f
        val fade = 1f - above.coerceAtLeast(0f) / (8f * dp)
        val target = (2f * dp - drop(engine, p)) * fade
        // sitting down or getting up changes how far the drawing reaches: eased over a few frames, never a pop
        // (a step of the easing per step of the floofs' clock: drawing the same moment twice draws it the same)
        val id = "${System.identityHashCode(engine)}|${p.id}"
        val was = now[id]
        if (was != null && at[id] == engine.clock) return was
        val v = if (was == null || kotlin.math.abs(target - was) < 0.2f * dp) target else was + (target - was) * 0.3f
        if (now.size > 200) { now.clear(); at.clear() }
        now[id] = v; at[id] = engine.clock
        return v
    }

    private fun drop(engine: Engine, p: Pet): Float {
        val key = "${p.id}|${p.stance}|${p.mode == Mode.WALK}|${(p.size / 3f).toInt()}"
        drops[key]?.let { return it }
        // measured only when settled (sitting or strolling, fully there, nothing special going on): landing,
        // arriving or mid-trick, a drawing reaches lower than it does sitting. Until then, the style's usual reach.
        val settled = (p.mode == Mode.PERCH || p.mode == Mode.WALK) && p.vis >= 0.99f && p.act == app.thematic.engine.Act.IDLE &&
            p.getUp <= 0f && p.balloon <= 0.01f
        if (!settled) return usual(p)
        if (drops.size > 400) drops.clear()
        val d = measure(engine, p)
        drops[key] = d
        return d
    }

    /** How far a style usually draws below the feet, as a share of the floof's size (measured on the squads). */
    private fun usual(p: Pet): Float = p.size * when (p.member.look.style) {
        app.thematic.character.ArtStyle.STICKER -> 0.07f
        app.thematic.character.ArtStyle.LINE, app.thematic.character.ArtStyle.SOFT -> 0.025f
        else -> 0f
    }

    /** Draws [p] where it is, alone, and finds how far below its feet its lowest solid pixel is. */
    private fun measure(engine: Engine, p: Pet): Float {
        measuring = true
        try {
            val r = RectF()
            engine.visualBounds(p, r)
            val top = r.top
            val bottom = maxOf(r.bottom, p.y + p.size * 0.4f)
            val w = ceil(r.width()).toInt() + 4
            val h = ceil(bottom - top).toInt() + 4
            if (w <= 4 || h <= 4 || w > 4000 || h > 4000) return 0f
            val s = Surface.makeRasterN32Premul(w, h)
            s.canvas.translate(-r.left + 2f, -top + 2f)
            engine.drawPet(android.graphics.Canvas(s.canvas, w, h), p)
            val bmp = Bitmap().also { it.allocN32Pixels(w, h); s.readPixels(it, 0, 0) }
            val px = bmp.readPixels() ?: return 0f
            s.close(); bmp.close()
            for (y in h - 1 downTo 0) {
                var solid = false
                for (x in 0 until w) if (px[(y * w + x) * 4 + 3].toInt() and 0xFF > 160) { solid = true; break }
                if (solid) return ((y + top - 2f) - p.y).coerceIn(0f, p.size * 0.2f)
            }
            return 0f
        } catch (e: Throwable) {
            return 0f
        } finally {
            measuring = false
        }
    }
}
