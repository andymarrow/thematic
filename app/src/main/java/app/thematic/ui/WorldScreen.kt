package app.thematic.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.character.Packs
import app.thematic.engine.Engine
import app.thematic.world.Folk
import app.thematic.world.News
import app.thematic.world.Place
import app.thematic.world.Tie
import app.thematic.world.Ties
import app.thematic.world.Town
import app.thematic.world.TownPainter
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.exp

/** One town for the whole app, so it keeps living while you look at other tabs. */
object Pocketville {
    private var town: Town? = null
    var camX = -1f
    /** Real time the town last moved (ms), to put everyone back where they belong after a long break. */
    var lastSeen = 0L

    /** Someone to show as soon as the town opens (from a character's story page). */
    var focus: String? = null

    /** Tests pin the town's hour here (minutes since the epoch); null means the phone's own clock. */
    var testClock: Double? = null

    fun get(density: Float, apps: Engine.AppInfoSource): Town = town ?: Town(density, apps).also { town = it }

    /** Minutes since the epoch on the local clock. */
    fun realClock(now: Long = System.currentTimeMillis()): Double =
        testClock ?: ((now + TimeZone.getDefault().getOffset(now)) / 60_000.0)
}

private fun hhmm(minute: Float): String {
    val m = minute.toInt()
    val h = m / 60; val mm = m % 60
    val is24 = true
    return if (is24) "%02d:%02d".format(h, mm) else "%d:%02d".format(if (h % 12 == 0) 12 else h % 12, mm)
}

