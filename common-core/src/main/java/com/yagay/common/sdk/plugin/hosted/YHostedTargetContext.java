package com.yagay.common.sdk.plugin.hosted;

import java.lang.reflect.Executable;
import java.util.List;
import java.util.Map;

/** Framework-neutral target SDK. Hook calls are valid only during their callback. */
public interface YHostedTargetContext {
    /** Host-local YEventBus topic; plugin publishes after committing non-secret target settings. */
    String REFRESH_TOPIC="hosted.target.refresh";
    /** Rate-limited structured target event; no actual notification, URL or file contents. */
    void event(String code);
    String targetPackage();
    String process();
    ClassLoader targetLoader();
    /** Small non-secret settings from the manager; never transfer passwords or private history. */
    Map<String,String> config();
    /** Register during attach only; Common owns the physical framework registration. */
    void hook(Executable target,int priority,Hook hook);
    @FunctionalInterface interface Hook { Object intercept(Call call) throws Throwable; }
    interface Call {
        Object receiver();
        List<Object> arguments();
        Object proceed() throws Throwable;
        Object proceed(Object[] replacement) throws Throwable;
    }
}
