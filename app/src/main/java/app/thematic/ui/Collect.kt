package app.thematic.ui

import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.thematic.battle.Moves
import app.thematic.character.Gift
import app.thematic.character.Spot
import app.thematic.character.Tier
import app.thematic.character.Wild
import app.thematic.character.Wilds
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Portrait
import app.thematic.net.Account
import app.thematic.net.SignIn
import app.thematic.net.Supa
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Collect: boxes to open, everything there is to find, your three for battles, friends and trades.
 * Only there when the app has a server to talk to; signing in is only needed here.
 */
@Composable
fun CollectScreen() {
    val session by Supa.session.collectAsState()
    val me by Account.me.collectAsState()
    val signIn by SignIn.state.collectAsState()
    LaunchedEffect(session) { if (session != null) runCatching { Account.refresh() } }
    when {
        session == null -> SignedOut(signIn)
        me == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("…", style = Type.h2, color = Ink.soft) }
        me?.handle == null -> PickName()
        else -> CollectHome(me!!)
    }
}

/** Plain words for what went wrong. */
fun sorry(key: String?): String = when (key) {
    "offline" -> "Can't reach Floofs right now."
    "taken" -> "Someone has that name."
    "bad_name" -> "3 to 20 letters, numbers or _."
    "wait" -> "You can change your name once a week."
    "no_boxes" -> "No boxes left."
    "too_soon", "max" -> "Not yet."
    "tired" -> "Your team needs a rest. Back tomorrow."
    "not_friends" -> "Only friends can do that."
    "no_team" -> "They haven't battled yet."
    "need_three" -> "Pick three."
    "not_found" -> "Nobody by that name."
    "private" -> "They keep their collection to themselves."
    "gone" -> "That one's gone. Try again."
    "limit" -> "That's all for today."
    "tier" -> "Swap the same kind: rare for rare."
    "resting", "too_new" -> "Not yet. Try again in a few days."
    "once" -> "That one has moved once already."
    "offered" -> "Already offered."
    "need_name" -> "Pick a name first."
    "no_creatures" -> "Find a creature first."
    "not_yours" -> "That one isn't yours any more."
    "bad_team" -> "Pick three."
    "signed_out" -> "Sign in again."
    "no_browser" -> "Couldn't open your browser."
    null -> ""
    else -> "Something went wrong. Try again."
}

private fun Throwable.key() = (this as? Supa.Fail)?.key ?: "offline"

// ─────────────── signed out ───────────────

@Composable
private fun SignedOut(state: SignIn.State) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val stars = remember { listOfNotNull(Wilds.preview("wild.skye", 1, false), Wilds.preview("wild.nimbus", 1, false), Wilds.preview("wild.comet", 1, false)) }
    val engine = rememberPinnedEngine("collect-hero", stars, 64f, dressed = false)
    // (scrolls when the window is short: the button and what it says never squeezed)
    Column(
        Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(hd("Collect"), style = Type.hero, color = Ink.ink)
        Box(Modifier.fillMaxWidth().height(190.dp).themedEdge(Shapes.card).clip(Shapes.card).background(Ink.card)) {
            EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 64f, sz.height - 26f * density) })
        }
        Text("Open boxes, find rare ones, battle and trade with friends.", style = Type.body, color = Ink.soft)
        ToyButton(
            if (state is SignIn.State.Waiting || state is SignIn.State.Finishing) "Signing in…" else "Sign in with Google",
            Modifier.fillMaxWidth(),
            enabled = state !is SignIn.State.Finishing,
        ) {
            SignIn.state.value = SignIn.State.Waiting
            runCatching { ctx.startActivity(Supa.signInIntent("google")) }.onFailure { SignIn.state.value = SignIn.State.Failed("no_browser") }
        }
        if (state is SignIn.State.Failed) Text(sorry(state.key), style = Type.small, color = Ink.accentText)
        Text(
            "Privacy", style = Type.small, color = Ink.soft, textDecoration = TextDecoration.Underline,
            modifier = Modifier.align(Alignment.CenterHorizontally)
                .clickable { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(PRIVACY))) } }
                .padding(10.dp),
        )
    }
}

