package com.shadowtools.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

/**
 * Dedicated visual theme for the Streaming Anime experience — intentionally
 * distinct from the ShadowTools red toolkit theme so entering Anime feels
 * like opening a standalone modern streaming app.
 */
final class AnimeTheme {
    // Deep obsidian navy palette
    static final int BG = Color.parseColor("#0A0D14");
    static final int SURFACE = Color.parseColor("#121722");
    static final int SURFACE_2 = Color.parseColor("#192030");
    static final int SURFACE_3 = Color.parseColor("#222B40");
    static final int NAV_BG = Color.parseColor("#0F131D");
    static final int STROKE = Color.parseColor("#252F45");

    // Primary indigo/violet accent + live coral
    static final int ACCENT = Color.parseColor("#6366F1");
    static final int ACCENT_LIGHT = Color.parseColor("#A5B4FC");
    static final int ACCENT_SOFT = Color.parseColor("#266366F1");
    static final int ACCENT_BORDER = Color.parseColor("#66818CF8");

    static final int LIVE = Color.parseColor("#F43F5E");
    static final int LIVE_SOFT = Color.parseColor("#26F43F5E");
    static final int GOLD = Color.parseColor("#FBBF24");
    static final int GREEN = Color.parseColor("#34D399");
    static final int GREEN_SOFT = Color.parseColor("#2434D399");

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
                        Color.parseColor("#330A0D14"),
                        Color.parseColor("#880A0D14"),
                        Color.parseColor("#EE0A0D14"),
                        BG
                }
        );
    }

    private AnimeTheme() {}
}
