package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.Act
import app.thematic.engine.AtHome
import app.thematic.engine.Engine
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import app.thematic.engine.World
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * The v0.4 motion work, frame by frame: hanging grips, bouncing falls, the trip home, layout-aware seats
 * in the status bar (an Oppo-style top-left camera), stretchy pulls and balloon floats. Writes onion-skin
 * strips to the screenshots folder and checks the physics actually does what it says.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class MotionTest {
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val dt = 1f / 60f

    /** An Oppo-ish layout: punch hole top-left, clock right next to it, notification icons after the clock. */
    private fun world(): World = World().apply {
        width = 1080f; height = 2400f; dp = 2.75f; statusBarH = 96f; navBarH = 60f
        cutout = RectF(46f, 22f, 104f, 80f)
        statusAnchors = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(124f, 28f, 236f, 74f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(820f, 32f, 866f, 70f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(876f, 32f, 920f, 70f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(936f, 34f, 1018f, 68f)),
        )
        statusExtras = listOf(RectF(250f, 34f, 284f, 68f), RectF(292f, 34f, 326f, 68f), RectF(334f, 34f, 368f, 68f))
        val pk = listOf("com.instagram.android", "com.facebook.katana", "com.anthropic.claude", "com.google.android.gm",
            "com.whatsapp", "com.spotify.music", "com.google.android.youtube", "com.zhiliaoapp.musically",
            "com.android.chrome", "com.google.android.apps.maps", "com.android.camera", "com.android.settings")
        appIcons = pk.mapIndexed { i, p ->
            val col = i % 4; val row = i / 4
            val x = 95f + col * 250f; val y = 1300f + row * 310f
            Anchor("app:$p", AnchorKind.APP_ICON, RectF(x, y, x + 150f, y + 150f), p, p.substringAfterLast('.'))
        }
        onHomeScreen = true
    }

    private val noIcons = object : Engine.AppInfoSource {
        override fun icon(pkg: String): Bitmap? = null
        override fun label(pkg: String): String? = pkg
    }

    private val ink = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun phone(c: Canvas, w: World) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, w.height, 0xFF2D4A3E.toInt(), 0xFF6F9C7E.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.width, w.height, p)
        p.shader = null
        p.color = 0xFFFFFFFF.toInt(); p.textSize = 46f; p.isFakeBoldText = true
        c.drawText("7:59", 128f, 68f, p)
        p.color = 0xFF000000.toInt(); w.cutout?.let { c.drawOval(it, p) }
        p.color = 0xFFFFFFFF.toInt()
        for (r in w.statusExtras) c.drawRoundRect(RectF(r.left + 4f, r.top + 4f, r.right - 4f, r.bottom - 4f), 6f, 6f, p)
        for (a in w.statusAnchors) {
            if (a.kind == AnchorKind.CLOCK) continue
            p.style = if (a.kind == AnchorKind.BATTERY) Paint.Style.STROKE else Paint.Style.FILL
            p.strokeWidth = 4f
            c.drawRoundRect(a.rect, 8f, 8f, p)
        }
        p.style = Paint.Style.FILL
        val cols = listOf(0xFFE1306C, 0xFF1877F2, 0xFFD97757, 0xFFEA4335, 0xFF25D366, 0xFF1DB954, 0xFFFF0033, 0xFF111111, 0xFF4285F4, 0xFF34A853, 0xFF888888, 0xFF5F6368)
        for ((i, a) in w.appIcons.withIndex()) {
            p.color = cols[i % cols.size].toInt()
            c.drawRoundRect(a.rect, 48f, 48f, p)
        }
        // the status bar's bottom edge, faintly, so holds read
        ink.color = 0x22FFFFFF; c.drawRect(0f, 0f, w.width, w.statusBarH, ink)
    }

    private fun save(name: String, bmp: Bitmap, scale: Float = 0.5f) {
        val out = if (scale == 1f) bmp else Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
        FileOutputStream(File(dir, "$name.png")).use { out.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun crop(src: Bitmap, r: Rect, zoom: Float): Bitmap {
        // may reach past the screen: the outside reads as the phone's dark frame
        val b = Bitmap.createBitmap(r.width(), r.height(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(0xFF15181C.toInt())
        c.drawBitmap(src, -r.left.toFloat(), -r.top.toFloat(), null)
        return Bitmap.createScaledBitmap(b, (r.width() * zoom).toInt(), (r.height() * zoom).toInt(), true)
    }

    private fun frame(e: Engine): Bitmap {
        val w = e.world
        val bmp = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        phone(c, w)
        e.draw(c)
        return bmp
    }

    /** Onion skin: the phone once, then the pet at several moments (older ones fainter). */
    private class Onion(val w: World, phone: (Canvas) -> Unit) {
        val bmp: Bitmap = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        private val layer = Bitmap.createBitmap(w.width.toInt(), w.height.toInt(), Bitmap.Config.ARGB_8888)
        private val lc = Canvas(layer)
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
        init { phone(c) }
        fun add(e: Engine, p: Pet, alpha: Int) {
            lc.drawColor(0, PorterDuff.Mode.CLEAR)
            e.drawPet(lc, p)
            paint.alpha = alpha
            c.drawBitmap(layer, 0f, 0f, paint)
        }
    }

    private fun engine(w: World, vararg slots: Pair<String, Spot>): Engine {
        val e = Engine(w, noIcons)
        e.setSquad(slots.map { (id, spot) -> Packs.member(id)!! to spot })
        repeat(90) { e.step(dt) }
        return e
    }

    @Test
    fun hangingGrip() {
        val w = world()
        val all = Packs.all.flatMap { it.members }.distinctBy { it.look.species }.take(6)
        // one at a time on the battery, close up: both paws on the icon's lower edge
        val strip = Bitmap.createBitmap(6 * 300, 330, Bitmap.Config.ARGB_8888)
        val sc = Canvas(strip)
        for ((i, m) in all.withIndex()) {
            val e = Engine(w, noIcons)
            e.setSquad(listOf(m to Spot.BATTERY))
            repeat(120) { e.step(dt) }
            val p = e.pets[0]
            assertTrue("${m.name} hangs", p.mode == Mode.PERCH && p.pawL.on && p.pawR.on)
            // paws on the same hold line, close together
            assertTrue("paws level", abs(p.pawL.y - p.pawR.y) < 2f)
            assertTrue("paws on the battery", p.pawL.y in 60f..72f)
            val f = frame(e)
            sc.drawBitmap(crop(f, Rect(870, 0, 1080, 230), 1.43f), i * 300f, 0f, null)
        }
        save("motion-1-hang", strip, 1f)
        // a swing (tilted phone) at 3 moments
        val e = engine(w, "midnight.mochi" to Spot.BATTERY)
        val on = Onion(w) { phone(it, w) }
        for (k in 0 until 4) {
            e.setGravity(if (k % 2 == 0) 0.5f else -0.5f, 0.86f)
            repeat(25) { e.step(dt) }
            on.add(e, e.pets[0], 90 + k * 50)
        }
        save("motion-2-swing", crop(on.bmp, Rect(760, 0, 1080, 260), 1.6f), 1f)
    }

    @Test
    fun layoutAware() {
        val w = world()
        val e = engine(w, "spooky.boo" to Spot.CAMERA, "bears.cocoa" to Spot.CLOCK, "midnight.tofu" to Spot.NOTIFICATIONS, "midnight.mochi" to Spot.BATTERY)
        repeat(60) { e.step(dt) }
        val f = frame(e)
        save("motion-3-layout", crop(f, Rect(0, 0, 1080, 300), 1f), 1f)
        // nobody covers the clock, the camera or a notification icon
        val clock = w.statusAnchors.first { it.kind == AnchorKind.CLOCK }.rect
        for (p in e.pets) {
            val b = RectF().also { e.bodyBox(p, it) }
            if (p.homeSurf == Surf.STRIP) {
                assertTrue("${p.member.name} off the clock", !RectF.intersects(b, clock))
                for (x in w.statusExtras) assertTrue("${p.member.name} off notif icons", !RectF.intersects(b, x))
                assertTrue("${p.member.name} off the camera", !RectF.intersects(b, w.cutout!!))
            }
        }
        val cam = e.pets.first { it.spot == Spot.CAMERA }
        assertTrue("camera buddy hangs below the hole", cam.y > w.statusBarH && abs(cam.x - w.cutout!!.centerX()) < 40f)
    }

    @Test
    fun fallAndTripHome() {
        val w = world()
        val e = engine(w, "bears.bamboo" to Spot.BATTERY)
        val p = e.pets[0]
        // pick it up from the battery, carry it over the icons and let go
        e.pickUp(p, p.x, p.y - 30f)
        for (i in 0 until 30) { e.dragTo(p, 960f - i * 14f, 300f + i * 30f); e.step(dt) }
        e.release(p, -300f, 200f)
        val on = Onion(w) { phone(it, w) }
        var bounced = 0
        var lastVy = 0f
        var landed = -1
        for (i in 0 until 400) {
            e.step(dt)
            if (p.mode == Mode.FALL && lastVy > 200f && p.vy < -50f) bounced++
            lastVy = p.vy
            if (i % 6 == 0 && p.mode == Mode.FALL) on.add(e, p, 70 + (i % 30) * 4)
            if (p.mode != Mode.FALL && landed < 0) { landed = i; on.add(e, p, 255) }
        }
        save("motion-4-fall", on.bmp, 0.5f)
        assertTrue("bounced off something ($bounced)", bounced >= 1)
        assertTrue("came to rest", landed > 0)
        // the way back: walk, climb, shimmy - no flying
        val trip = Onion(w) { phone(it, w) }
        val modes = HashSet<Mode>()
        // a film strip: close-ups each time the mode changes, plus every ~0.5 s while climbing
        val film = Bitmap.createBitmap(12 * 240, 280, Bitmap.Config.ARGB_8888)
        val fc = Canvas(film)
        var shots = 0
        var lastMode: Mode? = null
        var lastShot = -100
        for (i in 0 until 60 * 25) {
            e.step(dt)
            modes += p.mode
            val busy = p.mode in setOf(Mode.SHIMMY, Mode.MANTLE) || (p.mode == Mode.CLIMB && p.y < 600f) || (p.mode == Mode.PERCH && p.stance == app.thematic.engine.Perch.HANG)
            if (shots < 12 && (p.mode != lastMode || (busy && i - lastShot > 18))) {
                lastMode = p.mode; lastShot = i
                val f = frame(e)
                val cx = p.x.toInt()
                val cy = (p.y - 40f).toInt()
                fc.drawBitmap(crop(f, Rect(cx - 120, cy - 140, cx + 120, cy + 140), 1f), shots * 240f, 0f, null)
                ink.color = 0xFFFFFFFF.toInt(); ink.textSize = 22f
                fc.drawText(p.mode.name.lowercase(), shots * 240f + 8f, 270f, ink)
                shots++
            }
            if (i % 14 == 0) trip.add(e, p, 150)
            if (!p.travel && p.mode == Mode.PERCH && abs(p.x - p.homeX) < 4f && abs(p.y - p.homeY) < 4f && i > 60) break
        }
        trip.add(e, p, 255)
        save("motion-5-trip", trip.bmp, 0.5f)
        save("motion-5b-film", film, 1f)
        assertTrue("climbed or leapt up (modes=$modes)", Mode.CLIMB in modes || Mode.JUMP in modes || Mode.FLOAT in modes)
        assertTrue("back home", abs(p.x - p.homeX) < 6f && abs(p.y - p.homeY) < 6f)
    }

    @Test
    fun pullAndFloat() {
        val w = world()
        val e = engine(w, "midnight.mochi" to Spot.BATTERY)
        val p = e.pets[0]
        // pull a hanging buddy down: arms stretch from the battery
        e.pickUp(p, p.x, p.y - 20f)
        val on = Onion(w) { phone(it, w) }
        for (i in 0 until 24) { e.dragTo(p, p.homeX - i * 2f, p.homeY - 20f + i * 4f); e.step(dt); if (i % 8 == 7) on.add(e, p, 120 + i * 5) }
        assertTrue("still holding on", p.pull)
        save("motion-6-pull", crop(on.bmp, Rect(700, 0, 1080, 420), 1.2f), 1f)
        for (i in 0 until 40) { e.dragTo(p, p.homeX - 60f, p.homeY + 100f + i * 12f); e.step(dt) }
        assertTrue("let go when stretched too far", !p.pull)
        e.release(p, 0f, 0f)
        // a balloon trip
        val e2 = engine(w, "bakery.puff" to Spot.BATTERY)
        val q = e2.pets[0]
        e2.config = e2.config.copy(atHome = AtHome.FREE)
        e2.fall(q, 0f, 0f)
        repeat(240) { e2.step(dt) }
        // force a float from the floor (as if no route)
        val f = e2.javaClass.getDeclaredMethod("startFloat", Pet::class.java).apply { isAccessible = true }
        q.travel = true
        f.invoke(e2, q)
        val fl = Onion(w) { phone(it, w) }
        for (i in 0 until 60 * 8) {
            e2.step(dt)
            if (i % 30 == 0) fl.add(e2, q, 150)
            if (q.mode != Mode.FLOAT && i > 30) break
        }
        fl.add(e2, q, 255)
        save("motion-7-float", fl.bmp, 0.5f)
    }

    @Test
    fun climbCloseUp() {
        val w = world()
        val e = engine(w, "bears.bamboo" to Spot.BATTERY)
        val p = e.pets[0]
        e.fall(p, 0f, 0f)
        p.x = 900f; p.y = 1500f
        var n = 0
        val sheet = Bitmap.createBitmap(4 * 360, 420, Bitmap.Config.ARGB_8888)
        val sc = Canvas(sheet)
        for (i in 0 until 900) {
            e.step(dt)
            if (p.mode == Mode.CLIMB && i % 7 == 0 && n < 4) {
                val f = frame(e)
                sc.drawBitmap(crop(f, Rect(p.x.toInt() - 120, p.y.toInt() - 230, p.x.toInt() + 120, p.y.toInt() + 50), 1.5f), n * 360f, 0f, null)
                n++
            }
        }
        save("motion-5c-climb", sheet, 1f)
        assertTrue("climbed", n == 4)
    }
    /**
     * Real animals: carried (front paws hang loose), thrown (legs out, feet under them, no spinning),
     * and the way home walking straight up the screen's edge with the face upright. Film strips of each.
     */
    @Test
    fun animalMoves() {
        for (id in listOf("chillclub.ember", "catcafe.biscuit")) {
            val w = world()
            val e = engine(w, id to Spot.SIGNAL)
            val p = e.pets[0]
            val cols = 10
            val film = Bitmap.createBitmap(cols * 240, 3 * 300, Bitmap.Config.ARGB_8888)
            val fc = Canvas(film)
            fc.drawColor(0xFF15181C.toInt())
            fun shot(row: Int, col: Int, label: String) {
                val f = frame(e)
                val cx = p.x.toInt(); val cy = (p.y - 50f).toInt()
                fc.drawBitmap(crop(f, Rect(cx - 120, cy - 140, cx + 120, cy + 140), 1f), col * 240f, row * 300f, null)
                ink.color = 0xFFFFFFFF.toInt(); ink.textSize = 20f
                fc.drawText(label, col * 240f + 8f, row * 300f + 292f, ink)
            }
            // carried across the screen
            e.pickUp(p, p.x, p.y - 30f)
            var col = 0
            for (i in 0 until 50) {
                e.dragTo(p, 900f - i * 10f, 300f + i * 22f); e.step(dt)
                if (i % 5 == 4 && col < cols) shot(0, col++, "carried")
            }
            // thrown: it should land on its feet
            e.release(p, -500f, -300f)
            col = 0
            var maxTilt = 0f
            for (i in 0 until 240) {
                e.step(dt)
                if (p.mode == Mode.FALL) maxTilt = maxOf(maxTilt, abs(p.pose.tilt))
                if (i % 5 == 0 && col < cols && p.mode == Mode.FALL) shot(1, col++, "falling")
            }
            // home again: walk, then straight up the edge
            col = 0
            var climbed = 0
            var hung = 0
            var lastShot = -100
            for (i in 0 until 60 * 25) {
                e.step(dt)
                if (p.mode == Mode.CLIMB) {
                    climbed++
                    if (p.pose.gripL || p.pose.gripR || p.pose.walkAmt <= 0.5f) hung++
                    if (i - lastShot > 8 && col < cols) { lastShot = i; shot(2, col++, "climb") }
                }
                if (!p.travel && p.mode == Mode.PERCH && abs(p.x - p.homeX) < 4f && abs(p.y - p.homeY) < 4f && i > 60) break
            }
            save("motion-8-${id.substringAfter('.')}", film, 1f)
            assertTrue("$id never spins upside down in the air ($maxTilt)", maxTilt <= 30f)
            assertTrue("$id climbed", climbed > 0)
            assertTrue("$id walks up the wall, not hanging off it ($hung of $climbed)", hung == 0)
        }
    }

    /**
     * Gifts on the phone: a winged cat floats down when dropped and flies home instead of climbing,
     * hovers when it shows off; the storm samoyed calls one bolt beside it; the starry cat blinks.
     */
    @Test
    fun giftMoves() {
        app.thematic.character.Wilds.variant = { 1 to false }
        try {
            val cols = 10
            val film = Bitmap.createBitmap(cols * 240, 5 * 300, Bitmap.Config.ARGB_8888)
            val fc = Canvas(film)
            fc.drawColor(0xFF15181C.toInt())
            fun shot(e: Engine, p: app.thematic.engine.Pet, row: Int, col: Int, label: String, dy: Float = 50f) {
                val f = frame(e)
                val cx = p.x.toInt(); val cy = (p.y - dy).toInt()
                fc.drawBitmap(crop(f, Rect(cx - 120, cy - 140, cx + 120, cy + 140), 1f), col * 240f, row * 300f, null)
                ink.color = 0xFFFFFFFF.toInt(); ink.textSize = 20f
                fc.drawText(label, col * 240f + 8f, row * 300f + 292f, ink)
            }
            // ---- Skye: dropped, floats down; flies home
            val w = world()
            val e = engine(w, "wild.skye" to Spot.SIGNAL)
            val p = e.pets[0]
            e.pickUp(p, p.x, p.y - 30f)
            for (i in 0 until 30) { e.dragTo(p, 900f - i * 12f, 300f + i * 30f); e.step(dt) }
            e.release(p, -200f, -100f)
            var col = 0
            var fallFrames = 0
            for (i in 0 until 300) {
                e.step(dt)
                if (p.mode == Mode.FALL) { fallFrames++; if (i % 6 == 0 && col < cols) shot(e, p, 0, col++, "floats down") }
                if (p.mode != Mode.FALL && i > 20) break
            }
            col = 0
            var flew = 0; var climbed = 0; var last = -100
            for (i in 0 until 60 * 20) {
                e.step(dt)
                if (p.mode == Mode.FLOAT) { flew++; if (i - last > 6 && col < cols) { last = i; shot(e, p, 1, col++, "flies home") } }
                if (p.mode == Mode.CLIMB) climbed++
                if (!p.travel && p.mode == Mode.PERCH && abs(p.x - p.homeX) < 4f && abs(p.y - p.homeY) < 4f && i > 60) break
            }
            // ---- Skye on the clock: a hover
            val e2 = engine(world(), "wild.skye" to Spot.CLOCK)
            val p2 = e2.pets[0]
            e2.perform(p2, Act.GIFT, 3.4f)
            col = 0
            for (i in 0 until 200) { e2.step(dt); if (i % 20 == 0 && col < cols) shot(e2, p2, 2, col++, "hover", 70f) }
            // ---- Nimbus: thunder
            val e3 = engine(world(), "wild.nimbus" to Spot.CLOCK)
            val p3 = e3.pets[0]
            e3.perform(p3, Act.GIFT, 3.4f)
            col = 0
            for (i in 0 until 204) { e3.step(dt); if (i % 20 == 0 && col < cols) shot(e3, p3, 3, col++, "thunder", 80f) }
            // ---- Nyx: blink
            val e4 = engine(world(), "wild.nyx" to Spot.CLOCK)
            val p4 = e4.pets[0]
            e4.perform(p4, Act.GIFT, 2.6f)
            col = 0
            for (i in 0 until 160) { e4.step(dt); if (i % 16 == 0 && col < cols) shot(e4, p4, 4, col++, "blink") }
            save("motion-9-gifts", film, 1f)
            assertTrue("Skye floated down slowly ($fallFrames frames)", fallFrames > 20)
            assertTrue("Skye flew home ($flew frames)", flew > 10)
            assertTrue("Skye never climbed ($climbed)", climbed == 0)
        } finally {
            app.thematic.character.Wilds.variant = { null }
        }
    }

    @Test
    fun powersFilm2() {
        filmPowers("motion-11-powers", listOf(
            Triple(app.thematic.character.Gift.CLOVER, "wild.toffee", 2.8f), Triple(app.thematic.character.Gift.FIREFLIES, "wild.hazel", 3.8f),
            Triple(app.thematic.character.Gift.CHARM, "wild.button", 2.6f), Triple(app.thematic.character.Gift.STRETCH, "wild.pretzel", 2.6f),
            Triple(app.thematic.character.Gift.FLOAT, "wild.domino", 3.4f), Triple(app.thematic.character.Gift.STONE, "wild.smudge", 3.2f),
            Triple(app.thematic.character.Gift.STARFALL, "wild.clem", 3f), Triple(app.thematic.character.Gift.SHAPESHIFT, "wild.inky", 3.2f),
            Triple(app.thematic.character.Gift.SHAPESHIFT, "wild.acorn", 3.2f), Triple(app.thematic.character.Gift.GLOW, "wild.otis", 3.6f),
        ))
    }

    @Test
    fun powersFilm() {
        filmPowers("motion-10-powers", listOf(
            Triple(app.thematic.character.Gift.VANISH, "wild.smudge", 4.4f), Triple(app.thematic.character.Gift.TELEPORT, "wild.toffee", 3.8f), Triple(app.thematic.character.Gift.GIANT, "wild.button", 3.6f),
            Triple(app.thematic.character.Gift.TINY, "wild.hazel", 3.6f), Triple(app.thematic.character.Gift.SHIELD, "wild.clem", 3.2f), Triple(app.thematic.character.Gift.ZOOM, "wild.otis", 2.4f),
            Triple(app.thematic.character.Gift.COPIES, "wild.inky", 3.6f), Triple(app.thematic.character.Gift.QUAKE, "wild.acorn", 2.4f), Triple(app.thematic.character.Gift.HEAL, "wild.posy", 3f),
            Triple(app.thematic.character.Gift.LIFT, "wild.domino", 3.8f), Triple(app.thematic.character.Gift.ECHO, "wild.pretzel", 2.2f), Triple(app.thematic.character.Gift.STILL, "wild.wisp", 3.4f),
        ))
    }

    private fun filmPowers(name: String, rows: List<Triple<app.thematic.character.Gift, String, Float>>) {
        app.thematic.character.Wilds.variant = { 1 to false }
        try {
            // one creature per power, each on the clock, filmed through the whole gift
            val cols = 9
            val cw = 300; val ch = 300
            val film = Bitmap.createBitmap(cols * cw, rows.size * ch, Bitmap.Config.ARGB_8888)
            val fc = Canvas(film)
            fc.drawColor(0xFF15181C.toInt())
            for ((r, row) in rows.withIndex()) {
                val (g, id, dur) = row
                val base = Packs.member(id)!!
                val m = base.copy(look = base.look.copy(breed = base.look.breed!!.copy(gift = g)))
                val w = world()
                val e = Engine(w, noIcons)
                e.setSquad(listOf(m to Spot.CLOCK, Packs.member("wild.clem")!! to Spot.BATTERY))
                repeat(90) { e.step(dt) }
                val p = e.pets[0]
                e.perform(p, Act.GIFT, dur)
                val frames = (dur / dt).toInt()
                var col = 0
                val wide = g == app.thematic.character.Gift.TELEPORT || g == app.thematic.character.Gift.ZOOM
                for (i in 0..frames) {
                    e.step(dt)
                    // wide ones (they travel): three frames, each three cells wide
                    val every = if (wide) frames / 3 else frames / (cols - 1)
                    if (i % every == 0 && (i > 0 || !wide) && col < cols) {
                        val f = frame(e)
                        val span = if (wide) 3 else 1
                        val cx = if (wide) (p.x + p.teleDx * 0.5f + (if (g == app.thematic.character.Gift.ZOOM) (if (p.x < w.width / 2) 1f else -1f) * 0f else 0f)).toInt() else p.x.toInt()
                        val cy = (p.y - 40f).toInt()
                        val half = cw * span / 2
                        val crop = crop(f, Rect(cx - half, cy - 150, cx + half, cy + 150), 1f)
                        fc.drawBitmap(crop, col * cw.toFloat(), r * ch.toFloat(), null)
                        ink.color = 0xFFFFFFFF.toInt(); ink.textSize = 18f
                        fc.drawText(g.word + " " + (i * dt).let { "%.1f".format(it) }, col * cw + 8f, r * ch + 292f, ink)
                        col += span
                    }
                }
                repeat((0.5f / dt).toInt()) { e.step(dt) }
                assertTrue("${g.word} finished (${p.act} ${p.actT}/${p.actDur})", p.act != Act.GIFT)
                assertTrue("${g.word} back to normal", p.giftScale == 1f && p.giftDx == 0f && p.giftDy == 0f && p.giftSX == 1f && p.frozenAt < 0f && p.pose.shape == 0 && p.pose.stone == 0f && p.copies == 0f && !e.pets[1].still)
            }
            save(name, film, 1f)
        } finally {
            app.thematic.character.Wilds.variant = { null }
        }
    }
}
