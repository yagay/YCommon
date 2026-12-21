package com.yagay.common.sdk.locale;

import android.content.Context;
import java.util.concurrent.atomic.AtomicReference;

/** Feed only authenticated configuration snapshots through the owning module's existing transport. */
public final class YHookLocale {
    private final AtomicReference<String> choice = new AtomicReference<>(YLocalePolicy.SYSTEM);
    public boolean update(String effective) {
        YLocalePolicy.validate(effective,false);
        return !choice.getAndSet(effective).equals(effective);
    }
    public String choice() { return choice.get(); }
    public Context resources(Context moduleContext) { return YLocaleManager.localizedContext(moduleContext, choice()); }
    public String text(Context moduleContext,int resourceId,Object... args) {
        Context localized = resources(moduleContext);
        return args.length == 0 ? localized.getString(resourceId) : localized.getString(resourceId,args);
    }
}
