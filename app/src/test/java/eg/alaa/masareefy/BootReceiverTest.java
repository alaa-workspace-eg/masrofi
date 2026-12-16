package eg.alaa.masareefy;

import android.app.AlarmManager;
import android.app.Application;
import android.content.Context;
import android.content.Intent;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;

import static org.junit.Assert.assertEquals;

/** A reboot wipes the alarms; the boot receiver puts them back, and only the ones he has on. */
@RunWith(RobolectricTestRunner.class)
public class BootReceiverTest {

    private final Application app = RuntimeEnvironment.getApplication();

    @Before
    public void clean() {
        app.getSharedPreferences(Reminders.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
        Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().clear();
    }

    private int alarms() {
        return Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().size();
    }

    private void boot(String action) {
        BootReceiver receiver = new BootReceiver();
        receiver.onReceive(app, new Intent(action));
    }

    @Test
    public void aBootBringsBackTheMidnightInventory() {
        assertEquals(0, alarms());
        boot(Intent.ACTION_BOOT_COMPLETED);
        assertEquals("the inventory starts on, so one alarm comes back", 1, alarms());
    }

    @Test
    public void aBootBringsBackEveryTimeHeChose() {
        Reminders.addTime(app, "09:00");
        Reminders.addTime(app, "21:30");
        Reminders.setOn(app, true);
        Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().clear();
        boot(Intent.ACTION_BOOT_COMPLETED);
        assertEquals("two chosen times plus the midnight inventory", 3, alarms());
    }

    @Test
    public void nothingComesBackWhenEverythingIsOff() {
        Reminders.setInventoryOn(app, false);
        Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().clear();
        boot(Intent.ACTION_BOOT_COMPLETED);
        assertEquals(0, alarms());
    }

    @Test
    public void anAppUpdateRearmsTheSameWayARebootDoes() {
        Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().clear();
        boot(Intent.ACTION_MY_PACKAGE_REPLACED);
        assertEquals(1, alarms());
    }

    @Test
    public void someOtherBroadcastChangesNothing() {
        Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                .getScheduledAlarms().clear();
        boot(Intent.ACTION_TIME_CHANGED);
        assertEquals(0, alarms());
    }

    @Test
    public void theInventoryAlarmLandsOnTheNextMidnight() {
        long before = System.currentTimeMillis();
        boot(Intent.ACTION_BOOT_COMPLETED);
        java.util.List<org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm> all =
                Shadows.shadowOf((AlarmManager) app.getSystemService(Context.ALARM_SERVICE))
                        .getScheduledAlarms();
        assertEquals(1, all.size());
        assertEquals(Reminders.nextMidnight(before), all.get(0).triggerAtTime);
    }
}
