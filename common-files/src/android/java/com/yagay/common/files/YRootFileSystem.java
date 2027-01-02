package com.yagay.common.files;

import com.yagay.common.sdk.privilege.YRootShell;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Root-backed filesystem adapter using the app-owned YRootShell runner. Commands are
 * single-quoted, bounded and never accept user shell syntax; callers must obtain explicit
 * user confirmation and keep a command/path allowlist at the feature boundary. */
public final class YRootFileSystem implements YFileSystem {
    private static final int MAX_LIST = 2000;
    private static final int MAX_READ_BYTES = 1024 * 1024;
    private static final int MAX_WRITE_BYTES = 1024 * 1024;
    private static final int WRITE_CHUNK_BYTES = 2048;
    private final YRootShell shell;
    private final boolean ownsShell;

    public YRootFileSystem() {
        this(new YRootShell(), true);
    }

    public YRootFileSystem(YRootShell shell) {
        this(shell, false);
    }

    public YRootFileSystem(YRootShell shell, boolean ownsShell) {
        if (shell == null) throw new IllegalArgumentException("shell");
        this.shell = shell;
        this.ownsShell = ownsShell;
    }

    @Override public String scheme() { return "root"; }

    private static String normalizePath(String path) {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("path required");
        String raw = path.trim();
        if (raw.startsWith("root://")) {
            int slash = raw.indexOf('/', "root://".length());
            raw = slash < 0 ? "/" : raw.substring(slash);
        }
        String normalized = YFilePath.normalize(raw);
        if (normalized.indexOf('\0') >= 0 || normalized.indexOf('\n') >= 0 || normalized.indexOf('\r') >= 0)
            throw new IllegalArgumentException("invalid path");
        return normalized;
    }

    private static String quote(String value) {
        if (value.indexOf('\0') >= 0 || value.indexOf('\n') >= 0 || value.indexOf('\r') >= 0)
            throw new IllegalArgumentException("invalid command argument");
        return "'" + value.replace("'", "'\\''") + "'";
    }

    private YRootShell.Result run(String command, int limit) throws IOException {
        YRootShell.Result result = shell.execute(command, 15, limit, false);
        if (!result.ok()) throw new IOException("root command failed: " + result.status());
        if (result.truncated()) throw new IOException("root output truncated");
        return result;
    }

    private YFileEntry parseStat(String path, String output) throws IOException {
        String[] parts = output.trim().split("\\|", 3);
        if (parts.length < 3) throw new IOException("stat unavailable");
        try {
            long size = Long.parseLong(parts[0].trim());
            long modified = Long.parseLong(parts[1].trim()) * 1000L;
            boolean directory = parts[2].trim().toLowerCase(java.util.Locale.ROOT).contains("dir");
            String normalized = normalizePath(path);
            String name = "/".equals(normalized) ? "" : normalized.substring(normalized.lastIndexOf('/') + 1);
            return new YFileEntry(normalized, name, directory ? -1 : size, modified, directory,
                directory ? "inode/directory" : "application/octet-stream");
        } catch (NumberFormatException invalid) {
            throw new IOException("stat unavailable", invalid);
        }
    }

    @Override public YFileEntry stat(String path) throws IOException {
        String normalized = normalizePath(path);
        YRootShell.Result result = run("stat -c '%s|%Y|%F' -- " + quote(normalized), 8192);
        return parseStat(normalized, result.output());
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        String normalized = normalizePath(path);
        YFileEntry self = stat(normalized);
        if (!self.directory()) throw new IOException("not a directory");
        YRootShell.Result result = run("ls -1A -- " + quote(normalized), 256 * 1024);
        List<YFileEntry> out = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String name = line.trim();
            if (name.isEmpty() || ".".equals(name) || "..".equals(name)) continue;
            if (out.size() >= MAX_LIST) throw new IOException("directory entry limit");
            String childPath = "/".equals(normalized) ? "/" + name : normalized + "/" + name;
            try { out.add(stat(childPath)); }
            catch (IOException unavailable) { /* entry disappeared or unreadable; skip */ }
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed().thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        String normalized = normalizePath(path);
        if (stat(normalized).directory()) throw new IOException("not a file");
        YRootShell.Result result = run("base64 -- " + quote(normalized), MAX_READ_BYTES * 2);
        try {
            byte[] data = Base64.getMimeDecoder().decode(result.output());
            if (data.length > MAX_READ_BYTES) throw new IOException("root read limit");
            return new ByteArrayInputStream(data);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("root read decode failed", invalid);
        }
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        String normalized = normalizePath(path);
        if ("/".equals(normalized)) throw new IOException("cannot write root");
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        return new OutputStream() {
            private boolean first = true;
            private boolean closed;
            @Override public void write(int b) throws IOException { write(new byte[]{(byte) b}, 0, 1); }
            @Override public void write(byte[] b, int off, int len) throws IOException {
                if (closed) throw new IOException("stream closed");
                if (buffer.size() + len > MAX_WRITE_BYTES) throw new IOException("root write limit");
                buffer.write(b, off, len);
            }
            @Override public void flush() throws IOException {}
            @Override public void close() throws IOException {
                if (closed) return;
                closed = true;
                byte[] data = buffer.toByteArray();
                boolean firstChunk = true;
                for (int offset = 0; offset < data.length || (data.length == 0 && firstChunk); offset += WRITE_CHUNK_BYTES) {
                    int end = Math.min(data.length, offset + WRITE_CHUNK_BYTES);
                    String encoded = Base64.getEncoder().encodeToString(java.util.Arrays.copyOfRange(data, offset, end));
                    boolean truncate = !append && firstChunk;
                    String redirection = truncate ? ">" : ">>";
                    run("printf '%s' " + quote(encoded) + " | base64 -d " + redirection + " " + quote(normalized), 4096);
                    firstChunk = false;
                    if (data.length == 0) break;
                }
            }
        };
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        String normalized = normalizePath(path);
        if ("/".equals(normalized)) throw new IOException("cannot delete root");
        if (!exists(normalized)) return false;
        run((recursive ? "rm -rf -- " : "rm -- ") + quote(normalized), 4096);
        return true;
    }

    @Override public boolean mkdirs(String path) throws IOException {
        String normalized = normalizePath(path);
        if ("/".equals(normalized)) return true;
        run("mkdir -p -- " + quote(normalized), 4096);
        return true;
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        String normalized = normalizePath(path);
        if ("/".equals(normalized)) throw new IOException("cannot rename root");
        if (newName == null || newName.trim().isEmpty() || newName.length() > 255 || newName.contains("/")
            || newName.contains("\\") || ".".equals(newName) || "..".equals(newName))
            throw new IllegalArgumentException("invalid name");
        String parent = normalized.substring(0, normalized.lastIndexOf('/'));
        String target = ("/".equals(parent) ? "/" : parent + "/") + newName;
        run("mv -- " + quote(normalized) + " " + quote(target), 4096);
        return true;
    }

    @Override public void close() {
        if (ownsShell) shell.close();
    }

    public static YFileProvider provider() {
        return new YFileProvider() {
            @Override public String scheme() { return "root"; }
            @Override public YFileSystem open(String uri) { return new YRootFileSystem(); }
        };
    }
}
