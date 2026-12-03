package com.itachi.universe;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.gson.JsonObject;

/** Log in: enter email or phone, choose OTP on Telegram or email, enter the code. Works on the device the account is linked to. */
public class LoginActivity extends BaseActivity {
    private LinearLayout stepId, stepChannel, stepCode;
    private EditText id, code;
    private TextView info, verify;
    private boolean busy;
    private String identifier = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        int dim = UI.dim(this), text = UI.text(this);
        LinearLayout col = column();
        col.addView(UI.backHeader(this, "", "Login"));
        col.addView(UI.space(this, 32));
        col.addView(UI.tv(this, "Welcome back", 30, true, text));
        col.addView(UI.space(this, 8));
        col.addView(UI.tv(this, "Log in with the email or phone number you saved. It works on this device only.", 15, false, dim));
        col.addView(UI.space(this, 20));

        // 1) email or phone
        stepId = new LinearLayout(this);
        stepId.setOrientation(LinearLayout.VERTICAL);
        LinearLayout card = UI.card(this, 28, 20, null, null);
        card.addView(UI.tv(this, "Email or phone number", 13, false, dim));
        card.addView(UI.space(this, 8));
        id = UI.input(this, "you@example.com or 10 digit number");
        id.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        card.addView(id, UI.matchWrap());
        stepId.addView(card, UI.matchWrap());
        stepId.addView(UI.space(this, 20));
        stepId.addView(UI.gradientButton(this, "Continue", v -> next()));
        stepId.addView(UI.space(this, 12));
        stepId.addView(UI.textButton(this, "Log in with password instead",
                v -> startActivity(new Intent(this, PasswordLoginActivity.class))));
        stepId.addView(UI.textButton(this, "Use my premium key instead", v -> {
            startActivity(new Intent(this, KeyActivity.class));
            finish();
        }));
        col.addView(stepId, UI.matchWrap());

        // 2) where to send the code
        stepChannel = new LinearLayout(this);
        stepChannel.setOrientation(LinearLayout.VERTICAL);
        stepChannel.setVisibility(View.GONE);
        stepChannel.addView(choice("OTP on Telegram", "Open our Telegram bot and get the code there", v -> send("telegram")), UI.matchWrap());
        stepChannel.addView(UI.space(this, 12));
        stepChannel.addView(choice("OTP on email", "Get the code in your inbox", v -> send("email")), UI.matchWrap());
        stepChannel.addView(UI.space(this, 12));
        stepChannel.addView(UI.textButton(this, "Change email / phone", v -> show(stepId)));
        col.addView(stepChannel, UI.matchWrap());

        // 3) the code
        stepCode = new LinearLayout(this);
        stepCode.setOrientation(LinearLayout.VERTICAL);
        stepCode.setVisibility(View.GONE);
        info = UI.tv(this, "", 14, true, text);
        stepCode.addView(info);
        stepCode.addView(UI.space(this, 12));
        LinearLayout c2 = UI.card(this, 28, 20, null, null);
        c2.addView(UI.tv(this, "Code", 13, false, dim));
        c2.addView(UI.space(this, 8));
        code = UI.input(this, "6 digit code");
        code.setInputType(InputType.TYPE_CLASS_NUMBER);
        c2.addView(code, UI.matchWrap());
        stepCode.addView(c2, UI.matchWrap());
        stepCode.addView(UI.space(this, 20));
        verify = UI.gradientButton(this, "Log in", v -> verify());
        stepCode.addView(verify);
        stepCode.addView(UI.textButton(this, "Send a new code", v -> show(stepChannel)));
        col.addView(stepCode, UI.matchWrap());

        setScreen(scroll(col));
    }

    private LinearLayout choice(String title, String sub, View.OnClickListener click) {
        LinearLayout c = UI.card(this, 22, 18, null, click);
        c.addView(UI.tv(this, title, 16, true, UI.text(this)));
        c.addView(UI.tv(this, sub, 13, false, UI.dim(this)));
        return c;
    }

    private void show(View step) {
        stepId.setVisibility(step == stepId ? View.VISIBLE : View.GONE);
        stepChannel.setVisibility(step == stepChannel ? View.VISIBLE : View.GONE);
        stepCode.setVisibility(step == stepCode ? View.VISIBLE : View.GONE);
    }

    private void next() {
        String v = id.getText().toString().trim();
        boolean email = v.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");
        boolean phone = v.replaceAll("\\D", "").length() >= 10 && !v.contains("@");
        if (!email && !phone) { toast("Enter a valid email or 10 digit phone number."); return; }
        identifier = v;
        show(stepChannel);
    }

    private void send(String channel) {
        if (busy) return;
        busy = true;
        final String device = DeviceId.get(this);
        run(() -> Api.otpSend(device, identifier, channel), new Api.Callback<JsonObject>() {
            @Override public void onSuccess(JsonObject r) {
                busy = false;
                if (r.has("link")) {
                    info.setText("Open Telegram, tap Start, share your phone number, then enter the code the bot sends.");
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(r.get("link").getAsString())));
                    } catch (Exception e) { toast("Could not open Telegram."); }
                } else {
                    info.setText("Code sent to " + r.get("sent_to").getAsString());
                }
                show(stepCode);
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                toast(e.getMessage());
            }
        });
    }

    private void verify() {
        if (busy) return;
        String c = code.getText().toString().trim();
        if (c.length() != 6) { toast("Enter the 6 digit code."); return; }
        busy = true;
        verify.setText("Logging in...");
        final String device = DeviceId.get(this);
        run(() -> { Api.otpVerify(device, identifier, c); return true; }, new Api.Callback<Boolean>() {
            @Override public void onSuccess(Boolean r) {
                Access.premium = true;
                Intent i = new Intent(LoginActivity.this, HomeActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(i);
                finish();
            }
            @Override public void onError(Api.ApiException e) {
                busy = false;
                verify.setText("Log in");
                toast(e.getMessage());
            }
        });
    }
}
