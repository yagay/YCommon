package com.yagay.hook;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

public final class VerifiedGroupTest {
    static int checks;
    static void check(boolean ok){if(!ok)throw new AssertionError("group check "+checks);checks++;}
    interface Attempt{void run()throws ReflectiveOperationException;}
    static void rejected(Attempt task)throws Exception{try{task.run();throw new AssertionError("group accepted");}catch(NoSuchMethodException expected){checks++;}}
    public static void main(String[] args)throws Exception{
        Predicate<String> member=s->s.startsWith("m");
        Predicate<List<String>> group=g->g.size()==2;
        var old=List.of("m1","m2");
        check(VerifiedGroup.valid(old,3,member,group));
        check(!VerifiedGroup.valid(List.of("m1","m1"),3,member,group));
        check(!VerifiedGroup.valid(Arrays.asList("m1",null),3,member,group));
        check(!VerifiedGroup.valid(List.of("m1"),3,member,group));
        check(!VerifiedGroup.valid(List.of("m1","wrong"),3,member,group));
        check(VerifiedGroup.materialize(old,3,s->s,member,group).equals(old));
        rejected(()->VerifiedGroup.materialize(List.of("m1","m1"),3,s->s,member,group));
        rejected(()->VerifiedGroup.materialize(List.of("m1","wrong"),3,s->s,member,group));
        rejected(()->VerifiedGroup.materialize(List.of("m1","m2","m3","m4"),3,s->s,member,group));
        rejected(()->VerifiedGroup.materialize(List.<String>of(),3,s->s,member,group));
        rejected(()->VerifiedGroup.materialize(old,3,s->s.equals("m2")?null:s,member,group));
        check(VerifiedGroup.sameMember(old,List.of("m2","m1"),"m1",3,member,group).equals("m1"));
        rejected(()->VerifiedGroup.sameMember(old,List.of("m1","m3"),"m1",3,member,group));
        rejected(()->VerifiedGroup.sameMember(old,old,"m3",3,member,group));
        rejected(()->VerifiedGroup.sameMember(old,List.of("m1","m1"),"m1",3,member,group));
        var cache=new AtomicReference<>(List.of("m1","wrong"));
        var result=VerifiedResolution.resolve(false,cache::get,()->cache.set(List.of()),cache::set,()->old,
                g->VerifiedGroup.valid(g,3,member,group));
        check(result.source()==VerifiedResolution.Source.SCAN);check(cache.get().equals(old));
        rejected(()->VerifiedResolution.resolve(true,cache::get,()->cache.set(List.of()),cache::set,
                ()->List.of("m1","wrong"),g->VerifiedGroup.valid(g,3,member,group)));
        check(cache.get().isEmpty());
        // No logical callback may become active during partial registration.
        var live=new java.util.LinkedHashMap<String,java.util.function.BooleanSupplier>();
        var groupLease=VerifiedGroup.activate(old,3,member,group,(m,active)->{
            check(!active.getAsBoolean()); live.put(m,active);
            return ()->live.remove(m);
        });
        check(groupLease.active()&&live.values().stream().allMatch(java.util.function.BooleanSupplier::getAsBoolean));
        groupLease.close();check(live.isEmpty()&&!groupLease.active());
        var failRelease=new java.util.concurrent.atomic.AtomicBoolean(true);
        var failed=VerifiedGroup.activate(old,3,member,group,(m,active)->{
            check(!active.getAsBoolean());
            if(m.equals("m2"))throw new IllegalStateException("install failed");
            live.put(m,active);
            return ()->{if(failRelease.get())throw new IllegalStateException("release uncertain");live.remove(m);};
        });
        check(!failed.active()&&failed.state()==VerifiedGroup.Activation.State.RELEASE_UNCERTAIN);
        check(live.size()==1&&!live.get("m1").getAsBoolean());
        failRelease.set(false);failed.close();check(live.isEmpty());
        var isolation=new java.util.concurrent.atomic.AtomicReference<java.util.function.BooleanSupplier>();
        var guarded=VerifiedGroup.activateGuarded(old,3,member,group,(m,active,isolate)->{
            live.put(m,active);isolation.set(isolate);return ()->live.remove(m);
        });
        check(guarded.active()&&live.size()==2);
        Thread failedMember=new Thread(()->isolation.get().getAsBoolean());
        failedMember.start();failedMember.join();
        check(guarded.state()==VerifiedGroup.Activation.State.ISOLATED&&!guarded.active());
        check(live.values().stream().noneMatch(java.util.function.BooleanSupplier::getAsBoolean));
        check(!isolation.get().getAsBoolean());guarded.close();check(live.isEmpty());
        var isolatedWhileInstalling=VerifiedGroup.activateGuarded(old,3,member,group,(m,active,isolate)->{
            isolate.getAsBoolean();live.put(m,active);return ()->live.remove(m);
        });
        check(!isolatedWhileInstalling.active()&&isolatedWhileInstalling.state()==VerifiedGroup.Activation.State.ISOLATED);
        isolatedWhileInstalling.close();check(live.isEmpty());
        System.out.println(checks+" verified group checks passed");
    }
}
