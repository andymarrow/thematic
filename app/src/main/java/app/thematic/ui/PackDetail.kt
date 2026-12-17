package app.thematic.ui

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import android.content.Context
import android.widget.Toast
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

@Composable
fun PackDetail(packId: String) {
    val pack = Packs.byId(packId) ?: Packs.all.first()
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val settings by Store.settings.collectAsState()
    // who comes along: everyone to begin with (or, for a pack you're wearing, the ones you kept)
    var chosen by androidx.compose.runtime.saveable.rememberSaveable(pack.id) {
        val out = Store.settings.value.squad.map { it.memberId }.filter { id -> pack.members.any { it.id == id } }
        mutableStateOf(if (Store.settings.value.packId == pack.id && out.isNotEmpty()) out else pack.members.map { it.id })
    }
    val coming = pack.members.filter { it.id in chosen }
    val out = settings.squad.map { it.memberId }
    val wearing = settings.packId == pack.id && out.isNotEmpty() && out.toSet() == chosen.toSet()
    // room for them next to whoever is out already, from other packs
    val open = app.thematic.net.Pass.packOpen(pack.id, settings)
    // without the pass a fifth friend asks for it; with it there's simply no room after eight
    val canAdd = !wearing && out.isNotEmpty() && coming.any { it.id !in out } && out.size < Store.SQUAD_MAX
    val rig = rememberPreviewRig(
        "rig-${pack.id}", coming.map { it to it.spot },
        lerpColor(pack.color, 0xFFFFFFFF.toInt(), 0.55f), pack.color,
    )
    var confetti by remember { mutableStateOf<Long?>(null) }
    val co = rememberCoroutineScope()
    // the preview phone shows exactly the size they'll be on your real phone
    androidx.compose.runtime.SideEffect { rig.engine.config = rig.engine.config.copy(scale = settings.scale) }

    // the buttons: wear the pack, or add them to whoever is out already
    val ctas: @Composable () -> Unit = {
        fun moveIn() {
            confetti = System.nanoTime()
            rig.engine.pets.forEach { p -> rig.engine.confetti(p); p.setAct(app.thematic.engine.Act.CELEBRATE, 2f) }
            co.launch {
                delay(900)
                startHost(ctx) { nav.navigate("setup") }
            }
        }
        if (canAdd) {
            Text(
                "＋ Add to my squad",
                style = Type.button, color = Ink.accentText, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.card).border(1.5.dp, Ink.line, Shapes.pill)
                    .squishy {
                        if (Unlock.need(open && out.size < app.thematic.net.Pass.friendsMax)) { Store.addToSquad(coming.map { it.id }); moveIn() }
                    }.padding(vertical = 14.dp).testTag("add-to-squad"),
            )
            SpacerH(10.dp)
        }
        ToyButton(
            when {
                wearing -> "Wearing it ✓  Tap to replay"
                !open -> "Unlock this pack"
                coming.size == pack.members.size -> "Wear this pack"
                coming.size == 1 -> "Wear just ${coming[0].name}"
                else -> "Wear these ${coming.size}"
            },
            Modifier.fillMaxWidth().testTag("wear"),
            color = if (wearing) Ink.strong else Ink.accent,
            textColor = if (wearing) Ink.onStrong else Ink.onAccent,
            leading = if (wearing || !open) null else "✨",
        ) {
            if (wearing || Unlock.need(open && coming.size <= maxOf(app.thematic.net.Pass.friendsMax, 1))) {
                Store.wearPack(pack.id, chosen.toSet())
                moveIn()
            }
        }
    }

    if (wideMac) {
        Box(Modifier.fillMaxSize().background(Ink.cream)) {
            Row(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 24.dp).testTag("pack-page"), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                // the pack's box, and its friends live on a Mac as big as the column
                Column(Modifier.weight(1.4f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    MacPackHead(pack)
                    SpacerH(18.dp)
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) { MacScreenPreview(rig, Modifier, maxWidth, interactive = true) }
                    SpacerH(10.dp)
                    Text("Try it! Click, double-click, drag and throw them.", style = Type.small, color = Ink.soft)
                }
                // who comes, how big, what they do; the buttons stay in view at the bottom
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        Column {
                            SectionTitle("Meet the gang", sub = "Click the tick to choose who comes")
                            SpacerH(12.dp)
                            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                pack.members.forEachIndexed { i, m ->
                                    MemberCard(pack, m, i, picked = m.id in chosen) {
                                        chosen = if (m.id in chosen) (chosen - m.id).ifEmpty { chosen } else pack.members.map { it.id }.filter { it in chosen || it == m.id }
                                    }
                                }
                            }
                        }
                        Column {
                            SectionTitle("How big?", sub = onMac("", "Live in the preview, and on your Mac", "Live in the preview, and on your PC"))
                            SpacerH(10.dp)
                            SizePicker(settings.scale) { v -> Store.update { it.copy(scale = v) } }
                        }
                        Column {
                            SectionTitle("Make something happen", sub = onMac("", "Every reaction they do on your Mac", "Every reaction they do on your PC"))
                            SpacerH(12.dp)
                            EventSimulator(rig)
                        }
                        Column {
                            SectionTitle("Moves", sub = "Switch off anything you don't want them doing")
                            SpacerH(10.dp)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                itemsIndexed(MOVES, key = { _, mv -> mv.act.name }) { i, mv ->
                                    MoveCard(pack, pack.members[i % pack.members.size], mv, enabled = mv.act !in settings.disabled) { on ->
                                        Store.update { st -> st.copy(disabled = if (on) st.disabled - mv.act else st.disabled + mv.act) }
                                    }
                                }
                            }
                        }
                    }
                    SpacerH(16.dp)
                    ctas()
                }
            }
            ConfettiBurst(confetti, Modifier.fillMaxSize())
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Ink.cream)) {
        LazyColumn(Modifier.fillMaxSize().testTag("pack-page"), contentPadding = PaddingValues(bottom = 130.dp)) {
            item {
                Box(Modifier.fillMaxWidth()) {
                    val header = Modifier.fillMaxWidth().height(330.dp)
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
                    Text(onMac("Try it! Tap, double-tap, drag & fling them.\nTilt or shake your real phone too.", "Try it! Tap, double-tap, drag & fling them."), style = Type.small, color = Ink.soft, textAlign = TextAlign.Center)
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp).offset(y = (-56).dp)) {
                    SectionTitle("How big?", sub = onMac("Live in the preview above, and on your phone", "Live in the preview above, and on your Mac", "Live in the preview above, and on your PC"))
                    SpacerH(10.dp)
                    SizePicker(settings.scale) { v -> Store.update { it.copy(scale = v) } }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp).offset(y = (-50).dp)) {
                    SectionTitle("Make something happen", sub = onMac("Every reaction they do on your real phone", "Every reaction they do on your Mac", "Every reaction they do on your PC"))
                    SpacerH(12.dp)
                    EventSimulator(rig)
                }
            }
            item {
                SectionTitle("Meet the gang", Modifier.padding(horizontal = 18.dp).offset(y = (-24).dp), sub = "Tap the tick to choose who comes")
                LazyRow(
                    Modifier.offset(y = (-12).dp).testTag("gang-row"),
                    contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(pack.members, key = { _, m -> m.id }) { i, m ->
                        MemberCard(pack, m, i, picked = m.id in chosen) {
                            // at least one always comes
                            chosen = if (m.id in chosen) (chosen - m.id).ifEmpty { chosen } else pack.members.map { it.id }.filter { it in chosen || it == m.id }
                        }
                    }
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
        ) { ctas() }
        ConfettiBurst(confetti, Modifier.fillMaxSize())
    }
}

