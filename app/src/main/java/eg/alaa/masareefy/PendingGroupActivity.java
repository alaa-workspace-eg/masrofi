package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * One merchant's messages: what the queue row opened.
 *
 * Every line here is the same line the flat queue draws, with the same check and cross, so nothing
 * about confirming a payment changes because it is being read a level deeper. When the last line is
 * decided the screen closes itself and the queue behind it has one merchant fewer.
 */
public class PendingGroupActivity extends Activity {

    public static final String EXTRA_KEY = "group_key";

    private ExpenseDb db;
    private String key = "";
    private LinearLayout list;
    private TextView subtitle;
    private TextView empty;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        key = getIntent().getStringExtra(EXTRA_KEY) == null ? "" : getIntent().getStringExtra(EXTRA_KEY);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "home");
        root.addView(Ui.title(this, "الرسايل المستنية"));
        subtitle = Ui.muted(this, "");
        Ui.add(root, subtitle, 8);
        empty = Ui.muted(this, "مفيش رسايل مستنية من التاجر ده");
        Ui.add(root, empty, 16);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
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
        list.removeAllViews();
        List<PendingGroups.Group> groups = PendingGroups.of(db, db.pendingList());
        PendingGroups.Group g = PendingGroups.find(groups, key);
        if (g == null) {
            // Everything in this group has been decided while he was looking at it. The screen
            // stays open and says so: closing it here would also close the "which account is this
            // card?" question that confirming the last message just asked.
            subtitle.setText("خلصت الرسايل دي");
            empty.setText("مفيش رسايل مستنية من التاجر ده. ارجع للقايمة.");
            empty.setVisibility(View.VISIBLE);
            return;
        }
        subtitle.setText(g.label + " · " + getString(R.string.pending_group_count,
                Fmt.digits(String.valueOf(g.count))) + " · "
                + Fmt.money(g.totalCents) + " " + getString(R.string.egp));
        empty.setVisibility(View.GONE);
        final Runnable after = new Runnable() {
            @Override
            public void run() {
                render();
            }
        };
        for (int i = 0; i < g.pairs.size(); i++) {
            Ui.add(list, g.pairs.get(i).row(this, db, after), 6);
        }
        for (int i = 0; i < g.items.size(); i++) {
            PendingExpense p = g.items.get(i);
            if (inPair(g, p)) {
                continue;
            }
            if (p.isOwnWalletCredit()) {
                Ui.add(list, OwnWalletCreditReview.row(this, db, p, after), 6);
                continue;
            }
            if (p.isWalletBalance()) {
                Ui.add(list, WalletBalanceReview.row(this, db, p, after), 6);
                continue;
            }
            if (p.isConversion()) {
                Ui.add(list, InstallmentConversion.row(this, db, p, after), 6);
                continue;
            }
            Ui.add(list, PendingCard.plainRow(this, db, p, after), 6);
        }
        if (g.count > 1) {
            TextView all = new TextView(this);
            all.setText(getString(R.string.pending_group_confirm_all));
            all.setTextSize(13);
            all.setTextColor(getResources().getColor(R.color.accent));
            Fonts.markBold(all);
            all.setGravity(android.view.Gravity.CENTER);
            all.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 2));
            all.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    List<PendingGroups.Group> now = PendingGroups.of(db, db.pendingList());
                    PendingGroups.Group fresh = PendingGroups.find(now, key);
                    if (fresh == null) {
                        finish();
                        return;
                    }
                    PendingCard.confirmAll(PendingGroupActivity.this, db, fresh.items, after);
                }
            });
            list.addView(all);
        }
    }

    private boolean inPair(PendingGroups.Group g, PendingExpense p) {
        for (int i = 0; i < g.pairs.size(); i++) {
            if (g.pairs.get(i).debit.id == p.id || g.pairs.get(i).credit.id == p.id) {
                return true;
            }
        }
        return false;
    }
}
