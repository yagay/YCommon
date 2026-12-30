package com.yagay.common.sdk.plugin.hosted;

import android.content.Context;

/** Java-friendly hosted plugin page contract. common-compose renders the spec and reports row events here. */
public interface YHostedPagePlugin extends YHostedPlugin {
    YHostedPageSpec pageSpec(Context themedContext);

    /** Return true when the page should reload its spec after the event. */
    default boolean onPageEvent(String rowId, String value) { return false; }
}
