package eg.alaa.masareefy;

import java.util.Calendar;

/** Cycle maths shared by subscriptions and installments. */
public class Plans {

    public static final String DAILY = "daily";
    public static final String WEEKLY = "weekly";
    public static final String MONTHLY = "monthly";
    public static final String Q3 = "q3";
    public static final String Q6 = "q6";
    public static final String YEARLY = "yearly";
    public static final String CUSTOM = "custom";

    public static final String[] CYCLES = {DAILY, WEEKLY, MONTHLY, Q3, Q6, YEARLY, CUSTOM};

    /**
     * «قبلها يوم», «قبلها يومين», «قبلها ٣ أيام», «قبلها ١١ يوم». Arabic counts a day, two days
     * and a handful of days differently, and a bare «٣ يوم» reads wrong to him.
     */
    public static String remindLabel(android.content.Context c, int days) {
        if (days <= 0) {
            return "";
        }
        if (days == 1) {
            return c.getString(R.string.remind_chip_one);
        }
        if (days == 2) {
            return c.getString(R.string.remind_chip_two);
        }
        String n = Fmt.digits(String.valueOf(days));
        return days <= 10 ? c.getString(R.string.remind_chip_few, n)
                : c.getString(R.string.remind_chip_many, n);
    }

    public static String label(String cycle) {
        if (DAILY.equals(cycle)) {
            return "يومي";
        }
        if (WEEKLY.equals(cycle)) {
            return "أسبوعي";
        }
        if (Q3.equals(cycle)) {
            return "٣ شهور";
        }
        if (Q6.equals(cycle)) {
            return "٦ شهور";
        }
        if (YEARLY.equals(cycle)) {
            return "سنوي";
        }
        if (CUSTOM.equals(cycle)) {
            return "مخصص";
        }
        return "شهري";
    }

    public static void zeroTime(Calendar c) {
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
    }

    public static void step(Calendar d, String cycle, int chargeDay) {
        if (DAILY.equals(cycle)) {
            d.add(Calendar.DAY_OF_MONTH, 1);
            return;
        }
        if (WEEKLY.equals(cycle)) {
            d.add(Calendar.DAY_OF_MONTH, 7);
            return;
        }
        int months = 1;
        if (Q3.equals(cycle)) {
            months = 3;
        } else if (Q6.equals(cycle)) {
            months = 6;
        } else if (YEARLY.equals(cycle)) {
            months = 12;
        }
        d.add(Calendar.MONTH, months);
        if (chargeDay > 0) {
            int max = d.getActualMaximum(Calendar.DAY_OF_MONTH);
            d.set(Calendar.DAY_OF_MONTH, Math.min(chargeDay, max));
        }
    }

    /** The next time this subscription charges, on or after today. */
    public static Calendar nextRenewal(Subscription s, Calendar today) {
        Calendar d = Calendar.getInstance();
        d.setTimeInMillis(s.renewalAt > 0 ? s.renewalAt : System.currentTimeMillis());
        zeroTime(d);
        Calendar t = Calendar.getInstance();
        t.setTimeInMillis(today.getTimeInMillis());
        zeroTime(t);
        int guard = 0;
        while (d.before(t) && guard++ < 500) {
            step(d, s.cycle, s.chargeDay);
        }
        return d;
    }

    /** What this subscription costs per month, for the summary card. */
    public static long monthlyEquivalent(Subscription s) {
        return monthlyEquivalent(s.cycle, s.amountCents);
    }

    /** Same maths for any amount and cycle: subscriptions and recurring income both use it. */
    public static long monthlyEquivalent(String cycle, long cents) {
        if (Q3.equals(cycle)) {
            return Math.round(cents / 3.0);
        }
        if (Q6.equals(cycle)) {
            return Math.round(cents / 6.0);
        }
        if (YEARLY.equals(cycle)) {
            return Math.round(cents / 12.0);
        }
        if (WEEKLY.equals(cycle)) {
            return Math.round(cents * 52 / 12.0);
        }
        if (DAILY.equals(cycle)) {
            return cents * 30;
        }
        return cents;
    }
}
