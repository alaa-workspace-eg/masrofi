package eg.alaa.masareefy;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The monthly routine: his salary, the transfer to the card, then the card payment. The day is a
 * window, not a fixed date, and it is only offered once a step has happened at least twice.
 */
public final class CycleEngine {

    public static class Step {
        public String name;
        public String kind;
        public int day;
        public int occurrences;
        public boolean doneThisMonth;
        public long lastAmount;
        public long lastAt;
    }

    private CycleEngine() {
    }

    public static List<Step> steps(ExpenseDb db, Calendar today) {
        Step salary = new Step();
        salary.name = "دخل الشهر";
        salary.kind = "salary";
        Step transfer = new Step();
        transfer.name = "تحويل للكارت";
        transfer.kind = "transfer";
        Step settle = new Step();
        settle.name = "سداد الكارت";
        settle.kind = "settle";

        List<Expense> all = db.expensesSince(today.getTimeInMillis() - 190L * 86400000L);
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            Calendar d = Calendar.getInstance();
            d.setTimeInMillis(e.createdAt);
            boolean sameMonth = d.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                    && d.get(Calendar.MONTH) == today.get(Calendar.MONTH);
            if ("card_payment".equals(e.kind)) {
                add(settle, d, e, sameMonth);
            } else if (e.isTransfer || "تحويلات".equals(e.category)) {
                add(transfer, d, e, sameMonth);
            } else if ("in".equals(e.direction)) {
                add(salary, d, e, sameMonth);
            }
        }
        List<Step> out = new ArrayList<Step>();
        out.add(salary);
        out.add(transfer);
        out.add(settle);
        return out;
    }

    private static void add(Step s, Calendar d, Expense e, boolean sameMonth) {
        s.occurrences++;
        if (sameMonth) {
            s.doneThisMonth = true;
        }
        long at = d.getTimeInMillis();
        if (at >= s.lastAt) {
            s.lastAt = at;
            s.day = d.get(Calendar.DAY_OF_MONTH);
            s.lastAmount = e.amountCents;
        }
    }

    /** A step is worth predicting only once it has happened twice. */
    public static boolean predictable(Step s) {
        return s.occurrences >= 2 && s.day > 0;
    }

    public static int windowStart(Step s) {
        return Math.max(1, s.day - 2);
    }

    public static int windowEnd(Step s) {
        return s.day + 2;
    }

    /** Past the window and still not done this month. */
    public static boolean late(Step s, Calendar today) {
        return predictable(s) && !s.doneThisMonth
                && today.get(Calendar.DAY_OF_MONTH) > windowEnd(s);
    }

    public static String lateLine(Step s, Calendar today) {
        return "عادةً " + s.name + " يوم " + s.day + "، النهاردة "
                + today.get(Calendar.DAY_OF_MONTH) + " ومفيش " + s.name;
    }
}
