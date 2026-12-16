package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class RecurringActivity extends Activity {

    private ExpenseDb db;
    private final List<Recurring> items = new ArrayList<Recurring>();
    private BaseAdapter adapter;
    private Typeface font;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_recurring);
        Ui.navBar(this, "library");
        db = new ExpenseDb(this);
        Fonts.load(this);
        font = Fonts.regular();
        TextView title = (TextView) findViewById(R.id.rec_title);
        if (font != null) {
            Fonts.markBold(title);
        }

        ListView list = (ListView) findViewById(R.id.rec_list);
        adapter = new BaseAdapter() {
            @Override
            public int getCount() {
                return items.size();
            }

            @Override
            public Object getItem(int position) {
                return items.get(position);
            }

            @Override
            public long getItemId(int position) {
                return items.get(position).id;
            }

            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                View v = convertView;
                if (v == null) {
                    v = LayoutInflater.from(RecurringActivity.this)
                            .inflate(R.layout.row_recurring, parent, false);
                }
                Recurring r = items.get(position);
                TextView icon = (TextView) v.findViewById(R.id.rec_icon);
                TextView name = (TextView) v.findViewById(R.id.rec_name);
                TextView sub = (TextView) v.findViewById(R.id.rec_sub);
                TextView amount = (TextView) v.findViewById(R.id.rec_amount);
                boolean income = "in".equals(r.direction);
                icon.setText(income ? "💰" : "🧾");
                name.setText(r.name);
                sub.setText("كل يوم " + r.day + " من الشهر • " + r.category
                        + " • " + (income ? getString(R.string.income_label) : getString(R.string.expense_label)));
                amount.setText((income ? "+" : "-") + Fmt.money(r.amountCents) + " " + getString(R.string.egp));
                MoneyColor.set(amount, MoneyColor.role(false, r.direction));
                if (font != null) {
                    name.setTypeface(font);
                    sub.setTypeface(font);
                    Fonts.markBold(amount);
                }
                return v;
            }
        };
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                showEditor(items.get(position));
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                confirmDelete(items.get(position));
                return true;
            }
        });

        findViewById(R.id.btn_new_recurring).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showEditor(null);
            }
        });
        reload();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reload();
    }

    private void reload() {
        items.clear();
        items.addAll(db.recurringList());
        adapter.notifyDataSetChanged();
    }


    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void confirmDelete(final Recurring r) {
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.delete_recurring_title)
                .setMessage(r.name)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteRecurring(r.id);
                        toast(getString(R.string.category_deleted));
                        reload();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showEditor(final Recurring existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_recurring, null);
        final EditText name = (EditText) view.findViewById(R.id.rec_dialog_name);
        final EditText amount = (EditText) view.findViewById(R.id.rec_dialog_amount);
        final EditText day = (EditText) view.findViewById(R.id.rec_dialog_day);
        name.setSelectAllOnFocus(true);
        amount.setSelectAllOnFocus(true);
        day.setSelectAllOnFocus(true);
        final TextView dirOut = (TextView) view.findViewById(R.id.rec_dir_out);
        final TextView dirIn = (TextView) view.findViewById(R.id.rec_dir_in);
        final LinearLayout chips = (LinearLayout) view.findViewById(R.id.rec_dialog_chips);

        final String[] direction = {existing == null ? "out" : existing.direction};
        final String[] category = {existing == null ? "" : existing.category};

        if (existing != null) {
            name.setText(existing.name);
            amount.setText(Fmt.moneyPlain(existing.amountCents).replace(",", ""));
            day.setText(String.valueOf(existing.day));
        } else {
            day.setText("1");
        }

        final Runnable rebuild = new Runnable() {
            @Override
            public void run() {
                chips.removeAllViews();
                List<Cat> cats = db.categories("in".equals(direction[0]) ? "income" : "expense");
                ColorStateList colors = getColorStateList(R.color.chip_text);
                boolean found = false;
                for (int i = 0; i < cats.size(); i++) {
                    Cat k = cats.get(i);
                    if (k.name.equals(category[0])) {
                        found = true;
                    }
                }
                if (!found && !cats.isEmpty()) {
                    category[0] = cats.get(0).name;
                }
                for (int i = 0; i < cats.size(); i++) {
                    final Cat k = cats.get(i);
                    TextView tv = new TextView(RecurringActivity.this);
                    tv.setText(k.icon + "  " + k.name);
                    tv.setTextSize(13f);
                    tv.setTextColor(colors);
                    tv.setBackgroundResource(R.drawable.bg_chip);
                    tv.setPadding(dp(14), dp(9), dp(14), dp(9));
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    lp.setMarginEnd(dp(8));
                    tv.setLayoutParams(lp);
                    tv.setSelected(k.name.equals(category[0]));
                    tv.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            category[0] = k.name;
                            for (int j = 0; j < chips.getChildCount(); j++) {
                                chips.getChildAt(j).setSelected(j == chips.indexOfChild(v));
                            }
                        }
                    });
                    chips.addView(tv);
                }
                dirOut.setSelected("out".equals(direction[0]));
                dirIn.setSelected("in".equals(direction[0]));
            }
        };
        dirOut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction[0] = "out";
                category[0] = "";
                rebuild.run();
            }
        });
        dirIn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                direction[0] = "in";
                category[0] = "";
                rebuild.run();
            }
        });
        rebuild.run();

        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(existing == null ? R.string.add_recurring : R.string.edit)
                .setView(view)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nm = name.getText().toString().trim();
                        long cents = Fmt.parseCents(amount.getText().toString());
                        int dd;
                        try {
                            dd = Integer.parseInt(day.getText().toString().trim());
                        } catch (Exception e) {
                            dd = 0;
                        }
                        if (nm.length() == 0 || cents <= 0 || dd < 1 || dd > 28) {
                            toast(getString(R.string.bad_amount));
                            return;
                        }
                        Recurring r = existing == null ? new Recurring() : existing;
                        r.name = nm;
                        r.amountCents = cents;
                        r.day = dd;
                        r.direction = direction[0];
                        r.category = category[0];
                        r.method = "in".equals(r.direction) ? "" : "كاش";
                        r.active = true;
                        if (existing == null) {
                            db.insertRecurring(r);
                        } else {
                            db.updateRecurring(r);
                        }
                        toast(getString(R.string.recurring_saved));
                        dlg.dismiss();
                        reload();
                    }
                });
            }
        });
        dlg.show();
    }
}
