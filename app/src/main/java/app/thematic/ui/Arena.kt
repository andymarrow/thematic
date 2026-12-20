package app.thematic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.battle.Battle
import app.thematic.battle.BattleShow
import app.thematic.character.Wilds
import app.thematic.net.Account
import app.thematic.net.Supa
import kotlinx.coroutines.launch

/**
 * Battles: your three against someone else's (or a wild team, or a friend). The server decides
 * what happens; this plays it, with every creature using its own power.
 */
@Composable
fun ArenaScreen(friend: String? = null) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val apps = LocalApps.current
    val mine by Account.creatures.collectAsState()
    val pickedAgain by Account.lineupSet.collectAsState()
    val team = remember(mine, pickedAgain) { Account.team() }
    var stage by remember { mutableStateOf<Stage>(Stage.Ready) }
    var err by remember { mutableStateOf<String?>(null) }
    var record by remember { mutableStateOf<Account.Record?>(null) }
    var fast by remember { mutableStateOf(false) }
    suspend fun reload() { runCatching { Account.battles() }.onSuccess { record = it } }
    LaunchedEffect(Unit) { reload() }
    // the first time here: what a battle is, as a picture (again from the "?")
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { if (!BattleIntro.seen(ctx)) { BattleIntro.markSeen(ctx); Sheets.show { BattleIntroSheet() } } }

    fun play(f: Account.Fought, replay: Boolean) {
        // a creature this copy of the app doesn't know yet can't be shown: say so instead
        val sizes = if (f.left == 0) intArrayOf(f.mine.size, f.foe.team.size) else intArrayOf(f.foe.team.size, f.mine.size)
        val fits = sizes.all { it > 0 } && f.log.all { e -> e !is Battle.Ev.In || e.i < sizes[e.s] }
        val show = if (!fits) null else runCatching { BattleShow(f.mine, f.foe.team, f.log, f.left, apps, palette()) }.getOrNull()
        if (show == null) { err = "Update Floofs to watch this one."; stage = Stage.Ready; return }
        show.speed = if (fast) 2f else 1f
        stage = Stage.Fight(f, show, replay)
    }
    fun find() {
        if (stage == Stage.Looking) return
        err = null; stage = Stage.Looking
        scope.launch {
            val ids = team.map { it.id }
            runCatching {
                if (friend != null) play(Account.battleFriend(friend, ids), false)
                else stage = Stage.Found(Account.battleFind(ids))
            }.onFailure { err = sorry(it.key()); stage = Stage.Ready }
        }
    }
    fun start(m: Account.Match) {
        err = null; stage = Stage.Looking
        scope.launch {
            runCatching { play(Account.battleStart(m.token), false) }.onFailure { err = sorry(it.key()); stage = Stage.Ready }
        }
    }
    fun watch(p: Account.Past) {
        if (stage is Stage.Fight || stage == Stage.Looking) return
        err = null
        scope.launch { runCatching { play(Account.battleLog(p.id), true) }.onFailure { err = sorry(it.key()) } }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 40.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).themedEdge(CircleShape).clip(CircleShape).background(Ink.card)
                    .squishy { nav.popBackStack() }.semantics { contentDescription = "Back" },
                contentAlignment = Alignment.Center,
            ) { BackArrow(Ink.ink) }
            SpacerW(12.dp)
            Text(hd(if (friend != null) "@$friend" else "Battle"), style = Type.h1, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1)
            record?.let { r -> if (r.wins + r.losses > 0) Text("${r.wins}–${r.losses}", style = Type.h3, color = Ink.soft) }
            SpacerW(12.dp)
            Box(
                Modifier.size(46.dp).themedEdge(CircleShape).clip(CircleShape).background(Ink.card)
                    .squishy { Sheets.show { BattleIntroSheet() } }.semantics { contentDescription = "How battles go" },
                contentAlignment = Alignment.Center,
            ) { Text("?", style = Type.h2, color = Ink.ink) }
        }
        SpacerH(14.dp)

        // the stage: always the same size, so nothing jumps when a battle starts or ends
        val s = stage
        Box(Modifier.fillMaxWidth().height(360.dp).themedEdge(Shapes.card).clip(Shapes.card).background(Ink.card)) {
            when (s) {
                is Stage.Fight -> {
                    BattleStage(s.show, Modifier.fillMaxSize()) { if (!s.replay) scope.launch { reload() } }
                }
                is Stage.Found -> Versus(team.map { Battle.Pick(it.kind, it.form, it.gold) }, s.m)
                else -> if (team.size == 3) TeamOnStage(team) else Box(Modifier.fillMaxSize()) { Loading() }
            }
        }
        SpacerH(14.dp)

        // what you can do now
        when (s) {
            is Stage.Fight -> FightControls(s, fast, onFast = { fast = it; s.show.speed = if (it) 2f else 1f },
                onAgain = { stage = Stage.Ready; find() }, onDone = { stage = Stage.Ready })
            is Stage.Found -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ToyButton("Another", Modifier.weight(1f), color = Ink.card, textColor = Ink.ink) { find() }
                ToyButton("Battle", Modifier.weight(1f), color = Ink.strong, textColor = Ink.onStrong) { start(s.m) }
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                Chip("Team", selected = false, modifier = Modifier.semantics { contentDescription = "Change team" }) { Sheets.show { TeamPicker() } }
                SpacerW(10.dp)
                ToyButton(
                    if (s == Stage.Looking) "…" else if (friend != null) "Battle" else "Find a match",
                    Modifier.weight(1f), color = Ink.strong, textColor = Ink.onStrong,
                    enabled = team.size == 3 && s != Stage.Looking,
                ) { find() }
            }
        }
        err?.let { SpacerH(10.dp); Text(it, style = Type.body, color = Ink.accentText) }

        // the last few, to watch again
        val past = record?.past.orEmpty()
        if (past.isNotEmpty()) {
            SpacerH(26.dp)
            Text(hd("Recent"), style = Type.h2, color = Ink.ink)
            SpacerH(8.dp)
            Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card)) {
                past.take(12).forEachIndexed { i, p ->
                    if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Ink.line))
                    PastRow(p) { watch(p) }
                }
            }
        }
    }
}

