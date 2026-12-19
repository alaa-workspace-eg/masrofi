package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * المكتبة: every tool that is not a daily screen, grouped the way he asked for it. Sections with a
 * count, and a grid of tiles three across. A tile exists only for a screen that exists: the tools
 * on his list that are not built yet have no tile, so the page never offers something that is not
 * there.
 */
public class LibraryActivity extends Activity {

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;
    private static final int COLS = 3;

    /** One tool: where it goes, what it is called, and the mark on its tile. */
    private static class Tile {
        final int label;
        final int icon;
        final Class<?> target;
        final String action;

        Tile(int label, int icon, Class<?> target, String action) {
            this.label = label;
            this.icon = icon;
            this.target = target;
            this.action = action;
        }
    }

    /** A group of tools, with the colour its header chip and its tiles are drawn in. */
    private static class Section {
        final int title;
        final int icon;
        final int color;
        final List<Tile> tiles = new ArrayList<Tile>();

        Section(int title, int icon, int color) {
            this.title = title;
            this.icon = icon;
            this.color = color;
        }
    }

    private final List<Section> sections = new ArrayList<Section>();
    private LinearLayout body;
    private String query = "";

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        build();

        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        scroller.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setPadding(dp(16), dp(16), dp(16), dp(96)); // clear of the bottom bar
        scroller.addView(root, new ScrollView.LayoutParams(MATCH, WRAP));

        TextView title = new TextView(this);
        title.setText(R.string.library_title);
        title.setTextSize(26);
        title.setTextColor(getResources().getColor(R.color.ink_text));
        Fonts.markBold(title);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText(Fmt.count(this, R.string.library_sub, Integer.valueOf(countTiles())));
        sub.setTextSize(12);
        sub.setTextColor(getResources().getColor(R.color.muted));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        subLp.topMargin = dp(2);
        root.addView(sub, subLp);

        EditText search = new EditText(this);
        search.setId(R.id.library_search);
        search.setHint(R.string.library_search_hint);
        search.setSingleLine(true);
        search.setTextSize(13);
        search.setTextColor(getResources().getColor(R.color.ink_text));
        search.setHintTextColor(getResources().getColor(R.color.muted));
        search.setBackgroundResource(R.drawable.bg_input);
        search.setPadding(dp(14), dp(11), dp(14), dp(11));
        search.setTextDirection(View.TEXT_DIRECTION_RTL);
        search.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        searchLp.topMargin = dp(12);
        root.addView(search, searchLp);
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                query = s == null ? "" : s.toString().trim();
                render();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        bodyLp.topMargin = dp(6);
        root.addView(body, bodyLp);

