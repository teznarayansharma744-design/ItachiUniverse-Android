package com.itachi.universe;

import android.net.Uri;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * On-device YouTube InnerTube stream extractor for Player 2.
 * Runs directly on the user's phone IP so GoogleVideo stream URLs are IP-matched
 * and never hit datacenter 403 / bot-check errors.
 */
public final class YouTubeExtractor {
    private YouTubeExtractor() {}

    public static final String ANDROID_VR_UA = "com.google.android.apps.youtube.vr.oculus/1.61.48 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip";
    public static final String ANDROID_UA = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip";
    private static final String IOS_UA = "com.google.ios.youtube/20.11.6 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X)";
    private static final String TV_EMBED_UA = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version";
    private static final String WEB_EMBED_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static volatile String lastWorkingUa = ANDROID_VR_UA;

    public static String activeUa() { return lastWorkingUa; }
    private static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");
    private static final Pattern EXPIRE_PATH_RE = Pattern.compile("/expire/(\\d+)");

    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .build();

    public static Models.StreamBundle extract(String videoId) {
        if (videoId == null || videoId.isEmpty()) return null;
        Models.StreamBundle b = tryAndroidVr(videoId);
        if (filterPlayable(b, ANDROID_VR_UA)) { lastWorkingUa = ANDROID_VR_UA; return b; }
        b = tryTvEmbedded(videoId);
        if (filterPlayable(b, TV_EMBED_UA)) { lastWorkingUa = TV_EMBED_UA; return b; }
        b = tryIos(videoId);
        if (filterPlayable(b, IOS_UA)) { lastWorkingUa = IOS_UA; return b; }
        b = tryWebEmbedded(videoId);
        if (filterPlayable(b, WEB_EMBED_UA)) { lastWorkingUa = WEB_EMBED_UA; return b; }
        b = tryAndroid(videoId);
        if (filterPlayable(b, ANDROID_UA)) { lastWorkingUa = ANDROID_UA; return b; }
        return null;
    }

    private static boolean probeUrl(String url, String ua) {
        if (url == null || url.isEmpty()) return false;
        if (url.contains(".m3u8")) return true;
        try {
            Request req = new Request.Builder()
                    .url(url)
                    .header("User-Agent", ua)
                    .header("Range", "bytes=0-0")
                    .build();
            try (Response resp = HTTP.newCall(req).execute()) {
                int c = resp.code();
                return c == 200 || c == 206;
            }
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Verifies streams with a 1-byte Range request, keeping working qualities instead of failing on index-0 403. */
    private static boolean filterPlayable(Models.StreamBundle b, String ua) {
        if (b == null || b.streams == null || b.streams.isEmpty()) return false;
        if (probeUrl(b.streams.get(0).url, ua)) return true;
        List<Models.StreamOption> ok = new ArrayList<>();
        for (int i = 1; i < b.streams.size(); i++) {
            Models.StreamOption s = b.streams.get(i);
            if (probeUrl(s.url, ua)) {
                ok.add(s);
                if (ok.size() >= 3) break;
            }
        }
        if (ok.isEmpty()) return false;
        b.streams = ok;
        return true;
    }

    private static Models.StreamBundle tryTvEmbedded(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "TVHTML5_SIMPLY_EMBEDDED_PLAYER");
        client.addProperty("clientVersion", "2.0");
        client.addProperty("hl", "en");
        client.addProperty("gl", "IN");
        return fetchClient(videoId, client, "85", "2.0", TV_EMBED_UA);
    }

    private static Models.StreamBundle tryWebEmbedded(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "WEB_EMBEDDED_PLAYER");
        client.addProperty("clientVersion", "1.20250310.01.00");
        client.addProperty("hl", "en");
        client.addProperty("gl", "IN");
        return fetchClient(videoId, client, "56", "1.20250310.01.00", WEB_EMBED_UA);
    }

