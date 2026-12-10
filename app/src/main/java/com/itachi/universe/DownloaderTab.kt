package com.itachi.universe

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    /** URL best suited for ExoPlayer (prefers direct original URL, falls back to 1h stream pass-through). */
    fun playableUrl(): String = directUrl.ifEmpty { streamUrl }

    /** URL best suited for Android DownloadManager (uses 1h pass-through when headers are needed, else direct). */
    fun saveUrl(): String = downloadUrl.ifEmpty { directUrl }.ifEmpty { streamUrl }
}

private data class LocalDlTask(
    val dmId: Long,
    val title: String,
    val site: String,
    val quality: String,
    val ext: String,
    val directUrl: String,
    val streamUrl: String,
    val localUri: String = "",
    val status: String = "downloading", // downloading, paused, completed, failed
    val percent: Int = 0,
    val downloadedStr: String = "",
    val totalStr: String = "",
    val expiresAtSec: Long = 0L,
    val error: String = "",
)

private data class SupportedSite(
    val key: String,
    val name: String,
    val category: String,
    val domain: String,
    val bgColor: Long,
    val bgColor2: Long = bgColor,
    val badgeText: String = "",
)

private val SUPPORTED_SITES = listOf(
    SupportedSite("youtube", "YouTube", "Video", "youtube.com / youtu.be", 0xFFFF0000),
    SupportedSite("ytmusic", "YouTube Music", "Audio", "music.youtube.com", 0xFFE50914),
    SupportedSite("instagram", "Instagram", "Social", "Reels, Posts & Stories", 0xFFE1306C, 0xFFF77737),
    SupportedSite("facebook", "Facebook", "Social", "Videos & Reels", 0xFF1877F2, badgeText = "f"),
    SupportedSite("twitter", "X (Twitter)", "Social", "x.com / twitter.com", 0xFF14171A, badgeText = "X"),
    SupportedSite("tiktok", "TikTok", "Social", "tiktok.com", 0xFF111111, badgeText = "TT"),
    SupportedSite("reddit", "Reddit", "Social", "reddit.com / v.redd.it", 0xFFFF4500, badgeText = "r/"),
    SupportedSite("vimeo", "Vimeo", "Video", "vimeo.com", 0xFF1AB7EA, badgeText = "v"),
    SupportedSite("dailymotion", "Dailymotion", "Video", "dailymotion.com", 0xFF0066DC, badgeText = "dm"),
    SupportedSite("twitch", "Twitch", "Video", "VODs & Clips", 0xFF9146FF, badgeText = "Tw"),
    SupportedSite("soundcloud", "SoundCloud", "Audio", "Tracks & Playlists", 0xFFFF5500),
    SupportedSite("pinterest", "Pinterest", "Social", "Video Pins", 0xFFE60023, badgeText = "P"),
    SupportedSite("linkedin", "LinkedIn", "Social", "Feed Videos", 0xFF0A66C2, badgeText = "in"),
    SupportedSite("snapchat", "Snapchat", "Social", "Spotlight Videos", 0xFFFFCC00, badgeText = "S"),
    SupportedSite("threads", "Threads", "Social", "threads.net", 0xFF1A1A1A, badgeText = "@"),
    SupportedSite("rumble", "Rumble", "Video", "rumble.com", 0xFF85C742),
    SupportedSite("bilibili", "Bilibili", "Video", "bilibili.com", 0xFF00A1D6, badgeText = "B"),
    SupportedSite("vk", "VK Video", "Social", "vk.com / vkvideo.ru", 0xFF0077FF, badgeText = "VK"),
    SupportedSite("kick", "Kick", "Video", "kick.com VODs & Clips", 0xFF53FC18, badgeText = "K"),
    SupportedSite("telegram", "Telegram", "Social", "Public t.me Videos", 0xFF26A5E4),
    SupportedSite("gdrive", "Google Drive", "Files", "Public Drive Links", 0xFF1FA463, 0xFF4285F4),
    SupportedSite("streamable", "Streamable", "Video", "streamable.com", 0xFF0F90FA),
    SupportedSite("bandcamp", "Bandcamp", "Audio", "bandcamp.com", 0xFF1DA0C3, badgeText = "bc"),
    SupportedSite("mixcloud", "Mixcloud", "Audio", "mixcloud.com", 0xFF5000FF, badgeText = "MX"),
    SupportedSite("loom", "Loom", "Video", "loom.com", 0xFF625DF5, badgeText = "Lm"),
    SupportedSite("wistia", "Wistia", "Video", "wistia.com", 0xFF54BBFF, badgeText = "W"),
    SupportedSite("direct_video", "Direct Video", "Files", "MP4, MKV, WEBM, M3U8", 0xFF2E7D32),
    SupportedSite("direct_file", "Direct Files", "Files", "MP3, PDF, APK, ZIP", 0xFF6D4C41, badgeText = "DL"),
)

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

