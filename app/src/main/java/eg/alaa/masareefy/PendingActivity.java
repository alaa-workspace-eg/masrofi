package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * حاجات محتاجة تأكيد: the bank messages that were read but not believed yet, on a screen of their
 * own.
 *
 * The queue used to be drawn on the home screen and it swallowed it: a week of bank messages and
 * there was no home left under them. Home now carries one row with the count, and the queue lives
 * here where it can be as long as it needs to be.
 */
public class PendingActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout list;
    private TextView empty;
    private TextView count;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "home");
        root.addView(Ui.title(this, getString(R.string.pending_screen_title)));
        Ui.add(root, Ui.muted(this, getString(R.string.pending_screen_intro)), 8);

        count = Ui.muted(this, "");
        Ui.add(root, count, 6);

        empty = Ui.muted(this, getString(R.string.pending_empty));
        Ui.add(root, empty, 16);

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        Ui.add(root, list, 12);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onDestroy() {
        if (db != null) {
            db.close();
        }
        super.onDestroy();
    }

    private void render() {
        if (list == null) {
            return;
        }
        int n = db.pendingList().size();
        boolean any = n > 0;
        if (count != null) {
            count.setText(n == 0 ? "" : getString(R.string.pending_screen_count,
                    Fmt.digits(String.valueOf(n))));
        }
        empty.setVisibility(any ? View.GONE : View.VISIBLE);
        list.setVisibility(any ? View.VISIBLE : View.GONE);
        // PendingCard draws the queue and calls back here after every change, so the empty line and
        // the list always agree with what is in the database.
        // SHOTS ONLY: what the queue would look like grouped by merchant, one row per group with
        // a count. Not a working screen: pressing a row does nothing here.
        list.removeAllViews();
        java.util.LinkedHashMap<String, java.util.List<PendingExpense>> groups =
                new java.util.LinkedHashMap<String, java.util.List<PendingExpense>>();
        for (PendingExpense p : db.pendingList()) {
            String key = p.merchant == null || p.merchant.trim().length() == 0
                    ? (p.payee == null || p.payee.trim().length() == 0
                            ? getString(R.string.pending_unknown_merchant) : p.payee.trim())
                    : p.merchant.trim();
            java.util.List<PendingExpense> g = groups.get(key);
            if (g == null) {
                g = new java.util.ArrayList<PendingExpense>();
                groups.put(key, g);
            }
            g.add(p);
        }
        for (java.util.Map.Entry<String, java.util.List<PendingExpense>> e : groups.entrySet()) {
            long sum = 0;
            for (PendingExpense p : e.getValue()) {
                sum += p.amountCents;
            }
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.bg_card);
            row.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            row.setLayoutParams(lp);
            row.addView(Ui.strong(this, e.getKey()));
            row.addView(Ui.muted(this, getString(R.string.pending_group_count,
                    Fmt.digits(String.valueOf(e.getValue().size())))
                    + " · " + Fmt.money(sum) + " " + getString(R.string.egp)));
            list.addView(row);
        }
    }
}
