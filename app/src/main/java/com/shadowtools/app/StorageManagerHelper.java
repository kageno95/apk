package com.shadowtools.app;

import android.app.DownloadManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Locale;
import java.util.UUID;

/**
 * Unified background download & Storage Manager helper.
 *
 * All Shadow Tools downloads (from MainActivity or FloatingTikTokService) are
 * enqueued via Android DownloadManager into public storage/Download and recorded
 * in SharedPreferences so they appear in the Storage Manager with live status,
 * file size, open action, and 2-mode delete ("Hapus termasuk media" / "Hapus history saja").
 */
public final class StorageManagerHelper {

    public static final String PREFS_NAME = "shadow_tools_native_prefs";
    public static final String KEY_STORAGE_HISTORY = "storage_history_v1";
    private static final int MAX_ITEMS = 200;

    public static final class EnqueueResult {
        public final boolean ok;
        public final long downloadId;
        public final String fileName;
        public final String error;

        EnqueueResult(boolean ok, long downloadId, String fileName, String error) {
            this.ok = ok;
            this.downloadId = downloadId;
            this.fileName = fileName;
            this.error = error;
        }
    }

    public static final class DeleteResult {
        public final boolean historyRemoved;
        public final boolean mediaDeleted;

        DeleteResult(boolean historyRemoved, boolean mediaDeleted) {
            this.historyRemoved = historyRemoved;
            this.mediaDeleted = mediaDeleted;
        }
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static JSONArray loadItems(Context ctx) {
        try {
            return new JSONArray(prefs(ctx).getString(KEY_STORAGE_HISTORY, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void saveItems(Context ctx, JSONArray items) {
        prefs(ctx).edit().putString(KEY_STORAGE_HISTORY, items.toString()).apply();
    }

    public static String inferMediaType(String fileName, String mimeType) {
        String mime = mimeType == null ? "" : mimeType.toLowerCase(Locale.US);
        if (mime.startsWith("video/")) return "video";
        if (mime.startsWith("image/")) return "image";
        if (mime.startsWith("audio/")) return "audio";

        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".webm")
                || lower.endsWith(".mov") || lower.endsWith(".3gp") || lower.endsWith(".avi")) {
            return "video";
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".heic")) {
            return "image";
        }
        if (lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".wav")
                || lower.endsWith(".ogg") || lower.endsWith(".aac") || lower.endsWith(".flac")) {
            return "audio";
        }
        return "file";
    }

    public static EnqueueResult enqueueDownload(
            Context ctx,
            String rawUrl,
            String fallbackFilename,
            String mimeType,
            String platform,
            String title,
            String sourceUrl
    ) {
        ProxyTarget pt = ProxyTarget.resolve(rawUrl, fallbackFilename);
        if (!ProxyTarget.isAllowedHttpUrl(pt.url)) {
            return new EnqueueResult(false, -1L, null, "Tautan unduhan tidak valid.");
        }
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(pt.url));
            req.addRequestHeader("User-Agent", ShadowApi.DESKTOP_UA);
            if (pt.referer != null && !pt.referer.isEmpty()) {
                req.addRequestHeader("Referer", pt.referer);
            }
            String fileName = (pt.filename == null || pt.filename.isEmpty())
                    ? URLUtil.guessFileName(pt.url, null, mimeType)
                    : pt.filename;
            fileName = sanitizeFileName(fileName);

            if (mimeType == null || mimeType.isEmpty()) {
                String ext = MimeTypeMap.getFileExtensionFromUrl(fileName.toLowerCase(Locale.US));
                if (ext != null && !ext.isEmpty()) {
                    mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                }
            }
            if (mimeType != null && !mimeType.isEmpty() && !"application/octet-stream".equals(mimeType)) {
                req.setMimeType(mimeType);
            }
            req.setTitle(fileName);
            req.setDescription("Mengunduh via Shadow Tools...");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);

