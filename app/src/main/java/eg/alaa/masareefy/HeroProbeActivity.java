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

        // The paragraph under the payday line garbles its second line on the device in the
        // bundled face. The same string, once in each face, says whether the face is the cause.
        col.addView(note("note Cairo", Fonts.regular()));
        col.addView(note("note system", Typeface.DEFAULT));
    }

    private TextView note(String label, Typeface face) {
        TextView tv = new TextView(this);
        tv.setText(getString(R.string.payday_note) + " [" + label + "]");
        tv.setTypeface(face);
        tv.setTextSize(11);
        return tv;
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
