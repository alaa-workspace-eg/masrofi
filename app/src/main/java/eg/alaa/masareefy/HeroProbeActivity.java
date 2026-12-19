package eg.alaa.masareefy;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * A comparison sheet, not part of the app: the same figure and the same paragraph in three faces,
 * so the one that draws them cleanly is chosen from a photograph instead of an argument.
 */
public class HeroProbeActivity extends Activity {

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.WHITE);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(10 * getResources().getDisplayMetrics().density);
        col.setPadding(pad, pad, pad, pad);
        scroll.addView(col);
        setContentView(scroll);

        sheet(col, "Cairo", Fonts.bold(), Fonts.regular());
        sheet(col, "IBM Plex", face("IBMPlexSansArabic-Bold.ttf", Typeface.DEFAULT_BOLD),
                face("IBMPlexSansArabic-Regular.ttf", Typeface.DEFAULT));
        sheet(col, "Noto Naskh", face("NotoNaskhArabic-Bold.ttf", Typeface.DEFAULT_BOLD),
                face("NotoNaskhArabic-Regular.ttf", Typeface.DEFAULT));
    }

    private void sheet(LinearLayout col, String name, Typeface bold, Typeface regular) {
        TextView fig = new TextView(this);
        fig.setText(name + "  " + Fmt.money(0));
        fig.setTypeface(bold);
        fig.setTextSize(40);
        fig.setTextColor(Color.BLACK);
        col.addView(fig);

        TextView note = new TextView(this);
        note.setText(name + ": " + getString(R.string.payday_note));
        note.setTypeface(regular);
        note.setTextSize(11);
        note.setTextColor(Color.BLACK);
        col.addView(note);
    }

    private Typeface face(String asset, Typeface fallback) {
        try {
            return Typeface.createFromAsset(getAssets(), asset);
        } catch (Exception e) {
            return fallback;
        }
    }
}
