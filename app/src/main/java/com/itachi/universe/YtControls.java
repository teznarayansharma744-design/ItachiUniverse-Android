package com.itachi.universe;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.arknox.youtube.YouTubePlayerListener;
import com.arknox.youtube.YouTubePlayerView;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.Player;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.PlaybackParameters;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared custom playback controls for YouTube, direct-stream and offline video playback.
 *
 * Gestures: double tap left/right = -10s/+10s, double tap centre = play/pause,
 * swipe left/right = seek, swipe up/down on the left half = brightness, on the right half = volume,
 * long press = 2x speed (until you let go), single tap = show/hide controls.
 * Buttons: back, play/pause, +-10s, seek bar, speed, fit/fill/stretch, lock, fullscreen.
 */
public class YtControls extends FrameLayout {

    public interface Host {
        boolean isFullscreen();
        void toggleFullscreen();
        void onBack();
    }

    /** Every speed the player can offer. YouTube itself stops at 2x; saved and direct videos go up to 4x. */
    private static final float[] SPEEDS = {0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 3.5f, 4f};
    private static final float YT_MAX_SPEED = 2f;
    private static final String[] YT_QUALITY = {"Auto", "1080p", "720p", "480p", "360p", "240p"};
    private static final String[] YT_QUALITY_KEY = {"default", "hd1080", "hd720", "large", "medium", "small"};
    private static final String[] FIT_NAMES = {"Fit", "Fill", "Stretch"};
    private static final int NONE = 0, SEEK = 1, BRIGHT = 2, VOL = 3;
    private static final long HIDE_MS = 3500;

    private Activity act;
    private YouTubePlayerView yt;
    private ExoPlayer exo;
    private PlayerView exoView;
    private Host host;
    private AudioManager audio;
    private final Handler h = new Handler(Looper.getMainLooper());
    private GestureDetector gd;
    private int slop;
    private int maxVol;

    private FrameLayout controls;
    private ImageView playBtn, fsBtn, lockBtn, unlockBtn;
    private TextView curTime, durTime, speedBtn, fitBtn, qualBtn, hud;
    private SeekBar seek;

    private boolean playing, ended, locked, shown = true, userSeeking, longPress;
    private float pos, dur;
    private int speedIdx = 3, fitMode = 0, ytQualityIdx = 0;
    private int exoQualityHeight = 0;  // 0 = automatic
    private String[] streamQualLabels;
    private String[] streamQualSubtitles;
    private String[] streamQualShort;
    private int streamQualIdx = 0;
    private java.util.function.IntConsumer onStreamQualityPick;

    /** Connects Player 2's backend-extracted multi-quality streams to the Material 3 quality picker. */
    public void setStreamQualities(String[] labels, String[] subtitles, String[] shortLabels, int selectedIdx, java.util.function.IntConsumer onPick) {
        this.streamQualLabels = labels;
        this.streamQualSubtitles = subtitles;
        this.streamQualShort = shortLabels;
        this.streamQualIdx = selectedIdx;
        this.onStreamQualityPick = onPick;
        if (qualBtn != null && shortLabels != null && selectedIdx >= 0 && selectedIdx < shortLabels.length) {
            qualBtn.setText(shortLabels[selectedIdx]);
            stylePill(qualBtn, true);
        }
    }

    // drag state
    private int mode = NONE;
    private float downX, downY, seekBase, seekTarget, levelBase;

    private Runnable autoHide;
    private Runnable hideHud;
    private Runnable hideUnlock;

    public YtControls(Activity a, YouTubePlayerView player, String title, Host host) {
        this(a, player, null, null, title, host);
    }

    /** Same custom controls for locally downloaded and direct-stream videos. */
    public YtControls(Activity a, ExoPlayer player, PlayerView view, String title, Host host) {
        this(a, null, player, view, title, host);
    }

