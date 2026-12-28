package com.yagay.common.sdk.plugin.hosted;

import android.content.Context;
import android.view.View;
import com.yagay.common.sdk.YCommon;

/** Trusted same-signer plugin, not a sandbox. No LSPosed framework objects are passed to plugins.
 * start/close are serialized on a worker; createPage runs on the host UI thread.
 * A failed start must release its own partial resources before throwing. */
public interface YHostedPlugin {
    default void bindResources(YHostedPluginResources resources) throws Exception {}
    default AutoCloseable start(Context application, YCommon common) throws Exception {
        throw new UnsupportedOperationException("plugin access required");
    }
    default AutoCloseable start(Context application, YCommon common, YHostedPluginAccess access) throws Exception {
        return start(application, common);
    }
    View createPage(Context themedContext);
    default java.util.List<YHostedTargetSpec> targetHooks(){return java.util.Collections.emptyList();}
    default java.util.List<YHostedHookRule> hookRules(){return java.util.Collections.emptyList();}
}
