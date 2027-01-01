package com.shadowtools.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Local SharedPreferences store for the Anime Streaming experience:
 * - Automatic Guest profile (no login required)
 * - Default streaming quality preference
 * - Local watch history (resume last episode)
 * - Local favorites / watchlist
 */
final class AnimeStore {
    private static final String PREFS = "shadow_anime_prefs_v1";
    private static final String KEY_GUEST_ID = "guest_id";
    private static final String KEY_QUALITY = "default_quality";
    private static final String KEY_HISTORY = "watch_history";
    private static final String KEY_FAVORITES = "favorites";

    static final String[] QUALITY_OPTIONS = {"Auto", "1080p", "720p", "480p", "360p"};

    // Replace with real admin handle if desired
    static final String ADMIN_TELEGRAM_URL = "https://t.me/shadowtools_admin";
    static final String ADMIN_CONTACT_LABEL = "@shadowtools_admin";

    static final class HistoryEntry {
        final String animeId;
        final String animeTitle;
        final String poster;
        final String episodeId;
        final String episodeTitle;
        final long timestamp;

        HistoryEntry(String animeId, String animeTitle, String poster,
                     String episodeId, String episodeTitle, long timestamp) {
            this.animeId = animeId;
            this.animeTitle = animeTitle;
            this.poster = poster;
            this.episodeId = episodeId;
            this.episodeTitle = episodeTitle;
            this.timestamp = timestamp;
        }
    }

    private final SharedPreferences prefs;

    AnimeStore(Context ctx) {
        this.prefs = ctx.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        ensureGuestId();
    }

    private String ensureGuestId() {
        String id = prefs.getString(KEY_GUEST_ID, null);
        if (id == null || id.isEmpty()) {
            int code = 1000 + new Random().nextInt(9000);
            id = "GUEST-" + code;
            prefs.edit().putString(KEY_GUEST_ID, id).apply();
        }
        return id;
    }

    String getGuestName() {
        return "Guest";
    }

    String getGuestId() {
        return ensureGuestId();
    }

    String getDefaultQuality() {
        return prefs.getString(KEY_QUALITY, "720p");
    }

    void setDefaultQuality(String quality) {
        prefs.edit().putString(KEY_QUALITY, quality == null ? "720p" : quality).apply();
    }

    List<HistoryEntry> getHistory() {
        List<HistoryEntry> out = new ArrayList<>();
        String raw = prefs.getString(KEY_HISTORY, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                out.add(new HistoryEntry(
                        o.optString("animeId"),
                        o.optString("animeTitle"),
                        o.optString("poster"),
                        o.optString("episodeId"),
                        o.optString("episodeTitle"),
                        o.optLong("timestamp", 0L)
                ));
            }
        } catch (Exception ignored) {}
        return out;
    }

    void addHistory(String animeId, String animeTitle, String poster, String episodeId, String episodeTitle) {
        if (animeId == null || animeId.isEmpty() || episodeId == null || episodeId.isEmpty()) return;
        try {
            JSONArray oldArr = new JSONArray(prefs.getString(KEY_HISTORY, "[]"));
            JSONArray newArr = new JSONArray();
            JSONObject entry = new JSONObject();
            entry.put("animeId", animeId);
            entry.put("animeTitle", animeTitle == null ? "" : animeTitle);
            entry.put("poster", poster == null ? "" : poster);
            entry.put("episodeId", episodeId);
            entry.put("episodeTitle", episodeTitle == null ? "" : episodeTitle);
            entry.put("timestamp", System.currentTimeMillis());
            newArr.put(entry);

            for (int i = 0; i < oldArr.length() && newArr.length() < 40; i++) {
                JSONObject o = oldArr.optJSONObject(i);
                if (o == null) continue;
                if (animeId.equals(o.optString("animeId"))) continue;
                newArr.put(o);
            }
            prefs.edit().putString(KEY_HISTORY, newArr.toString()).apply();
        } catch (Exception ignored) {}
    }

    void clearHistory() {
        prefs.edit().putString(KEY_HISTORY, "[]").apply();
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
}
