package com.yagay.common.services;

import com.yagay.hook.CommonRootCommand;
import java.util.*;

/** Explicit operation capability and user-authorized adapters. Never silently escalates after a side effect. */
public final class PrivilegeCoordinator {
    public enum Mode { ROOT, LSPOSED, SHIZUKU, ACCESSIBILITY, ANDROID }
    public enum State { AVAILABLE, UNAVAILABLE, DENIED }
    public record Request(String operation,String packageName,int userId,boolean confirmed){}
    public record Result(Mode mode,State state,boolean completed,String code){}
    public interface Adapter {
        Mode mode();
        State check(Request request);
        Result execute(Request request);
    }
    private final Map<Mode,Adapter> adapters=new EnumMap<>(Mode.class);
    public synchronized void register(Adapter adapter){adapters.put(adapter.mode(),Objects.requireNonNull(adapter));}
    public synchronized void unregister(Mode mode){adapters.remove(mode);}
    public static List<Mode> defaultPreference(){
        return Collections.unmodifiableList(Arrays.asList(Mode.ROOT,Mode.LSPOSED,Mode.SHIZUKU,Mode.ACCESSIBILITY,Mode.ANDROID));
    }
    /** Capability checks are read-only and isolated; untrusted/failed adapters are never executed. */
    public Map<Mode,State> probe(Request request){
        Objects.requireNonNull(request);
        Map<Mode,Adapter> snapshot;
        synchronized(this){snapshot=new EnumMap<>(adapters);}
        Map<Mode,State> results=new EnumMap<>(Mode.class);
        for(Mode mode:defaultPreference()){
            Adapter a=snapshot.get(mode);
            try{results.put(mode,a==null?State.UNAVAILABLE:Objects.requireNonNull(a.check(request)));}
            catch(RuntimeException|LinkageError failure){results.put(mode,State.UNAVAILABLE);}
        }
        return Collections.unmodifiableMap(results);
    }
    public Result execute(Request request,List<Mode> preference){
        Objects.requireNonNull(request);
        if(request.userId()<0||request.operation()==null||request.operation().isEmpty())throw new IllegalArgumentException("request");
        List<Adapter> choices=new ArrayList<>();
        synchronized(this){for(Mode mode:preference){Adapter a=adapters.get(mode);if(a!=null)choices.add(a);}}
        for(Adapter adapter:choices){
            State status;
            try{status=Objects.requireNonNull(adapter.check(request));}
            catch(RuntimeException|LinkageError failure){return new Result(adapter.mode(),State.UNAVAILABLE,false,"check_failed");}
            if(status==State.DENIED)return new Result(adapter.mode(),status,false,"denied");
            if(status==State.AVAILABLE){
                try{
                    Result result=Objects.requireNonNull(adapter.execute(request));
                    // Never report a different backend as the executor or attempt another side effect.
                    if(result.mode()!=adapter.mode()||result.state()==null||result.completed()&&result.state()!=State.AVAILABLE)
                        return new Result(adapter.mode(),status,false,"invalid_backend_result");
                    return result;
                }
                catch(RuntimeException|LinkageError failure){return new Result(adapter.mode(),status,false,"execution_uncertain");}
            }
        }
        return new Result(null,State.UNAVAILABLE,false,"no_adapter");
    }
    /** Root adapter only for explicitly allowlisted current-user force-stop operations. */
    public static Adapter rootStop(Set<String> packages,java.util.function.IntSupplier currentUser){
        Set<String> allowed=Collections.unmodifiableSet(new HashSet<>(packages));
        return new Adapter(){
            public Mode mode(){return Mode.ROOT;}
            public State check(Request request){
                if(!"force_stop".equals(request.operation()))return State.UNAVAILABLE;
                if(!request.confirmed()||!allowed.contains(request.packageName())||request.userId()!=currentUser.getAsInt())return State.DENIED;
                return CommonRootCommand.authorized()?State.AVAILABLE:State.UNAVAILABLE;
            }
            public Result execute(Request request){
                if(check(request)!=State.AVAILABLE)return new Result(mode(),State.DENIED,false,"not_authorized");
                var result=CommonRootCommand.stopPackage(request.packageName(),allowed,true);
                return new Result(mode(),State.AVAILABLE,result.ok(),result.status().name());
            }
        };
    }
}
