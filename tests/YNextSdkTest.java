import com.yagay.common.sdk.YCommon;
import com.yagay.common.sdk.config.*;
import com.yagay.common.sdk.gesture.*;
import com.yagay.common.sdk.window.YInsetPolicy;
import com.yagay.common.services.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.security.GeneralSecurityException;

public final class YNextSdkTest {
    private static void check(boolean value){if(!value)throw new AssertionError();}
    private static void gestures(){
        var g=new YGestureRecognizer(new YGestureRecognizer.Policy(500,250,8,50,3));
        check(g.press("key",0,0,0).isEmpty());
        check(g.nextDeadline()==500);
        check(g.press("key",0,0,200).isEmpty());
        check(g.advance(499).isEmpty());
        check(g.advance(500).get(0).kind()==YGestureRecognizer.Kind.LONG_PRESS);
        check(g.release("key",0,0,550).isEmpty());
        for(int i=0;i<3;i++){
            check(g.press("key",0,0,600+100*i).isEmpty());
            var result=g.release("key",0,0,630+100*i);
            check(i<2?result.isEmpty():result.size()==1&&result.get(0).taps()==3);
        }
        g.press("key",0,0,1000);g.release("key",0,0,1030);
        g.press("key",0,0,1100);g.release("key",0,0,1130);
        check(g.advance(1379).isEmpty());check(g.advance(1380).get(0).taps()==2);
        g.press("key",0,0,1400);g.move(0,-60,1450);check(g.advance(2000).isEmpty());
        check(g.release("key",0,-60,2010).get(0).direction()==YGestureRecognizer.Direction.UP);
        g.press("key",0,0,2100);g.cancel();check(g.advance(3000).isEmpty());
        var chord=new YKeyChord(Set.of("up","down"));
        check(!chord.press("up"));check(chord.press("down"));check(!chord.press("down"));
        chord.release("up");check(chord.press("up"));chord.cancel();check(!chord.press("up"));
        var e=new YInsetPolicy.Edges(1,2,3,4);
        var bar=new YInsetPolicy.Edges(10,20,30,40);
        check(YInsetPolicy.padding(e,bar,bar,bar,new YInsetPolicy.Sides(false,true,false,true))
            .equals(new YInsetPolicy.Edges(1,22,3,44)));
    }
    private static YCommon.ReloadableModule module(String id,Set<String> deps,List<String> trace,boolean failClose){
        return new YCommon.ReloadableModule(){
            public String id(){return id;}
            public Set<String> dependencies(){return deps;}
            public AutoCloseable start(YCommon sdk){
                trace.add("start:"+id);
                return ()->{trace.add("stop:"+id);if(failClose)throw new IOException("uncertain");};
            }
        };
    }
    private static void runtime(Path dir)throws Exception{
        List<String> trace=new ArrayList<>();
        var sdk=YCommon.init(dir.toFile(),"test",10,new YCommon.Options("next")
            .module(module("base",Set.of(),trace,false))
            .module(module("child",Set.of("base"),trace,false))
            .module(module("uncertain",Set.of(),trace,true))
            .module(module("safe",Set.of(),trace,false)).disableModule("safe"));
        try(sdk){
            trace.clear();
            check(sdk.restartModule("base",false)==YCommon.RestartResult.BLOCKED);
            check(sdk.restartModule("base",true)==YCommon.RestartResult.RESTARTED);
            check(trace.equals(List.of("stop:child","stop:base","start:base","start:child")));
            check(sdk.restartModule("safe",true)==YCommon.RestartResult.BLOCKED);
            check(sdk.restartModule("uncertain",true)==YCommon.RestartResult.RELEASE_UNCERTAIN);
            check(sdk.uncertainModuleStops().contains("uncertain"));
            check(sdk.restartModule("uncertain",true)==YCommon.RestartResult.RELEASE_UNCERTAIN);
            check(sdk.disableModule("base"));
            check(sdk.restartModule("base",true)==YCommon.RestartResult.RESTARTED);
        }
        check(sdk.awaitLogClosed(5000));
    }
    private static void config(Path dir)throws Exception{
        File file=dir.resolve("event-config").toFile();var defaults=Map.of("on",false);
        var writer=new YConfigStore(file,defaults);
        CountDownLatch initial=new CountDownLatch(1),newValue=new CountDownLatch(1);
        try(var replica=new YConfigReplica(file,defaults,60000,s->{
            if(s.revision()==0)initial.countDown();
            if(s.revision()==1)newValue.countDown();
            return true;
        },s->{})){
            check(initial.await(3,TimeUnit.SECONDS));writer.patch(0,Map.of("on",true));
            check(replica.signalRefresh());check(newValue.await(3,TimeUnit.SECONDS));
        }
    }
    private static void backup(Path dir)throws Exception{
        byte[] source=new byte[140000];new Random(7).nextBytes(source);
        char[] password="test-only-password".toCharArray();
        ByteArrayOutputStream encrypted=new ByteArrayOutputStream();
        check(BackupCoordinator.encryptStream(new ByteArrayInputStream(source),encrypted,password,source.length)==source.length);
        File dest=dir.resolve("restored").toFile();byte[] envelope=encrypted.toByteArray();
        check(BackupCoordinator.decryptStreamToFile(new ByteArrayInputStream(envelope),dest,password,source.length)==source.length);
        check(Arrays.equals(source,Files.readAllBytes(dest.toPath())));
        byte[] broken=envelope.clone();broken[100]^=1;
        for(byte[] invalid:List.of(broken,Arrays.copyOf(envelope,envelope.length-1),Arrays.copyOf(envelope,envelope.length+1))){
            try{BackupCoordinator.decryptStreamToFile(new ByteArrayInputStream(invalid),dest,password,source.length);throw new AssertionError("invalid archive");}
            catch(IOException|GeneralSecurityException expected){}
            check(Arrays.equals(source,Files.readAllBytes(dest.toPath())));
        }
        try{BackupCoordinator.decryptStreamToFile(new ByteArrayInputStream(envelope),dest,"wrong".toCharArray(),source.length);throw new AssertionError();}
        catch(GeneralSecurityException expected){}
        check(Arrays.equals(source,Files.readAllBytes(dest.toPath())));
        try{BackupCoordinator.encryptStream(new ByteArrayInputStream(source),new ByteArrayOutputStream(),password,source.length-1);throw new AssertionError();}
        catch(IOException expected){}
    }
    private static PrivilegeCoordinator.Adapter adapter(PrivilegeCoordinator.Mode mode,AtomicInteger calls,PrivilegeCoordinator.State state){
        return new PrivilegeCoordinator.Adapter(){
            public PrivilegeCoordinator.Mode mode(){return mode;}
            public PrivilegeCoordinator.State check(PrivilegeCoordinator.Request r){return state;}
            public PrivilegeCoordinator.Result execute(PrivilegeCoordinator.Request r){calls.incrementAndGet();return new PrivilegeCoordinator.Result(mode,state,true,"ok");}
        };
    }
    private static void privileges()throws Exception{
        var c=new PrivilegeCoordinator();var broad=new AtomicInteger();var exact=new AtomicInteger();
        c.register(adapter(PrivilegeCoordinator.Mode.ROOT,broad,PrivilegeCoordinator.State.AVAILABLE));
        var request=new PrivilegeCoordinator.Request("test",null,0,true);
        var provider=adapter(PrivilegeCoordinator.Mode.ROOT,exact,PrivilegeCoordinator.State.AVAILABLE);
        var old=c.registerOperation("test",provider);old.close();
        try(var replacement=c.registerOperation("test",provider)){
            old.close();check(c.execute(request,PrivilegeCoordinator.defaultPreference()).completed());
            check(exact.get()==1&&broad.get()==0);
        }
        check(c.execute(request,PrivilegeCoordinator.defaultPreference()).completed()&&broad.get()==1);
        try(var denied=c.registerOperation("test",adapter(PrivilegeCoordinator.Mode.ROOT,exact,PrivilegeCoordinator.State.DENIED))){
            check(!c.execute(request,PrivilegeCoordinator.defaultPreference()).completed()&&broad.get()==1);
        }
    }
    public static void main(String[] args)throws Exception{
        gestures();privileges();Path dir=Files.createTempDirectory("yc-next");
        try{runtime(dir);config(dir);backup(dir);}
        finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("Next SDK: deterministic gestures, reload safety, notification and streaming backup passed");
    }
}
