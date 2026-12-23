package app.thematic.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.navigation.NavHostController
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.compose.currentBackStackEntryAsState
import app.thematic.core.InstalledApps
import app.thematic.core.Store
import app.thematic.net.Account
import kotlinx.coroutines.delay

val LocalNav = staticCompositionLocalOf<Nav> { error("no nav") }
val LocalApps = staticCompositionLocalOf<MockAppSource> { error("no apps") }

/*
 * Moving between screens. Every move is a plain slide of solid pages: nothing fades, nothing is
 * see-through halfway, and a tab switch is instant. A page caught mid-move (back pressed, a back
 * swipe let go, the app sent away, the widget opening something) can only ever be a little off to
 * one side, never a ghost; and the tab you're on is always simply there.
 */
private const val SLIDE_MS = 260
private val slide = tween<IntOffset>(SLIDE_MS, easing = FastOutSlowInEasing)

/**
 * The way around the app, one move at a time. Opening a page, or going back, while another page is
 * still sliding can leave that slide stuck halfway (a faint, shifted screen that never finishes),
 * so a move asked for mid-slide waits and happens the moment the slide ends. Only the latest one
 * waits: tapping three things during a slide goes to the last of them.
 */
@Stable
/** A wide window (a computer or a big tablet): tabs move to a sidebar and pages sit in a calm column. */
val LocalWide = staticCompositionLocalOf { false }
private val WIDE = 760.dp
/** The pages' width on a wide window (wider on a Mac, where the den frames them). */
private val COLUMN = if (IS_DESKTOP) 800.dp else 640.dp

class Nav(val controller: NavHostController) {
    /** A page is sliding in or out right now. */
    internal var moving by mutableStateOf(false)
    internal var waiting by mutableStateOf<((NavHostController) -> Unit)?>(null)

    fun navigate(route: String, builder: NavOptionsBuilder.() -> Unit = {}) = go { it.navigate(route, builder) }
    // A back that waited may find there's nowhere left to go back to (pressed twice during one
    // slide home): then it does nothing, rather than take away the main screen and leave pages
    // opened later with nothing under them.
    fun popBackStack() = go { if (it.previousBackStackEntry != null) it.popBackStack() }
    fun popBackStack(route: String, inclusive: Boolean) = go { it.popBackStack(route, inclusive) }

    private fun go(step: (NavHostController) -> Unit) {
        if (moving || waiting != null) { waiting = step; return }
        moving = true
        step(controller)
    }
}

