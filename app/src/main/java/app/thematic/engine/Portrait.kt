package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import app.thematic.character.Member
import app.thematic.character.Prop
import app.thematic.character.Spot

/**
 * Still pictures of a character: memory polaroids and the home-screen widget.
 * Runs a tiny private engine for a moment so a portrait shows exactly the pose,
 * props and little effects the character has on the phone.
 */
object Portrait {
    private val noApps = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = null
    }

    /**
     * [member] doing [act] in a [w]×[h] bitmap, feet a little above the bottom.
     * [fill] is how much of the height the body takes (0..1).
     */
    fun snap(
        member: Member, w: Int, h: Int,
        act: Act = Act.IDLE, prop: Prop = Prop.NONE,
        dirt: Float = 0f, chub: Float = 0f,
        fill: Float = 0.62f, at: Float = 0.4f,
        typeface: Typeface? = null,
    ): Bitmap {
        val e = Engine(World(), noApps)
        typeface?.let { e.setTypeface(it) }
        e.setSquad(listOf(member to Spot.ROAM))
        val density = h / 160f
        e.world.width = w.toFloat(); e.world.height = h.toFloat(); e.world.dp = density
        e.world.statusBarH = 0f; e.world.onHomeScreen = false
        e.pinSize = h * fill / 1.05f
        e.pins = listOf(w / 2f to h * 0.9f)
        e.config = Engine.Config(scale = 1f)
        e.world.version++
        val p = e.pets.first()
        p.hunger = 90f; p.joy = 85f; p.energy = 90f; p.think = 999f
        p.dirt = dirt; p.chub = chub
        // settle in, then strike the pose
        repeat(40) { e.step(1f / 30f) }
        p.facing = 1f
        if (act != Act.IDLE) p.setAct(act, 999f, prop)
        var t = 0f
        while (t < at) { e.step(1f / 30f); t += 1f / 30f }
        p.think = 999f
        p.pose.blink = 0f
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        e.draw(Canvas(b))
        return b
    }
}
