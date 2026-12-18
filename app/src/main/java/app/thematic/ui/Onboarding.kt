package app.thematic.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.core.CutoutShape
import app.thematic.core.DeviceProfile
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.engine.World
import app.thematic.system.ThematicAccessibilityService
import kotlinx.coroutines.delay

@Composable
fun Onboarding(onDone: () -> Unit) {
    // returning users who already picked a look skip straight to the hello
    var page by rememberSaveable { mutableIntStateOf(if (Store.settings.value.themePicked) 1 else 0) }
    val bg by androidx.compose.animation.animateColorAsState(Ink.cream, tween(380), label = "onbBg")
    Box(Modifier.fillMaxSize().background(bg)) {
        AnimatedContent(
            page, label = "onb",
            transitionSpec = { (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut()) },
        ) { p ->
            when (p) {
                0 -> ThemePickerPage { page = 1 }
                // Windows and Linux ask for nothing: from the hello straight to the packs
                1 -> Welcome {
                    if (IS_PC) { Store.update { it.copy(onboarded = true) }; onDone() } else page = if (IS_DESKTOP) 3 else 2
                }
                2 -> DeviceScan { Store.update { it.copy(deviceScanned = true) }; page = 3 }
                else -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    PermissionsPage(Modifier.weight(1f))
                    ToyButton("Pick my first pack", Modifier.fillMaxWidth().padding(18.dp), leading = "🎨") {
                        Store.update { it.copy(onboarded = true) }
                        onDone()
                    }
                }
            }
        }
        // progress dots
        Row(
            Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // one dot for each page this device shows (a computer skips the phone's own)
            val steps = if (IS_PC) listOf(0, 1) else if (IS_DESKTOP) listOf(0, 1, 3) else listOf(0, 1, 2, 3)
            val at = steps.indexOf(page).coerceAtLeast(0)
            for (i in steps.indices) {
                val w by androidx.compose.animation.core.animateDpAsState(if (i == at) 22.dp else 8.dp, spring(dampingRatio = 0.6f), label = "dot")
                Box(Modifier.size(w, 8.dp).clip(Shapes.pill).background(if (i <= at) Ink.ink else if (Ink.hard) Ink.faint else Ink.line))
            }
        }
    }
}

@Composable
private fun Welcome(next: () -> Unit) {
    val apps = LocalApps.current
    val density = LocalDensity.current.density
    // a little playground: friends from a few packs, free to roam, hop on cushions and get flung
    val engine = remember {
        val members = listOf(Packs.byId("midnight")!!.members[0], Packs.byId("pond")!!.members[1], Packs.byId("bits")!!.members[0], Packs.byId("bears")!!.members[1], Packs.byId("spooky")!!.members[0])
        val spots = listOf(Spot.APPS, Spot.ROAM, Spot.ROAM, Spot.APPS, Spot.ROAM)
        Engine(World(), apps).apply { setSquad(members.zip(spots)); config = Engine.Config(scale = 1.7f, favorites = emptyList()) }
    }
    val cushions = remember { listOf(Ink.peach, Ink.sky, Ink.lilac) }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.padding(horizontal = 24.dp, vertical = 40.dp)) {
            Text("hi from", style = Type.h3, color = Ink.accentText)
            Text(hd(onMac("your phone's new\ntiny roommates", "your Mac's new\ntiny roommates", "your PC's new\ntiny roommates")), style = Type.hero, color = Ink.ink)
            SpacerH(12.dp)
            Text(onMac("Animated characters that hang off your battery, nap on the clock, carry your notifications and sit on your apps. They notice what you do, and they react.", "Animated characters that hang off your menu bar, nap by the clock, ride your windows and sit on your Dock. They notice what you do, and they react.", "Animated characters that nap on the clock, sit on your taskbar and ride your windows. They notice what you do, and they react."), style = Type.body, color = Ink.soft)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            EngineView(
                engine, Modifier.fillMaxSize(),
                onSize = { sz ->
                    val w = sz.width.toFloat(); val h = sz.height.toFloat()
                    engine.world.apply {
                        width = w; height = h; dp = density * 1.2f
                        statusBarH = 0f; navBarH = 0f; onHomeScreen = true
                        appIcons = listOf(
                            app.thematic.engine.Anchor("c0", app.thematic.engine.AnchorKind.APP_ICON, android.graphics.RectF(w * 0.08f, h * 0.42f, w * 0.38f, h * 0.42f + 26f * density)),
                            app.thematic.engine.Anchor("c1", app.thematic.engine.AnchorKind.APP_ICON, android.graphics.RectF(w * 0.6f, h * 0.22f, w * 0.92f, h * 0.22f + 26f * density)),
                        )
                        version++
                    }
                },
                background = {
                    engine.world.appIcons.forEachIndexed { i, a ->
                        drawRoundRect(cushions[i % cushions.size], androidx.compose.ui.geometry.Offset(a.rect.left, a.rect.top), Size(a.rect.width(), a.rect.height()), CornerRadius(a.rect.height() / 2f))
                    }
                    drawRoundRect(if (Ink.hard) Ink.ink else Ink.line, androidx.compose.ui.geometry.Offset(0f, size.height - 6f * density), Size(size.width, 6f * density), CornerRadius(3f * density))
                },
            )
        }
        // under the playground, where no floof can climb over it
        Text("psst… grab one and fling it", style = Type.small, color = Ink.soft, modifier = Modifier.align(Alignment.End).padding(top = 8.dp, end = 24.dp))
        ToyButton("Let's set it up", Modifier.fillMaxWidth().padding(18.dp), leading = "🐾", onClick = next)
    }
}

