package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Every subscription he pays for, with what renews next. */
public class SubscriptionsActivity extends Activity {

    private ExpenseDb db;
    private SubsAdapter adapter;
    private LinearLayout figures;
    private TextView empty;
    private final SimpleDateFormat shortDay = new SimpleDateFormat("d/M", Locale.US);

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_subscriptions);
        Ui.navBar(this, "library");
        Fonts.load(this);
        db = new ExpenseDb(this);
        figures = (LinearLayout) findViewById(R.id.subs_figures);
        empty = (TextView) findViewById(R.id.subs_empty);
        ListView list = (ListView) findViewById(R.id.subs_list);
        adapter = new SubsAdapter();
        list.setAdapter(adapter);
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> p, View v, int pos, long id) {
                confirmDelete(adapter.items.get(pos));
                return true;
            }
        });
        findViewById(R.id.btn_add_sub).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SubscriptionsActivity.this, SubscriptionPickerActivity.class));
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.subs_title));
        Fonts.apply(getWindow().getDecorView());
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
        List<Subscription> items = db.subscriptions();
        adapter.setItems(items);
        empty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        long monthly = 0;
        for (int i = 0; i < items.size(); i++) {
            monthly += Plans.monthlyEquivalent(items.get(i));
        }
        figures.removeAllViews();
        figures.addView(Ui.figures(this,
                new String[]{Fmt.money(monthly), Fmt.money(monthly * 12),
                        Fmt.digits(String.valueOf(items.size()))},
                new String[]{"شهريًا", "في السنة", "اشتراك"}));
    }

    private void confirmDelete(final Subscription s) {
        AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.delete_subscription)
                .setMessage(s.name)
                .setPositiveButton(R.string.delete_subscription, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        db.deleteSubscription(s.id);
                        render();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.show();
        Dialogs.style(dlg, true);
    }

    private class SubsAdapter extends BaseAdapter {

        final List<Subscription> items = new ArrayList<Subscription>();

        void setItems(List<Subscription> list) {
            items.clear();
            items.addAll(list);
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public Subscription getItem(int i) {
            return items.get(i);
        }

        @Override
        public long getItemId(int i) {
            return items.get(i).id;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(SubscriptionsActivity.this)
                        .inflate(R.layout.row_subscription, parent, false);
            }
            Subscription s = items.get(position);
            Calendar today = Calendar.getInstance();
            Calendar next = Plans.nextRenewal(s, today);
            int days = InstallmentsActivity.daysUntil(next, today);
            ((TextView) v.findViewById(R.id.sub_avatar)).setText(s.abbr);
            ((TextView) v.findViewById(R.id.sub_name)).setText(s.name);
            ((TextView) v.findViewById(R.id.sub_line)).setText(Plans.label(s.cycle) + " • "
                    + shortDay.format(next.getTime()) + " (باقي " + days + " يوم)");
            TextView amount = v.findViewById(R.id.sub_amount);
            amount.setText(Fmt.money(s.amountCents));
            MoneyColor.set(amount, R.color.ink_text);
            Fonts.markBold((TextView) v.findViewById(R.id.sub_name));
            Fonts.markBold((TextView) v.findViewById(R.id.sub_amount));
            Fonts.apply(v);
            return v;
        }
    }
}
