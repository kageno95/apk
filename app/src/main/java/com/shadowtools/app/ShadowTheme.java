package com.shadowtools.app;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.View;

/**
 * Exact design tokens and native drawable builders ported from index-fdci9v.html.
 */
public final class ShadowTheme {
    private ShadowTheme() {}

    // Core palette from :root in index-fdci9v.html
    public static final int BG = Color.parseColor("#0A0A0D");
    public static final int LOADER_BG = Color.parseColor("#08080C");
    public static final int TOPBAR_BG = Color.parseColor("#F40B0B0F");
    public static final int SIDEBAR_BG = Color.parseColor("#111117");
    public static final int PANEL = Color.parseColor("#13131A");
    public static final int PANEL_SUB = Color.parseColor("#E013131A");
    public static final int PANEL_ELEVATED = Color.parseColor("#191923");
    public static final int MENU_BTN_BG = Color.parseColor("#17171F");
    public static final int MENU_BTN_OPEN_BG = Color.parseColor("#2A141C");

    public static final int LINE = Color.parseColor("#2D2D38");
    public static final int LINE_SOFT = Color.parseColor("#1CFFFFFF");
    public static final int LINE_TOPBAR = Color.parseColor("#16FFFFFF");
    public static final int LINE_SIDEBAR = Color.parseColor("#20FFFFFF");
    public static final int ONLINE_BG = Color.parseColor("#07FFFFFF");
    public static final int ONLINE_BORDER = Color.parseColor("#18FFFFFF");
    public static final int ONLINE_HOVER_BORDER = Color.parseColor("#5536C9A1");

    public static final int TEXT = Color.parseColor("#F5F4F7");
    public static final int TEXT_SOFT = Color.parseColor("#C8C5CE");
    public static final int TEXT_NAV = Color.parseColor("#C2C0CA");
    public static final int TEXT_ONLINE = Color.parseColor("#BCBBC5");
    public static final int MUTED = Color.parseColor("#9B9AA7");
    public static final int SUB_BRAND = Color.parseColor("#84828F");
    public static final int SIDE_SUB = Color.parseColor("#777581");
    public static final int FOOTER_TEXT = Color.parseColor("#73717D");

    public static final int RED = Color.parseColor("#F0445B");
    public static final int RED2 = Color.parseColor("#FF6277");
    public static final int RED_SOFT = Color.parseColor("#29131A");
    public static final int RED_BORDER = Color.parseColor("#5B2533");
    public static final int RED_ICON = Color.parseColor("#FF6C82");
    public static final int MARK_BORDER = Color.parseColor("#7A2B3E");
    public static final int MARK_GRAD_START = Color.parseColor("#33121B");
    public static final int MARK_GRAD_END = Color.parseColor("#120E14");

    public static final int GREEN = Color.parseColor("#36C9A1");
    public static final int GREEN_SOFT = Color.parseColor("#1A36C9A1");
    public static final int GREEN_BORDER = Color.parseColor("#5536C9A1");
    public static final int GOLD = Color.parseColor("#FFD166");
    public static final int GOLD_SOFT = Color.parseColor("#1EFFD166");
    public static final int GOLD_BORDER = Color.parseColor("#66FFD166");
    public static final int CYAN = Color.parseColor("#4FD1E5");
    public static final int CYAN_SOFT = Color.parseColor("#1C4FD1E5");
    public static final int CYAN_BORDER = Color.parseColor("#664FD1E5");
    public static final int WARN = Color.parseColor("#FF9F43");
    public static final int WARN_SOFT = Color.parseColor("#22FF9F43");
    public static final int WARN_BORDER = Color.parseColor("#66FF9F43");
    public static final int ERR_SOFT = Color.parseColor("#24F0445B");
    public static final int ERR_BORDER = Color.parseColor("#66F0445B");
    public static final int SCRIM = Color.parseColor("#9E000000");

    public static final Typeface SANS = Typeface.create("sans-serif", Typeface.NORMAL);
    public static final Typeface SANS_MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    public static final Typeface SANS_BOLD = Typeface.create("sans-serif", Typeface.BOLD);

    public static int dp(Context ctx, float value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static boolean isReducedMotion(Context ctx) {
        try {
            float scale = Settings.Global.getFloat(
                    ctx.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
            );
            return scale <= 0.01f;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static int alphaColor(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }

    public static GradientDrawable roundRect(int fill, int stroke, int strokePx, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            d.setStroke(strokePx, stroke);
        }
        return d;
    }

    public static GradientDrawable pill(int fill, int stroke, int strokePx) {
        return roundRect(fill, stroke, strokePx, 9999f);
    }

    public static GradientDrawable circle(int fill, int stroke, int strokePx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        if (strokePx > 0) {
            d.setStroke(strokePx, stroke);
        }
        return d;
    }

    public static GradientDrawable markDrawable(Context ctx) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{MARK_GRAD_START, MARK_GRAD_END}
        );
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(dp(ctx, 13));
        d.setStroke(dp(ctx, 1), MARK_BORDER);
        return d;
    }

