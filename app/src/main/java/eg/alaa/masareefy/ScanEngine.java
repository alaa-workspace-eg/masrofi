package eg.alaa.masareefy;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Reads the bank messages already on the phone for a period he picks. Nothing leaves the device. */
public final class ScanEngine {

    public static final int SINCE_LAST = 0;
    public static final int TODAY = 1;
    public static final int THREE = 2;
    public static final int WEEK = 3;
    public static final int MONTH = 4;
    public static final int FROM = 5;

    public static final String[] LABELS = {"من آخر فحص", "اليوم", "٣ أيام", "أسبوع", "شهر", "من تاريخ"};

    private static final String PREFS = "masrofi";
    private static final String KEY_LAST = "last_scan_at";

    /** The messages the last scan could not make sense of, so the line can show them. */
    public static final List<String> LAST_BAD = new ArrayList<String>();

    private ScanEngine() {
    }

    public static long lastScan(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_LAST, 0L);
    }

    private static void setLastScan(Context c, long at) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_LAST, at).apply();
    }

    public static long sinceFor(Context c, int chip, long fromMillis) {
        if (chip == FROM && fromMillis > 0) {
            return fromMillis;
        }
        if (chip == SINCE_LAST) {
            long last = lastScan(c);
            if (last > 0) {
                return last;
            }
            chip = MONTH;
        }
        Calendar t = Calendar.getInstance();
        t.set(Calendar.HOUR_OF_DAY, 0);
        t.set(Calendar.MINUTE, 0);
        t.set(Calendar.SECOND, 0);
        t.set(Calendar.MILLISECOND, 0);
        if (chip == TODAY) {
            return t.getTimeInMillis();
        }
        if (chip == THREE) {
            t.add(Calendar.DAY_OF_MONTH, -2);
            return t.getTimeInMillis();
        }
        if (chip == WEEK) {
            t.add(Calendar.DAY_OF_MONTH, -6);
            return t.getTimeInMillis();
        }
        t.add(Calendar.MONTH, -1);
        return t.getTimeInMillis();
    }

    /** Bank-looking messages in the range, before parsing. */
    public static List<String[]> messages(Context c, long since) {
        List<String[]> out = new ArrayList<String[]>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(Uri.parse("content://sms/inbox"),
                    new String[]{"address", "body", "date"}, "date>=?",
                    new String[]{String.valueOf(since)}, "date ASC");
            while (cur != null && cur.moveToNext()) {
                String body = cur.getString(1);
                if (!SmsSettings.matches(c, body)) {
                    continue;
                }
                String addr = cur.getString(0);
                out.add(new String[]{addr == null ? "" : addr, body == null ? "" : body,
                        String.valueOf(cur.getLong(2))});
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) {
                cur.close();
            }
        }
        return out;
    }

    /** Reads the range and stores what it understands. Returns read, recorded, unreadable. */
    public static int[] run(Context c, long since) {
        List<String[]> msgs = messages(c, since);
        ExpenseDb db = new ExpenseDb(c);
        SmsParser parser = SmsParser.from(c);
        int made = 0;
        int dupes = 0;
        LAST_BAD.clear();
        try {
            for (int i = 0; i < msgs.size(); i++) {
                String[] m = msgs.get(i);
                long when;
                try {
                    when = Long.parseLong(m[2]);
                } catch (Exception e) {
                    when = System.currentTimeMillis();
                }
                int status = SmsIngest.storeStatus(c, db, parser, m[0], m[1], when, true);
                if (status == SmsIngest.STORED) {
                    made++;
                } else if (status == SmsIngest.DUPLICATE) {
                    dupes++;
                } else if (status == SmsIngest.UNPARSED) {
                    LAST_BAD.add(m[1]);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            db.close();
        }
        setLastScan(c, System.currentTimeMillis());
        return new int[]{msgs.size(), made, LAST_BAD.size(), dupes};
    }
}
