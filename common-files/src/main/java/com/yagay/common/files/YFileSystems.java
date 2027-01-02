package com.yagay.common.files;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Scheme registry and cross-adapter operations. Local and archive providers are built in;
 * SAF, root and remote providers are registered explicitly by the app with its own credentials. */
public final class YFileSystems {
    private static final Map<String, YFileProvider> PROVIDERS = new LinkedHashMap<>();
    private static final int COPY_BUFFER = 65536;

    static {
        register(YLocalFileSystem.provider());
        register(YArchiveFileSystem.provider());
    }

    private YFileSystems() {}

    public static synchronized void register(YFileProvider provider) {
        Objects.requireNonNull(provider);
        String scheme = provider.scheme();
        if (scheme == null || !scheme.matches("[a-z][a-z0-9+.-]{0,31}"))
            throw new IllegalArgumentException("scheme");
        PROVIDERS.put(scheme, provider);
    }

    public static synchronized void unregister(String scheme) {
        if (scheme != null) PROVIDERS.remove(scheme.toLowerCase(Locale.ROOT));
    }

    public static synchronized List<String> schemes() {
        return Collections.unmodifiableList(new ArrayList<>(PROVIDERS.keySet()));
    }

    public static synchronized boolean supports(String uri) {
        try { return PROVIDERS.containsKey(YFilePath.parse(uri).scheme()); }
        catch (IllegalArgumentException invalid) { return false; }
    }

    public static YFileSystem open(String uri) throws IOException {
        YFilePath parsed = YFilePath.parse(uri);
        YFileProvider provider;
        synchronized (YFileSystems.class) { provider = PROVIDERS.get(parsed.scheme()); }
        if (provider == null) throw new IOException("unsupported file scheme: " + parsed.scheme());
        YFileSystem system = provider.open(parsed.toUriString());
        if (system == null) throw new IOException("file provider unavailable");
        return system;
    }

    public static byte[] readAll(String uri, int maxBytes) throws IOException {
        YFilePath parsed = YFilePath.parse(uri);
        try (YFileSystem system = open(parsed.scheme() + "://" + parsed.authority())) {
            return system.readAll(filePath(uri, parsed), maxBytes);
        }
    }

    public static void writeAll(String uri, byte[] data) throws IOException {
        YFilePath parsed = YFilePath.parse(uri);
        try (YFileSystem system = open(parsed.scheme() + "://" + parsed.authority())) {
            system.writeAll(filePath(uri, parsed), data);
        }
    }

    // Preserve the explicit absolute file URI for confined local providers.
    private static String filePath(String input, YFilePath parsed) {
        return "file".equals(parsed.scheme()) && input.trim().startsWith("file://")
            ? input.trim() : parsed.path();
    }

    public static long copy(YFileSystem source, String sourcePath, YFileSystem target, String targetPath,
                            boolean overwrite, long maxBytes) throws IOException {
        if (source == null || target == null) throw new IllegalArgumentException("file system");
        if (maxBytes < 0) throw new IllegalArgumentException("max bytes");
        if (!overwrite && target.exists(targetPath)) throw new IOException("target exists");
        long total = 0;
        try (InputStream in = source.openRead(sourcePath); OutputStream out = target.openWrite(targetPath, false)) {
            byte[] buffer = new byte[COPY_BUFFER];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (maxBytes > 0 && total > maxBytes) throw new IOException("copy size limit");
                out.write(buffer, 0, n);
            }
        }
        return total;
    }

    public static long move(YFileSystem source, String sourcePath, YFileSystem target, String targetPath,
                            boolean overwrite, long maxBytes) throws IOException {
        long copied = copy(source, sourcePath, target, targetPath, overwrite, maxBytes);
        if (!source.delete(sourcePath, false)) throw new IOException("source delete failed after copy");
        return copied;
    }

    public static String hash(YFileSystem source, String path, String algorithm, long maxBytes) throws IOException {
        String name = algorithm == null || algorithm.trim().isEmpty() ? "SHA-256" : algorithm.trim().toUpperCase(Locale.ROOT);
        MessageDigest digest;
        try { digest = MessageDigest.getInstance(name); }
        catch (NoSuchAlgorithmException unavailable) { throw new IOException("digest unavailable", unavailable); }
        long total = 0;
        try (InputStream in = source.openRead(path)) {
            byte[] buffer = new byte[COPY_BUFFER];
            int n;
            while ((n = in.read(buffer)) != -1) {
                total += n;
                if (maxBytes > 0 && total > maxBytes) throw new IOException("hash size limit");
                digest.update(buffer, 0, n);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format(Locale.US, "%02x", b & 0xff));
        return hex.toString();
    }
}
