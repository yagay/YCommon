package com.yagay.hook.media;

/** Adapter for actual player/MediaSession implementations; state changes must be confirmed by the player. */
public final class MediaSessionCoordinator {
    public enum Focus { GAIN, LOSS, TRANSIENT_LOSS, DUCK }
    public record State(long generation,String mediaId,long position,long duration,boolean playing,boolean background,boolean locked){}
    public interface Player {void pause();void resume();void seek(long millis);void next();void previous();void duck(boolean enabled);}
    public interface Session {void publish(State state);void clear();}
    private final Player player;
    private final Session session;
    private State state;
    private long generation;
    private long resumeGeneration=-1;
    private boolean userHold,permanentLoss,background,locked;
    public MediaSessionCoordinator(Player player,Session session){this.player=java.util.Objects.requireNonNull(player);this.session=java.util.Objects.requireNonNull(session);}
    /** Owner event loop only. Replace identity before a new player starts publishing. */
    public long select(String mediaId,long duration){resumeGeneration=-1;userHold=false;state=new State(++generation,mediaId,0,Math.max(0,duration),false,background,locked);session.publish(state);return generation;}
    public boolean observe(long token,long position,long duration,boolean playing){
        if(state==null||state.generation()!=token)return false;
        long d=Math.max(0,duration);long pos=Math.max(0,d==0?position:Math.min(position,d));
        state=new State(token,state.mediaId(),pos,d,playing,state.background(),state.locked());session.publish(state);return true;
    }
    public void environment(boolean background,boolean locked){
        this.background=background;this.locked=locked;
        if(state==null)return;state=new State(state.generation(),state.mediaId(),state.position(),state.duration(),state.playing(),background,locked);session.publish(state);
    }
    public void focus(Focus focus){if(state!=null)focus(state.generation(),focus);}
    /** Asynchronous focus listeners should capture the selected generation. */
    public boolean focus(long token,Focus focus){
        if(state==null||state.generation()!=token)return false;
        switch(java.util.Objects.requireNonNull(focus)){
            case LOSS:permanentLoss=true;resumeGeneration=-1;player.pause();break;
            case TRANSIENT_LOSS:
                if(!userHold&&!permanentLoss&&state.playing())resumeGeneration=token;
                player.pause();break;
            case DUCK:player.duck(true);break;
            case GAIN:
                permanentLoss=false;player.duck(false);
                boolean resume=!userHold&&resumeGeneration==token;
                resumeGeneration=-1;
                if(resume)player.resume();
                break;
        }
        return true;
    }
    public void pause(){userHold=true;resumeGeneration=-1;player.pause();}
    public void resume(){userHold=false;resumeGeneration=-1;player.resume();}
    public void seek(long millis){if(state!=null)player.seek(Math.max(0,state.duration()==0?millis:Math.min(millis,state.duration())));}
    public void next(){userHold=true;resumeGeneration=-1;player.next();}
    public void previous(){userHold=true;resumeGeneration=-1;player.previous();}
    public State snapshot(){return state;}
    public void clear(){state=null;userHold=false;permanentLoss=false;resumeGeneration=-1;generation++;session.clear();}
}
