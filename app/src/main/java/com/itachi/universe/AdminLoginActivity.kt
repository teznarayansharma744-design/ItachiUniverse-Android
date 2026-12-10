package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.ui.*

class AdminLoginActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Api.hasAdminSession()) {
            startActivity(Intent(this, AdminPanelActivity::class.java))
            finish()
            return
        }
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val glassOn = LiquidFx.enabled(this)
        setContent {
            ItachiTheme(dark) {
                val cs = MaterialTheme.colorScheme
                var url by remember { mutableStateOf(Api.baseUrl()) }
                var password by remember { mutableStateOf("") }
                var error by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }

                ScreenScaffold(glassOn, "", "Admin", { finish() }) { pad ->
                    FormColumn(pad, "Admin login", "Only for the owner. Generate and manage student keys here.") {
                        AuthField(url, { url = it }, "Server address", "https://your-app.onrender.com", keyboard = KeyboardType.Uri)
                        AuthField(password, { password = it }, "Password", "Admin password", password = true)
                        if (error.isNotEmpty()) {
                            Text(error, color = cs.error, fontSize = 13.sp, modifier = Modifier.padding(start = 4.dp))
                        }
                        PrimaryButton(if (working) "Logging in..." else "Log in", enabled = !working) {
                            if (busy) return@PrimaryButton
                            if (password.isEmpty()) {
                                error = "Enter the admin password."
                                return@PrimaryButton
                            }
                            error = ""
                            busy = true
                            working = true
                            Api.setBaseUrl(url)
                            run(Api.Job<Any?> { Api.adminLogin(password); null }, object : Api.Callback<Any?> {
                                override fun onSuccess(r: Any?) {
                                    startActivity(Intent(this@AdminLoginActivity, AdminPanelActivity::class.java))
                                    finish()
                                }
                                override fun onError(e: Api.ApiException) {
                                    busy = false
                                    working = false
                                    error = e.message ?: "Login failed."
                                }
                            })
                        }
                    }
                }
            }
        }
    }
}