/** The pack's box on a Mac: its colour and pattern, number, name and the way back. */
@Composable
private fun MacPackHead(pack: Pack) {
    val nav = LocalNav.current
    val mat = materialOf(Themes.current)
    val density = LocalDensity.current.density
    val pattern = remember(Themes.current, pack.id) { boxColors(mat, Color(pack.color), density, pack.isNew).pattern }
    val no = Packs.all.indexOf(pack) + 1
    Box(Modifier.fillMaxWidth().themedEdge(Shapes.r(30)).clip(Shapes.r(30)).background(pack.bg()).drawBehind { pattern?.let { drawRect(it) } }) {
        Text(
            "%02d".format(no), maxLines = 1,
            modifier = Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 22.dp).clearAndSetSemantics {},
            style = androidx.compose.ui.text.TextStyle(fontFamily = Anton, fontSize = 110.sp, lineHeight = 110.sp, drawStyle = androidx.compose.ui.graphics.drawscope.Stroke(2f * density)),
            color = pack.fg().copy(alpha = 0.14f),
        )
        Row(Modifier.padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).themedEdge(if (Themes.current.pillRound) CircleShape else Shapes.pill).clip(if (Themes.current.pillRound) CircleShape else Shapes.pill)
                    .background(if (Ink.dark) Ink.card else Color.White.copy(alpha = 0.85f)).squishy { nav.popBackStack() },
                contentAlignment = Alignment.Center,
            ) { Text("←", style = Type.h2, color = Ink.ink) }
            SpacerW(18.dp)
            Column {
                val tagBg = if (Ink.dark) Color(pack.color).copy(alpha = 0.22f) else Color.White.copy(alpha = 0.9f)
                val tagFg = if (Ink.dark) Ink.ink else Ink.onPack
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StyleLabel(pack, mat)
                    Tag("NO.%02d · ${pack.members.size} FRIENDS".format(no), tagBg, tagFg)
                }
                SpacerH(6.dp)
                Text(hd(pack.name), style = Type.hero, color = pack.fg())
                Text(pack.tagline, style = Type.body, color = Ink.readable(pack.fg().copy(alpha = 0.8f), pack.bg(), 3.2f))
            }
        }
    }
}

