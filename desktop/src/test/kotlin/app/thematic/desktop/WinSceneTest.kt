package app.thematic.desktop

import android.graphics.Canvas
import app.thematic.character.Member
import app.thematic.character.Packs
import app.thematic.character.Spot
import app.thematic.engine.Mode
import app.thematic.engine.Surf
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Font
import org.jetbrains.skia.Paint
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A pretend Windows 11 laptop at 150%: 1280x720 points, the taskbar along the bottom (48 points) with its buttons in
 * the middle, and the tray on the right: Wi-Fi, battery, then the clock (time over date), a couple of windows.
 */
object FakeWin {
    val screen = Box(0f, 0f, 1280f, 720f)
    const val BAR = 48f
    val taskbar = Box(0f, 720f - BAR, 1280f, 720f)

    fun desk(windows: List<Win> = defaultWindows, battery: Int = 72, charging: Boolean = false, icons: Int = 8) = Desk(
        screen = screen, scale = 1.5f, menuBar = 0f, dock = taskbar,
        // the first of the middle group is the Start button; the app buttons follow it
        dockIcons = (1 until icons).map { i ->
            val x = 640f - icons * 22f + i * 44f
            DockIcon("app$i", "App $i", Box(x + 2f, 720f - 44f, x + 42f, 720f - 4f))
        },
        barItems = listOf(
            MenuItem(BarItem.WIFI, Box(1112f, 676f, 1136f, 716f)),
            MenuItem(BarItem.BATTERY, Box(1136f, 676f, 1160f, 716f)),
            MenuItem(BarItem.CLOCK, Box(1170f, 676f, 1250f, 716f)),
            MenuItem(BarItem.START, Box(640f - icons * 22f + 2f, 720f - 44f, 640f - icons * 22f + 42f, 720f - 4f)),
        ),
        windows = windows, frontApp = windows.firstOrNull()?.app,
        battery = battery, charging = charging, trayBelow = true,
    )

    val defaultWindows = listOf(
        Win(21, "Notepad", Box(700f, 300f, 1150f, 620f)),
        Win(22, "Edge", Box(90f, 110f, 760f, 560f)),
    )

    /** The pretend desktop behind the floofs: wallpaper, windows (buttons on the right), the taskbar and its tray. */
    fun paint(c: org.jetbrains.skia.Canvas, d: Desk) {
        val k = d.scale
        val p = Paint().also { it.isAntiAlias = true }
        p.color = 0xFF8FB5D9.toInt(); c.drawRect(Rect.makeWH(d.screen.w * k, d.screen.h * k), p)
        for (w in d.windows.reversed()) {
            val r = Rect.makeLTRB(w.box.l * k, w.box.t * k, w.box.r * k, w.box.b * k)
            p.color = 0xFFF9F9F9.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.bottom, 12f), p)
            p.color = 0xFFEDEDED.toInt(); c.drawRRect(RRect.makeLTRB(r.left, r.top, r.right, r.top + 48f, 12f, 12f, 0f, 0f), p)
            p.color = 0xFF5A5A5A.toInt()
            for ((i, g) in listOf("—", "▢", "✕").withIndex()) c.drawString(g, r.right - 150f + i * 50f, r.top + 32f, Font(null, 22f), p)
        }
        d.dock?.let { b ->
            p.color = 0xF2EEF1F5.toInt(); c.drawRect(Rect.makeLTRB(b.l * k, b.t * k, b.r * k, b.b * k), p)
            for ((i, ic) in d.dockIcons.withIndex()) {
                p.color = listOf(0xFF0078D4, 0xFFFFB900, 0xFF107C10, 0xFFE81123, 0xFF5C2D91, 0xFF00B7C3)[i % 6].toInt()
                c.drawRRect(RRect.makeLTRB((ic.box.l + 6f) * k, (ic.box.t + 6f) * k, (ic.box.r - 6f) * k, (ic.box.b - 6f) * k, 8f), p)
            }
            p.color = 0xFF1B1B1B.toInt()
            for (m in d.barItems) {
                val label = when (m.kind) { BarItem.CLOCK -> "9:41"; BarItem.BATTERY -> "▭"; BarItem.WIFI -> "◠"; BarItem.START -> "▦"; else -> "•" }
                c.drawString(label, (m.box.l + 4f) * k, (m.box.t + 26f) * k, Font(null, 26f), p)
            }
        }
    }

    fun shoot(life: Life, d: Desk, name: String) {
        val s = Surface.makeRasterN32Premul((d.screen.w * d.scale).toInt(), (d.screen.h * d.scale).toInt())
        paint(s.canvas, d)
        life.draw(Canvas(s.canvas, s.width, s.height))
        File("build/screens").mkdirs()
        File("build/screens/$name.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
    }
}

