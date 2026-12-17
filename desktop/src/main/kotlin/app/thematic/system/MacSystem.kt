// The Mac's stand-ins for the phone's overlay, accessibility service and "keep it running" helpers. The shared
// screens call these by the phone's names; on the Mac they drive the floofs on the desktop.
package app.thematic.system

import android.app.Activity
import android.content.Context
import android.content.Intent
import app.thematic.core.Store
import app.thematic.engine.Engine
import app.thematic.engine.Pet
import app.thematic.engine.PhoneEvent

/** The floofs out on the desktop, as the shared screens know them. */
class Stage(val engine: Engine) {
    fun event(e: PhoneEvent) = engine.onEvent(e)
}

object Bridge {
    @Volatile var stage: Stage? = null
    fun send(e: PhoneEvent) { stage?.event(e) }
    fun feedAll() { stage?.engine?.feedAll(); Store.bump { it.copy(feeds = it.feeds + 1) } }

    private val pokes = ArrayDeque<(Stage) -> Unit>()

    /** Play [action] on the floofs out on the desktop (the Mac app runs these each frame). */
    fun poke(action: (Stage) -> Unit) = synchronized(pokes) {
        while (pokes.size >= 4) pokes.removeFirst()
        pokes.addLast(action)
    }

    fun nextPoke(): ((Stage) -> Unit)? = synchronized(pokes) { pokes.removeFirstOrNull() }
    fun pendingPokes(): Int = synchronized(pokes) { pokes.size }
    fun pets(): List<Pet> = stage?.engine?.pets?.toList() ?: emptyList()
}

/** Keeping the phone's overlay alive has nothing to do on a Mac. */
object KeepOn {
    fun hidesFromRecents(@Suppress("UNUSED_PARAMETER") ctx: Context): Boolean = false
    fun applyRecents(@Suppress("UNUSED_PARAMETER") ctx: Context) {}
    fun applyRecents(@Suppress("UNUSED_PARAMETER") a: Activity) {}
    fun settingsIntent(@Suppress("UNUSED_PARAMETER") ctx: Context): Intent = Intent("floofs.mac.accessibility")
    fun appInfoIntent(@Suppress("UNUSED_PARAMETER") ctx: Context): Intent = Intent()
    fun forget() = Store.update { it.copy(a11yWanted = false) }
}

/** On a Mac, "Accessibility is on" means macOS lets Floofs see the Dock and the menu bar. */
class ThematicAccessibilityService private constructor() {
    companion object {
        @Volatile var instance: ThematicAccessibilityService? = null
        fun isEnabled(@Suppress("UNUSED_PARAMETER") ctx: Context): Boolean = (app.thematic.desktop.isWindows || app.thematic.desktop.MacScreen.trusted())
    }
}

/** Putting the floofs out on the desktop, or bringing them in. */
class OverlayService private constructor() {
    companion object {
        fun start(@Suppress("UNUSED_PARAMETER") ctx: Context) { Store.update { it.copy(live = true) } }
        fun stop(@Suppress("UNUSED_PARAMETER") ctx: Context) { Store.update { it.copy(live = false) } }
    }
}
