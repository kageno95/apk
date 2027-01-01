package com.shadowtools.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Local authentication and role-based access manager (PBKDF2-HMAC-SHA256 + per-user random salt).
 *
 * Security notes:
 * - No hardcoded plaintext admin passwords or fake OAuth bypasses.
 * - First-run setup creates the initial {@code admin} account; public registration always assigns {@code member}.
 * - Only {@code admin} and {@code sub_admin} roles pass {@link #canAccessAm()}.
 * - OAuth slots (Google, GitHub, Facebook) validate HTTPS endpoints and stay locked until
 *   configured with a real backend / OAuth client.
 */
public final class AuthManager {

    public static final String ROLE_ADMIN = "admin";
    public static final String ROLE_SUB_ADMIN = "sub_admin";
    public static final String ROLE_MEMBER = "member";

    public static final String PROVIDER_LOCAL = "local";
    public static final String PROVIDER_GOOGLE = "google";
    public static final String PROVIDER_GITHUB = "github";
    public static final String PROVIDER_FACEBOOK = "facebook";

    private static final String PREFS_NAME = "shadow_tools_auth_v1";
    private static final String KEY_USERS = "users_json";
    private static final String KEY_SESSION_USER_ID = "session_user_id";
    private static final String KEY_SESSION_TOKEN = "session_token";
    private static final String KEY_FAILED_ATTEMPTS = "failed_attempts";
    private static final String KEY_LOCKOUT_UNTIL = "lockout_until_ms";

    // Optional OAuth endpoint configuration keys (stored only when user/build supplies HTTPS URLs).
    private static final String KEY_OAUTH_GOOGLE_URL = "oauth_google_url";
    private static final String KEY_OAUTH_GITHUB_URL = "oauth_github_url";
    private static final String KEY_OAUTH_FACEBOOK_URL = "oauth_facebook_url";

    private static final String KDF_ALGO = "PBKDF2WithHmacSHA256";
    private static final int KDF_ITERATIONS = 120_000;
    private static final int KDF_KEY_BITS = 256;
    private static final int SALT_BYTES = 16;

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCKOUT_DURATION_MS = 60_000L;

    public static final class UserRecord {
        public final String id;
        public final String name;
        public final String identifier; // lowercase email or username
        public final String role;
        public final String provider;
        public final long createdAt;

        UserRecord(String id, String name, String identifier, String role, String provider, long createdAt) {
            this.id = id;
            this.name = name;
            this.identifier = identifier;
            this.role = role;
            this.provider = provider;
            this.createdAt = createdAt;
        }
    }

    public static final class AuthResult {
        public final boolean ok;
        public final String message;
        public final UserRecord user;

        private AuthResult(boolean ok, String message, UserRecord user) {
            this.ok = ok;
            this.message = message;
            this.user = user;
        }

        static AuthResult success(String message, UserRecord user) {
            return new AuthResult(true, message, user);
        }

        static AuthResult fail(String message) {
            return new AuthResult(false, message, null);
        }
    }

    private final SharedPreferences prefs;
    private final SecureRandom random = new SecureRandom();
    private final SupabaseAuthClient supabase;

    public AuthManager(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.supabase = new SupabaseAuthClient(ctx);
    }

    public SupabaseAuthClient getSupabase() {
        return supabase;
    }

    /**
     * Persists/updates a user authenticated via Supabase (Email or Google/GitHub/Facebook OAuth)
     * and starts a local app session synced with the remote role.
     */
    public void startExternalSession(UserRecord remoteUser) {
        if (remoteUser == null) return;
        JSONArray arr = readUsersArray();
        int idx = -1;
        String normId = normalizeIdentifier(remoteUser.identifier);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && (remoteUser.id.equals(obj.optString("id"))
                    || (!normId.isEmpty() && normId.equals(obj.optString("identifier"))))) {
                idx = i;
                break;
            }
        }
        try {
            JSONObject obj = idx >= 0 ? arr.getJSONObject(idx) : new JSONObject();
            obj.put("id", remoteUser.id);
            obj.put("name", remoteUser.name);
            obj.put("identifier", normId.isEmpty() ? remoteUser.id : normId);
            obj.put("role", remoteUser.role);
            obj.put("provider", remoteUser.provider);
            if (!obj.has("createdAt")) {
                obj.put("createdAt", remoteUser.createdAt);
            }
            if (idx >= 0) {
                arr.put(idx, obj);
            } else {
                arr.put(obj);
            }
            saveUsersArray(arr);
            startSession(remoteUser.id);
        } catch (Exception ignored) {
            // Keep existing session state untouched on serialization failure.
        }
    }

    public static boolean isAmView(String viewId) {
        return "am-hub".equals(viewId)
                || "amprem".equals(viewId)
                || "ambulk".equals(viewId)
                || "amfinder".equals(viewId);
    }

    public static boolean isAdminView(String viewId) {
        return "auth-admin".equals(viewId);
    }

    public boolean hasAdminAccount() {
        JSONArray arr = readUsersArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && ROLE_ADMIN.equals(obj.optString("role"))) {
                return true;
            }
        }
        return false;
    }

    public boolean isLoggedIn() {
        return getCurrentUser() != null;
    }

    public UserRecord getCurrentUser() {
        String uid = prefs.getString(KEY_SESSION_USER_ID, null);
        String token = prefs.getString(KEY_SESSION_TOKEN, null);
        if (uid == null || uid.isEmpty() || token == null || token.isEmpty()) {
            return null;
        }
        JSONArray arr = readUsersArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && uid.equals(obj.optString("id"))) {
                return parseUser(obj);
            }
        }
        // Orphaned session
        logout();
        return null;
    }

    public String getCurrentRole() {
        UserRecord u = getCurrentUser();
        return u == null ? "" : u.role;
    }

    public boolean isAdmin() {
        return ROLE_ADMIN.equals(getCurrentRole());
    }

    public boolean isSubAdmin() {
        return ROLE_SUB_ADMIN.equals(getCurrentRole());
    }

    public boolean canAccessAm() {
        String role = getCurrentRole();
        return ROLE_ADMIN.equals(role) || ROLE_SUB_ADMIN.equals(role);
    }

    public static String roleDisplayName(String role) {
        if (ROLE_ADMIN.equals(role)) return "Admin";
        if (ROLE_SUB_ADMIN.equals(role)) return "Sub Admin";
        return "Member";
    }

    public AuthResult setupInitialAdmin(String nameRaw, String identifierRaw, String password, String confirmPassword) {
        if (hasAdminAccount()) {
            return AuthResult.fail("Akun admin awal sudah dibuat.");
        }
        String name = nameRaw == null ? "" : nameRaw.trim();
        String id = normalizeIdentifier(identifierRaw);
        String validation = validateCredentials(name, id, password, confirmPassword);
        if (validation != null) {
            return AuthResult.fail(validation);
        }
        if (findUserIndex(readUsersArray(), id) >= 0) {
            return AuthResult.fail("Email/username sudah terdaftar.");
        }
        UserRecord created = createUserInternal(name, id, password, ROLE_ADMIN, PROVIDER_LOCAL);
        if (created == null) {
            return AuthResult.fail("Gagal menyimpan akun admin.");
        }
        startSession(created.id);
        return AuthResult.success("Akun Admin berhasil dibuat.", created);
    }

    public AuthResult registerMember(String nameRaw, String identifierRaw, String password, String confirmPassword) {
        if (!hasAdminAccount()) {
            return AuthResult.fail("Setup akun admin awal terlebih dahulu.");
        }
        String name = nameRaw == null ? "" : nameRaw.trim();
        String id = normalizeIdentifier(identifierRaw);
        String validation = validateCredentials(name, id, password, confirmPassword);
        if (validation != null) {
            return AuthResult.fail(validation);
        }
        if (findUserIndex(readUsersArray(), id) >= 0) {
            return AuthResult.fail("Tidak dapat mendaftar dengan email/username tersebut.");
        }
        // Always assign MEMBER role on public registration (prevent mass-assignment / privilege escalation).
        UserRecord created = createUserInternal(name, id, password, ROLE_MEMBER, PROVIDER_LOCAL);
        if (created == null) {
            return AuthResult.fail("Gagal membuat akun.");
        }
        startSession(created.id);
        return AuthResult.success("Registrasi berhasil sebagai Member.", created);
    }

    public AuthResult login(String identifierRaw, String password) {
        long now = System.currentTimeMillis();
        long lockoutUntil = prefs.getLong(KEY_LOCKOUT_UNTIL, 0L);
        if (now < lockoutUntil) {
            long sec = Math.max(1L, (lockoutUntil - now + 999L) / 1000L);
            return AuthResult.fail("Terlalu banyak percobaan gagal. Coba lagi dalam " + sec + " detik.");
        }

        String id = normalizeIdentifier(identifierRaw);
        if (id.isEmpty() || password == null || password.isEmpty()) {
            return AuthResult.fail("Email/username dan password wajib diisi.");
        }

        JSONArray arr = readUsersArray();
        int idx = findUserIndex(arr, id);
        if (idx < 0) {
            recordFailedAttempt(now);
            return AuthResult.fail("Email/username atau password salah.");
        }

        JSONObject obj = arr.optJSONObject(idx);
        String saltB64 = obj == null ? "" : obj.optString("salt", "");
        String hashB64 = obj == null ? "" : obj.optString("hash", "");
        int iter = obj == null ? KDF_ITERATIONS : obj.optInt("iter", KDF_ITERATIONS);

        if (saltB64.isEmpty() || hashB64.isEmpty() || !verifyPassword(password, saltB64, hashB64, iter)) {
            recordFailedAttempt(now);
            return AuthResult.fail("Email/username atau password salah.");
        }

        clearFailedAttempts();
        UserRecord user = parseUser(obj);
        startSession(user.id);
        return AuthResult.success("Login berhasil.", user);
    }

    public void logout() {
        prefs.edit()
                .remove(KEY_SESSION_USER_ID)
                .remove(KEY_SESSION_TOKEN)
                .apply();
    }

    public List<UserRecord> listUsersForAdmin() {
        List<UserRecord> list = new ArrayList<>();
        if (!isAdmin()) return list;
        JSONArray arr = readUsersArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null) {
                list.add(parseUser(obj));
            }
        }
        return list;
    }

    public AuthResult updateUserRole(String targetUserId, String newRole) {
        if (!isAdmin()) {
            return AuthResult.fail("Hanya Admin yang dapat mengubah role pengguna.");
        }
        if (!ROLE_SUB_ADMIN.equals(newRole) && !ROLE_MEMBER.equals(newRole)) {
            return AuthResult.fail("Role tidak valid.");
        }
        if (targetUserId == null || targetUserId.isEmpty()) {
            return AuthResult.fail("Pengguna tidak ditemukan.");
        }
        JSONArray arr = readUsersArray();
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && targetUserId.equals(obj.optString("id"))) {
                String currentRole = obj.optString("role");
                if (ROLE_ADMIN.equals(currentRole)) {
                    return AuthResult.fail("Role Admin utama tidak dapat diturunkan.");
                }
                try {
                    obj.put("role", newRole);
                    arr.put(i, obj);
                    saveUsersArray(arr);
                    return AuthResult.success(
                            "Role " + obj.optString("name") + " diubah ke " + roleDisplayName(newRole) + ".",
                            parseUser(obj)
                    );
                } catch (Exception e) {
                    return AuthResult.fail("Gagal memperbarui role.");
                }
            }
        }
        return AuthResult.fail("Pengguna tidak ditemukan.");
    }

    public AuthResult deleteUser(String targetUserId) {
        if (!isAdmin()) {
            return AuthResult.fail("Hanya Admin yang dapat menghapus pengguna.");
        }
        JSONArray arr = readUsersArray();
        JSONArray updated = new JSONArray();
        boolean removed = false;
        String removedName = "";
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj == null) continue;
            if (targetUserId != null && targetUserId.equals(obj.optString("id"))) {
                if (ROLE_ADMIN.equals(obj.optString("role"))) {
                    return AuthResult.fail("Akun Admin utama tidak dapat dihapus.");
                }
                removed = true;
                removedName = obj.optString("name");
                continue;
            }
            updated.put(obj);
        }
        if (!removed) {
            return AuthResult.fail("Pengguna tidak ditemukan.");
        }
        saveUsersArray(updated);
        return AuthResult.success("Akun " + removedName + " dihapus.", null);
    }

    // ===================== OAuth Provider Slots (Google / GitHub / Facebook) =====================

    public String getOAuthEndpoint(String provider) {
        if (supabase != null && supabase.isConfigured()) {
            String sbUrl = supabase.buildOAuthAuthorizeUrl(provider);
            if (!sbUrl.isEmpty()) return sbUrl;
        }
        String key = oauthKeyFor(provider);
        if (key == null) return "";
        String url = prefs.getString(key, "");
        return url == null ? "" : url.trim();
    }

    public boolean isOAuthConfigured(String provider) {
        return isValidHttpsUrl(getOAuthEndpoint(provider));
    }

    public AuthResult setOAuthEndpoint(String provider, String rawUrl) {
        if (!isAdmin()) {
            return AuthResult.fail("Hanya Admin yang dapat mengatur URL OAuth.");
        }
        String key = oauthKeyFor(provider);
        if (key == null) {
            return AuthResult.fail("Provider tidak dikenal.");
        }
        String trimmed = rawUrl == null ? "" : rawUrl.trim();
        if (trimmed.isEmpty()) {
            prefs.edit().remove(key).apply();
            return AuthResult.success("Endpoint OAuth " + providerDisplayName(provider) + " dikosongkan.", null);
        }
        if (!isValidHttpsUrl(trimmed)) {
            return AuthResult.fail("URL OAuth wajib menggunakan https:// yang valid.");
        }
        prefs.edit().putString(key, trimmed).apply();
        return AuthResult.success("Endpoint OAuth " + providerDisplayName(provider) + " disimpan.", null);
    }

    public static String providerDisplayName(String provider) {
        if (PROVIDER_GOOGLE.equals(provider)) return "Google";
        if (PROVIDER_GITHUB.equals(provider)) return "GitHub";
        if (PROVIDER_FACEBOOK.equals(provider)) return "Facebook";
        return "Lokal";
    }

    private static String oauthKeyFor(String provider) {
        if (PROVIDER_GOOGLE.equals(provider)) return KEY_OAUTH_GOOGLE_URL;
        if (PROVIDER_GITHUB.equals(provider)) return KEY_OAUTH_GITHUB_URL;
        if (PROVIDER_FACEBOOK.equals(provider)) return KEY_OAUTH_FACEBOOK_URL;
        return null;
    }

    private static boolean isValidHttpsUrl(String url) {
        if (url == null || url.isEmpty()) return false;
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            return "https".equalsIgnoreCase(scheme) && host != null && !host.trim().isEmpty();
        } catch (Exception ignored) {
            return false;
        }
    }

    // ===================== Internal helpers =====================

    private UserRecord createUserInternal(String name, String identifier, String password, String role, String provider) {
        try {
            byte[] salt = new byte[SALT_BYTES];
            random.nextBytes(salt);
            byte[] hash = deriveKey(password.toCharArray(), salt, KDF_ITERATIONS);

            String id = "usr_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
            long now = System.currentTimeMillis();

            JSONObject obj = new JSONObject();
            obj.put("id", id);
            obj.put("name", name);
            obj.put("identifier", identifier);
            obj.put("role", role);
            obj.put("provider", provider);
            obj.put("salt", Base64.encodeToString(salt, Base64.NO_WRAP));
            obj.put("hash", Base64.encodeToString(hash, Base64.NO_WRAP));
            obj.put("iter", KDF_ITERATIONS);
            obj.put("createdAt", now);

            JSONArray arr = readUsersArray();
            arr.put(obj);
            saveUsersArray(arr);
            return parseUser(obj);
        } catch (Exception e) {
            return null;
        }
    }

    private void startSession(String userId) {
        byte[] tokenBytes = new byte[24];
        random.nextBytes(tokenBytes);
        String token = Base64.encodeToString(tokenBytes, Base64.NO_WRAP);
        prefs.edit()
                .putString(KEY_SESSION_USER_ID, userId)
                .putString(KEY_SESSION_TOKEN, token)
                .apply();
    }

    private void recordFailedAttempt(long now) {
        int count = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1;
        SharedPreferences.Editor ed = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, count);
        if (count >= MAX_FAILED_ATTEMPTS) {
            ed.putLong(KEY_LOCKOUT_UNTIL, now + LOCKOUT_DURATION_MS);
            ed.putInt(KEY_FAILED_ATTEMPTS, 0);
        }
        ed.apply();
    }

    private void clearFailedAttempts() {
        prefs.edit()
                .remove(KEY_FAILED_ATTEMPTS)
                .remove(KEY_LOCKOUT_UNTIL)
                .apply();
    }

    private String validateCredentials(String name, String identifier, String password, String confirmPassword) {
        if (name.length() < 2 || name.length() > 40) {
            return "Nama harus 2 sampai 40 karakter.";
        }
        if (identifier.length() < 3 || identifier.length() > 80 || identifier.contains(" ")) {
            return "Email/username tidak valid (minimal 3 karakter, tanpa spasi).";
        }
        if (password == null || password.length() < 6) {
            return "Password minimal 6 karakter.";
        }
        if (!password.equals(confirmPassword)) {
            return "Konfirmasi password tidak cocok.";
        }
        return null;
    }

    private static String normalizeIdentifier(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.US);
    }

    private boolean verifyPassword(String password, String saltB64, String hashB64, int iter) {
        try {
            byte[] salt = Base64.decode(saltB64, Base64.NO_WRAP);
            byte[] expected = Base64.decode(hashB64, Base64.NO_WRAP);
            int safeIter = Math.max(10_000, iter);
            byte[] actual = deriveKey(password.toCharArray(), salt, safeIter);
            return MessageDigest.isEqual(expected, actual);
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] deriveKey(char[] password, byte[] salt, int iterations) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, KDF_KEY_BITS);
        try {
            SecretKeyFactory skf = SecretKeyFactory.getInstance(KDF_ALGO);
            return skf.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    private JSONArray readUsersArray() {
        String raw = prefs.getString(KEY_USERS, "[]");
        try {
            return new JSONArray(raw);
        } catch (Exception ignored) {
            return new JSONArray();
        }
    }

    private void saveUsersArray(JSONArray arr) {
        prefs.edit().putString(KEY_USERS, arr.toString()).apply();
    }

    private int findUserIndex(JSONArray arr, String normalizedIdentifier) {
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            if (obj != null && normalizedIdentifier.equals(obj.optString("identifier"))) {
                return i;
            }
        }
        return -1;
    }

    private static UserRecord parseUser(JSONObject obj) {
        return new UserRecord(
                obj.optString("id"),
                obj.optString("name"),
                obj.optString("identifier"),
                obj.optString("role", ROLE_MEMBER),
                obj.optString("provider", PROVIDER_LOCAL),
                obj.optLong("createdAt", 0L)
        );
    }
}
