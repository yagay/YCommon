package com.yagay.common.hook.modern;

import com.yagay.common.sdk.plugin.YProcessHookLease;
import com.yagay.common.sdk.plugin.YPluginProtocol;
import com.yagay.hook.NativeInvocationBoundary;
import com.yagay.hook.HookMutation;
import com.yagay.hook.VerifiedGroup;
import com.yagay.hook.SharedHookDispatch;
import com.yagay.hook.dex.YDexEngine;
import com.yagay.hook.dex.DexRoleResolver;
import java.lang.reflect.Method;
import io.github.libxposed.api.XposedInterface;
import java.lang.reflect.Executable;
import java.util.*;
import java.util.function.Consumer;

/** Optional libxposed 102 adapter. One owner per process/classloader, no bundled framework.
 * Physical registrations are shared by ordered logical hooks. Unknown install/teardown
 * failures deliberately retain the cooperative lease until confirmed release or process exit. */
public final class YModernHooks {
    public enum Phase { BEFORE, AFTER }
    private record Listener(XposedInterface.Hooker hook, NativeInvocationBoundary boundary) {}
    private final SharedHookDispatch<Executable,Listener,XposedInterface.Chain> dispatch;
    private final int threshold;
    private final Consumer<Throwable> reporter;

    public YModernHooks(XposedInterface framework,String owner,int failureThreshold,Consumer<Throwable> reporter) {
        Objects.requireNonNull(framework);
        if(!YPluginProtocol.validId(owner)||failureThreshold<1)throw new IllegalArgumentException("owner/threshold");
        this.threshold=failureThreshold;this.reporter=Objects.requireNonNull(reporter);
        dispatch=new SharedHookDispatch<>((target,callback)->{
            // Build before acquiring the lease: builder failures cannot leave a physical registration.
            var builder=framework.hook(target).setExceptionMode(XposedInterface.ExceptionMode.PASSTHROUGH);
            var lease=YProcessHookLease.acquire(target,owner);
            var handle=Objects.requireNonNull(builder.intercept(callback::invoke));
            return ()->{handle.unhook();lease.close();};
        },(listeners,chain)->invoke(listeners,0,chain,chain.getThisObject(),chain.getArgs().toArray(),false,false));
    }
    /** Lower logical priority executes first. Physical priority remains framework default.
     * Keep the returned handle and explicitly unhook during owner shutdown/reload. */
    public SharedHookDispatch.Handle subscribe(Executable target,int priority,XposedInterface.Hooker hook,Runnable isolated) {
        return dispatch.subscribe(target,priority,new Listener(Objects.requireNonNull(hook),
            new NativeInvocationBoundary(threshold,reporter,Objects.requireNonNull(isolated))));
    }
    /** DEX engine callbacks observe the selected phase; they do not own/proceed the native chain.
     * The context is call-scoped; never retain it or invoke proceed from a DEX rule. */
    public YDexEngine.Installer<XposedInterface.Chain> dexInstaller(Phase phase,int priority) {
        Objects.requireNonNull(phase);
        return (method,callback)->subscribe(method,priority,chain->{
            if(phase==Phase.BEFORE){callback.invoke(new Observation(chain));return chain.proceed();}
            Object result=chain.proceed();callback.invoke(new Observation(chain));return result;
        },()->{});
    }
    @FunctionalInterface public interface MutationAction { void apply(HookMutation mutation) throws Throwable; }
    /** Typed before/after interception through the existing physical dispatcher.
     * No callback can invoke the original; constructor suppression is forbidden.
     * Return/argument edits are committed only when the callback returns normally. */
    public SharedHookDispatch.Handle subscribeMutation(Executable target,Phase phase,int priority,MutationAction action,Runnable isolated){
        Objects.requireNonNull(phase);Objects.requireNonNull(action);
        return subscribe(target,priority,chain->{
            if(phase==Phase.BEFORE){
                try(var mutation=HookMutation.before(target,chain.getThisObject(),chain.getArgs().toArray())){
                    action.apply(mutation);
                    if(mutation.suppressed())return mutation.result();
                    return mutation.argsChanged()?chain.proceed(mutation.args()):chain.proceed();
                }
            }
            Object nativeResult=chain.proceed();
            try(var mutation=HookMutation.after(target,chain.getThisObject(),chain.getArgs().toArray(),nativeResult)){
                action.apply(mutation);return mutation.result();
            }
        },isolated);
    }
    /** Opt-in DEX adapter for validated argument/result filtering and suppression.
     * Per-rule draft rollback is handled by YDexEngine; rules must not mutate host objects in place. */
    public YDexEngine.Installer<HookMutation> dexMutationInstaller(Phase phase,int priority){
        Objects.requireNonNull(phase);
        return (method,callback)->subscribeMutation(method,phase,priority,mutation->callback.invoke(mutation),()->{});
    }
    public record MutationMember(Executable target,Phase phase,int priority,MutationAction action) {
        public MutationMember {Objects.requireNonNull(target);Objects.requireNonNull(phase);Objects.requireNonNull(action);}
    }
    /** All positions in a multi-member contract stay inactive until the group is
     * registered. Retain the returned activation if release is uncertain. */
    public VerifiedGroup.Activation subscribeMutationGroup(List<MutationMember> members,
            java.util.function.Predicate<List<Executable>> contract,Runnable isolated){
        Objects.requireNonNull(contract);Objects.requireNonNull(isolated);
        return VerifiedGroup.activateGuarded(members,256,member->true,group->{
            List<Executable> targets=new ArrayList<>();
            for(MutationMember member:group)targets.add(member.target());
            return new HashSet<>(targets).size()==targets.size()&&contract.test(Collections.unmodifiableList(targets));
        },(member,active,isolate)->subscribeMutation(member.target(),member.phase(),member.priority(),
                draft->{if(active.getAsBoolean())member.action().apply(draft);},
                ()->{if(isolate.getAsBoolean())isolated.run();}));
    }
    public record RoleMutation(Phase phase,int priority,MutationAction action){
        public RoleMutation{Objects.requireNonNull(phase);Objects.requireNonNull(action);}
    }
    /** Complete structural discovery -> exact runtime methods -> one gated physical
     * registration contract. Missing roles, invalid classes and unmatched bindings
     * are rejected before touching the framework. */
    public VerifiedGroup.Activation subscribeDexRoleGroup(DexRoleResolver.Result result,ClassLoader loader,
            java.util.function.BiPredicate<String,Method> memberValid,
            java.util.function.Predicate<Map<String,Method>> groupValid,
            Map<String,RoleMutation> bindings,Runnable isolated)throws ReflectiveOperationException{
        Objects.requireNonNull(result);Objects.requireNonNull(isolated);
        Map<String,RoleMutation> snapshot=new LinkedHashMap<>(bindings);
        if(!snapshot.keySet().equals(result.members().keySet())||snapshot.values().contains(null))
            throw new IllegalArgumentException("incomplete role bindings");
        Map<String,Method> methods=DexRoleResolver.materializeRoles(result,loader,memberValid,groupValid);
        List<MutationMember> members=new ArrayList<>();
        for(var entry:methods.entrySet()){
            RoleMutation binding=snapshot.get(entry.getKey());
            members.add(new MutationMember(entry.getValue(),binding.phase(),binding.priority(),binding.action()));
        }
        return subscribeMutationGroup(members,targets->targets.size()==methods.size()&&
            new HashSet<>(targets).equals(new HashSet<>(methods.values())),isolated);
    }
    /** Owner-thread scope for logical subscriptions. Failed physical detach is retained for
     * explicit retry, and close throws so a reloadable module can refuse reinitialization. */
    public final class Scope implements AutoCloseable {
        private final Thread owner=Thread.currentThread();
        private final List<SharedHookDispatch.Handle> handles=new ArrayList<>();
        private boolean closed;
        private void check(){if(Thread.currentThread()!=owner)throw new IllegalStateException("scope owner thread");}
        public void subscribe(Executable target,int priority,XposedInterface.Hooker hook,Runnable isolated){
            check();if(closed||handles.size()>=256)throw new IllegalStateException("scope unavailable");
            handles.add(YModernHooks.this.subscribe(target,priority,hook,isolated));
        }
        public int size(){check();return handles.size();}
        @Override public void close(){
            check();closed=true;IllegalStateException failure=null;
            for(int i=handles.size()-1;i>=0;i--){
                try{handles.get(i).unhook();handles.remove(i);}
                catch(RuntimeException|LinkageError error){
                    if(failure==null)failure=new IllegalStateException("hook scope release uncertain",error);
                    else failure.addSuppressed(error);
                }
            }
            if(failure!=null)throw failure;
        }
    }
    public Scope scope(){return new Scope();}

