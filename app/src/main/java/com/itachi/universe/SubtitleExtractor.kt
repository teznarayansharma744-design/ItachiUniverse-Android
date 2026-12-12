package com.itachi.universe

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class SubtitleLang(
    val code: String,
    val name: String,
    val isAuto: Boolean,
)

data class SubtitleResult(
    val title: String,
    val site: String,
    val language: String,
    val languageName: String,
    val isAuto: Boolean,
    val languages: List<SubtitleLang>,
    val srt: String,
    val transcript: String,
    val timestamped: String,
    val segmentCount: Int,
)

object SubtitleExtractor {
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val HTTP = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private data class Seg(val start: Double, val end: Double, val text: String)

    /** Tries fast on-device YouTube caption extraction first, then falls back to backend /dl/subtitles. */
    fun extractBlocking(rawUrl: String, requestedLang: String = "auto"): SubtitleResult {
        val url = rawUrl.trim()
        val ytId = MediaLinks.youtubeId(url)
        if (ytId != null) {
            try {
                val local = extractYouTubeOnDevice(ytId, requestedLang)
                if (local != null && local.srt.isNotEmpty()) return local
            } catch (_: Exception) {
                // Fall back to backend
            }
        }
        val j = Api.dlSubtitles(url, requestedLang.ifEmpty { "auto" })
        val langs = ArrayList<SubtitleLang>()
        if (j.has("languages") && j.get("languages").isJsonArray) {
            for (el in j.getAsJsonArray("languages")) {
                if (!el.isJsonObject) continue
                val o = el.asJsonObject
                val code = Models.str(o, "code")
                if (code.isEmpty()) continue
                val name = Models.str(o, "name").ifEmpty { code.uppercase(Locale.US) }
                val auto = o.has("auto") && !o.get("auto").isJsonNull && o.get("auto").asBoolean
                langs.add(SubtitleLang(code, name, auto))
            }
        }
        val isAuto = j.has("is_auto") && !j.get("is_auto").isJsonNull && j.get("is_auto").asBoolean
        return SubtitleResult(
            title = Models.str(j, "title").ifEmpty { "Video" },
            site = Models.str(j, "site").ifEmpty { "Web" },
            language = Models.str(j, "language").ifEmpty { "en" },
            languageName = Models.str(j, "language_name").ifEmpty { "Default" },
            isAuto = isAuto,
            languages = langs,
            srt = Models.str(j, "srt"),
            transcript = Models.str(j, "transcript"),
            timestamped = Models.str(j, "timestamped"),
            segmentCount = Models.num(j, "segment_count"),
        )
    }