/** On a Windows desktop: the clock, battery and Wi-Fi floofs sit on their tray icons, app ones on taskbar buttons. */
class WinSceneTest {

    /**
     * Who is sitting wrong: on the taskbar but sunk into it (or floating above it), or cut off by the screen's edge.
     * The taskbar is [barTop] points down; seats and the floor are its top edge.
     */
    private fun misplaced(life: Life, d: Desk, barTop: Float): List<String> {
        val k = d.scale; val dp = life.world.dp
        val out = ArrayList<String>()
        val r = android.graphics.RectF()
        for (p in life.engine.pets) {
            if (p.mode != Mode.PERCH) continue
            if (p.surface == Surf.ICON || p.surface == Surf.FLOOR) {
                val feet = p.y
                if (feet > barTop * k + 0.5f || feet < barTop * k - 6f * dp) out += "${p.member.name} on ${p.surface} with feet at ${feet / k} (taskbar at $barTop)"
            }
            life.engine.visualBounds(p, r)
            val body = r.width() * 0.25f // the generous circle is wider than the floof; a quarter of it may hang over
            if (r.left < -body || r.right > d.screen.w * k + body) out += "${p.member.name} cut off at the screen's edge (${r.left / k}..${r.right / k})"
        }
        return out
    }

    private fun run(life: Life, d: Desk, seconds: Float) {
        var t = 0f
        val dt = 1f / 60f
        while (t < seconds) { life.update(d, dt); life.frame(dt); t += dt }
    }

    private fun squad(): List<Member> {
        val all = Packs.allMembers
        fun one(s: Spot) = all.first { it.spot == s }
        return listOf(one(Spot.CLOCK), one(Spot.BATTERY), one(Spot.SIGNAL), one(Spot.APPS), one(Spot.CAMERA)).distinctBy { it.id }
    }

