package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itachi.universe.ui.*

/** Enter the premium key; also accepts the admin code (404 fallback) exactly like before. */
class KeyActivity : BaseActivity() {
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val deviceId = DeviceId.get(this)
        setContent {
            ItachiTheme(dark) {
                val cs = MaterialTheme.colorScheme
                var key by remember { mutableStateOf("") }
                var working by remember { mutableStateOf(false) }
                ScreenScaffold(false, "", "Premium Key", { finish() }) { pad ->
                    FormColumn(pad, "Enter your key", "Type the premium key you received. It unlocks every lecture on this device.") {
                        LinkButton("Buy Premium on Telegram") { openShopBot() }
                        AuthField(key, { key = it.uppercase() }, "Premium Key", "XXXX-XXXX-XXXX-XXXX", mono = true)
                        Surface(shape = MaterialTheme.shapes.large, color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth().outlined(MaterialTheme.shapes.large)) {
                            Row(Modifier.padding(start = 16.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Device ID", color = cs.onSurfaceVariant, fontSize = 12.sp)
                                    Text(deviceId, color = cs.onSurface, fontFamily = FontFamily.Monospace, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                }
                                TextButton({ copyToClipboard(deviceId, "Device ID copied.") }) { Text("Copy") }
                            }
                        }
                        PrimaryButton(if (working) "Activating..." else "Activate Premium", enabled = !working) {
                            if (busy) return@PrimaryButton
                            val k = key.trim()
                            if (k.isEmpty()) { toast("Please enter your key."); return@PrimaryButton }
                            busy = true; working = true
                            activate(k, deviceId) { busy = false; working = false }
                        }
                        LinkButton("Already created a password? Log in") {
                            startActivity(Intent(this@KeyActivity, LoginActivity::class.java))
                        }
                        Surface(shape = MaterialTheme.shapes.large, color = cs.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "One key works on one device only. Once activated, it is locked to this phone's Device ID.",
                                color = cs.onPrimaryContainer, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun activate(k: String, deviceId: String, reset: () -> Unit) {
        run(Api.Job<Boolean> {
            try {
                Api.activate(k, deviceId)
                false
            } catch (e: Api.ApiException) {
                if (e.httpCode == 404) {
                    try { Api.adminLogin(k); return@Job true } catch (ignored: Api.ApiException) { }
                }
                throw e
            }
        }, object : Api.Callback<Boolean> {
            override fun onSuccess(admin: Boolean) {
                if (admin) { toast("Admin unlocked. Open the Admin tab."); goHome(); return }
                Access.premium = true
                val i = Intent(this@KeyActivity, if (Api.hasPassword) HomeActivity::class.java else AccountActivity::class.java)
                i.putExtra("setup", true)
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                startActivity(i); finish()
            }
            override fun onError(e: Api.ApiException) { reset(); toast(e.message ?: "Something went wrong.") }
        })
    }
}
