package com.yagay.common.services.hosted;

import android.net.Uri;
import java.io.File;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/** Higher-level file operations over a user-granted SAF tree: previews, hashes, ZIP, search and trash. */
public final class YHostedFileService {
    public record Hash(String algorithm, String hex, long bytes) {}
    public record SearchHit(Uri uri, String path, String name, String mime, long bytes, boolean directory) {}
    public record ZipEntryInfo(String name, long bytes, boolean directory) {}

    public static final String TRASH_DIRECTORY = ".ycommon-trash";
    private static final int MAX_SEARCH_HITS = 500;
    private final YHostedDocumentTree tree;

    YHostedFileService(YHostedDocumentTree tree) {
        this.tree = java.util.Objects.requireNonNull(tree);
    }

    public YHostedDocumentTree tree() { return tree; }

    public List<YHostedDocumentTree.Item> list(Uri directory) throws IOException {
        return tree.list(directory);
    }

    public byte[] read(Uri document, int maxBytes) throws IOException {
        return tree.readBytes(document, maxBytes);
    }

    public String readText(Uri document, int maxBytes) throws IOException {
        byte[] data = tree.readBytes(document, maxBytes);
        return new String(data, StandardCharsets.UTF_8);
    }

    public void write(Uri document, byte[] data) throws IOException {
        tree.writeBytes(document, data);
    }

    public void writeText(Uri document, String text) throws IOException {
        tree.writeBytes(document, text.getBytes(StandardCharsets.UTF_8));
    }

    public Uri createFile(Uri parent, String name, String mime, byte[] data) throws IOException {
        Uri uri = tree.createFile(parent, name, mime);
        if (data != null && data.length > 0) tree.writeBytes(uri, data);
        return uri;
    }

    public Uri createDirectory(Uri parent, String name) throws IOException {
        return tree.createDirectory(parent, name);
    }

    public Uri copy(YHostedDocumentTree.Item item, Uri targetParent) throws IOException {
        return tree.copy(item, targetParent);
    }

    public Uri move(YHostedDocumentTree.Item item, Uri targetParent) throws IOException {
        return tree.move(item, targetParent);
    }

    public void delete(YHostedDocumentTree.Item item) throws IOException {
        tree.delete(item);
    }

    public Uri rename(YHostedDocumentTree.Item item, String name) throws IOException {
        return tree.rename(item, name);
    }