@Composable
private fun DeviceScan(next: () -> Unit) {
    val ctx = LocalContext.current
    val profile = remember { DeviceProfile.get(ctx) }
    var revealed by remember { mutableIntStateOf(0) }
    val lines = remember(profile) {
        listOf(
            "📱" to ("Phone" to profile.prettyName),
            "🤖" to ("Android" to profile.androidVersion),
            "🎨" to ("Style" to profile.skinLabel),
            "📐" to ("Screen" to "${"%.1f".format(profile.screenInches)} inches"),
            "🔋" to ("Battery & clock" to "found"),
            "📷" to ("Camera" to profile.cutoutShape.label),
            "🕒" to ("Clock" to when (profile.clockSide) { 1 -> "on the right"; 0 -> "in the middle"; else -> "on the left" }),
            "⚡" to ("Motion" to smoothness(profile.refreshRate)),
        )
    }
    LaunchedEffect(Unit) {
        delay(500)
        while (revealed < lines.size) { delay(260); revealed++ }
    }
    val beam = rememberInfiniteTransition(label = "beam")
    val by by beam.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Reverse), label = "by")
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 22.dp)) {
        SpacerH(40.dp)
        Text(hd("First, let's meet\nyour phone"), style = Type.h1, color = Ink.ink)
        SpacerH(6.dp)
        Text("Every Android puts the clock, battery and camera somewhere different. We check yours so the characters land in the right spots.", style = Type.body, color = Ink.soft)
        SpacerH(18.dp)
        Row(Modifier.weight(1f)) {
            // phone diagram with a scanning beam
            Canvas(Modifier.width(120.dp).fillMaxSize()) {
                val w = size.width * 0.92f
                val h = w * (profile.heightPx.toFloat() / profile.widthPx)
                val left = (size.width - w) / 2f
                val r = 16.dp.toPx()
                drawRoundRect(if (Ink.dark) Ink.strong else Ink.ink, Offset(left, 0f), Size(w, h), CornerRadius(r))
                drawRoundRect(if (Ink.dark) Ink.paper else if (Ink.hard) Ink.card else Color(0xFFFFE3EC), Offset(left + 4.dp.toPx(), 4.dp.toPx()), Size(w - 8.dp.toPx(), h - 8.dp.toPx()), CornerRadius(r - 3.dp.toPx()))
                val sx = (w - 8.dp.toPx()) / profile.widthPx
                val sbH = profile.statusBarPx * sx
                val top = 4.dp.toPx()
                drawRect(Ink.sun.copy(alpha = 0.6f), Offset(left + 4.dp.toPx(), top), Size(w - 8.dp.toPx(), sbH))
                // estimated icons
                for (a in profile.estimateAnchors()) {
                    val rr = a.rect
                    drawRoundRect(if (revealed > 6) Ink.accent else Ink.soft, Offset(left + 4.dp.toPx() + rr.left * sx, top + rr.top * sx), Size(rr.width() * sx, rr.height() * sx), CornerRadius(2f))
                }
                profile.cutout?.let { c ->
                    drawCircle(if (Ink.dark) Ink.night else Ink.ink, c.width() * sx / 2f + 1f, Offset(left + 4.dp.toPx() + c.centerX() * sx, top + c.centerY() * sx))
                } ?: if (profile.cutoutShape == CutoutShape.NONE) Unit else Unit
                if (revealed < lines.size) {
                    val y = h * by
                    drawRect(Brush.verticalGradient(listOf(Ink.mint.copy(alpha = 0f), Ink.mint.copy(alpha = 0.7f)), startY = y - 40f, endY = y), Offset(left, y - 40f), Size(w, 40f))
                } else {
                    drawRoundRect(Ink.mint, Offset(left, 0f), Size(w, h), CornerRadius(r), style = Stroke(3.dp.toPx()))
                }
            }
            SpacerW(16.dp)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                lines.forEachIndexed { i, (emoji, kv) ->
                    AnimatedVisibility(i < revealed, enter = fadeIn() + slideInVertically { it / 2 } + scaleIn(initialScale = 0.9f)) {
                        Row(
                            Modifier.fillMaxWidth().themedEdge(Shapes.r(16)).clip(Shapes.r(16)).background(Ink.card).padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(emoji, style = Type.body)
                            SpacerW(10.dp)
                            Column {
                                Text(kv.first.uppercase(), style = Type.tiny, color = Ink.soft)
                                Text(kv.second, style = Type.small, color = Ink.ink)
                            }
                        }
                    }
                }
            }
        }
        AnimatedVisibility(revealed >= lines.size) {
            Column {
                SpacerH(12.dp)
                Text(
                    "Got it! ${profile.skin} on a ${profile.brand.replaceFirstChar { it.uppercase() }}. Once Accessibility is on, we read the exact spots live, even after updates.",
                    style = Type.small, color = Ink.soft,
                )
            }
        }
        ToyButton("Looks right", Modifier.fillMaxWidth().padding(vertical = 18.dp), enabled = revealed >= lines.size, leading = "👍", onClick = next)
    }
}

