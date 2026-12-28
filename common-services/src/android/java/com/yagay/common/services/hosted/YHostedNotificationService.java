package com.yagay.common.services.hosted;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import com.yagay.common.sdk.YCommonAndroid;

/** Host-owned service. Metadata events are emitted only while the user grants listener access. */
public final class YHostedNotificationService extends NotificationListenerService {
    @Override public void onNotificationPosted(StatusBarNotification sbn){emit(sbn,"posted");}
    @Override public void onNotificationRemoved(StatusBarNotification sbn){emit(sbn,"removed");}
    private void emit(StatusBarNotification sbn,String code){
        if(sbn==null)return;
        String pkg=sbn.getPackageName();
        if(pkg==null)return;
        try{
            var service=YCommonAndroid.get().services().require(YHostedServices.class);
            if(pkg.matches("[A-Za-z0-9_.-]{1,80}"))service.events().publish(pkg,"notification",code);
            if(service.notificationListenerAuthorized())service.notificationFeed().dispatch(sbn,code);
        }
        catch(RuntimeException|LinkageError ignored){}
    }
}
