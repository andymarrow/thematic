package app.thematic.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.system.Bridge
import kotlinx.coroutines.delay

@Composable
fun CareScreen(onBrowse: () -> Unit) {
    val settings by Store.settings.collectAsState()
    val stats by Store.stats.collectAsState()
    // re-read live needs from the running squad a couple of times a second
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(500); tick++ } }
    val members = settings.squad.mapNotNull { it.member }
    val engines = members.map { m -> m to rememberPinnedEngine("care-${m.id}", listOf(m), 58f) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp)) {
                Text(hd("Care corner"), style = Type.hero, color = Ink.ink)
                Text("Keep them fed, rested and happy. A happy squad is a bouncy squad.", style = Type.body, color = Ink.soft)
                SpacerH(16.dp)
            }
        }
        if (members.isEmpty()) {
            item { ToyButton("Find your first squad", Modifier.fillMaxWidth(), leading = "🎨", onClick = onBrowse) }
            return@LazyColumn
        }
        item {
            ToyButton("Snack time for everyone", Modifier.fillMaxWidth(), color = Ink.sun, textColor = Ink.onSun, leading = "🍪") {
                Bridge.feedAll()
                engines.forEach { (_, e) -> e.feedAll() }
            }
            SpacerH(16.dp)
        }
        items(engines, key = { it.first.id }) { (m, e) ->
            @Suppress("UNUSED_EXPRESSION") tick
            val live = Bridge.pets().firstOrNull { it.id == m.id }
            val needs = live?.let { floatArrayOf(it.hunger, it.energy, it.joy) } ?: Store.needs(m.id)
            NeedCard(m, e, needs)
            SpacerH(12.dp)
        }
        item {
            SpacerH(8.dp)
            SectionTitle("Together so far")
            SpacerH(10.dp)
            val days = ((System.currentTimeMillis() - stats.since) / 86_400_000L).toInt() + 1
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("🤗", stats.pets, "pats", Ink.peach, Modifier.weight(1f))
                Stat("🍪", stats.feeds, "snacks", Ink.sun, Modifier.weight(1f))
                Stat("💌", stats.notifications, "deliveries", Ink.sky, Modifier.weight(1f))
            }
            SpacerH(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("🔌", stats.charges, "charges", Ink.mint, Modifier.weight(1f))
                Stat("📳", stats.shakes, "shakes", Ink.lilac, Modifier.weight(1f))
                Stat("📅", days, if (days == 1) "day" else "days", Ink.accent.copy(alpha = 0.5f), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun NeedCard(m: Member, engine: app.thematic.engine.Engine, needs: FloatArray) {
    val density = LocalDensity.current.density
    val pack = Packs.all.first { p -> p.members.any { it.id == m.id } }
    val mood = when {
        needs[0] < 25f -> "hungry!"
        needs[1] < 20f -> "sleepy"
        needs[2] > 70f -> "thriving"
        needs[2] < 30f -> "lonely"
        else -> "content"
    }
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(26)).clip(Shapes.r(26)).background(Ink.card),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(120.dp).background(pack.tint().copy(alpha = if (Ink.dark) 0.18f else 0.35f))) {
            EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 58f, sz.height - 14f * density) })
        }
        Column(Modifier.weight(1f).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
                Tag(mood, pack.tint().copy(alpha = 0.35f), Ink.ink)
            }
            SpacerH(8.dp)
            Bar("Food", needs[0], Ink.peach)
            Bar("Energy", needs[1], Ink.sky)
            Bar("Joy", needs[2], Ink.accent)
        }
    }
}

@Composable
private fun Bar(label: String, v: Float, color: Color) {
    val f by animateFloatAsState((v / 100f).coerceIn(0.02f, 1f), spring(dampingRatio = 0.7f), label = "bar")
    Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.tiny, color = Ink.soft, modifier = Modifier.width(52.dp))
        Box(Modifier.weight(1f).height(10.dp).clip(Shapes.pill).background(if (Ink.hard) Ink.cream else Ink.line).then(if (Ink.hard) Modifier.border(1.5.dp, Ink.line, Shapes.pill) else Modifier)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(Shapes.pill).background(color))
        }
    }
}

@Composable
private fun Stat(emoji: String, n: Int, label: String, bg: Color, modifier: Modifier) {
    Column(modifier.themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(if (Ink.hard) bg else bg.copy(alpha = if (Ink.dark) 0.16f else 0.4f)).padding(14.dp)) {
        Text(emoji, style = Type.h3)
        Text("$n", style = Type.h1, color = Ink.ink)
        Text(label, style = Type.tiny, color = Ink.soft)
    }
}

