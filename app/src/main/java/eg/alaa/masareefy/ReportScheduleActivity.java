package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.EnumMap;
import java.util.Locale;

public class ReportScheduleActivity extends Activity {
    private final EnumMap<ReportSchedule.Rule, Switch> toggles = new EnumMap<>(ReportSchedule.Rule.class);
    private final EnumMap<ReportSchedule.Rule, Integer> choices = new EnumMap<>(ReportSchedule.Rule.class);
    private static final Locale AR = new Locale("ar", "EG");

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Fonts.load(this);
        LinearLayout root = Ui.page(this);
        Ui.add(root, Ui.title(this, "مواعيد التقرير"), 0);
        Ui.add(root, Ui.muted(this, "ينفع تشغّل أكتر من موعد. لما تفتح مصروفي هتلاقي التقرير جاهز للمشاركة، ومش هيتبعت لوحده."), 6);
        try (ExpenseDb db = new ExpenseDb(this)) {
            for (ReportSchedule.Rule rule : ReportSchedule.Rule.values()) {
                LinearLayout card = Ui.card(this);
                Switch toggle = new Switch(this);
                toggle.setText(rule.label);
                toggle.setTextColor(getColor(R.color.ink_text));
                toggle.setMinHeight(Ui.dp(this, 48));
                toggle.setChecked(ReportSchedule.enabled(db, rule));
                toggles.put(rule, toggle);
                Ui.add(card, toggle, 0);
                if (rule == ReportSchedule.Rule.PAYDAY) {
                    String next = new SimpleDateFormat("d MMMM", AR).format(
                            ReportSchedule.nearest(db, rule, Calendar.getInstance(), true).getTime());
                    Ui.add(card, Ui.muted(this, "حسب يوم القبض بعد ترحيل الإجازات. أقرب موعد: " + next), 3);
                } else {
                    String[] labels;
                    if (rule == ReportSchedule.Rule.MONTHLY) {
                        labels = new String[31];
                        for (int i = 0; i < labels.length; i++) labels[i] = Fmt.digits(Integer.toString(i + 1));
                        Ui.add(card, Ui.muted(this, "لو اليوم مش موجود في الشهر، الموعد يبقى آخر يوم فيه."), 3);
                    } else {
                        labels = new String[]{"الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"};
                    }
                    choices.put(rule, ReportSchedule.choice(db, rule));
                    TextView pick = Ui.ghost(this, labels[choices.get(rule) - 1], null);
                    pick.setMinHeight(Ui.dp(this, 48));
                    pick.setOnClickListener(v -> new Dialogs.ThemedBuilder(this)
                            .setTitle(rule.label)
                            .setSingleChoiceItems(labels, choices.get(rule) - 1, (dialog, position) -> {
                                choices.put(rule, position + 1);
                                pick.setText(labels[position]);
                                dialog.dismiss();
                            }).setNegativeButton(R.string.cancel, null).show());
                    pick.setEnabled(toggle.isChecked());
                    pick.setAlpha(toggle.isChecked() ? 1f : 0.55f);
                    toggle.setOnCheckedChangeListener((v, on) -> {
                        pick.setEnabled(on);
                        pick.setAlpha(on ? 1f : 0.55f);
                    });
                    Ui.add(card, pick, 3);
                }
                Ui.add(root, card, 10);
            }
        }
        Ui.add(root, Ui.primary(this, "احفظ المواعيد", v -> persist()), 12);
        Fonts.apply(root);
    }

    private void persist() {
        try (ExpenseDb db = new ExpenseDb(this)) {
            Calendar now = Calendar.getInstance();
            for (ReportSchedule.Rule rule : ReportSchedule.Rule.values()) {
                ReportSchedule.save(db, rule, toggles.get(rule).isChecked(),
                        choices.getOrDefault(rule, 1), now);
            }
        }
        setResult(RESULT_OK);
        finish();
    }
}
