package com.yagay.hook;

/** A layout mutation can defer drawing once, never indefinitely. One instance per observed root. */
public final class CommonFirstFrameBudget {
    private boolean deferred;
    public boolean allowDraw(boolean layoutChanged) {
        if(layoutChanged&&!deferred){deferred=true;return false;}
        deferred=false;
        return true;
    }
    public void reset(){deferred=false;}
}
