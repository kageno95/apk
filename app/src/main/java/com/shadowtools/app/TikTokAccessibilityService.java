package com.shadowtools.app;

import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lightweight AccessibilityService used by FloatingTikTokService to:
 * 1. Detect whether TikTok is currently in the foreground.
 * 2. Extract the currently viewed TikTok URL from the active window (or browser URL bar).
 * 3. Trigger TikTok's Share -> Copy Link flow when needed to capture the exact video link.
 */
public class TikTokAccessibilityService extends AccessibilityService {

    private static volatile TikTokAccessibilityService instance;
    private static volatile String lastForegroundPackage = "";
    private static volatile boolean lastBrowserShowsTikTok = false;

    private static final Set<String> TIKTOK_PACKAGES = new HashSet<>(Arrays.asList(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
            "com.ss.android.ugc.aweme"
    ));

    private static final Set<String> BROWSER_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.chrome",
            "com.brave.browser",
            "com.opera.browser",
            "com.opera.mini.native",
            "org.mozilla.firefox",
            "com.microsoft.emmx",
            "com.sec.android.app.sbrowser",
            "com.duckduckgo.mobile.android",
            "com.kiwibrowser.browser",
            "com.vivaldi.browser"
    ));

    private static final Pattern TIKTOK_URL_PATTERN = Pattern.compile(
            "https?://(?:www\\.|vm\\.|vt\\.|m\\.)?tiktok\\.com/[^\\s\"'<>]+",
            Pattern.CASE_INSENSITIVE
    );

    private final Handler handler = new Handler(Looper.getMainLooper());

    public interface LinkCallback {
        void onResult(String url);
    }

    public static TikTokAccessibilityService getInstance() {
        return instance;
    }

    public static boolean isServiceEnabled(Context ctx) {
        if (instance != null) return true;
        try {
            String enabled = Settings.Secure.getString(
                    ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null || enabled.isEmpty()) return false;
            String expected = ctx.getPackageName() + "/" + TikTokAccessibilityService.class.getName();
            String expectedShort = ctx.getPackageName() + "/.TikTokAccessibilityService";
            TextUtils.SimpleStringSplitter splitter = new TextUtils.SimpleStringSplitter(':');
            splitter.setString(enabled);
            while (splitter.hasNext()) {
                String comp = splitter.next();
                if (expected.equalsIgnoreCase(comp) || expectedShort.equalsIgnoreCase(comp)) {
                    return true;
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) return;
        String pkg = event.getPackageName().toString();
        if (pkg.isEmpty() || pkg.equals(getPackageName())) return;

        // Ignore transient system UI overlays / input methods so TikTok stays detected
        if ("com.android.systemui".equals(pkg) || pkg.contains("inputmethod") || pkg.contains("keyboard")) {
            return;
        }

        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            lastForegroundPackage = pkg;
            if (BROWSER_PACKAGES.contains(pkg)) {
                lastBrowserShowsTikTok = extractTikTokUrlFromNode(getRootInActiveWindow()) != null;
            } else {
                lastBrowserShowsTikTok = false;
            }
        } else if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
                && BROWSER_PACKAGES.contains(pkg)) {
            if (pkg.equals(lastForegroundPackage)) {
                lastBrowserShowsTikTok = extractTikTokUrlFromNode(getRootInActiveWindow()) != null;
            }
        }
    }

    @Override
    public void onInterrupt() {
        // No-op
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (instance == this) instance = null;
        super.onDestroy();
    }

    public boolean isTikTokCurrentlyActive() {
        if (TIKTOK_PACKAGES.contains(lastForegroundPackage)) return true;
        if (BROWSER_PACKAGES.contains(lastForegroundPackage)) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                boolean hasUrl = extractTikTokUrlFromNode(root) != null;
                lastBrowserShowsTikTok = hasUrl;
                return hasUrl;
            }
            return lastBrowserShowsTikTok;
        }
        // Fallback: inspect active root package directly
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && root.getPackageName() != null) {
            String pkg = root.getPackageName().toString();
            if (TIKTOK_PACKAGES.contains(pkg)) {
                lastForegroundPackage = pkg;
                return true;
            }
        }
        return false;
    }

    public String findTikTokUrlInActiveWindow() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return null;
            return extractTikTokUrlFromNode(root);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Attempts to copy the current TikTok video link via Share -> Copy Link buttons,
     * then reads the clipboard with window focus via ClipboardReaderActivity (required on Android 10+).
     * Always invokes callback on the main thread with either the extracted URL or null.
     */
    public void tryAutoCopyTikTokLink(LinkCallback callback) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) {
            callback.onResult(null);
            return;
        }

        // First see if URL is already visible in the window (e.g. browser address bar)
        String directUrl = extractTikTokUrlFromNode(root);
        if (directUrl != null) {
            callback.onResult(directUrl);
            return;
        }

        // Try clicking TikTok's Share button
        boolean shareClicked = clickMatchingNode(root, new String[]{
                "bagikan", "share", "share video", "bagikan video"
        });
        if (!shareClicked) {
            readClipboardWithFocusRetry(1, callback);
            return;
        }

        // Wait for share sheet to appear, then click "Copy link" / "Salin tautan"
        tryClickCopyLink(0, callback);
    }

    private void tryClickCopyLink(int attempt, LinkCallback callback) {
        long delayMs = attempt == 0 ? 600L : 450L;
        handler.postDelayed(() -> {
            AccessibilityNodeInfo sheetRoot = getRootInActiveWindow();
            boolean copiedClicked = false;
            if (sheetRoot != null) {
                copiedClicked = clickMatchingNode(sheetRoot, new String[]{
                        "salin tautan", "copy link", "salin link"
                });
            }
            if (copiedClicked) {
                // Give TikTok a moment to write the link to clipboard & show "Tautan disalin",
                // then read via ClipboardReaderActivity (has window focus for Android 10+).
                handler.postDelayed(() -> readClipboardWithFocusRetry(2, callback), 650L);
            } else if (attempt < 2) {
                tryClickCopyLink(attempt + 1, callback);
            } else {
                // Share sheet didn't match; still check clipboard with focus as last resort
                readClipboardWithFocusRetry(1, callback);
            }
        }, delayMs);
    }

    private void readClipboardWithFocusRetry(int attemptsLeft, LinkCallback callback) {
        // Fast path: direct read (works on Android < 10 or if already focused)
        String direct = extractTikTokUrl(readClipboardText());
        if (direct != null) {
            callback.onResult(direct);
            return;
        }

        // Reliable Android 10+ path: tiny transparent activity briefly acquires focus to read clipboard
        ClipboardReaderActivity.requestRead(this, clipText -> {
            String url = extractTikTokUrl(clipText);
            if (url != null) {
                callback.onResult(url);
            } else if (attemptsLeft > 1) {
                handler.postDelayed(() -> readClipboardWithFocusRetry(attemptsLeft - 1, callback), 700L);
            } else {
                callback.onResult(null);
            }
        });
    }

    private boolean clickMatchingNode(AccessibilityNodeInfo node, String[] keywords) {
        if (node == null) return false;
        CharSequence desc = node.getContentDescription();
        CharSequence txt = node.getText();
        String d = desc != null ? desc.toString().trim().toLowerCase(Locale.US) : "";
        String t = txt != null ? txt.toString().trim().toLowerCase(Locale.US) : "";

        for (String kw : keywords) {
            if (matchesKeyword(d, kw) || matchesKeyword(t, kw)) {
                AccessibilityNodeInfo target = node;
                for (int depth = 0; depth < 4 && target != null; depth++) {
                    if (target.isClickable()) {
                        if (target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                            return true;
                        }
                    }
                    target = target.getParent();
                }
            }
        }

        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null && clickMatchingNode(child, keywords)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesKeyword(String value, String kw) {
        if (value.isEmpty()) return false;
        return value.equals(kw) || value.startsWith(kw + " ") || value.contains(kw);
    }

    private String extractTikTokUrlFromNode(AccessibilityNodeInfo node) {
        if (node == null) return null;
        CharSequence text = node.getText();
        if (text != null) {
            String found = extractTikTokUrl(text.toString());
            if (found != null) return found;
        }
        CharSequence desc = node.getContentDescription();
        if (desc != null) {
            String found = extractTikTokUrl(desc.toString());
            if (found != null) return found;
        }
        int count = node.getChildCount();
        for (int i = 0; i < count; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child != null) {
                String found = extractTikTokUrlFromNode(child);
                if (found != null) return found;
            }
        }
        return null;
    }

    private String readClipboardText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null
                    && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                return cs != null ? cs.toString() : "";
            }
        } catch (Exception ignored) {
        }
        return "";
    }

    public static String extractTikTokUrl(String raw) {
        if (raw == null || raw.isEmpty()) return null;
        Matcher m = TIKTOK_URL_PATTERN.matcher(raw);
        if (m.find()) {
            return m.group(0).replaceAll("[),.;!?]+$", "");
        }
        return null;
    }
}
