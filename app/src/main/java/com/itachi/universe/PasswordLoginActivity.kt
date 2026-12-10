package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import com.itachi.universe.ui.*

/** Log in with the password created at activation (checked against this phone's Device ID). */
class PasswordLoginActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val device = DeviceId.get(this)
        setContent {
            ItachiTheme(dark) {
                var pass by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }
                ScreenScaffold(false, "", "Login", { finish() }) { pad ->
                    FormColumn(pad, "Log in with password", "Enter the password you created when you activated Premium. It works on this device only.") {
                        AuthField(pass, { pass = it }, "Password", "Your password", password = true)
                        PrimaryButton(if (working) "Logging in..." else "Log in", enabled = !working) {
                            if (busy) return@PrimaryButton
                            if (pass.isEmpty()) { toast("Please enter your password."); return@PrimaryButton }
                            busy = true; working = true
                            run(Api.Job<Boolean> { Api.login(device, pass); true }, object : Api.Callback<Boolean> {
                                override fun onSuccess(r: Boolean) { Access.premium = true; goHome() }
                                override fun onError(e: Api.ApiException) { busy = false; working = false; toast(e.message ?: "Failed.") }
                            })
                        }
                        LinkButton("Forgot password?") { startActivity(Intent(this@PasswordLoginActivity, ForgotActivity::class.java)) }
                        LinkButton("Log in with a code instead") { finish() }
                    }
                }
            }
        }
    }
}
