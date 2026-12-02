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
    private LectureCards cards;

    @Override protected void onStart() { super.onStart(); if (cards != null) cards.start(); }
    @Override protected void onStop() { super.onStop(); if (cards != null) cards.stop(); }

    private Models.UnitItem batchDirect;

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

        cards = new LectureCards(this, subject, unit, batchDirect);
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

        SwipeFrame sw = new SwipeFrame(this, dir -> {
            int to = filter + dir;
            if (to >= ALL && to <= PDF) { filter = to; render(); }
        });
        sw.addView(scroll(col), new FrameLayout.LayoutParams(-1, -1));
        setScreen(sw);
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
        cards.clear();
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
        for (Models.Lecture l : items) list.addView(filter == PDF ? cards.pdfCard(l) : cards.lectureCard(l));
    }

}
