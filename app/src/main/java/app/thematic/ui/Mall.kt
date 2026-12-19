package app.thematic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.engine.Portrait
import app.thematic.mall.Aisle
import app.thematic.mall.Catalog
import app.thematic.mall.Choice
import app.thematic.mall.Choreo
import app.thematic.mall.Closet
import app.thematic.mall.MoveDef
import app.thematic.mall.Piece
import app.thematic.mall.Shelf
import app.thematic.mall.doMove
import app.thematic.net.Pass
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * The Mall (docs/mac/brief-v5.md): on the left a fitting room with your floofs on a little stage, wearing what you
 * click and doing the move you pick; on the right the aisles, clothes first, then moves. Trying is free and instant,
 * locked or not; the button underneath says exactly what it will do. Everything is free with the pass, some things
 * without it. Nothing is sold by the piece.
 */

private sealed class Trying {
    data class Cloth(val piece: Piece, val way: Int) : Trying()
    data class Move(val move: MoveDef) : Trying()
}

private val AISLE_EMOJI = mapOf(
    Aisle.HATS to "🎩", Aisle.EYES to "👓", Aisle.NECK to "🧣", Aisle.TOPS to "👕", Aisle.FEET to "👟", Aisle.BACK to "🦸",
)

private val MOVE_EMOJI = mapOf(
    "wave" to "👋", "stretch" to "🙆", "giggle" to "🤭", "spin" to "🌀", "yawn" to "😪", "read" to "📖", "sip" to "☕",
    "think" to "💭", "pose" to "📸", "yarn" to "🧶", "workout" to "💪", "wiggle" to "🎶", "sway" to "🌙", "robot" to "🤖",
    "disco" to "🕺", "hula" to "🌺", "roof" to "🙌", "jazz" to "✨", "bob" to "🎧", "twirl" to "💫", "armwave" to "🌊",
    "tap" to "👞", "bow" to "🙇", "backflip" to "🤸", "jacks" to "🏃", "salute" to "🎖️", "peekaboo" to "🙈", "yoga" to "🧘",
    "boxing" to "🥊", "kiss" to "😘", "sneeze" to "🤧", "meditate" to "☁️", "moonhop" to "🌙", "teleport" to "💨",
    "blink" to "👀", "giant" to "🦕", "tiny" to "🐜", "zoom" to "⚡", "copies" to "👯", "starfall" to "🌠",
    "fireflies" to "🌟", "clover" to "🍀", "charm" to "😍", "heal" to "💗", "echo" to "📣", "still" to "⏳",
)

/** Little pictures of a floof wearing something, drawn once (in the background) and kept. */
private object TileArt {
    private val cache = object : LinkedHashMap<String, ImageBitmap>(256, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>) = size > 260
    }
    fun get(k: String): ImageBitmap? = synchronized(cache) { cache[k] }
    fun put(k: String, v: ImageBitmap) = synchronized(cache) { cache[k] = v }
}

/** [m] as they look now, with [p] (in colour [way]) tried on: locked pieces too, it's only trying. */
private fun tryOn(m: Member, p: Piece, way: Int) = Closet.put(Engine.dress(m), p.aisle, Choice(p.id, way), trying = true)

/** The Mall tab: side by side on a Mac, the fitting room above one shelf at a time on a phone. */
@Composable
fun MallPage() {
    if (wideMac) WideMall() else PhoneMall()
}

