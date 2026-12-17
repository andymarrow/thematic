package app.thematic.ui

import android.graphics.RectF
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.InApps
import app.thematic.engine.Mode
import app.thematic.character.Spot
import app.thematic.engine.Surf
import app.thematic.engine.World
import app.thematic.system.Bridge
import kotlin.math.abs

/*
 * The Den (docs/mac/brief-v3.md): on a Mac the app's pages sit on one big sheet, with paper tabs along its top edge
 * and, above them, a strip where the squad lives. The floofs up there are their own copies of the squad, on the same
 * engine as the desktop: they walk the top of the page, hop onto the tabs and the wordmark, and can be tapped,
 * dragged and thrown.
 */

/** The traffic lights' strip: the window's title bar is see-through and the den goes under it. On Windows the title
 *  bar is Windows' own (coloured to match, see [denTop]) and the den starts under it, with the same strip of room
 *  above the wordmark: floofs hopping and floating up there stay whole instead of being cut by the title bar. */
private val TOP = 30.dp

/** The colour at the top of the den, for a Windows title bar painted to match. */
val denTop = androidx.compose.runtime.mutableStateOf(androidx.compose.ui.graphics.Color.Unspecified)
/** The den above the tabs, title bar strip included. */
private val DEN = 136.dp
private val TAB_H = 48.dp
/** An open tab stands this much taller than the others, joined to the page. */
private val LIFT = 7.dp
private val TAB_GAP = 8.dp
private val SIDE = 28.dp
private val SHEET_R = 26.dp
/** The den's floofs, compared with the phone's for the same size setting. */
private const val DEN_SCALE = 1.6f

@Composable
fun MacDen(show: Boolean, items: List<Tabs.Item>, selId: String, onSelect: (String) -> Unit, content: @Composable () -> Unit) {
    // the page slides down to make room for the den the first time it shows (after the welcome)
    val top by animateDpAsState(if (show) DEN + TAB_H else TOP, tween(480, easing = FastOutSlowInEasing))
    val topColor = if (show) Ink.strong else Ink.cream
    androidx.compose.runtime.SideEffect { denTop.value = topColor }
    Box(Modifier.fillMaxSize().background(topColor)) {
        if (show) Den(items, selId, onSelect)
        val enter = remember { Animatable(1f) }
        LaunchedEffect(selId) { enter.snapTo(0f); enter.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
        val r = if (show) SHEET_R else 0.dp
        Box(
            Modifier.padding(top = top).fillMaxSize()
                .clip(RoundedCornerShape(topStart = r, topEnd = r)).background(Ink.cream)
                .graphicsLayer { if (show) translationY = (1f - enter.value) * 12.dp.toPx() },
        ) { content() }
    }
}

@Composable
private fun Den(items: List<Tabs.Item>, selId: String, onSelect: (String) -> Unit) {
    val settings by Store.settings.collectAsState()
    val density = LocalDensity.current
    val rig = remember { DenRig() }
    var word by remember { mutableStateOf(Rect.Zero) }
    val sel = items.indexOfFirst { it.id == selId }
    LaunchedEffect(settings) { rig.apply(settings) }
    LaunchedEffect(word, sel, items.size) { rig.surfaces(word, items.size, sel, density.density) }
    Box(Modifier.fillMaxWidth().height(DEN + TAB_H)) {
        Text(
            hd("floofs"), style = Type.hero.copy(fontSize = 44.sp, lineHeight = 46.sp), color = Ink.onStrong,
            modifier = Modifier.padding(start = SIDE, top = TOP + 14.dp).onGloballyPositioned { word = it.boundsInParent() },
        )
        // the floofs, over the wordmark and under the tabs: walking along the floor they pass behind the tabs
        EngineView(
            rig.engine, Modifier.fillMaxSize(), interactive = true, maxFps = 60, idleFps = 20,
            onSize = { sz -> rig.size(sz.width.toFloat(), sz.height.toFloat(), density.density) },
        )
        Row(Modifier.align(Alignment.TopEnd).padding(top = TOP + 18.dp, end = SIDE), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DenButton("🍪", "Snack time") { rig.engine.feedAll(); Bridge.feedAll() }
            DenButton("👋", "Call them over") { rig.engine.getTogether(); Bridge.poke { it.engine.getTogether() } }
        }
        // the tabs run the whole width: their tops are the den's floor
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = SIDE).height(TAB_H),
            horizontalArrangement = Arrangement.spacedBy(TAB_GAP), verticalAlignment = Alignment.Bottom,
        ) {
            items.forEachIndexed { i, item ->
                DenTab(item, i == sel, tabColor(item.id, i), Modifier.weight(1f)) { onSelect(item.id); rig.cheer(i, density.density) }
            }
        }
    }
}

