package com.yagay.hook.media;

public final class MediaSessionCoordinatorTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static final class Player implements MediaSessionCoordinator.Player {
        int pauses,resumes;public void pause(){pauses++;}public void resume(){resumes++;}
        public void seek(long ms){}public void next(){}public void previous(){}public void duck(boolean enabled){}
    }
    public static void main(String[] args){
        Player p=new Player();
        MediaSessionCoordinator c=new MediaSessionCoordinator(p,new MediaSessionCoordinator.Session(){
            public void publish(MediaSessionCoordinator.State state){} public void clear(){}
        });
        c.environment(true,true);
        long a=c.select("a",100);
        check(c.snapshot().background()&&c.snapshot().locked());
        c.observe(a,0,100,true);
        c.focus(MediaSessionCoordinator.Focus.TRANSIENT_LOSS);
        c.pause();
        // A delayed duplicate notification must not recreate a resume permit.
        c.focus(MediaSessionCoordinator.Focus.TRANSIENT_LOSS);
        c.focus(MediaSessionCoordinator.Focus.GAIN);
        check(p.resumes==0);
        c.resume();c.observe(a,1,100,true);
        c.focus(MediaSessionCoordinator.Focus.TRANSIENT_LOSS);
        c.focus(MediaSessionCoordinator.Focus.GAIN);check(p.resumes==2);
        c.focus(MediaSessionCoordinator.Focus.LOSS);
        c.focus(MediaSessionCoordinator.Focus.TRANSIENT_LOSS);
        c.focus(MediaSessionCoordinator.Focus.GAIN);check(p.resumes==2);
        long b=c.select("b",100);
        check(c.snapshot().background()&&c.snapshot().locked());
        check(!c.focus(a,MediaSessionCoordinator.Focus.LOSS));
        check(c.observe(b,0,100,true));
        check(c.focus(b,MediaSessionCoordinator.Focus.TRANSIENT_LOSS));
        check(c.focus(b,MediaSessionCoordinator.Focus.GAIN));
        check(p.resumes==3);
        c.environment(false,false);
        c.observe(b,5,100,true);
        var transition=c.protection().beginBackground(b);
        var ticket=c.protection().captureLifecycle(transition);
        c.environment(false,false); // repeated snapshot, not a transition
        check(c.protection().decision(b,PlaybackProtection.Cause.LIFECYCLE,ticket)==PlaybackProtection.Decision.BLOCK_LIFECYCLE);
        c.environment(true,false);
        check(c.protection().decision(b,PlaybackProtection.Cause.LIFECYCLE,ticket)==PlaybackProtection.Decision.BLOCK_LIFECYCLE);
        c.pause();
        check(c.protection().decision(b,PlaybackProtection.Cause.LIFECYCLE,ticket)==PlaybackProtection.Decision.ALLOW);
        c.clear();c.protection().observe(b,true);
        check(c.protection().beginBackground(b)==null);
        System.out.println("MediaSessionCoordinatorTest passed");
    }
}
