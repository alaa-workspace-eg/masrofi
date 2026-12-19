package eg.alaa.masareefy;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;

/** Money + text helpers. Amounts are stored in piastres (integer) to avoid float drift. */
public final class Fmt {

    /**
     * A count line with Arabic-Indic digits. Only for strings that carry no money: these hold a
     * count of days, months or installments, and every digit in them is that count.
     */
    public static String count(android.content.Context c, int resId, Object... args) {
        return digits(c.getString(resId, args));
    }

    /** The same for a plural string: the quantity still picks the wording, the digits are shaped. */
    public static String countPlural(android.content.Context c, int pluralsId, int quantity,
                                     Object... args) {
        return digits(c.getResources().getQuantityString(pluralsId, quantity, args));
    }

    /** The same number in Arabic-Indic digits, for text that sits beside Arabic-Indic dates. */
    /** Arabic-Indic digits turned back into the Latin ones every parser and box expects. */
    public static String latin(String in) {
        if (in == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(in.length());
        for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                out.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                out.append((char) ('0' + (c - '\u06F0')));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    /**
     * Kept as the one place every figure passes through, and it no longer changes anything: the
     * app shows Latin digits everywhere (0-9, «,» for thousands, «.» for the decimal point), so
     * the Arabic-Indic shaping this used to do is gone. Having one funnel means the decision
     * lives in a single line instead of a hundred call sites.
     */
    public static String digits(String in) {
        return in == null ? "" : in;
    }


    /**
     * A date formatter that keeps the Arabic month names and writes Latin digits.
     */
    public static java.text.SimpleDateFormat arDate(String pattern) {
        // The digits are converted on the way out rather than through the locale, because
        // Android's SimpleDateFormat does not expose its decimal symbols. The month names stay
        // Arabic; every figure in the result is Latin.
        return new java.text.SimpleDateFormat(pattern, new Locale("ar", "EG")) {
            @Override
            public StringBuffer format(java.util.Date date, StringBuffer toAppendTo,
                                       java.text.FieldPosition pos) {
                StringBuffer out = super.format(date, toAppendTo, pos);
                String plain = latin(out.toString());
                out.setLength(0);
                return out.append(plain);
            }
        };
    }

    private static final DecimalFormat MONEY;

    static {
        DecimalFormatSymbols s = new DecimalFormatSymbols(Locale.US);
        MONEY = new DecimalFormat("#,##0.00", s);
    }

    private Fmt() {
    }

    /** When true every amount on screen renders as dots: the eye toggle on the home header. */
    public static boolean hideAmounts;

    /** Money as it is shown: two decimals always, in Arabic-Indic digits like the rest of the screen. */
    public static String money(long cents) {
        if (hideAmounts) {
            return "•••";
        }
        return digits(MONEY.format(cents / 100.0));
    }

    /** The same money in Latin digits, for a box whose text is read back and parsed. */
    public static String moneyPlain(long cents) {
        if (hideAmounts) {
            return "•••";
        }
        return MONEY.format(cents / 100.0);
    }

    /** Parses "1,234.50", "1234,50" or "1250" into piastres. Returns -1 when unparseable. */
    /**
     * Like parseCents, but a typed minus sign is honoured and a blank box is zero rather than the
     * -1 "nothing parsed" sentinel. The sentinel is not money: turning it into a number once saved
     * an account with one piastre in it.
     */
    public static long parseSignedCents(String raw) {
        if (raw == null) {
            return 0L;
        }
        String s = raw.trim();
        boolean neg = s.startsWith("-");
        if (neg) {
            s = s.substring(1);
        }
        long cents = parseCents(s);
        if (cents < 0) {
            cents = 0;
        }
        return neg ? -cents : cents;
    }

    public static long parseCents(String raw) {
        if (raw == null) {
            return -1L;
        }
        String s = latin(raw.trim()).replace(" ", "").replace("\u00A0", "");
        // U+066C is the Arabic thousands separator and U+066B its decimal point. Left in, the
        // number stops being a number and the whole message is dropped, which is how an amount
        // of 2,500.10 disappeared.
        s = s.replace('\u066C', ',');
        s = s.replace('\u066B', '.');
        s = s.replace(',', '.');
        if (s.length() == 0) {
            return -1L;
        }
        int dots = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '.') {
                dots++;
            }
        }
        if (dots > 1) {
            int last = s.lastIndexOf('.');
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c == '.' && i != last) {
                    continue;
                }
                sb.append(c);
            }
            s = sb.toString();
        }
        try {
            java.math.BigDecimal bd = new java.math.BigDecimal(s);
            return bd.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact();
        } catch (Exception e) {
            return -1L;
        }
    }
}
