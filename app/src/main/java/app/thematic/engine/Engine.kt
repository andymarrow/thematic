package app.thematic.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import app.thematic.character.CharacterRenderer
import app.thematic.character.Eyes
import app.thematic.character.Hat
import app.thematic.character.Member
import app.thematic.character.Mouth
import app.thematic.character.Personality
import app.thematic.character.Prop
import app.thematic.character.PropPainter
import app.thematic.character.Species
import app.thematic.character.Spot
import app.thematic.world.Tie
import app.thematic.world.Ties
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * The little world simulation: positions, physics, behaviours and reactions for a
 * squad of characters. Used by both the real overlay and the in-app live preview.
 */
class Engine(val world: World, private val apps: AppInfoSource) {

    interface AppInfoSource {
        fun icon(pkg: String): Bitmap?
        fun label(pkg: String): String?
    }

    data class Config(
        val scale: Float = 1f,
        val inApps: InApps = InApps.HIDE,
        val atHome: AtHome = AtHome.SPOTS,
        val disabled: Set<Act> = emptySet(),
        val favorites: List<String> = DEFAULT_FAVORITES,
        /** Who has their own app to sit on (member id → package), picked on the squad page. */
        val homeApps: Map<String, String> = emptyMap(),
        /** A big screen (a computer): longer trips, bigger jumps, a trot when it's far, windows to visit. */
        val roomy: Boolean = false,
    )

    val renderer = CharacterRenderer()
    val fx = Fx()
    val pets = ArrayList<Pet>()
    var config = Config()

    /** Optional diagnostics hook: short notes about fades and hops (debug report). */
    var note: ((String) -> Unit)? = null

    /** Care hook: things that happened out on the phone ("eat", "pat", "tumble", "shake", "delivery", "charge"). */
    var onCare: ((Pet, String) -> Unit)? = null
    /**
     * Learned moves (the Mac's Mall): poses [Act.MOVE] for a pet, its move ([Pet.moveId]) and how far in it is (s).
     * The phone leaves it unset and never plays [Act.MOVE].
     */
    var choreo: ((Pet, app.thematic.character.Pose, Float) -> Unit)? = null
    /** Sound hook: moments the Mac answers with a soft sound (strength 0..1). The phone leaves it unset. */
    var onCue: ((Pet, Cue, Float) -> Unit)? = null
    /**
     * Seconds this engine has been running, kept as a Double: the overlay can run for days, and a Float
     * clock that big can't count a 1/60 s frame any more (animations race at double speed, then freeze).
     */
    var clock = 0.0
        private set
    /** The animation clock: the same seconds, wrapped every hour so a Float always keeps them precise. */
    val time: Float get() = (clock % ANIM_WRAP).toFloat()

    /** Tests: pretend the engine has already been running this long. */
    fun fastForward(seconds: Double) { clock += seconds }
    /** How many times [step] ran (diagnostics: an engine stepped twice a frame races). */
    var steps = 0L
        private set

    init { synchronized(alive) { alive[this] = true } }

    // phone state
    var battery = 76; private set
    var charging = false; private set
    var connected = true; private set
    var music = false; private set
    var headphones = false; private set
    var night = false; private set
    var airplane = false; private set
    var powerSave = false; private set
    private var gx = 0f
    private var gy = 1f
    private var keyboardPet: Pet? = null
    private var lastPlan = -1
    private var sinceAnyTouch = 0f
    private var morningGreeted = -1
    private var lastDrop = 0.0

    /** Preview mode: everyone sits on these spots instead of the real phone layout. */
    var pins: List<Pair<Float, Float>>? = null
    var pinSize = 0f
    /** Preview mode: loop one move forever (the "Moves" gallery). */
    var demo: Demo? = null

    /** On a stage (a battle): nobody does anything of their own accord, only what they're told. */
    var staged = false
    /** Wear the wardrobe and the season's outfits (off on a stage, where each shows its own look). */
    var dressUp = true

