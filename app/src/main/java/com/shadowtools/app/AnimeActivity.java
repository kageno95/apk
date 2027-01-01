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
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Full-screen standalone Anime Streaming UI (Sub Indo).
 * Replaces the ShadowTools UI completely while open.
 * Features: Home (Hero + Carousels), Schedule, Search & Genres, Collection (History/Favorites),
 * Settings (Guest profile, Default Quality, Contact Admin, Back To Home), and Anime Detail view.
 * No premium upsells, no chat features — streaming only with automatic Guest account.
 */
public class AnimeActivity extends Activity {

    private static final String TAB_HOME = "home";
    private static final String TAB_SCHEDULE = "schedule";
    private static final String TAB_SEARCH = "search";
    private static final String TAB_COLLECTION = "collection";
    private static final String TAB_SETTINGS = "settings";

    private ExecutorService exec;
    private final Handler main = new Handler(Looper.getMainLooper());
    private AnimeStore store;

    private String activeTab = TAB_HOME;
    private String collectionSubTab = "history"; // history | favorites
    private String selectedDay = null;
    private String activeGenreSlug = "";
    private boolean episodesReversed = false;

    // Cached data for quick tab switches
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
    private View searchTabView;
    private View collectionTabView;
    private View settingsTabView;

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
    private EditText searchInput;
    private LinearLayout searchGenreChips;
    private LinearLayout searchGrid;
    private ProgressBar searchSpinner;
    private TextView searchStatus;
    private LinearLayout collectionBody;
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
        } else if (TAB_SETTINGS.equals(activeTab) && settingsQualityValue != null) {
            settingsQualityValue.setText(store.getDefaultQuality());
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

    // ===================== SHELL & BOTTOM NAV =====================

    private void buildShell() {
        root = new FrameLayout(this);
        root.setBackgroundColor(AnimeTheme.BG);

        LinearLayout column = col();
        contentHost = new FrameLayout(this);
        column.addView(contentHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        bottomNav = buildBottomNav();
        column.addView(bottomNav, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));

        root.addView(column, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Build tab containers
        homeTabView = buildHomeTab();
        scheduleTabView = buildScheduleTab();
        searchTabView = buildSearchTab();
        collectionTabView = buildCollectionTab();
        settingsTabView = buildSettingsTab();

        contentHost.addView(homeTabView, matchFrame());
        contentHost.addView(scheduleTabView, matchFrame());
        contentHost.addView(searchTabView, matchFrame());
        contentHost.addView(collectionTabView, matchFrame());
        contentHost.addView(settingsTabView, matchFrame());

        // Detail overlay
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
        nav.setPadding(dp(4), dp(4), dp(4), dp(4));

        // Top hairline divider wrapped via LayerDrawable is overkill; add view outside? Simple border stroke:
        GradientDrawable topLine = new GradientDrawable();
        topLine.setColor(AnimeTheme.NAV_BG);
        topLine.setStroke(dp(1), Color.parseColor("#1D2436"));
        nav.setBackground(topLine);

        addNavTab(nav, TAB_HOME, "Beranda", "home");
        addNavTab(nav, TAB_SCHEDULE, "Jadwal", "clock");
        addNavTab(nav, TAB_SEARCH, "Cari", "search");
        addNavTab(nav, TAB_COLLECTION, "Koleksi", "layers");
        addNavTab(nav, TAB_SETTINGS, "Setting", "sliders");
        return nav;
    }

    private void addNavTab(LinearLayout parent, String id, String label, String iconName) {
        LinearLayout btn = col();
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(2), dp(6), dp(2), dp(4));
        btn.setBackground(AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(12), 0x226366F1));

        ShadowIconView ico = new ShadowIconView(this, iconName, AnimeTheme.MUTED);
        btn.addView(ico, new LinearLayout.LayoutParams(dp(20), dp(20)));

        TextView tv = text(label, 10.5f, AnimeTheme.MUTED, false);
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
        searchTabView.setVisibility(TAB_SEARCH.equals(tabId) ? View.VISIBLE : View.GONE);
        collectionTabView.setVisibility(TAB_COLLECTION.equals(tabId) ? View.VISIBLE : View.GONE);
        settingsTabView.setVisibility(TAB_SETTINGS.equals(tabId) ? View.VISIBLE : View.GONE);

        for (int i = 0; i < tabIds.size(); i++) {
            boolean active = tabIds.get(i).equals(tabId);
            tabIcons.get(i).setIconColor(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.DIM);
            tabLabels.get(i).setTextColor(active ? AnimeTheme.ACCENT_LIGHT : AnimeTheme.DIM);
            tabLabels.get(i).setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            tabBtns.get(i).setBackground(active
                    ? AnimeTheme.ripple(AnimeTheme.ACCENT_SOFT, 0, 0, dp(12), 0x226366F1)
                    : AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(12), 0x226366F1));
        }

        if (TAB_HOME.equals(tabId) && homeData == null) {
            loadHome(false);
        } else if (TAB_SCHEDULE.equals(tabId) && scheduleDays == null) {
            loadSchedule();
        } else if (TAB_SEARCH.equals(tabId) && genresList == null) {
            loadGenres();
        } else if (TAB_COLLECTION.equals(tabId)) {
            renderCollectionBody();
        } else if (TAB_SETTINGS.equals(tabId) && settingsQualityValue != null) {
            settingsQualityValue.setText(store.getDefaultQuality());
        }
    }

    // ===================== TAB 1: HOME =====================

    private View buildHomeTab() {
        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);

        homeBody = col();
        homeBody.setPadding(0, 0, 0, dp(24));
        sv.addView(homeBody, match());
        return sv;
    }

    private void loadHome(boolean force) {
        homeBody.removeAllViews();
        homeBody.addView(topBrandBar());
        homeBody.addView(loadingBox("Memuat katalog anime Sub Indo..."), margins(match(), 16, 40, 16, 16));

        exec.execute(() -> {
            try {
                AnimeApi.HomeData data = AnimeApi.fetchHome(force);
                main.post(() -> {
                    homeData = data;
                    renderHomeBody(data);
                });
            } catch (Exception e) {
                main.post(() -> showHomeError(e.getMessage()));
            }
        });
    }

    private void showHomeError(String msg) {
        homeBody.removeAllViews();
        homeBody.addView(topBrandBar());
        homeBody.addView(errorBox(msg, () -> loadHome(true)), margins(match(), 16, 32, 16, 16));
    }

    private void renderHomeBody(AnimeApi.HomeData data) {
        homeBody.removeAllViews();

        // Hero Banner featuring first ongoing anime
        AnimeApi.AnimeItem featured = !data.ongoing.isEmpty() ? data.ongoing.get(0)
                : (!data.completed.isEmpty() ? data.completed.get(0) : null);
        if (featured != null) {
            homeBody.addView(buildHeroBanner(featured), match());
        } else {
            homeBody.addView(topBrandBar());
        }

        // Continue Watching (if guest has history)
        List<AnimeStore.HistoryEntry> hist = store.getHistory();
        if (!hist.isEmpty()) {
            homeBody.addView(sectionHeader("Lanjut Nonton", "Riwayat Guest", v -> {
                collectionSubTab = "history";
                switchTab(TAB_COLLECTION);
            }), margins(match(), 16, 18, 16, 10));
            homeBody.addView(buildContinueWatchingRow(hist), match());
        }

        // Quick Genre Chips
        String[] quickGenres = {"Action", "Adventure", "Comedy", "Fantasy", "Isekai", "Romance", "Sci-Fi", "Slice of Life"};
        String[] quickSlugs = {"action", "adventure", "comedy", "fantasy", "isekai", "romance", "sci-fi", "slice-of-life"};
        HorizontalScrollView gScroll = new HorizontalScrollView(this);
        gScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout gRow = row();
        gRow.setPadding(dp(16), 0, dp(16), 0);
        for (int i = 0; i < quickGenres.length; i++) {
            final String slug = quickSlugs[i];
            final String name = quickGenres[i];
            TextView chip = text(name, 12f, AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
            chip.setOnClickListener(v -> {
                switchTab(TAB_SEARCH);
                activeGenreSlug = slug;
                runGenreFilter(slug, name);
            });
            gRow.addView(chip, margins(wrap(), 0, 0, 8, 0));
        }
        gScroll.addView(gRow);
        homeBody.addView(gScroll, margins(match(), 0, 18, 0, 4));

        // Ongoing Sub Indo Carousel
        if (!data.ongoing.isEmpty()) {
            homeBody.addView(sectionHeader("Sedang Tayang", "Sub Indo", v -> switchTab(TAB_SCHEDULE)),
                    margins(match(), 16, 20, 16, 10));
            homeBody.addView(buildHorizontalCarousel(data.ongoing), match());
        }

        // Completed & Popular Carousel
        if (!data.completed.isEmpty()) {
            homeBody.addView(sectionHeader("Tamat & Populer", "Lihat Semua", v -> switchTab(TAB_SEARCH)),
                    margins(match(), 16, 22, 16, 10));
            homeBody.addView(buildHorizontalCarousel(data.completed), match());
        }

        // More Ongoing Grid Preview
        if (data.ongoing.size() > 6) {
            homeBody.addView(sectionHeader("Update Terbaru", "Refresh", v -> loadHome(true)),
                    margins(match(), 16, 22, 16, 10));
            LinearLayout grid = col();
            grid.setPadding(dp(16), 0, dp(16), 0);
            addTwoColGrid(grid, data.ongoing.subList(0, Math.min(data.ongoing.size(), 10)));
            homeBody.addView(grid, match());
        }
    }

    private View topBrandBar() {
        LinearLayout bar = row();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(14), dp(16), dp(12));

        FrameLayout logoBox = new FrameLayout(this);
        logoBox.setBackground(AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(10)));
        ShadowIconView logoIco = new ShadowIconView(this, "play", Color.WHITE);
        logoBox.addView(logoIco, new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.CENTER));
        bar.addView(logoBox, margins(new LinearLayout.LayoutParams(dp(30), dp(30)), 0, 0, 10, 0));

        LinearLayout titleCol = col();
        TextView brand = text("NimeStream", 17f, AnimeTheme.TEXT, true);
        brand.setLetterSpacing(-0.02f);
        TextView sub = text("SUB INDO · GUEST MODE", 9f, AnimeTheme.ACCENT_LIGHT, true);
        sub.setLetterSpacing(0.08f);
        titleCol.addView(brand);
        titleCol.addView(sub);
        bar.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        FrameLayout searchBtn = new FrameLayout(this);
        searchBtn.setBackground(AnimeTheme.ripple(Color.parseColor("#66121722"), AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
        ShadowIconView sIco = new ShadowIconView(this, "search", AnimeTheme.TEXT);
        searchBtn.addView(sIco, new FrameLayout.LayoutParams(dp(17), dp(17), Gravity.CENTER));
        searchBtn.setOnClickListener(v -> switchTab(TAB_SEARCH));
        bar.addView(searchBtn, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 8, 0));

        // Guest pill button (opens Settings)
        TextView guestBadge = text("Guest", 11.5f, AnimeTheme.TEXT, true);
        guestBadge.setPadding(dp(12), dp(7), dp(12), dp(7));
        guestBadge.setBackground(AnimeTheme.ripple(Color.parseColor("#88192030"), AnimeTheme.ACCENT_BORDER, dp(1), dp(999), 0x336366F1));
        guestBadge.setOnClickListener(v -> switchTab(TAB_SETTINGS));
        bar.addView(guestBadge);

        return bar;
    }

    private View buildHeroBanner(AnimeApi.AnimeItem item) {
        FrameLayout hero = new FrameLayout(this);
        int heroH = dp(330);
        hero.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, heroH));

        ImageView bgImg = new ImageView(this);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(bgImg, item.poster);
        hero.addView(bgImg, matchFrame());

        View scrim = new View(this);
        scrim.setBackground(AnimeTheme.heroScrim());
        hero.addView(scrim, matchFrame());

        // Floating top bar over hero
        View topBar = topBrandBar();
        hero.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom metadata & CTA
        LinearLayout info = col();
        info.setPadding(dp(16), dp(16), dp(16), dp(14));

        LinearLayout pills = row();
        pills.setGravity(Gravity.CENTER_VERTICAL);
        TextView livePill = text("● ONGOING · SUB INDO", 9.5f, Color.WHITE, true);
        livePill.setLetterSpacing(0.06f);
        livePill.setPadding(dp(9), dp(4), dp(9), dp(4));
        livePill.setBackground(AnimeTheme.pill(AnimeTheme.LIVE, 0, 0));
        pills.addView(livePill, margins(wrap(), 0, 0, 8, 0));

        if (!item.episodes.isEmpty()) {
            TextView epPill = text("Ep " + item.episodes, 10f, AnimeTheme.TEXT_SEC, true);
            epPill.setPadding(dp(9), dp(4), dp(9), dp(4));
            epPill.setBackground(AnimeTheme.pill(Color.parseColor("#99192030"), AnimeTheme.STROKE, dp(1)));
            pills.addView(epPill, margins(wrap(), 0, 0, 8, 0));
        }
        if (!item.releaseDay.isEmpty()) {
            TextView dayPill = text(item.releaseDay, 10f, AnimeTheme.ACCENT_LIGHT, true);
            dayPill.setPadding(dp(9), dp(4), dp(9), dp(4));
            dayPill.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
            pills.addView(dayPill);
        }
        info.addView(pills, margins(wrap(), 0, 0, 0, 10));

        TextView titleTv = text(item.title, 23f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setLetterSpacing(-0.02f);
        info.addView(titleTv, margins(match(), 0, 0, 0, 14));

        LinearLayout ctaRow = row();
        ctaRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout playBtn = row();
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setPadding(dp(18), dp(11), dp(20), dp(11));
        playBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(12), 0x44FFFFFF));
        ShadowIconView pIco = new ShadowIconView(this, "play", Color.WHITE);
        playBtn.addView(pIco, margins(new LinearLayout.LayoutParams(dp(15), dp(15)), 0, 0, 8, 0));
        playBtn.addView(text("Tonton Sekarang", 13.5f, Color.WHITE, true));
        playBtn.setOnClickListener(v -> openDetail(item.animeId));
        ctaRow.addView(playBtn, margins(wrap(), 0, 0, 10, 0));

        boolean fav = store.isFavorite(item.animeId);
        TextView favBtn = text(fav ? "✓ Tersimpan" : "+ Favorit", 13f,
                fav ? AnimeTheme.GREEN : AnimeTheme.TEXT, true);
        favBtn.setPadding(dp(16), dp(11), dp(16), dp(11));
        favBtn.setBackground(AnimeTheme.ripple(Color.parseColor("#99192030"), AnimeTheme.STROKE, dp(1), dp(12), 0x336366F1));
        favBtn.setOnClickListener(v -> {
            boolean added = store.toggleFavorite(item);
            favBtn.setText(added ? "✓ Tersimpan" : "+ Favorit");
            favBtn.setTextColor(added ? AnimeTheme.GREEN : AnimeTheme.TEXT);
            toast(added ? "Ditambahkan ke Favorit" : "Dihapus dari Favorit");
        });
        ctaRow.addView(favBtn);

        info.addView(ctaRow);

        hero.addView(info, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));
        return hero;
    }

    private View buildContinueWatchingRow(List<AnimeStore.HistoryEntry> hist) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(16), 0, dp(16), 0);

        int max = Math.min(hist.size(), 10);
        for (int i = 0; i < max; i++) {
            final AnimeStore.HistoryEntry h = hist.get(i);
            LinearLayout card = row();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(8), dp(8), dp(12), dp(8));
            card.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x336366F1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(230), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);

            FrameLayout thumbBox = new FrameLayout(this);
            thumbBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(8)));
            thumbBox.setClipToOutline(true);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            AnimeImageLoader.load(iv, h.poster);
            thumbBox.addView(iv, matchFrame());
            card.addView(thumbBox, margins(new LinearLayout.LayoutParams(dp(48), dp(64)), 0, 0, 10, 0));

            LinearLayout tc = col();
            TextView t1 = text(h.animeTitle, 12.5f, AnimeTheme.TEXT, true);
            t1.setMaxLines(2);
            t1.setEllipsize(TextUtils.TruncateAt.END);
            TextView t2 = text(h.episodeTitle, 10.5f, AnimeTheme.ACCENT_LIGHT, false);
            t2.setMaxLines(1);
            t2.setEllipsize(TextUtils.TruncateAt.END);
            tc.addView(t1);
            tc.addView(t2, margins(wrap(), 0, 3, 0, 0));
            card.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            card.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
            r.addView(card, lp);
        }
        hsv.addView(r);
        return hsv;
    }

    private View buildHorizontalCarousel(List<AnimeApi.AnimeItem> items) {
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout r = row();
        r.setPadding(dp(16), 0, dp(16), 0);

        for (AnimeApi.AnimeItem item : items) {
            View card = buildPosterCard(item, dp(122));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(122), ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(10);
            r.addView(card, lp);
        }
        hsv.addView(r);
        return hsv;
    }

    private View buildPosterCard(AnimeApi.AnimeItem item, int widthPx) {
        LinearLayout c = col();
        c.setBackground(AnimeTheme.ripple(Color.TRANSPARENT, 0, 0, dp(12), 0x226366F1));

        FrameLayout posterBox = new FrameLayout(this);
        int imgH = Math.round(widthPx * 1.42f);
        posterBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));
        posterBox.setClipToOutline(true);

        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(img, item.poster);
        posterBox.addView(img, matchFrame());

        // Sub Indo badge top-left
        TextView subBadge = text("SUB INDO", 8.5f, Color.WHITE, true);
        subBadge.setLetterSpacing(0.05f);
        subBadge.setPadding(dp(6), dp(2.5f), dp(6), dp(2.5f));
        subBadge.setBackground(AnimeTheme.pill(Color.parseColor("#CC6366F1"), 0, 0));
        FrameLayout.LayoutParams sbLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.START);
        sbLp.setMargins(dp(6), dp(6), 0, 0);
        posterBox.addView(subBadge, sbLp);

        // Score or episode badge bottom-right
        String badgeText = !item.score.isEmpty() ? "★ " + item.score
                : (!item.episodes.isEmpty() ? "Ep " + item.episodes : "");
        if (!badgeText.isEmpty()) {
            TextView bd = text(badgeText, 9.5f, !item.score.isEmpty() ? AnimeTheme.GOLD : AnimeTheme.TEXT, true);
            bd.setPadding(dp(6), dp(2.5f), dp(6), dp(2.5f));
            bd.setBackground(AnimeTheme.pill(Color.parseColor("#CC0A0D14"), 0, 0));
            FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.END);
            bLp.setMargins(0, 0, dp(6), dp(6));
            posterBox.addView(bd, bLp);
        }

        c.addView(posterBox, new LinearLayout.LayoutParams(
                widthPx > 0 ? widthPx : ViewGroup.LayoutParams.MATCH_PARENT, imgH));

        TextView titleTv = text(item.title, 12f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(2);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        c.addView(titleTv, margins(match(), 2, 6, 2, 0));

        if (!item.releaseDay.isEmpty() || !item.latestDate.isEmpty()) {
            String meta = (!item.releaseDay.isEmpty() ? item.releaseDay : "")
                    + (!item.releaseDay.isEmpty() && !item.latestDate.isEmpty() ? " · " : "")
                    + (!item.latestDate.isEmpty() ? item.latestDate : "");
            TextView metaTv = text(meta, 10f, AnimeTheme.MUTED, false);
            metaTv.setMaxLines(1);
            c.addView(metaTv, margins(match(), 2, 2, 2, 0));
        }

        c.setOnClickListener(v -> openDetail(item.animeId));
        return c;
    }

    // ===================== TAB 2: SCHEDULE =====================

    private View buildScheduleTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Jadwal Rilis", "Anime Ongoing Sub Indo per hari"));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        scheduleDayChips = row();
        scheduleDayChips.setPadding(dp(16), 0, dp(16), dp(10));
        hsv.addView(scheduleDayChips);
        wrap.addView(hsv, match());

        scheduleSpinner = new ProgressBar(this);
        scheduleSpinner.setVisibility(View.GONE);
        wrap.addView(scheduleSpinner, margins(new LinearLayout.LayoutParams(dp(32), dp(32)), 0, 28, 0, 12));
        ((LinearLayout.LayoutParams) scheduleSpinner.getLayoutParams()).gravity = Gravity.CENTER_HORIZONTAL;

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        scheduleGrid = col();
        scheduleGrid.setPadding(dp(16), dp(4), dp(16), dp(24));
        sv.addView(scheduleGrid, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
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
            TextView chip = text(d.day, 12.5f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
            chip.setOnClickListener(v -> {
                selectedDay = d.day;
                renderScheduleChips();
                renderScheduleGrid();
            });
            scheduleDayChips.addView(chip, margins(wrap(), 0, 0, 8, 0));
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
            scheduleGrid.addView(text("Belum ada jadwal untuk hari " + chosen.day, 13f, AnimeTheme.MUTED, false),
                    margins(wrap(), 4, 24, 4, 4));
            return;
        }
        addTwoColGrid(scheduleGrid, chosen.items);
    }

    // ===================== TAB 3: SEARCH & GENRE =====================

    private View buildSearchTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Cari Anime", "Katalog gratis Sub Indo dari Otakudesu"));

        LinearLayout searchBar = row();
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.setPadding(dp(12), dp(4), dp(8), dp(4));
        searchBar.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14)));

        ShadowIconView sIco = new ShadowIconView(this, "search", AnimeTheme.MUTED);
        searchBar.addView(sIco, margins(new LinearLayout.LayoutParams(dp(18), dp(18)), 0, 0, 8, 0));

        searchInput = new EditText(this);
        searchInput.setHint("Cari judul anime (cth: Naruto, Frieren)...");
        searchInput.setHintTextColor(AnimeTheme.DIM);
        searchInput.setTextColor(AnimeTheme.TEXT);
        searchInput.setTextSize(13.5f);
        searchInput.setBackground(null);
        searchInput.setSingleLine(true);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                runSearch(searchInput.getText().toString());
                return true;
            }
            return false;
        });
        searchBar.addView(searchInput, new LinearLayout.LayoutParams(0, dp(40), 1f));

        TextView goBtn = text("Cari", 12.5f, Color.WHITE, true);
        goBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        goBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(10), 0x44FFFFFF));
        goBtn.setOnClickListener(v -> runSearch(searchInput.getText().toString()));
        searchBar.addView(goBtn);

        wrap.addView(searchBar, margins(match(), 16, 0, 16, 10));

        HorizontalScrollView hsv = new HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        searchGenreChips = row();
        searchGenreChips.setPadding(dp(16), 0, dp(16), dp(8));
        hsv.addView(searchGenreChips);
        wrap.addView(hsv, match());

        searchStatus = text("Ketik judul atau pilih genre di atas.", 12f, AnimeTheme.MUTED, false);
        wrap.addView(searchStatus, margins(match(), 16, 2, 16, 8));

        searchSpinner = new ProgressBar(this);
        searchSpinner.setVisibility(View.GONE);
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        spLp.gravity = Gravity.CENTER_HORIZONTAL;
        spLp.topMargin = dp(20);
        wrap.addView(searchSpinner, spLp);

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        searchGrid = col();
        searchGrid.setPadding(dp(16), dp(4), dp(16), dp(24));
        sv.addView(searchGrid, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void loadGenres() {
        exec.execute(() -> {
            try {
                List<AnimeApi.GenreItem> gs = AnimeApi.fetchGenres();
                main.post(() -> {
                    genresList = gs;
                    renderGenreChips();
                });
            } catch (Exception ignored) {}
        });
    }

    private void renderGenreChips() {
        if (searchGenreChips == null) return;
        searchGenreChips.removeAllViews();
        if (genresList == null) return;
        for (AnimeApi.GenreItem g : genresList) {
            boolean active = g.genreId.equals(activeGenreSlug);
            TextView chip = text(g.title, 11.5f, active ? Color.WHITE : AnimeTheme.TEXT_SEC, true);
            chip.setPadding(dp(12), dp(7), dp(12), dp(7));
            chip.setBackground(active
                    ? AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0)
                    : AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
            chip.setOnClickListener(v -> {
                activeGenreSlug = g.genreId;
                renderGenreChips();
                runGenreFilter(g.genreId, g.title);
            });
            searchGenreChips.addView(chip, margins(wrap(), 0, 0, 7, 0));
        }
    }

    private void runSearch(String query) {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty()) {
            toast("Masukkan judul anime terlebih dahulu");
            return;
        }
        hideKeyboard();
        activeGenreSlug = "";
        renderGenreChips();
        searchSpinner.setVisibility(View.VISIBLE);
        searchGrid.removeAllViews();
        searchStatus.setText("Mencari \"" + q + "\"...");

        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> results = AnimeApi.search(q);
                main.post(() -> {
                    searchSpinner.setVisibility(View.GONE);
                    searchStatus.setText(results.isEmpty()
                            ? "Tidak ada hasil untuk \"" + q + "\"."
                            : "Ditemukan " + results.size() + " hasil untuk \"" + q + "\"");
                    addTwoColGrid(searchGrid, results);
                });
            } catch (Exception e) {
                main.post(() -> {
                    searchSpinner.setVisibility(View.GONE);
                    searchStatus.setText("Gagal mencari.");
                    searchGrid.addView(errorBox(e.getMessage(), () -> runSearch(q)));
                });
            }
        });
    }

    private void runGenreFilter(String slug, String label) {
        hideKeyboard();
        searchSpinner.setVisibility(View.VISIBLE);
        searchGrid.removeAllViews();
        searchStatus.setText("Memuat genre " + label + "...");

        exec.execute(() -> {
            try {
                List<AnimeApi.AnimeItem> results = AnimeApi.fetchByGenre(slug, 1);
                main.post(() -> {
                    searchSpinner.setVisibility(View.GONE);
                    searchStatus.setText("Genre " + label + " (" + results.size() + " anime)");
                    addTwoColGrid(searchGrid, results);
                });
            } catch (Exception e) {
                main.post(() -> {
                    searchSpinner.setVisibility(View.GONE);
                    searchStatus.setText("Gagal memuat genre.");
                    searchGrid.addView(errorBox(e.getMessage(), () -> runGenreFilter(slug, label)));
                });
            }
        });
    }

    // ===================== TAB 4: COLLECTION (HISTORY & FAVORITES) =====================

    private View buildCollectionTab() {
        LinearLayout wrap = col();
        wrap.addView(simplePageHeader("Koleksi Saya", "Tersimpan lokal di akun Guest"));

        LinearLayout seg = row();
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        seg.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));

        TextView tabHist = text("Riwayat Nonton", 12.5f, Color.WHITE, true);
        TextView tabFav = text("Favorit", 12.5f, AnimeTheme.MUTED, true);
        tabHist.setGravity(Gravity.CENTER);
        tabFav.setGravity(Gravity.CENTER);
        tabHist.setPadding(0, dp(9), 0, dp(9));
        tabFav.setPadding(0, dp(9), 0, dp(9));

        Runnable refreshSeg = () -> {
            boolean isH = "history".equals(collectionSubTab);
            tabHist.setTextColor(isH ? Color.WHITE : AnimeTheme.MUTED);
            tabHist.setBackground(isH ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(9)) : null);
            tabFav.setTextColor(!isH ? Color.WHITE : AnimeTheme.MUTED);
            tabFav.setBackground(!isH ? AnimeTheme.roundRect(AnimeTheme.ACCENT, 0, 0, dp(9)) : null);
        };
        tabHist.setOnClickListener(v -> {
            collectionSubTab = "history";
            refreshSeg.run();
            renderCollectionBody();
        });
        tabFav.setOnClickListener(v -> {
            collectionSubTab = "favorites";
            refreshSeg.run();
            renderCollectionBody();
        });
        refreshSeg.run();

        seg.addView(tabHist, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        seg.addView(tabFav, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        wrap.addView(seg, margins(match(), 16, 0, 16, 12));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        collectionBody = col();
        collectionBody.setPadding(dp(16), 0, dp(16), dp(24));
        sv.addView(collectionBody, match());
        wrap.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return wrap;
    }

    private void renderCollectionBody() {
        if (collectionBody == null) return;
        collectionBody.removeAllViews();

        if ("history".equals(collectionSubTab)) {
            List<AnimeStore.HistoryEntry> hist = store.getHistory();
            if (hist.isEmpty()) {
                collectionBody.addView(emptyBox("Belum ada riwayat nonton", "Anime yang kamu tonton akan muncul di sini."));
                return;
            }
            TextView clearBtn = text("Hapus Semua Riwayat", 11.5f, AnimeTheme.LIVE, true);
            clearBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
            clearBtn.setBackground(AnimeTheme.ripple(AnimeTheme.LIVE_SOFT, 0, 0, dp(10), 0x22F43F5E));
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
                rowCard.setPadding(dp(10), dp(10), dp(12), dp(10));
                rowCard.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14), 0x336366F1));

                FrameLayout tb = new FrameLayout(this);
                tb.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(9)));
                tb.setClipToOutline(true);
                ImageView iv = new ImageView(this);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                AnimeImageLoader.load(iv, h.poster);
                tb.addView(iv, matchFrame());
                rowCard.addView(tb, margins(new LinearLayout.LayoutParams(dp(56), dp(76)), 0, 0, 12, 0));

                LinearLayout info = col();
                TextView t1 = text(h.animeTitle, 13.5f, AnimeTheme.TEXT, true);
                t1.setMaxLines(2);
                t1.setEllipsize(TextUtils.TruncateAt.END);
                TextView t2 = text(h.episodeTitle, 11.5f, AnimeTheme.ACCENT_LIGHT, false);
                t2.setMaxLines(1);
                t2.setEllipsize(TextUtils.TruncateAt.END);
                info.addView(t1);
                info.addView(t2, margins(wrap(), 0, 4, 0, 6));
                info.addView(text("Ketuk untuk lanjut menonton →", 10.5f, AnimeTheme.MUTED, false));
                rowCard.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                rowCard.setOnClickListener(v -> launchPlayer(h.episodeId, h.animeId, h.animeTitle, h.poster, h.episodeTitle));
                collectionBody.addView(rowCard, margins(match(), 0, 0, 0, 10));
            }
        } else {
            List<AnimeApi.AnimeItem> favs = store.getFavorites();
            if (favs.isEmpty()) {
                collectionBody.addView(emptyBox("Belum ada anime favorit", "Tekan + Favorit di halaman anime untuk menyimpan."));
                return;
            }
            addTwoColGrid(collectionBody, favs);
        }
    }

    // ===================== TAB 5: SETTINGS (GUEST, QUALITY, ADMIN, BACK TO HOME) =====================

    private View buildSettingsTab() {
        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = col();
        body.setPadding(dp(16), dp(14), dp(16), dp(28));

        TextView h = text("Pengaturan", 22f, AnimeTheme.TEXT, true);
        h.setLetterSpacing(-0.02f);
        body.addView(h);
        body.addView(text("Preferensi streaming & akun Guest otomatis", 12.5f, AnimeTheme.MUTED, false),
                margins(wrap(), 0, 2, 0, 18));

        // Guest account card
        LinearLayout guestCard = row();
        guestCard.setGravity(Gravity.CENTER_VERTICAL);
        guestCard.setPadding(dp(16), dp(16), dp(16), dp(16));
        GradientDrawable gBg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{Color.parseColor("#2A2D63"), AnimeTheme.SURFACE});
        gBg.setCornerRadius(dp(16));
        gBg.setStroke(dp(1), AnimeTheme.ACCENT_BORDER);
        guestCard.setBackground(gBg);

        FrameLayout avatar = new FrameLayout(this);
        avatar.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT, 0, 0));
        TextView avTxt = text("G", 20f, Color.WHITE, true);
        avatar.addView(avTxt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        guestCard.addView(avatar, margins(new LinearLayout.LayoutParams(dp(50), dp(50)), 0, 0, 14, 0));

        LinearLayout gc = col();
        gc.addView(text(store.getGuestName(), 16.5f, AnimeTheme.TEXT, true));
        gc.addView(text("ID: " + store.getGuestId() + " · Login otomatis", 11.5f, AnimeTheme.ACCENT_LIGHT, false),
                margins(wrap(), 0, 2, 0, 4));
        TextView badge = text("GRATIS · ONLY STREAMING", 9f, AnimeTheme.GREEN, true);
        badge.setLetterSpacing(0.06f);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setBackground(AnimeTheme.pill(AnimeTheme.GREEN_SOFT, 0, 0));
        gc.addView(badge, wrap());
        guestCard.addView(gc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(guestCard, margins(match(), 0, 0, 0, 22));

        body.addView(text("STREAMING", 10.5f, AnimeTheme.DIM, true), margins(wrap(), 4, 0, 0, 8));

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

        body.addView(text("DUKUNGAN & NAVIGASI", 10.5f, AnimeTheme.DIM, true), margins(wrap(), 4, 14, 0, 8));

        // 2. Hubungi admin
        body.addView(settingItem(
                "share",
                AnimeTheme.GREEN,
                "Hubungi Admin",
                "Laporkan link error atau request anime",
                "Kontak",
                v -> showContactAdminDialog()
        ), margins(match(), 0, 0, 0, 10));

        // 3. Back To Home (menu awal / halaman pemilihan kategori)
        LinearLayout backHome = row();
        backHome.setGravity(Gravity.CENTER_VERTICAL);
        backHome.setPadding(dp(14), dp(14), dp(14), dp(14));
        backHome.setBackground(AnimeTheme.ripple(AnimeTheme.LIVE_SOFT, Color.parseColor("#66F43F5E"), dp(1), dp(14), 0x33F43F5E));

        FrameLayout bhIconBox = new FrameLayout(this);
        bhIconBox.setBackground(AnimeTheme.roundRect(Color.parseColor("#33F43F5E"), 0, 0, dp(10)));
        bhIconBox.addView(new ShadowIconView(this, "home", AnimeTheme.LIVE),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        backHome.addView(bhIconBox, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));

        LinearLayout bhText = col();
        bhText.addView(text("Back To Home", 14.5f, Color.WHITE, true));
        bhText.addView(text("Kembali ke menu awal / halaman pemilihan kategori", 11.5f, Color.parseColor("#FDA4AF"), false),
                margins(wrap(), 0, 2, 0, 0));
        backHome.addView(bhText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        backHome.addView(new ShadowIconView(this, "arrow_up_right", AnimeTheme.LIVE),
                new LinearLayout.LayoutParams(dp(16), dp(16)));
        backHome.setOnClickListener(v -> backToShadowHome());
        body.addView(backHome, margins(match(), 0, 6, 0, 18));

        // Source attribution note
        TextView note = text("Sumber katalog & streaming publik open-source (Sub Indo): Otakudesu via Sanka API.\nTidak ada fitur chat atau langganan premium.", 11f, AnimeTheme.DIM, false);
        note.setGravity(Gravity.CENTER);
        body.addView(note, margins(match(), 8, 10, 8, 0));

        sv.addView(body, match());
        return sv;
    }

    private LinearLayout settingItem(String iconName, int iconColor, String title, String subtitle, String pillValue, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), dp(14), dp(14), dp(14));
        r.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14), 0x336366F1));

        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_3, 0, 0, dp(10)));
        ib.addView(new ShadowIconView(this, iconName, iconColor),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        r.addView(ib, margins(new LinearLayout.LayoutParams(dp(38), dp(38)), 0, 0, 12, 0));

        LinearLayout tc = col();
        tc.addView(text(title, 13.8f, AnimeTheme.TEXT, true));
        tc.addView(text(subtitle, 11.2f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        r.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valPill = text(pillValue, 11f, AnimeTheme.ACCENT_LIGHT, true);
        valPill.setPadding(dp(10), dp(5), dp(10), dp(5));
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
                        toast("Tidak dapat membuka browser/Telegram");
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
        bar.setBackgroundColor(Color.parseColor("#CC0A0D14"));

        FrameLayout back = new FrameLayout(this);
        back.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(999), 0x336366F1));
        back.addView(new ShadowIconView(this, "arrow_left", AnimeTheme.TEXT),
                new FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER));
        back.setOnClickListener(v -> closeDetail());
        bar.addView(back, margins(new LinearLayout.LayoutParams(dp(36), dp(36)), 0, 0, 12, 0));

        TextView tv = text(title, 15.5f, AnimeTheme.TEXT, true);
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

        // Header banner
        FrameLayout banner = new FrameLayout(this);
        banner.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(220)));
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

        // Poster + main info row
        LinearLayout topInfo = row();
        topInfo.setPadding(dp(16), 0, dp(16), 0);

        FrameLayout pBox = new FrameLayout(this);
        pBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12)));
        pBox.setClipToOutline(true);
        ImageView pImg = new ImageView(this);
        pImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        AnimeImageLoader.load(pImg, d.poster);
        pBox.addView(pImg, matchFrame());
        topInfo.addView(pBox, margins(new LinearLayout.LayoutParams(dp(106), dp(150)), 0, 0, 14, 0));

        LinearLayout metaCol = col();
        TextView titleTv = text(d.title, 18.5f, AnimeTheme.TEXT, true);
        titleTv.setMaxLines(3);
        metaCol.addView(titleTv);
        if (!d.japanese.isEmpty()) {
            metaCol.addView(text(d.japanese, 11f, AnimeTheme.DIM, false), margins(wrap(), 0, 3, 0, 6));
        }
        StringBuilder stats = new StringBuilder();
        if (!d.score.isEmpty()) stats.append("★ ").append(d.score);
        if (!d.status.isEmpty()) {
            if (stats.length() > 0) stats.append("  ·  ");
            stats.append(d.status);
        }
        if (!d.type.isEmpty()) {
            if (stats.length() > 0) stats.append("  ·  ");
            stats.append(d.type);
        }
        if (stats.length() > 0) {
            metaCol.addView(text(stats.toString(), 11.5f, AnimeTheme.GOLD, true), margins(wrap(), 0, 0, 0, 6));
        }
        if (!d.studios.isEmpty()) {
            metaCol.addView(text("Studio: " + d.studios, 11f, AnimeTheme.MUTED, false));
        }
        if (!d.duration.isEmpty()) {
            metaCol.addView(text("Durasi: " + d.duration, 11f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        }
        topInfo.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        body.addView(topInfo, margins(match(), 0, -40, 0, 14));

        // Action Buttons (Play + Favorite)
        LinearLayout actions = row();
        actions.setPadding(dp(16), 0, dp(16), 0);

        final AnimeApi.EpisodeItem firstEp = !d.episodeList.isEmpty() ? d.episodeList.get(0) : null;
        LinearLayout playBtn = row();
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setPadding(dp(16), dp(12), dp(16), dp(12));
        playBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(12), 0x44FFFFFF));
        playBtn.addView(new ShadowIconView(this, "play", Color.WHITE),
                margins(new LinearLayout.LayoutParams(dp(15), dp(15)), 0, 0, 8, 0));
        playBtn.addView(text(firstEp != null ? "Tonton Ep " + firstEp.eps : "Episode Belum Ada", 13.5f, Color.WHITE, true));
        playBtn.setOnClickListener(v -> {
            if (firstEp != null) {
                launchPlayer(firstEp.episodeId, d.animeId, d.title, d.poster, firstEp.title);
            } else {
                toast("Belum ada episode tersedia.");
            }
        });
        actions.addView(playBtn, margins(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f), 0, 0, 10, 0));

        AnimeApi.AnimeItem itemForFav = new AnimeApi.AnimeItem(d.animeId, d.title, d.poster, d.episodes, d.score, "", "", d.status);
        boolean isFav = store.isFavorite(d.animeId);
        TextView favBtn = text(isFav ? "✓ Favorit" : "+ Favorit", 13f, isFav ? AnimeTheme.GREEN : AnimeTheme.TEXT, true);
        favBtn.setPadding(dp(18), dp(12), dp(18), dp(12));
        favBtn.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x336366F1));
        favBtn.setOnClickListener(v -> {
            boolean added = store.toggleFavorite(itemForFav);
            favBtn.setText(added ? "✓ Favorit" : "+ Favorit");
            favBtn.setTextColor(added ? AnimeTheme.GREEN : AnimeTheme.TEXT);
            toast(added ? "Disimpan ke Favorit" : "Dihapus dari Favorit");
        });
        actions.addView(favBtn);
        body.addView(actions, margins(match(), 0, 0, 0, 14));

        // Genres
        if (!d.genres.isEmpty()) {
            HorizontalScrollView gh = new HorizontalScrollView(this);
            gh.setHorizontalScrollBarEnabled(false);
            LinearLayout gr = row();
            gr.setPadding(dp(16), 0, dp(16), 0);
            for (AnimeApi.GenreItem g : d.genres) {
                TextView chip = text(g.title, 11f, AnimeTheme.ACCENT_LIGHT, true);
                chip.setPadding(dp(10), dp(5), dp(10), dp(5));
                chip.setBackground(AnimeTheme.pill(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1)));
                chip.setOnClickListener(v -> {
                    closeDetail();
                    switchTab(TAB_SEARCH);
                    activeGenreSlug = g.genreId;
                    runGenreFilter(g.genreId, g.title);
                });
                gr.addView(chip, margins(wrap(), 0, 0, 6, 0));
            }
            gh.addView(gr);
            body.addView(gh, margins(match(), 0, 0, 0, 14));
        }

        // Synopsis
        String syn = d.synopsis.isEmpty() ? "Sinopsis belum tersedia untuk anime ini. Nikmati streaming subtitle Indonesia langsung dari daftar episode di bawah." : d.synopsis;
        LinearLayout synBox = col();
        synBox.setPadding(dp(14), dp(12), dp(14), dp(12));
        synBox.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE, AnimeTheme.STROKE, dp(1), dp(12)));
        synBox.addView(text("Sinopsis", 12.5f, AnimeTheme.TEXT, true));
        TextView synTv = text(syn, 12.5f, AnimeTheme.TEXT_SEC, false);
        synTv.setLineSpacing(0f, 1.3f);
        synBox.addView(synTv, margins(match(), 0, 6, 0, 0));
        body.addView(synBox, margins(match(), 16, 0, 16, 18));

        // Episode list header
        LinearLayout epListBox = col();
        epListBox.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout epHead = row();
        epHead.setGravity(Gravity.CENTER_VERTICAL);
        epHead.addView(text("Daftar Episode (" + d.episodeList.size() + ")", 15f, AnimeTheme.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView sortBtn = text("Balik Urutan", 11.5f, AnimeTheme.ACCENT_LIGHT, true);
        sortBtn.setPadding(dp(10), dp(5), dp(10), dp(5));
        sortBtn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT_SOFT, 0, 0, dp(999), 0x336366F1));
        epHead.addView(sortBtn);
        epListBox.addView(epHead, margins(match(), 0, 0, 0, 10));

        LinearLayout epRows = col();
        Runnable fillEpisodes = () -> {
            epRows.removeAllViews();
            List<AnimeApi.EpisodeItem> list = new ArrayList<>(d.episodeList);
            if (episodesReversed) Collections.reverse(list);
            for (AnimeApi.EpisodeItem ep : list) {
                LinearLayout er = row();
                er.setGravity(Gravity.CENTER_VERTICAL);
                er.setPadding(dp(12), dp(12), dp(12), dp(12));
                er.setBackground(AnimeTheme.ripple(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(12), 0x336366F1));

                TextView num = text(ep.eps, 12.5f, AnimeTheme.ACCENT_LIGHT, true);
                num.setGravity(Gravity.CENTER);
                num.setBackground(AnimeTheme.roundRect(AnimeTheme.ACCENT_SOFT, AnimeTheme.ACCENT_BORDER, dp(1), dp(8)));
                er.addView(num, margins(new LinearLayout.LayoutParams(dp(40), dp(36)), 0, 0, 12, 0));

                LinearLayout etc = col();
                TextView et = text(ep.title, 12.8f, AnimeTheme.TEXT, true);
                et.setMaxLines(1);
                et.setEllipsize(TextUtils.TruncateAt.END);
                etc.addView(et);
                if (!ep.date.isEmpty()) {
                    etc.addView(text(ep.date + " · Sub Indo", 10.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
                }
                er.addView(etc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                er.addView(new ShadowIconView(this, "play", AnimeTheme.ACCENT_LIGHT),
                        new LinearLayout.LayoutParams(dp(15), dp(15)));

                er.setOnClickListener(v -> launchPlayer(ep.episodeId, d.animeId, d.title, d.poster, ep.title));
                epRows.addView(er, margins(match(), 0, 0, 0, 8));
            }
        };
        sortBtn.setOnClickListener(v -> {
            episodesReversed = !episodesReversed;
            fillEpisodes.run();
        });
        fillEpisodes.run();
        epListBox.addView(epRows, match());
        body.addView(epListBox, match());

        // Recommended carousel
        if (!d.recommended.isEmpty()) {
            body.addView(sectionHeader("Rekomendasi Serupa", null, null),
                    margins(match(), 16, 18, 16, 10));
            body.addView(buildHorizontalCarousel(d.recommended), match());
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

    // ===================== UI HELPERS =====================

    private void addTwoColGrid(LinearLayout container, List<AnimeApi.AnimeItem> items) {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int cardW = Math.max(dp(120), (screenW - dp(32) - dp(12)) / 2);

        for (int i = 0; i < items.size(); i += 2) {
            LinearLayout r = row();
            LinearLayout.LayoutParams lLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lLp.rightMargin = dp(6);
            r.addView(buildPosterCard(items.get(i), cardW), lLp);

            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            rLp.leftMargin = dp(6);
            if (i + 1 < items.size()) {
                r.addView(buildPosterCard(items.get(i + 1), cardW), rLp);
            } else {
                r.addView(new View(this), rLp);
            }
            container.addView(r, margins(match(), 0, 0, 0, 14));
        }
    }

    private View simplePageHeader(String title, String sub) {
        LinearLayout h = col();
        h.setPadding(dp(16), dp(14), dp(16), dp(12));
        TextView t = text(title, 22f, AnimeTheme.TEXT, true);
        t.setLetterSpacing(-0.02f);
        h.addView(t);
        h.addView(text(sub, 12f, AnimeTheme.MUTED, false), margins(wrap(), 0, 2, 0, 0));
        return h;
    }

    private View sectionHeader(String title, String action, View.OnClickListener click) {
        LinearLayout r = row();
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView tv = text(title, 16f, AnimeTheme.TEXT, true);
        tv.setLetterSpacing(-0.01f);
        r.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (action != null && click != null) {
            TextView act = text(action, 12f, AnimeTheme.ACCENT_LIGHT, true);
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
        box.addView(pb, new LinearLayout.LayoutParams(dp(34), dp(34)));
        box.addView(text(label, 12.5f, AnimeTheme.MUTED, false), margins(wrap(), 0, 12, 0, 0));
        return box;
    }

    private View errorBox(String msg, Runnable retry) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(18), dp(22), dp(18), dp(22));
        box.setBackground(AnimeTheme.roundRect(AnimeTheme.SURFACE_2, AnimeTheme.STROKE, dp(1), dp(14)));
        box.addView(text("Gagal memuat data", 14.5f, AnimeTheme.TEXT, true));
        TextView m = text(msg == null ? "Periksa koneksi internet kamu." : msg, 12f, AnimeTheme.MUTED, false);
        m.setGravity(Gravity.CENTER);
        box.addView(m, margins(wrap(), 0, 6, 0, 14));
        TextView btn = text("Coba Lagi", 12.5f, Color.WHITE, true);
        btn.setPadding(dp(20), dp(9), dp(20), dp(9));
        btn.setBackground(AnimeTheme.ripple(AnimeTheme.ACCENT, 0, 0, dp(10), 0x44FFFFFF));
        btn.setOnClickListener(v -> retry.run());
        box.addView(btn);
        return box;
    }

    private View emptyBox(String title, String sub) {
        LinearLayout box = col();
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(20), dp(48), dp(20), dp(48));
        box.addView(text(title, 15f, AnimeTheme.TEXT, true));
        TextView s = text(sub, 12f, AnimeTheme.MUTED, false);
        s.setGravity(Gravity.CENTER);
        box.addView(s, margins(wrap(), 0, 6, 0, 0));
        return box;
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
