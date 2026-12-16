package eg.alaa.masareefy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The keyword gate in front of the parser, and the background-reading switch. */
public final class SmsSettings {

    private static final String PREFS = "masrofi";
    private static final String KEY_WORDS = "sms_keywords";
    private static final String KEY_AUTO = "sms_auto";

    /**
     * Seeded from what Egyptian banks actually write. He can add his own bank's wording.
     *
     * A currency word is not in here on purpose: "جنيه" and "EGP" sit in every operator balance
     * notice and every bundle advert, so a list that carried them let اتصالات and the like through
     * the gate. What earns a message a place is the thing a bank says when it moves money.
     */
    public static final String[] DEFAULT_WORDS = {
            "debited", "was charged", "credited", "purchase", "payment", "card ending",
            "تم خصم", "تم شراء", "عملية شراء", "تم إيداع", "تم سحب", "بطاقتك", "تم تحويل",
            "تحويل لحظي", "سحب صراف", "قيد راتب", "تم رد", "تم تقسيط", "الحد الأدنى للسداد", "تم استلام مبلغ", "رقم العملية", "تم دفع", "سداد"
    };

    /** Words the old default list carried that can never carry a transaction on their own. */
    private static final String[] CURRENCY_ONLY = {
            "EGP", "ج.م", "جنيه", "USD", "LE", "SAR", "GBP", "EUR", "QAR", "KWD", "AED", "TRY",
            "available balance", "رصيد حسابك", "الرصيد المتوفر", "الرصيد المتاح"
    };

    /** What a bank says when money actually moved. A message carrying one of these always passes. */
    private static final String[] MOVES_MONEY = {
            "debited", "was charged", "credited", "purchase", "payment", "transfer", "withdrew",
            "تم خصم", "تم شراء", "عملية شراء", "تم إيداع", "تم سحب", "تم تحويل", "تحويل لحظي",
            "تم دفع", "سداد", "دفعت", "سحب صراف", "قيد راتب", "تم رد", "تم تقسيط", "الحد الأدنى للسداد", "تم استلام مبلغ"
    };

    /**
     * Operator wording: bundles, balances, renewals, adverts. It never means a purchase, and a
     * message carrying it is only read when it also carries a word from MOVES_MONEY.
     */
    private static final String[] NOT_A_PURCHASE = {
            "باقة", "باقتك", "الباقات", "ميجا", "ميجابايت", "دقايق", "دقيقة", "كلمتك", "رسايلك",
            "صلاحية", "تجديد", "جدد", "اشترك", "اشتراكك", "عرض", "عروض", "خدمة العملاء",
            "رصيدك الحالي", "استعلام", "كود", "bundle", "renew", "subscribe", "offer", "minutes",
            "etisalat", "vodafone", "orange", "we ", "اتصالات", "فودافون", "أورنج", "اورنج"
    };

    private static final String KEY_VERSION = "sms_keywords_v2";

