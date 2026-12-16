package eg.alaa.masareefy;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

/**
 * When the app is allowed to speak up. The expense reminder starts off and stays silent until he
 * turns it on and picks his own times; the midnight inventory is on unless he turns it off. No
 * default time and no default count exist for the reminder, so nothing can fire by accident.
 */
final class Reminders {

    static final String PREFS = "masrofi";
    private static final String KEY_ON = "reminder_on";
    private static final String KEY_TIMES = "reminder_times";
    private static final String KEY_INVENTORY = "inventory_on";
    private static final String KEY_ASKED = "notify_asked";
    private static final String KEY_ALARM_PREFIX = "alarm_";

    /** Reminder slots start here, so each chosen time has its own alarm and its own identity. */
    private static final int SLOT_BASE = 1000;
    private static final int INVENTORY_SLOT = 2000;
    private static final int ROSCA_SLOT = 3000;
    private static final long WINDOW = 10L * 60L * 1000L;

    private Reminders() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean on(Context c) {
        return prefs(c).getBoolean(KEY_ON, false);
    }

    /** Turning it on with no times chosen would be a promise the app cannot keep, so it refuses. */
    static boolean setOn(Context c, boolean on) {
        if (on && times(c).isEmpty()) {
            return false;
        }
        prefs(c).edit().putBoolean(KEY_ON, on).apply();
        scheduleAll(c);
        return true;
    }

    static boolean inventoryOn(Context c) {
        return prefs(c).getBoolean(KEY_INVENTORY, true);
    }

