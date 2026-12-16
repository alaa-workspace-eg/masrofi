package eg.alaa.masareefy;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class ReportScheduleTest {
    private static Calendar day(int year, int month, int d) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, d, 12, 0);
        return c;
    }

    @Test public void paydayReminderFollowsOverrideHolidayAndWeekendAcrossMonths() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Payday.setOverride(db, 2027, Calendar.MARCH, 1);
            Payday.saveHolidays(db, Collections.singletonList("2027-03-01"));
            Calendar next = ReportSchedule.nearest(db, ReportSchedule.Rule.PAYDAY, day(2027, 2, 25), true);
            assertEquals("2027-02-27", Payday.key(next));
        }
    }

    @Test public void independentRulesCanCoincideAndDoNotRepeatAfterDismissal() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Calendar start = day(2026, 12, 12);
            ReportSchedule.save(db, ReportSchedule.Rule.PAYDAY, true, 1, start);
            ReportSchedule.save(db, ReportSchedule.Rule.MONTHLY, true, 23, start);
            ReportSchedule.save(db, ReportSchedule.Rule.WEEKLY, true, Calendar.WEDNESDAY, start);
            Calendar reopened = day(2026, 12, 24);
            List<ReportSchedule.Due> due = ReportSchedule.due(db, reopened);
            assertEquals(3, due.size());
            for (ReportSchedule.Due item : due) assertEquals("2026-12-23", Payday.key(item.day));
            ReportSchedule.dismiss(db, due);
            assertTrue(ReportSchedule.due(db, reopened).isEmpty());
            assertEquals(1, ReportSchedule.due(db, day(2026, 12, 30)).size());
        }
    }

    @Test public void shorterMonthsClampAndNewRulesDoNotBackfillBeforeActivation() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            Calendar today = day(2027, 2, 4);
            ReportSchedule.save(db, ReportSchedule.Rule.MONTHLY, true, 31, today);
            assertTrue(ReportSchedule.due(db, today).isEmpty());
            assertEquals("2027-02-28", Payday.key(ReportSchedule.nearest(
                    db, ReportSchedule.Rule.MONTHLY, today, true)));
        }
    }

    @Test public void scheduledRangesUseTheDueDateNotTheOpenDate() {
        try (ExpenseDb db = new ExpenseDb(RuntimeEnvironment.getApplication(), null)) {
            ReportSchedule.Period week = ReportSchedule.period(db,
                    new ReportSchedule.Due(ReportSchedule.Rule.WEEKLY, day(2027, 1, 3)));
            assertEquals("2026-12-28", Payday.key(week.start));
            assertEquals("2027-01-04", Payday.key(week.end));
            ReportSchedule.Period month = ReportSchedule.period(db,
                    new ReportSchedule.Due(ReportSchedule.Rule.MONTHLY, day(2027, 1, 15)));
            assertEquals("2027-01-01", Payday.key(month.start));
            assertEquals("2027-02-01", Payday.key(month.end));
            Payday.setOverride(db, 2027, Calendar.MARCH, 1);
            Payday.saveHolidays(db, Collections.singletonList("2027-03-01"));
            ReportSchedule.Period cycle = ReportSchedule.period(db,
                    new ReportSchedule.Due(ReportSchedule.Rule.PAYDAY, day(2027, 2, 27)));
            assertEquals("2027-02-25", Payday.key(cycle.start));
            assertEquals("2027-02-28", Payday.key(cycle.end));
        }
    }
}
