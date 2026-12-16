package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * كل المعاملات: every entry, newest first, with a search box and a filter by direction. The summary
 * line counts and totals whatever the filters leave, so a search answers "how much was that".
 */
public class TransactionsActivity extends Activity {

    public static final String EXTRA_SINCE = "since";

    private static final int ALL = 0;
    private static final int OUT = 1;
    private static final int IN = 2;

    private ExpenseDb db;
    private ExpenseAdapter adapter;
    private final List<Expense> all = new ArrayList<Expense>();
    private EditText search;
    private TextView summary;
    private TextView empty;
    private LinearLayout chips;
    private LinearLayout detected;
    private int direction = ALL;
    private long since;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new ExpenseDb(this);
        Fonts.load(this);
        setContentView(R.layout.activity_transactions);
        Ui.navBar(this, "tx");
        ListView list = (ListView) findViewById(R.id.tx_list);
        adapter = new ExpenseAdapter(this);
        adapter.onRecipientNamed(this::load);
        list.setAdapter(adapter);
        detected = (LinearLayout) findViewById(R.id.tx_detected);
        Fonts.markBold((TextView) findViewById(R.id.tx_title));
        since = getIntent() == null ? 0 : getIntent().getLongExtra(EXTRA_SINCE, 0);

        search = (EditText) findViewById(R.id.tx_search);
        final View placeholder = findViewById(R.id.tx_search_placeholder);
        search.setOnFocusChangeListener((v, focused) -> placeholder.setVisibility(
                !focused && search.length() == 0 ? View.VISIBLE : View.GONE));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                placeholder.setVisibility(s.length() == 0 && !search.hasFocus() ? View.VISIBLE : View.GONE);
                paint();
            }
        });

        chips = (LinearLayout) findViewById(R.id.tx_chips);
        summary = (TextView) findViewById(R.id.tx_summary);
        empty = (TextView) findViewById(R.id.tx_empty);
        buildChips();
        load();
        addDetectedCard(list);
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    /**
     * «دفعات مكتشفة» above the list: the queue of bank messages still waiting for his yes. The
     * holder is added as a list header once, before the adapter, and refilled in place after every
     * ✓ or ✕ so the card shrinks and the list behind it stays where he left it.
     */
    private void addDetectedCard(ListView list) {
        if (detected == null) {
            return;
        }
        PendingCard.fill(detected, this, db, new Runnable() {
            @Override
            public void run() {
                load();
            }
        });
    }

    private void buildChips() {
        chips.removeAllViews();
        int[] labels = {R.string.tx_filter_all, R.string.tx_filter_out, R.string.tx_filter_in};
        for (int i = 0; i < labels.length; i++) {
            final int which = i;
            TextView chip = Ui.chip(this, getString(labels[i]), direction == i,
                    getResources().getColor(R.color.accent));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(Ui.dp(this, 8));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    direction = which;
                    buildChips();
                    paint();
                }
            });
            chips.addView(chip, lp);
        }
    }

    private void load() {
        all.clear();
        List<Expense> rows = since > 0 ? db.expensesSince(since) : db.allExpenses();
        if (since <= 0) {
            // allExpenses walks oldest first so the CSV export reads like a statement.
            // The screen shows the newest entry at the top, like every other list here.
            java.util.Collections.reverse(rows);
        }
        all.addAll(rows);
        paint();
    }

    /** Whatever the search box and the chips leave, with its own count and totals. */
    private void paint() {
        String needle = search == null ? "" : search.getText().toString().trim().toLowerCase(
                new Locale("ar", "EG"));
        adapter.clear();
        long out = 0;
        long in = 0;
        int count = 0;
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            boolean income = "in".equals(e.direction);
            if (direction == OUT && ((income && !"refund".equals(e.kind)) || e.isMovement())) {
                continue;
            }
            if (direction == IN && (!income || e.isMovement() || e.isNonIncomeCredit())) {
                continue;
            }
            if (needle.length() > 0 && !matches(e, needle)) {
                continue;
            }
            adapter.add(e);
            count++;
            if ("refund".equals(e.kind)) out -= e.amountCents;
            if (e.isMovement() || e.isNonIncomeCredit()) continue;
            if (income) {
                in += e.amountCents;
            } else {
                out += e.amountCents;
            }
        }
        adapter.notifyDataSetChanged();
        summary.setText(getString(R.string.tx_summary, Fmt.count(this, R.string.tx_count, Integer.valueOf(count)),
                Fmt.money(out), Fmt.money(in)));
        empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
    }

    /** The words he would search for: what it was, where, and how he paid. */
    private boolean matches(Expense e, String needle) {
        return holds(e.note, needle) || holds(e.categoryLabel(), needle) || holds(e.method, needle)
                || holds(e.tag, needle) || holds(e.accountMask, needle);
    }

    private boolean holds(String field, String needle) {
        return field != null && field.toLowerCase(new Locale("ar", "EG")).contains(needle);
    }
}