    static void setInventoryOn(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_INVENTORY, on).apply();
        scheduleAll(c);
    }

    static boolean askedBefore(Context c) {
        return prefs(c).getBoolean(KEY_ASKED, false);
    }

    static void markAsked(Context c) {
        prefs(c).edit().putBoolean(KEY_ASKED, true).apply();
    }

    /** The times he picked, "HH:mm", earliest first, never duplicated. */
    static List<String> times(Context c) {
        String raw = prefs(c).getString(KEY_TIMES, "");
        List<String> out = new ArrayList<String>();
        if (raw == null) {
            return out;
        }
        String[] parts = raw.split(",");
        for (int i = 0; i < parts.length; i++) {
            String t = normalise(parts[i]);
            if (t.length() > 0 && !out.contains(t)) {
                out.add(t);
            }
        }
        Collections.sort(out);
        return out;
    }

    static void addTime(Context c, String hhmm) {
        String t = normalise(hhmm);
        if (t.length() == 0) {
            return;
        }
        List<String> all = times(c);
        if (!all.contains(t)) {
            all.add(t);
        }
        save(c, all);
    }

    static void removeTime(Context c, String hhmm) {
        List<String> all = times(c);
        all.remove(normalise(hhmm));
        save(c, all);
    }

    private static void save(Context c, List<String> all) {
        Collections.sort(all);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(all.get(i));
        }
        prefs(c).edit().putString(KEY_TIMES, sb.toString()).apply();
        // The last time removed takes the switch with it: nothing left to fire.
        if (all.isEmpty()) {
            prefs(c).edit().putBoolean(KEY_ON, false).apply();
        }
        scheduleAll(c);
    }

    /** "9:5", "09:05" and "٩:٠٥" all become "09:05"; anything else is empty. */
    static String normalise(String in) {
        if (in == null) {
            return "";
        }
        String s = Fmt.latin(in.trim());
        int colon = s.indexOf(':');
        if (colon <= 0) {
            return "";
        }
        try {
            int h = Integer.parseInt(s.substring(0, colon).trim());
            int m = Integer.parseInt(s.substring(colon + 1).trim());
            if (h < 0 || h > 23 || m < 0 || m > 59) {
                return "";
            }
            return (h < 10 ? "0" : "") + h + ":" + (m < 10 ? "0" : "") + m;
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** The next moment that time comes round, today if it is still ahead, tomorrow otherwise. */
    static long nextAt(String hhmm, long now) {
        String t = normalise(hhmm);
        if (t.length() == 0) {
            return 0L;
        }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(t.substring(0, 2)));
        c.set(Calendar.MINUTE, Integer.parseInt(t.substring(3)));
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= now) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return c.getTimeInMillis();
    }

    /** The next midnight, when the day that just ended is ready to be counted. */
    static long nextMidnight(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /**
     * Re-arms everything from scratch: one alarm per chosen time when the reminder is on, and the
     * midnight one when the inventory is on. Called on every app open, so an alarm the system
     * dropped (a reboot, a force stop) comes back the next time he looks at the app.
     */
    static void scheduleAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) {
            return;
        }
        long now = System.currentTimeMillis();
        List<String> slots = times(c);
        boolean on = on(c);
        for (int i = 0; i < slots.size(); i++) {
            PendingIntent pi = intentFor(c, SLOT_BASE + i, NotifyReceiver.KIND_REMINDER, slots.get(i));
            am.cancel(pi);
            if (!on) {
                continue;
            }
            long at = nextAt(slots.get(i), now);
            setWindow(am, at, pi);
            prefs(c).edit().putLong(KEY_ALARM_PREFIX + i, at).apply();
        }
        // Slots he removed must not keep firing from an older install of this list.
        for (int i = slots.size(); i < slots.size() + 8; i++) {
            am.cancel(intentFor(c, SLOT_BASE + i, NotifyReceiver.KIND_REMINDER, ""));
        }
        PendingIntent inv = intentFor(c, INVENTORY_SLOT, NotifyReceiver.KIND_INVENTORY, "");
        am.cancel(inv);
        if (inventoryOn(c)) {
            setWindow(am, nextMidnight(now), inv);
        }
        // His turn in a جمعية is a date, not a clock time: one alarm on the day he named, and it
        // re-arms itself for the next turn after he deals with this one.
        PendingIntent rosca = intentFor(c, ROSCA_SLOT, NotifyReceiver.KIND_ROSCA, "");
        am.cancel(rosca);
        long payout = nextPayoutAt(c);
        if (payout > 0) {
            setWindow(am, Math.max(payout, now + 60L * 1000L), rosca);
        }
    }

    /** The soonest جمعية turn still to come, or 0. Kept here so a boot can re-arm it too. */
    private static long nextPayoutAt(Context c) {
        ExpenseDb db = null;
        try {
            db = new ExpenseDb(c);
            return db.nextRoscaPayoutAt();
        } catch (Throwable ignored) {
            return 0L;
        } finally {
            if (db != null) {
                db.close();
            }
        }
    }

    private static void setWindow(AlarmManager am, long at, PendingIntent pi) {
        if (at <= 0) {
            return;
        }
        try {
            am.setWindow(AlarmManager.RTC_WAKEUP, at, WINDOW, pi);
        } catch (Throwable ignored) {
            // A device that refuses the window still gets the alarm on the next app open.
        }
    }

    private static PendingIntent intentFor(Context c, int slot, String kind, String time) {
        Intent i = new Intent(c, NotifyReceiver.class);
        i.setAction(kind + ":" + slot);
        i.putExtra(NotifyReceiver.EXTRA_KIND, kind);
        i.putExtra(NotifyReceiver.EXTRA_TIME, time);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(c, slot, i, flags);
    }

    /** «٩:٠٠ م»: the time as he reads it, Arabic-Indic digits. */
    static String label(Context c, String hhmm) {
        String t = normalise(hhmm);
        if (t.length() == 0) {
            return "";
        }
        int h = Integer.parseInt(t.substring(0, 2));
        int m = Integer.parseInt(t.substring(3));
        int hour12 = h % 12 == 0 ? 12 : h % 12;
        String suffix = h < 12 ? c.getString(R.string.time_am) : c.getString(R.string.time_pm);
        return Fmt.digits(hour12 + ":" + (m < 10 ? "0" : "") + m) + " " + suffix;
    }
}
