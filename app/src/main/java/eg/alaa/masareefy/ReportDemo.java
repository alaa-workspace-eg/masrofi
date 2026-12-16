package eg.alaa.masareefy;

import java.util.Calendar;
import java.util.TimeZone;

/** Entirely synthetic, isolated from the user's database. Used only by the debug proof. */
final class ReportDemo {
    static Calendar day(int month, int day) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
        c.clear();
        c.set(2026, month - 1, day, 12, 0);
        return c;
    }

    static void fill(ExpenseDb db) {
        Account a = new Account();
        a.name = "كارت العرض";
        a.kind = "credit";
        a.mask = "9990";
        a.balanceCents = -465000;
        db.saveAccount(a);
        Card k = new Card();
        k.name = a.name;
        k.accountId = a.id;
        k.limitCents = 1800000;
        k.startDay = 12;
        k.closingDay = 11;
        k.dueDay = 7;
        k.id = db.insertCard(k);

        entry(db, 10, 25, 14200, "راتب", "راتب أكتوبر", "in", "");
        entry(db, 10, 7, 5990, "فواتير", "سكن", "out", "");
        entry(db, 10, 20, 2215, "بقالة", "ماركت الندى", "out", "");
        entry(db, 10, 21, 920, "مواصلات", "مترو وأتوبيس", "out", "");
        entry(db, 10, 28, 1390, "تسوق", "بيت وديكور", "out", a.mask);
        entry(db, 11, 1, 5100, "فواتير", "إيجار البيت", "out", "");
        entry(db, 11, 13, 1350, "صحة", "عيادة الروضة", "out", a.mask);
        entry(db, 11, 13, 780, "تسوق", "بيت وديكور", "out", a.mask);
        entry(db, 11, 22, 660, "فواتير", "كهرباء ونت", "out", "");
        entry(db, 11, 25, 15800, "راتب", "راتب نوفمبر", "in", "");
        entry(db, 11, 26, 1100, "أخرى", "شغل إضافي", "in", "");
        entry(db, 11, 27, 900, "تحويل", "تحويل للمحفظة", "out", "");
        entry(db, 11, 28, 750, "تسوق", "بيت وديكور", "out", a.mask);
        String[] cats = {"بقالة", "مواصلات", "أكل", "ترفيه"};
        String[] merchants = {"ماركت الندى", "مترو وأتوبيس", "مطبخ الحارة", "سينما الحي"};
        for (int i = 0; i < 18; i++) {
            int j = i % cats.length;
            entry(db, 11, i + 4, 80 + i * 19, cats[j], merchants[j], "out",
                    j == 0 || j == 3 ? a.mask : "");
        }
        db.insertCardPayment(k.id, 90000, day(12, 3).getTimeInMillis());
        installment(db, k.id, "غسالة", 720000, 12, 12, 19, 4);
        installment(db, k.id, "مكتب", 360000, 6, 12, 24, 2);
        seasonal(db, "صيانة البيت", 2, 420000);
        seasonal(db, "اشتراك النادي", 6, 600000);
        seasonal(db, "مصاريف الدراسة", 9, 1320000);
        seasonal(db, "تجديد التأمين", 12, 330000);
        goal(db, "صندوق الطوارئ", 3600000, 1490000, 0);
        goal(db, "رحلة الصيف", 1500000, 560000, day(6, 1).getTimeInMillis() + 366L * 86400000L);
        goal(db, "تجديد المكتب", 1200000, 910000, 0);
    }

    private static void entry(ExpenseDb db, int month, int day, int pounds, String category,
                              String note, String direction, String mask) {
        Expense e = new Expense();
        e.createdAt = day(month, day).getTimeInMillis();
        e.amountCents = pounds * 100L;
        e.category = category;
        e.note = note;
        e.direction = direction;
        e.isTransfer = "تحويل".equals(category);
        e.kind = e.isTransfer ? "transfer" : "";
        e.accountMask = mask;
        e.method = mask.isEmpty() ? "" : "كارت";
        db.insertExpense(e);
    }

    private static void installment(ExpenseDb db, long card, String name, long total, int count,
                                    int month, int due, int paid) {
        Installment in = new Installment();
        in.cardId = card;
        in.name = name;
        in.totalCents = total;
        in.payments = count;
        Calendar first = day(month, due);
        first.add(Calendar.MONTH, -paid);
        in.firstDueAt = first.getTimeInMillis();
        in.paidThrough = paid;
        db.insertInstallment(in);
    }

    private static void seasonal(ExpenseDb db, String name, int month, long cents) {
        ExpenseDb.Seasonal s = new ExpenseDb.Seasonal();
        s.name = name;
        s.month = month;
        s.amountCents = cents;
        db.insertSeasonal(s);
    }

    private static void goal(ExpenseDb db, String name, long target, long saved, long due) {
        Goal g = new Goal();
        g.name = name;
        g.targetCents = target;
        g.savedCents = saved;
        g.targetDate = due;
        db.insertGoal(g);
    }
}
