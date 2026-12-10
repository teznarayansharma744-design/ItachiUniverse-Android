package com.itachi.universe;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.res.ResourcesCompat;

import java.util.function.IntConsumer;

/**
 * Material 3 solid-red frosted-glass pop-ups with lag-free GPU spring animations.
 * Sets window blur once (no per-frame WindowManager IPC) so opening/closing stays silky smooth.
 */
public class GlassDialog extends Dialog {
    private final Content spec;
    private View card;
    private View anchor;
    private boolean closing;
    private final java.util.ArrayList<View> rows = new java.util.ArrayList<>();

    private static Typeface displayFont;

    private static Typeface displayTypeface(Context c) {
        if (displayFont == null) {
            try { displayFont = ResourcesCompat.getFont(c.getApplicationContext(), R.font.inter_display_bold); }
            catch (Exception ignored) {}
            if (displayFont == null) displayFont = UI.font(c, 2);
        }
        return displayFont;
    }

    private static final class Content {
        CharSequence title, message;
        View view;
        CharSequence posText, negText, neuText;
        DialogInterface.OnClickListener pos, neg, neu;
        boolean cancelable = true;
        String[] items;
        String[] subtitles;
        IntConsumer onItem;
        int checked = -1;
        View anchor;
    }

    public static class Builder {
        private final Context ctx;
        private final Content c = new Content();
        public Builder(Context ctx) { this.ctx = ctx; }
        public Builder setTitle(CharSequence t) { c.title = t; return this; }
        public Builder setMessage(CharSequence m) { c.message = m; return this; }
        public Builder setView(View v) { c.view = v; return this; }
        public Builder setCancelable(boolean b) { c.cancelable = b; return this; }
        public Builder setPositiveButton(CharSequence t, DialogInterface.OnClickListener l) { c.posText = t; c.pos = l; return this; }
        public Builder setNegativeButton(CharSequence t, DialogInterface.OnClickListener l) { c.negText = t; c.neg = l; return this; }
        public Builder setNeutralButton(CharSequence t, DialogInterface.OnClickListener l) { c.neuText = t; c.neu = l; return this; }
        public GlassDialog create() { return new GlassDialog(ctx, c); }
        public GlassDialog show() { GlassDialog d = create(); d.show(); return d; }
    }

    public static void menu(Context ctx, String title, String[] items, IntConsumer onPick) {
        menu(ctx, title, items, -1, onPick);
    }

    public static void menu(Context ctx, String title, String[] items, int checked, IntConsumer onPick) {
        menu(ctx, title, items, null, checked, onPick);
    }

    public static void menu(Context ctx, String title, String[] items, String[] subtitles, int checked, IntConsumer onPick) {
        Content c = new Content();
        c.checked = checked;
        c.title = title;
        c.items = items;
        c.subtitles = subtitles;
        c.onItem = onPick;
        new GlassDialog(ctx, c).show();
    }

    public static void menu(Context ctx, View anchor, String title, String[] items, IntConsumer onPick) {
        Content c = new Content();
        c.title = title; c.items = items; c.onItem = onPick; c.anchor = anchor;
        new GlassDialog(ctx, c).show();
    }

