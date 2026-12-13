package app.thematic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.thematic.character.Tier
import app.thematic.character.Wilds
import app.thematic.net.Account
import app.thematic.net.Supa
import kotlinx.coroutines.launch

private fun Throwable.key() = (this as? Supa.Fail)?.key ?: "offline"
private fun who(h: String?) = h?.let { "@$it" } ?: "Someone"

/** Friends: asks to answer, swaps to decide on, everyone you know, and a way to add someone. */
@Composable
fun PalsScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val friends by Account.friends.collectAsState()
    val trades by Account.trades.collectAsState()
    var name by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { Account.refreshSocial() } }
    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true; note = null
        scope.launch { runCatching { block() }.onFailure { note = sorry(it.key()) }; busy = false }
    }
    fun add() {
        val h = name.trim().removePrefix("@").lowercase()
        if (h.length < 3) return
        act { Account.friendAsk(h); name = "" }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding()
            .padding(horizontal = 16.dp).padding(top = 10.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Header("Friends", onBack = { nav.popBackStack() })

        // add someone by name
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(54.dp).clip(Shapes.pill).background(Ink.card)
                    .border(1.5.dp, Ink.line, Shapes.pill).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("@", style = Type.h3, color = Ink.soft)
                BasicTextField(
                    name, { v -> name = v.lowercase().filter { it.isLetterOrDigit() || it == '_' }.take(20) },
                    Modifier.weight(1f).padding(start = 4.dp).testTag("friend-name"),
                    textStyle = Type.h3.copy(color = Ink.ink), singleLine = true, cursorBrush = SolidColor(Ink.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { add() }),
                )
            }
            SpacerW(10.dp)
            ToyButton("Add", Modifier.width(96.dp), height = 54.dp, enabled = name.length >= 3 && !busy) { add() }
        }
        note?.let { Text(it, style = Type.body, color = Ink.accentText) }

        // people asking to be friends
        val asks = friends.filter { it.asksYou }
        if (asks.isNotEmpty()) {
            SectionLabel("Asks")
            ListCard(asks) { f ->
                PersonRow(f.handle) {
                    SmallButton("No", Ink.cream, Ink.ink) { act { Account.friendAnswer(f.handle, false) } }
                    SpacerW(8.dp)
                    SmallButton("Yes", Ink.strong, Ink.onStrong) { act { Account.friendAnswer(f.handle, true) } }
                }
            }
        }

        // swaps waiting on someone
        val open = trades.filter { it.open }
        if (open.isNotEmpty()) {
            SectionLabel("Swaps")
            ListCard(open) { t -> SwapRow(t, busy, ::act) }
        }

        // everyone you know
        val known = friends.filter { it.isFriend }
        val waiting = friends.filter { it.state == "asked" }
        if (known.isNotEmpty() || waiting.isNotEmpty()) {
            SectionLabel("Friends")
            ListCard(known + waiting) { f ->
                Row(
                    Modifier.fillMaxWidth().then(if (f.isFriend) Modifier.squishy { nav.navigate("friend/${f.handle}") } else Modifier)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Initial(f.handle)
                    SpacerW(12.dp)
                    Column(Modifier.weight(1f)) {
                        Text("@${f.handle}", style = Type.body, color = Ink.ink, maxLines = 1)
                        Text(if (f.isFriend) "${f.owned} found" else "Asked", style = Type.small, color = Ink.soft)
                    }
                    if (f.isFriend) Text("›", style = Type.h2, color = Ink.soft)
                }
            }
        }

        // a quiet, empty start
        if (friends.isEmpty() && open.isEmpty()) {
            SpacerH(30.dp)
            Text("👋", style = Type.hero, modifier = Modifier.align(Alignment.CenterHorizontally))
            Text("Add a friend by their name.", style = Type.body, color = Ink.soft, modifier = Modifier.align(Alignment.CenterHorizontally))
        }

        // swaps that ended lately
        val ended = trades.filter { !it.open }.take(6)
        if (ended.isNotEmpty()) {
            SectionLabel("Lately")
            ListCard(ended) { t ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    t.give?.let { WildFace(it.kind, it.form, it.gold, 40) }
                    Text("⇄", style = Type.h3, color = Ink.faint, modifier = Modifier.padding(horizontal = 4.dp))
                    t.want?.let { WildFace(it.kind, it.form, it.gold, 40) }
                    SpacerW(10.dp)
                    Column(Modifier.weight(1f)) {
                        Text(who(t.with), style = Type.body, color = Ink.ink, maxLines = 1)
                        Text(
                            when (t.status) { "done" -> "Swapped"; "declined" -> "Said no"; "cancelled" -> "Called off"; else -> "Ran out of time" },
                            style = Type.small, color = Ink.soft,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwapRow(t: Account.Trade, busy: Boolean, act: (suspend () -> Unit) -> Unit) {
    // what you'd get on the left, what you'd give on the right
    val get = if (t.mine) t.want else t.give
    val give = if (t.mine) t.give else t.want
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(who(t.with), style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1)
            if (t.mine) Text("Waiting", style = Type.small, color = Ink.soft)
        }
        SpacerH(8.dp)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            SwapSide(give, "You give")
            Text("⇄", style = Type.h1, color = Ink.faint, modifier = Modifier.padding(horizontal = 10.dp))
            SwapSide(get, "You get")
        }
        SpacerH(10.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (t.mine) ToyButton("Call off", Modifier.weight(1f), height = 46.dp, color = Ink.cream, textColor = Ink.ink, enabled = !busy) { act { Account.cancel(t.id) } }
            else {
                ToyButton("No", Modifier.weight(1f), height = 46.dp, color = Ink.cream, textColor = Ink.ink, enabled = !busy) { act { Account.answer(t.id, false) } }
                ToyButton("Swap", Modifier.weight(1f), height = 46.dp, color = Ink.strong, textColor = Ink.onStrong, enabled = !busy) { act { Account.answer(t.id, true) } }
            }
        }
    }
}

@Composable
private fun SwapSide(c: Account.Owned?, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(110.dp)) {
        Box(Modifier.size(84.dp).clip(Shapes.r(18)).background(Ink.card).border(1.5.dp, Ink.line, Shapes.r(18)), contentAlignment = Alignment.Center) {
            if (c != null) WildFace(c.kind, c.form, c.gold, 76)
        }
        SpacerH(4.dp)
        Text(c?.wild?.name ?: "?", style = Type.small, color = Ink.ink, maxLines = 1)
        Text(label, style = Type.tiny, color = Ink.soft)
    }
}

