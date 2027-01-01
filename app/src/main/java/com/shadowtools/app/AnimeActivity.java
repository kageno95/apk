package com.shadowtools.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen Anime Streaming UI modeled after top Indonesian streaming apps
 * (Wibuku / AnimeLovers V3):
 * - True dark charcoal background with crisp sky-blue accent
 * - Swipeable hero slider + quick category icon tiles
 * - Dense 3-column poster grids for Latest, Schedule, Explore, and Bookmarks
 * - Ranked Top/Popular carousel (#1, #2, #3...)
 * - 5-tab bottom navigation: Beranda, Jadwal, Jelajah, Koleksi, Profil
 * - Pure streaming only: automatic Guest account, NO premium/VIP, NO chat/comments
 */
public class AnimeActivity extends Activity {

    private static final String TAB_HOME = "home";
    private static final String TAB_SCHEDULE = "schedule";
    private static final String TAB_EXPLORE = "explore";
    private static final String TAB_COLLECTION = "collection";
    private static final String TAB_PROFILE = "profile";

    private static final String EXPLORE_ONGOING = "ongoing";
    private static final String EXPLORE_COMPLETED = "completed";
    private static final String EXPLORE_GENRE = "genre";
    private static final String EXPLORE_SEARCH = "search";

    private ExecutorService exec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AnimeStore store;

    private String activeTab = TAB_HOME;
    private String exploreMode = EXPLORE_ONGOING;
    private String collectionSubTab = "favorites"; // favorites | history
    private String selectedDay = null;
    private String activeGenreSlug = "";
    private String activeGenreLabel = "";
    private boolean episodesReversed = false;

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

    // Root views
    private FrameLayout root;
    private FrameLayout contentHost;
    private FrameLayout detailOverlay;
    private LinearLayout bottomNav;

    // Tab views
    private View homeTabView;
    private View scheduleTabView;
    private View exploreTabView;
    private View collectionTabView;
    private View profileTabView;

    // Nav refs
    private final List<String> tabIds = new ArrayList<>();
    private final List<LinearLayout> tabBtns = new ArrayList<>();
    private final List<ShadowIconView> tabIcons = new ArrayList<>();
    private final List<TextView> tabLabels = new ArrayList<>();

    // Dynamic containers
    private LinearLayout homeBody;
    private LinearLayout scheduleDayChips;
    private LinearLayout scheduleGrid;
    private ProgressBar scheduleSpinner;

    private EditText exploreSearchInput;
    private LinearLayout exploreModeBar;
    private LinearLayout exploreGenreBox;
    private TextView exploreStatus;
    private LinearLayout exploreGrid;
    private ProgressBar exploreSpinner;
    private TextView exploreLoadMoreBtn;

    private LinearLayout collectionBody;
    private TextView colTabFav;
    private TextView colTabHist;

    private TextView profileFavCount;
    private TextView profileHistCount;
    private TextView settingsQualityValue;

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

        buildShell();
        setContentView(root);
        switchTab(TAB_HOME);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (TAB_COLLECTION.equals(activeTab)) {
            renderCollectionBody();
        } else if (TAB_HOME.equals(activeTab) && homeData != null) {
            renderHomeBody(homeData);
        } else if (TAB_PROFILE.equals(activeTab)) {
            refreshProfileStats();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (exec != null) exec.shutdownNow();
    }

    @Override
    public void onBackPressed() {
        if (detailOverlay != null && detailOverlay.getVisibility() == View.VISIBLE) {
            closeDetail();
            return;
        }
        if (!TAB_HOME.equals(activeTab)) {
            switchTab(TAB_HOME);
            return;
        }
        backToShadowHome();
    }

    private void backToShadowHome() {
        finish();
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    // ===================== SHELL & 5-TAB BOTTOM NAV =====================

    private void buildShell() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        LinearLayout column = col();
        contentHost = new FrameLayout(this);
        column.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View divider = new View(this);
        divider.setBackgroundColor(Color.parseColor("#1D202B"));
        column.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        bottomNav = buildBottomNav();
        column.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(60)));

        root.addView(column, matchFrame());

        homeTabView = buildHomeTab();
        scheduleTabView = buildScheduleTab();
        exploreTabView = buildExploreTab();
        collectionTabView = buildCollectionTab();
        profileTabView = buildProfileTab();

        contentHost.addView(homeTabView, matchFrame());
        contentHost.addView(scheduleTabView, matchFrame());
        contentHost.addView(exploreTabView, matchFrame());
        contentHost.addView(collectionTabView, matchFrame());
        contentHost.addView(profileTabView, matchFrame());

        detailOverlay = new FrameLayout(this);
        detailOverlay.setBackgroundColor(AnimeTheme.BG);
        detailOverlay.setVisibility(View.GONE);
        detailOverlay.setClickable(true);
        root.addView(detailOverlay, matchFrame());
    }

    private LinearLayout buildBottomNav() {
        LinearLayout nav = row();
        nav.setBackgroundColor(AnimeTheme.NAV_BG);
        nav.setGravity(Gravity.CENTER_VERTICAL);
        nav.setPadding(dp(2), dp(4), dp(2), dp(4));

        addNavTab(nav, TAB_HOME, "Beranda", "home");
        addNavTab(nav, TAB_SCHEDULE, "Jadwal", "clock");
        addNavTab(nav, TAB_EXPLORE, "Jelajah", "layers");
        addNavTab(nav, TAB_COLLECTION, "Koleksi", "film");
        addNavTab(nav, TAB_PROFILE, "Profil", "sliders");
        return nav;
    }

    private void addNavTab(LinearLayout parent, String id, String label, String iconName) {
        LinearLayout btn = col();
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(2), dp(5), dp(2), dp(3));
        btn.setBackground(AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(10), 0x220EA5E9));

        ShadowIconView ico = new ShadowIconView(this, iconName, AnimeTheme.DIM);
        btn.addView(ico, new LinearLayout.LayoutParams(dp(20), dp(20)));

        TextView tv = text(label, 10f, AnimeTheme.DIM, false);
        tv.setSingleLine(true);
        btn.addView(tv, margins(wrap(), 0, 3, 0, 0));

        btn.setOnClickListener(v -> switchTab(id));
        parent.addView(btn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        tabIds.add(id);
        tabBtns.add(btn);
        tabIcons.add(ico);
        tabLabels.add(tv);
    }

    private void switchTab(String tabId) {
        activeTab = tabId;
        hideKeyboard();

        homeTabView.setVisibility(TAB_HOME.equals(tabId) ? View.VISIBLE : View.GONE);
        scheduleTabView.setVisibility(TAB_SCHEDULE.equals(tabId) ? View.VISIBLE : View.GONE);
        exploreTabView.setVisibility(TAB_EXPLORE.equals(tabId) ? View.VISIBLE : View.GONE);
        collectionTabView.setVisibility(TAB_COLLECTION.equals(tabId) ? View.VISIBLE : View.GONE);
        profileTabView.setVisibility(TAB_PROFILE.equals(tabId) ? View.VISIBLE : View.GONE);

        for (int i = 0; i < tabIds.size(); i++) {
            boolean active = tabIds.get(i).equals(tabId);
            tabIcons.get(i).setIconColor(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.DIM);
            tabLabels.get(i).setTextColor(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.DIM);
            tabLabels.get(i).setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }

        if (TAB_HOME.equals(tabId) && homeData == null) {
            loadHome(false);
        } else if (TAB_SCHEDULE.equals(tabId) && scheduleDays == null) {
            loadSchedule();
        } else if (TAB_EXPLORE.equals(tabId)) {
            refreshExploreModeUi();
            if (EXPLORE_ONGOING.equals(exploreMode) && ongoingItems.isEmpty()) loadExploreOngoing(true);
            else if (EXPLORE_COMPLETED.equals(exploreMode) && completedItems.isEmpty()) loadExploreCompleted(true);
            else if (EXPLORE_GENRE.equals(exploreMode) && genresList == null) loadGenres();
        } else if (TAB_COLLECTION.equals(tabId)) {
            renderCollectionBody();
        } else if (TAB_PROFILE.equals(tabId)) {
            refreshProfileStats();
        }
    }

    // ===================== TAB 1: BERANDA (WIBUKU / ANIME V3 STYLE) =====================

    private View buildHomeTab() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        homeBody = col();
        homeBody.setPadding(0, 0, 0, dp(22));
        sv.addView(homeBody, match());
        return sv;
    }

    private void loadHome(boolean force) {
        homeBody.removeAllViews();
        homeBody.addView(compactTopBar());
        homeBody.addView(loadingBox("Memuat katalog anime Sub Indo..."), margins(match(), 16, 48, 16, 16));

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
                    homeBody.addView(compactTopBar());
                    homeBody.addView(errorBox(e.getMessage(), () -> loadHome(true)), margins(match(), 16, 32, 16, 16));
                });
            }
        });
    }

    private View compactTopBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(14), dp(10), dp(14), dp(10));
        bar.setBackgroundColor(AnimeTheme.BG);

        FrameLayout logo = new FrameLayout(this);
        logo.setBackground(AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(8)));
        logo.addView(new ShadowIconView(this, "play", Color.WHITE),
                new FrameLayout.LayoutParams(dp(15), dp(15), Gravity.CENTER));
        bar.addView(logo, margins(new LinearLayout.LayoutParams(dp(28), dp(28)), 0, 0, 8, 0));

        TextView brand = text("NimeStream", 16f, AnimeTheme.TEXT, true);
        brand.setLetterSpacing(-0.02f);
        bar.addView(brand, margins(wrap(), 0, 0, 12, 0));

        // Inline search pill (classic Wibuku / Anime V3 top bar)
        LinearLayout searchPill = row();
        searchPill.setGravity(Gravity.CENTER_VERTICAL);
        searchPill.setPadding(dp(10), dp(7), dp(10), dp(7));
        searchPill.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x220EA5E9));
        searchPill.addView(new ShadowIconView(this, "search", AnimeTheme.MUTED),
                margins(new LinearLayout.LayoutParams(dp(14), dp(14)), 0, 0, 6, 0));
        searchPill.addView(text("Cari anime sub indo...", 11.5f, AnimeTheme.DIM, false));
        searchPill.setOnClickListener(v -> {
            exploreMode = EXPLORE_SEARCH;
            switchTab(TAB_EXPLORE);
            if (exploreSearchInput != null) {
                exploreSearchInput.requestFocus();
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(exploreSearchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        });
        bar.addView(searchPill, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 8, 0));

        // Guest mini avatar (opens Profil/Settings)
        FrameLayout av = new FrameLayout(this);
        av.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
        av.addView(text("G", 12f, AnimeTheme.ACCENT_LIGHT, true),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        av.setOnClickListener(v -> switchTab(TAB_PROFILE));
        bar.addView(av, new LinearLayout.LayoutParams(dp(30), dp(30)));

        return bar;
    }

    private void renderHomeBody(AnimeApi.HomeData data) {
        homeBody.removeAllViews();
        homeBody.addView(compactTopBar());

        // 1. Swipeable Hero Banner Carousel (5 featured ongoing anime)
        if (!data.ongoing.isEmpty()) {
            int count = Math.min(5, data.ongoing.size());
            homeBody.addView(buildHeroSlider(data.ongoing.subList(0, count)), margins(match(), 0, 2, 0, 12));
        }

        // 2. Quick Category Icon Strip (Ongoing / Tamat / Jadwal / Genre / Koleksi)
        homeBody.addView(buildQuickCategoryRow(), margins(match(), 12, 0, 12, 16));

        // 3. Lanjut Nonton (only visible when guest has history)
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (!hist.isEmpty()) {
            homeBody.addView(sectionHeader("Lanjut Nonton", "Riwayat ›", v -> {
                collectionSubTab = "history";
                switchTab(TAB_COLLECTION);
            }), margins(match(), 14, 0, 14, 8));
            homeBody.addView(buildContinueWatchingStrip(hist), margins(match(), 0, 0, 0, 18));
        }

        // 4. Update Terbaru — signature 3-column compact poster grid
        if (!data.ongoing.isEmpty()) {
            homeBody.addView(sectionHeader("Update Terbaru", "Semua ›", v -> {
                exploreMode = EXPLORE_ONGOING;
                switchTab(TAB_EXPLORE);
            }), margins(match(), 14, 0, 14, 10));
            LinearLayout gridWrap = col();
            gridWrap.setPadding(dp(12), 0, dp(12), 0);
            int maxLatest = Math.min(data.ongoing.size(), 12);
            addThreeColGrid(gridWrap, data.ongoing.subList(0, maxLatest), true);
            homeBody.addView(gridWrap, margins(match(), 0, 0, 0, 16));
        }

        // 5. Top Populer / Ranking Carousel (#1, #2, #3...)
        List<AnimeApi.AnimeItem> topList = !data.completed.isEmpty() ? data.completed : data.ongoing;
        if (!topList.isEmpty()) {
            homeBody.addView(sectionHeader("Populer & Rating Tinggi", "Tamat ›", v -> {
                exploreMode = EXPLORE_COMPLETED;
                switchTab(TAB_EXPLORE);
            }), margins(match(), 14, 2, 14, 10));
            homeBody.addView(buildRankedCarousel(topList.subList(0, Math.min(topList.size(), 10))),
                    margins(match(), 0, 0, 0, 18));
        }

        // 6. Anime Tamat Pilihan — 3-column grid
        if (!data.completed.isEmpty()) {
            homeBody.addView(sectionHeader("Anime Tamat Pilihan", "Lihat Semua ›", v -> {
                exploreMode = EXPLORE_COMPLETED;
                switchTab(TAB_EXPLORE);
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
        int cardH = dp(196);

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = row();
        row.setPadding(dp(14), 0, dp(14), 0);

        for (int i = 0; i < slides.size(); i++) {
            AnimeApi.AnimeItem item = slides.get(i);
            FrameLayout card = new FrameLayout(this);
            card.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14)));
            card.setClipToOutline(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
            if (i < slides.size() - 1) lp.rightMargin = dp(10);

            ImageView bg = new ImageView(this);
            bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(bg, item.poster);
            card.addView(bg, matchFrame());

            View scrim = new View(this);
            scrim.setBackground(AnimeTheme.heroScrim());
            card.addView(scrim, matchFrame());

            // Top-left live ongoing badge
            TextView liveBadge = text("● ONGOING  ·  SUB INDO", 9f, Color.WHITE, true);
            liveBadge.setLetterSpacing(0.05f);
            liveBadge.setPadding(dp(8), dp(3.5f), dp(8), dp(3.5f));
            liveBadge.setBackground(AnimeTheme.pill(Color.parseColor("#DD0EA5E9"), 0, 0));
            FrameLayout.LayoutParams lbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            lbLp.setMargins(dp(12), dp(12), 0, 0);
            card.addView(liveBadge, lbLp);

            // Bottom content
            LinearLayout info = col();
            info.setPadding(dp(12), dp(8), dp(12), dp(12));

            TextView meta = text(
                    (!item.episodes.isEmpty() ? "Episode " + item.episodes : "Terbaru")
                            + (!item.releaseDay.isEmpty() ? "  •  " + item.releaseDay : "")
                            + (!item.latestDate.isEmpty() ? "  •  " + item.latestDate : ""),
                    10.5f, AnimeTheme.ACCENT_LIGHT, true);
            info.addView(meta, margins(wrap(), 0, 0, 0, 3));

            TextView titleTv = text(item.title, 16.5f, Color.WHITE, true);
            titleTv.setMaxLines(2);
            titleTv.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(titleTv, margins(match(), 0, 0, 0, 10));

            LinearLayout cta = row();
            cta.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout playBtn = row();
            playBtn.setGravity(Gravity.CENTER);
            playBtn.setPadding(dp(14), dp(7), dp(16), dp(7));
            playBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(999), 0x44FFFFFF));
            playBtn.addView(new ShadowIconView(this, "play", Color.WHITE),
                    margins(new LinearLayout.LayoutParams(dp(12), dp(12)), 0, 0, 6, 0));
            playBtn.addView(text("Tonton", 12f, Color.WHITE, true));
            playBtn.setOnClickListener(v -> openDetail(item.animeId));
            cta.addView(playBtn, margins(wrap(), 0, 0, 8, 0));

            boolean fav = store.isFavorite(item.animeId);
            TextView favBtn = text(fav ? "✓ Daftar" : "+ Daftar", 11.5f,
                    fav ? AnimeTheme.GREEN : Color.WHITE, true);
            favBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
            favBtn.setBackground(AnimeTheme.ripple(Color.parseColor("#8814161D"), Color.parseColor("#55FFFFFF"), dp(1), dp(999), 0x33FFFFFF));
            favBtn.setOnClickListener(v -> {
                boolean added = store.toggleFavorite(item);
                favBtn.setText(added ? "✓ Daftar" : "+ Daftar");
                favBtn.setTextColor(added ? AnimeTheme.GREEN : Color.WHITE);
                toast(added ? "Disimpan ke Daftar Tonton" : "Dihapus dari Daftar Tonton");
            });
            cta.addView(favBtn);

            info.addView(cta);
            card.addView(info, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
            card.setOnClickListener(v -> openDetail(item.animeId));

            row.addView(card, lp);
        }
        hsv.addView(row);
        wrap.addView(hsv, match());

        // Indicator dots
        LinearLayout dots = row();
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < slides.size(); i++) {
            View dot = new View(this);
            dot.setBackground(AnimeTheme.pill(i == 0 ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.SURFACE_3, 0, 0));
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(i == 0 ? dp(16) : dp(6), dp(5));
            dlp.leftMargin = dp(3);
            dlp.rightMargin = dp(3);
            dots.addView(dot, dlp);
        }
        wrap.addView(dots, margins(match(), 0, 8, 0, 0));
        return wrap;
    }

    private View buildQuickCategoryRow() {
        LinearLayout r = row();
        r.addView(quickCatTile("Ongoing", "play", AnimeTheme.ACCENT_LIGHT, v -> {
            exploreMode = EXPLORE_ONGOING;
            switchTab(TAB_EXPLORE);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Tamat", "film", AnimeTheme.GREEN, v -> {
            exploreMode = EXPLORE_COMPLETED;
            switchTab(TAB_EXPLORE);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Jadwal", "clock", AnimeTheme.GOLD, v -> switchTab(TAB_SCHEDULE)),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Genre", "layers", AnimeTheme.LIVE, v -> {
            exploreMode = EXPLORE_GENRE;
            switchTab(TAB_EXPLORE);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        r.addView(quickCatTile("Favorit", "sparkles", Color.parseColor("#A78BFA"), v -> {
            collectionSubTab = "favorites";
            switchTab(TAB_COLLECTION);
        }), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return r;
    }

    private View quickCatTile(String label, String icon, int color, View.OnClickListener click) {
        LinearLayout tile = col();
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(2), dp(6), dp(2), dp(6));
        tile.setBackground(AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(12), 0x220EA5E9));

        FrameLayout box = new FrameLayout(this);
        box.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));
        box.addView(new ShadowIconView(this, icon, color),
                new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        tile.addView(box, new LinearLayout.LayoutParams(dp(42), dp(42)));

        tile.addView(text(label, 10.5f, AnimeTheme.TEXT_SEC, true), margins(wrap(), 0, 5, 0, 0));
        tile.setOnClickListener(click);
        return tile;
    }

    private View buildContinueWatchingStrip(List<AnimeStore.HistoryEntry> hist) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(14), 0, dp(14), 0);

        int max = Math.min(hist.size(), 10);
        for (int i = 0; i < max; i++) {
            final AnimeStore.HistoryEntry h = hist.get(i);
            LinearLayout card = row();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(7), dp(7), dp(10), dp(7));
            card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(11), 0x220EA5E9));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(220), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(9);

            FrameLayout tb = new FrameLayout(this);
            tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(7)));
            tb.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, h.poster);
            tb.addView(iv, matchFrame());
            FrameLayout playBadge = new FrameLayout(this);
            playBadge.setBackground(AnimeTheme.pill(Color.parseColor("#B30D0E12"), 0, 0));
            playBadge.addView(new ShadowIconView(this, "play", Color.WHITE),
                    new FrameLayout.LayoutParams(dp(12), dp(12), Gravity.CENTER));
            tb.addView(playBadge, new FrameLayout.LayoutParams(dp(24), dp(24), Gravity.CENTER));
            card.addView(tb, margins(new LinearLayout.LayoutParams(dp(44), dp(58)), 0, 0, 9, 0));

            LinearLayout tc = col();
            TextView t1 = text(h.animeTitle, 12f, AnimeTheme.TEXT, true);
            t1.setMaxLines(1);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            TextView t2 = text(h.episodeTitle, 10.2f, AnimeTheme.ACCENT_LIGHT, false);
            t2.setMaxLines(1);
            t2.setEllipsize(TextUtils.TruncateAt.END);
            tc.addView(t1);
            tc.addView(t2, margins(wrap(), 0, 2, 0, 5));

            // Subtle progress accent bar
            View bar = new View(this);
            bar.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
            tc.addView(bar, new LinearLayout.LayoutParams(dp(64), dp(3)));

            card.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
            r.addView(card, lp);
        }
        hsv.addView(r);
        return hsv;
    }

    private View buildRankedCarousel(List<AnimeApi.AnimeItem> items) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(14), 0, dp(14), 0);

        for (int i = 0; i < items.size(); i++) {
            AnimeApi.AnimeItem it = items.get(i);
            View card = buildCompactPosterCard(it, dp(112), false, i + 1);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(112), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(9);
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
        c.setBackground(AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(10), 0x220EA5E9));

        FrameLayout pBox = new FrameLayout(this);
        int imgH = Math.round(widthPx * 1.40f);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(10)));
        pBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(img, item.poster);
        pBox.addView(img, matchFrame());

        View bottomScrim = new View(this);
        bottomScrim.setBackground(AnimeTheme.posterBottomScrim());
        pBox.addView(bottomScrim, matchFrame());

        // Optional Rank badge (#1, #2, #3...)
        if (rankNumber > 0) {
            int rankColor = rankNumber == 1 ? Color.parseColor("#F59E0B")
                    : rankNumber == 2 ? Color.parseColor("#94A3B8")
                    : rankNumber == 3 ? Color.parseColor("#B45309")
                    : Color.parseColor("#CC0D0E12");
            TextView rk = text("#" + rankNumber, 9.5f, Color.WHITE, true);
            rk.setPadding(dp(6), dp(2), dp(6), dp(2));
            rk.setBackground(AnimeTheme.roundRect(rankColor, 0, 0, dp(6)));
            FrameLayout.LayoutParams rLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            rLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(rk, rLp);
        } else if (showEpOverlay && !item.episodes.isEmpty()) {
            // Top-left Episode badge (classic Wibuku/AnimeLovers V3)
            TextView ep = text("Ep " + item.episodes, 8.8f, Color.WHITE, true);
            ep.setPadding(dp(5.5f), dp(2), dp(5.5f), dp(2));
            ep.setBackground(AnimeTheme.roundRect(Color.parseColor("#DD0EA5E9"), 0, 0, dp(5)));
            FrameLayout.LayoutParams eLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            eLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(ep, eLp);
        } else if (!showEpOverlay && "Completed".equalsIgnoreCase(item.status)) {
            TextView tamat = text("TAMAT", 8f, Color.WHITE, true);
            tamat.setPadding(dp(5), dp(2), dp(5), dp(2));
            tamat.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC10B981"), 0, 0, dp(5)));
            FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
            tLp.setMargins(dp(5), dp(5), 0, 0);
            pBox.addView(tamat, tLp);
        }

        // Top-right Day badge or Sub badge
        String tr = showEpOverlay && !item.releaseDay.isEmpty()
                ? shortDay(item.releaseDay)
                : (!item.score.isEmpty() ? "★ " + item.score : "");
        if (!tr.isEmpty()) {
            TextView trTv = text(tr, 8.5f, !showEpOverlay && !item.score.isEmpty() ? AnimeTheme.GOLD : Color.WHITE, true);
            trTv.setPadding(dp(5), dp(2), dp(5), dp(2));
            trTv.setBackground(AnimeTheme.roundRect(Color.parseColor("#CC0D0E12"), 0, 0, dp(5)));
            FrameLayout.LayoutParams trLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END);
            trLp.setMargins(0, dp(5), dp(5), 0);
            pBox.addView(trTv, trLp);
        }

        // Bottom-left SUB INDO micro label inside poster
        TextView sub = text("SUB INDO", 7.5f, AnimeTheme.TEXT_SEC, true);
        sub.setLetterSpacing(0.04f);
        FrameLayout.LayoutParams sLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        sLp.setMargins(dp(6), 0, 0, dp(5));
        pBox.addView(sub, sLp);

        c.addView(pBox, new LinearLayout.LayoutParams(
                widthPx > 0 ? widthPx : ViewGroup.LayoutParams.MATCH_PARENT, imgH));

        TextView titleTv = text(item.title, 11.2f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setLineSpacing(0f, 1.12f);
        c.addView(titleTv, margins(match(), 1, 5, 1, 0));

        c.setOnClickListener(v -> openDetail(item.animeId));
        return c;
    }

    // ===================== TAB 2: JADWAL (WEEKLY CALENDAR, 3-COL GRID) =====================

    private View buildScheduleTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Jadwal Rilis", "Anime Ongoing Sub Indo minggu ini"));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        scheduleDayChips = row();
        scheduleDayChips.setPadding(dp(12), 0, dp(12), dp(10));
        hsv.addView(scheduleDayChips);
        wrap.addView(hsv, match());

        scheduleSpinner = new ProgressBar(this);
        scheduleSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(24);
        wrap.addView(scheduleSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        scheduleGrid = col();
        scheduleGrid.setPadding(dp(12), dp(4), dp(12), dp(24));
        sv.addView(scheduleGrid, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void loadSchedule() {
        scheduleSpinner.setVisibility(View.VISIBLE);
        scheduleGrid.removeAllViews();
        exec.execute(() -> {
            try {
                List<AnimeApi.ScheduleDay> days = AnimeApi.fetchSchedule();
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleDays = days;
                    renderScheduleChips();
                    renderScheduleGrid();
                });
            } catch (Exception e) {
                main.post(() -> {
                    scheduleSpinner.setVisibility(View.GONE);
                    scheduleGrid.addView(errorBox(e.getMessage(), this::loadSchedule));
                });
            }
        });
    }

    private void renderScheduleChips() {
        scheduleDayChips.removeAllViews();
        if (scheduleDays == null) return;
        for (AnimeApi.ScheduleDay d : scheduleDays) {
            boolean active = d.day.equalsIgnoreCase(selectedDay);
            TextView chip = text(d.day, 12f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(14), dp(7), dp(14), dp(7));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x220EA5E9));
            chip.setOnClickListener(v -> {
                selectedDay = d.day;
                renderScheduleChips();
                renderScheduleGrid();
            });
            scheduleDayChips.addView(chip, margins(wrap(), 0, 0, 7, 0));
        }
    }

    private void renderScheduleGrid() {
        scheduleGrid.removeAllViews();
        if (scheduleDays == null || scheduleDays.isEmpty()) return;
        AnimeApi.ScheduleDay chosen = scheduleDays.get(0);
        for (AnimeApi.ScheduleDay d : scheduleDays) {
            if (d.day.equalsIgnoreCase(selectedDay)) {
                chosen = d;
                break;
            }
        }
        if (chosen.items.isEmpty()) {
            scheduleGrid.addView(emptyBox("Jadwal kosong", "Tidak ada rilis pada hari " + chosen.day));
            return;
        }
        addThreeColGrid(scheduleGrid, chosen.items, true);
    }

    // ===================== TAB 3: JELAJAH (ONGOING / TAMAT / GENRE / SEARCH) =====================

    private View buildExploreTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Jelajah Anime", "Ongoing, Tamat, Genre & Pencarian"));

        // Search input bar
        LinearLayout searchBar = row();
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(12), dp(3), dp(6), dp(3));
        searchBar.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));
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

        TextView goBtn = text("Cari", 12f, Color.WHITE, true);
        goBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
        goBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(9), 0x44FFFFFF));
        goBtn.setOnClickListener(v -> runExploreSearch(exploreSearchInput.getText().toString()));
        searchBar.addView(goBtn);
        wrap.addView(searchBar, margins(match(), 12, 0, 12, 10));

        // Category mode tabs: Ongoing | Tamat | Genre
        exploreModeBar = row();
        exploreModeBar.setPadding(dp(3), dp(3), dp(3), dp(3));
        exploreModeBar.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(10)));
        wrap.addView(exploreModeBar, margins(match(), 12, 0, 12, 8));

        // Genre chips area (visible in genre mode)
        HorizontalScrollView gHsv = new HorizontalScrollView(this);
        gHsv.setHorizontalScrollBarEnabled(false);
        exploreGenreBox = row();
        exploreGenreBox.setPadding(dp(12), 0, dp(12), dp(8));
        gHsv.addView(exploreGenreBox);
        wrap.addView(gHsv, match());

        exploreStatus = text("", 11.5f, AnimeTheme.MUTED, false);
        wrap.addView(exploreStatus, margins(match(), 14, 0, 14, 6));

        exploreSpinner = new ProgressBar(this);
        exploreSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(28), dp(28));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(18);
        wrap.addView(exploreSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout scrollContent = col();
        scrollContent.setPadding(dp(12), dp(2), dp(12), dp(24));

        exploreGrid = col();
        scrollContent.addView(exploreGrid, match());

        exploreLoadMoreBtn = text("Muat Lebih Banyak", 12.5f, AnimeTheme.ACCENT_LIGHT, true);
        exploreLoadMoreBtn.setGravity(Gravity.CENTER);
        exploreLoadMoreBtn.setPadding(dp(16), dp(11), dp(16), dp(11));
        exploreLoadMoreBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), dp(12), 0x220EA5E9));
        exploreLoadMoreBtn.setVisibility(View.GONE);
        exploreLoadMoreBtn.setOnClickListener(v -> {
            if (EXPLORE_ONGOING.equals(exploreMode)) loadExploreOngoing(false);
            else if (EXPLORE_COMPLETED.equals(exploreMode)) loadExploreCompleted(false);
            else if (EXPLORE_GENRE.equals(exploreMode) && !activeGenreSlug.isEmpty()) loadGenrePage(activeGenreSlug, activeGenreLabel, false);
        });
        scrollContent.addView(exploreLoadMoreBtn, margins(match(), 0, 6, 0, 4));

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

        exploreGenreBox.setVisibility(EXPLORE_GENRE.equals(exploreMode) ? View.VISIBLE : View.GONE);
    }

    private void addExploreModeTab(String label, String mode) {
        boolean active = mode.equals(exploreMode);
        TextView tv = text(label, 12f, active ? Color.WHITE : AnimeTheme.MUTED, true);
        tv.setGravity(Gravity.CENTER);
        tv.setPadding(0, dp(8), 0, dp(8));
        tv.setBackground(active ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(8)) : null);
        tv.setOnClickListener(v -> {
            exploreMode = mode;
            refreshExploreModeUi();
            if (EXPLORE_ONGOING.equals(mode)) {
                if (ongoingItems.isEmpty()) loadExploreOngoing(true);
                else renderExploreGrid(ongoingItems, "Ongoing (Halaman " + ongoingPage + ")", true, true);
            } else if (EXPLORE_COMPLETED.equals(mode)) {
                if (completedItems.isEmpty()) loadExploreCompleted(true);
                else renderExploreGrid(completedItems, "Tamat (Halaman " + completedPage + ")", false, true);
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
                    renderExploreGrid(ongoingItems, "Sedang Tayang · " + ongoingItems.size() + " anime", true, !res.isEmpty());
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
                    renderExploreGrid(completedItems, "Anime Tamat · " + completedItems.size() + " anime", false, !res.isEmpty());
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
        exploreGenreBox.removeAllViews();
        if (genresList == null) return;
        for (AnimeApi.GenreItem g : genresList) {
            boolean active = g.genreId.equals(activeGenreSlug);
            TextView chip = text(g.title, 11.5f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x220EA5E9));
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
                    renderExploreGrid(genreItems, "Genre " + label + " · " + genreItems.size() + " anime", false, !res.isEmpty());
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
    }

    // ===================== TAB 4: KOLEKSI (BOOKMARK 3-COL + RIWAYAT) =====================

    private View buildCollectionTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Koleksi Saya", "Tersimpan lokal di akun Guest"));

        LinearLayout seg = row();
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        seg.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(10)));

        colTabFav = text("Daftar Tonton", 12.5f, Color.WHITE, true);
        colTabHist = text("Riwayat", 12.5f, AnimeTheme.MUTED, true);
        colTabFav.setGravity(Gravity.CENTER);
        colTabHist.setGravity(Gravity.CENTER);
        colTabFav.setPadding(0, dp(8), 0, dp(8));
        colTabHist.setPadding(0, dp(8), 0, dp(8));

        colTabFav.setOnClickListener(v -> {
            collectionSubTab = "favorites";
            renderCollectionBody();
        });
        colTabHist.setOnClickListener(v -> {
            collectionSubTab = "history";
            renderCollectionBody();
        });

        seg.addView(colTabFav, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(colTabHist, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.addView(seg, margins(match(), 12, 0, 12, 12));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        collectionBody = col();
        collectionBody.setPadding(dp(12), 0, dp(12), dp(24));
        sv.addView(collectionBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderCollectionBody() {
        if (collectionBody == null) return;
        boolean isFav = "favorites".equals(collectionSubTab);
        colTabFav.setTextColor(isFav ? Color.WHITE : AnimeTheme.MUTED);
        colTabFav.setBackground(isFav ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(8)) : null);
        colTabHist.setTextColor(!isFav ? Color.WHITE : AnimeTheme.MUTED);
        colTabHist.setBackground(!isFav ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(8)) : null);

        collectionBody.removeAllViews();
        if (isFav) {
            List<AnimeApi.AnimeItem> favs = store.getFavorites();
            if (favs.isEmpty()) {
                collectionBody.addView(emptyBox("Daftar Tonton masih kosong", "Tekan + Daftar pada anime untuk menyimpannya."));
                return;
            }
            addThreeColGrid(collectionBody, favs, false);
        } else {
            List<AnimeStore.HistoryEntry> hist = store.getHistory();
            if (hist.isEmpty()) {
                collectionBody.addView(emptyBox("Belum ada riwayat nonton", "Episode yang kamu tonton akan muncul di sini."));
                return;
            }
            TextView clearBtn = text("Hapus Riwayat", 11f, AnimeTheme.LIVE, true);
            clearBtn.setPadding(dp(12), dp(6), dp(12), dp(6));
            clearBtn.setBackground(AnimeTheme.ripple(AnimeTheme.LIVE_SOFT, 0, 0, dp(999), 0x22F43F5E));
            clearBtn.setOnClickListener(v -> {
                store.clearHistory();
                renderCollectionBody();
                toast("Riwayat dibersihkan");
            });
            LinearLayout.LayoutParams clp = wrap();
            clp.gravity = Gravity.END;
            clp.bottomMargin = dp(10);
            collectionBody.addView(clearBtn, clp);

            for (AnimeStore.HistoryEntry h : hist) {
                LinearLayout rowCard = row();
                rowCard.setGravity(Gravity.CENTER_VERTICAL);
                rowCard.setPadding(dp(9), dp(9), dp(12), dp(9));
                rowCard.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x220EA5E9));

                FrameLayout tb = new FrameLayout(this);
                tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(8)));
                tb.setClipToOutline(true);
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                AnimeImageLoader.load(iv, h.poster);
                tb.addView(iv, matchFrame());
                rowCard.addView(tb, margins(new LinearLayout.LayoutParams(dp(50), dp(68)), 0, 0, 12, 0));

                LinearLayout info = col();
                TextView t1 = text(h.animeTitle, 13f, AnimeTheme.TEXT, true);
                t1.setMaxLines(2);
                t1.setEllipsize(TextUtils.TruncateAt.END);
                TextView t2 = text(h.episodeTitle, 11f, AnimeTheme.ACCENT_LIGHT, false);
                t2.setMaxLines(1);
                t2.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(t1);
                info.addView(t2, margins(wrap(), 0, 3, 0, 0));
                rowCard.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView lanjut = text("Lanjut", 11f, Color.WHITE, true);
                lanjut.setPadding(dp(12), dp(6), dp(12), dp(6));
                lanjut.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
                rowCard.addView(lanjut, margins(wrap(), 8, 0, 0, 0));

                rowCard.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
                collectionBody.addView(rowCard, margins(match(), 0, 0, 0, 9));
            }
        }
    }

    // ===================== TAB 5: PROFIL & SETTING (GUEST ONLY, NO PREMIUM/CHAT) =====================

    private View buildProfileTab() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(dp(14), dp(14), dp(14), dp(28));

        TextView h = text("Profil & Setting", 20f, AnimeTheme.TEXT, true);
        h.setLetterSpacing(-0.02f);
        body.addView(h, margins(wrap(), 0, 0, 0, 14));

        // Guest profile card with stats
        LinearLayout card = col();
        card.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable gBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#183047"), AnimeTheme.SURFACE});
        gBg.setCornerRadius(dp(16));
        gBg.setStroke(dp(1), AnimeTheme.ACCENT_BORDER);
        card.setBackground(gBg);

        LinearLayout top = row();
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout av = new FrameLayout(this);
        av.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        av.addView(text("G", 20f, Color.WHITE, true),
                new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        top.addView(av, margins(new LinearLayout.LayoutParams(dp(48), dp(48)), 0, 0, 14, 0));

        LinearLayout gc = col();
        gc.addView(text(store.getGuestName(), 16.5f, Color.WHITE, true));
        gc.addView(text("ID: " + store.getGuestId() + " · Akun otomatis", 11.5f, AnimeTheme.ACCENT_LIGHT, false),
                margins(wrap(), 0, 2, 0, 4));
        TextView badge = text("ONLY STREAMING · GRATIS", 8.8f, AnimeTheme.GREEN, true);
        badge.setLetterSpacing(0.06f);
        badge.setPadding(dp(8), dp(2.5f), dp(8), dp(2.5f));
        badge.setBackground(AnimeTheme.pill(AnimeTheme.GREEN_SOFT, 0, 0));
        gc.addView(badge, wrap());
        top.addView(gc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(top, margins(match(), 0, 0, 0, 14));

        // Local counts row
        LinearLayout statsRow = row();
        LinearLayout sFav = statPill("Daftar Tonton", "0");
        profileFavCount = (TextView) sFav.getTag();
        LinearLayout sHist = statPill("Riwayat Nonton", "0");
        profileHistCount = (TextView) sHist.getTag();
        statsRow.addView(sFav, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 6, 0));
        statsRow.addView(sHist, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 6, 0, 0, 0));
        card.addView(statsRow, match());

        body.addView(card, margins(match(), 0, 0, 0, 20));

        body.addView(text("PENGATURAN STREAMING", 10f, AnimeTheme.DIM, true), margins(wrap(), 4, 0, 0, 8));

        // 1. Ganti default quality streaming/resolusi
        LinearLayout qualityRow = settingItem(
                "sliders",
                AnimeTheme.ACCENT_LIGHT,
                "Ganti Default Quality Streaming",
                "Resolusi otomatis saat memutar episode",
                store.getDefaultQuality(),
                v -> showQualityDialog()
        );
        settingsQualityValue = (TextView) qualityRow.getTag();
        body.addView(qualityRow, margins(match(), 0, 0, 0, 10));

        body.addView(text("LAINNYA", 10f, AnimeTheme.DIM, true), margins(wrap(), 4, 12, 0, 8));

        // 2. Hubungi admin
        body.addView(settingItem(
                "share",
                AnimeTheme.GREEN,
                "Hubungi Admin",
                "Laporkan episode error atau request anime",
                "Kontak",
                v -> showContactAdminDialog()
        ), margins(match(), 0, 0, 0, 10));

        // 3. Back To Home (menu awal / halaman pemilihan kategori)
        LinearLayout backHome = row();
        backHome.setGravity(Gravity.CENTER_VERTICAL);
        backHome.setPadding(dp(14), dp(14), dp(14), dp(14));
        backHome.setBackground(AnimeTheme.ripple(AnimeTheme.LIVE_SOFT, Color.parseColor("#66F43F5E"), dp(1), dp(14), 0x33F43F5E));

        FrameLayout bhIcon = new FrameLayout(this);
        bhIcon.setBackground(AnimeTheme.roundRect(Color.parseColor("#33F43F5E"), 0, 0, dp(10)));
        bhIcon.addView(new ShadowIconView(this, "home", AnimeTheme.LIVE),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        backHome.addView(bhIcon, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));

        LinearLayout bhText = col();
        bhText.addView(text("Back To Home", 14.2f, Color.WHITE, true));
        bhText.addView(text("Menu awal / halaman pemilihan kategori", 11.2f, Color.parseColor("#FDA4AF"), false),
                margins(wrap(), 0, 2, 0, 0));
        backHome.addView(bhText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        backHome.addView(new ShadowIconView(this, "arrow_up_right", AnimeTheme.LIVE),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        backHome.setOnClickListener(v -> backToShadowHome());
        body.addView(backHome, margins(match(), 0, 6, 0, 18));

        TextView note = text("Sumber publik gratis Sub Indo: Otakudesu via Sanka API.\nTanpa fitur premium, tanpa koin, dan tanpa chat.", 10.8f, AnimeTheme.DIM, false);
        note.setGravity(Gravity.CENTER);
        body.addView(note, margins(match(), 8, 8, 8, 0));

        sv.addView(body, match());
        return sv;
    }

    private LinearLayout statPill(String label, String val) {
        LinearLayout b = col();
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(8), dp(10), dp(8), dp(10));
        b.setBackground(AnimeTheme.roundRect(Color.parseColor("#550D0E12"), AnimeTheme.STROKE, dp(1), dp(10)));
        TextView v = text(val, 16f, Color.WHITE, true);
        b.addView(v);
        b.addView(text(label, 10.2f, AnimeTheme.MUTED, false), margins(wrap(), 0, 1, 0, 0));
        b.setTag(v);
        return b;
    }

    private void refreshProfileStats() {
        if (profileFavCount != null) profileFavCount.setText(String.valueOf(store.getFavorites().size()));
        if (profileHistCount != null) profileHistCount.setText(String.valueOf(store.getHistory().size()));
        if (settingsQualityValue != null) settingsQualityValue.setText(store.getDefaultQuality());
    }

    private LinearLayout settingItem(String iconName, int iconColor, String title, String subtitle, String pillValue, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(13), dp(14), dp(13));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14), 0x220EA5E9));

        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, iconName, iconColor),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));

        LinearLayout tc = col();
        tc.addView(text(title, 13.5f, AnimeTheme.TEXT, true));
        tc.addView(text(subtitle, 11f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valPill = text(pillValue, 11f, AnimeTheme.ACCENT_LIGHT, true);
        valPill.setPadding(dp(10), dp(4.5f), dp(10), dp(4.5f));
        valPill.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
        r.addView(valPill);
        r.setTag(valPill);

        r.setOnClickListener(click);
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
                .setTitle("Default Quality Streaming / Resolusi")
                .setSingleChoiceItems(AnimeStore.QUALITY_OPTIONS, checked, (dialog, which) -> {
                    String q = AnimeStore.QUALITY_OPTIONS[which];
                    store.setDefaultQuality(q);
                    if (settingsQualityValue != null) settingsQualityValue.setText(q);
                    toast("Default kualitas diubah ke " + q);
                    dialog.dismiss();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showContactAdminDialog() {
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Hubungi Admin")
                .setMessage("Butuh bantuan atau ingin melaporkan episode yang error?\n\nTelegram: " + AnimeStore.ADMIN_CONTACT_LABEL)
                .setPositiveButton("Buka Telegram", (d, w) -> {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(AnimeStore.ADMIN_TELEGRAM_URL)));
                    } catch (Exception e) {
                        toast("Tidak dapat membuka Telegram/browser");
                    }
                })
                .setNeutralButton("Salin Kontak", (d, w) -> {
                    ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Admin", AnimeStore.ADMIN_CONTACT_LABEL));
                        toast("Kontak disalin: " + AnimeStore.ADMIN_CONTACT_LABEL);
                    }
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    // ===================== ANIME DETAIL OVERLAY =====================

    private void openDetail(String animeId) {
        if (animeId == null || animeId.trim().isEmpty()) {
            toast("ID anime tidak valid");
            return;
        }
        episodesReversed = false;
        detailOverlay.removeAllViews();
        detailOverlay.setVisibility(View.VISIBLE);

        LinearLayout shell = col();
        shell.addView(detailTopBar("Detail Anime"));
        shell.addView(loadingBox("Memuat detail & daftar episode..."), margins(match(), 16, 48, 16, 16));
        detailOverlay.addView(shell, matchFrame());

        exec.execute(() -> {
            try {
                AnimeApi.AnimeDetail d = AnimeApi.fetchAnimeDetail(animeId);
                main.post(() -> renderDetail(d));
            } catch (Exception e) {
                main.post(() -> {
                    detailOverlay.removeAllViews();
                    LinearLayout err = col();
                    err.addView(detailTopBar("Detail Anime"));
                    err.addView(errorBox(e.getMessage(), () -> openDetail(animeId)), margins(match(), 16, 24, 16, 16));
                    detailOverlay.addView(err, matchFrame());
                });
            }
        });
    }

    private void closeDetail() {
        detailOverlay.setVisibility(View.GONE);
        detailOverlay.removeAllViews();
    }

    private View detailTopBar(String title) {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(12), dp(12), dp(10));
        bar.setBackgroundColor(Color.parseColor("#B30D0E12"));

        FrameLayout back = new FrameLayout(this);
        back.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x220EA5E9));
        back.addView(new ShadowIconView(this, "arrow_left", AnimeTheme.TEXT),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        back.setOnClickListener(v -> closeDetail());
        bar.addView(back, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 12, 0));

        TextView tv = text(title, 15f, AnimeTheme.TEXT, true);
        tv.setMaxLines(1);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        bar.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return bar;
    }

    private void renderDetail(AnimeApi.AnimeDetail d) {
        detailOverlay.removeAllViews();

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(0, 0, 0, dp(32));

        // Backdrop
        FrameLayout banner = new FrameLayout(this);
        banner.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bg, d.poster);
        banner.addView(bg, matchFrame());
        View sc = new View(this);
        sc.setBackground(AnimeTheme.heroScrim());
        banner.addView(sc, matchFrame());
        banner.addView(detailTopBar(""), new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));
        body.addView(banner, match());

        // Poster + metadata
        LinearLayout topInfo = row();
        topInfo.setPadding(dp(14), 0, dp(14), 0);

        FrameLayout pBox = new FrameLayout(this);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));
        pBox.setClipToOutline(true);
        ImageView pImg = new ImageView(this);
        pImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(pImg, d.poster);
        pBox.addView(pImg, matchFrame());
        topInfo.addView(pBox, margins(new LinearLayout.LayoutParams(dp(100), dp(142)), 0, 0, 12, 0));

        LinearLayout metaCol = col();
        TextView titleTv = text(d.title, 17.5f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(3);
        metaCol.addView(titleTv);
        if (!d.japanese.isEmpty()) {
            metaCol.addView(text(d.japanese, 10.5f, AnimeTheme.DIM, false), margins(wrap(), 0, 2, 0, 6));
        }

        // Meta chips (Score, Status, Type)
        LinearLayout chips = row();
        if (!d.score.isEmpty()) chips.addView(miniBadge("★ " + d.score, AnimeTheme.GOLD_SOFT, AnimeTheme.GOLD), margins(wrap(), 0, 0, 6, 0));
        if (!d.status.isEmpty()) chips.addView(miniBadge(d.status, AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_LIGHT), margins(wrap(), 0, 0, 6, 0));
        if (!d.type.isEmpty()) chips.addView(miniBadge(d.type, AnimeTheme.SURFACE_3, AnimeTheme.TEXT_SEC));
        metaCol.addView(chips, margins(wrap(), 0, 0, 0, 6));

        if (!d.studios.isEmpty()) metaCol.addView(text("Studio: " + d.studios, 10.8f, AnimeTheme.MUTED, false));
        if (!d.duration.isEmpty()) metaCol.addView(text("Durasi: " + d.duration, 10.8f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        topInfo.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(topInfo, margins(match(), 0, -42, 0, 14));

        // Action Buttons (Play + Bookmark)
        LinearLayout actions = row();
        actions.setPadding(dp(14), 0, dp(14), 0);

        final AnimeApi.EpisodeItem firstEp = !d.episodeList.isEmpty() ? d.episodeList.get(0) : null;
        LinearLayout playBtn = row();
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setPadding(dp(16), dp(11), dp(16), dp(11));
        playBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(12), 0x44FFFFFF));
        playBtn.addView(new ShadowIconView(this, "play", Color.WHITE),
                margins(new LinearLayout.LayoutParams(dp(14), dp(14)), 0, 0, 8, 0));
        playBtn.addView(text(firstEp != null ? "Tonton Ep " + firstEp.eps : "Belum Ada Episode", 13f, Color.WHITE, true));
        playBtn.setOnClickListener(v -> {
            if (firstEp != null) launchPlayer(firstEp.episodeId, d.animeId, d.title, d.poster, firstEp.title);
            else toast("Belum ada episode tersedia.");
        });
        actions.addView(playBtn, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 10, 0));

        AnimeApi.AnimeItem itemForFav = new AnimeApi.AnimeItem(d.animeId, d.title, d.poster, d.episodes, d.score, "", "", d.status);
        boolean isFav = store.isFavorite(d.animeId);
        TextView favBtn = text(isFav ? "✓ Daftar" : "+ Daftar", 12.8f, isFav ? AnimeTheme.GREEN : AnimeTheme.TEXT, true);
        favBtn.setPadding(dp(18), dp(11), dp(18), dp(11));
        favBtn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x220EA5E9));
        favBtn.setOnClickListener(v -> {
            boolean added = store.toggleFavorite(itemForFav);
            favBtn.setText(added ? "✓ Daftar" : "+ Daftar");
            favBtn.setTextColor(added ? AnimeTheme.GREEN : AnimeTheme.TEXT);
            toast(added ? "Disimpan ke Daftar Tonton" : "Dihapus dari Daftar Tonton");
        });
        actions.addView(favBtn);
        body.addView(actions, margins(match(), 0, 0, 0, 12));

        // Genres
        if (!d.genres.isEmpty()) {
            HorizontalScrollView gh = new HorizontalScrollView(this);
            gh.setHorizontalScrollBarEnabled(false);
            LinearLayout gr = row();
            gr.setPadding(dp(14), 0, dp(14), 0);
            for (AnimeApi.GenreItem g : d.genres) {
                TextView chip = text(g.title, 11f, AnimeTheme.ACCENT_LIGHT, true);
                chip.setPadding(dp(10), dp(5), dp(10), dp(5));
                chip.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
                chip.setOnClickListener(v -> {
                    closeDetail();
                    exploreMode = EXPLORE_GENRE;
                    activeGenreSlug = g.genreId;
                    activeGenreLabel = g.title;
                    switchTab(TAB_EXPLORE);
                    renderGenreChips();
                    loadGenrePage(g.genreId, g.title, true);
                });
                gr.addView(chip, margins(wrap(), 0, 0, 6, 0));
            }
            gh.addView(gr);
            body.addView(gh, margins(match(), 0, 0, 0, 12));
        }

        // Synopsis
        String syn = d.synopsis.isEmpty() ? "Sinopsis belum tersedia untuk anime ini. Pilih episode di bawah untuk langsung menonton subtitle Indonesia." : d.synopsis;
        LinearLayout synBox = col();
        synBox.setPadding(dp(13), dp(11), dp(13), dp(11));
        synBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(12)));
        synBox.addView(text("Sinopsis", 12f, AnimeTheme.TEXT, true));
        TextView synTv = text(syn, 12f, AnimeTheme.TEXT_SEC, false);
        synTv.setLineSpacing(0f, 1.28f);
        synBox.addView(synTv, margins(match(), 0, 5, 0, 0));
        body.addView(synBox, margins(match(), 14, 0, 14, 16));

        // Episode grid (compact 4-col pill selector — classic Wibuku / AnimeLovers V3!)
        LinearLayout epWrap = col();
        epWrap.setPadding(dp(14), 0, dp(14), 0);
        LinearLayout epHead = row();
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        epHead.addView(text("Pilih Episode (" + d.episodeList.size() + ")", 14.5f, AnimeTheme.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sortBtn = text("Balik Urutan", 11f, AnimeTheme.ACCENT_LIGHT, true);
        sortBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
        sortBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT_SOFT, 0, 0, dp(999), 0x220EA5E9));
        epHead.addView(sortBtn);
        epWrap.addView(epHead, margins(match(), 0, 0, 0, 10));

        LinearLayout epGrid = col();
        Runnable fillEpisodes = () -> {
            epGrid.removeAllViews();
            List<AnimeApi.EpisodeItem> list = new ArrayList<>(d.episodeList);
            if (episodesReversed) Collections.reverse(list);
            int cols = 4;
            for (int i = 0; i < list.size(); i += cols) {
                LinearLayout r = row();
                for (int c = 0; c < cols; c++) {
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(42), 1f);
                    if (c < cols - 1) lp.rightMargin = dp(7);
                    int idx = i + c;
                    if (idx < list.size()) {
                        AnimeApi.EpisodeItem ep = list.get(idx);
                        TextView btn = text("Ep " + ep.eps, 12f, AnimeTheme.TEXT, true);
                        btn.setGravity(Gravity.CENTER);
                        btn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(9), 0x330EA5E9));
                        btn.setOnClickListener(v -> launchPlayer(ep.episodeId, d.animeId, d.title, d.poster, ep.title));
                        r.addView(btn, lp);
                    } else {
                        r.addView(new View(this), lp);
                    }
                }
                epGrid.addView(r, margins(match(), 0, 0, 0, 7));
            }
        };
        sortBtn.setOnClickListener(v -> {
            episodesReversed = !episodesReversed;
            fillEpisodes.run();
        });
        fillEpisodes.run();
        epWrap.addView(epGrid, match());
        body.addView(epWrap, match());

        // Recommended carousel
        if (!d.recommended.isEmpty()) {
            body.addView(sectionHeader("Rekomendasi", null, null),
                    margins(match(), 14, 18, 14, 10));
            body.addView(buildRankedCarousel(d.recommended), match());
        }

        sv.addView(body, match());
        detailOverlay.addView(sv, matchFrame());
    }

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
    }

    // ===================== HELPERS =====================

    private TextView miniBadge(String label, int bg, int fg) {
        TextView tv = text(label, 9.5f, fg, true);
        tv.setPadding(dp(7), dp(3), dp(7), dp(3));
        tv.setBackground(AnimeTheme.pill(bg, 0, 0));
        return tv;
    }

    private View simplePageHeader(String title, String sub) {
        LinearLayout h = col();
        h.setPadding(dp(14), dp(12), dp(14), dp(10));
        TextView t = text(title, 20f, AnimeTheme.TEXT, true);
        t.setLetterSpacing(-0.02f);
        h.addView(t);
        h.addView(text(sub, 11.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        return h;
    }

    private View sectionHeader(String title, String action, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        // Subtle vertical accent bar before section title (Wibuku signature)
        View bar = new View(this);
        bar.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        r.addView(bar, margins(new LinearLayout.LayoutParams(dp(3), dp(15)), 0, 0, 8, 0));

        TextView tv = text(title, 15f, AnimeTheme.TEXT, true);
        tv.setLetterSpacing(-0.01f);
        r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null && click != null) {
            TextView act = text(action, 11.5f, AnimeTheme.ACCENT_LIGHT, true);
            act.setOnClickListener(click);
            r.addView(act);
        }
        return r;
    }

    private View loadingBox(String label) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(16), dp(28), dp(16), dp(28));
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
        btn.setPadding(dp(20), dp(9), dp(20), dp(9));
        btn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(10), 0x44FFFFFF));
        btn.setOnClickListener(v -> retry.run());
        box.addView(btn);
        return box;
    }

    private View emptyBox(String title, String sub) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(20), dp(42), dp(20), dp(42));
        box.addView(text(title, 14.5f, AnimeTheme.TEXT, true));
        TextView s = text(sub, 11.5f, AnimeTheme.MUTED, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s, margins(wrap(), 0, 5, 0, 0));
        return box;
    }

    private String shortDay(String day) {
        if (day == null) return "";
        if (day.length() <= 3) return day;
        return day.substring(0, 3);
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
