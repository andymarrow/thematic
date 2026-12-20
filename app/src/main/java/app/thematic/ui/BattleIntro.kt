package app.thematic.ui

import android.content.Context
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.thematic.battle.Battle
import app.thematic.character.Element
import app.thematic.character.Wilds
import app.thematic.net.Account
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * What a battle is, as a picture on a loop: yours and another face off, their bars fill, powers fly, the other one's
 * bar runs out and it naps, and yours hops and gets a box. Shown on the first visit to battles and again from the
 * "?" there. One button; nothing to read.
 */
object BattleIntro {
    private const val KEY = "battleIntroSeen"
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("thematic", Context.MODE_PRIVATE)
    fun seen(ctx: Context) = prefs(ctx).getBoolean(KEY, false)
    fun markSeen(ctx: Context) = prefs(ctx).edit().putBoolean(KEY, true).apply()

    /** One go round the loop, in seconds. */
    const val LOOP = 7f
}

@Composable
fun BattleIntroSheet(onOk: () -> Unit = { Sheets.close() }) {
    val mine by Account.creatures.collectAsState()
    val team = remember(mine) { Account.team() }
    // yours: the first of your three (an otter until there are three); theirs: a common one it beats
    val you = team.firstOrNull()?.let { Battle.Pick(it.kind, it.form, it.gold) } ?: Battle.Pick("wild.otis", 1, false)
    val foe = Battle.Pick(if (you.kind == "wild.toffee") "wild.smudge" else "wild.toffee", 1, false)
    val bench = team.mapNotNull { it.wild?.element }.takeIf { it.size == 3 }
        ?: listOf(Wilds.wild(you.kind)?.element ?: Element.SPLASH, Element.BLOOM, Element.ZAP)
    BottomPanel {
        // (as wide as on a phone, also on a computer's wide window)
        BattleLoop(you, foe, bench, Modifier.widthIn(max = 520.dp).fillMaxWidth().height(250.dp).clip(Shapes.card))
        SpacerH(16.dp)
        ToyButton("OK", Modifier.widthIn(max = 520.dp).fillMaxWidth(), color = Ink.strong, textColor = Ink.onStrong) { onOk() }
    }
}

