package eg.alaa.masareefy;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.res.Resources;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * «دفعات مكتشفة»: the bank messages that have been read but not yet believed.
 *
 * A message from the bank is evidence, not a record. Every one of them waits here with the merchant
 * and the amount, and nothing enters the books until he taps ✓ on that line or «تأكيد الكل» for the
 * whole queue. ✕ throws the line away for good. The queue survives restarts because it lives in the
 * database, so a payment he has not looked at yet is still there tomorrow.
 */
public final class PendingCard {

    private PendingCard() {
    }

    /**
     * Draw the queue into {@code holder}, or hide it when nothing is waiting. {@code onChanged} runs
     * after the queue changes so the screen can redraw its list.
     */
    public static void fill(final LinearLayout holder, final Activity owner, final ExpenseDb db,
                            final Runnable onChanged) {
        holder.removeAllViews();
        final List<PendingExpense> items = db.pendingList();
        if (items.isEmpty()) {
            holder.setVisibility(View.GONE);
            return;
        }
        holder.setVisibility(View.VISIBLE);
        final Resources res = owner.getResources();
        LinearLayout card = new LinearLayout(owner);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        // The circles sit at the card's edge, so the side padding is wider than the top and bottom:
        // a ✕ that touches the border reads as a clipped control rather than a button.
        int pad = dp(owner, 14);
        card.setPadding(dp(owner, 20), pad, dp(owner, 20), pad);
        card.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        holder.addView(card);

        TextView title = new TextView(owner);
        title.setText(res.getString(R.string.detected_title));
        title.setTextSize(15);
        title.setTextColor(res.getColor(R.color.accent));
        Fonts.markBold(title);
        card.addView(title);

        TextView sub = new TextView(owner);
        sub.setText(res.getString(R.string.detected_sub));
        sub.setTextSize(11);
        sub.setTextColor(res.getColor(R.color.muted));
        sub.setPadding(0, dp(owner, 2), 0, dp(owner, 4));
        card.addView(sub);

        final Runnable after = new Runnable() {
            @Override
            public void run() {
                fill(holder, owner, db, onChanged);
                if (onChanged != null) {
                    onChanged.run();
                }
            }
        };

        List<SettlementPair> pairs = SettlementPair.find(db, items);
        for (SettlementPair pair : pairs) Ui.add(card, pair.row(owner, db, after), 6);
        for (int i = 0; i < items.size(); i++) {
            final PendingExpense p = items.get(i);
            if (SettlementPair.contains(pairs, p.id)) continue;
            if (p.isOwnWalletCredit()) {
                Ui.add(card, OwnWalletCreditReview.row(owner, db, p, after), 6);
                continue;
            }
            if (p.isWalletBalance()) {
                Ui.add(card, WalletBalanceReview.row(owner, db, p, after), 6);
                continue;
            }
            if (p.isConversion()) {
                Ui.add(card, InstallmentConversion.row(owner, db, p, after), 6);
                continue;
            }
            View row = plainRow(owner, db, p, after);
            card.addView(row);
        }

        if (items.size() > 1) {
            TextView all = new TextView(owner);
            all.setText(res.getString(R.string.detected_confirm_all));
            all.setTextSize(13);
            all.setTextColor(res.getColor(R.color.accent));
            Fonts.markBold(all);
            all.setGravity(android.view.Gravity.CENTER);
            all.setPadding(0, dp(owner, 12), 0, dp(owner, 2));
            all.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmAll(owner, db, items, after);
                }
            });
            card.addView(all);
        }
    }

    /**
     * One ordinary line of the queue: the amount, what it was for, and its check and cross.
     * Shared by the queue screen and the screen that opens a single merchant, so a line
     * cannot look or behave differently in the two places.
     */
    static View plainRow(final Activity owner, final ExpenseDb db, final PendingExpense p,
                         final Runnable after) {
        final Resources res = owner.getResources();
        View row = LayoutInflater.from(owner).inflate(R.layout.row_detected, null, false);
        TextView amount = (TextView) row.findViewById(R.id.d_amount);
        TextView what = (TextView) row.findViewById(R.id.d_sub);
        amount.setText(Fmt.money(p.amountCents) + " " + res.getString(R.string.egp));
        Account ownedDestination = db.ownedWalletDestination(p);
        MoneyColor.set(amount, ownedDestination == null ? MoneyColor.role(p) : R.color.ink_text);
        // The merchant on the right where his eye starts, then the card it came off. Built the
        // same way as the home card so a row does not read differently on two screens.
        List<String> parts = new ArrayList<String>();
        String who = p.payee != null && p.payee.length() > 0 ? p.payee : p.merchant;
        if (who != null && who.length() > 0) {
            parts.add(who);
        }
        if (p.sender != null && p.sender.length() > 0 && p.cardLast4 != null
                && p.cardLast4.length() > 0) {
            parts.add(p.sender + " ••" + p.cardLast4);
        } else if (p.cardLast4 != null && p.cardLast4.length() > 0) {
            parts.add("••" + p.cardLast4);
        }
        if (p.patternLabel != null && p.patternLabel.length() > 0 && p.kind != null
                && p.kind.length() > 0) {
            parts.add(p.patternLabel);
        }
        String filed = "card_payment".equals(p.kind)
                ? res.getString(R.string.kind_card_payment)
                : (p.needsCategory || TextUtils.isEmpty(p.category)
                        ? res.getString(R.string.pending_pick_category) : p.category);
        if (p.subcategory != null && p.subcategory.length() > 0) {
            filed = filed + " / " + p.subcategory;
        }
        parts.add(filed);
        if (p.requiresCreditNature()) parts.add("إيداع · مستني تحديد طبيعته");
        if (ownedDestination != null) parts.add("تحويل لمحفظتك · " + ownedDestination.name);
        else if (!p.counterpartyPhone.isEmpty() && who.isEmpty()) {
            parts.add("رقم ينتهي بـ " + p.counterpartyPhone.substring(p.counterpartyPhone.length() - 4));
        }
        if (p.isOwnWalletCredit()) parts.add("تحويل بين حساباتك");
        if (p.isAtm()) parts.add("سحب صراف · تحويل للنقدي");
        if (p.requiresPostingRule()) parts.add(p.postingHoldLabel());
        if (p.hasAccountBalance()) parts.add("الرصيد " + Fmt.money(p.balanceCents));
        if (p.feeCents > 0) parts.add("رسوم " + Fmt.money(p.feeCents) + " ج.م");
        what.setText(TextUtils.join(" • ", parts));
        Fonts.markBold(amount);
        Fonts.apply(row);
        row.findViewById(R.id.d_yes).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (p.requiresPostingRule()) {
                    Ui.toast(owner, p.postingHoldLabel());
                    return;
                }
                if (p.requiresCreditNature()) {
                    CreditNature.choose(owner, nature -> {
                        Expense made = record(owner, db, p, nature);
                        if (made != null) {
                            // A message filed this way still has a card that belongs somewhere.
                            PendingFlow.afterRecord(owner, db, p, made, after);
                            after.run();
                        }
                    });
                    return;
                }
                if (p.needsCategory || TextUtils.isEmpty(p.category)) {
                    pickCategoryThenConfirm(owner, db, p, after);
                    return;
                }
                Expense made = record(owner, db, p);
                if (made != null) {
                    PendingFlow.afterRecord(owner, db, p, made, after);
                    after.run();
                }
                else if (p.isAtm()) Ui.toast(owner, "اربط حساب البنك وتأكد إن فيه حساب نقدي واحد.");
                else if (p.kind.startsWith("vodafone_wallet_")) Ui.toast(owner, "راجع ربط المحفظة الأول.");
            }
        });
        row.findViewById(R.id.d_no).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                db.deletePending(p.id);
                after.run();
            }
        });
        return row;
    }

    /**
     * «تأكيد الكل»: every line whose category is already known goes in at once. A line that still
     * needs a category is left in the queue rather than guessed at, and the screen says so.
     */
    static void confirmAll(Activity owner, ExpenseDb db, List<PendingExpense> items,
                           Runnable after) {
        int done = 0;
        int left = 0;
        for (int i = 0; i < items.size(); i++) {
            PendingExpense p = items.get(i);
            if (p.isOwnWalletCredit() || p.requiresPostingRule() || p.requiresCreditNature() || p.needsCategory || TextUtils.isEmpty(p.category)) {
                left++;
                continue;
            }
            if (record(owner, db, p) != null) done++;
            else left++;
        }
        String msg = owner.getString(R.string.detected_confirmed_n, Fmt.digits(String.valueOf(done)));
        if (left > 0) {
            msg = msg + " · " + owner.getString(R.string.detected_left_n,
                    Fmt.digits(String.valueOf(left)));
        }
        android.widget.Toast.makeText(owner, msg, android.widget.Toast.LENGTH_SHORT).show();
        after.run();
    }

    private static void pickCategoryThenConfirm(final Activity owner, final ExpenseDb db,
                                                final PendingExpense p, final Runnable after) {
        final List<Cat> cats = db.categories("expense");
        final List<String> names = new ArrayList<String>();
        for (int i = 0; i < cats.size(); i++) {
            names.add(cats.get(i).name);
        }
        Ui.choose(owner, owner.getString(R.string.pending_pick_category), null, names, -1,
                new Ui.Picker() {
            @Override
            public void pick(int which) {
                p.category = names.get(which);
                if (p.merchant != null && p.merchant.length() > 0) {
                    db.rememberMerchant(p.merchant, p.category);
                }
                Expense made = record(owner, db, p);
                if (made != null) {
                    // The category was the only thing missing; the card still needs an account.
                    PendingFlow.afterRecord(owner, db, p, made, after);
                    after.run();
                }
            }
        });
    }

    /**
     * The one place a detected payment becomes a real one: the expense is written, the merchant is
     * remembered for next time, the card and its limits are reconciled, and the queue line is
     * removed. No screen writes a pending payment by any other route.
     */
    static Expense record(Activity owner, ExpenseDb db, PendingExpense p) {
        return record(owner, db, p, null);
    }

    static Expense record(Activity owner, ExpenseDb db, PendingExpense p, CreditNature nature) {
        if (p.isAtm()) return db.confirmAtm(p);
        if (db.ownedWalletDestination(p) != null) return db.confirmOwnedWallet(p);
        Resources res = owner.getResources();
        Expense e = new Expense();
        e.amountCents = p.amountCents;
        boolean transfer = "transfer".equals(p.kind);
        e.category = transfer ? res.getString(R.string.cat_transfer_name)
                : (TextUtils.isEmpty(p.category) ? defaultCategory(db) : p.category);
        String[] methods = res.getStringArray(R.array.methods);
        e.method = TextUtils.isEmpty(p.method) ? methods[1] : p.method;
        e.note = p.payee != null && p.payee.length() > 0 ? p.payee : p.merchant;
        if ("in".equals(p.direction)) {
            e.direction = "in";
        }
        e.createdAt = p.happenedAt > 0 ? p.happenedAt : p.receivedAt;
        e.source = "sms";
        e.isTransfer = transfer || "card_payment".equals(p.kind);
        e.kind = p.kind;
        e.accountMask = p.account == null ? "" : p.account;
        Account linkedAccount = db.smsAccount(p);
        e.accountId = linkedAccount == null ? 0 : linkedAccount.id;
        if (linkedAccount != null) e.accountMask = linkedAccount.mask;
        if (!db.recordPending(p, e, nature)) return null;
        if (nature == null && !e.isTransfer && p.merchant != null && p.merchant.length() > 0) {
            db.rememberMerchant(p.merchant, e.category);
        }
        return e;
    }

    private static String defaultCategory(ExpenseDb db) {
        List<Cat> cats = db.categories("expense");
        for (int i = 0; i < cats.size(); i++) {
            if ("أخرى".equals(cats.get(i).name)) {
                return "أخرى";
            }
        }
        return cats.isEmpty() ? "" : cats.get(cats.size() - 1).name;
    }

    private static int dp(Activity a, int v) {
        return Math.round(v * a.getResources().getDisplayMetrics().density);
    }
}
