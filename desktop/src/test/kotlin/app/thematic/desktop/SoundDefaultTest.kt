package app.thematic.desktop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** No sounds unless someone turns them on in Settings, even if an earlier version kept them on. */
class SoundDefaultTest {
    private val sp get() = MacContext.getSharedPreferences("floofs_mac", 0)

    @Test
    fun offAfterTheUpdateUntilChosen() {
        // what 1.1.1 left behind for someone who tried the sounds
        sp.edit().putInt("sound_mode", Sounds.ALL.ordinal).remove("sounds_reset").commit()
        MacPrefs.load()
        assertEquals(Sounds.OFF, MacPrefs.sounds, "an old choice doesn't keep them on")
        assertFalse(MacSound.on)

        // a choice made in Settings from now on is kept
        MacPrefs.pickSounds(Sounds.PLAY)
        MacPrefs.load()
        assertEquals(Sounds.PLAY, MacPrefs.sounds)

        // and someone who never chose hears nothing
        sp.edit().remove("sound_mode").commit()
        MacPrefs.load()
        assertEquals(Sounds.OFF, MacPrefs.sounds)
        assertFalse(MacSound.on)
    }
}
