package com.shadowtools.app;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * Native fullscreen preview dialog for images, videos, and audio (replaces HTML lightbox/players).
 */
public final class MediaPreviewDialog {
    private MediaPreviewDialog() {}

    public interface DownloadAction {
        void onDownload();
    }

    public static void showImage(Activity activity, ExecutorService executor, String rawUrl, String filename, String title, DownloadAction onDownload) {
        ProxyTarget pt = ProxyTarget.resolve(rawUrl, filename);
        if (!ProxyTarget.isAllowedHttpUrl(pt.url)) return;

        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0xF008080C));
        }

        FrameLayout root = new FrameLayout(activity);
        root.setPadding(dp(activity, 16), dp(activity, 16), dp(activity, 16), dp(activity, 20));

        ProgressBar spinner = new ProgressBar(activity);
        FrameLayout.LayoutParams spLp = new FrameLayout.LayoutParams(dp(activity, 40), dp(activity, 40), Gravity.CENTER);
        root.addView(spinner, spLp);

        ImageView imageView = new ImageView(activity);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setContentDescription(title != null && !title.isEmpty() ? title : "Pratinjau gambar");
        root.addView(imageView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        Button closeBtn = makeCloseButton(activity, dialog);
        FrameLayout.LayoutParams closeLp = new FrameLayout.LayoutParams(dp(activity, 48), dp(activity, 48), Gravity.TOP | Gravity.END);
        root.addView(closeBtn, closeLp);

        if (onDownload != null) {
            Button dlBtn = new Button(activity);
            dlBtn.setText("Unduh Gambar");
            dlBtn.setAllCaps(false);
            dlBtn.setTextColor(Color.WHITE);
            dlBtn.setTextSize(14f);
            dlBtn.setTypeface(ShadowTheme.SANS_BOLD);
            dlBtn.setBackground(ShadowTheme.primaryButtonDrawable(activity));
            dlBtn.setPadding(dp(activity, 22), dp(activity, 12), dp(activity, 22), dp(activity, 12));
            dlBtn.setMinimumHeight(dp(activity, 48));
            dlBtn.setOnClickListener(v -> onDownload.onDownload());
            FrameLayout.LayoutParams dlLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
            root.addView(dlBtn, dlLp);
        }

        dialog.setContentView(root);
        dialog.show();

        executor.execute(() -> {
            Bitmap bmp = loadBitmap(pt.url, pt.referer);
            activity.runOnUiThread(() -> {
                spinner.setVisibility(android.view.View.GONE);
                if (bmp != null) {
                    imageView.setImageBitmap(bmp);
                }
            });
        });
    }

    public static void showVideo(Activity activity, String rawUrl, String filename, String title, DownloadAction onDownload) {
        ProxyTarget pt = ProxyTarget.resolve(rawUrl, filename);
        if (!ProxyTarget.isAllowedHttpUrl(pt.url)) return;

        Dialog dialog = new Dialog(activity, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0xFF08080C));
        }

        FrameLayout root = new FrameLayout(activity);
        VideoView videoView = new VideoView(activity);
        FrameLayout.LayoutParams vvLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        root.addView(videoView, vvLp);

        ProgressBar spinner = new ProgressBar(activity);
        root.addView(spinner, new FrameLayout.LayoutParams(dp(activity, 40), dp(activity, 40), Gravity.CENTER));

        MediaController mc = new MediaController(activity);
        mc.setAnchorView(videoView);
        videoView.setMediaController(mc);

        Map<String, String> headers = new HashMap<>();
        headers.put("User-Agent", ShadowApi.DESKTOP_UA);
        if (pt.referer != null && !pt.referer.isEmpty()) {
            headers.put("Referer", pt.referer);
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                videoView.setVideoURI(Uri.parse(pt.url), headers);
            } else {
                videoView.setVideoURI(Uri.parse(pt.url));
            }
        } catch (Exception ignored) {
            videoView.setVideoURI(Uri.parse(pt.url));
        }

        videoView.setOnPreparedListener(mp -> {
            spinner.setVisibility(android.view.View.GONE);
            videoView.start();
        });
        videoView.setOnErrorListener((mp, what, extra) -> {
            spinner.setVisibility(android.view.View.GONE);
            return false;
        });

        LinearLayout topBar = new LinearLayout(activity);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(activity, 14), dp(activity, 12), dp(activity, 14), dp(activity, 12));
        topBar.setBackgroundColor(0xBB0A0A0D);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title != null ? title : "Pratinjau Video");
        tvTitle.setTextColor(ShadowTheme.TEXT);
        tvTitle.setTextSize(14f);
        tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
        tvTitle.setMaxLines(1);
        tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(tvTitle, tLp);

        if (onDownload != null) {
            Button dlBtn = new Button(activity);
            dlBtn.setText("Unduh");
            dlBtn.setAllCaps(false);
            dlBtn.setTextColor(Color.WHITE);
            dlBtn.setTextSize(13f);
            dlBtn.setTypeface(ShadowTheme.SANS_BOLD);
            dlBtn.setBackground(ShadowTheme.primaryButtonDrawable(activity));
            dlBtn.setMinimumHeight(dp(activity, 40));
            dlBtn.setPadding(dp(activity, 14), dp(activity, 6), dp(activity, 14), dp(activity, 6));
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.setMarginEnd(dp(activity, 8));
            dlBtn.setOnClickListener(v -> onDownload.onDownload());
            topBar.addView(dlBtn, dLp);
        }

        Button closeBtn = makeCloseButton(activity, dialog);
        topBar.addView(closeBtn, new LinearLayout.LayoutParams(dp(activity, 48), dp(activity, 48)));
        root.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        dialog.setOnDismissListener(d -> {
            try {
                videoView.stopPlayback();
            } catch (Exception ignored) {
            }
        });
        dialog.setContentView(root);
        dialog.show();
    }

    public static void showAudio(Activity activity, String rawUrl, String filename, String title, DownloadAction onDownload) {
        ProxyTarget pt = ProxyTarget.resolve(rawUrl, filename);
        if (!ProxyTarget.isAllowedHttpUrl(pt.url)) return;

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(activity, 20), dp(activity, 20), dp(activity, 20), dp(activity, 20));
        card.setBackground(ShadowTheme.roundRect(ShadowTheme.PANEL, ShadowTheme.LINE, dp(activity, 1), dp(activity, 16)));
        card.setMinimumWidth(dp(activity, 300));

        TextView label = new TextView(activity);
        label.setText("PEMUTAR AUDIO");
        label.setTextColor(ShadowTheme.RED2);
        label.setTextSize(10f);
        label.setLetterSpacing(0.14f);
        label.setTypeface(ShadowTheme.SANS_BOLD);
        card.addView(label);

        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title != null ? title : "Audio Preview");
        tvTitle.setTextColor(ShadowTheme.TEXT);
        tvTitle.setTextSize(16f);
        tvTitle.setTypeface(ShadowTheme.SANS_BOLD);
        tvTitle.setMaxLines(2);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(activity, 6);
        titleLp.bottomMargin = dp(activity, 14);
        card.addView(tvTitle, titleLp);

        TextView status = new TextView(activity);
        status.setText("Menghubungkan stream audio...");
        status.setTextColor(ShadowTheme.MUTED);
        status.setTextSize(12.5f);
        card.addView(status);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(activity, 16);

        Button btnToggle = new Button(activity);
        btnToggle.setText("Putar / Jeda");
        btnToggle.setAllCaps(false);
        btnToggle.setTextColor(ShadowTheme.TEXT);
        btnToggle.setTextSize(13f);
        btnToggle.setEnabled(false);
        btnToggle.setMinimumHeight(dp(activity, 48));
        btnToggle.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(activity, 1), dp(activity, 11), 0x33FF6277));
        LinearLayout.LayoutParams togLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        togLp.setMarginEnd(dp(activity, 8));
        row.addView(btnToggle, togLp);

        if (onDownload != null) {
            Button btnDl = new Button(activity);
            btnDl.setText("Unduh");
            btnDl.setAllCaps(false);
            btnDl.setTextColor(Color.WHITE);
            btnDl.setTextSize(13f);
            btnDl.setTypeface(ShadowTheme.SANS_BOLD);
            btnDl.setMinimumHeight(dp(activity, 48));
            btnDl.setBackground(ShadowTheme.primaryButtonDrawable(activity));
            btnDl.setOnClickListener(v -> onDownload.onDownload());
            LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dLp.setMarginEnd(dp(activity, 8));
            row.addView(btnDl, dLp);
        }

        Button btnClose = new Button(activity);
        btnClose.setText("Tutup");
        btnClose.setAllCaps(false);
        btnClose.setTextColor(ShadowTheme.TEXT_SOFT);
        btnClose.setTextSize(13f);
        btnClose.setMinimumHeight(dp(activity, 48));
        btnClose.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.PANEL_ELEVATED, ShadowTheme.LINE, dp(activity, 1), dp(activity, 11), 0x22FFFFFF));
        btnClose.setOnClickListener(v -> dialog.dismiss());
        row.addView(btnClose);
        card.addView(row, rowLp);

        MediaPlayer player = new MediaPlayer();
        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build());
            Map<String, String> headers = new HashMap<>();
            headers.put("User-Agent", ShadowApi.DESKTOP_UA);
            if (pt.referer != null && !pt.referer.isEmpty()) {
                headers.put("Referer", pt.referer);
            }
            player.setDataSource(activity, Uri.parse(pt.url), headers);
            player.setOnPreparedListener(mp -> {
                status.setText("Sedang memutar...");
                btnToggle.setEnabled(true);
                mp.start();
            });
            player.setOnCompletionListener(mp -> status.setText("Selesai diputar"));
            player.setOnErrorListener((mp, what, extra) -> {
                status.setText("Gagal memutar audio. Gunakan tombol Unduh.");
                return true;
            });
            player.prepareAsync();
        } catch (Exception e) {
            status.setText("Gagal memuat audio: " + e.getMessage());
        }

        btnToggle.setOnClickListener(v -> {
            try {
                if (player.isPlaying()) {
                    player.pause();
                    status.setText("Dijeda");
                } else {
                    player.start();
                    status.setText("Sedang memutar...");
                }
            } catch (Exception ignored) {
            }
        });

        dialog.setOnDismissListener(d -> {
            try {
                if (player.isPlaying()) player.stop();
                player.release();
            } catch (Exception ignored) {
            }
        });

        dialog.setContentView(card);
        dialog.show();
    }

    public static Bitmap loadBitmap(String urlStr, String referer) {
        if (!ProxyTarget.isAllowedHttpUrl(urlStr)) return null;
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(15000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", ShadowApi.DESKTOP_UA);
            if (referer != null && !referer.isEmpty()) {
                conn.setRequestProperty("Referer", referer);
            }
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                try (InputStream is = conn.getInputStream()) {
                    return BitmapFactory.decodeStream(is);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private static Button makeCloseButton(Activity activity, Dialog dialog) {
        Button b = new Button(activity);
        b.setText("×");
        b.setTextSize(22f);
        b.setTextColor(ShadowTheme.TEXT);
        b.setContentDescription("Tutup pratinjau");
        b.setPadding(0, 0, 0, 0);
        b.setBackground(ShadowTheme.rippleSurface(
                ShadowTheme.MENU_BTN_BG, ShadowTheme.LINE_SOFT, dp(activity, 1), dp(activity, 13), 0x44FF6277));
        b.setOnClickListener(v -> dialog.dismiss());
        return b;
    }

    private static int dp(Activity a, float v) {
        return ShadowTheme.dp(a, v);
    }
}
