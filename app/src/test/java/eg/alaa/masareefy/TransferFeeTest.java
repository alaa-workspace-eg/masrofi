package eg.alaa.masareefy;
import static org.junit.Assert.*;
import java.util.Arrays;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
@RunWith(RobolectricTestRunner.class)
public class TransferFeeTest {
    @Test public void manualExpenseOfFivePiastresIsSeparateAndReversesWithTransfer() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Account a = new Account(); a.name = "Test A"; a.balanceCents = 50000;
            Account b = new Account(); b.name = "Test B";
            db.installStarterAccounts(Arrays.asList(a, b));
            long id = db.recordManualTransfer(a.id, b.id, 12000, 5, 1000L, "تحويل", "", "");
            assertEquals(37995L, db.account(a.id).balanceCents);
            assertEquals(12000L, db.account(b.id).balanceCents);
            assertEquals(5L, db.sumSince(1000L));
            assertEquals(0L, db.sumSince(1000L, "in"));
            long cat = Long.parseLong(db.setting("transfer_fee_category_id", "0"));
            assertTrue(cat > 0);
            assertEquals(1, db.updateCategory(cat, "رسوم التحويلات", "", 0));
            assertEquals(5L, db.spentCategory("رسوم التحويلات", 1000L));
            db.deleteExpense(id);
            assertEquals(50000L, db.account(a.id).balanceCents);
            assertEquals(0L, db.account(b.id).balanceCents);
            assertTrue(db.allExpenses().isEmpty());
        }
    }
    @Test public void recognizedFeeIsNotGuessedFromBalanceAndKeepsPiastres() {
        assertEquals(5L, SmsParser.explicitTransferFee("تم إرسال المبلغ، رسوم التحويل ٠٫٠٥ ج.م، الرصيد ٢٢٠"));
        assertEquals(7L, SmsParser.explicitTransferFee("Transfer sent. Fee: 7 piasters."));
        assertEquals(125L, SmsParser.explicitTransferFee("Transfer fees: EGP 1.25. Balance: EGP 20"));
        assertEquals(0L, SmsParser.explicitTransferFee("Transfer sent; Balance EGP 17.00"));
        assertEquals(0L, SmsParser.explicitTransferFee("Fee 0.05; Fee 0.07"));
    }
    @Test public void queuedFeeCanOnlyPostOnce() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Account a = new Account(); a.name = "Test Sender"; a.mask = "7770"; a.balanceCents = 50000;
            db.saveAccount(a);
            PendingExpense p = new PendingExpense(); p.account = a.mask; p.kind = "transfer";
            p.feeCents = 7; p.amountCents = 1000; p.balanceCents = 48993; p.id = db.insertPending(p);
            Expense e = new Expense(); e.amountCents = 1000; e.createdAt = 1000;
            e.accountMask = a.mask; e.accountId = a.id; e.kind = "transfer";
            assertTrue(db.recordPending(p, e));
            assertFalse(db.recordPending(p, e));
            assertEquals(48993L, db.account(a.id).balanceCents);
            assertEquals(7L, db.sumSince(1000));
            assertEquals(2, db.allExpenses().size());
        }
    }
}