/** The privacy policy Google's sign-in screen links to as well. */
const val PRIVACY = "https://floofs-world.miheretab.space/privacy"

// ─────────────── a name ───────────────

@Composable
private fun PickName() {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        if (busy) return
        busy = true; err = null
        scope.launch {
            runCatching { Account.claimHandle(name.trim().lowercase()) }.onFailure { err = sorry(it.key()) }
            busy = false
        }
    }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp).padding(top = 18.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(hd("Pick a name"), style = Type.hero, color = Ink.ink)
        Text("Friends find you by it.", style = Type.body, color = Ink.soft)
        Row(
            Modifier.fillMaxWidth().height(58.dp).themedEdge(Shapes.pill).clip(Shapes.pill).background(Ink.card)
                .border(1.5.dp, Ink.line, Shapes.pill).padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("@", style = Type.h3, color = Ink.soft)
            BasicTextField(
                name, { v -> name = v.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(20) },
                Modifier.weight(1f).padding(start = 4.dp).testTag("name"),
                textStyle = Type.h3.copy(color = Ink.ink), singleLine = true, cursorBrush = SolidColor(Ink.accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Done),
            )
        }
        ToyButton(if (busy) "…" else "Save", Modifier.fillMaxWidth(), enabled = name.length >= 3 && !busy) { save() }
        err?.let { Text(it, style = Type.small, color = Ink.accentText) }
    }
}

// ─────────────── the collection ───────────────

@Composable
private fun CollectHome(me: Account.Me) {
    val mine by Account.creatures.collectAsState()
    val nav = LocalNav.current
    val owned = remember(mine) { mine.groupBy { it.kind } }
    val picked by Account.lineupSet.collectAsState()
    val team = remember(mine, picked) { Account.team() }
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().testTag("collect"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 130.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(3) }) {
            val share = LocalShare.current
            Row(Modifier.statusBarsPadding().padding(top = 18.dp, start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(hd("Collect"), style = Type.hero, color = Ink.ink)
                    Text("@${me.handle} · ${owned.size} of ${Wilds.all.size}", style = Type.body, color = Ink.soft)
                }
                if (owned.isNotEmpty()) ShareButton { share(collectionCard(me.handle ?: "", mine)) }
            }
        }
        item(span = { GridItemSpan(3) }) { BoxCard(me) }
        if (team.size == 3) item(span = { GridItemSpan(3) }) { TeamCard(team) { nav.navigate("arena") } }
        item(span = { GridItemSpan(3) }) { FriendsRow(me) { nav.navigate("pals") } }
        for (t in Tier.entries) {
            val ws = Wilds.all.filter { it.tier == t }
            item(span = { GridItemSpan(3) }) {
                Row(Modifier.padding(top = 10.dp, start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(Color(t.color), 10.dp); SpacerW(8.dp)
                    Text(hd(t.label), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
                    Text("${ws.count { owned.containsKey(it.id) }} of ${ws.size}", style = Type.small, color = Ink.soft)
                }
            }
            items(ws, key = { it.id }) { w ->
                val copies = owned[w.id].orEmpty()
                WildTile(w, copies.maxWithOrNull(compareBy({ it.form }, { it.gold })), copies.size) {
                    copies.firstOrNull()?.let { c -> Sheets.show { WildSheet(c.id) } }
                }
            }
        }
    }
}

