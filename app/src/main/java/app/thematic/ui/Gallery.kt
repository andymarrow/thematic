package app.thematic.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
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
fun rememberPinnedEngine(key: Any, members: List<Member>, sizeDp: Float, dressed: Boolean = true): Engine {
    val apps = LocalApps.current
    return remember(key) {
        Engine(World(), apps).apply {
            dressUp = dressed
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
    // the floor is the line they stand on, so a dropped friend lands on it (not hidden under a label)
    world.navBarH = (h - baseline - 2f * density).coerceAtLeast(0f)
    val n = pets.size.coerceAtLeast(1)
    val usable = w * spread
    val left = (w - usable) / 2f
    pins = List(n) { i -> (left + usable * (i + 0.5f) / n) to baseline }
    // a little scene clips to its box: if it's too short for the tallest hat, everyone comes down a size
    val room = baseline / density
    pinSize = minOf(sizeDp, room / Headroom.RATIO) * density
    world.version++
}

@Composable
fun Gallery() {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val settings by Store.settings.collectAsState()
    val featured = featuredPacks(Themes.current)
    val packs = Packs.all.filter { filter == null || it.style.name == filter }
        .sortedBy { p -> featured.indexOf(p.id).let { if (it >= 0) it else if (p.isNew) 50 else 99 } }
    val grid = rememberLazyStaggeredGridState()
    // a dozen little scenes at once: hold them still while the list moves, so scrolling stays smooth
    val scrolling = grid.isScrollInProgress
    // the first screenful of cards rises in once; after that (scrolling, coming back to this tab)
    // cards are simply there, so nothing ever bounces about under your thumb
    var introDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1200); introDone = true }
    // a Mac's wide window: four packs to a row, the title and the quiz side by side
    val wide = wideMac
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(if (wide) 4 else 2),
        state = grid,
        modifier = Modifier.fillMaxSize(),
        contentPadding = if (wide) PaddingValues(start = 36.dp, end = 36.dp, bottom = 40.dp) else PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp),
        horizontalArrangement = Arrangement.spacedBy(if (wide) 18.dp else 12.dp),
        verticalItemSpacing = 8.dp,
    ) {
        if (wide) item(span = StaggeredGridItemSpan.FullLine) {
            Row(Modifier.padding(top = 28.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 28.dp)) {
                    Text(hd(onMac("Who's moving into your phone?", "Who's moving into your Mac?", "Who's moving into your PC?")), style = Type.hero, color = Ink.ink)
                    SpacerH(6.dp)
                    Text(onMac("Pick a pack. They'll hang off your battery, nap on the clock, deliver your notifications and sit on your apps.", "Pick a pack. They'll hang off your menu bar, nap by the clock, ride your windows and sit on your Dock.", "Pick a pack. They'll nap on the clock, sit on your taskbar, ride your windows and keep you company."), style = Type.body, color = Ink.soft)
                    if (settings.packId != null && settings.squad.isNotEmpty()) { SpacerH(12.dp); LiveCard(settings.packId!!) }
                }
                SoulBanner(Modifier.width(440.dp))
            }
        }
        if (!wide) item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp, start = 6.dp, end = 6.dp)) {
                // the Mac's den already says floofs, in big letters, right above
                if (!IS_DESKTOP) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(hd("floofs"), style = Type.h2, color = Ink.accentText)
                        SpacerW(8.dp)
                        Tag("beta", Ink.sun)
                    }
                    SpacerH(6.dp)
                }
                Text(hd(onMac("Who's moving into\nyour phone?", "Who's moving into\nyour Mac?", "Who's moving into\nyour PC?")), style = Type.hero, color = Ink.ink)
                SpacerH(8.dp)
                Text(onMac("Pick a pack. They'll hang off your battery, nap on the clock, deliver your notifications and sit on your apps.", "Pick a pack. They'll hang off your menu bar, nap by the clock, ride your windows and sit on your Dock.", "Pick a pack. They'll nap on the clock, sit on your taskbar, ride your windows and keep you company."), style = Type.body, color = Ink.soft)
                SpacerH(14.dp)
                if (settings.packId != null && settings.squad.isNotEmpty()) LiveCard(settings.packId!!)
                SoulBanner(Modifier.padding(bottom = 6.dp))
            }
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                item { Chip("All", filter == null) { filter = null } }
                items(ArtStyle.entries) { s -> Chip(s.label, filter == s.name, color = Ink.accent) { filter = if (filter == s.name) null else s.name } }
            }
        }
        itemsIndexed(packs, key = { _, p -> p.id }) { i, pack ->
            PackCard(pack, i, running = !scrolling, animateIn = !introDone && !scrolling)
        }
        item(span = StaggeredGridItemSpan.FullLine) {
            Column(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (app.thematic.net.Supa.ready) WishRow("Missing someone? Ask for them")
                else Text("more packs moving in soon ✨", style = Type.small, color = Ink.soft)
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
            Text(if (running) onMac("Live on your phone", "Out on your Mac", "Out on your PC") else "Not running yet", style = Type.tiny, color = if (running) Ink.mint else Ink.peach)
            Text(pack.name, style = Type.h3, color = Ink.onStrong, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("→", style = Type.h2, color = Ink.onStrongAccent)
    }
}

@Composable
private fun PackCard(pack: Pack, index: Int, running: Boolean = true, animateIn: Boolean = false) {
    val nav = LocalNav.current
    val density = LocalDensity.current.density
    val theme = Themes.current
    val mat = materialOf(theme)
    val no = Packs.all.indexOf(pack) + 1
    // a blind box: room for the die-cut top, then the window the friends stand in, then the label
    val head = 30.dp
    val pad = 12.dp
    val winH = listOf(58, 70, 62, 54, 74, 60)[index % 6].dp
    val lip = 10.dp
    val inset = if (mat == Material.DROP) 8.dp else 12.dp
    val engine = rememberPinnedEngine("card-${pack.id}", pack.members, 34f)
    val colors = remember(theme, pack.id) { boxColors(mat, Color(pack.color), density, pack.isNew) }
    val stepped = mat == Material.CARTRIDGE || pack.style == ArtStyle.PIXEL
    val wearing = Store.settings.value.packId == pack.id
    // entrance: the first cards rise in one after another (and settle without a wobble)
    val enter = remember { Animatable(if (animateIn) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (enter.value >= 1f) return@LaunchedEffect
        delay(60L * index.coerceAtMost(5))
        enter.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 320f))
    }
    Box(
        Modifier
            .padding(top = head, bottom = if (mat == Material.CANDY || mat == Material.MAILER) 6.dp else 2.dp)
            .graphicsLayer {
                translationY = (1f - enter.value) * 120f
                alpha = enter.value.coerceIn(0f, 1f)
            }
            .squishy { nav.navigate("pack/${pack.id}") },
    ) {
        var box = Modifier.fillMaxWidth()
        box = box.drawWithCache {
            val px = density
            val geo = buildBox(
                size, px, topperOf(pack.id), mat, stepped,
                bodyTop = 0f, winTop = pad.toPx(), winBottom = (pad + winH).toPx(), winInset = inset.toPx(),
            )
            onDrawWithContent {
                drawBox(geo, mat, colors, px)
                drawContent()
                drawLip(geo, mat, colors, px, lip.toPx())
            }
        }
        Box(box) {
            Column(Modifier.fillMaxWidth()) {
                SpacerH(pad + winH + lip)
                BoxLabel(pack, no, mat, wearing)
            }
            // Street: a giant drop number behind the characters
            if (mat == Material.DROP) Box(Modifier.padding(top = pad, start = inset, end = inset).height(winH).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "%02d".format(no), maxLines = 1,
                    modifier = Modifier.clearAndSetSemantics {}, // decoration, not something to read
                    style = TextStyle(fontFamily = Anton, fontSize = 84.sp, lineHeight = 84.sp, drawStyle = Stroke(1.5f * density)),
                    color = Ink.ink.copy(alpha = 0.16f),
                )
            }
            if (pack.isNew) NewSticker(mat, Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-16).dp))
            if (!app.thematic.net.Pass.packOpen(pack.id, Store.settings.value)) PassTag(Modifier.align(Alignment.TopStart).offset(x = (-4).dp, y = (-12).dp))
            // the friends, standing in the window; heads pop out above it, the flap hides their feet
            EngineView(
                engine,
                Modifier.offset(y = -head).fillMaxWidth().height(head + pad + winH + lip).graphicsLayer(),
                holdToPick = true, running = running, maxFps = 24, idleFps = 12, rest = true,
                onSize = { sz ->
                    val spread = (sz.width - 2 * inset.value * density) / sz.width * 0.94f
                    engine.pinRow(sz.width, sz.height, density, 34f, sz.height - lip.value * density + 1f * density, spread)
                },
            )
        }
    }
}

