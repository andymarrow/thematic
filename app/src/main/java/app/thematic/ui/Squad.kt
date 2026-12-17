package app.thematic.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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

    if (wideMac) {
        MacSquad(settings, running, mode, perms.a11y, onBrowse) { if (Unlock.need(settings.squad.size < app.thematic.net.Pass.friendsMax)) picking = true }
        if (picking) MemberPicker(onDismiss = { picking = false })
        return
    }

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().testTag("squad-page"), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Column(Modifier.padding(top = 18.dp)) {
                Text(hd("My squad"), style = Type.hero, color = Ink.ink)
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
                    .border(2.dp, if (settings.live) Ink.strong else Ink.line, Shapes.r(26))
                    .togglesWith(settings.live) { on -> flipLive(ctx, on) { nav.navigate("setup") } }.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (settings.live) onMac("Out on your phone", "Out on your Mac", "Out on your PC") else "Hiding in the app", style = Type.h3, color = if (settings.live) Ink.onStrong else Ink.ink)
                    val sub = when {
                        !settings.live -> "Flip the switch to let them out"
                        mode == "accessibility" -> onMac("Full mode · sitting on real icons", "On your Dock, menu bar and windows", "On your taskbar and windows")
                        mode == "overlay" -> onMac("Backup mode · turn on Accessibility for the full magic", "On your windows · turn on Accessibility for the Dock and menu bar")
                        else -> "Waiting for permission…"
                    }
                    Text(sub, style = Type.small, color = if (settings.live) Ink.onStrongAccent else Ink.soft)
                }
                Toggle(settings.live, Ink.mint, interactive = false) { on -> flipLive(ctx, on) { nav.navigate("setup") } }
            }
            if (!perms.a11y && settings.a11yWanted && !IS_DESKTOP) {
                SpacerH(10.dp)
                SwitchedOffCard()
            } else if (!perms.a11y) {
                SpacerH(10.dp)
                Row(
                    Modifier.fillMaxWidth().clip(Shapes.r(20)).background(Ink.accent.copy(alpha = 0.12f)).squishy { nav.navigate("setup") }.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("🔑", style = Type.h3); SpacerW(10.dp)
                    Text(onMac("Turn on Accessibility so they can find your battery, clock & app icons", "Turn on Accessibility so they can find your Dock, menu bar and clock"), style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f))
                    Text("→", style = Type.h3, color = Ink.accent)
                }
            }
            SpacerH(22.dp)
            SectionTitle("The gang", sub = "Up to ${app.thematic.net.Pass.friendsMax} friends")
            SpacerH(10.dp)
            if (settings.atHome == app.thematic.engine.AtHome.FREE) {
                FreeRoamNote()
                SpacerH(10.dp)
            }
        }
        // a live phone that stays in view while you move people around
        stickyHeader(key = "strip") { SquadStrip(settings) }
        items(settings.squad, key = { it.memberId }) { slot ->
            val m = slot.member ?: return@items
            SlotCard(m, slot, settings.squad)
            SpacerH(10.dp)
        }
        item {
            if (settings.squad.size < Store.SQUAD_MAX) {
                Box(
                    Modifier.fillMaxWidth().height(64.dp).clip(Shapes.r(22)).border(2.dp, Ink.faint, Shapes.r(22))
                        .squishy { if (Unlock.need(settings.squad.size < app.thematic.net.Pass.friendsMax)) picking = true }.testTag("add-friend"),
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
                Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).squishy { Store.openTab.value = "settings" }.padding(18.dp),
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

/**
 * My squad on a Mac's wide window: the whole desk, live and big, on the left (it stays put); the gang on the
 * right, scrolling on its own.
 */
@Composable
private fun MacSquad(settings: Settings, running: Boolean, mode: String?, a11y: Boolean, onBrowse: () -> Unit, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNav.current
    WidePage("My squad", scroll = false, actions = {
        Row(
            Modifier.width(420.dp).themedEdge(Shapes.r(22), emphasis = settings.live).clip(Shapes.r(22))
                .background(if (settings.live) Ink.strong else Ink.card).border(2.dp, if (settings.live) Ink.strong else Ink.line, Shapes.r(22))
                .togglesWith(settings.live) { on -> flipLive(ctx, on) { nav.navigate("setup") } }.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(if (settings.live) onMac("", "Out on your Mac", "Out on your PC") else "Hiding in the app", style = Type.h3, color = if (settings.live) Ink.onStrong else Ink.ink)
                Text(
                    when {
                        !settings.live -> "Flip the switch to let them out"
                        mode == "accessibility" -> onMac("", "On your Dock, menu bar and windows", "On your taskbar and windows")
                        mode == "overlay" -> "On your windows for now"
                        else -> "Waiting for permission…"
                    },
                    style = Type.small, color = if (settings.live) Ink.onStrongAccent else Ink.soft,
                )
            }
            Toggle(settings.live, Ink.mint, interactive = false) { on -> flipLive(ctx, on) { nav.navigate("setup") } }
        }
    }) {
        if (!a11y) {
            Row(
                Modifier.fillMaxWidth().clip(Shapes.r(18)).background(Ink.accent.copy(alpha = 0.12f)).squishy { nav.navigate("setup") }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("🔑", style = Type.h3); SpacerW(10.dp)
                Text("Turn on Accessibility so they can find your Dock, menu bar and clock", style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
                Text("→", style = Type.h3, color = Ink.accent)
            }
            SpacerH(18.dp)
        }
        if (settings.squad.isEmpty()) { EmptySquad(onBrowse); return@WidePage }
        WideRow(Modifier.weight(1f)) {
            WideCol(1.35f, Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
                MacDesk(settings)
                TestCard(running)
            }
            WideCol(1f, Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) {
                Column {
                    SectionTitle("The gang", sub = "Up to ${app.thematic.net.Pass.friendsMax} friends")
                    SpacerH(12.dp)
                    if (settings.atHome == app.thematic.engine.AtHome.FREE) { FreeRoamNote(); SpacerH(10.dp) }
                    for (slot in settings.squad) {
                        val m = slot.member ?: continue
                        key(slot.memberId) { SlotCard(m, slot, settings.squad) }
                        SpacerH(10.dp)
                    }
                    if (settings.squad.size < Store.SQUAD_MAX) {
                        Box(
                            Modifier.fillMaxWidth().height(60.dp).clip(Shapes.r(20)).border(2.dp, Ink.faint, Shapes.r(20))
                                .squishy(onClick = onAdd).testTag("add-friend"),
                            contentAlignment = Alignment.Center,
                        ) { Text("＋  Add a friend from any pack", style = Type.h3, color = Ink.soft) }
                    }
                }
                SizeCard(settings)
            }
        }
    }
}

/** The squad on a pretend Mac as wide as its column: menu bar, notch, windows and Dock. */
@Composable
private fun MacDesk(settings: Settings) {
    val squad = settings.squad.mapNotNull { s -> s.member?.let { it to s.spot } }
    val rig = rememberPreviewRig(
        "squad-desk", squad,
        if (Ink.dark) 0xFF2A3350.toInt() else 0xFFFFD6E8.toInt(),
        if (Ink.dark) 0xFF141A2A.toInt() else 0xFFB8C6FF.toInt(),
    )
    androidx.compose.runtime.SideEffect {
        rig.engine.config = rig.engine.config.copy(scale = settings.scale, homeApps = settings.engineConfig().homeApps)
        rig.engine.setSizes(settings.squad.associate { it.memberId to it.size })
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().testTag("squad-strip")) {
        MacScreenPreview(rig, Modifier, maxWidth, interactive = true)
    }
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
    androidx.compose.runtime.SideEffect {
        rig.engine.config = rig.engine.config.copy(scale = settings.scale, homeApps = settings.engineConfig().homeApps)
        rig.engine.setSizes(settings.squad.associate { it.memberId to it.size })
    }
    Column(Modifier.fillMaxWidth().background(Ink.cream).padding(bottom = 10.dp).testTag("squad-strip")) {
        Box(
            Modifier.fillMaxWidth().height(200.dp).themedEdge(Shapes.r(30), emphasis = true).clip(Shapes.r(30))
                .background(Color(0xFF1C1726)).padding(5.dp),
        ) {
            EngineView(
                rig.engine,
                Modifier.fillMaxSize().clip(Shapes.r(26)),
                // on a page that scrolls, a moving finger scrolls it, wherever it starts; stay on someone a moment to pick them up
                holdToPick = true,
                maxFps = 60,
                onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
                background = {
                    val e = rig.engine
                    drawIntoCanvas { rig.mock.draw(it.asAndroid(), e.battery, e.charging, e.connected, e.night, e.airplane) }
                },
            )
        }
        Text("Live preview", style = Type.tiny, color = Ink.soft, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
    }
}

/** One tap copies what the overlay saw and did, so a glitch can be reported instead of described. */
@Composable
internal fun DebugCard(mode: String?) {
    val ctx = LocalContext.current
    var copied by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        Text("Something look off?", style = Type.h3, color = Ink.ink)
        Text(onMac("Copy a short report of what the characters saw on your phone and paste it to us. It stays on your phone until you paste it.", "Copy a short report of what the characters saw on your Mac and paste it to us. It stays on your Mac until you paste it.", "Copy a short report of what the characters saw on your PC and paste it to us. It stays on your PC until you paste it."), style = Type.small, color = Ink.soft)
        SpacerH(12.dp)
        Chip(if (copied) "✓ Copied" else "📋 Copy report", copied, color = Ink.accent) {
            val p = DeviceProfile.get(ctx)
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            val header = "Floofs ${info.versionName} · ${p.prettyName} · ${p.skinLabel} · Android ${p.androidVersion} · mode=${mode ?: "off"} · " +
                "status bar ${p.statusBarDp}dp · cutout ${p.cutoutShape.label}"
            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Floofs report", app.thematic.core.Diag.report(header)))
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

/** Free roam overrides the spots: say so where people pick them, with a way back. */
@Composable
private fun FreeRoamNote() {
    Row(
        Modifier.fillMaxWidth().clip(Shapes.r(20)).background(Ink.sun.copy(alpha = 0.22f)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🐾", style = Type.h3); SpacerW(10.dp)
        Column(Modifier.weight(1f)) {
            Text("Free roam is on", style = Type.h3, color = Ink.ink)
            SpacerH(8.dp)
            Chip("Keep them in their spots", false, color = Ink.accent) {
                Store.update { it.copy(atHome = app.thematic.engine.AtHome.SPOTS) }
            }
        }
    }
}

/** What to call where someone lives: "Battery", or the app they picked ("Instagram"). */
private fun placeName(slot: SquadSlot, label: (String) -> String?): String =
    if (slot.spot == Spot.APPS && slot.app != null) label(slot.app) ?: slot.spot.label else slot.spot.label

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun SlotCard(m: Member, slot: SquadSlot, squad: List<SquadSlot>) {
    val density = LocalDensity.current.density
    val ctx = LocalContext.current
    val apps = remember { app.thematic.core.InstalledApps.get(ctx) }
    val pack = Packs.packOf(m.id) ?: Packs.all.first()
    val engine = rememberPinnedEngine("slot-${m.id}", listOf(m), 46f)
    var open by remember { mutableStateOf(false) }
    var sizing by remember { mutableStateOf(false) }
    // follows the slider while it moves; saved when the finger lifts
    var live by remember(slot.size) { mutableStateOf(slot.size) }
    // after picking, the chooser folds away: keep this card in view instead of the list jumping on
    val bring = remember { BringIntoViewRequester() }
    var folded by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(folded) {
        // the live phone sticks over the top of the list: ask for room above the card as well
        if (folded > 0) { kotlinx.coroutines.delay(120); bring.bringIntoView(androidx.compose.ui.geometry.Rect(0f, -250f * density, 10f, 150f * density)) }
    }
    val tint = Color(pack.glow)
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(bring)
            .themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).border(if (Ink.hard) 0.dp else 1.5.dp, Ink.line, Shapes.r(24)).animateContentSize(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(92.dp).background(pack.tint().copy(alpha = if (Ink.dark) 0.18f else 0.35f))) {
                EngineView(engine, Modifier.fillMaxSize(), rest = true, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 12f * density) })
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
        // where they live: one big, obvious button that opens every choice
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth().clip(Shapes.r(18))
                .background(if (open) tint.copy(alpha = 0.22f) else Ink.cream).squishy { if (open) folded++; open = !open }.padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("lives-${m.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Lives on", style = Type.small, color = Ink.soft)
            SpacerW(10.dp)
            Text("${slot.spot.emoji} ${placeName(slot) { apps.label(it) }}", style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (open) "Done" else "Change", style = Type.small, color = Ink.accentText)
        }
        if (open) {
            SpotChooser(m, slot, squad, tint, apps) { closeNow -> if (closeNow) { open = false; folded++ } }
        }
        // how big this one is, next to the others
        Row(
            Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp).fillMaxWidth().clip(Shapes.r(18))
                .background(if (sizing) tint.copy(alpha = 0.22f) else Ink.cream).squishy { if (sizing) folded++; sizing = !sizing }.padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("size-${m.id}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Size", style = Type.small, color = Ink.soft)
            SpacerW(10.dp)
            Text(OwnSize.label(live), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1)
            Text(if (sizing) "Done" else "Change", style = Type.small, color = Ink.accentText)
        }
        if (sizing) {
            // opened near the bottom of the screen: come up into view, slider and all
            val show = remember { BringIntoViewRequester() }
            // (with room to spare underneath: the tab bar floats over the bottom of the page)
            androidx.compose.runtime.LaunchedEffect(Unit) { kotlinx.coroutines.delay(260); show.bringIntoView(androidx.compose.ui.geometry.Rect(0f, 0f, 10f, 390f * density)) }
            Box(Modifier.bringIntoViewRequester(show)) { SizeEditor(m, slot, squad, live, { live = it }) }
        }
    }
}

/**
 * One character's size, shown where it counts: a little phone with the whole squad on it, to scale,
 * that follows the slider as it moves. All the way up they fill most of the screen.
 */
@Composable
private fun SizeEditor(m: Member, slot: SquadSlot, squad: List<SquadSlot>, live: Float, onLive: (Float) -> Unit) {
    val settings by Store.settings.collectAsState()
    val rig = rememberPreviewRig(
        "size-${m.id}", squad.mapNotNull { s -> s.member?.let { it to s.spot } },
        if (Ink.dark) 0xFF2A3350.toInt() else 0xFFFFD6E8.toInt(),
        if (Ink.dark) 0xFF141A2A.toInt() else 0xFFB8C6FF.toInt(),
    )
    androidx.compose.runtime.SideEffect {
        rig.engine.config = rig.engine.config.copy(scale = settings.scale, homeApps = settings.engineConfig().homeApps)
        rig.engine.setSizes(squad.associate { it.memberId to if (it.memberId == m.id) live else it.size })
    }
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        MiniPhone(rig, Modifier.testTag("size-phone"), width = 118.dp)
        SpacerW(10.dp)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            // the newest value, for when the finger lifts
            val moved = remember { floatArrayOf(live) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(Ink.soft))
                FlatSlider(OwnSize.where(live), Modifier.weight(1f), name = "${m.name}'s size", onDone = {
                    // bigger than the pass-free size: it goes back to where it was (never smaller than they had it)
                    val top = maxOf(app.thematic.net.Pass.sizeMax, slot.size)
                    if (moved[0] > top + 0.01f) { moved[0] = slot.size; onLive(slot.size); Unlock.show() } else Store.setSize(m.id, moved[0])
                }) { t -> val v = OwnSize.at(t); moved[0] = v; onLive(v) }
                Box(Modifier.size(18.dp).clip(CircleShape).background(Ink.soft))
            }
            SpacerH(2.dp)
            // always there, so nothing jumps when the size leaves the usual
            Text(
                "Reset", style = Type.small, color = if (live != 1f) Ink.accentText else Ink.faint,
                modifier = Modifier.clip(Shapes.pill).squishy(enabled = live != 1f) { onLive(1f); Store.setSize(m.id, 1f) }.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

/** Every place someone can live, as big tiles with who's there already; app icons can pick an app. */
@Composable
private fun SpotChooser(m: Member, slot: SquadSlot, squad: List<SquadSlot>, tint: Color, apps: app.thematic.core.InstalledApps, picked: (close: Boolean) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) {
        Text("Where should ${m.name} live?", style = Type.h3, color = Ink.ink)
        SpacerH(8.dp)
        for (row in Spot.entries.chunked(2)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (sp in row) {
                    val here = squad.filter { it.spot == sp && it.memberId != m.id }.mapNotNull { it.member?.name }
                    SpotTile(sp, slot.spot == sp, here, tint, Modifier.weight(1f)) {
                        Store.update { s -> s.copy(squad = s.squad.map { if (it.memberId == m.id) it.copy(spot = sp, app = if (sp == Spot.APPS) it.app else null) else it }) }
                        picked(sp != Spot.APPS)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            SpacerH(8.dp)
        }
        if (slot.spot == Spot.APPS) AppChooser(m, slot, squad, tint, apps) { picked(true) }
    }
}

@Composable
private fun SpotTile(sp: Spot, selected: Boolean, here: List<String>, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(Shapes.r(16)).background(if (selected) tint.copy(alpha = 0.3f) else Ink.cream)
            .border(if (selected) 2.dp else 0.dp, if (selected) tint else Color.Transparent, Shapes.r(16))
            .squishy(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sp.emoji, style = Type.h3)
            SpacerW(6.dp)
            Text(sp.label, style = Type.h3, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        }
        // the tick sits on the second line, so a long name like "Notifications" keeps its whole word
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (here.isNotEmpty()) "with ${here.joinToString(", ")}" else " ", style = Type.tiny, color = Ink.accentText, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            if (selected) Text("✓", style = Type.body, color = Ink.ink)
        }
    }
}

/** Which app they sit on: any app on the page you're looking at, or one they always go to. */
@Composable
private fun AppChooser(m: Member, slot: SquadSlot, squad: List<SquadSlot>, tint: Color, apps: app.thematic.core.InstalledApps, done: () -> Unit) {
    val settings by Store.settings.collectAsState()
    val ctx = LocalContext.current
    // reading the app list and icons can take a moment on a full phone: never on the main thread
    val all by androidx.compose.runtime.produceState(emptyList<app.thematic.core.AppEntry>(), apps) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            apps.all().filter { it.pkg != ctx.packageName && it.pkg !in apps.homePackages }
        }
    }
    val favs = settings.favorites
    val sorted = remember(all, favs) { all.sortedWith(compareBy({ e -> favs.indexOf(e.pkg).let { if (it < 0) 999 else it } }, { it.label.lowercase() })) }
    var everyone by remember { mutableStateOf(false) }
    val shown = if (everyone) sorted else sorted.take(8)
    fun choose(pkg: String?) {
        // one app, one owner: whoever had it before goes back to any app
        Store.update { s -> s.copy(squad = s.squad.map { sl -> when {
            sl.memberId == m.id -> sl.copy(spot = Spot.APPS, app = pkg)
            pkg != null && sl.app == pkg -> sl.copy(app = null)
            else -> sl
        } }) }
        done()
    }
    SpacerH(4.dp)
    Text("Which app?", style = Type.h3, color = Ink.ink)
    SpacerH(8.dp)
    Chip("✨ Any app", slot.app == null, color = tint) { choose(null) }
    SpacerH(8.dp)
    for (row in shown.chunked(4)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (e in row) {
                val owner = squad.firstOrNull { it.app == e.pkg && it.memberId != m.id }?.member?.name
                AppTile(e, apps, slot.app == e.pkg, owner, tint, Modifier.weight(1f)) { choose(e.pkg) }
            }
            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        SpacerH(6.dp)
    }
    if (sorted.size > 8) {
        Text(
            if (everyone) "Fewer apps" else "All apps (${sorted.size})", style = Type.small, color = Ink.accentText,
            modifier = Modifier.clip(Shapes.pill).squishy { everyone = !everyone }.padding(horizontal = 10.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun AppTile(e: app.thematic.core.AppEntry, apps: app.thematic.core.InstalledApps, selected: Boolean, owner: String?, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    val icon by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, e.pkg) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { apps.icon(e.pkg)?.asImageBitmap() }
    }
    Column(
        modifier.clip(Shapes.r(14)).background(if (selected) tint.copy(alpha = 0.3f) else Color.Transparent)
            .border(if (selected) 2.dp else 0.dp, if (selected) tint else Color.Transparent, Shapes.r(14))
            .squishy(onClick = onClick).padding(vertical = 8.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val ic = icon
        if (ic != null) androidx.compose.foundation.Image(ic, null, Modifier.size(40.dp).clip(Shapes.r(12)))
        else Box(Modifier.size(40.dp).clip(Shapes.r(12)).background(Ink.cream), contentAlignment = Alignment.Center) { Text(e.label.take(1), style = Type.h3, color = Ink.ink) }
        SpacerH(4.dp)
        Text(e.label, style = Type.tiny, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (owner != null) Text(owner, style = Type.tiny, color = Ink.accentText, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        ThemeStrip(s.theme, locked = { !app.thematic.net.Pass.lookOpen(it, s) }) { id ->
            if (Unlock.need(app.thematic.net.Pass.lookOpen(id, s))) Store.update { it.copy(theme = id, themePicked = true) }
        }
    }
}

@Composable
internal fun BehaviourCard(s: Settings) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) {
        if (!IS_DESKTOP) {
            ToggleRow("📱", "Sit on my app icons", s.onAppIcons) { v -> Store.update { it.copy(onAppIcons = v) } }
            ToggleRow("💌", "React to notifications", s.reactNotifications) { v -> Store.update { it.copy(reactNotifications = v) } }
            ToggleRow("📳", "Shake to scatter them", s.shakeToScatter) { v -> Store.update { it.copy(shakeToScatter = v) } }
            ToggleRow("🎢", "Tilt physics", s.tiltPhysics) { v -> Store.update { it.copy(tiltPhysics = v) } }
        }
        ToggleRow("🌙", "Sleepy at night", s.nightMode) { v -> Store.update { it.copy(nightMode = v) } }
        if (!IS_DESKTOP) ToggleRow("⏳", "Doomscroll nudges", s.doomscrollNudge) { v -> Store.update { it.copy(doomscrollNudge = v) } }
        ToggleRow("🔋", "Battery saver (calmer animations)", s.batterySaver) { v -> Store.update { it.copy(batterySaver = v) } }
        if (IS_DESKTOP) MacToggles()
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
                    if (profile.killsOnSwipe) "Your phone does this when Floofs is swiped away. Turn it back on once and it'll stay on from now on."
                    else "Your phone switched it off, so they've lost track of your icons. Turn it back on and they'll find them again.",
                    style = Type.small, color = Ink.soft,
                )
            }
        }
        SpacerH(12.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            ToyButton("Turn it back on", Modifier.weight(1f), leading = "↩") { A11yConsent.open(ctx) }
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
                Text("Open Floofs app info", style = Type.tiny, color = Ink.ink)
            }
        }
    }
}