@Composable
fun WorldScreen() {
    val ctx = LocalContext.current
    val apps = LocalApps.current
    val density = LocalDensity.current.density
    val town = remember { Pocketville.get(density, apps) }
    val painter = remember { TownPainter(density, runCatching { ResourcesCompat.getFont(ctx, R.font.fredoka_semibold) }.getOrNull()) }
    var camX by remember { mutableFloatStateOf(Pocketville.camX) }
    var viewW by remember { mutableFloatStateOf(0f) }
    var viewH by remember { mutableFloatStateOf(0f) }
    var flingV by remember { mutableFloatStateOf(0f) }
    var target by remember { mutableStateOf<Float?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var follow by remember { mutableStateOf(false) }
    var fast by remember { mutableStateOf(town.fast) }
    var dtLast by remember { mutableFloatStateOf(0f) }
    val tick = remember { mutableLongStateOf(0L) }
    // the far-off backdrop (sky, hills, clouds) changes slowly: it's repainted (and blurred) only every
    // third step, or when the camera moves, with the time that passed since it was last drawn
    val backTick = remember { mutableLongStateOf(0L) }
    var backDt by remember { mutableFloatStateOf(0f) }
    var newsV by remember { mutableIntStateOf(-1) }
    var ready by remember { mutableStateOf(false) }
    var up by remember { mutableIntStateOf(0) }

    fun clampCam(x: Float) = x.coerceIn(0f, (town.width - viewW).coerceAtLeast(0f))
    fun goTo(x: Float) { target = clampCam(x - viewW / 2f); flingV = 0f }

    LaunchedEffect(fast) {
        town.fast = fast
        if (!fast) {
            val real = Pocketville.realClock()
            val jump = abs(real - town.clock)
            town.clock = real
            if (jump > 45.0 && ready) town.settleAll()
        }
    }

    LaunchedEffect(town) {
        var last = 0L; var lastSlot = Long.MIN_VALUE
        var backCam = Float.NaN; var backAcc = 0f
        while (true) {
            withFrameNanos { n ->
                if (last == 0L) last = n - 33_333_333L
                PreviewClock.frame(n)
                val slot = PreviewClock.slot(n, PreviewClock.cap)
                if (!ready && viewW > 0f && viewH > 0f) {
                    // first look: everyone where their day has them right now
                    town.layout(viewH)
                    town.clock = Pocketville.realClock()
                    town.settleAll()
                    up = town.awakeCount()
                    if (camX < 0f) camX = clampCam(town.lotOf(Place.SQUARE).cx - viewW / 2f)
                    ready = true
                } else if (ready && !town.fast && Pocketville.lastSeen > 0L && System.currentTimeMillis() - Pocketville.lastSeen > 20 * 60_000L) {
                    // back after a long while: everyone's moved on with their day
                    town.clock = Pocketville.realClock(); town.settleAll(); up = town.awakeCount()
                    Pocketville.lastSeen = System.currentTimeMillis()
                }
                Pocketville.focus?.let { id ->
                    if (ready) {
                        Pocketville.focus = null
                        town.byId[id]?.let { f ->
                            selected = id; follow = !f.inside
                            val x = if (f.inside) (f.insideLot ?: f.lot)?.cx ?: f.pet.x else f.pet.x
                            camX = clampCam(x - viewW / 2f); target = null; flingV = 0f
                        }
                    }
                }
                if (slot != lastSlot && ready) {
                    lastSlot = slot
                    val dt = ((n - last) / 1e9f).coerceIn(0f, 0.1f); last = n
                    if (!town.fast) town.clock = Pocketville.realClock()
                    // the camera: a fling that slows, a glide to a place, or following someone
                    val f = selected?.let { town.byId[it] }
                    if (follow && f != null && !f.inside) target = clampCam(f.pet.x - viewW / 2f)
                    val tg = target
                    if (tg != null) {
                        camX += (tg - camX) * (dt * 4.5f).coerceAtMost(1f)
                        if (abs(tg - camX) < 1f && !follow) target = null
                    } else if (abs(flingV) > 5f) {
                        camX = clampCam(camX + flingV * dt)
                        flingV *= exp(-dt * 3.2f)
                    }
                    camX = clampCam(camX)
                    Pocketville.camX = camX
                    town.step(dt, camX, camX + viewW)
                    Pocketville.lastSeen = System.currentTimeMillis()
                    dtLast = dt
                    backAcc += dt
                    if (slot % 3L == 0L || abs(camX - backCam) > 0.5f || backCam.isNaN()) {
                        backDt = backAcc.coerceAtMost(0.3f); backAcc = 0f; backCam = camX
                        backTick.longValue = n
                    }
                    if (town.newsVersion != newsV) newsV = town.newsVersion
                    if (slot % 30L == 0L) up = town.awakeCount()
                    tick.longValue = n
                }
            }
        }
    }

    // the town itself: the sky far off and softly out of focus, the street up close
    val scene: @Composable (Modifier) -> Unit = { m ->
        Box(m.background(Color(0xFF9ED6F7)).onSizeChanged { viewW = it.width.toFloat(); viewH = it.height.toFloat() }) {
            // far away, softly out of focus, like looking at a little model town through a camera
            val soft = with(LocalDensity.current) { 2.2.dp.toPx() }
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        clip = true
                        if (Build.VERSION.SDK_INT >= 31) renderEffect = BlurEffect(soft, soft, TileMode.Clamp)
                    },
            ) {
                backTick.longValue
                if (ready) drawIntoCanvas { painter.drawBackdrop(it.asAndroid(), town, Pocketville.camX.coerceAtLeast(0f), size.width, size.height, backDt) }
            }
            // up close and sharp: the street and everyone on it
            Canvas(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { clip = true }
                    .pointerInput(Unit) {
                        val vt = VelocityTracker()
                        detectHorizontalDragGestures(
                            onDragStart = { vt.resetTracking(); flingV = 0f; target = null; follow = false },
                            onDragEnd = { flingV = -vt.calculateVelocity().x },
                            onDragCancel = { flingV = 0f },
                        ) { change, dx ->
                            vt.addPosition(change.uptimeMillis, change.position)
                            camX = clampCam(camX - dx)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures { pos ->
                            val f = town.folkAt(pos.x + camX, pos.y)
                            selected = f?.id
                            follow = f != null
                        }
                    },
            ) {
                tick.longValue
                if (!ready) return@Canvas
                town.layout(size.height)
                drawIntoCanvas { painter.drawStreet(it.asAndroid(), town, camX, size.width, size.height, selected, dtLast) }
            }
        }
    }
    // who you tapped, or what's happening around town
    val card: @Composable () -> Unit = {
        AnimatedContent(
            selected, label = "worldcard",
            transitionSpec = { (fadeIn() + slideInVertically { it / 3 }) togetherWith (fadeOut() + slideOutVertically { it / 3 }) },
        ) { id ->
            val f = id?.let { town.byId[it] }
            if (f != null) FolkCard(town, f, tick.longValue, follow,
                onFollow = { follow = !follow; if (follow) goTo(f.pet.x) },
                onClose = { selected = null; follow = false },
                onPick = { o -> selected = o.id; follow = true; goTo(o.pet.x) },
            )
            else NewsCard(town, newsV, up,
                onGo = { n ->
                    val who = n.ids.firstNotNullOfOrNull { town.byId[it] }
                    if (who != null && !who.inside) { selected = who.id; follow = true; goTo(who.pet.x) } else goTo(town.lotOf(n.place).cx)
                },
                onFolk = { o -> selected = o.id; follow = true; goTo(o.pet.x) },
            )
        }
    }

    if (wideMac) {
        // a Mac: the town gets the whole canvas; everything about it sits in a panel at the side, like a map app
        Row(Modifier.fillMaxSize()) {
            scene(Modifier.weight(1f).fillMaxHeight())
            Column(Modifier.width(360.dp).fillMaxHeight().background(Ink.cream).verticalScroll(rememberScrollState()).padding(20.dp)) {
                Text(hd("Pocketville"), style = Type.h1, color = Ink.ink)
                Text(if (up == 0) "Everyone's asleep" else "$up of ${town.folks.size} up and about", style = Type.small, color = Ink.soft)
                SpacerH(12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val mn = town.minuteOfDay
                    Pill("${painter.phase(mn)} ${hhmm(mn)}", Ink.card, Ink.ink)
                    SpacerW(8.dp)
                    Pill(if (fast) "⏩ Fast" else "● Live", if (fast) Ink.sun else Ink.strong, if (fast) Ink.onSun else Ink.onStrong, Modifier.squishy { fast = !fast })
                }
                SpacerH(18.dp)
                card()
                SpacerH(22.dp)
                SectionTitle("Places", sub = "Click one to go there")
                SpacerH(10.dp)
                PlaceFlow(town, newsV) { p -> selected = null; follow = false; goTo(town.lotOf(p).cx) }
            }
        }
        return
    }

    Box(Modifier.fillMaxSize()) {
        scene(Modifier.fillMaxSize())

        // top: the town's name, the time, and live or fast
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color(0x8C1A1426), 0.55f to Color(0x661A1426), 1f to Color.Transparent))
                .statusBarsPadding().padding(top = 10.dp, bottom = 14.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(hd("Pocketville"), style = Type.h2.copy(shadow = lift), color = Color.White)
                    Text(if (up == 0) "Everyone's asleep" else "$up of ${town.folks.size} up and about", style = Type.small.copy(shadow = lift), color = Color.White)
                }
                val mn = town.minuteOfDay
                Pill("${painter.phase(mn)} ${hhmm(mn)}", Color.White.copy(alpha = 0.92f), Color(0xFF2B2235))
                SpacerW(8.dp)
                Pill(if (fast) "⏩ Fast" else "● Live", if (fast) Ink.sun else Color(0xFF2B2235).copy(alpha = 0.78f), if (fast) Ink.onSun else Color.White,
                    Modifier.squishy { fast = !fast })
            }
            SpacerH(10.dp)
            PlaceChips(town, newsV) { p -> selected = null; follow = false; goTo(town.lotOf(p).cx) }
        }

        // bottom: who you tapped, or what's happening around town
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 92.dp)) { card() }
    }
}

