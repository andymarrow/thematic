package app.thematic.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Store
import app.thematic.world.Bible
import app.thematic.world.Bond
import app.thematic.world.Place
import app.thematic.world.Tie
import app.thematic.world.Ties

/** How a tie looks on a chip: a symbol, a soft background and a stronger edge. */
private fun Tie.emoji() = when (this) {
    Tie.BEST_FRIENDS -> "💛"
    Tie.FAMILY -> "🏠"
    Tie.FRIENDS -> "🤝"
    Tie.MENTOR -> "⭐"
    Tie.RIVALS -> "⚡"
    Tie.BEEF -> "💢"
}

private fun Tie.colors(): Pair<Color, Color> = when (this) {
    Tie.BEST_FRIENDS -> Color(0xFFFFF0C2) to Color(0xFFB98A12)
    Tie.FAMILY -> Color(0xFFDFF5EA) to Color(0xFF2E8A5E)
    Tie.FRIENDS -> Color(0xFFE3EEFF) to Color(0xFF3E6DB5)
    Tie.MENTOR -> Color(0xFFF0E6FF) to Color(0xFF7A4FC0)
    Tie.RIVALS -> Color(0xFFFFE9D6) to Color(0xFFC2611A)
    Tie.BEEF -> Color(0xFFFFE1DC) to Color(0xFFC2412F)
}

private fun order(t: Tie) = when (t) {
    Tie.BEST_FRIENDS -> 0; Tie.FAMILY -> 1; Tie.BEEF -> 2; Tie.RIVALS -> 3; Tie.MENTOR -> 4; Tie.FRIENDS -> 5
}

private val members: Map<String, Member> by lazy { Packs.all.flatMap { it.members }.associateBy { it.id } }

private fun hour(h: Int) = "%02d:00".format(((h % 24) + 24) % 24)

/**
 * Who they are in Pocketville: where they come from, what they want, what scares them, their little habit,
 * where they live and work, and everyone they love, look up to, compete with or can't stand, and why.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TheirStory(member: Member, tint: Color) {
    val bio = remember(member.id) { Bible.bios[member.id] } ?: return
    val nav = LocalNav.current
    var more by remember { mutableStateOf(false) }
    val shape = Shapes.r(22)
    SectionTitle("Their story", sub = bio.role)
    SpacerH(10.dp)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).animateContentSize().padding(16.dp)) {
        Text(
            bio.story, style = Type.body, color = Ink.ink,
            maxLines = if (more) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
        )
        Text(
            if (more) "Show less" else "Read the whole story", style = Type.small, color = Ink.accentText,
            modifier = Modifier.padding(top = 6.dp).squishy { more = !more },
        )
        SpacerH(12.dp)
        Fact("💭", "Wants", bio.wants, tint)
        Fact("🌧️", "Afraid of", bio.fear, tint)
        Fact("✨", "Little habit", bio.quirk, tint)
        SpacerH(12.dp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaceChip("Home", bio.home, tint)
            if (bio.work != bio.home) PlaceChip("Works at", bio.work, tint)
            if (bio.hangout != bio.home && bio.hangout != bio.work) PlaceChip("Hangs out at", bio.hangout, tint)
            Chip("⏰", "Up at ${hour(bio.wake)}, bed at ${hour(bio.sleep)}", tint)
        }
        SpacerH(14.dp)
        ToyButton("See ${member.name} in Pocketville", Modifier.fillMaxWidth(), height = 48.dp, leading = "🏘️") {
            Pocketville.focus = member.id
            Store.openTab.value = "world"
            nav.popBackStack("main", inclusive = false)
        }
    }

    val ties = remember(member.id) { Ties.of(member.id).sortedBy { order(it.tie) } }
    if (ties.isEmpty()) return
    var all by remember { mutableStateOf(false) }
    SpacerH(12.dp)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).animateContentSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text("Friends & rivals", style = Type.h3, color = Ink.ink)
        Text("Who ${member.name} loves, looks up to, competes with, and can't stand", style = Type.small, color = Ink.soft)
        for (b in if (all) ties else ties.take(4)) TieRow(member, b)
        if (ties.size > 4) {
            Text(
                if (all) "Show less" else "Show all ${ties.size}", style = Type.small, color = Ink.accentText,
                modifier = Modifier.padding(top = 12.dp).squishy { all = !all },
            )
        }
    }
}

@Composable
private fun Fact(emoji: String, label: String, text: String, tint: Color) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(lerp(Ink.cream, tint, 0.3f)), contentAlignment = Alignment.Center) {
            Text(emoji, fontSize = 14.sp)
        }
        SpacerW(10.dp)
        Column(Modifier.weight(1f)) {
            Text(label, style = Type.tiny, color = Ink.soft)
            Text(text, style = Type.small, color = Ink.ink)
        }
    }
}

@Composable
private fun PlaceChip(label: String, place: Place, tint: Color) = Chip(place.emoji, "$label · ${place.label}", tint)

@Composable
private fun Chip(emoji: String, text: String, tint: Color) {
    Row(
        Modifier.clip(Shapes.pill).background(lerp(Ink.cream, tint, 0.22f)).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, fontSize = 14.sp); SpacerW(6.dp)
        Text(text, style = Type.small, color = Ink.ink, maxLines = 1)
    }
}

@Composable
private fun TieRow(me: Member, b: Bond) {
    val nav = LocalNav.current
    val o = members[Ties.otherOf(b, me.id)] ?: return
    val (bg, edge) = b.tie.colors()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).squishy { nav.navigate("care/${o.id}") },
        verticalAlignment = Alignment.Top,
    ) {
        val oTint = Packs.all.firstOrNull { pk -> pk.members.any { it.id == o.id } }?.tint() ?: Ink.sky
        Box(Modifier.size(46.dp).clip(CircleShape).background(lerp(Ink.cream, oTint, 0.4f)), contentAlignment = Alignment.Center) {
            val img = rememberFace(o)
            if (img != null) Image(img, null, Modifier.fillMaxSize())
        }
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(o.name, style = Type.body, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                SpacerW(8.dp)
                Row(
                    Modifier.clip(Shapes.pill).background(bg).padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(b.tie.emoji(), fontSize = 11.sp); SpacerW(4.dp)
                    Text(Ties.label(b, me.id), style = Type.tiny, color = edge, maxLines = 1)
                }
            }
            SpacerH(3.dp)
            Text(b.why, style = Type.small, color = Ink.soft)
        }
    }
}