    private fun extractYouTubeOnDevice(videoId: String, requestedLang: String): SubtitleResult? {
        val clients = listOf(
            Triple("28", "1.61.48", YouTubeExtractor.ANDROID_VR_UA),
            Triple("56", "1.20250310.01.00", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"),
        )
        var root: JsonObject? = null
        var rawTracks: List<JsonObject> = emptyList()

        for ((cid, cver, ua) in clients) {
            try {
                val clientObj = JsonObject()
                val context = JsonObject()
                if (cid == "28") {
                    clientObj.addProperty("clientName", "ANDROID_VR")
                    clientObj.addProperty("clientVersion", cver)
                    clientObj.addProperty("deviceMake", "Oculus")
                    clientObj.addProperty("deviceModel", "Quest 3")
                    clientObj.addProperty("osName", "Android")
                    clientObj.addProperty("osVersion", "12L")
                    clientObj.addProperty("androidSdkVersion", 32)
                } else {
                    clientObj.addProperty("clientName", "WEB_EMBEDDED_PLAYER")
                    clientObj.addProperty("clientVersion", cver)
                    val tp = JsonObject()
                    tp.addProperty("embedUrl", "https://www.youtube.com/")
                    context.add("thirdParty", tp)
                }
                clientObj.addProperty("hl", "en")
                clientObj.addProperty("gl", "IN")
                context.add("client", clientObj)

                val payload = JsonObject()
                payload.addProperty("videoId", videoId)
                payload.addProperty("contentCheckOk", true)
                payload.addProperty("racyCheckOk", true)
                payload.add("context", context)

                val req = Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(payload.toString().toRequestBody(JSON_MEDIA))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", ua)
                    .header("X-YouTube-Client-Name", cid)
                    .header("X-YouTube-Client-Version", cver)
                    .header("Origin", "https://www.youtube.com")
                    .build()

                HTTP.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful || resp.body == null) return@use
                    val parsed = JsonParser.parseString(resp.body!!.string())
                    if (!parsed.isJsonObject) return@use
                    val obj = parsed.asJsonObject
                    val capList = obj.getAsJsonObject("captions")
                        ?.getAsJsonObject("playerCaptionsTracklistRenderer")
                        ?.getAsJsonArray("captionTracks")
                    if (capList != null && capList.size() > 0) {
                        val list = ArrayList<JsonObject>()
                        for (el in capList) {
                            if (el.isJsonObject && !Models.str(el.asJsonObject, "baseUrl").isEmpty()) {
                                list.add(el.asJsonObject)
                            }
                        }
                        if (list.isNotEmpty()) {
                            root = obj
                            rawTracks = list
                        }
                    }
                }
                if (rawTracks.isNotEmpty()) break
            } catch (_: Exception) {
                continue
            }
        }
        if (rawTracks.isEmpty() || root == null) return null

        val title = root!!.getAsJsonObject("videoDetails")?.let { Models.str(it, "title") }.orEmpty().ifEmpty { "YouTube Video" }

        data class TrackItem(val code: String, val name: String, val isAuto: Boolean, val baseUrl: String)
        val parsedTracks = ArrayList<TrackItem>()
        val languages = ArrayList<SubtitleLang>()
        val seen = HashSet<String>()

        for (t in rawTracks) {
            val code = Models.str(t, "languageCode").trim()
            if (code.isEmpty()) continue
            val isAuto = Models.str(t, "kind").equals("asr", ignoreCase = true)
            val nameObj = t.get("name")?.takeIf { it.isJsonObject }?.asJsonObject
            var name = nameObj?.let { Models.str(it, "simpleText") }.orEmpty().trim()
            if (name.isEmpty() && nameObj != null && nameObj.has("runs") && nameObj.get("runs").isJsonArray) {
                val sb = StringBuilder()
                for (r in nameObj.getAsJsonArray("runs")) {
                    if (r.isJsonObject) sb.append(Models.str(r.asJsonObject, "text"))
                }
                name = sb.toString().trim()
            }
            if (name.isEmpty()) name = code.uppercase(Locale.US)
            val key = "$code:${if (isAuto) "a" else "m"}"
            if (!seen.add(key)) continue
            parsedTracks.add(TrackItem(code, name, isAuto, Models.str(t, "baseUrl")))
            val dispName = if (isAuto && !name.contains("auto", ignoreCase = true)) "$name (Auto)" else name
            languages.add(SubtitleLang(code, dispName, isAuto))
        }
        if (parsedTracks.isEmpty()) return null

        val reqL = requestedLang.trim().lowercase(Locale.US)
        var chosen: TrackItem? = null
        if (reqL.isNotEmpty() && reqL != "auto") {
            chosen = parsedTracks.firstOrNull { it.code.equals(reqL, ignoreCase = true) && !it.isAuto }
                ?: parsedTracks.firstOrNull { it.code.equals(reqL, ignoreCase = true) || it.code.lowercase(Locale.US).startsWith("$reqL-") }
        }
        if (chosen == null) {
            val prefs = listOf(
                "en" to false, "hi" to false, null to false,
                "en" to true, "hi" to true, null to true,
            )
            for ((pc, pa) in prefs) {
                chosen = parsedTracks.firstOrNull {
                    it.isAuto == pa && (pc == null || it.code.lowercase(Locale.US).startsWith(pc))
                }
                if (chosen != null) break
            }
        }
        val picked = chosen ?: parsedTracks.first()

