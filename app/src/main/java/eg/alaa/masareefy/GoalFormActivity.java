package eg.alaa.masareefy;

import android.app.Activity;
import android.app.DatePickerDialog;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.List;

/**
 * هدف ادخار: name, what it needs, what is already saved, an optional deadline that decides whether
 * the projection is by his own saving rate or by the money needed each month, then icon and colour
 * and the optional automatic contribution.
 */
public class GoalFormActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private static final String[] ICONS = {"ic_travel", "ic_gift", "ic_shopping", "ic_home",
            "ic_education", "ic_other"};
    private static final int[] COLORS = {0xFF43D68B, 0xFF4E8FE0, 0xFF9B7BE8, 0xFFF2994A,
            0xFF2FBF71, 0xFFF4C21B};
    private static final String[] CYCLES = {"شهر", "أسبوع", "يوم"};

    private ExpenseDb db;
    private EditText nameIn;
    private EditText targetIn;
    private EditText savedIn;
    private EditText autoIn;
    private TextView dateRow;
    private TextView projection;
    private TextView autoNote;
    private LinearLayout autoBox;
    private LinearLayout accountRow;
    private Switch autoSwitch;

    private long targetDate;
    private String icon = ICONS[0];
    private int color = COLORS[0];
    private String cycle = CYCLES[0];
    private long accountId;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new ExpenseDb(this);
        Fonts.load(this);
        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        TextView title = tv(getString(R.string.goal_form_title), 22, R.color.ink_text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        root.addView(fieldLabel(getString(R.string.goal_name_label)));
        nameIn = moneyFreeInput(getString(R.string.goal_name_hint));
        nameIn.setId(R.id.goal_name_input);
        root.addView(nameIn, block());

        LinearLayout pair = new LinearLayout(this);
        pair.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams pairLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        pairLp.topMargin = dp(12);
        pair.setLayoutParams(pairLp);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(fieldLabel(getString(R.string.goal_target_label)));
        targetIn = amountInput();
        targetIn.setId(R.id.goal_target_input);
        left.addView(targetIn);
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        rlp.rightMargin = dp(8);
        right.setLayoutParams(rlp);
        right.addView(fieldLabel(getString(R.string.goal_saved_label)));
        savedIn = amountInput();
        savedIn.setId(R.id.goal_saved_input);
        right.addView(savedIn);
        left.setLayoutParams(new LinearLayout.LayoutParams(0, WRAP, 1f));
        pair.addView(left);
        pair.addView(right);
        root.addView(pair);

        dateRow = tv(getString(R.string.goal_deadline_optional), 14, R.color.muted, true);
        dateRow.setGravity(Gravity.CENTER);
        dateRow.setBackgroundResource(R.drawable.bg_input);
        dateRow.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(MATCH, WRAP);
        dlp.topMargin = dp(12);
        dateRow.setLayoutParams(dlp);
        dateRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickDate();
            }
        });
        root.addView(dateRow);

        projection = tv("", 12, R.color.muted, false);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(MATCH, WRAP);
        plp.topMargin = dp(8);
        projection.setLayoutParams(plp);
        root.addView(projection);
        updateProjection();
        targetIn.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                updateProjection();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        root.addView(fieldLabel(getString(R.string.goal_icon_color)));
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < ICONS.length; i++) {
            final String key = ICONS[i];
            ImageView iv = new ImageView(this);
            int res = getResources().getIdentifier(key, "drawable", getPackageName());
            if (res != 0) {
                iv.setImageResource(res);
            }
            iv.setPadding(dp(10), dp(10), dp(10), dp(10));
            iv.setBackgroundResource(R.drawable.bg_chip);
            iv.setTag(key);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(46), dp(46));
            ilp.leftMargin = dp(4);
            ilp.rightMargin = dp(4);
            iv.setLayoutParams(ilp);
            iv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    icon = key;
                    repaintIcons((LinearLayout) v.getParent());
                }
            });
            icons.addView(iv);
        }
        root.addView(icons, block());

        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < COLORS.length; i++) {
            final int c = COLORS[i];
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(c);
            dot.setBackground(g);
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(dp(28), dp(28));
            dl.leftMargin = dp(6);
            dl.rightMargin = dp(6);
            dl.topMargin = dp(8);
            dot.setLayoutParams(dl);
            dot.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    color = c;
                    repaintColors((LinearLayout) v.getParent());
                }
            });
            colors.addView(dot);
        }
        root.addView(colors, block());

        LinearLayout autoHead = new LinearLayout(this);
        autoHead.setOrientation(LinearLayout.HORIZONTAL);
        autoHead.setGravity(Gravity.CENTER_VERTICAL);
        autoHead.setBackgroundResource(R.drawable.bg_card);
        autoHead.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams ahp = new LinearLayout.LayoutParams(MATCH, WRAP);
        ahp.topMargin = dp(14);
        autoHead.setLayoutParams(ahp);
        autoHead.addView(tv(getString(R.string.goal_auto_title), 15, R.color.ink_text, true),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        autoSwitch = new Switch(this);
        autoHead.addView(autoSwitch);
        root.addView(autoHead);

        autoBox = new LinearLayout(this);
        autoBox.setOrientation(LinearLayout.VERTICAL);
        autoBox.setVisibility(View.GONE);
        LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(MATCH, WRAP);
        abp.topMargin = dp(10);
        autoBox.setLayoutParams(abp);
        autoIn = amountInput();
        autoIn.setHint(R.string.goal_auto_amount_hint);
        autoBox.addView(autoIn);
        LinearLayout segs = new LinearLayout(this);
        segs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams sgp = new LinearLayout.LayoutParams(MATCH, WRAP);
        sgp.topMargin = dp(8);
        segs.setLayoutParams(sgp);
        for (int i = 0; i < CYCLES.length; i++) {
            final String cy = CYCLES[i];
            TextView seg = tv(cy, 13, R.color.muted, true);
            seg.setGravity(Gravity.CENTER);
            seg.setBackgroundResource(R.drawable.bg_chip);
            seg.setPadding(0, dp(8), 0, dp(8));
            seg.setTag(cy);
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            sp.leftMargin = dp(3);
            sp.rightMargin = dp(3);
            seg.setLayoutParams(sp);
            seg.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cycle = cy;
                    repaintSegments((LinearLayout) v.getParent());
                }
            });
            segs.addView(seg);
        }
        autoBox.addView(segs);
        accountRow = new LinearLayout(this);
        accountRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams arp = new LinearLayout.LayoutParams(MATCH, WRAP);
        arp.topMargin = dp(8);
        accountRow.setLayoutParams(arp);
        autoBox.addView(accountRow);
        autoNote = tv(getString(R.string.goal_auto_note_none), 12, R.color.muted, false);
        LinearLayout.LayoutParams anp = new LinearLayout.LayoutParams(MATCH, WRAP);
        anp.topMargin = dp(6);
        autoNote.setLayoutParams(anp);
        autoBox.addView(autoNote);
        root.addView(autoBox);

        autoSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                autoBox.setVisibility(on ? View.VISIBLE : View.GONE);
            }
        });

        TextView save = tv(getString(R.string.save), 16, R.color.ink_bg, true);
        save.setGravity(Gravity.CENTER);
        save.setBackgroundResource(R.drawable.bg_button);
        save.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(MATCH, WRAP);
        svp.topMargin = dp(18);
        save.setLayoutParams(svp);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                submit();
            }
        });
        root.addView(save);

        setContentView(scroller);
        repaintIcons(icons);
        repaintColors(colors);
        repaintSegments(segs);
        buildAccountChips();
        Fonts.apply(scroller);
    }

    private void submit() {
        String name = nameIn.getText().toString().trim();
        if (name.length() == 0) {
            Toast.makeText(this, R.string.goal_name_required, Toast.LENGTH_SHORT).show();
            return;
        }
        long target = Fmt.parseCents(targetIn.getText().toString());
        if (target <= 0) {
            Toast.makeText(this, R.string.amount_invalid, Toast.LENGTH_SHORT).show();
            return;
        }
        long saved = Fmt.parseCents(savedIn.getText().toString());
        if (saved < 0) {
            saved = 0;
        }
        Goal g = new Goal();
        g.name = name;
        g.targetCents = target;
        g.savedCents = saved;
        g.targetDate = targetDate;
        g.icon = icon;
        g.color = color;
        if (autoSwitch.isChecked()) {
            // An automatic transfer with no amount, or with no account to take it from, would be
            // saved and then quietly do nothing every month. Say so here instead.
            long auto = Fmt.parseCents(autoIn.getText().toString());
            if (auto <= 0) {
                Toast.makeText(this, R.string.goal_auto_need_amount, Toast.LENGTH_SHORT).show();
                return;
            }
            if (accountId == 0) {
                Toast.makeText(this, R.string.goal_auto_need_account, Toast.LENGTH_SHORT).show();
                return;
            }
            g.autoCents = auto;
            g.autoCycle = cycle;
            g.accountId = accountId;
        }
        db.insertGoal(g);
        Toast.makeText(this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
        finish();
    }

    private void pickDate() {
        Calendar c = Calendar.getInstance();
        if (targetDate > 0) {
            c.setTimeInMillis(targetDate);
        }
        new DatePickerDialog(this, new DatePickerDialog.OnDateSetListener() {
            @Override
            public void onDateSet(DatePicker view, int year, int month, int day) {
                Calendar d = Calendar.getInstance();
                d.set(year, month, day);
                Plans.zeroTime(d);
                targetDate = d.getTimeInMillis();
                dateRow.setText(String.format("%04d-%02d-%02d", year, month + 1, day));
                dateRow.setTextColor(getResources().getColor(R.color.ink_text));
                updateProjection();
            }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
    }

    /**
     * A goal never sits there with no projection: without a deadline it is his own saving rate,
     * with one it is the money he needs each month.
     */
    private void updateProjection() {
        if (projection == null) {
            return;
        }
        long target = Fmt.parseCents(targetIn == null ? "" : targetIn.getText().toString());
        if (target <= 0) {
            projection.setText(getString(R.string.goal_projection_empty));
            return;
        }
        long saved = Fmt.parseCents(savedIn == null ? "" : savedIn.getText().toString());
        if (saved < 0) {
            saved = 0;
        }
        long remaining = target - saved;
        if (remaining <= 0) {
            projection.setText(getString(R.string.goal_projection_done));
            return;
        }
        if (targetDate <= 0) {
            long rate = db.monthlySavingRate();
            if (rate <= 0) {
                projection.setText(getString(R.string.goal_projection_no_rate,
                        Fmt.money(remaining)));
            } else {
                long months = (remaining + rate - 1) / rate;
                projection.setText(getString(R.string.goal_projection_rate,
                        Fmt.money(remaining), Fmt.digits(String.valueOf(months))));
            }
            return;
        }
        long months = monthsUntil(targetDate);
        if (months < 1) {
            months = 1;
        }
        long perMonth = (remaining + months - 1) / months;
        projection.setText(getString(R.string.goal_projection_deadline,
                Fmt.money(perMonth), Long.valueOf(months)));
    }

    private long monthsUntil(long when) {
        Calendar now = Calendar.getInstance();
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(when);
        long months = (then.get(Calendar.YEAR) - now.get(Calendar.YEAR)) * 12L
                + (then.get(Calendar.MONTH) - now.get(Calendar.MONTH));
        if (then.get(Calendar.DAY_OF_MONTH) < now.get(Calendar.DAY_OF_MONTH)) {
            months--;
        }
        return months;
    }

    private void buildAccountChips() {
        accountRow.removeAllViews();
        List<String[]> accounts = db.accounts();
        if (accounts.isEmpty()) {
            accountId = 0;
            TextView add = tv(getString(R.string.goal_add_account), 13, R.color.accent, true);
            add.setBackgroundResource(R.drawable.bg_chip);
            add.setPadding(dp(12), dp(6), dp(12), dp(6));
            add.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    askAccount();
                }
            });
            accountRow.addView(add);
            return;
        }
        for (final String[] a : accounts) {
            final long id = Long.parseLong(a[0]);
            TextView chip = tv(a[1], 13, R.color.muted, true);
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    accountId = accountId == id ? 0 : id;
                    for (int i = 0; i < accountRow.getChildCount(); i++) {
                        TextView c = (TextView) accountRow.getChildAt(i);
                        c.setBackgroundResource(R.drawable.bg_chip);
                        c.setTextColor(getResources().getColor(R.color.muted));
                    }
                    if (accountId != 0) {
                        chip.setBackgroundResource(R.drawable.bg_button);
                        chip.setTextColor(getResources().getColor(R.color.ink_bg));
                        autoNote.setText(getString(R.string.goal_auto_note_account, a[1]));
                    } else {
                        autoNote.setText(getString(R.string.goal_auto_note_none));
                    }
                }
            });
            accountRow.addView(chip);
        }
    }

    private void askAccount() {
        final EditText in = moneyFreeInput(getString(R.string.goal_account_hint));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        box.addView(in, new LinearLayout.LayoutParams(MATCH, WRAP));
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.goal_add_account);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String name = in.getText().toString().trim();
                if (name.length() == 0) {
                    return;
                }
                db.insertAccount(name);
                buildAccountChips();
            }
        });
        b.show();
    }

    private void repaintIcons(LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            boolean on = icon.equals(v.getTag());
            v.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
        }
    }

    private void repaintColors(LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View v = row.getChildAt(i);
            v.setAlpha(COLORS[i] == color ? 1f : 0.45f);
        }
    }

    private void repaintSegments(LinearLayout row) {
        for (int i = 0; i < row.getChildCount(); i++) {
            TextView v = (TextView) row.getChildAt(i);
            boolean on = cycle.equals(v.getTag());
            v.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
            v.setTextColor(getResources().getColor(on ? R.color.ink_bg : R.color.muted));
        }
    }

    private TextView fieldLabel(String text) {
        TextView t = tv(text, 13, R.color.muted, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(14);
        lp.bottomMargin = dp(6);
        t.setLayoutParams(lp);
        return t;
    }

    private EditText amountInput() {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        in.setHint("0");
        in.setBackgroundResource(R.drawable.bg_input);
        in.setPadding(dp(14), dp(12), dp(14), dp(12));
        in.setTextColor(getResources().getColor(R.color.ink_text));
        in.setHintTextColor(getResources().getColor(R.color.muted));
        in.setGravity(Gravity.CENTER);
        return in;
    }

    private EditText moneyFreeInput(String hint) {
        EditText in = new EditText(this);
        in.setInputType(InputType.TYPE_CLASS_TEXT);
        in.setHint(hint);
        in.setBackgroundResource(R.drawable.bg_input);
        in.setPadding(dp(14), dp(12), dp(14), dp(12));
        in.setTextColor(getResources().getColor(R.color.ink_text));
        in.setHintTextColor(getResources().getColor(R.color.muted));
        return in;
    }

    private LinearLayout.LayoutParams block() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(8);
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
