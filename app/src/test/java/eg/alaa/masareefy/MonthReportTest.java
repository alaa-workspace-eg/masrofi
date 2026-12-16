package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/** Verify the isolated synthetic data, with a transfer kept in the appendix but out of spending. */
@RunWith(RobolectricTestRunner.class)
public class MonthReportTest {
    @Test public void demoHasTwoMonthsAndTransfer() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            ReportDemo.fill(db);
            long start = ReportDemo.day(11, 1).getTimeInMillis();
            long end = ReportDemo.day(12, 1).getTimeInMillis() - 1;
            assertEquals(26, db.expensesBetween(start, end).size());
            assertTrue(db.expensesBetween(start, end).stream().anyMatch(e -> e.isTransfer));
            assertEquals(1690000L, db.sumBetween(start, end, "in"));
            assertEquals(1298700L, db.sumBetween(start, end, "out"));
            assertTrue(db.essentialCategories().contains("بقالة"));
            assertEquals(4, db.seasonalItems().size());
            assertEquals(2, db.allInstallments().size());
            assertEquals(3, db.goals().size());
        }
    }
}
