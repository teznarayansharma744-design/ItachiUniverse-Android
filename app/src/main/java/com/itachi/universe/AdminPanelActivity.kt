package com.itachi.universe

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.itachi.universe.ui.*
import kotlinx.coroutines.delay

class AdminPanelActivity : BaseActivity() {
    private var stats by mutableStateOf<Models.AdminStats?>(null)
    private var keys by mutableStateOf<List<Models.AdminKey>>(emptyList())
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var query by mutableStateOf("")
    private var createdKey by mutableStateOf<Models.AdminKey?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(dark)
        val glassOn = LiquidFx.enabled(this)
        setContent {
            ItachiTheme(dark) { Root(glassOn) }
        }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun toLogin() {
        startActivity(Intent(this, AdminLoginActivity::class.java))
        finish()
    }

    private fun load() {
        loading = true
        error = null
        val q = query.trim()
        run(Api.Job<Pair<Models.AdminStats, List<Models.AdminKey>>> {
            val s = Api.adminStats()
            val k = Api.adminKeys(q)
            s to k
        }, object : Api.Callback<Pair<Models.AdminStats, List<Models.AdminKey>>> {
            override fun onSuccess(r: Pair<Models.AdminStats, List<Models.AdminKey>>) {
                stats = r.first
                keys = r.second
                loading = false
            }
            override fun onError(e: Api.ApiException) {
                loading = false
                if (e.unauthorized) { toLogin(); return }
                error = e.message ?: "Could not load admin data."
            }
        })
    }

    private fun change(job: Api.Job<Any?>, done: String) {
        run(job, object : Api.Callback<Any?> {
            override fun onSuccess(r: Any?) { toast(done); load() }
            override fun onError(e: Api.ApiException) {
                if (e.unauthorized) toLogin() else toast(e.message ?: "Action failed.")
            }
        })
    }

    private fun date(iso: String?): String = if (iso != null && iso.length >= 10) iso.substring(0, 10) else (iso ?: "")

