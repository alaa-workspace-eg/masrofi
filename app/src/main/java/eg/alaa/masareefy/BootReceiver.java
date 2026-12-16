package eg.alaa.masareefy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * A reboot and an app update both wipe the alarms the app set. This puts them back without waiting
 * for him to open the app, so the midnight inventory and his reminder survive a phone restart.
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        try {
            Notify.channel(context);
            Reminders.scheduleAll(context);
        } catch (Throwable ignored) {
            // A boot that cannot re-arm must never take the process down with it.
        }
    }
}
