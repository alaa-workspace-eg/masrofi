package eg.alaa.masareefy;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Private foreground report reminders. This schedules dates, never messages or recipients. */
final class ReportSchedule {
    enum Rule {
        PAYDAY("payday", "اليوم اللي قبل القبض"),
        MONTHLY("monthly", "يوم ثابت من الشهر"),
        WEEKLY("weekly", "يوم ثابت من الأسبوع");
        final String key, label;
        Rule(String key, String label) { this.key = key; this.label = label; }
        String setting(String suffix) { return "report_schedule_" + key + "_" + suffix; }
    }

    static final class Due {
        final Rule rule;
        final Calendar day;
        Due(Rule rule, Calendar day) { this.rule = rule; this.day = day; }
    }

    static final class Period {
        final Calendar start, end, previous;
        final boolean calendarMonth;
        Period(Calendar start, Calendar end, Calendar previous, boolean calendarMonth) {
            this.start = start; this.end = end; this.previous = previous; this.calendarMonth = calendarMonth;
        }
    }

    static Period period(ExpenseDb db, Due due) {
        Calendar day = (Calendar) due.day.clone();
        Plans.zeroTime(day);
        Calendar end = (Calendar) day.clone();
        Calendar start = (Calendar) day.clone();
        Calendar previous;
        if (due.rule == Rule.WEEKLY) {
            end.add(Calendar.DATE, 1);
            start.add(Calendar.DATE, -6);
            previous = (Calendar) start.clone();
            previous.add(Calendar.DATE, -7);
        } else if (due.rule == Rule.PAYDAY) {
            end.add(Calendar.DATE, 1);
            start = priorPayday(db, end);
            previous = priorPayday(db, start);
        } else {
            start.set(Calendar.DAY_OF_MONTH, 1);
            end = (Calendar) start.clone();
            end.add(Calendar.MONTH, 1);
            previous = (Calendar) start.clone();
            previous.add(Calendar.MONTH, -1);
        }
        return new Period(start, end, previous, due.rule == Rule.MONTHLY);
    }

    private static Calendar priorPayday(ExpenseDb db, Calendar boundary) {
        Calendar month = (Calendar) boundary.clone();
        month.set(Calendar.DAY_OF_MONTH, 1);
        Calendar best = null;
        for (int i = -2; i <= 1; i++) {
            Calendar sample = (Calendar) month.clone();
            sample.add(Calendar.MONTH, i);
            sample.setTimeInMillis(Payday.of(db, sample.get(Calendar.YEAR), sample.get(Calendar.MONTH)).atMs);
            Plans.zeroTime(sample);
            if (sample.before(boundary) && (best == null || sample.after(best))) best = sample;
        }
        return best;
    }

    private ReportSchedule() {}

    static int choice(ExpenseDb db, Rule rule) {
        int fallback = rule == Rule.MONTHLY ? 1 : Calendar.SUNDAY;
        int upper = rule == Rule.MONTHLY ? 31 : Calendar.SATURDAY;
        try {
            int val = Integer.parseInt(db.setting(rule.setting("choice"), ""));
            return val >= 1 && val <= upper ? val : fallback;
        } catch (NumberFormatException e) { return fallback; }
    }

    static boolean enabled(ExpenseDb db, Rule rule) {
        return "1".equals(db.setting(rule.setting("enabled"), "0"));
    }

    static void save(ExpenseDb db, Rule rule, boolean on, int choice, Calendar now) {
        boolean before = enabled(db, rule);
        int previous = choice(db, rule);
        db.setSetting(rule.setting("enabled"), on ? "1" : "0");
        db.setSetting(rule.setting("choice"), Integer.toString(choice));
        if (on && (!before || (rule != Rule.PAYDAY && previous != choice))) {
            db.setSetting(rule.setting("since"), Payday.key(now));
        }
    }

    static List<Due> due(ExpenseDb db, Calendar now) {
        List<Due> result = new ArrayList<>();
        for (Rule rule : Rule.values()) {
            if (!enabled(db, rule)) continue;
            Calendar latest = nearest(db, rule, now, false);
            String key = Payday.key(latest);
            if (key.compareTo(db.setting(rule.setting("since"), Payday.key(now))) >= 0
                    && key.compareTo(db.setting(rule.setting("handled"), "")) > 0) {
                result.add(new Due(rule, latest));
            }
        }
        return result;
    }

    static void dismiss(ExpenseDb db, List<Due> items) {
        for (Due item : items) {
            String day = Payday.key(item.day);
            if (day.compareTo(db.setting(item.rule.setting("handled"), "")) > 0)
                db.setSetting(item.rule.setting("handled"), day);
        }
    }

    static Calendar nearest(ExpenseDb db, Rule rule, Calendar now, boolean upcoming) {
        Calendar today = (Calendar) now.clone();
        Plans.zeroTime(today);
        int picked = choice(db, rule);
        if (rule == Rule.WEEKLY) {
            int lag = (today.get(Calendar.DAY_OF_WEEK) - picked + 7) % 7;
            today.add(Calendar.DATE, upcoming && lag != 0 ? 7 - lag : -lag);
            return today;
        }
        Calendar month = (Calendar) today.clone();
        month.set(Calendar.DAY_OF_MONTH, 1);
        Calendar best = null;
        // Payday may roll into the previous month, and the report is a further calendar day back.
        for (int offset = -2; offset <= 2; offset++) {
            Calendar at = (Calendar) month.clone();
            at.add(Calendar.MONTH, offset);
            if (rule == Rule.MONTHLY) {
                at.set(Calendar.DAY_OF_MONTH, Math.min(picked, at.getActualMaximum(Calendar.DAY_OF_MONTH)));
            } else {
                Payday.Result payday = Payday.of(db, at.get(Calendar.YEAR), at.get(Calendar.MONTH));
                at.setTimeInMillis(payday.atMs);
                Plans.zeroTime(at);
                at.add(Calendar.DATE, -1);
            }
            if (upcoming ? at.before(today) : at.after(today)) continue;
            if (best == null || (upcoming ? at.before(best) : at.after(best))) best = at;
        }
        return best;
    }
}
