package app.thematic.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import app.thematic.R
import app.thematic.engine.Engine
import kotlin.math.hypot
import kotlinx.coroutines.flow.collectLatest

/** Press-to-squish: everything tappable in the app feels like a soft toy. */
fun Modifier.squishy(enabled: Boolean = true, onClick: () -> Unit): Modifier = this.then(
    Modifier.composedSquishy(enabled, onClick),
)

private fun Modifier.composedSquishy(enabled: Boolean, onClick: () -> Unit): Modifier =
    composed {
        val src = remember { MutableInteractionSource() }
        val squish = remember { Animatable(1f) }
        LaunchedEffect(src) {
            src.interactions.collectLatest { i ->
                when (i) {
                    is PressInteraction.Press -> squish.animateTo(0.93f, spring(dampingRatio = 1f, stiffness = 900f))
                    // let go on it: springs back with a little bounce
                    is PressInteraction.Release -> squish.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
                    // the finger went on to scroll the page: straight back, no wobble while the page moves
                    is PressInteraction.Cancel -> squish.animateTo(1f, spring(dampingRatio = 1f, stiffness = 1400f))
                }
            }
        }
        val haptic = LocalHapticFeedback.current
        this
            .graphicsLayer { scaleX = squish.value; scaleY = squish.value }
            .clickable(interactionSource = src, indication = null, enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
    }

/**
 * The edge every theme gives its surfaces: Paper gets a hard ink outline with an offset block shadow,
 * Arcade a thin HUD glow line, the others nothing. Put it before clip()/background().
 */
fun Modifier.themedEdge(shape: Shape, emphasis: Boolean = false): Modifier = composed {
    when {
        Ink.hard -> this
            .drawBehind {
                val o = (if (emphasis) 5 else 3).dp.toPx()
                val outline = shape.createOutline(size, layoutDirection, this)
                // only the part that sticks out: a see-through card colour must not turn dark over its own shadow
                clipPath(Path().apply { addOutline(outline) }, ClipOp.Difference) {
                    translate(o, o) { drawOutline(outline, Ink.line) }
                }
            }
            .border(2.dp, Ink.line, shape)
        Ink.dark && Themes.current.id == "arcade" -> this.border(1.dp, Ink.accent.copy(alpha = if (emphasis) 0.55f else 0.22f), shape)
        else -> this
    }
}

/** Chunky "toy" button with a solid drop edge that squishes down on press. */
@Composable
fun ToyButton(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Ink.accent,
    textColor: Color = if (color == Ink.accent) Ink.onAccent else Color.White,
    height: Dp = 58.dp,
    leading: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val depth = if (Ink.hard) 5f else 5f
    val drop by animateFloatAsState(if (pressed) 1f else depth, spring(dampingRatio = 0.5f, stiffness = 700f), label = "drop")
    val haptic = LocalHapticFeedback.current
    val base = if (enabled) color else Ink.faint
    // Paper: a hard ink block under the button. Others: a darker shade of the button.
    val edge = if (Ink.hard) Ink.line else lerp(base, Color.Black, if (Ink.dark) 0.45f else 0.22f)
    val shape = Shapes.pill
    Box(
        modifier
            .height(height + 5.dp)
            .clickable(src, null, enabled = enabled) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onClick() },
    ) {
        Box(
            Modifier.matchParentSize().padding(top = 5.dp, start = if (Ink.hard) 4.dp else 0.dp).clip(shape).background(edge),
        )
        var face = Modifier
            .fillMaxWidth()
            .height(height)
            .offset(y = (5f - drop).dp)
        if (Ink.hard) face = face.border(2.dp, Ink.line, shape)
        Box(
            face.clip(shape).background(base),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { Text(leading, style = Type.button); Spacer(Modifier.width(8.dp)) }
                Text(hd(text), style = Type.button, color = textColor)
            }
        }
    }
}