/** Your collection as a picture to post: your name, how many, and your six best. */
fun collectionCard(handle: String, mine: List<Account.Owned>): app.thematic.share.ShareCard.Collection {
    val best = mine.groupBy { it.kind }.values.map { copies -> copies.maxWith(compareBy({ it.form }, { it.gold })) }
        .sortedWith(compareByDescending<Account.Owned> { it.tier }.thenByDescending { it.gold }.thenByDescending { it.form })
        .take(6).mapNotNull { c -> Wilds.preview(c.kind, c.form, c.gold)?.let { m -> m to (c.wild?.tier?.color ?: Tier.COMMON.color) } }
    val tiers = Tier.entries.map { t -> t.label to mine.filter { it.tier == t.ordinal }.distinctBy { it.kind }.size }
    return app.thematic.share.ShareCard.Collection(handle, best, mine.distinctBy { it.kind }.size, Wilds.all.size, tiers, Tier.entries.map { it.color })
}

@Composable
private fun FriendsRow(me: Account.Me, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card).squishy(onClick = onOpen)
            .semantics { contentDescription = "Friends" }.padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("👋", style = Type.h3); SpacerW(12.dp)
        Text(hd("Friends & trades"), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
        val waiting = me.asks + me.offers
        if (waiting > 0) Tag("$waiting", Ink.accent, Ink.onAccent)
        SpacerW(8.dp)
        Text("›", style = Type.h2, color = Ink.soft)
    }
}

@Composable
private fun BoxCard(me: Account.Me) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(me.boxes) { while (me.boxes == 0) { delay(30_000); now = System.currentTimeMillis() } }
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GiftBox(Modifier.size(64.dp), ribbon = Ink.accent)
        SpacerW(14.dp)
        Column(Modifier.weight(1f)) {
            Text(if (me.boxes == 1) "1 box" else "${me.boxes} boxes", style = Type.h2, color = Ink.ink)
            val next = me.nextBox
            if (next != null) Text("Next in ${until(next - now)}", style = Type.small, color = Ink.soft)
        }
        ToyButton("Open", Modifier.width(112.dp), height = 48.dp, enabled = me.boxes > 0) { Sheets.show { BoxReveal() } }
    }
}

private fun until(ms: Long): String {
    val m = (ms / 60_000L).coerceAtLeast(1)
    return if (m >= 60) "${m / 60}h ${m % 60}m" else "${m}m"
}

@Composable
private fun TeamCard(team: List<Account.Owned>, onBattle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null) { Sheets.show { TeamPicker() } }
            .semantics { contentDescription = "Your team" }) {
            for (c in team) { WildFace(c.kind, c.form, c.gold, 56); SpacerW(2.dp) }
        }
        ToyButton("Battle", Modifier.width(120.dp), height = 48.dp, color = Ink.strong, textColor = Ink.onStrong) { onBattle() }
    }
}

// ─────────────── pictures of creatures ───────────────

private val faces = LruCache<String, ImageBitmap>(96)

/** A still picture of a creature, drawn once off the main thread and kept. */
@Composable
fun rememberWild(kind: String, form: Int, gold: Boolean, sizeDp: Int): ImageBitmap? {
    val px = (sizeDp * LocalDensity.current.density).toInt()
    val key = "$kind|$form|$gold|$px"
    val img by produceState(faces.get(key), key) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.Default) {
            runCatching {
                val m = Wilds.preview(kind, form, gold) ?: return@runCatching null
                Portrait.snap(m, px, px, fill = 0.74f, at = 0.1f, dressed = false).asImageBitmap()
            }.getOrNull()
        }?.also { faces.put(key, it) }
    }
    return img
}

@Composable
fun WildFace(kind: String, form: Int, gold: Boolean, sizeDp: Int, hidden: Boolean = false) {
    val img = rememberWild(kind, form, gold, sizeDp)
    Box(Modifier.size(sizeDp.dp), contentAlignment = Alignment.Center) {
        if (img != null) Image(img, null, Modifier.fillMaxSize(), colorFilter = if (hidden) ColorFilter.tint(Ink.line) else null)
    }
}