/** The squad trying things on (the first pack's gang before anyone is picked). */
@Composable
private fun mallSquad(): List<Member> {
    val s by Store.settings.collectAsState()
    return remember(s.squad) { s.squad.mapNotNull { it.member }.distinctBy { it.id }.ifEmpty { Packs.all.first().members } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WideMall() {
    val s by Store.settings.collectAsState()
    val squad = remember(s.squad) { s.squad.mapNotNull { it.member }.distinctBy { it.id }.ifEmpty { Packs.all.first().members } }
    var who by remember { mutableStateOf(Closet.EVERYONE) }
    var trying by remember { mutableStateOf<Trying?>(null) }
    var query by remember { mutableStateOf("") }
    val target = squad.firstOrNull { it.id == who }
    // the floof the tiles show: the one picked, or the first of the squad
    val model = target ?: squad.first()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val worn = Closet.worn
    val q = query.trim().lowercase()
    val pieces = Catalog.pieces.filter { (q.isEmpty() || it.name.lowercase().contains(q)) && (target == null || Catalog.fits(it, target.look)) }
    val moves = Catalog.moves.filter { q.isEmpty() || it.name.lowercase().contains(q) }

    Row(Modifier.fillMaxSize().padding(start = 36.dp, end = 28.dp, top = 24.dp, bottom = 20.dp).testTag("mall"), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        FittingRoom(
            squad = squad, who = who, onWho = { who = it }, trying = trying,
            modifier = Modifier.width(372.dp).fillMaxHeight(),
        )
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(hd("The Mall"), style = Type.hero, color = Ink.ink, modifier = Modifier.weight(1f))
                SearchBox(query, { query = it }, Modifier.width(220.dp))
                SpacerW(10.dp)
                // the mall's directory: jump to a wing
                Chip("Clothes", selected = false) { scope.launch { list.animateScrollToItem(0) } }
                SpacerW(8.dp)
                Chip("Moves", selected = false) {
                    scope.launch { list.animateScrollToItem(Aisle.values().count { a -> pieces.any { it.aisle == a } } + 1) }
                }
            }
            SpacerH(14.dp)
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().testTag("mall-aisles"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pieces.isNotEmpty()) item { WingTitle("Clothes", if (target == null) "For everyone, or pick a floof" else "For ${target.name}") }
                for (a in Aisle.values()) {
                    val here = pieces.filter { it.aisle == a }
                    if (here.isEmpty()) continue
                    item(key = "aisle-${a.name}") {
                        Column {
                            ShelfTitle("${AISLE_EMOJI[a]}  ${a.title}")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (p in here) {
                                    val mine = Closet.choiceOf(target?.id ?: Closet.EVERYONE, a)
                                    val on = mine?.id == p.id
                                    val sel = (trying as? Trying.Cloth)?.piece?.id == p.id
                                    val way = (trying as? Trying.Cloth)?.takeIf { it.piece.id == p.id }?.way ?: if (on) mine!!.way else 0
                                    val wearer = if (target != null) target else squad.firstOrNull { Catalog.fits(p, it.look) } ?: model
                                    PieceTile(p, way, wearer, on = on, selected = sel) { w ->
                                        trying = Trying.Cloth(p, w)
                                        macSound("wear", 0.7f)
                                    }
                                }
                            }
                            SpacerH(14.dp)
                        }
                    }
                }
                if (moves.isNotEmpty()) item(key = "moves") { WingTitle("Moves", "Teach them a move and they'll do it now and then") }
                if (pieces.isEmpty() && moves.isEmpty()) item { Text("Nothing called “$query” here yet.", style = Type.body, color = Ink.soft) }
                for (sh in Shelf.values()) {
                    val here = moves.filter { it.shelf == sh }
                    if (here.isEmpty()) continue
                    item(key = "shelf-${sh.name}") {
                        Column {
                            ShelfTitle(sh.title)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                for (m in here) MoveTile(m, learned = m.id in Closet.learned, selected = (trying as? Trying.Move)?.move?.id == m.id) {
                                    trying = Trying.Move(m)
                                }
                            }
                            SpacerH(14.dp)
                        }
                    }
                }
                item { SpacerH(40.dp) }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") worn
}

@Composable
private fun WingTitle(title: String, sub: String) {
    Column(Modifier.padding(top = 4.dp, bottom = 6.dp)) {
        Text(hd(title), style = Type.h1, color = Ink.ink)
        Text(sub, style = Type.body, color = Ink.soft)
    }
}

