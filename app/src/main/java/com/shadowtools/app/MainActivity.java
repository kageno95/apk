package com.shadowtools.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Color;
import android.net.InetAddresses;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.util.Log;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ProgressBar;
import android.widget.Toast;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONObject;

/**
 * Direkonstruksi dari APK v1.1.0 (decompile jadx) lalu dikeraskan. Perubahan dari versi
 * asli ditandai komentar "HARDENING:" — cari string itu untuk melihat semua titik yang
 * diubah dibanding APK lama. Lihat juga MainActivity.java.orig (hasil decompile mentah,
 * disimpan di sebelah file ini) untuk perbandingan baris-per-baris.
 */
public class MainActivity extends Activity {

    private static final String TAG = "ShadowTools";
    private static final String LOCAL_ASSET_HOST = "appassets.shadowtools.local";
    private static final String EXPECTED_PACKAGE_NAME = "com.shadowtools.app";

    private ExecutorService apiExecutor;
    private ProgressBar progressBar;
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // HARDENING: cek integritas sebelum apa pun lain dijalankan. Lihat
        // verifyAppIntegrity() di bawah untuk rincian apa yang dicek dan kenapa.
        verifyAppIntegrity();

        this.apiExecutor = Executors.newCachedThreadPool();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#080e0b"));
        this.webView = new WebView(this);
        this.webView.setBackgroundColor(Color.parseColor("#080e0b"));
        root.addView(this.webView, new FrameLayout.LayoutParams(-1, -1));
        this.progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        this.progressBar.setMax(100);
        this.progressBar.setVisibility(8);
        root.addView(this.progressBar, new FrameLayout.LayoutParams(-1, dp(3), 48));
        setContentView(root);
        configureWebView();
        this.webView.loadUrl("https://appassets.shadowtools.local/index.html");
    }

    /**
     * HARDENING — anti clone/rename, 2 lapis:
     *
     * 1) Nama paket (applicationId). Cara paling umum "mencuri" app WebView semacam ini
     *    adalah decompile -> ganti applicationId & label -> build ulang pakai keystore
     *    sendiri -> upload sebagai app "baru". Cek ini menggagalkan jalan paling malas
     *    (sekadar rename di apktool/online APK editor tanpa sentuh kode sama sekali).
     *    Ini BUKAN proteksi sempurna — siapa pun yang juga mengedit baris ini di
     *    source akan lolos — tapi menaikkan effort yang dibutuhkan jauh di atas
     *    "klik rename" dan tidak butuh server lisensi eksternal untuk divalidasi.
     *
     * 2) Sertifikat signing (SHA-256), hanya aktif kalau BuildConfig.EXPECTED_SIGNATURE_SHA256
     *    sudah kamu isi (lihat BUILD.md langkah 4). Ini menolak clone yang di-rebuild
     *    dengan keystore BERBEDA walau applicationId dibiarkan sama persis —
     *    kasus paling umum kedua: orang re-sign APK kamu dengan key mereka sendiri.
     *    Sebelum kamu isi nilainya, method ini HANYA mencetak hash yang sedang
     *    terpasang ke Logcat (tag "ShadowTools"), tidak pernah menolak jalan.
     */
    private void verifyAppIntegrity() {
        if (!EXPECTED_PACKAGE_NAME.equals(getPackageName())) {
            Log.e(TAG, "Integrity check failed: unexpected package name " + getPackageName());
            Toast.makeText(this, "Build tidak valid.", Toast.LENGTH_LONG).show();
            finishAffinity();
            return;
        }

        String currentSha256 = computeSigningCertSha256();
        String expected = BuildConfig.EXPECTED_SIGNATURE_SHA256;

        if (expected == null || expected.isEmpty()) {
            // Belum dikonfigurasi — hanya kasih tahu lewat log, tidak menolak apa pun,
            // supaya debug build / build pertama kamu tidak ter-lock keluar sendiri.
            Log.i(TAG, "Signing cert SHA-256 saat ini: " + currentSha256
                    + " (isi BuildConfig.EXPECTED_SIGNATURE_SHA256 dengan nilai ini"
                    + " di keystore.properties / gradle.properties untuk mengaktifkan"
                    + " penolakan clone lewat sertifikat — lihat BUILD.md langkah 4)");
            return;
        }

        if (currentSha256 == null || !expected.equalsIgnoreCase(currentSha256)) {
            Log.e(TAG, "Integrity check failed: signing cert mismatch (got " + currentSha256 + ")");
            Toast.makeText(this, "Build tidak valid.", Toast.LENGTH_LONG).show();
            finishAffinity();
        }
    }

    private String computeSigningCertSha256() {
        try {
            PackageInfo info;
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= 28) {
                info = getPackageManager().getPackageInfo(
                        getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                signatures = info.signingInfo.hasMultipleSigners()
                        ? info.signingInfo.getApkContentsSigners()
                        : info.signingInfo.getSigningCertificateHistory();
            } else {
                info = getPackageManager().getPackageInfo(
                        getPackageName(), PackageManager.GET_SIGNATURES);
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) {
                return null;
            }
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(signatures[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02X", b));
            }
            return sb.toString();
        } catch (Exception e) {
            Log.e(TAG, "computeSigningCertSha256 failed", e);
            return null;
        }
    }

    private void configureWebView() {
        WebSettings settings = this.webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);

        // HARDENING: file:// dan content:// tidak pernah dipakai oleh app ini (semua
        // konten lokal dilayani lewat shouldInterceptRequest di appassets.shadowtools.local),
        // jadi akses file/content WebView dimatikan total. Semula true/true.
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);

        // HARDENING: semula setMixedContentMode(0) = MIXED_CONTENT_ALWAYS_ALLOW, yaitu
        // konten HTTP polos dibolehkan nebeng di halaman HTTPS (celah MITM klasik).
        // App ini sudah full-HTTPS, jadi langsung NEVER_ALLOW.
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        // HARDENING: DevTools (chrome://inspect) kini HANYA aktif di debug build, bukan
        // ikut default android:debuggable milik manifest asli (yang kemarin true di
        // release juga — itu sebabnya siapa pun bisa sambung Chrome DevTools ke app
        // rilis kamu dan membaca semua traffic/JS secara langsung).
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG);

        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(this.webView, true);
        this.webView.addJavascriptInterface(new ShadowNativeBridge(), "ShadowNative");

        this.webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    MainActivity.this.progressBar.setVisibility(0);
                    MainActivity.this.progressBar.setProgress(newProgress);
                } else {
                    MainActivity.this.progressBar.setVisibility(8);
                }
            }
        });

        this.webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri != null && LOCAL_ASSET_HOST.equalsIgnoreCase(uri.getHost())) {
                    String path = uri.getPath();
                    if (path == null || path.equals("/") || path.isEmpty()) {
                        path = "/index.html";
                    }
                    if (path.startsWith("/api/proxy")) {
                        return MainActivity.this.handleNativeProxy(uri, request.getRequestHeaders());
                    }
                    String assetPath = "www" + path;
                    try {
                        InputStream is = MainActivity.this.getAssets().open(assetPath);
                        String mime = MainActivity.this.guessMimeType(assetPath);
                        Map<String, String> headers = new HashMap<>();
                        headers.put("Access-Control-Allow-Origin", "*");
                        // HARDENING: header keamanan tambahan untuk halaman lokal sendiri.
                        headers.put("X-Content-Type-Options", "nosniff");
                        return new WebResourceResponse(mime, "UTF-8", 200, "OK", headers, is);
                    } catch (IOException e) {
                        return null;
                    }
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) {
                    return false;
                }
                String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";
                if (host.equals(LOCAL_ASSET_HOST)) {
                    return false;
                }
                // HARDENING: semula SEMUA skema (termasuk intent://, javascript:, file://,
                // content://) diteruskan mentah-mentah ke startActivity(ACTION_VIEW, uri).
                // Response API pihak ketiga yang kena-compromise, atau input pengguna yang
                // "kebetulan" berisi skema aneh, bisa memicu intent ke app lain tanpa
                // sepengetahuan pengguna. Sekarang cuma http/https yang diteruskan.
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.US) : "";
                if (!scheme.equals("http") && !scheme.equals("https")) {
                    Log.w(TAG, "Blocked navigation to non-http(s) scheme: " + scheme);
                    return true;
                }
                try {
                    MainActivity.this.startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    return true;
                } catch (Exception e) {
                    return true;
                }
            }
        });

        this.webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                         String mimetype, long contentLength) {
                String fileName;
                String realUrl = url;
                String referer = null;
                String customName = null;
                try {
                    if (url.contains("/api/proxy?")) {
                        Uri parsed = Uri.parse(url);
                        String q = parsed.getEncodedQuery();
                        String target = ShadowApi.getQueryParam(q, "url");
                        if (!target.isEmpty()) {
                            realUrl = target;
                        }
                        String ref = ShadowApi.getQueryParam(q, "referer");
                        referer = ref.isEmpty() ? null : ref;
                        String nm = ShadowApi.getQueryParam(q, "name");
                        if (!nm.isEmpty()) {
                            customName = nm;
                        }
                    }
                    DownloadManager.Request req = new DownloadManager.Request(Uri.parse(realUrl));
                    req.addRequestHeader("User-Agent", ShadowApi.DESKTOP_UA);
                    if (referer != null) {
                        req.addRequestHeader("Referer", referer);
                    }
                    String cookies = CookieManager.getInstance().getCookie(realUrl);
                    if (cookies != null && !cookies.isEmpty()) {
                        req.addRequestHeader("cookie", cookies);
                    }
                    if (customName == null || customName.isEmpty()) {
                        fileName = URLUtil.guessFileName(realUrl, contentDisposition, mimetype);
                    } else {
                        fileName = customName;
                    }
                    String fileName2 = fileName.replaceAll("[\\\\/:*?\"<>|]", "_");
                    if (mimetype != null && !mimetype.isEmpty() && !"application/octet-stream".equals(mimetype)) {
                        req.setMimeType(mimetype);
                    }
                    req.setTitle(fileName2);
                    req.setDescription("Mengunduh via Shadow Tools...");
                    req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName2);
                    DownloadManager dm = (DownloadManager) MainActivity.this.getSystemService("download");
                    if (dm != null) {
                        dm.enqueue(req);
                        Toast.makeText(MainActivity.this, "Mengunduh ke Downloads: " + fileName2, Toast.LENGTH_SHORT).show();
                    }
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Gagal mengunduh: " + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private WebResourceResponse handleNativeProxy(Uri uri, Map<String, String> reqHeaders) {
        try {
            String query = uri.getEncodedQuery();
            String targetUrl = ShadowApi.getQueryParam(query, "url");
            String referer = ShadowApi.getQueryParam(query, "referer");
            String name = ShadowApi.getQueryParam(query, "name");
            String download = ShadowApi.getQueryParam(query, "download");
            if (targetUrl.isEmpty()) {
                return null;
            }
            if (!targetUrl.startsWith("http://") && !targetUrl.startsWith("https://")) {
                return null;
            }
            // HARDENING: tolak target yang mengarah ke loopback/link-local/private IP
            // literal (mis. http://127.0.0.1/..., http://169.254.169.254/..., metadata
            // endpoint cloud). JS lokal app ini tidak pernah butuh proxy ke alamat
            // semacam itu — satu-satunya yang bisa memicunya adalah JS/response pihak
          // ketiga yang sudah ter-kompromi, jadi ini SSRF guard, bukan fitur.
            if (isDisallowedProxyTarget(targetUrl)) {
                Log.w(TAG, "Blocked proxy to disallowed host: " + targetUrl);
                return null;
            }

            HttpURLConnection conn = (HttpURLConnection) new URL(targetUrl).openConnection();
            conn.setRequestMethod("GET");
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(20000);
            conn.setReadTimeout(60000);
            conn.setRequestProperty("User-Agent", ShadowApi.DESKTOP_UA);
            conn.setRequestProperty("Accept", "*/*");
            if (!referer.isEmpty()) {
                conn.setRequestProperty("Referer", referer);
            }
            if (reqHeaders != null) {
                for (Map.Entry<String, String> e : reqHeaders.entrySet()) {
                    if ("range".equalsIgnoreCase(e.getKey())) {
                        conn.setRequestProperty("Range", e.getValue());
                    }
                }
            }
            int status = conn.getResponseCode();
            String ct = conn.getContentType();
            String mime;
            String encoding = null;
            if (ct == null || ct.isEmpty()) {
                mime = "application/octet-stream";
            } else {
                String[] parts = ct.split(";");
                mime = parts[0].trim();
                for (String p : parts) {
                    String t = p.trim().toLowerCase(Locale.US);
                    if (t.startsWith("charset=")) {
                        encoding = t.substring(8).trim();
                    }
                }
            }
            Map<String, String> respHeaders = new HashMap<>();
            respHeaders.put("Access-Control-Allow-Origin", "*");
            String cl = conn.getHeaderField("Content-Length");
            if (cl != null) respHeaders.put("Content-Length", cl);
            String cr = conn.getHeaderField("Content-Range");
            if (cr != null) respHeaders.put("Content-Range", cr);
            String ar = conn.getHeaderField("Accept-Ranges");
            if (ar != null) respHeaders.put("Accept-Ranges", ar);
            if ("1".equals(download)) {
                String safe = name.isEmpty() ? "download" : name.replaceAll("[\\\\/:*?\"<>|]", "_");
                respHeaders.put("Content-Disposition", "attachment; filename=\"" + safe + "\"");
            }
            InputStream is = status >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String reason = status == 206 ? "Partial Content" : "OK";
            return new WebResourceResponse(mime, encoding, status, reason, respHeaders, is);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isDisallowedProxyTarget(String targetUrl) {
        try {
            String host = Uri.parse(targetUrl).getHost();
            if (host == null) return true;
            // Host literal berupa alamat IP (bukan nama domain)?
            if (Build.VERSION.SDK_INT >= 29 ? InetAddresses.isNumericAddress(host) : looksLikeIpLiteral(host)) {
                InetAddress addr = InetAddress.getByName(host);
                return addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isAnyLocalAddress();
            }
            String h = host.toLowerCase(Locale.US);
            return h.equals("localhost") || h.endsWith(".local");
        } catch (Exception e) {
            return true; // gagal parse -> tolak demi aman
        }
    }

    private boolean looksLikeIpLiteral(String host) {
        return host.matches("^[0-9.]+$") || host.contains(":");
    }

    private String guessMimeType(String path) {
        String lower = path.toLowerCase(Locale.US);
        if (lower.endsWith(".html")) return "text/html";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".ico")) return "image/x-icon";
        String ext = MimeTypeMap.getFileExtensionFromUrl(lower);
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime != null ? mime : "application/octet-stream";
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    public void onBackPressed() {
        if (this.webView != null && this.webView.canGoBack()) {
            this.webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (this.apiExecutor != null) {
            this.apiExecutor.shutdownNow();
        }
        super.onDestroy();
    }

    private class ShadowNativeBridge {
        @JavascriptInterface
        public void apiCall(final String id, final String method, final String pathWithQuery, final String bodyJson) {
            MainActivity.this.apiExecutor.execute(() -> {
                ShadowApi.ApiResponse res = ShadowApi.handleRequest(method, pathWithQuery, bodyJson);
                MainActivity.this.runOnUiThread(() -> {
                    String safeId = JSONObject.quote(id);
                    String safeBody = JSONObject.quote(res.body != null ? res.body : "{}");
                    String js = "window.__shadowResolve && window.__shadowResolve("
                            + safeId + "," + res.status + "," + safeBody + ");";
                    MainActivity.this.webView.evaluateJavascript(js, null);
                });
            });
        }
    }
}