    class Demo(val act: Act, val prop: Prop = Prop.NONE, val text: String? = null, val tint: Int = 0)

    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22000000 }
    private val tmpRect = RectF()

    fun setTypeface(tf: Typeface?) { fx.typeface = tf; PropPainter.typeface = tf }

    private val dp get() = world.dp

    // ------------------------------------------------------------------
    // Squad
    // ------------------------------------------------------------------

    fun setSquad(members: List<Pair<Member, Spot>>) {
        val old = pets.associateBy { it.id }
        pets.clear()
        members.forEachIndexed { i, (m, spot) ->
            val p = old[m.id] ?: Pet(m, i).also { it.mode = Mode.HIDDEN; it.vis = 0f; it.appearDelay = i * 0.09f }
            p.member = m; p.look = if (dressUp) dress(m) else m.look; p.spot = spot
            p.grow = (grows[m.id] ?: 1f).coerceIn(MIN_GROW, MAX_GROW)
            pets.add(p)
        }
        lastPlan = -1
        dressSeen = dressVersion
    }

    private var dressSeen = -1

    /** Put everyone's current outfit on (the wardrobe or the season changed). */
    fun redress() {
        for (p in pets) p.look = if (dressUp) dress(p.member) else p.member.look
        dressSeen = dressVersion
    }

    fun isBusy(): Boolean = pets.any { it.mode != Mode.HIDDEN && (it.mode != Mode.PERCH || it.act != Act.IDLE && it.act != Act.SLEEP || it.vis < 1f) } || fx.active

    /** Nobody on screen and nothing animating: the host can idle. */
    fun isDormant(): Boolean = pets.all { it.mode == Mode.HIDDEN } && !fx.active

    /** Hide instantly (screen turning off): no fade needed, nobody is looking. */
    fun hideNow() {
        for (p in pets) if (p.mode != Mode.DRAG) { p.mode = Mode.HIDDEN; p.vis = 0f; p.appearDelay = 0.03f + (p.index % 6) * 0.06f }
    }

    /**
     * The phone is being *held* tilted (sideways or upside down), not just wobbling in your hand.
     * Hysteresis both ways so a shaky hand never flips it back and forth.
     */
    var tiltHeld = false
        private set
    private var tiltIn = 0f
    private var tiltOut = 0f

    private fun stepTilt(dt: Float) {
        val tilted = abs(gx) > 0.62f || gy < 0.2f
        val upright = abs(gx) < 0.42f && gy > 0.55f
        if (!tiltHeld) {
            tiltIn = if (tilted) tiltIn + dt else 0f
            if (tiltIn > 0.45f) { tiltHeld = true; tiltOut = 0f }
        } else {
            tiltOut = if (upright) tiltOut + dt else 0f
            if (tiltOut > 0.5f) {
                tiltHeld = false; tiltIn = 0f
                // everyone who fell climbs back, one after another
                var k = 0
                for (p in pets) if (p.stranded) { p.strandT = 0.15f + k * 0.22f; k++ }
            }
        }
    }

    /** Phone gravity in screen space (unit vector). */
    fun setGravity(x: Float, y: Float) {
        val l = hypot(x, y)
        if (l < 0.1f) return
        gx = gx + (x / l - gx) * 0.25f
        gy = gy + (y / l - gy) * 0.25f
    }

    // ------------------------------------------------------------------
    // Sizes
    // ------------------------------------------------------------------

    // Small by default: a charm on the status bar, a sticker on an app icon. Size presets scale these.
    private fun hangSize(p: Pet) = grown(p, 27f)
    private fun sitSize(p: Pet) = grown(p, 30f)

    /** [size], or smaller if [p] drawn that big (ears and hats too) would be taller than [maxH] pixels (0: no limit). */
    private fun fitIn(p: Pet, size: Float, maxH: Float): Float {
        if (maxH <= 0f) return size
        val perSize = bodyH(p) / p.size.coerceAtLeast(0.01f) * 1.6f
        return if (perSize <= 0f) size else min(size, maxH / perSize)
    }
    private fun clingSize(p: Pet) = grown(p, 30f)
    /** The size things shared between characters are made for (a ball, a pot, a table). */
    private fun sitSize() = 30f * dp * config.scale
    /** Two together stand as far apart, and use things as big, as the bigger of them needs. */
    private fun sitSize(a: Pet, b: Pet) = max(sitSize(a), sitSize(b))

    /**
     * [base] dp at the size picked for everyone, times this character's own size. However big someone
     * is made, they stay a little narrower than the screen and shorter than most of it, so there is
     * always somewhere for them to stand.
     */
    private fun grown(p: Pet, base: Float): Float {
        val usual = base * dp * config.scale
        if (p.grow == 1f) return usual
        val s = usual * p.grow
        if (p.grow < 1f || world.width <= 0f || world.height <= 0f) return s
        val most = min(world.width * 0.8f / renderer.bodyWidth(p.look.species), world.height * 0.62f / renderer.bodyHeight(p.look.species))
        return min(s, max(usual, most))
    }

    private var grows: Map<String, Float> = emptyMap()

    /** Each character's own size, by id, on top of the size picked for everyone (1 = the usual). */
    fun setSizes(sizes: Map<String, Float>) {
        if (sizes == grows) return
        grows = sizes
        for (p in pets) p.grow = (sizes[p.id] ?: 1f).coerceIn(MIN_GROW, MAX_GROW)
        lastPlan = -1
    }
    private fun tinySize(p: Pet): Float {
        val h = renderer.bodyHeight(p.look.species)
        val s = config.scale.coerceIn(0.7f, 1.3f)
        return (world.statusBarH * 0.6f * s / h).coerceIn(11f * dp, 26f * dp)
    }

    private fun halfW(p: Pet, size: Float = p.size) = renderer.bodyWidth(p.look.species) * size * 0.5f
    private fun bodyH(p: Pet, size: Float = p.size) = renderer.bodyHeight(p.look.species) * size
    /** How tall a creature's body is drawn right now, gifts included (for things placed around it). */
    fun heightOf(p: Pet) = bodyH(p) * p.giftScale
    fun widthOf(p: Pet) = halfW(p) * 2f * p.giftScale

    // ------------------------------------------------------------------
    // Planning: where does each character live right now?
    // ------------------------------------------------------------------

    private fun planAll() {
        val usedAnchors = HashSet<String>()
        val usedIcons = HashSet<String>()
        val usedStrip = ArrayList<FloatArray>()
        // keyboard pet
        keyboardPet = if (world.keyboardTop != null && (config.inApps == InApps.FOLLOW || !world.knowsForeground)) {
            keyboardPet?.takeIf { it in pets } ?: pets.firstOrNull { it.spot == Spot.APPS || it.spot == Spot.ROAM }
                ?: pets.firstOrNull { it.spot == Spot.NOTIFICATIONS } ?: pets.lastOrNull()
        } else null

        pins?.let { pin ->
            if (pin.isEmpty()) return
            for (p in pets) {
                val (px, py) = pin[pets.indexOf(p) % pin.size]
                p.perch = Perch.SIT; p.homeSize = pinSize; p.iconId = null
                p.homeSurf = Surf.AIR; p.homeId = null
                if (p.mode != Mode.WALK) { p.homeX = px; p.homeY = py }
                p.homeValid = true
            }
            return
        }
        val inApp = world.knowsForeground && !world.onHomeScreen
        // everyone's own seat first, then the places roamers are visiting (they never take a seat)
        for (p in pets) if (p.spot == Spot.APPS) p.iconId?.let { usedIcons += it }
        for (p in pets) {
            p.homeValid = false
            if (world.hideAll || world.landscape) continue
            if (inApp && config.inApps == InApps.HIDE) continue
            if (inApp && config.inApps == InApps.STATUS_BAR && (p.spot == Spot.APPS || p.spot == Spot.ROAM)) continue
            if (p === keyboardPet && world.keyboardTop != null) {
                p.perch = Perch.SIT
                p.homeSize = sitSize(p) * 0.85f
                p.homeX = world.width - 44f * dp
                p.homeY = world.keyboardTop!! + 4f * dp
                p.homeSurf = Surf.KEYS; p.homeId = null
                p.homeValid = true
                continue
            }
            if (world.trayBelow && p.spot != Spot.APPS && p.spot != Spot.ROAM) {
                planTray(p, usedIcons)
                if (p.homeValid) applyRoam(p, usedIcons)
                continue
            }
            when (p.spot) {
                Spot.BATTERY -> planHang(p, listOf(AnchorKind.BATTERY, AnchorKind.SIGNAL, AnchorKind.WIFI), usedAnchors)
                Spot.SIGNAL -> planHang(p, listOf(AnchorKind.WIFI, AnchorKind.SIGNAL, AnchorKind.BATTERY), usedAnchors)
                Spot.CLOCK, Spot.NOTIFICATIONS -> planStrip(p, usedStrip, usedAnchors)
                Spot.CAMERA -> planCamera(p)
                Spot.APPS -> {
                    if (world.onHomeScreen && world.appIcons.isNotEmpty()) planIcon(p, usedIcons)
                    else if (!world.onHomeScreen) planCling(p, 1)
                    // no icons found on this launcher (yet): wait on the dock line rather than not showing up at all
                    else { p.iconId = null; planFloor(p) }
                }
                Spot.ROAM -> if (world.onHomeScreen) planFloor(p) else planCling(p, -1)
            }
            if (p.homeValid) applyRoam(p, usedIcons)
        }
        spreadHangers()
        if (world.trayBelow) { spreadTray(); spreadShelves() }
    }

    /** Floofs visiting the same window's top sit side by side too; with no room left, the last one goes elsewhere. */
    private fun spreadShelves() {
        val meeting = meet?.let { setOf(it.a, it.b) } ?: emptySet()
        val byShelf = pets.filter { it.homeValid && it.homeSurf == Surf.SHELF && it !in meeting }.groupBy { it.homeId }
        for ((id, ps) in byShelf) {
            if (ps.size < 2) continue
            val s = world.shelf(id) ?: continue
            val sorted = ps.sortedBy { it.homeX }
            for (i in 1 until sorted.size) {
                val a = sorted[i - 1]; val b = sorted[i]
                val need = (halfW(a, a.homeSize) + halfW(b, b.homeSize)) * 1.45f + 2f * dp
                if (b.homeX - a.homeX >= need) continue
                val x = a.homeX + need
                if (x <= min(s.rect.right - halfW(b, b.homeSize) - 2f * dp, world.width - edgeRoom(b))) b.homeX = x
                else { b.roam = null; lastPlan = -1 }
            }
        }
    }

    /**
     * Windows' Wi-Fi, volume and battery icons sit shoulder to shoulder, narrower than a floof: keep the rightmost
     * on its icon and move each of the others over to the taskbar's edge just beside it, side by side.
     */
    private fun spreadTray() {
        // everyone along the taskbar, on its icons or its top edge. A floof's drawing (ears, tail, a hat) is about
        // 1.45 times as wide as its body: side by side, never one on another. Two friends meeting are left alone.
        val meeting = meet?.let { setOf(it.a, it.b) } ?: emptySet()
        val line = pets.filter { p -> p.homeValid && p !in meeting && (p.homeSurf == Surf.ICON || p.homeSurf == Surf.FLOOR) }
        fun need(a: Pet, b: Pet) = (halfW(a, a.homeSize) + halfW(b, b.homeSize)) * 1.45f + 2f * dp
        // the tray's own floofs (clock, battery, Wi-Fi, Start...) first, side by side from the right
        val seated = line.filter { it.spot != Spot.ROAM && it.spot != Spot.APPS }.sortedByDescending { it.homeX }
        // (a stretch nobody settles in: the floof's whole drawing clear of it)
        fun kept(p: Pet) = world.floorKeep.map { floatArrayOf(it[0] - halfW(p, p.homeSize) * 0.75f, it[1] + halfW(p, p.homeSize) * 0.75f) }
        for (i in 1 until seated.size) {
            val a = seated[i - 1]; val b = seated[i]
            if (a.homeX - b.homeX >= need(a, b)) continue
            var x = a.homeX - need(a, b)
            // (pushed into a kept stretch: on past it)
            kept(b).firstOrNull { x > it[0] && x < it[1] }?.let { x = it[0] }
            b.homeX = x.within(edgeRoom(b), world.width - edgeRoom(b))
            b.homeY = world.floorY()
            b.homeSurf = Surf.FLOOR; b.homeId = null
        }
        // visitors step aside, to the free spot along the taskbar nearest to where they meant to be; nobody is
        // pushed off their seat (nor into a kept stretch)
        val placed = ArrayList<Pet>(seated)
        for (v in line.filter { it.spot == Spot.ROAM || it.spot == Spot.APPS }.sortedBy { it.homeX }) {
            val blocked = placed.map { floatArrayOf(it.homeX - need(it, v), it.homeX + need(it, v)) } + kept(v)
            fun free(x: Float) = blocked.none { x > it[0] + 0.5f && x < it[1] - 0.5f }
            val lo = edgeRoom(v); val hi = world.width - edgeRoom(v)
            var x = v.homeX.within(lo, hi)
            if (!free(x)) blocked.flatMap { listOf(it[0], it[1]) }.filter { it in lo..hi && free(it) }.minByOrNull { abs(it - v.homeX) }?.let { x = it }
            if (abs(x - v.homeX) > 0.5f) { v.homeX = x; v.homeY = world.floorY(); v.homeSurf = Surf.FLOOR; v.homeId = null }
            placed += v
        }
    }

    /** How far from the screen's ends a floof's middle stays: on a taskbar, room for ears, tails and hats too. */
    private fun edgeRoom(p: Pet, size: Float = p.homeSize): Float =
        if (world.trayBelow) halfW(p, size) * 1.6f + 4f * dp else halfW(p, size) + 4f * dp

    /**
     * The battery, Wi-Fi and signal icons sit about 16dp apart, but a character is about 40dp wide: two
     * hanging off neighbouring icons would sit on top of each other. Keep the rightmost on its icon and
     * give each of the others its own stretch of the bar, side by side.
     */
    private fun spreadHangers() {
        val hs = pets.filter { it.homeValid && it.perch == Perch.HANG && it.homeSurf == Surf.CEIL && it.roam == null }
            .sortedByDescending { it.homeX }
        if (hs.size < 2) return
        for (i in 1 until hs.size) {
            val a = hs[i - 1]; val b = hs[i]
            val need = (halfW(a, a.homeSize) + halfW(b, b.homeSize)) * 1.1f + 2f * dp
            if (a.homeX - b.homeX < need) b.homeX = a.homeX - need
        }
        // pushed past the left edge: slide everyone back to the right
        val last = hs.last()
        val over = halfW(last, last.homeSize) + 3f * dp - last.homeX
        if (over > 0f) for (h in hs) h.homeX = min(h.homeX + over, world.width - halfW(h, h.homeSize) - 3f * dp)
    }

    /** Free roam: a visit somewhere fun overrides home for a while (see [pickRoam]). */
    private fun applyRoam(p: Pet, usedIcons: HashSet<String>) {
        val r = p.roam ?: return
        if (!world.onHomeScreen || p === keyboardPet) { p.roam = null; return }
        when (r.surf) {
            Surf.ICON -> {
                val ic = world.appIcons.firstOrNull { it.id == r.id }
                if (ic == null || ic.id in usedIcons) { p.roam = null; return }
                usedIcons += ic.id
                p.perch = Perch.SIT; p.homeSize = sitSize(p)
                p.homeX = ic.rect.centerX(); p.homeY = ic.rect.top + 5f * dp
                p.homeSurf = Surf.ICON; p.homeId = ic.id
            }
            Surf.FLOOR -> {
                p.perch = Perch.SIT; p.homeSize = sitSize(p)
                p.homeX = r.x.within(edgeRoom(p), world.width - edgeRoom(p)); p.homeY = world.floorY()
                p.homeSurf = Surf.FLOOR; p.homeId = null
            }
            Surf.CEIL -> setHang(p, r.x, world.ceilY(), 16f * dp)
            Surf.SHELF -> {
                val s = world.shelf(r.id)
                val hw = halfW(p, sitSize(p)) + 2f * dp
                if (s == null || s.rect.width() < hw * 2f + 4f * dp) { p.roam = null; return }
                p.perch = Perch.SIT; p.homeSize = fitIn(p, sitSize(p), s.maxH)
                p.homeX = r.x.within(s.rect.left + hw, s.rect.right - hw)
                // a window at the screen's end: ears and tail stay on screen too
                if (world.trayBelow) p.homeX = p.homeX.within(edgeRoom(p), world.width - edgeRoom(p))
                p.homeY = s.rect.top
                p.homeSurf = Surf.SHELF; p.homeId = s.id
            }
            else -> p.roam = null
        }
    }

    /**
     * A taskbar along the bottom (Windows): the clock, battery and Wi-Fi are in it, so whoever lives on them sits on
     * top of theirs (the clock one naps there). Someone for the notifications takes the clock if it's free, else the
     * taskbar just beside it. Nothing found: wait on the taskbar's edge near the right-hand corner.
     */
    private fun planTray(p: Pet, used: HashSet<String>) {
        val kinds = when (p.spot) {
            Spot.BATTERY -> listOf(AnchorKind.BATTERY, AnchorKind.WIFI, AnchorKind.SIGNAL)
            Spot.SIGNAL -> listOf(AnchorKind.WIFI, AnchorKind.SIGNAL, AnchorKind.BATTERY)
            Spot.NOTIFICATIONS -> listOf(AnchorKind.NOTIFS, AnchorKind.CLOCK)
            // a PC has no camera hole: the Start button is the camera floof's seat
            Spot.CAMERA -> listOf(AnchorKind.CAMERA)
            else -> listOf(AnchorKind.CLOCK)
        }
        val tray = world.appIcons.filter { it.kind != AnchorKind.APP_ICON }
        val a = kinds.firstNotNullOfOrNull { k -> tray.firstOrNull { it.kind == k && it.id !in used } }
        p.homeSize = sitSize(p)
        p.perch = if (p.spot == Spot.CLOCK) Perch.NAP else Perch.SIT
        p.iconId = null
        if (a == null) {
            // beside the clock (or the right-hand end of the taskbar) on the taskbar's top edge
            val ref = tray.firstOrNull { it.kind == AnchorKind.CLOCK }?.rect?.left ?: (world.width - 60f * dp)
            p.homeX = (ref - halfW(p) - 6f * dp).within(edgeRoom(p), world.width - edgeRoom(p))
            p.homeY = world.floorY()
            p.homeSurf = Surf.FLOOR; p.homeId = null
            p.homeValid = true
            return
        }
        used += a.id
        // an icon at the very end of the taskbar: as close to it as the screen allows
        p.homeX = a.rect.centerX().within(edgeRoom(p), world.width - edgeRoom(p))
        p.homeY = a.rect.top + 5f * dp
        p.homeSurf = Surf.ICON; p.homeId = a.id
        p.homeValid = true
    }

    /** Hang from an icon in the status bar (battery, Wi-Fi, signal). */
    private fun planHang(p: Pet, kinds: List<AnchorKind>, used: HashSet<String>) {
        var a: Anchor? = null
        for (k in kinds) {
            val c = world.status(k) ?: continue
            if (c.id !in used) { a = c; break }
        }
        if (a != null) {
            used.add(a.id)
            p.anchorId = a.id
            // both paws on the icon's lower edge: really holding it, never the empty air under it
            val gy = (a.rect.bottom - 1f * dp).coerceIn(world.statusBarH * 0.5f, world.statusBarH * 1.1f)
            setHang(p, a.rect.centerX(), gy, a.rect.width())
        } else {
            // no icon found: hang from the right side of the status bar
            p.anchorId = null
            setHang(p, world.width - (p.index + 1) * 60f * dp, world.ceilY(), 14f * dp)
        }
    }

    /**
     * A dead hang: paws side by side on the hold (about the hold's width apart), body straight below.
     * Home is where the feet are when hanging still; the grip is [Engine.hangLen] above that.
     */
    private fun setHang(p: Pet, gx: Float, gy: Float, gripW: Float) {
        val size = hangSize(p)
        p.homeSize = size
        p.perch = Perch.HANG
        p.gripHalf = (gripW / size * 0.42f).coerceIn(0.13f, 0.24f)
        p.homeX = gx.within(halfW(p, size) + 3f * dp, world.width - halfW(p, size) - 3f * dp)
        p.homeY = gy + hangLen(p, size)
        p.homeSurf = Surf.CEIL; p.homeId = null
        p.homeValid = true
    }

    /** The camera hole: hang from its lower rim (below the bar, so never on top of the clock next to it). */
    private fun planCamera(p: Pet) {
        val cut = world.cutout?.takeIf { it.top < world.statusBarH && it.width() < world.width * 0.5f }
        p.anchorId = "camera"
        if (cut != null) setHang(p, cut.centerX(), min(cut.bottom, world.statusBarH) - 0.5f * dp, min(cut.width(), 20f * dp))
        else setHang(p, world.width / 2f, world.ceilY(), 14f * dp)
    }

    /**
     * A seat in the status bar that covers nothing: not the clock, not a notification icon, not the
     * camera hole, not the rounded corners. As close to the clock (or the notifications) as it gets.
     * If the bar is full, hang under the clock instead of sitting on top of anything.
     */
    private fun planStrip(p: Pet, used: ArrayList<FloatArray>, usedAnchors: HashSet<String>) {
        val size = tinySize(p)
        val w = halfW(p, size) * 2f
        val gap = 4f * dp
        val clock = world.status(AnchorKind.CLOCK)
        var refL = clock?.rect?.left ?: (24f * dp)
        var refR = clock?.rect?.right ?: (24f * dp)
        if (p.spot == Spot.NOTIFICATIONS) {
            val left = (clock?.rect?.centerX() ?: 0f) < world.width / 2f
            val near = world.statusExtras.filter { (it.centerX() < world.width / 2f) == left }
            if (near.isNotEmpty()) { refL = min(refL, near.minOf { it.left }); refR = max(refR, near.maxOf { it.right }) }
            world.status(AnchorKind.NOTIFS)?.let { n -> if (n.rect.width() < world.width * 0.35f) { refL = min(refL, n.rect.left); refR = max(refR, n.rect.right) } }
        }
        var best = Float.NaN
        var bestD = Float.MAX_VALUE
        for (iv in stripFree(used)) {
            val lo = iv[0] + gap + w / 2f
            val hi = iv[1] - gap - w / 2f
            if (hi < lo) continue
            val cx = when {
                lo >= refR -> lo
                hi <= refL -> hi
                else -> ((refL + refR) / 2f).within(lo, hi)
            }
            val d = when { cx >= refR -> cx - refR; cx <= refL -> refL - cx; else -> 0f }
            if (d < bestD) { bestD = d; best = cx }
        }
        if (best.isNaN()) {
            val a = clock?.takeIf { it.id !in usedAnchors }
            if (a != null) usedAnchors += a.id
            setHang(p, a?.rect?.centerX() ?: (world.width * 0.3f), (a?.rect?.bottom ?: world.ceilY()) - 1f * dp, a?.rect?.width() ?: (14f * dp))
            return
        }
        used += floatArrayOf(best - w / 2f - gap, best + w / 2f + gap)
        p.homeSize = size
        p.perch = if (p.spot == Spot.CLOCK) Perch.NAP else Perch.SIT
        p.homeX = best
        p.homeY = world.statusBarH - 1f * dp
        p.homeSurf = Surf.STRIP; p.homeId = null
        p.homeValid = true
    }

    /** Stretches of the status bar with nothing drawn in them. */
    private fun stripFree(used: List<FloatArray>): List<FloatArray> {
        val margin = max(14f * dp, world.statusBarH * 0.5f)    // rounded screen corners
        var free: List<FloatArray> = listOf(floatArrayOf(margin, world.width - margin))
        fun cut(l: Float, r: Float) {
            val next = ArrayList<FloatArray>()
            for (iv in free) {
                if (r <= iv[0] || l >= iv[1]) { next += iv; continue }
                if (l > iv[0]) next += floatArrayOf(iv[0], l)
                if (r < iv[1]) next += floatArrayOf(r, iv[1])
            }
            free = next
        }
        val pad = 3f * dp
        for (a in world.statusAnchors) {
            if (a.kind == AnchorKind.NOTIFS && a.rect.width() > world.width * 0.35f) continue
            cut(a.rect.left - pad, a.rect.right + pad)
        }
        for (r in world.statusExtras) cut(r.left - pad, r.right + pad)
        world.cutout?.let { if (it.top < world.statusBarH) cut(it.left - 5f * dp, it.right + 5f * dp) }
        for (u in used) cut(u[0], u[1])
        return free
    }

    private fun planIcon(p: Pet, used: HashSet<String>) {
        val size = sitSize(p)
        val shown = world.appIcons.filter { !covered(it) && it.kind == AnchorKind.APP_ICON }
        if (shown.isEmpty()) { p.iconId?.let { used.remove(it) }; p.iconId = null; planFloor(p); return }
        p.homeSize = size
        p.perch = Perch.SIT
        var icon = shown.firstOrNull { it.id == p.iconId }
        // their own app is on this page: that's where they sit (whoever is borrowing it moves over)
        val own = config.homeApps[p.id]?.let { pkg -> shown.firstOrNull { it.pkg == pkg } }
        if (own != null && icon?.id != own.id) {
            p.iconId?.let { used.remove(it) }
            icon = own
            used.remove(own.id)
        } else if (icon != null && icon !== own && ownerOf(icon) != null) {
            // sitting on somebody else's app: give it back
            used.remove(icon.id)
            icon = null
        }
        // our icon left the screen (page swipe): stay in the same grid cell if the new page has an
        // icon there, so they ride along with the page instead of vanishing or leaping
        // (also when it lost track of the icon's id but was sitting on one: a shake, a missed read)
        if (icon == null && (p.iconId != null || p.homeSurf == Surf.ICON) && p.mode != Mode.HIDDEN) {
            p.iconId?.let { used.remove(it) }
            icon = shown.filter { it.id !in used && (ownerOf(it) == null || ownerOf(it) == p.id) }
                .minByOrNull { hypot(it.rect.centerX() - p.homeX, it.rect.top + 5f * dp - p.homeY) }
                ?.takeIf { hypot(it.rect.centerX() - p.homeX, it.rect.top + 5f * dp - p.homeY) < 40f * dp }
        }
        if (icon == null || (icon.id in used && icon.id != p.iconId)) {
            val free = shown.filter { it.id !in used && ownerOf(it) == null }
            icon = config.favorites.firstNotNullOfOrNull { f -> free.firstOrNull { it.pkg == f } }
                ?: free.getOrNull((p.index * 3) % max(1, free.size))
        }
        if (icon == null) { planCling(p, 1); return }
        used.add(icon.id)
        p.iconId = icon.id
        p.homeX = icon.rect.centerX()
        p.homeY = icon.rect.top + 5f * dp
        p.homeSurf = Surf.ICON; p.homeId = icon.id
        p.homeValid = true
    }

    /** The keyboard is up over this icon (searching from the home screen): nobody can sit there now. */
    private fun covered(ic: Anchor) = world.keyboardTop?.let { ic.rect.bottom > it - 2f * dp } == true

    /** Whose own app this icon is (someone in the squad who lives on app icons picked it), if anyone's. */
    private fun ownerOf(ic: Anchor): String? {
        if (config.homeApps.isEmpty()) return null
        for ((id, pkg) in config.homeApps) if (pkg == ic.pkg && pets.any { it.id == id && it.spot == Spot.APPS }) return id
        return null
    }

    private fun planFloor(p: Pet) {
        p.homeSize = sitSize(p)
        p.perch = Perch.SIT
        if (p.mode != Mode.WALK && !(p.homeX > 0f && p.homeY >= world.floorY() - 1f && p.homeX < world.width)) {
            p.homeX = world.width * (0.15f + 0.7f * ((p.index * 0.37f + 0.2f) % 1f))
        }
        val kt = world.keyboardTop
        p.homeY = if (kt != null) kt + 4f * dp else world.floorY()
        p.homeSurf = if (kt != null) Surf.KEYS else Surf.FLOOR; p.homeId = null
        p.homeValid = true
    }

    private fun planCling(p: Pet, side: Int) {
        val size = clingSize(p)
        p.homeSize = size
        p.perch = Perch.CLING
        p.clingSide = side
        val idx = pets.filter { it.spot == p.spot }.indexOf(p).coerceAtLeast(0)
        p.homeX = if (side == 1) world.width + 2f * dp else -2f * dp
        var y = world.height * (if (side == 1) 0.42f else 0.58f) + idx * 90f * dp
        world.keyboardTop?.let { kt -> if (y > kt - 40f * dp) y = kt - 60f * dp - idx * 80f * dp }
        p.homeY = y
        p.homeSurf = Surf.AIR; p.homeId = null
        p.homeValid = true
    }

    private val handsUp = app.thematic.character.Pose().apply { armLenL = 0.56f; armLenR = 0.56f }

    // ------------------------------------------------------------------
    // Simulation
    // ------------------------------------------------------------------

    /**
     * Advance the world by [dtIn] seconds. Frames can be long when the frame rate drops to save battery
     * (8 fps while everyone sleeps, 12 in a preview), so a long frame is split into small steps: time
     * keeps up with the clock instead of everyone moving in slow motion. A long pause (screen off, a
     * hiccup) counts as at most a quarter of a second, so nobody fast-forwards.
     */
    fun step(dtIn: Float) {
        steps++
        var left = dtIn.coerceIn(0f, 0.25f)
        do {
            val d = min(left, 0.05f)
            stepOnce(d)
            left -= d
        } while (left > 0.0005f)
    }

    private fun stepOnce(dt: Float) {
        clock += dt
        if (dressSeen != dressVersion) redress()
        fx.scale = ((if (pins != null) pinSize else sitSize()) / (42f * dp)).coerceIn(0.55f, 1.6f)
        sinceAnyTouch += dt
        stepTilt(dt)
        if (lastPlan != world.version || (clock * 2.0).toLong() != ((clock - dt) * 2.0).toLong()) {
            planAll(); lastPlan = world.version
        }
        stepStill()
        for (p in pets) if (!p.still) stepPet(p, dt)
        stepMeet(dt)
        fx.step(dt) { food -> food.target?.let { eat(it, food.prop) } }
        if (sinceAnyTouch > 60f * 25f) { sinceAnyTouch = 0f; onEvent(PhoneEvent.Bored) }
    }

    /** Freeze time: while someone's clock stands still, everyone else does too. */
    private fun stepStill() {
        val holder = pets.firstOrNull {
            it.act == Act.GIFT && gift(it) == app.thematic.character.Gift.STILL && it.actDur > 0f &&
                (it.actT / it.actDur) in 0.24f..0.8f
        }
        for (o in pets) {
            val on = holder != null && o !== holder && o.mode != Mode.HIDDEN
            if (on && !o.still) o.stillAt = time
            o.still = on
        }
    }

    private fun stepPet(p: Pet, dt: Float) {
        p.modeT += dt
        p.actT += dt
        p.sinceTouch += dt
        if (p.stayFor > 0f) p.stayFor -= dt
        if (p.travel) p.tripT += dt
        // needs (the little scenes in the app's cards are only pictures: they never get hungry or bored,
        // or a gallery left open for hours fills up with "feed me!" signs)
        if (pins == null) {
            p.hunger = (p.hunger - dt * 0.0055f).coerceIn(0f, 100f)
            p.joy = (p.joy - dt * 0.0035f).coerceIn(0f, 100f)
        }
        p.energy = if (p.act == Act.SLEEP) (p.energy + dt * 0.05f).coerceAtMost(100f) else (p.energy - dt * 0.003f).coerceAtLeast(0f)

        // visibility: soft fades only. Hidden characters keep their spot, needs and mood,
        // so leaving an app or unlocking the phone brings them straight back where they were.
        // carried off the screen (riding an icon during a page swipe) while home is back on it: don't
        // come flying in from the edge, just fade back in at home
        if (p.homeValid && p.mode != Mode.HIDDEN && p.mode != Mode.DRAG && !p.teleport && p.homeX > 0f && p.homeX < world.width &&
            (p.x < -2f * halfW(p) || p.x > world.width + 2f * halfW(p))) p.teleport = true
        // below a floor high up the screen (let go there, or the floor just moved up): fade back in at home
        if (world.floorUp && p.homeValid && p.mode != Mode.HIDDEN && p.mode != Mode.DRAG && !p.teleport && p.y > world.floorY() + 24f * dp) {
            p.teleport = true
            if (p.mode == Mode.FALL || p.mode == Mode.JUMP) { p.vx = 0f; p.vy = 0f; p.mode = Mode.PERCH; p.modeT = 0f }
        }
        val wanted = (p.homeValid && !p.teleport) || p.mode == Mode.DRAG || p.mode == Mode.FALL
        p.unwantedT = if (wanted) 0f else p.unwantedT + dt
        if (p.mode == Mode.HIDDEN) {
            if (!p.homeValid) return
            p.teleport = false
            if (p.appearDelay > 0f) { p.appearDelay -= dt; return }
            appear(p)
        } else if (!wanted && (p.unwantedT > 0.1f || p.vis < 1f)) {
            if (p.vis >= 1f) note?.invoke("fade-out ${p.member.name} (${p.spot})")
            p.vis -= dt * 6.5f
            if (p.vis <= 0f) {
                p.vis = 0f
                p.mode = Mode.HIDDEN; p.modeT = 0f; p.stranded = false; p.travel = false
                p.appearDelay = 0.02f + (p.index % 6) * 0.04f
            }
            return
        } else if (!wanted) {
            return
        }

        // what we're doing right now decides the stance (a hanger walking home stands, a sitter on the bar hangs)
        p.stance = if (p.travel || p.mode == Mode.SHIMMY || p.mode == Mode.CLIMB) when (p.surface) {
            Surf.CEIL -> Perch.HANG
            Surf.STRIP -> if (p.homeSurf == Surf.STRIP) p.perch else Perch.SIT
            else -> Perch.SIT
        } else p.perch
        // size eases towards its target (status bar <-> app icon sizes)
        if (p.travel) p.targetSize = travelSize(p) else if (p.mode != Mode.FALL && p.mode != Mode.DRAG) p.targetSize = p.homeSize
        p.size += (p.targetSize - p.size) * (1f - Math.pow(0.0005, dt.toDouble()).toFloat())
        if (p.mode == Mode.ENTER) {
            p.appear = (p.appear + dt * 4.2f).coerceAtMost(1f)
            p.vis = Fx.easeOutCubic(p.appear)
            p.x = p.homeX; p.y = p.homeY
            if (p.stance == Perch.HANG) holdBar(p, p.x, p.y - hangLen(p))
            if (p.appear >= 1f) { p.vis = 1f; p.mode = Mode.PERCH; p.modeT = 0f; p.kick(0.35f) }
        } else if (p.vis < 1f) {
            p.vis = (p.vis + dt * 4f).coerceAtMost(1f)
        }

        when (p.mode) {
            Mode.PERCH -> stepPerch(p, dt)
            Mode.WALK -> stepWalk(p, dt)
            Mode.JUMP -> stepJump(p, dt)
            Mode.FALL -> stepFall(p, dt)
            Mode.DRAG -> stepDrag(p, dt)
            Mode.CLIMB -> stepClimb(p, dt)
            Mode.SHIMMY -> stepShimmy(p, dt)
            Mode.MANTLE -> stepMantle(p, dt)
            Mode.FLOAT -> stepFloat(p, dt)
            else -> {}
        }
        stepPaws(p, dt)
        // animals rear up onto the wall in a quick, smooth turn instead of snapping round
        if (p.mode == Mode.CLIMB && p.look.breed != null) p.wallLean += (-90f * p.climbSide - p.wallLean) * min(1f, dt * 12f)
        else p.wallLean = 0f

        // act expiry & thinking
        if (p.actDur > 0f && p.actT >= p.actDur) { p.setAct(moodAct(p), 0f) }
        demo?.let { d -> if (p.act != d.act && p.mode == Mode.PERCH && p.recover <= 0f) p.setAct(d.act, 5f, d.prop, null, d.text, d.tint) }
        if (p.recover > 0f) p.recover -= dt
        p.think -= dt
        if (!staged && demo == null && p.meet == null && p.think <= 0f && p.mode == Mode.PERCH && p.recover <= 0f && !p.travel && !p.snapBack) {
            // the next look comes after the usual pause (set first, so a choice can make it longer)
            p.think = thinkDelay(p)
            if (p.actDur <= 0f || p.act == Act.IDLE) think(p)
        }
        if (p.actDur <= 0f && p.meet == null) {
            val mood = moodAct(p)
            if (mood != p.act) p.setAct(mood, 0f)
        }

        // springs
        val k = 180f; val damp = 11f
        p.squashV += (-k * p.squash - damp * p.squashV) * dt
        p.squash += p.squashV * dt
        p.squash = p.squash.coerceIn(-0.7f, 0.7f)
        p.squashV = p.squashV.coerceIn(-12f, 12f)

        // blink
        p.blinkIn -= dt
        if (p.blinkIn <= 0f) { p.blink = 1f; p.blinkIn = 2f + Random.nextFloat() * 3.5f }
        p.blink = (p.blink - dt * 7f).coerceAtLeast(0f)

        // eyes wander
        if (Random.nextFloat() < dt * 0.4f) { p.lookTX = Random.nextFloat() * 2f - 1f; p.lookTY = Random.nextFloat() * 1.4f - 0.7f }
        p.lookX += (p.lookTX - p.lookX) * min(1f, dt * 6f)
        p.lookY += (p.lookTY - p.lookY) * min(1f, dt * 6f)

        actFx(p, dt)
        if (!p.lastX.isNaN() && dt > 0f) {
            val k = min(1f, dt * 10f)
            p.velX += ((p.x - p.lastX) / dt - p.velX) * k
            p.velY += ((p.y - p.lastY) / dt - p.velY) * k
        }
        p.lastX = p.x; p.lastY = p.y
        buildPose(p)
        p.pose.dirt = p.dirt; p.pose.chub = p.chub
        bounds(p, p.bounds)
    }

    private fun travelSize(p: Pet): Float = when {
        // in a little scene everyone keeps their size: status bar and icon sizes mean nothing there
        pins != null -> p.homeSize
        p.mode == Mode.MANTLE -> p.targetSize
        p.surface == Surf.STRIP -> tinySize(p)
        p.surface == Surf.CEIL || p.surface == Surf.WALL -> hangSize(p)
        else -> sitSize(p)
    }

    /** Quietly fade in at home: no puffs, no sparkles, no pop. */
    private fun appear(p: Pet) {
        p.mode = Mode.ENTER; p.modeT = 0f; p.appear = 0f; p.vis = 0f
        p.size = p.homeSize; p.targetSize = p.homeSize
        p.x = p.homeX; p.y = p.homeY; p.vx = 0f; p.vy = 0f
        p.spin = 0f; p.squash = 0f; p.squashV = 0f; p.swingV = 0f
        p.swing = if (p.perch == Perch.HANG) atan2(gx, gy) else 0f
        p.wandered = false; p.teleport = false
        p.bubble = null
        p.travel = false; p.surface = p.homeSurf; p.surfId = p.homeId
        p.ang = 0f; p.angV = 0f; p.getUp = 0f; p.balloon = 0f; p.pull = false; p.snapBack = false
        p.stance = p.perch
        freePaws(p)
    }

    private fun stepPerch(p: Pet, dt: Float) {
        if (p.stranded) { stepStranded(p, dt); return }
        if (p.getUp > 0f) p.getUp = (p.getUp - dt * 1.7f).coerceAtLeast(0f)
        // on the way somewhere: a breath between legs (a landing squash, a dizzy moment)
        if (p.travel) {
            p.legWait -= dt
            if (p.stance == Perch.HANG) stepHang(p, dt)
            else p.swing += (atan2(gx, gy) * 0.25f - p.swing) * min(1f, dt * 4f)
            if (p.legWait <= 0f && p.getUp <= 0f) nextLeg(p)
            return
        }
        if (p.snapBack) { springHome(p, dt); return }
        val dx = p.homeX - p.x
        val dy = p.homeY - p.y
        val d = hypot(dx, dy)
        if (d > 36f * dp && p.recover <= 0f && p.getUp <= 0f) {
            // knocked off, dropped somewhere, or the spot itself moved (a new home page, more notification
            // icons): make the way there on foot, the way a real little creature would. Never a fade.
            note?.invoke("trip ${p.member.name} ${(d / dp).toInt()}dp ${p.surface}->${p.homeSurf}")
            goHome(p)
            return
        }
        // a little personal space on the floor: nobody sits inside anybody else, they shuffle over
        if (p.homeSurf == Surf.FLOOR && p.meet == null && pins == null && abs(gx) < 0.42f) {
            makeRoom(p)
            val ex = p.homeX - p.x
            if (p.surface == Surf.FLOOR && abs(ex) > 6f * dp && abs(dy) < 4f * dp && p.recover <= 0f && p.getUp <= 0f) {
                startWalk(p, p.homeX, p.homeY); return
            }
        }
        val f = 1f - Math.pow(0.0004, dt.toDouble()).toFloat()
        p.x += dx * f; p.y += dy * f

        when (p.perch) {
            Perch.HANG -> stepHang(p, dt)
            Perch.SIT -> {
                // tilt the phone and sitters slide around
                if (abs(gx) > 0.42f && p.spot == Spot.ROAM && world.onHomeScreen && p.roam == null) {
                    p.homeX = (p.homeX + gx * 260f * dp * dt).within(halfW(p), world.width - halfW(p))
                    p.facing = sign(gx)
                    if (p.act == Act.IDLE) p.setAct(Act.SURPRISED, 0.8f)
                } else if (tiltHeld && p.homeSurf == Surf.ICON && p.recover <= 0f) {
                    // the phone is held sideways: slip off the icon once, then stay down until it's upright
                    fall(p, gx * 300f * dp, -100f * dp)
                    p.stranded = true
                    onCare?.invoke(p, "tumble")
                }
                p.swing += (atan2(gx, gy) * 0.25f - p.swing) * min(1f, dt * 4f)
            }
            else -> p.swing += (atan2(gx, gy) * 0.2f - p.swing) * min(1f, dt * 4f)
        }
        // free roam: stay a while, then somewhere else (or home)
        if (p.roam != null && d < 12f * dp) {
            // told to stay (a Mac's typing buddy): the visit doesn't run out
            if (p.stayFor <= 0f) p.roamT -= dt
            if (p.roamT <= 0f) {
                if (Random.nextFloat() < 0.45f || !roamAllowed(p)) { p.roam = null; lastPlan = -1 } else pickRoam(p)
            }
        }
    }

    /**
     * If someone earlier in line already sits where [p] wants to be, move to the nearest bit of floor that's
     * free of everyone (see [roomOnFloor]).
     */
    private fun makeRoom(p: Pet) {
        var n = 0
        for (q in pets) {
            if (q === p || q.index > p.index || q.homeSurf != Surf.FLOOR || !q.homeValid || q.meet != null || q.mode == Mode.HIDDEN) continue
            if (n == roomAt.size) break
            roomAt[n] = q.homeX; roomNeed[n] = halfW(p) + halfW(q) + 6f * dp; n++
        }
        val x = roomOnFloor(p.homeX, roomAt, roomNeed, n, halfW(p) + 4f * dp, world.width - halfW(p) - 4f * dp)
        if (x == p.homeX) return
        p.roam?.let { r -> if (r.surf == Surf.FLOOR) p.roam = r.copy(x = x) }
        p.homeX = x
    }
    private val roomAt = FloatArray(16)
    private val roomNeed = FloatArray(16)

    /**
     * Hanging: a pendulum from the hold, slower for bigger characters, with a little breathing sway so
     * it's never frozen. Both paws stay on the hold.
     */
    private fun stepHang(p: Pet, dt: Float) {
        val target = atan2(gx, gy)
        val L = max(hangLen(p), 4f * dp)
        val k = 22f * sqrt(28f * dp / L)
        val drive = 0.35f * sin(time * 1.3f + p.index)
        val acc = -k * sin(p.swing - target) - 1.3f * p.swingV + drive
        p.swingV += acc * dt
        p.swing += p.swingV * dt
        holdBar(p, p.x, p.y - L)
    }

    /** Both paws on a bar at (cx, gy), side by side. A paw that's far off reaches over instead of jumping. */
    private fun holdBar(p: Pet, cx: Float, gy: Float) {
        val gh = p.gripHalf * p.size
        placePaw(p, p.pawL, cx - gh, gy)
        placePaw(p, p.pawR, cx + gh, gy)
    }

    private fun placePaw(p: Pet, paw: Paw, x: Float, y: Float) {
        if (!paw.on) { paw.hold(x, y); return }
        if (paw.reaching) { paw.tx = x; paw.ty = y; return }
        if (hypot(paw.x - x, paw.y - y) > 0.3f * p.size) paw.reach(x, y) else paw.hold(x, y)
    }

    private fun freePaws(p: Pet) { p.pawL.on = false; p.pawR.on = false }

    /** Paws moving to a new hold: lift off, travel, land on it. */
    private fun stepPaws(p: Pet, dt: Float) {
        stepPaw(p, p.pawL, dt); stepPaw(p, p.pawR, dt)
    }

    private fun stepPaw(p: Pet, paw: Paw, dt: Float) {
        if (!paw.on || !paw.reaching) return
        paw.t = min(1f, paw.t + dt / max(0.04f, paw.dur))
        val e = paw.t * paw.t * (3f - 2f * paw.t)
        paw.x = paw.fx + (paw.tx - paw.fx) * e
        paw.y = paw.fy + (paw.ty - paw.fy) * e
        val arc = sin(paw.t * PI.toFloat()) * 0.12f * p.size
        if (p.mode == Mode.CLIMB) paw.x -= p.climbSide * arc else paw.y += arc
    }

    /** Let go of the pull: the arms snap back and the body boings up under the hold. */
    private fun springHome(p: Pet, dt: Float) {
        val k = 150f; val c = 9f
        p.vx += ((p.homeX - p.x) * k - c * p.vx) * dt
        p.vy += ((p.homeY - p.y) * k - c * p.vy) * dt
        p.x += p.vx * dt; p.y += p.vy * dt
        val L = hangLen(p)
        val gxm = p.homeX; val gym = p.homeY - L
        // hang along the stretched arms
        val target = atan2(p.x - gxm, max(1f, p.y - gym))
        p.swingV += (-30f * sin(p.swing - target) - 4f * p.swingV) * dt
        p.swing += p.swingV * dt
        holdBar(p, gxm, gym)
        if (hypot(p.homeX - p.x, p.homeY - p.y) < 1.5f * dp && hypot(p.vx, p.vy) < 40f * dp) {
            p.snapBack = false; p.vx = 0f; p.vy = 0f
        }
    }

    /** Fell off while the phone is held tilted: sit where they landed, upset, until it's upright. */
    private fun stepStranded(p: Pet, dt: Float) {
        if (!tiltHeld) {
            p.strandT -= dt
            if (p.strandT <= 0f) {
                p.stranded = false
                p.setAct(Act.GIGGLE, 0.7f)
                p.recover = 0f
                // back on their feet: drop from wherever they ended up (a wall, a corner) and head home
                p.travel = true; p.tripT = 0f; p.legs = 0; p.legWait = 0.25f
                if (abs(p.y - world.floorY()) > 4f * dp) fall(p, 0f, 0f)
            }
            return
        }
        // slide gently downhill along the floor and lean into the wall
        if (p.y >= world.floorY() - 2f * dp) {
            val hw = halfW(p)
            // line up along the wall instead of piling on top of whoever got there first
            val ahead = pets.count { it !== p && (it.stranded || it.spot == Spot.ROAM) && it.mode == Mode.PERCH && it.index < p.index && abs(it.y - p.y) < 30f * dp }
            val off = ahead * hw * 1.9f
            val wall = if (gx > 0f) world.width - hw - 2f * dp - off else hw + 2f * dp + off
            if (abs(gx) > 0.3f) p.x += (wall - p.x) * min(1f, dt * 1.2f)
        }
        p.facing = if (p.homeX >= p.x) 1f else -1f
        if (p.act != Act.STUCK) p.setAct(Act.STUCK, 999f)
        p.swing += (atan2(gx, gy) * 0.35f - p.swing) * min(1f, dt * 4f)
    }

    // ------------------------------------------------------------------
    // Getting around: walk, hop, leap, climb, shimmy, pull up, float
    // ------------------------------------------------------------------

    private fun hangLen(p: Pet, size: Float = p.size) = renderer.hangLength(p.look) * size
    private fun bodyR(p: Pet) = bodyH(p) * 0.5f
    /** Where paws hold the screen's edge: just inside it, so the whole paw stays on screen. */
    private fun wallX(p: Pet, side: Int): Float {
        val inset = 0.1f * p.size + 1f * dp
        return if (side < 0) inset else world.width - inset
    }

    private fun roamAllowed(p: Pet) = world.onHomeScreen && pins == null && p !== keyboardPet && p.stayFor <= 0f &&
        (config.atHome == AtHome.FREE || p.spot == Spot.ROAM)

    /** Free roam: somewhere fun to be for a while: an app icon, a spot on the dock line, a swing from the bar. */
    private fun pickRoam(p: Pet) {
        if (!roamAllowed(p)) return
        val r = Random.nextFloat()
        val climby = p.member.personality == Personality.ENERGETIC || p.member.personality == Personality.PLAYFUL
        val taken = HashSet<String>()
        for (q in pets) if (q !== p) { q.iconId?.let { taken += it }; q.homeId?.let { taken += it } }
        val icons = world.appIcons.filter { it.id !in taken && (!world.trayBelow || it.kind == AnchorKind.APP_ICON) }
        val shelves = world.shelves.filter { it.rect.width() > 120f * dp }
        if (config.roomy && shelves.isNotEmpty() && r < 0.55f) {
            val s = shelves.random()
            val hw = halfW(p, sitSize(p)) + 4f * dp
            p.roam = Goal(Surf.SHELF, s.rect.left + hw + Random.nextFloat() * max(0f, s.rect.width() - hw * 2f), s.rect.top, s.id)
            p.roamT = 20f + Random.nextFloat() * 40f
            lastPlan = -1
            note?.invoke("roam ${p.member.name} -> SHELF")
            return
        }
        p.roam = when {
            // a swing from the bar up top (there is none when the bar is a taskbar along the bottom)
            !world.trayBelow && r < (if (climby) 0.34f else 0.18f) -> Goal(Surf.CEIL, world.width * (0.14f + Random.nextFloat() * 0.72f), world.ceilY())
            r < 0.78f && icons.isNotEmpty() -> icons.random().let { Goal(Surf.ICON, it.rect.centerX(), it.rect.top + 5f * dp, it.id) }
            else -> Goal(Surf.FLOOR, world.width * (0.1f + Random.nextFloat() * 0.8f), world.floorY())
        }
        // once there, they stay a good while: a visit, not a drive-by
        p.roamT = 16f + Random.nextFloat() * 22f
        lastPlan = -1
        note?.invoke("roam ${p.member.name} -> ${p.roam?.surf}")
    }

    /** Start a trip home (or to a roam spot). Spots that aren't on the home screen's "map" keep the old hop. */
    private fun goHome(p: Pet) {
        if (pins != null || p.homeSurf == Surf.AIR || p.stance == Perch.CLING) { jumpTo(p, p.homeX, p.homeY, spin = false); return }
        p.travel = true; p.tripT = 0f; p.legs = 0; p.legWait = 0f
        nextLeg(p)
    }

    // ------------------------------------------------------------------
    // Windows (a computer screen)
    // ------------------------------------------------------------------

    /** Per rider: the window's last step (x, y) and how hard it has been shaken lately. */
    private val rides = HashMap<String, FloatArray>()

    /**
     * The windows moved, opened or closed ([dt]: seconds since the last call). Whoever stands on one rides along;
     * shake it back and forth and they're thrown off; close it and they drop to whatever is below.
     */
    fun setShelves(next: List<Anchor>, dt: Float) {
        val old = world.shelves
        if (old.isEmpty() && next.isEmpty()) return
        val before = HashMap<String, Anchor>(old.size * 2).also { m -> for (a in old) m[a.id] = a }
        var changed = old.size != next.size
        if (!changed) for (a in next) { val b = before[a.id]; if (b == null || b.rect != a.rect) { changed = true; break } }
        val calm = Math.pow(0.25, dt.toDouble()).toFloat()
        for (r in rides.values) r[2] *= calm
        if (!changed) return
        val after = HashMap<String, Anchor>(next.size * 2).also { m -> for (a in next) m[a.id] = a }
        world.shelves = next
        for (p in pets) {
            // home is up there: it moves along, or it's gone and they find somewhere else
            if (p.homeSurf == Surf.SHELF) {
                val a = before[p.homeId]; val b = after[p.homeId]
                if (b == null) { p.roam = null; lastPlan = -1 }
                else if (a != null) {
                    val hw = halfW(p, p.homeSize) + 2f * dp
                    // (along with the window, kept on the free part of its top)
                    p.homeX = (p.homeX + (b.frame ?: b.rect).left - (a.frame ?: a.rect).left).within(b.rect.left + hw, b.rect.right - hw)
                    p.homeY = b.rect.top
                    p.roam?.let { g -> if (g.surf == Surf.SHELF && g.id == b.id) p.roam = g.copy(x = p.homeX, y = p.homeY) }
                }
            }
            if (p.surface != Surf.SHELF || (p.mode != Mode.PERCH && p.mode != Mode.WALK)) continue
            val a = before[p.surfId] ?: continue
            val b = after[p.surfId]
            if (b == null) {
                p.surface = Surf.AIR
                p.setAct(Act.SURPRISED, 0.9f)
                fall(p, 0f, 0f)
                continue
            }
            // (how far the window itself moved: the free part of its top may only have got narrower or wider)
            val dx = (b.frame ?: b.rect).left - (a.frame ?: a.rect).left
            val dy = (b.frame ?: b.rect).top - (a.frame ?: a.rect).top
            if (dx == 0f && dy == 0f) {
                if (b.frame != null && b.rect != a.rect) keepOnFree(p, b)
                continue
            }
            p.x += dx; p.y += dy; p.walkTo += dx; p.walkY += dy
            // the window got narrower under them: off the end they go
            if (p.x < b.rect.left - 2f * dp || p.x > b.rect.right + 2f * dp) { p.surface = Surf.AIR; fall(p, 0f, 0f); continue }
            val r = rides.getOrPut(p.id) { FloatArray(3) }
            val step = 6f * dp
            if ((abs(dx) > step && abs(r[0]) > step && sign(dx) != sign(r[0])) || (abs(dy) > step && abs(r[1]) > step && sign(dy) != sign(r[1]))) r[2] += 1f
            r[0] = dx; r[1] = dy
            if (r[2] > 3.2f) {
                // thrown off by the shaking, with the window's swing
                r[2] = 0f
                p.surface = Surf.AIR
                p.setAct(Act.SURPRISED, 1.2f)
                val inv = 1f / max(dt, 1f / 120f)
                fall(p, (dx * inv).coerceIn(-900f * dp, 900f * dp), (dy * inv).coerceIn(-900f * dp, 400f * dp) - 260f * dp)
            } else if (hypot(dx, dy) > 14f * dp && p.act == Act.IDLE && Random.nextFloat() < 0.04f && allowed(Act.GIGGLE)) {
                p.setAct(Act.GIGGLE, 0.8f)   // wheee
            }
        }
    }

    /**
     * The same window's top, less (or more) of it free now ([b]): one still on the free part stays put (a walk there
     * stays on it); one now behind the window in front walks back onto the free part, or hops down if there's no room
     * for them there.
     */
    private fun keepOnFree(p: Pet, b: Anchor) {
        val hw = halfW(p, sitSize(p)) + 2f * dp
        val l = b.rect.left + hw; val r = b.rect.right - hw
        // well inside the part now covered (walking out would cross the window in front): down they hop
        val out = max(l - p.x, p.x - r)
        if (r < l || out > hw * 2f) { p.surface = Surf.AIR; p.setAct(Act.SURPRISED, 0.9f); fall(p, 0f, 0f); return }
        if (out > 2f * dp) { if (p.act != Act.IDLE) p.setAct(Act.IDLE, 0f); startWalk(p, p.x.coerceIn(l, r), p.y) }
        else if (p.mode == Mode.WALK) p.walkTo = p.walkTo.coerceIn(l, r)
        p.roam?.let { g -> if (g.surf == Surf.SHELF && g.id == b.id && (g.x < l || g.x > r)) p.roam = g.copy(x = g.x.coerceIn(l, r)) }
    }

    private fun ledges(p: Pet): List<Ledge> {
        val hw = halfW(p, sitSize(p))
        val out = ArrayList<Ledge>()
        val kt = world.keyboardTop
        if (kt != null) out += Ledge(Surf.KEYS, null, kt + 4f * dp, hw + 2f * dp, world.width - hw - 2f * dp)
        else out += Ledge(Surf.FLOOR, null, world.floorY(), if (world.trayBelow) edgeRoom(p) else hw + 2f * dp, world.width - (if (world.trayBelow) edgeRoom(p) else hw + 2f * dp))
        if (world.onHomeScreen) for (ic in world.appIcons) {
            if (covered(ic)) continue
            val inset = ic.rect.width() * 0.22f
            out += Ledge(Surf.ICON, ic.id, ic.rect.top + 5f * dp, ic.rect.left + inset, ic.rect.right - inset)
        }
        for (s in world.shelves) {
            if (s.rect.width() < hw * 2f + 4f * dp) continue
            val lo = if (world.trayBelow) max(s.rect.left + hw + 2f * dp, edgeRoom(p)) else s.rect.left + hw + 2f * dp
            val hi = if (world.trayBelow) min(s.rect.right - hw - 2f * dp, world.width - edgeRoom(p)) else s.rect.right - hw - 2f * dp
            if (hi <= lo) continue
            out += Ledge(Surf.SHELF, s.id, s.rect.top, lo, hi)
        }
        return out
    }

    private fun limits(p: Pet) = Nav.Limits(
        dp = dp, width = world.width, ceilY = world.ceilY(),
        reach = (renderer.hangLength(p.look) + 0.05f) * sitSize(p), edge = halfW(p, hangSize(p)) + 4f * dp,
        maxRise = (if (config.roomy) 230f else 150f) * dp, maxGap = (if (config.roomy) 300f else 130f) * dp,
    )

    /** Decide and start the next leg of the trip, from wherever we are now. */
    private fun nextLeg(p: Pet) {
        if (!p.travel) { p.mode = Mode.PERCH; p.modeT = 0f; return }
        p.legs++
        p.mode = Mode.PERCH; p.modeT = 0f
        val goal = Goal(p.homeSurf, p.homeX, p.homeY, p.homeId)
        if (p.legs > 26 || p.tripT > (if (config.roomy) 90f else 40f)) { note?.invoke("float ${p.member.name} (long way)"); startFloat(p); return }
        if (winged(p) && p.surface != Surf.CEIL && hypot(goal.x - p.x, goal.y - p.y) > 70f * dp) { startFloat(p); return }
        val near = 3f * dp
        // "on the bar" but nowhere near it (home moved while they were busy): let go and find the way from where they are
        if (p.surface == Surf.CEIL && abs(p.y - (world.ceilY() + hangLen(p))) > 40f * dp) { letGo(p); return }
        when (p.surface) {
            Surf.CEIL -> when (goal.surf) {
                Surf.CEIL -> if (abs(p.x - goal.x) < near) arrive(p) else startShimmy(p, goal.x)
                Surf.STRIP -> if (abs(p.x - goal.x) < near) startMantle(p, 1) else startShimmy(p, goal.x)
                else -> letGo(p)
            }
            Surf.STRIP -> when (goal.surf) {
                Surf.STRIP -> when {
                    abs(p.x - goal.x) < near -> arrive(p)
                    abs(p.x - goal.x) < 70f * dp -> startWalk(p, goal.x, world.statusBarH - 1f * dp)
                    else -> startMantle(p, -1)   // far along the bar: drop down and go hand over hand underneath
                }
                Surf.CEIL -> startMantle(p, -1)
                else -> { p.surface = Surf.AIR; fall(p, (if (goal.x > p.x) 1f else -1f) * 90f * dp, -160f * dp) }
            }
            Surf.WALL, Surf.AIR -> letGo(p)
            else -> {
                val all = ledges(p)
                val from = all.firstOrNull { it.same(p.surface, p.surfId) && abs(it.y - p.y) < 8f * dp }
                    ?: all.filter { p.x >= it.l - 6f * dp && p.x <= it.r + 6f * dp && abs(it.y - p.y) < 8f * dp }.minByOrNull { abs(it.y - p.y) }
                if (from == null) {
                    // not on anything we know (the page changed under us): drop and look again
                    p.surface = Surf.AIR
                    fall(p, (world.width / 2f - p.x).sign * 60f * dp, -80f * dp)
                    return
                }
                p.surface = from.surf; p.surfId = from.id
                when (val s = Nav.plan(from, p.x, goal, all, limits(p))) {
                    Step.Arrived -> arrive(p)
                    is Step.Walk -> startWalk(p, s.x, from.y)
                    is Step.Hop -> hopTo(p, s.to, s.x)
                    is Step.Leap -> leapTo(p, s.x)
                    is Step.Climb -> startClimb(p, s.side)
                    Step.Fly -> startFloat(p)
                }
            }
        }
    }

    private fun arrive(p: Pet) {
        p.travel = false
        p.mode = Mode.PERCH; p.modeT = 0f
        p.surface = p.homeSurf; p.surfId = p.homeId
        p.wandered = false
        if (p.perch != Perch.HANG) freePaws(p)
        if (p.legs > 3 && Random.nextFloat() < 0.5f && allowed(Act.CELEBRATE)) p.setAct(Act.CELEBRATE, 0.9f)
        p.kick(1.2f)
    }

    private fun letGo(p: Pet) {
        p.surface = Surf.AIR
        fall(p, 0f, 20f * dp)
    }

    private fun walkSpeed(p: Pet) = when (p.member.personality) {
        Personality.ENERGETIC -> 125f
        Personality.SLEEPY -> 58f
        Personality.PLAYFUL -> 100f
        else -> 80f
    } * dp

    private fun startWalk(p: Pet, x: Float, y: Float) {
        p.walkTo = x; p.walkY = y
        p.walkSpeed = walkSpeed(p)
        // a big screen: anything far is a trot, then a run (the legs keep up: walkPhase follows the speed)
        if (config.roomy) p.walkSpeed *= (1f + (abs(x - p.x) - 260f * dp).coerceAtLeast(0f) / (520f * dp)).coerceAtMost(2.4f)
        p.mode = Mode.WALK; p.modeT = 0f
    }

    private fun stepWalk(p: Pet, dt: Float) {
        val dx = p.walkTo - p.x
        if (abs(dx) < 3f * dp) {
            p.mode = Mode.PERCH; p.modeT = 0f
            if (p.travel) p.legWait = 0.06f else p.homeX = p.x
            return
        }
        p.facing = sign(dx)
        // someone sitting in the way: hop over them instead of walking straight through
        if (p.travel && p.meet == null && pins == null) {
            val q = inTheWay(p, sign(dx))
            if (q != null) { hopOver(p, q, sign(dx)); return }
        }
        p.x += sign(dx) * min(abs(dx), p.walkSpeed * dt)
        p.walkPhase += dt * p.walkSpeed / (p.size * 0.12f)
        if (p.walkPhase > WALK_WRAP) p.walkPhase -= WALK_WRAP
        val ty = if (p.travel) p.walkY else p.homeY
        p.y += (ty - p.y) * min(1f, dt * 10f)
    }

    /** The one sitting just ahead on the same ledge, about to be bumped into (if the walk goes past them). */
    private fun inTheWay(p: Pet, dir: Float): Pet? {
        val hp = halfW(p)
        for (q in pets) {
            if (q === p || q.mode != Mode.PERCH || q.travel || q.vis < 1f || q.meetHidden || q.stance == Perch.HANG) continue
            if (abs(q.y - p.y) > 6f * dp) continue
            val reach = hp + halfW(q)
            val ahead = (q.x - p.x) * dir
            if (ahead <= reach * 0.5f || ahead > reach * 0.95f) continue
            if ((p.walkTo - q.x) * dir < halfW(q)) continue
            return q
        }
        return null
    }

    private fun hopOver(p: Pet, q: Pet, dir: Float) {
        val tx = q.x + dir * (halfW(q) + halfW(p) + 4f * dp)
        val land = if ((p.walkTo - tx) * dir < 0f) p.walkTo else tx
        p.landSurf = p.surface; p.landId = p.surfId
        jumpTo(p, land, p.walkY, spin = false, pre = 0.08f)
        p.jH = bodyH(q) * 0.85f + 10f * dp; p.jDur = 0.44f
        notice(q, p)
    }

    /**
     * [q] notices [p] (dropped next to them, hopping over them, waving from along the bar). How they take it
     * depends on who they are to each other.
     */
    private fun notice(q: Pet, p: Pet, strong: Boolean = false) {
        if (q.meet != null || q.mode != Mode.PERCH || q.travel || q.recover > 0f || q.vis < 1f) return
        if (q.actDur > 0f && q.act != Act.IDLE && q.act != Act.WAVE && q.act != Act.LOVE) return
        q.facing = if (p.x >= q.x) 1f else -1f
        q.lookTX = q.facing
        when (tieOf(q.id, p.id)) {
            Tie.BEEF -> { q.setAct(Act.SULK, 1.8f, text = "💢"); q.facing = -q.facing }
            Tie.RIVALS -> q.setAct(Act.SULK, 1.4f, text = "⚡")
            Tie.BEST_FRIENDS, Tie.FAMILY -> {
                q.setAct(if (strong && allowed(Act.LOVE)) Act.LOVE else Act.GIGGLE, 1.6f)
                if (strong) fx.burst(FxKind.HEART, q.headX(), q.headY(), q.size * 0.18f, 3, 60f * dp)
            }
            Tie.FRIENDS, Tie.MENTOR -> q.setAct(if (strong || !allowed(Act.WAVE)) Act.GIGGLE else Act.WAVE, 1.4f)
            null -> q.setAct(Act.SURPRISED, 0.7f)
        }
        q.kick(0.5f)
    }

    private var lastNotice = -10.0

    /** Dropped right next to someone: they notice, the dropped one answers, and sometimes it turns into something. */
    private fun landedNear(p: Pet) {
        if (pins != null || clock - lastNotice < 1.2) return
        var q: Pet? = null; var best = Float.MAX_VALUE
        for (o in pets) {
            if (o === p || o.mode != Mode.PERCH || o.travel || o.vis < 1f || o.meet != null || o.stance == Perch.HANG) continue
            val dx = abs(o.x - p.x)
            if (abs(o.y - p.y) < 30f * dp && dx < max((halfW(p) + halfW(o)) * 2.2f, 70f * dp) && dx < best) { best = dx; q = o }
        }
        q ?: return
        lastNotice = clock
        notice(q, p, strong = true)
        val tie = tieOf(p.id, q.id)
        p.facing = if (q.x >= p.x) 1f else -1f
        if (tie != null && p.act != Act.DIZZY) {
            if (tie.good) p.setAct(Act.GIGGLE, 1.4f) else p.setAct(Act.SULK, 1.8f, text = if (tie == Tie.BEEF) "😤" else "⚡")
        }
        if (meet != null || !meetAllowed(p) || !meetAllowed(q) || world.keyboardTop != null || tiltHeld) return
        val kind = when (tie) {
            Tie.BEEF -> if (Random.nextFloat() < 0.75f) Together.SCUFFLE else Together.CHAT
            Tie.RIVALS -> if (Random.nextBoolean()) Together.SCUFFLE else Together.DANCE
            Tie.BEST_FRIENDS, Tie.FAMILY -> Together.HUG
            Tie.FRIENDS -> if (Random.nextBoolean()) Together.HIGHFIVE else Together.CHAT
            Tie.MENTOR -> Together.CHAT
            null -> if (Random.nextFloat() < 0.4f) Together.HIGHFIVE else null
        } ?: return
        if (Random.nextFloat() < 0.8f) { p.travel = false; startMeet(p, q, kind, forced = true) }
    }

    /** Neighbours notice each other: a wave along the status bar, a glare at the one they can't stand. */
    private fun greet(p: Pet): Boolean {
        if (pins != null) return false
        var q: Pet? = null; var best = 150f * dp
        for (o in pets) {
            if (o === p || o.mode != Mode.PERCH || o.travel || o.vis < 1f || o.meet != null) continue
            val d = hypot(o.x - p.x, o.y - p.y)
            if (d < best) { best = d; q = o }
        }
        q ?: return false
        val tie = tieOf(p.id, q.id) ?: return false
        p.facing = if (q.x >= p.x) 1f else -1f
        p.lookTX = p.facing
        if (tie.good) { if (!allowed(Act.WAVE)) return false; p.setAct(Act.WAVE, 1.6f) }
        else p.setAct(Act.SULK, 1.8f, text = if (tie == Tie.BEEF) "💢" else "⚡")
        notice(q, p)
        return true
    }

    private fun hopTo(p: Pet, to: Ledge, x: Float) {
        p.landSurf = to.surf; p.landId = to.id
        jumpTo(p, x, to.y, spin = false, pre = 0.13f)
    }

    /** Jump straight up for the status bar and catch it at the top of the jump. */
    private fun leapTo(p: Pet, x: Float) {
        val ty = world.ceilY() + hangLen(p, hangSize(p))
        jumpTo(p, x, ty, spin = false, pre = 0.2f)
        p.leapGrab = true
        p.jDur = (0.28f + (p.y - ty) / (1100f * dp)).coerceIn(0.28f, 0.55f)
    }

    fun jumpTo(p: Pet, tx: Float, ty: Float, spin: Boolean, pre: Float = 0f) {
        freePaws(p)
        p.jx0 = p.x; p.jy0 = p.y; p.jx1 = tx; p.jy1 = ty
        val d = hypot(tx - p.x, ty - p.y)
        p.jDur = (0.32f + d / (2400f * dp)).coerceIn(0.32f, 0.95f)
        p.jH = 30f * dp + d * 0.22f + max(0f, p.y - ty) * 0.15f
        p.jumpSpin = if (spin) 1f else 0f
        p.jPre = pre; p.leapGrab = false
        p.mode = Mode.JUMP; p.modeT = 0f
        p.facing = if (abs(tx - p.x) < 1f) p.facing else if (tx >= p.x) 1f else -1f
        if (pre <= 0f) p.kick(-1.2f) else p.kick(1.4f)   // stretch now, or crouch first
    }

    private fun stepJump(p: Pet, dt: Float) {
        // anticipation: crouch (the pose squashes), then spring
        if (p.modeT < p.jPre) return
        if (p.jPre > 0f && p.modeT - dt < p.jPre) p.kick(-2f)
        val t = ((p.modeT - p.jPre) / p.jDur).coerceIn(0f, 1f)
        if (p.leapGrab) {
            // fastest at take-off, slowing right to a stop at the bar: that's where the paws catch it
            val e = 1f - (1f - t) * (1f - t)
            p.x = p.jx0 + (p.jx1 - p.jx0) * t
            p.y = p.jy0 + (p.jy1 - p.jy0) * e
        } else {
            val e = t * t * (3f - 2f * t)
            p.x = p.jx0 + (p.jx1 - p.jx0) * e
            // a floor high up the screen (a desktop's strip under its bar): small hops, ears clear of the bar
            val jh = world.capY()?.let { cap -> min(p.jH, max(4f * dp, min(p.jy0, p.jy1) - cap - bodyH(p) * 1.8f)) } ?: p.jH
            p.y = p.jy0 + (p.jy1 - p.jy0) * t - 4f * jh * t * (1f - t)
        }
        p.spin = p.jumpSpin * t * 360f
        if (t >= 1f) {
            p.mode = Mode.PERCH; p.modeT = 0f; p.spin = 0f
            if (p.leapGrab) {
                p.leapGrab = false
                p.surface = Surf.CEIL; p.surfId = null
                p.size = hangSize(p)
                holdBar(p, p.x, world.ceilY())
                p.swing = 0f; p.swingV = (p.jx1 - p.jx0).sign * 1.6f
                p.kick(1.2f)
                p.legWait = 0.3f
                return
            }
            p.wandered = false
            p.kick(2.2f)
            p.swingV += (p.jx1 - p.jx0).sign * 2f
            fx.spawn(FxKind.PUFF, p.x, p.y, p.size * 0.35f) { max = 0.35f }
            if (p.travel) { p.surface = p.landSurf; p.surfId = p.landId; p.legWait = 0.14f }
            else if (hypot(p.x - p.homeX, p.y - p.homeY) < 10f * dp) { p.surface = p.homeSurf; p.surfId = p.homeId }
        }
    }

    private fun startClimb(p: Pet, side: Int) {
        p.mode = Mode.CLIMB; p.modeT = 0f
        p.climbSide = side; p.surface = Surf.WALL; p.surfId = null
        p.size = hangSize(p)
        val wx = wallX(p, side)
        val L = hangLen(p)
        // one paw high, one at the shoulder; the first reach starts at once
        p.pawL.hold(wx, p.y - L * 0.55f)
        p.pawR.hold(wx, p.y - L * 0.9f)
        p.climbY0 = p.y; p.climbFrom = p.y; p.climbRest = 0f; p.climbRested = false
        p.facing = side.toFloat()
        climbReach(p)
        p.kick(-1f)
    }

    private fun climbTimes(p: Pet) =
        if (p.member.personality == Personality.ENERGETIC) floatArrayOf(0.075f, 0.11f) else floatArrayOf(0.09f, 0.13f)

    private fun climbRise(p: Pet) = 0.7f * p.size

    /** The lower paw goes up past the other, to where it will be at full stretch once the body has pulled up. */
    private fun climbReach(p: Pet) {
        val (reachT, pullT) = climbTimes(p).let { it[0] to it[1] }
        val L = hangLen(p)
        val low = if (p.pawL.y > p.pawR.y) p.pawL else p.pawR
        val ty = max(world.ceilY() + 1f * dp, p.climbY0 - climbRise(p) * 0.85f - L * 0.86f)
        low.reach(wallX(p, p.climbSide), ty, reachT + pullT * 0.35f)
        p.climbT = 0f
    }

    /**
     * Hand over hand up the screen's edge, the way a cartoon shins up a pole: reach (the body sags on the
     * other arm), pull (the body rises a hand's span, ease in and out), the legs kick in turn. A long climb
     * gets a breather halfway.
     */
    private fun stepClimb(p: Pet, dt: Float) {
        val side = p.climbSide
        val hw = halfW(p)
        val gap = if (p.look.breed != null) WALL_PIVOT * p.size + 1f * dp else hw + 0.14f * p.size
        val bodyX = if (side < 0) gap else world.width - gap
        p.x += (bodyX - p.x) * min(1f, dt * 8f)
        p.facing = side.toFloat()
        p.swing += (0f - p.swing) * min(1f, dt * 6f)
        val L = hangLen(p)
        val top = world.ceilY() + L
        val (reachT, pullT) = climbTimes(p).let { it[0] to it[1] }
        if (p.climbRest > 0f) {
            // hold on with both paws, legs dangling, puff
            p.climbRest -= dt
            p.climbU = 0f
            if (p.climbRest <= 0f) { p.setAct(moodAct(p), 0f); climbReach(p) }
            return
        }
        p.climbT += dt
        if (p.climbT < reachT) {
            p.climbU = p.climbT / reachT * 0.4f
            p.y = p.climbY0 + 0.04f * p.size * sin(p.climbT / reachT * PI.toFloat())
        } else {
            val u = ((p.climbT - reachT) / pullT).coerceIn(0f, 1f)
            p.climbU = 0.4f + 0.6f * u
            val e = u * u * (3f - 2f * u)
            val to = max(top, p.climbY0 - climbRise(p))
            p.y = p.climbY0 + (to - p.climbY0) * e
            p.walkPhase = (p.walkPhase.toInt()).toFloat() + e      // legs swap once per pull
            if (u >= 1f) {
                p.climbY0 = p.y
                p.walkPhase = p.walkPhase.toInt().toFloat() + 1f
                if (p.y <= top + 0.5f) {
                    // made it: hands go onto the bar's edge, a little swing, and hang there
                    p.y = top
                    p.surface = Surf.CEIL; p.surfId = null
                    holdBar(p, p.x, world.ceilY())
                    p.swing = 0f; p.swingV = -side * 2.4f
                    p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.3f
                    p.kick(1f)
                    return
                }
                val total = p.climbFrom - top
                if (!p.climbRested && total > world.height * 0.45f && p.y < p.climbFrom - total * 0.5f &&
                    p.member.personality != Personality.ENERGETIC) {
                    p.climbRested = true
                    p.climbRest = 0.9f
                    p.setAct(Act.TIRED, 0.9f)
                    return
                }
                climbReach(p)
            }
        }
        if (p.modeT > 40f) letGo(p)
    }

    private fun startShimmy(p: Pet, x: Float) {
        p.mode = Mode.SHIMMY; p.modeT = 0f
        p.walkTo = x
        if (!p.pawL.on || !p.pawR.on) holdBar(p, p.x, world.ceilY())
    }

    /** Hand over hand along the underside of the status bar. */
    private fun stepShimmy(p: Pet, dt: Float) {
        val L = hangLen(p)
        val ceil = world.ceilY()
        val dx = p.walkTo - p.x
        val dir = if (dx >= 0f) 1f else -1f
        p.facing = dir
        val reaching = p.pawL.reaching || p.pawR.reaching
        val base = (if (p.member.personality == Personality.ENERGETIC) 125f else 95f) * dp
        p.x += dir * min(abs(dx), (if (reaching) base * 0.5f else base) * dt)
        // settle under the hands, never faster than a quick pull-up
        val pull = 240f * dp * dt
        p.y += ((ceil + L - p.y) * min(1f, dt * 8f)).coerceIn(-pull, pull)
        // the body trails the hands a little and rocks with each pull
        val lean = -dir * 0.14f
        p.swingV += (-26f * sin(p.swing - lean) - 3f * p.swingV) * dt
        p.swing += p.swingV * dt
        p.walkPhase += dt * 7f
        if (p.walkPhase > WALK_WRAP) p.walkPhase -= WALK_WRAP
        val stride = 0.5f * p.size
        if (!reaching) {
            val back = if ((p.pawL.x - p.pawR.x) * dir < 0f) p.pawL else p.pawR
            if ((p.x - back.x) * dir > stride * 0.35f) { back.reach(p.x + dir * stride * 0.6f, ceil); p.swingV += dir * 0.5f }
        }
        if (abs(dx) < 2f * dp && !reaching) {
            p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.12f
        }
    }

    private fun startMantle(p: Pet, dir: Int) {
        p.mode = Mode.MANTLE; p.modeT = 0f; p.mantleDir = dir
        p.mantleX = p.x
        p.mantleY0 = p.y
        p.mantleY1 = if (dir > 0) world.statusBarH - 1f * dp else world.ceilY() + hangLen(p, hangSize(p))
        if (dir < 0) holdBar(p, p.x, world.ceilY())
        p.kick(if (dir > 0) -1.2f else 1f)
    }

    /** Pull up into the status bar (or lower down from it to hang underneath). */
    private fun stepMantle(p: Pet, dt: Float) {
        val dur = 0.7f
        val t = (p.modeT / dur).coerceAtMost(1f)
        val up = p.mantleDir > 0
        // slow effortful start, quick finish (and a tiny hop up into the seat)
        val e = if (up) t * t * (3f - 2f * t) else 1f - (1f - t) * (1f - t)
        p.x += (p.mantleX - p.x) * min(1f, dt * 10f)
        p.y = p.mantleY0 + (p.mantleY1 - p.mantleY0) * e - (if (up) sin(t * PI.toFloat()) * 4f * dp else 0f)
        p.targetSize = if (up == (t > 0.55f)) tinySize(p) else hangSize(p)
        p.swing += (0f - p.swing) * min(1f, dt * 8f)
        val ceil = world.ceilY()
        if (up) { if (t < 0.72f) holdBar(p, p.mantleX, ceil) else freePaws(p) } else holdBar(p, p.mantleX, ceil)
        if (t >= 1f) {
            p.mode = Mode.PERCH; p.modeT = 0f
            p.surface = if (up) Surf.STRIP else Surf.CEIL; p.surfId = null
            if (up) freePaws(p)
            p.kick(1.5f); p.legWait = 0.12f
        }
    }

    /** Heroes fly. Everyone else ties on a balloon. */
    private fun hasCape(p: Pet) = app.thematic.character.Outfits.hasCape(p.look)
    private fun gift(p: Pet) = p.giftNow ?: p.look.breed?.gift ?: app.thematic.character.Gift.NONE
    private val roaming = setOf(
        app.thematic.character.Gift.TELEPORT, app.thematic.character.Gift.ZOOM, app.thematic.character.Gift.TINY,
        app.thematic.character.Gift.QUAKE, app.thematic.character.Gift.COPIES, app.thematic.character.Gift.GIANT,
        app.thematic.character.Gift.STRETCH, app.thematic.character.Gift.FLOAT, app.thematic.character.Gift.STONE, app.thematic.character.Gift.SHAPESHIFT, app.thematic.character.Gift.STARFALL,
    )
    private fun winged(p: Pet) = p.look.breed?.winged == true

    private fun startFloat(p: Pet) {
        p.mode = Mode.FLOAT; p.modeT = 0f
        freePaws(p)
        p.balloon = 0f
        p.flyCape = hasCape(p)
        p.flyWings = !p.flyCape && winged(p)
        floatTarget(p)
        p.vx = 0f; p.vy = 0f
        p.surface = Surf.AIR
    }

    /** Where the balloon is headed: home as it is now, since home can move while they're up there. */
    private fun floatTarget(p: Pet) {
        p.floatX = p.homeX
        p.floatY = if (p.homeSurf == Surf.CEIL || p.homeSurf == Surf.STRIP) world.ceilY() + hangLen(p, hangSize(p)) else p.homeY
    }

    private fun stepFloat(p: Pet, dt: Float) {
        if (p.flyWings) { stepWings(p, dt); return }
        if (!p.flyCape && p.balloon < 1f) {
            // blowing it up first
            p.balloon = min(1f, p.balloon + dt * 1.6f)
            if (p.balloon < 1f) return
        }
        floatTarget(p)
        val dx = p.floatX - p.x; val dy = p.floatY - p.y
        val d = hypot(dx, dy)
        val top = (if (p.flyCape) 560f else 170f) * dp
        val sp = min(top, 30f * dp + d * (if (p.flyCape) 3f else 1.5f))
        if (d > 0.5f) {
            val a = min(1f, dt * (if (p.flyCape) 4f else 2f))
            p.vx += (dx / d * sp - p.vx) * a
            p.vy += (dy / d * sp - p.vy) * a
        }
        p.x += p.vx * dt; p.y += p.vy * dt
        if (!p.flyCape) p.x += sin(time * 1.9f + p.index) * 10f * dp * dt
        if (abs(p.vx) > 6f * dp) p.facing = sign(p.vx)
        p.swing += ((-p.vx / (900f * dp)).coerceIn(-0.4f, 0.4f) - p.swing) * min(1f, dt * 3f)
        if (d < 4f * dp || p.modeT > 12f) {
            if (!p.flyCape) {
                val b = balloonAt(p)
                fx.spawn(FxKind.BALLOON, b[0], b[1], p.size * 0.3f) {
                    vy = -90f * dp; vx = p.facing * 25f * dp; max = 3.2f; color = balloonColor(p)
                }
            }
            p.balloon = 0f; p.vx = 0f; p.vy = 0f
            // out of time and still far off: fade in at home rather than jump there
            if (d > 6f * dp) { p.teleport = true; return }
            p.x = p.floatX; p.y = p.floatY
            when (p.homeSurf) {
                Surf.CEIL, Surf.STRIP -> {
                    p.surface = Surf.CEIL; p.surfId = null
                    holdBar(p, p.x, world.ceilY())
                    p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.3f
                }
                else -> { p.surface = p.homeSurf; p.surfId = p.homeId; p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.1f; p.kick(1.6f) }
            }
        }
    }


    /** Winged flight: lift off with a few strong beats, glide most of the way, flutter down to land. */
    private fun stepWings(p: Pet, dt: Float) {
        floatTarget(p)
        val dx = p.floatX - p.x; val dy = p.floatY - p.y
        val d = hypot(dx, dy)
        p.floatD = d
        // a gentle arc: climb a little first, then come down onto the spot
        val up = if (p.modeT < 0.6f) -120f * dp else 0f
        val top = 340f * dp
        val sp = min(top, 40f * dp + d * 2.2f)
        if (d > 0.5f) {
            val a = min(1f, dt * 2.6f)
            p.vx += (dx / d * sp - p.vx) * a
            p.vy += (dy / d * sp + up - p.vy) * a
        }
        p.x += p.vx * dt; p.y += p.vy * dt
        if (abs(p.vx) > 8f * dp) p.facing = sign(p.vx)
        p.swing += (0f - p.swing) * min(1f, dt * 3f)
        if (d < 3f * dp || p.modeT > 12f) {
            p.vx = 0f; p.vy = 0f; p.flyWings = false
            if (d > 6f * dp) { p.teleport = true; return }
            p.x = p.floatX; p.y = p.floatY
            when (p.homeSurf) {
                Surf.CEIL, Surf.STRIP -> {
                    p.surface = Surf.CEIL; p.surfId = null
                    holdBar(p, p.x, world.ceilY())
                    p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.3f
                }
                else -> { p.surface = p.homeSurf; p.surfId = p.homeId; p.mode = Mode.PERCH; p.modeT = 0f; p.legWait = 0.1f; p.kick(1.2f) }
            }
        }
    }

    /** A creature shows its gift: thunder, a hover, a blink of stars... */
    private fun useGift(p: Pet) {
        val g = gift(p)
        if (g == app.thematic.character.Gift.NONE) return
        // the gifts that move it about need a seat, not a handhold
        val seated = p.mode == Mode.PERCH && p.stance != Perch.HANG && p.stance != Perch.CLING
        if (!seated && g in roaming) { p.nextGift = clock + 20.0 + Random.nextDouble() * 20.0; return }
        val dur = when (g) {
            app.thematic.character.Gift.THUNDER -> 3.4f
            app.thematic.character.Gift.RAIN -> 5f
            app.thematic.character.Gift.BLINK -> 2.6f
            app.thematic.character.Gift.FLY -> 3.4f
            app.thematic.character.Gift.SPARKS -> 2.6f
            app.thematic.character.Gift.VANISH -> 4.4f
            app.thematic.character.Gift.TELEPORT -> 3.8f
            app.thematic.character.Gift.GIANT -> 3.6f
            app.thematic.character.Gift.TINY -> 3.6f
            app.thematic.character.Gift.SHIELD -> 3.2f
            app.thematic.character.Gift.ZOOM -> 2.4f
            app.thematic.character.Gift.QUAKE -> 2.4f
            app.thematic.character.Gift.HEAL -> 3f
            app.thematic.character.Gift.LIFT -> 3.8f
            app.thematic.character.Gift.ECHO -> 2.2f
            app.thematic.character.Gift.STILL -> 3.4f
            app.thematic.character.Gift.CLOVER -> 2.8f
            app.thematic.character.Gift.FIREFLIES -> 3.8f
            app.thematic.character.Gift.CHARM -> 2.6f
            app.thematic.character.Gift.STRETCH -> 2.6f
            app.thematic.character.Gift.FLOAT -> 3.4f
            app.thematic.character.Gift.STONE -> 3.2f
            app.thematic.character.Gift.STARFALL -> 3f
            app.thematic.character.Gift.SHAPESHIFT -> 3.2f
            else -> 3.6f
        }
        if (g == app.thematic.character.Gift.SHAPESHIFT) p.shapeNo = p.shapeNo % 3 + 1
        if (g == app.thematic.character.Gift.FLOAT) p.teleDx = (if (p.x < world.width * 0.5f) 1f else -1f) * min(1.1f * p.size, world.width * 0.25f)
        if (g == app.thematic.character.Gift.TELEPORT) {
            // pops up a good way off, towards the side with more room, on the same line
            val w = world.width
            val d = w * (0.26f + Random.nextFloat() * 0.14f)
            val tx = (p.x + if (p.x < w * 0.5f) d else -d).coerceIn(w * 0.1f, w * 0.9f)
            p.teleDx = tx - p.x
        }
        p.setAct(Act.GIFT, dur)
        p.giftStep = 0
        p.nextGift = clock + 50.0 + Random.nextDouble() * 70.0
        p.kick(1.2f)
    }

    private val balloonPt = FloatArray(2)

    /** Where the balloon floats (centre), above the paw holding its string. */
    private fun balloonAt(p: Pet): FloatArray {
        val s = p.size
        balloonPt[0] = p.x + p.facing * 0.45f * s + sin(time * 1.7f + p.index) * 0.08f * s
        balloonPt[1] = p.y - (bodyH(p) / s + 0.95f) * s
        return balloonPt
    }

    private fun balloonColor(p: Pet): Int = when (p.index % 4) {
        0 -> 0xFFFF6B8B.toInt(); 1 -> 0xFF7FB2FF.toInt(); 2 -> 0xFFFFC93C.toInt(); else -> 0xFF7ED37F.toInt()
    }

    // ------------------------------------------------------------------
    // Falling: a squishy ball that bounces off app icons, rolls and tumbles
    // ------------------------------------------------------------------

    fun fall(p: Pet, vx: Float, vy: Float) {
        p.ang = if (p.mode == Mode.DRAG) -p.swing else 0f
        freePaws(p)
        p.vx = vx; p.vy = vy
        p.wandered = true
        p.mode = Mode.FALL; p.modeT = 0f
        p.restT = 0f; p.bounces = 0; p.impact = 0f; p.getUp = 0f
        p.angV = vx / max(bodyR(p), 1f) * 0.3f + (Random.nextFloat() - 0.5f) * 2f
        p.balloon = 0f; p.pull = false; p.snapBack = false
        p.surface = Surf.AIR
        p.byHand = false
        // dropped right inside an icon: fall through it instead of popping out sideways
        p.ghost.clear()
        if (world.onHomeScreen) {
            val r = bodyR(p)
            for (ic in world.appIcons) if (iconHit(ic, p.x, p.y - r, r) != null) p.ghost += ic.id
        }
    }

    private val hitN = FloatArray(3)

    /** Pet circle vs a (round-ish) app icon: normal + depth, or null. */
    private fun iconHit(ic: Anchor, cx: Float, cy: Float, r: Float): FloatArray? {
        val ir = min(ic.rect.width(), ic.rect.height()) * 0.5f
        val dx = cx - ic.rect.centerX(); val dy = cy - ic.rect.centerY()
        val d = hypot(dx, dy)
        if (d >= r + ir || d < 0.001f) return null
        hitN[0] = dx / d; hitN[1] = dy / d; hitN[2] = r + ir - d
        return hitN
    }

    private fun stepFall(p: Pet, dt: Float) {
        // wings catch the air: a winged creature floats down instead of dropping
        val g = 2600f * dp * (if (winged(p)) 0.4f else 1f)
        val r = max(bodyR(p), 2f)
        val speed = hypot(p.vx, p.vy)
        val n = (speed * dt / (r * 0.45f)).toInt().coerceIn(1, 6)
        val h = dt / n
        var touching = false
        var floorish = false
        repeat(n) {
            p.vx += gx * g * h; p.vy += gy * g * h
            p.vx *= (1f - 0.12f * h); p.vy *= (1f - 0.05f * h)
            p.x += p.vx * h; p.y += p.vy * h
            p.ang += p.angV * h
            val c = collide(p, r)
            if (c > 0) touching = true
            if (c > 1) floorish = true
        }
        // rolling resistance on whatever is underneath
        if (floorish) { val k = 1f - min(1f, 1.6f * dt); p.vx *= k; p.angV *= k }
        p.spin = Math.toDegrees(p.ang.toDouble()).toFloat()
        val slow = hypot(p.vx, p.vy) < 45f * dp && abs(p.angV) < 2.8f
        p.restT = if (touching && slow) p.restT + dt else 0f
        if (p.restT > 0.16f || p.modeT > 9f) settle(p)
    }

    /** Keep the ball out of everything. 0 = free, 1 = touching, 2 = resting on something below. */
    private fun collide(p: Pet, r: Float): Int {
        var res = 0
        var cx = p.x; var cy = p.y - r
        val floor = world.keyboardTop?.let { it + 4f * dp } ?: world.floorY()
        if (world.keyboardTop != null && cy + r > floor + 24f * dp && p.mode != Mode.DRAG) { p.teleport = true; return 2 }
        if (cy + r > floor) { cy = floor - r; p.x = cx; p.y = cy + r; contact(p, 0f, -1f, 0.32f, r, if (world.keyboardTop != null) Surf.KEYS else Surf.FLOOR, null); res = 2 }
        val ceil = world.ceilY() + 2f * dp
        if (cy - r < ceil) { cy = ceil + r; p.x = cx; p.y = cy + r; contact(p, 0f, 1f, 0.3f, r, Surf.AIR, null); res = max(res, 1) }
        if (cx - r < 0f) { cx = r; p.x = cx; p.y = cy + r; contact(p, 1f, 0f, 0.48f, r, Surf.AIR, null); res = max(res, if (abs(gx) > 0.5f) 2 else 1) }
        if (cx + r > world.width) { cx = world.width - r; p.x = cx; p.y = cy + r; contact(p, -1f, 0f, 0.48f, r, Surf.AIR, null); res = max(res, if (abs(gx) > 0.5f) 2 else 1) }
        if (p.vy >= 0f && p.mode != Mode.DRAG) for (s in world.shelves) {
            val feet = cy + r
            if (cx < s.rect.left || cx > s.rect.right || feet < s.rect.top || feet > s.rect.top + max(6f * dp, r * 0.7f)) continue
            cy = s.rect.top - r
            p.x = cx; p.y = cy + r
            contact(p, 0f, -1f, 0.3f, r, Surf.SHELF, s.id)
            res = 2
        }
        if (world.onHomeScreen) for (ic in world.appIcons) {
            if (covered(ic)) continue
            if (ic.id in p.ghost) {
                if (iconHit(ic, cx, cy, r) == null) p.ghost.remove(ic.id)
                continue
            }
            val h = iconHit(ic, cx, cy, r) ?: continue
            val nx = h[0]; val ny = h[1]
            cx += nx * h[2]; cy += ny * h[2]
            p.x = cx; p.y = cy + r
            contact(p, nx, ny, 0.45f, r, Surf.ICON, ic.id)
            res = max(res, if (ny < -0.6f) 2 else 1)
        }
        p.x = cx; p.y = cy + r
        return res
    }

    private fun contact(p: Pet, nx: Float, ny: Float, e: Float, r: Float, surf: Surf, id: String?) {
        if (ny < -0.5f) { p.restSurf = surf; p.restId = id }
        val vn = p.vx * nx + p.vy * ny
        if (vn >= 0f) return
        val hit = -vn
        val ee = if (hit < 110f * dp) 0f else e
        p.vx -= (1f + ee) * vn * nx
        p.vy -= (1f + ee) * vn * ny
        // friction turns sliding into rolling (a solid ball: a third of the slip goes, two thirds become spin)
        val tx = -ny; val ty = nx
        val vt = p.vx * tx + p.vy * ty
        val slip = vt - p.angV * r
        val k = 0.5f
        p.vx -= slip * k / 3f * tx; p.vy -= slip * k / 3f * ty
        p.angV += slip * k * (2f / 3f) / r
        if (hit > 420f * dp) {
            p.bounces++
            p.impact = max(p.impact, hit)
            onCue?.invoke(p, Cue.LAND, ((hit - 420f * dp) / (2200f * dp)).coerceIn(0.3f, 1f))
            p.kick(min(4f, hit / (500f * dp)))
            val px = p.x - nx * r; val py = p.y - r - ny * r
            fx.spawn(FxKind.PUFF, px, py, p.size * 0.22f) { vx = tx * 60f * dp; vy = ty * 60f * dp; max = 0.35f }
            if (hit > 1700f * dp) fx.burst(FxKind.STAR, px, py, fx.d(9f * dp), 3, 180f * dp)
        }
    }

    /** Came to rest: get back on your feet (dizzy after a big one), then head home on foot. */
    private fun settle(p: Pet) {
        p.vx = 0f; p.vy = 0f
        p.mode = Mode.PERCH; p.modeT = 0f
        p.surface = p.restSurf; p.surfId = p.restId
        if (p.surface == Surf.AIR) p.surface = Surf.FLOOR
        val a = (p.ang - (2.0 * PI).toFloat() * Math.round(p.ang / (2.0 * PI)).toFloat())
        p.getUpFrom = a
        p.getUp = if (abs(a) > 0.12f) 1f else 0f
        p.ang = 0f; p.angV = 0f; p.spin = 0f
        p.swing = 0f
        val big = p.impact > 1500f * dp || p.bounces >= 4
        if (tiltHeld) p.stranded = true
        if (big && !p.stranded) { p.setAct(Act.DIZZY, 2f); p.recover = 2.2f } else p.recover = 0.5f
        p.legWait = if (big) 2.2f else 0.5f
        // floor dwellers just live where they land
        if (p.homeSurf == Surf.FLOOR && p.surface == Surf.FLOOR && p.roam == null) { p.homeX = p.x; p.homeY = world.floorY() }
        // put on a window's top (a computer's screen): that's their place for a while, not a stop on the way home
        if (p.byHand && config.roomy && p.surface == Surf.SHELF && !p.stranded && pins == null) stayOnShelf(p)
        p.byHand = false
        // a little scene (card, care room) has no map to walk: the perch step hops them home instead
        p.travel = pins == null && !p.stranded && hypot(p.homeX - p.x, p.homeY - p.y) > 10f * dp
        if (p.travel) { p.tripT = 0f; p.legs = 0 }
        p.restSurf = Surf.AIR; p.restId = null
        if (!p.stranded) landedNear(p)
    }

    /**
     * Let go onto a window's top: they visit it a good while (as after [leapOnto]), riding along when it moves,
     * then go back to their own spot; a window too narrow to sit on, or one that closes, sends them home sooner.
     */
    private fun stayOnShelf(p: Pet) {
        val sh = world.shelf(p.surfId) ?: return
        val hw = halfW(p, sitSize(p)) + 2f * dp
        if (sh.rect.width() < hw * 2f + 4f * dp) return
        val x = p.x.within(sh.rect.left + hw, sh.rect.right - hw)
        p.roam = Goal(Surf.SHELF, x, sh.rect.top, sh.id)
        // put there by someone: no friend calls them away for the first half minute or so, then a visit's while
        p.stayFor = max(p.stayFor, 30f + Random.nextFloat() * 15f)
        p.roamT = 30f + Random.nextFloat() * 30f
        p.homeX = x; p.homeY = sh.rect.top; p.homeSurf = Surf.SHELF; p.homeId = sh.id; p.homeValid = true
        lastPlan = -1
        note?.invoke("stay ${p.member.name} -> SHELF")
    }

    private fun wallHit(p: Pet) {
        if (abs(p.vx) > 900f * dp) fx.burst(FxKind.STAR, p.x, p.y - bodyH(p) * 0.6f, fx.d(10f * dp), 4, 220f * dp)
    }

    // ------------------------------------------------------------------
    // Touch
    // ------------------------------------------------------------------

    fun petAt(x: Float, y: Float): Pet? {
        for (i in pets.indices.reversed()) {
            val p = pets[i]
            if (p.mode == Mode.HIDDEN || p.vis < 0.5f) continue
            if (p.bounds.contains(x, y)) return p
        }
        return null
    }

    private var tapCount = 0
    private var lastTap = 0.0

    fun tap(p: Pet) {
        touched(p)
        if (clock - lastTap < 1.2) tapCount++ else tapCount = 1
        lastTap = clock
        p.kick(3.5f)
        if (p.hunger < 45f) { feed(p); return }
        if (p.act == Act.SLEEP) {
            p.setAct(Act.SURPRISED, 1.2f)
            fx.spawn(FxKind.EXCLAIM, p.headX(), overHead(p, 14f * dp), fx.d(22f * dp)) { max = 1f }
            onCue?.invoke(p, Cue.POKE, 0.7f)
            return
        }
        if (tapCount == 1 && gift(p) != app.thematic.character.Gift.NONE && p.act != Act.GIFT && p.mode == Mode.PERCH &&
            allowed(Act.GIFT) && Random.nextFloat() < 0.35f) {
            useGift(p)
            p.joy = (p.joy + 4f).coerceAtMost(100f)
            onCare?.invoke(p, "pat")
            onCue?.invoke(p, Cue.POKE, 1f)
            return
        }
        if (tapCount >= 3) {
            p.setAct(Act.LOVE, 2.2f)
            fx.burst(FxKind.HEART, p.headX(), p.headY(), fx.d(14f * dp), 6, 160f * dp)
            onCue?.invoke(p, Cue.LOVE, 1f)
        } else {
            onCue?.invoke(p, Cue.POKE, 1f)
            p.setAct(Act.GIGGLE, 1.1f)
            repeat(2) { fx.spawn(FxKind.HEART, p.headX() + (Random.nextFloat() - 0.5f) * 30f * dp, p.headY(), fx.d(12f * dp)) { vy = -90f * dp; max = 1.1f } }
        }
        p.joy = (p.joy + 4f).coerceAtMost(100f)
        onCare?.invoke(p, "pat")
    }

    fun doubleTap(p: Pet) {
        touched(p)
        if (p.mode == Mode.PERCH && p.stance != Perch.HANG && p.stance != Perch.CLING) {
            p.setAct(Act.SPIN, 0.9f)
            jumpTo(p, p.x, p.y, spin = true)
            p.jH = 70f * dp
            onCue?.invoke(p, Cue.HOP, 1f)
        } else {
            p.swingV += 6f
            p.setAct(Act.CELEBRATE, 1.2f)
        }
        fx.burst(FxKind.STAR, p.headX(), p.headY(), fx.d(12f * dp), 5, 200f * dp)
    }

    fun pickUp(p: Pet, x: Float, y: Float) {
        touched(p)
        // grabbed while hanging on: the paws keep holding and the arms stretch (see stepDrag)
        val hanging = p.stance == Perch.HANG && (p.mode == Mode.PERCH || p.mode == Mode.SHIMMY) && p.pawL.on && p.pawR.on
        p.travel = false; p.stranded = false; p.getUp = 0f; p.balloon = 0f; p.snapBack = false
        if (!hanging) freePaws(p)
        p.pull = hanging
        p.mode = Mode.DRAG; p.modeT = 0f
        p.wandered = true; p.teleport = false; p.vis = max(p.vis, 0.6f)
        p.dragX = x; p.dragY = y; p.dragPrevX = x
        // hold the body where the finger landed (clamped to the body), not snapped to the head
        p.grabOff = (p.y - y).coerceIn(bodyH(p) * 0.25f, bodyH(p) * 1.02f)
        onCue?.invoke(p, Cue.GRAB, 1f)
        p.setAct(if (p.joy > 50f) Act.GIGGLE else Act.SURPRISED, 0f)
        p.kick(-2f)
    }

    fun dragTo(p: Pet, x: Float, y: Float) {
        p.dragX = x; p.dragY = y
    }

    private fun stepDrag(p: Pet, dt: Float) {
        val tx = p.dragX
        val ty = p.dragY + p.grabOff
        val vx = (p.dragX - p.dragPrevX) / max(dt, 0.001f)
        p.dragPrevX = p.dragX
        p.dragVx += (vx - p.dragVx) * min(1f, dt * 10f)
        p.x += (tx - p.x) * min(1f, dt * 22f)
        p.y += (ty - p.y) * min(1f, dt * 22f)
        var target = atan2(gx, gy) - (p.dragVx / (3000f * dp)).coerceIn(-1.2f, 1.2f)
        if (p.pull) {
            // still holding on: noodle arms from the hold to the body. Past ~2x their reach the paws slip off.
            val gxm = (p.pawL.x + p.pawR.x) / 2f
            val gym = (p.pawL.y + p.pawR.y) / 2f
            val shoulderY = p.y - renderer.shoulderHeight(p.look) * p.size
            val stretch = hypot(p.x - gxm, shoulderY - gym) / p.size
            val rest = renderer.hangLength(p.look) - renderer.shoulderHeight(p.look)
            if (stretch > rest * 2.3f + 0.35f) {
                // boing! let go
                p.pull = false
                freePaws(p)
                p.kick(3.5f)
                p.swingV += (if (p.x > gxm) -1f else 1f) * 3f
                fx.burst(FxKind.STAR, gxm, gym + 4f * dp, fx.d(9f * dp), 4, 170f * dp)
                p.setAct(Act.SURPRISED, 0.9f)
            } else {
                // the body lines up along the stretched arms; the more stretch, the more worried the face
                target = atan2(p.x - gxm, max(1f, p.y - gym))
                if (stretch > rest * 1.6f && p.act != Act.SURPRISED) p.setAct(Act.SURPRISED, 0f)
            }
        }
        p.swingV += (-16f * sin(p.swing - target) - 2.2f * p.swingV) * dt
        p.swing += p.swingV * dt
    }

    fun release(p: Pet, vx: Float, vy: Float) {
        val maxV = 5200f * dp
        val l = hypot(vx, vy)
        val k = if (l > maxV) maxV / l else 1f
        if (l > 1100f * dp) onCue?.invoke(p, Cue.FLING, ((l - 1100f * dp) / (3000f * dp)).coerceIn(0.35f, 1f))
        if (p.pull) {
            // never let go: the arms snap back and the body boings up under the hold
            p.pull = false
            p.mode = Mode.PERCH; p.modeT = 0f
            p.vx = vx * k * 0.15f; p.vy = vy * k * 0.15f
            p.snapBack = true
            p.setAct(Act.GIGGLE, 0.9f)
            return
        }
        // a big screen: wherever they were visiting, they've been carried off now (where they land decides)
        if (config.roomy) { p.roam = null; p.stayFor = 0f; lastPlan = -1 }
        // dropped right onto someone: the two of them get together (whatever their spots)
        if (l < 1600f * dp) someoneUnder(p)?.let { q -> if (pairUp(p, q, vx * k, vy * k)) return }
        // dropped gently onto an app: icon sitters move in there, roamers visit for a while
        if (l < 900f * dp && world.onHomeScreen && (p.spot == Spot.APPS || p.spot == Spot.ROAM || config.atHome == AtHome.FREE)) {
            val ic = world.appIcons.firstOrNull { ic ->
                p.x >= ic.rect.left && p.x <= ic.rect.right && p.y >= ic.rect.top - 40f * dp && p.y <= ic.rect.top + ic.rect.height() * 0.6f &&
                    pets.none { q -> q !== p && (q.iconId == ic.id || q.homeId == ic.id) }
            }
            if (ic != null) {
                if (p.spot == Spot.APPS) { p.iconId = ic.id; p.roam = null }
                else { p.roam = Goal(Surf.ICON, ic.rect.centerX(), ic.rect.top + 5f * dp, ic.id); p.roamT = 25f }
                lastPlan = -1
                p.landSurf = Surf.ICON; p.landId = ic.id
                jumpTo(p, ic.rect.centerX(), ic.rect.top + 5f * dp, spin = false)
                p.jH = 10f * dp; p.jDur = 0.24f
                p.setAct(Act.GIGGLE, 0.8f)
                return
            }
        }
        // let go right next to its hold: grab it again
        if (p.perch == Perch.HANG && l < 900f * dp && hypot(p.x - p.homeX, p.y - p.homeY) < 34f * dp) {
            p.mode = Mode.PERCH; p.modeT = 0f
            p.surface = Surf.CEIL; p.snapBack = true; p.vx = 0f; p.vy = 0f
            holdBar(p, p.homeX, p.homeY - hangLen(p))
            return
        }
        p.setAct(if (l > 1400f * dp) Act.SURPRISED else Act.IDLE, 0f)
        fall(p, vx * k, vy * k)
        p.byHand = true
    }

    private fun touched(p: Pet) { p.sinceTouch = 0f; sinceAnyTouch = 0f }

    private fun feed(p: Pet) {
        val foods = listOf(Prop.FISH, Prop.COOKIE, Prop.ONIGIRI, Prop.STRAWBERRY, Prop.CARROT, Prop.ICECREAM)
        val food = when (p.look.species) {
            Species.CAT, Species.BUNNY, Species.BEAR, Species.DOG, Species.OTTER, Species.HAMSTER,
            Species.CAPYBARA, Species.RED_PANDA -> app.thematic.character.Foods.favourite(p.look.species)
            else -> foods.random()
        }
        fx.spawn(FxKind.FOOD, p.headX() + (Random.nextFloat() - 0.5f) * 40f * dp, max(0f, p.headY() - 220f * dp), p.size * 0.4f) {
            prop = food; target = p; vy = 0f; vr = 3f; max = 4f
        }
        p.setAct(Act.SURPRISED, 0.8f)
        p.lookTY = -1f
    }

    private fun eat(p: Pet, food: Prop) {
        onCare?.invoke(p, "eat")
        p.hunger = (p.hunger + 40f).coerceAtMost(100f)
        p.joy = (p.joy + 10f).coerceAtMost(100f)
        p.setAct(Act.EAT, 2.6f, food)
        p.kick(2f)
        fx.burst(FxKind.CRUMB, p.headX(), p.headY() + bodyH(p) * 0.4f, fx.d(10f * dp), 6, 120f * dp)
    }

    fun feedAll() { pets.forEach { if (it.mode != Mode.HIDDEN) feed(it) } }

    // ------------------------------------------------------------------
    // Care page: the host asks for one specific moment
    // ------------------------------------------------------------------

    /** Drop this snack from above; they catch it and eat. */
    fun serve(p: Pet, food: Prop) {
        touched(p)
        fx.spawn(FxKind.FOOD, p.headX() + (Random.nextFloat() - 0.5f) * 24f * dp, max(0f, p.headY() - 150f * dp), p.size * 0.4f) {
            prop = food; target = p; vy = 0f; vr = 3f; max = 4f
        }
        p.setAct(Act.SURPRISED, 0.7f)
        p.lookTY = -1f
    }

    /** Play a reaction now (bath, workout, too full, play…). */
    /** Shows a learned move ([choreo] poses it) for [dur] seconds. */
    fun performMove(p: Pet, id: String, dur: Float) {
        touched(p)
        p.moveId = id
        p.setAct(Act.MOVE, dur)
        p.kick(1.4f)
    }

    /** Shows one of the rare creatures' tricks on anyone; false if they can't right now (held, hanging, mid-air). */
    fun performGift(p: Pet, g: app.thematic.character.Gift): Boolean {
        if (g == app.thematic.character.Gift.NONE || p.mode != Mode.PERCH) return false
        touched(p)
        val before = p.nextGift
        p.giftNow = g
        useGift(p)
        if (p.act != Act.GIFT) { p.giftNow = null; p.nextGift = before; return false }
        // their own gift keeps its own timing
        p.nextGift = before
        return true
    }

    fun perform(p: Pet, a: Act, dur: Float, prop: Prop = Prop.NONE) {
        touched(p)
        if (a == Act.GIFT && gift(p) != app.thematic.character.Gift.NONE) { useGift(p); return }
        p.setAct(a, dur, prop)
        p.kick(1.6f)
    }

    /** Someone sitting about on a ledge or the floor, free to be called over: not on a trip, hanging, held or busy. */
    fun idleSitter(p: Pet): Boolean =
        p.mode == Mode.PERCH && !p.travel && p.stance == Perch.SIT && p.meet == null && p.vis >= 0.99f && !p.meetHidden

    /** Where [p] could walk to on what they stand on, as (left, right) in px; null if there's no room. */
    fun walkRange(p: Pet): Pair<Float, Float>? {
        val room = strollRoom(p) ?: return null
        val hw = halfW(p) + 2f * dp
        return if (room.r - room.l > hw * 2f) (room.l + hw) to (room.r - hw) else null
    }

    /**
     * Walk along what they stand on to [x], as far as it goes, at a run if [run]. For the desktop's own games
     * (coming after the pointer, over to the window you're typing in). Returns whether they set off.
     */
    fun strollTo(p: Pet, x: Float, run: Boolean = false): Boolean {
        if (!idleSitter(p)) return false
        val (l, r) = walkRange(p) ?: return false
        val tx = x.coerceIn(l, r)
        if (abs(tx - p.x) < 6f * dp) return false
        touched(p)
        startWalk(p, tx, p.y)
        if (run) p.walkSpeed *= 1.9f
        return true
    }

    /** Keep a walk started by [strollTo] heading for [x] (something moving, like the pointer). */
    fun steerTo(p: Pet, x: Float) {
        if (p.mode != Mode.WALK || p.travel) return
        val (l, r) = walkRange(p) ?: return
        p.walkTo = x.coerceIn(l, r)
    }

    /**
     * A leap onto a shelf (a window's top on a Mac) that becomes their place for now: they land at [x] on it and
     * treat it as home, so they stay rather than walk back to where they were.
     */
    fun leapOnto(p: Pet, shelfId: String, x: Float): Boolean {
        if (!idleSitter(p)) return false
        val sh = world.shelf(shelfId) ?: return false
        val hw = halfW(p) + 4f * dp
        if (sh.rect.width() < hw * 2f) return false
        val tx = x.coerceIn(sh.rect.left + hw, sh.rect.right - hw)
        touched(p)
        // the shelf is where they're visiting now: the planner keeps them there (and moves them with the window)
        p.roam = Goal(Surf.SHELF, tx, sh.rect.top, shelfId)
        p.roamT = max(p.roamT, 20f)
        p.homeX = tx; p.homeY = sh.rect.top; p.homeSurf = Surf.SHELF; p.homeId = shelfId; p.homeValid = true
        p.landSurf = Surf.SHELF; p.landId = shelfId
        p.facing = if (tx >= p.x) 1f else -1f
        jumpTo(p, tx, sh.rect.top, spin = false, pre = 0.2f)
        return true
    }

    /** A pounce: a crouch and a short leap along what they stand on, landing at [x]. */
    fun pounce(p: Pet, x: Float) {
        if (p.mode != Mode.PERCH && p.mode != Mode.WALK) return
        if (p.travel || p.stance != Perch.SIT) return
        val (l, r) = walkRange(p) ?: return
        touched(p)
        p.landSurf = p.surface; p.landId = p.surfId
        p.facing = if (x >= p.x) 1f else -1f
        jumpTo(p, x.coerceIn(l, r), p.y, spin = false, pre = 0.16f)
    }

    /** One workout jump, straight up and back down. */
    fun hop(p: Pet, heightDp: Float = 46f) {
        touched(p)
        if (p.mode != Mode.PERCH) return
        jumpTo(p, p.homeX, p.homeY, spin = false)
        p.jH = heightDp * dp; p.jDur = 0.42f
        p.setAct(Act.WORKOUT, 1.6f)
    }

    /** Effects around a pet: soap bubbles while scrubbing, water when rinsing, sparkles when clean. */
    fun bubbles(p: Pet, n: Int = 2) {
        repeat(n) {
            val bx = p.x + (Random.nextFloat() - 0.5f) * p.size * 0.9f
            val by = p.y - Random.nextFloat() * bodyH(p) * 0.9f
            fx.spawn(FxKind.BUBBLE, bx, by, p.size * (0.12f + Random.nextFloat() * 0.12f)) {
                vy = -(30f + Random.nextFloat() * 40f) * dp; vx = (Random.nextFloat() - 0.5f) * 30f * dp; max = 1.1f + Random.nextFloat() * 0.8f
            }
        }
    }

    fun rinse(p: Pet) {
        repeat(18) {
            val wx = p.x + (Random.nextFloat() - 0.5f) * p.size * 1.2f
            fx.spawn(FxKind.TEAR, wx, p.y - bodyH(p) * (1.4f + Random.nextFloat() * 0.8f), p.size * (0.2f + Random.nextFloat() * 0.1f)) {
                vy = (260f + Random.nextFloat() * 160f) * dp; gravity = 700f * dp; max = 0.55f + Random.nextFloat() * 0.3f
            }
        }
        if (p.act != Act.BATH) p.setAct(Act.BATH, 1.5f)
    }

    fun sparkle(p: Pet, kind: FxKind = FxKind.SPARK, n: Int = 7) {
        fx.burst(kind, p.headX(), p.y - bodyH(p) * 0.5f, p.size * 0.16f, n, 200f * dp)
    }

    // ------------------------------------------------------------------
    // Together: two friends meet up on the floor and do something (free roam)
    // ------------------------------------------------------------------

    /** The meet-up happening right now (one at a time keeps it readable, and cheap). */
    var meet: Meet? = null
        private set
    private var nextMeetAt = 30.0
    private val togetherPaint = TogetherPainter()
    /** How close two friends are (0..100). The app reads this from the care store. */
    var bondOf: (String, String) -> Int = { a, b ->
        val pa = pets.firstOrNull { it.id == a }?.member?.personality
        val pb = pets.firstOrNull { it.id == b }?.member?.personality
        if (pa != null && pb != null) Social.start(tieOf(a, b), pa, pb) else 40
    }
    /** Who they are to each other, from their stories: friends, family, rivals, beef (null: they've only just met). */
    var tieOf: (String, String) -> Tie? = { a, b -> Ties.between(a, b)?.tie }

    /** Meet-ups happen on the home screen, in every mode (on their spots they only go when brought together). */
    private fun meetAllowed(p: Pet) = world.onHomeScreen && pins == null && p !== keyboardPet && p.stayFor <= 0f
    /** Something happened between two friends: (a, b, what, one line for the story log, it went well). */
    var onTogether: ((Pet, Pet, Together, String, Boolean) -> Unit)? = null

    private fun canMeet(p: Pet) = p.mode == Mode.PERCH && !p.travel && p.vis >= 1f && p.recover <= 0f && !p.snapBack &&
        p.meet == null && !p.stranded && p !== keyboardPet && p.getUp <= 0f && p.balloon <= 0f

    /**
     * Now and then a friend comes over to play. In free roam that's often; on their spots it's every few
     * minutes: they pop down from the battery or the clock, see someone (usually someone they have a
     * story with, good or bad), and go back up.
     */
    private fun maybeMeet(p: Pet): Boolean {
        if (meet != null || clock < nextMeetAt || !meetAllowed(p) || !canMeet(p) || !spontaneousMeets) return false
        if (world.keyboardTop != null || tiltHeld) return false
        var best: Pet? = null; var bestScore = -1f
        for (q in pets) {
            if (q === p || !meetAllowed(q) || !canMeet(q)) continue
            // people with a story together (good or bad) find each other more often than strangers do
            val s = bondOf(p.id, q.id) + Random.nextFloat() * 60f + (if (tieOf(p.id, q.id) != null) 35f else 0f)
            if (s > bestScore) { bestScore = s; best = q }
        }
        val q = best ?: return false
        return startMeet(p, q, null, forced = false)
    }

    /** Tests that check where everyone sits can switch the spontaneous visits off. */
    var spontaneousMeets = true

    /**
     * Where two who get together meet, decided the moment they do (before they're there: two already side by side
     * begin straight away). The computer app moves it off a dock's icons; the phone leaves it unset.
     */
    var placeMeet: ((Meet) -> Unit)? = null

    /**
     * "Get together" from the app: the two with the strongest story (best friends, or beef) who are out
     * on the home screen meet right now. False if nobody's free (or there's only one of them).
     */
    fun getTogether(): Boolean {
        if (pins != null || world.keyboardTop != null || tiltHeld) return false
        meet?.let { endMeet(it, null) }
        val ready = pets.filter { meetAllowed(it) && it.mode != Mode.HIDDEN && it.mode != Mode.DRAG && it.vis >= 0.9f && it.homeValid }
        if (ready.size < 2) return false
        var best: Pair<Pet, Pet>? = null; var bestScore = -1f
        for (i in ready.indices) for (j in i + 1 until ready.size) {
            val a = ready[i]; val b = ready[j]
            val sc = when (tieOf(a.id, b.id)) {
                Tie.BEST_FRIENDS, Tie.BEEF -> 100f; Tie.FAMILY, Tie.RIVALS -> 80f; Tie.FRIENDS, Tie.MENTOR -> 60f; null -> 20f
            } + Random.nextFloat() * 50f +
                // on a computer's big screen: friends who are apart, so you see them come together
                (if (config.roomy && world.width > 0f) (abs(a.x - b.x) / world.width).coerceAtMost(0.5f) * 160f else 0f)
            if (sc > bestScore) { bestScore = sc; best = a to b }
        }
        val (a, b) = best ?: return false
        for (p in listOf(a, b)) { p.stranded = false; p.recover = 0f; p.getUp = 0f; p.balloon = 0f; p.snapBack = false }
        return startMeet(a, b, kindFor(a, b), forced = true)
    }

    /** What two people do when you put them together: their story decides (beef never hugs). */
    private fun kindFor(a: Pet, b: Pet): Together? = when (tieOf(a.id, b.id)) {
        Tie.BEEF -> if (Random.nextFloat() < 0.75f) Together.SCUFFLE else Together.CHAT
        Tie.RIVALS -> listOf(Together.FOOTBALL, Together.DANCE, Together.SCUFFLE).random()
        Tie.BEST_FRIENDS, Tie.FAMILY -> listOf(Together.HUG, Together.HUG, Together.COOK, Together.COFFEE).random()
        Tie.FRIENDS -> listOf(Together.HIGHFIVE, Together.CHAT, Together.FOOTBALL, Together.TAG).random()
        Tie.MENTOR -> Together.CHAT
        null -> null
    }

    /** Whoever the dropped one was let go on top of (any stance: hanging, sitting, walking). */
    private fun someoneUnder(p: Pet): Pet? {
        val pcy = p.y - bodyH(p) * 0.5f
        var best: Pet? = null; var bd = Float.MAX_VALUE
        for (q in pets) {
            if (q === p || q.mode == Mode.HIDDEN || q.mode == Mode.DRAG || q.vis < 0.5f || q.meetHidden) continue
            val d = hypot(q.x - p.x, q.y - bodyH(q) * 0.5f - pcy)
            if (d < (halfW(p) + halfW(q)) * 1.25f + 14f * dp && d < bd) { bd = d; best = q }
        }
        return best
    }

    /** Dropped right onto someone: they notice at once, and on the home screen the two get together. */
    private fun pairUp(p: Pet, q: Pet, vx: Float, vy: Float): Boolean {
        touched(q)
        lastNotice = clock
        notice(q, p, strong = true)
        fx.burst(FxKind.SPARK, (p.x + q.x) / 2f, min(p.y - bodyH(p), q.y - bodyH(q)), fx.d(10f * dp), 5, 160f * dp)
        if (pins != null || !meetAllowed(p) || !meetAllowed(q) || world.keyboardTop != null || tiltHeld) return false
        meet?.let { endMeet(it, null) }
        q.stranded = false; q.recover = 0f; q.getUp = 0f; q.balloon = 0f; q.snapBack = false
        p.stranded = false
        if (!startMeet(p, q, kindFor(p, q), forced = true)) return false
        fall(p, vx * 0.2f, min(vy, 0f) * 0.2f)
        note?.invoke("paired ${p.member.name}+${q.member.name}")
        return true
    }

    /** Previews and tests: two friends on screen do something together right now. */
    fun startTogether(kind: Together? = null): Boolean {
        if (meet != null || pins != null) return false
        val ready = pets.filter { canMeet(it) && it.homeValid }
        if (ready.size < 2) return false
        val a = ready.random()
        val b = ready.filter { it !== a }.random()
        return startMeet(a, b, kind, forced = true)
    }

    private fun startMeet(a: Pet, b: Pet, want: Together?, forced: Boolean): Boolean {
        if (pins != null) return false
        val tie = tieOf(a.id, b.id)
        val kind = want ?: Social.pick(a.member.personality, b.member.personality, bondOf(a.id, b.id), tie = tie)
        val s = sitSize(a, b)
        val gap = s * when (kind) {
            Together.FOOTBALL -> 1.9f
            Together.COOK, Together.COFFEE -> 0.95f
            Together.CHAT, Together.DANCE -> 0.78f
            Together.TAG -> 0.7f
            Together.HUG, Together.HIGHFIVE, Together.NAP, Together.SCUFFLE -> 0.6f
        }
        val hw = max(halfW(a, s), halfW(b, s))
        val lo = gap + hw + 8f * dp; val hi = world.width - gap - hw - 8f * dp
        if (hi <= lo) return false
        val mid = ((a.x + b.x) / 2f).within(lo, hi)
        val (l, r) = if (a.x <= b.x) a to b else b to a
        val m = Meet(l, r, kind, mid, gap)
        m.forced = forced
        m.tie = tie
        for ((p, x) in listOf(l to mid - gap, r to mid + gap)) {
            p.roam = Goal(Surf.FLOOR, x, world.floorY()); p.roamT = 999f
            p.meet = m; p.meetHidden = false; p.meetLean = 0f; p.meetLift = 0f
            if (p.act != Act.IDLE) p.setAct(Act.IDLE, 0f)
        }
        meet = m; lastPlan = -1
        placeMeet?.invoke(m)
        // the one who had the idea waves the other over (or, with beef, points them out)
        if (m.bad) a.setAct(Act.SULK, 1.4f, text = if (tie == Tie.BEEF) "💢" else "⚡") else a.setAct(Act.WAVE, 1.4f)
        note?.invoke("together $kind ${l.member.name}+${r.member.name}")
        return true
    }

    private fun arrived(p: Pet) = !p.travel && p.mode == Mode.PERCH && p.homeSurf == Surf.FLOOR &&
        abs(p.x - p.homeX) < 8f * dp && abs(p.y - p.homeY) < 8f * dp

    private fun endMeet(m: Meet, story: String?) {
        if (meet === m) meet = null
        for (p in listOf(m.a, m.b)) {
            if (p.meet === m) {
                p.meet = null; p.meetHidden = false; p.meetLean = 0f; p.meetLift = 0f
                if (p.roam != null) p.roamT = 2.5f + Random.nextFloat() * 4f
            }
        }
        lastPlan = -1
        if (story != null) {
            onTogether?.invoke(m.a, m.b, m.kind, story, m.good)
            val chatty = listOf(m.a, m.b).count { it.member.personality == Personality.PLAYFUL || it.member.personality == Personality.ENERGETIC }
            // free roam: a minute or two; on their spots they mostly stay put, so a visit every few minutes
            nextMeetAt = clock + if (config.atHome == AtHome.FREE) (70f + Random.nextFloat() * 70f) * (1f - 0.2f * chatty)
                else (120f + Random.nextFloat() * 120f) * (1f - 0.1f * chatty)
        } else nextMeetAt = clock + 20.0
    }

    private fun stepMeet(dt: Float) {
        val m = meet ?: return
        val a = m.a; val b = m.b
        val lost = a.meet !== m || b.meet !== m || a.mode == Mode.HIDDEN || b.mode == Mode.HIDDEN ||
            a.mode == Mode.DRAG || b.mode == Mode.DRAG ||
            // dropping off the status bar is part of the walk over; once they're playing, a fall means trouble
            (m.phase != 0 && (a.mode == Mode.FALL || b.mode == Mode.FALL)) ||
            a.roam == null || b.roam == null || (!world.onHomeScreen && pins == null) || world.keyboardTop != null
        if (lost) { note?.invoke("together off"); endMeet(m, null); return }
        m.t += dt
        when (m.phase) {
            0 -> {
                if (m.t > 40f) { endMeet(m, null); return }
                val ia = arrived(a); val ib = arrived(b)
                // whoever's there first waits, looking over at the other
                if (ia) { a.facing = 1f; a.lookTX = 1f }
                if (ib) { b.facing = -1f; b.lookTX = -1f }
                if (ia && ib) { m.phase = 1; m.t = 0f; m.step = 0; m.stepT = 0f; beginMeet(m) }
            }
            1 -> playMeet(m, dt)
            else -> {
                if (m.kind == Together.FOOTBALL && m.ball == 2) rollBall(m, dt)
                if (m.t >= m.dur) endMeet(m, m.story)
            }
        }
    }

    private fun face(m: Meet) { m.a.facing = 1f; m.b.facing = -1f }

    private fun beginMeet(m: Meet) {
        face(m)
        val a = m.a; val b = m.b; val s = sitSize(a, b)
        when (m.kind) {
            Together.FOOTBALL -> {
                m.holder = 0; m.ball = 0; m.kicks = 0; m.scoreA = 0; m.scoreB = 0
                m.bx = a.x + 0.34f * s; m.by = world.floorY() - ballR()
                m.stepT = 0.7f
                a.setAct(Act.PLAY, 99f); b.setAct(Act.PLAY, 99f)
            }
            Together.COOK -> { a.setAct(Act.STIR, 99f); b.setAct(Act.THINK, 99f); m.dur = 3.6f }
            Together.COFFEE -> { a.setAct(Act.POUR, 99f); b.setAct(Act.PLAY, 99f); m.dur = 2.6f }
            Together.HUG -> { a.setAct(Act.HUG, 99f); b.setAct(Act.HUG, 99f); m.dur = 3.6f }
            Together.SCUFFLE -> { a.setAct(Act.SURPRISED, 99f); b.setAct(Act.SURPRISED, 99f); m.dur = 0.5f }
            Together.TAG -> { m.it = 1; m.runDir = -1f; a.setAct(Act.CHASE, 99f); b.setAct(Act.CHASE, 99f); m.dur = 9f; b.setAct(Act.CHASE, 99f, text = "tag!") }
            Together.DANCE -> { a.setAct(Act.DANCE, 99f); b.setAct(Act.DANCE, 99f); m.dur = 6f }
            Together.HIGHFIVE -> { a.setAct(Act.IDLE, 0f); b.setAct(Act.IDLE, 0f); m.dur = 1.4f }
            Together.NAP -> { a.setAct(Act.SLEEP, 99f); b.setAct(Act.SLEEP, 99f); m.dur = 11f }
            Together.CHAT -> { m.dur = 7f; m.stepT = 0f }
        }
        a.kick(0.4f); b.kick(0.4f)
    }

    private fun ballR() = sitSize() * 0.15f

    /** Move a friend along the floor during a meet-up (the planner re-reads the roam goal twice a second). */
    private fun meetMove(p: Pet, x: Float) {
        val cx = x.within(halfW(p) + 4f * dp, world.width - halfW(p) - 4f * dp)
        p.homeX = cx
        p.roam?.let { r -> if (r.surf == Surf.FLOOR) p.roam = r.copy(x = cx) }
    }

    private fun after(m: Meet, dur: Float, story: String) { m.phase = 2; m.t = 0f; m.dur = dur; m.story = sceneFor(m) ?: story }

    /** A moment from their story that fits what just happened (the story log reads like a book, not a list). */
    private fun sceneFor(m: Meet): String? {
        val t = m.tie ?: return null
        if (m.good != t.good || Random.nextFloat() < 0.35f) return null
        val all = Ties.between(m.a.id, m.b.id)?.scenes?.filter { it.kind == m.kind }.orEmpty()
        return if (all.isEmpty()) null else all[Random.nextInt(all.size)].text
    }

    private fun playMeet(m: Meet, dt: Float) {
        val a = m.a; val b = m.b; val s = sitSize(a, b)
        val an = a.member.name; val bn = b.member.name
        when (m.kind) {
            Together.FOOTBALL -> playFootball(m, dt)
            Together.COOK -> {
                face(m)
                if (m.t > m.dur && m.step == 0) {
                    m.step = 1; m.t = 0f
                    a.setAct(Act.PLAY, 99f); b.setAct(Act.TASTE, 99f)
                } else if (m.step == 1 && m.t > 1.3f) {
                    m.good = Random.nextFloat() < 0.72f
                    if (m.good) {
                        b.setAct(Act.LOVE, 2.6f); a.setAct(Act.CELEBRATE, 2.2f)
                        fx.burst(FxKind.HEART, b.headX(), b.headY(), b.size * 0.2f, 4, 70f * dp)
                        after(m, 2.6f, "$an cooked soup for $bn. $bn loved it!")
                    } else {
                        b.setAct(Act.SURPRISED, 2.2f, text = "🌶️"); a.setAct(Act.GIGGLE, 2.2f)
                        fx.burst(FxKind.PUFF, b.headX(), b.headY() - b.size * 0.2f, b.size * 0.25f, 5, 60f * dp)
                        after(m, 2.4f, "$an made $bn a VERY spicy soup 🌶️")
                    }
                } else if (m.step == 0 && Random.nextFloat() < dt * 3f) {
                    fx.spawn(FxKind.PUFF, m.cx + (Random.nextFloat() - 0.5f) * s * 0.3f, world.floorY() - s * 0.45f, s * 0.12f) { vy = -40f * dp; max = 1.1f; color = 0xFFFFFFFF.toInt() }
                }
            }
            Together.COFFEE -> {
                face(m)
                if (m.step == 0 && m.t > m.dur) {
                    m.step = 1; m.t = 0f
                    a.setAct(Act.SIP, 99f, Prop.COFFEE); b.setAct(Act.SIP, 99f, Prop.COFFEE)
                } else if (m.step == 1 && m.t > 4.5f) {
                    a.setAct(Act.LOVE, 1.8f); b.setAct(Act.GIGGLE, 1.8f)
                    after(m, 2f, "$an made coffee for $bn ☕")
                }
            }
            Together.HUG -> {
                face(m)
                // step in close, squeeze, sway together
                val close = (m.t / 0.6f).coerceAtMost(1f)
                meetMove(a, m.cx - m.gap + (m.gap - halfW(a) * 0.75f) * close)
                meetMove(b, m.cx + m.gap - (m.gap - halfW(b) * 0.75f) * close)
                a.meetLean = 9f * close; b.meetLean = -9f * close
                if (Random.nextFloat() < dt * 2.5f) fx.spawn(FxKind.HEART, m.cx + (Random.nextFloat() - 0.5f) * s * 0.4f, a.headY() - s * 0.1f, s * 0.2f) { vy = -55f * dp; max = 1.2f }
                if (m.t > m.dur) {
                    a.meetLean = 0f; b.meetLean = 0f
                    meetMove(a, m.cx - m.gap * 0.8f); meetMove(b, m.cx + m.gap * 0.8f)
                    a.setAct(Act.LOVE, 1.6f); b.setAct(Act.LOVE, 1.6f)
                    after(m, 1.6f, "$an and $bn had a big hug")
                }
            }
            Together.SCUFFLE -> {
                when (m.step) {
                    0 -> {
                        // a running start at each other
                        val u = (m.t / m.dur).coerceAtMost(1f)
                        meetMove(a, m.cx - m.gap * (1f - u * 0.8f)); meetMove(b, m.cx + m.gap * (1f - u * 0.8f))
                        if (m.t > m.dur) {
                            m.step = 1; m.t = 0f
                            a.meetHidden = true; b.meetHidden = true
                            fx.burst(FxKind.PUFF, m.cx, world.floorY() - s * 0.4f, s * 0.3f, 6, 120f * dp)
                        }
                    }
                    1 -> {
                        if (Random.nextFloat() < dt * 6f) fx.spawn(FxKind.STAR, m.cx + (Random.nextFloat() - 0.5f) * s * 1.2f, world.floorY() - s * (0.3f + Random.nextFloat() * 0.6f), s * 0.16f) {
                            vx = (Random.nextFloat() - 0.5f) * 160f * dp; vy = -90f * dp; gravity = 260f * dp; max = 0.7f
                        }
                        if (Random.nextFloat() < dt * 1.5f) fx.spawn(FxKind.EXCLAIM, m.cx + (Random.nextFloat() - 0.5f) * s, world.floorY() - s * 1.0f, s * 0.2f) { vy = -40f * dp; max = 0.6f }
                        if (m.t > 3.2f) {
                            m.step = 2; m.t = 0f
                            a.meetHidden = false; b.meetHidden = false
                            meetMove(a, m.cx - m.gap); meetMove(b, m.cx + m.gap)
                            a.x = a.homeX; b.x = b.homeX
                            a.setAct(Act.DIZZY, 99f); b.setAct(Act.DIZZY, 99f)
                            a.kick(1.2f); b.kick(1.2f)
                            fx.burst(FxKind.PUFF, m.cx, world.floorY() - s * 0.4f, s * 0.3f, 5, 90f * dp)
                        }
                    }
                    else -> if (m.t > 1.6f) {
                        face(m)
                        val grumpy = listOf(a, b).firstOrNull { it.member.personality == Personality.GRUMPY }
                        m.good = grumpy == null || Random.nextFloat() < 0.5f
                        if (m.bad && (m.tie == Tie.BEEF || Random.nextFloat() < 0.6f)) {
                            // no making up: backs to each other, arms crossed
                            m.good = false
                            a.setAct(Act.SULK, 2.8f, text = "💢"); b.setAct(Act.SULK, 2.8f, text = "😤")
                            a.facing = -1f; b.facing = 1f
                            meetMove(a, m.cx - m.gap * 1.2f); meetMove(b, m.cx + m.gap * 1.2f)
                            after(m, 2.8f, if (m.tie == Tie.BEEF) "$an and $bn got into it again. Neither one is saying sorry" else "$an and $bn squared up. Call it a draw… for now")
                        } else if (m.bad) {
                            a.setAct(Act.HIGHFIVE, 1.2f); b.setAct(Act.HIGHFIVE, 1.2f)
                            after(m, 1.8f, "$an and $bn scrapped, then shook on it. Grudgingly")
                        } else if (m.good) {
                            a.setAct(Act.HUG, 1.8f); b.setAct(Act.HUG, 1.8f)
                            meetMove(a, m.cx - halfW(a) * 0.8f); meetMove(b, m.cx + halfW(b) * 0.8f)
                            after(m, 2f, "$an and $bn had a play fight… then made up")
                        } else {
                            val g = grumpy!!
                            g.setAct(Act.SULK, 2.4f); g.facing = if (g === a) -1f else 1f
                            m.other(g).setAct(Act.GIGGLE, 2.4f)
                            after(m, 2.4f, "$an and $bn had a play fight. ${g.member.name} is still sulking")
                        }
                    }
                }
            }
            Together.TAG -> {
                val runner = if (m.it == 0) b else a
                val chaser = if (m.it == 0) a else b
                val speed = (if (runner.member.personality == Personality.ENERGETIC) 1.6f else 1.25f) * s
                val lo = halfW(runner) + 6f * dp; val hi = world.width - halfW(runner) - 6f * dp
                meetMove(runner, runner.homeX + m.runDir * speed * dt)
                if (runner.homeX < lo || runner.homeX > hi) { meetMove(runner, runner.homeX.within(lo, hi)); m.runDir = -m.runDir }
                runner.facing = m.runDir
                // the new "it" counts a beat before giving chase: right after a tag they stand on the
                // same spot, and a faster chaser would keep passing the runner, both spinning round
                if (m.stepT <= 0f) {
                    val gap = runner.homeX - chaser.homeX
                    val toward = if (abs(gap) > 4f * dp) sign(gap) else chaser.facing
                    meetMove(chaser, chaser.homeX + toward * speed * 1.12f * dt)
                    chaser.facing = toward
                }
                // caught: swap
                if (abs(runner.homeX - chaser.homeX) < halfW(runner) * 1.2f && m.stepT <= 0f) {
                    m.it = 1 - m.it; m.stepT = 1.2f
                    runner.setAct(Act.CHASE, 99f, text = "tag!"); chaser.setAct(Act.CHASE, 99f)
                    runner.kick(0.8f)
                    // the new runner (who was chasing) heads away from the one who's now "it"
                    m.runDir = if (chaser.homeX >= runner.homeX) 1f else -1f
                }
                m.stepT -= dt
                if (m.t > m.dur) {
                    val last = if (m.it == 0) a else b
                    a.setAct(Act.GIGGLE, 1.8f); b.setAct(Act.GIGGLE, 1.8f)
                    meetMove(a, a.x); meetMove(b, b.x)
                    after(m, 1.8f, "$an and $bn played tag. ${last.member.name} was “it” at the end")
                }
            }
            Together.DANCE -> {
                face(m)
                if (m.t > m.dur) {
                    if (m.bad) {
                        val win = if (Random.nextBoolean()) a else b; val lose = m.other(win)
                        m.good = false
                        win.setAct(Act.CELEBRATE, 2.2f); lose.setAct(Act.SULK, 2.2f, text = "😤")
                        lose.facing = if (lose === a) -1f else 1f
                        after(m, 2.2f, "${win.member.name} won the dance-off. ${lose.member.name} wants a rematch")
                    } else {
                        a.setAct(Act.CELEBRATE, 1.6f); b.setAct(Act.CELEBRATE, 1.6f)
                        after(m, 1.6f, "$an and $bn had a dance-off")
                    }
                }
            }
            Together.HIGHFIVE -> {
                face(m)
                // crouch, jump together, palms meet at the top, land
                val u = m.t / m.dur
                val crouch = if (u < 0.3f) sin(u / 0.3f * PI.toFloat()) else 0f
                val jump = if (u in 0.3f..0.9f) sin((u - 0.3f) / 0.6f * PI.toFloat()) else 0f
                // (under a bar, on a floor high up the screen: a small hop, ears clear of the bar)
                val hop = if (world.capY() != null) 0.06f else 0.42f
                for (p in listOf(a, b)) { p.squash = 0.18f * crouch - 0.12f * jump; p.meetLift = hop * jump; p.meetLean = 0f }
                meetMove(a, m.cx - m.gap * (1f - 0.25f * jump)); meetMove(b, m.cx + m.gap * (1f - 0.25f * jump))
                if (m.step == 0 && u > 0.6f) {
                    m.step = 1
                    a.setAct(Act.HIGHFIVE, 0.5f); b.setAct(Act.HIGHFIVE, 0.5f)
                    fx.burst(FxKind.SPARK, m.cx, a.headY() - s * 0.55f, s * 0.16f, 8, 160f * dp)
                }
                if (m.t > m.dur) {
                    for (p in listOf(a, b)) { p.meetLift = 0f; p.kick(0.6f) }
                    a.setAct(Act.GIGGLE, 1.4f); b.setAct(Act.GIGGLE, 1.4f)
                    after(m, 1.4f, "$an and $bn high-fived")
                }
            }
            Together.NAP -> {
                face(m)
                a.meetLean = 10f; b.meetLean = -10f
                meetMove(a, m.cx - halfW(a) * 0.9f); meetMove(b, m.cx + halfW(b) * 0.9f)
                if (m.t > m.dur) {
                    a.meetLean = 0f; b.meetLean = 0f
                    a.setAct(Act.STRETCH, 1.8f); b.setAct(Act.YAWN, 1.8f)
                    after(m, 1.8f, "$an and $bn napped side by side")
                }
            }
            Together.CHAT -> {
                face(m)
                m.stepT -= dt
                if (m.stepT <= 0f) {
                    m.stepT = 1.5f
                    val talker = if (m.step % 2 == 0) a else b
                    val other = m.other(talker)
                    val topic = if (m.bad) listOf("💢", "😤", "🙄", "❗", "💢").random() else Social.chatTopics.random()
                    talker.setAct(Act.CHAT, 1.4f, text = topic)
                    other.setAct(if (m.bad) (if (Random.nextFloat() < 0.5f) Act.SULK else Act.SURPRISED) else if (Random.nextFloat() < 0.35f) Act.GIGGLE else Act.IDLE, 1.4f)
                    if (m.step == 0) m.story = topic
                    m.step++
                }
                if (m.t > m.dur) {
                    if (m.bad) {
                        m.good = false
                        a.setAct(Act.SULK, 2f); b.setAct(Act.SULK, 2f)
                        a.facing = -1f; b.facing = 1f
                        after(m, 2f, "$an and $bn bickered again")
                    } else {
                        a.setAct(Act.GIGGLE, 1.4f); b.setAct(Act.GIGGLE, 1.4f)
                        after(m, 1.4f, "$an told $bn all about ${m.story ?: "✨"}")
                    }
                }
            }
        }
    }

    private fun playFootball(m: Meet, dt: Float) {
        val a = m.a; val b = m.b; val s = sitSize(a, b)
        val floor = world.floorY(); val r = ballR()
        val holder = if (m.holder == 0) a else b
        val receiver = m.other(holder)
        face(m)
        when (m.ball) {
            0 -> {
                // at the holder's feet: settle it, then kick
                val fx0 = holder.x + holder.facing * 0.36f * s
                m.bx += (fx0 - m.bx) * min(1f, dt * 10f); m.by = floor - r
                m.stepT -= dt
                if (m.stepT <= 0f) {
                    holder.setAct(Act.KICK, 0.45f)
                    m.kicks++
                    // some kicks are shots that sneak past
                    m.goalShot = m.kicks >= 2 && Random.nextFloat() < (if (holder.member.personality == Personality.ENERGETIC) 0.38f else 0.3f)
                    val tx = if (m.goalShot) receiver.x + holder.facing * 1.6f * s else receiver.x - holder.facing * 0.34f * s
                    val tFly = 0.85f
                    val g = 1500f * dp * (s / (30f * dp))
                    m.bvx = (tx - m.bx) / tFly
                    m.bvy = -g * tFly / 2f * (if (m.goalShot) 0.6f else 1f) * (if (world.capY() != null) 0.35f else 1f)
                    m.ball = 1
                    holder.kick(0.5f)
                }
            }
            1 -> {
                val g = 1500f * dp * (s / (30f * dp))
                m.bvy += g * dt; m.bx += m.bvx * dt; m.by += m.bvy * dt; m.spin += m.bvx * dt / r
                if (m.by > floor - r) {
                    m.by = floor - r
                    if (abs(m.bvy) > 120f * dp) m.bvy = -m.bvy * 0.42f else m.bvy = 0f
                    m.bvx *= 0.82f
                }
                receiver.lookTX = sign(m.bx - receiver.x)
                val nearFeet = abs(m.bx - (receiver.x - holder.facing * 0.34f * s)) < s * 0.22f && m.by > floor - r * 3f
                if (!m.goalShot && nearFeet) {
                    m.ball = 0; m.holder = 1 - m.holder; m.stepT = 0.45f + Random.nextFloat() * 0.4f
                    receiver.kick(0.3f)
                } else if (m.goalShot && (m.bx < -r * 4f || m.bx > world.width + r * 4f || abs(m.bvx) < 20f * dp || abs(m.bx - receiver.x) > 1.3f * s && sign(m.bx - receiver.x) == holder.facing)) {
                    // goal!
                    if (holder === a) m.scoreA++ else m.scoreB++
                    holder.setAct(Act.CELEBRATE, 1.4f); receiver.setAct(Act.SAD, 1.2f)
                    fx.burst(FxKind.CONFETTI, holder.headX(), holder.headY(), holder.size * 0.12f, 10, 140f * dp)
                    val done = m.scoreA >= 2 || m.scoreB >= 2 || m.kicks >= 12
                    if (done) {
                        val win = if (m.scoreA >= m.scoreB) a else b
                        val lose = m.other(win)
                        val hi = max(m.scoreA, m.scoreB); val lo = min(m.scoreA, m.scoreB)
                        m.ball = 2
                        win.setAct(Act.CELEBRATE, 2.6f)
                        lose.setAct(if (lose.member.personality == Personality.GRUMPY) Act.SULK else Act.GIGGLE, 2.6f)
                        after(m, 2.8f, "${win.member.name} beat ${lose.member.name} $hi–$lo at football ⚽")
                    } else {
                        m.ball = 2; m.holder = 1 - m.holder; m.stepT = 1.6f
                    }
                }
            }
            2 -> {
                rollBall(m, dt)
                m.stepT -= dt
                if (m.stepT <= 0f) { m.ball = 0; m.stepT = 0.6f; holder.setAct(Act.PLAY, 99f); receiver.setAct(Act.PLAY, 99f) }
            }
        }
        if (m.ball != 2 && m.phase == 1 && holder.act != Act.KICK && holder.act != Act.CELEBRATE && holder.act != Act.SAD) holder.setAct(Act.PLAY, 99f)
    }

    /** After a goal the ball rolls back to whoever kicks off next. */
    private fun rollBall(m: Meet, dt: Float) {
        val holder = if (m.holder == 0) m.a else m.b
        val tx = holder.x + holder.facing * 0.36f * sitSize(m.a, m.b)
        val k = min(1f, dt * 2.2f)
        val dx = (tx - m.bx) * k
        m.bx += dx; m.spin += dx / ballR(); m.by = world.floorY() - ballR()
    }

    /** The shared thing two friends are doing (a ball, a pot, a coffee pot), drawn over both. */
    fun drawMeet(c: Canvas) {
        val m = meet ?: return
        if (m.phase == 0) return
        val s = sitSize(m.a, m.b); val floor = world.floorY()
        when (m.kind) {
            Together.FOOTBALL -> togetherPaint.ball(c, m.bx, m.by, ballR(), m.spin, floor)
            Together.COOK -> togetherPaint.pot(c, m.cx, floor, s, time, spoon = m.step == 0, soup = if (m.step == 2 || (m.phase == 2 && !m.good)) 0xFFE0523A.toInt() else 0xFFF0A040.toInt())
            Together.COFFEE -> {
                val pour = if (m.step == 0) ((m.t - 0.4f) / 0.8f).coerceIn(0f, 1f) * (if (m.t > m.dur - 0.5f) ((m.dur - m.t) / 0.5f).coerceIn(0f, 1f) else 1f) else 0f
                togetherPaint.jebena(c, m.cx - s * 0.12f, floor, s, pour, m.cx + s * 0.22f)
            }
            Together.SCUFFLE -> if (m.step == 1) togetherPaint.cloud(c, m.cx, floor - s * 0.5f, s * 1.1f, time, m.a.look.body, m.b.look.body)
            else -> {}
        }
    }

    // ------------------------------------------------------------------
    // Behaviour
    // ------------------------------------------------------------------

    private fun thinkDelay(p: Pet): Float {
        val base = when (p.member.personality) {
            Personality.ENERGETIC -> 3f
            Personality.PLAYFUL -> 4.5f
            Personality.SLEEPY -> 9f
            Personality.SHY -> 7f
            else -> 6f
        }
        // a bigger squad thinks a little less often each, so the screen as a whole stays as calm as with three
        val crowd = (pets.count { it.mode != Mode.HIDDEN } - 3).coerceAtLeast(0)
        return base * (0.6f + Random.nextFloat() * 0.8f) * (if (powerSave) 2f else 1f) * (1f + 0.14f * crowd)
    }

    /**
     * Whether [p] may set off somewhere now. Real pets in a group mostly sit about: only a couple of them
     * are ever on the move at once (three when there are only a few), the rest wait their turn.
     */
    private fun mayMove(p: Pet): Boolean {
        var shown = 0; var moving = 0
        for (q in pets) {
            if (q.mode == Mode.HIDDEN) continue
            shown++
            if (q !== p && (q.travel || q.meet != null || q.mode == Mode.WALK || q.mode == Mode.JUMP || q.mode == Mode.CLIMB ||
                    q.mode == Mode.SHIMMY || q.mode == Mode.MANTLE)) moving++
        }
        return moving < (if (shown <= 3) 3 else 2)
    }

    /** The ledge a sitter is on, when it's long enough for a stroll (an app icon isn't). */
    private fun strollRoom(p: Pet): Ledge? =
        ledges(p).firstOrNull { it.same(p.surface, p.surfId) && abs(it.y - p.y) < 8f * dp && it.r - it.l > 60f * dp }

    private fun allowed(a: Act) = a !in config.disabled

    private fun moodAct(p: Pet): Act {
        val sleepy = night || p.energy < 15f
        val a = when {
            p.spot == Spot.BATTERY && charging -> Act.CHARGE
            p.spot == Spot.BATTERY && battery <= 8 -> Act.EXHAUSTED
            p.spot == Spot.BATTERY && battery <= 20 -> Act.TIRED
            p.spot == Spot.SIGNAL && !connected && !airplane -> Act.SEARCH
            p === keyboardPet && world.keyboardTop != null -> Act.TYPE
            music && p.mode == Mode.PERCH -> Act.DANCE
            p.spot == Spot.CLOCK && (sleepy || p.member.personality == Personality.SLEEPY) -> Act.SLEEP
            sleepy && p.perch == Perch.NAP -> Act.SLEEP
            p.hunger < 18f -> Act.HUNGRY
            else -> Act.IDLE
        }
        return if (allowed(a)) a else Act.IDLE
    }

    private fun think(p: Pet) {
        val r = Random.nextFloat()
        val pers = p.member.personality
        if (gift(p) != app.thematic.character.Gift.NONE && p.mode == Mode.PERCH && allowed(Act.GIFT)) {
            if (p.nextGift == 0.0) p.nextGift = clock + 15.0 + Random.nextDouble() * 25.0
            else if (clock >= p.nextGift) { useGift(p); return }
        }
        if (p.hunger < 35f && r < 0.25f && allowed(Act.HUNGRY)) { p.setAct(Act.HUNGRY, 5f, Prop.SIGN, text = "feed me!"); return }
        if (p.joy < 25f && r < 0.2f && allowed(Act.BORED)) { p.setAct(Act.BORED, 4f); return }
        val go = mayMove(p)
        // free roam: a friend nearby? go and do something together
        if (go && Random.nextFloat() < 0.5f && maybeMeet(p)) return
        // everywhere: they know who's next to them
        if (Random.nextFloat() < 0.1f && greet(p)) return
        // free roam: off somewhere fun now and then (the trip itself is the show)
        if (go && roamAllowed(p) && p.roam == null && Random.nextFloat() < (if (p.spot == Spot.ROAM) 0.12f else 0.3f)) { pickRoam(p); return }
        when (p.stance) {
            Perch.HANG -> when {
                p.spot == Spot.CAMERA && r < 0.3f && allowed(Act.SWAT) -> p.setAct(Act.SWAT, 2.6f)
                p.spot == Spot.CAMERA && r < 0.42f && allowed(Act.POSE) -> p.setAct(Act.POSE, 2f)
                r < 0.2f -> { p.swingV += (if (Random.nextBoolean()) 1f else -1f) * (2f + Random.nextFloat() * 2f); p.kick(0.6f) }
                r < 0.27f -> { p.pawR.reach(p.pawR.x, p.pawR.y) }   // shift the grip, like real hands do
                r < 0.38f && allowed(Act.WAVE) -> p.setAct(Act.WAVE, 2f)
                r < 0.46f && allowed(Act.YAWN) -> p.setAct(Act.YAWN, 1.6f)
                r < 0.52f && go && (pers == Personality.PLAYFUL || pers == Personality.ENERGETIC) && clock - lastDrop > 150.0 && pins == null -> {
                    lastDrop = clock
                    // let go for fun, bounce down, then make the way back up
                    p.setAct(Act.SURPRISED, 0.6f)
                    fall(p, (Random.nextFloat() - 0.5f) * 200f * dp, -60f * dp)
                    p.travel = false
                }
                r < 0.7f && allowed(Act.LOVE) -> p.setAct(Act.PEEK, 2.5f)
                else -> { p.lookTX = if (Random.nextBoolean()) -1f else 1f; p.lookTY = 0.8f }
            }
            Perch.NAP -> when {
                r < 0.4f && allowed(Act.SLEEP) -> p.setAct(Act.SLEEP, 8f + Random.nextFloat() * 8f)
                r < 0.55f && allowed(Act.STRETCH) -> p.setAct(Act.STRETCH, 2f)
                r < 0.7f && allowed(Act.READ) -> p.setAct(Act.READ, 5f, Prop.BOOK)
                r < 0.82f && allowed(Act.SIP) -> p.setAct(Act.SIP, 4f, Prop.COFFEE)
                else -> { p.facing = -p.facing; p.kick(1f) }
            }
            Perch.SIT -> when {
                p.iconId != null && go && r < 0.3f -> {
                    // hop over to another app
                    val others = world.appIcons.filter { it.kind == AnchorKind.APP_ICON && it.id != p.iconId && pets.none { q -> q.iconId == it.id } }
                    // a deliberate hop: jump there (wandered), never the fade used when the screen itself changes
                    others.randomOrNull()?.let { p.iconId = it.id; p.wandered = true; lastPlan = -1 }
                }
                p.iconId != null && r < 0.5f -> {
                    val ic = world.anchor(p.iconId)
                    val cat = AppCategory.of(ic?.pkg)
                    p.setAct(Act.PLAY, 3.5f, cat.prop, ic?.pkg?.let { apps.icon(it) }, tint = cat.tint)
                }
                // a stroll: somewhere along the same ledge (the floor, a window's top), never off its end
                p.spot == Spot.ROAM && world.onHomeScreen && go && r < 0.3f && strollRoom(p) != null -> {
                    val on = strollRoom(p)!!
                    val reach = 0.18f * world.width + Random.nextFloat() * 0.22f * world.width
                    p.walkTo = (p.x + (if (Random.nextBoolean()) reach else -reach)).within(on.l, on.r)
                    p.walkSpeed = (if (pers == Personality.ENERGETIC) 95f else 60f) * dp
                    p.mode = Mode.WALK; p.modeT = 0f
                    // and once there, a proper sit: the walk doesn't eat into it (no pacing to and fro)
                    p.think += abs(p.walkTo - p.x) / p.walkSpeed
                }
                p.spot == Spot.ROAM && world.onHomeScreen && go && r < 0.38f -> pickRoam(p)
                p.spot == Spot.ROAM && r < 0.5f -> { p.lookTX = if (Random.nextBoolean()) -1f else 1f; p.lookTY = 0.2f }
                r < 0.62f && allowed(Act.DANCE) -> p.setAct(Act.DANCE, 3f)
                r < 0.72f && allowed(Act.PLAY) -> p.setAct(Act.PLAY, 4f, Prop.YARN, tint = p.look.accent)
                r < 0.8f && allowed(Act.WAVE) -> p.setAct(Act.WAVE, 1.8f)
                else -> p.setAct(Act.SLEEP, 6f + Random.nextFloat() * 8f)
            }
            Perch.CLING -> when {
                r < 0.35f && allowed(Act.PEEK) -> p.setAct(Act.PEEK, 3f)
                r < 0.55f && allowed(Act.WAVE) -> p.setAct(Act.WAVE, 1.8f)
                else -> p.lookTY = (Random.nextFloat() - 0.5f) * 2f
            }
            Perch.ORBIT -> when {
                r < 0.5f && allowed(Act.SWAT) -> p.setAct(Act.SWAT, 3f)
                r < 0.7f -> p.setAct(Act.LOVE, 2f)
                else -> p.setAct(Act.YAWN, 1.5f)
            }
        }
    }


    // ------------------------------------------------------------------
    // Events
    // ------------------------------------------------------------------

    private fun pick(vararg spots: Spot): Pet? {
        for (s in spots) pets.firstOrNull { it.spot == s && it.mode != Mode.HIDDEN }?.let { return it }
        return pets.firstOrNull { it.mode != Mode.HIDDEN }
    }

    fun onEvent(e: PhoneEvent) {
        when (e) {
            is PhoneEvent.Battery -> {
                val wasLow = battery <= 20
                battery = e.level; charging = e.charging
                if (!wasLow && battery <= 20 && !charging) pick(Spot.BATTERY)?.let { p ->
                    p.setAct(Act.TIRED, 3f, Prop.BATTERY, tint = 0xFFFF5A6E.toInt())
                    fx.spawn(FxKind.EXCLAIM, p.headX(), overHead(p, 14f * dp), fx.d(22f * dp)) { max = 1.4f }
                }
                if (battery >= 100 && charging) pick(Spot.BATTERY)?.let { it.setAct(Act.CELEBRATE, 3f); confetti(it) }
            }
            PhoneEvent.PowerConnected -> {
                charging = true
                pick(Spot.BATTERY)?.let { p ->
                    onCare?.invoke(p, "charge")
                    p.setAct(Act.CELEBRATE, 2.6f, Prop.PLUG)
                    p.kick(3f)
                    fx.burst(FxKind.BOLT, p.headX(), p.headY(), fx.d(16f * dp), 6, 260f * dp)
                }
                pets.forEach { if (it.spot != Spot.BATTERY && it.mode == Mode.PERCH) { it.kick(2f); lookAtBattery(it) } }
            }
            PhoneEvent.PowerDisconnected -> {
                charging = false
                pick(Spot.BATTERY)?.let { it.setAct(Act.WAVE, 1.6f, text = "bye!") }
            }
            is PhoneEvent.Network -> {
                val was = connected
                connected = e.connected
                val p = pick(Spot.SIGNAL)
                if (was && !connected && p != null) {
                    p.setAct(Act.SEARCH, 6f, Prop.BINOCULARS)
                    fx.spawn(FxKind.QUESTION, p.headX(), overHead(p), fx.d(22f * dp)) { max = 2f }
                } else if (!was && connected && p != null) {
                    p.setAct(Act.CELEBRATE, 2f)
                    fx.burst(FxKind.SPARK, p.headX(), p.headY(), fx.d(12f * dp), 8, 200f * dp)
                }
            }
            is PhoneEvent.Notification -> {
                val p = pick(Spot.NOTIFICATIONS, Spot.APPS, Spot.CLOCK) ?: return
                if (!allowed(Act.DELIVER)) return
                val icon = apps.icon(e.pkg)
                val prop = if (e.category == AppCategory.SOCIAL || e.category == AppCategory.PHOTO_SOCIAL) Prop.HEART else Prop.LETTER
                p.setAct(Act.DELIVER, 4.5f, if (prop == Prop.HEART && icon != null) Prop.LETTER else prop, icon, tint = e.category.tint)
                onCare?.invoke(p, "delivery")
                p.kick(3f)
                fx.spawn(FxKind.EXCLAIM, p.headX(), overHead(p), fx.d(22f * dp)) { max = 1.2f }
                pets.forEach { if (it !== p) { it.lookTX = sign(p.x - it.x); it.lookTY = 0.3f } }
            }
            is PhoneEvent.AppOpened -> {
                world.foregroundPkg = e.pkg
                world.foregroundCategory = e.category
                val p = pick(Spot.APPS, Spot.ROAM, Spot.NOTIFICATIONS) ?: return
                val icon = apps.icon(e.pkg)
                when (e.category) {
                    AppCategory.PHOTO_SOCIAL, AppCategory.CAMERA -> {
                        if (allowed(Act.POSE)) p.setAct(Act.POSE, 2.6f, Prop.CAMERA, icon, tint = e.category.tint)
                        fx.spawn(FxKind.FLASH, p.headX(), p.headY(), fx.d(30f * dp)) { max = 0.5f }
                    }
                    AppCategory.AI -> if (allowed(Act.THINK)) p.setAct(Act.THINK, 3.5f, Prop.SPARKLE, icon, tint = e.category.tint)
                    AppCategory.MUSIC -> if (allowed(Act.DANCE)) p.setAct(Act.DANCE, 4f, Prop.MUSIC, icon, tint = e.category.tint)
                    AppCategory.VIDEO -> if (allowed(Act.EAT)) p.setAct(Act.EAT, 3.5f, Prop.POPCORN, icon)
                    AppCategory.GAMES -> p.setAct(Act.PLAY, 3.5f, Prop.CONTROLLER, icon, tint = e.category.tint)
                    else -> p.setAct(Act.WAVE, 2.4f, e.category.prop, icon, tint = e.category.tint)
                }
                p.kick(2f)
            }
            is PhoneEvent.AppTapped -> {
                pets.firstOrNull { q -> world.anchor(q.iconId)?.pkg == e.pkg }?.let { p ->
                    p.setAct(Act.CELEBRATE, 1.2f)
                    jumpTo(p, p.x, p.y, spin = true); p.jH = 90f * dp
                    fx.burst(FxKind.SPARK, p.headX(), p.headY(), fx.d(12f * dp), 6, 220f * dp)
                }
            }
            PhoneEvent.HomeScreen -> { lastPlan = -1 }
            PhoneEvent.ScreenOn -> {}
            PhoneEvent.ScreenOff -> {}
            PhoneEvent.Unlocked -> {
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val day = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
                if (hour in 5..11 && morningGreeted != day) {
                    morningGreeted = day
                    pets.forEachIndexed { i, p -> if (i == 0) p.setAct(Act.STRETCH, 2.5f, Prop.SIGN, text = "morning!") else p.setAct(Act.STRETCH, 2f) }
                } else {
                    pets.forEachIndexed { i, p -> p.setAct(Act.WAVE, 1.8f, if (i == 0) Prop.SIGN else Prop.NONE, text = "hi!") }
                }
            }
            is PhoneEvent.Music -> { music = e.playing; if (music) pets.forEach { it.setAct(Act.DANCE, 3f) } }
            is PhoneEvent.Headphones -> headphones = e.on
            PhoneEvent.Shake -> shake()
            is PhoneEvent.Keyboard -> {
                world.keyboardTop = e.top; world.version++
                e.top?.let { kt -> for (p in pets) if (p.mode != Mode.HIDDEN && p.mode != Mode.DRAG && p !== keyboardPet && p.y > kt + 6f * dp) p.teleport = true }
                // the keyboard went away under someone sitting on it: straight back home, no long fall
                if (e.top == null) for (p in pets) if (p.mode != Mode.HIDDEN && p.mode != Mode.DRAG && p.surface == Surf.KEYS) p.teleport = true
            }
            PhoneEvent.Typing -> keyboardPet?.let { p ->
                p.kick(0.6f)
                if (Random.nextFloat() < 0.15f) fx.spawn(FxKind.SPARK, p.x + (Random.nextFloat() - 0.5f) * 40f * dp, p.y + 10f * dp, fx.d(9f * dp)) { vy = -60f * dp; max = 0.6f }
            }
            is PhoneEvent.Scrolling -> pets.forEach { if (it.act == Act.IDLE) it.lookTY = if (e.amount > 0f) 1f else -1f }
            is PhoneEvent.Hour -> pick(Spot.CLOCK)?.let { p ->
                p.setAct(Act.WAVE, 2.6f, Prop.ALARM)
                p.kick(2.5f)
            }
            is PhoneEvent.Night -> {
                if (e.night && !night) pets.firstOrNull { it.mode != Mode.HIDDEN }?.let { onCare?.invoke(it, "night_owl") }
                night = e.night
            }
            is PhoneEvent.Airplane -> { airplane = e.on; if (e.on) pick(Spot.SIGNAL)?.setAct(Act.WAVE, 2.5f, Prop.FLAG) }
            is PhoneEvent.PowerSave -> powerSave = e.on
            PhoneEvent.Doomscroll -> pick(Spot.APPS, Spot.ROAM)?.let { it.setAct(Act.SIGN, 5f, Prop.SIGN, text = "break? :3") }
            PhoneEvent.Bored -> pets.randomOrNull()?.let { if (it.perch == Perch.HANG) it.setAct(Act.BORED, 4f) else it.setAct(Act.PLAY, 5f, Prop.YARN, tint = it.look.accent) }
            PhoneEvent.Feed -> feedAll()
        }
    }

    /** A y just above the head that stays on screen (status-bar pets get it below the bar). */
    private fun overHead(p: Pet, off: Float = 16f * dp): Float {
        val y = p.headY() - off
        return if (y < 14f * dp) world.statusBarH + 20f * dp else y
    }

    private fun lookAtBattery(p: Pet) {
        val b = world.status(AnchorKind.BATTERY) ?: return
        p.lookTX = sign(b.rect.centerX() - p.x); p.lookTY = -1f
    }

    fun shake() {
        for (p in pets) {
            if (p.mode == Mode.HIDDEN || p.mode == Mode.DRAG) continue
            if (p.stance == Perch.CLING) { p.kick(3f); p.setAct(Act.DIZZY, 1.6f); continue }
            p.iconId = null
            fall(p, (Random.nextFloat() - 0.5f) * 900f * dp, -(300f + Random.nextFloat() * 500f) * dp)
            p.setAct(Act.SURPRISED, 0f)
            onCare?.invoke(p, "shake")
        }
        fx.burst(FxKind.STAR, world.width / 2f, world.statusBarH * 2f, fx.d(12f * dp), 6, 260f * dp)
    }

    fun confetti(p: Pet) {
        fx.burst(FxKind.CONFETTI, p.headX(), p.headY(), fx.d(10f * dp), 18, 360f * dp,
            intArrayOf(0xFFFF6B8B.toInt(), 0xFFFFC93C.toInt(), 0xFF7ED37F.toInt(), 0xFF7FB2FF.toInt(), 0xFF9C7BF0.toInt()))
    }

    // ------------------------------------------------------------------
    // Ambient effects per act
    // ------------------------------------------------------------------

    private fun actFx(p: Pet, dt: Float) {
        p.fxTimer -= dt
        if (p.fxTimer > 0f || p.mode == Mode.HIDDEN) return
        val hx = p.headX(); val hy = p.headY()
        when (p.act) {
            Act.SLEEP -> { fx.spawn(FxKind.Z, hx + p.size * 0.3f, hy, p.size * 0.28f) { vy = -28f * dp; vx = 12f * dp; max = 1.8f }; p.fxTimer = 1.3f }
            Act.DANCE -> { fx.spawn(FxKind.NOTE, hx + (Random.nextFloat() - 0.5f) * p.size, hy, p.size * 0.22f) { vy = -50f * dp; max = 1.4f; color = listOf(0xFF9C7BF0.toInt(), 0xFFFF6B8B.toInt(), 0xFF58C1FF.toInt()).random() }; p.fxTimer = 0.6f }
            Act.LOVE -> { fx.spawn(FxKind.HEART, hx + (Random.nextFloat() - 0.5f) * p.size * 0.6f, hy, p.size * 0.2f) { vy = -60f * dp; max = 1.2f }; p.fxTimer = 0.35f }
            Act.CHARGE -> { fx.spawn(FxKind.BOLT, hx + (Random.nextFloat() - 0.5f) * p.size * 0.9f, hy + p.size * 0.2f, p.size * 0.18f) { vy = -40f * dp; max = 0.9f }; p.fxTimer = 1.1f }
            Act.CELEBRATE -> { fx.burst(FxKind.SPARK, hx, hy, p.size * 0.14f, 3, 150f * dp); p.fxTimer = 0.4f }
            Act.STUCK -> {
                val side = if (Random.nextBoolean()) 1f else -1f
                fx.spawn(FxKind.TEAR, hx + side * p.size * 0.16f, hy + p.size * 0.05f, p.size * 0.16f) { vy = 30f * dp; vx = side * 14f * dp; max = 0.9f }
                p.fxTimer = 0.55f
            }
            Act.SHIVER -> { fx.spawn(FxKind.SNOW, hx + (Random.nextFloat() - 0.5f) * p.size, hy - p.size * 0.3f, p.size * 0.2f) { vy = 40f * dp; max = 1.5f }; p.fxTimer = 0.3f }
            Act.BORED -> { fx.spawn(FxKind.PUFF, hx + p.size * 0.35f * p.facing, hy + p.size * 0.35f, p.size * 0.14f) { vx = 30f * dp * p.facing; max = 0.8f }; p.fxTimer = 2f }
            Act.THINK -> { if (p.actT < 0.3f) fx.spawn(FxKind.DOTS, hx + p.size * 0.5f, hy - p.size * 0.2f, p.size * 0.32f) { max = 2.6f }; p.fxTimer = 3f }
            Act.EXHAUSTED -> { fx.spawn(FxKind.PUFF, hx, hy, p.size * 0.12f) { vy = -20f * dp; max = 0.8f }; p.fxTimer = 2.5f }
            Act.GIFT -> { giftFx(p); p.fxTimer = 0.12f }
            else -> p.fxTimer = 0.5f
        }
    }


    private fun giftFx(p: Pet) {
        val u = (p.actT / max(0.01f, p.actDur)).coerceIn(0f, 1f)
        when (gift(p)) {
            app.thematic.character.Gift.THUNDER -> if (p.giftStep == 0 && u > 0.54f) {
                // where the bolt lands, beside it: a little burst of sparks on the ground
                p.giftStep = 1
                val gx = p.x + p.facing * 0.52f * p.size
                fx.burst(FxKind.SPARK, gx, p.y - 2f * dp, p.size * 0.16f, 7, 170f * dp, intArrayOf(0xFFFFD84A.toInt(), 0xFFFFF1A8.toInt()))
                fx.spawn(FxKind.PUFF, gx, p.y - 4f * dp, p.size * 0.16f) { vy = -30f * dp; max = 0.7f }
            }
            app.thematic.character.Gift.BLINK -> {
                if (p.giftStep == 0 && u > 0.18f) { p.giftStep = 1; fx.burst(FxKind.STAR, p.headX(), p.y - bodyH(p) * 0.5f, p.size * 0.16f, 8, 150f * dp, intArrayOf(0xFFFFF1B8.toInt(), 0xFFFFD36A.toInt())) }
                if (p.giftStep == 1 && u > 0.6f) { p.giftStep = 2; p.facing = -p.facing; fx.burst(FxKind.STAR, p.headX(), p.y - bodyH(p) * 0.5f, p.size * 0.14f, 6, 110f * dp, intArrayOf(0xFFFFF1B8.toInt(), 0xFFFFD36A.toInt())) }
            }
            app.thematic.character.Gift.BLOOM -> if (u < 0.85f && Random.nextFloat() < 0.4f) {
                val fx0 = p.x + (Random.nextFloat() - 0.5f) * p.size * 1.3f
                val col = listOf(0xFFFFF4F0.toInt(), 0xFFFFC2CF.toInt(), 0xFFFFE08A.toInt()).random()
                fx.spawn(FxKind.FLOWER, fx0, p.y - 1f * dp, p.size * (0.14f + Random.nextFloat() * 0.06f)) { max = 2.4f; color = col }
            }
            app.thematic.character.Gift.SPARKS -> if (Random.nextFloat() < 0.35f) {
                fx.spawn(FxKind.SPARK, p.x - p.facing * p.size * 0.35f, p.y - bodyH(p) * 0.4f, p.size * 0.12f) {
                    vy = -70f * dp; vx = -p.facing * 30f * dp; max = 0.7f; color = 0xFFFFB347.toInt()
                }
            }
            app.thematic.character.Gift.FLY -> if (p.giftStep == 0 && u > 0.15f) {
                p.giftStep = 1
                fx.spawn(FxKind.PUFF, p.x, p.y - 2f * dp, p.size * 0.18f) { max = 0.6f }
            }
            app.thematic.character.Gift.TELEPORT -> {
                val mid = p.y - bodyH(p) * 0.45f
                val at = floatArrayOf(0.1f, 0.165f, 0.66f, 0.725f)
                if (p.giftStep < 4 && u > at[p.giftStep]) {
                    val there = p.giftStep == 1 || p.giftStep == 2
                    poof(p.x + if (there) p.teleDx else 0f, mid, p.size * (if (p.giftStep % 2 == 0) 0.55f else 0.42f))
                    p.giftStep++
                }
            }
            app.thematic.character.Gift.VANISH -> {
                if (p.giftStep == 0 && u > 0.04f) { p.giftStep = 1; twinkles(p, 4) }
                if (p.giftStep == 1 && u > 0.82f) { p.giftStep = 2; twinkles(p, 4) }
            }
            app.thematic.character.Gift.GIANT -> {
                if (p.giftStep == 0 && u > 0.11f) { p.giftStep = 1; dust(p, 0.5f, 3) }
                if (p.giftStep == 1 && u > 0.38f) { p.giftStep = 2; dust(p, 1.1f, 4); shake(p, 0.6f) }
                if (p.giftStep == 2 && u > 0.55f) { p.giftStep = 3; dust(p, 1.1f, 4); shake(p, 0.6f) }
                if (p.giftStep == 3 && u > 0.82f) { p.giftStep = 4; poof(p.x, p.y - bodyH(p) * 0.6f, p.size * 0.6f) }
            }
            app.thematic.character.Gift.TINY -> {
                if (p.giftStep == 0 && u > 0.06f) { p.giftStep = 1; poof(p.x, p.y - bodyH(p) * 0.4f, p.size * 0.4f) }
                if (p.giftStep == 1 && u > 0.82f) { p.giftStep = 2; poof(p.x, p.y - bodyH(p) * 0.4f, p.size * 0.45f) }
                if (u in 0.14f..0.8f && Random.nextFloat() < 0.4f) fx.spawn(FxKind.PUFF, p.x + p.giftDx, p.y - 1f * dp, p.size * 0.08f) { max = 0.4f }
            }
            app.thematic.character.Gift.ZOOM -> if (p.trailT > 0.3f && Random.nextFloat() < 0.7f) {
                fx.spawn(FxKind.PUFF, p.x + p.trailX[2], p.y - 2f * dp, p.size * 0.14f) { max = 0.5f; vx = -(p.giftDx - p.trailX[0]) * 0.5f }
            }
            app.thematic.character.Gift.COPIES -> {
                val off = 1.15f * p.size
                if (p.giftStep == 0 && u > 0.03f) { p.giftStep = 1; poof(p.x - off, p.y - bodyH(p) * 0.45f, p.size * 0.4f); poof(p.x + off, p.y - bodyH(p) * 0.45f, p.size * 0.4f) }
                if (p.giftStep == 1 && u > 0.9f) { p.giftStep = 2; poof(p.x, p.y - bodyH(p) * 0.45f, p.size * 0.35f) }
            }
            app.thematic.character.Gift.QUAKE -> if (p.giftStep == 0 && u > 0.38f) {
                p.giftStep = 1
                fx.spawn(FxKind.RING, p.x, p.y, p.size * 0.5f) { max = 0.9f }
                dust(p, 1f, 4)
                shake(p, 1f)
            }
            app.thematic.character.Gift.HEAL -> if (p.giftStep == 0 && u > 0.15f) {
                p.giftStep = 1
                fx.burst(FxKind.HEART, p.headX(), p.y - bodyH(p) * 0.9f, p.size * 0.16f, 4, 70f * dp, intArrayOf(0xFFF29BB0.toInt(), 0xFF79CFA6.toInt()))
                for (o in pets) if (o !== p && o.mode != Mode.HIDDEN && abs(o.x - p.x) < 4f * p.size) {
                    o.joy = (o.joy + 8f).coerceAtMost(100f)
                    fx.spawn(FxKind.HEART, o.headX(), o.y - bodyH(o) * 1.1f, o.size * 0.16f) { vy = -40f * dp; max = 1.2f; color = 0xFFF29BB0.toInt() }
                }
            }
            app.thematic.character.Gift.ECHO -> if (p.giftStep == 0 && u > 0.26f) {
                p.giftStep = 1
                for (o in pets) if (o !== p && o.mode == Mode.PERCH && o.act == Act.IDLE && abs(o.x - p.x) < 5f * p.size) {
                    o.setAct(Act.SURPRISED, 1.1f); o.kick(1f)
                }
            }
            app.thematic.character.Gift.CLOVER -> if (p.giftStep == 0 && u > 0.14f) {
                p.giftStep = 1
                fx.burst(FxKind.SPARK, p.headX(), p.y - bodyH(p) * 1.35f, p.size * 0.12f, 5, 80f * dp, intArrayOf(0xFF7CC783.toInt(), 0xFFFFE9A8.toInt()))
            }
            app.thematic.character.Gift.CHARM -> if (p.giftStep == 0 && u > 0.2f) {
                p.giftStep = 1
                for (o in pets) if (o !== p && o.mode == Mode.PERCH && o.act == Act.IDLE && abs(o.x - p.x) < 5f * p.size) {
                    o.setAct(Act.LOVE, 1.8f); o.kick(0.8f)
                }
            }
            app.thematic.character.Gift.STRETCH -> {
                if (p.giftStep == 0 && u > 0.14f) { p.giftStep = 1; dust(p, 0.6f, 2) }
                if (p.giftStep == 1 && u > 0.7f) { p.giftStep = 2; dust(p, 0.5f, 2) }
            }
            app.thematic.character.Gift.FLOAT -> {
                if (p.giftStep == 0 && u > 0.1f) { p.giftStep = 1; dust(p, 0.8f, 4) }
                if (p.giftStep == 1 && u > 0.91f) { p.giftStep = 2; dust(p, 0.6f, 2); fx.spawn(FxKind.RING, p.x, p.y, p.size * 0.35f) { max = 0.6f } }
                if (u in 0.15f..0.85f && Random.nextFloat() < 0.25f) {
                    // little pebbles float up off the ground under it
                    fx.spawn(FxKind.PUFF, p.x + (Random.nextFloat() - 0.5f) * p.size, p.y - 1f * dp, p.size * 0.05f) {
                        vy = -36f * dp; max = 1.1f; color = 0xFFB9AE9F.toInt()
                    }
                }
            }
            app.thematic.character.Gift.STONE -> {
                if (p.giftStep == 0 && u > 0.2f) { p.giftStep = 1; twinkles(p, 3) }
                if (p.giftStep == 1 && u > 0.8f) {
                    p.giftStep = 2
                    // shakes it off: grey flakes fly
                    fx.burst(FxKind.SPARK, p.x, p.y - bodyH(p) * 0.5f, p.size * 0.1f, 6, 120f * dp, intArrayOf(0xFF9E9A96.toInt(), 0xFFC9C4BE.toInt()))
                    dust(p, 0.6f, 2)
                }
            }
            app.thematic.character.Gift.STARFALL -> if (p.giftStep == 0 && u > 0.6f) {
                p.giftStep = 1
                // where the stars come down: a few twinkles on the ground ahead of it
                for (k in 0..2) {
                    val gx = p.x + p.facing * (0.7f + 0.35f * k) * p.size
                    fx.burst(FxKind.SPARK, gx, p.y - 2f * dp, p.size * 0.1f, 3, 60f * dp, intArrayOf(0xFFFFE9A8.toInt(), 0xFF8E8FE6.toInt()))
                }
            }
            app.thematic.character.Gift.SHAPESHIFT -> {
                val mid = p.y - bodyH(p) * 0.45f
                if (p.giftStep == 0 && u > 0.13f) { p.giftStep = 1; poof(p.x, mid, p.size * 0.6f) }
                if (p.giftStep == 1 && u > 0.78f) { p.giftStep = 2; poof(p.x, mid, p.size * 0.6f) }
            }
            else -> {}
        }
    }

    /** A cartoon poof: a ring of little clouds that breaks into dots (teleports, pops). */
    private fun poof(x: Float, y: Float, size: Float) {
        fx.spawn(FxKind.POOF, x, y, size) { max = 0.45f; rot = Random.nextFloat() * 6f }
    }

    private fun twinkles(p: Pet, n: Int) {
        fx.burst(FxKind.SPARK, p.x + p.giftDx, p.y - bodyH(p) * 0.5f, p.size * 0.12f, n, 60f * dp, intArrayOf(0xFFFFFFFF.toInt(), 0xFFE8F3FF.toInt()))
    }

    /** Dust kicked up at its feet, both sides. */
    private fun dust(p: Pet, k: Float, n: Int) {
        for (i in 0 until n) {
            val sd = if (i % 2 == 0) 1f else -1f
            fx.spawn(FxKind.PUFF, p.x + sd * halfW(p) * p.giftScale * (0.6f + Random.nextFloat() * 0.5f), p.y - 2f * dp, p.size * 0.16f * k) {
                vx = sd * (40f + Random.nextFloat() * 40f) * dp * k; vy = -20f * dp; max = 0.6f
            }
        }
    }

    /** A stomp: everyone close by hops. */
    private fun shake(p: Pet, k: Float) {
        for (o in pets) if (o !== p && o.mode == Mode.PERCH && abs(o.x - p.x) < 6f * p.size) o.kick(1.4f * k)
    }

    // ------------------------------------------------------------------
    // Pose
    // ------------------------------------------------------------------

    private fun buildPose(p: Pet) {
        val po = p.pose
        po.reset()
        val t = time + p.index * 1.7f
        po.facing = p.facing
        po.blink = p.blink
        po.lookX = p.lookX * p.facing
        po.lookY = p.lookY
        po.squash = p.squash + sin(t * 2.3f) * 0.025f
        po.tail = sin(t * 2.1f) * 0.7f
        po.earWiggle = if (sin(t * 0.9f) > 0.93f) sin(t * 40f) else 0f
        po.blush = 0.45f + 0.5f * (p.joy / 100f)
        if (headphones) po.hat = Hat.HEADPHONES
        if (night && (p.act == Act.SLEEP)) po.hat = Hat.NIGHTCAP
        if (airplane && p.spot == Spot.SIGNAL) po.hat = Hat.GOGGLES
        if (charging && p.spot == Spot.BATTERY && battery >= 100) po.hat = Hat.CROWN
        val holdable: Boolean
        val center = bodyR(p) / p.size     // pivot for tumbling and righting

        when (p.mode) {
            Mode.PERCH, Mode.ENTER -> when (p.stance) {
                Perch.HANG -> {
                    // a dead hang: both paws on the hold, long arms, body heavy and pear-shaped underneath,
                    // legs loose and trailing the swing a beat behind
                    hangPose(p, po, t)
                    holdable = false
                }
                Perch.NAP -> {
                    po.legsHidden = true
                    po.squash += 0.1f
                    po.armL = 70f; po.armR = 70f
                    po.mouth = Mouth.SMILE
                    po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat() * 0.5f
                    holdable = true
                }
                Perch.SIT, Perch.ORBIT -> {
                    po.walk = t * 2f; po.walkAmt = if (p.homeSurf == Surf.ICON && !p.travel) 0.25f else 0f
                    po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
                    holdable = true
                }
                Perch.CLING -> {
                    po.tilt = if (p.clingSide == 1) -90f else 90f
                    po.facing = 1f
                    po.lookY = -1f * p.clingSide * 0.2f
                    po.armL = 40f; po.armR = 40f
                    holdable = true
                }
            }
            Mode.WALK -> {
                po.walk = p.walkPhase; po.walkAmt = 1f
                po.lift = abs(sin(p.walkPhase)) * 0.04f
                po.armL = 22f + sin(p.walkPhase) * 18f; po.armR = 22f - sin(p.walkPhase) * 18f
                po.lookX = p.facing * 0.8f
                holdable = true
            }
            Mode.JUMP -> {
                val pre = p.modeT < p.jPre
                if (pre) {
                    // wind-up: crouch low, arms back, eyes on where we're going
                    val k = (p.modeT / max(p.jPre, 0.01f)).coerceIn(0f, 1f)
                    po.squash += 0.32f * k
                    po.armL = -25f; po.armR = -25f
                    po.lookX = p.facing * 0.7f; po.lookY = if (p.jy1 < p.jy0) -0.8f else 0.4f
                    po.eyes = Eyes.OPEN; po.mouth = Mouth.FLAT
                } else {
                    val tt = ((p.modeT - p.jPre) / p.jDur).coerceIn(0f, 1f)
                    if (p.leapGrab) {
                        // reaching for the bar the whole way up
                        po.armL = 172f; po.armR = 168f; po.armLenL = 0.2f + 0.3f * tt; po.armLenR = 0.2f + 0.3f * tt
                        po.squash = p.squash - 0.2f
                        po.dangle = 0.6f
                        po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN; po.lookY = -1f
                    } else {
                        // up: stretched and reaching; over the top: tucked; down: legs ready
                        po.armL = 150f - 60f * tt; po.armR = 150f - 60f * tt
                        po.squash = p.squash - 0.15f * sin(tt * PI.toFloat())
                        po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG
                        po.lookY = if (tt > 0.5f) 0.8f else -0.4f
                    }
                    po.tilt = p.spin * p.facing
                    po.pivotY = center
                }
                holdable = false
            }
            Mode.FALL -> {
                // tumbling: arms and legs flailing, spinning with the roll
                po.armL = 125f + sin(t * 10f) * 25f; po.armR = 125f + cos(t * 10f) * 25f
                po.walk = t * 12f; po.walkAmt = 0.8f; po.dangle = 0.5f
                po.eyes = if (p.bounces > 2) Eyes.DIZZY else Eyes.WIDE; po.mouth = Mouth.OPEN
                po.tilt = Math.toDegrees(p.ang.toDouble()).toFloat()
                if (p.look.breed != null) {
                    // an animal in the air spreads its legs and keeps its feet under it; it only rocks
                    po.splay = 1f
                    po.tilt = sin(p.ang) * 24f
                    po.armL = 120f + sin(t * 7f) * 30f; po.armR = 120f + cos(t * 7f) * 30f
                    if (winged(p)) { po.fly = 1f; po.flapAmt = 1f; po.flap = t * 13f; po.tilt *= 0.4f; po.eyes = Eyes.OPEN }
                }
                po.pivotY = center
                holdable = false
            }
            Mode.DRAG -> {
                po.armL = 15f + sin(t * 9f) * 15f; po.armR = 15f + cos(t * 9f) * 15f
                if (p.look.breed != null) { po.armL = 15f + sin(t * 2.4f) * 12f; po.armR = 15f + cos(t * 2.4f) * 12f }
                po.walk = t * 14f; po.walkAmt = 0.9f; po.dangle = 0.7f
                po.legSwing = (-p.swingV * 0.03f).coerceIn(-0.1f, 0.1f)
                po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
                po.pivotY = bodyH(p) / p.size * 1.0f
                po.eyes = if (p.joy > 50f) Eyes.HAPPY else Eyes.WIDE
                po.mouth = if (p.joy > 50f) Mouth.BIG else Mouth.OPEN
                if (p.pull) { po.squash = p.squash - 0.12f; po.eyes = Eyes.WIDE; po.mouth = Mouth.WAVY }
                holdable = false
            }
            Mode.CLIMB -> if (p.look.breed != null) {
                // a real animal walks straight up the edge: feet on the wall, head up, face turned to you.
                // The legs step in time with each surge, the way a cat goes up a tree.
                po.facing = p.climbSide.toFloat()
                po.tilt = p.wallLean
                po.pivotY = WALL_PIVOT
                po.walkAmt = 1f
                po.walk = p.walkPhase * 5.8f
                po.headLevel = 1f
                po.lookY = -0.5f; po.lookX = 0.3f
                po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT
                po.squash = p.squash * 0.5f + (if (p.climbU > 0.4f) 0.05f * sin((p.climbU - 0.4f) / 0.6f * PI.toFloat()) else 0f)
                holdable = false
            } else {
                // upright against the edge, leaning in, looking up; feet scrabble for grip
                // lean into the edge; stretch long on the reach, bunch up at the top of each pull
                val u = p.climbU
                po.tilt = p.climbSide * (8f + 7f * sin(u * PI.toFloat()))
                po.pivotY = center
                po.facing = p.climbSide.toFloat()
                po.squash += if (u < 0.4f) -0.1f * sin(u / 0.4f * PI.toFloat()) else 0.07f * sin((u - 0.4f) / 0.6f * PI.toFloat())
                po.walk = p.walkPhase * PI.toFloat(); po.walkAmt = if (p.climbRest > 0f) 0f else 0.9f
                po.dangle = if (p.climbRest > 0f) 1f else 0.45f
                // feet push against the wall, in turn
                po.legSwing = if (p.climbRest > 0f) 0.04f else 0.1f + 0.05f * sin(p.walkPhase * PI.toFloat())
                po.lookY = -1f; po.lookX = 0.6f
                po.eyes = Eyes.OPEN; po.mouth = Mouth.FLAT
                po.squash -= 0.06f
                holdable = false
            }
            Mode.SHIMMY -> {
                hangPose(p, po, t)
                po.walk = p.walkPhase; po.walkAmt = 0.7f
                po.lookX = 1f; po.lookY = -0.2f
                po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT
                holdable = false
            }
            Mode.MANTLE -> {
                val tt = (p.modeT / 0.7f).coerceIn(0f, 1f)
                val up = p.mantleDir > 0
                // effort: stretched while pulling, a squash as it plops into the seat
                po.squash = p.squash + (if (up) (if (tt < 0.7f) -0.12f else 0.15f * sin((tt - 0.7f) / 0.3f * PI.toFloat())) else -0.08f)
                po.dangle = if (up) (1f - tt) else tt
                po.walk = t * 10f; po.walkAmt = if (up) 0.8f * (1f - tt) else 0.3f
                po.eyes = if (up && tt < 0.7f) Eyes.CLOSED else Eyes.OPEN
                po.mouth = if (up && tt < 0.7f) Mouth.FLAT else Mouth.CAT
                po.lookY = -0.6f
                holdable = false
            }
            Mode.FLOAT -> {
                if (p.flyWings) {
                    // side on, legs tucked, wings beating; strong beats to climb, long glides, a flutter to land
                    val landing = p.floatD < 28f * dp
                    val climb = (-p.vy / (240f * dp))
                    po.flap = t * 11f
                    po.flapAmt = if (landing) 1f else (0.3f + climb).coerceIn(0.18f, 1f)
                    po.fly = 1f
                    po.walkAmt = if (landing) 0f else 1f
                    if (!landing) po.tilt = p.facing * (p.vy / (520f * dp)).coerceIn(-0.6f, 0.6f) * 26f
                    po.pivotY = center
                    po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT; po.lookX = 1f
                } else if (p.flyCape) {
                    // hero flight: laid out along the way we're going, one fist forward
                    val sp = hypot(p.vx, p.vy)
                    val lean = (sp / (500f * dp)).coerceIn(0f, 1f) * 62f
                    po.tilt = p.facing * lean
                    po.pivotY = center
                    po.armR = 172f; po.armLenR = 0.12f; po.armL = 25f
                    po.dangle = 0.8f; po.legSwing = -p.facing * 0.05f
                    po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG
                    po.lookX = 1f
                } else {
                    // one paw up on the balloon string, the rest just dangling along for the ride
                    val inflating = p.balloon < 1f
                    po.armR = if (inflating) 40f else 172f; po.armLenR = if (inflating) 0.05f else 0.16f
                    po.armL = 25f + sin(t * 2f) * 12f
                    po.dangle = if (inflating) 0f else 1f
                    po.legSwing = sin(t * 1.7f) * 0.05f
                    po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
                    po.pivotY = bodyH(p) / p.size
                    po.eyes = if (inflating) Eyes.CLOSED else Eyes.HAPPY
                    po.mouth = if (inflating) Mouth.OPEN else Mouth.CAT
                    po.lookY = -0.6f
                    if (inflating) po.blush = 1f
                }
                holdable = false
            }
            Mode.HIDDEN -> { holdable = false }
        }
        // getting back up after a tumble: roll back onto the feet with a wobble
        if (p.getUp > 0f && p.mode == Mode.PERCH) {
            val g = p.getUp
            po.tilt = Math.toDegrees(p.getUpFrom.toDouble()).toFloat() * g * g + sin((1f - g) * 15f) * 7f * g
            po.pivotY = center
            po.squash += 0.12f * sin(g * PI.toFloat())
            po.eyes = if (p.act == Act.DIZZY) Eyes.DIZZY else Eyes.CLOSED
            po.mouth = Mouth.WAVY
        }

        // ------ act layer ------
        val at = p.actT
        when (p.act) {
            Act.IDLE -> {}
            Act.MOVE -> choreo?.invoke(p, po, at)
            Act.SLEEP -> {
                po.eyes = Eyes.CLOSED; po.mouth = if (sin(t * 1.5f) > 0.6f) Mouth.OPEN else Mouth.SMILE
                po.squash += sin(t * 1.6f) * 0.04f; po.earDroop = 0.45f; po.blush = 0.5f
                if (p.stance != Perch.HANG) po.walkAmt = 0f
            }
            Act.EAT -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.NOM; po.blush = 1f }
            Act.DANCE -> {
                val beat = t * 2f * PI.toFloat() * 2f
                po.squash += sin(beat) * 0.08f
                if (p.stance != Perch.HANG) { po.tilt += sin(beat / 2f) * 9f; po.armL = 90f + sin(beat) * 70f; po.armR = 90f - sin(beat) * 70f }
                else po.walkAmt = 1f
                po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT
            }
            Act.WAVE -> {
                if (p.stance != Perch.HANG && p.mode == Mode.PERCH) po.armR = 150f + sin(at * 14f) * 22f
                else { po.armR = 120f + sin(at * 14f) * 30f; po.armLenR = 0.15f }
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG
            }
            Act.CELEBRATE -> {
                if (p.stance != Perch.HANG) { po.armL = 165f; po.armR = 165f; po.lift = abs(sin(at * 9f)) * 0.15f }
                po.eyes = Eyes.STAR; po.mouth = Mouth.BIG
            }
            Act.TIRED -> {
                po.eyes = Eyes.TIRED; po.mouth = Mouth.FROWN; po.sweat = 1f; po.earDroop = 0.8f
                if (p.stance == Perch.HANG) { po.armR = 20f; po.armLenR = 0f; po.walkAmt = 0.08f }
            }
            Act.EXHAUSTED -> {
                po.eyes = if (sin(t * 0.8f) > 0f) Eyes.X else Eyes.TIRED; po.mouth = Mouth.WAVY; po.sweat = 1f; po.earDroop = 1f
                if (p.stance == Perch.HANG) { po.armR = 10f; po.armLenR = 0f; po.walkAmt = 0f; po.armLenL = 0.6f }
                else po.squash += 0.12f
            }
            Act.ALERT, Act.SURPRISED -> { po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN; if (p.stance != Perch.HANG && p.mode == Mode.PERCH) { po.armL = 120f; po.armR = 120f } }
            Act.LOVE -> { po.eyes = Eyes.HEART; po.mouth = Mouth.CAT; po.blush = 1f }
            Act.DIZZY -> { po.eyes = Eyes.DIZZY; po.mouth = Mouth.WAVY; po.tilt += sin(t * 6f) * 10f }
            Act.BORED -> { po.eyes = Eyes.TIRED; po.mouth = Mouth.FLAT; po.lookX = -p.facing * 0.8f; po.earDroop = 0.5f }
            Act.HUNGRY -> { po.eyes = Eyes.SAD; po.mouth = Mouth.FROWN; po.shiver = if (sin(t * 3f) > 0.85f) 1f else 0f }
            Act.TYPE -> { po.lookY = 1f; po.lookX = sin(t * 3f) * 0.6f; po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT }
            Act.CHARGE -> {
                po.eyes = if (at % 4f < 2.5f) Eyes.SPARKLE else Eyes.HAPPY; po.mouth = Mouth.BIG
                po.shiver = 0.3f
            }
            Act.SEARCH -> { po.eyes = Eyes.OPEN; po.lookX = sin(at * 1.5f); po.lookY = -0.5f; po.mouth = Mouth.WAVY }
            Act.SHIVER -> { po.shiver = 1f; po.eyes = Eyes.SAD; po.mouth = Mouth.WAVY }
            Act.POSE -> { po.eyes = Eyes.WINK; po.mouth = Mouth.TONGUE; if (p.stance != Perch.HANG) po.armR = 160f }
            Act.THINK -> { po.eyes = Eyes.OPEN; po.lookY = -1f; po.lookX = 0.6f; po.mouth = Mouth.FLAT }
            Act.STRETCH -> {
                val s = sin((at / 2f).coerceAtMost(1f) * PI.toFloat())
                if (p.stance != Perch.HANG) { po.armL = 175f; po.armR = 175f; po.armLenL = 0.1f * s; po.armLenR = 0.1f * s }
                po.squash -= 0.25f * s; po.eyes = Eyes.CLOSED; po.mouth = Mouth.YAWN
            }
            Act.YAWN -> { po.eyes = Eyes.CLOSED; po.mouth = Mouth.YAWN; po.squash -= 0.06f }
            Act.PLAY -> { po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.lookY = 0.5f }
            Act.GIGGLE -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG; po.blush = 1f; po.tilt += sin(at * 22f) * 4f }
            Act.SIGN -> { po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT }
            Act.DELIVER -> { po.eyes = if (at < 0.6f) Eyes.WIDE else Eyes.SPARKLE; po.mouth = Mouth.OPEN }
            Act.SAD -> { po.eyes = Eyes.SAD; po.mouth = Mouth.FROWN }
            Act.STUCK -> {
                // reaching back towards home, wobbling, teary
                po.eyes = Eyes.SAD; po.mouth = Mouth.WAVY; po.sweat = 0.8f
                po.armL = 150f + sin(at * 7f) * 18f; po.armR = 150f - sin(at * 7f) * 18f
                po.tilt += sin(at * 3f) * 5f
            }
            Act.SPIN -> { po.eyes = Eyes.STAR; po.mouth = Mouth.BIG }
            Act.BATH -> {
                // eyes squeezed shut, wiggling under the suds
                po.eyes = if (sin(at * 3f) > 0.3f) Eyes.CLOSED else Eyes.HAPPY; po.mouth = Mouth.CAT; po.blush = 1f
                po.tilt += sin(at * 9f) * 5f; po.squash += sin(at * 12f) * 0.03f; po.earDroop = 0.3f
            }
            Act.WORKOUT -> {
                // determined, sweaty, fists up
                po.eyes = Eyes.ANGRY; po.mouth = if (p.mode == Mode.JUMP) Mouth.OPEN else Mouth.FLAT; po.sweat = 0.8f
                if (p.stance != Perch.HANG) { po.armL = 140f + sin(at * 10f) * 25f; po.armR = 140f - sin(at * 10f) * 25f }
            }
            Act.STUFFED -> {
                // can't eat another bite: puffed cheeks, paws on the belly
                po.eyes = Eyes.TIRED; po.mouth = Mouth.WAVY; po.squash += 0.08f + sin(at * 2f) * 0.02f; po.blush = 1f
                if (p.stance != Perch.HANG) { po.armL = -40f; po.armR = -40f; po.armLenL = 0.05f; po.armLenR = 0.05f }
            }
            Act.SWAT -> {
                val swat = sin(at * 8f)
                val toward = world.cutout?.let { val d = it.centerX() - p.x; if (abs(d) < 4f * dp) p.facing else sign(d) } ?: p.facing
                po.facing = toward
                if (p.stance == Perch.HANG) { po.armR = 168f + swat * 12f; po.armLenR = 0.3f + 0.12f * swat }
                else po.armR = 110f + swat * 50f
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT; po.lookX = 1f; po.lookY = -1f
            }
            Act.PEEK -> {
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT
                if (p.stance == Perch.CLING) po.lift = (sin(at * 2f) * 0.5f + 0.5f) * 0.18f
                else po.tilt += sin(at * 2.5f) * 8f
            }
            Act.READ -> { po.lookY = 0.8f; po.eyes = if (sin(at * 2f) > 0.97f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.SMILE }
            Act.SIP -> { po.eyes = if ((at % 3f) < 1f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.SMILE; po.blush = 0.9f }
            // ---- together with a friend ----
            Act.KICK -> {
                // wind up, then the front foot swings through and the body leans back
                val u = (at / 0.45f).coerceIn(0f, 1f)
                val swing = if (u < 0.35f) -u / 0.35f else -1f + (u - 0.35f) / 0.65f * 2.4f
                po.walk = swing.coerceAtMost(1.2f) * 1.3f; po.walkAmt = 1.4f
                po.tilt -= 10f * sin(u * PI.toFloat())
                po.armL = 70f; po.armR = 40f + 50f * sin(u * PI.toFloat())
                po.eyes = if (u < 0.5f) Eyes.ANGRY else Eyes.SPARKLE; po.mouth = Mouth.OPEN; po.lookY = 0.6f
            }
            Act.STIR -> {
                // big spoon, little circles, very serious chef face
                po.armR = 62f + sin(at * 5f) * 16f; po.armLenR = 0.12f + cos(at * 5f) * 0.04f
                po.armL = 30f; po.lookY = 0.8f; po.lookX = 0.6f
                po.eyes = if (sin(at * 0.9f) > 0.8f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.CAT
                po.tilt += 6f
            }
            Act.TASTE -> {
                po.armR = 140f; po.armLenR = -0.02f; po.eyes = Eyes.CLOSED; po.mouth = Mouth.NOM
                po.tilt -= 4f; po.blush = 1f
            }
            Act.HUG -> {
                po.armL = 82f; po.armR = 96f; po.armLenL = 0.14f; po.armLenR = 0.16f
                po.eyes = if (sin(at * 1.3f) > -0.6f) Eyes.HAPPY else Eyes.CLOSED; po.mouth = Mouth.CAT; po.blush = 1f
                po.tilt += sin(at * 2.4f) * 3f; po.squash += 0.05f
            }
            Act.CHASE -> {
                val ph = time * 15f + p.index
                po.walk = ph; po.walkAmt = 1f
                po.armL = 70f + sin(ph) * 40f; po.armR = 70f - sin(ph) * 40f
                po.tilt += 7f; po.squash += abs(sin(ph)) * 0.05f
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.blush = 1f
            }
            Act.HIGHFIVE -> { po.armR = 160f; po.armLenR = 0.18f; po.armL = 60f; po.eyes = Eyes.STAR; po.mouth = Mouth.BIG }
            Act.CHAT -> {
                po.mouth = if (sin(at * 18f) > 0f) Mouth.OPEN else Mouth.SMILE
                po.armR = 75f + sin(at * 6f) * 25f
                po.eyes = Eyes.SPARKLE; po.tilt += sin(at * 4f) * 3f
            }
            Act.SULK -> {
                po.eyes = Eyes.ANGRY; po.mouth = Mouth.FLAT; po.armL = -30f; po.armR = -30f; po.armLenL = 0.06f; po.armLenR = 0.06f
                po.lookX = -0.8f; po.squash += 0.05f; po.earDroop = 0.4f
            }
            Act.POUR -> {
                po.armR = 55f + 20f * sin((at * 1.4f).coerceAtMost(PI.toFloat())); po.armLenR = 0.12f
                po.lookY = 0.8f; po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT
            }
            Act.GIFT -> giftPose(p, po, at, t)
        }
        // a glow creature's light comes up by itself at night
        if (night && gift(p) == app.thematic.character.Gift.GLOW) po.gift = max(po.gift, 0.8f)
        // leaning into a hug or a nap, or a little hop with a friend
        if (p.meet != null) {
            if (p.meetLean != 0f) { po.tilt += p.meetLean; po.pivotY = 0f }   // canvas tilt is in screen space: + leans right
            po.lift += p.meetLift
        }

        if (p.mode == Mode.CLIMB && p.look.breed != null) {
            po.walkAmt = 1f; po.dangle = 0f; po.legsHidden = false; po.tilt = p.wallLean
            po.armL = 18f; po.armR = 18f; po.lift = 0f
        }
        // hold props when we can, otherwise they show in a bubble (see draw)
        if (p.actProp != Prop.NONE && holdable && p.act != Act.IDLE) {
            po.prop = p.actProp; po.propIcon = p.actIcon; po.propText = p.actText; po.propTint = p.actTint
            po.holding = true
            if (p.act != Act.WAVE && p.act != Act.STRETCH && p.act != Act.POSE) {
                po.armL = -68f; po.armR = -68f; po.armLenL = 0.15f; po.armLenR = 0.15f
            }
        }
        // hanging on by one paw while the other waves, bats or droops
        val freeR = p.stance == Perch.HANG && p.mode == Mode.PERCH &&
            (p.act == Act.WAVE || p.act == Act.TIRED || p.act == Act.EXHAUSTED || p.act == Act.SWAT || p.act == Act.POSE)
        if (freeR) po.tilt += 5f * po.facing
        // capes, cloaks and scarf tails trail against the motion and lift when they're airborne
        if (p.look.wear.isNotEmpty()) {
            val ref = 700f * dp
            val sp = hypot(p.velX, p.velY)
            po.wind = (-(p.velX / ref) * po.facing).coerceIn(-1f, 1f)
            po.windUp = when (p.mode) {
                Mode.FALL, Mode.JUMP, Mode.FLOAT, Mode.DRAG -> (sp / ref).coerceIn(0f, 1f)
                Mode.WALK -> 0.12f
                else -> 0f
            }
            if (p.mode == Mode.FLOAT && p.flyCape) { po.windUp = max(po.windUp, 0.85f); if (abs(po.wind) < 0.3f) po.wind = -0.6f }
        }
        if (!(p.mode == Mode.CLIMB && p.look.breed != null)) pinPaws(p, po, freeR)
        // talking out loud: the mouth opens as wide as the voice is loud, the eyes open
        if (p.talk > 0.04f) { po.talk = p.talk.coerceAtMost(1f); if (po.eyes == Eyes.CLOSED) po.eyes = Eyes.OPEN }
        po.alpha = 1f
        p.giftAlpha = 1f
        if (p.act == Act.GIFT && gift(p) == app.thematic.character.Gift.BLINK) {
            val u = (p.actT / max(0.01f, p.actDur)).coerceIn(0f, 1f)
            p.giftAlpha = when { u < 0.32f -> 1f - u / 0.32f; u < 0.62f -> 0f; else -> ((u - 0.62f) / 0.3f).coerceAtMost(1f) }
        }
        p.giftScale = 1f; p.giftDx = 0f; p.giftDy = 0f; p.copies = 0f; p.trailT = 0f; p.giftSX = 1f
        if (p.act == Act.GIFT) giftMotion(p, po)
        if (po.stone <= 0f) p.frozenAt = -1f
    }

    private fun easeBack(x: Float): Float { val k = x.coerceIn(0f, 1f) - 1f; return 1f + k * k * (2.7f * k + 1.7f) }

    /** Zoom: out to one side and back, then the other side. Returns px from home at u. */
    private fun zoomDx(p: Pet, u: Float): Float {
        val half = if (u < 0.5f) 0 else 1
        val k = (u * 2f) % 1f
        val dir = (if (p.x < world.width * 0.5f) 1f else -1f) * (if (half == 0) 1f else -1f)
        val far = min(2.8f * p.size, world.width * 0.3f) * dir
        return when {
            k < 0.14f -> -0.06f * p.size * dir * sstep(k / 0.14f)
            k < 0.3f -> -0.06f * p.size * dir + (far + 0.06f * p.size * dir) * sstep((k - 0.14f) / 0.16f)
            k < 0.58f -> far
            k < 0.74f -> far * (1f - sstep((k - 0.58f) / 0.16f))
            else -> 0f
        }
    }

    /** Where a gift moves, grows, shrinks or copies the creature (drawing only: it never really leaves its spot). */
    private fun giftMotion(p: Pet, po: app.thematic.character.Pose) {
        val u = (p.actT / max(0.01f, p.actDur)).coerceIn(0f, 1f)
        when (gift(p)) {
            app.thematic.character.Gift.VANISH -> {
                po.ghost = sstep(u / 0.16f) * (1f - sstep((u - 0.8f) / 0.12f))
                p.giftDx = sin(time * 23f) * 0.006f * p.size * po.ghost
            }
            app.thematic.character.Gift.TELEPORT -> {
                p.giftAlpha = when {
                    u < 0.1f -> 1f
                    u < 0.14f -> 1f - (u - 0.1f) / 0.04f
                    u < 0.19f -> 0f
                    u < 0.66f -> 1f
                    u < 0.7f -> 1f - (u - 0.66f) / 0.04f
                    u < 0.75f -> 0f
                    else -> 1f
                }
                p.giftDx = if (u >= 0.165f && u < 0.725f) p.teleDx else 0f
                val pin = when {
                    u >= 0.19f && u < 0.3f -> (u - 0.19f) / 0.11f
                    u >= 0.75f -> ((u - 0.75f) / 0.11f).coerceAtMost(1f)
                    else -> 1f
                }
                p.giftScale = 0.6f + 0.4f * easeBack(pin)
            }
            app.thematic.character.Gift.GIANT -> {
                val big = 1.75f
                p.giftScale = when {
                    u < 0.1f -> 1f
                    u < 0.22f -> 1f + (big - 1f) * easeBack((u - 0.1f) / 0.12f)
                    u < 0.8f -> big
                    u < 0.9f -> big - (big - 0.92f) * sstep((u - 0.8f) / 0.1f)
                    else -> 0.92f + 0.08f * sstep((u - 0.9f) / 0.06f)
                }
            }
            app.thematic.character.Gift.TINY -> {
                val small = 0.42f
                p.giftScale = when {
                    u < 0.12f -> 1f - (1f - small) * sstep(u / 0.12f)
                    u < 0.8f -> small
                    else -> small + (1f - small) * easeBack((u - 0.8f) / 0.12f)
                }
                if (u in 0.14f..0.8f) {
                    val k = (u - 0.14f) / 0.66f
                    p.giftDx = sin(k * 2f * PI.toFloat()) * 0.95f * p.size
                    po.facing = if (cos(k * 2f * PI.toFloat()) >= 0f) 1f else -1f
                }
            }
            app.thematic.character.Gift.ZOOM -> {
                p.giftDx = zoomDx(p, u)
                for (k in 0..2) p.trailX[k] = zoomDx(p, (u - 0.022f * (k + 1)).coerceAtLeast(0f))
                p.trailT = (abs(p.giftDx - p.trailX[0]) / (0.5f * p.size)).coerceIn(0f, 1f)
                val moving = abs(p.giftDx - p.trailX[0]) > 0.02f * p.size
                if (moving) {
                    po.facing = if (p.giftDx - p.trailX[0] > 0f) 1f else -1f
                    po.walkAmt = 1f; po.walk = time * 30f; po.tilt = 8f * po.facing
                    po.legsHidden = false; po.earDroop = 0.6f
                }
            }
            app.thematic.character.Gift.COPIES -> p.copies = sstep(u / 0.14f) * (1f - sstep((u - 0.84f) / 0.12f))
            app.thematic.character.Gift.STRETCH -> {
                // a little crouch, then long like warm toffee; it wobbles there and snaps back
                val far = 1.85f
                p.giftSX = when {
                    u < 0.12f -> 1f - 0.08f * sstep(u / 0.12f)
                    u < 0.3f -> 0.92f + (far - 0.92f) * easeBack((u - 0.12f) / 0.18f)
                    u < 0.62f -> far + 0.04f * sin((u - 0.3f) * 40f)
                    u < 0.72f -> far - (far - 0.86f) * sstep((u - 0.62f) / 0.1f)
                    else -> 0.86f + 0.14f * easeBack((u - 0.72f) / 0.16f)
                }
            }
            app.thematic.character.Gift.FLOAT -> {
                // one slow hop: up, a moment hanging in the air, then drifting down like a feather.
                // Up on the status bar there's no sky above it: two low floaty hops out and back instead.
                val room = p.y - bodyH(p) * 1.1f - 2f * dp
                if (room >= 0.9f * p.size) {
                    val h = min(1.2f * p.size, room)
                    val k = when {
                        u < 0.1f -> 0f
                        u < 0.42f -> sstep((u - 0.1f) / 0.32f)
                        u < 0.6f -> 1f + 0.04f * sin((u - 0.42f) * 30f)
                        u < 0.92f -> 1f - sstep((u - 0.6f) / 0.32f)
                        else -> 0f
                    }
                    p.giftDy = -h * k
                } else {
                    // hats and antlers stick up past the head: leave them room too
                    val h = (room - bodyH(p) * 0.3f).coerceIn(0.07f * p.size, 0.5f * p.size)
                    val hop = when { u < 0.1f -> -1f; u < 0.5f -> (u - 0.1f) / 0.4f; u < 0.9f -> 1f + (u - 0.5f) / 0.4f; else -> -1f }
                    if (hop >= 0f) {
                        val leg = hop % 1f
                        val out = if (hop < 1f) sstep(leg) else 1f - sstep(leg)
                        p.giftDx = p.teleDx * out
                        p.giftDy = -h * 4f * leg * (1f - leg)
                        po.facing = if ((hop < 1f) == (p.teleDx > 0f)) 1f else -1f
                    }
                }
            }
            app.thematic.character.Gift.STONE -> {
                po.stone = sstep((u - 0.08f) / 0.14f) * (1f - sstep((u - 0.8f) / 0.06f))
                // a statue doesn't breathe: drawn at the moment it set
                if (u in 0.22f..0.8f) { if (p.frozenAt < 0f) p.frozenAt = time } else p.frozenAt = -1f
                if (u in 0.76f..0.84f) po.shiver = 0.6f
            }
            app.thematic.character.Gift.SHAPESHIFT -> if (u in 0.15f..0.8f) {
                po.shape = p.shapeNo.coerceIn(1, 3)
                po.squash += 0.05f * sin(time * 5f)
            }
            else -> {}
        }
    }

    private fun sstep(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3f - 2f * k) }

    /** How each gift looks while it's being used. Natural first: an animal doing something it almost could. */
    private fun giftPose(p: Pet, po: app.thematic.character.Pose, at: Float, t: Float) {
        val u = (at / max(0.01f, p.actDur)).coerceIn(0f, 1f)
        val sitting = p.mode == Mode.PERCH && (p.stance == Perch.SIT || p.stance == Perch.NAP)
        when (gift(p)) {
            app.thematic.character.Gift.THUNDER -> {
                po.gift = u
                when {
                    // looks up and lifts a paw: the cloud gathers and darkens
                    u < 0.5f -> { po.lookY = -1f; po.eyes = Eyes.WIDE; po.mouth = Mouth.CAT; if (sitting) po.armR = 40f + 110f * sstep(u / 0.35f) }
                    u < 0.6f -> { po.eyes = Eyes.CLOSED; po.mouth = Mouth.OPEN; po.squash += 0.06f }
                    else -> { po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.blush = 1f }
                }
                if (u > 0.56f && u < 0.9f) po.shiver = 0.35f
            }
            app.thematic.character.Gift.RAIN -> { po.gift = 1f; po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT; po.lookY = -0.6f; po.blush = 1f }
            app.thematic.character.Gift.BLINK -> { po.eyes = if (u < 0.3f || u > 0.62f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.CAT; po.gift = 1f }
            app.thematic.character.Gift.FROST -> { po.gift = 1f; po.mouth = Mouth.OPEN; po.eyes = Eyes.HAPPY; po.lookX = 1f }
            app.thematic.character.Gift.BLOOM -> { po.gift = 1f; po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT; po.blush = 1f }
            app.thematic.character.Gift.GLOW -> { po.gift = 1f; po.eyes = Eyes.HAPPY; po.mouth = Mouth.SMILE }
            app.thematic.character.Gift.BUBBLES -> { po.gift = 1f; po.mouth = Mouth.OPEN; po.eyes = Eyes.HAPPY; po.lookY = -0.5f }
            app.thematic.character.Gift.SPARKS -> { po.gift = 1f; po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.tail = 1f }
            app.thematic.character.Gift.BREEZE -> { po.gift = 1f; po.eyes = Eyes.CLOSED; po.mouth = Mouth.SMILE; po.earWiggle = sin(t * 18f) * 0.6f }
            app.thematic.character.Gift.FLY -> {
                // up off its seat for a little hover, wings going, then softly back down
                val e = sin(u * PI.toFloat())
                po.fly = (e * 2.2f).coerceAtMost(1f); po.flapAmt = 1f; po.flap = t * 12f
                if (sitting) po.lift = 0.34f * sstep(e * 1.5f) + sin(t * 12f) * 0.012f * e
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG
            }
            app.thematic.character.Gift.VANISH -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT; po.lookX = sin(t * 1.3f) }
            app.thematic.character.Gift.TELEPORT -> {
                po.gift = u
                when {
                    u < 0.12f -> { po.eyes = Eyes.CLOSED; po.squash += 0.12f * sstep(u / 0.1f); po.mouth = Mouth.CAT }
                    u < 0.68f -> { po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.lookX = if (p.teleDx > 0f) -1f else 1f
                        if (sitting && u in 0.3f..0.6f) po.armR = 130f + 25f * sin(t * 12f) }
                    else -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT }
                }
            }
            app.thematic.character.Gift.GIANT -> {
                po.gift = u
                when {
                    u < 0.1f -> { po.squash += 0.14f * sstep(u / 0.1f); po.eyes = Eyes.CLOSED }
                    u < 0.8f -> {
                        po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.blush = 1f
                        // two heavy happy stomps
                        val st = maxOf(0f, 1f - abs(u - 0.38f) / 0.05f, 1f - abs(u - 0.55f) / 0.05f)
                        po.squash += 0.16f * st
                    }
                    else -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT }
                }
            }
            app.thematic.character.Gift.TINY -> {
                po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN
                if (u in 0.14f..0.8f) { po.walkAmt = 1f; po.walk = t * 22f; po.legsHidden = false; po.earDroop = 0.3f }
            }
            app.thematic.character.Gift.SHIELD -> {
                po.gift = u; po.eyes = if (u < 0.12f) Eyes.CLOSED else Eyes.HAPPY; po.mouth = Mouth.SMILE
                if (sitting && u < 0.86f) { val k = sstep(u / 0.12f); po.armL = 18f + 80f * k; po.armR = 18f + 80f * k }
            }
            app.thematic.character.Gift.ZOOM -> { po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.blush = 1f }
            app.thematic.character.Gift.COPIES -> {
                po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG
                // a little dance the copies copy
                po.squash += 0.06f * sin(t * 9f)
                if (sitting) { po.armL = 60f + 60f * sin(t * 4.5f); po.armR = 60f - 60f * sin(t * 4.5f) }
            }
            app.thematic.character.Gift.QUAKE -> {
                po.gift = u
                when {
                    u < 0.36f -> { val k = sstep(u / 0.3f); po.lift = 0.1f * k; po.squash -= 0.14f * k; po.eyes = Eyes.CLOSED; po.mouth = Mouth.CAT
                        if (sitting) { po.armL = 18f + 130f * k; po.armR = 18f + 130f * k } }
                    u < 0.46f -> { po.squash += 0.24f * (1f - (u - 0.36f) / 0.1f); po.eyes = Eyes.WIDE; po.mouth = Mouth.BIG }
                    else -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.SMILE }
                }
            }
            app.thematic.character.Gift.HEAL -> { po.gift = 1f; po.eyes = Eyes.CLOSED; po.mouth = Mouth.SMILE; po.blush = 1f
                if (sitting) { po.armL = 70f; po.armR = 70f } }
            app.thematic.character.Gift.LIFT -> {
                po.gift = u; po.eyes = if (u < 0.84f) Eyes.WIDE else Eyes.HAPPY; po.mouth = Mouth.CAT; po.lookY = -0.6f; po.lookX = 0.6f
                if (sitting && u < 0.86f) po.armR = 40f + 100f * sstep(u / 0.16f)
            }
            app.thematic.character.Gift.ECHO -> {
                po.gift = u
                when {
                    u < 0.24f -> { po.squash -= 0.1f * sstep(u / 0.2f); po.mouth = Mouth.OPEN; po.eyes = Eyes.OPEN }
                    u < 0.8f -> { po.mouth = Mouth.BIG; po.eyes = Eyes.CLOSED; po.shiver = 0.2f; po.earDroop = -0.2f }
                    else -> { po.mouth = Mouth.CAT; po.eyes = Eyes.HAPPY }
                }
            }
            app.thematic.character.Gift.STILL -> {
                po.gift = u; po.mouth = Mouth.CAT
                po.eyes = if (u in 0.24f..0.8f) Eyes.HAPPY else Eyes.SPARKLE
                if (sitting && u < 0.24f) po.armR = 40f + 100f * sstep(u / 0.2f)
            }
            app.thematic.character.Gift.CLOVER -> {
                po.gift = u; po.lookY = -1f; po.blush = 1f
                po.eyes = if (u < 0.15f) Eyes.CLOSED else Eyes.SPARKLE; po.mouth = if (u < 0.15f) Mouth.CAT else Mouth.BIG
                if (sitting && u > 0.1f && u < 0.7f) po.armR = 120f + 20f * sin(t * 8f)
            }
            app.thematic.character.Gift.FIREFLIES -> {
                po.gift = u; po.mouth = Mouth.OPEN; po.eyes = Eyes.SPARKLE; po.blush = 1f
                // follows them round with its eyes
                po.lookX = cos(t * 1.6f); po.lookY = -0.3f + 0.3f * sin(t * 1.6f)
                if (sitting && u in 0.3f..0.7f) po.armR = 90f + 40f * sin(t * 3f)
            }
            app.thematic.character.Gift.CHARM -> {
                po.gift = u; po.blush = 1f; po.mouth = Mouth.CAT
                po.eyes = if (u < 0.12f) Eyes.CLOSED else Eyes.HEART
                po.tilt += 6f * sin(t * 3f) * sstep(u / 0.2f)
            }
            app.thematic.character.Gift.STRETCH -> {
                po.legsHidden = false
                when {
                    u < 0.12f -> { po.eyes = Eyes.CLOSED; po.mouth = Mouth.CAT }
                    u < 0.62f -> { po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN; po.earDroop = 0.4f }
                    else -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG }
                }
            }
            app.thematic.character.Gift.FLOAT -> {
                val up = u in 0.12f..0.9f
                if (u < 0.12f) { po.squash += 0.12f * sstep(u / 0.1f); po.eyes = Eyes.CLOSED }
                else if (up) {
                    po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG; po.blush = 1f
                    // limbs out, drifting, ears up
                    po.legsHidden = false; po.dangle = 0.4f; po.earDroop = -0.3f
                    po.armL = 110f + 15f * sin(t * 2.5f); po.armR = 110f - 15f * sin(t * 2.5f)
                    po.tilt += 8f * sin(t * 1.4f)
                } else { po.squash += 0.1f * (1f - (u - 0.9f) / 0.1f); po.eyes = Eyes.HAPPY }
            }
            app.thematic.character.Gift.STONE -> {
                when {
                    u < 0.08f -> { po.eyes = Eyes.CLOSED; po.squash += 0.06f }
                    u < 0.8f -> { po.eyes = Eyes.CLOSED; po.mouth = Mouth.CAT; po.blush = 0f; po.earWiggle = 0f }
                    else -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG }
                }
            }
            app.thematic.character.Gift.STARFALL -> {
                po.gift = u; po.lookX = 1f
                po.eyes = if (u < 0.2f) Eyes.CLOSED else Eyes.SPARKLE; po.mouth = if (u < 0.25f) Mouth.CAT else Mouth.BIG
                po.lookY = if (u < 0.5f) -0.8f else 0.2f
                if (sitting && u < 0.62f) po.armR = 40f + 120f * sstep(u / 0.22f)
            }
            app.thematic.character.Gift.SHAPESHIFT -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT; po.blush = 1f }
            app.thematic.character.Gift.NONE -> {}
        }
    }

    /** Hanging (at home or on the way): long arms up to the hold, a heavy pear-shaped body, loose legs. */
    private fun hangPose(p: Pet, po: app.thematic.character.Pose, t: Float) {
        po.walk = t * 2.6f; po.walkAmt = 0.18f
        po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
        po.pivotY = renderer.hangLength(p.look)
        po.squash = po.squash * 0.5f - 0.12f
        po.dangle = 1f
        po.legSwing = (-p.swingV * 0.035f).coerceIn(-0.12f, 0.12f)
        po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT
        po.lookY = max(po.lookY, 0.15f)
        po.earDroop = max(po.earDroop, 0.15f)
    }

    private val loc = FloatArray(2)

    /** Paws holding real things on screen: pin them there in the body's own frame (arms stretch to reach). */
    private fun pinPaws(p: Pet, po: app.thematic.character.Pose, freeR: Boolean) {
        val a = p.pawL; val b = p.pawR
        if (!a.on && !b.on) return
        val s = drawSize(p); val y = drawY(p)
        var ax = 0f; var ay = 0f; var bx = 0f; var by = 0f
        if (a.on) { renderer.toLocal(po, p.x, y, s, a.x, a.y, loc); ax = loc[0]; ay = loc[1] }
        if (b.on) { renderer.toLocal(po, p.x, y, s, b.x, b.y, loc); bx = loc[0]; by = loc[1] }
        // whichever paw is further left in the body's frame belongs to the left arm
        if (a.on && b.on) {
            if (ax <= bx) { po.gripL = true; po.gLX = ax; po.gLY = ay; po.gripR = true; po.gRX = bx; po.gRY = by }
            else { po.gripL = true; po.gLX = bx; po.gLY = by; po.gripR = true; po.gRX = ax; po.gRY = ay }
        } else if (a.on) {
            if (ax < 0f) { po.gripL = true; po.gLX = ax; po.gLY = ay } else { po.gripR = true; po.gRX = ax; po.gRY = ay }
        } else {
            if (bx < 0f) { po.gripL = true; po.gLX = bx; po.gLY = by } else { po.gripR = true; po.gRX = bx; po.gRY = by }
        }
        if (freeR) po.gripR = false
        // climbing: the arm holding lower on the wall is the near one, drawn over the body
        if (p.mode == Mode.CLIMB && po.gripL && po.gripR) po.gripFront = if (po.gLY > po.gRY) -1 else 1
    }

    // ------------------------------------------------------------------
    // Puppets: someone else (the town) moves these characters around
    // ------------------------------------------------------------------

    /** The clock and the effects for puppets: the town's engine has no squad of its own. */
    fun stepPuppets(dt: Float) {
        clock += dt
        fx.step(dt) { }
    }

    /**
     * Bring a puppet's face, springs, little effects and pose up to date. Where it is, which way it
     * faces, whether it walks and what it's doing are the caller's business.
     */
    fun puppet(p: Pet, dt: Float) {
        p.modeT += dt; p.actT += dt
        if (p.actDur > 0f && p.actT >= p.actDur) p.setAct(Act.IDLE, 0f)
        if (p.giftNow != null && p.act != Act.GIFT) p.giftNow = null
        p.stance = p.perch
        val k = 180f; val damp = 11f
        p.squashV += (-k * p.squash - damp * p.squashV) * dt
        p.squash = (p.squash + p.squashV * dt).coerceIn(-0.7f, 0.7f)
        p.squashV = p.squashV.coerceIn(-12f, 12f)
        p.swing += (-p.swing) * min(1f, dt * 4f)
        p.blinkIn -= dt
        if (p.blinkIn <= 0f) { p.blink = 1f; p.blinkIn = 2f + Random.nextFloat() * 3.5f }
        p.blink = (p.blink - dt * 7f).coerceAtLeast(0f)
        if (Random.nextFloat() < dt * 0.4f) { p.lookTX = Random.nextFloat() * 2f - 1f; p.lookTY = Random.nextFloat() * 1.4f - 0.7f }
        p.lookX += (p.lookTX - p.lookX) * min(1f, dt * 6f)
        p.lookY += (p.lookTY - p.lookY) * min(1f, dt * 6f)
        actFx(p, dt)
        if (!p.lastX.isNaN() && dt > 0f) {
            val kv = min(1f, dt * 10f)
            p.velX += ((p.x - p.lastX) / dt - p.velX) * kv
            p.velY += ((p.y - p.lastY) / dt - p.velY) * kv
        }
        p.lastX = p.x; p.lastY = p.y
        buildPose(p)
        p.pose.dirt = p.dirt; p.pose.chub = p.chub
        bounds(p, p.bounds)
    }

    /** Draw a puppet where it stands (its speech bubble too, when [bubble]). */
    fun drawPuppet(c: Canvas, p: Pet, bubble: Boolean = true) {
        if (p.vis <= 0.01f) return
        drawGifted(c, p, p.y, p.size * p.giftScale)
        if (bubble) drawBubbleOf(c, p)
    }

    /** The creature itself, plus what a gift adds: copies at its sides, a trail when it zooms. */
    private fun drawGifted(c: Canvas, p: Pet, y: Float, s: Float) {
        val tm = if (p.still) p.stillAt else if (p.frozenAt >= 0f) p.frozenAt else time
        if (p.giftSX != 1f) {
            // Stretch: longer and a little flatter, from its back end
            val sx = p.giftSX
            val back = p.x + p.giftDx - p.pose.facing * halfW(p) * 0.7f
            c.save(); c.scale(sx, 1f - (sx - 1f) * 0.16f, back, y + p.giftDy)
            p.pose.alpha = p.vis * p.giftAlpha
            renderer.draw(c, p.look, p.pose, p.x + p.giftDx, y + p.giftDy, s, tm)
            c.restore()
            return
        }
        val a = p.vis * p.giftAlpha
        if (p.trailT > 0.05f) for (k in 2 downTo 0) {
            p.pose.alpha = a * p.trailT * (0.32f - 0.09f * k)
            renderer.draw(c, p.look, p.pose, p.x + p.trailX[k], y + p.giftDy, s, tm)
        }
        if (p.copies > 0.01f) for (sd in -1..1 step 2) {
            p.pose.alpha = a * min(1f, p.copies * 1.6f)
            renderer.draw(c, p.look, p.pose, p.x + sd * 1.15f * p.size * p.copies, y + p.giftDy, s * (0.7f + 0.3f * p.copies), tm)
        }
        p.pose.alpha = a
        renderer.draw(c, p.look, p.pose, p.x + p.giftDx, y + p.giftDy, s, tm)
    }

    /** Just a puppet's bubble (drawn after the scenery's night tint so it stays bright). */
    fun drawPuppetBubble(c: Canvas, p: Pet) { if (p.vis > 0.01f) drawBubbleOf(c, p) }

    private fun drawSize(p: Pet) = p.size * (0.9f + 0.1f * p.vis)
    private fun drawY(p: Pet) = p.y - (if (p.mode == Mode.ENTER && p.stance != Perch.CLING) (1f - p.vis) * 5f * dp else 0f)

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    private fun bounds(p: Pet, out: RectF) {
        val s = p.size
        val w = max(halfW(p) * 1.1f, 18f * dp)
        val h = bodyH(p)
        when {
            (p.mode == Mode.PERCH || p.mode == Mode.SHIMMY) && p.stance == Perch.HANG ->
                out.set(p.x - w, p.y - (renderer.hangLength(p.look) + 0.08f) * s, p.x + w, p.y + 6f * dp)
            p.mode == Mode.PERCH && p.stance == Perch.CLING ->
                if (p.clingSide == 1) out.set(p.x - h * 1.25f, p.y - w, p.x, p.y + w) else out.set(p.x, p.y - w, p.x + h * 1.25f, p.y + w)
            else -> out.set(p.x - w, p.y - max(h * 1.3f, 36f * dp), p.x + w, p.y + 0.1f * s)
        }
    }

    /** The body itself (px), no touch slop: what must stay clear of the clock and status icons. */
    fun bodyBox(p: Pet, out: RectF) {
        val w = halfW(p)
        out.set(p.x - w, p.y - bodyH(p), p.x + w, p.y)
    }

    /**
     * Everything a character's drawing can cover (px): ears, hats, stretched arms, a balloon, a tumble.
     * Hosts that give each character its own window size it from this.
     */
    fun visualBounds(p: Pet, out: RectF) {
        val s = drawSize(p)
        val r = max(bodyH(p), halfW(p) * 2f) * 0.5f * p.giftScale
        val cy = drawY(p) - r
        // a generous circle around the body covers any tilt, tumble or squash
        val R = r * 1.75f + 6f * dp
        val cx = p.x + p.giftDx
        out.set(cx - R, cy - R, cx + R, cy + R)
        if (p.copies > 0.01f) { val o = 1.15f * p.size * p.copies; out.union(p.x - o - R, cy - R, p.x + o + R, cy + R) }
        if (p.trailT > 0.05f) for (k in 0..2) out.union(p.x + p.trailX[k] - R, cy - R, p.x + p.trailX[k] + R, cy + R)
        if (gift(p) == app.thematic.character.Gift.STILL || gift(p) == app.thematic.character.Gift.LIFT || gift(p) == app.thematic.character.Gift.CLOVER || gift(p) == app.thematic.character.Gift.CHARM) out.top -= 0.35f * s
        if (p.giftSX > 1f) out.union(p.x - (p.giftSX + 0.3f) * R, cy - R, p.x + (p.giftSX + 0.3f) * R, cy + R)
        if (p.giftDy != 0f) out.top = min(out.top, cy - R + p.giftDy)
        when (gift(p)) {
            app.thematic.character.Gift.STARFALL -> out.union(p.x - 1.8f * s, p.y - 1.5f * s, p.x + 1.8f * s, p.y + 0.1f * s)
            app.thematic.character.Gift.FIREFLIES -> out.union(p.x - 1.1f * s, cy - 0.9f * s, p.x + 1.1f * s, cy + 0.6f * s)
            else -> {}
        }
        if (p.stance == Perch.HANG || p.mode == Mode.SHIMMY || p.mode == Mode.MANTLE || p.mode == Mode.CLIMB) {
            out.top = min(out.top, p.y - (renderer.hangLength(p.look) + 0.25f) * s)
        }
        for (paw in arrayOf(p.pawL, p.pawR)) if (paw.on) out.union(paw.x - 0.15f * s, paw.y - 0.15f * s, paw.x + 0.15f * s, paw.y + 0.15f * s)
        if (p.balloon > 0f) { val b = balloonAt(p); out.union(b[0] - 0.45f * s, b[1] - 0.5f * s, b[0] + 0.45f * s, b[1] + 0.5f * s) }
    }

    /** Everything: characters, their bubbles and the effects (the in-app previews and the a11y overlay). */
    fun draw(c: Canvas) {
        for (p in pets) drawPet(c, p)
        drawOverlays(c)
    }

    /** Bubbles and particles only (a host that draws each character in its own window draws these on top). */
    fun drawOverlays(c: Canvas) {
        drawMeet(c)
        for (p in pets) drawBubbleOf(c, p)
        fx.draw(c)
    }

    fun drawPet(c: Canvas, p: Pet) {
        val shift = world.footShift?.invoke(this, p) ?: 0f
        if (shift == 0f) { drawPetHere(c, p); return }
        c.save(); c.translate(0f, shift)
        drawPetHere(c, p)
        c.restore()
    }

    private fun drawPetHere(c: Canvas, p: Pet) {
        if (p.mode == Mode.HIDDEN || p.vis <= 0.01f || p.meetHidden) return
        // fade + a touch of scale and settle: calm, like a widget easing in
        val s = drawSize(p)
        if (s < 1f) return
        // shadow when standing on something
        if ((p.mode == Mode.PERCH || p.mode == Mode.WALK) && p.stance == Perch.SIT && p.y > world.statusBarH * 1.5f && p.getUp <= 0f) {
            val sw = halfW(p) * 0.8f * (0.9f + 0.1f * p.vis)
            tmpRect.set(p.x - sw, p.y - sw * 0.14f, p.x + sw, p.y + sw * 0.14f)
            shadow.alpha = (0x22 * p.vis).toInt()
            c.drawOval(tmpRect, shadow)
        }
        if (p.balloon > 0.02f && !p.flyCape) drawBalloon(c, p)
        drawGifted(c, p, drawY(p), s * p.giftScale)
    }

    fun drawBubbleOf(c: Canvas, p: Pet) {
        if (p.mode == Mode.HIDDEN || p.vis < 0.95f) return
        // bubbles for things the character can't hold
        val needBubble = p.actProp != Prop.NONE && p.pose.prop == Prop.NONE && p.act != Act.IDLE
        val textBubble = p.actText != null && p.actProp == Prop.NONE
        if (needBubble || textBubble || (p.act == Act.DELIVER && p.actIcon != null && p.pose.prop == Prop.NONE)) {
            val b = bubble
            b.prop = if (needBubble) (if (p.actProp == Prop.PLUG) Prop.BATTERY else p.actProp) else Prop.NONE
            b.icon = p.actIcon; b.text = p.actText; b.tint = p.actTint
            b.life = p.actT; b.max = if (p.actDur > 0f) p.actDur else 3f
            val bs = max(20f * dp, p.size * 0.62f)
            val bx = (p.headX() + p.size * 0.55f * (if (p.x > world.width * 0.7f) -1f else 1f)).within(bs, world.width - bs)
            var by = p.headY() - bs * 0.35f
            if (p.stance == Perch.HANG && p.mode == Mode.PERCH) by = p.y + bs * 1.2f
            if (!world.trayBelow && (p.stance == Perch.NAP || (p.stance == Perch.SIT && p.y < world.statusBarH * 1.6f))) by = world.statusBarH + bs * 1.3f
            // a floor high up the screen, right under a bar: beside the head, not over the bar
            world.capY()?.let { cap -> by = max(by, cap + bs * 1.2f) }
            fx.drawBubble(c, b, bx, by, bs, time)
        }
    }

    private val balloonFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val balloonLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val balloonPath = android.graphics.Path()

    /** A party balloon on a string, tied to the raised paw. Grows while being blown up. */
    private fun drawBalloon(c: Canvas, p: Pet) {
        val s = drawSize(p)
        val b = balloonAt(p)
        val k = Fx.easeOutBack(p.balloon.coerceIn(0f, 1f))
        val rx = 0.3f * s * k; val ry = 0.36f * s * k
        // the paw: up and to the side
        val hx = p.x + p.facing * 0.42f * s
        val hy = p.y - (renderer.shoulderHeight(p.look) + 0.27f) * s
        val bx = if (p.balloon < 1f) hx + p.facing * 0.1f * s else b[0]
        val by = if (p.balloon < 1f) hy - (0.15f * s + ry) else b[1]
        balloonLine.color = 0xFF6B5A7A.toInt(); balloonLine.strokeWidth = max(1f, 0.025f * s)
        balloonPath.reset(); balloonPath.moveTo(hx, hy)
        balloonPath.quadTo((hx + bx) / 2f + sin(time * 3f) * 0.06f * s, (hy + by + ry) / 2f, bx, by + ry)
        c.drawPath(balloonPath, balloonLine)
        val col = balloonColor(p)
        balloonFill.color = col
        tmpRect.set(bx - rx, by - ry, bx + rx, by + ry)
        c.drawOval(tmpRect, balloonFill)
        // knot
        balloonPath.reset()
        balloonPath.moveTo(bx, by + ry * 0.92f); balloonPath.lineTo(bx - 0.05f * s * k, by + ry + 0.07f * s * k); balloonPath.lineTo(bx + 0.05f * s * k, by + ry + 0.07f * s * k); balloonPath.close()
        c.drawPath(balloonPath, balloonFill)
        balloonLine.color = app.thematic.character.Colors.darken(col, 0.35f); balloonLine.strokeWidth = max(1f, 0.035f * s)
        c.drawOval(tmpRect, balloonLine)
        // shine
        balloonFill.color = 0x88FFFFFF.toInt()
        tmpRect.set(bx - rx * 0.55f, by - ry * 0.7f, bx - rx * 0.15f, by - ry * 0.15f)
        c.drawOval(tmpRect, balloonFill)
    }

    private val bubble = Bubble()

    companion object {
        /** The animation clock wraps every hour: one invisible hiccup an hour instead of days of drift. */
        const val ANIM_WRAP = 3600.0
        /** An animal walking up the screen's edge turns about its middle, this high above its feet (units). */
        const val WALL_PIVOT = 0.3f
        /** Walk cycles are sines of whole multiples of the phase, so 64 full turns wrap seamlessly. */
        val WALK_WRAP = (2.0 * PI * 64.0).toFloat()

        /** What a character looks like today: the app puts the wardrobe in here (outfits, seasons). */
        @Volatile var dress: (Member) -> app.thematic.character.Look = { it.look }
        /** Bumped when outfits change, so every engine (previews and the overlay) redresses its pets. */
        @Volatile var dressVersion = 0
        /** Every engine still in memory (weak), for the debug report and leak tests. */
        val alive = java.util.WeakHashMap<Engine, Boolean>()
        fun aliveCount() = synchronized(alive) { alive.size }

        /** How small and how big one character can be made next to the others. */
        const val MIN_GROW = 0.5f
        const val MAX_GROW = 10f
        val DEFAULT_FAVORITES = listOf(
            "com.instagram.android", "com.anthropic.claude", "com.facebook.katana", "com.whatsapp",
            "com.zhiliaoapp.musically", "com.google.android.youtube", "com.spotify.music", "com.google.android.gm",
            "com.snapchat.android", "com.openai.chatgpt", "com.twitter.android", "com.pinterest",
        )

        fun isNight(hour: Int) = hour >= 23 || hour < 6
    }
}

