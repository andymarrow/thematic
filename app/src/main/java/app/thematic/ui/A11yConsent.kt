package app.thematic.ui

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.thematic.R
import app.thematic.system.KeepOn

/**
 * Before Accessibility settings open for the first time, the app says what Floofs reads there and
 * asks for a yes. Google Play requires that agreement inside the app; once given, later taps go
 * straight to settings.
 */
object A11yConsent {
    private const val KEY = "a11y_agreed"

    fun agreed(ctx: Context) = ctx.getSharedPreferences("thematic", Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun open(ctx: Context) {
        if (agreed(ctx)) settings(ctx) else Sheets.show { ConsentSheet() }
    }

    internal fun agree(ctx: Context) {
        ctx.getSharedPreferences("thematic", Context.MODE_PRIVATE).edit().putBoolean(KEY, true).apply()
        Sheets.close()
        settings(ctx)
    }

    private fun settings(ctx: Context) {
        try { ctx.startActivity(KeepOn.settingsIntent(ctx)) } catch (_: Throwable) {}
    }
}

@Composable
private fun ConsentSheet() {
    val ctx = LocalContext.current
    BottomPanel {
        Text(hd("Turn on Accessibility?"), style = Type.h2, color = Ink.ink, modifier = Modifier.fillMaxWidth())
        SpacerH(10.dp)
        Text(stringResource(R.string.a11y_description), style = Type.body, color = Ink.soft, modifier = Modifier.fillMaxWidth().testTag("a11y-disclosure"))
        SpacerH(18.dp)
        ToyButton("Agree", Modifier.fillMaxWidth().testTag("a11y-agree")) { A11yConsent.agree(ctx) }
        Box(
            Modifier.fillMaxWidth().height(48.dp).clickable { Sheets.close() }.testTag("a11y-not-now"),
            contentAlignment = Alignment.Center,
        ) { Text("Not now", style = Type.small, color = Ink.soft) }
    }
}
