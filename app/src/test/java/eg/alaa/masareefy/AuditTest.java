package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

/**
 * The audit pass has to arrive at the app's figures by its own route, and it has to say «مش عارف»
 * rather than pick a side when the two disagree and no written rule settles it.
 */
@RunWith(RobolectricTestRunner.class)
public class AuditTest {

    private ExpenseDb db() {
        Context ctx = RuntimeEnvironment.getApplication();
        return new ExpenseDb(ctx);
    }

    private static Expense spend(long cents, String kind, boolean internal) {
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = "أكل";
        e.direction = "out";
        e.kind = kind;
        e.internal = internal;
        e.createdAt = System.currentTimeMillis();
        return e;
    }

    @Test
    public void aPlainPurchaseCountsOnceOnBothSides() {
        ExpenseDb db = db();
        db.insertExpense(spend(24000L, "", false));
        long[] mine = Audit.recount(RuntimeEnvironment.getApplication(),
                System.currentTimeMillis() - 86400000L, System.currentTimeMillis() + 86400000L);
        assertEquals(24000L, mine[0]);
        assertEquals(0L, mine[1]);
        db.close();
    }

    @Test
    public void aTransferBetweenHisAccountsIsNotSpending() {
        ExpenseDb db = db();
        db.insertExpense(spend(500000L, "transfer", true));
        db.insertExpense(spend(24000L, "", false));
        long[] mine = Audit.recount(RuntimeEnvironment.getApplication(),
                System.currentTimeMillis() - 86400000L, System.currentTimeMillis() + 86400000L);
        assertEquals(24000L, mine[0]);
        db.close();
    }

    @Test
    public void aRefundReducesSpending() {
        ExpenseDb db = db();
        db.insertExpense(spend(24000L, "", false));
        Expense refund = spend(4000L, "refund", false);
        refund.direction = "in";
        db.insertExpense(refund);
        long[] mine = Audit.recount(RuntimeEnvironment.getApplication(),
                System.currentTimeMillis() - 86400000L, System.currentTimeMillis() + 86400000L);
        assertEquals(20000L, mine[0]);
        db.close();
    }

    @Test
    public void agreementAndDisagreementAreBothSpokenPlainly() {
        Audit.Figure same = new Audit.Figure("المصروف", 24000L, 24000L, "قاعدة");
        assertTrue(same.agree());
        assertEquals("مطابق", same.verdict());

        Audit.Figure settled = new Audit.Figure("المصروف", 24000L, 20000L, "الاسترداد بيقلل المصروف");
        assertTrue(settled.ruleDecides());
        assertEquals("القاعدة تحكم", settled.verdict());

        Audit.Figure open = new Audit.Figure("المصروف", 24000L, 20000L, "");
        assertTrue(open.unknown());
        assertEquals("مش عارف", open.verdict());
        assertFalse(open.ruleDecides());
    }

    @Test
    public void theTwoPassesAgreeOnASeededLedger() {
        ExpenseDb db = db();
        db.insertExpense(spend(24000L, "", false));
        db.insertExpense(spend(9500L, "", false));
        Expense salary = spend(1200000L, "", false);
        salary.direction = "in";
        db.insertExpense(salary);
        long from = System.currentTimeMillis() - 86400000L;
        long to = System.currentTimeMillis() + 86400000L;
        List<Audit.Figure> figures = Audit.run(RuntimeEnvironment.getApplication(), from, to);
        for (Audit.Figure f : figures) {
            assertTrue(f.name + " disagreed: app " + f.app + " audit " + f.audit, f.agree());
        }
        db.close();
    }
}