@Composable
private fun WildTile(w: Wild, best: Account.Owned?, copies: Int, onClick: () -> Unit) {
    val have = best != null
    val tier = Color(w.tier.color)
    Column(
        Modifier.fillMaxWidth().clip(Shapes.r(18)).background(if (have) Ink.card else Ink.paper)
            .border(if (have && w.tier != Tier.COMMON) 1.5.dp else 1.dp, if (have && w.tier != Tier.COMMON) tier else Ink.line, Shapes.r(18))
            .squishy(enabled = have, onClick = onClick)
            .semantics { contentDescription = if (have) w.name else "Not found yet" }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            WildFace(w.id, best?.form ?: 1, best?.gold ?: false, 84, hidden = !have)
            if (!have) Text("?", style = Type.h2, color = Ink.soft, modifier = Modifier.align(Alignment.Center))
            if (copies > 1) Tag("×$copies", Ink.strong, Ink.onStrong, Modifier.align(Alignment.TopEnd))
            if (best?.gold == true) Text("★", style = Type.body, color = Color(0xFFD9A21E), modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp))
        }
        Text(if (have) w.name else " ", style = Type.small, color = Ink.ink, maxLines = 1)
    }
}

/** A cardboard box with a ribbon: flat, two tones, a bow on top. */
@Composable
fun GiftBox(modifier: Modifier, ribbon: Color, lid: Float = 0f) {
    Canvas(modifier) { giftBox(Offset.Zero, size.width, size.height, ribbon, lid) }
}

/** The same box drawn straight onto a canvas, [w] by [h] from [at] (a lid of 1 is off and gone). */
fun DrawScope.giftBox(at: Offset, w: Float, h: Float, ribbon: Color, lid: Float = 0f) {
    val body = Color(0xFFE0B27A); val edge = Color(0xFFC9955C)
    val x = at.x; val y = at.y
    drawRoundRect(edge, Offset(x + w * 0.14f, y + h * 0.42f), Size(w * 0.72f, h * 0.5f), CornerRadius(w * 0.06f))
    drawRoundRect(body, Offset(x + w * 0.14f, y + h * 0.42f), Size(w * 0.72f, h * 0.46f), CornerRadius(w * 0.06f))
    drawRect(ribbon, Offset(x + w * 0.44f, y + h * 0.42f), Size(w * 0.12f, h * 0.5f))
    // the lid: lifts, tips and is gone as the box opens
    val ly = y + h * 0.3f - lid * h * 0.5f
    val a = (1f - lid * 1.4f).coerceIn(0f, 1f)
    if (a > 0f) rotate(-28f * lid, Offset(x + w * 0.5f, ly + h * 0.07f)) {
        drawRoundRect(edge, Offset(x + w * 0.08f, ly + h * 0.02f), Size(w * 0.84f, h * 0.14f), CornerRadius(w * 0.05f), alpha = a)
        drawRoundRect(body, Offset(x + w * 0.08f, ly), Size(w * 0.84f, h * 0.14f), CornerRadius(w * 0.05f), alpha = a)
        drawRect(ribbon, Offset(x + w * 0.44f, ly), Size(w * 0.12f, h * 0.16f), alpha = a)
        drawCircle(ribbon, w * 0.1f, Offset(x + w * 0.38f, ly - h * 0.04f), alpha = a)
        drawCircle(ribbon, w * 0.1f, Offset(x + w * 0.62f, ly - h * 0.04f), alpha = a)
        drawCircle(edge, w * 0.05f, Offset(x + w * 0.5f, ly - h * 0.01f), alpha = a)
    }
}

// ─────────────── sheets over everything ───────────────

/** One full-screen sheet at a time, above the tab bar, closed by back or a tap outside. */
object Sheets {
    val current = mutableStateOf<(@Composable () -> Unit)?>(null)
    fun show(content: @Composable () -> Unit) { current.value = content }
    fun close() { current.value = null }
}

