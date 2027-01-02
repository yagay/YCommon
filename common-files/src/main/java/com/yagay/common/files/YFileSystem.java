package com.yagay.common.files;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Unified, bounded file-system adapter. Implementations validate paths and never follow traversal. */
public interface YFileSystem extends AutoCloseable {
    String scheme();

    YFileEntry stat(String path) throws IOException;

    List<YFileEntry> list(String path) throws IOException;

    InputStream openRead(String path) throws IOException;

    OutputStream openWrite(String path, boolean append) throws IOException;

    boolean delete(String path, boolean recursive) throws IOException;

    boolean mkdirs(String path) throws IOException;

    boolean rename(String path, String newName) throws IOException;

    default boolean exists(String path) {
        try {
            stat(path);
            return true;
        } catch (IOException missing) {
            return false;
        }
    }

    default byte[] readAll(String path, int maxBytes) throws IOException {
        if (maxBytes < 1 || maxBytes > 64 * 1024 * 1024) throw new IllegalArgumentException("read limit");
        try (InputStream in = openRead(path); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[65536];
            int n, total = 0;
            while ((n = in.read(buffer)) != -1) {
                if (n > maxBytes - total) throw new IOException("read limit");
                out.write(buffer, 0, n);
                total += n;
            }
            return out.toByteArray();
        }
    }

    default void writeAll(String path, byte[] data) throws IOException {
        if (data == null) throw new IllegalArgumentException("data");
        try (OutputStream out = openWrite(path, false)) { out.write(data); }
    }

    @Override default void close() {}
}
