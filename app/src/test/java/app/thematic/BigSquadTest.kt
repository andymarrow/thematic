package app.thematic

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import app.thematic.character.CharacterRenderer
import app.thematic.character.Gift
import app.thematic.character.Packs
import app.thematic.character.Pose
import app.thematic.character.Spot
import app.thematic.character.Wilds
import app.thematic.core.SquadSlot
import app.thematic.core.Store
import app.thematic.engine.Act
import app.thematic.engine.Anchor
import app.thematic.engine.AnchorKind
import app.thematic.engine.AtHome
import app.thematic.engine.Mode
import app.thematic.system.AnchorScanner
import app.thematic.system.Stage
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.hypot

/**
 * A full squad of six, the new creatures and their powers included, left on the home screen: how much
 * each frame costs, how often the touch windows move, and whether anyone moves unnaturally (racing,
 * jumping about, turning back and forth, changing their mind every second).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class BigSquadTest {
    private var stage: Stage? = null
    private var clock = 1_000_000_000L
    private val ctx get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val dir = File(System.getProperty("shots.dir") ?: "build/shots").also { it.mkdirs() }
    private val out = StringBuilder()
    private fun say(s: String) { out.appendLine(s); println(s) }

    @After fun tidy() {
        stage?.stop(); stage = null
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun home(stage: Stage) {
        val dp = stage.world.dp
        val sb = stage.profile.statusBarPx.toFloat()
        val w = stage.world.width
        val status = listOf(
            Anchor("sb:clock", AnchorKind.CLOCK, RectF(16 * dp, sb * 0.25f, 52 * dp, sb * 0.75f)),
            Anchor("sb:battery", AnchorKind.BATTERY, RectF(w - 40 * dp, sb * 0.3f, w - 18 * dp, sb * 0.7f)),
            Anchor("sb:wifi", AnchorKind.WIFI, RectF(w - 80 * dp, sb * 0.3f, w - 64 * dp, sb * 0.7f)),
            Anchor("sb:signal", AnchorKind.SIGNAL, RectF(w - 60 * dp, sb * 0.3f, w - 46 * dp, sb * 0.7f)),
        )
        val icons = (0 until 16).map { i ->
            val x = 30 * dp + (i % 4) * 90 * dp; val y = 300 * dp + (i / 4) * 110 * dp
            Anchor("app:p$i:$i", AnchorKind.APP_ICON, RectF(x, y, x + 56 * dp, y + 56 * dp), "p$i", "App $i")
        }
        stage.onScan(AnchorScanner.Result(status, true, sb.toInt(), icons, null, true, "launcher"))
    }

    class Run(val name: String) {
        val stepNs = ArrayList<Long>(); val drawNs = ArrayList<Long>()
        var fast = 0; var fastInGift = 0; var maxSpeed = 0f
        var flips = 0; var modeChanges = 0; var trips = 0; var gifts = 0; var falls = 0
        var padMoves = 0L; var seconds = 0f; var people = 0
        var maxDt = 0f
        val why = HashMap<String, Int>()
        val flipWhy = HashMap<String, Int>()
        var stepBytes = 0L; var drawBytes = 0L; var frames = 0
        var quickTurns = 0
    }
    // the JVM's per-thread allocation counter (not in android.jar, so by reflection)
    private val mx: Any = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)!!
    private val allocM = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", java.lang.Long.TYPE)
    private fun alloc() = allocM.invoke(mx, Thread.currentThread().id) as Long

    private fun pct(xs: List<Long>, q: Double): Double = if (xs.isEmpty()) 0.0 else xs.sorted()[((xs.size - 1) * q).toInt()] / 1e6

    private fun scenario(name: String, slots: List<SquadSlot>, atHome: AtHome, seconds: Int): Run {
        Store.init(ctx)
        Store.update { it.copy(squad = slots, atHome = atHome, live = true, onboarded = true) }
        val s = Stage(ctx, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
        s.manualFrames = true
        stage = s
        s.start()
        home(s)
        val l = shadowOf(Looper.getMainLooper())
        val dp = s.world.dp
        val bmp = Bitmap.createBitmap(s.world.width.toInt() / 2, s.world.height.toInt() / 2, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val r = Run(name)
        val pets = s.engine.pets
        r.people = pets.size
        val lx = FloatArray(pets.size); val ly = FloatArray(pets.size); val lf = FloatArray(pets.size)
        val lm = pets.map { it.mode }.toTypedArray(); val lt = BooleanArray(pets.size); val la = pets.map { it.act }.toTypedArray()
        val turnedAt = FloatArray(pets.size) { -10f }
        var frame = 0
        val total = seconds * 60
        var lastT = s.engine.clock
        val pad0 = s.padMoves
        while (frame < total) {
            l.idleFor(Duration.ofMillis(16)); clock += 16_666_667L
            val st0 = s.engine.steps
            val a0 = alloc()
            val t0 = System.nanoTime()
            s.frameAt(clock)
            val t1 = System.nanoTime()
            val a1 = alloc()
            frame++
            if (s.engine.steps == st0) continue
            val dt = (s.engine.clock - lastT).toFloat(); lastT = s.engine.clock
            if (frame > 120) {
                r.stepNs += t1 - t0
                bmp.eraseColor(0)
                val sc = cv.save(); cv.scale(0.5f, 0.5f)
                val b0 = alloc()
                val d0 = System.nanoTime(); s.engine.draw(cv); r.drawNs += System.nanoTime() - d0
                r.drawBytes += alloc() - b0; r.stepBytes += a1 - a0; r.frames++
                cv.restoreToCount(sc)
                r.maxDt = maxOf(r.maxDt, dt)
            }
            pets.forEachIndexed { i, p ->
                val shown = p.mode != Mode.HIDDEN && p.vis > 0.5f
                if (frame > 120 && shown && dt > 0f) {
                    val v = hypot(p.x - lx[i], p.y - ly[i]) / dp / dt
                    if (v > r.maxSpeed && p.mode != Mode.DRAG) r.maxSpeed = v
                    if (v > 1500f) { if (p.act == Act.GIFT) r.fastInGift++ else r.fast++; val k = "${lm[i]}>${p.mode}/${p.act}/${if (p.travel) "trip" else "-"}"; r.why[k] = (r.why[k] ?: 0) + 1 }
                    if (p.facing != lf[i]) {
                        r.flips++; val k = "${p.mode}/${p.act}"; r.flipWhy[k] = (r.flipWhy[k] ?: 0) + 1
                        // turning straight back round: shuttling between two spots, the "going crazy" look
                        val t = frame / 60f
                        if (t - turnedAt[i] < 0.6f && p.mode != Mode.DRAG) r.quickTurns++
                        turnedAt[i] = t
                    }
                    if (p.mode != lm[i]) { r.modeChanges++; if (p.mode == Mode.FALL) r.falls++ }
                    if (p.travel && !lt[i]) r.trips++
                    if (p.act == Act.GIFT && la[i] != Act.GIFT) r.gifts++
                }
                lx[i] = p.x; ly[i] = p.y; lf[i] = p.facing; lm[i] = p.mode; lt[i] = p.travel; la[i] = p.act
            }
        }
        r.padMoves = s.padMoves - pad0
        r.seconds = seconds - 2f
        s.stop(); stage = null
        l.idle()
        return r
    }

    private fun report(r: Run) {
        val m = r.seconds / 60f
        say(
            "%-14s n=%d  step p50 %.2f p95 %.2f max %.1f ms | draw p50 %.2f p95 %.2f max %.1f ms | pads %.1f/s | fast %d (+%d in powers) max %.0f dp/s | turns %.0f/min trips %.0f/min powers %.0f/min modes %.0f/min falls %d | maxDt %.3f".format(
                r.name, r.people, pct(r.stepNs, .5), pct(r.stepNs, .95), pct(r.stepNs, 1.0),
                pct(r.drawNs, .5), pct(r.drawNs, .95), pct(r.drawNs, 1.0), r.padMoves / r.seconds,
                r.fast, r.fastInGift, r.maxSpeed, r.flips / m, r.trips / m, r.gifts / m, r.modeChanges / m, r.falls, r.maxDt,
            ),
        )
        say("    quick turns: ${r.quickTurns}")
        say("    alloc per frame: step %.1f KB, draw %.1f KB".format(r.stepBytes / 1024f / maxOf(1, r.frames), r.drawBytes / 1024f / maxOf(1, r.frames)))
        if (r.flipWhy.isNotEmpty()) say("    turns: " + r.flipWhy.entries.sortedByDescending { it.value }.take(6).joinToString { "${it.key} ${it.value}" })
        if (r.why.isNotEmpty()) say("    fast: " + r.why.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
    }

    @Test
    fun aFullSquadStaysSmoothAndCalm() {
        val wilds = Wilds.all.map { it.id }
        val runs = ArrayList<Run>()
        // the squad most people had before: one pack in its own spots
        val pack = Packs.all.first { it.id == "midnight" }
        runs += scenario("pack of 4", pack.members.map { SquadSlot(it.id, it.spot) }, AtHome.SPOTS, 45)
        // then six new creatures at a time, every power in turn, roaming the home screen (what "Add to squad" does)
        // (three groups of six cover fliers, climbers, the biggest and the busiest powers)
        val groups = wilds.chunked(6)
        for ((g, ids) in groups.withIndex()) {
            if (g !in setOf(0, 3, 7)) continue
            runs += scenario("wild group $g", ids.map { SquadSlot(it, Spot.ROAM) }, AtHome.SPOTS, 60)
        }
        // and a mix, in free roam
        val mix = pack.members.take(3).map { SquadSlot(it.id, it.spot) } + wilds.shuffled(java.util.Random(4)).take(3).map { SquadSlot(it, Spot.ROAM) }
        runs += scenario("mix free roam", mix, AtHome.FREE, 45)
        say("")
        runs.forEach { report(it) }
        File(dir, "big-squad.txt").writeText(out.toString())
        // calm enough to watch and cheap enough to run: what a phone showed as "everyone going crazy"
        for (r in runs) {
            val m = r.seconds / 60f
            assertTrue("${r.name}: ${r.fast} moves too fast to follow", r.fast <= 12)
            assertTrue("${r.name}: turned straight back round ${r.quickTurns} times", r.quickTurns <= 12)
            assertTrue("${r.name}: turning round %.0f times a minute each".format(r.flips / m / r.people), r.flips / m / r.people <= 15f)
            assertTrue("${r.name}: the little windows moved %.1f times a second".format(r.padMoves / r.seconds), r.padMoves / r.seconds <= 30f)
            val kb = (r.stepBytes + r.drawBytes) / 1024f / maxOf(1, r.frames)
            assertTrue("${r.name}: %.0f KB of garbage a frame".format(kb), kb <= 64f)
        }
    }

    /** How long each creature takes to draw, next to the pack characters (software canvas: relative numbers). */
    @Test
    fun drawCostOfEveryCreature() {
        val r = CharacterRenderer()
        val bmp = Bitmap.createBitmap(220, 220, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val pose = Pose()
        val packs = Packs.all.flatMap { it.members }
        val wild = Wilds.all.mapNotNull { Wilds.member(it.id) }
        val all = packs + wild
        repeat(2) { for ((i, m) in all.withIndex()) repeat(30) { k -> r.draw(c, m.look, pose, 110f, 190f, 90f, (i + k) * 0.016f) } }
        fun cost(m: app.thematic.character.Member): Double {
            val n = 200
            val t0 = System.nanoTime()
            for (i in 0 until n) { pose.reset(); r.draw(c, m.look, pose, 110f, 190f, 90f, i * 0.016f) }
            return (System.nanoTime() - t0) / 1e6 / n
        }
        val pk = packs.map { it.id to cost(it) }
        val wd = wild.map { (it.id + " " + (it.look.breed?.gift ?: Gift.NONE)) to cost(it) }
        say("packs: average %.3f ms, worst %s".format(pk.map { it.second }.average(), pk.maxByOrNull { it.second }))
        say("creatures: average %.3f ms".format(wd.map { it.second }.average()))
        wd.sortedByDescending { it.second }.forEach { say("  %.3f  %s".format(it.second, it.first)) }
        File(dir, "creature-cost.txt").writeText(out.toString())
    }

    /** With the app open the squad is hidden: the overlay must go quiet, not keep stepping and drawing on the app's thread. */
    @Test
    fun quietWhileTheAppIsOpen() {
        val wilds = Wilds.all.map { it.id }
        val problems = ArrayList<String>()
        for ((g, ids) in wilds.chunked(6).withIndex()) {
            if (g !in setOf(0, 3, 7)) continue
            Store.init(ctx)
            Store.appInFront.value = false
            Store.update { it.copy(squad = ids.map { id -> SquadSlot(id, Spot.ROAM) }, atHome = AtHome.SPOTS, live = true, onboarded = true) }
            val s = Stage(ctx, WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY, null)
            s.manualFrames = true; stage = s
            s.start(); home(s)
            val l = shadowOf(Looper.getMainLooper())
            fun run(sec: Int): Pair<Long, Int> {
                val st0 = s.engine.steps; var awake = 0
                repeat(sec * 60) { l.idleFor(Duration.ofMillis(16)); clock += 16_666_667L; s.frameAt(clock); if (!s.engine.isDormant()) awake++ }
                return (s.engine.steps - st0) to awake
            }
            run(40)
            Store.appInFront.value = true
            l.idle()
            val (steps, awake) = run(60)
            val who = s.engine.pets.filter { it.mode != Mode.HIDDEN }.joinToString { "${it.member.name}/${it.mode}/${it.act}" }
            say("group $g in app: steps/s %.1f, awake frames %d of %d, fx=%s, still out: %s, layer off: %s".format(steps / 60f, awake, 60 * 60, s.engine.fx.active, who, s.layerOff))
            if (steps / 60f > 6f) problems += "group $g keeps stepping (%.1f a second)".format(steps / 60f)
            if (who.isNotEmpty()) problems += "group $g still out in the app: $who"
            if (!s.layerOff) problems += "group $g: the overlay layer is still on screen over the app"
            Store.appInFront.value = false
            s.stop(); stage = null; l.idle()
        }
        File(dir, "quiet-in-app.txt").writeText(out.toString())
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
