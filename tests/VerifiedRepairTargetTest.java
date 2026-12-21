package com.yagay.hook;
import java.lang.reflect.Executable;
import java.util.ArrayDeque;
import java.util.ArrayList;
public final class VerifiedRepairTargetTest {
    static final class Sample {
        void old(int i){}
        void next(int i){}
        int wrong(int i){return i;}
        void different(long i){}
        static void stat(int i){}
    }
    static final class Other { void next(int i){} }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void rejects(Executable original,Executable replacement)throws Exception{
        try{VerifiedRepairTarget.replacement(original,replacement);throw new AssertionError("accepted incompatible member");}
        catch(NoSuchMethodException expected){}
    }
    public static void main(String[] args)throws Exception{
        var old=Sample.class.getDeclaredMethod("old",int.class);
        var next=Sample.class.getDeclaredMethod("next",int.class);
        check(VerifiedRepairTarget.exact(old).equals(old));
        check(VerifiedRepairTarget.replacement(old,next).equals(next));
        rejects(old,null);rejects(old,Sample.class.getDeclaredMethod("wrong",int.class));
        rejects(old,Sample.class.getDeclaredMethod("different",long.class));
        rejects(old,Sample.class.getDeclaredMethod("stat",int.class));
        rejects(old,Other.class.getDeclaredMethod("next",int.class));
        rejects(old,Sample.class.getDeclaredConstructor());
        var tasks=new ArrayDeque<Runnable>();var events=new ArrayList<String>();var failures=new ArrayList<Runnable>();
        var repair=new HookRepairEngine(tasks::add,ignored->{});
        var ticket=repair.install("verified-role",(signal,retrying)->{
            var chosen=retrying?VerifiedRepairTarget.replacement(old,next):old;
            events.add("install:"+chosen.getName());failures.add(signal);
            return ()->events.add("release:"+chosen.getName());
        },true);
        failures.get(0).run();tasks.remove().run();
        check(events.equals(java.util.List.of("install:old","release:old","install:next")));
        check(ticket.snapshot().phase()==HookRepairEngine.Phase.REPAIRED_REGISTERED);
        check(repair.close());
        System.out.println("Verified repair target tests passed");
    }
}
