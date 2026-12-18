package eg.alaa.masareefy;

import android.app.Activity;
import android.content.DialogInterface;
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
        // A transaction is a thing he can open: read it, correct it, or delete it.
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                int idx = position - list.getHeaderViewsCount();
                if (idx < 0 || idx >= adapter.getCount()) {
                    return;
                }
                openExpense(adapter.getItem(idx));
            }
        });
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

    /** What the row says, plus the two things he can do to it. */
    private void openExpense(final Expense e) {
        if (e == null) {
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = Ui.dp(this, 18);
        box.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 6));
        TextView amount = Ui.strong(this, Fmt.money(e.amountCents) + " " + getString(R.string.egp));
        amount.setTextDirection(View.TEXT_DIRECTION_RTL);
        box.addView(amount);
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("d MMM yyyy · h:mm a",
                new Locale("ar", "EG"));
        String cat = e.category == null || e.category.length() == 0 ? "؟" : e.category;
        box.addView(Ui.muted(this, cat + " · " + Fmt.digits(f.format(new java.util.Date(e.createdAt)))));
        if (e.note != null && e.note.length() > 0) {
            box.addView(Ui.muted(this, e.note));
        }
        new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.tx_details)
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setNeutralButton(R.string.tx_edit, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        editExpense(e);
                    }
                })
                .setPositiveButton(R.string.tx_delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        confirmDeleteExpense(e);
                    }
                })
                .show();
    }

    private void editExpense(final Expense e) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        int pad = Ui.dp(this, 18);
        box.setPadding(pad, Ui.dp(this, 6), pad, Ui.dp(this, 6));
        final EditText amount = Ui.input(this, getString(R.string.tx_amount_hint));
        amount.setText(Fmt.moneyPlain(e.amountCents).replace(",", ""));
        amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        box.addView(amount);
        final EditText note = Ui.input(this, getString(R.string.tx_note_hint));
        note.setText(e.note == null ? "" : e.note);
        Ui.add(box, note, 8);
        final String[] category = {e.category == null ? "" : e.category};
        final TextView catRow = Ui.muted(this, getString(R.string.tx_category) + ": "
                + (category[0].length() == 0 ? "؟" : category[0]));
        catRow.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 12));
        catRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final List<Cat> cats = db.categories("expense");
                final List<String> names = new ArrayList<String>();
                for (int i = 0; i < cats.size(); i++) {
                    names.add(cats.get(i).name);
                }
                Ui.choose(TransactionsActivity.this, getString(R.string.tx_category), null, names,
                        -1, new Ui.Picker() {
                            @Override
                            public void pick(int which) {
                                category[0] = names.get(which);
                                catRow.setText(getString(R.string.tx_category) + ": " + category[0]);
                            }
                        });
            }
        });
        box.addView(catRow);
        final android.app.AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.tx_edit)
                .setView(box)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                long cents = Fmt.parseCents(amount.getText().toString());
                                if (cents <= 0) {
                                    amount.setError(getString(R.string.amount_invalid));
                                    return;
                                }
                                db.updateExpense(e.id, cents, category[0],
                                        note.getText().toString().trim(), e.createdAt);
                                Ui.toast(TransactionsActivity.this, getString(R.string.tx_saved));
                                dlg.dismiss();
                                load();
                            }
                        });
            }
        });
        dlg.show();
    }

    private void confirmDeleteExpense(final Expense e) {
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.tx_delete)
                .setMessage(Fmt.money(e.amountCents) + " " + getString(R.string.egp)
                        + (e.note == null || e.note.length() == 0 ? "" : " · " + e.note))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.tx_delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteExpense(e.id);
                        Ui.toast(TransactionsActivity.this, getString(R.string.tx_deleted));
                        load();
                    }
                })
                .show();
    }
}
