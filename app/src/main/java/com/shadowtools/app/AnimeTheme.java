package com.shadowtools.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.widget.TextView;

/**
 * Exact design tokens and motion helpers for the Wibuku-inspired dark streaming UI:
 * - Canvas: #0B0D12, Surface 1: #13161E, Surface 2: #1E222D
 * - Hairline borders: rgba(255,255,255,0.08) / header-nav dividers: rgba(255,255,255,0.06)
 * - Accent: #3B82F6 (blue), Amber: #F59E0B, Red: #EF4444, Green: #22C55E
 * - Material 3 Bottom Nav: #0E1016 bg, #42969EC8 active pill, #8E95A5 inactive icon
 */
final class AnimeTheme {
    // Core dark surfaces
    static final int BG = Color.parseColor("#0B0D12");
    static final int SURFACE = Color.parseColor("#13161E");
    static final int SURFACE_2 = Color.parseColor("#1E222D");
    static final int SURFACE_3 = Color.parseColor("#2A2F3D");
    static final int NAV_BG = Color.parseColor("#0E1016");
    static final int NAV_ACTIVE_PILL = Color.parseColor("#42969EC8");
    static final int NAV_INACTIVE = Color.parseColor("#8E95A5");

    // Hairline borders
    static final int BORDER = Color.parseColor("#14FFFFFF");     // rgba(255,255,255,0.08)
    static final int BORDER_SOFT = Color.parseColor("#0FFFFFFF"); // rgba(255,255,255,0.06)

    // Backwards-compatible aliases used by AnimePlayerActivity
    static final int STROKE = BORDER;
    static final int STROKE_SOFT = BORDER_SOFT;

    // Primary blue accent
    static final int ACCENT = Color.parseColor("#3B82F6");
    static final int ACCENT_DEEP = Color.parseColor("#2563EB");
    static final int ACCENT_LIGHT = Color.parseColor("#60A5FA");
    static final int ACCENT_CYAN = Color.parseColor("#38BDF8");
    static final int ACCENT_SOFT = Color.parseColor("#2E3B82F6");
    static final int ACCENT_PILL = Color.parseColor("#383B82F6");
    static final int ACCENT_BORDER = Color.parseColor("#663B82F6");

    // Semantic colors
    static final int PROGRESS = Color.parseColor("#EF4444");
    static final int LIVE = Color.parseColor("#EF4444");
    static final int LIVE_SOFT = Color.parseColor("#24EF4444");
    static final int GOLD = Color.parseColor("#F59E0B");
    static final int GOLD_SOFT = Color.parseColor("#26F59E0B");
    static final int GOLD_BORDER = Color.parseColor("#55F59E0B");
    static final int GREEN = Color.parseColor("#22C55E");
    static final int GREEN_SOFT = Color.parseColor("#2422C55E");

    // Text hierarchy
    static final int TEXT = Color.parseColor("#FFFFFF");
    static final int TEXT_SEC = Color.parseColor("#9CA3AF");
    static final int MUTED = Color.parseColor("#9CA3AF");
    static final int DIM = Color.parseColor("#6B7280");

    static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    static Interpolator easeOutExpo() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        }
        return new DecelerateInterpolator(1.8f);
    }

    static void applyTabularNums(TextView tv) {
        if (tv != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            tv.setFontFeatureSettings("tnum");
        }
    }

    static GradientDrawable roundRect(int fill, int stroke, int strokeW, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        if (strokeW > 0 && stroke != 0) {
            d.setStroke(strokeW, stroke);
        }
        d.setCornerRadius(radiusPx);
        return d;
    }

    static GradientDrawable pill(int fill, int stroke, int strokeW) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        if (strokeW > 0 && stroke != 0) {
            d.setStroke(strokeW, stroke);
        }
        d.setCornerRadius(999f);
        return d;
    }

    static GradientDrawable gradientRect(int start, int end, int stroke, int strokeW, float radiusPx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{start, end});
        d.setShape(GradientDrawable.RECTANGLE);
        if (strokeW > 0 && stroke != 0) {
            d.setStroke(strokeW, stroke);
        }
        d.setCornerRadius(radiusPx);
        return d;
    }

    static RippleDrawable ripple(int fill, int stroke, int strokeW, float radiusPx, int rippleColor) {
        GradientDrawable content = roundRect(fill, stroke, strokeW, radiusPx);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    static RippleDrawable ripplePill(int fill, int stroke, int strokeW, int rippleColor) {
        GradientDrawable content = pill(fill, stroke, strokeW);
        GradientDrawable mask = pill(Color.WHITE, 0, 0);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    /** Left-to-right strong dark scrim for Top Anime auto-slide banner. */
    static GradientDrawable bannerLeftScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{
                        Color.parseColor("#EB0B0D12"), // 92%
                        Color.parseColor("#AD0B0D12"), // 68%
                        Color.parseColor("#2E0B0D12")  // 18%
                }
        );
    }

    /** Subtle bottom gradient for banner and cards so white text always stays legible. */
    static GradientDrawable bannerBottomScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.TRANSPARENT,
                        Color.parseColor("#330B0D12"),
                        Color.parseColor("#CC0B0D12")
                }
        );
    }

    static GradientDrawable heroScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#440B0D12"),
                        Color.parseColor("#180B0D12"),
                        Color.parseColor("#880B0D12"),
                        Color.parseColor("#E60B0D12"),
                        BG
                }
        );
    }

    static GradientDrawable detailScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#770B0D12"),
                        Color.parseColor("#220B0D12"),
                        Color.parseColor("#AA0B0D12"),
                        Color.parseColor("#F20B0D12"),
                        BG
                }
        );
    }

    static GradientDrawable posterBottomScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.TRANSPARENT,
                        Color.parseColor("#00000000"),
                        Color.parseColor("#CC000000")
                }
        );
    }

    /** Subtle tactile press scale micro-interaction on cards and buttons. */
    static void applyPressScale(View v) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f)
                            .setDuration(85L).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(130L).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    static void animateEnter(View v, float slideXdp, float slideYdp, long durationMs) {
        if (v == null) return;
        v.animate().cancel();
        v.setAlpha(0f);
        v.setTranslationX(dp(v.getContext(), slideXdp));
        v.setTranslationY(dp(v.getContext(), slideYdp));
        v.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .setDuration(durationMs)
                .setInterpolator(easeOutExpo())
                .start();
    }

    static String formatTime(int totalSec) {
        if (totalSec <= 0) return "00:00";
        int h = totalSec / 3600;
        int m = (totalSec % 3600) / 60;
        int s = totalSec % 60;
        if (h > 0) {
            return String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s);
        }
        return String.format(java.util.Locale.US, "%02d:%02d", m, s);
    }

    static String extractEpNumber(String title, String fallback) {
        if (fallback != null && !fallback.trim().isEmpty()) return fallback.trim();
        if (title == null) return "";
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(?i)(?:episode|eps|ep)\\s*([0-9]+(?:\\.[0-9]+)?)")
                .matcher(title);
        if (m.find()) return m.group(1);
        return "";
    }

    private AnimeTheme() {}
}
