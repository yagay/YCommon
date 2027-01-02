package com.yagay.common.files;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Local filesystem adapter. An optional canonical root allowlist confines all operations to
 * app-owned or explicitly selected directories; path traversal is rejected before resolution. */
public final class YLocalFileSystem implements YFileSystem {
    private static final int MAX_LIST = 10_000;
    private static final int MAX_DELETE_ENTRIES = 20_000;
    private final List<File> allowedRoots;

    public YLocalFileSystem() {
        this.allowedRoots = Collections.emptyList();
    }

    public YLocalFileSystem(Collection<File> allowedRoots) {
        if (allowedRoots == null || allowedRoots.isEmpty()) {
            this.allowedRoots = Collections.emptyList();
            return;
        }
        List<File> roots = new ArrayList<>();
        for (File root : allowedRoots) {
            if (root == null) throw new IllegalArgumentException("root");
            try { roots.add(root.getCanonicalFile()); }
            catch (IOException error) { throw new IllegalArgumentException("invalid root", error); }
        }
        this.allowedRoots = Collections.unmodifiableList(roots);
    }

    @Override public String scheme() { return "file"; }

    public File resolve(String path) throws IOException {
        if (path == null || path.trim().isEmpty()) throw new IllegalArgumentException("path required");
        String raw = path.trim();
        File file;
        if (raw.startsWith("file://") || raw.startsWith("file:")) {
            try { file = new File(new URI(raw)); }
            catch (Exception error) { throw new IOException("invalid file URI", error); }
        } else if (raw.startsWith("/")) {
            YFilePath.normalize(raw);
            File direct = new File(raw);
            if (!allowedRoots.isEmpty() && !underAllowedRoot(direct.getCanonicalFile())) {
                // A confined filesystem exposes its first allowed root as the virtual "/".
                file = new File(allowedRoots.get(0), YFilePath.normalize(raw).substring(1));
            } else {
                file = direct;
            }
        } else if (raw.matches("[A-Za-z]:[\\\\/].*")) {
            file = new File(raw);
        } else {
            throw new IllegalArgumentException("absolute path required");
        }
        File canonical = file.getCanonicalFile();
        if (!allowedRoots.isEmpty() && !underAllowedRoot(canonical))
            throw new SecurityException("path outside allowed roots");
        return canonical;
    }

    private boolean underAllowedRoot(File canonical) throws IOException {
        for (File root : allowedRoots) {
            String rootPath = root.getCanonicalPath();
            String candidate = canonical.getCanonicalPath();
            if (candidate.equals(rootPath) || candidate.startsWith(rootPath + File.separator)) return true;
        }
        return false;
    }

    private void requireConfined(File canonical) throws IOException {
        if (!allowedRoots.isEmpty() && !underAllowedRoot(canonical))
            throw new SecurityException("path outside allowed roots");
    }

    private String displayPath(File file) {
        if (allowedRoots.size() == 1) {
            String root = allowedRoots.get(0).getPath();
            String candidate = file.getPath();
            if (candidate.equals(root)) return "/";
            if (candidate.startsWith(root + File.separator)) {
                return "/" + candidate.substring(root.length() + 1).replace(File.separatorChar, '/');
            }
        }
        return file.getPath().replace(File.separatorChar, '/');
    }

    private YFileEntry entry(File file) throws IOException {
        File canonical = file.getCanonicalFile();
        requireConfined(canonical);
        boolean directory = canonical.isDirectory();
        long size = directory ? -1 : canonical.length();
        return new YFileEntry(displayPath(canonical), canonical.getName(), size, canonical.lastModified(),
            directory, directory ? "inode/directory" : guessMime(canonical.getName()));
    }

    private static String guessMime(String name) {
        String lower = name.toLowerCase(java.util.Locale.ROOT);
        if (lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".json") || lower.endsWith(".xml")) return "text/plain";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".zip") || lower.endsWith(".apk")) return "application/zip";
        return "application/octet-stream";
    }

    @Override public YFileEntry stat(String path) throws IOException {
        File file = resolve(path);
        if (!file.exists()) throw new IOException("file not found");
        return entry(file);
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        File directory = resolve(path);
        if (!directory.isDirectory()) throw new IOException("not a directory");
        File[] children = directory.listFiles();
        if (children == null) throw new IOException("directory unreadable");
        if (children.length > MAX_LIST) throw new IOException("directory entry limit");
        List<YFileEntry> out = new ArrayList<>();
        for (File child : children) {
            try { out.add(entry(child)); }
            catch (SecurityException outsideRoot) { /* never expose a symlink target outside allowed roots */ }
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed().thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        File file = resolve(path);
        if (!file.isFile()) throw new IOException("not a file");
        return new FileInputStream(file);
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        File file = resolve(path);
        File parent = file.getParentFile();
        if (parent == null || !parent.isDirectory()) throw new IOException("parent directory unavailable");
        if (file.isDirectory()) throw new IOException("destination is a directory");
        return new FileOutputStream(file, append);
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        File file = resolve(path);
        if (!file.exists()) return false;
        if (!recursive) {
            if (file.isDirectory() && file.list() != null && file.list().length > 0) throw new IOException("directory not empty");
            return file.delete();
        }
        int[] count = {0};
        deleteRecursive(file, count);
        return true;
    }

    private void deleteRecursive(File file, int[] count) throws IOException {
        if (++count[0] > MAX_DELETE_ENTRIES) throw new IOException("delete entry limit");
        if (java.nio.file.Files.isSymbolicLink(file.toPath())) {
            if (!file.delete()) throw new IOException("delete failed");
            return;
        }
        File canonical = file.getCanonicalFile();
        requireConfined(canonical);
        if (canonical.isDirectory()) {
            File[] children = canonical.listFiles();
            if (children != null) for (File child : children) deleteRecursive(child, count);
        }
        if (!canonical.delete()) throw new IOException("delete failed");
    }

    @Override public boolean mkdirs(String path) throws IOException {
        File directory = resolve(path);
        if (directory.isDirectory()) return true;
        return directory.mkdirs();
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        if (newName == null || newName.trim().isEmpty() || newName.length() > 255 || newName.contains("/")
            || newName.contains("\\") || ".".equals(newName) || "..".equals(newName))
            throw new IllegalArgumentException("invalid name");
        File source = resolve(path);
        File parent = source.getParentFile();
        if (parent == null || !parent.isDirectory()) throw new IOException("parent unavailable");
        File target = new File(parent, newName).getCanonicalFile();
        if (!source.getPath().equals(target.getPath()) && target.exists()) throw new IOException("target exists");
        return source.renameTo(target);
    }

    public static YFileProvider provider() {
        return new YFileProvider() {
            @Override public String scheme() { return "file"; }
            @Override public YFileSystem open(String uri) { return new YLocalFileSystem(); }
        };
    }

    public static YFileProvider provider(Collection<File> allowedRoots) {
        return new YFileProvider() {
            @Override public String scheme() { return "file"; }
            @Override public YFileSystem open(String uri) { return new YLocalFileSystem(allowedRoots); }
        };
    }
}
