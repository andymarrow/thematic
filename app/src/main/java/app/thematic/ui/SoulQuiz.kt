package app.thematic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.character.Kind
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Personality
import app.thematic.core.Care
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.share.CardPainter
import app.thematic.share.CardSize
import app.thematic.share.ShareCard
import app.thematic.share.Sharer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.graphics.Bitmap

/** Five quick questions, one answer each: which floof are you? */
object Soul {
    enum class Pet { CAT, DOG, CRITTER }

    class Answer(val emoji: String, val text: String, val traits: Map<Personality, Int>, val pet: Pet?)
    class Question(val text: String, val answers: List<Answer>)

    private fun a(emoji: String, text: String, pet: Pet?, vararg t: Pair<Personality, Int>) = Answer(emoji, text, t.toMap(), pet)

    val questions = listOf(
        Question("A perfect Saturday?", listOf(
            a("🛌", "Bed till noon", Pet.CAT, Personality.SLEEPY to 2),
            a("⚽", "Out all day", Pet.DOG, Personality.ENERGETIC to 2),
            a("🍳", "Cooking for friends", Pet.CRITTER, Personality.SWEET to 2),
            a("🗺️", "Somewhere new", Pet.DOG, Personality.CURIOUS to 2),
        )),
        Question("At a party you're…", listOf(
            a("🎤", "On the mic", null, Personality.PLAYFUL to 2, Personality.ENERGETIC to 1),
            a("🐱", "With the host's pet", Pet.CAT, Personality.SHY to 2),
            a("🍕", "By the snacks", Pet.CRITTER, Personality.GRUMPY to 1, Personality.SLEEPY to 1),
            a("🤗", "Hugging everyone", Pet.DOG, Personality.SWEET to 2),
        )),
        Question("Pick a snack", listOf(
            a("🍓", "Strawberries", Pet.CRITTER, Personality.SWEET to 1),
            a("🍣", "Sushi", Pet.CAT, Personality.CURIOUS to 1),
            a("🍪", "Cookies", Pet.DOG, Personality.PLAYFUL to 1),
            a("☕", "Just coffee", null, Personality.GRUMPY to 2),
        )),
        Question("How do you text?", listOf(
            a("💬", "Paragraphs", null, Personality.CURIOUS to 1, Personality.SWEET to 1),
            a("😂", "Memes only", Pet.DOG, Personality.PLAYFUL to 2),
            a("👍", "\"k\"", Pet.CAT, Personality.GRUMPY to 2),
            a("🙈", "Left on read", null, Personality.SHY to 2),
        )),
        Question("Your favourite spot?", listOf(
            a("🌞", "A sunny window", Pet.CAT, Personality.SLEEPY to 2),
            a("🌳", "The park", Pet.DOG, Personality.ENERGETIC to 1),
            a("🛁", "A warm bath", Pet.CRITTER, Personality.SLEEPY to 1),
            a("🧺", "A cosy basket", Pet.CRITTER, Personality.SHY to 1),
        )),
    )

    /** Every real animal, the soul floofs to choose from. */
    val pool: List<Member> get() = Packs.all.flatMap { it.members }.filter { it.look.breed != null }

    /** The floof that matches [picks] (one answer index per question). Same answers, same floof. */
    fun match(picks: List<Int>): Member {
        val traits = HashMap<Personality, Int>()
        val pets = HashMap<Pet, Int>()
        picks.forEachIndexed { q, i ->
            val ans = questions.getOrNull(q)?.answers?.getOrNull(i) ?: return@forEachIndexed
            for ((k, v) in ans.traits) traits[k] = (traits[k] ?: 0) + v
            ans.pet?.let { pets[it] = (pets[it] ?: 0) + 1 }
        }
        val pet = pets.maxByOrNull { it.value }?.key ?: Pet.CAT
        fun petOf(m: Member) = when (m.look.breed?.kind) { Kind.CAT -> Pet.CAT; Kind.DOG -> Pet.DOG; else -> Pet.CRITTER }
        val all = pool
        // the closest personality first, then the right sort of animal; the answers pick between ties
        val ranked = all.sortedByDescending { m -> (traits[m.personality] ?: 0) * 10 + (if (petOf(m) == pet) 6 else 0) }
        val best = ranked.first()
        val topScore = (traits[best.personality] ?: 0) * 10 + (if (petOf(best) == pet) 6 else 0)
        val ties = ranked.filter { m -> (traits[m.personality] ?: 0) * 10 + (if (petOf(m) == pet) 6 else 0) == topScore }
        val seed = picks.fold(7) { acc, i -> acc * 31 + i }
        return ties[Math.floorMod(seed, ties.size)]
    }
}

@Composable
fun SoulQuiz() {
    val nav = LocalNav.current
    val share = LocalShare.current
    val picks = remember { mutableStateListOf<Int>() }
    val step = picks.size
    Column(
        Modifier.fillMaxSize().background(Ink.cream).statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(46.dp).themedEdge(CircleShape).clip(if (Themes.current.pillRound) CircleShape else Shapes.r(14)).background(Ink.card)
                    .squishy { if (picks.isNotEmpty() && step < Soul.questions.size) picks.removeAt(picks.lastIndex) else nav.popBackStack() },
                contentAlignment = Alignment.Center,
            ) { BackArrow(Ink.ink) }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(Soul.questions.size) { i ->
                        Box(Modifier.width(if (i == step) 22.dp else 8.dp).height(8.dp).clip(Shapes.pill).background(if (i <= step) Ink.accent else Ink.line))
                    }
                }
            }
            Box(Modifier.size(46.dp))
        }
        AnimatedContent(
            step,
            transitionSpec = { (slideInHorizontally(tween(260)) { it / 5 } + fadeIn(tween(260))) togetherWith fadeOut(tween(120)) },
            label = "soul",
            modifier = Modifier.weight(1f),
        ) { at ->
            if (at < Soul.questions.size) Ask(at) { picks.add(it) }
            else Result(Soul.match(picks.toList()), onAgain = { picks.clear() }, onShare = share)
        }
    }
}

