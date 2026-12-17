package app.thematic.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.character.Member
import app.thematic.character.Spot
import app.thematic.engine.AppCategory
import app.thematic.engine.Engine
import app.thematic.engine.PhoneEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/** Everything a preview phone needs: the mock screen and an engine living on it. */
class PreviewRig(val mock: MockPhone, val engine: Engine)

@Composable
fun rememberPreviewRig(key: Any, squad: List<Pair<Member, Spot>>, wallTop: Int, wallBottom: Int): PreviewRig {
    val apps = LocalApps.current
    val ctx = LocalContext.current
    val rig = remember(key) {
        val mock = MockPhone(MOCK_APPS, apps)
        mock.typeface = ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)
        val e = Engine(mock.world, apps)
        if (IS_DESKTOP) e.config = e.config.copy(roomy = true)
        // app-icon buddies pick from the grid, not the dock: on the pack page the dock sits under the big button
        e.config = e.config.copy(favorites = MOCK_APPS.drop(4).take(8).map { it.pkg })
        PreviewRig(mock, e)
    }
    rig.mock.wallTop = wallTop; rig.mock.wallBottom = wallBottom
    remember(squad) { rig.engine.setSquad(squad); 0 }
    return rig
}

/** Feed the real phone's tilt and shakes into a preview engine while it's on screen. */
@Composable
fun TiltIntoEngine(engine: Engine) {
    val ctx = LocalContext.current
    DisposableEffect(engine) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        var hits = 0; var window = 0L; var last = 0L
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val ax = e.values[0]; val ay = e.values[1]; val az = e.values[2]
                val sx = -ax; val sy = ay
                if (sqrt(sx * sx + sy * sy) < 3.2f) engine.setGravity(0f, 1f) else engine.setGravity(sx, sy)
                val g = sqrt(ax * ax + ay * ay + az * az) / SensorManager.GRAVITY_EARTH
                val now = System.currentTimeMillis()
                if (g > 2.3f) {
                    if (now - window > 700) { window = now; hits = 0 }
                    if (++hits >= 3 && now - last > 1500) { last = now; hits = 0; engine.onEvent(PhoneEvent.Shake) }
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, 40_000) }
        onDispose { sm.unregisterListener(l) }
    }
}

/**
 * A phone you can play with: the real engine running on a pretend home screen, in a body built like a real one
 * (measured from current Android phones): concentric corners, a thin even bezel, a metal rim that catches the
 * light along its top-left edge, side buttons, a soft two-layer shadow and a faint sheen on the glass.
 */
