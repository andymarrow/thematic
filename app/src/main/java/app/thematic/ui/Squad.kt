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
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
import app.thematic.system.KeepOn
import app.thematic.system.OverlayService

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
fun SquadScreen(onBrowse: () -> Unit) {
    val settings by Store.settings.collectAsState()
    val running by Store.serviceRunning.collectAsState()
    val mode by Store.overlayMode.collectAsState()
    val ctx = LocalContext.current
    val nav = LocalNav.current
    var perms by remember { mutableStateOf(permState(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { perms = permState(ctx) }
    var picking by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Column(Modifier.padding(top = 18.dp)) {
                Text(hd("My squad"), style = Type.hero, color = Ink.ink)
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
                Modifier.fillMaxWidth().themedEdge(Shapes.r(26), emphasis = settings.live).clip(Shapes.r(26)).background(if (settings.live) Ink.strong else Ink.card)
                    .border(2.dp, if (settings.live) Ink.strong else Ink.line, Shapes.r(26)).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (settings.live) "Out on your phone" else "Hiding in the app", style = Type.h3, color = if (settings.live) Ink.onStrong else Ink.ink)
                    val sub = when {
                        !settings.live -> "Flip the switch to let them out"
                        mode == "accessibility" -> "Full mode · sitting on real icons"
                        mode == "overlay" -> "Backup mode · turn on Accessibility for the full magic"
                        else -> "Waiting for permission…"
                    }
                    Text(sub, style = Type.small, color = if (settings.live) Ink.onStrongAccent else Ink.soft)
                }
                Toggle(settings.live, Ink.mint) { on ->
                    Store.update { it.copy(live = on) }
                    if (on) startHost(ctx) { nav.navigate("setup") } else OverlayService.stop(ctx)
                }
            }
            if (!perms.a11y && settings.a11yWanted) {
                SpacerH(10.dp)
                SwitchedOffCard()
            } else if (!perms.a11y) {
                SpacerH(10.dp)
                Row(
                    Modifier.fillMaxWidth().clip(Shapes.r(20)).background(Ink.accent.copy(alpha = 0.12f)).squishy { nav.navigate("setup") }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🔑", style = Type.h3); SpacerW(10.dp)
                    Text("Turn on Accessibility so they can find your battery, clock & app icons", style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f))
                    Text("→", style = Type.h3, color = Ink.accent)
                }
            }
            SpacerH(22.dp)
            SectionTitle("The gang", sub = "Tap a spot to move them · up to 6 friends")
            SpacerH(10.dp)
        }
        // a live phone that stays in view while you move people around
        stickyHeader(key = "strip") { SquadStrip(settings) }
        items(settings.squad, key = { it.memberId }) { slot ->
            val m = slot.member ?: return@items
            SlotCard(m, slot)
            SpacerH(10.dp)
        }
        item {
            if (settings.squad.size < 6) {
                Box(
                    Modifier.fillMaxWidth().height(64.dp).clip(Shapes.r(22)).border(2.dp, Ink.faint, Shapes.r(22)).squishy { picking = true },
                    contentAlignment = Alignment.Center,
                ) { Text("＋  Add a friend from any pack", style = Type.h3, color = Ink.soft) }
            }
        }
        // ends the live strip's stickiness: settings below get the whole screen
        stickyHeader(key = "unstick") { SpacerH(0.dp) }
        item {
            SpacerH(24.dp)
            SizeCard(settings)
            SpacerH(16.dp)
            TestCard(running)
            SpacerH(16.dp)
            // everything else lives in Settings now: one place for the app's look, behaviour and permissions
            Row(
                Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).squishy { Store.openTab.value = 3 }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⚙️", style = Type.h2); SpacerW(12.dp)
                Column(Modifier.weight(1f)) {
                    Text("More in Settings", style = Type.h3, color = Ink.ink)
                    Text("App look, free roam, inside apps, outfits, permissions", style = Type.small, color = Ink.soft)
                }
                Text("→", style = Type.h3, color = Ink.accent)
            }
        }
    }
    if (picking) MemberPicker(onDismiss = { picking = false })
}

