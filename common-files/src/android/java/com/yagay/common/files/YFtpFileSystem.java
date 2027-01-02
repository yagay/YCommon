package com.yagay.common.files;

import com.yagay.common.services.hosted.YHostedFtp;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** FTP/FTPS file-system adapter over YHostedFtp. Paths are relative to the configured base path. */
public final class YFtpFileSystem implements YFileSystem {
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private final YHostedFtp client;
    private final String basePath;

    public YFtpFileSystem(YHostedFtp client, String basePath) {
        if (client == null) throw new IllegalArgumentException("client");
        this.client = client;
        String normalized = basePath == null || basePath.trim().isEmpty() ? "/" : YFilePath.normalize(basePath);
        this.basePath = "/".equals(normalized) ? "" : normalized;
    }

    @Override public String scheme() { return "ftp"; }

    private String full(String path) {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return basePath.isEmpty() ? "/" : basePath;
        return basePath + normalized;
    }

    private String relative(String path) {
        String normalized = YFilePath.normalize(path);
        if (basePath.isEmpty()) return normalized;
        if (normalized.equals(basePath)) return "/";
        if (normalized.startsWith(basePath + "/")) return normalized.substring(basePath.length());
        return normalized;
    }

    @Override public YFileEntry stat(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return new YFileEntry("/", "", -1, 0, true, "inode/directory");
        String parent = normalized.substring(0, normalized.lastIndexOf('/'));
        String name = normalized.substring(normalized.lastIndexOf('/') + 1);
        for (YHostedFtp.Entry entry : client.list(full(parent))) {
            if (name.equals(entry.name())) {
                return new YFileEntry(normalized, name, entry.directory() ? -1 : entry.bytes(), 0,
                    entry.directory(), entry.directory() ? "inode/directory" : "application/octet-stream");
            }
        }
        throw new IOException("FTP entry not found");
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        List<YFileEntry> out = new ArrayList<>();
        for (YHostedFtp.Entry entry : client.list(full(normalized))) {
            String name = entry.name();
            if (name == null || name.isEmpty()) continue;
            String child = "/".equals(normalized) ? "/" + name : normalized + "/" + name;
            out.add(new YFileEntry(child, name, entry.directory() ? -1 : entry.bytes(), 0,
                entry.directory(), entry.directory() ? "inode/directory" : "application/octet-stream"));
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed().thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        return new ByteArrayInputStream(client.get(full(path), MAX_BYTES));
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        if (append) throw new IOException("FTP append unsupported");
        final String target = full(path);
        return new ByteArrayOutputStream() {
            private boolean closed;
            @Override public void close() throws IOException {
                if (closed) return;
                closed = true;
                if (size() > MAX_BYTES) throw new IOException("FTP write limit");
                client.put(target, toByteArray());
            }
        };
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) throw new IOException("cannot delete FTP root");
        if (recursive) {
            YFileEntry entry = stat(normalized);
            if (entry.directory()) for (YFileEntry child : list(normalized)) delete(child.path(), true);
        }
        client.delete(full(normalized));
        return true;
    }

    @Override public boolean mkdirs(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return true;
        String current = "/";
        for (String segment : normalized.substring(1).split("/")) {
            current = "/".equals(current) ? "/" + segment : current + "/" + segment;
            try { client.mkdir(full(current)); }
            catch (IOException error) {
                if (!exists(current)) throw error;
            }
        }
        return true;
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) throw new IOException("cannot rename FTP root");
        if (newName == null || newName.trim().isEmpty() || newName.contains("/") || newName.contains("\\")
            || ".".equals(newName) || "..".equals(newName)) throw new IllegalArgumentException("invalid name");
        String parent = normalized.substring(0, normalized.lastIndexOf('/'));
        String target = ("/".equals(parent) ? "/" : parent + "/") + newName;
        client.rename(full(normalized), full(target));
        return true;
    }
}
