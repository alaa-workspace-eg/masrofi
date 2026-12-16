package eg.alaa.masareefy;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * يوم القبض: the day the salary actually lands.
 *
 * The base is the 25th. From there the day walks backwards over the days money cannot land: Friday
 * and Saturday, an official holiday, and the working day that sits immediately before a holiday.
 * The result is shown for this month and the next, so the movement is visible rather than implied.
 *
 * The holiday list is fixed official days only, per year, and he can edit it. Islamic holidays are
 * deliberately absent: they are announced late and shift every year, so guessing them would put a
 * wrong date on his screen with confidence. The screen says so instead.
 */
public final class Payday {

    public static final int BASE_DAY = 25;

    /** The fixed Egyptian official holidays. Nothing here moves from year to year. */
    public static final String[] SEED_HOLIDAYS = {
            "2026-01-07", "2026-01-25", "2026-04-25", "2026-05-01", "2026-06-30",
            "2026-07-23", "2026-10-06",
            "2027-01-07", "2027-01-25", "2027-04-25", "2027-05-01", "2027-06-30",
            "2027-07-23", "2027-10-06",
            "2028-01-07", "2028-01-25", "2028-04-25", "2028-05-01", "2028-06-30",
            "2028-07-23", "2028-10-06"
    };

    public static class Result {
        public int year;
        public int month;
        public int day;
        public long atMs;
        /** True when the day moved off the 25th. */
        public boolean moved;
        /** The day the walk started from, for the line that explains the move. */
        public int baseDay = BASE_DAY;
    }

    private Payday() {
    }

    /** The payday for one month: the 25th, walked back to a day money can actually land. */
    public static Result of(int year, int month, int baseDay, Set<String> holidays) {
        Calendar c = Calendar.getInstance();
        c.set(year, month, 1, 12, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        int last = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        int day = Math.min(Math.max(baseDay, 1), last);
        c.set(Calendar.DAY_OF_MONTH, day);
        int guard = 0;
        while (guard++ < 12 && !working(c, holidays)) {
            c.add(Calendar.DAY_OF_MONTH, -1);
        }
        Result r = new Result();
        r.year = c.get(Calendar.YEAR);
        r.month = c.get(Calendar.MONTH);
        r.day = c.get(Calendar.DAY_OF_MONTH);
        r.atMs = c.getTimeInMillis();
        r.baseDay = baseDay;
        r.moved = r.day != day;
        return r;
    }

    /** Friday and Saturday are the weekend; a listed holiday is closed too. */
    public static boolean working(Calendar c, Set<String> holidays) {
        int dow = c.get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.FRIDAY || dow == Calendar.SATURDAY) {
            return false;
        }
        return holidays == null || !holidays.contains(key(c));
    }

    public static String key(Calendar c) {
        return String.format(java.util.Locale.US, "%04d-%02d-%02d",
                Integer.valueOf(c.get(Calendar.YEAR)),
                Integer.valueOf(c.get(Calendar.MONTH) + 1),
                Integer.valueOf(c.get(Calendar.DAY_OF_MONTH)));
    }

    /** The holiday list in force: his edited one, or the seed when he has not touched it. */
    public static Set<String> holidays(ExpenseDb db) {
        Set<String> out = new HashSet<String>();
        String raw = db.setting("official_holidays", null);
        if (raw == null || raw.length() < 2) {
            for (int i = 0; i < SEED_HOLIDAYS.length; i++) {
                out.add(SEED_HOLIDAYS[i]);
            }
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String d = arr.optString(i, "").trim();
                if (d.length() == 10) {
                    out.add(d);
                }
            }
        } catch (Exception e) {
            for (int i = 0; i < SEED_HOLIDAYS.length; i++) {
                out.add(SEED_HOLIDAYS[i]);
            }
        }
        return out;
    }

    public static void saveHolidays(ExpenseDb db, List<String> days) {
        JSONArray arr = new JSONArray();
        for (int i = 0; days != null && i < days.size(); i++) {
            String d = days.get(i) == null ? "" : days.get(i).trim();
            if (d.length() == 10) {
                arr.put(d);
            }
        }
        db.setSetting("official_holidays", arr.toString());
    }

    /** A payday he set by hand for one month, as {"2026-11": 28}. */
    private static org.json.JSONObject overrideMap(ExpenseDb db) {
        String raw = db == null ? null : db.setting("payday_overrides", null);
        if (raw == null || raw.length() < 2) {
            return new org.json.JSONObject();
        }
        try {
            return new org.json.JSONObject(raw);
        } catch (Exception e) {
            return new org.json.JSONObject();
        }
    }

    private static String monthKey(int year, int month) {
        return String.format(java.util.Locale.US, "%04d-%02d", Integer.valueOf(year),
                Integer.valueOf(month + 1));
    }

    /** The day the walk starts from for that month: his own number when he set one. */
    public static int baseDayFor(ExpenseDb db, int year, int month) {
        int day = overrideMap(db).optInt(monthKey(year, month), 0);
        return day >= 1 && day <= 31 ? day : BASE_DAY;
    }

    public static boolean overridden(ExpenseDb db, int year, int month) {
        return overrideMap(db).optInt(monthKey(year, month), 0) > 0;
    }

    public static void setOverride(ExpenseDb db, int year, int month, int day) {
        org.json.JSONObject map = overrideMap(db);
        try {
            if (day <= 0) {
                map.remove(monthKey(year, month));
            } else {
                map.put(monthKey(year, month), Math.min(31, day));
            }
        } catch (Exception ignored) {
        }
        db.setSetting("payday_overrides", map.toString());
    }

    /** That month's payday, with his own day when he set one. */
    public static Result of(ExpenseDb db, int year, int month) {
        return of(year, month, baseDayFor(db, year, month), holidays(db));
    }

    /** True when the month he is looking at starts on his payday rather than on the 1st. */
    public static boolean monthFromPayday(ExpenseDb db) {
        return "1".equals(db.setting("month_from_payday", "1"));
    }

    public static void setMonthFromPayday(ExpenseDb db, boolean fromPayday) {
        db.setSetting("month_from_payday", fromPayday ? "1" : "0");
    }

    /** This month's payday and next month's, for the line that shows the day moving. */
    public static List<Result> thisAndNext(ExpenseDb db, Calendar today) {
        Set<String> hol = holidays(db);
        List<Result> out = new ArrayList<Result>();
        Calendar c = (Calendar) today.clone();
        out.add(of(c.get(Calendar.YEAR), c.get(Calendar.MONTH),
                baseDayFor(db, c.get(Calendar.YEAR), c.get(Calendar.MONTH)), hol));
        c.add(Calendar.MONTH, 1);
        out.add(of(c.get(Calendar.YEAR), c.get(Calendar.MONTH), BASE_DAY, hol));
        return out;
    }
}
