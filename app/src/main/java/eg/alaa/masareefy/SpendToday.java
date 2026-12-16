package eg.alaa.masareefy;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * «تقدر تصرف النهاردة»: what is left of the period spread over the days that are left.
 *
 * The period runs payday to payday, not the first of the month to the last. The payday is learned
 * from his own salary entries; the 25th is only the fallback when there is not enough history.
 *
 * The arithmetic, in the order the number is built:
 *   available = income for the period - what he set aside for savings - bills and subscriptions
 *               still due in the period
 *   left      = available - what he has already spent
 *   daily     = left / days left, including today, capped at 1.5x the even pace
 * The cap is there so a quiet week does not turn into a number he could never spend in a day.
 */
public final class SpendToday {

    /** The three things the number can say about his pace. */
    public static final String CALM = "calm";
    public static final String TIGHT = "tight";
    public static final String OVER = "over";

    /** The fallback payday when his history has not shown one twice yet. */
    public static final int DEFAULT_PAYDAY = 25;

    public static class Result {
        public long periodStartMs;
        public long periodEndMs;
        public long incomeCents;
        public long savingsCents;
        public long dueCents;
        public long availableCents;
        public long spentCents;
        /** Money back from a period that has already closed: shown on its own, never as income. */
        public long adjustmentCents;
        public long leftCents;
        public int totalDays;
        public int daysLeft;
        public long evenCents;
        public long dailyCents;
        public String pace = CALM;
        public int payday = DEFAULT_PAYDAY;
        public boolean paydayGuessed = true;
    }

    private SpendToday() {
    }

    /**
     * The number itself, from figures that are already resolved. Kept free of the database and of
     * the clock so it can be checked with plain numbers.
     */
    public static Result compute(long income, long savings, long due, long spent,
                                 int totalDays, int daysLeft) {
        return compute(income, savings, due, spent, 0, totalDays, daysLeft);
    }

    /** The same arithmetic, with money coming back from a closed period added on its own line. */
    public static Result compute(long income, long savings, long due, long spent, long adjustment,
                                 int totalDays, int daysLeft) {
        Result r = new Result();
        r.incomeCents = income;
        r.savingsCents = savings;
        r.dueCents = due;
        r.adjustmentCents = adjustment;
        r.availableCents = income - savings - due + adjustment;
        r.spentCents = spent;
        r.leftCents = r.availableCents - spent;
        r.totalDays = Math.max(totalDays, 1);
        r.daysLeft = Math.max(daysLeft, 1);
        r.evenCents = r.availableCents / r.totalDays;
        long cap = Math.round(r.evenCents * 1.5d);
        long raw = r.leftCents / r.daysLeft;
        if (raw > cap) {
            raw = cap;
        }
        if (raw < 0) {
            raw = 0;
        }
        r.dailyCents = raw;
        if (r.leftCents < 0) {
            r.pace = OVER;
        } else if (r.evenCents > 0 && raw < Math.round(r.evenCents * 0.75d)) {
            r.pace = TIGHT;
        } else {
            r.pace = CALM;
        }
        return r;
    }

    /** The payday his history shows, or the 25th when it does not show one yet. */
    public static int payday(List<CycleEngine.Step> steps) {
        if (steps == null) {
            return DEFAULT_PAYDAY;
        }
        for (int i = 0; i < steps.size(); i++) {
            CycleEngine.Step s = steps.get(i);
            if (s != null && "salary".equals(s.kind) && CycleEngine.predictable(s)) {
                return s.day;
            }
        }
        return DEFAULT_PAYDAY;
    }

    /** True when the payday is the fallback rather than something his history taught the app. */
    public static boolean paydayGuessed(List<CycleEngine.Step> steps) {
        return payday(steps) == DEFAULT_PAYDAY;
    }

