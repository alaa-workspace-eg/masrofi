package eg.alaa.masareefy;

import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

/**
 * Every bottom-bar item has to start its screen when it is pressed. This exists because the
 * emulator runs kept pressing الحسابات and nothing happened: either the listener is missing, or the
 * press never arrives. This settles which.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
public class BottomBarTest {

    private Intent press(int id) {
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.view.View v = a.findViewById(id);
        assertNotNull("no bottom-bar item with id " + id, v);
        v.performClick();
        return Shadows.shadowOf(a).getNextStartedActivity();
    }

    @Test
    public void everyBarItemStartsItsScreen() {
        Intent transactions = press(R.id.nav_tx);
        assertNotNull("pressing المعاملات started nothing", transactions);
        assertEquals(TransactionsActivity.class.getName(), transactions.getComponent().getClassName());

        Intent plan = press(R.id.nav_plan);
        assertNotNull("pressing التقارير started nothing", plan);
        assertEquals(PlanActivity.class.getName(), plan.getComponent().getClassName());

        Intent library = press(R.id.nav_library);
        assertNotNull("pressing المكتبة started nothing", library);
        assertEquals(LibraryActivity.class.getName(), library.getComponent().getClassName());
    }

    @Test
    public void theHeaderPillOpensTheAccountFilter() {
        // The pill on the balance card is the account filter, not a shortcut to the accounts
        // screen: it opens the list of accounts plus «كل الحسابات».
        MainActivity a = Robolectric.buildActivity(MainActivity.class).setup().get();
        android.view.View pill = a.findViewById(R.id.account_pill);
        assertNotNull("no accounts pill in the header", pill);
        pill.performClick();
        assertNotNull("the pill opened no filter",
                org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
    }
}
