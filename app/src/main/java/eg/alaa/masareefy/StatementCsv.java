package eg.alaa.masareefy;

import java.io.IOException;
import java.io.Reader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads and compares a statement on device. Does not post, edit, or log any transaction. */
final class StatementCsv {
    private static final int MAX_CHARS = 2_000_000, MAX_LINES = 5001;
    private static final Pattern YMD = Pattern.compile("\\d{4}[-/]\\d{1,2}[-/]\\d{1,2}");
    private static final Pattern DMY = Pattern.compile("\\d{1,2}[-/]\\d{1,2}[-/]\\d{4}");
    private static final Pattern MONEY = Pattern.compile("[+-]?(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:\\.[0-9]{1,2})?");

    static class Line {
        String day, description;
        long signedCents;
    }

    static class Comparison {
        int matched;
        String first, last;
        final Map<Line, List<Expense>> candidates = new HashMap<>();
        final List<Line> matchedLines = new ArrayList<>();
        final List<Line> notInApp = new ArrayList<>(), ambiguous = new ArrayList<>();
        final List<Expense> notInStatement = new ArrayList<>();
    }

    static List<Line> read(Reader in, boolean dayFirst) throws IOException {
        StringBuilder doc = new StringBuilder();
        char[] buf = new char[4096];
        for (int n; (n = in.read(buf)) != -1;) {
            if (doc.length() + n > MAX_CHARS) throw new IOException("الملف أكبر من الحد المسموح");
            doc.append(buf, 0, n);
        }
        if (doc.length() > 0 && doc.charAt(0) == '\ufeff') doc.deleteCharAt(0);
        if (doc.length() == 0) throw new IOException("الملف فاضي");
        String first = doc.toString().split("[\r\n]", 2)[0];
        char separator = first.indexOf(';') >= 0 ? ';' : first.indexOf('\t') >= 0 ? '\t' : ',';
        List<List<String>> rows = rows(doc, separator);
        if (rows.isEmpty()) throw new IOException("مفيش عناوين أعمدة");
        List<String> h = rows.get(0);
        int date = col(h, "date", "transaction date", "posting date", "التاريخ", "تاريخ العملية");
        int desc = col(h, "description", "merchant", "details", "الوصف", "البيان", "التفاصيل");
        int amount = col(h, "amount", "transaction amount", "signed amount", "المبلغ");
        int debit = col(h, "debit", "withdrawal", "مدين", "خصم");
        int credit = col(h, "credit", "deposit", "دائن", "إيداع");
        if (date < 0 || (amount < 0 && (debit < 0 || credit < 0))) {
            throw new IOException("محتاج عمود تاريخ وعمود مبلغ موقّع، أو عمودي مدين ودائن");
        }
        List<Line> out = new ArrayList<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            Line l = new Line();
            try {
                if (r.size() != h.size()) throw new IllegalArgumentException();
                l.day = day(cell(r, date), dayFirst);
                l.description = cell(r, desc);
                // Prefer separate columns if the bank provides them, since their sign is explicit.
                if (debit >= 0 && credit >= 0) {
                    long d = cents(cell(r, debit)), c = cents(cell(r, credit));
                    if (d < 0 || c < 0 || (d > 0 && c > 0)) throw new IllegalArgumentException();
                    l.signedCents = c - d;
                } else {
                    l.signedCents = cents(cell(r, amount));
                }
                if (l.signedCents == 0) throw new IllegalArgumentException();
            } catch (IllegalArgumentException e) {
                throw new IOException("راجع تاريخ ومبلغ سجل رقم " + Fmt.digits(Integer.toString(i + 1)) + " في الملف");
            }
            out.add(l);
        }
        if (out.isEmpty()) throw new IOException("مفيش حركات في الملف");
        return out;
    }

    static Comparison compare(List<Line> lines, List<Expense> rows, String mask, TimeZone zone) {
        return compare(lines, rows, 0L, mask, zone);
    }

    static Comparison compare(List<Line> lines, List<Expense> rows, long accountId, String mask, TimeZone zone) {
        boolean hasMask = mask != null && !mask.trim().isEmpty();
        if (accountId <= 0 && !hasMask) throw new IllegalArgumentException("account required");
        Map<String, List<Expense>> app = new HashMap<>();
        Map<String, List<Line>> bank = new HashMap<>();
        String first = lines.get(0).day, last = first;
        for (Line l : lines) {
            if (l.day.compareTo(first) < 0) first = l.day;
            if (l.day.compareTo(last) > 0) last = l.day;
            bank.computeIfAbsent(key(l.day, l.signedCents), k -> new ArrayList<>()).add(l);
        }
        SimpleDateFormat f = iso(); f.setTimeZone(zone);
        for (Expense e : rows) {
            boolean same = e.accountId > 0 && accountId > 0 ? e.accountId == accountId
                    : hasMask && mask.equals(e.accountMask);
            if (!same) continue;
            String day = f.format(e.createdAt);
            if (day.compareTo(first) < 0 || day.compareTo(last) > 0) continue;
            long signed = "in".equals(e.direction) ? e.amountCents : -e.amountCents;
            app.computeIfAbsent(key(day, signed), k -> new ArrayList<>()).add(e);
        }
        Comparison result = new Comparison();
        result.first = first; result.last = last;
        for (Line l : lines) {
            String key = key(l.day, l.signedCents);
            List<Expense> a = app.get(key);
            if (a == null) result.notInApp.add(l);
            else {
                result.candidates.put(l, a);
                if (a.size() != 1 || bank.get(key).size() != 1) result.ambiguous.add(l);
                else { result.matched++; result.matchedLines.add(l); }
            }
        }
        for (Map.Entry<String, List<Expense>> x : app.entrySet()) {
            if (!bank.containsKey(x.getKey())) result.notInStatement.addAll(x.getValue());
        }
        result.notInStatement.sort(java.util.Comparator.comparingLong(e -> e.createdAt));
        return result;
    }

    private static String key(String day, long signed) { return day + ":" + signed; }
    private static String cell(List<String> cells, int i) { return i >= 0 && i < cells.size() ? cells.get(i).trim() : ""; }
    private static int col(List<String> h, String... options) {
        for (String option : options) {
            for (int i = 0; i < h.size(); i++) if (option.equals(h.get(i).trim().toLowerCase(Locale.ROOT))) return i;
        }
        return -1;
    }

    private static List<List<String>> rows(CharSequence s, char sep) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false, afterQuote = false;
        for (int i = 0; i <= s.length(); i++) {
            char ch = i == s.length() ? '\n' : s.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < s.length() && s.charAt(i + 1) == '"') { cell.append('"'); i++; }
                    else { quoted = false; afterQuote = true; }
                } else cell.append(ch);
            } else if (ch == sep || ch == '\n' || ch == '\r') {
                row.add(cell.toString()); cell.setLength(0); afterQuote = false;
                if (ch != sep) {
                    if (row.size() > 1 || !row.get(0).trim().isEmpty()) rows.add(row);
                    if (rows.size() > MAX_LINES) throw new IOException("عدد سجلات الملف أكبر من الحد المسموح");
                    row = new ArrayList<>();
                    if (ch == '\r' && i + 1 < s.length() && s.charAt(i + 1) == '\n') i++;
                }
            } else if (ch == '"' && cell.length() == 0 && !afterQuote) quoted = true;
            else if (!afterQuote && ch != '"') cell.append(ch);
            else if (!Character.isWhitespace(ch)) throw new IOException("علامات الاقتباس في الـ CSV مش سليمة");
        }
        if (quoted) throw new IOException("علامات الاقتباس في الـ CSV مش سليمة");
        return rows;
    }

    private static String latin(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i); int d = Character.digit(c, 10);
            b.append(d >= 0 ? (char) ('0' + d) : c == '٫' ? '.' : c == '٬' ? ',' : c);
        }
        return b.toString();
    }
    private static String day(String input, boolean dayFirst) {
        String s = latin(input).replace('/', '-');
        String format;
        if (YMD.matcher(s).matches()) format = "yyyy-M-d";
        else if (DMY.matcher(s).matches()) format = dayFirst ? "d-M-yyyy" : "M-d-yyyy";
        else throw new IllegalArgumentException();
        SimpleDateFormat f = new SimpleDateFormat(format, Locale.US);
        f.setLenient(false);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        try { return iso().format(f.parse(s)); }
        catch (java.text.ParseException e) { throw new IllegalArgumentException(e); }
    }
    private static SimpleDateFormat iso() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }
    private static long cents(String input) {
        if (input.isEmpty()) return 0;
        String s = latin(input);
        Matcher m = MONEY.matcher(s);
        if (!m.matches()) throw new IllegalArgumentException();
        try { return new java.math.BigDecimal(s.replace(",", "")).movePointRight(2).longValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException(e); }
    }
}
