package com.yagay.common.media;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Image transform, OCR engine abstraction and MediaProjection one-shot capture helpers. */
public final class YHostedMediaTools {
    public record OcrBlock(String text, Rect bounds, float confidence) {}
    public record OcrResult(String text, List<OcrBlock> blocks, String engineId) {
        public OcrResult { blocks = blocks == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(blocks)); }
    }

    public interface OcrEngine {
        String id();
        boolean ready();
        default void prepare(Context context, java.util.function.IntConsumer progress) throws IOException {}
        default void release() throws IOException {}
        OcrResult recognize(Bitmap bitmap) throws IOException;
    }

    public static final class OcrRegistry {
        private static final Map<String, OcrEngine> ENGINES = new ConcurrentHashMap<>();

        private OcrRegistry() {}

        public static void register(OcrEngine engine) {
            if (engine == null || engine.id() == null || engine.id().trim().isEmpty()) throw new IllegalArgumentException("engine");
            ENGINES.put(engine.id(), engine);
        }

        public static void unregister(String id) {
            OcrEngine engine = ENGINES.remove(id);
            if (engine != null) try { engine.release(); } catch (IOException ignored) {}
        }

        public static List<OcrEngine> engines() {
            return Collections.unmodifiableList(new ArrayList<>(ENGINES.values()));
        }

        public static OcrResult recognize(String id, Bitmap bitmap) throws IOException {
            OcrEngine engine = ENGINES.get(id);
            if (engine == null) throw new IOException("OCR engine not registered");
            if (!engine.ready()) throw new IOException("OCR engine not ready");
            return engine.recognize(bitmap);
        }

        public static OcrResult recognizeFirst(Bitmap bitmap) throws IOException {
            for (OcrEngine engine : ENGINES.values()) if (engine.ready()) return engine.recognize(bitmap);
            throw new IOException("No OCR engine ready");
        }

        public static void clear() {
            for (String id : new ArrayList<>(ENGINES.keySet())) unregister(id);
        }
    }

    private YHostedMediaTools() {}

    public static Bitmap decode(byte[] data, int maxDimension) {
        if (data == null || data.length == 0) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        int sample = 1;
        if (maxDimension > 0) {
            int largest = Math.max(bounds.outWidth, bounds.outHeight);
            while (largest / sample > maxDimension * 2) sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        Bitmap decoded = BitmapFactory.decodeByteArray(data, 0, data.length, options);
        return scaleToFit(decoded, maxDimension);
    }

    public static Bitmap scaleToFit(Bitmap source, int maxDimension) {
        if (source == null || maxDimension <= 0) return source;
        int largest = Math.max(source.getWidth(), source.getHeight());
        if (largest <= maxDimension) return source;
        float factor = (float) maxDimension / largest;
        Bitmap scaled = Bitmap.createScaledBitmap(source, Math.max(1, Math.round(source.getWidth() * factor)),
                Math.max(1, Math.round(source.getHeight() * factor)), true);
        if (scaled != source) source.recycle();
        return scaled;
    }

    public static Bitmap crop(Bitmap source, Rect region) {
        if (source == null || region == null) return source;
        int left = Math.max(0, region.left), top = Math.max(0, region.top);
        int right = Math.min(source.getWidth(), region.right), bottom = Math.min(source.getHeight(), region.bottom);
        if (right <= left || bottom <= top) throw new IllegalArgumentException("empty crop region");
        return Bitmap.createBitmap(source, left, top, right - left, bottom - top);
    }

    public static Bitmap rotate(Bitmap source, float degrees) {
        if (source == null || degrees % 360f == 0f) return source;
        Matrix matrix = new Matrix();
        matrix.postRotate(degrees);
        Bitmap rotated = Bitmap.createBitmap(source, 0, 0, source.getWidth(), source.getHeight(), matrix, true);
        if (rotated != source) source.recycle();
        return rotated;
    }

    public static byte[] compress(Bitmap bitmap, Bitmap.CompressFormat format, int quality) throws IOException {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!bitmap.compress(format, Math.max(0, Math.min(100, quality)), out)) throw new IOException("encode failed");
            return out.toByteArray();
        }
    }

    public static Intent screenCaptureIntent(Context context) {
        MediaProjectionManager manager = context.getSystemService(MediaProjectionManager.class);
        if (manager == null) throw new IllegalStateException("MediaProjection unavailable");
        return manager.createScreenCaptureIntent();
    }

    /** True when the host must run a foreground service of type mediaProjection before capture (Android 14+). */
    public static boolean requiresForegroundService() {
        return android.os.Build.VERSION.SDK_INT >= 34;
    }

    /**
     * Captures one frame from a previously granted MediaProjection consent result.
     * Call off the main thread; the projection and virtual display are always released.
     * On Android 14+ the host must start a foreground service with type mediaProjection before
     * requesting the projection; use {@link #captureScreen(Context, int, Intent, int, Runnable)} to do so.
     */
    public static Bitmap captureScreen(Context context, int resultCode, Intent consentData, int maxWidth) throws IOException {
        return captureScreen(context, resultCode, consentData, maxWidth, null);
    }

    /**
     * Captures one frame. {@code startForegroundService} runs before getMediaProjection so the host can
     * start its mediaProjection foreground service and notification on Android 14+.
     */
    public static Bitmap captureScreen(Context context, int resultCode, Intent consentData, int maxWidth,
                                       Runnable startForegroundService) throws IOException {
        if (resultCode != android.app.Activity.RESULT_OK || consentData == null) throw new IOException("screen capture not authorized");
        MediaProjectionManager manager = context.getSystemService(MediaProjectionManager.class);
        if (manager == null) throw new IllegalStateException("MediaProjection unavailable");
        Handler handler = new Handler(Looper.getMainLooper());
        MediaProjection projection = null;
        MediaProjection.Callback projectionCallback = null;
        try {
            if (startForegroundService != null) startForegroundService.run();
            projection = manager.getMediaProjection(resultCode, consentData);
            if (projection == null) throw new IOException("MediaProjection unavailable");
            projectionCallback = new MediaProjection.Callback() {};
            projection.registerCallback(projectionCallback, handler);
        } catch (SecurityException denied) {
            if (projection != null) try { projection.stop(); } catch (RuntimeException ignored) {}
            throw new IOException("MediaProjection denied; Android 14+ requires a running mediaProjection foreground service", denied);
        } catch (RuntimeException error) {
            if (projection != null) try { projection.stop(); } catch (RuntimeException ignored) {}
            throw new IOException("MediaProjection unavailable", error);
        }
        android.util.DisplayMetrics metrics = context.getResources().getDisplayMetrics();
        int width = Math.max(1, metrics.widthPixels);
        int height = Math.max(1, metrics.heightPixels);
        if (maxWidth > 0 && width > maxWidth) {
            height = Math.max(1, Math.round(height * (float) maxWidth / width));
            width = maxWidth;
        }
        int density = Math.max(1, metrics.densityDpi);
        ImageReader reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<Bitmap> frame = new AtomicReference<>();
        reader.setOnImageAvailableListener(source -> {
            try (Image image = source.acquireLatestImage()) {
                if (image != null) frame.compareAndSet(null, imageToBitmap(image));
            } catch (RuntimeException ignored) {
            } finally { latch.countDown(); }
        }, handler);
        VirtualDisplay display = null;
        try {
            try {
                display = projection.createVirtualDisplay("ycommon-capture", width, height, density,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
            } catch (SecurityException denied) {
                throw new IOException("MediaProjection foreground service required", denied);
            }
            if (!latch.await(4, TimeUnit.SECONDS)) throw new IOException("screen capture timed out");
            Bitmap result = frame.get();
            if (result == null) throw new IOException("screen capture failed");
            return result;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            throw new IOException("screen capture interrupted", error);
        } finally {
            if (display != null) display.release();
            reader.close();
            if (projectionCallback != null) try { projection.unregisterCallback(projectionCallback); } catch (RuntimeException ignored) {}
            try { projection.stop(); } catch (RuntimeException ignored) {}
        }
    }

    private static Bitmap imageToBitmap(Image image) {
        Image.Plane[] planes = image.getPlanes();
        if (planes.length == 0) throw new IllegalStateException("empty image");
        ByteBuffer buffer = planes[0].getBuffer();
        int pixelStride = planes[0].getPixelStride();
        int rowStride = planes[0].getRowStride();
        int rowPadding = rowStride - pixelStride * image.getWidth();
        Bitmap padded = Bitmap.createBitmap(image.getWidth() + rowPadding / pixelStride, image.getHeight(), Bitmap.Config.ARGB_8888);
        padded.copyPixelsFromBuffer(buffer);
        Bitmap cropped = Bitmap.createBitmap(padded, 0, 0, image.getWidth(), image.getHeight());
        if (cropped != padded) padded.recycle();
        return cropped;
    }

    public static String sha256(File file) throws IOException {
        try {
            java.security.MessageDigest digest = java.security.MessageDigest.getInstance("SHA-256");
            try (java.io.InputStream in = new java.io.FileInputStream(file)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) digest.update(buffer, 0, n);
            }
            StringBuilder hex = new StringBuilder();
            for (byte b : digest.digest()) hex.append(String.format(java.util.Locale.US, "%02x", b & 0xff));
            return hex.toString();
        } catch (java.security.NoSuchAlgorithmException error) {
            throw new IOException("SHA-256 unavailable", error);
        }
    }

    public static boolean verifyModel(File file, String expectedSha256) throws IOException {
        if (file == null || !file.isFile() || expectedSha256 == null || expectedSha256.trim().isEmpty()) return false;
        return sha256(file).equalsIgnoreCase(expectedSha256.trim());
    }

    public static void deleteModel(File file) {
        if (file != null && file.isFile()) file.delete();
    }

    /** Downloads an OCR model with progress reporting and optional SHA-256 verification. */
    public static void downloadModel(String url, File destination, String expectedSha256, java.util.function.IntConsumer progress) throws IOException {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) throw new IOException("HTTP URL required");
        if (destination == null) throw new IOException("destination");
        File parent = destination.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) throw new IOException("model directory unavailable");
        File temp = File.createTempFile("ycommon-model-", ".part", parent == null ? new File(".") : parent);
        try {
            java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(true);
            try {
                if (connection.getResponseCode() / 100 != 2) throw new IOException("model HTTP " + connection.getResponseCode());
                long total = connection.getContentLengthLong();
                long copied = 0;
                try (java.io.InputStream in = connection.getInputStream(); java.io.FileOutputStream out = new java.io.FileOutputStream(temp)) {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        out.write(buffer, 0, n);
                        copied += n;
                        if (progress != null && total > 0) progress.accept((int) Math.min(100, copied * 100 / total));
                    }
                    out.getFD().sync();
                }
            } finally { connection.disconnect(); }
            if (expectedSha256 != null && !expectedSha256.trim().isEmpty() && !verifyModel(temp, expectedSha256))
                throw new IOException("model checksum mismatch");
            if (destination.exists() && !destination.delete()) throw new IOException("cannot replace model");
            if (!temp.renameTo(destination)) throw new IOException("cannot install model");
            if (progress != null) progress.accept(100);
        } finally {
            if (temp.exists()) temp.delete();
        }
    }
}
