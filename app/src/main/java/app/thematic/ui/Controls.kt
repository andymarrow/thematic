package app.thematic.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import app.thematic.engine.AtHome
import app.thematic.engine.InApps
import kotlin.math.abs

/** Size presets. 1.0 is the small, out-of-the-way default. */
val SIZE_PRESETS = listOf("S" to 0.8f, "M" to 1f, "L" to 1.3f, "XL" to 1.7f)

fun sizeLabel(scale: Float): String = SIZE_PRESETS.minBy { abs(it.second - scale) }.first

/** Four big segments, each with a dot that grows with the size it stands for. */
@Composable
fun SizePicker(value: Float, modifier: Modifier = Modifier, onPick: (Float) -> Unit) {
    val current = SIZE_PRESETS.minBy { abs(it.second - value) }.second
    Row(
        modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.cream).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SIZE_PRESETS.forEachIndexed { i, (label, v) ->
            val on = v == current
            val bg by animateColorAsState(if (on) Ink.ink else Ink.cream, label = "seg")
            val fg by animateColorAsState(if (on) Ink.onInk else Ink.soft, label = "segText")
            Row(
                Modifier.weight(1f).height(44.dp).clip(Shapes.pill).background(bg).squishy { onPick(v) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size((6 + i * 3).dp).clip(CircleShape).background(if (on) Ink.accent else Ink.faint))
                SpacerW(8.dp)
                Text(label, style = Type.button, color = fg)
            }
        }
    }
}

/** Stacked radio cards: one choice from a few, each with a title and a line of explanation. */
@Composable
fun <T> OptionPicker(options: List<T>, value: T, title: (T) -> String, blurb: (T) -> String, default: T? = null, emoji: ((T) -> String)? = null, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { opt ->
            val on = opt == value
            val border by animateColorAsState(if (on) Ink.accent else Ink.line, label = "optBorder")
            Row(
                Modifier.fillMaxWidth().clip(Shapes.card).border(2.dp, border, Shapes.card)
                    .background(if (on) Ink.accent.copy(alpha = 0.08f) else Ink.card).squishy { onPick(opt) }.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(22.dp).clip(CircleShape).border(2.dp, if (on) Ink.accent else Ink.faint, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (on) Box(Modifier.size(12.dp).clip(CircleShape).background(Ink.accent)) }
                SpacerW(12.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (emoji != null) { Text(emoji(opt), style = Type.body); SpacerW(6.dp) }
                        Text(title(opt), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f, fill = false))
                        if (opt == default) { SpacerW(8.dp); Tag("Default", Ink.accent) }
                    }
                    Text(blurb(opt), style = Type.small, color = Ink.soft, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

/** Three stacked choices for what happens inside apps. */
@Composable
fun InAppsPicker(value: InApps, onPick: (InApps) -> Unit) =
    OptionPicker(InApps.entries, value, { it.title }, { it.blurb }, default = InApps.HIDE, onPick = onPick)

/** What they do on the home screen: keep to their spots, or go wherever they like. */
@Composable
fun AtHomePicker(value: AtHome, onPick: (AtHome) -> Unit) =
    OptionPicker(AtHome.entries, value, { it.title }, { it.blurb }, default = AtHome.SPOTS,
        emoji = { if (it == AtHome.SPOTS) "🏠" else "🎈" }, onPick = onPick)

/**
 * One character's own size on a slider: the left end is half the usual, the right end ten times it,
 * and each step along feels like the same amount of growing (so the usual size isn't crammed into
 * the first few pixels).
 */
object OwnSize {
    private val span = kotlin.math.ln(app.thematic.engine.Engine.MAX_GROW / app.thematic.engine.Engine.MIN_GROW)
    fun at(t: Float): Float {
        val v = app.thematic.engine.Engine.MIN_GROW * kotlin.math.exp(span * t.coerceIn(0f, 1f))
        // easy to land back on the usual size
        return if (abs(v - 1f) < 0.07f) 1f else (v * 20f).toInt() / 20f
    }
    fun where(size: Float): Float = (kotlin.math.ln(size.coerceIn(app.thematic.engine.Engine.MIN_GROW, app.thematic.engine.Engine.MAX_GROW) / app.thematic.engine.Engine.MIN_GROW) / span).coerceIn(0f, 1f)
    fun label(size: Float): String = if (size == 1f) "Usual" else (if (size < 10f) "%.1f".format(java.util.Locale.US, size) else "10") + "×"
}

/** A plain slider: a line, the part behind the thumb filled in, and a round thumb. [at] is 0..1. */
@Composable
fun FlatSlider(at: Float, modifier: Modifier = Modifier, name: String = "", onDone: () -> Unit = {}, onMove: (Float) -> Unit) {
    val line = Ink.faint; val fill = Ink.ink; val thumb = Ink.accent; val edge = Ink.card
    val move = androidx.compose.runtime.rememberUpdatedState(onMove)
    val done = androidx.compose.runtime.rememberUpdatedState(onDone)
    val now = androidx.compose.runtime.rememberUpdatedState(at)
    androidx.compose.foundation.Canvas(
        modifier.fillMaxWidth().height(40.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(at, 0f..1f)
                setProgress { v -> move.value(v.coerceIn(0f, 1f)); done.value(); true }
            }
            .pointerInput(Unit) {
                val pad = 14.dp.toPx()
                fun where(x: Float) = ((x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // a touch on the thumb drags from where it is; a touch on the line jumps there
                    val grab = if (abs(down.position.x - (pad + now.value * (size.width - 2 * pad))) < 24.dp.toPx()) down.position.x - (pad + now.value * (size.width - 2 * pad)) else 0f
                    var moved = grab == 0f
                    if (moved) move.value(where(down.position.x))
                    val startX = down.position.x; val startY = down.position.y
                    var mine = false
                    while (true) {
                        val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!ch.pressed) break
                        val dx = abs(ch.position.x - startX); val dy = abs(ch.position.y - startY)
                        // going up or down first: that's the page scrolling, not this slider
                        if (!mine && dy > viewConfiguration.touchSlop && dy > dx) { if (ch.isConsumed) break else continue }
                        if (!mine && dx > viewConfiguration.touchSlop) mine = true
                        if (mine) { ch.consume(); move.value(where(ch.position.x - grab)); moved = true }
                    }
                    if (moved) done.value()
                }
            },
    ) {
        val pad = 14.dp.toPx(); val y = size.height / 2f
        val x = pad + at.coerceIn(0f, 1f) * (size.width - 2 * pad)
        val w = 6.dp.toPx()
        drawLine(line, androidx.compose.ui.geometry.Offset(pad, y), androidx.compose.ui.geometry.Offset(size.width - pad, y), w, androidx.compose.ui.graphics.StrokeCap.Round)
        drawLine(fill, androidx.compose.ui.geometry.Offset(pad, y), androidx.compose.ui.geometry.Offset(x, y), w, androidx.compose.ui.graphics.StrokeCap.Round)
        drawCircle(edge, 13.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
        drawCircle(thumb, 10.dp.toPx(), androidx.compose.ui.geometry.Offset(x, y))
    }
}