/** Each tab its own flat colour from the look; the open one is the page's own colour. */
private fun tabColor(id: String, i: Int): Color = when (id) {
    "packs" -> Ink.sun
    "squad" -> Ink.peach
    "collect" -> Ink.lilac
    "world" -> Ink.mint
    "care" -> Ink.sky
    "mall" -> Ink.berry.copy(alpha = 1f)
    "settings" -> Ink.paper
    else -> when (i % 5) { 0 -> Ink.sun; 1 -> Ink.peach; 2 -> Ink.lilac; 3 -> Ink.mint; else -> Ink.sky }
}

private fun inkOn(c: Color): Color = if (c.luminance() > 0.45f) Color(0xFF1C1724) else Color.White

@Composable
private fun DenTab(item: Tabs.Item, on: Boolean, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val h by animateDpAsState(
        when { on -> TAB_H; hovered -> TAB_H - LIFT + 4.dp; else -> TAB_H - LIFT },
        spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow),
    )
    val bg = if (on) Ink.cream else color
    val shape = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
    var m = modifier.height(h).clip(shape).background(bg)
    if (Ink.hard && !on) m = m.border(2.dp, Ink.line, shape)
    androidx.compose.foundation.layout.BoxWithConstraints(
        m.hoverable(hover).pointerHoverIcon(PointerIcon.Hand).squishy(onClick = onClick)
            .semantics { contentDescription = item.label },
        contentAlignment = Alignment.CenterStart,
    ) {
        // a narrow window: the whole name, without its emoji, rather than a cut-off one
        val narrow = maxWidth < 122.dp
        val small = maxWidth < 92.dp
        Row(Modifier.padding(horizontal = if (narrow) 10.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!narrow) Text(item.emoji, style = Type.body)
            Text(
                hd(item.label), style = Type.body.copy(fontSize = if (small) 13.sp else 15.sp), color = if (on) Ink.ink else inkOn(color),
                maxLines = 1, overflow = TextOverflow.Clip, modifier = Modifier.padding(start = if (narrow) 0.dp else 8.dp),
            )
        }
    }
}

@Composable
private fun DenButton(emoji: String, label: String, onClick: () -> Unit) {
    val hover = remember { MutableInteractionSource() }
    val hovered by hover.collectIsHoveredAsState()
    val lift by animateDpAsState(if (hovered) (-2).dp else 0.dp, spring(dampingRatio = 0.5f))
    Row(
        Modifier.offset(y = lift).clip(Shapes.pill).background(if (hovered) Ink.onStrong.copy(alpha = 0.16f) else Ink.onStrong.copy(alpha = 0.1f))
            .hoverable(hover).pointerHoverIcon(PointerIcon.Hand).squishy(onClick = onClick)
            .semantics { contentDescription = label }.padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(emoji, style = Type.body)
        Text(label, style = Type.small, color = Ink.onStrong, modifier = Modifier.padding(start = 8.dp))
    }
}

