package eg.alaa.masareefy;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import java.util.Calendar;
import java.util.TimeZone;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class ArabBankExamplesTest {
    // All amounts, account tails, event times and counterparty names are invented.
    private final SmsParser parser = SmsParser.from(RuntimeEnvironment.getApplication());

    private static long cairo(int d, int h, int m) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo"));
        c.clear();
        c.set(2026, Calendar.NOVEMBER, d, h, m);
        return c.getTimeInMillis();
    }

    @Test public void incomingDateAfterCounterparty() {
        SmsParser.Result r = parser.parse("ArabBank", "EG\nتم اضافة تحويل لحظي بمبلغ 143.25 الى حسابك "
                + "987*4321 من شخص تجريبي في 06/11/2026 08:32 رقم مرجعي 777555333 . الرصيد المتوفر 4411.25 للمزيد 12345");
        assertNotNull(r);
        assertEquals("instant_transfer_credit", r.kind);
        assertEquals("in", r.direction);
        assertEquals(14325, r.amountCents);
        assertEquals(441125, r.balanceCents);
        assertEquals("987*4321", r.accountMask);
        assertEquals("4321", r.cardLast4);
        assertEquals("شخص تجريبي", r.payee);
        assertEquals("777555333", r.reference);
        assertEquals(cairo(6, 8, 32), r.happenedAt);
        assertTrue(r.hasTime);
    }

    @Test public void outgoingDateBeforeAccountWithExplicitCurrency() {
        SmsParser.Result r = parser.parse("ArabBank", "EG\n تم تنفيذ تحويل لحظي بمبلغ EGP 278.50 بتاريخ "
                + "08/11/2026 17:29. من حسابك 987*4321 الى مستلم تجريبي . رقم مرجعي888777666. الرصيد المتوفر EGP 3555.25 للمزيد 12345.");
        assertNotNull(r);
        assertEquals("instant_transfer_debit", r.kind);
        assertEquals("out", r.direction);
        assertEquals(27850, r.amountCents);
        assertEquals(355525, r.balanceCents);
        assertEquals("مستلم تجريبي", r.payee);
        assertEquals("888777666", r.reference);
        assertEquals(cairo(8, 17, 29), r.happenedAt);
    }

    @Test public void shortSalaryAndAmountFirstWithdrawal() {
        SmsParser.Result salary = parser.parse("ArabBank", "EG\n قيد راتب بمبلغ EGP 8120.00 لحساب 987*4321 بتاريخ 24/11/2026 .");
        assertEquals("راتب", salary.category);
        assertEquals("in", salary.direction);
        assertEquals(cairo(24, 0, 0), salary.happenedAt);
        assertFalse(salary.hasTime);
        assertEquals("", salary.reference);
        SmsParser.Result atm = parser.parse("ArabBank", "EG 340.00 سحب صراف من حسابكم 987*4321 . الرصيد 2980.23");
        assertNotNull(atm);
        assertEquals("atm_withdrawal", atm.kind);
        assertEquals("out", atm.direction);
        assertEquals(34000, atm.amountCents);
        assertEquals(298023, atm.balanceCents);
        assertEquals("987*4321", atm.accountMask);
        assertEquals(0, atm.happenedAt);
        assertFalse(atm.hasTime);
    }

    @Test public void outgoingCountsAndUnclassifiedCreditsAndUnboundAtmStayPending() {
        android.app.Application ctx = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        try (ExpenseDb db = new ExpenseDb(ctx, null)) {
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(ctx, db, parser, "SyntheticBank",
                    "EG\nتم اضافة تحويل لحظي بمبلغ 170.00 الى حسابك 880*7766 من شخص تجريبي"
                            + " في 13/11/2026 07:30 رقم مرجعي 994422 . الرصيد المتوفر 1170.00 للمزيد 12345",
                    cairo(13, 7, 31), true));
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(ctx, db, parser, "SyntheticBank",
                    "EG\nتم تنفيذ تحويل لحظي بمبلغ EGP 91.40 بتاريخ 13/11/2026 09:01."
                            + " من حسابك 880*7766 الى مستلم تجريبي . رقم مرجعي887711. الرصيد المتوفر 1078.60 للمزيد 12345",
                    cairo(13, 9, 2), true));
            assertEquals(SmsIngest.STORED, SmsIngest.storeStatus(ctx, db, parser, "SyntheticBank",
                    "EG 55.00 سحب صراف من حسابكم 880*7766 . الرصيد 1023.60", cairo(13, 15, 6), true));
            long incoming = 0, outgoing = 0;
            for (PendingExpense p : db.pendingList()) {
                if (p.isAtm() || p.requiresPostingRule() || p.requiresCreditNature()) {
                    assertNull(PendingCard.record(owner, db, p));
                    continue;
                }
                Expense e = PendingCard.record(owner, db, p);
                assertNotNull(e);
                assertFalse(e.isMovement());
                assertEquals(p.happenedAt, e.createdAt);
                if ("in".equals(e.direction)) incoming += e.amountCents;
                else outgoing += e.amountCents;
            }
            assertEquals(0, incoming);
            assertEquals(9140, outgoing);
            assertEquals(2, db.pendingList().size());
        }
    }

    @Test public void creditChoiceSeparatesEarnedIncomeFromNeutralCreditsAndBudgetSalary() {
        android.app.Application ctx = RuntimeEnvironment.getApplication();
        android.app.Activity owner = org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
        try (ExpenseDb db = new ExpenseDb(ctx, null)) {
            long when = cairo(16, 11, 10);
            long expected = 0;
            for (CreditNature nature : CreditNature.values()) {
                PendingExpense input = new PendingExpense();
                input.amountCents = 11200;
                input.direction = "in";
                input.kind = "instant_transfer_credit";
                input.happenedAt = when;
                input.receivedAt = when;
                input.sourceHash = nature.name();
                db.insertPending(input);
                PendingExpense p = db.pendingList().get(0);
                assertNull(PendingCard.record(owner, db, p));
                Expense posted = PendingCard.record(owner, db, p, nature);
                assertNotNull(posted);
                assertEquals(nature.kind, posted.kind);
                if (nature == CreditNature.PERSON || nature == CreditNature.SALE || nature == CreditNature.SALARY)
                    expected += 11200;
            }
            assertEquals(expected, db.sumBetween(when - 1, when + 1, "in"));
            assertEquals(0, db.actualSalaryBetween(when - 1, when + 1));
            Expense recognized = new Expense();
            recognized.direction = "in";
            recognized.kind = "salary";
            recognized.source = "sms";
            recognized.amountCents = 781234;
            recognized.createdAt = when;
            db.insertExpense(recognized);
            assertEquals(781234, db.actualSalaryBetween(when - 1, when + 1));
        }
    }
}