/** The whole squad on a little live phone: change a spot below and watch them hop over. */
@Composable
private fun SquadStrip(settings: Settings) {
    val squad = settings.squad.mapNotNull { s -> s.member?.let { it to s.spot } }
    val rig = rememberPreviewRig(
        "squad-strip", squad,
        if (Ink.dark) 0xFF2A3350.toInt() else 0xFFFFD6E8.toInt(),
        if (Ink.dark) 0xFF141A2A.toInt() else 0xFFB8C6FF.toInt(),
    )
    rig.mock.strip = true
    androidx.compose.runtime.SideEffect { rig.engine.config = rig.engine.config.copy(scale = settings.scale) }
    Column(Modifier.fillMaxWidth().background(Ink.cream).padding(bottom = 10.dp)) {
        Box(
            Modifier.fillMaxWidth().height(200.dp).themedEdge(Shapes.r(30), emphasis = true).clip(Shapes.r(30))
                .background(Color(0xFF1C1726)).padding(5.dp),
        ) {
            EngineView(
                rig.engine,
                Modifier.fillMaxSize().clip(Shapes.r(26)),
                maxFps = 60,
                onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
                background = {
                    val e = rig.engine
                    drawIntoCanvas { rig.mock.draw(it.nativeCanvas, e.battery, e.charging, e.connected, e.night, e.airplane) }
                },
            )
        }
        Text("Live preview · tap a spot below and watch them move", style = Type.tiny, color = Ink.soft, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
    }
}

/** One tap copies what the overlay saw and did, so a glitch can be reported instead of described. */
@Composable
internal fun DebugCard(mode: String?) {
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("Something look off?", style = Type.h3, color = Ink.ink)
        Text("Copy a short report of what the characters saw on your phone and paste it to us. It stays on your phone until you paste it.", style = Type.small, color = Ink.soft)
        SpacerH(12.dp)
        Chip(if (copied) "✓ Copied" else "📋 Copy debug report", copied, color = Ink.accent) {
            val p = DeviceProfile.get(ctx)
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val header = "Thematic ${info.versionName} · ${p.prettyName} · ${p.skinLabel} · Android ${p.androidVersion} · mode=${mode ?: "off"} · " +
                "status bar ${p.statusBarDp}dp · cutout ${p.cutoutShape.label}"
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Thematic debug report", app.thematic.core.Diag.report(header)))
            copied = true
        }
    }
}

@Composable
private fun EmptySquad(onBrowse: () -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("empty", listOf(Packs.byId("midnight")!!.members[1]), 80f)
    androidx.compose.runtime.LaunchedEffect(engine) { engine.demo = app.thematic.engine.Engine.Demo(app.thematic.engine.Act.SLEEP) }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(30)).clip(Shapes.r(30)).background(Ink.card).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        EngineView(engine, Modifier.fillMaxWidth().height(160.dp), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 80f, sz.height - 20f * density) })
        Text(hd("No one lives here yet"), style = Type.h2, color = Ink.ink)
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
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).border(if (Ink.hard) 0.dp else 1.5.dp, Ink.line, Shapes.r(24)).animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(92.dp).background(pack.tint().copy(alpha = if (Ink.dark) 0.18f else 0.35f))) {
                EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 12f * density) })
            }
            Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                Text(m.name, style = Type.h2, color = Ink.ink)
                Text("${pack.name} · ${m.personality.label}", style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.padding(end = 12.dp).size(34.dp).clip(Shapes.pill).background(Ink.cream).squishy {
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
internal fun SizeCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("Size", style = Type.h3, color = Ink.ink)
        Text("Small keeps them out of the way. Bigger is easier to poke.", style = Type.small, color = Ink.soft)
        SpacerH(12.dp)
        SizePicker(s.scale) { v -> Store.update { it.copy(scale = v) } }
    }
}

@Composable
internal fun InAppsCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("When you open an app", style = Type.h3, color = Ink.ink)
        Text("Your home screen is theirs. Inside apps, you decide.", style = Type.small, color = Ink.soft)
        SpacerH(12.dp)
        InAppsPicker(s.inApps) { v -> Store.update { it.copy(inApps = v) } }
    }
}

@Composable
internal fun LookCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("App look", style = Type.h3, color = Ink.ink)
        Text("Changes this app's style. Your characters stay the same.", style = Type.small, color = Ink.soft)
        SpacerH(12.dp)
        ThemeStrip(s.theme) { id -> Store.update { it.copy(theme = id, themePicked = true) } }
    }
}

