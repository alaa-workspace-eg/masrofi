package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import java.util.Calendar;

/** Synthetic records for the debug emulator, run against a freshly cleared app. */
final class MoneyColourProof {
    private MoneyColourProof() {}

    static Calendar cardDay() { return ReportDemo.day(12, 8); }

    static void open(Activity activity, ExpenseDb db, String screen) {
        if (!db.allExpenses().isEmpty() || !db.cards().isEmpty()) return;
        boolean budget = "budget".equals(screen) || "budget-near".equals(screen)
                || "budget-safe".equals(screen);
        if (budget || "home".equals(screen) || "transactions".equals(screen)) {
            db.setMonthlyBudget("budget-safe".equals(screen) ? 500000
                    : "budget-near".equals(screen) ? 400000 : 300000);
            long now = System.currentTimeMillis();
            Calendar first = Calendar.getInstance();
            first.set(Calendar.DAY_OF_MONTH, 1);
            Plans.zeroTime(first);
            now = Math.max(now, first.getTimeInMillis() + 180000);
            row(db, now - 60000, 345050, "بقالة", "out", "", false);
            row(db, now - 120000, 120000, "دخل", "in", "", false);
            row(db, now - 180000, 50000, "تحويل", "out", "", true);
            if (budget) activity.startActivity(new Intent(activity, PlanActivity.class)
                    .putExtra(PlanActivity.EXTRA_TAB, 0));
            if ("transactions".equals(screen)) activity.startActivity(new Intent(activity, TransactionsActivity.class));
            return;
        }
        if (!"card".equals(screen) && !"installments".equals(screen)) return;
        Account a = new Account();
        a.name = "كارت العرض";
        a.kind = "credit";
        a.mask = "7780";
        db.saveAccount(a);
        Card k = new Card();
        k.name = a.name;
        k.accountId = a.id;
        k.limitCents = 2400000;
        k.startDay = 11;
        k.closingDay = 10;
        k.dueDay = 5;
        k.id = db.insertCard(k);
        row(db, ReportDemo.day(10, 30).getTimeInMillis(), 278450, "تسوق", "out", a.mask, false);
        row(db, ReportDemo.day(12, 7).getTimeInMillis(), 61870, "مطاعم", "out", a.mask, false);
        Installment in = new Installment();
        in.cardId = k.id;
        in.name = "غسالة";
        in.totalCents = 960000;
        in.payments = 12;
        in.firstDueAt = ReportDemo.day(12, 22).getTimeInMillis();
        db.insertInstallment(in);
        if ("card".equals(screen)) activity.startActivity(new Intent(activity, CardDetailActivity.class)
                .putExtra(CardDetailActivity.EXTRA_CARD_ID, k.id).putExtra("money_colour_preview", true));
        else activity.startActivity(new Intent(activity, InstallmentsActivity.class));
    }

    private static void row(ExpenseDb db, long created, long cents, String category,
                            String direction, String mask, boolean movement) {
        Expense e = new Expense();
        e.createdAt = created;
        e.amountCents = cents;
        e.category = category;
        e.direction = direction;
        e.accountMask = mask;
        e.kind = movement ? "transfer" : "";
        e.isTransfer = movement;
        e.method = mask.isEmpty() ? "كاش" : "كارت";
        e.source = "manual";
        db.insertExpense(e);
    }
}
