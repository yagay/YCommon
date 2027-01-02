package com.yagay.common.files;

import java.util.Objects;

/** Immutable file-system metadata; paths are normalized and relative to the adapter root. */
public record YFileEntry(String path, String name, long size, long modified, boolean directory, String mime) {
    public YFileEntry {
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(name, "name");
        if (size < -1) throw new IllegalArgumentException("size");
        if (mime == null || mime.isEmpty()) mime = directory ? "inode/directory" : "application/octet-stream";
    }

    public YFileEntry withPath(String nextPath, String nextName) {
        return new YFileEntry(nextPath, nextName, size, modified, directory, mime);
    }
}
