package app.thematic.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/*
 * Pages on a Mac's wide window (docs/mac/brief-v3.md): the same cards as on the phone, spread across the width in
 * columns side by side, so most of a page is in view at once instead of down one long scroll. The phone never
 * takes these paths.
 */

/** A Mac window wide enough for pages side by side. */
val wideMac: Boolean @Composable get() = IS_DESKTOP && LocalWide.current

private val GAP = 20.dp

/** A wide page: its title row (with anything on its right), then the page's columns. */
@Composable
fun WidePage(
    title: String,
    sub: String? = null,
    scroll: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val m = Modifier.fillMaxSize()
    Column((if (scroll) m.verticalScroll(rememberScrollState()) else m).padding(start = 40.dp, end = 40.dp, top = 28.dp, bottom = 32.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(hd(title), style = Type.hero, color = Ink.ink)
                if (sub != null) Text(sub, style = Type.body, color = Ink.soft)
            }
            actions()
        }
        SpacerH(22.dp)
        content()
    }
}

/** Columns side by side, their tops lined up. */
@Composable
fun WideRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.Top, content = content)

/** One column of a [WideRow]: its cards stacked with the same gap as between the columns. */
@Composable
fun RowScope.WideCol(weight: Float, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.weight(weight), verticalArrangement = Arrangement.spacedBy(GAP), content = content)
