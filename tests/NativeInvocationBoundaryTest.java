package com.yagay.hook;
import java.util.concurrent.atomic.AtomicInteger;
public final class NativeInvocationBoundaryTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args)throws Throwable{
        var calls=new AtomicInteger();var errors=new AtomicInteger();var isolated=new AtomicInteger();
        var guard=new NativeInvocationBoundary(3,e->errors.incrementAndGet(),isolated::incrementAndGet);
        NativeInvocationBoundary.Call nativeCall=()->{calls.incrementAndGet();return "host";};
        check(guard.invoke(t->null,nativeCall)==null && calls.get()==0);
        check(guard.invoke(t->{throw new IllegalArgumentException();},nativeCall).equals("host"));
        check(guard.invoke(t->{t.proceed(nativeCall);throw new IllegalStateException();},nativeCall).equals("host"));
        check(guard.invoke(t->{t.proceed(nativeCall);return t.proceed(nativeCall);},nativeCall).equals("host"));
        check(calls.get()==3 && errors.get()==3 && isolated.get()==1 && !guard.active());
        check(guard.invoke(t->{throw new AssertionError();},nativeCall).equals("host") && calls.get()==4);
        var fresh=new NativeInvocationBoundary(3,e->errors.incrementAndGet(),()->{});
        var nativeError=new IllegalStateException("host");
        try{fresh.invoke(t->{try{t.proceed(()->{throw nativeError;});}catch(Exception e){}return "wrong";},nativeCall);throw new AssertionError();}
        catch(IllegalStateException e){check(e==nativeError);}
        check(errors.get()==3&&calls.get()==4);
        var fatal=new OutOfMemoryError();
        try{fresh.invoke(t->{throw fatal;},nativeCall);throw new AssertionError();}
        catch(OutOfMemoryError e){check(e==fatal);}
        check(calls.get()==4);
        System.out.println("Native invocation boundary tests passed");
    }
}
