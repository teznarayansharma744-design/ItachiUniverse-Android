package com.itachi.universe;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/** One switch for the live glass (blur + lens) effects. On by default; Android 12+ shows the blur, 13+ also bends the edges. */
public final class LiquidFx {
    private LiquidFx() {}

    private static Boolean on;

    public static boolean supported() { return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S; }

    public static boolean enabled(Context c) {
        if (!supported()) return false;
        if (on == null) {
            SharedPreferences p = c.getApplicationContext().getSharedPreferences("ui", Context.MODE_PRIVATE);
            on = p.getBoolean("liquid", true);
        }
        return on;
    }

    public static void set(Context c, boolean v) {
        on = v;
        c.getApplicationContext().getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putBoolean("liquid", v).apply();
    }
}
