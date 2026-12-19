package eg.alaa.masareefy;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The account box on the subscription form must offer the accounts he actually has.
 *
 * <p>It used to read the old card table, which is empty for anyone who added his accounts the
 * normal way, so the only thing in the list was «كاش» while his bank accounts sat on the accounts
 * screen. This drives the real form and reads the rows it puts up.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
public class SubscriptionAccountPickerTest {

    private void collect(View v, List<String> out) {
        if (v instanceof TextView) {
            out.add(((TextView) v).getText().toString());
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collect(g.getChildAt(i), out);
            }
        }
    }

    private boolean says(List<String> rows, String text) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).equals(text)) {
                return true;
            }
        }
        return false;
    }

    @Test
    public void theAccountBoxOffersTheAccountsHeHasNotJustCash() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        db.insertAccount("CIB");
        db.insertAccount("العربي");

        Activity a = Robolectric.buildActivity(PlanFormActivity.class).setup().get();
        View btn = a.findViewById(R.id.btn_account);
        assertNotNull("the form has no account box", btn);
        btn.performClick();

        android.app.AlertDialog dlg = ShadowAlertDialog.getLatestAlertDialog();
        assertNotNull("pressing the account box opened nothing", dlg);
        List<String> rows = new ArrayList<String>();
        collect(dlg.getWindow().getDecorView(), rows);
        assertTrue("the list is missing CIB: " + rows, says(rows, "CIB"));
        assertTrue("the list is missing العربي: " + rows, says(rows, "العربي"));
    }
}
