package com.shadowtools.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 100% Native Android UI for ShadowTools — NO WebView, NO HTML-to-APK assets.
 * Visual theme ported faithfully from index-fdci9v.html while preserving all
 * ShadowApi backend features (16 platforms, YouTube playlists, AM Premium, History).
 */
public class MainActivity extends Activity {

    private static final String TAG = "ShadowTools";
    private static final String EXPECTED_PACKAGE_NAME = "com.shadowtools.app";
    private static final String PREFS_NAME = "shadow_tools_native_prefs";
    private static final String KEY_HISTORY = "history_v1";
    private static final String KEY_SESSION_ID = "amprem_session_v1";
    private static final String KEY_LAST_VIEW = "last_view_v1";

    private static final long INITIAL_LOAD_MS = 1400L;
    private static final long NAV_LOAD_MS = 520L;

    private ExecutorService apiExecutor;
    private ExecutorService imageExecutor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;

    // App State
    private String activeView = "home"; // home | history | amprem | toolId
    private String ytFormat = "mp4";
    private String ytMode = "auto";
    private int ytLimit = 15;
    private String spMode = "auto";
    private String ampremMode = "guided"; // guided | quick
    private long ampremExpiresAt = 0L;
    private String sessionId;
    private boolean sidebarOpen = false;
    private boolean isProcessing = false;
    private boolean navPending = false;
    private int currentAmpremStep = 1;

    // Core Shell Views
    private AmbientBackgroundView ambientBg;
    private TouchFxOverlayView fxOverlay;
    private LoaderOverlayView loaderOverlay;
    private ScrollView mainScroll;
    private LinearLayout pageContainer;
    private View scrim;
    private LinearLayout sidebar;
    private ShadowIconView menuToggleIcon;
    private LinearLayout toastContainer;
    private final Map<String, View> sidebarItemViews = new LinkedHashMap<>();
    private final Map<String, ShadowIconView> sidebarItemIcons = new LinkedHashMap<>();
    private final Map<String, TextView> sidebarItemLabels = new LinkedHashMap<>();

    // Views inside pageContainer
    private FeatureViews featureViews;
    private View homeView;
    private View downloadHubView;
    private View amHubView;
    private View viuView;
    private View amBulkView;
    private View amFinderView;
    private View enchantedView;
    private LinearLayout downloaderView;
    private LinearLayout ampremView;
    private LinearLayout historyView;
    private LinearLayout storageView;
    private View authAdminView;
    private View authGateView;
    private FrameLayout tiktokFloatBtn;

    // Auth & RBAC state
    private AuthManager authManager;
    private AuthViews authViews;
    private TextView sidebarUserBadge;
    private View sidebarAmGroupLabel;
    private View sidebarAccountGroupLabel;
    private View sidebarAdminItem;
    private View sidebarLogoutItem;

    // Downloader View refs
    private TextView toolEyebrowText;
    private TextView toolTitle;
    private TextView toolSubtitle;
    private EditText mediaInput;
    private View btnClearInput;
    private Button btnSubmitDownload;
    private ProgressBar submitSpinner;
    private LinearLayout composerOptions;
    private TextView detectBar;
    private TextView toolNotice;
    private LinearLayout resultArea;
    private LinearLayout emptyStateArea;

    // AM Premium View refs
    private Button btnAmpremGuided;
    private Button btnAmpremQuick;
    private LinearLayout ampremTimerBox;
    private TextView ampremCountdown;
    private LinearLayout ampremStepper;
    private TextView step1Circle;
    private TextView step2Circle;
    private TextView step1Label;
    private TextView step2Label;
    private LinearLayout ampremFormLink;
    private LinearLayout ampremFormClaim;
    private EditText ampremEmail;
    private EditText ampremEmailConfirm;
    private EditText ampremLink;
    private Button btnAmpremSend;
    private Button btnAmpremClaim;
    private ProgressBar ampremSendSpinner;
    private ProgressBar ampremClaimSpinner;
    private TextView ampremFeedback;

    // History View refs
    private LinearLayout historyList;

    // Storage Manager View refs
    private LinearLayout storageList;
    private TextView storageSummaryText;
    private String storageFilter = "all";
    private final Map<String, Button> storageFilterButtons = new LinkedHashMap<>();

    // Ambient pulse animators
    private ObjectAnimator onlinePingScaleX;
    private ObjectAnimator onlinePingScaleY;
    private ObjectAnimator onlinePingAlpha;
    private ValueAnimator markBreatheAnim;
    private ValueAnimator eyebrowPulseAnim;

    private final Runnable ampremTick = new Runnable() {
        @Override
        public void run() {
            if (ampremExpiresAt <= 0L) return;
            long rem = Math.max(0L, ampremExpiresAt - System.currentTimeMillis());
            int s = (int) Math.ceil(rem / 1000.0);
            if (ampremCountdown != null) {
                ampremCountdown.setText(String.format(Locale.US, "%02d:%02d", s / 60, s % 60));
            }
            if (rem <= 0L) {
                stopAmpremTimer();
                setAmpremStep(1);
                setAmpremFeedback("Proses dibatalkan otomatis karena waktu 5 menit sudah habis.", "error");
                return;
            }
            mainHandler.postDelayed(this, 1000L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // HARDENING: cek integritas sebelum apa pun dijalankan.
        if (!verifyAppIntegrity()) {
            return;
        }

        Window window = getWindow();
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setStatusBarColor(ShadowTheme.LOADER_BG);
            window.setNavigationBarColor(ShadowTheme.BG);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        sessionId = prefs.getString(KEY_SESSION_ID, null);
        if (sessionId == null || sessionId.isEmpty()) {
            sessionId = "nat_" + System.currentTimeMillis() + "_" + UUID.randomUUID().toString().substring(0, 7);
            prefs.edit().putString(KEY_SESSION_ID, sessionId).apply();
        }

        apiExecutor = Executors.newCachedThreadPool();
        imageExecutor = Executors.newFixedThreadPool(4);
        authManager = new AuthManager(this);

        buildRootUi();

        // Read last opened page before resetting to home on startup
        final String savedLastView = prefs.getString(KEY_LAST_VIEW, null);

        // Start on Home with exact comet splash loader from index-fdci9v.html
        applyViewImmediately("home");
        refreshAccessUi();
        if (loaderOverlay != null) {
            ambientBg.setPaused(true);
            loaderOverlay.show(LoaderOverlayView.MODE_INIT, INITIAL_LOAD_MS, () -> {
                if (!sidebarOpen) ambientBg.setPaused(false);
                if (authManager.isLoggedIn()) {
                    maybeShowResumePopup(savedLastView);
                }
            });
        } else if (authManager.isLoggedIn()) {
            maybeShowResumePopup(savedLastView);
        }
        handleOAuthIntent(getIntent());
    }

    private boolean verifyAppIntegrity() {
        String pkg = getPackageName();
        boolean validPkg = EXPECTED_PACKAGE_NAME.equals(pkg)
                || (BuildConfig.DEBUG && (EXPECTED_PACKAGE_NAME + ".debug").equals(pkg));
        if (!validPkg) {
            Log.e(TAG, "Integrity check failed: unexpected package name " + pkg);
            finishAffinity();
            return false;
        }

        String currentSha256 = computeSigningCertSha256();
        String expected = BuildConfig.EXPECTED_SIGNATURE_SHA256;

        if (expected == null || expected.isEmpty()) {
            Log.i(TAG, "Signing cert SHA-256 saat ini: " + currentSha256);
            return true;
        }

        if (currentSha256 == null || !expected.equalsIgnoreCase(currentSha256)) {
            Log.e(TAG, "Integrity check failed: signing cert mismatch (got " + currentSha256 + ")");
            finishAffinity();
            return false;
        }
        return true;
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
            if (signatures == null || signatures.length == 0) return null;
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

    private void buildRootUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(ShadowTheme.BG);

        // Layer 1: Animated ambient Canvas background (grid + trails + beams + particles)
        ambientBg = new AmbientBackgroundView(this);
        root.addView(ambientBg, matchParent());

        // Layer 2: Foreground column (sticky topbar + scrollable main content)
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);

        fxOverlay = new TouchFxOverlayView(this);

        shell.addView(buildTopbar(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(68)));

        mainScroll = new ScrollView(this);
        mainScroll.setFillViewport(true);
        mainScroll.setVerticalScrollBarEnabled(false);

        pageContainer = new LinearLayout(this);
        pageContainer.setOrientation(LinearLayout.VERTICAL);
        pageContainer.setPadding(dp(16), dp(26), dp(16), dp(54));

        featureViews = new FeatureViews(this, new FeatureViews.Host() {
            @Override public void navigate(String viewId) { navigateTo(viewId); }
            @Override public void copy(String text) { copyToClipboard(text); }
            @Override public void openUrl(String url) { openExternalUrl(url); }
            @Override public void toast(String msg, String type) { MainActivity.this.toast(msg, type); }
            @Override public void paste(EditText target) { pasteFromClipboard(target); }
            @Override public void hideKeyboard() { MainActivity.this.hideKeyboard(); }
            @Override public TouchFxOverlayView fx() { return fxOverlay; }
            @Override public ExecutorService exec() { return apiExecutor; }
            @Override public Handler handler() { return mainHandler; }
        });

        authViews = new AuthViews(this, authManager, new AuthViews.Host() {
            @Override public void onAuthSuccess(AuthManager.UserRecord user) {
                refreshAccessUi();
                applyViewImmediately("home");
            }
            @Override public void onOAuthClicked(String provider) { handleOAuthClick(provider); }
            @Override public void toast(String msg, String type) { MainActivity.this.toast(msg, type); }
            @Override public void hideKeyboard() { MainActivity.this.hideKeyboard(); }
            @Override public void navigateHome() { navigateTo("home"); }
            @Override public void refreshAccessUi() { MainActivity.this.refreshAccessUi(); }
            @Override public TouchFxOverlayView fx() { return fxOverlay; }
            @Override public ExecutorService exec() { return apiExecutor; }
            @Override public Handler handler() { return mainHandler; }
        });

        homeView = featureViews.buildCategoryHome();
        downloadHubView = featureViews.buildDownloadHub();
        amHubView = featureViews.buildAmHub();
        viuView = featureViews.buildViuView();
        amBulkView = featureViews.buildAmBulkView();
        amFinderView = featureViews.buildAmFinderView();
        enchantedView = featureViews.buildEnchantedView();
        downloaderView = buildDownloaderView();
        ampremView = buildAmpremView();
        historyView = buildHistoryView();
        storageView = buildStorageManagerView();
        authAdminView = authViews.buildAdminView();

        pageContainer.addView(homeView, matchWrap());
        pageContainer.addView(downloadHubView, matchWrap());
        pageContainer.addView(amHubView, matchWrap());
        pageContainer.addView(viuView, matchWrap());
        pageContainer.addView(amBulkView, matchWrap());
        pageContainer.addView(amFinderView, matchWrap());
        pageContainer.addView(enchantedView, matchWrap());
        pageContainer.addView(downloaderView, matchWrap());
        pageContainer.addView(ampremView, matchWrap());
        pageContainer.addView(historyView, matchWrap());
        pageContainer.addView(storageView, matchWrap());
        pageContainer.addView(authAdminView, matchWrap());

        mainScroll.addView(pageContainer, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        shell.addView(mainScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        root.addView(shell, matchParent());

        // Floating TikTok overlay trigger button (bottom-right, visible only on TikTok page)
        tiktokFloatBtn = buildTikTokFloatingButton();
        FrameLayout.LayoutParams floatLp = new FrameLayout.LayoutParams(
                dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
        floatLp.setMarginEnd(dp(18));
        floatLp.bottomMargin = dp(24);
        tiktokFloatBtn.setVisibility(View.GONE);
        root.addView(tiktokFloatBtn, floatLp);

        // Layer 3: Sidebar scrim
        scrim = new View(this);
        scrim.setBackgroundColor(ShadowTheme.SCRIM);
        scrim.setAlpha(0f);
        scrim.setVisibility(View.GONE);
        scrim.setContentDescription("Tutup menu");
        scrim.setOnClickListener(v -> setSidebarOpen(false));
        root.addView(scrim, matchParent());

        // Layer 4: Slide-over sidebar drawer
        sidebar = buildSidebar();
        int drawerWidth = Math.min(dp(290), Math.round(getResources().getDisplayMetrics().widthPixels * 0.82f));
        FrameLayout.LayoutParams sbLp = new FrameLayout.LayoutParams(
                drawerWidth, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START);
        sidebar.setTranslationX(-drawerWidth);
        sidebar.setVisibility(View.GONE);
        root.addView(sidebar, sbLp);

        // Layer 4b: Auth Gate overlay (Setup Admin / Login / Register)
        authGateView = authViews.buildAuthGate();
        root.addView(authGateView, matchParent());

        // Layer 5: Toast stack at bottom
        toastContainer = new LinearLayout(this);
        toastContainer.setOrientation(LinearLayout.VERTICAL);
        toastContainer.setGravity(Gravity.CENTER_HORIZONTAL);
        toastContainer.setPadding(dp(16), 0, dp(16), dp(24));
        toastContainer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        toastContainer.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        root.addView(toastContainer, toastLp);

        // Layer 6: Tap spark FX overlay
        root.addView(fxOverlay, matchParent());

        // Layer 7: Solid opaque loader overlay (Mode Init Comet / Mode Nav Wave)
        loaderOverlay = new LoaderOverlayView(this);
        root.addView(loaderOverlay, matchParent());

        setContentView(root);
    }

    private View buildTopbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), 0, dp(14), 0);
        bar.setBackgroundColor(ShadowTheme.TOPBAR_BG);

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.addView(bar, matchParent());

        // Bottom hairline divider (#ffffff16)
        View border = new View(this);
        border.setBackgroundColor(ShadowTheme.LINE_TOPBAR);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1), Gravity.BOTTOM);
        wrapper.addView(border, bLp);

        // Brand mark 'S' (42dp rounded square, crimson gradient)
        TextView mark = new TextView(this);
        mark.setText("S");
        mark.setTextColor(Color.WHITE);
        mark.setTextSize(22f);
        mark.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(ShadowTheme.markDrawable(this));
        mark.setContentDescription("ShadowTools Beranda");
        mark.setOnClickListener(v -> navigateTo("home"));
        ShadowTheme.applyPressFeedback(mark, fxOverlay, false);
        LinearLayout.LayoutParams markLp = new LinearLayout.LayoutParams(dp(42), dp(42));
        markLp.setMarginEnd(dp(10));
        bar.addView(mark, markLp);

        if (!ShadowTheme.isReducedMotion(this)) {
            markBreatheAnim = ValueAnimator.ofFloat(0.88f, 1.0f);
            markBreatheAnim.setDuration(2000L);
            markBreatheAnim.setRepeatMode(ValueAnimator.REVERSE);
            markBreatheAnim.setRepeatCount(ValueAnimator.INFINITE);
            markBreatheAnim.addUpdateListener(anim -> mark.setAlpha((float) anim.getAnimatedValue()));
            markBreatheAnim.start();
        }

        // Brand title + subtitle
        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        brandCol.setGravity(Gravity.CENTER_VERTICAL);
        brandCol.setPadding(dp(4), dp(4), dp(6), dp(4));
        brandCol.setMinimumHeight(dp(48));
        brandCol.setContentDescription("ShadowTools Beranda");
        brandCol.setOnClickListener(v -> navigateTo("home"));
        ShadowTheme.applyPressFeedback(brandCol, fxOverlay, false);

        TextView brand = new TextView(this);
        brand.setText(ShadowTheme.accentTitle("Shadow", "Tools", ""));
        brand.setTextColor(ShadowTheme.TEXT);
        brand.setTextSize(18f);
        brand.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        brand.setLetterSpacing(-0.02f);
        brand.setIncludeFontPadding(false);
        brandCol.addView(brand);

        TextView brandSub = new TextView(this);
        brandSub.setText("MEDIA TOOLKIT");
        brandSub.setTextColor(ShadowTheme.SUB_BRAND);
        brandSub.setTextSize(9.5f);
        brandSub.setLetterSpacing(0.14f);
        brandSub.setTypeface(ShadowTheme.SANS_MEDIUM);
        LinearLayout.LayoutParams subLp = wrapWrap();
        subLp.topMargin = dp(2);
        brandCol.addView(brandSub, subLp);
        bar.addView(brandCol, wrapWrap());

