package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.content.pm.PackageManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Switch;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowActivity;

/**
 * The reminder on a phone that has to be asked: from Android 13 the app cannot post a notification
 * until he allows it, so the switch may not say on before the permission is there. The emulator
 * image is Android 11, where the permission is granted at install and nothing has to be asked, so
 * this is the only place the asking path can be proven.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ReminderPermissionTest {

    private static final String POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";

    private final Application app = RuntimeEnvironment.getApplication();

    @Before
    public void clean() {
        app.getSharedPreferences(Reminders.PREFS, Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** The switch that carries this label, wherever it sits in the screen. */
    private static Switch switchLabelled(View root, String label) {
        if (root instanceof Switch && label.contentEquals(((TextView) root).getText())) {
            return (Switch) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                Switch found = switchLabelled(group.getChildAt(i), label);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    public void turningTheReminderOnAsksForNotifications() {
        Reminders.addTime(app, "09:00");
        ActivityController<ReminderActivity> controller =
                Robolectric.buildActivity(ReminderActivity.class).setup();
        Switch toggle = switchLabelled(controller.get().getWindow().getDecorView(), "نبّهني في الأوقات دي");
        assertNotNull("the reminder switch is on the screen", toggle);

        toggle.setChecked(true);

        ShadowActivity.PermissionsRequest request =
                org.robolectric.Shadows.shadowOf(controller.get()).getLastRequestedPermission();
        assertNotNull("turning the reminder on asks the system for permission", request);
        assertEquals(1, request.requestedPermissions.length);
        assertEquals(POST_NOTIFICATIONS, request.requestedPermissions[0]);
    }

    @Test
    public void aRefusalLeavesTheReminderOffAndKeepsHisTimes() {
        Reminders.addTime(app, "09:00");
        Reminders.addTime(app, "21:30");
        ActivityController<ReminderActivity> controller =
                Robolectric.buildActivity(ReminderActivity.class).setup();
        Switch toggle = switchLabelled(controller.get().getWindow().getDecorView(), "نبّهني في الأوقات دي");
        assertNotNull(toggle);

        toggle.setChecked(true);
        assertTrue("with a time chosen the reminder is on until the system answers", Reminders.on(app));

        controller.get().onRequestPermissionsResult(71, new String[]{POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_DENIED});

        assertFalse("a refused permission leaves no reminder promised", Reminders.on(app));
        assertFalse("and the switch goes back off with it", toggle.isChecked());
        assertEquals(2, Reminders.times(app).size());
        assertTrue(Reminders.times(app).contains("09:00"));
        assertTrue(Reminders.times(app).contains("21:30"));
    }

    @Test
    public void turningTheInventoryOnAsksForNotificationsToo() {
        Reminders.setInventoryOn(app, false);
        ActivityController<ReminderActivity> controller =
                Robolectric.buildActivity(ReminderActivity.class).setup();
        Switch inventory = switchLabelled(controller.get().getWindow().getDecorView(),
                "نبّهني بجرد الكاش كل يوم 12 بالليل");
        assertNotNull("the inventory switch is on the screen", inventory);

        inventory.setChecked(true);

        ShadowActivity.PermissionsRequest request =
                org.robolectric.Shadows.shadowOf(controller.get()).getLastRequestedPermission();
        assertNotNull("turning the inventory on asks the system too", request);
        assertEquals(POST_NOTIFICATIONS, request.requestedPermissions[0]);
    }

    @Test
    public void aRefusalLeavesTheInventoryOffAndTheRestOfHisSettingsAlone() {
        Reminders.setInventoryOn(app, false);
        Reminders.addTime(app, "09:00");
        ActivityController<ReminderActivity> controller =
                Robolectric.buildActivity(ReminderActivity.class).setup();
        Switch inventory = switchLabelled(controller.get().getWindow().getDecorView(),
                "نبّهني بجرد الكاش كل يوم 12 بالليل");
        assertNotNull(inventory);

        inventory.setChecked(true);
        controller.get().onRequestPermissionsResult(72, new String[]{POST_NOTIFICATIONS},
                new int[]{PackageManager.PERMISSION_DENIED});

        assertFalse("a refused permission leaves the inventory switch off", Reminders.inventoryOn(app));
        assertFalse("and the switch itself goes back off", inventory.isChecked());
        assertEquals("his reminder times are untouched", 1, Reminders.times(app).size());
    }
}
