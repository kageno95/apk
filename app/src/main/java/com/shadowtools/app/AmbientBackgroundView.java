package com.shadowtools.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import java.util.Random;

/**
 * Native Canvas ambient background matching index-fdci9v.html:
 * - #0a0a0d base + top crimson radial glow
 * - 42dp subtle grid lines
 * - Chromatic traveling grid trails
 * - Soft floating elliptical light beams
 * - Geometric drifting particles (circle, square, triangle, plus, diamond) with subtle lines
 */
public class AmbientBackgroundView extends View {

    private static final int SHAPE_CIRCLE = 0;
    private static final int SHAPE_SQUARE = 1;
    private static final int SHAPE_TRIANGLE = 2;
    private static final int SHAPE_PLUS = 3;
    private static final int SHAPE_DIAMOND = 4;

    private static final int[] PARTICLE_RGB = {
            Color.rgb(255, 91, 119),
            Color.rgb(240, 68, 91),
            Color.rgb(255, 143, 160),
            Color.rgb(255, 91, 119),
            Color.rgb(220, 218, 230),
            Color.rgb(54, 201, 161)
    };

    private static class Particle {
        int shape;
        float x, y, r, vx, vy, rot, vrot, alpha, phase;
        int rgb;
    }

    private static class Trail {
        boolean vertical;
        int dir;
        float pos, span, speed, hue, hueSpeed, dist;
    }

    private static class Beam {
        float x1, y1, x2, y2, w, h, hue, angle, duration, progress;
    }

    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint();
    private final Paint trailPaint = new Paint();
    private final Paint beamPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particleFill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint particleStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint linkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shapePath = new Path();
    private final Random rng = new Random();

    private float cellPx;
    private float density;
    private int widthPx, heightPx;
    private int cols = 1, rows = 1;
    private boolean isSubpage = false;
    private boolean paused = false;
    private boolean reducedMotion = false;
    private long lastFrameMs = 0L;

