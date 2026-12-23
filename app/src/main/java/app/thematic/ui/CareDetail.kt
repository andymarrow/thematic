package app.thematic.ui

import app.thematic.core.Store
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.CareResult
import app.thematic.core.CareState
import app.thematic.core.Memory
import app.thematic.share.ShareCard
import app.thematic.share.Win
import app.thematic.core.Need
import app.thematic.core.Snack
import app.thematic.core.Toy
import app.thematic.engine.Act
import app.thematic.engine.Engine
import app.thematic.engine.FxKind
import app.thematic.engine.Portrait
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

/*
 * One character's own care page.
 *
 *   header      name, level + thin XP bar, streak
 *   stage       the character in its little room, saying what it wants
 *   gauges      Food / Bath / Play (+ Workout when chubby): each gauge IS the button
 *   tray        what you can do for that need, right under your thumb
 *   memories    polaroids of things you did together; locked ones hint how to get them
 */

private const val REPS = 10
private const val SCRUB_DP = 2600f // finger travel on the body for a full scrub

fun Need.color() = Color(hue)

@Composable
fun CareDetail(id: String, start: String? = null) {
    val nav = LocalNav.current
    val member = remember(id) { Packs.member(id) }
    if (member == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val pack = remember(id) { Packs.packOf(id) ?: Packs.all.first() }
    val tint = pack.tint()
    val version by Care.version.collectAsState()
    var minute by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(20_000); minute++ } }
    val c = remember(version, minute) { Care.get(id) }
    val engine = rememberPinnedEngine("care-detail-$id", listOf(member), 112f)
    // on their own page they're awake and paying attention to you
    remember(engine) { engine.config = engine.config.copy(disabled = setOf(Act.SLEEP)); 0 }
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val share = LocalShare.current

    var mode by rememberSaveable { mutableStateOf(start?.let { runCatching { Need.valueOf(it) }.getOrNull() } ?: c.mostUrgent() ?: Need.FOOD) }
    var scrub by remember { mutableFloatStateOf(0f) }
    var rinsing by remember { mutableStateOf(false) }
    val foam = remember { mutableStateListOf<Offset>() }
    val foamAlpha = remember { Animatable(1f) }
    var reps by remember { mutableIntStateOf(0) }
    var lastAction by remember { mutableLongStateOf(0L) }
    var busyUntil by remember { mutableLongStateOf(0L) }

    // what just happened, for the little celebrations
    var burstId by remember { mutableIntStateOf(0) }
    var burst by remember { mutableStateOf<CareResult?>(null) }
    var levelUp by remember { mutableStateOf<Int?>(null) }
    var shownMemory by remember { mutableStateOf<Pair<Memory, Boolean>?>(null) } // (memory, newly unlocked)

    fun pet() = engine.pets.firstOrNull()
    // may this account talk with its floofs? (asked once)
    LaunchedEffect(Unit) { runCatching { app.thematic.net.Voice.check() } }
    fun celebrate(r: CareResult) {
        lastAction = System.currentTimeMillis()
        burst = r; burstId++
        if (r.leveledTo != null) {
            levelUp = r.leveledTo
            pet()?.let { engine.perform(it, Act.CELEBRATE, 2.4f); engine.sparkle(it, FxKind.STAR, 9) }
        }
        r.memories.firstOrNull()?.let { m -> scope.launch { delay(1500); shownMemory = m to true } }
    }

    // the character wears its state: grubby, round, hungry
    LaunchedEffect(c, scrub) {
        pet()?.let {
            it.hunger = max(c.food, 46f) // the page feeds through the tray, not by tapping
            it.energy = 95f
            it.joy = c.fun_; it.chub = c.chub
            it.dirt = c.dirt * (1f - scrub)
        }
    }
    // and now and then shows how it feels, without being asked
    LaunchedEffect(engine) {
        while (true) {
            delay(6500)
            val p = pet() ?: continue
            if (System.currentTimeMillis() - lastAction < 6000) continue
            val s = Care.get(id)
            when (s.wish().first) {
                Need.FOOD -> engine.perform(p, Act.HUNGRY, 2.4f)
                Need.CLEAN -> engine.perform(p, if (s.clean < 25f) Act.SAD else Act.THINK, 2.2f)
                Need.FUN -> engine.perform(p, Act.BORED, 2.4f)
                Need.FIT -> engine.perform(p, Act.STUFFED, 2.2f)
                null -> if (s.food >= 92f) engine.perform(p, Act.STUFFED, 2.2f)
            }
        }
    }
    // after a finished workout leaves them fit, the workout tray steps aside
    LaunchedEffect(c.chubby) { if (!c.chubby && mode == Need.FIT) { delay(2600); mode = Need.FUN; reps = 0 } }
    LaunchedEffect(mode) {
        if (mode != Need.CLEAN) { scrub = 0f; foam.clear(); foamAlpha.snapTo(1f) }
        if (mode != Need.FIT) reps = 0
    }

    fun feed(s: Snack) {
        val now = System.currentTimeMillis()
        if (now < busyUntil) return
        busyUntil = now + 900
        val p = pet() ?: return
        val r = Care.feed(member, s)
        engine.serve(p, s.prop)
        celebrate(r)
        if (r.note?.startsWith("Too full") == true) scope.launch { delay(2400); engine.perform(p, Act.STUFFED, 2.6f) }
    }

    fun play(t: Toy) {
        val now = System.currentTimeMillis()
        if (now < busyUntil) return
        busyUntil = now + 1500
        val p = pet() ?: return
        when (t) {
            Toy.BALL -> { engine.hop(p, 60f); scope.launch { delay(450); engine.perform(p, Act.PLAY, 2.2f); engine.sparkle(p, FxKind.STAR, 5) } }
            Toy.YARN -> engine.perform(p, Act.PLAY, 2.8f, t.prop)
            Toy.MUSIC -> engine.perform(p, Act.DANCE, 3.2f)
        }
        celebrate(Care.play(member, t))
    }

    fun rub(pos: Offset, dist: Float) {
        if (scrub >= 1f) return
        val p = pet() ?: return
        if (engine.petAt(pos.x, pos.y) == null) return
        scrub = (scrub + dist / (SCRUB_DP * density)).coerceAtMost(1f)
        lastAction = System.currentTimeMillis()
        if (foam.isEmpty() || (foam.last() - pos).getDistance() > 14f * density) {
            foam += pos
            if (foam.size > 70) foam.removeAt(0)
        }
        if (p.act != Act.BATH) engine.perform(p, Act.BATH, 3f)
        if (Math.random() < 0.18) engine.bubbles(p, 1)
    }

    fun rinse() {
        val p = pet() ?: return
        if (rinsing) return
        rinsing = true
        scope.launch {
            launch { delay(500); foamAlpha.animateTo(0f, tween(1100)) }
            repeat(7) { engine.rinse(p); delay(200) }
            foam.clear(); foamAlpha.snapTo(1f)
            scrub = 0f; rinsing = false
            val r = Care.wash(member)
            engine.perform(p, Act.GIGGLE, 2f); engine.sparkle(p, FxKind.SPARK, 10)
            celebrate(r)
        }
    }

    fun jump() {
        val p = pet() ?: return
        if (reps >= REPS || p.mode != app.thematic.engine.Mode.PERCH) return
        engine.hop(p)
        reps++
        lastAction = System.currentTimeMillis()
        if (reps == REPS) scope.launch {
            delay(500)
            val r = Care.workout(member, REPS)
            engine.perform(p, Act.CELEBRATE, 2.4f)
            celebrate(r)
            delay(1800); reps = 0
        }
    }

    if (wideMac) {
        // a Mac: who they are and what you do for them stay on the left, in view; all about them scrolls on the right
        Box(Modifier.fillMaxSize().background(Ink.cream)) {
            Row(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1.15f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                    Header(member, c, tint) { nav.popBackStack() }
                    SpacerH(14.dp)
                    Stage(
                        engine, c, tint, mode, scrub, rinsing, foam, foamAlpha.value, reps, burstId, burst, levelUp,
                        onRub = ::rub,
                        onLevelShown = { levelUp = null },
                        onShareLevel = { lv -> share(ShareCard.Achievement(Win.LEVEL, lv, member, time = System.currentTimeMillis())) },
                    )
                    SpacerH(16.dp)
                    Gauges(c, mode) { mode = it }
                    SpacerH(14.dp)
                    Tray(member, c, mode, scrub, reps, onFeed = ::feed, onPlay = ::play, onRinse = ::rinse, onJump = ::jump)
                }
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 28.dp)) {
                    TheirStory(member, tint)
                    SpacerH(26.dp)
                    Wardrobe(member, tint)
                    SpacerH(26.dp)
                    PersonalityAndFriends(member, tint)
                    SpacerH(26.dp)
                    Memories(member, c, tint) { m -> shownMemory = m to false }
                    SpacerH(22.dp)
                    About(member, c)
                }
            }
            MemorySheet(member, shownMemory, tint) { shownMemory = null }
        }
        return
    }

    Box(Modifier.fillMaxSize().background(Ink.cream)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 18.dp).padding(bottom = 28.dp),
        ) {
            SpacerH(10.dp)
            Header(member, c, tint) { nav.popBackStack() }
            SpacerH(14.dp)
            Stage(
                engine, c, tint, mode, scrub, rinsing, foam, foamAlpha.value, reps, burstId, burst, levelUp,
                onRub = ::rub,
                onLevelShown = { levelUp = null },
                onShareLevel = { lv -> share(ShareCard.Achievement(Win.LEVEL, lv, member, time = System.currentTimeMillis())) },
            )
            SpacerH(16.dp)
            Gauges(c, mode) { mode = it }
            SpacerH(14.dp)
            Tray(member, c, mode, scrub, reps, onFeed = ::feed, onPlay = ::play, onRinse = ::rinse, onJump = ::jump)
            SpacerH(26.dp)
            TheirStory(member, tint)
            SpacerH(26.dp)
            Wardrobe(member, tint)
            SpacerH(26.dp)
            PersonalityAndFriends(member, tint)
            SpacerH(26.dp)
            Memories(member, c, tint) { m -> shownMemory = m to false }
            SpacerH(22.dp)
            About(member, c)
        }
        MemorySheet(member, shownMemory, tint) { shownMemory = null }
    }
}

