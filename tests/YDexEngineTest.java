package com.yagay.hook.dex;

import com.yagay.hook.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class YDexEngineTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void target(){}
    public static void other(){}
    static final Set<DexMatcher.Feature> STRUCTURE=Set.of(DexMatcher.Feature.SIGNATURE,DexMatcher.Feature.CALL_GRAPH);
    static final DexMatcher.Policy POLICY=new DexMatcher.Policy(STRUCTURE,55,10);
    static class Fake implements DexCore.Backend {
        int opens,closes,scans;
        List<String> results=List.of();
        public String identity(){return "fake-v1";}
        public DexCore.Session open(String path){
            opens++;
            return new DexCore.Session(){
                public Iterable<?> find(Object query){scans++;return path.equals("base")?results:List.of();}
                public String descriptor(Object d){return (String)d;}
                public void close(){closes++;}
            };
        }
    }
    static final class Hooks implements YDexEngine.Installer<String> {
        int installs,unhooks;
        boolean failRelease;
        Map<Method,SharedHookDispatch.Invocation<String>> callbacks=new HashMap<>();
        public SharedHookDispatch.Handle install(Method method,SharedHookDispatch.Invocation<String> callback){
            check(callbacks.putIfAbsent(method,callback)==null);installs++;
            return ()->{if(failRelease)throw new IllegalStateException();callbacks.remove(method);unhooks++;};
        }
        void fire(Method m)throws Throwable{callbacks.get(m).invoke("test");}
    }
    static YDexEngine.Rule<String> rule(String id,String rev,boolean enabled,YDexEngine.Action<String> action){
        return new YDexEngine.Rule<>(id,rev,enabled,0,null,new DexCore.Query("query",d->STRUCTURE),POLICY,m->m.getName().equals("target"),action);
    }
    public static void main(String[] args)throws Throwable{
        Method target=YDexEngineTest.class.getMethod("target");
        Method other=YDexEngineTest.class.getMethod("other");
        String desc=DexMatcher.descriptor(target),otherDesc=DexMatcher.descriptor(other);
        check(DexMatcher.resolve(desc,YDexEngineTest.class.getClassLoader()).equals(target));
        check(DexMatcher.select(List.of(new DexMatcher.Candidate(desc,Set.of(DexMatcher.Feature.TEXT))),POLICY).candidate()==null);
        check(DexMatcher.select(List.of(new DexMatcher.Candidate(desc,STRUCTURE),new DexMatcher.Candidate(otherDesc,STRUCTURE)),POLICY).candidate()==null);
        check(DexMatcher.select(List.of(new DexMatcher.Candidate(desc,STRUCTURE),new DexMatcher.Candidate(desc,STRUCTURE)),POLICY).candidate()==null);
        var apk=new ApkInventory.Snapshot(List.of("base","split"),List.of(new ApkInventory.Dex("base","classes.dex",112,1),new ApkInventory.Dex("base","classes2.dex",112,4),new ApkInventory.Dex("split","classes.dex",112,2)),"apk-one");
        try(var scan=new DexCore(new Fake(){
            @Override public DexCore.Session open(String path){
                return new DexCore.Session(){
                    public Iterable<?> find(Object q){
                        if(!path.equals("base"))return List.of();
                        return q.equals("signature")?List.of(desc,otherDesc):List.of(desc);
                    }
                    public String descriptor(Object d){return (String)d;}
                    public void close(){}
                };
            }
        },apk)){
            var query=DexCore.Query.byFeatures("primary",Map.of(DexMatcher.Feature.SIGNATURE,"signature",DexMatcher.Feature.CALL_GRAPH,"calls"));
            check(DexMatcher.select(scan.scan(query,10),POLICY).candidate().descriptor().equals(desc));
            boolean overflow=false;try{scan.scan(query,1);}catch(IllegalStateException expected){overflow=true;}
            check(overflow);
        }
        // JNI calls may finish after the deadline; their late output cannot
        // authorize a hook. Sessions still close normally.
        var clock=new java.util.concurrent.atomic.AtomicLong();
        var budgeted=new Fake(){
            @Override public DexCore.Session open(String path){
                opens++;
                return new DexCore.Session(){
                    public Iterable<?> find(Object query){clock.set(2_000_000L);return List.of(desc);}
                    public String descriptor(Object data){return (String)data;}
                    public void close(){closes++;}
                };
            }
        };
        try(var scan=new DexCore(budgeted,apk,1,clock::get)){
            try{scan.scan(new DexCore.Query("query",d->STRUCTURE),10);throw new AssertionError("late scan result accepted");}
            catch(DexCore.BudgetExceeded expected){}
        }
        check(budgeted.opens==budgeted.closes);
        var fallbackCalls=new AtomicInteger();
        DexCore.Backend interrupted=new DexCore.Backend(){
            public String identity(){return "interrupted";}
            public DexCore.Session open(String path)throws Exception{throw new InterruptedException();}
        };
        DexCore.Backend secondary=new Fake(){@Override public DexCore.Session open(String path){fallbackCalls.incrementAndGet();return super.open(path);}};
        try{DexCore.fallback(interrupted,secondary).open("base");throw new AssertionError();}
        catch(InterruptedException expected){check(Thread.interrupted());}
        check(fallbackCalls.get()==0);
        var scope=new YDexEngine.ProjectAdapter("proj","proc",YDexEngineTest.class.getClassLoader(),apk);
        var temp=Files.createTempDirectory("ydex");
        try{
            var cache=new DexCache(temp.toFile());var backend=new Fake();backend.results=List.of(desc);
            var hooks=new Hooks();var effects=new AtomicInteger();
            try(var engine=new YDexEngine<String>(scope,backend,cache,hooks,(a,b,c,d)->{},100,2)){
                var a=rule("a","1",true,c->{effects.incrementAndGet();return true;});
                var b=rule("b","1",true,c->{throw new IllegalStateException();});
                var queue=new ArrayList<Runnable>();
                var cancelled=engine.reloadAsync(List.of(a,b),false,queue::add);
                check(cancelled.cancel(false));queue.remove(0).run();check(hooks.installs==0);
                var submitted=engine.reloadAsync(List.of(a,b),false,queue::add);
                queue.remove(0).run();check(submitted.get().size()==2);
                check(backend.opens==2&&backend.closes==2&&backend.scans==4&&hooks.installs==1);
                hooks.fire(target);hooks.fire(target);hooks.fire(target);
                check(effects.get()==3&&engine.snapshot().get("b").isolated()&&engine.snapshot().get("b").triggers()==2);
                check(engine.snapshot().get("a").effects()==3);
                engine.reload(List.of(a,b),false);check(engine.snapshot().get("b").isolated());
                engine.reload(List.of(a),false);check(hooks.installs==1&&hooks.unhooks==0);
                hooks.failRelease=true;engine.reload(List.of(),false);
                check(engine.snapshot().get("a").phase().equals("RELEASE_FAILED"));
                hooks.fire(target);check(effects.get()==3);
                engine.reload(List.of(rule("a","2",true,c->true)),false);check(hooks.installs==1);
                hooks.failRelease=false;engine.reload(List.of(),false);check(hooks.unhooks==1);
                int scans=backend.scans;engine.reload(List.of(a),false);check(backend.scans==scans);
                engine.reload(List.of(a),true);check(backend.scans==scans+2);
                var universal=new YDexEngine.Rule<String>("u","1",true,0,()->other,null,null,m->m.equals(other),c->false);
                engine.reload(List.of(universal),false);check(hooks.callbacks.containsKey(other));
                hooks.fire(other);check(engine.snapshot().get("u").triggers()==1&&engine.snapshot().get("u").effects()==0);
            }
            check(hooks.callbacks.isEmpty()&&backend.opens==backend.closes);
            // An unresolved structurally-qualified candidate may be the true winner.
            // Never install the other candidate merely because its class is loaded.
            var lateBackend=new Fake();lateBackend.results=List.of(desc,"Ltest/NotLoadedYet;->target()V");
            var lateHooks=new Hooks();
            try(var engine=new YDexEngine<String>(scope,lateBackend,cache,lateHooks,(a,b,c,d)->{},100,2)){
                var late=rule("late","1",true,c->true);
                check(engine.reload(List.of(late),true).get("late").phase().equals("DEFERRED"));
                check(lateHooks.installs==0);
                lateBackend.results=List.of(desc);
                check(engine.reload(List.of(late),false).get("late").phase().equals("REGISTERED"));
                check(lateHooks.installs==1);
                lateHooks.failRelease=true;
                try {engine.close();throw new AssertionError("uncertain close reported success");}
                catch(IllegalStateException expected){}
                check(engine.snapshot().get("late").phase().equals("RELEASE_FAILED"));
                lateHooks.failRelease=false;
            }
            check(lateHooks.callbacks.isEmpty());
            // Changing APK fingerprint invalidates a persisted hit.
            var changed=new YDexEngine.ProjectAdapter("proj","proc",YDexEngineTest.class.getClassLoader(),new ApkInventory.Snapshot(apk.paths(),apk.dex(),"apk-two"));
            int scans=backend.scans;
            try(var engine=new YDexEngine<String>(changed,backend,cache,hooks,(a,b,c,d)->{},100,2)){
                engine.reload(List.of(rule("a","1",true,c->true)),false);
                check(backend.scans==scans+2);
            }
        }finally{
            try(var files=Files.list(temp)){for(var file:files.toList())Files.delete(file);}
            Files.delete(temp);
        }
        System.out.println("YDexEngine integration tests passed");
    }
}