private val lift = Shadow(Color(0x99000000), Offset(0f, 2f), 10f)

@Composable
private fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Box(modifier.clip(Shapes.pill).background(bg).padding(horizontal = 12.dp, vertical = 7.dp)) {
        Text(text, style = Type.small, color = fg, maxLines = 1)
    }
}

@Composable
private fun PlaceChips(town: Town, newsV: Int, onPick: (Place) -> Unit) {
    val list = rememberLazyListState()
    LazyRow(state = list, contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Place.entries) { p ->
            val live = remember(newsV) { town.encounters.any { it.place == p && it.phase in 1..2 } }
            Row(
                Modifier.squishy { onPick(p) }.clip(Shapes.pill).background(Color.White.copy(alpha = 0.9f)).padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(p.emoji, style = Type.small)
                SpacerW(5.dp)
                Text(p.label, style = Type.small, color = Color(0xFF2B2235), maxLines = 1)
                if (live) { SpacerW(6.dp); Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE05A5A))) }
            }
        }
    }
}

/** The places in the town, wrapped across the Mac's side panel. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PlaceFlow(town: Town, newsV: Int, onPick: (Place) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (p in Place.entries) {
            val live = remember(newsV) { town.encounters.any { it.place == p && it.phase in 1..2 } }
            Row(
                Modifier.squishy { onPick(p) }.themedEdge(Shapes.pill).clip(Shapes.pill).background(Ink.card).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(p.emoji, style = Type.small)
                SpacerW(5.dp)
                Text(p.label, style = Type.small, color = Ink.ink, maxLines = 1)
                if (live) { SpacerW(6.dp); Box(Modifier.size(7.dp).clip(CircleShape).background(Color(0xFFE05A5A))) }
            }
        }
    }
}

@Composable
private fun NewsCard(town: Town, newsV: Int, up: Int, onGo: (News) -> Unit, onFolk: (Folk) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val items = remember(newsV) { town.news.take(if (open) 6 else 1) }
    val more = remember(newsV, open) { town.news.take(6) }
    // late at night (or before the day's first news): who's still out, so there's always somewhere to go
    val quiet = up * 4 < town.folks.size || town.news.isEmpty()
    val owls = remember(newsV, up, open) { if (quiet) town.folks.filter { !it.inside && it.settled }.sortedBy { it.idx }.take(if (open) 3 else 1) else emptyList() }
    Column(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card).animateContentSize().padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().squishy { open = !open }) {
            LiveDot()
            SpacerW(8.dp)
            Text(hd("Happening now"), style = Type.tiny, color = Ink.soft, modifier = Modifier.weight(1f))
            Text(if (open) "Less" else "More", style = Type.tiny, color = Ink.accentText)
        }
        SpacerH(8.dp)
        val shown = if (open) more else items
        if (quiet) {
            Text(
                if (up * 4 < town.folks.size) "Most of Pocketville is tucked up in bed 🌙" else "The day's only just begun here.",
                style = Type.body, color = Ink.ink,
            )
            Text(
                if (owls.isEmpty()) "Everyone's indoors. Drag around and listen to the town breathe, or try ⏩ Fast to skip to morning."
                else "Still up:", style = Type.small, color = Ink.soft,
            )
            for (o in owls) {
                SpacerH(8.dp)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().squishy { onFolk(o) }) {
                    val face = rememberFace(o.member, 38)
                    Box(Modifier.size(38.dp).clip(CircleShape).background(Ink.sky.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                        if (face != null) Image(face, null, Modifier.size(38.dp))
                    }
                    SpacerW(10.dp)
                    Column(Modifier.weight(1f)) {
                        Text(o.name, style = Type.body, color = Ink.ink, maxLines = 1)
                        Text(town.activity(o), style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SpacerW(8.dp)
                    Text("Go", style = Type.small, color = Ink.accentText)
                }
            }
            if (open && shown.isNotEmpty()) SpacerH(12.dp)
        } else if (shown.isEmpty()) Text("The town is quiet right now. Drag to look around, or tap someone to say hi.", style = Type.body, color = Ink.ink)
        // when it's quiet, old news waits behind "More"
        for ((i, n) in (if (quiet && !open) emptyList() else shown).withIndex()) {
            if (i > 0) SpacerH(8.dp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().squishy { onGo(n) }) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(if (n.good) Ink.mint.copy(alpha = 0.35f) else Ink.accent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                    Text(n.emoji, style = Type.body)
                }
                SpacerW(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(n.text, style = Type.body, color = Ink.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text("${n.place.label} · ${hhmm(n.minute.toFloat())}", style = Type.small, color = Ink.soft)
                }
                SpacerW(8.dp)
                Text("Go", style = Type.small, color = Ink.accentText)
            }
        }
    }
}

@Composable
private fun LiveDot() {
    val pulse = rememberInfiniteTransition(label = "live")
    val a by pulse.animateFloat(0.35f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(9.dp).graphicsLayer { alpha = a }.clip(CircleShape).background(Color(0xFFE05A5A)))
}

@Composable
private fun FolkCard(town: Town, f: Folk, tick: Long, following: Boolean, onFollow: () -> Unit, onClose: () -> Unit, onPick: (Folk) -> Unit) {
    val nav = LocalNav.current
    val face = rememberFace(f.member, 56)
    val pack = remember(f.id) { Packs.packOf(f.id) }
    val now = remember(tick / 500_000_000L) { town.activity(f) }
    val next = remember(tick / 2_000_000_000L) { town.nextBlock(f) }
    val ties = remember(f.id) {
        Ties.of(f.id).mapNotNull { b -> town.byId[Ties.otherOf(b, f.id)]?.let { it to b } }
            .sortedBy { (_, b) -> when (b.tie) { Tie.BEEF -> 0; Tie.BEST_FRIENDS -> 1; Tie.RIVALS -> 2; Tie.FAMILY -> 3; Tie.MENTOR -> 4; Tie.FRIENDS -> 5 } }
    }
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(Shapes.r(14)).background((pack?.tint() ?: Ink.sky).copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                if (face != null) Image(face, null, Modifier.size(48.dp))
            }
            SpacerW(10.dp)
            Column(Modifier.weight(1f)) {
                Text(f.name, style = Type.h3, color = Ink.ink, maxLines = 1)
                Text(f.bio.role, style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            SpacerW(6.dp)
            Box(
                Modifier.clip(Shapes.pill).background(if (following) Ink.sun else Ink.line.copy(alpha = 0.5f)).squishy(onClick = onFollow)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
            ) { Text(if (following) "Following" else "Follow", style = Type.small, color = if (following) Ink.onSun else Ink.ink, maxLines = 1) }
            SpacerW(6.dp)
            Box(Modifier.size(32.dp).clip(CircleShape).background(Ink.line.copy(alpha = 0.5f)).squishy(onClick = onClose), contentAlignment = Alignment.Center) {
                Text("✕", style = Type.small, color = Ink.ink)
            }
        }
        SpacerH(8.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiveDot(); SpacerW(8.dp)
                    Text(now, style = Type.body, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (next != null) {
                    val nm = (next.start % 1440).toFloat()
                    Text("Next: ${hhmm(nm)} · ${next.doing.label} at ${next.place.label}", style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            SpacerW(8.dp)
            Box(
                Modifier.clip(Shapes.pill).background(Ink.strong).squishy { nav.navigate("care/${f.id}") }.padding(horizontal = 12.dp, vertical = 8.dp),
            ) { Text("Their story", style = Type.small, color = Ink.onStrong, maxLines = 1) }
        }
        if (ties.isNotEmpty()) {
            SpacerH(8.dp)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(ties.take(8), key = { it.first.id }) { (o, b) ->
                    val bad = !b.tie.good
                    Row(
                        Modifier.clip(Shapes.pill)
                            .background(if (bad) Color(0xFFFFE1DC) else Color(0xFFDFF5EA))
                            .border(1.dp, if (bad) Color(0xFFE59A8E) else Color(0xFF8FD1B0), Shapes.pill)
                            .squishy { if (!o.inside) onPick(o) }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(if (b.tie == Tie.BEEF) "💢" else if (b.tie == Tie.RIVALS) "⚡" else if (b.tie == Tie.FAMILY) "🏠" else if (b.tie == Tie.MENTOR) "⭐" else "💛", style = Type.tiny)
                        SpacerW(4.dp)
                        Text("${o.name} · ${Ties.label(b, f.id).lowercase()}", style = Type.tiny, color = Color(0xFF2B2235), maxLines = 1)
                    }
                }
            }
        }
    }
}
