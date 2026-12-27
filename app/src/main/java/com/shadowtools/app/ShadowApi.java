package com.shadowtools.app;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

public class ShadowApi {
    private static final String AMPREM_BASE = "https://am.zervida.my.id";
    private static final long AMPREM_TIMEOUT_MS = 300000;
    private static final String BTCH_BASE = "https://backend1.tioo.eu.org";
    private static final String BTCH_VER = "5.0.0";
    public static final String DESKTOP_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36";
    public static final String MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36";
    private static final Map<String, AmPremSession> ampremSessions = new ConcurrentHashMap();
    private static volatile String cachedScClientId = null;

    private static class AmPremSession {
        final String email;
        final long expiresAt;

        AmPremSession(String email, long expiresAt) {
            this.email = email;
            this.expiresAt = expiresAt;
        }
    }

    public static class ApiResponse {
        public final String body;
        public final int status;

        public ApiResponse(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }

    private static class HttpResult {
        final String body;
        final int code;
        final String finalUrl;
        final Map<String, List<String>> headers;

        HttpResult(int code, String body, Map<String, List<String>> headers, String finalUrl) {
            this.code = code;
            this.body = body;
            this.headers = headers;
            this.finalUrl = finalUrl;
        }
    }

    public static ApiResponse handleRequest(String method, String pathWithQuery, String bodyJson) {
        JSONObject body;
        String path = pathWithQuery;
        String query = "";
        try {
            int qIdx = pathWithQuery.indexOf(63);
            if (qIdx >= 0) {
                path = pathWithQuery.substring(0, qIdx);
                query = pathWithQuery.substring(qIdx + 1);
            }
            if (path.equals("/api/health")) {
                JSONObject out = new JSONObject();
                out.put("ok", true);
                out.put("standalone", true);
                return new ApiResponse(200, out.toString());
            }
            if (path.equals("/api/amprem/status")) {
                String sessionId = getQueryParam(query, "sessionId");
                if (sessionId.isEmpty()) {
                    sessionId = "default";
                }
                AmPremSession s = getActiveSession(sessionId);
                JSONObject out2 = new JSONObject();
                out2.put("ok", true);
                out2.put("active", s != null);
                if (s == null) {
                    out2.put("session", JSONObject.NULL);
                } else {
                    JSONObject so = new JSONObject();
                    so.put("email", s.email);
                    so.put("expiresAt", s.expiresAt);
                    so.put("remainingMs", Math.max(0L, s.expiresAt - System.currentTimeMillis()));
                    out2.put("session", so);
                }
                return new ApiResponse(200, out2.toString());
            }
            if (bodyJson != null && !bodyJson.trim().isEmpty()) {
                body = new JSONObject(bodyJson);
            } else {
                body = new JSONObject();
            }
            if (path.equals("/api/amprem/link") && "POST".equalsIgnoreCase(method)) {
                return handleAmPremLink(body);
            }
            if (path.equals("/api/amprem/claim") && "POST".equalsIgnoreCase(method)) {
                return handleAmPremClaim(body);
            }
            if (path.equals("/api/amprem/cancel") && "POST".equalsIgnoreCase(method)) {
                String sid = body.optString("sessionId", "default");
                boolean removed = ampremSessions.remove(sid) != null;
                JSONObject out3 = new JSONObject();
                out3.put("ok", true);
                out3.put("cancelled", removed);
                out3.put("message", removed ? "Proses dibatalkan." : "Tidak ada sesi aktif.");
                return new ApiResponse(200, out3.toString());
            }
            if (path.equals("/api/youtube/item") && "POST".equalsIgnoreCase(method)) {
                String url = body.optString("url", "").trim();
                String format = body.optString("format", "mp4").trim();
                if (url.isEmpty()) {
                    return errorJson(400, "URL item YouTube wajib diisi.");
                }
                JSONObject data = downloadYoutubeItem(url, format);
                return new ApiResponse(200, new JSONObject().put("ok", true).put("data", data).toString());
            }
            if (path.equals("/api/download") && "POST".equalsIgnoreCase(method)) {
                String platform = body.optString("platform", "auto").trim().toLowerCase();
                String input = body.optString("input", "").trim();
                String format2 = body.optString("format", "mp4").trim().toLowerCase();
                String mode = body.optString("mode", "auto").trim().toLowerCase();
                int limit = body.optInt("limit", 15);
                if (input.isEmpty()) {
                    return errorJson(400, "Masukkan URL atau kata kunci terlebih dahulu.");
                }
                String resolved = (platform.isEmpty() || "auto".equals(platform)) ? detectPlatform(input) : platform;
                if (resolved == null || resolved.isEmpty()) {
                    return errorJson(400, "Platform belum dikenali dari input tersebut. Pilih platform secara manual di menu.");
                }
                JSONObject data2 = dispatchDownload(resolved, input, format2, mode, limit);
                JSONObject out4 = new JSONObject();
                out4.put("ok", true);
                out4.put("platform", resolved);
                out4.put("data", data2);
                return new ApiResponse(200, out4.toString());
            }
            return errorJson(404, "Endpoint tidak ditemukan: " + path);
        } catch (ApiException ae) {
            return errorJson(ae.status, ae.getMessage());
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg == null || msg.trim().isEmpty()) {
                msg = e.getClass().getSimpleName();
            }
            return errorJson(422, msg);
        }
    }

    private static class ApiException extends Exception {
        final int status;

        ApiException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    private static ApiResponse errorJson(int status, String message) {
        try {
            return new ApiResponse(status, new JSONObject().put("ok", false).put("error", message).toString());
        } catch (Exception e) {
            return new ApiResponse(status, "{\"ok\":false,\"error\":\"Terjadi kesalahan.\"}");
        }
    }

    public static String detectPlatform(String input) {
        String s = input.trim().toLowerCase();
        if (s.contains("music.youtube.com")) {
            return "ytmusic";
        }
        if (s.contains("youtube.com") || s.contains("youtu.be")) {
            return "youtube";
        }
        if (s.contains("tiktok.com")) {
            return "tiktok";
        }
        if (s.contains("instagram.com")) {
            return "instagram";
        }
        if (Pattern.compile("(?:^|//|\\.)(?:x|twitter)\\.com(?:/|$)").matcher(s).find()) {
            return "twitter";
        }
        if (s.contains("threads.net") || s.contains("threads.com")) {
            return "threads";
        }
        if (s.contains("douyin.com")) {
            return "douyin";
        }
        if (s.contains("pinterest.") || s.contains("pin.it")) {
            return "pinterest";
        }
        if (s.contains("xiaohongshu.com") || s.contains("xhslink.com")) {
            return "xiaohongshu";
        }
        if (s.contains("soundcloud.com") || s.contains("snd.sc")) {
            return "soundcloud";
        }
        if (s.contains("open.spotify.com")) {
            return "spotify";
        }
        if (s.contains("mediafire.com")) {
            return "mediafire";
        }
        if (Pattern.compile("terabox|1024terabox|freeterabox|nephobox|4funbox").matcher(s).find()) {
            return "terabox";
        }
        if (s.contains("capcut.com")) {
            return "capcut";
        }
        if (s.contains("cocofun.com")) {
            return "cocofun";
        }
        if (s.contains("snackvideo.com")) {
            return "snackvideo";
        }
        if (Pattern.compile("likee\\.(?:video|com)").matcher(s).find()) {
            return "likee";
        }
        return null;
    }

    private static JSONObject dispatchDownload(String platform, String input, String format, String mode, int limit) throws Exception {
        switch (platform) {
            case "youtube":
                return fetchYoutube(input, format, mode, limit);
            case "ytmusic":
                return fetchYoutube(input, "mp3", mode, limit);
            case "tiktok":
                return fetchTikTok(input);
            case "instagram":
                return fetchInstagram(input, mode);
            case "twitter":
                return fetchTwitter(input);
            case "threads":
                return fetchThreads(input);
            case "douyin":
                return fetchDouyin(input);
            case "pinterest":
                return fetchPinterest(input);
            case "xiaohongshu":
                return fetchXiaohongshu(input);
            case "soundcloud":
                return fetchSoundCloud(input);
            case "spotify":
                return fetchSpotify(input, mode);
            case "mediafire":
                return fetchMediaFire(input);
            case "terabox":
                return fetchTeraBox(input);
            case "capcut":
                return fetchCapCut(input);
            case "cocofun":
                return fetchCocoFun(input);
            case "snackvideo":
                return fetchSnackVideo(input);
            case "likee":
                return fetchLikee(input);
            default:
                throw new ApiException(400, "Platform tidak didukung: " + platform);
        }
    }

    private static AmPremSession getActiveSession(String sid) {
        AmPremSession s = ampremSessions.get(sid);
        if (s == null) {
            return null;
        }
        if (System.currentTimeMillis() > s.expiresAt) {
            ampremSessions.remove(sid);
            return null;
        }
        return s;
    }

    private static ApiResponse handleAmPremLink(JSONObject body) throws Exception {
        String email = body.optString("email", "").trim().toLowerCase();
        String sid = body.optString("sessionId", "default");
        if (!Pattern.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", email)) {
            return errorJson(400, "Format email tidak valid.");
        }
        JSONObject payload = new JSONObject().put("email", email);
        HttpResult res = httpPostJson("https://am.zervida.my.id/api/amprem/link", payload.toString(), null, 30000);
        JSONObject data = parseJsonSafe(res.body);
        if (res.code >= 400) {
            ampremSessions.remove(sid);
            return errorJson(res.code, data.optString("error", "Gagal mengirim magic link."));
        }
        if ("premium".equalsIgnoreCase(data.optString("status"))) {
            ampremSessions.remove(sid);
            JSONObject out = new JSONObject().put("status", "premium").put("alreadyPremium", true).put("email", email).put("message", "Akun ini sudah berstatus PREMIUM!");
            return new ApiResponse(200, new JSONObject().put("ok", true).put("data", out).toString());
        }
        long expiresAt = System.currentTimeMillis() + AMPREM_TIMEOUT_MS;
        ampremSessions.put(sid, new AmPremSession(email, expiresAt));
        JSONObject out2 = new JSONObject().put("status", "link_sent").put("email", email).put("expiresAt", expiresAt).put("timeoutMs", AMPREM_TIMEOUT_MS).put("message", "Magic link dikirim ke " + email + ". Cek inbox atau folder spam, lalu tempel link \"Sign in to Alight Creative\" dalam 5 menit.");
        return new ApiResponse(200, new JSONObject().put("ok", true).put("data", out2).toString());
    }

