package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

/** صحتك المالية: the four shares have to add up to the number on the card, every time. */
@RunWith(RobolectricTestRunner.class)
public class HealthTest {

    /** Comfortable month: keeps 30%, essentials under half, small installments, no fund yet. */
    @Test
    public void comfortableMonthAddsUp() {
        Health.Result r = Health.score(1000000, 700000, 300000, 50000, 0, 300000);
        assertEquals(Health.PART_SAVING, r.earned[0]);
        assertEquals(Health.PART_ESSENTIAL, r.earned[1]);
        assertEquals(Health.PART_INSTALLMENTS, r.earned[2]);
        assertEquals(0, r.earned[3]);
        assertEquals(80, r.score);
        assertTrue(r.hasIncome);
        assertEquals("\u0645\u0641\u064a\u0634", r.values[3]);
    }

    /** Spending every pound is not the same as having no income, so the row says so in words. */
    @Test
    public void spendingItAllSaysNothingIsLeft() {
        Health.Result r = Health.score(1000000, 1000000, 300000, 0, 0, 300000);
        assertTrue(r.hasIncome);
        assertEquals(0, r.earned[0]);
        assertEquals("\u0645\u0641\u064a\u0634 \u0641\u0627\u0636\u0644", r.values[0]);
    }

    /** Three months of essentials in the fund earns its whole share, so the card can read 100. */
    @Test
    public void fullFundFillsTheScore() {
        Health.Result r = Health.score(1000000, 700000, 300000, 50000, 900000, 300000);
        assertEquals(Health.PART_FUND, r.earned[3]);
        assertEquals(100, r.score);
        assertEquals("\u0663.\u0660 \u0634\u0647\u0648\u0631", r.values[3]);
    }

    /** Heavy installments earn nothing, and nothing goes negative. */
    @Test
    public void heavyInstallmentsEarnNothing() {
        Health.Result r = Health.score(1000000, 700000, 300000, 400000, 0, 300000);
        assertEquals(0, r.earned[2]);
        assertEquals(55, r.score);
    }

    /** Spending that is almost all essential earns nothing for that part. */
    @Test
    public void allEssentialEarnsNothing() {
        Health.Result r = Health.score(1000000, 700000, 665000, 50000, 0, 300000);
        assertEquals(0, r.earned[1]);
        assertEquals(55, r.score);
    }

    /** Nothing kept at the end of the cycle is worth no saving points, not a negative. */
    @Test
    public void overspendingKeepsNoSavingPoints() {
        Health.Result r = Health.score(300000, 950000, 500000, 0, 0, 500000);
        assertEquals(0, r.earned[0]);
        assertTrue(r.score >= 0);
    }

    /** With no income there is nothing to score against, and the card says so instead of a zero. */
    @Test
    public void noIncomeIsFlagged() {
        Health.Result r = Health.score(0, 500000, 300000, 0, 0, 300000);
        assertFalse(r.hasIncome);
        assertEquals("", r.values[0]);
        assertEquals("", r.values[2]);
    }

    /** The score never leaves 0..100, whatever the parts add up to. */
    @Test
    public void scoreStaysInRange() {
        Health.Result r = Health.score(1000000, 0, 0, 0, 0, 0);
        assertTrue(r.score >= 0 && r.score <= 100);
    }
}
