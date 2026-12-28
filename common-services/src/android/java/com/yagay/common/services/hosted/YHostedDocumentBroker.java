package com.yagay.common.services.hosted;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.provider.DocumentsContract;
import java.util.Objects;
import java.util.function.Consumer;

/** Host-owned SAF tree picker. One pending request; no plugin Activity or permission request. */
public final class YHostedDocumentBroker implements AutoCloseable {
    public record Selection(Uri tree,boolean readable,boolean writable,String status){}
    private final Context app;
    private Runnable launcher;
    private Consumer<Selection> callback;
    private boolean inFlight,closed;
    private long generation;
    YHostedDocumentBroker(Context app){this.app=app;}
    private void main(){if(Looper.myLooper()!=Looper.getMainLooper())throw new IllegalStateException("main thread required");}
    public AutoCloseable bindTreeLauncher(Runnable launcher){
        main();Objects.requireNonNull(launcher);
        synchronized(this){if(closed)throw new IllegalStateException("broker closed");this.launcher=launcher;}
        return ()->{synchronized(this){if(this.launcher==launcher)this.launcher=null;}};
    }
    /** Close returned handle to abandon delivery when a plugin page is disposed. */
    public AutoCloseable requestTree(Consumer<Selection> callback){
        main();Objects.requireNonNull(callback);
        final long id;final Runnable launch;
        synchronized(this){
            if(closed||inFlight||launcher==null)throw new IllegalStateException("picker unavailable");
            id=++generation;inFlight=true;this.callback=callback;launch=launcher;
        }
        try{launch.run();}catch(RuntimeException error){
            synchronized(this){if(generation==id){this.callback=null;inFlight=false;}}
            throw error;
        }
        return ()->{synchronized(this){if(generation==id)this.callback=null;}};
    }
    /** The host ActivityResult callback alone completes the request. */
    public void completeTree(Uri tree){
        main();Consumer<Selection> deliver;
        synchronized(this){if(!inFlight)return;inFlight=false;deliver=callback;callback=null;}
        if(deliver==null)return;
        if(tree==null){deliver.accept(new Selection(null,false,false,"cancelled"));return;}
        if(!"content".equals(tree.getScheme())||!DocumentsContract.isTreeUri(tree)){deliver.accept(new Selection(null,false,false,"invalid"));return;}
        var resolver=app.getContentResolver();
        for(int flag:new int[]{Intent.FLAG_GRANT_READ_URI_PERMISSION,Intent.FLAG_GRANT_WRITE_URI_PERMISSION}){
            try{resolver.takePersistableUriPermission(tree,flag);}catch(SecurityException ignored){}
        }
        boolean readable=false,writable=false;
        for(var permission:resolver.getPersistedUriPermissions())if(tree.equals(permission.getUri())){
            readable|=permission.isReadPermission();writable|=permission.isWritePermission();
        }
        deliver.accept(new Selection(readable?tree:null,readable,writable,readable?"granted":"denied"));
    }
    @Override public synchronized void close(){closed=true;launcher=null;callback=null;inFlight=false;}
}
