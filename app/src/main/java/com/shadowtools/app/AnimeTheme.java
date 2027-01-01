package com.shadowtools.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

/**
 * Dedicated visual theme for Streaming Anime inspired by top Indonesian anime apps
 * (Wibuku / AnimeLovers V3): true AMOLED charcoal dark background, crisp sky-blue
 * primary accent, warm gold ratings/ranks, and rose episode badges.
 * Intentionally distinct from ShadowTools' red toolkit theme.
 */
final class AnimeTheme {
    // True dark charcoal / AMOLED palette
    static final int BG = Color.parseColor("#0D0E12");
    static final int SURFACE = Color.parseColor("#14161D");
    static final int SURFACE_2 = Color.parseColor("#1C1F29");
    static final int SURFACE_3 = Color.parseColor("#252936");
    static final int NAV_BG = Color.parseColor("#111319");
    static final int STROKE = Color.parseColor("#262A38");

    // Primary sky-blue accent (Wibuku / modern streaming feel)
    static final int ACCENT = Color.parseColor("#0EA5E9");
    static final int ACCENT_LIGHT = Color.parseColor("#38BDF8");
    static final int ACCENT_SOFT = Color.parseColor("#240EA5E9");
    static final int ACCENT_BORDER = Color.parseColor("#6638BDF8");

    static final int LIVE = Color.parseColor("#F43F5E");
    static final int LIVE_SOFT = Color.parseColor("#24F43F5E");
    static final int GOLD = Color.parseColor("#FBBF24");
    static final int GOLD_SOFT = Color.parseColor("#26FBBF24");
    static final int GREEN = Color.parseColor("#10B981");
    static final int GREEN_SOFT = Color.parseColor("#2410B981");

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

    static RippleDrawable ripple(int fill, int stroke, int strokeW, float radiusPx, int rippleColor) {
        GradientDrawable content = roundRect(fill, stroke, strokeW, radiusPx);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    static GradientDrawable heroScrim() {
        return new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{
                        Color.parseColor("#660D0E12"),
                        Color.parseColor("#1A0D0E12"),
                        Color.parseColor("#AA0D0E12"),
                        Color.parseColor("#EE0D0E12"),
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
                        Color.parseColor("#CC0D0E12")
                }
        );
    }

    private AnimeTheme() {}
}
