package app.thematic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.thematic.character.Packs
import app.thematic.net.Pass
import app.thematic.net.SignIn
import app.thematic.net.Supa
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The one place a lock leads to: a sheet that says what the pass opens, and sends people to pay. */
object Unlock {
    /** The sheet is up (so coming back from signing in stays here instead of jumping to Collect). */
    var showing by mutableStateOf(false)
        internal set

    /** Carry on when it's open; otherwise show the sheet and say no. */
    fun need(open: Boolean): Boolean {
        if (open) return true
        show()
        return false
    }

    fun show() = Sheets.show { UnlockSheet() }
}

/** A small mark on anything the pass opens. */
@Composable
fun PassTag(modifier: Modifier = Modifier) = Tag("Pass", Ink.sun, Ink.onSun, modifier.testTag("pass-tag"))

@Composable
fun UnlockSheet() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val session by Supa.session.collectAsState()
    val signIn by SignIn.state.collectAsState()
    val density = LocalDensity.current.density
    var left by remember { mutableStateOf(false) }      // went to the website to pay
    var checking by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { Unlock.showing = true; onDispose { Unlock.showing = false } }

    // back from the website: the payment can take a few seconds to arrive
    suspend fun look() {
        if (checking || Pass.has) return
        checking = true
        for (i in 0 until 6) { if (Pass.refresh()) break; delay(4000) }
        checking = false
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (left) scope.launch { look() } }
    LaunchedEffect(session) { if (session != null && !Pass.has) Pass.refresh() }

    // four from squads the pass opens
    val stars = remember {
        listOf("chillclub", "heroes", "court", "pixelstars").mapNotNull { Packs.byId(it)?.members?.firstOrNull() }
            .ifEmpty { Packs.all.take(4).map { it.members.first() } }
    }
    val engine = rememberPinnedEngine("unlock", stars, 62f)

    BottomPanel {
        Box(Modifier.fillMaxWidth().height(132.dp).clip(Shapes.card).background(Ink.card)) {
            EngineView(engine, Modifier.fillMaxSize(), onSize = { sz -> engine.pinRow(sz.width, sz.height, density, 62f, sz.height - 16f * density) })
        }
        SpacerH(14.dp)
        if (Pass.has) {
            Text(hd("Everything's yours"), style = Type.h2, color = Ink.ink, textAlign = TextAlign.Center, modifier = Modifier.testTag("pass-on"))
            SpacerH(14.dp)
            ToyButton("Yay", Modifier.fillMaxWidth()) { Sheets.close() }
            GiveLink { runCatching { ctx.startActivity(Pass.giftIntent()) } }
            return@BottomPanel
        }
        Text(hd("Unlock everything"), style = Type.h2, color = Ink.ink, textAlign = TextAlign.Center)
        SpacerH(4.dp)
        Text(
            "Every squad, outfit, move and look. Eight friends out at once, as big as you like.",
            style = Type.body, color = Ink.soft, textAlign = TextAlign.Center,
        )
        SpacerH(14.dp)
        val busy = signIn is SignIn.State.Waiting || signIn is SignIn.State.Finishing
        if (session == null) {
            ToyButton(if (busy) "Signing in…" else "Sign in with Google", Modifier.fillMaxWidth().testTag("pass-sign-in"), enabled = signIn !is SignIn.State.Finishing) {
                SignIn.state.value = SignIn.State.Waiting
                runCatching { ctx.startActivity(Supa.signInIntent("google")) }.onFailure { SignIn.state.value = SignIn.State.Failed("no_browser") }
            }
            (signIn as? SignIn.State.Failed)?.let { f ->
                SpacerH(6.dp)
                Text(sorry(f.key), style = Type.small, color = Ink.accentText, textAlign = TextAlign.Center)
            }
        } else {
            ToyButton(if (checking) "Checking…" else "${Pass.PRICE}, once", Modifier.fillMaxWidth().testTag("pass-buy"), enabled = !checking) {
                Pass.payIntent()?.let { i -> left = true; runCatching { ctx.startActivity(i) } }
            }
        }
        if (left && !checking) {
            SpacerH(4.dp)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "I've paid", style = Type.small, color = Ink.accentText, textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(Shapes.pill).squishy { scope.launch { look() } }.padding(12.dp),
                )
            }
        } else GiveLink { runCatching { ctx.startActivity(Pass.giftIntent()) } }
    }
}

/** Buying it for someone else instead: the website's gift page, where they get a link to send. */
@Composable
private fun GiveLink(onClick: () -> Unit) {
    SpacerH(4.dp)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Give it to someone", style = Type.small, color = Ink.accentText, textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).clip(Shapes.pill).squishy(onClick = onClick).padding(12.dp).testTag("pass-gift"),
        )
    }
}
