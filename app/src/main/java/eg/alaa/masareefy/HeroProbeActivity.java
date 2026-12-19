package eg.alaa.masareefy;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Debug probe for the home figure. On the device the bundled Cairo face drops the Arabic-Indic
 * zero and the decimal point at the size the hero uses, and nothing off-device shows it. This
 * draws the same string at five sizes in both faces so one screenshot says which face and which
 * size still draw a zero. Reachable only by naming the activity.
 */
public class HeroProbeActivity extends Activity {

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(12 * getResources().getDisplayMetrics().density);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        setContentView(scroll);

        int[] sizes = {40, 36, 32, 28, 24, 20};
        for (int size : sizes) {
            col.addView(row("Cairo " + size + "sp", Fonts.bold(), size));
            col.addView(row("system " + size + "sp", Typeface.DEFAULT_BOLD, size));
        }
    }

    private TextView row(String label, Typeface face, int size) {
        TextView tv = new TextView(this);
        tv.setText(Fmt.money(0) + "  " + label);
        tv.setTypeface(face);
        tv.setTextSize(size);
        tv.setIncludeFontPadding(true);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }
}
