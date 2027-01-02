package com.yagay.common.hook.modern;

import android.content.SharedPreferences;
import android.util.Log;
import com.yagay.common.sdk.diagnostic.YFeatureRegistry;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import io.github.libxposed.api.XposedModule;
import java.util.Objects;

/**
 * Standalone libxposed API 102 module scaffold: one module id, one process, one hook dispatcher and
 * one feature registry. Target callbacks receive a scoped {@link Target}; registrations should be
 * kept through {@link YModernHooks.Scope} and released when the target generation stops. Hot reload
 * is rejected by default; restart the target process after updating the module.
 */
public abstract class YModernModule extends XposedModule {
    public record Target(String packageName, String processName, ClassLoader classLoader, boolean firstPackage,
                         YModernHooks hooks, YFeatureRegistry features, YModernModule module) {
        public SharedPreferences remotePreferences(String group) {
            return module.remotePreferences(group);
        }

        public void logInfo(String message) {
            module.log(Log.INFO, module.logTag(), message);
        }

        public void logWarning(String message) {
            module.log(Log.WARN, module.logTag(), message);
        }
    }

    private final String moduleId;
    private String processName = "";
    private YModernHooks hooks;
    private YFeatureRegistry features;
    private boolean ready;

    protected YModernModule(String moduleId) {
        if (!YPluginProtocol.validId(moduleId)) throw new IllegalArgumentException("module id");
        this.moduleId = moduleId;
    }

    public final String moduleId() { return moduleId; }
    public final String processName() { return processName; }
    public final boolean isReady() { return ready; }
    public final YModernHooks hooks() { return hooks; }
    public final YFeatureRegistry features() { return features; }

    protected String logTag() {
        return "YCommon." + moduleId;
    }

    /** Override to limit which package/process receives target callbacks. */
    protected boolean acceptsTarget(String packageName, String processName) {
        return true;
    }

    /** Called once after the API 102 dispatcher and feature registry are ready. */
    protected void onModuleReady() {}

    /** Called for each accepted package process after the app class loader exists. */
    protected abstract void onTargetReady(Target target);

    /** Called for system_server; the default does nothing. */
    protected void onSystemServer(Target target) {}

    public final SharedPreferences remotePreferences(String group) {
        return getRemotePreferences(Objects.requireNonNull(group));
    }

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        processName = param.getProcessName() == null ? "" : param.getProcessName();
        try {
            if (getApiVersion() < 102) {
                log(Log.WARN, logTag(), "libxposed API 102 required");
                return;
            }
            hooks = new YModernHooks(this, moduleId, 3,
                    error -> log(Log.WARN, logTag(), "hook callback error", error));
            features = new YFeatureRegistry();
            ready = true;
            log(Log.INFO, logTag(), "module ready process=" + processName);
            onModuleReady();
        } catch (RuntimeException | LinkageError error) {
            hooks = null;
            features = null;
            ready = false;
            log(Log.WARN, logTag(), "module init failed", error);
        }
    }

    @Override
    public void onPackageReady(PackageReadyParam param) {
        if (!ready || hooks == null || features == null) return;
        String targetPackage = param.getPackageName() == null ? "" : param.getPackageName();
        if (!acceptsTarget(targetPackage, processName)) return;
        Target target = new Target(targetPackage, processName, param.getClassLoader(),
                param.isFirstPackage(), hooks, features, this);
        try {
            onTargetReady(target);
        } catch (RuntimeException | LinkageError error) {
            log(Log.WARN, logTag(), "target ready failed", error);
        }
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        if (!ready || hooks == null || features == null) return;
        Target target = new Target("android", processName, param.getClassLoader(),
                true, hooks, features, this);
        try {
            onSystemServer(target);
        } catch (RuntimeException | LinkageError error) {
            log(Log.WARN, logTag(), "system server hook failed", error);
        }
    }
}
