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
import java.util.Map;

/**
 * Client for the free, open-source public Indonesian-subtitled anime API
 * (https://www.sankavollerei.web.id/anime — Otakudesu Sub Indo endpoints).
 *
 * Includes lightweight in-memory caching to stay well under the 30 req/min
 * public rate limit.
 */
final class AnimeApi {
    private static final String BASE = "https://www.sankavollerei.web.id/anime";
    private static final String UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";

    private static final long CACHE_TTL_MS = 5 * 60 * 1000L; // 5 min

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
        synchronized (detailCache) {
            detailCache.clear();
        }
        synchronized (episodeCache) {
            episodeCache.clear();
        }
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
        ServerOption(String title, String serverId, String quality) {
            this.title = title == null ? "Server" : title;
            this.serverId = serverId == null ? "" : serverId;
            this.quality = quality == null ? "" : quality;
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
        final String prevEpisodeId;
        final String nextEpisodeId;
        final List<QualityGroup> qualities = new ArrayList<>();

        EpisodeDetail(String episodeId, String title, String animeId, String releaseTime,
                      String defaultStreamingUrl, String prevEpisodeId, String nextEpisodeId) {
            this.episodeId = episodeId;
            this.title = title;
            this.animeId = animeId;
            this.releaseTime = releaseTime;
            this.defaultStreamingUrl = defaultStreamingUrl;
            this.prevEpisodeId = prevEpisodeId;
            this.nextEpisodeId = nextEpisodeId;
        }
    }

    static HomeData fetchHome(boolean forceRefresh) throws Exception {
        if (!forceRefresh && homeCache != null && homeCache.valid()) {
            return homeCache.data;
        }
        JSONObject root = getJson(BASE + "/home");
        JSONObject data = root.optJSONObject("data");
        if (data == null) throw new Exception("Data beranda anime tidak tersedia.");
        HomeData home = new HomeData();

        JSONObject onObj = data.optJSONObject("ongoing");
        if (onObj != null) {
            JSONArray arr = onObj.optJSONArray("animeList");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    home.ongoing.add(parseItem(arr.optJSONObject(i), "Ongoing"));
                }
            }
        }
        JSONObject coObj = data.optJSONObject("completed");
        if (coObj != null) {
            JSONArray arr = coObj.optJSONArray("animeList");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    home.completed.add(parseItem(arr.optJSONObject(i), "Completed"));
                }
            }
        }
        homeCache = new CacheEntry<>(home);
        return home;
    }

    static List<AnimeItem> fetchOngoing(int page) throws Exception {
        JSONObject root = getJson(BASE + "/ongoing-anime?page=" + Math.max(1, page));
        return parseAnimeListFromData(root, "Ongoing");
    }

    static List<AnimeItem> fetchCompleted(int page) throws Exception {
        JSONObject root = getJson(BASE + "/complete-anime?page=" + Math.max(1, page));
        return parseAnimeListFromData(root, "Completed");
    }

    static List<ScheduleDay> fetchSchedule() throws Exception {
        if (scheduleCache != null && scheduleCache.valid()) {
            return scheduleCache.data;
        }
        JSONObject root = getJson(BASE + "/schedule");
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
        scheduleCache = new CacheEntry<>(list);
        return list;
    }

    static List<GenreItem> fetchGenres() throws Exception {
        if (genresCache != null && genresCache.valid()) {
            return genresCache.data;
        }
        JSONObject root = getJson(BASE + "/genre");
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
        genresCache = new CacheEntry<>(list);
        return list;
    }

    static List<AnimeItem> fetchByGenre(String genreSlug, int page) throws Exception {
        String enc = URLEncoder.encode(genreSlug, "UTF-8");
        JSONObject root = getJson(BASE + "/genre/" + enc + "?page=" + Math.max(1, page));
        return parseAnimeListFromData(root, "");
    }

    static List<AnimeItem> search(String keyword) throws Exception {
        String enc = URLEncoder.encode(keyword.trim(), "UTF-8").replace("+", "%20");
        JSONObject root = getJson(BASE + "/search/" + enc);
        return parseAnimeListFromData(root, "");
    }

    static AnimeDetail fetchAnimeDetail(String animeId) throws Exception {
        synchronized (detailCache) {
            CacheEntry<AnimeDetail> cached = detailCache.get(animeId);
            if (cached != null && cached.valid()) return cached.data;
        }
        String enc = URLEncoder.encode(animeId, "UTF-8");
        JSONObject root = getJson(BASE + "/anime/" + enc);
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
            synopsis = ((String) synObj).trim();
        }

        String epVal = d.has("episodes") && !d.isNull("episodes") ? String.valueOf(d.opt("episodes")) : "";
        AnimeDetail detail = new AnimeDetail(
                animeId,
                d.optString("title", "Tanpa Judul"),
                d.optString("japanese", ""),
                d.optString("poster", ""),
                d.optString("score", ""),
                d.optString("type", ""),
                d.optString("status", ""),
                epVal,
                d.optString("duration", ""),
                d.optString("aired", ""),
                d.optString("studios", ""),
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

        synchronized (detailCache) {
            detailCache.put(animeId, new CacheEntry<>(detail));
        }
        return detail;
    }

    static EpisodeDetail fetchEpisode(String episodeId) throws Exception {
        synchronized (episodeCache) {
            CacheEntry<EpisodeDetail> cached = episodeCache.get(episodeId);
            if (cached != null && cached.valid()) return cached.data;
        }
        String enc = URLEncoder.encode(episodeId, "UTF-8");
        JSONObject root = getJson(BASE + "/episode/" + enc);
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
                prevId,
                nextId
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
        synchronized (episodeCache) {
            episodeCache.put(episodeId, new CacheEntry<>(ed));
        }
        return ed;
    }

    static String resolveServerUrl(String serverId) throws Exception {
        String enc = URLEncoder.encode(serverId, "UTF-8");
        JSONObject root = getJson(BASE + "/server/" + enc);
        JSONObject data = root.optJSONObject("data");
        if (data == null) throw new Exception("Server tidak merespons.");
        String url = data.optString("url", "").trim();
        if (url.isEmpty()) throw new Exception("URL streaming kosong dari server.");
        return url;
    }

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
                eps,
                o.optString("score", ""),
                o.optString("releaseDay", ""),
                latest,
                status
        );
    }

    private static JSONObject getJson(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", UA);
            conn.setRequestProperty("Accept", "application/json");
            int code = conn.getResponseCode();
            InputStream is = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            if (is == null) throw new Exception("Koneksi gagal (HTTP " + code + ").");
            String body = readStream(is);
            if (code == 429) {
                throw new Exception("Terlalu banyak permintaan (rate limit). Tunggu sebentar lalu coba lagi.");
            }
            if (code < 200 || code >= 300) {
                throw new Exception("Server anime error (HTTP " + code + ").");
            }
            return new JSONObject(body);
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