        val fetchUrls = listOf(
            if (picked.baseUrl.contains("fmt=")) picked.baseUrl else "${picked.baseUrl}&fmt=json3",
            if (picked.baseUrl.contains("fmt=")) picked.baseUrl else "${picked.baseUrl}&fmt=vtt",
            picked.baseUrl,
        )
        var segs: List<Seg> = emptyList()
        for (fu in fetchUrls) {
            try {
                val req = Request.Builder().url(fu).header("User-Agent", "Mozilla/5.0").build()
                HTTP.newCall(req).execute().use { r ->
                    if (!r.isSuccessful || r.body == null) return@use
                    val raw = r.body!!.string()
                    segs = parseAnyPayload(raw)
                }
                if (segs.isNotEmpty()) break
            } catch (_: Exception) {
                continue
            }
        }
        if (segs.isEmpty()) return null

        val (srt, plain, ts) = buildOutputs(segs)
        return SubtitleResult(
            title = title,
            site = "YouTube",
            language = picked.code,
            languageName = picked.name,
            isAuto = picked.isAuto,
            languages = languages,
            srt = srt,
            transcript = plain,
            timestamped = ts,
            segmentCount = segs.size,
        )
    }

    private fun cleanText(s: String): String {
        return s
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace(Regex("<[^>]+>"), "")
            .replace("\r", " ")
            .replace("\n", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    private fun parseAnyPayload(raw: String): List<Seg> {
        val s = raw.trimStart('\uFEFF').trim()
        if (s.isEmpty()) return emptyList()
        if (s.startsWith("{")) {
            val j3 = parseJson3(s)
            if (j3.isNotEmpty()) return j3
        }
        if (s.contains("-->")) {
            val vtt = parseVttOrSrt(s)
            if (vtt.isNotEmpty()) return vtt
        }
        if (s.startsWith("<")) {
            return parseXml(s)
        }
        return emptyList()
    }

    private fun parseJson3(raw: String): List<Seg> {
        val out = ArrayList<Seg>()
        try {
            val root = JsonParser.parseString(raw).asJsonObject
            val events = root.getAsJsonArray("events") ?: return out
            for (el: JsonElement in events) {
                if (!el.isJsonObject) continue
                val ev = el.asJsonObject
                val segArr = ev.getAsJsonArray("segs") ?: continue
                val sb = StringBuilder()
                for (se in segArr) {
                    if (se.isJsonObject) sb.append(Models.str(se.asJsonObject, "utf8"))
                }
                val txt = cleanText(sb.toString())
                if (txt.isEmpty()) continue
                val st = (ev.get("tStartMs")?.asDouble ?: 0.0) / 1000.0
                val dur = (ev.get("dDurationMs")?.asDouble ?: 2500.0) / 1000.0
                out.add(Seg(st, st + max(0.5, dur), txt))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun parseVttOrSrt(raw: String): List<Seg> {
        fun toSec(ts: String): Double {
            val parts = ts.trim().replace(",", ".").split(":")
            return when (parts.size) {
                3 -> parts[0].toInt() * 3600.0 + parts[1].toInt() * 60.0 + parts[2].toDouble()
                2 -> parts[0].toInt() * 60.0 + parts[1].toDouble()
                else -> parts[0].toDouble()
            }
        }
        val out = ArrayList<Seg>()
        val blocks = raw.trimStart('\uFEFF').split(Regex("\\r?\\n\\r?\\n+"))
        for (blk in blocks) {
            val lines = blk.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val tsIdx = lines.indexOfFirst { it.contains("-->") }
            if (tsIdx < 0) continue
            val parts = lines[tsIdx].split("-->")
            if (parts.size < 2) continue
            try {
                val st = toSec(parts[0].trim().split(" ")[0])
                val en = toSec(parts[1].trim().split(" ")[0])
                val txt = cleanText(lines.drop(tsIdx + 1).joinToString(" "))
                if (txt.isNotEmpty()) out.add(Seg(st, max(st + 0.5, en), txt))
            } catch (_: Exception) {}
        }
        return out
    }

    private fun parseXml(raw: String): List<Seg> {
        val out = ArrayList<Seg>()
        val rx = Regex("<(?:text|p)([^>]*)>(.*?)</(?:text|p)>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val startRx = Regex("\\b(?:start|t)=[\"']([0-9.]+)[\"']")
        val durRx = Regex("\\b(?:dur|d)=[\"']([0-9.]+)[\"']")
        for (m in rx.findAll(raw)) {
            val attrs = m.groupValues[1]
            val txt = cleanText(m.groupValues[2])
            if (txt.isEmpty()) continue
            val isMs = attrs.contains(" t=")
            val stRaw = startRx.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: 0.0
            val durRaw = durRx.find(attrs)?.groupValues?.getOrNull(1)?.toDoubleOrNull() ?: (if (isMs) 2500.0 else 2.5)
            val st = if (isMs) stRaw / 1000.0 else stRaw
            val dur = if (isMs) durRaw / 1000.0 else durRaw
            out.add(Seg(st, st + max(0.5, dur), txt))
        }
        return out
    }

    private fun fmtSrtTs(sec: Double): String {
        val msTotal = max(0, (sec * 1000.0).roundToInt())
        val h = msTotal / 3_600_000
        val m = (msTotal % 3_600_000) / 60_000
        val s = (msTotal % 60_000) / 1000
        val ms = msTotal % 1000
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, ms)
    }

    private fun fmtShortTs(sec: Double): String {
        val total = max(0, sec.toInt())
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%02d:%02d", m, s)
    }

    private fun buildOutputs(rawSegs: List<Seg>): Triple<String, String, String> {
        val cleaned = ArrayList<Seg>()
        for (seg in rawSegs) {
            if (seg.text.isEmpty()) continue
            if (cleaned.isNotEmpty() && cleaned.last().text == seg.text && kotlin.math.abs(seg.start - cleaned.last().start) < 1.5) {
                val prev = cleaned.removeAt(cleaned.lastIndex)
                cleaned.add(prev.copy(end = max(prev.end, seg.end)))
            } else {
                cleaned.add(seg)
            }
        }
        val srtSb = StringBuilder()
        val tsSb = StringBuilder()
        val plainSb = StringBuilder()
        for ((i, seg) in cleaned.withIndex()) {
            srtSb.append(i + 1).append('\n')
                .append(fmtSrtTs(seg.start)).append(" --> ").append(fmtSrtTs(seg.end)).append('\n')
                .append(seg.text).append("\n\n")
            if (tsSb.isNotEmpty()) tsSb.append('\n')
            tsSb.append('[').append(fmtShortTs(seg.start)).append("] ").append(seg.text)
            if (plainSb.isNotEmpty()) plainSb.append(' ')
            plainSb.append(seg.text)
        }
        return Triple(srtSb.toString().trim() + "\n", plainSb.toString().trim(), tsSb.toString().trim())
    }

    /** Saves .srt or .txt directly to Downloads/ItachiUniverse/ without extra permissions on Android 10+. */
    fun saveToDownloads(ctx: Context, rawTitle: String, ext: String, content: String): String {
        val safeBase = rawTitle.replace(Regex("[^A-Za-z0-9._ -]+"), " ").trim().take(55).ifEmpty { "subtitles" }
        val fileName = "${safeBase}_${System.currentTimeMillis() % 10000}.$ext"
        val mime = if (ext.equals("srt", ignoreCase = true)) "application/x-subrip" else "text/plain"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/ItachiUniverse")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) }
            "Downloads/ItachiUniverse/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "ItachiUniverse")
            dir.mkdirs()
            val f = File(dir, fileName)
            f.writeText(content, Charsets.UTF_8)
            f.absolutePath
        }
    }
}
