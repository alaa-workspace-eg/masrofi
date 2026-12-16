package eg.alaa.masareefy;

import android.app.Application;
import java.util.Calendar;
import java.util.TimeZone;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class BankCardStatementTest {
    @Test public void decemberRollsIntoJanuaryAndImpossibleDaysAreRejected() {
        BankCardStatement s = BankCardStatement.parse("ديسمبر 2026", "06/01", 51000, 1700);
        assertNotNull(s);
        assertEquals(202612, s.monthKey);
        Calendar date = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
        date.setTimeInMillis(s.dueAt);
        assertEquals(2027, date.get(Calendar.YEAR));
        assertEquals(Calendar.JANUARY, date.get(Calendar.MONTH));
        assertEquals(6, date.get(Calendar.DAY_OF_MONTH));
        assertNull(BankCardStatement.parse("يناير 2027", "31/02", 51000, 1700));
        assertNull(BankCardStatement.parse("سبتمبر 2026", "05/08", 51000, 1700));
    }

    @Test public void knownCardGetsBankAmountAndMinimumWithoutAnyLedgerOrBalanceWrite() {
        Application app = RuntimeEnvironment.getApplication();
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            String body = "كشف حساب شهر سبتمبر 2026 لبطاقتك الائتمانية المنتهية بـ 5516 هو 825.75 جم ، "
                    + "الحد الأدنى للسداد قبل 09/10 هو 63.44 جم .يمكنك الاطلاع على تفاصيل كشف الحساب من خلال الرابط التالي: https://example.invalid/statement";
            assertEquals(SmsIngest.UNPARSED, SmsIngest.storeStatus(app, db, null, "CIB", body, 1777000000000L, true));
            Account a = new Account(); a.name = "كارت تجريبي"; a.mask = "5516"; a.kind = "credit";
            a.balanceCents = -12345; a.limitCents = 100000; db.saveAccount(a);
            Card c = new Card(); c.accountId = a.id;
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, null, "CIB", body, 1777000000000L, true));
            assertEquals(SmsIngest.DUPLICATE, SmsIngest.storeStatus(app, db, null, "CIB", body, 1777010000000L, true));
            Calendar closing = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
            closing.set(2026, Calendar.SEPTEMBER, 10, 12, 0);
            BankCardStatement s = db.cardStatement(c, closing);
            assertNotNull(s);
            assertEquals(82575, s.total);
            assertEquals(6344, s.minimum);
            closing.add(Calendar.MONTH, 1);
            assertNull(db.cardStatement(c, closing));
            assertEquals(-12345, db.account(a.id).balanceCents);
            assertTrue(db.allExpenses().isEmpty());
            assertTrue(db.pendingList().isEmpty());
        }
    }
}
