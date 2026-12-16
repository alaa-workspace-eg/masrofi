package eg.alaa.masareefy;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The opening screen: our own mark over a blurred render of the home screen while the app loads.
 * The segments track real startup work, so the screen leaves the moment the app is ready.
 */
public class SplashActivity extends Activity {

    private static final int SEGMENTS = 12;
    private final View[] segs = new View[SEGMENTS];
    private boolean left;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Fonts.load(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(getResources().getColor(R.color.ink_bg));

        Bitmap blur = blurredHome();
        if (blur != null) {
            ImageView bg = new ImageView(this);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            bg.setImageBitmap(blur);
            bg.setAlpha(0.55f);
            root.addView(bg, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));
        }
        View scrim = new View(this);
        scrim.setBackgroundColor(0xE006101A);
        root.addView(scrim, new FrameLayout.LayoutParams(Ui.MATCH, Ui.MATCH));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        clp.gravity = Gravity.CENTER;
        root.addView(col, clp);

        TextView mark = new TextView(this);
        mark.setText("م");
        mark.setTextSize(34);
        mark.setGravity(Gravity.CENTER);
        mark.setTextColor(0xFF06101A);
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(Ui.dp(this, 22));
        d.setColor(getColor(R.color.accent));
        mark.setBackground(d);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(Ui.dp(this, 76), Ui.dp(this, 76));
        mlp.bottomMargin = Ui.dp(this, 18);
        col.addView(mark, mlp);

        TextView name = Ui.title(this, "مصاريفي");
        name.setTextSize(28);
        name.setGravity(Gravity.CENTER);
        col.addView(name);

        TextView tag = Ui.muted(this, "فلوسك في صورة واحدة");
        tag.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        tlp.topMargin = Ui.dp(this, 6);
        col.addView(tag, tlp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        blp.topMargin = Ui.dp(this, 26);
        col.addView(bar, blp);
        for (int i = 0; i < SEGMENTS; i++) {
            View s = new View(this);
            GradientDrawable sd = new GradientDrawable();
            sd.setCornerRadius(Ui.dp(this, 2));
            sd.setColor(0xFF1B3A52);
            s.setBackground(sd);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.dp(this, 16), Ui.dp(this, 4));
            slp.setMargins(Ui.dp(this, 2), 0, Ui.dp(this, 2), 0);
            segs[i] = s;
            bar.addView(s, slp);
        }

        TextView skip = Ui.muted(this, "دوس في أي مكان تفوت");
        skip.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
        klp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        klp.bottomMargin = Ui.dp(this, 40);
        root.addView(skip, klp);

        setContentView(root);
        root.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                go();
            }
        });
        startWork();
    }

    /** The real startup work, one segment at a time. No padding delay is added anywhere. */
    private void startWork() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                ExpenseDb db = null;
                try {
                    mark(2);
                    db = new ExpenseDb(SplashActivity.this);
                    db.getWritableDatabase();
                    mark(4);
                    db.cards();
                    mark(6);
                    db.allInstallments();
                    mark(8);
                    InstallmentEngine.apply(SplashActivity.this);
                    mark(10);
                    db.subscriptions();
                    mark(11);
                    db.merchantRules();
                } catch (Throwable ignored) {
                } finally {
                    if (db != null) {
                        try {
                            db.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
                mark(SEGMENTS);
                go();
            }
        });
        t.setDaemon(true);
        t.start();
    }

    private void mark(final int upto) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                for (int i = 0; i < SEGMENTS && i < upto; i++) {
                    GradientDrawable sd = new GradientDrawable();
                    sd.setCornerRadius(Ui.dp(SplashActivity.this, 2));
                    sd.setColor(getColor(R.color.accent));
                    segs[i].setBackground(sd);
                }
            }
        });
    }

    private void go() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (left) {
                    return;
                }
                left = true;
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
                overridePendingTransition(0, 0);
                finish();
            }
        });
    }

    /** A blurred render of the home screen, drawn here rather than shipped as an image. */
    private Bitmap blurredHome() {
        try {
            int w = getResources().getDisplayMetrics().widthPixels;
            int h = getResources().getDisplayMetrics().heightPixels;
            View v = LayoutInflater.from(this).inflate(R.layout.activity_main, null);
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, w, h);
            Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            v.draw(new Canvas(full));
            int sw = Math.max(1, w / 16);
            int sh = Math.max(1, h / 16);
            Bitmap small = Bitmap.createScaledBitmap(full, sw, sh, true);
            full.recycle();
            int[] px = new int[sw * sh];
            small.getPixels(px, 0, sw, 0, 0, sw, sh);
            for (int pass = 0; pass < 3; pass++) {
                boxBlur(px, sw, sh);
            }
            small.setPixels(px, 0, sw, 0, 0, sw, sh);
            Bitmap out = Bitmap.createScaledBitmap(small, w, h, true);
            small.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void boxBlur(int[] px, int w, int h) {
        int[] src = new int[px.length];
        System.arraycopy(px, 0, src, 0, px.length);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int r = 0, g = 0, b = 0, n = 0;
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dx = -1; dx <= 1; dx++) {
                        int xx = x + dx, yy = y + dy;
                        if (xx < 0 || yy < 0 || xx >= w || yy >= h) {
                            continue;
                        }
                        int p = src[yy * w + xx];
                        r += (p >> 16) & 0xFF;
                        g += (p >> 8) & 0xFF;
                        b += p & 0xFF;
                        n++;
                    }
                }
                if (n == 0) {
                    continue;
                }
                px[y * w + x] = 0xFF000000 | ((r / n) << 16) | ((g / n) << 8) | (b / n);
            }
        }
    }
}
