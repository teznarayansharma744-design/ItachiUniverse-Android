package com.itachi.universe

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import com.itachi.universe.ui.*

/** Phone, email and password. Shown after activation (extra "setup") and from Settings. */
class AccountActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val setup = intent.getBooleanExtra("setup", false)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        setContent {
            ItachiTheme(dark) {
                var phone by remember { mutableStateOf("") }
                var email by remember { mutableStateOf("") }
                var cur by remember { mutableStateOf("") }
                var p1 by remember { mutableStateOf("") }
                var p2 by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }
                val body: @Composable (androidx.compose.foundation.layout.PaddingValues) -> Unit = { pad ->
                    FormColumn(
                        pad, if (setup) "Create your account" else "Account & password",
                        "Your phone number and email are used only to send a code if you forget your password. " +
                            "The password lets you log in again after reinstalling the app.",
                    ) {
                        AuthField(phone, { phone = it }, "Phone number", "10 digit mobile number", KeyboardType.Phone)
                        AuthField(email, { email = it }, "Email ID", "you@example.com", KeyboardType.Email)
                        if (!setup) AuthField(cur, { cur = it }, "Current password", "Leave empty if you have not created one yet", password = true)
                        AuthField(p1, { p1 = it }, "New password", "At least 6 characters", password = true)
                        AuthField(p2, { p2 = it }, "Confirm new password", "Type it again", password = true)
                        PrimaryButton(if (working) "Saving..." else if (setup) "Create account" else "Save", enabled = !working) {
                            if (busy) return@PrimaryButton
                            val ph = phone.replace(Regex("\\D"), ""); val em = email.trim()
                            if (ph.length < 10) { toast("Enter a valid phone number."); return@PrimaryButton }
                            if (!em.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) { toast("Enter a valid email address."); return@PrimaryButton }
                            if (p1.length < 6) { toast("Password must be at least 6 characters."); return@PrimaryButton }
                            if (p1 != p2) { toast("The two passwords do not match."); return@PrimaryButton }
                            busy = true; working = true
                            run(Api.Job<Boolean> { Api.setAccount(cur, p1, ph, em); true }, object : Api.Callback<Boolean> {
                                override fun onSuccess(r: Boolean) { toast("Saved."); if (setup) goHome() else finish() }
                                override fun onError(e: Api.ApiException) { busy = false; working = false; toast(e.message ?: "Failed.") }
                            })
                        }
                        if (setup) LinkButton("Skip for now (you can do it later in Settings)") { goHome() }
                    }
                }
                if (setup) PlainScreen { body(it) } else ScreenScaffold(false, "", "Account", { finish() }) { body(it) }
            }
        }
    }
}
