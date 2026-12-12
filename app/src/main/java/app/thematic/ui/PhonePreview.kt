package app.thematic.ui

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.ui.graphics.nativeCanvas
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
        sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sm.registerListener(l, it, SensorManager.SENSOR_DELAY_GAME) }
        onDispose { sm.unregisterListener(l) }
    }
}

/** A phone you can play with: the real engine running on a pretend home screen. */
@Composable
fun PhonePreview(rig: PreviewRig, modifier: Modifier = Modifier, width: Dp = 270.dp) {
    val h = width * 2.1f
    TiltIntoEngine(rig.engine)
    Box(
        modifier
            .size(width, h)
            .shadow(if (Ink.hard) 0.dp else 28.dp, RoundedCornerShape(46.dp), ambientColor = androidx.compose.ui.graphics.Color.Black, spotColor = androidx.compose.ui.graphics.Color.Black)
            .themedEdge(RoundedCornerShape(46.dp), emphasis = true)
            .clip(RoundedCornerShape(46.dp))
            .background(Color(0xFF1C1726))
            .border(2.dp, Color(0xFF3A3248), RoundedCornerShape(46.dp))
            .padding(7.dp),
    ) {
        EngineView(
            rig.engine,
            Modifier.fillMaxSize().clip(RoundedCornerShape(40.dp)),
            maxFps = 60,
            onSize = { sz -> rig.mock.layout(sz.width.toFloat(), sz.height.toFloat()) },
            background = {
                val e = rig.engine
                drawIntoCanvas { rig.mock.draw(it.nativeCanvas, e.battery, e.charging, e.connected, e.night, e.airplane) }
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
