package com.yagay.hook.media;

import java.util.Objects;
import java.util.function.LongSupplier;

/** Session-bound, bounded protection for explicitly verified lifecycle pauses only.
 * Capture before a background transition and carry the ticket through asynchronous work.
 * The actual player and system retain authority over all other stop causes. */
public final class PlaybackProtection {
    public enum Cause { LIFECYCLE, USER, SYSTEM_MEDIA, AUDIO_FOCUS, END, ERROR, RELEASE, SWITCH, UNKNOWN }
    public enum Decision { ALLOW, BLOCK_LIFECYCLE }
    /** Content-free diagnostic evidence, safe to aggregate in the owner's log. */
    public enum Reason { VERIFIED_LIFECYCLE, NON_LIFECYCLE, STALE_SESSION, DISABLED, USER_HOLD,
        FOCUS_LOST, NOT_PLAYING, NO_TICKET, STALE_TRANSITION, EXPIRED }
    public record Report(Decision decision,Reason reason){}
    private enum Phase { FOREGROUND, LEAVING, BACKGROUND }
    public static final class Transition {
        private final long generation,started;
        private Transition(long generation,long started){this.generation=generation;this.started=started;}
        public long generation(){return generation;}
    }
    public static final class PauseTicket {
        private final Transition transition;
        private PauseTicket(Transition transition){this.transition=transition;}
    }
    private final long budgetNanos;
    private final LongSupplier clock;
    private long generation;
    private boolean playing,userHold,focusBlocked,selected,enabled=true;
    private Phase phase=Phase.FOREGROUND;
    private Transition active;
    public PlaybackProtection(long maxMillis){this(maxMillis,System::nanoTime);}
    PlaybackProtection(long maxMillis,LongSupplier clock){
        if(maxMillis<1||maxMillis>30000)throw new IllegalArgumentException("protection budget");
        budgetNanos=maxMillis*1_000_000L;this.clock=Objects.requireNonNull(clock);
    }
    /** Caller must allocate monotonically increasing identities, even across clear. */
    public synchronized void select(long token){
        if(token<=generation)throw new IllegalArgumentException("playback generation");
        generation=token;selected=true;playing=false;userHold=false;active=null;phase=Phase.FOREGROUND;
    }
    private boolean current(long token){return selected&&token==generation;}
    public synchronized void observe(long token,boolean actualPlaying){
        if(current(token)){playing=actualPlaying;if(!actualPlaying)active=null;}
    }
    public synchronized Transition beginBackground(long token){
        if(!enabled||!current(token)||phase!=Phase.FOREGROUND||!playing||userHold||focusBlocked)return null;
        phase=Phase.LEAVING;active=new Transition(token,clock.getAsLong());return active;
    }
    public synchronized boolean background(Transition transition){
        if(transition==null||transition!=active||phase!=Phase.LEAVING)return false;
        phase=Phase.BACKGROUND;return true;
    }
    /** Report environment even if no transition permit was issued. Never arms a permit. */
    public synchronized void background(long token){
        if(current(token))phase=Phase.BACKGROUND;
    }
    public synchronized void foreground(long token){
        if(current(token)){active=null;phase=Phase.FOREGROUND;}
    }
    public synchronized PauseTicket captureLifecycle(Transition transition){
        return valid(transition)?new PauseTicket(transition):null;
    }
    private boolean valid(Transition transition){return lifecycleReason(transition)==Reason.VERIFIED_LIFECYCLE;}
    private Reason lifecycleReason(Transition transition){
        if(!enabled)return Reason.DISABLED;
        if(userHold)return Reason.USER_HOLD;
        if(focusBlocked)return Reason.FOCUS_LOST;
        if(!playing)return Reason.NOT_PLAYING;
        if(transition==null)return Reason.NO_TICKET;
        if(transition!=active||!current(transition.generation)||phase==Phase.FOREGROUND)return Reason.STALE_TRANSITION;
        long elapsed=clock.getAsLong()-transition.started;
        return elapsed>=0&&elapsed<budgetNanos?Reason.VERIFIED_LIFECYCLE:Reason.EXPIRED;
    }
    public synchronized void manualPause(long token){
        if(current(token)){userHold=true;active=null;}
    }
    public synchronized void manualResume(long token){
        if(current(token)){userHold=false;active=null;}
    }
    public synchronized void focusLost(long token){
        if(current(token)){focusBlocked=true;active=null;}
    }
    public synchronized void focusGained(long token){
        if(current(token)&&focusBlocked){focusBlocked=false;active=null;}
    }
    public synchronized Decision decision(long token,Cause cause,PauseTicket ticket){
        return decisionReport(token,cause,ticket).decision();
    }
    public synchronized Report decisionReport(long token,Cause cause,PauseTicket ticket){
        Objects.requireNonNull(cause);
        if(!current(token))return new Report(Decision.ALLOW,Reason.STALE_SESSION);
        switch(cause){
            case USER:case SYSTEM_MEDIA:manualPause(token);break;
            case AUDIO_FOCUS:focusLost(token);break;
            case END:case ERROR:case RELEASE:case SWITCH:playing=false;active=null;break;
            case LIFECYCLE:
                Reason reason=lifecycleReason(ticket==null?null:ticket.transition);
                return new Report(reason==Reason.VERIFIED_LIFECYCLE?Decision.BLOCK_LIFECYCLE:Decision.ALLOW,reason);
            default:break;
        }
        return new Report(Decision.ALLOW,Reason.NON_LIFECYCLE);
    }
    /** Hot toggle, never re-arms an already issued or revoked transition. */
    public synchronized void setEnabled(boolean enabled){
        if(this.enabled!=enabled){this.enabled=enabled;active=null;}
    }
    public synchronized void clear(){
        selected=false;playing=false;userHold=false;focusBlocked=false;active=null;phase=Phase.FOREGROUND;
    }
}
