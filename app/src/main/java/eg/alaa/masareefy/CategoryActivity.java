package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class CategoryActivity extends Activity {

    private ExpenseDb db;
    private final List<Cat> items = new ArrayList<Cat>();
    private BaseAdapter adapter;
    private Typeface font;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        setContentView(R.layout.activity_categories);
        Ui.navBar(this, "library");
        db = new ExpenseDb(this);
        Fonts.load(this);
        font = Fonts.regular();

        TextView title = (TextView) findViewById(R.id.cat_title);
        if (font != null) {
            Fonts.markBold(title);
        }

        ListView list = (ListView) findViewById(R.id.cat_list);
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
                    v = LayoutInflater.from(CategoryActivity.this)
                            .inflate(R.layout.row_category, parent, false);
                }
                Cat k = items.get(position);
                ImageView icon = (ImageView) v.findViewById(R.id.cat_icon);
                TextView name = (TextView) v.findViewById(R.id.cat_name);
                TextView tag = (TextView) v.findViewById(R.id.cat_tag);
                if (k.id < 0) {
                    icon.setVisibility(View.GONE);
                    tag.setVisibility(View.GONE);
                    v.setBackground(null);
                    name.setText(k.name);
                    name.setTextSize(13f);
                    name.setTextColor(0xFF6E8FA8);
                    if (font != null) {
                        Fonts.markBold(name);
                    }
                    return v;
                }
                icon.setVisibility(View.VISIBLE);
                tag.setVisibility(View.VISIBLE);
                v.setBackgroundResource(R.drawable.bg_row);
                name.setTextSize(15f);
                name.setTextColor(getColor(R.color.ink_text));
                name.setText(k.name);
                tag.setText(k.builtin ? R.string.builtin_tag : R.string.mine_tag);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor((k.color & 0x00FFFFFF) | 0x33000000);
                g.setStroke(dp(1), k.color);
                icon.setBackground(g);
                icon.setImageResource(Icons.resFor(CategoryActivity.this, k.name));
                icon.setColorFilter(k.color, android.graphics.PorterDuff.Mode.SRC_IN);
                if (font != null) {
                    name.setTypeface(font);
                    tag.setTypeface(font);
                }
                return v;
            }
        };
        list.setAdapter(adapter);

        list.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int position, long id) {
                Cat k = items.get(position);
                if (k.id < 0) {
                    return;
                }
                if (k.builtin) {
                    toast(getString(R.string.categories_hint));
                    return;
                }
                showEditor(k);
            }
        });
        list.setOnItemLongClickListener(new AdapterView.OnItemLongClickListener() {
            @Override
            public boolean onItemLongClick(AdapterView<?> parent, View view, int position, long id) {
                Cat k = items.get(position);
                if (k.id >= 0 && !k.builtin) {
                    confirmDelete(k);
                }
                return true;
            }
        });

        findViewById(R.id.btn_new_category).setOnClickListener(new View.OnClickListener() {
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
        List<Cat> expense = db.categories("expense");
        List<Cat> income = db.categories("income");
        if (!expense.isEmpty()) {
            items.add(sectionHeader(getString(R.string.kind_expense)));
            items.addAll(expense);
        }
        if (!income.isEmpty()) {
            items.add(sectionHeader(getString(R.string.kind_income)));
            items.addAll(income);
        }
        if (items.isEmpty()) {
            items.addAll(db.categories());
        }
        adapter.notifyDataSetChanged();
    }

    private long nextHeaderId = -1;

    private Cat sectionHeader(String title) {
        Cat c = new Cat();
        c.id = nextHeaderId--;
        c.name = title;
        c.builtin = true;
        c.color = 0;
        return c;
    }


    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private void confirmDelete(final Cat k) {
        new Dialogs.ThemedBuilder(this, true)
                .setTitle(R.string.delete_category_title)
                .setMessage(getString(R.string.delete_category_body) + "\n" + k.name)
                .setPositiveButton(R.string.delete, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        db.deleteCategory(k.id);
                        toast(getString(R.string.category_deleted));
                        reload();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showEditor(final Cat existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_category, null);
        final EditText name = (EditText) view.findViewById(R.id.dialog_name);
        LinearLayout iconRow = (LinearLayout) view.findViewById(R.id.dialog_icons);
        LinearLayout colorRow = (LinearLayout) view.findViewById(R.id.dialog_colors);

        final String[] icon = {existing != null ? existing.icon : Icons.CHOICES[Icons.CHOICES.length - 1]};
        final int[] color = {existing != null ? existing.color : Icons.COLORS[0]};
        if (existing != null) {
            name.setText(existing.name);
        }

        for (int i = 0; i < Icons.CHOICES.length; i++) {
            final String ic = Icons.CHOICES[i];
            final TextView tv = new TextView(this);
            tv.setText(ic);
            tv.setTextSize(20f);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
            lp.setMarginEnd(dp(8));
            tv.setLayoutParams(lp);
            styleIcon(tv, ic.equals(icon[0]), color[0]);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    icon[0] = ic;
                    for (int k = 0; k < iconRow.getChildCount(); k++) {
                        View c = iconRow.getChildAt(k);
                        TextView t = (TextView) c;
                        styleIcon(t, ic.equals(t.getText().toString()), color[0]);
                    }
                }
            });
            iconRow.addView(tv);
        }

        for (int i = 0; i < Icons.COLORS.length; i++) {
            final int col = Icons.COLORS[i];
            final View sw = new View(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(34), dp(34));
            lp.setMarginEnd(dp(10));
            sw.setLayoutParams(lp);
            styleSwatch(sw, col, col == color[0]);
            sw.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    color[0] = col;
                    for (int k = 0; k < colorRow.getChildCount(); k++) {
                        View c = colorRow.getChildAt(k);
                        int cc = ((Integer) c.getTag()).intValue();
                        styleSwatch(c, cc, cc == col);
                    }
                }
            });
            sw.setTag(Integer.valueOf(col));
            colorRow.addView(sw);
        }

        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(existing == null ? R.string.add_category : R.string.edit)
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
                        if (nm.length() == 0) {
                            toast(getString(R.string.category_name_hint));
                            return;
                        }
                        boolean ok;
                        if (existing == null) {
                            ok = db.insertCategory(nm, icon[0], color[0]) > 0;
                        } else {
                            ok = db.updateCategory(existing.id, nm, icon[0], color[0]) >= 0;
                        }
                        if (!ok) {
                            toast(getString(R.string.category_name_taken));
                            return;
                        }
                        toast(getString(R.string.category_saved));
                        dlg.dismiss();
                        reload();
                    }
                });
            }
        });
        dlg.show();
    }

    private void styleIcon(TextView tv, boolean selected, int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(selected ? ((color & 0x00FFFFFF) | 0x55000000) : 0x11FFFFFF);
        g.setStroke(selected ? dp(2) : dp(1), selected ? color : 0x33FFFFFF);
        tv.setBackground(g);
        tv.setAlpha(selected ? 1f : 0.6f);
    }

    private void styleSwatch(View v, int color, boolean selected) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(selected ? dp(3) : dp(1), selected ? 0xFFFFFFFF : 0x33FFFFFF);
        v.setBackground(g);
    }
}
