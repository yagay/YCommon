package com.yagay.common.services.hosted;

import android.app.Notification;
import android.app.Person;
import android.os.Bundle;
import android.os.Parcelable;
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
                        int flags,int visibility,int number,String groupDigest,
                        String subText,String summaryText,String actions,boolean silent,
                        boolean foregroundService,boolean conversation,int progress,
                        int progressMax,boolean progressIndeterminate){
        public Entry(String packageName,String keyDigest,long postedAt,long observedAt,String event,
                     String category,String channel,boolean ongoing,boolean redacted,String title,String text,
                     boolean clearable,boolean groupSummary,boolean bubble,boolean fullscreen,
                     int flags,int visibility,int number,String groupDigest){
            this(packageName,keyDigest,postedAt,observedAt,event,category,channel,ongoing,redacted,title,text,
                clearable,groupSummary,bubble,fullscreen,flags,visibility,number,groupDigest,
                "","","",false,false,false,0,0,false);
        }
    }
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
    private static String first(Bundle extras,int max,String... keys){
        if(extras==null)return "";
        for(String key:keys){
            try{
                String value=limit(extras.getCharSequence(key),max).trim();
                if(!value.isEmpty())return value;
            }catch(RuntimeException|LinkageError ignored){}
        }
        return "";
    }
    private static String joinLines(CharSequence[] lines,int max){
        if(lines==null||lines.length==0)return "";
        StringBuilder out=new StringBuilder();
        for(CharSequence line:lines){
            if(line==null)continue;
            String value=line.toString().trim();
            if(value.isEmpty()||out.indexOf(value)>=0)continue;
            if(out.length()>0)out.append('\n');
            out.append(value);
            if(out.length()>=max)break;
        }
        return limit(out,max);
    }
    private static String messagesText(Bundle extras,int max){
        if(extras==null)return "";
        StringBuilder out=new StringBuilder();
        for(String key:new String[]{Notification.EXTRA_MESSAGES,Notification.EXTRA_HISTORIC_MESSAGES}){
            try{
                Parcelable[] messages=extras.getParcelableArray(key);
                if(messages==null)continue;
                for(Parcelable item:messages){
                    if(!(item instanceof Bundle message))continue;
                    String text=limit(message.getCharSequence("text"),2048).trim();
                    if(text.isEmpty())continue;
                    String sender=limit(message.getCharSequence("sender"),256).trim();
                    try{
                        Object person=message.getParcelable("sender_person");
                        if(person instanceof Person named&&named.getName()!=null){
                            String name=named.getName().toString().trim();
                            if(!name.isEmpty())sender=name;
                        }
                    }catch(RuntimeException|LinkageError ignored){}
                    if(out.length()>0)out.append('\n');
                    if(!sender.isEmpty())out.append(sender).append(": ");
                    out.append(text);
                    if(out.length()>=max)return limit(out,max);
                }
            }catch(RuntimeException|LinkageError ignored){}
        }
        return limit(out,max);
    }
    private static String mergeText(int max,String... values){
        LinkedHashSet<String> parts=new LinkedHashSet<>();
        for(String raw:values){
            if(raw==null)continue;
            String value=raw.trim();
            if(value.isEmpty())continue;
            boolean covered=false;
            for(String existing:new ArrayList<>(parts)){
                if(existing.contains(value)){covered=true;break;}
                if(value.contains(existing))parts.remove(existing);
            }
            if(!covered)parts.add(value);
        }
        return limit(String.join("\n",parts),max);
    }
    private static String actionsText(Notification n,int max){
        if(n==null||n.actions==null)return "";
        StringBuilder out=new StringBuilder();
        for(Notification.Action action:n.actions){
            if(action==null||action.title==null)continue;
            String title=action.title.toString().trim();
            if(title.isEmpty())continue;
            if(out.length()>0)out.append(" · ");
            out.append(title);
            if(out.length()>=max)break;
        }
        return limit(out,max);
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
        try{bubble=n.getBubbleMetadata()!=null||(n.flags&Notification.FLAG_BUBBLE)!=0;}catch(RuntimeException|LinkageError ignored){}
        boolean fullscreen=n.fullScreenIntent!=null;
        boolean clearable=sbn.isClearable();
        int flags=n.flags,visibility=n.visibility,number=n.number;
        boolean foreground=(flags&Notification.FLAG_FOREGROUND_SERVICE)!=0;
        boolean silent=false;
        try{silent=n.sound==null&&n.vibrate==null&&(n.defaults&(Notification.DEFAULT_SOUND|Notification.DEFAULT_VIBRATE))==0;}
        catch(RuntimeException|LinkageError ignored){}
        boolean conversation=Notification.CATEGORY_MESSAGE.equals(n.category);
        int progress=0,progressMax=0;
        boolean progressIndeterminate=false;
        try{
            Bundle e=n.extras;
            if(e!=null){
                conversation=conversation||e.getBoolean("android.isConversation",false);
                progress=e.getInt(Notification.EXTRA_PROGRESS,0);
                progressMax=e.getInt(Notification.EXTRA_PROGRESS_MAX,0);
                progressIndeterminate=e.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE,false);
            }
        }catch(RuntimeException|LinkageError ignored){}
        String actions=actionsText(n,1024);
        for(var sub:copy){
            if(!sub.allApps()&&!sub.packages().contains(pkg))continue;
            boolean redacted=!sub.content()||n.visibility==Notification.VISIBILITY_SECRET||!"posted".equals(event);
            String title="",body="",subText="",summaryText="";
            if(!redacted){
                try{
                    Bundle e=n.extras;
                    if(e!=null){
                        title=first(e,512,Notification.EXTRA_TITLE_BIG,Notification.EXTRA_TITLE);
                        String bigText=first(e,8192,Notification.EXTRA_BIG_TEXT);
                        String lines=joinLines(e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES),4096);
                        String messages=messagesText(e,4096);
                        String text=first(e,4096,Notification.EXTRA_TEXT);
                        body=mergeText(8192,bigText,messages,lines,text);
                        subText=first(e,512,Notification.EXTRA_SUB_TEXT,Notification.EXTRA_INFO_TEXT);
                        summaryText=first(e,512,Notification.EXTRA_SUMMARY_TEXT);
                    }
                }catch(RuntimeException|LinkageError bad){redacted=true;title="";body="";subText="";summaryText="";}
            }
            try{sub.consumer().accept(new Entry(pkg,key,sbn.getPostTime(),System.currentTimeMillis(),event,
                limit(n.category,128),limit(n.getChannelId(),256),sbn.isOngoing(),redacted,title,body,
                clearable,groupSummary,bubble,fullscreen,flags,visibility,number,groupDigest,
                subText,summaryText,redacted?"":actions,silent,foreground,conversation,
                progress,progressMax,progressIndeterminate));}
            catch(RuntimeException|LinkageError ignored){}
        }
    }
    @Override public synchronized void close(){closed=true;subscriptions.clear();}
}
