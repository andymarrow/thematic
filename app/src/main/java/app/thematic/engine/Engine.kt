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
        val disabled: Set<Act> = emptySet(),
        val favorites: List<String> = DEFAULT_FAVORITES,
    )

    val renderer = CharacterRenderer()
    val fx = Fx()
    val pets = ArrayList<Pet>()
    var config = Config()

    /** Optional diagnostics hook: short notes about fades and hops (debug report). */
    var note: ((String) -> Unit)? = null

    /** Care hook: things that happened out on the phone ("eat", "pat", "tumble", "shake", "delivery", "charge"). */
    var onCare: ((Pet, String) -> Unit)? = null
    var time = 0f
        private set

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
    private var lastDrop = 0f

    /** Preview mode: everyone sits on these spots instead of the real phone layout. */
    var pins: List<Pair<Float, Float>>? = null
    var pinSize = 0f
    /** Preview mode: loop one move forever (the "Moves" gallery). */
    var demo: Demo? = null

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
            p.member = m; p.look = m.look; p.spot = spot
            pets.add(p)
        }
        lastPlan = -1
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
    private fun hangSize() = 27f * dp * config.scale
    private fun sitSize() = 30f * dp * config.scale
    private fun clingSize() = 30f * dp * config.scale
    private fun tinySize(p: Pet): Float {
        val h = renderer.bodyHeight(p.look.species)
        val s = config.scale.coerceIn(0.7f, 1.3f)
        return (world.statusBarH * 0.6f * s / h).coerceIn(11f * dp, 26f * dp)
    }

    private fun halfW(p: Pet, size: Float = p.size) = renderer.bodyWidth(p.look.species) * size * 0.5f
    private fun bodyH(p: Pet, size: Float = p.size) = renderer.bodyHeight(p.look.species) * size

    // ------------------------------------------------------------------
    // Planning: where does each character live right now?
    // ------------------------------------------------------------------

    private fun planAll() {
        val usedAnchors = HashSet<String>()
        val usedIcons = HashSet<String>()
        // keyboard pet
        keyboardPet = if (world.keyboardTop != null && (config.inApps == InApps.FOLLOW || !world.knowsForeground)) {
            keyboardPet?.takeIf { it in pets } ?: pets.firstOrNull { it.spot == Spot.APPS || it.spot == Spot.ROAM }
                ?: pets.firstOrNull { it.spot == Spot.NOTIFICATIONS } ?: pets.lastOrNull()
        } else null

        var rowCursor = Float.NaN
        val clockSide = world.clockSide()
        pins?.let { pin ->
            if (pin.isEmpty()) return
            for (p in pets) {
                val (px, py) = pin[pets.indexOf(p) % pin.size]
                p.perch = Perch.SIT; p.targetSize = pinSize; p.iconId = null
                if (p.mode != Mode.WALK) { p.homeX = px; p.homeY = py }
                p.homeValid = true
            }
            return
        }
        val inApp = world.knowsForeground && !world.onHomeScreen
        for (p in pets) {
            p.homeValid = false
            if (world.hideAll || world.landscape) continue
            if (inApp && config.inApps == InApps.HIDE) continue
            if (inApp && config.inApps == InApps.STATUS_BAR && (p.spot == Spot.APPS || p.spot == Spot.ROAM)) continue
            if (p === keyboardPet && world.keyboardTop != null) {
                p.perch = Perch.SIT
                p.targetSize = sitSize() * 0.85f
                p.homeX = world.width - 44f * dp
                p.homeY = world.keyboardTop!! + 4f * dp
                p.homeValid = true
                continue
            }
            when (p.spot) {
                Spot.BATTERY -> planHang(p, listOf(AnchorKind.BATTERY, AnchorKind.SIGNAL, AnchorKind.WIFI), usedAnchors)
                Spot.SIGNAL -> planHang(p, listOf(AnchorKind.WIFI, AnchorKind.SIGNAL, AnchorKind.BATTERY), usedAnchors)
                Spot.CLOCK, Spot.NOTIFICATIONS -> {
                    val size = tinySize(p)
                    p.targetSize = size
                    val w = halfW(p, size) * 2f
                    val gap = 3f * dp
                    if (rowCursor.isNaN()) {
                        val clock = world.status(AnchorKind.CLOCK)
                        rowCursor = when {
                            clock == null -> 24f * dp
                            clockSide == 1 -> clock.rect.left - gap
                            else -> clock.rect.right + gap
                        }
                    }
                    if (p.spot == Spot.NOTIFICATIONS) {
                        world.status(AnchorKind.NOTIFS)?.let { n ->
                            rowCursor = if (clockSide == 1) min(rowCursor, n.rect.left - gap) else max(rowCursor, n.rect.right + gap)
                        }
                    }
                    var cx = if (clockSide == 1) rowCursor - w / 2f else rowCursor + w / 2f
                    // keep clear of the camera hole
                    world.cutout?.let { cut ->
                        if (cx + w / 2f > cut.left - gap && cx - w / 2f < cut.right + gap) {
                            cx = if (clockSide == 1) cut.left - gap - w / 2f else cut.right + gap + w / 2f
                        }
                    }
                    rowCursor = if (clockSide == 1) cx - w / 2f - gap else cx + w / 2f + gap
                    p.perch = if (p.spot == Spot.CLOCK) Perch.NAP else Perch.SIT
                    p.homeX = cx
                    p.homeY = world.statusBarH - 1f * dp
                    p.homeValid = true
                }
                Spot.CAMERA -> {
                    val size = tinySize(p) * 1.05f
                    p.targetSize = size
                    val cut = world.cutout
                    p.perch = Perch.ORBIT
                    if (cut != null && cut.width() < world.width * 0.5f) {
                        p.homeX = cut.right + 3f * dp + halfW(p, size)
                        p.homeY = world.statusBarH - 1f * dp
                    } else {
                        p.homeX = world.width / 2f
                        p.homeY = world.statusBarH - 1f * dp
                    }
                    p.homeValid = true
                }
                Spot.APPS -> {
                    if (world.onHomeScreen && world.appIcons.isNotEmpty()) planIcon(p, usedIcons)
                    else if (!world.onHomeScreen) planCling(p, 1)
                    // no icons found on this launcher (yet): wait on the dock line rather than not showing up at all
                    else { p.iconId = null; planFloor(p) }
                }
                Spot.ROAM -> if (world.onHomeScreen) planFloor(p) else planCling(p, -1)
            }
        }
    }

    private fun planHang(p: Pet, kinds: List<AnchorKind>, used: HashSet<String>) {
        val size = hangSize()
        p.targetSize = size
        p.perch = Perch.HANG
        var a: Anchor? = null
        for (k in kinds) {
            val c = world.status(k) ?: continue
            if (c.id !in used) { a = c; break }
        }
        val reach = renderer.hangReach(p.look, handsUp)
        if (a != null) {
            used.add(a.id)
            p.anchorId = a.id
            // paws grip the bottom edge of the icon; the body dangles below the bar
            p.homeX = a.rect.centerX().coerceIn(halfW(p, size) + 3f * dp, world.width - halfW(p, size) - 3f * dp)
            p.homeY = max(a.rect.bottom, world.statusBarH * 0.8f) + (reach - 0.05f) * size
        } else {
            // no icon found: hang from the right side of the status bar
            p.anchorId = null
            p.homeX = world.width - (p.index + 1) * 60f * dp
            p.homeY = world.statusBarH + reach * size - 4f * dp
        }
        p.homeValid = true
    }

    private fun planIcon(p: Pet, used: HashSet<String>) {
        val size = sitSize()
        p.targetSize = size
        p.perch = Perch.SIT
        var icon = world.appIcons.firstOrNull { it.id == p.iconId }
        // our icon left the screen (page swipe): stay in the same grid cell if the new page has an
        // icon there, so they ride along with the page instead of vanishing or leaping
        if (icon == null && p.iconId != null && p.mode != Mode.HIDDEN) {
            icon = world.appIcons.filter { it.id !in used }
                .minByOrNull { hypot(it.rect.centerX() - p.homeX, it.rect.top + 5f * dp - p.homeY) }
                ?.takeIf { hypot(it.rect.centerX() - p.homeX, it.rect.top + 5f * dp - p.homeY) < 40f * dp }
        }
        if (icon == null || icon.id in used) {
            val free = world.appIcons.filter { it.id !in used }
            icon = config.favorites.firstNotNullOfOrNull { f -> free.firstOrNull { it.pkg == f } }
                ?: free.getOrNull((p.index * 3) % max(1, free.size))
        }
        if (icon == null) { planCling(p, 1); return }
        used.add(icon.id)
        p.iconId = icon.id
        p.homeX = icon.rect.centerX()
        p.homeY = icon.rect.top + 5f * dp
        p.homeValid = true
    }

    private fun planFloor(p: Pet) {
        p.targetSize = sitSize()
        p.perch = Perch.SIT
        if (p.mode != Mode.WALK && !(p.homeX > 0f && p.homeY >= world.floorY() - 1f && p.homeX < world.width)) {
            p.homeX = world.width * (0.15f + 0.7f * ((p.index * 0.37f + 0.2f) % 1f))
        }
        p.homeY = world.floorY()
        p.homeValid = true
    }

    private fun planCling(p: Pet, side: Int) {
        val size = clingSize()
        p.targetSize = size
        p.perch = Perch.CLING
        p.clingSide = side
        val idx = pets.filter { it.spot == p.spot }.indexOf(p).coerceAtLeast(0)
        p.homeX = if (side == 1) world.width + 2f * dp else -2f * dp
        var y = world.height * (if (side == 1) 0.42f else 0.58f) + idx * 90f * dp
        world.keyboardTop?.let { kt -> if (y > kt - 40f * dp) y = kt - 60f * dp - idx * 80f * dp }
        p.homeY = y
        p.homeValid = true
    }

    private val handsUp = app.thematic.character.Pose().apply { armLenL = 0.56f; armLenR = 0.56f }

    // ------------------------------------------------------------------
    // Simulation
    // ------------------------------------------------------------------

    fun step(dtIn: Float) {
        val dt = dtIn.coerceIn(0f, 0.05f)
        time += dt
        fx.scale = ((if (pins != null) pinSize else sitSize()) / (42f * dp)).coerceIn(0.55f, 1.6f)
        sinceAnyTouch += dt
        stepTilt(dt)
        if (lastPlan != world.version || (time * 2f).toInt() != ((time - dt) * 2f).toInt()) {
            planAll(); lastPlan = world.version
        }
        for (p in pets) stepPet(p, dt)
        fx.step(dt) { food -> food.target?.let { eat(it, food.prop) } }
        if (sinceAnyTouch > 60f * 25f) { sinceAnyTouch = 0f; onEvent(PhoneEvent.Bored) }
    }

    private fun stepPet(p: Pet, dt: Float) {
        p.modeT += dt
        p.actT += dt
        p.sinceTouch += dt
        // needs
        p.hunger = (p.hunger - dt * 0.0055f).coerceIn(0f, 100f)
        p.joy = (p.joy - dt * 0.0035f).coerceIn(0f, 100f)
        p.energy = if (p.act == Act.SLEEP) (p.energy + dt * 0.05f).coerceAtMost(100f) else (p.energy - dt * 0.003f).coerceAtLeast(0f)

        // visibility: soft fades only. Hidden characters keep their spot, needs and mood,
        // so leaving an app or unlocking the phone brings them straight back where they were.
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
                p.mode = Mode.HIDDEN; p.modeT = 0f; p.stranded = false
                p.appearDelay = 0.02f + (p.index % 6) * 0.04f
            }
            return
        } else if (!wanted) {
            return
        }

        // size eases towards its target (status bar <-> app icon sizes)
        p.size += (p.targetSize - p.size) * (1f - Math.pow(0.0005, dt.toDouble()).toFloat())
        if (p.mode == Mode.ENTER) {
            p.appear = (p.appear + dt * 4.2f).coerceAtMost(1f)
            p.vis = Fx.easeOutCubic(p.appear)
            p.x = p.homeX; p.y = p.homeY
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
            else -> {}
        }

        // act expiry & thinking
        if (p.actDur > 0f && p.actT >= p.actDur) { p.setAct(moodAct(p), 0f) }
        demo?.let { d -> if (p.act != d.act && p.mode == Mode.PERCH && p.recover <= 0f) p.setAct(d.act, 5f, d.prop, null, d.text, d.tint) }
        if (p.recover > 0f) p.recover -= dt
        p.think -= dt
        if (demo == null && p.think <= 0f && p.mode == Mode.PERCH && p.recover <= 0f) {
            if (p.actDur <= 0f || p.act == Act.IDLE) think(p)
            p.think = thinkDelay(p)
        }
        if (p.actDur <= 0f) {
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
        buildPose(p)
        p.pose.dirt = p.dirt; p.pose.chub = p.chub
        bounds(p, p.bounds)
    }

    /** Quietly fade in at home: no puffs, no sparkles, no pop. */
    private fun appear(p: Pet) {
        p.mode = Mode.ENTER; p.modeT = 0f; p.appear = 0f; p.vis = 0f
        p.size = p.targetSize
        p.x = p.homeX; p.y = p.homeY; p.vx = 0f; p.vy = 0f
        p.spin = 0f; p.squash = 0f; p.squashV = 0f; p.swingV = 0f
        p.swing = if (p.perch == Perch.HANG) atan2(gx, gy) else 0f
        p.wandered = false; p.teleport = false
        p.bubble = null
    }

    private fun stepPerch(p: Pet, dt: Float) {
        if (p.stranded) { stepStranded(p, dt); return }
        val dx = p.homeX - p.x
        val dy = p.homeY - p.y
        val d = hypot(dx, dy)
        if (d > 36f * dp && p.recover <= 0f) {
            // knocked off, or the spot itself moved (new notification icons, a new home page):
            // hop over there. Never a fade: fades only mean "hidden on purpose".
            note?.invoke("hop ${p.member.name} ${(d / dp).toInt()}dp")
            jumpTo(p, p.homeX, p.homeY, spin = false)
            return
        }
        val f = 1f - Math.pow(0.0004, dt.toDouble()).toFloat()
        p.x += dx * f; p.y += dy * f

        when (p.perch) {
            Perch.HANG -> {
                // pendulum hanging straight down relative to real gravity
                val target = atan2(gx, gy)
                val acc = -14f * sin(p.swing - target) - 1.6f * p.swingV
                p.swingV += acc * dt
                p.swing += p.swingV * dt
            }
            Perch.SIT -> {
                // tilt the phone and sitters slide around
                if (abs(gx) > 0.42f && p.spot == Spot.ROAM && world.onHomeScreen) {
                    p.homeX = (p.homeX + gx * 260f * dp * dt).coerceIn(halfW(p), world.width - halfW(p))
                    p.facing = sign(gx)
                    if (p.act == Act.IDLE) p.setAct(Act.SURPRISED, 0.8f)
                } else if (tiltHeld && p.iconId != null && p.recover <= 0f) {
                    // the phone is held sideways: slip off the icon once, then stay down until it's upright
                    fall(p, gx * 300f * dp, -100f * dp)
                    p.stranded = true
                    onCare?.invoke(p, "tumble")
                }
                p.swing += (atan2(gx, gy) * 0.25f - p.swing) * min(1f, dt * 4f)
            }
            else -> p.swing += (atan2(gx, gy) * 0.2f - p.swing) * min(1f, dt * 4f)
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
                jumpTo(p, p.homeX, p.homeY, spin = false)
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

    private fun stepWalk(p: Pet, dt: Float) {
        val dx = p.walkTo - p.x
        if (abs(dx) < 4f * dp) {
            p.mode = Mode.PERCH; p.modeT = 0f
            p.homeX = p.x
            return
        }
        p.facing = sign(dx)
        p.x += sign(dx) * min(abs(dx), p.walkSpeed * dt)
        p.walkPhase += dt * p.walkSpeed / (p.size * 0.12f)
        p.y += (p.homeY - p.y) * min(1f, dt * 10f)
    }

    fun jumpTo(p: Pet, tx: Float, ty: Float, spin: Boolean) {
        p.jx0 = p.x; p.jy0 = p.y; p.jx1 = tx; p.jy1 = ty
        val d = hypot(tx - p.x, ty - p.y)
        p.jDur = (0.32f + d / (2400f * dp)).coerceIn(0.32f, 0.95f)
        p.jH = 30f * dp + d * 0.22f + max(0f, p.y - ty) * 0.15f
        p.jumpSpin = if (spin) 1f else 0f
        p.mode = Mode.JUMP; p.modeT = 0f
        p.facing = if (tx >= p.x) 1f else -1f
        p.kick(-1.2f)
    }

    private fun stepJump(p: Pet, dt: Float) {
        val t = (p.modeT / p.jDur).coerceAtMost(1f)
        val e = t * t * (3f - 2f * t)
        p.x = p.jx0 + (p.jx1 - p.jx0) * e
        p.y = p.jy0 + (p.jy1 - p.jy0) * t - 4f * p.jH * t * (1f - t)
        p.spin = p.jumpSpin * t * 360f
        if (t >= 1f) {
            p.mode = Mode.PERCH; p.modeT = 0f; p.spin = 0f
            p.wandered = false
            p.kick(2.2f)
            p.swingV += (p.jx1 - p.jx0).sign * 2f
            fx.spawn(FxKind.PUFF, p.x, p.y, p.size * 0.35f) { max = 0.35f }
        }
    }

    fun fall(p: Pet, vx: Float, vy: Float) {
        p.vx = vx; p.vy = vy
        p.wandered = true
        p.mode = Mode.FALL; p.modeT = 0f
        p.iconId = p.iconId // keep preference
    }

    private fun stepFall(p: Pet, dt: Float) {
        val g = 2600f * dp
        p.vx += gx * g * dt
        p.vy += gy * g * dt
        p.vx *= (1f - 0.4f * dt)
        val prevY = p.y
        p.x += p.vx * dt
        p.y += p.vy * dt
        p.spin += p.vx * dt * 0.25f
        val hw = halfW(p)
        if (p.x < hw) { p.x = hw; p.vx = abs(p.vx) * 0.45f; p.kick(1.5f); wallHit(p) }
        if (p.x > world.width - hw) { p.x = world.width - hw; p.vx = -abs(p.vx) * 0.45f; p.kick(1.5f); wallHit(p) }
        val top = bodyH(p) + 4f * dp
        if (p.y < top) { p.y = top; p.vy = abs(p.vy) * 0.3f }
        if (p.vy > 0f) {
            var landY = world.floorY()
            if (world.onHomeScreen) {
                for (ic in world.appIcons) {
                    val ly = ic.rect.top + 5f * dp
                    if (prevY <= ly && p.y >= ly && p.x > ic.rect.left - 4f * dp && p.x < ic.rect.right + 4f * dp) { landY = ly; break }
                }
            }
            world.keyboardTop?.let { kt -> if (prevY <= kt + 4f * dp && p.y >= kt + 4f * dp) landY = min(landY, kt + 4f * dp) }
            if (p.y >= landY) land(p, landY)
        }
        if (p.modeT > 6f) land(p, world.floorY())
    }

    private fun wallHit(p: Pet) {
        if (abs(p.vx) > 900f * dp) fx.burst(FxKind.STAR, p.x, p.y - bodyH(p) * 0.6f, fx.d(10f * dp), 4, 220f * dp)
    }

    private fun land(p: Pet, ly: Float) {
        if (tiltHeld) p.stranded = true
        val impact = p.vy
        p.y = ly
        p.vy = 0f; p.vx = 0f; p.spin = 0f
        p.mode = Mode.PERCH; p.modeT = 0f
        p.homeX = p.x; p.homeY = ly
        p.kick(min(4f, 1.5f + impact / (600f * dp)))
        fx.spawn(FxKind.PUFF, p.x - halfW(p) * 0.6f, ly, p.size * 0.3f) { vx = -40f * dp; max = 0.4f }
        fx.spawn(FxKind.PUFF, p.x + halfW(p) * 0.6f, ly, p.size * 0.3f) { vx = 40f * dp; max = 0.4f }
        if (impact > 1500f * dp) {
            p.setAct(Act.DIZZY, 2.2f)
            p.recover = 2.4f
        } else {
            p.recover = 1.0f
        }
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
    private var lastTap = 0f

    fun tap(p: Pet) {
        touched(p)
        if (time - lastTap < 1.2f) tapCount++ else tapCount = 1
        lastTap = time
        p.kick(3.5f)
        if (p.hunger < 45f) { feed(p); return }
        if (p.act == Act.SLEEP) {
            p.setAct(Act.SURPRISED, 1.2f)
            fx.spawn(FxKind.EXCLAIM, p.headX(), overHead(p, 14f * dp), fx.d(22f * dp)) { max = 1f }
            return
        }
        if (tapCount >= 3) {
            p.setAct(Act.LOVE, 2.2f)
            fx.burst(FxKind.HEART, p.headX(), p.headY(), fx.d(14f * dp), 6, 160f * dp)
        } else {
            p.setAct(Act.GIGGLE, 1.1f)
            repeat(2) { fx.spawn(FxKind.HEART, p.headX() + (Random.nextFloat() - 0.5f) * 30f * dp, p.headY(), fx.d(12f * dp)) { vy = -90f * dp; max = 1.1f } }
        }
        p.joy = (p.joy + 4f).coerceAtMost(100f)
        onCare?.invoke(p, "pat")
    }

    fun doubleTap(p: Pet) {
        touched(p)
        if (p.mode == Mode.PERCH && p.perch != Perch.HANG && p.perch != Perch.CLING) {
            p.setAct(Act.SPIN, 0.9f)
            jumpTo(p, p.x, p.y, spin = true)
            p.jH = 70f * dp
        } else {
            p.swingV += 6f
            p.setAct(Act.CELEBRATE, 1.2f)
        }
        fx.burst(FxKind.STAR, p.headX(), p.headY(), fx.d(12f * dp), 5, 200f * dp)
    }

    fun pickUp(p: Pet, x: Float, y: Float) {
        touched(p)
        p.mode = Mode.DRAG; p.modeT = 0f
        p.wandered = true; p.teleport = false; p.vis = max(p.vis, 0.6f)
        p.dragX = x; p.dragY = y; p.dragPrevX = x
        p.setAct(if (p.joy > 50f) Act.GIGGLE else Act.SURPRISED, 0f)
        p.kick(-2f)
    }

    fun dragTo(p: Pet, x: Float, y: Float) {
        p.dragX = x; p.dragY = y
    }

    private fun stepDrag(p: Pet, dt: Float) {
        val tx = p.dragX
        val ty = p.dragY + bodyH(p) * 1.02f
        val vx = (p.dragX - p.dragPrevX) / max(dt, 0.001f)
        p.dragPrevX = p.dragX
        p.dragVx += (vx - p.dragVx) * min(1f, dt * 10f)
        p.x += (tx - p.x) * min(1f, dt * 22f)
        p.y += (ty - p.y) * min(1f, dt * 22f)
        val target = atan2(gx, gy) - (p.dragVx / (3000f * dp)).coerceIn(-1.2f, 1.2f)
        p.swingV += (-16f * sin(p.swing - target) - 2.2f * p.swingV) * dt
        p.swing += p.swingV * dt
    }

    fun release(p: Pet, vx: Float, vy: Float) {
        val maxV = 5200f * dp
        val l = hypot(vx, vy)
        val k = if (l > maxV) maxV / l else 1f
        p.iconId = null
        p.setAct(if (l > 1400f * dp) Act.SURPRISED else Act.IDLE, 0f)
        fall(p, vx * k, vy * k)
    }

    private fun touched(p: Pet) { p.sinceTouch = 0f; sinceAnyTouch = 0f }

    private fun feed(p: Pet) {
        val foods = listOf(Prop.FISH, Prop.COOKIE, Prop.ONIGIRI, Prop.STRAWBERRY, Prop.CARROT, Prop.ICECREAM)
        val food = when (p.look.species) {
            Species.CAT -> Prop.FISH
            Species.BUNNY -> Prop.CARROT
            Species.BEAR -> Prop.COOKIE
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
    fun perform(p: Pet, a: Act, dur: Float, prop: Prop = Prop.NONE) {
        touched(p)
        p.setAct(a, dur, prop)
        p.kick(1.6f)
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
        return base * (0.6f + Random.nextFloat() * 0.8f) * (if (powerSave) 2f else 1f)
    }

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
        if (p.hunger < 35f && r < 0.25f && allowed(Act.HUNGRY)) { p.setAct(Act.HUNGRY, 5f, Prop.SIGN, text = "feed me!"); return }
        if (p.joy < 25f && r < 0.2f && allowed(Act.BORED)) { p.setAct(Act.BORED, 4f); return }
        when (p.perch) {
            Perch.HANG -> when {
                r < 0.22f -> { p.swingV += (if (Random.nextBoolean()) 1f else -1f) * (2f + Random.nextFloat() * 2f) }
                r < 0.36f && allowed(Act.WAVE) -> p.setAct(Act.WAVE, 2f)
                r < 0.46f && allowed(Act.YAWN) -> p.setAct(Act.YAWN, 1.6f)
                r < 0.4f && (pers == Personality.PLAYFUL || pers == Personality.ENERGETIC) && time - lastDrop > 90f -> {
                    lastDrop = time
                    // let go, then jump back up
                    p.setAct(Act.SURPRISED, 0.6f)
                    fall(p, (Random.nextFloat() - 0.5f) * 200f * dp, -200f * dp)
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
                p.iconId != null && r < 0.3f -> {
                    // hop over to another app
                    val others = world.appIcons.filter { it.id != p.iconId && pets.none { q -> q.iconId == it.id } }
                    // a deliberate hop: jump there (wandered), never the fade used when the screen itself changes
                    others.randomOrNull()?.let { p.iconId = it.id; p.wandered = true; lastPlan = -1 }
                }
                p.iconId != null && r < 0.5f -> {
                    val ic = world.anchor(p.iconId)
                    val cat = AppCategory.of(ic?.pkg)
                    p.setAct(Act.PLAY, 3.5f, cat.prop, ic?.pkg?.let { apps.icon(it) }, tint = cat.tint)
                }
                p.spot == Spot.ROAM && world.onHomeScreen && r < 0.55f -> {
                    p.walkTo = (halfW(p) + Random.nextFloat() * (world.width - 2f * halfW(p)))
                    p.walkSpeed = (if (pers == Personality.ENERGETIC) 120f else 70f) * dp
                    p.mode = Mode.WALK; p.modeT = 0f
                }
                p.spot == Spot.ROAM && world.onHomeScreen && r < 0.65f -> {
                    val side = if (p.x < world.width / 2f) -1 else 1
                    p.clingSide = side
                    p.mode = Mode.CLIMB; p.modeT = 0f
                    p.x = if (side == 1) world.width - halfW(p) * 0.2f else halfW(p) * 0.2f
                }
                r < 0.72f && allowed(Act.DANCE) -> p.setAct(Act.DANCE, 3f)
                r < 0.8f && allowed(Act.PLAY) -> p.setAct(Act.PLAY, 4f, Prop.YARN, tint = p.look.accent)
                r < 0.88f && allowed(Act.WAVE) -> p.setAct(Act.WAVE, 1.8f)
                else -> p.setAct(Act.SLEEP, 6f)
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

    private fun stepClimb(p: Pet, dt: Float) {
        p.y -= 60f * dp * dt
        p.walkPhase += dt * 9f
        if (p.modeT > 2.5f + p.index || p.y < world.height * 0.35f) {
            jumpTo(p, (world.width / 2f) + (Random.nextFloat() - 0.5f) * world.width * 0.5f, world.floorY(), spin = Random.nextBoolean())
            p.homeX = p.jx1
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
            is PhoneEvent.Keyboard -> { world.keyboardTop = e.top; world.version++ }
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
            if (p.perch == Perch.CLING) { p.kick(3f); p.setAct(Act.DIZZY, 1.6f); continue }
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
            else -> p.fxTimer = 0.5f
        }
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

        when (p.mode) {
            Mode.PERCH, Mode.ENTER -> when (p.perch) {
                Perch.HANG -> {
                    po.armL = 174f; po.armR = 168f
                    po.armLenL = 0.56f + sin(t * 1.3f) * 0.02f; po.armLenR = 0.56f + cos(t * 1.3f) * 0.02f
                    po.walk = t * 3f; po.walkAmt = 0.35f
                    po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
                    po.pivotY = renderer.hangReach(p.look, po)
                    po.squash = po.squash * 0.5f - 0.1f
                    po.eyes = Eyes.OPEN; po.mouth = Mouth.CAT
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
                    po.walk = t * 2f; po.walkAmt = if (p.iconId != null) 0.25f else 0f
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
                val tt = (p.modeT / p.jDur).coerceIn(0f, 1f)
                po.armL = 140f; po.armR = 140f
                po.squash = p.squash - 0.15f * sin(tt * PI.toFloat())
                po.tilt = p.spin * p.facing
                po.pivotY = bodyH(p) / p.size * 0.5f
                po.eyes = Eyes.HAPPY; po.mouth = Mouth.BIG
                holdable = false
            }
            Mode.FALL -> {
                po.armL = 120f + sin(t * 18f) * 40f; po.armR = 120f + cos(t * 18f) * 40f
                po.walk = t * 16f; po.walkAmt = 1f
                po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN
                po.tilt = p.spin
                po.pivotY = bodyH(p) / p.size * 0.5f
                holdable = false
            }
            Mode.DRAG -> {
                po.armL = 15f + sin(t * 9f) * 15f; po.armR = 15f + cos(t * 9f) * 15f
                po.walk = t * 14f; po.walkAmt = 0.9f
                po.tilt = -Math.toDegrees(p.swing.toDouble()).toFloat()
                po.pivotY = bodyH(p) / p.size * 1.0f
                po.eyes = if (p.joy > 50f) Eyes.HAPPY else Eyes.WIDE
                po.mouth = if (p.joy > 50f) Mouth.BIG else Mouth.OPEN
                holdable = false
            }
            Mode.CLIMB -> {
                po.tilt = if (p.clingSide == 1) -90f else 90f
                po.walk = p.walkPhase; po.walkAmt = 1f
                po.armL = 160f + sin(p.walkPhase) * 20f; po.armR = 160f - sin(p.walkPhase) * 20f
                holdable = false
            }
            Mode.HIDDEN -> { holdable = false }
        }

        // ------ act layer ------
        val at = p.actT
        when (p.act) {
            Act.IDLE -> {}
            Act.SLEEP -> {
                po.eyes = Eyes.CLOSED; po.mouth = if (sin(t * 1.5f) > 0.6f) Mouth.OPEN else Mouth.SMILE
                po.squash += sin(t * 1.6f) * 0.04f; po.earDroop = 0.45f; po.blush = 0.5f
                if (p.perch != Perch.HANG) po.walkAmt = 0f
            }
            Act.EAT -> { po.eyes = Eyes.HAPPY; po.mouth = Mouth.NOM; po.blush = 1f }
            Act.DANCE -> {
                val beat = t * 2f * PI.toFloat() * 2f
                po.squash += sin(beat) * 0.08f
                if (p.perch != Perch.HANG) { po.tilt += sin(beat / 2f) * 9f; po.armL = 90f + sin(beat) * 70f; po.armR = 90f - sin(beat) * 70f }
                else po.walkAmt = 1f
                po.eyes = Eyes.HAPPY; po.mouth = Mouth.CAT
            }
            Act.WAVE -> {
                if (p.perch != Perch.HANG && p.mode == Mode.PERCH) po.armR = 150f + sin(at * 14f) * 22f
                else { po.armR = 120f + sin(at * 14f) * 30f; po.armLenR = 0.15f }
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.BIG
            }
            Act.CELEBRATE -> {
                if (p.perch != Perch.HANG) { po.armL = 165f; po.armR = 165f; po.lift = abs(sin(at * 9f)) * 0.15f }
                po.eyes = Eyes.STAR; po.mouth = Mouth.BIG
            }
            Act.TIRED -> {
                po.eyes = Eyes.TIRED; po.mouth = Mouth.FROWN; po.sweat = 1f; po.earDroop = 0.8f
                if (p.perch == Perch.HANG) { po.armR = 20f; po.armLenR = 0f; po.walkAmt = 0.08f }
            }
            Act.EXHAUSTED -> {
                po.eyes = if (sin(t * 0.8f) > 0f) Eyes.X else Eyes.TIRED; po.mouth = Mouth.WAVY; po.sweat = 1f; po.earDroop = 1f
                if (p.perch == Perch.HANG) { po.armR = 10f; po.armLenR = 0f; po.walkAmt = 0f; po.armLenL = 0.6f }
                else po.squash += 0.12f
            }
            Act.ALERT, Act.SURPRISED -> { po.eyes = Eyes.WIDE; po.mouth = Mouth.OPEN; if (p.perch != Perch.HANG && p.mode == Mode.PERCH) { po.armL = 120f; po.armR = 120f } }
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
            Act.POSE -> { po.eyes = Eyes.WINK; po.mouth = Mouth.TONGUE; if (p.perch != Perch.HANG) po.armR = 160f }
            Act.THINK -> { po.eyes = Eyes.OPEN; po.lookY = -1f; po.lookX = 0.6f; po.mouth = Mouth.FLAT }
            Act.STRETCH -> {
                val s = sin((at / 2f).coerceAtMost(1f) * PI.toFloat())
                if (p.perch != Perch.HANG) { po.armL = 175f; po.armR = 175f; po.armLenL = 0.1f * s; po.armLenR = 0.1f * s }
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
                if (p.perch != Perch.HANG) { po.armL = 140f + sin(at * 10f) * 25f; po.armR = 140f - sin(at * 10f) * 25f }
            }
            Act.STUFFED -> {
                // can't eat another bite: puffed cheeks, paws on the belly
                po.eyes = Eyes.TIRED; po.mouth = Mouth.WAVY; po.squash += 0.08f + sin(at * 2f) * 0.02f; po.blush = 1f
                if (p.perch != Perch.HANG) { po.armL = -40f; po.armR = -40f; po.armLenL = 0.05f; po.armLenR = 0.05f }
            }
            Act.SWAT -> {
                val swat = sin(at * 8f)
                val toward = world.cutout?.let { sign(it.centerX() - p.x) } ?: 1f
                po.facing = toward
                po.armR = 110f + swat * 50f; po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT; po.lookX = 1f; po.lookY = -1f
            }
            Act.PEEK -> {
                po.eyes = Eyes.SPARKLE; po.mouth = Mouth.CAT
                if (p.perch == Perch.CLING) po.lift = (sin(at * 2f) * 0.5f + 0.5f) * 0.18f
                else po.tilt += sin(at * 2.5f) * 8f
            }
            Act.READ -> { po.lookY = 0.8f; po.eyes = if (sin(at * 2f) > 0.97f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.SMILE }
            Act.SIP -> { po.eyes = if ((at % 3f) < 1f) Eyes.CLOSED else Eyes.OPEN; po.mouth = Mouth.SMILE; po.blush = 0.9f }
        }

        // hold props when we can, otherwise they show in a bubble (see draw)
        if (p.actProp != Prop.NONE && holdable && p.act != Act.IDLE) {
            po.prop = p.actProp; po.propIcon = p.actIcon; po.propText = p.actText; po.propTint = p.actTint
            po.holding = true
            if (p.act != Act.WAVE && p.act != Act.STRETCH && p.act != Act.POSE) {
                po.armL = -68f; po.armR = -68f; po.armLenL = 0.15f; po.armLenR = 0.15f
            }
        }
        po.alpha = 1f
    }

    // ------------------------------------------------------------------
    // Drawing
    // ------------------------------------------------------------------

    private fun bounds(p: Pet, out: RectF) {
        val s = p.size
        val w = max(halfW(p) * 1.1f, 18f * dp)
        val h = bodyH(p)
        when {
            p.mode == Mode.PERCH && p.perch == Perch.HANG -> out.set(p.x - w, p.y - renderer.hangReach(p.look, p.pose) * s - 4f * dp, p.x + w, p.y + 6f * dp)
            p.mode == Mode.PERCH && p.perch == Perch.CLING ->
                if (p.clingSide == 1) out.set(p.x - h * 1.25f, p.y - w, p.x, p.y + w) else out.set(p.x, p.y - w, p.x + h * 1.25f, p.y + w)
            else -> out.set(p.x - w, p.y - max(h * 1.3f, 36f * dp), p.x + w, p.y + 0.1f * s)
        }
    }

    fun draw(c: Canvas) {
        for (p in pets) {
            if (p.mode == Mode.HIDDEN || p.vis <= 0.01f) continue
            // fade + a touch of scale and settle: calm, like a widget easing in
            val pop = 0.9f + 0.1f * p.vis
            val s = p.size * pop
            if (s < 1f) continue
            val settle = if (p.mode == Mode.ENTER && p.perch != Perch.CLING) (1f - p.vis) * 5f * dp else 0f
            // shadow when standing on something
            if ((p.mode == Mode.PERCH || p.mode == Mode.WALK) && p.perch == Perch.SIT && p.y > world.statusBarH * 1.5f) {
                val sw = halfW(p) * 0.8f * pop
                tmpRect.set(p.x - sw, p.y - sw * 0.14f, p.x + sw, p.y + sw * 0.14f)
                shadow.alpha = (0x22 * p.vis).toInt()
                c.drawOval(tmpRect, shadow)
            }
            p.pose.alpha = p.vis
            renderer.draw(c, p.look, p.pose, p.x, p.y - settle, s, time)
            if (p.vis < 0.95f) continue
            // bubbles for things the character can't hold
            val needBubble = p.actProp != Prop.NONE && p.pose.prop == Prop.NONE && p.act != Act.IDLE
            val textBubble = p.actText != null && p.actProp == Prop.NONE
            if (needBubble || textBubble || (p.act == Act.DELIVER && p.actIcon != null && p.pose.prop == Prop.NONE)) {
                val b = bubble
                b.prop = if (needBubble) (if (p.actProp == Prop.PLUG) Prop.BATTERY else p.actProp) else Prop.NONE
                b.icon = p.actIcon; b.text = p.actText; b.tint = p.actTint
                b.life = p.actT; b.max = if (p.actDur > 0f) p.actDur else 3f
                val bs = max(20f * dp, p.size * 0.62f)
                val bx = (p.headX() + p.size * 0.55f * (if (p.x > world.width * 0.7f) -1f else 1f)).coerceIn(bs, world.width - bs)
                var by = p.headY() - bs * 0.35f
                if (p.perch == Perch.HANG && p.mode == Mode.PERCH) by = p.y + bs * 1.2f
                if (p.perch == Perch.NAP || (p.perch == Perch.SIT && p.y < world.statusBarH * 1.6f)) by = world.statusBarH + bs * 1.3f
                fx.drawBubble(c, b, bx, by, bs, time)
            }
        }
        fx.draw(c)
    }

    private val bubble = Bubble()

    companion object {
        val DEFAULT_FAVORITES = listOf(
            "com.instagram.android", "com.anthropic.claude", "com.facebook.katana", "com.whatsapp",
            "com.zhiliaoapp.musically", "com.google.android.youtube", "com.spotify.music", "com.google.android.gm",
            "com.snapchat.android", "com.openai.chatgpt", "com.twitter.android", "com.pinterest",
        )

        fun isNight(hour: Int) = hour >= 23 || hour < 6
    }
}
