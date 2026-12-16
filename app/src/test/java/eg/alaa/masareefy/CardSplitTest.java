package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * The card's bar: what the closed statement already charged (مستحق) and what the open cycle will
 * put on the next one (قادم). «متأخر» is a different claim, and only ever true when the day the
 * closed statement was due has passed and nothing was paid against it.
 */
@RunWith(RobolectricTestRunner.class)
public class CardSplitTest {

    private final List<Installment> none = new ArrayList<Installment>();

    /** Two cycles of purchases land on their own sides of the bar. */
    @Test
    public void eachCycleGoesToItsOwnSide() {
        Cards.Split s = Cards.split(none, 400000L, 600000L, 0L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2026, Calendar.DECEMBER, 20));
        assertEquals(400000L, s.due);
        assertEquals(600000L, s.next);
        assertFalse(s.overdue);
    }

    /** A payment against the closed statement brings مستحق down, never below zero. */
    @Test
    public void payingBringsTheClosedSideDown() {
        Cards.Split s = Cards.split(none, 400000L, 600000L, 150000L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2026, Calendar.DECEMBER, 20));
        assertEquals(250000L, s.due);
        Cards.Split over = Cards.split(none, 400000L, 600000L, 500000L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2026, Calendar.DECEMBER, 20));
        assertEquals(0L, over.due);
    }

    /** An amount that is simply not due yet is never red. */
    @Test
    public void notDueYetIsNotOverdue() {
        Cards.Split s = Cards.split(none, 400000L, 0L, 0L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2026, Calendar.DECEMBER, 20));
        assertFalse(s.overdue);
    }

    /** The day passed with nothing paid: that is what «متأخر» is for. */
    @Test
    public void theDayPassedWithNothingPaid() {
        Cards.Split s = Cards.split(none, 400000L, 0L, 0L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2027, Calendar.JANUARY, 9));
        assertTrue(s.overdue);
        assertEquals(400000L, s.due);
    }

    /** Something paid and the day passed: what is left is late, and what he paid is not. */
    @Test
    public void aPartPaymentLeavesTheRestLate() {
        Cards.Split s = Cards.split(none, 400000L, 0L, 100000L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2027, Calendar.JANUARY, 9));
        assertTrue(s.overdue);
        assertEquals(300000L, s.due);
    }

    /** Paid in full after the day passed: nothing is owed, so nothing is late. */
    @Test
    public void paidInFullIsNeverLate() {
        Cards.Split s = Cards.split(none, 400000L, 0L, 400000L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2027, Calendar.JANUARY, 9));
        assertFalse(s.overdue);
        assertEquals(0L, s.due);
    }

    /** Nothing owed at all: nothing to shout about. */
    @Test
    public void anEmptyCardIsQuiet() {
        Cards.Split s = Cards.split(none, 0L, 0L, 0L,
                day(2026, Calendar.DECEMBER, 10), day(2027, Calendar.JANUARY, 5),
                day(2027, Calendar.JANUARY, 9));
        assertFalse(s.overdue);
        assertEquals(0L, s.due);
        assertEquals(0L, s.next);
    }

    private Calendar day(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.set(y, m, d, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c;
    }
}
