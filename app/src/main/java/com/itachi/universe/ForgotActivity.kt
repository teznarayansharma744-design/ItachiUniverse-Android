package com.itachi.universe

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.itachi.universe.ui.*

/** Forgot password: code on email or Telegram, then a new password. */
class ForgotActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val device = DeviceId.get(this)
        setContent {
            ItachiTheme(dark) {
                var step by remember { mutableIntStateOf(0) }
                var info by remember { mutableStateOf("") }
                var code by remember { mutableStateOf("") }
                var p1 by remember { mutableStateOf("") }
                var p2 by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }
                fun send(channel: String) {
                    if (busy) return
                    busy = true
                    run(Api.Job<JsonObject> { Api.forgotSend(device, channel) }, object : Api.Callback<JsonObject> {
                        override fun onSuccess(r: JsonObject) {
                            busy = false
                            if (r.has("link")) {
                                info = "Open Telegram, tap Start, share your phone number, then enter the code the bot sends."
                                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.get("link").asString))) }
                                catch (e: Exception) { toast("Could not open Telegram.") }
                            } else info = "Code sent to " + r.get("sent_to").asString
                            step = 1
                        }
                        override fun onError(e: Api.ApiException) { busy = false; toast(e.message ?: "Failed.") }
                    })
                }
                ScreenScaffold(false, "", "Forgot password", { finish() }) { pad ->
                    FormColumn(pad, "Reset your password", "We will send a 6 digit code to the email or Telegram number you saved.") {
                        if (step == 0) {
                            ChoiceCard("OTP on email", "Get the code in your inbox") { send("email") }
                            ChoiceCard("OTP on Telegram", "Open our Telegram bot and get the code there") { send("telegram") }
                        } else {
                            Text(info, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                            AuthField(code, { code = it.filter(Char::isDigit).take(6) }, "Code", "6 digit code", KeyboardType.Number)
                            AuthField(p1, { p1 = it }, "New password", "At least 6 characters", password = true)
                            AuthField(p2, { p2 = it }, "Confirm new password", "Type it again", password = true)
                            PrimaryButton(if (working) "Please wait..." else "Set password and log in", enabled = !working) {
                                if (busy) return@PrimaryButton
                                if (code.trim().length != 6) { toast("Enter the 6 digit code."); return@PrimaryButton }
                                if (p1.length < 6) { toast("Password must be at least 6 characters."); return@PrimaryButton }
                                if (p1 != p2) { toast("The two passwords do not match."); return@PrimaryButton }
                                busy = true; working = true
                                run(Api.Job<Boolean> { Api.forgotReset(device, code.trim(), p1); true }, object : Api.Callback<Boolean> {
                                    override fun onSuccess(r: Boolean) { Access.premium = true; goHome() }
                                    override fun onError(e: Api.ApiException) { busy = false; working = false; toast(e.message ?: "Failed.") }
                                })
                            }
                            LinkButton("Send a new code") { step = 0 }
                        }
                    }
                }
            }
        }
    }
}
