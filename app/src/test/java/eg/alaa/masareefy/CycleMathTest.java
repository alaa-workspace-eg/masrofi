package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.util.Calendar;

/**
 * The home screen calls his salary cycle a month, and says what is safe to spend from it.
 * These pin the two things that would quietly mislead him: where the cycle starts, and what
 * the day allowance becomes when the cycle is already overspent.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28)
public class CycleMathTest {

    private static void setting(ExpenseDb db, String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k);
        cv.put("v", v);
        db.getWritableDatabase().insert("app_settings", null, cv);
    }

    private static void income(ExpenseDb db, long cents, long at) {
        ContentValues e = new ContentValues();
        e.put("amount_cents", cents);
        e.put("category", "راتب");
        e.put("method", "كاش");
        e.put("direction", "in");
        e.put("source", "sms");
        e.put("kind", "salary");
        e.put("created_at", at);
        db.getWritableDatabase().insert("expenses", null, e);
    }

    private static void spent(ExpenseDb db, long cents, long at) {
        ContentValues e = new ContentValues();
        e.put("amount_cents", cents);
        e.put("category", "أكل");
        e.put("method", "كاش");
        e.put("direction", "out");
        e.put("created_at", at);
        db.getWritableDatabase().insert("expenses", null, e);
    }

    @Test
    public void theCycleStartsOnThePaydayHeSet() {
        // The cycle turns on the 25th, walked back when the 25th is a weekend or a holiday, so
        // the start day is the 25th or the day or two before it, and today is always inside.
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        setting(db, "cycle_start_day", "25");
        long[] b = db.cycleBounds();
        long now = System.currentTimeMillis();
        assertTrue("the cycle must start before it ends", b[1] > b[0]);
        assertTrue("today must sit inside the cycle", b[0] <= now && now < b[1]);
        Calendar start = Calendar.getInstance();
        start.setTimeInMillis(b[0]);
        int day = start.get(Calendar.DAY_OF_MONTH);
        assertTrue("the cycle starts on the payday or just before it, not on " + day,
                day >= 22 && day <= 25);
        int days = (int) Math.round((b[1] - b[0]) / 86400000d);
        assertTrue("a payday cycle is 28 to 31 days, not " + days, days >= 28 && days <= 31);
    }

    @Test
    public void aCycleWithNoIncomeAllowsNothing() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        setting(db, "cycle_start_day", "1");
        long[] safe = db.cycleSafeToSpend();
        assertEquals(0L, safe[1]);
        assertTrue("there is always at least today left in the cycle", safe[2] >= 1);
    }

    @Test
    public void overspendingNeverShowsANegativeDailyAllowance() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        setting(db, "cycle_start_day", "1");
        long[] b = db.cycleBounds();
        long inside = Math.min(System.currentTimeMillis(), b[0] + 60L * 60L * 1000L);
        income(db, 100000L, inside);
        spent(db, 250000L, inside);
        long[] safe = db.cycleSafeToSpend();
        assertTrue("what is left is honestly negative", safe[0] < 0);
        assertEquals("but the daily figure never goes negative", 0L, safe[1]);
    }

    @Test
    public void manualIncomeDoesNotFundTheSalaryAllowance() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Expense e = new Expense();
            e.direction = "in";
            e.category = "راتب";
            e.amountCents = 35000;
            e.createdAt = System.currentTimeMillis();
            db.insertExpense(e);
            assertEquals(35000, db.sumSince(0, "in"));
            assertEquals(0, db.cycleSafeToSpend()[0]);
        }
    }

    @Test
    public void aTransferBetweenHisOwnAccountsIsNotSpending() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        setting(db, "cycle_start_day", "1");
        long[] b = db.cycleBounds();
        long inside = Math.min(System.currentTimeMillis(), b[0] + 60L * 60L * 1000L);
        income(db, 100000L, inside);
        ContentValues t = new ContentValues();
        t.put("amount_cents", 90000L);
        t.put("category", "تحويلات");
        t.put("method", "كاش");
        t.put("direction", "out");
        t.put("is_transfer", 1);
        t.put("created_at", inside);
        db.getWritableDatabase().insert("expenses", null, t);
        long[] safe = db.cycleSafeToSpend();
        assertEquals("the money only moved, it was not spent", 100000L, safe[0]);
    }
}
