package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

/**
 * مصروفات الموسم: a year's once-a-year costs, spread evenly so every month carries its share.
 * Invented items and invented numbers.
 */
@RunWith(RobolectricTestRunner.class)
public class SeasonalTest {

    private void add(ExpenseDb db, String name, int month, long cents) {
        ExpenseDb.Seasonal s = new ExpenseDb.Seasonal();
        s.name = name;
        s.month = month;
        s.amountCents = cents;
        db.insertSeasonal(s);
    }

    @Test
    public void theMonthlyShareIsTheYearSpreadEvenly() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        assertEquals(0L, db.seasonalMonthly());

        add(db, "a", 9, 1800000L);
        add(db, "b", 3, 540000L);
        add(db, "c", 5, 300000L);
        assertEquals(3, db.seasonalItems().size());
        assertEquals(220000L, db.seasonalMonthly());

        long drop = 0;
        for (int i = 0; i < db.seasonalItems().size(); i++) {
            if ("a".equals(db.seasonalItems().get(i).name)) {
                drop = db.seasonalItems().get(i).id;
            }
        }
        db.deleteSeasonal(drop);
        assertEquals(2, db.seasonalItems().size());
        assertEquals(70000L, db.seasonalMonthly());
        db.close();
    }
}