@Composable
fun PhonePreview(rig: PreviewRig, modifier: Modifier = Modifier, width: Dp = 270.dp) {
    if (IS_DESKTOP) { MacScreenPreview(rig, modifier, width * 2.1f, interactive = true); return }
    val h = width * 2.16f
    val outerR = width * 0.17f
    val bezel = width * 0.027f
    val body = RoundedCornerShape(outerR)
    val screen = RoundedCornerShape(outerR - bezel)
    TiltIntoEngine(rig.engine)
    Box(
        modifier
            .size(width, h)
            // side buttons, just proud of the right edge (power, then volume)
            .drawBehind {
                val bw = 2.2.dp.toPx(); val x = size.width - 1.dp.toPx()
                val btn = Brush.horizontalGradient(listOf(Color(0xFF4A4651), Color(0xFF8B8694), Color(0xFF3B3842)), x, x + bw)
                drawRoundRect(btn, Offset(x, size.height * 0.22f), Size(bw, size.height * 0.07f), CornerRadius(bw, bw))
                drawRoundRect(btn, Offset(x, size.height * 0.33f), Size(bw, size.height * 0.13f), CornerRadius(bw, bw))
            }
            .shadow(if (Ink.hard) 0.dp else 26.dp, body, ambientColor = Color.Black, spotColor = Color.Black)
            .themedEdge(body, emphasis = true)
            .clip(body)
            .drawBehind {
                val r = outerR.toPx()
                fun ring(inset: Dp, brush: Brush) {
                    val i = inset.toPx()
                    drawRoundRect(brush, Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(r - i, r - i))
                }
                // outline, then the metal band (light, darker in the middle, light), then a dark groove and the black glass
                ring(0.dp, SolidColor(Color(0xFF121216)))
                ring(1.dp, Brush.verticalGradient(listOf(Color(0xFF8E8996), Color(0xFF47434E), Color(0xFF3A3741), Color(0xFF6F6A78))))
                ring(3.6.dp, SolidColor(Color(0xFF0E0E10)))
                ring(4.6.dp, SolidColor(Color(0xFF050507)))
                // where the light catches the rim: strong at the top-left corner, gone by the middle of each edge
                val i = 1.5.dp.toPx()
                drawRoundRect(
                    Brush.linearGradient(
                        0f to Color.White.copy(alpha = 0.55f), 0.32f to Color.White.copy(alpha = 0.08f), 0.5f to Color.Transparent,
                        start = Offset.Zero, end = Offset(size.width, size.height),
                    ),
                    Offset(i, i), Size(size.width - 2 * i, size.height - 2 * i), CornerRadius(r - i, r - i),
                    style = Stroke(1.dp.toPx()),
                )
            }
            .padding(bezel),
    ) {
        EngineView(
            rig.engine,
            Modifier.fillMaxSize().clip(screen),
            maxFps = 60,
            onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
            background = {
                val e = rig.engine
                drawIntoCanvas { rig.mock.draw(it.asAndroid(), e.battery, e.charging, e.connected, e.night, e.airplane) }
            },
        )
        // the glass: one soft diagonal sheen and a thin band, kept off the status bar
        Canvas(Modifier.fillMaxSize().clip(screen)) {
            val top = rig.mock.world.statusBarH.coerceAtLeast(0f)
            drawRect(
                Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.07f), 0.45f to Color.Transparent,
                    start = Offset(0f, top), end = Offset(size.width, size.height * 0.7f),
                ),
                topLeft = Offset(0f, top), size = Size(size.width, size.height - top),
            )
            val band = Path().apply {
                moveTo(size.width * 0.62f, top); lineTo(size.width * 0.7f, top)
                lineTo(size.width * 0.06f, size.height * 0.52f); lineTo(0f, size.height * 0.52f); lineTo(0f, size.height * 0.47f); close()
            }
            drawPath(band, Color.White.copy(alpha = 0.035f))
        }
    }
}

/** A small, plain phone with the real engine on it: everything is the size it would be on the real screen, to scale. */
@Composable
fun MiniPhone(rig: PreviewRig, modifier: Modifier = Modifier, width: Dp = 150.dp) {
    if (IS_DESKTOP) { MacScreenPreview(rig, modifier, width * 2.1f, interactive = false); return }
    val body = RoundedCornerShape(width * 0.15f)
    val screen = RoundedCornerShape(width * 0.12f)
    Box(modifier.size(width, width * 2.16f).clip(body).background(Color(0xFF16141C)).padding(width * 0.03f)) {
        EngineView(
            rig.engine,
            Modifier.fillMaxSize().clip(screen),
            interactive = false,
            onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
            background = {
                val e = rig.engine
                drawIntoCanvas { rig.mock.draw(it.asAndroid(), e.battery, e.charging, e.connected, e.night, e.airplane) }
            },
        )
    }
}

private data class Sim(val emoji: String, val label: String, val run: suspend (PreviewRig) -> Unit)

