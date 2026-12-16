package app.thematic.desktop

import app.thematic.engine.Mode
import app.thematic.engine.Surf
import kotlin.test.Test
import kotlin.test.assertTrue

/** Six minutes on a big screen: the roamers should use the windows, not just pace the floor. */
class RoamTest {
    @Test
    fun roamersVisitTheWindows() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val d = FakeMac.desk()
        life.update(d, 0.016f)
        val squad = Life.starterSquad()
        life.setSquad(squad)
        println("squad: " + life.engine.pets.joinToString { "${it.member.name}/${it.spot}" })
        val time = HashMap<String, HashMap<Surf, Float>>()
        val dt = 1f / 30f
        var t = 0f
        var shot = 0
        var offShelf = 0
        var airborne = 0
        while (t < 360f) {
            life.update(d, dt); life.frame(dt); t += dt
            for (p in life.engine.pets) if (p.mode == Mode.PERCH || p.mode == Mode.WALK) {
                val m = time.getOrPut(p.member.name) { HashMap() }
                m[p.surface] = (m[p.surface] ?: 0f) + dt
                if (p.surface == Surf.SHELF) {
                    val s = life.world.shelf(p.surfId)
                    val dp = life.world.dp
                    val off = s == null || kotlin.math.abs(p.y - s.rect.top) > 3f * dp || p.x < s.rect.left - 3f * dp || p.x > s.rect.right + 3f * dp
                    if (off) { offShelf++; if (offShelf < 6) println("off the shelf at ${t}s: ${p.member.name} ${p.mode} ${p.x.toInt()},${p.y.toInt()} shelf=${s?.rect} id=${p.surfId}") }
                }
            }
            for (p in life.engine.pets) if (p.mode == Mode.JUMP || p.mode == Mode.FLOAT || p.mode == Mode.FALL) airborne++
            if (t > 60f * (shot + 1)) { shot++; FakeMac.shoot(life, d, "mac-roam-${shot}min") }
        }
        for ((name, m) in time) println("$name: " + m.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value.toInt()}s" })
        println("frames standing off a shelf: $offShelf, airborne pet-frames: $airborne")
        assertTrue(offShelf == 0, "nobody stands in mid-air on a window")
        val shelfTime = time.values.sumOf { (it[Surf.SHELF] ?: 0f).toDouble() }
        assertTrue(shelfTime > 30.0, "roamers spent ${shelfTime.toInt()}s on windows")
    }
}