/** The big "let them out" switch, on the Squad and Settings pages. */
internal fun flipLive(ctx: android.content.Context, on: Boolean, needsSetup: () -> Unit) {
    Store.update { it.copy(live = on) }
    if (on) startHost(ctx, needsSetup) else OverlayService.stop(ctx)
}

@Composable
internal fun ToggleRow(emoji: String, label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(Shapes.r(12)).togglesWith(on, onChange).padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, style = Type.body); SpacerW(10.dp)
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Toggle(on, Ink.mint, interactive = false, onChange = onChange)
    }
}

/**
 * "Get together" on the real phone: the two with the best story meet. If they're still popping out
 * when it plays (nobody free yet), it waits its turn again, a few times.
 */
internal fun togetherPoke(tries: Int = 4): (app.thematic.system.Stage) -> Unit = { st ->
    if (!st.engine.getTogether() && tries > 0) Bridge.poke(togetherPoke(tries - 1))
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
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
                nudge -> "Flip the switch at the top first."
                running && live.live -> onMac("Plays on your home screen.", "Plays on your desktop.")
                else -> "Let them out first."
            },
            style = Type.small, color = if (nudge) Ink.accent else Ink.soft,
        )
        SpacerH(10.dp)
        // every poke in sight (no sideways scrolling to find the rest)
        val tests = listOf<Pair<String, (app.thematic.system.Stage) -> Unit>>(
            "🤝 Get together" to togetherPoke(),
            "💌 Message" to { it.event(PhoneEvent.Notification("com.whatsapp", "WhatsApp", AppCategory.MESSAGING)) },
            "🔌 Charge" to { it.event(PhoneEvent.PowerConnected) },
            "📳 Shake" to { it.event(PhoneEvent.Shake) },
            "🍪 Snack" to { Bridge.feedAll() },
            "⏰ Chime" to { it.event(PhoneEvent.Hour(12)) },
            "👋 Hi" to { it.event(PhoneEvent.Unlocked) },
        )
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, f) in tests) Chip(label, false) { poke(f) }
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
            Text("Reset", style = Type.small, color = Ink.accentText, modifier = Modifier.squishy { Store.update { it.copy(calStatusX = 0f, calStatusY = 0f, calIconY = 0f) } })
        }
    }
}

