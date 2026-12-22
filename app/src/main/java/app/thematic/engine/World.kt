package app.thematic.engine

import android.graphics.RectF

enum class AnchorKind { CLOCK, BATTERY, WIFI, SIGNAL, NOTIFS, CAMERA, STATUS_ICON, APP_ICON }

/** Something on screen a character can hang from, sit on or point at. Screen pixels. */
data class Anchor(
    val id: String,
    val kind: AnchorKind,
    val rect: RectF,
    val pkg: String? = null,
    val label: String? = null,
    /**
     * A window's top: the whole window, when [rect] is only the free part of its top (the rest behind a window in
     * front). A free part that only got narrower or wider is then told apart from the window moving.
     */
    val frame: RectF? = null,
    /** How tall something sitting on it may be, in pixels (0: as tall as it likes): a floof perched there is drawn smaller to fit. */
    val maxH: Float = 0f,
)

/**
 * Everything the engine knows about the screen it lives on. The overlay fills this
 * from the accessibility scanner, the in-app preview fills it from a mock phone.
 */
/** What the squad does while you're using an app (not on the home screen). */
enum class InApps(val title: String, val blurb: String) {
    HIDE("Hide", "Everyone steps out of the way until you're back home"),
    STATUS_BAR("Status bar only", "Battery, clock and signal buddies stay; the rest wait at home"),
    FOLLOW("Follow me", "They peek in from the screen edges and react to what you do"),
}

/** What the squad does on the home screen. */
enum class AtHome(val title: String, val blurb: String) {
    SPOTS("Stay on their spots", "Battery, clock and app-icon buddies stay put and play where they are"),
    FREE("Free roam", "They wander your home screen, hop across your apps and meet up to play football, cook, hug and more"),
}

class World {
    var width = 1080f
    var height = 2400f
    var dp = 3f
    var statusBarH = 72f
    var navBarH = 0f
    var cutout: RectF? = null
    var statusAnchors: List<Anchor> = emptyList()
    /** Everything else drawn in the status bar (notification icons, alarm, VPN…): never sit on these. */
    var statusExtras: List<RectF> = emptyList()
    var appIcons: List<Anchor> = emptyList()
    /**
     * The clock, battery and Wi-Fi live in a bar along the bottom (a Windows taskbar), not a status bar up top: they
     * are in [appIcons] with their own kinds, and whoever lives on them sits on top, the way others sit on app icons.
     */
    var trayBelow = false
    /**
     * Where a host wants a floof drawn a little higher or lower than its feet (pixels, down is positive): Windows
     * uses it so each floof's lowest drawn edge meets its solid taskbar exactly. Nobody else sets it.
     */
    var footShift: ((Engine, Pet) -> Float)? = null
    /** Flat tops to walk along besides the floor and icons: the windows on a computer screen (empty on a phone). */
    var shelves: List<Anchor> = emptyList()
    var keyboardTop: Float? = null
    /**
     * Desktops whose floor is a strip high up the screen (Hyprland with a dock along the bottom: the floofs' room
     * under the bar): below the floor is the windows' place, not somewhere to be. A floof let go or left there fades
     * out and back in at home, rather than snapping up to the floor.
     */
    var floorUp = false
    /**
     * The top of the floofs' own room along the bottom of the screen (Hyprland: windows fill the screen above it),
     * or 0 when they have none: jumps, hops, kicked balls and thought bubbles keep under it, as under the bar.
     */
    var roomTop = 0f
    /**
     * Stretches of the floor (pixels, left to right) nobody settles in: in front of a dock's icons that the floofs are
     * drawn over (Omarchy's), or behind a small dock (Xfce's). Walking past is fine. Empty on a phone.
     */
    var floorKeep: List<FloatArray> = emptyList()
    var onHomeScreen = false
    var landscape = false
    var foregroundPkg: String? = null
    var foregroundCategory: AppCategory = AppCategory.OTHER
    var hideAll = false
    /** True when the host can tell apps from the home screen (accessibility). */
    var knowsForeground = false
    /** Monotonic counter bumped when anchors change so pets can re-plan. */
    var version = 0

    fun status(kind: AnchorKind): Anchor? = statusAnchors.firstOrNull { it.kind == kind }
    fun anchor(id: String?): Anchor? {
        if (id == null) return null
        return statusAnchors.firstOrNull { it.id == id } ?: appIcons.firstOrNull { it.id == id }
    }
    fun shelf(id: String?): Anchor? = if (id == null) null else shelves.firstOrNull { it.id == id }
    fun floorY() = height - navBarH - 2f * dp
    /** The underside of the status bar: what characters hang from and shimmy along. */
    fun ceilY() = statusBarH
    /** How high a jump, a hop, a kicked ball or a bubble may go, when it's kept low (see [floorUp], [roomTop]). */
    fun capY(): Float? = if (floorUp) ceilY() else roomTop.takeIf { it > 0f }
    fun clockSide(): Int { // -1 clock is on the left, 1 on the right, 0 centre
        val c = status(AnchorKind.CLOCK) ?: return -1
        val cx = c.rect.centerX() / width
        return when { cx < 0.38f -> -1; cx > 0.62f -> 1; else -> 0 }
    }
}
