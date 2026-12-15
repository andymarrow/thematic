package androidx.compose.ui.platform

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/** The Mac app's one context, as the phone's screens ask for it. */
val LocalContext = staticCompositionLocalOf<Context> { app.thematic.desktop.MacContext }

/** The phone's root view, asked to redraw; Compose for Desktop redraws on its own. */
val LocalView = staticCompositionLocalOf<android.view.View> { android.view.View.root }
