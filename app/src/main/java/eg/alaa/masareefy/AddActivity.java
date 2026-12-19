package eg.alaa.masareefy;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Entry in the shape he asked for: the amount and its keypad first, then the category,
 * then the type and the save at the bottom. One decision per step.
 */
public class AddActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final String OPS = "+\u2212\u00d7\u00f7";

    private ExpenseDb db;
    private List<Cat> cats = new ArrayList<Cat>();
    private String[] methods = new String[0];
    private final StringBuilder expr = new StringBuilder();
    private String direction = "out";
    private String category = "";
    private String method = "";
    private long when = System.currentTimeMillis();
    private boolean repeat;
    private boolean transfer;

    private TextView amountView;
    private TextView dateChip;
    private TextView repeatChip;
    private TextView nextButton;
    private EditText noteInput;
    private LinearLayout keypadBox;
    private LinearLayout chipsRow;
    private LinearLayout tagRow;
    private String tag = "";
    private TextView tagMust, tagNeed, tagWant;
    private LinearLayout step2Box;
    private LinearLayout bottomBox;
    /** The account and date pills above the description; the transfer tab shows its own. */
    private LinearLayout pillsRow;
    private LinearLayout grid;
    private TextView outButton;
    private TextView inButton;
    private TextView transferButton;
    private ScrollView scroller;
    private LinearLayout transferRow;
    private LinearLayout descBox;
    private LinearLayout chipsBox;
    private LinearLayout priorityRow;
    private LinearLayout splitCard;
    private LinearLayout splitBody;
    private TextView splitHeaderValue;
    private boolean splitOpen = false;
    private LinearLayout splitAction;
    private TextView splitSummary;
    private final java.util.Map<String, Long> billParts = new java.util.LinkedHashMap<>();
    private LinearLayout transferBody;
    private EditText transferFee;
    private TextView accountChip;
    private TextView priorityCore;
    private TextView priorityExtra;
    private TextView dateChip2;
    private TextView noteChip;
    private TextView tabExpense;
    private TextView tabIncome;
    private TextView tabTransfer;
    private View caret;
    private String transferNote = "";
    private LinearLayout noteRowHolder;
    private TextView fromBalance;
    private TextView fromChip;
    private TextView toChip;
    private Account fromAcc;
    private Account toAcc;
    private final SimpleDateFormat dayFmt = Fmt.arDate("d MMM");

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new ExpenseDb(this);
        cats = db.categories("expense");
        methods = getResources().getStringArray(R.array.methods);
        if (methods.length > 0) {
            method = methods[0];
        }
        if (!cats.isEmpty()) {
            category = cats.get(0).name;
        }

        scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(8), dp(16), dp(8));
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        root.addView(topBar());

        // The amount, with a caret beside it, the way a sheet that is being typed into looks.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        heroLp.topMargin = dp(6);
        heroLp.bottomMargin = dp(6);
        hero.setLayoutParams(heroLp);
        amountView = tv("0", 36, R.color.ink_text, true);
        amountView.setId(R.id.entry_amount);
        hero.addView(amountView);
        caret = new View(this);
        caret.setBackgroundColor(getResources().getColor(R.color.accent));
        LinearLayout.LayoutParams caretLp = new LinearLayout.LayoutParams(dp(3), dp(34));
        caretLp.setMargins(dp(7), 0, dp(7), 0);
        hero.addView(caret, caretLp);
        hero.addView(tv(getString(R.string.sheet_currency), 15, R.color.muted, false));
        root.addView(hero);
        blink();

        LinearLayout pills = new LinearLayout(this);
        pills.setOrientation(LinearLayout.HORIZONTAL);
        pillsRow = pills;
        root.addView(pills, new LinearLayout.LayoutParams(MATCH, WRAP));
        List<Account> held = db.moneyAccounts();
        fromAcc = held.isEmpty() ? null : held.get(0);
        accountChip = pill(R.drawable.ic_bank,
                fromAcc == null ? getString(R.string.sheet_pick_account) : fromAcc.name,
                R.id.entry_from_chip);
        accountChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickAccount(true);
            }
        });
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        acLp.setMargins(0, 0, dp(4), 0);
        pills.addView(accountChip, acLp);
        dateChip = pill(R.drawable.ic_calendar, todayLabel(), R.id.entry_date);
        dateChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDate();
            }
        });
        LinearLayout.LayoutParams dcLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        dcLp.setMargins(dp(4), 0, 0, 0);
        pills.addView(dateChip, dcLp);

        descBox = new LinearLayout(this);
        descBox.setOrientation(LinearLayout.HORIZONTAL);
        descBox.setGravity(Gravity.CENTER_VERTICAL);
        descBox.setBackgroundResource(R.drawable.bg_box);
        descBox.setPadding(dp(14), dp(0), dp(14), dp(0));
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        descLp.topMargin = dp(12);
        descBox.setLayoutParams(descLp);
        descBox.addView(iconView(R.drawable.ic_shopping, R.color.muted),
                new LinearLayout.LayoutParams(dp(18), dp(18)));
        noteInput = new EditText(this);
        noteInput.setId(R.id.entry_note);
        noteInput.setHint(R.string.sheet_shop_hint);
        noteInput.setBackground(null);
        noteInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        noteInput.setMaxLines(1);
        noteInput.setTextSize(14);
        noteInput.setTextColor(getResources().getColor(R.color.ink_text));
        noteInput.setHintTextColor(getResources().getColor(R.color.muted));
        noteInput.setTextDirection(View.TEXT_DIRECTION_RTL);
        noteInput.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        noteInput.setPadding(dp(10), dp(10), dp(2), dp(10));
        noteInput.setEllipsize(null);
        noteInput.setSingleLine(true);
        descBox.addView(noteInput, new LinearLayout.LayoutParams(0, WRAP, 1f));
        root.addView(descBox);

        chipsBox = new LinearLayout(this);
        chipsBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams chipsLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        chipsLp.topMargin = dp(8);
        chipsBox.setLayoutParams(chipsLp);
        splitCard = splitCard();
        root.addView(splitCard);
        splitSummary = tv("", 12, R.color.muted, false);
        Ui.add(root, splitSummary, 4);
        root.addView(chipsBox);

        priorityRow = new LinearLayout(this);
        priorityRow.setOrientation(LinearLayout.HORIZONTAL);
        priorityRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams prLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        prLp.topMargin = dp(8);
        priorityRow.setLayoutParams(prLp);
        priorityRow.addView(tv(getString(R.string.sheet_priority), 13, R.color.ink_text, false));
        priorityCore = pill(R.drawable.ic_check, getString(R.string.sheet_priority_core), R.id.entry_tag_must);
        priorityExtra = pill(R.drawable.ic_check, getString(R.string.sheet_priority_extra), R.id.entry_tag_want);
        LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        pcLp.setMargins(dp(8), 0, dp(8), 0);
        priorityRow.addView(priorityCore, pcLp);
        priorityRow.addView(priorityExtra, new LinearLayout.LayoutParams(WRAP, WRAP));
        priorityCore.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tag = "must".equals(tag) ? "" : "must";
                renderPriority();
            }
        });
        priorityExtra.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tag = "want".equals(tag) ? "" : "want";
                renderPriority();
            }
        });
        TextView hint = tv(getString(R.string.sheet_priority_hint), 10, R.color.muted, false);
        hint.setGravity(Gravity.LEFT);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        hl.leftMargin = dp(8);
        priorityRow.addView(hint, hl);
        root.addView(priorityRow);

        transferBody = transferBody();
        root.addView(transferBody);

        keypadBox = new LinearLayout(this);
        keypadBox.setId(R.id.entry_keypad);
        keypadBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams kbp = new LinearLayout.LayoutParams(MATCH, WRAP);
        kbp.topMargin = dp(8);
        keypadBox.setLayoutParams(kbp);
        String[][] keys = {
                {"1", "2", "3", "\u00f7"},
                {"4", "5", "6", "\u00d7"},
                {"7", "8", "9", "\u2212"},
                {".", "0", "\u232b", "+"}
        };
        int[][] keyIds = {
                {R.id.entry_key_1, R.id.entry_key_2, R.id.entry_key_3, R.id.entry_key_div},
                {R.id.entry_key_4, R.id.entry_key_5, R.id.entry_key_6, R.id.entry_key_times},
                {R.id.entry_key_7, R.id.entry_key_8, R.id.entry_key_9, R.id.entry_key_minus},
                {R.id.entry_key_dot, R.id.entry_key_0, R.id.entry_key_del, R.id.entry_key_plus}
        };
        for (int r = 0; r < keys.length; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
            row.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));
            for (int c = 0; c < keys[r].length; c++) {
                final String k = keys[r][c];
                TextView key = tv(k, 20, R.color.ink_text, false);
                key.setId(keyIds[r][c]);
                key.setGravity(Gravity.CENTER);
                key.setBackgroundResource(R.drawable.bg_key);
                key.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        press(k);
                    }
                });
                LinearLayout.LayoutParams kp = new LinearLayout.LayoutParams(0, dp(44), 1f);
                kp.setMargins(dp(2), dp(2), dp(2), dp(2));
                row.addView(key, kp);
            }
            keypadBox.addView(row);
        }
        // The save is the widest thing at the bottom; the one shortcut sits beside it and does
        // nothing yet, by his decision, until the basics are done.
        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        bottom.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        bottom.setPadding(dp(16), dp(6), dp(16), dp(10));
        bottom.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        bottom.addView(shortcut(R.drawable.ic_bank, R.string.sheet_shortcut_bank, R.color.shortcut_teal),
                squareLp(0));
        TextView save = tv(getString(R.string.sheet_save), 16, R.color.ink_bg, true);
        save.setId(R.id.entry_save);
        save.setGravity(Gravity.CENTER);
        save.setBackgroundResource(R.drawable.bg_button);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        LinearLayout.LayoutParams saveLp = new LinearLayout.LayoutParams(0, dp(52), 1f);
        saveLp.setMargins(dp(10), 0, 0, 0);
        bottom.addView(save, saveLp);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        page.addView(scroller, new LinearLayout.LayoutParams(MATCH, 0, 1f));
        // The keypad sits on the floor of the sheet, above the save, so it lands in the same
        // place whichever tab is open and never has to be scrolled to.
        keypadBox.setPadding(dp(16), dp(4), dp(16), 0);
        page.addView(keypadBox, new LinearLayout.LayoutParams(MATCH, WRAP));
        page.addView(bottom, new LinearLayout.LayoutParams(MATCH, WRAP));
        setContentView(page);
        Fonts.apply(root);
        buildChips();
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("split_preview", false)) {
            expr.setLength(0);
            expr.append("300");
            billParts.put("أكل", 20000L);
            billParts.put("عمل", 10000L);
            root.post(this::editBillSplit);
        }
        if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                && getIntent().getBooleanExtra("fee_preview", false)) {
            Account source = new Account();
            source.name = "حساب بنكي تجريبي"; source.provider = "cib"; source.balanceCents = 240000;
            Account target = new Account();
            target.name = "محفظة تجريبية"; target.provider = "vodafonecash";
            db.saveAccount(source); db.saveAccount(target);
            fromAcc = source; toAcc = target;
            fromChip.setText(source.name); toChip.setText(target.name);
            fromBalance.setText(Fmt.money(source.balanceCents) + " ج.م");
            expr.setLength(0);
            expr.append("900");
            transfer = true;
            transferFee.setText("٢.٥٠");
        }
        renderAmount();
        renderType();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (chipsBox != null) {
            reloadCats();
        }
    }

    private void showStep2() {
        // The sheet has no second step any more: everything is on one screen.
    }

    private void backToAmount() {
        // Kept for the save path, which returns here when the amount is empty.
    }

    private void press(String k) {
        if (k.equals("\u232b")) {
            if (expr.length() > 0) {
                expr.setLength(expr.length() - 1);
            }
        } else if (k.equals(".")) {
            String last = currentNumber();
            if (last.indexOf('.') < 0 && last.length() < 7) {
                expr.append('.');
            }
        } else if (k.length() == 1 && OPS.indexOf(k.charAt(0)) >= 0) {
            if (expr.length() == 0) {
                return;
            }
            char last = expr.charAt(expr.length() - 1);
            if (OPS.indexOf(last) >= 0) {
                expr.setCharAt(expr.length() - 1, k.charAt(0));
            } else {
                expr.append(k.charAt(0));
            }
        } else {
            if (currentNumber().replace(".", "").length() < 9) {
                expr.append(k);
            }
        }
        renderAmount();
    }

    private String currentNumber() {
        int i = expr.length();
        while (i > 0 && OPS.indexOf(expr.charAt(i - 1)) < 0) {
            i--;
        }
        return expr.substring(i);
    }

    private BigDecimal value() {
        String e = expr.toString().replace('\u2212', '-').replace('\u00d7', '*').replace('\u00f7', '/');
        BigDecimal acc = null;
        char op = '+';
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < e.length(); i++) {
            char c = e.charAt(i);
            if (c == '+' || c == '-' || c == '*' || c == '/') {
                acc = fold(acc, op, num.toString());
                num.setLength(0);
                op = c;
            } else {
                num.append(c);
            }
        }
        acc = fold(acc, op, num.toString());
        return acc == null ? BigDecimal.ZERO : acc;
    }

    private BigDecimal fold(BigDecimal acc, char op, String n) {
        if (n.length() == 0 || n.equals(".")) {
            return acc;
        }
        BigDecimal v;
        try {
            v = new BigDecimal(n);
        } catch (NumberFormatException ex) {
            return acc;
        }
        if (acc == null) {
            return v;
        }
        switch (op) {
            case '+':
                return acc.add(v);
            case '-':
                return acc.subtract(v);
            case '*':
                return acc.multiply(v);
            case '/':
                return v.signum() == 0 ? acc : acc.divide(v, 2, RoundingMode.HALF_UP);
            default:
                return v;
        }
    }

    private LinearLayout topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));

        TextView close = tv("\u00d7", 20, R.color.ink_text, false);
        close.setId(R.id.entry_close);
        close.setGravity(Gravity.CENTER);
        close.setBackgroundResource(R.drawable.bg_tile);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(close, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackgroundResource(R.drawable.bg_segment);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        segLp.setMargins(dp(8), 0, dp(8), 0);
        bar.addView(seg, segLp);
        tabExpense = segment(getString(R.string.sheet_expense), "\u2197");
        tabIncome = segment(getString(R.string.sheet_income), "\u2199");
        tabTransfer = segment(getString(R.string.sheet_transfer), "\u21c4");
        tabExpense.setId(R.id.entry_tab_expense);
        tabIncome.setId(R.id.entry_tab_income);
        tabTransfer.setId(R.id.entry_tab_transfer);
        seg.addView(tabExpense, new LinearLayout.LayoutParams(0, dp(34), 1f));
        seg.addView(tabIncome, new LinearLayout.LayoutParams(0, dp(34), 1f));
        seg.addView(tabTransfer, new LinearLayout.LayoutParams(0, dp(34), 1f));
        tabExpense.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction = "out";
                transfer = false;
                reloadCats();
            }
        });
        tabIncome.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction = "in";
                transfer = false;
                reloadCats();
            }
        });
        tabTransfer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                transfer = true;
                renderType();
            }
        });

        // Placeholder on purpose: it does nothing until he tells me what it should open.
        ImageView grid = iconView(R.drawable.ic_grid, R.color.ink_text);
        grid.setBackgroundResource(R.drawable.bg_tile);
        grid.setPadding(dp(9), dp(9), dp(9), dp(9));
        bar.addView(grid, new LinearLayout.LayoutParams(dp(38), dp(38)));
        return bar;
    }

    private TextView segment(String text, String arrow) {
        TextView t = tv(arrow + " " + text, 13, R.color.muted, false);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_segment);
        return t;
    }

    /** A rounded pill with an icon on its right and a chevron on its left. */
    private TextView pill(int iconRes, String text, int id) {
        TextView t = tv(text, 13, R.color.ink_text, false);
        t.setId(id);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_pill);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.graphics.drawable.Drawable start = getResources().getDrawable(iconRes);
        start.setBounds(0, 0, dp(15), dp(15));
        android.graphics.drawable.Drawable end = getResources().getDrawable(R.drawable.ic_chevron_down);
        end.setBounds(0, 0, dp(14), dp(14));
        t.setCompoundDrawablesRelative(start, null, end, null);
        t.setCompoundDrawablePadding(dp(5));
        return t;
    }

    private ImageView iconView(int res, int color) {
        ImageView v = new ImageView(this);
        v.setImageResource(res);
        v.setColorFilter(getResources().getColor(color));
        return v;
    }

    private LinearLayout.LayoutParams squareLp(int margin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(52));
        lp.setMargins(margin, 0, 0, 0);
        return lp;
    }

    private LinearLayout shortcut(int iconRes, int labelRes, int colorRes) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundResource(R.drawable.bg_box);
        ImageView icon = iconView(iconRes, colorRes);
        box.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView label = tv(getString(labelRes), 9, R.color.muted, false);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
        lp.topMargin = dp(3);
        box.addView(label, lp);
        return box;
    }

    /** Two rows of chips, scrolling sideways: the way he picks a category in the reference app. */
    private void buildChips() {
        if (chipsBox == null) {
            return;
        }
        chipsBox.removeAllViews();
        List<Cat> list = db.categories("in".equals(direction) ? "income" : "expense");
        // Four to a row, each sharing the width. A row of nine squeezed them into vertical
        // slivers; a row of four keeps every name readable and nothing off the screen.
        for (int from = 0; from < list.size(); from += 4) {
            int to = Math.min(from + 4, list.size());
            LinearLayout row = chipRow(list, from, to);
            if (from > 0) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
                lp.topMargin = dp(5);
                row.setLayoutParams(lp);
            }
            chipsBox.addView(row);
        }
    }

    private LinearLayout chipRow(final List<Cat> list, int from, int to) {
        // A plain row that fits its chips to the width: a sideways scroller left the second row
        // parked mid-way in Arabic, so its last chip was cut off at the edge of the screen.
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        row.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));
        for (int i = from; i < to; i++) {
            row.addView(catChip(list.get(i)));
        }
        return row;
    }

    private TextView catChip(final Cat c) {
        boolean on = c.name != null && c.name.equals(category);
        TextView t = tv(c.name, 13, on ? R.color.on_accent : R.color.ink_text, false);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(on ? R.drawable.bg_pill_on : R.drawable.bg_pill);
        t.setPadding(dp(8), dp(7), dp(8), dp(7));
        android.graphics.drawable.Drawable icon = getResources().getDrawable(on
                ? R.drawable.ic_check : Icons.resFor(this, c.name));
        icon.setBounds(0, 0, dp(14), dp(14));
        icon.setColorFilter(on ? getResources().getColor(R.color.on_accent) : c.color,
                android.graphics.PorterDuff.Mode.SRC_IN);
        t.setCompoundDrawablesRelative(icon, null, null, null);
        t.setCompoundDrawablePadding(dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        t.setLayoutParams(lp);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                category = c.name;
                transfer = false;
                renderType();
            }
        });
        return t;
    }

    /** The bordered grid under the chips: split, categories, file, budget, add another. */
    /**
     * The split block: one row when the split is closed, five when it is open. Closed it says
     * what the split is doing and gives the rest of the screen its space back; tapping the row
     * opens it in place, tapping again closes it.
     */
    private LinearLayout splitCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_box);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(8);
        card.setLayoutParams(lp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.setMinimumHeight(dp(52));
        header.setPadding(dp(16), 0, dp(16), 0);
        TextView title = tv(getString(R.string.sheet_split), 15, R.color.ink_text, true);
        title.setTextDirection(View.TEXT_DIRECTION_RTL);
        header.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1f));
        splitHeaderValue = tv(getString(R.string.split_closed), 13, R.color.muted, false);
        splitHeaderValue.setTextDirection(View.TEXT_DIRECTION_RTL);
        header.addView(splitHeaderValue);
        TextView arrow = tv("\u2039", 22, R.color.muted, false);
        arrow.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams arrowLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        arrowLp.leftMargin = dp(8);
        // The row reads right to left, so the arrow's physical right side faces the value. Without
        // this the value and the arrow ran together and «مقفول‹» read as one word.
        arrowLp.rightMargin = dp(10);
        header.addView(arrow, arrowLp);
        header.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                splitOpen = !splitOpen;
                renderSplitState();
            }
        });
        card.addView(header, new LinearLayout.LayoutParams(MATCH, WRAP));

        splitBody = new LinearLayout(this);
        splitBody.setOrientation(LinearLayout.VERTICAL);
        splitBody.setVisibility(splitOpen ? View.VISIBLE : View.GONE);
        card.addView(splitBody, new LinearLayout.LayoutParams(MATCH, WRAP));

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        splitBody.addView(row1, new LinearLayout.LayoutParams(MATCH, WRAP));
        splitAction = cell(R.drawable.ic_sliders, getString(R.string.sheet_split), 0);
        splitAction.setContentDescription("تقسيم الفاتورة");
        splitAction.setMinimumHeight(dp(48));
        splitAction.setOnClickListener(v -> editBillSplit());
        row1.addView(splitAction);
        row1.addView(divider(true));
        row1.addView(cell(R.drawable.ic_bars, getString(R.string.sheet_no_cats), 0));
        row1.addView(divider(true));
        row1.addView(cell(R.drawable.ic_other, getString(R.string.sheet_no_file), 0));

        splitBody.addView(divider(false));

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        splitBody.addView(row2, new LinearLayout.LayoutParams(MATCH, WRAP));
        row2.addView(cell(R.drawable.ic_sliders, getString(R.string.sheet_budget_calc), 1));
        row2.addView(divider(true));
        row2.addView(cell(R.drawable.ic_other, getString(R.string.sheet_add_other), 1));
        return card;
    }

    /** The header always says what the split is doing, open or closed. */
    private void renderSplitState() {
        if (splitBody != null) {
            splitBody.setVisibility(splitOpen ? View.VISIBLE : View.GONE);
        }
        if (splitHeaderValue != null) {
            int parts = billParts == null ? 0 : billParts.size();
            splitHeaderValue.setText(parts == 0
                    ? getString(R.string.split_closed)
                    : getString(R.string.split_parts, String.valueOf(parts)));
        }
    }

    private void editBillSplit() {
        final long total = cents();
        if (total <= 0) { toast(getString(R.string.bad_amount)); return; }
        final List<Cat> options = db.categories("expense");
        if (options.size() < 2) { toast("ضيف فئتين على الأقل عشان تقسّم الفاتورة"); return; }
        final java.util.Map<String, Long> draft = new java.util.LinkedHashMap<>(billParts);
        final LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        form.setPadding(dp(20), dp(8), dp(20), dp(12));
        final TextView totals = Ui.muted(this, "");
        Ui.add(form, totals, 4);
        final LinearLayout items = new LinearLayout(this);
        items.setOrientation(LinearLayout.VERTICAL);
        Ui.add(form, items, 6);
        final Runnable render = () -> editBillPartsBody(totals, items, draft, total);
        render.run();
        Ui.add(form, Ui.primary(this, "أضف مبلغ لفئة", v -> {
            String[] labels = new String[options.size()];
            for (int i = 0; i < options.size(); i++) labels[i] = options.get(i).name;
            Ui.choose(this, "اختار الفئة", null, java.util.Arrays.asList(labels), -1, which -> {
                String name = labels[which];
                final EditText amount = new EditText(this);
                amount.setSingleLine(true);
                amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
                amount.setHint("المبلغ بالجنيه");
                if (draft.containsKey(name)) amount.setText(java.math.BigDecimal.valueOf(draft.get(name), 2).toPlainString());
                android.app.AlertDialog prompt = new Dialogs.ThemedBuilder(this).setTitle(name)
                        .setView(amount).setPositiveButton("حفظ", null).setNegativeButton(R.string.cancel, null).create();
                prompt.show();
                prompt.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(ok -> {
                    long part = Fmt.parseCents(amount.getText().toString());
                    if (part <= 0 || part > total) { amount.setError("اكتب مبلغ أكبر من صفر ومايزيدش عن الإجمالي"); return; }
                    draft.put(name, part);
                    render.run();
                    prompt.dismiss();
                });
            });
        }), 10);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(form);
        android.app.AlertDialog dialog = new Dialogs.ThemedBuilder(this).setTitle("تقسيم الفاتورة")
                .setView(scroll).setPositiveButton("اعتمد التقسيم", null)
                .setNeutralButton("امسح التقسيم", (d, w) -> { billParts.clear(); paintBillSplit(); })
                .setNegativeButton(R.string.cancel, null).create();
        dialog.show();
        dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (draft.size() < 2 || splitSum(draft) != total) {
                toast("اختار فئتين على الأقل وخلي مجموعهم يساوي إجمالي الفاتورة"); return;
            }
            billParts.clear(); billParts.putAll(draft); paintBillSplit(); dialog.dismiss();
        });
    }

    private void editBillPartsBody(TextView totals, LinearLayout items, java.util.Map<String, Long> parts, long total) {
        totals.setText(splitTotals(total, splitSum(parts)));
        items.removeAllViews();
        for (java.util.Map.Entry<String, Long> part : parts.entrySet()) {
            final String name = part.getKey();
            TextView row = tv(name + " · " + Fmt.money(part.getValue()) + " ج.م    ×", 14, R.color.ink_text, false);
            row.setMinHeight(dp(48)); row.setGravity(Gravity.CENTER_VERTICAL);
            row.setOnClickListener(v -> { parts.remove(name); editBillPartsBody(totals, items, parts, total); });
            items.addView(row);
        }
    }

    private static long splitSum(java.util.Map<String, Long> parts) {
        long total = 0;
        for (long amount : parts.values()) {
            if (amount > Long.MAX_VALUE - total) return -1;
            total += amount;
        }
        return total;
    }

    private static String splitTotals(long total, long allocated) {
        return "الإجمالي " + Fmt.money(total) + " ج.م · الموزّع " + Fmt.money(allocated) + " ج.م";
    }

    private void paintBillSplit() {
        if (splitSummary == null) return;
        boolean show = !transfer && !"in".equals(direction) && !billParts.isEmpty();
        splitSummary.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) splitSummary.setText("مقسّمة على " + Integer.toString(billParts.size())
                + " فئات: " + android.text.TextUtils.join("، ", billParts.keySet()));
        renderSplitState();
    }

    private LinearLayout cell(int iconRes, String label, int withSwitch) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(dp(8), dp(7), dp(8), dp(7));
        c.setLayoutParams(new LinearLayout.LayoutParams(0, WRAP, 1f));
        if (withSwitch == 1) {
            android.widget.Switch sw = new android.widget.Switch(this);
            sw.setClickable(false);
            sw.setFocusable(false);
            c.addView(sw, new LinearLayout.LayoutParams(WRAP, WRAP));
        }
        TextView t = tv(label, 11, R.color.ink_text, false);
        t.setGravity(Gravity.CENTER);
        c.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        c.addView(iconView(iconRes, R.color.muted), new LinearLayout.LayoutParams(dp(16), dp(16)));
        return c;
    }

    private View divider(boolean vertical) {
        View v = new View(this);
        v.setBackgroundColor(getResources().getColor(R.color.stroke));
        v.setLayoutParams(vertical ? new LinearLayout.LayoutParams(dp(1), MATCH)
                : new LinearLayout.LayoutParams(MATCH, dp(1)));
        return v;
    }

    /** The تحويل body: from, to, then the note and the date. */
    private LinearLayout transferBody() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_box);
        box.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(12);
        box.setLayoutParams(lp);

        LinearLayout fromRow = new LinearLayout(this);
        fromRow.setOrientation(LinearLayout.HORIZONTAL);
        fromRow.setGravity(Gravity.CENTER_VERTICAL);
        fromRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        fromRow.addView(iconView(R.drawable.ic_bank, R.color.accent), new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout fromText = new LinearLayout(this);
        fromText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ftl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        ftl.setMargins(dp(10), 0, dp(10), 0);
        fromRow.addView(fromText, ftl);
        fromText.addView(tv(getString(R.string.sheet_from_account), 10, R.color.muted, false));
        fromChip = tv(fromAcc == null ? getString(R.string.sheet_pick_account) : fromAcc.name,
                15, R.color.ink_text, true);
        fromChip.setId(R.id.entry_from_chip);
        fromText.addView(fromChip);
        fromBalance = tv(fromAcc == null ? ""
                : Fmt.money(fromAcc.balanceCents) + " " + getString(R.string.egp), 12, R.color.muted, false);
        fromBalance.setTextDirection(View.TEXT_DIRECTION_LTR);
        LinearLayout.LayoutParams fbl = new LinearLayout.LayoutParams(WRAP, WRAP);
        fbl.setMargins(0, 0, dp(8), 0);
        fromRow.addView(fromBalance, fbl);
        fromRow.addView(iconView(R.drawable.ic_chevron_down, R.color.muted), new LinearLayout.LayoutParams(dp(16), dp(16)));
        fromRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickAccount(true);
            }
        });
        box.addView(fromRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(divider(false));

        LinearLayout toRow = new LinearLayout(this);
        toRow.setOrientation(LinearLayout.HORIZONTAL);
        toRow.setGravity(Gravity.CENTER_VERTICAL);
        toRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        toRow.addView(iconView(R.drawable.ic_wallet, R.color.accent), new LinearLayout.LayoutParams(dp(20), dp(20)));
        LinearLayout toText = new LinearLayout(this);
        toText.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ttl = new LinearLayout.LayoutParams(0, WRAP, 1f);
        ttl.setMargins(dp(10), 0, dp(10), 0);
        toRow.addView(toText, ttl);
        toText.addView(tv(getString(R.string.sheet_to_account), 10, R.color.muted, false));
        toChip = tv(getString(R.string.sheet_pick_account), 15, R.color.ink_text, true);
        toChip.setId(R.id.entry_to_chip);
        toText.addView(toChip);
        toRow.addView(iconView(R.drawable.ic_chevron_down, R.color.muted), new LinearLayout.LayoutParams(dp(16), dp(16)));
        toRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickAccount(false);
            }
        });
        box.addView(toRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        box.addView(divider(false));
        LinearLayout feeRow = new LinearLayout(this);
        feeRow.setGravity(Gravity.CENTER_VERTICAL);
        feeRow.setPadding(dp(14), dp(8), dp(14), dp(8));
        TextView feeLabel = tv("رسوم التحويل (ج.م)", 13, R.color.ink_text, false);
        feeRow.addView(feeLabel, new LinearLayout.LayoutParams(0, WRAP, 1f));
        transferFee = new EditText(this);
        transferFee.setId(R.id.entry_transfer_fee);
        transferFee.setSingleLine(true);
        transferFee.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        transferFee.setText("٠.٠٠");
        transferFee.setSelectAllOnFocus(true);
        transferFee.setContentDescription("رسوم التحويل بالجنيه المصري");
        transferFee.setGravity(Gravity.CENTER);
        feeRow.addView(transferFee, new LinearLayout.LayoutParams(dp(100), WRAP));
        box.addView(feeRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        TextView feeHelp = tv("الرسوم بتتسجل مصروف منفصل. مبلغ التحويل مش مصروف.", 11, R.color.muted, false);
        feeHelp.setPadding(dp(14), 0, dp(14), dp(9));
        box.addView(feeHelp);


        LinearLayout noteRow = new LinearLayout(this);
        noteRow.setOrientation(LinearLayout.HORIZONTAL);
        noteRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams nrl = new LinearLayout.LayoutParams(MATCH, WRAP);
        nrl.topMargin = dp(10);
        noteRow.setLayoutParams(nrl);
        noteRow.setPadding(dp(12), 0, dp(12), 0);
        noteChip = pill(R.drawable.ic_other, getString(R.string.sheet_add_note), R.id.entry_note_chip);
        noteChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askTransferNote();
            }
        });
        noteRow.addView(noteChip, new LinearLayout.LayoutParams(0, WRAP, 1f));
        dateChip2 = pill(R.drawable.ic_calendar, todayLabel(), R.id.entry_date2);
        dateChip2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDate();
            }
        });
        LinearLayout.LayoutParams d2 = new LinearLayout.LayoutParams(0, WRAP, 1f);
        d2.setMargins(dp(4), 0, 0, 0);
        noteRow.addView(dateChip2, d2);
        noteRowHolder = noteRow;
        box.addView(noteRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        // Room under the pills, so their outlines stay inside the card's own border.
        box.setPadding(0, 0, 0, dp(10));
        return box;
    }

    private void askTransferNote() {
        final EditText input = new EditText(this);
        input.setText(transferNote);
        input.setHint(R.string.sheet_shop_hint);
        new android.app.AlertDialog.Builder(this)
                .setTitle(R.string.sheet_add_note)
                .setView(input)
                .setPositiveButton(R.string.save, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        transferNote = input.getText().toString().trim();
                        if (noteChip != null) {
                            noteChip.setText(transferNote.length() == 0
                                    ? getString(R.string.sheet_add_note) : transferNote);
                        }
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    /** "اليوم 7:21 م" for the date pill, in his own words. */
    /** The date the entry will carry: the day, not the hour. */
    private String todayLabel() {
        return dayFmt.format(new java.util.Date(when));
    }

    private void blink() {
        if (caret == null) {
            return;
        }
        android.animation.ObjectAnimator a = android.animation.ObjectAnimator.ofFloat(caret, "alpha", 1f, 0f);
        a.setDuration(600);
        a.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        a.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        a.start();
    }

    private long cents() {
        return value().multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).longValue();
    }

    private void renderAmount() {
        if (amountView == null) {
            return;
        }
        // The entry figure speaks the same language as every other figure on the screen: Arabic
        // digits. A Latin zero beside Arabic-Indic amounts reads as a different number system.
        amountView.setText(expr.length() == 0 ? Fmt.money(0) : Fmt.money(cents()));
        MoneyColor.set(amountView, R.color.ink_text);
    }

    private void renderType() {
        if (chipsBox == null) {
            return;
        }
        boolean isTransfer = transfer;
        boolean isIn = !isTransfer && "in".equals(direction);
        if (pillsRow != null) {
            pillsRow.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
        }
        descBox.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
        chipsBox.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
        priorityRow.setVisibility(isTransfer || isIn ? View.GONE : View.VISIBLE);
        splitCard.setVisibility(isTransfer ? View.GONE : View.VISIBLE);
        if (splitAction != null) splitAction.setVisibility(isIn ? View.INVISIBLE : View.VISIBLE);
        paintBillSplit();
        transferBody.setVisibility(isTransfer ? View.VISIBLE : View.GONE);
        if (noteRowHolder != null) {
            noteRowHolder.setVisibility(isTransfer ? View.VISIBLE : View.GONE);
        }
        if (amountView != null) MoneyColor.set(amountView, R.color.ink_text);
        paintTab(tabExpense, !isTransfer && !isIn);
        paintTab(tabIncome, isIn);
        paintTab(tabTransfer, isTransfer);
        buildChips();
        renderPriority();
    }

    /** The three tabs at the top: the active one is the raised pill. */
    private void paintTab(TextView t, boolean on) {
        if (t == null) {
            return;
        }
        t.setBackgroundResource(on ? R.drawable.bg_segment_on : R.drawable.bg_segment);
        t.setTextColor(getResources().getColor(on ? R.color.accent : R.color.muted));
    }

    private void renderPriority() {
        if (priorityCore == null) {
            return;
        }
        paintPill(priorityCore, "must".equals(tag));
        paintPill(priorityExtra, "want".equals(tag));
    }

    private void paintPill(TextView t, boolean on) {
        t.setBackgroundResource(on ? R.drawable.bg_pill_on : R.drawable.bg_pill);
        t.setTextColor(getResources().getColor(on ? R.color.on_accent : R.color.ink_text));
        t.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0);
    }

    private void paint(TextView t, boolean on) {
        t.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
        t.setTextColor(getResources().getColor(on ? R.color.ink_bg : R.color.muted));
    }

    /** Expense and income keep their own categories; the tiles follow the type. */
    private void reloadCats() {
        cats = db.categories("in".equals(direction) ? "income" : "expense");
        boolean keep = false;
        for (Cat c : cats) {
            if (c.name != null && c.name.equals(category)) {
                keep = true;
            }
        }
        if (!keep) {
            category = cats.isEmpty() ? "" : cats.get(0).name;
        }
        renderType();
    }

    private void buildTiles() {
        grid.removeAllViews();
        int total = cats.size() + 1;
        // Fixed quarters, so a short last row sits in the middle instead of stretching wide.
        int tileW = (getResources().getDisplayMetrics().widthPixels - dp(32)) / 4;
        LinearLayout row = null;
        for (int i = 0; i < total; i++) {
            if (i % 4 == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER);
                row.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));
                grid.addView(row);
            }
            View t = i < cats.size() ? tile(cats.get(i)) : plusTile();
            row.addView(t, new LinearLayout.LayoutParams(tileW, WRAP));
        }
    }

    /** Adding a category is one tap from where the categories are chosen. */
    private LinearLayout plusTile() {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(7), 0, dp(7));
        TextView glyph = tv("+", 26, R.color.accent, true);
        glyph.setGravity(Gravity.CENTER);
        glyph.setBackgroundResource(R.drawable.bg_tile);
        t.addView(glyph, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView label = tv(getString(R.string.entry_new_category), 12, R.color.muted, false);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(6);
        label.setLayoutParams(lp);
        t.addView(label);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(AddActivity.this, CategoryActivity.class));
            }
        });
        return t;
    }

    private void pickAccount(final boolean from) {
        final List<Account> list = db.moneyAccounts();
        if (list.isEmpty()) {
            toast(getString(R.string.entry_transfer_needs));
            return;
        }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            names[i] = list.get(i).name;
        }
        Ui.choose(this, getString(R.string.ov_pick_accounts), null,
                java.util.Arrays.asList(names), -1, new Ui.Picker() {
                    @Override
                    public void pick(int which) {
                        Account a = list.get(which);
                        if (from) {
                            fromAcc = a;
                            fromChip.setText(a.name);
                            if (fromBalance != null) {
                                fromBalance.setText(Fmt.money(a.balanceCents) + " " + getString(R.string.egp));
                            }
                            if (accountChip != null) {
                                accountChip.setText(a.name);
                            }
                        } else {
                            toAcc = a;
                            toChip.setText(a.name);
                        }
                    }
                });
    }

    private LinearLayout tile(final Cat c) {
        LinearLayout t = new LinearLayout(this);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER);
        t.setTag(c.name);
        t.setPadding(0, dp(5), 0, dp(5));
        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Icons.tinted(this, c.name, c.color, 24));
        icon.setBackgroundResource(R.drawable.bg_tile);
        icon.setPadding(dp(11), dp(11), dp(11), dp(11));
        t.addView(icon, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView label = tv(c.name, 11, R.color.ink_text, false);
        label.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(6);
        label.setLayoutParams(lp);
        t.addView(label);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                category = c.name;
                transfer = false;
                renderType();
            }
        });
        return t;
    }

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(when);
        DatePickerDialog d = new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            @Override
            public void onDateSet(DatePicker view, int year, int month, int day) {
                Calendar pick = Calendar.getInstance();
                pick.set(year, month, day, 12, 0, 0);
                when = pick.getTimeInMillis();
                Calendar today = Calendar.getInstance();
                boolean isToday = pick.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                        && pick.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR);
                String label = dayFmt.format(pick.getTime());
                if (dateChip != null) {
                    dateChip.setText(label);
                }
                if (dateChip2 != null) {
                    dateChip2.setText(label);
                }
            }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
        d.show();
    }

    private void save() {
        long cents = cents();
        if (cents <= 0) {
            toast(getString(R.string.bad_amount));
            backToAmount();
            return;
        }
        if (transfer) {
            if (fromAcc == null || toAcc == null || fromAcc.id == toAcc.id) {
                toast(getString(R.string.entry_transfer_needs));
                return;
            }
            String feeText = transferFee.getText().toString().trim();
            String normalizedFee = Fmt.latin(feeText).replace('٫', '.').replace(',', '.');
            long fee = feeText.isEmpty() ? 0 : normalizedFee.matches("[0-9]+(?:\\.[0-9]{1,2})?")
                    ? Fmt.parseCents(normalizedFee) : -1;
            if (fee < 0) {
                transferFee.setError("اكتب رسوم صحيحة أو سيبها صفر");
                return;
            }
            try {
                db.recordManualTransfer(fromAcc.id, toAcc.id, cents, fee, when,
                        getString(R.string.cat_transfer_name), transferNote, method);
            } catch (RuntimeException error) {
                toast("التحويل ما اتحفظش");
                return;
            }
            if ((getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
                    && getIntent().getBooleanExtra("fee_preview", false)) {
                startActivity(new android.content.Intent(this, TransactionsActivity.class)
                        .putExtra(TransactionsActivity.EXTRA_SINCE, when));
            }
            Toast.makeText(this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        Expense e = new Expense();
        e.amountCents = cents;
        e.category = transfer ? getString(R.string.cat_transfer_name) : category;
        e.method = method;
        e.note = noteInput.getText().toString().trim();
        e.createdAt = when;
        e.source = "manual";
        e.direction = transfer ? "out" : direction;
        e.isTransfer = transfer;
        e.accountMask = fromAcc == null ? "" : fromAcc.mask;
        e.accountId = fromAcc == null ? 0 : fromAcc.id;
        e.tag = "out".equals(e.direction) ? tag : "";
        boolean split = "out".equals(e.direction) && !billParts.isEmpty();
        if (split && splitSum(billParts) != cents) {
            toast("المبلغ اتغيّر. عدّل التقسيم عشان يساوي إجمالي الفاتورة");
            return;
        }
        if (split && repeat) {
            toast("التقسيم مش متاح للمصاريف المتكررة. شيل التكرار أو امسح التقسيم");
            return;
        }
        try {
            if (split) db.insertSplitExpense(e, billParts);
            else if (db.insertExpense(e) <= 0) throw new android.database.SQLException();
        } catch (RuntimeException error) {
            toast("الحركة ما اتحفظتش");
            return;
        }
        if (repeat) {
            Recurring r = new Recurring();
            r.name = e.note.length() > 0 ? e.note : e.category;
            r.amountCents = cents;
            r.direction = e.direction;
            r.category = e.category;
            r.method = e.method;
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(when);
            r.day = c.get(Calendar.DAY_OF_MONTH);
            db.insertRecurring(r);
        }
        Toast.makeText(this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
        finish();
    }

    /** One tap sets how the money felt: a tag, not a budget. Tapping it again clears it. */
    private TextView tagChip(String text, int id, final String value) {
        final TextView t = chipView(text, id);
        t.setTag(value);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tag = value.equals(tag) ? "" : value;
                paintTags();
            }
        });
        return t;
    }

    private void paintTags() {
        TextView[] all = {tagMust, tagNeed, tagWant};
        for (int i = 0; i < all.length; i++) {
            if (all[i] == null) {
                continue;
            }
            boolean on = all[i].getTag().toString().equals(tag);
            all[i].setBackgroundResource(on ? R.drawable.bg_pill : R.drawable.bg_chip);
            all[i].setTextColor(getResources().getColor(on ? R.color.accent : R.color.muted));
        }
    }

    private TextView chipView(String text, int id) {
        TextView t = tv(text, 12, R.color.muted, false);
        t.setId(id);
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setPadding(dp(14), dp(8), dp(14), dp(8));
        return t;
    }

    private TextView typeChip(String text, int id) {
        TextView t = tv(text, 13, R.color.muted, false);
        t.setId(id);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setPadding(0, dp(10), 0, dp(10));
        return t;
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

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