// ---------------------------------------------------------------- header

@Composable
private fun Header(member: Member, c: CareState, tint: Color, onBack: () -> Unit) {
    val lv = c.level
    val from = Care.xpFor(lv); val to = Care.xpFor(lv + 1)
    val f by animateFloatAsState(((c.xp - from).toFloat() / (to - from)).coerceIn(0.03f, 1f), spring(dampingRatio = 0.7f), label = "xp")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(46.dp).themedEdge(CircleShape).clip(if (Themes.current.pillRound) CircleShape else Shapes.r(14)).background(Ink.card).squishy(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { BackArrow(Ink.ink) }
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Text(hd(member.name), style = Type.h1, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Lv $lv", style = Type.small, color = Ink.ink)
                SpacerW(8.dp)
                Box(Modifier.weight(1f, fill = false).widthIn(max = 96.dp).fillMaxWidth().height(8.dp).clip(Shapes.pill).background(if (Ink.hard) Ink.cream else Ink.line).then(if (Ink.hard) Modifier.border(1.5.dp, Ink.line, Shapes.pill) else Modifier)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(Shapes.pill).background(Ink.sun))
                }
                SpacerW(8.dp)
                Text("${c.xp - from}/${to - from} XP", style = Type.tiny, color = Ink.soft, maxLines = 1, softWrap = false)
            }
        }
        // talking out loud: for the people the admin picked
        if (app.thematic.net.Voice.on) { TalkButton(member); SpacerW(8.dp) }
        val share = LocalShare.current
        ShareButton {
            val days = if (c.born <= 0L) 1 else ((System.currentTimeMillis() - c.born) / 86_400_000L).toInt() + 1
            share(ShareCard.Character(member, c.level, days))
        }
        SpacerW(8.dp)
        StreakChip()
    }
}

