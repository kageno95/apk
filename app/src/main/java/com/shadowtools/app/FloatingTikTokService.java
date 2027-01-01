package com.shadowtools.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Foreground overlay service providing the floating TikTok quick-download icon.
 *
 * Behavior:
 *  - Drag to reposition anywhere on screen.
 *  - 1x tap: grab currently watched TikTok URL and download in background to Downloads.
 *            If not on TikTok, shows a brief bottom-up popup: "Khusus buka tiktok".
 *  - 2x tap: stop and dismiss the floating icon.
 *  - Reopening Shadow Tools automatically calls stopIfRunning(context).
 */
public class FloatingTikTokService extends Service {

    private static final String CHANNEL_ID = "shadowtools_floating_tiktok";
    private static final int NOTIFICATION_ID = 7001;
    private static final long DOUBLE_TAP_WINDOW_MS = 320L;
    private static final int DRAG_THRESHOLD_PX = 14;

    private static volatile boolean isRunning = false;

    private WindowManager windowManager;
    private View floatingView;
    private WindowManager.LayoutParams floatingParams;
    private View popupOverlayView;
    private TextView popupTextView;
    private ShadowIconView iconView;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExecutorService executor;
    private boolean isDownloading = false;

    private long lastTapTime = 0L;
    private Runnable pendingSingleTap = null;
    private Runnable hidePopupRunnable = null;

    public static boolean isRunning() {
        return isRunning;
    }

    public static void start(Context ctx) {
        Intent intent = new Intent(ctx, FloatingTikTokService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            ctx.startForegroundService(intent);
        } else {
            ctx.startService(intent);
        }
    }

    public static void stopIfRunning(Context ctx) {
        if (!isRunning) return;
        try {
            ctx.stopService(new Intent(ctx, FloatingTikTokService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        isRunning = true;
        executor = Executors.newSingleThreadExecutor();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);

        startAsForeground();

        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        createFloatingIcon();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!Settings.canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (floatingView == null) {
            createFloatingIcon();
        }
        return START_NOT_STICKY;
    }

    private void startAsForeground() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID,
                    "Shadow Tools Floating Icon",
                    NotificationManager.IMPORTANCE_LOW
            );
            ch.setDescription("Ikon mengambang untuk unduh cepat TikTok");
            nm.createNotificationChannel(ch);
        }

        Intent openAppIntent = new Intent(this, MainActivity.class);
        openAppIntent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int piFlags = Build.VERSION.SDK_INT >= 23
                ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getActivity(this, 0, openAppIntent, piFlags);

        Notification.Builder nb = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        nb.setContentTitle("Shadow Tools aktif")
                .setContentText("Ketuk 1x: unduh TikTok · 2x: tutup ikon mengambang")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentIntent(pi)
                .setOngoing(true);

        Notification notification = nb.build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    private int overlayType() {
        return Build.VERSION.SDK_INT >= 26
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
    }