        // Spacer
        bar.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        // Online pulsing dot pill
        FrameLayout onlineBtn = new FrameLayout(this);
        onlineBtn.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.ONLINE_BG, ShadowTheme.ONLINE_BORDER, dp(1), dp(12), 0x3336C9A1));
        onlineBtn.setContentDescription("Status Online");
        onlineBtn.setOnClickListener(v -> toast("ShadowTools Online · Native Mode", "success"));
        ShadowTheme.applyPressFeedback(onlineBtn, fxOverlay, true);

        View pingRing = new View(this);
        pingRing.setBackground(ShadowTheme.circle(Color.TRANSPARENT, ShadowTheme.GREEN, dp(1.5f)));
        onlineBtn.addView(pingRing, new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER));

        View dot = new View(this);
        dot.setBackground(ShadowTheme.circle(ShadowTheme.GREEN, 0, 0));
        onlineBtn.addView(dot, new FrameLayout.LayoutParams(dp(9), dp(9), Gravity.CENTER));

        if (!ShadowTheme.isReducedMotion(this)) {
            onlinePingScaleX = ObjectAnimator.ofFloat(pingRing, "scaleX", 0.7f, 1.8f);
            onlinePingScaleY = ObjectAnimator.ofFloat(pingRing, "scaleY", 0.7f, 1.8f);
            onlinePingAlpha = ObjectAnimator.ofFloat(pingRing, "alpha", 0.9f, 0f);
            for (ObjectAnimator a : new ObjectAnimator[]{onlinePingScaleX, onlinePingScaleY, onlinePingAlpha}) {
                a.setDuration(1900L);
                a.setRepeatCount(ValueAnimator.INFINITE);
                a.start();
            }
        }

        LinearLayout.LayoutParams onLp = new LinearLayout.LayoutParams(dp(44), dp(44));
        onLp.setMarginEnd(dp(8));
        bar.addView(onlineBtn, onLp);

        // Menu button (☰ / ×)
        FrameLayout menuBtn = new FrameLayout(this);
        menuBtn.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.MENU_BTN_BG, ShadowTheme.LINE_SOFT, dp(1), dp(13), 0x33FF6277));
        menuBtn.setContentDescription("Buka menu");
        menuToggleIcon = new ShadowIconView(this, "menu", ShadowTheme.TEXT);
        menuBtn.addView(menuToggleIcon, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        menuBtn.setOnClickListener(v -> setSidebarOpen(!sidebarOpen));
        ShadowTheme.applyPressFeedback(menuBtn, fxOverlay, false);

        bar.addView(menuBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
        return wrapper;
    }

    private LinearLayout buildSidebar() {
        LinearLayout drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setBackgroundColor(ShadowTheme.SIDEBAR_BG);
        drawer.setPadding(dp(16), dp(24), dp(16), dp(20));

        // Right hairline border via wrapper padding/drawable
        FrameLayout brandWrap = new FrameLayout(this);
        LinearLayout brandBlock = new LinearLayout(this);
        brandBlock.setOrientation(LinearLayout.VERTICAL);
        brandBlock.setPadding(dp(10), dp(6), dp(10), dp(18));

        TextView sbBrand = new TextView(this);
        sbBrand.setText(ShadowTheme.accentTitle("Shadow", "Tools", ""));
        sbBrand.setTextColor(ShadowTheme.TEXT);
        sbBrand.setTextSize(19f);
        sbBrand.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        brandBlock.addView(sbBrand);

        TextView sbSub = new TextView(this);
        sbSub.setText("MEDIA TOOLKIT");
        sbSub.setTextColor(ShadowTheme.SIDE_SUB);
        sbSub.setTextSize(9f);
        sbSub.setLetterSpacing(0.17f);
        sbSub.setTypeface(ShadowTheme.SANS_BOLD);
        LinearLayout.LayoutParams subLp = wrapWrap();
        subLp.topMargin = dp(3);
        brandBlock.addView(sbSub, subLp);

        sidebarUserBadge = new TextView(this);
        sidebarUserBadge.setTextColor(ShadowTheme.TEXT_SOFT);
        sidebarUserBadge.setTextSize(11f);
        sidebarUserBadge.setTypeface(ShadowTheme.SANS_MEDIUM);
        sidebarUserBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        sidebarUserBadge.setBackground(ShadowTheme.pill(ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1)));
        sidebarUserBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams ubLp = wrapWrap();
        ubLp.topMargin = dp(10);
        brandBlock.addView(sidebarUserBadge, ubLp);

        brandWrap.addView(brandBlock, matchWrap());
        View divider = new View(this);
        divider.setBackgroundColor(ShadowTheme.LINE_TOPBAR);
        brandWrap.addView(divider, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1), Gravity.BOTTOM));
        drawer.addView(brandWrap, matchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout navList = new LinearLayout(this);
        navList.setOrientation(LinearLayout.VERTICAL);
        navList.setPadding(0, dp(12), 0, dp(16));

        String lastGroup = null;
        for (ToolCatalog.Tool tool : ToolCatalog.TOOLS) {
            if (!tool.group.equals(lastGroup)) {
                lastGroup = tool.group;
                TextView groupLabel = new TextView(this);
                groupLabel.setText(tool.group.toUpperCase(Locale.US));
                groupLabel.setTextColor(ShadowTheme.SIDE_SUB);
                groupLabel.setTextSize(10f);
                groupLabel.setLetterSpacing(0.14f);
                groupLabel.setTypeface(ShadowTheme.SANS_BOLD);
                groupLabel.setPadding(dp(12), dp(14), dp(12), dp(6));
                if ("Alight Motion".equals(tool.group)) {
                    sidebarAmGroupLabel = groupLabel;
                }
                navList.addView(groupLabel);
            }

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(12), dp(11), dp(12), dp(11));
            item.setMinimumHeight(dp(46));
            item.setContentDescription(tool.name);

            ShadowIconView icon = new ShadowIconView(this, tool.icon, ShadowTheme.MUTED);
            LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(18), dp(18));
            icLp.setMarginEnd(dp(12));
            item.addView(icon, icLp);

            TextView label = new TextView(this);
            label.setText(tool.name);
            label.setTextColor(ShadowTheme.TEXT_NAV);
            label.setTextSize(13.5f);
            label.setTypeface(ShadowTheme.SANS_MEDIUM);
            item.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (tool.badge != null) {
                int bc = "viu".equals(tool.id) ? ShadowTheme.GOLD
                        : "enchanted".equals(tool.id) || "amfinder".equals(tool.id) ? ShadowTheme.CYAN
                        : tool.isTeal ? ShadowTheme.GREEN : ShadowTheme.RED2;
                int bbg = ShadowTheme.alphaColor(bc, 28);
                int bbd = ShadowTheme.alphaColor(bc, 110);
                TextView badge = new TextView(this);
                badge.setText(tool.badge);
                badge.setTextColor(bc);
                badge.setTextSize(9.5f);
                badge.setTypeface(ShadowTheme.SANS_BOLD);
                badge.setPadding(dp(7), dp(2), dp(7), dp(2));
                badge.setBackground(ShadowTheme.pill(bbg, bbd, dp(1)));
                item.addView(badge);
            }

            item.setOnClickListener(v -> {
                setSidebarOpen(false);
                navigateTo(tool.id);
            });
            int sideAccent = "viu".equals(tool.id) ? ShadowTheme.GOLD
                    : "enchanted".equals(tool.id) || "amfinder".equals(tool.id) ? ShadowTheme.CYAN
                    : tool.isTeal ? ShadowTheme.GREEN : ShadowTheme.RED2;
            ShadowTheme.applyFx(item, fxOverlay, sideAccent, 11f, icon, null);

            LinearLayout.LayoutParams itemLp = matchWrap();
            itemLp.bottomMargin = dp(4);
            navList.addView(item, itemLp);

            sidebarItemViews.put(tool.id, item);
            sidebarItemIcons.put(tool.id, icon);
            sidebarItemLabels.put(tool.id, label);
        }

        // Account section (Admin Data + Logout)
        TextView accGroup = new TextView(this);
        accGroup.setText("AKUN");
        accGroup.setTextColor(ShadowTheme.SIDE_SUB);
        accGroup.setTextSize(10f);
        accGroup.setLetterSpacing(0.14f);
        accGroup.setTypeface(ShadowTheme.SANS_BOLD);
        accGroup.setPadding(dp(12), dp(14), dp(12), dp(6));
        sidebarAccountGroupLabel = accGroup;
        navList.addView(accGroup);

        LinearLayout adminItem = buildSimpleSidebarItem("Data Admin", "crown", ShadowTheme.GOLD, "ADMIN", () -> {
            setSidebarOpen(false);
            navigateTo("auth-admin");
        });
        sidebarAdminItem = adminItem;
        LinearLayout.LayoutParams admLp = matchWrap();
        admLp.bottomMargin = dp(4);
        navList.addView(adminItem, admLp);

        LinearLayout logoutItem = buildSimpleSidebarItem("Keluar", "arrow_up_right", ShadowTheme.RED2, null, () -> {
            setSidebarOpen(false);
            if (authManager.getSupabase() != null) {
                apiExecutor.execute(() -> authManager.getSupabase().signOutRemote());
            }
            authManager.logout();
            toast("Berhasil keluar.", "info");
            applyViewImmediately("home");
            refreshAccessUi();
        });
        sidebarLogoutItem = logoutItem;
        LinearLayout.LayoutParams loLp = matchWrap();
        loLp.bottomMargin = dp(4);
        navList.addView(logoutItem, loLp);

        scroll.addView(navList, matchWrap());
        drawer.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return drawer;
    }

    private LinearLayout buildSimpleSidebarItem(String title, String iconName, int accent, String badgeText, Runnable onClick) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.setPadding(dp(12), dp(11), dp(12), dp(11));
        item.setMinimumHeight(dp(46));
        item.setContentDescription(title);

        ShadowIconView icon = new ShadowIconView(this, iconName, accent);
        LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        icLp.setMarginEnd(dp(12));
        item.addView(icon, icLp);

        TextView label = new TextView(this);
        label.setText(title);
        label.setTextColor(ShadowTheme.TEXT_NAV);
        label.setTextSize(13.5f);
        label.setTypeface(ShadowTheme.SANS_MEDIUM);
        item.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (badgeText != null) {
            TextView badge = new TextView(this);
            badge.setText(badgeText);
            badge.setTextColor(accent);
            badge.setTextSize(9.5f);
            badge.setTypeface(ShadowTheme.SANS_BOLD);
            badge.setPadding(dp(7), dp(2), dp(7), dp(2));
            badge.setBackground(ShadowTheme.pill(
                    ShadowTheme.alphaColor(accent, 28),
                    ShadowTheme.alphaColor(accent, 110),
                    dp(1)
            ));
            item.addView(badge);
        }

        item.setBackground(ShadowTheme.rippleSurface(Color.TRANSPARENT, 0, 0, dp(11), 0x1AFFFFFF));
        item.setOnClickListener(v -> onClick.run());
        ShadowTheme.applyFx(item, fxOverlay, accent, 11f, icon, null);
        return item;
    }

    private LinearLayout.LayoutParams makeGridCellLp(boolean isLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.setMarginEnd(dp(5));
        else lp.setMarginStart(dp(5));
        return lp;
    }

    private LinearLayout buildDownloaderView() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER_HORIZONTAL);

        LinearLayout eyebrow = makeEyebrow("OTOMATIS", false);
        toolEyebrowText = (TextView) eyebrow.getChildAt(1);
        view.addView(eyebrow);

        toolTitle = new TextView(this);
        toolTitle.setTextColor(ShadowTheme.TEXT);
        toolTitle.setTextSize(32f);
        toolTitle.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        toolTitle.setLetterSpacing(-0.025f);
        toolTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tLp = wrapWrap();
        tLp.topMargin = dp(14);
        tLp.bottomMargin = dp(8);
        view.addView(toolTitle, tLp);

        toolSubtitle = new TextView(this);
        toolSubtitle.setTextColor(ShadowTheme.MUTED);
        toolSubtitle.setTextSize(14f);
        toolSubtitle.setGravity(Gravity.CENTER);
        toolSubtitle.setLineSpacing(dp(2), 1.1f);
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.bottomMargin = dp(20);
        view.addView(toolSubtitle, sLp);

        // Composer Sub-card
        LinearLayout card = makeSubCard();

        // Input shell
        LinearLayout inputShell = new LinearLayout(this);
        inputShell.setOrientation(LinearLayout.HORIZONTAL);
        inputShell.setGravity(Gravity.CENTER_VERTICAL);
        inputShell.setPadding(dp(12), dp(4), dp(6), dp(4));
        inputShell.setBackground(ShadowTheme.roundRect(
                ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(11)));

        ShadowIconView linkIcon = new ShadowIconView(this, "link", ShadowTheme.MUTED);
        LinearLayout.LayoutParams liLp = new LinearLayout.LayoutParams(dp(18), dp(18));
        liLp.setMarginEnd(dp(8));
        inputShell.addView(linkIcon, liLp);

        mediaInput = new EditText(this);
        mediaInput.setTextColor(ShadowTheme.TEXT);
        mediaInput.setHintTextColor(ShadowTheme.FOOTER_TEXT);
        mediaInput.setTextSize(14f);
        mediaInput.setBackground(null);
        mediaInput.setSingleLine(true);
        mediaInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        mediaInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        mediaInput.setMinimumHeight(dp(44));
        mediaInput.setContentDescription("Masukkan URL atau kata kunci media");
        mediaInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                submitDownload();
                return true;
            }
            return false;
        });
        inputShell.addView(mediaInput, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button clearBtn = new Button(this);
        clearBtn.setText("×");
        clearBtn.setTextColor(ShadowTheme.MUTED);
        clearBtn.setTextSize(18f);
        clearBtn.setPadding(0, 0, 0, 0);
        clearBtn.setBackground(ShadowTheme.rippleSurface(Color.TRANSPARENT, 0, 0, dp(8), 0x22FFFFFF));
        clearBtn.setContentDescription("Bersihkan tautan");
        clearBtn.setVisibility(View.GONE);
        clearBtn.setOnClickListener(v -> {
            mediaInput.setText("");
            updateInputHints();
            mediaInput.requestFocus();
        });
        ShadowTheme.applyFx(clearBtn, fxOverlay, ShadowTheme.RED2, 8f, null, null);
        btnClearInput = clearBtn;
        inputShell.addView(clearBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));

        Button pasteBtn = new Button(this);
        pasteBtn.setText("Tempel");
        pasteBtn.setAllCaps(false);
        pasteBtn.setTextColor(ShadowTheme.TEXT_SOFT);
        pasteBtn.setTextSize(12.5f);
        pasteBtn.setTypeface(ShadowTheme.SANS_MEDIUM);
        pasteBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        pasteBtn.setMinimumHeight(dp(38));
        pasteBtn.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(8), 0x33FF6277));
        pasteBtn.setContentDescription("Tempel dari clipboard");
        pasteBtn.setOnClickListener(v -> pasteFromClipboard(mediaInput));
        ShadowTheme.applyFx(pasteBtn, fxOverlay, ShadowTheme.RED2, 8f, null, null);
        inputShell.addView(pasteBtn, wrapWrap());

        card.addView(inputShell, matchWrap());

        // Dynamic options row (YouTube / Spotify)
        composerOptions = new LinearLayout(this);
        composerOptions.setOrientation(LinearLayout.VERTICAL);
        composerOptions.setVisibility(View.GONE);
        LinearLayout.LayoutParams optLp = matchWrap();
        optLp.topMargin = dp(12);
        card.addView(composerOptions, optLp);

        // Detect bar
        detectBar = new TextView(this);
        detectBar.setTextColor(ShadowTheme.GREEN);
        detectBar.setTextSize(12f);
        detectBar.setTypeface(ShadowTheme.SANS_MEDIUM);
        detectBar.setPadding(dp(10), dp(6), dp(10), dp(6));
        detectBar.setBackground(ShadowTheme.roundRect(ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, dp(1), dp(8)));
        detectBar.setVisibility(View.GONE);
        detectBar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams detLp = matchWrap();
        detLp.topMargin = dp(10);
        card.addView(detectBar, detLp);

        // Submit row
        FrameLayout submitWrap = new FrameLayout(this);
        btnSubmitDownload = new Button(this);
        btnSubmitDownload.setText("Proses");
        btnSubmitDownload.setAllCaps(false);
        btnSubmitDownload.setTextColor(Color.WHITE);
        btnSubmitDownload.setTextSize(14.5f);
        btnSubmitDownload.setTypeface(ShadowTheme.SANS_BOLD);
        btnSubmitDownload.setMinimumHeight(dp(48));
        btnSubmitDownload.setBackground(ShadowTheme.primaryButtonDrawable(this));
        btnSubmitDownload.setOnClickListener(v -> submitDownload());
        ShadowTheme.applyPressFeedback(btnSubmitDownload, fxOverlay, false);
        submitWrap.addView(btnSubmitDownload, matchWrap());

        submitSpinner = new ProgressBar(this);
        submitSpinner.setVisibility(View.GONE);
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL | Gravity.END);
        spLp.setMarginEnd(dp(16));
        submitWrap.addView(submitSpinner, spLp);

        LinearLayout.LayoutParams swLp = matchWrap();
        swLp.topMargin = dp(12);
        card.addView(submitWrap, swLp);

        // Quick action row (Back + Try example)
        LinearLayout helperRow = new LinearLayout(this);
        helperRow.setOrientation(LinearLayout.HORIZONTAL);
        helperRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams hrLp = matchWrap();
        hrLp.topMargin = dp(12);

        Button backBtn = makeBackButton();
        helperRow.addView(backBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button exampleBtn = new Button(this);
        exampleBtn.setText("Coba contoh");
        exampleBtn.setAllCaps(false);
        exampleBtn.setTextColor(ShadowTheme.RED2);
        exampleBtn.setTextSize(12.5f);
        exampleBtn.setTypeface(ShadowTheme.SANS_MEDIUM);
        exampleBtn.setMinimumHeight(dp(44));
        exampleBtn.setBackground(ShadowTheme.rippleSurface(Color.TRANSPARENT, 0, 0, dp(10), 0x22FF6277));
        exampleBtn.setOnClickListener(v -> {
            ToolCatalog.Tool t = ToolCatalog.get(activeView);
            if (t.example != null && !t.example.isEmpty()) {
                mediaInput.setText(t.example);
                updateInputHints();
                mediaInput.setSelection(mediaInput.getText().length());
            }
        });
        ShadowTheme.applyFx(exampleBtn, fxOverlay, ShadowTheme.RED2, 10f, null, null);
        LinearLayout.LayoutParams exLp = wrapWrap();
        exLp.setMarginStart(dp(8));
        helperRow.addView(exampleBtn, exLp);
        card.addView(helperRow, hrLp);

        view.addView(card, matchWrap());

        // Notice banner
        toolNotice = new TextView(this);
        toolNotice.setTextSize(13f);
        toolNotice.setPadding(dp(14), dp(12), dp(14), dp(12));
        toolNotice.setVisibility(View.GONE);
        toolNotice.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams noticeLp = matchWrap();
        noticeLp.topMargin = dp(14);
        view.addView(toolNotice, noticeLp);

        // Result area
        resultArea = new LinearLayout(this);
        resultArea.setOrientation(LinearLayout.VERTICAL);
        resultArea.setVisibility(View.GONE);
        resultArea.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams resLp = matchWrap();
        resLp.topMargin = dp(16);
        view.addView(resultArea, resLp);

        // Supported platforms strip
        emptyStateArea = new LinearLayout(this);
        emptyStateArea.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams esLp = matchWrap();
        esLp.topMargin = dp(20);
        TextView stripLabel = new TextView(this);
        stripLabel.setText("PLATFORM DIDUKUNG");
        stripLabel.setTextColor(ShadowTheme.SUB_BRAND);
        stripLabel.setTextSize(10f);
        stripLabel.setLetterSpacing(0.14f);
        stripLabel.setTypeface(ShadowTheme.SANS_BOLD);
        emptyStateArea.addView(stripLabel);

        LinearLayout chipRows = new LinearLayout(this);
        chipRows.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams crLp = matchWrap();
        crLp.topMargin = dp(10);

        List<ToolCatalog.Tool> platforms = new ArrayList<>();
        for (ToolCatalog.Tool t : ToolCatalog.TOOLS) {
            if ("Download".equals(t.group) && !t.isSpecialView && !"auto".equals(t.id)) platforms.add(t);
        }
        for (int i = 0; i < platforms.size(); i += 3) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.bottomMargin = dp(8);
            for (int j = 0; j < 3; j++) {
                int idx = i + j;
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (j > 0) cLp.setMarginStart(dp(6));
                if (idx < platforms.size()) {
                    ToolCatalog.Tool pt = platforms.get(idx);
                    TextView chip = new TextView(this);
                    chip.setText(pt.shortName);
                    chip.setTextColor(ShadowTheme.TEXT_SOFT);
                    chip.setTextSize(11.5f);
                    chip.setGravity(Gravity.CENTER);
                    chip.setMaxLines(1);
                    chip.setEllipsize(TextUtils.TruncateAt.END);
                    chip.setPadding(dp(6), dp(9), dp(6), dp(9));
                    chip.setMinimumHeight(dp(40));
                    chip.setBackground(ShadowTheme.rippleSurface(
                            ShadowTheme.PANEL, ShadowTheme.LINE, dp(1), dp(10), 0x33FF6277));
                    chip.setOnClickListener(v -> {
                        applyViewImmediately(pt.id);
                        mediaInput.requestFocus();
                    });
                    ShadowTheme.applyFx(chip, fxOverlay, ShadowTheme.RED2, 10f, null, null);
                    r.addView(chip, cLp);
                } else {
                    r.addView(new View(this), cLp);
                }
            }
            chipRows.addView(r, rLp);
        }
        emptyStateArea.addView(chipRows, crLp);
        view.addView(emptyStateArea, esLp);

        mediaInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updateInputHints(); }
        });

        view.addView(makeFooter(), matchWrap());
        return view;
    }

    private LinearLayout buildAmpremView() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER_HORIZONTAL);

        view.addView(makeEyebrow("FITUR KHUSUS", false));

        TextView h1 = new TextView(this);
        h1.setText(ShadowTheme.accentTitle("Alight Motion ", "Premium", ""));
        h1.setTextColor(ShadowTheme.TEXT);
        h1.setTextSize(30f);
        h1.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        h1.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams h1Lp = wrapWrap();
        h1Lp.topMargin = dp(14);
        h1Lp.bottomMargin = dp(8);
        view.addView(h1, h1Lp);

        TextView sub = new TextView(this);
        sub.setText("Kirim magic link verifikasi ke email kamu, lalu tempel tautan sign-in dari Alight Creative untuk mengaktifkan status premium.");
        sub.setTextColor(ShadowTheme.MUTED);
        sub.setTextSize(13.5f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.bottomMargin = dp(20);
        view.addView(sub, sLp);

        LinearLayout card = makeSubCard();

        // Mode switcher + timer
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));

        btnAmpremGuided = makeSegButton("2 Langkah", true);
        btnAmpremQuick = makeSegButton("Mode Cepat", false);
        btnAmpremGuided.setOnClickListener(v -> {
            ampremMode = "guided";
            styleSegButton(btnAmpremGuided, true);
            styleSegButton(btnAmpremQuick, false);
            setAmpremStep(ampremExpiresAt > 0L ? 2 : 1);
        });
        btnAmpremQuick.setOnClickListener(v -> {
            ampremMode = "quick";
            styleSegButton(btnAmpremGuided, false);
            styleSegButton(btnAmpremQuick, true);
            setAmpremStep(2);
        });
        seg.addView(btnAmpremGuided, wrapWrap());
        seg.addView(btnAmpremQuick, wrapWrap());
        topRow.addView(seg, wrapWrap());

        topRow.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        ampremTimerBox = new LinearLayout(this);
        ampremTimerBox.setOrientation(LinearLayout.HORIZONTAL);
        ampremTimerBox.setGravity(Gravity.CENTER_VERTICAL);
        ampremTimerBox.setPadding(dp(10), dp(6), dp(10), dp(6));
        ampremTimerBox.setBackground(ShadowTheme.pill(ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, dp(1)));
        ampremTimerBox.setVisibility(View.GONE);
        ampremCountdown = new TextView(this);
        ampremCountdown.setText("05:00");
        ampremCountdown.setTextColor(ShadowTheme.GREEN);
        ampremCountdown.setTextSize(12f);
        ampremCountdown.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        ampremTimerBox.addView(ampremCountdown);
        topRow.addView(ampremTimerBox);
        card.addView(topRow, matchWrap());

        // Stepper
        ampremStepper = new LinearLayout(this);
        ampremStepper.setOrientation(LinearLayout.HORIZONTAL);
        ampremStepper.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams stLp = matchWrap();
        stLp.topMargin = dp(16);
        stLp.bottomMargin = dp(14);

        step1Circle = makeStepCircle("1");
        step1Label = makeStepLabel("Kirim Magic Link");
        View stepLine = new View(this);
        stepLine.setBackgroundColor(ShadowTheme.LINE);
        step2Circle = makeStepCircle("2");
        step2Label = makeStepLabel("Verifikasi & Klaim");

        ampremStepper.addView(step1Circle, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout.LayoutParams l1Lp = wrapWrap();
        l1Lp.setMarginStart(dp(6));
        ampremStepper.addView(step1Label, l1Lp);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(0, dp(1), 1f);
        lineLp.setMargins(dp(8), 0, dp(8), 0);
        ampremStepper.addView(stepLine, lineLp);
        ampremStepper.addView(step2Circle, new LinearLayout.LayoutParams(dp(26), dp(26)));
        LinearLayout.LayoutParams l2Lp = wrapWrap();
        l2Lp.setMarginStart(dp(6));
        ampremStepper.addView(step2Label, l2Lp);
        card.addView(ampremStepper, stLp);

        // Step 1 Form
        ampremFormLink = new LinearLayout(this);
        ampremFormLink.setOrientation(LinearLayout.VERTICAL);
        ampremFormLink.addView(makeFieldLabel("Email Alight Motion"));
        ampremEmail = makeInputField("nama@gmail.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 1);
        ampremFormLink.addView(ampremEmail, matchWrap());

        FrameLayout sendWrap = new FrameLayout(this);
        btnAmpremSend = new Button(this);
        btnAmpremSend.setText("Kirim Magic Link");
        btnAmpremSend.setAllCaps(false);
        btnAmpremSend.setTextColor(Color.WHITE);
        btnAmpremSend.setTextSize(14f);
        btnAmpremSend.setTypeface(ShadowTheme.SANS_BOLD);
        btnAmpremSend.setMinimumHeight(dp(48));
        btnAmpremSend.setBackground(ShadowTheme.primaryButtonDrawable(this));
        btnAmpremSend.setOnClickListener(v -> submitAmpremLink());
        ShadowTheme.applyPressFeedback(btnAmpremSend, fxOverlay, false);
        sendWrap.addView(btnAmpremSend, matchWrap());
        ampremSendSpinner = new ProgressBar(this);
        ampremSendSpinner.setVisibility(View.GONE);
        FrameLayout.LayoutParams s1Lp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL | Gravity.END);
        s1Lp.setMarginEnd(dp(14));
        sendWrap.addView(ampremSendSpinner, s1Lp);
        LinearLayout.LayoutParams sw1Lp = matchWrap();
        sw1Lp.topMargin = dp(12);
        ampremFormLink.addView(sendWrap, sw1Lp);
        card.addView(ampremFormLink, matchWrap());

        // Step 2 Form
        ampremFormClaim = new LinearLayout(this);
        ampremFormClaim.setOrientation(LinearLayout.VERTICAL);
        ampremFormClaim.setVisibility(View.GONE);
        ampremFormClaim.addView(makeFieldLabel("Email Terdaftar"));
        ampremEmailConfirm = makeInputField("nama@gmail.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, 1);
        ampremFormClaim.addView(ampremEmailConfirm, matchWrap());

        TextView linkLbl = makeFieldLabel("Link \"Sign in to Alight Creative\"");
        LinearLayout.LayoutParams llLp = matchWrap();
        llLp.topMargin = dp(10);
        ampremFormClaim.addView(linkLbl, llLp);
        ampremLink = makeInputField("https://alight-creative.firebaseapp.com/__/auth/action?...", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 3);
        ampremFormClaim.addView(ampremLink, matchWrap());

        TextView hint = new TextView(this);
        hint.setText("Cek inbox atau folder spam email kamu, lalu salin URL lengkap tombol sign-in.");
        hint.setTextColor(ShadowTheme.MUTED);
        hint.setTextSize(11.5f);
        LinearLayout.LayoutParams hLp = matchWrap();
        hLp.topMargin = dp(6);
        ampremFormClaim.addView(hint, hLp);

        FrameLayout claimWrap = new FrameLayout(this);
        btnAmpremClaim = new Button(this);
        btnAmpremClaim.setText("Verifikasi & Klaim Premium");
        btnAmpremClaim.setAllCaps(false);
        btnAmpremClaim.setTextColor(ShadowTheme.LOADER_BG);
        btnAmpremClaim.setTextSize(14f);
        btnAmpremClaim.setTypeface(ShadowTheme.SANS_BOLD);
        btnAmpremClaim.setMinimumHeight(dp(48));
        btnAmpremClaim.setBackground(ShadowTheme.tealButtonDrawable(this));
        btnAmpremClaim.setOnClickListener(v -> submitAmpremClaim());
        ShadowTheme.applyPressFeedback(btnAmpremClaim, fxOverlay, true);
        claimWrap.addView(btnAmpremClaim, matchWrap());
        ampremClaimSpinner = new ProgressBar(this);
        ampremClaimSpinner.setVisibility(View.GONE);
        FrameLayout.LayoutParams s2Lp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER_VERTICAL | Gravity.END);
        s2Lp.setMarginEnd(dp(14));
        claimWrap.addView(ampremClaimSpinner, s2Lp);
        LinearLayout.LayoutParams cwLp = matchWrap();
        cwLp.topMargin = dp(12);
        ampremFormClaim.addView(claimWrap, cwLp);

        Button cancelBtn = new Button(this);
        cancelBtn.setText("Batalkan Sesi");
        cancelBtn.setAllCaps(false);
        cancelBtn.setTextColor(ShadowTheme.TEXT_SOFT);
        cancelBtn.setTextSize(13f);
        cancelBtn.setMinimumHeight(dp(44));
        cancelBtn.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(10), 0x22FFFFFF));
        cancelBtn.setOnClickListener(v -> cancelAmpremSession());
        ShadowTheme.applyFx(cancelBtn, fxOverlay, ShadowTheme.RED2, 10f, null, null);
        LinearLayout.LayoutParams cbLp = matchWrap();
        cbLp.topMargin = dp(8);
        ampremFormClaim.addView(cancelBtn, cbLp);

        card.addView(ampremFormClaim, matchWrap());

        // Feedback banner
        ampremFeedback = new TextView(this);
        ampremFeedback.setTextSize(13f);
        ampremFeedback.setPadding(dp(12), dp(10), dp(12), dp(10));
        ampremFeedback.setVisibility(View.GONE);
        ampremFeedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        LinearLayout.LayoutParams fbLp = matchWrap();
        fbLp.topMargin = dp(12);
        card.addView(ampremFeedback, fbLp);

        LinearLayout.LayoutParams backLp = matchWrap();
        backLp.topMargin = dp(14);
        card.addView(makeBackButton(), backLp);

        view.addView(card, matchWrap());
        view.addView(makeFooter(), matchWrap());
        setAmpremStep(1);
        return view;
    }

    private LinearLayout buildHistoryView() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER_HORIZONTAL);

        view.addView(makeEyebrow("LOKAL", false));

        TextView h1 = new TextView(this);
        h1.setText(ShadowTheme.accentTitle("Riwayat ", "Unduhan", ""));
        h1.setTextColor(ShadowTheme.TEXT);
        h1.setTextSize(30f);
        h1.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        h1.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams h1Lp = wrapWrap();
        h1Lp.topMargin = dp(14);
        h1Lp.bottomMargin = dp(6);
        view.addView(h1, h1Lp);

        TextView sub = new TextView(this);
        sub.setText("Daftar tautan yang pernah kamu proses disimpan lokal di perangkat ini.");
        sub.setTextColor(ShadowTheme.MUTED);
        sub.setTextSize(13.5f);
        sub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.bottomMargin = dp(16);
        view.addView(sub, sLp);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(makeBackButton(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button clearAll = new Button(this);
        clearAll.setText("Hapus Semua");
        clearAll.setAllCaps(false);
        clearAll.setTextColor(ShadowTheme.RED2);
        clearAll.setTextSize(13f);
        clearAll.setTypeface(ShadowTheme.SANS_MEDIUM);
        clearAll.setMinimumHeight(dp(44));
        clearAll.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.ERR_SOFT, ShadowTheme.ERR_BORDER, dp(1), dp(11), 0x33FF6277));
        clearAll.setOnClickListener(v -> {
            prefs.edit().remove(KEY_HISTORY).apply();
            renderHistory();
            toast("Riwayat dibersihkan", "success");
        });
        ShadowTheme.applyFx(clearAll, fxOverlay, ShadowTheme.RED2, 11f, null, null);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginStart(dp(8));
        actions.addView(clearAll, cLp);
        LinearLayout.LayoutParams aLp = matchWrap();
        aLp.bottomMargin = dp(14);
        view.addView(actions, aLp);

        historyList = new LinearLayout(this);
        historyList.setOrientation(LinearLayout.VERTICAL);
        view.addView(historyList, matchWrap());

        view.addView(makeFooter(), matchWrap());
        return view;
    }

    // ===================== STORAGE MANAGER VIEW =====================
    private LinearLayout buildStorageManagerView() {
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setGravity(Gravity.CENTER_HORIZONTAL);

        view.addView(makeEyebrow("PENYIMPANAN", false));

        TextView h1 = new TextView(this);
        h1.setText(ShadowTheme.accentTitle("Storage ", "Manager", ""));
        h1.setTextColor(ShadowTheme.TEXT);
        h1.setTextSize(30f);
        h1.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
        h1.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams h1Lp = wrapWrap();
        h1Lp.topMargin = dp(14);
        h1Lp.bottomMargin = dp(6);
        view.addView(h1, h1Lp);

        storageSummaryText = new TextView(this);
        storageSummaryText.setText("Video, foto, dan audio hasil unduhan Shadow Tools di perangkat ini.");
        storageSummaryText.setTextColor(ShadowTheme.MUTED);
        storageSummaryText.setTextSize(13f);
        storageSummaryText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams sLp = matchWrap();
        sLp.bottomMargin = dp(14);
        view.addView(storageSummaryText, sLp);

        // Action row: Back / Refresh / Delete All
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.addView(makeBackButton(), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button refreshBtn = makeSecondaryButton("Segarkan", v -> {
            renderStorageManager();
            toast("Daftar penyimpanan diperbarui", "success");
        });
        LinearLayout.LayoutParams rfLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rfLp.setMarginStart(dp(8));
        actions.addView(refreshBtn, rfLp);

        Button clearAll = new Button(this);
        clearAll.setText("Hapus Semua");
        clearAll.setAllCaps(false);
        clearAll.setTextColor(ShadowTheme.RED2);
        clearAll.setTextSize(12.5f);
        clearAll.setTypeface(ShadowTheme.SANS_MEDIUM);
        clearAll.setMinimumHeight(dp(44));
        clearAll.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.ERR_SOFT, ShadowTheme.ERR_BORDER, dp(1), dp(11), 0x33FF6277));
        clearAll.setOnClickListener(v -> showDeleteAllStorageDialog());
        ShadowTheme.applyFx(clearAll, fxOverlay, ShadowTheme.RED2, 11f, null, null);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginStart(dp(8));
        actions.addView(clearAll, cLp);

        LinearLayout.LayoutParams aLp = matchWrap();
        aLp.bottomMargin = dp(12);
        view.addView(actions, aLp);

        // Filter row: Semua / Video / Foto / Audio
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        filterRow.setGravity(Gravity.CENTER);
        storageFilterButtons.clear();
        String[][] filters = {
                {"all", "Semua"},
                {"video", "Video"},
                {"image", "Foto"},
                {"audio", "Audio"}
        };
        for (int i = 0; i < filters.length; i++) {
            final String fid = filters[i][0];
            Button fb = new Button(this);
            fb.setText(filters[i][1]);
            fb.setAllCaps(false);
            fb.setTextSize(12f);
            fb.setTypeface(ShadowTheme.SANS_BOLD);
            fb.setMinimumHeight(dp(36));
            fb.setPadding(dp(10), dp(6), dp(10), dp(6));
            fb.setOnClickListener(v -> {
                storageFilter = fid;
                updateStorageFilterButtons();
                renderStorageManager();
            });
            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) fLp.setMarginStart(dp(6));
            filterRow.addView(fb, fLp);
            storageFilterButtons.put(fid, fb);
        }
        LinearLayout.LayoutParams frLp = matchWrap();
        frLp.bottomMargin = dp(14);
        view.addView(filterRow, frLp);
        updateStorageFilterButtons();

        storageList = new LinearLayout(this);
        storageList.setOrientation(LinearLayout.VERTICAL);
        view.addView(storageList, matchWrap());

        view.addView(makeFooter(), matchWrap());
        return view;
    }

    private void updateStorageFilterButtons() {
        for (Map.Entry<String, Button> e : storageFilterButtons.entrySet()) {
            boolean active = e.getKey().equals(storageFilter);
            Button b = e.getValue();
            b.setTextColor(active ? Color.WHITE : ShadowTheme.MUTED);
            b.setBackground(active
                    ? ShadowTheme.roundRect(ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, dp(1), dp(99))
                    : ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(99)));
        }
    }

    // ===================== TIKTOK FLOATING ICON TRIGGER =====================
    private FrameLayout buildTikTokFloatingButton() {
        FrameLayout btn = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFED2F52, 0xFF9F1239}
        );
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(dp(1), 0x88FFFFFF);
        btn.setBackground(bg);
        btn.setElevation(dp(8));
        btn.setContentDescription("Mode Ikon Mengambang TikTok");

        ShadowIconView ico = new ShadowIconView(this, "float", Color.WHITE);
        btn.addView(ico, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
        btn.setOnClickListener(v -> launchFloatingTikTokMode());
        ShadowTheme.applyPressFeedback(btn, fxOverlay, false);
        return btn;
    }

    private void updateTikTokFloatVisibility() {
        if (tiktokFloatBtn == null) return;
        boolean show = "tiktok".equals(activeView) && !sidebarOpen;
        tiktokFloatBtn.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    private void launchFloatingTikTokMode() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            toast("Izinkan tampil di atas aplikasi lain terlebih dahulu", "error");
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                toast("Buka Pengaturan > Izin Overlay untuk Shadow Tools", "error");
            }
            return;
        }

        if (!TikTokAccessibilityService.isServiceEnabled(this)) {
            new AlertDialog.Builder(this)
                    .setTitle("Aktifkan Auto-Deteksi TikTok?")
                    .setMessage("Agar ikon mengambang bisa otomatis membaca video TikTok yang sedang ditonton, aktifkan layanan aksesibilitas Shadow Tools.")
                    .setPositiveButton("Aktifkan", (d, w) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
                        } catch (Exception e) {
                            toast("Tidak bisa membuka Pengaturan Aksesibilitas", "error");
                        }
                    })
                    .setNegativeButton("Lanjut Saja", (d, w) -> startFloatingAndMinimize())
                    .setNeutralButton("Batal", null)
                    .show();
            return;
        }

        startFloatingAndMinimize();
    }

    private void startFloatingAndMinimize() {
        try {
            FloatingTikTokService.start(this);
            toast("Mode ikon mengambang aktif. 1x: unduh · 2x: tutup", "success");
            moveTaskToBack(true);
        } catch (Exception e) {
            toast("Gagal memulai ikon mengambang: " + e.getMessage(), "error");
        }
    }

    // Navigation & Sidebar
    private void setSidebarOpen(boolean open) {
        if (sidebarOpen == open) return;
        sidebarOpen = open;
        int w = sidebar.getWidth() > 0 ? sidebar.getWidth() : dp(290);
        menuToggleIcon.setIconName(open ? "close" : "menu");
        ambientBg.setPaused(open);
        updateTikTokFloatVisibility();

        if (open) {
            scrim.setVisibility(View.VISIBLE);
            sidebar.setVisibility(View.VISIBLE);
            scrim.animate().alpha(1f).setDuration(220L).start();
            sidebar.animate().translationX(0f).setDuration(260L).setInterpolator(new DecelerateInterpolator()).start();
        } else {
            scrim.animate().alpha(0f).setDuration(200L).withEndAction(() -> scrim.setVisibility(View.GONE)).start();
            sidebar.animate().translationX(-w).setDuration(220L).withEndAction(() -> sidebar.setVisibility(View.GONE)).start();
        }
    }

    private void refreshAccessUi() {
        boolean loggedIn = authManager != null && authManager.isLoggedIn();
        boolean canAm = loggedIn && authManager.canAccessAm();
        boolean isAdmin = loggedIn && authManager.isAdmin();

        if (featureViews != null) {
            featureViews.setAmVisible(canAm);
        }
        if (sidebarAmGroupLabel != null) {
            sidebarAmGroupLabel.setVisibility(canAm ? View.VISIBLE : View.GONE);
        }
        for (Map.Entry<String, View> e : sidebarItemViews.entrySet()) {
            if (AuthManager.isAmView(e.getKey())) {
                e.getValue().setVisibility(canAm ? View.VISIBLE : View.GONE);
            }
        }
        if (sidebarAccountGroupLabel != null) {
            sidebarAccountGroupLabel.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        }
        if (sidebarAdminItem != null) {
            sidebarAdminItem.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        }
        if (sidebarLogoutItem != null) {
            sidebarLogoutItem.setVisibility(loggedIn ? View.VISIBLE : View.GONE);
        }
        if (sidebarUserBadge != null) {
            if (loggedIn) {
                AuthManager.UserRecord u = authManager.getCurrentUser();
                String role = AuthManager.roleDisplayName(u.role);
                int roleColor = isAdmin ? ShadowTheme.GOLD : (canAm ? ShadowTheme.GREEN : ShadowTheme.MUTED);
                sidebarUserBadge.setText(u.name + " · " + role);
                sidebarUserBadge.setTextColor(roleColor);
                sidebarUserBadge.setBackground(ShadowTheme.pill(
                        ShadowTheme.alphaColor(roleColor, 26),
                        ShadowTheme.alphaColor(roleColor, 100),
                        dp(1)
                ));
                sidebarUserBadge.setVisibility(View.VISIBLE);
            } else {
                sidebarUserBadge.setVisibility(View.GONE);
            }
        }
        if (authViews != null) {
            authViews.refreshGate();
        }
        if (!canAm && AuthManager.isAmView(activeView)) {
            applyViewImmediately("home");
        } else if (!isAdmin && AuthManager.isAdminView(activeView)) {
            applyViewImmediately("home");
        }
    }

    private void handleOAuthClick(String provider) {
        String label = AuthManager.providerDisplayName(provider);
        if (authManager.isOAuthConfigured(provider)) {
            String endpoint = authManager.getOAuthEndpoint(provider);
            openExternalUrl(endpoint);
            toast("Membuka login " + label + "...", "info");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Login " + label + " Belum Aktif")
                .setMessage("Supabase belum dikonfigurasi.\n\n"
                        + "Login sebagai Admin -> buka menu Data Admin -> isi Supabase Project URL & Anon Key, "
                        + "lalu aktifkan provider " + label + " di dashboard Supabase "
                        + "(Redirect URL: " + SupabaseAuthClient.REDIRECT_URI + ").")
                .setPositiveButton("Mengerti", null)
                .show();
    }

    private void handleOAuthIntent(Intent intent) {
        if (intent == null || authManager == null || authManager.getSupabase() == null) return;
        Uri data = intent.getData();
        if (data == null) return;
        if (!"shadowtools".equalsIgnoreCase(data.getScheme())
                || !"auth".equalsIgnoreCase(data.getHost())) {
            return;
        }
        intent.setData(null);
        toast("Memverifikasi login sosial...", "info");
        apiExecutor.execute(() -> {
            SupabaseAuthClient.Result res = authManager.getSupabase().handleOAuthCallback(data);
            mainHandler.post(() -> {
                if (res.ok && res.user != null) {
                    authManager.startExternalSession(res.user);
                    toast(res.message, "success");
                    refreshAccessUi();
                    applyViewImmediately("home");
                } else {
                    toast(res.message, "error");
                }
            });
        });
    }

    private void navigateTo(String viewId) {
        if (viewId == null) return;
        if (authManager == null || !authManager.isLoggedIn()) {
            if (authViews != null) authViews.refreshGate();
            toast("Silakan login terlebih dahulu.", "error");
            return;
        }
        if (AuthManager.isAmView(viewId) && !authManager.canAccessAm()) {
            toast("Fitur Alight Motion terkunci. Hanya Admin & Sub Admin.", "error");
            return;
        }
        if (AuthManager.isAdminView(viewId) && !authManager.isAdmin()) {
            toast("Akses ditolak. Hanya Admin.", "error");
            return;
        }
        if ("anime".equals(viewId)) {
            setSidebarOpen(false);
            hideKeyboard();
            startActivity(new Intent(this, AnimeActivity.class));
            overridePendingTransition(R.anim.shadow_page_enter, R.anim.shadow_page_exit);
            return;
        }
        if (viewId.equals(activeView)) {
            setSidebarOpen(false);
            mainScroll.smoothScrollTo(0, 0);
            return;
        }
        if (navPending) return;
        navPending = true;
        setSidebarOpen(false);
        hideKeyboard();

        ambientBg.setPaused(true);
        loaderOverlay.show(LoaderOverlayView.MODE_NAV, NAV_LOAD_MS, () -> {
            applyViewImmediately(viewId);
            navPending = false;
            if (!sidebarOpen) ambientBg.setPaused(false);
        });
    }

    private void applyViewImmediately(String viewId) {
        if (AuthManager.isAdminView(viewId)) {
            if (authManager == null || !authManager.isAdmin()) {
                viewId = "home";
            }
        } else {
            if (AuthManager.isAmView(viewId) && (authManager == null || !authManager.canAccessAm())) {
                viewId = "home";
            }
        }
        activeView = AuthManager.isAdminView(viewId) ? "auth-admin" : ToolCatalog.get(viewId).id;
        boolean isHome = "home".equals(activeView);
        if (!isHome && !AuthManager.isAdminView(activeView) && prefs != null) {
            prefs.edit().putString(KEY_LAST_VIEW, activeView).apply();
        }
        ambientBg.setSubpage(!isHome);

        // Highlight active sidebar item
        for (Map.Entry<String, View> e : sidebarItemViews.entrySet()) {
            String id = e.getKey();
            boolean act = id.equals(activeView);
            e.getValue().setBackground(act
                    ? ShadowTheme.roundRect(ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, dp(1), dp(11))
                    : ShadowTheme.rippleSurface(Color.TRANSPARENT, 0, 0, dp(11), 0x1AFFFFFF));
            ShadowIconView ico = sidebarItemIcons.get(id);
            TextView lbl = sidebarItemLabels.get(id);
            if (ico != null) ico.setIconColor(act ? ShadowTheme.RED_ICON : ShadowTheme.MUTED);
            if (lbl != null) lbl.setTextColor(act ? Color.WHITE : ShadowTheme.TEXT_NAV);
        }

        homeView.setVisibility(View.GONE);
        downloadHubView.setVisibility(View.GONE);
        amHubView.setVisibility(View.GONE);
        viuView.setVisibility(View.GONE);
        amBulkView.setVisibility(View.GONE);
        amFinderView.setVisibility(View.GONE);
        enchantedView.setVisibility(View.GONE);
        downloaderView.setVisibility(View.GONE);
        ampremView.setVisibility(View.GONE);
        historyView.setVisibility(View.GONE);
        if (storageView != null) storageView.setVisibility(View.GONE);
        if (authAdminView != null) authAdminView.setVisibility(View.GONE);

        if ("home".equals(activeView)) {
            homeView.setVisibility(View.VISIBLE);
        } else if ("auth-admin".equals(activeView)) {
            if (authAdminView != null) authAdminView.setVisibility(View.VISIBLE);
            if (authViews != null) authViews.renderAdminData();
        } else if ("download-hub".equals(activeView)) {
            downloadHubView.setVisibility(View.VISIBLE);
        } else if ("am-hub".equals(activeView)) {
            amHubView.setVisibility(View.VISIBLE);
        } else if ("viu".equals(activeView)) {
            viuView.setVisibility(View.VISIBLE);
        } else if ("ambulk".equals(activeView)) {
            amBulkView.setVisibility(View.VISIBLE);
        } else if ("amfinder".equals(activeView)) {
            amFinderView.setVisibility(View.VISIBLE);
        } else if ("enchanted".equals(activeView)) {
            enchantedView.setVisibility(View.VISIBLE);
        } else if ("amprem".equals(activeView)) {
            ampremView.setVisibility(View.VISIBLE);
            checkAmpremSession();
        } else if ("history".equals(activeView)) {
            historyView.setVisibility(View.VISIBLE);
            renderHistory();
        } else if ("storage".equals(activeView)) {
            storageView.setVisibility(View.VISIBLE);
            renderStorageManager();
        } else {
            ToolCatalog.Tool tool = ToolCatalog.get(activeView);
            downloaderView.setVisibility(View.VISIBLE);
            toolEyebrowText.setText(tool.category);
            toolTitle.setText(ShadowTheme.accentTitle(tool.titlePrefix, tool.titleAccent, ""));
            toolSubtitle.setText(tool.description);
            mediaInput.setHint(tool.placeholder);
            showNotice(null, "info");
            resultArea.setVisibility(View.GONE);
            resultArea.removeAllViews();
            emptyStateArea.setVisibility(View.VISIBLE);
            updateInputHints();
        }
        updateTikTokFloatVisibility();
        mainScroll.scrollTo(0, 0);
    }

    private void updateInputHints() {
        String val = mediaInput.getText() == null ? "" : mediaInput.getText().toString().trim();
        btnClearInput.setVisibility(val.isEmpty() ? View.GONE : View.VISIBLE);

        if ("auto".equals(activeView) && !val.isEmpty()) {
            String det = ToolCatalog.detectPlatformClient(val);
            if (det != null) {
                ToolCatalog.Tool t = ToolCatalog.get(det);
                String extra = "";
                if ("youtube".equals(det) && val.toLowerCase(Locale.US).contains("music.youtube.com")) {
                    extra = " (YT Music · MP3)";
                } else if ("youtube".equals(det) && val.contains("list=")) {
                    extra = " (parameter playlist terdeteksi)";
                }
                detectBar.setText("Terdeteksi: " + t.name + extra);
                detectBar.setVisibility(View.VISIBLE);
            } else {
                detectBar.setVisibility(View.GONE);
            }
        } else {
            detectBar.setVisibility(View.GONE);
        }
        renderComposerOptions(val);
    }

    private void renderComposerOptions(String inputVal) {
        String effective = "auto".equals(activeView) ? ToolCatalog.detectPlatformClient(inputVal) : activeView;
        composerOptions.removeAllViews();

        if ("youtube".equals(effective) || "ytmusic".equals(effective)) {
            boolean isMusic = inputVal != null && inputVal.toLowerCase(Locale.US).contains("music.youtube.com");
            if (isMusic) ytFormat = "mp3";
            composerOptions.setVisibility(View.VISIBLE);

            // Format row
            LinearLayout fmtRow = makeOptRow("FORMAT");
            Button bMp4 = makeSegButton("MP4 Video", "mp4".equals(ytFormat));
            bMp4.setEnabled(!isMusic);
            bMp4.setOnClickListener(v -> { ytFormat = "mp4"; renderComposerOptions(mediaInput.getText().toString()); });
            Button bMp3 = makeSegButton("MP3 Audio", "mp3".equals(ytFormat));
            bMp3.setOnClickListener(v -> { ytFormat = "mp3"; renderComposerOptions(mediaInput.getText().toString()); });
            LinearLayout fmtSeg = makeSegGroup();
            fmtSeg.addView(bMp4);
            fmtSeg.addView(bMp3);
            fmtRow.addView(fmtSeg);
            composerOptions.addView(fmtRow, matchWrap());

            // Mode row
            LinearLayout modeRow = makeOptRow("MODE");
            LinearLayout modeSeg = makeSegGroup();
            for (String m : new String[]{"auto", "single", "playlist"}) {
                String lbl = "auto".equals(m) ? "Auto" : "single".equals(m) ? "Single" : "Playlist";
                Button b = makeSegButton(lbl, m.equals(ytMode));
                b.setOnClickListener(v -> { ytMode = m; renderComposerOptions(mediaInput.getText().toString()); });
                modeSeg.addView(b);
            }
            modeRow.addView(modeSeg);
            LinearLayout.LayoutParams mrLp = matchWrap();
            mrLp.topMargin = dp(8);
            composerOptions.addView(modeRow, mrLp);

            // Limit Spinner
            LinearLayout limRow = makeOptRow("MAKS PLAYLIST");
            Spinner spinner = new Spinner(this);
            Integer[] limits = {5, 10, 15, 25};
            String[] labels = {"5 item", "10 item", "15 item", "25 item"};
            ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, labels) {
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    TextView tv = (TextView) super.getView(position, convertView, parent);
                    tv.setTextColor(ShadowTheme.TEXT);
                    tv.setTextSize(13f);
                    return tv;
                }
            };
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);
            int selIdx = 2;
            for (int i = 0; i < limits.length; i++) if (limits[i] == ytLimit) selIdx = i;
            spinner.setSelection(selIdx);
            spinner.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(8)));
            spinner.setPadding(dp(8), dp(6), dp(8), dp(6));
            spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                @Override public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) { ytLimit = limits[pos]; }
                @Override public void onNothingSelected(AdapterView<?> parent) {}
            });
            limRow.addView(spinner);
            LinearLayout.LayoutParams lrLp = matchWrap();
            lrLp.topMargin = dp(8);
            composerOptions.addView(limRow, lrLp);
            return;
        }

        if ("spotify".equals(effective)) {
            composerOptions.setVisibility(View.VISIBLE);
            LinearLayout spRow = makeOptRow("MODE SPOTIFY");
            LinearLayout seg = makeSegGroup();
            Button bAuto = makeSegButton("Unduh / Play", "auto".equals(spMode));
            bAuto.setOnClickListener(v -> { spMode = "auto"; renderComposerOptions(mediaInput.getText().toString()); });
            Button bSearch = makeSegButton("Cari Lagu", "search".equals(spMode));
            bSearch.setOnClickListener(v -> { spMode = "search"; renderComposerOptions(mediaInput.getText().toString()); });
            seg.addView(bAuto);
            seg.addView(bSearch);
            spRow.addView(seg);
            composerOptions.addView(spRow, matchWrap());
            return;
        }

        composerOptions.setVisibility(View.GONE);
    }

    // Download API Flow
    private void submitDownload() {
        if (isProcessing) return;
        String input = mediaInput.getText() == null ? "" : mediaInput.getText().toString().trim();
        if (input.isEmpty()) {
            showNotice("Masukkan URL atau kata kunci terlebih dahulu.", "warn");
            mediaInput.requestFocus();
            return;
        }
        hideKeyboard();

        String platform = "auto".equals(activeView) ? "auto" : activeView;
        String mode = ("youtube".equals(platform) || "ytmusic".equals(platform)) ? ytMode
                : "spotify".equals(platform) ? spMode : "auto";

        isProcessing = true;
        btnSubmitDownload.setEnabled(false);
        btnSubmitDownload.setText("Memproses...");
        submitSpinner.setVisibility(View.VISIBLE);
        showNotice(null, "info");
        emptyStateArea.setVisibility(View.GONE);
        resultArea.removeAllViews();
        resultArea.setVisibility(View.VISIBLE);
        resultArea.addView(makeLoadingCard("Mengambil metadata & tautan media..."));

        apiExecutor.execute(() -> {
            try {
                JSONObject req = new JSONObject()
                        .put("platform", platform)
                        .put("input", input)
                        .put("format", ytFormat)
                        .put("mode", mode)
                        .put("limit", ytLimit);
                ShadowApi.ApiResponse res = ShadowApi.handleRequest("POST", "/api/download", req.toString());
                JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                mainHandler.post(() -> {
                    isProcessing = false;
                    btnSubmitDownload.setEnabled(true);
                    btnSubmitDownload.setText("Proses");
                    submitSpinner.setVisibility(View.GONE);

                    if (res.status >= 400 || !json.optBoolean("ok", false)) {
                        resultArea.setVisibility(View.GONE);
                        emptyStateArea.setVisibility(View.VISIBLE);
                        showNotice(json.optString("error", "Gagal memproses permintaan."), "error");
                        return;
                    }

                    JSONObject data = json.optJSONObject("data");
                    if (data != null) {
                        renderResult(data);
                        pushHistory(
                                json.optString("platform", platform),
                                data.optString("title", input),
                                input,
                                data.optString("kind", "single")
                        );
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    isProcessing = false;
                    btnSubmitDownload.setEnabled(true);
                    btnSubmitDownload.setText("Proses");
                    submitSpinner.setVisibility(View.GONE);
                    resultArea.setVisibility(View.GONE);
                    emptyStateArea.setVisibility(View.VISIBLE);
                    showNotice("Terjadi kesalahan: " + e.getMessage(), "error");
                });
            }
        });
    }

    private void renderResult(JSONObject data) {
        resultArea.removeAllViews();
        resultArea.setVisibility(View.VISIBLE);
        emptyStateArea.setVisibility(View.GONE);

        String notice = data.optString("notice", "");
        if (!notice.isEmpty()) {
            showNotice(notice, "info");
        } else if (data.optBoolean("switchedToMp3", false)) {
            showNotice("Link YouTube Music hanya mendukung audio MP3. Otomatis dialihkan ke MP3.", "info");
        }

        String kind = data.optString("kind", "single");
        if ("search".equals(kind)) {
            renderSearchResult(data);
        } else if ("playlist".equals(kind)) {
            renderPlaylistResult(data);
        } else if ("file".equals(kind)) {
            renderFileResult(data);
        } else if ("gallery".equals(kind)) {
            renderGalleryResult(data);
        } else {
            renderSingleResult(data);
        }
    }

    private void renderSingleResult(JSONObject data) {
        JSONArray media = data.optJSONArray("media");
        JSONObject audio = data.optJSONObject("audio");
        JSONObject primary = (media != null && media.length() > 0) ? media.optJSONObject(0) : audio;

        LinearLayout card = makeSubCard();
        if (primary == null) {
            if (data.optBoolean("isHlsOnly", false) && !data.optString("sourceUrl").isEmpty()) {
                card.addView(makeResultTitle(data.optString("title")));
                card.addView(makeResultSub("Track ini hanya tersedia dalam stream HLS dari SoundCloud."));
                card.addView(makeSecondaryButton("Buka di SoundCloud", v -> openExternalUrl(data.optString("sourceUrl"))));
            } else {
                showNotice("Tidak ada media yang dapat ditampilkan.", "error");
                return;
            }
            resultArea.addView(card, matchWrap());
            return;
        }

        String type = primary.optString("type", "video");
        String title = data.optString("title", "Media");
        String previewUrl = primary.optString("previewUrl", primary.optString("url"));
        String dlUrl = primary.optString("proxyUrl", primary.optString("url"));
        String fn = primary.optString("filename", "shadowtools_media");

        // Thumbnail preview
        String thumb = data.optString("thumbnail", "");
        if (!thumb.isEmpty() || "image".equals(type)) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            iv.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(12)));
            iv.setContentDescription("Pratinjau " + title);
            LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(195));
            ivLp.bottomMargin = dp(14);
            card.addView(iv, ivLp);
            loadThumbInto(iv, thumb.isEmpty() ? previewUrl : thumb);

            iv.setOnClickListener(v -> {
                if ("image".equals(type)) {
                    MediaPreviewDialog.showImage(this, imageExecutor, previewUrl, fn, title,
                            () -> startNativeDownload(dlUrl, fn, null));
                } else if ("audio".equals(type)) {
                    MediaPreviewDialog.showAudio(this, previewUrl, fn, title,
                            () -> startNativeDownload(dlUrl, fn, null));
                } else {
                    MediaPreviewDialog.showVideo(this, previewUrl, fn, title,
                            () -> startNativeDownload(dlUrl, fn, null));
                }
            });
        }

        // Tag row
        LinearLayout tags = new LinearLayout(this);
        tags.setOrientation(LinearLayout.HORIZONTAL);
        tags.addView(makeTag(data.optString("platform", "media"), false));
        String fmt = data.optString("format", "");
        if (!fmt.isEmpty()) tags.addView(makeTag(fmt.toUpperCase(Locale.US), true));
        String dur = data.optString("duration", "");
        if (!dur.isEmpty() && !"-".equals(dur)) tags.addView(makeTag(dur, false));
        card.addView(tags, wrapWrap());

        card.addView(makeResultTitle(title));
        card.addView(makeResultSub(data.optString("author", "")));

        // Primary Download + Preview row
        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams brLp = matchWrap();
        brLp.topMargin = dp(14);

        Button btnDl = makePrimaryButton("Unduh " + primary.optString("label", "Media"),
                v -> startNativeDownload(dlUrl, fn, null));
        btnRow.addView(btnDl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button btnPrev = makeSecondaryButton("image".equals(type) ? "Lihat" : "Putar", v -> {
            if ("image".equals(type)) {
                MediaPreviewDialog.showImage(this, imageExecutor, previewUrl, fn, title,
                        () -> startNativeDownload(dlUrl, fn, null));
            } else if ("audio".equals(type)) {
                MediaPreviewDialog.showAudio(this, previewUrl, fn, title,
                        () -> startNativeDownload(dlUrl, fn, null));
            } else {
                MediaPreviewDialog.showVideo(this, previewUrl, fn, title,
                        () -> startNativeDownload(dlUrl, fn, null));
            }
        });
        LinearLayout.LayoutParams pvLp = wrapWrap();
        pvLp.setMarginStart(dp(8));
        btnRow.addView(btnPrev, pvLp);
        card.addView(btnRow, brLp);

        // Alt qualities
        if (media != null && media.length() > 1) {
            for (int i = 1; i < media.length(); i++) {
                JSONObject alt = media.optJSONObject(i);
                if (alt == null) continue;
                String altUrl = alt.optString("proxyUrl", alt.optString("url"));
                String altFn = alt.optString("filename", fn);
                Button altBtn = makeSecondaryButton("Unduh " + alt.optString("label", alt.optString("quality", "Alt")),
                        v -> startNativeDownload(altUrl, altFn, null));
                LinearLayout.LayoutParams aLp = matchWrap();
                aLp.topMargin = dp(8);
                card.addView(altBtn, aLp);
            }
        }

        if (!"audio".equals(type) && audio != null) {
            String aUrl = audio.optString("proxyUrl", audio.optString("url"));
            String aFn = audio.optString("filename", "audio.mp3");
            Button aBtn = makeSecondaryButton("Unduh Audio (MP3)", v -> startNativeDownload(aUrl, aFn, null));
            LinearLayout.LayoutParams aLp = matchWrap();
            aLp.topMargin = dp(8);
            card.addView(aBtn, aLp);
        }

        // Utility row (Copy + Source / Playlist)
        LinearLayout utilRow = new LinearLayout(this);
        utilRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams uLp = matchWrap();
        uLp.topMargin = dp(8);

        Button copyBtn = makeSecondaryButton("Salin Link", v -> copyToClipboard(primary.optString("url")));
        utilRow.addView(copyBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (!data.optString("sourceUrl").isEmpty()) {
            Button srcBtn = makeSecondaryButton("Sumber Asli", v -> openExternalUrl(data.optString("sourceUrl")));
            LinearLayout.LayoutParams srcLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            srcLp.setMarginStart(dp(8));
            utilRow.addView(srcBtn, srcLp);
        }
        card.addView(utilRow, uLp);

        if (data.optBoolean("hasPlaylistAlso", false) && !data.optString("sourceUrl").isEmpty()) {
            Button plBtn = makeSecondaryButton("Muat sebagai Playlist", v -> {
                ytMode = "playlist";
                mediaInput.setText(data.optString("sourceUrl"));
                updateInputHints();
                submitDownload();
            });
            LinearLayout.LayoutParams plLp = matchWrap();
            plLp.topMargin = dp(8);
            card.addView(plBtn, plLp);
        }

        resultArea.addView(card, matchWrap());
    }

    private void renderGalleryResult(JSONObject data) {
        JSONArray items = data.optJSONArray("media");
        if (items == null) items = new JSONArray();
        LinearLayout card = makeSubCard();

        card.addView(makeTag(data.optString("platform", "gallery") + " · " + items.length() + " media", true));
        card.addView(makeResultTitle(data.optString("title", "Galeri")));
        card.addView(makeResultSub(data.optString("author", "")));

        final JSONArray finalItems = items;
        Button dlAll = makePrimaryButton("Unduh Semua (" + items.length() + ")", v -> {
            for (int i = 0; i < finalItems.length(); i++) {
                JSONObject it = finalItems.optJSONObject(i);
                if (it == null) continue;
                final String url = it.optString("proxyUrl", it.optString("url"));
                final String fn = it.optString("filename", "slide_" + (i + 1));
                mainHandler.postDelayed(() -> startNativeDownload(url, fn, null), i * 350L);
            }
            toast("Mengunduh " + finalItems.length() + " file...", "success");
        });
        LinearLayout.LayoutParams daLp = matchWrap();
        daLp.topMargin = dp(12);
        card.addView(dlAll, daLp);

        JSONObject audio = data.optJSONObject("audio");
        if (audio != null) {
            Button aBtn = makeSecondaryButton("Unduh Audio",
                    v -> startNativeDownload(audio.optString("proxyUrl", audio.optString("url")), audio.optString("filename", "audio.mp3"), null));
            LinearLayout.LayoutParams aLp = matchWrap();
            aLp.topMargin = dp(8);
            card.addView(aBtn, aLp);
        }

        // 2-col thumbnail grid
        for (int i = 0; i < items.length(); i += 2) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(10);
            row.addView(makeGalleryCell(items.optJSONObject(i), i), makeGridCellLp(true));
            if (i + 1 < items.length()) {
                row.addView(makeGalleryCell(items.optJSONObject(i + 1), i + 1), makeGridCellLp(false));
            } else {
                row.addView(new View(this), makeGridCellLp(false));
            }
            card.addView(row, rLp);
        }

        resultArea.addView(card, matchWrap());
    }

    private View makeGalleryCell(JSONObject item, int idx) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setPadding(dp(6), dp(6), dp(6), dp(8));
        cell.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
        if (item == null) return cell;

        String pUrl = item.optString("previewUrl", item.optString("url"));
        String dUrl = item.optString("proxyUrl", item.optString("url"));
        String fn = item.optString("filename", "slide_" + (idx + 1));
        String type = item.optString("type", "image");

        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(ShadowTheme.PANEL_ELEVATED);
        cell.addView(iv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(120)));
        if ("image".equals(type)) loadThumbInto(iv, pUrl);
        iv.setOnClickListener(v -> {
            if ("video".equals(type)) {
                MediaPreviewDialog.showVideo(this, pUrl, fn, item.optString("label", "Video"),
                        () -> startNativeDownload(dUrl, fn, null));
            } else {
                MediaPreviewDialog.showImage(this, imageExecutor, pUrl, fn, item.optString("label", "Slide"),
                        () -> startNativeDownload(dUrl, fn, null));
            }
        });

        Button dl = makeSecondaryButton("Unduh #" + (idx + 1), v -> startNativeDownload(dUrl, fn, null));
        LinearLayout.LayoutParams dlLp = matchWrap();
        dlLp.topMargin = dp(6);
        cell.addView(dl, dlLp);
        return cell;
    }

    private void renderSearchResult(JSONObject data) {
        JSONArray items = data.optJSONArray("items");
        if (items == null) items = new JSONArray();
        LinearLayout card = makeSubCard();
        card.addView(makeTag(data.optString("platform", "search"), false));
        card.addView(makeResultTitle("Hasil: \"" + data.optString("query") + "\""));
        card.addView(makeResultSub(items.length() + " hasil ditemukan — ketuk Unduh untuk memproses."));

        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(10), dp(10), dp(10), dp(10));
            row.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(8);

            String thumb = it.optString("thumbnail", "");
            if (!thumb.isEmpty()) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(dp(50), dp(50));
                ivLp.setMarginEnd(dp(10));
                row.addView(iv, ivLp);
                loadThumbInto(iv, thumb);
            }

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(it.optString("title", "Item"));
            tvTitle.setTextColor(ShadowTheme.TEXT);
            tvTitle.setTextSize(13f);
            tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
            tvTitle.setMaxLines(2);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(tvTitle);
            TextView tvSub = new TextView(this);
            tvSub.setText(it.optString("author", "") + (it.optString("duration").isEmpty() ? "" : " · " + it.optString("duration")));
            tvSub.setTextColor(ShadowTheme.MUTED);
            tvSub.setTextSize(11.5f);
            meta.addView(tvSub);
            row.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String targetUrl = it.optString("url");
            String plat = data.optString("platform", "auto");
            Button btn = makePrimaryButton("Unduh", v -> {
                applyViewImmediately(plat);
                mediaInput.setText(targetUrl);
                if ("spotify".equals(plat)) spMode = "auto";
                updateInputHints();
                submitDownload();
            });
            LinearLayout.LayoutParams bLp = wrapWrap();
            bLp.setMarginStart(dp(8));
            row.addView(btn, bLp);

            card.addView(row, rLp);
        }
        resultArea.addView(card, matchWrap());
    }

    private void renderPlaylistResult(JSONObject data) {
        JSONArray items = data.optJSONArray("items");
        if (items == null) items = new JSONArray();
        boolean isYt = "youtube".equals(data.optString("platform")) || "ytmusic".equals(data.optString("platform"));
        boolean isMusic = data.optBoolean("isMusic", false);

        LinearLayout card = makeSubCard();
        card.addView(makeTag(data.optString("platform") + " · Playlist · " + items.length() + " item", true));
        card.addView(makeResultTitle(data.optString("title", "Playlist")));
        card.addView(makeResultSub(data.optString("author", "")));

        if (data.optBoolean("hasVideoAlso", false) && !data.optString("sourceUrl").isEmpty()) {
            Button oneBtn = makeSecondaryButton("Unduh 1 Video Saja", v -> {
                ytMode = "single";
                mediaInput.setText(data.optString("sourceUrl"));
                updateInputHints();
                submitDownload();
            });
            LinearLayout.LayoutParams obLp = matchWrap();
            obLp.topMargin = dp(10);
            card.addView(oneBtn, obLp);
        }

        List<CheckBox> checks = new ArrayList<>();
        TextView progText = new TextView(this);
        progText.setTextColor(ShadowTheme.MUTED);
        progText.setTextSize(12f);
        ProgressBar progBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progBar.setMax(100);
        LinearLayout progBox = new LinearLayout(this);
        progBox.setOrientation(LinearLayout.VERTICAL);
        progBox.setVisibility(View.GONE);
        progBox.addView(progText);
        progBox.addView(progBar, matchWrap());

        if (isYt) {
            CheckBox selectAll = new CheckBox(this);
            selectAll.setText("Pilih semua (" + items.length() + ")");
            selectAll.setTextColor(ShadowTheme.TEXT);
            selectAll.setChecked(true);
            selectAll.setOnCheckedChangeListener((bv, checked) -> {
                for (CheckBox c : checks) c.setChecked(checked);
            });
            LinearLayout.LayoutParams saLp = matchWrap();
            saLp.topMargin = dp(12);
            card.addView(selectAll, saLp);

            LinearLayout batchRow = new LinearLayout(this);
            batchRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams brLp = matchWrap();
            brLp.topMargin = dp(8);
            final JSONArray fItems = items;
            if (!isMusic) {
                Button bMp4 = makePrimaryButton("Batch MP4", v -> runPlaylistBatch(fItems, checks, "mp4", progBox, progText, progBar));
                batchRow.addView(bMp4, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            }
            Button bMp3 = makeSecondaryButton("Batch MP3", v -> runPlaylistBatch(fItems, checks, "mp3", progBox, progText, progBar));
            LinearLayout.LayoutParams bmLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (!isMusic) bmLp.setMarginStart(dp(8));
            batchRow.addView(bMp3, bmLp);
            card.addView(batchRow, brLp);

            LinearLayout.LayoutParams pbLp = matchWrap();
            pbLp.topMargin = dp(8);
            card.addView(progBox, pbLp);
        }

        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(10), dp(8), dp(10));
            row.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.topMargin = dp(8);

            if (isYt) {
                CheckBox cb = new CheckBox(this);
                cb.setChecked(true);
                checks.add(cb);
                row.addView(cb);
            }

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(it.optInt("index", i + 1) + ". " + it.optString("title", "Item"));
            tvTitle.setTextColor(ShadowTheme.TEXT);
            tvTitle.setTextSize(12.5f);
            tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
            tvTitle.setMaxLines(2);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(tvTitle);
            TextView tvSub = new TextView(this);
            tvSub.setText(it.optString("author", "") + " · " + it.optString("duration", "-"));
            tvSub.setTextColor(ShadowTheme.MUTED);
            tvSub.setTextSize(11f);
            meta.addView(tvSub);
            row.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String url = it.optString("url");
            if (isYt) {
                Button oneMp3 = makeSecondaryButton("MP3", v -> fetchAndDownloadYtItem(url, "mp3", (Button) v));
                LinearLayout.LayoutParams bLp = wrapWrap();
                bLp.setMarginStart(dp(6));
                row.addView(oneMp3, bLp);
                if (!isMusic) {
                    Button oneMp4 = makePrimaryButton("MP4", v -> fetchAndDownloadYtItem(url, "mp4", (Button) v));
                    LinearLayout.LayoutParams b2Lp = wrapWrap();
                    b2Lp.setMarginStart(dp(6));
                    row.addView(oneMp4, b2Lp);
                }
            } else {
                Button scBtn = makePrimaryButton("MP3", v -> {
                    applyViewImmediately("soundcloud");
                    mediaInput.setText(url);
                    submitDownload();
                });
                row.addView(scBtn, wrapWrap());
            }
            card.addView(row, rLp);
        }

        resultArea.addView(card, matchWrap());
    }

    private void fetchAndDownloadYtItem(String url, String format, Button btn) {
        CharSequence orig = btn.getText();
        btn.setEnabled(false);
        btn.setText("...");
        apiExecutor.execute(() -> {
            try {
                JSONObject body = new JSONObject().put("url", url).put("format", format);
                ShadowApi.ApiResponse res = ShadowApi.handleRequest("POST", "/api/youtube/item", body.toString());
                JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                mainHandler.post(() -> {
                    btn.setEnabled(true);
                    btn.setText(orig);
                    if (res.status >= 400 || !json.optBoolean("ok", false)) {
                        toast(json.optString("error", "Gagal mengambil item"), "error");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    JSONArray media = data != null ? data.optJSONArray("media") : null;
                    JSONObject m = (media != null && media.length() > 0) ? media.optJSONObject(0) : null;
                    if (m != null) {
                        startNativeDownload(m.optString("proxyUrl", m.optString("url")), m.optString("filename", "video." + format), null);
                        toast("Mengunduh: " + data.optString("title"), "success");
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    btn.setEnabled(true);
                    btn.setText(orig);
                    toast(e.getMessage(), "error");
                });
            }
        });
    }

    private void runPlaylistBatch(JSONArray items, List<CheckBox> checks, String fmt,
                                  LinearLayout progBox, TextView progText, ProgressBar progBar) {
        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < checks.size() && i < items.length(); i++) {
            if (checks.get(i).isChecked()) selected.add(i);
        }
        if (selected.isEmpty()) {
            toast("Pilih minimal 1 item terlebih dahulu", "error");
            return;
        }
        progBox.setVisibility(View.VISIBLE);
        progBar.setProgress(0);

        apiExecutor.execute(() -> {
            int ok = 0;
            for (int k = 0; k < selected.size(); k++) {
                JSONObject it = items.optJSONObject(selected.get(k));
                if (it == null) continue;
                final int step = k + 1;
                final String t = it.optString("title", "Item");
                mainHandler.post(() -> {
                    progText.setText("Memproses " + step + "/" + selected.size() + ": " + t);
                    progBar.setProgress(Math.round(((step - 1) * 100f) / selected.size()));
                });
                try {
                    JSONObject body = new JSONObject().put("url", it.optString("url")).put("format", fmt);
                    ShadowApi.ApiResponse res = ShadowApi.handleRequest("POST", "/api/youtube/item", body.toString());
                    JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                    JSONObject m = json.optJSONObject("data") != null && json.optJSONObject("data").optJSONArray("media") != null
                            ? json.optJSONObject("data").optJSONArray("media").optJSONObject(0) : null;
                    if (res.status < 400 && json.optBoolean("ok", false) && m != null) {
                        String dl = m.optString("proxyUrl", m.optString("url"));
                        String fn = m.optString("filename", "video." + fmt);
                        mainHandler.post(() -> startNativeDownload(dl, fn, null));
                        ok++;
                    }
                } catch (Exception ignored) {
                }
            }
            final int finalOk = ok;
            mainHandler.post(() -> {
                progBar.setProgress(100);
                progText.setText("Selesai: " + finalOk + "/" + selected.size() + " item berhasil dipicu unduhannya.");
                toast("Batch selesai: " + finalOk + "/" + selected.size(), finalOk > 0 ? "success" : "error");
            });
        });
    }

    private void renderFileResult(JSONObject data) {
        JSONObject f = data.optJSONObject("file");
        if (f == null) f = new JSONObject();
        LinearLayout card = makeSubCard();
        card.addView(makeTag(data.optString("platform", "file") + " · " + f.optString("size", "-"), true));
        card.addView(makeResultTitle(f.optString("name", data.optString("title", "File"))));
        card.addView(makeResultSub("Tipe: " + f.optString("type", "-") + " · Upload: " + f.optString("uploaded", "-")));

        String direct = f.optString("directUrl", "");
        String proxy = f.optString("proxyUrl", direct);
        String name = f.optString("name", "download");

        Button dlBtn = makePrimaryButton("Unduh File", v -> startNativeDownload(proxy, name, null));
        LinearLayout.LayoutParams dlLp = matchWrap();
        dlLp.topMargin = dp(12);
        card.addView(dlBtn, dlLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rLp = matchWrap();
        rLp.topMargin = dp(8);
        Button directBtn = makeSecondaryButton("Link Langsung", v -> openExternalUrl(direct));
        Button copyBtn = makeSecondaryButton("Salin Link", v -> copyToClipboard(direct));
        row.addView(directBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.setMarginStart(dp(8));
        row.addView(copyBtn, cLp);
        card.addView(row, rLp);

        resultArea.addView(card, matchWrap());
    }

    // AM Premium API Flow
    private void checkAmpremSession() {
        apiExecutor.execute(() -> {
            ShadowApi.ApiResponse res = ShadowApi.handleRequest(
                    "GET", "/api/amprem/status?sessionId=" + Uri.encode(sessionId), null);
            try {
                JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                JSONObject session = json.optJSONObject("session");
                if (json.optBoolean("ok") && json.optBoolean("active") && session != null) {
                    mainHandler.post(() -> {
                        ampremEmail.setText(session.optString("email"));
                        ampremEmailConfirm.setText(session.optString("email"));
                        if ("guided".equals(ampremMode)) setAmpremStep(2);
                        startAmpremTimer(session.optLong("expiresAt"));
                    });
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void submitAmpremLink() {
        String email = ampremEmail.getText().toString().trim();
        if (email.isEmpty()) {
            setAmpremFeedback("Masukkan email terlebih dahulu.", "error");
            return;
        }
        hideKeyboard();
        btnAmpremSend.setEnabled(false);
        btnAmpremSend.setText("Mengirim...");
        ampremSendSpinner.setVisibility(View.VISIBLE);
        setAmpremFeedback(null, "info");

        apiExecutor.execute(() -> {
            try {
                JSONObject req = new JSONObject().put("email", email).put("sessionId", sessionId);
                ShadowApi.ApiResponse res = ShadowApi.handleRequest("POST", "/api/amprem/link", req.toString());
                JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                mainHandler.post(() -> {
                    btnAmpremSend.setEnabled(true);
                    btnAmpremSend.setText("Kirim Magic Link");
                    ampremSendSpinner.setVisibility(View.GONE);
                    if (res.status >= 400 || !json.optBoolean("ok")) {
                        setAmpremFeedback(json.optString("error", "Gagal mengirim magic link."), "error");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    if (data != null && "premium".equals(data.optString("status"))) {
                        stopAmpremTimer();
                        setAmpremStep(3);
                        setAmpremFeedback(data.optString("message", "Akun ini sudah PREMIUM!"), "success");
                        toast("Akun sudah premium!", "success");
                        return;
                    }
                    if (data != null) {
                        ampremEmailConfirm.setText(data.optString("email", email));
                        setAmpremStep(2);
                        startAmpremTimer(data.optLong("expiresAt"));
                        setAmpremFeedback(data.optString("message"), "info");
                        toast("Magic link terkirim!", "success");
                    }
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    btnAmpremSend.setEnabled(true);
                    btnAmpremSend.setText("Kirim Magic Link");
                    ampremSendSpinner.setVisibility(View.GONE);
                    setAmpremFeedback(e.getMessage(), "error");
                });
            }
        });
    }

    private void submitAmpremClaim() {
        String email = ampremEmailConfirm.getText().toString().trim();
        if (email.isEmpty()) email = ampremEmail.getText().toString().trim();
        String link = ampremLink.getText().toString().trim();
        hideKeyboard();

        btnAmpremClaim.setEnabled(false);
        btnAmpremClaim.setText("Memverifikasi...");
        ampremClaimSpinner.setVisibility(View.VISIBLE);
        setAmpremFeedback(null, "info");

        final String finalEmail = email;
        apiExecutor.execute(() -> {
            try {
                JSONObject req = new JSONObject().put("email", finalEmail).put("link", link).put("sessionId", sessionId);
                ShadowApi.ApiResponse res = ShadowApi.handleRequest("POST", "/api/amprem/claim", req.toString());
                JSONObject json = new JSONObject(res.body != null ? res.body : "{}");
                mainHandler.post(() -> {
                    btnAmpremClaim.setEnabled(true);
                    btnAmpremClaim.setText("Verifikasi & Klaim Premium");
                    ampremClaimSpinner.setVisibility(View.GONE);
                    if (res.status >= 400 || !json.optBoolean("ok")) {
                        setAmpremFeedback(json.optString("error", "Klaim premium gagal."), "error");
                        return;
                    }
                    JSONObject data = json.optJSONObject("data");
                    stopAmpremTimer();
                    setAmpremStep(3);
                    ampremLink.setText("");
                    setAmpremFeedback("Berhasil! " + (data != null ? data.optString("message") : ""), "success");
                    toast("Premium berhasil diaktifkan!", "success");
                });
            } catch (Exception e) {
                mainHandler.post(() -> {
                    btnAmpremClaim.setEnabled(true);
                    btnAmpremClaim.setText("Verifikasi & Klaim Premium");
                    ampremClaimSpinner.setVisibility(View.GONE);
                    setAmpremFeedback(e.getMessage(), "error");
                });
            }
        });
    }

    private void cancelAmpremSession() {
        apiExecutor.execute(() -> {
            try {
                JSONObject req = new JSONObject().put("sessionId", sessionId);
                ShadowApi.handleRequest("POST", "/api/amprem/cancel", req.toString());
            } catch (Exception ignored) {
            }
        });
        stopAmpremTimer();
        ampremLink.setText("");
        setAmpremStep(1);
        setAmpremFeedback("Sesi dibatalkan. Kamu dapat mengirim magic link baru.", "info");
    }

    private void setAmpremStep(int step) {
        currentAmpremStep = step;
        if ("quick".equals(ampremMode)) {
            ampremStepper.setVisibility(View.GONE);
            ampremFormLink.setVisibility(View.GONE);
            ampremFormClaim.setVisibility(View.VISIBLE);
            return;
        }
        ampremStepper.setVisibility(View.VISIBLE);
        boolean s1Done = step >= 2;
        boolean s2Done = step >= 3;
        styleStep(step1Circle, step1Label, step == 1, s1Done);
        styleStep(step2Circle, step2Label, step == 2, s2Done);
        ampremFormLink.setVisibility(step == 1 ? View.VISIBLE : View.GONE);
        ampremFormClaim.setVisibility(step >= 2 ? View.VISIBLE : View.GONE);
    }

    private void styleStep(TextView circle, TextView label, boolean active, boolean done) {
        if (done) {
            circle.setBackground(ShadowTheme.circle(ShadowTheme.GREEN, 0, 0));
            circle.setTextColor(ShadowTheme.LOADER_BG);
            label.setTextColor(ShadowTheme.GREEN);
        } else if (active) {
            circle.setBackground(ShadowTheme.circle(ShadowTheme.RED, 0, 0));
            circle.setTextColor(Color.WHITE);
            label.setTextColor(ShadowTheme.TEXT);
        } else {
            circle.setBackground(ShadowTheme.circle(ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1)));
            circle.setTextColor(ShadowTheme.MUTED);
            label.setTextColor(ShadowTheme.MUTED);
        }
    }

    private void startAmpremTimer(long expiresAt) {
        stopAmpremTimer();
        ampremExpiresAt = expiresAt;
        ampremTimerBox.setVisibility(View.VISIBLE);
        mainHandler.post(ampremTick);
    }

    private void stopAmpremTimer() {
        mainHandler.removeCallbacks(ampremTick);
        ampremExpiresAt = 0L;
        if (ampremTimerBox != null) ampremTimerBox.setVisibility(View.GONE);
    }

    // History Storage
    private JSONArray loadHistory() {
        try {
            return new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void pushHistory(String platform, String title, String url, String kind) {
        if (url == null || url.trim().isEmpty()) return;
        try {
            JSONArray old = loadHistory();
            JSONArray next = new JSONArray();
            next.put(new JSONObject()
                    .put("platform", platform)
                    .put("title", title != null && !title.isEmpty() ? title : url)
                    .put("url", url)
                    .put("kind", kind)
                    .put("at", System.currentTimeMillis()));
            for (int i = 0; i < old.length() && next.length() < 40; i++) {
                JSONObject it = old.optJSONObject(i);
                if (it != null && (!url.equals(it.optString("url")) || !platform.equals(it.optString("platform")))) {
                    next.put(it);
                }
            }
            prefs.edit().putString(KEY_HISTORY, next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void renderHistory() {
        historyList.removeAllViews();
        JSONArray list = loadHistory();
        if (list.length() == 0) {
            LinearLayout empty = makeSubCard();
            TextView tv = new TextView(this);
            tv.setText("Belum ada riwayat unduhan. Proses tautan pertamamu dari menu Auto-Detect atau salah satu platform.");
            tv.setTextColor(ShadowTheme.MUTED);
            tv.setTextSize(13.5f);
            tv.setGravity(Gravity.CENTER);
            empty.addView(tv);
            historyList.addView(empty, matchWrap());
            return;
        }
        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault());
        for (int i = 0; i < list.length(); i++) {
            JSONObject it = list.optJSONObject(i);
            if (it == null) continue;
            ToolCatalog.Tool tool = ToolCatalog.get(it.optString("platform", "auto"));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(12), dp(12), dp(12));
            row.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(12)));

            ShadowIconView ico = new ShadowIconView(this, tool.icon, ShadowTheme.RED2);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(dp(18), dp(18));
            iLp.setMarginEnd(dp(10));
            row.addView(ico, iLp);

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = new TextView(this);
            tvTitle.setText(it.optString("title", it.optString("url")));
            tvTitle.setTextColor(ShadowTheme.TEXT);
            tvTitle.setTextSize(13f);
            tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
            tvTitle.setMaxLines(1);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(tvTitle);
            TextView tvSub = new TextView(this);
            tvSub.setText(tool.shortName + " · " + it.optString("kind", "single") + " · " + sdf.format(new Date(it.optLong("at"))));
            tvSub.setTextColor(ShadowTheme.MUTED);
            tvSub.setTextSize(11.5f);
            meta.addView(tvSub);
            row.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            String plat = it.optString("platform", "auto");
            String url = it.optString("url");
            Button openBtn = makeSecondaryButton("Buka", v -> {
                applyViewImmediately(plat);
                mediaInput.setText(url);
                updateInputHints();
                submitDownload();
            });
            LinearLayout.LayoutParams obLp = wrapWrap();
            obLp.setMarginStart(dp(8));
            row.addView(openBtn, obLp);

            LinearLayout.LayoutParams rLp = matchWrap();
            rLp.bottomMargin = dp(8);
            historyList.addView(row, rLp);
        }
    }

    // Native Downloads / Storage Manager / Clipboard / External Links
    private void startNativeDownload(String rawUrl, String fallbackFilename, String mimeType) {
        String platform = activeView;
        if ("auto".equals(platform) || "storage".equals(platform) || "history".equals(platform)) {
            platform = "media";
        }
        String srcUrl = (mediaInput != null && mediaInput.getText() != null)
                ? mediaInput.getText().toString().trim() : "";
        StorageManagerHelper.EnqueueResult res = StorageManagerHelper.enqueueDownload(
                this, rawUrl, fallbackFilename, mimeType, platform, fallbackFilename, srcUrl
        );
        if (res.ok) {
            toast("Mengunduh ke Downloads: " + res.fileName, "success");
        } else {
            toast("Gagal mengunduh: " + (res.error != null ? res.error : "Tautan tidak valid."), "error");
        }
    }

    private void renderStorageManager() {
        if (storageList == null) return;
        storageList.removeAllViews();

        JSONArray all = StorageManagerHelper.refreshItems(this);
        long totalBytes = 0L;
        int filteredCount = 0;

        List<JSONObject> filtered = new ArrayList<>();
        for (int i = 0; i < all.length(); i++) {
            JSONObject it = all.optJSONObject(i);
            if (it == null) continue;
            totalBytes += Math.max(0L, it.optLong("sizeBytes", 0L));
            String mt = it.optString("mediaType", "file");
            if ("all".equals(storageFilter) || storageFilter.equals(mt)) {
                filtered.add(it);
                filteredCount++;
            }
        }

        if (storageSummaryText != null) {
            if (all.length() == 0) {
                storageSummaryText.setText("Belum ada media yang diunduh lewat Shadow Tools.");
            } else {
                storageSummaryText.setText(all.length() + " item tersimpan · Total "
                        + StorageManagerHelper.formatSize(totalBytes)
                        + (!"all".equals(storageFilter) ? " (" + filteredCount + " ditampilkan)" : ""));
            }
        }

        if (filtered.isEmpty()) {
            LinearLayout empty = makeSubCard();
            TextView tv = new TextView(this);
            tv.setText(all.length() == 0
                    ? "Belum ada file di Storage Manager. Semua video dan foto yang diunduh lewat Shadow Tools (termasuk ikon mengambang TikTok) otomatis muncul di sini."
                    : "Tidak ada media untuk filter ini.");
            tv.setTextColor(ShadowTheme.MUTED);
            tv.setTextSize(13f);
            tv.setGravity(Gravity.CENTER);
            empty.addView(tv);
            storageList.addView(empty, matchWrap());
            return;
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM HH:mm", Locale.getDefault());
        for (JSONObject it : filtered) {
            final String itemId = it.optString("id");
            final String fileName = it.optString("fileName", "media");
            final String title = it.optString("title", fileName);
            final String platform = it.optString("platform", "media");
            final String mediaType = it.optString("mediaType", "file");
            final String status = it.optString("status", "completed");
            final long sizeBytes = it.optLong("sizeBytes", 0L);
            final long createdAt = it.optLong("createdAt", 0L);

            ToolCatalog.Tool tool = ToolCatalog.get(platform);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(13)));

            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(Gravity.CENTER_VERTICAL);

            // Thumbnail box (or vector icon fallback)
            FrameLayout thumbBox = new FrameLayout(this);
            thumbBox.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
            String iconName = "video".equals(mediaType) ? "video"
                    : "image".equals(mediaType) ? "image"
                    : "audio".equals(mediaType) ? "music"
                    : tool.icon;
            ShadowIconView ico = new ShadowIconView(this, iconName, ShadowTheme.RED2);
            thumbBox.addView(ico, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
            if ("image".equals(mediaType)) {
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumbBox.addView(iv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                loadLocalThumbInto(iv, ico, it);
            }
            LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(dp(50), dp(50));
            tbLp.setMarginEnd(dp(12));
            top.addView(thumbBox, tbLp);

            LinearLayout meta = new LinearLayout(this);
            meta.setOrientation(LinearLayout.VERTICAL);

            TextView tvTitle = new TextView(this);
            tvTitle.setText(title);
            tvTitle.setTextColor(ShadowTheme.TEXT);
            tvTitle.setTextSize(13.5f);
            tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
            tvTitle.setMaxLines(1);
            tvTitle.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(tvTitle);

            String statusLabel = "downloading".equals(status) ? "Mengunduh..."
                    : "failed".equals(status) ? "Gagal"
                    : "missing".equals(status) ? "File hilang"
                    : "Selesai";
            String typeLabel = "video".equals(mediaType) ? "Video"
                    : "image".equals(mediaType) ? "Foto"
                    : "audio".equals(mediaType) ? "Audio"
                    : "File";
            TextView tvSub = new TextView(this);
            tvSub.setText(tool.shortName + " · " + typeLabel + " · " + StorageManagerHelper.formatSize(sizeBytes));
            tvSub.setTextColor(ShadowTheme.MUTED);
            tvSub.setTextSize(11.5f);
            tvSub.setMaxLines(1);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            meta.addView(tvSub);

            TextView tvStatus = new TextView(this);
            tvStatus.setText(statusLabel + " · " + sdf.format(new Date(createdAt)));
            int statusColor = "failed".equals(status) || "missing".equals(status) ? ShadowTheme.RED2
                    : "downloading".equals(status) ? ShadowTheme.GOLD
                    : ShadowTheme.GREEN;
            tvStatus.setTextColor(statusColor);
            tvStatus.setTextSize(11f);
            meta.addView(tvStatus);

            top.addView(meta, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(top, matchWrap());

            // Action row: Buka / Hapus
            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams brLp = matchWrap();
            brLp.topMargin = dp(10);

            Button openBtn = makeSecondaryButton("Buka", v -> openStorageItem(it));
            btnRow.addView(openBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button delBtn = new Button(this);
            delBtn.setText("Hapus");
            delBtn.setAllCaps(false);
            delBtn.setTextColor(ShadowTheme.RED2);
            delBtn.setTextSize(12.5f);
            delBtn.setTypeface(ShadowTheme.SANS_BOLD);
            delBtn.setMinimumHeight(dp(40));
            delBtn.setBackground(ShadowTheme.rippleSurface(
                    ShadowTheme.ERR_SOFT, ShadowTheme.ERR_BORDER, dp(1), dp(10), 0x33FF6277));
            delBtn.setOnClickListener(v -> showDeleteStorageDialog(it));
            ShadowTheme.applyFx(delBtn, fxOverlay, ShadowTheme.RED2, 10f, null, null);
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            dLp.setMarginStart(dp(8));
            btnRow.addView(delBtn, dLp);

            card.addView(btnRow, brLp);

            LinearLayout.LayoutParams cLp = matchWrap();
            cLp.bottomMargin = dp(10);
            storageList.addView(card, cLp);
        }
    }

    private void loadLocalThumbInto(ImageView iv, View fallbackIcon, JSONObject item) {
        final Uri uri = StorageManagerHelper.resolveOpenUri(this, item);
        if (uri == null) return;
        imageExecutor.execute(() -> {
            try {
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = 4;
                Bitmap bmp;
                try (InputStream is = getContentResolver().openInputStream(uri)) {
                    bmp = BitmapFactory.decodeStream(is, null, opts);
                }
                if (bmp != null) {
                    mainHandler.post(() -> {
                        iv.setImageBitmap(bmp);
                        fallbackIcon.setVisibility(View.GONE);
                    });
                }
            } catch (Exception ignored) {
            }
        });
    }

    private void openStorageItem(JSONObject item) {
        Uri uri = StorageManagerHelper.resolveOpenUri(this, item);
        if (uri == null) {
            toast("File tidak ditemukan di penyimpanan perangkat.", "error");
            return;
        }
        String mime = item.optString("mimeType", "");
        if (mime.isEmpty()) {
            String mt = item.optString("mediaType", "file");
            mime = "video".equals(mt) ? "video/*"
                    : "image".equals(mt) ? "image/*"
                    : "audio".equals(mt) ? "audio/*"
                    : "*/*";
        }
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, "Buka dengan"));
        } catch (Exception e) {
            toast("Tidak ada aplikasi untuk membuka file ini.", "error");
        }
    }

    private void showDeleteStorageDialog(JSONObject item) {
        final String itemId = item.optString("id");
        final String title = item.optString("title", item.optString("fileName", "media"));
        final String[] options = {
                "Hapus termasuk media",
                "Hapus history saja"
        };
        new AlertDialog.Builder(this)
                .setTitle("Hapus \"" + title + "\"?")
                .setItems(options, (dialog, which) -> {
                    boolean deleteMedia = (which == 0);
                    StorageManagerHelper.DeleteResult res =
                            StorageManagerHelper.deleteItem(this, itemId, deleteMedia);
                    renderStorageManager();
                    if (deleteMedia) {
                        toast(res.mediaDeleted
                                ? "Media dan history berhasil dihapus"
                                : "History dihapus (file media sudah tidak ada atau tidak dapat diakses)",
                                res.mediaDeleted ? "success" : "info");
                    } else {
                        toast("History dihapus, file media tetap tersimpan", "success");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showDeleteAllStorageDialog() {
        JSONArray items = StorageManagerHelper.loadItems(this);
        if (items.length() == 0) {
            toast("Storage Manager sudah kosong", "info");
            return;
        }
        final String[] options = {
                "Hapus termasuk media",
                "Hapus history saja"
        };
        new AlertDialog.Builder(this)
                .setTitle("Hapus semua (" + items.length() + " item)?")
                .setItems(options, (dialog, which) -> {
                    boolean deleteMedia = (which == 0);
                    int deletedCount = StorageManagerHelper.deleteAll(this, deleteMedia);
                    renderStorageManager();
                    if (deleteMedia) {
                        toast("Semua history dihapus (" + deletedCount + " file media dihapus)", "success");
                    } else {
                        toast("Semua history dibersihkan, file media tetap tersimpan", "success");
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void openExternalUrl(String url) {
        if (!ProxyTarget.isAllowedHttpUrl(url)) {
            toast("Tautan tidak diizinkan.", "error");
            return;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            toast("Tidak ada aplikasi untuk membuka tautan.", "error");
        }
    }

    private void copyToClipboard(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("ShadowTools", text));
            toast("Tautan disalin ke clipboard", "success");
        }
    }

    private void pasteFromClipboard(EditText target) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
            CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if (txt != null && txt.length() > 0) {
                target.setText(txt.toString().trim());
                target.setSelection(target.getText().length());
                toast("Tautan ditempel", "success");
                return;
            }
        }
        toast("Clipboard kosong", "error");
    }

    private void loadThumbInto(ImageView iv, String rawUrl) {
        ProxyTarget pt = ProxyTarget.resolve(rawUrl, null);
        if (!ProxyTarget.isAllowedHttpUrl(pt.url)) return;
        imageExecutor.execute(() -> {
            Bitmap bmp = MediaPreviewDialog.loadBitmap(pt.url, pt.referer);
            if (bmp != null) {
                mainHandler.post(() -> iv.setImageBitmap(bmp));
            }
        });
    }

    // Small UI Builders
    private LinearLayout makeEyebrow(String text, boolean animateDot) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(13), dp(7), dp(13), dp(7));
        pill.setBackground(ShadowTheme.pill(ShadowTheme.SIDEBAR_BG, ShadowTheme.LINE_SOFT, dp(1)));

        View dot = new View(this);
        dot.setBackground(ShadowTheme.circle(ShadowTheme.RED, 0, 0));
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(dp(7), dp(7));
        dLp.setMarginEnd(dp(8));
        pill.addView(dot, dLp);

        if (animateDot && !ShadowTheme.isReducedMotion(this)) {
            eyebrowPulseAnim = ValueAnimator.ofFloat(0.5f, 1.0f);
            eyebrowPulseAnim.setDuration(1000L);
            eyebrowPulseAnim.setRepeatMode(ValueAnimator.REVERSE);
            eyebrowPulseAnim.setRepeatCount(ValueAnimator.INFINITE);
            eyebrowPulseAnim.addUpdateListener(a -> dot.setAlpha((float) a.getAnimatedValue()));
            eyebrowPulseAnim.start();
        }

        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ShadowTheme.TEXT_SOFT);
        tv.setTextSize(10f);
        tv.setLetterSpacing(0.14f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        pill.addView(tv);
        return pill;
    }

    private LinearLayout makeSubCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(20), dp(18), dp(20));
        card.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_SUB, ShadowTheme.LINE, dp(1), dp(14)));
        return card;
    }

    private LinearLayout makeLoadingCard(String msg) {
        LinearLayout card = makeSubCard();
        card.setGravity(Gravity.CENTER);
        ProgressBar pb = new ProgressBar(this);
        card.addView(pb, new LinearLayout.LayoutParams(dp(32), dp(32)));
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextColor(ShadowTheme.MUTED);
        tv.setTextSize(13f);
        LinearLayout.LayoutParams tLp = wrapWrap();
        tLp.topMargin = dp(10);
        card.addView(tv, tLp);
        return card;
    }

    private Button makeBackButton() {
        Button b = new Button(this);
        b.setText("← Kembali ke Beranda");
        b.setAllCaps(false);
        b.setTextColor(ShadowTheme.TEXT);
        b.setTextSize(13f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setMinimumHeight(dp(44));
        b.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(11), 0x33FF6277));
        b.setOnClickListener(v -> navigateTo("home"));
        ShadowTheme.applyPressFeedback(b, fxOverlay, false);
        return b;
    }

    private Button makePrimaryButton(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(Color.WHITE);
        b.setTextSize(13.5f);
        b.setTypeface(ShadowTheme.SANS_BOLD);
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackground(ShadowTheme.primaryButtonDrawable(this));
        b.setOnClickListener(listener);
        ShadowTheme.applyPressFeedback(b, fxOverlay, false);
        return b;
    }

    private Button makeSecondaryButton(String text, View.OnClickListener listener) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(ShadowTheme.TEXT);
        b.setTextSize(13f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setMinimumHeight(dp(44));
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(11), 0x33FF6277));
        b.setOnClickListener(listener);
        ShadowTheme.applyPressFeedback(b, fxOverlay, false);
        return b;
    }

    private TextView makeTag(String text, boolean isTeal) {
        TextView tv = new TextView(this);
        tv.setText(text.toUpperCase(Locale.US));
        tv.setTextColor(isTeal ? ShadowTheme.GREEN : ShadowTheme.RED2);
        tv.setTextSize(10f);
        tv.setLetterSpacing(0.08f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        tv.setPadding(dp(8), dp(4), dp(8), dp(4));
        tv.setBackground(ShadowTheme.pill(
                isTeal ? ShadowTheme.GREEN_SOFT : ShadowTheme.RED_SOFT,
                isTeal ? ShadowTheme.GREEN_BORDER : ShadowTheme.RED_BORDER, dp(1)));
        LinearLayout.LayoutParams lp = wrapWrap();
        lp.setMarginEnd(dp(6));
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeResultTitle(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ShadowTheme.TEXT);
        tv.setTextSize(17f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(10);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeResultSub(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ShadowTheme.MUTED);
        tv.setTextSize(12.5f);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private TextView makeFieldLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(ShadowTheme.TEXT_SOFT);
        tv.setTextSize(12.5f);
        tv.setTypeface(ShadowTheme.SANS_MEDIUM);
        LinearLayout.LayoutParams lp = matchWrap();
        lp.bottomMargin = dp(6);
        tv.setLayoutParams(lp);
        return tv;
    }

    private EditText makeInputField(String hint, int inputType, int lines) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(ShadowTheme.FOOTER_TEXT);
        et.setTextColor(ShadowTheme.TEXT);
        et.setTextSize(14f);
        et.setInputType(inputType);
        et.setMinLines(lines);
        et.setGravity(lines > 1 ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        et.setPadding(dp(12), dp(10), dp(12), dp(10));
        et.setMinimumHeight(dp(46));
        et.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
        return et;
    }

    private LinearLayout makeOptRow(String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(ShadowTheme.SUB_BRAND);
        tv.setTextSize(10f);
        tv.setLetterSpacing(0.12f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(92), ViewGroup.LayoutParams.WRAP_CONTENT);
        row.addView(tv, lp);
        return row;
    }

    private LinearLayout makeSegGroup() {
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(ShadowTheme.roundRect(ShadowTheme.LOADER_BG, ShadowTheme.LINE, dp(1), dp(10)));
        return seg;
    }

    private Button makeSegButton(String text, boolean active) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12f);
        b.setTypeface(ShadowTheme.SANS_MEDIUM);
        b.setPadding(dp(12), dp(6), dp(12), dp(6));
        b.setMinimumHeight(dp(36));
        b.setMinWidth(0);
        styleSegButton(b, active);
        ShadowTheme.applyFx(b, fxOverlay, ShadowTheme.RED2, 8f, null, null);
        return b;
    }

    private void styleSegButton(Button b, boolean active) {
        b.setTextColor(active ? Color.WHITE : ShadowTheme.MUTED);
        b.setBackground(active
                ? ShadowTheme.roundRect(ShadowTheme.RED_SOFT, ShadowTheme.RED_BORDER, dp(1), dp(8))
                : null);
    }

    private TextView makeStepCircle(String num) {
        TextView tv = new TextView(this);
        tv.setText(num);
        tv.setTextSize(12f);
        tv.setTypeface(ShadowTheme.SANS_BOLD);
        tv.setGravity(Gravity.CENTER);
        return tv;
    }

    private TextView makeStepLabel(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(11.5f);
        tv.setTypeface(ShadowTheme.SANS_MEDIUM);
        return tv;
    }

    private TextView makeFooter() {
        TextView foot = new TextView(this);
        foot.setText("ShadowTools · Hormati hak cipta dan ketentuan layanan sumber konten.");
        foot.setTextColor(ShadowTheme.FOOTER_TEXT);
        foot.setTextSize(11f);
        foot.setGravity(Gravity.CENTER);
        foot.setPadding(dp(8), dp(28), dp(8), dp(8));
        return foot;
    }

    private void showNotice(String msg, String type) {
        if (msg == null || msg.isEmpty()) {
            toolNotice.setVisibility(View.GONE);
            toolNotice.setText("");
            return;
        }
        applyBannerStyle(toolNotice, type);
        toolNotice.setText(msg);
        toolNotice.setVisibility(View.VISIBLE);
    }

    private void setAmpremFeedback(String msg, String type) {
        if (msg == null || msg.isEmpty()) {
            ampremFeedback.setVisibility(View.GONE);
            ampremFeedback.setText("");
            return;
        }
        applyBannerStyle(ampremFeedback, type);
        ampremFeedback.setText(msg);
        ampremFeedback.setVisibility(View.VISIBLE);
    }

    private void applyBannerStyle(TextView tv, String type) {
        if ("error".equals(type)) {
            tv.setTextColor(ShadowTheme.RED2);
            tv.setBackground(ShadowTheme.roundRect(ShadowTheme.ERR_SOFT, ShadowTheme.ERR_BORDER, dp(1), dp(10)));
        } else if ("success".equals(type)) {
            tv.setTextColor(ShadowTheme.GREEN);
            tv.setBackground(ShadowTheme.roundRect(ShadowTheme.GREEN_SOFT, ShadowTheme.GREEN_BORDER, dp(1), dp(10)));
        } else if ("warn".equals(type)) {
            tv.setTextColor(ShadowTheme.WARN);
            tv.setBackground(ShadowTheme.roundRect(ShadowTheme.WARN_SOFT, ShadowTheme.WARN_BORDER, dp(1), dp(10)));
        } else {
            tv.setTextColor(ShadowTheme.TEXT_SOFT);
            tv.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(1), dp(10)));
        }
    }

    private void toast(String msg, String type) {
        TextView tv = new TextView(this);
        tv.setText(msg);
        tv.setTextSize(12.5f);
        tv.setTypeface(ShadowTheme.SANS_MEDIUM);
        tv.setPadding(dp(14), dp(10), dp(14), dp(10));
        if ("error".equals(type)) {
            tv.setTextColor(Color.WHITE);
            tv.setBackground(ShadowTheme.roundRect(0xEEB8293D, ShadowTheme.RED2, dp(1), dp(12)));
        } else if ("success".equals(type)) {
            tv.setTextColor(ShadowTheme.LOADER_BG);
            tv.setBackground(ShadowTheme.roundRect(0xEE36C9A1, ShadowTheme.GREEN, dp(1), dp(12)));
        } else {
            tv.setTextColor(ShadowTheme.TEXT);
            tv.setBackground(ShadowTheme.roundRect(0xEE191923, ShadowTheme.LINE, dp(1), dp(12)));
        }
        LinearLayout.LayoutParams lp = wrapWrap();
        lp.topMargin = dp(6);
        toastContainer.addView(tv, lp);
        mainHandler.postDelayed(() -> tv.animate().alpha(0f).setDuration(220L)
                .withEndAction(() -> toastContainer.removeView(tv)).start(), 2800L);
    }

    private void maybeShowResumePopup(String lastViewId) {
        if (lastViewId == null || lastViewId.isEmpty() || "home".equals(lastViewId)) return;
        if (authManager == null || !authManager.isLoggedIn()) return;
        if (AuthManager.isAmView(lastViewId) && !authManager.canAccessAm()) return;
        if (AuthManager.isAdminView(lastViewId) && !authManager.isAdmin()) return;
        ToolCatalog.Tool tool = ToolCatalog.get(lastViewId);
        if ("home".equals(tool.id)) return;

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(12), dp(14), dp(12));
        bar.setBackground(ShadowTheme.roundRect(0xF215151E, ShadowTheme.LINE, dp(1), dp(14)));

        TextView msg = new TextView(this);
        msg.setText("tampilan halaman sebelumnya");
        msg.setTextColor(ShadowTheme.TEXT);
        msg.setTextSize(13f);
        msg.setTypeface(ShadowTheme.SANS_MEDIUM);
        bar.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView action = new TextView(this);
        action.setText("tampilan");
        action.setTextColor(Color.parseColor("#FFE600"));
        action.setTextSize(13.5f);
        action.setTypeface(ShadowTheme.SANS_BOLD);
        action.setPadding(dp(12), dp(6), dp(12), dp(6));
        action.setBackground(ShadowTheme.rippleSurface(Color.TRANSPARENT, 0, 0, dp(8), 0x33FFE600));
        ShadowTheme.applyFx(action, fxOverlay, Color.parseColor("#FFE600"), 8f, null, null);
        action.setOnClickListener(v -> {
            toastContainer.removeView(bar);
            navigateTo(tool.id);
        });
        LinearLayout.LayoutParams actLp = wrapWrap();
        actLp.setMarginStart(dp(10));
        bar.addView(action, actLp);

        LinearLayout.LayoutParams lp = matchWrap();
        lp.topMargin = dp(6);
        bar.setTranslationY(dp(60));
        bar.setAlpha(0f);
        toastContainer.addView(bar, lp);
        bar.animate().translationY(0f).alpha(1f).setDuration(260L).setInterpolator(new DecelerateInterpolator()).start();

        mainHandler.postDelayed(() -> {
            if (bar.getParent() == toastContainer) {
                bar.animate().translationY(dp(40)).alpha(0f).setDuration(220L)
                        .withEndAction(() -> toastContainer.removeView(bar)).start();
            }
        }, 7000L);
    }

    private void hideKeyboard() {
        View focus = getCurrentFocus();
        if (focus != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        }
    }

    private int dp(float v) {
        return ShadowTheme.dp(this, v);
    }

    private FrameLayout.LayoutParams matchParent() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FeatureViews.REQ_PICK_MEDIA && resultCode == RESULT_OK && data != null && featureViews != null) {
            featureViews.handlePickedMedia(data.getData());
        }
    }

    @Override
    public void onBackPressed() {
        if (authViews != null && authViews.isGateVisible()) {
            super.onBackPressed();
            return;
        }
        if (sidebarOpen) {
            setSidebarOpen(false);
            return;
        }
        if (!"home".equals(activeView)) {
            if ("amprem".equals(activeView) || "ambulk".equals(activeView) || "amfinder".equals(activeView)) {
                navigateTo("am-hub");
            } else if ("Download".equals(ToolCatalog.get(activeView).group) && !"download-hub".equals(activeView)) {
                navigateTo("download-hub");
            } else {
                navigateTo("home");
            }
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOAuthIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        FloatingTikTokService.stopIfRunning(this);
        if ("storage".equals(activeView) && storageList != null) {
            renderStorageManager();
        }
        updateTikTokFloatVisibility();
        if (ambientBg != null && !sidebarOpen) ambientBg.setPaused(false);
    }

    @Override
    protected void onPause() {
        if (ambientBg != null) ambientBg.setPaused(true);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        stopAmpremTimer();
        mainHandler.removeCallbacksAndMessages(null);
        if (onlinePingScaleX != null) onlinePingScaleX.cancel();
        if (onlinePingScaleY != null) onlinePingScaleY.cancel();
        if (onlinePingAlpha != null) onlinePingAlpha.cancel();
        if (markBreatheAnim != null) markBreatheAnim.cancel();
        if (eyebrowPulseAnim != null) eyebrowPulseAnim.cancel();
        if (loaderOverlay != null) loaderOverlay.hideImmediate();
        if (apiExecutor != null) apiExecutor.shutdownNow();
        if (imageExecutor != null) imageExecutor.shutdownNow();
        super.onDestroy();
    }
}
