import com.yagay.common.services.*;
import com.yagay.common.sdk.config.YConfigStore;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class YStabilitySdkTest {
    static void check(boolean result){if(!result)throw new AssertionError();}
    static void increments()throws Exception{
        var base=new BackupCoordinator.Backup("test",1,Map.of("a",new byte[]{1},"deleted",new byte[]{2},"same",new byte[]{5}));
        var target=new BackupCoordinator.Backup("test",1,Map.of("a",new byte[]{3},"added",new byte[]{4},"same",new byte[]{5}));
        var inc=BackupCoordinator.increment(target,base);
        check(inc.removed().equals(Set.of("deleted"))&&inc.changes().records().size()==2);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        BackupCoordinator.writeIncrement(out,inc);
        var decoded=BackupCoordinator.readIncrement(new ByteArrayInputStream(out.toByteArray()),"test");
        check(BackupCoordinator.snapshotHash(BackupCoordinator.applyIncrement(base,decoded)).equals(BackupCoordinator.snapshotHash(target)));
        try{BackupCoordinator.applyIncrement(target,decoded);throw new AssertionError("wrong base");}catch(IOException expected){}
        var incorrect=new BackupCoordinator.Increment(decoded.baseHash(),decoded.baseHash(),decoded.changes(),decoded.removed());
        try{BackupCoordinator.applyIncrement(base,incorrect);throw new AssertionError("wrong target");}catch(IOException expected){}
        try{BackupCoordinator.readIncrement(new ByteArrayInputStream(Arrays.copyOf(out.toByteArray(),out.size()-1)),"test");throw new AssertionError("truncation");}catch(IOException expected){}
        check(BackupCoordinator.delta(target,base).records().size()==2);
    }
    static void checkpoints(Path dir)throws Exception{
        File journal=dir.resolve("tasks").toFile();
        var stale=new AtomicReference<PersistentTaskCoordinator.CheckpointControl>();
        CountDownLatch saved=new CountDownLatch(1),released=new CountDownLatch(1);
        try(var tasks=new PersistentTaskCoordinator(journal,1,t->{})){
            tasks.register("work",new PersistentTaskCoordinator.Handler(){
                public void execute(PersistentTaskCoordinator.Task t,PersistentTaskCoordinator.Control c)throws Exception{
                    var control=(PersistentTaskCoordinator.CheckpointControl)c;stale.set(control);
                    check(control.checkpoint()==null&&control.saveCheckpoint("item_10",50));
                    saved.countDown();released.await();
                }
                public boolean verify(PersistentTaskCoordinator.Task t){throw new AssertionError("paused must not verify");}
            });
            tasks.enqueue("a","work","ref");
            check(saved.await(5,TimeUnit.SECONDS));check(tasks.pause("a"));
            check(!stale.get().saveCheckpoint("stale",51));released.countDown();check(tasks.awaitIdle(5000));
        }
        try(var tasks=new PersistentTaskCoordinator(journal,1,t->{})){
            check(tasks.checkpoint("a").equals("item_10")&&tasks.snapshot().get(0).progress()==50);
            tasks.register("work",new PersistentTaskCoordinator.Handler(){
                public void execute(PersistentTaskCoordinator.Task t,PersistentTaskCoordinator.Control c){
                    var control=(PersistentTaskCoordinator.CheckpointControl)c;
                    check(control.checkpoint().equals("item_10")&&control.saveCheckpoint("item_20",99));
                }
                public boolean verify(PersistentTaskCoordinator.Task t){return true;}
            });
            check(!tasks.resume("a",false));check(tasks.resume("a",true));check(tasks.awaitIdle(5000));
            check(tasks.snapshot().get(0).state()==PersistentTaskCoordinator.State.SUCCEEDED);
            check(tasks.forget("a")&&tasks.checkpoint("a")==null);
        }
        try(var tasks=new PersistentTaskCoordinator(journal,1,t->{})){check(tasks.snapshot().isEmpty());}
    }
    static void requests()throws Exception{
        var policy=new RequestCoordinator.Policy(1,0,0,0);
        try(var requests=new RequestCoordinator<Integer>(policy,1)){
            var key=new RequestCoordinator.Key("svc","account","write","ref",1);
            CountDownLatch start=new CountDownLatch(1),go=new CountDownLatch(1);
            var first=requests.submit(key,false,()->{start.countDown();go.await();return 1;},e->false);
            check(start.await(3,TimeUnit.SECONDS));AtomicInteger executed=new AtomicInteger();
            var cancelled=requests.submit(key,false,executed::incrementAndGet,e->false);
            check(cancelled.cancel(false));
            var third=requests.submit(key,false,()->3,e->false);
            go.countDown();check(first.get(3,TimeUnit.SECONDS)==1&&third.get(3,TimeUnit.SECONDS)==3&&executed.get()==0);
        }
    }
    static void capabilities()throws Exception{
        var privileges=new PrivilegeCoordinator();
        var backend=new PrivilegeCoordinator.Adapter(){
            public PrivilegeCoordinator.Mode mode(){return PrivilegeCoordinator.Mode.LSPOSED;}
            public PrivilegeCoordinator.State check(PrivilegeCoordinator.Request r){return PrivilegeCoordinator.State.AVAILABLE;}
            public PrivilegeCoordinator.Result execute(PrivilegeCoordinator.Request r){throw new AssertionError("probe must not execute");}
        };
        var request=new PrivilegeCoordinator.Request("read","test",0,false);
        var old=privileges.registerOwned(backend);old.close();
        try(var lease=privileges.registerOwned(backend)){
            old.close();check(privileges.capabilities(request).get(backend.mode()).state()==PrivilegeCoordinator.State.AVAILABLE);
            try(var exact=privileges.registerOperation("read",backend)){
                check(privileges.capabilities(request).get(backend.mode()).operationSpecific());
            }
        }
        check(privileges.capabilities(request).get(backend.mode()).code().equals("not_registered"));
    }
    static void config(Path dir)throws Exception{
        File file=dir.resolve("config").toFile();var defaults=Map.of("x",0,"y",0);
        var a=new YConfigStore(file,defaults);var b=new YConfigStore(file,defaults);
        check(a.patch(0,Map.of("x",1))==YConfigStore.Result.COMMITTED);
        check(b.patch(0,Map.of("y",2))==YConfigStore.Result.STALE&&b.snapshot().revision()==1);
        check(b.patch(1,Map.of("y",2))==YConfigStore.Result.COMMITTED);
        check(a.refresh().revision()==2&&a.snapshot().values().snapshot().equals(Map.of("x",1,"y",2)));
        try(var channel=java.nio.channels.FileChannel.open(dir.resolve("config.lock"),StandardOpenOption.WRITE);var lock=channel.lock()){
            check(a.patch(2,Map.of("x",3))==YConfigStore.Result.STALE);
        }
        check(a.patch(2,Map.of("x",3))==YConfigStore.Result.COMMITTED);
        // Separate JVM: a lock held by this process must reject another process's patch.
        try(var channel=java.nio.channels.FileChannel.open(dir.resolve("config.lock"),StandardOpenOption.WRITE);var lock=channel.lock()){
            var child=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                "-cp",System.getProperty("java.class.path"),"YStabilitySdkTest","locked",file.getPath()).inheritIO().start();
            if(!child.waitFor(10,TimeUnit.SECONDS)){child.destroyForcibly();throw new AssertionError("child timeout");}
            check(child.exitValue()==0);
        }
        Files.write(file.toPath(),new byte[]{1});
        check(a.restorePrevious(3,true)&&a.snapshot().revision()==4&&a.snapshot().values().snapshot().equals(Map.of("x",1,"y",2)));
    }
    public static void main(String[] args)throws Exception{
        if(args.length==2&&args[0].equals("locked")){
            var writer=new YConfigStore(new File(args[1]),Map.of("x",0,"y",0));
            check(writer.patch(3,Map.of("x",99))==YConfigStore.Result.STALE);
            return;
        }
        increments();requests();capabilities();
        var perf=new com.yagay.common.sdk.diagnostic.YPerformance(1);
        perf.record("load",1000000,false);perf.record("load",1000001,true);perf.record("load",1000000001,false);
        check(perf.drainLatency().get("load").buckets().equals(List.of(1L,1L,0L,0L,0L,0L,1L)));
        check(perf.snapshot().isEmpty());
        Path dir=Files.createTempDirectory("yc-stability");
        try{checkpoints(dir);config(dir);}finally{try(var paths=Files.walk(dir)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        System.out.println("Stability SDK: exact portable delta, checkpoint resume, queued cancellation, capability leases passed");
    }
}
