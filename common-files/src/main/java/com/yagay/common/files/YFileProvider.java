package com.yagay.common.files;

import java.io.IOException;

/** Registers a file-system adapter for a URI scheme (for example file, content, root, archive, webdav). */
public interface YFileProvider {
    String scheme();

    YFileSystem open(String uri) throws IOException;
}
