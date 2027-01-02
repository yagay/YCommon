package com.yagay.hook.media;
import java.util.concurrent.atomic.AtomicLong;
public final class PlaybackProtectionTest {
    static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
    public static void main(String[] args){
        var now=new AtomicLong();
        var p=new PlaybackProtection(1000,now::get);
        p.select(1);p.observe(1,true);
        var transition=p.beginBackground(1);
        check(transition!=null,"first background transition must be protected before state flips");
        var pause=p.captureLifecycle(transition);
        p.focusGained(1); // duplicate GAIN while already focused
        check(p.decision(1,PlaybackProtection.Cause.LIFECYCLE,pause)==PlaybackProtection.Decision.BLOCK_LIFECYCLE,
            "duplicate GAIN cannot revoke pre-background protection");
        check(p.decision(1,PlaybackProtection.Cause.UNKNOWN,null)==PlaybackProtection.Decision.ALLOW,"unknown pause must not be blocked");
        check(p.decision(1,PlaybackProtection.Cause.LIFECYCLE,pause)==PlaybackProtection.Decision.BLOCK_LIFECYCLE,"pre-background lifecycle pause not intercepted");
        p.background(transition);
        check(p.decision(1,PlaybackProtection.Cause.LIFECYCLE,pause)==PlaybackProtection.Decision.BLOCK_LIFECYCLE,"async lifecycle pause not intercepted");
        p.manualPause(1);
        check(p.decision(1,PlaybackProtection.Cause.USER,pause)==PlaybackProtection.Decision.ALLOW,"manual pause must pass");
        check(p.decision(1,PlaybackProtection.Cause.LIFECYCLE,pause)==PlaybackProtection.Decision.ALLOW,"user intent must revoke protection immediately");
        p.manualResume(1);p.observe(1,true);p.foreground(1);
        var t2=p.beginBackground(1);var async=p.captureLifecycle(t2);
        p.focusLost(1);
        check(p.decision(1,PlaybackProtection.Cause.AUDIO_FOCUS,async)==PlaybackProtection.Decision.ALLOW,"focus loss must pass");
        check(p.decision(1,PlaybackProtection.Cause.LIFECYCLE,async)==PlaybackProtection.Decision.ALLOW,"focus loss revokes protection");
        p.focusGained(1);p.foreground(1);p.observe(1,true);
        var t3=p.beginBackground(1);var old=p.captureLifecycle(t3);
        p.select(2);p.observe(2,true);
        check(p.decision(2,PlaybackProtection.Cause.LIFECYCLE,old)==PlaybackProtection.Decision.ALLOW,"old generation ticket cannot block new playback");
        var t4=p.beginBackground(2);var late=p.captureLifecycle(t4);
        now.set(1_000_000_001L);
        check(p.decisionReport(2,PlaybackProtection.Cause.LIFECYCLE,late).reason()==PlaybackProtection.Reason.EXPIRED,"expired protection must be diagnosed, never blocked");
        p.foreground(2);var t5=p.beginBackground(2);var exit=p.captureLifecycle(t5);
        p.foreground(2);
        check(p.decision(2,PlaybackProtection.Cause.LIFECYCLE,exit)==PlaybackProtection.Decision.ALLOW,"foreground invalidates previous transition");
        p.observe(2,false);
        check(p.beginBackground(2)==null,"do not protect non-playing session");
        p.observe(2,true);var t6=p.beginBackground(2);var switched=p.captureLifecycle(t6);
        p.setEnabled(false);
        check(p.decision(2,PlaybackProtection.Cause.LIFECYCLE,switched)==PlaybackProtection.Decision.ALLOW,"disabling revokes in-flight tickets");
        p.setEnabled(true);p.foreground(2);
        check(p.decision(2,PlaybackProtection.Cause.LIFECYCLE,switched)==PlaybackProtection.Decision.ALLOW,"enable must not restore expired ticket");
        p.clear();p.observe(2,true);
        check(p.beginBackground(2)==null,"clear must retire old generation");
        System.out.println("PlaybackProtectionTest passed");
    }
}
