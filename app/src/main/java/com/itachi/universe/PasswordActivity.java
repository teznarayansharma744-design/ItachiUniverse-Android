package com.itachi.universe;

import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Create the login password (first time) or change it (current one needed). */
public class PasswordActivity extends BaseActivity {
    private EditText cur, pass, pass2;
    private TextView save;
    private boolean busy;

    private EditText field(LinearLayout card, String label, String hint) {
        card.addView(UI.tv(this, label, 13, false, UI.dim(this)));
        card.addView(UI.space(this, 8));
        EditText e = UI.input(this, hint);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(e, UI.matchWrap());
        card.addView(UI.space(this, 16));
        return e;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dim = UI.dim(this), text = UI.text(this);
        LinearLayout col = column();
        col.addView(UI.backHeader(this, "", "Password"));
        col.addView(UI.space(this, 32));
        col.addView(UI.tv(this, "Your password", 30, true, text));
        col.addView(UI.space(this, 8));
        col.addView(UI.tv(this, "Use it to log in again after reinstalling the app. It works on this device only.", 15, false, dim));
        col.addView(UI.space(this, 20));

        LinearLayout card = UI.card(this, 28, 20, null, null);
        cur = field(card, "Current password", "Leave empty if you have not created one yet");
        pass = field(card, "New password", "At least 6 characters");
        pass2 = field(card, "Confirm new password", "Type it again");
        col.addView(card, UI.matchWrap());
        col.addView(UI.space(this, 20));
        save = UI.gradientButton(this, "Save password", v -> go());
        col.addView(save);
        setScreen(scroll(col));
    }

    private void go() {
        if (busy) return;
        String c = cur.getText().toString(), p = pass.getText().toString(), p2 = pass2.getText().toString();
        if (p.length() < 6) { toast("Password must be at least 6 characters."); return; }
        if (!p.equals(p2)) { toast("The two passwords do not match."); return; }
        busy = true;
        save.setText("Saving...");
        run(() -> { Api.setPassword(c, p); return true; }, new Api.Callback<Boolean>() {
            @Override public void onSuccess(Boolean r) {
                toast("Password saved.");
                finish();
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                save.setText("Save password");
                toast(e.getMessage());
            }
        });
    }
}
