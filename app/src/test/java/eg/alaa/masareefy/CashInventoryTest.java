package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The midnight inventory: which day it names, what it compares, and when it asks at all. */
@RunWith(RobolectricTestRunner.class)
public class CashInventoryTest {

    private final Application app = RuntimeEnvironment.getApplication();

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.set(year, month - 1, day, hour, minute, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private Account account(ExpenseDb db, String kind, long balance, boolean counted) {
        Account a = new Account();
        a.name = "حساب تجريبي";
        a.kind = kind;
        a.balanceCents = balance;
        a.counted = counted;
        db.saveAccount(a);
        return a;
    }

    private void spend(ExpenseDb db, long cents, long when) {
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = "تانية";
        e.method = "كاش";
        e.createdAt = when;
        db.insertExpense(e);
    }

    @Test
    public void theDayThatJustEndedIsNamedEvenJustAfterMidnight() {
        // 00:05 on the 15th: the day that ended is the 14th, not today.
        assertEquals("2026-12-14", CashInventory.lastEndedDay(at(2026, 12, 15, 0, 5)));
        // 23:59 on the 14th: the day that ended is still the 13th.
        assertEquals("2026-12-13", CashInventory.lastEndedDay(at(2026, 12, 14, 23, 59)));
    }

    @Test
    public void theDayRollsAcrossMonthsAndYears() {
        assertEquals("2026-11-30", CashInventory.lastEndedDay(at(2026, 12, 1, 0, 1)));
        assertEquals("2026-12-31", CashInventory.lastEndedDay(at(2027, 1, 1, 0, 30)));
        assertEquals("2028-02-29", CashInventory.lastEndedDay(at(2028, 3, 1, 1, 0)));
    }

    @Test
    public void theLabelNamesTheDayAndCarriesArabicIndicDigits() {
        assertEquals("14 ديسمبر", CashInventory.label("2026-12-14"));
        assertEquals("1 يناير", CashInventory.label("2027-01-01"));
    }

    @Test
    public void theAppFigureCountsOnlyCountedCash() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            account(db, "cash", 50000L, true);
            account(db, "debit", 900000L, true);
            account(db, "cash", 1250L, true);
            account(db, "cash", 70000L, false);
            account(db, "asset", 4000000L, true);
            assertEquals(51250L, CashInventory.expectedCents(db.accountsFull()));
        } finally {
            db.close();
        }
    }

    @Test
    public void noCashAccountMeansNothingToCount() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            account(db, "debit", 900000L, true);
            spend(db, 1000L, at(2026, 12, 10, 12, 0));
            assertFalse(CashInventory.hasCash(db.accountsFull()));
            assertFalse(CashInventory.pending(db, at(2026, 12, 15, 0, 5)));
        } finally {
            db.close();
        }
    }

    @Test
    public void aFreshInstallIsNotAskedToCountYesterday() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            account(db, "cash", 50000L, true);
            assertFalse(CashInventory.pending(db, at(2026, 12, 15, 0, 5)));
            // An expense recorded today does not make yesterday's inventory due either.
            spend(db, 1000L, at(2026, 12, 15, 9, 0));
            assertFalse(CashInventory.pending(db, at(2026, 12, 15, 10, 0)));
        } finally {
            db.close();
        }
    }

    @Test
    public void anAppInUseYesterdayAsksForItOnceAndThenNotAgain() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            account(db, "cash", 50000L, true);
            spend(db, 1000L, at(2026, 12, 12, 20, 0));
            assertTrue(CashInventory.pending(db, at(2026, 12, 15, 0, 5)));
            db.saveCashCount("2026-12-14", 50000L, 45000L, at(2026, 12, 15, 8, 0), false);
            assertFalse(CashInventory.pending(db, at(2026, 12, 15, 8, 1)));
            // The next midnight brings the next day, and the day after that is not yet over.
            assertTrue(CashInventory.pending(db, at(2026, 12, 16, 0, 5)));
        } finally {
            db.close();
        }
    }

    @Test
    public void aCountIsKeptOncePerDayAndReplacedRatherThanDuplicated() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            db.saveCashCount("2026-12-14", 50000L, 45000L, 1000L, false);
            db.saveCashCount("2026-12-14", 50000L, 49000L, 2000L, false);
            long[] row = db.cashCount("2026-12-14");
            assertNotNull(row);
            assertEquals(50000L, row[0]);
            assertEquals(49000L, row[1]);
            assertEquals(2000L, row[2]);
            assertEquals(0L, row[3]);
            db.markCashCountHandled("2026-12-14");
            assertEquals(1L, db.cashCount("2026-12-14")[3]);
            assertNull(db.cashCount("2026-12-13"));
        } finally {
            db.close();
        }
    }

    @Test
    public void onlyOneCashAccountCanCarryTheDifference() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            assertNull(CashInventory.onlyCash(db.accountsFull()));
            Account cash = account(db, "cash", 50000L, true);
            account(db, "debit", 900000L, true);
            Account only = CashInventory.onlyCash(db.accountsFull());
            assertNotNull(only);
            assertEquals(cash.id, only.id);
            account(db, "cash", 1000L, true);
            assertNull("two cash accounts cannot be told apart", CashInventory.onlyCash(db.accountsFull()));
        } finally {
            db.close();
        }
    }

    @Test
    public void theEndOfTheDayIsTheLastMillisecondOfIt() {
        List<String> keys = new ArrayList<String>();
        keys.add("2026-12-14");
        long end = CashInventory.endOf(keys.get(0));
        assertEquals("2026-12-14", CashInventory.key(end));
        assertEquals("2026-12-15", CashInventory.key(end + 1));
    }
}
