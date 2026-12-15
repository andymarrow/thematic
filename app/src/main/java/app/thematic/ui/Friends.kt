package app.thematic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.Store
import app.thematic.engine.AtHome
import app.thematic.engine.Portrait
import app.thematic.engine.Social
import app.thematic.engine.Still
import app.thematic.engine.still
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Who they are, who they hang out with, and what the squad got up to lately. */
@Composable
fun PersonalityAndFriends(member: Member, tint: Color) {
    val s by Store.settings.collectAsState()
    val version by Care.version.collectAsState()
    val p = member.personality
    SectionTitle("Personality & friends", sub = "What ${member.name} is like, and how they get on with the squad")
    SpacerH(10.dp)
    // the trait card: one big word, a line about them, what they love doing with friends
    val shape = Shapes.r(22)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // the trait, acted out by them
            Box(Modifier.size(64.dp).clip(CircleShape).background(lerp(Ink.card, tint, 0.45f)), contentAlignment = Alignment.Center) {
                val img = rememberStill(member, p.still(), 64, fill = 0.74f)
                if (img != null) Image(img, null, Modifier.fillMaxSize())
            }
            SpacerW(14.dp)
            Column(Modifier.weight(1f)) {
                Text(p.label, style = Type.h3, color = Ink.ink)
                Text(Social.blurb(p), style = Type.small, color = Ink.soft)
            }
        }
        SpacerH(14.dp)
        Text("Loves doing", style = Type.tiny, color = Ink.soft)
        SpacerH(8.dp)
        // their favourite things, done by them
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (t in Social.favourites(p)) {
                Column(
                    Modifier.weight(1f).clip(Shapes.r(18)).background(lerp(Ink.cream, tint, 0.25f)).padding(bottom = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val img = rememberStill(member, t.still(), 84)
                    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) { if (img != null) Image(img, null, Modifier.fillMaxSize()) }
                    Text(t.label, style = Type.small, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    // friends: everyone else in the squad, closest first
    val inSquad = s.squad.any { it.memberId == member.id }
    val others = remember(s.squad, version) {
        s.squad.mapNotNull { it.member }.filter { it.id != member.id }
            .map { o -> o to Care.bond(member.id, o.id, Social.start(app.thematic.world.Ties.between(member.id, o.id)?.tie, p, o.personality)) }
            .sortedByDescending { it.second.value }
    }
    SpacerH(12.dp)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("With your squad", style = Type.h3, color = Ink.ink)
        when {
            !inSquad -> Text("Add ${member.name} to your squad and they'll start making friends.", style = Type.small, color = Ink.soft, modifier = Modifier.padding(top = 4.dp))
            others.isEmpty() -> Text("${member.name} is on their own. Add a friend from any pack and they'll hang out.", style = Type.small, color = Ink.soft, modifier = Modifier.padding(top = 4.dp))
            else -> for ((o, b) in others) FriendRow(o, b, tint, member)
        }
    }

    // the story log
    // the same thing three times in a row reads as one line with a "×3"
    val lines = remember(version) {
        val out = ArrayList<Pair<Care.StoryLine, Int>>()
        for (l in Care.story(member.id, 20)) {
            val last = out.lastOrNull()
            if (last != null && last.first.text == l.text) out[out.size - 1] = last.first to last.second + 1 else out += l to 1
        }
        out.take(5)
    }
    SpacerH(12.dp)
    Column(Modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text("Lately", style = Type.h3, color = Ink.ink)
        if (lines.isEmpty()) {
            Text(
                if (s.atHome != AtHome.FREE) onMac("Drop one onto a friend on your home screen and see what happens.", "Drop one onto a friend on your desktop and see what happens.")
                else onMac("Nothing yet. Leave them roaming on your home screen and check back.", "Nothing yet. Leave them out on your desktop and check back."),
                style = Type.small, color = Ink.soft, modifier = Modifier.padding(top = 4.dp),
            )
        }
        val now = System.currentTimeMillis()
        val share = LocalShare.current
        for ((l, times) in lines) {
            val a = Packs.member(l.a); val b = Packs.member(l.b)
            val kind = app.thematic.engine.Together.entries.firstOrNull { it.emoji == l.emoji }
            val card = if (a != null && b != null && kind != null) app.thematic.share.ShareCard.Moment(a, b, kind, l.text, l.time) else null
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp).clip(Shapes.r(12))
                    .then(if (card != null) Modifier.clickable { share(card) } else Modifier),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    Modifier.size(32.dp).clip(CircleShape).background(lerp(Ink.cream, tint, 0.3f)),
                    contentAlignment = Alignment.Center,
                ) { Text(l.emoji, fontSize = 15.sp) }
                SpacerW(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(l.text, style = Type.small, color = Ink.ink)
                    Text(ago(now - l.time) + if (times > 1) "  ·  ×$times" else "", style = Type.tiny, color = Ink.soft)
                }
                if (card != null) { SpacerW(8.dp); ShareGlyph(Ink.soft, Modifier.padding(top = 6.dp).scale(0.8f)) }
            }
        }
    }
}