@Composable
private fun ShelfTitle(t: String) {
    Text(t, style = Type.h3, color = Ink.ink, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
}

@Composable
private fun SearchBox(text: String, onText: (String) -> Unit, modifier: Modifier) {
    Box(
        modifier.height(40.dp).clip(Shapes.pill).background(Ink.card).border(1.5.dp, Ink.line, Shapes.pill).padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (text.isEmpty()) Text("🔍  Search", style = Type.small, color = Ink.soft)
        BasicTextField(
            text, onText, singleLine = true, textStyle = Type.body.copy(color = Ink.ink), cursorBrush = SolidColor(Ink.ink),
            modifier = Modifier.fillMaxWidth().padding(start = if (text.isEmpty()) 0.dp else 0.dp).testTag("mall-search"),
        )
    }
}

// ---------------------------------------------------------------- the fitting room

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FittingRoom(squad: List<Member>, who: String, onWho: (String) -> Unit, trying: Trying?, modifier: Modifier) {
    val target = squad.firstOrNull { it.id == who }
    val onStage = if (target != null) listOf(target) else squad.take(4)
    val shape = Shapes.r(28)
    Column(modifier.clip(shape).background(Ink.card).themedEdge(shape).padding(16.dp)) {
        // who's trying things on
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("Everyone", who == Closet.EVERYONE) { onWho(Closet.EVERYONE) }
            for (m in squad) Chip(m.name, who == m.id) { onWho(m.id) }
        }
        SpacerH(12.dp)
        // the stage takes what's left, up to 300: in a short window it's the stage that gives, never the button
        // (its floofs come down a size to fit, see pinRow)
        Column(Modifier.weight(1f)) {
            MallStage(onStage, trying, Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(min = 120.dp, max = 300.dp), big = 130f)
            SpacerH(12.dp)
            WornChips(who, target)
        }
        SpacerH(12.dp)
        Action(who, target, trying)
    }
}

/**
 * The little stage: the floofs in what they wear now, with whatever is being tried on, doing the move being looked
 * at again and again. [big]: how big one floof alone stands; a few side by side are smaller, so they never bump.
 */
@Composable
private fun MallStage(onStage: List<Member>, trying: Trying?, modifier: Modifier, big: Float) {
    val density = LocalDensity.current.density
    val floofSize = when (onStage.size) { 1 -> big; 2 -> big * 0.74f; 3 -> big * 0.585f; else -> big * 0.477f }
    val engine = rememberPinnedEngine("mall-stage-${onStage.joinToString { it.id }}", onStage, floofSize, dressed = false)
    remember(engine) { engine.choreo = Choreo(engine)::pose; 0 }
    // what they wear on stage: their clothes now, with whatever is being tried on
    LaunchedEffect(engine, trying, Closet.worn, Pass.has) {
        for (p in engine.pets) {
            val m = onStage.firstOrNull { it.id == p.member.id } ?: continue
            val l = when (val t = trying) {
                is Trying.Cloth -> if (Catalog.fits(t.piece, m.look)) tryOn(m, t.piece, t.way) else Engine.dress(m)
                else -> Engine.dress(m)
            }
            p.member = m.copy(look = l); p.look = l
        }
    }
    // a move being looked at: they do it, again and again, until something else is picked
    LaunchedEffect(engine, trying) {
        val mv = (trying as? Trying.Move)?.move ?: return@LaunchedEffect
        delay(150)
        while (true) {
            engine.pets.forEachIndexed { i, p -> if (i == 0 || onStage.size > 1) engine.doMove(p, mv) }
            if (mv.tier != null) macSound("sparkle", 0.6f)
            delay(((Choreo.durationOf(mv) + 1.4f) * 1000).toLong())
        }
    }
    Box(modifier.clip(Shapes.r(22)).background(Ink.paper).testTag("mall-stage")) {
            EngineView(
                engine, Modifier.fillMaxSize(), interactive = true, maxFps = 60,
                onSize = { sz -> engine.pinRow(sz.width, sz.height, density, floofSize, sz.height * 0.86f, spread = 0.9f) },
                background = {
                    // a round rug to stand on, and a soft wall
                    drawRect(Ink.sky.copy(alpha = 0.16f), size = size.copy(height = size.height * 0.8f))
                    drawOval(Ink.berry.copy(alpha = 0.16f), topLeft = androidx.compose.ui.geometry.Offset(size.width * 0.12f, size.height * 0.8f), size = androidx.compose.ui.geometry.Size(size.width * 0.76f, size.height * 0.12f))
                },
            )
    }
}