@Composable
internal fun Nudge(label: String, v: Float, onDelta: (Float) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(-1f) }, contentAlignment = Alignment.Center) { Text("−", style = Type.h3) }
        Text(when { v > 0f -> "+${v.toInt()}"; v < 0f -> "−${(-v).toInt()}"; else -> "0" }, style = Type.small, color = Ink.soft, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.size(36.dp).clip(CircleShape).background(Ink.cream).squishy { onDelta(1f) }, contentAlignment = Alignment.Center) { Text("+", style = Type.h3) }
    }
}

/** How smooth the screen is, in words (people don't think in hertz). */
internal fun smoothness(hz: Float) = when {
    hz >= 110f -> "Super smooth screen"
    hz >= 85f -> "Extra smooth screen"
    else -> "Smooth screen"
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
            Tag(smoothness(p.refreshRate), Ink.onStrong.copy(alpha = 0.15f), Ink.onStrong)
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
            item {
                Text(hd("Add a friend"), style = Type.h1, color = Ink.ink)
                if (settings.squad.size >= Store.SQUAD_MAX) Text("Squad's full (${Store.SQUAD_MAX})", style = Type.small, color = Ink.accentText)
                SpacerH(8.dp)
            }
            for (pack in Packs.all) {
                item(key = pack.id) {
                    Text(pack.name, style = Type.h3, color = Ink.soft, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pack.members, key = { it.id }) { m ->
                            val inSquad = settings.squad.any { it.memberId == m.id }
                            val open = app.thematic.net.Pass.packOpen(pack.id, settings)
                            PickTile(m, pack.tint(), inSquad, full = settings.squad.size >= Store.SQUAD_MAX, locked = !open) {
                                if (!open) { onDismiss(); Unlock.show() }
                                else if (!inSquad && settings.squad.size < Store.SQUAD_MAX) {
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
private fun PickTile(m: Member, color: Color, inSquad: Boolean, full: Boolean, locked: Boolean = false, onClick: () -> Unit) {
    val density = LocalDensity.current.density
    val engine = rememberPinnedEngine("pick-${m.id}", listOf(m), 46f)
    Column(
        Modifier.width(104.dp).clip(Shapes.r(20)).background(color.copy(alpha = if (inSquad) 0.15f else if (Ink.dark) 0.22f else 0.35f)).squishy(enabled = !inSquad && !full, onClick = onClick).padding(bottom = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EngineView(engine, Modifier.fillMaxWidth().height(84.dp), interactive = false, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 46f, sz.height - 8f * density) })
        Text(m.name, style = Type.small, color = Ink.ink)
        if (locked && !inSquad) PassTag()
        else Text(if (inSquad) "✓ in your squad" else m.spot.emoji + " " + m.spot.label, style = Type.tiny, color = if (inSquad) Ink.ink else Ink.soft, maxLines = 1)
    }
}
