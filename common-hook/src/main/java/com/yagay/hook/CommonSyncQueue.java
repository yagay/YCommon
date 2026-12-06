package com.yagay.hook;

/** Coalesces framework/provider invalidations while one snapshot write is running.
 * Caller owns execution and debounce; stale completions cannot consume new work. */
public final class CommonSyncQueue {
    public record Ticket(long serial,boolean provider){}
    private boolean pending,provider;
    private long serial;
    private Ticket active;
    public synchronized void request(boolean allowProvider){pending=true;provider|=allowProvider;}
    public synchronized boolean pending(){return pending;}
    public synchronized boolean busy(){return active!=null;}
    public synchronized Ticket begin(){
        if(active!=null||!pending)return null;
        active=new Ticket(++serial,provider);pending=false;provider=false;return active;
    }
    public synchronized boolean complete(Ticket ticket){
        if(ticket==null||ticket!=active)return false;active=null;return true;
    }
}
