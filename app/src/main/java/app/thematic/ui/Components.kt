package app.thematic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.engine.Engine
import kotlin.math.hypot

/** Press-to-squish: everything tappable in the app feels like a soft toy. */
fun Modifier.squishy(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.then(
    Modifier.composedSquishy(enabled, onClick),
)

private fun Modifier.composedSquishy(enabled: Boolean, onClick: () -> Unit): Modifier =
    composed {
        val src = remember { MutableInteractionSource() }
        val pressed by src.collectIsPressedAsState()
        val s by animateFloatAsState(if (pressed) 0.93f else 1f, spring(dampingRatio = 0.42f, stiffness = 520f), label = "squish")
        val haptic = LocalHapticFeedback.current
        this
            .graphicsLayer { scaleX = s; scaleY = s }
            .clickable(interactionSource = src, indication = null, enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    }

/** Chunky "toy" button with a solid drop edge that squishes down on press. */
@Composable
fun ToyButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ink.berry,
    textColor: Color = Color.White,
    height: Dp = 58.dp,
    leading: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val drop by animateFloatAsState(if (pressed) 1f else 5f, spring(dampingRatio = 0.5f, stiffness = 700f), label = "drop")
    val haptic = LocalHapticFeedback.current
    val base = if (enabled) color else Ink.faint
    val edge = lerp(base, Color.Black, 0.22f)
    Box(
        modifier
            .height(height + 5.dp)
            .clickable(src, null, enabled = enabled) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
    ) {
        Box(
            Modifier.matchParentSize().padding(top = 5.dp).clip(RoundedCornerShape(height / 2)).background(edge),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .offset(y = (5f - drop).dp)
                .clip(RoundedCornerShape(height / 2))
                .background(base),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { Text(leading, style = Type.button); Spacer(Modifier.width(8.dp)) }
                Text(text, style = Type.button, color = textColor)
            }
        }
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color = Ink.ink, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = Type.tiny, color = fg)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Ink.ink, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val bg by androidx.compose.animation.animateColorAsState(if (selected) color else Ink.card, label = "chipbg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) Color.White else Ink.ink, label = "chipfg")
    Box(
        modifier
            .squishy(onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.5.dp, if (selected) color else Ink.line, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(text, style = Type.small, color = fg) }
}

/** A springy on/off switch shaped like a pill with a face. */
@Composable
fun Toggle(on: Boolean, color: Color = Ink.mint, onChange: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "tog")
    Box(
        Modifier
            .size(52.dp, 32.dp)
            .clip(RoundedCornerShape(50))
            .background(lerp(Ink.line, color, x))
            .clickable { onChange(!on) }
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .offset(x = (20 * x).dp)
                .size(24.dp)
                .scale(1f + 0.08f * kotlin.math.sin(x * Math.PI.toFloat()))
                .clip(CircleShape)
                .background(Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (on) "ᵔᴥᵔ" else "-_-", style = TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(7f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Ink.ink, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, sub: String? = null) {
    androidx.compose.foundation.layout.Column(modifier) {
        Text(text, style = Type.h2, color = Ink.ink)
        if (sub != null) Text(sub, style = Type.small, color = Ink.soft)
    }
}

/**
 * Runs an [Engine] at the display's frame rate and draws it. Characters can be
 * tapped, double-tapped, picked up and flung, exactly like on the real phone.
 */
@Composable
fun EngineView(
    engine: Engine,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    running: Boolean = true,
    onSize: (IntSize) -> Unit = {},
    background: DrawScope.() -> Unit = {},
    foreground: DrawScope.() -> Unit = {},
) {
    val ctx = LocalContext.current
    val tick = remember { mutableLongStateOf(0L) }
    LaunchedEffect(engine) {
        engine.setTypeface(ResourcesCompat.getFont(ctx, R.font.fredoka_semibold))
    }
    LaunchedEffect(engine, running) {
        if (!running) return@LaunchedEffect
        var last = 0L
        while (true) {
            withFrameNanos { n ->
                val dt = if (last == 0L) 1f / 60f else ((n - last) / 1e9f)
                last = n
                engine.step(dt)
                tick.longValue = n
            }
        }
    }
    val haptic = LocalHapticFeedback.current
    var m = modifier.onSizeChanged(onSize)
    if (interactive) m = m.pointerInput(engine) {
        var lastTap = 0L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val pet = engine.petAt(down.position.x, down.position.y) ?: return@awaitEachGesture
            down.consume()
            val vt = VelocityTracker()
            vt.addPosition(down.uptimeMillis, down.position)
            var dragging = false
            val start = down.position
            while (true) {
                val ev = awaitPointerEvent()
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                vt.addPosition(ch.uptimeMillis, ch.position)
                if (!ch.pressed) break
                val d = hypot(ch.position.x - start.x, ch.position.y - start.y)
                if (!dragging && d > viewConfiguration.touchSlop) {
                    dragging = true
                    engine.pickUp(pet, ch.position.x, ch.position.y)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                }
                if (dragging) engine.dragTo(pet, ch.position.x, ch.position.y)
                ch.consume()
            }
            if (dragging) {
                val v = vt.calculateVelocity()
                engine.release(pet, v.x, v.y)
            } else {
                val now = System.currentTimeMillis()
                if (now - lastTap < 320) { engine.doubleTap(pet); lastTap = 0L } else { engine.tap(pet); lastTap = now }
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }
    Canvas(m) {
        @Suppress("UNUSED_VARIABLE") val t = tick.longValue // redraw every frame
        background()
        drawIntoCanvas { engine.draw(it.nativeCanvas) }
        foreground()
    }
}

/** One-shot confetti burst drawn in Compose (used by "Wear this pack"). */
@Composable
fun ConfettiBurst(key: Any?, modifier: Modifier = Modifier) {
    val prog = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        prog.snapTo(0f)
        prog.animateTo(1f, androidx.compose.animation.core.tween(1600, easing = androidx.compose.animation.core.LinearEasing))
    }
    val pieces = remember {
        List(70) {
            val a = (Math.random() * Math.PI * 2).toFloat()
            val sp = 0.35f + Math.random().toFloat() * 0.75f
            floatArrayOf(kotlin.math.cos(a) * sp, kotlin.math.sin(a) * sp - 0.55f, (Math.random() * 360).toFloat(), (Math.random() * 5).toFloat())
        }
    }
    val colors = listOf(Ink.berry, Ink.sun, Ink.mint, Ink.sky, Ink.lilac, Ink.peach)
    Canvas(modifier) {
        val p = prog.value
        if (p >= 1f) return@Canvas
        val c = Offset(size.width / 2f, size.height * 0.55f)
        val r = size.minDimension * 0.9f
        pieces.forEachIndexed { i, f ->
            val x = c.x + f[0] * r * p
            val y = c.y + (f[1] * p + 1.1f * p * p) * r
            val col = colors[i % colors.size].copy(alpha = (1f - p * p).coerceIn(0f, 1f))
            val rot = f[2] + p * 720f * (if (i % 2 == 0) 1 else -1)
            drawIntoCanvas { cv ->
                cv.save(); cv.translate(x, y); cv.rotate(rot)
                cv.nativeCanvas.drawRect(-9f, -5f, 9f, 5f, android.graphics.Paint().apply { color = android.graphics.Color.argb((col.alpha * 255).toInt(), (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()) })
                cv.restore()
            }
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun SpacerH(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun SpacerW(w: Dp) = Spacer(Modifier.width(w))

val Rows = Arrangement.spacedBy(8.dp)
