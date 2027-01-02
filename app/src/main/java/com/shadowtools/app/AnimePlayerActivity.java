package com.shadowtools.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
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
import android.view.animation.DecelerateInterpolator;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ShadowNime dedicated streaming video player:
 * - Sleek 16:9 WebView player with ad/popup blocking & landscape fullscreen
 * - Quick skip bar: Prev Ep, -10s, +10s, Skip OP (+85s configurable), Next Ep
 * - Animated skip HUD feedback badge over the player
 * - Slide-up bottom sheet modals for Quality, Mirror Server, and Playback Speed
 * - Auto-next episode toggle + automatic local progress tracking (HTML5 <video> polling)
 * - In-place horizontal Episode List strip (with watched crimson bars) + Grid toggle & Sort
 * - Zero login, zero premium, zero chat, zero report/like clutter.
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
    private String activeServerName = "Default";
    private float currentSpeed = 1.0f;
    private boolean autoNext = true;
    private int skipIntroSec = 85;
    private boolean epListReversed = false;
    private boolean epListGridMode = false;
    private boolean autoNextTriggered = false;
    private boolean isLandscape = false;
    private boolean isPolling = false;
    private boolean pageAlive = true;
    private boolean defaultUrlAttempted = false;
    private final Set<String> failedMirrors = new HashSet<>();

    private AnimeApi.EpisodeDetail currentDetail;
    private AnimeApi.AnimeDetail animeDetail;
    private AnimeApi.QualityGroup activeQualityGroup;

    // UI refs
    private FrameLayout root;
    private LinearLayout normalShell;
    private LinearLayout topBar;
    private FrameLayout playerBox;
    private WebView webView;
    private ProgressBar playerSpinner;
    private TextView playerStatusText;
    private LinearLayout playerErrorActions;
    private TextView skipHudBadge;
    private LinearLayout landscapeHud;
    private TextView liveTimeBadge;
    private LinearLayout controlStrip;
    private ScrollView bodyScroll;

    private TextView titleView;
    private TextView subView;
    private ShadowIconView fsBtnIcon;

    // Skip/transport strip refs
    private LinearLayout prevEpBtn;
    private LinearLayout nextEpBtn;
    private TextView skipOpLabel;

    // Action pill bar refs
    private LinearLayout autoNextPill;
    private TextView autoNextText;
    private View autoNextDot;
    private TextView qualityPillText;
    private TextView mirrorPillText;
    private TextView speedPillText;

    // Info & Episode list refs
    private ImageView infoPosterImg;
    private TextView infoAnimeTitle;
    private TextView infoEpMeta;
    private TextView infoSynopsis;
    private TextView epCountBadge;
    private LinearLayout epContainer;
    private ShadowIconView epLayoutToggleIco;

    // Bottom sheet modal overlay
    private FrameLayout sheetScrim;
    private LinearLayout sheetCard;

    // Fullscreen custom view support
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;
    private FrameLayout fullscreenContainer;

    private final Runnable progressPoller = new Runnable() {
        @Override
        public void run() {
            if (!pageAlive || webView == null) return;
            pollVideoState();
            if (isPolling) {
                main.postDelayed(this, 2200L);
            }
        }
    };

    private final Runnable hideHudRunnable = () -> {
        if (skipHudBadge != null) {
            skipHudBadge.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(200L)
                    .withEndAction(() -> skipHudBadge.setVisibility(View.GONE)).start();
        }
    };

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
        autoNext = store.isAutoNext();
        skipIntroSec = store.getSkipIntroSec();
        currentSpeed = store.getPlaybackSpeed();

        Intent intent = getIntent();
        episodeId = intent.getStringExtra(EXTRA_EPISODE_ID);
        animeId = intent.getStringExtra(EXTRA_ANIME_ID);
        animeTitle = intent.getStringExtra(EXTRA_ANIME_TITLE);
        poster = intent.getStringExtra(EXTRA_POSTER);
        episodeTitle = intent.getStringExtra(EXTRA_EPISODE_TITLE);

        if (episodeId == null || episodeId.isEmpty()) {
            toast("Episode tidak valid");
            finish();
            return;
        }

        buildUi();
        setContentView(root);
        loadAnimeContext();
        loadEpisode(episodeId);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE;
        applyOrientationLayout();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isPolling = false;
        main.removeCallbacks(progressPoller);
        if (webView != null) webView.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
        if (pageAlive) {
            isPolling = true;
            main.removeCallbacks(progressPoller);
            main.postDelayed(progressPoller, 1800L);
        }
    }

    @Override
    protected void onDestroy() {
        pageAlive = false;
        isPolling = false;
        main.removeCallbacksAndMessages(null);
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
        if (sheetScrim != null && sheetScrim.getVisibility() == View.VISIBLE) {
            closeBottomSheet();
            return;
        }
        if (customView != null) {
            exitFullscreenView();
            return;
        }
        if (isLandscape) {
            toggleOrientation();
            return;
        }
        closePlayer();
    }

    private void closePlayer() {
        finish();
        overridePendingTransition(R.anim.shadow_page_pop_enter, R.anim.shadow_modal_exit);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void buildUi() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        normalShell = col();

        // Top Bar with safe-area top inset so it never collides with status bar / notch
        topBar = row();
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(14), dp(12), dp(10));
        topBar.setBackgroundColor(AnimeTheme.BG);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int topInset;
            int bottomInset;
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                topInset = insets.getInsets(android.view.WindowInsets.Type.statusBars() | android.view.WindowInsets.Type.displayCutout()).top;
                bottomInset = insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
            } else {
                topInset = insets.getSystemWindowInsetTop();
                bottomInset = insets.getSystemWindowInsetBottom();
            }
            if (topBar != null && !isLandscape) {
                topBar.setPadding(dp(12), Math.max(dp(14), topInset + dp(10)), dp(12), dp(10));
            }
            if (bodyScroll != null) {
                bodyScroll.setPadding(0, 0, 0, Math.max(0, bottomInset));
            }
            return insets;
        });

        FrameLayout backBtn = iconCircle("arrow_left", Color.WHITE, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 36);
        backBtn.setOnClickListener(v -> closePlayer());
        topBar.addView(backBtn, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 10, 0));

        LinearLayout tCol = col();
        titleView = text(episodeTitle != null ? episodeTitle : "Memuat Episode...", 13.5f, Color.WHITE, true);
        titleView.setMaxLines(1);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        subView = text(animeTitle != null ? animeTitle : "ShadowNime", 10.5f, AnimeTheme.ACCENT_LIGHT, false);
        subView.setMaxLines(1);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        tCol.addView(titleView);
        tCol.addView(subView);
        topBar.addView(tCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout reloadBtn = iconCircle("refresh", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 34);
        reloadBtn.setOnClickListener(v -> {
            if (!currentStreamUrl.isEmpty()) {
                playEmbedUrl(currentStreamUrl);
                toast("Memuat ulang stream...");
            }
        });
        topBar.addView(reloadBtn, margins(new LinearLayout.LayoutParams(dp(34), dp(34)), 8, 0, 6, 0));

        FrameLayout fsBtn = iconCircle("fullscreen", Color.WHITE, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 34);
        fsBtnIcon = (ShadowIconView) fsBtn.getChildAt(0);
        fsBtn.setOnClickListener(v -> toggleOrientation());
        topBar.addView(fsBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));

        normalShell.addView(topBar, match());

        // 16:9 Player container
        playerBox = new FrameLayout(this);
        playerBox.setBackgroundColor(Color.BLACK);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.BLACK);
        if (!BuildConfig.DEBUG) {
            WebView.setWebContentsDebuggingEnabled(false);
        }
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setDatabaseEnabled(true);
        ws.setMediaPlaybackRequiresUserGesture(false);
        ws.setLoadWithOverviewMode(true);
        ws.setUseWideViewPort(true);
        ws.setSupportMultipleWindows(false);
        ws.setJavaScriptCanOpenWindowsAutomatically(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setGeolocationEnabled(false);
        ws.setSaveFormData(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        ws.setUserAgentString("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (uri == null) return true;
                String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);
                if (!"http".equals(scheme) && !"https".equals(scheme)) {
                    return true;
                }
                // Allow server-side HTTP redirects (e.g. desustream -> CDN host)
                if (request.isRedirect()) {
                    return false;
                }
                String currentHost = currentStreamUrl.isEmpty() ? "" : safeHost(currentStreamUrl);
                String targetHost = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.US);
                if (!currentHost.isEmpty() && !targetHost.isEmpty()
                        && !targetHost.endsWith(currentHost) && !currentHost.endsWith(targetHost)) {
                    return request.isForMainFrame();
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                if (playerSpinner != null) playerSpinner.setVisibility(View.GONE);
                if (playerStatusText != null && playerErrorActions != null
                        && playerErrorActions.getVisibility() != View.VISIBLE) {
                    playerStatusText.setVisibility(View.GONE);
                }
                applyPlaybackSpeedJs(currentSpeed);
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame() && pageAlive) {
                    String desc = error != null && error.getDescription() != null
                            ? error.getDescription().toString() : "Koneksi ke player terputus.";
                    showPlayerError("Mirror gagal dimuat: " + desc);
                }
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

        playerStatusText = text("Memuat player ShadowNime...", 11.5f, AnimeTheme.TEXT_SEC, false);
        playerStatusText.setGravity(Gravity.CENTER);
        playerStatusText.setPadding(dp(18), 0, dp(18), 0);
        FrameLayout.LayoutParams stLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        stLp.topMargin = dp(28);
        playerBox.addView(playerStatusText, stLp);

        playerErrorActions = row();
        playerErrorActions.setGravity(Gravity.CENTER);
        playerErrorActions.setVisibility(View.GONE);

        TextView retryBtn = text("Coba Lagi", 11f, Color.WHITE, true);
        retryBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        retryBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        retryBtn.setOnClickListener(v -> loadEpisode(episodeId, true));
        playerErrorActions.addView(retryBtn, margins(wrap(), 0, 0, 6, 0));

        TextView switchBtn = text("Ganti Mirror", 11f, Color.WHITE, true);
        switchBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        switchBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x33FFFFFF));
        switchBtn.setOnClickListener(v -> openMirrorSheet());
        playerErrorActions.addView(switchBtn, margins(wrap(), 0, 0, 6, 0));

        TextView browserBtn = text("Browser", 11f, AnimeTheme.ACCENT_LIGHT, true);
        browserBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        browserBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), 0x333B82F6));
        browserBtn.setOnClickListener(v -> openExternalStream());
        playerErrorActions.addView(browserBtn, wrap());

        FrameLayout.LayoutParams errLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        errLp.topMargin = dp(78);
        playerBox.addView(playerErrorActions, errLp);

        // Animated Skip HUD Feedback Badge (top center overlay)
        skipHudBadge = text("", 12f, Color.WHITE, true);
        skipHudBadge.setPadding(dp(14), dp(7), dp(14), dp(7));
        skipHudBadge.setBackground(AnimeTheme.pill(Color.parseColor("#CC0B0D13"), AnimeTheme.ACCENT_BORDER, dp(1)));
        skipHudBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams hudLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hudLp.topMargin = dp(14);
        playerBox.addView(skipHudBadge, hudLp);

        // Compact live timestamp pill (bottom-left of player when HTML5 video exposes currentTime)
        liveTimeBadge = text("", 9.8f, Color.WHITE, true);
        liveTimeBadge.setPadding(dp(8), dp(3.5f), dp(8), dp(3.5f));
        liveTimeBadge.setBackground(AnimeTheme.pill(Color.parseColor("#AA0B0D13"), 0, 0));
        liveTimeBadge.setVisibility(View.GONE);
        FrameLayout.LayoutParams ltLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        ltLp.setMargins(dp(10), 0, 0, dp(10));
        playerBox.addView(liveTimeBadge, ltLp);

        // Minimal floating corner HUD visible only in landscape mode
        landscapeHud = buildLandscapeHud();
        landscapeHud.setVisibility(View.GONE);
        FrameLayout.LayoutParams lsLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
        lsLp.setMargins(0, dp(10), dp(12), 0);
        playerBox.addView(landscapeHud, lsLp);

        normalShell.addView(playerBox, match());

        // Docked Transport & Skip Controls Bar directly under 16:9 player
        controlStrip = buildControlStrip();
        normalShell.addView(controlStrip, match());

        // Scrollable controls & episode list below
        bodyScroll = new ScrollView(this);
        bodyScroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(dp(14), dp(12), dp(14), dp(32));

        // Action Pill Bar (Autonext, Quality, Mirror, Speed, External)
        body.addView(buildActionPillBar(), margins(match(), 0, 0, 0, 14));

        // Anime info card (poster + title + episode meta + synopsis snippet)
        body.addView(buildInfoCard(), margins(match(), 0, 0, 0, 18));

        // Episode List Section (matches ref1.mp4 horizontal strip + optional grid toggle & sort)
        LinearLayout epHead = row();
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        epHead.addView(text("Episode List", 15.5f, AnimeTheme.TEXT, true), margins(wrap(), 0, 0, 8, 0));
        epCountBadge = miniBadge("...", AnimeTheme.SURFACE_2, AnimeTheme.MUTED);
        epHead.addView(epCountBadge);
        View sp = new View(this);
        epHead.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));

        FrameLayout layoutBtn = iconCircle("grid", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 32);
        epLayoutToggleIco = (ShadowIconView) layoutBtn.getChildAt(0);
        layoutBtn.setOnClickListener(v -> {
            epListGridMode = !epListGridMode;
            epLayoutToggleIco.setIconName(epListGridMode ? "list" : "grid");
            renderEpisodeList();
            AnimeTheme.animateEnter(epContainer, 0f, 6f, 180L);
        });
        epHead.addView(layoutBtn, margins(new LinearLayout.LayoutParams(dp(32), dp(32)), 0, 0, 6, 0));

        FrameLayout sortBtn = iconCircle("sort", AnimeTheme.ACCENT_LIGHT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 32);
        sortBtn.setOnClickListener(v -> {
            epListReversed = !epListReversed;
            renderEpisodeList();
            AnimeTheme.animateEnter(epContainer, 0f, 6f, 180L);
        });
        epHead.addView(sortBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));
        body.addView(epHead, margins(match(), 0, 0, 0, 11));

        epContainer = col();
        body.addView(epContainer, match());

        // Helpful subtle note
        TextView tip = text("Gunakan tombol Skip OP atau ±10d untuk lompat cepat. Jika mirror mengunci kontrol atau lambat, ganti Mirror atau pilih Kualitas lain.",
                10.8f, AnimeTheme.DIM, false);
        tip.setGravity(Gravity.CENTER);
        tip.setLineSpacing(0f, 1.25f);
        body.addView(tip, margins(match(), 6, 20, 6, 0));

        bodyScroll.addView(body, match());
        normalShell.addView(bodyScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(normalShell, matchFrame());

        // Fullscreen container for HTML5 custom views
        fullscreenContainer = new FrameLayout(this);
        fullscreenContainer.setBackgroundColor(Color.BLACK);
        fullscreenContainer.setVisibility(View.GONE);
        root.addView(fullscreenContainer, matchFrame());

        // Slide-up Bottom Sheet Modal host (Quality / Mirror / Speed picker)
        sheetScrim = new FrameLayout(this);
        sheetScrim.setBackgroundColor(Color.parseColor("#B3000000"));
        sheetScrim.setVisibility(View.GONE);
        sheetScrim.setClickable(true);
        sheetScrim.setOnClickListener(v -> closeBottomSheet());

        sheetCard = col();
        sheetCard.setPadding(dp(16), dp(12), dp(16), dp(22));
        GradientDrawable sBg = new GradientDrawable();
        sBg.setColor(AnimeTheme.SURFACE);
        sBg.setStroke(dp(1), AnimeTheme.STROKE);
        sBg.setCornerRadii(new float[]{dp(20), dp(20), dp(20), dp(20), 0, 0, 0, 0});
        sheetCard.setBackground(sBg);
        sheetCard.setClickable(true);
        sheetScrim.addView(sheetCard, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        root.addView(sheetScrim, matchFrame());

        applyOrientationLayout();
    }

    private LinearLayout buildControlStrip() {
        LinearLayout strip = row();
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setBackgroundColor(Color.parseColor("#0F121B"));
        strip.setPadding(dp(8), dp(8), dp(8), dp(8));

        // Prev Ep
        prevEpBtn = stripBtn("skip_prev", "Prev", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, 0);
        prevEpBtn.setEnabled(false);
        prevEpBtn.setAlpha(0.4f);
        strip.addView(prevEpBtn, margins(new LinearLayout.LayoutParams(0, dp(38), 1f), 0, 0, 5, 0));

        // -10s
        LinearLayout rwBtn = stripBtn("rewind_10", "-10d", Color.WHITE, AnimeTheme.SURFACE_2, 0);
        rwBtn.setOnClickListener(v -> seekRelative(-10, "-10 dtk"));
        strip.addView(rwBtn, margins(new LinearLayout.LayoutParams(0, dp(38), 1f), 0, 0, 5, 0));

        // +10s
        LinearLayout fwBtn = stripBtn("forward_10", "+10d", Color.WHITE, AnimeTheme.SURFACE_2, 0);
        fwBtn.setOnClickListener(v -> seekRelative(10, "+10 dtk"));
        strip.addView(fwBtn, margins(new LinearLayout.LayoutParams(0, dp(38), 1f), 0, 0, 5, 0));

        // Skip OP (+85s / configurable)
        LinearLayout opBtn = col();
        opBtn.setGravity(Gravity.CENTER);
        opBtn.setBackground(AnimeTheme.ripple(AnimeTheme.GOLD_SOFT, AnimeTheme.GOLD_BORDER, dp(1), dp(10), 0x33FBBF24));
        LinearLayout opInner = row();
        opInner.setGravity(Gravity.CENTER);
        opInner.addView(new ShadowIconView(this, "fast_forward", AnimeTheme.GOLD),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 4, 0));
        skipOpLabel = text("OP +" + skipIntroSec + "d", 10.5f, AnimeTheme.GOLD, true);
        skipOpLabel.setSingleLine(true);
        opInner.addView(skipOpLabel);
        opBtn.addView(opInner, wrap());
        opBtn.setOnClickListener(v -> seekRelative(skipIntroSec, "Skip OP +" + skipIntroSec + " dtk"));
        AnimeTheme.applyPressScale(opBtn);
        strip.addView(opBtn, margins(new LinearLayout.LayoutParams(0, dp(38), 1.35f), 0, 0, 5, 0));

        // Next Ep
        nextEpBtn = stripBtn("skip_next", "Next", Color.WHITE, AnimeTheme.ACCENT, 0);
        nextEpBtn.setEnabled(false);
        nextEpBtn.setAlpha(0.4f);
        strip.addView(nextEpBtn, new LinearLayout.LayoutParams(0, dp(38), 1f));

        return strip;
    }

    private LinearLayout stripBtn(String icon, String label, int fg, int bg, int stroke) {
        LinearLayout b = row();
        b.setGravity(Gravity.CENTER);
        b.setBackground(AnimeTheme.ripple(bg, stroke, stroke != 0 ? dp(1) : 0, dp(10), 0x33FFFFFF));
        b.addView(new ShadowIconView(this, icon, fg),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 4, 0));
        TextView tv = text(label, 10.5f, fg, true);
        tv.setSingleLine(true);
        b.addView(tv);
        AnimeTheme.applyPressScale(b);
        return b;
    }

    private LinearLayout buildLandscapeHud() {
        LinearLayout hud = row();
        hud.setGravity(Gravity.CENTER_VERTICAL);
        hud.setPadding(dp(6), dp(5), dp(6), dp(5));
        hud.setBackground(AnimeTheme.pill(Color.parseColor("#AA0B0D13"), Color.parseColor("#44FFFFFF"), dp(1)));

        TextView rw = text("-10d", 10.5f, Color.WHITE, true);
        rw.setPadding(dp(8), dp(4), dp(8), dp(4));
        rw.setOnClickListener(v -> seekRelative(-10, "-10 dtk"));
        hud.addView(rw);

        TextView fw = text("+10d", 10.5f, Color.WHITE, true);
        fw.setPadding(dp(8), dp(4), dp(8), dp(4));
        fw.setOnClickListener(v -> seekRelative(10, "+10 dtk"));
        hud.addView(fw);

        TextView op = text("Skip OP", 10.5f, AnimeTheme.GOLD, true);
        op.setPadding(dp(8), dp(4), dp(8), dp(4));
        op.setOnClickListener(v -> seekRelative(skipIntroSec, "Skip OP +" + skipIntroSec + " dtk"));
        hud.addView(op);

        FrameLayout exitFs = iconCircle("fullscreen_exit", Color.WHITE, Color.TRANSPARENT, 0, 28);
        exitFs.setOnClickListener(v -> toggleOrientation());
        hud.addView(exitFs, new LinearLayout.LayoutParams(dp(28), dp(28)));
        return hud;
    }

    private View buildActionPillBar() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);

        // Autonext toggle pill
        autoNextPill = row();
        autoNextPill.setGravity(Gravity.CENTER_VERTICAL);
        autoNextPill.setPadding(dp(12), dp(8), dp(12), dp(8));
        autoNextDot = new View(this);
        autoNextPill.addView(autoNextDot, margins(new LinearLayout.LayoutParams(dp(7), dp(7)), 0, 0, 6, 0));
        autoNextText = text("Autonext", 11.5f, Color.WHITE, true);
        autoNextPill.addView(autoNextText);
        autoNextPill.setOnClickListener(v -> {
            autoNext = !autoNext;
            store.setAutoNext(autoNext);
            refreshAutoNextUi();
            toast(autoNext ? "Autonext aktif" : "Autonext dimatikan");
        });
        refreshAutoNextUi();
        r.addView(autoNextPill, margins(wrap(), 0, 0, 8, 0));

        // Quality selector pill (opens bottom sheet)
        LinearLayout qPill = actionPill("sliders", currentQuality + " Quality", AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE);
        qualityPillText = (TextView) qPill.getChildAt(1);
        qPill.setOnClickListener(v -> openQualitySheet());
        r.addView(qPill, margins(wrap(), 0, 0, 8, 0));

        // Mirror server selector pill
        LinearLayout mPill = actionPill("layers", "Mirror: " + activeServerName, AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE);
        mirrorPillText = (TextView) mPill.getChildAt(1);
        mPill.setOnClickListener(v -> openMirrorSheet());
        r.addView(mPill, margins(wrap(), 0, 0, 8, 0));

        // Speed selector pill
        LinearLayout sPill = actionPill("gauge", formatSpeed(currentSpeed), AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE);
        speedPillText = (TextView) sPill.getChildAt(1);
        sPill.setOnClickListener(v -> openSpeedSheet());
        r.addView(sPill, margins(wrap(), 0, 0, 8, 0));

        // External browser fallback
        LinearLayout extPill = actionPill("external", "Browser", AnimeTheme.ACCENT_LIGHT, AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER);
        extPill.setOnClickListener(v -> openExternalStream());
        r.addView(extPill, wrap());

        hsv.addView(r);
        return hsv;
    }

    private LinearLayout actionPill(String icon, String label, int fg, int bg, int stroke) {
        LinearLayout p = row();
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(12), dp(8), dp(12), dp(8));
        p.setBackground(AnimeTheme.ripplePill(bg, stroke, dp(1), 0x333B82F6));
        p.addView(new ShadowIconView(this, icon, fg),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 6, 0));
        TextView tv = text(label, 11.5f, fg, true);
        tv.setSingleLine(true);
        p.addView(tv);
        AnimeTheme.applyPressScale(p);
        return p;
    }

    private void refreshAutoNextUi() {
        if (autoNextPill == null) return;
        autoNextPill.setBackground(AnimeTheme.ripplePill(
                autoNext ? AnimeTheme.ACCENT_SOFT : AnimeTheme.SURFACE_2,
                autoNext ? AnimeTheme.ACCENT_BORDER : AnimeTheme.STROKE, dp(1), 0x333B82F6));
        autoNextDot.setBackground(AnimeTheme.pill(autoNext ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.DIM, 0, 0));
        autoNextText.setTextColor(autoNext ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.MUTED);
        autoNextText.setText(autoNext ? "Autonext ON" : "Autonext OFF");
    }

    private View buildInfoCard() {
        LinearLayout card = row();
        card.setGravity(Gravity.TOP);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(14)));

        FrameLayout pBox = new FrameLayout(this);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(9)));
        pBox.setClipToOutline(true);
        infoPosterImg = new ImageView(this);
        infoPosterImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(infoPosterImg, poster);
        pBox.addView(infoPosterImg, matchFrame());
        card.addView(pBox, margins(new LinearLayout.LayoutParams(dp(56), dp(78)), 0, 0, 12, 0));

        LinearLayout info = col();
        infoAnimeTitle = text(animeTitle != null ? animeTitle : "ShadowNime", 14.5f, AnimeTheme.TEXT, true);
        infoAnimeTitle.setMaxLines(2);
        infoAnimeTitle.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(infoAnimeTitle);

        infoEpMeta = text(episodeTitle != null ? episodeTitle : "Memuat...", 11f, AnimeTheme.ACCENT_LIGHT, true);
        infoEpMeta.setMaxLines(1);
        infoEpMeta.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(infoEpMeta, margins(wrap(), 0, 3, 0, 5));

        infoSynopsis = text("Streaming subtitle Indonesia gratis di ShadowNime.", 11f, AnimeTheme.MUTED, false);
        infoSynopsis.setMaxLines(2);
        infoSynopsis.setEllipsize(TextUtils.TruncateAt.END);
        infoSynopsis.setLineSpacing(0f, 1.22f);
        info.addView(infoSynopsis);

        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return card;
    }

    private void applyOrientationLayout() {
        if (playerBox == null) return;
        int w = getResources().getDisplayMetrics().widthPixels;
        if (isLandscape) {
            topBar.setVisibility(View.GONE);
            controlStrip.setVisibility(View.GONE);
            bodyScroll.setVisibility(View.GONE);
            landscapeHud.setVisibility(View.VISIBLE);
            playerBox.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            hideSystemBars();
        } else {
            topBar.setVisibility(View.VISIBLE);
            controlStrip.setVisibility(View.VISIBLE);
            bodyScroll.setVisibility(View.VISIBLE);
            landscapeHud.setVisibility(View.GONE);
            int h = Math.round(w * 9f / 16f);
            playerBox.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h));
            showSystemBars();
        }
        if (fsBtnIcon != null) {
            fsBtnIcon.setIconName(isLandscape ? "fullscreen_exit" : "fullscreen");
        }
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

    // ===================== DATA LOADING =====================

    private void loadAnimeContext() {
        if (animeId == null || animeId.isEmpty()) return;
        AnimeApi.AnimeDetail cached = AnimeApi.getCachedDetail(animeId);
        if (cached != null) {
            applyAnimeContext(cached);
            return;
        }
        exec.execute(() -> {
            try {
                AnimeApi.AnimeDetail d = AnimeApi.fetchAnimeDetail(animeId);
                main.post(() -> {
                    if (pageAlive) applyAnimeContext(d);
                });
            } catch (Exception ignored) {}
        });
    }

    private void applyAnimeContext(AnimeApi.AnimeDetail d) {
        animeDetail = d;
        if (animeTitle == null || animeTitle.isEmpty()) animeTitle = d.title;
        if (poster == null || poster.isEmpty()) poster = d.poster;
        subView.setText(d.title);
        infoAnimeTitle.setText(d.title);
        AnimeImageLoader.load(infoPosterImg, poster);
        if (d.synopsis != null && !d.synopsis.isEmpty()) {
            infoSynopsis.setText(d.synopsis);
        }
        epCountBadge.setText(d.episodeList.size() + " Eps");
        renderEpisodeList();
    }

    private void loadEpisode(String epId) {
        loadEpisode(epId, false);
    }

    private void loadEpisode(String epId, boolean forceRefresh) {
        if (epId == null || epId.isEmpty()) return;
        episodeId = epId;
        autoNextTriggered = false;
        defaultUrlAttempted = false;
        failedMirrors.clear();
        currentStreamUrl = "";
        showPlayerLoading("Mengambil link streaming Sub Indo...");
        liveTimeBadge.setVisibility(View.GONE);
        renderEpisodeList();

        exec.execute(() -> {
            try {
                AnimeApi.EpisodeDetail ed = AnimeApi.fetchEpisode(epId, forceRefresh);
                main.post(() -> {
                    if (!pageAlive) return;
                    currentDetail = ed;
                    episodeTitle = ed.title;
                    titleView.setText(ed.title);
                    String meta = ed.title
                            + (!ed.releaseTime.isEmpty() ? "  •  " + ed.releaseTime : "")
                            + (!ed.sourceName.isEmpty() ? "  •  " + ed.sourceName : "");
                    infoEpMeta.setText(meta);

                    String targetAnimeId = (animeId != null && !animeId.isEmpty()) ? animeId : ed.animeId;
                    if (targetAnimeId != null && !targetAnimeId.isEmpty()) {
                        animeId = targetAnimeId;
                        store.addHistory(animeId, animeTitle, poster, epId, ed.title);
                        if (animeDetail == null) loadAnimeContext();
                    }

                    setupPrevNext(ed);
                    selectPreferredQualityAndPlay(ed);
                    renderEpisodeList();
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!pageAlive) return;
                    showPlayerError("Gagal memuat: " + e.getMessage());
                });
            }
        });
    }

    private void setupPrevNext(AnimeApi.EpisodeDetail ed) {
        boolean hasPrev = ed.prevEpisodeId != null && !ed.prevEpisodeId.isEmpty();
        prevEpBtn.setEnabled(hasPrev);
        prevEpBtn.setAlpha(hasPrev ? 1f : 0.35f);
        prevEpBtn.setOnClickListener(hasPrev ? v -> {
            showSkipHud("Episode Sebelumnya");
            loadEpisode(ed.prevEpisodeId);
        } : null);

        boolean hasNext = ed.nextEpisodeId != null && !ed.nextEpisodeId.isEmpty();
        nextEpBtn.setEnabled(hasNext);
        nextEpBtn.setAlpha(hasNext ? 1f : 0.35f);
        nextEpBtn.setOnClickListener(hasNext ? v -> {
            showSkipHud("Episode Selanjutnya");
            loadEpisode(ed.nextEpisodeId);
        } : null);
    }

    private void selectPreferredQualityAndPlay(AnimeApi.EpisodeDetail ed) {
        String pref = store.getDefaultQuality();

        if ("Auto".equalsIgnoreCase(pref) || ed.qualities.isEmpty()) {
            currentQuality = "Auto";
            activeQualityGroup = null;
            activeServerId = "";
            activeServerName = "Default";
            updateActionPillLabels();
            if (!ed.defaultStreamingUrl.isEmpty()) {
                defaultUrlAttempted = true;
                playEmbedUrl(ed.defaultStreamingUrl);
            } else if (!ed.qualities.isEmpty() && !ed.qualities.get(0).servers.isEmpty()) {
                AnimeApi.QualityGroup qg = ed.qualities.get(0);
                currentQuality = qg.title;
                activeQualityGroup = qg;
                resolveAndPlay(qg.servers.get(0));
            } else if (!ed.fallbackPageUrl.isEmpty()) {
                showPlayerError("Server mirror API sedang kosong/diblokir. Ketuk Browser untuk membuka halaman episode.");
            } else {
                showPlayerError("Server streaming tidak tersedia untuk episode ini.");
            }
            return;
        }

        AnimeApi.QualityGroup matched = null;
        for (AnimeApi.QualityGroup qg : ed.qualities) {
            if (qg.title.equalsIgnoreCase(pref)) {
                matched = qg;
                break;
            }
        }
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
            activeQualityGroup = matched;
            resolveAndPlay(matched.servers.get(0));
        } else if (!ed.defaultStreamingUrl.isEmpty()) {
            currentQuality = "Auto";
            activeQualityGroup = null;
            activeServerId = "";
            activeServerName = "Default";
            updateActionPillLabels();
            defaultUrlAttempted = true;
            playEmbedUrl(ed.defaultStreamingUrl);
        } else {
            showPlayerError("Server mirror belum tersedia untuk episode ini.");
        }
    }

    private String mirrorKey(AnimeApi.ServerOption srv) {
        return (srv.quality == null ? "" : srv.quality) + "|" + (srv.serverId == null ? "" : srv.serverId) + "|" + srv.title + "|" + srv.directUrl;
    }

    private void resolveAndPlay(AnimeApi.ServerOption srv) {
        if (srv == null) return;
        activeServerId = srv.serverId;
        activeServerName = srv.title;
        currentQuality = srv.quality == null || srv.quality.isEmpty() ? currentQuality : srv.quality;
        updateActionPillLabels();

        if (srv.directUrl != null && !srv.directUrl.isEmpty()) {
            playEmbedUrl(srv.directUrl);
            return;
        }

        final String key = mirrorKey(srv);
        showPlayerLoading("Menghubungkan ke " + srv.title + " (" + srv.quality + ")...");
        exec.execute(() -> {
            try {
                String embedUrl = AnimeApi.resolveServerUrl(srv.serverId);
                main.post(() -> {
                    if (pageAlive) playEmbedUrl(embedUrl);
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!pageAlive) return;
                    failedMirrors.add(key);
                    if (tryNextFallbackMirror()) {
                        return;
                    }
                    showPlayerError("Server " + srv.title + " gagal: " + e.getMessage());
                    toast("Semua mirror gagal — coba muat ulang atau buka Browser.");
                });
            }
        });
    }

    private boolean tryNextFallbackMirror() {
        if (currentDetail == null) return false;
        // 1) Try remaining mirrors in active quality group
        if (activeQualityGroup != null) {
            for (AnimeApi.ServerOption s : activeQualityGroup.servers) {
                if (!failedMirrors.contains(mirrorKey(s))) {
                    toast("Beralih otomatis ke mirror " + s.title + "...");
                    resolveAndPlay(s);
                    return true;
                }
            }
        }
        // 2) Try mirrors from any other quality group
        for (AnimeApi.QualityGroup qg : currentDetail.qualities) {
            for (AnimeApi.ServerOption s : qg.servers) {
                if (!failedMirrors.contains(mirrorKey(s))) {
                    activeQualityGroup = qg;
                    currentQuality = qg.title;
                    toast("Beralih otomatis ke " + qg.title + " • " + s.title + "...");
                    resolveAndPlay(s);
                    return true;
                }
            }
        }
        // 3) Fallback to episode default streaming URL
        if (!defaultUrlAttempted && !currentDetail.defaultStreamingUrl.isEmpty()) {
            defaultUrlAttempted = true;
            currentQuality = "Auto";
            activeQualityGroup = null;
            activeServerId = "";
            activeServerName = "Default";
            updateActionPillLabels();
            toast("Beralih ke server default...");
            playEmbedUrl(currentDetail.defaultStreamingUrl);
            return true;
        }
        return false;
    }

    private void playEmbedUrl(String url) {
        currentStreamUrl = url == null ? "" : url;
        showPlayerLoading("Memuat video player...");
        webView.loadUrl(currentStreamUrl);
    }

    private void showPlayerLoading(String msg) {
        if (playerSpinner != null) playerSpinner.setVisibility(View.VISIBLE);
        if (playerStatusText != null) {
            playerStatusText.setVisibility(View.VISIBLE);
            playerStatusText.setText(msg);
        }
        if (playerErrorActions != null) playerErrorActions.setVisibility(View.GONE);
    }

    private void showPlayerError(String msg) {
        if (playerSpinner != null) playerSpinner.setVisibility(View.GONE);
        if (playerStatusText != null) {
            playerStatusText.setVisibility(View.VISIBLE);
            playerStatusText.setText(msg);
        }
        if (playerErrorActions != null) playerErrorActions.setVisibility(View.VISIBLE);
    }

    private void openExternalStream() {
        String target = !currentStreamUrl.isEmpty() ? currentStreamUrl
                : (currentDetail != null && !currentDetail.fallbackPageUrl.isEmpty() ? currentDetail.fallbackPageUrl : "");
        if (!target.isEmpty()) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(target)));
            } catch (Exception e) {
                toast("Tidak bisa membuka browser eksternal.");
            }
        } else {
            toast("URL streaming belum siap.");
        }
    }

    private void updateActionPillLabels() {
        if (qualityPillText != null) {
            qualityPillText.setText(currentQuality + " Quality");
        }
        if (mirrorPillText != null) {
            mirrorPillText.setText("Mirror: " + activeServerName);
        }
        if (speedPillText != null) {
            speedPillText.setText(formatSpeed(currentSpeed));
        }
    }

    // ===================== EPISODE LIST STRIP & GRID =====================

    private void renderEpisodeList() {
        if (epContainer == null) return;
        epContainer.removeAllViews();

        if (animeDetail == null || animeDetail.episodeList.isEmpty()) {
            epContainer.addView(text("Memuat daftar episode...", 11.5f, AnimeTheme.MUTED, false));
            return;
        }

        List<AnimeApi.EpisodeItem> list = new ArrayList<>(animeDetail.episodeList);
        if (epListReversed) Collections.reverse(list);
        Map<String, AnimeStore.EpisodeProgress> progMap = store.getAllEpisodeProgress();

        if (epListGridMode) {
            int cols = 4;
            for (int i = 0; i < list.size(); i += cols) {
                LinearLayout r = row();
                for (int c = 0; c < cols; c++) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
                    if (c < cols - 1) lp.rightMargin = dp(8);
                    int idx = i + c;
                    if (idx < list.size()) {
                        r.addView(buildEpPill(list.get(idx), progMap.get(list.get(idx).episodeId), false), lp);
                    } else {
                        r.addView(new View(this), lp);
                    }
                }
                epContainer.addView(r, margins(match(), 0, 0, 0, 8));
            }
        } else {
            HorizontalScrollView hsv = new HorizontalScrollView(this);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout r = row();
            for (final AnimeApi.EpisodeItem ep : list) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(58), dp(54));
                lp.rightMargin = dp(8);
                r.addView(buildEpPill(ep, progMap.get(ep.episodeId), true), lp);
            }
            hsv.addView(r);
            epContainer.addView(hsv, match());
        }
    }

    private View buildEpPill(final AnimeApi.EpisodeItem ep, AnimeStore.EpisodeProgress prog, boolean compact) {
        boolean isCurrent = ep.episodeId.equals(episodeId);
        FrameLayout box = new FrameLayout(this);
        int bg = isCurrent ? AnimeTheme.ACCENT : (prog != null ? AnimeTheme.ACCENT_SOFT : AnimeTheme.SURFACE_2);
        int stroke = isCurrent ? AnimeTheme.ACCENT_LIGHT : (prog != null ? AnimeTheme.ACCENT_BORDER : AnimeTheme.STROKE);
        box.setBackground(AnimeTheme.ripple(bg, stroke, dp(1.2f), dp(12), 0x44FFFFFF));
        box.setClipToOutline(true);

        TextView lbl = text(compact ? ep.eps : "Ep " + ep.eps, compact ? 15f : 12.5f,
                isCurrent ? Color.WHITE : (prog != null ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.TEXT), true);
        box.addView(lbl, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        if (!isCurrent && prog != null) {
            View bar = new View(this);
            bar.setBackgroundColor(AnimeTheme.PROGRESS);
            box.addView(bar, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));
        }

        box.setOnClickListener(v -> {
            if (!isCurrent) {
                showSkipHud("Memutar Ep " + ep.eps);
                loadEpisode(ep.episodeId);
            }
        });
        AnimeTheme.applyPressScale(box);
        return box;
    }

    // ===================== BOTTOM SHEET MODALS (QUALITY / MIRROR / SPEED) =====================

    private void openQualitySheet() {
        if (currentDetail == null) {
            toast("Episode belum selesai dimuat");
            return;
        }
        sheetCard.removeAllViews();
        sheetCard.addView(sheetHandle(), sheetHandleLp());
        sheetCard.addView(text("Pilih Kualitas Video", 16f, Color.WHITE, true), margins(wrap(), 0, 10, 0, 12));

        // Auto option
        if (!currentDetail.defaultStreamingUrl.isEmpty()) {
            boolean act = "Auto".equalsIgnoreCase(currentQuality);
            sheetCard.addView(sheetOption("Auto (Default)", "Otomatis memilih kualitas paling stabil dari server", act, v -> {
                currentQuality = "Auto";
                activeQualityGroup = null;
                activeServerId = "";
                activeServerName = "Default";
                updateActionPillLabels();
                closeBottomSheet();
                playEmbedUrl(currentDetail.defaultStreamingUrl);
            }), margins(match(), 0, 0, 0, 8));
        }

        for (final AnimeApi.QualityGroup qg : currentDetail.qualities) {
            boolean act = qg.title.equalsIgnoreCase(currentQuality);
            String desc = qualityDescription(qg.title) + "  •  " + qg.servers.size() + " mirror";
            sheetCard.addView(sheetOption(qg.title, desc, act, v -> {
                currentQuality = qg.title;
                activeQualityGroup = qg;
                closeBottomSheet();
                if (!qg.servers.isEmpty()) {
                    resolveAndPlay(qg.servers.get(0));
                }
            }), margins(match(), 0, 0, 0, 8));
        }
        showBottomSheet();
    }

    private void openMirrorSheet() {
        sheetCard.removeAllViews();
        sheetCard.addView(sheetHandle(), sheetHandleLp());
        sheetCard.addView(text("Pilih Server Mirror", 16f, Color.WHITE, true), margins(wrap(), 0, 10, 0, 4));
        String srcLabel = currentDetail != null && !currentDetail.sourceName.isEmpty()
                ? "  •  Sumber: " + currentDetail.sourceName : "";
        sheetCard.addView(text("Kualitas aktif: " + currentQuality + srcLabel, 11.5f, AnimeTheme.ACCENT_LIGHT, false),
                margins(wrap(), 0, 0, 0, 12));

        ScrollView listScroll = new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(false);
        LinearLayout listCol = col();
        int maxListH = Math.round(getResources().getDisplayMetrics().heightPixels * 0.45f);

        boolean hasAny = false;
        if (currentDetail != null && !currentDetail.defaultStreamingUrl.isEmpty()) {
            hasAny = true;
            boolean act = activeServerId.isEmpty() && "Default".equals(activeServerName);
            listCol.addView(sheetOption("Server Default (Auto)", "Stream bawaan langsung dari sumber utama", act, v -> {
                currentQuality = "Auto";
                activeQualityGroup = null;
                activeServerId = "";
                activeServerName = "Default";
                defaultUrlAttempted = true;
                updateActionPillLabels();
                closeBottomSheet();
                playEmbedUrl(currentDetail.defaultStreamingUrl);
            }), margins(match(), 0, 0, 0, 8));
        }

        if (currentDetail != null && !currentDetail.qualities.isEmpty()) {
            for (final AnimeApi.QualityGroup qg : currentDetail.qualities) {
                if (qg.servers.isEmpty()) continue;
                hasAny = true;
                listCol.addView(text(qg.title.toUpperCase(Locale.US) + " (" + qg.servers.size() + " mirror)",
                        10.5f, AnimeTheme.DIM, true), margins(wrap(), 2, 6, 0, 6));
                for (final AnimeApi.ServerOption srv : qg.servers) {
                    boolean act = (!srv.serverId.isEmpty() && srv.serverId.equals(activeServerId))
                            || (!srv.directUrl.isEmpty() && srv.directUrl.equals(currentStreamUrl));
                    listCol.addView(sheetOption(srv.title, "Resolusi " + srv.quality, act, v -> {
                        activeQualityGroup = qg;
                        currentQuality = qg.title;
                        closeBottomSheet();
                        resolveAndPlay(srv);
                    }), margins(match(), 0, 0, 0, 7));
                }
            }
        }

        if (!hasAny) {
            listCol.addView(text("Server mirror API belum tersedia atau sedang diblokir untuk episode ini.",
                    12f, AnimeTheme.MUTED, false), margins(wrap(), 0, 6, 0, 12));
            if (currentDetail != null && !currentDetail.fallbackPageUrl.isEmpty()) {
                listCol.addView(sheetOption("Buka Halaman Episode di Browser", currentDetail.fallbackPageUrl, false, v -> {
                    closeBottomSheet();
                    openExternalStream();
                }), margins(match(), 0, 0, 0, 8));
            }
        }

        listScroll.addView(listCol, match());
        sheetCard.addView(listScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        listScroll.post(() -> {
            if (listScroll.getHeight() > maxListH) {
                ViewGroup.LayoutParams lp = listScroll.getLayoutParams();
                lp.height = maxListH;
                listScroll.setLayoutParams(lp);
            }
        });
        showBottomSheet();
    }

    private void openSpeedSheet() {
        sheetCard.removeAllViews();
        sheetCard.addView(sheetHandle(), sheetHandleLp());
        sheetCard.addView(text("Kecepatan Putar", 16f, Color.WHITE, true), margins(wrap(), 0, 10, 0, 12));

        for (final float sp : AnimeStore.SPEED_OPTIONS) {
            boolean act = Math.abs(sp - currentSpeed) < 0.05f;
            String desc = sp == 1.0f ? "Normal" : (sp < 1.0f ? "Lebih lambat" : "Lebih cepat");
            sheetCard.addView(sheetOption(formatSpeed(sp), desc, act, v -> {
                currentSpeed = sp;
                store.setPlaybackSpeed(sp);
                updateActionPillLabels();
                applyPlaybackSpeedJs(sp);
                closeBottomSheet();
                showSkipHud("Kecepatan " + formatSpeed(sp));
            }), margins(match(), 0, 0, 0, 7));
        }
        showBottomSheet();
    }

    private View sheetHandle() {
        View h = new View(this);
        h.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_3, 0, 0));
        return h;
    }

    private LinearLayout.LayoutParams sheetHandleLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(4));
        lp.gravity = Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = dp(6);
        return lp;
    }

    private View sheetOption(String title, String sub, boolean active, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(12), dp(14), dp(12));
        r.setBackground(AnimeTheme.ripple(
                active ? AnimeTheme.ACCENT_SOFT : AnimeTheme.SURFACE_2,
                active ? AnimeTheme.ACCENT_BORDER : AnimeTheme.STROKE,
                dp(1), dp(13), 0x333B82F6));

        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, active ? AnimeTheme.ACCENT_LIGHT : Color.WHITE, true));
        tc.addView(text(sub, 11f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (active) {
            FrameLayout ck = iconCircle("check", Color.WHITE, AnimeTheme.ACCENT, 0, 24);
            r.addView(ck, margins(new LinearLayout.LayoutParams(dp(24), dp(24)), 8, 0, 0, 0));
        }
        r.setOnClickListener(click);
        AnimeTheme.applyPressScale(r);
        return r;
    }

    private void showBottomSheet() {
        sheetScrim.setVisibility(View.VISIBLE);
        sheetScrim.setAlpha(0f);
        sheetScrim.animate().alpha(1f).setDuration(190L).start();
        sheetCard.setTranslationY(dp(120));
        sheetCard.animate().translationY(0f).setDuration(240L).setInterpolator(new DecelerateInterpolator(1.5f)).start();
    }

    private void closeBottomSheet() {
        sheetScrim.animate().alpha(0f).setDuration(160L).start();
        sheetCard.animate().translationY(dp(140)).setDuration(170L)
                .withEndAction(() -> sheetScrim.setVisibility(View.GONE)).start();
    }

    private String qualityDescription(String q) {
        String s = q == null ? "" : q.toLowerCase(Locale.US);
        if (s.contains("360")) return "Hemat kuota, cocok untuk koneksi lambat";
        if (s.contains("480")) return "Standar, loading cepat & ringan";
        if (s.contains("720")) return "Bagus (HD), tajam & seimbang";
        if (s.contains("1080")) return "Full HD, kualitas paling tajam";
        return "Resolusi streaming video";
    }

    // ===================== HTML5 <VIDEO> JS BRIDGE (SKIP / SPEED / PROGRESS / AUTONEXT) =====================

    private void seekRelative(int deltaSec, String hudLabel) {
        showSkipHud(hudLabel);
        if (webView == null) return;
        String js = "(function(){"
                + "var v=document.querySelector('video');"
                + "if(v && isFinite(v.duration)){"
                + "  var t=Math.max(0,Math.min(v.duration,v.currentTime+(" + deltaSec + ")));"
                + "  v.currentTime=t;"
                + "  return 'OK:'+Math.floor(t)+':'+Math.floor(v.duration);"
                + "}"
                + "var f=document.querySelectorAll('iframe');"
                + "for(var i=0;i<f.length;i++){"
                + "  try{var iv=f[i].contentDocument.querySelector('video');"
                + "  if(iv && isFinite(iv.duration)){"
                + "    var t2=Math.max(0,Math.min(iv.duration,iv.currentTime+(" + deltaSec + ")));"
                + "    iv.currentTime=t2;return 'OK:'+Math.floor(t2)+':'+Math.floor(iv.duration);"
                + "  }}catch(e){}"
                + "}"
                + "return 'LOCKED';"
                + "})()";
        webView.evaluateJavascript(js, value -> {
            if (!pageAlive) return;
            if (value != null && value.contains("OK:")) {
                String clean = value.replace("\"", "").replace("OK:", "");
                String[] parts = clean.split(":");
                if (parts.length == 2) {
                    int pos = safeInt(parts[0]);
                    int dur = safeInt(parts[1]);
                    if (dur > 0) {
                        store.updateEpisodeProgress(animeId, episodeId, pos, dur);
                        updateLiveTimeBadge(pos, dur);
                    }
                }
            } else if (value != null && value.contains("LOCKED")) {
                toast("Mirror ini mengunci kontrol luar — gunakan seek di dalam player atau ganti Mirror.");
            }
        });
    }

    private void applyPlaybackSpeedJs(float speed) {
        if (webView == null) return;
        String js = "(function(){"
                + "var s=" + speed + ";"
                + "var v=document.querySelector('video');if(v)v.playbackRate=s;"
                + "var f=document.querySelectorAll('iframe');"
                + "for(var i=0;i<f.length;i++){"
                + "  try{var iv=f[i].contentDocument.querySelector('video');if(iv)iv.playbackRate=s;}catch(e){}"
                + "}"
                + "})()";
        webView.evaluateJavascript(js, null);
    }

    private void pollVideoState() {
        if (webView == null || episodeId == null || episodeId.isEmpty()) return;
        String js = "(function(){"
                + "function r(v){return Math.floor(v.currentTime||0)+':'+Math.floor(v.duration||0)+':'+(v.ended?1:0);}"
                + "var v=document.querySelector('video');if(v && v.duration>0)return r(v);"
                + "var f=document.querySelectorAll('iframe');"
                + "for(var i=0;i<f.length;i++){"
                + "  try{var iv=f[i].contentDocument.querySelector('video');if(iv && iv.duration>0)return r(iv);}catch(e){}"
                + "}"
                + "return '';"
                + "})()";
        webView.evaluateJavascript(js, value -> {
            if (!pageAlive || value == null) return;
            String clean = value.replace("\"", "").trim();
            if (clean.isEmpty() || "null".equals(clean)) return;
            String[] parts = clean.split(":");
            if (parts.length == 3) {
                int pos = safeInt(parts[0]);
                int dur = safeInt(parts[1]);
                boolean ended = "1".equals(parts[2]);
                if (dur > 0) {
                    store.updateEpisodeProgress(animeId, episodeId, pos, dur);
                    updateLiveTimeBadge(pos, dur);
                }
                if (ended && autoNext && !autoNextTriggered && currentDetail != null
                        && currentDetail.nextEpisodeId != null && !currentDetail.nextEpisodeId.isEmpty()) {
                    autoNextTriggered = true;
                    showSkipHud("Auto-Next Episode...");
                    main.postDelayed(() -> {
                        if (pageAlive) loadEpisode(currentDetail.nextEpisodeId);
                    }, 900L);
                }
            }
        });
    }

    private void updateLiveTimeBadge(int pos, int dur) {
        if (liveTimeBadge == null || dur <= 0) return;
        liveTimeBadge.setText(AnimeTheme.formatTime(pos) + " / " + AnimeTheme.formatTime(dur));
        liveTimeBadge.setVisibility(View.VISIBLE);
    }

    private void showSkipHud(String text) {
        if (skipHudBadge == null) return;
        main.removeCallbacks(hideHudRunnable);
        skipHudBadge.setText(text);
        skipHudBadge.setVisibility(View.VISIBLE);
        skipHudBadge.setAlpha(0f);
        skipHudBadge.setScaleX(0.92f);
        skipHudBadge.setScaleY(0.92f);
        skipHudBadge.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140L).start();
        main.postDelayed(hideHudRunnable, 1100L);
    }

    // ===================== HELPERS =====================

    private FrameLayout iconCircle(String iconName, int iconColor, int bg, int stroke, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(AnimeTheme.ripplePill(bg, stroke, stroke != 0 ? dp(1) : 0, 0x333B82F6));
        f.addView(new ShadowIconView(this, iconName, iconColor),
                new FrameLayout.LayoutParams(dp(sizeDp * 0.48f), dp(sizeDp * 0.48f), Gravity.CENTER));
        return f;
    }

    private TextView miniBadge(String label, int bg, int fg) {
        TextView tv = text(label, 9.8f, fg, true);
        tv.setPadding(dp(8), dp(3.5f), dp(8), dp(3.5f));
        tv.setBackground(AnimeTheme.pill(bg, 0, 0));
        return tv;
    }

    private String formatSpeed(float s) {
        return s == (int) s ? ((int) s) + "x" : s + "x";
    }

    private int parseRes(String s) {
        if (s == null) return 720;
        String digits = s.replaceAll("[^0-9]", "");
        return safeInt(digits.isEmpty() ? "720" : digits);
    }

    private int safeInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private String safeHost(String url) {
        try {
            String h = Uri.parse(url).getHost();
            return h == null ? "" : h.toLowerCase(Locale.US);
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
