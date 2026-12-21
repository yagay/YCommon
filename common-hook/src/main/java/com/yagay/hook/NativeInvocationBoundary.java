package com.yagay.hook;

import java.util.Objects;
import java.util.function.Consumer;

/** A native call may complete, throw or be deliberately suppressed by the interceptor.
 * Recoverable module errors may fall back once, but a native exception is never swallowed. */
public final class NativeInvocationBoundary {
    @FunctionalInterface public interface Call { Object invoke() throws Throwable; }
    @FunctionalInterface public interface Interceptor { Object invoke(Tracker tracker) throws Throwable; }
    public static final class Tracker {
        private boolean called;
        private Object result;
        private Throwable failure;
        public boolean called(){return called;}
        public Object result(){return result;}
        public Throwable failure(){return failure;}
        public Object proceed(Call nativeCall)throws Throwable{
            if(called)throw new IllegalStateException("Repeated native invocation");
            called=true;
            try{return result=nativeCall.invoke();}
            catch(Throwable error){failure=error;throw error;}
        }
    }
    private final FailureFuse fuse;
    private final Consumer<Throwable> reporter;
    private final Runnable isolated;
    public NativeInvocationBoundary(int threshold,Consumer<Throwable> reporter,Runnable isolated){
        this.fuse=new FailureFuse(threshold);this.reporter=Objects.requireNonNull(reporter);this.isolated=Objects.requireNonNull(isolated);
    }
    public boolean active(){return !fuse.open();}
    public Object invoke(Interceptor module,Call original)throws Throwable{
        if(!active())return original.invoke();
        var tracker=new Tracker();
        try{
            Object result=module.invoke(tracker);
            if(tracker.failure()!=null)throw tracker.failure();
            fuse.success();return result;
        }catch(Throwable error){
            if(tracker.failure()!=null)throw tracker.failure();
            if(!CallbackBoundary.recoverable(error))throw error;
            CallbackBoundary.run(()->reporter.accept(error),ignored->{});
            if(fuse.failure())CallbackBoundary.run(isolated,ignored->{});
            return tracker.called()?tracker.result():original.invoke();
        }
    }
}
