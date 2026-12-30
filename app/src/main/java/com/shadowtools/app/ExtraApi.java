package com.shadowtools.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Compact API backend for Viu Premium (viuakun.js), AM Bulk (multiakunam.js),
 * and AM Preset Finder (amfinder2.js).
 */
public final class ExtraApi {
    private static final String VIU_API = "https://viu.interflazz.my.id/?action=account";
    private static final String TEMP_API = "https://tempmail-donz.vercel.app/api";
    public static final String TEMP_WEB = "https://tempmail-donz.vercel.app";
    public static final String AM_TUTORIAL = "https://kageno95.github.io/tutorial.html";
    private static final String AM_BASE = "https://am.zervida.my.id/api/amprem";
    private static final String TT_BASE = "https://www.tiktok.com";
    private static final String MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/139.0.0.0 Mobile Safari/537.36";

    private static final Pattern HEX32 = Pattern.compile("\\b([a-f0-9]{32})\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern DEV_FLAG = Pattern.compile("(?:--device|-d)\\s+([a-f0-9]{32})", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRESET_RE = Pattern.compile(
            "https?://(?:www\\.)?(?:alightcreative\\.com/am/share/|alight\\.link/)[^\\s'\"><]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern MAGIC_RE = Pattern.compile(
            "href=['\"]([^'\"]+alight-creative\\.firebaseapp\\.com[^'\"]+)['\"]", Pattern.CASE_INSENSITIVE);
    private static final Pattern TT_ID_RE = Pattern.compile("(?:video|photo|v)/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern TT_ID_FALLBACK = Pattern.compile("(\\d{15,22})");
    private static final Pattern TT_REHYDRATE = Pattern.compile(
            "<script[^>]+id=[\"']__UNIVERSAL_DATA_FOR_REHYDRATION__[\"'][^>]*>(.*?)</script>",
            Pattern.DOTALL | Pattern.CASE_INSENSITIVE);

    public interface StatusCb {
        void onStatus(String message);
    }

    public static class BulkResult {
        public boolean ok;
        public String email;
        public String inbox;
        public String error;
    }

    private ExtraApi() {}

    // ===================== VIU PREMIUM (viuakun.js) =====================
    public static String resolveDeviceId(String raw) {
        String s = raw == null ? "" : raw.trim();
        Matcher fm = DEV_FLAG.matcher(s);
        if (fm.find()) return fm.group(1).toLowerCase(Locale.US);
        Matcher hm = HEX32.matcher(s);
        if (hm.find()) return hm.group(1).toLowerCase(Locale.US);
        if (!s.isEmpty()) return md5Hex(s);
        byte[] buf = new byte[16];
        new SecureRandom().nextBytes(buf);
        return toHex(buf);
    }

    public static JSONObject fetchViuAccount(String rawSeedOrId) throws Exception {
        String deviceId = resolveDeviceId(rawSeedOrId);
        Map<String, String> h = baseHeaders("https://viu.interflazz.my.id/", "https://viu.interflazz.my.id");
        String body = new JSONObject().put("device_id", deviceId).toString();
        HttpRes res = request("POST", VIU_API, body, h, 20000);
        if (res.code < 200 || res.code >= 300) {
            throw new Exception("HTTP " + res.code + " dari server Viu.");
        }
        JSONObject j = parseJson(res.body);
        if (!j.optBoolean("success", false)) {
            throw new Exception(j.optString("message", "Gagal mengambil akun VIU."));
        }
        JSONObject acc = j.optJSONObject("account");
        return new JSONObject()
                .put("device_id", j.optString("device_id", deviceId))
                .put("is_new", j.optBoolean("is_new", false))
                .put("message", j.optString("message", "OK"))
                .put("email", acc != null ? acc.optString("email", "-") : "-")
                .put("password", acc != null ? acc.optString("password", "-") : "-")
                .put("fetched_at", fmtWib(System.currentTimeMillis()));
    }

    // ===================== AM BULK (multiakunam.js) =====================
    public static BulkResult claimAmBulkOne(AtomicBoolean cancelled, StatusCb cb) {
        BulkResult r = new BulkResult();
        try {
            Map<String, String> h = baseHeaders(null, null);
            cb.onStatus("Membuat email sementara...");
            HttpRes mailRes = request("POST", TEMP_API + "/create", "{}", h, 30000);
            JSONObject mailJson = parseJson(mailRes.body);
            if (!mailJson.optBoolean("success", false) || mailJson.optString("email").isEmpty()) {
                throw new Exception("Gagal membuat email sementara");
            }
            r.email = mailJson.getString("email");
            r.inbox = TEMP_WEB + "/" + r.email;
            if (cancelled.get()) throw new Exception("Dibatalkan pengguna");

            cb.onStatus("Mengirim magic link ke " + r.email + "...");
            HttpRes linkRes = request("POST", AM_BASE + "/link", new JSONObject().put("email", r.email).toString(), h, 30000);
            JSONObject linkJson = parseJson(linkRes.body);
            if ("premium".equalsIgnoreCase(linkJson.optString("status"))) {
                r.ok = true;
                return r;
            }
            if (!linkJson.optString("error").isEmpty()) throw new Exception(linkJson.getString("error"));

            String encoded = URLEncoder.encode(r.email, "UTF-8");
            String magic = null;
            for (int i = 1; i <= 20; i++) {
                if (cancelled.get()) throw new Exception("Dibatalkan pengguna");
                cb.onStatus("Menunggu inbox magic link (" + i + "/20)...");
                try {
                    HttpRes inRes = request("GET", TEMP_API + "/inbox/" + encoded, null, h, 20000);
                    JSONArray arr = new JSONArray(inRes.body.trim().isEmpty() ? "[]" : inRes.body);
                    for (int k = 0; k < arr.length(); k++) {
                        JSONObject mail = arr.optJSONObject(k);
                        if (mail == null) continue;
                        Matcher m = MAGIC_RE.matcher(mail.optString("body_html", ""));
                        if (m.find()) { magic = m.group(1); break; }
                    }
                    if (magic != null) break;
                } catch (Exception ignored) {}
                Thread.sleep(3000);
            }
            if (magic == null) throw new Exception("Magic link tidak ditemukan (timeout)");

            cb.onStatus("Mengklaim Alight Motion Premium...");
            JSONObject payload = new JSONObject().put("email", r.email).put("link", magic);
            HttpRes claimRes = request("POST", AM_BASE + "/claim", payload.toString(), h, 60000);
            JSONObject claimJson = parseJson(claimRes.body);
            if ("premium".equalsIgnoreCase(claimJson.optString("status"))) {
                r.ok = true;
            } else {
                throw new Exception(claimJson.optString("error", "Klaim belum berhasil"));
            }
        } catch (Exception e) {
            r.error = e.getMessage() != null ? e.getMessage() : "Gagal memproses akun";
        }
        return r;
    }

    // ===================== AM FINDER (amfinder2.js) =====================
    public static JSONObject findAmPresets(String input, StatusCb cb) throws Exception {
        Matcher um = Pattern.compile("https?://[^\\s]+", Pattern.CASE_INSENSITIVE).matcher(input == null ? "" : input);
        if (!um.find()) throw new Exception("Link TikTok tidak ditemukan.");
        String url = um.group(0).replaceAll("[),.!?]+$", "").trim();

        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", MOBILE_UA);
        h.put("Accept", "application/json, text/plain, text/html, */*");
        h.put("Referer", TT_BASE + "/");

        if (Pattern.compile("vt\\.tiktok\\.com|vm\\.tiktok\\.com|/t/", Pattern.CASE_INSENSITIVE).matcher(url).find()) {
            cb.onStatus("Membuka tautan pendek TikTok...");
            HttpRes r = request("GET", url, null, h, 25000);
            if (r.finalUrl != null && !r.finalUrl.isEmpty()) url = r.finalUrl;
        }

        Matcher idm = TT_ID_RE.matcher(url);
        if (!idm.find()) idm = TT_ID_FALLBACK.matcher(url);
        if (!idm.find()) throw new Exception("ID video tidak ditemukan. Pastikan link TikTok valid.");
        String id = idm.group(1);

        JSONObject meta = new JSONObject().put("id", id).put("author", "-").put("views", 0).put("likes", 0).put("comments", 0);
        try {
            cb.onStatus("Mengambil info video...");
            HttpRes page = request("GET", TT_BASE + "/@_/video/" + id, null, h, 20000);
            Matcher sm = TT_REHYDRATE.matcher(page.body);
            if (sm.find()) {
                JSONObject scope = parseJson(sm.group(1)).optJSONObject("__DEFAULT_SCOPE__");
                JSONObject detail = scope != null ? scope.optJSONObject("webapp.video-detail") : null;
                if (detail == null && scope != null) detail = scope.optJSONObject("webapp.reflow.video.detail");
                JSONObject v = detail != null && detail.optJSONObject("itemInfo") != null
                        ? detail.optJSONObject("itemInfo").optJSONObject("itemStruct") : null;
                if (v != null) {
                    JSONObject a = v.optJSONObject("author");
                    JSONObject st = v.optJSONObject("stats");
                    meta.put("id", v.optString("id", id))
                            .put("author", (a != null ? a.optString("nickname", "-") : "-") +
                                    " (@" + (a != null ? a.optString("uniqueId", "-") : "-") + ")")
                            .put("views", st != null ? st.optLong("playCount") : 0)
                            .put("likes", st != null ? st.optLong("diggCount") : 0)
                            .put("comments", st != null ? st.optLong("commentCount") : 0);
                }
            }
        } catch (Exception ignored) {}

        Set<String> seen = new HashSet<>();
        JSONArray presets = new JSONArray();
        long cursor = 0;
        int mainScanned = 0, replyScanned = 0;
        boolean hasMore = true;

        while (hasMore && mainScanned < 100) {
            cb.onStatus("Memindai komentar (" + mainScanned + "/100)...");
            String api = TT_BASE + "/api/comment/list/?aid=1988&app_language=id&app_name=tiktok_web&aweme_id="
                    + id + "&count=50&cursor=" + cursor;
            JSONObject data = parseJson(request("GET", api, null, h, 20000).body);
            JSONArray list = data.optJSONArray("comments");
            if (list == null || list.length() == 0) break;

            for (int i = 0; i < list.length() && mainScanned < 100; i++) {
                JSONObject k = list.optJSONObject(i);
                if (k == null) continue;
                mainScanned++;
                String uname = k.optJSONObject("user") != null ? k.optJSONObject("user").optString("unique_id", "unknown") : "unknown";
                collectPresets(k.optString("text", ""), "@" + uname, "Komentar Utama",
                        k.optLong("digg_count"), k.optLong("create_time"), seen, presets);

                if (k.optInt("reply_comment_total", 0) > 0 && replyScanned < 300) {
                    long rCur = 0;
                    boolean rMore = true;
                    while (rMore && replyScanned < 300) {
                        String rApi = TT_BASE + "/api/comment/list/reply/?aid=1988&app_language=id&app_name=tiktok_web&item_id="
                                + id + "&comment_id=" + k.optString("cid") + "&count=20&cursor=" + rCur;
                        JSONObject rd = parseJson(request("GET", rApi, null, h, 20000).body);
                        JSONArray rl = rd.optJSONArray("comments");
                        if (rl == null || rl.length() == 0) break;
                        for (int j = 0; j < rl.length() && replyScanned < 300; j++) {
                            JSONObject b = rl.optJSONObject(j);
                            if (b == null) continue;
                            replyScanned++;
                            String bu = b.optJSONObject("user") != null ? b.optJSONObject("user").optString("unique_id", "unknown") : "unknown";
                            collectPresets(b.optString("text", ""), "@" + bu, "Balasan @" + uname,
                                    b.optLong("digg_count"), b.optLong("create_time"), seen, presets);
                        }
                        rMore = rd.optBoolean("has_more", false);
                        long next = rd.optLong("cursor", rCur);
                        if (next == rCur) break;
                        rCur = next;
                    }
                }
            }
            hasMore = data.optBoolean("has_more", false);
            long next = data.optLong("cursor", cursor);
            if (next == cursor) break;
            cursor = next;
        }

        return new JSONObject()
                .put("meta", meta)
                .put("main_scanned", mainScanned)
                .put("reply_scanned", replyScanned)
                .put("presets", presets);
    }

    private static void collectPresets(String text, String author, String source,
                                       long likes, long tsSec, Set<String> seen, JSONArray out) throws Exception {
        Matcher m = PRESET_RE.matcher(text);
        while (m.find()) {
            String url = m.group(0).replaceAll("[),.!?]+$", "");
            if (seen.add(url)) {
                out.put(new JSONObject()
                        .put("url", url)
                        .put("author", author)
                        .put("source", source)
                        .put("likes", fmtNum(likes))
                        .put("date", tsSec > 0 ? fmtWib(tsSec * 1000L) : "-"));
            }
        }
    }

    // ===================== HELPERS =====================
    private static class HttpRes {
        final int code;
        final String body;
        final String finalUrl;
        HttpRes(int code, String body, String finalUrl) {
            this.code = code;
            this.body = body;
            this.finalUrl = finalUrl;
        }
    }

    private static Map<String, String> baseHeaders(String referer, String origin) {
        Map<String, String> h = new HashMap<>();
        h.put("User-Agent", MOBILE_UA);
        h.put("Accept", "application/json, text/plain, */*");
        h.put("Content-Type", "application/json");
        if (referer != null) h.put("Referer", referer);
        if (origin != null) h.put("Origin", origin);
        return h;
    }

    private static HttpRes request(String method, String urlStr, String body, Map<String, String> headers, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(urlStr).openConnection();
        c.setRequestMethod(method);
        c.setInstanceFollowRedirects(true);
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        if (headers != null) {
            for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
        }
        if (body != null && ("POST".equals(method) || "PUT".equals(method))) {
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = c.getResponseCode();
        InputStream is = code >= 400 ? c.getErrorStream() : c.getInputStream();
        StringBuilder sb = new StringBuilder();
        if (is != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) sb.append(line).append('\n');
            }
        }
        return new HttpRes(code, sb.toString(), c.getURL().toString());
    }

    private static JSONObject parseJson(String s) {
        try { return new JSONObject(s); } catch (Exception e) { return new JSONObject(); }
    }

    private static String md5Hex(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            return toHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return String.format(Locale.US, "%032x", s.hashCode());
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b));
        return sb.toString();
    }

    public static String fmtNum(long n) {
        return NumberFormat.getIntegerInstance(new Locale("id", "ID")).format(n);
    }

    public static String fmtWib(long ms) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy HH:mm 'WIB'", new Locale("id", "ID"));
        sdf.setTimeZone(TimeZone.getTimeZone("Asia/Jakarta"));
        return sdf.format(new Date(ms));
    }
}
