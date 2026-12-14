package app.thematic

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.lifecycleScope
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.net.SignIn
import app.thematic.net.Supa
import app.thematic.system.KeepOn
import app.thematic.ui.App
import app.thematic.ui.ThematicTheme
import app.thematic.ui.Themes
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    companion object {
        /** A screen to open, from the home-screen widget: "care/<id>" or "tab:care". */
        const val EXTRA_ROUTE = "app.thematic.ROUTE"
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeRoute(intent)
    }

    private fun takeRoute(intent: android.content.Intent?) {
        intent?.getStringExtra(EXTRA_ROUTE)?.let { Store.openRoute.value = it }
        intent?.removeExtra(EXTRA_ROUTE)
        // back from the browser after signing in
        val data = intent?.data
        if (Supa.isReturn(data)) {
            intent?.data = null
            Store.openRoute.value = "tab:collect"
            lifecycleScope.launch { SignIn.finish(data!!) }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        Store.init(this)
        Account.init(this)
        app.thematic.core.Diag.attach(filesDir, try { packageManager.getPackageInfo(packageName, 0).versionName ?: "" } catch (_: Exception) { "" })
        if (savedInstanceState == null) takeRoute(intent)
        Themes.current = Themes.of(Store.settings.value.theme)
        applyBars()
        super.onCreate(savedInstanceState)
        // the theme is live: pick one and the whole app (and the status bar icons) follow
        lifecycleScope.launch {
            Store.settings.collect { s ->
                val t = Themes.of(s.theme)
                if (t !== Themes.current) { Themes.current = t; applyBars() }
            }
        }
        setContent { ThematicTheme { App() } }
    }

    // the overlay steps aside while you're in here (the app has its own live previews)
    override fun onStart() {
        super.onStart()
        Store.appInFront.value = true
        app.thematic.ui.PreviewClock.touch()
        app.thematic.core.Health.start(this)
    }

    // previews ease off when nobody has touched the screen for a while, and pick up on the first touch
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        app.thematic.ui.PreviewClock.touch()
        return super.dispatchTouchEvent(ev)
    }

    override fun onResume() {
        super.onResume()
        // keep out of Recents on phones where swiping us away would switch Accessibility off
        KeepOn.applyRecents(this)
    }
    override fun onStop() { Store.appInFront.value = false; app.thematic.core.Health.stop(this); super.onStop() }

    private fun applyBars() {
        val style = if (Themes.current.dark) SystemBarStyle.dark(Color.TRANSPARENT)
        else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        // the window behind the app matches the look, so a dark look never flashes cream
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Themes.current.bg.toArgb()))
    }
}
