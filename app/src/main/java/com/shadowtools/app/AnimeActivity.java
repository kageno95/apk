package com.shadowtools.app;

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
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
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
 * ShadowNime — Full-screen Anime Streaming UI (Sub Indo).
 * Modeled after modern dark streaming apps with:
 * - Floating pill bottom navigation (Beranda, Jadwal, Jelajah, Riwayat, Koleksi)
 * - Smooth directional cross-fade transitions across tabs, detail overlays, and player launch
 * - Hero carousel with interactive dot indicators, Continue Watching progress bars,
 *   expandable 3-column poster grid, Hot Anime rankings, and Genre chip cloud
 * - Weekly calendar schedule (Semua / Favorit)
 * - Watch history with Single / Multi views and Lanjutkan banner
 * - Bookmarks/Koleksi with status filters & sorting
 * - Anime Detail sheet with Lanjut Eps CTA, List/Grid episode toggle, sort toggle, and progress bars
 * - Pure streaming experience: NO premium, NO login, NO chat.
 */
public class AnimeActivity extends Activity {

    private static final String TAB_HOME = "home";
    private static final String TAB_SCHEDULE = "schedule";
    private static final String TAB_EXPLORE = "explore";
    private static final String TAB_HISTORY = "history";
    private static final String TAB_COLLECTION = "collection";

    private static final String EXPLORE_ONGOING = "ongoing";
    private static final String EXPLORE_COMPLETED = "completed";
    private static final String EXPLORE_GENRE = "genre";
    private static final String EXPLORE_SEARCH = "search";

    private static final String[] DAYS_ORDER = {"Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu"};
    private static final String[] DAYS_SHORT = {"Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab"};

    private ExecutorService exec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AnimeStore store;

    private String activeTab = TAB_HOME;
    private int activeTabIndex = 0;
    private String exploreMode = EXPLORE_ONGOING;
    private String scheduleFilter = "all"; // all | fav
    private String collectionFilter = "all"; // all | ongoing | completed
    private String collectionSort = "recent"; // recent | title | score
    private String selectedDay = null;
    private String activeGenreSlug = "";
    private String activeGenreLabel = "";
    private boolean homeExpandedLatest = false;
    private boolean episodesReversed = false;
    private String episodeViewMode = "grid";
    private String historyViewMode = "single";

    // Pagination state for Jelajah
    private int ongoingPage = 1;
    private int completedPage = 1;
    private int genrePage = 1;
    private final List<AnimeApi.AnimeItem> ongoingItems = new ArrayList<>();
    private final List<AnimeApi.AnimeItem> completedItems = new ArrayList<>();
    private final List<AnimeApi.AnimeItem> genreItems = new ArrayList<>();

    // Cached data
    private AnimeApi.HomeData homeData;
    private List<AnimeApi.ScheduleDay> scheduleDays;
    private List<AnimeApi.GenreItem> genresList;
    private AnimeApi.AnimeDetail openDetailData;

    // Root views
    private FrameLayout root;
    private FrameLayout contentHost;
    private FrameLayout detailOverlay;
    private FrameLayout settingsOverlay;
    private LinearLayout bottomNavBar;

    // Tab views
    private View homeTabView;
    private View scheduleTabView;
    private View exploreTabView;
    private View historyTabView;
    private View collectionTabView;

    // Bottom nav refs
    private final List<String> tabIds = new ArrayList<>();
    private final List<LinearLayout> tabBtns = new ArrayList<>();
    private final List<ShadowIconView> tabIcons = new ArrayList<>();
    private final List<TextView> tabLabels = new ArrayList<>();

    // Dynamic containers
    private LinearLayout homeBody;

    private LinearLayout scheduleDayStrip;
    private LinearLayout scheduleList;
    private ProgressBar scheduleSpinner;
    private TextView schFilterAllBtn;
    private TextView schFilterFavBtn;

    private EditText exploreSearchInput;
    private FrameLayout exploreClearBtn;
    private LinearLayout exploreModeBar;
    private HorizontalScrollView exploreGenreScroll;
    private LinearLayout exploreGenreBox;
    private TextView exploreStatus;
    private LinearLayout exploreGrid;
    private ProgressBar exploreSpinner;
    private TextView exploreLoadMoreBtn;

    private LinearLayout historyBody;
    private TextView histModeSingleBtn;
    private TextView histModeMultiBtn;

    private TextView colSummaryText;
    private TextView colSortBtn;
    private LinearLayout colFilterBar;
    private LinearLayout collectionBody;

