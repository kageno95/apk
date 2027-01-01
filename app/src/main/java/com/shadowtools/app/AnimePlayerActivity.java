package com.shadowtools.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dedicated streaming player Activity for Anime episodes (Sub Indo).
 * Automatically picks the user's preferred default resolution from AnimeStore,
 * offers quality + server mirror switching, Prev/Next episode navigation,
 * and landscape fullscreen support.
 */
public class AnimePlayerActivity extends Activity {

    static final String EXTRA_EPISODE_ID = "episode_id";
    static final String EXTRA_ANIME_ID = "anime_id";
    static final String EXTRA_ANIME_TITLE = "anime_title";
    static final String EXTRA_POSTER = "poster";
    static final String EXTRA_EPISODE_TITLE = "episode_title";

    private ExecutorService exec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AnimeStore store;

    private String episodeId;
    private String animeId;
    private String animeTitle;
    private String poster;
    private String episodeTitle;
    private String currentStreamUrl = "";
    private String currentQuality = "Auto";
    private String activeServerId = "";

    private AnimeApi.EpisodeDetail currentDetail;

    // UI refs
    private FrameLayout root;
    private LinearLayout normalShell;
    private FrameLayout playerBox;
    private WebView webView;
    private ProgressBar playerSpinner;
    private TextView playerStatusText;
    private TextView titleView;
    private TextView subView;
    private LinearLayout qualityRow;
    private LinearLayout serverRow;
    private TextView prevBtn;
    private TextView nextBtn;

