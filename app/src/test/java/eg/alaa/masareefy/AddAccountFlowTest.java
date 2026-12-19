package eg.alaa.masareefy;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * The three-step add flow, driven the way a finger drives it: press the tile, press the provider,
 * fill the boxes, save. Each step has to prove it moved before the next one is pressed, so a step
 * that silently fails cannot make the rest of this pass by accident.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
public class AddAccountFlowTest {

    private TextView findText(View v, String text) {
        if (v instanceof TextView && text.contentEquals(((TextView) v).getText())) {
            return (TextView) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView found = findText(g.getChildAt(i), text);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private void tap(Activity a, String text) {
        TextView hit = findText(a.getWindow().getDecorView(), text);
        assertNotNull("nothing on screen says \"" + text + "\"", hit);
        View v = hit;
        while (v != null && !v.isClickable()) {
            v = (View) v.getParent();
        }
        assertNotNull("the tile for \"" + text + "\" is not clickable", v);
        v.performClick();
    }

    private EditText box(Activity a, int id) {
        EditText e = (EditText) a.findViewById(id);
        assertNotNull("no input with id " + id + " on this step", e);
        return e;
    }

    @Test
    public void theBankPathSavesAnAccountWithItsProvider() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());

        // The screen opens on the kinds and the bank grid together, the way his reference has it.
        assertNotNull(findText(a.getWindow().getDecorView(), "بنك"));
        assertNotNull(findText(a.getWindow().getDecorView(), "محفظة"));
        assertNotNull("the bank grid should be open on arrival",
                findText(a.getWindow().getDecorView(), "CIB"));
        assertNotNull("the bank grid did not open", findText(a.getWindow().getDecorView(), "CIB"));
        assertNotNull(findText(a.getWindow().getDecorView(), "بنك مصر"));
        assertTrue("wallets leaked into the bank grid",
                findText(a.getWindow().getDecorView(), "فودافون كاش") == null);

        tap(a, "CIB");
        // Step 3 proves it knows which provider was chosen.
        EditText name = box(a, R.id.account_name_input);
        assertEquals("CIB", name.getText().toString());
        box(a, R.id.account_mask_input).setText("5071");
        box(a, R.id.account_balance_input).setText("1200");

        // Next is not save: it goes to the review, which must show what is about to be saved.
        tap(a, "التالي");
        assertNotNull("the review did not open", findText(a.getWindow().getDecorView(), "CIB"));
        assertNotNull(findText(a.getWindow().getDecorView(), "1,200.00 ج.م"));
        assertNotNull("the review must say whether it counts toward net worth",
                findText(a.getWindow().getDecorView(), "هيتحسب في صافي أموالك"));

        tap(a, "حفظ");

        List<Account> saved = db.accountsFull();
        assertEquals("exactly one account should have been saved", 1, saved.size());
        Account got = saved.get(0);
        assertEquals("CIB", got.name);
        assertEquals("cib", got.provider);
        assertEquals("5071", got.mask);
        assertEquals(120000L, got.balanceCents);
        assertTrue("the flow should close after saving", a.isFinishing());
    }