@Composable
fun SheetHost() {
    // a sheet belongs to this screen: when the app's screen goes away, so does the sheet
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { Sheets.close() } }
    val c = Sheets.current.value ?: return
    BackHandler { Sheets.close() }
    c()
}

/** A panel from the bottom over a dimmed page. */
@Composable
fun BottomPanel(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.42f)).clickable(remember { MutableInteractionSource() }, null) { Sheets.close() }) {
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().widthIn(max = 560.dp)
                .clip(Shapes.bottom(28)).background(Ink.cream)
                .clickable(remember { MutableInteractionSource() }, null) { }
                .navigationBarsPadding().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.size(40.dp, 5.dp).clip(Shapes.pill).background(Ink.line))
            SpacerH(10.dp)
            content()
        }
    }
}

// ─────────────── one creature ───────────────

@Composable
fun WildSheet(id: Long) {
    val mine by Account.creatures.collectAsState()
    val c = mine.firstOrNull { it.id == id } ?: return
    val w = c.wild ?: return
    val settings by Store.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf<String?>(null) }
    val density = LocalDensity.current.density
    val member = remember(c.kind, c.form, c.gold) { Wilds.preview(c.kind, c.form, c.gold)!! }
    val engine = rememberPinnedEngine("sheet-${c.kind}-${c.form}-${c.gold}", listOf(member), 96f, dressed = false)
    val inSquad = settings.squad.any { it.memberId == c.kind }
    BottomPanel {
        Box(Modifier.fillMaxWidth().height(200.dp).clip(Shapes.card).background(Ink.card)) {
            EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 96f, sz.height - 20f * density) })
        }
        SpacerH(14.dp)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(w.name, style = Type.h1, color = Ink.ink, modifier = Modifier.weight(1f))
            Tag(hd(w.tier.label), Color(w.tier.color), Color.White)
        }
        SpacerH(8.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Fact("${w.element.emoji} ${w.element.label}")
            if (w.gift != Gift.NONE) Fact(Moves.of(w).word)
            Fact(Wilds.formName(c.form))
            if (c.gold) Fact("Gold")
        }
        SpacerH(10.dp)
        Text(w.bio, style = Type.body, color = Ink.soft, modifier = Modifier.fillMaxWidth())
        SpacerH(6.dp)
        Text("#${c.serial}" + (c.foundBy?.let { " · found by @$it" } ?: ""), style = Type.small, color = Ink.faint, modifier = Modifier.fillMaxWidth())
        SpacerH(16.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (c.canGrow(System.currentTimeMillis())) {
                ToyButton("Grow", Modifier.weight(1f), height = 50.dp) {
                    scope.launch { runCatching { Account.grow(c.id) }.onFailure { err = sorry(it.key()) } }
                }
            }
            ToyButton(
                if (inSquad) "In squad" else "Add to squad", Modifier.weight(1f), height = 50.dp,
                color = if (inSquad) Ink.mint else Ink.strong, textColor = if (inSquad) Ink.ink else Ink.onStrong,
                enabled = inSquad || settings.squad.size < Store.SQUAD_MAX,
            ) {
                if (inSquad) Store.update { s -> s.copy(squad = s.squad.filterNot { it.memberId == c.kind }) }
                else if (Unlock.need(settings.squad.size < app.thematic.net.Pass.friendsMax)) Store.update { s -> s.copy(squad = s.squad + SquadSlot(c.kind, Spot.ROAM)) }
            }
        }
        err?.let { SpacerH(8.dp); Text(it, style = Type.small, color = Ink.accentText) }
    }
}

@Composable
private fun Fact(text: String) {
    Box(Modifier.clip(Shapes.pill).border(1.dp, Ink.line, Shapes.pill).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(text, style = Type.small, color = Ink.ink, maxLines = 1)
    }
}

// ─────────────── opening a box ───────────────

