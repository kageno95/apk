package com.shadowtools.app;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.ExifInterface;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * Pure native on-device HD enhancer for the Enchanted feature (inspired by hd.js).
 * Supports Photo 2x HD, 4x Ultra, and V2 Crisp with lossless PNG or high-Q JPEG saving.
 */
public final class ImageEnhancer {
    public static final int MODE_2X = 1;
    public static final int MODE_4X = 2;
    public static final int MODE_V2 = 3;

    public static class EnhanceResult {
        public Bitmap original;
        public Bitmap enhanced;
        public int srcW, srcH, outW, outH;
        public long srcBytes, outBytes;
        public byte[] encoded;
        public boolean asPng;
    }

    public static class VideoMeta {
        public int width, height, fps;
        public long durationMs, sizeBytes;
    }

    private ImageEnhancer() {}

    public static EnhanceResult enhancePhoto(Context ctx, Uri uri, int mode, boolean asPng) throws Exception {
        ContentResolver cr = ctx.getContentResolver();
        byte[] raw = readAll(cr.openInputStream(uri));
        if (raw == null || raw.length == 0) throw new Exception("Gagal membaca file foto.");
        if (raw.length > 25 * 1024 * 1024) throw new Exception("Foto terlalu besar (>25 MB).");

        Bitmap src = BitmapFactory.decodeByteArray(raw, 0, raw.length);
        if (src == null) throw new Exception("Format foto tidak didukung.");
        src = applyExifRotation(ctx, uri, src);

        int srcW = src.getWidth(), srcH = src.getHeight();
        int maxSide = 2560; // safe OOM ceiling for native Canvas + sharpen pass
        float targetScale = mode == MODE_4X ? 4f : (mode == MODE_V2 ? 1.5f : 2f);
        float k = Math.min(targetScale, maxSide / (float) Math.max(srcW, srcH));
        k = Math.max(1f, k);
        int outW = Math.max(2, Math.round(srcW * k) & ~1);
        int outH = Math.max(2, Math.round(srcH * k) & ~1);

        // Step 1: High-quality filtered upscale
        Bitmap up = Bitmap.createScaledBitmap(src, outW, outH, true);

        // Step 2: Tone / Contrast / Saturation tuning (matches eq=contrast:saturation in hd.js)
        float contrast = mode == MODE_4X ? 1.07f : (mode == MODE_V2 ? 1.11f : 1.04f);
        float sat = mode == MODE_4X ? 1.10f : (mode == MODE_V2 ? 1.16f : 1.07f);
        float brightness = mode == MODE_V2 ? 4f : 2f;
        Bitmap toned = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(toned);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        ColorMatrix cm = new ColorMatrix();
        cm.setSaturation(sat);
        float t = (-0.5f * contrast + 0.5f) * 255f + brightness;
        cm.postConcat(new ColorMatrix(new float[]{
                contrast, 0, 0, 0, t,
                0, contrast, 0, 0, t,
                0, 0, contrast, 0, t,
                0, 0, 0, 1, 0
        }));
        p.setColorFilter(new ColorMatrixColorFilter(cm));
        c.drawBitmap(up, 0, 0, p);
        if (up != src) up.recycle();

        // Step 3: Fast unsharp-mask sharpen pass (stronger for 4x / V2)
        float amount = mode == MODE_4X ? 0.58f : (mode == MODE_V2 ? 0.72f : 0.40f);
        Bitmap out = unsharp(toned, amount);
        toned.recycle();

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        out.compress(asPng ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, asPng ? 100 : 95, bos);

        EnhanceResult r = new EnhanceResult();
        r.original = shrinkPreview(src, 900);
        r.enhanced = shrinkPreview(out, 900);
        r.srcW = srcW; r.srcH = srcH;
        r.outW = outW; r.outH = outH;
        r.srcBytes = raw.length;
        r.encoded = bos.toByteArray();
        r.outBytes = r.encoded.length;
        r.asPng = asPng;
        if (r.original != src) src.recycle();
        if (r.enhanced != out) out.recycle();
        return r;
    }

