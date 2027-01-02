package com.yagay.common.files;

import com.yagay.common.services.hosted.YHostedWebDav;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** WebDAV file-system adapter using YHostedWebDav. Paths are relative to the configured base URL. */
public final class YWebDavFileSystem implements YFileSystem {
    private static final int MAX_BYTES = 64 * 1024 * 1024;
    private final YHostedWebDav client;
    private final String baseUrl;

    public YWebDavFileSystem(YHostedWebDav client, String baseUrl) {
        if (client == null) throw new IllegalArgumentException("client");
        if (baseUrl == null || !(baseUrl.startsWith("https://") || baseUrl.startsWith("http://")))
            throw new IllegalArgumentException("WebDAV base URL");
        this.client = client;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @Override public String scheme() { return "webdav"; }

    private String url(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return baseUrl + "/";
        StringBuilder out = new StringBuilder(baseUrl);
        for (String segment : normalized.substring(1).split("/")) {
            try { out.append('/').append(java.net.URLEncoder.encode(segment, "UTF-8").replace("+", "%20")); }
            catch (java.io.UnsupportedEncodingException impossible) { throw new IOException("UTF-8 unavailable", impossible); }
        }
        return out.toString();
    }

    private String nameOf(YHostedWebDav.Entry entry) {
        String name = entry.name();
        if (name != null && !name.isEmpty()) return name;
        String href = entry.href();
        if (href == null) return "";
        String value = href.endsWith("/") && href.length() > 1 ? href.substring(0, href.length() - 1) : href;
        int slash = value.lastIndexOf('/');
        return slash >= 0 ? value.substring(slash + 1) : value;
    }

    @Override public YFileEntry stat(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return new YFileEntry("/", "", -1, 0, true, "inode/directory");
        String parent = normalized.substring(0, normalized.lastIndexOf('/'));
        String name = normalized.substring(normalized.lastIndexOf('/') + 1);
        for (YHostedWebDav.Entry entry : client.list(url("/".equals(parent) ? "/" : parent))) {
            if (name.equals(nameOf(entry))) {
                return new YFileEntry(normalized, name, entry.directory() ? -1 : entry.bytes(), 0,
                    entry.directory(), entry.directory() ? "inode/directory" : "application/octet-stream");
            }
        }
        throw new IOException("WebDAV entry not found");
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        List<YFileEntry> out = new ArrayList<>();
        for (YHostedWebDav.Entry entry : client.list(url(normalized))) {
            String name = nameOf(entry);
            if (name.isEmpty()) continue;
            String childPath = "/".equals(normalized) ? "/" + name : normalized + "/" + name;
            if (childPath.equals(normalized)) continue;
            out.add(new YFileEntry(childPath, name, entry.directory() ? -1 : entry.bytes(), 0,
                entry.directory(), entry.directory() ? "inode/directory" : "application/octet-stream"));
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed().thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        return new ByteArrayInputStream(client.get(url(path), MAX_BYTES));
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        if (append) throw new IOException("WebDAV append unsupported");
        final String target = url(path);
        return new ByteArrayOutputStream() {
            private boolean closed;
            @Override public void close() throws IOException {
                if (closed) return;
                closed = true;
                if (size() > MAX_BYTES) throw new IOException("WebDAV write limit");
                client.put(target, toByteArray(), "application/octet-stream");
            }
        };
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) throw new IOException("cannot delete WebDAV root");
        client.delete(url(normalized));
        return true;
    }

    @Override public boolean mkdirs(String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) return true;
        StringBuilder current = new StringBuilder();
        for (String segment : normalized.substring(1).split("/")) {
            current.append('/').append(segment);
            try { client.mkdir(url(current.toString())); }
            catch (IOException error) {
                if (!exists(current.toString())) throw error;
            }
        }
        return true;
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(normalized)) throw new IOException("cannot rename WebDAV root");
        if (newName == null || newName.trim().isEmpty() || newName.contains("/") || newName.contains("\\")
            || ".".equals(newName) || "..".equals(newName)) throw new IllegalArgumentException("invalid name");
        String parent = normalized.substring(0, normalized.lastIndexOf('/'));
        String target = ("/".equals(parent) ? "/" : parent + "/") + newName;
        client.move(url(normalized), url(target));
        return true;
    }
}