/**
 * A box to open. Three taps (or Space / Enter on a computer): each one fills a dot, and the next dot has a hand on
 * it; left alone, the box wiggles now and then. The third lifts the lid, and what was inside rises out of the box
 * into a tile, with one button to put it on the screen. The arrow, or Esc on a computer, leaves at any time.
 * [openBox] asks the server (tests hand in their own).
 */
@Composable
fun BoxReveal(openBox: suspend () -> Pair<Account.Owned, Boolean> = { Account.openBox() }) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val nav = LocalNav.current
    var taps by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Result<Pair<Account.Owned, Boolean>>?>(null) }
    var open by remember { mutableStateOf(false) }
    var odds by remember { mutableStateOf(false) }
    val tilt = remember { Animatable(0f) }
    val squash = remember { Animatable(1f) }
    val lid = remember { Animatable(0f) }
    val rise = remember { Animatable(0f) }
    val me by Account.me.collectAsState()
    val settings by Store.settings.collectAsState()
    val focus = remember { FocusRequester() }
    fun again() { taps = 0; result = null; open = false; scope.launch { tilt.snapTo(0f); lid.snapTo(0f); rise.snapTo(0f) } }
    suspend fun wiggle(k: Float) {
        tilt.animateTo(k, tween(90)); tilt.animateTo(-k, tween(140)); tilt.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 300f))
    }
    fun tap() {
        if (open || taps >= 3 || result?.isFailure == true) return
        if (taps == 0) scope.launch { result = runCatching { openBox() } }
        taps++
        scope.launch { squash.snapTo(0.9f); squash.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = 500f)) }
        scope.launch { wiggle(4f + taps * 2f) }
    }
    // out with the squad, the same way as "Add to squad" (and the squad let out if it was resting)
    fun putOut(kind: String) {
        val s = Store.settings.value
        if (s.squad.any { it.memberId == kind } || s.squad.size >= Store.SQUAD_MAX) return
        if (!Unlock.need(s.squad.size < app.thematic.net.Pass.friendsMax)) return
        Store.update { it.copy(squad = it.squad + SquadSlot(kind, Spot.ROAM)) }
        if (!s.live) flipLive(ctx, true) { Sheets.close(); nav.navigate("setup") }
    }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // nobody tapping: every few seconds the box wiggles by itself, to show it can be tapped
    LaunchedEffect(taps, open, result) {
        if (open || taps >= 3 || result?.isFailure == true) return@LaunchedEffect
        while (true) { delay(3000); wiggle(7f) }
    }
    LaunchedEffect(taps, result) {
        if (taps >= 3 && !open && result?.isSuccess == true) {
            open = true
            launch { lid.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
            delay(140)
            rise.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = 220f))
        }
    }
    val got = result?.getOrNull()
    val tier = got?.first?.wild?.tier
    Box(
        Modifier.fillMaxSize().background(Ink.cream).testTag("reveal")
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) false
                else when (e.key) {
                    Key.Escape -> { Sheets.close(); true }
                    Key.Spacebar, Key.Enter, Key.NumPadEnter -> if (!open) { tap(); true } else false
                    else -> false
                }
            }
            .focusRequester(focus).focusable(),
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                RoundButton("Back", { Sheets.close() }) { BackArrow(Ink.ink) }
                Box(Modifier.weight(1f))
                RoundButton("Odds", { odds = !odds }) { Text("?", style = Type.h2, color = Ink.ink) }
            }
            if (odds) OddsRow()
            Box(
                Modifier.weight(1f).fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, enabled = !open) { tap() },
                contentAlignment = Alignment.Center,
            ) {
                if (!open) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    GiftBox(
                        Modifier.size(200.dp).rotate(tilt.value).scale(squash.value, 2f - squash.value).semantics { contentDescription = "Box" },
                        ribbon = if (taps >= 3 && tier != null) Color(tier.color) else Ink.accent,
                    )
                    SpacerH(28.dp)
                    if (result?.isFailure != true) TapDots(taps)
                } else if (got != null) Found(got.first, got.second, rise.value, lid.value)
            }
            val failed = result?.exceptionOrNull()
            when {
                failed != null -> { Text(sorry(failed.key()), style = Type.body, color = Ink.accentText); SpacerH(12.dp); ToyButton("OK", Modifier.fillMaxWidth()) { Sheets.close() } }
                open && got != null -> {
                    val kind = got.first.kind
                    val out = settings.squad.any { it.memberId == kind }
                    Column(Modifier.widthIn(max = 380.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        ToyButton(
                            if (out) "✓ On my screen" else "Put on my screen", Modifier.fillMaxWidth(),
                            color = if (out) Ink.mint else Ink.strong, textColor = if (out) Ink.ink else Ink.onStrong,
                            enabled = out || settings.squad.size < Store.SQUAD_MAX,
                        ) { if (out) Sheets.close() else putOut(kind) }
                        SpacerH(4.dp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            QuietButton("Keep") { Sheets.close() }
                            if ((me?.boxes ?: 0) > 0) QuietButton("Next box") { again() }
                        }
                    }
                }
            }
        }
    }
}

