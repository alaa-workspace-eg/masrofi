package eg.alaa.masareefy;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Fires the app's own alarms: the reminder he chose, and the midnight inventory. Each one re-arms
 * itself afterwards, so a phone that is never opened still gets tomorrow's alarm.
 */
public class NotifyReceiver extends BroadcastReceiver {

    static final String EXTRA_KIND = "kind";
    static final String EXTRA_TIME = "time";
    static final String KIND_REMINDER = "reminder";
    static final String KIND_INVENTORY = "inventory";
    static final String KIND_ROSCA = "rosca";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String kind = intent.getStringExtra(EXTRA_KIND);
        try {
            if (KIND_REMINDER.equals(kind)) {
                if (Reminders.on(context)) {
                    Notify.post(context, Notify.ID_REMINDER,
                            context.getString(R.string.notify_reminder_title),
                            context.getString(R.string.notify_reminder_body),
                            MainActivity.class);
                }
            } else if (KIND_ROSCA.equals(kind)) {
                boolean due = false;
                ExpenseDb db = new ExpenseDb(context);
                try {
                    due = !db.roscaDue(System.currentTimeMillis()).isEmpty();
                } finally {
                    db.close();
                }
                if (due) {
                    Notify.post(context, Notify.ID_ROSCA,
                            context.getString(R.string.notify_rosca_title),
                            context.getString(R.string.notify_rosca_body),
                            RoscaActivity.class);
                }
            } else if (KIND_INVENTORY.equals(kind)) {
                if (Reminders.inventoryOn(context)) {
                    ExpenseDb db = new ExpenseDb(context);
                    boolean pending;
                    String day;
                    try {
                        long now = System.currentTimeMillis();
                        pending = CashInventory.pending(db, now);
                        day = CashInventory.lastEndedDay(now);
                    } finally {
                        db.close();
                    }
                    if (pending) {
                        Notify.post(context, Notify.ID_INVENTORY,
                                context.getString(R.string.notify_inventory_title),
                                context.getString(R.string.notify_inventory_body,
                                        CashInventory.label(day)),
                                MainActivity.class);
                    }
                }
            }
        } finally {
            // Whatever happened above, the next one is armed before this process goes away.
            Reminders.scheduleAll(context);
        }
    }
}