@Composable
fun Tag(text: String, bg: Color, fg: Color = if (bg == Ink.sun) Ink.onSun else Ink.onPack, modifier: Modifier = Modifier) {
    Box(modifier.clip(Shapes.pill).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        // a tag never breaks a word in half: it stays on one line and the text beside it wraps instead
        Text(text, style = Type.tiny, color = fg, maxLines = 1, softWrap = false)
    }
}

@Composable
fun Chip(text: String, selected: Boolean, color: Color = Ink.strong, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val onSel = when (color) { Ink.strong -> Ink.onStrong; Ink.accent -> Ink.onAccent; Ink.sun -> Ink.onSun; else -> if (color.luminance() > 0.45f) Color(0xFF1C1726) else Color.White }
    val bg by androidx.compose.animation.animateColorAsState(if (selected) color else Ink.card, label = "chipbg")
    val fg by androidx.compose.animation.animateColorAsState(if (selected) onSel else Ink.ink, label = "chipfg")
    Box(
        modifier
            .squishy(onClick = onClick)
            .clip(Shapes.pill)
            .background(bg)
            .border(if (Ink.hard) 2.dp else 1.5.dp, if (selected && !Ink.hard) color else Ink.line, Shapes.pill)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(text, style = Type.small, color = fg) }
}