/** What the picked floof (or everyone) has on from the Mall; × takes it off. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WornChips(who: String, target: Member?) {
    val on = Aisle.values().mapNotNull { a -> Closet.choiceOf(target?.id ?: Closet.EVERYONE, a)?.let { a to it } }
        .filter { it.second.id != Choice.NONE }
    if (on.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((a, ch) in on) {
            val p = Catalog.piece(ch.id) ?: continue
            val way = p.ways.getOrElse(ch.way) { p.ways.first() }
            Row(
                Modifier.clip(Shapes.pill).background(Ink.paper).border(1.dp, Ink.line, Shapes.pill)
                    .squishy { Closet.wear(who, a, if (target != null && Closet.worn[who]?.get(a) == null) Choice(Choice.NONE) else null) }
                    .padding(start = 8.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(way.c1)).border(1.dp, Ink.line, CircleShape))
                SpacerW(6.dp)
                Text(p.name, style = Type.small, color = Ink.ink)
                SpacerW(6.dp)
                Text("×", style = Type.small, color = Ink.soft)
            }
        }
    }
}

/** The one button: it says exactly what it does. */
@Composable
private fun Action(who: String, target: Member?, trying: Trying?) {
    val forWhom = target?.name ?: "everyone"
    when (trying) {
        is Trying.Cloth -> {
            val p = trying.piece
            val open = Closet.open(p)
            val wearing = Closet.choiceOf(target?.id ?: Closet.EVERYONE, p.aisle)?.let { it.id == p.id && it.way == trying.way } == true
            when {
                !open -> ToyButton("Get everything · \$4.99", Modifier.fillMaxWidth().testTag("mall-pass"), leading = "🔓") { Unlock.show() }
                wearing -> ToyButton("Take off the ${p.name.lowercase()}", Modifier.fillMaxWidth().testTag("mall-off"), color = Ink.paper, textColor = Ink.ink) {
                    Closet.wear(who, p.aisle, if (target != null) Choice(Choice.NONE) else null)
                }
                else -> ToyButton("Put it on $forWhom", Modifier.fillMaxWidth().testTag("mall-wear")) {
                    Closet.wear(who, p.aisle, Choice(p.id, trying.way))
                    macSound("wear", 1f)
                }
            }
        }
        is Trying.Move -> {
            val m = trying.move
            val known = m.id in Closet.learned
            when {
                !Closet.open(m) -> ToyButton("Get everything · \$4.99", Modifier.fillMaxWidth().testTag("mall-pass"), leading = "🔓") { Unlock.show() }
                known -> ToyButton("They know it · forget", Modifier.fillMaxWidth().testTag("mall-forget"), color = Ink.paper, textColor = Ink.ink) { Closet.teach(m.id, false) }
                else -> ToyButton("Teach them ${m.name}", Modifier.fillMaxWidth().testTag("mall-teach")) {
                    Closet.teach(m.id, true)
                    macSound("sparkle", 0.8f)
                }
            }
        }
        null -> Text(onMac("Tap anything to try it on.", "Click anything to try it on."), style = Type.body, color = Ink.soft, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp))
    }
}

// ---------------------------------------------------------------- tiles

