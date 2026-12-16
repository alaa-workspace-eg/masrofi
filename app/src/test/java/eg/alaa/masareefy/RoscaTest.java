package eg.alaa.masareefy;

import android.app.Application;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** الجمعية: the months he paid, and undoing the one he tapped by mistake. */
@RunWith(RobolectricTestRunner.class)
public class RoscaTest {

    private final Application app = RuntimeEnvironment.getApplication();

    @Test
    public void paymentsAreCountedAndListedNewestFirst() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            db.addRoscaPayment(id, 100000L, 2000L);
            db.addRoscaPayment(id, 100000L, 3000L);
            assertEquals(2, db.roscaPaid(id));
            List<String[]> rows = db.roscaPayments(id);
            assertEquals(2, rows.size());
            assertEquals(3000L, Long.parseLong(rows.get(0)[2]));
            assertEquals(2000L, Long.parseLong(rows.get(1)[2]));
            assertEquals(100000L, Long.parseLong(rows.get(0)[1]));
        } finally {
            db.close();
        }
    }

    @Test
    public void undoingTheLastPaymentBringsTheCountBack() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            db.addRoscaPayment(id, 100000L, 2000L);
            db.addRoscaPayment(id, 100000L, 3000L);
            List<String[]> rows = db.roscaPayments(id);
            db.deleteRoscaPayment(Long.parseLong(rows.get(0)[0]));
            assertEquals(1, db.roscaPaid(id));
            assertEquals(2000L, Long.parseLong(db.roscaPayments(id).get(0)[2]));
        } finally {
            db.close();
        }
    }

    @Test
    public void deletingTheCircleTakesItsPaymentsWithIt() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            db.addRoscaPayment(id, 100000L, 2000L);
            db.deleteRosca(id);
            assertTrue(db.roscaList().isEmpty());
            assertTrue(db.roscaPayments(id).isEmpty());
        } finally {
            db.close();
        }
    }

    @Test
    public void theTurnIsKeptInsideTheCircle() {
        ExpenseDb db = new ExpenseDb(app, null);
        try {
            long id = db.insertRosca("جمعية الشغل", 100000L, 6, 2, 1000L, "");
            String[] row = db.roscaList().get(0);
            assertEquals(id, Long.parseLong(row[0]));
            assertEquals(6, Integer.parseInt(row[3]));
            assertEquals(2, Integer.parseInt(row[4]));
            assertEquals(100000L, Long.parseLong(row[2]));
        } finally {
            db.close();
        }
    }
}