    @Composable
    private fun Root(glassOn: Boolean) {
        val cs = MaterialTheme.colorScheme
        var showCreate by remember { mutableStateOf(false) }
        var showNotice by remember { mutableStateOf(false) }
        var confirmClearUrls by remember { mutableStateOf(false) }
        var changeDeviceFor by remember { mutableStateOf<Models.AdminKey?>(null) }
        var deleteKeyFor by remember { mutableStateOf<Models.AdminKey?>(null) }

        // Debounced search whenever query changes
        var firstSearch by remember { mutableStateOf(true) }
        LaunchedEffect(query) {
            if (firstSearch) { firstSearch = false; return@LaunchedEffect }
            delay(350)
            load()
        }

        Box(Modifier.fillMaxSize()) {
            ScreenScaffold(glassOn, "Owner", "Admin panel", { finish() }) { pad ->
                LazyColumn(
                    Modifier.fillMaxSize().imePadding(),
                    contentPadding = PaddingValues(
                        start = 18.dp, end = 18.dp,
                        top = pad.calculateTopPadding(), bottom = 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Quick actions bar
                    item(key = "actions") {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ActionChip("App Control") { startActivity(Intent(this@AdminPanelActivity, AdminAppControlActivity::class.java)) }
                            ActionChip("Tests & VVI") { startActivity(Intent(this@AdminPanelActivity, AdminStudyActivity::class.java)) }
                            ActionChip("Lectures") { startActivity(Intent(this@AdminPanelActivity, AdminContentActivity::class.java)) }
                            ActionChip("Live Shell") { startActivity(Intent(this@AdminPanelActivity, AdminConsoleActivity::class.java)) }
                            ActionChip("Cookies") { startActivity(Intent(this@AdminPanelActivity, AdminCookiesActivity::class.java)) }
                            ActionChip("About page") { startActivity(Intent(this@AdminPanelActivity, AdminAboutActivity::class.java)) }
                            ActionChip("Home notice") { showNotice = true }
                            ActionChip("Log out", danger = true) {
                                Api.adminLogout()
                                toLogin()
                            }
                        }
                    }

                    // Server & Streams Control Center (Termux Shell + Refresh/Remove All URLs)
                    item(key = "server_control") {
                        val shape = RoundedCornerShape(24.dp)
                        Column(
                            Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Server & Stream Control", color = cs.onSurface, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
                                    Text("Live Render logs, shell commands & cached stream URLs", color = cs.onSurfaceVariant, fontSize = 12.sp)
                                }
                            }
                            Button(
                                onClick = { startActivity(Intent(this@AdminPanelActivity, AdminAppControlActivity::class.java)) },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Live App Control Center (Texts, Screenshots, Player 2, Downloads)", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { startActivity(Intent(this@AdminPanelActivity, AdminStudyActivity::class.java)) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Tests (.txt), VVI Questions & Google AI Studio Key", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { startActivity(Intent(this@AdminPanelActivity, AdminConsoleActivity::class.java)) },
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Live Shell", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        change(Api.Job { Api.adminRefreshStreamUrls(); null }, "Refreshing all stream URLs in background.")
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Refresh URLs", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                }
                            }
                            OutlinedButton(
                                onClick = { startActivity(Intent(this@AdminPanelActivity, AdminCookiesActivity::class.java)) },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Encrypted Cookies (Per-App Vault)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { confirmClearUrls = true },
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.error),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Remove all cached stream URLs", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Stats row + sales card
                    stats?.let { s ->
                        item(key = "stats") {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                StatTile("Total", s.total, Modifier.weight(1f))
                                StatTile("Active", s.active, Modifier.weight(1f))
                                StatTile("Expired", s.expired, Modifier.weight(1f))
                                StatTile("Revoked", s.revoked, Modifier.weight(1f))
                            }
                        }
                        item(key = "sales") {
                            val shape = RoundedCornerShape(24.dp)
                            Column(Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Sales", color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                Text(
                                    "\u20B9${s.revenue} total  \u00B7  ${s.orders} orders",
                                    color = cs.onSurface, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont,
                                )
                                Text(
                                    "\u20B9${s.revenueWeek} in the last 7 days  \u00B7  ${s.ordersToday} orders today",
                                    color = cs.onSurfaceVariant, fontSize = 13.sp,
                                )
                                if (s.top.isNotEmpty()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Most watched", color = cs.onSurfaceVariant, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    s.top.forEachIndexed { idx, line ->
                                        Text("${idx + 1}. $line", color = cs.onSurface, fontSize = 13.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Search field
                    item(key = "search") {
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            placeholder = { Text("Search by key, device or name") },
                            leadingIcon = { MIcon(R.drawable.m_magnify, cs.onSurfaceVariant, 20.dp) },
                            trailingIcon = if (query.isNotEmpty()) {
                                { IconButton(onClick = { query = "" }) { MIcon(R.drawable.ic_close, cs.onSurfaceVariant, 18.dp) } }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(28.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = cs.surfaceContainerHigh,
                                unfocusedContainerColor = cs.surfaceContainerHigh,
                                focusedBorderColor = cs.primary,
                                unfocusedBorderColor = cs.outlineVariant,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Keys list / loading / error
                    if (loading && keys.isEmpty()) {
                        item(key = "loading") {
                            Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = cs.primary)
                            }
                        }
                    } else if (error != null) {
                        item(key = "error") {
                            val shape = RoundedCornerShape(24.dp)
                            Column(Modifier.fillMaxWidth().cardSurface(shape).padding(16.dp)) {
                                Text(error ?: "", color = cs.onSurfaceVariant, fontSize = 14.sp)
                                TextButton(onClick = { load() }) { Text("Try again") }
                            }
                        }
                    } else if (keys.isEmpty()) {
                        item(key = "empty") {
                            Box(Modifier.fillMaxWidth().padding(top = 32.dp), contentAlignment = Alignment.Center) {
                                Text("No keys here yet.", color = cs.onSurfaceVariant, fontSize = 14.sp)
                            }
                        }
                    } else {
                        items(keys, key = { it.key }) { k ->
                            KeyCard(
                                k = k,
                                onChangeDevice = { changeDeviceFor = k },
                                onDelete = { deleteKeyFor = k },
                            )
                        }
                    }
                }
            }

            // Floating red New Key button
            ExtendedFloatingActionButton(
                onClick = { showCreate = true },
                containerColor = cs.primary,
                contentColor = cs.onPrimary,
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(end = 20.dp, bottom = 20.dp),
            ) {
                Text("+  New key", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
        }

        if (showNotice) NoticeDialog(onDismiss = { showNotice = false })
        if (confirmClearUrls) {
            AlertDialog(
                onDismissRequest = { confirmClearUrls = false },
                title = { Text("Remove all stream URLs?", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = { Text("This clears all cached YouTube stream URLs from server RAM and database. Fresh URLs will be extracted automatically on next refresh or play.") },
                dismissButton = { TextButton(onClick = { confirmClearUrls = false }) { Text("Cancel") } },
                confirmButton = {
                    TextButton(onClick = {
                        confirmClearUrls = false
                        run(Api.Job<Int> { Api.adminClearStreamUrls() }, object : Api.Callback<Int> {
                            override fun onSuccess(n: Int) { toast("Removed $n cached stream URLs.") }
                            override fun onError(e: Api.ApiException) { toast(e.message ?: "Failed to clear URLs.") }
                        })
                    }) { Text("Remove all", color = cs.error, fontWeight = FontWeight.Bold) }
                },
            )
        }
        if (showCreate) CreateKeyDialog(
            onDismiss = { showCreate = false },
            onCreated = { k -> showCreate = false; load(); createdKey = k },
        )
        createdKey?.let { k ->
            val msg = "Your Itachi Universe premium key:\n${k.key}\n\nValid until ${date(k.expiresAt)}. It works only on your device."
            AlertDialog(
                onDismissRequest = { createdKey = null },
                title = { Text("Key created", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(k.key, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text("Valid until ${date(k.expiresAt)}", color = cs.onSurfaceVariant, fontSize = 13.sp)
                    }
                },
                dismissButton = {
                    Row {
                        TextButton(onClick = { copyToClipboard(k.key, "Key copied.") }) { Text("Copy key") }
                        TextButton(onClick = { copyToClipboard(msg, "Message copied. Paste it in Telegram or WhatsApp.") }) { Text("Copy msg") }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { createdKey = null },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Done") }
                },
            )
        }
        changeDeviceFor?.let { k ->
            var dev by remember(k.key) { mutableStateOf(k.deviceId ?: "") }
            AlertDialog(
                onDismissRequest = { changeDeviceFor = null },
                title = { Text("Change device", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = {
                    OutlinedTextField(
                        value = dev, onValueChange = { dev = it },
                        label = { Text("New Device ID") }, singleLine = true,
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                },
                dismissButton = { TextButton(onClick = { changeDeviceFor = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            val v = dev.trim()
                            changeDeviceFor = null
                            if (v.isNotEmpty()) change(Api.Job { Api.changeKeyDevice(k.key, v); null }, "Device changed.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Save") }
                },
            )
        }
        deleteKeyFor?.let { k ->
            AlertDialog(
                onDismissRequest = { deleteKeyFor = null },
                title = { Text("Delete this key?", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
                text = { Text("The student will lose access.") },
                dismissButton = { TextButton(onClick = { deleteKeyFor = null }) { Text("Cancel") } },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteKeyFor = null
                            change(Api.Job { Api.deleteKey(k.key); null }, "Key deleted.")
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                    ) { Text("Delete") }
                },
            )
        }
    }

    @Composable
    private fun ActionChip(label: String, danger: Boolean = false, onClick: () -> Unit) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(20.dp)
        Box(
            Modifier
                .clip(shape)
                .background(if (danger) cs.primaryContainer else cs.surfaceContainerHigh)
                .outlined(shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                label,
                color = if (danger) cs.onPrimaryContainer else cs.onSurface,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }

    @Composable
    private fun StatTile(label: String, value: Int, modifier: Modifier) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(20.dp)
        Column(
            modifier.cardSurface(shape).padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(value.toString(), color = cs.onSurface, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, fontFamily = DisplayFont)
            Text(label, color = cs.onSurfaceVariant, fontSize = 11.sp, maxLines = 1)
        }
    }

    @Composable
    private fun KeyCard(k: Models.AdminKey, onChangeDevice: () -> Unit, onDelete: () -> Unit) {
        val cs = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(22.dp)
        var menuOpen by remember { mutableStateOf(false) }
        val revoked = "revoked" == k.status
        val statusColor = when (k.status) {
            "active" -> Color(0xFF34C77B)
            "revoked" -> Color(0xFFFF6B6B)
            else -> Color(0xFFFFB84D)
        }
        Column(Modifier.fillMaxWidth().cardSurface(shape).padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    k.key, color = cs.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    k.status.uppercase(), color = statusColor, fontSize = 10.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .background(statusColor.copy(alpha = 0.18f), RoundedCornerShape(50))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
                Box {
                    IconButton(onClick = { menuOpen = true }) {
                        MIcon(R.drawable.ic_more, cs.onSurface, 22.dp)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(text = { Text("Copy key") }, onClick = { menuOpen = false; copyToClipboard(k.key, "Key copied.") })
                        DropdownMenuItem(text = { Text("Extend 30 days") }, onClick = {
                            menuOpen = false
                            change(Api.Job { Api.extendKey(k.key, 30); null }, "Extended by 30 days.")
                        })
                        DropdownMenuItem(text = { Text("Change device / log out phone") }, onClick = { menuOpen = false; onChangeDevice() })
                        DropdownMenuItem(text = { Text(if (revoked) "Restore" else "Revoke") }, onClick = {
                            menuOpen = false
                            if (revoked) change(Api.Job { Api.restoreKey(k.key); null }, "Key restored.")
                            else change(Api.Job { Api.revokeKey(k.key); null }, "Key revoked.")
                        })
                        DropdownMenuItem(text = { Text("Delete", color = cs.error) }, onClick = { menuOpen = false; onDelete() })
                    }
                }
            }
            val line = if ("active" == k.status) "${k.daysLeft} days left  \u2022  until ${date(k.expiresAt)}" else "Expires ${date(k.expiresAt)}"
            Text(line, color = cs.onSurfaceVariant, fontSize = 12.sp)
            Text("Device ${k.deviceId}", color = cs.onSurfaceVariant, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            if (!k.note.isNullOrEmpty()) {
                Text(k.note, color = cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }

    @Composable
    private fun NoticeDialog(onDismiss: () -> Unit) {
        val cs = MaterialTheme.colorScheme
        var text by remember { mutableStateOf("") }
        var link by remember { mutableStateOf("") }
        LaunchedEffect(Unit) {
            run(Api.Job<JsonObject> { Api.announce() }, object : Api.Callback<JsonObject> {
                override fun onSuccess(d: JsonObject) {
                    text = Models.str(d, "text")
                    link = Models.str(d, "link")
                }
                override fun onError(e: Api.ApiException) {}
            })
        }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Home notice", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = text, onValueChange = { text = it },
                        label = { Text("Notice (empty hides it)") },
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = link, onValueChange = { link = it },
                        label = { Text("Link (optional)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val t = text.trim(); val l = link.trim()
                        onDismiss()
                        run(Api.Job<JsonObject> { Api.saveAnnounce(t, l) }, object : Api.Callback<JsonObject> {
                            override fun onSuccess(r: JsonObject) { toast("Saved.") }
                            override fun onError(e: Api.ApiException) { toast(e.message ?: "Failed.") }
                        })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                ) { Text("Save") }
            },
        )
    }

    @Composable
    private fun CreateKeyDialog(onDismiss: () -> Unit, onCreated: (Models.AdminKey) -> Unit) {
        val cs = MaterialTheme.colorScheme
        var device by remember { mutableStateOf("") }
        var days by remember { mutableStateOf("30") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("New key", fontFamily = DisplayFont, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = device, onValueChange = { device = it.uppercase() },
                        label = { Text("Device ID (from student)") }, placeholder = { Text("A7F3-92KD-41QX") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(7, 30, 90, 180, 365).forEach { d ->
                            val sel = days == d.toString()
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                                    .background(if (sel) cs.primary else cs.surfaceContainerHighest)
                                    .clickable { days = d.toString() }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(d.toString(), color = if (sel) cs.onPrimary else cs.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = days, onValueChange = { days = it.filter { c -> c.isDigit() } },
                        label = { Text("Valid for (days)") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = note, onValueChange = { note = it },
                        label = { Text("Student name or note (optional)") }, placeholder = { Text("Rahul, batch 1") },
                        singleLine = true, shape = MaterialTheme.shapes.large, modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
            confirmButton = {
                Button(
                    onClick = {
                        val dev = device.trim()
                        val n = days.trim().toIntOrNull() ?: 0
                        if (dev.isEmpty() || n <= 0) { toast("Enter the Device ID and number of days."); return@Button }
                        run(Api.Job<Models.AdminKey> { Api.createKey(dev, n, note.trim()) }, object : Api.Callback<Models.AdminKey> {
                            override fun onSuccess(k: Models.AdminKey) { onCreated(k) }
                            override fun onError(e: Api.ApiException) {
                                if (e.unauthorized) toLogin() else toast(e.message ?: "Failed.")
                            }
                        })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                ) { Text("Generate key") }
            },
        )
    }
}