/**
 * Where to sit on a stretch of floor between [lo] and [hi], wanting [x], with [n] others already sitting at
 * [at] who each need [need] of room from us. [x] itself if it's free enough; otherwise the nearest spot
 * right beside one of them that's free of all of them; and if there's no such spot, [x] after all (snug
 * next to them, rather than shuffling about). Asking again from the answer gives the same answer: checking
 * one neighbour at a time didn't, and a character squeezed between two others went back and forth
 * between them several times a second.
 */
/** Kept between two edges; when someone is too big for the room there is (the edges cross), the middle of it. */
internal fun Float.within(lo: Float, hi: Float): Float = if (lo > hi) (lo + hi) / 2f else coerceIn(lo, hi)

internal fun roomOnFloor(x: Float, at: FloatArray, need: FloatArray, n: Int, lo: Float, hi: Float): Float {
    fun clash(c: Float): Boolean {
        for (i in 0 until n) if (abs(at[i] - c) < need[i] * 0.85f) return true
        return false
    }
    if (!clash(x)) return x
    var best = Float.NaN
    for (i in 0 until n) for (side in 0..1) {
        val c = if (side == 0) at[i] + need[i] else at[i] - need[i]
        if (c < lo || c > hi || clash(c)) continue
        if (best.isNaN() || abs(c - x) < abs(best - x)) best = c
    }
    return if (best.isNaN()) x else best
}