    private void createFloatingIcon() {
        if (windowManager == null) return;
        DisplayMetrics dm = getResources().getDisplayMetrics();
        int size = dp(58);

        FrameLayout bubble = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFFED2F52, 0xFF9F1239}
        );
        bg.setShape(GradientDrawable.OVAL);
        bg.setStroke(dp(2), 0x88FFFFFF);
        bubble.setBackground(bg);
        bubble.setElevation(dp(8));

        iconView = new ShadowIconView(this, "float", Color.WHITE);
        FrameLayout.LayoutParams icLp = new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER);
        bubble.addView(iconView, icLp);

        floatingParams = new WindowManager.LayoutParams(
                size,
                size,
                overlayType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
        );
        floatingParams.gravity = Gravity.TOP | Gravity.START;
        floatingParams.x = dm.widthPixels - size - dp(16);
        floatingParams.y = Math.round(dm.heightPixels * 0.62f);

        bubble.setOnTouchListener(new View.OnTouchListener() {
            private int startX, startY;
            private float touchX, touchY;
            private boolean dragging;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = floatingParams.x;
                        startY = floatingParams.y;
                        touchX = event.getRawX();
                        touchY = event.getRawY();
                        dragging = false;
                        v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start();
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = event.getRawX() - touchX;
                        float dy = event.getRawY() - touchY;
                        if (Math.abs(dx) > DRAG_THRESHOLD_PX || Math.abs(dy) > DRAG_THRESHOLD_PX) {
                            dragging = true;
                        }
                        if (dragging && floatingView != null) {
                            floatingParams.x = Math.max(0, Math.min(dm.widthPixels - size, startX + Math.round(dx)));
                            floatingParams.y = Math.max(dp(24), Math.min(dm.heightPixels - size - dp(24), startY + Math.round(dy)));
                            try {
                                windowManager.updateViewLayout(floatingView, floatingParams);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                        if (!dragging) {
                            handleBubbleTap();
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                        return true;
                }
                return false;
            }
        });

        floatingView = bubble;
        try {
            windowManager.addView(floatingView, floatingParams);
        } catch (Exception e) {
            floatingView = null;
            stopSelf();
        }
    }

    private void handleBubbleTap() {
        long now = System.currentTimeMillis();
        if (now - lastTapTime <= DOUBLE_TAP_WINDOW_MS) {
            // Double tap -> end floating icon mode
            if (pendingSingleTap != null) {
                handler.removeCallbacks(pendingSingleTap);
                pendingSingleTap = null;
            }
            lastTapTime = 0L;
            stopSelf();
            return;
        }
        lastTapTime = now;
        pendingSingleTap = () -> {
            pendingSingleTap = null;
            onSingleTap();
        };
        handler.postDelayed(pendingSingleTap, DOUBLE_TAP_WINDOW_MS);
    }

    private void onSingleTap() {
        if (isDownloading) {
            showBottomPopup("Sedang mengunduh...", false);
            return;
        }

        TikTokAccessibilityService acc = TikTokAccessibilityService.getInstance();
        if (acc != null) {
            if (!acc.isTikTokCurrentlyActive()) {
                showBottomPopup("Khusus buka tiktok", true);
                return;
            }

            // 1. Try reading URL directly from active window (e.g. browser viewing tiktok.com)
            String directUrl = acc.findTikTokUrlInActiveWindow();
            if (directUrl != null) {
                fetchAndDownloadTikTok(directUrl);
                return;
            }

            // 2. Try TikTok Share -> Copy Link via Accessibility (with focus clipboard read + retry)
            showBottomPopup("Mengambil link TikTok...", false);
            acc.tryAutoCopyTikTokLink(url -> {
                if (url != null && !url.isEmpty()) {
                    fetchAndDownloadTikTok(url);
                } else {
                    showBottomPopup("Gagal ambil link, salin link TikTok dulu", true);
                }
            });
            return;
        }

        // Fallback when Accessibility Service is not enabled: read clipboard (with focus for Android 10+)
        String clipUrl = readTikTokUrlFromClipboard();
        if (clipUrl != null) {
            fetchAndDownloadTikTok(clipUrl);
            return;
        }
        ClipboardReaderActivity.requestRead(this, text -> {
            String focusUrl = TikTokAccessibilityService.extractTikTokUrl(text);
            if (focusUrl != null) {
                fetchAndDownloadTikTok(focusUrl);
            } else {
                showBottomPopup("Khusus buka tiktok", true);
            }
        });
    }

    private String readTikTokUrlFromClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                return TikTokAccessibilityService.extractTikTokUrl(cs != null ? cs.toString() : null);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void fetchAndDownloadTikTok(String url) {
        if (isDownloading) return;
        isDownloading = true;
        if (iconView != null) {
            iconView.setIconColor(0xFFFFE066);
        }
        showBottomPopup("Memproses video TikTok...", false);

        executor.execute(() -> {
            try {
                JSONObject reqBody = new JSONObject()
                        .put("platform", "tiktok")
                        .put("input", url)
                        .put("format", "mp4")
                        .put("mode", "auto")
                        .put("limit", 1);
                ShadowApi.ApiResponse apiRes = ShadowApi.handleRequest("POST", "/api/download", reqBody.toString());
                JSONObject json = new JSONObject(apiRes.body != null ? apiRes.body : "{}");
                if (apiRes.status >= 400 || !json.optBoolean("ok", false)) {
                    throw new Exception(json.optString("error", "Gagal mengekstrak media TikTok."));
                }
                JSONObject data = json.optJSONObject("data");
                if (data == null) {
                    throw new Exception("Data media TikTok kosong.");
                }
                String title = data.optString("title", "TikTok Video");
                String kind = data.optString("kind", "single");
                JSONArray media = data.optJSONArray("media");

                if (media == null || media.length() == 0) {
                    throw new Exception("Media TikTok tidak ditemukan.");
                }

                // Save link to general history as well
                pushGeneralHistory("tiktok", title, url, kind);

                int enqueued = 0;
                String lastFileName = null;
                if ("gallery".equals(kind)) {
                    for (int i = 0; i < media.length(); i++) {
                        JSONObject item = media.optJSONObject(i);
                        if (item == null) continue;
                        String dlUrl = item.optString("proxyUrl", item.optString("url"));
                        String fn = item.optString("filename", "tiktok_slide_" + (i + 1) + ".jpg");
                        StorageManagerHelper.EnqueueResult res = StorageManagerHelper.enqueueDownload(
                                getApplicationContext(), dlUrl, fn, null, "tiktok",
                                title + " (" + (i + 1) + ")", url
                        );
                        if (res.ok) {
                            enqueued++;
                            lastFileName = res.fileName;
                        }
                    }
                } else {
                    JSONObject chosen = pickBestTikTokVideo(media);
                    String dlUrl = chosen.optString("proxyUrl", chosen.optString("url"));
                    String fn = chosen.optString("filename", "tiktok_video.mp4");
                    StorageManagerHelper.EnqueueResult res = StorageManagerHelper.enqueueDownload(
                            getApplicationContext(), dlUrl, fn, null, "tiktok", title, url
                    );
                    if (res.ok) {
                        enqueued++;
                        lastFileName = res.fileName;
                    } else {
                        throw new Exception(res.error != null ? res.error : "Gagal mengunduh.");
                    }
                }

                final int finalCount = enqueued;
                final String finalName = lastFileName;
                handler.post(() -> {
                    isDownloading = false;
                    if (iconView != null) iconView.setIconColor(Color.WHITE);
                    if (finalCount > 1) {
                        showBottomPopup("Mengunduh " + finalCount + " media ke Downloads", false);
                    } else if (finalCount == 1) {
                        showBottomPopup("Mengunduh ke Downloads: " + (finalName != null ? finalName : "TikTok"), false);
                    } else {
                        showBottomPopup("Gagal memulai unduhan", true);
                    }
                });
            } catch (Exception e) {
                final String msg = e.getMessage() != null ? e.getMessage() : "Gagal mengunduh TikTok";
                handler.post(() -> {
                    isDownloading = false;
                    if (iconView != null) iconView.setIconColor(Color.WHITE);
                    showBottomPopup(msg, true);
                });
            }
        });
    }

    private JSONObject pickBestTikTokVideo(JSONArray media) {
        JSONObject first = media.optJSONObject(0);
        for (int i = 0; i < media.length(); i++) {
            JSONObject it = media.optJSONObject(i);
            if (it == null) continue;
            String label = it.optString("label", "").toLowerCase();
            if (label.contains("hd") && label.contains("no watermark")) return it;
        }
        for (int i = 0; i < media.length(); i++) {
            JSONObject it = media.optJSONObject(i);
            if (it == null) continue;
            String label = it.optString("label", "").toLowerCase();
            if (label.contains("no watermark")) return it;
        }
        return first != null ? first : new JSONObject();
    }

    private void pushGeneralHistory(String platform, String title, String url, String kind) {
        try {
            SharedPreferences prefs = getApplicationContext()
                    .getSharedPreferences(StorageManagerHelper.PREFS_NAME, Context.MODE_PRIVATE);
            JSONArray old = new JSONArray(prefs.getString("history_v1", "[]"));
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
            prefs.edit().putString("history_v1", next.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /**
     * Shows a brief overlay popup sliding up from the bottom of the screen.
     */
    private void showBottomPopup(String message, boolean isError) {
        handler.post(() -> {
            if (windowManager == null) return;
            if (hidePopupRunnable != null) {
                handler.removeCallbacks(hidePopupRunnable);
                hidePopupRunnable = null;
            }
            removePopupOverlay();

            FrameLayout wrapper = new FrameLayout(this);
            wrapper.setPadding(dp(20), 0, dp(20), dp(42));

            TextView pill = new TextView(this);
            pill.setText(message);
            pill.setTextColor(Color.WHITE);
            pill.setTextSize(13.5f);
            pill.setTypeface(ShadowTheme.SANS_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setPadding(dp(18), dp(12), dp(18), dp(12));
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(99));
            bg.setColor(isError ? 0xEE2B1018 : 0xEE141820);
            bg.setStroke(dp(1), isError ? 0xAAFF4D6A : 0x66FFFFFF);
            pill.setBackground(bg);
            pill.setElevation(dp(8));

            FrameLayout.LayoutParams pLp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM
            );
            wrapper.addView(pill, pLp);

            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType(),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;

            popupOverlayView = wrapper;
            popupTextView = pill;

            pill.setAlpha(0f);
            pill.setTranslationY(dp(90));
            try {
                windowManager.addView(popupOverlayView, lp);
                pill.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(240L)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();
            } catch (Exception e) {
                popupOverlayView = null;
                popupTextView = null;
                return;
            }

            hidePopupRunnable = () -> {
                if (popupTextView != null) {
                    final View viewToRemove = popupOverlayView;
                    popupTextView.animate()
                            .alpha(0f)
                            .translationY(dp(70))
                            .setDuration(220L)
                            .withEndAction(() -> {
                                if (popupOverlayView == viewToRemove) {
                                    removePopupOverlay();
                                }
                            })
                            .start();
                } else {
                    removePopupOverlay();
                }
            };
            handler.postDelayed(hidePopupRunnable, 1900L);
        });
    }

    private void removePopupOverlay() {
        if (popupOverlayView != null && windowManager != null) {
            try {
                windowManager.removeView(popupOverlayView);
            } catch (Exception ignored) {
            }
        }
        popupOverlayView = null;
        popupTextView = null;
    }

    @Override
    public void onDestroy() {
        isRunning = false;
        if (pendingSingleTap != null) handler.removeCallbacks(pendingSingleTap);
        if (hidePopupRunnable != null) handler.removeCallbacks(hidePopupRunnable);
        handler.removeCallbacksAndMessages(null);
        removePopupOverlay();
        if (floatingView != null && windowManager != null) {
            try {
                windowManager.removeView(floatingView);
            } catch (Exception ignored) {
            }
            floatingView = null;
        }
        if (executor != null) executor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }
}