private fun openInAppPlayer(ctx: Context, streamUrl: String, title: String, subtitle: String) {
    val i = Intent(ctx, PlayerActivity::class.java)
    i.putExtra("id", -1)
    i.putExtra("direct_url", streamUrl)
    i.putExtra("title", title.ifEmpty { "Stream Video" })
    i.putExtra("subtitle", subtitle)
    ctx.startActivity(i)
}

private fun enqueuePhoneDownload(ctx: Context, url: String, title: String, ext: String): Long {
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
        ?: throw IllegalStateException("Download manager unavailable")
    val safe = title.replace(Regex("[^a-zA-Z0-9._\\- ]+"), "_").take(70).ifEmpty { "itachi_video" }
    val cleanExt = ext.ifEmpty { "mp4" }
    val fileName = if (safe.endsWith(".$cleanExt", ignoreCase = true)) safe else "$safe.$cleanExt"
    val req = DownloadManager.Request(Uri.parse(url))
        .setTitle(title.ifEmpty { fileName })
        .setDescription("Downloading directly to phone (0 MB server storage)")
        .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
    return dm.enqueue(req)
}

private fun pollPhoneDownload(ctx: Context, task: LocalDlTask): LocalDlTask {
    if (task.dmId <= 0L) return task
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return task
    val q = DownloadManager.Query().setFilterById(task.dmId)
    dm.query(q)?.use { c ->
        if (!c.moveToFirst()) return task
        val st = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
        val dl = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
        val tot = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
        val uriCol = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
        val localUri = if (uriCol >= 0) c.getString(uriCol) ?: "" else ""
        val pct = if (tot > 0L) ((dl * 100L) / tot).toInt().coerceIn(0, 100) else task.percent
        val statusStr = when (st) {
            DownloadManager.STATUS_SUCCESSFUL -> "completed"
            DownloadManager.STATUS_FAILED -> "failed"
            DownloadManager.STATUS_PAUSED -> "paused"
            else -> "downloading"
        }
        return task.copy(
            status = statusStr,
            percent = if (statusStr == "completed") 100 else pct,
            downloadedStr = formatBytes(dl),
            totalStr = formatBytes(tot),
            localUri = localUri.ifEmpty { task.localUri },
            error = if (statusStr == "failed") "Download failed on device. Try Play or Copy URL." else "",
        )
    }
    return task
}

