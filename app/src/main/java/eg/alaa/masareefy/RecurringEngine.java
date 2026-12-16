package eg.alaa.masareefy;

import android.content.Context;

import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Records due recurring items (salary, installments, bills) once per month. */
public final class RecurringEngine {

    private RecurringEngine() {
    }

    public static int apply(Context ctx) {
        ExpenseDb db = new ExpenseDb(ctx);
        int made = 0;
        try {
            Calendar now = Calendar.getInstance();
            String ym = String.format(Locale.US, "%04d-%02d",
                    now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1);
            List<Recurring> items = db.recurringList();
            for (int i = 0; i < items.size(); i++) {
                Recurring r = items.get(i);
                if (!r.active || ym.equals(r.lastRun)) {
                    continue;
                }
                int maxDay = now.getActualMaximum(Calendar.DAY_OF_MONTH);
                int day = Math.max(1, Math.min(r.day, maxDay));
                if (now.get(Calendar.DAY_OF_MONTH) < day) {
                    continue;
                }
                Calendar when = Calendar.getInstance();
                when.set(Calendar.DAY_OF_MONTH, day);
                when.set(Calendar.HOUR_OF_DAY, 9);
                when.set(Calendar.MINUTE, 0);
                when.set(Calendar.SECOND, 0);
                when.set(Calendar.MILLISECOND, 0);

                Expense e = new Expense();
                e.amountCents = r.amountCents;
                e.category = r.category;
                e.method = r.method;
                e.note = r.name;
                e.createdAt = when.getTimeInMillis();
                e.source = "recurring";
                e.direction = r.direction;
                db.insertExpense(e);
                db.setRecurringLastRun(r.id, ym);
                made++;
            }
        } catch (Exception ignored) {
        } finally {
            db.close();
        }
        return made;
    }
}
