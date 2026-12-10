package com.itachi.universe

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonObject
import com.itachi.universe.ui.*
import kotlinx.coroutines.delay

/**
 * Termux-style live server console & error log viewer inside Admin Panel.
 * Lets the owner view live Render logs/errors and execute diagnostic or shell commands directly.
 */
class AdminConsoleActivity : BaseActivity() {

    private data class ConsoleLine(val text: String, val kind: String = "log")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val dark = UI.dark(this)
        edgeToEdge(true)
        setContent {
            ItachiTheme(dark = true) {
                TerminalScreen()
            }
        }
    }

    @Composable
    private fun TerminalScreen() {
        val cs = MaterialTheme.colorScheme
        var liveLogs by remember { mutableStateOf(true) }
        var running by remember { mutableStateOf(false) }
        var cmd by remember { mutableStateOf("") }
        var entries by remember { mutableStateOf(listOf(ConsoleLine("Itachi Render Shell ready. Type 'help' or tap a quick command below.", "sys"))) }
        val listState = rememberLazyListState()

        fun append(text: String, kind: String = "out") {
            val newLines = text.split("\n").map { ConsoleLine(it, kind) }
            entries = (entries + newLines).takeLast(350)
        }

        fun fetchLogs(replace: Boolean) {
            run(Api.Job<List<String>> { Api.adminConsoleLogs(120) }, object : Api.Callback<List<String>> {
                override fun onSuccess(lines: List<String>) {
                    if (replace) {
                        entries = if (lines.isEmpty()) listOf(ConsoleLine("(no server logs yet)", "sys"))
                        else lines.map { ConsoleLine(it, "log") }
                    }
                }
                override fun onError(e: Api.ApiException) {
                    if (replace) append("[ERR] ${e.message ?: "Could not fetch logs"}", "err")
                }
            })
        }

        fun exec(command: String) {
            val clean = command.trim()
            if (clean.isEmpty() || running) return
            liveLogs = false
            cmd = ""
            append("itachi@render:~$ $clean", "cmd")
            running = true
            run(Api.Job<JsonObject> { Api.adminConsoleExec(clean) }, object : Api.Callback<JsonObject> {
                override fun onSuccess(r: JsonObject) {
                    running = false
                    val out = Models.str(r, "output")
                    val code = Models.num(r, "exit_code")
                    if (out.isNotEmpty()) append(out, if (code == 0) "out" else "err")
                    if (code != 0) append("[exit $code]", "err")
                }
                override fun onError(e: Api.ApiException) {
                    running = false
                    append("[ERR] ${e.message ?: "Command failed"}", "err")
                }
            })
        }

        // Auto-poll live server logs every 3s when Live Logs mode is enabled
        LaunchedEffect(liveLogs) {
            while (liveLogs) {
                fetchLogs(replace = true)
                delay(3000)
            }
        }

        LaunchedEffect(entries.size) {
            if (entries.isNotEmpty()) {
                listState.animateScrollToItem(entries.size - 1)
            }
        }

        val quickCmds = listOf("status", "logs 80", "clear-urls", "refresh-urls", "yt-dlp --version", "help")

        Column(
            Modifier
                .fillMaxSize()
                .background(Color(0xFF07080A))
                .windowInsetsPadding(WindowInsets.systemBars)
                .imePadding(),
        ) {
            // Top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111216))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { finish() }) {
                    MIcon(R.drawable.ic_back, Color.White, 20.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "Itachi Shell",
                        color = Color.White,
                        fontFamily = DisplayFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                    Text(
                        if (liveLogs) "● LIVE LOGS (3s)" else "● INTERACTIVE SHELL",
                        color = if (liveLogs) Color(0xFF22C55E) else cs.primary,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (liveLogs) Color(0xFF14532D) else Color(0xFF24242A))
                        .clickable { liveLogs = !liveLogs }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        if (liveLogs) "Pause" else "Live",
                        color = if (liveLogs) Color(0xFF86EFAC) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF24242A))
                        .clickable {
                            liveLogs = false
                            entries = listOf(ConsoleLine("Screen cleared.", "sys"))
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Text("Clear", color = Color(0xFFD4D4D8), fontSize = 12.sp)
                }
            }

            // Quick commands bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C0D11))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickCmds.forEach { qc ->
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1A1B22))
                            .border(1.dp, Color(0xFF2E303C), RoundedCornerShape(12.dp))
                            .clickable { exec(qc) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        Text(qc, color = Color(0xFFE4E4E7), fontFamily = FontFamily.Monospace, fontSize = 11.5.sp)
                    }
                }
            }

            // Terminal output scroll area
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                items(entries) { line ->
                    val col = when {
                        line.kind == "cmd" -> Color(0xFF38BDF8)
                        line.kind == "sys" -> Color(0xFFA1A1AA)
                        line.kind == "err" || line.text.contains("[ERRO]") || line.text.contains("ERROR:") || line.text.contains("FAILED") -> Color(0xFFF87171)
                        line.text.contains("[WARN]") || line.text.contains("failed:") -> Color(0xFFFBBF24)
                        line.text.contains("Pre-extracted") || line.text.contains("succeeded") || line.text.contains("OK ") -> Color(0xFF4ADE80)
                        else -> Color(0xFFE4E4E7)
                    }
                    Text(
                        line.text,
                        color = col,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp,
                        lineHeight = 16.5.sp,
                    )
                }
            }

            // Bottom Termux-style command prompt bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF111216))
                    .border(1.dp, Color(0xFF27272F))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "$ ",
                    color = Color(0xFF4ADE80),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
                BasicTextField(
                    value = cmd,
                    onValueChange = { cmd = it },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.5.sp,
                    ),
                    cursorBrush = SolidColor(cs.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { exec(cmd) }),
                    decorationBox = { inner ->
                        Box(Modifier.fillMaxWidth()) {
                            if (cmd.isEmpty()) {
                                Text(
                                    "Enter command (e.g. status, yt-test <id>, ls)...",
                                    color = Color(0xFF71717A),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (running) Color(0xFF3F3F46) else cs.primary)
                        .clickable(enabled = !running) { exec(cmd) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Text(
                        if (running) "..." else "Run",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.5.sp,
                    )
                }
            }
        }
    }
}