    private YtControls(Activity a, YouTubePlayerView youtube, ExoPlayer media, PlayerView view,
                       String title, Host host) {
        super(a);
        this.act = a;
        this.yt = youtube;
        this.exo = media;
        this.exoView = view;
        this.host = host;
        this.audio = (AudioManager) a.getSystemService(Context.AUDIO_SERVICE);
        this.maxVol = Math.max(1, audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
        this.slop = ViewConfiguration.get(a).getScaledTouchSlop();
        setClickable(true);

        autoHide = new Runnable() {
            @Override public void run() { if (playing && !userSeeking) hideControls(); }
        };
        hideHud = new Runnable() {
            @Override public void run() { hud.setVisibility(View.GONE); }
        };
        hideUnlock = new Runnable() {
            @Override public void run() { unlockBtn.setVisibility(View.GONE); }
        };

        buildUi(title == null ? "" : title);
        gd = new GestureDetector(a, new Gesture());

        if (yt != null) {
            yt.addListener(new YouTubePlayerListener() {
                @Override public void onPlaying(String videoId) { onMediaPlaying(); }
                @Override public void onPaused(String videoId) { onMediaPaused(); }
                @Override public void onEnded(String videoId) { onMediaEnded(); }
                @Override public void onTimeUpdate(float currentTime, float duration) {
                    pos = currentTime; dur = duration;
                    if (!userSeeking && mode != SEEK) updateSeek();
                }
            });
        } else if (exo != null) {
            exo.addListener(new Player.Listener() {
                @Override public void onIsPlayingChanged(boolean isPlaying) {
                    if (isPlaying) onMediaPlaying(); else onMediaPaused();
                }
                @Override public void onPlaybackStateChanged(int state) {
                    if (state == Player.STATE_ENDED) onMediaEnded();
                    else if (state == Player.STATE_READY) updatePlayIcon();
                }
            });
            h.post(exoTicker);
        }
    }

    private void onMediaPlaying() {
        playing = true; ended = false; updatePlayIcon(); scheduleHide();
    }
    private void onMediaPaused() {
        playing = false; updatePlayIcon(); if (!locked) showControls();
    }
    private void onMediaEnded() {
        playing = false; ended = true; updatePlayIcon(); if (!locked) showControls();
        if (onEnded != null) onEnded.run();
    }

    private Runnable onEnded;
    /** Called once when the video reaches its end (used for auto-play of the next lecture). */
    public void setOnEnded(Runnable r) { onEnded = r; }

    private ImageView prevBtn, nextBtn, playlistBtn;
    private Runnable onPlaylist;

    /** Playlist button in the top bar; it only shows in landscape / fullscreen, and only when set. */
    public void setOnPlaylist(Runnable r) { onPlaylist = r; updatePlaylistBtn(); }

    private void updatePlaylistBtn() {
        if (playlistBtn != null) playlistBtn.setVisibility(onPlaylist != null && host.isFullscreen() ? View.VISIBLE : View.GONE);
    }
    private Runnable onPrev, onNext;

    /** Shows the previous / next lecture buttons next to play (like PLAYit). */
    public void setNeighbours(boolean hasPrev, boolean hasNext, Runnable prev, Runnable next) {
        onPrev = prev;
        onNext = next;
        if (prevBtn != null) prevBtn.setVisibility(hasPrev ? View.VISIBLE : View.GONE);
        if (nextBtn != null) nextBtn.setVisibility(hasNext ? View.VISIBLE : View.GONE);
    }
    public float currentSeconds() { return pos; }
    public float durationSeconds() { return dur; }
    public void seekToSeconds(float t) {
        mediaSeek(t);
        pos = t;
        updateSeek();
    }
    private final Runnable exoTicker = new Runnable() {
        @Override public void run() {
            if (exo == null) return;
            pos = exo.getCurrentPosition() / 1000f;
            long d = exo.getDuration();
            dur = d > 0 ? d / 1000f : 0f;
            if (!userSeeking && mode != SEEK) updateSeek();
            h.postDelayed(this, 250);
        }
    };

    private void mediaSeek(float seconds) {
        if (yt != null) yt.seekTo(seconds);
        else if (exo != null) exo.seekTo(Math.max(0L, (long) (seconds * 1000f)));
    }
    private void mediaPlay() { if (yt != null) yt.play(); else if (exo != null) exo.play(); }
    private void mediaPause() { if (yt != null) yt.pause(); else if (exo != null) exo.pause(); }
    private void mediaSpeed(float speed) {
        if (yt != null) yt.setSpeed(speed);
        else if (exo != null) exo.setPlaybackParameters(new PlaybackParameters(speed));
    }

    // ------------------------------------------------------------------ UI

    private int dp(float v) { return UI.dp(getContext(), v); }

    private TextView txt(String s, float sp) {
        TextView t = new TextView(getContext());
        t.setText(s);
        t.setTextColor(Color.WHITE);
        t.setTextSize(sp);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(UI.font(getContext(), 1));
        return t;
    }

    /** A round Material 3 frosted dark-glass button holding a line icon. */
    private ImageView iconRound(int res, int iconDp, int sizeDp) {
        ImageView v = new ImageView(getContext());
        v.setScaleType(ImageView.ScaleType.CENTER);
        v.setImageDrawable(UI.icon(getContext(), res, iconDp, Color.WHITE));
        v.setBackground(UI.box(0xA8161314, dp(sizeDp), 0x33FFFFFF, dp(1)));
        v.setForeground(UI.rippleOver(getContext(), dp(sizeDp)));
        v.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        Motion.press(v);
        return v;
    }

    /** Same, for the 10 second jumps: the arrow with the number inside. */
    private FrameLayout skipButton(boolean forward) {
        FrameLayout f = new FrameLayout(getContext());
        f.setBackground(UI.box(0xA8161314, dp(44), 0x33FFFFFF, dp(1)));
        f.setForeground(UI.rippleOver(getContext(), dp(44)));
        ImageView ic = new ImageView(getContext());
        ic.setScaleType(ImageView.ScaleType.CENTER);
        ic.setImageDrawable(UI.icon(getContext(), forward ? R.drawable.ic_forward : R.drawable.ic_rewind, 26, Color.WHITE));
        f.addView(ic, new FrameLayout.LayoutParams(-1, -1));
        TextView n = txt("10", 9);
        f.addView(n, new FrameLayout.LayoutParams(-1, -1));
        f.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        Motion.press(f);
        return f;
    }

    /** Material 3 dark frosted obsidian pill (always crisp over video in both light & dark themes). */
    private void stylePill(TextView t, boolean accent) {
        int bg = accent ? 0xD94A0D16 : 0xC4181416;
        int stroke = accent ? 0xFFE53950 : 0x3DFFFFFF;
        t.setBackground(UI.box(bg, dp(16), stroke, dp(1)));
        t.setForeground(UI.rippleOver(getContext(), dp(16)));
        t.setTextColor(accent ? 0xFFFFD9DC : Color.WHITE);
    }

    private TextView pillLabel(String text, int minWidthDp) {
        TextView t = txt(text, 12);
        t.setPadding(dp(12), 0, dp(12), 0);
        stylePill(t, false);
        t.setMinWidth(dp(minWidthDp));
        Motion.press(t);
        return t;
    }

    private TextView round(String s, float sp, int sizeDp) {
        TextView t = txt(s, sp);
        t.setBackground(UI.box(0x66000000, dp(sizeDp), 0, 0));
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)));
        return t;
    }

    private void buildUi(String title) {
        Context c = getContext();
        controls = new FrameLayout(c);

        // dark gradients so white text stays readable on any video
        View top = new View(c);
        top.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xB0000000, 0}));
        controls.addView(top, new FrameLayout.LayoutParams(-1, dp(70), Gravity.TOP));
        View bot = new View(c);
        bot.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xC0000000, 0}));
        controls.addView(bot, new FrameLayout.LayoutParams(-1, dp(100), Gravity.BOTTOM));

        // top row: back + title
        LinearLayout topRow = new LinearLayout(c);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = new ImageView(c);
        back.setScaleType(ImageView.ScaleType.CENTER);
        back.setImageDrawable(UI.icon(c, R.drawable.ic_back, 22, Color.WHITE));
        back.setOnClickListener(v -> host.onBack());
        topRow.addView(back, new LinearLayout.LayoutParams(dp(44), dp(40)));
        TextView ttl = txt(title, 14);
        ttl.setSingleLine(true);
        ttl.setEllipsize(TextUtils.TruncateAt.END);
        ttl.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        topRow.addView(ttl, new LinearLayout.LayoutParams(0, -2, 1f));
        playlistBtn = new ImageView(c);
        playlistBtn.setScaleType(ImageView.ScaleType.CENTER);
        playlistBtn.setImageDrawable(UI.icon(c, R.drawable.ic_playlist, 24, Color.WHITE));
        playlistBtn.setOnClickListener(v -> { if (onPlaylist != null) onPlaylist.run(); });
        playlistBtn.setVisibility(View.GONE);
        topRow.addView(playlistBtn, new LinearLayout.LayoutParams(dp(48), dp(40)));
        controls.addView(topRow, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // centre: -10s, play/pause, +10s
        LinearLayout center = new LinearLayout(c);
        center.setOrientation(LinearLayout.HORIZONTAL);
        center.setGravity(Gravity.CENTER);
        FrameLayout b10 = skipButton(false);
        b10.setOnClickListener(v -> { skip(-10); scheduleHide(); });
        playBtn = iconRound(R.drawable.ic_play, 28, 56);
        playBtn.setOnClickListener(v -> { togglePlay(); scheduleHide(); });
        FrameLayout f10 = skipButton(true);
        f10.setOnClickListener(v -> { skip(10); scheduleHide(); });
        LinearLayout.LayoutParams m = new LinearLayout.LayoutParams(dp(44), dp(44));
        m.setMargins(dp(18), 0, dp(18), 0);
        center.addView(b10, m);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(dp(56), dp(56));
        center.addView(playBtn, mp);
        LinearLayout.LayoutParams m2 = new LinearLayout.LayoutParams(dp(44), dp(44));
        m2.setMargins(dp(18), 0, dp(18), 0);
        center.addView(f10, m2);
        // previous / next lecture, shown only when there is one to go to
        prevBtn = iconRound(R.drawable.ic_skip_prev, 22, 40);
        prevBtn.setOnClickListener(v -> { if (onPrev != null) onPrev.run(); });
        nextBtn = iconRound(R.drawable.ic_skip_next, 22, 40);
        nextBtn.setOnClickListener(v -> { if (onNext != null) onNext.run(); });
        center.addView(prevBtn, 0, new LinearLayout.LayoutParams(dp(40), dp(40)));
        center.addView(nextBtn, new LinearLayout.LayoutParams(dp(40), dp(40)));
        prevBtn.setVisibility(View.GONE);
        nextBtn.setVisibility(View.GONE);
        controls.addView(center, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        // lock button (left, middle)
        lockBtn = iconRound(R.drawable.ic_lock, 18, 40);
        lockBtn.setOnClickListener(v -> lock());
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.START | Gravity.CENTER_VERTICAL);
        lp.setMargins(dp(10), 0, 0, 0);
        controls.addView(lockBtn, lp);

        // bottom: time + seek bar, then speed / fit / fullscreen
        LinearLayout bottom = new LinearLayout(c);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(10), 0, dp(10), dp(2));

        LinearLayout row1 = new LinearLayout(c);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        curTime = txt("00:00", 12);
        durTime = txt("--:--", 12);
        seek = new SeekBar(c);
        seek.setMax(1000);
        seek.setProgressTintList(ColorStateList.valueOf(UI.TEAL));
        seek.setThumbTintList(ColorStateList.valueOf(UI.TEAL));
        seek.setProgressBackgroundTintList(ColorStateList.valueOf(0x66FFFFFF));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && dur > 0) curTime.setText(fmt(p / 1000f * dur));
            }
            @Override public void onStartTrackingTouch(SeekBar sb) {
                userSeeking = true;
                h.removeCallbacks(autoHide);
            }
            @Override public void onStopTrackingTouch(SeekBar sb) {
                userSeeking = false;
                if (dur > 0) {
                    float t = sb.getProgress() / 1000f * dur;
                    mediaSeek(t);
                    pos = t;
                }
                scheduleHide();
            }
        });
        row1.addView(curTime, new LinearLayout.LayoutParams(dp(46), dp(32)));
        row1.addView(seek, new LinearLayout.LayoutParams(0, dp(32), 1f));
        row1.addView(durTime, new LinearLayout.LayoutParams(dp(46), dp(32)));
        bottom.addView(row1, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout row2 = new LinearLayout(c);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        speedBtn = pillLabel("1x", 46);
        speedBtn.setOnClickListener(v -> showSpeedMenu());
        qualBtn = pillLabel("Auto", 56);
        qualBtn.setOnClickListener(v -> showQualityMenu());
        fitBtn = pillLabel(FIT_NAMES[0], 56);
        fitBtn.setOnClickListener(v -> cycleFit());
        fsBtn = new ImageView(c);
        fsBtn.setScaleType(ImageView.ScaleType.CENTER);
        fsBtn.setImageDrawable(UI.icon(c, R.drawable.ic_fullscreen, 22, Color.WHITE));
        fsBtn.setOnClickListener(v -> { host.toggleFullscreen(); scheduleHide(); });
        LinearLayout.LayoutParams sp1 = new LinearLayout.LayoutParams(-2, dp(28));
        LinearLayout.LayoutParams sp2 = new LinearLayout.LayoutParams(-2, dp(28));
        LinearLayout.LayoutParams sp3 = new LinearLayout.LayoutParams(-2, dp(28));
        sp2.setMargins(dp(8), 0, 0, 0);
        sp3.setMargins(dp(8), 0, 0, 0);
        row2.addView(speedBtn, sp1);
        row2.addView(qualBtn, sp2);
        row2.addView(fitBtn, sp3);
        row2.addView(new View(c), new LinearLayout.LayoutParams(0, 1, 1f));
        row2.addView(fsBtn, new LinearLayout.LayoutParams(dp(44), dp(32)));
        bottom.addView(row2, new LinearLayout.LayoutParams(-1, -2));
        controls.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        addView(controls, new FrameLayout.LayoutParams(-1, -1));

        // shown only while the screen is locked (after a tap)
        unlockBtn = iconRound(R.drawable.ic_unlock, 18, 40);
        unlockBtn.setVisibility(View.GONE);
        unlockBtn.setOnClickListener(v -> unlock());
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.START | Gravity.CENTER_VERTICAL);
        up.setMargins(dp(10), 0, 0, 0);
        addView(unlockBtn, up);

        // feedback pill for gestures
        hud = txt("", 14);
        hud.setPadding(dp(16), dp(8), dp(16), dp(8));
        hud.setBackground(UI.box(0xD8161314, dp(20), 0x66E53950, dp(1)));
        hud.setVisibility(View.GONE);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hp.setMargins(0, dp(44), 0, 0);
        addView(hud, hp);
    }

    // ------------------------------------------------------------------ gestures

    private class Gesture extends GestureDetector.SimpleOnGestureListener {
        @Override public boolean onDown(MotionEvent e) { return true; }

        @Override public boolean onSingleTapConfirmed(MotionEvent e) {
            if (locked) showUnlock();
            else if (shown) hideControls();
            else showControls();
            return true;
        }

        @Override public boolean onDoubleTap(MotionEvent e) {
            if (locked) return true;
            float x = e.getX() / Math.max(1, getWidth());
            if (x < 0.4f) skip(-10);
            else if (x > 0.6f) skip(10);
            else togglePlay();
            return true;
        }

        @Override public void onLongPress(MotionEvent e) {
            if (locked || mode != NONE) return;
            longPress = true;
            mediaSpeed(2f);
            showHud("2x  \u25B6\u25B6", 0);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        gd.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                mode = NONE;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!locked && !longPress) drag(e);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                endGesture();
                break;
            default:
                break;
        }
        return true;
    }

    private void drag(MotionEvent e) {
        float dx = e.getX() - downX, dy = e.getY() - downY;
        if (mode == NONE) {
            if (Math.abs(dx) < slop * 2 && Math.abs(dy) < slop * 2) return;
            if (Math.abs(dx) > Math.abs(dy)) {
                if (dur <= 0) return;
                mode = SEEK;
                seekBase = pos;
                seekTarget = pos;
            } else if (downX < getWidth() / 2f) {
                mode = BRIGHT;
                levelBase = getBrightness();
            } else {
                mode = VOL;
                levelBase = audio.getStreamVolume(AudioManager.STREAM_MUSIC) / (float) maxVol;
            }
        }
        float range = Math.max(1, getHeight() * 0.8f);
        switch (mode) {
            case SEEK:
                seekTarget = clamp(seekBase + dx / Math.max(1, getWidth()) * 120f, 0f, dur);
                float diff = seekTarget - seekBase;
                showHud(fmt(seekTarget) + " / " + fmt(dur) + "   (" + (diff >= 0 ? "+" : "-")
                        + Math.abs((int) diff) + "s)", 0);
                break;
            case BRIGHT: {
                float v = clamp(levelBase - dy / range, 0.02f, 1f);
                setBrightness(v);
                showHud("Brightness " + Math.round(v * 100) + "%", 0);
                break;
            }
            case VOL: {
                float v = clamp(levelBase - dy / range, 0f, 1f);
                int vol = Math.round(v * maxVol);
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, vol, 0);
                showHud("Volume " + Math.round(100f * vol / maxVol) + "%", 0);
                break;
            }
            default:
                break;
        }
    }

    private void endGesture() {
        if (mode == SEEK && dur > 0) {
            mediaSeek(seekTarget);
            pos = seekTarget;
            updateSeek();
        }
        if (longPress) {
            longPress = false;
            mediaSpeed(SPEEDS[speedIdx]);
        }
        if (hud.getVisibility() == View.VISIBLE) {
            h.removeCallbacks(hideHud);
            h.postDelayed(hideHud, 500);
        }
        mode = NONE;
    }

    // ------------------------------------------------------------------ actions

    private void togglePlay() {
        if (ended) {
            ended = false;
            playing = true;
            mediaSeek(0);
            mediaPlay();
        } else if (playing) {
            playing = false;
            mediaPause();
        } else {
            playing = true;
            mediaPlay();
        }
        updatePlayIcon();
    }

    private void skip(int sec) {
        float t = pos + sec;
        t = dur > 0 ? clamp(t, 0f, dur) : Math.max(0f, t);
        if (yt != null) yt.seekBy(sec);   // relative to the real position, never to a stale one
        else mediaSeek(t);
        pos = t;
        updateSeek();
        showHud(sec > 0 ? "+" + sec + "s" : sec + "s", 600);
    }

    private void applySpeed(float sp) {
        for (int i = 0; i < SPEEDS.length; i++) if (SPEEDS[i] == sp) speedIdx = i;
        mediaSpeed(sp);
        speedBtn.setText(speedLabel(sp));
        stylePill(speedBtn, sp != 1f);
        showHud("Speed " + speedLabel(sp), 700);
    }

    /** A list of every speed, up to 4x (YouTube's own player stops at 2x). */
    private void showSpeedMenu() {
        h.removeCallbacks(autoHide);
        int max = yt != null ? (int) (YT_MAX_SPEED * 100) : 400;
        List<Float> list = new ArrayList<>();
        for (float sp : SPEEDS) if ((int) (sp * 100) <= max) list.add(sp);
        String[] names = new String[list.size()];
        int checked = 0;
        for (int i = 0; i < names.length; i++) {
            names[i] = list.get(i) == 1f ? "Normal" : speedLabel(list.get(i));
            if (list.get(i) == SPEEDS[speedIdx]) checked = i;
        }
        GlassDialog.menu(act, yt != null ? "Playback speed (YouTube max 2x)" : "Playback speed", names, checked, i -> {
            applySpeed(list.get(i));
            scheduleHide();
        });
    }

    private void showQualityMenu() {
        h.removeCallbacks(autoHide);
        if (streamQualLabels != null && streamQualLabels.length > 0 && onStreamQualityPick != null) {
            GlassDialog.menu(act, "Video Quality", streamQualLabels, streamQualSubtitles, streamQualIdx, i -> {
                streamQualIdx = i;
                String shortLbl = (streamQualShort != null && i < streamQualShort.length) ? streamQualShort[i] : streamQualLabels[i];
                qualBtn.setText(shortLbl);
                stylePill(qualBtn, true);
                showHud("Quality " + shortLbl, 1000);
                onStreamQualityPick.accept(i);
                scheduleHide();
            });
            return;
        }
        if (yt != null) {
            String[] ytSubs = {
                    "Adapts automatically to your connection",
                    "Ultra sharp Full HD",
                    "Crisp HD playback",
                    "Balanced quality & data",
                    "Data saver quality",
                    "Low bandwidth mode"
            };
            GlassDialog.menu(act, "Video Quality", YT_QUALITY, ytSubs, ytQualityIdx, i -> {
                ytQualityIdx = i;
                yt.setQuality(YT_QUALITY_KEY[i]);
                qualBtn.setText(YT_QUALITY[i]);
                stylePill(qualBtn, i > 0);
                showHud("Quality " + YT_QUALITY[i] + " (YouTube may adjust it)", 1400);
                scheduleHide();
            });
            return;
        }
        if (exo == null) return;
        // collect the video qualities this file or stream really contains
        final List<Integer> heights = new ArrayList<>();
        final List<TrackSelectionOverride> overrides = new ArrayList<>();
        for (Tracks.Group g : exo.getCurrentTracks().getGroups()) {
            if (g.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int i = 0; i < g.length; i++) {
                if (!g.isTrackSupported(i)) continue;
                Format f = g.getTrackFormat(i);
                if (f.height <= 0 || heights.contains(f.height)) continue;
                int at = 0;
                while (at < heights.size() && heights.get(at) > f.height) at++;
                heights.add(at, f.height);
                overrides.add(at, new TrackSelectionOverride(g.getMediaTrackGroup(), i));
            }
        }
        if (heights.size() < 2) {
            showHud(heights.isEmpty() ? "Quality is not available yet" : "This video has only one quality (" + heights.get(0) + "p)", 1600);
            scheduleHide();
            return;
        }
        String[] names = new String[heights.size() + 1];
        String[] subs = new String[heights.size() + 1];
        names[0] = "Auto";
        subs[0] = "Best quality for your connection";
        int checked = 0;
        for (int i = 0; i < heights.size(); i++) {
            int ht = heights.get(i);
            names[i + 1] = ht >= 1080 ? (ht + "p • Full HD") : ht >= 720 ? (ht + "p • HD") : (ht + "p");
            subs[i + 1] = "Fixed stream resolution";
            if (ht == exoQualityHeight) checked = i + 1;
        }
        GlassDialog.menu(act, "Video Quality", names, subs, checked, i -> {
            androidx.media3.common.TrackSelectionParameters.Builder b = exo.getTrackSelectionParameters().buildUpon();
            if (i == 0) {
                exoQualityHeight = 0;
                b.clearOverridesOfType(C.TRACK_TYPE_VIDEO);
                qualBtn.setText("Auto");
                stylePill(qualBtn, false);
            } else {
                exoQualityHeight = heights.get(i - 1);
                b.setOverrideForType(overrides.get(i - 1));
                qualBtn.setText(exoQualityHeight + "p");
                stylePill(qualBtn, true);
            }
            exo.setTrackSelectionParameters(b.build());
            showHud("Quality " + (i == 0 ? "Auto" : exoQualityHeight + "p"), 900);
            scheduleHide();
        });
    }

    private void cycleFit() {
        fitMode = (fitMode + 1) % FIT_NAMES.length;
        if (yt != null) yt.setFitMode(fitMode);
        else if (exoView != null) {
            int[] modes = {AspectRatioFrameLayout.RESIZE_MODE_FIT,
                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                    AspectRatioFrameLayout.RESIZE_MODE_FILL};
            exoView.setResizeMode(modes[fitMode]);
        }
        fitBtn.setText(FIT_NAMES[fitMode]);
        showHud(FIT_NAMES[fitMode], 700);
        scheduleHide();
    }

    private void lock() {
        locked = true;
        hideControls();
        showHud("Screen locked", 900);
        showUnlock();
    }

    private void unlock() {
        locked = false;
        h.removeCallbacks(hideUnlock);
        unlockBtn.setVisibility(View.GONE);
        showHud("Screen unlocked", 700);
        showControls();
    }

    private void showUnlock() {
        unlockBtn.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideUnlock);
        h.postDelayed(hideUnlock, 2500);
    }

    private void showControls() {
        shown = true;
        updatePlaylistBtn();
        controls.animate().cancel();
        if (controls.getVisibility() != View.VISIBLE) {
            controls.setAlpha(0f);
            controls.setVisibility(View.VISIBLE);
        }
        controls.animate().alpha(1f).setDuration(180).withLayer().start();
        scheduleHide();
    }

    private void hideControls() {
        shown = false;
        h.removeCallbacks(autoHide);
        controls.animate().cancel();
        controls.animate().alpha(0f).setDuration(160).withLayer()
                .withEndAction(() -> { if (!shown) controls.setVisibility(View.GONE); }).start();
    }

    private void scheduleHide() {
        h.removeCallbacks(autoHide);
        if (shown && playing && !userSeeking) h.postDelayed(autoHide, HIDE_MS);
    }

    private void showHud(String text, long hideAfterMs) {
        hud.setText(text);
        hud.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideHud);
        if (hideAfterMs > 0) h.postDelayed(hideHud, hideAfterMs);
    }

    // ------------------------------------------------------------------ state -> views

    private void updatePlayIcon() {
        playBtn.setImageDrawable(UI.icon(getContext(), ended ? R.drawable.ic_replay : (playing ? R.drawable.ic_pause : R.drawable.ic_play), 28, Color.WHITE));
    }

    private void updateSeek() {
        curTime.setText(fmt(pos));
        durTime.setText(dur > 0 ? fmt(dur) : "--:--");
        seek.setProgress(dur > 0 ? (int) (clamp(pos / dur, 0f, 1f) * 1000) : 0);
    }

    // ------------------------------------------------------------------ brightness

    private float getBrightness() {
        WindowManager.LayoutParams lp = act.getWindow().getAttributes();
        if (lp.screenBrightness >= 0) return lp.screenBrightness;
        try {
            return Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS) / 255f;
        } catch (Exception e) {
            return 0.5f;
        }
    }

    private void setBrightness(float v) {
        WindowManager.LayoutParams lp = act.getWindow().getAttributes();
        lp.screenBrightness = v;
        act.getWindow().setAttributes(lp);
    }

    // ------------------------------------------------------------------ helpers

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private static String speedLabel(float s) {
        return (s == (int) s ? String.valueOf((int) s) : String.valueOf(s)) + "x";
    }

    private static String fmt(float seconds) {
        int t = Math.max(0, (int) seconds);
        int hh = t / 3600, mm = (t % 3600) / 60, ss = t % 60;
        return hh > 0 ? String.format(Locale.US, "%d:%02d:%02d", hh, mm, ss)
                : String.format(Locale.US, "%02d:%02d", mm, ss);
    }

    @Override protected void onDetachedFromWindow() {
        h.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
