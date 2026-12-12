package app.thematic.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.thematic.core.DeviceProfile
import app.thematic.core.Settings
import app.thematic.core.Store
import app.thematic.system.KeepOn
import app.thematic.system.OverlayService

/**
 * One place for everything that isn't a character: the app's look, where the squad may go, what they
 * wear, how they behave, the permissions that make it work, and the fixes for when a phone is odd.
 * Reachable from the tab bar, from the squad page and from the pack page.
 */
@Composable
fun SettingsScreen() {
    val s by Store.settings.collectAsState()
    val mode by Store.overlayMode.collectAsState()
    val ctx = LocalContext.current
    val nav = LocalNav.current
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Column(Modifier.padding(top = 18.dp)) {
                Text(hd("Settings"), style = Type.hero, color = Ink.ink)
                Text("How the app looks, where your squad can go, and what they wear.", style = Type.body, color = Ink.soft)
                SpacerH(16.dp)
            }
            // the master switch, so it's never more than one tab away
            Row(
                Modifier.fillMaxWidth().themedEdge(Shapes.r(26), emphasis = s.live).clip(Shapes.r(26)).background(if (s.live) Ink.strong else Ink.card)
                    .border(2.dp, if (s.live) Ink.strong else Ink.line, Shapes.r(26)).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(if (s.live) "Squad is out" else "Squad is resting", style = Type.h3, color = if (s.live) Ink.onStrong else Ink.ink)
                    Text(
                        when {
                            !s.live -> "Flip to let them onto your phone"
                            mode == "accessibility" -> "Full mode"
                            mode == "overlay" -> "Backup mode · see Permissions below"
                            else -> "Waiting for permission…"
                        },
                        style = Type.small, color = if (s.live) Ink.onStrongAccent else Ink.soft,
                    )
                }
                Toggle(s.live, Ink.mint) { on ->
                    Store.update { it.copy(live = on) }
                    if (on) startHost(ctx) { nav.navigate("setup") } else OverlayService.stop(ctx)
                }
            }
        }

        section("Look & feel", "Change these any time. Your characters stay the same.")
        item { LookCard(s); SpacerH(12.dp); SizeCard(s) }

        section("Where they go", "Home screen, inside apps, and when to step out of the way.")
        item {
            Card {
                Text("On your home screen", style = Type.h3, color = Ink.ink)
                Text("Free roam lets them wander off and explore. They always find their own way home.", style = Type.small, color = Ink.soft)
                SpacerH(12.dp)
                AtHomePicker(s.atHome) { v -> Store.update { it.copy(atHome = v) } }
            }
            SpacerH(12.dp)
            InAppsCard(s)
            SpacerH(12.dp)
            HidingCard(s)
        }

        section("Outfits & events", "Seasonal clothes for the whole squad. Each character's wardrobe is on its Care page.")
        item { WardrobeCard(s) }

        section("Behaviour", "How they react to you and your phone.")
        item { BehaviourCard(s) }

        section("Permissions", "What Android lets them do on your phone.")
        item { PermissionsCard() }

        section("Fix-its", "For phones that put things in unusual places.")
        item {
            StayOnCard(s)
            SpacerH(12.dp)
            CalibrateCard(s)
            SpacerH(12.dp)
            DeviceCard()
            SpacerH(12.dp)
            DebugCard(mode)
            SpacerH(12.dp)
            AboutCard()
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: String, sub: String?) {
    item {
        SpacerH(26.dp)
        SectionTitle(title, sub = sub)
        SpacerH(10.dp)
    }
}

@Composable
internal fun Card(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(18.dp)) { content() }
}

@Composable
private fun HidingCard(s: Settings) {
    Card {
        Text("Step out of the way", style = Type.h3, color = Ink.ink)
        SpacerH(6.dp)
        ToggleRow("⬇️", "Hide when I pull down the shade", s.hideInShade) { v -> Store.update { it.copy(hideInShade = v) } }
        ToggleRow("🎬", "Hide during fullscreen video & games", s.hideInFullscreen) { v -> Store.update { it.copy(hideInFullscreen = v) } }
        ToggleRow("🔒", "Hide on the lock screen", s.hideOnLockScreen) { v -> Store.update { it.copy(hideOnLockScreen = v) } }
    }
}

