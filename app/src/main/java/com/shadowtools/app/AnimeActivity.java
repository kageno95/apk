package com.shadowtools.app;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * ShadowNime — Rebuilt dark-mode Anime Streaming UI (Sub Indo, Wibuku-inspired).
 *
 * Architecture:
 * - Strict 3-layer vertical shell inside safe-area insets:
 *   [1] Solid opaque fixed top header (#0B0D12 + 1dp hairline bottom border)
 *   [2] Clipped scrollable content area (weight=1, height=0)
 *   [3] Fixed Material 3 bottom nav bar (Home, Jadwal, Riwayat, Subscribed, Pengaturan)
 * - Overlays (Detail Anime & Search/Catalog) sit above the shell with higher elevation
 *   and explicitly hide the bottom navigation bar to eliminate click-through bugs.
 * - Zero ads, zero premium/locks, zero chat/comments, zero login/profile.
 */
public class AnimeActivity extends Activity {

    private static final String TAB_HOME = "home";
    private static final String TAB_SCHEDULE = "schedule";
    private static final String TAB_HISTORY = "history";
    private static final String TAB_SUBSCRIBED = "subscribed";
    private static final String TAB_SETTINGS = "settings";

    private static final String CAT_ONGOING = "ongoing";
    private static final String CAT_COMPLETED = "completed";
    private static final String CAT_GENRE = "genre";
    private static final String CAT_SEARCH = "search";

    private static final String[] DAYS_ORDER = {"Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"};
    private static final String[] DAYS_SHORT = {"Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"};

    private static final String[] DEFAULT_GENRES = {
            "Movie", "Action", "Adventure", "Comedy", "Demons", "Drama", "Fantasy", "Game",
            "Harem", "Historical", "Horror", "Josei", "Magic", "Martial Arts", "Mecha", "Military",
            "Music", "Mystery", "Parody", "Police", "Psychological", "Romance", "Samurai", "School",
            "Sci-Fi", "Seinen", "Shoujo", "Shoujo Ai", "Shounen", "Slice of Life", "Space", "Sports",
            "Super Power", "Supernatural", "Thriller", "Vampire"
    };

    private static final long BANNER_INTERVAL_MS = 4500L;

    private ExecutorService exec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AnimeStore store;

    // Safe area insets (px)
    private int topInsetPx = 0;
    private int bottomInsetPx = 0;

    // Navigation & UI state
    private String activeTab = TAB_HOME;
    private int activeTabIndex = 0;
    private String catalogMode = CAT_ONGOING;
    private String scheduleFilter = "all"; // all | fav
    private String collectionFilter = "all"; // all | ongoing | completed
    private String collectionSort = "recent"; // recent | title | score
    private String selectedDay;
    private String activeGenreSlug = "";
    private String activeGenreLabel = "";
    private boolean homeExpandedLatest = false;
    private boolean episodesReversed = false;
    private String episodeViewMode = "grid";
    private String historyViewMode = "single";

    // Catalog pagination
    private int ongoingPage = 1;
    private int completedPage = 1;
    private int genrePage = 1;
    private final List<AnimeApi.AnimeItem> ongoingItems = new ArrayList<>();
    private final List<AnimeApi.AnimeItem> completedItems = new ArrayList<>();
    private final List<AnimeApi.AnimeItem> genreItems = new ArrayList<>();

    // Cached API data
    private AnimeApi.HomeData homeData;
    private List<AnimeApi.ScheduleDay> scheduleDays;
    private List<AnimeApi.GenreItem> genresList;
    private AnimeApi.AnimeDetail openDetailData;

    // Root & 3-layer shell
    private FrameLayout root;
    private LinearLayout mainShell;
    private FrameLayout contentHost;
    private LinearLayout bottomNavBar;
    private FrameLayout catalogOverlay;
    private FrameLayout detailOverlay;

    // Tab views
    private View homeTabView;
    private View scheduleTabView;
    private View historyTabView;
    private View subscribedTabView;
    private View settingsTabView;

    // Top headers that need safe-area top padding updates
    private final List<View> topHeaders = new ArrayList<>();

    // Bottom nav refs
    private final List<String> navIds = new ArrayList<>();
    private final List<String> navOutlineIcons = new ArrayList<>();
    private final List<String> navFilledIcons = new ArrayList<>();
    private final List<LinearLayout> navButtons = new ArrayList<>();
    private final List<FrameLayout> navPills = new ArrayList<>();
    private final List<ShadowIconView> navIcons = new ArrayList<>();
    private final List<TextView> navLabels = new ArrayList<>();

    // Home dynamic refs
    private LinearLayout homeBody;
    private AutoBannerController activeBannerController;

    // Schedule refs
    private LinearLayout scheduleDayStrip;
    private LinearLayout scheduleList;
    private ProgressBar scheduleSpinner;
    private TextView schFilterAllBtn;
    private TextView schFilterFavBtn;
    private TextView scheduleFab;

    // History refs
    private LinearLayout historyBody;
    private TextView histModeSingleBtn;
    private TextView histModeMultiBtn;

    // Subscribed refs
    private TextView colSummaryText;
    private TextView colSortBtn;
    private LinearLayout colFilterBar;
    private LinearLayout collectionBody;

    // Settings refs
    private TextView setQualityVal;
    private TextView setSkipVal;
    private TextView setSpeedVal;
    private TextView setHistoryCountVal;

    // Catalog / Search overlay refs
    private View catalogTopHeader;
    private EditText catalogSearchInput;
    private FrameLayout catalogClearBtn;
    private LinearLayout catalogModeBar;
    private HorizontalScrollView catalogGenreScroll;
    private LinearLayout catalogGenreBox;
    private TextView catalogStatus;
    private LinearLayout catalogGrid;
    private ProgressBar catalogSpinner;
    private TextView catalogLoadMoreBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(AnimeTheme.BG);
            w.setNavigationBarColor(AnimeTheme.NAV_BG);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        exec = Executors.newCachedThreadPool();
        store = new AnimeStore(this);
        selectedDay = todayIndonesianDay();
        episodeViewMode = store.getEpisodeViewMode();
        historyViewMode = store.getHistoryViewMode();

        buildShell();
        setContentView(root);
        applySafeAreaInsets();
        switchTab(TAB_HOME, false);

        preloadGenres();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (activeBannerController != null && TAB_HOME.equals(activeTab)
                && !isAnyOverlayOpen()) {
            activeBannerController.resume();
        }
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE && openDetailData != null) {
            renderDetail(openDetailData, false);
        } else if (TAB_HISTORY.equals(activeTab)) {
            renderHistoryBody();
        } else if (TAB_SUBSCRIBED.equals(activeTab)) {
            renderSubscribedBody();
        } else if (TAB_SETTINGS.equals(activeTab)) {
            refreshSettingsValues();
        } else if (TAB_SCHEDULE.equals(activeTab)) {
            renderScheduleStrip();
            if (scheduleDays == null || AnimeApi.isScheduleStale()) {
                loadSchedule(true);
            } else {
                renderScheduleList();
            }
        } else if (TAB_HOME.equals(activeTab)) {
            if (homeData == null || AnimeApi.isHomeStale()) {
                loadHome(true);
            } else {
                renderHomeBody(homeData);
            }
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (activeBannerController != null) {
            activeBannerController.pause();
        }
    }

    @Override
    protected void onDestroy() {
        if (activeBannerController != null) {
            activeBannerController.destroy();
            activeBannerController = null;
        }
        super.onDestroy();
        if (exec != null) exec.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE) {
            closeDetail();
            return;
        }
        if (catalogOverlay != null && catalogOverlay.getVisibility() == View.VISIBLE) {
            closeCatalogOverlay();
            return;
        }
        if (!TAB_HOME.equals(activeTab)) {
            switchTab(TAB_HOME, true);
            return;
        }
        backToShadowHome();
    }

    private boolean isAnyOverlayOpen() {
        return (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE)
                || (catalogOverlay != null && catalogOverlay.getVisibility() == View.VISIBLE);
    }

    private void syncBottomNavVisibility() {
        if (bottomNavBar == null) return;
        bottomNavBar.setVisibility(isAnyOverlayOpen() ? View.GONE : View.VISIBLE);
        if (activeBannerController != null) {
            if (isAnyOverlayOpen() || !TAB_HOME.equals(activeTab)) {
                activeBannerController.pause();
            } else {
                activeBannerController.resume();
            }
        }
    }

    private void backToShadowHome() {
        finish();
        overridePendingTransition(R.anim.shadow_page_pop_enter, R.anim.shadow_page_pop_exit);
    }

    // ===================== SHELL & SAFE AREA =====================

    private void buildShell() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        // Main 3-layer vertical shell (no floating nav bar overlapping overlays!)
        mainShell = col();
        mainShell.setBackgroundColor(AnimeTheme.BG);

        contentHost = new FrameLayout(this);
        contentHost.setBackgroundColor(AnimeTheme.BG);
        contentHost.setClipChildren(true);
        contentHost.setClipToPadding(true);

        homeTabView = buildHomeTab();
        scheduleTabView = buildScheduleTab();
        historyTabView = buildHistoryTab();
        subscribedTabView = buildSubscribedTab();
        settingsTabView = buildSettingsTab();

        contentHost.addView(homeTabView, matchFrame());
        contentHost.addView(scheduleTabView, matchFrame());
        contentHost.addView(historyTabView, matchFrame());
        contentHost.addView(subscribedTabView, matchFrame());
        contentHost.addView(settingsTabView, matchFrame());

        mainShell.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Fixed Material 3 bottom navigation bar (layer 3)
        bottomNavBar = buildBottomNavBar();
        mainShell.addView(bottomNavBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(mainShell, matchFrame());

        // Catalog / Search overlay (elevated above shell, hides bottom nav)
        catalogOverlay = new FrameLayout(this);
        catalogOverlay.setBackgroundColor(AnimeTheme.BG);
        catalogOverlay.setVisibility(View.GONE);
        catalogOverlay.setClickable(true);
        catalogOverlay.setFocusable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            catalogOverlay.setElevation(dp(18));
        }
        buildCatalogOverlayContent();
        root.addView(catalogOverlay, matchFrame());

        // Detail overlay (elevated above catalog & shell, hides bottom nav)
        detailOverlay = new FrameLayout(this);
        detailOverlay.setBackgroundColor(AnimeTheme.BG);
        detailOverlay.setVisibility(View.GONE);
        detailOverlay.setClickable(true);
        detailOverlay.setFocusable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            detailOverlay.setElevation(dp(24));
        }
        root.addView(detailOverlay, matchFrame());
    }

    private void applySafeAreaInsets() {
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                topInsetPx = insets.getInsets(WindowInsets.Type.statusBars() | WindowInsets.Type.displayCutout()).top;
                bottomInsetPx = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            } else {
                topInsetPx = insets.getSystemWindowInsetTop();
                bottomInsetPx = insets.getSystemWindowInsetBottom();
            }
            updateSafeAreaPaddings();
            return insets;
        });
        root.requestApplyInsets();
        updateSafeAreaPaddings();
    }

    private int safeTopPaddingPx() {
        // Extra breathing room below status bar/notch (never flush against clock/battery)
        return Math.max(dp(14), topInsetPx + dp(12));
    }

    private void updateSafeAreaPaddings() {
        int topPad = safeTopPaddingPx();
        for (View h : topHeaders) {
            h.setPadding(h.getPaddingLeft(), topPad, h.getPaddingRight(), h.getPaddingBottom());
        }
        if (bottomNavBar != null) {
            bottomNavBar.setPadding(0, dp(1), 0, Math.max(0, bottomInsetPx));
        }
    }

    // ===================== MATERIAL 3 FIXED BOTTOM NAV BAR (5 TABS) =====================

    private LinearLayout buildBottomNavBar() {
        LinearLayout outer = col();
        outer.setBackgroundColor(AnimeTheme.NAV_BG);

        // 1px subtle top divider
        View topBorder = new View(this);
        topBorder.setBackgroundColor(AnimeTheme.BORDER_SOFT);
        outer.addView(topBorder, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        LinearLayout row = row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(64));
        row.setPadding(dp(4), dp(6), dp(4), dp(6));

        addNavTab(row, TAB_HOME, "Home", "home", "home_fill");
        addNavTab(row, TAB_SCHEDULE, "Jadwal", "calendar", "calendar_fill");
        addNavTab(row, TAB_HISTORY, "Riwayat", "clock", "clock_fill");
        addNavTab(row, TAB_SUBSCRIBED, "Subscribed", "collection", "collection_fill");
        addNavTab(row, TAB_SETTINGS, "Pengaturan", "settings", "settings_fill");

        outer.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        return outer;
    }

    private void addNavTab(LinearLayout parent, String id, String label, String outlineIcon, String filledIcon) {
        LinearLayout btn = col();
        btn.setGravity(Gravity.CENTER);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setPadding(0, dp(2), 0, dp(2));

        FrameLayout pill = new FrameLayout(this);
        ShadowIconView ico = new ShadowIconView(this, outlineIcon, AnimeTheme.NAV_INACTIVE);
        pill.addView(ico, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        btn.addView(pill, new LinearLayout.LayoutParams(dp(56), dp(30)));

        TextView tv = text(label, 11f, Color.WHITE, true);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setVisibility(View.GONE);
        LinearLayout.LayoutParams tlp = wrap();
        tlp.topMargin = dp(3);
        btn.addView(tv, tlp);

        btn.setOnClickListener(v -> {
            if (!id.equals(activeTab)) {
                switchTab(id, true);
            }
        });

        parent.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        navIds.add(id);
        navOutlineIcons.add(outlineIcon);
        navFilledIcons.add(filledIcon);
        navButtons.add(btn);
        navPills.add(pill);
        navIcons.add(ico);
        navLabels.add(tv);
    }

    private void switchTab(String tabId, boolean animate) {
        int newIdx = Math.max(0, navIds.indexOf(tabId));
        float slideDir = newIdx >= activeTabIndex ? 12f : -12f;
        activeTab = tabId;
        activeTabIndex = newIdx;
        hideKeyboard();

        View target = getTabView(tabId);
        View[] all = {homeTabView, scheduleTabView, historyTabView, subscribedTabView, settingsTabView};
        for (View v : all) {
            if (v == target) {
                v.setVisibility(View.VISIBLE);
                if (animate) {
                    AnimeTheme.animateEnter(v, slideDir, 0f, 200L);
                } else {
                    v.setAlpha(1f);
                    v.setTranslationX(0f);
                }
            } else {
                v.animate().cancel();
                v.setVisibility(View.GONE);
            }
        }

        // Update M3 active state
        for (int i = 0; i < navIds.size(); i++) {
            boolean active = navIds.get(i).equals(tabId);
            FrameLayout pill = navPills.get(i);
            ShadowIconView ico = navIcons.get(i);
            TextView lbl = navLabels.get(i);

            pill.setBackground(active ? AnimeTheme.pill(AnimeTheme.NAV_ACTIVE_PILL, 0, 0) : null);
            ico.setIconName(active ? navFilledIcons.get(i) : navOutlineIcons.get(i));
            ico.setIconColor(active ? Color.WHITE : AnimeTheme.NAV_INACTIVE);
            lbl.setVisibility(active ? View.VISIBLE : View.GONE);
        }

        syncBottomNavVisibility();

        if (TAB_HOME.equals(tabId)) {
            if (homeData == null || AnimeApi.isHomeStale()) loadHome(homeData != null);
            else if (activeBannerController != null && !isAnyOverlayOpen()) activeBannerController.resume();
        } else if (TAB_SCHEDULE.equals(tabId)) {
            renderScheduleStrip();
            if (scheduleDays == null || AnimeApi.isScheduleStale()) loadSchedule(scheduleDays != null);
            else renderScheduleList();
        } else if (TAB_HISTORY.equals(tabId)) {
            renderHistoryBody();
        } else if (TAB_SUBSCRIBED.equals(tabId)) {
            renderSubscribedBody();
        } else if (TAB_SETTINGS.equals(tabId)) {
            refreshSettingsValues();
        }
    }

    private View getTabView(String tabId) {
        if (TAB_SCHEDULE.equals(tabId)) return scheduleTabView;
        if (TAB_HISTORY.equals(tabId)) return historyTabView;
        if (TAB_SUBSCRIBED.equals(tabId)) return subscribedTabView;
        if (TAB_SETTINGS.equals(tabId)) return settingsTabView;
        return homeTabView;
    }

    private void preloadGenres() {
        exec.execute(() -> {
            try {
                List<AnimeApi.GenreItem> gs = AnimeApi.fetchGenres();
                main.post(() -> {
                    genresList = gs;
                    if (TAB_HOME.equals(activeTab) && homeData != null) {
                        renderHomeBody(homeData);
                    }
                });
            } catch (Exception ignored) {}
        });
    }

    // ===================== TAB 1: HOME (FIXED HEADER + AUTO-SLIDE BANNER + 5 SECTIONS) =====================

    private View buildHomeTab() {
        LinearLayout shell = col();
        shell.setBackgroundColor(AnimeTheme.BG);

        // [1] FIXED SOLID OPAQUE TOP HEADER
        LinearLayout header = col();
        header.setBackgroundColor(AnimeTheme.BG);
        header.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(12));
        topHeaders.add(header);

        LinearLayout searchRow = row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout backBtn = iconCircle("arrow_left", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.BORDER, 38);
        backBtn.setContentDescription("Kembali");
        backBtn.setOnClickListener(v -> backToShadowHome());
        searchRow.addView(backBtn, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 10, 0));

        LinearLayout searchPill = row();
        searchPill.setGravity(Gravity.CENTER_VERTICAL);
        searchPill.setPadding(dp(14), dp(10), dp(14), dp(10));
        searchPill.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
        searchPill.addView(new ShadowIconView(this, "search", AnimeTheme.TEXT_SEC),
                margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 10, 0));
        TextView hint = text("Cari Anime Sub Indo...", 13f, AnimeTheme.TEXT_SEC, false);
        hint.setSingleLine(true);
        searchPill.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchPill.setOnClickListener(v -> openCatalogOverlay(CAT_SEARCH, "", "", true));
        AnimeTheme.applyPressScale(searchPill);
        searchRow.addView(searchPill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout refreshBtn = iconCircle("refresh", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.BORDER, 38);
        refreshBtn.setContentDescription("Segarkan");
        refreshBtn.setOnClickListener(v -> {
            toast("Memperbarui update anime terbaru...");
            loadHome(true);
        });
        searchRow.addView(refreshBtn, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 10, 0, 0, 0));

        header.addView(searchRow, match());
        shell.addView(header, match());
        shell.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] CLIPPED SCROLLABLE CONTENT
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        homeBody = col();
        homeBody.setPadding(0, 0, 0, dp(24));
        sv.addView(homeBody, match());

        shell.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return shell;
    }

    private void loadHome(boolean force) {
        if (activeBannerController != null) {
            activeBannerController.destroy();
            activeBannerController = null;
        }
        homeBody.removeAllViews();
        homeBody.addView(loadingBox("Memuat katalog anime..."), margins(match(), 16, 48, 16, 16));

        exec.execute(() -> {
            try {
                AnimeApi.HomeData data = AnimeApi.fetchHome(force);
                main.post(() -> {
                    homeData = data;
                    renderHomeBody(data);
                });
            } catch (Exception e) {
                main.post(() -> {
                    homeBody.removeAllViews();
                    homeBody.addView(errorBox(e.getMessage(), () -> loadHome(true)), margins(match(), 16, 32, 16, 16));
                });
            }
        });
    }

    private void renderHomeBody(AnimeApi.HomeData data) {
        if (activeBannerController != null) {
            activeBannerController.destroy();
            activeBannerController = null;
        }
        homeBody.removeAllViews();

        // Filter valid items (hide empty items)
        List<AnimeApi.AnimeItem> validOngoing = filterValidItems(data.ongoing);
        List<AnimeApi.AnimeItem> validCompleted = filterValidItems(data.completed);

        // E. Banner Top Anime (5 auto-sliding cards with Ken Burns + swipe + interactive dots)
        if (!validOngoing.isEmpty()) {
            int count = Math.min(5, validOngoing.size());
            View bannerView = buildAutoSlideBanner(validOngoing.subList(0, count));
            LinearLayout.LayoutParams bLp = match();
            bLp.setMargins(dp(16), dp(12), dp(16), dp(14));
            homeBody.addView(bannerView, bLp);
        }

        // Quick-access category pills (restores 1-tap Jelajah actions moved out of bottom nav)
        homeBody.addView(buildQuickAccessStrip(), margins(match(), 0, 0, 0, 18));

        // F1. Terakhir Ditonton (4:3, width 112dp, red bottom progress bar, direct Eps text)
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (!hist.isEmpty()) {
            homeBody.addView(sectionHeader("Terakhir Ditonton", "Lihat Lainnya", v -> switchTab(TAB_HISTORY, true)),
                    margins(match(), 16, 0, 16, 10));
            homeBody.addView(buildContinueWatchingCarousel(hist), margins(match(), 0, 0, 0, 22));
        }

        // F2. New Update Anime (3-col grid, 3:4 portrait, Show More / Show Less)
        if (!validOngoing.isEmpty()) {
            homeBody.addView(sectionHeader("New Update Anime", "Lihat Jadwal", v -> switchTab(TAB_SCHEDULE, true)),
                    margins(match(), 16, 0, 16, 4));
            homeBody.addView(buildRealtimeStatusRow(), margins(match(), 16, 0, 16, 10));
            int limit = homeExpandedLatest ? validOngoing.size() : Math.min(validOngoing.size(), 9);
            LinearLayout gridWrap = col();
            gridWrap.setPadding(dp(16), 0, dp(16), 0);
            addNewUpdateGrid(gridWrap, validOngoing.subList(0, limit));
            homeBody.addView(gridWrap, match());

            if (validOngoing.size() > 9) {
                TextView moreBtn = text(homeExpandedLatest ? "Show Less" : "Show More", 14f, Color.WHITE, true);
                moreBtn.setGravity(Gravity.CENTER);
                moreBtn.setPadding(dp(16), dp(14), dp(16), dp(14));
                moreBtn.setOnClickListener(v -> {
                    homeExpandedLatest = !homeExpandedLatest;
                    renderHomeBody(data);
                });
                homeBody.addView(moreBtn, margins(match(), 16, 0, 16, 12));
            } else {
                homeBody.addView(spacer(16));
            }
        }

        // F3. Genres (clean borderless text wrap)
        homeBody.addView(sectionHeader("Genres", "Lihat Genre",
                v -> openCatalogOverlay(CAT_GENRE, "", "", false)),
                margins(match(), 16, 6, 16, 8));
        homeBody.addView(buildBorderlessGenreWrap(), margins(match(), 16, 0, 16, 22));

        // F4. Hot Anime — Asymmetric Bento Carousel (300dp height!)
        List<AnimeApi.AnimeItem> hotSource = !validCompleted.isEmpty() ? validCompleted : validOngoing;
        if (!hotSource.isEmpty()) {
            homeBody.addView(sectionHeader("Hot Anime", "Lihat Peringkat",
                    v -> openCatalogOverlay(CAT_COMPLETED, "", "", false)),
                    margins(match(), 16, 0, 16, 10));
            homeBody.addView(buildHotBentoCarousel(hotSource.subList(0, Math.min(hotSource.size(), 12))),
                    margins(match(), 0, 0, 0, 24));
        }

        // F5. Anime Tamat Pilihan — Horizontal Medium Portrait Showcase (distinct card geometry)
        if (!validCompleted.isEmpty()) {
            homeBody.addView(sectionHeader("Anime Tamat", "Lihat Lainnya",
                    v -> openCatalogOverlay(CAT_COMPLETED, "", "", false)),
                    margins(match(), 16, 0, 16, 10));
            homeBody.addView(buildCompletedShowcaseCarousel(validCompleted.subList(0, Math.min(validCompleted.size(), 12))),
                    margins(match(), 0, 0, 0, 8));
        }

        if (activeBannerController != null && TAB_HOME.equals(activeTab) && !isAnyOverlayOpen()) {
            activeBannerController.resume();
        }
    }

    private View buildQuickAccessStrip() {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        LinearLayout strip = row();
        strip.setPadding(dp(16), 0, dp(16), 0);

        strip.addView(quickAccessPill("Ongoing", "play_fill", AnimeTheme.ACCENT_LIGHT,
                v -> openCatalogOverlay(CAT_ONGOING, "", "", false)), margins(wrap(), 0, 0, 8, 0));
        strip.addView(quickAccessPill("Tamat", "check", AnimeTheme.GREEN,
                v -> openCatalogOverlay(CAT_COMPLETED, "", "", false)), margins(wrap(), 0, 0, 8, 0));
        strip.addView(quickAccessPill("Jadwal", "calendar", AnimeTheme.GOLD,
                v -> switchTab(TAB_SCHEDULE, true)), margins(wrap(), 0, 0, 8, 0));
        strip.addView(quickAccessPill("Genre", "layers", AnimeTheme.ACCENT_CYAN,
                v -> openCatalogOverlay(CAT_GENRE, "", "", false)), margins(wrap(), 0, 0, 8, 0));
        strip.addView(quickAccessPill("Subscribed", "collection", Color.WHITE,
                v -> switchTab(TAB_SUBSCRIBED, true)), wrap());

        hsv.addView(strip);
        return hsv;
    }

    private View quickAccessPill(String label, String icon, int tint, View.OnClickListener click) {
        LinearLayout p = row();
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.setPadding(dp(12), dp(8), dp(13), dp(8));
        p.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x333B82F6));
        p.addView(new ShadowIconView(this, icon, tint),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 6, 0));
        TextView tv = text(label, 12f, Color.WHITE, true);
        tv.setSingleLine(true);
        p.addView(tv);
        p.setOnClickListener(click);
        AnimeTheme.applyPressScale(p);
        return p;
    }

    private View buildRealtimeStatusRow() {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);

        View dot = new View(this);
        dot.setBackground(AnimeTheme.pill(AnimeTheme.GREEN, 0, 0));
        r.addView(dot, margins(new LinearLayout.LayoutParams(dp(6), dp(6)), 0, 0, 6, 0));

        long syncMs = AnimeApi.getLastHomeSyncMs();
        String clock = syncMs > 0 ? AnimeStore.formatClock(syncMs) : "--:--";
        String info = "Live • Update " + clock + " • Server: " + AnimeApi.getActiveSourceName();
        TextView tv = text(info, 11f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(tv);
        r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView rf = text("Segarkan", 11f, AnimeTheme.ACCENT_LIGHT, true);
        rf.setPadding(dp(6), dp(2), dp(2), dp(2));
        rf.setOnClickListener(v -> {
            toast("Memperbarui update anime terbaru...");
            loadHome(true);
        });
        r.addView(rf);
        return r;
    }

    // ===================== E. AUTO-SLIDING TOP ANIME BANNER =====================

    private class AutoBannerController {
        private final FrameLayout viewport;
        private final LinearLayout track;
        private final List<ImageView> bgImages;
        private final List<View> dots;
        private final int count;
        private int currentIdx = 0;
        private int slideWidth = 0;
        private boolean running = false;
        private boolean destroyed = false;
        private boolean userDragging = false;
        private ValueAnimator slideAnim;

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (destroyed || !running || userDragging || count <= 1) return;
                goTo((currentIdx + 1) % count, true);
                main.postDelayed(this, BANNER_INTERVAL_MS);
            }
        };

        AutoBannerController(FrameLayout viewport, LinearLayout track, List<ImageView> bgImages, List<View> dots) {
            this.viewport = viewport;
            this.track = track;
            this.bgImages = bgImages;
            this.dots = dots;
            this.count = bgImages.size();
        }

        void setSlideWidth(int widthPx) {
            this.slideWidth = widthPx;
            if (slideWidth > 0) {
                track.setTranslationX(-currentIdx * slideWidth);
            }
        }

        void goTo(int index, boolean animate) {
            if (count == 0) return;
            int clamped = ((index % count) + count) % count;
            currentIdx = clamped;
            updateDots();
            triggerKenBurns(clamped);

            if (slideWidth <= 0) return;
            float targetX = -clamped * slideWidth;
            if (slideAnim != null) slideAnim.cancel();

            if (!animate) {
                track.setTranslationX(targetX);
                return;
            }
            float startX = track.getTranslationX();
            slideAnim = ValueAnimator.ofFloat(startX, targetX);
            slideAnim.setDuration(550L);
            slideAnim.setInterpolator(AnimeTheme.easeOutExpo());
            slideAnim.addUpdateListener(a -> track.setTranslationX((Float) a.getAnimatedValue()));
            slideAnim.start();
        }

        private void triggerKenBurns(int activeIdx) {
            for (int i = 0; i < bgImages.size(); i++) {
                ImageView img = bgImages.get(i);
                img.animate().cancel();
                if (i == activeIdx) {
                    img.setScaleX(1.0f);
                    img.setScaleY(1.0f);
                    img.animate().scaleX(1.07f).scaleY(1.07f)
                            .setDuration(5000L)
                            .setInterpolator(new DecelerateInterpolator())
                            .start();
                } else {
                    img.setScaleX(1.0f);
                    img.setScaleY(1.0f);
                }
            }
        }

        private void updateDots() {
            for (int i = 0; i < dots.size(); i++) {
                View d = dots.get(i);
                boolean active = i == currentIdx;
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) d.getLayoutParams();
                lp.width = dp(active ? 20 : 5);
                lp.height = dp(5);
                d.setLayoutParams(lp);
                d.setBackground(AnimeTheme.pill(
                        active ? AnimeTheme.ACCENT : Color.parseColor("#66FFFFFF"), 0, 0));
            }
        }

        void onDragStart() {
            userDragging = true;
            main.removeCallbacks(tick);
            if (slideAnim != null) slideAnim.cancel();
        }

        void onDragEnd(float velocityOrDeltaX) {
            userDragging = false;
            if (slideWidth <= 0) return;
            float offset = -track.getTranslationX() / slideWidth;
            int target = Math.round(offset);
            if (velocityOrDeltaX < -dp(36) && target == currentIdx && currentIdx < count - 1) {
                target = currentIdx + 1;
            } else if (velocityOrDeltaX > dp(36) && target == currentIdx && currentIdx > 0) {
                target = currentIdx - 1;
            }
            target = Math.max(0, Math.min(count - 1, target));
            goTo(target, true);
            if (running && !destroyed) {
                main.removeCallbacks(tick);
                main.postDelayed(tick, BANNER_INTERVAL_MS);
            }
        }

        void resume() {
            if (destroyed || count <= 1) return;
            running = true;
            main.removeCallbacks(tick);
            triggerKenBurns(currentIdx);
            main.postDelayed(tick, BANNER_INTERVAL_MS);
        }

        void pause() {
            running = false;
            main.removeCallbacks(tick);
            if (slideAnim != null) slideAnim.cancel();
        }

        void destroy() {
            destroyed = true;
            running = false;
            main.removeCallbacks(tick);
            if (slideAnim != null) slideAnim.cancel();
            for (ImageView img : bgImages) img.animate().cancel();
        }
    }

    private View buildAutoSlideBanner(List<AnimeApi.AnimeItem> slides) {
        final int bannerH = dp(185);
        final int screenW = getResources().getDisplayMetrics().widthPixels;
        final int cardW = Math.max(dp(260), screenW - dp(32));

        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setLayoutParams(new LinearLayout.LayoutParams(cardW, bannerH));
        wrapper.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(14)));
        wrapper.setClipToOutline(true);

        final LinearLayout track = row();
        final List<ImageView> bgImages = new ArrayList<>();
        final List<View> dots = new ArrayList<>();

        for (int i = 0; i < slides.size(); i++) {
            final AnimeApi.AnimeItem item = slides.get(i);
            FrameLayout slide = new FrameLayout(this);
            slide.setLayoutParams(new LinearLayout.LayoutParams(cardW, bannerH));

            ImageView bg = new ImageView(this);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(bg, item.poster);
            slide.addView(bg, matchFrame());
            bgImages.add(bg);

            // Strong left-to-right + subtle bottom scrim
            View leftScrim = new View(this);
            leftScrim.setBackground(AnimeTheme.bannerLeftScrim());
            slide.addView(leftScrim, matchFrame());

            View botScrim = new View(this);
            botScrim.setBackground(AnimeTheme.bannerBottomScrim());
            slide.addView(botScrim, matchFrame());

            // Top-left badges: TOP #1 (amber, black bold text) + ONGOING (blue translucent)
            LinearLayout topBadges = row();
            topBadges.setGravity(Gravity.CENTER_VERTICAL);
            TextView rankBadge = text("TOP #" + (i + 1), 10f, Color.BLACK, true);
            AnimeTheme.applyTabularNums(rankBadge);
            rankBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
            rankBadge.setBackground(AnimeTheme.roundRect(AnimeTheme.GOLD, 0, 0, dp(6)));
            topBadges.addView(rankBadge, margins(wrap(), 0, 0, 6, 0));

            TextView ongoingBadge = text("ONGOING", 10f, Color.parseColor("#DBEAFE"), true);
            ongoingBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
            ongoingBadge.setBackground(AnimeTheme.roundRect(Color.parseColor("#663B82F6"), AnimeTheme.ACCENT_BORDER, dp(1), dp(6)));
            topBadges.addView(ongoingBadge);

            FrameLayout.LayoutParams tbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            tbLp.setMargins(dp(14), dp(14), 0, 0);
            slide.addView(topBadges, tbLp);

            // Bottom content block
            LinearLayout info = col();
            TextView titleTv = text(item.title, 18f, Color.WHITE, true);
            titleTv.setMaxLines(2);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            titleTv.setLineSpacing(0f, 1.08f);
            info.addView(titleTv, margins(match(), 0, 0, 0, 4));

            StringBuilder meta = new StringBuilder();
            if (!item.score.isEmpty()) meta.append("★ ").append(item.score);
            if (!item.episodes.isEmpty()) {
                if (meta.length() > 0) meta.append("  •  ");
                meta.append("Eps ").append(item.episodes);
            }
            if (!item.releaseDay.isEmpty()) {
                if (meta.length() > 0) meta.append("  •  ");
                meta.append(item.releaseDay);
            } else if (meta.length() > 0) {
                meta.append("  •  Sub Indo");
            } else {
                meta.append("Update Terbaru • Sub Indo");
            }
            TextView metaTv = text(meta.toString(), 11.5f, AnimeTheme.TEXT_SEC, false);
            AnimeTheme.applyTabularNums(metaTv);
            metaTv.setSingleLine(true);
            info.addView(metaTv, margins(wrap(), 0, 0, 0, 12));

            // Compact action pills: ▶ Tonton (34dp blue) + + Simpan (34dp dark outlined)
            LinearLayout ctaRow = row();
            ctaRow.setGravity(Gravity.CENTER_VERTICAL);

            LinearLayout playBtn = row();
            playBtn.setGravity(Gravity.CENTER);
            playBtn.setPadding(dp(14), 0, dp(16), 0);
            playBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
            playBtn.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                    margins(new LinearLayout.LayoutParams(dp(11), dp(11)), 0, 0, 6, 0));
            playBtn.addView(text("Tonton", 12f, Color.WHITE, true));
            playBtn.setOnClickListener(v -> openDetail(item.animeId));
            ctaRow.addView(playBtn, margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)), 0, 0, 8, 0));

            boolean isFav = store.isFavorite(item.animeId);
            LinearLayout saveBtn = row();
            saveBtn.setGravity(Gravity.CENTER);
            saveBtn.setPadding(dp(13), 0, dp(14), 0);
            saveBtn.setBackground(AnimeTheme.ripplePill(Color.parseColor("#CC1E222D"), AnimeTheme.BORDER, dp(1), 0x33FFFFFF));
            ShadowIconView saveIco = new ShadowIconView(this, isFav ? "check" : "plus", isFav ? AnimeTheme.GREEN : Color.WHITE);
            TextView saveTv = text(isFav ? "Tersimpan" : "Simpan", 12f, isFav ? AnimeTheme.GREEN : Color.WHITE, true);
            saveBtn.addView(saveIco, margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 0, 0, 5, 0));
            saveBtn.addView(saveTv);
            saveBtn.setOnClickListener(v -> {
                boolean added = store.toggleFavorite(item);
                saveIco.setIconName(added ? "check" : "plus");
                saveIco.setIconColor(added ? AnimeTheme.GREEN : Color.WHITE);
                saveTv.setText(added ? "Tersimpan" : "Simpan");
                saveTv.setTextColor(added ? AnimeTheme.GREEN : Color.WHITE);
                toast(added ? "Disimpan ke Subscribed" : "Dihapus dari Subscribed");
            });
            ctaRow.addView(saveBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34)));

            info.addView(ctaRow);
            FrameLayout.LayoutParams iLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            iLp.setMargins(dp(14), 0, dp(14), dp(14));
            slide.addView(info, iLp);

            slide.setOnClickListener(v -> openDetail(item.animeId));
            track.addView(slide);
        }

        wrapper.addView(track, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, bannerH));

        // Interactive pagination dots (bottom-right)
        LinearLayout dotRow = row();
        dotRow.setGravity(Gravity.CENTER_VERTICAL);
        final AutoBannerController ctrl = new AutoBannerController(wrapper, track, bgImages, dots);
        ctrl.setSlideWidth(cardW);

        for (int i = 0; i < slides.size(); i++) {
            final int idx = i;
            View dot = new View(this);
            dot.setBackground(AnimeTheme.pill(
                    i == 0 ? AnimeTheme.ACCENT : Color.parseColor("#66FFFFFF"), 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(i == 0 ? 20 : 5), dp(5));
            dlp.leftMargin = dp(4);
            dot.setOnClickListener(v -> {
                ctrl.goTo(idx, true);
                ctrl.resume();
            });
            dots.add(dot);
            dotRow.addView(dot, dlp);
        }
        FrameLayout.LayoutParams drLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        drLp.setMargins(0, 0, dp(14), dp(18));
        wrapper.addView(dotRow, drLp);

        // Border stroke drawn cleanly on top of clipped slides
        View strokeOverlay = new View(this);
        strokeOverlay.setBackground(AnimeTheme.roundRect(Color.TRANSPARENT, AnimeTheme.BORDER, dp(1), dp(14)));
        wrapper.addView(strokeOverlay, matchFrame());

        // Interactive horizontal swipe gesture with touch-intercept so ScrollView doesn't steal drags
        final int touchSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        final float[] downPos = new float[2];
        final float[] startTrackX = new float[1];
        final boolean[] dragging = new boolean[1];

        wrapper.setOnTouchListener((v, ev) -> {
            if (slides.size() <= 1) return false;
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downPos[0] = ev.getRawX();
                    downPos[1] = ev.getRawY();
                    startTrackX[0] = track.getTranslationX();
                    dragging[0] = false;
                    ctrl.onDragStart();
                    return false;
                case MotionEvent.ACTION_MOVE:
                    float dx = ev.getRawX() - downPos[0];
                    float dy = ev.getRawY() - downPos[1];
                    if (!dragging[0] && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                        dragging[0] = true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (dragging[0]) {
                        float minX = -(slides.size() - 1) * cardW;
                        float nextX = Math.max(minX - dp(24), Math.min(dp(24), startTrackX[0] + dx));
                        track.setTranslationX(nextX);
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.getParent().requestDisallowInterceptTouchEvent(false);
                    if (dragging[0]) {
                        float totalDx = ev.getRawX() - downPos[0];
                        ctrl.onDragEnd(totalDx);
                        dragging[0] = false;
                        return true;
                    }
                    ctrl.resume();
                    return false;
                default:
                    return false;
            }
        });

        activeBannerController = ctrl;
        return wrapper;
    }

    // ===================== F1. TERAKHIR DITONTON (4:3, 112dp, RED PROGRESS BAR) =====================

    private View buildContinueWatchingCarousel(List<AnimeStore.HistoryEntry> hist) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);
        LinearLayout r = row();
        r.setPadding(dp(16), 0, dp(16), 0);

        Map<String, AnimeStore.HistoryEntry> latest = new LinkedHashMap<>();
        for (AnimeStore.HistoryEntry h : hist) {
            if (h.animeId.isEmpty() || h.episodeId.isEmpty()) continue;
            if (!latest.containsKey(h.animeId)) latest.put(h.animeId, h);
            if (latest.size() >= 12) break;
        }

        int cardW = dp(112);
        int thumbH = dp(84); // exact 4:3 ratio

        int idx = 0;
        for (final AnimeStore.HistoryEntry h : latest.values()) {
            LinearLayout card = col();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (idx < latest.size() - 1) lp.rightMargin = dp(8);
            idx++;

            FrameLayout tb = new FrameLayout(this);
            tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), dp(10)));
            tb.setClipToOutline(true);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, h.poster);
            tb.addView(iv, matchFrame());

            View sc = new View(this);
            sc.setBackground(AnimeTheme.posterBottomScrim());
            tb.addView(sc, matchFrame());

            // Direct bold white Eps text (NO pill box)
            TextView epTv = text(h.displayEpLabel(), 11f, Color.WHITE, true);
            AnimeTheme.applyTabularNums(epTv);
            FrameLayout.LayoutParams epLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            epLp.setMargins(dp(7), 0, dp(6), dp(7));
            tb.addView(epTv, epLp);

            // Solid red 3dp progress bar stuck flush to bottom edge inside thumbnail
            FrameLayout track = new FrameLayout(this);
            track.setBackgroundColor(Color.parseColor("#4DFFFFFF"));
            View fill = new View(this);
            fill.setBackgroundColor(AnimeTheme.PROGRESS);
            int fillW = Math.max(dp(8), Math.round(cardW * h.progressRatio()));
            track.addView(fill, new FrameLayout.LayoutParams(fillW, ViewGroup.LayoutParams.MATCH_PARENT));
            tb.addView(track, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));

            card.addView(tb, new LinearLayout.LayoutParams(cardW, thumbH));

            TextView titleTv = text(h.animeTitle, 12f, Color.WHITE, false);
            titleTv.setMaxLines(1);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(titleTv, margins(match(), 0, 6, 0, 0));

            card.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
            AnimeTheme.applyPressScale(card);
            r.addView(card, lp);
        }

        hsv.addView(r);
        return hsv;
    }

    // ===================== F2. NEW UPDATE ANIME (3-COL GRID, 3:4 PORTRAIT) =====================

    private void addNewUpdateGrid(LinearLayout container, List<AnimeApi.AnimeItem> items) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.max(dp(88), (screenW - dp(32) - dp(16)) / 3);
        int imgH = Math.round(cardW * 4f / 3f);

        for (int i = 0; i < items.size(); i += 3) {
            LinearLayout r = row();
            for (int c = 0; c < 3; c++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c < 2) lp.rightMargin = dp(8);
                int idx = i + c;
                if (idx < items.size()) {
                    r.addView(buildNewUpdateCard(items.get(idx), imgH, idx < 6), lp);
                } else {
                    r.addView(new View(this), lp);
                }
            }
            container.addView(r, margins(match(), 0, 0, 0, 14));
        }
    }

    private View buildNewUpdateCard(AnimeApi.AnimeItem item, int imgH, boolean isNew) {
        LinearLayout card = col();

        FrameLayout pBox = new FrameLayout(this);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), dp(10)));
        pBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(img, item.poster);
        pBox.addView(img, matchFrame());

        View sc = new View(this);
        sc.setBackground(AnimeTheme.posterBottomScrim());
        pBox.addView(sc, matchFrame());

        // Optional blue "New" pill top-left
        if (isNew) {
            TextView newBadge = text("New", 10f, Color.WHITE, true);
            newBadge.setPadding(dp(6), dp(2), dp(6), dp(2));
            newBadge.setBackground(AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(6)));
            FrameLayout.LayoutParams nLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            nLp.setMargins(dp(6), dp(6), 0, 0);
            pBox.addView(newBadge, nLp);
        }

        // Top-right semi-transparent score pill
        if (!item.score.isEmpty()) {
            LinearLayout scPill = row();
            scPill.setGravity(Gravity.CENTER_VERTICAL);
            scPill.setPadding(dp(5), dp(2), dp(5), dp(2));
            scPill.setBackground(AnimeTheme.roundRect(Color.parseColor("#B8000000"), 0, 0, dp(6)));
            scPill.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                    margins(new LinearLayout.LayoutParams(dp(9), dp(9)), 0, 0, 3, 0));
            TextView sTv = text(item.score, 9.5f, Color.WHITE, true);
            AnimeTheme.applyTabularNums(sTv);
            scPill.addView(sTv);
            FrameLayout.LayoutParams srLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            srLp.setMargins(0, dp(6), dp(6), 0);
            pBox.addView(scPill, srLp);
        }

        // Bottom-left direct bold white Eps text
        String epText = !item.episodes.isEmpty() ? "Eps " + item.episodes : "Sub Indo";
        TextView epTv = text(epText, 11f, Color.WHITE, true);
        AnimeTheme.applyTabularNums(epTv);
        FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        eLp.setMargins(dp(8), 0, dp(6), dp(6));
        pBox.addView(epTv, eLp);

        card.addView(pBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, imgH));

        // Meta row: eye icon + release date / day (never fabricate fake view counts)
        LinearLayout metaRow = row();
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        metaRow.addView(new ShadowIconView(this, "eye", AnimeTheme.TEXT_SEC),
                margins(new LinearLayout.LayoutParams(dp(11), dp(11)), 0, 0, 4, 0));
        String metaInfo = !item.latestDate.isEmpty() ? item.latestDate
                : (!item.releaseDay.isEmpty() ? item.releaseDay : "Sub Indo");
        TextView metaTv = text(metaInfo, 11f, AnimeTheme.TEXT_SEC, false);
        metaTv.setSingleLine(true);
        metaTv.setEllipsize(TextUtils.TruncateAt.END);
        metaRow.addView(metaTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(metaRow, margins(match(), 0, 6, 0, 2));

        // 2-line white semibold title
        TextView titleTv = text(item.title, 12f, Color.WHITE, true);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setLineSpacing(0f, 1.15f);
        card.addView(titleTv, match());

        card.setOnClickListener(v -> openDetail(item.animeId));
        AnimeTheme.applyPressScale(card);
        return card;
    }

    // ===================== F3. BORDERLESS GENRES WRAP =====================

    private View buildBorderlessGenreWrap() {
        LinearLayout wrap = col();
        List<AnimeApi.GenreItem> source = new ArrayList<>();
        if (genresList != null && !genresList.isEmpty()) {
            source.addAll(genresList);
        } else {
            for (String g : DEFAULT_GENRES) {
                String slug = g.toLowerCase(Locale.US).replace(' ', '-');
                source.add(new AnimeApi.GenreItem(slug, g));
            }
        }

        int maxW = Math.max(dp(260), getResources().getDisplayMetrics().widthPixels - dp(32));
        LinearLayout currentRow = row();
        int used = 0;

        for (final AnimeApi.GenreItem g : source) {
            TextView tv = text(g.title, 13f, Color.parseColor("#E5E7EB"), true);
            tv.setPadding(0, dp(4), 0, dp(4));
            tv.setOnClickListener(v -> openCatalogOverlay(CAT_GENRE, g.genreId, g.title, false));
            AnimeTheme.applyPressScale(tv);

            int estW = dp(g.title.length() * 7.6f + 24);
            if (used > 0 && used + estW > maxW) {
                wrap.addView(currentRow, margins(match(), 0, 0, 0, 10));
                currentRow = row();
                used = 0;
            }
            LinearLayout.LayoutParams lp = wrap();
            lp.rightMargin = dp(22);
            currentRow.addView(tv, lp);
            used += estW;
        }
        if (currentRow.getChildCount() > 0) {
            wrap.addView(currentRow, match());
        }
        return wrap;
    }

    // ===================== F4. HOT ANIME — ASYMMETRIC BENTO CAROUSEL (300dp HEIGHT!) =====================

    private View buildHotBentoCarousel(List<AnimeApi.AnimeItem> items) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);

        LinearLayout strip = row();
        strip.setPadding(dp(16), 0, dp(16), 0);

        final int totalH = dp(300);
        final int gap = dp(8);
        final int halfH = (totalH - gap) / 2; // 146dp
        final int tallW = dp(176);
        final int stackW = dp(156);

        int i = 0;
        while (i < items.size()) {
            // Tall featured bento card (#1, #4, #7...)
            final AnimeApi.AnimeItem tallItem = items.get(i);
            View tallCard = buildBentoCard(tallItem, i + 1, tallW, totalH, true);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(tallW, totalH);
            if (i + 1 < items.size()) tLp.rightMargin = gap;
            strip.addView(tallCard, tLp);
            i++;

            // Stacked pair of 2 half-height cards (#2/#3, #5/#6, #8/#9...)
            if (i < items.size()) {
                LinearLayout pairCol = col();
                final AnimeApi.AnimeItem topItem = items.get(i);
                pairCol.addView(buildBentoCard(topItem, i + 1, stackW, halfH, false),
                        margins(new LinearLayout.LayoutParams(stackW, halfH), 0, 0, 0, i + 1 < items.size() ? 8 : 0));
                i++;

                if (i < items.size()) {
                    final AnimeApi.AnimeItem botItem = items.get(i);
                    pairCol.addView(buildBentoCard(botItem, i + 1, stackW, halfH, false),
                            new LinearLayout.LayoutParams(stackW, halfH));
                    i++;
                }

                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(stackW, totalH);
                if (i < items.size()) pLp.rightMargin = gap;
                strip.addView(pairCol, pLp);
            }
        }

        hsv.addView(strip);
        return hsv;
    }

    private View buildBentoCard(AnimeApi.AnimeItem item, int rank, int wPx, int hPx, boolean isTall) {
        FrameLayout card = new FrameLayout(this);
        card.setLayoutParams(new LinearLayout.LayoutParams(wPx, hPx));
        card.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), dp(12)));
        card.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(img, item.poster);
        card.addView(img, matchFrame());

        View scrim = new View(this);
        scrim.setBackground(AnimeTheme.bannerBottomScrim());
        card.addView(scrim, matchFrame());

        // Rank badge top-left (#1 Amber, #2 Silver, #3 Bronze, #4+ Dark)
        int rankBg = rank == 1 ? AnimeTheme.GOLD
                : rank == 2 ? Color.parseColor("#CBD5E1")
                : rank == 3 ? Color.parseColor("#EA580C")
                : Color.parseColor("#CC0B0D12");
        int rankFg = rank <= 2 ? Color.BLACK : Color.WHITE;
        TextView rk = text("#" + rank, isTall ? 11f : 10f, rankFg, true);
        AnimeTheme.applyTabularNums(rk);
        rk.setPadding(dp(7), dp(3), dp(7), dp(3));
        rk.setBackground(AnimeTheme.roundRect(rankBg, 0, 0, dp(6)));
        FrameLayout.LayoutParams rLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        rLp.setMargins(dp(8), dp(8), 0, 0);
        card.addView(rk, rLp);

        // Score top-right
        if (!item.score.isEmpty()) {
            LinearLayout scPill = row();
            scPill.setGravity(Gravity.CENTER_VERTICAL);
            scPill.setPadding(dp(5), dp(2), dp(5), dp(2));
            scPill.setBackground(AnimeTheme.roundRect(Color.parseColor("#B8000000"), 0, 0, dp(6)));
            scPill.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                    margins(new LinearLayout.LayoutParams(dp(9), dp(9)), 0, 0, 3, 0));
            TextView st = text(item.score, 9.5f, Color.WHITE, true);
            AnimeTheme.applyTabularNums(st);
            scPill.addView(st);
            FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            spLp.setMargins(0, dp(8), dp(8), 0);
            card.addView(scPill, spLp);
        }

        // Bottom info
        LinearLayout info = col();
        TextView title = text(item.title, isTall ? 14f : 11.8f, Color.WHITE, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0f, 1.12f);
        info.addView(title);

        String sub = (!item.episodes.isEmpty() ? item.episodes + " Eps" : "Sub Indo")
                + (!item.status.isEmpty() ? " • " + item.status : "");
        TextView subTv = text(sub, isTall ? 11f : 10f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(subTv);
        subTv.setSingleLine(true);
        info.addView(subTv, margins(wrap(), 0, 2, 0, 0));

        FrameLayout.LayoutParams iLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        iLp.setMargins(dp(10), 0, dp(10), dp(10));
        card.addView(info, iLp);

        card.setOnClickListener(v -> openDetail(item.animeId));
        AnimeTheme.applyPressScale(card);
        return card;
    }

    // ===================== F5. ANIME TAMAT SHOWCASE CAROUSEL =====================

    private View buildCompletedShowcaseCarousel(List<AnimeApi.AnimeItem> items) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        hsv.setClipToPadding(false);

        LinearLayout strip = row();
        strip.setPadding(dp(16), 0, dp(16), 0);
        int cardW = dp(128);
        int imgH = dp(176);

        for (int i = 0; i < items.size(); i++) {
            final AnimeApi.AnimeItem item = items.get(i);
            LinearLayout card = col();
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < items.size() - 1) lp.rightMargin = dp(10);

            FrameLayout pBox = new FrameLayout(this);
            pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), dp(10)));
            pBox.setClipToOutline(true);

            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(img, item.poster);
            pBox.addView(img, matchFrame());

            View sc = new View(this);
            sc.setBackground(AnimeTheme.posterBottomScrim());
            pBox.addView(sc, matchFrame());

            TextView badge = text("TAMAT", 9.5f, Color.BLACK, true);
            badge.setPadding(dp(6), dp(2), dp(6), dp(2));
            badge.setBackground(AnimeTheme.roundRect(AnimeTheme.GREEN, 0, 0, dp(5)));
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            bLp.setMargins(dp(6), dp(6), 0, 0);
            pBox.addView(badge, bLp);

            if (!item.score.isEmpty()) {
                LinearLayout scPill = row();
                scPill.setGravity(Gravity.CENTER_VERTICAL);
                scPill.setPadding(dp(5), dp(2), dp(5), dp(2));
                scPill.setBackground(AnimeTheme.roundRect(Color.parseColor("#B8000000"), 0, 0, dp(5)));
                scPill.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                        margins(new LinearLayout.LayoutParams(dp(9), dp(9)), 0, 0, 3, 0));
                TextView st = text(item.score, 9.5f, Color.WHITE, true);
                AnimeTheme.applyTabularNums(st);
                scPill.addView(st);
                FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
                spLp.setMargins(0, dp(6), dp(6), 0);
                pBox.addView(scPill, spLp);
            }

            if (!item.episodes.isEmpty()) {
                TextView ep = text(item.episodes + " Eps", 10.5f, Color.WHITE, true);
                AnimeTheme.applyTabularNums(ep);
                FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
                eLp.setMargins(dp(8), 0, dp(6), dp(6));
                pBox.addView(ep, eLp);
            }

            card.addView(pBox, new LinearLayout.LayoutParams(cardW, imgH));

            TextView title = text(item.title, 12f, Color.WHITE, true);
            title.setMaxLines(2);
            title.setEllipsize(TextUtils.TruncateAt.END);
            title.setLineSpacing(0f, 1.15f);
            card.addView(title, margins(match(), 0, 6, 0, 0));

            card.setOnClickListener(v -> openDetail(item.animeId));
            AnimeTheme.applyPressScale(card);
            strip.addView(card, lp);
        }
        hsv.addView(strip);
        return hsv;
    }

    // ===================== TAB 2: JADWAL (FIXED HEADER + CALENDAR + "+ HARI INI" FAB) =====================

    private View buildScheduleTab() {
        FrameLayout tabRoot = new FrameLayout(this);
        tabRoot.setBackgroundColor(AnimeTheme.BG);

        LinearLayout wrap = col();

        // [1] Fixed Header
        LinearLayout headerWrap = col();
        headerWrap.setBackgroundColor(AnimeTheme.BG);
        headerWrap.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(10));
        topHeaders.add(headerWrap);

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text("Jadwal Rilis", 20f, Color.WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout seg = row();
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
        schFilterAllBtn = text("Semua", 11.5f, Color.WHITE, true);
        schFilterFavBtn = text("Favorit", 11.5f, AnimeTheme.TEXT_SEC, true);
        schFilterAllBtn.setPadding(dp(13), dp(6), dp(13), dp(6));
        schFilterFavBtn.setPadding(dp(13), dp(6), dp(13), dp(6));
        schFilterAllBtn.setOnClickListener(v -> {
            scheduleFilter = "all";
            refreshScheduleFilterUi();
            renderScheduleList();
        });
        schFilterFavBtn.setOnClickListener(v -> {
            scheduleFilter = "fav";
            refreshScheduleFilterUi();
            renderScheduleList();
        });
        seg.addView(schFilterAllBtn);
        seg.addView(schFilterFavBtn);
        header.addView(seg, margins(wrap(), 0, 0, 8, 0));

        FrameLayout schRefreshBtn = iconCircle("refresh", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.BORDER, 32);
        schRefreshBtn.setContentDescription("Segarkan Jadwal");
        schRefreshBtn.setOnClickListener(v -> {
            toast("Memperbarui jadwal rilis...");
            loadSchedule(true);
        });
        header.addView(schRefreshBtn, new LinearLayout.LayoutParams(dp(32), dp(32)));

        headerWrap.addView(header, margins(match(), 0, 0, 0, 12));

        // 7-day strip inside fixed header (always visible immediately, even before/during fetch)
        scheduleDayStrip = row();
        renderScheduleStrip();
        headerWrap.addView(scheduleDayStrip, match());

        wrap.addView(headerWrap, match());
        wrap.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] Scrollable list
        scheduleSpinner = new ProgressBar(this);
        scheduleSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(28);
        wrap.addView(scheduleSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        scheduleList = col();
        scheduleList.setPadding(dp(16), dp(14), dp(16), dp(80));
        sv.addView(scheduleList, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        tabRoot.addView(wrap, matchFrame());

        // FAB "+ Hari ini" when user selects another day
        scheduleFab = text("+ Hari ini", 12.5f, Color.WHITE, true);
        scheduleFab.setPadding(dp(16), dp(10), dp(16), dp(10));
        scheduleFab.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            scheduleFab.setElevation(dp(6));
        }
        scheduleFab.setVisibility(View.GONE);
        scheduleFab.setOnClickListener(v -> {
            selectedDay = todayIndonesianDay();
            renderScheduleStrip();
            renderScheduleList();
        });
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, dp(16), dp(16));
        tabRoot.addView(scheduleFab, fabLp);

        refreshScheduleFilterUi();
        return tabRoot;
    }

    private void refreshScheduleFilterUi() {
        boolean all = "all".equals(scheduleFilter);
        schFilterAllBtn.setTextColor(all ? Color.WHITE : AnimeTheme.TEXT_SEC);
        schFilterAllBtn.setBackground(all ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        schFilterFavBtn.setTextColor(!all ? Color.WHITE : AnimeTheme.TEXT_SEC);
        schFilterFavBtn.setBackground(!all ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
    }

    private void loadSchedule(boolean force) {
        scheduleSpinner.setVisibility(View.VISIBLE);
        scheduleList.removeAllViews();
        renderScheduleStrip();
        exec.execute(() -> {
            try {
                List<AnimeApi.ScheduleDay> days = AnimeApi.fetchSchedule(force);
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleDays = days;
                    renderScheduleStrip();
                    renderScheduleList();
                });
            } catch (Exception e) {
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleList.addView(errorBox(e.getMessage(), () -> loadSchedule(true)));
                });
            }
        });
    }

    private void renderScheduleStrip() {
        scheduleDayStrip.removeAllViews();
        String today = todayIndonesianDay();
        Calendar cal = Calendar.getInstance();
        int todayDow = cal.get(Calendar.DAY_OF_WEEK) - 1;

        for (int i = 0; i < DAYS_ORDER.length; i++) {
            final String dayName = DAYS_ORDER[i];
            boolean active = dayName.equalsIgnoreCase(selectedDay);
            boolean isToday = dayName.equalsIgnoreCase(today);

            Calendar dCal = Calendar.getInstance();
            dCal.add(Calendar.DAY_OF_YEAR, i - todayDow);
            String dateNum = String.valueOf(dCal.get(Calendar.DAY_OF_MONTH));

            LinearLayout cell = col();
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(2), dp(8), dp(2), dp(8));
            cell.setBackground(active
                    ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(10))
                    : AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(10), 0x223B82F6));

            TextView dn = text(DAYS_SHORT[i], 10.5f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, active);
            TextView dt = text(dateNum, 13.5f, active ? Color.WHITE : (isToday ? AnimeTheme.GREEN : Color.WHITE), true);
            AnimeTheme.applyTabularNums(dt);
            cell.addView(dn);
            cell.addView(dt, margins(wrap(), 0, 2, 0, 2));

            View dot = new View(this);
            dot.setBackground(AnimeTheme.pill(isToday ? (active ? Color.WHITE : AnimeTheme.GREEN) : Color.TRANSPARENT, 0, 0));
            cell.addView(dot, new LinearLayout.LayoutParams(dp(4), dp(4)));

            cell.setOnClickListener(v -> {
                selectedDay = dayName;
                renderScheduleStrip();
                renderScheduleList();
            });
            scheduleDayStrip.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void renderScheduleList() {
        scheduleList.removeAllViews();
        if (scheduleDays == null || scheduleDays.isEmpty()) return;

        boolean isToday = selectedDay.equalsIgnoreCase(todayIndonesianDay());
        if (scheduleFab != null) {
            scheduleFab.setVisibility(isToday ? View.GONE : View.VISIBLE);
        }

        List<AnimeApi.AnimeItem> items = new ArrayList<>();
        for (AnimeApi.ScheduleDay d : scheduleDays) {
            if (d.day.equalsIgnoreCase(selectedDay)) {
                items.addAll(filterValidItems(d.items));
                break;
            }
        }
        if ("fav".equals(scheduleFilter)) {
            List<AnimeApi.AnimeItem> favOnly = new ArrayList<>();
            for (AnimeApi.AnimeItem it : items) {
                if (store.isFavorite(it.animeId)) favOnly.add(it);
            }
            items = favOnly;
        }

        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (isToday) {
            // Thin green vertical indicator for today's schedule
            View indicator = new View(this);
            indicator.setBackground(AnimeTheme.pill(AnimeTheme.GREEN, 0, 0));
            head.addView(indicator, margins(new LinearLayout.LayoutParams(dp(3), dp(18)), 0, 0, 8, 0));
        }
        head.addView(text(selectedDay, 17f, Color.WHITE, true), margins(wrap(), 0, 0, 8, 0));
        if (isToday) {
            TextView nowBadge = text("HARI INI", 10f, Color.BLACK, true);
            nowBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
            nowBadge.setBackground(AnimeTheme.pill(AnimeTheme.GREEN, 0, 0));
            head.addView(nowBadge);
        }
        head.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        TextView countTv = text(items.size() + " anime", 12f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(countTv);
        head.addView(countTv);
        scheduleList.addView(head, margins(match(), 0, 0, 0, 12));

        if (items.isEmpty()) {
            scheduleList.addView(emptyBox(
                    "fav".equals(scheduleFilter) ? "Belum ada favorit hari ini" : "Jadwal kosong",
                    "fav".equals(scheduleFilter)
                            ? "Simpan anime favorit agar jadwal rilisnya muncul di sini."
                            : "Tidak ada anime dijadwalkan untuk hari " + selectedDay + "."));
            return;
        }

        for (final AnimeApi.AnimeItem it : items) {
            LinearLayout card = row();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(10), dp(10), dp(12), dp(10));
            card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x223B82F6));

            if (isToday) {
                View gLine = new View(this);
                gLine.setBackground(AnimeTheme.pill(AnimeTheme.GREEN, 0, 0));
                card.addView(gLine, margins(new LinearLayout.LayoutParams(dp(3), dp(42)), 0, 0, 10, 0));
            }

            FrameLayout tb = new FrameLayout(this);
            tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(8)));
            tb.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, it.poster);
            tb.addView(iv, matchFrame());
            card.addView(tb, margins(new LinearLayout.LayoutParams(dp(48), dp(64)), 0, 0, 12, 0));

            LinearLayout info = col();
            TextView t1 = text(it.title, 13.5f, Color.WHITE, true);
            t1.setMaxLines(2);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t1);
            info.addView(text("Ongoing • Sub Indo", 11.5f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 4, 0, 0));
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            card.addView(new ShadowIconView(this, "chevron_right", AnimeTheme.DIM),
                    margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 8, 0, 0, 0));

            card.setOnClickListener(v -> openDetail(it.animeId));
            AnimeTheme.applyPressScale(card);
            scheduleList.addView(card, margins(match(), 0, 0, 0, 10));
        }
    }

    // ===================== TAB 3: RIWAYAT (FIXED HEADER + LANJUTKAN + SINGLE/MULTI) =====================

    private View buildHistoryTab() {
        LinearLayout wrap = col();
        wrap.setBackgroundColor(AnimeTheme.BG);

        // [1] Fixed Header
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(AnimeTheme.BG);
        header.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(12));
        topHeaders.add(header);

        header.addView(text("Riwayat", 20f, Color.WHITE, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout seg = row();
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
        histModeSingleBtn = text("Single", 11f, Color.WHITE, true);
        histModeMultiBtn = text("Multi", 11f, AnimeTheme.TEXT_SEC, true);
        histModeSingleBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        histModeMultiBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
        histModeSingleBtn.setOnClickListener(v -> {
            historyViewMode = "single";
            store.setHistoryViewMode("single");
            renderHistoryBody();
        });
        histModeMultiBtn.setOnClickListener(v -> {
            historyViewMode = "multi";
            store.setHistoryViewMode("multi");
            renderHistoryBody();
        });
        seg.addView(histModeSingleBtn);
        seg.addView(histModeMultiBtn);
        header.addView(seg, margins(wrap(), 0, 0, 8, 0));

        FrameLayout clearAll = iconCircle("trash", AnimeTheme.LIVE, AnimeTheme.LIVE_SOFT, 0, 34);
        clearAll.setOnClickListener(v -> confirmClearHistory());
        header.addView(clearAll, new LinearLayout.LayoutParams(dp(34), dp(34)));

        wrap.addView(header, match());
        wrap.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] Scrollable Body
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        historyBody = col();
        historyBody.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(historyBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderHistoryBody() {
        if (historyBody == null) return;
        boolean isSingle = "single".equals(historyViewMode);
        histModeSingleBtn.setTextColor(isSingle ? Color.WHITE : AnimeTheme.TEXT_SEC);
        histModeSingleBtn.setBackground(isSingle ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        histModeMultiBtn.setTextColor(!isSingle ? Color.WHITE : AnimeTheme.TEXT_SEC);
        histModeMultiBtn.setBackground(!isSingle ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);

        historyBody.removeAllViews();
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (hist.isEmpty()) {
            historyBody.addView(emptyBox("Belum ada riwayat", "Episode yang kamu tonton akan tampil otomatis di sini."));
            return;
        }

        // Featured LANJUTKAN banner card
        AnimeStore.HistoryEntry top = hist.get(0);
        FrameLayout banner = new FrameLayout(this);
        banner.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(14)));
        banner.setClipToOutline(true);

        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bg, top.poster);
        banner.addView(bg, matchFrame());

        View sc = new View(this);
        sc.setBackground(AnimeTheme.bannerLeftScrim());
        banner.addView(sc, matchFrame());

        LinearLayout bRow = row();
        bRow.setGravity(Gravity.CENTER_VERTICAL);
        bRow.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout bCol = col();

        TextView pill = text("LANJUTKAN", 10f, Color.WHITE, true);
        pill.setPadding(dp(8), dp(3), dp(8), dp(3));
        pill.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        bCol.addView(pill, margins(wrap(), 0, 0, 0, 6));

        TextView bTitle = text(top.animeTitle, 15.5f, Color.WHITE, true);
        bTitle.setMaxLines(1);
        bTitle.setEllipsize(TextUtils.TruncateAt.END);
        bCol.addView(bTitle);

        String sub = top.displayEpLabel();
        if (top.progressSec > 0 && top.durationSec > 0) {
            sub += " • " + AnimeTheme.formatTime(top.progressSec) + " / " + AnimeTheme.formatTime(top.durationSec);
        } else if (top.timestamp > 0) {
            sub += " • " + AnimeStore.formatClock(top.timestamp);
        }
        TextView subTv = text(sub, 11.5f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(subTv);
        bCol.addView(subTv, margins(wrap(), 0, 3, 0, 0));
        bRow.addView(bCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout playCircle = new FrameLayout(this);
        playCircle.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        playCircle.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
        bRow.addView(playCircle, margins(new LinearLayout.LayoutParams(dp(42), dp(42)), 10, 0, 0, 0));

        banner.addView(bRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        banner.setOnClickListener(v -> launchPlayer(top.episodeId, top.animeId, top.animeTitle, top.poster, top.episodeTitle));
        AnimeTheme.applyPressScale(banner);
        historyBody.addView(banner, margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(122)), 0, 0, 0, 18));

        Map<String, List<AnimeStore.HistoryEntry>> groups = new LinkedHashMap<>();
        for (AnimeStore.HistoryEntry h : hist) {
            String key = AnimeStore.formatDateGroup(h.timestamp);
            if (!groups.containsKey(key)) groups.put(key, new ArrayList<>());
            groups.get(key).add(h);
        }

        for (Map.Entry<String, List<AnimeStore.HistoryEntry>> ge : groups.entrySet()) {
            historyBody.addView(text(ge.getKey(), 11f, AnimeTheme.DIM, true), margins(wrap(), 0, 4, 0, 8));
            if (isSingle) {
                for (AnimeStore.HistoryEntry h : ge.getValue()) {
                    historyBody.addView(buildHistorySingleCard(h), margins(match(), 0, 0, 0, 10));
                }
            } else {
                Map<String, List<AnimeStore.HistoryEntry>> byAnime = new LinkedHashMap<>();
                for (AnimeStore.HistoryEntry h : ge.getValue()) {
                    if (!byAnime.containsKey(h.animeId)) byAnime.put(h.animeId, new ArrayList<>());
                    byAnime.get(h.animeId).add(h);
                }
                for (List<AnimeStore.HistoryEntry> epGroup : byAnime.values()) {
                    historyBody.addView(buildHistoryMultiCard(epGroup), margins(match(), 0, 0, 0, 10));
                }
            }
        }
    }

    private View buildHistorySingleCard(final AnimeStore.HistoryEntry h) {
        LinearLayout card = row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(10), dp(10));
        card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x223B82F6));

        FrameLayout tb = new FrameLayout(this);
        tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(8)));
        tb.setClipToOutline(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(iv, h.poster);
        tb.addView(iv, matchFrame());
        card.addView(tb, margins(new LinearLayout.LayoutParams(dp(56), dp(72)), 0, 0, 12, 0));

        LinearLayout info = col();
        TextView t1 = text(h.animeTitle, 13.5f, Color.WHITE, true);
        t1.setMaxLines(1);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t1);

        LinearLayout meta = row();
        meta.setGravity(Gravity.CENTER_VERTICAL);
        TextView epTv = text(h.displayEpLabel(), 11.5f, AnimeTheme.ACCENT_LIGHT, true);
        AnimeTheme.applyTabularNums(epTv);
        meta.addView(epTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String rightTime = h.progressSec > 0 && h.durationSec > 0
                ? AnimeTheme.formatTime(h.progressSec) + " / " + AnimeTheme.formatTime(h.durationSec)
                : AnimeStore.formatClock(h.timestamp);
        TextView tmTv = text(rightTime, 11f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(tmTv);
        meta.addView(tmTv);
        info.addView(meta, margins(match(), 0, 4, 0, 8));

        FrameLayout track = new FrameLayout(this);
        track.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, 0, 0));
        LinearLayout progRow = row();
        View fill = new View(this);
        fill.setBackground(AnimeTheme.pill(AnimeTheme.PROGRESS, 0, 0));
        progRow.addView(fill, new LinearLayout.LayoutParams(0, dp(3), h.progressRatio()));
        progRow.addView(new View(this), new LinearLayout.LayoutParams(0, dp(3), Math.max(0.01f, 1f - h.progressRatio())));
        track.addView(progRow, matchFrame());
        info.addView(track, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout delBtn = iconCircle("close", AnimeTheme.DIM, Color.TRANSPARENT, 0, 28);
        delBtn.setOnClickListener(v -> {
            store.removeHistoryByEpisode(h.episodeId);
            renderHistoryBody();
        });
        card.addView(delBtn, margins(new LinearLayout.LayoutParams(dp(28), dp(28)), 4, 0, 0, 0));

        card.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
        AnimeTheme.applyPressScale(card);
        return card;
    }

    private View buildHistoryMultiCard(List<AnimeStore.HistoryEntry> epGroup) {
        final AnimeStore.HistoryEntry first = epGroup.get(0);
        LinearLayout card = row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(10), dp(10), dp(12), dp(10));
        card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x223B82F6));

        FrameLayout tb = new FrameLayout(this);
        tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(8)));
        tb.setClipToOutline(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(iv, first.poster);
        tb.addView(iv, matchFrame());
        card.addView(tb, margins(new LinearLayout.LayoutParams(dp(56), dp(72)), 0, 0, 12, 0));

        LinearLayout info = col();
        TextView t1 = text(first.animeTitle, 13.5f, Color.WHITE, true);
        t1.setMaxLines(1);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t1, margins(match(), 0, 0, 0, 8));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout epRow = row();
        for (final AnimeStore.HistoryEntry h : epGroup) {
            TextView epPill = text(h.displayEpLabel(), 11f, Color.WHITE, true);
            AnimeTheme.applyTabularNums(epPill);
            epPill.setPadding(dp(10), dp(5), dp(10), dp(5));
            epPill.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), dp(7), 0x333B82F6));
            epPill.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
            epRow.addView(epPill, margins(wrap(), 0, 0, 6, 0));
        }
        hsv.addView(epRow);
        info.addView(hsv, match());

        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.setOnClickListener(v -> openDetail(first.animeId));
        return card;
    }

    private void confirmClearHistory() {
        if (store.getHistory().isEmpty()) {
            toast("Riwayat sudah kosong");
            return;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Hapus Semua Riwayat?")
                .setMessage("Semua riwayat tonton dan progres episode akan dihapus dari perangkat.")
                .setPositiveButton("Hapus", (d, w) -> {
                    store.clearHistory();
                    renderHistoryBody();
                    refreshSettingsValues();
                    toast("Riwayat dibersihkan");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ===================== TAB 4: SUBSCRIBED (BOOKMARKS) =====================

    private View buildSubscribedTab() {
        LinearLayout wrap = col();
        wrap.setBackgroundColor(AnimeTheme.BG);

        // [1] Fixed Header
        LinearLayout headerWrap = col();
        headerWrap.setBackgroundColor(AnimeTheme.BG);
        headerWrap.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(10));
        topHeaders.add(headerWrap);

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout hc = col();
        hc.addView(text("Subscribed", 20f, Color.WHITE, true));
        colSummaryText = text("0 anime tersimpan", 12f, AnimeTheme.TEXT_SEC, false);
        AnimeTheme.applyTabularNums(colSummaryText);
        hc.addView(colSummaryText, margins(wrap(), 0, 2, 0, 0));
        header.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        colSortBtn = headerPillButton("Urut: Terbaru", v -> {
            if ("recent".equals(collectionSort)) collectionSort = "title";
            else if ("title".equals(collectionSort)) collectionSort = "score";
            else collectionSort = "recent";
            renderSubscribedBody();
        });
        header.addView(colSortBtn);
        headerWrap.addView(header, margins(match(), 0, 0, 0, 10));

        colFilterBar = row();
        headerWrap.addView(colFilterBar, match());

        wrap.addView(headerWrap, match());
        wrap.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] Scrollable Body
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        collectionBody = col();
        collectionBody.setPadding(dp(16), dp(14), dp(16), dp(24));
        sv.addView(collectionBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderSubscribedBody() {
        if (collectionBody == null) return;
        List<AnimeApi.AnimeItem> all = filterValidItems(store.getFavorites());
        List<AnimeApi.AnimeItem> ongoing = new ArrayList<>();
        List<AnimeApi.AnimeItem> completed = new ArrayList<>();
        for (AnimeApi.AnimeItem it : all) {
            if ("Completed".equalsIgnoreCase(it.status)) completed.add(it);
            else ongoing.add(it);
        }

        colSummaryText.setText(all.size() + " anime tersimpan • " + ongoing.size() + " ongoing");
        colSortBtn.setText("title".equals(collectionSort) ? "Urut: A-Z"
                : "score".equals(collectionSort) ? "Urut: Rating" : "Urut: Terbaru");

        colFilterBar.removeAllViews();
        addColFilterPill("Semua " + all.size(), "all");
        addColFilterPill("Ongoing " + ongoing.size(), "ongoing");
        addColFilterPill("Tamat " + completed.size(), "completed");

        collectionBody.removeAllViews();
        if (all.isEmpty()) {
            collectionBody.addView(emptyBox("Belum ada anime tersimpan", "Ketuk + Simpan di banner atau halaman detail anime."));
            return;
        }

        sortItems(ongoing);
        sortItems(completed);

        if (("all".equals(collectionFilter) || "ongoing".equals(collectionFilter)) && !ongoing.isEmpty()) {
            collectionBody.addView(text("ONGOING (" + ongoing.size() + ")", 11f, AnimeTheme.DIM, true),
                    margins(wrap(), 0, 0, 0, 10));
            addNewUpdateGrid(collectionBody, ongoing);
        }
        if (("all".equals(collectionFilter) || "completed".equals(collectionFilter)) && !completed.isEmpty()) {
            collectionBody.addView(text("TAMAT (" + completed.size() + ")", 11f, AnimeTheme.DIM, true),
                    margins(wrap(), 0, 6, 0, 10));
            addNewUpdateGrid(collectionBody, completed);
        }
    }

    private void addColFilterPill(String label, String key) {
        boolean active = key.equals(collectionFilter);
        TextView tv = text(label, 12f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
        AnimeTheme.applyTabularNums(tv);
        tv.setPadding(dp(12), dp(6), dp(12), dp(6));
        tv.setBackground(active
                ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                : AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
        tv.setOnClickListener(v -> {
            collectionFilter = key;
            renderSubscribedBody();
        });
        colFilterBar.addView(tv, margins(wrap(), 0, 0, 8, 0));
    }

    // ===================== TAB 5: PENGATURAN (PURE STREAMING SETTINGS, NO LOGIN/PREMIUM) =====================

    private View buildSettingsTab() {
        LinearLayout wrap = col();
        wrap.setBackgroundColor(AnimeTheme.BG);

        // [1] Fixed Header
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(AnimeTheme.BG);
        header.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(12));
        topHeaders.add(header);
        header.addView(text("Pengaturan", 20f, Color.WHITE, true));
        wrap.addView(header, match());
        wrap.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] Scrollable Body
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout body = col();
        body.setPadding(dp(16), dp(14), dp(16), dp(24));

        body.addView(text("Pemutaran Video", 12f, AnimeTheme.DIM, true), margins(wrap(), 2, 0, 0, 8));

        LinearLayout qRow = settingActionRow("sliders", AnimeTheme.ACCENT,
                "Kualitas Default", "Resolusi awal saat membuka episode (360P - 1080P)",
                store.getDefaultQuality(), v -> showQualityDialog());
        setQualityVal = (TextView) qRow.getTag();
        body.addView(qRow, margins(match(), 0, 0, 0, 10));

        body.addView(settingToggleRow("skip_next", AnimeTheme.GREEN,
                "Auto-Next Episode", "Lanjut otomatis ke episode berikutnya",
                store.isAutoNext(), enabled -> store.setAutoNext(enabled)), margins(match(), 0, 0, 0, 10));

        LinearLayout sRow = settingActionRow("fast_forward", AnimeTheme.GOLD,
                "Durasi Skip Intro", "Lompat cepat saat menekan Skip OP",
                store.getSkipIntroSec() + " dtk", v -> showSkipSecDialog());
        setSkipVal = (TextView) sRow.getTag();
        body.addView(sRow, margins(match(), 0, 0, 0, 10));

        LinearLayout spRow = settingActionRow("gauge", AnimeTheme.TEXT_SEC,
                "Kecepatan Putar", "Kecepatan default video player",
                formatSpeed(store.getPlaybackSpeed()), v -> showSpeedDialog());
        setSpeedVal = (TextView) spRow.getTag();
        body.addView(spRow, margins(match(), 0, 0, 0, 20));

        body.addView(text("Data Lokal", 12f, AnimeTheme.DIM, true), margins(wrap(), 2, 0, 0, 8));

        LinearLayout hRow = settingActionRow("trash", AnimeTheme.LIVE,
                "Hapus Riwayat Tonton", "Bersihkan riwayat dan progres episode",
                store.getHistory().size() + " item", v -> confirmClearHistory());
        setHistoryCountVal = (TextView) hRow.getTag();
        body.addView(hRow, margins(match(), 0, 0, 0, 10));

        body.addView(settingActionRow("refresh", AnimeTheme.TEXT_SEC,
                "Segarkan Katalog & Jadwal", "Server aktif: " + AnimeApi.getActiveSourceName() + " (auto-fallback)",
                "Refresh", v -> {
                    AnimeApi.clearCache();
                    scheduleDays = null;
                    homeData = null;
                    ongoingItems.clear();
                    completedItems.clear();
                    toast("Cache disegarkan, memuat ulang server...");
                    loadHome(true);
                }), margins(match(), 0, 0, 0, 22));

        // Return to Shadow Tools
        LinearLayout backHome = row();
        backHome.setGravity(Gravity.CENTER_VERTICAL);
        backHome.setPadding(dp(14), dp(14), dp(14), dp(14));
        backHome.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x22EF4444));
        backHome.addView(new ShadowIconView(this, "arrow_left", AnimeTheme.TEXT_SEC),
                margins(new LinearLayout.LayoutParams(dp(18), dp(18)), 0, 0, 12, 0));
        LinearLayout bhCol = col();
        bhCol.addView(text("Kembali ke Shadow Tools", 13.5f, Color.WHITE, true));
        bhCol.addView(text("Keluar dari modul streaming anime", 11.5f, AnimeTheme.TEXT_SEC, false));
        backHome.addView(bhCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        backHome.setOnClickListener(v -> backToShadowHome());
        body.addView(backHome, match());

        sv.addView(body, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void refreshSettingsValues() {
        if (setQualityVal != null) setQualityVal.setText(store.getDefaultQuality());
        if (setSkipVal != null) setSkipVal.setText(store.getSkipIntroSec() + " dtk");
        if (setSpeedVal != null) setSpeedVal.setText(formatSpeed(store.getPlaybackSpeed()));
        if (setHistoryCountVal != null) setHistoryCountVal.setText(store.getHistory().size() + " item");
    }

    // ===================== CATALOG / SEARCH / GENRE OVERLAY (HIDES BOTTOM NAV) =====================

    private void buildCatalogOverlayContent() {
        LinearLayout shell = col();
        shell.setBackgroundColor(AnimeTheme.BG);

        // [1] Fixed Header
        LinearLayout headerWrap = col();
        headerWrap.setBackgroundColor(AnimeTheme.BG);
        headerWrap.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(10));
        catalogTopHeader = headerWrap;
        topHeaders.add(headerWrap);

        LinearLayout searchRow = row();
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout backBtn = iconCircle("arrow_left", Color.WHITE, AnimeTheme.SURFACE_2, AnimeTheme.BORDER, 38);
        backBtn.setOnClickListener(v -> closeCatalogOverlay());
        searchRow.addView(backBtn, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 10, 0));

        LinearLayout searchBar = row();
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(12), dp(2), dp(5), dp(2));
        searchBar.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
        searchBar.addView(new ShadowIconView(this, "search", AnimeTheme.TEXT_SEC),
                margins(new LinearLayout.LayoutParams(dp(15), dp(15)), 0, 0, 8, 0));

        catalogSearchInput = new EditText(this);
        catalogSearchInput.setHint("Cari judul anime...");
        catalogSearchInput.setHintTextColor(AnimeTheme.DIM);
        catalogSearchInput.setTextColor(Color.WHITE);
        catalogSearchInput.setTextSize(13f);
        catalogSearchInput.setBackground(null);
        catalogSearchInput.setSingleLine(true);
        catalogSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        catalogSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runCatalogSearch(catalogSearchInput.getText().toString());
                return true;
            }
            return false;
        });
        searchBar.addView(catalogSearchInput, new LinearLayout.LayoutParams(0, dp(36), 1f));

        catalogClearBtn = new FrameLayout(this);
        catalogClearBtn.setVisibility(View.GONE);
        catalogClearBtn.addView(new ShadowIconView(this, "close", AnimeTheme.TEXT_SEC),
                new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
        catalogClearBtn.setOnClickListener(v -> {
            catalogSearchInput.setText("");
            catalogMode = CAT_ONGOING;
            refreshCatalogModeUi();
            if (ongoingItems.isEmpty()) loadCatalogOngoing(true);
            else renderCatalogGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", true);
        });
        searchBar.addView(catalogClearBtn, margins(new LinearLayout.LayoutParams(dp(28), dp(28)), 2, 0, 4, 0));

        catalogSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                catalogClearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        TextView goBtn = text("Cari", 12f, Color.WHITE, true);
        goBtn.setPadding(dp(13), dp(6), dp(13), dp(6));
        goBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        goBtn.setOnClickListener(v -> runCatalogSearch(catalogSearchInput.getText().toString()));
        searchBar.addView(goBtn);

        searchRow.addView(searchBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerWrap.addView(searchRow, margins(match(), 0, 0, 0, 10));

        // Mode tabs (Ongoing / Tamat / Genre)
        catalogModeBar = row();
        catalogModeBar.setPadding(dp(3), dp(3), dp(3), dp(3));
        catalogModeBar.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
        headerWrap.addView(catalogModeBar, match());

        shell.addView(headerWrap, match());
        shell.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // Optional Genre horizontal strip
        catalogGenreScroll = new HorizontalScrollView(this);
        catalogGenreScroll.setHorizontalScrollBarEnabled(false);
        catalogGenreScroll.setClipToPadding(false);
        catalogGenreBox = row();
        catalogGenreBox.setPadding(dp(16), dp(10), dp(16), dp(6));
        catalogGenreScroll.addView(catalogGenreBox);
        shell.addView(catalogGenreScroll, match());

        catalogStatus = text("", 12f, AnimeTheme.TEXT_SEC, false);
        shell.addView(catalogStatus, margins(match(), 16, 10, 16, 6));

        catalogSpinner = new ProgressBar(this);
        catalogSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(20);
        shell.addView(catalogSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout body = col();
        body.setPadding(dp(16), dp(4), dp(16), dp(28));

        catalogGrid = col();
        body.addView(catalogGrid, match());

        catalogLoadMoreBtn = text("Muat Lebih Banyak", 13f, Color.WHITE, true);
        catalogLoadMoreBtn.setGravity(Gravity.CENTER);
        catalogLoadMoreBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        catalogLoadMoreBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
        catalogLoadMoreBtn.setVisibility(View.GONE);
        catalogLoadMoreBtn.setOnClickListener(v -> {
            if (CAT_ONGOING.equals(catalogMode)) loadCatalogOngoing(false);
            else if (CAT_COMPLETED.equals(catalogMode)) loadCatalogCompleted(false);
            else if (CAT_GENRE.equals(catalogMode) && !activeGenreSlug.isEmpty())
                loadCatalogGenrePage(activeGenreSlug, activeGenreLabel, false);
        });
        body.addView(catalogLoadMoreBtn, margins(match(), 0, 8, 0, 4));

        sv.addView(body, match());
        shell.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        catalogOverlay.addView(shell, matchFrame());
    }

    private void openCatalogOverlay(String mode, String genreSlug, String genreLabel, boolean focusSearch) {
        catalogMode = mode;
        if (!genreSlug.isEmpty()) {
            activeGenreSlug = genreSlug;
            activeGenreLabel = genreLabel;
        }
        catalogOverlay.setVisibility(View.VISIBLE);
        AnimeTheme.animateEnter(catalogOverlay, 0f, 16f, 200L);
        syncBottomNavVisibility();
        refreshCatalogModeUi();

        if (CAT_SEARCH.equals(mode)) {
            catalogStatus.setText("Ketik judul anime lalu tekan Cari.");
            catalogGrid.removeAllViews();
            catalogLoadMoreBtn.setVisibility(View.GONE);
        } else if (CAT_ONGOING.equals(mode)) {
            if (ongoingItems.isEmpty()) loadCatalogOngoing(true);
            else renderCatalogGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", true);
        } else if (CAT_COMPLETED.equals(mode)) {
            if (completedItems.isEmpty()) loadCatalogCompleted(true);
            else renderCatalogGrid(completedItems, "Peringkat & Tamat • " + completedItems.size() + " anime", true);
        } else if (CAT_GENRE.equals(mode)) {
            if (genresList == null || genresList.isEmpty()) {
                loadCatalogGenresThenFetch();
            } else {
                renderCatalogGenreChips();
                if (!activeGenreSlug.isEmpty()) {
                    loadCatalogGenrePage(activeGenreSlug, activeGenreLabel, true);
                } else {
                    activeGenreSlug = genresList.get(0).genreId;
                    activeGenreLabel = genresList.get(0).title;
                    renderCatalogGenreChips();
                    loadCatalogGenrePage(activeGenreSlug, activeGenreLabel, true);
                }
            }
        }

        if (focusSearch && catalogSearchInput != null) {
            main.postDelayed(() -> {
                catalogSearchInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(catalogSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }, 180L);
        }
    }

    private void closeCatalogOverlay() {
        hideKeyboard();
        catalogOverlay.animate().cancel();
        catalogOverlay.animate().alpha(0f).translationY(dp(16)).setDuration(170L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    catalogOverlay.setVisibility(View.GONE);
                    catalogOverlay.setAlpha(1f);
                    catalogOverlay.setTranslationY(0f);
                    syncBottomNavVisibility();
                }).start();
    }

    private void refreshCatalogModeUi() {
        catalogModeBar.removeAllViews();
        addCatalogModeTab("Ongoing", CAT_ONGOING);
        addCatalogModeTab("Tamat", CAT_COMPLETED);
        addCatalogModeTab("Genre", CAT_GENRE);
        catalogGenreScroll.setVisibility(CAT_GENRE.equals(catalogMode) ? View.VISIBLE : View.GONE);
    }

    private void addCatalogModeTab(String label, String mode) {
        boolean active = mode.equals(catalogMode);
        TextView tv = text(label, 12f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(7), 0, dp(7));
        tv.setBackground(active ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        tv.setOnClickListener(v -> {
            catalogMode = mode;
            refreshCatalogModeUi();
            if (CAT_ONGOING.equals(mode)) {
                if (ongoingItems.isEmpty()) loadCatalogOngoing(true);
                else renderCatalogGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", true);
            } else if (CAT_COMPLETED.equals(mode)) {
                if (completedItems.isEmpty()) loadCatalogCompleted(true);
                else renderCatalogGrid(completedItems, "Peringkat & Tamat • " + completedItems.size() + " anime", true);
            } else if (CAT_GENRE.equals(mode)) {
                if (genresList == null || genresList.isEmpty()) loadCatalogGenresThenFetch();
                else {
                    renderCatalogGenreChips();
                    if (!activeGenreSlug.isEmpty()) loadCatalogGenrePage(activeGenreSlug, activeGenreLabel, true);
                }
            }
        });
        catalogModeBar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void loadCatalogOngoing(boolean reset) {
        if (reset) {
            ongoingPage = 1;
            ongoingItems.clear();
            catalogGrid.removeAllViews();
        } else ongoingPage++;
        catalogSpinner.setVisibility(View.VISIBLE);
        catalogLoadMoreBtn.setVisibility(View.GONE);
        catalogStatus.setText("Memuat anime ongoing...");
        int target = ongoingPage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = filterValidItems(AnimeApi.fetchOngoing(target));
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    ongoingItems.addAll(res);
                    renderCatalogGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    catalogStatus.setText("Gagal memuat ongoing.");
                    if (ongoingItems.isEmpty()) catalogGrid.addView(errorBox(e.getMessage(), () -> loadCatalogOngoing(true)));
                });
            }
        });
    }

    private void loadCatalogCompleted(boolean reset) {
        if (reset) {
            completedPage = 1;
            completedItems.clear();
            catalogGrid.removeAllViews();
        } else completedPage++;
        catalogSpinner.setVisibility(View.VISIBLE);
        catalogLoadMoreBtn.setVisibility(View.GONE);
        catalogStatus.setText("Memuat anime tamat...");
        int target = completedPage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = filterValidItems(AnimeApi.fetchCompleted(target));
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    completedItems.addAll(res);
                    renderCatalogGrid(completedItems, "Peringkat & Tamat • " + completedItems.size() + " anime", !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    catalogStatus.setText("Gagal memuat anime tamat.");
                    if (completedItems.isEmpty()) catalogGrid.addView(errorBox(e.getMessage(), () -> loadCatalogCompleted(true)));
                });
            }
        });
    }

    private void loadCatalogGenresThenFetch() {
        catalogSpinner.setVisibility(View.VISIBLE);
        exec.execute(() -> {
            try {
                List<AnimeApi.GenreItem> gs = AnimeApi.fetchGenres();
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    genresList = gs;
                    renderCatalogGenreChips();
                    if (activeGenreSlug.isEmpty() && !gs.isEmpty()) {
                        activeGenreSlug = gs.get(0).genreId;
                        activeGenreLabel = gs.get(0).title;
                    }
                    if (!activeGenreSlug.isEmpty()) {
                        renderCatalogGenreChips();
                        loadCatalogGenrePage(activeGenreSlug, activeGenreLabel, true);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    catalogStatus.setText("Gagal memuat daftar genre.");
                });
            }
        });
    }

    private void renderCatalogGenreChips() {
        catalogGenreBox.removeAllViews();
        if (genresList == null) return;
        for (final AnimeApi.GenreItem g : genresList) {
            boolean active = g.genreId.equals(activeGenreSlug);
            TextView chip = text(g.title, 12f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
            chip.setOnClickListener(v -> {
                activeGenreSlug = g.genreId;
                activeGenreLabel = g.title;
                renderCatalogGenreChips();
                loadCatalogGenrePage(g.genreId, g.title, true);
            });
            catalogGenreBox.addView(chip, margins(wrap(), 0, 0, 8, 0));
        }
    }

    private void loadCatalogGenrePage(String slug, String label, boolean reset) {
        if (reset) {
            genrePage = 1;
            genreItems.clear();
            catalogGrid.removeAllViews();
        } else genrePage++;
        catalogSpinner.setVisibility(View.VISIBLE);
        catalogLoadMoreBtn.setVisibility(View.GONE);
        catalogStatus.setText("Memuat genre " + label + "...");
        int target = genrePage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = filterValidItems(AnimeApi.fetchByGenre(slug, target));
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    genreItems.addAll(res);
                    renderCatalogGrid(genreItems, "Genre " + label + " • " + genreItems.size() + " anime", !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    catalogStatus.setText("Gagal memuat genre.");
                    if (genreItems.isEmpty()) catalogGrid.addView(errorBox(e.getMessage(), () -> loadCatalogGenrePage(slug, label, true)));
                });
            }
        });
    }

    private void runCatalogSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            toast("Masukkan judul anime terlebih dahulu");
            return;
        }
        hideKeyboard();
        catalogMode = CAT_SEARCH;
        refreshCatalogModeUi();
        catalogSpinner.setVisibility(View.VISIBLE);
        catalogLoadMoreBtn.setVisibility(View.GONE);
        catalogGrid.removeAllViews();
        catalogStatus.setText("Mencari \"" + q + "\"...");

        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = filterValidItems(AnimeApi.search(q));
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    renderCatalogGrid(res,
                            res.isEmpty() ? "Tidak ditemukan hasil untuk \"" + q + "\""
                                    : "Hasil \"" + q + "\" (" + res.size() + ")",
                            false);
                });
            } catch (Exception e) {
                main.post(() -> {
                    catalogSpinner.setVisibility(View.GONE);
                    catalogStatus.setText("Gagal mencari.");
                    catalogGrid.addView(errorBox(e.getMessage(), () -> runCatalogSearch(q)));
                });
            }
        });
    }

    private void renderCatalogGrid(List<AnimeApi.AnimeItem> items, String status, boolean canLoadMore) {
        catalogStatus.setText(status);
        catalogGrid.removeAllViews();
        if (items.isEmpty()) {
            catalogGrid.addView(emptyBox("Tidak ada anime", "Coba kata kunci atau filter lain."));
            catalogLoadMoreBtn.setVisibility(View.GONE);
            return;
        }
        addNewUpdateGrid(catalogGrid, items);
        catalogLoadMoreBtn.setVisibility(canLoadMore ? View.VISIBLE : View.GONE);
    }

    // ===================== DETAIL ANIME OVERLAY (ELEVATED, BOTTOM NAV HIDDEN, SAFE HEADER) =====================

    private void openDetail(String animeId) {
        if (animeId == null || animeId.trim().isEmpty()) {
            toast("ID anime tidak valid");
            return;
        }
        episodesReversed = false;
        openDetailData = null;
        detailOverlay.removeAllViews();
        detailOverlay.setVisibility(View.VISIBLE);
        AnimeTheme.animateEnter(detailOverlay, 0f, 18f, 220L);
        syncBottomNavVisibility();

        LinearLayout shell = col();
        shell.setBackgroundColor(AnimeTheme.BG);
        shell.addView(fixedDetailHeader("Detail Anime"), match());
        shell.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());
        shell.addView(loadingBox("Memuat detail & daftar episode..."), margins(match(), 16, 48, 16, 16));
        detailOverlay.addView(shell, matchFrame());

        AnimeApi.AnimeDetail cached = AnimeApi.getCachedDetail(animeId);
        if (cached != null) {
            openDetailData = cached;
            renderDetail(cached, false);
            return;
        }

        exec.execute(() -> {
            try {
                AnimeApi.AnimeDetail d = AnimeApi.fetchAnimeDetail(animeId);
                main.post(() -> {
                    openDetailData = d;
                    if (detailOverlay.getVisibility() == View.VISIBLE) {
                        renderDetail(d, true);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (detailOverlay.getVisibility() != View.VISIBLE) return;
                    detailOverlay.removeAllViews();
                    LinearLayout err = col();
                    err.setBackgroundColor(AnimeTheme.BG);
                    err.addView(fixedDetailHeader("Detail Anime"), match());
                    err.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());
                    err.addView(errorBox(e.getMessage(), () -> openDetail(animeId)), margins(match(), 16, 24, 16, 16));
                    detailOverlay.addView(err, matchFrame());
                });
            }
        });
    }

    private void closeDetail() {
        detailOverlay.animate().cancel();
        detailOverlay.animate().alpha(0f).translationY(dp(20)).setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    detailOverlay.setVisibility(View.GONE);
                    detailOverlay.removeAllViews();
                    detailOverlay.setAlpha(1f);
                    detailOverlay.setTranslationY(0f);
                    openDetailData = null;
                    syncBottomNavVisibility();
                }).start();
    }

    private View fixedDetailHeader(String title) {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(AnimeTheme.BG);
        bar.setPadding(dp(16), safeTopPaddingPx(), dp(16), dp(12));

        FrameLayout back = iconCircle("arrow_left", Color.WHITE, AnimeTheme.SURFACE_2, AnimeTheme.BORDER, 38);
        back.setOnClickListener(v -> closeDetail());
        bar.addView(back, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));

        TextView tv = text(title, 16f, Color.WHITE, true);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    private void renderDetail(final AnimeApi.AnimeDetail d, boolean animate) {
        detailOverlay.removeAllViews();
        LinearLayout shell = col();
        shell.setBackgroundColor(AnimeTheme.BG);

        // [1] Fixed opaque header with safe-area padding (never bleeds behind status bar clock!)
        shell.addView(fixedDetailHeader(d.title), match());
        shell.addView(hairlineDivider(AnimeTheme.BORDER_SOFT), match());

        // [2] Clipped scrollable body
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipToPadding(false);
        LinearLayout body = col();
        body.setPadding(0, 0, 0, dp(32));

        final AnimeApi.AnimeItem itemForFav = new AnimeApi.AnimeItem(
                d.animeId, d.title, d.poster, d.episodes, d.score, "", "", d.status);

        // Backdrop banner
        FrameLayout banner = new FrameLayout(this);
        banner.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bg, d.poster);
        banner.addView(bg, matchFrame());
        View sc = new View(this);
        sc.setBackground(AnimeTheme.detailScrim());
        banner.addView(sc, matchFrame());
        body.addView(banner, match());

        LinearLayout mainInfo = col();
        mainInfo.setPadding(dp(16), 0, dp(16), 0);

        // Status banner (amber for ongoing, green for completed)
        boolean ongoing = d.status.toLowerCase(Locale.US).contains("ongoing");
        LinearLayout statusCard = row();
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(12), dp(10), dp(12), dp(10));
        statusCard.setBackground(AnimeTheme.roundRect(
                ongoing ? AnimeTheme.GOLD_SOFT : AnimeTheme.GREEN_SOFT,
                ongoing ? AnimeTheme.GOLD_BORDER : Color.parseColor("#5522C55E"),
                dp(1), dp(12)));
        statusCard.addView(new ShadowIconView(this, "calendar", ongoing ? AnimeTheme.GOLD : AnimeTheme.GREEN),
                margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 10, 0));
        LinearLayout scCol = col();
        scCol.addView(text(ongoing ? "Ongoing • Sub Indo" : "Tamat • Sub Indo",
                12f, ongoing ? AnimeTheme.GOLD : AnimeTheme.GREEN, true));
        String extraInfo = !d.aired.isEmpty() ? "Rilis: " + d.aired
                : (!d.duration.isEmpty() ? "Durasi: " + d.duration : "Semua episode & resolusi terbuka gratis");
        scCol.addView(text(extraInfo, 11f, AnimeTheme.TEXT_SEC, false));
        statusCard.addView(scCol);
        mainInfo.addView(statusCard, margins(match(), 0, 0, 0, 14));

        // Title & metadata
        TextView titleTv = text(d.title, 20f, Color.WHITE, true);
        titleTv.setLineSpacing(0f, 1.1f);
        mainInfo.addView(titleTv);
        if (!d.japanese.isEmpty()) {
            mainInfo.addView(text(d.japanese, 12f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 4, 0, 10));
        }

        LinearLayout metaRow = row();
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        if (!d.score.isEmpty()) {
            metaRow.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                    margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 0, 0, 4, 0));
            TextView st = text(d.score, 12f, AnimeTheme.GOLD, true);
            AnimeTheme.applyTabularNums(st);
            metaRow.addView(st, margins(wrap(), 0, 0, 10, 0));
        }
        if (!d.studios.isEmpty()) {
            metaRow.addView(text(d.studios, 11.5f, AnimeTheme.TEXT_SEC, true), margins(wrap(), 0, 0, 10, 0));
        }
        if (!d.type.isEmpty()) {
            metaRow.addView(miniBadge(d.type, AnimeTheme.SURFACE_2, AnimeTheme.TEXT_SEC), margins(wrap(), 0, 0, 6, 0));
        }
        if (!d.duration.isEmpty()) {
            metaRow.addView(miniBadge(d.duration, AnimeTheme.SURFACE_2, AnimeTheme.TEXT_SEC));
        }
        HorizontalScrollView metaScroll = new HorizontalScrollView(this);
        metaScroll.setHorizontalScrollBarEnabled(false);
        metaScroll.addView(metaRow);
        mainInfo.addView(metaScroll, margins(match(), 0, 6, 0, 12));

        // Genre chips
        if (!d.genres.isEmpty()) {
            HorizontalScrollView gh = new HorizontalScrollView(this);
            gh.setHorizontalScrollBarEnabled(false);
            LinearLayout gr = row();
            for (final AnimeApi.GenreItem g : d.genres) {
                TextView chip = text(g.title, 11.5f, AnimeTheme.TEXT_SEC, true);
                chip.setPadding(dp(11), dp(5), dp(11), dp(5));
                chip.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
                chip.setOnClickListener(v -> {
                    closeDetail();
                    openCatalogOverlay(CAT_GENRE, g.genreId, g.title, false);
                });
                gr.addView(chip, margins(wrap(), 0, 0, 6, 0));
            }
            gh.addView(gr);
            mainInfo.addView(gh, margins(match(), 0, 0, 0, 16));
        }

        // Primary CTA + Save
        AnimeStore.HistoryEntry lastWatch = store.getLatestHistoryForAnime(d.animeId);
        final AnimeApi.EpisodeItem firstEp = !d.episodeList.isEmpty() ? d.episodeList.get(d.episodeList.size() - 1) : null;
        final String ctaEpId = lastWatch != null ? lastWatch.episodeId : (firstEp != null ? firstEp.episodeId : "");
        final String ctaEpTitle = lastWatch != null ? lastWatch.episodeTitle : (firstEp != null ? firstEp.title : "");
        final String ctaLabel = lastWatch != null
                ? "Lanjut " + lastWatch.displayEpLabel()
                : (firstEp != null ? "Tonton Ep " + firstEp.eps : "Belum Ada Ep");

        LinearLayout actions = row();
        LinearLayout playBtn = row();
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        playBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        playBtn.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 8, 0));
        playBtn.addView(text(ctaLabel, 13.5f, Color.WHITE, true));
        playBtn.setOnClickListener(v -> {
            if (!ctaEpId.isEmpty()) launchPlayer(ctaEpId, d.animeId, d.title, d.poster, ctaEpTitle);
            else toast("Belum ada episode tersedia.");
        });
        AnimeTheme.applyPressScale(playBtn);
        actions.addView(playBtn, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 10, 0));

        boolean isFav = store.isFavorite(d.animeId);
        LinearLayout favBtn = row();
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        favBtn.setBackground(AnimeTheme.ripplePill(
                isFav ? AnimeTheme.GREEN_SOFT : AnimeTheme.SURFACE_2,
                isFav ? Color.parseColor("#6622C55E") : AnimeTheme.BORDER, dp(1), 0x223B82F6));
        ShadowIconView favIco = new ShadowIconView(this, isFav ? "check" : "plus", isFav ? AnimeTheme.GREEN : Color.WHITE);
        TextView favTv = text(isFav ? "Tersimpan" : "Simpan", 13f, isFav ? AnimeTheme.GREEN : Color.WHITE, true);
        favBtn.addView(favIco, margins(new LinearLayout.LayoutParams(dp(14), dp(14)), 0, 0, 6, 0));
        favBtn.addView(favTv);
        favBtn.setOnClickListener(v -> {
            boolean added = store.toggleFavorite(itemForFav);
            favIco.setIconName(added ? "check" : "plus");
            favIco.setIconColor(added ? AnimeTheme.GREEN : Color.WHITE);
            favTv.setText(added ? "Tersimpan" : "Simpan");
            favTv.setTextColor(added ? AnimeTheme.GREEN : Color.WHITE);
            favBtn.setBackground(AnimeTheme.ripplePill(
                    added ? AnimeTheme.GREEN_SOFT : AnimeTheme.SURFACE_2,
                    added ? Color.parseColor("#6622C55E") : AnimeTheme.BORDER, dp(1), 0x223B82F6));
            toast(added ? "Disimpan ke Subscribed" : "Dihapus dari Subscribed");
        });
        AnimeTheme.applyPressScale(favBtn);
        actions.addView(favBtn, wrap());
        mainInfo.addView(actions, margins(match(), 0, 0, 0, 18));

        // Synopsis
        String syn = d.synopsis.isEmpty() ? "Sinopsis belum tersedia. Pilih episode di bawah untuk langsung menonton." : d.synopsis;
        mainInfo.addView(text("Sinopsis", 15f, Color.WHITE, true), margins(wrap(), 0, 0, 0, 6));
        final TextView synTv = text(syn, 12.5f, AnimeTheme.TEXT_SEC, false);
        synTv.setLineSpacing(0f, 1.35f);
        mainInfo.addView(synTv, match());
        if (syn.length() > 190) {
            synTv.setMaxLines(4);
            synTv.setEllipsize(TextUtils.TruncateAt.END);
            final boolean[] expanded = {false};
            TextView toggle = text("Selengkapnya", 12f, AnimeTheme.ACCENT_LIGHT, true);
            toggle.setPadding(0, dp(6), 0, dp(4));
            toggle.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                synTv.setMaxLines(expanded[0] ? 50 : 4);
                toggle.setText(expanded[0] ? "Sembunyikan" : "Selengkapnya");
            });
            mainInfo.addView(toggle, margins(wrap(), 0, 2, 0, 0));
        }

        // Episodes header (Grid/List toggle + Sort) — ALL unlocked, zero locks/premium!
        LinearLayout epHead = row();
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        TextView epTitle = text("Episodes (" + d.episodeList.size() + ")", 15.5f, Color.WHITE, true);
        AnimeTheme.applyTabularNums(epTitle);
        epHead.addView(epTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final LinearLayout viewToggle = row();
        viewToggle.setGravity(Gravity.CENTER);
        viewToggle.setPadding(dp(10), dp(6), dp(10), dp(6));
        viewToggle.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
        final ShadowIconView vtIco = new ShadowIconView(this, "list".equals(episodeViewMode) ? "list" : "grid", AnimeTheme.TEXT_SEC);
        final TextView vtTv = text("list".equals(episodeViewMode) ? "List" : "Grid", 11.5f, AnimeTheme.TEXT_SEC, true);
        viewToggle.addView(vtIco, margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 5, 0));
        viewToggle.addView(vtTv);
        epHead.addView(viewToggle, margins(wrap(), 0, 0, 8, 0));

        LinearLayout sortBtn = row();
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        sortBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x223B82F6));
        sortBtn.addView(new ShadowIconView(this, "sort", AnimeTheme.ACCENT_LIGHT),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 4, 0));
        sortBtn.addView(text("Urut", 11.5f, AnimeTheme.ACCENT_LIGHT, true));
        epHead.addView(sortBtn);

        mainInfo.addView(epHead, margins(match(), 0, 20, 0, 12));

        final LinearLayout epContainer = col();
        final Map<String, AnimeStore.EpisodeProgress> progMap = store.getAllEpisodeProgress();

        Runnable fillEpisodes = () -> {
            epContainer.removeAllViews();
            List<AnimeApi.EpisodeItem> list = new ArrayList<>(d.episodeList);
            if (episodesReversed) Collections.reverse(list);

            if ("list".equals(episodeViewMode)) {
                for (final AnimeApi.EpisodeItem ep : list) {
                    AnimeStore.EpisodeProgress prog = progMap.get(ep.episodeId);
                    LinearLayout item = col();
                    item.setPadding(dp(12), dp(11), dp(12), dp(10));
                    item.setBackground(AnimeTheme.ripple(
                            prog != null ? AnimeTheme.SURFACE_2 : AnimeTheme.SURFACE,
                            prog != null ? AnimeTheme.ACCENT_BORDER : AnimeTheme.BORDER,
                            dp(1), dp(10), 0x333B82F6));

                    LinearLayout topR = row();
                    topR.setGravity(Gravity.CENTER_VERTICAL);
                    TextView num = text("Ep " + ep.eps, 13f, prog != null ? AnimeTheme.ACCENT_LIGHT : Color.WHITE, true);
                    AnimeTheme.applyTabularNums(num);
                    topR.addView(num, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    if (!ep.date.isEmpty()) {
                        topR.addView(text(ep.date, 11f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 0, 8, 0));
                    }
                    topR.addView(new ShadowIconView(this, "play_fill", AnimeTheme.ACCENT_LIGHT),
                            new LinearLayout.LayoutParams(dp(12), dp(12)));
                    item.addView(topR, match());

                    if (prog != null) {
                        LinearLayout pRow = row();
                        pRow.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_3, 0, 0));
                        View f = new View(this);
                        f.setBackground(AnimeTheme.pill(AnimeTheme.PROGRESS, 0, 0));
                        float r = prog.ratio();
                        pRow.addView(f, new LinearLayout.LayoutParams(0, dp(3), r));
                        pRow.addView(new View(this), new LinearLayout.LayoutParams(0, dp(3), Math.max(0.01f, 1f - r)));
                        item.addView(pRow, margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)), 0, 8, 0, 0));
                    }

                    item.setOnClickListener(v -> launchPlayer(ep.episodeId, d.animeId, d.title, d.poster, ep.title));
                    AnimeTheme.applyPressScale(item);
                    epContainer.addView(item, margins(match(), 0, 0, 0, 8));
                }
            } else {
                int cols = 4;
                for (int i = 0; i < list.size(); i += cols) {
                    LinearLayout r = row();
                    for (int c = 0; c < cols; c++) {
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
                        if (c < cols - 1) lp.rightMargin = dp(8);
                        int idx = i + c;
                        if (idx < list.size()) {
                            final AnimeApi.EpisodeItem ep = list.get(idx);
                            AnimeStore.EpisodeProgress prog = progMap.get(ep.episodeId);
                            FrameLayout btn = new FrameLayout(this);
                            btn.setBackground(AnimeTheme.ripple(
                                    prog != null ? AnimeTheme.ACCENT_SOFT : AnimeTheme.SURFACE_2,
                                    prog != null ? AnimeTheme.ACCENT_BORDER : AnimeTheme.BORDER,
                                    dp(1), dp(10), 0x333B82F6));
                            btn.setClipToOutline(true);
                            TextView epNumTv = text("Ep " + ep.eps, 12f, prog != null ? AnimeTheme.ACCENT_LIGHT : Color.WHITE, true);
                            AnimeTheme.applyTabularNums(epNumTv);
                            btn.addView(epNumTv, new FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                            if (prog != null) {
                                View bar = new View(this);
                                bar.setBackgroundColor(AnimeTheme.PROGRESS);
                                btn.addView(bar, new FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));
                            }
                            btn.setOnClickListener(v -> launchPlayer(ep.episodeId, d.animeId, d.title, d.poster, ep.title));
                            AnimeTheme.applyPressScale(btn);
                            r.addView(btn, lp);
                        } else {
                            r.addView(new View(this), lp);
                        }
                    }
                    epContainer.addView(r, margins(match(), 0, 0, 0, 8));
                }
            }
        };

        viewToggle.setOnClickListener(v -> {
            episodeViewMode = "list".equals(episodeViewMode) ? "grid" : "list";
            store.setEpisodeViewMode(episodeViewMode);
            vtIco.setIconName("list".equals(episodeViewMode) ? "list" : "grid");
            vtTv.setText("list".equals(episodeViewMode) ? "List" : "Grid");
            fillEpisodes.run();
        });
        sortBtn.setOnClickListener(v -> {
            episodesReversed = !episodesReversed;
            fillEpisodes.run();
        });
        fillEpisodes.run();
        mainInfo.addView(epContainer, match());

        body.addView(mainInfo, margins(match(), 0, -40, 0, 0));

        List<AnimeApi.AnimeItem> recs = filterValidItems(d.recommended);
        if (!recs.isEmpty()) {
            body.addView(sectionHeader("Rekomendasi Terkait", null, null),
                    margins(match(), 16, 20, 16, 10));
            body.addView(buildCompletedShowcaseCarousel(recs), match());
        }

        sv.addView(body, match());
        shell.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        detailOverlay.addView(shell, matchFrame());
        if (animate) AnimeTheme.animateEnter(sv, 0f, 10f, 200L);
    }

    // ===================== SETTINGS ROW HELPERS =====================

    private LinearLayout settingActionRow(String icon, int color, String title, String sub, String pillText, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(13), dp(14), dp(13));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x223B82F6));
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, icon, color), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, Color.WHITE, true));
        tc.addView(text(sub, 11f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pv = text(pillText, 11.5f, AnimeTheme.ACCENT_LIGHT, true);
        AnimeTheme.applyTabularNums(pv);
        pv.setPadding(dp(10), dp(4), dp(10), dp(4));
        pv.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1)));
        r.addView(pv, margins(wrap(), 8, 0, 0, 0));
        r.setTag(pv);
        r.setOnClickListener(click);
        AnimeTheme.applyPressScale(r);
        return r;
    }

    private interface BoolCallback {
        void onChanged(boolean value);
    }

    private View settingToggleRow(String icon, int color, String title, String sub, boolean initial, BoolCallback cb) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(13), dp(14), dp(13));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12), 0x223B82F6));
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, icon, color), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, Color.WHITE, true));
        tc.addView(text(sub, 11f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] state = {initial};
        final FrameLayout swTrack = new FrameLayout(this);
        swTrack.setBackground(AnimeTheme.pill(state[0] ? AnimeTheme.ACCENT : AnimeTheme.SURFACE_3, 0, 0));
        final View thumb = new View(this);
        thumb.setBackground(AnimeTheme.pill(Color.WHITE, 0, 0));
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER_VERTICAL | Gravity.START);
        tLp.leftMargin = dp(3);
        swTrack.addView(thumb, tLp);
        thumb.setTranslationX(state[0] ? dp(18) : 0f);
        r.addView(swTrack, margins(new LinearLayout.LayoutParams(dp(42), dp(24)), 8, 0, 0, 0));

        r.setOnClickListener(v -> {
            state[0] = !state[0];
            swTrack.setBackground(AnimeTheme.pill(state[0] ? AnimeTheme.ACCENT : AnimeTheme.SURFACE_3, 0, 0));
            thumb.animate().translationX(state[0] ? dp(18) : 0f).setDuration(150L).start();
            cb.onChanged(state[0]);
        });
        return r;
    }

    private void showQualityDialog() {
        String current = store.getDefaultQuality();
        int checked = 0;
        for (int i = 0; i < AnimeStore.QUALITY_OPTIONS.length; i++) {
            if (AnimeStore.QUALITY_OPTIONS[i].equalsIgnoreCase(current)) {
                checked = i;
                break;
            }
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Kualitas Streaming Default")
                .setSingleChoiceItems(AnimeStore.QUALITY_OPTIONS, checked, (dialog, which) -> {
                    String q = AnimeStore.QUALITY_OPTIONS[which];
                    store.setDefaultQuality(q);
                    refreshSettingsValues();
                    toast("Default kualitas: " + q);
                    dialog.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showSkipSecDialog() {
        String[] labels = new String[AnimeStore.SKIP_OPTIONS.length];
        int checked = 1;
        int cur = store.getSkipIntroSec();
        for (int i = 0; i < AnimeStore.SKIP_OPTIONS.length; i++) {
            labels[i] = AnimeStore.SKIP_OPTIONS[i] + " detik";
            if (AnimeStore.SKIP_OPTIONS[i] == cur) checked = i;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Durasi Skip Intro (OP)")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    int sec = AnimeStore.SKIP_OPTIONS[which];
                    store.setSkipIntroSec(sec);
                    refreshSettingsValues();
                    toast("Skip OP: " + sec + " detik");
                    dialog.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showSpeedDialog() {
        String[] labels = new String[AnimeStore.SPEED_OPTIONS.length];
        int checked = 2;
        float cur = store.getPlaybackSpeed();
        for (int i = 0; i < AnimeStore.SPEED_OPTIONS.length; i++) {
            labels[i] = formatSpeed(AnimeStore.SPEED_OPTIONS[i]);
            if (Math.abs(AnimeStore.SPEED_OPTIONS[i] - cur) < 0.05f) checked = i;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Kecepatan Putar Default")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    float sp = AnimeStore.SPEED_OPTIONS[which];
                    store.setPlaybackSpeed(sp);
                    refreshSettingsValues();
                    toast("Kecepatan: " + formatSpeed(sp));
                    dialog.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private String formatSpeed(float s) {
        return s == (int) s ? ((int) s) + "x" : s + "x";
    }

    // ===================== PLAYER LAUNCH =====================

    private void launchPlayer(String episodeId, String animeId, String animeTitle, String poster, String episodeTitle) {
        if (episodeId == null || episodeId.isEmpty()) {
            toast("ID episode tidak ditemukan");
            return;
        }
        store.addHistory(animeId, animeTitle, poster, episodeId, episodeTitle);
        Intent i = new Intent(this, AnimePlayerActivity.class);
        i.putExtra(AnimePlayerActivity.EXTRA_EPISODE_ID, episodeId);
        i.putExtra(AnimePlayerActivity.EXTRA_ANIME_ID, animeId);
        i.putExtra(AnimePlayerActivity.EXTRA_ANIME_TITLE, animeTitle);
        i.putExtra(AnimePlayerActivity.EXTRA_POSTER, poster);
        i.putExtra(AnimePlayerActivity.EXTRA_EPISODE_TITLE, episodeTitle);
        startActivity(i);
        overridePendingTransition(R.anim.shadow_modal_enter, R.anim.shadow_page_exit);
    }

    // ===================== SHARED UI HELPERS =====================

    private View sectionHeader(String title, String pillAction, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = text(title, 18f, Color.WHITE, true);
        r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (pillAction != null && click != null) {
            r.addView(headerPillButton(pillAction, click));
        }
        return r;
    }

    private TextView headerPillButton(String label, View.OnClickListener click) {
        TextView pill = text(label + "  ›", 12f, Color.parseColor("#E5E7EB"), true);
        pill.setPadding(dp(12), dp(5), dp(12), dp(5));
        pill.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.BORDER, dp(1), 0x333B82F6));
        pill.setOnClickListener(click);
        AnimeTheme.applyPressScale(pill);
        return pill;
    }

    private View hairlineDivider(int color) {
        View v = new View(this);
        v.setBackgroundColor(color);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private View spacer(int heightDp) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return v;
    }

    private FrameLayout iconCircle(String iconName, int iconColor, int bg, int stroke, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(AnimeTheme.ripplePill(bg, stroke, stroke != 0 ? dp(1) : 0, 0x333B82F6));
        f.addView(new ShadowIconView(this, iconName, iconColor),
                new FrameLayout.LayoutParams(dp(sizeDp * 0.46f), dp(sizeDp * 0.46f), Gravity.CENTER));
        return f;
    }

    private TextView miniBadge(String label, int bg, int fg) {
        TextView tv = text(label, 10.5f, fg, true);
        tv.setPadding(dp(8), dp(3), dp(8), dp(3));
        tv.setBackground(AnimeTheme.pill(bg, 0, 0));
        return tv;
    }

    private View loadingBox(String label) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(16), dp(32), dp(16), dp(32));
        box.addView(new ProgressBar(this), new LinearLayout.LayoutParams(dp(32), dp(32)));
        box.addView(text(label, 12.5f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 12, 0, 0));
        return box;
    }

    private View errorBox(String msg, Runnable retry) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(18), dp(22), dp(18), dp(22));
        box.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.BORDER, dp(1), dp(12)));
        box.addView(text("Gagal memuat data", 14.5f, Color.WHITE, true));
        TextView m = text(msg == null ? "Periksa koneksi internet kamu." : msg, 12f, AnimeTheme.TEXT_SEC, false);
        m.setGravity(Gravity.CENTER);
        box.addView(m, margins(wrap(), 0, 6, 0, 14));
        TextView btn = text("Coba Lagi", 12.5f, Color.WHITE, true);
        btn.setPadding(dp(20), dp(9), dp(20), dp(9));
        btn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        btn.setOnClickListener(v -> retry.run());
        box.addView(btn);
        return box;
    }

    private View emptyBox(String title, String sub) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(22), dp(48), dp(22), dp(48));
        box.addView(text(title, 15f, Color.WHITE, true));
        TextView s = text(sub, 12f, AnimeTheme.TEXT_SEC, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s, margins(wrap(), 0, 6, 0, 0));
        return box;
    }

    private List<AnimeApi.AnimeItem> filterValidItems(List<AnimeApi.AnimeItem> raw) {
        List<AnimeApi.AnimeItem> out = new ArrayList<>();
        if (raw == null) return out;
        for (AnimeApi.AnimeItem it : raw) {
            if (it == null) continue;
            if (it.animeId.trim().isEmpty() || it.title.trim().isEmpty()) continue;
            out.add(it);
        }
        return out;
    }

    private void sortItems(List<AnimeApi.AnimeItem> list) {
        if ("title".equals(collectionSort)) {
            Collections.sort(list, (a, b) -> a.title.compareToIgnoreCase(b.title));
        } else if ("score".equals(collectionSort)) {
            Collections.sort(list, Comparator.comparingDouble(this::parseScore).reversed());
        }
    }

    private double parseScore(AnimeApi.AnimeItem it) {
        try {
            return Double.parseDouble(it.score.trim());
        } catch (Exception e) {
            return 0.0;
        }
    }

    private String todayIndonesianDay() {
        int d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        switch (d) {
            case Calendar.MONDAY: return "Senin";
            case Calendar.TUESDAY: return "Selasa";
            case Calendar.WEDNESDAY: return "Rabu";
            case Calendar.THURSDAY: return "Kamis";
            case Calendar.FRIDAY: return "Jumat";
            case Calendar.SATURDAY: return "Sabtu";
            case Calendar.SUNDAY: return "Minggu";
            default: return "Senin";
        }
    }

    private void hideKeyboard() {
        View v = getCurrentFocus();
        if (v != null) {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(v.getWindowToken(), 0);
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
