package app.thematic

import android.app.Application
import app.thematic.core.Store

class ThematicApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Store.init(this)
    }
}
