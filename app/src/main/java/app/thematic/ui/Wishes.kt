package app.thematic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.thematic.BuildConfig
import app.thematic.net.Notes
import app.thematic.net.Pass
import app.thematic.net.Supa
import kotlinx.coroutines.launch

/** The pass, at the top of Settings: a way in for those without, a quiet tick for those with. */
@Composable
internal fun PassCard() {
    if (!Supa.ready) return
    val on = Pass.on
    if (!on && !Pass.selling) return
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card)
            .then(if (on) Modifier else Modifier.squishy { Unlock.show() })
            .padding(horizontal = 18.dp, vertical = 16.dp).testTag("pass-card"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (on) "Everything's unlocked" else "Unlock everything", style = Type.h3, color = Ink.ink)
            if (!on) Text("Every squad, outfit, move and look", style = Type.small, color = Ink.soft)
        }
        if (on) Text("✓", style = Type.h3, color = Ink.accentText)
        else Box(Modifier.clip(Shapes.pill).background(Ink.accent).padding(horizontal = 14.dp, vertical = 8.dp)) {
            Text(Pass.PRICE, style = Type.small, color = Ink.onAccent)
        }
    }
}

/** A newer app is on the website: one line that takes them there. */
@Composable
internal fun UpdateRow() {
    val v = Pass.newer ?: return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.sun)
            .squishy {
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("${Pass.SITE}/download" + if (IS_LINUX) "#linux" else if (IS_WINDOWS) "#windows" else if (IS_DESKTOP) "#mac" else ""))) }
            }.padding(horizontal = 18.dp, vertical = 16.dp).testTag("update-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Get Floofs $v", style = Type.h3, color = Ink.onSun, modifier = Modifier.weight(1f))
        Text("→", style = Type.h3, color = Ink.onSun)
    }
}

/** The way to the wish page: one line, at the top of Settings and at the end of the pack shelf. */
@Composable
internal fun WishRow(text: String = "Ask for a character") {
    if (!Supa.ready) return
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card)
            .squishy { nav.navigate("wish") }.padding(horizontal = 18.dp, vertical = 16.dp).testTag("wish-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
        Text("→", style = Type.h3, color = Ink.accentText)
    }
}

@Composable
fun WishScreen() {
    val nav = LocalNav.current
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 40.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("←", style = Type.h2, color = Ink.ink, modifier = Modifier.clip(Shapes.pill).squishy { nav.popBackStack() }.padding(10.dp).testTag("wish-back"))
            SpacerW(6.dp)
            Text(hd("Tell us"), style = Type.h1, color = Ink.ink)
        }
        SpacerH(14.dp)
        WishCard()
    }
}

/** A picture going with a note: [jpeg] already made small (see [Notes.PIC_SIDE]), [thumb] a little copy for its slot. */
internal class Pic(val jpeg: ByteArray, val thumb: ImageBitmap)

/** For tests: pictures already chosen on the Tell us card. */
internal val LocalWishPics = staticCompositionLocalOf<SnapshotStateList<Pic>?> { null }

/**
 * Ask for a character, or say anything else, with up to three pictures (a hat they like, something that looks
 * wrong). Goes straight to the people who make Floofs.
 */
