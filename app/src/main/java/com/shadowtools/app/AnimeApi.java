package com.shadowtools.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Multi-server client for Indonesian-subtitled anime (Otakudesu Sub Indo):
 * - Primary:  https://www.sankavollerei.web.id/anime (full catalog + mirrors + /server/:id resolver)
 * - Fallback: https://otakudesu-api.vercel.app/api/anime (live backup for ongoing, complete,
 *             schedule, genre, search, details, and episode page fallback URL)
 *
 * Automatically falls back when the primary server returns 403/Cloudflare challenge,
 * 429 rate-limit, 5xx, timeout, or non-JSON responses.
 */
final class AnimeApi {
    private static final String PRIMARY_BASE = "https://www.sankavollerei.web.id/anime";
    private static final String BACKUP_BASE = "https://otakudesu-api.vercel.app/api/anime";
    private static final String OTAKUDESU_EP_FALLBACK = "https://otakudesu.host/episode/";
    private static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L; // 5 min
    private static final long REALTIME_STALE_MS = 2 * 60 * 1000L; // 2 min

    static final class CacheEntry<T> {
        final T data;
        final long time;
        CacheEntry(T data) {
            this.data = data;
            this.time = System.currentTimeMillis();
        }
        boolean valid() {
            return System.currentTimeMillis() - time < CACHE_TTL_MS;
        }
    }

    private static CacheEntry<HomeData> homeCache;
    private static CacheEntry<List<ScheduleDay>> scheduleCache;
    private static CacheEntry<List<GenreItem>> genresCache;
    private static final Map<String, CacheEntry<AnimeDetail>> detailCache = new HashMap<>();
    private static final Map<String, CacheEntry<EpisodeDetail>> episodeCache = new HashMap<>();

    private static volatile String activeSourceName = "Sanka";
    private static volatile long lastHomeSyncMs = 0L;
    private static volatile long lastScheduleSyncMs = 0L;
    private static volatile long primaryCooldownUntilMs = 0L;

    static String getActiveSourceName() {
        return activeSourceName;
    }

    static long getLastHomeSyncMs() {
        return lastHomeSyncMs;
    }

    static long getLastScheduleSyncMs() {
        return lastScheduleSyncMs;
    }

    static boolean isHomeStale() {
        return lastHomeSyncMs <= 0L || (System.currentTimeMillis() - lastHomeSyncMs > REALTIME_STALE_MS);
    }

    static boolean isScheduleStale() {
        return lastScheduleSyncMs <= 0L || (System.currentTimeMillis() - lastScheduleSyncMs > REALTIME_STALE_MS);
    }

    static AnimeDetail getCachedDetail(String animeId) {
        if (animeId == null || animeId.isEmpty()) return null;
        synchronized (detailCache) {
            CacheEntry<AnimeDetail> cached = detailCache.get(animeId);
            if (cached != null && cached.valid()) return cached.data;
        }
        return null;
    }

    static void clearCache() {
        homeCache = null;
        scheduleCache = null;
        genresCache = null;
        lastHomeSyncMs = 0L;
        lastScheduleSyncMs = 0L;
        primaryCooldownUntilMs = 0L;
        synchronized (detailCache) {
            detailCache.clear();
        }
        synchronized (episodeCache) {
            episodeCache.clear();
        }
    }

    private static boolean shouldTryPrimary() {
        return System.currentTimeMillis() >= primaryCooldownUntilMs;
    }

    private static void markPrimarySuccess() {
        activeSourceName = "Sanka";
        primaryCooldownUntilMs = 0L;
    }

    private static void markPrimaryFailure(Exception e) {
        // Brief cooldown (60s) on hard blocks like HTTP 403 / Cloudflare so UI doesn't lag per request
        String msg = e == null || e.getMessage() == null ? "" : e.getMessage().toLowerCase(Locale.US);
        if (msg.contains("403") || msg.contains("cloudflare") || msg.contains("diblokir") || msg.contains("429")) {
            primaryCooldownUntilMs = System.currentTimeMillis() + 60_000L;
        }
    }

    private static void markBackupSuccess() {
        activeSourceName = "Otakudesu Backup";
    }

    static final class AnimeItem {
        final String animeId;
        final String title;
        final String poster;
        final String episodes;
        final String score;
        final String releaseDay;
        final String latestDate;
        final String status;

