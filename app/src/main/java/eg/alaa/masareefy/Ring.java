package eg.alaa.masareefy;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** One ring per screen: what he spent against his cap. No wave, no second number. */
public class Ring extends View {

    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private final float widthDp = 12f;
    private float frac;

    public Ring(Context c) {
        this(c, null);
    }

    public Ring(Context c, AttributeSet a) {
        super(c, a);
        float w = widthDp * getResources().getDisplayMetrics().density;
        track.setStyle(Paint.Style.STROKE);
        track.setStrokeWidth(w);
        track.setStrokeCap(Paint.Cap.ROUND);
        track.setColor(c.getColor(R.color.stroke));
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(w);
        arc.setStrokeCap(Paint.Cap.ROUND);
        arc.setColor(c.getColor(R.color.budget_safe));
    }

    public void setFigures(long spent, long cap) {
        frac = cap <= 0 ? 0f : (float) Math.min(1.0, spent / (double) cap);
        arc.setColor(getContext().getColor(tone(spent, cap)));
        invalidate();
    }

    static int tone(long spent, long cap) {
        // Integer threshold ceil(4 * cap / 5), without overflow or imprecise percentages.
        if (cap <= 0 || spent < cap - cap / 5) return R.color.budget_safe;
        return spent > cap ? R.color.warning_mark : R.color.budget_near;
    }

    @Override
    protected void onDraw(Canvas c) {
        float pad = widthDp * getResources().getDisplayMetrics().density / 2f + 2f;
        float size = Math.min(getWidth(), getHeight()) - 2 * pad;
        if (size <= 0) {
            return;
        }
        float left = (getWidth() - size) / 2f;
        float top = (getHeight() - size) / 2f;
        box.set(left, top, left + size, top + size);
        c.drawArc(box, 0, 360, false, track);
        if (frac > 0f) {
            c.drawArc(box, -90, 360f * frac, false, arc);
        }
    }
}
