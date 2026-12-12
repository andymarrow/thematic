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
import androidx.compose.ui.unit.dp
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

/** Three stacked choices for what happens inside apps. */
@Composable
fun InAppsPicker(value: InApps, onPick: (InApps) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InApps.entries.forEach { opt ->
            val on = opt == value
            val border by animateColorAsState(if (on) Ink.accent else Ink.line, label = "inAppsBorder")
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
                        Text(opt.title, style = Type.h3, color = Ink.ink)
                        if (opt == InApps.HIDE) { SpacerW(8.dp); Tag("Default", Ink.accent) }
                    }
                    Text(opt.blurb, style = Type.small, color = Ink.soft, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}
