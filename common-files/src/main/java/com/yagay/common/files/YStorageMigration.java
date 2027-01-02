package com.yagay.common.files;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Bounded migration/copy between two YFileSystem adapters (local, SAF, archive, root, remote).
 * Supports dry-run, conflict policy, byte/entry limits, source deletion and progress callbacks. */
public final class YStorageMigration {
    public enum ConflictPolicy { SKIP, OVERWRITE, FAIL }

    public record Options(boolean dryRun, boolean deleteSource, ConflictPolicy conflictPolicy,
                          int maxEntries, long maxBytes) {
        public Options {
            if (conflictPolicy == null) throw new IllegalArgumentException("conflict policy");
            if (maxEntries < 1 || maxEntries > 1_000_000) throw new IllegalArgumentException("max entries");
            if (maxBytes < 1 || maxBytes > 1024L * 1024 * 1024 * 1024) throw new IllegalArgumentException("max bytes");
        }

        public static Options defaults() {
            return new Options(false, false, ConflictPolicy.OVERWRITE, 10_000, 1024L * 1024 * 1024);
        }
    }

    @FunctionalInterface
    public interface Listener {
        void onProgress(String path, long bytesCopied);
    }

    public record Report(int copied, int skipped, int conflicts, long bytes, int deleted,
                         boolean dryRun, List<String> errors) {
        public Report {
            errors = Collections.unmodifiableList(new ArrayList<>(errors == null ? Collections.emptyList() : errors));
        }
    }

    private YStorageMigration() {}

    public static Report migrate(YFileSystem source, String sourceRoot, YFileSystem target, String targetRoot,
                                 Options options, Listener listener) throws IOException {
        if (source == null || target == null) throw new IllegalArgumentException("file systems");
        if (options == null) options = Options.defaults();
        String srcRoot = YFilePath.normalize(sourceRoot);
        String dstRoot = YFilePath.normalize(targetRoot);
        YFileEntry root = source.stat(srcRoot);
        int[] copied = {0};
        int[] skipped = {0};
        int[] conflicts = {0};
        int[] deleted = {0};
        long[] bytes = {0};
        int[] entries = {0};
        List<String> errors = new ArrayList<>();
        if (!root.directory()) {
            String targetPath = "/".equals(dstRoot) ? "/" + root.name() : dstRoot;
            copyFile(source, srcRoot, target, targetPath, options, copied, skipped, conflicts, bytes, listener);
            if (options.deleteSource() && !options.dryRun() && copied[0] > 0) {
                if (source.delete(srcRoot, false)) deleted[0]++;
            }
            return new Report(copied[0], skipped[0], conflicts[0], bytes[0], deleted[0], options.dryRun(), errors);
        }
        if (!options.dryRun()) target.mkdirs(dstRoot);
        ArrayDeque<String> queue = new ArrayDeque<>();
        List<String> directories = new ArrayList<>();
        queue.add(srcRoot);
        while (!queue.isEmpty()) {
            String current = queue.removeFirst();
            directories.add(current);
            List<YFileEntry> children = source.list(current);
            for (YFileEntry child : children) {
                if (++entries[0] > options.maxEntries()) throw new IOException("migration entry limit");
                String relative = relative(srcRoot, child.path());
                String targetPath = "/".equals(dstRoot) ? "/" + relative : dstRoot + "/" + relative;
                if (child.directory()) {
                    if (!options.dryRun()) target.mkdirs(targetPath);
                    queue.addLast(child.path());
                } else {
                    int skippedBefore = skipped[0];
                    copyFile(source, child.path(), target, targetPath, options, copied, skipped, conflicts, bytes, listener);
                    if (options.deleteSource() && !options.dryRun() && skipped[0] == skippedBefore
                        && source.delete(child.path(), false)) {
                        deleted[0]++;
                    }
                }
                if (bytes[0] > options.maxBytes()) throw new IOException("migration byte limit");
            }
        }
        if (options.deleteSource() && !options.dryRun()) {
            for (int i = directories.size() - 1; i >= 0; i--) {
                String dir = directories.get(i);
                try { if (source.delete(dir, false)) deleted[0]++; }
                catch (IOException notEmpty) { errors.add("source directory not empty: " + dir); }
            }
        }
        return new Report(copied[0], skipped[0], conflicts[0], bytes[0], deleted[0], options.dryRun(), errors);
    }

    private static String relative(String root, String path) throws IOException {
        String normalized = YFilePath.normalize(path);
        if ("/".equals(root)) return normalized.substring(1);
        if (normalized.equals(root)) return "";
        if (!normalized.startsWith(root + "/")) throw new IOException("source entry outside root");
        return normalized.substring(root.length() + 1);
    }

    private static String parentOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash <= 0 ? "/" : path.substring(0, slash);
    }

    private static String nameOf(String path) {
        int slash = path.lastIndexOf('/');
        return slash < 0 ? path : path.substring(slash + 1);
    }

    private static void copyFile(YFileSystem source, String sourcePath, YFileSystem target, String targetPath,
                                 Options options, int[] copied, int[] skipped, int[] conflicts, long[] bytes,
                                 Listener listener) throws IOException {
        boolean existed = target.exists(targetPath);
        if (existed) {
            conflicts[0]++;
            if (options.conflictPolicy() == ConflictPolicy.FAIL) throw new IOException("target exists: " + targetPath);
            if (options.conflictPolicy() == ConflictPolicy.SKIP) { skipped[0]++; return; }
        }
        if (options.dryRun()) {
            long length = source.stat(sourcePath).size();
            if (length > 0) bytes[0] += length;
            copied[0]++;
            if (listener != null) listener.onProgress(targetPath, bytes[0]);
            return;
        }
        String parent = parentOf(targetPath);
        String tempName = ".ycommon-part-" + java.util.UUID.randomUUID();
        String tempPath = "/".equals(parent) ? "/" + tempName : parent + "/" + tempName;
        boolean installed = false;
        try {
            try (InputStream in = source.openRead(sourcePath); OutputStream out = target.openWrite(tempPath, false)) {
                byte[] buffer = new byte[65536];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    bytes[0] += n;
                    if (bytes[0] > options.maxBytes()) throw new IOException("migration byte limit");
                    out.write(buffer, 0, n);
                }
            }
            if (existed && !target.delete(targetPath, false)) throw new IOException("target delete failed: " + targetPath);
            if (!target.rename(tempPath, nameOf(targetPath))) throw new IOException("target replace failed: " + targetPath);
            installed = true;
        } finally {
            if (!installed) {
                try { target.delete(tempPath, false); } catch (IOException ignored) {}
            }
        }
        copied[0]++;
        if (listener != null) listener.onProgress(targetPath, bytes[0]);
    }
}