@Composable
private fun PieceTile(p: Piece, way: Int, wearer: Member, on: Boolean, selected: Boolean, compact: Boolean = false, onTry: (Int) -> Unit) {
    val shape = Shapes.r(20)
    val w = p.ways.getOrElse(way) { p.ways.first() }
    val key = "${wearer.id}|${p.id}|$way|${Closet.worn.hashCode()}"
    var img by remember(key) { mutableStateOf(TileArt.get(key)) }
    LaunchedEffect(key) {
        if (img != null) return@LaunchedEffect
        img = withContext(Dispatchers.Default) {
            runCatching {
                Portrait.snap(wearer.copy(look = tryOn(wearer, p, way)), 300, 300, fill = 0.7f, at = 0.4f, dressed = false).asImageBitmap()
            }.getOrNull()?.also { TileArt.put(key, it) }
        }
    }
    Column(
        (if (compact) Modifier.fillMaxWidth() else Modifier.width(150.dp)).clip(shape).background(Ink.card)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Ink.berry else Ink.line, shape)
            .squishy { onTry(way) }.padding(if (compact) 7.dp else 10.dp).testTag("piece-${p.id}"),
    ) {
        Box(Modifier.fillMaxWidth().height(if (compact) 84.dp else 112.dp).clip(Shapes.r(14)).background(Color(w.c1).copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            img?.let { Image(it, null, Modifier.size(if (compact) 82.dp else 108.dp)) }
            Row(Modifier.align(Alignment.TopStart).padding(6.dp)) {
                when {
                    on -> Tag("✓", Ink.mint)
                    p.free -> Tag("Free", Ink.sun)
                    !Pass.has -> Tag("🔒", Ink.paper, Ink.ink)
                }
            }
        }
        SpacerH(8.dp)
        Text(p.name, style = Type.small, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // on a phone the colours sit under the stage, for the piece being tried
        if (p.ways.size > 1 && !compact) {
            SpacerH(6.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                p.ways.take(8).forEachIndexed { i, wy ->
                    Box(
                        Modifier.size(12.dp).clip(CircleShape).background(Color(wy.c1))
                            .border(if (i == way) 2.dp else 1.dp, if (i == way) Ink.ink else Ink.line, CircleShape)
                            .squishy { onTry(i) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MoveTile(m: MoveDef, learned: Boolean, selected: Boolean, compact: Boolean = false, onTry: () -> Unit) {
    val shape = Shapes.r(20)
    val tint = m.tier?.let { Color(it.color) } ?: when (m.shelf) {
        Shelf.EVERYDAY -> Ink.sky; Shelf.DANCE -> Ink.lilac; Shelf.TRICKS -> Ink.peach; Shelf.RARE -> Ink.sun
    }
    Column(
        (if (compact) Modifier.fillMaxWidth() else Modifier.width(150.dp)).clip(shape).background(Ink.card)
            .border(if (selected) 2.5.dp else 1.dp, if (selected) Ink.berry else Ink.line, shape)
            .squishy(onClick = onTry).padding(if (compact) 7.dp else 10.dp).testTag("move-${m.id}"),
    ) {
        Box(Modifier.fillMaxWidth().height(if (compact) 76.dp else 80.dp).clip(Shapes.r(14)).background(tint.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Text(MOVE_EMOJI[m.id] ?: "✨", fontSize = if (compact) 26.sp else 34.sp, modifier = Modifier.padding(top = if (compact) 14.dp else 0.dp))
            Row(Modifier.align(Alignment.TopStart).padding(6.dp)) {
                when {
                    learned -> Tag("✓", Ink.mint)
                    m.free -> Tag("Free", Ink.sun)
                    !Pass.has -> Tag("🔒", Ink.paper, Ink.ink)
                }
            }
        }
        SpacerH(8.dp)
        Text(m.name, style = Type.small, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
        m.tier?.let { t -> SpacerH(4.dp); Text(t.label, style = Type.tiny, color = Color(t.color)) }
    }
}

// ---------------------------------------------------------------- on a phone

/** One shelf of the Mall on a phone: a clothes aisle, or the moves. */
private sealed class PhoneShelf {
    data class Clothes(val aisle: Aisle) : PhoneShelf()
    object Moves : PhoneShelf()
}

private val AISLE_SHORT = mapOf(
    Aisle.HATS to "Hats", Aisle.EYES to "Glasses", Aisle.NECK to "Neck", Aisle.TOPS to "Tops", Aisle.FEET to "Shoes", Aisle.BACK to "Capes",
)

/** The Mall on a phone (docs/mac/brief-v5.md, "on the phone"): the stage stays at the top, one shelf at a time below. */
@Composable
private fun PhoneMall() {
    val squad = mallSquad()
    var who by remember { mutableStateOf(Closet.EVERYONE) }
    var trying by remember { mutableStateOf<Trying?>(null) }
    var shelf by remember { mutableStateOf<PhoneShelf>(PhoneShelf.Clothes(Aisle.HATS)) }
    val target = squad.firstOrNull { it.id == who }
    val model = target ?: squad.first()
    val onStage = if (target != null) listOf(target) else squad.take(4)
    val worn = Closet.worn
    val aisles = Aisle.values().filter { a -> Catalog.pieces.any { it.aisle == a && (target == null || Catalog.fits(it, target.look)) } }
    // a floof that can't wear this aisle (a car and a scarf): back to the first one it can
    LaunchedEffect(aisles) { (shelf as? PhoneShelf.Clothes)?.let { if (it.aisle !in aisles) shelf = PhoneShelf.Clothes(aisles.firstOrNull() ?: Aisle.HATS) } }

    Column(Modifier.fillMaxSize().testTag("mall")) {
        Column(Modifier.statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 18.dp)) {
            Text(hd("The Mall"), style = Type.hero, color = Ink.ink)
            SpacerH(10.dp)
            // who's trying things on
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { Chip("Everyone", who == Closet.EVERYONE) { who = Closet.EVERYONE } }
                items(squad, key = { it.id }) { m -> Chip(m.name, who == m.id) { who = m.id } }
            }
            SpacerH(10.dp)
            MallStage(onStage, trying, Modifier.fillMaxWidth().height(168.dp), big = 88f)
            (trying as? Trying.Cloth)?.let { t ->
                if (t.piece.ways.size > 1) { SpacerH(10.dp); WaysRow(t.piece, t.way) { w -> trying = Trying.Cloth(t.piece, w) } }
            }
            SpacerH(10.dp)
            WornRow(who, target)
            Action(who, target, trying)
            SpacerH(12.dp)
        }
        // the shelves
        LazyRow(Modifier.testTag("mall-shelves"), contentPadding = PaddingValues(horizontal = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(aisles, key = { it.name }) { a ->
                Chip("${AISLE_EMOJI[a]} ${AISLE_SHORT[a]}", shelf == PhoneShelf.Clothes(a), modifier = Modifier.testTag("shelf-${a.name.lowercase()}")) { shelf = PhoneShelf.Clothes(a) }
            }
            item { Chip("💃 Moves", shelf == PhoneShelf.Moves, modifier = Modifier.testTag("shelf-moves")) { shelf = PhoneShelf.Moves } }
        }
        SpacerH(10.dp)
        LazyVerticalGrid(
            GridCells.Fixed(3), Modifier.fillMaxSize().testTag("mall-aisles"),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (val sh = shelf) {
                is PhoneShelf.Clothes -> {
                    val here = Catalog.pieces.filter { it.aisle == sh.aisle && (target == null || Catalog.fits(it, target.look)) }
                    items(here, key = { it.id }) { p ->
                        val mine = Closet.choiceOf(target?.id ?: Closet.EVERYONE, p.aisle)
                        val on = mine?.id == p.id
                        val t = trying as? Trying.Cloth
                        val way = t?.takeIf { it.piece.id == p.id }?.way ?: if (on) mine!!.way else 0
                        val wearer = target ?: squad.firstOrNull { Catalog.fits(p, it.look) } ?: model
                        PieceTile(p, way, wearer, on = on, selected = t?.piece?.id == p.id, compact = true) { w -> trying = Trying.Cloth(p, w) }
                    }
                }
                PhoneShelf.Moves -> for (s in Shelf.values()) {
                    val here = Catalog.moves.filter { it.shelf == s }
                    if (here.isEmpty()) continue
                    item(key = "title-${s.name}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(s.title, style = Type.h3, color = Ink.ink, modifier = Modifier.padding(top = 6.dp))
                    }
                    items(here, key = { it.id }) { m ->
                        MoveTile(m, learned = m.id in Closet.learned, selected = (trying as? Trying.Move)?.move?.id == m.id, compact = true) { trying = Trying.Move(m) }
                    }
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") worn
}

/** The colours of the piece being tried on, under the stage. */
@Composable
private fun WaysRow(p: Piece, way: Int, onWay: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("mall-ways")) {
        items(p.ways.size) { i ->
            val wy = p.ways[i]
            Box(
                Modifier.size(28.dp).clip(CircleShape).background(Color(wy.c1))
                    .border(if (i == way) 3.dp else 1.dp, if (i == way) Ink.ink else Ink.line, CircleShape)
                    .squishy { onWay(i) },
            )
        }
    }
}

/** What's on from the Mall, in one line that scrolls sideways; × takes it off. */
@Composable
private fun WornRow(who: String, target: Member?) {
    val on = Aisle.values().mapNotNull { a -> Closet.choiceOf(target?.id ?: Closet.EVERYONE, a)?.let { a to it } }
        .filter { it.second.id != Choice.NONE }
    if (on.isEmpty()) return
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 10.dp)) {
        items(on, key = { it.first.name }) { (a, ch) ->
            val p = Catalog.piece(ch.id) ?: return@items
            val way = p.ways.getOrElse(ch.way) { p.ways.first() }
            Row(
                Modifier.clip(Shapes.pill).background(Ink.paper).border(1.dp, Ink.line, Shapes.pill)
                    .squishy { Closet.wear(who, a, if (target != null && Closet.worn[who]?.get(a) == null) Choice(Choice.NONE) else null) }
                    .padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(way.c1)).border(1.dp, Ink.line, CircleShape))
                SpacerW(6.dp)
                Text(p.name, style = Type.small, color = Ink.ink)
                SpacerW(6.dp)
                Text("×", style = Type.small, color = Ink.soft)
            }
        }
    }
}
