package app.thematic.ui

import androidx.compose.ui.graphics.compositeOver
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.CareState
import app.thematic.core.Goal
import app.thematic.core.Need
import app.thematic.core.Snack
import app.thematic.core.Store
import app.thematic.engine.Engine
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.max

/*
 * The Care tab: how everyone is doing, today's three kind goals, the streak,
 * and a tile per friend that opens their own page.
 * At most two counters on screen (streak, XP); everything else is words and faces.
 */

@Composable
fun CareScreen(onBrowse: () -> Unit) {
    val nav = LocalNav.current
    val settings by Store.settings.collectAsState()
    val stats by Store.stats.collectAsState()
    val version by Care.version.collectAsState()
    val progress by Care.progress.collectAsState()
    var minute by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); minute++ } }
    val members = settings.squad.mapNotNull { it.member }
    val states = remember(version, minute, members) { members.associate { it.id to Care.get(it.id) } }
    val goals = remember(version, members) { Care.goals(members) }
    val engines = members.map { m -> m to rememberPinnedEngine("care-${m.id}", listOf(m), 54f) }
    // the little characters wear their state here too
    LaunchedEffect(states) {
        engines.forEach { (m, e) ->
            val c = states[m.id] ?: return@forEach
            e.pets.firstOrNull()?.let { it.hunger = c.food; it.joy = c.fun_; it.dirt = c.dirt; it.chub = c.chub }
        }
    }

    if (wideMac) { MacCare(members, states, goals, engines, progress, stats, onBrowse); return }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp)) {
        item {
            Row(Modifier.statusBarsPadding().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(hd("Care"), style = Type.hero, color = Ink.ink)
                    Text(greeting(), style = Type.body, color = Ink.soft)
                }
                XpChip(states.values.sumOf { it.xp })
                Spacer(Modifier.width(8.dp))
                StreakChip()
            }
            SpacerH(16.dp)
        }
        if (members.isEmpty()) {
            item { ToyButton("Find your first squad", Modifier.fillMaxWidth(), leading = "🎨", onClick = onBrowse) }
            return@LazyColumn
        }
        // one gentle nudge, for whoever needs it most
        val urgent = members.mapNotNull { m -> states[m.id]?.let { s -> s.mostUrgent()?.takeIf { it != Need.FIT || s.weight >= 40f }?.let { Triple(m, s, it) } } }
            .minByOrNull { (_, s, n) -> if (n == Need.FIT) 50f else s.value(n) }
        if (urgent != null) item {
            val (m, s, n) = urgent
            Nudge(m, s, n) { nav.navigate("care/${m.id}?mode=${n.name}") }
            SpacerH(14.dp)
        }
        item {
            StreakCard(progress)
            SpacerH(14.dp)
        }
        if (goals.isNotEmpty()) item {
            GoalsCard(goals, progress.goalProgress, progress.goalDone)
            SpacerH(22.dp)
        }
        item {
            Row(verticalAlignment = Alignment.Bottom) {
                SectionTitle("Your squad", Modifier.weight(1f), sub = "Tap a friend to look after them")
            }
            SpacerH(12.dp)
        }
        items(engines.chunked(2), key = { row -> row.joinToString { it.first.id } }) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (m, e) ->
                    FriendTile(m, e, states[m.id] ?: CareState(), Modifier.weight(1f)) { nav.navigate("care/${m.id}") }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
            SpacerH(12.dp)
        }
        // snack for everyone who's peckish: same as feeding each, just quicker
        val hungry = members.filter { (states[it.id]?.food ?: 100f) < 45f }
        if (hungry.isNotEmpty()) item {
            ToyButton(
                if (hungry.size == members.size) "Snack time for everyone" else "Snack for the hungry ones",
                Modifier.fillMaxWidth(), color = Ink.sun, textColor = Ink.onSun, leading = "🍓",
            ) {
                hungry.forEach { m ->
                    val s = Snack.menu(m.look.species).first()
                    Care.feed(m, s)
                    engines.firstOrNull { it.first.id == m.id }?.second?.let { e -> e.pets.firstOrNull()?.let { p -> e.serve(p, s.prop) } }
                }
            }
            SpacerH(12.dp)
        }
        item {
            SpacerH(12.dp)
            SectionTitle("Together so far")
            SpacerH(10.dp)
            val days = ((System.currentTimeMillis() - stats.since) / 86_400_000L).toInt() + 1
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("🤗", max(stats.pets, states.values.sumOf { it.count("pats") }), "pats", Ink.peach, Modifier.weight(1f))
                Stat("🍓", states.values.sumOf { it.count("feeds") }, "snacks", Ink.sun, Modifier.weight(1f))
                Stat("🧼", states.values.sumOf { it.count("washes") }, "baths", Ink.sky, Modifier.weight(1f))
            }
            SpacerH(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("💌", stats.notifications, "deliveries", Ink.mint, Modifier.weight(1f))
                Stat("🏆", progress.best, "best streak", Ink.lilac, Modifier.weight(1f))
                Stat("📅", days, if (days == 1) "day" else "days", Ink.accent.copy(alpha = 0.5f), Modifier.weight(1f))
            }
        }
    }
}