@Composable
fun BackArrow(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(20.dp)) {
        val w = 2.6.dp.toPx()
        val p = Path().apply {
            moveTo(size.width * 0.52f, size.height * 0.18f)
            lineTo(size.width * 0.2f, size.height * 0.5f)
            lineTo(size.width * 0.52f, size.height * 0.82f)
            moveTo(size.width * 0.22f, size.height * 0.5f)
            lineTo(size.width * 0.84f, size.height * 0.5f)
        }
        drawPath(p, color, style = Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@Composable
fun StreakChip(modifier: Modifier = Modifier) {
    @Suppress("UNUSED_VARIABLE") val v = Care.version.collectAsState().value
    val n = Care.streakNow()
    Row(
        modifier.themedEdge(Shapes.pill).clip(Shapes.pill).background(Ink.card).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("🔥", style = Type.body, modifier = Modifier.graphicsLayer { alpha = if (n > 0) 1f else 0.4f })
        SpacerW(4.dp)
        Text("$n", style = Type.h3, color = if (n > 0) Ink.ink else Ink.soft)
    }
}

// ---------------------------------------------------------------- stage

@Composable
private fun Stage(
    engine: Engine, c: CareState, tint: Color, mode: Need, scrub: Float, rinsing: Boolean, foam: List<Offset>, foamAlpha: Float, reps: Int,
    burstId: Int, burst: CareResult?, levelUp: Int?,
    onRub: (Offset, Float) -> Unit, onLevelShown: () -> Unit, onShareLevel: (Int) -> Unit = {},
) {
    val density = LocalDensity.current.density
    val shape = Shapes.r(30)
    val wallTop = if (Ink.dark) lerp(Ink.card, tint, 0.22f) else lerp(Color.White, tint, 0.42f)
    val wallBot = if (Ink.dark) lerp(Ink.card, tint, 0.12f) else lerp(Color.White, tint, 0.22f)
    val floor = if (Ink.dark) lerp(Ink.card, Color.Black, 0.25f) else lerp(wallBot, tint, 0.55f)
    val rug = if (Ink.dark) tint.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.55f)
    val dot = if (Ink.dark) Color.White.copy(alpha = 0.04f) else Color.White.copy(alpha = 0.45f)
    val bathing = mode == Need.CLEAN && scrub < 1f
    Box(Modifier.fillMaxWidth().height(310.dp).themedEdge(shape, emphasis = true).clip(shape)) {
        EngineView(
            engine,
            Modifier.fillMaxSize().then(
                if (bathing) Modifier.pointerInput(engine) {
                    detectDragGestures { ch, drag -> ch.consume(); onRub(ch.position, drag.getDistance()) }
                } else Modifier,
            ),
            interactive = !bathing,
            maxFps = 60,
            onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 112f, sz.height * 0.84f) },
            background = { room(wallTop, wallBot, floor, rug, dot) },
            foreground = { foam(foam, foamAlpha, density) },
        )
        // what they'd like, in their own words
        val say: Pair<Need?, String>? = when {
            rinsing -> null to "Brr! Water!"
            mode == Need.CLEAN && scrub >= 1f -> Need.CLEAN to "All bubbly! Rinse me?"
            mode == Need.CLEAN && scrub > 0f -> null to "Hehe, that tickles!"
            mode == Need.FIT && reps in 1 until REPS -> Need.FIT to "${REPS - reps} more! Huff…"
            else -> null
        }
        Bubble(c, say, Modifier.align(Alignment.TopStart).padding(14.dp))
        if (rinsing) Text("🚿", fontSize = 40.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 44.dp).rotate(-20f))
        // scrub progress + hint
        if (mode == Need.CLEAN) {
            ScrubPill(scrub, Modifier.align(Alignment.TopEnd).padding(14.dp))
            if (scrub == 0f) GhostHand(Modifier.align(Alignment.Center).offset(y = 30.dp))
        }
        if (mode == Need.FIT) RepCounter(reps, Modifier.align(Alignment.TopEnd).padding(14.dp))
        XpFloat(burstId, burst, Modifier.align(Alignment.Center).offset(x = 78.dp, y = (-34).dp))
        ConfettiBurst(levelUp, Modifier.fillMaxSize())
        AnimatedVisibility(
            levelUp != null, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp),
            enter = scaleIn(spring(dampingRatio = 0.5f)) + fadeIn(), exit = fadeOut(),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag("⭐  Level ${levelUp ?: 1}!", Ink.sun, modifier = Modifier.scale(1.3f))
                SpacerW(18.dp)
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(Ink.sun).squishy { levelUp?.let(onShareLevel) }.testTag("share-level"),
                    contentAlignment = Alignment.Center,
                ) { ShareGlyph(Ink.onSun, Modifier.scale(0.85f)) }
            }
            LaunchedEffect(levelUp) { delay(4200); onLevelShown() }
        }
    }
}

