package app.thematic.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.thematic.character.ArtStyle
import app.thematic.character.Member
import app.thematic.character.Pack
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.engine.World
import kotlinx.coroutines.delay

/** An engine whose characters sit on fixed spots, for cards and portraits. */
@Composable
fun rememberPinnedEngine(key: Any, members: List<Member>, sizeDp: Float): Engine {
    val apps = LocalApps.current
    return remember(key) {
        Engine(World(), apps).apply {
            setSquad(members.map { it to Spot.ROAM })
            pinSize = 1f
            pins = emptyList()
            config = Engine.Config(scale = 1f)
            pets.forEachIndexed { i, p -> p.hunger = 90f; p.joy = 80f; p.think = 0.6f + i * 0.9f }
        }
    }
}

/** Lay pinned characters out evenly along a line inside a w×h canvas. */
fun Engine.pinRow(w: Int, h: Int, density: Float, sizeDp: Float, baseline: Float, spread: Float = 0.82f) {
    world.width = w.toFloat(); world.height = h.toFloat(); world.dp = density
    world.statusBarH = 0f; world.onHomeScreen = false
    val n = pets.size.coerceAtLeast(1)
    val usable = w * spread
    val left = (w - usable) / 2f
    pins = List(n) { i -> (left + usable * (i + 0.5f) / n) to baseline }
    pinSize = sizeDp * density
    world.version++
}

@Composable
fun Gallery(scope: AnimatedVisibilityScope) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val settings by Store.settings.collectAsState()
    val featured = featuredPacks(Themes.current)
    val packs = Packs.all.filter { filter == null || it.style.name == filter }
        .sortedBy { p -> featured.indexOf(p.id).let { if (it >= 0) it else if (p.isNew) 50 else 99 } }
    val grid = rememberLazyStaggeredGridState()
    // a dozen little scenes at once: hold them still while the list moves, so scrolling stays smooth
    val scrolling = grid.isScrollInProgress
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(2),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalItemSpacing = 8.dp,
    ) {
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp, start = 6.dp, end = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(hd("thematic"), style = Type.h2, color = Ink.accent)
                    SpacerW(8.dp)
                    Tag("beta", Ink.sun)
                }
                SpacerH(6.dp)
                Text(hd("Who's moving into\nyour phone?"), style = Type.hero, color = Ink.ink)
                SpacerH(8.dp)
                Text("Pick a pack. They'll hang off your battery, nap on the clock, deliver your notifications and sit on your apps.", style = Type.body, color = Ink.soft)
                SpacerH(14.dp)
                if (settings.packId != null && settings.squad.isNotEmpty()) LiveCard(settings.packId!!)
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                item { Chip("All", filter == null) { filter = null } }
                items(ArtStyle.entries) { s -> Chip(s.label, filter == s.name, color = Ink.accent) { filter = if (filter == s.name) null else s.name } }
            }
        }
        itemsIndexed(packs, key = { _, p -> p.id }) { i, pack ->
            PackCard(pack, i, scope, running = !scrolling)
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("more packs moving in soon ✨", style = Type.small, color = Ink.faint)
            }
        }
    }
}

@Composable
private fun LiveCard(packId: String) {
    val pack = Packs.byId(packId) ?: return
    val running by Store.serviceRunning.collectAsState()
    val nav = LocalNav.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .themedEdge(Shapes.r(22), emphasis = true)
            .clip(Shapes.r(22))
            .background(Ink.strong)
            .squishy { nav.navigate("pack/${pack.id}") }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val pulse = remember { Animatable(0.6f) }
        LaunchedEffect(running) {
            while (running) { pulse.animateTo(1f, tween(700)); pulse.animateTo(0.5f, tween(700)) }
        }
        Box(Modifier.graphicsLayer { alpha = if (running) pulse.value else 1f }) { Dot(if (running) Ink.mint else Ink.peach, 10.dp) }
        SpacerW(10.dp)
        Column(Modifier.weight(1f)) {
            Text(if (running) "Live on your phone" else "Not running yet", style = Type.tiny, color = if (running) Ink.mint else Ink.peach)
            Text(pack.name, style = Type.h3, color = Ink.onStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("→", style = Type.h2, color = Ink.onStrongAccent)
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun PackCard(pack: Pack, index: Int, scope: AnimatedVisibilityScope, running: Boolean = true) {
    val nav = LocalNav.current
    val shared = LocalShared.current
    val density = LocalDensity.current.density
    val blockH = listOf(170, 200, 185, 160, 210, 175)[index % 6].dp
    val engine = rememberPinnedEngine("card-${pack.id}", pack.members, 34f)
    // entrance: cards bounce up one after another
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(60L * index)
        enter.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 260f))
    }
    Box(
        Modifier
            .graphicsLayer {
                translationY = (1f - enter.value) * 120f
                alpha = enter.value.coerceIn(0f, 1f)
            }
            .squishy { nav.navigate("pack/${pack.id}") },
    ) {
        var block = Modifier
            .padding(top = 48.dp)
            .fillMaxWidth()
            .height(blockH)
        if (shared != null) with(shared) {
            block = block.sharedBounds(rememberSharedContentState("pack-${pack.id}"), scope, resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.RemeasureToBounds)
        }
        Box(block.themedEdge(Shapes.r(28)).clip(Shapes.r(28)).background(pack.bg())) {
            // soft decorative circles (a colour bar in the darker themes)
            if (Themes.current.pillRound) Box(Modifier.align(Alignment.TopEnd).padding(top = 40.dp).height(90.dp).fillMaxWidth(0.5f).clip(RoundedCornerShape(topStartPercent = 100, bottomStartPercent = 100)).background(Color.White.copy(alpha = 0.12f)))
            else Box(Modifier.align(Alignment.TopStart).fillMaxWidth().height(4.dp).background(Color(pack.color)))
            Column(Modifier.align(Alignment.BottomStart).padding(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tag(pack.style.label, if (Ink.dark) Color(pack.color).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.85f), if (Ink.dark) Ink.ink else Ink.onPack)
                    if (pack.isNew) Tag("NEW", Ink.accent, Ink.onAccent)
                }
                SpacerH(6.dp)
                Text(hd(pack.name), style = Type.h2, color = pack.fg(), maxLines = 2)
                Text(pack.tagline, style = Type.small, color = pack.fg().copy(alpha = 0.75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // characters sitting on the top edge, bursting out of the card
        EngineView(
            engine,
            Modifier.fillMaxWidth().height(96.dp),
            running = running, maxFps = 24, idleFps = 12,
            onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 34f, sz.height - 32f * density, 0.86f) },
        )
        if (Store.settings.value.packId == pack.id) {
            Box(Modifier.align(Alignment.TopEnd).padding(top = 56.dp, end = 10.dp).clip(Shapes.pill).background(Ink.strong).border(2.dp, if (Ink.dark) Ink.accent else Color.White, Shapes.pill).padding(horizontal = 8.dp, vertical = 3.dp)) {
                Text("wearing", style = Type.tiny, color = Ink.onStrong)
            }
        }
    }
}
