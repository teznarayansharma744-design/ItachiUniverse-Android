package com.itachi.universe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.itachi.universe.ui.DisplayFont
import com.itachi.universe.ui.MIcon
import com.itachi.universe.ui.SectionTitle
import com.itachi.universe.ui.outlined
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class DlQuality(
    val formatId: String,
    val label: String,
    val ext: String,
    val size: String,
    val kind: String,
    val directUrl: String,
    val streamUrl: String = "",
    val downloadUrl: String = "",
    val expiresAt: Long = 0L,
) {
    fun playableUrl(): String = streamUrl.ifEmpty { directUrl }
}

private fun parseQualities(arr: JsonArray?): List<DlQuality> {
    if (arr == null) return emptyList()
    val out = ArrayList<DlQuality>()
    for (el in arr) {
        if (!el.isJsonObject) continue
        val o = el.asJsonObject
        val exp = try {
            if (o.has("expires_at") && !o.get("expires_at").isJsonNull) o.get("expires_at").asLong else 0L
        } catch (_: Exception) { 0L }
        out.add(
            DlQuality(
                formatId = Models.str(o, "format_id"),
                label = Models.str(o, "label").ifEmpty { "Best" },
                ext = Models.str(o, "ext").ifEmpty { "mp4" },
                size = Models.str(o, "size"),
                kind = Models.str(o, "kind"),
                directUrl = Models.str(o, "direct_url"),
                streamUrl = Models.str(o, "stream_url"),
                downloadUrl = Models.str(o, "download_url"),
                expiresAt = exp,
            )
        )
    }
    return out
}

private fun formatBytes(b: Long): String {
    if (b <= 0L) return ""
    val mb = b / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format("%.2f GB", mb / 1024.0)
    else if (mb >= 1.0) String.format("%.1f MB", mb)
    else "${maxOf(1L, b / 1024L)} KB"
}

private fun formatExpiry(remSec: Long): String {
    if (remSec <= 0L) return "Expired"
    val m = remSec / 60L
    val s = remSec % 60L
    return if (m >= 60L) "${m / 60L}h ${m % 60L}m" else "${m}m ${s}s"
}

private fun copyToClipboard(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(ctx, "Original Stream URL copied!", Toast.LENGTH_SHORT).show()
}

private fun inferHeightFromLabel(label: String): Int {
    val m = Regex("(\\d{3,4})p", RegexOption.IGNORE_CASE).find(label)
    return m?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
}

private fun openInAppPlayer(
    ctx: Context,
    streamUrl: String,
    title: String,
    subtitle: String,
    qualities: List<DlQuality> = emptyList(),
    audioUrl: String = "",
) {
    val i = Intent(ctx, PlayerActivity::class.java)
    i.putExtra("id", -1)
    i.putExtra("direct_url", streamUrl)
    i.putExtra("title", title.ifEmpty { "Stream Video" })
    i.putExtra("subtitle", subtitle)
    if (audioUrl.isNotEmpty()) {
        i.putExtra("stream_audio_url", audioUrl)
    }
    if (qualities.isNotEmpty()) {
        val arr = JsonArray()
        for (q in qualities) {
            val u = q.playableUrl()
            if (u.isEmpty()) continue
            val o = JsonObject()
            o.addProperty("key", q.formatId)
            val resolvedKind = if (q.kind == "video" && audioUrl.isEmpty()) "combined" else q.kind.ifEmpty { "combined" }
            o.addProperty("kind", resolvedKind)
            o.addProperty("label", q.label.ifEmpty { "Auto" })
            o.addProperty("height", inferHeightFromLabel(q.label))
            o.addProperty("ext", q.ext.ifEmpty { "mp4" })
            o.addProperty("size", q.size)
            o.addProperty("url", u)
            arr.add(o)
        }
        if (arr.size() > 0) {
            i.putExtra("stream_qualities_json", arr.toString())
        }
    }
    ctx.startActivity(i)
}