/** Starts whichever overlay host we're allowed to use, or asks for setup. */
fun startHost(ctx: Context, needSetup: () -> Unit) {
    when {
        ThematicAccessibilityService.instance != null || ThematicAccessibilityService.isEnabled(ctx) ->
            Toast.makeText(ctx, onMac("They're moving in! Go to your home screen to see them 🐾", "They're moving in! Look at your desktop 🐾"), Toast.LENGTH_LONG).show()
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
private fun MemberCard(pack: Pack, m: Member, i: Int, picked: Boolean, onPick: () -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("member-${m.id}", listOf(m), 60f)
    Column(
        Modifier.width(190.dp).graphicsLayer { alpha = if (picked) 1f else 0.55f }
            .themedEdge(Shapes.r(26)).clip(Shapes.r(26)).background(Ink.card).border(if (Ink.hard) 0.dp else 1.5.dp, Ink.line, Shapes.r(26)),
    ) {
        Box(Modifier.fillMaxWidth().height(130.dp).background(pack.tint().copy(alpha = 0.32f))) {
            EngineView(engine, Modifier.fillMaxSize(), rest = true, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 62f, sz.height - 16f * density) })
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp)) { Tag("${m.spot.emoji} ${m.spot.label}", if (Ink.dark) Ink.card else Color.White, Ink.ink) }
            // comes along, or stays behind
            Box(
                Modifier.align(Alignment.TopStart).padding(8.dp).size(34.dp).clip(CircleShape)
                    .background(if (picked) Ink.ink else if (Ink.dark) Ink.card else Color.White)
                    .border(2.dp, Ink.ink, CircleShape)
                    .squishy(onClick = onPick)
                    .semantics { contentDescription = if (picked) "${m.name} is coming" else "${m.name} is staying" }
                    .testTag("pick-${m.id}"),
                contentAlignment = Alignment.Center,
            ) { if (picked) Text("✓", style = Type.small, color = Ink.onInk) }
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
            EngineView(engine, Modifier.fillMaxSize(), running = enabled, rest = true, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 52f, sz.height - 14f * density) })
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