@Composable
internal fun WishCard() {
    if (!Supa.ready) return
    val own = remember { mutableStateListOf<Pic>() }
    val pics = LocalWishPics.current ?: own
    val scope = rememberCoroutineScope()
    var wish by rememberSaveable { mutableStateOf(true) }
    var text by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var sent by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    val add: (List<Pic>, Int) -> Unit = { got, missed ->
        val room = Notes.PICS - pics.size
        pics.addAll(got.take(room))
        sent = false
        said = if (missed > 0) wishSorry("bad_picture") else null
    }
    val choose = rememberPictureChooser(add)
    Column(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.card)
            .pictureDrop(room = { if (busy) 0 else Notes.PICS - pics.size }, over = { over = it }, got = add)
            .padding(18.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("A character I want", wish, color = Ink.accent, modifier = Modifier.testTag("wish-kind")) { wish = true }
            Chip("Something else", !wish, color = Ink.accent, modifier = Modifier.testTag("feedback-kind")) { wish = false }
        }
        SpacerH(10.dp)
        Box(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(Shapes.r(16)).background(Ink.cream)
                .border(1.5.dp, Ink.line, Shapes.r(16)).padding(14.dp),
        ) {
            if (text.isEmpty()) Text(if (wish) "A sleepy sloth in a scarf…" else "What should be better?", style = Type.body, color = Ink.faint)
            BasicTextField(
                text, { v -> text = v.take(Notes.MAX); said = null; sent = false },
                Modifier.fillMaxWidth().testTag("wish-text"),
                textStyle = Type.body.copy(color = Ink.ink), cursorBrush = SolidColor(Ink.accent), maxLines = 8,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Default),
            )
        }
        SpacerH(10.dp)
        // three square places for pictures: the chosen ones, then a "+" for each still free
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.testTag("wish-pics")) {
            for (i in 0 until Notes.PICS) {
                val pic = pics.getOrNull(i)
                if (pic != null) PicSlot(pic, enabled = !busy) { pics.remove(pic); said = null }
                else EmptySlot(over, enabled = !busy) { choose(Notes.PICS - pics.size) }
            }
        }
        SpacerH(12.dp)
        ToyButton(
            when { busy -> "Sending…"; sent -> "Sent. Thank you!"; else -> "Send" },
            Modifier.fillMaxWidth().testTag("wish-send"), height = 50.dp,
            color = if (sent) Ink.mint else Ink.accent, textColor = if (sent) Ink.ink else Ink.onAccent,
            enabled = !busy && (sent || text.trim().length >= 3 || pics.isNotEmpty()),
        ) {
            if (sent) return@ToyButton
            busy = true; said = null
            scope.launch {
                runCatching { Notes.send(wish, text, BuildConfig.VERSION_NAME, pics.map { it.jpeg }) }
                    .onSuccess { sent = true; text = ""; pics.clear() }
                    .onFailure { said = wishSorry((it as? Supa.Fail)?.key) }
                busy = false
            }
        }
        said?.let { SpacerH(8.dp); Text(it, style = Type.small, color = Ink.accentText) }
    }
}

private val SLOT = 80.dp

/** A free place for a picture: a dashed square with a "+". Filled and solid while a picture is held over the card. */
@Composable
private fun EmptySlot(over: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val shape = Shapes.r(16)
    val edge = if (over) Ink.accent else Ink.faint
    Box(
        Modifier.size(SLOT).clip(shape).background(if (over) Ink.accent.copy(alpha = 0.14f).compositeOver(Ink.cream) else Ink.cream)
            .drawBehind {
                val o = shape.createOutline(size, layoutDirection, this)
                drawOutline(o, edge, style = Stroke(1.5.dp.toPx(), pathEffect = if (over) null else PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))))
            }
            .squishy(enabled, onClick).semantics { contentDescription = "Add a picture" }.testTag("wish-pic-add"),
        contentAlignment = Alignment.Center,
    ) {
        val plus = if (over) Ink.accentText else Ink.soft
        Box(
            Modifier.size(22.dp).drawBehind {
                val w = 2.5.dp.toPx()
                drawLine(plus, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), w, StrokeCap.Round)
                drawLine(plus, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), w, StrokeCap.Round)
            },
        )
    }
}

/** A chosen picture, with a small × in its corner to take it out again. */
@Composable
private fun PicSlot(pic: Pic, enabled: Boolean, onRemove: () -> Unit) {
    val shape = Shapes.r(16)
    Box(Modifier.size(SLOT).clip(shape).background(Ink.cream).border(1.5.dp, Ink.line, shape).testTag("wish-pic")) {
        Image(pic.thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.align(Alignment.TopEnd).padding(5.dp).size(24.dp).clip(CircleShape).background(Ink.ink)
                .squishy(enabled, onRemove).semantics { contentDescription = "Remove" }.testTag("wish-pic-remove"),
            contentAlignment = Alignment.Center,
        ) { Text("×", style = Type.small, color = Ink.onInk) }
    }
}