    public static Drawable rippleSurface(int fill, int stroke, int strokePx, float radiusPx, int rippleColor) {
        GradientDrawable content = roundRect(fill, stroke, strokePx, radiusPx);
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask);
    }

    public static Drawable accentButtonDrawable(Context ctx, int startColor, int endColor) {
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{startColor, endColor}
        );
        bg.setCornerRadius(dp(ctx, 11));
        GradientDrawable mask = roundRect(Color.WHITE, 0, 0, dp(ctx, 11));
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), bg, mask);
    }

    public static Drawable primaryButtonDrawable(Context ctx) {
        return accentButtonDrawable(ctx, RED, RED2);
    }

    public static Drawable tealButtonDrawable(Context ctx) {
        return accentButtonDrawable(ctx, 0xFF28A988, GREEN);
    }

    public static SpannableString accentTitle(String prefix, String accent, String suffix) {
        return accentTitle(prefix, accent, suffix, RED2);
    }

    public static SpannableString accentTitle(String prefix, String accent, String suffix, int color) {
        String p = prefix == null ? "" : prefix;
        String a = accent == null ? "" : accent;
        String s = suffix == null ? "" : suffix;
        SpannableString ss = new SpannableString(p + a + s);
        if (!a.isEmpty()) {
            ss.setSpan(
                    new ForegroundColorSpan(color),
                    p.length(),
                    p.length() + a.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            );
        }
        return ss;
    }

    public static void applyPressFeedback(View view, TouchFxOverlayView fx, boolean isGreen) {
        applyFx(view, fx, isGreen ? GREEN : RED2, 11f, null, null);
    }

    public static void applyFx(View view, TouchFxOverlayView fx, int accent, float cornerDp, View icon, View arrow) {
        final int arrowOrigColor = arrow instanceof ShadowIconView ? ((ShadowIconView) arrow).getIconColor() : 0;
        view.setOnHoverListener((v, event) -> {
            if (!v.isEnabled()) return false;
            boolean rm = isReducedMotion(v.getContext());
            float lift = dp(v.getContext(), 2);
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_HOVER_ENTER:
                    if (fx != null) fx.setHovered(v, accent, cornerDp);
                    if (!rm) {
                        v.animate().translationY(-lift).scaleX(1.022f).scaleY(1.022f).setDuration(150).start();
                        if (icon != null) icon.animate().rotation(-8f).scaleX(1.14f).scaleY(1.14f).setDuration(160).start();
                        if (arrow != null) arrow.animate().translationX(dp(v.getContext(), 3)).translationY(-dp(v.getContext(), 2)).setDuration(160).start();
                    }
                    break;
                case android.view.MotionEvent.ACTION_HOVER_EXIT:
                    if (fx != null) fx.clearHovered(v);
                    if (!rm) {
                        v.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
                        if (icon != null) icon.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(160).start();
                        if (arrow != null) arrow.animate().translationX(0f).translationY(0f).setDuration(160).start();
                    }
                    break;
            }
            return false;
        });

        view.setOnTouchListener((v, event) -> {
            if (!v.isEnabled()) return false;
            boolean rm = isReducedMotion(v.getContext());
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    if (!rm) {
                        v.animate().cancel();
                        v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(85).start();
                        if (icon != null) icon.animate().rotation(-10f).scaleX(1.16f).scaleY(1.16f).setDuration(110).start();
                    }
                    if (fx != null) fx.spawnRipple(v, event.getX(), event.getY(), accent, cornerDp);
                    break;
                case android.view.MotionEvent.ACTION_UP:
                    if (!rm) {
                        v.animate().cancel();
                        v.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120)
                                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(160).start()).start();
                        if (icon != null) {
                            icon.animate().rotation(-12f).scaleX(1.24f).scaleY(1.24f).setDuration(120)
                                    .withEndAction(() -> icon.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(200).start()).start();
                        }
                        if (arrow != null) {
                            if (arrow instanceof ShadowIconView) ((ShadowIconView) arrow).setIconColor(GOLD);
                            arrow.animate().translationX(dp(v.getContext(), 5)).translationY(-dp(v.getContext(), 3)).scaleX(1.18f).scaleY(1.18f).setDuration(130)
                                    .withEndAction(() -> {
                                        if (arrow instanceof ShadowIconView) ((ShadowIconView) arrow).setIconColor(arrowOrigColor);
                                        arrow.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(190).start();
                                    }).start();
                        }
                    }
                    if (fx != null) fx.spawnTapFx(v, event.getX(), event.getY(), accent, cornerDp);
                    break;
                case android.view.MotionEvent.ACTION_CANCEL:
                    if (!rm) {
                        v.animate().scaleX(1f).scaleY(1f).translationY(0f).setDuration(140).start();
                        if (icon != null) icon.animate().rotation(0f).scaleX(1f).scaleY(1f).setDuration(140).start();
                        if (arrow != null) arrow.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(140).start();
                    }
                    break;
            }
            return false;
        });
    }
}
