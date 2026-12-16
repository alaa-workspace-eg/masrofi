package eg.alaa.masareefy;

import java.util.Calendar;
import java.util.GregorianCalendar;
import java.util.Locale;
import java.util.TimeZone;

/** A statement is a bank snapshot, not a movement or a second purchase. */
final class BankCardStatement {
    private static final TimeZone CAIRO = TimeZone.getTimeZone("Africa/Cairo");
    final int monthKey;
    final long dueAt, total, minimum;
    BankCardStatement(int monthKey, long dueAt, long total, long minimum) {
        this.monthKey = monthKey; this.dueAt = dueAt; this.total = total; this.minimum = minimum;
    }

    static BankCardStatement parse(String period, String due, long total, long minimum) {
        String[] parts = period.trim().split("\\s+");
        if (parts.length != 2 || !parts[1].matches("20[0-9]{2}") || total < 0 || minimum < 0) return null;
        String[] months = {"يناير", "فبراير", "مارس", "ابريل", "مايو", "يونيو", "يوليو", "اغسطس", "سبتمبر", "اكتوبر", "نوفمبر", "ديسمبر"};
        String name = parts[0].replace('أ', 'ا').replace('إ', 'ا');
        int month = java.util.Arrays.asList(months).indexOf(name);
        if (month < 0) return null;
        try {
            int year = Integer.parseInt(parts[1]);
            String[] date = due.split("/");
            int day = Integer.parseInt(date[0]), target = Integer.parseInt(date[1]) - 1;
            if (target < 0 || target > 11) return null;
            int distance = (target - month + 12) % 12;
            if (distance > 2) return null;
            Calendar c = new GregorianCalendar(CAIRO);
            c.clear(); c.setLenient(false);
            c.set(target < month ? year + 1 : year, target, day, 0, 0, 0);
            return new BankCardStatement(year * 100 + month + 1, c.getTimeInMillis(), total, minimum);
        } catch (RuntimeException invalid) { return null; }
    }

    static int key(Calendar date) {
        Calendar c = Calendar.getInstance(CAIRO);
        c.setTimeInMillis(date.getTimeInMillis());
        return c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1;
    }

    String shownDate() {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("d MMMM yyyy", new Locale("ar", "EG"));
        format.setTimeZone(CAIRO);
        return Fmt.digits(format.format(new java.util.Date(dueAt)));
    }
}