/** The den's own little world: its floor is the top of the page, its shelves the tabs and the wordmark. */
private class DenRig {
    val world = World()
    val engine = Engine(world, object : Engine.AppInfoSource {
        override fun icon(pkg: String): android.graphics.Bitmap? = null
        override fun label(pkg: String): String? = pkg
    })
    private var squad: List<app.thematic.core.SquadSlot>? = null
    private var scale = 1f
    private var word = Rect.Zero
    private var tabs = 0
    private var sel = -1

    init {
        engine.config = Engine.Config(scale = DEN_SCALE, inApps = InApps.FOLLOW, atHome = AtHome.SPOTS, roomy = true)
    }

    fun apply(s: app.thematic.core.Settings) {
        scale = DEN_SCALE * s.scale
        engine.config = s.engineConfig().copy(scale = scale, inApps = InApps.FOLLOW, atHome = AtHome.SPOTS, roomy = true)
        if (squad != s.squad || engine.pets.isEmpty()) {
            squad = s.squad
            engine.setSizes(s.squad.associate { it.memberId to it.size })
            // up here everyone roams: there is no battery or clock in the den
            engine.setSquad(s.squad.mapNotNull { sl -> sl.member?.let { it to Spot.ROAM } })
        }
        world.version++
    }

    fun size(w: Float, h: Float, density: Float) {
        world.width = w; world.height = h; world.dp = density
        // the floor is the tops of the tabs (the open one stands taller: a step up)
        world.statusBarH = 0f; world.navBarH = (TAB_H.value - LIFT.value) * density; world.cutout = null
        world.statusAnchors = emptyList(); world.statusExtras = emptyList(); world.appIcons = emptyList()
        world.onHomeScreen = true; world.knowsForeground = false; world.hideAll = false; world.landscape = false
        // Windows: the den starts under Windows' own title bar, painted the same colour, so there's no edge up there
        // to hang from (a floof would hang from nothing, paws cut off): they keep to the tabs and the wordmark
        world.trayBelow = IS_WINDOWS
        world.version++
        shelves(density)
    }

    fun surfaces(word: Rect, tabs: Int, sel: Int, density: Float) {
        this.word = word; this.tabs = tabs; this.sel = sel
        shelves(density)
    }

    /** Where a tab is, in the den's pixels (the tabs share the width between the side margins). */
    private fun tabRect(i: Int, d: Float): RectF {
        val n = tabs.coerceAtLeast(1)
        val w = (world.width - 2f * SIDE.value * d - (n - 1) * TAB_GAP.value * d) / n
        val l = SIDE.value * d + i * (w + TAB_GAP.value * d)
        val h = if (i == sel) TAB_H.value else TAB_H.value - LIFT.value
        val bottom = (DEN.value + TAB_H.value) * d
        return RectF(l, bottom - h * d, l + w, bottom)
    }

    private fun shelves(d: Float) {
        if (world.width <= 0f) return
        val out = ArrayList<Anchor>()
        // the open tab is a step up from the floor
        if (sel in 0 until tabs) out += Anchor("tab:$sel", AnchorKind.APP_ICON, tabRect(sel, d), pkg = "tab", label = "tab")
        if (word.width > 0f) {
            // the wordmark's letters, a little in from its ends
            out += Anchor("word", AnchorKind.APP_ICON, RectF(word.left + 6f * d, word.top + 10f * d, word.right - 6f * d, word.bottom), pkg = "word", label = "floofs")
        }
        engine.setShelves(out, 1f / 60f)
        world.version++
    }

    /** A tab was clicked: the floof nearest to it hops up onto it and cheers. */
    fun cheer(i: Int, d: Float) {
        sel = i; shelves(d)
        val r = tabRect(i, d)
        val p = engine.pets.filter { (it.mode == Mode.PERCH || it.mode == Mode.WALK) && it.vis > 0.9f }
            .minByOrNull { abs(it.x - r.centerX()) } ?: return
        p.landSurf = Surf.SHELF; p.landId = "tab:$i"
        engine.jumpTo(p, r.centerX(), r.top, spin = false, pre = 0.1f)
        engine.perform(p, Act.CELEBRATE, 1.4f)
    }
}