/** What happened after giving or taking back the pass, for [who] as typed (a Floofs name or an email). */
internal fun passWords(how: String, who: String): String {
    val w = who.trim().lowercase()
    val name = if (w.contains('@') && !w.startsWith("@")) w else "@" + w.removePrefix("@")
    return when (how) {
        "given" -> "$name has the pass."
        "already" -> "$name already has it."
        "waiting" -> "It's theirs once they sign in with $w."
        "ended" -> "Taken back."
        "none" -> "$name doesn't have it."
        "paid" -> "$name paid for it, so it stays."
        else -> "Done."
    }
}

internal fun passSorry(t: Throwable, who: String): String = when (val k = (t as? Supa.Fail)?.key) {
    "not_found" -> "Nobody called @${who.trim().lowercase().removePrefix("@")}."
    "missing" -> "Run the latest extras.sql in Supabase first."
    else -> wishSorry(k)
}

internal fun wishSorry(key: String?) = when (key) {
    "limit" -> "That's plenty for today. Try again tomorrow."
    "too_short" -> "Say a little more."
    "bad_picture", "too_big" -> "That picture didn't work. Try another one."
    "offline" -> "No internet right now."
    else -> "That didn't send. Try again in a bit."
}

/** One line in Settings, only for whoever runs Floofs. */
@Composable
internal fun InboxRow() {
    if (!Pass.admin) return
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.strong)
            .squishy { nav.navigate("inbox") }.padding(horizontal = 18.dp, vertical = 16.dp).testTag("inbox-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Inbox", style = Type.h3, color = Ink.onStrong, modifier = Modifier.weight(1f))
        Text("→", style = Type.h3, color = Ink.onStrongAccent)
    }
}