    private static ApiResponse handleAmPremClaim(JSONObject body) throws Exception {
        String sid = body.optString("sessionId", "default");
        AmPremSession active = getActiveSession(sid);
        String email = body.optString("email", "").trim().toLowerCase();
        if (email.isEmpty() && active != null) {
            email = active.email;
        }
        String link = body.optString("link", "").trim();
        if (!Pattern.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$", email)) {
            return errorJson(400, "Email tidak valid atau sesi sudah habis. Kirim ulang magic link.");
        }
        if (Pattern.compile("^https?://alight-creative\\.firebaseapp\\.com/\\S+$", 2).matcher(link).matches()) {
            JSONObject payload = new JSONObject().put("email", email).put("link", link);
            HttpResult res = httpPostJson("https://am.zervida.my.id/api/amprem/claim", payload.toString(), null, 60000);
            JSONObject data = parseJsonSafe(res.body);
            if (res.code >= 400) {
                return errorJson(res.code, data.optString("error", "Gagal memverifikasi & klaim premium."));
            }
            if ("premium".equalsIgnoreCase(data.optString("status"))) {
                ampremSessions.remove(sid);
                JSONObject out = new JSONObject().put("status", "premium").put("email", email).put("message", "Premium berhasil diaktifkan! Buka aplikasi Alight Motion di HP kamu.");
                return new ApiResponse(200, new JSONObject().put("ok", true).put("data", out).toString());
            }
            return errorJson(400, data.optString("error", "Klaim belum berhasil. Coba lagi nanti."));
        }
        return errorJson(400, "Link harus berupa URL Alight Creative (https://alight-creative.firebaseapp.com/...).");
    }

