package app.thematic.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which window managers leave X windows unframed (the Floofs window then tells Java so). */
class NoFramesTest {
    @Test fun unframed() {
        for (wm in listOf("wlroots wm", "Hyprland :D", "xwayland-satellite", "bspwm", "dwm", "xmonad", "qtile", "LG3D")) assertTrue(noFrames(wm), wm)
    }

    @Test fun framed() {
        for (wm in listOf("GNOME Shell", "Mutter", "KWin", "Smithay X WM", "Muffin", "Xfwm4", "Metacity (Marco)", "i3", "Openbox", "awesome", ""))
            assertFalse(noFrames(wm), wm)
    }
}