    public Hash sha256(Uri document) throws IOException {
        MessageDigest digest;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new IOException("SHA-256 unavailable", e); }
        long bytes = 0;
        try (InputStream in = tree.openRead(document)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) {
                digest.update(buffer, 0, n);
                bytes += n;
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) hex.append(String.format(Locale.US, "%02x", b & 0xff));
        return new Hash("SHA-256", hex.toString(), bytes);
    }

    public String hexPreview(Uri document, int maxBytes) throws IOException {
        byte[] data = tree.readBytes(document, Math.max(1, maxBytes));
        StringBuilder out = new StringBuilder();
        for (int offset = 0; offset < data.length; offset += 16) {
            out.append(String.format(Locale.US, "%08x  ", offset));
            StringBuilder ascii = new StringBuilder();
            int end = Math.min(data.length, offset + 16);
            for (int i = offset; i < end; i++) {
                int value = data[i] & 0xff;
                out.append(String.format(Locale.US, "%02x ", value));
                if (i - offset == 7) out.append(' ');
                ascii.append(value >= 32 && value < 127 ? (char) value : '.');
            }
            out.append(" |").append(ascii).append("|\n");
        }
        return out.toString();
    }

    public List<SearchHit> search(Uri root, String query, int maxHits) throws IOException {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        int limit = Math.max(1, Math.min(maxHits <= 0 ? 100 : maxHits, MAX_SEARCH_HITS));
        List<SearchHit> hits = new ArrayList<>();
        Deque<Object[]> queue = new ArrayDeque<>();
        queue.add(new Object[]{root, ""});
        while (!queue.isEmpty() && hits.size() < limit) {
            Object[] next = queue.removeFirst();
            Uri directory = (Uri) next[0];
            String prefix = (String) next[1];
            List<YHostedDocumentTree.Item> children;
            try { children = tree.list(directory); }
            catch (IOException denied) { continue; }
            for (YHostedDocumentTree.Item item : children) {
                if (TRASH_DIRECTORY.equals(item.name())) continue;
                String path = prefix.isEmpty() ? item.name() : prefix + "/" + item.name();
                if (needle.isEmpty() || item.name().toLowerCase(Locale.ROOT).contains(needle)
                        || path.toLowerCase(Locale.ROOT).contains(needle)) {
                    hits.add(new SearchHit(item.uri(), path, item.name(), item.mime(), item.bytes(), item.directory()));
                    if (hits.size() >= limit) break;
                }
                if (item.directory()) queue.addLast(new Object[]{item.uri(), path});
            }
        }
        return Collections.unmodifiableList(hits);
    }

    public List<ZipEntryInfo> zipEntries(Uri archive) throws IOException {
        List<ZipEntryInfo> entries = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(tree.openRead(archive))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (entries.size() >= 10000) throw new IOException("archive entry limit");
                entries.add(new ZipEntryInfo(entry.getName(), entry.getSize(), entry.isDirectory()));
            }
        }
        return Collections.unmodifiableList(entries);
    }

    public void extractZip(Uri archive, Uri targetDirectory, int maxEntries, long maxBytes) throws IOException {
        int entries = 0;
        long total = 0;
        try (ZipInputStream in = new ZipInputStream(tree.openRead(archive))) {
            ZipEntry entry;
            while ((entry = in.getNextEntry()) != null) {
                if (++entries > Math.max(1, maxEntries)) throw new IOException("archive entry limit");
                String raw = entry.getName().replace('\\', '/');
                if (raw.startsWith("/") || raw.contains("..")) throw new IOException("unsafe archive path");
                String[] parts = raw.split("/");
                Uri parent = targetDirectory;
                int lastDirectory = entry.isDirectory() ? parts.length : parts.length - 1;
                for (int i = 0; i < lastDirectory; i++) {
                    if (parts[i].isEmpty()) continue;
                    parent = childDirectory(parent, parts[i]);
                }
                if (entry.isDirectory()) continue;
                String name = parts.length == 0 ? "entry" : parts[parts.length - 1];
                if (name.isEmpty()) continue;
                Uri file = tree.createFile(parent, name, "application/octet-stream");
                try (OutputStream out = tree.openWrite(file, false)) {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        total += n;
                        if (total > maxBytes) throw new IOException("archive size limit");
                        out.write(buffer, 0, n);
                    }
                }
            }
        }
    }

    public Uri createZip(Uri directory, String zipName, int maxEntries, long maxBytes) throws IOException {
        Uri created = tree.createFile(directory, zipName, "application/zip");
        int[] count = {0};
        long[] total = {0};
        try (ZipOutputStream zip = new ZipOutputStream(tree.openWrite(created, false))) {
            addZipDirectory(zip, directory, "", count, total, Math.max(1, maxEntries), maxBytes);
        } catch (IOException | RuntimeException error) {
            try { tree.delete(new YHostedDocumentTree.Item(created, zipName, "application/zip", -1, -1, 0)); }
            catch (IOException | RuntimeException ignored) {}
            throw error;
        }
        return created;
    }

    private void addZipDirectory(ZipOutputStream zip, Uri directory, String prefix, int[] count, long[] total,
                                 int maxEntries, long maxBytes) throws IOException {
        for (YHostedDocumentTree.Item item : tree.list(directory)) {
            if (TRASH_DIRECTORY.equals(item.name())) continue;
            String path = prefix.isEmpty() ? item.name() : prefix + "/" + item.name();
            if (++count[0] > maxEntries) throw new IOException("archive entry limit");
            if (item.directory()) {
                zip.putNextEntry(new ZipEntry(path + "/"));
                zip.closeEntry();
                addZipDirectory(zip, item.uri(), path, count, total, maxEntries, maxBytes);
            } else {
                zip.putNextEntry(new ZipEntry(path));
                try (InputStream in = tree.openRead(item.uri())) {
                    byte[] buffer = new byte[65536];
                    int n;
                    while ((n = in.read(buffer)) != -1) {
                        total[0] += n;
                        if (total[0] > maxBytes) throw new IOException("archive size limit");
                        zip.write(buffer, 0, n);
                    }
                }
                zip.closeEntry();
            }
        }
    }

    private Uri childDirectory(Uri parent, String name) throws IOException {
        for (YHostedDocumentTree.Item item : tree.list(parent)) {
            if (item.directory() && item.name().equals(name)) return item.uri();
        }
        return tree.createDirectory(parent, name);
    }

    public Uri trashRoot() throws IOException {
        Uri root = tree.root();
        for (YHostedDocumentTree.Item item : tree.list(root)) {
            if (item.directory() && TRASH_DIRECTORY.equals(item.name())) return item.uri();
        }
        return tree.createDirectory(root, TRASH_DIRECTORY);
    }

    /** Moves an item into the tree-local trash folder and returns the trashed item. */
    public Uri moveToTrash(YHostedDocumentTree.Item item) throws IOException {
        Uri trash = trashRoot();
        String stamped = System.currentTimeMillis() + "-" + item.name();
        String safe = stamped.length() > 240 ? stamped.substring(stamped.length() - 240) : stamped;
        if (item.directory()) {
            Uri destination = tree.createDirectory(trash, safe);
            for (YHostedDocumentTree.Item child : tree.list(item.uri())) tree.copy(child, destination);
            tree.delete(item);
            return destination;
        }
        Uri copied = tree.copy(item, trash);
        tree.delete(item);
        return copied;
    }

    public List<YHostedDocumentTree.Item> trashItems() throws IOException {
        try { return tree.list(trashRoot()); }
        catch (IOException unavailable) { return Collections.emptyList(); }
    }

    public Uri restore(YHostedDocumentTree.Item trashed, Uri destinationParent) throws IOException {
        return tree.move(trashed, destinationParent);
    }

    public void emptyTrash() throws IOException {
        for (YHostedDocumentTree.Item item : trashItems()) tree.delete(item);
    }

    /** Downloads an HTTP URL into the granted SAF tree; progress and control stay in the shared queue. */
    public String downloadTo(YHostedTransferQueue queue, String url, Uri directory, String name, String title) throws IOException {
        File temp = File.createTempFile("ycommon-download-", ".part");
        try {
            return queue.enqueue(url, temp, title, file -> {
                try { copyFileIntoTree(file, directory, name); }
                catch (IOException ignored) {}
                finally { file.delete(); }
            }, (task, success) -> {
                if (!success) temp.delete();
            });
        } catch (RuntimeException error) {
            temp.delete();
            throw error;
        }
    }

    public Uri copyFileIntoTree(File file, Uri directory, String name) throws IOException {
        Uri created = tree.createFile(directory, name, "application/octet-stream");
        try (InputStream in = new java.io.FileInputStream(file); OutputStream out = tree.openWrite(created, false)) {
            byte[] buffer = new byte[65536];
            int n;
            while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
        } catch (IOException | RuntimeException error) {
            try { tree.delete(new YHostedDocumentTree.Item(created, name, "application/octet-stream", -1, -1, 0)); }
            catch (IOException | RuntimeException ignored) {}
            throw error;
        }
        return created;
    }

    public List<YHostedDocumentTree.Item> sort(List<YHostedDocumentTree.Item> items, String order) {
        List<YHostedDocumentTree.Item> copy = new ArrayList<>(items);
        String mode = order == null ? "name" : order;
        Comparator<YHostedDocumentTree.Item> comparator;
        switch (mode) {
            case "size": comparator = Comparator.comparingLong(YHostedDocumentTree.Item::bytes); break;
            case "modified": comparator = Comparator.comparingLong(YHostedDocumentTree.Item::modified); break;
            default: comparator = Comparator.comparing(YHostedDocumentTree.Item::name, String.CASE_INSENSITIVE_ORDER);
        }
        copy.sort(Comparator.comparing(YHostedDocumentTree.Item::directory).reversed().thenComparing(comparator));
        return copy;
    }
}
