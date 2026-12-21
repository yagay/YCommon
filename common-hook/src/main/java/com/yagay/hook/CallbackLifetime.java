package com.yagay.hook;
/** Immediately rejects new work after close request; cleanup can be performed on its owner thread. */
public final class CallbackLifetime {
    private enum State { ACTIVE, CLOSING, CLOSED }
    private volatile State state=State.ACTIVE;
    public boolean active(){return state==State.ACTIVE;}
    public synchronized boolean requestClose(){
        if(state!=State.ACTIVE)return false;state=State.CLOSING;return true;
    }
    public synchronized boolean finishClose(){
        if(state!=State.CLOSING)return false;state=State.CLOSED;return true;
    }
}
