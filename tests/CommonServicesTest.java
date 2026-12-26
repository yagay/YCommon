package com.yagay.common.services;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
public final class CommonServicesTest {
    private static void check(boolean result){if(!result)throw new AssertionError();}
    public static void main(String[] args)throws Exception{
        var cache=new ScopedCache<String,String>(2);
        cache.put("a",1,"k","value",60000);
        check(cache.get("a",1,"k").equals("value"));check(cache.get("b",1,"k")==null);
        cache.invalidateScope("a");check(cache.get("a",1,"k")==null);
        check(cache.pruneExpired()==0);
        var privilege=new PrivilegeCoordinator();
        check(privilege.probe(new PrivilegeCoordinator.Request("test","sample",0,false)).get(PrivilegeCoordinator.Mode.ROOT)==PrivilegeCoordinator.State.UNAVAILABLE);
        privilege.register(new PrivilegeCoordinator.Adapter(){
            public PrivilegeCoordinator.Mode mode(){return PrivilegeCoordinator.Mode.ROOT;}
            public PrivilegeCoordinator.State check(PrivilegeCoordinator.Request r){return PrivilegeCoordinator.State.AVAILABLE;}
            public PrivilegeCoordinator.Result execute(PrivilegeCoordinator.Request r){
                return new PrivilegeCoordinator.Result(PrivilegeCoordinator.Mode.ANDROID,PrivilegeCoordinator.State.AVAILABLE,true,"wrong");
            }
        });
        var invalid=privilege.execute(new PrivilegeCoordinator.Request("test","sample",0,false),PrivilegeCoordinator.defaultPreference());
        check(!invalid.completed()&&invalid.mode()==PrivilegeCoordinator.Mode.ROOT&&invalid.code().equals("invalid_backend_result"));
        var backup=new BackupCoordinator.Backup("sample",1,Map.of("one",new byte[]{1,2,3}));
        backup.records().get("one")[0]=99;check(backup.records().get("one")[0]==1);
        var tx=new YDataMigration.Transaction(){
            int version=1,old;
            public int version(){return version;}
            public void begin(){old=version;}
            public void setVersion(int v){version=v;}
            public void commit(){}
            public void rollback(){version=old;}
        };
        check(YDataMigration.migrate(tx,2,Map.of(1,t->{})));check(tx.version()==2);
        try{YDataMigration.migrate(tx,3,Map.of(2,t->{throw new IOException("failure");}));throw new AssertionError();}catch(IOException expected){}
        check(tx.version()==2);
        var out=new ByteArrayOutputStream();BackupCoordinator.write(out,backup);
        byte[] encoded=BackupCoordinator.encrypt(out.toByteArray(),"test-pass".toCharArray());
        var restored=BackupCoordinator.read(new ByteArrayInputStream(BackupCoordinator.decrypt(encoded,"test-pass".toCharArray())),"sample");
        check(BackupCoordinator.preview(backup,restored).unchanged()==1);
        try(var requests=new RequestCoordinator<Integer>(new RequestCoordinator.Policy(2,0,0,0),2)){
            var key=new RequestCoordinator.Key("service","account","read","query",1);
            CountDownLatch started=new CountDownLatch(1),finish=new CountDownLatch(1);
            var first=requests.submit(key,true,()->{started.countDown();finish.await();return 3;},e->false);
            check(started.await(2,TimeUnit.SECONDS));
            var second=requests.submit(key,true,()->4,e->false);finish.countDown();
            check(first.get(2,TimeUnit.SECONDS)==3&&second.get(2,TimeUnit.SECONDS)==3);
        }
        Path directory=Files.createTempDirectory("ytask");
        try{
            var disk=new YScopedDiskCache(directory.resolve("disk").toFile(),4096,2);
            disk.put("images",1,"one",new byte[]{1,2},60000);
            check(java.util.Arrays.equals(disk.get("images",1,"one"),new byte[]{1,2}));
            check(disk.get("images",2,"one")==null);
            disk.clear();check(disk.get("images",1,"one")==null);
            CountDownLatch complete=new CountDownLatch(1);
            var previousControl=new java.util.concurrent.atomic.AtomicReference<PersistentTaskCoordinator.Control>();
            CountDownLatch verifying=new CountDownLatch(1);
            try(var tasks=new PersistentTaskCoordinator(directory.resolve("journal").toFile(),2,t->{if(t.state()==PersistentTaskCoordinator.State.SUCCEEDED)complete.countDown();})){
                tasks.register("verify",new PersistentTaskCoordinator.Handler(){
                    public void execute(PersistentTaskCoordinator.Task t,PersistentTaskCoordinator.Control c){previousControl.set(c);c.progress(80);}
                    public boolean verify(PersistentTaskCoordinator.Task t){
                        check(t.state()==PersistentTaskCoordinator.State.VERIFYING&&t.progress()==80);
                        check(previousControl.get().cancelled());
                        verifying.countDown();return true;
                    }
                });
                tasks.enqueue("task","verify","reference");
                try{tasks.enqueue("task","verify","different");throw new AssertionError();}catch(IllegalArgumentException expected){}
                check(verifying.await(5,TimeUnit.SECONDS));check(complete.await(5,TimeUnit.SECONDS));
                check(tasks.awaitIdle(5000)&&tasks.activeCount()==0&&tasks.journalHealthy());
            }
            try(var tasks=new PersistentTaskCoordinator(directory.resolve("journal").toFile(),1,t->{})){
                check(tasks.snapshot().get(0).state()==PersistentTaskCoordinator.State.SUCCEEDED);
            }
        }finally{try(var paths=Files.walk(directory)){for(var p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
