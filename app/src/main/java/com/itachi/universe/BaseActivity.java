package com.itachi.universe;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

public abstract class BaseActivity extends AppCompatActivity {
    public static final String ADMIN_TELEGRAM_URL = "https://t.me/Use_r_tg";
    /** The shop bot. Used when the server cannot be reached to look it up. */
    public static final String SHOP_BOT = "Key_GenAi_Bot";

    @Override
    protected void attachBaseContext(android.content.Context newBase) {
        float sc = UI.screenScale(newBase);
        if (Math.abs(sc - 1.0f) > 0.01f) {
            android.content.res.Configuration cfg = new android.content.res.Configuration(newBase.getResources().getConfiguration());
            cfg.fontScale = sc;
            if (cfg.densityDpi > 0) {
                cfg.densityDpi = Math.max(160, Math.round(cfg.densityDpi * sc));
            }
            super.attachBaseContext(newBase.createConfigurationContext(cfg));
        } else {
            super.attachBaseContext(newBase);
        }
    }

    protected UI.GlassBackground bg;
    protected FrameLayout holder;
    private int insL, insT, insR, insB;

    /** Widest the content may be, in dp. On tablets and landscape it is centred instead of stretched. 0 = no limit. */
    protected int maxContentDp() { return 640; }

    private void fitHolder() {
        if (holder == null) return;
        int w = bg.getWidth(), cap = UI.dp(this, maxContentDp());
        int extra = maxContentDp() > 0 && w > cap ? (w - cap) / 2 : 0;
        int l = insL + extra, r = insR + extra;
        if (holder.getPaddingLeft() != l || holder.getPaddingRight() != r || holder.getPaddingTop() != insT || holder.getPaddingBottom() != insB)
            holder.setPadding(l, insT, r, insB);
    }

    /** Shows [content] on the glass background, below the status bar and above the nav bar. */
    protected void setScreen(View content) {
        applyScreenshotPolicy();
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        bg = new UI.GlassBackground(this);
        holder = new FrameLayout(this);
        holder.addView(content, new FrameLayout.LayoutParams(-1, -1));
        bg.addView(holder, new FrameLayout.LayoutParams(-1, -1));
        setContentView(bg);
        ViewCompat.setOnApplyWindowInsetsListener(bg, (v, insets) -> {
            Insets i = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            insL = i.left; insT = i.top; insR = i.right; insB = i.bottom;
            fitHolder();
            return insets;
        });
        bg.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> { if (r - l != or - ol) fitHolder(); });
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), bg);
        c.setAppearanceLightStatusBars(!UI.dark(this));
        c.setAppearanceLightNavigationBars(!UI.dark(this));
    }

    /** A vertical scroll area with 24dp padding; add your views to the returned column. */
    protected android.widget.LinearLayout column() {
        android.widget.LinearLayout col = new android.widget.LinearLayout(this);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setPadding(UI.dp(this, 24), UI.dp(this, 24), UI.dp(this, 24), UI.dp(this, 24));
        return col;
    }

    protected ScrollView scroll(View child) {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(child, new FrameLayout.LayoutParams(-1, -2));
        if (child instanceof android.view.ViewGroup) Motion.riseOnFirstDraw((android.view.ViewGroup) child);
        return sv;
    }

    /** Screens that show lectures return true, so they cannot be screenshotted or recorded. */
    protected boolean secure() { return false; }

    /** Dynamically enforces or clears FLAG_SECURE based on live server RemoteConfig. */
    public void applyScreenshotPolicy() {
        boolean block = RemoteConfig.blockScreenshotsGlobal() || (secure() && RemoteConfig.blockPlayerScreenshots());
        if (block) {
            getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyScreenshotPolicy();
    }

    protected boolean alive() { return !isFinishing() && !isDestroyed(); }

    /** Runs a server call in the background and calls back only while this screen is still open. */
    protected <T> void run(Api.Job<T> job, Api.Callback<T> cb) {
        Api.async(job, new Api.Callback<T>() {
            @Override public void onSuccess(T r) { if (alive()) cb.onSuccess(r); }
            @Override public void onError(Api.ApiException e) { if (alive()) cb.onError(e); }
        });
    }

    /** Same as run(), but callable from other classes. */
    public <T> void runJob(Api.Job<T> job, Api.Callback<T> cb) { run(job, cb); }

    public void toast(String m) { GlassToast.show(this, m); }

    protected void openAdminTelegram() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(RemoteConfig.adminTelegramUrl())));
        } catch (ActivityNotFoundException e) {
            toast("Could not open Telegram. Message @Use_r_tg directly.");
        }
    }

    /** Buying goes through the admin's Telegram chat. The Device ID is copied first, so it only needs pasting. */
    protected void openShopBot() {
        copyToClipboard(DeviceId.get(this), "Device ID copied. Paste it to the admin.");
        openAdminTelegram();
    }

    protected void copyToClipboard(String text, String done) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(android.content.ClipData.newPlainText("itachi", text));
        toast(done);
    }
}