private fun DrawScope.room(wallTop: Color, wallBot: Color, floor: Color, rug: Color, dot: Color) {
    val floorY = size.height * 0.74f
    drawRect(Brush.verticalGradient(listOf(wallTop, wallBot), endY = floorY))
    // soft polka dots on the wall
    val step = 34.dp.toPx()
    var y = step * 0.6f; var row = 0
    while (y < floorY - 10f) {
        var x = if (row % 2 == 0) step * 0.5f else step
        while (x < size.width) { drawCircle(dot, 3.dp.toPx(), Offset(x, y)); x += step }
        y += step * 0.8f; row++
    }
    // a skirting line and the floor
    drawRect(floor, Offset(0f, floorY), Size(size.width, size.height - floorY))
    drawRect(Color.Black.copy(alpha = 0.06f), Offset(0f, floorY), Size(size.width, 3.dp.toPx()))
    // the rug they sit on
    val cx = size.width / 2f; val cy = size.height * 0.85f
    drawOval(rug, Offset(cx - size.width * 0.27f, cy - 16.dp.toPx()), Size(size.width * 0.54f, 32.dp.toPx()))
    drawOval(Color.Black.copy(alpha = 0.10f), Offset(cx - 44.dp.toPx(), cy - 6.dp.toPx()), Size(88.dp.toPx(), 12.dp.toPx()))
}

private fun DrawScope.foam(foam: List<Offset>, a: Float, density: Float) {
    if (foam.isEmpty() || a <= 0f) return
    foam.forEachIndexed { i, o ->
        val r = (9f + (i * 37 % 9)) * density
        drawCircle(Color(0xFFB9E4FF).copy(alpha = 0.5f * a), r + 1.5f * density, o + Offset(0f, 1.5f * density))
        drawCircle(Color.White.copy(alpha = 0.92f * a), r, o)
        drawCircle(Color.White.copy(alpha = a), r * 0.28f, o + Offset(-r * 0.35f, -r * 0.35f))
    }
}

@Composable
private fun Bubble(c: CareState, say: Pair<Need?, String>?, modifier: Modifier) {
    val (need, text) = say ?: c.wish()
    // (drawn on the processor, endless little motions cost the whole window every frame: they hold still)
    val y = if (PreviewClock.spare) 0.5f else rememberInfiniteTransition(label = "bob")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bobY").value
    AnimatedContent(text, modifier.offset(y = (y * 3f).dp), transitionSpec = { (scaleIn(initialScale = 0.8f) + fadeIn()) togetherWith fadeOut() }, label = "wish") { t ->
        Column {
            Row(
                Modifier.themedEdge(Shapes.r(18)).clip(Shapes.r(18)).background(if (Ink.dark) Ink.paper else Color.White).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (need != null) { Text(need.emoji, style = Type.body); SpacerW(6.dp) }
                Text(t, style = Type.small, color = Ink.ink)
            }
            Row(Modifier.padding(start = 22.dp, top = 3.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (Ink.dark) Ink.paper else Color.White))
            }
            Row(Modifier.padding(start = 32.dp, top = 2.dp)) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(if (Ink.dark) Ink.paper else Color.White))
            }
        }
    }
}

@Composable
private fun ScrubPill(f: Float, modifier: Modifier) {
    val a by animateFloatAsState(f, spring(dampingRatio = 0.8f), label = "scrub")
    Box(modifier.width(112.dp).height(30.dp).clip(Shapes.pill).background(Color.White.copy(alpha = if (Ink.dark) 0.14f else 0.75f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(a.coerceAtLeast(0.001f)).clip(Shapes.pill).background(Need.CLEAN.color()))
        Text(if (f >= 1f) "Ready to rinse" else "Scrub ${(f * 100).toInt()}%", style = Type.tiny, color = if (Ink.dark) Ink.ink else Color(0xFF173B57), modifier = Modifier.align(Alignment.Center))
    }
}

@Composable
private fun GhostHand(modifier: Modifier) {
    val t = rememberInfiniteTransition(label = "hand")
    val x by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "hx")
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("👆", fontSize = 34.sp, modifier = Modifier.offset(x = (x * 28f).dp).graphicsLayer { alpha = 0.85f })
        Text("Rub to scrub", style = Type.tiny, color = Color.White, modifier = Modifier.clip(Shapes.pill).background(Color.Black.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 3.dp))
    }
}

