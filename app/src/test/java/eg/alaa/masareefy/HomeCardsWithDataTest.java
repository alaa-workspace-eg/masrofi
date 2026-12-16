package eg.alaa.masareefy;

import android.app.Application;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Calendar;

import static org.junit.Assert.assertEquals;

/**
 * The home must not look emptier than the version he upgraded from: with his data present the
 * accounts row, the card cycle and the installment card all have to be on screen.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class HomeCardsWithDataTest {

    @Test
    public void withDataTheThreeCardsShow() {
        Application app = RuntimeEnvironment.getApplication();
        ExpenseDb db = new ExpenseDb(app);

        Account cash = new Account();
        cash.name = "cash";
        cash.balanceCents = 185000;
        db.saveAccount(cash);

        Card k = new Card();
        k.name = "CIB";
        k.limitCents = 2000000;
        k.closingDay = 25;
        k.dueDay = 20;
        long cardId = db.insertCard(k);

        Calendar firstDue = Calendar.getInstance();
        firstDue.add(Calendar.MONTH, -3);
        Installment in = new Installment();
        in.cardId = cardId;
        in.name = "plan";
        in.totalCents = 1800000;
        in.payments = 18;
        in.firstDueAt = firstDue.getTimeInMillis();
        db.insertInstallment(in);
        db.close();

        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        assertEquals("accounts row", View.VISIBLE, a.findViewById(R.id.accounts_block).getVisibility());
        assertEquals("cycle card", View.VISIBLE, a.findViewById(R.id.cycle_card).getVisibility());
        assertEquals("installment card", View.VISIBLE, a.findViewById(R.id.inst_card).getVisibility());
    }

    @Test
    public void theAddButtonOpensTheEntryScreen() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        View fab = a.findViewById(R.id.btn_add_expense);
        assertEquals("the add button is on the screen", true, fab != null);
        fab.performClick();
        android.content.Intent next = org.robolectric.Shadows.shadowOf(a).getNextStartedActivity();
        assertEquals("tapping + opens the entry screen", AddActivity.class.getName(),
                next == null ? "nothing" : next.getComponent().getClassName());
    }

    @Test
    public void withoutDataTheHomeKeepsItsShape() {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        // A fresh install has to look like the same screen: the accounts row stays, at zero,
        // and the category bar stays as an empty track. The card cards have nothing to say yet.
        assertEquals("accounts row", View.VISIBLE, a.findViewById(R.id.accounts_block).getVisibility());
        assertEquals("cycle card", View.GONE, a.findViewById(R.id.cycle_card).getVisibility());
        assertEquals("installment card", View.GONE, a.findViewById(R.id.inst_card).getVisibility());
        assertEquals("category track", View.VISIBLE, a.findViewById(R.id.mix_bar).getVisibility());
        assertEquals("no segments", 0, ((android.view.ViewGroup) a.findViewById(R.id.mix_bar)).getChildCount());
    }
}
