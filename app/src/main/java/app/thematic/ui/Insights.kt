package app.thematic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Packs
import app.thematic.character.Tier
import app.thematic.character.Wilds
import app.thematic.net.Insights
import app.thematic.net.Notes
import app.thematic.net.Pass
import app.thematic.net.Supa
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────────────────────
// Chart colours: one hue per look, checked for colour blindness and contrast on that look's cards.
// ─────────────────────────────────────────────────────────────────────────────────────────────

internal object Viz {
    private val id get() = Themes.current.id
    /** The one data colour. */
    val series: Color get() = when (id) {
        "arcade" -> Color(0xFF0FA9C7); "street" -> Color(0xFF7AA800); "paper" -> Color(0xFFFF4F1F); else -> Color(0xFFF2467D)
    }
    /** Little to a lot, for the activity grid. */
    val ramp: List<Color> get() = when (id) {
        "arcade" -> listOf(0xFF136C80, 0xFF0FA9C7, 0xFF4FD3EA, 0xFFA6EEFA)
        "street" -> listOf(0xFF4F6E00, 0xFF7AA800, 0xFFA8DC1E, 0xFFD6FF70)
        "paper" -> listOf(0xFFFF9673, 0xFFFF4F1F, 0xFFC2360F, 0xFF7F2208)
        else -> listOf(0xFFF48BAE, 0xFFF2467D, 0xFFC42A5E, 0xFF86163D)
    }.map { Color(it) }
    val grid get() = lerp(Ink.card, Ink.ink, 0.10f)
    val axis get() = lerp(Ink.card, Ink.ink, 0.25f)
    val track get() = lerp(Ink.card, Ink.ink, 0.07f)
    fun up(bg: Color = Ink.card) = Ink.readable(if (bg.isDark()) Color(0xFF53C556) else Color(0xFF006C10), bg)
    fun down(bg: Color = Ink.card) = Ink.readable(Color(0xFFDC3C3D), bg)
    private fun Color.isDark() = Ink.contrast(this, Color.White) > Ink.contrast(this, Color.Black)
}

private val Numbers = TextStyle(fontFeatureSettings = "tnum")
/** Big numbers: the same family as the words around them, never the display face. */
private fun figure(size: Int) = TextStyle(fontFamily = Themes.current.text, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.12f).sp)

internal fun num(n: Int): String = when {
    abs(n) >= 1_000_000 -> String.format(Locale.US, "%.1fM", n / 1_000_000f).replace(".0M", "M")
    abs(n) >= 10_000 -> String.format(Locale.US, "%.1fK", n / 1000f).replace(".0K", "K")
    else -> String.format(Locale.US, "%,d", n)
}

private val dayFmt = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val longDayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val dateFmt = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private fun day(s: String, f: DateTimeFormatter = dayFmt) = runCatching { LocalDate.parse(s.take(10)).format(f) }.getOrDefault(s)
private fun date(ms: Long?) = ms?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().format(dateFmt) } ?: "—"
private fun seen(ms: Long?) = ms?.let { ago((System.currentTimeMillis() - it).coerceAtLeast(0)) } ?: "never"

private fun androidName(sdk: String) = when (sdk.toIntOrNull()) {
    26 -> "Android 8"; 27 -> "Android 8.1"; 28 -> "Android 9"; 29 -> "Android 10"; 30 -> "Android 11"; 31 -> "Android 12"
    32 -> "Android 12L"; 33 -> "Android 13"; 34 -> "Android 14"; 35 -> "Android 15"; 36 -> "Android 16"; 37 -> "Android 17"
    null -> "Unknown"; else -> "API $sdk"
}
private fun packName(id: String) = when {
    id == "wild" || id.startsWith("tier.") -> "Collected"; id.isEmpty() -> "Other"; else -> Packs.byId(id)?.name ?: id
}
private fun memberName(id: String) = Packs.member(id)?.name ?: Wilds.wild(id)?.name ?: id.substringAfterLast('.')
private fun pageName(id: String) = when (id) {
    "index" -> "Home"; "u" -> "Profiles"; "download" -> "Download"; "pricing" -> "Pricing"; "pay" -> "Pay"; "thanks" -> "Thanks"
    else -> id.replaceFirstChar { it.uppercase() }
}
private fun tierOf(t: String) = Tier.entries.getOrNull(t.toIntOrNull() ?: -1)

// ─────────────────────────────────────────────────────────────────────────────────────────────
// The way in, from Settings
// ─────────────────────────────────────────────────────────────────────────────────────────────

@Composable
internal fun InsightsRow() {
    if (!Pass.admin) return
    val nav = LocalNav.current
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(24)).clip(Shapes.r(24)).background(Ink.strong)
            .squishy { nav.navigate("insights") }.padding(horizontal = 18.dp, vertical = 16.dp).testTag("insights-row"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Insights", style = Type.h3, color = Ink.onStrong, modifier = Modifier.weight(1f))
        Text("→", style = Type.h3, color = Ink.onStrongAccent)
    }
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// Overview + people
// ─────────────────────────────────────────────────────────────────────────────────────────────

private class Metric(val key: String, val label: String, val of: (Insights.Day) -> Int)