    private SmsSettings() {
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static List<String> keywords(Context c) {
        String raw = prefs(c).getString(KEY_WORDS, null);
        if (raw != null && !prefs(c).getBoolean(KEY_VERSION, false)) {
            // A list saved by an older build still carries the currency words, which is exactly
            // what let operator notices through. Drop those once, keep everything he added.
            raw = stripCurrencyOnly(raw);
            prefs(c).edit().putString(KEY_WORDS, raw).putBoolean(KEY_VERSION, true).apply();
        }
        List<String> out = new ArrayList<String>();
        if (raw == null) {
            for (int i = 0; i < DEFAULT_WORDS.length; i++) {
                out.add(DEFAULT_WORDS[i]);
            }
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String w = arr.optString(i);
                if (w != null && w.trim().length() > 0) {
                    out.add(w.trim());
                }
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static void save(Context c, List<String> words) {
        JSONArray arr = new JSONArray();
        for (int i = 0; i < words.size(); i++) {
            arr.put(words.get(i));
        }
        prefs(c).edit().putString(KEY_WORDS, arr.toString()).apply();
    }

    public static void add(Context c, String word) {
        if (word == null || word.trim().length() == 0) {
            return;
        }
        List<String> words = keywords(c);
        for (int i = 0; i < words.size(); i++) {
            if (words.get(i).equalsIgnoreCase(word.trim())) {
                return;
            }
        }
        words.add(word.trim());
        save(c, words);
    }

    public static void remove(Context c, String word) {
        List<String> words = keywords(c);
        for (int i = words.size() - 1; i >= 0; i--) {
            if (words.get(i).equals(word)) {
                words.remove(i);
            }
        }
        save(c, words);
    }

    public static boolean auto(Context c) {
        return prefs(c).getBoolean(KEY_AUTO, true);
    }

    public static void setAuto(Context c, boolean on) {
        prefs(c).edit().putBoolean(KEY_AUTO, on).apply();
    }

    /**
     * Ordinary SMS never reaches the parser: only a message carrying one of these words does.
     *
     * Three rules, in order. A message that says money moved always passes. A message that reads
     * like an operator notice (bundle, balance, renewal, advert) is dropped unless it also says
     * money moved, which is what keeps اتصالات out of the app. Otherwise his own words decide, and
     * a currency word on its own never counts.
     */
    public static boolean matches(Context c, String body) {
        if (body == null || body.trim().length() == 0) {
            return false;
        }
        String lower = body.toLowerCase(Locale.ROOT);
        if (containsAny(lower, MOVES_MONEY)) {
            return true;
        }
        if (containsAny(lower, NOT_A_PURCHASE)) {
            return false;
        }
        List<String> words = keywords(c);
        for (int i = 0; i < words.size(); i++) {
            String w = words.get(i);
            if (w == null || w.trim().length() == 0 || isCurrencyOnly(w)) {
                continue;
            }
            if (containsWord(lower, w)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Money-shaped but outside every template: a currency word and an amount, with none of the
     * operator wording that means an advert. This is the only kind of message the gate is allowed
     * to hand to the unreadable queue, because a bank's new wording looks exactly like this while
     * a bundle advert never does.
     */
    static boolean unknownFinancial(String body) {
        if (body == null || body.trim().length() == 0) {
            return false;
        }
        String lower = body.toLowerCase(Locale.ROOT);
        boolean money = false;
        String[] currencies = {"جنيه", "ج.م", "egp"};
        for (int i = 0; i < currencies.length; i++) {
            if (lower.contains(currencies[i])) {
                money = true;
                break;
            }
        }
        if (!money) {
            return false;
        }
        boolean amount = false;
        for (int i = 0; i < body.length(); i++) {
            char ch = body.charAt(i);
            if ((ch >= '0' && ch <= '9') || (ch >= '\u0660' && ch <= '\u0669')) {
                amount = true;
                break;
            }
        }
        if (!amount) {
            return false;
        }
        return !containsAny(lower, NOT_A_PURCHASE);
    }

    private static boolean containsAny(String haystack, String[] needles) {
        for (int i = 0; i < needles.length; i++) {
            if (containsWord(haystack, needles[i])) {
                return true;
            }
        }
        return false;
    }

    /**
     * Latin words have to sit on a boundary: a plain contains() let "LE" match "availabLE", which
     * is one more way a notice nobody asked for walked in.
     */
    private static boolean containsWord(String haystack, String needle) {
        String n = needle.trim().toLowerCase(Locale.ROOT);
        if (n.length() == 0) {
            return false;
        }
        int from = 0;
        while (true) {
            int at = haystack.indexOf(n, from);
            if (at < 0) {
                return false;
            }
            boolean latin = n.charAt(0) < 0x0590;
            if (!latin) {
                return true;
            }
            int end = at + n.length();
            boolean before = at == 0 || !Character.isLetterOrDigit(haystack.charAt(at - 1));
            boolean after = end >= haystack.length() || !Character.isLetterOrDigit(haystack.charAt(end));
            if (before && after) {
                return true;
            }
            from = at + 1;
        }
    }

    private static boolean isCurrencyOnly(String word) {
        for (int i = 0; i < CURRENCY_ONLY.length; i++) {
            if (CURRENCY_ONLY[i].equalsIgnoreCase(word.trim())) {
                return true;
            }
        }
        return false;
    }

    private static String stripCurrencyOnly(String raw) {
        JSONArray arr;
        try {
            arr = new JSONArray(raw);
        } catch (Exception e) {
            return raw;
        }
        JSONArray kept = new JSONArray();
        for (int i = 0; i < arr.length(); i++) {
            String w = arr.optString(i);
            if (w != null && w.trim().length() > 0 && !isCurrencyOnly(w)) {
                kept.put(w.trim());
            }
        }
        return kept.toString();
    }
}