private fun inferMediaType(rawType: String, ext: String): String {
    val t = rawType.trim().lowercase()
    if (t in setOf("video", "audio", "image", "document", "archive", "file")) return t
    val e = ext.trim().lowercase()
    return when {
        e in setOf("mp4", "mkv", "webm", "mov", "m4v", "avi", "ts", "m3u8", "3gp") -> "video"
        e in setOf("mp3", "m4a", "wav", "ogg", "flac", "aac", "opus") -> "audio"
        e in setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "avif") -> "image"
        e in setOf("pdf", "doc", "docx", "ppt", "pptx", "xls", "xlsx", "txt", "csv", "epub") -> "document"
        e in setOf("zip", "rar", "7z", "tar", "gz", "apk", "xapk", "exe", "iso") -> "archive"
        else -> "file"
    }
}

private fun mediaTypeBadge(mediaType: String, ext: String): String {
    val e = ext.trim().uppercase()
    return when (mediaType) {
        "video" -> if (e.isNotEmpty() && e != "M3U8") "VIDEO • $e" else "VIDEO"
        "audio" -> if (e.isNotEmpty()) "AUDIO • $e" else "AUDIO"
        "image" -> if (e.isNotEmpty()) "IMAGE • $e" else "IMAGE"
        "document" -> if (e.isNotEmpty()) "$e DOCUMENT" else "DOCUMENT"
        "archive" -> if (e == "APK" || e == "XAPK") "ANDROID APP ($e)" else if (e.isNotEmpty()) "$e ARCHIVE" else "ARCHIVE"
        else -> if (e.isNotEmpty()) "$e FILE" else "FILE"
    }
}