@Composable
internal fun BehaviourCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        ToggleRow("📱", "Sit on my app icons", s.onAppIcons) { v -> Store.update { it.copy(onAppIcons = v) } }
        ToggleRow("💌", "React to notifications", s.reactNotifications) { v -> Store.update { it.copy(reactNotifications = v) } }
        ToggleRow("📳", "Shake to scatter them", s.shakeToScatter) { v -> Store.update { it.copy(shakeToScatter = v) } }
        ToggleRow("🎢", "Tilt physics", s.tiltPhysics) { v -> Store.update { it.copy(tiltPhysics = v) } }
        ToggleRow("🌙", "Sleepy at night", s.nightMode) { v -> Store.update { it.copy(nightMode = v) } }
        ToggleRow("⏳", "Doomscroll nudges", s.doomscrollNudge) { v -> Store.update { it.copy(doomscrollNudge = v) } }
        ToggleRow("🔋", "Battery saver (calmer animations)", s.batterySaver) { v -> Store.update { it.copy(batterySaver = v) } }
    }
}

/** Accessibility was on and the phone switched it off (usually: Thematic was swiped out of Recents). */
@Composable
internal fun SwitchedOffCard() {
    val ctx = LocalContext.current
    val profile = remember { DeviceProfile.get(ctx) }
    fun go(i: android.content.Intent) = try { ctx.startActivity(i) } catch (_: Throwable) {}
    Column(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.sun.copy(alpha = if (Ink.dark) 0.16f else 0.42f))
            .border(2.dp, Ink.sun, Shapes.r(22)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SwitchGlyph(on = false, Modifier.size(width = 46.dp, height = 28.dp)); SpacerW(12.dp)
            Column(Modifier.weight(1f)) {
                Text("Accessibility got switched off", style = Type.h3, color = Ink.ink)
                Text(
                    if (profile.killsOnSwipe) "Your phone does this when Thematic is swiped away. Turn it back on once and it'll stay on from now on."
                    else "Your phone switched it off, so they've lost track of your icons. Turn it back on and they'll find them again.",
                    style = Type.small, color = Ink.soft,
                )
            }
        }
        SpacerH(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToyButton("Turn it back on", Modifier.weight(1f), leading = "↩") { go(KeepOn.settingsIntent(ctx)) }
            SpacerW(10.dp)
            Box(Modifier.clip(Shapes.pill).squishy { KeepOn.forget() }.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("I did it", style = Type.small, color = Ink.soft)
            }
        }
        if (profile.killsOnSwipe) {
            SpacerH(10.dp)
            Text("So it never happens again", style = Type.small, color = Ink.ink)
            for (t in DeviceProfile.keepAliveSteps(profile.skin, KeepOn.hidesFromRecents(ctx))) Text("• $t", style = Type.tiny, color = Ink.ink, modifier = Modifier.padding(top = 3.dp))
            SpacerH(6.dp)
            Box(Modifier.clip(Shapes.pill).background(Ink.card).squishy { go(KeepOn.appInfoIntent(ctx)) }.padding(horizontal = 12.dp, vertical = 7.dp)) {
                Text("Open Thematic's app info", style = Type.tiny, color = Ink.ink)
            }
        }
    }
}

@Composable
internal fun ToggleRow(emoji: String, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, style = Type.body); SpacerW(10.dp)
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Toggle(on, Ink.mint, onChange)
    }
}