    public static String saveToGallery(Context ctx, EnhanceResult r) throws Exception {
        String ext = r.asPng ? "png" : "jpg";
        String mime = r.asPng ? "image/png" : "image/jpeg";
        String name = "ShadowHD_" + System.currentTimeMillis() + "." + ext;

        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            cv.put(MediaStore.Images.Media.MIME_TYPE, mime);
            cv.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ShadowTools");
            Uri outUri = ctx.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
            if (outUri == null) throw new Exception("Gagal membuat file di Galeri.");
            try (OutputStream os = ctx.getContentResolver().openOutputStream(outUri)) {
                os.write(r.encoded);
            }
            StorageManagerHelper.recordSavedMedia(
                    ctx, name, "Enchanted HD · " + name, "enchanted", mime,
                    Environment.DIRECTORY_PICTURES + "/ShadowTools/" + name,
                    outUri.toString(), r.encoded != null ? r.encoded.length : 0L
            );
            return "Pictures/ShadowTools/" + name;
        } else {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "ShadowTools");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, name);
            try (FileOutputStream fos = new FileOutputStream(f)) {
                fos.write(r.encoded);
            }
            StorageManagerHelper.recordSavedMedia(
                    ctx, name, "Enchanted HD · " + name, "enchanted", mime,
                    f.getAbsolutePath(), "", r.encoded != null ? r.encoded.length : f.length()
            );
            return f.getAbsolutePath();
        }
    }

    public static VideoMeta probeVideo(Context ctx, Uri uri) {
        VideoMeta m = new VideoMeta();
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(ctx, uri);
            m.width = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
            m.height = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
            m.durationMs = parseLong(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            m.fps = parseInt(mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE));
        } catch (Exception ignored) {
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is != null) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = is.read(buf)) != -1) m.sizeBytes += n;
            }
        } catch (Exception ignored) {}
        return m;
    }

    private static Bitmap unsharp(Bitmap src, float amount) {
        int w = src.getWidth(), h = src.getHeight();
        int[] in = new int[w * h];
        int[] out = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        System.arraycopy(in, 0, out, 0, in.length);

        for (int y = 1; y < h - 1; y++) {
            int row = y * w;
            for (int x = 1; x < w - 1; x++) {
                int i = row + x;
                int c = in[i];
                int n = in[i - w], s = in[i + w], l = in[i - 1], r = in[i + 1];
                int rr = sharpenCh((c >> 16) & 255, (n >> 16) & 255, (s >> 16) & 255, (l >> 16) & 255, (r >> 16) & 255, amount);
                int gg = sharpenCh((c >> 8) & 255, (n >> 8) & 255, (s >> 8) & 255, (l >> 8) & 255, (r >> 8) & 255, amount);
                int bb = sharpenCh(c & 255, n & 255, s & 255, l & 255, r & 255, amount);
                out[i] = (c & 0xFF000000) | (rr << 16) | (gg << 8) | bb;
            }
        }
        Bitmap res = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        res.setPixels(out, 0, w, 0, 0, w, h);
        return res;
    }

    private static int sharpenCh(int c, int n, int s, int l, int r, float amount) {
        int avg = (n + s + l + r) >> 2;
        int v = Math.round(c + (c - avg) * amount);
        return Math.max(0, Math.min(255, v));
    }

    private static Bitmap applyExifRotation(Context ctx, Uri uri, Bitmap bmp) {
        if (Build.VERSION.SDK_INT < 24) return bmp;
        try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
            if (is == null) return bmp;
            int o = new ExifInterface(is).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
            int deg = o == ExifInterface.ORIENTATION_ROTATE_90 ? 90
                    : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
            if (deg == 0) return bmp;
            Matrix mx = new Matrix();
            mx.postRotate(deg);
            Bitmap rot = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), mx, true);
            if (rot != bmp) bmp.recycle();
            return rot;
        } catch (Exception e) {
            return bmp;
        }
    }

    private static Bitmap shrinkPreview(Bitmap src, int maxDim) {
        int m = Math.max(src.getWidth(), src.getHeight());
        if (m <= maxDim) return src;
        float k = maxDim / (float) m;
        return Bitmap.createScaledBitmap(src, Math.round(src.getWidth() * k), Math.round(src.getHeight() * k), true);
    }

    private static byte[] readAll(InputStream is) throws Exception {
        if (is == null) return null;
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return bos.toByteArray();
        }
    }

    public static String fmtBytes(long n) {
        if (n < 1024) return n + " B";
        if (n < 1024 * 1024) return String.format(Locale.US, "%.1f KB", n / 1024f);
        return String.format(Locale.US, "%.2f MB", n / (1024f * 1024f));
    }

    public static String fmtDur(long ms) {
        long s = Math.max(0, Math.round(ms / 1000.0));
        return s >= 60 ? (s / 60) + "m " + (s % 60) + "s" : s + "s";
    }

    private static int parseInt(String s) { try { return Integer.parseInt(s); } catch (Exception e) { return 0; } }
    private static long parseLong(String s) { try { return Long.parseLong(s); } catch (Exception e) { return 0L; } }
}