private sealed interface Stage {
    data object Ready : Stage
    data object Looking : Stage
    data class Found(val m: Account.Match) : Stage
    data class Fight(val f: Account.Fought, val show: BattleShow, val replay: Boolean) : Stage
}

private fun Throwable.key() = (this as? Supa.Fail)?.key ?: "offline"

/** The stage's colours follow the app's look. */
private fun palette() = BattleShow.Palette(
    paper = Ink.card.toArgb(), ink = Ink.ink.toArgb(), soft = Ink.soft.toArgb(), accent = Ink.accent.toArgb(), card = Ink.cream.toArgb(),
)

/** The battle, drawn every frame until you leave. */
@Composable
private fun BattleStage(show: BattleShow, modifier: Modifier, onOver: () -> Unit) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val font = remember { runCatching { ResourcesCompat.getFont(ctx, R.font.fredoka_semibold) }.getOrNull() }
    val over by rememberUpdatedState(onOver)
    var tick by remember { mutableLongStateOf(0L) }
    var laid by remember(show) { mutableStateOf(false) }
    LaunchedEffect(show) {
        var last = 0L
        var told = false
        while (true) withFrameNanos { n ->
            if (laid) {
                if (last != 0L) show.step(((n - last) / 1e9f).coerceIn(0f, 0.1f))
                last = n
            }
            tick = n
            if (show.done && !told) { told = true; over() }
        }
    }
    Canvas(modifier.onSizeChanged { show.layout(it.width, it.height, density, font); laid = true }.semantics { contentDescription = "Battle" }) {
        @Suppress("UNUSED_EXPRESSION") tick
        if (laid) drawIntoCanvas { show.draw(it.asAndroid()) }
    }
}

