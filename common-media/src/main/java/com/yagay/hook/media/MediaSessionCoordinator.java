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
    public MediaSessionCoordinator(Player player,Session session){this.player=java.util.Objects.requireNonNull(player);this.session=java.util.Objects.requireNonNull(session);}
    /** Owner event loop only. Replace identity before a new player starts publishing. */
    public long select(String mediaId,long duration){resumeGeneration=-1;state=new State(++generation,mediaId,0,Math.max(0,duration),false,false,false);session.publish(state);return generation;}
    public boolean observe(long token,long position,long duration,boolean playing){
        if(state==null||state.generation()!=token)return false;
        long d=Math.max(0,duration);long pos=Math.max(0,d==0?position:Math.min(position,d));
        state=new State(token,state.mediaId(),pos,d,playing,state.background(),state.locked());session.publish(state);return true;
    }
    public void environment(boolean background,boolean locked){
        if(state==null)return;state=new State(state.generation(),state.mediaId(),state.position(),state.duration(),state.playing(),background,locked);session.publish(state);
    }
    public void focus(Focus focus){
        if(state==null)return;
        switch(focus){
            case LOSS:resumeGeneration=-1;player.pause();break;
            case TRANSIENT_LOSS:if(state.playing())resumeGeneration=state.generation();player.pause();break;
            case DUCK:player.duck(true);break;
            case GAIN:player.duck(false);if(resumeGeneration==state.generation()){resumeGeneration=-1;player.resume();}break;
        }
    }
    public void pause(){resumeGeneration=-1;player.pause();}
    public void resume(){resumeGeneration=-1;player.resume();}
    public void seek(long millis){if(state!=null)player.seek(Math.max(0,state.duration()==0?millis:Math.min(millis,state.duration())));}
    public void next(){resumeGeneration=-1;player.next();}
    public void previous(){resumeGeneration=-1;player.previous();}
    public State snapshot(){return state;}
    public void clear(){state=null;resumeGeneration=-1;generation++;session.clear();}
}