        setContentView(scroller);
        Ui.navBar(this, "library");
        Fonts.apply(scroller);
        render();
    }

    /** The tools, grouped. Order is the order he sees them in. */
    private void build() {
        Section monthly = new Section(R.string.lib_monthly, R.drawable.ic_bill, 0xFFC4622D);
        monthly.tiles.add(new Tile(R.string.recurring_title, R.drawable.ic_subs, RecurringActivity.class, null));
        monthly.tiles.add(new Tile(R.string.pay_title, R.drawable.ic_bill, PaymentsActivity.class, null));
        monthly.tiles.add(new Tile(R.string.income_title, R.drawable.ic_salary, IncomeActivity.class, null));
        monthly.tiles.add(new Tile(R.string.cycle_title, R.drawable.ic_check, CycleActivity.class, null));
        monthly.tiles.add(new Tile(R.string.plan_title, R.drawable.ic_bars, PlanActivity.class, null));
        monthly.tiles.add(new Tile(R.string.rosca_title, R.drawable.ic_gift, RoscaActivity.class, null));
        monthly.tiles.add(new Tile(R.string.loans_title, R.drawable.ic_transfer, LoansActivity.class, null));
        sections.add(monthly);

        Section analysis = new Section(R.string.lib_analysis, R.drawable.ic_bars, 0xFF7A5BD6);
        analysis.tiles.add(new Tile(R.string.harvest_title, R.drawable.ic_invest, HarvestActivity.class, null));
        analysis.tiles.add(new Tile(R.string.calendar_title, R.drawable.ic_calendar, CalendarActivity.class, null));
        sections.add(analysis);

        Section money = new Section(R.string.lib_money, R.drawable.ic_bank, 0xFF2F6FED);
        money.tiles.add(new Tile(R.string.accounts_title, R.drawable.ic_bank, AccountsActivity.class, null));
        money.tiles.add(new Tile(R.string.sms_settings_title, R.drawable.ic_sliders, SmsSettingsActivity.class, null));
        money.tiles.add(new Tile(R.string.read_sms_title, R.drawable.ic_bell, ReadBankSmsActivity.class, null));
        sections.add(money);

        Section tools = new Section(R.string.lib_tools, R.drawable.ic_gear, 0xFF8A7A6B);
        tools.tiles.add(new Tile(R.string.categories_title, R.drawable.ic_grid, CategoryActivity.class, null));
        tools.tiles.add(new Tile(R.string.assistant_title, R.drawable.ic_spark, MainActivity.class, "aura"));
        tools.tiles.add(new Tile(R.string.receipts_title, R.drawable.ic_other, ReceiptsActivity.class, null));
        tools.tiles.add(new Tile(R.string.menu_merchant_rules, R.drawable.ic_work, MainActivity.class, "rules"));
        tools.tiles.add(new Tile(R.string.menu_export, R.drawable.ic_arrow_up, MainActivity.class, "export"));
        tools.tiles.add(new Tile(R.string.backup_title, R.drawable.ic_arrow_down, BackupActivity.class, null));
        tools.tiles.add(new Tile(R.string.audit_menu, R.drawable.ic_sliders, AuditActivity.class, null));
        tools.tiles.add(new Tile(R.string.settings_title, R.drawable.ic_gear, SettingsActivity.class, null));
        sections.add(tools);
    }

    private int countTiles() {
        int n = 0;
        for (Section s : sections) {
            n += s.tiles.size();
        }
        return n;
    }

    private void render() {
        if (body == null) {
            return;
        }
        body.removeAllViews();
        boolean any = false;
        for (Section s : sections) {
            List<Tile> shown = matching(s);
            if (shown.isEmpty()) {
                continue;
            }
            any = true;
            body.addView(header(s, shown.size()));
            body.addView(grid(shown, s.color));
        }
        if (!any) {
            TextView none = new TextView(this);
            none.setText(R.string.library_no_match);
            none.setTextSize(13);
            none.setTextColor(getResources().getColor(R.color.muted));
            none.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
            lp.topMargin = dp(24);
            body.addView(none, lp);
        }
        Fonts.apply(body);
    }

    private List<Tile> matching(Section s) {
        if (query.length() == 0) {
            return s.tiles;
        }
        List<Tile> out = new ArrayList<Tile>();
        for (Tile t : s.tiles) {
            if (getString(t.label).contains(query)) {
                out.add(t);
            }
        }
        return out;
    }

    /** The section line: its mark, its name, and how many tools are under it. */
    private View header(Section s, int count) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);

        // The mark leads the line at the right edge, the name follows it, and the count sits
        // alone at the far end, the way the reference lays a section line out.
        row.addView(chip(s.icon, s.color));

        TextView name = new TextView(this);
        name.setText(s.title);
        name.setTextSize(15);
        name.setTextColor(getResources().getColor(R.color.ink_text));
        Fonts.markBold(name);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(0, WRAP, 1f);
        row.addView(name, nlp);

        TextView countView = new TextView(this);
        countView.setText(Fmt.count(this, R.string.lib_tool_count, Integer.valueOf(count)));
        countView.setTextSize(11);
        countView.setTextColor(getResources().getColor(R.color.muted));
        row.addView(countView);
        return row;
    }

    private View chip(int icon, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(9));
        bg.setColor(color);
        box.setBackground(bg);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(0xFFFFFFFF);
        box.addView(iv, new LinearLayout.LayoutParams(dp(17), dp(17)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(28), dp(28));
        lp.setMarginEnd(dp(10));
        box.setLayoutParams(lp);
        return box;
    }

    /** Tiles three across, in rows, each its own rounded square with the label under it. */
    private View grid(List<Tile> tiles, int color) {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setLayoutParams(new LinearLayout.LayoutParams(MATCH, WRAP));
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % COLS == 0) {
                row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(MATCH, WRAP);
                rlp.bottomMargin = dp(12);
                row.setLayoutParams(rlp);
                column.addView(row);
            }
            row.addView(tile(tiles.get(i), color), new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        for (int i = tiles.size() % COLS; i != 0 && i < COLS; i++) {
            View spacer = new View(this);
            row.addView(spacer, new LinearLayout.LayoutParams(0, WRAP, 1f));
        }
        return column;
    }

    private View tile(final Tile t, int color) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout square = new LinearLayout(this);
        square.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dp(16));
        bg.setColor(getResources().getColor(R.color.card2));
        bg.setStroke(1, getResources().getColor(R.color.stroke));
        square.setBackground(bg);
        ImageView iv = new ImageView(this);
        iv.setImageResource(t.icon);
        iv.setColorFilter(color);
        square.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(62), dp(62));
        box.addView(square, slp);

        TextView label = new TextView(this);
        label.setText(t.label);
        label.setTextSize(11);
        label.setTextColor(getResources().getColor(R.color.ink_text));
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(2);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, WRAP);
        llp.topMargin = dp(6);
        llp.leftMargin = dp(4);
        llp.rightMargin = dp(4);
        box.addView(label, llp);

        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(LibraryActivity.this, t.target);
                if (t.action != null) {
                    i.putExtra(MainActivity.EXTRA_ACTION, t.action);
                    if ("aura".equals(t.action)) {
                        i.putExtra("aura", true);
                    }
                    i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
                }
                startActivity(i);
            }
        });
        return box;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
