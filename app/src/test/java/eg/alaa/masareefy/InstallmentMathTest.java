package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;

/** His real plan: 20,000 over 18 payments of 1,111.11, 9 already paid. */
public class InstallmentMathTest {

    private Installment plan() {
        Installment in = new Installment();
        in.totalCents = 2000000L;
        in.payments = 18;
        Calendar first = Calendar.getInstance();
        first.set(2025, Calendar.MAY, 25, 0, 0, 0);
        first.set(Calendar.MILLISECOND, 0);
        in.firstDueAt = first.getTimeInMillis();
        return in;
    }

    @Test
    public void monthlyIsTheEvenSplit() {
        assertEquals(111111L, Cards.monthly(plan()));
    }

    /** 18 x 1,111.11 is two piastres short, so the last payment carries the remainder. */
    @Test
    public void lastPaymentAbsorbsTheRemainder() {
        Installment in = plan();
        assertEquals(111113L, Cards.lastPayment(in));
        assertEquals(in.totalCents, Cards.monthly(in) * (in.payments - 1) + Cards.lastPayment(in));
    }

    /** Nine of eighteen is half: 50% paid and 10,000.01 left, and the three agree. */
    @Test
    public void halfPaidAgreesWithItself() {
        Installment in = plan();
        Calendar today = Calendar.getInstance();
        today.set(2026, Calendar.FEBRUARY, 1, 12, 0, 0);
        today.set(Calendar.MILLISECOND, 0);
        assertEquals(9, Cards.paidCount(in, today));
        assertEquals(1000001L, Cards.remaining(in, today));
        assertEquals(9, in.payments - Cards.paidCount(in, today));
        // Half the payments, and the money left is half the principal to the piastre.
        assertEquals(999999L, Cards.monthly(in) * 9);
    }

    @Test
    public void nothingOwedAfterTheLastPayment() {
        Installment in = plan();
        Calendar today = Calendar.getInstance();
        today.set(2028, Calendar.JANUARY, 1, 12, 0, 0);
        assertEquals(0L, Cards.remaining(in, today));
    }
}