    @Test
    fun floofsLiveOnTheTaskbar() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeWin.desk()
        life.update(d, 0.016f)
        life.setSquad(squad())
        run(life, d, 3f)
        FakeWin.shoot(life, d, "win-01-arrive")
        val k = d.scale
        val pets = life.engine.pets
        val clock = pets.first { it.spot == Spot.CLOCK }
        val cam = pets.first { it.spot == Spot.CAMERA }
        val c = d.barItems.first { it.kind == BarItem.CLOCK }.box
        val s = d.barItems.first { it.kind == BarItem.START }.box
        // seat keepers go on outings now and then (a big screen is for exploring): watch for half a minute
        var onClock = 0; var onStart = 0; var samples = 0
        val wrong = ArrayList<String>()
        repeat(60) {
            run(life, d, 0.5f)
            wrong += misplaced(life, d, 720f - FakeWin.BAR)
            samples++
            if (clock.homeSurf == Surf.ICON && clock.homeX / k in c.l..c.r) onClock++
            if (cam.homeSurf == Surf.ICON && cam.homeX / k in s.l..s.r) onStart++
            assertTrue(pets.none { it.surface == Surf.CEIL || it.homeSurf == Surf.CEIL }, "nobody hangs from the top: there's no menu bar on Windows")
        }
        FakeWin.shoot(life, d, "win-02-after-30s")
        println("seats: " + life.engine.world.appIcons.filter { it.kind != app.thematic.engine.AnchorKind.APP_ICON }.joinToString { "${it.id} ${it.kind} ${(it.rect.left / k).toInt()}-${(it.rect.right / k).toInt()}" })
        for (p in pets) println("${p.member.name}/${p.spot}: ${p.mode} on ${p.surface} at ${(p.x / k).toInt()},${(p.y / k).toInt()} home ${p.homeSurf} ${p.homeId} roam=${p.roam}")
        println("on the clock $onClock of $samples, on the Start button $onStart of $samples")
        assertTrue(pets.all { !it.x.isNaN() && !it.y.isNaN() }, "nobody broke")
        assertTrue(wrong.isEmpty(), "everyone sits on the taskbar's top edge, on screen: ${wrong.distinct().take(5)}")
        assertTrue(onClock >= samples / 3, "the clock floof lives on the clock ($onClock of $samples)")
        // the camera one (no camera on a PC) keeps the Start button company
        assertTrue(onStart >= samples / 3, "the camera floof lives on the Start button ($onStart of $samples)")
        // everyone sits on the taskbar's level or on a window, inside the screen
        assertTrue(pets.filter { it.mode == Mode.PERCH }.all { it.y / k <= 720f && it.y / k > 0f }, "everyone's on screen")
    }

    /**
     * As the real app starts: the squad comes out before the first look at the screen (which takes a moment). Nobody
     * may end up hanging from nothing, arms stretched to where they first appeared.
     */
    @Test
    fun squadBeforeTheFirstLook() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        life.setSquad(squad())
        run(life, FakeWin.desk(), 0f)
        repeat(30) { life.frame(1f / 60f) }
        val d = FakeWin.desk()
        run(life, d, 20f)
        FakeWin.shoot(life, d, "win-05-late-look")
        val k = d.scale
        for (p in life.engine.pets) println("${p.member.name}/${p.spot}: ${p.mode} ${p.stance} on ${p.surface} at ${(p.x / k).toInt()},${(p.y / k).toInt()} home ${p.homeSurf} ${p.homeId}")
        assertTrue(life.engine.pets.none { it.stance == app.thematic.engine.Perch.HANG || it.surface == Surf.CEIL }, "nobody hangs on Windows")
    }

    /** How far each sitting floof's drawing reaches below the taskbar's top edge (opaque pixels only). */
    @Test
    fun howFarBelowTheEdge() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeWin.desk()
        life.update(d, 0.016f)
        // one of every art style
        val styles = Packs.allMembers.groupBy { it.look.style }.values.map { it.first() }
        life.setSquad(styles + Packs.allMembers.filter { it.look.style == app.thematic.character.ArtStyle.LINE }.take(2))
        run(life, d, 20f)
        val k = d.scale; val edge = (720f - FakeWin.BAR) * k
        val w = (d.screen.w * k).toInt(); val h = (d.screen.h * k).toInt()
        for (p in life.engine.pets) {
            if (p.mode != Mode.PERCH || (p.surface != Surf.FLOOR && p.surface != Surf.ICON)) continue
            val s = Surface.makeRasterN32Premul(w, h)
            // drawn as the floof windows draw it on Windows: each art style's lowest edge on the taskbar's edge
            s.canvas.translate(0f, WinStage.onTheEdge(life.engine, p))
            life.engine.drawPet(Canvas(s.canvas, w, h), p)
            val bmp = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(w, h); s.readPixels(it, 0, 0) }
            val px = bmp.readPixels()!!
            var bottom = -1; var faint = -1
            for (y in h - 1 downTo 0) {
                var row = false; var any = false
                for (x in 0 until w) { val a = px[(y * w + x) * 4 + 3].toInt() and 0xFF; if (a > 160) row = true; if (a > 8) any = true }
                if (any && faint < 0) faint = y
                if (row) { bottom = y; break }
            }
            val below = (bottom - edge) / k
            println("BELOW ${p.member.name} (${p.member.look.style} ${p.member.look.species}) ${p.stance} on ${p.surface}: opaque ${"%.1f".format(below)}pt, anything ${"%.1f".format((faint - edge) / k)}pt below the edge (feet ${"%.1f".format((p.y - edge) / k)}pt)")
            // sitting: the drawing meets the taskbar's edge (napping ones curl up a little higher: fine)
            if (p.stance == app.thematic.engine.Perch.SIT) assertTrue(below in -1.5f..1.5f, "${p.member.name} (${p.member.look.style}) sits on the taskbar's edge, not in it or above it ($below pt)")
        }
    }

    /**
     * The build machine's Windows exactly as Floofs read it (1024x768 at 100%, the tray found a second after the
     * taskbar, notifications on the battery's icon, a terminal wider than the screen): the starter squad, as the
     * app brings it out. Nobody hangs, nobody's arms reach across the screen.
     */
    @Test
    fun theBuildMachinesDesktop() {
        // nobody has touched that machine's keyboard or mouse for a long time: the floofs think you're away
        val life = Life(idle = { 900.0 }, keys = { 1e9 })
        val bar = Box(0f, 720f, 1024f, 768f)
        val wins = listOf(Win(31, "WindowsTerminal", Box(51f, 52f, 1081f, 680f)), Win(32, "SystemPropertiesPerformance", Box(318f, 319f, 724f, 504f)))
        val bare = Desk(screen = Box(0f, 0f, 1024f, 768f), scale = 1f, menuBar = 0f, dock = bar, windows = wins, trayBelow = true)
        val full = bare.copy(
            dockIcons = (0 until 4).map { i -> DockIcon("b$i", "App $i", Box(520f + i * 48f, 724f, 564f + i * 48f, 764f)) },
            barItems = listOf(
                MenuItem(BarItem.WIFI, Box(854f, 724f, 882f, 764f)), MenuItem(BarItem.CLOCK, Box(910f, 724f, 984f, 764f)),
                MenuItem(BarItem.BATTERY, Box(984f, 724f, 1012f, 764f)), MenuItem(BarItem.NOTIFS, Box(984f, 724f, 1012f, 764f)),
                MenuItem(BarItem.START, Box(243f, 724f, 288f, 764f)),
            ),
        )
        val s = app.thematic.core.Settings().copy(onboarded = true, live = true, squad = Life.starterSquad().map { app.thematic.core.SquadSlot(it.id, it.spot) })
        life.apply(s)
        repeat(6) { life.frame(1f / 60f) }
        run(life, bare, 1.2f)
        val hangers = ArrayList<String>()
        var t = 0f
        // paced like the app: each step waits as long as the floofs asked (up to a quarter of a second)
        var dt = 1f / 60f
        while (t < 40f) {
            life.update(full, dt); val wait = life.frame(dt); t += dt
            dt = wait.coerceIn(1f / 60f, 0.25f)
            for (p in life.engine.pets) if (p.stance == app.thematic.engine.Perch.HANG || p.surface == Surf.CEIL) hangers += "${"%.1f".format(t)}s ${p.member.name}/${p.spot} ${p.mode} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} roam=${p.roam?.surf}"
            if (t > 5f) for (w in misplaced(life, full, 720f)) hangers += "${"%.1f".format(t)}s $w"
        }
        FakeWin.shoot(life, full, "win-06-build-machine")
        for (p in life.engine.pets) println("${p.member.name}/${p.spot}: ${p.mode} ${p.stance} on ${p.surface} at ${p.x.toInt()},${p.y.toInt()} home ${p.homeSurf} ${p.homeId}")
        hangers.distinct().take(12).forEach { println("HANG $it") }
        assertTrue(hangers.isEmpty(), "nobody hangs on Windows (${hangers.size} moments, first: ${hangers.firstOrNull()})")
    }

    /**
     * On Windows every floof (or group touching) gets its own small window. Put back together, those windows must
     * show exactly what one full-screen drawing shows, in quiet moments and busy ones (everyone gathering, a snack,
     * bubbles and crumbs), and no two windows may overlap.
     */
    @Test
    fun floofWindowsAddUp() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeWin.desk()
        life.update(d, 0.016f)
        life.setSquad(squad())
        run(life, d, 4f)
        val w = d.screen.w * d.scale; val h = d.screen.h * d.scale
        var worst = 0.0
        var most = 0
        var shots = 0
        for (step in 0 until 12) {
            when (step) { 3 -> life.callThemOver(); 7 -> life.feedAll() }
            run(life, d, 0.7f)
            // one drawing of everything, each floof placed as on Windows (its style's lowest edge on the taskbar)
            val whole = Surface.makeRasterN32Premul(w.toInt(), h.toInt())
            val wc = Canvas(whole.canvas, whole.width, whole.height)
            for (p in life.engine.pets) {
                wc.save(); wc.translate(0f, WinStage.onTheEdge(life.engine, p)); life.engine.drawPet(wc, p); wc.restore()
            }
            life.engine.drawOverlays(wc)
            val parts = WinStage.parts(life.engine, w, h)
            val groups = WinStage.group(parts)
            most = maxOf(most, groups.size)
            val frames = groups.map { WinStage.frameOf(it, w, h) }
            for (i in frames.indices) for (j in i + 1 until frames.size) {
                val a = frames[i]; val b = frames[j]
                assertTrue(a[2] <= b[0] || b[2] <= a[0] || a[3] <= b[1] || b[3] <= a[1], "windows $i and $j overlap at step $step")
            }
            val put = Surface.makeRasterN32Premul(w.toInt(), h.toInt())
            var area = 0L
            for ((g, f) in groups.zip(frames)) {
                val one = Surface.makeRasterN32Premul(f[2] - f[0], f[3] - f[1])
                WinStage.drawGroup(one.canvas, g, f)
                put.canvas.drawImage(one.makeImageSnapshot(), f[0].toFloat(), f[1].toFloat())
                area += (f[2] - f[0]).toLong() * (f[3] - f[1])
            }
            val a = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(w.toInt(), h.toInt()); whole.readPixels(it, 0, 0) }
            val b = org.jetbrains.skia.Bitmap().also { it.allocN32Pixels(w.toInt(), h.toInt()); put.readPixels(it, 0, 0) }
            val pa = a.readPixels()!!; val pb = b.readPixels()!!
            var off = 0
            for (i in pa.indices) if (kotlin.math.abs((pa[i].toInt() and 0xFF) - (pb[i].toInt() and 0xFF)) > 3) off++
            val share = off.toDouble() / pa.size
            worst = maxOf(worst, share)
            println("step $step: ${groups.size} windows, ${"%.1f".format(area * 100.0 / (w * h))}% of the screen, ${parts.size} things, pixels off ${"%.4f".format(share * 100)}%")
            parts.forEach { it.pic.close() }
            if (step == 4 || step == 8) {
                // the desktop with each window's outline, to look at
                val s = Surface.makeRasterN32Premul(w.toInt(), h.toInt())
                FakeWin.paint(s.canvas, d)
                s.canvas.drawImage(put.makeImageSnapshot(), 0f, 0f)
                val line = Paint().also { it.color = 0xFFE81123.toInt(); it.mode = org.jetbrains.skia.PaintMode.STROKE; it.strokeWidth = 2f }
                for (f in frames) s.canvas.drawRect(Rect.makeLTRB(f[0] + 1f, f[1] + 1f, f[2] - 1f, f[3] - 1f), line)
                File("build/screens").mkdirs()
                File("build/screens/win-0${3 + shots++}-windows.png").writeBytes(s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG, 100)!!.bytes)
            }
        }
        println("most windows at once: $most, worst pixels off: ${"%.4f".format(worst * 100)}%")
        assertTrue(most <= 16, "at most 16 windows")
        assertTrue(worst < 0.0005, "the windows show what one drawing shows")
    }
}
