package com.itachi.universe;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/** Lecture thumbnails: loaded once from the server, then kept in memory and on the phone. */
public final class Thumbs {
    private Thumbs() {}

    private static final LruCache<Integer, Bitmap> mem = new LruCache<>(40);
    private static final Set<Integer> missing = Collections.synchronizedSet(new HashSet<>());

    private static File file(Context c, int id) {
        File d = new File(c.getCacheDir(), "thumbs");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return new File(d, id + ".jpg");
    }

    /** Fills [iv] with the thumbnail of lecture [id]. Does nothing when the lecture has none (the card keeps its gradient). */
    public static void load(Context c, ImageView iv, int id) {
        final Context app = c.getApplicationContext();
        iv.setTag(R.id.thumb_tag, id);
        Bitmap hit = mem.get(id);
        if (hit != null) { iv.setImageBitmap(hit); return; }
        iv.setImageDrawable(null);
        if (missing.contains(id)) return;
        Api.async(() -> {
            File f = file(app, id);
            byte[] data = null;
            if (f.length() == 0) {
                try {
                    data = Api.fetchImage(Api.baseUrl() + "/media/" + id + "/thumb");
                } catch (Api.ApiException e) {
                    missing.add(id);
                    return null;
                }
                try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); } catch (Exception ignored) {}
            }
            Bitmap b = data != null ? BitmapFactory.decodeByteArray(data, 0, data.length)
                    : BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b == null) { //noinspection ResultOfMethodCallIgnored
                f.delete(); missing.add(id); return null; }
            if (b.getWidth() * 3 == b.getHeight() * 4) {   // 4:3 image with black bars above and below: keep the 16:9 middle
                int h = b.getHeight() * 3 / 4;
                b = Bitmap.createBitmap(b, 0, (b.getHeight() - h) / 2, b.getWidth(), h);
            }
            mem.put(id, b);
            return b;
        }, new Api.Callback<Bitmap>() {
            @Override public void onSuccess(Bitmap b) {
                Object t = iv.getTag(R.id.thumb_tag);
                if (b == null || !(t instanceof Integer) || (Integer) t != id) return;   // the row was reused for another lecture
                iv.setAlpha(0f);
                iv.setImageBitmap(b);
                iv.animate().alpha(1f).setDuration(260).start();
            }
            @Override public void onError(Api.ApiException e) {}
        });
    }
}
