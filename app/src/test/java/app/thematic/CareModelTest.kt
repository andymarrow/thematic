package app.thematic

import app.thematic.character.Packs
import app.thematic.core.Care
import app.thematic.core.CareState
import app.thematic.core.Snack
import app.thematic.core.Toy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CareModelTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    // a fixed local noon, so day boundaries never surprise us
    private val t0 = run {
        val c = java.util.Calendar.getInstance(); c.set(2026, 5, 10, 12, 0, 0); c.set(java.util.Calendar.MILLISECOND, 0); c.timeInMillis
    }
    private var now = t0
    private val cat = Packs.all.flatMap { it.members }.first { it.name == "Mochi" }
    private val bunny = Packs.all.flatMap { it.members }.first { it.name == "Puff" }

    @Before fun setUp() {
        Care.init(RuntimeEnvironment.getApplication())
        Care.resetForTests()
        now = t0
        Care.clock = { now }
    }

    @Test fun needsFadeOverTimeButNeverBelowZero() {
        Care.setForTests(cat.id, CareState(food = 80f, clean = 90f, fun_ = 70f, at = now, born = now))
        now += 10 * hour
        val c = Care.get(cat.id)
        assertEquals(80f - 45f, c.food, 0.01f)
        assertEquals(90f - 26f, c.clean, 0.01f)
        assertEquals(70f - 35f, c.fun_, 0.01f)
        now += 30 * day
        val later = Care.get(cat.id)
        assertEquals(0f, later.food, 0f)
        assertTrue("a long break caps the decay, nobody gets lost", later.at == now)
    }

    @Test fun overfeedingMakesThemRoundAndUnlocksAStory() {
        Care.setForTests(cat.id, CareState(food = 95f, weight = 18f, at = now, born = now))
        val r = Care.feed(cat, Snack.ICECREAM)
        val c = Care.get(cat.id)
        assertEquals("stuffed: no XP for that one", 0, r.xp)
        assertTrue(r.note!!.startsWith("Too full"))
        assertEquals(18f + 9f + 9f, c.weight, 0.01f)
        assertTrue(c.chubby)
        assertTrue("chubby" in c.memories)
        assertTrue(c.chub > 0f)
    }

    @Test fun favouriteSnackIsAHappyOne() {
        Care.setForTests(cat.id, CareState(food = 30f, fun_ = 40f, at = now, born = now))
        val r = Care.feed(cat, Snack.FISH)
        assertEquals("Favourite snack!", r.note)
        assertEquals(40f + 6f + 6f, Care.get(cat.id).fun_, 0.01f)
        assertEquals(Snack.FISH, Snack.menu(cat.look.species).first())
        assertEquals(Snack.CARROT, Snack.menu(bunny.look.species).first())
    }

    @Test fun aWorkoutBringsThemBackInShape() {
        Care.setForTests(cat.id, CareState(weight = 34f, clean = 90f, at = now, born = now))
        val r = Care.workout(cat, 10)
        val c = Care.get(cat.id)
        assertEquals(34f - 16f, c.weight, 0.01f)
        assertFalse(c.chubby)
        assertTrue("back_in_shape" in c.memories)
        assertEquals(15, r.xp)
        assertTrue("workouts make them sweaty", c.clean < 90f)
    }

    @Test fun aBathMakesThemSparkle() {
        Care.setForTests(cat.id, CareState(clean = 12f, at = now, born = now))
        assertTrue(Care.get(cat.id).dirt > 0.8f)
        val r = Care.wash(cat)
        assertEquals(100f, Care.get(cat.id).clean, 0f)
        assertEquals(0f, Care.get(cat.id).dirt, 0f)
        assertEquals(12, r.xp)
        assertTrue(r.memories.any { it.id == "first_bath" })
    }

    @Test fun dailyXpIsCappedSoItStaysCalm() {
        Care.setForTests(cat.id, CareState(food = 0f, at = now, born = now))
        var total = 0
        repeat(8) { total += Care.feed(cat, Snack.BERRIES).xp; Care.setForTests(cat.id, Care.get(cat.id).copy(food = 0f)) }
        assertEquals(16, total)
        now += day
        Care.setForTests(cat.id, Care.get(cat.id).copy(food = 0f))
        assertEquals("a new day, fresh XP", 4, Care.feed(cat, Snack.BERRIES).xp)
    }

    @Test fun levelsGrowSlowly() {
        assertEquals(1, Care.level(0))
        assertEquals(1, Care.level(29))
        assertEquals(2, Care.level(30))
        assertEquals(2, Care.level(89))
        assertEquals(3, Care.level(90))
        assertEquals(5, Care.level(300))
        for (lv in 1..20) assertEquals(lv, Care.level(Care.xpFor(lv)))
    }

    @Test fun reachingLevelFiveMakesThemBestFriends() {
        Care.setForTests(cat.id, CareState(xp = Care.xpFor(5) - 2, clean = 10f, at = now, born = now))
        val r = Care.wash(cat)
        assertEquals(5, r.leveledTo)
        assertTrue("best_friends" in Care.get(cat.id).memories)
    }

    @Test fun streakCountsDaysAndFreezesCoverAMiss() {
        repeat(3) { Care.markCareDay(); now += day }
        assertEquals(3, Care.progress.value.streak)
        // skip a day with no freeze: starts over, gently
        now += day
        Care.markCareDay()
        assertEquals(1, Care.progress.value.streak)
        assertEquals(3, Care.progress.value.best)
        // a week in a row earns a freeze
        repeat(6) { now += day; Care.markCareDay() }
        assertEquals(7, Care.progress.value.streak)
        assertEquals(1, Care.progress.value.freezes)
        // one missed day: the freeze quietly covers it
        now += 2 * day
        assertEquals("still shows while the freeze can cover it", 7, Care.streakNow())
        Care.markCareDay()
        assertEquals(8, Care.progress.value.streak)
        assertEquals(0, Care.progress.value.freezes)
        assertEquals(1, Care.progress.value.frozen.size)
        // caring twice in a day counts once
        Care.markCareDay()
        assertEquals(8, Care.progress.value.streak)
    }

    @Test fun goalsAreStableForTheDayAndRewardWhoeverFinishes() {
        val squad = listOf(cat, bunny)
        val g1 = Care.goals(squad)
        assertEquals(3, g1.size)
        assertEquals(g1, Care.goals(squad))
        // force a known set for the rest of the test
        Care.setForTests(cat.id, CareState(clean = 10f, food = 10f, fun_ = 10f, at = now, born = now))
        Care.setForTests(bunny.id, CareState(clean = 10f, food = 10f, fun_ = 10f, at = now, born = now))
        val goals = Care.goals(squad)
        if (goals.any { it.id == "play" }) {
            Care.play(cat, Toy.BALL); Care.play(cat, Toy.YARN)
            assertFalse("the same friend twice doesn't count as two", "play" in Care.progress.value.goalDone)
            val before = Care.get(bunny.id).xp
            Care.play(bunny, Toy.BALL)
            assertTrue("play" in Care.progress.value.goalDone)
            assertTrue(Care.get(bunny.id).xp >= before + 15)
        }
        if (goals.any { it.id == "wash" }) {
            Care.wash(cat)
            assertTrue("wash" in Care.progress.value.goalDone)
        }
        // tomorrow brings new ones
        now += day
        Care.goals(squad)
        assertEquals(Care.day(now), Care.progress.value.goalDay)
        assertTrue(Care.progress.value.goalDone.isEmpty())
    }

    @Test fun stateSurvivesARestart() {
        Care.setForTests(cat.id, CareState(food = 33f, xp = 77, at = now, born = now, memories = mapOf("tumble" to now)))
        Care.markCareDay()
        val before = Care.get(cat.id)
        Care.forgetCacheForTests()
        val after = Care.get(cat.id)
        assertEquals(before.food, after.food, 0.01f)
        assertEquals(77, after.xp)
        assertTrue("tumble" in after.memories)
    }
}