private fun greeting(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (h) {
        in 5..11 -> "Good morning. Who needs you today?"
        in 12..17 -> "Afternoon check-in time."
        in 18..22 -> "Evening! Tuck them in happy."
        else -> "Up late? They are too."
    }
}

/** Care on a Mac's wide window: the streak, today's goals and the totals on the left; the squad on the right. */
@Composable
private fun MacCare(
    members: List<Member>, states: Map<String, CareState>, goals: List<Goal>, engines: List<Pair<Member, Engine>>,
    progress: app.thematic.core.Progress, stats: app.thematic.core.Stats, onBrowse: () -> Unit,
) {
    val nav = LocalNav.current
    WidePage("Care", greeting(), actions = {
        XpChip(states.values.sumOf { it.xp })
        Spacer(Modifier.width(8.dp))
        StreakChip()
    }) {
        if (members.isEmpty()) { ToyButton("Find your first squad", Modifier.width(360.dp), leading = "🎨", onClick = onBrowse); return@WidePage }
        val urgent = members.mapNotNull { m -> states[m.id]?.let { s -> s.mostUrgent()?.takeIf { it != Need.FIT || s.weight >= 40f }?.let { Triple(m, s, it) } } }
            .minByOrNull { (_, s, n) -> if (n == Need.FIT) 50f else s.value(n) }
        if (urgent != null) {
            val (m, s, n) = urgent
            Nudge(m, s, n) { nav.navigate("care/${m.id}?mode=${n.name}") }
            SpacerH(20.dp)
        }
        WideRow {
            WideCol(1f) {
                StreakCard(progress)
                if (goals.isNotEmpty()) GoalsCard(goals, progress.goalProgress, progress.goalDone)
                Column {
                    SectionTitle("Together so far")
                    SpacerH(10.dp)
                    val days = ((System.currentTimeMillis() - stats.since) / 86_400_000L).toInt() + 1
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("🤗", max(stats.pets, states.values.sumOf { it.count("pats") }), "pats", Ink.peach, Modifier.weight(1f))
                        Stat("🍓", states.values.sumOf { it.count("feeds") }, "snacks", Ink.sun, Modifier.weight(1f))
                        Stat("🧼", states.values.sumOf { it.count("washes") }, "baths", Ink.sky, Modifier.weight(1f))
                    }
                    SpacerH(10.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Stat("💌", stats.notifications, "deliveries", Ink.mint, Modifier.weight(1f))
                        Stat("🏆", progress.best, "best streak", Ink.lilac, Modifier.weight(1f))
                        Stat("📅", days, if (days == 1) "day" else "days", Ink.accent.copy(alpha = 0.5f), Modifier.weight(1f))
                    }
                }
            }
            WideCol(1.35f) {
                Column {
                    SectionTitle("Your squad", sub = "Click a friend to look after them")
                    SpacerH(12.dp)
                    for (row in engines.chunked(3)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { (m, e) -> FriendTile(m, e, states[m.id] ?: CareState(), Modifier.weight(1f)) { nav.navigate("care/${m.id}") } }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                        SpacerH(12.dp)
                    }
                }
                val hungry = members.filter { (states[it.id]?.food ?: 100f) < 45f }
                if (hungry.isNotEmpty()) ToyButton(
                    if (hungry.size == members.size) "Snack time for everyone" else "Snack for the hungry ones",
                    Modifier.fillMaxWidth(), color = Ink.sun, textColor = Ink.onSun, leading = "🍓",
                ) {
                    hungry.forEach { m ->
                        val sn = Snack.menu(m.look.species).first()
                        Care.feed(m, sn)
                        engines.firstOrNull { it.first.id == m.id }?.second?.let { e -> e.pets.firstOrNull()?.let { p -> e.serve(p, sn.prop) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun XpChip(xp: Int) {
    Row(
        Modifier.themedEdge(Shapes.pill).clip(Shapes.pill).background(Ink.card).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("⭐", style = Type.body)
        Spacer(Modifier.width(4.dp))
        Text("$xp", style = Type.h3, color = Ink.ink)
    }
}

// ---------------------------------------------------------------- nudge

@Composable
private fun Nudge(m: Member, s: CareState, n: Need, onClick: () -> Unit) {
    val hue = n.color()
    val shape = Shapes.r(24)
    val text = when (n) {
        Need.FOOD -> if (s.food < 25f) "${m.name} is starving" else "${m.name} is peckish"
        Need.CLEAN -> if (s.clean < 25f) "${m.name} is getting stinky" else "${m.name} could use a bath"
        Need.FUN -> "${m.name} wants to play"
        Need.FIT -> "${m.name} is feeling round"
    }
    val action = when (n) { Need.FOOD -> "Feed"; Need.CLEAN -> "Bathe"; Need.FUN -> "Play"; Need.FIT -> "Work out" }
    // (drawn on the processor, endless little motions cost the whole window every frame: they hold still)
    val r = if (PreviewClock.spare) 0f else rememberInfiniteTransition(label = "nudge")
        .animateFloat(-6f, 6f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "rot").value
    Row(
        Modifier.fillMaxWidth().themedEdge(shape).clip(shape)
            .background(if (Ink.hard) lerp(Ink.cream, hue, 0.35f) else hue.copy(alpha = if (Ink.dark) 0.18f else 0.22f))
            .squishy(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(hue.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            Text(n.emoji, fontSize = 22.sp, modifier = Modifier.graphicsLayerRotate(r))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text, style = Type.h3, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.wish().second, style = Type.small, color = Ink.soft)
        }
        Tag(action, hue, if (hue.luminanceSafe() > 0.5f) Color(0xFF1C1726) else Color.White)
    }
}

private fun Modifier.graphicsLayerRotate(deg: Float) = this.then(Modifier.graphicsLayer { rotationZ = deg })
private fun Color.luminanceSafe() = 0.2126f * red + 0.7152f * green + 0.0722f * blue

// ---------------------------------------------------------------- streak

@Composable
private fun StreakCard(p: app.thematic.core.Progress) {
    val shape = Shapes.r(26)
    val streak = Care.streakNow()
    val today = Care.day(System.currentTimeMillis())
    val doneToday = today in p.days
    val toFreeze = 7 - (streak % 7)
    Column(
        Modifier.fillMaxWidth().themedEdge(shape, emphasis = true).clip(shape).background(Ink.strong).padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Flame(streak > 0 && doneToday, Modifier.size(54.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$streak", style = Type.hero, color = Ink.onStrong)
                    Spacer(Modifier.width(8.dp))
                    Text("day streak", style = Type.h3, color = Ink.onStrong, modifier = Modifier.padding(bottom = 6.dp))
                }
                Text(
                    when {
                        streak == 0 -> "Care for anyone today to start one"
                        !doneToday -> "Keep it going: any care today counts"
                        else -> "Done for today. See you tomorrow!"
                    },
                    style = Type.small, color = Ink.onStrong.copy(alpha = 0.75f),
                )
            }
            // a streak worth showing off
            if (streak >= 3) {
                val share = LocalShare.current
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(Ink.onStrong.copy(alpha = 0.1f))
                        .clickable {
                            val who = Store.settings.value.squad.firstNotNullOfOrNull { it.member } ?: Packs.all.first().members.first()
                            share(app.thematic.share.ShareCard.Achievement(app.thematic.share.Win.STREAK, streak, who, time = System.currentTimeMillis()))
                        }
                        .testTag("share-streak"),
                    contentAlignment = Alignment.Center,
                ) { ShareGlyph(Ink.onStrong) }
            }
        }
        Spacer(Modifier.height(16.dp))
        // this week: flames for care days, ice for days a freeze saved, a soft dot for a miss (never a red X)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (i in 6 downTo 0) {
                val d = today - i
                val cal = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() - i * 86_400_000L }
                val label = "SMTWTFS"[cal.get(Calendar.DAY_OF_WEEK) - 1].toString()
                DayToken(label, when { d in p.days -> 2; d in p.frozen -> 1; d == today -> 3; else -> 0 })
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("❄️", fontSize = 16.sp)
            Spacer(Modifier.width(6.dp))
            Text(
                when {
                    p.freezes >= 2 -> "2 streak freezes saved. A missed day won't break it."
                    p.freezes == 1 -> "1 streak freeze saved · $toFreeze ${if (toFreeze == 1) "day" else "days"} to the next"
                    else -> "$toFreeze ${if (toFreeze == 1) "day" else "days"} to earn a streak freeze"
                },
                style = Type.tiny, color = Ink.onStrong.copy(alpha = 0.8f),
            )
        }
    }
}

@Composable
private fun Flame(lit: Boolean, modifier: Modifier) {
    val s = if (PreviewClock.spare) 1f else rememberInfiniteTransition(label = "flame")
        .animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "fs").value
    Box(modifier.clip(CircleShape).background(Ink.onStrong.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
        Text("🔥", fontSize = 30.sp, modifier = Modifier.scale(if (lit) s else 0.9f).graphicsLayer { alpha = if (lit) 1f else 0.45f })
    }
}

/** state: 0 missed, 1 frozen, 2 cared, 3 today (still open) */
@Composable
private fun DayToken(label: String, state: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            when (state) {
                2 -> Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFFFF9F43)), contentAlignment = Alignment.Center) { Text("🔥", fontSize = 15.sp) }
                1 -> Box(Modifier.fillMaxSize().clip(CircleShape).background(Color(0xFF7CC8FF)), contentAlignment = Alignment.Center) { Text("❄️", fontSize = 15.sp) }
                3 -> {
                    val c = Ink.onStrong
                    Canvas(Modifier.fillMaxSize()) {
                        drawCircle(c.copy(alpha = 0.6f), size.minDimension / 2f - 2f, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f))))
                    }
                }
                else -> Box(Modifier.size(10.dp).clip(CircleShape).background(Ink.onStrong.copy(alpha = 0.22f)))
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(label, style = Type.tiny, color = Ink.onStrong.copy(alpha = if (state == 3) 1f else 0.6f))
    }
}

