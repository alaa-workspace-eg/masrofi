package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Adding an account, in three steps: what kind, which bank or wallet, then the details.
 *
 * <p>Every step proves where it is before it draws: the kind is set before the provider grid is
 * built, and the provider is chosen before the details form exists. Nothing is saved until the last
 * step, so backing out leaves no half-made account behind.
 */
public class AddAccountActivity extends Activity {

    /** A masked number the bank message carried, so the form opens with it filled in. */
    public static final String EXTRA_MASK = "mask";

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private ExpenseDb db;
    private LinearLayout body;
    private TextView stepLabel;
    private int step = 2;
    private String kind = "";
    private Providers.Provider provider;
    private boolean otherChosen;
    /** What step 3 filled in, carried to the review and then saved. */
    private Account draft;
    private boolean negative;
    private String presetMask = "";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (getIntent() != null && getIntent().getStringExtra(EXTRA_MASK) != null) {
            presetMask = getIntent().getStringExtra(EXTRA_MASK).trim();
        }
        db = new ExpenseDb(this);
        Fonts.load(this);
        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(14), dp(16), dp(28));
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView back = tv("‹", 26, R.color.muted, false);
        back.setPadding(dp(4), 0, dp(12), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goBack();
            }
        });
        top.addView(back);
        TextView title = tv(getString(R.string.add_account_title), 20, R.color.ink_text, true);
        top.addView(title);
        root.addView(top);

        stepLabel = tv("", 12, R.color.accent, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp.topMargin = dp(4);
        root.addView(stepLabel, slp);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(MATCH, WRAP);
        blp.topMargin = dp(10);
        root.addView(body, blp);

        setContentView(scroller);
        render();
    }

    @Override
    public void onBackPressed() {
        goBack();
    }

    private void goBack() {
        if (step == 1) {
            finish();
            return;
        }
        step = step - 1;
        if (step == 1) {
            kind = "";
            provider = null;
            otherChosen = false;
            draft = null;
        }
        if (step == 2) {
            provider = null;
            otherChosen = false;
            draft = null;
        }
        render();
    }

    private void render() {
        if (body == null) {
            return;
        }
        body.removeAllViews();
        // The kinds and the grid share the first screen, so the numbering counts screens, not steps.
        stepLabel.setText(step == 4 ? getString(R.string.add_account_review)
                : Fmt.count(this, R.string.add_account_step, Math.max(1, step - 1)));
        if (step == 1) {
            renderKind();
        } else if (step == 2) {
            renderProviders();
        } else if (step == 3) {
            renderDetails();
        } else {
            renderReview();
        }
        Fonts.apply(body);
    }

    // Step 1: the four kinds he named. Bank and credit pick from the banks, wallet from the
    // wallets, and cash has no provider to pick, so it goes straight to the details.
    private void renderKind() {
        body.addView(tile(getString(R.string.add_account_kind_bank),
                getString(R.string.add_account_kind_bank_sub), R.drawable.ic_bank,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        chooseKind("bank");
                    }
                }));
        body.addView(tile(getString(R.string.add_account_kind_wallet),
                getString(R.string.add_account_kind_wallet_sub), R.drawable.ic_wallet,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        chooseKind("wallet");
                    }
                }));
        body.addView(tile(getString(R.string.add_account_kind_cash),
                getString(R.string.add_account_kind_cash_sub), R.drawable.ic_cash,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        chooseKind("cash");
                    }
                }));
        body.addView(tile(getString(R.string.add_account_kind_credit),
                getString(R.string.add_account_kind_credit_sub), R.drawable.ic_card,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        chooseKind("credit");
                    }
                }));
    }

    private void chooseKind(String picked) {
        kind = picked;
        if ("cash".equals(kind)) {
            provider = null;
            otherChosen = false;
            negative = false;
            step = 3;
        } else {
            step = 2;
        }
        render();
    }

    // Step 2: the kinds stay on screen as a row of chips, then a search box, then the grid. His
    // reference keeps both on one screen so he can change his mind without going back a step.
    private void renderProviders() {
        LinearLayout kinds = new LinearLayout(this);
        kinds.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(MATCH, WRAP);
        body.addView(kinds, klp);
        addKindChip(kinds, "bank", getString(R.string.add_account_kind_bank_short));
        addKindChip(kinds, "wallet", getString(R.string.add_account_kind_wallet_short));
        addKindChip(kinds, "cash", getString(R.string.add_account_kind_cash));
        addKindChip(kinds, "credit", getString(R.string.add_account_kind_credit));

        final EditText search = new EditText(this);
        search.setId(R.id.account_search);
        search.setHint(getString(R.string.add_account_search_hint));
        search.setTextSize(13);
        search.setSingleLine(true);
        search.setTextColor(getResources().getColor(R.color.ink_text));
        search.setHintTextColor(getResources().getColor(R.color.muted));
        search.setBackgroundResource(R.drawable.bg_input);
        search.setPadding(dp(12), dp(10), dp(12), dp(10));
        search.setTextDirection(View.TEXT_DIRECTION_RTL);
        search.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(MATCH, WRAP);
        slp2.topMargin = dp(10);
        body.addView(search, slp2);

        Providers.Provider[] list = "wallet".equals(kind) ? Providers.WALLETS : Providers.BANKS;
        final LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setId(R.id.account_provider_grid);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(MATCH, WRAP);
        glp.topMargin = dp(4);
        body.addView(grid, glp);
        fillGrid(grid, list);

        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s2, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s2, int a, int b, int c) {
                String q = s2 == null ? "" : s2.toString().trim();
                Providers.Provider[] all = "wallet".equals(kind) ? Providers.WALLETS : Providers.BANKS;
                if (q.length() == 0) {
                    fillGrid(grid, all);
                    return;
                }
                java.util.List<Providers.Provider> hits = new java.util.ArrayList<Providers.Provider>();
                for (Providers.Provider pr : all) {
                    if (pr.name.contains(q) || pr.slug.contains(q.toLowerCase(java.util.Locale.US))) {
                        hits.add(pr);
                    }
                }
                fillGrid(grid, hits.toArray(new Providers.Provider[0]));
            }

            @Override
            public void afterTextChanged(android.text.Editable s2) {
            }
        });
        LinearLayout row = null;
        if (row == null) {
            row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            body.addView(row);
        }
        int filled = list.length % 3;
        for (int i = filled; i > 0 && filled != 0; i--) {
            row.addView(new View(this), weight());
        }
        LinearLayout otherRow = new LinearLayout(this);
        otherRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(MATCH, WRAP);
        olp.topMargin = dp(8);
        body.addView(otherRow, olp);
        otherRow.addView(otherTile(), weight());
        otherRow.addView(new View(this), weight());
        otherRow.addView(new View(this), weight());

        TextView next = tv(getString(R.string.next), 15, R.color.ink_bg, true);
        next.setGravity(Gravity.CENTER);
        next.setBackgroundResource(R.drawable.bg_button);
        next.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams nlp2 = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp2.topMargin = dp(16);
        body.addView(next, nlp2);
    }

    private void addKindChip(LinearLayout row, final String key, String label) {
        boolean on = key.equals(kind);
        TextView chip = tv(label, 12, on ? R.color.ink_bg : R.color.muted, on);
        chip.setGravity(Gravity.CENTER);
        chip.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_pill_soft);
        chip.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        row.addView(chip, lp);
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseKind(key);
            }
        });
    }

    /** Rebuilds the provider grid in place, three to a row, so the search can filter it. */
    private void fillGrid(LinearLayout grid, Providers.Provider[] list) {
        grid.removeAllViews();
        LinearLayout row = null;
        for (int i = 0; i < list.length; i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, WRAP);
                rlp.topMargin = dp(8);
                grid.addView(row, rlp);
            }
            row.addView(providerTile(list[i]), weight());
        }
        if (row != null) {
            for (int i = list.length % 3; i > 0 && i < 3; i++) {
                row.addView(new View(this), weight());
            }
        }
    }

    private View providerTile(final Providers.Provider p) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(6), dp(10), dp(6), dp(10));
        int logo = p.logoRes(this);
        if (logo != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(logo);
            c.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));
        } else {
            ImageView iv = new ImageView(this);
            iv.setImageResource(R.drawable.ic_bank);
            c.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
        }
        TextView name = tv(p.name, 11, R.color.ink_text, false);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp.topMargin = dp(6);
        c.addView(name, nlp);
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                provider = p;
                otherChosen = false;
                step = 3;
                render();
            }
        });
        return c;
    }

    private View otherTile() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(6), dp(10), dp(6), dp(10));
        ImageView iv = new ImageView(this);
        iv.setImageResource(R.drawable.ic_bank);
        c.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
        TextView name = tv(getString(R.string.add_account_other), 11, R.color.ink_text, false);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp.topMargin = dp(6);
        c.addView(name, nlp);
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                provider = null;
                otherChosen = true;
                step = 3;
                render();
            }
        });
        return c;
    }

    // Step 3: the details, with the provider's name already in the name field.
    private void renderDetails() {
        final boolean cash = "cash".equals(kind);
        final boolean credit = "credit".equals(kind);
        String startName = draft != null ? draft.name
                : (cash ? getString(R.string.cash_account_default)
                        : (provider == null ? "" : provider.name));
        String startMask = draft != null ? draft.mask : presetMask;
        String startBalance = draft == null || draft.balanceCents == 0 ? ""
                : Fmt.money(Math.abs(draft.balanceCents)).replace(",", "");
        final EditText name = labelledField(getString(R.string.accounts_name_hint),
                startName, InputType.TYPE_CLASS_TEXT, R.id.account_name_input);
        // Only a bank, a wallet or a card carries a number. Cash has none, so it is not asked for.
        final EditText mask = cash ? null
                : labelledField(getString("wallet".equals(kind)
                                ? R.string.accounts_wallet_hint : R.string.accounts_mask_hint),
                        startMask, InputType.TYPE_CLASS_TEXT, R.id.account_mask_input);
        final EditText balance = labelledField(getString(credit
                        ? R.string.accounts_balance_hint_credit : R.string.accounts_balance_hint),
                startBalance, InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL,
                R.id.account_balance_input);

        final EditText totalLimit = credit
                ? labelledField(getString(R.string.credit_total_limit),
                        draft == null || draft.limitCents <= 0 ? "" : Fmt.moneyPlain(draft.limitCents).replace(",", ""),
                        InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, View.generateViewId())
                : null;

        // Only a card can be in debt. Cash and a bank balance below zero mean the arithmetic and
        // the bank disagree, which is a جرد, not a negative number he should be able to type.
        final TextView sign;
        if (credit) {
            sign = tv(getString(R.string.add_account_negative), 13,
                    negative ? R.color.ink_bg : R.color.muted, true);
            sign.setGravity(Gravity.CENTER);
            sign.setBackgroundResource(negative ? R.drawable.bg_button : R.drawable.bg_pill_soft);
            sign.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(WRAP, WRAP);
            slp.topMargin = dp(12);
            sign.setLayoutParams(slp);
            sign.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    // Restyle in place: rebuilding the step would throw away what he already typed.
                    negative = !negative;
                    sign.setBackgroundResource(negative ? R.drawable.bg_button : R.drawable.bg_pill_soft);
                    sign.setTextColor(getResources().getColor(
                            negative ? R.color.ink_bg : R.color.muted));
                }
            });
            body.addView(sign);
        } else {
            sign = null;
            negative = false;
        }

        // The switch carries no text of its own: in an RTL row its label lands under the thumb.
        LinearLayout countedRow = new LinearLayout(this);
        countedRow.setOrientation(LinearLayout.HORIZONTAL);
        countedRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        crlp.topMargin = dp(12);
        body.addView(countedRow, crlp);
        countedRow.addView(tv(getString(R.string.add_account_counted), 13, R.color.ink_text, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        final android.widget.Switch counted = new android.widget.Switch(this);
        counted.setChecked(draft == null || draft.counted);
        countedRow.addView(counted, new LinearLayout.LayoutParams(WRAP, WRAP));

        TextView next = tv(getString(R.string.next), 15, R.color.ink_bg, true);
        next.setGravity(Gravity.CENTER);
        next.setBackgroundResource(R.drawable.bg_button);
        next.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(16);
        next.setLayoutParams(lp);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String nm = name.getText().toString().trim();
                if (nm.length() == 0) {
                    Toast.makeText(AddAccountActivity.this, R.string.accounts_name_required,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Account a = new Account();
                a.name = nm;
                a.mask = mask == null ? "" : mask.getText().toString().trim();
                long cents = Fmt.parseSignedCents(balance.getText().toString());
                a.balanceCents = negative ? -Math.abs(cents) : cents;
                a.counted = counted.isChecked();
                a.provider = provider == null ? "" : provider.slug;
                if (credit) {
                    a.kind = "credit";
                    a.limitCents = Fmt.parseCents(totalLimit.getText().toString());
                } else if (cash) a.kind = "cash";
                draft = a;
                step = 4;
                render();
            }
        });
        body.addView(next);
    }

    /** The account as it will be saved, before it is saved. */
    private void renderReview() {
        if (draft == null) {
            // Nothing to review means step 3 never completed; send him back rather than save a blank.
            step = 3;
            render();
            return;
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        body.addView(c);

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int logo = provider == null ? 0 : provider.logoRes(this);
        ImageView iv = new ImageView(this);
        if (logo != 0) {
            iv.setImageResource(logo);
        } else {
            iv.setImageResource(R.drawable.ic_bank);
        }
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(36), dp(36));
        ilp.leftMargin = dp(10);
        top.addView(iv, ilp);
        top.addView(tv(draft.name, 16, R.color.ink_text, true),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView amount = draft.needsReconcile()
                ? tv(getString(R.string.accounts_needs_jard), 15, R.color.warning_text, true)
                : tv(Fmt.money(draft.balanceCents) + " " + getString(R.string.egp), 15,
                        R.color.ink_text, true);
        amount.setTextDirection(View.TEXT_DIRECTION_LTR);
        top.addView(amount);
        c.addView(top);

        if (draft.mask.length() > 0) {
            TextView m = tv(draft.mask, 12, R.color.muted, false);
            m.setTextDirection(View.TEXT_DIRECTION_LTR);
            LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(MATCH, WRAP);
            mlp.topMargin = dp(6);
            c.addView(m, mlp);
        }
        if (draft.isCredit() && draft.limitCents > 0) {
            Ui.add(c, Ui.muted(this, getString(R.string.credit_total_limit) + " · "
                    + Fmt.money(draft.limitCents) + " " + getString(R.string.egp)), 6);
        }
        TextView note = tv(getString(draft.counted ? R.string.add_account_counts_in
                : R.string.add_account_not_counted), 11, R.color.muted, false);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp.topMargin = dp(6);
        c.addView(note, nlp);

        TextView save = tv(getString(R.string.save), 15, R.color.ink_bg, true);
        save.setGravity(Gravity.CENTER);
        save.setBackgroundResource(R.drawable.bg_button);
        save.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(14);
        save.setLayoutParams(lp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                db.saveAccount(draft);
                setResult(RESULT_OK);
                finish();
            }
        });
        body.addView(save);

        TextView back = tv(getString(R.string.add_account_edit), 13, R.color.muted, false);
        back.setGravity(Gravity.CENTER);
        back.setPadding(0, dp(12), 0, dp(6));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                step = 3;
                render();
            }
        });
        body.addView(back);
    }

    /** A visible label above the box, so the field still says what it is once something is typed. */
    private EditText labelledField(String label, String value, int inputType, int id) {
        TextView l = tv(label, 12, R.color.muted, false);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, WRAP);
        llp.topMargin = dp(12);
        body.addView(l, llp);
        return field("", value, inputType, id);
    }

    private EditText field(String hint, String value, int inputType, int id) {
        EditText in = new EditText(this);
        in.setId(id);
        in.setHint(hint);
        in.setText(value == null ? "" : value);
        in.setInputType(inputType);
        in.setTextColor(getResources().getColor(R.color.ink_text));
        in.setHintTextColor(getResources().getColor(R.color.muted));
        in.setBackgroundResource(R.drawable.bg_input);
        in.setPadding(dp(14), dp(12), dp(14), dp(12));
        in.setTextDirection(View.TEXT_DIRECTION_RTL);
        in.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(10);
        body.addView(in, lp);
        return in;
    }

    private View tile(String title, String sub, int icon, View.OnClickListener click) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(14), dp(16), dp(14), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(10);
        c.setLayoutParams(lp);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        c.addView(iv, new LinearLayout.LayoutParams(dp(28), dp(28)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        tlp.leftMargin = dp(12);
        tlp.rightMargin = dp(12);
        c.addView(texts, tlp);
        texts.addView(tv(title, 15, R.color.ink_text, true));
        texts.addView(tv(sub, 12, R.color.muted, false));
        c.setOnClickListener(click);
        return c;
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.leftMargin = dp(3);
        lp.rightMargin = dp(3);
        return lp;
    }

    private TextView tv(String text, int sizeSp, int colorRes, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTextColor(getResources().getColor(colorRes));
        if (bold) {
            Fonts.markBold(t);
        }
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
