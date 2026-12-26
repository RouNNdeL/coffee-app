package coffee.app

import android.app.*
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coffee.app.brew.*
import coffee.app.data.*
import coffee.core.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*

@RunWith(RobolectricTestRunner::class)
class ReminderTest {
    private val c: Context = ApplicationProvider.getApplicationContext(); private val r = Reminder(c)
    private val alarms get() = Shadows.shadowOf(c.getSystemService(AlarmManager::class.java)).scheduledAlarms.size
    private val shown get() = c.getSystemService(NotificationManager::class.java).activeNotifications.count { it.id == Reminder.NOTE }
    private fun brew(id: Long) = BrewRow(id, 1, System.currentTimeMillis(), Brewer.V60, Grinder.Ode2, 16, Profile.defaults[0], 150, 5, null, 60, 60, false, 93, 92, 125.0, 2230, false, emptyList(), 20, false)
    @Before fun channels() = Channels.create(c)

    @Test fun `rating an older brew leaves the newest one's reminder alone`() {
        r.plan(brew(7), "Kenya", 10); assertEquals(1, alarms)
        r.cancel(3); assertEquals("still planned", 1, alarms); r.cancel(7); assertEquals(0, alarms)
        r.show(7, "Kenya"); assertEquals(1, shown); r.cancel(3); assertEquals("still there", 1, shown); r.cancel(7); assertEquals(0, shown)
    }
    @Test fun `only the newest brew has one coming`() {
        r.plan(brew(7), "Kenya", 10); r.plan(brew(8), "Brazil", 10); assertEquals(1, alarms); r.cancel(7); assertEquals(1, alarms); r.cancel(8); assertEquals(0, alarms)
        r.plan(brew(9), "Kenya", null); assertEquals(0, alarms)
    }
}
