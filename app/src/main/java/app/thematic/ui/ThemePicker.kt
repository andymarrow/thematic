package app.thematic.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Packs
import app.thematic.core.Store

/** Who represents each theme in the picker. */
private fun mascot(p: Palette) = when (p.id) {
    "arcade" -> "bits.byte"
    "street" -> "midnight.mochi"
    "paper" -> "chillclub.momo"
    else -> "catcafe.biscuit"
}

/** Packs that suit a theme float to the top of the gallery. */
fun featuredPacks(p: Palette): List<String> = when (p.id) {
    "arcade" -> listOf("pixelstars", "pixeltown", "bits", "blocks")
    "street" -> listOf("kickabout", "hoops", "midnight", "pixelstars")
    "paper" -> listOf("fancycats", "chillclub", "habesha", "bigfluffs")
    else -> listOf("catcafe", "goodboys", "fancycats", "chillclub")
}

private fun cardShape(p: Palette, dp: Int): Shape = when (p.corners) {
    Corners.CUT -> CutCornerShape((dp * p.radius).dp)
    Corners.ROUND -> RoundedCornerShape((dp * p.radius).dp)
}

private fun pillShape(p: Palette): Shape = when {
    p.corners == Corners.CUT -> CutCornerShape(7.dp)
    p.pillRound -> RoundedCornerShape(50)
    else -> RoundedCornerShape(3.dp)
}

/**
 * First screen of the app: choose how Thematic looks. Tapping a card restyles the whole
 * screen around you immediately, so you see the real thing, not a description of it.
 */
@Composable
fun ThemePickerPage(next: () -> Unit) {
    val settings = Store.settings.value
    val current = Themes.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 44.dp)) {
            Text("welcome to floofs", style = Type.h3, color = Ink.accentText)
            SpacerH(4.dp)
            Text(hd("Pick your vibe"), style = Type.hero, color = Ink.ink)
            SpacerH(8.dp)
            Text("How should the app look? The characters are the same in all of them. Change it any time in Settings.", style = Type.body, color = Ink.soft)
        }
        SpacerH(18.dp)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // a card needs room for its mascot, name, line and button; on a short phone with big text
            // the cards keep that room and the page scrolls instead of squashing them
            val minRow = (112f + 58f * LocalDensity.current.fontScale).dp
            val fits = (maxHeight - 16.dp) / 2 >= minRow
            Column(
                Modifier.fillMaxSize().then(if (fits) Modifier else Modifier.verticalScroll(rememberScrollState())).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                for (row in Themes.all.chunked(2)) {
                    Row(if (fits) Modifier.weight(1f) else Modifier.height(minRow), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        for (p in row) {
                            ThemeCard(p, selected = p.id == current.id, Modifier.weight(1f)) {
                                Store.update { it.copy(theme = p.id) }
                            }
                        }
                    }
                }
            }
        }
        ToyButton("Use ${current.name}", Modifier.fillMaxWidth().padding(18.dp), leading = "→") {
            Store.update { it.copy(theme = current.id, themePicked = true, kept = it.kept + "look:${current.id}") }
            next()
        }
        @Suppress("UNUSED_EXPRESSION") settings
    }
}

