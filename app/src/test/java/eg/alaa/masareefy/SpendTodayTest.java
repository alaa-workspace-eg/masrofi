package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** The daily number and the payday period, checked with plain figures. */
public class SpendTodayTest {

    private Calendar day(int year, int month, int dayOfMonth) {
        Calendar c = Calendar.getInstance();
        c.set(year, month, dayOfMonth, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    @Test
    public void aQuietMonthSpreadsEvenlyAndTheCapHolds() {
        // 10,000 over 30 days is 333 a day; 6,000 left with 10 days to go would be 600,
        // which is more than a day needs, so the cap pulls it back to 1.5x the pace.
        SpendToday.Result r = SpendToday.compute(1000000, 0, 0, 400000, 30, 10);
        assertEquals(1000000, r.availableCents);
        assertEquals(600000, r.leftCents);
        assertEquals(33333, r.evenCents);
        assertEquals(50000, r.dailyCents);
        assertEquals(SpendToday.CALM, r.pace);
    }

    @Test
    public void spendingAheadOfPaceIsTight() {
        SpendToday.Result r = SpendToday.compute(1000000, 0, 0, 800000, 30, 10);
        assertEquals(200000, r.leftCents);
        assertEquals(20000, r.dailyCents);
        assertEquals(SpendToday.TIGHT, r.pace);
    }

    @Test
    public void spendingPastTheMoneyIsOverAndNeverNegative() {
        SpendToday.Result r = SpendToday.compute(1000000, 0, 0, 1200000, 30, 10);
        assertEquals(-200000, r.leftCents);
        assertEquals(0, r.dailyCents);
        assertEquals(SpendToday.OVER, r.pace);
    }

    @Test
    public void savingsAndBillsComeOutBeforeTheDay() {
        // 10,000 income, 2,000 set aside, 3,000 of bills still due: only 5,000 is spendable.
        SpendToday.Result r = SpendToday.compute(1000000, 200000, 300000, 0, 30, 30);
        assertEquals(500000, r.availableCents);
        assertEquals(16666, r.evenCents);
        assertEquals(16666, r.dailyCents);
        assertEquals(SpendToday.CALM, r.pace);
    }

    private static java.util.Set<String> seedHolidays() {
        java.util.Set<String> out = new java.util.HashSet<String>();
        for (int i = 0; i < Payday.SEED_HOLIDAYS.length; i++) {
            out.add(Payday.SEED_HOLIDAYS[i]);
        }
        return out;
    }

    @Test
    public void thePeriodRunsFromPaydayToPayday() {
        // December 2026: the 25th is a Friday, so the period turns on Thursday the 24th.
        Calendar today = day(2026, Calendar.DECEMBER, 12);
        long[] p = SpendToday.period(25, seedHolidays(), today);
        assertEquals(day(2026, Calendar.NOVEMBER, 25).getTimeInMillis(), p[0]);
        assertEquals(day(2026, Calendar.DECEMBER, 24).getTimeInMillis(), p[1]);
        // The last day he counts is the day before the next period starts.
        assertEquals(29, SpendToday.daysBetween(p[0], p[1] - 1L) + 1);
        assertEquals(12, SpendToday.daysBetween(today.getTimeInMillis(), p[1] - 1L) + 1);
    }

    @Test
    public void thePaydayItselfStartsANewPeriod() {
        // The payday moved to Thursday the 24th, so the 24th already belongs to the new period.
        Calendar payday = day(2026, Calendar.DECEMBER, 24);
        long[] p = SpendToday.period(25, seedHolidays(), payday);
        assertEquals(day(2026, Calendar.DECEMBER, 24).getTimeInMillis(), p[0]);
        // 25 January 2027 is a holiday, so it walks back to Sunday the 24th.
        assertEquals(day(2027, Calendar.JANUARY, 24).getTimeInMillis(), p[1]);
    }

    @Test
    public void aShortMonthClampsThePayday() {
        // Payday 30 in a month with 28 days: the period turns on the 28th, not the 30th, and
        // 30 January is a Saturday, so the January payday walks back to Thursday the 28th.
        Calendar today = day(2027, Calendar.FEBRUARY, 10);
        long[] p = SpendToday.period(30, seedHolidays(), today);
        assertEquals(day(2027, Calendar.JANUARY, 28).getTimeInMillis(), p[0]);
        assertEquals(day(2027, Calendar.FEBRUARY, 28).getTimeInMillis(), p[1]);
    }

    @Test
    public void thePaydayComesFromHisOwnSalaryNotTheFallback() {
        List<CycleEngine.Step> steps = new ArrayList<CycleEngine.Step>();
        CycleEngine.Step salary = new CycleEngine.Step();
        salary.kind = "salary";
        salary.day = 24;
        salary.occurrences = 4;
        steps.add(salary);
        assertEquals(24, SpendToday.payday(steps));
        assertFalse(SpendToday.paydayGuessed(steps));
    }

    @Test
    public void oneSalaryIsNotEnoughToTrustTheDay() {
        List<CycleEngine.Step> steps = new ArrayList<CycleEngine.Step>();
        CycleEngine.Step salary = new CycleEngine.Step();
        salary.kind = "salary";
        salary.day = 2;
        salary.occurrences = 1;
        steps.add(salary);
        assertEquals(SpendToday.DEFAULT_PAYDAY, SpendToday.payday(steps));
        assertTrue(SpendToday.paydayGuessed(steps));
    }

    @Test
    public void movingMoneyIsNotSpending() {
        Expense transfer = new Expense();
        transfer.isTransfer = true;
        transfer.category = "تحويل";
        assertFalse(SpendToday.isSpending(transfer));

        Expense payment = new Expense();
        payment.kind = "card_payment";
        assertFalse(SpendToday.isSpending(payment));

        Expense atm = new Expense();
        atm.kind = "atm";
        assertFalse(SpendToday.isSpending(atm));

        Expense withdrawal = new Expense();
        withdrawal.category = "سحب من الصراف";
        assertFalse(SpendToday.isSpending(withdrawal));

        Expense income = new Expense();
        income.direction = "in";
        assertFalse(SpendToday.isSpending(income));

        Expense coffee = new Expense();
        coffee.category = "اكل";
        coffee.amountCents = 4500;
        assertTrue(SpendToday.isSpending(coffee));
    }

    @Test
    public void aRefundIsMoneyBackNotIncome() {
        Expense refund = new Expense();
        refund.direction = "in";
        refund.category = "استرجاع";
        refund.amountCents = 30000;
        assertTrue(SpendToday.isRefund(refund));
        assertFalse(SpendToday.isSpending(refund));

        Expense salary = new Expense();
        salary.direction = "in";
        salary.category = "راتب";
        assertFalse(SpendToday.isRefund(salary));
    }

    @Test
    public void moneyBackFromAClosedPeriodIsItsOwnLine() {
        // 1,000 income, 500 spent, plus 200 back from last period: available is 1,200, not 1,000.
        SpendToday.Result r = SpendToday.compute(100000, 0, 0, 50000, 20000, 30, 30);
        assertEquals(20000, r.adjustmentCents);
        assertEquals(120000, r.availableCents);
        assertEquals(70000, r.leftCents);
        assertEquals(4000, r.evenCents);
        assertEquals(2333, r.dailyCents);
        // Half the money gone with the whole period still ahead: that is behind pace.
        assertEquals(SpendToday.TIGHT, r.pace);
    }

    @Test
    public void withdrawalWordsAreHisToEdit() {
        Expense e = new Expense();
        e.category = "أخرى";
        e.note = "سحب من ماكينة الصراف";
        assertFalse(SpendToday.isSpending(e));

        java.util.List<String> onlyHisWord = new java.util.ArrayList<String>();
        onlyHisWord.add("كاش من البنك");
        assertTrue(SpendToday.isSpending(e, onlyHisWord));

        Expense typed = new Expense();
        typed.category = "أخرى";
        typed.note = "كاش من البنك الأهلي";
        assertFalse(SpendToday.isSpending(typed, onlyHisWord));
    }
}