/** A springy on/off switch shaped like a pill with a face. */
@Composable
fun Toggle(on: Boolean, color: Color = Ink.mint, interactive: Boolean = true, onChange: (Boolean) -> Unit) {
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = 500f), label = "tog")
    Box(
        Modifier
            .size(52.dp, 32.dp)
            .then(if (Ink.hard) Modifier.border(2.dp, Ink.line, Shapes.pill) else Modifier)
            .clip(Shapes.pill)
            .background(lerp(if (Ink.hard) Ink.cream else Ink.line, color, x))
            .then(if (interactive) Modifier.clickable(role = androidx.compose.ui.semantics.Role.Switch) { onChange(!on) } else Modifier)
            .padding(4.dp),
    ) {
        Box(
            Modifier
                .offset(x = (20 * x).dp)
                .size(24.dp)
                .scale(1f + 0.08f * kotlin.math.sin(x * Math.PI.toFloat()))
                .clip(if (Themes.current.pillRound) CircleShape else Shapes.pill)
                .background(if (Ink.dark && x < 0.5f) Ink.soft else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (on) "ᵔᴥᵔ" else "-_-", style = TextStyle(fontSize = androidx.compose.ui.unit.TextUnit(7f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Ink.ink, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, sub: String? = null) {
    androidx.compose.foundation.layout.Column(modifier) {
        Text(hd(text), style = Type.h2, color = Ink.ink)
        if (sub != null) Text(sub, style = Type.small, color = Ink.soft)
    }
}

/**
 * Runs an [Engine] at the display's frame rate and draws it. Characters can be
 * tapped, double-tapped, picked up and flung, exactly like on the real phone.
 */
@Composable
fun EngineView(
    engine: Engine,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    holdToPick: Boolean = false,
    running: Boolean = true,
    maxFps: Int = 30,
    idleFps: Int = 15,
    /**
     * One of many little scenes in a list: it holds still (drawn once, costing nothing) and comes alive
     * when it's touched or when its turn comes round ([Spotlight]). A page of cards that all moved at
     * once was most of what made the app slow and the phone warm.
     */
    rest: Boolean = false,
    onSize: (IntSize) -> Unit = {},
    background: DrawScope.() -> Unit = {},
    foreground: DrawScope.() -> Unit = {},
) {
    val ctx = LocalContext.current
    val root = androidx.compose.ui.platform.LocalView.current
    val tick = remember { mutableLongStateOf(0L) }
    // resting scenes: touches (counted), and its place in the turns
    val touches = remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val turn = if (rest) remember { Spotlight.join() } else 0
    if (rest) {
        androidx.compose.runtime.DisposableEffect(turn) { onDispose { Spotlight.leave(turn) } }
        LaunchedEffect(turn) { Spotlight.take(turn) }
    }
    LaunchedEffect(engine) {
        engine.setTypeface(ResourcesCompat.getFont(ctx, R.font.fredoka_semibold))
    }
    LaunchedEffect(engine, running, maxFps, idleFps, rest) {
        if (!running) return@LaunchedEffect
        if (rest) {
            // once laid out: let everyone arrive and settle, then show that one still picture
            withFrameNanos { }
            repeat(SETTLE_STEPS) { engine.step(1f / 30f) }
            tick.longValue++
        }
        // Every preview on screen moves on the same frames: the rate snaps to 60, 30 or 15 and a step
        // happens when the frame time crosses into a new slot of that rate. All views see the same frame
        // time, so a page of cards redraws together a few times a second instead of a little bit on
        // every frame (which some phones show as flicker between old frames), and costs less.
        var last = 0L
        var lastSlot = Long.MIN_VALUE
        var lit = false
        // times here are the frames' own clock (ms), so a scene and its turns agree with the animation
        var now = 0L
        var turnOver = -LONG_AGO
        var touchedAt = -LONG_AGO
        var seenTouches = touches.intValue
        var pause = 0L
        while (true) {
            // drawn without the graphics card's help, every frame costs the whole window: wait for the next step
            // rather than asking for every frame in between
            if (pause > 0L) { PreviewClock.awaitBeat(); pause = 0L }
            if (rest) {
                if (touches.intValue != seenTouches) { seenTouches = touches.intValue; touchedAt = now }
                val mine = Spotlight.lit.intValue == turn
                val held = engine.pets.any { it.mode == app.thematic.engine.Mode.DRAG }
                if (mine && !lit) Spotlight.perform(engine)
                if (lit && !mine) turnOver = now
                lit = mine
                // a turn or a touch wakes it; it rests again once whatever it started has finished
                // (or a moment after its turn, for a scene that never stops, like a move being shown)
                val done = !engine.isBusy() || now - maxOf(turnOver, touchedAt + AWAKE_MS) > FINISH_MS
                if (!mine && !held && now - touchedAt > AWAKE_MS && done) {
                    last = 0L
                    val t0 = touches.intValue
                    androidx.compose.runtime.snapshotFlow { (Spotlight.lit.intValue == turn) to touches.intValue }
                        .first { (yours, n) -> yours || n != t0 }
                    // a touch counts from the frame it wakes on
                    if (touches.intValue != t0) { seenTouches = touches.intValue; touchedAt = LONG_AGO * 4 }
                    continue
                }
            }
            withFrameNanos { n ->
                now = n / 1_000_000L
                if (touchedAt == LONG_AGO * 4) touchedAt = now
                if (last == 0L) last = n - 16_666_667L
                PreviewClock.frame(n)
                val dragging = engine.pets.any { it.mode == app.thematic.engine.Mode.DRAG }
                // carried in a finger: this one keeps up with it; the rest go at the shared, capped beat
                // (drawn on the processor, at most 15 steps a second: each costs the whole window)
                val fps = if (dragging) 60 else PreviewClock.rate(n, if (engine.isBusy()) maxFps else minOf(maxFps, idleFps))
                    .let { if (PreviewClock.spare) minOf(it, 15) else it }
                val slot = PreviewClock.slot(n, fps)
                // (every scene waits for the same next beat, so the window draws them all in one frame)
                if (PreviewClock.spare && !dragging) pause = 1L
                if (slot != lastSlot) {
                    lastSlot = slot
                    engine.step(((n - last) / 1e9f).coerceIn(0f, 0.25f))
                    last = n
                    tick.longValue = n
                    // repaint the whole screen on the beat, not just this little box: some phones fill
                    // the parts of the screen that weren't repainted with old frames, and a calm scene
                    // next to a busy one would flick between old poses
                    if (PreviewClock.firstThisFrame(n)) root.invalidate()
                }
            }
        }
    }
    val haptic = LocalHapticFeedback.current
    var m = modifier.onSizeChanged(onSize)
    if (interactive) m = m.pointerInput(engine) {
        var lastTap = 0L
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (rest) touches.intValue++
            val pet = engine.petAt(down.position.x, down.position.y) ?: return@awaitEachGesture
            down.consume()
            val start = down.position
            var pickAt = start
            // What the finger does first decides. Lifts: a poke. Moves: the character is carried
            // along, straight away. Where the scenes are little cards in a long list (holdToPick),
            // a move is the list scrolling instead, and a character is picked up by staying put on
            // it for a moment (like moving an app icon on a home screen).
            val first = withTimeoutOrNull(if (holdToPick) HOLD_TO_PICK_MS else Long.MAX_VALUE) {
                var r = SCROLLED
                while (true) {
                    val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    if (!ch.pressed) { r = LIFTED; break }
                    if (ch.isConsumed) break
                    if (hypot(ch.position.x - start.x, ch.position.y - start.y) > viewConfiguration.touchSlop) {
                        if (holdToPick) break
                        ch.consume(); pickAt = ch.position; r = MOVED; break
                    }
                    if (!holdToPick) ch.consume()
                }
                r
            } ?: HELD
            when (first) {
                SCROLLED -> return@awaitEachGesture
                LIFTED -> {
                    val now = System.currentTimeMillis()
                    if (now - lastTap < 320) { engine.doubleTap(pet); lastTap = 0L } else { engine.tap(pet); lastTap = now }
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                else -> {
                    engine.pickUp(pet, pickAt.x, pickAt.y)
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, start)
                    var let = false
                    try {
                        while (true) {
                            val ch = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            vt.addPosition(ch.uptimeMillis, ch.position)
                            if (!ch.pressed) break
                            engine.dragTo(pet, ch.position.x, ch.position.y)
                            ch.consume() // held: the page stays put while you carry them
                        }
                        val v = vt.calculateVelocity()
                        engine.release(pet, v.x, v.y)
                        let = true
                    } finally {
                        // the touch was taken away (a call, the screen going off): never leave them hanging in the air
                        if (!let) engine.release(pet, 0f, 0f)
                    }
                }
            }
        }
    }
    // its own layer, clipped: a redraw touches only this rectangle and nothing is painted outside it
    val held = remember { Held() }
    Canvas(m.graphicsLayer { clip = true }) {
        val t = tick.longValue // redraw every step
        if (PreviewClock.spare && size.width >= 1f && size.height >= 1f) {
            // drawn on the processor, the whole window is drawn again for every frame: the scene is drawn once per
            // step into a picture of its own, and the frames in between only copy that
            val w = size.width.toInt(); val h = size.height.toInt()
            var b = held.picture
            if (b == null || b.width != w || b.height != h) { b = androidx.compose.ui.graphics.ImageBitmap(w, h); held.picture = b; held.tick = Long.MIN_VALUE }
            if (held.tick != t || held.background !== background || held.foreground !== foreground) {
                held.tick = t; held.background = background; held.foreground = foreground
                val c = androidx.compose.ui.graphics.Canvas(b)
                c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), androidx.compose.ui.graphics.Paint().apply { blendMode = androidx.compose.ui.graphics.BlendMode.Clear })
                androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(this, layoutDirection, c, size) {
                    background()
                    drawIntoCanvas { engine.draw(it.asAndroid()) }
                    foreground()
                }
            }
            drawImage(b)
        } else {
            background()
            drawIntoCanvas { engine.draw(it.asAndroid()) }
            foreground()
        }
    }
}

/** A scene's last picture (see [PreviewClock.spare]) and what it was drawn from. */
private class Held {
    var picture: androidx.compose.ui.graphics.ImageBitmap? = null
    var tick = Long.MIN_VALUE
    var background: (DrawScope.() -> Unit)? = null
    var foreground: (DrawScope.() -> Unit)? = null
}

private const val HOLD_TO_PICK_MS = 250L
/** A resting scene stays awake this long after the last touch. */
private const val AWAKE_MS = 5_000L
/** A time far enough back to count as "never" without the sums running over. */
private const val LONG_AGO = 1_000_000_000L
/** After its turn, a resting scene gets this long to finish what it was doing. */
private const val FINISH_MS = 2_500L
/** Steps (at 30 a second) for a resting scene's characters to arrive and settle before its still picture. */
private const val SETTLE_STEPS = 45

/**
 * Takes turns among the resting scenes on screen: one at a time comes alive for a few seconds and
 * does something small (a wave, a stretch, a giggle), then the next. The page never looks frozen,
 * and it costs one little scene instead of a dozen.
 */
object Spotlight {
    internal const val TURN_MS = 4_500L
    private const val FIRST_MS = 1_200L
    private var next = 1
    private val order = ArrayList<Int>()
    /** Whose turn it is (0: nobody's yet). */
    val lit = androidx.compose.runtime.mutableIntStateOf(0)
    /** Changes when scenes come and go while it's nobody's turn, so the first one in line can start. */
    private val lineup = androidx.compose.runtime.mutableIntStateOf(0)

    fun join(): Int {
        val id = next++
        order += id
        if (lit.intValue == 0) lineup.intValue++
        return id
    }

    fun leave(id: Int) {
        order.remove(id)
        when {
            order.isEmpty() -> lit.intValue = 0
            lit.intValue == id -> lit.intValue = order[0]
            lit.intValue == 0 -> lineup.intValue++
        }
    }

    /** Each resting scene runs this: it times its own turn, and the first in line starts the round. */
    suspend fun take(id: Int) {
        androidx.compose.runtime.snapshotFlow { lit.intValue.let { if (it == 0) -lineup.intValue else it } }.collectLatest { cur ->
            if (cur == id) { kotlinx.coroutines.delay(TURN_MS); pass(id) }
            else if (cur <= 0 && order.firstOrNull() == id) { kotlinx.coroutines.delay(FIRST_MS); if (lit.intValue == 0) lit.intValue = id }
        }
    }

    private fun pass(from: Int) {
        if (lit.intValue != from || order.isEmpty()) return
        val i = order.indexOf(from)
        lit.intValue = order[(i + 1) % order.size]
    }

    /** Something small and cute for its turn. */
    fun perform(engine: Engine) {
        if (engine.demo != null) return // showing a move already: that is its turn
        val p = engine.pets.filter { it.mode == app.thematic.engine.Mode.PERCH && it.vis > 0.9f }.randomOrNull() ?: return
        val a = listOf(app.thematic.engine.Act.WAVE, app.thematic.engine.Act.STRETCH, app.thematic.engine.Act.GIGGLE, app.thematic.engine.Act.YAWN).random()
        p.setAct(a, 1.8f)
    }
}
private const val SCROLLED = 0
private const val LIFTED = 1
private const val HELD = 2
private const val MOVED = 3

/** A plain on/off switch, drawn: says "this got switched off" without any mascot. */
@Composable
fun SwitchGlyph(on: Boolean, modifier: Modifier = Modifier) {
    val track = if (on) Ink.mint else Ink.faint
    val ink = Ink.ink
    androidx.compose.foundation.Canvas(modifier) {
        val h = size.height; val w = size.width
        val r = androidx.compose.ui.geometry.CornerRadius(h / 2f)
        drawRoundRect(track.copy(alpha = if (on) 1f else 0.55f), cornerRadius = r)
        drawRoundRect(ink, cornerRadius = r, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
        val k = h / 2f - 4.dp.toPx()
        val cx = if (on) w - h / 2f else h / 2f
        drawCircle(Color.White, k, androidx.compose.ui.geometry.Offset(cx, h / 2f))
        drawCircle(ink, k, androidx.compose.ui.geometry.Offset(cx, h / 2f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
    }
}

/**
 * The shared beat of every in-app preview (see [EngineView]). Every scene on screen moves on the
 * same frames at the same rate: the fastest any of them asked for in the last half second. A calm
 * scene next to a busy one is drawn on every beat too, so no part of the screen is ever left out
 * of a repaint while the rest moves.
 */
object PreviewClock {
    /**
     * A computer drawing its windows without the graphics card's help (many virtual machines, older laptops): the
     * little scenes ask for a frame only when they step, not on every frame in between.
     */
    @Volatile var spare = false

    private val beats = kotlinx.coroutines.flow.MutableStateFlow(0L)
    private var ticker: kotlinx.coroutines.Job? = null
    @Volatile private var tickedAt = 0L

    /**
     * Waits for the next shared beat (15 a second): every scene waiting wakes on the same one, so the window draws
     * them all in one frame.
     */
    suspend fun awaitBeat() {
        val seen = beats.value
        // (the beat runs on the scenes' own thread, while any scene waits for it; one that stopped, with the
        // window it started from, is replaced)
        if (ticker?.isActive != true || System.nanoTime() - tickedAt > 500_000_000L) {
            ticker?.cancel()
            tickedAt = System.nanoTime()
            ticker = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.currentCoroutineContext().minusKey(kotlinx.coroutines.Job)).launch {
                var quiet = 0
                while (quiet < 30) {
                    delay(66L)
                    tickedAt = System.nanoTime()
                    if (beats.subscriptionCount.value == 0) quiet++ else quiet = 0
                    beats.value = beats.value + 1
                }
            }
        }
        beats.first { it != seen }
    }

    /** 60, 30 or 15: rates that divide each other, so slower views step on frames the faster ones use. */
    fun snap(fps: Int) = when { fps >= 45 -> 60; fps >= 20 -> 30; else -> 15 }
    /** Which beat a frame falls in; slots of every rate are whole multiples of one 60 Hz beat. */
    fun slot(frameNanos: Long, fps: Int) = frameNanos / (16_666_667L * (60 / snap(fps)))

    private var fast = 15
    private var fastUntil = Long.MIN_VALUE
    private var lastFrame = Long.MIN_VALUE

    /**
     * The most any preview steps at: 30 (only a character being carried goes at 60), and 15 while the
     * phone is falling behind. A phone that can't keep up starts holding frames back and, on some
     * phones, shows old frames again (screens and characters flicking back and forth); doing less
     * the moment frames come late keeps it from ever getting there.
     */
    val cap get() = if (idle) 15 else busy
    private var busy = 30
    private var seen = Long.MIN_VALUE
    private var vsync = 16_666_667L
    private var windowStart = Long.MIN_VALUE
    private var frames = 0
    private var late = 0
    private var calmSince = Long.MIN_VALUE

    // Nobody has touched the screen for a while: everything goes at the slow beat, which is half the
    // drawing for a phone left lying open. The first touch brings the full rate straight back.
    private const val IDLE_NANOS = 45_000_000_000L
    @Volatile private var touched = true
    private var lastTouch = Long.MIN_VALUE
    private var idle = false
    fun touch() { touched = true }

    /** Every view calls this on every frame; only the first call in a frame counts. */
    fun frame(frameNanos: Long) {
        if (frameNanos == seen) return
        if (touched || lastTouch == Long.MIN_VALUE) { touched = false; lastTouch = frameNanos }
        idle = frameNanos - lastTouch > IDLE_NANOS
        val d = frameNanos - seen
        seen = frameNanos
        if (d <= 0 || d > 500_000_000L) { windowStart = frameNanos; frames = 0; late = 0; return } // a pause, not a slow frame
        if (d < vsync * 3 / 2 && d > 4_000_000L) vsync = (vsync * 7 + d) / 8
        frames++
        if (d > vsync * 9 / 4) late++
        if (frameNanos - windowStart < 1_500_000_000L) return
        // judged every second and a half
        val bad = late * 100 > frames * 12
        if (bad) { busy = 15; calmSince = Long.MIN_VALUE }
        else if (late * 100 <= frames * 3) {
            if (calmSince == Long.MIN_VALUE) calmSince = frameNanos
            if (busy < 30 && frameNanos - calmSince > 5_000_000_000L) busy = 30
        } else calmSince = Long.MIN_VALUE
        windowStart = frameNanos; frames = 0; late = 0
    }

    /** The rate everyone uses this frame, given what this view would like. */
    fun rate(frameNanos: Long, want: Int): Int {
        val w = snap(minOf(want, cap))
        if (frameNanos > fastUntil) fast = w
        if (w >= fast) { fast = w; fastUntil = frameNanos + 500_000_000L }
        return fast
    }

    /** True for the first view to step in a frame (one full repaint per beat is enough). */
    fun firstThisFrame(frameNanos: Long): Boolean {
        if (frameNanos == lastFrame) return false
        lastFrame = frameNanos
        return true
    }

    internal fun reset() {
        fast = 15; fastUntil = Long.MIN_VALUE; lastFrame = Long.MIN_VALUE
        busy = 30; touched = true; lastTouch = Long.MIN_VALUE; idle = false; seen = Long.MIN_VALUE; vsync = 16_666_667L; windowStart = Long.MIN_VALUE; frames = 0; late = 0; calmSince = Long.MIN_VALUE
    }
}

/** One-shot confetti burst drawn in Compose (used by "Wear this pack"). */
@Composable
fun ConfettiBurst(key: Any?, modifier: Modifier = Modifier) {
    val prog = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key == null) return@LaunchedEffect
        prog.snapTo(0f)
        prog.animateTo(1f, androidx.compose.animation.core.tween(1600, easing = androidx.compose.animation.core.LinearEasing))
    }
    val pieces = remember {
        List(70) {
            val a = (Math.random() * Math.PI * 2).toFloat()
            val sp = 0.35f + Math.random().toFloat() * 0.75f
            floatArrayOf(kotlin.math.cos(a) * sp, kotlin.math.sin(a) * sp - 0.55f, (Math.random() * 360).toFloat(), (Math.random() * 5).toFloat())
        }
    }
    val colors = listOf(Ink.berry, Ink.sun, Ink.mint, Ink.sky, Ink.lilac, Ink.peach)
    Canvas(modifier) {
        val p = prog.value
        if (p >= 1f) return@Canvas
        val c = Offset(size.width / 2f, size.height * 0.55f)
        val r = size.minDimension * 0.9f
        pieces.forEachIndexed { i, f ->
            val x = c.x + f[0] * r * p
            val y = c.y + (f[1] * p + 1.1f * p * p) * r
            val col = colors[i % colors.size].copy(alpha = (1f - p * p).coerceIn(0f, 1f))
            val rot = f[2] + p * 720f * (if (i % 2 == 0) 1 else -1)
            drawIntoCanvas { cv ->
                cv.save(); cv.translate(x, y); cv.rotate(rot)
                cv.asAndroid().drawRect(-9f, -5f, 9f, 5f, android.graphics.Paint().apply { color = android.graphics.Color.argb((col.alpha * 255).toInt(), (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()) })
                cv.restore()
            }
        }
    }
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun SpacerH(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun SpacerW(w: Dp) = Spacer(Modifier.width(w))

val Rows = Arrangement.spacedBy(8.dp)

/**
 * Little scenes clip to their own box, so a box needs this much room above the line the characters
 * stand on, as a share of their size: the tallest of them, in the tallest hat, arms up (HeadroomTest).
 */
object Headroom {
    const val RATIO = 1.6f
    /** The room to leave above the floor line for characters [sizeDp] big. */
    fun above(sizeDp: Float) = sizeDp * RATIO
}

/**
 * The whole row flips the switch, not just the little switch (it's only 32dp tall: easy to miss with a
 * thumb). Use with Toggle(interactive = false) inside the row.
 */
fun Modifier.togglesWith(on: Boolean, onChange: (Boolean) -> Unit): Modifier =
    this.toggleable(value = on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
