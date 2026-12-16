package eg.alaa.masareefy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The words that mark a withdrawal rather than spending: money leaving one pocket for another.
 *
 * The list is his to edit. It is seeded with what Egyptian banks and the app's own categories
 * already say, and the editing screen arrives with the bank-messages settings rather than on its
 * own, so nothing new appears in the app yet.
 */
public final class SpendKeywords {

    private static final String PREFS = "masrofi";
    private static final String KEY_WORDS = "withdrawal_words";

    public static final String[] DEFAULT_WORDS = {
            "سحب", "سحب نقدي", "صراف", "ماكينة صراف", "ATM", "cash withdrawal", "withdrawal"
    };

    private SpendKeywords() {
    }

    /** The words in force: his edited list when he has one, the seed when he does not. */
    public static List<String> words(Context ctx) {
        List<String> out = new ArrayList<String>();
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = p.getString(KEY_WORDS, null);
        if (raw == null) {
            for (int i = 0; i < DEFAULT_WORDS.length; i++) {
                out.add(DEFAULT_WORDS[i]);
            }
            return out;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                String w = arr.optString(i, "").trim();
                if (w.length() > 0) {
                    out.add(w);
                }
            }
        } catch (Exception e) {
            for (int i = 0; i < DEFAULT_WORDS.length; i++) {
                out.add(DEFAULT_WORDS[i]);
            }
        }
        return out;
    }

    public static void save(Context ctx, List<String> words) {
        JSONArray arr = new JSONArray();
        for (int i = 0; words != null && i < words.size(); i++) {
            String w = words.get(i) == null ? "" : words.get(i).trim();
            if (w.length() > 0) {
                arr.put(w);
            }
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_WORDS, arr.toString()).apply();
    }

    /** True when the entry is a withdrawal by its kind or by any word in the list. */
    public static boolean isWithdrawal(Expense e, List<String> words) {
        if (e == null) {
            return false;
        }
        if ("atm".equals(e.kind) || "withdrawal".equals(e.kind)) {
            return true;
        }
        String hay = ((e.category == null ? "" : e.category) + " "
                + (e.note == null ? "" : e.note)).toLowerCase(new Locale("ar", "EG"));
        for (int i = 0; words != null && i < words.size(); i++) {
            String w = words.get(i);
            if (w != null && w.length() > 0 && hay.contains(w.toLowerCase(new Locale("ar", "EG")))) {
                return true;
            }
        }
        return false;
    }
}