        AnimeItem(String animeId, String title, String poster, String episodes,
                  String score, String releaseDay, String latestDate, String status) {
            this.animeId = animeId == null ? "" : animeId;
            this.title = title == null ? "Tanpa Judul" : title;
            this.poster = poster == null ? "" : poster;
            this.episodes = episodes == null ? "" : episodes;
            this.score = score == null ? "" : score;
            this.releaseDay = releaseDay == null ? "" : releaseDay;
            this.latestDate = latestDate == null ? "" : latestDate;
            this.status = status == null ? "" : status;
        }
    }

    static final class HomeData {
        final List<AnimeItem> ongoing = new ArrayList<>();
        final List<AnimeItem> completed = new ArrayList<>();
    }

    static final class GenreItem {
        final String genreId;
        final String title;
        GenreItem(String genreId, String title) {
            this.genreId = genreId == null ? "" : genreId;
            this.title = title == null ? "" : title;
        }
    }

    static final class ScheduleDay {
        final String day;
        final List<AnimeItem> items = new ArrayList<>();
        ScheduleDay(String day) {
            this.day = day == null ? "" : day;
        }
    }

    static final class EpisodeItem {
        final String episodeId;
        final String title;
        final String eps;
        final String date;
        EpisodeItem(String episodeId, String title, String eps, String date) {
            this.episodeId = episodeId == null ? "" : episodeId;
            this.title = title == null ? "" : title;
            this.eps = eps == null ? "" : eps;
            this.date = date == null ? "" : date;
        }
    }

    static final class AnimeDetail {
        final String animeId;
        final String title;
        final String japanese;
        final String poster;
        final String score;
        final String type;
        final String status;
        final String episodes;
        final String duration;
        final String aired;
        final String studios;
        final String synopsis;
        final List<GenreItem> genres = new ArrayList<>();
        final List<EpisodeItem> episodeList = new ArrayList<>();
        final List<AnimeItem> recommended = new ArrayList<>();

        AnimeDetail(String animeId, String title, String japanese, String poster, String score,
                    String type, String status, String episodes, String duration, String aired,
                    String studios, String synopsis) {
            this.animeId = animeId;
            this.title = title;
            this.japanese = japanese;
            this.poster = poster;
            this.score = score;
            this.type = type;
            this.status = status;
            this.episodes = episodes;
            this.duration = duration;
            this.aired = aired;
            this.studios = studios;
            this.synopsis = synopsis;
        }
    }

    static final class ServerOption {
        final String title;
        final String serverId;
        final String quality;
        final String directUrl;

        ServerOption(String title, String serverId, String quality) {
            this(title, serverId, quality, "");
        }

        ServerOption(String title, String serverId, String quality, String directUrl) {
            this.title = title == null ? "Server" : title;
            this.serverId = serverId == null ? "" : serverId;
            this.quality = quality == null ? "" : quality;
            this.directUrl = directUrl == null ? "" : directUrl;
        }
    }

    static final class QualityGroup {
        final String title; // e.g. "360p", "480p", "720p"
        final List<ServerOption> servers = new ArrayList<>();
        QualityGroup(String title) {
            this.title = title == null ? "Auto" : title;
        }
    }

    static final class EpisodeDetail {
        final String episodeId;
        final String title;
        final String animeId;
        final String releaseTime;
        final String defaultStreamingUrl;
        final String fallbackPageUrl;
        final String prevEpisodeId;
        final String nextEpisodeId;
        final String sourceName;
        final List<QualityGroup> qualities = new ArrayList<>();

        EpisodeDetail(String episodeId, String title, String animeId, String releaseTime,
                      String defaultStreamingUrl, String fallbackPageUrl,
                      String prevEpisodeId, String nextEpisodeId, String sourceName) {
            this.episodeId = episodeId;
            this.title = title;
            this.animeId = animeId;
            this.releaseTime = releaseTime;
            this.defaultStreamingUrl = defaultStreamingUrl == null ? "" : defaultStreamingUrl;
            this.fallbackPageUrl = fallbackPageUrl == null ? "" : fallbackPageUrl;
            this.prevEpisodeId = prevEpisodeId == null ? "" : prevEpisodeId;
            this.nextEpisodeId = nextEpisodeId == null ? "" : nextEpisodeId;
            this.sourceName = sourceName == null ? "" : sourceName;
        }
    }

    // ===================== PUBLIC API METHODS =====================