    private Particle[] particles = new Particle[0];
    private Trail[] trails = new Trail[0];
    private Beam[] beams = new Beam[0];

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!paused && !reducedMotion && isAttachedToWindow()) {
                invalidate();
                postDelayed(this, isSubpage ? 42L : 33L);
            }
        }
    };

    public AmbientBackgroundView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        cellPx = Math.max(24f, 42f * density);
        reducedMotion = ShadowTheme.isReducedMotion(context);

        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        bgPaint.setColor(ShadowTheme.BG);

        gridPaint.setColor(0x09FFFFFF);
        gridPaint.setStrokeWidth(Math.max(1f, density * 0.65f));

        particleFill.setStyle(Paint.Style.FILL);
        particleStroke.setStyle(Paint.Style.STROKE);
        particleStroke.setStrokeWidth(Math.max(1f, 1.15f * density));

        linkPaint.setStyle(Paint.Style.STROKE);
        linkPaint.setStrokeWidth(Math.max(0.8f, 0.7f * density));

        trailPaint.setStyle(Paint.Style.FILL);
    }

    public void setSubpage(boolean subpage) {
        if (this.isSubpage == subpage) return;
        this.isSubpage = subpage;
        gridPaint.setColor(subpage ? 0x06FFFFFF : 0x09FFFFFF);
        if (widthPx > 0 && heightPx > 0) {
            initTrails();
        }
        invalidate();
    }

    public void setPaused(boolean paused) {
        if (this.paused == paused) return;
        this.paused = paused;
        removeCallbacks(tickRunnable);
        if (!paused && !reducedMotion && isAttachedToWindow()) {
            lastFrameMs = SystemClock.uptimeMillis();
            post(tickRunnable);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        reducedMotion = ShadowTheme.isReducedMotion(getContext());
        removeCallbacks(tickRunnable);
        if (!paused && !reducedMotion) {
            lastFrameMs = SystemClock.uptimeMillis();
            post(tickRunnable);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(tickRunnable);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        widthPx = w;
        heightPx = h;
        if (w <= 0 || h <= 0) return;

        glowPaint.setShader(new RadialGradient(
                w * 0.55f, 0f, Math.max(w, h) * 0.62f,
                new int[]{0x353B101B, 0x000A0A0D},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP
        ));

        cols = Math.max(1, (int) Math.ceil(w / cellPx));
        rows = Math.max(1, (int) Math.ceil(h / cellPx));
        initParticles();
        initTrails();
        initBeams();
    }

    private float rand(float a, float b) {
        return a + rng.nextFloat() * (b - a);
    }

    private void initParticles() {
        int count = Math.min(28, Math.max(16, Math.round((widthPx / density) * (heightPx / density) / 28000f)));
        particles = new Particle[count];
        for (int i = 0; i < count; i++) {
            Particle p = new Particle();
            p.shape = i % 5;
            p.x = rng.nextFloat() * widthPx;
            p.y = rng.nextFloat() * heightPx;
            p.r = (p.shape == SHAPE_CIRCLE ? rand(1.2f, 2.3f) : rand(3.2f, 5.6f)) * density;
            p.vx = (rng.nextFloat() - 0.5f) * 14f * density;
            p.vy = -rand(7f, 20f) * density;
            p.rot = rand(0f, (float) (Math.PI * 2));
            p.vrot = (rng.nextBoolean() ? 1f : -1f) * rand(0.25f, 0.72f);
            p.alpha = p.shape == SHAPE_CIRCLE ? rand(0.2f, 0.48f) : rand(0.18f, 0.4f);
            p.phase = rand(0f, (float) (Math.PI * 2));
            p.rgb = PARTICLE_RGB[rng.nextInt(PARTICLE_RGB.length)];
            particles[i] = p;
        }
    }

    private void resetTrail(Trail q, boolean scatter) {
        q.vertical = rng.nextBoolean();
        q.dir = rng.nextBoolean() ? 1 : -1;
        q.span = Math.round((isSubpage ? rand(1.0f, 2.0f) : rand(1.2f, 2.8f)) * cellPx);
        float axisLen = q.vertical ? heightPx : widthPx;
        q.pos = rng.nextInt(q.vertical ? cols : rows) * cellPx;
        q.speed = (isSubpage ? rand(22f, 48f) : rand(65f, 150f)) * density;
        q.hue = rand(0f, 360f);
        q.hueSpeed = isSubpage ? rand(18f, 38f) : rand(105f, 195f);
        q.dist = scatter
                ? (q.dir == 1 ? rand(0f, axisLen + q.span) : rand(-q.span, axisLen))
                : (q.dir == 1 ? 0f : axisLen);
    }

    private void initTrails() {
        int count = isSubpage
                ? Math.min(16, Math.max(10, Math.round((cols + rows) * 0.42f)))
                : Math.min(34, Math.max(20, Math.round((cols + rows) * 1.0f)));
        trails = new Trail[count];
        for (int i = 0; i < count; i++) {
            Trail q = new Trail();
            resetTrail(q, true);
            trails[i] = q;
        }
    }

    private void initBeams() {
        int count = 4;
        beams = new Beam[count];
        for (int i = 0; i < count; i++) {
            Beam b = new Beam();
            int edge = rng.nextInt(4);
            b.x1 = (edge == 1 ? 1.1f : edge == 3 ? -0.15f : rand(-0.15f, 1.0f)) * widthPx;
            b.y1 = (edge == 0 ? -0.18f : edge == 2 ? 1.15f : rand(-0.1f, 1.0f)) * heightPx;
            b.x2 = rand(-0.15f, 1.1f) * widthPx;
            b.y2 = rand(-0.15f, 1.15f) * heightPx;
            b.w = rand(180f, 340f) * density;
            b.h = rand(120f, 200f) * density;
            b.hue = rand(0f, 360f);
            b.angle = rand(-60f, 60f);
            b.duration = rand(11f, 20f);
            b.progress = rng.nextFloat();
            beams[i] = b;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (widthPx <= 0 || heightPx <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dt = lastFrameMs == 0L ? 0.033f : Math.min(0.06f, (now - lastFrameMs) / 1000f);
        lastFrameMs = now;

        // 1) Base dark background + top crimson radial glow
        canvas.drawRect(0, 0, widthPx, heightPx, bgPaint);
        canvas.drawRect(0, 0, widthPx, heightPx, glowPaint);

        // 2) Subtle 42dp grid lines
        for (float x = 0; x <= widthPx; x += cellPx) {
            canvas.drawLine(x, 0, x, heightPx, gridPaint);
        }
        for (float y = 0; y <= heightPx; y += cellPx) {
            canvas.drawLine(0, y, widthPx, y, gridPaint);
        }

        if (reducedMotion) return;

        // 3) Chromatic grid trails
        float trailThick = Math.max(1.2f, 1.25f * density);
        for (Trail q : trails) {
            if (!paused) {
                q.dist += q.dir * q.speed * dt;
                q.hue = (q.hue + q.hueSpeed * dt) % 360f;
            }
            float axisLen = q.vertical ? heightPx : widthPx;
            if ((q.dir == 1 && q.dist - q.span > axisLen) || (q.dir == -1 && q.dist + q.span < 0)) {
                resetTrail(q, false);
                continue;
            }

            float head = q.dist;
            float tail = head - q.dir * q.span;
            float start = Math.min(head, tail);

            float h1 = q.hue;
            float h2 = (h1 + 320f) % 360f;
            float h3 = (h1 + 275f) % 360f;

            int a1 = isSubpage ? 0x00 : 0x00;
            int a2 = isSubpage ? 0x45 : 0xA0;
            int a3 = isSubpage ? 0x76 : 0xE8;
            float sat = isSubpage ? 0.72f : 1.0f;
            float val = isSubpage ? 0.78f : 0.96f;

            int c0 = Color.HSVToColor(a1, new float[]{h3, sat, val});
            int c1 = Color.HSVToColor(a2, new float[]{h2, sat, val});
            int c2 = Color.HSVToColor(a3, new float[]{h1, sat, val});
            int c3 = Color.HSVToColor(0x00, new float[]{h1, sat, 1f});

            LinearGradient lg = q.vertical
                    ? new LinearGradient(0, tail, 0, head, new int[]{c0, c1, c2, c3}, new float[]{0f, 0.58f, 0.94f, 1f}, Shader.TileMode.CLAMP)
                    : new LinearGradient(tail, 0, head, 0, new int[]{c0, c1, c2, c3}, new float[]{0f, 0.58f, 0.94f, 1f}, Shader.TileMode.CLAMP);
            trailPaint.setShader(lg);
            if (q.vertical) {
                canvas.drawRect(q.pos, start, q.pos + trailThick, start + q.span, trailPaint);
            } else {
                canvas.drawRect(start, q.pos, start + q.span, q.pos + trailThick, trailPaint);
            }
        }

        // 4) Soft traveling light beams
        for (Beam b : beams) {
            if (!paused) {
                b.progress = (b.progress + dt / b.duration) % 1f;
            }
            float t = b.progress;
            float alphaFactor;
            if (t < 0.14f) alphaFactor = t / 0.14f * 0.85f;
            else if (t < 0.5f) alphaFactor = 0.85f - ((t - 0.14f) / 0.36f) * 0.3f;
            else if (t < 0.86f) alphaFactor = 0.55f + ((t - 0.5f) / 0.36f) * 0.17f;
            else alphaFactor = 0.72f * (1f - (t - 0.86f) / 0.14f);

            float cx = b.x1 + (b.x2 - b.x1) * t;
            float cy = b.y1 + (b.y2 - b.y1) * t;
            float scale = 0.75f + 0.4f * t;
            int innerAlpha = Math.max(0, Math.min(255, Math.round(alphaFactor * 28f)));
            if (innerAlpha <= 0) continue;

            int beamColor = Color.HSVToColor(innerAlpha, new float[]{b.hue, 0.9f, 0.92f});
            beamPaint.setShader(new RadialGradient(
                    0, 0, b.w * 0.5f,
                    new int[]{beamColor, Color.TRANSPARENT},
                    new float[]{0f, 1f},
                    Shader.TileMode.CLAMP
            ));
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(b.angle + 22f * t);
            canvas.scale(scale, scale * (b.h / b.w));
            canvas.drawCircle(0, 0, b.w * 0.5f, beamPaint);
            canvas.restore();
        }

        // 5) Geometric particles + connecting crimson lines
        for (Particle p : particles) {
            if (!paused) {
                p.x += p.vx * dt;
                p.y += p.vy * dt;
                p.rot += p.vrot * dt;
                p.phase += dt * 0.9f;
                if (p.y < -16f * density) { p.y = heightPx + 16f * density; p.x = rng.nextFloat() * widthPx; }
                if (p.x < -16f * density) p.x = widthPx + 16f * density;
                if (p.x > widthPx + 16f * density) p.x = -16f * density;
            }
            float a = p.alpha * (0.72f + 0.28f * (float) Math.sin(p.phase));
            int color = Color.argb(Math.max(0, Math.min(255, Math.round(a * 255f))),
                    Color.red(p.rgb), Color.green(p.rgb), Color.blue(p.rgb));
            drawShape(canvas, p, color);
        }

        float maxDist = 90f * density;
        float maxDistSq = maxDist * maxDist;
        for (int i = 0; i < particles.length; i++) {
            Particle a = particles[i];
            for (int j = i + 1; j < particles.length; j++) {
                Particle b = particles[j];
                float dx = a.x - b.x;
                float dy = a.y - b.y;
                float dSq = dx * dx + dy * dy;
                if (dSq < maxDistSq) {
                    int alpha = Math.round(11f * (1f - dSq / maxDistSq));
                    if (alpha > 0) {
                        linkPaint.setColor(Color.argb(alpha, 255, 91, 119));
                        canvas.drawLine(a.x, a.y, b.x, b.y, linkPaint);
                    }
                }
            }
        }
    }

    private void drawShape(Canvas canvas, Particle p, int color) {
        canvas.save();
        canvas.translate(p.x, p.y);
        if (p.shape == SHAPE_CIRCLE) {
            particleFill.setColor(color);
            canvas.drawCircle(0, 0, p.r, particleFill);
            canvas.restore();
            return;
        }
        canvas.rotate((float) Math.toDegrees(p.rot));
        particleStroke.setColor(color);
        shapePath.reset();
        if (p.shape == SHAPE_SQUARE) {
            float s = p.r * 0.78f;
            canvas.drawRect(-s, -s, s, s, particleStroke);
        } else if (p.shape == SHAPE_TRIANGLE) {
            shapePath.moveTo(0, -p.r);
            shapePath.lineTo(p.r * 0.87f, p.r * 0.65f);
            shapePath.lineTo(-p.r * 0.87f, p.r * 0.65f);
            shapePath.close();
            canvas.drawPath(shapePath, particleStroke);
        } else if (p.shape == SHAPE_DIAMOND) {
            shapePath.moveTo(0, -p.r);
            shapePath.lineTo(p.r * 0.72f, 0);
            shapePath.lineTo(0, p.r);
            shapePath.lineTo(-p.r * 0.72f, 0);
            shapePath.close();
            canvas.drawPath(shapePath, particleStroke);
        } else if (p.shape == SHAPE_PLUS) {
            float s = p.r * 0.85f;
            canvas.drawLine(-s, 0, s, 0, particleStroke);
            canvas.drawLine(0, -s, 0, s, particleStroke);
        }
        canvas.restore();
    }
}