/** A round button for the corners: the arrow back, the odds. */
@Composable
private fun RoundButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(46.dp).themedEdge(CircleShape).clip(CircleShape).background(Ink.card)
            .squishy(onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** A button that says less than the main one: words only. */
@Composable
private fun QuietButton(text: String, onClick: () -> Unit) {
    Text(
        hd(text), style = Type.h3, color = Ink.soft,
        modifier = Modifier.clip(Shapes.pill).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

/** Three taps to open: done ones filled, the next with a hand on it, the rest still to go. */
@Composable
private fun TapDots(done: Int) {
    val bob = if (PreviewClock.spare) 0f else rememberInfiniteTransition(label = "tap")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "bob").value
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) { i ->
            val next = i == done
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(if (i < done) Ink.accent else if (next) Ink.card else Color.Transparent)
                    .border(2.dp, if (i < done) Ink.accent else if (next) Ink.ink else Ink.faint.copy(alpha = 0.55f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (next) TapHand(Ink.ink, Modifier.size(24.dp).offset(y = (bob * 3f - 1f).dp).scale(1f - bob * 0.08f))
            }
        }
    }
}

/** A flat little hand, finger up: "tap here". */
@Composable
fun TapHand(ink: Color, modifier: Modifier = Modifier) {
    Spacer(
        modifier.drawWithCache {
            val u = size.minDimension / 24f
            fun part(l: Float, t: Float, r: Float, b: Float, rad: Float) =
                Path().apply { addRoundRect(RoundRect(l * u, t * u, r * u, b * u, CornerRadius(rad * u))) }
            var hand = part(8.4f, 1.2f, 12.8f, 15f, 2.2f)
            for (p in listOf(
                part(12.2f, 8f, 15.8f, 15f, 1.8f), part(15.2f, 9.2f, 18.8f, 15.6f, 1.8f),
                part(6.4f, 11f, 19f, 22.6f, 4f), part(3.6f, 12.6f, 9.4f, 16.8f, 2.1f),
            )) { val was = hand; hand = Path().apply { op(was, p, PathOperation.Union) } }
            onDrawBehind {
                drawPath(hand, Ink.card)
                drawPath(hand, ink, style = Stroke(1.7f * u, join = StrokeJoin.Round))
            }
        },
    )
}

/** What came out of the box: a tile that rises out of it, the open box under it. */
@Composable
private fun Found(c: Account.Owned, fresh: Boolean, rise: Float, lid: Float) {
    val w = c.wild ?: return
    val density = LocalDensity.current.density
    val member = remember(c.id) { Wilds.preview(c.kind, c.form, c.gold)!! }
    val engine = rememberPinnedEngine("reveal-${c.id}", listOf(member), 108f, dressed = false)
    val tier = Color(w.tier.color)
    val edge = w.tier != Tier.COMMON
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.width(236.dp)
                .graphicsLayer {
                    translationY = (1f - rise) * 120.dp.toPx()
                    val s = 0.5f + 0.5f * rise; scaleX = s; scaleY = s
                    alpha = rise.coerceIn(0f, 1f)
                }
                .themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card)
                .border(if (edge) 2.dp else 1.dp, if (edge) tier else Ink.line, Shapes.r(24))
                .padding(bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().height(186.dp)) {
                EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 108f, sz.height - 10f * density) })
                Row(Modifier.align(Alignment.TopStart).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (fresh) Tag(hd("New"), Ink.sun)
                    if (c.gold) Tag(hd("Gold"), Color(0xFFE7B84C), Color(0xFF3B2A10))
                }
            }
            Text(w.name, style = Type.h2, color = Ink.ink, maxLines = 1)
            SpacerH(6.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Tag(hd(w.tier.label), tier, Color.White)
                if (w.gift != Gift.NONE) { SpacerW(8.dp); Text("${w.element.emoji} ${Moves.of(w).word}", style = Type.small, color = Ink.soft, maxLines = 1) }
            }
        }
        // the box it came out of, lid off: big at first (as it was), then settling
        GiftBox(
            Modifier.size(120.dp).graphicsLayer {
                translationY = -44.dp.toPx()
                val s = 1f + 0.5f * (1f - rise).coerceIn(0f, 1f); scaleX = s; scaleY = s
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.92f)
            },
            ribbon = tier, lid = lid,
        )
    }
}

