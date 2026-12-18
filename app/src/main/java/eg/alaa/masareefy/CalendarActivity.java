package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** تقويم مصروفاتك: a month at a glance, a day when he taps it. */
public class CalendarActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout body;
    private TextView monthLabel;
    private int back;
    private final SimpleDateFormat monthName = new SimpleDateFormat("MMMM yyyy", new Locale("ar", "EG"));
    private static final String[] DAYS = {"س", "ح", "ن", "ث", "ر", "خ", "ج"};

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "تقويم مصروفاتك"));

        LinearLayout nav = new LinearLayout(this);
        nav.setOrientation(LinearLayout.HORIZONTAL);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        TextView prev = Ui.ghost(this, "›", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                back++;
                render();
            }
        });
        TextView next = Ui.ghost(this, "‹", new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (back > 0) {
                    back--;
                    render();
                }
            }
        });
        monthLabel = Ui.strong(this, "");
        monthLabel.setGravity(Gravity.CENTER);
        nav.addView(prev);
        nav.addView(monthLabel, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        nav.addView(next);
        Ui.add(root, nav, 12);

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, body, 8);
        render();
        Fonts.apply(getWindow().getDecorView());
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void render() {
        body.removeAllViews();
        Calendar month = Calendar.getInstance();
        month.add(Calendar.MONTH, -back);
        month.set(Calendar.DAY_OF_MONTH, 1);
        month.set(Calendar.HOUR_OF_DAY, 0);
        month.set(Calendar.MINUTE, 0);
        month.set(Calendar.SECOND, 0);
        month.set(Calendar.MILLISECOND, 0);
        monthLabel.setText(monthName.format(month.getTime()));

        Calendar end = (Calendar) month.clone();
        end.add(Calendar.MONTH, 1);
        List<Expense> all = db.expensesSince(month.getTimeInMillis());
        final Map<Integer, Long> byDay = new HashMap<Integer, Long>();
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            if (e.createdAt < month.getTimeInMillis() || e.createdAt >= end.getTimeInMillis()) {
                continue;
            }
            if (e.isTransfer || "in".equals(e.direction)) {
                continue;
            }
            Calendar d = Calendar.getInstance();
            d.setTimeInMillis(e.createdAt);
            Integer key = Integer.valueOf(d.get(Calendar.DAY_OF_MONTH));
            Long cur = byDay.get(key);
            byDay.put(key, Long.valueOf(cur == null ? e.amountCents : cur.longValue() + e.amountCents));
        }

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 7; i++) {
            TextView t = Ui.muted(this, DAYS[i]);
            t.setGravity(Gravity.CENTER);
            head.addView(t, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
        }
        body.addView(head);

        int firstCol = month.get(Calendar.DAY_OF_WEEK) - 1;
        int days = month.getActualMaximum(Calendar.DAY_OF_MONTH);
        Calendar today = Calendar.getInstance();
        boolean thisMonth = today.get(Calendar.YEAR) == month.get(Calendar.YEAR)
                && today.get(Calendar.MONTH) == month.get(Calendar.MONTH);
        LinearLayout row = null;
        for (int i = 0; i < firstCol; i++) {
            if (row == null) {
                row = newRow();
            }
            row.addView(blank(), cellParams());
        }
        for (int day = 1; day <= days; day++) {
            if (row == null) {
                row = newRow();
            }
            row.addView(cell(day, byDay.get(Integer.valueOf(day)), thisMonth
                    && today.get(Calendar.DAY_OF_MONTH) == day), cellParams());
            if ((firstCol + day) % 7 == 0) {
                body.addView(row);
                row = null;
            }
        }
        if (row != null) {
            body.addView(row);
        }
        Ui.add(body, Ui.muted(this, "دوس على أي يوم تشوف مصاريفه."), 12);
    }

    private LinearLayout newRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP);
        lp.topMargin = Ui.dp(this, 6);
        r.setLayoutParams(lp);
        return r;
    }

    private LinearLayout.LayoutParams cellParams() {
        return new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1f);
    }

    private View blank() {
        return new View(this);
    }

    private View cell(final int day, Long cents, boolean isToday) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.setBackgroundResource(isToday ? R.drawable.bg_card2 : R.drawable.bg_card);
        TextView d = Ui.line(this, String.valueOf(day), 13,
                getResources().getColor(R.color.ink_text));
        d.setGravity(Gravity.CENTER);
        c.addView(d);
        if (cents != null && cents.longValue() > 0) {
            TextView a = Ui.line(this, Fmt.money(cents.longValue()), 9, getColor(R.color.ink_text));
            a.setGravity(Gravity.CENTER);
            c.addView(a);
        }
        int m = Ui.dp(this, 2);
        c.setPadding(m, m, m, m);
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDay(day);
            }
        });
        return c;
    }

    private void showDay(int day) {
        Calendar start = Calendar.getInstance();
        start.add(Calendar.MONTH, -back);
        start.set(Calendar.DAY_OF_MONTH, day);
        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);
        long from = start.getTimeInMillis();
        long to = from + 86400000L;
        List<Expense> all = db.expensesSince(from);
        List<String> lines = new ArrayList<String>();
        for (int i = 0; i < all.size(); i++) {
            Expense e = all.get(i);
            if (e.createdAt < from || e.createdAt >= to || e.isTransfer) {
                continue;
            }
            StringBuilder row = new StringBuilder();
            // A salary on this day is not a day of spending: say which way the money went instead
            // of listing an income next to the purchases as if it were one of them.
            row.append("in".equals(e.direction) ? "داخل" : "مصروف").append(" · ");
            row.append(e.category).append(" · ").append(Fmt.money(e.amountCents)).append(" ج.م");
            if (e.note != null && e.note.length() > 0) {
                row.append(" · ").append(e.note);
            }
            lines.add(row.toString());
        }
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle("يوم " + day)
                .setView(Ui.listBody(this, null, lines, lines.isEmpty()
                        ? "مفيش مصاريف مسجلة في اليوم ده." : null))
                .setPositiveButton("تمام", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        d.dismiss();
                    }
                })
                .create();
        dlg.show();
        Dialogs.style(dlg, true);
    }
}
