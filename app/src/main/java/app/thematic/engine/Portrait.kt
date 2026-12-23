package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.character.Member
import app.thematic.character.Personality
import app.thematic.character.Prop
import app.thematic.character.Spot

/** One still pose: what they're doing, what they hold, how far in, and anything set beside them. */
data class Still(val act: Act, val prop: Prop = Prop.NONE, val at: Float = 0.4f, val beside: Together? = null)

/** A trait, shown on the character's own face. */
fun Personality.still(): Still = when (this) {
    Personality.PLAYFUL -> Still(Act.GIGGLE, at = 0.05f)
    Personality.SLEEPY -> Still(Act.YAWN)
    Personality.CURIOUS -> Still(Act.THINK, Prop.MAGNIFIER)
    Personality.SHY -> Still(Act.PEEK, at = 0.6f)
    Personality.ENERGETIC -> Still(Act.CELEBRATE, at = 0.17f)
    Personality.GRUMPY -> Still(Act.SULK)
    Personality.SWEET -> Still(Act.LOVE)
}

/** A favourite thing to do with friends, done by the character. */
fun Together.still(): Still = when (this) {
    Together.FOOTBALL -> Still(Act.KICK, at = 0.3f, beside = Together.FOOTBALL)
    Together.COOK -> Still(Act.STIR, at = 0.5f, beside = Together.COOK)
    Together.HUG -> Still(Act.HUG, Prop.HEART)
    Together.SCUFFLE -> Still(Act.WORKOUT, at = 0.15f)
    Together.TAG -> Still(Act.CHASE)
    Together.DANCE -> Still(Act.DANCE, Prop.MUSIC, at = 0.12f)
    Together.HIGHFIVE -> Still(Act.HIGHFIVE)
    Together.NAP -> Still(Act.SLEEP, at = 1f)
    Together.CHAT -> Still(Act.CHAT, at = 0.3f, beside = Together.CHAT)
    Together.COFFEE -> Still(Act.SIP, Prop.COFFEE, at = 1.5f)
}

/**
 * Still pictures of a character: memory polaroids and the home-screen widget.
 * Runs a tiny private engine for a moment so a portrait shows exactly the pose,
 * props and little effects the character has on the phone.
 */
object Portrait {
    private val things = TogetherPainter()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    /** A little speech bubble with three dots, tail pointing down-left at the speaker. */
    private fun bubble(c: Canvas, x: Float, y: Float, w: Float) {
        val h = w * 0.62f
        val r = RectF(x - w / 2f, y - h / 2f, x + w / 2f, y + h / 2f)
        val tail = Path().apply { moveTo(x - w * 0.22f, r.bottom - 1f); lineTo(x - w * 0.42f, r.bottom + h * 0.42f); lineTo(x - w * 0.02f, r.bottom - 1f); close() }
        paint.style = Paint.Style.FILL; paint.color = 0xFFFFFFFF.toInt()
        c.drawRoundRect(r, h / 2f, h / 2f, paint); c.drawPath(tail, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = w * 0.06f; paint.color = 0xFF3A2A33.toInt(); paint.strokeJoin = Paint.Join.ROUND
        c.drawRoundRect(r, h / 2f, h / 2f, paint)
        paint.style = Paint.Style.FILL
        // cover the outline where the tail joins
        paint.color = 0xFFFFFFFF.toInt(); c.drawRect(x - w * 0.2f, r.bottom - w * 0.05f, x - w * 0.04f, r.bottom + w * 0.03f, paint)
        paint.style = Paint.Style.STROKE; paint.color = 0xFF3A2A33.toInt()
        c.drawLine(x - w * 0.22f, r.bottom, x - w * 0.42f, r.bottom + h * 0.42f, paint)
        c.drawLine(x - w * 0.42f, r.bottom + h * 0.42f, x - w * 0.04f, r.bottom, paint)
        paint.style = Paint.Style.FILL
        for (i in -1..1) c.drawCircle(x + i * w * 0.22f, y, w * 0.065f, paint)
    }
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
        beside: Together? = null,
        dressed: Boolean = true,
        /** 0..1: talking out loud, the mouth that open. */
        talk: Float = 0f,
    ): Bitmap = synchronized(this) {
        // one at a time: pictures are drawn on background threads, and the pens below are shared
        val e = Engine(World(), noApps)
        e.dressUp = dressed
        typeface?.let { e.setTypeface(it) }
        e.setSquad(listOf(member to Spot.ROAM))
        val density = h / 160f
        e.world.width = w.toFloat(); e.world.height = h.toFloat(); e.world.dp = density
        e.world.statusBarH = 0f; e.world.onHomeScreen = false
        e.pinSize = h * fill / 1.05f
        // with something beside them, they step left to make room
        val cx = if (beside == null) w / 2f else w * 0.38f
        val floor = h * 0.9f
        e.pins = listOf(cx to floor)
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
        if (talk > 0f) { p.talk = talk; e.step(1f / 30f) }
        p.pose.blink = 0f
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        e.draw(c)
        val s = h * fill
        when (beside) {
            Together.FOOTBALL -> things.ball(c, cx + s * 0.62f, floor - s * 0.17f, s * 0.17f, 0.4f, floor)
            Together.COOK -> things.pot(c, cx + s * 0.62f, floor, s * 0.95f, 0.6f, spoon = true, soup = 0xFFF0A040.toInt())
            Together.CHAT -> bubble(c, cx + s * 0.62f, floor - s * 0.98f, s * 0.5f)
            else -> {}
        }
        b
    }
}
