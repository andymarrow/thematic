package app.thematic

import android.app.Application
import app.thematic.core.Care
import app.thematic.core.Store
import app.thematic.net.Account
import app.thematic.system.SquadWidget
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

open class ThematicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
        Account.init(this)
        // talking with the floofs: the phone's microphone and speaker
        app.thematic.net.Voice.audio = { app.thematic.system.PhoneVoice(this) }
        // the home-screen widget follows care, the squad and the look
        Care.onChanged = { SquadWidget.refreshSoon(this) }
        MainScope().launch {
            Store.settings.map { it.squad to it.theme }.distinctUntilChanged().drop(1).collect { SquadWidget.refreshSoon(this@ThematicApp) }
        }
    }
}
