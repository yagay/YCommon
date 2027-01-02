package com.yagay.common.services;

import com.yagay.common.services.hosted.YHostedShizuku;

/** App-level, serialized Shizuku shell facade. Execution only runs when Shizuku is installed and authorized. */
public final class YShizukuShell {
    private final ClassLoader loader;
    private final Object lock = new Object();

    public YShizukuShell() {
        this(YShizukuShell.class.getClassLoader());
    }

    public YShizukuShell(ClassLoader loader) {
        this.loader = loader == null ? YShizukuShell.class.getClassLoader() : loader;
    }

    public boolean available() {
        return YHostedShizuku.available(loader);
    }

    public YHostedShizuku.Result execute(String command, int timeoutMillis, int maxOutputBytes) {
        synchronized (lock) {
            return YHostedShizuku.execute(loader, command, timeoutMillis, maxOutputBytes);
        }
    }

    public YHostedShizuku.Result execute(String command) {
        return execute(command, 10_000, 64 * 1024);
    }
}
