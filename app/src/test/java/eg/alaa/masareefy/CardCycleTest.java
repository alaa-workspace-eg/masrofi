package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Calendar;

/**
 * The card cycle his way: the period opens on the start day, closes on the closing day in the month
 * after, and is paid on the payment day in the month after that. Invented card, invented numbers.
 */
@RunWith(RobolectricTestRunner.class)
public class CardCycleTest {

    /** The three days are his to change: what he saves is what the next cycle is built from. */
    @Test
    public void editingTheCycleSticks() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Card k = card(11, 10, 5);
        long id = db.insertCard(k);
        Card saved = db.card(id);
        saved.startDay = 25;
        saved.closingDay = 24;
        saved.dueDay = 20;
        db.updateCard(saved);
        Card back = db.card(id);
        assertEquals(25, back.startDay);
        assertEquals(24, back.closingDay);
        assertEquals(20, back.dueDay);
        Calendar closing = Cards.nextClosing(back, day(2026, Calendar.DECEMBER, 20));
        assertEquals("2026-12-24", stamp(closing));
        Calendar paid = Cards.dueFor(back, closing);
        assertEquals("2027-1-20", stamp(paid));
        db.close();
    }

    /**
     * «سددت» settles the next payment now: the balance drops at that moment, and the statement that
     * arrives later must not charge that month a second time.
     */
    @Test
    public void payingEarlyMovesTheBalanceOnce() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Card k = card(11, 10, 5);
        long cardId = db.insertCard(k);
        Card saved = db.card(cardId);

        Installment in = new Installment();
        in.cardId = cardId;
        in.name = "plan";
        in.totalCents = 300000L;
        in.payments = 3;
        Calendar first = Calendar.getInstance();
        first.add(Calendar.MONTH, 1);
        first.set(Calendar.DAY_OF_MONTH, 5);
        first.set(Calendar.HOUR_OF_DAY, 0);
        first.set(Calendar.MINUTE, 0);
        first.set(Calendar.SECOND, 0);
        first.set(Calendar.MILLISECOND, 0);
        in.firstDueAt = first.getTimeInMillis();
        long inId = db.insertInstallment(in);

        Installment held = db.installment(inId);
        Calendar today = Calendar.getInstance();
        assertEquals(300000L, Cards.remaining(held, today));

        long expenseId = InstallmentEngine.payNext(db, held, saved, "أقساط", "كريديت");
        assertEquals(true, expenseId > 0L);

        Installment after = db.installment(inId);
        assertEquals(1, Cards.paidCount(after, today));
        assertEquals(200000L, Cards.remaining(after, today));
        // The charge is keyed on the due date it settled, so the monthly pass will skip it.
        assertEquals(true, db.chargeExists(inId, first.getTimeInMillis()));

        // The due date passes: the count stays where it is and the balance does not move again.
        Calendar later = Calendar.getInstance();
        later.setTimeInMillis(first.getTimeInMillis());
        later.add(Calendar.DAY_OF_MONTH, 2);
        assertEquals(1, Cards.paidCount(after, later));
        assertEquals(200000L, Cards.remaining(after, later));
        db.close();
    }

    /** A payday he set by hand for one month moves that month and leaves the others alone. */
    @Test
    public void aPaydaySetForOneMonthStaysInThatMonth() {
        ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication());
        Calendar dec = day(2026, Calendar.DECEMBER, 1);
        int year = dec.get(Calendar.YEAR);
        int month = dec.get(Calendar.MONTH);
        assertEquals(Payday.BASE_DAY, Payday.baseDayFor(db, year, month));

        Payday.setOverride(db, year, month, 28);
        assertEquals(28, Payday.baseDayFor(db, year, month));
        assertEquals(true, Payday.overridden(db, year, month));
        // 28 December 2026 is a Monday, so the walk does not move it.
        assertEquals(28, Payday.of(db, year, month).day);
        // The month after keeps the usual day.
        Calendar jan = day(2027, Calendar.JANUARY, 1);
        assertEquals(Payday.BASE_DAY, Payday.baseDayFor(db, jan.get(Calendar.YEAR),
                jan.get(Calendar.MONTH)));

        Payday.setOverride(db, year, month, 0);
        assertEquals(false, Payday.overridden(db, year, month));
        assertEquals(Payday.BASE_DAY, Payday.baseDayFor(db, year, month));
        db.close();
    }

    private Card card(int start, int close, int pay) {
        Card k = new Card();
        k.name = "card";
        k.limitCents = 3000000L;
        k.startDay = start;
        k.closingDay = close;
        k.dueDay = pay;
        return k;
    }

    private Calendar day(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.set(y, m, d, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }

    private String stamp(Calendar c) {
        return c.get(Calendar.YEAR) + "-" + (c.get(Calendar.MONTH) + 1) + "-" + c.get(Calendar.DAY_OF_MONTH);
    }

    /** His CIB card: opens the 11th, closes the 10th, paid the 5th of the month after the close. */
    @Test
    public void theThreeDaysHeGave() {
        Card k = card(11, 10, 5);
        Calendar closing = Cards.nextClosing(k, day(2026, Calendar.DECEMBER, 20));
        assertEquals("2027-1-10", stamp(closing));
        assertEquals("2026-12-11", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2027-2-5", stamp(Cards.dueFor(k, closing)));
    }

    /**
     * A purchase on the 6th to the 10th is on the statement that closes that same month, paid the
     * 5th of the month after. His statement runs 11 November to 9 December, closes 10 December and
     * is due 5 January.
     */
    @Test
    public void aPurchaseBetweenTheFifthAndTheTenthStaysOnThisMonthsStatement() {
        Card k = card(11, 10, 5);
        Calendar closing = Cards.nextClosing(k, day(2026, Calendar.DECEMBER, 7));
        assertEquals("2026-12-10", stamp(closing));
        assertEquals("2026-11-11", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2027-1-5", stamp(Cards.dueFor(k, closing)));
    }

    /** Before the closing day the same statement is still the one coming. */
    @Test
    public void theSameStatementBeforeAndAfterTheStartDay() {
        Card k = card(11, 10, 5);
        assertEquals("2027-1-10", stamp(Cards.nextClosing(k, day(2027, Calendar.JANUARY, 3))));
        assertEquals("2027-1-10", stamp(Cards.nextClosing(k, day(2027, Calendar.JANUARY, 9))));
    }

    /** On the closing day itself the statement has closed, so the one ahead is next month's. */
    @Test
    public void closingDayItselfMovesOn() {
        Card k = card(11, 10, 5);
        assertEquals("2027-2-10", stamp(Cards.nextClosing(k, day(2027, Calendar.JANUARY, 10))));
    }

    /** February has no 31st, so a card closing on the 31st closes on its last day. */
    @Test
    public void februaryClamps() {
        Card k = card(28, 31, 30);
        Calendar closing = Cards.nextClosing(k, day(2027, Calendar.FEBRUARY, 5));
        assertEquals("2027-2-28", stamp(closing));
        assertEquals("2027-2-28", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2027-3-30", stamp(Cards.dueFor(k, closing)));
    }

    /** A leap February keeps its 29th, and a payment day past the end of the month clamps too. */
    @Test
    public void leapFebruaryKeepsItsExtraDay() {
        Card k = card(28, 31, 30);
        Calendar closing = Cards.nextClosing(k, day(2028, Calendar.FEBRUARY, 5));
        assertEquals("2028-2-29", stamp(closing));
        assertEquals("2028-2-28", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2028-3-30", stamp(Cards.dueFor(k, closing)));

        Card late = card(11, 10, 31);
        assertEquals("2027-2-28", stamp(Cards.dueFor(late, day(2027, Calendar.JANUARY, 10))));
        assertEquals("2028-2-29", stamp(Cards.dueFor(late, day(2028, Calendar.JANUARY, 10))));
    }

    /** A period that spans two months still clamps the start day to the month it opens in. */
    @Test
    public void aCrossMonthPeriodClampsItsStartDay() {
        Card k = card(25, 5, 20);
        Calendar closing = Cards.nextClosing(k, day(2027, Calendar.MARCH, 1));
        assertEquals("2027-3-5", stamp(closing));
        assertEquals("2027-2-25", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2027-4-20", stamp(Cards.dueFor(k, closing)));

        Card early = card(31, 5, 20);
        assertEquals("2027-2-28", stamp(Cards.cycleOpen(early, day(2027, Calendar.MARCH, 5))));
    }

    /** Payment is in the month after the close even when its day comes earlier in the month. */
    @Test
    public void paymentIsInTheMonthAfterTheClose() {
        Card k = card(26, 25, 20);
        Calendar closing = Cards.nextClosing(k, day(2026, Calendar.DECEMBER, 1));
        assertEquals("2026-12-25", stamp(closing));
        assertEquals("2026-11-26", stamp(Cards.cycleOpen(k, closing)));
        assertEquals("2027-1-20", stamp(Cards.dueFor(k, closing)));
    }
}
