package eg.alaa.masareefy;

import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The queue, grouped by who took the money.
 *
 * A month of bank messages arrives as sixty-odd separate payments from the same six shops, and a
 * list like that is not a to-do list he can work through. One row per merchant answers the question
 * he actually has — "how much did Amazon take off me" — and opens into that merchant's messages,
 * where every line still has its own ✓ and ✗.
 *
 * The grouping is a view of the queue, never a change to it: nothing is merged in the database,
 * every message keeps its own id, and confirming or throwing away one message only removes that
 * message.
 */
final class PendingGroups {

    /** A merchant, or one of the two buckets that are not a merchant. */
    static final class Group {
        final String key;
        final String label;
        final List<PendingExpense> items = new ArrayList<PendingExpense>();
        final List<SettlementPair> pairs = new ArrayList<SettlementPair>();
        long totalCents;
        int count;
        /** Payments from the same merchant that he has already confirmed, for context on the row. */
        int confirmed;

        Group(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    /** Messages whose merchant was never recognised end up here rather than inventing a name. */
    static final String UNKNOWN_KEY = "\u0000unknown";
    /** The rows that are not a single payment: a settlement pair, a wallet balance, a conversion. */
    static final String REVIEW_KEY = "\u0000review";

    private PendingGroups() {
    }

    static List<Group> of(ExpenseDb db, List<PendingExpense> items) {
        Map<String, Group> byKey = new LinkedHashMap<String, Group>();
        List<SettlementPair> pairs = SettlementPair.find(db, items);
        Group review = null;
        for (int i = 0; i < items.size(); i++) {
            PendingExpense p = items.get(i);
            SettlementPair pair = pairFor(pairs, p);
            if (pair != null) {
                if (pair.debit.id != p.id) {
                    continue;
                }
                review = review == null ? new Group(REVIEW_KEY, "محتاجة مراجعة") : review;
                review.items.add(pair.debit);
                review.items.add(pair.credit);
                review.pairs.add(pair);
                review.totalCents += pair.debit.amountCents;
                review.count++;
                continue;
            }
            if (p.isOwnWalletCredit() || p.isWalletBalance() || p.isConversion()
                    || p.requiresPostingRule()) {
                review = review == null ? new Group(REVIEW_KEY, "محتاجة مراجعة") : review;
                review.items.add(p);
                review.totalCents += p.amountCents;
                review.count++;
                continue;
            }
            String who = who(p);
            String key = who.length() == 0 ? UNKNOWN_KEY : who.toLowerCase(new Locale("ar", "EG"));
            Group g = byKey.get(key);
            if (g == null) {
                g = new Group(key, who.length() == 0 ? "من غير تاجر معروف" : who);
                byKey.put(key, g);
            }
            g.items.add(p);
            g.totalCents += p.amountCents;
            g.count++;
        }

        List<Group> out = new ArrayList<Group>(byKey.values());
        for (int i = 0; i < out.size(); i++) {
            out.get(i).confirmed = alreadyRecorded(db, out.get(i).label);
        }
        // Biggest first, so the merchant that ate the month is the first thing he sees. The two
        // buckets that are not a merchant sit at the bottom, where they do not push real names down.
        Collections.sort(out, new Comparator<Group>() {
            @Override
            public int compare(Group a, Group b) {
                if (a.totalCents != b.totalCents) {
                    return a.totalCents > b.totalCents ? -1 : 1;
                }
                return a.label.compareTo(b.label);
            }
        });
        if (review != null) {
            out.add(review);
        }
        return out;
    }

    static Group find(List<Group> groups, String key) {
        for (int i = 0; i < groups.size(); i++) {
            if (groups.get(i).key.equals(key)) {
                return groups.get(i);
            }
        }
        return null;
    }

    private static SettlementPair pairFor(List<SettlementPair> pairs, PendingExpense p) {
        for (int i = 0; i < pairs.size(); i++) {
            if (pairs.get(i).debit.id == p.id || pairs.get(i).credit.id == p.id) {
                return pairs.get(i);
            }
        }
        return null;
    }

    /** The name on the message: the payee the bank wrote, or the merchant the parser found. */
    static String who(PendingExpense p) {
        String who = p.payee != null && p.payee.trim().length() > 0 ? p.payee.trim() : "";
        if (who.length() == 0 && p.merchant != null) {
            who = p.merchant.trim();
        }
        if (who.length() == 0 && p.patternLabel != null) {
            who = p.patternLabel.trim();
        }
        return TextUtils.isEmpty(who) ? "" : who;
    }

    /** How many payments from this merchant he has already put in the books. */
    private static int alreadyRecorded(ExpenseDb db, String label) {
        if (TextUtils.isEmpty(label)) {
            return 0;
        }
        int n = 0;
        List<Expense> all = db.allExpenses();
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            if (e == null || e.note == null || !"sms".equals(e.source)) {
                continue;
            }
            if (e.note.trim().equalsIgnoreCase(label.trim())) {
                n++;
            }
        }
        return n;
    }
}