            DownloadManager dm = (DownloadManager) ctx.getApplicationContext()
                    .getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                return new EnqueueResult(false, -1L, null, "DownloadManager tidak tersedia.");
            }
            long id = dm.enqueue(req);
            File expectedFile = new File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    fileName
            );

            JSONObject entry = new JSONObject()
                    .put("id", UUID.randomUUID().toString())
                    .put("downloadId", id)
                    .put("fileName", fileName)
                    .put("title", (title != null && !title.trim().isEmpty()) ? title.trim() : fileName)
                    .put("platform", (platform != null && !platform.isEmpty()) ? platform : "media")
                    .put("mediaType", inferMediaType(fileName, mimeType))
                    .put("mimeType", mimeType != null ? mimeType : "")
                    .put("sourceUrl", sourceUrl != null ? sourceUrl : "")
                    .put("filePath", expectedFile.getAbsolutePath())
                    .put("mediaUri", "")
                    .put("sizeBytes", 0L)
                    .put("status", "downloading")
                    .put("createdAt", System.currentTimeMillis());

            prependItem(ctx, entry);
            return new EnqueueResult(true, id, fileName, null);
        } catch (Exception e) {
            return new EnqueueResult(false, -1L, null, e.getMessage());
        }
    }

    public static void recordSavedMedia(
            Context ctx,
            String fileName,
            String title,
            String platform,
            String mimeType,
            String filePath,
            String mediaUri,
            long sizeBytes
    ) {
        try {
            JSONObject entry = new JSONObject()
                    .put("id", UUID.randomUUID().toString())
                    .put("downloadId", -1L)
                    .put("fileName", fileName != null ? fileName : "ShadowTools_Media")
                    .put("title", (title != null && !title.trim().isEmpty()) ? title.trim() : fileName)
                    .put("platform", (platform != null && !platform.isEmpty()) ? platform : "enchanted")
                    .put("mediaType", inferMediaType(fileName, mimeType))
                    .put("mimeType", mimeType != null ? mimeType : "")
                    .put("sourceUrl", "")
                    .put("filePath", filePath != null ? filePath : "")
                    .put("mediaUri", mediaUri != null ? mediaUri : "")
                    .put("sizeBytes", Math.max(0L, sizeBytes))
                    .put("status", "completed")
                    .put("createdAt", System.currentTimeMillis());
            prependItem(ctx, entry);
        } catch (Exception ignored) {
        }
    }

    private static synchronized void prependItem(Context ctx, JSONObject item) {
        JSONArray old = loadItems(ctx);
        JSONArray next = new JSONArray();
        next.put(item);
        for (int i = 0; i < old.length() && next.length() < MAX_ITEMS; i++) {
            JSONObject existing = old.optJSONObject(i);
            if (existing != null) next.put(existing);
        }
        saveItems(ctx, next);
    }

    /**
     * Queries DownloadManager and File metadata to update status, file size, and URI
     * for all recorded items. Safe to call on a background thread or quick UI refresh.
     */
    public static synchronized JSONArray refreshItems(Context ctx) {
        JSONArray items = loadItems(ctx);
        DownloadManager dm = (DownloadManager) ctx.getApplicationContext()
                .getSystemService(Context.DOWNLOAD_SERVICE);
        boolean changed = false;

        for (int i = 0; i < items.length(); i++) {
            JSONObject it = items.optJSONObject(i);
            if (it == null) continue;
            try {
                long dlId = it.optLong("downloadId", -1L);
                String oldStatus = it.optString("status", "completed");
                long oldSize = it.optLong("sizeBytes", 0L);
                String oldUri = it.optString("mediaUri", "");
                String oldPath = it.optString("filePath", "");

                String newStatus = oldStatus;
                long newSize = oldSize;
                String newUri = oldUri;
                String newPath = oldPath;

                if (dm != null && dlId > 0L) {
                    DownloadManager.Query q = new DownloadManager.Query().setFilterById(dlId);
                    Cursor c = null;
                    try {
                        c = dm.query(q);
                        if (c != null && c.moveToFirst()) {
                            int statusIdx = c.getColumnIndex(DownloadManager.COLUMN_STATUS);
                            int totalIdx = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES);
                            int soFarIdx = c.getColumnIndex(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR);
                            int localUriIdx = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI);

                            int dmStatus = statusIdx >= 0 ? c.getInt(statusIdx) : -1;
                            if (dmStatus == DownloadManager.STATUS_SUCCESSFUL) {
                                newStatus = "completed";
                            } else if (dmStatus == DownloadManager.STATUS_FAILED) {
                                newStatus = "failed";
                            } else if (dmStatus == DownloadManager.STATUS_RUNNING
                                    || dmStatus == DownloadManager.STATUS_PENDING
                                    || dmStatus == DownloadManager.STATUS_PAUSED) {
                                newStatus = "downloading";
                            }

                            long totalBytes = totalIdx >= 0 ? c.getLong(totalIdx) : 0L;
                            long soFar = soFarIdx >= 0 ? c.getLong(soFarIdx) : 0L;
                            if (totalBytes > 0L) newSize = totalBytes;
                            else if (soFar > 0L) newSize = soFar;

                            if (localUriIdx >= 0) {
                                String localUriStr = c.getString(localUriIdx);
                                if (localUriStr != null && localUriStr.startsWith("file://")) {
                                    String p = Uri.parse(localUriStr).getPath();
                                    if (p != null && !p.isEmpty()) newPath = p;
                                }
                            }

                            if ("completed".equals(newStatus)) {
                                Uri contentUri = dm.getUriForDownloadedFile(dlId);
                                if (contentUri != null) newUri = contentUri.toString();
                            }
                        } else if ("completed".equals(oldStatus)) {
                            // Entry purged from DownloadManager; check actual file existence
                            if (!oldPath.isEmpty()) {
                                File f = new File(oldPath);
                                if (f.exists()) {
                                    newSize = f.length();
                                } else if (oldUri.isEmpty()) {
                                    newStatus = "missing";
                                }
                            }
                        }
                    } finally {
                        if (c != null) c.close();
                    }
                } else if (!oldPath.isEmpty() && oldSize <= 0L) {
                    File f = new File(oldPath);
                    if (f.exists()) newSize = f.length();
                }

                if (!newStatus.equals(oldStatus) || newSize != oldSize
                        || !newUri.equals(oldUri) || !newPath.equals(oldPath)) {
                    it.put("status", newStatus);
                    it.put("sizeBytes", Math.max(0L, newSize));
                    it.put("mediaUri", newUri);
                    it.put("filePath", newPath);
                    changed = true;
                }
            } catch (Exception ignored) {
            }
        }

        if (changed) saveItems(ctx, items);
        return items;
    }

    public static Uri resolveOpenUri(Context ctx, JSONObject item) {
        if (item == null) return null;
        String mediaUri = item.optString("mediaUri", "");
        if (!mediaUri.isEmpty()) {
            try {
                return Uri.parse(mediaUri);
            } catch (Exception ignored) {
            }
        }
        long dlId = item.optLong("downloadId", -1L);
        if (dlId > 0L) {
            try {
                DownloadManager dm = (DownloadManager) ctx.getApplicationContext()
                        .getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm != null) {
                    Uri u = dm.getUriForDownloadedFile(dlId);
                    if (u != null) return u;
                }
            } catch (Exception ignored) {
            }
        }
        String filePath = item.optString("filePath", "");
        if (!filePath.isEmpty()) {
            File f = new File(filePath);
            if (f.exists()) return Uri.fromFile(f);
        }
        return null;
    }

    /**
     * Deletes a single item from Storage Manager.
     *
     * @param deleteMedia true  -> "Hapus termasuk media" (removes actual file from device storage + history)
     *                    false -> "Hapus history saja" (removes only from Storage Manager history)
     */
    public static synchronized DeleteResult deleteItem(Context ctx, String itemId, boolean deleteMedia) {
        JSONArray old = loadItems(ctx);
        JSONArray next = new JSONArray();
        JSONObject target = null;

        for (int i = 0; i < old.length(); i++) {
            JSONObject it = old.optJSONObject(i);
            if (it == null) continue;
            if (itemId != null && itemId.equals(it.optString("id"))) {
                target = it;
            } else {
                next.put(it);
            }
        }

        if (target == null) {
            return new DeleteResult(false, false);
        }

        boolean mediaDeleted = false;
        if (deleteMedia) {
            mediaDeleted = deleteActualMedia(ctx, target);
        }

        saveItems(ctx, next);
        return new DeleteResult(true, mediaDeleted);
    }

    /**
     * Deletes all items from Storage Manager (optionally deleting actual media files too).
     */
    public static synchronized int deleteAll(Context ctx, boolean deleteMedia) {
        JSONArray old = loadItems(ctx);
        int deletedFiles = 0;
        if (deleteMedia) {
            for (int i = 0; i < old.length(); i++) {
                JSONObject it = old.optJSONObject(i);
                if (it != null && deleteActualMedia(ctx, it)) {
                    deletedFiles++;
                }
            }
        }
        saveItems(ctx, new JSONArray());
        return deletedFiles;
    }

    private static boolean deleteActualMedia(Context ctx, JSONObject item) {
        boolean deleted = false;
        long dlId = item.optLong("downloadId", -1L);
        String mediaUri = item.optString("mediaUri", "");
        String filePath = item.optString("filePath", "");
        String fileName = item.optString("fileName", "");
        ContentResolver cr = ctx.getApplicationContext().getContentResolver();

        // 1. Remove via DownloadManager (also deletes the downloaded file if still tracked)
        if (dlId > 0L) {
            try {
                DownloadManager dm = (DownloadManager) ctx.getApplicationContext()
                        .getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm != null && dm.remove(dlId) > 0) {
                    deleted = true;
                }
            } catch (Exception ignored) {
            }
        }

        // 2. Remove via stored content URI (e.g. MediaStore URI for Enchanted HD or Downloads)
        if (!mediaUri.isEmpty()) {
            try {
                int rows = cr.delete(Uri.parse(mediaUri), null, null);
                if (rows > 0) deleted = true;
            } catch (Exception ignored) {
            }
        }

        // 3. Remove via direct File path if still present
        if (!filePath.isEmpty()) {
            try {
                File f = new File(filePath);
                if (f.exists() && f.delete()) {
                    deleted = true;
                }
            } catch (Exception ignored) {
            }
        }

        // 4. Fallback: query MediaStore.Downloads (API 29+) by DISPLAY_NAME
        if (!deleted && !fileName.isEmpty() && android.os.Build.VERSION.SDK_INT >= 29) {
            try {
                String sel = MediaStore.Downloads.DISPLAY_NAME + "=?";
                int rows = cr.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI, sel, new String[]{fileName});
                if (rows > 0) deleted = true;
            } catch (Exception ignored) {
            }
        }

        // 5. Fallback: remove from MediaStore.Images by DISPLAY_NAME (for Enchanted HD)
        if (!deleted && !fileName.isEmpty()) {
            try {
                String sel = MediaStore.Images.Media.DISPLAY_NAME + "=?";
                int rows = cr.delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, sel, new String[]{fileName});
                if (rows > 0) deleted = true;
            } catch (Exception ignored) {
            }
        }

        return deleted;
    }

    public static String formatSize(long bytes) {
        if (bytes <= 0L) return "-";
        if (bytes < 1024L) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb);
        double gb = mb / 1024.0;
        return String.format(Locale.US, "%.2f GB", gb);
    }

    private static String sanitizeFileName(String name) {
        String clean = name == null ? "shadowtools_media" : name.trim();
        clean = clean.replaceAll("[\\\\/:*?\"<>|]", "_");
        if (clean.isEmpty()) clean = "shadowtools_media";
        return clean;
    }

    private StorageManagerHelper() {}
}
