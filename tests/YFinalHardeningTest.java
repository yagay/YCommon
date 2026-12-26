import com.yagay.common.services.PersistentTaskCoordinator;
import com.yagay.common.services.RequestCoordinator;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

public final class YFinalHardeningTest {
    static void check(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        if(args.length==2&&args[0].equals("locked")){
            try(var owner=new PersistentTaskCoordinator(new File(args[1]),1,t->{})){
                throw new AssertionError("second process acquired active journal");
            }catch(IOException expected){return;}
        }
        Path dir=Files.createTempDirectory("yc-final");
        try{journal(dir);requests();}
        finally{try(var files=Files.walk(dir)){for(Path f:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
        System.out.println("Final hardening: journal exclusive ownership, cancel-before-execute, request callback refresh and queue cancellation passed");
    }
    static void journal(Path dir)throws Exception{
        File f=dir.resolve("journal").toFile();
        AtomicReference<PersistentTaskCoordinator> ref=new AtomicReference<>();
        AtomicInteger executed=new AtomicInteger();
        try(var owner=new PersistentTaskCoordinator(f,1,t->{
            if(t.state()==PersistentTaskCoordinator.State.RUNNING)ref.get().cancel(t.id());
        })){
            ref.set(owner);
            try(var duplicate=new PersistentTaskCoordinator(f,1,t->{})){
                throw new AssertionError("second owner acquired journal");
            }catch(IOException expected){}
            var child=new ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),
                "-cp",System.getProperty("java.class.path"),"YFinalHardeningTest","locked",f.getPath()).inheritIO().start();
            if(!child.waitFor(10,TimeUnit.SECONDS)){child.destroyForcibly();throw new AssertionError("child timeout");}
            check(child.exitValue()==0);
            owner.register("work",new PersistentTaskCoordinator.Handler(){
                public void execute(PersistentTaskCoordinator.Task t,PersistentTaskCoordinator.Control c){executed.incrementAndGet();}
                public boolean verify(PersistentTaskCoordinator.Task t){throw new AssertionError("cancelled task verified");}
            });
            owner.enqueue("cancelled","work","ref");
            check(owner.awaitIdle(5000)&&executed.get()==0&&owner.snapshot().get(0).state()==PersistentTaskCoordinator.State.CANCELLED);
        }
        try(var newOwner=new PersistentTaskCoordinator(f,1,t->{})){
            check(newOwner.snapshot().size()==1);
        }
        // Close never releases the writer lease while an uncooperative worker is still active.
        CountDownLatch entered=new CountDownLatch(1),exit=new CountDownLatch(1);
        var held=new PersistentTaskCoordinator(f,1,t->{});
        try{
            held.register("work",new PersistentTaskCoordinator.Handler(){
                public void execute(PersistentTaskCoordinator.Task t,PersistentTaskCoordinator.Control c){
                    entered.countDown();while(true)try{exit.await();return;}catch(InterruptedException ignored){}
                }
                public boolean verify(PersistentTaskCoordinator.Task t){return true;}
            });
            held.enqueue("hold","work","ref");check(entered.await(5,TimeUnit.SECONDS));held.close();
            try(var duplicate=new PersistentTaskCoordinator(f,1,t->{})){throw new AssertionError("early release");}
            catch(IOException expected){}
        }finally{exit.countDown();held.close();check(held.awaitIdle(5000));}
        try(var reopened=new PersistentTaskCoordinator(f,1,t->{})){check(reopened.snapshot().size()==2);}
    }
    static void requests()throws Exception{
        try(var coordinator=new RequestCoordinator<Integer>(new RequestCoordinator.Policy(1,0,0,0),1)){
            var key=new RequestCoordinator.Key("svc","acct","read","ident",1);
            CountDownLatch go=new CountDownLatch(1),started=new CountDownLatch(1);
            var first=coordinator.submit(key,true,()->{started.countDown();go.await();return 1;},e->false);
            check(started.await(5,TimeUnit.SECONDS));
            var next=first.thenCompose(n->coordinator.submit(key,true,()->2,e->false));
            go.countDown();check(next.get(5,TimeUnit.SECONDS)==2);
            CountDownLatch held=new CountDownLatch(1),release=new CountDownLatch(1);
            var running=coordinator.submit(key,false,()->{held.countDown();release.await();return 3;},e->false);
            check(held.await(5,TimeUnit.SECONDS));
            try{
                for(int i=0;i<400;i++){var queued=coordinator.submit(key,false,()->{throw new AssertionError("cancelled executed");},e->false);check(queued.cancel(false));}
                var after=coordinator.submit(key,false,()->4,e->false);
                release.countDown();check(running.get(5,TimeUnit.SECONDS)==3&&after.get(5,TimeUnit.SECONDS)==4);
            }finally{release.countDown();}
        }
    }
}
