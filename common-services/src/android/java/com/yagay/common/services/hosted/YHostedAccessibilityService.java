package com.yagay.common.services.hosted;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import com.yagay.common.sdk.YCommonAndroid;

/** Metadata-only accessibility bridge. Never reads node text, types into other apps or logs content. */
public final class YHostedAccessibilityService extends AccessibilityService {
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event==null||event.getPackageName()==null)return;
        String pkg=event.getPackageName().toString();
        if(!pkg.matches("[A-Za-z0-9_.-]{1,80}"))return;
        try{YCommonAndroid.get().services().require(YHostedServices.class).events().publish(pkg,"accessibility","type_"+event.getEventType());}
        catch(RuntimeException|LinkageError ignored){}
    }
    @Override public void onInterrupt(){}
}
