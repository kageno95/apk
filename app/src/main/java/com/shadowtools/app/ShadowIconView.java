package com.shadowtools.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/**
 * Clean vector-drawn line icons (no emoji glyphs, crisp at any DPI).
 */
public class ShadowIconView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private String iconName = "sparkles";
    private int iconColor = ShadowTheme.RED2;

    public ShadowIconView(Context context, String iconName, int color) {
        super(context);
        this.iconName = iconName == null ? "sparkles" : iconName;
        this.iconColor = color;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    public void setIconColor(int color) {
        this.iconColor = color;
        invalidate();
    }

    public int getIconColor() {
        return iconColor;
    }

    public void setIconName(String name) {
        this.iconName = name == null ? "sparkles" : name;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        if (size <= 0) return;

        float s = size / 24f;
        paint.setColor(iconColor);
        paint.setStrokeWidth(Math.max(1.8f, 1.9f * s));
        paint.setStyle(Paint.Style.STROKE);
        path.reset();

        canvas.save();
        canvas.translate((w - size) * 0.5f, (h - size) * 0.5f);
        canvas.scale(s, s);

        switch (iconName) {
            case "home":
                path.moveTo(3, 11);
                path.lineTo(12, 3);
                path.lineTo(21, 11);
                path.moveTo(6, 9.5f);
                path.lineTo(6, 20);
                path.lineTo(18, 20);
                path.lineTo(18, 9.5f);
                canvas.drawPath(path, paint);
                break;
            case "play":
                rect.set(3, 5, 21, 19);
                canvas.drawRoundRect(rect, 3, 3, paint);
                path.moveTo(10, 9);
                path.lineTo(15.5f, 12);
                path.lineTo(10, 15);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "video":
                rect.set(2, 6, 15, 18);
                canvas.drawRoundRect(rect, 2, 2, paint);
                path.moveTo(22, 8);
                path.lineTo(15, 12);
                path.lineTo(22, 16);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "camera":
                rect.set(3, 3, 21, 21);
                canvas.drawRoundRect(rect, 5, 5, paint);
                canvas.drawCircle(12, 12, 4, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(17.5f, 6.5f, 1.0f, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "music":
                path.moveTo(9, 18);
                path.lineTo(9, 6);
                path.lineTo(20, 4);
                path.lineTo(20, 16);
                canvas.drawPath(path, paint);
                canvas.drawCircle(6.5f, 18, 2.5f, paint);
                canvas.drawCircle(17.5f, 16, 2.5f, paint);
                break;
            case "radio":
                canvas.drawCircle(12, 12, 2, paint);
                rect.set(7.5f, 7.5f, 16.5f, 16.5f);
                canvas.drawArc(rect, 135, 90, false, paint);
                canvas.drawArc(rect, -45, 90, false, paint);
                rect.set(3.5f, 3.5f, 20.5f, 20.5f);
                canvas.drawArc(rect, 135, 90, false, paint);
                canvas.drawArc(rect, -45, 90, false, paint);
                break;
            case "share":
                path.moveTo(4, 12);
                path.lineTo(4, 19);
                path.lineTo(20, 19);
                path.lineTo(20, 12);
                path.moveTo(16, 6);
                path.lineTo(12, 2.5f);
                path.lineTo(8, 6);
                path.moveTo(12, 2.5f);
                path.lineTo(12, 14);
                canvas.drawPath(path, paint);
                break;
            case "image":
                rect.set(3, 3, 21, 21);
                canvas.drawRoundRect(rect, 3, 3, paint);
                canvas.drawCircle(8.5f, 8.5f, 1.5f, paint);
                path.moveTo(21, 15);
                path.lineTo(16, 10);
                path.lineTo(5, 21);
                canvas.drawPath(path, paint);
                break;
            case "folder":
                path.moveTo(21, 18);
                path.lineTo(3, 18);
                path.lineTo(3, 6);
                path.lineTo(9, 6);
                path.lineTo(11, 9);
                path.lineTo(21, 9);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "crown":
                path.moveTo(3, 7);
                path.lineTo(6, 17);
                path.lineTo(18, 17);
                path.lineTo(21, 7);
                path.lineTo(15.5f, 12);
                path.lineTo(12, 5);
                path.lineTo(8.5f, 12);
                path.close();
                path.moveTo(5, 20);
                path.lineTo(19, 20);
                canvas.drawPath(path, paint);
                break;
            case "hash":
                canvas.drawLine(4, 9, 20, 9, paint);
                canvas.drawLine(4, 15, 20, 15, paint);
                canvas.drawLine(10, 4, 8, 20, paint);
                canvas.drawLine(16, 4, 14, 20, paint);
                break;
            case "film":
                rect.set(3, 3, 21, 21);
                canvas.drawRoundRect(rect, 2, 2, paint);
                canvas.drawLine(7.5f, 3, 7.5f, 21, paint);
                canvas.drawLine(16.5f, 3, 16.5f, 21, paint);
                canvas.drawLine(3, 12, 21, 12, paint);
                break;
            case "clock":
                canvas.drawCircle(12, 12, 9, paint);
                path.moveTo(12, 7);
                path.lineTo(12, 12);
                path.lineTo(15.5f, 14);
                canvas.drawPath(path, paint);
                break;
            case "menu":
                canvas.drawLine(4, 7, 20, 7, paint);
                canvas.drawLine(4, 12, 20, 12, paint);
                canvas.drawLine(4, 17, 20, 17, paint);
                break;
            case "close":
                canvas.drawLine(6, 6, 18, 18, paint);
                canvas.drawLine(18, 6, 6, 18, paint);
                break;
            case "link":
                path.moveTo(10, 13);
                path.quadTo(13, 16, 17, 12);
                path.lineTo(19, 10);
                path.quadTo(21, 7, 18, 5);
                path.quadTo(16, 3, 13.5f, 5.5f);
                path.lineTo(12, 7);
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(14, 11);
                path.quadTo(11, 8, 7, 12);
                path.lineTo(5, 14);
                path.quadTo(3, 17, 6, 19);
                path.quadTo(8, 21, 10.5f, 18.5f);
                path.lineTo(12, 17);
                canvas.drawPath(path, paint);
                break;
            case "arrow_up_right":
                path.moveTo(7, 17);
                path.lineTo(17, 7);
                path.moveTo(9, 7);
                path.lineTo(17, 7);
                path.lineTo(17, 15);
                canvas.drawPath(path, paint);
                break;
            case "download":
                path.moveTo(12, 3);
                path.lineTo(12, 15);
                path.moveTo(7, 10.5f);
                path.lineTo(12, 15.5f);
                path.lineTo(17, 10.5f);
                path.moveTo(4, 17);
                path.lineTo(4, 20);
                path.lineTo(20, 20);
                path.lineTo(20, 17);
                canvas.drawPath(path, paint);
                break;
            case "tv":
                rect.set(3, 7, 21, 20);
                canvas.drawRoundRect(rect, 3, 3, paint);
                path.moveTo(8, 3);
                path.lineTo(12, 7);
                path.lineTo(16, 3);
                path.moveTo(10, 11);
                path.lineTo(15, 13.5f);
                path.lineTo(10, 16);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "wand":
                path.moveTo(4, 20);
                path.lineTo(15, 9);
                path.moveTo(16.5f, 3.5f);
                path.lineTo(16.5f, 7.5f);
                path.moveTo(14.5f, 5.5f);
                path.lineTo(18.5f, 5.5f);
                path.moveTo(19.5f, 11.5f);
                path.lineTo(19.5f, 14.5f);
                path.moveTo(18, 13);
                path.lineTo(21, 13);
                canvas.drawPath(path, paint);
                break;
            case "search":
                canvas.drawCircle(11, 11, 6.5f, paint);
                path.moveTo(16, 16);
                path.lineTo(21, 21);
                canvas.drawPath(path, paint);
                break;
            case "layers":
                path.moveTo(12, 3);
                path.lineTo(21, 8);
                path.lineTo(12, 13);
                path.lineTo(3, 8);
                path.close();
                path.moveTo(3, 12.5f);
                path.lineTo(12, 17.5f);
                path.lineTo(21, 12.5f);
                path.moveTo(3, 16.5f);
                path.lineTo(12, 21.5f);
                path.lineTo(21, 16.5f);
                canvas.drawPath(path, paint);
                break;
            case "float":
                rect.set(3, 4, 21, 20);
                canvas.drawRoundRect(rect, 3, 3, paint);
                rect.set(11.5f, 11.5f, 18.5f, 17.5f);
                canvas.drawRoundRect(rect, 1.5f, 1.5f, paint);
                path.moveTo(6.5f, 7.5f);
                path.lineTo(10.5f, 11.5f);
                path.moveTo(10.5f, 8);
                path.lineTo(10.5f, 11.5f);
                path.lineTo(7, 11.5f);
                canvas.drawPath(path, paint);
                break;
            case "storage":
                rect.set(3, 4, 21, 10);
                canvas.drawRoundRect(rect, 2, 2, paint);
                rect.set(3, 14, 21, 20);
                canvas.drawRoundRect(rect, 2, 2, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(7, 7, 1.0f, paint);
                canvas.drawCircle(7, 17, 1.0f, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(11, 7, 17.5f, 7, paint);
                canvas.drawLine(11, 17, 17.5f, 17, paint);
                break;
            case "trash":
                canvas.drawLine(4, 7, 20, 7, paint);
                path.moveTo(9, 7);
                path.lineTo(9, 4.5f);
                path.lineTo(15, 4.5f);
                path.lineTo(15, 7);
                path.moveTo(6.5f, 7);
                path.lineTo(7.5f, 20);
                path.lineTo(16.5f, 20);
                path.lineTo(17.5f, 7);
                canvas.drawPath(path, paint);
                canvas.drawLine(10, 11, 10, 16.5f, paint);
                canvas.drawLine(14, 11, 14, 16.5f, paint);
                break;
            case "sliders":
                canvas.drawLine(4, 7, 20, 7, paint);
                canvas.drawLine(4, 12, 20, 12, paint);
                canvas.drawLine(4, 17, 20, 17, paint);
                canvas.drawCircle(9, 7, 2.2f, paint);
                canvas.drawCircle(15, 12, 2.2f, paint);
                canvas.drawCircle(10, 17, 2.2f, paint);
                break;
            case "arrow_left":
                canvas.drawLine(19, 12, 5, 12, paint);
                path.moveTo(11, 6);
                path.lineTo(5, 12);
                path.lineTo(11, 18);
                canvas.drawPath(path, paint);
                break;
            case "play_fill":
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(7, 4.5f);
                path.lineTo(19.5f, 12);
                path.lineTo(7, 19.5f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "pause":
                paint.setStyle(Paint.Style.FILL);
                rect.set(6, 5, 10, 19);
                canvas.drawRoundRect(rect, 1.2f, 1.2f, paint);
                rect.set(14, 5, 18, 19);
                canvas.drawRoundRect(rect, 1.2f, 1.2f, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "skip_prev":
                paint.setStyle(Paint.Style.FILL);
                rect.set(5, 5.5f, 7.5f, 18.5f);
                canvas.drawRoundRect(rect, 1f, 1f, paint);
                path.moveTo(18.5f, 5.5f);
                path.lineTo(9, 12);
                path.lineTo(18.5f, 18.5f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "skip_next":
                paint.setStyle(Paint.Style.FILL);
                rect.set(16.5f, 5.5f, 19, 18.5f);
                canvas.drawRoundRect(rect, 1f, 1f, paint);
                path.moveTo(5.5f, 5.5f);
                path.lineTo(15, 12);
                path.lineTo(5.5f, 18.5f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "rewind_10":
                rect.set(4, 5, 20, 21);
                canvas.drawArc(rect, -90, 270, false, paint);
                path.moveTo(12, 5);
                path.lineTo(8.5f, 2.5f);
                path.moveTo(12, 5);
                path.lineTo(8.5f, 7.8f);
                canvas.drawPath(path, paint);
                canvas.drawLine(9.5f, 11, 9.5f, 16, paint);
                rect.set(12.2f, 11, 16, 16);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                break;
            case "forward_10":
                rect.set(4, 5, 20, 21);
                canvas.drawArc(rect, -90, -270, false, paint);
                path.moveTo(12, 5);
                path.lineTo(15.5f, 2.5f);
                path.moveTo(12, 5);
                path.lineTo(15.5f, 7.8f);
                canvas.drawPath(path, paint);
                canvas.drawLine(9.5f, 11, 9.5f, 16, paint);
                rect.set(12.2f, 11, 16, 16);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                break;
            case "fast_forward":
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(3.5f, 6);
                path.lineTo(12, 12);
                path.lineTo(3.5f, 18);
                path.close();
                path.moveTo(12.5f, 6);
                path.lineTo(21, 12);
                path.lineTo(12.5f, 18);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "bookmark":
                path.moveTo(6, 4);
                path.lineTo(18, 4);
                path.lineTo(18, 20);
                path.lineTo(12, 15.5f);
                path.lineTo(6, 20);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "bookmark_fill":
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(6, 4);
                path.lineTo(18, 4);
                path.lineTo(18, 20);
                path.lineTo(12, 15.5f);
                path.lineTo(6, 20);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "star":
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(12, 2.8f);
                path.lineTo(14.8f, 8.6f);
                path.lineTo(21.2f, 9.5f);
                path.lineTo(16.6f, 14f);
                path.lineTo(17.7f, 20.4f);
                path.lineTo(12, 17.3f);
                path.lineTo(6.3f, 20.4f);
                path.lineTo(7.4f, 14f);
                path.lineTo(2.8f, 9.5f);
                path.lineTo(9.2f, 8.6f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "calendar":
                rect.set(3.5f, 5.5f, 20.5f, 20.5f);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, paint);
                canvas.drawLine(3.5f, 10, 20.5f, 10, paint);
                canvas.drawLine(8, 3.2f, 8, 7, paint);
                canvas.drawLine(16, 3.2f, 16, 7, paint);
                break;
            case "grid":
                rect.set(4, 4, 10.5f, 10.5f);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(13.5f, 4, 20, 10.5f);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(4, 13.5f, 10.5f, 20);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                rect.set(13.5f, 13.5f, 20, 20);
                canvas.drawRoundRect(rect, 1.8f, 1.8f, paint);
                break;
            case "list":
                canvas.drawLine(9, 6.5f, 20, 6.5f, paint);
                canvas.drawLine(9, 12, 20, 12, paint);
                canvas.drawLine(9, 17.5f, 20, 17.5f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(5, 6.5f, 1.3f, paint);
                canvas.drawCircle(5, 12, 1.3f, paint);
                canvas.drawCircle(5, 17.5f, 1.3f, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "sort":
                canvas.drawLine(8, 5, 8, 19, paint);
                path.moveTo(4.5f, 8.5f);
                path.lineTo(8, 5);
                path.lineTo(11.5f, 8.5f);
                canvas.drawPath(path, paint);
                path.reset();
                canvas.drawLine(16, 5, 16, 19, paint);
                path.moveTo(12.5f, 15.5f);
                path.lineTo(16, 19);
                path.lineTo(19.5f, 15.5f);
                canvas.drawPath(path, paint);
                break;
            case "fullscreen":
                path.moveTo(4, 9);
                path.lineTo(4, 4);
                path.lineTo(9, 4);
                path.moveTo(15, 4);
                path.lineTo(20, 4);
                path.lineTo(20, 9);
                path.moveTo(20, 15);
                path.lineTo(20, 20);
                path.lineTo(15, 20);
                path.moveTo(9, 20);
                path.lineTo(4, 20);
                path.lineTo(4, 15);
                canvas.drawPath(path, paint);
                break;
            case "fullscreen_exit":
                path.moveTo(9, 4);
                path.lineTo(9, 9);
                path.lineTo(4, 9);
                path.moveTo(15, 4);
                path.lineTo(15, 9);
                path.lineTo(20, 9);
                path.moveTo(20, 15);
                path.lineTo(15, 15);
                path.lineTo(15, 20);
                path.moveTo(9, 20);
                path.lineTo(9, 15);
                path.lineTo(4, 15);
                canvas.drawPath(path, paint);
                break;
            case "refresh":
                rect.set(4.5f, 4.5f, 19.5f, 19.5f);
                canvas.drawArc(rect, -40, 290, false, paint);
                path.moveTo(16.5f, 4.5f);
                path.lineTo(19.5f, 8.5f);
                path.lineTo(15, 9.5f);
                canvas.drawPath(path, paint);
                break;
            case "check":
                path.moveTo(5, 12.5f);
                path.lineTo(9.8f, 17.3f);
                path.lineTo(19.2f, 7.2f);
                canvas.drawPath(path, paint);
                break;
            case "chevron_right":
                path.moveTo(9.5f, 6);
                path.lineTo(15.5f, 12);
                path.lineTo(9.5f, 18);
                canvas.drawPath(path, paint);
                break;
            case "compass":
                canvas.drawCircle(12, 12, 8.8f, paint);
                path.moveTo(16.2f, 7.8f);
                path.lineTo(13.8f, 13.8f);
                path.lineTo(7.8f, 16.2f);
                path.lineTo(10.2f, 10.2f);
                path.close();
                canvas.drawPath(path, paint);
                break;
            case "external":
                path.moveTo(14, 4);
                path.lineTo(20, 4);
                path.lineTo(20, 10);
                path.moveTo(10, 14);
                path.lineTo(20, 4);
                path.moveTo(18, 13.5f);
                path.lineTo(18, 19);
                path.lineTo(5, 19);
                path.lineTo(5, 6);
                path.lineTo(10.5f, 6);
                canvas.drawPath(path, paint);
                break;
            case "settings":
                canvas.drawCircle(12, 12, 3.3f, paint);
                canvas.drawCircle(12, 12, 7.2f, paint);
                canvas.drawLine(12, 2.8f, 12, 4.8f, paint);
                canvas.drawLine(12, 19.2f, 12, 21.2f, paint);
                canvas.drawLine(2.8f, 12, 4.8f, 12, paint);
                canvas.drawLine(19.2f, 12, 21.2f, 12, paint);
                canvas.drawLine(5.5f, 5.5f, 6.9f, 6.9f, paint);
                canvas.drawLine(17.1f, 17.1f, 18.5f, 18.5f, paint);
                canvas.drawLine(18.5f, 5.5f, 17.1f, 6.9f, paint);
                canvas.drawLine(6.9f, 17.1f, 5.5f, 18.5f, paint);
                break;
            case "gauge":
                rect.set(3.5f, 5, 20.5f, 22);
                canvas.drawArc(rect, 180, 180, false, paint);
                canvas.drawLine(12, 14.5f, 16.5f, 9.5f, paint);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 14.5f, 1.8f, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "home_fill":
                paint.setStyle(Paint.Style.FILL);
                path.moveTo(12, 3);
                path.lineTo(21, 10.5f);
                path.lineTo(18.5f, 10.5f);
                path.lineTo(18.5f, 20);
                path.lineTo(14.2f, 20);
                path.lineTo(14.2f, 14.5f);
                path.lineTo(9.8f, 14.5f);
                path.lineTo(9.8f, 20);
                path.lineTo(5.5f, 20);
                path.lineTo(5.5f, 10.5f);
                path.lineTo(3, 10.5f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "calendar_fill":
                paint.setStyle(Paint.Style.FILL);
                rect.set(3.5f, 5.5f, 20.5f, 20.5f);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(8, 3.2f, 8, 7, paint);
                canvas.drawLine(16, 3.2f, 16, 7, paint);
                paint.setColor(0xFF0E1016);
                canvas.drawLine(3.5f, 10, 20.5f, 10, paint);
                paint.setColor(iconColor);
                break;
            case "clock_fill":
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 12, 9.2f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(0xFF0E1016);
                path.moveTo(12, 7);
                path.lineTo(12, 12);
                path.lineTo(15.5f, 14);
                canvas.drawPath(path, paint);
                paint.setColor(iconColor);
                break;
            case "collection":
                rect.set(6, 3.5f, 20.5f, 16.5f);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, paint);
                path.moveTo(11.5f, 7.5f);
                path.lineTo(16.2f, 10);
                path.lineTo(11.5f, 12.5f);
                path.close();
                canvas.drawPath(path, paint);
                path.reset();
                path.moveTo(3.5f, 8.5f);
                path.lineTo(3.5f, 18.5f);
                path.quadTo(3.5f, 20.5f, 5.5f, 20.5f);
                path.lineTo(16, 20.5f);
                canvas.drawPath(path, paint);
                break;
            case "collection_fill":
                paint.setStyle(Paint.Style.FILL);
                rect.set(6, 3.5f, 20.5f, 16.5f);
                canvas.drawRoundRect(rect, 2.5f, 2.5f, paint);
                paint.setStyle(Paint.Style.STROKE);
                path.moveTo(3.5f, 8.5f);
                path.lineTo(3.5f, 18.5f);
                path.quadTo(3.5f, 20.5f, 5.5f, 20.5f);
                path.lineTo(16, 20.5f);
                canvas.drawPath(path, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF0E1016);
                path.reset();
                path.moveTo(11.5f, 7.2f);
                path.lineTo(16.4f, 10);
                path.lineTo(11.5f, 12.8f);
                path.close();
                canvas.drawPath(path, paint);
                paint.setColor(iconColor);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "settings_fill":
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(12, 12, 7.4f, paint);
                paint.setStyle(Paint.Style.STROKE);
                canvas.drawLine(12, 2.5f, 12, 5.0f, paint);
                canvas.drawLine(12, 19.0f, 12, 21.5f, paint);
                canvas.drawLine(2.5f, 12, 5.0f, 12, paint);
                canvas.drawLine(19.0f, 12, 21.5f, 12, paint);
                canvas.drawLine(5.2f, 5.2f, 7.1f, 7.1f, paint);
                canvas.drawLine(16.9f, 16.9f, 18.8f, 18.8f, paint);
                canvas.drawLine(18.8f, 5.2f, 16.9f, 7.1f, paint);
                canvas.drawLine(7.1f, 16.9f, 5.2f, 18.8f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xFF0E1016);
                canvas.drawCircle(12, 12, 3.0f, paint);
                paint.setColor(iconColor);
                paint.setStyle(Paint.Style.STROKE);
                break;
            case "eye":
                path.moveTo(2.5f, 12);
                path.quadTo(12, 4.5f, 21.5f, 12);
                path.quadTo(12, 19.5f, 2.5f, 12);
                path.close();
                canvas.drawPath(path, paint);
                canvas.drawCircle(12, 12, 2.8f, paint);
                break;
            case "plus":
                canvas.drawLine(12, 5, 12, 19, paint);
                canvas.drawLine(5, 12, 19, 12, paint);
                break;
            case "sparkles":
            default:
                path.moveTo(12, 3);
                path.lineTo(14.3f, 9.7f);
                path.lineTo(21, 12);
                path.lineTo(14.3f, 14.3f);
                path.lineTo(12, 21);
                path.lineTo(9.7f, 14.3f);
                path.lineTo(3, 12);
                path.lineTo(9.7f, 9.7f);
                path.close();
                canvas.drawPath(path, paint);
                break;
        }
        canvas.restore();
    }
}