// ---------------------------------------------------------------------------- permissions

data class PermState(val a11y: Boolean, val overlay: Boolean, val battery: Boolean, val notifs: Boolean)

fun permState(ctx: Context): PermState {
    val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    val notifs = if (Build.VERSION.SDK_INT >= 33) ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED else true
    return PermState(
        a11y = ThematicAccessibilityService.isEnabled(ctx),
        overlay = Settings.canDrawOverlays(ctx),
        battery = pm.isIgnoringBatteryOptimizations(ctx.packageName),
        notifs = notifs,
    )
}

@SuppressLint("BatteryLife")
@Composable
fun PermissionsPage(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val profile = remember { DeviceProfile.get(ctx) }
    var st by remember { mutableStateOf(permState(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { st = permState(ctx) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { st = permState(ctx) }
    fun go(i: Intent) = try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Throwable) {}
    if (IS_DESKTOP) {
        // a Mac asks once: let them see where the Dock, the menu bar and the clock are
        LaunchedEffect(st.a11y) { while (!st.a11y) { kotlinx.coroutines.delay(1500); st = permState(ctx) } }
        Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            SpacerH(40.dp)
            Text(hd("Let them find\ntheir way around"), style = Type.h1, color = Ink.ink)
            SpacerH(18.dp)
            PermCard(
                "🔑", "Accessibility", "So they can sit on your Dock, hang off your menu bar and nap by the clock. Nothing is stored or sent anywhere.",
                done = st.a11y, required = false,
            ) {
                StepRow("→", "Privacy & Security → Accessibility → Floofs → turn it on", "Allow") { A11yConsent.open(ctx) }
            }
            SpacerH(18.dp)
        }
        return
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        SpacerH(40.dp)
        Text(hd("Let them out\nof the app"), style = Type.h1, color = Ink.ink)
        SpacerH(6.dp)
        Text("Android keeps apps in their box. Two switches let your characters climb out onto the rest of the phone.", style = Type.body, color = Ink.soft)
        SpacerH(18.dp)
        PermCard(
            "🔑", "Accessibility", "The magic one. Lets them sit on the real battery, clock & app icons, and see notifications arrive. Nothing is stored or sent anywhere.",
            done = st.a11y, required = true,
        ) {
            if (Build.VERSION.SDK_INT >= 33) {
                StepRow("1", "Open App info → tap ⋮ (top right) → \"Allow restricted settings\"", "Open App info") {
                    go(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
                }
                SpacerH(6.dp)
                StepRow("2", "Accessibility → Downloaded apps → Floofs → turn it on", "Open Accessibility") {
                    A11yConsent.open(ctx)
                }
            } else {
                StepRow("→", "Accessibility → Floofs → turn it on", "Open Accessibility") { A11yConsent.open(ctx) }
            }
        }
        PermCard(
            "🎈", "Display over other apps", "Backup plan if Accessibility is off: they still float around, just without knowing where your icons are.",
            done = st.overlay, required = false,
        ) {
            StepRow("→", "Find Floofs and allow it", "Allow") {
                go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            }
        }
        PermCard(
            "🔋", "Keep them awake", "Stops ${profile.skin} from putting your squad to sleep in the background.",
            done = st.battery, required = false,
        ) {
            StepRow("→", "Allow Floofs to run in the background", "Allow") {
                go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
            }
        }
        if (Build.VERSION.SDK_INT >= 33) PermCard(
            "🔔", "Notifications", "Only for the little \"your squad is out\" note when the backup mode runs.",
            done = st.notifs, required = false,
        ) {
            StepRow("→", "Allow notifications", "Allow") { notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
        }
        if (profile.tips.isNotEmpty()) {
            SpacerH(8.dp)
            Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(if (Ink.hard) Ink.sun else Ink.sun.copy(alpha = if (Ink.dark) 0.12f else 0.35f)).padding(16.dp)) {
                Text("Tips for your ${profile.prettyName}", style = Type.h3, color = Ink.ink)
                SpacerH(6.dp)
                for (t in profile.tips) { Text("• $t", style = Type.small, color = Ink.ink); SpacerH(4.dp) }
            }
        }
        SpacerH(18.dp)
    }
}

@Composable
private fun PermCard(emoji: String, title: String, body: String, done: Boolean, required: Boolean, steps: @Composable () -> Unit) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(done) { if (done) { pop.snapTo(1.06f); pop.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 300f)) } }
    Column(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp)
            .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
            .themedEdge(Shapes.r(24))
            .clip(Shapes.r(24))
            .background(if (done) Ink.mint.copy(alpha = if (Ink.dark) 0.14f else 0.25f) else Ink.card)
            .border(2.dp, if (done) Ink.mint else Ink.line, Shapes.r(24))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).clip(if (Themes.current.pillRound) CircleShape else Shapes.pill).background(if (done) Ink.mint else Ink.cream), contentAlignment = Alignment.Center) {
                Text(if (done) "✓" else emoji, style = Type.h3, color = if (done) Color(0xFF10301F) else Ink.ink)
            }
            SpacerW(12.dp)
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.h3, color = Ink.ink)
                Text(if (done) "All set" else if (required) "Recommended" else "Optional", style = Type.tiny, color = if (done) (if (Ink.dark) Ink.mint else Color(0xFF2E9E6A)) else if (required) Ink.accentText else Ink.soft)
            }
        }
        SpacerH(8.dp)
        Text(body, style = Type.small, color = Ink.soft)
        if (!done) { SpacerH(10.dp); steps() }
    }
}

@Composable
private fun StepRow(n: String, text: String, button: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(if (Themes.current.pillRound) CircleShape else Shapes.pill).background(Ink.strong), contentAlignment = Alignment.Center) { Text(n, style = Type.tiny, color = Ink.onStrong) }
        SpacerW(10.dp)
        Text(text, style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f))
        SpacerW(8.dp)
        Box(Modifier.squishy(onClick = onClick).clip(Shapes.pill).background(Ink.accent).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Text(button, style = Type.tiny, color = Ink.onAccent)
        }
    }
}

/** Shown when someone wears a pack before granting anything. */
@Composable
fun SetupScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(Ink.cream).statusBarsPadding().navigationBarsPadding()) {
        PermissionsPage(Modifier.weight(1f))
        ToyButton("Done", Modifier.fillMaxWidth().padding(18.dp)) {
            startHost(ctx) {}
            onDone()
        }
    }
}

