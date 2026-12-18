package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.content.DialogInterface;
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

import java.util.ArrayList;
import java.util.List;

/** الحسابات: name, the masked number the bank writes, and the balance the app tracks. */
public class AccountsActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    /** حساباتي is three lists, not one: what he holds, what he owes on cards, and what he owns. */
    private static final String TAB_ACCOUNTS = "accounts";
    private static final String TAB_CARDS = "cards";
    private static final String TAB_ASSETS = "assets";

    private static final int OPEN_STATEMENT = 412;
    private Account statementAccount;
    private boolean statementDayFirst;
    private ExpenseDb db;
    private LinearLayout content;
    private LinearLayout tabsRow;
    private LinearLayout summaryHost;
    private String tab = TAB_ACCOUNTS;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new ExpenseDb(this);
        if (saved != null && saved.getLong("statement_account") > 0) {
            statementAccount = db.account(saved.getLong("statement_account"));
            statementDayFirst = saved.getBoolean("statement_day_first");
        }
        Fonts.load(this);
        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        TextView title = tv(getString(R.string.accounts_title), 22, R.color.ink_text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = tv(getString(R.string.accounts_sub), 12, R.color.muted, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tabsLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tabsLp.topMargin = dp(12);
        root.addView(tabsRow, tabsLp);

        summaryHost = new LinearLayout(this);
        summaryHost.setOrientation(LinearLayout.VERTICAL);
        root.addView(summaryHost);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(MATCH, WRAP);
        cp.topMargin = dp(14);
        content.setLayoutParams(cp);
        root.addView(content);

        setContentView(scroller);
        Ui.navBar(this, "library");
        render();
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("statement_preview", false)) {
            root.post(this::showDemoStatement);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        if (content == null) {
            return;
        }
        renderTabs();
        summaryHost.removeAllViews();
        summaryHost.addView(summaryCard());
        content.removeAllViews();

        List<Account> rows = tabRows();
        if (rows.isEmpty()) {
            LinearLayout empty = card();
            empty.addView(tv(getString(emptyText()), 13, R.color.ink_text, false));
            content.addView(empty);
        }
        for (final Account a : rows) {
            content.addView(rowFor(a));
        }

        List<Account> leftovers = db.starterLeftovers();
        if (!leftovers.isEmpty() && !"1".equals(db.setting(LEFTOVERS_DISMISSED, ""))) {
            content.addView(leftoverRow(leftovers));
        }

        TextView add = tv("+ " + addLabel(), 15, R.color.ink_bg, true);
        add.setGravity(Gravity.CENTER);
        add.setBackgroundResource(R.drawable.bg_button);
        add.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(6);
        add.setLayoutParams(lp);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (TAB_ASSETS.equals(tab)) {
                    editAsset(null);
                } else {
                    startActivity(new Intent(AccountsActivity.this, AddAccountActivity.class));
                }
            }
        });
        content.addView(add);
        Fonts.apply(content);
        Fonts.apply(summaryHost);
        Fonts.apply(tabsRow);
    }

    /**
     * The placeholder accounts an old build seeded, offered for removal and never removed on their
     * own. He sees exactly which ones before anything happens, and the list is built from what is
     * true at that moment: a zero balance, no transactions, and one of the six old names.
     */
    /** Once he has answered the placeholder question, it does not come back and ask again. */
    private static final String LEFTOVERS_DISMISSED = "starter_leftovers_dismissed";

    /** The list ends with a full stop, so it reads as a finished sentence before the next line. */
    private static void endWithStop(List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        int last = names.size() - 1;
        names.set(last, names.get(last) + ".");
    }

    private LinearLayout leftoverRow(final List<Account> leftovers) {
        LinearLayout c = card();
        c.addView(tv(getString(R.string.starter_leftovers_title,
                Fmt.digits(String.valueOf(leftovers.size()))), 13, R.color.ink_text, true));
        c.addView(tv(getString(R.string.starter_leftovers_sub), 11, R.color.muted, false));
        TextView open = tv(getString(R.string.starter_leftovers_open), 13, R.color.accent, true);
        open.setPadding(0, dp(8), 0, 0);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final List<Account> now = db.starterLeftovers();
                List<String> names = new ArrayList<String>();
                for (int i = 0; i < now.size(); i++) {
                    names.add(now.get(i).name);
                }
                endWithStop(names);
                new Dialogs.ThemedBuilder(AccountsActivity.this)
                        .setTitle(R.string.starter_leftovers_short)
                        .setView(Ui.listBody(AccountsActivity.this,
                                getString(R.string.starter_leftovers_intro), names,
                                getString(R.string.starter_leftovers_tail)))
                        .setNegativeButton(R.string.starter_leftovers_keep,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int which) {
                                        db.setSetting(LEFTOVERS_DISMISSED, "1");
                                        render();
                                    }
                                })
                        .setPositiveButton(R.string.starter_leftovers_delete,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface d, int which) {
                                        applyLeftoverCleanup(now);
                                    }
                                })
                        .show();
            }
        });
        c.addView(open);
        return c;
    }

    /**
     * What actually happened, said plainly and once: the names that went, and how many accounts he
     * still has. Nothing else was touched, and the row does not come back afterwards.
     */
    private void applyLeftoverCleanup(List<Account> going) {
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < going.size(); i++) {
            names.add(going.get(i).name);
        }
        endWithStop(names);
        int removed = db.deleteStarterLeftovers();
        db.setSetting(LEFTOVERS_DISMISSED, "1");
        int left = db.accountsFull().size();
        new Dialogs.ThemedBuilder(AccountsActivity.this)
                .setTitle(getString(R.string.starter_leftovers_removed_title,
                        Fmt.digits(String.valueOf(removed))))
                .setView(Ui.listBody(AccountsActivity.this,
                        getString(R.string.starter_leftovers_removed_intro), names,
                        getString(R.string.starter_leftovers_removed_tail,
                                Fmt.digits(String.valueOf(left)))))
                .setPositiveButton(R.string.starter_leftovers_ok, null)
                .show();
        render();
    }

    /** حسابات / كروت / أصول, in the order he approved. */
    private void renderTabs() {
        tabsRow.removeAllViews();
        tabsRow.addView(tabChip(TAB_ACCOUNTS, R.string.accounts_tab_accounts));
        tabsRow.addView(tabChip(TAB_CARDS, R.string.accounts_tab_cards));
        tabsRow.addView(tabChip(TAB_ASSETS, R.string.accounts_tab_assets));
    }

    private TextView tabChip(final String which, int labelRes) {
        boolean on = which.equals(tab);
        TextView t = tv(getString(labelRes), 13, on ? R.color.ink_bg : R.color.muted, on);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(20), dp(9), dp(20), dp(9));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(on ? getResources().getColor(R.color.accent) : getResources().getColor(R.color.card2));
        bg.setStroke(1, getResources().getColor(on ? R.color.accent : R.color.stroke));
        t.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = which;
                render();
            }
        });
        return t;
    }

    private List<Account> tabRows() {
        List<Account> out = new java.util.ArrayList<Account>();
        if (TAB_ASSETS.equals(tab)) {
            return db.assets();
        }
        for (Account a : db.moneyAccounts()) {
            if (TAB_CARDS.equals(tab) == a.isCredit()) {
                out.add(a);
            }
        }
        return out;
    }

    private int emptyText() {
        if (TAB_CARDS.equals(tab)) {
            return R.string.cards_empty;
        }
        if (TAB_ASSETS.equals(tab)) {
            return R.string.assets_empty;
        }
        return R.string.accounts_empty;
    }

    private String addLabel() {
        if (TAB_CARDS.equals(tab)) {
            return getString(R.string.accounts_add_card);
        }
        if (TAB_ASSETS.equals(tab)) {
            return getString(R.string.assets_add);
        }
        return getString(R.string.accounts_add);
    }

    /** One row. An account carries a masked number and a جرد; an asset carries a value and nothing else. */
    private LinearLayout rowFor(final Account a) {
        LinearLayout row = card();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Providers.Provider p = Providers.bySlug(a.provider);
        int logo = p == null ? 0 : p.logoRes(this);
        if (logo != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(logo);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(24), dp(24));
            ilp.leftMargin = dp(8);
            top.addView(iv, ilp);
        }
        TextView nameView = tv(a.name, 15, R.color.ink_text, true);
        // Name on the right, balance on the left, and a gap between them: without the explicit
        // gravity a short mixed Arabic/Latin name drifts in from the right and the balance
        // ends up sitting on top of it.
        nameView.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        top.addView(nameView, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView amount;
        if (a.needsReconcile()) {
            // A bank below zero is a mismatch, not a minus balance: ask for a جرد instead.
            amount = tv(getString(R.string.accounts_needs_jard), 14, R.color.warning_text, true);
        } else {
            amount = tv(Fmt.money(a.balanceCents) + " " + getString(R.string.egp), 14,
                    R.color.ink_text, true);
            // A minus sign belongs at the front of the number, not wherever the RTL run puts it.
            amount.setTextDirection(View.TEXT_DIRECTION_LTR);
        }
        amount.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams amountLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        amountLp.leftMargin = dp(12);
        top.addView(amount, amountLp);
        row.addView(top);
        ExpenseDb.CreditCheck credit = db.creditCheck(a);
        if (credit != null) {
            row.addView(tv(getString(R.string.credit_check_amounts, Fmt.money(credit.outstanding),
                    Fmt.money(credit.recorded)), 12, R.color.muted, false));
            if (credit.difference != 0) {
                TextView warning = tv(getString(credit.difference > 0 ? R.string.credit_missing
                        : R.string.credit_mismatch, Fmt.money(Math.abs(credit.difference))),
                        12, R.color.warning_text, true);
                MoneyColor.warning(warning);
                warning.setPadding(dp(8), dp(3), dp(8), dp(3));
                row.addView(warning);
            }
        }

        StringBuilder sub = new StringBuilder();
        if (a.isAsset()) {
            sub.append(getString(R.string.asset_row_sub));
        } else {
            sub.append(a.mask.length() == 0 ? getString(R.string.accounts_no_mask) : a.mask);
            if (a.isCredit() && a.limitCents > 0) {
                sub.append(" · ").append(getString(R.string.cards_limit,
                        Fmt.money(a.limitCents)));
            }
            BalanceCheck open = a.isCredit() ? null : openGap(a.id);
            if (open != null) {
                sub.append(" · ").append(getString(R.string.accounts_gap, Fmt.money(open.gapCents)));
            }
        }
        TextView subView = tv(sub.toString(), 12,
                a.isAsset() ? R.color.muted
                        : (openGap(a.id) != null ? R.color.warning_text : R.color.muted), false);
        subView.setTextDirection(View.TEXT_DIRECTION_LTR);
        row.addView(subView);

        if (!a.isAsset()) {
            TextView check = tv(getString(R.string.accounts_check_balance), 12,
                    R.color.accent, true);
            LinearLayout.LayoutParams klp = new LinearLayout.LayoutParams(WRAP, WRAP);
            klp.topMargin = dp(6);
            check.setLayoutParams(klp);
            check.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    checkBalance(a);
                }
            });
            row.addView(check);
            if (a.isCredit() || "debit".equals(a.kind)) {
                TextView statement = tv("مطابقة كشف CSV", 12, R.color.accent, true);
                statement.setMinHeight(dp(48));
                statement.setGravity(Gravity.CENTER_VERTICAL);
                statement.setOnClickListener(v -> chooseStatement(a));
                row.addView(statement);
            }
        }
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (a.isAsset()) {
                    editAsset(a);
                } else {
                    edit(a);
                }
            }
        });
        return row;
    }

    /** One number at the top, and it belongs to the tab he is on. */
    private LinearLayout summaryCard() {
        LinearLayout c = card();
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp.topMargin = dp(14);
        nlp.bottomMargin = dp(4);
        c.setLayoutParams(nlp);

        if (TAB_CARDS.equals(tab)) {
            long owed = 0;
            long available = 0;
            for (Account a : db.moneyAccounts()) {
                if (!a.isCredit()) {
                    continue;
                }
                if (a.balanceCents < 0) {
                    owed += -a.balanceCents;
                }
                available += db.cardAvailable(a.id, Math.max(0, a.limitCents + a.balanceCents));
            }
            c.addView(tv(getString(R.string.cards_available), 12, R.color.muted, false));
            c.addView(tv(Fmt.money(available) + " " + getString(R.string.egp), 26, R.color.ink_text, true));
            c.addView(tv(getString(R.string.cards_owed, Fmt.money(owed)), 11, R.color.muted, false));
            return c;
        }
        if (TAB_ASSETS.equals(tab)) {
            long total = 0;
            for (Account a : db.assets()) {
                total += a.balanceCents;
            }
            c.addView(tv(getString(R.string.assets_value), 12, R.color.muted, false));
            c.addView(tv(Fmt.money(total) + " " + getString(R.string.egp), 26, R.color.ink_text, true));
            c.addView(tv(getString(R.string.assets_value_sub), 11, R.color.muted, false));
            return c;
        }

        long total = 0;
        int count = 0;
        boolean mismatch = false;
        for (Account a : db.moneyAccounts()) {
            if (!a.isCredit()) {
                total += a.countedCents();
                count++;
                mismatch |= a.needsReconcile();
            }
        }
        c.addView(tv(getString(R.string.accounts_net_worth), 12, R.color.muted, false));
        c.addView(tv(Fmt.money(total) + " " + getString(R.string.egp), 26, R.color.ink_text, true));
        c.addView(tv(Fmt.count(this, R.string.accounts_held_count, Integer.valueOf(count)), 11,
                R.color.muted, false));
        if (mismatch) {
            c.addView(tv(getString(R.string.accounts_needs_jard_note), 11, R.color.warning_text, false));
        }
        return c;
    }

    /** An asset is a name and a value: no bank, no masked number, no جرد. */
    private void editAsset(final Account existing) {
        final Account a = existing == null ? new Account() : existing;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText name = field(box, getString(R.string.asset_name_hint), a.name,
                InputType.TYPE_CLASS_TEXT, R.id.account_name_input);
        final EditText value = field(box, getString(R.string.asset_value_hint),
                a.balanceCents == 0 ? "" : Fmt.money(a.balanceCents).replace(",", ""),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL,
                R.id.account_balance_input);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(existing == null ? R.string.assets_add : R.string.asset_edit);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String nm = name.getText().toString().trim();
                if (nm.length() == 0) {
                    Toast.makeText(AccountsActivity.this, R.string.accounts_name_required,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                a.name = nm;
                a.kind = "asset";
                a.mask = "";
                a.provider = "";
                a.counted = false;
                a.balanceCents = Fmt.parseSignedCents(value.getText().toString());
                db.saveAccount(a);
                render();
            }
        });
        b.show();
    }

    /**
     * جرد رصيد: he types what the bank says, the app compares it to its own figure, and the gap is
     * kept on the row until it is settled. This is his own idea, so it stays simple: one number in,
     * one difference out.
     */
    private void showDemoStatement() {
        try (ExpenseDb demo = new ExpenseDb(this, null)) {
            ReportDemo.fill(demo);
            Account account = demo.accountsFull().get(0);
            List<StatementCsv.Line> rows = StatementCsv.read(new java.io.StringReader(
                    "Date,Description,Debit,Credit\n2026-11-13,Clinic,1350,\n"
                    + "2026-11-18,Stationery,120,\n2026-11-28,Home,750,\n"), true);
            showStatement(account, StatementCsv.compare(rows, demo.allExpenses(), account.id,
                    account.mask, ReportDemo.day(11, 1).getTimeZone()));
        } catch (java.io.IOException error) {
            throw new IllegalStateException(error);
        }
    }

    private void chooseStatement(Account a) {
        new Dialogs.ThemedBuilder(this).setTitle("مطابقة كشف " + a.name)
                .setMessage("المقارنة للعرض بس ومش بتعدّل أي حركة. اختار ترتيب اليوم والشهر المكتوب في الملف. لو السنة مكتوبة الأول، التطبيق هيعرفها تلقائي.")
                .setPositiveButton("يوم / شهر", (dialog, which) -> openStatement(a, true))
                .setNeutralButton("شهر / يوم", (dialog, which) -> openStatement(a, false))
                .setNegativeButton(R.string.cancel, null).show();
    }

    private void openStatement(Account a, boolean dayFirst) {
        statementAccount = a;
        statementDayFirst = dayFirst;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");  // Some file apps register CSV as application/octet-stream.
        try { startActivityForResult(i, OPEN_STATEMENT); }
        catch (android.content.ActivityNotFoundException e) { Toast.makeText(this,
                "مفيش تطبيق لاختيار الملفات", Toast.LENGTH_SHORT).show(); }
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (statementAccount != null) out.putLong("statement_account", statementAccount.id);
        out.putBoolean("statement_day_first", statementDayFirst);
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != OPEN_STATEMENT || result != RESULT_OK || data == null || data.getData() == null
                || statementAccount == null) return;
        Account a = statementAccount;
        boolean dayFirst = statementDayFirst;
        android.net.Uri uri = data.getData();
        new Thread(() -> {
            try (java.io.InputStream input = getContentResolver().openInputStream(uri);
                    ExpenseDb readDb = new ExpenseDb(getApplicationContext())) {
                if (input == null) throw new java.io.IOException("الملف مش متاح");
                java.io.Reader reader = new java.io.InputStreamReader(input,
                        java.nio.charset.StandardCharsets.UTF_8.newDecoder());
                List<StatementCsv.Line> bank = StatementCsv.read(reader, dayFirst);
                StatementCsv.Comparison summary = StatementCsv.compare(bank, readDb.allExpenses(),
                        a.id, a.mask, java.util.TimeZone.getDefault());
                runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) showStatement(a, summary); });
            } catch (Exception ignored) {
                runOnUiThread(() -> { if (!isFinishing() && !isDestroyed()) {
                    new Dialogs.ThemedBuilder(this).setTitle("الكشف ما اتقراش")
                        .setMessage("اختار CSV بترميز UTF-8. لازم فيه تاريخ ومبلغ موقّع (السالب خصم)، أو تاريخ وعمودي مدين ودائن. راجع ترتيب اليوم والشهر، وإن كل سطر فيه تاريخ ومبلغ صالحين. مفيش حاجة اتعدّلت.")
                        .setPositiveButton(android.R.string.ok, null).show();
                } });
            }
        }).start();
    }

    private void showStatement(Account account, StatementCsv.Comparison x) {
        StatementSheet.show(this, account, x);
    }

    private void checkBalance(final Account a) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final EditText said = field(box, getString(R.string.accounts_check_hint), "",
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED,
                R.id.account_balance_input);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.accounts_check_balance);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                long cents = Fmt.parseSignedCents(said.getText().toString());
                db.insertBalanceCheck(a.id, a.mask, cents, a.balanceCents);
                long gap = a.balanceCents - cents;
                Toast.makeText(AccountsActivity.this,
                        gap == 0 ? getString(R.string.accounts_check_match)
                                : getString(R.string.accounts_check_gap, Fmt.money(Math.abs(gap))),
                        Toast.LENGTH_LONG).show();
                render();
            }
        });
        b.show();
    }

    /** One number at the top: what he actually holds across his own accounts. */
    private LinearLayout netWorthCard() {
        LinearLayout c = card();
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nlp.topMargin = dp(14);
        nlp.bottomMargin = dp(4);
        c.setLayoutParams(nlp);
        long total = 0;
        boolean mismatch = false;
        for (Account a : db.accountsFull()) {
            if (!a.isCredit() && a.counted) {
                total += a.countedCents();
                mismatch |= a.needsReconcile();
            }
        }
        c.addView(tv(getString(R.string.accounts_net_worth), 12, R.color.muted, false));
        c.addView(tv(Fmt.money(total) + " " + getString(R.string.egp), 26, R.color.ink_text, true));
        c.addView(tv(getString(R.string.accounts_net_worth_sub), 11, R.color.muted, false));
        if (mismatch) {
            c.addView(tv(getString(R.string.accounts_needs_jard_note), 11, R.color.warning_text, false));
        }
        return c;
    }

    private BalanceCheck openGap(long accountId) {
        for (BalanceCheck b : db.balanceChecks(true)) {
            if (b.accountId == accountId) {
                return b;
            }
        }
        return null;
    }

    private void edit(final Account existing) {
        final Account a = existing == null ? new Account() : existing;
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));

        final EditText name = field(box, getString(R.string.accounts_name_hint), a.name,
                InputType.TYPE_CLASS_TEXT, R.id.account_name_input);
        final EditText mask = field(box, getString(R.string.accounts_mask_hint), a.mask,
                InputType.TYPE_CLASS_TEXT, R.id.account_mask_input);
        // Never prefill a minus for a bank: that is a mismatch to be re-entered, not a balance.
        final EditText balance = field(box, getString(R.string.accounts_balance_hint),
                a.balanceCents == 0 || a.needsReconcile() ? "" : Fmt.money(a.balanceCents).replace(",", ""),
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                        | InputType.TYPE_NUMBER_FLAG_SIGNED,
                R.id.account_balance_input);

        final EditText debitTail = "debit".equals(a.kind) ? field(box,
                "آخر ٤ أرقام في بطاقة الخصم (اختياري)", a.debitCardTail,
                InputType.TYPE_CLASS_NUMBER, View.generateViewId()) : null;
        if (debitTail != null) debitTail.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        final EditText totalLimit;
        if (a.isCredit()) {
            totalLimit = field(box, getString(R.string.credit_total_limit), a.limitCents > 0
                            ? Fmt.moneyPlain(a.limitCents).replace(",", "") : "",
                    InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, View.generateViewId());
        } else totalLimit = null;

        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(existing == null ? R.string.accounts_add : R.string.accounts_edit);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String nm = name.getText().toString().trim();
                if (nm.length() == 0) {
                    Toast.makeText(AccountsActivity.this, R.string.accounts_name_required,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                a.name = nm;
                a.mask = mask.getText().toString().trim();
                a.balanceCents = Fmt.parseSignedCents(balance.getText().toString());
                if (debitTail != null) {
                    String tail = Fmt.latin(debitTail.getText().toString()).trim();
                    if (!tail.isEmpty() && !tail.matches("[0-9]{4}")) {
                        Ui.toast(AccountsActivity.this, "اكتب ٤ أرقام لبطاقة الخصم أو سيبها فاضية.");
                        return;
                    }
                    a.debitCardTail = tail;
                }
                if (totalLimit != null) a.limitCents = Fmt.parseCents(totalLimit.getText().toString());
                db.saveAccount(a);
                render();
            }
        });
        b.show();
    }

    private EditText field(LinearLayout box, String hint, String value, int inputType, int id) {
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
        lp.topMargin = dp(8);
        box.addView(in, lp);
        return in;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.bg_card);
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.bottomMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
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
