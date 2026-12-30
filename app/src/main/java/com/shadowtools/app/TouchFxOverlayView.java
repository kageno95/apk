package com.shadowtools.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Native overlay that renders the crimson/green tap spark burst from index-fdci9v.html.
 */
public class TouchFxOverlayView extends View {
    private static final int[] SPARK_RED = {0xFFFF6277, 0xFFFFB0BC, 0xFFFFD166, 0xFFF0445B};
    private static final int[] SPARK_GREEN = {0xFF36C9A1, 0xFF8EF5D6, 0xFFFFFFFF};
    private static final long LIFE_MS = 460L;

    private static class Spark {
        float sx, sy, dx, dy, radius;
        int color;
        long bornMs;
    }

    private final List<Spark> sparks = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random rng = new Random();
    private final float density;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!sparks.isEmpty() && isAttachedToWindow()) {
                invalidate();
                postDelayed(this, 16L);
            }
        }
    };

    public TouchFxOverlayView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.FILL);
    }

    public void spawnSparks(float windowX, float windowY, boolean isGreen) {
        if (ShadowTheme.isReducedMotion(getContext())) return;

        int[] myLoc = new int[2];
        getLocationInWindow(myLoc);
        float cx = windowX - myLoc[0];
        float cy = windowY - myLoc[1];

        int[] palette = isGreen ? SPARK_GREEN : SPARK_RED;
        float baseAngle = rng.nextFloat() * (float) (Math.PI * 2);
        long now = SystemClock.uptimeMillis();
        int count = 6;
        for (int i = 0; i < count; i++) {
            Spark sp = new Spark();
            float ang = baseAngle + (float) (Math.PI * 2 * i / count) + (rng.nextFloat() - 0.5f) * 0.44f;
            float dist = (24f + rng.nextFloat() * 24f) * density;
            sp.sx = cx;
            sp.sy = cy;
            sp.dx = (float) Math.cos(ang) * dist;
            sp.dy = (float) Math.sin(ang) * dist;
            sp.radius = (1.8f + rng.nextFloat() * 1.1f) * density;
            sp.color = palette[i % palette.length];
            sp.bornMs = now;
            sparks.add(sp);
        }
        removeCallbacks(tick);
        post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (sparks.isEmpty()) return;

        long now = SystemClock.uptimeMillis();
        Iterator<Spark> it = sparks.iterator();
        while (it.hasNext()) {
            Spark sp = it.next();
            float p = (now - sp.bornMs) / (float) LIFE_MS;
            if (p >= 1f) {
                it.remove();
                continue;
            }
            float eased = 1f - (float) Math.pow(1f - p, 2.4);
            float x = sp.sx + sp.dx * eased;
            float y = sp.sy + sp.dy * eased;
            float r = sp.radius * (1f - 0.88f * eased);
            int alpha = Math.round((1f - p) * 255f);
            paint.setColor(Color.argb(alpha, Color.red(sp.color), Color.green(sp.color), Color.blue(sp.color)));
            canvas.drawCircle(x, y, r, paint);
        }
    }
}
