package coffee.core

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Rules the pages go by. */
class PageRulesTest {
    private val day = LocalDate.of(2026, 12, 20)
    private fun bag(left: Int, frozen: LocalDate? = null, thawed: LocalDate? = null) = Bag(1, 1, 2500, 2500 - left, frozen = frozen, thawed = thawed)

    @Test fun `what can be done with a bag`() {
        assertTrue(bag(1).canSplit); assertFalse(bag(0).canSplit); assertTrue("still frozen", bag(500, day).canSplit); assertFalse("it was taken out", bag(500, day, day).canSplit)
        assertFalse(bag(100).asksBeforeEmpty); assertTrue(bag(101).asksBeforeEmpty); assertFalse(bag(50).maybeEmpty); assertTrue(bag(49).maybeEmpty); assertTrue(bag(-20).maybeEmpty)
        assertTrue(bag(2500).spare(null)); assertFalse("a brew is made from it", bag(2500).spare(1)); assertFalse(bag(2490).spare(null)); assertFalse(bag(2500, day).spare(null))
    }
    @Test fun `tea on the scale`() {
        fun hold(vararg t: Int) = t.fold(Hold()) { h, x -> h.read(x) }
        val none: Tea? = null
        assertEquals(OnScale(120, false, null), none.reads(hold(120, 120, 120, 120, 120), true))
        assertEquals("the cup was lifted", OnScale(-300, true, 120), none.reads(hold(120, 120, 120, 120, 120, -300), true)); assertFalse(none.reads(hold(-300), false).off)
        assertEquals("with the leaves that were tared away", 42, Tea(removed = 42).reads(hold(0, 0, 0, 0, 0), true).g); assertEquals(0, Tea(step = TeaStep.Water, removed = 42).reads(hold(0), true).g)
        assertFalse(Tea().reads(hold(500), true).cup); assertTrue(Tea().reads(hold(501), true).cup)
        assertEquals("2:41", teaClock(160.2)); assertEquals("+0:12", teaClock(-12.0))
    }
    @Test fun `changing a profile`() {
        val p = Profile(1, listOf(Pour(3.0, 30), Pour(6.0, 30), Pour(15.0, 75)))
        assertEquals(3.5, p.aim(0, 1).pours[0].times, 0.0); assertEquals("below the one after it", 5.5, p.aim(0, 40).pours[0].times, 0.0); assertEquals(.5, p.aim(0, -40).pours[0].times, 0.0); assertEquals("above the one before it", 6.5, p.aim(2, -40).pours[2].times, 0.0); assertEquals(20.0, p.aim(2, 40).pours[2].times, 0.0)
        assertEquals(35, p.time(1, 1).pours[1].seconds); assertEquals(5, p.time(1, -40).pours[1].seconds); assertEquals(600, p.time(1, 200).pours[1].seconds)
        val at = p.ending(1, true); assertEquals(Pour(6.0, 60, true), at.pours[1]); assertEquals("still as long", p.ends(), at.ends()); assertEquals(p, at.ending(1, false)); assertEquals("not before it began", 35, at.time(1, -40).pours[1].seconds)
        assertEquals(p.pours.drop(1), p.without(0).pours); assertEquals(Pour(18.0, 30), p.longer().pours.last()); assertEquals(Pour(3.0, 30), Profile(2, emptyList()).longer().pours.single())
    }
    @Test fun `what goes on`() {
        fun tea(t: Tea?, v: Double, left: Double = 60.0) = t.scene(v, left)
        assertEquals(Scene(Scene.What.Scale, 150.0, .5f, false), tea(null, 150.0)); assertFalse("the scale by itself has no target", tea(null, 900.0).there); assertTrue(tea(Tea(), 4.0).there)
        assertFalse(tea(Tea(step = TeaStep.Steep), 0.0, 1.0).there); assertTrue(tea(Tea(step = TeaStep.Steep), 0.0, 0.0).there); assertEquals(0f, tea(null, -20.0).full)
    }
    @Test fun `a second bag finishes the first`() {
        val b = Brew(1, "Kenya", 2, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 51, 60, 93, 10, emptySet(), null, parts = listOf(Part(1, 90)))
        assertNull("only a little was left", b.leftIn(Bag(1, 1, 2500, 2300))); assertEquals("so much must still be there", 410, b.leftIn(Bag(1, 1, 2500, 2000))); assertEquals("the one in use", 0, b.leftIn(Bag(2, 1, 100, 120)))
    }
}