    // Settings refs
    private TextView setQualityVal;
    private TextView setSkipVal;
    private TextView setSpeedVal;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Window w = getWindow();
        if (w != null) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(AnimeTheme.BG);
            w.setNavigationBarColor(AnimeTheme.BG);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }

        exec = Executors.newCachedThreadPool();
        store = new AnimeStore(this);
        selectedDay = todayIndonesianDay();
        episodeViewMode = store.getEpisodeViewMode();
        historyViewMode = store.getHistoryViewMode();

        buildShell();
        setContentView(root);
        switchTab(TAB_HOME, false);

        // Preload genres silently for home chip cloud
        preloadGenres();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE && openDetailData != null) {
            renderDetail(openDetailData, false);
        }
        if (TAB_HISTORY.equals(activeTab)) {
            renderHistoryBody();
        } else if (TAB_COLLECTION.equals(activeTab)) {
            renderCollectionBody();
        } else if (TAB_HOME.equals(activeTab) && homeData != null) {
            renderHomeBody(homeData);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (exec != null) exec.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE) {
            closeSettings();
            return;
        }
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE) {
            closeDetail();
            return;
        }
        if (!TAB_HOME.equals(activeTab)) {
            switchTab(TAB_HOME, true);
            return;
        }
        backToShadowHome();
    }

    private void backToShadowHome() {
        finish();
        overridePendingTransition(R.anim.shadow_page_pop_enter, R.anim.shadow_page_pop_exit);
    }

    // ===================== SHELL & FLOATING PILL BOTTOM NAV =====================

    private void buildShell() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        contentHost = new FrameLayout(this);
        root.addView(contentHost, matchFrame());

        homeTabView = buildHomeTab();
        scheduleTabView = buildScheduleTab();
        exploreTabView = buildExploreTab();
        historyTabView = buildHistoryTab();
        collectionTabView = buildCollectionTab();

        contentHost.addView(homeTabView, matchFrame());
        contentHost.addView(scheduleTabView, matchFrame());
        contentHost.addView(exploreTabView, matchFrame());
        contentHost.addView(historyTabView, matchFrame());
        contentHost.addView(collectionTabView, matchFrame());

        // Floating pill bottom navigation bar
        bottomNavBar = buildFloatingBottomNav();
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(62), Gravity.BOTTOM);
        navLp.setMargins(dp(12), 0, dp(12), dp(12));
        root.addView(bottomNavBar, navLp);

        // Detail overlay (full screen, slide-up transition)
        detailOverlay = new FrameLayout(this);
        detailOverlay.setBackgroundColor(AnimeTheme.BG);
        detailOverlay.setVisibility(View.GONE);
        detailOverlay.setClickable(true);
        root.addView(detailOverlay, matchFrame());

        // Settings overlay (full screen, slide-up transition)
        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setBackgroundColor(AnimeTheme.BG);
        settingsOverlay.setVisibility(View.GONE);
        settingsOverlay.setClickable(true);
        root.addView(settingsOverlay, matchFrame());
    }

    private LinearLayout buildFloatingBottomNav() {
        LinearLayout nav = row();
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(8), dp(7), dp(8), dp(7));
        nav.setBackground(AnimeTheme.pill(AnimeTheme.NAV_BG, AnimeTheme.STROKE, dp(1)));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            nav.setElevation(dp(10));
        }

        addNavTab(nav, TAB_HOME, "Beranda", "home");
        addNavTab(nav, TAB_SCHEDULE, "Jadwal", "calendar");
        addNavTab(nav, TAB_EXPLORE, "Jelajah", "compass");
        addNavTab(nav, TAB_HISTORY, "Riwayat", "clock");
        addNavTab(nav, TAB_COLLECTION, "Koleksi", "bookmark");
        return nav;
    }

    private void addNavTab(LinearLayout parent, String id, String label, String iconName) {
        LinearLayout btn = row();
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(10), dp(9), dp(10), dp(9));
        btn.setBackground(AnimeTheme.ripplePill(Color.TRANSPARENT, 0, 0, 0x223B82F6));

        ShadowIconView ico = new ShadowIconView(this, iconName, AnimeTheme.DIM);
        btn.addView(ico, new LinearLayout.LayoutParams(dp(20), dp(20)));

        TextView tv = text(label, 11f, AnimeTheme.ACCENT_LIGHT, true);
        tv.setSingleLine(true);
        tv.setVisibility(View.GONE);
        btn.addView(tv, margins(wrap(), 6, 0, 0, 0));

        btn.setOnClickListener(v -> {
            if (!id.equals(activeTab)) {
                switchTab(id, true);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        lp.leftMargin = dp(2);
        lp.rightMargin = dp(2);
        parent.addView(btn, lp);

        tabIds.add(id);
        tabBtns.add(btn);
        tabIcons.add(ico);
        tabLabels.add(tv);
    }

    private void switchTab(String tabId, boolean animate) {
        int newIdx = Math.max(0, tabIds.indexOf(tabId));
        float slideDir = newIdx >= activeTabIndex ? 14f : -14f;
        activeTab = tabId;
        activeTabIndex = newIdx;
        hideKeyboard();

        View targetView = getTabView(tabId);
        View[] all = {homeTabView, scheduleTabView, exploreTabView, historyTabView, collectionTabView};
        for (View v : all) {
            if (v == targetView) {
                v.setVisibility(View.VISIBLE);
                if (animate) {
                    AnimeTheme.animateEnter(v, slideDir, 0f, 220L);
                } else {
                    v.setAlpha(1f);
                    v.setTranslationX(0f);
                }
            } else {
                v.animate().cancel();
                v.setVisibility(View.GONE);
            }
        }

        // Update floating pill nav state
        for (int i = 0; i < tabIds.size(); i++) {
            boolean active = tabIds.get(i).equals(tabId);
            LinearLayout btn = tabBtns.get(i);
            ShadowIconView ico = tabIcons.get(i);
            TextView lbl = tabLabels.get(i);

            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) btn.getLayoutParams();
            lp.weight = active ? 1.85f : 1f;
            btn.setLayoutParams(lp);

            btn.setBackground(active
                    ? AnimeTheme.ripplePill(AnimeTheme.ACCENT_PILL, AnimeTheme.ACCENT_BORDER, dp(1), 0x3360A5FA)
                    : AnimeTheme.ripplePill(Color.TRANSPARENT, 0, 0, 0x223B82F6));
            ico.setIconColor(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.MUTED);
            lbl.setVisibility(active ? View.VISIBLE : View.GONE);
            if (active && animate) {
                lbl.setAlpha(0f);
                lbl.animate().alpha(1f).setDuration(180L).start();
            }
        }

        // Lazy data loading
        if (TAB_HOME.equals(tabId) && homeData == null) {
            loadHome(false);
        } else if (TAB_SCHEDULE.equals(tabId) && scheduleDays == null) {
            loadSchedule();
        } else if (TAB_EXPLORE.equals(tabId)) {
            refreshExploreModeUi();
            if (EXPLORE_ONGOING.equals(exploreMode) && ongoingItems.isEmpty()) loadExploreOngoing(true);
            else if (EXPLORE_COMPLETED.equals(exploreMode) && completedItems.isEmpty()) loadExploreCompleted(true);
            else if (EXPLORE_GENRE.equals(exploreMode) && genresList == null) loadGenres();
        } else if (TAB_HISTORY.equals(tabId)) {
            renderHistoryBody();
        } else if (TAB_COLLECTION.equals(tabId)) {
            renderCollectionBody();
        }
    }

    private View getTabView(String tabId) {
        if (TAB_SCHEDULE.equals(tabId)) return scheduleTabView;
        if (TAB_EXPLORE.equals(tabId)) return exploreTabView;
        if (TAB_HISTORY.equals(tabId)) return historyTabView;
        if (TAB_COLLECTION.equals(tabId)) return collectionTabView;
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

    // ===================== TAB 1: BERANDA (SHADOWNIME) =====================

    private View buildHomeTab() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        homeBody = col();
        homeBody.setPadding(0, 0, 0, dp(94));
        sv.addView(homeBody, match());
        return sv;
    }

    private void loadHome(boolean force) {
        homeBody.removeAllViews();
        homeBody.addView(shadowNimeTopBar());
        homeBody.addView(loadingBox("Memuat katalog ShadowNime..."), margins(match(), 16, 48, 16, 16));

        exec.execute(() -> {
            try {
                AnimeApi.HomeData data = AnimeApi.fetchHome(force);
                main.post(() -> {
                    homeData = data;
                    renderHomeBody(data);
                    AnimeTheme.animateEnter(homeBody, 0f, 8f, 240L);
                });
            } catch (Exception e) {
                main.post(() -> {
                    homeBody.removeAllViews();
                    homeBody.addView(shadowNimeTopBar());
                    homeBody.addView(errorBox(e.getMessage(), () -> loadHome(true)), margins(match(), 16, 32, 16, 16));
                });
            }
        });
    }

    private View shadowNimeTopBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(11), dp(12), dp(10));
        bar.setBackgroundColor(AnimeTheme.BG);

        // Back button to Shadow Tools hub
        FrameLayout backBtn = iconCircle("arrow_left", AnimeTheme.TEXT_SEC, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 36);
        backBtn.setContentDescription("Kembali ke Shadow Tools");
        backBtn.setOnClickListener(v -> backToShadowHome());
        bar.addView(backBtn, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 9, 0));

        // Brand mark + ShadowNime title
        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(AnimeTheme.gradientRect(AnimeTheme.ACCENT, AnimeTheme.ACCENT_CYAN, 0, 0, dp(9)));
        logo.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.CENTER));
        bar.addView(logo, margins(new LinearLayout.LayoutParams(dp(26), dp(26)), 0, 0, 8, 0));

        TextView brand = text("ShadowNime", 17f, AnimeTheme.TEXT, true);
        brand.setLetterSpacing(-0.025f);
        bar.addView(brand, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Quick Search icon button
        FrameLayout searchIcon = iconCircle("search", AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 36);
        searchIcon.setContentDescription("Cari Anime");
        searchIcon.setOnClickListener(v -> openExploreSearch());
        bar.addView(searchIcon, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 8, 0));

        // Settings gear icon button
        FrameLayout gearIcon = iconCircle("settings", AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 36);
        gearIcon.setContentDescription("Pengaturan");
        gearIcon.setOnClickListener(v -> openSettings());
        bar.addView(gearIcon, new LinearLayout.LayoutParams(dp(36), dp(36)));

        return bar;
    }

    private void openExploreSearch() {
        exploreMode = EXPLORE_SEARCH;
        switchTab(TAB_EXPLORE, true);
        main.postDelayed(() -> {
            if (exploreSearchInput != null) {
                exploreSearchInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(exploreSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 240L);
    }

    private void renderHomeBody(AnimeApi.HomeData data) {
        homeBody.removeAllViews();
        homeBody.addView(shadowNimeTopBar());

        // Search pill bar (classic reference look)
        LinearLayout searchPill = row();
        searchPill.setGravity(Gravity.CENTER_VERTICAL);
        searchPill.setPadding(dp(14), dp(11), dp(14), dp(11));
        searchPill.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x223B82F6));
        searchPill.addView(new ShadowIconView(this, "search", AnimeTheme.MUTED),
                margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 10, 0));
        searchPill.addView(text("Cari Anime Di Sini...", 12.8f, AnimeTheme.DIM, false));
        searchPill.setOnClickListener(v -> openExploreSearch());
        AnimeTheme.applyPressScale(searchPill);
        homeBody.addView(searchPill, margins(match(), 14, 0, 14, 14));

        // 1. Featured Hero Carousel
        if (!data.ongoing.isEmpty()) {
            int count = Math.min(5, data.ongoing.size());
            homeBody.addView(buildHeroSlider(data.ongoing.subList(0, count)), margins(match(), 0, 0, 0, 14));
        }

        // 2. Quick Category Strip
        homeBody.addView(buildQuickCategoryRow(), margins(match(), 12, 0, 12, 18));

        // 3. Terakhir Ditonton (only shown when history exists)
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (!hist.isEmpty()) {
            homeBody.addView(sectionHeader("Terakhir Ditonton", "Lihat Lainnya ›", v -> switchTab(TAB_HISTORY, true)),
                    margins(match(), 14, 0, 14, 10));
            homeBody.addView(buildContinueWatchingStrip(hist), margins(match(), 0, 0, 0, 20));
        }

        // 4. New Update Anime — signature dense 3-col grid with Show More toggle
        if (!data.ongoing.isEmpty()) {
            homeBody.addView(sectionHeader("New Update Anime", "Lihat Jadwal ›", v -> switchTab(TAB_SCHEDULE, true)),
                    margins(match(), 14, 0, 14, 10));
            int limit = homeExpandedLatest ? data.ongoing.size() : Math.min(data.ongoing.size(), 9);
            LinearLayout gridWrap = col();
            gridWrap.setPadding(dp(12), 0, dp(12), 0);
            addThreeColGrid(gridWrap, data.ongoing.subList(0, limit), true);
            homeBody.addView(gridWrap, margins(match(), 0, 0, 0, 4));

            if (data.ongoing.size() > 9) {
                TextView moreBtn = text(homeExpandedLatest ? "Show Less" : "Show More", 12.5f, AnimeTheme.TEXT, true);
                moreBtn.setGravity(Gravity.CENTER);
                moreBtn.setPadding(dp(24), dp(10), dp(24), dp(10));
                moreBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x333B82F6));
                moreBtn.setOnClickListener(v -> {
                    homeExpandedLatest = !homeExpandedLatest;
                    renderHomeBody(data);
                });
                LinearLayout.LayoutParams mlp = wrap();
                mlp.gravity = Gravity.CENTER_HORIZONTAL;
                mlp.bottomMargin = dp(20);
                mlp.topMargin = dp(4);
                homeBody.addView(moreBtn, mlp);
            }
        }

        // 5. Genres chip cloud
        if (genresList != null && !genresList.isEmpty()) {
            homeBody.addView(sectionHeader("Genres", "Jelajah ›", v -> {
                exploreMode = EXPLORE_GENRE;
                switchTab(TAB_EXPLORE, true);
            }), margins(match(), 14, 2, 14, 10));
            homeBody.addView(buildGenreChipCloud(genresList), margins(match(), 14, 0, 14, 20));
        }

        // 6. Hot Anime Ranking Carousel (#1, #2, #3...)
        List<AnimeApi.AnimeItem> hotList = !data.completed.isEmpty() ? data.completed : data.ongoing;
        if (!hotList.isEmpty()) {
            homeBody.addView(sectionHeader("Hot Anime", "Lihat Semua ›", v -> {
                exploreMode = EXPLORE_COMPLETED;
                switchTab(TAB_EXPLORE, true);
            }), margins(match(), 14, 0, 14, 10));
            homeBody.addView(buildRankedCarousel(hotList.subList(0, Math.min(hotList.size(), 10))),
                    margins(match(), 0, 0, 0, 22));
        }

        // 7. Anime Tamat Pilihan — 3-col grid
        if (!data.completed.isEmpty()) {
            homeBody.addView(sectionHeader("Anime Tamat Pilihan", "Semua ›", v -> {
                exploreMode = EXPLORE_COMPLETED;
                switchTab(TAB_EXPLORE, true);
            }), margins(match(), 14, 0, 14, 10));
            LinearLayout compWrap = col();
            compWrap.setPadding(dp(12), 0, dp(12), 0);
            addThreeColGrid(compWrap, data.completed.subList(0, Math.min(data.completed.size(), 9)), false);
            homeBody.addView(compWrap, match());
        }
    }

    private View buildHeroSlider(List<AnimeApi.AnimeItem> slides) {
        LinearLayout wrap = col();
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardW = screenW - dp(28);
        int cardH = dp(208);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = row();
        row.setPadding(dp(14), 0, dp(14), 0);

        final List<View> dotViews = new ArrayList<>();

        for (int i = 0; i < slides.size(); i++) {
            final AnimeApi.AnimeItem item = slides.get(i);
            FrameLayout card = new FrameLayout(this);
            card.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(16)));
            card.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
            if (i < slides.size() - 1) lp.rightMargin = dp(10);

            ImageView bg = new ImageView(this);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(bg, item.poster);
            card.addView(bg, matchFrame());

            View scrim = new View(this);
            scrim.setBackground(AnimeTheme.detailScrim());
            card.addView(scrim, matchFrame());

            // Top-left live pill badge
            TextView liveBadge = text("ONGOING  •  SUB INDO", 9f, Color.WHITE, true);
            liveBadge.setLetterSpacing(0.05f);
            liveBadge.setPadding(dp(9), dp(4), dp(9), dp(4));
            liveBadge.setBackground(AnimeTheme.pill(Color.parseColor("#DD3B82F6"), 0, 0));
            FrameLayout.LayoutParams lbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            lbLp.setMargins(dp(12), dp(12), 0, 0);
            card.addView(liveBadge, lbLp);

            // Top-right rating if available
            if (!item.score.isEmpty()) {
                LinearLayout starPill = row();
                starPill.setGravity(Gravity.CENTER_VERTICAL);
                starPill.setPadding(dp(8), dp(4), dp(8), dp(4));
                starPill.setBackground(AnimeTheme.pill(Color.parseColor("#CC0B0D13"), 0, 0));
                starPill.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                        margins(new LinearLayout.LayoutParams(dp(11), dp(11)), 0, 0, 4, 0));
                starPill.addView(text(item.score, 10f, AnimeTheme.GOLD, true));
                FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
                spLp.setMargins(0, dp(12), dp(12), 0);
                card.addView(starPill, spLp);
            }

            // Bottom content
            LinearLayout info = col();
            info.setPadding(dp(14), dp(8), dp(14), dp(14));

            String metaStr = (!item.episodes.isEmpty() ? "Episode " + item.episodes : "Update Terbaru")
                    + (!item.releaseDay.isEmpty() ? "  •  " + item.releaseDay : "")
                    + (!item.latestDate.isEmpty() ? "  •  " + item.latestDate : "");
            info.addView(text(metaStr, 10.5f, AnimeTheme.ACCENT_CYAN, true), margins(wrap(), 0, 0, 0, 3));

            TextView titleTv = text(item.title, 17f, Color.WHITE, true);
            titleTv.setMaxLines(2);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(titleTv, margins(match(), 0, 0, 0, 11));

            LinearLayout cta = row();
            cta.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout playBtn = row();
            playBtn.setGravity(Gravity.CENTER);
            playBtn.setPadding(dp(15), dp(8), dp(17), dp(8));
            playBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
            playBtn.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                    margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 0, 0, 6, 0));
            playBtn.addView(text("Tonton", 12f, Color.WHITE, true));
            playBtn.setOnClickListener(v -> openDetail(item.animeId));
            AnimeTheme.applyPressScale(playBtn);
            cta.addView(playBtn, margins(wrap(), 0, 0, 8, 0));

            boolean fav = store.isFavorite(item.animeId);
            LinearLayout favBtn = row();
            favBtn.setGravity(Gravity.CENTER);
            favBtn.setPadding(dp(13), dp(8), dp(14), dp(8));
            favBtn.setBackground(AnimeTheme.ripplePill(Color.parseColor("#8812151F"), Color.parseColor("#66FFFFFF"), dp(1), 0x33FFFFFF));
            ShadowIconView favIco = new ShadowIconView(this, fav ? "bookmark_fill" : "bookmark", fav ? AnimeTheme.GREEN : Color.WHITE);
            TextView favTv = text(fav ? "Tersimpan" : "Simpan", 11.5f, fav ? AnimeTheme.GREEN : Color.WHITE, true);
            favBtn.addView(favIco, margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 5, 0));
            favBtn.addView(favTv);
            favBtn.setOnClickListener(v -> {
                boolean added = store.toggleFavorite(item);
                favIco.setIconName(added ? "bookmark_fill" : "bookmark");
                favIco.setIconColor(added ? AnimeTheme.GREEN : Color.WHITE);
                favTv.setText(added ? "Tersimpan" : "Simpan");
                favTv.setTextColor(added ? AnimeTheme.GREEN : Color.WHITE);
                toast(added ? "Disimpan ke Koleksi" : "Dihapus dari Koleksi");
            });
            AnimeTheme.applyPressScale(favBtn);
            cta.addView(favBtn);

            info.addView(cta);
            card.addView(info, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            card.setOnClickListener(v -> openDetail(item.animeId));
            AnimeTheme.applyPressScale(card);
            row.addView(card, lp);
        }
        hsv.addView(row);

        // Update dots on scroll
        final int stepPx = cardW + dp(10);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            hsv.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
                int idx = Math.max(0, Math.min(slides.size() - 1, Math.round((float) sx / (float) Math.max(1, stepPx))));
                for (int d = 0; d < dotViews.size(); d++) {
                    View dv = dotViews.get(d);
                    boolean active = d == idx;
                    LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) dv.getLayoutParams();
                    dlp.width = active ? dp(18) : dp(6);
                    dv.setLayoutParams(dlp);
                    dv.setBackground(AnimeTheme.pill(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.SURFACE_3, 0, 0));
                }
            });
        }

        wrap.addView(hsv, match());

        // Indicator dots
        LinearLayout dots = row();
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < slides.size(); i++) {
            View dot = new View(this);
            dot.setBackground(AnimeTheme.pill(i == 0 ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.SURFACE_3, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(i == 0 ? dp(18) : dp(6), dp(5));
            dlp.leftMargin = dp(3);
            dlp.rightMargin = dp(3);
            dots.addView(dot, dlp);
            dotViews.add(dot);
        }
        wrap.addView(dots, margins(match(), 0, 9, 0, 0));
        return wrap;
    }

    private View buildQuickCategoryRow() {
        LinearLayout r = row();
        r.addView(quickCatTile("Ongoing", "play_fill", AnimeTheme.ACCENT_LIGHT, v -> {
            exploreMode = EXPLORE_ONGOING;
            switchTab(TAB_EXPLORE, true);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Tamat", "film", AnimeTheme.GREEN, v -> {
            exploreMode = EXPLORE_COMPLETED;
            switchTab(TAB_EXPLORE, true);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Jadwal", "calendar", AnimeTheme.GOLD, v -> switchTab(TAB_SCHEDULE, true)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Genre", "layers", AnimeTheme.LIVE, v -> {
            exploreMode = EXPLORE_GENRE;
            switchTab(TAB_EXPLORE, true);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Koleksi", "bookmark_fill", AnimeTheme.ACCENT_CYAN, v -> switchTab(TAB_COLLECTION, true)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private View quickCatTile(String label, String icon, int color, View.OnClickListener click) {
        LinearLayout tile = col();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(2), dp(5), dp(2), dp(5));

        FrameLayout box = new FrameLayout(this);
        box.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14), 0x223B82F6));
        box.addView(new ShadowIconView(this, icon, color),
                new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        tile.addView(box, new LinearLayout.LayoutParams(dp(44), dp(44)));

        tile.addView(text(label, 10.5f, AnimeTheme.TEXT_SEC, true), margins(wrap(), 0, 5, 0, 0));
        tile.setOnClickListener(click);
        AnimeTheme.applyPressScale(tile);
        return tile;
    }

    private View buildContinueWatchingStrip(List<AnimeStore.HistoryEntry> hist) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(14), 0, dp(14), 0);

        // Deduplicate by animeId for home strip
        Map<String, AnimeStore.HistoryEntry> latestByAnime = new LinkedHashMap<>();
        for (AnimeStore.HistoryEntry h : hist) {
            if (!latestByAnime.containsKey(h.animeId)) {
                latestByAnime.put(h.animeId, h);
            }
            if (latestByAnime.size() >= 10) break;
        }

        for (final AnimeStore.HistoryEntry h : latestByAnime.values()) {
            LinearLayout card = col();
            int cardW = dp(136);
            int thumbH = dp(82);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);

            FrameLayout tb = new FrameLayout(this);
            tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(11)));
            tb.setClipToOutline(true);

            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, h.poster);
            tb.addView(iv, matchFrame());

            View sc = new View(this);
            sc.setBackground(AnimeTheme.posterBottomScrim());
            tb.addView(sc, matchFrame());

            // Center translucent play icon
            FrameLayout playBadge = new FrameLayout(this);
            playBadge.setBackground(AnimeTheme.pill(Color.parseColor("#990B0D13"), Color.parseColor("#66FFFFFF"), dp(1)));
            playBadge.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                    new FrameLayout.LayoutParams(dp(11), dp(11), Gravity.CENTER));
            tb.addView(playBadge, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));

            // Bottom-left Eps badge
            TextView epBadge = text(h.displayEpLabel(), 9.2f, Color.WHITE, true);
            epBadge.setPadding(dp(6), dp(2), dp(6), dp(2));
            epBadge.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC0B0D13"), 0, 0, dp(5)));
            FrameLayout.LayoutParams epLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
            epLp.setMargins(dp(5), 0, 0, dp(7));
            tb.addView(epBadge, epLp);

            // Thin crimson progress bar at bottom edge (signature reference detail)
            FrameLayout progTrack = new FrameLayout(this);
            progTrack.setBackgroundColor(Color.parseColor("#66FFFFFF"));
            View progFill = new View(this);
            progFill.setBackgroundColor(AnimeTheme.PROGRESS);
            int fillW = Math.max(dp(10), Math.round(cardW * h.progressRatio()));
            progTrack.addView(progFill, new FrameLayout.LayoutParams(fillW, ViewGroup.LayoutParams.MATCH_PARENT));
            tb.addView(progTrack, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.BOTTOM));

            card.addView(tb, new LinearLayout.LayoutParams(cardW, thumbH));

            TextView t1 = text(h.animeTitle, 11.2f, AnimeTheme.TEXT, true);
            t1.setMaxLines(1);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            card.addView(t1, margins(match(), 1, 5, 1, 0));

            card.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
            AnimeTheme.applyPressScale(card);
            r.addView(card, lp);
        }
        hsv.addView(r);
        return hsv;
    }

    private View buildGenreChipCloud(List<AnimeApi.GenreItem> genres) {
        LinearLayout wrap = col();
        int screenW = getResources().getDisplayMetrics().widthPixels - dp(28);
        LinearLayout currentRow = row();
        int used = 0;
        int maxCount = Math.min(genres.size(), 18);

        for (int i = 0; i < maxCount; i++) {
            final AnimeApi.GenreItem g = genres.get(i);
            TextView chip = text(g.title, 11.2f, AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            chip.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x333B82F6));
            chip.setOnClickListener(v -> {
                exploreMode = EXPLORE_GENRE;
                activeGenreSlug = g.genreId;
                activeGenreLabel = g.title;
                switchTab(TAB_EXPLORE, true);
                renderGenreChips();
                loadGenrePage(g.genreId, g.title, true);
            });
            AnimeTheme.applyPressScale(chip);

            int estW = dp(g.title.length() * 7 + 30);
            if (used > 0 && used + estW > screenW) {
                wrap.addView(currentRow, margins(match(), 0, 0, 0, 7));
                currentRow = row();
                used = 0;
            }
            LinearLayout.LayoutParams lp = wrap();
            lp.rightMargin = dp(7);
            currentRow.addView(chip, lp);
            used += estW;
        }
        if (currentRow.getChildCount() > 0) {
            wrap.addView(currentRow, match());
        }
        return wrap;
    }

    private View buildRankedCarousel(List<AnimeApi.AnimeItem> items) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(14), 0, dp(14), 0);

        for (int i = 0; i < items.size(); i++) {
            AnimeApi.AnimeItem it = items.get(i);
            View card = buildCompactPosterCard(it, dp(116), false, i + 1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(116), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            r.addView(card, lp);
        }
        hsv.addView(r);
        return hsv;
    }

    private void addThreeColGrid(LinearLayout container, List<AnimeApi.AnimeItem> items, boolean ongoingMode) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.max(dp(92), (screenW - dp(24) - dp(16)) / 3);

        for (int i = 0; i < items.size(); i += 3) {
            LinearLayout r = row();
            for (int c = 0; c < 3; c++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (c < 2) lp.rightMargin = dp(8);
                int idx = i + c;
                if (idx < items.size()) {
                    r.addView(buildCompactPosterCard(items.get(idx), cardW, ongoingMode, 0), lp);
                } else {
                    r.addView(new View(this), lp);
                }
            }
            container.addView(r, margins(match(), 0, 0, 0, 12));
        }
    }

    private View buildCompactPosterCard(AnimeApi.AnimeItem item, int widthPx, boolean showEpOverlay, int rankNumber) {
        LinearLayout c = col();

        FrameLayout pBox = new FrameLayout(this);
        int imgH = Math.round(widthPx * 1.42f);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(11)));
        pBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(img, item.poster);
        pBox.addView(img, matchFrame());

        View bottomScrim = new View(this);
        bottomScrim.setBackground(AnimeTheme.posterBottomScrim());
        pBox.addView(bottomScrim, matchFrame());

        // Top-left badge (Rank or Ongoing/Tamat)
        if (rankNumber > 0) {
            int rankBg = rankNumber == 1 ? Color.parseColor("#F59E0B")
                    : rankNumber == 2 ? Color.parseColor("#94A3B8")
                    : rankNumber == 3 ? Color.parseColor("#C2410C")
                    : Color.parseColor("#CC0B0D13");
            TextView rk = text("#" + rankNumber, 10f, Color.WHITE, true);
            rk.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
            rk.setBackground(AnimeTheme.roundRect(rankBg, 0, 0, dp(6)));
            FrameLayout.LayoutParams rLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            rLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(rk, rLp);
        } else if (showEpOverlay && !item.releaseDay.isEmpty()) {
            TextView day = text(shortDay(item.releaseDay), 8.2f, Color.WHITE, true);
            day.setPadding(dp(5.5f), dp(2), dp(5.5f), dp(2));
            day.setBackground(AnimeTheme.roundRect(Color.parseColor("#DD3B82F6"), 0, 0, dp(5)));
            FrameLayout.LayoutParams dLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            dLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(day, dLp);
        } else if (!showEpOverlay && "Completed".equalsIgnoreCase(item.status)) {
            TextView tamat = text("TAMAT", 7.8f, Color.WHITE, true);
            tamat.setPadding(dp(5), dp(2), dp(5), dp(2));
            tamat.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC10B981"), 0, 0, dp(5)));
            FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            tLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(tamat, tLp);
        }

        // Top-right gold star score badge
        if (!item.score.isEmpty()) {
            LinearLayout scPill = row();
            scPill.setGravity(Gravity.CENTER_VERTICAL);
            scPill.setPadding(dp(5), dp(2), dp(5), dp(2));
            scPill.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC0B0D13"), 0, 0, dp(5)));
            scPill.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                    margins(new LinearLayout.LayoutParams(dp(9), dp(9)), 0, 0, 3, 0));
            scPill.addView(text(item.score, 8.5f, AnimeTheme.TEXT, true));
            FrameLayout.LayoutParams trLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            trLp.setMargins(0, dp(5), dp(5), 0);
            pBox.addView(scPill, trLp);
        }

        // Bottom-left Episode badge inside poster (signature reference look)
        String epLabel = !item.episodes.isEmpty() ? "Eps " + item.episodes : "SUB INDO";
        TextView epTv = text(epLabel, 8.8f, Color.WHITE, true);
        epTv.setPadding(dp(6), dp(2), dp(6), dp(2));
        epTv.setBackground(AnimeTheme.roundRect(Color.parseColor("#BB0B0D13"), 0, 0, dp(5)));
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        sLp.setMargins(dp(5), 0, 0, dp(5));
        pBox.addView(epTv, sLp);

        c.addView(pBox, new LinearLayout.LayoutParams(
                widthPx > 0 ? widthPx : ViewGroup.LayoutParams.MATCH_PARENT, imgH));

        TextView titleTv = text(item.title, 11f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setLineSpacing(0f, 1.14f);
        c.addView(titleTv, margins(match(), 1, 5, 1, 0));

        c.setOnClickListener(v -> openDetail(item.animeId));
        AnimeTheme.applyPressScale(c);
        return c;
    }

    // ===================== TAB 2: JADWAL (WEEKLY CALENDAR) =====================

    private View buildScheduleTab() {
        LinearLayout wrap = col();

        // Header with Semua / Favorit pill toggle
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(14), dp(14), dp(10));
        TextView title = text("Jadwal", 21f, AnimeTheme.TEXT, true);
        title.setLetterSpacing(-0.02f);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout seg = row();
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1)));
        schFilterAllBtn = text("Semua", 11.5f, Color.WHITE, true);
        schFilterFavBtn = text("Favorit", 11.5f, AnimeTheme.MUTED, true);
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
        header.addView(seg);
        wrap.addView(header, match());

        // 7-day calendar strip (Min..Sab)
        scheduleDayStrip = row();
        scheduleDayStrip.setPadding(dp(10), dp(2), dp(10), dp(12));
        wrap.addView(scheduleDayStrip, match());

        View div = new View(this);
        div.setBackgroundColor(AnimeTheme.STROKE_SOFT);
        wrap.addView(div, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        scheduleSpinner = new ProgressBar(this);
        scheduleSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(28);
        wrap.addView(scheduleSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        scheduleList = col();
        scheduleList.setPadding(dp(14), dp(12), dp(14), dp(96));
        sv.addView(scheduleList, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        refreshScheduleFilterUi();
        return wrap;
    }

    private void refreshScheduleFilterUi() {
        boolean all = "all".equals(scheduleFilter);
        schFilterAllBtn.setTextColor(all ? Color.WHITE : AnimeTheme.MUTED);
        schFilterAllBtn.setBackground(all ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        schFilterFavBtn.setTextColor(!all ? Color.WHITE : AnimeTheme.MUTED);
        schFilterFavBtn.setBackground(!all ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
    }

    private void loadSchedule() {
        scheduleSpinner.setVisibility(View.VISIBLE);
        scheduleList.removeAllViews();
        exec.execute(() -> {
            try {
                List<AnimeApi.ScheduleDay> days = AnimeApi.fetchSchedule();
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleDays = days;
                    renderScheduleStrip();
                    renderScheduleList();
                });
            } catch (Exception e) {
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleList.addView(errorBox(e.getMessage(), this::loadSchedule));
                });
            }
        });
    }

    private void renderScheduleStrip() {
        scheduleDayStrip.removeAllViews();
        String today = todayIndonesianDay();
        Calendar cal = Calendar.getInstance();
        int todayDow = cal.get(Calendar.DAY_OF_WEEK) - 1; // 0 = Sunday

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
                    ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(12))
                    : AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(12), 0x223B82F6));

            TextView dn = text(DAYS_SHORT[i], 10.5f, active ? Color.WHITE : AnimeTheme.MUTED, active);
            TextView dt = text(dateNum, 13.5f, active ? Color.WHITE : (isToday ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.TEXT), true);
            cell.addView(dn);
            cell.addView(dt, margins(wrap(), 0, 2, 0, 2));

            View dot = new View(this);
            dot.setBackground(AnimeTheme.pill(isToday ? (active ? Color.WHITE : AnimeTheme.ACCENT_LIGHT) : Color.TRANSPARENT, 0, 0));
            cell.addView(dot, new LinearLayout.LayoutParams(dp(4), dp(4)));

            cell.setOnClickListener(v -> {
                selectedDay = dayName;
                renderScheduleStrip();
                renderScheduleList();
                AnimeTheme.animateEnter(scheduleList, 0f, 8f, 200L);
            });
            scheduleDayStrip.addView(cell, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
    }

    private void renderScheduleList() {
        scheduleList.removeAllViews();
        if (scheduleDays == null || scheduleDays.isEmpty()) return;

        List<AnimeApi.AnimeItem> items = new ArrayList<>();
        for (AnimeApi.ScheduleDay d : scheduleDays) {
            if (d.day.equalsIgnoreCase(selectedDay)) {
                items.addAll(d.items);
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

        // Day heading row
        LinearLayout head = row();
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView dayTitle = text(selectedDay, 17f, AnimeTheme.TEXT, true);
        head.addView(dayTitle, margins(wrap(), 0, 0, 8, 0));
        if (selectedDay.equalsIgnoreCase(todayIndonesianDay())) {
            TextView nowBadge = text("HARI INI", 8.8f, Color.WHITE, true);
            nowBadge.setLetterSpacing(0.05f);
            nowBadge.setPadding(dp(8), dp(3), dp(8), dp(3));
            nowBadge.setBackground(AnimeTheme.pill(AnimeTheme.GREEN, 0, 0));
            head.addView(nowBadge);
        }
        View spacer = new View(this);
        head.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(text(items.size() + " anime", 11.5f, AnimeTheme.MUTED, false));
        scheduleList.addView(head, margins(match(), 0, 0, 0, 12));

        if (items.isEmpty()) {
            scheduleList.addView(emptyBox(
                    "fav".equals(scheduleFilter) ? "Belum ada favorit di hari ini" : "Jadwal kosong",
                    "fav".equals(scheduleFilter) ? "Simpan anime favoritmu untuk memantau rilisnya di sini." : "Tidak ada anime dijadwalkan untuk hari " + selectedDay));
            return;
        }

        for (final AnimeApi.AnimeItem it : items) {
            LinearLayout card = row();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(9), dp(9), dp(12), dp(9));
            card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(13), 0x223B82F6));

            FrameLayout tb = new FrameLayout(this);
            tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(9)));
            tb.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, it.poster);
            tb.addView(iv, matchFrame());
            card.addView(tb, margins(new LinearLayout.LayoutParams(dp(50), dp(68)), 0, 0, 12, 0));

            LinearLayout info = col();
            TextView t1 = text(it.title, 13.5f, AnimeTheme.TEXT, true);
            t1.setMaxLines(2);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(t1);
            info.addView(text("Ongoing  •  Sub Indo", 11f, AnimeTheme.ACCENT_LIGHT, false), margins(wrap(), 0, 4, 0, 0));
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            FrameLayout go = iconCircle("chevron_right", AnimeTheme.MUTED, AnimeTheme.SURFACE_2, 0, 30);
            card.addView(go, margins(new LinearLayout.LayoutParams(dp(30), dp(30)), 8, 0, 0, 0));

            card.setOnClickListener(v -> openDetail(it.animeId));
            AnimeTheme.applyPressScale(card);
            scheduleList.addView(card, margins(match(), 0, 0, 0, 9));
        }
    }

    // ===================== TAB 3: JELAJAH (ONGOING / TAMAT / GENRE / SEARCH) =====================

    private View buildExploreTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Jelajah", "Ongoing, Tamat, Genre & Pencarian"));

        // Search input bar
        LinearLayout searchBar = row();
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(13), dp(3), dp(6), dp(3));
        searchBar.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1)));
        searchBar.addView(new ShadowIconView(this, "search", AnimeTheme.MUTED),
                margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 8, 0));

        exploreSearchInput = new EditText(this);
        exploreSearchInput.setHint("Cari judul anime (cth: One Piece, Frieren)...");
        exploreSearchInput.setHintTextColor(AnimeTheme.DIM);
        exploreSearchInput.setTextColor(AnimeTheme.TEXT);
        exploreSearchInput.setTextSize(13f);
        exploreSearchInput.setBackground(null);
        exploreSearchInput.setSingleLine(true);
        exploreSearchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        exploreSearchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runExploreSearch(exploreSearchInput.getText().toString());
                return true;
            }
            return false;
        });
        searchBar.addView(exploreSearchInput, new LinearLayout.LayoutParams(0, dp(38), 1f));

        exploreClearBtn = new FrameLayout(this);
        exploreClearBtn.setVisibility(View.GONE);
        exploreClearBtn.addView(new ShadowIconView(this, "close", AnimeTheme.MUTED),
                new FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER));
        exploreClearBtn.setOnClickListener(v -> {
            exploreSearchInput.setText("");
            exploreMode = EXPLORE_ONGOING;
            refreshExploreModeUi();
            if (ongoingItems.isEmpty()) loadExploreOngoing(true);
            else renderExploreGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", true, true);
        });
        searchBar.addView(exploreClearBtn, margins(new LinearLayout.LayoutParams(dp(28), dp(28)), 2, 0, 4, 0));

        exploreSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                exploreClearBtn.setVisibility(s != null && s.length() > 0 ? View.VISIBLE : View.GONE);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        TextView goBtn = text("Cari", 12f, Color.WHITE, true);
        goBtn.setPadding(dp(15), dp(7.5f), dp(15), dp(7.5f));
        goBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        goBtn.setOnClickListener(v -> runExploreSearch(exploreSearchInput.getText().toString()));
        searchBar.addView(goBtn);
        wrap.addView(searchBar, margins(match(), 12, 0, 12, 10));

        // Category mode tabs
        exploreModeBar = row();
        exploreModeBar.setPadding(dp(3), dp(3), dp(3), dp(3));
        exploreModeBar.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1)));
        wrap.addView(exploreModeBar, margins(match(), 12, 0, 12, 9));

        // Genre chips scroll row
        exploreGenreScroll = new HorizontalScrollView(this);
        exploreGenreScroll.setHorizontalScrollBarEnabled(false);
        exploreGenreBox = row();
        exploreGenreBox.setPadding(dp(12), 0, dp(12), dp(8));
        exploreGenreScroll.addView(exploreGenreBox);
        wrap.addView(exploreGenreScroll, match());

        exploreStatus = text("", 11.5f, AnimeTheme.MUTED, false);
        wrap.addView(exploreStatus, margins(match(), 14, 0, 14, 6));

        exploreSpinner = new ProgressBar(this);
        exploreSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(20);
        wrap.addView(exploreSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout scrollContent = col();
        scrollContent.setPadding(dp(12), dp(2), dp(12), dp(96));

        exploreGrid = col();
        scrollContent.addView(exploreGrid, match());

        exploreLoadMoreBtn = text("Muat Lebih Banyak", 12.5f, AnimeTheme.ACCENT_LIGHT, true);
        exploreLoadMoreBtn.setGravity(Gravity.CENTER);
        exploreLoadMoreBtn.setPadding(dp(16), dp(11), dp(16), dp(11));
        exploreLoadMoreBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), 0x223B82F6));
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreLoadMoreBtn.setOnClickListener(v -> {
            if (EXPLORE_ONGOING.equals(exploreMode)) loadExploreOngoing(false);
            else if (EXPLORE_COMPLETED.equals(exploreMode)) loadExploreCompleted(false);
            else if (EXPLORE_GENRE.equals(exploreMode) && !activeGenreSlug.isEmpty())
                loadGenrePage(activeGenreSlug, activeGenreLabel, false);
        });
        scrollContent.addView(exploreLoadMoreBtn, margins(match(), 0, 8, 0, 4));

        sv.addView(scrollContent, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void refreshExploreModeUi() {
        if (exploreModeBar == null) return;
        exploreModeBar.removeAllViews();
        addExploreModeTab("Ongoing", EXPLORE_ONGOING);
        addExploreModeTab("Tamat", EXPLORE_COMPLETED);
        addExploreModeTab("Genre", EXPLORE_GENRE);
        exploreGenreScroll.setVisibility(EXPLORE_GENRE.equals(exploreMode) ? View.VISIBLE : View.GONE);
    }

    private void addExploreModeTab(String label, String mode) {
        boolean active = mode.equals(exploreMode);
        TextView tv = text(label, 12f, active ? Color.WHITE : AnimeTheme.MUTED, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(8), 0, dp(8));
        tv.setBackground(active ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        tv.setOnClickListener(v -> {
            exploreMode = mode;
            refreshExploreModeUi();
            if (EXPLORE_ONGOING.equals(mode)) {
                if (ongoingItems.isEmpty()) loadExploreOngoing(true);
                else renderExploreGrid(ongoingItems, "Ongoing • " + ongoingItems.size() + " anime", true, true);
            } else if (EXPLORE_COMPLETED.equals(mode)) {
                if (completedItems.isEmpty()) loadExploreCompleted(true);
                else renderExploreGrid(completedItems, "Tamat • " + completedItems.size() + " anime", false, true);
            } else if (EXPLORE_GENRE.equals(mode)) {
                if (genresList == null) loadGenres();
                else renderGenreChips();
            }
        });
        exploreModeBar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private void loadExploreOngoing(boolean reset) {
        if (reset) {
            ongoingPage = 1;
            ongoingItems.clear();
            exploreGrid.removeAllViews();
        } else {
            ongoingPage++;
        }
        exploreSpinner.setVisibility(View.VISIBLE);
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreStatus.setText("Memuat anime ongoing...");
        int targetPage = ongoingPage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = AnimeApi.fetchOngoing(targetPage);
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    ongoingItems.addAll(res);
                    renderExploreGrid(ongoingItems, "Sedang Tayang • " + ongoingItems.size() + " anime", true, !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    exploreStatus.setText("Gagal memuat ongoing.");
                    if (ongoingItems.isEmpty()) exploreGrid.addView(errorBox(e.getMessage(), () -> loadExploreOngoing(true)));
                });
            }
        });
    }

    private void loadExploreCompleted(boolean reset) {
        if (reset) {
            completedPage = 1;
            completedItems.clear();
            exploreGrid.removeAllViews();
        } else {
            completedPage++;
        }
        exploreSpinner.setVisibility(View.VISIBLE);
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreStatus.setText("Memuat anime tamat...");
        int targetPage = completedPage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = AnimeApi.fetchCompleted(targetPage);
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    completedItems.addAll(res);
                    renderExploreGrid(completedItems, "Anime Tamat • " + completedItems.size() + " anime", false, !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    exploreStatus.setText("Gagal memuat tamat.");
                    if (completedItems.isEmpty()) exploreGrid.addView(errorBox(e.getMessage(), () -> loadExploreCompleted(true)));
                });
            }
        });
    }

    private void loadGenres() {
        exploreSpinner.setVisibility(View.VISIBLE);
        exec.execute(() -> {
            try {
                List<AnimeApi.GenreItem> gs = AnimeApi.fetchGenres();
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    genresList = gs;
                    renderGenreChips();
                    if (activeGenreSlug.isEmpty() && !gs.isEmpty()) {
                        activeGenreSlug = gs.get(0).genreId;
                        activeGenreLabel = gs.get(0).title;
                        renderGenreChips();
                        loadGenrePage(activeGenreSlug, activeGenreLabel, true);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    exploreStatus.setText("Gagal memuat daftar genre.");
                });
            }
        });
    }

    private void renderGenreChips() {
        if (exploreGenreBox == null) return;
        exploreGenreBox.removeAllViews();
        if (genresList == null) return;
        for (AnimeApi.GenreItem g : genresList) {
            boolean active = g.genreId.equals(activeGenreSlug);
            TextView chip = text(g.title, 11.5f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(13), dp(6.5f), dp(13), dp(6.5f));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x223B82F6));
            chip.setOnClickListener(v -> {
                activeGenreSlug = g.genreId;
                activeGenreLabel = g.title;
                renderGenreChips();
                loadGenrePage(g.genreId, g.title, true);
            });
            exploreGenreBox.addView(chip, margins(wrap(), 0, 0, 6, 0));
        }
    }

    private void loadGenrePage(String slug, String label, boolean reset) {
        if (reset) {
            genrePage = 1;
            genreItems.clear();
            exploreGrid.removeAllViews();
        } else {
            genrePage++;
        }
        exploreSpinner.setVisibility(View.VISIBLE);
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreStatus.setText("Memuat genre " + label + "...");
        int targetPage = genrePage;
        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = AnimeApi.fetchByGenre(slug, targetPage);
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    genreItems.addAll(res);
                    renderExploreGrid(genreItems, "Genre " + label + " • " + genreItems.size() + " anime", false, !res.isEmpty());
                });
            } catch (Exception e) {
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    exploreStatus.setText("Gagal memuat genre.");
                    if (genreItems.isEmpty()) exploreGrid.addView(errorBox(e.getMessage(), () -> loadGenrePage(slug, label, true)));
                });
            }
        });
    }

    private void runExploreSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            toast("Masukkan judul anime terlebih dahulu");
            return;
        }
        hideKeyboard();
        exploreMode = EXPLORE_SEARCH;
        refreshExploreModeUi();
        exploreSpinner.setVisibility(View.VISIBLE);
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreGrid.removeAllViews();
        exploreStatus.setText("Mencari \"" + q + "\"...");

        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> res = AnimeApi.search(q);
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    renderExploreGrid(res,
                            res.isEmpty() ? "Tidak ditemukan hasil untuk \"" + q + "\""
                                    : "Hasil pencarian \"" + q + "\" (" + res.size() + ")",
                            false, false);
                });
            } catch (Exception e) {
                main.post(() -> {
                    exploreSpinner.setVisibility(View.GONE);
                    exploreStatus.setText("Gagal mencari.");
                    exploreGrid.addView(errorBox(e.getMessage(), () -> runExploreSearch(q)));
                });
            }
        });
    }

    private void renderExploreGrid(List<AnimeApi.AnimeItem> items, String status, boolean ongoingMode, boolean canLoadMore) {
        exploreStatus.setText(status);
        exploreGrid.removeAllViews();
        if (items.isEmpty()) {
            exploreGrid.addView(emptyBox("Tidak ada anime", "Coba kata kunci atau kategori lain."));
            exploreLoadMoreBtn.setVisibility(View.GONE);
            return;
        }
        addThreeColGrid(exploreGrid, items, ongoingMode);
        exploreLoadMoreBtn.setVisibility(canLoadMore ? View.VISIBLE : View.GONE);
        AnimeTheme.animateEnter(exploreGrid, 0f, 6f, 200L);
    }

    // ===================== TAB 4: RIWAYAT (SINGLE / MULTI + LANJUTKAN BANNER) =====================

    private View buildHistoryTab() {
        LinearLayout wrap = col();

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(14), dp(14), dp(10));
        TextView title = text("Riwayat", 21f, AnimeTheme.TEXT, true);
        title.setLetterSpacing(-0.02f);
        header.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Single / Multi toggle
        LinearLayout seg = row();
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1)));
        histModeSingleBtn = text("Single", 11f, Color.WHITE, true);
        histModeMultiBtn = text("Multi", 11f, AnimeTheme.MUTED, true);
        histModeSingleBtn.setPadding(dp(11), dp(5.5f), dp(11), dp(5.5f));
        histModeMultiBtn.setPadding(dp(11), dp(5.5f), dp(11), dp(5.5f));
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
        clearAll.setContentDescription("Hapus Semua Riwayat");
        clearAll.setOnClickListener(v -> confirmClearHistory());
        header.addView(clearAll, new LinearLayout.LayoutParams(dp(34), dp(34)));

        wrap.addView(header, match());

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        historyBody = col();
        historyBody.setPadding(dp(14), dp(4), dp(14), dp(96));
        sv.addView(historyBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderHistoryBody() {
        if (historyBody == null) return;
        boolean isSingle = "single".equals(historyViewMode);
        histModeSingleBtn.setTextColor(isSingle ? Color.WHITE : AnimeTheme.MUTED);
        histModeSingleBtn.setBackground(isSingle ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);
        histModeMultiBtn.setTextColor(!isSingle ? Color.WHITE : AnimeTheme.MUTED);
        histModeMultiBtn.setBackground(!isSingle ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0) : null);

        historyBody.removeAllViews();
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (hist.isEmpty()) {
            historyBody.addView(emptyBox("Belum ada riwayat nonton", "Episode yang kamu putar di ShadowNime akan tersimpan di sini."));
            return;
        }

        // Featured LANJUTKAN banner card
        AnimeStore.HistoryEntry top = hist.get(0);
        FrameLayout banner = new FrameLayout(this);
        banner.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(16)));
        banner.setClipToOutline(true);
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bg, top.poster);
        banner.addView(bg, matchFrame());
        View sc = new View(this);
        sc.setBackground(AnimeTheme.detailScrim());
        banner.addView(sc, matchFrame());

        LinearLayout bRow = row();
        bRow.setGravity(Gravity.CENTER_VERTICAL);
        bRow.setPadding(dp(14), dp(14), dp(14), dp(14));
        LinearLayout bCol = col();
        TextView badge = text("LANJUTKAN", 8.8f, Color.WHITE, true);
        badge.setLetterSpacing(0.06f);
        badge.setPadding(dp(8), dp(2.5f), dp(8), dp(2.5f));
        badge.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        bCol.addView(badge, margins(wrap(), 0, 0, 0, 6));

        TextView bTitle = text(top.animeTitle, 15.5f, Color.WHITE, true);
        bTitle.setMaxLines(1);
        bTitle.setEllipsize(TextUtils.TruncateAt.END);
        bCol.addView(bTitle);

        String subInfo = top.displayEpLabel();
        if (top.progressSec > 0 && top.durationSec > 0) {
            subInfo += "  •  " + AnimeTheme.formatTime(top.progressSec) + " / " + AnimeTheme.formatTime(top.durationSec);
        } else if (top.timestamp > 0) {
            subInfo += "  •  " + AnimeStore.formatClock(top.timestamp);
        }
        bCol.addView(text(subInfo, 11f, AnimeTheme.TEXT_SEC, false), margins(wrap(), 0, 2, 0, 0));
        bRow.addView(bCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout playCircle = new FrameLayout(this);
        playCircle.setBackground(AnimeTheme.pill(Color.WHITE, 0, 0));
        playCircle.addView(new ShadowIconView(this, "play_fill", AnimeTheme.BG),
                new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        bRow.addView(playCircle, margins(new LinearLayout.LayoutParams(dp(42), dp(42)), 10, 0, 0, 0));

        banner.addView(bRow, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        banner.setOnClickListener(v -> launchPlayer(top.episodeId, top.animeId, top.animeTitle, top.poster, top.episodeTitle));
        AnimeTheme.applyPressScale(banner);
        historyBody.addView(banner, margins(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(122)), 0, 2, 0, 16));

        // Group by date
        Map<String, List<AnimeStore.HistoryEntry>> groups = new LinkedHashMap<>();
        for (AnimeStore.HistoryEntry h : hist) {
            String key = AnimeStore.formatDateGroup(h.timestamp);
            if (!groups.containsKey(key)) groups.put(key, new ArrayList<>());
            groups.get(key).add(h);
        }

        for (Map.Entry<String, List<AnimeStore.HistoryEntry>> ge : groups.entrySet()) {
            historyBody.addView(text("|  " + ge.getKey(), 10.5f, AnimeTheme.MUTED, true),
                    margins(wrap(), 2, 4, 0, 8));

            if (isSingle) {
                for (final AnimeStore.HistoryEntry h : ge.getValue()) {
                    historyBody.addView(buildHistorySingleCard(h), margins(match(), 0, 0, 0, 9));
                }
            } else {
                // Multi mode: group episodes per anime within each date
                Map<String, List<AnimeStore.HistoryEntry>> byAnime = new LinkedHashMap<>();
                for (AnimeStore.HistoryEntry h : ge.getValue()) {
                    if (!byAnime.containsKey(h.animeId)) byAnime.put(h.animeId, new ArrayList<>());
                    byAnime.get(h.animeId).add(h);
                }
                for (List<AnimeStore.HistoryEntry> epGroup : byAnime.values()) {
                    historyBody.addView(buildHistoryMultiCard(epGroup), margins(match(), 0, 0, 0, 9));
                }
            }
        }
    }

    private View buildHistorySingleCard(final AnimeStore.HistoryEntry h) {
        LinearLayout card = row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(9), dp(9), dp(10), dp(9));
        card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(13), 0x223B82F6));

        FrameLayout tb = new FrameLayout(this);
        tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(9)));
        tb.setClipToOutline(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(iv, h.poster);
        tb.addView(iv, matchFrame());
        card.addView(tb, margins(new LinearLayout.LayoutParams(dp(56), dp(74)), 0, 0, 12, 0));

        LinearLayout info = col();
        TextView t1 = text(h.animeTitle, 13.5f, AnimeTheme.TEXT, true);
        t1.setMaxLines(1);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t1);

        LinearLayout meta = row();
        meta.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(text(h.displayEpLabel(), 11.2f, AnimeTheme.ACCENT_LIGHT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        String rightTime = h.progressSec > 0 && h.durationSec > 0
                ? AnimeTheme.formatTime(h.progressSec) + " / " + AnimeTheme.formatTime(h.durationSec)
                : AnimeStore.formatClock(h.timestamp);
        meta.addView(text(rightTime, 10.2f, AnimeTheme.MUTED, false));
        info.addView(meta, margins(match(), 0, 4, 0, 7));

        // Crimson progress bar
        FrameLayout track = new FrameLayout(this);
        track.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_3, 0, 0));
        View fill = new View(this);
        fill.setBackground(AnimeTheme.pill(AnimeTheme.PROGRESS, 0, 0));
        LinearLayout progRow = row();
        progRow.addView(fill, new LinearLayout.LayoutParams(0, dp(3.5f), h.progressRatio()));
        View rem = new View(this);
        progRow.addView(rem, new LinearLayout.LayoutParams(0, dp(3.5f), Math.max(0.01f, 1f - h.progressRatio())));
        track.addView(progRow, matchFrame());
        info.addView(track, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3.5f)));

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
        card.setPadding(dp(9), dp(9), dp(12), dp(9));
        card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(13), 0x223B82F6));

        FrameLayout tb = new FrameLayout(this);
        tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(9)));
        tb.setClipToOutline(true);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(iv, first.poster);
        tb.addView(iv, matchFrame());
        TextView cntBadge = text(epGroup.size() + " eps", 8.5f, Color.WHITE, true);
        cntBadge.setPadding(dp(5), dp(1.5f), dp(5), dp(1.5f));
        cntBadge.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC3B82F6"), 0, 0, dp(4)));
        FrameLayout.LayoutParams cbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        cbLp.setMargins(dp(4), 0, 0, dp(4));
        tb.addView(cntBadge, cbLp);
        card.addView(tb, margins(new LinearLayout.LayoutParams(dp(56), dp(74)), 0, 0, 12, 0));

        LinearLayout info = col();
        TextView t1 = text(first.animeTitle, 13.5f, AnimeTheme.TEXT, true);
        t1.setMaxLines(1);
        t1.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(t1, margins(match(), 0, 0, 0, 8));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout epRow = row();
        for (final AnimeStore.HistoryEntry h : epGroup) {
            TextView epPill = text(h.displayEpLabel(), 10.5f, AnimeTheme.TEXT, true);
            epPill.setPadding(dp(11), dp(5), dp(11), dp(5));
            epPill.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(7), 0x333B82F6));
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
                    toast("Riwayat dibersihkan");
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    // ===================== TAB 5: KOLEKSI (BOOKMARKS 3-COL + FILTER + SORT) =====================

    private View buildCollectionTab() {
        LinearLayout wrap = col();

        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14), dp(14), dp(14), dp(6));
        LinearLayout hc = col();
        TextView title = text("Koleksi", 21f, AnimeTheme.TEXT, true);
        title.setLetterSpacing(-0.02f);
        hc.addView(title);
        colSummaryText = text("0 anime tersimpan", 11.5f, AnimeTheme.MUTED, false);
        hc.addView(colSummaryText, margins(wrap(), 0, 2, 0, 0));
        header.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        colSortBtn = text("Urut: Terbaru", 11f, AnimeTheme.ACCENT_LIGHT, true);
        colSortBtn.setPadding(dp(12), dp(6.5f), dp(12), dp(6.5f));
        colSortBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), 0x223B82F6));
        colSortBtn.setOnClickListener(v -> {
            if ("recent".equals(collectionSort)) collectionSort = "title";
            else if ("title".equals(collectionSort)) collectionSort = "score";
            else collectionSort = "recent";
            renderCollectionBody();
        });
        header.addView(colSortBtn);
        wrap.addView(header, match());

        HorizontalScrollView fhsv = new HorizontalScrollView(this);
        fhsv.setHorizontalScrollBarEnabled(false);
        colFilterBar = row();
        colFilterBar.setPadding(dp(14), dp(4), dp(14), dp(10));
        fhsv.addView(colFilterBar);
        wrap.addView(fhsv, match());

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        collectionBody = col();
        collectionBody.setPadding(dp(12), dp(2), dp(12), dp(96));
        sv.addView(collectionBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderCollectionBody() {
        if (collectionBody == null) return;
        List<AnimeApi.AnimeItem> all = store.getFavorites();
        List<AnimeApi.AnimeItem> ongoing = new ArrayList<>();
        List<AnimeApi.AnimeItem> completed = new ArrayList<>();
        for (AnimeApi.AnimeItem it : all) {
            if ("Completed".equalsIgnoreCase(it.status)) completed.add(it);
            else ongoing.add(it);
        }

        colSummaryText.setText(all.size() + " anime tersimpan  •  " + ongoing.size() + " ongoing");
        colSortBtn.setText("title".equals(collectionSort) ? "Urut: A-Z"
                : "score".equals(collectionSort) ? "Urut: Rating" : "Urut: Terbaru");

        colFilterBar.removeAllViews();
        addColFilterPill("Semua " + all.size(), "all");
        addColFilterPill("Ongoing " + ongoing.size(), "ongoing");
        addColFilterPill("Tamat " + completed.size(), "completed");

        collectionBody.removeAllViews();
        if (all.isEmpty()) {
            collectionBody.addView(emptyBox("Koleksi masih kosong", "Tekan Simpan pada halaman detail anime untuk memasukkannya ke sini."));
            return;
        }

        sortItems(ongoing);
        sortItems(completed);

        if (("all".equals(collectionFilter) || "ongoing".equals(collectionFilter)) && !ongoing.isEmpty()) {
            collectionBody.addView(sectionHeader("ONGOING (" + ongoing.size() + ")", null, null),
                    margins(match(), 2, 0, 2, 10));
            addThreeColGrid(collectionBody, ongoing, true);
        }
        if (("all".equals(collectionFilter) || "completed".equals(collectionFilter)) && !completed.isEmpty()) {
            collectionBody.addView(sectionHeader("COMPLETED (" + completed.size() + ")", null, null),
                    margins(match(), 2, 8, 2, 10));
            addThreeColGrid(collectionBody, completed, false);
        }
    }

    private void addColFilterPill(String label, String key) {
        boolean active = key.equals(collectionFilter);
        TextView tv = text(label, 11.5f, active ? Color.WHITE : AnimeTheme.MUTED, true);
        tv.setPadding(dp(14), dp(7), dp(14), dp(7));
        tv.setBackground(active
                ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                : AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x223B82F6));
        tv.setOnClickListener(v -> {
            collectionFilter = key;
            renderCollectionBody();
        });
        colFilterBar.addView(tv, margins(wrap(), 0, 0, 8, 0));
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

    // ===================== ANIME DETAIL OVERLAY (WITH LIST/GRID TOGGLE & PROGRESS) =====================

    private void openDetail(String animeId) {
        if (animeId == null || animeId.trim().isEmpty()) {
            toast("ID anime tidak valid");
            return;
        }
        episodesReversed = false;
        openDetailData = null;
        detailOverlay.removeAllViews();
        detailOverlay.setVisibility(View.VISIBLE);
        AnimeTheme.animateEnter(detailOverlay, 0f, 22f, 240L);

        LinearLayout shell = col();
        shell.addView(detailTopBar("Detail Anime", null));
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
                    detailOverlay.removeAllViews();
                    LinearLayout err = col();
                    err.addView(detailTopBar("Detail Anime", null));
                    err.addView(errorBox(e.getMessage(), () -> openDetail(animeId)), margins(match(), 16, 24, 16, 16));
                    detailOverlay.addView(err, matchFrame());
                });
            }
        });
    }

    private void closeDetail() {
        detailOverlay.animate().cancel();
        detailOverlay.animate()
                .alpha(0f)
                .translationY(dp(24))
                .setDuration(190L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    detailOverlay.setVisibility(View.GONE);
                    detailOverlay.removeAllViews();
                    detailOverlay.setAlpha(1f);
                    detailOverlay.setTranslationY(0f);
                    openDetailData = null;
                }).start();
    }

    private View detailTopBar(String title, Runnable onFavClick) {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(12), dp(12), dp(10));

        FrameLayout back = iconCircle("arrow_left", Color.WHITE, Color.parseColor("#990B0D13"), Color.parseColor("#44FFFFFF"), 38);
        back.setOnClickListener(v -> closeDetail());
        bar.addView(back, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 10, 0));

        TextView tv = text(title, 15f, Color.WHITE, true);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (onFavClick != null) {
            FrameLayout fav = iconCircle("bookmark", Color.WHITE, Color.parseColor("#990B0D13"), Color.parseColor("#44FFFFFF"), 38);
            fav.setOnClickListener(v -> onFavClick.run());
            bar.addView(fav, new LinearLayout.LayoutParams(dp(38), dp(38)));
        }
        return bar;
    }

    private void renderDetail(final AnimeApi.AnimeDetail d, boolean animate) {
        detailOverlay.removeAllViews();

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(0, 0, 0, dp(36));

        final AnimeApi.AnimeItem itemForFav = new AnimeApi.AnimeItem(d.animeId, d.title, d.poster, d.episodes, d.score, "", "", d.status);

        // Full-bleed backdrop
        FrameLayout banner = new FrameLayout(this);
        banner.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(235)));
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bg, d.poster);
        banner.addView(bg, matchFrame());
        View sc = new View(this);
        sc.setBackground(AnimeTheme.detailScrim());
        banner.addView(sc, matchFrame());
        banner.addView(detailTopBar("", null), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        body.addView(banner, match());

        // Main detail column pulled over scrim
        LinearLayout mainInfo = col();
        mainInfo.setPadding(dp(14), 0, dp(14), 0);

        // Schedule / Status banner pill (matches ref1.mp4 amber notice card)
        boolean ongoing = d.status.toLowerCase(Locale.US).contains("ongoing");
        LinearLayout statusCard = row();
        statusCard.setGravity(Gravity.CENTER_VERTICAL);
        statusCard.setPadding(dp(12), dp(9), dp(12), dp(9));
        statusCard.setBackground(AnimeTheme.roundRect(
                ongoing ? AnimeTheme.GOLD_SOFT : AnimeTheme.GREEN_SOFT,
                ongoing ? AnimeTheme.GOLD_BORDER : Color.parseColor("#5510B981"),
                dp(1), dp(12)));
        statusCard.addView(new ShadowIconView(this, "calendar", ongoing ? AnimeTheme.GOLD : AnimeTheme.GREEN),
                margins(new LinearLayout.LayoutParams(dp(16), dp(16)), 0, 0, 9, 0));
        LinearLayout scCol = col();
        scCol.addView(text(ongoing ? "Status: Ongoing (Sub Indo)" : "Status: " + (d.status.isEmpty() ? "Tamat" : d.status),
                11.5f, ongoing ? AnimeTheme.GOLD : AnimeTheme.GREEN, true));
        String extraInfo = !d.aired.isEmpty() ? "Rilis: " + d.aired : (!d.duration.isEmpty() ? "Durasi: " + d.duration : "Tersedia untuk streaming gratis");
        scCol.addView(text(extraInfo, 10.2f, AnimeTheme.TEXT_SEC, false));
        statusCard.addView(scCol);
        mainInfo.addView(statusCard, margins(match(), 0, 0, 0, 12));

        // Large Bold Title + alt Japanese title
        TextView titleTv = text(d.title, 22f, Color.WHITE, true);
        titleTv.setLetterSpacing(-0.02f);
        titleTv.setLineSpacing(0f, 1.08f);
        mainInfo.addView(titleTv);
        if (!d.japanese.isEmpty()) {
            mainInfo.addView(text(d.japanese, 11.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 4, 0, 10));
        }

        // Metadata pills inline
        LinearLayout metaRow = row();
        metaRow.setGravity(Gravity.CENTER_VERTICAL);
        if (!d.score.isEmpty()) {
            LinearLayout scBadge = row();
            scBadge.setGravity(Gravity.CENTER_VERTICAL);
            scBadge.addView(new ShadowIconView(this, "star", AnimeTheme.GOLD),
                    margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 0, 0, 4, 0));
            scBadge.addView(text(d.score, 11.5f, AnimeTheme.GOLD, true));
            metaRow.addView(scBadge, margins(wrap(), 0, 0, 10, 0));
        }
        if (!d.studios.isEmpty()) {
            metaRow.addView(text(d.studios, 11f, AnimeTheme.TEXT_SEC, true), margins(wrap(), 0, 0, 10, 0));
        }
        if (!d.type.isEmpty()) {
            metaRow.addView(miniBadge(d.type, AnimeTheme.SURFACE_2, AnimeTheme.TEXT_SEC), margins(wrap(), 0, 0, 6, 0));
        }
        if (!d.duration.isEmpty()) {
            metaRow.addView(miniBadge(d.duration, AnimeTheme.SURFACE_2, AnimeTheme.MUTED));
        }
        HorizontalScrollView metaScroll = new HorizontalScrollView(this);
        metaScroll.setHorizontalScrollBarEnabled(false);
        metaScroll.addView(metaRow);
        mainInfo.addView(metaScroll, margins(match(), 0, 4, 0, 10));

        // Genres chips
        if (!d.genres.isEmpty()) {
            HorizontalScrollView gh = new HorizontalScrollView(this);
            gh.setHorizontalScrollBarEnabled(false);
            LinearLayout gr = row();
            for (final AnimeApi.GenreItem g : d.genres) {
                TextView chip = text(g.title, 11f, AnimeTheme.TEXT_SEC, true);
                chip.setPadding(dp(11), dp(5.5f), dp(11), dp(5.5f));
                chip.setBackground(AnimeTheme.pill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1)));
                chip.setOnClickListener(v -> {
                    closeDetail();
                    exploreMode = EXPLORE_GENRE;
                    activeGenreSlug = g.genreId;
                    activeGenreLabel = g.title;
                    switchTab(TAB_EXPLORE, true);
                    renderGenreChips();
                    loadGenrePage(g.genreId, g.title, true);
                });
                gr.addView(chip, margins(wrap(), 0, 0, 6, 0));
            }
            gh.addView(gr);
            mainInfo.addView(gh, margins(match(), 0, 0, 0, 16));
        }

        // Action Buttons (Lanjut Eps X / Tonton Ep 1 + Simpan)
        AnimeStore.HistoryEntry lastWatch = store.getLatestHistoryForAnime(d.animeId);
        final AnimeApi.EpisodeItem firstEp = !d.episodeList.isEmpty() ? d.episodeList.get(d.episodeList.size() - 1) : null;
        final String ctaEpId = lastWatch != null ? lastWatch.episodeId : (firstEp != null ? firstEp.episodeId : "");
        final String ctaEpTitle = lastWatch != null ? lastWatch.episodeTitle : (firstEp != null ? firstEp.title : "");
        final String ctaLabel = lastWatch != null
                ? "Lanjut " + lastWatch.displayEpLabel()
                : (firstEp != null ? "Tonton Ep " + firstEp.eps : "Belum Ada Ep");

        LinearLayout actions = row();
        LinearLayout playCol = col();
        playCol.setGravity(Gravity.CENTER);
        LinearLayout playBtn = row();
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setPadding(dp(16), dp(13), dp(16), dp(13));
        playBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        playBtn.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 8, 0));
        playBtn.addView(text(ctaLabel, 13.5f, Color.WHITE, true));
        playBtn.setOnClickListener(v -> {
            if (!ctaEpId.isEmpty()) launchPlayer(ctaEpId, d.animeId, d.title, d.poster, ctaEpTitle);
            else toast("Belum ada episode tersedia.");
        });
        AnimeTheme.applyPressScale(playBtn);
        playCol.addView(playBtn, match());
        if (lastWatch != null && lastWatch.progressSec > 0 && lastWatch.durationSec > 0) {
            playCol.addView(text(AnimeTheme.formatTime(lastWatch.progressSec) + " / " + AnimeTheme.formatTime(lastWatch.durationSec),
                    10f, AnimeTheme.MUTED, false), margins(wrap(), 0, 4, 0, 0));
        }
        actions.addView(playCol, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 10, 0));

        boolean isFav = store.isFavorite(d.animeId);
        LinearLayout favBtn = row();
        favBtn.setGravity(Gravity.CENTER);
        favBtn.setPadding(dp(18), dp(13), dp(18), dp(13));
        favBtn.setBackground(AnimeTheme.ripplePill(
                isFav ? AnimeTheme.GREEN_SOFT : AnimeTheme.SURFACE_2,
                isFav ? Color.parseColor("#6610B981") : AnimeTheme.STROKE, dp(1), 0x223B82F6));
        ShadowIconView favIco = new ShadowIconView(this, isFav ? "bookmark_fill" : "bookmark", isFav ? AnimeTheme.GREEN : AnimeTheme.TEXT);
        TextView favTv = text(isFav ? "Tersimpan" : "Simpan", 13f, isFav ? AnimeTheme.GREEN : AnimeTheme.TEXT, true);
        favBtn.addView(favIco, margins(new LinearLayout.LayoutParams(dp(14), dp(14)), 0, 0, 6, 0));
        favBtn.addView(favTv);
        favBtn.setOnClickListener(v -> {
            boolean added = store.toggleFavorite(itemForFav);
            favIco.setIconName(added ? "bookmark_fill" : "bookmark");
            favIco.setIconColor(added ? AnimeTheme.GREEN : AnimeTheme.TEXT);
            favTv.setText(added ? "Tersimpan" : "Simpan");
            favTv.setTextColor(added ? AnimeTheme.GREEN : AnimeTheme.TEXT);
            favBtn.setBackground(AnimeTheme.ripplePill(
                    added ? AnimeTheme.GREEN_SOFT : AnimeTheme.SURFACE_2,
                    added ? Color.parseColor("#6610B981") : AnimeTheme.STROKE, dp(1), 0x223B82F6));
            toast(added ? "Disimpan ke Koleksi" : "Dihapus dari Koleksi");
        });
        AnimeTheme.applyPressScale(favBtn);
        actions.addView(favBtn, wrap());
        mainInfo.addView(actions, margins(match(), 0, 0, 0, 18));

        // Synopsis (collapsible if long)
        String syn = d.synopsis.isEmpty() ? "Sinopsis belum tersedia. Pilih episode di bawah untuk langsung menonton subtitle Indonesia." : d.synopsis;
        mainInfo.addView(text("Sinopsis", 15f, AnimeTheme.TEXT, true), margins(wrap(), 0, 0, 0, 6));
        final TextView synTv = text(syn, 12.2f, AnimeTheme.TEXT_SEC, false);
        synTv.setLineSpacing(0f, 1.35f);
        mainInfo.addView(synTv, match());
        if (syn.length() > 190) {
            synTv.setMaxLines(4);
            synTv.setEllipsize(TextUtils.TruncateAt.END);
            final boolean[] expanded = {false};
            TextView toggle = text("Selengkapnya", 11.5f, AnimeTheme.ACCENT_LIGHT, true);
            toggle.setPadding(0, dp(4), 0, dp(4));
            toggle.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                synTv.setMaxLines(expanded[0] ? 50 : 4);
                toggle.setText(expanded[0] ? "Sembunyikan" : "Selengkapnya");
            });
            mainInfo.addView(toggle, margins(wrap(), 0, 2, 0, 0));
        }

        // Episodes section (Grid / List toggle + Sort toggle + progress bars)
        LinearLayout epHead = row();
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        epHead.addView(text("Episodes (" + d.episodeList.size() + ")", 15.5f, AnimeTheme.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final LinearLayout viewToggle = row();
        viewToggle.setGravity(Gravity.CENTER);
        viewToggle.setPadding(dp(10), dp(6), dp(10), dp(6));
        viewToggle.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x223B82F6));
        final ShadowIconView vtIco = new ShadowIconView(this, "list".equals(episodeViewMode) ? "list" : "grid", AnimeTheme.TEXT_SEC);
        final TextView vtTv = text("list".equals(episodeViewMode) ? "List" : "Grid", 11f, AnimeTheme.TEXT_SEC, true);
        viewToggle.addView(vtIco, margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 5, 0));
        viewToggle.addView(vtTv);
        epHead.addView(viewToggle, margins(wrap(), 0, 0, 8, 0));

        LinearLayout sortBtn = row();
        sortBtn.setGravity(Gravity.CENTER);
        sortBtn.setPadding(dp(10), dp(6), dp(10), dp(6));
        sortBtn.setBackground(AnimeTheme.ripplePill(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), 0x223B82F6));
        sortBtn.addView(new ShadowIconView(this, "sort", AnimeTheme.ACCENT_LIGHT),
                margins(new LinearLayout.LayoutParams(dp(13), dp(13)), 0, 0, 4, 0));
        sortBtn.addView(text("Urut", 11f, AnimeTheme.ACCENT_LIGHT, true));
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
                            prog != null ? Color.parseColor("#181D2B") : AnimeTheme.SURFACE,
                            prog != null ? AnimeTheme.ACCENT_BORDER : AnimeTheme.STROKE,
                            dp(1), dp(12), 0x333B82F6));

                    LinearLayout topR = row();
                    topR.setGravity(Gravity.CENTER_VERTICAL);

                    FrameLayout numBox = new FrameLayout(this);
                    numBox.setBackground(AnimeTheme.roundRect(
                            prog != null ? AnimeTheme.ACCENT_SOFT : AnimeTheme.SURFACE_2, 0, 0, dp(8)));
                    numBox.addView(text(ep.eps, 12f, prog != null ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.TEXT, true),
                            new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
                    topR.addView(numBox, margins(new LinearLayout.LayoutParams(dp(34), dp(34)), 0, 0, 11, 0));

                    LinearLayout tc = col();
                    tc.addView(text("Episode " + ep.eps, 13.5f, AnimeTheme.TEXT, true));
                    if (!ep.date.isEmpty()) {
                        tc.addView(text(ep.date, 10.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 1, 0, 0));
                    }
                    topR.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    if (prog != null && prog.progressSec > 0 && prog.durationSec > 0) {
                        topR.addView(text(AnimeTheme.formatTime(prog.progressSec) + "/" + AnimeTheme.formatTime(prog.durationSec),
                                10.2f, AnimeTheme.TEXT_SEC, false));
                    } else if (prog != null) {
                        topR.addView(miniBadge("Ditonton", AnimeTheme.GREEN_SOFT, AnimeTheme.GREEN));
                    } else {
                        topR.addView(new ShadowIconView(this, "play_fill", AnimeTheme.ACCENT_LIGHT),
                                new LinearLayout.LayoutParams(dp(12), dp(12)));
                    }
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
                                    prog != null ? AnimeTheme.ACCENT_BORDER : AnimeTheme.STROKE,
                                    dp(1), dp(10), 0x333B82F6));
                            btn.setClipToOutline(true);
                            btn.addView(text("Ep " + ep.eps, 12f, prog != null ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.TEXT, true),
                                    new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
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
            AnimeTheme.animateEnter(epContainer, 0f, 6f, 180L);
        });
        sortBtn.setOnClickListener(v -> {
            episodesReversed = !episodesReversed;
            fillEpisodes.run();
            AnimeTheme.animateEnter(epContainer, 0f, 6f, 180L);
        });
        fillEpisodes.run();
        mainInfo.addView(epContainer, match());

        body.addView(mainInfo, margins(match(), 0, -56, 0, 0));

        // Recommended carousel
        if (!d.recommended.isEmpty()) {
            body.addView(sectionHeader("Anime Terkait & Rekomendasi", null, null),
                    margins(match(), 14, 18, 14, 10));
            body.addView(buildRankedCarousel(d.recommended), match());
        }

        sv.addView(body, match());
        detailOverlay.addView(sv, matchFrame());
        if (animate) {
            AnimeTheme.animateEnter(sv, 0f, 10f, 220L);
        }
    }

    // ===================== SETTINGS OVERLAY (NO PREMIUM, NO LOGIN, NO CHAT) =====================

    private void openSettings() {
        settingsOverlay.removeAllViews();
        settingsOverlay.setVisibility(View.VISIBLE);
        AnimeTheme.animateEnter(settingsOverlay, 0f, 22f, 240L);

        LinearLayout shell = col();
        LinearLayout topBar = row();
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(12), dp(12), dp(12), dp(10));
        FrameLayout back = iconCircle("arrow_left", AnimeTheme.TEXT, AnimeTheme.SURFACE_2, AnimeTheme.STROKE, 38);
        back.setOnClickListener(v -> closeSettings());
        topBar.addView(back, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        topBar.addView(text("Pengaturan ShadowNime", 17f, AnimeTheme.TEXT, true));
        shell.addView(topBar, match());

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(dp(14), dp(8), dp(14), dp(32));

        // Clean ShadowNime hero card
        LinearLayout hero = row();
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setBackground(AnimeTheme.gradientRect(Color.parseColor("#182A4A"), AnimeTheme.SURFACE, AnimeTheme.ACCENT_BORDER, dp(1), dp(16)));
        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(AnimeTheme.gradientRect(AnimeTheme.ACCENT, AnimeTheme.ACCENT_CYAN, 0, 0, dp(12)));
        logo.addView(new ShadowIconView(this, "play_fill", Color.WHITE),
                new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
        hero.addView(logo, margins(new LinearLayout.LayoutParams(dp(46), dp(46)), 0, 0, 14, 0));
        LinearLayout hc = col();
        hc.addView(text("ShadowNime", 17.5f, Color.WHITE, true));
        hc.addView(text("Streaming Anime Sub Indo  •  Gratis & Tanpa Login", 11f, AnimeTheme.ACCENT_LIGHT, false),
                margins(wrap(), 0, 2, 0, 0));
        hero.addView(hc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(hero, margins(match(), 0, 0, 0, 18));

        body.addView(text("PEMUTARAN VIDEO", 10f, AnimeTheme.DIM, true), margins(wrap(), 4, 0, 0, 8));

        LinearLayout qRow = settingActionRow("sliders", AnimeTheme.ACCENT_LIGHT,
                "Kualitas Streaming Default", "Resolusi otomatis saat memutar episode",
                store.getDefaultQuality(), v -> showQualityDialog());
        setQualityVal = (TextView) qRow.getTag();
        body.addView(qRow, margins(match(), 0, 0, 0, 9));

        body.addView(settingToggleRow("skip_next", AnimeTheme.GREEN,
                "Auto-Next Episode", "Otomatis lanjut episode berikutnya saat video selesai",
                store.isAutoNext(), enabled -> store.setAutoNext(enabled)), margins(match(), 0, 0, 0, 9));

        LinearLayout sRow = settingActionRow("fast_forward", AnimeTheme.GOLD,
                "Durasi Skip Intro (OP)", "Lompat cepat saat menekan tombol Skip OP",
                store.getSkipIntroSec() + " dtk", v -> showSkipSecDialog());
        setSkipVal = (TextView) sRow.getTag();
        body.addView(sRow, margins(match(), 0, 0, 0, 9));

        LinearLayout spRow = settingActionRow("gauge", AnimeTheme.ACCENT_CYAN,
                "Kecepatan Putar Default", "Atur kecepatan default video player",
                formatSpeed(store.getPlaybackSpeed()), v -> showSpeedDialog());
        setSpeedVal = (TextView) spRow.getTag();
        body.addView(spRow, margins(match(), 0, 0, 0, 18));

        body.addView(text("DATA LOKAL", 10f, AnimeTheme.DIM, true), margins(wrap(), 4, 0, 0, 8));

        body.addView(settingActionRow("trash", AnimeTheme.LIVE,
                "Hapus Riwayat Nonton", "Bersihkan semua riwayat & progres episode",
                store.getHistory().size() + " item", v -> confirmClearHistory()), margins(match(), 0, 0, 0, 9));

        body.addView(settingActionRow("refresh", AnimeTheme.TEXT_SEC,
                "Segarkan Cache Katalog", "Muat ulang data terbaru dari server",
                "Bersihkan", v -> {
                    AnimeApi.clearCache();
                    toast("Cache katalog dibersihkan");
                    loadHome(true);
                }), margins(match(), 0, 0, 0, 20));

        // Exit back to Shadow Tools hub
        LinearLayout backHome = row();
        backHome.setGravity(Gravity.CENTER_VERTICAL);
        backHome.setPadding(dp(14), dp(14), dp(14), dp(14));
        backHome.setBackground(AnimeTheme.ripple(AnimeTheme.LIVE_SOFT, Color.parseColor("#55F43F5E"), dp(1), dp(14), 0x33F43F5E));
        FrameLayout bhIco = new FrameLayout(this);
        bhIco.setBackground(AnimeTheme.roundRect(Color.parseColor("#33F43F5E"), 0, 0, dp(10)));
        bhIco.addView(new ShadowIconView(this, "home", AnimeTheme.LIVE),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        backHome.addView(bhIco, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        LinearLayout bhCol = col();
        bhCol.addView(text("Kembali ke Shadow Tools", 13.8f, Color.WHITE, true));
        bhCol.addView(text("Menu utama & pilihan tools lainnya", 11f, Color.parseColor("#FDA4AF"), false));
        backHome.addView(bhCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        backHome.addView(new ShadowIconView(this, "chevron_right", AnimeTheme.LIVE),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        backHome.setOnClickListener(v -> backToShadowHome());
        body.addView(backHome, match());

        sv.addView(body, match());
        shell.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        settingsOverlay.addView(shell, matchFrame());
    }

    private void closeSettings() {
        settingsOverlay.animate().cancel();
        settingsOverlay.animate()
                .alpha(0f)
                .translationY(dp(24))
                .setDuration(190L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    settingsOverlay.setVisibility(View.GONE);
                    settingsOverlay.removeAllViews();
                    settingsOverlay.setAlpha(1f);
                    settingsOverlay.setTranslationY(0f);
                }).start();
    }

    private LinearLayout settingActionRow(String icon, int color, String title, String sub, String pillText, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(13), dp(13), dp(13), dp(13));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(14), 0x223B82F6));
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, icon, color), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, AnimeTheme.TEXT, true));
        tc.addView(text(sub, 10.8f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView pv = text(pillText, 11f, AnimeTheme.ACCENT_LIGHT, true);
        pv.setPadding(dp(10), dp(4.5f), dp(10), dp(4.5f));
        pv.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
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
        r.setPadding(dp(13), dp(13), dp(13), dp(13));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(14), 0x223B82F6));
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, icon, color), new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));
        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, AnimeTheme.TEXT, true));
        tc.addView(text(sub, 10.8f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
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
            thumb.animate().translationX(state[0] ? dp(18) : 0f).setDuration(160L).start();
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
                    if (setQualityVal != null) setQualityVal.setText(q);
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
                    if (setSkipVal != null) setSkipVal.setText(sec + " dtk");
                    toast("Skip OP diatur ke " + sec + " detik");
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
                    if (setSpeedVal != null) setSpeedVal.setText(formatSpeed(sp));
                    toast("Kecepatan default: " + formatSpeed(sp));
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

    // ===================== UI HELPERS =====================

    private FrameLayout iconCircle(String iconName, int iconColor, int bg, int stroke, int sizeDp) {
        FrameLayout f = new FrameLayout(this);
        f.setBackground(AnimeTheme.ripplePill(bg, stroke, stroke != 0 ? dp(1) : 0, 0x333B82F6));
        f.addView(new ShadowIconView(this, iconName, iconColor),
                new FrameLayout.LayoutParams(dp(sizeDp * 0.48f), dp(sizeDp * 0.48f), Gravity.CENTER));
        return f;
    }

    private TextView miniBadge(String label, int bg, int fg) {
        TextView tv = text(label, 9.5f, fg, true);
        tv.setPadding(dp(8), dp(3.5f), dp(8), dp(3.5f));
        tv.setBackground(AnimeTheme.pill(bg, 0, 0));
        return tv;
    }

    private View simplePageHeader(String title, String sub) {
        LinearLayout h = col();
        h.setPadding(dp(14), dp(14), dp(14), dp(10));
        TextView t = text(title, 21f, AnimeTheme.TEXT, true);
        t.setLetterSpacing(-0.02f);
        h.addView(t);
        h.addView(text(sub, 11.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        return h;
    }

    private View sectionHeader(String title, String action, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        View bar = new View(this);
        bar.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        r.addView(bar, margins(new LinearLayout.LayoutParams(dp(3.5f), dp(16)), 0, 0, 8, 0));

        TextView tv = text(title, 15.5f, AnimeTheme.TEXT, true);
        tv.setLetterSpacing(-0.015f);
        r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null && click != null) {
            TextView act = text(action, 11.5f, AnimeTheme.ACCENT_LIGHT, true);
            act.setPadding(dp(4), dp(2), dp(2), dp(2));
            act.setOnClickListener(click);
            r.addView(act);
        }
        return r;
    }

    private View loadingBox(String label) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(16), dp(32), dp(16), dp(32));
        ProgressBar pb = new ProgressBar(this);
        box.addView(pb, new LinearLayout.LayoutParams(dp(32), dp(32)));
        box.addView(text(label, 12f, AnimeTheme.MUTED, false), margins(wrap(), 0, 12, 0, 0));
        return box;
    }

    private View errorBox(String msg, Runnable retry) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(18), dp(22), dp(18), dp(22));
        box.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14)));
        box.addView(text("Gagal memuat data", 14f, AnimeTheme.TEXT, true));
        TextView m = text(msg == null ? "Periksa koneksi internet kamu." : msg, 11.5f, AnimeTheme.MUTED, false);
        m.setGravity(Gravity.CENTER);
        box.addView(m, margins(wrap(), 0, 6, 0, 14));
        TextView btn = text("Coba Lagi", 12f, Color.WHITE, true);
        btn.setPadding(dp(22), dp(9.5f), dp(22), dp(9.5f));
        btn.setBackground(AnimeTheme.ripplePill(AnimeTheme.ACCENT, 0, 0, 0x44FFFFFF));
        btn.setOnClickListener(v -> retry.run());
        box.addView(btn);
        return box;
    }

    private View emptyBox(String title, String sub) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(22), dp(46), dp(22), dp(46));
        box.addView(text(title, 15f, AnimeTheme.TEXT, true));
        TextView s = text(sub, 11.5f, AnimeTheme.MUTED, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s, margins(wrap(), 0, 6, 0, 0));
        return box;
    }

    private String shortDay(String day) {
        if (day == null) return "";
        if (day.length() <= 3) return day.toUpperCase(Locale.US);
        return day.substring(0, 3).toUpperCase(Locale.US);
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
