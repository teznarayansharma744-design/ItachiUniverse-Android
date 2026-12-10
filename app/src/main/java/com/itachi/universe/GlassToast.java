package com.itachi.universe;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/** A Material 3 frosted glass pill toast with red accent rim and lag-free GPU spring motion. */
public final class GlassToast {
    private GlassToast() {}

    private static View current;

    public static void show(Activity a, String msg) {
        if (a == null || a.isFinishing() || a.isDestroyed() || msg == null || msg.isEmpty()) return;
        ViewGroup content = a.findViewById(android.R.id.content);
        if (content == null) return;
        if (current != null && current.getParent() != null) ((ViewGroup) current.getParent()).removeView(current);

        boolean dark = UI.dark(a);
        TextView t = UI.tv(a, msg, 14, true, dark ? 0xFFECE7E8 : 0xFF1F1A1B);
        t.setGravity(Gravity.CENTER);
        t.setMaxWidth(UI.dp(a, 320));
        t.setPadding(UI.dp(a, 20), UI.dp(a, 12), UI.dp(a, 20), UI.dp(a, 12));
        GradientDrawable g = new GradientDrawable();
        g.setColor(dark ? 0xF01D1B1C : 0xF5FFFFFF);
        g.setCornerRadius(UI.dp(a, 28));
        g.setStroke(Math.max(1, UI.dp(a, 1)), dark ? 0x66E53950 : 0x4DC8102E);
        t.setBackground(g);
        t.setElevation(UI.dp(a, 10));

        int bottom = UI.dp(a, 36);
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(content);
        if (wi != null) {
            Insets i = wi.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            bottom += i.bottom;
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lp.bottomMargin = bottom;
        t.setAlpha(0f);
        t.setScaleX(0.92f);
        t.setScaleY(0.92f);
        t.setTranslationY(UI.dp(a, 26));
        content.addView(t, lp);
        current = t;
        t.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                .setDuration(300).setInterpolator(Motion.SPRING).withLayer().start();
        long hold = Math.min(4200, 1600 + msg.length() * 40L);
        t.postDelayed(() -> {
            if (t.getParent() == null) return;
            t.animate().alpha(0f).translationY(UI.dp(a, 16)).scaleX(0.95f).scaleY(0.95f)
                    .setDuration(180).withLayer()
                    .withEndAction(() -> {
                        if (t.getParent() != null) ((ViewGroup) t.getParent()).removeView(t);
                        if (current == t) current = null;
                    }).start();
        }, hold);
    }
}
