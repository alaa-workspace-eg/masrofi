package eg.alaa.masareefy;

import java.util.Calendar;
import java.util.List;

/**
 * صحتك المالية: four things that decide whether the month holds, each scored out of a fixed share,
 * so the total is explainable rather than a number that appears from nowhere.
 *
 * The parts are: what he keeps of his income, how much of the spending he cannot cut, what the
 * installments take every month, and how many months his emergency fund would carry him.
 */
public final class Health {

    public static final int PART_SAVING = 30;
    public static final int PART_ESSENTIAL = 25;
    public static final int PART_INSTALLMENTS = 25;
    public static final int PART_FUND = 20;

    public static class Result {
        public int score;
        /** {label resource, value text, earned points, full points} rows, in display order. */
        public int[] labels = new int[4];
        public String[] values = new String[4];
        public int[] earned = new int[4];
        public int[] full = new int[4];
        public boolean hasIncome;
    }

    private Health() {
    }

    /**
     * @param income      what came in this cycle
     * @param spend       what went out this cycle
     * @param essential   the part of the spend he cannot cut
     * @param monthlyDebt every month's installment share
     * @param fundCents   what the emergency fund holds
     * @param essentialsPerMonth what one month of essentials costs
     */
    public static Result score(long income, long spend, long essential, long monthlyDebt,
                               long fundCents, long essentialsPerMonth) {
        Result r = new Result();
        r.labels[0] = R.string.health_saving;
        r.labels[1] = R.string.health_essential;
        r.labels[2] = R.string.health_installments;
        r.labels[3] = R.string.health_fund;
        r.full[0] = PART_SAVING;
        r.full[1] = PART_ESSENTIAL;
        r.full[2] = PART_INSTALLMENTS;
        r.full[3] = PART_FUND;
        r.hasIncome = income > 0;

        // What is left of the income at the end of the cycle. 20% or more earns the whole share.
        if (income > 0) {
            long kept = Math.max(0, income - spend);
            double rate = kept / (double) income;
            r.earned[0] = (int) Math.round(PART_SAVING * Math.min(1.0, rate / 0.20));
            // Nothing left over is not the same as no income, and «٠.٠٠ ج.م» next to «٠ من ٣٠»
            // reads as a broken figure. Say it in words instead.
            r.values[0] = kept == 0 ? "\u0645\u0641\u064a\u0634 \u0641\u0627\u0636\u0644"
                    : Fmt.money(kept) + " \u062c.\u0645";
        } else {
            r.values[0] = "";
        }

        // Essential spending at half the month or less earns the whole share.
        if (spend > 0) {
            double share = essential / (double) spend;
            double good = share <= 0.50 ? 1.0 : Math.max(0.0, (0.90 - share) / 0.40);
            r.earned[1] = (int) Math.round(PART_ESSENTIAL * Math.min(1.0, good));
            r.values[1] = Fmt.digits(percent(share)) + "%";
        } else {
            r.values[1] = "";
        }

        // A tenth of the income or less in installments earns the whole share.
        if (income > 0) {
            double burden = monthlyDebt / (double) income;
            double good = burden <= 0.10 ? 1.0 : Math.max(0.0, (0.30 - burden) / 0.20);
            r.earned[2] = (int) Math.round(PART_INSTALLMENTS * Math.min(1.0, good));
            r.values[2] = Fmt.money(monthlyDebt) + " \u062c.\u0645";
        } else {
            r.values[2] = "";
        }

        // Three months of essentials in the fund earns the whole share.
        if (essentialsPerMonth > 0) {
            double months = fundCents / (double) essentialsPerMonth;
            r.earned[3] = (int) Math.round(PART_FUND * Math.min(1.0, months / 3.0));
            r.values[3] = fundCents <= 0 ? "\u0645\u0641\u064a\u0634"
                    : Fmt.digits(oneDecimal(months)) + " " + monthsWord(months);
        } else {
            r.values[3] = "";
        }

        int total = 0;
        for (int i = 0; i < 4; i++) {
            total += r.earned[i];
        }
        r.score = Math.max(0, Math.min(100, total));
        return r;
    }

    private static String percent(double v) {
        return String.valueOf(Math.round(v * 100));
    }

    private static String oneDecimal(double v) {
        long tenths = Math.round(v * 10);
        return (tenths / 10) + "." + (tenths % 10);
    }

    private static String monthsWord(double v) {
        long whole = Math.round(v);
        if (whole == 1) {
            return "شهر";
        }
        if (whole == 2) {
            return "شهرين";
        }
        return whole >= 3 && whole <= 10 ? "شهور" : "شهر";
    }

    /** The same score for the cycle he is in now. */
    public static Result of(ExpenseDb db, Calendar today) {
        long[] bounds = db.cycleBounds();
        long income = db.sumBetween(bounds[0], bounds[1] - 1, "in");
        long spend = db.sumBetween(bounds[0], bounds[1] - 1, "out");
        long essential = db.essentialSplit(bounds[0])[0];
        List<Installment> ins = db.allInstallments();
        long debt = 0;
        for (int i = 0; i < ins.size(); i++) {
            Installment in = ins.get(i);
            if (in.active && Cards.paidCount(in, today) < in.payments) {
                debt += Cards.monthly(in);
            }
        }
        long fund = 0;
        List<Goal> goals = db.goals();
        for (int i = 0; i < goals.size(); i++) {
            if ("\u0635\u0646\u062f\u0648\u0642 \u0627\u0644\u0637\u0648\u0627\u0631\u0626"
                    .equals(goals.get(i).name)) {
                fund = goals.get(i).savedCents;
            }
        }
        return score(income, spend, essential, debt, fund, essential);
    }
}
