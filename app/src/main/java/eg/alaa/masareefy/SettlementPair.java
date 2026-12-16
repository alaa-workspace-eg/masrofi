package eg.alaa.masareefy;

import android.app.Activity;
import android.widget.LinearLayout;
import java.util.ArrayList;
import java.util.List;

/** A match is a review suggestion, not a second payment or an automatic ledger edit. */
final class SettlementPair {
    final PendingExpense debit, credit;
    final Account from, to;
    private SettlementPair(PendingExpense debit, PendingExpense credit, Account from, Account to) {
        this.debit = debit; this.credit = credit; this.from = from; this.to = to;
    }

    private static String blocked(long id) { return "settlement_separated_" + id; }

    static List<SettlementPair> find(ExpenseDb db, List<PendingExpense> rows) {
        List<SettlementPair> candidates = new ArrayList<>(), result = new ArrayList<>();
        for (PendingExpense debit : rows) {
            if (!"cib_settlement_debit".equals(debit.kind) || debit.happenedAt <= 0
                    || !"out".equals(debit.direction) || "1".equals(db.setting(blocked(debit.id), "0"))) continue;
            Account from = owned(db, debit, false);
            if (from == null) continue;
            for (PendingExpense credit : rows) {
                if (!"cib_settlement_credit".equals(credit.kind) || !"in".equals(credit.direction)
                        || debit.amountCents <= 0 || debit.amountCents != credit.amountCents
                        || debit.happenedAt != credit.happenedAt
                        || "1".equals(db.setting(blocked(credit.id), "0"))) continue;
                Account to = owned(db, credit, true);
                if (to != null && to.id != from.id) candidates.add(new SettlementPair(debit, credit, from, to));
            }
        }
        for (SettlementPair p : candidates) {
            int compatible = 0;
            for (SettlementPair q : candidates) if (q.debit.id == p.debit.id || q.credit.id == p.credit.id) compatible++;
            if (compatible == 1) result.add(p);
        }
        return result;
    }

    private static Account owned(ExpenseDb db, PendingExpense leg, boolean credit) {
        if (leg.account == null || leg.account.isEmpty()) return null;
        Account exact = null;
        int found = 0;
        for (Account a : db.accountsFull()) {
            if (a.isAsset() || a.isCredit() != credit || a.mask == null) continue;
            if (a.mask.replace(" ", "").equals(leg.account.replace(" ", ""))) { exact = a; found++; }
        }
        if (found != 0) return found == 1 ? exact : null;
        // A debit statement may mask the same number differently. Do not use an unbound tail.
        if (leg.cardLast4 == null || !leg.cardLast4.matches("[0-9]{4}")) return null;
        for (Account a : db.accountsFull()) {
            if (a.isAsset() || a.isCredit() != credit || !"cib".equals(a.provider)
                    || a.mask == null || !a.mask.replace(" ", "").endsWith(leg.cardLast4)) continue;
            exact = a;
            found++;
        }
        return found == 1 ? exact : null;
    }

    void separate(ExpenseDb db) {
        db.setSetting(blocked(debit.id), "1");
        db.setSetting(blocked(credit.id), "1");
    }

    static boolean contains(List<SettlementPair> pairs, long id) {
        for (SettlementPair p : pairs) if (p.debit.id == id || p.credit.id == id) return true;
        return false;
    }

    LinearLayout row(Activity host, ExpenseDb db, Runnable refresh) {
        LinearLayout card = Ui.card(host);
        Ui.add(card, Ui.strong(host, "سداد كارت · رسالة من كل حساب"), 0);
        Ui.add(card, Ui.muted(host, "من " + from.name + " إلى " + to.name), 3);
        Ui.add(card, Ui.strong(host, Fmt.money(debit.amountCents) + " ج.م"), 3);
        Ui.add(card, Ui.primary(host, "أكد التحويل", v -> {
            if (db.confirmSettlement(this)) refresh.run();
            else Ui.toast(host, "المطابقة اتغيّرت. راجع الحركات تاني.");
        }), 6);
        Ui.add(card, Ui.ghost(host, "افصل الرسالتين", v -> { separate(db); refresh.run(); }), 4);
        return card;
    }
}
