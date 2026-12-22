package com.yagay.common.sdk.plugin;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.*;

/** Optional same-signed, explicitly allowlisted event-pull endpoint. Process-local bounded history;
 * session changes require clients to reset cursors. Only code-defined non-sensitive notifications. */
public final class YPluginEventProvider extends ContentProvider {
    public static final String SUFFIX=".ycommon.plugin.events", METHOD="read_events_v1";
    private static final String PREFS="ycommon_event_peers_v1";
    private static final int LIMIT=64;
    private static final Object LOCK=new Object();
    private static final ArrayDeque<Event> HISTORY=new ArrayDeque<>();
    private static final String SESSION=UUID.randomUUID().toString();
    private static long sequence;
    public record Event(long sequence,String topic,String code,long at){}
    public record Batch(String session,long latest,boolean gap,List<Event> events){}
    /** The app owner must explicitly choose the permitted recipients. No automatic peer authorization. */
    public static synchronized void allowPeer(Context owner,String pkg,boolean allowed){
        if(!YPluginProtocol.validPackage(pkg))throw new IllegalArgumentException("package");
        var prefs=owner.getSharedPreferences(PREFS,Context.MODE_PRIVATE);
        if(allowed){
            if(owner.getPackageManager().checkSignatures(pkg,owner.getPackageName())!=PackageManager.SIGNATURE_MATCH)
                throw new SecurityException("peer signature mismatch");
            if(!prefs.getBoolean(pkg,false)&&allowedPeers(owner).size()>=128)throw new IllegalStateException("peer limit");
            prefs.edit().putBoolean(pkg,true).apply();
        }else prefs.edit().remove(pkg).apply();
    }
    public static Set<String> allowedPeers(Context owner){
        Set<String> peers=new TreeSet<>();
        for(var e:owner.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getAll().entrySet()){
            if(Boolean.TRUE.equals(e.getValue())&&YPluginProtocol.validPackage(e.getKey()))peers.add(e.getKey());
        }
        return Collections.unmodifiableSet(peers);
    }
    public static boolean peerAllowed(Context owner,String pkg){
        if(!YPluginProtocol.validPackage(pkg))return false;
        return owner.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(pkg,false);
    }
    /** Publish only code-defined non-sensitive event IDs, no business record identifiers or commands.
     * Call from the provider's own app process (not an injected target process). */
    public static void publish(String topic,String code){
        if(!YPluginProtocol.validId(topic)||!YPluginProtocol.validId(code))throw new IllegalArgumentException("event");
        synchronized(LOCK){
            if(sequence==Long.MAX_VALUE)throw new IllegalStateException("event sequence exhausted");
            HISTORY.addLast(new Event(++sequence,topic,code,System.currentTimeMillis()));
            while(HISTORY.size()>LIMIT)HISTORY.removeFirst();
        }
    }
    @Override public boolean onCreate(){return true;}
    @Override public Bundle call(String method,String arg,Bundle extras){
        Context c=getContext();String caller=getCallingPackage();
        if(c==null||!YPluginProtocol.validPackage(caller)||
            c.getPackageManager().checkSignatures(Binder.getCallingUid(),android.os.Process.myUid())!=PackageManager.SIGNATURE_MATCH||
            !c.getSharedPreferences(PREFS,Context.MODE_PRIVATE).getBoolean(caller,false))throw new SecurityException("unauthorized event peer");
        if(!METHOD.equals(method)||arg!=null||extras==null||extras.size()!=2)throw new IllegalArgumentException("event query");
        String session=extras.getString("session","");long after=extras.getLong("after",-1);
        if(session.length()>80||after<0)throw new IllegalArgumentException("cursor");
        Bundle result=new Bundle();
        synchronized(LOCK){
            boolean reset=!SESSION.equals(session)||after>sequence;
            long cursor=reset?0:after;
            result.putString("session",SESSION);result.putLong("latest",sequence);
            result.putBoolean("gap",reset||(!HISTORY.isEmpty()&&cursor<HISTORY.getFirst().sequence()-1));
            ArrayList<Bundle> rows=new ArrayList<>();
            for(Event e:HISTORY)if(e.sequence()>cursor){
                Bundle row=new Bundle();row.putLong("seq",e.sequence());row.putString("topic",e.topic());row.putString("code",e.code());row.putLong("at",e.at());rows.add(row);
            }
            result.putParcelableArrayList("events",rows);
        }
        return result;
    }
    /** Worker thread, explicit peer, verify provider identity/signature. Null means unavailable/denied. */
    @SuppressWarnings("deprecation")
    public static Batch read(Context consumer,String owner,String session,long after){
        if(!YPluginProtocol.validPackage(owner)||session==null||session.length()>80||after<0)throw new IllegalArgumentException("event query");
        try{
            PackageManager pm=consumer.getPackageManager();String authority=owner+SUFFIX;
            var info=pm.resolveContentProvider(authority,0);
            if(info==null||!owner.equals(info.packageName)||!info.exported||
                pm.checkSignatures(owner,consumer.getPackageName())!=PackageManager.SIGNATURE_MATCH)return null;
            Bundle args=new Bundle();args.putString("session",session);args.putLong("after",after);
            Bundle result=consumer.getContentResolver().call(Uri.parse("content://"+authority),METHOD,null,args);
            if(result==null)return null;
            String next=result.getString("session","");long latest=result.getLong("latest",-1);
            ArrayList<Bundle> rows=result.getParcelableArrayList("events");
            if(next.length()>80||next.isEmpty()||latest<0||rows==null||rows.size()>LIMIT)return null;
            List<Event> events=new ArrayList<>();long last=0;
            for(Bundle row:rows){
                long seq=row.getLong("seq"),at=row.getLong("at");String topic=row.getString("topic"),code=row.getString("code");
                if(seq<=last||seq>latest||at<0||!YPluginProtocol.validId(topic)||!YPluginProtocol.validId(code))return null;
                events.add(new Event(seq,topic,code,at));last=seq;
            }
            return new Batch(next,latest,result.getBoolean("gap"),Collections.unmodifiableList(events));
        }catch(RuntimeException invalid){return null;}
    }
    @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
    @Override public String getType(Uri u){return null;}
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