@Composable
private fun OddsRow() {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
        for (t in Tier.entries) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Dot(Color(t.color), 14.dp)
            SpacerH(4.dp)
            Text(hd(t.label), style = Type.tiny, color = Ink.soft)
            Text("${app.thematic.character.Odds.of(t)}%", style = Type.small, color = Ink.ink)
        }
    }
}

// ─────────────── choosing the three ───────────────

@Composable
fun TeamPicker(onDone: () -> Unit = { Sheets.close() }) {
    val mine by Account.creatures.collectAsState()
    var picked by remember { mutableStateOf(Account.team().map { it.id }) }
    BottomPanel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(hd("Your three"), style = Type.h2, color = Ink.ink, modifier = Modifier.weight(1f))
            Text("${picked.size}/3", style = Type.h3, color = Ink.soft)
        }
        SpacerH(10.dp)
        LazyVerticalGrid(
            GridCells.Fixed(4), Modifier.fillMaxWidth().height(320.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(mine, key = { it.id }) { c ->
                val n = picked.indexOf(c.id)
                Box(
                    Modifier.aspectRatio(1f).clip(Shapes.r(16)).background(Ink.card)
                        .border(if (n >= 0) 2.dp else 1.dp, if (n >= 0) Ink.accent else Ink.line, Shapes.r(16))
                        .squishy {
                            picked = if (n >= 0) picked - c.id else if (picked.size < 3) picked + c.id else picked.drop(1) + c.id
                        }.semantics { contentDescription = c.wild?.name ?: "" },
                    contentAlignment = Alignment.Center,
                ) {
                    WildFace(c.kind, c.form, c.gold, 64)
                    if (n >= 0) Box(Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape).background(Ink.accent), contentAlignment = Alignment.Center) {
                        Text("${n + 1}", style = Type.tiny, color = Ink.onAccent, textAlign = TextAlign.Center)
                    }
                }
            }
        }
        SpacerH(14.dp)
        ToyButton("Done", Modifier.fillMaxWidth(), enabled = picked.size == 3) { Account.lineup = picked; onDone() }
    }
}

/** Something to fill a box's corner with while it loads. */
@Composable
fun BoxScope.Loading() { Text("…", style = Type.h2, color = Ink.soft, modifier = Modifier.align(Alignment.Center)) }
