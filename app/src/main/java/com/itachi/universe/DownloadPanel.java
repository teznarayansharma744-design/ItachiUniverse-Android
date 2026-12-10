package com.itachi.universe;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Download progress: solid Material 3 red bar with moving sheen, percent, size, speed and ETA. */
public class DownloadPanel extends LinearLayout {
    private final Bar bar;
    private final TextView percent, sizes, speed;
    private float shown = 0f, target = 0f;
    private ValueAnimator slide, shine;
    private float shinePos = 0f;
    private final int id;

    public DownloadPanel(Context c, int id) {
        super(c);
        this.id = id;
        boolean dark = UI.dark(c);
        int red = dark ? 0xFFE53950 : 0xFFC8102E;
        int text = dark ? 0xFFECE7E8 : 0xFF1F1A1B;
        int dim = dark ? 0xFFB7ADAF : 0xFF51474A;

        setOrientation(VERTICAL);
        setPadding(0, UI.dp(c, 8), 0, 0);
        bar = new Bar(c, red);
        addView(bar, new LayoutParams(-1, UI.dp(c, 8)));

        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, UI.dp(c, 6), 0, 0);
        percent = UI.tv(c, "0%", 13, true, red);
        row.addView(percent, new LayoutParams(-2, -2));
        sizes = UI.tv(c, "", 12, false, dim);
        sizes.setPadding(UI.dp(c, 10), 0, 0, 0);
        row.addView(sizes, new LayoutParams(0, -2, 1f));
        speed = UI.tv(c, "", 12, true, text);
        speed.setGravity(Gravity.END);
        row.addView(speed, new LayoutParams(-2, -2));
        addView(row, new LayoutParams(-1, -2));
        setVisibility(GONE);
    }

    private static String size(long b) {
        double mb = b / 1048576.0;
        return mb >= 1024 ? String.format(Locale.US, "%.2f GB", mb / 1024) : String.format(Locale.US, "%.1f MB", mb);
    }

    private static String rate(long bps) {
        double kb = bps / 1024.0;
        return kb >= 1024 ? String.format(Locale.US, "%.1f MB/s", kb / 1024) : String.format(Locale.US, "%.0f KB/s", kb);
    }

    private static String eta(long secs) {
        if (secs < 0) return "";
        if (secs >= 3600) return (secs / 3600) + "h " + ((secs % 3600) / 60) + "m left";
        if (secs >= 60) return (secs / 60) + "m " + (secs % 60) + "s left";
        return secs + "s left";
    }

    public void refresh() {
        int p = Downloads.progress(id);
        if (p < 0) { setVisibility(GONE); stopShine(); return; }
        setVisibility(VISIBLE);
        long[] st = Downloads.stats(id);
        percent.setText(p + "%");
        if (st != null && st[1] > 0) {
            sizes.setText(size(st[0]) + " of " + size(st[1]));
            long left = st[2] > 0 ? (st[1] - st[0]) / st[2] : -1;
            speed.setText(st[2] > 0 ? rate(st[2]) + (left >= 0 ? "  \u00B7  " + eta(left) : "") : "Starting\u2026");
        } else if (st != null) {
            sizes.setText(size(st[0]) + " downloaded");
            speed.setText(st[2] > 0 ? rate(st[2]) : "Starting\u2026");
        } else {
            sizes.setText(p >= 99 ? "Saving notes\u2026" : "Preparing\u2026");
            speed.setText("");
        }
        moveTo(p / 100f);
        startShine();
    }

    private void moveTo(float to) {
        target = to;
        if (slide != null) slide.cancel();
        slide = ValueAnimator.ofFloat(shown, target);
        slide.setDuration(320);
        slide.setInterpolator(Motion.SMOOTH);
        slide.addUpdateListener(a -> { shown = (float) a.getAnimatedValue(); bar.invalidate(); });
        slide.start();
    }

    private void startShine() {
        if (shine != null && shine.isRunning()) return;
        shine = ValueAnimator.ofFloat(0f, 1f);
        shine.setDuration(1300);
        shine.setRepeatCount(ValueAnimator.INFINITE);
        shine.setInterpolator(new LinearInterpolator());
        shine.addUpdateListener(a -> { shinePos = (float) a.getAnimatedValue(); bar.invalidate(); });
        shine.start();
    }

    private void stopShine() { if (shine != null) shine.cancel(); }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopShine();
        if (slide != null) slide.cancel();
    }

    private final class Bar extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Bar(Context c, int red) {
            super(c);
            track.setColor(UI.dark(c) ? 0xFF262324 : 0xFFE6D9DA);
            fill.setColor(red);
        }

        @Override protected void onDraw(Canvas cv) {
            float w = getWidth(), h = getHeight(), rad = h / 2f;
            r.set(0, 0, w, h);
            cv.drawRoundRect(r, rad, rad, track);
            if (shown <= 0f) return;
            float fw = Math.max(h, w * shown);
            r.set(0, 0, fw, h);
            cv.drawRoundRect(r, rad, rad, fill);
            float bx = (fw + h * 4) * shinePos - h * 2;
            sheen.setShader(new LinearGradient(bx - h * 2, 0, bx + h * 2, 0,
                    new int[]{0x00FFFFFF, 0x55FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            int save = cv.save();
            cv.clipRect(0, 0, fw, h);
            cv.drawRoundRect(r, rad, rad, sheen);
            cv.restoreToCount(save);
        }
    }
}
