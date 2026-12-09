package com.itachi.universe;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

/** Wrap a screen in this and a clear sideways drag (like Instagram) calls onSwipe(+1) for next tab, onSwipe(-1) for previous. */
public class SwipeFrame extends FrameLayout {
    public interface OnSwipe { void on(int dir); }

    public boolean enabled = true;
    /** Called whenever anything inside changes (scroll, image loaded, animation); used to redraw glass above it. */
    public Runnable onContentChanged;
    private OnSwipe cb;
    private final int slop;
    private float downX, downY;
    private boolean dragging, fired;

    public SwipeFrame(Context c, OnSwipe cb) {
        super(c);
        this.cb = cb;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override public void onDescendantInvalidated(android.view.View child, android.view.View target) {
        super.onDescendantInvalidated(child, target);
        if (onContentChanged != null) onContentChanged.run();
    }

    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!enabled) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX(); downY = e.getY(); dragging = false; fired = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 1.8f) { dragging = true; return true; }
                break;
            default:
        }
        return false;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) return super.onTouchEvent(e);
        float dx = e.getX() - downX;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                if (!fired && Math.abs(dx) > getWidth() * 0.22f) { fired = true; if (cb != null) cb.on(dx < 0 ? 1 : -1); }
                return true;
            case MotionEvent.ACTION_UP:
                if (!fired && Math.abs(dx) > getWidth() * 0.12f && cb != null) cb.on(dx < 0 ? 1 : -1);
                dragging = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                return true;
            default:
                return true;
        }
    }
}
