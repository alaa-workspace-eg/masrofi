package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** دفتر السلف: part of a loan can come back, and only what is left counts. */
@RunWith(RobolectricTestRunner.class)
public class LoansTest {

    private final Application app = RuntimeEnvironment.getApplication();

    private static String[] row(List<String[]> rows, long id) {
        for (int i = 0; i < rows.size(); i++) {
            if (Long.parseLong(rows.get(i)[0]) == id) {
                return rows.get(i);
            }
        }
        throw new AssertionError("loan " + id + " is missing");
    }

    private static long paid(String[] row) {
        return Long.parseLong(row[8]);
    }

    @Test
    public void aNewLoanHasNothingPaidOnIt() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("أحمد", "out", 100000L, "", 1000L, 0L);
            String[] row = row(db.loans(), id);
            assertEquals(100000L, Long.parseLong(row[3]));
            assertEquals(0L, paid(row));
            assertEquals(0L, Long.parseLong(row[7]));
        } finally {
            db.close();
        }
    }

    @Test
    public void aPartPaymentLeavesTheRestOwed() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("أحمد", "out", 100000L, "", 1000L, 0L);
            db.payLoan(id, 30000L, 2000L);
            String[] row = row(db.loans(), id);
            assertEquals(30000L, paid(row));
            assertEquals("a part payment does not close the loan", 0L, Long.parseLong(row[7]));
            db.payLoan(id, 20000L, 3000L);
            assertEquals(50000L, paid(row(db.loans(), id)));
        } finally {
            db.close();
        }
    }

    @Test
    public void theLastPartClosesTheLoanAndNothingGoesOver() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("أحمد", "out", 100000L, "", 1000L, 0L);
            db.payLoan(id, 60000L, 2000L);
            db.payLoan(id, 60000L, 3000L);
            String[] row = row(db.loans(), id);
            assertEquals("paid never exceeds what was lent", 100000L, paid(row));
            assertEquals(3000L, Long.parseLong(row[7]));
        } finally {
            db.close();
        }
    }

    @Test
    public void settlingTheWholeLoanCountsEverythingAsPaid() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("منى", "in", 40000L, "", 1000L, 0L);
            db.payLoan(id, 10000L, 2000L);
            db.settleLoan(id, 3000L);
            String[] row = row(db.loans(), id);
            assertEquals(40000L, paid(row));
            assertEquals(3000L, Long.parseLong(row[7]));
        } finally {
            db.close();
        }
    }

    @Test
    public void aPaymentOfNothingChangesNothing() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("أحمد", "out", 50000L, "", 1000L, 0L);
            db.payLoan(id, 0L, 2000L);
            db.payLoan(id, -5000L, 2000L);
            assertEquals(0L, paid(row(db.loans(), id)));
        } finally {
            db.close();
        }
    }

    @Test
    public void whatHeIsOwedIsWhatIsLeftNotWhatWasLent() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long out = db.insertLoan("أحمد", "out", 100000L, "", 1000L, 0L);
            db.insertLoan("منى", "in", 40000L, "", 1000L, 0L);
            db.payLoan(out, 25000L, 2000L);
            long owedToMe = 0L, iOwe = 0L;
            List<String[]> rows = db.loans();
            for (int i = 0; i < rows.size(); i++) {
                String[] r = rows.get(i);
                if (Long.parseLong(r[7]) != 0) {
                    continue;
                }
                long remaining = Long.parseLong(r[3]) - paid(r);
                if ("out".equals(r[2])) {
                    owedToMe += remaining;
                } else {
                    iOwe += remaining;
                }
            }
            assertEquals(75000L, owedToMe);
            assertEquals(40000L, iOwe);
        } finally {
            db.close();
        }
    }

    @Test
    public void aLoanPaymentIsNotIncomeOrSpending() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertLoan("أحمد", "out", 100000L, "", 1000L, 0L);
            db.payLoan(id, 100000L, 2000L);
            assertTrue("the book records the return, it does not post an income row",
                    db.allExpenses().isEmpty());
        } finally {
            db.close();
        }
    }
}