    // Fullscreen custom view support
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private FrameLayout fullscreenContainer;
    private boolean isLandscape = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            w.setStatusBarColor(Color.BLACK);
            w.setNavigationBarColor(AnimeTheme.BG);
        }

        exec = Executors.newCachedThreadPool();
        store = new AnimeStore(this);

        Intent intent = getIntent();
        episodeId = intent.getStringExtra(EXTRA_EPISODE_ID);
        animeId = intent.getStringExtra(EXTRA_ANIME_ID);
        animeTitle = intent.getStringExtra(EXTRA_ANIME_TITLE);
        poster = intent.getStringExtra(EXTRA_POSTER);
        episodeTitle = intent.getStringExtra(EXTRA_EPISODE_TITLE);

        if (episodeId == null || episodeId.isEmpty()) {
            Toast.makeText(this, "Episode tidak valid", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        buildUi();
        setContentView(root);
        loadEpisode(episodeId);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updatePlayerHeight();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        if (exec != null) exec.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (customView != null) {
            exitFullscreenView();
            return;
        }
        if (isLandscape) {
            toggleOrientation();
            return;
        }
        super.onBackPressed();
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        normalShell = new LinearLayout(this);
        normalShell.setOrientation(LinearLayout.VERTICAL);

        // Top bar
        LinearLayout topBar = row();
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(10), dp(12), dp(10));
        topBar.setBackgroundColor(Color.BLACK);

        FrameLayout backBtn = new FrameLayout(this);
        backBtn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
        backBtn.addView(new ShadowIconView(this, "arrow_left", AnimeTheme.TEXT),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        backBtn.setOnClickListener(v -> finish());
        topBar.addView(backBtn, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 10, 0));

        LinearLayout tCol = col();
        titleView = text(episodeTitle != null ? episodeTitle : "Memuat Episode...", 13.5f, AnimeTheme.TEXT, true);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        subView = text(animeTitle != null ? animeTitle : "Sub Indo", 10.5f, AnimeTheme.ACCENT_LIGHT, false);
        subView.setMaxLines(1);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        tCol.addView(titleView);
        tCol.addView(subView);
        topBar.addView(tCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView fsBtn = text("Layar Penuh", 11f, AnimeTheme.TEXT, true);
        fsBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        fsBtn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
        fsBtn.setOnClickListener(v -> toggleOrientation());
        topBar.addView(fsBtn);

        normalShell.addView(topBar, match());

        // Video player container (16:9 in portrait)
        playerBox = new FrameLayout(this);
        playerBox.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setSupportMultipleWindows(false); // block popup ads
        ws.setJavaScriptCanOpenWindowsAutomatically(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return true;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
                if (!"http".equals(scheme) && !"https".equals(scheme)) {
                    return true; // block intent:// or ad redirects
                }
                // Keep navigation inside the same embed host to avoid redirect ads
                String currentHost = currentStreamUrl.isEmpty() ? "" : safeHost(currentStreamUrl);
                String targetHost = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
                if (!currentHost.isEmpty() && !targetHost.isEmpty()
                        && !targetHost.endsWith(currentHost) && !currentHost.endsWith(targetHost)) {
                    // Only allow main frame if user explicitly switches server
                    return request.isForMainFrame();
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (playerSpinner != null) playerSpinner.setVisibility(View.GONE);
                if (playerStatusText != null) playerStatusText.setVisibility(View.GONE);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (customView != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                customView = view;
                customCallback = callback;
                fullscreenContainer.addView(view, matchFrame());
                fullscreenContainer.setVisibility(View.VISIBLE);
                normalShell.setVisibility(View.GONE);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                hideSystemBars();
            }

            @Override
            public void onHideCustomView() {
                exitFullscreenView();
            }
        });

        playerBox.addView(webView, matchFrame());

        playerSpinner = new ProgressBar(this);
        playerBox.addView(playerSpinner, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));

        playerStatusText = text("Memuat player...", 12f, AnimeTheme.TEXT_SEC, false);
        FrameLayout.LayoutParams stLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        stLp.topMargin = dp(42);
        playerBox.addView(playerStatusText, stLp);

        normalShell.addView(playerBox, match());
        updatePlayerHeight();

        // Controls below player
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout controls = col();
        controls.setPadding(dp(16), dp(14), dp(16), dp(28));

        // Prev / Next Episode row
        LinearLayout navRow = row();
        prevBtn = text("← Ep Sebelumnya", 12.5f, AnimeTheme.TEXT, true);
        prevBtn.setGravity(Gravity.CENTER);
        prevBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        prevBtn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x336366F1));
        prevBtn.setEnabled(false);
        prevBtn.setAlpha(0.4f);

        nextBtn = text("Ep Selanjutnya →", 12.5f, Color.WHITE, true);
        nextBtn.setGravity(Gravity.CENTER);
        nextBtn.setPadding(dp(12), dp(11), dp(12), dp(11));
        nextBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(12), 0x44FFFFFF));
        nextBtn.setEnabled(false);
        nextBtn.setAlpha(0.4f);

        navRow.addView(prevBtn, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 6, 0));
        navRow.addView(nextBtn, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 6, 0, 0, 0));
        controls.addView(navRow, margins(match(), 0, 0, 0, 18));

        // Quality picker
        controls.addView(text("Kualitas / Resolusi", 13f, AnimeTheme.TEXT, true), margins(wrap(), 0, 0, 0, 8));
        HorizontalScrollView qHsv = new HorizontalScrollView(this);
        qHsv.setHorizontalScrollBarEnabled(false);
        qualityRow = row();
        qHsv.addView(qualityRow);
        controls.addView(qHsv, margins(match(), 0, 0, 0, 16));

        // Server mirrors
        controls.addView(text("Server Mirror Streaming", 13f, AnimeTheme.TEXT, true), margins(wrap(), 0, 0, 0, 8));
        HorizontalScrollView sHsv = new HorizontalScrollView(this);
        sHsv.setHorizontalScrollBarEnabled(false);
        serverRow = row();
        sHsv.addView(serverRow);
        controls.addView(sHsv, margins(match(), 0, 0, 0, 18));

        // Fallback external browser button
        TextView openExt = text("Video tidak muncul? Buka di Browser Eksternal", 12f, AnimeTheme.ACCENT_LIGHT, true);
        openExt.setGravity(Gravity.CENTER);
        openExt.setPadding(dp(14), dp(12), dp(14), dp(12));
        openExt.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), dp(12), 0x336366F1));
        openExt.setOnClickListener(v -> {
            if (currentStreamUrl != null && !currentStreamUrl.isEmpty()) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(currentStreamUrl)));
                } catch (Exception e) {
                    toast("Tidak bisa membuka browser.");
                }
            } else {
                toast("URL streaming belum siap.");
            }
        });
        controls.addView(openExt, match());

        TextView tip = text("Subtitle Indonesia otomatis tersedia di player. Jika server terasa lambat, coba pilih mirror lain di atas.", 11f, AnimeTheme.DIM, false);
        tip.setGravity(Gravity.CENTER);
        controls.addView(tip, margins(match(), 8, 12, 8, 0));

        sv.addView(controls, match());
        normalShell.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(normalShell, matchFrame());

        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        root.addView(fullscreenContainer, matchFrame());
    }

    private void updatePlayerHeight() {
        if (playerBox == null) return;
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE
                ? ViewGroup.LayoutParams.MATCH_PARENT
                : Math.round(w * 9f / 16f);
        playerBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
    }

    private void toggleOrientation() {
        isLandscape = !isLandscape;
        setRequestedOrientation(isLandscape
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
    }

    private void exitFullscreenView() {
        if (customView != null) {
            fullscreenContainer.removeView(customView);
            customView = null;
        }
        if (customCallback != null) {
            customCallback.onCustomViewHidden();
            customCallback = null;
        }
        fullscreenContainer.setVisibility(View.GONE);
        normalShell.setVisibility(View.VISIBLE);
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        showSystemBars();
    }

    private void hideSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        );
    }

    private void showSystemBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
    }

    private void loadEpisode(String epId) {
        episodeId = epId;
        showPlayerLoading("Mengambil link streaming Sub Indo...");
        qualityRow.removeAllViews();
        serverRow.removeAllViews();

        exec.execute(() -> {
            try {
                AnimeApi.EpisodeDetail ed = AnimeApi.fetchEpisode(epId);
                main.post(() -> {
                    currentDetail = ed;
                    episodeTitle = ed.title;
                    titleView.setText(ed.title);
                    if (animeId != null && !animeId.isEmpty()) {
                        store.addHistory(animeId, animeTitle, poster, epId, ed.title);
                    }
                    setupPrevNext(ed);
                    selectPreferredQualityAndPlay(ed);
                });
            } catch (Exception e) {
                main.post(() -> {
                    playerSpinner.setVisibility(View.GONE);
                    playerStatusText.setVisibility(View.VISIBLE);
                    playerStatusText.setText("Gagal memuat: " + e.getMessage());
                });
            }
        });
    }

    private void setupPrevNext(AnimeApi.EpisodeDetail ed) {
        boolean hasPrev = ed.prevEpisodeId != null && !ed.prevEpisodeId.isEmpty();
        prevBtn.setEnabled(hasPrev);
        prevBtn.setAlpha(hasPrev ? 1f : 0.4f);
        prevBtn.setOnClickListener(hasPrev ? v -> loadEpisode(ed.prevEpisodeId) : null);

        boolean hasNext = ed.nextEpisodeId != null && !ed.nextEpisodeId.isEmpty();
        nextBtn.setEnabled(hasNext);
        nextBtn.setAlpha(hasNext ? 1f : 0.4f);
        nextBtn.setOnClickListener(hasNext ? v -> loadEpisode(ed.nextEpisodeId) : null);
    }

    private void selectPreferredQualityAndPlay(AnimeApi.EpisodeDetail ed) {
        String pref = store.getDefaultQuality(); // Auto, 1080p, 720p, 480p, 360p

        if ("Auto".equalsIgnoreCase(pref) || ed.qualities.isEmpty()) {
            currentQuality = "Auto";
            activeServerId = "";
            renderQualityChips(ed);
            renderServerChips(null);
            if (!ed.defaultStreamingUrl.isEmpty()) {
                playEmbedUrl(ed.defaultStreamingUrl);
            } else if (!ed.qualities.isEmpty() && !ed.qualities.get(0).servers.isEmpty()) {
                AnimeApi.QualityGroup qg = ed.qualities.get(0);
                currentQuality = qg.title;
                renderQualityChips(ed);
                renderServerChips(qg);
                resolveAndPlay(qg.servers.get(0));
            }
            return;
        }

        // Find exact match first
        AnimeApi.QualityGroup matched = null;
        for (AnimeApi.QualityGroup qg : ed.qualities) {
            if (qg.title.equalsIgnoreCase(pref)) {
                matched = qg;
                break;
            }
        }
        // Fallback: pick highest available <= preference, or last available
        if (matched == null) {
            int targetNum = parseRes(pref);
            int bestDiff = Integer.MAX_VALUE;
            for (AnimeApi.QualityGroup qg : ed.qualities) {
                int diff = Math.abs(parseRes(qg.title) - targetNum);
                if (diff < bestDiff) {
                    bestDiff = diff;
                    matched = qg;
                }
            }
        }

        if (matched != null && !matched.servers.isEmpty()) {
            currentQuality = matched.title;
            renderQualityChips(ed);
            renderServerChips(matched);
            resolveAndPlay(matched.servers.get(0));
        } else if (!ed.defaultStreamingUrl.isEmpty()) {
            currentQuality = "Auto";
            renderQualityChips(ed);
            renderServerChips(null);
            playEmbedUrl(ed.defaultStreamingUrl);
        }
    }

    private void renderQualityChips(AnimeApi.EpisodeDetail ed) {
        qualityRow.removeAllViews();

        // Auto (defaultStreamingUrl)
        if (!ed.defaultStreamingUrl.isEmpty()) {
            boolean act = "Auto".equalsIgnoreCase(currentQuality);
            TextView autoChip = chip("Auto", act);
            autoChip.setOnClickListener(v -> {
                currentQuality = "Auto";
                activeServerId = "";
                renderQualityChips(ed);
                renderServerChips(null);
                playEmbedUrl(ed.defaultStreamingUrl);
            });
            qualityRow.addView(autoChip, margins(wrap(), 0, 0, 8, 0));
        }

        for (AnimeApi.QualityGroup qg : ed.qualities) {
            boolean act = qg.title.equalsIgnoreCase(currentQuality);
            TextView c = chip(qg.title, act);
            c.setOnClickListener(v -> {
                currentQuality = qg.title;
                renderQualityChips(ed);
                renderServerChips(qg);
                if (!qg.servers.isEmpty()) {
                    resolveAndPlay(qg.servers.get(0));
                }
            });
            qualityRow.addView(c, margins(wrap(), 0, 0, 8, 0));
        }
    }

    private void renderServerChips(AnimeApi.QualityGroup qg) {
        serverRow.removeAllViews();
        if (qg == null || qg.servers.isEmpty()) {
            TextView def = text("Server Default (Otomatis)", 11.5f, AnimeTheme.MUTED, false);
            def.setPadding(dp(12), dp(8), dp(12), dp(8));
            def.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999)));
            serverRow.addView(def);
            return;
        }
        for (AnimeApi.ServerOption srv : qg.servers) {
            boolean act = srv.serverId.equals(activeServerId);
            TextView c = chip(srv.title, act);
            c.setOnClickListener(v -> {
                resolveAndPlay(srv);
                renderServerChips(qg);
            });
            serverRow.addView(c, margins(wrap(), 0, 0, 8, 0));
        }
    }

    private void resolveAndPlay(AnimeApi.ServerOption srv) {
        activeServerId = srv.serverId;
        showPlayerLoading("Menghubungkan ke " + srv.title + " (" + srv.quality + ")...");
        exec.execute(() -> {
            try {
                String embedUrl = AnimeApi.resolveServerUrl(srv.serverId);
                main.post(() -> playEmbedUrl(embedUrl));
            } catch (Exception e) {
                main.post(() -> {
                    playerSpinner.setVisibility(View.GONE);
                    playerStatusText.setVisibility(View.VISIBLE);
                    playerStatusText.setText("Server " + srv.title + " gagal: " + e.getMessage());
                    toast("Coba pilih server mirror lain");
                });
            }
        });
    }

    private void playEmbedUrl(String url) {
        currentStreamUrl = url;
        showPlayerLoading("Memuat video player...");
        webView.loadUrl(url);
    }

    private void showPlayerLoading(String msg) {
        playerSpinner.setVisibility(View.VISIBLE);
        playerStatusText.setVisibility(View.VISIBLE);
        playerStatusText.setText(msg);
    }

    private TextView chip(String label, boolean active) {
        TextView tv = text(label, 12f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
        tv.setPadding(dp(14), dp(8), dp(14), dp(8));
        tv.setBackground(active
                ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                : AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
        return tv;
    }

    private int parseRes(String s) {
        if (s == null) return 720;
        String digits = s.replaceAll("[^0-9]", "");
        try {
            return Integer.parseInt(digits);
        } catch (Exception e) {
            return 720;
        }
    }

    private String safeHost(String url) {
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private LinearLayout col() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private TextView text(String s, float sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(s == null ? "" : s);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT_BOLD);
        return tv;
    }

    private int dp(float v) {
        return AnimeTheme.dp(this, v);
    }

    private LinearLayout.LayoutParams match() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private FrameLayout.LayoutParams matchFrame() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout.LayoutParams margins(LinearLayout.LayoutParams lp, int l, int t, int r, int b) {
        lp.setMargins(dp(l), dp(t), dp(r), dp(b));
        return lp;
    }
}
