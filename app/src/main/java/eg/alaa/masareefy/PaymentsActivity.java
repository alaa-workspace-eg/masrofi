package eg.alaa.masareefy;

import android.app.Activity;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * الاشتراكات والأقساط: three tabs, the fixed-monthly average and the annual cost as first-class
 * numbers, and a third tab that proposes subscriptions from charges already in his data.
 */
public class PaymentsActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private ExpenseDb db;
    private int tab;
    private LinearLayout content;
    private TextView tabSubs;
    private TextView tabInst;
    private TextView tabSmart;
    private final SimpleDateFormat dayFmt = new SimpleDateFormat("d MMM", new Locale("ar", "EG"));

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

        TextView title = tv(getString(R.string.pay_title), 22, R.color.ink_text, true);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tp.topMargin = dp(14);
        tp.bottomMargin = dp(12);
        tabs.setLayoutParams(tp);
        tabSubs = tabButton(getString(R.string.pay_tab_subs));
        tabInst = tabButton(getString(R.string.pay_tab_inst));
        tabSmart = tabButton(getString(R.string.pay_tab_smart));
        tabs.addView(tabSubs, new LinearLayout.LayoutParams(0, WRAP, 1f));
        LinearLayout.LayoutParams mid = new LinearLayout.LayoutParams(0, WRAP, 1f);
        mid.leftMargin = dp(4);
        mid.rightMargin = dp(4);
        tabs.addView(tabInst, mid);
        tabs.addView(tabSmart, new LinearLayout.LayoutParams(0, WRAP, 1f));
        tabSubs.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = 0;
                render();
            }
        });
        tabInst.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = 1;
                render();
            }
        });
        tabSmart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = 2;
                render();
            }
        });
        root.addView(tabs);

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        root.addView(content, new LinearLayout.LayoutParams(MATCH, WRAP));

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
        style(tabSubs, tab == 0);
        style(tabInst, tab == 1);
        style(tabSmart, tab == 2);
        content.removeAllViews();
        if (tab == 0) {
            buildSubs();
        } else if (tab == 1) {
            buildInstallments();
        } else {
            buildSuggestions();
        }
        Fonts.apply(content);
    }

    private void buildSubs() {
        List<Subscription> items = db.subscriptions();
        long monthly = 0;
        long nearest = 0;
        int active = 0;
        for (Subscription s : items) {
            monthly += Plans.monthlyEquivalent(s);
            if (s.active == 1) {
                active++;
                if (s.renewalAt > 0 && (nearest == 0 || s.renewalAt < nearest)) {
                    nearest = s.renewalAt;
                }
            }
        }
        content.addView(summaryCard(monthly, active, getString(R.string.pay_subs_active), nearest,
                getString(R.string.pay_add_sub), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(PaymentsActivity.this,
                                SubscriptionPickerActivity.class));
                    }
                }));

        if (items.isEmpty()) {
            content.addView(emptyCard(getString(R.string.pay_subs_empty),
                    getString(R.string.pay_add_sub), new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivity(new Intent(PaymentsActivity.this,
                                    SubscriptionPickerActivity.class));
                        }
                    }));
        }
        for (Subscription s : items) {
            LinearLayout row = card();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(s.name, 15, R.color.ink_text, true),
                    new LinearLayout.LayoutParams(0, WRAP, 1f));
            top.addView(tv(Fmt.money(s.amountCents) + " " + getString(R.string.egp), 14,
                    R.color.ink_text, true));
            row.addView(top);
            StringBuilder sub = new StringBuilder();
            sub.append(Plans.label(s.cycle));
            if (s.renewalAt > 0) {
                sub.append(" · ").append(getString(R.string.pay_next_due)).append(" ")
                        .append(dayFmt.format(new Date(s.renewalAt)));
            }
            if (s.category != null && s.category.length() > 0) {
                sub.append(" · ").append(s.category);
            }
            row.addView(tv(sub.toString(), 12, R.color.muted, false));
            content.addView(row);
        }
        content.addView(helpCard());
    }

    private void buildInstallments() {
        List<Installment> items = db.allInstallments();
        long outstanding = 0;
        long nearest = 0;
        int active = 0;
        for (Installment in : items) {
            int paid = db.installmentCharges(in.id).size();
            long per = in.payments <= 0 ? 0 : in.totalCents / in.payments;
            outstanding += Math.max(0, in.totalCents - per * paid);
            if (in.active && paid < in.payments) {
                // A plan with every payment made is finished, not active: counting it here made
                // the header say «قسط نشط» while the plan's own row said «باقي ٠ قسط».
                active++;
                long next = nextDue(in, paid);
                if (next > 0 && (nearest == 0 || next < nearest)) {
                    nearest = next;
                }
            }
        }
        content.addView(summaryCard(0, active, getString(R.string.pay_inst_active), nearest,
                getString(R.string.pay_add_inst), new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(PaymentsActivity.this,
                                InstallmentsActivity.class));
                    }
                }));
        LinearLayout out = card();
        out.addView(tv(getString(R.string.pay_outstanding), 12, R.color.muted, false));
        out.addView(tv(Fmt.money(outstanding) + " " + getString(R.string.egp), 22,
                R.color.ink_text, true));
        content.addView(out);

        if (items.isEmpty()) {
            content.addView(emptyCard(getString(R.string.pay_inst_empty),
                    getString(R.string.pay_add_inst), new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivity(new Intent(PaymentsActivity.this,
                                    InstallmentsActivity.class));
                        }
                    }));
        }
        for (Installment in : items) {
            int paid = db.installmentCharges(in.id).size();
            LinearLayout row = card();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(in.name, 15, R.color.ink_text, true),
                    new LinearLayout.LayoutParams(0, WRAP, 1f));
            top.addView(tv(paid + "/" + in.payments, 13, R.color.muted, false));
            row.addView(top);
            row.addView(tv(Fmt.money(in.totalCents) + " " + getString(R.string.egp), 13,
                    R.color.ink_text, false));
            content.addView(row);
        }
        content.addView(helpCard());
    }

    private long nextDue(Installment in, int paid) {
        if (in.firstDueAt <= 0) {
            return 0;
        }
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(in.firstDueAt);
        c.add(Calendar.MONTH, paid);
        return c.getTimeInMillis();
    }

    private void buildSuggestions() {
        List<String[]> suggestions = db.recurringSuggestions();
        content.addView(tv(getString(R.string.pay_smart_sub), 12, R.color.muted, false));
        if (suggestions.isEmpty()) {
            content.addView(emptyCard(getString(R.string.pay_smart_empty), null, null));
            return;
        }
        for (final String[] sug : suggestions) {
            final long amount = Long.parseLong(sug[2]);
            LinearLayout row = card();
            row.addView(tv(sug[0], 15, R.color.ink_text, true));
            row.addView(tv(getString(R.string.pay_smart_line, Fmt.money(amount), sug[3]), 12,
                    R.color.muted, false));
            TextView add = tv(getString(R.string.pay_smart_add), 13, R.color.ink_bg, true);
            add.setGravity(Gravity.CENTER);
            add.setBackgroundResource(R.drawable.bg_button);
            add.setPadding(0, dp(10), 0, dp(10));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.topMargin = dp(10);
            add.setLayoutParams(lp);
            add.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmSuggestion(sug[0], sug[1], amount);
                }
            });
            row.addView(add);
            content.addView(row);
        }
    }

    /** Nothing becomes a subscription until he says yes to the amount. */
    private void confirmSuggestion(final String name, final String category, final long amount) {
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.pay_smart_add);
        b.setMessage(getString(R.string.pay_smart_confirm, name, Fmt.money(amount)));
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                Subscription s = new Subscription();
                s.name = name;
                s.abbr = name.length() > 2 ? name.substring(0, 2) : name;
                s.category = category == null ? "" : category;
                s.amountCents = amount;
                s.cycle = Plans.MONTHLY;
                Calendar c = Calendar.getInstance();
                c.add(Calendar.MONTH, 1);
                Plans.zeroTime(c);
                s.renewalAt = c.getTimeInMillis();
                s.chargeDay = c.get(Calendar.DAY_OF_MONTH);
                s.autoRecord = false;
                db.insertSubscription(s);
                Toast.makeText(PaymentsActivity.this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
                render();
            }
        });
        b.show();
    }

    private LinearLayout summaryCard(long monthly, int active, String activeLabel, long nearest,
                                     String addLabel, View.OnClickListener add) {
        LinearLayout c = card();
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv(getString(R.string.pay_fixed_avg), 11, R.color.muted, false));
        left.addView(tv(Fmt.money(monthly) + " " + getString(R.string.egp), 24,
                R.color.ink_text, true));
        top.addView(left, new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView addBtn = tv("+ " + addLabel, 13, R.color.ink_bg, true);
        addBtn.setBackgroundResource(R.drawable.bg_button);
        addBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        addBtn.setOnClickListener(add);
        top.addView(addBtn);
        c.addView(top);

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(MATCH, WRAP);
        mp.topMargin = dp(12);
        mid.setLayoutParams(mp);

        LinearLayout a = new LinearLayout(this);
        a.setOrientation(LinearLayout.VERTICAL);
        a.setBackgroundResource(R.drawable.bg_input);
        a.setPadding(dp(10), dp(8), dp(10), dp(8));
        a.addView(tv(String.valueOf(active), 15, R.color.ink_text, true));
        a.addView(tv(activeLabel, 10, R.color.muted, false));
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(0, WRAP, 1f);
        ap.leftMargin = dp(4);
        a.setLayoutParams(ap);
        mid.addView(a);

        LinearLayout b2 = new LinearLayout(this);
        b2.setOrientation(LinearLayout.VERTICAL);
        b2.setBackgroundResource(R.drawable.bg_input);
        b2.setPadding(dp(10), dp(8), dp(10), dp(8));
        b2.addView(tv(nearest > 0 ? dayFmt.format(new Date(nearest)) : "—", 15,
                R.color.ink_text, true));
        b2.addView(tv(getString(R.string.pay_nearest), 10, R.color.muted, false));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        bp.rightMargin = dp(4);
        b2.setLayoutParams(bp);
        mid.addView(b2);
        c.addView(mid);

        LinearLayout year = new LinearLayout(this);
        year.setOrientation(LinearLayout.HORIZONTAL);
        year.setBackgroundResource(R.drawable.bg_input);
        year.setPadding(dp(10), dp(8), dp(10), dp(8));
        LinearLayout.LayoutParams yp = new LinearLayout.LayoutParams(MATCH, WRAP);
        yp.topMargin = dp(8);
        year.setLayoutParams(yp);
        year.addView(tv(getString(R.string.pay_yearly, Fmt.money(monthly * 12)), 12,
                R.color.ink_text, true), new LinearLayout.LayoutParams(0, WRAP, 1f));
        year.addView(tv("▦", 14, R.color.muted, false));
        c.addView(year);
        return c;
    }

    private LinearLayout helpCard() {
        LinearLayout c = card();
        c.addView(tv(getString(R.string.pay_help_title), 13, R.color.ink_text, true));
        c.addView(tv(getString(R.string.pay_help_sub), 11, R.color.muted, false));
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(PaymentsActivity.this);
                b.setTitle(R.string.pay_help_title);
                b.setMessage(R.string.pay_help_body);
                b.setNegativeButton(R.string.cancel, null);
                b.show();
            }
        });
        return c;
    }

    private void style(TextView t, boolean on) {
        t.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
        t.setTextColor(getResources().getColor(on ? R.color.ink_bg : R.color.muted));
    }

    private TextView tabButton(String text) {
        TextView t = tv(text, 13, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setPadding(0, dp(10), 0, dp(10));
        return t;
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

    private LinearLayout emptyCard(String text, String button, View.OnClickListener click) {
        LinearLayout c = card();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView glyph = tv("◎", 30, R.color.accent, true);
        glyph.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0xFF0F2A3D);
        glyph.setBackground(circle);
        int size = dp(72);
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(size, size);
        gp.bottomMargin = dp(10);
        gp.topMargin = dp(6);
        glyph.setLayoutParams(gp);
        c.addView(glyph);
        TextView t = tv(text, 14, R.color.ink_text, false);
        t.setGravity(Gravity.CENTER);
        c.addView(t);
        if (button != null && click != null) {
            TextView b = tv("+ " + button, 15, R.color.ink_bg, true);
            b.setGravity(Gravity.CENTER);
            b.setBackgroundResource(R.drawable.bg_button);
            b.setPadding(0, dp(12), 0, dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.topMargin = dp(12);
            b.setLayoutParams(lp);
            b.setOnClickListener(click);
            c.addView(b);
        }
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
