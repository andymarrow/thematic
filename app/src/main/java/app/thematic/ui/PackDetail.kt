package app.thematic.ui

import androidx.compose.ui.semantics.clearAndSetSemantics
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Member
import app.thematic.character.Pack
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.system.OverlayService
import app.thematic.system.ThematicAccessibilityService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun PackDetail(packId: String, scope: AnimatedVisibilityScope) {
    val pack = Packs.byId(packId) ?: Packs.all.first()
    val nav = LocalNav.current
    val shared = LocalShared.current
    val ctx = LocalContext.current
    val settings by Store.settings.collectAsState()
    val wearing = settings.packId == pack.id && settings.squad.isNotEmpty()
    val rig = rememberPreviewRig(
        "rig-${pack.id}", pack.members.map { it to it.spot },
        lerpColor(pack.color, 0xFFFFFFFF.toInt(), 0.55f), pack.color,
    )
    var confetti by remember { mutableStateOf<Long?>(null) }
    val co = rememberCoroutineScope()
    // the preview phone shows exactly the size they'll be on your real phone
    androidx.compose.runtime.SideEffect { rig.engine.config = rig.engine.config.copy(scale = settings.scale) }

    Box(Modifier.fillMaxSize().background(Ink.cream)) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 130.dp)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    var header = Modifier.fillMaxWidth().height(330.dp)
                    if (shared != null) with(shared) {
                        header = header.sharedBounds(rememberSharedContentState("pack-${pack.id}"), scope, resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds)
                    }
                    val mat = materialOf(Themes.current)
                    val density = LocalDensity.current.density
                    val pattern = remember(Themes.current, pack.id) { boxColors(mat, Color(pack.color), density, pack.isNew).pattern }
                    val no = Packs.all.indexOf(pack) + 1
                    Box(header.clip(Shapes.bottom(40)).background(pack.bg()).drawBehind { pattern?.let { drawRect(it) } }) {
                        if (!Themes.current.pillRound) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color(pack.color)))
                        // the pack's number, printed big on the box like a collectible series
                        Text(
                            "%02d".format(no), maxLines = 1,
                            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 4.dp, end = 14.dp).clearAndSetSemantics {},
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = Anton, fontSize = 120.sp, lineHeight = 120.sp,
                                drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(2f * density),
                            ),
                            color = pack.fg().copy(alpha = 0.14f),
                        )
                        if (pack.isNew) NewSticker(mat, Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 12.dp, end = 26.dp))
                        Column(Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp)) {
                            Box(
                                Modifier.size(44.dp).themedEdge(if (Themes.current.pillRound) CircleShape else Shapes.pill)
                                    .clip(if (Themes.current.pillRound) CircleShape else Shapes.pill)
                                    .background(if (Ink.dark) Ink.card else Color.White.copy(alpha = 0.85f)).squishy { nav.popBackStack() },
                                contentAlignment = Alignment.Center,
                            ) { Text("←", style = Type.h2, color = Ink.ink) }
                            SpacerH(14.dp)
                            val tagBg = if (Ink.dark) Color(pack.color).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.9f)
                            val tagFg = if (Ink.dark) Ink.ink else Ink.onPack
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                StyleLabel(pack, mat)
                                Tag("NO.%02d · ${pack.members.size} FRIENDS".format(no), tagBg, tagFg)
                            }
                            SpacerH(8.dp)
                            Text(hd(pack.name), style = Type.hero, color = pack.fg())
                            Text(pack.tagline, style = Type.body, color = Ink.readable(pack.fg().copy(alpha = 0.8f), pack.bg(), 3.2f))
                        }
                    }
                }
            }
            item {
                Column(Modifier.fillMaxWidth().offset(y = (-70).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    PhonePreview(rig)
                    SpacerH(14.dp)
                    Text("Try it! Tap, double-tap, drag & fling them.\nTilt or shake your real phone too.", style = Type.small, color = Ink.soft, textAlign = TextAlign.Center)
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp).offset(y = (-56).dp)) {
                    SectionTitle("How big?", sub = "Live in the preview above, and on your phone")
                    SpacerH(10.dp)
                    SizePicker(settings.scale) { v -> Store.update { it.copy(scale = v) } }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp).offset(y = (-50).dp)) {
                    SectionTitle("Make something happen", sub = "Every reaction they do on your real phone")
                    SpacerH(12.dp)
                    EventSimulator(rig)
                }
            }
            item {
                SectionTitle("Meet the gang", Modifier.padding(horizontal = 18.dp).offset(y = (-24).dp))
                LazyRow(
                    Modifier.offset(y = (-12).dp),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(pack.members, key = { _, m -> m.id }) { i, m -> MemberCard(pack, m, i) }
                }
            }
            item {
                SectionTitle(
                    "Moves", Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp),
                    sub = "Switch off anything you don't want them doing",
                )
                SpacerH(10.dp)
                LazyRow(contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(MOVES, key = { _, mv -> mv.act.name }) { i, mv ->
                        MoveCard(pack, pack.members[i % pack.members.size], mv, enabled = mv.act !in settings.disabled) { on ->
                            Store.update { s -> s.copy(disabled = if (on) s.disabled - mv.act else s.disabled + mv.act) }
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(18.dp)) {
                    SectionTitle("Where they live", sub = "You can move anyone around in My squad")
                    SpacerH(10.dp)
                    for (m in pack.members) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp).themedEdge(Shapes.r(18)).clip(Shapes.r(18)).background(Ink.card).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(m.spot.emoji, style = Type.h2)
                            SpacerW(12.dp)
                            Column(Modifier.weight(1f)) {
                                Text(m.name, style = Type.h3, color = Ink.ink)
                                Text(m.spot.blurb, style = Type.small, color = Ink.soft)
                            }
                            Tag(m.personality.label, pack.tint().copy(alpha = 0.35f), Ink.ink)
                        }
                    }
                }
            }
        }

        // the big CTA
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Ink.cream.copy(alpha = 0f), Ink.cream, Ink.cream)))
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = 14.dp),
        ) {
            ToyButton(
                if (wearing) "Wearing it ✓  Tap to replay" else "Wear this pack",
                Modifier.fillMaxWidth(),
                color = if (wearing) Ink.strong else Ink.accent,
                textColor = if (wearing) Ink.onStrong else Ink.onAccent,
                leading = if (wearing) null else "✨",
            ) {
                Store.wearPack(pack.id)
                confetti = System.nanoTime()
                rig.engine.pets.forEach { p -> rig.engine.confetti(p); p.setAct(app.thematic.engine.Act.CELEBRATE, 2f) }
                co.launch {
                    delay(900)
                    startHost(ctx) { nav.navigate("setup") }
                }
            }
        }
        ConfettiBurst(confetti, Modifier.fillMaxSize())
    }
}

