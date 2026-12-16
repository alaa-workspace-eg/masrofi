package eg.alaa.masareefy;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** Step one: pick the platform from the bundled catalogue, brand icon where we have one. */
public class SubscriptionPickerActivity extends Activity {

    private static final Catalogue.Item CUSTOM = new Catalogue.Item();

    static {
        CUSTOM.name = "مخصص";
        CUSTOM.abbr = "+";
    }

    private final List<Catalogue.Item> all = new ArrayList<Catalogue.Item>();
    private final List<Catalogue.Item> shown = new ArrayList<Catalogue.Item>();
    private List<Catalogue.Group> groups;
    private String category = "";
    private String query = "";
    private Catalogue.Item selected;
    private GridAdapter adapter;
    private LinearLayout chipRow;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.activity_subscription_picker);
        Fonts.load(this);
        groups = Catalogue.load(this);
        all.add(CUSTOM);
        for (int i = 0; i < groups.size(); i++) {
            all.addAll(groups.get(i).items);
        }
        EditText search = (EditText) findViewById(R.id.pick_search);
        search.setHint(Fmt.count(this, R.string.search_platform_hint, all.size()));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim();
                filter();
            }
        });
        chipRow = (LinearLayout) findViewById(R.id.pick_chips);
        buildChips();
        GridView grid = (GridView) findViewById(R.id.pick_grid);
        adapter = new GridAdapter();
        grid.setAdapter(adapter);
        grid.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                Catalogue.Item it = adapter.getItem(pos);
                if (it == CUSTOM) {
                    askCustomName();
                    return;
                }
                selected = it;
                adapter.notifyDataSetChanged();
            }
        });
        findViewById(R.id.btn_close).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btn_next).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (selected == null) {
                    Toast.makeText(SubscriptionPickerActivity.this, R.string.pick_platform_first,
                            Toast.LENGTH_SHORT).show();
                    return;
                }
                openForm(selected.name, selected.abbr, selected.category);
            }
        });
        Fonts.markBold((TextView) findViewById(R.id.pick_title));
        Fonts.markBold((TextView) findViewById(R.id.btn_next));
        Fonts.apply(getWindow().getDecorView());
        filter();
    }

    private void openForm(String name, String abbr, String cat) {
        Intent i = new Intent(this, PlanFormActivity.class);
        i.putExtra(PlanFormActivity.EXTRA_MODE, PlanFormActivity.MODE_SUB);
        i.putExtra(PlanFormActivity.EXTRA_NAME, name);
        i.putExtra(PlanFormActivity.EXTRA_ABBR, abbr);
        i.putExtra(PlanFormActivity.EXTRA_CATEGORY, cat);
        startActivity(i);
        finish();
    }

    private void askCustomName() {
        final EditText input = new EditText(this);
        input.setHint(R.string.custom_name_hint);
        input.setTextColor(0xFF2A211B);
        input.setHintTextColor(0xFF8A7A6B);
        final AlertDialog dlg = new Dialogs.ThemedBuilder(this)
                .setTitle(R.string.custom_tile)
                .setView(input)
                .setPositiveButton(R.string.next, null)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                Dialogs.style(dlg, false);
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String nm = input.getText().toString().trim();
                        if (nm.length() == 0) {
                            return;
                        }
                        Catalogue.Item it = Catalogue.custom(nm);
                        dlg.dismiss();
                        openForm(it.name, it.abbr, "");
                    }
                });
            }
        });
        dlg.show();
    }

    private void buildChips() {
        chipRow.removeAllViews();
        addChip(getString(R.string.cat_all), "");
        for (int i = 0; i < groups.size(); i++) {
            addChip(groups.get(i).name, groups.get(i).name);
        }
    }

    private void addChip(String label, final String value) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(13);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        boolean on = category.equals(value);
        tv.setTextColor(on ? 0xFF1F8A4C : 0xFF8A7A6B);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(on ? 0xFFDCF0E4 : 0xFFFFF6EC);
        bg.setStroke(dp(1), on ? 0xFF1F8A4C : 0xFFEADFD2);
        tv.setBackground(bg);
        tv.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                category = value;
                buildChips();
                filter();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, dp(8), 0);
        tv.setLayoutParams(lp);
        chipRow.addView(tv);
    }

    private void filter() {
        shown.clear();
        String q = query.toLowerCase();
        for (int i = 0; i < all.size(); i++) {
            Catalogue.Item it = all.get(i);
            boolean catOk = category.length() == 0 || category.equals(it.category);
            boolean qOk = q.length() == 0 || it.name.toLowerCase().contains(q);
            if (catOk && qOk) {
                shown.add(it);
            }
        }
        if (query.length() == 0 && category.length() == 0) {
            shown.add(CUSTOM);
        }
        adapter.notifyDataSetChanged();
        findViewById(R.id.pick_empty).setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private class GridAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return shown.size();
        }

        @Override
        public Catalogue.Item getItem(int i) {
            return shown.get(i);
        }

        @Override
        public long getItemId(int i) {
            return i;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View v = convertView;
            if (v == null) {
                v = LayoutInflater.from(SubscriptionPickerActivity.this)
                        .inflate(R.layout.tile_platform, parent, false);
            }
            Catalogue.Item it = shown.get(position);
            TextView abbr = (TextView) v.findViewById(R.id.tile_abbr);
            ImageView logo = (ImageView) v.findViewById(R.id.tile_logo);
            int logoRes = it.logo == null || it.logo.length() == 0 ? 0
                    : getResources().getIdentifier(it.logo, "drawable", getPackageName());
            if (logoRes != 0) {
                logo.setImageResource(logoRes);
                logo.setVisibility(View.VISIBLE);
                abbr.setVisibility(View.GONE);
            } else {
                logo.setVisibility(View.GONE);
                abbr.setVisibility(View.VISIBLE);
            }
            abbr.setText(it.abbr);
            ((TextView) v.findViewById(R.id.tile_name)).setText(it.name);
            boolean on = selected != null && selected.name.equals(it.name);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(18));
            bg.setColor(on ? 0xFFDCF0E4 : 0xFFFFF6EC);
            bg.setStroke(dp(on ? 2 : 1), on ? 0xFF1F8A4C : 0xFFEADFD2);
            abbr.setBackground(bg);
            if (logoRes != 0) {
                GradientDrawable tileBg = new GradientDrawable();
                tileBg.setCornerRadius(dp(18));
                tileBg.setColor(on ? 0xFFDCF0E4 : 0xFFFFF6EC);
                tileBg.setStroke(dp(on ? 2 : 1), on ? 0xFF1F8A4C : 0xFFEADFD2);
                logo.setBackground(tileBg);
            }
            Fonts.markBold(abbr);
            Fonts.apply(v);
            return v;
        }
    }
}
