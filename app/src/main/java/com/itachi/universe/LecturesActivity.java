package com.itachi.universe;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;

/** Every lecture of one folder as a card (thumbnail + Play / PDF / Download). The PDF tab lists documents as their own cards. */
public class LecturesActivity extends BaseActivity {
    private static final int ALL = 0, VIDEO = 1, PDF = 2;

    private Models.Subject subject;
    private Models.UnitItem unit;
    private int filter = ALL;
    private LinearLayout tabsRow, list;
    private final Map<Integer, RingButton> dlButtons = new HashMap<>();
    private final Map<Integer, DownloadPanel> dlPanels = new HashMap<>();
    private final Runnable dlRefresh = () -> {
        if (!alive()) return;
        for (Map.Entry<Integer, RingButton> e : dlButtons.entrySet()) styleDl(e.getKey(), e.getValue());
        for (DownloadPanel p : dlPanels.values()) p.refresh();
    };

    @Override protected void onStart() { super.onStart(); Downloads.addListener(dlRefresh); }
    @Override protected void onStop() { super.onStop(); Downloads.removeListener(dlRefresh); }

    private Models.UnitItem batchDirect;

    private void styleDl(int id, RingButton b) {
        int p = Downloads.progress(id);
        if (p >= 0) b.set(R.drawable.ic_close, UI.text(this), p);
        else if (Downloads.has(this, id)) b.set(R.drawable.ic_check, UI.TEAL, -1);
        else b.set(R.drawable.ic_download, UI.text(this), -1);
    }

    /** Name of the folder these lectures sit in: "Subject / Unit", just the subject, or the batch. */
    private String folderLabel() {
        if (unit == batchDirect) return subject.name;
        if (unit == subject.direct) return subject.name;
        return subject.name + " / " + unit.name;
    }

    private void onDlTap(Models.Lecture l) {
        if (Downloads.progress(l.id) >= 0) { Downloads.cancel(l.id); return; }
        if (Downloads.has(this, l.id)) {
            new GlassDialog.Builder(this).setTitle("Remove this download?")
                    .setMessage("You can download it again any time.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Remove", (d, w) -> Downloads.delete(this, l.id)).show();
            return;
        }
        toast("Download started. It is saved privately inside the app.");
        Downloads.start(this, l.id, l.title, folderLabel(), l.hasPdf, msg -> { if (alive()) toast(msg); });
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int bi = getIntent().getIntExtra("b", 0), si = getIntent().getIntExtra("s", 0), ui = getIntent().getIntExtra("u", 0);
        try {
            Models.Batch batch = Catalog.batches.get(bi);
            if (si < 0) {            // lectures that sit straight inside the batch
                subject = new Models.Subject();
                subject.name = batch.name;
                unit = batch.direct;
                batchDirect = batch.direct;
            } else {
                subject = batch.subjects.get(si);
                unit = ui < 0 ? subject.direct : subject.units.get(ui);
            }
        } catch (Exception e) {
            finish();
            return;
        }

        LinearLayout col = column();
        col.addView(si < 0 ? UI.backHeader(this, "Batch", subject.name)
                : ui < 0 ? UI.backHeader(this, subject.name, "Lectures")
                : UI.backHeader(this, subject.name + " / Unit " + (ui + 1), unit.name));
        col.addView(UI.space(this, 20));

        tabsRow = UI.card(this, 16, 5, null, null);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        col.addView(tabsRow, UI.matchWrap());
        col.addView(UI.space(this, 16));

        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list, UI.matchWrap());

