package eg.alaa.masareefy;

import java.util.Calendar;
import java.util.List;

/** Credit card and installment maths. All amounts are piastres. */
public final class Cards {

    private Cards() {
    }

    /** Monthly amount: the total split evenly, the last payment absorbs the remainder. */
    public static long monthly(Installment in) {
        if (in.statedMonthly > 0) return in.statedMonthly;
        if (in.payments <= 0) {
            return in.totalCents;
        }
        return Math.round((double) in.totalCents / (double) in.payments);
    }

    /** Amount of the last payment, which carries the rounding remainder. */
    public static long lastPayment(Installment in) {
        if (in.payments <= 1) {
            return in.totalCents;
        }
        return in.totalCents - monthly(in) * (in.payments - 1);
    }

    /** How many payments have fallen due on or before today. */
    public static int paidCount(Installment in, Calendar today) {
        if (in.payments <= 0 || in.firstDueAt <= 0) {
            return 0;
        }
        if (in.originalExpenseId > 0) return Math.min(in.payments, Math.max(0, in.paidThrough));
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(in.firstDueAt);
        int count = 0;
        while (count < in.payments && !d.after(today)) {
            count++;
            d.add(Calendar.MONTH, 1);
        }
        // A payment he settled early counts from that moment; the calendar catches up later.
        if (in.paidThrough > count) {
            count = Math.min(in.payments, in.paidThrough);
        }
        return count;
    }

    /** Principal still owed on this installment. */
    public static long remaining(Installment in, Calendar today) {
        int paid = paidCount(in, today);
        if (paid >= in.payments) {
            return 0;
        }
        long left = in.totalCents - monthly(in) * paid;
        return Math.max(0, left);
    }

    /** Date of the next payment that has not fallen due yet. */
    public static Calendar nextDue(Installment in, Calendar today) {
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(in.firstDueAt);
        d.add(Calendar.MONTH, paidCount(in, today));
        zeroTime(d);
        return d;
    }

    /** Next statement closing date for the card. */
    public static Calendar nextClosing(Card card, Calendar today) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(today.getTimeInMillis());
        zeroTime(c);
        int day = clampDay(card.closingDay, c);
        if (c.get(Calendar.DAY_OF_MONTH) >= day) {
            c.add(Calendar.MONTH, 1);
            day = clampDay(card.closingDay, c);
        }
        c.set(Calendar.DAY_OF_MONTH, day);
        return c;
    }

    /** The closing date before the next one, i.e. the start of the open cycle. */
    public static Calendar lastClosing(Card card, Calendar today) {
        Calendar c = nextClosing(card, today);
        c.add(Calendar.MONTH, -1);
        return c;
    }

    /**
     * The day the statement that closes on the given date opened: the card's start day in the
     * month before the close. His card opens on the 5th and closes on the 10th of the month after.
     */
    public static Calendar cycleOpen(Card card, Calendar closing) {
        Calendar o = Calendar.getInstance();
        o.setTimeInMillis(closing.getTimeInMillis());
        zeroTime(o);
        o.set(Calendar.DAY_OF_MONTH, 1);
        // Opens the 11th and closes the 10th: the period spans two months. Opens the 5th and closes
        // the 10th: both days fall in the closing month, so a purchase on the 6th is on that statement.
        if (card.startDay > card.closingDay) {
            o.add(Calendar.MONTH, -1);
        }
        o.set(Calendar.DAY_OF_MONTH, clampDay(card.startDay, o));
        return o;
    }

    /**
     * Payment due date for the statement that closes on the given date: the card's payment day in
     * the month after the close. A day the month does not have lands on its last day.
     */
    public static Calendar dueFor(Card card, Calendar closing) {
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(closing.getTimeInMillis());
        zeroTime(d);
        d.set(Calendar.DAY_OF_MONTH, 1);
        d.add(Calendar.MONTH, 1);
        d.set(Calendar.DAY_OF_MONTH, clampDay(card.dueDay, d));
        return d;
    }

    /** Installment charges that will land on the statement closing on the given date. */
    public static long statementAmount(List<Installment> list, Calendar closing, Calendar today) {
        long sum = 0;
        for (int i = 0; i < list.size(); i++) {
            Installment in = list.get(i);
            if (!in.active || paidCount(in, today) >= in.payments) {
                continue;
            }
            Calendar due = nextDue(in, today);
            if (!due.after(closing)) {
                sum += monthly(in);
            }
        }
        return sum;
    }

    /** Principal still owed across every active installment on the card. */
    public static long outstanding(List<Installment> list, Calendar today) {
        long sum = 0;
        for (int i = 0; i < list.size(); i++) {
            Installment in = list.get(i);
            if (in.active) {
                sum += remaining(in, today);
            }
        }
        return sum;
    }

    /**
     * The account behind a card. The card names it; a card made before it did falls back to the
     * credit account whose limit is the card's limit.
     */
    public static String maskOf(ExpenseDb db, Card card) {
        if (card == null || db == null) {
            return "";
        }
        if (card.accountId > 0) {
            Account a = db.account(card.accountId);
            if (a != null && a.mask != null && a.mask.trim().length() > 0) {
                return a.mask.trim();
            }
        }
        String m = db.creditMaskFor(card.limitCents);
        return m == null ? "" : m.trim();
    }

    public static long available(Card card, long outstanding) {
        return Math.max(0, card.limitCents - outstanding);
    }

    /** What he still has to pay for the next statement, after payments already made this cycle. */
    /**
     * What the card owes, split the way a statement reads it: the closed part that has already been
     * charged (مستحق) and the open part that will land on the next statement (قادم).
     */
    public static class Split {
        public long due;
        public long next;
        public boolean overdue;
        /** The installment part of the closed statement, so the card can show how it was made up. */
        public long closedInstallments;
        /** The installment part of the open cycle, so the detail line adds up to «قادم». */
        public long openInstallments;
    }

    /**
     * The split. «متأخر» is not a label for the closed part: it is only true when the day the closed
     * statement was due has passed and something is still owed. An amount that is simply not due
     * yet must never be shown in red.
     */
    public static Split split(List<Installment> list, long closedPurchases, long openPurchases,
                              long paidSince, Calendar lastClose, Calendar dueDate, Calendar today) {
        Split s = new Split();
        long closedInstallments = 0;
        long openInstallments = 0;
        for (int i = 0; i < list.size(); i++) {
            Installment in = list.get(i);
            if (!in.active || paidCount(in, today) >= in.payments) {
                continue;
            }
            Calendar due = nextDue(in, today);
            if (!due.after(lastClose)) {
                closedInstallments += monthly(in);
            } else {
                openInstallments += monthly(in);
            }
        }
        s.closedInstallments = closedInstallments;
        s.openInstallments = openInstallments;
        s.due = Math.max(0, closedInstallments + closedPurchases - paidSince);
        s.next = Math.max(0, openInstallments + openPurchases);
        // Late is about what is still owed, not about whether he paid anything at all: a part
        // payment leaves the rest late, and what he has already paid is not.
        s.overdue = s.due > 0 && dueDate != null && today.after(dueDate);
        return s;
    }

    public static long dueNow(long statementAmount, long paidThisCycle) {
        return Math.max(0, statementAmount - paidThisCycle);
    }

    /** A day the month cannot hold lands on its last day: the 31st closes on 28 or 29 February. */
    static int clampDay(int day, Calendar c) {
        int max = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        return Math.max(1, Math.min(day, max));
    }

    private static void zeroTime(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }
}
