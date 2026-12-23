package app.thematic.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.engine.Act
import app.thematic.net.Talk
import app.thematic.net.Voice

/**
 * Talking with a floof out loud (for the people the admin picks): the floof big in the middle, its mouth opening as
 * wide as its voice is loud; one line saying what's happening; the last thing each of you said; two round buttons,
 * the microphone (off and on) and the end. A tap on the floof stops it mid-sentence.
 */
@Composable
fun TalkScreen(id: String) {
    val nav = LocalNav.current
    val member = remember(id) { Packs.member(id) }
    if (member == null) { LaunchedEffect(Unit) { nav.popBackStack() }; return }
    val engine = rememberPinnedEngine("talk-$id", listOf(member), 240f)
    // awake, still and facing you the whole call: no wandering off to do something else
    remember(engine) { engine.config = engine.config.copy(disabled = Act.entries.toSet() - Act.IDLE); 0 }
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val askMic = rememberMicAsk()
    var talk by remember { mutableStateOf<Talk?>(null) }
    var tries by remember { mutableIntStateOf(0) }
    var noMic by remember { mutableStateOf(false) }

    // ask for the microphone, then call
    LaunchedEffect(tries) {
        noMic = false
        askMic { ok ->
            val audio = if (ok) Voice.audio?.invoke() else null
            if (audio == null) noMic = true
            else talk = Talk(member, scope, audio).also { it.start() }
        }
    }
    DisposableEffect(Unit) {
        val bye = { talk?.end(); Unit }
        Voice.onAppLeft = bye
        onDispose { if (Voice.onAppLeft === bye) Voice.onAppLeft = null; talk?.end(); engine.pets.firstOrNull()?.talk = 0f }
    }
    // the mouth, every frame, as loud as the voice being heard
    LaunchedEffect(talk) {
        val t = talk ?: return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            engine.pets.firstOrNull()?.let { p -> p.talk = t.mouth(); p.think = 999f; if (p.act != Act.IDLE) p.setAct(Act.IDLE, 999f) }
        }
    }

    val t = talk
    val ended = noMic || t?.state == Talk.State.ENDED
    val line = when {
        noMic -> "Floofs can't hear you. Allow the microphone, then try again."
        t == null || t.state == Talk.State.CONNECTING -> "Calling ${member.name}…"
        t.state == Talk.State.LISTENING -> if (t.muted) "Your microphone is off" else "Listening"
        t.state == Talk.State.TALKING -> "${member.name} is talking"
        else -> when (t.problem) {
            null -> "Bye for now!"
            "mic" -> "Floofs can't hear you. Allow the microphone, then try again."
            "not_allowed" -> "Talking isn't on for you."
            "no_key" -> "${member.name} is resting. Try again later."
            "limit" -> "That's a lot of talking for today. Come back tomorrow!"
            "slow_down" -> "One moment, then try again."
            "offline" -> "Can't reach the internet."
            else -> "The call dropped. Try again."
        }
    }

    Box(Modifier.fillMaxSize().background(Ink.cream).testTag("talk")) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).themedEdge(CircleShape).clip(CircleShape).background(Ink.card)
                        .squishy { talk?.end(); nav.popBackStack() }.semantics { contentDescription = "Back" },
                    contentAlignment = Alignment.Center,
                ) { BackArrow(Ink.ink) }
                Box(Modifier.weight(1f))
                if (t != null && !ended && t.left > 0) {
                    Text("%d:%02d".format(t.left / 60, t.left % 60), style = Type.small, color = Ink.soft, modifier = Modifier.testTag("talk-left"))
                }
            }
            Box(Modifier.weight(0.1f))
            // the floof, big (smaller on a short window); a tap stops it mid-sentence
            Box(
                Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(min = 190.dp, max = 320.dp).weight(1f)
                    .clickable(remember { MutableInteractionSource() }, indication = null) { talk?.hush() },
            ) {
                EngineView(
                    engine, Modifier.fillMaxSize(), interactive = false, maxFps = 60,
                    onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 240f, sz.height * 0.94f) },
                )
            }
            Text(
                line, style = Type.body, color = Ink.soft, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp).widthIn(max = 420.dp).testTag("talk-line"),
            )
            Box(Modifier.height(18.dp))
            // the last thing each of you said
            if (t != null && (t.you.isNotEmpty() || t.them.isNotEmpty())) {
                Column(
                    Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(Shapes.r(22)).background(Ink.card).padding(horizontal = 18.dp, vertical = 14.dp)
                        .heightIn(min = 60.dp).testTag("talk-words"),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (t.you.isNotEmpty()) Said("You", t.you, Ink.soft)
                    if (t.them.isNotEmpty()) Said(member.name, t.them, Ink.ink)
                }
            }
            Box(Modifier.height(20.dp))
            Box(Modifier.weight(0.15f))
            // the microphone, and the end (or, once it ended, call again)
            Row(horizontalArrangement = Arrangement.spacedBy(36.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!ended) {
                    val muted = t?.muted == true
                    RoundButton(64.dp, if (muted) Ink.strong else Ink.card, if (muted) "Turn the microphone on" else "Turn the microphone off", "talk-mic",
                        onClick = { t?.let { it.muted = !it.muted } }) { MicGlyph(if (muted) Ink.onStrong else Ink.ink, crossed = muted) }
                    RoundButton(76.dp, Ink.accent, "End", "talk-end", onClick = { talk?.end(); nav.popBackStack() }) { EndGlyph(Ink.onAccent) }
                } else if (t?.problem != "not_allowed" && t?.problem != "limit") {
                    // (the way back is the arrow at the top)
                    RoundButton(76.dp, Ink.accent, "Talk again", "talk-again", onClick = { talk = null; tries++ }) { MicGlyph(Ink.onAccent, crossed = false) }
                } else Box(Modifier.size(76.dp))
            }
            Box(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun Said(who: String, words: String, color: Color) {
    Column {
        Text(who, style = Type.tiny, color = Ink.accentText, maxLines = 1)
        Text(words, style = Type.body, color = color, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RoundButton(d: Dp, bg: Color, label: String, tag: String, onClick: () -> Unit, glyph: @Composable () -> Unit) {
    Box(
        Modifier.size(d).themedEdge(CircleShape).clip(CircleShape).background(bg).squishy(onClick = onClick)
            .semantics { contentDescription = label }.testTag(tag),
        contentAlignment = Alignment.Center,
    ) { glyph() }
}

/** A microphone (crossed out: off). */
@Composable
fun MicGlyph(color: Color, crossed: Boolean, size: Dp = 26.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width; val h = this.size.height; val s = w * 0.09f
        drawRoundRect(color, Offset(w * 0.34f, h * 0.06f), Size(w * 0.32f, h * 0.52f), CornerRadius(w * 0.16f, w * 0.16f))
        drawArc(color, 0f, 180f, false, Offset(w * 0.2f, h * 0.24f), Size(w * 0.6f, h * 0.5f), style = Stroke(s, cap = StrokeCap.Round))
        drawLine(color, Offset(w * 0.5f, h * 0.74f), Offset(w * 0.5f, h * 0.92f), s, StrokeCap.Round)
        if (crossed) drawLine(color, Offset(w * 0.12f, h * 0.08f), Offset(w * 0.88f, h * 0.92f), s, StrokeCap.Round)
    }
}

/** The end of a call: a cross. */
@Composable
private fun EndGlyph(color: Color) {
    Canvas(Modifier.size(24.dp)) {
        val w = size.width; val s = w * 0.12f
        drawLine(color, Offset(w * 0.18f, w * 0.18f), Offset(w * 0.82f, w * 0.82f), s, StrokeCap.Round)
        drawLine(color, Offset(w * 0.82f, w * 0.18f), Offset(w * 0.18f, w * 0.82f), s, StrokeCap.Round)
    }
}

/** The way in, on a floof's page: a round microphone button, for the people who may talk. */
@Composable
fun TalkButton(member: Member, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    Box(
        modifier.size(46.dp).themedEdge(CircleShape).clip(if (Themes.current.pillRound) CircleShape else Shapes.r(14)).background(Ink.card)
            .squishy { nav.navigate("talk/${member.id}") }.semantics { contentDescription = "Talk with ${member.name}" }.testTag("talk-open"),
        contentAlignment = Alignment.Center,
    ) { MicGlyph(Ink.ink, crossed = false, size = 22.dp) }
}
