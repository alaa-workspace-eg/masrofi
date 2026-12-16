package eg.alaa.masareefy;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.List;

/**
 * تنبيه المصروف: off until he turns it on, and then only at the times he adds. The midnight
 * inventory has its own switch because it is the one that starts on.
 */
public class ReminderActivity extends Activity {

    /** The one thing this screen asks the system for: permission to post his reminders. */
    private static final int REQ_NOTIFY = 71;
    /** The same ask for the midnight inventory, kept separate so a refusal answers its own switch. */
    private static final int REQ_NOTIFY_INVENTORY = 72;

    private LinearLayout list;
    private TextView empty;
    private Switch toggle;
    private Switch invSwitch;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, getString(R.string.reminder_title)));
        Ui.add(root, Ui.muted(this, getString(R.string.reminder_intro)), 8);

        LinearLayout card = Ui.card(this);
        toggle = new Switch(this);
        toggle.setText(getString(R.string.reminder_on));
        toggle.setTextSize(15);
        toggle.setChecked(Reminders.on(this));
        toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean on) {
                if (on && !Reminders.setOn(ReminderActivity.this, true)) {
                    // No times yet: say so instead of promising a reminder that cannot fire.
                    button.setChecked(false);
                    Ui.toast(ReminderActivity.this, getString(R.string.reminder_need_time));
                    return;
                }
                if (on && !Notify.allowed(ReminderActivity.this)) {
                    // The switch may not say on while the system would drop every notification.
                    // Ask here, on the screen where he is making the promise, and let the answer
                    // decide in onRequestPermissionsResult. His times are kept either way.
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFY);
                    return;
                }
                Reminders.setOn(ReminderActivity.this, on);
            }
        });
        Ui.add(card, toggle, 0);

        empty = Ui.muted(this, getString(R.string.reminder_no_times));
        Ui.add(card, empty, 10);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        Ui.add(card, list, 6);

        Ui.add(card, Ui.primary(this, getString(R.string.reminder_add_time),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickTime();
                    }
                }), 12);
        Ui.add(root, card, 14);

        LinearLayout inv = Ui.card(this);
        invSwitch = new Switch(this);
        invSwitch.setText(getString(R.string.inventory_on));
        invSwitch.setTextSize(15);
        invSwitch.setChecked(Reminders.inventoryOn(this));
        invSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean on) {
                if (on && !Notify.allowed(ReminderActivity.this)) {
                    // Same rule as the reminder above: no switch may promise a notification the
                    // system would drop. The answer is handled in onRequestPermissionsResult.
                    requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},
                            REQ_NOTIFY_INVENTORY);
                    return;
                }
                Reminders.setInventoryOn(ReminderActivity.this, on);
            }
        });
        Ui.add(inv, invSwitch, 0);
        Ui.add(inv, Ui.muted(this, getString(R.string.inventory_on_hint)), 8);
        Ui.add(root, inv, 12);

        render();
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] granted) {
        super.onRequestPermissionsResult(code, permissions, granted);
        if (code == REQ_NOTIFY_INVENTORY) {
            if (Notify.allowed(this)) {
                return;
            }
            // Refused: the inventory switch goes back off, and everything else he set stays put.
            Reminders.setInventoryOn(this, false);
            if (invSwitch != null) {
                invSwitch.setChecked(false);
            }
            Ui.toast(this, getString(R.string.reminder_need_permission));
            return;
        }
        if (code != REQ_NOTIFY) {
            return;
        }
        if (Notify.allowed(this)) {
            return;
        }
        // He said no. The reminder goes back off and his times stay exactly as he left them, so
        // turning it on later costs him one tap, not re-entering them.
        Reminders.setOn(this, false);
        if (toggle != null) {
            toggle.setChecked(false);
        }
        Ui.toast(this, getString(R.string.reminder_need_permission));
    }

    private void pickTime() {
        java.util.Calendar now = java.util.Calendar.getInstance();
        TimePickerDialog dlg = new TimePickerDialog(this,
                new TimePickerDialog.OnTimeSetListener() {
                    @Override
                    public void onTimeSet(TimePicker view, int hour, int minute) {
                        String t = (hour < 10 ? "0" : "") + hour + ":" + (minute < 10 ? "0" : "") + minute;
                        Reminders.addTime(ReminderActivity.this, t);
                        render();
                    }
                }, now.get(java.util.Calendar.HOUR_OF_DAY), now.get(java.util.Calendar.MINUTE), false);
        dlg.show();
    }

    private void render() {
        if (list == null) {
            return;
        }
        list.removeAllViews();
        List<String> times = Reminders.times(this);
        empty.setVisibility(times.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < times.size(); i++) {
            final String t = times.get(i);
            LinearLayout row = Ui.rowItem(this, Reminders.label(this, t), getString(R.string.reminder_remove),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            Reminders.removeTime(ReminderActivity.this, t);
                            render();
                            toggle.setChecked(Reminders.on(ReminderActivity.this));
                        }
                    });
            list.addView(row);
        }
        Fonts.apply(list);
    }
}
