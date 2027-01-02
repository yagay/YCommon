package com.yagay.common.files;

import android.content.Context;
import android.net.Uri;
import android.provider.DocumentsContract;
import com.yagay.common.services.hosted.YHostedDocumentTree;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** SAF tree adapter over a user-selected persisted DocumentTree grant. Paths are relative to
 * the tree root and are resolved by walking the provider; no URI is constructed from user input. */
public final class YSafFileSystem implements YFileSystem {
    private static final int MAX_DELETE_ENTRIES = 20_000;
    private final YHostedDocumentTree tree;

    public YSafFileSystem(Context context, Uri treeUri) {
        if (context == null || treeUri == null) throw new IllegalArgumentException("context and tree URI required");
        if (!"content".equals(treeUri.getScheme()) || !DocumentsContract.isTreeUri(treeUri))
            throw new IllegalArgumentException("SAF tree URI required");
        try {
            this.tree = YHostedDocumentTree.open(context.getApplicationContext(), treeUri);
        } catch (RuntimeException invalid) {
            throw new IllegalArgumentException("SAF tree grant unavailable", invalid);
        }
    }

    public YSafFileSystem(YHostedDocumentTree tree) {
        if (tree == null) throw new IllegalArgumentException("tree");
        this.tree = tree;
    }

    public Uri treeUri() { return tree.treeUri(); }

    @Override public String scheme() { return "content"; }

    private String normalized(String path) {
        return YFilePath.normalize(path);
    }

    private YHostedDocumentTree.Item resolveItem(String path) throws IOException {
        String normalized = normalized(path);
        YHostedDocumentTree.Item root = tree.stat(tree.root());
        if ("/".equals(normalized)) return root;
        YHostedDocumentTree.Item current = root;
        for (String segment : normalized.substring(1).split("/")) {
            if (!current.directory()) throw new IOException("not a directory");
            YHostedDocumentTree.Item found = null;
            for (YHostedDocumentTree.Item item : tree.list(current.uri())) {
                if (segment.equals(item.name())) { found = item; break; }
            }
            if (found == null) throw new IOException("document not found");
            current = found;
        }
        return current;
    }

    private YFileEntry entry(YHostedDocumentTree.Item item, String path) {
        return new YFileEntry(normalized(path), item.name(), item.directory() ? -1 : item.bytes(),
            item.modified(), item.directory(), item.mime());
    }

    @Override public YFileEntry stat(String path) throws IOException {
        String normalized = normalized(path);
        YHostedDocumentTree.Item item = resolveItem(normalized);
        return entry(item, normalized);
    }

    @Override public List<YFileEntry> list(String path) throws IOException {
        String normalized = normalized(path);
        YHostedDocumentTree.Item directory = resolveItem(normalized);
        if (!directory.directory()) throw new IOException("not a directory");
        List<YFileEntry> out = new ArrayList<>();
        for (YHostedDocumentTree.Item child : tree.list(directory.uri())) {
            String childPath = "/".equals(normalized) ? "/" + child.name() : normalized + "/" + child.name();
            out.add(entry(child, childPath));
        }
        out.sort(Comparator.comparing(YFileEntry::directory).reversed().thenComparing(YFileEntry::name, String.CASE_INSENSITIVE_ORDER));
        return Collections.unmodifiableList(out);
    }

    @Override public InputStream openRead(String path) throws IOException {
        YHostedDocumentTree.Item item = resolveItem(path);
        if (item.directory()) throw new IOException("not a file");
        return tree.openRead(item.uri());
    }

    @Override public OutputStream openWrite(String path, boolean append) throws IOException {
        YHostedDocumentTree.Item item = resolveItem(path);
        if (item.directory()) throw new IOException("destination is a directory");
        return tree.openWrite(item.uri(), append);
    }

    @Override public boolean delete(String path, boolean recursive) throws IOException {
        String normalized = normalized(path);
        if ("/".equals(normalized)) throw new IOException("cannot delete tree root");
        YHostedDocumentTree.Item item = resolveItem(normalized);
        int[] count = {0};
        deleteItem(item, recursive, count);
        return true;
    }

    private void deleteItem(YHostedDocumentTree.Item item, boolean recursive, int[] count) throws IOException {
        if (++count[0] > MAX_DELETE_ENTRIES) throw new IOException("delete entry limit");
        if (item.directory()) {
            if (!recursive && !tree.list(item.uri()).isEmpty()) throw new IOException("directory not empty");
            if (recursive) for (YHostedDocumentTree.Item child : tree.list(item.uri())) deleteItem(child, true, count);
        }
        tree.delete(item);
    }

    @Override public boolean mkdirs(String path) throws IOException {
        String normalized = normalized(path);
        if ("/".equals(normalized)) return true;
        YHostedDocumentTree.Item current = tree.stat(tree.root());
        for (String segment : normalized.substring(1).split("/")) {
            YHostedDocumentTree.Item found = null;
            for (YHostedDocumentTree.Item item : tree.list(current.uri())) {
                if (segment.equals(item.name())) { found = item; break; }
            }
            if (found == null) {
                Uri created = tree.createDirectory(current.uri(), segment);
                found = tree.stat(created);
            } else if (!found.directory()) {
                throw new IOException("path component is a file");
            }
            current = found;
        }
        return true;
    }

    @Override public boolean rename(String path, String newName) throws IOException {
        String normalized = normalized(path);
        if ("/".equals(normalized)) throw new IOException("cannot rename tree root");
        if (newName == null || newName.trim().isEmpty() || newName.length() > 255 || newName.contains("/")
            || newName.contains("\\") || ".".equals(newName) || "..".equals(newName))
            throw new IllegalArgumentException("invalid name");
        YHostedDocumentTree.Item item = resolveItem(normalized);
        tree.rename(item, newName);
        return true;
    }

    public static YFileProvider provider(Context context) {
        if (context == null) throw new IllegalArgumentException("context");
        final Context app = context.getApplicationContext();
        return new YFileProvider() {
            @Override public String scheme() { return "content"; }
            @Override public YFileSystem open(String uri) throws IOException {
                try {
                    Uri parsed = Uri.parse(uri);
                    if (!"content".equals(parsed.getScheme()) || !DocumentsContract.isTreeUri(parsed))
                        throw new IOException("SAF tree URI required");
                    return new YSafFileSystem(app, parsed);
                } catch (RuntimeException invalid) {
                    throw new IOException("SAF tree unavailable", invalid);
                }
            }
        };
    }
}
