package com.yagay.common.media;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntConsumer;

/** App-level media helper facade: image decode/transform/compress, MediaProjection capture,
 * OCR engine registry and bounded model download/checksum helpers. Hosted plugins can keep using
 * YHostedMediaTools; ordinary apps use this class without hosted capability plumbing. */
public final class YMediaTools {
    public record OcrBlock(String text, Rect bounds, float confidence) {}

    public record OcrResult(String text, List<OcrBlock> blocks, String engineId) {
        public OcrResult {
            blocks = blocks == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(blocks));
        }
    }

    public interface OcrEngine {
        String id();
        boolean ready();
        default void prepare(Context context, IntConsumer progress) throws IOException {}
        default void release() throws IOException {}
        OcrResult recognize(Bitmap bitmap) throws IOException;
    }

    public static final class OcrRegistry {
        private static final Map<String, OcrEngine> ENGINES = new ConcurrentHashMap<>();

        private OcrRegistry() {}

        public static void register(OcrEngine engine) {
            if (engine == null || engine.id() == null || engine.id().trim().isEmpty()) throw new IllegalArgumentException("engine");
            if (engine.id().length() > 64) throw new IllegalArgumentException("engine id");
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

    private YMediaTools() {}

    public static Bitmap decode(byte[] data, int maxDimension) {
        return YHostedMediaTools.decode(data, maxDimension);
    }

    public static Bitmap scaleToFit(Bitmap source, int maxDimension) {
        return YHostedMediaTools.scaleToFit(source, maxDimension);
    }

    public static Bitmap crop(Bitmap source, Rect region) {
        return YHostedMediaTools.crop(source, region);
    }

    public static Bitmap rotate(Bitmap source, float degrees) {
        return YHostedMediaTools.rotate(source, degrees);
    }

    public static byte[] compress(Bitmap bitmap, Bitmap.CompressFormat format, int quality) throws IOException {
        return YHostedMediaTools.compress(bitmap, format, quality);
    }

    public static Intent screenCaptureIntent(Context context) {
        return YHostedMediaTools.screenCaptureIntent(context);
    }

    public static boolean requiresForegroundService() {
        return YHostedMediaTools.requiresForegroundService();
    }

    public static Bitmap captureScreen(Context context, int resultCode, Intent consentData, int maxWidth) throws IOException {
        return YHostedMediaTools.captureScreen(context, resultCode, consentData, maxWidth);
    }

    public static Bitmap captureScreen(Context context, int resultCode, Intent consentData, int maxWidth,
                                       Runnable startForegroundService) throws IOException {
        return YHostedMediaTools.captureScreen(context, resultCode, consentData, maxWidth, startForegroundService);
    }

    public static String sha256(File file) throws IOException {
        return YHostedMediaTools.sha256(file);
    }

    public static boolean verifyModel(File file, String expectedSha256) throws IOException {
        return YHostedMediaTools.verifyModel(file, expectedSha256);
    }

    public static void deleteModel(File file) {
        YHostedMediaTools.deleteModel(file);
    }

    public static void downloadModel(String url, File destination, String expectedSha256, IntConsumer progress) throws IOException {
        YHostedMediaTools.downloadModel(url, destination, expectedSha256, progress);
    }
}
