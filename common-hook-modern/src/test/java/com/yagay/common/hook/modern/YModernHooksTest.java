package com.yagay.common.hook.modern;

import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public final class YModernHooksTest {
    @SuppressWarnings("unchecked")
    private static <T>T proxy(Class<T> type,InvocationHandler h){return (T)Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},h);}
    public static int target(int value){return value;}
    @Test public void logicalLeasesAndNativeBoundary() throws Throwable {
        AtomicInteger physical=new AtomicInteger(),released=new AtomicInteger(),calls=new AtomicInteger(),errors=new AtomicInteger();
        XposedInterface.Hooker[] installed=new XposedInterface.Hooker[1];
        XposedInterface.HookBuilder builder=proxy(XposedInterface.HookBuilder.class,(self,m,a)->{
            if(m.getName().equals("intercept")){
                physical.incrementAndGet();installed[0]=(XposedInterface.Hooker)a[0];
                return proxy(XposedInterface.HookHandle.class,(h,hm,ha)->{released.incrementAndGet();return null;});
            }
            return self;
        });
        XposedInterface framework=proxy(XposedInterface.class,(self,m,a)->builder);
        var hooks=new YModernHooks(framework,"test",1,e->errors.incrementAndGet());
        Method target=YModernHooksTest.class.getMethod("target",int.class);
        XposedInterface.Chain[] retained=new XposedInterface.Chain[1];
        var a=hooks.subscribe(target,0,chain->{retained[0]=chain;return chain.proceed(new Object[]{7});},()->{});
        var b=hooks.subscribe(target,1,chain->{chain.proceed();throw new IllegalStateException("failed after native");},()->{});
        XposedInterface.Chain nativeChain=proxy(XposedInterface.Chain.class,(self,m,args)->switch(m.getName()){
            case "getExecutable"->target;
            case "getThisObject"->null;
            case "getArgs"->Collections.singletonList(1);
            case "proceed"->{calls.incrementAndGet();yield args==null?1:((Object[])args[0])[0];}
            default->throw new AssertionError(m);
        });
        assertEquals(7,installed[0].intercept(nativeChain));
        assertEquals(1,calls.get());assertEquals(1,physical.get());assertEquals(1,errors.get());
        assertThrows(IllegalStateException.class,()->retained[0].getArgs());
        a.unhook();assertEquals(0,released.get());b.unhook();assertEquals(1,released.get());assertEquals(0,hooks.snapshot().methods());
        try(var scope=hooks.scope()){
            scope.subscribe(target,0,chain->chain.proceed(),()->{});
            assertEquals(1,scope.size());
        }
        assertEquals(2,released.get());assertEquals(0,hooks.snapshot().methods());
    }
}