@Composable
private fun FriendRow(o: Member, b: Care.Bond, tint: Color, me: Member? = null) {
    val rel = Social.relation(b.value, b.fights, b.times)
    val relColor = when (rel) {
        "Best friends" -> Ink.accent
        "Playful rivals" -> Color(0xFFE8833A)
        "Good friends" -> Ink.mint
        else -> Ink.soft
    }
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        val oTint = Packs.packOf(o.id)?.tint() ?: tint
        Box(
            Modifier.size(46.dp).clip(CircleShape).background(lerp(Ink.cream, oTint, 0.4f)).border(2.dp, Ink.card, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val img = rememberFace(o)
            if (img != null) Image(img, null, Modifier.fillMaxSize())
        }
        SpacerW(12.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(o.name, style = Type.body, color = Ink.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                SpacerW(8.dp)
                Text(rel, style = Type.tiny, color = Ink.readable(relColor, Ink.card), maxLines = 1)
                if (rel == "Best friends" && me != null) {
                    val share = LocalShare.current
                    SpacerW(6.dp)
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .clickable { share(app.thematic.share.ShareCard.Achievement(app.thematic.share.Win.BEST_FRIENDS, b.value, me, o, time = System.currentTimeMillis())) }
                            .testTag("share-bff"),
                        contentAlignment = Alignment.Center,
                    ) { ShareGlyph(Ink.readable(relColor, Ink.card), Modifier.scale(0.75f)) }
                }
            }
            SpacerH(5.dp)
            BondBar(b.value, relColor)
            SpacerH(3.dp)
            val bits = buildList {
                add(if (b.times == 0) "Haven't played yet" else "${b.times} playdate${if (b.times == 1) "" else "s"}")
                if (b.fights > 0) add("${b.fights} play fight${if (b.fights == 1) "" else "s"}")
                add(o.personality.label)
            }
            Text(bits.joinToString(" · "), style = Type.tiny, color = Ink.soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Closeness as a soft bar with five little hearts along it. */
@Composable
private fun BondBar(value: Int, color: Color) {
    val f = (value / 100f).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(8.dp).clip(Shapes.pill).background(Ink.line.copy(alpha = 0.6f))) {
        Box(Modifier.fillMaxWidth(f).height(8.dp).clip(Shapes.pill).background(color))
    }
}

@Composable
fun rememberFace(m: Member, sizeDp: Int = 46): ImageBitmap? {
    val px = (sizeDp * LocalDensity.current.density).toInt()
    val img by produceState<ImageBitmap?>(null, m.id, px) {
        value = withContext(Dispatchers.Default) {
            runCatching { Portrait.snap(m, px, px, fill = 0.82f, at = 0.2f).asImageBitmap() }.getOrNull()
        }
    }
    return img
}

/** [m] striking a pose, drawn once off the main thread. */
@Composable
fun rememberStill(m: Member, still: Still, sizeDp: Int, fill: Float = 0.6f): ImageBitmap? {
    val px = (sizeDp * LocalDensity.current.density).toInt()
    val img by produceState<ImageBitmap?>(null, m.id, still, px) {
        value = withContext(Dispatchers.Default) {
            runCatching { Portrait.snap(m, px, px, still.act, still.prop, fill = fill, at = still.at, beside = still.beside).asImageBitmap() }.getOrNull()
        }
    }
    return img
}

fun ago(ms: Long): String {
    val min = ms / 60_000L
    return when {
        min < 1 -> "just now"
        min < 60 -> "${min}m ago"
        min < 60 * 24 -> "${min / 60}h ago"
        min < 60 * 48 -> "yesterday"
        else -> "${min / (60 * 24)} days ago"
    }
}
