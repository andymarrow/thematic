package app.thematic.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Settings only the Mac has, kept apart from the phone's ("floofs_mac"). */
object MacPrefs {
    private val sp by lazy { MacContext.getSharedPreferences("floofs_mac", 0) }

    /** Little sounds when you play with them. On unless switched off. */
    var sounds by mutableStateOf(true)
        private set

    fun load() {
        sounds = sp.getBoolean("sounds", true)
        MacSound.on = sounds
    }

    fun switchSounds(on: Boolean) {
        sounds = on
        MacSound.on = on
        sp.edit().putBoolean("sounds", on).apply()
        if (on) MacSound.play("poke", 0.8f)
    }
}