@Composable
private fun FightControls(s: Stage.Fight, fast: Boolean, onFast: (Boolean) -> Unit, onAgain: () -> Unit, onDone: () -> Unit) {
    var tick by remember(s.show) { mutableLongStateOf(0L) }
    LaunchedEffect(s.show) { while (!s.show.done) withFrameNanos { tick = it } ; tick = -1 }
    @Suppress("UNUSED_EXPRESSION") tick
    if (!s.show.done) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Chip("2×", selected = fast, modifier = Modifier.semantics { contentDescription = "Faster" }) { onFast(!fast) }
            Box(Modifier.weight(1f))
            ToyButton("Skip", Modifier.width(120.dp), height = 48.dp, color = Ink.card, textColor = Ink.ink) { s.show.skip() }
        }
        return
    }
    val won = s.show.winner == 0
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (won) "You won!" else "So close", style = Type.h1, color = Ink.ink, modifier = Modifier.weight(1f))
            if (!s.replay && s.f.reward == "box") Row(verticalAlignment = Alignment.CenterVertically) {
                GiftBox(Modifier.size(34.dp), ribbon = Ink.accent)
                SpacerW(4.dp)
                Text("+1", style = Type.h3, color = Ink.ink)
            }
        }
        SpacerH(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToyButton("Done", Modifier.weight(1f), color = Ink.card, textColor = Ink.ink) { onDone() }
            if (!s.replay) ToyButton("Again", Modifier.weight(1f), color = Ink.strong, textColor = Ink.onStrong) { onAgain() }
        }
    }
}

/** Your three, standing ready: you can poke them while you wait. */
@Composable
private fun TeamOnStage(team: List<Account.Owned>) {
    val density = LocalDensity.current.density
    val members = remember(team.map { it.id }) { team.mapNotNull { Wilds.preview(it.kind, it.form, it.gold) } }
    val engine = rememberPinnedEngine("arena-" + team.joinToString { "${it.id}" }, members, 72f, dressed = false)
    EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 72f, sz.height * 0.68f) })
}

/** Who you'd meet: their three facing yours, the first of each in front. */
@Composable
private fun Versus(mine: List<Battle.Pick>, m: Account.Match) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(Modifier.fillMaxWidth()) {
            Text("You", style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
            Text(m.foe.handle?.let { "@$it" } ?: if (m.foe.wild) "Wild team" else "Someone", style = Type.h3, color = Ink.ink, maxLines = 1)
        }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Trio(mine, flip = false, modifier = Modifier.weight(1f))
            Text("vs", style = Type.h2, color = Ink.faint)
            Trio(m.foe.team, flip = true, modifier = Modifier.weight(1f))
        }
        val (word, color) = when {
            m.chance >= 0.62 -> "Good odds" to Ink.mint
            m.chance <= 0.38 -> "Tough" to Ink.accent
            else -> "Even" to Ink.sun
        }
        Box(Modifier.align(Alignment.CenterHorizontally)) { Tag(hd(word), color, Ink.ink) }
    }
}

@Composable
private fun Trio(picks: List<Battle.Pick>, flip: Boolean, modifier: Modifier) {
    Box(modifier.height(190.dp).graphicsLayer { scaleX = if (flip) -1f else 1f }, contentAlignment = Alignment.Center) {
        // the two waiting behind, the first in front
        picks.getOrNull(1)?.let { Box(Modifier.offset(x = (-30).dp, y = (-36).dp)) { WildFace(it.kind, it.form, it.gold, 70) } }
        picks.getOrNull(2)?.let { Box(Modifier.offset(x = 30.dp, y = (-36).dp)) { WildFace(it.kind, it.form, it.gold, 70) } }
        picks.getOrNull(0)?.let { Box(Modifier.offset(y = 30.dp)) { WildFace(it.kind, it.form, it.gold, 104) } }
    }
}

@Composable
private fun PastRow(p: Account.Past, onWatch: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().squishy(onClick = onWatch).semantics { contentDescription = "Watch" }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(if (p.won) Ink.mint else Ink.line))
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Text(p.foe.handle?.let { "@$it" } ?: if (p.foe.wild) "Wild team" else "Someone", style = Type.body, color = Ink.ink, maxLines = 1)
            Text(
                (if (p.won) "Won" else "Lost") + (if (p.friendly) " · friendly" else "") + (if (p.away) " · they came to you" else ""),
                style = Type.small, color = Ink.soft, maxLines = 1,
            )
        }
        Row(Modifier.graphicsLayer { scaleX = -1f }) {
            for (f in p.foe.team.take(3).reversed()) WildFace(f.kind, f.form, f.gold, 38)
        }
        if (p.reward == "box") { SpacerW(6.dp); GiftBox(Modifier.size(24.dp), ribbon = Ink.accent) }
    }
}