    public SharedHookDispatch.Snapshot snapshot(){return dispatch.snapshot();}
    public String summary(){return dispatch.summary();}

    private static Object invoke(List<Listener> hooks,int index,XposedInterface.Chain terminal,
            Object receiver,Object[] args,boolean receiverChanged,boolean argsChanged)throws Throwable {
        if(index==hooks.size()){
            if(receiverChanged)return argsChanged?terminal.proceedWith(receiver,args):terminal.proceedWith(receiver);
            return argsChanged?terminal.proceed(args):terminal.proceed();
        }
        Listener listener=hooks.get(index);
        NativeInvocationBoundary.Call original=()->invoke(hooks,index+1,terminal,receiver,args,receiverChanged,argsChanged);
        return listener.boundary.invoke(tracker->{
            Cursor cursor=new Cursor(terminal,receiver,args,(r,a,rc,ac)->tracker.proceed(
                ()->invoke(hooks,index+1,terminal,r,a,receiverChanged||rc,argsChanged||ac)));
            try{return listener.hook.intercept(cursor);}finally{cursor.expire();}
        },original);
    }
    @FunctionalInterface private interface Next { Object call(Object r,Object[] a,boolean rc,boolean ac)throws Throwable; }
    private static class Cursor implements XposedInterface.Chain {
        private final Thread thread=Thread.currentThread();
        private XposedInterface.Chain terminal;
        private Object receiver;
        private Object[] args;
        private Next next;
        Cursor(XposedInterface.Chain terminal,Object receiver,Object[] args,Next next){
            this.terminal=terminal;this.receiver=receiver;this.args=args;this.next=next;
        }
        void expire(){terminal=null;receiver=null;args=null;next=null;}
        void check(){if(Thread.currentThread()!=thread||terminal==null)throw new IllegalStateException("expired/cross-thread hook chain");}
        public Executable getExecutable(){check();return terminal.getExecutable();}
        public Object getThisObject(){check();return receiver;}
        public List<Object> getArgs(){check();return Collections.unmodifiableList(Arrays.asList(args.clone()));}
        public Object getArg(int index){check();return args[index];}
        public Object proceed()throws Throwable{check();return next.call(receiver,args,false,false);}
        public Object proceed(Object[] replacement)throws Throwable{check();return next.call(receiver,replacement.clone(),false,true);}
        public Object proceedWith(Object r)throws Throwable{check();return next.call(r,args,true,false);}
        public Object proceedWith(Object r,Object[] replacement)throws Throwable{check();return next.call(r,replacement.clone(),true,true);}
    }
    private static final class Observation implements XposedInterface.Chain {
        private final XposedInterface.Chain chain;
        Observation(XposedInterface.Chain chain){this.chain=chain;}
        public Executable getExecutable(){return chain.getExecutable();}
        public Object getThisObject(){return chain.getThisObject();}
        public List<Object> getArgs(){return chain.getArgs();}
        public Object getArg(int index){return chain.getArg(index);}
        private Object forbidden(){throw new IllegalStateException("DEX observation cannot proceed");}
        public Object proceed(){return forbidden();}
        public Object proceed(Object[] args){return forbidden();}
        public Object proceedWith(Object receiver){return forbidden();}
        public Object proceedWith(Object receiver,Object[] args){return forbidden();}
    }
}
