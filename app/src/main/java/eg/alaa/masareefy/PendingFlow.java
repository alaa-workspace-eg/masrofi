package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/**
 * What happens to a message after he says yes to it.
 *
 * Two things were asked for and both live here so every screen behaves the same: a message whose
 * masked number matches no account has to be able to say which account it belongs to (or make a
 * new one from that number), and a transfer he just accepted should offer to be joined with the
 * other side of the same move rather than sit in the books as two unrelated rows.
 */
final class PendingFlow {

    private PendingFlow() {
    }

    /** After a message is recorded: attach its card to an account if it has none, then offer the pair. */
    static void afterRecord(final Activity owner, final ExpenseDb db, final PendingExpense p,
                            final Expense e, final Runnable after) {
        String mask = p.account == null ? "" : p.account.trim();
        String tail = p.cardLast4 == null ? "" : p.cardLast4.trim();
        // A purchase names only the card's last four, so that is what a link has to remember.
        boolean byTail = mask.length() == 0 && tail.matches("[0-9]{4}");
        String key = mask.length() > 0 ? mask : (byTail ? tail : "");
        if (key.length() > 0 && db.smsAccount(p) == null) {
            askAttach(owner, db, byTail ? "\u2022\u2022" + key : key, key, byTail, after);
        }
        offerPairLink(owner, db, e, after);
    }

    /**
     * Which account does this masked number belong to?
     *
     * The list of his own accounts comes first, because that is the answer almost every time. The
     * new-account route is the fallback and it opens the account form with the number already in
     * it, so the account ends up with a name he chose instead of the last four digits. Whichever
     * he picks is written onto the account, and from then on the same number links by itself.
     */
    static void askAttach(final Activity owner, final ExpenseDb db, final String shown,
                          final String key, final boolean byTail, final Runnable after) {
        final List<Account> accounts = db.accountsFull();
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(owner);
        b.setTitle(R.string.attach_title);
        if (accounts.isEmpty()) {
            b.setMessage(owner.getString(R.string.attach_body_no_accounts, shown));
            b.setNegativeButton(R.string.cancel, null);
            b.setPositiveButton(R.string.attach_new, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    newAccount(owner, key);
                }
            });
            b.show();
            return;
        }
        b.setMessage(owner.getString(R.string.attach_body, shown));
        // The choices are laid out as rows instead of handed to the dialog's own list: the list
        // rendered empty on the device while the message and the buttons drew, and a chooser he
        // cannot read is the one thing this flow must not be. Each row is a surface with the
        // account on it and a chevron, so it reads as something to press rather than a label.
        final AlertDialog[] holder = new AlertDialog[1];
        LinearLayout rows = new LinearLayout(owner);
        rows.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(owner, 16);
        rows.setPadding(pad, pad / 2, pad, pad / 2);
        for (int i = 0; i < accounts.size(); i++) {
            final Account a = accounts.get(i);
            String label = a.name == null ? "" : a.name.trim();
            if (label.length() == 0) {
                label = a.mask == null ? "" : a.mask;
            }
            rows.addView(choiceRow(owner, label, false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (byTail) db.attachCardTail(a.id, key);
                    else db.attachMask(a.id, key);
                    Toast.makeText(owner, owner.getString(R.string.attach_remembered,
                            a.name), Toast.LENGTH_SHORT).show();
                    if (holder[0] != null) holder[0].dismiss();
                    if (after != null) {
                        after.run();
                    }
                }
            }));
        }
        rows.addView(choiceRow(owner, owner.getString(R.string.attach_new), true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (holder[0] != null) holder[0].dismiss();
                        newAccount(owner, key);
                    }
                }));
        ScrollView scroller = new ScrollView(owner);
        scroller.addView(rows);
        b.setView(scroller);
        b.setNegativeButton(R.string.cancel, null);
        holder[0] = b.show();
    }

    /** One pressable choice: a surface, the name, and a chevron pointing the way forward. */
    private static View choiceRow(Activity owner, String label, boolean accent,
                                  View.OnClickListener click) {
        int pad = dp(owner, 16);
        LinearLayout row = new LinearLayout(owner);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        // The new-account row is told apart by its colour on the same surface, not by a filled
        // bar: accent text on an accent background is a bar with nothing readable on it.
        row.setBackgroundResource(R.drawable.bg_pill_soft);
        row.setPadding(pad, dp(owner, 12), pad, dp(owner, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(owner, 8);
        row.setLayoutParams(lp);

        TextView name = new TextView(owner);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        name.setTextColor(owner.getResources().getColor(accent ? R.color.accent : R.color.ink_text));
        name.setTypeface(accent ? Fonts.semi() : Fonts.regular());
        row.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView chevron = new TextView(owner);
        chevron.setText("\u2039");
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        chevron.setTextColor(owner.getResources().getColor(accent ? R.color.accent : R.color.muted));
        row.addView(chevron);

        row.setOnClickListener(click);
        return row;
    }

    private static int dp(Activity owner, int value) {
        return Math.round(value * owner.getResources().getDisplayMetrics().density);
    }

    private static void newAccount(Activity owner, String mask) {
        Intent i = new Intent(owner, AddAccountActivity.class);
        i.putExtra(AddAccountActivity.EXTRA_MASK, mask);
        owner.startActivity(i);
    }

    /** Two sides of one move: suggested, never merged behind his back. */
    static void offerPairLink(final Activity owner, final ExpenseDb db, final Expense e,
                              final Runnable after) {
        if (e == null || !e.isTransfer) {
            return;
        }
        final List<Expense> cands = db.transferCandidates(e, 48L * 3600000L, 2500L);
        if (cands.isEmpty()) {
            return;
        }
        final Expense other = cands.get(0);
        Account mine = db.accountByMask(e.accountMask);
        Account theirs = db.accountByMask(other.accountMask);
        String from = mine == null ? e.accountMask : mine.name;
        String to = theirs == null ? other.accountMask : theirs.name;
        if ("in".equals(e.direction)) {
            String swap = from;
            from = to;
            to = swap;
        }
        long fee = Math.abs(e.amountCents - other.amountCents);
        String body = owner.getString(R.string.pair_body, Fmt.money(e.amountCents), from, to);
        if (fee > 0) {
            body = body + "\n" + owner.getString(R.string.pair_fee_note, Fmt.money(fee));
        }
        new Dialogs.ThemedBuilder(owner)
                .setTitle(R.string.pair_title)
                .setMessage(body)
                .setNegativeButton(R.string.pair_keep, null)
                .setPositiveButton(R.string.pair_link, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.linkPair(e.id, other.id);
                        Toast.makeText(owner, owner.getString(R.string.pair_linked),
                                Toast.LENGTH_SHORT).show();
                        if (after != null) {
                            after.run();
                        }
                    }
                })
                .show();
    }
}