/** Name, number and blurb, printed on the box in the theme's own way. */
@Composable
private fun BoxLabel(pack: Pack, no: Int, mat: Material, wearing: Boolean) {
    val n = pack.members.size
    when (mat) {
        Material.CANDY -> Column(Modifier.padding(start = 14.dp, end = 12.dp, top = 2.dp, bottom = 14.dp)) {
            Text(pack.name, style = Type.h2.copy(fontSize = 20.sp, lineHeight = 22.sp), color = pack.fg(), maxLines = 2)
            SpacerH(5.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StyleLabel(pack, mat)
                SpacerW(6.dp)
                if (wearing) WearingTag()
                else Text("No.%02d · $n friends".format(no), style = Type.tiny.copy(fontSize = 10.sp), color = Ink.readable(pack.fg().copy(alpha = 0.6f), pack.bg(), 3.2f), maxLines = 1)
            }
            SpacerH(6.dp)
            Text(pack.tagline, style = Type.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = Ink.readable(pack.fg().copy(alpha = 0.72f), pack.bg(), 3.2f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Material.CARTRIDGE -> Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("#%04d".format(no), style = Type.tiny.copy(fontSize = 10.sp), color = Ink.accentText, maxLines = 1)
                SpacerW(8.dp)
                // one lit segment per friend, in their colours
                pack.members.forEach { m ->
                    Box(Modifier.padding(end = 3.dp).height(7.dp).width(10.dp).clip(CutCornerShape(topEnd = 3.dp)).background(Color(m.look.body)))
                }
            }
            SpacerH(5.dp)
            Text(pack.name, style = Type.h2.copy(fontSize = 18.sp, lineHeight = 20.sp), color = Ink.ink, maxLines = 2)
            SpacerH(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) { StyleLabel(pack, mat); if (wearing) { SpacerW(6.dp); WearingTag() } }
            SpacerH(6.dp)
            Text(pack.tagline, style = Type.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = Ink.soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Material.DROP -> Column(Modifier.padding(bottom = 12.dp)) {
            // full-width acid name band
            Box(Modifier.padding(horizontal = 1.dp).fillMaxWidth().background(Ink.accent).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text(hd(pack.name), style = Type.h2.copy(fontSize = 24.sp, lineHeight = 25.sp), color = Ink.onAccent, maxLines = 2)
            }
            SpacerH(7.dp)
            Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("DROP %02d · $n PCS".format(no), style = Type.tiny.copy(fontSize = 10.sp, letterSpacing = 1.sp), color = Ink.soft, maxLines = 1, modifier = Modifier.weight(1f))
                Canvas(Modifier.width(38.dp).height(13.dp)) { barcode(pack.id.hashCode(), Ink.ink.copy(alpha = 0.8f)) }
            }
            SpacerH(6.dp)
            Row(Modifier.padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) { StyleLabel(pack, mat); if (wearing) { SpacerW(6.dp); WearingTag() } }
            SpacerH(6.dp)
            Text(pack.tagline, style = Type.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = Ink.soft, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp))
        }
        Material.MAILER -> Column(Modifier.padding(bottom = 14.dp)) {
            // perforated tear line
            Canvas(Modifier.padding(horizontal = 2.dp).fillMaxWidth().height(2.dp)) {
                drawLine(Ink.ink, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), strokeWidth = 1.5f * density,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * density, 4f * density)))
            }
            SpacerH(8.dp)
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(pack.name, style = Type.h2.copy(fontSize = 20.sp, lineHeight = 22.sp), color = Ink.ink, maxLines = 2)
                SpacerH(5.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StyleLabel(pack, mat)
                    SpacerW(6.dp)
                    if (wearing) WearingTag()
                    else Text("No.%02d · $n friends".format(no), style = Type.tiny.copy(fontSize = 10.sp), color = Ink.soft, maxLines = 1)
                }
                SpacerH(6.dp)
                Text(pack.tagline, style = Type.small.copy(fontSize = 12.sp, lineHeight = 16.sp), color = Ink.soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The art style as a little die-cut label. */
@Composable
internal fun StyleLabel(pack: Pack, mat: Material) {
    val (bg, fg, edge) = when (mat) {
        Material.CANDY -> Triple(Color.White, Color(0xFF2B2235), Color.White)
        Material.CARTRIDGE -> Triple(Color.Transparent, Ink.accent, Ink.accent.copy(alpha = 0.7f))
        Material.DROP -> Triple(Ink.ink, Ink.card, Ink.ink)
        Material.MAILER -> Triple(Ink.sun, Ink.ink, Ink.ink)
    }
    val shape = when (mat) {
        Material.CARTRIDGE -> CutCornerShape(4.dp)
        Material.DROP -> RoundedCornerShape(2.dp)
        else -> RoundedCornerShape(50)
    }
    Box(Modifier.border(if (mat == Material.MAILER) 1.5.dp else 1.dp, edge, shape).clip(shape).background(bg).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(if (mat == Material.DROP) pack.style.label.uppercase() else pack.style.label, style = Type.tiny.copy(fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.3.sp), color = fg, maxLines = 1)
    }
}

/** NEW: a starburst (candy), a cut-corner tag (cartridge), tape (drop) or a rubber stamp (mailer). */
@Composable
internal fun NewSticker(mat: Material, modifier: Modifier) {
    val text = Type.tiny.copy(fontSize = 10.sp, lineHeight = 11.sp, letterSpacing = 0.8.sp)
    when (mat) {
        Material.CANDY -> Box(modifier.size(44.dp).graphicsLayer { rotationZ = -12f }.drawBehind {
            drawPath(starburst(center, size.minDimension / 2f), Color.White)
            drawPath(starburst(center, size.minDimension / 2f - 2.5f * density), Ink.accent)
        }, contentAlignment = Alignment.Center) { Text("NEW", style = text, color = Color.White) }
        Material.CARTRIDGE -> Box(modifier.offset(x = (-6).dp, y = 6.dp).graphicsLayer { rotationZ = -6f }.clip(CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp))
            .background(Ink.accent).padding(horizontal = 9.dp, vertical = 3.dp)) { Text("NEW", style = text, color = Ink.onAccent) }
        Material.DROP -> Box(modifier.offset(x = (-2).dp, y = 10.dp).graphicsLayer { rotationZ = 10f }.background(Ink.accent).padding(horizontal = 8.dp, vertical = 2.dp)) {
            Text("NEW DROP", style = text, color = Ink.onAccent)
        }
        Material.MAILER -> Box(modifier.size(42.dp).graphicsLayer { rotationZ = 8f }.border(2.dp, Ink.ink, CircleShape).clip(CircleShape).background(Ink.accent), contentAlignment = Alignment.Center) {
            Text("NEW", style = text, color = Ink.ink)
        }
    }
}

/** Shown on the label of the pack you're wearing. */
@Composable
private fun WearingTag() {
    Box(Modifier.clip(Shapes.pill).background(Ink.strong).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text(hd("✓ wearing"), style = Type.tiny.copy(fontSize = 10.sp, lineHeight = 12.sp, letterSpacing = 0.3.sp), color = if (Ink.dark) Ink.accent.takeIf { Themes.current.id == "arcade" } ?: Ink.onStrong else Ink.onStrong, maxLines = 1)
    }
}