@Composable
private fun RepCounter(reps: Int, modifier: Modifier) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(reps) { if (reps > 0) { pop.snapTo(1.35f); pop.animateTo(1f, spring(dampingRatio = 0.4f)) } }
    Column(
        modifier.clip(Shapes.r(18)).background(Color.White.copy(alpha = if (Ink.dark) 0.12f else 0.8f)).padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("$reps", style = Type.h1, color = Ink.ink, modifier = Modifier.scale(pop.value))
        Text("of $REPS jumps", style = Type.tiny, color = Ink.soft)
    }
}

@Composable
private fun XpFloat(id: Int, r: CareResult?, modifier: Modifier) {
    val prog = remember { Animatable(1f) }
    LaunchedEffect(id) { if (id > 0) { prog.snapTo(0f); prog.animateTo(1f, tween(1700, easing = LinearEasing)) } }
    val p = prog.value
    if (r == null || p >= 1f) return
    val rise = FastOutSlowInEasing.transform((p / 0.5f).coerceAtMost(1f))
    val alpha = if (p < 0.75f) 1f else 1f - (p - 0.75f) / 0.25f
    Column(modifier.offset(y = (-rise * 34f).dp).graphicsLayer { this.alpha = alpha; scaleX = 0.8f + 0.2f * rise; scaleY = scaleX }, horizontalAlignment = Alignment.CenterHorizontally) {
        if (r.xp > 0) Tag("+${r.xp} XP", Ink.sun, modifier = Modifier.scale(1.25f))
        if (r.note != null) {
            SpacerH(8.dp)
            Text(r.note, style = Type.small, color = Ink.ink, modifier = Modifier.clip(Shapes.pill).background(if (Ink.dark) Ink.paper else Color.White).padding(horizontal = 12.dp, vertical = 6.dp))
        }
    }
}

// ---------------------------------------------------------------- gauges

@Composable
private fun Gauges(c: CareState, mode: Need, onPick: (Need) -> Unit) {
    val needs = if (c.chubby) Need.entries.toList() else listOf(Need.FOOD, Need.CLEAN, Need.FUN)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        needs.forEach { n -> Gauge(n, c.value(n), c.word(n), n == mode, c.low(n)) { onPick(n) } }
    }
}

/** A round meter that fills like a glass of juice. Tap it to care for that need. */
@Composable
private fun Gauge(n: Need, value: Float, word: String, selected: Boolean, low: Boolean, onClick: () -> Unit) {
    val hue = n.color()
    val level by animateFloatAsState((value / 100f).coerceIn(0f, 1f), spring(dampingRatio = 0.75f, stiffness = 120f), label = "lvl")
    var ph = 0f; var pulse = 1f
    if (!PreviewClock.spare) {
        val wave = rememberInfiniteTransition(label = "wave")
        ph = wave.animateFloat(0f, (2 * PI).toFloat(), infiniteRepeatable(tween(2200, easing = LinearEasing)), label = "ph").value
        pulse = wave.animateFloat(1f, if (low) 1.06f else 1f, infiniteRepeatable(tween(700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse").value
    }
    val ring by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 0.6f), label = "ring")
    val circle = Themes.current.pillRound
    Column(Modifier.width(80.dp).squishy(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(70.dp).scale(pulse), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.minDimension
                val inset = 5.dp.toPx()
                val r = (s - inset * 2) / 2f
                val ctr = Offset(size.width / 2f, size.height / 2f)
                val clip = Path().apply {
                    if (circle) addOval(androidx.compose.ui.geometry.Rect(ctr, r))
                    else addRoundRect(androidx.compose.ui.geometry.RoundRect(androidx.compose.ui.geometry.Rect(ctr, r), CornerRadius(r * 0.45f)))
                }
                // selection ring
                if (ring > 0.01f) {
                    if (circle) drawCircle(hue.copy(alpha = ring), r + inset * 0.8f, ctr, style = Stroke(3.dp.toPx() * ring))
                    else drawRoundRect(hue.copy(alpha = ring), Offset(ctr.x - r - inset * 0.8f, ctr.y - r - inset * 0.8f), Size((r + inset * 0.8f) * 2, (r + inset * 0.8f) * 2), CornerRadius(r * 0.55f), style = Stroke(3.dp.toPx() * ring))
                }
                clipPath(clip) {
                    drawRect(if (Ink.dark) Ink.card else lerp(Color.White, hue, 0.14f))
                    // liquid with a gentle wave on top
                    val top = ctr.y + r - 2 * r * level
                    val path = Path().apply {
                        moveTo(ctr.x - r, top)
                        var x = 0f
                        while (x <= 2 * r) {
                            lineTo(ctr.x - r + x, top + sin(ph + x / r * 3f) * 3.dp.toPx() * (if (level in 0.04f..0.96f) 1f else 0f))
                            x += 4f
                        }
                        lineTo(ctr.x + r, ctr.y + r + 4f); lineTo(ctr.x - r, ctr.y + r + 4f); close()
                    }
                    drawPath(path, hue.copy(alpha = if (Ink.dark) 0.85f else 0.75f))
                    drawPath(path, Color.White.copy(alpha = 0.12f), style = Stroke(2.dp.toPx()))
                }
                if (Ink.hard) drawPath(clip, Ink.line, style = Stroke(2.dp.toPx()))
            }
            Text(n.emoji, fontSize = 26.sp)
        }
        SpacerH(4.dp)
        Text(hd(n.label), style = Type.small, color = Ink.ink)
        // two short lines rather than a word cut off ("Squeaky clean" doesn't fit one line under a meter)
        Text(word, style = Type.tiny, color = if (low) Ink.readable(Ink.readable(hue, Ink.cream), Ink.card) else Ink.soft, textAlign = TextAlign.Center, maxLines = 2)
    }
}

