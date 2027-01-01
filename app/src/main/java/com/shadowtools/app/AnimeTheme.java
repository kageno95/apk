package com.shadowtools.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Dedicated visual theme and motion helpers for ShadowNime:
 * deep charcoal AMOLED surfaces, crisp sky/cobalt blue primary accent,
 * warm amber ratings/schedule notices, and crimson watch-progress bars.
 */
final class AnimeTheme {
    // Deep AMOLED charcoal palette
    static final int BG = Color.parseColor("#0B0D13");
    static final int SURFACE = Color.parseColor("#12151F");
    static final int SURFACE_2 = Color.parseColor("#191D2A");
    static final int SURFACE_3 = Color.parseColor("#23283A");
    static final int NAV_BG = Color.parseColor("#EE121520");
    static final int STROKE = Color.parseColor("#252A3C");
    static final int STROKE_SOFT = Color.parseColor("#1E2333");

    // Primary ShadowNime blue accent
    static final int ACCENT = Color.parseColor("#3B82F6");
    static final int ACCENT_DEEP = Color.parseColor("#2563EB");
    static final int ACCENT_LIGHT = Color.parseColor("#60A5FA");
    static final int ACCENT_CYAN = Color.parseColor("#38BDF8");
    static final int ACCENT_SOFT = Color.parseColor("#263B82F6");
    static final int ACCENT_PILL = Color.parseColor("#333B82F6");
    static final int ACCENT_BORDER = Color.parseColor("#6660A5FA");

    // Semantic colors
    static final int PROGRESS = Color.parseColor("#EF4444");
    static final int LIVE = Color.parseColor("#F43F5E");
    static final int LIVE_SOFT = Color.parseColor("#24F43F5E");
    static final int GOLD = Color.parseColor("#FBBF24");
    static final int GOLD_SOFT = Color.parseColor("#24FBBF24");
    static final int GOLD_BORDER = Color.parseColor("#55F59E0B");
    static final int GREEN = Color.parseColor("#10B981");
    static final int GREEN_SOFT = Color.parseColor("#2410B981");

    // Text hierarchy
    static final int TEXT = Color.parseColor("#F8FAFC");
    static final int TEXT_SEC = Color.parseColor("#CBD5E1");
    static final int MUTED = Color.parseColor("#94A3B8");
    static final int DIM = Color.parseColor("#64748B");

    static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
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

    static GradientDrawable heroScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#440B0D13"),
                        Color.parseColor("#180B0D13"),
                        Color.parseColor("#880B0D13"),
                        Color.parseColor("#E60B0D13"),
                        BG
                }
        );
    }

    static GradientDrawable detailScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#770B0D13"),
                        Color.parseColor("#220B0D13"),
                        Color.parseColor("#AA0B0D13"),
                        Color.parseColor("#F20B0D13"),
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
                        Color.parseColor("#D90B0D13")
                }
        );
    }

    /** Subtle tactile press scale micro-interaction on cards and buttons. */
    static void applyPressScale(View v) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.965f).scaleY(0.965f)
                            .setDuration(90L).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(140L).setInterpolator(new DecelerateInterpolator()).start();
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
                .setInterpolator(new DecelerateInterpolator(1.6f))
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