// ─────────────── a friend's page ───────────────

/** A friend's collection: battle them, or tap one of theirs to offer a swap. */
@Composable
fun FriendScreen(handle: String) {
    val nav = LocalNav.current
    var shown by remember { mutableStateOf<Account.Shown?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(handle) { runCatching { Account.collectionOf(handle) }.onSuccess { shown = it }.onFailure { note = sorry(it.key()) } }
    val theirs = shown?.creatures.orEmpty()
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().testTag("friend-grid"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 40.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(span = { GridItemSpan(3) }) {
            Column(Modifier.statusBarsPadding().padding(top = 10.dp)) {
                Header("@$handle", onBack = { nav.popBackStack() }) {
                    Box(
                        Modifier.size(46.dp).clip(CircleShape).background(Ink.card)
                            .squishy { Sheets.show { FriendMenu(handle) } }.semantics { contentDescription = "More" },
                        contentAlignment = Alignment.Center,
                    ) { Text("•••", style = Type.small, color = Ink.ink) }
                }
                SpacerH(12.dp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${theirs.distinctBy { it.kind }.size} of ${Wilds.all.size}", style = Type.h3, color = Ink.soft, modifier = Modifier.weight(1f))
                    ToyButton("Battle", Modifier.width(130.dp), height = 48.dp, color = Ink.strong, textColor = Ink.onStrong) {
                        nav.navigate("arena?friend=$handle")
                    }
                }
                note?.let { SpacerH(8.dp); Text(it, style = Type.body, color = Ink.accentText) }
            }
        }
        for (t in Tier.entries.reversed()) {
            val ws = theirs.filter { it.tier == t.ordinal }.sortedWith(compareBy({ it.kind }, { -it.form }))
            if (ws.isEmpty()) continue
            item(span = { GridItemSpan(3) }) {
                Row(Modifier.padding(top = 8.dp, start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(Color(t.color), 10.dp); SpacerW(8.dp)
                    Text(hd(t.label), style = Type.h3, color = Ink.ink)
                }
            }
            items(ws, key = { it.id }) { c ->
                Column(
                    Modifier.fillMaxWidth().clip(Shapes.r(18)).background(Ink.card)
                        .border(if (t != Tier.COMMON) 1.5.dp else 1.dp, if (t != Tier.COMMON) Color(t.color) else Ink.line, Shapes.r(18))
                        .squishy { Sheets.show { OfferSheet(handle, c) } }
                        .semantics { contentDescription = c.wild?.name ?: "" }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    WildFace(c.kind, c.form, c.gold, 84)
                    Text(c.wild?.name ?: "", style = Type.small, color = Ink.ink, maxLines = 1)
                }
            }
        }
    }
}

/** Offer one of yours, of the same kind of rare, for one of theirs. */
@Composable
private fun OfferSheet(handle: String, want: Account.Owned) {
    val scope = rememberCoroutineScope()
    val mine by Account.creatures.collectAsState()
    // the same tier, and not already on offer
    val can = remember(mine) { mine.filter { it.tier == want.tier && !it.offered }.sortedWith(compareBy({ it.kind }, { -it.form })) }
    var pick by remember { mutableStateOf<Long?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    BottomPanel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            SwapSide(can.firstOrNull { it.id == pick }, "You give")
            Text("⇄", style = Type.h1, color = Ink.faint, modifier = Modifier.padding(horizontal = 10.dp))
            SwapSide(want, "@$handle's")
        }
        SpacerH(12.dp)
        if (can.isEmpty()) {
            Text("You need a ${Tier.entries[want.tier].label.lowercase()} one to swap.", style = Type.body, color = Ink.soft, textAlign = TextAlign.Center)
        } else {
            LazyVerticalGrid(
                GridCells.Fixed(4), Modifier.fillMaxWidth().height(if (can.size > 4) 200.dp else 100.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(can, key = { it.id }) { c ->
                    val on = pick == c.id
                    Box(
                        Modifier.aspectRatio(1f).clip(Shapes.r(16)).background(Ink.card)
                            .border(if (on) 2.dp else 1.dp, if (on) Ink.accent else Ink.line, Shapes.r(16))
                            .squishy { pick = c.id }.semantics { contentDescription = c.wild?.name ?: "" },
                        contentAlignment = Alignment.Center,
                    ) { WildFace(c.kind, c.form, c.gold, 64) }
                }
            }
        }
        note?.let { SpacerH(8.dp); Text(it, style = Type.body, color = Ink.accentText) }
        SpacerH(14.dp)
        ToyButton(
            if (sent) "Sent" else "Offer", Modifier.fillMaxWidth(),
            color = if (sent) Ink.mint else Ink.strong, textColor = if (sent) Ink.ink else Ink.onStrong,
            enabled = pick != null && !busy && !sent,
        ) {
            val give = pick ?: return@ToyButton
            busy = true; note = null
            scope.launch {
                runCatching { Account.offer(give, want.id) }.onSuccess { sent = true }.onFailure { note = sorry(it.key()) }
                busy = false
            }
        }
    }
}

/** Unfriend, block or report: tucked away, two taps from anywhere. */
@Composable
private fun FriendMenu(handle: String) {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var reporting by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }
    fun go(block: suspend () -> Unit, leave: Boolean) {
        scope.launch {
            runCatching { block() }.onSuccess {
                if (leave) { Sheets.close(); nav.popBackStack() } else done = "Thanks. We'll take a look."
            }.onFailure { done = sorry(it.key()) }
        }
    }
    BottomPanel {
        Text("@$handle", style = Type.h2, color = Ink.ink)
        SpacerH(14.dp)
        done?.let { Text(it, style = Type.body, color = Ink.soft); SpacerH(14.dp); ToyButton("OK", Modifier.fillMaxWidth()) { Sheets.close() }; return@BottomPanel }
        if (!reporting) {
            MenuItem("Remove friend") { go({ Account.friendRemove(handle) }, leave = true) }
            MenuItem("Block") { go({ Account.block(handle) }, leave = true) }
            MenuItem("Report", danger = true) { reporting = true }
        } else {
            for ((word, reason) in listOf("Their name" to "name", "Something else" to "other")) {
                MenuItem(word) { go({ Account.report(handle, reason) }, leave = false) }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, danger: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).height(54.dp).clip(Shapes.r(16)).background(Ink.card).squishy(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.button, color = if (danger) Ink.accentText else Ink.ink) }
}

// ─────────────── small parts ───────────────

@Composable
private fun Header(title: String, onBack: () -> Unit, end: @Composable () -> Unit = {}) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(46.dp).themedEdge(CircleShape).clip(CircleShape).background(Ink.card)
                .squishy(onClick = onBack).semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) { BackArrow(Ink.ink) }
        SpacerW(12.dp)
        Text(hd(title), style = Type.h1, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1)
        end()
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(hd(text), style = Type.h3, color = Ink.soft, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
}

@Composable
private fun <T> ListCard(items: List<T>, row: @Composable (T) -> Unit) {
    Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(22)).clip(Shapes.r(22)).background(Ink.card)) {
        items.forEachIndexed { i, it ->
            if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(Ink.line))
            row(it)
        }
    }
}

@Composable
private fun PersonRow(handle: String, end: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Initial(handle)
        SpacerW(12.dp)
        Text("@$handle", style = Type.body, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1)
        end()
    }
}

/** A round first letter: no photos, so nobody's face is ever shown. */
@Composable
private fun Initial(handle: String) {
    val hues = listOf(Ink.sun, Ink.mint, Ink.accent, Ink.sky)
    Box(Modifier.size(40.dp).clip(CircleShape).background(hues[Math.floorMod(handle.hashCode(), hues.size)]), contentAlignment = Alignment.Center) {
        Text(handle.take(1).uppercase(), style = Type.h3, color = Ink.ink)
    }
}

@Composable
private fun SmallButton(text: String, bg: Color, fg: Color, onClick: () -> Unit) {
    Box(Modifier.height(40.dp).clip(Shapes.pill).background(bg).squishy(onClick = onClick).padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
        Text(text, style = Type.button, color = fg)
    }
}