@Composable
fun DownloaderPage(activity: BaseActivity) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()

    // Top 3 header tabs: 0 = Download, 1 = Supported, 2 = Download Status
    var subTab by remember { mutableIntStateOf(0) }

    // Download tab state
    var urlInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Analyzed link result (media_type + all qualities/files, 0 MB server disk!)
    var extractedTitle by remember { mutableStateOf("") }
    var extractedSite by remember { mutableStateOf("") }
    var extractedMediaType by remember { mutableStateOf("video") }
    var extractedExt by remember { mutableStateOf("mp4") }
    var extractedStreams by remember { mutableStateOf<List<DlQuality>>(emptyList()) }
    var extractedAudioUrl by remember { mutableStateOf("") }

    // Private in-app downloads (persisted across app restarts, never saved straight to Gallery!)
    var tasks by remember { mutableStateOf(PrivateDownloads.snapshot(ctx)) }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }
    var exportingId by remember { mutableStateOf<String?>(null) }

    // Supported sites filter
    var siteQuery by remember { mutableStateOf("") }
    var siteCategory by remember { mutableStateOf("All") }

    DisposableEffect(Unit) {
        val listener: () -> Unit = { tasks = PrivateDownloads.snapshot(ctx) }
        PrivateDownloads.addListener(listener)
        tasks = PrivateDownloads.snapshot(ctx)
        onDispose { PrivateDownloads.removeListener(listener) }
    }

    LaunchedEffect(subTab) {
        while (true) {
            nowSec = System.currentTimeMillis() / 1000L
            delay(1000)
        }
    }

    /** Detect file/document type & extract all streams/files (on-device YouTubeExtractor first for YouTube, else zero-storage backend). */
    fun analyzeUrl(rawUrl: String) {
        busy = true
        busyLabel = "Checking link & detecting file type..."
        errorMsg = null
        extractedStreams = emptyList()

        activity.runJob(
            Api.Job<JsonObject> {
                val ytId = MediaLinks.youtubeId(rawUrl)
                if (ytId != null) {
                    val local = YouTubeExtractor.extract(ytId)
                    if (local != null && local.streams != null && local.streams.isNotEmpty()) {
                        val exp = (System.currentTimeMillis() / 1000L) + 3600L
                        val obj = JsonObject()
                        obj.addProperty("title", local.title.ifEmpty { "YouTube Video" })
                        obj.addProperty("site", "YouTube (Original)")
                        obj.addProperty("media_type", "video")
                        obj.addProperty("file_ext", "mp4")
                        if (!local.audioUrl.isNullOrEmpty()) obj.addProperty("audio_url", local.audioUrl)
                        val arr = JsonArray()
                        for (s in local.streams) {
                            val item = JsonObject()
                            item.addProperty("format_id", s.key)
                            item.addProperty("label", s.label.ifEmpty { "HD" })
                            item.addProperty("ext", s.ext.ifEmpty { "mp4" })
                            item.addProperty("size", s.size)
                            item.addProperty("kind", s.kind)
                            item.addProperty("direct_url", s.url)
                            item.addProperty("stream_url", s.url)
                            item.addProperty("download_url", s.url)
                            item.addProperty("expires_at", exp)
                            arr.add(item)
                        }
                        obj.add("qualities", arr)
                        return@Job obj
                    }
                }
                Api.dlExtract(rawUrl)
            },
            object : Api.Callback<JsonObject> {
                override fun onSuccess(d: JsonObject) {
                    busy = false
                    val title = Models.str(d, "title").ifEmpty { "File" }
                    val site = Models.str(d, "site").ifEmpty { "Web" }
                    val list = parseQualities(
                        if (d.has("qualities") && d.get("qualities").isJsonArray) d.getAsJsonArray("qualities") else null
                    ).filter { it.playableUrl().isNotEmpty() }
                    if (list.isEmpty()) {
                        errorMsg = "No downloadable file or playable stream found for this link."
                    } else {
                        val ext = Models.str(d, "file_ext").ifEmpty { list[0].ext }
                        val mType = inferMediaType(Models.str(d, "media_type"), ext)
                        extractedTitle = title
                        extractedSite = site
                        extractedExt = ext
                        extractedMediaType = mType
                        extractedAudioUrl = Models.str(d, "audio_url")
                        extractedStreams = list
                    }
                }
                override fun onError(e: Api.ApiException) {
                    busy = false
                    errorMsg = e.message ?: "Could not analyze link."
                }
            },
        )
    }

    fun startPrivateDownload(q: DlQuality, title: String, site: String, mediaType: String, openStatus: Boolean) {
        val exp = if (q.expiresAt > 0L) q.expiresAt else (System.currentTimeMillis() / 1000L) + 3600L
        PrivateDownloads.startDownload(
            ctx = ctx,
            title = title,
            site = site,
            quality = q.label,
            ext = q.ext,
            directUrl = q.directUrl,
            streamUrl = q.streamUrl,
            downloadUrl = q.downloadUrl,
            expiresAtSec = exp,
            mediaType = mediaType,
        )
        if (openStatus) subTab = 2
        Toast.makeText(ctx, "Downloading privately inside app...", Toast.LENGTH_SHORT).show()
    }

    fun validatedUrlOrToast(): String? {
        val raw = urlInput.trim()
        val match = Regex("https?://[^\\s<>\"'\\]\\)）}]+", RegexOption.IGNORE_CASE).find(raw)
        val clean = match?.value?.trimEnd('.', ',', ';', ':', '!', '?', '，', '。', '；', '：', '！', '？') ?: raw
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            Toast.makeText(ctx, "Please paste a valid http/https link first.", Toast.LENGTH_SHORT).show()
            return null
        }
        if (clean != raw) urlInput = clean
        return clean
    }

    fun playExtractedDirectly() {
        if (extractedStreams.isEmpty()) return
        val first = extractedStreams[0]
        openInAppPlayer(
            ctx = ctx,
            streamUrl = first.playableUrl(),
            title = extractedTitle,
            subtitle = extractedSite,
            qualities = extractedStreams,
            audioUrl = extractedAudioUrl,
        )
    }

    fun downloadExtractedSmart() {
        if (extractedStreams.isEmpty()) return
        if (extractedStreams.size == 1 || (extractedMediaType != "video" && extractedMediaType != "audio")) {
            startPrivateDownload(extractedStreams[0], extractedTitle, extractedSite, extractedMediaType, openStatus = true)
            return
        }
        val names = extractedStreams.map { it.label }.toTypedArray()
        val subs = extractedStreams.map { q ->
            val sz = if (q.size.isNotEmpty()) "${q.size} • " else ""
            val fmt = if (q.ext.equals("m3u8", true)) "HLS -> Video" else q.ext.uppercase()
            "${sz}${fmt} • Private in-app download"
        }.toTypedArray()
        GlassDialog.menu(activity, "Choose Quality to Download", names, subs, 0) { idx ->
            startPrivateDownload(extractedStreams[idx], extractedTitle, extractedSite, extractedMediaType, openStatus = true)
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Header + 3-Segment Top Bar (Download | Supported | Download Status)
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 8.dp)) {
            Text(
                "Downloader",
                color = cs.onSurface,
                fontSize = 30.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = DisplayFont,
                letterSpacing = (-0.8).sp,
            )
            Spacer(Modifier.height(10.dp))
            val activeCount = tasks.count { it.status == "downloading" }
            val savedCount = tasks.count { it.status == "completed" }
            val tabs = listOf(
                "Download",
                "Supported",
                when {
                    activeCount > 0 -> "Status ($activeCount)"
                    savedCount > 0 -> "Status ($savedCount)"
                    else -> "Status"
                },
            )
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    tabs.forEachIndexed { idx, label ->
                        val selected = subTab == idx
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) cs.primary else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { subTab = idx },
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                            ) {
                                Text(
                                    label,
                                    color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        when (subTab) {
            0 -> {
                // ---------------- 1. DOWNLOAD TAB ----------------
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 130.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = cs.surfaceContainerLow,
                            modifier = Modifier.fillMaxWidth().outlined(RoundedCornerShape(22.dp)),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Text(
                                    "Paste Any Video, Audio or File Link",
                                    color = cs.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "Videos, PDFs, APKs, ZIPs, Images & Audio • 0 MB server storage",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = {
                                        urlInput = it
                                        if (extractedStreams.isNotEmpty()) extractedStreams = emptyList()
                                    },
                                    placeholder = { Text("Paste link (YouTube, TeraBox, Drive, PDF, APK...)", fontSize = 13.sp) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            val clip = cm?.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim()
                                            if (!clip.isNullOrEmpty()) {
                                                urlInput = clip
                                                extractedStreams = emptyList()
                                            } else {
                                                Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Paste Link", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    if (urlInput.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                urlInput = ""
                                                errorMsg = null
                                                extractedStreams = emptyList()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                        ) {
                                            Text("Clear", fontSize = 12.5.sp)
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Button(
                                    onClick = {
                                        val clean = validatedUrlOrToast() ?: return@Button
                                        analyzeUrl(clean)
                                    },
                                    enabled = !busy,
                                    shape = RoundedCornerShape(13.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = cs.primary,
                                        contentColor = cs.onPrimary,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        if (busy) "Checking Link..." else "Check Link",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                    }

                    if (busy) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cs.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    Modifier.padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.5.dp)
                                    Spacer(Modifier.width(12.dp))
                                    Text(busyLabel, color = cs.onSurface, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    if (errorMsg != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cs.errorContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    errorMsg ?: "",
                                    color = cs.onErrorContainer,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(14.dp),
                                )
                            }
                        }
                    }

                    if (extractedStreams.isNotEmpty()) {
                        item {
                            val isVideo = extractedMediaType == "video"
                            val isAudio = extractedMediaType == "audio"
                            val firstItem = extractedStreams[0]
                            val badge = mediaTypeBadge(extractedMediaType, extractedExt)
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cs.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().outlined(RoundedCornerShape(22.dp)),
                            ) {
                                Column(Modifier.padding(16.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = RoundedCornerShape(10.dp), color = cs.primaryContainer) {
                                            Text(
                                                badge,
                                                color = cs.onPrimaryContainer,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            buildString {
                                                append(extractedSite)
                                                if (firstItem.size.isNotEmpty()) append(" • ${firstItem.size}")
                                                if (isVideo && extractedStreams.size > 1) append(" • ${extractedStreams.size} qualities")
                                            },
                                            color = cs.onSurfaceVariant,
                                            fontSize = 12.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        extractedTitle,
                                        color = cs.onSurface,
                                        fontSize = 15.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (isVideo && extractedStreams.size > 1) {
                                        Text(
                                            "Plays instantly — change quality & copy Stream URL inside the player.",
                                            color = cs.onSurfaceVariant,
                                            fontSize = 11.5.sp,
                                            modifier = Modifier.padding(top = 4.dp),
                                        )
                                    }
                                    Spacer(Modifier.height(14.dp))
                                    if (isVideo || isAudio) {
                                        Row(
                                            Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Button(
                                                onClick = { playExtractedDirectly() },
                                                shape = RoundedCornerShape(13.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = cs.primary,
                                                    contentColor = cs.onPrimary,
                                                ),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(
                                                    if (isAudio) "Play Audio" else "Play Video",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                            Button(
                                                onClick = { downloadExtractedSmart() },
                                                shape = RoundedCornerShape(13.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = cs.secondaryContainer,
                                                    contentColor = cs.onSecondaryContainer,
                                                ),
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 11.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text(
                                                    "Download",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                    } else {
                                        val dlBtnText = buildString {
                                            append("Download ")
                                            val eUp = extractedExt.uppercase()
                                            if (eUp.isNotEmpty() && eUp != "BIN") append("$eUp ")
                                            append("File")
                                            if (firstItem.size.isNotEmpty()) append(" (${firstItem.size})")
                                        }
                                        Button(
                                            onClick = { downloadExtractedSmart() },
                                            shape = RoundedCornerShape(13.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = cs.primary,
                                                contentColor = cs.onPrimary,
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 11.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text(dlBtnText, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                // ---------------- 2. SUPPORTED WEBSITES & APPS TAB ----------------
                val cats = listOf("All", "Video", "Social", "Audio", "TV & News", "Education", "Files")
                val filtered = SUPPORTED_SITES.filter { s ->
                    (siteCategory == "All" || s.category == siteCategory) &&
                        (siteQuery.isBlank() || s.name.contains(siteQuery, true) || s.domain.contains(siteQuery, true))
                }
                val rows = filtered.chunked(2)

                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 130.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        OutlinedTextField(
                            value = siteQuery,
                            onValueChange = { siteQuery = it },
                            placeholder = { Text("Search ${SUPPORTED_SITES.size} supported sites...", fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    item {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            cats.forEach { cat ->
                                val sel = siteCategory == cat
                                Surface(
                                    shape = RoundedCornerShape(99.dp),
                                    color = if (sel) cs.primary else cs.surfaceContainerHigh,
                                    modifier = Modifier.clip(RoundedCornerShape(99.dp)).clickable { siteCategory = cat },
                                ) {
                                    Text(
                                        cat,
                                        color = if (sel) cs.onPrimary else cs.onSurfaceVariant,
                                        fontSize = 12.sp,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    )
                                }
                            }
                        }
                    }
                    items(rows) { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { site ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = cs.surfaceContainerLow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .outlined(RoundedCornerShape(18.dp))
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            subTab = 0
                                            Toast.makeText(ctx, "Paste a ${site.name} link to download!", Toast.LENGTH_SHORT).show()
                                        },
                                ) {
                                    Row(
                                        Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        SiteVectorLogo(site)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                site.name,
                                                color = cs.onSurface,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                site.domain,
                                                color = cs.onSurfaceVariant,
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = cs.primaryContainer,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        ) {
                            Column(Modifier.padding(14.dp)) {
                                Text(
                                    "+ 1,000+ More Websites Supported",
                                    color = cs.onPrimaryContainer,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "Powered by yt-dlp original stream extractor (0 MB backend storage).",
                                    color = cs.onPrimaryContainer.copy(alpha = 0.85f),
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }
                }
            }

            else -> {
                // ---------------- 3. DOWNLOAD STATUS & PRIVATE VAULT TAB ----------------
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 130.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (tasks.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = cs.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().outlined(RoundedCornerShape(22.dp)),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    MIcon(R.drawable.m_download, cs.onSurfaceVariant, 34.dp)
                                    Spacer(Modifier.height(10.dp))
                                    Text(
                                        "No downloads yet",
                                        color = cs.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "Downloaded videos are saved privately inside the app first. Use 'Save to Gallery' anytime to export them.",
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        items(tasks, key = { it.id }) { task ->
                            val rem = (task.expiresAtSec - nowSec).coerceAtLeast(0L)
                            val isDone = task.status == "completed"
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = cs.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().outlined(RoundedCornerShape(20.dp)),
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                task.title,
                                                color = cs.onSurface,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val statusBadge = when (task.status) {
                                                "completed" -> "DOWNLOADED (PRIVATE)" +
                                                    if (task.totalBytes > 0L) " • ${formatBytes(task.totalBytes)}" else ""
                                                "downloading" -> "DOWNLOADING" +
                                                    if (task.expiresAtSec > 0L) " • Stream ${formatExpiry(rem)}" else ""
                                                else -> task.status.uppercase()
                                            }
                                            Text(
                                                "${task.quality} • $statusBadge",
                                                color = if (isDone) cs.primary else cs.onSurfaceVariant,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(top = 2.dp),
                                            )
                                        }
                                        TextButton(
                                            onClick = { PrivateDownloads.cancelOrDelete(ctx, task.id) },
                                        ) {
                                            Text(if (task.status == "downloading") "Cancel" else "Delete", fontSize = 12.sp)
                                        }
                                    }

                                    if (task.status == "downloading") {
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(
                                            progress = { (task.percent.coerceIn(0, 100)) / 100f },
                                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            buildString {
                                                append("${task.percent}%")
                                                if (task.downloadedBytes > 0L) append(" • ${formatBytes(task.downloadedBytes)}")
                                                if (task.totalBytes > 0L) append(" / ${formatBytes(task.totalBytes)}")
                                                if (task.detail.isNotEmpty()) append(" • ${task.detail}")
                                            },
                                            color = cs.onSurfaceVariant,
                                            fontSize = 11.5.sp,
                                        )
                                    }

                                    if (task.status == "failed" && task.error.isNotEmpty()) {
                                        Text(
                                            task.error,
                                            color = cs.error,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(top = 6.dp),
                                        )
                                    }

                                    Spacer(Modifier.height(10.dp))
                                    val playable = task.isPlayable()
                                    val exportText = PrivateDownloads.exportLabel(task)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (playable) {
                                            Button(
                                                onClick = {
                                                    val localUri = task.localUriString()
                                                    val playUrl = if (isDone && localUri.isNotEmpty()) {
                                                        localUri
                                                    } else {
                                                        task.streamUrl.ifEmpty { task.directUrl }
                                                    }
                                                    openInAppPlayer(
                                                        ctx,
                                                        playUrl,
                                                        task.title,
                                                        if (isDone) "Offline Private • ${task.quality}" else "${task.quality} • ${task.site}",
                                                    )
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1.1f),
                                            ) {
                                                Text(
                                                    if (task.resolvedType() == "audio") "Play Audio" else "Play Video",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                )
                                            }
                                        }
                                        if (isDone) {
                                            OutlinedButton(
                                                enabled = exportingId != task.id,
                                                onClick = {
                                                    exportingId = task.id
                                                    scope.launch {
                                                        val res = withContext(Dispatchers.IO) {
                                                            PrivateDownloads.exportToGallery(ctx, task)
                                                        }
                                                        exportingId = null
                                                        res.onSuccess { path ->
                                                            Toast.makeText(ctx, "Saved: $path", Toast.LENGTH_LONG).show()
                                                        }.onFailure { err ->
                                                            Toast.makeText(ctx, "Save failed: ${err.message}", Toast.LENGTH_SHORT).show()
                                                        }
                                                    }
                                                },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1.2f),
                                            ) {
                                                Text(
                                                    if (exportingId == task.id) "Saving..." else exportText,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                )
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = { copyToClipboard(ctx, "File URL", task.directUrl.ifEmpty { task.streamUrl }) },
                                                shape = RoundedCornerShape(12.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                Text("Copy URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                    }
                                    if (isDone && task.directUrl.isNotEmpty()) {
                                        Spacer(Modifier.height(6.dp))
                                        OutlinedButton(
                                            onClick = { copyToClipboard(ctx, "Original Stream URL", task.directUrl) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Text("Copy Original Stream URL", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Crisp custom-drawn vector brand icon for each supported website/app (zero external image downloads). */
@Composable
private fun SiteVectorLogo(site: SupportedSite) {
    val bg = Brush.linearGradient(listOf(Color(site.bgColor), Color(site.bgColor2)))
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(bg),
    ) {
        when (site.key) {
            "youtube", "rumble", "streamable", "direct_video" -> {
                Canvas(Modifier.size(18.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.22f, size.height * 0.14f)
                        lineTo(size.width * 0.88f, size.height * 0.50f)
                        lineTo(size.width * 0.22f, size.height * 0.86f)
                        close()
                    }
                    drawPath(p, Color.White)
                }
            }
            "ytmusic" -> {
                Canvas(Modifier.size(22.dp)) {
                    drawCircle(Color.White, radius = size.minDimension * 0.44f, style = Stroke(width = 2.2f))
                    val p = Path().apply {
                        moveTo(size.width * 0.40f, size.height * 0.30f)
                        lineTo(size.width * 0.72f, size.height * 0.50f)
                        lineTo(size.width * 0.40f, size.height * 0.70f)
                        close()
                    }
                    drawPath(p, Color.White)
                }
            }
            "instagram" -> {
                Canvas(Modifier.size(20.dp)) {
                    drawRoundRect(
                        Color.White,
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                    drawCircle(Color.White, radius = size.minDimension * 0.22f, style = Stroke(width = 1.8.dp.toPx()))
                    drawCircle(Color.White, radius = 1.5.dp.toPx(), center = Offset(size.width * 0.76f, size.height * 0.24f))
                }
            }
            "soundcloud" -> {
                Canvas(Modifier.size(22.dp)) {
                    val ys = listOf(0.55f, 0.35f, 0.22f, 0.40f, 0.28f)
                    ys.forEachIndexed { i, top ->
                        val x = size.width * (0.14f + i * 0.18f)
                        drawLine(
                            Color.White,
                            start = Offset(x, size.height * top),
                            end = Offset(x, size.height * 0.80f),
                            strokeWidth = 2.4.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }
            }
            "telegram" -> {
                Canvas(Modifier.size(20.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.10f, size.height * 0.48f)
                        lineTo(size.width * 0.90f, size.height * 0.14f)
                        lineTo(size.width * 0.72f, size.height * 0.86f)
                        lineTo(size.width * 0.46f, size.height * 0.62f)
                        close()
                    }
                    drawPath(p, Color.White)
                }
            }
            "googledrive", "gdrive" -> {
                Canvas(Modifier.size(20.dp)) {
                    val p = Path().apply {
                        moveTo(size.width * 0.50f, size.height * 0.14f)
                        lineTo(size.width * 0.88f, size.height * 0.82f)
                        lineTo(size.width * 0.12f, size.height * 0.82f)
                        close()
                    }
                    drawPath(p, Color.White, style = Stroke(width = 2.2.dp.toPx()))
                }
            }
            else -> {
                val fg = if (site.key == "snapchat" || site.key == "kick") Color(0xFF111111) else Color.White
                Text(
                    site.badgeText.ifEmpty { site.name.take(2).uppercase() },
                    color = fg,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = DisplayFont,
                )
            }
        }
    }
}
