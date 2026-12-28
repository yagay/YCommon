package com.yagay.common.sdk.plugin.hosted;

/** Separate process entry, loaded only after framework scope and package/process checks. */
public interface YHostedTargetPlugin {
    void attach(YHostedTargetContext context) throws Exception;
}