    private GlassDialog(Context ctx, Content spec) {
        super(ctx, R.style.GlassDialogTheme);
        this.spec = spec;
        setCancelable(spec.cancelable);
        setCanceledOnTouchOutside(spec.cancelable);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Context c = getContext();
        boolean dark = UI.dark(c);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            w.setDimAmount(dark ? 0.48f : 0.30f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            // Set blur once (no per-frame WindowManager IPC) when live glass is enabled.
            if (Build.VERSION.SDK_INT >= 31 && LiquidFx.enabled(c)) {
                w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.setBlurBehindRadius(UI.dp(c, 18));
                w.setAttributes(lp);
            }
        }

        FrameLayout root = new FrameLayout(c);
        root.setOnClickListener(v -> { if (spec.cancelable) cancel(); });
        int margin = UI.dp(c, 24);
        root.setPadding(margin, margin, margin, margin);

        card = buildCard(c);
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
                Math.min(UI.dp(c, 360), c.getResources().getDisplayMetrics().widthPixels - 2 * margin),
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        card.setClickable(true);
        anchor = spec.anchor;
        if (anchor != null) {
            int[] loc = new int[2];
            anchor.getLocationOnScreen(loc);
            int sw = c.getResources().getDisplayMetrics().widthPixels;
            int sh = c.getResources().getDisplayMetrics().heightPixels;
            root.setPadding(0, 0, 0, 0);
            cp.width = Math.min(UI.dp(c, 260), sw - UI.dp(c, 24));
            boolean right = loc[0] + anchor.getWidth() / 2 > sw / 2;
            cp.gravity = Gravity.TOP | (right ? Gravity.END : Gravity.START);
            int side = UI.dp(c, 12);
            if (right) cp.rightMargin = Math.max(side, sw - (loc[0] + anchor.getWidth()));
            else cp.leftMargin = Math.max(side, loc[0]);
            cp.topMargin = Math.min(Math.max(UI.dp(c, 8), loc[1] + anchor.getHeight() - UI.dp(c, 6)), sh - UI.dp(c, 220));
        }
        root.addView(card, cp);
        setContentView(root);

        card.setAlpha(0f);
        if (anchor != null) {
            card.setScaleX(0.82f);
            card.setScaleY(0.82f);
            card.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View v, int l, int t, int r, int bt, int ol, int ot, int or, int ob) {
                    v.removeOnLayoutChangeListener(this);
                    int[] loc = new int[2];
                    anchor.getLocationOnScreen(loc);
                    int[] rl = new int[2];
                    ((View) v.getParent()).getLocationOnScreen(rl);
                    v.setPivotX(Math.max(0, Math.min(v.getWidth(), loc[0] + anchor.getWidth() / 2f - rl[0] - v.getLeft())));
                    v.setPivotY(Math.max(0, Math.min(v.getHeight(), loc[1] + anchor.getHeight() / 2f - rl[1] - v.getTop())));
                    v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(Motion.SPRING).withLayer().start();
                    stagger(60);
                }
            });
        } else {
            card.setScaleX(0.92f);
            card.setScaleY(0.92f);
            card.setTranslationY(UI.dp(c, 16));
            card.post(() -> {
                card.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                        .setDuration(280).setInterpolator(Motion.SPRING).withLayer().start();
                stagger(50);
            });
        }
    }

    private void stagger(int startDelay) {
        float lift = UI.dp(getContext(), 6);
        for (int i = 0; i < rows.size(); i++) {
            View r = rows.get(i);
            r.setAlpha(0f);
            r.setTranslationY(lift);
            r.animate().alpha(1f).translationY(0f).setStartDelay(startDelay + Math.min(i, 8) * 18L).setDuration(220)
                    .setInterpolator(Motion.SMOOTH).withLayer().start();
        }
    }

    private View buildCard(Context c) {
        boolean dark = UI.dark(c);
        int primary = dark ? 0xFFE53950 : 0xFFC8102E;
        int primaryContainer = dark ? 0xFF4A0D16 : 0xFFFFDAD9;
        int onPrimaryContainer = dark ? 0xFFFFD9DC : 0xFF410006;
        int surfaceHigh = dark ? 0xFF262324 : 0xFFF3ECEC;
        int text = dark ? 0xFFECE7E8 : 0xFF1F1A1B;
        int dim = dark ? 0xFFB7ADAF : 0xFF51474A;

        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = UI.dp(c, 22);
        col.setPadding(pad, pad, pad, UI.dp(c, 18));

        float r = UI.dp(c, 28);
        GradientDrawable base = new GradientDrawable();
        base.setColor(dark ? 0xEB161516 : 0xF5FFFFFF);
        base.setCornerRadius(r);
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                dark ? new int[]{0x28FFFFFF, 0x05FFFFFF} : new int[]{0x66FFFFFF, 0x10FFFFFF});
        sheen.setCornerRadius(r);
        sheen.setStroke(Math.max(1, UI.dp(c, 1)), dark ? 0x45FFFFFF : 0x26000000);
        col.setBackground(new LayerDrawable(new android.graphics.drawable.Drawable[]{base, sheen}));
        col.setElevation(UI.dp(c, 16));

        if (spec.title != null && spec.title.length() > 0) {
            TextView t = UI.tv(c, spec.title.toString(), 20, true, text);
            t.setTypeface(displayTypeface(c));
            col.addView(t, UI.matchWrap());
            col.addView(UI.space(c, 8));
        }
        if (spec.message != null && spec.message.length() > 0) {
            TextView m = UI.tv(c, spec.message.toString(), 14.5f, false, dim);
            m.setLineSpacing(0, 1.18f);
            ScrollView sv = new ScrollView(c);
            sv.addView(m);
            final int maxMsgH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.34f);
            sv.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                ViewGroup.LayoutParams lp = sv.getLayoutParams();
                if (sv.getHeight() > maxMsgH && lp.height != maxMsgH) { lp.height = maxMsgH; sv.setLayoutParams(lp); }
            });
            col.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            col.addView(UI.space(c, 8));
        }
        if (spec.view != null) {
            if (spec.view.getParent() instanceof ViewGroup) ((ViewGroup) spec.view.getParent()).removeView(spec.view);
            ScrollView sv = new ScrollView(c);
            sv.setVerticalScrollBarEnabled(false);
            sv.addView(spec.view);
            int maxH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.55f);
            col.addView(sv, new LinearLayout.LayoutParams(-1, -2));
            sv.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                if (sv.getHeight() > maxH) { ViewGroup.LayoutParams lp = sv.getLayoutParams(); lp.height = maxH; sv.setLayoutParams(lp); }
            });
        }
        if (spec.items != null) {
            LinearLayout itemsCol = new LinearLayout(c);
            itemsCol.setOrientation(LinearLayout.VERTICAL);
            for (int i = 0; i < spec.items.length; i++) {
                final int idx = i;
                boolean danger = spec.items[i].toLowerCase().startsWith("delete") || spec.items[i].toLowerCase().startsWith("revoke");
                boolean sel = idx == spec.checked;
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                int rowText = danger ? primary : (sel ? onPrimaryContainer : text);
                LinearLayout textCol = new LinearLayout(c);
                textCol.setOrientation(LinearLayout.VERTICAL);
                TextView titleTv = UI.tv(c, spec.items[i], 15, true, rowText);
                textCol.addView(titleTv, UI.matchWrap());
                if (spec.subtitles != null && i < spec.subtitles.length && spec.subtitles[i] != null && !spec.subtitles[i].isEmpty()) {
                    TextView subTv = UI.tv(c, spec.subtitles[i], 12, false, sel ? rowText : dim);
                    subTv.setAlpha(sel ? 0.88f : 1f);
                    LinearLayout.LayoutParams subLp = UI.matchWrap();
                    subLp.topMargin = UI.dp(c, 2);
                    textCol.addView(subTv, subLp);
                }
                row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));
                if (spec.checked >= 0) {
                    FrameLayout badge = new FrameLayout(c);
                    int bSize = UI.dp(c, 22);
                    if (sel) {
                        badge.setBackground(UI.box(primary, bSize, 0, 0));
                        android.widget.ImageView ck = UI.iconView(c, R.drawable.ic_check, 14, Color.WHITE);
                        badge.addView(ck, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
                    } else {
                        badge.setBackground(UI.box(Color.TRANSPARENT, bSize, dark ? 0x55ECE7E8 : 0x451F1A1B, UI.dp(c, 1.5f)));
                    }
                    LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(bSize, bSize);
                    bLp.leftMargin = UI.dp(c, 12);
                    row.addView(badge, bLp);
                }
                row.setPadding(UI.dp(c, 16), UI.dp(c, 13), UI.dp(c, 14), UI.dp(c, 13));
                row.setBackground(UI.box(sel ? primaryContainer : surfaceHigh, UI.dp(c, 18), sel ? primary : (dark ? 0x18FFFFFF : 0x12000000), sel ? UI.dp(c, 1.5f) : UI.dp(c, 1)));
                row.setForeground(UI.rippleOver(c, UI.dp(c, 18)));
                row.setOnClickListener(v -> { dismiss(); if (spec.onItem != null) spec.onItem.accept(idx); });
                Motion.press(row);
                LinearLayout.LayoutParams lp = UI.matchWrap();
                lp.topMargin = UI.dp(c, i == 0 ? 4 : 8);
                itemsCol.addView(row, lp);
                rows.add(row);
            }
            ScrollView isv = new ScrollView(c);
            isv.setVerticalScrollBarEnabled(false);
            isv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            isv.addView(itemsCol);
            final int maxItemsH = (int) (c.getResources().getDisplayMetrics().heightPixels * 0.62f);
            isv.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
                ViewGroup.LayoutParams lp = isv.getLayoutParams();
                if (isv.getHeight() > maxItemsH && lp.height != maxItemsH) { lp.height = maxItemsH; isv.setLayoutParams(lp); }
            });
            col.addView(isv, new LinearLayout.LayoutParams(-1, -2));
            if (spec.checked > 0) isv.post(() -> {
                View selView = itemsCol.getChildAt(spec.checked);
                if (selView != null) isv.scrollTo(0, Math.max(0, selView.getTop() - UI.dp(c, 40)));
            });
        }

        int n = (spec.posText != null ? 1 : 0) + (spec.negText != null ? 1 : 0) + (spec.neuText != null ? 1 : 0);
        if (n > 0) {
            LinearLayout bar = new LinearLayout(c);
            final boolean stack = n == 3 && c.getResources().getDisplayMetrics().heightPixels > c.getResources().getDisplayMetrics().widthPixels;
            bar.setOrientation(stack ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            if (stack) {
                addButton(c, bar, spec.posText, spec.pos, DialogInterface.BUTTON_POSITIVE, true, true);
                addButton(c, bar, spec.negText, spec.neg, DialogInterface.BUTTON_NEGATIVE, false, true);
                addButton(c, bar, spec.neuText, spec.neu, DialogInterface.BUTTON_NEUTRAL, false, true);
            } else {
                if (spec.neuText != null) addButton(c, bar, spec.neuText, spec.neu, DialogInterface.BUTTON_NEUTRAL, false, false);
                if (spec.negText != null) addButton(c, bar, spec.negText, spec.neg, DialogInterface.BUTTON_NEGATIVE, false, false);
                if (spec.posText != null) addButton(c, bar, spec.posText, spec.pos, DialogInterface.BUTTON_POSITIVE, true, false);
            }
            LinearLayout.LayoutParams bp = UI.matchWrap();
            bp.topMargin = UI.dp(c, 16);
            col.addView(bar, bp);
        } else if (spec.items == null) {
            col.addView(UI.space(c, 6));
        }
        return col;
    }

    private void addButton(Context c, LinearLayout bar, CharSequence label, DialogInterface.OnClickListener l, int which, boolean primary, boolean stack) {
        boolean dark = UI.dark(c);
        int red = dark ? 0xFFE53950 : 0xFFC8102E;
        int neutralBg = dark ? 0xFF262324 : 0xFFE6D9DA;
        int neutralText = dark ? 0xFFECE7E8 : 0xFF1F1A1B;

        TextView b = UI.tv(c, label.toString(), 15, true, primary ? Color.WHITE : neutralText);
        b.setGravity(Gravity.CENTER);
        b.setPadding(UI.dp(c, 14), UI.dp(c, 13), UI.dp(c, 14), UI.dp(c, 13));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(primary ? red : neutralBg);
        bg.setCornerRadius(UI.dp(c, 26));
        b.setBackground(bg);
        b.setForeground(UI.rippleOver(c, UI.dp(c, 26)));
        b.setOnClickListener(v -> {
            dismiss();
            if (l != null) l.onClick(this, which);
        });
        Motion.press(b);
        LinearLayout.LayoutParams lp = stack ? UI.matchWrap() : new LinearLayout.LayoutParams(0, -2, 1f);
        if (bar.getChildCount() > 0) {
            if (stack) lp.topMargin = UI.dp(c, 8); else lp.leftMargin = UI.dp(c, 10);
        }
        bar.addView(b, lp);
    }

    @Override
    public void dismiss() {
        if (closing) return;
        Context c = getContext();
        if (card == null || !card.isAttachedToWindow() || !isShowing()
                || (c instanceof Activity && (((Activity) c).isFinishing() || ((Activity) c).isDestroyed()))) {
            try { super.dismiss(); } catch (Exception ignored) {}
            return;
        }
        closing = true;
        float to = anchor != null ? 0.85f : 0.94f;
        card.animate().alpha(0f).scaleX(to).scaleY(to).setDuration(160)
                .setInterpolator(new android.view.animation.AccelerateInterpolator(1.2f))
                .withLayer()
                .withEndAction(() -> { try { super.dismiss(); } catch (Exception ignored) {} }).start();
    }
}
