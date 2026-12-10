package com.itachi.universe

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.itachi.universe.ui.*

/**
 * Smart Account & Security screen:
 * - If password is NOT set yet (or during initial setup): shows "Add password, phone & email".
 * - If password IS already saved: shows 3 dedicated options:
 *   1) Reset / Change Password
 *   2) Change Phone Number
 *   3) Change Email ID
 */
class AccountActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val setup = intent.getBooleanExtra("setup", false)
        val dark = UI.dark(this)
        val glassOn = LiquidFx.enabled(this)
        edgeToEdge(dark)
        setContent {
            ItachiTheme(dark) {
                var checking by remember { mutableStateOf(!setup) }
                var hasPassword by remember { mutableStateOf(false) }
                var savedPhone by remember { mutableStateOf("") }
                var savedEmail by remember { mutableStateOf("") }

                LaunchedEffect(Unit) {
                    if (!setup) {
                        run(Api.Job<JsonObject> { Api.accountInfo() }, object : Api.Callback<JsonObject> {
                            override fun onSuccess(r: JsonObject) {
                                hasPassword = Models.bool(r, "has_password")
                                savedPhone = Models.str(r, "phone")
                                savedEmail = Models.str(r, "email")
                                checking = false
                            }
                            override fun onError(e: Api.ApiException) {
                                checking = false
                            }
                        })
                    }
                }

                if (setup) {
                    PlainScreen { pad -> SetupNewAccount(pad, setup = true) }
                } else {
                    ScreenScaffold(glassOn, "Security", "Account & password", { finish() }) { pad ->
                        if (checking) {
                            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                            }
                        } else if (!hasPassword) {
                            SetupNewAccount(pad, setup = false)
                        } else {
                            ManageExistingAccount(pad, savedPhone, savedEmail) { newPhone, newEmail ->
                                if (newPhone.isNotEmpty()) savedPhone = newPhone
                                if (newEmail.isNotEmpty()) savedEmail = newEmail
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SetupNewAccount(pad: PaddingValues, setup: Boolean) {
        var phone by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var p1 by remember { mutableStateOf("") }
        var p2 by remember { mutableStateOf("") }
        var working by remember { mutableStateOf(false) }

        FormColumn(
            pad,
            if (setup) "Create your account" else "Add password, phone & email",
            "Set your login password, phone number and email once so you can recover your account or log in after reinstalling.",
        ) {
            AuthField(phone, { phone = it }, "Phone number", "10 digit mobile number", KeyboardType.Phone)
            AuthField(email, { email = it }, "Email ID", "you@example.com", KeyboardType.Email)
            AuthField(p1, { p1 = it }, "Password", "At least 6 characters", password = true)
            AuthField(p2, { p2 = it }, "Confirm password", "Type it again", password = true)
            PrimaryButton(if (working) "Saving..." else "Save account", enabled = !working) {
                if (busy) return@PrimaryButton
                val ph = phone.replace(Regex("\\D"), "")
                val em = email.trim()
                if (ph.length < 10) { toast("Enter a valid 10-digit phone number."); return@PrimaryButton }
                if (!em.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) { toast("Enter a valid email address."); return@PrimaryButton }
                if (p1.length < 6) { toast("Password must be at least 6 characters."); return@PrimaryButton }
                if (p1 != p2) { toast("Passwords do not match."); return@PrimaryButton }
                busy = true; working = true
                run(Api.Job<Boolean> { Api.setAccount("", p1, ph, em); true }, object : Api.Callback<Boolean> {
                    override fun onSuccess(r: Boolean) {
                        busy = false
                        toast("Account saved.")
                        if (setup) goHome() else finish()
                    }
                    override fun onError(e: Api.ApiException) {
                        busy = false; working = false
                        toast(e.message ?: "Failed to save account.")
                    }
                })
            }
            if (setup) LinkButton("Skip for now (you can do it later in Settings)") { goHome() }
        }
    }

    @Composable
    private fun ManageExistingAccount(
        pad: PaddingValues,
        currentPhone: String,
        currentEmail: String,
        onContactUpdated: (String, String) -> Unit,
    ) {
        val cs = MaterialTheme.colorScheme
        var tab by remember { mutableIntStateOf(0) } // 0 = Reset Password, 1 = Change Phone, 2 = Change Email
        var curPw by remember { mutableStateOf("") }
        var newPw1 by remember { mutableStateOf("") }
        var newPw2 by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var newEmail by remember { mutableStateOf("") }
        var working by remember { mutableStateOf(false) }

        val tabs = listOf("Password", "Phone", "Email")

        FormColumn(
            pad,
            "Manage Account",
            "Your login password is active. Choose what you want to update below.",
        ) {
            // Segmented M3 pill selector
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(cs.surfaceContainerHigh)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEachIndexed { idx, label ->
                    val sel = idx == tab
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (sel) cs.primary else cs.surfaceContainerHigh)
                            .clickable { tab = idx }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (sel) cs.onPrimary else cs.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            when (tab) {
                0 -> {
                    AuthField(curPw, { curPw = it }, "Current password", "Enter existing password", password = true)
                    AuthField(newPw1, { newPw1 = it }, "New password", "At least 6 characters", password = true)
                    AuthField(newPw2, { newPw2 = it }, "Confirm new password", "Type new password again", password = true)
                    PrimaryButton(if (working) "Updating..." else "Reset password", enabled = !working) {
                        if (busy) return@PrimaryButton
                        if (curPw.isEmpty()) { toast("Enter your current password."); return@PrimaryButton }
                        if (newPw1.length < 6) { toast("New password must be at least 6 characters."); return@PrimaryButton }
                        if (newPw1 != newPw2) { toast("New passwords do not match."); return@PrimaryButton }
                        busy = true; working = true
                        run(Api.Job<Boolean> { Api.setAccount(curPw, newPw1, "", ""); true }, object : Api.Callback<Boolean> {
                            override fun onSuccess(r: Boolean) {
                                busy = false; working = false
                                curPw = ""; newPw1 = ""; newPw2 = ""
                                toast("Password updated successfully.")
                            }
                            override fun onError(e: Api.ApiException) {
                                busy = false; working = false
                                toast(e.message ?: "Failed to update password.")
                            }
                        })
                    }
                }
                1 -> {
                    if (currentPhone.isNotEmpty()) {
                        Text("Current phone: $currentPhone", color = cs.onSurfaceVariant, fontSize = 13.sp)
                    }
                    AuthField(curPw, { curPw = it }, "Current password", "Verify your identity", password = true)
                    AuthField(newPhone, { newPhone = it }, "New phone number", "10 digit mobile number", KeyboardType.Phone)
                    PrimaryButton(if (working) "Updating..." else "Change phone number", enabled = !working) {
                        if (busy) return@PrimaryButton
                        val ph = newPhone.replace(Regex("\\D"), "")
                        if (curPw.isEmpty()) { toast("Enter your current password."); return@PrimaryButton }
                        if (ph.length < 10) { toast("Enter a valid 10-digit phone number."); return@PrimaryButton }
                        busy = true; working = true
                        run(Api.Job<JsonObject> { Api.updateContact(curPw, ph, "") }, object : Api.Callback<JsonObject> {
                            override fun onSuccess(r: JsonObject) {
                                busy = false; working = false
                                curPw = ""; newPhone = ""
                                onContactUpdated(Models.str(r, "phone"), "")
                                toast("Phone number updated.")
                            }
                            override fun onError(e: Api.ApiException) {
                                busy = false; working = false
                                toast(e.message ?: "Failed to update phone.")
                            }
                        })
                    }
                }
                2 -> {
                    if (currentEmail.isNotEmpty()) {
                        Text("Current email: $currentEmail", color = cs.onSurfaceVariant, fontSize = 13.sp)
                    }
                    AuthField(curPw, { curPw = it }, "Current password", "Verify your identity", password = true)
                    AuthField(newEmail, { newEmail = it }, "New email ID", "you@example.com", KeyboardType.Email)
                    PrimaryButton(if (working) "Updating..." else "Change email ID", enabled = !working) {
                        if (busy) return@PrimaryButton
                        val em = newEmail.trim()
                        if (curPw.isEmpty()) { toast("Enter your current password."); return@PrimaryButton }
                        if (!em.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) { toast("Enter a valid email address."); return@PrimaryButton }
                        busy = true; working = true
                        run(Api.Job<JsonObject> { Api.updateContact(curPw, "", em) }, object : Api.Callback<JsonObject> {
                            override fun onSuccess(r: JsonObject) {
                                busy = false; working = false
                                curPw = ""; newEmail = ""
                                onContactUpdated("", Models.str(r, "email"))
                                toast("Email ID updated.")
                            }
                            override fun onError(e: Api.ApiException) {
                                busy = false; working = false
                                toast(e.message ?: "Failed to update email.")
                            }
                        })
                    }
                }
            }
        }
    }
}
