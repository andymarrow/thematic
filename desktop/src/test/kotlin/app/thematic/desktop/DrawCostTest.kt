package app.thematic.desktop

import org.jetbrains.skia.Surface
import kotlin.test.Test

/** What drawing the floofs costs on the CPU, per frame, piece by piece (printed; nothing asserted). */
class DrawCostTest {
    @Test
    fun cost() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeWin.desk()
        life.update(d, 0.016f)
        life.setSquad(Life.starterSquad())
        val dt = 1f / 60f
        repeat(240) { life.update(d, dt); life.frame(dt) }
        val w = d.screen.w * d.scale; val h = d.screen.h * d.scale
        val surf = Surface.makeRasterN32Premul(512, 512)
        var tParts = 0L; var tDraw = 0L; var tDirect = 0L; var groupsN = 0; var area = 0L
        val frames = 300
        for (i in 0 until frames + 60) {
            life.update(d, dt); life.frame(dt)
            val t0 = System.nanoTime()
            val parts = WinStage.parts(life.engine, w, h)
            val groups = WinStage.group(parts)
            val t1 = System.nanoTime()
            for (g in groups) { val f = WinStage.frameOf(g, w, h); WinStage.drawGroup(surf.canvas, g, f); area += (f[2] - f[0]).toLong() * (f[3] - f[1]) }
            val t2 = System.nanoTime()
            val big = android.graphics.Canvas(Surface.makeRasterN32Premul(w.toInt(), h.toInt()).canvas, w.toInt(), h.toInt())
            val t3 = System.nanoTime()
            for (p in life.engine.pets) life.engine.drawPet(big, p)
            val t4 = System.nanoTime()
            parts.forEach { it.pic.close() }
            if (i >= 60) { tParts += t1 - t0; tDraw += t2 - t1; tDirect += t4 - t3; groupsN += groups.size }
        }
        println("COST per frame over $frames frames, ${life.engine.pets.size} floofs at scale ${d.scale}: record+group ${"%.2f".format(tParts / 1e6 / frames)} ms, " +
            "paint groups ${"%.2f".format(tDraw / 1e6 / frames)} ms (${"%.1f".format(groupsN.toFloat() / frames)} groups, ${area / frames} px), direct drawPet ${"%.2f".format(tDirect / 1e6 / frames)} ms")
        for (p in life.engine.pets) {
            val c = surf.canvas
            c.save(); c.translate(256f - p.x, 300f - p.y)
            repeat(20) { life.engine.drawPet(android.graphics.Canvas(c, 512, 512), p) }
            val t = System.nanoTime(); repeat(100) { life.engine.drawPet(android.graphics.Canvas(c, 512, 512), p) }
            c.restore()
            println("COST ${p.member.name} ${"%.3f".format((System.nanoTime() - t) / 1e6 / 100)} ms each")
        }
        // where the time goes: sample the drawing thread's stack while it draws one floof again and again
        val p0 = life.engine.pets.first()
        val hits = HashMap<String, Int>()
        val skia = HashMap<String, Int>()
        val go = java.util.concurrent.atomic.AtomicBoolean(true)
        val drawer = Thread {
            val c = surf.canvas
            c.save(); c.translate(256f - p0.x, 300f - p0.y)
            while (go.get()) life.engine.drawPet(android.graphics.Canvas(c, 512, 512), p0)
            c.restore()
        }
        drawer.start()
        repeat(1500) {
            Thread.sleep(2)
            val st = drawer.stackTrace
            val app = st.firstOrNull { it.className.startsWith("app.thematic") }
            val top = st.firstOrNull()
            if (app != null) hits.merge("${app.className.substringAfterLast('.')}.${app.methodName}:${app.lineNumber}", 1, Int::plus)
            if (top != null) skia.merge("${top.className.substringAfterLast('.')}.${top.methodName}", 1, Int::plus)
        }
        go.set(false); drawer.join()
        for ((k, v) in hits.entries.sortedByDescending { it.value }.take(25)) println("COST at $k: $v")
        for ((k, v) in skia.entries.sortedByDescending { it.value }.take(12)) println("COST top $k: $v")
        // the grain off: what the fur texture costs
        val img = surf.makeImageSnapshot()
        java.io.File("build/screens").mkdirs()
        java.io.File("build/screens/cost-last.png").writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes)
    }
}
