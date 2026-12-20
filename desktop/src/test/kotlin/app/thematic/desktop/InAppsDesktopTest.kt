package app.thematic.desktop

import app.thematic.character.Spot
import app.thematic.engine.InApps
import app.thematic.engine.Mode
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * A window filling the screen (Telegram maximised over a Linux Mint desktop): the floofs do as the person chose, as on
 * a phone inside an app. Stay: nothing changes. The bar's only: the clock and battery ones stay, the roamers go.
 * Hide: everyone goes. Made smaller again: they're all back.
 */
class InAppsDesktopTest {
    private val pc = Lab.Pc("1280x720 100%", 1280, 720, 1f)
    private val small = Lab.RWin(31, "Telegram", Box(200f, 120f, 900f, 560f))
    private val big = small.copy(box = Box(0f, 0f, 1280f, 672f), maxed = true)

    private fun out(run: Lab.Run) = run.pets.filter { it.mode != Mode.HIDDEN && it.vis > 0.5f }

    private fun check(mode: InApps): List<String> {
        val run = Lab.Run(pc, listOf(small), Life.starterSquad())
        run.life.inAppsMode = { mode }
        run.go(6f)
        val before = out(run).size
        run.real = listOf(big)
        run.go(4f)
        val inApp = out(run)
        Lab.say("$mode: ${before} out, with Telegram filling the screen ${inApp.size}: ${inApp.map { "${it.member.name}/${it.spot}" }}")
        run.real = listOf(small)
        run.go(5f)
        val back = out(run).size
        Lab.say("$mode: made smaller again: $back out")
        assertTrue(back == before, "$mode: everyone back ($back of $before)")
        return inApp.map { it.spot.name }
    }

    @Test
    fun whenAWindowFillsTheScreen() {
        val stay = check(InApps.FOLLOW)
        assertTrue(stay.size == 4, "stay: all four out ($stay)")
        val bar = check(InApps.STATUS_BAR)
        assertTrue(bar.isNotEmpty() && bar.none { it == Spot.ROAM.name }, "the bar's only: $bar")
        val hide = check(InApps.HIDE)
        assertTrue(hide.isEmpty(), "hide: nobody ($hide)")
        Lab.flush("in-apps-desktop")
    }
}