/** Everything people have sent in: wishes and feedback, newest first. */
@Composable
fun InboxScreen() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var openOnly by rememberSaveable { mutableStateOf(true) }
    var notes by remember { mutableStateOf<List<Notes.Note>>(emptyList()) }
    var counts by remember { mutableStateOf<Notes.Counts?>(null) }
    var more by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf("loading") }   // loading | ok | the reason it failed
    var gift by rememberSaveable { mutableStateOf("") }
    var gifted by remember { mutableStateOf<String?>(null) }

    suspend fun load(older: Boolean = false) {
        runCatching {
            val page = Notes.list(openOnly, if (older) notes.lastOrNull()?.id else null)
            notes = if (older) notes + page else page
            more = page.size >= 60
            if (!older) counts = Notes.counts()
        }.onSuccess { state = "ok" }.onFailure { state = (it as? Supa.Fail)?.key ?: "server" }
    }
    LaunchedEffect(openOnly) { state = "loading"; load() }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().testTag("inbox"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("←", style = Type.h2, color = Ink.ink, modifier = Modifier.clip(Shapes.pill).squishy { nav.popBackStack() }.padding(10.dp).testTag("inbox-back"))
                SpacerW(6.dp)
                Text(hd("Inbox"), style = Type.h1, color = Ink.ink)
            }
            counts?.let { c ->
                SpacerH(4.dp)
                fun n(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"
                Text("${c.open} to read · ${n(c.wishes, "wish", "wishes")} · ${n(c.players, "player", "players")} · ${n(c.passes, "pass", "passes")}", style = Type.small, color = Ink.soft)
            }
            SpacerH(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("To read", openOnly, color = Ink.accent) { openOnly = true }
                Chip("Everything", !openOnly, color = Ink.accent, modifier = Modifier.testTag("inbox-all")) { openOnly = false }
            }
        }
        when {
            state == "loading" && notes.isEmpty() -> item { Text("…", style = Type.body, color = Ink.soft) }
            state == "not_allowed" -> item { Text("This is only for the people who run Floofs.", style = Type.body, color = Ink.soft) }
            state != "ok" && state != "loading" -> item { Text(wishSorry(state), style = Type.body, color = Ink.accentText) }
            notes.isEmpty() -> item { Text("Nothing new.", style = Type.body, color = Ink.soft) }
        }
        items(notes, key = { it.id }) { n ->
            Column(Modifier.fillMaxWidth().themedEdge(Shapes.r(20)).clip(Shapes.r(20)).background(Ink.card).padding(16.dp).testTag("note-${n.id}")) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Tag(if (n.wish) "Wish" else "Feedback", if (n.wish) Ink.sun else Ink.sky, if (n.wish) Ink.onSun else Ink.onPack)
                    SpacerW(8.dp)
                    Text(
                        listOfNotNull(
                            n.from?.let { "@$it" }, "has the pass".takeIf { n.pass }, n.app,
                            n.pics.size.takeIf { it > 0 }?.let { if (it == 1) "1 picture" else "$it pictures" },
                            ago((System.currentTimeMillis() - n.at).coerceAtLeast(0)),
                        ).joinToString(" · "),
                        style = Type.tiny, color = Ink.soft, maxLines = 1,
                    )
                }
                SpacerH(8.dp)
                Text(n.body, style = Type.body, color = if (n.done) Ink.soft else Ink.ink)
                SpacerH(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Chip(if (n.done) "Read ✓" else "Mark read", n.done, color = Ink.mint, modifier = Modifier.testTag("note-done-${n.id}")) {
                        scope.launch {
                            runCatching { Notes.done(n.id, !n.done) }.onSuccess {
                                notes = if (openOnly && !n.done) notes.filterNot { it.id == n.id } else notes.map { if (it.id == n.id) it.copy(done = !n.done) else it }
                                counts = counts?.let { c -> c.copy(open = (c.open + if (n.done) 1 else -1).coerceAtLeast(0)) }
                            }
                        }
                    }
                    Chip("Delete", false, modifier = Modifier.testTag("note-delete-${n.id}")) {
                        scope.launch { runCatching { Notes.delete(n.id) }.onSuccess { notes = notes.filterNot { it.id == n.id } } }
                    }
                }
            }
        }
        if (more) item { Chip("Older", false) { scope.launch { load(older = true) } } }
        item {
            SpacerH(16.dp)
            Card {
                Text("Give someone the pass", style = Type.h3, color = Ink.ink)
                SpacerH(10.dp)
                Box(
                    Modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.cream).border(1.5.dp, Ink.line, Shapes.pill).padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (gift.isEmpty()) Text("Floofs name or email", style = Type.body, color = Ink.soft)
                    BasicTextField(
                        gift, { v -> gift = v.lowercase().filter { it.isLetterOrDigit() || it in "_@.+-" }.take(80); gifted = null },
                        Modifier.fillMaxWidth().testTag("gift-name"),
                        textStyle = Type.body.copy(color = Ink.ink), singleLine = true, cursorBrush = SolidColor(Ink.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, keyboardType = KeyboardType.Email, imeAction = ImeAction.Done),
                    )
                }
                SpacerH(10.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (give in listOf(true, false)) Chip(if (give) "Give" else "Take back", false, color = Ink.accent, modifier = Modifier.testTag(if (give) "gift-give" else "gift-take")) {
                        val who = gift.trim()
                        if (who.removePrefix("@").length < 3) return@Chip
                        scope.launch {
                            gifted = runCatching { Notes.give(who, give) }.fold({ passWords(it, who) }, { passSorry(it, who) })
                        }
                    }
                }
                gifted?.let { SpacerH(8.dp); Text(it, style = Type.small, color = Ink.soft) }
            }
        }
    }
}
