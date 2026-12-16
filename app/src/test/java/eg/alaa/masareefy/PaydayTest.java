package eg.alaa.masareefy;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/** The payday rule, checked against the dates he gave and against the months around them. */
public class PaydayTest {

    private Set<String> seed() {
        Set<String> s = new HashSet<String>();
        for (int i = 0; i < Payday.SEED_HOLIDAYS.length; i++) {
            s.add(Payday.SEED_HOLIDAYS[i]);
        }
        return s;
    }

    private String day(Payday.Result r) {
        return r.year + "-" + (r.month + 1) + "-" + r.day;
    }

    @Test
    public void decemberTwentySixStepsBackToThursdayTheTwentyFourth() {
        // He gave this one himself: the 25th is a Friday, so the payday is Thursday the 24th.
        Payday.Result r = Payday.of(2026, Calendar.DECEMBER, 25, seed());
        assertEquals("2026-12-24", day(r));
        assertTrue(r.moved);
        assertEquals(Calendar.THURSDAY, weekday(r));
    }

    @Test
    public void septemberAndDecemberTwentySevenBothStepBackTwoDays() {
        Payday.Result sep = Payday.of(2027, Calendar.SEPTEMBER, 25, seed());
        assertEquals("2027-9-23", day(sep));
        assertEquals(Calendar.THURSDAY, weekday(sep));

        Payday.Result dec = Payday.of(2027, Calendar.DECEMBER, 25, seed());
        assertEquals("2027-12-23", day(dec));
        assertEquals(Calendar.THURSDAY, weekday(dec));
    }

    @Test
    public void aWorkingTwentyFifthStaysPut() {
        Payday.Result nov = Payday.of(2026, Calendar.NOVEMBER, 25, seed());
        assertEquals("2026-11-25", day(nov));
        assertFalse(nov.moved);
    }

    @Test
    public void anOfficialHolidayOnTheTwentyFifthMovesTheDay() {
        // 25 January is Revolution Day. In 2027 it is a Monday, so the day moves off it.
        Payday.Result r = Payday.of(2027, Calendar.JANUARY, 25, seed());
        assertTrue("the 25th is a holiday, so the payday cannot be the 25th",
                !"2027-1-25".equals(day(r)));
        assertEquals(Calendar.SUNDAY, weekday(r));
    }

    @Test
    public void aHolidayOnTheTwentySixthLeavesTheTwentyFifthAlone() {
        // The payday is the last working day before a holiday, and when the 25th is that day it stays.
        Set<String> hol = seed();
        hol.add("2026-11-26");
        Payday.Result r = Payday.of(2026, Calendar.NOVEMBER, 25, hol);
        assertEquals("2026-11-25", day(r));
        assertFalse(r.moved);
    }

    @Test
    public void theAnswerIsAlwaysAWorkingDay() {
        Set<String> hol = seed();
        for (int year = 2026; year <= 2028; year++) {
            for (int month = 0; month < 12; month++) {
                Payday.Result r = Payday.of(year, month, 25, hol);
                Calendar c = Calendar.getInstance();
                c.set(r.year, r.month, r.day, 12, 0, 0);
                assertTrue("not a working day: " + day(r), Payday.working(c, hol));
                assertFalse("stepped too far: " + day(r), r.day < 18);
            }
        }
    }

    private int weekday(Payday.Result r) {
        Calendar c = Calendar.getInstance();
        c.set(r.year, r.month, r.day, 12, 0, 0);
        return c.get(Calendar.DAY_OF_WEEK);
    }
}
