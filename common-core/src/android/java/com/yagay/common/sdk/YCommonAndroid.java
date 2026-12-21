package com.yagay.common.sdk;

import android.app.Application;
import android.os.Process;
import java.io.File;
import java.util.Objects;

/** Explicit per-process Application initialization; never retains an Activity. */
public final class YCommonAndroid {
    private static YCommon instance;
    private static boolean initializing;
    private YCommonAndroid() {}
    public static synchronized YCommon init(Application application, YCommon.Options options) {
        Objects.requireNonNull(application);
        if (initializing) throw new IllegalStateException("reentrant SDK initialization");
        if (instance != null && instance.state() != YCommon.State.CLOSED)
            throw new IllegalStateException("YCommon already initialized in this process");
        initializing = true;
        try {
            String process = Application.getProcessName();
            // Separate private log directories for each process.
            String hash = java.util.UUID.nameUUIDFromBytes(process.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
            File directory = new File(application.getFilesDir(), "ycommon/logs/" + hash);
            instance = YCommon.init(directory, process, Process.myPid(), options);
            return instance;
        } finally { initializing = false; }
    }
    public static synchronized YCommon get() {
        if (instance == null || instance.state() != YCommon.State.RUNNING)
            throw new IllegalStateException("YCommon has not been initialized");
        return instance;
    }
}