private val metrics = listOf(
    Metric("active", "Active phones") { it.active },
    Metric("visitors", "New visitors") { it.visitors },
    Metric("downloads", "Downloads") { it.downloads },
    Metric("phones", "New phones") { it.phones },
    Metric("signups", "Sign-ups") { it.signups },
    Metric("passes", "Passes") { it.passes },
    Metric("opens", "App opens") { it.opens },
    Metric("visits", "Page views") { it.visits },
    Metric("found", "Creatures found") { it.found },
    Metric("battles", "Battles") { it.battles },
)

@Composable
fun InsightsScreen() {
    val nav = LocalNav.current
    var people by rememberSaveable { mutableStateOf(false) }
    var span by rememberSaveable { mutableIntStateOf(30) }
    var pick by rememberSaveable { mutableStateOf("active") }
    var data by remember { mutableStateOf<Insights.Overview?>(null) }
    var state by remember { mutableStateOf("loading") }

    LaunchedEffect(span) {
        state = "loading"
        runCatching { Insights.overview(span) }
            .onSuccess { data = it; state = "ok" }
            .onFailure { state = (it as? Supa.Fail)?.key ?: "server" }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().testTag("insights-list"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("←", style = Type.h2, color = Ink.ink, modifier = Modifier.clip(Shapes.pill).squishy { nav.popBackStack() }.padding(10.dp).testTag("insights-back"))
                SpacerW(6.dp)
                Text(hd("Insights"), style = Type.h1, color = Ink.ink)
            }
            SpacerH(10.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("Overview", !people, color = Ink.strong, modifier = Modifier.testTag("insights-overview")) { people = false }
                Chip("People", people, color = Ink.strong, modifier = Modifier.testTag("insights-people")) { people = true }
            }
        }
        if (people) peopleList(this) else overview(this, data, state, span, { span = it }, pick, { pick = it })
    }
}

// LazyListScope can't hold remembered state itself, so the people list keeps its own in one item
private fun peopleList(scope: LazyListScope) = scope.item { PeopleList() }

private fun overview(
    scope: LazyListScope, d: Insights.Overview?, state: String, span: Int, setSpan: (Int) -> Unit, pick: String, setPick: (String) -> Unit,
) = with(scope) {
    item {
        // one row of ranges, above everything it changes
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((n, label) in listOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 365 to "Year")) {
                Chip(label, span == n, color = Ink.accent, modifier = Modifier.testTag("span-$n")) { setSpan(n) }
            }
        }
    }
    if (d == null) {
        item {
            Text(
                when (state) { "loading" -> "…"; "not_allowed" -> "This is only for the people who run Floofs."; else -> wishSorry(state) },
                style = Type.body, color = Ink.soft,
            )
        }
        return@with
    }
    // a new range keeps the old picture, faded, until the new one arrives
    val fade = Modifier.alpha(if (state == "loading") 0.45f else 1f)
    val m = metrics.firstOrNull { it.key == pick } ?: metrics[0]
    item { Box(fade) { HeroCard(d, m) } }
    item { Box(fade) { MetricGrid(d, pick, setPick) } }
    item { Box(fade) { TotalsCard(d.totals) } }
    item { Box(fade) { FunnelCard(d) } }
    item { Box(fade) { RetentionCard(d.retention) } }
    item {
        Box(fade) {
            BarsCard("Squads on phones", d.packs.map { Bar(packName(it.id), it.n) }, "packs")
        }
    }
    item { Box(fade) { CharactersCard("Characters on phones", d.members) } }
    item { Box(fade) { BarsCard("Looks", d.looks.map { Bar(Themes.of(it.id).name, it.n) }, "looks") } }
    item { Box(fade) { SpeciesCard(d.species) } }
    item { Box(fade) { BarsCard("Phones", d.makers.map { Bar(it.id, it.n) }, "makers") } }
    item { Box(fade) { BarsCard("Android", d.androids.map { Bar(androidName(it.id), it.n) }, "androids") } }
    item { Box(fade) { BarsCard("App versions", d.versions.map { Bar(it.id, it.n) }, "versions") } }
    item {
        Box(fade) {
            BarsCard("Website pages", d.pages.filter { it.id != "get" && it.id != "checkout" }.map { Bar(pageName(it.id), it.n) }, "pages")
        }
    }
    item { Box(fade) { BarsCard("Came from", d.sources.map { Bar(it.id.ifEmpty { "Direct" }, it.n) }, "sources") } }
}

@Composable
private fun HeroCard(d: Insights.Overview, m: Metric) {
    val now = d.now[m.key] ?: 0
    val before = d.before[m.key] ?: 0
    var table by rememberSaveable { mutableStateOf(false) }
    Card {
        Text(m.label, style = Type.small, color = Ink.soft)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(num(now), style = figure(48), color = Ink.ink, modifier = Modifier.testTag("hero-value"))
            SpacerW(10.dp)
            Column(Modifier.padding(bottom = 8.dp)) {
                Delta(now, before)
                Text("vs the ${spanWords(d.span)} before", style = Type.tiny, color = Ink.soft)
            }
        }
        SpacerH(12.dp)
        val values = d.days.map(m.of)
        LineChart(values, d.days.map { it.d }, m.label, Modifier.fillMaxWidth())
        SpacerH(6.dp)
        Text(
            if (table) "Hide days" else "Every day",
            style = Type.small, color = Ink.soft,
            modifier = Modifier.clip(Shapes.pill).squishy { table = !table }.padding(vertical = 6.dp).testTag("hero-table"),
        )
        if (table) {
            for (i in d.days.indices.reversed()) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Text(day(d.days[i].d, longDayFmt), style = Type.small, color = Ink.soft, modifier = Modifier.weight(1f))
                    Text(num(values[i]), style = Type.small.merge(Numbers), color = Ink.ink)
                }
            }
        }
    }
}

