package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

/**
 * الجمعية money and the bank's own message about the same money must stay one transaction: the
 * monthly payment is an expense in «أقساط», the pot he collects is income in «جمعية», and a bank
 * message about either is matched, never added beside it.
 */
@RunWith(RobolectricTestRunner.class)
public class RoscaMoneyTest {

    private final Application app = RuntimeEnvironment.getApplication();

    private Account account(ExpenseDb db, long balance) {
        Account a = new Account();
        a.name = "حساب تجريبي";
        a.kind = "debit";
        a.mask = "733*9025";
        a.provider = "cib";
        a.balanceCents = balance;
        db.saveAccount(a);
        return a;
    }

    private void bankRow(ExpenseDb db, long cents, String direction, long accountId, long when) {
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = "دخل آخر";
        e.method = "تحويل";
        e.note = "";
        e.createdAt = when;
        e.source = "sms";
        e.direction = direction;
        e.accountId = accountId;
        db.insertExpense(e);
    }

    /** Everything that counts as income or spending, the way the totals do. */
    private List<Expense> counted(ExpenseDb db, String direction) {
        List<Expense> out = new ArrayList<Expense>();
        for (Expense e : db.allExpenses()) {
            if (direction.equals(e.direction) && !e.isMovement()) {
                out.add(e);
            }
        }
        return out;
    }

    private long roscaWithPayout(ExpenseDb db, long monthly, long payout, long at) {
        long id = db.insertRosca("جمعية الشغل", monthly, 6, 2, at, "");
        db.setRoscaPayout(id, payout, at);
        return id;
    }

    @Test
    public void theMonthlyPaymentIsAnExpenseInAqsat() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            db.addRoscaPayment(id, 100000L, 2000L, "كاش", 0L);
            List<Expense> spent = counted(db, "out");
            assertEquals(1, spent.size());
            assertEquals(100000L, spent.get(0).amountCents);
            assertEquals("أقساط", spent.get(0).category);
        } finally {
            db.close();
        }
    }

    @Test
    public void aMonthTheBankAlreadyBookedIsNotPaidTwice() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            Account a = account(db, 500000L);
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            long when = 1800000000000L;
            bankRow(db, 100000L, "out", a.id, when);
            db.addRoscaPayment(id, 100000L, when, a.name, a.id);
            List<Expense> spent = counted(db, "out");
            assertEquals("one debit, not two", 1, spent.size());
            assertEquals("أقساط", spent.get(0).category);
            assertEquals("the month is still recorded as paid", 1, db.roscaPaid(id));
        } finally {
            db.close();
        }
    }

    @Test
    public void thePotHeCollectsIsIncomeInGam3eya() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = roscaWithPayout(db, 100000L, 600000L, 1000L);
            db.markRoscaReceived(id, 2000L, "كاش", 0L);
            List<Expense> earned = counted(db, "in");
            assertEquals(1, earned.size());
            assertEquals(600000L, earned.get(0).amountCents);
            assertEquals("جمعية", earned.get(0).category);
            assertFalse("it is ordinary income, not a loan", earned.get(0).isNonIncomeCredit());
            assertNotEquals(0L, Long.parseLong(db.roscaList().get(0)[10]));
        } finally {
            db.close();
        }
    }

    @Test
    public void aPotThatArrivedByBankIsOneEntryFiledUnderGam3eya() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            Account a = account(db, 500000L);
            long id = roscaWithPayout(db, 100000L, 600000L, 1000L);
            long when = 1800000000000L;
            bankRow(db, 600000L, "in", a.id, when);
            db.markRoscaReceived(id, when, a.name, a.id);
            List<Expense> earned = counted(db, "in");
            assertEquals("the bank row is the entry, not a second one", 1, earned.size());
            assertEquals("جمعية", earned.get(0).category);
            assertEquals(600000L, earned.get(0).amountCents);
        } finally {
            db.close();
        }
    }

    @Test
    public void aBankMessageAfterTheAppRecordedThePotLinksInsteadOfDoubling() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            Account a = account(db, 500000L);
            long id = roscaWithPayout(db, 100000L, 600000L, 1000L);
            long when = 1800000000000L;
            db.markRoscaReceived(id, when, a.name, a.id);
            assertEquals(1, counted(db, "in").size());
            // The bank message for the same money arrives afterwards.
            long appRow = db.roscaRowForBank(600000L, "in", a.id, when);
            assertTrue("the app-side row is found by amount, direction, account and day", appRow > 0);
            bankRow(db, 600000L, "in", a.id, when);
            long bankRow = db.bankRowForRosca(600000L, "in", a.id, when + 1000L);
            assertTrue(bankRow > 0);
            db.linkAsSameMoney(appRow, bankRow);
            assertEquals("the two rows count once", 1, counted(db, "in").size());
        } finally {
            db.close();
        }
    }

    @Test
    public void aDifferentAmountIsNotMistakenForTheSameMoney() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            Account a = account(db, 500000L);
            long id = roscaWithPayout(db, 100000L, 600000L, 1000L);
            long when = 1800000000000L;
            bankRow(db, 590000L, "in", a.id, when);
            db.markRoscaReceived(id, when, a.name, a.id);
            assertEquals("a different amount is a different transaction", 2, counted(db, "in").size());
        } finally {
            db.close();
        }
    }

    @Test
    public void moneyFarApartInTimeIsNotMatched() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            Account a = account(db, 500000L);
            long id = roscaWithPayout(db, 100000L, 600000L, 1000L);
            long when = 1800000000000L;
            bankRow(db, 600000L, "in", a.id, when + 20L * 24L * 3600L * 1000L);
            db.markRoscaReceived(id, when, a.name, a.id);
            assertEquals(2, counted(db, "in").size());
        } finally {
            db.close();
        }
    }

    @Test
    public void bothCategoriesExistForAFreshInstall() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            boolean aqsat = false, gam3eya = false;
            for (Cat c : db.categories()) {
                if ("أقساط".equals(c.name)) {
                    aqsat = true;
                }
                if ("جمعية".equals(c.name)) {
                    gam3eya = true;
                }
            }
            assertTrue("أقساط exists to file the payment", aqsat);
            assertTrue("جمعية exists to file the pot", gam3eya);
        } finally {
            db.close();
        }
    }
}
