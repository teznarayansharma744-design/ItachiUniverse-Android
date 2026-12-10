package com.itachi.universe;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Material 3 solid-red segmented pill tabs with smooth, snappy spring animation.
 */
public class PillTabs extends LinearLayout {
    public interface OnSelect { void on(int index); }

    private static final class Tab {
        LinearLayout box;
        ImageView icon;
        TextView label;
        GradientDrawable pill;
        int labelW;
        float f;
        ValueAnimator anim;
    }

    private final Tab[] tabs;
    private final int[] icons;
    private final OnSelect cb;
    private final ArgbEvaluator argb = new ArgbEvaluator();
    private int selected = -1;

    public PillTabs(Context c, int[] icons, String[] labels, OnSelect cb) {
        super(c);
        this.icons = icons;
        this.cb = cb;
        boolean dark = UI.dark(c);
        int red = dark ? 0xFFE53950 : 0xFFC8102E;
        int surfaceHigh = dark ? 0xFF1D1B1C : 0xFFFFFFFF;
        int border = dark ? 0x8C3A3436 : 0xFFCDBDBF;
        int dimColor = dark ? 0xFFB7ADAF : 0xFF51474A;

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        int p = UI.dp(c, 5);
        setPadding(p, p, p, p);
        setBackground(UI.box(surfaceHigh, UI.dp(c, 24), border, Math.max(1, UI.dp(c, 1))));
        tabs = new Tab[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            Tab t = new Tab();
            t.box = new LinearLayout(c);
            t.box.setGravity(Gravity.CENTER);
            t.box.setOrientation(HORIZONTAL);
            t.box.setPadding(UI.dp(c, 8), UI.dp(c, 10), UI.dp(c, 8), UI.dp(c, 10));
            t.pill = new GradientDrawable();
            t.pill.setColor(red);
            t.pill.setCornerRadius(UI.dp(c, 20));
            t.pill.setAlpha(0);
            t.box.setBackground(t.pill);
            t.icon = UI.iconView(c, icons[i], 20, dimColor);
            t.box.addView(t.icon, UI.lp(UI.dp(c, 20), UI.dp(c, 20)));
            t.label = UI.tv(c, labels[i], 13, true, Color.WHITE);
            t.label.setSingleLine(true);
            t.label.setPadding(UI.dp(c, 6), 0, 0, 0);
            t.label.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            t.labelW = t.label.getMeasuredWidth();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2);
            t.box.addView(t.label, lp);
            t.box.setOnClickListener(v -> { if (idx != selected) { select(idx, true); if (cb != null) cb.on(idx); } });
            addView(t.box, new LinearLayout.LayoutParams(0, -2, 1f));
            tabs[i] = t;
            apply(t, i, 0f);
        }
    }

    public int getSelected() { return selected; }

    public void select(int i, boolean animate) {
        if (i < 0 || i >= tabs.length || i == selected) return;
        int old = selected;
        selected = i;
        for (int k = 0; k < tabs.length; k++) {
            float to = k == i ? 1f : 0f;
            if (!animate) { setF(k, to); continue; }
            if (k != i && k != old) continue;
            final int kk = k;
            Tab t = tabs[k];
            if (t.anim != null) t.anim.cancel();
            t.anim = ValueAnimator.ofFloat(t.f, to);
            t.anim.setDuration(k == i ? 280 : 200);
            t.anim.setInterpolator(k == i ? Motion.SPRING : Motion.SMOOTH);
            t.anim.addUpdateListener(a -> setF(kk, (float) a.getAnimatedValue()));
            t.anim.start();
        }
        if (animate) {
            tabs[i].box.setScaleX(0.94f);
            tabs[i].box.animate().scaleX(1f).setDuration(260).setInterpolator(Motion.SPRING).withLayer().start();
        }
    }

    private void setF(int k, float f) { apply(tabs[k], k, f); }

    private void apply(Tab t, int k, float f) {
        t.f = f;
        float s = Math.max(0f, Math.min(1f, f));
        t.pill.setAlpha(Math.round(255 * s));
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) t.label.getLayoutParams();
        lp.width = Math.round(t.labelW * Math.max(0f, f));
        t.label.setLayoutParams(lp);
        t.label.setAlpha(s * s);
        ((LinearLayout.LayoutParams) t.box.getLayoutParams()).weight = 1f + 0.9f * f;
        int dimColor = UI.dark(getContext()) ? 0xFFB7ADAF : 0xFF51474A;
        int col = (int) argb.evaluate(s, dimColor, Color.WHITE);
        t.icon.setImageDrawable(UI.icon(getContext(), icons[k], 20, col));
        t.box.requestLayout();
    }
}
