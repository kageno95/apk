package com.shadowtools.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Local SharedPreferences store for ShadowNime:
 * - Default streaming quality, auto-next, skip intro duration, playback speed
 * - Watch history with episode progress (resume bar & timestamp)
 * - Watched episode tracking for Episode List checkmarks / progress bars
 * - Bookmarks / watchlist & view mode preferences
 * Zero login, zero premium, zero chat.
 */
final class AnimeStore {
    private static final String PREFS = "shadow_anime_prefs_v1";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_AUTO_NEXT = "auto_next";
    private static final String KEY_SKIP_SEC = "skip_intro_sec";
    private static final String KEY_SPEED = "playback_speed";
    private static final String KEY_EP_VIEW = "episode_view_mode";
    private static final String KEY_HIST_VIEW = "history_view_mode";
    private static final String KEY_HISTORY = "watch_history";
    private static final String KEY_WATCHED_MAP = "watched_episodes_map";
    private static final String KEY_FAVORITES = "favorites";

    static final String[] QUALITY_OPTIONS = {"Auto", "1080p", "720p", "480p", "360p"};
    static final int[] SKIP_OPTIONS = {60, 85, 90, 120};
    static final float[] SPEED_OPTIONS = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};

    static final class EpisodeProgress {
        final int progressSec;
        final int durationSec;
        final long timestamp;

        EpisodeProgress(int progressSec, int durationSec, long timestamp) {
            this.progressSec = Math.max(0, progressSec);
            this.durationSec = Math.max(0, durationSec);
            this.timestamp = timestamp;
        }

        float ratio() {
            if (durationSec <= 0) return progressSec > 0 ? 0.35f : 0f;
            float r = (float) progressSec / (float) durationSec;
            return Math.max(0.03f, Math.min(1f, r));
        }
    }

    static final class HistoryEntry {
        final String animeId;
        final String animeTitle;
        final String poster;
        final String episodeId;
        final String episodeTitle;
        final String episodeNum;
        final int progressSec;
        final int durationSec;
        final long timestamp;

        HistoryEntry(String animeId, String animeTitle, String poster,
                     String episodeId, String episodeTitle, String episodeNum,
                     int progressSec, int durationSec, long timestamp) {
            this.animeId = animeId == null ? "" : animeId;
            this.animeTitle = animeTitle == null ? "" : animeTitle;
            this.poster = poster == null ? "" : poster;
            this.episodeId = episodeId == null ? "" : episodeId;
            this.episodeTitle = episodeTitle == null ? "" : episodeTitle;
            this.episodeNum = episodeNum == null ? "" : episodeNum;
            this.progressSec = Math.max(0, progressSec);
            this.durationSec = Math.max(0, durationSec);
            this.timestamp = timestamp;
        }

        float progressRatio() {
            if (durationSec <= 0) return progressSec > 0 ? 0.25f : 0.08f;
            float r = (float) progressSec / (float) durationSec;
            return Math.max(0.04f, Math.min(1f, r));
        }

        String displayEpLabel() {
            if (!episodeNum.isEmpty()) return "Eps " + episodeNum;
            String parsed = AnimeTheme.extractEpNumber(episodeTitle, "");
            return parsed.isEmpty() ? episodeTitle : "Eps " + parsed;
        }
    }

    private final SharedPreferences prefs;

    AnimeStore(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    String getDefaultQuality() {
        return prefs.getString(KEY_QUALITY, "720p");
    }

    void setDefaultQuality(String quality) {
        prefs.edit().putString(KEY_QUALITY, quality == null ? "720p" : quality).apply();
    }

    boolean isAutoNext() {
        return prefs.getBoolean(KEY_AUTO_NEXT, true);
    }

    void setAutoNext(boolean enabled) {
        prefs.edit().putBoolean(KEY_AUTO_NEXT, enabled).apply();
    }

    int getSkipIntroSec() {
        return prefs.getInt(KEY_SKIP_SEC, 85);
    }

    void setSkipIntroSec(int sec) {
        prefs.edit().putInt(KEY_SKIP_SEC, Math.max(15, Math.min(180, sec))).apply();
    }

    float getPlaybackSpeed() {
        return prefs.getFloat(KEY_SPEED, 1.0f);
    }

    void setPlaybackSpeed(float speed) {
        prefs.edit().putFloat(KEY_SPEED, speed <= 0f ? 1.0f : speed).apply();
    }

    String getEpisodeViewMode() {
        return prefs.getString(KEY_EP_VIEW, "grid");
    }

    void setEpisodeViewMode(String mode) {
        prefs.edit().putString(KEY_EP_VIEW, "list".equals(mode) ? "list" : "grid").apply();
    }

    String getHistoryViewMode() {
        return prefs.getString(KEY_HIST_VIEW, "single");
    }

    void setHistoryViewMode(String mode) {
        prefs.edit().putString(KEY_HIST_VIEW, "multi".equals(mode) ? "multi" : "single").apply();
    }

    List<HistoryEntry> getHistory() {
        List<HistoryEntry> out = new ArrayList<>();
        String raw = prefs.getString(KEY_HISTORY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String epTitle = o.optString("episodeTitle");
                String epNum = o.optString("episodeNum", AnimeTheme.extractEpNumber(epTitle, ""));
                out.add(new HistoryEntry(
                        o.optString("animeId"),
                        o.optString("animeTitle"),
                        o.optString("poster"),
                        o.optString("episodeId"),
                        epTitle,
                        epNum,
                        o.optInt("progressSec", 0),
                        o.optInt("durationSec", 0),
                        o.optLong("timestamp", 0L)
                ));
            }
        } catch (Exception ignored) {}
        return out;
    }

    /** Returns the most recently watched episode entry for a given anime (for "Lanjut Eps X"). */
    HistoryEntry getLatestHistoryForAnime(String animeId) {
        if (animeId == null || animeId.isEmpty()) return null;
        for (HistoryEntry h : getHistory()) {
            if (animeId.equals(h.animeId)) return h;
        }
        return null;
    }

    void addHistory(String animeId, String animeTitle, String poster, String episodeId, String episodeTitle) {
        addHistory(animeId, animeTitle, poster, episodeId, episodeTitle, AnimeTheme.extractEpNumber(episodeTitle, ""));
    }

    void addHistory(String animeId, String animeTitle, String poster,
                    String episodeId, String episodeTitle, String episodeNum) {
        if (animeId == null || animeId.isEmpty() || episodeId == null || episodeId.isEmpty()) return;
        try {
            EpisodeProgress existingProg = getEpisodeProgress(episodeId);
            int pSec = existingProg != null ? existingProg.progressSec : 0;
            int dSec = existingProg != null ? existingProg.durationSec : 0;
            long now = System.currentTimeMillis();

            JSONArray oldArr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray newArr = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("animeId", animeId);
            entry.put("animeTitle", animeTitle == null ? "" : animeTitle);
            entry.put("poster", poster == null ? "" : poster);
            entry.put("episodeId", episodeId);
            entry.put("episodeTitle", episodeTitle == null ? "" : episodeTitle);
            entry.put("episodeNum", episodeNum == null ? "" : episodeNum);
            entry.put("progressSec", pSec);
            entry.put("durationSec", dSec);
            entry.put("timestamp", now);
            newArr.put(entry);

            for (int i = 0; i < oldArr.length() && newArr.length() < 60; i++) {
                JSONObject o = oldArr.optJSONObject(i);
                if (o == null) continue;
                // Keep distinct episodes for Multi history mode, avoid duplicating exact episodeId
                if (episodeId.equals(o.optString("episodeId"))) continue;
                newArr.put(o);
            }
            prefs.edit().putString(KEY_HISTORY, newArr.toString()).apply();
            saveEpisodeProgress(episodeId, pSec, dSec, now);
        } catch (Exception ignored) {}
    }

    void updateEpisodeProgress(String animeId, String episodeId, int progressSec, int durationSec) {
        if (episodeId == null || episodeId.isEmpty()) return;
        long now = System.currentTimeMillis();
        saveEpisodeProgress(episodeId, progressSec, durationSec, now);
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            boolean changed = false;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                if (episodeId.equals(o.optString("episodeId"))) {
                    o.put("progressSec", Math.max(0, progressSec));
                    if (durationSec > 0) o.put("durationSec", durationSec);
                    o.put("timestamp", now);
                    changed = true;
                    break;
                }
            }
            if (changed) {
                prefs.edit().putString(KEY_HISTORY, arr.toString()).apply();
            }
        } catch (Exception ignored) {}
    }

    private void saveEpisodeProgress(String episodeId, int progressSec, int durationSec, long ts) {
        try {
            JSONObject map = new JSONObject(prefs.getString(KEY_WATCHED_MAP, "{}"));
            JSONObject item = map.optJSONObject(episodeId);
            if (item == null) item = new JSONObject();
            if (progressSec > 0 || !item.has("p")) item.put("p", Math.max(0, progressSec));
            if (durationSec > 0) item.put("d", durationSec);
            item.put("t", ts);
            map.put(episodeId, item);
            // Bound map size safely
            if (map.length() > 300) {
                Iterator<String> it = map.keys();
                int remove = map.length() - 250;
                List<String> toDel = new ArrayList<>();
                while (it.hasNext() && toDel.size() < remove) {
                    toDel.add(it.next());
                }
                for (String k : toDel) map.remove(k);
            }
            prefs.edit().putString(KEY_WATCHED_MAP, map.toString()).apply();
        } catch (Exception ignored) {}
    }

    EpisodeProgress getEpisodeProgress(String episodeId) {
        if (episodeId == null || episodeId.isEmpty()) return null;
        try {
            JSONObject map = new JSONObject(prefs.getString(KEY_WATCHED_MAP, "{}"));
            JSONObject o = map.optJSONObject(episodeId);
            if (o == null) return null;
            return new EpisodeProgress(o.optInt("p", 0), o.optInt("d", 0), o.optLong("t", 0L));
        } catch (Exception ignored) {
            return null;
        }
    }

    Map<String, EpisodeProgress> getAllEpisodeProgress() {
        Map<String, EpisodeProgress> out = new HashMap<>();
        try {
            JSONObject map = new JSONObject(prefs.getString(KEY_WATCHED_MAP, "{}"));
            Iterator<String> it = map.keys();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject o = map.optJSONObject(k);
                if (o == null) continue;
                out.put(k, new EpisodeProgress(o.optInt("p", 0), o.optInt("d", 0), o.optLong("t", 0L)));
            }
        } catch (Exception ignored) {}
        return out;
    }

    void removeHistoryByEpisode(String episodeId) {
        if (episodeId == null || episodeId.isEmpty()) return;
        try {
            JSONArray oldArr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray newArr = new JSONArray();
            for (int i = 0; i < oldArr.length(); i++) {
                JSONObject o = oldArr.optJSONObject(i);
                if (o == null) continue;
                if (!episodeId.equals(o.optString("episodeId"))) newArr.put(o);
            }
            prefs.edit().putString(KEY_HISTORY, newArr.toString()).apply();
        } catch (Exception ignored) {}
    }

    void clearHistory() {
        prefs.edit()
                .putString(KEY_HISTORY, "[]")
                .putString(KEY_WATCHED_MAP, "{}")
                .apply();
    }

    List<AnimeApi.AnimeItem> getFavorites() {
        List<AnimeApi.AnimeItem> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_FAVORITES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new AnimeApi.AnimeItem(
                        o.optString("animeId"),
                        o.optString("title"),
                        o.optString("poster"),
                        o.optString("episodes"),
                        o.optString("score"),
                        "",
                        "",
                        o.optString("status")
                ));
            }
        } catch (Exception ignored) {}
        return out;
    }

    boolean isFavorite(String animeId) {
        if (animeId == null || animeId.isEmpty()) return false;
        for (AnimeApi.AnimeItem it : getFavorites()) {
            if (animeId.equals(it.animeId)) return true;
        }
        return false;
    }

    boolean toggleFavorite(AnimeApi.AnimeItem item) {
        if (item == null || item.animeId.isEmpty()) return false;
        boolean added = true;
        try {
            JSONArray oldArr = new JSONArray(prefs.getString(KEY_FAVORITES, "[]"));
            JSONArray newArr = new JSONArray();
            boolean existed = false;
            for (int i = 0; i < oldArr.length(); i++) {
                JSONObject o = oldArr.optJSONObject(i);
                if (o == null) continue;
                if (item.animeId.equals(o.optString("animeId"))) {
                    existed = true;
                    continue;
                }
                newArr.put(o);
            }
            if (!existed) {
                JSONObject entry = new JSONObject();
                entry.put("animeId", item.animeId);
                entry.put("title", item.title);
                entry.put("poster", item.poster);
                entry.put("episodes", item.episodes);
                entry.put("score", item.score);
                entry.put("status", item.status);
                JSONArray prepended = new JSONArray();
                prepended.put(entry);
                for (int i = 0; i < newArr.length(); i++) prepended.put(newArr.optJSONObject(i));
                newArr = prepended;
                added = true;
            } else {
                added = false;
            }
            prefs.edit().putString(KEY_FAVORITES, newArr.toString()).apply();
        } catch (Exception ignored) {}
        return added;
    }

    static String formatDateGroup(long ts) {
        if (ts <= 0) return "RIWAYAT LAMA";
        SimpleDateFormat keyFmt = new SimpleDateFormat("yyyyMMdd", Locale.US);
        Date now = new Date();
        Date d = new Date(ts);
        if (keyFmt.format(now).equals(keyFmt.format(d))) return "HARI INI";
        Date yesterday = new Date(System.currentTimeMillis() - 86400000L);
        if (keyFmt.format(yesterday).equals(keyFmt.format(d))) return "KEMARIN";
        return new SimpleDateFormat("dd MMM yyyy", new Locale("id", "ID")).format(d).toUpperCase(Locale.US);
    }

    static String formatClock(long ts) {
        if (ts <= 0) return "";
        return new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ts));
    }
}
