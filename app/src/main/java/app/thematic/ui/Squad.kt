package app.thematic.ui

import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.DeviceProfile
import app.thematic.core.Settings
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.AppCategory
import app.thematic.engine.PhoneEvent
import app.thematic.system.Bridge
import app.thematic.system.OverlayService

@Composable
fun SquadScreen(onBrowse: () -> Unit) {
    val settings by Store.settings.collectAsState()
    val running by Store.serviceRunning.collectAsState()
    val mode by Store.overlayMode.collectAsState()
    val ctx = LocalContext.current
    val nav = LocalNav.current
    var perms by remember { mutableStateOf(permState(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = permState(ctx) }
    var picking by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Column(Modifier.statusBarsPadding().padding(top = 18.dp)) {
                Text("My squad", style = Type.hero, color = Ink.ink)
                Text("Who lives where, how big they are and what they're allowed to do.", style = Type.body, color = Ink.soft)
                SpacerH(16.dp)
            }
        }
        if (settings.squad.isEmpty()) {
            item { EmptySquad(onBrowse) }
            return@LazyColumn
        }
        item {
            // live switch
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(if (settings.live) Ink.ink else Ink.card)
                    .border(2.dp, if (settings.live) Ink.ink else Ink.line, RoundedCornerShape(26.dp)).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (settings.live) "Out on your phone" else "Hiding in the app", style = Type.h3, color = if (settings.live) Color.White else Ink.ink)
                    val sub = when {
                        !settings.live -> "Flip the switch to let them out"
                        mode == "accessibility" -> "Full mode · sitting on real icons"
                        mode == "overlay" -> "Backup mode · turn on Accessibility for the full magic"
                        else -> "Waiting for permission…"
                    }
                    Text(sub, style = Type.small, color = if (settings.live) Ink.sun else Ink.soft)
                }
                Toggle(settings.live, Ink.mint) { on ->
                    Store.update { it.copy(live = on) }
                    if (on) startHost(ctx) { nav.navigate("setup") } else OverlayService.stop(ctx)
                }
            }
            if (!perms.a11y) {
                SpacerH(10.dp)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Ink.berry.copy(alpha = 0.12f)).squishy { nav.navigate("setup") }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🧚", style = Type.h3); SpacerW(10.dp)
                    Text("Turn on Accessibility so they can find your battery, clock & app icons", style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f))
                    Text("→", style = Type.h3, color = Ink.berry)
                }
            }
            SpacerH(22.dp)
            SectionTitle("The gang", sub = "Tap a spot to move them · up to 6 friends")
            SpacerH(10.dp)
        }
        items(settings.squad, key = { it.memberId }) { slot ->
            val m = slot.member ?: return@items
            SlotCard(m, slot)
            SpacerH(10.dp)
        }
        item {
            if (settings.squad.size < 6) {
                Box(
                    Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(22.dp)).border(2.dp, Ink.faint, RoundedCornerShape(22.dp)).squishy { picking = true },
                    contentAlignment = Alignment.Center,
                ) { Text("＋  Add a friend from any pack", style = Type.h3, color = Ink.soft) }
            }
            SpacerH(24.dp)
            SizeCard(settings)
            SpacerH(16.dp)
            BehaviourCard(settings)
            SpacerH(16.dp)
            TestCard(running)
            SpacerH(16.dp)
            CalibrateCard(settings)
            SpacerH(16.dp)
            DeviceCard()
        }
    }
    if (picking) MemberPicker(onDismiss = { picking = false })
}

@Composable
private fun EmptySquad(onBrowse: () -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("empty", listOf(Packs.byId("midnight")!!.members[1]), 80f)
    androidx.compose.runtime.LaunchedEffect(engine) { engine.demo = app.thematic.engine.Engine.Demo(app.thematic.engine.Act.SLEEP) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Ink.card).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EngineView(engine, Modifier.fillMaxWidth().height(160.dp), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 80f, sz.height - 20f * density) })
        Text("No one lives here yet", style = Type.h2, color = Ink.ink)
        Text("Pick a pack and they'll move right in.", style = Type.body, color = Ink.soft)
        SpacerH(16.dp)
        ToyButton("Browse packs", Modifier.fillMaxWidth(), leading = "🎨", onClick = onBrowse)
    }
}

