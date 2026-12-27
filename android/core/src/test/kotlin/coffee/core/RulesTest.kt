package coffee.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RulesTest {
    private val mine = Profile.defaults[0]
    private fun day(d: Int) = LocalDate.of(2026, 12, d)

    @Test fun units() {
        assertEquals("15.0", grams(150)); assertEquals("−0.4", grams(-4)); assertEquals("2:15", clock(135.9)); assertEquals("0:05", clock(5.0))
        assertEquals(listOf("5.0", "5.1", "5.2", "6.0"), (15..18).map(GrindScale.Ode::text))
        assertEquals("1.3.2", GrindScale.C3Esp.text(41))
    }

    @Test fun `targets follow the dose`() {
        assertEquals("3x 6x 15x", mine.name)
        assertEquals(listOf(45, 90, 225), mine.targets(150)); assertEquals(listOf(54, 108, 270), mine.targets(180))
        assertEquals("Free pour", Profile.defaults[1].name)
    }

    @Test fun `a longer bloom moves the end only when the pour lasts, not when it ends at a time`() {
        assertEquals(65.0, mine.ends(listOf(0.0, 35.0))[1], .01)
        val fixed = Profile(9, listOf(Pour(3.0, 30, true), Pour(6.0, 60, true), Pour(15.0, 135, true)))
        assertEquals(60.0, fixed.ends(listOf(0.0, 35.0))[1], .01)
        assertEquals(listOf(30.0, 60.0, 135.0), mine.ends())
    }

    @Test fun water() {
        assertEquals(22.2, Water.concentrate(280.0, 60), .05)
        assertEquals(245.0, Water.total(235.0, 19.4, 60), .6)
        assertEquals(235.0, Water.total(235.0, 12.0, 60), .01)
        assertEquals(60, Water.strength(18.6, 235.0)); assertEquals(100, Water.strength(500.0, 3785.0)); assertEquals(0, Water.strength(5.0, 0.0))
        assertEquals(280, Water.need(180, mine, 10)); assertEquals(235, Water.need(150, Profile.defaults[1], 10))
    }

    @Test fun `days in the freezer don't count`() {
        val b = Bag(1, 1, 500, roasted = day(16), frozen = day(20))
        assertEquals(4, b.ageDays(day(26)))
        assertEquals(6, b.copy(thawed = day(24)).ageDays(day(26)))
        val f = b.frozen!!; assertEquals("still in there, up to today", 3, b.coldDays(f.plusDays(3))); assertEquals("out, so it stays the same", 2, b.copy(thawed = f.plusDays(2)).coldDays(f.plusDays(9))); assertEquals(0, b.coldDays(f)); assertNull(b.copy(frozen = null).coldDays(f))
        assertEquals(10, b.copy(frozen = null).ageDays(day(26)))
        assertNull(b.copy(roasted = null).ageDays(day(26)))
    }

    @Test fun `two bags of one coffee have their own age`() {
        assertEquals(listOf(10, 3), listOf(16, 23).map { Bag(1, 1, 2500, roasted = day(it)).ageDays(day(26)) })
    }

    @Test fun `more beans than expected never shows as negative`() = assertEquals(0, Bag(1, 1, 500, 530).shownLeft)

    @Test fun `the first of two bags is finished if little was left`() {
        val left = mapOf(1L to 180, 2L to 2500)
        assertEquals(listOf(Draw(1, 90, true), Draw(2, 65, false)), draws(listOf(1L to 90, 2L to 65), left))
        assertEquals(listOf(Draw(1, 90, false), Draw(2, 65, false)), draws(listOf(1L to 90, 2L to 65), left + (1L to 500)))
        assertEquals(listOf(Draw(1, 155, false)), draws(listOf(1L to 155), left))
        assertEquals(listOf(Draw(2, 60, false), Draw(1, 95, false)), draws(listOf(1L to 90, 2L to 60, 1L to 5), left))
    }

    private fun past(c: Long, grind: Int, r: Rating? = null, b: Brewer = Brewer.V60, g: Grinder = Grinder.Ode2, p: Long = 1, target: Int = 93) =
        Past(c, "coffee $c", 0, b, g, p, grind, 60, target, r)
    private val PROFILES = listOf(1L, 2L).map { Profile(it, listOf(Pour(3.0, 30), Pour(15.0, 90))) } + Profile(3, emptyList())
    private fun start(c: Long, l: List<Past>, b: Brewer? = null, g: Grinder? = null) =
        startFor(c, l, Brewer.entries, Grinder.entries, PROFILES, b, g)!!

    @Test fun `a new brew starts like the last one of this coffee`() {
        val l = listOf(past(2, 18, b = Brewer.Deep27, p = 2), past(1, 15, target = 95), past(1, 16))
        val s = start(1, l)
        assertEquals(15, s.grind); assertEquals(95, s.target); assertEquals(Brewer.V60, s.brewer); assertNull(s.grindFrom)
    }

    @Test fun `the first brew of a coffee starts like the last of any, and says whose grind it is`() {
        val s = start(3, listOf(past(2, 18, b = Brewer.Deep27, p = 2), past(1, 15)))
        assertEquals(18, s.grind); assertEquals("coffee 2", s.grindFrom); assertEquals(2, s.profile.id)
    }

    @Test fun `picking another brewer brings its own grind and profile`() {
        val l = listOf(past(1, 15), past(2, 20, b = Brewer.Deep27, p = 2), past(1, 21, b = Brewer.Deep27, p = 2))
        val s = start(1, l, b = Brewer.Deep27)
        assertEquals(21, s.grind); assertEquals(2, s.profile.id); assertNull(s.grindFrom)
    }

    @Test fun `deleted profiles and removed gear fall back`() {
        val s = startFor(1, listOf(past(1, 15, b = Brewer.Deep27, p = 77)), listOf(Brewer.V60), listOf(Grinder.C3Esp), PROFILES.take(1))!!
        assertEquals(Brewer.V60, s.brewer); assertEquals(1, s.profile.id); assertEquals(41, s.grind)
        assertNull(startFor(1, emptyList(), emptyList(), Grinder.entries, PROFILES))
    }

    @Test fun `targets are only for pouring over`() {
        val s = start(1, listOf(past(1, 15)), b = Brewer.Aeropress)
        assertTrue(s.profile.free); assertEquals(3, s.profile.id)
        assertTrue(startFor(1, emptyList(), listOf(Brewer.Moka), Grinder.entries, PROFILES.take(2))!!.profile.free)
        assertEquals(2, PROFILES.fitting(Brewer.V60, 2).id); assertEquals(1, PROFILES.fitting(Brewer.V60, 77).id)
    }

    @Test fun `best grind`() {
        assertEquals(setOf(16), bestGrinds(listOf(past(1, 16, Rating.Great), past(1, 16, Rating.Great), past(1, 15, Rating.Great))))
        assertEquals(setOf(15, 16), bestGrinds(listOf(past(1, 16, Rating.Great), past(1, 15, Rating.Great), past(1, 17, Rating.OK))))
        assertEquals(emptySet<Int>(), bestGrinds(listOf(past(1, 16, Rating.OK))))
    }
}
