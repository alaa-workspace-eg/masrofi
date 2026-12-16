package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.LinearLayout;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

final class ReportReminder {
    private ReportReminder() {}

    static void show(Activity host, ExpenseDb db, LinearLayout holder) {
        if (holder == null) return;
        List<ReportSchedule.Due> due = ReportSchedule.due(db, Calendar.getInstance());
        holder.removeAllViews();
        holder.setVisibility(due.isEmpty() ? View.GONE : View.VISIBLE);
        if (due.isEmpty()) return;
        LinearLayout card = Ui.card(host);
        Ui.add(card, Ui.strong(host, "جه ميعاد التقرير"), 0);
        SimpleDateFormat date = new SimpleDateFormat("d MMMM", new Locale("ar", "EG"));
        for (ReportSchedule.Due item : due) {
            Ui.add(card, Ui.muted(host, item.rule.label + " · " + date.format(item.day.getTime())), 2);
        }
        Ui.add(card, Ui.primary(host, "افتح التقارير", v ->
                host.startActivity(new Intent(host, HarvestActivity.class))), 8);
        Ui.add(card, Ui.ghost(host, "إخفاء التذكير ده", v -> {
            ReportSchedule.dismiss(db, due);
            show(host, db, holder);
        }), 5);
        holder.addView(card);
        Fonts.apply(holder);
    }
}
