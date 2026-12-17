package app.thematic.desktop

import app.thematic.character.Spot
import kotlin.test.Test

/** Review: the same day as WinReviewTest.aDayOutOnWindowsAndOnAMac, on the pretend Mac (a JVM of its own, so nothing
 *  of Windows' applies): the Mac must behave as it did before the Windows fixes. */
class WinReviewMacTest {
    @Test
    fun aDayOutOnAMac() {
        val squad = Lab.squadOf(Spot.CLOCK, Spot.BATTERY, Spot.SIGNAL, Spot.CAMERA, Spot.APPS, Spot.ROAM, Spot.ROAM, Spot.ROAM)
        val mac = Lab.Pc("Mac 1512x982 @2x", 3024, 1964, 2f)
        val macWins = listOf(
            Lab.RWin(21, "Notes", Box(860f, 420f, 1340f, 760f)),
            Lab.RWin(22, "Safari", Box(140f, 160f, 980f, 760f)),
            Lab.RWin(23, "Finder", Box(700f, 100f, 1450f, 540f)),
        )
        Lab.dayOut(Lab.Run(mac, macWins, squad, mac = true), "Mac 1512x982", "sheet-day-mac")
        Lab.flush("day-mac")
    }
}

/** The same friends meeting, on the pretend Mac's floor (the Dock): how far apart they stand when they begin. */
class WinReviewMacMeetTest {
    @Test
    fun friendsMeetOnAMac() {
        val mac = Lab.Pc("Mac 1512x982 @2x", 3024, 1964, 2f)
        repeat(6) { attempt ->
            val run = Lab.Run(mac, emptyList(), Life.starterSquad() + Lab.squadOf(Spot.ROAM, Spot.ROAM), mac = true)
            run.go(12f)
            val called = run.life.callThemOver()
            val m = run.pets.firstOrNull { it.meet != null }?.meet
            var phase1At = -1f; var dist1 = -1f; var tt = 0f
            while (tt < 25f && m != null) { run.go(0.1f); tt += 0.1f; if (m.phase == 1 && phase1At < 0f) { phase1At = tt; dist1 = kotlin.math.abs(m.a.x - m.b.x) } }
            Lab.say("mac call #$attempt -> $called: ${m?.kind} ${m?.a?.member?.name}+${m?.b?.member?.name}; meant ${m?.let { (2 * it.gap / mac.scale).toInt() }}pt apart; when it began ${if (dist1 >= 0) (dist1 / mac.scale).toInt() else -1}pt (after ${"%.1f".format(phase1At)}s)")
        }
        Lab.flush("meet-mac")
    }
}

/** Walking along the Mac's floor, for comparison with WinReviewTest.walkingAlongTheTaskbar. */
class WinReviewMacWalkTest {
    @Test
    fun walkingAlongTheMacsFloor() {
        val mac = Lab.Pc("Mac 1512x982 @2x", 3024, 1964, 2f)
        val squad = app.thematic.character.ArtStyle.values().map { st -> app.thematic.character.Packs.allMembers.first { it.look.style == st } }
        val run = Lab.Run(mac, emptyList(), squad, mac = true)
        run.go(8f)
        val e = run.life.engine
        val floor = run.life.world.floorY()
        for (p in run.pets) {
            var tries = 0
            while (!(e.idleSitter(p) && p.surface == app.thematic.engine.Surf.FLOOR) && tries++ < 80) run.go(0.25f)
            if (p.surface != app.thematic.engine.Surf.FLOOR) continue
            val to = if (p.x > mac.pxW / 2f) p.x - 500f * 2f else p.x + 500f * 2f
            if (!e.strollTo(p, to)) continue
            val gaps = ArrayList<Float>(); var n = 0
            while (p.mode == app.thematic.engine.Mode.WALK && n++ < 400) {
                run.go(1f / 60f)
                val m = Lab.mask(run, p) ?: continue
                gaps += (m.feet(p.x, 28) - floor) / 2f
            }
            if (gaps.isNotEmpty()) Lab.say("Mac: ${p.member.name} (${p.member.look.style}) walking: lowest drawn point from its floor line min ${"%.1f".format(gaps.min())} max ${"%.1f".format(gaps.max())}pt; spread ${"%.1f".format(gaps.max() - gaps.min())}pt")
        }
        Lab.flush("walking-mac")
    }
}