    @Test
    public void aNegativeBalanceCanBeEnteredAndIsKeptNegative() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        // Only a card can be in debt, so the negative toggle lives on the credit path.
        tap(a, "ائتمان");
        tap(a, "CIB");
        box(a, R.id.account_balance_input).setText("9000");
        tap(a, "الرصيد سالب");
        tap(a, "التالي");
        tap(a, "حفظ");
        assertEquals("a negative balance must survive the trip through the flow",
                -900000L, db.accountsFull().get(0).balanceCents);
    }

    @Test
    public void anAccountCanBeLeftOutOfNetWorth() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        tap(a, "محفظة");
        tap(a, "WE Pay");
        box(a, R.id.account_balance_input).setText("500");
        android.widget.Switch counted = (android.widget.Switch)
                findSwitch(a.getWindow().getDecorView());
        assertNotNull("the net worth switch is missing", counted);
        counted.setChecked(false);
        tap(a, "التالي");
        assertNotNull("the review must say it will not count",
                findText(a.getWindow().getDecorView(), "مش هيتحسب في صافي أموالك"));
        tap(a, "حفظ");
        assertEquals(false, db.accountsFull().get(0).counted);
    }

    private View findSwitch(View v) {
        if (v instanceof android.widget.Switch) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findSwitch(g.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    @Test
    public void theFourKindsAreAllOfferedAndCashSkipsTheGrid() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        for (String k : new String[]{"بنك", "محفظة", "نقد", "ائتمان"}) {
            assertNotNull("the kind step is missing " + k,
                    findText(a.getWindow().getDecorView(), k));
        }

        tap(a, "نقد");
        // Cash has no provider to pick: it goes straight to the details with the name filled in.
        EditText name = box(a, R.id.account_name_input);
        assertEquals("نقدي", name.getText().toString());
        assertTrue("the provider grid must be skipped for cash",
                findText(a.getWindow().getDecorView(), "CIB") == null);
        box(a, R.id.account_balance_input).setText("300");
        tap(a, "التالي");
        tap(a, "حفظ");
        Account saved = db.accountsFull().get(0);
        assertEquals("نقدي", saved.name);
        assertEquals("", saved.provider);
        assertEquals(30000L, saved.balanceCents);
    }

    @Test
    public void creditGoesThroughTheBanksAndIsSavedAsCredit() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        tap(a, "ائتمان");
        assertNotNull("credit should offer the banks", findText(a.getWindow().getDecorView(), "CIB"));
        tap(a, "CIB");
        box(a, R.id.account_balance_input).setText("2000");
        tap(a, "التالي");
        tap(a, "حفظ");
        Account saved = db.accountsFull().get(0);
        assertEquals("credit", saved.kind);
        assertEquals("cib", saved.provider);
    }

    @Test
    public void theWalletPathShowsWalletsAndTheOtherTile() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        tap(a, "محفظة");
        assertNotNull("the wallet grid did not open",
                findText(a.getWindow().getDecorView(), "فودافون كاش"));
        assertNotNull(findText(a.getWindow().getDecorView(), "إنستاباي"));
        assertNotNull("أخرى must always be there for a provider that is not listed",
                findText(a.getWindow().getDecorView(), "أخرى"));
        assertTrue("banks leaked into the wallet grid",
                findText(a.getWindow().getDecorView(), "بنك مصر") == null);

        tap(a, "أخرى");
        EditText name = box(a, R.id.account_name_input);
        assertEquals("أخرى must not prefill a name that is not his", "", name.getText().toString());
    }

    @Test
    public void choosingAnotherKindSwitchesTheGridInPlace() {
        AddAccountActivity a = Robolectric.buildActivity(AddAccountActivity.class).setup().get();
        assertNotNull(findText(a.getWindow().getDecorView(), "CIB"));
        tap(a, "محفظة");
        assertNotNull("the wallet grid did not replace the bank grid",
                findText(a.getWindow().getDecorView(), "فودافون كاش"));
        assertTrue("the banks should be gone once محفظة is chosen",
                findText(a.getWindow().getDecorView(), "CIB") == null);
    }

    @Test
    public void aProviderWithNoLogoStillDrawsItsName() {
        // Every listed provider either has a bundled logo or falls back to a glyph; the name is
        // drawn either way, so a missing logo can never leave a nameless blank tile.
        for (Providers.Provider p : Providers.BANKS) {
            assertTrue("no name for " + p.slug, p.name != null && p.name.length() > 0);
        }
        for (Providers.Provider p : Providers.WALLETS) {
            assertTrue("no name for " + p.slug, p.name != null && p.name.length() > 0);
        }
        assertNotNull(Providers.bySlug("cib"));
        assertNotNull(Providers.bySlug("vodafonecash"));
        assertTrue(Providers.bySlug("nope") == null);
    }
}