/** Starts whichever overlay host we're allowed to use, or asks for setup. */
fun startHost(ctx: Context, needSetup: () -> Unit) {
    when {
        ThematicAccessibilityService.instance != null || ThematicAccessibilityService.isEnabled(ctx) ->
            Toast.makeText(ctx, "They're moving in! Go to your home screen to see them 🐾", Toast.LENGTH_LONG).show()
        android.provider.Settings.canDrawOverlays(ctx) -> { OverlayService.start(ctx); Toast.makeText(ctx, "They're on your screen 🐾", Toast.LENGTH_SHORT).show() }
        else -> needSetup()
    }
}

fun lerpColor(a: Int, b: Int, t: Float): Int {
    val ca = Color(a); val cb = Color(b)
    val c = lerp(ca, cb, t)
    return android.graphics.Color.argb((c.alpha * 255).toInt(), (c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
}

@Composable
private fun MemberCard(pack: Pack, m: Member, i: Int) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("member-${m.id}", listOf(m), 60f)
    Column(
        Modifier.width(190.dp).themedEdge(Shapes.r(26)).clip(Shapes.r(26)).background(Ink.card).border(if (Ink.hard) 0.dp else 1.5.dp, Ink.line, Shapes.r(26)),
    ) {
        Box(Modifier.fillMaxWidth().height(130.dp).background(pack.tint().copy(alpha = 0.32f))) {
            EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 62f, sz.height - 16f * density) })
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { Tag("${m.spot.emoji} ${m.spot.label}", if (Ink.dark) Ink.card else Color.White, Ink.ink) }
        }
        Column(Modifier.padding(14.dp)) {
            Text(hd(m.name), style = Type.h2, color = Ink.ink)
            Text(m.personality.label, style = Type.tiny, color = Ink.readable(Color(pack.glow), Ink.card))
            SpacerH(6.dp)
            Text(m.bio, style = Type.small, color = Ink.soft, minLines = 3, maxLines = 4)
        }
    }
}

@Composable
private fun MoveCard(pack: Pack, m: Member, mv: Move, enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("move-${pack.id}-${mv.act}", listOf(m), 52f)
    LaunchedEffect(engine) { engine.demo = Engine.Demo(mv.act, mv.prop, mv.text, mv.tint) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(enabled) { pop.snapTo(0.9f); pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 400f)) }
    Column(
        Modifier
            .width(158.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value; alpha = if (enabled) 1f else 0.55f }
            .themedEdge(Shapes.r(24))
            .clip(Shapes.r(24))
            .background(Ink.card)
            .border(if (Ink.hard) 0.dp else 1.5.dp, Ink.line, Shapes.r(24)),
    ) {
        Box(Modifier.fillMaxWidth().height(118.dp).background(pack.tint().copy(alpha = 0.26f))) {
            EngineView(engine, Modifier.fillMaxSize(), running = enabled, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 52f, sz.height - 14f * density) })
            Text(mv.emoji, style = Type.h3, modifier = Modifier.padding(10.dp))
        }
        Column(Modifier.padding(12.dp)) {
            Text(mv.title, style = Type.h3, color = Ink.ink, maxLines = 1)
            Text(mv.trigger, style = Type.small, color = Ink.soft, minLines = 2, maxLines = 2)
            SpacerH(8.dp)
            if (mv.canDisable) Toggle(enabled) { onToggle(it) } else Tag("always on", Ink.cream, Ink.soft)
        }
    }
}

/** The pack's card colour in the current theme. */
fun Pack.bg(): Color = Ink.pack(Color(color))

/** Text on [bg]. */
fun Pack.fg(): Color = if (Ink.dark) Ink.ink else Color(ink)

/** A light-friendly accent for a pack (dark packs use their glow colour instead). */
fun Pack.tint(): Color {
    val c = Color(color)
    val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return if (lum < 0.35f) Color(glow) else c
}