@Composable
private fun TestCard(running: Boolean) {
    val ctx = LocalContext.current
    val live by Store.settings.collectAsState()
    var nudge by remember { mutableStateOf(false) }
    // inside the app everyone hides, so a poke waits and plays out on the home screen: take them there
    fun poke(action: (app.thematic.system.Stage) -> Unit) {
        if (!running || !live.live) { nudge = true; return }
        Bridge.poke(action)
        try {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Throwable) {}
    }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.sky.copy(alpha = if (Ink.dark) 0.14f else 0.35f)).padding(18.dp)) {
        Text("Poke the real ones", style = Type.h3, color = Ink.ink)
        Text(
            when {
                nudge -> "Let them out first: flip the switch at the top of this page."
                running && live.live -> "Tap one and we'll pop to your home screen so you can watch them react."
                else -> "Let your squad out first, then try these."
            },
            style = Type.small, color = if (nudge) Ink.accent else Ink.soft,
        )
        SpacerH(10.dp)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tests = listOf<Pair<String, (app.thematic.system.Stage) -> Unit>>(
                "💌 Message" to { it.event(PhoneEvent.Notification("com.whatsapp", "WhatsApp", AppCategory.MESSAGING)) },
                "🔌 Charge" to { it.event(PhoneEvent.PowerConnected) },
                "📳 Shake" to { it.event(PhoneEvent.Shake) },
                "🍪 Snack" to { Bridge.feedAll() },
                "⏰ Chime" to { it.event(PhoneEvent.Hour(12)) },
                "👋 Hi" to { it.event(PhoneEvent.Unlocked) },
            )
            items(tests) { (label, f) -> Chip(label, false) { poke(f) } }
        }
    }
}

@Composable
internal fun CalibrateCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("Fine-tune positions", style = Type.h3, color = Ink.ink)
        Text("If a character floats a little off its icon on your phone, nudge it here. Changes show up live.", style = Type.small, color = Ink.soft)
        SpacerH(10.dp)
        Nudge("Status bar ←→", s.calStatusX) { d -> Store.update { it.copy(calStatusX = (it.calStatusX + d).coerceIn(-40f, 40f)) } }
        Nudge("Status bar ↑↓", s.calStatusY) { d -> Store.update { it.copy(calStatusY = (it.calStatusY + d).coerceIn(-30f, 30f)) } }
        Nudge("App icons ↑↓", s.calIconY) { d -> Store.update { it.copy(calIconY = (it.calIconY + d).coerceIn(-40f, 40f)) } }
        if (s.calStatusX != 0f || s.calStatusY != 0f || s.calIconY != 0f) {
            SpacerH(6.dp)
            Text("Reset", style = Type.small, color = Ink.accent, modifier = Modifier.squishy { Store.update { it.copy(calStatusX = 0f, calStatusY = 0f, calIconY = 0f) } })
        }
    }
}

@Composable
internal fun Nudge(label: String, v: Float, onDelta: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(-1f) }, contentAlignment = Alignment.Center) { Text("−", style = Type.h3) }
        Text("${v.toInt()} dp", style = Type.small, color = Ink.soft, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(1f) }, contentAlignment = Alignment.Center) { Text("+", style = Type.h3) }
    }
}

@Composable
internal fun DeviceCard() {
    val ctx = LocalContext.current
    val p = remember { DeviceProfile.get(ctx) }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24), emphasis = true).clip(Shapes.r(24)).background(Ink.strong).padding(18.dp)) {
        Text("Your phone", style = Type.tiny, color = Ink.onStrongAccent)
        Text(hd(p.prettyName), style = Type.h2, color = Ink.onStrong)
        Text("${p.skinLabel} · Android ${p.androidVersion}", style = Type.small, color = Ink.onStrong.copy(alpha = 0.7f))
        SpacerH(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(p.cutoutShape.label, Ink.onStrong.copy(alpha = 0.15f), Ink.onStrong)
            Tag("status bar ${p.statusBarDp}dp", Ink.onStrong.copy(alpha = 0.15f), Ink.onStrong)
            Tag("${p.refreshRate.toInt()}Hz", Ink.onStrong.copy(alpha = 0.15f), Ink.onStrong)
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
            item { Text(hd("Add a friend"), style = Type.h1, color = Ink.ink); SpacerH(8.dp) }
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
        Modifier.width(104.dp).clip(Shapes.r(20)).background(color.copy(alpha = if (inSquad) 0.15f else if (Ink.dark) 0.22f else 0.35f)).squishy(onClick = onClick).padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EngineView(engine, Modifier.fillMaxWidth().height(84.dp), interactive = false, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 8f * density) })
        Text(m.name, style = Type.small, color = Ink.ink)
        Text(if (inSquad) "in squad" else m.spot.emoji + " " + m.spot.label, style = Type.tiny, color = Ink.soft, maxLines = 1)
    }
}