// ---------------------------------------------------------------- tray

@Composable
private fun Tray(
    member: Member, c: CareState, mode: Need, scrub: Float, reps: Int,
    onFeed: (Snack) -> Unit, onPlay: (Toy) -> Unit, onRinse: () -> Unit, onJump: () -> Unit,
) {
    val shape = Shapes.r(26)
    Box(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).padding(16.dp)) {
        AnimatedContent(mode, transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.96f)) togetherWith fadeOut(tween(120)) }, label = "tray") { m ->
            when (m) {
                Need.FOOD -> FoodTray(member, c, onFeed)
                Need.CLEAN -> BathTray(c, scrub, onRinse)
                Need.FUN -> PlayTray(onPlay)
                Need.FIT -> FitTray(reps, onJump)
            }
        }
    }
}

@Composable
private fun TrayTitle(title: String, sub: String, warn: Boolean = false) {
    Text(hd(title), style = Type.h3, color = Ink.ink)
    Text(sub, style = Type.small, color = if (warn) Ink.readable(Need.FOOD.color(), Ink.card) else Ink.soft)
    SpacerH(12.dp)
}

@Composable
private fun FoodTray(member: Member, c: CareState, onFeed: (Snack) -> Unit) {
    val full = c.food >= 88f
    Column {
        TrayTitle(
            "Snacks",
            if (full) "Tummy's full! More snacks go straight to the belly." else "Tap a snack to toss it. Treats are yummy, but too many make them round.",
            warn = full,
        )
        val fav = Care.favourite(member.look.species)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Snack.menu(member.look.species).forEach { s ->
                val tag = when { s.prop == fav -> "Fave ♥"; s.tag == "treat" -> "Treat"; s.tag == "healthy" -> "Healthy"; else -> "" }
                val tagColor = when { s.prop == fav -> Need.FUN.color(); s.tag == "treat" -> Need.FOOD.color(); else -> Need.FIT.color() }
                ItemTile(s.emoji, s.label, tag, tagColor, Modifier.weight(1f)) { onFeed(s) }
            }
        }
    }
}

@Composable
private fun BathTray(c: CareState, scrub: Float, onRinse: () -> Unit) {
    Column {
        TrayTitle(
            "Bath time",
            when {
                scrub >= 1f -> "All soapy. Rinse them off!"
                c.clean >= 80f -> "Already pretty clean. They still love a bath."
                else -> "Rub them with your finger until they're all soapy."
            },
        )
        ToyButton(
            if (scrub >= 1f) "Rinse" else "Scrub first",
            Modifier.fillMaxWidth(), color = Need.CLEAN.color(), textColor = Color(0xFF0E2A3F),
            leading = "🚿", enabled = scrub >= 1f, onClick = onRinse,
        )
    }
}

@Composable
private fun PlayTray(onPlay: (Toy) -> Unit) {
    Column {
        TrayTitle("Play", "Pick a toy. Playing makes them happy (and a little messy).")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Toy.entries.forEach { t -> ItemTile(t.emoji, t.label, "", Color.Transparent, Modifier.weight(1f)) { onPlay(t) } }
        }
    }
}

@Composable
private fun FitTray(reps: Int, onJump: () -> Unit) {
    Column {
        TrayTitle("Workout", "Ten jumps to burn off the treats. Tap jump, they'll do the rest.")
        Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            repeat(REPS) { i ->
                val on by animateFloatAsState(if (i < reps) 1f else 0f, spring(dampingRatio = 0.5f), label = "rep")
                Box(Modifier.weight(1f).height(8.dp).clip(Shapes.pill).background(lerp(if (Ink.hard) Ink.cream else Ink.line, Need.FIT.color(), on)))
            }
        }
        ToyButton(if (reps >= REPS) "Done!" else "Jump!", Modifier.fillMaxWidth(), color = Need.FIT.color(), textColor = Color(0xFF0D2E21), leading = "🏃", onClick = onJump)
    }
}

