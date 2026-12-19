package eg.alaa.masareefy;

import android.app.Activity;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * الخطة: الميزانيات والأهداف. Every budget is optional, so an unset one is simply off, and a goal
 * is never left without a projection.
 */
public class PlanActivity extends Activity {

    private static final int REQ_GOAL = 41;
    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    private ExpenseDb db;
    public static final String EXTRA_TAB = "eg.alaa.masareefy.plan_tab";
    public static final int TAB_OVERVIEW = 2;

    private int tab;
    private boolean allCats;
    private boolean roundUpOnly;
    private LinearLayout content;
    private TextView tabBudget;
    private TextView tabGoals;
    private TextView tabOverview;
    private int ovMode;
    private long ovFrom;
    private long ovTo;
    private String ovText = "";
    private long pendingFrom;
    private long pendingTo;
    private String pendingText = "";
    private Calendar calMonth;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        db = new ExpenseDb(this);
        Fonts.load(this);
        if (getIntent() != null) {
            tab = getIntent().getIntExtra(EXTRA_TAB, tab);
        }
        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(16), dp(16), dp(28));
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        TextView title = tv(getString(R.string.plan_title), 22, R.color.ink_text, true);
        root.addView(title);
        TextView sub = tv(getString(R.string.plan_sub), 12, R.color.muted, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(MATCH, WRAP);
        sp.topMargin = dp(4);
        sub.setLayoutParams(sp);
        root.addView(sub);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(MATCH, WRAP);
        tp.topMargin = dp(14);
        tp.bottomMargin = dp(12);
        tabs.setLayoutParams(tp);
        tabBudget = tabButton(getString(R.string.plan_tab_budgets));
        tabGoals = tabButton(getString(R.string.plan_tab_goals));
        tabOverview = tabButton(getString(R.string.plan_tab_overview));
        LinearLayout.LayoutParams third = new LinearLayout.LayoutParams(0, WRAP, 1f);
        third.leftMargin = dp(3);
        third.rightMargin = dp(3);
        tabs.addView(tabBudget, third);
        tabs.addView(tabGoals, new LinearLayout.LayoutParams(0, WRAP, 1f));
        tabs.addView(tabOverview, new LinearLayout.LayoutParams(0, WRAP, 1f));
        tabBudget.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = 0;
                render();
            }
        });
        tabGoals.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tab = 1;
                render();
            }
        });
        tabOverview.setOnClickListener(new View.OnClickListener() {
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
        Ui.navBar(this, "plan");
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        render();
    }

    private void render() {
        if (content == null) {
            return;
        }
        tabBudget.setBackgroundResource(tab == 0 ? R.drawable.bg_button : R.drawable.bg_chip);
        tabBudget.setTextColor(getResources().getColor(tab == 0 ? R.color.ink_bg : R.color.muted));
        tabGoals.setBackgroundResource(tab == 1 ? R.drawable.bg_button : R.drawable.bg_chip);
        tabGoals.setTextColor(getResources().getColor(tab == 1 ? R.color.ink_bg : R.color.muted));
        tabOverview.setBackgroundResource(tab == 2 ? R.drawable.bg_button : R.drawable.bg_chip);
        tabOverview.setTextColor(getResources().getColor(tab == 2 ? R.color.ink_bg : R.color.muted));
        content.removeAllViews();
        if (tab == 0) {
            buildBudgets();
        } else if (tab == 1) {
            buildGoals();
        } else {
            buildOverview();
        }
        Fonts.apply(content);
    }

    // ---------------------------------------------------------------- budgets

    private void buildBudgets() {
        final long since = monthStart();
        long spent = db.budgetSpentSince(since);
        long budget = db.monthlyBudget();

        LinearLayout hero = card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv(getString(R.string.budget_month_title), 15, R.color.ink_text, true),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        head.addView(tv(cycleLine(), 12, R.color.muted, false));
        hero.addView(head);

        FrameLayout ringBox = new FrameLayout(this);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, dp(208));
        rlp.topMargin = dp(8);
        ringBox.setLayoutParams(rlp);
        Ring ring = new Ring(this);
        ring.setFigures(spent, budget);
        ringBox.addView(ring, new FrameLayout.LayoutParams(MATCH, MATCH));

        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(MATCH, WRAP);
        clp.gravity = Gravity.CENTER;
        ringBox.addView(centre, clp);

        TextView label = tv(getString(R.string.budget_spent_label), 12, R.color.muted, false);
        label.setGravity(Gravity.CENTER);
        centre.addView(label);
        TextView amount = tv(Fmt.money(spent) + " " + getString(R.string.egp), 28,
                R.color.ink_text, true);
        amount.setGravity(Gravity.CENTER);
        centre.addView(amount);
        if (budget > 0) {
            TextView of = tv(getString(R.string.budget_of, Fmt.money(budget)), 12, R.color.muted, false);
            of.setGravity(Gravity.CENTER);
            centre.addView(of);
        }
        TextView action = tv(getString(budget > 0 ? R.string.budget_edit : R.string.budget_set_short),
                13, R.color.muted, true);
        action.setId(R.id.plan_ring_set);
        action.setGravity(Gravity.CENTER);
        action.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(WRAP, WRAP);
        alp.topMargin = dp(6);
        alp.gravity = Gravity.CENTER_HORIZONTAL;
        action.setLayoutParams(alp);
        action.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askMonthlyBudget();
            }
        });
        centre.addView(action);
        hero.addView(ringBox);

        if (budget > 0) {
            long left = budget - spent;
            TextView rem = tv(left >= 0
                            ? getString(R.string.budget_left, Fmt.money(left))
                            : getString(R.string.budget_over, Fmt.money(-left)),
                    13, left >= 0 ? R.color.muted : R.color.warning_text, true);
            rem.setGravity(Gravity.CENTER);
            if (left < 0) {
                MoneyColor.warning(rem);
                rem.setPadding(dp(12), dp(3), dp(12), dp(3));
                LinearLayout.LayoutParams warning = new LinearLayout.LayoutParams(WRAP, WRAP);
                warning.gravity = Gravity.CENTER_HORIZONTAL;
                rem.setLayoutParams(warning);
            }
            hero.addView(rem);
        }
        content.addView(hero);

        LinkedHashMap<String, Long> caps = db.categoryBudgets();
        List<Cat> cats = db.categories();
        LinearLayout catCard = card();
        catCard.addView(tv(getString(R.string.budget_cat_title), 15, R.color.ink_text, true));

        int shown = 0;
        for (Map.Entry<String, Long> e : caps.entrySet()) {
            catCard.addView(catRow(e.getKey(), db.spentCategory(e.getKey(), since),
                    e.getValue().longValue()));
            shown++;
        }
        if (shown == 0) {
            TextView none = tv(getString(R.string.budget_cat_empty), 12, R.color.muted, false);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(MATCH, WRAP);
            np.topMargin = dp(6);
            none.setLayoutParams(np);
            catCard.addView(none);
        }
        if (allCats) {
            for (Cat c : cats) {
                if (caps.containsKey(c.name)) {
                    continue;
                }
                catCard.addView(catRow(c.name, db.spentCategory(c.name, since), 0));
            }
        }
        int total = cats.isEmpty() ? caps.size() : cats.size();
        TextView all = tv(getString(R.string.budget_all_cats, Integer.valueOf(total)), 13,
                R.color.muted, true);
        all.setId(R.id.plan_all_cats);
        all.setGravity(Gravity.CENTER);
        all.setBackgroundResource(R.drawable.bg_chip);
        all.setPadding(dp(16), dp(9), dp(16), dp(9));
        LinearLayout.LayoutParams allp = new LinearLayout.LayoutParams(WRAP, WRAP);
        allp.topMargin = dp(10);
        allp.gravity = Gravity.CENTER_HORIZONTAL;
        all.setLayoutParams(allp);
        all.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                allCats = !allCats;
                render();
            }
        });
        catCard.addView(all);
        content.addView(catCard);
    }

    /** "شهري · من 1": the period and where it starts, in the card header, not behind a settings trip. */
    private String cycleLine() {
        String day = db.setting("cycle_start_day", "1");
        if (day.length() == 0) {
            day = "1";
        }
        return getString(R.string.budget_cycle_line, Fmt.digits(day));
    }

    /** One category row. The pill on the row is the whole action. */
    private LinearLayout catRow(final String name, long spent, long cap) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(10), 0, dp(10));

        ImageView icon = new ImageView(this);
        icon.setImageDrawable(Icons.tinted(this, name, colourFor(name), 20));
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(22), dp(22));
        ip.leftMargin = dp(10);
        row.addView(icon, ip);

        LinearLayout text = new LinearLayout(this);
        text.setOrientation(LinearLayout.VERTICAL);
        text.addView(tv(name, 15, R.color.ink_text, true));
        TextView spentLine = tv("", 12, R.color.ink_text, false);
        spentLine.setText(cap > 0
                ? getString(R.string.budget_spent_of, Fmt.money(spent), Fmt.money(cap))
                : getString(R.string.budget_untouched, Fmt.money(spent)));
        text.addView(spentLine);
        row.addView(text, new LinearLayout.LayoutParams(0, WRAP, 1f));

        TextView pill = tv(getString(R.string.budget_set_pill), 13, R.color.muted, true);
        pill.setId(R.id.plan_cat_pill);
        pill.setBackgroundResource(R.drawable.bg_pill);
        pill.setPadding(dp(18), dp(6), dp(18), dp(6));
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askCategoryBudget(name);
            }
        });
        row.addView(pill);
        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askCategoryBudget(name);
            }
        });
        return row;
    }

    private int colourFor(String name) {
        for (Cat c : db.categories()) {
            if (c.name != null && c.name.equals(name)) {
                return c.color;
            }
        }
        return 0xFF99A0A8;
    }

    private String pctLabel(long spent, long cap) {
        if (cap <= 0) {
            return "";
        }
        int pct = (int) Math.round(spent * 100.0 / cap);
        return Fmt.digits(pct + "%");
    }

    private void askMonthlyBudget() {
        final long current = db.monthlyBudget();
        final EditText in = moneyInput(getString(R.string.budget_limit_hint), current);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.budget_month_title);
        b.setView(dialogBox(in));
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                long cents = Fmt.parseCents(in.getText().toString());
                if (cents < 0) {
                    Toast.makeText(PlanActivity.this, R.string.amount_invalid,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                db.setMonthlyBudget(cents);
                Toast.makeText(PlanActivity.this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
                render();
            }
        });
        if (current > 0) {
            b.setNeutralButton(R.string.budget_remove, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    db.setMonthlyBudget(0);
                    render();
                }
            });
        }
        b.show();
    }

    private void askCategoryBudget(String existing) {
        final EditText in = moneyInput(getString(R.string.budget_limit_hint),
                existing == null ? 0 : (db.categoryBudgets().containsKey(existing)
                        ? db.categoryBudgets().get(existing).longValue() : 0));
        LinearLayout box = dialogBox(in);
        final RadioGroup group = new RadioGroup(this);
        final java.util.ArrayList<String> names = new java.util.ArrayList<String>();
        final java.util.ArrayList<Integer> ids = new java.util.ArrayList<Integer>();
        if (existing == null) {
            LinkedHashMap<String, Long> caps = db.categoryBudgets();
            List<Cat> cats = db.categories("expense");
            for (Cat k : cats) {
                if (caps.containsKey(k.name)
                        || getString(R.string.cat_transfer_name).equals(k.name)) {
                    continue;
                }
                RadioButton rb = new RadioButton(this);
                // A view id has to be one the framework handed out; a running number can collide
                // with a real resource id and find a different view entirely.
                rb.setId(View.generateViewId());
                ids.add(Integer.valueOf(rb.getId()));
                rb.setText(k.name);
                rb.setTextColor(getResources().getColor(R.color.ink_text));
                group.addView(rb);
                names.add(k.name);
            }
            TextView pick = tv(getString(R.string.budget_pick_category), 13, R.color.muted, false);
            box.addView(pick, 0);
            if (names.size() > 0) {
                group.check(ids.get(0).intValue());
                box.addView(group, 0);
            }
        } else {
            box.addView(tv(existing, 14, R.color.ink_text, true), 0);
        }
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(existing == null ? R.string.budget_cat_add : R.string.budget_edit_category);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                int picked = ids.indexOf(Integer.valueOf(group.getCheckedRadioButtonId()));
                if (picked < 0 || picked >= names.size()) {
                    return;
                }
                long cents = Fmt.parseCents(in.getText().toString());
                if (cents < 0) {
                    Toast.makeText(PlanActivity.this, R.string.amount_invalid,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                db.setCategoryBudget(names.get(picked), cents);
                Toast.makeText(PlanActivity.this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
                render();
            }
        });
        if (existing != null) {
            b.setNeutralButton(R.string.budget_remove, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    db.removeCategoryBudget(existing);
                    render();
                }
            });
        }
        b.show();
    }

    // ------------------------------------------------------------------ goals

    private void buildGoals() {
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));
        head.addView(tv(getString(R.string.goals_title), 15, R.color.ink_text, true),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        TextView chip = chip(getString(R.string.roundup_chip), roundUpOnly ? R.color.accent : R.color.muted);
        chip.setBackgroundResource(roundUpOnly ? R.drawable.bg_button : R.drawable.bg_chip);
        chip.setTextColor(getResources().getColor(roundUpOnly ? R.color.ink_bg : R.color.muted));
        chip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                roundUpOnly = !roundUpOnly;
                render();
            }
        });
        head.addView(chip);
        TextView add = chip("+", R.color.accent);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(WRAP, WRAP);
        ap.leftMargin = dp(6);
        add.setLayoutParams(ap);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivityForResult(new Intent(PlanActivity.this, GoalFormActivity.class), REQ_GOAL);
            }
        });
        head.addView(add);
        content.addView(head);

        List<Goal> goals = db.goals();
        java.util.ArrayList<Goal> shown = new java.util.ArrayList<Goal>();
        Goal fund = null;
        for (Goal g : goals) {
            if (getString(R.string.emergency_title).equals(g.name)) {
                fund = g;
                continue;
            }
            if (!roundUpOnly || g.roundUp) {
                shown.add(g);
            }
        }
        if (shown.isEmpty()) {
            content.addView(emptyCard(roundUpOnly ? getString(R.string.roundup_empty)
                            : getString(R.string.goals_empty),
                    getString(R.string.goal_create), new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            startActivityForResult(new Intent(PlanActivity.this,
                                    GoalFormActivity.class), REQ_GOAL);
                        }
                    }));
        }
        for (final Goal g : shown) {
            LinearLayout row = card();
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(tv(g.name, 15, R.color.ink_text, true), new LinearLayout.LayoutParams(0, WRAP, 1f));
            top.addView(tv(pctLabel(g.savedCents, g.targetCents), 12, R.color.muted, false));
            row.addView(top);
            row.addView(bar(g.savedCents, g.targetCents));
            row.addView(tv(getString(R.string.goal_saved_of, Fmt.money(g.savedCents),
                    Fmt.money(g.targetCents)), 13, R.color.muted, false));
            long days = daysLeft(g.targetDate);
            if (days >= 0) {
                row.addView(tv(Fmt.count(this, R.string.goal_days_left, Long.valueOf(days)), 12,
                        R.color.muted, false));
            }
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    askContribution(g);
                }
            });
            content.addView(row);
        }

        LinearLayout em = card();
        em.addView(tv(getString(R.string.emergency_title), 14, R.color.muted, false));
        int days = db.daysWithData();
        if (fund != null && days >= 14) {
            addFundCover(em, fund, db.essentialSplit(monthStart())[0]);
            content.addView(em);
            return;
        }
        if (days < 14) {
            em.addView(tv(getString(R.string.emergency_early), 13, R.color.ink_text, false));
        } else {
            long[] split = db.essentialSplit(monthStart());
            final long target = split[0] * 3;
            em.addView(tv(getString(R.string.emergency_suggest, Fmt.money(target)), 13,
                    R.color.ink_text, false));
            em.addView(wideButton(getString(R.string.emergency_create), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Goal g = new Goal();
                    g.name = getString(R.string.emergency_title);
                    g.targetCents = target;
                    g.roundUp = true;
                    db.insertGoal(g);
                    Toast.makeText(PlanActivity.this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
                    render();
                }
            }));
        }
        content.addView(em);
    }

    /**
     * How many months of essentials the fund actually holds, and what it would take to finish it.
     * Three months of essential spending is the target the fund is measured against.
     */
    private void addFundCover(LinearLayout box, Goal fund, long essential) {
        if (essential <= 0) {
            box.addView(tv(getString(R.string.emergency_early), 13, R.color.ink_text, false));
            return;
        }
        long target = essential * 3;
        long tenths = Math.round(fund.savedCents * 10.0 / essential);
        String covered = Fmt.digits((tenths / 10) + "." + (tenths % 10));
        box.addView(tv(getString(R.string.emergency_cover, Fmt.digits(covered)), 13,
                R.color.ink_text, false));
        box.addView(bar(fund.savedCents, target));
        long left = Math.max(0, target - fund.savedCents);
        if (left == 0) {
            box.addView(tv(getString(R.string.emergency_done), 12, R.color.muted, false));
        } else {
            box.addView(tv(getString(R.string.emergency_left, Fmt.money(left)), 12,
                    R.color.muted, false));
            if (fund.autoCents > 0) {
                long perMonth = "\u0623\u0633\u0628\u0648\u0639".equals(fund.autoCycle)
                        ? fund.autoCents * 4 : fund.autoCents;
                long monthsLeft = Math.max(1, (left + perMonth - 1) / perMonth);
                String monthsText = Fmt.countPlural(this, R.plurals.months_n,
                        (int) monthsLeft, Long.valueOf(monthsLeft));
                box.addView(tv(getString(R.string.emergency_rate, Fmt.money(fund.autoCents),
                        monthsText), 12, R.color.muted, false));
            }
        }
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askContribution(fund);
            }
        });
    }

    private void askContribution(final Goal g) {
        final EditText in = moneyInput(getString(R.string.goal_contribute_hint), 0);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.goal_contribute);
        b.setView(dialogBox(in));
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                long cents = Fmt.parseCents(in.getText().toString());
                if (cents <= 0) {
                    Toast.makeText(PlanActivity.this, R.string.amount_invalid,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                confirmContribution(g, cents);
            }
        });
        b.show();
    }

    /** Nothing touches the goal until he confirms the amount. */
    private void confirmContribution(final Goal g, final long cents) {
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.goal_contribute);
        b.setMessage(getString(R.string.goal_confirm, Fmt.money(cents), g.name));
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                db.addToGoal(g.id, cents);
                Toast.makeText(PlanActivity.this, R.string.saved_ok, Toast.LENGTH_SHORT).show();
                render();
            }
        });
        b.show();
    }

    private long daysLeft(long targetDate) {
        if (targetDate <= 0) {
            return -1;
        }
        long diff = targetDate - System.currentTimeMillis();
        if (diff < 0) {
            return 0;
        }
        return diff / 86400000L;
    }


    // --------------------------------------------------------------- overview


    private long ovFrom() {
        if (ovFrom <= 0) {
            Calendar c = Calendar.getInstance();
            c.set(Calendar.DAY_OF_MONTH, 1);
            Plans.zeroTime(c);
            ovFrom = c.getTimeInMillis();
        }
        return ovFrom;
    }

    private long ovTo() {
        if (ovTo <= 0) {
            ovTo = System.currentTimeMillis();
        }
        return ovTo;
    }

    private String ovLabel() {
        if (ovText == null || ovText.length() == 0) {
            ovText = getString(R.string.ov_this_month);
        }
        return ovText;
    }

    /** صحتك المالية: one score he can act on, with the four parts that made it. */
    private void addHealthCard() {
        Health.Result h = Health.of(db, Calendar.getInstance());
        LinearLayout box = card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(tv(getString(R.string.health_title), 14, R.color.muted, false),
                new LinearLayout.LayoutParams(0, WRAP, 1f));
        head.addView(tv(Fmt.digits(getString(R.string.health_score_fmt,
                Fmt.digits(String.valueOf(h.score)))), 20, R.color.ink_text, true));
        box.addView(head);
        if (!h.hasIncome) {
            box.addView(tv(getString(R.string.health_empty), 13, R.color.ink_text, false));
            content.addView(box);
            return;
        }
        for (int i = 0; i < h.labels.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(MATCH, WRAP);
            rp.topMargin = dp(8);
            row.setLayoutParams(rp);
            row.addView(tv(getString(h.labels[i]), 13, R.color.muted, false),
                    new LinearLayout.LayoutParams(0, WRAP, 1f));
            String val = h.values[i] == null ? "" : h.values[i];
            row.addView(tv(val + "  ·  " + Fmt.digits(getString(R.string.health_points_fmt,
                    Fmt.digits(String.valueOf(h.earned[i])),
                    Fmt.digits(String.valueOf(h.full[i])))), 12, R.color.ink_text, false));
            box.addView(row);
        }
        int verdict = h.score >= 75 ? R.string.health_good
                : h.score >= 50 ? R.string.health_mid : R.string.health_low;
        TextView v = tv(getString(verdict), 13, R.color.ink_text, false);
        v.setPadding(0, dp(10), 0, 0);
        box.addView(v);
        content.addView(box);
    }

    /**
     * مصروفات الموسم: the once-a-year costs, and what they take out of every month when they are
     * spread across the year instead of landing on one.
     */
    private void addSeasonalCard() {
        final List<ExpenseDb.Seasonal> items = db.seasonalItems();
        LinearLayout box = card();
        box.addView(tv(getString(R.string.seasonal_title), 14, R.color.muted, false));
        if (items.isEmpty()) {
            box.addView(tv(getString(R.string.seasonal_empty), 13, R.color.ink_text, false));
        } else {
            box.addView(tv(getString(R.string.seasonal_monthly, Fmt.money(db.seasonalMonthly())),
                    13, R.color.ink_text, false));
            SimpleDateFormat mn = new SimpleDateFormat("MMMM", new Locale("ar", "EG"));
            for (int i = 0; i < items.size(); i++) {
                final ExpenseDb.Seasonal it = items.get(i);
                Calendar c = Calendar.getInstance();
                c.set(Calendar.MONTH, Math.max(0, Math.min(11, it.month - 1)));
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(MATCH, WRAP);
                rp.topMargin = dp(8);
                row.setLayoutParams(rp);
                row.addView(tv(getString(R.string.seasonal_month_fmt, it.name,
                        mn.format(c.getTime())), 13, R.color.muted, false),
                        new LinearLayout.LayoutParams(0, WRAP, 1f));
                row.addView(tv(Fmt.money(it.amountCents), 13, R.color.ink_text, false));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        confirmSeasonalDelete(it);
                    }
                });
                box.addView(row);
            }
        }
        box.addView(wideButton(getString(R.string.seasonal_add), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askSeasonal();
            }
        }));
        content.addView(box);
    }

    private void askSeasonal() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        final EditText name = new EditText(this);
        name.setHint(R.string.seasonal_name_hint);
        name.setInputType(InputType.TYPE_CLASS_TEXT);
        name.setBackgroundResource(R.drawable.bg_input);
        name.setPadding(dp(14), dp(12), dp(14), dp(12));
        name.setTextColor(getResources().getColor(R.color.ink_text));
        box.addView(name);
        // The month is chosen from the app's own rows. A platform Spinner opens a dropdown that
        // draws as a blank white panel over this dialog.
        final List<String> months = new java.util.ArrayList<String>();
        SimpleDateFormat mn = new SimpleDateFormat("MMMM", new Locale("ar", "EG"));
        Calendar c = Calendar.getInstance();
        for (int m = 0; m < 12; m++) {
            c.set(Calendar.MONTH, m);
            months.add(mn.format(c.getTime()));
        }
        final int[] chosen = {Calendar.getInstance().get(Calendar.MONTH)};
        final TextView month = tv(months.get(chosen[0]), 14, R.color.ink_text, false);
        month.setBackgroundResource(R.drawable.bg_input);
        month.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(MATCH, WRAP);
        mp.topMargin = dp(10);
        month.setLayoutParams(mp);
        month.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.choose(PlanActivity.this, getString(R.string.seasonal_month_title), null, months,
                        chosen[0], new Ui.Picker() {
                            @Override
                            public void pick(int which) {
                                chosen[0] = which;
                                month.setText(months.get(which));
                            }
                        });
            }
        });
        box.addView(month);
        final EditText amount = moneyInput(getString(R.string.seasonal_amount_hint), 0);
        LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(MATCH, WRAP);
        ap.topMargin = dp(10);
        amount.setLayoutParams(ap);
        box.addView(amount);
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this);
        b.setTitle(R.string.seasonal_add);
        b.setView(box);
        b.setNegativeButton(R.string.cancel, null);
        b.setPositiveButton(R.string.save, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String nm = name.getText().toString().trim();
                long cents = Fmt.parseCents(amount.getText().toString());
                if (nm.length() == 0 || cents <= 0) {
                    Toast.makeText(PlanActivity.this, R.string.bad_input, Toast.LENGTH_SHORT).show();
                    return;
                }
                ExpenseDb.Seasonal it = new ExpenseDb.Seasonal();
                it.name = nm;
                it.month = chosen[0] + 1;
                it.amountCents = cents;
                db.insertSeasonal(it);
                Toast.makeText(PlanActivity.this, R.string.seasonal_saved, Toast.LENGTH_SHORT).show();
                render();
            }
        });
        b.show();
    }

    private void confirmSeasonalDelete(final ExpenseDb.Seasonal it) {
        Dialogs.ThemedBuilder b = new Dialogs.ThemedBuilder(this, true);
        b.setTitle(R.string.seasonal_delete_title);
        b.setMessage(it.name + " · " + Fmt.money(it.amountCents));
        b.setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                db.deleteSeasonal(it.id);
                render();
            }
        });
        b.setNegativeButton(R.string.cancel, null);
        b.show();
    }

    private void buildOverview() {
        final long from = ovFrom();
        final long to = ovTo();
        long spent = db.sumBetween(from, to, "out");

        LinearLayout pillRow = new LinearLayout(this);
        pillRow.setOrientation(LinearLayout.HORIZONTAL);
        pillRow.setGravity(Gravity.CENTER);
        TextView pill = tv(ovLabel(), 12, R.color.muted, false);
        pill.setId(R.id.ov_period_pill);
        pill.setBackgroundResource(R.drawable.bg_chip);
        pill.setPadding(dp(16), dp(8), dp(16), dp(8));
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRangeSheet();
            }
        });
        pillRow.addView(pill);
        content.addView(pillRow);

        LinearLayout hero = card();
        TextView total = tv(Fmt.money(spent) + " " + getString(R.string.egp), 30, R.color.ink_text, true);
        total.setId(R.id.ov_total);
        hero.addView(total);
        content.addView(hero);

        // The five figures that used to sit on home: they belong with the analysis, under the total.
        LinearLayout stats = card();
        long[] st = db.dayStats(from, to);
        long entries = st[0];
        long biggest = st[1];
        long days = Math.max(1L, Math.round((to - from) / 86400000.0) + 1L);
        long perDay = spent / days;
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(to);
        int daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        long projected = perDay * daysInMonth;

        LinearLayout statRow = new LinearLayout(this);
        statRow.setOrientation(LinearLayout.HORIZONTAL);
        statRow.addView(statCell(getString(R.string.stat_biggest_day), Fmt.money(biggest)));
        statRow.addView(statCell(getString(R.string.stat_daily_avg), Fmt.money(perDay)));
        statRow.addView(statCell(getString(R.string.stat_income), String.valueOf(entries), false));
        stats.addView(statRow);
        // Only the projection: المعدل اليومي is already the متوسط اليوم figure beside it.
        TextView forecast = tv(getString(R.string.forecast_month) + " "
                + Fmt.money(projected) + " " + getString(R.string.egp),
                12, R.color.muted, false);
        forecast.setPadding(0, dp(10), 0, 0);
        stats.addView(forecast);
        content.addView(stats);

        addHealthCard();
        addSeasonalCard();

        LinearLayout chartCard = card();
        LinearLayout chartSwitch = new LinearLayout(this);
        chartSwitch.setOrientation(LinearLayout.HORIZONTAL);
        chartSwitch.addView(ovButton(getString(R.string.ov_pie), R.id.ov_chart_pie, ovMode == 0,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ovMode = 0;
                        render();
                    }
                }), new LinearLayout.LayoutParams(0, WRAP, 1f));
        chartSwitch.addView(ovButton(getString(R.string.ov_bars), R.id.ov_chart_bars, ovMode == 1,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ovMode = 1;
                        render();
                    }
                }), new LinearLayout.LayoutParams(0, WRAP, 1f));
        chartSwitch.addView(ovButton(getString(R.string.ov_line), R.id.ov_chart_line, ovMode == 2,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        ovMode = 2;
                        render();
                    }
                }), new LinearLayout.LayoutParams(0, WRAP, 1f));
        chartCard.addView(chartSwitch);

        Chart chart = new Chart(this);
        chart.setId(R.id.ov_chart);
        LinearLayout.LayoutParams chp = new LinearLayout.LayoutParams(MATCH, dp(210));
        chp.topMargin = dp(10);
        chart.setLayoutParams(chp);
        chartCard.addView(chart);

        TextView vs = tv(vsLine(from, to), 12, R.color.muted, false);
        vs.setId(R.id.ov_vs_last);
        LinearLayout.LayoutParams vsp = new LinearLayout.LayoutParams(MATCH, WRAP);
        vsp.topMargin = dp(10);
        vs.setLayoutParams(vsp);
        chartCard.addView(vs);

        content.addView(chartCard);

        fillChart(chart, from, to);

        LinearLayout listCard = card();
        listCard.addView(tv(getString(R.string.tx_title), 15, R.color.ink_text, true));
        List<Expense> rows = db.expensesBetween(from, to);
        int shown = 0;
        for (int i = 0; i < rows.size() && shown < 20; i++) {
            Expense e = rows.get(i);
            if (e.isMovement()) {
                continue;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));
            LinearLayout text = new LinearLayout(this);
            text.setOrientation(LinearLayout.VERTICAL);
            text.addView(tv(e.categoryLabel(), 14, R.color.ink_text, true));
            String sub = e.note == null || e.note.length() == 0 ? e.method : e.note;
            text.addView(tv(sub, 11, R.color.muted, false));
            row.addView(text, new LinearLayout.LayoutParams(0, WRAP, 1f));
            boolean income = "in".equals(e.direction);
            row.addView(tv((income ? "+" : "-") + Fmt.money(e.amountCents) + " " + getString(R.string.egp),
                    13, MoneyColor.role(e), true));
            listCard.addView(row);
            shown++;
        }
        if (shown == 0) {
            listCard.addView(tv(getString(R.string.ov_empty), 12, R.color.muted, false));
        }
        content.addView(listCard);
    }


    /** The pill carries the choice; the sheet does the choosing, and nothing changes until the check. */
    private void openRangeSheet() {
        final Dialog sheet = new Dialog(this);
        sheet.requestWindowFeature(Window.FEATURE_NO_TITLE);
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_card);
        box.setPadding(dp(16), dp(14), dp(16), dp(18));
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        pendingFrom = ovFrom();
        pendingTo = ovTo();
        pendingText = ovLabel();
        calMonth = Calendar.getInstance();
        calMonth.setTimeInMillis(pendingFrom);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView cancel = tv("\u00d7", 20, R.color.ink_text, false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sheet.dismiss();
            }
        });
        TextView title = tv(getString(R.string.ov_pick_range), 16, R.color.ink_text, true);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        tp.setMargins(dp(10), 0, dp(10), 0);
        TextView apply = tv("\u2713", 18, R.color.ink_bg, true);
        apply.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(getResources().getColor(R.color.accent));
        apply.setBackground(circle);
        head.addView(cancel, new LinearLayout.LayoutParams(dp(34), dp(34)));
        head.addView(title, tp);
        head.addView(apply, new LinearLayout.LayoutParams(dp(38), dp(38)));
        box.addView(head);

        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams qp = new LinearLayout.LayoutParams(MATCH, WRAP);
        qp.topMargin = dp(12);
        quick.setLayoutParams(qp);
        box.addView(quick);

        final LinearLayout cal = new LinearLayout(this);
        cal.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(MATCH, WRAP);
        cp.topMargin = dp(10);
        cal.setLayoutParams(cp);
        box.addView(cal);

        int[] quickLabels = {R.string.ov_7days, R.string.ov_this_month, R.string.ov_year, R.string.ov_all_history};
        for (int i = 0; i < quickLabels.length; i++) {
            final int which = i;
            TextView chip = tv(getString(quickLabels[i]), 11, R.color.muted, false);
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setPadding(dp(10), dp(7), dp(10), dp(7));
            LinearLayout.LayoutParams qcp = new LinearLayout.LayoutParams(0, WRAP, 1f);
            qcp.setMargins(dp(3), 0, dp(3), 0);
            chip.setLayoutParams(qcp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Calendar c = Calendar.getInstance();
                    long now = c.getTimeInMillis();
                    if (which == 0) {
                        pendingFrom = now - 7L * 86400000L;
                        pendingTo = now;
                    } else if (which == 1) {
                        c.set(Calendar.DAY_OF_MONTH, 1);
                        Plans.zeroTime(c);
                        pendingFrom = c.getTimeInMillis();
                        pendingTo = now;
                    } else if (which == 2) {
                        c.set(Calendar.DAY_OF_YEAR, 1);
                        Plans.zeroTime(c);
                        pendingFrom = c.getTimeInMillis();
                        pendingTo = now;
                    } else {
                        pendingFrom = 0L;
                        pendingTo = now;
                    }
                    pendingText = getString(quickLabels[which]);
                    calMonth = Calendar.getInstance();
                    calMonth.setTimeInMillis(pendingFrom > 0 ? pendingFrom : now);
                    drawCalendar(cal, sheet);
                }
            });
            quick.addView(chip);
        }

        drawCalendar(cal, sheet);

        apply.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ovFrom = pendingFrom;
                ovTo = pendingTo;
                ovText = pendingText;
                sheet.dismiss();
                render();
            }
        });

        sheet.setContentView(box);
        Window w = sheet.getWindow();
        if (w != null) {
            w.setLayout(MATCH, WRAP);
            w.setGravity(Gravity.BOTTOM);
            w.setBackgroundDrawable(new ColorDrawable(0x00000000));
        }
        sheet.show();
    }

    private void drawCalendar(final LinearLayout cal, final Dialog sheet) {
        cal.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = tv("\u2039", 18, R.color.muted, false);
        prev.setGravity(Gravity.CENTER);
        prev.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calMonth.add(Calendar.MONTH, -1);
                drawCalendar(cal, sheet);
            }
        });
        TextView next = tv("\u203a", 18, R.color.muted, false);
        next.setGravity(Gravity.CENTER);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                calMonth.add(Calendar.MONTH, 1);
                drawCalendar(cal, sheet);
            }
        });
        TextView month = tv(new SimpleDateFormat("MMMM yyyy", new Locale("ar", "EG")).format(calMonth.getTime()),
                13, R.color.ink_text, true);
        month.setGravity(Gravity.CENTER);
        head.addView(prev, new LinearLayout.LayoutParams(dp(30), dp(30)));
        head.addView(month, new LinearLayout.LayoutParams(0, WRAP, 1f));
        head.addView(next, new LinearLayout.LayoutParams(dp(30), dp(30)));
        cal.addView(head);

        String[] week = {"س", "ح", "ن", "ث", "ر", "خ", "ج"};
        LinearLayout wk = new LinearLayout(this);
        wk.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < week.length; i++) {
            TextView t = tv(week[i], 11, R.color.muted, false);
            t.setGravity(Gravity.CENTER);
            wk.addView(t, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        cal.addView(wk);

        Calendar c = (Calendar) calMonth.clone();
        c.set(Calendar.DAY_OF_MONTH, 1);
        int offset = (c.get(Calendar.DAY_OF_WEEK) + 1) % 7;
        int max = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < offset; i++) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(34), 1f));
        }
        int col = offset;
        for (int d = 1; d <= max; d++) {
            if (col % 7 == 0) {
                cal.addView(row);
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
            }
            Calendar dayCal = (Calendar) calMonth.clone();
            dayCal.set(Calendar.DAY_OF_MONTH, d);
            Plans.zeroTime(dayCal);
            final long start = dayCal.getTimeInMillis();
            final long end = start + 86400000L - 1;
            boolean on = pendingFrom == start;
            TextView t = tv(String.valueOf(d), 13, on ? R.color.accent : R.color.ink_text, on);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, dp(34), 1f));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pendingFrom = start;
                    pendingTo = end;
                    pendingText = new SimpleDateFormat("d MMM yyyy", new Locale("ar", "EG")).format(new java.util.Date(start));
                    drawCalendar(cal, sheet);
                }
            });
            row.addView(t);
            col++;
        }
        for (int i = col; i % 7 != 0; i++) {
            row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(34), 1f));
        }
        cal.addView(row);
    }

    /** The list and the picture always cover the same period. */
    /** This period against the one just before it, in one line over the chart. */
    private String vsLine(long from, long to) {
        long span = Math.max(1L, to - from);
        long now = db.sumBetween(from, to, "out");
        long before = db.sumBetween(from - span, from - 1, "out");
        if (before <= 0) {
            return getString(R.string.ov_vs_new, Fmt.money(now));
        }
        long pct = Math.round((now - before) * 100.0 / before);
        return getString(R.string.ov_vs_fmt, Fmt.money(now), Fmt.money(before),
                Fmt.digits((pct > 0 ? "+" : "") + pct + "%"));
    }

    /**
     * A chart is geometry, so it wants a float; the figure it draws is piastres, so it is read as
     * a long and turned into a float once, at the end. Reading the amount itself as a float is
     * how a piastre goes missing.
     */
    private static float centsAsFloat(String cents) {
        try {
            return (float) Long.parseLong(cents.trim());
        } catch (Exception e) {
            return 0f;
        }
    }

    private void fillChart(Chart chart, long from, long to) {
        List<String[]> byCat = db.topCategoriesBetween(from, to, 6);
        float[] values;
        int[] colors;
        if (ovMode == Chart.PIE) {
            values = new float[byCat.size()];
            colors = new int[byCat.size()];
            for (int i = 0; i < byCat.size(); i++) {
                values[i] = centsAsFloat(byCat.get(i)[1]);
                colors[i] = Icons.COLORS[i % Icons.COLORS.length];
            }
        } else {
            List<String[]> byDay = (to - from) > 62L * 86400000L
                    ? db.spendByMonthBetween(from, to) : db.spendByDayBetween(from, to);
            values = new float[byDay.size()];
            colors = new int[byDay.size()];
            for (int i = 0; i < byDay.size(); i++) {
                values[i] = centsAsFloat(byDay.get(i)[1]);
                colors[i] = getColor(R.color.accent);
            }
        }
        chart.setData(values, colors, ovMode);
    }

    private TextView ovButton(String text, int id, boolean on, View.OnClickListener click) {
        TextView t = tv(text, 12, on ? R.color.ink_bg : R.color.muted, true);
        t.setId(id);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(on ? R.drawable.bg_button : R.drawable.bg_chip);
        t.setPadding(0, dp(8), 0, dp(8));
        t.setOnClickListener(click);
        return t;
    }

    // ------------------------------------------------------------------ parts

    private long monthStart() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.DAY_OF_MONTH, 1);
        Plans.zeroTime(c);
        return c.getTimeInMillis();
    }

    private TextView tabButton(String text) {
        TextView t = tv(text, 14, R.color.muted, true);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setPadding(0, dp(10), 0, dp(10));
        return t;
    }

    private TextView chip(String text, int colorRes) {
        TextView t = tv(text, 13, colorRes, true);
        t.setBackgroundResource(R.drawable.bg_chip);
        t.setPadding(dp(12), dp(6), dp(12), dp(6));
        t.setTextColor(getResources().getColor(colorRes));
        return t;
    }

    /** One figure with its label, a third of the row. */
    private LinearLayout statCell(String label, String value) {
        return statCell(label, value, true);
    }

    private LinearLayout statCell(String label, String value, boolean withCurrency) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setLayoutParams(new LinearLayout.LayoutParams(0, WRAP, 1f));
        cell.addView(tv(label, 11, R.color.muted, false));
        cell.addView(tv(withCurrency ? value + " " + getString(R.string.egp) : value,
                15, R.color.ink_text, true));
        return cell;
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
        c.addView(wideButton(button, click));
        return c;
    }

    private TextView wideButton(String text, View.OnClickListener click) {
        TextView b = tv(text + " +", 15, R.color.ink_bg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackgroundResource(R.drawable.bg_button);
        b.setPadding(0, dp(12), 0, dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private ProgressBar bar(long value, long max) {
        ProgressBar p = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        p.setProgressDrawable(getResources().getDrawable(R.drawable.progress_plan));
        p.setMax(1000);
        int progress = max <= 0 ? 0 : (int) Math.min(1000, Math.round(value * 1000.0 / max));
        p.setProgress(progress);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(8));
        lp.topMargin = dp(8);
        lp.bottomMargin = dp(6);
        p.setLayoutParams(lp);
        return p;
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

    private EditText moneyInput(String hint, long cents) {
        EditText in = new EditText(this);
        in.setId(R.id.plan_amount_input);
        in.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        in.setHint(hint);
        in.setBackgroundResource(R.drawable.bg_input);
        in.setPadding(dp(14), dp(12), dp(14), dp(12));
        in.setTextColor(getResources().getColor(R.color.ink_text));
        in.setHintTextColor(getResources().getColor(R.color.muted));
        if (cents > 0) {
            in.setText(Fmt.moneyPlain(cents).replace(",", ""));
        }
        return in;
    }

    private LinearLayout dialogBox(EditText in) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        box.setPadding(dp(20), dp(12), dp(20), dp(4));
        box.addView(in, new LinearLayout.LayoutParams(MATCH, WRAP));
        return box;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
