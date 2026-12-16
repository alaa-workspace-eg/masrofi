package eg.alaa.masareefy;

import android.content.Context;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Bundled Cairo (SIL Open Font License) weights, loaded once per process. */
public final class Fonts {

    private static Typeface regular;
    private static Typeface semi;
    private static Typeface bold;

    private Fonts() {
    }

    public static void load(Context ctx) {
        if (regular != null) {
            return;
        }
        regular = asset(ctx, "Cairo-Regular.ttf", Typeface.DEFAULT);
        semi = asset(ctx, "Cairo-SemiBold.ttf", regular);
        bold = asset(ctx, "Cairo-Bold.ttf", Typeface.DEFAULT_BOLD);
    }

    private static Typeface asset(Context ctx, String name, Typeface fallback) {
        try {
            return Typeface.createFromAsset(ctx.getAssets(), name);
        } catch (Exception e) {
            return fallback;
        }
    }

    public static Typeface regular() {
        return regular == null ? Typeface.DEFAULT : regular;
    }

    public static Typeface semi() {
        return semi == null ? regular() : semi;
    }

    public static Typeface bold() {
        return bold == null ? Typeface.DEFAULT_BOLD : bold;
    }

    public static void markBold(TextView tv) {
        if (tv == null) {
            return;
        }
        tv.setTag(R.id.tag_bold, Boolean.TRUE);
        tv.setTypeface(bold());
    }

    public static void markSemi(TextView tv) {
        if (tv == null) {
            return;
        }
        tv.setTag(R.id.tag_semi, Boolean.TRUE);
        tv.setTypeface(semi());
    }

    /** Give every text view the bundled face, keeping bold where the layout asked for it. */
    public static void apply(View v) {
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (Boolean.TRUE.equals(tv.getTag(R.id.tag_bold))) {
                tv.setTypeface(bold());
            } else if (Boolean.TRUE.equals(tv.getTag(R.id.tag_semi))) {
                tv.setTypeface(semi());
            } else {
                Typeface cur = tv.getTypeface();
                if (cur != null && cur.isBold()) {
                    tv.setTag(R.id.tag_bold, Boolean.TRUE);
                    tv.setTypeface(bold());
                } else {
                    tv.setTypeface(regular());
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                apply(g.getChildAt(i));
            }
        }
    }
}