@Composable
private fun ItemTile(emoji: String, label: String, tag: String, tagColor: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = Shapes.r(18)
    Column(
        modifier.squishy(onClick = onClick).themedEdge(shape).clip(shape)
            .background(if (Ink.dark) Ink.paper else Ink.cream).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 28.sp)
        SpacerH(2.dp)
        Text(label, style = Type.tiny, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (tag.isNotEmpty()) Text(tag, style = Type.tiny.copy(fontSize = 9.sp), color = Ink.readable(tagColor, if (Ink.dark) Ink.paper else Ink.cream), maxLines = 1)
    }
}

// ---------------------------------------------------------------- memories

@Composable
private fun Memories(member: Member, c: CareState, tint: Color, onOpen: (Memory) -> Unit) {
    val got = Care.MEMORIES.count { it.id in c.memories }
    SectionTitle("Memories", sub = "$got of ${Care.MEMORIES.size} moments together")
    SpacerH(12.dp)
    // unlocked first (newest first), then the ones still to discover
    val order = Care.MEMORIES.sortedWith(compareBy<Memory> { it.id !in c.memories }.thenByDescending { c.memories[it.id] ?: 0L })
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 6.dp, horizontal = 2.dp)) {
        items(order, key = { it.id }) { m ->
            val at = c.memories[m.id]
            Polaroid(member, m, at, tint, Modifier.rotate(if (m.id.hashCode() % 2 == 0) -2.2f else 1.8f)) { if (at != null) onOpen(m) }
        }
    }
}

@Composable
private fun rememberPortrait(member: Member, m: Memory, wPx: Int, hPx: Int): ImageBitmap? {
    val ctx = LocalContext.current
    val img by produceState<ImageBitmap?>(null, member.id, m.id, wPx) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                val tf = ResourcesCompat.getFont(ctx, R.font.fredoka_semibold)
                Portrait.snap(member, wPx, hPx, m.act, m.prop, chub = if (m.id == "chubby") 0.7f else 0f, typeface = tf).asImageBitmap()
            }.getOrNull()
        }
    }
    return img
}

@Composable
private fun Polaroid(member: Member, m: Memory, at: Long?, tint: Color, modifier: Modifier, big: Boolean = false, story: String? = null, onClick: () -> Unit) {
    val w = if (big) 270.dp else 132.dp
    val photoH = if (big) 210.dp else 108.dp
    val d = LocalDensity.current.density
    val paper = if (Ink.dark) Color(0xFFF4F1EA) else Color.White
    Column(
        modifier.width(w)
            .then(if (Ink.hard) Modifier.border(2.dp, Ink.line, RoundedCornerShape(4.dp)) else Modifier)
            .clip(RoundedCornerShape(4.dp))
            .background(if (at != null) paper else Ink.card)
            .then(if (at == null) Modifier.border(1.5.dp, Ink.line, RoundedCornerShape(4.dp)) else Modifier)
            .clickable(remember { MutableInteractionSource() }, null, enabled = at != null, onClick = onClick)
            .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(photoH).clip(RoundedCornerShape(2.dp))
                .background(if (at != null) Brush.verticalGradient(listOf(lerp(Color.White, tint, 0.55f), lerp(Color.White, tint, 0.3f))) else Brush.verticalGradient(listOf(Ink.line.copy(alpha = 0.5f), Ink.line.copy(alpha = 0.3f)))),
            contentAlignment = Alignment.Center,
        ) {
            if (at != null) {
                val img = rememberPortrait(member, m, ((w.value - 16f) * d).toInt(), (photoH.value * d).toInt())
                if (img != null) Image(img, null, Modifier.fillMaxSize())
                Text(m.emoji, fontSize = if (big) 26.sp else 16.sp, modifier = Modifier.align(Alignment.TopEnd).padding(6.dp))
            } else {
                Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                    drawRoundRect(Ink.soft.copy(alpha = 0.5f), style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))), cornerRadius = CornerRadius(8.dp.toPx()))
                }
                Text("?", style = Type.h1, color = Ink.soft)
            }
        }
        SpacerH(8.dp)
        if (at != null) {
            Text(m.title, style = if (big) Type.h3 else Type.small, color = Color(0xFF2B2235), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(at)), style = Type.tiny, color = Color(0xFF8A8296))
            if (story != null) {
                SpacerH(8.dp)
                Text(story, style = Type.body, color = Color(0xFF4A4256))
            }
        } else {
            Text("Not yet", style = Type.small, color = Ink.soft)
            Text(m.hint, style = Type.tiny, color = Ink.soft, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun BoxScope.MemorySheet(member: Member, shown: Pair<Memory, Boolean>?, tint: Color, onClose: () -> Unit) {
    AnimatedVisibility(shown != null, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).clickable(remember { MutableInteractionSource() }, null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            val s = shown ?: return@Box
            val (m, fresh) = s
            val pop = remember(m.id) { Animatable(0.6f) }
            LaunchedEffect(m.id) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 300f)) }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(28.dp).scale(pop.value)) {
                if (fresh) { Tag("✨  New memory", Ink.sun, modifier = Modifier.scale(1.2f)); SpacerH(16.dp) }
                Polaroid(member, m, Care.get(member.id).memories[m.id] ?: System.currentTimeMillis(), tint, Modifier.rotate(-2f), big = true, story = m.told(member.name)) {}
                SpacerH(22.dp)
                val share = LocalShare.current
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    ToyButton("Share", Modifier.width(140.dp).testTag("share-memory"), color = Ink.card, textColor = Ink.ink) {
                        val at = Care.get(member.id).memories[m.id] ?: System.currentTimeMillis()
                        onClose()
                        share(ShareCard.Keepsake(member, m, at))
                    }
                    ToyButton("Keep it", Modifier.width(140.dp), color = Ink.sun, textColor = Ink.onSun, onClick = onClose)
                }
            }
            if (fresh) ConfettiBurst(m.id, Modifier.fillMaxSize())
        }
    }
}

