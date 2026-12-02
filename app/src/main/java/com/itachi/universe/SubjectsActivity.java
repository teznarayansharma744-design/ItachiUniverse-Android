package com.itachi.universe;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

public class SubjectsActivity extends BaseActivity {
    static final int[] SUBJECT_ICONS = {R.drawable.ic_bolt, R.drawable.ic_flask, R.drawable.ic_sigma, R.drawable.ic_leaf};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int bi = getIntent().getIntExtra("b", 0);
        if (bi >= Catalog.batches.size()) { finish(); return; }
        Models.Batch batch = Catalog.batches.get(bi);

        LinearLayout col = column();
        col.addView(UI.backHeader(this, "Batch", batch.name));
        col.addView(UI.space(this, 20));
        if (!batch.subjects.isEmpty()) {
            col.addView(UI.tv(this, "Subjects", 17, true, UI.text(this)));
            col.addView(UI.space(this, 12));
        }

        // two cards per row
        for (int i = 0; i < batch.subjects.size(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 2; k++) {
                int idx = i + k;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, UI.dp(this, 150), 1f);
                lp.setMargins(k == 0 ? 0 : UI.dp(this, 7), 0, k == 0 ? UI.dp(this, 7) : 0, UI.dp(this, 14));
                if (idx < batch.subjects.size()) row.addView(subjectCard(bi, idx, batch.subjects.get(idx)), lp);
                else row.addView(new View(this), lp);
            }
            col.addView(row, UI.matchWrap());
        }
        // lectures and PDFs added straight into the batch show right here, next to the subjects
        if (!batch.direct.lectures.isEmpty()) {
            if (!batch.subjects.isEmpty()) {
                col.addView(UI.tv(this, "Lectures", 17, true, UI.text(this)));
                col.addView(UI.space(this, 12));
            }
            Models.Subject holder = new Models.Subject();
            holder.name = batch.name;
            cards = new LectureCards(this, holder, batch.direct, batch.direct);
            for (Models.Lecture l : batch.direct.lectures) col.addView(cards.lectureCard(l));
        }
        setScreen(scroll(col));
    }

    private LectureCards cards;
    @Override protected void onStart() { super.onStart(); if (cards != null) cards.start(); }
    @Override protected void onStop() { super.onStop(); if (cards != null) cards.stop(); }

    /** "Lectures" card for videos/notes placed directly in this folder. */
    static View directCard(android.content.Context c, Models.UnitItem direct, View.OnClickListener open) {
        LinearLayout card = UI.card(c, 22, 16, null, open);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.addView(UI.iconTile(c, R.drawable.ic_play, UI.TEAL, 40));
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(UI.tv(c, "Lectures", 16, true, UI.text(c)));
        col.addView(UI.tv(c, direct.videos() + " videos / " + direct.pdfs() + " PDFs", 12, false, UI.dim(c)));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.leftMargin = UI.dp(c, 14);
        card.addView(col, cp);
        card.addView(UI.iconView(c, R.drawable.ic_chevron, 20, UI.dim(c)));
        LinearLayout.LayoutParams lp = UI.matchWrap();
        lp.bottomMargin = UI.dp(c, 16);
        card.setLayoutParams(lp);
        return card;
    }

    private View directCard(Models.UnitItem d, View.OnClickListener open) { return directCard(this, d, open); }

    private View subjectCard(int bi, int si, Models.Subject s) {
        LinearLayout card = UI.card(this, 24, 16, new int[]{(s.tint & 0x00FFFFFF) | 0x64000000, UI.fill(this)}, v -> {
            Intent i = new Intent(this, UnitsActivity.class);
            i.putExtra("b", bi);
            i.putExtra("s", si);
            startActivity(i);
        });
        View tile = UI.iconTile(this, SUBJECT_ICONS[si % 4], s.tint, 44);
        if (!s.thumbV.isEmpty()) tile = Thumbs.folderTile(this, tile, "subject", s.id, s.thumbV, -1, 72);
        card.addView(tile);
        View spacer = new View(this);
        card.addView(spacer, new LinearLayout.LayoutParams(1, 0, 1f));
        card.addView(UI.tv(this, s.name, 17, true, UI.text(this)));
        card.addView(UI.tv(this, s.units.size() + " units / " + s.lectures() + " lectures", 12, false, UI.dim(this)));
        return card;
    }
}
