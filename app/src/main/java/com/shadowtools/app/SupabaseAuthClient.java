package com.shadowtools.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Lightweight direct Supabase Auth + PostgREST client for Android (zero extra dependencies).
 *
 * Security notes:
 * - Only stores the public Supabase Project URL (HTTPS-only) and publishable Anon Key.
 * - Never embeds a service_role key in the APK.
 * - Role checks and admin updates are enforced by Supabase Row-Level Security (supabase_setup.sql).
 * - Supports OAuth (Google, GitHub, Facebook) returning directly via {@code shadowtools://auth/callback}.
 */
public final class SupabaseAuthClient {

    public static final String REDIRECT_URI = "shadowtools://auth/callback";

    private static final String PREFS_NAME = "shadow_tools_supabase_v1";
    private static final String KEY_URL = "supabase_url";
    private static final String KEY_ANON_KEY = "supabase_anon_key";
    private static final String KEY_ACCESS_TOKEN = "access_token";
    private static final String KEY_REFRESH_TOKEN = "refresh_token";

    private static final int TIMEOUT_MS = 12_000;

    public static final class Result {
        public final boolean ok;
        public final String message;
        public final AuthManager.UserRecord user;
        public final String accessToken;

        private Result(boolean ok, String message, AuthManager.UserRecord user, String accessToken) {
            this.ok = ok;
            this.message = message;
            this.user = user;
            this.accessToken = accessToken;
        }

        static Result ok(String message, AuthManager.UserRecord user, String accessToken) {
            return new Result(true, message, user, accessToken);
        }

        static Result fail(String message) {
            return new Result(false, message, null, null);
        }
    }

    private final SharedPreferences prefs;

    public SupabaseAuthClient(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public String getUrl() {
        String u = prefs.getString(KEY_URL, "");
        return u == null ? "" : u.trim().replaceAll("/+$", "");
    }

    public String getAnonKey() {
        String k = prefs.getString(KEY_ANON_KEY, "");
        return k == null ? "" : k.trim();
    }

    public boolean isConfigured() {
        return isValidHttpsUrl(getUrl()) && getAnonKey().length() >= 20;
    }

    public String getAccessToken() {
        String t = prefs.getString(KEY_ACCESS_TOKEN, "");
        return t == null ? "" : t.trim();
    }

    public AuthManager.AuthResult saveConfig(String rawUrl, String rawAnonKey) {
        String url = rawUrl == null ? "" : rawUrl.trim().replaceAll("/+$", "");
        String anonKey = rawAnonKey == null ? "" : rawAnonKey.trim();

        if (url.isEmpty() && anonKey.isEmpty()) {
            prefs.edit().remove(KEY_URL).remove(KEY_ANON_KEY).apply();
            return AuthManager.AuthResult.success("Konfigurasi Supabase dikosongkan.", null);
        }
        if (!isValidHttpsUrl(url)) {
            return AuthManager.AuthResult.fail("Supabase URL wajib diawali https:// (contoh: https://xxxx.supabase.co).");
        }
        if (anonKey.length() < 20) {
            return AuthManager.AuthResult.fail("Supabase Anon Key tidak valid (terlalu pendek).");
        }
        prefs.edit()
                .putString(KEY_URL, url)
                .putString(KEY_ANON_KEY, anonKey)
                .apply();
        return AuthManager.AuthResult.success("Supabase berhasil disimpan. Login sosial siap dipakai.", null);
    }

    public String buildOAuthAuthorizeUrl(String provider) {
        if (!isConfigured()) return "";
        String p = provider == null ? "" : provider.trim().toLowerCase(Locale.US);
        if (!"google".equals(p) && !"github".equals(p) && !"facebook".equals(p)) {
            return "";
        }
        return Uri.parse(getUrl() + "/auth/v1/authorize")
                .buildUpon()
                .appendQueryParameter("provider", p)
                .appendQueryParameter("redirect_to", REDIRECT_URI)
                .build()
                .toString();
    }

    public Result handleOAuthCallback(Uri data) {
        if (data == null || !isConfigured()) {
            return Result.fail("Konfigurasi Supabase tidak valid.");
        }
        String accessToken = extractParam(data, "access_token");
        String refreshToken = extractParam(data, "refresh_token");
        String errDesc = extractParam(data, "error_description");
        if (errDesc != null && !errDesc.isEmpty()) {
            return Result.fail("Login OAuth gagal: " + errDesc);
        }
        if (accessToken == null || accessToken.isEmpty()) {
            return Result.fail("Token login tidak ditemukan dari redirect OAuth.");
        }
        return fetchUserProfileWithToken(accessToken, refreshToken);
    }

    public Result signInWithEmail(String email, String password) {
        if (!isConfigured()) return Result.fail("Supabase belum dikonfigurasi.");
        try {
            JSONObject body = new JSONObject();
            body.put("email", email.trim().toLowerCase(Locale.US));
            body.put("password", password);
            HttpResp resp = request("POST", "/auth/v1/token?grant_type=password", body.toString(), null);
            if (!resp.isOk()) {
                return Result.fail("Email atau password salah.");
            }
            JSONObject json = new JSONObject(resp.body);
            String accessToken = json.optString("access_token", "");
            String refreshToken = json.optString("refresh_token", "");
            if (accessToken.isEmpty()) {
                return Result.fail("Gagal menerima sesi dari Supabase.");
            }
            return fetchUserProfileWithToken(accessToken, refreshToken);
        } catch (Exception e) {
            return Result.fail("Gagal terhubung ke Supabase.");
        }
    }

    public Result signUpWithEmail(String name, String email, String password) {
        if (!isConfigured()) return Result.fail("Supabase belum dikonfigurasi.");
        try {
            JSONObject meta = new JSONObject();
            meta.put("full_name", name.trim());
            JSONObject body = new JSONObject();
            body.put("email", email.trim().toLowerCase(Locale.US));
            body.put("password", password);
            body.put("data", meta);
            HttpResp resp = request("POST", "/auth/v1/signup", body.toString(), null);
            if (!resp.isOk()) {
                return Result.fail(extractSupabaseError(resp.body, "Registrasi gagal. Periksa email & password."));
            }
            JSONObject json = new JSONObject(resp.body);
            String accessToken = json.optString("access_token", "");
            String refreshToken = json.optString("refresh_token", "");
            if (accessToken.isEmpty()) {
                return Result.fail("Akun dibuat! Cek email kamu untuk verifikasi lalu login.");
            }
            return fetchUserProfileWithToken(accessToken, refreshToken);
        } catch (Exception e) {
            return Result.fail("Gagal terhubung ke Supabase.");
        }
    }

    public Result testConnection() {
        if (!isConfigured()) return Result.fail("Isi Supabase URL dan Anon Key terlebih dahulu.");
        try {
            HttpResp resp = request("GET", "/auth/v1/settings", null, null);
            if (resp.isOk()) {
                return Result.ok("Koneksi Supabase aktif & valid.", null, null);
            }
            return Result.fail("Supabase merespons HTTP " + resp.code + ". Cek URL & Anon Key.");
        } catch (Exception e) {
            return Result.fail("Tidak bisa menghubungi Supabase. Cek koneksi internet & URL.");
        }
    }

    public void signOutRemote() {
        String token = getAccessToken();
        prefs.edit().remove(KEY_ACCESS_TOKEN).remove(KEY_REFRESH_TOKEN).apply();
        if (!isConfigured() || token.isEmpty()) return;
        try {
            request("POST", "/auth/v1/logout", "{}", token);
        } catch (Exception ignored) {
            // Local session is already cleared.
        }
    }

    private Result fetchUserProfileWithToken(String accessToken, String refreshToken) {
        try {
            HttpResp userResp = request("GET", "/auth/v1/user", null, accessToken);
            if (!userResp.isOk()) {
                return Result.fail("Sesi OAuth tidak valid.");
            }
            JSONObject u = new JSONObject(userResp.body);
            String id = u.optString("id", "");
            String email = u.optString("email", "");
            JSONObject meta = u.optJSONObject("user_metadata");
            JSONObject appMeta = u.optJSONObject("app_metadata");
            String name = "";
            if (meta != null) {
                name = meta.optString("full_name", meta.optString("name", meta.optString("user_name", "")));
            }
            if (name.isEmpty() && email.contains("@")) {
                name = email.substring(0, email.indexOf('@'));
            }
            if (name.isEmpty()) name = "User";

            String provider = appMeta != null ? appMeta.optString("provider", "local") : "local";
            String role = AuthManager.ROLE_MEMBER;

            // Fetch authoritative role from public.profiles (protected by RLS)
            if (!id.isEmpty()) {
                HttpResp profResp = request(
                        "GET",
                        "/rest/v1/profiles?id=eq." + Uri.encode(id) + "&select=name,email,role,provider&limit=1",
                        null,
                        accessToken
                );
                if (profResp.isOk()) {
                    JSONArray arr = new JSONArray(profResp.body);
                    if (arr.length() > 0) {
                        JSONObject p = arr.getJSONObject(0);
                        String pRole = p.optString("role", AuthManager.ROLE_MEMBER);
                        if (AuthManager.ROLE_ADMIN.equals(pRole)
                                || AuthManager.ROLE_SUB_ADMIN.equals(pRole)
                                || AuthManager.ROLE_MEMBER.equals(pRole)) {
                            role = pRole;
                        }
                        if (!p.optString("name", "").isEmpty()) name = p.optString("name");
                        if (!p.optString("email", "").isEmpty()) email = p.optString("email");
                        if (!p.optString("provider", "").isEmpty()) provider = p.optString("provider");
                    }
                }
            }

            prefs.edit()
                    .putString(KEY_ACCESS_TOKEN, accessToken)
                    .putString(KEY_REFRESH_TOKEN, refreshToken == null ? "" : refreshToken)
                    .apply();

            AuthManager.UserRecord record = new AuthManager.UserRecord(
                    id.isEmpty() ? ("sb_" + System.currentTimeMillis()) : id,
                    name,
                    email.isEmpty() ? provider : email,
                    role,
                    provider,
                    System.currentTimeMillis()
            );
            return Result.ok("Login berhasil sebagai " + record.name + " (" + AuthManager.roleDisplayName(record.role) + ").", record, accessToken);
        } catch (Exception e) {
            return Result.fail("Gagal mengambil profil user dari Supabase.");
        }
    }

    private HttpResp request(String method, String path, String jsonBody, String bearerToken) throws Exception {
        URL url = new URL(getUrl() + path);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(TIMEOUT_MS);
        conn.setReadTimeout(TIMEOUT_MS);
        conn.setRequestProperty("apikey", getAnonKey());
        conn.setRequestProperty("Accept", "application/json");
        if (bearerToken != null && !bearerToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + bearerToken);
        }
        if (jsonBody != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json");
            byte[] bytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(bytes);
            }
        }
        int code = conn.getResponseCode();
        InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        String body = readStream(is);
        conn.disconnect();
        return new HttpResp(code, body);
    }

    private static String readStream(InputStream is) {
        if (is == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                sb.append(line);
            }
        } catch (Exception ignored) {}
        return sb.toString();
    }

    private static String extractSupabaseError(String rawBody, String fallback) {
        try {
            JSONObject obj = new JSONObject(rawBody);
            String msg = obj.optString("msg", obj.optString("error_description", obj.optString("message", "")));
            if (!msg.isEmpty()) return msg;
        } catch (Exception ignored) {}
        return fallback;
    }

    private static String extractParam(Uri data, String key) {
        String q = data.getQueryParameter(key);
        if (q != null && !q.isEmpty()) return q;
        String frag = data.getFragment();
        if (frag == null || frag.isEmpty()) return null;
        for (String pair : frag.split("&")) {
            int eq = pair.indexOf('=');
            if (eq <= 0) continue;
            if (key.equals(pair.substring(0, eq))) {
                return Uri.decode(pair.substring(eq + 1));
            }
        }
        return null;
    }

    private static boolean isValidHttpsUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        try {
            Uri uri = Uri.parse(url);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && !uri.getHost().isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    private static final class HttpResp {
        final int code;
        final String body;
        HttpResp(int code, String body) {
            this.code = code;
            this.body = body;
        }
        boolean isOk() {
            return code >= 200 && code < 300;
        }
    }
}
