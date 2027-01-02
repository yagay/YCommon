package com.yagay.hook.media;

/** Adapter for actual player/MediaSession implementations; state changes must be confirmed by the player. */
public final class MediaSessionCoordinator {
    public enum Focus { GAIN, LOSS, TRANSIENT_LOSS, DUCK }
    public record State(long generation,String mediaId,long position,long duration,boolean playing,boolean background,boolean locked){}
    public interface Player {void pause();void resume();void seek(long millis);void next();void previous();void duck(boolean enabled);}
    public interface Session {void publish(State state);void clear();}
    private final Player player;
    private final Session session;
    private final PlaybackProtection protection;
    private State state;
    private long generation;
    private long resumeGeneration=-1;
    private boolean userHold,permanentLoss,background,locked;
    public MediaSessionCoordinator(Player player,Session session){this(player,session,2000);}
    public MediaSessionCoordinator(Player player,Session session,long protectionMillis){
        this.player=java.util.Objects.requireNonNull(player);this.session=java.util.Objects.requireNonNull(session);
        protection=new PlaybackProtection(protectionMillis);
    }
    /** Explicit opt-in path, called before the verified lifecycle transition. */
    public PlaybackProtection protection(){return protection;}
    /** Owner event loop only. Replace identity before a new player starts publishing. */
    public long select(String mediaId,long duration){resumeGeneration=-1;userHold=false;state=new State(++generation,mediaId,0,Math.max(0,duration),false,background,locked);protection.select(generation);if(background)protection.background(generation);session.publish(state);return generation;}
    public boolean observe(long token,long position,long duration,boolean playing){
        if(state==null||state.generation()!=token)return false;
        long d=Math.max(0,duration);long pos=Math.max(0,d==0?position:Math.min(position,d));
        state=new State(token,state.mediaId(),pos,d,playing,state.background(),state.locked());protection.observe(token,playing);session.publish(state);return true;
    }
    public void environment(boolean background,boolean locked){
        boolean wasBackground=this.background;
        this.background=background;this.locked=locked;
        if(state==null)return;
        if(background)protection.background(state.generation());
        else if(wasBackground)protection.foreground(state.generation());
        state=new State(state.generation(),state.mediaId(),state.position(),state.duration(),state.playing(),background,locked);session.publish(state);
    }
    public void focus(Focus focus){if(state!=null)focus(state.generation(),focus);}
    /** Asynchronous focus listeners should capture the selected generation. */
    public boolean focus(long token,Focus focus){
        if(state==null||state.generation()!=token)return false;
        switch(java.util.Objects.requireNonNull(focus)){
            case LOSS:protection.focusLost(token);permanentLoss=true;resumeGeneration=-1;player.pause();break;
            case TRANSIENT_LOSS:
                protection.focusLost(token);
                if(!userHold&&!permanentLoss&&state.playing())resumeGeneration=token;
                player.pause();break;
            case DUCK:player.duck(true);break;
            case GAIN:
                protection.focusGained(token);
                permanentLoss=false;player.duck(false);
                boolean resume=!userHold&&resumeGeneration==token;
                resumeGeneration=-1;
                if(resume)player.resume();
                break;
        }
        return true;
    }
    public void pause(){if(state!=null)protection.manualPause(state.generation());userHold=true;resumeGeneration=-1;player.pause();}
    public void resume(){if(state!=null)protection.manualResume(state.generation());userHold=false;resumeGeneration=-1;player.resume();}
    public void seek(long millis){if(state!=null)player.seek(Math.max(0,state.duration()==0?millis:Math.min(millis,state.duration())));}
    public void next(){if(state!=null)protection.decision(state.generation(),PlaybackProtection.Cause.SWITCH,null);userHold=true;resumeGeneration=-1;player.next();}
    public void previous(){if(state!=null)protection.decision(state.generation(),PlaybackProtection.Cause.SWITCH,null);userHold=true;resumeGeneration=-1;player.previous();}
    public State snapshot(){return state;}
    public void clear(){protection.clear();state=null;userHold=false;permanentLoss=false;resumeGeneration=-1;generation++;session.clear();}
}