// ---------------------------------------------------------------- goals

@Composable
private fun GoalsCard(goals: List<Goal>, prog: Map<String, Int>, done: Set<String>) {
    val shape = Shapes.r(26)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(hd("Today's goals"), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
            Text("${goals.count { it.id in done }}/${goals.size}", style = Type.small, color = Ink.soft)
        }
        Spacer(Modifier.height(10.dp))
        goals.forEachIndexed { i, g ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 10.dp).height(1.dp).background(Ink.line))
            GoalRow(g, (prog[g.id] ?: 0).coerceAtMost(g.need), g.id in done)
        }
    }
}

@Composable
private fun GoalRow(g: Goal, n: Int, done: Boolean) {
    val f by animateFloatAsState(n / g.need.toFloat(), spring(dampingRatio = 0.7f), label = "goal")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(Shapes.r(14)).background(if (done) Ink.mint.copy(alpha = 0.6f) else if (Ink.hard) Ink.cream else Ink.line.copy(alpha = 0.6f))
                .then(if (Ink.hard) Modifier.border(1.5.dp, Ink.line, Shapes.r(14)) else Modifier),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else g.emoji, fontSize = if (done) 18.sp else 20.sp, color = Ink.ink) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(g.text, style = Type.small, color = if (done) Ink.soft else Ink.ink, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).height(8.dp).clip(Shapes.pill).background(if (Ink.hard) Ink.cream else Ink.line).then(if (Ink.hard) Modifier.border(1.5.dp, Ink.line, Shapes.pill) else Modifier)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(f.coerceAtLeast(0.001f)).clip(Shapes.pill).background(if (done) Ink.mint else Ink.sun))
                }
                Spacer(Modifier.width(8.dp))
                Text("$n/${g.need}", style = Type.tiny, color = Ink.soft)
            }
        }
        Spacer(Modifier.width(10.dp))
        // the reward, shown up front
        Tag(if (done) "Got it" else "+${g.xp} XP", if (done) Ink.mint else Ink.sun, if (done) Color(0xFF0D2E21) else Ink.onSun)
    }
}

