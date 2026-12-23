package app.thematic.desktop


import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Act
import app.thematic.engine.AppCategory
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.InApps
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.PhoneEvent
import app.thematic.engine.World
import java.util.Calendar
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * The floofs on one display: the phone's engine, fed with what the Mac reports. The host calls [update] whenever it
 * has a fresh look at the screen, and [frame] once per frame; [frame] says how long to wait before the next one.
 */
/**
 * [idle] and [keys]: seconds since any input and since the last key press. The Mac's own counters by default;
 * tests give their own (a build machine nobody touches would otherwise look like you've gone away).
 */
class Life(
    private val dpScale: Float = 1f,
    private val idle: () -> Double = MacScreen::sinceInput,
    private val keys: () -> Double = MacScreen::sinceKey,
) {

    val world = World()
    val engine = Engine(world, object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    })

    private var desk: Desk? = null
    private var battery: Int? = null
    private var charging: Boolean? = null
    private var online: Boolean? = null
    private var frontApp: String? = null
    private var hour = -1
    private var night: Boolean? = null
    private var lastShelves = 0L

    // the pointer (pixels on this display)
    private var cx = -1f
    private var cy = -1f
    private var stillT = 0f
    private var hiCooldown = 0f

    /** What they do with you on a Mac that they can't on a phone: petting, chasing the pointer, typing along, naps. */
    val play by lazy { Play(engine, world, idle, keys) }

    init {
        engine.setTypeface(Fonts.fredoka)
        engine.config = Engine.Config(scale = 1.5f, inApps = InApps.FOLLOW, atHome = AtHome.SPOTS, roomy = true)
        // a soft sound when you poke, pick up, fling, catch or love one (nothing plays until the sounds have loaded)
        engine.onCue = { p, cue, strength -> MacSound.cue(p, cue, strength) }
        // moves learned in the Mall
        engine.choreo = app.thematic.mall.Choreo(engine)::pose
        // a get-together starts beside a dock's icons, not in front of them
        engine.placeMeet = { mt -> desk?.let { d -> if (d.keepOut.isNotEmpty()) meetBeside(d, mt) } }
    }

    // now and then someone shows off a move they learned in the Mall (only while you're about)
    private val shows = app.thematic.mall.ShowOff(engine)

    private fun showOff(dt: Float) {
        val m = shows.step(dt, about = idle() <= 120.0) ?: return
        MacSound.byItself(if (m.shelf == app.thematic.mall.Shelf.TRICKS || m.shelf == app.thematic.mall.Shelf.RARE) "sparkle" else "hop", 0.8f)
    }

    /** Tucked away for a while (from the menu). */
    var hidden = false
        set(v) { if (field != v) { field = v; refreshHidden() } }

    /** Out on the desktop at all (the app's own on/off, shared with the phone's settings). */
    var live = true
        set(v) { if (field != v) { field = v; refreshHidden() } }

    private fun refreshHidden() {
        world.hideAll = hidden || !live || desk?.fullScreen == true || (inApp && inAppsMode() == InApps.HIDE)
        world.version++
    }

    /** What they do while a window fills the screen (the app sets the person's choice; FOLLOW: nothing changes). */
    var inAppsMode: () -> InApps = { InApps.FOLLOW }

    /** A window fills the screen now (in front, not Floofs' own): as on a phone inside an app. */
    private var inApp = false

    /** The window in front fills the screen between the bars: not one of Floofs' own, nor one only as big as half of it. */
    internal fun fills(d: Desk): Boolean {
        val w = d.windows.firstOrNull() ?: return false
        if (w.app.equals("Floofs", ignoreCase = true) || w.app.equals("java", ignoreCase = true)) return false
        val b = w.frame ?: w.box
        val top = d.screen.t + d.menuBar
        val bottom = d.dock?.t?.takeIf { it > top + 100f } ?: d.screen.b
        val sw = d.screen.w; val sh = bottom - top
        return b.l <= d.screen.l + sw * 0.03f && b.r >= d.screen.r - sw * 0.03f && b.t <= top + sh * 0.06f && b.b >= bottom - sh * 0.06f
    }

    /** The world as the phone has it inside an app: everyone gone, or only the ones on the bar, or nothing changed. */
    private fun applyInApp(d: Desk, force: Boolean) {
        val mode = inAppsMode()
        val now = mode != InApps.FOLLOW && fills(d)
        val cfg = if (mode == InApps.STATUS_BAR) InApps.STATUS_BAR else InApps.FOLLOW
        if (engine.config.inApps != cfg) engine.config = engine.config.copy(inApps = cfg)
        if (now == inApp && !force) return
        inApp = now
        world.onHomeScreen = !(now && mode == InApps.STATUS_BAR)
        world.knowsForeground = now && mode == InApps.STATUS_BAR
        world.hideAll = d.fullScreen || hidden || !live || (now && mode == InApps.HIDE)
        world.version++
    }

    var size: Float = 1.5f
        set(v) { field = v; engine.config = engine.config.copy(scale = v) }

    fun setSquad(members: List<Member>) {
        engine.setSquad(members.map { it to spotOnMac(it.spot) })
    }

    private var applied: app.thematic.core.Settings? = null

    /** The app's settings (the same ones the phone keeps): who is out, their sizes, what they may do. */
    fun apply(s: app.thematic.core.Settings) {
        val old = applied
        applied = s
        size = MAC_SCALE * s.scale
        engine.config = s.engineConfig().copy(scale = size, inApps = InApps.FOLLOW, atHome = AtHome.SPOTS, roomy = true)
        if (old == null || old.squad != s.squad || engine.pets.isEmpty()) {
            // not before the first look at the screen: until then the world is a phone's, with a status bar at the top
            // to hang from, and a floof placed there would keep holding on to it
            if (desk != null) placeSquad(s) else squadWaiting = true
        }
        live = s.live
        world.version++
    }

    private var squadWaiting = false

    private fun placeSquad(s: app.thematic.core.Settings) {
        for (p in engine.pets) app.thematic.core.Store.saveNeeds(p.id, p.hunger, p.energy, p.joy)
        engine.setSizes(s.squad.associate { it.memberId to it.size })
        engine.setSquad(s.squad.mapNotNull { sl -> sl.member?.let { it to spotOnMac(sl.spot) } })
        for (p in engine.pets) { val n = app.thematic.core.Store.needs(p.id); p.hunger = n[0]; p.energy = n[1]; p.joy = n[2] }
    }

    /**
     * Where someone lives on a Mac: the phone's battery, Wi-Fi, clock and camera friends keep their spots. Everyone
     * else roams: a big screen is for exploring (the Dock's icons are one of the places they visit). The camera one
     * has the notch on a Mac, the Start button on Windows, and roams when there's neither.
     */
    private fun spotOnMac(spot: Spot): Spot = when (spot) {
        Spot.BATTERY, Spot.SIGNAL, Spot.CLOCK -> spot
        Spot.CAMERA -> if (cameraSeat(desk)) Spot.CAMERA else Spot.ROAM
        Spot.APPS, Spot.NOTIFICATIONS, Spot.ROAM -> Spot.ROAM
    }

    /**
     * Windows and Linux: how much room a floof needs above a window top to sit on it with its head on screen (points).
     * On Hyprland and niri the Floofs window is placed to leave it.
     */
    internal fun headroom(): Float = if (isPc) 36f * size else 0f

    private fun cameraSeat(d: Desk?): Boolean = d != null && (d.notch != null || d.barItems.any { it.kind == BarItem.START })

    /** A fresh look at the display. [dt]: seconds since the last one. */
    fun update(d: Desk, dt: Float) {
        val before = desk
        if (!DeskMap.sameLayout(before, d)) {
            // the floor a long way from where it was (back down from a strip high up when the dock went, or up to
            // it): fade there, rather than fall across the windows
            val was = before?.dock?.t; val now = d.dock?.t
            val far = was != null && now != null && kotlin.math.abs(now - was) > 0.25f * d.screen.h
            if ((before?.floorUp == true && !d.floorUp) || far) for (p in engine.pets) if (p.mode != app.thematic.engine.Mode.HIDDEN && p.mode != app.thematic.engine.Mode.DRAG) p.teleport = true
            DeskMap.apply(d, world, dpScale)
            world.hideAll = d.fullScreen || hidden || !live
            world.version++
            if (cameraSeat(before) != cameraSeat(d)) applied?.let { s -> engine.pets.forEach { p -> s.squad.firstOrNull { it.memberId == p.id }?.let { p.spot = spotOnMac(it.spot) } } }
            applyInApp(d, force = true)
        } else applyInApp(d, force = false)
        desk = d
        if (squadWaiting) { squadWaiting = false; applied?.let(::placeSquad) }
        engine.setShelves(DeskMap.shelfAnchors(d, headroom()), dt.coerceAtLeast(1f / 120f))

        d.battery?.let { level ->
            if (battery != level || charging != d.charging) {
                if (charging != null && charging != d.charging) engine.onEvent(if (d.charging) PhoneEvent.PowerConnected else PhoneEvent.PowerDisconnected)
                engine.onEvent(PhoneEvent.Battery(level, d.charging))
                battery = level; charging = d.charging
            }
        }
        if (online != d.online) {
            if (online != null) engine.onEvent(PhoneEvent.Network(d.online, d.online))
            online = d.online
        }
        if (d.frontApp != null && d.frontApp != frontApp) {
            if (frontApp != null && d.frontApp != "Floofs") engine.onEvent(PhoneEvent.AppOpened(d.frontApp, d.frontApp, categoryOf(d.frontApp)))
            frontApp = d.frontApp
        }
        val now = Calendar.getInstance()
        val h = now.get(Calendar.HOUR_OF_DAY)
        if (h != hour) { hour = h; engine.onEvent(PhoneEvent.Hour(h)) }
        val n = h >= 23 || h < 6
        if (n != night) { night = n; engine.onEvent(PhoneEvent.Night(n)) }
    }

    /** The pointer moved (pixels on this display, or off it). */
    fun pointer(x: Float, y: Float, dt: Float) {
        if (hypot(x - cx, y - cy) > 3f * world.dp) stillT = 0f else stillT += dt
        cx = x; cy = y
    }

    /** Step the world by [dt] seconds; returns seconds until the next frame is worth drawing. */
    fun frame(dt: Float): Float {
        var left = min(dt, 0.25f)
        val dormant = engine.isDormant()
        if (dormant || engine.isBusy()) engine.step(left) else {
            while (left > 1e-4f) { val s = min(left, CALM_STEP); engine.step(s); left -= s; if (engine.isBusy()) break }
        }
        notice(dt)
        if (!world.hideAll) { play.step(dt, desk, cx, cy); showOff(dt) }
        if (world.trayBelow) noHanging()
        desk?.let { if (it.keepOut.isNotEmpty()) keepOut(it, dt) else inFront.clear() }
        val busy = engine.isBusy()
        // someone moving, or held, or fading in or out; rather than only a "z" or a heart drifting up from a floof
        // sitting still, which reads as smooth at a third of the pace and costs a third
        val moving = busy && engine.pets.any { it.mode != Mode.HIDDEN && (it.mode != Mode.PERCH || it.act != Act.IDLE && it.act != Act.SLEEP || it.vis < 1f) }
        // Linux paints floofs that walk, climb, float or play where they sit at half the pace (LinuxStage): only
        // something quick (a jump, a fall, a throw, one held) needs the clock at full speed
        val quick = busy && engine.pets.any { it.mode in QUICK || it.mode != Mode.HIDDEN && it.vis < 1f }
        val fps = when {
            moving && (quick || !isLinux) -> 60f
            moving -> 30f
            busy -> 24f
            engine.isDormant() -> 2f
            engine.pets.all { it.mode == Mode.HIDDEN || it.act == Act.SLEEP } -> 8f
            else -> 20f
        }
        return 1f / fps
    }

    private var saidHanging = false

    /**
     * Windows has no bar along the top of the screen to hang from: a floof found hanging there (its paws holding on
     * to nothing) lets go and drops onto the taskbar, then walks home. The first time, the log says how it got there.
     */
    private fun noHanging() {
        for (p in engine.pets) {
            if (p.mode != Mode.PERCH || (p.surface != app.thematic.engine.Surf.CEIL && p.stance != app.thematic.engine.Perch.HANG)) continue
            if (!saidHanging) {
                saidHanging = true
                Log.w("hanging with no bar up top: ${p.member.name}/${p.spot} ${p.mode} stance ${p.stance} perch ${p.perch} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} " +
                    "paws ${p.pawL.on}@${p.pawL.x.toInt()},${p.pawL.y.toInt()} ${p.pawR.on}@${p.pawR.x.toInt()},${p.pawR.y.toInt()} " +
                    "home ${p.homeSurf} ${p.homeId} ${p.homeX.toInt()},${p.homeY.toInt()} act ${p.act} roam ${p.roam} travel ${p.travel} legs ${p.legs}")
            }
            p.pawL.on = false; p.pawR.on = false
            p.perch = app.thematic.engine.Perch.SIT; p.stance = app.thematic.engine.Perch.SIT
            p.surface = app.thematic.engine.Surf.AIR
            engine.fall(p, 0f, 0f)
        }
    }

    private val QUICK = setOf(Mode.JUMP, Mode.FALL, Mode.DRAG, Mode.MANTLE, Mode.ENTER)

    /**
     * Linux: nobody settles on the floor behind a small dock, or in front of the icons of one the floofs are drawn
     * over (Omarchy's) ([Desk.keepOut]); a visit or a home there moves to the nearer side of it, and one sitting
     * there (dropped there, or there before the dock came out) walks over to it (walking past is fine).
     */
    private fun keepOut(desk: Desk, dt: Float) {
        val k = desk.scale; val ox = desk.screen.l
        // two on their way to meet there meet beside it instead (once they're at it, they finish)
        engine.meet?.let { mt -> if (mt.phase == 0) meetBeside(desk, mt) }
        for (p in engine.pets) {
            if (p.meet != null || p.mode == Mode.HIDDEN || p.mode == Mode.DRAG) continue
            val m = 0.5f * engine.heightOf(p) + 10f * world.dp
            fun outside(x: Float): Float? {
                for (b in desk.keepOut) {
                    val l = (b.l - ox) * k - m; val r = (b.r - ox) * k + m
                    if (x <= l || x >= r) continue
                    val to = if (x - l < r - x && l > m) l else if (r < world.width - m) r else if (l > m) l else return null
                    return to
                }
                return null
            }
            p.roam?.let { g -> if (g.surf == app.thematic.engine.Surf.FLOOR) outside(g.x)?.let { p.roam = g.copy(x = it) } }
            if (p.roam == null && p.homeSurf == app.thematic.engine.Surf.FLOOR) outside(p.homeX)?.let { p.homeX = it }
            // one that has settled there all the same (a visit that ended next to a friend sitting at its edge, a
            // landing) gets up after a moment and goes past the edge by a floof's width, past any friend there
            if (p.mode == Mode.PERCH && p.surface == app.thematic.engine.Surf.FLOOR && outside(p.x) != null) {
                val t = (inFront[p] ?: 0f) + dt
                inFront[p] = t
                if (t > 1.5f) {
                    inFront.remove(p)
                    val to = outside(p.x) ?: continue
                    val past = (if (to > p.x) to + 2f * m else to - 2f * m).coerceIn(m, world.width - m)
                    p.roam = app.thematic.engine.Goal(app.thematic.engine.Surf.FLOOR, past, world.floorY()); p.roamT = 20f
                }
            } else inFront.remove(p)
        }
    }
    private val inFront = HashMap<app.thematic.engine.Pet, Float>()

    /** Two getting together in front of a dock's icons get together beside it instead. */
    private fun meetBeside(desk: Desk, mt: app.thematic.engine.Meet) {
        val k = desk.scale; val ox = desk.screen.l
        val half = mt.gap + 0.5f * max(engine.heightOf(mt.a), engine.heightOf(mt.b)) + 10f * world.dp
        for (b in desk.keepOut) {
            val l = (b.l - ox) * k; val r = (b.r - ox) * k
            if (mt.cx + half <= l || mt.cx - half >= r) continue
            val to = if ((mt.cx - l < r - mt.cx && l - half >= 0f) || r + half > world.width) l - half else r + half
            if (to - half < 0f || to + half > world.width) continue
            mt.cx = to
            mt.a.roam = app.thematic.engine.Goal(app.thematic.engine.Surf.FLOOR, to - mt.gap, world.floorY())
            mt.b.roam = app.thematic.engine.Goal(app.thematic.engine.Surf.FLOOR, to + mt.gap, world.floorY())
        }
    }

    /** Eyes follow the pointer when it's close; rest it by a floof for a moment and it waves hello. */
    private fun notice(dt: Float) {
        hiCooldown -= dt
        if (cx < 0f) return
        val reach = 160f * world.dp
        for (p in engine.pets) {
            if (p.mode != Mode.PERCH && p.mode != Mode.WALK) continue
            val dx = cx - p.x
            val dy = cy - (p.y - engine.heightOf(p) * 0.6f)
            val d = hypot(dx, dy)
            if (d > reach) continue
            p.lookTX = (dx / (d + 1f) * 1.2f).coerceIn(-1f, 1f)
            p.lookTY = (dy / (d + 1f)).coerceIn(-0.8f, 0.8f)
            if (stillT > 1.4f && hiCooldown <= 0f && d < 110f * world.dp && p.mode == Mode.PERCH && p.act == Act.IDLE) {
                p.facing = if (dx >= 0f) 1f else -1f
                engine.perform(p, Act.WAVE, 1.4f)
                hiCooldown = 25f
            }
        }
    }

    fun draw(c: Canvas) = engine.draw(c)

    // ---- the pointer on a floof ----

    fun petAt(x: Float, y: Float): Pet? = engine.petAt(x, y)

    /** Floofs out on the screen right now (none before a squad is picked, or while they're tucked away). */
    val anyOut: Boolean get() = live && !hidden && runCatching { engine.pets.any { it.mode != Mode.HIDDEN } }.getOrDefault(true)

    /**
     * Linux and Windows: a press on a floof's window that missed every floof's body (on an outline, or between two
     * that touch): the floof drawn there, topmost first.
     */
    fun petDrawnAt(x: Float, y: Float): Pet? {
        val r = android.graphics.RectF()
        // (a little past each one's outline: antler tips and hats reach beyond it)
        val m = 10f * world.dp
        var best: Pet? = null; var bestD = Float.MAX_VALUE
        for (i in engine.pets.indices.reversed()) {
            val p = engine.pets[i]
            if (p.mode == Mode.HIDDEN || p.vis < 0.5f) continue
            engine.visualBounds(p, r)
            val dx = maxOf(r.left - x, 0f, x - r.right); val dy = maxOf(r.top - y, 0f, y - r.bottom)
            val d = dx * dx + dy * dy
            if (d == 0f) return p
            if (dx <= m && dy <= m && d < bestD) { best = p; bestD = d }
        }
        return best
    }
    fun pickUp(p: Pet, x: Float, y: Float) = engine.pickUp(p, x, y)
    fun dragTo(p: Pet, x: Float, y: Float) = engine.dragTo(p, x, y)
    fun release(p: Pet, vx: Float, vy: Float) { MacSound.handled(p); engine.release(p, vx, vy) }
    fun tap(p: Pet) = engine.tap(p)
    fun doubleTap(p: Pet) = engine.doubleTap(p)

    // ---- the menu ----

    fun callThemOver() = engine.getTogether()
    fun feedAll() = engine.feedAll()

    companion object {
        const val CALM_STEP = 1f / 30f
        /** The floofs on a Mac screen, compared with the phone's size for the same setting. */
        const val MAC_SCALE = 2f

        private val macApps = mapOf(
            "safari" to AppCategory.BROWSER, "google chrome" to AppCategory.BROWSER, "firefox" to AppCategory.BROWSER,
            "arc" to AppCategory.BROWSER, "microsoft edge" to AppCategory.BROWSER, "brave browser" to AppCategory.BROWSER,
            "spotify" to AppCategory.MUSIC, "whatsapp" to AppCategory.MESSAGING, "telegram" to AppCategory.MESSAGING,
            "slack" to AppCategory.MESSAGING, "discord" to AppCategory.MESSAGING, "zoom.us" to AppCategory.PHONE,
            "facetime" to AppCategory.PHONE, "claude" to AppCategory.AI, "chatgpt" to AppCategory.AI,
            "quicktime player" to AppCategory.VIDEO, "iina" to AppCategory.VIDEO, "vlc" to AppCategory.VIDEO,
            "preview" to AppCategory.READING, "books" to AppCategory.READING, "figma" to AppCategory.ART,
            "photos" to AppCategory.ART, "steam" to AppCategory.GAMES, "system settings" to AppCategory.SETTINGS,
            // the same apps on Windows, by their program's name
            "chrome" to AppCategory.BROWSER, "msedge" to AppCategory.BROWSER, "brave" to AppCategory.BROWSER,
            "opera" to AppCategory.BROWSER, "vivaldi" to AppCategory.BROWSER, "zoom" to AppCategory.PHONE,
            "ms-teams" to AppCategory.PHONE, "teams" to AppCategory.PHONE, "acrobat" to AppCategory.READING,
            "acrord32" to AppCategory.READING, "sumatrapdf" to AppCategory.READING, "systemsettings" to AppCategory.SETTINGS,
            "microsoft.photos" to AppCategory.ART, "photoshop" to AppCategory.ART, "wmplayer" to AppCategory.VIDEO,
            "video.ui" to AppCategory.VIDEO, "epicgameslauncher" to AppCategory.GAMES,
        )

        fun categoryOf(app: String): AppCategory = macApps[app.lowercase()] ?: AppCategory.of(app)

        /** The free friends on a Mac (the phone's free packs), for the first run. */
        fun starterSquad(): List<Member> {
            val pack = Packs.byId("midnight") ?: Packs.all.first()
            return pack.members.take(4)
        }
    }
}

/** The app's own fonts (the phone's), loaded from the app's resources. */
object Fonts {
    private fun load(name: String): Typeface? = runCatching {
        Life::class.java.getResourceAsStream("/$name")?.use { Typeface.fromBytes(it.readBytes()) }
    }.getOrNull()

    val fredoka: Typeface? by lazy { load("fredoka_semibold.ttf") ?: load("fredoka.ttf") }
}
