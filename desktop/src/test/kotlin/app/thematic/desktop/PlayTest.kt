package app.thematic.desktop

import app.thematic.engine.Act
import app.thematic.engine.Mode
import app.thematic.engine.Pet
import app.thematic.engine.Surf
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/** The Mac-only life (Play.kt) on a pretend Mac: petting, the chase, the typing buddy, naps while you're away. */
class PlayTest {
    private class Scene(var idle: Double = 0.0, var key: Double = 1e9) {
        val life = Life(idle = { idle }, keys = { key })
        val desk = FakeMac.desk()
        val play get() = life.play
        val dp get() = life.world.dp
        var t = 0f

        init {
            life.update(desk, 0.016f)
            life.setSquad(Life.starterSquad())
            run(12f) // everyone arrives and settles
        }

        /** Steps the world for [s] seconds with the pointer at [at] (or away). */
        fun run(s: Float, at: (Float) -> Pair<Float, Float>? = { null }, each: () -> Unit = {}) {
            val dt = 1f / 30f
            var left = s
            while (left > 0f) {
                val p = at(t)
                life.pointer(p?.first ?: -1f, p?.second ?: -1f, dt)
                life.update(desk, dt); life.frame(dt)
                t += dt; left -= dt
                each()
            }
        }

        fun sitter(where: (Pet) -> Boolean = { true }): Pet? = life.engine.pets.firstOrNull { life.engine.idleSitter(it) && where(it) }
    }

    @Test
    fun pettingWithThePointer() {
        val s = Scene()
        var waited = 0
        while (s.sitter() == null && waited++ < 30) s.run(1f)
        val p = s.sitter() ?: error("nobody sitting about: " + s.life.engine.pets.joinToString { "${it.member.name} ${it.mode} ${it.stance}" })
        var loved = false
        // a gentle stroke back and forth across them, wherever they are
        s.run(4f, at = { t -> (p.x + sin(t * 8f) * 16f * s.dp) to (p.y - s.life.engine.heightOf(p) * 0.5f) }) { if (p.act == Act.LOVE) loved = true }
        assertTrue(loved, "${p.member.name} leaned into the petting")
    }

    @Test
    fun thePointerIsPrey() {
        val s = Scene()
        fun onLongLedge() = s.life.engine.pets.firstOrNull { s.life.engine.idleSitter(it) && s.life.engine.walkRange(it)?.let { (l, r) -> r - l > 500f * s.dp } == true }
        var chaser: String? = null
        var leapt = false
        // like a person would: if nobody's free to play the first time (a nap, a chat with a friend), zip past again
        for (go in 1..3) {
            var waited = 0
            while (onLongLedge() == null && waited++ < 30) s.run(1f)
            val p = onLongLedge() ?: error("nobody on a long ledge")
            val (l, r) = s.life.engine.walkRange(p)!!
            val from = if (p.x - l > r - p.x) p.x - 280f * s.dp else p.x + 280f * s.dp
            val stopAt = (p.x + from) / 2f
            val y = p.y - 70f * s.dp
            chaser = null; leapt = false
            // the pointer zips in from the side, then stops just ahead of them
            val t0 = s.t
            s.run(3f, at = { t -> (if (t - t0 < 0.15f) from + (stopAt - from) * ((t - t0) / 0.15f) else stopAt) to y }) {
                val c = Regex("chaser=(\\w+)").find(s.play.state())?.groupValues?.get(1)
                if (c != null && c != "null") chaser = c
                if (chaser != null && s.life.engine.pets.any { it.member.name == chaser && it.mode == Mode.JUMP }) leapt = true
            }
            println("go $go: chaser=$chaser pounced=$leapt ${s.play.state()}")
            if (chaser != null && leapt) break
            s.run(12f) // the chase cools down before the next go
        }
        assertTrue(chaser != null, "someone ran after the pointer")
        assertTrue(leapt, "$chaser pounced when it stopped")
    }

    @Test
    fun aTypingBuddy() {
        val s = Scene(key = 0.4)
        val front = s.desk.windows.first()
        var typedAlong = 0f
        var seatedFrom = -1f
        s.run(90f) {
            val on = s.life.engine.pets.any { it.surface == Surf.SHELF && it.surfId == "win:${front.id}" && it.act == Act.TYPE }
            if (on) { typedAlong += 1f / 30f; if (seatedFrom < 0f) seatedFrom = s.t }
        }
        println("typed along ${typedAlong.toInt()}s from ${seatedFrom.toInt()}s | ${s.play.state()}")
        assertTrue(typedAlong > 20f, "someone sat on the window being typed in and typed along (${typedAlong.toInt()}s)")
    }

    @Test
    fun napWhileAwayWaveWhenBack() {
        val s = Scene()
        s.idle = 300.0
        var slept = false
        s.run(15f) { if (s.life.engine.pets.any { it.act == Act.SLEEP }) slept = true }
        assertTrue(slept, "they napped while you were away")
        s.idle = 0.0
        var greeted = false
        s.run(3f) { if (s.life.engine.pets.any { it.act == Act.WAVE }) greeted = true }
        assertTrue(greeted, "someone said hi when you came back")
    }
}
