package eg.alaa.masareefy;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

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
        list.removeAllViews();
        if (!any) {
            return;
        }
        // One row per merchant instead of one row per message: sixty-six payments from six shops
        // is not a to-do list he can work through. The messages are one tap deeper, unchanged.
        final Runnable again = new Runnable() {
            @Override
            public void run() {
                render();
            }
        };
        List<PendingGroups.Group> groups = PendingGroups.of(db, db.pendingList());
        for (int i = 0; i < groups.size(); i++) {
            Ui.add(list, PendingGroupRow.make(this, groups.get(i), again), 8);
        }
    }
}
