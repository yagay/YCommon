package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.BooleanSupplier;
import java.util.Objects;

/** A bounded, complete group of distinct verified members. No partial acceptance. */
public final class VerifiedGroup {
    private VerifiedGroup(){}
    public static <T> boolean valid(List<T> members,int max,Predicate<T> memberValid,Predicate<List<T>> groupValid){
        if(members==null||max<1||members.isEmpty()||members.size()>max)return false;
        var seen=new HashSet<T>();
        for(T member:members)if(member==null||!seen.add(member)||!memberValid.test(member))return false;
        return groupValid.test(Api29.copyList(members));
    }
    public static <C,T> List<T> materialize(List<C> raw,int max,VerifiedResolution.Materialize<C,T> resolver,
            Predicate<T> memberValid,Predicate<List<T>> groupValid)throws ReflectiveOperationException{
        if(raw==null||max<1||raw.isEmpty()||raw.size()>max)throw new NoSuchMethodException("group candidate count rejected");
        var members=new ArrayList<T>(raw.size());
        for(C candidate:raw){
            if(candidate==null)throw new NoSuchMethodException("null group candidate");
            members.add(resolver.resolve(candidate));
        }
        if(!valid(members,max,memberValid,groupValid))throw new NoSuchMethodException("incomplete, duplicate or invalid group");
        return Api29.copyList(members);
    }
    /** Repair only the same logical member of an unchanged, verified group.
     * Order may differ; membership may not. No remapping to another candidate. */
    public static <T> T sameMember(List<T> original,List<T> fresh,T target,int max,
            Predicate<T> memberValid,Predicate<List<T>> groupValid)throws ReflectiveOperationException{
        if(!valid(original,max,memberValid,groupValid)||!valid(fresh,max,memberValid,groupValid)||
                !new HashSet<>(original).equals(new HashSet<>(fresh))||!original.contains(target))
            throw new NoSuchMethodException("group contract changed");
        for(T member:fresh)if(member.equals(target))return member;
        throw new NoSuchMethodException("group member missing");
    }
    @FunctionalInterface public interface GroupInstaller<T> {
        /** The installed callback must consult the supplied gate on each invocation.
         * Failed installs must not leave an unowned active callback. */
        SharedHookDispatch.Handle install(T target,BooleanSupplier active);
    }
    @FunctionalInterface public interface GuardedInstaller<T> {
        SharedHookDispatch.Handle install(T target,BooleanSupplier active,BooleanSupplier isolate);
    }
    /** Validate the entire contract before installing any member, then publish
     * activation only after all leases are acquired. No replacement on partial failure. */
    public static <T> Activation activate(List<T> members,int max,Predicate<T> memberValid,
            Predicate<List<T>> groupValid,GroupInstaller<T> installer){
        Objects.requireNonNull(installer);
        return activateGuarded(members,max,memberValid,groupValid,(target,active,isolate)->installer.install(target,active));
    }
    /** A member failure can gate the entire group from any callback thread.
     * Actual physical detach remains with the owner. No isolated group reactivates. */
    public static <T> Activation activateGuarded(List<T> members,int max,Predicate<T> memberValid,
            Predicate<List<T>> groupValid,GuardedInstaller<T> installer){
        if(members==null||max<1||max>256||members.isEmpty()||members.size()>max)
            throw new IllegalArgumentException("unverified group");
        List<T> snapshot=new ArrayList<>(members);
        if(!valid(snapshot,max,memberValid,groupValid))throw new IllegalArgumentException("unverified group");
        Objects.requireNonNull(installer);
        Activation result=new Activation();
        try {
            for(T member:snapshot)
                result.handles.add(Objects.requireNonNull(installer.install(member,result::active,result::isolate)));
            result.markActive();
        }catch(RuntimeException|LinkageError error){
            result.failureCode=error.getClass().getSimpleName();
            result.setState(Activation.State.INSTALL_FAILED);
            try{result.close();}
            catch(RuntimeException|LinkageError ignored){return result;}
            result.setState(Activation.State.INSTALL_FAILED);
        }
        return result;
    }
    public static final class Activation implements AutoCloseable {
        public enum State{STAGING,ACTIVE,INSTALL_FAILED,RELEASE_UNCERTAIN,RELEASED,ISOLATED}
        private final Thread owner=Thread.currentThread();
        private final List<SharedHookDispatch.Handle> handles=new ArrayList<>();
        private volatile State state=State.STAGING;
        private volatile String failureCode="";
        private Activation(){}
        private synchronized void markActive(){if(state==State.STAGING)state=State.ACTIVE;}
        private synchronized void setState(State next){state=next;}
        private synchronized boolean isolate(){
            if(state!=State.ACTIVE&&state!=State.STAGING)return false;
            failureCode="member_isolated";state=State.ISOLATED;return true;
        }
        public boolean active(){return state==State.ACTIVE;}
        public State state(){return state;}
        public String failureCode(){return failureCode;}
        @Override public void close(){
            if(Thread.currentThread()!=owner)throw new IllegalStateException("group owner thread");
            setState(State.RELEASE_UNCERTAIN); // Gate before detaching any member.
            IllegalStateException failure=null;
            for(int i=handles.size()-1;i>=0;i--){
                try{handles.get(i).unhook();handles.remove(i);}
                catch(RuntimeException|LinkageError error){
                    failureCode=error.getClass().getSimpleName();
                    if(failure==null)failure=new IllegalStateException("group release uncertain",error);
                    else failure.addSuppressed(error);
                }
            }
            if(failure!=null)throw failure;
            setState(State.RELEASED);
        }
    }
}
