package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Calendar;
import java.util.List;

/**
 * The audit, on screen: the same figures computed twice, and what happens when they disagree.
 *
 * A disagreement with a written rule behind it says which rule decided. A disagreement with no
 * rule says «مش عارف» and shows both figures, because a guess here would be the app lying with
 * confidence.
 */
public class AuditActivity extends Activity {

    private ExpenseDb db;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(getResources().getColor(R.color.ink_bg));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        scroll.addView(root);
        setContentView(scroll);
        // The bar every other library screen has: without it this screen dead-ends and the only
        // way out is the system back button.
        Ui.navBar(this, "library");

        root.addView(Ui.title(this, getString(R.string.audit_title)));
        Ui.add(root, Ui.muted(this, getString(R.string.audit_intro)), 10);

        Calendar c = Calendar.getInstance();
        long to = c.getTimeInMillis();
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        long from = c.getTimeInMillis();

        List<Audit.Figure> figures = Audit.run(this, from, to);
        for (int i = 0; i < figures.size(); i++) {
            Audit.Figure f = figures.get(i);
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_card);
            card.setPadding(pad, pad, pad, pad);
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

            TextView name = new TextView(this);
            name.setText(f.name);
            name.setTextSize(15);
            name.setTextColor(getResources().getColor(R.color.ink_text));
            Fonts.markBold(name);
            card.addView(name);

            TextView app = new TextView(this);
            app.setText(getString(R.string.audit_app_side, Fmt.money(f.app), getString(R.string.egp)));
            app.setTextSize(12);
            app.setTextColor(getResources().getColor(R.color.muted));
            card.addView(app);

            TextView audit = new TextView(this);
            audit.setText(getString(R.string.audit_second_side, Fmt.money(f.audit), getString(R.string.egp)));
            audit.setTextSize(12);
            audit.setTextColor(getResources().getColor(R.color.muted));
            card.addView(audit);

            TextView verdict = new TextView(this);
            String line = f.verdict();
            if (f.ruleDecides()) {
                line = line + " · " + f.rule;
            }
            verdict.setText(line);
            verdict.setTextSize(13);
            verdict.setTextColor(getResources().getColor(
                    f.agree() ? R.color.ink_text : R.color.accent));
            card.addView(verdict);

            Ui.add(root, card, 10);
        }
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }
}
