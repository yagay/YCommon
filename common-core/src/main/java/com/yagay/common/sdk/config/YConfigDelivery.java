package com.yagay.common.sdk.config;

/** Distinguishes persisted configuration from authenticated delivery and observed
 * application. A transport owns authentication; no acknowledgement implies effect. */
public final class YConfigDelivery {
    public enum State { PENDING, DELIVERED, APPLIED, FAILED }
    public record Status(long revision,State state,String code){}
    /** Exact local attempt identity, not an authentication token or wire credential. */
    public static final class Attempt {
        private final long revision,sequence;
        private Attempt(long revision,long sequence){this.revision=revision;this.sequence=sequence;}
        public long revision(){return revision;}
        public long sequence(){return sequence;}
    }
    private Status status=new Status(0,State.PENDING,"initial");
    private Attempt current;
    private long sequence;
    public synchronized Status status(){return status;}
    public synchronized boolean persisted(long revision){
        if(revision<=status.revision())return false;
        current=null;status=new Status(revision,State.PENDING,"persisted");return true;
    }
    /** Retry the same committed revision only after explicit failure. Old callbacks
     * cannot acknowledge the new attempt. The owner controls retry budget/schedule. */
    public synchronized Attempt beginAttempt(long revision){
        if(revision!=status.revision()||revision<=0||
            (status.state()!=State.PENDING&&status.state()!=State.FAILED)||
            (current!=null&&status.state()==State.PENDING))return null;
        if(sequence==Long.MAX_VALUE)throw new IllegalStateException("delivery attempt exhausted");
        current=new Attempt(revision,++sequence);
        status=new Status(revision,State.PENDING,"attempt");return current;
    }
    public synchronized boolean delivered(Attempt attempt){return current!=null&&current==attempt&&transition(attempt.revision(),State.PENDING,State.DELIVERED,"delivered");}
    public synchronized boolean applied(Attempt attempt){return current!=null&&current==attempt&&transition(attempt.revision(),State.DELIVERED,State.APPLIED,"observed");}
    public synchronized boolean failed(Attempt attempt,String code){return current!=null&&current==attempt&&fail(attempt.revision(),code);}
    // Legacy revision-only callbacks are not accepted in attempt mode.
    public synchronized boolean delivered(long revision){return current==null&&transition(revision,State.PENDING,State.DELIVERED,"delivered");}
    public synchronized boolean applied(long revision){return current==null&&transition(revision,State.DELIVERED,State.APPLIED,"observed");}
    public synchronized boolean failed(long revision,String code){return current==null&&fail(revision,code);}
    private boolean fail(long revision,String code){
        if(revision!=status.revision()||status.state()==State.APPLIED||status.state()==State.FAILED)return false;
        if(code==null||!code.matches("[A-Za-z0-9_.-]{1,64}"))throw new IllegalArgumentException("code");
        status=new Status(revision,State.FAILED,code);return true;
    }
    private boolean transition(long revision,State from,State to,String code){
        if(revision!=status.revision()||status.state()!=from)return false;
        status=new Status(revision,to,code);return true;
    }
}
