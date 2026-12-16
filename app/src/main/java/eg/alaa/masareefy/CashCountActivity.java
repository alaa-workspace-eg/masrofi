package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * جرد الكاش: the day that just ended, the app's cash figure, and what he counts. The difference is
 * shown and then left to him: an unknown expense, an existing transaction to fix, or nothing.
 */
public class CashCountActivity extends Activity {

    public static final String EXTRA_DAY = "day";

    private ExpenseDb db;
    private String day;
    private long expectedCents;
    private EditText counted;
    private LinearLayout result;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        day = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_DAY);
        if (TextUtils.isEmpty(day)) {
            day = CashInventory.lastEndedDay(System.currentTimeMillis());
        }
        expectedCents = CashInventory.expectedCents(db.accountsFull());

        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "home");
        root.addView(Ui.title(this, getString(R.string.cash_title)));
        Ui.add(root, Ui.muted(this, getString(R.string.cash_intro, CashInventory.label(day))), 8);

        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.muted(this, getString(R.string.cash_expected)), 0);
        TextView app = Ui.line(this, Fmt.money(expectedCents) + " " + getString(R.string.egp),
                13, getResources().getColor(R.color.ink_text));
        Fonts.markBold(app);
        Ui.add(card, app, 4);
        counted = Ui.input(this, getString(R.string.cash_counted_hint));
        Ui.add(card, counted, 12);
        Ui.add(card, Ui.primary(this, getString(R.string.cash_compare), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                compare();
            }
        }), 10);
        Ui.add(root, card, 14);

        result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, result, 12);

        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void compare() {
        long cents = Fmt.parseCents(counted.getText().toString());
        if (cents < 0) {
            Ui.toast(this, getString(R.string.cash_need_amount));
            return;
        }
        result.removeAllViews();
        db.saveCashCount(day, expectedCents, cents, System.currentTimeMillis(), false);

        final long diff = cents - expectedCents;
        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.muted(this, getString(R.string.cash_difference)), 0);
        // No minus in front of money: the colour and the sentence below it carry the direction,
        // the way every other amount in the app does. Only extra cash takes a plus, like a refund.
        TextView amount = Ui.line(this,
                (diff > 0 ? "+" : "") + Fmt.money(Math.abs(diff)) + " " + getString(R.string.egp),
                19, getResources().getColor(diff == 0 ? R.color.mint : R.color.warning_text));
        Fonts.markBold(amount);
        Ui.add(card, amount, 4);
        if (diff == 0) {
            Ui.add(card, Ui.muted(this, getString(R.string.cash_match)), 8);
            result.addView(card);
            return;
        }
        Ui.add(card, Ui.muted(this, diff < 0
                ? getString(R.string.cash_less, Fmt.money(-diff))
                : getString(R.string.cash_more, Fmt.money(diff))), 8);
        if (diff < 0) {
            Ui.add(card, Ui.primary(this, getString(R.string.cash_add_unknown),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            addUnknown(-diff);
                        }
                    }), 12);
        }
        Ui.add(card, Ui.ghost(this, getString(R.string.cash_open_tx), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(CashCountActivity.this, TransactionsActivity.class);
                i.putExtra(TransactionsActivity.EXTRA_SINCE,
                        CashInventory.startOf(day).getTimeInMillis());
                startActivity(i);
            }
        }), 8);
        Ui.add(card, Ui.ghost(this, getString(R.string.cash_leave), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                db.markCashCountHandled(day);
                finish();
            }
        }), 8);
        result.addView(card);
    }

    /** His choice, not the app's: the missing cash is recorded as spending nobody explained. */
    private void addUnknown(long cents) {
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = getString(R.string.other_label);
        e.method = "كاش";
        e.note = getString(R.string.cash_unknown_note, CashInventory.label(day));
        e.createdAt = CashInventory.endOf(day);
        e.source = "cash_count";
        e.direction = "out";
        Account cash = CashInventory.onlyCash(db.accountsFull());
        if (cash != null) {
            e.accountId = cash.id;
        }
        db.insertExpense(e);
        if (cash != null) {
            db.moveBalance(cash.id, -cents);
        }
        db.markCashCountHandled(day);
        Ui.toast(this, getString(R.string.cash_saved));
        finish();
    }
}