    private static Models.StreamBundle tryAndroidVr(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "ANDROID_VR");
        client.addProperty("clientVersion", "1.61.48");
        client.addProperty("deviceMake", "Oculus");
        client.addProperty("deviceModel", "Quest 3");
        client.addProperty("osName", "Android");
        client.addProperty("osVersion", "12L");
        client.addProperty("androidSdkVersion", 32);
        client.addProperty("hl", "en");
        client.addProperty("gl", "IN");
        return fetchClient(videoId, client, "28", "1.61.48", ANDROID_VR_UA);
    }

    private static Models.StreamBundle tryAndroid(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "ANDROID");
        client.addProperty("clientVersion", "20.10.38");
        client.addProperty("androidSdkVersion", 34);
        client.addProperty("hl", "en");
        client.addProperty("gl", "IN");
        return fetchClient(videoId, client, "3", "20.10.38", ANDROID_UA);
    }

    private static Models.StreamBundle tryIos(String videoId) {
        JsonObject client = new JsonObject();
        client.addProperty("clientName", "IOS");
        client.addProperty("clientVersion", "20.11.6");
        client.addProperty("deviceMake", "Apple");
        client.addProperty("deviceModel", "iPhone16,2");
        client.addProperty("osName", "iPhone");
        client.addProperty("osVersion", "18.3.2.22D82");
        client.addProperty("hl", "en");
        client.addProperty("gl", "IN");
        return fetchClient(videoId, client, "5", "20.11.6", IOS_UA);
    }

    private static Models.StreamBundle fetchClient(
            String videoId, JsonObject clientObj, String clientId, String clientVer, String ua) {
        try {
            JsonObject context = new JsonObject();
            context.add("client", clientObj);
            if (clientObj.has("clientName") && clientObj.get("clientName").getAsString().contains("EMBEDDED")) {
                JsonObject tp = new JsonObject();
                tp.addProperty("embedUrl", "https://www.youtube.com/");
                context.add("thirdParty", tp);
            }
            JsonObject payload = new JsonObject();
            payload.addProperty("videoId", videoId);
            payload.addProperty("contentCheckOk", true);
            payload.addProperty("racyCheckOk", true);
            payload.add("context", context);

            Request req = new Request.Builder()
                    .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                    .post(RequestBody.create(payload.toString(), JSON))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", ua)
                    .header("X-YouTube-Client-Name", clientId)
                    .header("X-YouTube-Client-Version", clientVer)
                    .header("Origin", "https://www.youtube.com")
                    .build();

            try (Response resp = HTTP.newCall(req).execute()) {
                if (!resp.isSuccessful() || resp.body() == null) return null;
                String raw = resp.body().string();
                JsonElement rootEl = JsonParser.parseString(raw);
                if (!rootEl.isJsonObject()) return null;
                return parsePlayerJson(videoId, rootEl.getAsJsonObject());
            }
        } catch (Exception ignored) {
            return null;
        }
    }

    private static Models.StreamBundle parsePlayerJson(String videoId, JsonObject root) {
        JsonObject sd = root.has("streamingData") && root.get("streamingData").isJsonObject()
                ? root.getAsJsonObject("streamingData") : null;
        if (sd == null) return null;

        List<JsonObject> rawList = new ArrayList<>();
        addArray(rawList, sd.get("formats"));
        addArray(rawList, sd.get("adaptiveFormats"));

        Map<Integer, Models.StreamOption> combinedByH = new HashMap<>();
        Map<Integer, Integer> combinedScore = new HashMap<>();
        Map<Integer, Models.StreamOption> videoByH = new HashMap<>();
        Map<Integer, Integer> videoScore = new HashMap<>();

        String bestAudioUrl = "";
        int bestAudioScore = -1;

        for (JsonObject f : rawList) {
            String url = str(f, "url");
            if (url.isEmpty()) continue;
            String mime = str(f, "mimeType").toLowerCase(Locale.US);
            boolean isVideo = mime.startsWith("video/");
            boolean isAudio = mime.startsWith("audio/");
            if (!isVideo && !isAudio) continue;

            int height = num(f, "height");
            int fps = num(f, "fps");
            int bitrate = num(f, "bitrate");
            long sizeBytes = lng(f, "contentLength");
            boolean isMp4 = mime.contains("mp4");
            boolean isAvc = mime.contains("avc1") || mime.contains("h264");
            boolean hasBoth = isVideo && (mime.contains("mp4a") || mime.contains("opus") || f.has("audioQuality"));

            if (hasBoth) {
                int hKey = Math.max(0, height);
                int score = (isMp4 ? 100000 : 0) + (isAvc ? 50000 : 0) + (bitrate / 1000);
                Integer prev = combinedScore.get(hKey);
                if (prev == null || score > prev) {
                    combinedScore.put(hKey, score);
                    Models.StreamOption o = new Models.StreamOption();
                    o.key = "combined_" + hKey;
                    o.kind = "combined";
                    o.height = hKey;
                    o.fps = fps;
                    o.ext = isMp4 ? "mp4" : "webm";
                    o.size = formatSize(sizeBytes);
                    o.label = hKey > 0 ? (hKey + "p") : "Default";
                    o.url = url;
                    combinedByH.put(hKey, o);
                }
            } else if (isVideo && height > 0) {
                // Strongly prefer H.264/MP4 for universal hardware decoding on Android
                int score = (isAvc ? 200000 : 0) + (isMp4 ? 50000 : 0) + (fps * 100) + (bitrate / 1000);
                Integer prev = videoScore.get(height);
                if (prev == null || score > prev) {
                    videoScore.put(height, score);
                    Models.StreamOption o = new Models.StreamOption();
                    o.key = "video_" + height;
                    o.kind = "video";
                    o.height = height;
                    o.fps = fps;
                    o.ext = isMp4 ? "mp4" : "webm";
                    o.size = formatSize(sizeBytes);
                    o.label = height + "p";
                    o.url = url;
                    videoByH.put(height, o);
                }
            } else if (isAudio) {
                boolean isM4a = mime.contains("mp4") || mime.contains("mp4a");
                int score = (isM4a ? 1000000 : 0) + (bitrate / 1000);
                if (score > bestAudioScore) {
                    bestAudioScore = score;
                    bestAudioUrl = url;
                }
            }
        }

        TreeSet<Integer> heights = new TreeSet<>(Collections.reverseOrder());
        heights.addAll(combinedByH.keySet());
        heights.addAll(videoByH.keySet());

        List<Models.StreamOption> streams = new ArrayList<>();
        for (Integer h : heights) {
            if (combinedByH.containsKey(h)) {
                streams.add(combinedByH.get(h));
            } else if (videoByH.containsKey(h) && !bestAudioUrl.isEmpty()) {
                streams.add(videoByH.get(h));
            }
        }

        if (streams.isEmpty()) {
            String hls = str(sd, "hlsManifestUrl");
            if (!hls.isEmpty()) {
                Models.StreamOption o = new Models.StreamOption();
                o.key = "hls_720";
                o.kind = "combined";
                o.height = 720;
                o.fps = 30;
                o.ext = "mp4";
                o.label = "Auto HD";
                o.url = hls;
                streams.add(o);
            }
        }

        if (streams.isEmpty()) return null;

        Models.StreamBundle b = new Models.StreamBundle();
        b.kind = "youtube_streams";
        b.videoId = videoId;
        b.audioUrl = bestAudioUrl;
        b.streams = streams;

        JsonObject vd = root.has("videoDetails") && root.get("videoDetails").isJsonObject()
                ? root.getAsJsonObject("videoDetails") : null;
        if (vd != null) {
            b.title = str(vd, "title");
            b.duration = num(vd, "lengthSeconds");
        }

        // Best single-file download URL
        for (Models.StreamOption o : streams) {
            if ("combined".equals(o.kind) && !o.url.toLowerCase(Locale.US).contains(".m3u8")) {
                b.downloadUrl = o.url;
                break;
            }
        }
        if (b.downloadUrl.isEmpty() && !streams.isEmpty()) {
            b.downloadUrl = streams.get(0).url;
        }

        long nowSec = System.currentTimeMillis() / 1000L;
        long minExp = Long.MAX_VALUE;
        for (Models.StreamOption o : streams) {
            long e = extractExpireSec(o.url);
            if (e > nowSec && e < minExp) minExp = e;
        }
        long ae = extractExpireSec(bestAudioUrl);
        if (ae > nowSec && ae < minExp) minExp = ae;
        if (minExp == Long.MAX_VALUE) minExp = nowSec + 5 * 3600L;
        b.expiresAtMs = minExp * 1000L;

        return b;
    }

    private static void addArray(List<JsonObject> out, JsonElement el) {
        if (el == null || !el.isJsonArray()) return;
        JsonArray arr = el.getAsJsonArray();
        for (JsonElement e : arr) {
            if (e != null && e.isJsonObject()) out.add(e.getAsJsonObject());
        }
    }

    private static long extractExpireSec(String url) {
        if (url == null || url.isEmpty()) return 0L;
        try {
            Uri u = Uri.parse(url);
            String exp = u.getQueryParameter("expire");
            if (exp != null && !exp.isEmpty()) return Long.parseLong(exp);
            Matcher m = EXPIRE_PATH_RE.matcher(url);
            if (m.find()) return Long.parseLong(m.group(1));
        } catch (Exception ignored) {}
        return 0L;
    }

    private static String formatSize(long bytes) {
        if (bytes <= 0L) return "";
        double mb = bytes / (1024.0 * 1024.0);
        if (mb >= 1024.0) return String.format(Locale.US, "%.2f GB", mb / 1024.0);
        if (mb >= 1.0) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%d KB", Math.max(1L, bytes / 1024L));
    }

    private static String str(JsonObject o, String k) {
        JsonElement e = o.get(k);
        return (e == null || e.isJsonNull()) ? "" : e.getAsString();
    }

    private static int num(JsonObject o, String k) {
        try {
            JsonElement e = o.get(k);
            return (e == null || e.isJsonNull()) ? 0 : Integer.parseInt(e.getAsString());
        } catch (Exception ex) {
            return 0;
        }
    }

    private static long lng(JsonObject o, String k) {
        try {
            JsonElement e = o.get(k);
            return (e == null || e.isJsonNull()) ? 0L : Long.parseLong(e.getAsString());
        } catch (Exception ex) {
            return 0L;
        }
    }
}
