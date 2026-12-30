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

/**
 * Native Canvas loading screen matching BOTH modes in index-fdci9v.html:
 * - MODE_INIT: Comet icon inside glowing circle + 3 expanding white ripple rings
 * - MODE_NAV: 5 crimson-to-gold equalizer bars + shuttle progress line
 */
public class LoaderOverlayView extends View {
    public static final int MODE_INIT = 0;
    public static final int MODE_NAV = 1;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rectF = new RectF();
    private final float density;

    private int mode = MODE_INIT;
    private boolean active = false;
    private long startMs = 0L;
    private boolean reducedMotion = false;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (active && isAttachedToWindow()) {
                invalidate();
                postDelayed(this, 16L);
            }
        }
    };

    public LoaderOverlayView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        reducedMotion = ShadowTheme.isReducedMotion(context);
        setContentDescription("Memuat");
        setClickable(true);
        setFocusable(true);
        setVisibility(GONE);
    }

    public void show(int mode, long durationMs, Runnable onDone) {
        this.mode = mode;
        this.reducedMotion = ShadowTheme.isReducedMotion(getContext());
        this.active = true;
        this.startMs = SystemClock.uptimeMillis();
        animate().cancel();
        setAlpha(1f);
        setVisibility(VISIBLE);
        bringToFront();
        removeCallbacks(tick);
        if (!reducedMotion) {
            post(tick);
        } else {
            invalidate();
        }

        long actualMs = reducedMotion ? Math.min(durationMs, 260L) : durationMs;
        postDelayed(() -> {
            if (!active) return;
            if (onDone != null) onDone.run();
            animate()
                    .alpha(0f)
                    .setDuration(reducedMotion ? 80L : 260L)
                    .withEndAction(() -> {
                        active = false;
                        removeCallbacks(tick);
                        setVisibility(GONE);
                        setAlpha(1f);
                    })
                    .start();
        }, actualMs);
    }

    public void hideImmediate() {
        active = false;
        removeCallbacks(tick);
        animate().cancel();
        setVisibility(GONE);
        setAlpha(1f);
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        // Solid opaque background (#08080c)
        canvas.drawColor(ShadowTheme.LOADER_BG);

        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float elapsedSec = (SystemClock.uptimeMillis() - startMs) / 1000f;

        if (mode == MODE_INIT) {
            drawCometLoader(canvas, cx, cy, elapsedSec);
        } else {
            drawNavWaveLoader(canvas, cx, cy, elapsedSec);
        }
    }

    private void drawCometLoader(Canvas canvas, float cx, float cy, float t) {
        float coreRadius = 38f * density;

        // 3 expanding white ripple rings
        if (!reducedMotion) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f * density);
            for (int i = 0; i < 3; i++) {
                float p = ((t / 1.05f) + (i * 0.333f)) % 1f;
                float eased = 1f - (float) Math.pow(1f - p, 2.2);
                float r = coreRadius * (1f + eased * 1.15f);
                int alpha = Math.round((1f - p) * 210f);
                paint.setColor(Color.argb(alpha, 255, 255, 255));
                canvas.drawCircle(cx, cy, r, paint);
            }
        }

        // Core circle shadow aura
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new RadialGradient(
                cx, cy, coreRadius * 1.45f,
                new int[]{0x42FFFFFF, 0x00FFFFFF},
                new float[]{0.6f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, coreRadius * 1.45f, paint);

        // Core dark burgundy circle
        paint.setShader(new RadialGradient(
                cx - coreRadius * 0.25f, cy - coreRadius * 0.3f, coreRadius * 1.25f,
                new int[]{Color.parseColor("#2A1622"), Color.parseColor("#0D0D13")},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(cx, cy, coreRadius, paint);
        paint.setShader(null);

        // Core white border
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.5f * density);
        paint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, coreRadius, paint);

        // Comet SVG scaled to 46dp inside core
        float s = (46f * density) / 64f;
        float hoverX = reducedMotion ? 0f : (float) Math.sin(t * 3.5f) * 1.8f * density;
        float hoverY = reducedMotion ? 0f : -(float) Math.sin(t * 3.5f) * 1.8f * density;

        canvas.save();
        canvas.translate(cx - 32f * s + hoverX, cy - 32f * s + hoverY);
        canvas.scale(s, s);

        paint.setStyle(Paint.Style.FILL);
        // Outer gradient tail
        paint.setShader(new LinearGradient(
                58, 6, 18, 46,
                new int[]{0x00F0445B, 0x73FF6277, 0xE6FF9F43, 0xFFFFF4D6},
                new float[]{0f, 0.32f, 0.72f, 1f},
                Shader.TileMode.CLAMP
        ));
        path.reset();
        path.moveTo(58, 6);
        path.quadTo(40, 16, 13.5f, 33.5f);
        path.quadTo(5, 45, 12.8f, 51.2f);
        path.quadTo(20, 58, 30.5f, 50.5f);
        path.quadTo(48, 24, 58, 6);
        path.close();
        canvas.drawPath(path, paint);

        // Inner bright tail
        paint.setShader(new LinearGradient(
                50, 14, 21, 43,
                new int[]{0x00FFD166, 0xBFFFE08A, 0xFFFFFFFF},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));
        path.reset();
        path.moveTo(50, 14);
        path.quadTo(36, 23, 16.7f, 36.7f);
        path.quadTo(11, 43, 16, 48);
        path.quadTo(21, 53, 27.3f, 47.3f);
        path.quadTo(41, 28, 50, 14);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);

        // Accent streaks
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(1.8f);
        paint.setColor(0xCCFFD166);
        canvas.drawLine(56, 17, 40, 31, paint);
        paint.setStrokeWidth(1.6f);
        paint.setColor(0xBFFF9F43);
        canvas.drawLine(46, 8, 33, 23, paint);

        // Embers
        paint.setStyle(Paint.Style.FILL);
        drawEmber(canvas, 42, 18, 1.7f, 0xFFFFF4D6, t, 0f);
        drawEmber(canvas, 48, 24, 1.3f, 0xFFFF9F43, t, 0.3f);
        drawEmber(canvas, 36, 14, 1.2f, 0xFFFF6277, t, 0.6f);

        // Aura around comet head
        paint.setShader(new RadialGradient(
                22, 42, 14.5f,
                new int[]{0xB3FFF5D6, 0x47FF8A4C, 0x00F0445B},
                new float[]{0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(22, 42, 14.5f, paint);

        // Comet head sphere
        paint.setShader(new RadialGradient(
                18.5f, 38.5f, 12f,
                new int[]{0xFFFFFFFF, 0xFFDCE4F0, 0xFF7C8AA5},
                new float[]{0f, 0.45f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawCircle(22, 42, 10f, paint);
        paint.setShader(null);

        // Craters
        paint.setColor(0x7A94A3B8);
        canvas.drawCircle(18.8f, 40.2f, 2.2f, paint);
        paint.setColor(0x6B64748B);
        canvas.drawCircle(24.2f, 44.8f, 1.6f, paint);
        paint.setColor(0x6694A3B8);
        canvas.drawCircle(21.4f, 36.8f, 1.1f, paint);

        canvas.restore();
    }

    private void drawEmber(Canvas canvas, float bx, float by, float r, int color, float t, float delay) {
        if (reducedMotion) {
            paint.setColor(color);
            canvas.drawCircle(bx, by, r, paint);
            return;
        }
        float p = ((t / 0.9f) + delay) % 1f;
        float x = bx + (-4f + 15f * p);
        float y = by + (4f - 15f * p);
        float scale = 0.85f - 0.65f * p;
        int alpha = Math.round((p < 0.22f ? (p / 0.22f) : (1f - (p - 0.22f) / 0.78f)) * 255f);
        paint.setColor(Color.argb(Math.max(0, Math.min(255, alpha)), Color.red(color), Color.green(color), Color.blue(color)));
        canvas.drawCircle(x, y, r * scale, paint);
    }

    private void drawNavWaveLoader(Canvas canvas, float cx, float cy, float t) {
        float barW = 4f * density;
        float barH = 26f * density;
        float gap = 6f * density;
        float totalW = 5 * barW + 4 * gap;
        float startX = cx - totalW * 0.5f;
        float centerY = cy - 10f * density;

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                0, centerY - barH * 0.5f, 0, centerY + barH * 0.5f,
                new int[]{0xFFFF8FA0, ShadowTheme.RED, ShadowTheme.GOLD},
                new float[]{0f, 0.62f, 1f},
                Shader.TileMode.CLAMP
        ));

        for (int i = 0; i < 5; i++) {
            float scaleY = 0.72f;
            float alpha = 0.85f;
            if (!reducedMotion) {
                float p = ((t / 0.78f) - i * 0.08f) % 1f;
                if (p < 0) p += 1f;
                float wave = (float) Math.sin(p * Math.PI * 2f) * 0.5f + 0.5f;
                scaleY = 0.28f + 0.72f * wave;
                alpha = 0.42f + 0.58f * wave;
            }
            paint.setAlpha(Math.round(alpha * 255f));
            float h = barH * scaleY;
            float x = startX + i * (barW + gap);
            rectF.set(x, centerY - h * 0.5f, x + barW, centerY + h * 0.5f);
            canvas.drawRoundRect(rectF, barW * 0.5f, barW * 0.5f, paint);
        }

        paint.setShader(null);
        paint.setAlpha(255);

        // Track
        float trackW = 88f * density;
        float trackH = 2f * density;
        float trackLeft = cx - trackW * 0.5f;
        float trackTop = cy + 16f * density;
        paint.setColor(0x1AFFFFFF);
        rectF.set(trackLeft, trackTop, trackLeft + trackW, trackTop + trackH);
        canvas.drawRoundRect(rectF, trackH, trackH, paint);

        if (!reducedMotion) {
            float p = (t / 0.88f) % 1f;
            float fillW = trackW * 0.46f;
            float fillLeft = trackLeft - fillW + (trackW + fillW * 1.4f) * p;
            canvas.save();
            canvas.clipRect(trackLeft, trackTop, trackLeft + trackW, trackTop + trackH);
            paint.setShader(new LinearGradient(
                    fillLeft, 0, fillLeft + fillW, 0,
                    new int[]{0x00FF6277, ShadowTheme.RED2, 0xFFFFFFFF, 0x00FFFFFF},
                    new float[]{0f, 0.45f, 0.72f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRoundRect(fillLeft, trackTop, fillLeft + fillW, trackTop + trackH, trackH, trackH, paint);
            paint.setShader(null);
            canvas.restore();
        }
    }
}
