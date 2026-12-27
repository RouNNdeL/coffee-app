package coffee.app

import android.nfc.*
import coffee.app.data.*
import coffee.app.nfc.*
import coffee.core.*
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class TagsTest {
    private val day = LocalDate.of(2026, 12, 1)
    private fun bag(id: Long, coffee: Long, tag: String?, frozen: Boolean = false, empty: Boolean = false) = Bag(id, coffee, 2500, 0, day, if (frozen) day else null, null, if (empty) day else null, tag, id)
    private val lib = Library(listOf(CoffeeView(Coffee(1, "Kenya"), listOf(bag(1, 1, "A"), bag(2, 1, "B"), bag(3, 1, "C", frozen = true), bag(4, 1, "D", empty = true)), emptyList()), CoffeeView(Coffee(2, "Brazil"), listOf(bag(5, 2, "E")), emptyList())), loaded = true)
    private val beans = Brew(1, "Kenya", 1, Brewer.V60, Grinder.Ode2, Profile.defaults[0], 16, 60, 93, step = Step.Beans)

    @Test fun `what a scan does`() {
        assertEquals(1L, (route("A", lib, null) as TagAction.Show).bag.id)
        (route("C", lib, null) as TagAction.Show).bag.run { assertEquals(3L, id); assertTrue(isFrozen) }
        assertEquals(TagAction.Unknown("D"), route("D", lib, null)); assertEquals(TagAction.Unknown("Z"), route("Z", lib, null)); assertEquals(TagAction.Unknown(null), route(null, lib, null))
    }
    @Test fun `during a brew only a second open bag of the same coffee counts`() {
        assertEquals(2L, (route("B", lib, beans) as TagAction.SecondBag).bag.id)
        assertTrue(route("A", lib, beans) is TagAction.Show); assertTrue(route("C", lib, beans) is TagAction.Show); assertTrue(route("E", lib, beans) is TagAction.Show)
        assertTrue(route("B", lib, beans.copy(step = Step.Heat)) is TagAction.Show)
    }
    @Test fun `a tag that comes before the app listens waits, once`() = kotlinx.coroutines.test.runTest(kotlinx.coroutines.test.UnconfinedTestDispatcher()) {
        val d = coffee.app.nfc.TagDesk(); val got = mutableListOf<String?>(); d.send(coffee.app.nfc.Scan("A", false))
        val one = launch { d.others.collect { got += it.id } }; assertEquals(listOf<String?>("A"), got)
        d.send(coffee.app.nfc.Scan("B", false)); d.send(coffee.app.nfc.Scan("C", true)); assertEquals(listOf<String?>("A", "B"), got); one.cancel()
        val two = launch { d.others.collect { got += it.id } }; assertEquals("not again", listOf<String?>("A", "B"), got); two.cancel()
    }
    @Test fun `the id survives the tag, and fits the smallest one`() {
        val id = TagIo.newId(); val m = TagIo.message(id)
        assertEquals(id, TagIo.id(NdefMessage(m.toByteArray()))); assertTrue(m.byteArrayLength < 137)
        assertNull(TagIo.id(null)); assertNull(TagIo.id(NdefMessage(NdefRecord.createUri("https://example.com"))))
        assertEquals(200, List(200) { TagIo.newId() }.toSet().size)
    }
}
