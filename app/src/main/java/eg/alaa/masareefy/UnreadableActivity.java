package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * رسايل مش مفهومة: the doubtful messages the app kept instead of dropping. Each one opens the read
 * screen so he decides, and leaves the list once he has dealt with it.
 */
public class UnreadableActivity extends Activity {

    private ExpenseDb db;
    private LinearLayout list;
    private TextView empty;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        db = new ExpenseDb(this);
        LinearLayout root = Ui.page(this);
        Ui.navBar(this, "library");
        root.addView(Ui.title(this, getString(R.string.unreadable_title)));
        Ui.add(root, Ui.muted(this, getString(R.string.unreadable_intro)), 8);

        empty = Ui.muted(this, getString(R.string.unreadable_empty));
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
        list.removeAllViews();
        List<Unreadable> items = db.unreadable();
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        SimpleDateFormat when = new SimpleDateFormat("d MMMM · h:mm a", new Locale("ar", "EG"));
        for (int i = 0; i < items.size(); i++) {
            final Unreadable u = items.get(i);
            LinearLayout card = Ui.card(this);
            String head = u.sender.length() == 0
                    ? getString(R.string.unreadable_unknown_sender) : u.sender;
            Ui.add(card, Ui.strong(this, head), 0);
            Ui.add(card, Ui.muted(this, Fmt.digits(when.format(new Date(u.receivedAt)))), 4);
            String body = u.body.length() > 160 ? u.body.substring(0, 160) + "…" : u.body;
            Ui.add(card, Ui.muted(this, body), 8);
            Ui.add(card, Ui.primary(this, getString(R.string.unreadable_open), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(UnreadableActivity.this, ReadBankSmsActivity.class);
                    i.putExtra(ReadBankSmsActivity.EXTRA_BODY, u.body);
                    i.putExtra(ReadBankSmsActivity.EXTRA_UNREADABLE_ID, u.id);
                    startActivity(i);
                }
            }), 10);
            Ui.add(card, Ui.ghost(this, getString(R.string.unreadable_dismiss), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    db.dismissUnreadable(u.id);
                    Notify.cancel(UnreadableActivity.this, Notify.ID_UNREADABLE);
                    render();
                }
            }), 6);
            Ui.add(list, card, 10);
        }
        Fonts.apply(list);
    }
}