@SuppressLint("BatteryLife")
@Composable
private fun PermissionsCard() {
    val ctx = LocalContext.current
    val profile = remember { DeviceProfile.get(ctx) }
    var st by remember { mutableStateOf(permState(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { st = permState(ctx) }
    fun go(i: Intent) = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
    Card {
        PermRow("🧚", "Accessibility", if (st.a11y) "Full mode: real icons, above the status bar" else "Needed to sit on your real battery, clock & icons", st.a11y) {
            go(KeepOn.settingsIntent(ctx))
        }
        PermRow("🎈", "Display over other apps", "Backup mode when Accessibility is off", st.overlay) {
            go(Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
        }
        PermRow("🔋", "Keep them awake", "Stops ${profile.skin} putting them to sleep", st.battery) {
            go(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
        }
        if (Build.VERSION.SDK_INT >= 33) PermRow("🔔", "Notifications", "For the \"squad is out\" note in backup mode", st.notifs) {
            go(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
        }
        if (!st.a11y) {
            SpacerH(8.dp)
            Text(
                "Without Accessibility, Android draws the status bar on top of them and they can't see your icons. Turn it on for the full thing.",
                style = Type.small, color = Ink.soft,
            )
        }
        if (profile.tips.isNotEmpty()) {
            SpacerH(10.dp)
            Column(Modifier.fillMaxWidth().clip(Shapes.r(16)).background(Ink.sun.copy(alpha = if (Ink.dark) 0.12f else 0.3f)).padding(12.dp)) {
                Text("On your ${profile.prettyName}", style = Type.small, color = Ink.ink)
                for (t in profile.tips) Text("• $t", style = Type.tiny, color = Ink.ink, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}

/** Keeping Accessibility on: some phones switch it off whenever the app is closed from Recents. */
@Composable
private fun StayOnCard(s: app.thematic.core.Settings) {
    val ctx = LocalContext.current
    val profile = remember { DeviceProfile.get(ctx) }
    var canRestore by remember { mutableStateOf(KeepOn.canRestore(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { canRestore = KeepOn.canRestore(ctx) }
    val clip = androidx.compose.ui.platform.LocalClipboardManager.current
    Card {
        Text("Keep Accessibility on", style = Type.h3, color = Ink.ink)
        Text(
            if (profile.killsOnSwipe) "${profile.skin} switches Accessibility off for any app you close from Recents. These stop that."
            else "Android only switches it off if Thematic is force-stopped. If it keeps happening, these help.",
            style = Type.small, color = Ink.soft,
        )
        SpacerH(6.dp)
        val hidden = s.hideFromRecents ?: profile.killsOnSwipe
        ToggleRow("🗂️", "Keep Thematic out of Recents", hidden) { v ->
            Store.update { it.copy(hideFromRecents = v) }
            KeepOn.applyRecents(ctx)
        }
        Text(
            "Nothing to swipe away, so nothing switches off. Open Thematic from its icon as usual.",
            style = Type.tiny, color = Ink.soft, modifier = Modifier.padding(start = 30.dp),
        )
        SpacerH(10.dp)
        for (t in DeviceProfile.keepAliveSteps(profile.skin, hidden)) Text("• $t", style = Type.tiny, color = Ink.ink, modifier = Modifier.padding(top = 3.dp))
        SpacerH(12.dp)
        Column(Modifier.fillMaxWidth().clip(Shapes.r(16)).background(Ink.cream).padding(12.dp)) {
            Text(if (canRestore) "✓ Auto switch-back is on" else "For good: auto switch-back (needs a computer, once)", style = Type.small, color = Ink.ink)
            Text(
                if (canRestore) "If your phone switches Accessibility off, Thematic turns it back on the next time it starts."
                else "Turn on USB debugging, plug in, and run this once. Then Thematic can turn Accessibility back on by itself. It only ever touches its own switch.",
                style = Type.tiny, color = Ink.soft, modifier = Modifier.padding(top = 2.dp),
            )
            if (!canRestore) {
                SpacerH(8.dp)
                Box(
                    Modifier.fillMaxWidth().clip(Shapes.r(12)).background(Ink.card).squishy { clip.setText(androidx.compose.ui.text.AnnotatedString(KeepOn.ADB_GRANT)) }
                        .padding(10.dp),
                ) { Text(KeepOn.ADB_GRANT + "   ⧉", style = Type.tiny, color = Ink.ink) }
            }
        }
    }
}

@Composable
private fun PermRow(emoji: String, title: String, sub: String, done: Boolean, onFix: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(38.dp).clip(CircleShape).background(if (done) Ink.mint else Ink.cream),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else emoji, style = Type.body, color = if (done) Color(0xFF10301F) else Ink.ink) }
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.body, color = Ink.ink)
            Text(sub, style = Type.tiny, color = Ink.soft)
        }
        SpacerW(8.dp)
        Box(
            Modifier.squishy(onClick = onFix).clip(Shapes.pill).background(if (done) Ink.cream else Ink.accent).padding(horizontal = 12.dp, vertical = 7.dp),
        ) { Text(if (done) "Open" else "Turn on", style = Type.tiny, color = if (done) Ink.soft else Ink.onAccent) }
    }
}

@Composable
private fun AboutCard() {
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Thematic $version", style = Type.small, color = Ink.soft)
        Text("Every character is an original Thematic design.", style = Type.tiny, color = Ink.faint)
    }
}

/**
 * Seasonal dress-up for the whole squad: a live preview of everyone in their clothes, the "dress up
 * for the season" switch, and one-tap outfits for everyone.
 */
@Composable
internal fun WardrobeCard(s: Settings) {
    val season = remember { app.thematic.character.Outfits.seasonOn() }
    val members = s.squad.mapNotNull { it.member }
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card)) {
        if (members.isNotEmpty()) {
            val shown = members.take(4)
            val engine = rememberPinnedEngine("wardrobe-${shown.joinToString { it.id }}", shown, 54f)
            Box(Modifier.fillMaxWidth().background(if (season == app.thematic.character.Season.CHRISTMAS) Color(0xFF1F4D3A) else if (season == app.thematic.character.Season.HALLOWEEN) Color(0xFF3A2650) else Ink.sky.copy(alpha = 0.3f))) {
                EngineView(engine, Modifier.fillMaxWidth().height(120.dp), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 54f, sz.height - 14f * density) })
                if (season == app.thematic.character.Season.CHRISTMAS) Snowfall(Modifier.matchParentSize())
            }
        }
        Column(Modifier.padding(18.dp)) {
            if (season != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${season.emoji} ${season.label} is here", style = Type.h3, color = Ink.ink)
                        Text("Everyone without a pick wears something ${season.adj} (${season.blurb}).", style = Type.small, color = Ink.soft)
                    }
                    Toggle(s.seasonal, Ink.mint) { v -> Store.update { it.copy(seasonal = v) } }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Dress up for the seasons", style = Type.h3, color = Ink.ink)
                        Text("Christmas, Halloween and Valentine's clothes go on by themselves when it's time.", style = Type.small, color = Ink.soft)
                    }
                    Toggle(s.seasonal, Ink.mint) { v -> Store.update { it.copy(seasonal = v) } }
                }
            }
            SpacerH(14.dp)
            Text("Dress everyone as…", style = Type.small, color = Ink.soft)
            SpacerH(8.dp)
            val order = buildList {
                season?.let { addAll(app.thematic.character.Outfits.of(it)) }
                addAll(app.thematic.character.Outfits.of(app.thematic.character.Season.EVERYDAY))
                for (se in app.thematic.character.Season.entries) if (se != season && se != app.thematic.character.Season.EVERYDAY) addAll(app.thematic.character.Outfits.of(se))
            }
            val ids = s.squad.map { it.memberId }
            val common = ids.map { s.outfits[it] }.distinct().singleOrNull()
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp)) {
                item {
                    Chip("🎁 Season's picks", common == null && ids.isNotEmpty(), color = Ink.accent) {
                        Store.update { st -> st.copy(outfits = st.outfits - ids.toSet()) }
                    }
                }
                item {
                    Chip("🙂 Plain", common == app.thematic.character.Outfits.NONE, color = Ink.accent) {
                        Store.update { st -> st.copy(outfits = st.outfits + ids.associateWith { app.thematic.character.Outfits.NONE }) }
                    }
                }
                items(order.size) { i ->
                    val o = order[i]
                    Chip("${o.emoji} ${o.name}", common == o.id, color = Ink.accent) {
                        Store.update { st -> st.copy(outfits = st.outfits + ids.associateWith { o.id }) }
                    }
                }
            }
            SpacerH(10.dp)
            Text("Tip: each character's own wardrobe is on their Care page.", style = Type.tiny, color = Ink.faint)
        }
    }
}


/** Gentle snow over a preview. */
@Composable
internal fun Snowfall(modifier: Modifier) {
    val t = androidx.compose.runtime.produceState(0f) {
        val start = androidx.compose.runtime.withFrameNanos { it }
        while (true) androidx.compose.runtime.withFrameNanos { value = (it - start) / 1e9f }
    }
    androidx.compose.foundation.Canvas(modifier) {
        val n = 26
        for (i in 0 until n) {
            val sx = ((i * 0.6180339f) % 1f)
            val speed = 0.06f + (i % 5) * 0.015f
            val y = ((t.value * speed + i * 0.37f) % 1f) * size.height
            val x = sx * size.width + kotlin.math.sin(t.value * 0.8f + i) * 8f
            drawCircle(Color.White.copy(alpha = 0.75f), radius = 1.6f + (i % 3) * 1.1f, center = androidx.compose.ui.geometry.Offset(x, y))
        }
    }
}
