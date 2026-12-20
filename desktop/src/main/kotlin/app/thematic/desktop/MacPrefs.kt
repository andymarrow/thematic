package app.thematic.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** When the floofs make their little sounds: never (until you choose otherwise), only when you play, or also by themselves. */
enum class Sounds(val title: String) { OFF("Off"), PLAY("When I play"), ALL("All sounds") }

/** Settings only the Mac has, kept apart from the phone's ("floofs_mac"). */
object MacPrefs {
    private val sp by lazy { MacContext.getSharedPreferences("floofs_mac", 0) }

    /** Off until someone turns them on in Settings. */
    var sounds by mutableStateOf(Sounds.OFF)
        private set

    /** 0..1. */
    var volume by mutableFloatStateOf(0.8f)
        private set

    /**
     * What they do while a window fills the screen (as the phone's "inside apps"): stay, only the ones on the bar
     * (menu bar, taskbar or panel) stay, or all step out of the way until it's made smaller or closed.
     */
    var inApps by mutableStateOf(app.thematic.engine.InApps.STATUS_BAR)
        private set

    fun load() {
        // Off for everyone once, whatever an earlier version kept (1.1.1 turned them on for anyone who tried them):
        // from here on, only a choice made in Settings turns them on.
        if (sp.getInt("sounds_reset", 0) < 1) sp.edit().remove("sound_mode").putInt("sounds_reset", 1).apply()
        sounds = Sounds.entries.getOrNull(sp.getInt("sound_mode", Sounds.OFF.ordinal)) ?: Sounds.OFF
        volume = sp.getFloat("sound_volume", 0.8f).coerceIn(0f, 1f)
        inApps = runCatching { app.thematic.engine.InApps.valueOf(sp.getString("in_apps", null)!!) }.getOrDefault(app.thematic.engine.InApps.STATUS_BAR)
        apply()
    }

    private fun apply() {
        MacSound.on = sounds != Sounds.OFF
        MacSound.byThemselves = sounds == Sounds.ALL
        MacSound.volume = volume
    }

    fun pickSounds(s: Sounds) {
        val was = sounds
        sounds = s
        apply()
        sp.edit().putInt("sound_mode", s.ordinal).apply()
        if (was == Sounds.OFF && s != Sounds.OFF) MacSound.play("poke", 0.8f)
    }

    /** While the slider moves ([done] false) only the level changes; when it's let go, it's kept and you hear it. */
    fun setVolume(v: Float, done: Boolean) {
        volume = v.coerceIn(0f, 1f)
        apply()
        if (done) {
            sp.edit().putFloat("sound_volume", volume).apply()
            MacSound.play("poke", 0.9f, gap = 0)
        }
    }

    fun pickInApps(v: app.thematic.engine.InApps) {
        inApps = v
        sp.edit().putString("in_apps", v.name).apply()
    }

    /** True the first time it's asked about [what], false ever after. */
    fun once(what: String): Boolean {
        if (sp.getBoolean("once_$what", false)) return false
        sp.edit().putBoolean("once_$what", true).apply()
        return true
    }

    private var accessChecks = 0

    /**
     * Called every two seconds with whether macOS lets Floofs see the Dock and menu bar. True once, a few seconds
     * after an update started, when it was allowed for an earlier version and isn't for this one.
     */
    fun accessAfterUpdate(allowed: Boolean): Boolean {
        val code = app.thematic.BuildConfig.VERSION_CODE
        if (allowed) {
            if (sp.getInt("access_on", 0) != code) sp.edit().putInt("access_on", code).apply()
            return false
        }
        if (++accessChecks < 3) return false
        val was = sp.getInt("access_on", 0)
        if (was == 0 || was == code || sp.getInt("access_asked", 0) == code) return false
        sp.edit().putInt("access_asked", code).apply()
        return true
    }
}
