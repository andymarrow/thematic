package app.thematic.desktop

import app.thematic.engine.Mode
import app.thematic.engine.Surf
import kotlin.test.Test
import kotlin.test.assertTrue

/** Six minutes on a big screen: the roamers should use the windows, not just pace the floor. */
class RoamTest {
    @Test
    fun roamersVisitTheWindows() {
        val life = Life()
        val d = FakeMac.desk()
        life.update(d, 0.016f)
        val squad = Life.starterSquad()
        life.setSquad(squad)
        println("squad: " + life.engine.pets.joinToString { "${it.member.name}/${it.spot}" })
        val time = HashMap<String, HashMap<Surf, Float>>()
        val dt = 1f / 30f
        var t = 0f
        var shot = 0
        while (t < 360f) {
            life.update(d, dt); life.frame(dt); t += dt
            for (p in life.engine.pets) if (p.mode == Mode.PERCH || p.mode == Mode.WALK) {
                val m = time.getOrPut(p.member.name) { HashMap() }
                m[p.surface] = (m[p.surface] ?: 0f) + dt
            }
            if (t > 60f * (shot + 1)) { shot++; FakeMac.shoot(life, d, "mac-roam-${shot}min") }
        }
        for ((name, m) in time) println("$name: " + m.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value.toInt()}s" })
        val shelfTime = time.values.sumOf { (it[Surf.SHELF] ?: 0f).toDouble() }
        assertTrue(shelfTime > 30.0, "roamers spent ${shelfTime.toInt()}s on windows")
    }
}