/** Buttons that pretend phone things happened, so you can see every reaction. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventSimulator(rig: PreviewRig, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var notifIdx by remember { mutableIntStateOf(0) }
    var musicOn by remember { mutableStateOf(false) }
    var nightOn by remember { mutableStateOf(false) }
    var phonesOn by remember { mutableStateOf(false) }
    var planeOn by remember { mutableStateOf(false) }
    var flash by remember { mutableStateOf<String?>(null) }
    val e = rig.engine
    val m = rig.mock
    fun open(pkg: String?) {
        val app = MOCK_APPS.firstOrNull { it.pkg == pkg }
        m.openApp(app)
        if (app == null) e.onEvent(PhoneEvent.HomeScreen)
        else e.onEvent(PhoneEvent.AppOpened(app.pkg, app.label, AppCategory.of(app.pkg)))
    }
    val sims = listOf(
        Sim("🔌", if (e.charging) "Unplug" else "Plug in") { if (it.engine.charging) it.engine.onEvent(PhoneEvent.PowerDisconnected) else { it.engine.onEvent(PhoneEvent.PowerConnected); it.engine.onEvent(PhoneEvent.Battery(it.engine.battery, true)) } },
        Sim("💌", "Notification") {
            val list = listOf("com.whatsapp", "com.instagram.android", "com.google.android.gm", "com.anthropic.claude")
            val pkg = list[notifIdx % list.size]; notifIdx++
            it.engine.onEvent(PhoneEvent.Notification(pkg, MOCK_APPS.firstOrNull { a -> a.pkg == pkg }?.label, AppCategory.of(pkg)))
        },
        Sim("📳", "Shake") { it.engine.onEvent(PhoneEvent.Shake) },
        Sim("😩", "Low battery") { it.engine.onEvent(PhoneEvent.PowerDisconnected); it.engine.onEvent(PhoneEvent.Battery(12, false)) },
        Sim("🔋", "Full") { it.engine.onEvent(PhoneEvent.Battery(100, true)) },
        Sim(if (e.connected) "📵" else "📶", if (e.connected) "Go offline" else "Back online") { it.engine.onEvent(PhoneEvent.Network(!it.engine.connected, true)) },
        Sim("📸", "Instagram") { open("com.instagram.android") },
        Sim("✨", "Claude") { open("com.anthropic.claude") },
        Sim("🍿", "YouTube") { open("com.google.android.youtube") },
        Sim("⌨️", "Type") {
            if (m.home) open("com.whatsapp")
            m.keyboard = true; m.relayoutIcons()
            it.engine.onEvent(PhoneEvent.Keyboard(m.world.keyboardTop))
            repeat(24) { _ -> delay(140); it.engine.onEvent(PhoneEvent.Typing) }
            delay(1200)
            m.keyboard = false; m.relayoutIcons(); it.engine.onEvent(PhoneEvent.Keyboard(null))
        },
        Sim("🎵", if (musicOn) "Stop music" else "Music") { musicOn = !musicOn; it.engine.onEvent(PhoneEvent.Music(musicOn)) },
        Sim(if (nightOn) "☀️" else "🌙", if (nightOn) "Morning" else "Night") {
            nightOn = !nightOn; it.engine.onEvent(PhoneEvent.Night(nightOn))
            if (!nightOn) it.engine.onEvent(PhoneEvent.Unlocked)
        },
        Sim("🍪", "Feed") { it.engine.feedAll() },
        // two of them get together: football, cooking, coffee, a hug... picked by their personalities
        Sim("🤝", "Play together") {
            if (!m.home || m.keyboard) { m.keyboard = false; open(null); delay(400) }
            it.engine.startTogether()
        },
        Sim("🎧", if (phonesOn) "Unplug buds" else "Headphones") { phonesOn = !phonesOn; it.engine.onEvent(PhoneEvent.Headphones(phonesOn)) },
        Sim("✈️", if (planeOn) "Land" else "Airplane") { planeOn = !planeOn; it.engine.onEvent(PhoneEvent.Airplane(planeOn)) },
        Sim("⏰", "On the hour") { it.engine.onEvent(PhoneEvent.Hour(10)) },
        Sim("👋", "Unlock") { it.engine.onEvent(PhoneEvent.Unlocked) },
        Sim("⏳", "Doomscroll") { open("com.instagram.android"); delay(500); it.engine.onEvent(PhoneEvent.Doomscroll) },
        Sim("🏠", "Home") { m.keyboard = false; open(null) },
    )
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (s in sims) {
            val active = flash == s.label
            Box(
                Modifier
                    .squishy {
                        flash = s.label
                        scope.launch { s.run(rig); delay(250); if (flash == s.label) flash = null }
                    }
                    .themedEdge(Shapes.r(16))
                    .clip(Shapes.r(16))
                    .background(if (active) Ink.sun else Ink.card)
                    .border(if (Ink.hard) 0.dp else 1.5.dp, if (active) Ink.sun else Ink.line, Shapes.r(16))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Text("${s.emoji}  ${s.label}", style = Type.small, color = if (active) Ink.onSun else Ink.ink)
            }
        }
    }
}
