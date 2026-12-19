package eg.alaa.masareefy;

import android.app.Application;
import android.content.Context;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Calendar;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** When the app speaks up: the reminder he chose, and the midnight inventory. */
@RunWith(RobolectricTestRunner.class)
public class RemindersTest {

    private final Application app = RuntimeEnvironment.getApplication();

    @Before
    public void clean() {
        app.getSharedPreferences(Reminders.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
    }

    private static long at(int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void theReminderStartsOffWithNoTimes() {
        assertFalse("nothing fires until he turns it on", Reminders.on(app));
        assertTrue(Reminders.times(app).isEmpty());
        assertTrue("the inventory starts on, as he asked", Reminders.inventoryOn(app));
    }

    @Test
    public void turningItOnWithoutATimeIsRefused() {
        assertFalse(Reminders.setOn(app, true));
        assertFalse(Reminders.on(app));
    }

    @Test
    public void timesAreNormalisedSortedAndNeverDuplicated() {
        Reminders.addTime(app, "9:5");
        Reminders.addTime(app, "07:30");
        Reminders.addTime(app, "09:05");
        Reminders.addTime(app, "21:15");
        List<String> times = Reminders.times(app);
        assertEquals(3, times.size());
        assertEquals("07:30", times.get(0));
        assertEquals("09:05", times.get(1));
        assertEquals("21:15", times.get(2));
    }

    @Test
    public void nonsenseTimesAreRefused() {
        assertEquals("", Reminders.normalise("24:00"));
        assertEquals("", Reminders.normalise("12:60"));
        assertEquals("", Reminders.normalise(""));
        assertEquals("", Reminders.normalise("بعد الضهر"));
        assertEquals("00:00", Reminders.normalise("0:0"));
    }

    @Test
    public void theSwitchWorksOnceATimeExistsAndDiesWithTheLastOne() {
        Reminders.addTime(app, "20:00");
        assertTrue(Reminders.setOn(app, true));
        assertTrue(Reminders.on(app));
        Reminders.removeTime(app, "20:00");
        assertFalse("nothing left to fire", Reminders.on(app));
        assertTrue(Reminders.times(app).isEmpty());
    }

    @Test
    public void aTimeStillAheadFiresTodayAndOneBehindFiresTomorrow() {
        long eight = at(8, 0);
        assertEquals(at(9, 0), Reminders.nextAt("09:00", eight));
        long tomorrowSeven = at(7, 0) + 24L * 3600L * 1000L;
        assertEquals(tomorrowSeven, Reminders.nextAt("07:00", eight));
        // The exact moment already passed counts as gone, so it lands on tomorrow.
        assertEquals(at(8, 0) + 24L * 3600L * 1000L, Reminders.nextAt("08:00", eight));
    }

    @Test
    public void theInventoryFiresAtTheNextMidnight() {
        Calendar want = Calendar.getInstance();
        want.add(Calendar.DAY_OF_MONTH, 1);
        want.set(Calendar.HOUR_OF_DAY, 0);
        want.set(Calendar.MINUTE, 0);
        want.set(Calendar.SECOND, 0);
        want.set(Calendar.MILLISECOND, 0);
        assertEquals(want.getTimeInMillis(), Reminders.nextMidnight(at(23, 59)));
        // Just after midnight it is still the coming midnight, not the one that just passed.
        long justAfter = at(0, 3);
        long next = Reminders.nextMidnight(justAfter);
        assertTrue(next > justAfter);
        assertTrue(next - justAfter <= 24L * 3600L * 1000L);
    }

    @Test
    public void timesReadTheWayHeSaysThem() {
        assertEquals("9:05 ص", Reminders.label(app, "09:05"));
        assertEquals("9:30 م", Reminders.label(app, "21:30"));
        assertEquals("12:00 ص", Reminders.label(app, "00:00"));
        assertEquals("12:00 م", Reminders.label(app, "12:00"));
    }

    @Test
    public void theInventorySwitchCanBeTurnedOff() {
        Reminders.setInventoryOn(app, false);
        assertFalse(Reminders.inventoryOn(app));
        Reminders.setInventoryOn(app, true);
        assertTrue(Reminders.inventoryOn(app));
    }
}