@Composable
private fun Ask(at: Int, onPick: (Int) -> Unit) {
    val q = Soul.questions[at]
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 28.dp, bottom = 24.dp)) {
        if (at == 0) {
            Text(hd("Find your soul floof"), style = Type.small, color = Ink.accentText)
            SpacerH(6.dp)
        }
        Text(hd(q.text), style = Type.hero, color = Ink.ink)
        SpacerH(24.dp)
        for (row in q.answers.chunked(2)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (ans in row) {
                    val i = q.answers.indexOf(ans)
                    val shape = Shapes.r(22)
                    Column(
                        Modifier.weight(1f).heightIn(min = 132.dp).themedEdge(shape).clip(shape).background(Ink.card)
                            .squishy { onPick(i) }.padding(16.dp).testTag("soul-$at-$i"),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(ans.emoji, fontSize = 34.sp)
                        SpacerH(12.dp)
                        Text(ans.text, style = Type.h3, color = Ink.ink)
                    }
                }
            }
            SpacerH(12.dp)
        }
    }
}

@Composable
private fun Result(m: Member, onAgain: () -> Unit, onShare: (ShareCard) -> Unit) {
    val ctx = LocalContext.current
    val settings by Store.settings.collectAsState()
    val card = remember(m.id) { ShareCard.Character(m, level = Care.get(m.id).level, days = 1, soul = true) }
    val img by produceState<Bitmap?>(null, m.id) {
        value = withContext(Dispatchers.Default) { runCatching { CardPainter(Sharer.fonts(ctx)).paint(card, CardSize.POST) }.getOrNull() }
    }
    val inSquad = settings.squad.any { it.memberId == m.id }
    Column(Modifier.fillMaxSize().padding(top = 16.dp, bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        // the card lies face down while it's drawn, then turns over
        val flip = remember(m.id) { Animatable(0f) }
        LaunchedEffect(img) { if (img != null) flip.animateTo(180f, tween(640, easing = FastOutSlowInEasing)) }
        val accent = remember(m.id) { Color(Packs.packOf(m.id)?.glow ?: 0xFFE0866A.toInt()) }
        // the space left above the buttons; the card fits inside it whichever way is tighter
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier.aspectRatio(CardSize.POST.w.toFloat() / CardSize.POST.h)
                .graphicsLayer { rotationY = flip.value; cameraDistance = 16 * density },
            contentAlignment = Alignment.Center,
        ) {
            val b = img
            if (b == null || flip.value < 90f) {
                Box(
                    Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(accent).padding(12.dp)
                        .border(2.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) { Text("floofs", style = Type.h1, fontSize = 44.sp, color = Color.White) }
            } else {
                Image(
                    remember(b) { b.asImageBitmap() }, "${m.name}, your soul floof",
                    Modifier.fillMaxSize().graphicsLayer { rotationY = 180f }.clip(RoundedCornerShape(16.dp)),
                )
            }
        }
        }
        SpacerH(16.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ToyButton("Share", Modifier.weight(1f).testTag("soul-share"), color = Ink.sun, textColor = Ink.onSun) { onShare(card) }
            ToyButton(
                if (inSquad) "In your squad" else "Adopt",
                Modifier.weight(1f).testTag("soul-adopt"),
                enabled = !inSquad && settings.squad.size < Store.SQUAD_MAX,
            ) {
                if (Unlock.need(app.thematic.net.Pass.memberOpen(m.id, settings) && settings.squad.size < app.thematic.net.Pass.friendsMax))
                    Store.update { s -> s.copy(squad = s.squad + SquadSlot(m.id, m.spot), live = true) }
            }
        }
        SpacerH(6.dp)
        Text(
            "Try again", style = Type.small, color = Ink.soft,
            modifier = Modifier.clip(Shapes.pill).squishy(onClick = onAgain).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** The way in, on the packs page: one line and a face. */
@Composable
fun SoulBanner(modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val face = remember { Soul.pool.let { it[(System.currentTimeMillis() / 86_400_000L % it.size).toInt()] } }
    val shape = Shapes.r(22)
    Row(
        modifier.fillMaxWidth().themedEdge(shape).clip(shape).background(Ink.card)
            .squishy { nav.navigate("soul") }.padding(horizontal = 12.dp, vertical = 10.dp).testTag("soul-banner"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(Ink.sun.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
            val img = rememberFace(face, 52)
            if (img != null) Image(img, null, Modifier.fillMaxSize())
        }
        SpacerW(12.dp)
        Text(hd("Find your soul floof"), style = Type.h3, color = Ink.ink, modifier = Modifier.weight(1f))
        Text("→", style = Type.h2, color = Ink.accentText)
    }
}
