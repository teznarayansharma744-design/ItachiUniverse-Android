package com.itachi.universe;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Phone, email and password. Shown right after a new key is activated (extra "setup"), and from Settings
 * (where the current password is asked first if one exists). The phone and email are only used to send reset codes.
 */
public class AccountActivity extends BaseActivity {
    private EditText cur, phone, email, pass, pass2;
    private TextView save;
    private boolean busy, setup;

    private EditText field(LinearLayout card, String label, String hint, int type) {
        card.addView(UI.tv(this, label, 13, false, UI.dim(this)));
        card.addView(UI.space(this, 8));
        EditText e = UI.input(this, hint);
        e.setInputType(type);
        card.addView(e, UI.matchWrap());
        card.addView(UI.space(this, 16));
        return e;
    }

    private void goHome() {
        Intent h = new Intent(this, HomeActivity.class);
        h.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(h);
        finish();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setup = getIntent().getBooleanExtra("setup", false);
        int dim = UI.dim(this), text = UI.text(this);
        int pwType = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        LinearLayout col = column();
        if (setup) col.addView(UI.space(this, 24)); else col.addView(UI.backHeader(this, "", "Account"));
        col.addView(UI.space(this, 24));
        col.addView(UI.tv(this, setup ? "Create your account" : "Account & password", 30, true, text));
        col.addView(UI.space(this, 8));
        col.addView(UI.tv(this, "Your phone number and email are used only to send a code if you forget your password. "
                + "The password lets you log in again after reinstalling the app.", 15, false, dim));
        col.addView(UI.space(this, 20));

        LinearLayout card = UI.card(this, 28, 20, null, null);
        phone = field(card, "Phone number", "10 digit mobile number", InputType.TYPE_CLASS_PHONE);
        email = field(card, "Email ID", "you@example.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        if (!setup) cur = field(card, "Current password", "Leave empty if you have not created one yet", pwType);
        pass = field(card, "New password", "At least 6 characters", pwType);
        pass2 = field(card, "Confirm new password", "Type it again", pwType);
        col.addView(card, UI.matchWrap());
        col.addView(UI.space(this, 20));
        save = UI.gradientButton(this, setup ? "Create account" : "Save", v -> go());
        col.addView(save);
        if (setup) {
            col.addView(UI.space(this, 8));
            col.addView(UI.textButton(this, "Skip for now (you can do it later in Settings)", v -> goHome()));
        }
        setScreen(scroll(col));
    }

    private void go() {
        if (busy) return;
        String ph = phone.getText().toString().replaceAll("\\D", ""), em = email.getText().toString().trim();
        String c = cur == null ? "" : cur.getText().toString();
        String p = pass.getText().toString(), p2 = pass2.getText().toString();
        if (ph.length() < 10) { toast("Enter a valid phone number."); return; }
        if (!em.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) { toast("Enter a valid email address."); return; }
        if (p.length() < 6) { toast("Password must be at least 6 characters."); return; }
        if (!p.equals(p2)) { toast("The two passwords do not match."); return; }
        busy = true;
        save.setText("Saving...");
        run(() -> { Api.setAccount(c, p, ph, em); return true; }, new Api.Callback<Boolean>() {
            @Override public void onSuccess(Boolean r) {
                toast("Saved.");
                if (setup) goHome(); else finish();
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                save.setText(setup ? "Create account" : "Save");
                toast(e.getMessage());
            }
        });
    }
}
