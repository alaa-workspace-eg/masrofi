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
public class InstallmentConversionTest {
    final Application app = RuntimeEnvironment.getApplication();
    private static long at(int y, int m, int d) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
        c.clear(); c.set(y, m - 1, d); return c.getTimeInMillis();
    }
    @Test public void smallRoundingRemaindersAreNeverFees() {
        PendingExpense p = new PendingExpense();
        p.kind = "cib_installment_conversion";
        p.installmentCount = 9;
        p.installmentMonthly = 12345;
        p.installmentDue = at(2027, 2, 1);
        p.amountCents = 111107;
        assertTrue(InstallmentConversion.valid(p));
        assertEquals(0, InstallmentConversion.fee(p));
        p.amountCents = 111103;
        assertTrue(InstallmentConversion.valid(p));
        assertEquals(0, InstallmentConversion.fee(p));
        p.amountCents = 110000;
        assertEquals(1105, InstallmentConversion.fee(p));
    }

    @Test public void recognizesConversionAndOnlyPostsFeeAfterExplicitLink() {
        try (ExpenseDb db = new ExpenseDb(app, null)) {
            Account a = new Account(); a.kind = "credit"; a.provider = "cib"; a.mask = "6219";
            a.name = "كارت تجريبي"; db.saveAccount(a);
            Card card = new Card(); card.accountId = a.id; card.name = a.name;
            card.id = db.insertCard(card);
            String notice = "لقد تم تقسيط مبلغ 1,020.00 جم من Sample Outlet على بطاقتكم الائتمانية "
                    + "المنتهية بـ 6219 بقسط شهري 355.00 جم على 3 شهر / أشهر على أن يتم سداد أول قسط "
                    + "يوم 05/02/2027.ولمزيد من المعلومات، يرجى الضغط على الرابط التالي https://example.invalid";
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(app, db, null, "CIB", notice, at(2027, 1, 20), true));
            PendingExpense p = db.pendingList().get(0);
            assertEquals(102000, p.amountCents);
            assertEquals(35500, p.installmentMonthly);
            assertEquals(3, p.installmentCount);
            assertEquals(at(2027, 2, 5), p.installmentDue);
            assertFalse(p.hasTime);
            assertNull(db.conversionPurchase(p));
            assertTrue(db.allExpenses().isEmpty());
            Expense purchase = new Expense(); purchase.amountCents = 102000; purchase.accountId = a.id;
            purchase.accountMask = a.mask; purchase.note = "Sample Outlet"; purchase.category = "تسوق";
            purchase.createdAt = at(2027, 1, 18); purchase.kind = "card";
            purchase.id = db.insertExpense(purchase);
            assertEquals(purchase.id, db.conversionPurchase(p).id);
            assertTrue(db.confirmConversion(p, purchase.id));
            assertFalse(db.confirmConversion(p, purchase.id));
            Installment plan = db.allInstallments().get(0);
            assertEquals(purchase.id, plan.originalExpenseId);
            assertEquals(35500, Cards.monthly(plan));
            assertEquals(106500, db.sumSince(0, "out"));
            assertEquals(2, db.allExpenses().size());
            InstallmentEngine.payNext(db, plan, card, "تسوق", "كارت");
            assertEquals(2, db.allExpenses().size());
            assertEquals(1, db.installment(plan.id).paidThrough);
            assertEquals(35500, db.installmentCharges(plan.id).get(0)[1]);
        }
    }
}
