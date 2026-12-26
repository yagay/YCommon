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
    private record OperationKey(Mode mode,String operation){}
    private record Registration(Adapter adapter){}
    private final Map<OperationKey,Registration> operations=new HashMap<>();
    /** Optional exact operation provider, takes precedence over the broad provider for its mode.
     * The caller supplies authorization; no package-specific restrictions are added by Common. */
    public synchronized AutoCloseable registerOperation(String operation,Adapter adapter){
        if(operation==null||!operation.matches("[A-Za-z0-9_.-]{1,100}"))throw new IllegalArgumentException("operation");
        OperationKey key=new OperationKey(Objects.requireNonNull(adapter.mode()),operation);
        if(operations.size()>=256||operations.containsKey(key))throw new IllegalStateException("operation registration unavailable");
        Registration registration=new Registration(adapter);operations.put(key,registration);
        return ()->{synchronized(this){if(operations.get(key)==registration)operations.remove(key);}};
    }
    private Adapter select(Mode mode,String operation){
        Registration specific=operations.get(new OperationKey(mode,operation));
        return specific==null?adapters.get(mode):specific.adapter();
    }
    /** Ownership-aware broad registration, without replacing an existing backend. */
    public synchronized AutoCloseable registerOwned(Adapter adapter){
        Objects.requireNonNull(adapter);
        Mode mode=Objects.requireNonNull(adapter.mode());
        if(adapters.containsKey(mode))throw new IllegalStateException("backend already registered");
        // Wrapper identity disambiguates two leases registered with the same adapter instance.
        Adapter owned=new Adapter(){
            public Mode mode(){return mode;}
            public State check(Request request){return adapter.check(request);}
            public Result execute(Request request){return adapter.execute(request);}
        };
        adapters.put(mode,owned);
        return ()->{synchronized(this){if(adapters.get(mode)==owned)adapters.remove(mode);}};
    }
    public synchronized void register(Adapter adapter){adapters.put(adapter.mode(),Objects.requireNonNull(adapter));}
    public synchronized void unregister(Mode mode){adapters.remove(mode);operations.keySet().removeIf(k->k.mode()==mode);}
    public static List<Mode> defaultPreference(){
        return Collections.unmodifiableList(Arrays.asList(Mode.ROOT,Mode.LSPOSED,Mode.SHIZUKU,Mode.ACCESSIBILITY,Mode.ANDROID));
    }
    /** Capability checks are read-only and isolated; untrusted/failed adapters are never executed. */
    public record Capability(State state,String code,boolean operationSpecific){}
    public Map<Mode,Capability> capabilities(Request request){
        Objects.requireNonNull(request);
        Map<Mode,Adapter> snapshot=new EnumMap<>(Mode.class);
        Set<Mode> exact=EnumSet.noneOf(Mode.class);
        synchronized(this){for(Mode mode:defaultPreference()){
            Adapter adapter=select(mode,request.operation());if(adapter!=null)snapshot.put(mode,adapter);
            if(operations.containsKey(new OperationKey(mode,request.operation())))exact.add(mode);
        }}
        Map<Mode,Capability> result=new EnumMap<>(Mode.class);
        for(Mode mode:defaultPreference()){
            Adapter adapter=snapshot.get(mode);
            State state=State.UNAVAILABLE;String code="not_registered";
            if(adapter!=null)try{state=Objects.requireNonNull(adapter.check(request));code=state.name().toLowerCase(Locale.ROOT);}
            catch(RuntimeException|LinkageError failure){code="probe_failed";}
            result.put(mode,new Capability(state,code,exact.contains(mode)));
        }
        return Collections.unmodifiableMap(result);
    }
    public Map<Mode,State> probe(Request request){
        Map<Mode,State> results=new EnumMap<>(Mode.class);
        capabilities(request).forEach((mode,capability)->results.put(mode,capability.state()));
        return Collections.unmodifiableMap(results);
    }
    public Result execute(Request request,List<Mode> preference){
        Objects.requireNonNull(request);
        if(request.userId()<0||request.operation()==null||request.operation().isEmpty())throw new IllegalArgumentException("request");
        List<Adapter> choices=new ArrayList<>();
        synchronized(this){for(Mode mode:new LinkedHashSet<>(preference)){Adapter a=select(mode,request.operation());if(a!=null)choices.add(a);}}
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
