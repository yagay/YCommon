package com.yagay.common.services.feature;

import android.app.Application;
import android.content.Context;
import android.os.Process;
import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.config.YAndroidConfig;
import com.yagay.common.sdk.config.YConfigStore;
import com.yagay.common.sdk.diagnostic.YDiagnosticLog;
import com.yagay.common.sdk.privilege.YRootShell;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;

/** Standalone feature host backed by the app's private configuration, diagnostics and root runner.
 * Capabilities are denied unless an explicit predicate grants them. */
public final class YStandaloneFeatureHost implements YFeatureHost, AutoCloseable {
    private final Context app;
    private final YCommon runtime;
    private final String ownerId;
    private final Predicate<String> grants;
    private YDiagnosticLog log;
    private YRootShell root;
    private boolean closed;

    public YStandaloneFeatureHost(Context context, YCommon runtime, String ownerId) {
        this(context, runtime, ownerId, capability -> false);
    }

    public YStandaloneFeatureHost(Context context, YCommon runtime, String ownerId, Predicate<String> grants) {
        if (context == null) throw new IllegalArgumentException("context");
        if (ownerId == null || !ownerId.matches("[a-z][a-z0-9_.-]{0,63}") || ownerId.contains(".."))
            throw new IllegalArgumentException("feature host owner");
        this.app = context.getApplicationContext();
        this.runtime = Objects.requireNonNull(runtime);
        this.ownerId = ownerId;
        this.grants = grants == null ? capability -> false : grants;
    }

    @Override public Context context() { return app; }
    @Override public YCommon runtime() { return runtime; }
    @Override public String ownerId() { return ownerId; }

    @Override public synchronized boolean capabilityGranted(String capability) {
        return !closed && capability != null && grants.test(capability);
    }

    @Override public synchronized YConfigStore config(Map<String, ?> schema) throws IOException {
        requireOpen();
        return YAndroidConfig.writer(app, ownerId, schema);
    }

    @Override public synchronized YRootShell rootShell() {
        requireOpen();
        if (root == null) root = new YRootShell();
        return root;
    }

    @Override public synchronized YDiagnosticLog log() {
        requireOpen();
        if (log == null) {
            String process = Application.getProcessName();
            if (process == null || process.isEmpty()) process = app.getPackageName();
            File privateRoot = new File(app.getFilesDir(), "ycommon-features/" + ownerId);
            log = new YDiagnosticLog(privateRoot, ownerId, process, Process.myPid());
        }
        return log;
    }

    private void requireOpen() {
        if (closed) throw new IllegalStateException("feature host closed");
    }

    public synchronized boolean isClosed() { return closed; }

    @Override public synchronized void close() {
        if (closed) return;
        closed = true;
        if (log != null) {
            log.close();
            log = null;
        }
        if (root != null) {
            root.close();
            root = null;
        }
    }
}
