package com.itachi.universe;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Forgot password: get a code on email or WhatsApp, then choose a new password. */
public class ForgotActivity extends BaseActivity {
    private LinearLayout stepPick, stepCode;
    private TextView sentInfo, reset;
    private EditText code, pass, pass2;
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dim = UI.dim(this), text = UI.text(this);
        LinearLayout col = column();
        col.addView(UI.backHeader(this, "", "Forgot password"));
        col.addView(UI.space(this, 32));
        col.addView(UI.tv(this, "Reset your password", 30, true, text));
        col.addView(UI.space(this, 8));
        col.addView(UI.tv(this, "We will send a 6 digit code to the email or Telegram number you saved.", 15, false, dim));
        col.addView(UI.space(this, 20));

        stepPick = new LinearLayout(this);
        stepPick.setOrientation(LinearLayout.VERTICAL);
        stepPick.addView(choice("OTP on email", "Get the code in your inbox", v -> send("email")), UI.matchWrap());
        stepPick.addView(UI.space(this, 12));
        stepPick.addView(choice("OTP on Telegram", "Open our Telegram bot and get the code there", v -> send("telegram")), UI.matchWrap());
        col.addView(stepPick, UI.matchWrap());

        stepCode = new LinearLayout(this);
        stepCode.setOrientation(LinearLayout.VERTICAL);
        stepCode.setVisibility(android.view.View.GONE);
        sentInfo = UI.tv(this, "", 14, true, text);
        stepCode.addView(sentInfo);
        stepCode.addView(UI.space(this, 12));
        LinearLayout card = UI.card(this, 28, 20, null, null);
        code = field(card, "Code", "6 digit code", InputType.TYPE_CLASS_NUMBER);
        int pw = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
        pass = field(card, "New password", "At least 6 characters", pw);
        pass2 = field(card, "Confirm new password", "Type it again", pw);
        stepCode.addView(card, UI.matchWrap());
        stepCode.addView(UI.space(this, 20));
        reset = UI.gradientButton(this, "Set password and log in", v -> doReset());
        stepCode.addView(reset);
        stepCode.addView(UI.textButton(this, "Send a new code", v -> {
            stepCode.setVisibility(android.view.View.GONE);
            stepPick.setVisibility(android.view.View.VISIBLE);
        }));
        col.addView(stepCode, UI.matchWrap());
        setScreen(scroll(col));
    }

    private EditText field(LinearLayout card, String label, String hint, int type) {
        card.addView(UI.tv(this, label, 13, false, UI.dim(this)));
        card.addView(UI.space(this, 8));
        EditText e = UI.input(this, hint);
        e.setInputType(type);
        card.addView(e, UI.matchWrap());
        card.addView(UI.space(this, 16));
        return e;
    }

    private LinearLayout choice(String title, String sub, android.view.View.OnClickListener click) {
        LinearLayout c = UI.card(this, 22, 18, null, click);
        c.addView(UI.tv(this, title, 16, true, UI.text(this)));
        c.addView(UI.tv(this, sub, 13, false, UI.dim(this)));
        return c;
    }

    private void send(String channel) {
        if (busy) return;
        busy = true;
        final String device = DeviceId.get(this);
        run(() -> Api.forgotSend(device, channel), new Api.Callback<com.google.gson.JsonObject>() {
            @Override public void onSuccess(com.google.gson.JsonObject r) {
                busy = false;
                String to = r.get("sent_to").getAsString();
                if (r.has("link")) {
                    sentInfo.setText("Open Telegram, tap Start, share your phone number, then enter the code the bot sends.");
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.get("link").getAsString())));
                    } catch (Exception e) { toast("Could not open Telegram."); }
                } else {
                    sentInfo.setText("Code sent to " + to);
                }
                stepPick.setVisibility(android.view.View.GONE);
                stepCode.setVisibility(android.view.View.VISIBLE);
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                toast(e.getMessage());
            }
        });
    }

    private void doReset() {
        if (busy) return;
        String c = code.getText().toString().trim(), p = pass.getText().toString(), p2 = pass2.getText().toString();
        if (c.length() != 6) { toast("Enter the 6 digit code."); return; }
        if (p.length() < 6) { toast("Password must be at least 6 characters."); return; }
        if (!p.equals(p2)) { toast("The two passwords do not match."); return; }
        busy = true;
        reset.setText("Please wait...");
        final String device = DeviceId.get(this);
        run(() -> { Api.forgotReset(device, c, p); return true; }, new Api.Callback<Boolean>() {
            @Override public void onSuccess(Boolean r) {
                Access.premium = true;
                Intent i = new Intent(ForgotActivity.this, HomeActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                finish();
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                reset.setText("Set password and log in");
                toast(e.getMessage());
            }
        });
    }
}
