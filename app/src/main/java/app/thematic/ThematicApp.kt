package app.thematic

import android.app.Application
import app.thematic.core.Care
import app.thematic.core.Store
import app.thematic.system.SquadWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class ThematicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        // the app was force-stopped (that's what switched Accessibility off): put it back if we're allowed
        app.thematic.system.KeepOn.restore(this)
        // the home-screen widget follows care, the squad and the look
        Care.onChanged = { SquadWidget.refreshSoon(this) }
        MainScope().launch {
            Store.settings.map { it.squad to it.theme }.distinctUntilChanged().drop(1).collect { SquadWidget.refreshSoon(this@ThematicApp) }
        }
    }
}
