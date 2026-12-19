package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Step two: the details. Same field set for a subscription and for an installment. */
public class PlanFormActivity extends Activity {

    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_NAME = "name";
    public static final String EXTRA_ABBR = "abbr";
    public static final String EXTRA_CATEGORY = "category";
    public static final String EXTRA_CARD_ID = "card_id";

    public static final String MODE_SUB = "subscription";
    public static final String MODE_INST = "installment";
    public static final String MODE_INCOME = "income";

    private ExpenseDb db;
    private String mode = MODE_SUB;
    private String planName = "";
    private String abbr = "";
    private String category = "";
    private String account = "كاش";
    private long cardId;
    private String cycle = Plans.MONTHLY;
    private int chargeDay = 1;
    private int remindDays = 3;
    private boolean remindOn = true;
    private boolean autoRecord = true;
    private final Calendar startAt = Calendar.getInstance();
    private final SimpleDateFormat dayFmt = Fmt.arDate("d/M/yyyy");

    private LinearLayout cycleRow;
    private LinearLayout remindRow;
    private TextView startLabel;
    private TextView paydayValue;
    private TextView paydayNote;
    private TextView paydayDates;
    private Switch boundarySwitch;
    private TextView dayLabel;
    private TextView catLabel;
    private TextView accountLabel;
    private TextView preview;
    private Switch remindSwitch;
    private Switch autoSwitch;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_plan_form);
        Fonts.load(this);
        db = new ExpenseDb(this);

        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) {
            mode = MODE_SUB;
        }
        planName = nz(getIntent().getStringExtra(EXTRA_NAME));
        abbr = nz(getIntent().getStringExtra(EXTRA_ABBR));
        category = nz(getIntent().getStringExtra(EXTRA_CATEGORY));
        cardId = getIntent().getLongExtra(EXTRA_CARD_ID, 0L);
        if (mode.equals(MODE_INST)) {
            category = category.length() == 0 ? getString(R.string.installment_category) : category;
            Card c = cardId > 0 ? db.card(cardId) : null;
            account = c == null ? "" : c.name;
        }

        Plans.zeroTime(startAt);
        chargeDay = startAt.get(Calendar.DAY_OF_MONTH);

        ((TextView) findViewById(R.id.form_title)).setText(mode.equals(MODE_INST)
                ? R.string.add_installment
                : (mode.equals(MODE_INCOME) ? R.string.income_new : R.string.new_subscription));
        // The badge is the plan's own mark: the category's icon, the way a bank row carries its
        // logo. One letter there read as the digit 1, so no letter at all.
        TextView badgeView = (TextView) findViewById(R.id.sel_abbr);
        int badgeIcon = Icons.resFor(this, category.length() > 0 ? category : planName);
        if (mode.equals(MODE_INST)) {
            // «أقساط» has no icon of its own, so the lookup fell back to the "other" glyph: three
            // dots in an orange circle, which reads as a picture that failed to load. The mark
            // that belongs here is the card the installments go on, so the badge carries the
            // card's own letters instead of an icon.
            badgeIcon = 0;
            abbr = cardMark();
        }
        if (badgeIcon != 0) {
            android.graphics.drawable.Drawable d = getResources().getDrawable(badgeIcon);
            int size = Math.round(22 * getResources().getDisplayMetrics().density);
            d.setBounds(0, 0, size, size);
            // A solid badge with the glyph knocked out in white: at this size a thin outline on a
            // beige card reads as an image that failed to load.
            d.setColorFilter(getResources().getColor(R.color.on_accent),
                    android.graphics.PorterDuff.Mode.SRC_IN);
            badgeView.setBackgroundResource(R.drawable.bg_button);
            badgeView.setText("");
            badgeView.setCompoundDrawablesRelative(null, null, d, null);
            badgeView.setCompoundDrawablePadding(0);
        } else if (abbr.length() > 0) {
            badgeView.setText(abbr);
        } else {
            // No icon and no abbreviation used to leave a "…" in the badge, which reads as an image
            // that failed to load. The badge keeps its circle and says nothing instead.
            badgeView.setText("");
        }

        // Each mode names itself: a دخل screen does not talk about an اشتراك.
        TextView nameLabel = (TextView) findViewById(R.id.label_name);
        TextView amountLabel = (TextView) findViewById(R.id.label_amount);
        if (nameLabel != null && amountLabel != null) {
            if (mode.equals(MODE_INCOME)) {
                nameLabel.setText(R.string.plan_name_income);
                amountLabel.setText(R.string.amount_income);
            } else if (mode.equals(MODE_INST)) {
                nameLabel.setText(R.string.plan_name_installment);
                amountLabel.setText(R.string.amount_installment);
            } else {
                nameLabel.setText(R.string.plan_name_sub);
                amountLabel.setText(R.string.amount_sub);
            }
        }
        String rowName = planName;
        if (mode.equals(MODE_INST)) {
            Card rowCard = cardId > 0 ? db.card(cardId) : null;
            rowName = rowCard == null ? "" : rowCard.name;
        }
        ((TextView) findViewById(R.id.sel_name)).setText(rowName);
        findViewById(R.id.group_amount).setVisibility(mode.equals(MODE_INST) ? View.GONE : View.VISIBLE);
        findViewById(R.id.group_total).setVisibility(mode.equals(MODE_INST) ? View.VISIBLE : View.GONE);
        findViewById(R.id.btn_change).setVisibility(
                mode.equals(MODE_INST) || mode.equals(MODE_INCOME) ? View.GONE : View.VISIBLE);
        findViewById(R.id.btn_change).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btn_form_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        cycleRow = (LinearLayout) findViewById(R.id.cycle_row);
        remindRow = (LinearLayout) findViewById(R.id.remind_row);
        paydayValue = (TextView) findViewById(R.id.payday_value);
        paydayNote = (TextView) findViewById(R.id.payday_note);
        paydayDates = (TextView) findViewById(R.id.payday_dates);
        if (paydayValue != null) {
            paydayValue.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showPaydayOverride();
                }
            });
        }
        boundarySwitch = (Switch) findViewById(R.id.boundary_switch);
        if (boundarySwitch != null) {
            boundarySwitch.setChecked(Payday.monthFromPayday(db));
            boundarySwitch.setOnCheckedChangeListener(
                    new android.widget.CompoundButton.OnCheckedChangeListener() {
                        @Override
                        public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                            Payday.setMonthFromPayday(db, on);
                            refreshLabels();
                        }
                    });
        }
        catLabel = (TextView) findViewById(R.id.btn_category);
        accountLabel = (TextView) findViewById(R.id.btn_account);
        preview = (TextView) findViewById(R.id.form_preview);
        remindSwitch = (Switch) findViewById(R.id.remind_switch);
        autoSwitch = (Switch) findViewById(R.id.auto_switch);

        ((EditText) findViewById(R.id.plan_name_input)).setText(planName);
        buildCycles();
        buildReminds();
        refreshLabels();

        catLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickCategory();
            }
        });
        accountLabel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickAccount();
            }
        });
        remindSwitch.setChecked(true);
        remindSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                remindOn = on;
                remindRow.setVisibility(on ? View.VISIBLE : View.GONE);
            }
        });
        autoSwitch.setChecked(true);
        autoSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                autoRecord = on;
            }
        });
        findViewById(R.id.btn_save_form).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });

        TextWatcher watcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                refreshPreview();
            }
        };
        ((EditText) findViewById(R.id.sub_amount_input)).addTextChangedListener(watcher);
        ((EditText) findViewById(R.id.inst_total_input)).addTextChangedListener(watcher);
        ((EditText) findViewById(R.id.inst_count_input)).addTextChangedListener(watcher);

        Fonts.markBold((TextView) findViewById(R.id.form_title));
        Fonts.markBold((TextView) findViewById(R.id.sel_name));
        Fonts.markBold((TextView) findViewById(R.id.sel_abbr));
        Fonts.markBold((TextView) findViewById(R.id.btn_save_form));
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private void refreshLabels() {
        // An installment with no number of payments is not a thing he can save: start the field at
        // a real number instead of zero, and he can change it.
        EditText countField = (EditText) findViewById(R.id.inst_count_input);
        String countNow = countField.getText().toString().trim();
        if (countNow.length() == 0 || "0".equals(countNow)) {
            countField.setText("12");
        }
        renderPayday();
        catLabel.setText(category.length() == 0 ? getString(R.string.pick_category) : category);
        accountLabel.setText(account.length() == 0 ? getString(R.string.pick_account) : account);
        refreshPreview();
    }

    /** The Latin letters of a card's name, at most three: CIB for "فيزا CIB". */
    private String cardMark() {
        Card c = cardId > 0 ? db.card(cardId) : null;
        if (c == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < c.name.length() && sb.length() < 3; i++) {
            char ch = c.name.charAt(i);
            if (ch >= 'A' && ch <= 'Z') {
                sb.append(ch);
            } else if (ch >= 'a' && ch <= 'z') {
                sb.append(Character.toUpperCase(ch));
            }
        }
        return sb.toString();
    }

    private void refreshPreview() {
        long total = Fmt.parseCents(((EditText) findViewById(R.id.inst_total_input)).getText().toString());
        String countRaw = ((EditText) findViewById(R.id.inst_count_input)).getText().toString().trim();
        int count = 0;
        try {
            count = Integer.parseInt(countRaw);
        } catch (Exception ignored) {
        }
        if (mode.equals(MODE_INST)) {
            if (total > 0 && count > 0) {
                preview.setText(getString(R.string.installment_preview,
                        Fmt.money(Math.round(total / (double) count))));
            } else {
                preview.setText("");
            }
        } else {
            long amount = Fmt.parseCents(((EditText) findViewById(R.id.sub_amount_input)).getText().toString());
            if (amount > 0) {
                preview.setText(getString(R.string.subs_preview,
                        Plans.label(cycle), Fmt.money(amount)));
            } else {
                preview.setText("");
            }
        }
    }

    /**
     * Lays chips out three to a row inside the card. Seven cycles never fitted one row, and a
     * sideways scroller cut the last chip off at the card's edge.
     */
    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void fillChipRows(LinearLayout container, java.util.List<TextView> chips) {
        container.removeAllViews();
        final int perRow = 3;
        int gap = dp(6);
        int side = dp(3);
        for (int i = 0; i < chips.size(); i += perRow) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp =
                    new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) {
                rlp.topMargin = gap;
            }
            container.addView(row, rlp);
            int end = Math.min(i + perRow, chips.size());
            boolean full = (end - i) == perRow;
            for (int j = i; j < end; j++) {
                LinearLayout.LayoutParams lp = full
                        ? new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        : new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT);
                lp.setMargins(side, 0, side, 0);
                row.addView(chips.get(j), lp);
            }
        }
    }

    private void buildCycles() {
        java.util.List<TextView> chips = new ArrayList<TextView>();
        for (int i = 0; i < Plans.CYCLES.length; i++) {
            final String c = Plans.CYCLES[i];
            TextView tv = chip(Plans.label(c), c.equals(cycle));
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cycle = c;
                    buildCycles();
                    refreshPreview();
                }
            });
            chips.add(tv);
        }
        fillChipRows(cycleRow, chips);
    }

    private void buildReminds() {
        java.util.List<TextView> chips = new ArrayList<TextView>();
        int[] options = {1, 2, 3, 7};
        for (int i = 0; i < options.length; i++) {
            final int d = options[i];
            TextView tv = chip(Plans.remindLabel(this, d), remindDays == d);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    remindDays = d;
                    buildReminds();
                }
            });
            chips.add(tv);
        }
        TextView other = chip(getString(R.string.remind_other), remindDays != 1 && remindDays != 2
                && remindDays != 3 && remindDays != 7);
        other.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final EditText input = new EditText(PlanFormActivity.this);
                input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
                input.setTextColor(0xFF2A211B);
                final AlertDialog dlg = new Dialogs.ThemedBuilder(PlanFormActivity.this)
                        .setTitle(R.string.remind_other)
                        .setView(input)
                        .setPositiveButton(R.string.save, null)
                        .setNegativeButton(R.string.cancel, null)
                        .create();
                dlg.setOnShowListener(new DialogInterface.OnShowListener() {
                    @Override
                    public void onShow(DialogInterface d) {
                        Dialogs.style(dlg, false);
                        dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                try {
                                    int v2 = Integer.parseInt(input.getText().toString().trim());
                                    if (v2 >= 0 && v2 <= 60) {
                                        remindDays = v2;
                                        buildReminds();
                                        dlg.dismiss();
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        });
                    }
                });
                dlg.show();
            }
        });
        chips.add(other);
        fillChipRows(remindRow, chips);
    }

    private TextView chip(String label, boolean on) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        int ph = Math.round(14 * getResources().getDisplayMetrics().density);
        int pv = Math.round(8 * getResources().getDisplayMetrics().density);
        tv.setPadding(ph, pv, ph, pv);
        tv.setTextColor(on ? 0xFF1F8A4C : 0xFF8A7A6B);
        GradientDrawable bg = new GradientDrawable();
        int r = Math.round(18 * getResources().getDisplayMetrics().density);
        bg.setCornerRadius(r);
        bg.setColor(on ? 0xFFDCF0E4 : 0xFFFFF6EC);
        bg.setStroke(1, on ? 0xFF1F8A4C : 0xFFEADFD2);
        tv.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, Math.round(8 * getResources().getDisplayMetrics().density), 0);
        tv.setLayoutParams(lp);
        return tv;
    }

    private void pickCategory() {
        final List<Cat> cats = db.categories("expense");
        final List<String> names = new ArrayList<String>();
        for (int i = 0; i < cats.size(); i++) {
            names.add(cats.get(i).name);
        }
        Ui.choose(this, getString(R.string.category_label), null, names, -1, new Ui.Picker() {
            @Override
            public void pick(int which) {
                category = names.get(which);
                refreshLabels();
            }
        });
    }

    private void pickAccount() {
        final List<Card> cards = db.cards();
        final List<String> names = new ArrayList<String>();
        final List<Long> ids = new ArrayList<Long>();
        if (mode.equals(MODE_INST)) {
            // A plan is paid off on one card, so an installment still picks from the cards.
            for (int i = 0; i < cards.size(); i++) {
                names.add(cards.get(i).name);
                ids.add(Long.valueOf(cards.get(i).id));
            }
        } else {
            // Every account he can be charged from. This list used to come from the card table,
            // which is empty for someone who added his accounts the normal way, so the form showed
            // nothing but «كاش» while his bank accounts sat on the accounts screen.
            List<Account> accts = db.moneyAccounts();
            for (int i = 0; i < accts.size(); i++) {
                Account a = accts.get(i);
                names.add(a.name);
                ids.add(Long.valueOf(cardOf(cards, a.id)));
            }
            if (names.isEmpty()) {
                names.add("كاش");
                ids.add(Long.valueOf(0));
            }
        }
        if (names.isEmpty()) {
            toast(getString(R.string.need_card_first));
            return;
        }
        Ui.choose(this, getString(R.string.account_label), null, names, -1, new Ui.Picker() {
            @Override
            public void pick(int which) {
                account = names.get(which);
                cardId = ids.get(which).longValue();
                refreshLabels();
            }
        });
    }

    /** The card that draws on this account, or 0 when the account has no card behind it. */
    private long cardOf(List<Card> cards, long accountId) {
        for (int i = 0; i < cards.size(); i++) {
            if (cards.get(i).accountId == accountId) {
                return cards.get(i).id;
            }
        }
        return 0;
    }

    /** The next payday from today: the day the money actually lands, not a fixed day of the month. */
    private long firstDue() {
        Calendar today = Calendar.getInstance();
        java.util.Set<String> hol = Payday.holidays(db);
        Payday.Result thisMonth = Payday.of(today.get(Calendar.YEAR), today.get(Calendar.MONTH),
                Payday.BASE_DAY, hol);
        Calendar at = Calendar.getInstance();
        at.setTimeInMillis(thisMonth.atMs);
        if (at.before(today)) {
            at.add(Calendar.MONTH, 1);
            Payday.Result next = Payday.of(at.get(Calendar.YEAR), at.get(Calendar.MONTH),
                    Payday.BASE_DAY, hol);
            at.setTimeInMillis(next.atMs);
        }
        at.set(Calendar.HOUR_OF_DAY, 9);
        return at.getTimeInMillis();
    }

    /**
     * A month where the salary lands on another day: he sets the day once and every figure of that
     * month walks from it. «زي المعتاد» puts the month back on the 25th.
     */
    private void showPaydayOverride() {
        final Calendar now = Calendar.getInstance();
        final int year = now.get(Calendar.YEAR);
        final int month = now.get(Calendar.MONTH);
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        input.setHint(R.string.payday_override_hint);
        input.setText(Fmt.digits(String.valueOf(Payday.baseDayFor(db, year, month))));
        input.setSelectAllOnFocus(true);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input, new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.payday_override_title)
                .setView(box)
                .setPositiveButton(R.string.save, null)
                .setNeutralButton(R.string.payday_override_reset,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int w) {
                                Payday.setOverride(db, year, month, 0);
                                toast(getString(R.string.payday_override_saved));
                                renderPayday();
                            }
                        })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(
                        new View.OnClickListener() {
                            @Override
                            public void onClick(View v) {
                                int day = dayOf(input.getText().toString());
                                if (day == 0) {
                                    toast(getString(R.string.bad_input));
                                    return;
                                }
                                Payday.setOverride(db, year, month, day);
                                toast(getString(R.string.payday_override_saved));
                                dlg.dismiss();
                                renderPayday();
                            }
                        });
            }
        });
        dlg.show();
    }

    /** 1..31 from a box that may hold Arabic-Indic digits, or 0 when it is not a day. */
    private static int dayOf(String raw) {
        String latin = Fmt.latin(raw == null ? "" : raw).trim();
        if (latin.length() == 0) {
            return 0;
        }
        try {
            int d = Integer.parseInt(latin);
            return d >= 1 && d <= 31 ? d : 0;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** «يوم القبض»: the base day, then this month's and next month's dates so the move is visible. */
    private void renderPayday() {
        if (paydayValue == null || db == null) {
            return;
        }
        java.util.List<Payday.Result> two = Payday.thisAndNext(db, Calendar.getInstance());
        StringBuilder sb = new StringBuilder();
        java.text.SimpleDateFormat month = new java.text.SimpleDateFormat("MMMM",
                new java.util.Locale("ar", "EG"));
        java.text.SimpleDateFormat full = new java.text.SimpleDateFormat("EEEE d",
                new java.util.Locale("ar", "EG"));
        for (int i = 0; i < two.size(); i++) {
            Payday.Result r = two.get(i);
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(r.atMs);
            if (i > 0) {
                sb.append(" · ");
            }
            sb.append(getString(R.string.payday_month_fmt, month.format(c.getTime()),
                    full.format(c.getTime())));
        }
        Calendar nowCal = Calendar.getInstance();
        int nowYear = nowCal.get(Calendar.YEAR);
        int nowMonth = nowCal.get(Calendar.MONTH);
        boolean own = Payday.overridden(db, nowYear, nowMonth);
        String base = Fmt.digits(String.valueOf(Payday.baseDayFor(db, nowYear, nowMonth)));
        if (own) {
            base = base + " · " + getString(R.string.payday_override_badge);
        }
        paydayValue.setText(getString(R.string.payday_base_fmt, base));
        if (paydayDates != null) {
            paydayDates.setText(sb.toString());
        }
        if (paydayNote != null) {
            // Short sentences, one per view. The long paragraph wrapped inside this form drew its
            // second line with separated, overlapping letters, while the same string drew cleanly
            // at the same size in the same face on a plain screen. Short lines avoid the wrap that
            // the form could not draw.
            paydayNote.setText(R.string.payday_note);
            TextView noteTwo = (TextView) findViewById(R.id.payday_note_two);
            if (noteTwo != null) {
                noteTwo.setText(R.string.payday_note_two);
            }
        }
        // The plans keep the day they will actually be charged on.
        if (two.size() > 0) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(two.get(0).atMs);
            chargeDay = c.get(Calendar.DAY_OF_MONTH);
            startAt.setTimeInMillis(firstDue());
        }
    }

    private void save() {
        if (mode.equals(MODE_INCOME)) {
            long income = Fmt.parseCents(((EditText) findViewById(R.id.sub_amount_input))
                    .getText().toString());
            if (income <= 0) {
                toast(getString(R.string.bad_input));
                return;
            }
            Income r = new Income();
            r.name = planName.length() == 0 ? category : planName;
            r.type = category;
            r.amountCents = income;
            r.cycle = cycle;
            r.startAt = startAt.getTimeInMillis();
            r.chargeDay = chargeDay;
            r.category = category;
            r.account = account;
            r.remindOn = remindOn;
            r.remindDays = remindDays;
            r.note = ((EditText) findViewById(R.id.note_input)).getText().toString().trim();
            db.insertIncome(r);
            toast(getString(R.string.saved_ok));
            finish();
            return;
        }
        if (mode.equals(MODE_INST)) {
            long total = Fmt.parseCents(((EditText) findViewById(R.id.inst_total_input)).getText().toString());
            int count = 0;
            try {
                count = Integer.parseInt(((EditText) findViewById(R.id.inst_count_input))
                        .getText().toString().trim());
            } catch (Exception ignored) {
            }
            if (cardId <= 0 || total <= 0 || count <= 0) {
                toast(getString(R.string.bad_input));
                return;
            }
            Installment in = new Installment();
            in.cardId = cardId;
            in.name = planName.length() == 0 ? account : planName;
            in.totalCents = total;
            in.payments = count;
            in.firstDueAt = firstDue();
            in.remindDays = remindDays;
            in.category = category;
            in.autoRecord = autoRecord;
            in.note = ((EditText) findViewById(R.id.note_input)).getText().toString().trim();
            db.insertInstallment(in);
            InstallmentEngine.apply(this);
            toast(getString(R.string.installment_saved));
            finish();
            return;
        }
        long amount = Fmt.parseCents(((EditText) findViewById(R.id.sub_amount_input)).getText().toString());
        if (amount <= 0) {
            toast(getString(R.string.bad_input));
            return;
        }
        Subscription s = new Subscription();
        s.name = planName.length() == 0 ? account : planName;
        s.abbr = abbr.length() == 0 ? Catalogue.custom(s.name).abbr : abbr;
        s.category = category;
        s.amountCents = amount;
        s.cycle = cycle;
        s.renewalAt = firstDue();
        s.chargeDay = chargeDay;
        s.account = account;
        s.remindOn = remindOn;
        s.remindDays = remindDays;
        s.autoRecord = autoRecord;
        s.note = ((EditText) findViewById(R.id.note_input)).getText().toString().trim();
        db.insertSubscription(s);
        toast(getString(R.string.subscription_saved));
        finish();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }
}
