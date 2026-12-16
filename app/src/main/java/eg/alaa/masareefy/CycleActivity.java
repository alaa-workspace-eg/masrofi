package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;

/** دورة الشهر: the salary, the transfer to the card, the card payment, as a window he can watch. */
public class CycleActivity extends Activity {

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        ExpenseDb db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, "دورة الشهر"));
        Ui.add(root, Ui.muted(this,
                "بنشوف الشهر بيتكرر إزاي: المرتب، التحويل للكارت، وبعديهم السداد. اليوم بنعتبره نافذة مش يوم واحد."), 8);

        Calendar today = Calendar.getInstance();
        List<CycleEngine.Step> steps = CycleEngine.steps(db, today);
        db.close();

        for (int i = 0; i < steps.size(); i++) {
            final CycleEngine.Step s = steps.get(i);
            if (CycleEngine.late(s, today)) {
                TextView late = Ui.line(this, CycleEngine.lateLine(s, today), 13, getColor(R.color.warning_text));
                MoneyColor.warning(late);
                late.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
                Ui.add(root, late, 12);
            }
        }

        for (int i = 0; i < steps.size(); i++) {
            final CycleEngine.Step s = steps.get(i);
            LinearLayout card = Ui.card(this);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(android.view.Gravity.CENTER_VERTICAL);
            TextView name = Ui.strong(this, s.name);
            name.setTextSize(16);
            head.addView(name, new LinearLayout.LayoutParams(0, Ui.WRAP, 1f));
            boolean ok = s.doneThisMonth;
            head.addView(Ui.chip(this, ok ? "اتعمل الشهر ده" : "لسه", ok, getColor(R.color.accent)));
            card.addView(head);

            String when;
            if (CycleEngine.predictable(s)) {
                when = "غالبًا يوم " + s.day + " (بين " + CycleEngine.windowStart(s)
                        + " و" + CycleEngine.windowEnd(s) + ")";
            } else {
                when = "لسه مش واضح · اتكرر " + s.occurrences + " مرة (محتاج مرتين على الأقل)";
            }
            Ui.add(card, Ui.muted(this, when), 8);
            if (s.occurrences > 0) {
                Ui.add(card, Ui.muted(this, "آخر مبلغ: " + Fmt.money(s.lastAmount)
                        + " ج.م · ده تقدير من آخر مرة، مش توقع"), 4);
            }
            Ui.add(root, card, 12);
        }

        Ui.add(root, Ui.muted(this,
                "مفيش حاجة بتتسجل لوحدها. كل خطوة بتتسجل لما إنت تعملها أو تأكدها."), 16);
        Fonts.apply(getWindow().getDecorView());
    }
}