private fun spanWords(n: Int) = when (n) { 7 -> "week"; 365 -> "year"; else -> "$n days" }

@Composable
private fun Delta(now: Int, before: Int, bg: Color = Ink.card, upIsGood: Boolean = true) {
    if (now == before) { Text("same", style = Type.small, color = if (bg == Ink.card) Ink.soft else Ink.onStrong.copy(alpha = 0.7f)); return }
    val up = now > before
    val text = if (before == 0) "+${num(now)}" else "${abs(((now - before) * 100f / before).roundToInt())}%"
    Text(
        "${if (up) "▲" else "▼"} $text",
        style = Type.small,
        color = if (up == upIsGood) Viz.up(bg) else Viz.down(bg),
        modifier = Modifier.semantics { contentDescription = "${if (up) "up" else "down"} $text" },
    )
}

/** Tap a figure and the chart above shows it. */
@Composable
private fun MetricGrid(d: Insights.Overview, pick: String, setPick: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in metrics.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (m in row) {
                    val on = m.key == pick
                    val bg = if (on) Ink.strong else Ink.card
                    Column(
                        Modifier.weight(1f).themedEdge(Shapes.r(20)).clip(Shapes.r(20)).background(bg)
                            .squishy { setPick(m.key) }.padding(horizontal = 14.dp, vertical = 12.dp).testTag("metric-${m.key}"),
                    ) {
                        Text(m.label, style = Type.tiny, color = if (on) Ink.onStrong.copy(alpha = 0.75f) else Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        SpacerH(2.dp)
                        Text(num(d.now[m.key] ?: 0), style = figure(24), color = if (on) Ink.onStrong else Ink.ink)
                        Delta(d.now[m.key] ?: 0, d.before[m.key] ?: 0, bg)
                    }
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Figures(items: List<Pair<String, String>>, tag: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (row in items.chunked(3)) {
            // one size for the whole row, set by its longest value
            val size = if (row.any { it.second.length > 7 }) 16 else 22
            Row {
                for ((label, value) in row) {
                    Column(Modifier.weight(1f).then(if (tag != null) Modifier.testTag("$tag-$label") else Modifier)) {
                        Text(value, style = figure(size), color = Ink.ink, maxLines = 1)
                        Text(label, style = Type.tiny, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                repeat(3 - row.size) { Box(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun CardTitle(text: String) { Text(text, style = Type.h3, color = Ink.ink); SpacerH(12.dp) }

@Composable
private fun TotalsCard(t: Insights.Totals) {
    Card {
        CardTitle("Phones in use")
        Figures(listOf("Today" to num(t.today), "This week" to num(t.week), "This month" to num(t.month)))
        SpacerH(18.dp)
        CardTitle("All time")
        Figures(
            listOf(
                "Accounts" to num(t.accounts), "Phones" to num(t.phones), "No account" to num(t.phonesAlone),
                "Passes" to num(t.passes), "Paid" to num(t.paid), "Creatures" to num(t.creatures),
                "Friendships" to num(t.friendships), "Floofs names" to num(t.collectors), "Unread notes" to num(t.wishesOpen),
            ) + if (t.waiting > 0) listOf("Paid, waiting" to num(t.waiting)) else emptyList(),
            tag = "total",
        )
    }
}

/** From a first visit to a pass, for the range. Steps keep their order; each says how many of the last step made it. */
@Composable
private fun FunnelCard(d: Insights.Overview) {
    val steps = listOf(
        "New visitors" to "visitors", "Downloads" to "downloads", "New phones" to "phones",
        "Sign-ups" to "signups", "Checkouts" to "checkouts", "Passes" to "passes",
    ).map { (label, k) -> label to (d.now[k] ?: 0) }
    val max = steps.maxOf { it.second }.coerceAtLeast(1)
    Card {
        CardTitle("Visit to pass")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            steps.forEachIndexed { i, (label, n) ->
                val prev = steps.getOrNull(i - 1)?.second
                val share = if (prev != null && prev > 0) " · ${(n * 100f / prev).roundToInt()}%" else ""
                BarRow(label + share, n, max, Modifier.testTag("funnel-$i"))
            }
        }
    }
}

@Composable
private fun RetentionCard(r: Insights.Retention) {
    Card {
        CardTitle("Came back")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for ((label, pct, of) in listOf(Triple("Next day", r.d1, r.d1Of), Triple("A week later", r.d7, r.d7Of), Triple("A month later", r.d30, r.d30Of))) {
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Row {
                        Text(label, style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f))
                        Text(if (of > 0) "of ${num(of)}" else "", style = Type.tiny, color = Ink.soft)
                    }
                    SpacerH(4.dp)
                    Meter(pct, pct?.let { "$it%" } ?: "—")
                }
            }
        }
    }
}

/** A share of a whole: a light track of the series colour, filled to [pct]. */
@Composable
private fun Meter(pct: Int?, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Viz.series.copy(alpha = 0.16f))) {
            if (pct != null && pct > 0) Box(Modifier.fillMaxWidth(pct.coerceIn(0, 100) / 100f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(Viz.series))
        }
        SpacerW(10.dp)
        Text(label, style = Type.small.merge(Numbers), color = Ink.ink, modifier = Modifier.width(44.dp))
    }
}

internal data class Bar(val label: String, val n: Int)

/** Ranked bars from one baseline, one colour, the number at each bar's end. Six, then the rest on a tap. */
@Composable
private fun BarsCard(title: String, bars: List<Bar>, tag: String) {
    if (bars.isEmpty()) return
    var all by rememberSaveable(tag) { mutableStateOf(false) }
    val max = bars.maxOf { it.n }.coerceAtLeast(1)
    Card {
        CardTitle(title)
        Column(Modifier.testTag("bars-$tag"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (b in if (all) bars else bars.take(6)) BarRow(b.label, b.n, max)
        }
        if (bars.size > 6) {
            Text(
                if (all) "Fewer" else "All ${bars.size}", style = Type.small, color = Ink.soft,
                modifier = Modifier.padding(top = 6.dp).clip(Shapes.pill).squishy { all = !all }.padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun BarRow(label: String, n: Int, max: Int, modifier: Modifier = Modifier, lead: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
        if (lead != null) { lead(); SpacerW(10.dp) }
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.small, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            SpacerH(4.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val f = n.toFloat() / max
                // square where it starts, rounded where the value ends
                if (n > 0) Box(
                    Modifier.fillMaxWidth(0.84f * f.coerceAtLeast(0.015f)).height(10.dp)
                        .clip(RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)).background(Viz.series),
                )
                SpacerW(8.dp)
                Text(num(n), style = Type.tiny.merge(Numbers), color = Ink.ink)
            }
        }
    }
}

@Composable
private fun CharactersCard(title: String, members: List<Insights.Count>, unit: String? = null) {
    if (members.isEmpty()) return
    var all by rememberSaveable(title) { mutableStateOf(false) }
    val max = members.maxOf { it.n }.coerceAtLeast(1)
    Card {
        CardTitle(title)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (c in if (all) members else members.take(6)) {
                BarRow(memberName(c.id) + (unit?.let { " · ${packName(c.extra)}" } ?: ""), c.n, max, lead = { Face(c.id) })
            }
        }
        if (members.size > 6) {
            Text(
                if (all) "Fewer" else "All ${members.size}", style = Type.small, color = Ink.soft,
                modifier = Modifier.padding(top = 6.dp).clip(Shapes.pill).squishy { all = !all }.padding(vertical = 6.dp),
            )
        }
    }
}

@Composable
private fun Face(memberId: String, size: Int = 36) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Viz.track), contentAlignment = Alignment.Center) {
        val w = Wilds.wild(memberId)
        if (w != null) WildFace(memberId, 0, false, size)
        else Packs.member(memberId)?.let { m -> rememberFace(m, size)?.let { Image(it, null, Modifier.fillMaxSize()) } }
    }
}

@Composable
private fun SpeciesCard(species: List<Insights.Count>) {
    if (species.isEmpty()) return
    val max = species.maxOf { it.n }.coerceAtLeast(1)
    Card {
        CardTitle("Creatures people own")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (s in species.take(8)) {
                val tier = tierOf(s.extra)
                val name = (Wilds.wild(s.id)?.name ?: s.id) + (tier?.let { " · ${it.label}" } ?: "") + if (s.gold > 0) " · ${s.gold} gold" else ""
                BarRow(name, s.n, max, lead = { Face(s.id) })
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// The line chart: one series, a crosshair under the finger
// ─────────────────────────────────────────────────────────────────────────────────────────────

private fun niceCeil(v: Int): Int {
    if (v <= 4) return 4
    val p = 10.0.pow(kotlin.math.floor(log10(v.toDouble()))).toInt().coerceAtLeast(1)
    for (k in listOf(1, 2, 4, 5, 10)) if (k * p >= v) return k * p
    return 10 * p
}

@Composable
internal fun LineChart(values: List<Int>, dates: List<String>, name: String, modifier: Modifier = Modifier) {
    if (values.isEmpty()) return
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    var sel by remember(values) { mutableStateOf<Int?>(null) }
    val top = niceCeil(values.max())
    val tickStyle = Type.tiny.merge(Numbers).copy(color = Ink.soft, fontWeight = FontWeight.Bold, letterSpacing = 0.sp)
    val series = Viz.series; val grid = Viz.grid; val axis = Viz.axis; val surface = Ink.card; val cross = Ink.soft
    val peak = values.indices.maxBy { values[it] }
    val summary = "$name: peak ${num(values[peak])} on ${day(dates.getOrElse(peak) { "" })}, latest ${num(values.last())}"
    BoxWithConstraints(modifier.semantics { contentDescription = summary }.testTag("line-chart")) {
        val widthPx = with(density) { maxWidth.toPx() }
        val left = tm.measure(num(top), tickStyle).size.width + with(density) { 8.dp.toPx() }
        val right = with(density) { 8.dp.toPx() }
        fun xOf(i: Int) = if (values.size == 1) (left + widthPx - right) / 2f else left + (widthPx - left - right) * i / (values.size - 1)
        fun idxAt(x: Float) = if (values.size == 1) 0 else (((x - left) / (widthPx - left - right)) * (values.size - 1)).roundToInt().coerceIn(0, values.size - 1)
        Column {
            Canvas(
                Modifier.fillMaxWidth().height(150.dp)
                    // a finger on the chart reads the day under it, until it lifts or the page scrolls instead
                    .pointerInput(values) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            sel = idxAt(down.position.x)
                            while (true) {
                                val ch = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id } ?: break
                                if (!ch.pressed || ch.isConsumed) break
                                sel = idxAt(ch.position.x)
                            }
                            sel = null
                        }
                    },
            ) {
                val h = size.height
                val pad = 6.dp.toPx()
                fun yOf(v: Int) = pad + (h - 2 * pad) * (1f - v.toFloat() / top)
                // three quiet lines, the bottom one a touch firmer
                for ((k, t) in listOf(0, top / 2, top).withIndex()) {
                    val y = yOf(t)
                    drawLine(if (k == 0) axis else grid, Offset(left, y), Offset(size.width, y), strokeWidth = 1f)
                    val lab = tm.measure(num(t), tickStyle)
                    drawText(lab, topLeft = Offset(0f, (y - lab.size.height / 2f).coerceIn(0f, h - lab.size.height)))
                }
                val line = Path(); val area = Path()
                values.forEachIndexed { i, v ->
                    val p = Offset(xOf(i), yOf(v))
                    if (i == 0) { line.moveTo(p.x, p.y); area.moveTo(p.x, yOf(0)); area.lineTo(p.x, p.y) } else { line.lineTo(p.x, p.y); area.lineTo(p.x, p.y) }
                }
                area.lineTo(xOf(values.size - 1), yOf(0)); area.close()
                drawPath(area, series.copy(alpha = 0.10f))
                drawPath(line, series, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                // the latest day, ringed in the card colour
                val end = Offset(xOf(values.size - 1), yOf(values.last()))
                drawCircle(surface, 6.dp.toPx(), end); drawCircle(series, 4.dp.toPx(), end)
                sel?.let { i ->
                    val x = xOf(i)
                    drawLine(cross.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
                    val p = Offset(x, yOf(values[i]))
                    drawCircle(surface, 6.dp.toPx(), p); drawCircle(series, 4.dp.toPx(), p)
                }
            }
            SpacerH(4.dp)
            Row(Modifier.fillMaxWidth().padding(start = with(density) { left.toDp() })) {
                Text(day(dates.firstOrNull() ?: ""), style = tickStyle, modifier = Modifier.weight(1f))
                Text(day(dates.lastOrNull() ?: ""), style = tickStyle)
            }
        }
        // the reading under the finger: the number first, then the day
        sel?.let { i ->
            val boxW = 110.dp
            val x = with(density) { (xOf(i) - (boxW.toPx() / 2f)).coerceIn(0f, widthPx - boxW.toPx()).roundToInt() }
            Column(
                Modifier.offset { IntOffset(x, 0) }.width(boxW).clip(Shapes.r(12)).background(Ink.strong)
                    .padding(horizontal = 10.dp, vertical = 6.dp).testTag("chart-tip"),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp, 2.dp).background(series))
                    SpacerW(6.dp)
                    Text(num(values[i]), style = Type.h3, color = Ink.onStrong)
                }
                Text(day(dates.getOrElse(i) { "" }, longDayFmt), style = Type.tiny, color = Ink.onStrong.copy(alpha = 0.75f))
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// People
// ─────────────────────────────────────────────────────────────────────────────────────────────

@Composable
private fun PeopleList() {
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var q by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf("seen") }
    var list by remember { mutableStateOf<List<Insights.Person>>(emptyList()) }
    var more by remember { mutableStateOf(false) }
    var state by remember { mutableStateOf("loading") }

    LaunchedEffect(q, sort) {
        if (q.isNotEmpty()) delay(350)
        state = "loading"
        runCatching { Insights.people(q.trim(), sort) }
            .onSuccess { list = it; more = it.size >= 50; state = "ok" }
            .onFailure { state = (it as? Supa.Fail)?.key ?: "server" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(Shapes.pill).background(Ink.card).border(1.5.dp, Ink.line, Shapes.pill).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (q.isEmpty()) Text("Name, @name or email", style = Type.body, color = Ink.faint)
                BasicTextField(
                    q, { v -> q = v.take(60) }, Modifier.fillMaxWidth().testTag("people-search"),
                    textStyle = Type.body.copy(color = Ink.ink), singleLine = true, cursorBrush = SolidColor(Ink.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, imeAction = ImeAction.Search),
                )
            }
            if (q.isNotEmpty()) Text("×", style = Type.h3, color = Ink.soft, modifier = Modifier.clip(CircleShape).squishy { q = "" }.padding(horizontal = 6.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((k, label) in listOf("seen" to "Recent", "new" to "Newest", "active" to "Most active", "collection" to "Collection", "pass" to "Pass")) {
                Chip(label, sort == k, color = Ink.accent, modifier = Modifier.testTag("sort-$k")) { sort = k }
            }
        }
        when {
            state == "not_allowed" -> Text("This is only for the people who run Floofs.", style = Type.body, color = Ink.soft)
            state != "ok" && state != "loading" && list.isEmpty() -> Text(wishSorry(state), style = Type.body, color = Ink.soft)
            state == "loading" && list.isEmpty() -> Text("…", style = Type.body, color = Ink.soft)
            list.isEmpty() -> Text("Nobody yet.", style = Type.body, color = Ink.soft)
        }
        Column(Modifier.alpha(if (state == "loading") 0.45f else 1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (p in list) PersonRow(p) { nav.navigate("person/${p.id}") }
        }
        if (more) Chip("More", false, modifier = Modifier.testTag("people-more")) {
            scope.launch { runCatching { Insights.people(q.trim(), sort, skip = list.size) }.onSuccess { list = list + it; more = it.size >= 50 } }
        }
    }
}

private fun Insights.Person.title() = handle?.let { "@$it" } ?: name ?: email ?: "Someone"

@Composable
private fun Initial(text: String, size: Int = 40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(Viz.track), contentAlignment = Alignment.Center) {
        Text(text.trimStart('@').take(1).uppercase().ifEmpty { "?" }, style = Type.h3, color = Ink.ink)
    }
}

@Composable
private fun PersonRow(p: Insights.Person, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().themedEdge(Shapes.r(20)).clip(Shapes.r(20)).background(Ink.card).squishy(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp).testTag("person-${p.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Initial(p.title())
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Text(p.title(), style = Type.body, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(seen(p.seen), "${p.days30}/30 days", p.creatures.takeIf { it > 0 }?.let { "$it creatures" }, p.pack?.let(::packName))
                    .joinToString(" · "),
                style = Type.tiny, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (p.pass) { SpacerW(8.dp); Tag("Pass", Ink.sun) }
    }
}

// ─────────────────────────────────────────────────────────────────────────────────────────────
// One person
// ─────────────────────────────────────────────────────────────────────────────────────────────

@Composable
fun PersonScreen(id: String) {
    val nav = LocalNav.current
    var d by remember { mutableStateOf<Insights.Detail?>(null) }
    var state by remember { mutableStateOf("loading") }
    var again by remember { mutableIntStateOf(0) }
    LaunchedEffect(id, again) {
        runCatching { Insights.person(id) }.onSuccess { d = it; state = "ok" }.onFailure { if (d == null) state = (it as? Supa.Fail)?.key ?: "server" }
    }
    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding().testTag("person-list"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("←", style = Type.h2, color = Ink.ink, modifier = Modifier.clip(Shapes.pill).squishy { nav.popBackStack() }.padding(10.dp).testTag("person-back"))
                SpacerW(6.dp)
                val title = d?.let { it.handle?.let { h -> "@$h" } ?: it.name ?: it.email } ?: ""
                Text(title, style = Type.h1, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val p = d
        if (p == null) {
            item {
                Text(
                    when (state) { "loading" -> "…"; "not_found" -> "This account is gone."; "not_allowed" -> "This is only for the people who run Floofs."; else -> wishSorry(state) },
                    style = Type.body, color = Ink.soft,
                )
            }
            return@LazyColumn
        }
        item { WhoCard(p) { again++ } }
        item { ActivityCard(p) }
        if (p.packs.isNotEmpty()) item { BarsCard("Squads they use", p.packs.map { Bar(packName(it.id), it.n) }, "their-packs") }
        if (p.members.isNotEmpty()) item { CharactersCard("Characters they use", p.members, unit = "days") }
        if (p.looks.isNotEmpty()) item { BarsCard("Looks", p.looks.map { Bar(Themes.of(it.id).name, it.n) }, "their-looks") }
        if (p.phones.isNotEmpty()) item { PhonesCard(p.phones) }
        item { CollectionCard(p) }
        if (p.fights > 0) item { BattlesCard(p) }
        if (p.tradesDone + p.tradesOpen + p.saidNo > 0 || p.friends.isNotEmpty()) item { PeopleCard(p) }
        if (p.blocked + p.blockedBy + p.reported + p.reportedBy > 0) item {
            Card {
                CardTitle("Safety")
                Figures(listOf("Blocked" to num(p.blocked), "Blocked by" to num(p.blockedBy), "Reported" to num(p.reported), "Reported by" to num(p.reportedBy)))
            }
        }
        if (p.notes.isNotEmpty()) item {
            Card {
                CardTitle("What they sent")
                for (n in p.notes) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Tag(if (n.wish) "Wish" else "Feedback", if (n.wish) Ink.sun else Ink.sky, if (n.wish) Ink.onSun else Ink.onPack)
                        SpacerW(8.dp)
                        Text(seen(n.at), style = Type.tiny, color = Ink.soft)
                    }
                    SpacerH(4.dp)
                    Text(n.body, style = Type.body, color = Ink.ink)
                    SpacerH(12.dp)
                }
            }
        }
    }
}

@Composable
private fun WhoCard(p: Insights.Detail, changed: () -> Unit) {
    val scope = rememberCoroutineScope()
    var said by remember(p.id) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Initial(p.handle ?: p.name ?: p.email ?: "?", 52)
            SpacerW(14.dp)
            Column(Modifier.weight(1f)) {
                p.name?.let { Text(it, style = Type.h3, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                p.email?.let { Text(it, style = Type.small, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
        SpacerH(12.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (p.passOn) Tag(if (p.passSource == "gift") "Pass · gift" else "Pass · paid", Ink.sun, modifier = Modifier.testTag("person-pass"))
            else if (p.passEnded != null) Tag("Pass ended", Viz.track, Ink.ink)
            if (p.admin) Tag("Admin", Ink.strong, Ink.onStrong)
            if (p.public) Tag("Public profile", Viz.track, Ink.ink)
        }
        SpacerH(12.dp)
        Figures(
            listOfNotNull(
                "Joined" to date(p.joined),
                "Last seen" to seen(p.phones.maxOfOrNull { it.last ?: 0L }?.takeIf { it > 0 } ?: p.signedIn),
                p.passSince?.let { "Pass since" to date(it) },
            ),
        )
        // admins have everything anyway; a paid pass only ends with a refund
        val gifted = p.passOn && p.passSource == "gift"
        if (!p.admin && (!p.passOn || gifted)) {
            SpacerH(14.dp)
            val who = p.handle ?: p.email ?: p.id
            ToyButton(
                if (gifted) "Take the pass back" else "Give the pass",
                Modifier.fillMaxWidth().testTag("person-give"),
                color = if (gifted) Ink.card else Ink.accent, textColor = if (gifted) Ink.ink else Ink.onAccent,
                height = 48.dp, enabled = !busy,
            ) {
                busy = true
                scope.launch {
                    // done: the tag and the button say so; anything else gets a line
                    said = runCatching { Notes.give(who, !gifted) }.fold(
                        { changed(); if (it == "given" || it == "ended") null else passWords(it, who) },
                        { passSorry(it, who) },
                    )
                    busy = false
                }
            }
        }
        said?.let { SpacerH(8.dp); Text(it, style = Type.small, color = Ink.soft, modifier = Modifier.testTag("person-give-said")) }
    }
}

@Composable
private fun ActivityCard(p: Insights.Detail) {
    Card {
        Figures(listOf("Days in the app" to num(p.activeDays), "Of the last 30" to num(p.days30), "Opens" to num(p.opens)), tag = "activity")
        SpacerH(16.dp)
        ActivityGrid(p.days, p.outDays)
    }
}

/** The last thirteen weeks, a square a day: the darker (or brighter) the square, the more they opened the app. */
@Composable
private fun ActivityGrid(days: Map<String, Int>, out: Set<String>) {
    val today = remember { LocalDate.now(ZoneOffset.UTC) }
    val start = remember(today) { today.minusDays(90).let { it.minusDays(((it.dayOfWeek.value - 1)).toLong()) } }
    val total = (today.toEpochDay() - start.toEpochDay() + 1).toInt()
    val weeks = (total + 6) / 7
    val ramp = Viz.ramp; val track = Viz.track
    fun colorOf(n: Int) = when { n <= 0 -> track; n == 1 -> ramp[0]; n <= 3 -> ramp[1]; n <= 6 -> ramp[2]; else -> ramp[3] }
    var sel by remember { mutableStateOf<LocalDate?>(null) }
    val density = LocalDensity.current
    Column {
        Text(
            sel?.let { s -> "${s.format(longDayFmt)} · ${days[s.toString()] ?: 0} opens" + if (s.toString() in out) " · characters out" else "" } ?: " ",
            style = Type.small, color = Ink.ink, modifier = Modifier.testTag("grid-label"),
        )
        SpacerH(6.dp)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 3.dp
            val cell = ((maxWidth - gap * (weeks - 1)) / weeks).coerceAtMost(22.dp)
            val cellPx = with(density) { cell.toPx() }; val gapPx = with(density) { gap.toPx() }
            Canvas(
                Modifier.size(cell * weeks + gap * (weeks - 1), cell * 7 + gap * 6).testTag("activity-grid")
                    .semantics { contentDescription = "${days.count { it.value > 0 }} days with the app open in the last 13 weeks" }
                    .pointerInput(start) {
                        detectTapGestures { o ->
                            val w = (o.x / (cellPx + gapPx)).toInt(); val r = (o.y / (cellPx + gapPx)).toInt()
                            val dte = start.plusDays((w * 7 + r).toLong())
                            sel = if (r in 0..6 && !dte.isAfter(today) && sel != dte) dte else null
                        }
                    },
            ) {
                for (i in 0 until total) {
                    val dte = start.plusDays(i.toLong())
                    val w = i / 7; val r = i % 7
                    val tl = Offset(w * (cellPx + gapPx), r * (cellPx + gapPx))
                    drawRoundRect(colorOf(days[dte.toString()] ?: 0), tl, Size(cellPx, cellPx), CornerRadius(4.dp.toPx()))
                    if (dte == sel) drawRoundRect(Ink.ink, tl, Size(cellPx, cellPx), CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                }
            }
        }
        SpacerH(8.dp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Less", style = Type.tiny, color = Ink.soft)
            for (c in listOf(track) + ramp) { SpacerW(4.dp); Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(c)) }
            SpacerW(4.dp)
            Text("More", style = Type.tiny, color = Ink.soft)
        }
    }
}

@Composable
private fun PhonesCard(phones: List<Insights.Phone>) {
    Card {
        CardTitle(if (phones.size == 1) "Phone" else "Phones")
        phones.forEachIndexed { i, ph ->
            if (i > 0) SpacerH(12.dp)
            Text(listOfNotNull(ph.maker, ph.model).joinToString(" ").ifEmpty { "A phone" }, style = Type.body, color = Ink.ink)
            Text(
                listOfNotNull(ph.sdk?.let { androidName(it.toString()) }, ph.ver?.let { "Floofs $it" }, ph.look?.let { Themes.of(it).name }, "seen ${seen(ph.last)}").joinToString(" · "),
                style = Type.tiny, color = Ink.soft,
            )
            if (ph.squad.isNotEmpty()) {
                SpacerH(6.dp)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (m in ph.squad) Face(m, 32)
                }
            }
        }
    }
}

@Composable
private fun CollectionCard(p: Insights.Detail) {
    Card {
        CardTitle("Collection")
        Figures(
            listOf("Creatures" to num(p.owned), "Kinds" to "${p.kinds}/${Wilds.all.size}", "Gold" to num(p.gold),
                "Found" to num(p.found), "First ever" to num(p.firsts), "Boxes" to num(p.boxes)),
            tag = "collection",
        )
        if (p.tiers.isNotEmpty()) {
            SpacerH(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                for (t in Tier.entries) {
                    val n = p.tiers.firstOrNull { it.id.toIntOrNull() == t.ordinal }?.n ?: 0
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(t.color)))
                        SpacerW(4.dp)
                        Text("${t.label} $n", style = Type.tiny, color = Ink.soft)
                    }
                }
            }
        }
        if (p.top.isNotEmpty()) {
            SpacerH(12.dp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in p.top) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(52.dp).clip(Shapes.r(14)).background(Viz.track), contentAlignment = Alignment.Center) {
                            WildFace(c.id, c.extra.toIntOrNull() ?: 0, c.gold > 0, 48)
                        }
                        Text(if (c.n > 1) "×${c.n}" else " ", style = Type.tiny, color = Ink.soft)
                    }
                }
            }
        }
    }
}

@Composable
private fun BattlesCard(p: Insights.Detail) {
    val nav = LocalNav.current
    Card {
        CardTitle("Battles")
        Figures(listOf("Battles" to num(p.fights), "Wild" to num(p.wildFights), "Friendly" to num(p.friendlyFights)))
        SpacerH(12.dp)
        Text("Won", style = Type.small, color = Ink.ink)
        SpacerH(4.dp)
        val pct = if (p.fights > 0) (p.wins * 100f / p.fights).roundToInt() else 0
        Meter(pct, "$pct%")
        if (p.foes.isNotEmpty()) {
            SpacerH(14.dp)
            val max = p.foes.maxOf { it.n }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (f in p.foes.take(6)) {
                    BarRow("${f.handle?.let { "@$it" } ?: "Someone"} · won ${f.wins}", f.n, max,
                        Modifier.clip(Shapes.r(10)).squishy { nav.navigate("person/${f.id}") })
                }
            }
        }
        if (p.recent.isNotEmpty()) {
            SpacerH(14.dp)
            for (b in p.recent.take(8)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (b.won) "Won" else "Lost", style = Type.small, color = if (b.won) Viz.up() else Viz.down(), modifier = Modifier.width(40.dp))
                    Text(
                        when { b.wild -> "a wild one"; b.foeHandle != null -> "@${b.foeHandle}"; else -> "someone" } + if (b.friendly) " · friendly" else "",
                        style = Type.small, color = Ink.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(seen(b.at), style = Type.tiny, color = Ink.soft)
                }
            }
        }
    }
}

@Composable
private fun PeopleCard(p: Insights.Detail) {
    val nav = LocalNav.current
    Card {
        CardTitle("With others")
        Figures(listOf("Friends" to num(p.friends.size), "Trades" to num(p.tradesDone), "Open trades" to num(p.tradesOpen), "Said no" to num(p.saidNo), "Asks waiting" to num(p.asks)))
        if (p.partners.isNotEmpty()) {
            SpacerH(14.dp)
            Text("Trades with", style = Type.small, color = Ink.soft)
            SpacerH(8.dp)
            val max = p.partners.maxOf { it.n }.coerceAtLeast(1)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (o in p.partners.take(6)) BarRow(o.handle?.let { "@$it" } ?: "Someone", o.n, max,
                    Modifier.clip(Shapes.r(10)).squishy { nav.navigate("person/${o.id}") })
            }
        }
        if (p.friends.isNotEmpty()) {
            SpacerH(14.dp)
            Text("Friends", style = Type.small, color = Ink.soft)
            SpacerH(8.dp)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (f in p.friends) Chip(f.handle?.let { "@$it" } ?: "Someone", false, modifier = Modifier.testTag("friend-${f.id}")) { nav.navigate("person/${f.id}") }
            }
        }
    }
}