        setScreen(scroll(col));
        render();
    }

    @Override protected void onResume() {
        super.onResume();
        if (list != null) render();  // refresh the watched marks after coming back from the player
    }

    private void render() {
        tabsRow.removeAllViews();
        String[] names = {"All", "Video", "PDF"};
        int[] counts = {unit.lectures.size(), unit.videos(), unit.pdfs()};
        for (int i = 0; i < 3; i++) {
            final int f = i;
            boolean sel = filter == i;
            TextView t = UI.tv(this, names[i] + " (" + counts[i] + ")", 14, sel, sel ? UI.text(this) : UI.dim(this));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, UI.dp(this, 10), 0, UI.dp(this, 10));
            if (sel) UI.glassBg(t, 12, 2.2f);
            t.setOnClickListener(v -> { filter = f; render(); });
            tabsRow.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        }

        list.removeAllViews();
        dlButtons.clear();
        dlPanels.clear();
        List<Models.Lecture> items = new ArrayList<>();
        for (Models.Lecture l : unit.lectures) {
            if (filter == ALL || (filter == VIDEO && l.hasVideo) || (filter == PDF && l.hasPdf)) items.add(l);
        }
        if (items.isEmpty()) {
            TextView t = UI.tv(this, "Nothing here yet.", 14, false, UI.dim(this));
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, UI.dp(this, 40), 0, 0);
            list.addView(t, UI.matchWrap());
        }
        for (Models.Lecture l : items) list.addView(filter == PDF ? pdfCard(l) : lectureCard(l));
    }

    private LinearLayout.LayoutParams gap(int top) {
        LinearLayout.LayoutParams p = UI.matchWrap();
        p.topMargin = UI.dp(this, top);
        return p;
    }

    private static String clock(int secs) { return Progress.clock(secs); }

    /** Thumbnail with a play (or lock) icon in the middle and the video length in the corner. */
    private View thumb(Models.Lecture l, boolean locked) {
        FrameLayout f = new FrameLayout(this);
        boolean pdfOnly = !l.hasVideo;
        int tint = pdfOnly ? UI.PINK : UI.INDIGO;
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{(tint & 0x00FFFFFF) | 0xFF000000, 0xFF1A0C10});
        g.setCornerRadius(UI.dp(this, 14));
        f.setBackground(g);
        f.setClipToOutline(true);
        f.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        if (l.hasVideo) {
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            f.addView(img, new FrameLayout.LayoutParams(-1, -1));
            Thumbs.load(this, img, l.id);
        }
        View shade = new View(this);
        shade.setBackgroundColor(0x33000000);
        f.addView(shade, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams ic = new FrameLayout.LayoutParams(UI.dp(this, 36), UI.dp(this, 36), Gravity.CENTER);
        ImageView mark = new ImageView(this);
        mark.setScaleType(ImageView.ScaleType.CENTER);
        mark.setImageDrawable(UI.icon(this, locked ? R.drawable.ic_lock : pdfOnly ? R.drawable.ic_pdf : R.drawable.ic_play, 18, Color.WHITE));
        mark.setBackground(UI.box(0x73000000, UI.dp(this, 18), 0x40FFFFFF, 1));
        f.addView(mark, ic);
        int len = l.hasVideo ? Progress.length(this, l.id, l.duration) : 0;
        if (len > 0) {
            TextView t = UI.tv(this, clock(len), 10, true, Color.WHITE);
            t.setPadding(UI.dp(this, 6), UI.dp(this, 2), UI.dp(this, 6), UI.dp(this, 2));
            t.setBackground(UI.box(0xB3000000, UI.dp(this, 6), 0, 0));
            FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
            tp.setMargins(0, 0, UI.dp(this, 6), UI.dp(this, 6));
            f.addView(t, tp);
        }
        return f;
    }

    private View statusTag(Models.Lecture l, boolean locked) {
        if (l.hasVideo && Progress.watched(this, l.id)) return UI.withIcon(UI.tv(this, "Watched", 11, true, 0xFFFF8A7A), R.drawable.ic_check, 13);
        if (l.hasVideo && Progress.percent(this, l.id) > 0) return UI.tv(this, Progress.percent(this, l.id) + "% watched", 11, true, UI.PINK);
        if (Access.isDemo() && l.free) return UI.tv(this, "FREE", 11, true, UI.PINK);
        return null;
    }

    private View lectureCard(Models.Lecture l) {
        boolean locked = Access.isDemo() && !l.free;
        boolean pdfOnly = !l.hasVideo;
        LinearLayout card = UI.card(this, 22, 10, null, null);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        View.OnClickListener open = v -> {
            if (locked) Access.showPremiumRequired(this); else if (pdfOnly) openPdf(l); else play(l);
        };
        View th = thumb(l, locked);
        th.setOnClickListener(open);
        row.addView(th, new LinearLayout.LayoutParams(0, UI.dp(this, 104), 0.4f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = UI.tv(this, l.title, 14, true, UI.text(this));
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(title, UI.matchWrap());
        TextView folder = UI.tv(this, folderLabel(), 11, false, UI.dim(this));
        folder.setSingleLine(true);
        folder.setEllipsize(android.text.TextUtils.TruncateAt.END);
        right.addView(folder, gap(2));
        View tag = statusTag(l, locked);
        if (tag != null) right.addView(tag, gap(2));

        TextView main = UI.tv(this, pdfOnly ? "Open PDF" : "Play", 14, true, Color.WHITE);
        main.setGravity(Gravity.CENTER);
        main.setPadding(UI.dp(this, 10), UI.dp(this, 10), UI.dp(this, 10), UI.dp(this, 10));
        GradientDrawable mg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                pdfOnly ? new int[]{UI.PINK, 0xFFFF9A59} : new int[]{UI.TEAL, UI.PINK});
        mg.setCornerRadius(UI.dp(this, 15));
        main.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x33FFFFFF), mg, null));
        UI.withIcon(main, locked ? R.drawable.ic_lock : pdfOnly ? R.drawable.ic_pdf : R.drawable.ic_play, 16);
        main.setOnClickListener(open);
        Motion.press(main);
        right.addView(main, gap(8));

        boolean canDl = l.hasVideo && !Access.isDemo();   // no downloads in demo mode
        if ((l.hasVideo && l.hasPdf) || canDl) {
            LinearLayout small = new LinearLayout(this);
            small.setGravity(Gravity.CENTER_VERTICAL);
            if (l.hasVideo && l.hasPdf) {
                TextView pdf = UI.iconPill(this, locked ? R.drawable.ic_lock : R.drawable.ic_pdf, "PDF",
                        v -> { if (locked) Access.showPremiumRequired(this); else openPdf(l); });
                pdf.setPadding(UI.dp(this, 10), UI.dp(this, 8), UI.dp(this, 10), UI.dp(this, 8));
                pdf.setPadding(UI.dp(this, 16), UI.dp(this, 8), UI.dp(this, 16), UI.dp(this, 8));
                small.addView(pdf, new LinearLayout.LayoutParams(-2, -2));
            }
            small.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
            if (canDl) {
                RingButton dl = new RingButton(this);
                dl.setOnClickListener(v -> { if (locked) Access.showPremiumRequired(this); else onDlTap(l); });
                styleDl(l.id, dl);
                dlButtons.put(l.id, dl);
                LinearLayout.LayoutParams dp = new LinearLayout.LayoutParams(UI.dp(this, 40), UI.dp(this, 40));
                dp.leftMargin = UI.dp(this, 8);
                small.addView(dl, dp);
            }
            right.addView(small, gap(6));
        }
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -2, 0.6f);
        rp.leftMargin = UI.dp(this, 12);
        row.addView(right, rp);
        card.addView(row, UI.matchWrap());

        if (canDl) {
            DownloadPanel panel = new DownloadPanel(this, l.id);
            dlPanels.put(l.id, panel);
            card.addView(panel, gap(10));
            panel.refresh();
        }

        LinearLayout.LayoutParams lp = UI.matchWrap();
        lp.bottomMargin = UI.dp(this, 12);
        card.setLayoutParams(lp);
        return card;
    }

    /** The PDF tab: one card per document, with a page tile instead of a video thumbnail. */
    private View pdfCard(Models.Lecture l) {
        boolean locked = Access.isDemo() && !l.free;
        View.OnClickListener open = v -> { if (locked) Access.showPremiumRequired(this); else openPdf(l); };
        LinearLayout card = UI.card(this, 22, 12, null, open);

        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout page = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{UI.PINK, UI.INDIGO});
        g.setCornerRadius(UI.dp(this, 12));
        page.setBackground(g);
        ImageView pi = new ImageView(this);
        pi.setScaleType(ImageView.ScaleType.CENTER);
        pi.setImageDrawable(UI.icon(this, locked ? R.drawable.ic_lock : R.drawable.ic_pdf, 24, Color.WHITE));
        page.addView(pi, new FrameLayout.LayoutParams(-1, -1));
        TextView lab = UI.tv(this, "PDF", 10, true, Color.WHITE);
        FrameLayout.LayoutParams lpL = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        lpL.bottomMargin = UI.dp(this, 6);
        page.addView(lab, lpL);
        row.addView(page, new LinearLayout.LayoutParams(UI.dp(this, 62), UI.dp(this, 82)));

        LinearLayout mid = new LinearLayout(this);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView title = UI.tv(this, l.title, 15, true, UI.text(this));
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(title, UI.matchWrap());
        TextView folder = UI.tv(this, folderLabel(), 11, false, UI.dim(this));
        folder.setSingleLine(true);
        folder.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mid.addView(folder, gap(2));
        String note = Downloads.hasPdf(this, l.id) ? "Saved offline" : l.hasVideo ? "Notes of a video lecture" : "Study material";
        TextView n = UI.tv(this, note, 11, true, Downloads.hasPdf(this, l.id) ? UI.TEAL : UI.dim(this));
        if (Downloads.hasPdf(this, l.id)) UI.withIcon(n, R.drawable.ic_check, 13);
        mid.addView(n, gap(4));
        TextView btn = UI.iconPill(this, locked ? R.drawable.ic_lock : R.drawable.ic_pdf, "Open PDF", open);
        btn.setPadding(UI.dp(this, 10), UI.dp(this, 9), UI.dp(this, 10), UI.dp(this, 9));
        mid.addView(btn, gap(8));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1f);
        mp.leftMargin = UI.dp(this, 14);
        row.addView(mid, mp);
        card.addView(row, UI.matchWrap());

        LinearLayout.LayoutParams lp = UI.matchWrap();
        lp.bottomMargin = UI.dp(this, 12);
        card.setLayoutParams(lp);
        return card;
    }

    private void play(Models.Lecture l) {
        Intent i = new Intent(this, PlayerActivity.class);
        i.putExtra("id", l.id);
        i.putExtra("title", l.title);
        i.putExtra("subtitle", folderLabel());
        i.putExtra("pdf", l.hasPdf);
        // the other videos in this folder, so the player can list them and play the next one
        List<Models.Lecture> vids = new ArrayList<>();
        for (Models.Lecture x : unit.lectures) if (x.hasVideo) vids.add(x);
        int n = vids.size();
        int[] ids = new int[n];
        String[] titles = new String[n];
        boolean[] frees = new boolean[n], pdfs = new boolean[n];
        for (int k = 0; k < n; k++) {
            ids[k] = vids.get(k).id;
            titles[k] = vids.get(k).title;
            frees[k] = vids.get(k).free;
            pdfs[k] = vids.get(k).hasPdf;
        }
        i.putExtra("ids", ids);
        i.putExtra("titles", titles);
        i.putExtra("frees", frees);
        i.putExtra("pdfs", pdfs);
        startActivity(i);
    }

    private void openPdf(Models.Lecture l) {
        Intent i = new Intent(this, PdfActivity.class);
        i.putExtra("id", l.id);
        i.putExtra("title", l.title);
        i.putExtra("subtitle", folderLabel());
        startActivity(i);
    }
}