@Composable
fun DownloaderPage(activity: BaseActivity) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme

    // Top 3 header tabs: 0 = Download, 1 = Supported, 2 = Download Status
    var subTab by remember { mutableIntStateOf(0) }

    // Download tab state
    var urlInput by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Extracted original stream URLs (0 MB server disk!)
    var extractedTitle by remember { mutableStateOf("") }
    var extractedSite by remember { mutableStateOf("") }
    var extractedStreams by remember { mutableStateOf<List<DlQuality>>(emptyList()) }

    // On-device phone downloads tracked in Status tab
    val tasks = remember { mutableStateListOf<LocalDlTask>() }
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    // Supported sites filter
    var siteQuery by remember { mutableStateOf("") }
    var siteCategory by remember { mutableStateOf("All") }

    // Poll Android DownloadManager every 1.5s for live on-device progress (0 server calls!)
    LaunchedEffect(tasks.size, subTab) {
        while (true) {
            nowSec = System.currentTimeMillis() / 1000L
            for (i in tasks.indices) {
                val t = tasks[i]
                if (t.status == "downloading" || t.status == "paused") {
                    val updated = withContext(Dispatchers.IO) {
                        try { pollPhoneDownload(ctx, t) } catch (_: Exception) { t }
                    }
                    if (updated != t && i < tasks.size && tasks[i].dmId == t.dmId) {
                        tasks[i] = updated
                    }
                }
            }
            delay(1500)
        }
    }

    /** Extract original stream URLs (on-device YouTubeExtractor first for YouTube, else zero-storage backend yt-dlp). */
    fun extractAllQualities(rawUrl: String, onReady: (String, String, List<DlQuality>) -> Unit) {
        busy = true
        busyLabel = "Extracting original stream URLs..."
        errorMsg = null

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
                    val title = Models.str(d, "title").ifEmpty { "Video" }
                    val site = Models.str(d, "site").ifEmpty { "Web" }
                    val list = parseQualities(
                        if (d.has("qualities") && d.get("qualities").isJsonArray) d.getAsJsonArray("qualities") else null
                    ).filter { it.playableUrl().isNotEmpty() }
                    if (list.isEmpty()) {
                        errorMsg = "No playable original stream URL found for this link."
                    } else {
                        onReady(title, site, list)
                    }
                }
                override fun onError(e: Api.ApiException) {
                    busy = false
                    errorMsg = e.message ?: "Could not extract stream URL."
                }
            },
        )
    }

    fun startPhoneDownload(q: DlQuality, title: String, site: String, openStatus: Boolean) {
        try {
            val targetUrl = q.saveUrl()
            val dmId = enqueuePhoneDownload(ctx, targetUrl, title, q.ext)
            val exp = if (q.expiresAt > 0L) q.expiresAt else (System.currentTimeMillis() / 1000L) + 3600L
            tasks.add(
                0,
                LocalDlTask(
                    dmId = dmId,
                    title = title,
                    site = site,
                    quality = q.label,
                    ext = q.ext,
                    directUrl = q.directUrl.ifEmpty { q.streamUrl },
                    streamUrl = q.streamUrl.ifEmpty { q.directUrl },
                    status = "downloading",
                    percent = 0,
                    expiresAtSec = exp,
                ),
            )
            if (openStatus) subTab = 2
            Toast.makeText(ctx, "Downloading directly to phone Downloads!", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(ctx, "Download failed: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    fun runDownloadAndPlayFlow(rawUrl: String) {
        extractAllQualities(rawUrl) { title, site, quals ->
            if (quals.size == 1) {
                startPhoneDownload(quals[0], title, site, openStatus = true)
                return@extractAllQualities
            }
            val names = quals.map { it.label }.toTypedArray()
            val subs = quals.map { q ->
                val sz = if (q.size.isNotEmpty()) "${q.size} • " else ""
                "${sz}${q.ext.uppercase()} • Direct to phone (0 MB server)"
            }.toTypedArray()
            GlassDialog.menu(activity, "Choose Quality", names, subs, 0) { idx ->
                startPhoneDownload(quals[idx], title, site, openStatus = true)
            }
        }
    }

    fun runExtractStreamUrlFlow(rawUrl: String) {
        extractedStreams = emptyList()
        extractAllQualities(rawUrl) { title, site, quals ->
            extractedTitle = title
            extractedSite = site
            extractedStreams = quals
        }
    }

    fun onDownloadClicked() {
        val clean = urlInput.trim()
        if (!clean.startsWith("http://", ignoreCase = true) && !clean.startsWith("https://", ignoreCase = true)) {
            Toast.makeText(ctx, "Please paste a valid http/https video link first.", Toast.LENGTH_SHORT).show()
            return
        }
        GlassDialog.menu(
            activity,
            "Choose Action",
            arrayOf("Download & Play Video", "Extract Stream URL"),
            arrayOf(
                "Downloads straight to phone & plays in app (0 MB server storage)",
                "Extracts original direct stream URLs instantly to play or copy",
            ),
            0,
        ) { pick ->
            if (pick == 0) runDownloadAndPlayFlow(clean)
            else runExtractStreamUrlFlow(clean)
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
            val activeCount = tasks.count { it.status == "downloading" || it.status == "paused" }
            val tabs = listOf(
                "Download",
                "Supported",
                if (activeCount > 0) "Status ($activeCount)" else "Status",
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
                                    "Paste Video or Media Link",
                                    color = cs.onSurface,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "Free for everyone • Original URL extractor • 0 MB server storage",
                                    color = cs.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = urlInput,
                                    onValueChange = { urlInput = it },
                                    placeholder = { Text("https://youtube.com/... or TikTok, IG, X", fontSize = 13.sp) },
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
                                            } else {
                                                Toast.makeText(ctx, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Text("Paste", fontWeight = FontWeight.SemiBold)
                                    }
                                    if (urlInput.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                urlInput = ""
                                                errorMsg = null
                                                extractedStreams = emptyList()
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                        ) {
                                            Text("Clear")
                                        }
                                    }
                                    Button(
                                        onClick = { onDownloadClicked() },
                                        enabled = !busy,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = cs.primary,
                                            contentColor = cs.onPrimary,
                                        ),
                                        modifier = Modifier.weight(1.4f),
                                    ) {
                                        MIcon(R.drawable.m_download, cs.onPrimary, 17.dp)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Download", fontWeight = FontWeight.Bold)
                                    }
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
                            SectionTitle("Original Stream URLs • $extractedSite")
                            Text(
                                extractedTitle,
                                color = cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        items(extractedStreams) { q ->
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = cs.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().outlined(RoundedCornerShape(18.dp)),
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Surface(shape = RoundedCornerShape(10.dp), color = cs.primaryContainer) {
                                            Text(
                                                q.label,
                                                color = cs.onPrimaryContainer,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            buildString {
                                                append(q.ext.uppercase())
                                                if (q.size.isNotEmpty()) append(" • ${q.size}")
                                            },
                                            color = cs.onSurfaceVariant,
                                            fontSize = 12.sp,
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { openInAppPlayer(ctx, q.playableUrl(), extractedTitle, "${q.label} • $extractedSite") },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Play", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { copyToClipboard(ctx, "Original Stream URL", q.directUrl.ifEmpty { q.streamUrl }) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Copy URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                        OutlinedButton(
                                            onClick = { startPhoneDownload(q, extractedTitle, extractedSite, openStatus = true) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                val cats = listOf("All", "Video", "Social", "Audio", "Files")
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
                            placeholder = { Text("Search 1,000+ supported sites...", fontSize = 13.sp) },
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
                // ---------------- 3. DOWNLOAD STATUS TAB (ON-DEVICE) ----------------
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
                                        "No active downloads yet",
                                        color = cs.onSurface,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        "Paste a link in the Download tab and choose 'Download & Play Video'. Videos download straight to your phone with 0 MB server storage.",
                                        color = cs.onSurfaceVariant,
                                        fontSize = 12.5.sp,
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                }
                            }
                        }
                    } else {
                        items(tasks, key = { it.dmId }) { task ->
                            val rem = (task.expiresAtSec - nowSec).coerceAtLeast(0L)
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
                                            Text(
                                                "${task.quality} • ${task.status.uppercase()}" +
                                                    if (task.expiresAtSec > 0L && task.status != "completed") " • Stream ${formatExpiry(rem)}" else "",
                                                color = if (task.status == "completed") cs.primary else cs.onSurfaceVariant,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier.padding(top = 2.dp),
                                            )
                                        }
                                        TextButton(
                                            onClick = {
                                                val id = task.dmId
                                                tasks.removeAll { it.dmId == id }
                                                try {
                                                    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                                                    if (task.status != "completed") dm?.remove(id)
                                                } catch (_: Exception) {}
                                            },
                                        ) {
                                            Text(if (task.status == "downloading") "Cancel" else "Remove", fontSize = 12.sp)
                                        }
                                    }

                                    if (task.status == "downloading" || task.status == "paused") {
                                        Spacer(Modifier.height(8.dp))
                                        LinearProgressIndicator(
                                            progress = { (task.percent.coerceIn(0, 100)) / 100f },
                                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                        )
                                        Spacer(Modifier.height(5.dp))
                                        Text(
                                            buildString {
                                                append("${task.percent}%")
                                                if (task.downloadedStr.isNotEmpty()) append(" • ${task.downloadedStr}")
                                                if (task.totalStr.isNotEmpty()) append(" / ${task.totalStr}")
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
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                val playUrl = if (task.status == "completed" && task.localUri.isNotEmpty()) {
                                                    task.localUri
                                                } else {
                                                    task.directUrl.ifEmpty { task.streamUrl }
                                                }
                                                openInAppPlayer(ctx, playUrl, task.title, "${task.quality} • ${task.site}")
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1.2f),
                                        ) {
                                            Text("Play Video", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { copyToClipboard(ctx, "Original Stream URL", task.directUrl.ifEmpty { task.streamUrl }) },
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text("Copy URL", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
            "gdrive" -> {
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
