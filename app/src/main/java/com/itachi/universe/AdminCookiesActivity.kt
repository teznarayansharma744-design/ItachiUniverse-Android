package com.itachi.universe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.google.gson.JsonObject
import androidx.compose.material3.IconButton
import com.itachi.universe.ui.DisplayFont
import com.itachi.universe.ui.ItachiTheme
import com.itachi.universe.ui.MIcon
import com.itachi.universe.ui.SectionTitle

private data class CookieEntry(
    val site: String,
    val count: Int,
    val domains: String,
)

private val PRESET_SITES = listOf(
    "youtube" to "YouTube",
    "instagram" to "Instagram",
    "tiktok" to "TikTok",
    "facebook" to "Facebook",
    "twitter" to "X (Twitter)",
    "terabox" to "TeraBox",
    "pinterest" to "Pinterest",
    "reddit" to "Reddit",
    "xhamster" to "xHamster",
    "telegram" to "Telegram",
    "douyin" to "Douyin",
    "xiaohongshu" to "RedNote",
    "kuaishou" to "Kuaishou",
    "custom" to "+ Custom App",
)

class AdminCookiesActivity : BaseActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContent {
            ItachiTheme(UI.dark(this)) { Screen() }
        }
    }

    @Composable
    private fun Screen() {
        val cs = MaterialTheme.colorScheme
        val ctx = LocalContext.current

        var selectedPreset by remember { mutableStateOf("youtube") }
        var customSite by remember { mutableStateOf("") }
        var encryptedBlob by remember { mutableStateOf("") }
        var pickedFileName by remember { mutableStateOf("") }
        var passphrase by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var statusMsg by remember { mutableStateOf<String?>(null) }
        var isErr by remember { mutableStateOf(false) }
        var entries by remember { mutableStateOf<List<CookieEntry>>(emptyList()) }
        var loadingList by remember { mutableStateOf(true) }

        fun loadList() {
            loadingList = true
            runJob(
                Api.Job<JsonObject> { Api.adminListCookies() },
                object : Api.Callback<JsonObject> {
                    override fun onSuccess(d: JsonObject) {
                        loadingList = false
                        val out = ArrayList<CookieEntry>()
                        if (d.has("items") && d.get("items").isJsonArray) {
                            for (el in d.getAsJsonArray("items")) {
                                if (!el.isJsonObject) continue
                                val o = el.asJsonObject
                                val doms = ArrayList<String>()
                                if (o.has("domains") && o.get("domains").isJsonArray) {
                                    for (de in o.getAsJsonArray("domains")) doms.add(de.asString)
                                }
                                out.add(
                                    CookieEntry(
                                        site = Models.str(o, "site"),
                                        count = Models.num(o, "cookie_count"),
                                        domains = doms.joinToString(", "),
                                    )
                                )
                            }
                        }
                        entries = out
                    }
                    override fun onError(e: Api.ApiException) {
                        loadingList = false
                        statusMsg = e.message ?: "Could not load cookies list."
                        isErr = true
                    }
                },
            )
        }

        LaunchedEffect(Unit) { loadList() }

        val filePicker = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }?.trim() ?: ""
                if (!text.startsWith("ITACHI_CK1:")) {
                    statusMsg = "Direct cookies.txt blocked! Pehle Termux me encrypt_cookies.py se .enc file banao."
                    isErr = true
                    return@rememberLauncherForActivityResult
                }
                encryptedBlob = text
                pickedFileName = uri.lastPathSegment?.substringAfterLast('/') ?: "cookies.enc"
                statusMsg = "Encrypted file loaded (${text.length} chars). Passphrase daal kar Upload karo."
                isErr = false
            } catch (e: Exception) {
                statusMsg = "Could not read file: ${e.message}"
                isErr = true
            }
        }

        fun upload() {
            val targetSite = if (selectedPreset == "custom") customSite.trim().lowercase() else selectedPreset
            if (targetSite.length < 2) {
                statusMsg = "Please enter a valid custom app/site name (e.g. vimeo, twitch)."
                isErr = true
                return
            }
            val blob = encryptedBlob.trim()
            if (!blob.startsWith("ITACHI_CK1:")) {
                statusMsg = "Only encrypted cookies (ITACHI_CK1:...) are allowed. Direct cookies.txt is blocked."
                isErr = true
                return
            }
            if (passphrase.isBlank()) {
                statusMsg = "Please enter the passphrase you used in Termux."
                isErr = true
                return
            }
            busy = true
            statusMsg = null
            runJob(
                Api.Job<JsonObject> { Api.adminUploadCookies(targetSite, blob, passphrase) },
                object : Api.Callback<JsonObject> {
                    override fun onSuccess(d: JsonObject) {
                        busy = false
                        val cnt = Models.num(d, "cookie_count")
                        val sk = Models.str(d, "site").ifEmpty { targetSite }
                        encryptedBlob = ""
                        pickedFileName = ""
                        passphrase = ""
                        statusMsg = "Uploaded! $cnt encrypted cookies active for $sk."
                        isErr = false
                        Toast.makeText(ctx, "Cookies active for $sk!", Toast.LENGTH_SHORT).show()
                        loadList()
                    }
                    override fun onError(e: Api.ApiException) {
                        busy = false
                        statusMsg = e.message ?: "Upload failed."
                        isErr = true
                    }
                },
            )
        }

        Column(
            Modifier
                .fillMaxSize()
                .background(cs.background)
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { finish() }) { MIcon(R.drawable.m_arrow_left, cs.onSurface, 22.dp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Encrypted Cookies",
                        color = cs.onSurface,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = DisplayFont,
                    )
                    Text(
                        "Per-app encrypted cookies vault (ITACHI_CK1)",
                        color = cs.onSurfaceVariant,
                        fontSize = 12.sp,
                    )
                }
            }

            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Termux encryption instructions card
                item {
                    val cmd = "python3 ~/itachi-backend/encrypt_cookies.py cookies.txt YOUR_PASS"
                    Column(
                        Modifier.fillMaxWidth().cardSurface(RoundedCornerShape(22.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            "Step 1: Encrypt cookies.txt in Termux",
                            color = cs.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerHigh) {
                            Text(
                                cmd,
                                color = cs.onSurface,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.fillMaxWidth().padding(10.dp),
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("Termux Command", cmd))
                                Toast.makeText(ctx, "Termux command copied!", Toast.LENGTH_SHORT).show()
                            },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("Copy Termux Command", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // Upload form card
                item {
                    Column(
                        Modifier.fillMaxWidth().cardSurface(RoundedCornerShape(22.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            "Step 2: Select App & Upload .enc File",
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                        )
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            PRESET_SITES.forEach { (key, label) ->
                                val sel = selectedPreset == key
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (sel) cs.primary else cs.surfaceContainerHigh,
                                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { selectedPreset = key },
                                ) {
                                    Text(
                                        label,
                                        color = if (sel) cs.onPrimary else cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }

                        if (selectedPreset == "custom") {
                            OutlinedTextField(
                                value = customSite,
                                onValueChange = { customSite = it },
                                label = { Text("Custom app/site name (e.g. vimeo, bilibili)") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { filePicker.launch(arrayOf("*/*")) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    if (pickedFileName.isEmpty()) "Pick .enc File" else "Loaded: $pickedFileName",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim() ?: ""
                                    if (clip.startsWith("ITACHI_CK1:")) {
                                        encryptedBlob = clip
                                        pickedFileName = "Pasted ITACHI_CK1"
                                        statusMsg = "Encrypted text pasted (${clip.length} chars)."
                                        isErr = false
                                    } else {
                                        statusMsg = "Clipboard does not contain an ITACHI_CK1:... encrypted blob."
                                        isErr = true
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                            ) {
                                Text("Paste .enc")
                            }
                        }

                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text("Termux Encryption Passphrase") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Button(
                            onClick = { upload() },
                            enabled = !busy,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            if (busy) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = cs.onPrimary)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(if (busy) "Decrypting & Saving..." else "Upload Encrypted Cookies", fontWeight = FontWeight.Bold)
                        }

                        if (statusMsg != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isErr) cs.errorContainer else cs.primaryContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    statusMsg ?: "",
                                    color = if (isErr) cs.onErrorContainer else cs.onPrimaryContainer,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                    }
                }

                // Active uploaded cookies list
                item { SectionTitle("Active Site Cookies (${entries.size})") }
                if (loadingList) {
                    item {
                        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.Center) {
                            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.5.dp)
                        }
                    }
                } else if (entries.isEmpty()) {
                    item {
                        Text(
                            "No site cookies uploaded yet. Encrypt cookies.txt in Termux and upload above.",
                            color = cs.onSurfaceVariant,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    items(entries, key = { it.site }) { item ->
                        Row(
                            Modifier.fillMaxWidth().cardSurface(RoundedCornerShape(18.dp)).padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    item.site.uppercase(),
                                    color = cs.onSurface,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "${item.count} cookies" + if (item.domains.isNotEmpty()) " • ${item.domains}" else "",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TextButton(
                                onClick = {
                                    runJob(
                                        Api.Job<Void> { Api.adminDeleteCookies(item.site); null },
                                        object : Api.Callback<Void> {
                                            override fun onSuccess(v: Void?) {
                                                Toast.makeText(ctx, "Deleted ${item.site} cookies", Toast.LENGTH_SHORT).show()
                                                loadList()
                                            }
                                            override fun onError(e: Api.ApiException) {
                                                Toast.makeText(ctx, e.message ?: "Delete failed", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                    )
                                },
                            ) {
                                Text("Delete", color = cs.error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
