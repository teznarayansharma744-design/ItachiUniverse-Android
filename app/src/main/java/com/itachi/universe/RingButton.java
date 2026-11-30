package com.itachi.universe;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.widget.ImageView;

/** Round glass button that turns into a progress ring while a download runs. */
public class RingButton extends ImageView {
    private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), arc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private int progress = -1;      // -1 = no ring

    public RingButton(Context c) {
        super(c);
        setScaleType(ScaleType.CENTER);
        setBackground(new GlassDrawable(c, UI.dp(c, 20), 0, 1.5f));
        setForeground(UI.rippleOver(c, UI.dp(c, 20)));
        float w = UI.dp(c, 3);
        for (Paint p : new Paint[]{track, arc}) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); }
        track.setColor(0x33FFFFFF);
        arc.setColor(UI.TEAL);
        arc.setStrokeCap(Paint.Cap.ROUND);
        Motion.press(this);
    }

    public void set(int res, int tint, int percent) {
        setImageDrawable(UI.icon(getContext(), res, percent >= 0 ? 14 : 18, tint));
        progress = percent;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (progress < 0) return;
        float m = UI.dp(getContext(), 3) / 2f + UI.dp(getContext(), 2);
        box.set(m, m, getWidth() - m, getHeight() - m);
        c.drawOval(box, track);
        c.drawArc(box, -90f, 360f * Math.min(100, progress) / 100f, false, arc);
    }
}
