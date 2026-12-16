package eg.alaa.masareefy;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The midnight cash inventory. At midnight the day that just ended is asked about, the app's own
 * cash figure is shown beside what he counts, and the difference is his to decide. Nothing here
 * adjusts a balance or posts an expense; a count is a record of what he saw, not a correction.
 */
public final class CashInventory {

    private CashInventory() {
    }

    /** The day that ended at the last midnight. At 00:05 that is the day before, never "today". */
    static String lastEndedDay(long now) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(now);
        c.add(Calendar.DAY_OF_MONTH, -1);
        return key(c.getTimeInMillis());
    }

    static String key(long at) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(at);
        return String.format(Locale.US, "%04d-%02d-%02d",
                c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static Calendar startOf(String dayKey) {
        String[] p = dayKey.split("-");
        Calendar c = Calendar.getInstance();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2]), 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    /** The last millisecond of that day, so its movements can be told from the next day's. */
    static long endOf(String dayKey) {
        Calendar c = startOf(dayKey);
        c.add(Calendar.DAY_OF_MONTH, 1);
        return c.getTimeInMillis() - 1;
    }

    /** «١٤ ديسمبر»: the day named, so a card can never be read as meaning a different one. */
    static String label(String dayKey) {
        SimpleDateFormat f = new SimpleDateFormat("d MMMM", new Locale("ar", "EG"));
        return Fmt.digits(f.format(new Date(startOf(dayKey).getTimeInMillis())));
    }

    static boolean hasCash(List<Account> accounts) {
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            if ("cash".equals(a.kind) && a.counted) {
                return true;
            }
        }
        return false;
    }

    /** What the app thinks the cash is: every cash account he keeps counted. */
    static long expectedCents(List<Account> accounts) {
        long total = 0L;
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            if ("cash".equals(a.kind) && a.counted) {
                total += a.balanceCents;
            }
        }
        return total;
    }

    /** The one cash account a difference can be written back to, or null when there is not exactly one. */
    static Account onlyCash(List<Account> accounts) {
        Account only = null;
        for (int i = 0; i < accounts.size(); i++) {
            Account a = accounts.get(i);
            if (!"cash".equals(a.kind) || !a.counted) {
                continue;
            }
            if (only != null) {
                return null;
            }
            only = a;
        }
        return only;
    }

    /**
     * Due when there is cash to count, he was already using the app before that day ended, and that
     * day has no count yet. An app he has just installed asks for nothing.
     */
    static boolean pending(ExpenseDb db, long now) {
        List<Account> accounts = db.accountsFull();
        if (!hasCash(accounts)) {
            return false;
        }
        String day = lastEndedDay(now);
        long first = db.firstExpenseAt();
        if (first <= 0 || first > endOf(day)) {
            return false;
        }
        return db.cashCount(day) == null;
    }
}
