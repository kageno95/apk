package com.shadowtools.app;

import android.net.Uri;
import android.os.Build;
import android.net.InetAddresses;

import java.net.InetAddress;
import java.util.Locale;

/**
 * Resolves ShadowApi proxy URLs directly into target URL, optional Referer, and filename
 * for native DownloadManager, MediaPlayer, VideoView, and Bitmap loaders (no WebView needed).
 */
public final class ProxyTarget {
    public final String url;
    public final String referer;
    public final String filename;

    private ProxyTarget(String url, String referer, String filename) {
        this.url = url;
        this.referer = referer;
        this.filename = filename;
    }

    public static ProxyTarget resolve(String rawUrl, String fallbackFilename) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) {
            return new ProxyTarget("", null, fallbackFilename);
        }
        String url = rawUrl.trim();
        String referer = null;
        String name = fallbackFilename;

        if (url.contains("/api/proxy?")) {
            try {
                Uri parsed = Uri.parse(url);
                String q = parsed.getEncodedQuery();
                String target = ShadowApi.getQueryParam(q, "url");
                if (!target.isEmpty()) {
                    url = target;
                }
                String ref = ShadowApi.getQueryParam(q, "referer");
                if (!ref.isEmpty()) {
                    referer = ref;
                }
                String nm = ShadowApi.getQueryParam(q, "name");
                if (!nm.isEmpty()) {
                    name = nm;
                }
            } catch (Exception ignored) {
            }
        }
        return new ProxyTarget(url, referer, name);
    }

    public static boolean isAllowedHttpUrl(String targetUrl) {
        if (targetUrl == null) return false;
        String lower = targetUrl.trim().toLowerCase(Locale.US);
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) {
            return false;
        }
        try {
            String host = Uri.parse(targetUrl).getHost();
            if (host == null || host.isEmpty()) return false;
            String h = host.toLowerCase(Locale.US);
            if (h.equals("localhost") || h.endsWith(".local")) return false;
            boolean isIp = Build.VERSION.SDK_INT >= 29
                    ? InetAddresses.isNumericAddress(host)
                    : (host.matches("^[0-9.]+$") || host.contains(":"));
            if (isIp) {
                InetAddress addr = InetAddress.getByName(host);
                return !(addr.isLoopbackAddress()
                        || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress()
                        || addr.isAnyLocalAddress());
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