// ---------------------------------------------------------------- about

@Composable
private fun About(member: Member, c: CareState) {
    val days = ((System.currentTimeMillis() - c.born) / 86_400_000L).toInt() + 1
    val fav = Snack.entries.firstOrNull { it.prop == Care.favourite(member.look.species) }
    SectionTitle("About ${member.name}")
    SpacerH(10.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Fact("🎂", if (days == 1) "First day" else "$days days", "together", Modifier.weight(1f))
        Fact(fav?.emoji ?: "🍓", fav?.label ?: "Snacks", "favourite", Modifier.weight(1f))
    }
    SpacerH(10.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Fact("🍽️", "${c.count("feeds")}", "snacks", Modifier.weight(1f))
        Fact("🧼", "${c.count("washes")}", "baths", Modifier.weight(1f))
        Fact("🏃", "${c.count("workouts")}", "workouts", Modifier.weight(1f))
    }
    SpacerH(10.dp)
    Text(member.bio, style = Type.small, color = Ink.soft)
}

@Composable
private fun Fact(emoji: String, big: String, label: String, modifier: Modifier) {
    val shape = Shapes.r(20)
    Row(modifier.themedEdge(shape).clip(shape).background(Ink.card).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 20.sp)
        SpacerW(8.dp)
        Column {
            Text(big, style = Type.h3, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = Type.tiny, color = Ink.soft)
        }
    }
}

// ---------------------------------------------------------------- wardrobe

/** What this character wears: the season's pick, plain, or any outfit. Each tile shows them in it. */
@Composable
private fun Wardrobe(member: Member, tint: Color) {
    val s by Store.settings.collectAsState()
    val pick = s.outfits[member.id]
    val season = remember { app.thematic.character.Outfits.seasonOn() }
    val order = remember(season) {
        buildList {
            season?.let { addAll(app.thematic.character.Outfits.of(it)) }
            addAll(app.thematic.character.Outfits.of(app.thematic.character.Season.EVERYDAY))
            addAll(app.thematic.character.Outfits.of(app.thematic.character.Season.WORLD))
            for (se in app.thematic.character.Season.entries) if (se != season && se != app.thematic.character.Season.EVERYDAY && se != app.thematic.character.Season.WORLD) addAll(app.thematic.character.Outfits.of(se))
        }
    }
    SectionTitle("Wardrobe", sub = if (season != null && s.seasonal) "${season.emoji} ${season.label} clothes go on by themselves, or pick something" else "Dress ${member.name} up")
    SpacerH(10.dp)
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
        if (season != null && s.seasonal) item {
            OutfitTile(member, app.thematic.character.Outfits.pick(member, emptyMap(), season), "${season.emoji} Auto", pick == null, tint) {
                Store.setOutfit(member.id, null)
            }
        }
        item {
            OutfitTile(member, null, "Plain", pick == app.thematic.character.Outfits.NONE || (pick == null && (season == null || !s.seasonal)), tint) {
                Store.setOutfit(member.id, app.thematic.character.Outfits.NONE)
            }
        }
        items(order.size) { i ->
            val o = order[i]
            val open = app.thematic.net.Pass.outfitOpen(o.id, s)
            OutfitTile(member, o, "${o.emoji} ${o.name}", pick == o.id, tint, locked = !open) { if (Unlock.need(open)) Store.setOutfit(member.id, o.id) }
        }
    }
}

@Composable
private fun OutfitTile(member: Member, outfit: app.thematic.character.Outfit?, label: String, selected: Boolean, tint: Color, locked: Boolean = false, onClick: () -> Unit) {
    val renderer = remember { app.thematic.character.CharacterRenderer() }
    val look = remember(member.id, outfit?.id) { app.thematic.character.Outfits.dress(member.look, outfit) }
    val pose = remember { app.thematic.character.Pose().apply { blush = 0.8f; armL = 24f; armR = 24f } }
    Column(
        Modifier.width(96.dp).clip(Shapes.r(20))
            .background(if (selected) tint.copy(alpha = if (Ink.dark) 0.25f else 0.35f) else Ink.card)
            .border(2.dp, if (selected) Ink.accent else Ink.line, Shapes.r(20))
            .squishy(onClick = onClick).padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.Canvas(Modifier.size(76.dp)) {
            drawIntoCanvas { c -> renderer.draw(c.asAndroid(), look, pose, size.width / 2f, size.height * 0.88f, size.width * 0.52f, 1.2f) }
        }
        if (locked && !selected) PassTag()
        else Text(label, style = Type.tiny, color = if (selected) Ink.ink else Ink.soft, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
    }
}