@Composable
private fun SlotCard(m: Member, slot: SquadSlot) {
    val density = LocalDensity.current.density
    val pack = Packs.all.first { p -> p.members.any { it.id == m.id } }
    val engine = rememberPinnedEngine("slot-${m.id}", listOf(m), 46f)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.card).border(1.5.dp, Ink.line, RoundedCornerShape(24.dp)).animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(92.dp).background(pack.tint().copy(alpha = 0.35f))) {
                EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 12f * density) })
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(m.name, style = Type.h2, color = Ink.ink)
                Text("${pack.name} · ${m.personality.label}", style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.padding(end = 12.dp).size(34.dp).clip(CircleShape).background(Ink.cream).squishy {
                    Store.update { s -> s.copy(squad = s.squad.filter { it.memberId != m.id }) }
                },
                contentAlignment = Alignment.Center,
            ) { Text("✕", style = Type.small, color = Ink.soft) }
        }
        LazyRow(contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(Spot.entries) { sp ->
                Chip("${sp.emoji} ${sp.label}", slot.spot == sp, color = Color(pack.glow)) {
                    Store.update { s -> s.copy(squad = s.squad.map { if (it.memberId == m.id) it.copy(spot = sp) else it }) }
                }
            }
        }
    }
}

@Composable
private fun SizeCard(s: Settings) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.card).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Size", style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
            Text(when { s.scale < 0.85f -> "teeny"; s.scale < 1.1f -> "just right"; s.scale < 1.3f -> "chonky"; else -> "MEGA" }, style = Type.small, color = Ink.berry)
        }
        Slider(
            value = s.scale, onValueChange = { v -> Store.update { it.copy(scale = v) } }, valueRange = 0.7f..1.5f,
            colors = SliderDefaults.colors(thumbColor = Ink.berry, activeTrackColor = Ink.berry, inactiveTrackColor = Ink.line),
        )
    }
}

@Composable
private fun BehaviourCard(s: Settings) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.card).padding(18.dp)) {
        Text("Behaviour", style = Type.h3, color = Ink.ink)
        SpacerH(8.dp)
        ToggleRow("📱", "Sit on my app icons", s.onAppIcons) { v -> Store.update { it.copy(onAppIcons = v) } }
        ToggleRow("🚪", "Follow me into apps", s.insideApps) { v -> Store.update { it.copy(insideApps = v) } }
        ToggleRow("💌", "React to notifications", s.reactNotifications) { v -> Store.update { it.copy(reactNotifications = v) } }
        ToggleRow("📳", "Shake to scatter them", s.shakeToScatter) { v -> Store.update { it.copy(shakeToScatter = v) } }
        ToggleRow("🎢", "Tilt physics", s.tiltPhysics) { v -> Store.update { it.copy(tiltPhysics = v) } }
        ToggleRow("🌙", "Sleepy at night", s.nightMode) { v -> Store.update { it.copy(nightMode = v) } }
        ToggleRow("⏳", "Doomscroll nudges", s.doomscrollNudge) { v -> Store.update { it.copy(doomscrollNudge = v) } }
        ToggleRow("🎬", "Hide during fullscreen video", s.hideInFullscreen) { v -> Store.update { it.copy(hideInFullscreen = v) } }
        ToggleRow("🔒", "Hide on the lock screen", s.hideOnLockScreen) { v -> Store.update { it.copy(hideOnLockScreen = v) } }
        ToggleRow("🔋", "Battery saver (calmer animations)", s.batterySaver) { v -> Store.update { it.copy(batterySaver = v) } }
    }
}

@Composable
private fun ToggleRow(emoji: String, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, style = Type.body); SpacerW(10.dp)
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Toggle(on, Ink.mint, onChange)
    }
}

@Composable
private fun TestCard(running: Boolean) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.sky.copy(alpha = 0.35f)).padding(18.dp)) {
        Text("Poke the real ones", style = Type.h3, color = Ink.ink)
        Text(if (running) "Sends a pretend event to the characters on your phone. Go home to watch." else "Start your squad first, then try these.", style = Type.small, color = Ink.soft)
        SpacerH(10.dp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tests = listOf(
                "💌 Notification" to { Bridge.send(PhoneEvent.Notification("com.whatsapp", "WhatsApp", AppCategory.MESSAGING)) },
                "🔌 Charge" to { Bridge.send(PhoneEvent.PowerConnected) },
                "📳 Shake" to { Bridge.send(PhoneEvent.Shake) },
                "🍪 Feed" to { Bridge.feedAll() },
                "⏰ Chime" to { Bridge.send(PhoneEvent.Hour(12)) },
                "👋 Hi" to { Bridge.send(PhoneEvent.Unlocked) },
            )
            items(tests) { (label, f) -> Chip(label, false) { f() } }
        }
    }
}