// ---------------------------------------------------------------- squad tiles

@Composable
private fun FriendTile(m: Member, engine: Engine, s: CareState, modifier: Modifier, onClick: () -> Unit) {
    val density = LocalDensity.current.density
    val pack = Packs.packOf(m.id) ?: Packs.all.first()
    val shape = Shapes.r(24)
    Column(modifier.squishy(onClick = onClick).themedEdge(shape).clip(shape).background(Ink.card)) {
        Box(Modifier.fillMaxWidth().height(112.dp).background(pack.tint().copy(alpha = if (Ink.dark) 0.18f else 0.35f))) {
            EngineView(engine, Modifier.fillMaxSize(), interactive = false, rest = true, onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 54f, sz.height - 12f * density) })
            Tag("Lv ${s.level}", Ink.card, Ink.ink, Modifier.align(Alignment.TopStart).padding(8.dp))
            if (s.chubby) Text(Need.FIT.emoji, fontSize = 16.sp, modifier = Modifier.align(Alignment.TopEnd).padding(10.dp))
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(m.name, style = Type.h3, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.wish().second, style = Type.tiny, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                listOf(Need.FOOD, Need.CLEAN, Need.FUN).forEach { n -> MiniMeter(n, s.value(n), Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun MiniMeter(n: Need, v: Float, modifier: Modifier) {
    val f by animateFloatAsState((v / 100f).coerceIn(0.04f, 1f), spring(dampingRatio = 0.7f), label = "mini")
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(n.emoji, fontSize = 10.sp)
        Spacer(Modifier.width(2.dp))
        Box(Modifier.weight(1f).height(6.dp).clip(Shapes.pill).background(if (Ink.hard) Ink.cream else Ink.line)) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(Shapes.pill).background(n.color()))
        }
    }
}

@Composable
private fun Stat(emoji: String, n: Int, label: String, bg: Color, modifier: Modifier) {
    val fill = if (Ink.hard) bg else bg.copy(alpha = if (Ink.dark) 0.16f else 0.4f)
    Column(modifier.themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(fill).padding(14.dp)) {
        Text(emoji, style = Type.h3)
        Text("$n", style = Type.h1, color = Ink.ink)
        Text(label, style = Type.tiny, color = Ink.readable(Ink.soft, fill.compositeOver(Ink.cream)))
    }
}