/** A tiny, real mock of the app in theme [p]: its colours, its type, its shapes, its mascot. */
@Composable
private fun ThemeCard(p: Palette, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val density = LocalDensity.current.density
    val member = Packs.member(mascot(p)) ?: Packs.all.first().members.first()
    val engine = rememberPinnedEngine("vibe-${p.id}", listOf(member), 40f)
    val lift by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 380f), label = "lift")
    val shape = cardShape(p, 26)
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { scaleX = 0.96f + 0.04f * lift; scaleY = 0.96f + 0.04f * lift }
            .squishy(onClick = onClick),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .padding(top = 46.dp)
                .then(
                    if (p.hard) Modifier.drawBehind {
                        val o = 4.dp.toPx()
                        translate(o, o) { drawOutline(shape.createOutline(size, layoutDirection, this), p.line) }
                    } else Modifier,
                )
                .border(if (selected) 3.dp else if (p.hard) 2.dp else 1.dp, if (selected) p.accent else p.line, shape)
                .clip(shape)
                .background(p.bg)
                .testTag("vibe-card-${p.id}"),
        ) {
            // the name and button get their room first; the little preview fills what's left above
            // (short phones and big text shrink the preview, never pile the name on top of it)
            Column(Modifier.fillMaxSize()) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 40.dp)) {
                    val tiles = (maxHeight - 18.dp).coerceIn(0.dp, 46.dp)
                    if (maxHeight >= 10.dp) MiniMock(p, tiles, Modifier.testTag("vibe-mock-${p.id}"))
                }
                Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    if (p.caps) p.name.uppercase() else p.name,
                    style = TextStyle(fontFamily = p.display, fontWeight = p.displayWeight, fontSize = (25 * p.displayScale).sp, letterSpacing = (p.tracking * 0.6f).sp),
                    color = p.ink, maxLines = 1, softWrap = false,
                    modifier = Modifier.testTag("vibe-name-${p.id}"),
                )
                Text(p.tagline, style = TextStyle(fontFamily = p.text, fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp), color = p.soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                SpacerH(8.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.height(26.dp).weight(1f)
                            .then(if (p.hard) Modifier.border(1.5.dp, p.line, pillShape(p)) else Modifier)
                            .clip(pillShape(p)).background(p.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (p.caps) "WEAR" else "Wear",
                            style = TextStyle(fontFamily = if (p.caps) p.text else p.display, fontWeight = FontWeight.Bold, fontSize = 12.sp),
                            color = p.onAccent,
                        )
                    }
                    SpacerW(6.dp)
                    for (c in listOf(p.highlight, p.mint, p.sky)) {
                        Box(Modifier.padding(start = 3.dp).size(10.dp).clip(if (p.pillRound) CircleShape else pillShape(p)).background(c))
                    }
                }
                }
            }
            if (selected) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp).size(24.dp).clip(if (p.pillRound) CircleShape else pillShape(p)).background(p.accent),
                    contentAlignment = Alignment.Center,
                ) { Text("✓", style = TextStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp), color = p.onAccent) }
            }
        }
        // the mascot sits on top of the card, with room above for ears and hats (it may reach into the gap above)
        EngineView(
            engine,
            Modifier.fillMaxWidth().offset(y = (-16).dp).height(118.dp),
            onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 40f, sz.height - 52f * density, 0.5f) },
        )
    }
}

/** A thumbnail of the gallery in this palette: filter chips over two pack cards. */
@Composable
private fun MiniMock(p: Palette, tiles: Dp, modifier: Modifier) {
    val chip = pillShape(p)
    val tile = cardShape(p, 14)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (i in 0 until 3) {
                Box(
                    Modifier.size(width = if (i == 0) 18.dp else 26.dp, height = 10.dp)
                        .clip(chip).background(if (i == 0) p.strong else p.card)
                        .border(if (p.hard) 1.5.dp else 1.dp, if (i == 0 && !p.hard) p.strong else p.line, chip),
                )
            }
        }
        if (tiles >= 16.dp) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in listOf(0xFFB9A6FF, 0xFFFFC79A)) {
                val fill = if (p.packTone > 0f) lerp(Color(c), p.card, p.packTone) else Color(c)
                Box(
                    Modifier.weight(1f).height(tiles)
                        .then(if (p.hard) Modifier.border(1.5.dp, p.line, tile) else Modifier)
                        .clip(tile).background(fill),
                ) {
                    val text = if (p.packTone > 0f) p.ink else Color(0xFF2B2235)
                    Column(Modifier.align(Alignment.BottomStart).padding(6.dp)) {
                        Box(Modifier.width(34.dp).height(5.dp).clip(chip).background(text.copy(alpha = 0.85f)))
                        SpacerH(3.dp)
                        Box(Modifier.width(22.dp).height(4.dp).clip(chip).background(text.copy(alpha = 0.4f)))
                    }
                }
            }
        }
    }
}

/** Compact theme switcher for settings: four swatches in a row. */
@Composable
fun ThemeStrip(selectedId: String, locked: (String) -> Boolean = { false }, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in Themes.all) {
            val on = p.id == selectedId
            val shape = cardShape(p, 18)
            Column(
                Modifier.weight(1f).squishy { onPick(p.id) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier.fillMaxWidth().height(68.dp)
                        .border(if (on) 3.dp else 1.dp, if (on) Ink.accent else p.line, shape)
                        .clip(shape).background(p.bg),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Aa",
                        style = TextStyle(fontFamily = p.display, fontWeight = p.displayWeight, fontSize = (24 * p.displayScale).sp),
                        color = p.ink,
                    )
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).width(26.dp).height(5.dp).clip(pillShape(p)).background(p.accent))
                }
                SpacerH(4.dp)
                if (locked(p.id) && !on) PassTag() else Text(p.name, style = Type.tiny, color = if (on) Ink.ink else Ink.soft)
            }
        }
    }
}