    static HomeData fetchHome(boolean forceRefresh) throws Exception {
        if (!forceRefresh && homeCache != null && homeCache.valid()) {
            return homeCache.data;
        }
        Exception primaryErr = null;
        if (forceRefresh) primaryCooldownUntilMs = 0L;
        if (shouldTryPrimary()) {
            try {
                HomeData home = fetchHomePrimary();
                if (!home.ongoing.isEmpty() || !home.completed.isEmpty()) {
                    markPrimarySuccess();
                    homeCache = new CacheEntry<>(home);
                    lastHomeSyncMs = System.currentTimeMillis();
                    return home;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            HomeData home = fetchHomeBackup();
            if (!home.ongoing.isEmpty() || !home.completed.isEmpty()) {
                markBackupSuccess();
                homeCache = new CacheEntry<>(home);
                lastHomeSyncMs = System.currentTimeMillis();
                return home;
            }
            throw new Exception("Data beranda anime kosong dari semua server.");
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat beranda anime", primaryErr, backupErr);
        }
    }

    static List<AnimeItem> fetchOngoing(int page) throws Exception {
        int p = Math.max(1, page);
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                JSONObject root = getJson(PRIMARY_BASE + "/ongoing-anime?page=" + p, 10000, 12000);
                List<AnimeItem> list = parseAnimeListFromData(root, "Ongoing");
                if (!list.isEmpty()) {
                    markPrimarySuccess();
                    return list;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            List<AnimeItem> list = fetchBackupList(BACKUP_BASE + "/ongoing?page=" + p, "Ongoing");
            markBackupSuccess();
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat ongoing", primaryErr, backupErr);
        }
    }

    static List<AnimeItem> fetchCompleted(int page) throws Exception {
        int p = Math.max(1, page);
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                JSONObject root = getJson(PRIMARY_BASE + "/complete-anime?page=" + p, 10000, 12000);
                List<AnimeItem> list = parseAnimeListFromData(root, "Completed");
                if (!list.isEmpty()) {
                    markPrimarySuccess();
                    return list;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            List<AnimeItem> list = fetchBackupList(BACKUP_BASE + "/complete?page=" + p, "Completed");
            markBackupSuccess();
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat anime tamat", primaryErr, backupErr);
        }
    }

    static List<ScheduleDay> fetchSchedule() throws Exception {
        return fetchSchedule(false);
    }

    static List<ScheduleDay> fetchSchedule(boolean forceRefresh) throws Exception {
        if (!forceRefresh && scheduleCache != null && scheduleCache.valid()) {
            return scheduleCache.data;
        }
        Exception primaryErr = null;
        if (forceRefresh) primaryCooldownUntilMs = 0L;
        if (shouldTryPrimary()) {
            try {
                List<ScheduleDay> list = fetchSchedulePrimary();
                if (!list.isEmpty()) {
                    markPrimarySuccess();
                    scheduleCache = new CacheEntry<>(list);
                    lastScheduleSyncMs = System.currentTimeMillis();
                    return list;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            List<ScheduleDay> list = fetchScheduleBackup();
            markBackupSuccess();
            scheduleCache = new CacheEntry<>(list);
            lastScheduleSyncMs = System.currentTimeMillis();
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat jadwal rilis", primaryErr, backupErr);
        }
    }

    static List<GenreItem> fetchGenres() throws Exception {
        if (genresCache != null && genresCache.valid()) {
            return genresCache.data;
        }
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                JSONObject root = getJson(PRIMARY_BASE + "/genre", 10000, 12000);
                JSONObject data = root.optJSONObject("data");
                JSONArray arr = data != null ? data.optJSONArray("genreList") : null;
                List<GenreItem> list = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        list.add(new GenreItem(o.optString("genreId"), o.optString("title")));
                    }
                }
                if (!list.isEmpty()) {
                    markPrimarySuccess();
                    genresCache = new CacheEntry<>(list);
                    return list;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            JSONObject root = getJson(BACKUP_BASE + "/genre", 12000, 15000);
            JSONArray arr = root.optJSONArray("data");
            List<GenreItem> list = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String slug = o.optString("slug", o.optString("genreId", ""));
                    String name = o.optString("name", o.optString("title", slug));
                    if (!slug.isEmpty()) list.add(new GenreItem(slug, name));
                }
            }
            markBackupSuccess();
            genresCache = new CacheEntry<>(list);
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat daftar genre", primaryErr, backupErr);
        }
    }

