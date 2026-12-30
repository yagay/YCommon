package com.yagay.common.services.hosted;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.common.sdk.plugin.hosted.YHostedTargetPayload;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Consumer;

/** Opt-in notification history feed from the sole host-owned listener.
 * No content is emitted to the shared event bus, diagnostics or cross-process hook settings.
 * Platform-redacted/secret notifications are never reconstructed. */
public final class YHostedNotificationFeed implements AutoCloseable {
    public record Entry(String packageName,String keyDigest,long postedAt,long observedAt,String event,
                        String category,String channel,boolean ongoing,boolean redacted,String title,String text,
                        boolean clearable,boolean groupSummary,boolean bubble,boolean fullscreen,
                        int flags,int visibility,int number,String groupDigest){}
    private record Subscription(Set<String> packages,boolean allApps,boolean content,Consumer<Entry> consumer){}
    private final Map<Long,Subscription> subscriptions=new LinkedHashMap<>();
    private long sequence;
    private boolean closed;
    /** Caller owns explicit opt-in settings and closes on disable. All apps is never implicit. */
    public synchronized AutoCloseable subscribe(Collection<String> packages,boolean allApps,boolean content,Consumer<Entry> consumer){
        Objects.requireNonNull(consumer);
        Set<String> targets=new HashSet<>(packages);
        if(targets.size()>512||targets.stream().anyMatch(p->!YPluginProtocol.validPackage(p)))throw new IllegalArgumentException("notification packages");
        if(!allApps&&targets.isEmpty())throw new IllegalArgumentException("select packages");
        if(closed||subscriptions.size()>=16)throw new IllegalStateException("notification feed unavailable");
        long id=++sequence;
        subscriptions.put(id,new Subscription(Collections.unmodifiableSet(targets),allApps,content,consumer));
        return ()->{synchronized(this){subscriptions.remove(id);}};
    }
    private static String limit(CharSequence value,int max){
        if(value==null)return "";
        return value.length()>max?value.subSequence(0,max).toString():value.toString();
    }
    void dispatch(StatusBarNotification sbn,String event){
        if(sbn==null||sbn.getNotification()==null||sbn.getKey()==null)return;
        String pkg=sbn.getPackageName();
        if(!YPluginProtocol.validPackage(pkg))return;
        List<Subscription> copy;
        synchronized(this){if(closed||subscriptions.isEmpty())return;copy=new ArrayList<>(subscriptions.values());}
        var n=sbn.getNotification();
        String key=YHostedTargetPayload.sha256(sbn.getKey().getBytes(StandardCharsets.UTF_8));
        String groupDigest=sbn.getGroupKey()==null?"":YHostedTargetPayload.sha256(sbn.getGroupKey().getBytes(StandardCharsets.UTF_8));
        boolean groupSummary=false;
        try{groupSummary=n.extras!=null&&n.extras.getBoolean("android.isGroupSummary",false);}catch(RuntimeException|LinkageError ignored){}
        boolean bubble=false;
        try{bubble=n.getBubbleMetadata()!=null;}catch(RuntimeException|LinkageError ignored){}
        boolean fullscreen=n.fullScreenIntent!=null;
        boolean clearable=sbn.isClearable();
        int flags=n.flags,visibility=n.visibility,number=n.number;
        for(var sub:copy){
            if(!sub.allApps()&&!sub.packages().contains(pkg))continue;
            boolean redacted=!sub.content()||n.visibility==Notification.VISIBILITY_SECRET||!"posted".equals(event);
            String title="",body="";
            if(!redacted){
                try{
                    Bundle e=n.extras;
                    if(e!=null){
                        title=limit(e.getCharSequence(Notification.EXTRA_TITLE_BIG),512);
                        if(title.isEmpty())title=limit(e.getCharSequence(Notification.EXTRA_TITLE),512);
                        body=limit(e.getCharSequence(Notification.EXTRA_BIG_TEXT),4096);
                        if(body.isEmpty())body=limit(e.getCharSequence(Notification.EXTRA_TEXT),4096);
                    }
                }catch(RuntimeException|LinkageError bad){redacted=true;title="";body="";}
            }
            try{sub.consumer().accept(new Entry(pkg,key,sbn.getPostTime(),System.currentTimeMillis(),event,
                limit(n.category,128),limit(n.getChannelId(),256),sbn.isOngoing(),redacted,title,body,
                clearable,groupSummary,bubble,fullscreen,flags,visibility,number,groupDigest));}
            catch(RuntimeException|LinkageError ignored){}
        }
    }
    @Override public synchronized void close(){closed=true;subscriptions.clear();}
}