    /**
     * The period he is in, walked the way the plan screen walks it: off the weekend and the
     * official holidays. Returns {first instant, first instant of the next period}.
     *
     * This is the one place the period is worked out. The home figures, the budgets, the harvest,
     * the report and the «أموالك تكفيك الشهر» card all read it through the database, so a screen
     * cannot end up counting a different set of days than the card next to it.
     */
    /**
     * The same period, with each month walked from the day he set for it: a month where the salary
     * came early or late starts on his own day, not on the 25th.
     */
    public static long[] period(ExpenseDb db, Set<String> holidays, Calendar today) {
        Set<String> hol = holidays == null ? new HashSet<String>() : holidays;
        Calendar start = Calendar.getInstance();
        Payday.Result here = Payday.of(db, today.get(Calendar.YEAR), today.get(Calendar.MONTH));
        start.setTimeInMillis(here.atMs);
        if (startOfDay(start) > startOfDay(today)) {
            Calendar prev = Calendar.getInstance();
            prev.setTimeInMillis(here.atMs);
            prev.add(Calendar.MONTH, -1);
            Payday.Result back = Payday.of(db, prev.get(Calendar.YEAR), prev.get(Calendar.MONTH));
            start.setTimeInMillis(back.atMs);
        }
        start = startOfDayCal(start);
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(start.getTimeInMillis());
        next.add(Calendar.MONTH, 1);
        Payday.Result after = Payday.of(db, next.get(Calendar.YEAR), next.get(Calendar.MONTH));
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(after.atMs);
        end = startOfDayCal(end);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    public static long[] period(int baseDay, Set<String> holidays, Calendar today) {
        Set<String> hol = holidays == null ? new HashSet<String>() : holidays;
        Calendar start = Calendar.getInstance();
        Payday.Result here = Payday.of(today.get(Calendar.YEAR), today.get(Calendar.MONTH),
                baseDay, hol);
        start.setTimeInMillis(here.atMs);
        if (startOfDay(start) > startOfDay(today)) {
            // This month's payday has not come round yet, so he is still in the last one.
            Calendar prev = Calendar.getInstance();
            prev.setTimeInMillis(here.atMs);
            prev.add(Calendar.MONTH, -1);
            Payday.Result back = Payday.of(prev.get(Calendar.YEAR), prev.get(Calendar.MONTH),
                    baseDay, hol);
            start.setTimeInMillis(back.atMs);
        }
        start = startOfDayCal(start);
        Calendar next = Calendar.getInstance();
        next.setTimeInMillis(start.getTimeInMillis());
        next.add(Calendar.MONTH, 1);
        Payday.Result after = Payday.of(next.get(Calendar.YEAR), next.get(Calendar.MONTH),
                baseDay, hol);
        Calendar end = Calendar.getInstance();
        end.setTimeInMillis(after.atMs);
        end = startOfDayCal(end);
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    private static Calendar startOfDayCal(Calendar c) {
        Calendar d = (Calendar) c.clone();
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        return d;
    }

    /**
     * Everything resolved against his own data: the period, the income that covers it, what he set
     * aside, what is still due, and what he has spent so far.
     */
    public static Result of(ExpenseDb db, Calendar today) {
        // Use the same period as the rest of the cycle; only an actual recognized salary funds it.
        long[] bounds = db.cycleBounds();
        long start = bounds[0];
        long end = bounds[1] - 1L; // the last day of the period, inclusive
        long now = today.getTimeInMillis();

        // Back one period, so a refund that belongs to a closed period is seen rather than missed.
        Calendar back = Calendar.getInstance();
        back.setTimeInMillis(start);
        back.add(Calendar.MONTH, -1);
        long closedStart = period(Payday.BASE_DAY, Payday.holidays(db), back)[0];

        long income = db.actualSalaryBetween(start, Math.min(now, end));
        long spent = 0;
        long adjustment = 0;
        List<Expense> rows = db.expensesSince(closedStart);
        for (int i = 0; i < rows.size(); i++) {
            Expense e = rows.get(i);
            if (e.createdAt > now || e.isMovement()) {
                continue;
            }
            if (isRefund(e)) {
                if (e.createdAt >= start) {
                    spent -= e.amountCents;
                } else if (e.createdAt >= closedStart) {
                    adjustment += e.amountCents;
                }
                continue;
            }
            if (e.createdAt < start || e.createdAt > end) {
                continue;
            }
            if (isSpending(e)) {
                spent += e.amountCents;
            }
        }
        long savings = 0;
        List<Goal> goals = db.goals();
        for (int i = 0; i < goals.size(); i++) {
            Goal g = goals.get(i);
            if (g.autoCents > 0 && "شهر".equals(g.autoCycle)) {
                savings += g.autoCents;
            }
        }

        long due = dueBefore(db, today, now, end);

        int totalDays = daysBetween(start, end) + 1;
        int daysLeft = daysBetween(now, end) + 1;
        Result r = compute(income, savings, due, spent, adjustment, totalDays, daysLeft);
        r.periodStartMs = start;
        r.periodEndMs = end;
        Calendar local = (Calendar) today.clone();
        r.payday = Payday.of(db, local.get(Calendar.YEAR), local.get(Calendar.MONTH)).day;
        r.paydayGuessed = false;
        return r;
    }

    /** Bills and subscriptions whose day still falls inside the period. */
    private static long dueBefore(ExpenseDb db, Calendar today, long now, long end) {
        long due = 0;
        int todayDay = today.get(Calendar.DAY_OF_MONTH);
        List<Recurring> recurring = db.recurringList();
        for (int i = 0; i < recurring.size(); i++) {
            Recurring r = recurring.get(i);
            if (!r.active || !"out".equals(r.direction) || r.amountCents <= 0) {
                continue;
            }
            if (r.day > todayDay) {
                due += r.amountCents;
            }
        }
        List<Subscription> subs = db.subscriptions();
        for (int i = 0; i < subs.size(); i++) {
            Subscription s = subs.get(i);
            if (s.active != 1 || s.amountCents <= 0) {
                continue;
            }
            if (s.renewalAt > now && s.renewalAt <= end) {
                due += s.amountCents;
            }
        }
        return due;
    }

    /**
     * Spending, as opposed to money moving around: a transfer between his own accounts, a card
     * payment and an ATM withdrawal are not spending, and none of them should shrink the day.
     */
    public static boolean isSpending(Expense e) {
        List<String> words = new ArrayList<String>();
        for (int i = 0; i < SpendKeywords.DEFAULT_WORDS.length; i++) {
            words.add(SpendKeywords.DEFAULT_WORDS[i]);
        }
        return isSpending(e, words);
    }

    /** The same rule, with the withdrawal words he can edit. */
    public static boolean isSpending(Expense e, List<String> withdrawalWords) {
        if (e == null || "in".equals(e.direction) || isRefund(e)) {
            return false;
        }
        if (e.isMovement()) {
            return false;
        }
        if (SpendKeywords.isWithdrawal(e, withdrawalWords)) {
            return false;
        }
        String cat = e.category == null ? "" : e.category;
        if ("instant_transfer_debit".equals(e.kind)) return true;
        return !"تحويلات".equals(cat) && !"تحويل".equals(cat);
    }

    /** A refund: money coming back for something already bought, not income. */
    public static boolean isRefund(Expense e) {
        if (e == null || !"in".equals(e.direction)) {
            return false;
        }
        if ("refund".equals(e.kind)) {
            return true;
        }
        String cat = e.category == null ? "" : e.category;
        return cat.contains("استرجاع") || cat.contains("مرتجع") || cat.contains("استرداد");
    }

    private static long startOfDay(Calendar c) {
        Calendar d = (Calendar) c.clone();
        d.set(Calendar.HOUR_OF_DAY, 0);
        d.set(Calendar.MINUTE, 0);
        d.set(Calendar.SECOND, 0);
        d.set(Calendar.MILLISECOND, 0);
        return d.getTimeInMillis();
    }

    /** Whole days from one instant to another, ignoring the time of day. */
    public static int daysBetween(long fromMs, long toMs) {
        Calendar a = Calendar.getInstance();
        a.setTimeInMillis(fromMs);
        long aStart = startOfDay(a);
        Calendar b = Calendar.getInstance();
        b.setTimeInMillis(toMs);
        long bStart = startOfDay(b);
        return (int) Math.round((bStart - aStart) / 86400000d);
    }
}
