package com.shadowtools.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Renders tap ripples, sheen sweeps, expanding border glow rings, hover rims,
 * and radial spark bursts ported from index.html.
 */
public class TouchFxOverlayView extends View {
    private static final int[] SPARK_RED = {0xFFFF6277, 0xFFFFB0BC, 0xFFFFD166, 0xFFF0445B};
    private static final int[] SPARK_GREEN = {0xFF36C9A1, 0xFF8EF5D6, 0xFFFFFFFF};
    private static final int[] SPARK_GOLD = {0xFFFFD166, 0xFFFFE599, 0xFFFF9F43, 0xFFFFFFFF};
    private static final int[] SPARK_CYAN = {0xFF4FD1E5, 0xFFA5ECF7, 0xFFFFFFFF};

    private static class Spark {
        float sx, sy, dx, dy, radius;
        int color;
        long bornMs;
    }

    private static class Ripple {
        RectF bounds;
        float cx, cy, maxR, corner;
        int accent;
        long bornMs;
    }

    private static class Sweep {
        RectF bounds;
        float corner;
        long bornMs;
    }

    private static class GlowRing {
        RectF bounds;
        float corner;
        int accent;
        long bornMs;
    }

    private final List<Spark> sparks = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final List<Sweep> sweeps = new ArrayList<>();
    private final List<GlowRing> glows = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clipPath = new Path();
    private final RectF tempRect = new RectF();
    private final Random rng = new Random();
    private final float density;

