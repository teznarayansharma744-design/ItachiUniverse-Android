package com.itachi.universe

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.itachi.universe.ui.*

/** Log in: email or phone, choose OTP on Telegram or email, enter the code. */
class LoginActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val device = DeviceId.get(this)
        setContent {
            ItachiTheme(dark) {
                var step by remember { mutableIntStateOf(0) }
                var id by remember { mutableStateOf("") }
                var code by remember { mutableStateOf("") }
                var info by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }
                fun send(channel: String) {
                    if (busy) return
                    busy = true
                    run(Api.Job<JsonObject> { Api.otpSend(device, id.trim(), channel) }, object : Api.Callback<JsonObject> {
                        override fun onSuccess(r: JsonObject) {
                            busy = false
                            if (r.has("link")) {
                                info = "Open Telegram, tap Start, share your phone number, then enter the code the bot sends."
                                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.get("link").asString))) }
                                catch (e: Exception) { toast("Could not open Telegram.") }
                            } else info = "Code sent to " + r.get("sent_to").asString
                            step = 2
                        }
                        override fun onError(e: Api.ApiException) { busy = false; toast(e.message ?: "Failed.") }
                    })
                }
                ScreenScaffold(false, "", "Login", { finish() }) { pad ->
                    FormColumn(pad, "Welcome back", "Log in with the email or phone number you saved. It works on this device only.") {
                        when (step) {
                            0 -> {
                                AuthField(id, { id = it }, "Email or phone number", "you@example.com or 10 digit number", KeyboardType.Email)
                                PrimaryButton("Continue") {
                                    val v = id.trim()
                                    val email = v.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))
                                    val phone = v.replace(Regex("\\D"), "").length >= 10 && !v.contains("@")
                                    if (!email && !phone) toast("Enter a valid email or 10 digit phone number.") else step = 1
                                }
                                LinkButton("Log in with password instead") { startActivity(Intent(this@LoginActivity, PasswordLoginActivity::class.java)) }
                                LinkButton("Use my premium key instead") { startActivity(Intent(this@LoginActivity, KeyActivity::class.java)); finish() }
                            }
                            1 -> {
                                ChoiceCard("OTP on Telegram", "Open our Telegram bot and get the code there") { send("telegram") }
                                ChoiceCard("OTP on email", "Get the code in your inbox") { send("email") }
                                LinkButton("Change email / phone") { step = 0 }
                            }
                            else -> {
                                Text(info, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                AuthField(code, { code = it.filter(Char::isDigit).take(6) }, "Code", "6 digit code", KeyboardType.Number)
                                PrimaryButton(if (working) "Logging in..." else "Log in", enabled = !working) {
                                    if (busy) return@PrimaryButton
                                    if (code.trim().length != 6) { toast("Enter the 6 digit code."); return@PrimaryButton }
                                    busy = true; working = true
                                    run(Api.Job<Boolean> { Api.otpVerify(device, id.trim(), code.trim()); true }, object : Api.Callback<Boolean> {
                                        override fun onSuccess(r: Boolean) { Access.premium = true; goHome() }
                                        override fun onError(e: Api.ApiException) { busy = false; working = false; toast(e.message ?: "Failed.") }
                                    })
                                }
                                LinkButton("Send a new code") { step = 1 }
                            }
                        }
                    }
                }
            }
        }
    }
}