@Composable
fun App() {
    val controller = rememberNavController()
    val nav = remember(controller) { Nav(controller) }
    val ctx = LocalContext.current
    val apps = remember { MockAppSource(InstalledApps.get(ctx)) }
    val settings by Store.settings.collectAsState()
    val start = remember { if (Store.settings.value.onboarded) "main" else "onboard" }
    // the home-screen widget can ask for a character's care page
    val route by Store.openRoute.collectAsState()
    LaunchedEffect(route, settings.onboarded) {
        val r = route ?: return@LaunchedEffect
        if (!settings.onboarded) return@LaunchedEffect
        Store.openRoute.value = null
        // the widget's way in, and back from a care page, both land on the Care tab
        if (r == "tab:care" || r.startsWith("care/")) Store.openTab.value = "care"
        if (r == "tab:collect") Store.openTab.value = "collect"
        if (r.startsWith("tab:")) nav.popBackStack("main", inclusive = false)
        else nav.navigate(r) { popUpTo("main"); launchSingleTop = true }
    }
    var sharing by remember { mutableStateOf<app.thematic.share.ShareCard?>(null) }
    var wide by remember { mutableStateOf(false) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    CompositionLocalProvider(LocalNav provides nav, LocalApps provides apps, LocalShare provides { sharing = it }, LocalWide provides wide) {
      Box(Modifier.fillMaxSize().onSizeChanged { wide = with(density) { it.width.toDp() } >= WIDE }) {
        val entry by controller.currentBackStackEntryAsState()
        val route = entry?.destination?.route
        val denTabs = remember { Tabs.all.filter { it.id != "collect" || Account.available } }
        val denTab = when {
            route == null || route == "main" -> Tabs.shown.value
            route.startsWith("pack") || route == "soul" -> "packs"
            route.startsWith("care") -> "care"
            route.startsWith("arena") || route in setOf("pals", "inbox") || route.startsWith("person") || route.startsWith("friend") -> "collect"
            else -> "settings"
        }
        MacDen(
            show = IS_DESKTOP && wide && route != null && route != "onboard" && route != "setup",
            items = denTabs, selId = denTab,
            onSelect = { id -> Store.openTab.value = id; if (route != "main") nav.popBackStack("main", inclusive = false) },
        ) {
        NavHost(
            controller, startDestination = start,
            modifier = Modifier.fillMaxSize().background(Ink.cream),
            enterTransition = { slideInHorizontally(slide) { it } },
            exitTransition = { slideOutHorizontally(slide) { -it / 4 } },
            popEnterTransition = { slideInHorizontally(slide) { -it / 4 } },
            popExitTransition = { slideOutHorizontally(slide) { it } },
        ) {
            composable("onboard") { Page("onboard") { Onboarding(onDone = { nav.navigate("main") { popUpTo("onboard") { inclusive = true } } }) } }
            composable("setup") { Page("setup") { SetupScreen(onDone = { nav.popBackStack() }) } }
            composable("main") { Page("main", full = true) { MainTabs() } }
            composable("pack/{id}") { e -> Page("pack") { PackDetail(e.arguments?.getString("id") ?: "midnight") } }
            composable(
                "care/{id}?mode={mode}",
                arguments = listOf(navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { e ->
                Page("care") { CareDetail(e.arguments?.getString("id") ?: "", e.arguments?.getString("mode")) }
            }
            composable("talk/{id}") { e -> Page("talk", full = true) { TalkScreen(e.arguments?.getString("id") ?: "") } }
            composable("soul") { Page("soul") { SoulQuiz() } }
            composable(
                "arena?friend={friend}",
                arguments = listOf(navArgument("friend") { type = NavType.StringType; nullable = true; defaultValue = null }),
            ) { e -> Page("arena") { ArenaScreen(e.arguments?.getString("friend")) } }
            composable("pals") { Page("pals") { PalsScreen() } }
            composable("inbox") { Page("inbox") { InboxScreen() } }
            composable("insights") { Page("insights") { InsightsScreen() } }
            composable("person/{id}") { e -> Page("person") { PersonScreen(e.arguments?.getString("id") ?: "") } }
            composable("wish") { Page("wish") { WishScreen() } }
            composable("friend/{h}") { e -> Page("friend") { FriendScreen(e.arguments?.getString("h") ?: "") } }
        }
        }
        ShareSheet(sharing) { sharing = null }
        SheetHost()
        HealthDot()
      }
        // A slide is on while two pages are showing. When it ends (or a move turned out to go
        // nowhere), whatever waited goes next. If a slide ever ran on far too long, waiting
        // moves go ahead anyway rather than leave the app unresponsive.
        val visible by controller.visibleEntries.collectAsState()
        LaunchedEffect(visible.size > 1, nav.moving) {
            if (visible.size > 1) {
                nav.moving = true
                delay(1500)
                while (true) { nav.waiting?.let { step -> nav.waiting = null; step(controller) }; delay(500) }
            } else if (nav.moving) { withFrameNanos { }; nav.moving = false }
        }
        LaunchedEffect(nav.moving, nav.waiting) {
            val step = nav.waiting ?: return@LaunchedEffect
            if (nav.moving) return@LaunchedEffect
            nav.waiting = null
            nav.moving = true
            step(controller)
        }
        // back pressed (or a back swipe) mid-slide: it waits its turn like everything else
        BackHandler(enabled = nav.moving || nav.waiting != null) { nav.popBackStack() }
    }
    @Suppress("UNUSED_EXPRESSION") settings
}

/**
 * A dot in the very corner, the page colour give or take a hair, that [app.thematic.core.Health]
 * changes every few seconds and reads back from the screen: how the app knows its picture is
 * still getting through.
 */
@Composable
private fun HealthDot() {
    val base = Ink.cream
    Box(Modifier.size(3.dp).drawBehind {
        val k = app.thematic.core.Health.shade.intValue * app.thematic.core.Health.dotShift / 255f
        drawRect(Color(base.red, base.green, if (base.blue > 0.5f) base.blue - k else base.blue + k))
    })
}

@Composable
private fun MainTabs() {
    var tab by rememberSaveable { mutableStateOf("packs") }
    val wantTab by Store.openTab.collectAsState()
    LaunchedEffect(wantTab) { wantTab?.let { tab = it; Store.openTab.value = null } }
    // collecting needs an account, so its tab is only there when this copy can sign in
    val tabs = remember { Tabs.all.filter { it.id != "collect" || Account.available } }
    // each tab keeps where you were in it (scroll position and so on) while you look at another
    val keep = rememberSaveableStateHolder()
    LaunchedEffect(tab) { Tabs.shown.value = tab }
    Box(Modifier.fillMaxSize()) {
        val screen: @Composable () -> Unit = {
            // straight to the tab: no cross-fade that could ever be caught halfway
            key(tab) {
                keep.SaveableStateProvider(tab) {
                    Page("tab-$tab", full = tab == "world") {
                        when (tab) {
                            "packs" -> Gallery()
                            "squad" -> SquadScreen(onBrowse = { tab = "packs" })
                            "collect" -> CollectScreen()
                            "world" -> WorldScreen()
                            "care" -> CareScreen(onBrowse = { tab = "packs" })
                            "mall" -> MallPage()
                            else -> SettingsScreen()
                        }
                    }
                }
            }
        }
        if (LocalWide.current && IS_DESKTOP) {
            // the Mac's den has the tabs, above the page
            screen()
        } else if (LocalWide.current) {
            Row(Modifier.fillMaxSize()) {
                SideBar(tabs, tab) { tab = it }
                Box(Modifier.weight(1f).fillMaxHeight()) { screen() }
            }
        } else {
            screen()
            TabBar(tabs, tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
        }
    }
}

/** The tabs on a wide window: a quiet column down the left, the open one on a soft pill. */
@Composable
private fun SideBar(items: List<Tabs.Item>, selId: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxHeight()) {
        Column(Modifier.width(208.dp).fillMaxHeight().background(Ink.paper).padding(horizontal = 12.dp, vertical = 22.dp)) {
            Text("Floofs", style = Type.h2, color = Ink.ink, modifier = Modifier.padding(start = 12.dp, bottom = 20.dp))
            for ((id, label, emoji) in items) {
                val on = id == selId
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(Shapes.pill).background(if (on) Ink.sun else Color.Transparent)
                        .squishy { onSelect(id) }.semantics { contentDescription = label }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(emoji, style = Type.body)
                    SpacerW(12.dp)
                    Text(hd(label), style = Type.body, color = if (on) Ink.onSun else Ink.ink, maxLines = 1)
                }
                SpacerH(4.dp)
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(Ink.line))
    }
}

/** Pages that lay themselves out across a Mac's wide window (see Wide.kt). */
private val MAC_WIDE = setOf("tab-packs", "tab-squad", "tab-care", "tab-settings", "tab-mall", "pack", "care")

/** A whole screen, named so the stress tests can find it and check it's solid and in place. */
@Composable
private fun Page(name: String, full: Boolean = false, content: @Composable () -> Unit) {
    // solid: a page sliding over another never shows the one underneath through it
    Box(Modifier.fillMaxSize().background(Ink.cream).testTag(name), contentAlignment = Alignment.TopCenter) {
        // on a wide window a page sits in a calm column; on a phone it's the whole screen, as before;
        // on a Mac the pages with a wide layout of their own (Wide.kt) get the whole width
        if (full || !LocalWide.current || (IS_DESKTOP && name in MAC_WIDE)) content()
        else Box(Modifier.widthIn(max = COLUMN).fillMaxHeight()) { content() }
    }
}

@Composable
private fun TabBar(items: List<Tabs.Item>, selId: String, modifier: Modifier, onSelect: (String) -> Unit) = androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
    val sel = items.indexOfFirst { it.id == selId }.coerceAtLeast(0)
    // the selected tab gets room for its label; the others show just their icon, as wide as the screen allows
    // (seven tabs on a small phone are a little narrower than five on a big one)
    val forLabel = if (items.size > 5) 52f else 56f
    val room = maxWidth.value - 32f - 12f
    val narrow = kotlin.math.min(if (items.size > 5) 48f else 56f, (room - forLabel) / items.size).coerceAtLeast(36f)
    val wide = narrow + forLabel
    val x by animateDpAsState((sel * narrow).dp, spring(dampingRatio = 0.6f, stiffness = 420f), label = "tabx")
    Box(
        Modifier
            .navigationBarsPadding()
            .padding(bottom = 14.dp)
            .themedEdge(Shapes.pill, emphasis = true)
            .clip(Shapes.pill)
            .background(Ink.strong)
            .padding(6.dp),
    ) {
        Box(Modifier.offset(x = x).size(wide.dp, 48.dp).clip(Shapes.pill).background(Ink.sun))
        Row {
            items.forEachIndexed { i, (id, label, emoji) ->
                val w by animateDpAsState((if (i == sel) wide else narrow).dp, spring(dampingRatio = 0.7f, stiffness = 420f), label = "tabw")
                Box(
                    Modifier.width(w).height(48.dp).squishy { onSelect(id) }.semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(emoji, style = Type.body)
                        if (i == sel) {
                            SpacerW(6.dp)
                            Text(hd(label), style = Type.small, color = Ink.onSun, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** The main tabs, by name: other screens ask for one with [Store.openTab]. */
object Tabs {
    data class Item(val id: String, val label: String, val emoji: String)

    /** The tab on show (the Mac's den draws the tabs outside the main screen). */
    val shown = mutableStateOf("packs")
    val all = listOf(
        Item("packs", "Packs", "🎨"),
        Item("squad", "Squad", "🐾"),
        Item("collect", "Collect", "🎁"),
        Item("world", "World", "🏘️"),
        Item("care", "Care", "🍪"),
        Item("mall", "Mall", "🛍️"),
        Item("settings", "Settings", "⚙️"),
    )
}
