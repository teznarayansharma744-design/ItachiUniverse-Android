package com.itachi.universe;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Premium students log in with the password they created while activating (checked against this phone's Device ID). */
public class LoginActivity extends BaseActivity {
    private EditText pass;
    private TextView login;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dim = UI.dim(this), text = UI.text(this);
        LinearLayout col = column();
        col.addView(UI.backHeader(this, "", "Login"));
        col.addView(UI.space(this, 32));
        col.addView(UI.tv(this, "Welcome back", 30, true, text));
        col.addView(UI.space(this, 8));
        col.addView(UI.tv(this, "Enter the password you created when you activated Premium. It works on this device only.", 15, false, dim));
        col.addView(UI.space(this, 20));

        LinearLayout card = UI.card(this, 28, 20, null, null);
        card.addView(UI.tv(this, "Password", 13, false, dim));
        card.addView(UI.space(this, 8));
        pass = UI.input(this, "Your password");
        pass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(pass, UI.matchWrap());
        col.addView(card, UI.matchWrap());
        col.addView(UI.space(this, 20));
        login = UI.gradientButton(this, "Log in", v -> go());
        col.addView(login);
        col.addView(UI.space(this, 12));
        col.addView(UI.textButton(this, "Forgot password?", v -> startActivity(new Intent(this, ForgotActivity.class))));
        col.addView(UI.textButton(this, "Use my premium key instead", v -> {
            startActivity(new Intent(this, KeyActivity.class));
            finish();
        }));
        setScreen(scroll(col));
    }

    private void go() {
        if (busy) return;
        String p = pass.getText().toString();
        if (p.isEmpty()) { toast("Please enter your password."); return; }
        busy = true;
        login.setText("Logging in...");
        final String device = DeviceId.get(this);
        run(() -> { Api.login(device, p); return true; }, new Api.Callback<Boolean>() {
            @Override public void onSuccess(Boolean r) {
                Access.premium = true;
                Intent i = new Intent(LoginActivity.this, HomeActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                finish();
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                login.setText("Log in");
                toast(e.getMessage());
            }
        });
    }
}
