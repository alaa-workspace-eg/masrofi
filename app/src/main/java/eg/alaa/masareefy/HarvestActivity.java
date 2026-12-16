package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** حصاد شهرك: what came in, what went out, and where the money actually went. */
public class HarvestActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout body;
    private LinearLayout chips;
    private LinearLayout reports;
    private int back;
    private final SimpleDateFormat monthName = new SimpleDateFormat("MMMM yyyy", new Locale("ar", "EG"));

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "حصاد شهرك"));
        chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        Ui.add(root, chips, 12);
        reports = new LinearLayout(this);
        reports.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, reports, 10);
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, body, 4);
        buildChips();
        render();
        Fonts.apply(getWindow().getDecorView());
    }

    @Override protected void onResume() {
        super.onResume();
        renderReports();
    }

    private void renderReports() {
        if (reports == null) return;
        reports.removeAllViews();
        Calendar month = Calendar.getInstance();
        month.add(Calendar.MONTH, -back);
        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.strong(this, "تقرير " + monthName.format(month.getTime())), 0);
        Ui.add(card, Ui.primary(this, "ابعت التقرير", view ->
                ReportShare.month(this, (TextView) view, month)), 8);
        Ui.add(card, Ui.ghost(this, "مواعيد التقرير", view ->
                startActivity(new Intent(this, ReportScheduleActivity.class))), 6);
        reports.addView(card);
        for (ReportSchedule.Due due : ReportSchedule.due(db, Calendar.getInstance())) {
            ReportSchedule.Period period = ReportSchedule.period(db, due);
            Calendar last = (Calendar) period.end.clone();
            last.add(Calendar.DATE, -1);
            SimpleDateFormat date = new SimpleDateFormat("d MMMM", new Locale("ar", "EG"));
            LinearLayout scheduled = Ui.card(this);
            Ui.add(scheduled, Ui.strong(this, due.rule.label), 0);
            Ui.add(scheduled, Ui.muted(this, date.format(period.start.getTime()) + " لحد "
                    + date.format(last.getTime())), 4);
            Ui.add(scheduled, Ui.primary(this, "ابعت تقرير الموعد", v ->
                    ReportShare.scheduled(this, (TextView) v, due)), 6);
            Ui.add(reports, scheduled, 8);
        }
        Fonts.apply(reports);
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void buildChips() {
        chips.removeAllViews();
        Calendar now = Calendar.getInstance();
        String[] labels = new String[6];
        for (int i = 0; i < labels.length; i++) {
            Calendar m = (Calendar) now.clone();
            m.add(Calendar.MONTH, -i);
            labels[i] = monthName.format(m.getTime());
        }
        Ui.add(chips, Ui.ghost(this, "الشهر: " + labels[back], v ->
                new Dialogs.ThemedBuilder(this).setTitle("اختار الشهر")
                        .setSingleChoiceItems(labels, back, (dialog, which) -> {
                            back = which;
                            buildChips();
                            render();
                            dialog.dismiss();
                        }).setNegativeButton(R.string.cancel, null).show()), 0);
    }

    private void render() {
        renderReports();
        body.removeAllViews();
        Calendar start = Calendar.getInstance();
        start.add(Calendar.MONTH, -back);
        start.set(Calendar.DAY_OF_MONTH, 1);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.MONTH, 1);

        List<Expense> all = db.expensesSince(start.getTimeInMillis());
        long in = 0, out = 0;
        Map<String, Long> byCat = new HashMap<String, Long>();
        Map<Integer, Long> byDay = new HashMap<Integer, Long>();
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            if (e.createdAt < start.getTimeInMillis() || e.createdAt >= end.getTimeInMillis()) {
                continue;
            }
            if ("refund".equals(e.kind)) out -= e.amountCents;
            if (e.isMovement() || e.isNonIncomeCredit()) {
                continue;
            }
            if ("in".equals(e.direction)) {
                in += e.amountCents;
                continue;
            }
            out += e.amountCents;
            for (Map.Entry<String, Long> part : e.allocations().entrySet()) {
                String cat = android.text.TextUtils.isEmpty(part.getKey()) ? "أخرى" : part.getKey();
                byCat.merge(cat, part.getValue(), Long::sum);
            }
            Calendar d = Calendar.getInstance();
            d.setTimeInMillis(e.createdAt);
            Integer key = Integer.valueOf(d.get(Calendar.DAY_OF_MONTH));
            Long dc = byDay.get(key);
            byDay.put(key, Long.valueOf(dc == null ? e.amountCents : dc.longValue() + e.amountCents));
        }

        Ui.add(body, Ui.muted(this, monthName.format(start.getTime())), 12);
        Ui.add(body, Ui.figures(this,
                new String[]{Fmt.money(in), Fmt.money(out), Fmt.money(in - out)},
                new String[]{"دخل", "مصروف", "الصافي"}), 8);

        List<Map.Entry<String, Long>> sorted = new ArrayList<Map.Entry<String, Long>>(byCat.entrySet());
        java.util.Collections.sort(sorted, new java.util.Comparator<Map.Entry<String, Long>>() {
            @Override
            public int compare(Map.Entry<String, Long> a, Map.Entry<String, Long> b) {
                return b.getValue().compareTo(a.getValue());
            }
        });
        LinearLayout card = Ui.card(this);
        Ui.add(card, Ui.strong(this, "فلوسك راحت فين"), 0);
        if (sorted.isEmpty()) {
            Ui.add(card, Ui.muted(this, "مفيش مصاريف مسجلة في الشهر ده."), 10);
        }
        for (int i = 0; i < sorted.size() && i < 6; i++) {
            Map.Entry<String, Long> e = sorted.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView n = Ui.line(this, e.getKey(), 14, getResources().getColor(R.color.ink_text));
            row.addView(n, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
            int pct = out <= 0 ? 0 : Math.round(e.getValue().longValue() * 100f / out);
            row.addView(Ui.muted(this, Fmt.digits(pct + "%")));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
            rlp.topMargin = Ui.dp(this, 10);
            row.setLayoutParams(rlp);
            TextView amt = Ui.strong(this, Fmt.money(e.getValue().longValue()));
            LinearLayout wrap = new LinearLayout(this);
            wrap.setOrientation(LinearLayout.VERTICAL);
            wrap.addView(row);
            amt.setGravity(android.view.Gravity.END);
            wrap.addView(amt);
            card.addView(wrap, rlp);
        }
        Ui.add(body, card, 14);

        int bestDay = 0;
        long best = 0;
        for (Map.Entry<Integer, Long> e : byDay.entrySet()) {
            if (e.getValue().longValue() > best) {
                best = e.getValue().longValue();
                bestDay = e.getKey().intValue();
            }
        }
        LinearLayout dayCard = Ui.card(this);
        Ui.add(dayCard, Ui.strong(this, "أكبر يوم"), 0);
        Ui.add(dayCard, Ui.muted(this, bestDay == 0 ? "مفيش يوم واضح لسه"
                : "يوم " + bestDay + " بـ " + Fmt.money(best) + " ج.م"), 6);
        Ui.add(body, dayCard, 12);

        Ui.add(body, Ui.muted(this, "الأرقام دي من اللي إنت مسجّله بس. اللي مش مسجل مش محسوب."), 14);
    }
}
