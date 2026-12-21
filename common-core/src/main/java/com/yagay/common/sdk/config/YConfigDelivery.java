package com.yagay.common.sdk.config;

import java.util.Objects;
/** Distinguishes a persisted configuration from an authenticated delivery and an observed application.
 * Transport supplies acknowledgement; never equate a sent message with effect. */
public final class YConfigDelivery {
    public enum State { PENDING, DELIVERED, APPLIED, FAILED }
    public record Status(long revision,State state,String code){}
    private Status status=new Status(0,State.PENDING,"initial");
    public synchronized Status status(){return status;}
    public synchronized boolean persisted(long revision){
        if(revision<=status.revision())return false;
        status=new Status(revision,State.PENDING,"persisted");return true;
    }
    public synchronized boolean delivered(long revision){return transition(revision,State.PENDING,State.DELIVERED,"delivered");}
    public synchronized boolean applied(long revision){return transition(revision,State.DELIVERED,State.APPLIED,"observed");}
    public synchronized boolean failed(long revision,String code){
        if(revision!=status.revision()||status.state()==State.APPLIED||status.state()==State.FAILED)return false;
        if(code==null||!code.matches("[A-Za-z0-9_.-]{1,64}"))throw new IllegalArgumentException("code");
        status=new Status(revision,State.FAILED,code);return true;
    }
    private boolean transition(long revision,State from,State to,String code){
        if(revision!=status.revision()||status.state()!=from)return false;
        status=new Status(revision,to,code);return true;
    }
}
