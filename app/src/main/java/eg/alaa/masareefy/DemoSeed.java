package eg.alaa.masareefy;

import java.util.Calendar;

/**
 * Invented data for a debug build, so the device proof can photograph screens that only make
 * sense with accounts and history in them. It never runs in a release build, it only runs when a
 * debug build is asked for it by name, and it does nothing at all once accounts exist.
 *
 * Every figure here is made up. None of it is his.
 */
public final class DemoSeed {

    private DemoSeed() {
    }

    /**
     * One more invented salary today, for a debug build that wants to photograph the home screen
     * from the other side of the budget. Made up like everything else here.
     */
    public static void extraIncome(ExpenseDb db, long cents) {
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = "راتب";
        e.method = "بنك مصر";
        e.note = "المرتب";
        e.direction = "in";
        // Dated on the same payday the rest of the demo history uses, so this raises the money in
        // the period without teaching the app a new payday.
        Calendar d = Calendar.getInstance();
        d.add(Calendar.MONTH, -1);
        d.set(Calendar.DAY_OF_MONTH, 25);
        e.createdAt = d.getTimeInMillis();
        db.insertExpense(e);
    }

    /**
     * Extras for the marketing frames only: invented messages still waiting in the queue and an
     * invented salary in the period, so those two screens have something real to show.
     */
    public static void marketingExtras(ExpenseDb db) {
        String[][] waiting = {
                {"NILE MART", "24000"},
                {"UBER", "9500"},
                {"AMAZON", "132500"},
        };
        long now = System.currentTimeMillis();
        for (int i = 0; i < waiting.length; i++) {
            PendingExpense p = new PendingExpense();
            p.amountCents = Long.parseLong(waiting[i][1]);
            p.merchant = waiting[i][0];
            p.sender = "CIB";
            p.cardLast4 = "3390";
            p.category = "";
            p.rawBody = "invented demo message";
            p.sourceHash = "demo-marketing-" + i;
            p.receivedAt = now - (i + 1) * 3600000L;
            p.happenedAt = p.receivedAt;
            p.kind = "card_purchase";
            db.insertPending(p);
        }
        Expense salary = new Expense();
        salary.amountCents = 1200000L;
        salary.category = "\u0631\u0627\u062a\u0628";
        salary.method = "\u0628\u0646\u0643 \u0645\u0635\u0631";
        salary.note = "\u0627\u0644\u0645\u0631\u062a\u0628";
        salary.direction = "in";
        salary.createdAt = now - 3L * 86400000L;
        db.insertExpense(salary);
    }

    public static void fill(ExpenseDb db) {
        if (!db.accountsFull().isEmpty()) {
            return;
        }
        Account bank = new Account();
        bank.name = "بنك مصر";
        bank.mask = "733*9025";
        bank.provider = "banquemisr";
        bank.balanceCents = 812500L;
        db.saveAccount(bank);

        Account wallet = new Account();
        wallet.name = "محفظة فودافون";
        wallet.mask = "010*5599";
        wallet.provider = "vodafone";
        wallet.balanceCents = 145000L;
        db.saveAccount(wallet);

        Account card = new Account();
        card.name = "فيزا CIB";
        card.kind = "credit";
        card.mask = "5071";
        card.provider = "cib";
        card.limitCents = 2000000L;
        card.balanceCents = -475000L;
        db.saveAccount(card);

        // Four once-a-year costs, so the seasonal card can be seen with rows in it rather than
        // only in its empty state. Invented names and amounts, like everything else in here.
        String[][] seasonal = {
                {"تأمين العربية", "3", "540000"},
                {"عيد", "5", "330000"},
                {"مدارس", "9", "1800000"},
                {"صيانة التكييف", "6", "210000"},
        };
        for (int i = 0; i < seasonal.length; i++) {
            ExpenseDb.Seasonal sn = new ExpenseDb.Seasonal();
            sn.name = seasonal[i][0];
            sn.month = Integer.parseInt(seasonal[i][1]);
            sn.amountCents = Long.parseLong(seasonal[i][2]);
            db.insertSeasonal(sn);
        }

        Calendar today = Calendar.getInstance();
        // Two salaries on the payday itself, both in the past: a salary dated in the future would
        // show up as income the month has not received yet.
        for (int k = 1; k <= 2; k++) {
            Expense salary = new Expense();
            salary.amountCents = 1200000L;
            salary.category = "راتب";
            salary.method = "بنك مصر";
            salary.note = "المرتب";
            salary.direction = "in";
            Calendar d = (Calendar) today.clone();
            d.add(Calendar.MONTH, -k);
            d.set(Calendar.DAY_OF_MONTH, 25);
            salary.createdAt = d.getTimeInMillis();
            db.insertExpense(salary);
        }

        String[][] spent = {
                {"أكل", "بقالة", "22000"}, {"مواصلات", "أوبر", "9500"},
                {"فواتير", "النت", "32000"}, {"ترفيه", "سينما", "18000"}
        };
        for (int i = 0; i < spent.length; i++) {
            Expense e = new Expense();
            e.amountCents = Long.parseLong(spent[i][2]);
            e.category = spent[i][0];
            e.note = spent[i][1];
            e.method = "كارت";
            e.createdAt = today.getTimeInMillis() - (i + 1) * 86400000L;
            db.insertExpense(e);
        }

        // The card is the credit account above, and it carries the cycle he described.
        Card cardRow = new Card();
        cardRow.name = "فيزا CIB";
        cardRow.limitCents = 2000000L;
        cardRow.accountId = card.id;
        cardRow.startDay = 11;
        cardRow.closingDay = 10;
        cardRow.dueDay = 5;
        long cardId = db.insertCard(cardRow);

        Installment plan = new Installment();
        plan.cardId = cardId;
        plan.name = "موبايل";
        plan.totalCents = 900000L;
        plan.payments = 9;
        Calendar firstDue = (Calendar) today.clone();
        firstDue.add(Calendar.MONTH, -3);
        firstDue.set(Calendar.DAY_OF_MONTH, 5);
        plan.firstDueAt = firstDue.getTimeInMillis();
        plan.category = "موبايل";
        plan.remainingCents = -1;
        db.insertInstallment(plan);

        Goal goal = new Goal();
        goal.name = "طوارئ";
        goal.targetCents = 5000000L;
        goal.autoCents = 50000L;
        goal.autoCycle = "شهر";
        db.insertGoal(goal);

        // One bank message still waiting for a category, so the home screen has a card to show.
        PendingExpense p = new PendingExpense();
        p.amountCents = 24000L;
        p.merchant = "NILE MART";
        p.sender = "CIB";
        p.cardLast4 = "3390";
        p.category = "اكل";
        p.subcategory = "بقالة";
        p.rawBody = "invented demo message";
        p.sourceHash = "demo-pending-1";
        p.receivedAt = today.getTimeInMillis() - 3600000L;
        p.happenedAt = p.receivedAt;
        p.kind = "card_purchase";
        db.insertPending(p);

        Recurring bill = new Recurring();
        bill.name = "النت";
        bill.amountCents = 32000L;
        bill.day = 28;
        bill.direction = "out";
        bill.category = "فواتير";
        bill.active = true;
        db.insertRecurring(bill);
    }
}
