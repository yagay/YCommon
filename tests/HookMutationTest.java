package com.yagay.hook;

import com.yagay.hook.dex.*;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.*;

public final class HookMutationTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void rejected(Runnable action){
        try{action.run();throw new AssertionError("unsafe mutation accepted");}
        catch(IllegalArgumentException|IllegalStateException expected){}
    }
    public static int target(int n,String label){return n;}
    public static void main(String[] args)throws Throwable{
        Method target=HookMutationTest.class.getMethod("target",int.class,String.class);
        HookMutation m=HookMutation.before(target,null,new Object[]{1,"x"});
        rejected(()->m.setArg(0,null));
        rejected(()->m.setArg(0,1L));
        check(m.args()[0].equals(1));
        m.setArg(0,2);
        Object[] escaped=m.args();escaped[0]=5;
        check(m.args()[0].equals(2));
        rejected(()->m.suppress("not an int"));
        check(!m.suppressed());
        rejected(()->m.replaceResult(4));
        m.suppress(3);check(m.result().equals(3));
        m.close();rejected(m::args);
        try(var after=HookMutation.after(target,null,new Object[]{1,"x"},1)){
            rejected(()->after.setArg(0,3));rejected(()->after.suppress(3));
            after.replaceResult(4);check(after.result().equals(4));
        }
        // Rule one stages a legitimate value. Rule two mutates then throws.
        // The surviving rule sees only the prior committed draft, not the failed rule.
        var dir=Files.createTempDirectory("yc-hook-mutation");
        try {
            var apk=new ApkInventory.Snapshot(List.of(),List.of(),"apk");
            var adapter=new YDexEngine.ProjectAdapter("test","main",HookMutationTest.class.getClassLoader(),apk);
            DexCore.Backend backend=new DexCore.Backend(){
                public String identity(){return "unused";}
                public DexCore.Session open(String path){throw new AssertionError("universal should not scan");}
            };
            var callbacks=new HashMap<Method,SharedHookDispatch.Invocation<HookMutation>>();
            try(var engine=new YDexEngine<HookMutation>(adapter,backend,new DexCache(dir.toFile()),(method,cb)->{
                check(callbacks.put(method,cb)==null);return ()->callbacks.remove(method);
            },(a,b,c,d)->{},100,1)){
                var first=new YDexEngine.Rule<HookMutation>("first","1",true,0,()->target,null,null,target::equals,c->{c.setArg(0,7);return false;});
                var fail=new YDexEngine.Rule<HookMutation>("fail","1",true,1,()->target,null,null,target::equals,c->{c.setArg(0,9);c.suppress(9);throw new IllegalStateException("failed");});
                var last=new YDexEngine.Rule<HookMutation>("last","1",true,2,()->target,null,null,target::equals,c->{check(c.args()[0].equals(7));check(!c.suppressed());return false;});
                engine.reload(List.of(first,fail,last),false);
                try(var before=HookMutation.before(target,null,new Object[]{1,"x"})){
                    callbacks.get(target).invoke(before);
                    check(before.args()[0].equals(7));check(!before.suppressed());
                }
                check(engine.snapshot().get("fail").isolated());
                check(engine.snapshot().get("first").effects()==0);
            }
            check(callbacks.isEmpty());
        }finally{try(var paths=Files.list(dir)){for(var p:paths.toList())Files.delete(p);}Files.delete(dir);}
        System.out.println("HookMutationTest passed");
    }
}