/** The loop itself, drawn every frame from one clock (or, on a computer that draws slowly, its last moment only). */
@Composable
fun BattleLoop(you: Battle.Pick, foe: Battle.Pick, bench: List<Element>, modifier: Modifier, at: Float? = null) {
    val a = rememberWild(you.kind, you.form, you.gold, 104)
    val b = rememberWild(foe.kind, foe.form, foe.gold, 104)
    val ea = Color(Wilds.wild(you.kind)?.element?.color ?: Element.SPLASH.color)
    val eb = Color(Wilds.wild(foe.kind)?.element?.color ?: Element.EMBER.color)
    val t = at ?: if (PreviewClock.spare) 5.9f else rememberInfiniteTransition(label = "intro").animateFloat(
        0f, BattleIntro.LOOP, infiniteRepeatable(tween((BattleIntro.LOOP * 1000).toInt(), easing = LinearEasing)), label = "t",
    ).value
    val measure = rememberTextMeasurer()
    val zs = Type.h3.copy(color = Ink.soft)
    val vs = Type.h3.copy(color = Ink.faint)
    val card = Ink.card; val ink = Ink.ink
    val left = lerp(card, Ink.sky, 0.42f); val right = lerp(card, Ink.peach, 0.42f)
    val foeBench = listOf(Wilds.wild(foe.kind)?.element ?: Element.EMBER, Element.FROST, Element.STAR)
    Canvas(modifier.semantics { contentDescription = "How battles go" }) {
        val w = size.width; val h = size.height; val dp = density
        // two flat fields on a slant, a seam between them
        drawRect(card)
        drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * 0.55f - 4f * dp, 0f); lineTo(w * 0.45f - 4f * dp, h); lineTo(0f, h); close() }, left)
        drawPath(Path().apply { moveTo(w * 0.55f + 4f * dp, 0f); lineTo(w, 0f); lineTo(w, h); lineTo(w * 0.45f + 4f * dp, h); close() }, right)
        val vsText = measure.measure("vs", vs)
        drawText(vsText, topLeft = Offset(w / 2f - vsText.size.width / 2f, h * 0.16f))

        val fade = 1f - seg(t, BattleIntro.LOOP - 0.5f, BattleIntro.LOOP)
        val enter = easeOut(seg(t, 0f, 0.6f))
        val ground = h * 0.64f
        val s = min(h * 0.46f, w * 0.27f)
        val xa = w * 0.25f - (1f - enter) * w * 0.3f
        val xb = w * 0.75f + (1f - enter) * w * 0.3f

        // the three on each side, along the top, as in a real battle
        val nap = easeOut(seg(t, 4.5f, 4.9f))
        for (k in 0..2) {
            val r = (if (k == 0) 6f else 4.5f) * dp
            drawCircle(Color(bench[k].color), r, Offset(16f * dp + k * 16f * dp, 18f * dp), alpha = fade)
            val gone = k == 0 && nap > 0.5f
            val c = Offset(w - 16f * dp - k * 16f * dp, 18f * dp)
            if (gone) drawCircle(ink.copy(alpha = 0.3f * fade), r * 0.8f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2f * dp))
            else drawCircle(Color(foeBench[k].color), r, c, alpha = fade)
        }

        // what happens, in seconds: four powers sent, the last one puts theirs to sleep
        val shots = listOf(Shot(1.4f, 0), Shot(2.35f, 1), Shot(3.3f, 0), Shot(4.0f, 0))
        fun shake(side: Int): Float = shots.filter { it.from != side }.sumOf { sh ->
            val k = seg(t, sh.t0 + 0.45f, sh.t0 + 0.75f); (if (k in 0.001f..0.999f) sin(k * PI * 4) * (1f - k) * 6f * dp else 0.0)
        }.toFloat()
        fun lean(side: Int): Float = shots.filter { it.from == side }.maxOf { sh -> sin(seg(t, sh.t0 - 0.15f, sh.t0 + 0.12f) * PI).toFloat() }
        val fill = seg(t, 0.45f, 1.15f)
        val pepA = fill - 0.2f * easeOut(seg(t, 2.8f, 3.05f))
        val pepB = fill - 0.4f * easeOut(seg(t, 1.85f, 2.1f)) - 0.4f * easeOut(seg(t, 3.75f, 4.0f)) - 0.2f * easeOut(seg(t, 4.45f, 4.7f))

        // yours: leans in to send, and hops twice once it has won
        val hop = seg(t, 4.95f, 5.75f)
        val dyA = -abs(sin(hop * 2 * PI)).toFloat() * 22f * dp - lean(0) * 6f * dp
        a?.let { creature(it, xa + shake(0) + lean(0) * 6f * dp, ground + dyA, s, flip = false, alpha = enter * fade) }
        // theirs: facing yours; when its bar runs out it sinks back, goes pale and naps
        b?.let {
            val x = xb + shake(1) - lean(1) * 6f * dp
            rotate(nap * 14f, Offset(x, ground)) {
                scale(1f, 1f - 0.12f * nap, Offset(x, ground)) {
                    creature(it, x, ground - lean(1) * 6f * dp, s, flip = true, alpha = enter * fade * (1f - 0.55f * nap))
                }
            }
        }
        if (nap >= 1f) for (k in 0..1) {
            val z = seg(t, 4.9f + k * 0.6f, 6.1f + k * 0.6f)
            if (z > 0f && z < 1f) {
                val zt = measure.measure("z", if (k == 0) zs else zs.copy(fontSize = zs.fontSize * 0.75f))
                drawText(zt, topLeft = Offset(xb + s * 0.3f + z * 12f * dp, ground - s * 0.95f - z * 30f * dp), alpha = fade * (1f - z))
            }
        }
        // the powers, each a little ball of its colour arcing across
        for (sh in shots) {
            val u = seg(t, sh.t0, sh.t0 + 0.45f)
            if (u <= 0f || u >= 1f) continue
            val (from, to) = if (sh.from == 0) xa to xb else xb to xa
            val x = from + (to - from) * u
            val y = ground - s * 0.45f - sin(u * PI).toFloat() * s * 0.4f
            drawCircle(if (sh.from == 0) ea else eb, 7f * dp, Offset(x, y))
        }
        // bars under each: five pieces, as in a real battle
        bar(xa, ground + 16f * dp, s * 1.05f, pepA, ink, fade)
        bar(xb, ground + 16f * dp, s * 1.05f, pepB, ink, fade)
        // and the prize: a box drops in front of the winner
        val drop = seg(t, 5.05f, 5.45f)
        if (drop > 0f) {
            val bs = s * 0.5f
            val land = ground - bs * 0.92f
            val y = -bs + (land + bs) * drop * drop
            val squash = if (drop >= 1f) 1f - 0.12f * sin(seg(t, 5.45f, 5.75f) * PI).toFloat() else 1f
            val bx = xa + s * 0.72f
            scale(1f / squash, squash, Offset(bx, ground)) {
                giftBox(Offset(bx - bs / 2f, y), bs, bs, Ink.accent)
            }
        }
        if (fade < 1f) drawRect(card.copy(alpha = 1f - fade))
    }
}

private class Shot(val t0: Float, val from: Int)

private fun seg(t: Float, a: Float, b: Float) = ((t - a) / (b - a)).coerceIn(0f, 1f)
private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x)

/** A creature's picture standing on [ground] at [x], [s] tall, facing right (or left). */
private fun DrawScope.creature(img: ImageBitmap, x: Float, ground: Float, s: Float, flip: Boolean, alpha: Float) {
    val size = s * 1.25f
    val top = ground - size * 0.9f
    scale(if (flip) -1f else 1f, 1f, Offset(x, ground)) {
        drawImage(
            img, IntOffset.Zero, IntSize(img.width, img.height),
            IntOffset((x - size / 2f).roundToInt(), top.roundToInt()), IntSize(size.roundToInt(), size.roundToInt()),
            alpha = alpha.coerceIn(0f, 1f),
        )
    }
}

/** Five pieces with gaps, filled to [pep] (0..1); the last bit left goes warm. */
private fun DrawScope.bar(x: Float, top: Float, bw: Float, pep: Float, ink: Color, alpha: Float) {
    val dp = density
    val bh = 9f * dp; val gap = 3f * dp
    val seg = (bw - gap * 4) / 5f
    val frac = pep.coerceIn(0f, 1f)
    for (k in 0 until 5) {
        val l = x - bw / 2 + k * (seg + gap)
        drawRoundRect(ink.copy(alpha = 0.1f * alpha), Offset(l, top), Size(seg, bh), CornerRadius(bh / 2))
        val f = ((frac - k / 5f) * 5f).coerceIn(0f, 1f)
        if (f > 0f) drawRoundRect(
            (if (frac < 0.3f) Color(0xFFE0785A) else ink).copy(alpha = alpha), Offset(l, top), Size(seg * f, bh), CornerRadius(bh / 2),
        )
    }
}
