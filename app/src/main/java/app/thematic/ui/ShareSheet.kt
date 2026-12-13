package app.thematic.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.thematic.share.CardPainter
import app.thematic.share.CardSize
import app.thematic.share.ShareCard
import app.thematic.share.Sharer
import app.thematic.share.Win
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import android.graphics.Bitmap

/** Anywhere in the app: show this card, ready to share. */
val LocalShare = compositionLocalOf<(ShareCard) -> Unit> { {} }

/** The caption that travels with the picture, for apps that take one. */
private fun caption(card: ShareCard): String = when (card) {
    is ShareCard.Character -> if (card.soul) "My soul floof is ${card.member.name} #floofs" else "Meet ${card.member.name}, my floof #floofs"
    is ShareCard.Moment -> "${card.text} #floofs"
    is ShareCard.Keepsake -> "${card.memory.told(card.member.name)} #floofs"
    is ShareCard.Achievement -> when (card.win) {
        Win.STREAK -> "${card.value} days with my floofs #floofs"
        Win.LEVEL -> "${card.member.name} reached level ${card.value} #floofs"
        Win.BEST_FRIENDS -> "${card.member.name} & ${card.other?.name} are best friends #floofs"
    }
    is ShareCard.Collection -> "${card.found} of ${card.total} found. I'm @${card.handle} in Floofs #floofs"
}

/**
 * The card, big, as it will look when posted. Story or post, then share it (or keep it).
 * No explanations: the picture is the explanation.
 */
@Composable
fun BoxScope.ShareSheet(card: ShareCard?, onClose: () -> Unit) {
    BackHandler(enabled = card != null, onBack = onClose)
    AnimatedVisibility(card != null, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) {
        var size by remember { mutableStateOf(CardSize.STORY) }
        var shown by remember { mutableStateOf(card) }
        if (card != null) shown = card
        val c = shown ?: return@AnimatedVisibility
        val ctx = LocalContext.current
        val img by produceState<Bitmap?>(null, c, size) {
            value = withContext(Dispatchers.Default) { runCatching { CardPainter(Sharer.fonts(ctx)).paint(c, size) }.getOrNull() }
        }
        var saved by remember(c, size) { mutableStateOf(false) }
        LaunchedEffect(saved) { if (saved) { delay(2200); saved = false } }
        val pop = remember(c) { Animatable(0.92f) }
        LaunchedEffect(c) { pop.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 400f)) }
        Box(
            Modifier.fillMaxSize().background(Color(0xFF15111C).copy(alpha = 0.9f))
                .clickable(remember { MutableInteractionSource() }, null, onClick = onClose)
                .testTag("share-sheet"),
        ) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SizeToggle(size) { size = it }
                    Box(Modifier.weight(1f))
                    CloseButton(onClose)
                }
                // the card itself, as large as the screen allows
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                    // as big as fits both ways, never spilling over the buttons
                    val ratio = size.w.toFloat() / size.h
                    val w = minOf(maxWidth, maxHeight * ratio)
                    Box(
                        Modifier.size(w, w / ratio).scale(pop.value)
                            .clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.06f))
                            .pointerInput(Unit) { detectTapGestures { } },
                        contentAlignment = Alignment.Center,
                    ) {
                        val b = img
                        if (b != null) Image(remember(b) { b.asImageBitmap() }, "Share card", Modifier.fillMaxSize())
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (Sharer.canSave) {
                        RoundAction(if (saved) "✓" else null, "Save", 58.dp) {
                            val b = img ?: return@RoundAction
                            saved = Sharer.save(ctx, b, c.file)
                        }
                    }
                    ToyButton("Share", Modifier.weight(1f).testTag("share-go"), color = Ink.sun, textColor = Ink.onSun, enabled = img != null) {
                        val b = img ?: return@ToyButton
                        runCatching { Sharer.share(ctx, b, c.file, caption(c)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SizeToggle(size: CardSize, onPick: (CardSize) -> Unit) {
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.12f)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (s in CardSize.entries) {
            val on = s == size
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Color.White else Color.Transparent)
                    .clickable { onPick(s) }.padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(s.label, style = Type.small, color = if (on) Color(0xFF2B2235) else Color.White.copy(alpha = 0.8f)) }
        }
    }
}

@Composable
private fun CloseButton(onClose: () -> Unit) {
    Box(
        Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable(onClick = onClose)
            .semantics { contentDescription = "Close" }.testTag("share-close"),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val w = 2.4.dp.toPx()
            drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), w, StrokeCap.Round)
            drawLine(Color.White, Offset(size.width, 0f), Offset(0f, size.height), w, StrokeCap.Round)
        }
    }
}

/** A round button beside the main one: "Save" (a down arrow into a tray), or a tick once it's done. */
@Composable
private fun RoundAction(done: String?, label: String, d: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(d).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).clickable(onClick = onClick)
            .semantics { contentDescription = label }.testTag("share-save"),
        contentAlignment = Alignment.Center,
    ) {
        if (done != null) Text(done, style = Type.h3, color = Color.White)
        else Canvas(Modifier.size(22.dp)) {
            val w = 2.4.dp.toPx()
            val s = size.width
            drawLine(Color.White, Offset(s / 2f, 0f), Offset(s / 2f, s * 0.62f), w, StrokeCap.Round)
            drawLine(Color.White, Offset(s * 0.26f, s * 0.4f), Offset(s / 2f, s * 0.64f), w, StrokeCap.Round)
            drawLine(Color.White, Offset(s * 0.74f, s * 0.4f), Offset(s / 2f, s * 0.64f), w, StrokeCap.Round)
            drawLine(Color.White, Offset(0f, s * 0.95f), Offset(s, s * 0.95f), w, StrokeCap.Round)
        }
    }
}

/** The share mark (three dots, joined), for the small buttons that open a card. */
@Composable
fun ShareGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val s = size.width
        val r = s * 0.15f
        val a = Offset(s * 0.78f, s * 0.2f); val b = Offset(s * 0.22f, s * 0.5f); val c = Offset(s * 0.78f, s * 0.8f)
        drawLine(color, a, b, s * 0.09f); drawLine(color, c, b, s * 0.09f)
        drawCircle(color, r, a); drawCircle(color, r, b); drawCircle(color, r, c)
    }
}

/** A small round share button in the page's own colours. */
@Composable
fun ShareButton(modifier: Modifier = Modifier, d: Dp = 46.dp, onClick: () -> Unit) {
    Box(
        modifier.size(d).themedEdge(CircleShape).clip(if (Themes.current.pillRound) CircleShape else Shapes.r(14)).background(Ink.card)
            .squishy(onClick = onClick).semantics { contentDescription = "Share" }.testTag("share"),
        contentAlignment = Alignment.Center,
    ) { ShareGlyph(Ink.ink) }
}