    private View hoveredView;
    private int hoverAccent = ShadowTheme.RED2;
    private float hoverCornerDp = 11f;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (hasActiveEffects() && isAttachedToWindow()) {
                invalidate();
                postDelayed(this, 16L);
            } else {
                invalidate();
            }
        }
    };

    public TouchFxOverlayView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private boolean hasActiveEffects() {
        return !sparks.isEmpty() || !ripples.isEmpty() || !sweeps.isEmpty() || !glows.isEmpty();
    }

    private void schedule() {
        removeCallbacks(tick);
        post(tick);
    }

    private RectF viewBounds(View target) {
        int[] myLoc = new int[2];
        int[] tLoc = new int[2];
        getLocationInWindow(myLoc);
        target.getLocationInWindow(tLoc);
        float l = tLoc[0] - myLoc[0];
        float t = tLoc[1] - myLoc[1];
        return new RectF(l, t, l + target.getWidth(), t + target.getHeight());
    }

    public void setHovered(View target, int accent, float cornerDp) {
        if (target == hoveredView && target != null) return;
        hoveredView = target;
        hoverAccent = accent;
        hoverCornerDp = cornerDp;
        invalidate();
    }

    public void clearHovered(View target) {
        if (hoveredView == target) {
            hoveredView = null;
            invalidate();
        }
    }

    public void spawnRipple(View target, float localX, float localY, int accent, float cornerDp) {
        if (target == null || ShadowTheme.isReducedMotion(getContext())) return;
        RectF b = viewBounds(target);
        Ripple r = new Ripple();
        r.bounds = b;
        r.cx = b.left + localX;
        r.cy = b.top + localY;
        r.maxR = (float) Math.hypot(b.width(), b.height()) * 1.12f;
        r.corner = cornerDp * density;
        r.accent = accent;
        r.bornMs = SystemClock.uptimeMillis();
        ripples.add(r);
        schedule();
    }

    public void spawnTapFx(View target, float localX, float localY, int accent, float cornerDp) {
        if (target == null || ShadowTheme.isReducedMotion(getContext())) return;
        RectF b = viewBounds(target);
        long now = SystemClock.uptimeMillis();

        Sweep sw = new Sweep();
        sw.bounds = new RectF(b);
        sw.corner = cornerDp * density;
        sw.bornMs = now;
        sweeps.add(sw);

        GlowRing gr = new GlowRing();
        gr.bounds = new RectF(b);
        gr.corner = cornerDp * density;
        gr.accent = accent;
        gr.bornMs = now;
        glows.add(gr);

        spawnSparksRaw(b.left + localX, b.top + localY, paletteFor(accent), now);
        schedule();
    }

    public void spawnSparks(float windowX, float windowY, boolean isGreen) {
        if (ShadowTheme.isReducedMotion(getContext())) return;
        int[] myLoc = new int[2];
        getLocationInWindow(myLoc);
        spawnSparksRaw(windowX - myLoc[0], windowY - myLoc[1],
                isGreen ? SPARK_GREEN : SPARK_RED, SystemClock.uptimeMillis());
        schedule();
    }

    private void spawnSparksRaw(float cx, float cy, int[] palette, long now) {
        float base = rng.nextFloat() * (float) (Math.PI * 2);
        for (int i = 0; i < 6; i++) {
            Spark sp = new Spark();
            float ang = base + (float) (Math.PI * 2 * i / 6) + (rng.nextFloat() - 0.5f) * 0.44f;
            float dist = (24f + rng.nextFloat() * 24f) * density;
            sp.sx = cx;
            sp.sy = cy;
            sp.dx = (float) Math.cos(ang) * dist;
            sp.dy = (float) Math.sin(ang) * dist;
            sp.radius = (1.9f + rng.nextFloat() * 1.1f) * density;
            sp.color = palette[i % palette.length];
            sp.bornMs = now;
            sparks.add(sp);
        }
    }

    private static int[] paletteFor(int accent) {
        if (accent == ShadowTheme.GREEN) return SPARK_GREEN;
        if (accent == ShadowTheme.GOLD) return SPARK_GOLD;
        if (accent == ShadowTheme.CYAN) return SPARK_CYAN;
        return SPARK_RED;
    }

    private static int withAlpha(int color, int alpha) {
        return Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color));
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        hoveredView = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long now = SystemClock.uptimeMillis();

        // Hover rim glow
        if (hoveredView != null && hoveredView.isAttachedToWindow() && hoveredView.getVisibility() == VISIBLE) {
            RectF b = viewBounds(hoveredView);
            float rad = hoverCornerDp * density;
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * density);
            paint.setColor(withAlpha(hoverAccent, 185));
            canvas.drawRoundRect(b, rad, rad, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(withAlpha(hoverAccent, 18));
            canvas.drawRoundRect(b, rad, rad, paint);
        }

        // Expanding border glow rings
        Iterator<GlowRing> git = glows.iterator();
        while (git.hasNext()) {
            GlowRing g = git.next();
            float p = (now - g.bornMs) / 480f;
            if (p >= 1f) { git.remove(); continue; }
            float eased = 1f - (float) Math.pow(1f - p, 2.2);
            float expand = eased * 10f * density;
            tempRect.set(g.bounds.left - expand, g.bounds.top - expand, g.bounds.right + expand, g.bounds.bottom + expand);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth((2.2f - 1.2f * eased) * density);
            paint.setColor(withAlpha(g.accent, Math.round((1f - p) * 165f)));
            canvas.drawRoundRect(tempRect, g.corner + expand * 0.6f, g.corner + expand * 0.6f, paint);
        }

        // Clipped radial ripples
        paint.setStyle(Paint.Style.FILL);
        Iterator<Ripple> rit = ripples.iterator();
        while (rit.hasNext()) {
            Ripple r = rit.next();
            float p = (now - r.bornMs) / 500f;
            if (p >= 1f) { rit.remove(); continue; }
            float eased = 1f - (float) Math.pow(1f - p, 2.4);
            float rad = Math.max(2f, r.maxR * eased);
            int a = Math.round((1f - p) * 120f);
            clipPath.reset();
            clipPath.addRoundRect(r.bounds, r.corner, r.corner, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);
            paint.setShader(new RadialGradient(r.cx, r.cy, rad,
                    new int[]{withAlpha(Color.WHITE, Math.round(a * 0.75f)), withAlpha(r.accent, a), withAlpha(r.accent, 0)},
                    new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(r.cx, r.cy, rad, paint);
            canvas.restore();
        }

        // Clipped diagonal white sheen sweeps
        Iterator<Sweep> sit = sweeps.iterator();
        while (sit.hasNext()) {
            Sweep s = sit.next();
            float p = (now - s.bornMs) / 420f;
            if (p >= 1f) { sit.remove(); continue; }
            float eased = 1f - (float) Math.pow(1f - p, 2.0);
            float w = s.bounds.width();
            float band = Math.max(36f * density, w * 0.42f);
            float x = s.bounds.left - band + (w + band * 2.2f) * eased;
            clipPath.reset();
            clipPath.addRoundRect(s.bounds, s.corner, s.corner, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clipPath);
            canvas.rotate(22f, s.bounds.centerX(), s.bounds.centerY());
            paint.setShader(new LinearGradient(x, 0, x + band, 0,
                    new int[]{0x00FFFFFF, withAlpha(Color.WHITE, Math.round((1f - p * 0.6f) * 86f)), 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(x, s.bounds.top - s.bounds.height(), x + band, s.bounds.bottom + s.bounds.height(), paint);
            canvas.restore();
        }

        // Radial spark burst
        paint.setShader(null);
        Iterator<Spark> it = sparks.iterator();
        while (it.hasNext()) {
            Spark sp = it.next();
            float p = (now - sp.bornMs) / 460f;
            if (p >= 1f) { it.remove(); continue; }
            float eased = 1f - (float) Math.pow(1f - p, 2.4);
            float x = sp.sx + sp.dx * eased;
            float y = sp.sy + sp.dy * eased;
            float r = sp.radius * (1f - 0.86f * eased);
            paint.setColor(withAlpha(sp.color, Math.round((1f - p) * 255f)));
            canvas.drawCircle(x, y, r, paint);
        }
    }
}
