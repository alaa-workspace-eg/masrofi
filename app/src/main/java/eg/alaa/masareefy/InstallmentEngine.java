package eg.alaa.masareefy;

import android.content.Context;

import java.util.Calendar;
import java.util.List;

/** Records each installment as an expense on the card on the day it falls due. */
public final class InstallmentEngine {

    private InstallmentEngine() {
    }

    /**
     * «سددت»: settles the next payment now. The expense is dated today, but the charge is keyed on
     * the due date it settles, so the calendar-driven pass above sees it as done and never charges
     * that month twice.
     *
     * @return the new expense's id, or 0 when there was nothing left to pay.
     */
    public static long payNext(ExpenseDb db, Installment in, Card card, String category,
                               String method) {
        Calendar today = Calendar.getInstance();
        int paid = Cards.paidCount(in, today);
        if (in.payments <= 0 || in.firstDueAt <= 0 || paid >= in.payments) {
            return 0L;
        }
        Calendar due = Cards.nextDue(in, today);
        long amount = paid == in.payments - 1 ? Cards.lastPayment(in) : Cards.monthly(in);
        if (in.originalExpenseId > 0) {
            if (!db.chargeExists(in.id, due.getTimeInMillis())) {
                db.insertCharge(in.id, due.getTimeInMillis(), 0);
                db.setPaidThrough(in.id, ++paid);
                in.paidThrough = paid;
            }
            return in.originalExpenseId;
        }
        Expense e = new Expense();
        e.amountCents = amount;
        e.category = category;
        e.method = method;
        e.accountMask = Cards.maskOf(db, card);
        e.note = (card == null ? "" : card.name + " · ") + in.name;
        e.createdAt = System.currentTimeMillis();
        e.source = "installment";
        e.direction = "out";
        long expenseId = db.insertExpense(e);
        db.insertCharge(in.id, due.getTimeInMillis(), expenseId);
        in.paidThrough = paid + 1;
        db.setPaidThrough(in.id, in.paidThrough);
        if (in.remainingCents >= 0) {
            in.remainingCents = Math.max(0, in.remainingCents - amount);
            db.setRemaining(in.id, in.remainingCents);
        }
        return expenseId;
    }

    public static int apply(Context ctx) {
        ExpenseDb db = new ExpenseDb(ctx);
        int made = 0;
        try {
            Calendar today = Calendar.getInstance();
            List<Installment> items = db.allInstallments();
            for (int i = 0; i < items.size(); i++) {
                Installment in = items.get(i);
                if (in.originalExpenseId > 0 || !in.active || in.firstDueAt <= 0 || in.payments <= 0) {
                    continue;
                }
                Card card = db.card(in.cardId);
                Calendar due = Calendar.getInstance();
                due.setTimeInMillis(in.firstDueAt);
                for (int n = 0; n < in.payments; n++) {
                    long dueAt = due.getTimeInMillis();
                    if (due.after(today)) {
                        break;
                    }
                    if (!db.chargeExists(in.id, dueAt)) {
                        Expense e = new Expense();
                        e.amountCents = n == in.payments - 1 ? Cards.lastPayment(in) : Cards.monthly(in);
                        e.category = ctx.getString(R.string.installment_category);
                        e.method = ctx.getString(R.string.method_credit);
                        e.accountMask = Cards.maskOf(db, card);
                        e.note = (card == null ? "" : card.name + " · ") + in.name;
                        e.createdAt = dueAt;
                        e.source = "installment";
                        e.direction = "out";
                        long expenseId = db.insertExpense(e);
                        db.insertCharge(in.id, dueAt, expenseId);
                        if (n + 1 > in.paidThrough) {
                            in.paidThrough = n + 1;
                            db.setPaidThrough(in.id, in.paidThrough);
                        }
                        made++;
                    }
                    due.add(Calendar.MONTH, 1);
                }
            }
        } catch (Exception ignored) {
        } finally {
            db.close();
        }
        return made;
    }
}