    static List<AnimeItem> fetchByGenre(String genreSlug, int page) throws Exception {
        int p = Math.max(1, page);
        String enc = URLEncoder.encode(genreSlug, "UTF-8");
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                JSONObject root = getJson(PRIMARY_BASE + "/genre/" + enc + "?page=" + p, 10000, 12000);
                List<AnimeItem> list = parseAnimeListFromData(root, "");
                if (!list.isEmpty()) {
                    markPrimarySuccess();
                    return list;
                }
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            List<AnimeItem> list = fetchBackupList(BACKUP_BASE + "/genre/" + enc + "?page=" + p, "");
            markBackupSuccess();
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat genre " + genreSlug, primaryErr, backupErr);
        }
    }

    static List<AnimeItem> search(String keyword) throws Exception {
        String q = keyword == null ? "" : keyword.trim();
        String encPath = URLEncoder.encode(q, "UTF-8").replace("+", "%20");
        String encQuery = URLEncoder.encode(q, "UTF-8");
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                JSONObject root = getJson(PRIMARY_BASE + "/search/" + encPath, 10000, 12000);
                List<AnimeItem> list = parseAnimeListFromData(root, "");
                markPrimarySuccess();
                return list;
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            List<AnimeItem> list = fetchBackupList(BACKUP_BASE + "/search?q=" + encQuery, "");
            markBackupSuccess();
            return list;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal mencari anime", primaryErr, backupErr);
        }
    }

    static AnimeDetail fetchAnimeDetail(String animeId) throws Exception {
        synchronized (detailCache) {
            CacheEntry<AnimeDetail> cached = detailCache.get(animeId);
            if (cached != null && cached.valid()) return cached.data;
        }
        String enc = URLEncoder.encode(animeId, "UTF-8");
        Exception primaryErr = null;
        if (shouldTryPrimary()) {
            try {
                AnimeDetail detail = fetchDetailPrimary(animeId, enc);
                markPrimarySuccess();
                synchronized (detailCache) {
                    detailCache.put(animeId, new CacheEntry<>(detail));
                }
                return detail;
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            AnimeDetail detail = fetchDetailBackup(animeId, enc);
            markBackupSuccess();
            synchronized (detailCache) {
                detailCache.put(animeId, new CacheEntry<>(detail));
            }
            return detail;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat detail anime", primaryErr, backupErr);
        }
    }

    static EpisodeDetail fetchEpisode(String episodeId) throws Exception {
        return fetchEpisode(episodeId, false);
    }

    static EpisodeDetail fetchEpisode(String episodeId, boolean forceRefresh) throws Exception {
        if (!forceRefresh) {
            synchronized (episodeCache) {
                CacheEntry<EpisodeDetail> cached = episodeCache.get(episodeId);
                if (cached != null && cached.valid()) return cached.data;
            }
        }
        String enc = URLEncoder.encode(episodeId, "UTF-8");
        Exception primaryErr = null;
        if (forceRefresh) primaryCooldownUntilMs = 0L;
        if (shouldTryPrimary()) {
            try {
                EpisodeDetail ed = fetchEpisodePrimary(episodeId, enc);
                markPrimarySuccess();
                synchronized (episodeCache) {
                    episodeCache.put(episodeId, new CacheEntry<>(ed));
                }
                return ed;
            } catch (Exception e) {
                primaryErr = e;
                markPrimaryFailure(e);
            }
        }
        try {
            EpisodeDetail ed = fetchEpisodeBackup(episodeId, enc);
            markBackupSuccess();
            synchronized (episodeCache) {
                episodeCache.put(episodeId, new CacheEntry<>(ed));
            }
            return ed;
        } catch (Exception backupErr) {
            throw combineErrors("Gagal memuat link streaming episode", primaryErr, backupErr);
        }
    }

    static String resolveServerUrl(String serverId) throws Exception {
        if (serverId == null || serverId.trim().isEmpty()) {
            throw new Exception("ID server kosong.");
        }
        String enc = URLEncoder.encode(serverId, "UTF-8");
        JSONObject root = getJson(PRIMARY_BASE + "/server/" + enc, 12000, 15000);
        JSONObject data = root.optJSONObject("data");
        if (data == null) throw new Exception("Server tidak merespons.");
        String url = data.optString("url", "").trim();
        if (url.isEmpty()) throw new Exception("URL streaming kosong dari server.");
        markPrimarySuccess();
        return url;
    }

    // ===================== PRIMARY SERVER PARSERS (SANKAVOLLEREI) =====================

    private static HomeData fetchHomePrimary() throws Exception {
        JSONObject root = getJson(PRIMARY_BASE + "/home", 10000, 12000);
        JSONObject data = root.optJSONObject("data");
        if (data == null) throw new Exception("Data beranda anime tidak tersedia.");
        HomeData home = new HomeData();

        JSONObject onObj = data.optJSONObject("ongoing");
        if (onObj != null) {
            JSONArray arr = onObj.optJSONArray("animeList");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) home.ongoing.add(parseItem(o, "Ongoing"));
                }
            }
        }
        JSONObject coObj = data.optJSONObject("completed");
        if (coObj != null) {
            JSONArray arr = coObj.optJSONArray("animeList");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) home.completed.add(parseItem(o, "Completed"));
                }
            }
        }
        return home;
    }

    private static List<ScheduleDay> fetchSchedulePrimary() throws Exception {
        JSONObject root = getJson(PRIMARY_BASE + "/schedule", 10000, 12000);
        JSONArray arr = root.optJSONArray("data");
        List<ScheduleDay> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                ScheduleDay day = new ScheduleDay(o.optString("day", "Lainnya"));
                JSONArray items = o.optJSONArray("anime_list");
                if (items != null) {
                    for (int j = 0; j < items.length(); j++) {
                        JSONObject it = items.optJSONObject(j);
                        if (it == null) continue;
                        String id = it.optString("slug", it.optString("animeId", ""));
                        day.items.add(new AnimeItem(
                                id,
                                it.optString("title", "Tanpa Judul"),
                                it.optString("poster", ""),
                                "", "", day.day, "", "Ongoing"
                        ));
                    }
                }
                list.add(day);
            }
        }
        return list;
    }

    private static AnimeDetail fetchDetailPrimary(String animeId, String enc) throws Exception {
        JSONObject root = getJson(PRIMARY_BASE + "/anime/" + enc, 10000, 14000);
        JSONObject d = root.optJSONObject("data");
        if (d == null) throw new Exception("Detail anime tidak ditemukan.");

        String synopsis = "";
        Object synObj = d.opt("synopsis");
        if (synObj instanceof JSONObject) {
            JSONArray ps = ((JSONObject) synObj).optJSONArray("paragraphs");
            if (ps != null && ps.length() > 0) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < ps.length(); i++) {
                    String line = ps.optString(i, "").trim();
                    if (!line.isEmpty()) {
                        if (sb.length() > 0) sb.append("\n\n");
                        sb.append(line);
                    }
                }
                synopsis = sb.toString();
            }
        } else if (synObj instanceof String) {
            synopsis = cleanNullable((String) synObj);
        }

        String epVal = d.has("episodes") && !d.isNull("episodes") ? String.valueOf(d.opt("episodes")) : "";
        AnimeDetail detail = new AnimeDetail(
                animeId,
                d.optString("title", "Tanpa Judul"),
                cleanNullable(d.optString("japanese", "")),
                cleanNullable(d.optString("poster", "")),
                cleanNullable(d.optString("score", "")),
                cleanNullable(d.optString("type", "")),
                cleanNullable(d.optString("status", "")),
                cleanNullable(epVal),
                cleanNullable(d.optString("duration", "")),
                cleanNullable(d.optString("aired", "")),
                cleanNullable(d.optString("studios", "")),
                synopsis
        );

        JSONArray genres = d.optJSONArray("genreList");
        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                JSONObject g = genres.optJSONObject(i);
                if (g != null) detail.genres.add(new GenreItem(g.optString("genreId"), g.optString("title")));
            }
        }

        JSONArray eps = d.optJSONArray("episodeList");
        if (eps != null) {
            for (int i = 0; i < eps.length(); i++) {
                JSONObject e = eps.optJSONObject(i);
                if (e == null) continue;
                String epsNum = e.has("eps") && !e.isNull("eps") ? String.valueOf(e.opt("eps")) : String.valueOf(i + 1);
                detail.episodeList.add(new EpisodeItem(
                        e.optString("episodeId", ""),
                        e.optString("title", "Episode " + epsNum),
                        epsNum,
                        e.optString("date", "")
                ));
            }
        }

        JSONArray recs = d.optJSONArray("recommendedAnimeList");
        if (recs != null) {
            for (int i = 0; i < recs.length(); i++) {
                JSONObject r = recs.optJSONObject(i);
                if (r != null) detail.recommended.add(parseItem(r, ""));
            }
        }
        return detail;
    }

    private static EpisodeDetail fetchEpisodePrimary(String episodeId, String enc) throws Exception {
        JSONObject root = getJson(PRIMARY_BASE + "/episode/" + enc, 10000, 14000);
        JSONObject d = root.optJSONObject("data");
        if (d == null) throw new Exception("Data episode tidak tersedia.");

        String prevId = "";
        JSONObject prev = d.optJSONObject("prevEpisode");
        if (prev != null) prevId = prev.optString("episodeId", "");

        String nextId = "";
        JSONObject next = d.optJSONObject("nextEpisode");
        if (next != null) nextId = next.optString("episodeId", "");

        EpisodeDetail ed = new EpisodeDetail(
                episodeId,
                d.optString("title", "Episode"),
                d.optString("animeId", ""),
                d.optString("releaseTime", ""),
                d.optString("defaultStreamingUrl", ""),
                OTAKUDESU_EP_FALLBACK + episodeId + "/",
                prevId,
                nextId,
                "Sanka"
        );

        JSONObject serverObj = d.optJSONObject("server");
        if (serverObj != null) {
            JSONArray qArr = serverObj.optJSONArray("qualities");
            if (qArr != null) {
                for (int i = 0; i < qArr.length(); i++) {
                    JSONObject qo = qArr.optJSONObject(i);
                    if (qo == null) continue;
                    String qTitle = qo.optString("title", "Auto");
                    QualityGroup qg = new QualityGroup(qTitle);
                    JSONArray sArr = qo.optJSONArray("serverList");
                    if (sArr != null) {
                        for (int j = 0; j < sArr.length(); j++) {
                            JSONObject so = sArr.optJSONObject(j);
                            if (so == null) continue;
                            String sid = so.optString("serverId", "");
                            if (!sid.isEmpty()) {
                                qg.servers.add(new ServerOption(so.optString("title", "Mirror"), sid, qTitle));
                            }
                        }
                    }
                    if (!qg.servers.isEmpty()) ed.qualities.add(qg);
                }
            }
        }
        return ed;
    }

    // ===================== BACKUP SERVER PARSERS (OTAKUDESU-API.VERCEL.APP) =====================

    private static HomeData fetchHomeBackup() throws Exception {
        HomeData home = new HomeData();
        Exception ongoingErr = null;
        try {
            home.ongoing.addAll(fetchBackupList(BACKUP_BASE + "/ongoing?page=1", "Ongoing"));
        } catch (Exception e) {
            ongoingErr = e;
        }
        try {
            home.completed.addAll(fetchBackupList(BACKUP_BASE + "/complete?page=1", "Completed"));
        } catch (Exception e) {
            if (home.ongoing.isEmpty()) {
                throw ongoingErr != null ? ongoingErr : e;
            }
        }
        return home;
    }

    private static List<AnimeItem> fetchBackupList(String url, String defaultStatus) throws Exception {
        JSONObject root = getJson(url, 12000, 18000);
        JSONArray arr = root.optJSONArray("data");
        List<AnimeItem> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                list.add(parseBackupItem(o, defaultStatus));
            }
        }
        return list;
    }

    private static AnimeItem parseBackupItem(JSONObject o, String defaultStatus) {
        String id = cleanNullable(o.optString("slug", o.optString("animeId", "")));
        String title = cleanNullable(o.optString("title", "Tanpa Judul"));
        if (title.isEmpty()) title = "Tanpa Judul";
        String poster = cleanNullable(o.optString("thumbnail", o.optString("poster", "")));
        String epRaw = cleanNullable(o.optString("episode", o.optString("episodes", "")));
        String eps = AnimeTheme.extractEpNumber(epRaw, "");
        if (eps.isEmpty() && !epRaw.isEmpty()) {
            eps = epRaw.replaceAll("(?i)\\s*episode\\s*", "").replaceAll("(?i)\\s*eps\\s*", "").trim();
        }
        String score = cleanNullable(o.optString("score", o.optString("rating", "")));
        String day = cleanNullable(o.optString("episodeType", ""));
        String latest = cleanNullable(o.optString("releaseDay", o.optString("releaseDate", o.optString("date", ""))));
        String status = cleanNullable(o.optString("status", defaultStatus));
        if (status.isEmpty()) status = defaultStatus;
        return new AnimeItem(id, title, poster, eps, score, day, latest, status);
    }

    private static List<ScheduleDay> fetchScheduleBackup() throws Exception {
        JSONObject root = getJson(BACKUP_BASE + "/schedule", 12000, 18000);
        JSONArray arr = root.optJSONArray("data");
        List<ScheduleDay> list = new ArrayList<>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                ScheduleDay day = new ScheduleDay(o.optString("day", "Lainnya"));
                JSONArray items = o.optJSONArray("animeList");
                if (items == null) items = o.optJSONArray("anime_list");
                if (items != null) {
                    for (int j = 0; j < items.length(); j++) {
                        JSONObject it = items.optJSONObject(j);
                        if (it == null) continue;
                        String id = cleanNullable(it.optString("slug", it.optString("animeId", "")));
                        day.items.add(new AnimeItem(
                                id,
                                cleanNullable(it.optString("title", "Tanpa Judul")),
                                cleanNullable(it.optString("thumbnail", it.optString("poster", ""))),
                                "", "", day.day, "", "Ongoing"
                        ));
                    }
                }
                list.add(day);
            }
        }
        return list;
    }

    private static AnimeDetail fetchDetailBackup(String animeId, String enc) throws Exception {
        JSONObject root = getJson(BACKUP_BASE + "/details/" + enc, 12000, 18000);
        JSONObject d = root.optJSONObject("data");
        if (d == null) throw new Exception("Detail anime tidak ditemukan.");

        String totalEps = cleanNullable(d.optString("totalEpisodes", ""));
        if ("Unknown".equalsIgnoreCase(totalEps)) totalEps = "";

        AnimeDetail detail = new AnimeDetail(
                animeId,
                cleanNullable(d.optString("title", "Tanpa Judul")),
                cleanNullable(d.optString("japaneseTitle", d.optString("japanese", ""))),
                cleanNullable(d.optString("thumbnail", d.optString("poster", ""))),
                cleanNullable(d.optString("score", "")),
                cleanNullable(d.optString("type", "")),
                cleanNullable(d.optString("status", "")),
                totalEps,
                cleanNullable(d.optString("duration", "")),
                cleanNullable(d.optString("releaseDate", d.optString("aired", ""))),
                cleanNullable(d.optString("studio", d.optString("studios", ""))),
                cleanNullable(d.optString("synopsis", ""))
        );

        JSONArray genres = d.optJSONArray("genres");
        if (genres != null) {
            for (int i = 0; i < genres.length(); i++) {
                String gName = cleanNullable(genres.optString(i, ""));
                if (!gName.isEmpty()) {
                    String gSlug = gName.toLowerCase(Locale.US).replace(' ', '-');
                    detail.genres.add(new GenreItem(gSlug, gName));
                }
            }
        }

        JSONArray eps = d.optJSONArray("episodeList");
        if (eps != null) {
            for (int i = 0; i < eps.length(); i++) {
                JSONObject e = eps.optJSONObject(i);
                if (e == null) continue;
                String slug = cleanNullable(e.optString("slug", e.optString("episodeId", "")));
                String epsNum = e.has("episodeNumber") && !e.isNull("episodeNumber")
                        ? String.valueOf(e.opt("episodeNumber"))
                        : String.valueOf(eps.length() - i);
                detail.episodeList.add(new EpisodeItem(
                        slug,
                        cleanNullable(e.optString("title", "Episode " + epsNum)),
                        epsNum,
                        cleanNullable(e.optString("releaseDate", e.optString("date", "")))
                ));
            }
        }
        return detail;
    }

    private static EpisodeDetail fetchEpisodeBackup(String episodeId, String enc) throws Exception {
        JSONObject root = getJson(BACKUP_BASE + "/stream/" + enc, 12000, 18000);
        JSONObject d = root.optJSONObject("data");
        if (d == null) throw new Exception("Data episode tidak tersedia.");

        String animeId = "";
        String prevId = "";
        String nextId = "";
        JSONObject nav = d.optJSONObject("navigation");
        if (nav != null) {
            JSONObject prev = nav.optJSONObject("prev");
            if (prev != null) prevId = cleanNullable(prev.optString("slug", ""));
            JSONObject next = nav.optJSONObject("next");
            if (next != null) nextId = cleanNullable(next.optString("slug", ""));
            JSONObject list = nav.optJSONObject("list");
            if (list != null) animeId = cleanNullable(list.optString("slug", ""));
        }

        String defaultUrl = "";
        QualityGroup autoGroup = new QualityGroup("Auto");
        JSONArray streams = d.optJSONArray("streamingUrls");
        if (streams != null) {
            for (int i = 0; i < streams.length(); i++) {
                Object item = streams.opt(i);
                if (item instanceof String) {
                    String u = ((String) item).trim();
                    if (!u.isEmpty()) {
                        if (defaultUrl.isEmpty()) defaultUrl = u;
                        autoGroup.servers.add(new ServerOption("Mirror " + (i + 1), "", "Auto", u));
                    }
                } else if (item instanceof JSONObject) {
                    JSONObject so = (JSONObject) item;
                    String u = cleanNullable(so.optString("url", so.optString("src", "")));
                    if (!u.isEmpty()) {
                        String lbl = cleanNullable(so.optString("title", so.optString("quality", "Mirror " + (i + 1))));
                        if (defaultUrl.isEmpty()) defaultUrl = u;
                        autoGroup.servers.add(new ServerOption(lbl, "", "Auto", u));
                    }
                }
            }
        }

        String sourceUrl = "";
        JSONObject meta = root.optJSONObject("meta");
        if (meta != null) sourceUrl = cleanNullable(meta.optString("source", ""));
        String pageFallback = !sourceUrl.isEmpty() ? sourceUrl : (OTAKUDESU_EP_FALLBACK + episodeId + "/");

        EpisodeDetail ed = new EpisodeDetail(
                episodeId,
                cleanNullable(d.optString("title", "Episode")),
                animeId,
                "",
                defaultUrl,
                pageFallback,
                prevId,
                nextId,
                "Otakudesu Backup"
        );
        if (!autoGroup.servers.isEmpty()) {
            ed.qualities.add(autoGroup);
        }
        return ed;
    }

    // ===================== SHARED PARSERS & HTTP =====================

    private static List<AnimeItem> parseAnimeListFromData(JSONObject root, String defaultStatus) {
        List<AnimeItem> list = new ArrayList<>();
        JSONObject data = root.optJSONObject("data");
        JSONArray arr = data != null ? data.optJSONArray("animeList") : null;
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) list.add(parseItem(o, defaultStatus));
            }
        }
        return list;
    }

    private static AnimeItem parseItem(JSONObject o, String defaultStatus) {
        String eps = "";
        if (o.has("episodes") && !o.isNull("episodes")) {
            eps = String.valueOf(o.opt("episodes"));
        }
        String status = o.optString("status", defaultStatus);
        String latest = o.optString("latestReleaseDate", o.optString("lastReleaseDate", ""));
        return new AnimeItem(
                o.optString("animeId", o.optString("slug", "")),
                o.optString("title", "Tanpa Judul"),
                o.optString("poster", ""),
                cleanNullable(eps),
                cleanNullable(o.optString("score", "")),
                cleanNullable(o.optString("releaseDay", "")),
                cleanNullable(latest),
                cleanNullable(status)
        );
    }

    private static String cleanNullable(String s) {
        if (s == null) return "";
        String t = s.trim();
        return "null".equalsIgnoreCase(t) ? "" : t;
    }

    private static Exception combineErrors(String prefix, Exception primary, Exception backup) {
        String pMsg = primary != null && primary.getMessage() != null ? primary.getMessage() : "";
        String bMsg = backup != null && backup.getMessage() != null ? backup.getMessage() : "";
        if (!pMsg.isEmpty() && !bMsg.isEmpty()) {
            return new Exception(prefix + " (Primary: " + pMsg + " | Backup: " + bMsg + ")");
        }
        return new Exception(prefix + ": " + (!bMsg.isEmpty() ? bMsg : pMsg));
    }

    private static JSONObject getJson(String urlStr, int connectTimeoutMs, int readTimeoutMs) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "application/json, text/plain, */*");
            conn.setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7");
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) throw new Exception("Koneksi gagal (HTTP " + code + ").");
            String body = readStream(is);
            if (code == 403) {
                throw new Exception("Server diblokir/Cloudflare (HTTP 403).");
            }
            if (code == 429) {
                throw new Exception("Terlalu banyak permintaan (rate limit HTTP 429).");
            }
            if (code < 200 || code >= 300) {
                throw new Exception("Server anime error (HTTP " + code + ").");
            }
            String trimmed = body.trim();
            if (!trimmed.startsWith("{")) {
                throw new Exception("Respons server bukan JSON (kemungkinan Cloudflare/challenge).");
            }
            return new JSONObject(trimmed);
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String readStream(InputStream is) throws Exception {
        BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) {
            sb.append(line).append('\n');
        }
        br.close();
        return sb.toString();
    }

    private AnimeApi() {}
}
