package com.shadowtools.app;

import android.app.Activity;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * Tiny invisible 1x1 helper activity used solely to read the clipboard with window focus
 * on Android 10+ (API 29+), where background services and AccessibilityServices are blocked
 * from calling ClipboardManager.getPrimaryClip() directly.
 *
 * Uses its own taskAffinity and does NOT affect MainActivity or stop FloatingTikTokService.
 */
public class ClipboardReaderActivity extends Activity {

    public interface ClipboardCallback {
        void onClipboardRead(String text);
    }

    private static volatile ClipboardCallback pendingCallback;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private boolean delivered = false;
    private final Runnable fallbackRead = this::readAndFinish;

    public static void requestRead(Context ctx, ClipboardCallback callback) {
        pendingCallback = callback;
        try {
            Intent intent = new Intent(ctx, ClipboardReaderActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_NO_ANIMATION
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            ctx.startActivity(intent);
        } catch (Exception e) {
            ClipboardCallback cb = pendingCallback;
            pendingCallback = null;
            if (cb != null) {
                MAIN.post(() -> cb.onClipboardRead(null));
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.width = 1;
            lp.height = 1;
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.alpha = 0f;
            lp.dimAmount = 0f;
            w.setAttributes(lp);
        }
        setContentView(new View(this));
        // Fallback in case onWindowFocusChanged(true) is delayed on some OEM ROMs
        MAIN.postDelayed(fallbackRead, 450L);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !delivered) {
            MAIN.removeCallbacks(fallbackRead);
            // Tiny delay so system focus settles before querying ClipboardManager
            MAIN.postDelayed(this::readAndFinish, 60L);
        }
    }

    private void readAndFinish() {
        if (delivered) return;
        delivered = true;
        MAIN.removeCallbacks(fallbackRead);

        String text = null;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null) text = cs.toString();
            }
        } catch (Exception ignored) {
        }

        final String result = text;
        final ClipboardCallback cb = pendingCallback;
        pendingCallback = null;

        finish();
        overridePendingTransition(0, 0);

        if (cb != null) {
            MAIN.post(() -> cb.onClipboardRead(result));
        }
    }

    @Override
    protected void onDestroy() {
        MAIN.removeCallbacks(fallbackRead);
        if (!delivered) {
            delivered = true;
            final ClipboardCallback cb = pendingCallback;
            pendingCallback = null;
            if (cb != null) {
                MAIN.post(() -> cb.onClipboardRead(null));
            }
        }
        super.onDestroy();
    }
}
