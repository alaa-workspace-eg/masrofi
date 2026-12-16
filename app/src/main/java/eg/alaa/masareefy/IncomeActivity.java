package eg.alaa.masareefy;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;

/** راتبك ودخلك: recurring income that feeds the expected cash flow, with a reminder before it lands. */
public class IncomeActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final String[] TYPES = {"راتب", "عمل حر", "استثمار", "هدية"};

    private ExpenseDb db;
    private LinearLayout content;
    private String type = TYPES[0];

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

        TextView title = tv(getString(R.string.income_title), 22, R.color.ink_text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);
        TextView sub = tv(getString(R.string.income_sub), 12, R.color.muted, false);
        sub.setGravity(Gravity.CENTER);
        root.addView(sub);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(MATCH, WRAP);
        cp.topMargin = dp(14);
        content.setLayoutParams(cp);
        root.addView(content);

        setContentView(scroller);
        Ui.navBar(this, "library");
        render();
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
        content.removeAllViews();
        List<Income> items = db.incomes();

        LinearLayout big = card();
        big.addView(tv(getString(R.string.income_monthly), 13, R.color.muted, false));
        TextView amount = tv(Fmt.money(db.monthlyRecurringIncome()) + " " + getString(R.string.egp),
                28, R.color.ink_text, true);
        amount.setGravity(Gravity.CENTER);
        big.addView(amount);
        content.addView(big);

        LinearLayout note = card();
        note.addView(tv(getString(R.string.income_note), 12, R.color.ink_text, false));
        content.addView(note);

        if (items.isEmpty()) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView glyph = tv("▤", 30, R.color.accent, true);
            glyph.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(0xFF0F2A3D);
            glyph.setBackground(circle);
            int size = dp(72);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(size, size);
            gp.topMargin = dp(8);
            gp.bottomMargin = dp(10);
            glyph.setLayoutParams(gp);
            empty.addView(glyph);
            TextView t = tv(getString(R.string.income_empty), 14, R.color.ink_text, false);
            t.setGravity(Gravity.CENTER);
            empty.addView(t);
            content.addView(empty);
        }
        for (final Income r : items) {
            LinearLayout row = card();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(r.name, 15, R.color.ink_text, true),
                    new LinearLayout.LayoutParams(0, WRAP, 1f));
            top.addView(tv(Fmt.money(r.amountCents) + " " + getString(R.string.egp), 14,
                    R.color.ink_text, true));
            row.addView(top);
            StringBuilder line = new StringBuilder(Plans.label(r.cycle));
            if (r.category != null && r.category.length() > 0) {
                line.append(" · ").append(r.category);
            }
            if (r.chargeDay > 0) {
                line.append(" · ").append(getString(R.string.income_day)).append(" ")
                        .append(r.chargeDay);
            }
            if (r.remindOn) {
                line.append(" · ").append(Plans.remindLabel(this, r.remindDays));
            }
            row.addView(tv(line.toString(), 12, R.color.muted, false));
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmDelete(r);
                    return true;
                }
            });
            content.addView(row);
        }

        TextView add = tv("+ " + getString(R.string.income_add), 15, R.color.ink_bg, true);
        add.setGravity(Gravity.CENTER);
        add.setBackgroundResource(R.drawable.bg_button);
        add.setPadding(0, dp(14), 0, dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(6);
        add.setLayoutParams(lp);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askType();
            }
        });
        content.addView(add);
        Fonts.apply(content);
    }

    /** Step one of the wizard: what kind of income and what to call it. */
    private void askType() {
        final EditText nameIn = new EditText(this);
        nameIn.setText(type);
        nameIn.setTextColor(getResources().getColor(R.color.ink_text));
        nameIn.setHintTextColor(getResources().getColor(R.color.muted));
        nameIn.setBackgroundResource(R.drawable.bg_input);
        nameIn.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(10), dp(20), dp(4));
        final LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        box.addView(chips);
        for (int i = 0; i < TYPES.length; i++) {
            final String t = TYPES[i];
            final TextView chip = tv(t, 13, type.equals(t) ? R.color.ink_bg : R.color.muted, true);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(type.equals(t) ? R.drawable.bg_button : R.drawable.bg_chip);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP);
            lp.leftMargin = dp(3);
            lp.rightMargin = dp(3);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    type = t;
                    nameIn.setText(t);
                    for (int k = 0; k < chips.getChildCount(); k++) {
                        TextView c = (TextView) chips.getChildAt(k);
                        boolean on = c.getText().toString().equals(t);
                        c.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
                        c.setTextColor(getResources().getColor(on ? R.color.ink_bg : R.color.muted));
                    }
                }
            });
            chips.addView(chip);
        }
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(MATCH, WRAP);
        np.topMargin = dp(12);
        box.addView(nameIn, np);
        TextView help = tv(getString(R.string.income_help), 11, R.color.muted, false);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(MATCH, WRAP);
        hp.topMargin = dp(8);
        box.addView(help, hp);

        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.income_new);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.next, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String name = nameIn.getText().toString().trim();
                if (name.length() == 0) {
                    Toast.makeText(IncomeActivity.this, R.string.income_name_required,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent i = new Intent(IncomeActivity.this, PlanFormActivity.class);
                i.putExtra(PlanFormActivity.EXTRA_MODE, PlanFormActivity.MODE_INCOME);
                i.putExtra(PlanFormActivity.EXTRA_NAME, name);
                i.putExtra(PlanFormActivity.EXTRA_ABBR, name.substring(0, 1));
                i.putExtra(PlanFormActivity.EXTRA_CATEGORY, type);
                startActivity(i);
            }
        });
        b.show();
    }

    private void confirmDelete(final Income r) {
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this, true);
        b.setTitle(R.string.income_delete);
        b.setMessage(r.name);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.income_delete, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                db.deleteIncome(r.id);
                render();
            }
        });
        b.show();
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
