package com.itachi.universe

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Private in-app video vault for the Downloader tab (mirrors Downloads.java's private vault).
 * - Saves videos strictly inside app-private storage (`filesDir/dl_vault`, hidden from Gallery via `.nomedia`).
 * - Persists downloaded items across app restarts (`dl_vault/index.json`) so they stay in Status tab.
 * - Downloads directly over HTTP (never flaky Android DownloadManager — fixes TikTok!) AND automatically
 *   downloads & merges HLS (.m3u8) segments into a real playable offline video (fixes Pinterest/xHamster!).
 * - Exports to the phone's Gallery ONLY when the user explicitly taps "Save to Gallery".
 */
object PrivateDownloads {
    data class Item(
        val id: String,
        val title: String,
        val site: String,
        val quality: String,
        val ext: String,
        val directUrl: String,
        val streamUrl: String,
        val filePath: String = "",
        val status: String = "downloading", // downloading, completed, failed, cancelled
        val percent: Int = 0,
        val downloadedBytes: Long = 0L,
        val totalBytes: Long = 0L,
        val detail: String = "",
        val expiresAtSec: Long = 0L,
        val error: String = "",
        val createdAtMs: Long = System.currentTimeMillis(),
    ) {
        fun localFile(): File? = if (filePath.isNotEmpty()) File(filePath) else null
        fun localUriString(): String {
            val f = localFile()
            return if (f != null && f.exists() && f.length() > 0L) Uri.fromFile(f).toString() else ""
        }
    }

    private val gson = Gson()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val pool = Executors.newFixedThreadPool(2)
    private val lock = Any()
    private val itemsList = ArrayList<Item>()
    private val cancelFlags = ConcurrentHashMap<String, AtomicBoolean>()
    private val listeners = ConcurrentHashMap.newKeySet<() -> Unit>()
    private var loaded = false

    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private fun vaultDir(ctx: Context): File {
        val d = File(ctx.applicationContext.filesDir, "dl_vault")
        if (!d.exists()) d.mkdirs()
        val nm = File(d, ".nomedia")
        if (!nm.exists()) {
            try { nm.createNewFile() } catch (_: Exception) {}
        }
        return d
    }

    private fun indexFile(ctx: Context): File = File(vaultDir(ctx), "index.json")

    fun ensureLoaded(ctx: Context) {
        synchronized(lock) {
            if (loaded) return
            loaded = true
            val f = indexFile(ctx)
            if (f.exists()) {
                try {
                    val text = f.readText(Charsets.UTF_8)
                    val type = object : TypeToken<List<Item>>() {}.type
                    val parsed: List<Item>? = gson.fromJson(text, type)
                    if (parsed != null) {
                        itemsList.clear()
                        for (it in parsed) {
                            // If app was killed mid-download, mark interrupted download as failed
                            val fixed = if (it.status == "downloading") {
                                it.copy(status = "failed", error = "Interrupted when app closed.")
                            } else if (it.status == "completed" && it.localUriString().isEmpty()) {
                                continue
                            } else {
                                it
                            }
                            itemsList.add(fixed)
                        }
                    }
                } catch (_: Exception) {}
            }
        }
    }

    private fun saveIndexLocked(ctx: Context) {
        try {
            val f = indexFile(ctx)
            val tmp = File(f.parentFile, "index.json.tmp")
            tmp.writeText(gson.toJson(itemsList), Charsets.UTF_8)
            tmp.renameTo(f)
        } catch (_: Exception) {}
    }

    private fun notifyListeners() {
        mainHandler.post {
            for (l in listeners) {
                try { l() } catch (_: Exception) {}
            }
        }
    }

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }

    fun snapshot(ctx: Context): List<Item> {
        ensureLoaded(ctx)
        synchronized(lock) { return ArrayList(itemsList) }
    }

    private fun updateItem(ctx: Context, id: String, persist: Boolean, transform: (Item) -> Item) {
        synchronized(lock) {
            val idx = itemsList.indexOfFirst { it.id == id }
            if (idx >= 0) {
                itemsList[idx] = transform(itemsList[idx])
                if (persist) saveIndexLocked(ctx)
            }
        }
        notifyListeners()
    }

    fun cancelOrDelete(ctx: Context, id: String) {
        ensureLoaded(ctx)
        cancelFlags[id]?.set(true)
        var fileToDel: File? = null
        synchronized(lock) {
            val idx = itemsList.indexOfFirst { it.id == id }
            if (idx >= 0) {
                val it = itemsList.removeAt(idx)
                fileToDel = it.localFile()
                saveIndexLocked(ctx)
            }
        }
        try { fileToDel?.delete() } catch (_: Exception) {}
        notifyListeners()
    }

    fun startDownload(
        ctx: Context,
        title: String,
        site: String,
        quality: String,
        ext: String,
        directUrl: String,
        streamUrl: String,
        downloadUrl: String,
        expiresAtSec: Long,
    ): String {
        val appCtx = ctx.applicationContext
        ensureLoaded(appCtx)
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val cleanExt = when {
            ext.equals("m3u8", ignoreCase = true) -> "ts"
            ext.equals("mp3", ignoreCase = true) || ext.equals("m4a", ignoreCase = true) -> ext.lowercase()
            else -> "mp4"
        }
        val outFile = File(vaultDir(appCtx), "vid_${id}.$cleanExt")
        val item = Item(
            id = id,
            title = title.ifEmpty { "Video" },
            site = site.ifEmpty { "Web" },
            quality = quality.ifEmpty { "Best" },
            ext = cleanExt,
            directUrl = directUrl.ifEmpty { streamUrl },
            streamUrl = streamUrl.ifEmpty { directUrl },
            filePath = outFile.absolutePath,
            status = "downloading",
            percent = 0,
            expiresAtSec = expiresAtSec,
        )
        val cancel = AtomicBoolean(false)
        cancelFlags[id] = cancel
        synchronized(lock) {
            itemsList.add(0, item)
            saveIndexLocked(appCtx)
        }
        notifyListeners()

        // Prefer backend zero-storage pass-through URL (handles TikTok/Pinterest headers + proxy!),
        // fall back to directUrl if downloadUrl is empty (e.g. on-device YouTube).
        val primaryUrl = downloadUrl.ifEmpty { streamUrl }.ifEmpty { directUrl }
        val fallbackUrl = if (directUrl.isNotEmpty() && directUrl != primaryUrl) directUrl else ""
        val isHlsHint = ext.equals("m3u8", ignoreCase = true) ||
            primaryUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true) ||
            directUrl.substringBefore('?').endsWith(".m3u8", ignoreCase = true)

        pool.execute {
            try {
                if (isHlsHint) {
                    downloadHlsToFile(appCtx, id, primaryUrl, outFile, cancel)
                } else {
                    try {
                        downloadHttpToFile(appCtx, id, primaryUrl, outFile, cancel)
                    } catch (firstErr: Exception) {
                        if (cancel.get()) throw firstErr
                        if (fallbackUrl.isNotEmpty()) {
                            downloadHttpToFile(appCtx, id, fallbackUrl, outFile, cancel)
                        } else {
                            throw firstErr
                        }
                    }
                }
                if (cancel.get()) {
                    try { outFile.delete() } catch (_: Exception) {}
                    return@execute
                }
                val finalSize = outFile.length()
                if (finalSize <= 0L) throw IllegalStateException("Empty file downloaded.")
                updateItem(appCtx, id, persist = true) {
                    it.copy(
                        status = "completed",
                        percent = 100,
                        downloadedBytes = finalSize,
                        totalBytes = finalSize,
                        detail = "Saved privately in app",
                        error = "",
                    )
                }
            } catch (e: Exception) {
                try { outFile.delete() } catch (_: Exception) {}
                if (!cancel.get()) {
                    val msg = (e.message ?: "Download failed").take(140)
                    updateItem(appCtx, id, persist = true) {
                        it.copy(status = "failed", error = msg)
                    }
                }
            } finally {
                cancelFlags.remove(id)
            }
        }
        return id
    }

    private fun openConn(urlStr: String, timeoutMs: Int = 25000): HttpURLConnection {
        var current = urlStr
        for (hop in 0 until 6) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = 35000
                instanceFollowRedirects = false
                val ua = if (current.contains("googlevideo.com", ignoreCase = true)) YouTubeExtractor.ANDROID_UA else CHROME_UA
                setRequestProperty("User-Agent", ua)
                setRequestProperty("Accept", "*/*")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrEmpty()) throw IllegalStateException("Redirect missing Location")
                current = URL(URL(current), loc).toString()
                continue
            }
            if (code >= 400) {
                conn.disconnect()
                throw IllegalStateException("Server returned HTTP $code")
            }
            return conn
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun downloadHttpToFile(
        ctx: Context,
        id: String,
        urlStr: String,
        outFile: File,
        cancel: AtomicBoolean,
    ) {
        val conn = openConn(urlStr)
        val ctype = (conn.contentType ?: "").lowercase()
        val total = conn.contentLengthLong
        try {
            val input: InputStream = conn.inputStream
            val firstBuf = ByteArray(4096)
            val firstRead = input.read(firstBuf)
            if (firstRead <= 0) throw IllegalStateException("Empty response from server")

            // Auto-detect HLS (.m3u8) even if server didn't tag ext="m3u8" (e.g. Pinterest!)
            val headStr = String(firstBuf, 0, minOf(firstRead, 64), Charsets.UTF_8).trimStart()
            if (ctype.contains("mpegurl") || headStr.startsWith("#EXTM3U")) {
                val rest = input.readBytes()
                val fullText = String(firstBuf, 0, firstRead, Charsets.UTF_8) + String(rest, Charsets.UTF_8)
                conn.disconnect()
                downloadHlsPlaylistText(ctx, id, conn.url.toString(), fullText, outFile, cancel)
                return
            }

            BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
                out.write(firstBuf, 0, firstRead)
                var downloaded = firstRead.toLong()
                val buf = ByteArray(65536)
                var lastUi = 0L
                while (!cancel.get()) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    downloaded += n
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 400L) {
                        lastUi = now
                        val pct = if (total > 0L) ((downloaded * 100L) / total).toInt().coerceIn(0, 99) else 0
                        updateItem(ctx, id, persist = false) {
                            it.copy(
                                percent = pct,
                                downloadedBytes = downloaded,
                                totalBytes = if (total > 0L) total else 0L,
                            )
                        }
                    }
                }
                out.flush()
            }
        } finally {
            try { conn.disconnect() } catch (_: Exception) {}
        }
    }

    private fun downloadHlsToFile(
        ctx: Context,
        id: String,
        playlistUrl: String,
        outFile: File,
        cancel: AtomicBoolean,
    ) {
        val conn = openConn(playlistUrl)
        val text = try {
            conn.inputStream.bufferedReader(Charsets.UTF_8).readText()
        } finally {
            conn.disconnect()
        }
        downloadHlsPlaylistText(ctx, id, conn.url.toString(), text, outFile, cancel)
    }

    private fun downloadHlsPlaylistText(
        ctx: Context,
        id: String,
        baseUrl: String,
        playlistText: String,
        outFile: File,
        cancel: AtomicBoolean,
    ) {
        var currentBase = baseUrl
        var lines = playlistText.trimStart('\uFEFF').lines()

        // Unwrap up to 3 levels of master playlists (#EXT-X-STREAM-INF) picking highest bandwidth
        var depth = 0
        while (depth < 3 && lines.any { it.trim().startsWith("#EXT-X-STREAM-INF") }) {
            depth++
            var bestBw = -1L
            var bestUri: String? = null
            var pendingBw = 0L
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("#EXT-X-STREAM-INF")) {
                    val m = Regex("BANDWIDTH=(\\d+)").find(line)
                    pendingBw = m?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L
                } else if (line.isNotEmpty() && !line.startsWith("#")) {
                    if (pendingBw >= bestBw || bestUri == null) {
                        bestBw = pendingBw
                        bestUri = URL(URL(currentBase), line).toString()
                    }
                    pendingBw = 0L
                }
            }
            if (bestUri == null) break
            val vConn = openConn(bestUri)
            val vText = try {
                vConn.inputStream.bufferedReader(Charsets.UTF_8).readText()
            } finally {
                vConn.disconnect()
            }
            currentBase = vConn.url.toString()
            lines = vText.trimStart('\uFEFF').lines()
        }

        // Collect optional EXT-X-MAP init segment (for fMP4 HLS) + all media segments
        val segments = ArrayList<String>()
        for (raw in lines) {
            val line = raw.trim()
            if (line.startsWith("#EXT-X-MAP:")) {
                val m = Regex("URI=\"([^\"]+)\"").find(line)
                val u = m?.groupValues?.getOrNull(1)
                if (!u.isNullOrEmpty()) segments.add(URL(URL(currentBase), u).toString())
            } else if (line.isNotEmpty() && !line.startsWith("#")) {
                segments.add(URL(URL(currentBase), line).toString())
            }
        }
        if (segments.isEmpty()) throw IllegalStateException("HLS playlist has no downloadable segments.")

        var totalBytes = 0L
        BufferedOutputStream(FileOutputStream(outFile), 65536).use { out ->
            val buf = ByteArray(32768)
            for ((idx, segUrl) in segments.withIndex()) {
                if (cancel.get()) return
                val sc = openConn(segUrl, timeoutMs = 20000)
                try {
                    sc.inputStream.use { ins ->
                        while (!cancel.get()) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            totalBytes += n
                        }
                    }
                } finally {
                    try { sc.disconnect() } catch (_: Exception) {}
                }
                val pct = (((idx + 1) * 100) / segments.size).coerceIn(1, 99)
                updateItem(ctx, id, persist = false) {
                    it.copy(
                        percent = pct,
                        downloadedBytes = totalBytes,
                        detail = "Segment ${idx + 1}/${segments.size}",
                    )
                }
            }
            out.flush()
        }
    }

    /**
     * Copies a privately saved video into the phone's Gallery (Movies/ItachiUniverse)
     * ONLY when the user taps "Save to Gallery".
     */
    fun exportToGallery(ctx: Context, item: Item): Result<String> {
        return try {
            val src = item.localFile()
            if (src == null || !src.exists() || src.length() <= 0L) {
                return Result.failure(IllegalStateException("Private file not found."))
            }
            val safe = item.title.replace(Regex("[^a-zA-Z0-9._\\- ]+"), "_").trim().take(65).ifEmpty { "Itachi_Video" }
            val ext = if (item.ext == "mp3" || item.ext == "m4a") item.ext else "mp4"
            val displayName = "${safe}_${item.id.take(4)}.$ext"
            val mime = when (ext) {
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                else -> "video/mp4"
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = ctx.contentResolver
                val isAudio = mime.startsWith("audio/")
                val collection = if (isAudio) {
                    MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                } else {
                    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                }
                val relDir = if (isAudio) {
                    "${Environment.DIRECTORY_MUSIC}/ItachiUniverse"
                } else {
                    "${Environment.DIRECTORY_MOVIES}/ItachiUniverse"
                }
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                    put(MediaStore.MediaColumns.MIME_TYPE, mime)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values)
                    ?: return Result.failure(IllegalStateException("Could not create Gallery entry."))
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(src).use { ins -> ins.copyTo(out, 65536) }
                } ?: return Result.failure(IllegalStateException("Could not write to Gallery."))
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("$relDir/$displayName")
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                    "ItachiUniverse",
                )
                if (!dir.exists()) dir.mkdirs()
                val dst = File(dir, displayName)
                FileInputStream(src).use { ins ->
                    FileOutputStream(dst).use { out -> ins.copyTo(out, 65536) }
                }
                MediaScannerConnection.scanFile(ctx, arrayOf(dst.absolutePath), arrayOf(mime), null)
                Result.success("Movies/ItachiUniverse/$displayName")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
