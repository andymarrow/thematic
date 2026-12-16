package app.thematic.desktop

import kotlin.test.Test
import kotlin.test.assertTrue

/** Without the Accessibility permission macOS names no Dock icons or menu bar items: the floofs must still be out. */
class UntrustedTest {
    @Test
    fun outWithoutAccessibility() {
        val life = Life(idle = { 0.0 }, keys = { 1e9 })
        val base = FakeMac.desk()
        val d = base.copy(dockIcons = emptyList(), barItems = base.barItems.map { MenuItem(BarItem.OTHER, it.box) })
        life.update(d, 0.016f)
        // the Good Boys in their Christmas things, as on a real Mac that showed none of them
        val squad = app.thematic.character.Packs.byId("goodboys")!!.members.take(4)
        life.setSquad(squad)
        val dt = 1f / 30f
        var t = 0f
        while (t < 90f) {
            life.update(d, dt); life.frame(dt); t += dt
            if ((t * 30).toInt() % 300 == 0) println("${t.toInt()}s: " + life.engine.pets.joinToString { "${it.member.name}/${it.spot} ${it.mode} ${it.surface} ${it.x.toInt()},${it.y.toInt()} vis=${"%.2f".format(it.vis)}" })
        }
        FakeMac.shoot(life, d, "mac-untrusted")
        val seen = life.engine.pets.count { it.vis > 0.5f && it.mode != app.thematic.engine.Mode.HIDDEN }
        assertTrue(seen == life.engine.pets.size, "only $seen of ${life.engine.pets.size} floofs are out")
    }
}