@Composable
private fun CalibrateCard(s: Settings) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.card).padding(18.dp)) {
        Text("Fine-tune positions", style = Type.h3, color = Ink.ink)
        Text("If a character floats a little off its icon on your phone, nudge it here. Changes show up live.", style = Type.small, color = Ink.soft)
        SpacerH(10.dp)
        Nudge("Status bar ←→", s.calStatusX) { d -> Store.update { it.copy(calStatusX = (it.calStatusX + d).coerceIn(-40f, 40f)) } }
        Nudge("Status bar ↑↓", s.calStatusY) { d -> Store.update { it.copy(calStatusY = (it.calStatusY + d).coerceIn(-30f, 30f)) } }
        Nudge("App icons ↑↓", s.calIconY) { d -> Store.update { it.copy(calIconY = (it.calIconY + d).coerceIn(-40f, 40f)) } }
        if (s.calStatusX != 0f || s.calStatusY != 0f || s.calIconY != 0f) {
            SpacerH(6.dp)
            Text("Reset", style = Type.small, color = Ink.berry, modifier = Modifier.squishy { Store.update { it.copy(calStatusX = 0f, calStatusY = 0f, calIconY = 0f) } })
        }
    }
}

@Composable
private fun Nudge(label: String, v: Float, onDelta: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(-1f) }, contentAlignment = Alignment.Center) { Text("−", style = Type.h3) }
        Text("${v.toInt()} dp", style = Type.small, color = Ink.soft, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(1f) }, contentAlignment = Alignment.Center) { Text("+", style = Type.h3) }
    }
}

@Composable
private fun DeviceCard() {
    val ctx = LocalContext.current
    val p = remember { DeviceProfile.get(ctx) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Ink.ink).padding(18.dp)) {
        Text("Your phone", style = Type.tiny, color = Ink.sun)
        Text(p.prettyName, style = Type.h2, color = Color.White)
        Text("${p.skinLabel} · Android ${p.androidVersion}", style = Type.small, color = Color.White.copy(alpha = 0.7f))
        SpacerH(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(p.cutoutShape.label, Color.White.copy(alpha = 0.15f), Color.White)
            Tag("status bar ${p.statusBarDp}dp", Color.White.copy(alpha = 0.15f), Color.White)
            Tag("${p.refreshRate.toInt()}Hz", Color.White.copy(alpha = 0.15f), Color.White)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MemberPicker(onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val settings by Store.settings.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = Ink.cream) {
        LazyColumn(contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 40.dp)) {
            item { Text("Add a friend", style = Type.h1, color = Ink.ink); SpacerH(8.dp) }
            for (pack in Packs.all) {
                item(key = pack.id) {
                    Text(pack.name, style = Type.h3, color = Ink.soft, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pack.members, key = { it.id }) { m ->
                            val inSquad = settings.squad.any { it.memberId == m.id }
                            PickTile(m, pack.tint(), inSquad) {
                                if (!inSquad && settings.squad.size < 6) {
                                    Store.update { s -> s.copy(squad = s.squad + SquadSlot(m.id, m.spot), live = true) }
                                    onDismiss()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickTile(m: Member, color: Color, inSquad: Boolean, onClick: () -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("pick-${m.id}", listOf(m), 46f)
    Column(
        Modifier.width(104.dp).clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = if (inSquad) 0.15f else 0.35f)).squishy(onClick = onClick).padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EngineView(engine, Modifier.fillMaxWidth().height(84.dp), interactive = false, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 8f * density) })
        Text(m.name, style = Type.small, color = Ink.ink)
        Text(if (inSquad) "in squad" else m.spot.emoji + " " + m.spot.label, style = Type.tiny, color = Ink.soft, maxLines = 1)
    }
}
