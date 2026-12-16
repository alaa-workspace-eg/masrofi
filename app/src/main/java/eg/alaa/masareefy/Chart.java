package eg.alaa.masareefy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** One chart, three views of the same numbers: donut, bars, running line. */
public class Chart extends View {

    public static final int PIE = 0;
    public static final int BARS = 1;
    public static final int LINE = 2;

    private static final int[] FALLBACK = {
            0xFF34D399, 0xFFF2C94C, 0xFFEF6B62, 0xFF4FA8F5, 0xFFB47CFF, 0xFF64D2C0
    };

    private float[] values = new float[0];
    private int[] colors = new int[0];
    private int mode = PIE;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    public Chart(Context c) {
        super(c);
        paint.setStyle(Paint.Style.FILL);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
    }

    public void setData(float[] v, int[] c, int m) {
        values = v == null ? new float[0] : v;
        colors = c == null ? new int[0] : c;
        mode = m;
        invalidate();
    }

    private int colorAt(int i) {
        if (colors.length > i) {
            return colors[i];
        }
        return FALLBACK[i % FALLBACK.length];
    }

    @Override
    protected void onDraw(Canvas cv) {
        float w = getWidth();
        float h = getHeight();
        if (values.length == 0 || w <= 0 || h <= 0) {
            return;
        }
        float sum = 0f;
        float max = 0f;
        for (float v : values) {
            sum += v;
            max = Math.max(max, v);
        }
        if (sum <= 0f) {
            return;
        }
        if (mode == PIE) {
            drawPie(cv, w, h, sum);
        } else if (mode == BARS) {
            drawBars(cv, w, h, max);
        } else {
            drawLine(cv, w, h, max);
        }
    }

    private void drawPie(Canvas cv, float w, float h, float sum) {
        float size = Math.min(w, h) - 16f;
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        box.set(left, top, left + size, top + size);
        stroke.setStrokeWidth(size * 0.22f);
        float start = -90f;
        for (int i = 0; i < values.length; i++) {
            float sweep = 360f * (values[i] / sum);
            stroke.setColor(colorAt(i));
            cv.drawArc(box, start, Math.max(0.5f, sweep - 1.5f), false, stroke);
            start += sweep;
        }
    }

    private void drawBars(Canvas cv, float w, float h, float max) {
        int n = values.length;
        float gap = w * 0.02f;
        float slot = (w - gap * (n + 1)) / n;
        float base = h - 8f;
        for (int i = 0; i < n; i++) {
            float bh = (h - 20f) * (values[i] / max);
            float left = gap + i * (slot + gap);
            paint.setColor(colorAt(i));
            box.set(left, base - bh, left + slot, base);
            cv.drawRoundRect(box, slot * 0.35f, slot * 0.35f, paint);
        }
    }

    private void drawLine(Canvas cv, float w, float h, float max) {
        float running = 0f;
        float[] cum = new float[values.length];
        for (int i = 0; i < values.length; i++) {
            running += values[i];
            cum[i] = running;
        }
        float top = running;
        if (top <= 0f) {
            return;
        }
        int n = cum.length;
        float stepX = n == 1 ? w : w / (n - 1);
        stroke.setStrokeWidth(6f);
        stroke.setColor(colorAt(0));
        float px = 0f;
        float py = h - 10f - (h - 24f) * (cum[0] / top);
        for (int i = 1; i < n; i++) {
            float x = i * stepX;
            float y = h - 10f - (h - 24f) * (cum[i] / top);
            cv.drawLine(px, py, x, y, stroke);
            px = x;
            py = y;
        }
        paint.setColor(colorAt(0));
        cv.drawCircle(px, py, 7f, paint);
    }
}