    private static String extractYtVideoId(String url) {
        Matcher m = Pattern.compile("(?:v=|youtu\\.be/|shorts/|embed/|live/)([A-Za-z0-9_-]{11})").matcher(url);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static String extractYtPlaylistId(String url) {
        Matcher m = Pattern.compile("[?&]list=([A-Za-z0-9_-]+)").matcher(url);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static boolean isYtMusic(String url) {
        return Pattern.compile("(?:^|//)music\\.youtube\\.com", 2).matcher(url).find();
    }

    private static JSONObject fetchYoutube(String rawUrl, String requestedFormat, String mode, int limit) throws Exception {
        boolean asPlaylist;
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        if (!Pattern.compile("(?:youtube\\.com|youtu\\.be|music\\.youtube\\.com)", 2).matcher(url).find()) {
            throw new Exception("URL tidak valid. Gunakan link YouTube atau YouTube Music.");
        }
        boolean music = isYtMusic(url);
        String format = "mp3";
        if (!music && !"mp3".equals(requestedFormat)) {
            format = "mp4";
        }
        String listId = extractYtPlaylistId(url);
        String videoId = extractYtVideoId(url);
        boolean hasList = listId != null;
        boolean hasVideo = videoId != null;
        if ("playlist".equals(mode)) {
            if (!hasList) {
                throw new Exception("Link ini tidak memiliki parameter playlist (list=). Ubah mode ke Single/Auto.");
            }
            asPlaylist = true;
        } else if ("single".equals(mode)) {
            if (!hasVideo) {
                throw new Exception("Link ini tidak berisi ID video tunggal. Gunakan mode Playlist.");
            }
            asPlaylist = false;
        } else {
            asPlaylist = hasList && (!hasVideo || url.toLowerCase().contains("/playlist?"));
        }
        if (asPlaylist) {
            int safeLimit = Math.min(Math.max(limit, 1), 25);
            JSONObject pl = getYtPlaylistItems(listId, safeLimit);
            JSONArray items = pl.optJSONArray("items");
            if (items == null || items.length() == 0) {
                if (hasVideo) {
                    JSONObject single = downloadYoutubeItem(url, format);
                    single.put("notice", "Playlist bersifat privat/mix atau kosong, dialihkan ke video tunggal.");
                    return single;
                }
                throw new Exception("Playlist kosong, privat, atau tidak bisa diakses.");
            }
            pl.put("platform", music ? "ytmusic" : "youtube");
            pl.put("kind", "playlist");
            pl.put("isMusic", music);
            pl.put("format", format);
            pl.put("switchedToMp3", music && "mp4".equals(requestedFormat));
            pl.put("hasVideoAlso", hasVideo);
            pl.put("sourceUrl", url);
            return pl;
        }
        JSONObject single2 = downloadYoutubeItem(url, requestedFormat);
        single2.put("hasPlaylistAlso", hasList);
        return single2;
    }

    private static JSONObject getYtPlaylistItems(String listId, int limit) throws Exception {
        int i;
        String str;
        String fetchUrl = "https://www.youtube.com/playlist?list=" + enc(listId);
        Map<String, String> h = defaultHeaders(null);
        h.put("Accept-Language", "en-US,en;q=0.9");
        HttpResult res = httpGet(fetchUrl, h, 20000);
        String html = res.body;
        int i2 = 2;
        Matcher tm = Pattern.compile("<title>(.*?)</title>", 2).matcher(html);
        int i3 = 1;
        String title = tm.find() ? htmlDecode(tm.group(1)).replaceAll("\\s*-\\s*YouTube$", "").trim() : "YouTube Playlist";
        JSONArray items = new JSONArray();
        Set<String> seen = new HashSet<>();
        Matcher vm = Pattern.compile("\"playlistVideoRenderer\"\\s*:\\s*\\{\"videoId\"\\s*:\\s*\"([A-Za-z0-9_-]{11})\".*?\"title\"\\s*:\\s*\\{\"runs\"\\s*:\\s*\\[\\{\"text\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"", 32).matcher(html);
        while (vm.find() && items.length() < limit) {
            String vid = vm.group(i3);
            if (!seen.contains(vid)) {
                seen.add(vid);
                String vTitle = unescapeJsonString(vm.group(i2));
                String fetchUrl2 = fetchUrl;
                String chunk = html.substring(vm.start(), Math.min(html.length(), vm.start() + 1800));
                String dur = "-";
                Matcher dm = Pattern.compile("\"lengthText\"\\s*:\\s*\\{[^}]*\"simpleText\"\\s*:\\s*\"([^\"]+)\"").matcher(chunk);
                if (dm.find()) {
                    dur = dm.group(1);
                }
                Matcher am = Pattern.compile("\"shortBylineText\"\\s*:\\s*\\{\"runs\"\\s*:\\s*\\[\\{\"text\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"").matcher(chunk);
                String author = am.find() ? unescapeJsonString(am.group(1)) : "YouTube";
                HttpResult res2 = res;
                JSONObject jSONObjectPut = new JSONObject().put("index", items.length() + 1).put("id", vid);
                if (vTitle.isEmpty()) {
                    i = 1;
                    str = "Video " + (items.length() + 1);
                } else {
                    i = 1;
                    str = vTitle;
                }
                items.put(jSONObjectPut.put("title", str).put("author", author).put("duration", dur).put("thumbnail", "https://i.ytimg.com/vi/" + vid + "/hqdefault.jpg").put("url", "https://www.youtube.com/watch?v=" + vid));
                i3 = i;
                fetchUrl = fetchUrl2;
                h = h;
                res = res2;
                i2 = 2;
            }
        }
        return new JSONObject().put("playlistId", listId).put("title", title).put("author", "YouTube").put("totalFound", items.length()).put("items", items);
    }

    private static JSONObject downloadYoutubeItem(String url, String requestedFormat) throws Exception {
        String string;
        StringBuilder sb;
        String str2;
        boolean music2 = isYtMusic(url);
        String format = (music2 || "mp3".equals(requestedFormat)) ? "mp3" : "mp4";
        String vid2 = extractYtVideoId(url);
        if (vid2 != null) {
            if (music2) {
                sb = new StringBuilder();
                str2 = "https://music.youtube.com/watch?v=";
            } else {
                sb = new StringBuilder();
                str2 = "https://www.youtube.com/watch?v=";
            }
            string = sb.append(str2).append(vid2).toString();
        } else {
            string = url;
        }
        String canonical2 = string;
        String metaTitle = "YouTube Media";
        String metaAuthor2 = "YouTube";
        String metaThumb4 = vid2 != null ? "https://i.ytimg.com/vi/" + vid2 + "/hqdefault.jpg" : null;
        try {
            HttpResult oe = httpGet("https://www.youtube.com/oembed?format=json&url=" + enc(canonical2), null, 10000);
            JSONObject oj = parseJsonSafe(oe.body);
            if (!oj.optString("title").isEmpty()) {
                metaTitle = oj.optString("title");
            }
            if (!oj.optString("author_name").isEmpty()) {
                metaAuthor2 = oj.optString("author_name");
            }
            if (!oj.optString("thumbnail_url").isEmpty()) {
                metaThumb4 = oj.optString("thumbnail_url");
            }
        } catch (Exception ignored) {
        }

        JSONArray options2 = new JSONArray();
        String provider2 = null;
        String lastErr = null;
        try {
            String apiUrl = "https://my.izuka-api.xyz/api/downloader/" + ("mp3".equals(format) ? "ytmp3" : "ytmp4") + "?url=" + enc(canonical2);
            HttpResult r = httpGet(apiUrl, defaultHeaders(null), 40000);
            JSONObject j = parseJsonSafe(r.body);
            JSONObject res = j.optJSONObject("result");
            if (res != null) {
                if ("mp3".equals(format)) {
                    String dl2 = res.optString("download_url", res.optString("url", ""));
                    if (!dl2.isEmpty()) {
                        options2.put(makeYtOption("MP3 Audio", "Audio", "mp3", dl2, "audio", metaTitle));
                        provider2 = "izuka-api";
                    }
                } else {
                    JSONArray videos = res.optJSONArray("video_normal");
                    if (videos != null) {
                        for (int i = 0; i < videos.length() && options2.length() < 6; i++) {
                            JSONObject v = videos.optJSONObject(i);
                            if (v != null && !v.optString("url").isEmpty()) {
                                String q = v.optString("quality", "HD");
                                options2.put(makeYtOption("MP4 " + q, q, "mp4", v.optString("url"), "video", metaTitle));
                            }
                        }
                        if (options2.length() > 0) {
                            provider2 = "izuka-api";
                        }
                    }
                }
            }
        } catch (Exception e) {
            lastErr = e.getMessage();
        }

        JSONArray options = options2;
        String canonical = canonical2;
        String metaThumb5 = metaThumb4;

        if (options.length() == 0) {
            try {
                JSONObject bj = btchGet("youtube", canonical2);
                JSONObject res2 = bj.optJSONObject("result");
                if (res2 == null) {
                    res2 = bj;
                }
                if (!res2.optString("title").isEmpty()) {
                    metaTitle = res2.optString("title");
                }
                if (!res2.optString("thumb").isEmpty()) {
                    metaThumb5 = res2.optString("thumb");
                }
                String dl = "mp3".equals(format)
                        ? res2.optString("mp3", res2.optString("audio", ""))
                        : res2.optString("mp4", res2.optString("video", ""));
                if (!dl.isEmpty()) {
                    options.put(makeYtOption(
                            "mp3".equals(format) ? "MP3 Audio" : "MP4 Video",
                            "HD",
                            format,
                            dl,
                            "mp3".equals(format) ? "audio" : "video",
                            metaTitle
                    ));
                    provider2 = "btch-backend";
                }
            } catch (Exception e) {
                if (lastErr == null) {
                    lastErr = e.getMessage();
                }
            }
        }

        if (options.length() == 0) {
            try {
                if ("mp3".equals(format)) {
                    String dl3 = fetchYoutubeUltraMp3(canonical2);
                    if (dl3 != null && !dl3.isEmpty()) {
                        options.put(makeYtOption("MP3 Audio", "Audio", "mp3", dl3, "audio", metaTitle));
                        provider2 = "toolsforfree-mp3";
                    }
                } else {
                    JSONObject ultra = fetchYoutubeUltraMp4(canonical2);
                    if (ultra != null) {
                        String dl4 = ultra.optString("downloadUrl", "");
                        if (!dl4.isEmpty()) {
                            String q = ultra.optString("quality", "HD");
                            options.put(makeYtOption("MP4 " + q, q, "mp4", dl4, "video", metaTitle));
                            provider2 = "youtubeultra";
                        }
                    }
                }
            } catch (Exception e18) {
                if (lastErr == null) {
                    lastErr = e18.getMessage();
                }
            }
        }
        if (options.length() == 0) {
            throw new Exception("Gagal mengambil link download YouTube (" + (lastErr != null ? lastErr : "server sibuk") + ").");
        }
        JSONArray media4 = new JSONArray();
        media4.put(options.getJSONObject(0));
        boolean z = music2 && "mp4".equals(requestedFormat);
        return new JSONObject()
                .put("platform", music2 ? "ytmusic" : "youtube")
                .put("kind", "single")
                .put("isMusic", music2)
                .put("format", format)
                .put("switchedToMp3", z)
                .put("provider", provider2)
                .put("title", metaTitle)
                .put("author", metaAuthor2)
                .put("duration", "-")
                .put("thumbnail", metaThumb5)
                .put("sourceUrl", canonical)
                .put("media", media4)
                .put("options", options);
    }

    private static JSONObject makeYtOption(String label, String quality, String ext, String url, String type, String title) throws Exception {
        String filename = sanitizeFilename(title, "youtube", 60) + "." + ext;
        return new JSONObject().put("label", label).put("quality", quality).put("ext", ext).put("url", url).put("type", type).put("filename", filename).put("previewUrl", buildProxyUrl(url, "https://www.youtube.com/", null, false)).put("proxyUrl", buildProxyUrl(url, "https://www.youtube.com/", filename, true));
    }

    private static final String YOUTUBEULTRA_BASE = "https://youtubeultra.com";
    private static final String TOOLSFORFREE_BASE = "https://toolsforfree.app";

    private static JSONObject fetchYoutubeUltraMp4(String youtubeUrl) throws Exception {
        Map<String, String> h = new HashMap<>();
        h.put("Content-Type", "application/json");
        h.put("Accept", "application/json");
        h.put("User-Agent", MOBILE_UA);
        h.put("Origin", YOUTUBEULTRA_BASE);
        h.put("Referer", YOUTUBEULTRA_BASE + "/id/");

        JSONObject startBody = new JSONObject()
                .put("videoId", extractYtVideoId(youtubeUrl) != null ? extractYtVideoId(youtubeUrl) : youtubeUrl)
                .put("format", "mp4")
                .put("quality", "best");
        HttpResult start = httpPost(YOUTUBEULTRA_BASE + "/api/download/jobs", startBody.toString(), h, 25000);
        if (start.code != 200) {
            throw new Exception("youtubeultra start: HTTP " + start.code);
        }
        JSONObject job = parseJsonSafe(start.body);
        String jobId = job.optString("id", "");
        if (jobId.isEmpty()) {
            throw new Exception("youtubeultra: job id tidak ditemukan");
        }

        long deadline = System.currentTimeMillis() + 60000;
        while ("preparing".equals(job.optString("state"))) {
            if (System.currentTimeMillis() >= deadline) {
                throw new Exception("youtubeultra: polling timeout");
            }
            Thread.sleep(2000);
            HttpResult poll = httpGet(YOUTUBEULTRA_BASE + "/api/download/jobs/" + enc(jobId), h, 20000);
            if (poll.code != 200) {
                throw new Exception("youtubeultra poll: HTTP " + poll.code);
            }
            job = parseJsonSafe(poll.body);
        }
        if (!"ready".equals(job.optString("state"))) {
            throw new Exception("youtubeultra: " + job.optString("message", "state " + job.optString("state")));
        }

        String fileUrl = YOUTUBEULTRA_BASE + "/api/download/jobs/" + enc(jobId) + "/file";
        JSONObject out = new JSONObject();
        out.put("downloadUrl", buildProxyUrl(fileUrl, YOUTUBEULTRA_BASE + "/id/", null, false));
        out.put("quality", job.optString("quality", "HD"));
        return out;
    }

    private static String fetchYoutubeUltraMp3(String youtubeUrl) throws Exception {
        Map<String, String> h = defaultHeaders(TOOLSFORFREE_BASE + "/youtube-to-mp3");
        h.put("Content-Type", "application/json");
        h.put("Origin", TOOLSFORFREE_BASE);

        JSONObject startBody = new JSONObject()
                .put("url", youtubeUrl)
                .put("format", "mp3")
                .put("quality", 320)
                .put("permission", true);
        HttpResult start = httpPost(TOOLSFORFREE_BASE + "/api/youtube/jobs", startBody.toString(), h, 25000);
        if (start.code != 201) {
            throw new Exception("toolsforfree start: HTTP " + start.code);
        }
        JSONObject job = parseJsonSafe(start.body);
        String jobId = job.optString("id", "");
        if (jobId.isEmpty()) {
            throw new Exception("toolsforfree: job id tidak ditemukan");
        }

        for (int i = 0; i < 45; i++) {
            HttpResult poll = httpGet(TOOLSFORFREE_BASE + "/api/youtube/jobs/" + enc(jobId), h, 20000);
            JSONObject state = parseJsonSafe(poll.body);
            if ("ready".equals(state.optString("state"))) {
                break;
            }
            if ("failed".equals(state.optString("state"))) {
                throw new Exception("toolsforfree: " + state.optString("error", "convert gagal"));
            }
            if (i == 44) {
                throw new Exception("toolsforfree: polling timeout");
            }
            Thread.sleep(2000);
        }

        String downloadUrl = TOOLSFORFREE_BASE + "/api/youtube/jobs/" + enc(jobId) + "/download";
        return buildProxyUrl(downloadUrl, TOOLSFORFREE_BASE + "/youtube-to-mp3", null, false);
    }

    private static JSONObject fetchTikTok(String rawInput) throws Exception {
        String str;
        JSONObject j;
        String lastErr;
        String str2;
        String nickname;
        String uniqueId;
        String str3;
        String str4;
        JSONArray media;
        JSONArray media2;
        String[] strArr;
        String raw = rawInput.trim();
        String str5 = "views";
        String str6 = "unique_id";
        String str7 = "kind";
        String str8 = "platform";
        String str9 = "cover";
        String str10 = "tiktok";
        String str11 = "author";
        String str12 = "duration";
        if (!Pattern.compile("https?://", 2).matcher(raw).find()) {
            HttpResult r = httpGet("https://www.tikwm.com/api/feed/search?keywords=" + enc(raw) + "&count=8", tikwmHeaders("https://www.tikwm.com"), 20000);
            JSONObject j2 = parseJsonSafe(r.body);
            JSONArray videos = j2.optJSONObject("data") != null ? j2.optJSONObject("data").optJSONArray("videos") : null;
            if (videos == null || videos.length() == 0) {
                throw new Exception("Hasil pencarian TikTok tidak ditemukan.");
            }
            JSONArray items = new JSONArray();
            int i = 0;
            while (true) {
                JSONObject j3 = j2;
                if (i >= videos.length()) {
                    return new JSONObject().put(str8, str10).put(str7, "search").put("query", raw).put("items", items);
                }
                JSONObject v = videos.optJSONObject(i);
                JSONArray videos2 = videos;
                JSONObject a = v.optJSONObject("author");
                String raw2 = raw;
                String uid = a != null ? a.optString(str6, "user") : "user";
                String str13 = str6;
                String str14 = str7;
                String str15 = str8;
                String str16 = str10;
                items.put(new JSONObject().put("id", v.optString("video_id")).put("title", v.optString("title", "TikTok Video")).put("author", a != null ? a.optString("nickname", uid) : "TikTok").put("duration", formatDuration(v.optInt("duration"))).put("views", formatNumber(v.optLong("play_count"))).put("thumbnail", v.optString("cover")).put("url", "https://www.tiktok.com/@" + uid + "/video/" + v.optString("video_id")));
                i++;
                videos = videos2;
                j2 = j3;
                raw = raw2;
                str6 = str13;
                str7 = str14;
                str8 = str15;
                str10 = str16;
            }
        } else {
            String url = extractFirstUrl(raw);
            if (url.isEmpty()) {
                url = raw;
            }
            String url2 = url;
            String[] strArr2 = {"https://www.tikwm.com", "https://tikwm.com"};
            String lastErr2 = null;
            int i2 = 0;
            while (true) {
                str = str9;
                if (i2 >= 2) {
                    j = null;
                    break;
                }
                String host = strArr2[i2];
                try {
                    strArr = strArr2;
                    HttpResult r2 = httpGet(host + "/api/?url=" + enc(url2) + "&hd=1", tikwmHeaders(host), 20000);
                    JSONObject j4 = parseJsonSafe(r2.body);
                    if (j4.optInt("code", -1) == 0 && j4.optJSONObject("data") != null) {
                        j = j4.optJSONObject("data");
                        break;
                    }
                    lastErr2 = j4.optString("msg", "Respon TikWM tidak valid.");
                } catch (Exception e) {
                    strArr = strArr2;
                    lastErr2 = e.getMessage();
                }
                i2++;
                str9 = str;
                strArr2 = strArr;
            }
            if (j == null) {
                throw new Exception("Gagal mengekstrak media TikTok: " + (lastErr2 != null ? lastErr2 : "Server sibuk."));
            }
            String title = j.optString("title", "TikTok Post");
            JSONObject authorObj = j.optJSONObject("author");
            String nickname2 = authorObj != null ? authorObj.optString("nickname", "-") : "-";
            if (authorObj != null) {
                lastErr = authorObj.optString("unique_id", "");
            } else {
                lastErr = "";
            }
            String safeBase = sanitizeFilename(!title.isEmpty() ? title : lastErr, "tiktok", 50);
            JSONArray images = j.optJSONArray("images");
            JSONArray media3 = new JSONArray();
            boolean isPhoto = images != null && images.length() > 0;
            if (isPhoto) {
                int i3 = 0;
                while (true) {
                    str2 = str5;
                    str4 = str12;
                    if (i3 >= Math.min(images.length(), 12)) {
                        break;
                    }
                    String imgUrl = images.optString(i3);
                    if (imgUrl.isEmpty()) {
                        media2 = media3;
                    } else {
                        String fn = safeBase + "_slide_" + (i3 + 1) + ".jpg";
                        media2 = media3;
                        media2.put(new JSONObject().put("type", "image").put("label", "Slide " + (i3 + 1)).put("url", imgUrl).put("filename", fn).put("previewUrl", buildProxyUrl(imgUrl, "https://www.tikwm.com/", null, false)).put("proxyUrl", buildProxyUrl(imgUrl, "https://www.tikwm.com/", fn, true)));
                    }
                    i3++;
                    media3 = media2;
                    str5 = str2;
                    str12 = str4;
                    images = images;
                    str11 = str11;
                    lastErr = lastErr;
                    nickname2 = nickname2;
                }
                nickname = nickname2;
                uniqueId = lastErr;
                str3 = str11;
                media = media3;
            } else {
                str2 = "views";
                nickname = nickname2;
                uniqueId = lastErr;
                str3 = "author";
                str4 = "duration";
                media = media3;
                addTikTokVid(media, absTikwm(j.optString("hdplay")), "HD No Watermark", safeBase + ".mp4", "https://www.tikwm.com/");
                addTikTokVid(media, absTikwm(j.optString("play")), "No Watermark", safeBase + "_nowm.mp4", "https://www.tikwm.com/");
                addTikTokVid(media, absTikwm(j.optString("wmplay")), "Watermark", safeBase + "_wm.mp4", "https://www.tikwm.com/");
            }
            JSONObject musicInfo = j.optJSONObject("music_info");
            String strOptString = j.optString("music");
            if (musicInfo != null) {
                strOptString = musicInfo.optString("play", strOptString);
            }
            String audioUrl = absTikwm(strOptString);
            JSONObject audio = null;
            if (audioUrl != null && !audioUrl.isEmpty()) {
                String afn = safeBase + "_audio.mp3";
                audio = new JSONObject().put("type", "audio").put("label", (musicInfo != null ? musicInfo.optString("title", "Original Sound") : "Original Sound") + " (MP3)").put("url", audioUrl).put("filename", afn).put("previewUrl", buildProxyUrl(audioUrl, "https://www.tikwm.com/", null, false)).put("proxyUrl", buildProxyUrl(audioUrl, "https://www.tikwm.com/", afn, true));
            }
            String str17 = str4;
            JSONObject out = new JSONObject().put("platform", "tiktok").put("kind", isPhoto ? "gallery" : "single").put("provider", "tikwm").put("title", title).put(str3, (nickname + (!uniqueId.isEmpty() ? " (@" + uniqueId + ")" : "")).trim()).put(str17, j.optInt(str17) > 0 ? formatDuration(j.optInt(str17)) : "-").put("stats", new JSONObject().put(str2, formatNumber(j.optLong("play_count"))).put("likes", formatNumber(j.optLong("digg_count"))).put("comments", formatNumber(j.optLong("comment_count"))).put("shares", formatNumber(j.optLong("share_count")))).put("thumbnail", absTikwm(j.optString(str)) != null ? buildProxyUrl(absTikwm(j.optString(str)), "https://www.tikwm.com/", null, false) : JSONObject.NULL).put("sourceUrl", url2).put("media", media);
            if (audio != null) {
                out.put("audio", audio);
            }
            return out;
        }
    }

    private static void addTikTokVid(JSONArray media, String url, String label, String fn, String ref) throws Exception {
        if (url == null || url.isEmpty()) {
            return;
        }
        media.put(new JSONObject().put("type", "video").put("label", label).put("quality", label).put("url", url).put("filename", fn).put("previewUrl", buildProxyUrl(url, ref, null, false)).put("proxyUrl", buildProxyUrl(url, ref, fn, true)));
    }

    private static String absTikwm(String u) {
        if (u == null || u.trim().isEmpty()) {
            return null;
        }
        return u.startsWith("http") ? u : "https://www.tikwm.com" + u;
    }

    private static Map<String, String> tikwmHeaders(String host) {
        Map<String, String> h = defaultHeaders(host + "/");
        h.put("Origin", host);
        h.put("Accept", "application/json, text/plain, */*");
        return h;
    }

    private static JSONObject fetchInstagram(String rawInput, String mode) throws Exception {
        JSONArray list;
        String body;
        String str;
        boolean isVid;
        String str2;
        Object objValueOf;
        String input = rawInput.trim();
        if (!input.toLowerCase().contains("instagram.com")) {
            throw new Exception("Mode lookup username (@" + input.replaceFirst("^@", "") + ", mode: " + mode + ") membutuhkan modul JHICog eksternal. Gunakan URL langsung post/reel/story Instagram.");
        }
        String url = extractFirstUrl(input);
        if (url.isEmpty()) {
            url = input;
        }
        HttpResult r = httpGet("https://backend1.tioo.eu.org/igdl?url=" + enc(url), btchHeaders(), 30000);
        String body2 = r.body.trim();
        if (body2.startsWith("[")) {
            list = new JSONArray(body2);
        } else {
            JSONObject obj = parseJsonSafe(body2);
            JSONArray list2 = obj.optJSONArray("result");
            if (list2 == null) {
                list2 = obj.optJSONArray("data");
            }
            list = list2;
        }
        if (list == null || list.length() == 0) {
            throw new Exception("Media Instagram tidak ditemukan. Pastikan postingan bersifat publik.");
        }
        Set<String> seen = new HashSet<>();
        JSONArray media = new JSONArray();
        String safeBase = "instagram_" + System.currentTimeMillis();
        int i = 0;
        while (i < list.length()) {
            JSONObject it = list.optJSONObject(i);
            if (it == null) {
                body = body2;
            } else {
                String mUrl = it.optString("url", it.optString("download_url", it.optString("link", "")));
                if (mUrl.isEmpty()) {
                    body = body2;
                } else if (seen.contains(mUrl)) {
                    body = body2;
                } else {
                    seen.add(mUrl);
                    String t = it.optString("type", "").toLowerCase();
                    if (t.contains("video") || t.contains("mp4")) {
                        str = "mp4";
                        body = body2;
                    } else {
                        str = "mp4";
                        body = body2;
                        if (!mUrl.toLowerCase().contains(".mp4") && !mUrl.toLowerCase().contains("mime=video")) {
                            isVid = false;
                        }
                        if (!isVid) {
                            str = "jpg";
                        }
                        String ext = str;
                        String fn = safeBase + "_" + (media.length() + 1) + "." + ext;
                        JSONObject jSONObjectPut = new JSONObject().put("type", isVid ? "video" : "image");
                        StringBuilder sb = new StringBuilder();
                        if (isVid) {
                            str2 = "Video ";
                        } else {
                            str2 = "Foto ";
                        }
                        StringBuilder sbAppend = sb.append(str2);
                        if (list.length() > 1) {
                            objValueOf = Integer.valueOf(media.length() + 1);
                        } else {
                            objValueOf = "";
                        }
                        media.put(jSONObjectPut.put("label", sbAppend.append(objValueOf).toString()).put("url", mUrl).put("filename", fn).put("previewUrl", buildProxyUrl(mUrl, "https://www.instagram.com/", null, false)).put("proxyUrl", buildProxyUrl(mUrl, "https://www.instagram.com/", fn, true)));
                    }
                    isVid = true;
                    if (!isVid) {
                        str = "jpg";
                    }
                    String ext2 = str;
                    String fn2 = safeBase + "_" + (media.length() + 1) + "." + ext2;
                    JSONObject jSONObjectPut2 = new JSONObject().put("type", isVid ? "video" : "image");
                    StringBuilder sb2 = new StringBuilder();
                    if (isVid) {
                        str2 = "Video ";
                    } else {
                        str2 = "Foto ";
                    }
                    StringBuilder sbAppend2 = sb2.append(str2);
                    if (list.length() > 1) {
                        objValueOf = Integer.valueOf(media.length() + 1);
                    } else {
                        objValueOf = "";
                    }
                    media.put(jSONObjectPut2.put("label", sbAppend2.append(objValueOf).toString()).put("url", mUrl).put("filename", fn2).put("previewUrl", buildProxyUrl(mUrl, "https://www.instagram.com/", null, false)).put("proxyUrl", buildProxyUrl(mUrl, "https://www.instagram.com/", fn2, true)));
                }
            }
            i++;
            seen = seen;
            r = r;
            body2 = body;
            safeBase = safeBase;
        }
        if (media.length() == 0) {
            throw new Exception("Tidak ada media valid dari link Instagram tersebut.");
        }
        return new JSONObject().put("platform", "instagram").put("kind", media.length() > 1 ? "gallery" : "single").put("title", url.contains("/stories/") ? "Instagram Story" : "Instagram Media").put("author", "Instagram").put("sourceUrl", url).put("media", media);
    }

    private static JSONObject fetchTwitter(String rawUrl) throws Exception {
        String str;
        String str2;
        String html;
        Object obj;
        String str3;
        String str4;
        String str5;
        String url;
        JSONArray urls;
        String str6;
        JSONArray urls2;
        String url2;
        JSONArray media;
        String strTrim;
        Object objBuildProxyUrl;
        String str7;
        String str8 = "label";
        String url3 = "video";
        String str9 = "type";
        String str10 = ".mp4";
        String str11 = "_";
        String str12 = "";
        String str13 = "title";
        String url4 = extractFirstUrl(rawUrl);
        if (url4.isEmpty()) {
            url4 = rawUrl.trim();
        }
        String url5 = url4;
        try {
            String form = "q=" + enc(url5) + "&lang=id&cftoken=";
            Map<String, String> h = defaultHeaders("https://savetwitter.net/id3");
            obj = "X / Twitter";
            str3 = "author";
            h.put("Content-Type", "application/x-www-form-urlencoded");
            h.put("X-Requested-With", "XMLHttpRequest");
            h.put("Origin", "https://savetwitter.net");
            HttpResult r = httpPost("https://savetwitter.net/api/ajaxSearch", form, h, 25000);
            JSONObject j = parseJsonSafe(r.body);
            String html2 = j.optString("data", "");
            if (html2.isEmpty()) {
                str = "label";
                str2 = "video";
                str4 = "title";
                str5 = "media";
                url = url5;
                html = "sourceUrl";
            } else {
                String title = regexGroup(html2, "<h3>(.*?)</h3>", 32);
                strTrim = title != null ? htmlDecode(title.replaceAll("<[^>]+>", "")).trim() : "Twitter Video";
                String title2 = strTrim;
                String dur = regexGroup(html2, "<p>(\\d+:\\d+)</p>", 0);
                String thumb = regexGroup(html2, "<img src=\"([^\"]+)\"", 0);
                String safeBase = sanitizeFilename(title2, "twitter", 50);
                JSONArray media2 = new JSONArray();
                Matcher mp4m = Pattern.compile("href=\"(https://dl\\.snapcdn\\.app/get\\?token=[^\"]+)\".*?MP4\\s*\\(([^)]+)\\)", 34).matcher(html2);
                while (mp4m.find()) {
                    String mUrl = mp4m.group(1);
                    String q = mp4m.group(2).trim();
                    String fn = safeBase + "_" + q.replaceAll("\\W+", str12) + ".mp4";
                    media2.put(new JSONObject().put("type", url3).put(str8, "MP4 (" + q + ")").put("quality", q).put("url", mUrl).put("filename", fn).put("previewUrl", buildProxyUrl(mUrl, "https://savetwitter.net/", null, false)).put("proxyUrl", buildProxyUrl(mUrl, "https://savetwitter.net/", fn, true)));
                }
                str = str8;
                str2 = url3;
                str4 = str13;
                url = url5;
                html = "sourceUrl";
                str5 = "media";
                if (media2.length() > 0) {
                    objBuildProxyUrl = thumb != null ? buildProxyUrl(thumb, "https://savetwitter.net/", null, false) : JSONObject.NULL;
                    return new JSONObject().put("platform", "twitter").put("kind", "single").put(str4, title2).put(str3, obj).put("duration", dur != null ? dur : "-").put("thumbnail", objBuildProxyUrl).put(html, url).put(str5, media2);
                }
            }
        } catch (Exception e14) {
            str = "label";
            str2 = "video";
            html = "sourceUrl";
            obj = "X / Twitter";
            str3 = "author";
            str4 = "title";
            str5 = "media";
            url = url5;
        }
        JSONObject bj4 = btchGet("twitter", url);
        urls = bj4.optJSONArray("url");
        if (urls != null && urls.length() > 0) {
            String title3 = bj4.optString(str4, "Twitter Video");
            String safeBase3 = sanitizeFilename(title3, "twitter", 50);
            JSONArray media5 = new JSONArray();
            int i = 0;
            while (true) {
                str6 = str5;
                if (i >= urls.length()) {
                    break;
                }
                JSONObject entry = urls.optJSONObject(i);
                if (entry == null) {
                    urls2 = urls;
                    url2 = url;
                    media = media5;
                } else {
                    String key = entry.keys().hasNext() ? entry.keys().next() : null;
                    urls2 = urls;
                    if (key == null) {
                        url2 = url;
                        media = media5;
                    } else {
                        url2 = url;
                        String mUrl2 = entry.optString(key);
                        if (mUrl2.isEmpty()) {
                            media = media5;
                        } else {
                            String fn2 = safeBase3 + str11 + (i + 1) + str10;
                            JSONObject jSONObjectPut3 = new JSONObject().put(str9, str2).put(str, "MP4 (" + key.toUpperCase() + ")").put("url", mUrl2).put("filename", fn2).put("previewUrl", buildProxyUrl(mUrl2, null, null, false)).put("proxyUrl", buildProxyUrl(mUrl2, null, fn2, true));
                            media = media5;
                            media.put(jSONObjectPut3);
                        }
                    }
                }
                i++;
                media5 = media;
                str5 = str6;
                urls = urls2;
                url = url2;
            }
            if (media5.length() > 0) {
                return new JSONObject().put("platform", "twitter").put("kind", "single").put(str4, title3).put(str3, obj).put(html, url).put(str6, media5);
            }
        }
        throw new Exception("Gagal mengambil media dari X / Twitter. Pastikan tweet publik dan memiliki video/gambar.");
    }

    private static JSONObject fetchThreads(String rawUrl) throws Exception {
        String str;
        String str2;
        String str3;
        Set<String> seen;
        Set<String> seen2;
        JSONArray vqs;
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", MOBILE_UA);
        h.put("Accept", "application/json");
        h.put("Origin", "https://threadsvid.com");
        h.put("Referer", "https://threadsvid.com/");
        HttpResult r = httpGet("https://workers-playground-cool-wood-c008.accoutydusra.workers.dev?url=" + enc(url) + "&action=info", h, 35000);
        JSONObject j = parseJsonSafe(r.body);
        JSONObject info = j.optJSONObject("data");
        if (!j.optBoolean("success", false) || info == null) {
            throw new Exception(j.optString("message", j.optString("error", "Gagal mengambil media Threads.")));
        }
        String author = info.optString("author", "Threads User");
        String str4 = "title";
        String title = htmlDecode(info.optString("title", info.optString("description", "Threads Post"))).trim();
        String str5 = "threads";
        String safeBase = sanitizeFilename(author, "threads", 40);
        JSONArray media = new JSONArray();
        Set<String> seen3 = new HashSet<>();
        String str6 = "video";
        JSONObject vid = info.optJSONObject("video");
        JSONArray vqs2 = vid != null ? vid.optJSONArray("qualities") : null;
        String str7 = "label";
        String url2 = url;
        String url3 = "type";
        if (vqs2 == null) {
            str = "type";
            str2 = "title";
            str3 = "threads";
            seen = seen3;
        } else {
            int i = 0;
            while (true) {
                str2 = str4;
                if (i >= vqs2.length()) {
                    break;
                }
                JSONObject it = vqs2.optJSONObject(i);
                String u = it != null ? it.optString("url") : "";
                if (u.isEmpty()) {
                    vqs = vqs2;
                } else {
                    vqs = vqs2;
                    if (!seen3.contains(u)) {
                        seen3.add(u);
                        String q = it.optString("quality", "HD");
                        String fn = safeBase + "_video_" + (media.length() + 1) + ".mp4";
                        JSONObject jSONObjectPut = new JSONObject().put(url3, str6).put("label", "Video (" + q + ")").put("url", u).put("filename", fn);
                        String q2 = buildProxyUrl(u, "https://www.threads.net/", null, false);
                        media.put(jSONObjectPut.put("previewUrl", q2).put("proxyUrl", buildProxyUrl(u, "https://www.threads.net/", fn, true)));
                    }
                }
                i++;
                str4 = str2;
                vqs2 = vqs;
                str5 = str5;
                seen3 = seen3;
                str6 = str6;
                url3 = url3;
            }
            str = url3;
            str3 = str5;
            seen = seen3;
        }
        JSONObject img = info.optJSONObject("images");
        JSONArray ius = img != null ? img.optJSONArray("urls") : null;
        if (ius != null) {
            int i2 = 0;
            while (i2 < ius.length()) {
                JSONObject it2 = ius.optJSONObject(i2);
                String u2 = it2 != null ? it2.optString("url") : "";
                if (u2.isEmpty()) {
                    seen2 = seen;
                } else {
                    seen2 = seen;
                    if (!seen2.contains(u2)) {
                        seen2.add(u2);
                        String fn2 = safeBase + "_img_" + (media.length() + 1) + ".jpg";
                        media.put(new JSONObject().put(str, "image").put(str7, "Foto " + (i2 + 1)).put("url", u2).put("filename", fn2).put("previewUrl", buildProxyUrl(u2, "https://www.threads.net/", null, false)).put("proxyUrl", buildProxyUrl(u2, "https://www.threads.net/", fn2, true)));
                    }
                }
                i2++;
                str7 = str7;
                img = img;
                info = info;
                ius = ius;
                seen = seen2;
            }
        }
        if (media.length() == 0) {
            throw new Exception("Media Threads tidak ditemukan.");
        }
        return new JSONObject().put("platform", str3).put("kind", media.length() > 1 ? "gallery" : "single").put(str2, title).put("author", author).put("sourceUrl", url2).put("media", media);
    }

    private static JSONObject fetchDouyin(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        try {
            HttpResult r = httpGet("https://api.azbry.com/api/downloader/douyin?url=" + enc(url), defaultHeaders(null), 25000);
            JSONObject j = parseJsonSafe(r.body);
            JSONObject res2 = j.optJSONObject("result");
            if (j.optBoolean("status") && res2 != null) {
                String title = res2.optString("title", "Douyin Video");
                String safeBase = sanitizeFilename(title, "douyin", 50);
                JSONArray media = new JSONArray();
                String v = res2.optString("video");
                if (!v.isEmpty()) {
                    String fn = safeBase + ".mp4";
                    media.put(new JSONObject().put("type", "video").put("label", "Video Douyin").put("url", v).put("filename", fn).put("previewUrl", buildProxyUrl(v, null, null, false)).put("proxyUrl", buildProxyUrl(v, null, fn, true)));
                }
                JSONObject out = new JSONObject().put("platform", "douyin").put("kind", "single").put("title", title).put("author", "Douyin").put("sourceUrl", url).put("media", media);
                String a = res2.optString("audio");
                if (!a.isEmpty()) {
                    String afn = safeBase + ".mp3";
                    out.put("audio", new JSONObject().put("type", "audio").put("label", "Audio Douyin (MP3)").put("url", a).put("filename", afn).put("previewUrl", buildProxyUrl(a, null, null, false)).put("proxyUrl", buildProxyUrl(a, null, afn, true)));
                }
                if (media.length() > 0 || !a.isEmpty()) {
                    return out;
                }
            }
        } catch (Exception ignored) {
        }
        JSONObject bj = btchGet("douyin", url);
        JSONObject res = bj.optJSONObject("result");
        if (res != null) {
            String vid = res.optString("video");
            JSONObject l0;
            if (vid.isEmpty() && res.optJSONArray("links") != null && res.optJSONArray("links").length() > 0 && (l0 = res.optJSONArray("links").optJSONObject(0)) != null) {
                vid = l0.optString("a", l0.optString("url", ""));
            }
            if (!vid.isEmpty()) {
                String title3 = res.optString("title", "Douyin Video");
                String fn3 = sanitizeFilename(title3, "douyin", 50) + ".mp4";
                return new JSONObject().put("platform", "douyin").put("kind", "single").put("title", title3).put("author", "Douyin").put("sourceUrl", url).put("media", new JSONArray().put(new JSONObject().put("type", "video").put("label", "Video Douyin").put("url", vid).put("filename", fn3).put("previewUrl", buildProxyUrl(vid, null, null, false)).put("proxyUrl", buildProxyUrl(vid, null, fn3, true))));
            }
        }
        throw new Exception("Gagal mengambil data Douyin. Coba lagi nanti.");
    }

    private static JSONObject fetchPinterest(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        try {
            HttpResult page = httpGet("https://snappin.app/", defaultHeaders(null), 15000);
            String csrf = regexGroup(page.body, "<meta[^>]+name=\"csrf-token\"[^>]+content=\"([^\"]+)\"", 2);
            StringBuilder cookie = new StringBuilder();
            List<String> sc = page.headers.get("Set-Cookie");
            if (sc == null) {
                sc = page.headers.get("set-cookie");
            }
            if (sc != null) {
                for (String c : sc) {
                    if (cookie.length() > 0) {
                        cookie.append("; ");
                    }
                    cookie.append(c.split(";")[0]);
                }
            }
            Map<String, String> h = defaultHeaders("https://snappin.app");
            h.put("Content-Type", "application/json");
            h.put("Origin", "https://snappin.app");
            if (csrf != null) {
                h.put("x-csrf-token", csrf);
            }
            if (cookie.length() > 0) {
                h.put("Cookie", cookie.toString());
            }
            HttpResult post = httpPost("https://snappin.app/", new JSONObject().put("url", url).toString(), h, 20000);
            Matcher lm = Pattern.compile("<a[^>]+class=\"[^\"]*button[^\"]*is-success[^\"]*\"[^>]+href=\"([^\"]+)\"", 2).matcher(post.body);
            JSONArray media = new JSONArray();
            while (lm.find()) {
                String link = lm.group(1);
                if (!link.startsWith("http")) {
                    link = "https://snappin.app" + link;
                }
                boolean isVid2 = link.toLowerCase().contains(".mp4");
                String ext = isVid2 ? "mp4" : "jpg";
                String fn2 = "pinterest_" + System.currentTimeMillis() + "_" + (media.length() + 1) + "." + ext;
                media.put(new JSONObject().put("type", isVid2 ? "video" : "image").put("label", isVid2 ? "Video HD" : "Gambar " + (media.length() + 1)).put("url", link).put("filename", fn2).put("previewUrl", buildProxyUrl(link, "https://snappin.app/", null, false)).put("proxyUrl", buildProxyUrl(link, "https://snappin.app/", fn2, true)));
            }
            if (media.length() > 0) {
                return new JSONObject().put("platform", "pinterest").put("kind", media.length() > 1 ? "gallery" : "single").put("title", "Pinterest Pin").put("author", "Pinterest").put("sourceUrl", url).put("media", media);
            }
        } catch (Exception ignored) {
        }
        JSONObject bj = btchGet("pinterest", url);
        JSONObject res = bj.optJSONObject("result");
        if (res != null) {
            String mUrl = res.optString("url", res.optString("video", res.optString("image", "")));
            if (!mUrl.isEmpty()) {
                boolean isVid = mUrl.toLowerCase().contains(".mp4");
                String fn5 = "pinterest_" + System.currentTimeMillis() + "." + (isVid ? "mp4" : "jpg");
                return new JSONObject().put("platform", "pinterest").put("kind", "single").put("title", res.optString("title", "Pinterest Pin")).put("author", "Pinterest").put("sourceUrl", url).put("media", new JSONArray().put(new JSONObject().put("type", isVid ? "video" : "image").put("label", isVid ? "Video" : "Gambar").put("url", mUrl).put("filename", fn5).put("previewUrl", buildProxyUrl(mUrl, null, null, false)).put("proxyUrl", buildProxyUrl(mUrl, null, fn5, true))));
            }
        }
        throw new Exception("Gagal mengambil media Pinterest. Pastikan link pin valid dan publik.");
    }

    private static JSONObject fetchXiaohongshu(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        try {
            HttpResult r = httpGet(url, defaultHeaders(null), 20000);
            String html = r.body;
            String title2 = regexGroup(html, "<title>(.*?)</title>", 34);
            String title3 = title2 != null ? htmlDecode(title2).trim() : "Xiaohongshu Note";
            String nickname = regexGroup(html, "<meta\\s+name=\"og:title\"\\s+content=\"(.*?)\"", 2);
            if (nickname != null && nickname.contains(" - ")) {
                nickname = nickname.split(" - ")[0];
            }
            String videoUrl2 = regexGroup(html, "<meta\\s+name=\"og:video\"\\s+content=\"(.*?)\"", 2);
            String safeBase = sanitizeFilename(title3, "rednote", 45);
            JSONArray media = new JSONArray();
            if (videoUrl2 != null && !videoUrl2.isEmpty()) {
                videoUrl2 = htmlDecode(videoUrl2);
                String fn2 = safeBase + ".mp4";
                media.put(new JSONObject().put("type", "video").put("label", "Video RedNote").put("url", videoUrl2).put("filename", fn2).put("previewUrl", buildProxyUrl(videoUrl2, "https://www.xiaohongshu.com/", null, false)).put("proxyUrl", buildProxyUrl(videoUrl2, "https://www.xiaohongshu.com/", fn2, true)));
            } else {
                Matcher im = Pattern.compile("<meta\\s+name=\"og:image\"\\s+content=\"(.*?)\"", 2).matcher(html);
                while (im.find()) {
                    String img = htmlDecode(im.group(1).trim());
                    if (!img.isEmpty()) {
                        String fn = safeBase + "_" + (media.length() + 1) + ".jpg";
                        media.put(new JSONObject().put("type", "image").put("label", "Foto " + (media.length() + 1)).put("url", img).put("filename", fn).put("previewUrl", buildProxyUrl(img, "https://www.xiaohongshu.com/", null, false)).put("proxyUrl", buildProxyUrl(img, "https://www.xiaohongshu.com/", fn, true)));
                    }
                }
            }
            if (media.length() > 0) {
                return new JSONObject().put("platform", "xiaohongshu").put("kind", media.length() > 1 ? "gallery" : "single").put("title", title3).put("author", nickname != null ? nickname : "RedNote").put("sourceUrl", url).put("media", media);
            }
        } catch (Exception ignored) {
        }
        JSONObject bj = btchGet("rednote", url);
        String vid = bj.optString("video");
        if (vid.isEmpty()) {
            throw new Exception("Media tidak ditemukan di link Xiaohongshu / RedNote tersebut.");
        }
        String fn8 = "rednote_" + System.currentTimeMillis() + ".mp4";
        return new JSONObject().put("platform", "xiaohongshu").put("kind", "single").put("title", bj.optString("title", "RedNote Video")).put("author", "RedNote").put("sourceUrl", url).put("media", new JSONArray().put(new JSONObject().put("type", "video").put("label", "Video RedNote").put("url", vid).put("filename", fn8).put("previewUrl", buildProxyUrl(vid, null, null, false)).put("proxyUrl", buildProxyUrl(vid, null, fn8, true))));
    }

    private static String getScClientId(boolean force) throws Exception {
        if (cachedScClientId != null && !force) {
            return cachedScClientId;
        }
        String str = null;
        HttpResult page = httpGet("https://soundcloud.com/", defaultHeaders(null), 15000);
        Matcher sm = Pattern.compile("<script[^>]+src=\"(https://[^\"]+\\.js)\"").matcher(page.body);
        List<String> scripts = new ArrayList<>();
        while (sm.find()) {
            scripts.add(sm.group(1));
        }
        for (int i = scripts.size() - 1; i >= 0; i--) {
            try {
                HttpResult js = httpGet(scripts.get(i), defaultHeaders(str), 15000);
                Matcher cm = Pattern.compile("client_id\\s*:\\s*\"([0-9a-zA-Z]{32})\"").matcher(js.body);
                if (cm.find()) {
                    cachedScClientId = cm.group(1);
                    return cachedScClientId;
                }
                continue;
            } catch (Exception e) {
            }
        }
        throw new Exception("Gagal mengambil client_id SoundCloud.");
    }

    private static JSONObject scApi(String pathOrUrl, boolean retry) throws Exception {
        String cid = getScClientId(false);
        String sep = pathOrUrl.contains("?") ? "&" : "?";
        String full = pathOrUrl.startsWith("http") ? pathOrUrl : "https://api-v2.soundcloud.com" + pathOrUrl;
        HttpResult r = httpGet(full + sep + "client_id=" + enc(cid), defaultHeaders(null), 20000);
        if ((r.code == 401 || r.code == 403) && retry) {
            getScClientId(true);
            return scApi(pathOrUrl, false);
        }
        if (r.code >= 400) {
            throw new Exception("SoundCloud API HTTP " + r.code);
        }
        return parseJsonSafe(r.body);
    }

    private static JSONObject fetchSoundCloud(String rawUrl) throws Exception {
        JSONArray items;
        String str;
        String str2;
        String str3;
        String progUrl;
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        String url2 = url.replaceFirst("(?i)^https?://m\\.soundcloud\\.com", "https://soundcloud.com");
        if (url2.contains("on.soundcloud.com") || url2.contains("snd.sc")) {
            try {
                HttpResult red = httpGet(url2, defaultHeaders(null), 10000);
                if (red.finalUrl != null && red.finalUrl.contains("soundcloud.com")) {
                    url2 = red.finalUrl;
                }
            } catch (Exception e) {
            }
        }
        String url3 = url2.split("\\?")[0];
        JSONObject data = scApi("/resolve?url=" + enc(url3), true);
        String kind = data.optString("kind");
        String str4 = "thumbnail";
        String str5 = "username";
        String str6 = "user";
        String str7 = "platform";
        String str8 = "permalink_url";
        String str9 = "soundcloud";
        if ("track".equals(kind)) {
            JSONObject user = data.optJSONObject("user");
            String artist = user != null ? user.optString("username", "-") : "-";
            String title = data.optString("title", "SoundCloud Track");
            String thumb = data.optString("artwork_url", user != null ? user.optString("avatar_url", "") : "").replace("-large", "-t500x500");
            String str10 = "media";
            JSONObject mediaObj = data.optJSONObject("media");
            JSONArray trans = mediaObj != null ? mediaObj.optJSONArray("transcodings") : null;
            String progUrl2 = null;
            if (trans == null) {
                str = "permalink_url";
                str2 = "thumbnail";
                str3 = "media";
                progUrl = null;
            } else {
                int i = 0;
                while (true) {
                    str3 = str10;
                    if (i >= trans.length()) {
                        str = str8;
                        str2 = str4;
                        progUrl = progUrl2;
                        break;
                    }
                    JSONObject t = trans.optJSONObject(i);
                    JSONObject f = t != null ? t.optJSONObject("format") : null;
                    if (f != null) {
                        str = str8;
                        str2 = str4;
                        if ("progressive".equals(f.optString("protocol")) && f.optString("mime_type").contains("mpeg")) {
                            JSONObject streamRes = scApi(t.optString("url"), true);
                            progUrl2 = streamRes.optString("url", null);
                            if (progUrl2 != null) {
                                progUrl = progUrl2;
                                break;
                            }
                        }
                    } else {
                        str = str8;
                        str2 = str4;
                    }
                    i++;
                    str10 = str3;
                    trans = trans;
                    str8 = str;
                    str4 = str2;
                }
            }
            if (progUrl == null || progUrl.isEmpty()) {
                return new JSONObject().put("platform", "soundcloud").put("kind", "single").put("title", title).put("author", artist).put("sourceUrl", data.optString(str, url3)).put("isHlsOnly", true).put(str3, new JSONArray());
            }
            String fn = sanitizeFilename(artist + " - " + title, "soundcloud", 70) + ".mp3";
            JSONObject audio = new JSONObject().put("type", "audio").put("label", "MP3 Audio").put("url", progUrl).put("filename", fn).put("previewUrl", buildProxyUrl(progUrl, "https://soundcloud.com/", null, false)).put("proxyUrl", buildProxyUrl(progUrl, "https://soundcloud.com/", fn, true));
            return new JSONObject().put("platform", "soundcloud").put("kind", "single").put("title", title).put("author", artist).put("duration", formatDuration(Math.round(data.optLong("duration") / 1000.0f))).put(str2, thumb.isEmpty() ? JSONObject.NULL : thumb).put("sourceUrl", data.optString(str, url3)).put(str3, new JSONArray().put(audio)).put("audio", audio);
        }
        if (!"playlist".equals(kind) && !"system-playlist".equals(kind)) {
            throw new Exception("Jenis link SoundCloud belum didukung.");
        }
        JSONArray tracks = data.optJSONArray("tracks");
        if (tracks == null || tracks.length() == 0) {
            throw new Exception("Playlist SoundCloud kosong.");
        }
        JSONArray items2 = new JSONArray();
        int i2 = 0;
        while (true) {
            JSONObject data2 = data;
            String str11 = str9;
            if (i2 >= Math.min(tracks.length(), 25)) {
                return new JSONObject().put(str7, str11).put("kind", "playlist").put("title", data2.optString("title", "SoundCloud Playlist")).put("author", "SoundCloud").put("sourceUrl", data2.optString("permalink_url", url3)).put("items", items2);
            }
            JSONObject t2 = tracks.optJSONObject(i2);
            if (t2 == null) {
                items = items2;
            } else {
                JSONObject u = t2.optJSONObject(str6);
                JSONObject jSONObjectPut = new JSONObject().put("index", i2 + 1).put("title", t2.optString("title", "Track " + (i2 + 1)));
                String strOptString = u != null ? u.optString(str5, "-") : "-";
                items = items2;
                items.put(jSONObjectPut.put("author", strOptString).put("duration", formatDuration(Math.round(t2.optLong("duration") / 1000.0f))).put("thumbnail", t2.optString("artwork_url", "")).put("url", t2.optString("permalink_url", "")));
            }
            i2++;
            items2 = items;
            str5 = str5;
            data = data2;
            str9 = str11;
            tracks = tracks;
            str6 = str6;
            str7 = str7;
        }
    }

    private static JSONObject fetchSpotify(String rawInput, String mode) throws Exception {
        String dl;
        String input = rawInput.trim();
        boolean isUrl = Pattern.compile("^https?://open\\.spotify\\.com/(?:intl-[a-z]+/)?track/([A-Za-z0-9]+)", 2).matcher(input).find();
        Map<String, String> h = defaultHeaders("https://spotsaver.net/");
        h.put("Origin", "https://spotsaver.net");
        h.put("Accept", "application/json, text/plain, */*");
        if ("search".equals(mode)) {
            return spotifySearch(input, h);
        }
        String url = input;
        if (!isUrl) {
            JSONObject sr = spotifySearch(input, h);
            JSONArray items = sr.optJSONArray("items");
            if (items == null || items.length() == 0) {
                throw new Exception("Lagu Spotify tidak ditemukan.");
            }
            url = items.getJSONObject(0).optString("url");
        }
        HttpResult metaRes = httpGet("https://spotsaver.net/api/spotify/?url=" + enc(url), h, 25000);
        JSONArray spItems = parseJsonSafe(metaRes.body).optJSONArray("items");
        if (spItems == null || spItems.length() == 0) {
            throw new Exception("Track Spotify tidak ditemukan.");
        }
        JSONObject item = spItems.getJSONObject(0);
        String title = item.optString("title", "Spotify Track");
        String artist = item.optString("artist", "-");
        String cover = item.optString("cover", item.optString("image", item.optString("thumbnail", "")));
        Map<String, String> jh = new HashMap<>(h);
        jh.put("Content-Type", "application/json");
        HttpResult idRes = httpPost("https://spotsaver.net/api/get-id/", new JSONObject().put("title", title).put("artist", artist).toString(), jh, 25000);
        String videoId = parseJsonSafe(idRes.body).optString("videoId");
        if (videoId.isEmpty()) {
            throw new Exception("Video ID tidak ditemukan.");
        }
        JSONObject dlBody = new JSONObject().put("videoId", videoId).put("candidateIds", new JSONArray()).put("format", "mp3").put("title", title + " - " + artist).put("licenseKey", JSONObject.NULL);
        HttpResult dlRes = httpPost("https://spotsaver.net/api/download/", dlBody.toString(), jh, 50000);
        JSONObject d = parseJsonSafe(dlRes.body);
        String dl2 = d.optString("url", d.optString("download", d.optString("downloadUrl", d.optString("audio", ""))));
        if (dl2.isEmpty() && d.optJSONObject("result") != null) {
            dl = d.optJSONObject("result").optString("url", d.optJSONObject("result").optString("download", ""));
        } else {
            dl = dl2;
        }
        if (dl.isEmpty()) {
            throw new Exception("URL download Spotify tidak ditemukan.");
        }
        String fn = sanitizeFilename(artist + " - " + title, "spotify", 70) + ".mp3";
        JSONObject audio = new JSONObject().put("type", "audio").put("label", "MP3 Audio").put("url", dl).put("filename", fn).put("previewUrl", buildProxyUrl(dl, "https://spotsaver.net/", null, false)).put("proxyUrl", buildProxyUrl(dl, "https://spotsaver.net/", fn, true));
        return new JSONObject().put("platform", "spotify").put("kind", "single").put("title", title).put("author", artist).put("album", item.optString("album", "-")).put("duration", item.optString("duration", "-")).put("thumbnail", cover.isEmpty() ? JSONObject.NULL : cover).put("sourceUrl", url).put("media", new JSONArray().put(audio)).put("audio", audio);
    }

    private static JSONObject spotifySearch(String query, Map<String, String> h) throws Exception {
        HttpResult r = httpGet("https://spotmp3.net/api/v1/search?q=" + enc(query), h, 25000);
        JSONArray sections = parseJsonSafe(r.body).optJSONArray("sections");
        JSONArray tracks = null;
        if (sections != null) {
            for (int i = 0; i < sections.length(); i++) {
                JSONObject s = sections.optJSONObject(i);
                if (s != null && "track".equals(s.optString("type"))) {
                    tracks = s.optJSONArray("items");
                    break;
                }
            }
        }
        if (tracks == null || tracks.length() == 0) {
            throw new Exception("Lagu Spotify tidak ditemukan.");
        }
        JSONArray items = new JSONArray();
        for (int i2 = 0; i2 < Math.min(tracks.length(), 10); i2++) {
            JSONObject t = tracks.optJSONObject(i2);
            String tid = t.optString("id");
            String str = "";
            JSONObject jSONObjectPut = new JSONObject().put("id", tid).put("title", t.optString("title", "-")).put("author", t.optString("subtitle", "-")).put("album", t.optString("album", "-")).put("duration", formatDuration(Math.round(t.optLong("duration_ms") / 1000.0f))).put("thumbnail", t.optString("cover", t.optString("image", "")));
            if (!tid.isEmpty()) {
                str = "https://open.spotify.com/track/" + tid;
            }
            items.put(jSONObjectPut.put("url", t.optString("url", str)));
        }
        return new JSONObject().put("platform", "spotify").put("kind", "search").put("query", query).put("items", items);
    }

    private static JSONObject fetchMediaFire(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        try {
            HttpResult r = httpGet(url, defaultHeaders("https://www.mediafire.com/"), 20000);
            String html = r.body;
            String dl2 = regexGroup(html, "id=\"download_link\"[^>]*>.*?<a[^>]+href=\"([^\"]+)\"", 34);
            if (dl2 == null) {
                dl2 = regexGroup(html, "class=\"input popsok\"[^>]+href=\"([^\"]+)\"", 2);
            }
            if (dl2 != null && !dl2.isEmpty()) {
                String name = regexGroup(html, "class=\"dl-btn-label\"[^>]*>([^<]+)<", 2);
                String name2 = name != null ? name.trim() : "mediafire_file";
                String size = regexGroup(html, "\\((\\d+(?:\\.\\d+)?\\s*(?:KB|MB|GB|B))\\)", 2);
                String ext = dl2.contains(".") ? dl2.substring(dl2.lastIndexOf(46) + 1).split("\\?")[0] : "bin";
                if (!name2.contains(".")) {
                    name2 = name2 + "." + ext;
                }
                return new JSONObject()
                        .put("platform", "mediafire")
                        .put("kind", "file")
                        .put("title", name2)
                        .put("author", "MediaFire")
                        .put("sourceUrl", url)
                        .put("file", new JSONObject()
                                .put("name", name2)
                                .put("size", size != null ? size : "-")
                                .put("type", ext.toUpperCase())
                                .put("ext", ext)
                                .put("directUrl", dl2)
                                .put("proxyUrl", buildProxyUrl(dl2, "https://www.mediafire.com/", name2, true)))
                        .put("media", new JSONArray());
            }
        } catch (Exception ignored) {
        }
        JSONObject bj = btchGet("mediafire", url);
        JSONObject res = bj.optJSONObject("result");
        if (res == null) {
            res = bj;
        }
        String dl = res.optString("link", res.optString("url", ""));
        if (!dl.isEmpty()) {
            String name5 = res.optString("filename", res.optString("title", "mediafire_file"));
            return new JSONObject()
                    .put("platform", "mediafire")
                    .put("kind", "file")
                    .put("title", name5)
                    .put("author", "MediaFire")
                    .put("sourceUrl", url)
                    .put("file", new JSONObject()
                            .put("name", name5)
                            .put("size", res.optString("filesize", "-"))
                            .put("type", res.optString("filetype", "-"))
                            .put("directUrl", dl)
                            .put("proxyUrl", buildProxyUrl(dl, null, name5, true)))
                    .put("media", new JSONArray());
        }
        throw new Exception("Link download MediaFire tidak ditemukan atau file sudah dihapus.");
    }

    private static JSONObject fetchTeraBox(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        try {
            HttpResult r = httpGet("https://teraboxdownloader.com/api/get-info?url=" + enc(url), defaultHeaders(null), 20000);
            JSONObject j = parseJsonSafe(r.body);
            JSONObject item = null;
            if (j.optJSONArray("list") != null && j.optJSONArray("list").length() > 0) {
                item = j.optJSONArray("list").optJSONObject(0);
            } else if (j.optJSONObject("result") != null) {
                item = j.optJSONObject("result");
            }
            if (item != null) {
                String dl = item.optString("download_url", item.optString("dlink", item.optString("direct_link", "")));
                if (!dl.isEmpty()) {
                    String name = item.optString("file_name", item.optString("server_filename", "terabox_file"));
                    return new JSONObject().put("platform", "terabox").put("kind", "file").put("title", name).put("author", "TeraBox").put("sourceUrl", url).put("file", new JSONObject().put("name", name).put("size", item.optString("file_size", "-")).put("type", "File").put("directUrl", dl).put("proxyUrl", buildProxyUrl(dl, null, name, true))).put("media", new JSONArray());
                }
            }
        } catch (Exception e) {
        }
        throw new Exception("Resolver TeraBox publik sedang tidak merespons. Coba beberapa saat lagi.");
    }

    private static JSONObject fetchCapCut(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        JSONObject j = btchGet("capcut", url);
        String v = j.optString("originalVideoUrl", j.optString("video", ""));
        if (v.isEmpty() && j.optJSONObject("result") != null) {
            v = j.optJSONObject("result").optString("originalVideoUrl", "");
        }
        if (v.isEmpty()) {
            throw new Exception("Gagal mengambil video CapCut. Coba link lain.");
        }
        String title = j.optString("title", "CapCut Video");
        String fn = sanitizeFilename(title, "capcut", 50) + ".mp4";
        return new JSONObject().put("platform", "capcut").put("kind", "single").put("title", title).put("author", "CapCut").put("sourceUrl", url).put("media", new JSONArray().put(new JSONObject().put("type", "video").put("label", "Video CapCut").put("url", v).put("filename", fn).put("previewUrl", buildProxyUrl(v, "https://www.capcut.com/", null, false)).put("proxyUrl", buildProxyUrl(v, "https://www.capcut.com/", fn, true))));
    }

    private static JSONObject fetchCocoFun(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        JSONObject j = btchGet("cocofun", url);
        JSONObject res = j.optJSONObject("result");
        if (res == null) {
            res = j;
        }
        String noWm = res.optString("no_watermark", "");
        String wm = res.optString("watermark", "");
        if (noWm.isEmpty() && wm.isEmpty()) {
            throw new Exception("Gagal mengambil video CocoFun.");
        }
        String title = res.optString("topic", "CocoFun Video");
        String safeBase = sanitizeFilename(title, "cocofun", 50);
        JSONArray media = new JSONArray();
        if (!noWm.isEmpty()) {
            media.put(new JSONObject().put("type", "video").put("label", "No Watermark").put("url", noWm).put("filename", safeBase + ".mp4").put("previewUrl", buildProxyUrl(noWm, null, null, false)).put("proxyUrl", buildProxyUrl(noWm, null, safeBase + ".mp4", true)));
        }
        if (!wm.isEmpty() && !wm.equals(noWm)) {
            media.put(new JSONObject().put("type", "video").put("label", "Watermark").put("url", wm).put("filename", safeBase + "_wm.mp4").put("previewUrl", buildProxyUrl(wm, null, null, false)).put("proxyUrl", buildProxyUrl(wm, null, safeBase + "_wm.mp4", true)));
        }
        return new JSONObject().put("platform", "cocofun").put("kind", "single").put("title", title).put("author", "CocoFun").put("sourceUrl", url).put("media", media);
    }

    private static JSONObject fetchSnackVideo(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        JSONObject j = btchGet("snackvideo", url);
        JSONObject res = j.optJSONObject("result");
        if (res == null) {
            res = j;
        }
        String v = res.optString("videoUrl", res.optString("url", ""));
        if (v.isEmpty()) {
            throw new Exception("Gagal mengambil video SnackVideo.");
        }
        String title = res.optString("title", "SnackVideo");
        String fn = sanitizeFilename(title, "snackvideo", 50) + ".mp4";
        return new JSONObject().put("platform", "snackvideo").put("kind", "single").put("title", title).put("author", "SnackVideo").put("sourceUrl", url).put("media", new JSONArray().put(new JSONObject().put("type", "video").put("label", "Video SnackVideo").put("url", v).put("filename", fn).put("previewUrl", buildProxyUrl(v, "https://www.snackvideo.com/", null, false)).put("proxyUrl", buildProxyUrl(v, "https://www.snackvideo.com/", fn, true))));
    }

    private static JSONObject fetchLikee(String rawUrl) throws Exception {
        String url = extractFirstUrl(rawUrl);
        if (url.isEmpty()) {
            url = rawUrl.trim();
        }
        JSONObject j = btchGet("aio", url);
        JSONArray medias = j.optJSONArray("medias");
        if (medias == null && j.optJSONObject("result") != null) {
            medias = j.optJSONObject("result").optJSONArray("medias");
        }
        JSONArray out = new JSONArray();
        if (medias != null) {
            for (int i = 0; i < medias.length() && out.length() < 3; i++) {
                JSONObject m = medias.optJSONObject(i);
                if (m != null) {
                    String v = m.optString("url");
                    if (!v.isEmpty()) {
                        String fn = "likee_" + System.currentTimeMillis() + "_" + (i + 1) + ".mp4";
                        out.put(new JSONObject().put("type", "video").put("label", m.optString("quality", "Video " + (i + 1))).put("url", v).put("filename", fn).put("previewUrl", buildProxyUrl(v, null, null, false)).put("proxyUrl", buildProxyUrl(v, null, fn, true)));
                    }
                }
            }
        }
        if (out.length() == 0) {
            throw new Exception("Gagal mengambil video Likee. Coba link lain.");
        }
        return new JSONObject().put("platform", "likee").put("kind", "single").put("title", j.optString("title", "Likee Video")).put("author", "Likee").put("sourceUrl", url).put("media", out);
    }

    private static JSONObject btchGet(String endpoint, String url) throws Exception {
        Exception last = null;
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                HttpResult r = httpGet(BTCH_BASE + "/" + endpoint + "?url=" + enc(url), btchHeaders(), 20000);
                if (r.code == 0 || r.code >= 500) {
                    throw new Exception("backend1.tioo.eu.org/" + endpoint + ": HTTP " + r.code
                            + " (provider cadangan mungkin sedang down)");
                }
                if (r.code >= 400) {
                    throw new Exception("backend1.tioo.eu.org/" + endpoint + ": HTTP " + r.code);
                }
                return parseJsonSafe(r.body);
            } catch (Exception e) {
                last = e;
                if (attempt < 2) {
                    try {
                        Thread.sleep(800);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }
        throw last;
    }

    private static Map<String, String> btchHeaders() {
        Map<String, String> h = new HashMap<>();
        h.put("Content-Type", "application/json");
        h.put("User-Agent", "btch/5.0.0");
        h.put("X-Client-Version", BTCH_VER);
        return h;
    }

    private static Map<String, String> defaultHeaders(String referer) {
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", DESKTOP_UA);
        h.put("Accept", "*/*");
        if (referer != null && !referer.isEmpty()) {
            h.put("Referer", referer);
        }
        return h;
    }

    private static HttpResult httpGet(String urlStr, Map<String, String> headers, int timeoutMs) throws Exception {
        URL u = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) u.openConnection();
        conn.setRequestMethod("GET");
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        int code = conn.getResponseCode();
        InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
        String body = readStream(is);
        return new HttpResult(code, body, conn.getHeaderFields(), conn.getURL().toString());
    }

    private static HttpResult httpPostJson(String urlStr, String json, Map<String, String> extraHeaders, int timeoutMs) throws Exception {
        Map<String, String> h = defaultHeaders(null);
        h.put("Content-Type", "application/json");
        if (extraHeaders != null) {
            h.putAll(extraHeaders);
        }
        return httpPost(urlStr, json, h, timeoutMs);
    }

    private static HttpResult httpPost(String urlStr, String payload, Map<String, String> headers, int timeoutMs) throws Exception {
        URL u = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) u.openConnection();
        conn.setRequestMethod("POST");
        conn.setDoOutput(true);
        conn.setInstanceFollowRedirects(true);
        conn.setConnectTimeout(timeoutMs);
        conn.setReadTimeout(timeoutMs);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) {
                conn.setRequestProperty(e.getKey(), e.getValue());
            }
        }
        OutputStream os = conn.getOutputStream();
        try {
            os.write(payload.getBytes(StandardCharsets.UTF_8));
            if (os != null) {
                os.close();
            }
            int code = conn.getResponseCode();
            InputStream is = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readStream(is);
            return new HttpResult(code, body, conn.getHeaderFields(), conn.getURL().toString());
        } catch (Throwable th) {
            if (os != null) {
                try {
                    os.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
            }
            throw th;
        }
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        while (true) {
            try {
                String line = br.readLine();
                if (line != null) {
                    sb.append(line).append('\n');
                } else {
                    br.close();
                    return sb.toString();
                }
            } catch (Throwable th) {
                try {
                    br.close();
                } catch (Throwable th2) {
                    th.addSuppressed(th2);
                }
                throw th;
            }
        }
    }

    private static JSONObject parseJsonSafe(String s) {
        try {
            return new JSONObject(s);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    public static String buildProxyUrl(String targetUrl, String referer, String filename, boolean download) {
        StringBuilder sb = new StringBuilder("/api/proxy?url=").append(enc(targetUrl));
        if (filename != null && !filename.isEmpty()) {
            sb.append("&name=").append(enc(filename));
        }
        if (referer != null && !referer.isEmpty()) {
            sb.append("&referer=").append(enc(referer));
        }
        if (download) {
            sb.append("&download=1");
        }
        return sb.toString();
    }

    public static String getQueryParam(String query, String key) {
        if (query == null || query.isEmpty()) {
            return "";
        }
        for (String pair : query.split("&")) {
            int idx = pair.indexOf(61);
            if (idx > 0 && pair.substring(0, idx).equals(key)) {
                try {
                    return URLDecoder.decode(pair.substring(idx + 1), "UTF-8");
                } catch (Exception e) {
                    return pair.substring(idx + 1);
                }
            }
        }
        return "";
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String extractFirstUrl(String text) {
        if (text == null) {
            return "";
        }
        Matcher m = Pattern.compile("https?://[^\\s\"'<>]+", 2).matcher(text);
        return m.find() ? m.group(0).replaceAll("[)\\]>.,]+$", "") : "";
    }

    private static String regexGroup(String text, String pattern, int flags) {
        if (text == null) {
            return null;
        }
        Matcher m = Pattern.compile(pattern, flags).matcher(text);
        if (m.find()) {
            return m.group(1);
        }
        return null;
    }

    private static String sanitizeFilename(String name, String fallback, int maxLen) {
        String c = (name == null ? fallback : name).replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "").replaceAll("\\s+", " ").trim();
        if (c.isEmpty()) {
            c = fallback;
        }
        return c.length() > maxLen ? c.substring(0, maxLen) : c;
    }

    private static String formatDuration(int sec) {
        if (sec <= 0) {
            return "-";
        }
        int h = sec / 3600;
        int m = (sec % 3600) / 60;
        int s = sec % 60;
        return h > 0 ? String.format("%d:%02d:%02d", Integer.valueOf(h), Integer.valueOf(m), Integer.valueOf(s)) : String.format("%d:%02d", Integer.valueOf(m), Integer.valueOf(s));
    }

    private static String formatNumber(long n) {
        return String.format(Locale.forLanguageTag("id-ID"), "%,d", Long.valueOf(n));
    }

    private static String htmlDecode(String s) {
        return s == null ? "" : s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&#x27;", "'");
    }

    private static String unescapeJsonString(String s) {
        return s == null ? "" : s.replace("\\\"", "\"").replace("\\\\", "\\").replace("\\n", " ").replace("\\/", "/");
    }
}
