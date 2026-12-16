package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Calendar;
import java.util.List;

/**
 * An installment charge belongs to the card's account and is not counted a second time as a
 * purchase. Invented card, invented numbers.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class InstallmentAccountTest {

    @Test
    public void theChargeLandsOnTheCardAccountAndIsNotAPurchase() {
        Application app = RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);

        Account credit = new Account();
        credit.name = "card account";
        credit.mask = "5071";
        credit.kind = "credit";
        credit.limitCents = 2000000L;
        credit.balanceCents = -50000L;
        db.saveAccount(credit);

        Card k = new Card();
        k.name = "card";
        k.limitCents = 2000000L;
        k.accountId = credit.id;
        k.startDay = 5;
        k.closingDay = 10;
        k.dueDay = 5;
        long cardId = db.insertCard(k);

        Calendar first = Calendar.getInstance();
        first.add(Calendar.MONTH, -2);
        first.set(Calendar.DAY_OF_MONTH, 20);
        first.set(Calendar.HOUR_OF_DAY, 0);
        Installment in = new Installment();
        in.cardId = cardId;
        in.name = "plan";
        in.totalCents = 300000L;
        in.payments = 3;
        in.firstDueAt = first.getTimeInMillis();
        in.category = "mobile";
        in.remainingCents = -1;
        db.insertInstallment(in);

        InstallmentEngine.apply(app);

        // Two payments have fallen due, and each one carries the card's account.
        List<Expense> all = db.allExpenses();
        int charges = 0;
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            if ("installment".equals(e.source)) {
                charges++;
                assertEquals("5071", e.accountMask);
            }
        }
        assertEquals(2, charges);

        // They are installments, so they are not also counted as purchases on the statement.
        assertEquals(0L, db.creditPurchasesSince("5071", 0L));

        // A real purchase on the card is still counted.
        Expense buy = new Expense();
        buy.amountCents = 30000L;
        buy.category = "food";
        buy.method = "card";
        buy.accountMask = "5071";
        buy.createdAt = System.currentTimeMillis();
        buy.source = "manual";
        buy.direction = "out";
        db.insertExpense(buy);
        assertEquals(30000L, db.creditPurchasesSince("5071", 0L));

        // The card finds its account by name rather than by guessing from the limit.
        Card saved = db.card(cardId);
        assertEquals(credit.id, saved.accountId);
        assertTrue(Cards.maskOf(db, saved).equals("5071"));
        db.close();
    }
}
