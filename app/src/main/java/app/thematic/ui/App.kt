package app.thematic.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.thematic.core.InstalledApps
import app.thematic.core.Store

val LocalNav = staticCompositionLocalOf<NavHostController> { error("no nav") }
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalApps = staticCompositionLocalOf<MockAppSource> { error("no apps") }

@Composable
fun App() {
    val nav = rememberNavController()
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
        // back from a care page lands on the Care tab
        Store.openTab.value = 3
        if (r.startsWith("tab:")) nav.popBackStack("main", inclusive = false)
        else nav.navigate(r) { popUpTo("main"); launchSingleTop = true }
    }
    CompositionLocalProvider(LocalNav provides nav, LocalApps provides apps) {
        SharedTransitionLayout(Modifier.fillMaxSize().background(Ink.cream)) {
            CompositionLocalProvider(LocalShared provides this) {
                NavHost(
                    nav, startDestination = start,
                    enterTransition = { fadeIn() + slideInHorizontally { it / 6 } },
                    exitTransition = { fadeOut() },
                    popEnterTransition = { fadeIn() },
                    popExitTransition = { fadeOut() + slideOutHorizontally { it / 6 } },
                ) {
                    composable("onboard") { Onboarding(onDone = { nav.navigate("main") { popUpTo("onboard") { inclusive = true } } }) }
                    composable("setup") { SetupScreen(onDone = { nav.popBackStack() }) }
                    composable("main") { MainTabs(this) }
                    composable("pack/{id}") { e ->
                        PackDetail(e.arguments?.getString("id") ?: "midnight", this)
                    }
                    composable(
                        "care/{id}?mode={mode}",
                        arguments = listOf(navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null }),
                    ) { e ->
                        CareDetail(e.arguments?.getString("id") ?: "", e.arguments?.getString("mode"))
                    }
                }
            }
        }
    }
    @Suppress("UNUSED_EXPRESSION") settings
}

@Composable
private fun MainTabs(scope: AnimatedVisibilityScope) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val wantTab by Store.openTab.collectAsState()
    LaunchedEffect(wantTab) { wantTab?.let { tab = it; Store.openTab.value = null } }
    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            tab, label = "tabs",
            transitionSpec = {
                val dir = if (targetState > initialState) 1 else -1
                (fadeIn() + slideInHorizontally { dir * it / 8 } + scaleIn(initialScale = 0.98f)) togetherWith fadeOut()
            },
        ) { t ->
            when (t) {
                0 -> Gallery(scope)
                1 -> SquadScreen(onBrowse = { tab = 0 })
                2 -> WorldScreen()
                3 -> CareScreen(onBrowse = { tab = 0 })
                else -> SettingsScreen()
            }
        }
        TabBar(tab, Modifier.align(Alignment.BottomCenter)) { tab = it }
    }
}

@Composable
private fun TabBar(sel: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    val items = listOf("Packs" to "🎨", "Squad" to "🐾", "World" to "🏘️", "Care" to "🍪", "Settings" to "⚙️")
    // the selected tab gets room for its label; the others show just their icon
    val wide = 112; val narrow = 56
    val x by animateDpAsState((sel * narrow).dp, spring(dampingRatio = 0.6f, stiffness = 420f), label = "tabx")
    Box(
        modifier
            .navigationBarsPadding()
            .padding(bottom = 14.dp)
            .shadow(if (Ink.hard) 0.dp else 18.dp, Shapes.pill, ambientColor = Color.Black, spotColor = Color.Black)
            .themedEdge(Shapes.pill, emphasis = true)
            .clip(Shapes.pill)
            .background(Ink.strong)
            .padding(6.dp),
    ) {
        Box(Modifier.offset(x = x).size(wide.dp, 48.dp).clip(Shapes.pill).background(Ink.sun))
        Row {
            items.forEachIndexed { i, (label, emoji) ->
                val w by animateDpAsState((if (i == sel) wide else narrow).dp, spring(dampingRatio = 0.7f, stiffness = 420f), label = "tabw")
                Box(
                    Modifier.width(w).height(48.dp).squishy { onSelect(i) }.semantics { contentDescription = label },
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
