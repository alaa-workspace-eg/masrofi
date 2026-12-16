package eg.alaa.masareefy;
import static org.junit.Assert.*;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
@RunWith(RobolectricTestRunner.class)
public class StarterTransfersTest {
    @Test public void canMoveBetweenUnmaskedAccountsAndUndoCardPayment() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Account a = new Account(); a.name = "Test wallet"; a.balanceCents = 45000;
            Account b = new Account(); b.name = "Test card"; b.kind = "credit"; b.balanceCents = -27000;
            db.installStarterAccounts(Arrays.asList(a, b));
            db.installStarterAccounts(Arrays.asList(new Account()));
            assertEquals(2, db.accountsFull().size());
            Card card = new Card(); card.name = "Synthetic"; card.accountId = b.id;
            long cardId = db.insertCard(card);
            long when = 1_800_000_000_000L;
            long id = db.recordManualTransfer(a.id, b.id, 8000, when, "تحويل", "", "");
            assertEquals(37000, db.account(a.id).balanceCents);
            assertEquals(-19000, db.account(b.id).balanceCents);
            assertEquals(8000, db.cardPaymentsSince(cardId, when));
            assertEquals(0, db.sumBetween(when, when, "out"));
            assertEquals(0, db.sumBetween(when, when, "in"));
            List<Expense> legs = db.allExpenses();
            assertEquals(2, legs.size());
            assertEquals(a.id, legs.get(0).accountId);
            assertEquals(b.id, legs.get(1).accountId);
            db.deleteExpense(id);
            assertEquals(0, db.allExpenses().size());
            assertEquals(0, db.cardPaymentsSince(cardId, when));
            assertEquals(45000, db.account(a.id).balanceCents);
            assertEquals(-27000, db.account(b.id).balanceCents);
        }
    }
}
