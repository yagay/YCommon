package com.yagay.common.services.feature;

import android.content.Context;
import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.config.YConfigStore;
import com.yagay.common.sdk.diagnostic.YDiagnosticLog;
import com.yagay.common.sdk.privilege.YRootShell;
import java.io.IOException;
import java.util.Map;

/** Explicit host boundary for an app-level feature shell. The host owns process initialization,
 * capability consent, configuration ownership, diagnostics and optional root access. */
public interface YFeatureHost {
    Context context();
    YCommon runtime();
    String ownerId();
    boolean capabilityGranted(String capability);
    YConfigStore config(Map<String, ?> schema) throws IOException;
    YRootShell rootShell();
    YDiagnosticLog log();
}
