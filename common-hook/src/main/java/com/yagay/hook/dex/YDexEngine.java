package com.yagay.hook.dex;

import com.yagay.hook.internal.Api29;

import com.yagay.hook.*;
import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

/** Process/classloader-scoped engine. Run reload on a worker or deliberate early-hook path.
 * Consumer owns framework dispatch, actual feature mutations, and rule delivery. */
public final class YDexEngine<C> implements AutoCloseable {
    @FunctionalInterface public interface Universal { Method resolve() throws Exception; }
    @FunctionalInterface public interface Action<C> {
        /** Return true ONLY for explicit evidence of the intended effect. */
        boolean apply(C context) throws Exception;
    }
    @FunctionalInterface public interface Diagnostic {
        void record(String rule, CommonFeatureDiagnostics.Stage stage,String detail,long count);
    }
    /** Rule revision must change for any query, validator, callback semantics or score policy change.
     * Use trusted local rules; remote transport/authentication belongs to the consumer. */
    public record Rule<C>(String id,String revision,boolean enabled,int priority,
                          Universal universal,DexCore.Query query,DexMatcher.Policy policy,
                          Predicate<Method> validator,Action<C> action) {
        public Rule {
            if(id==null||!id.matches("[A-Za-z0-9_.-]{1,100}")||revision==null||Api29.blank(revision)||revision.length()>200)
                throw new IllegalArgumentException("rule identity");
            if(universal==null&&query==null)throw new IllegalArgumentException("missing resolver");
            if(query!=null)Objects.requireNonNull(policy);
            Objects.requireNonNull(validator);Objects.requireNonNull(action);
        }
    }
    /** A port may invoke the engine callback during a before/after hook, never as the original call.
     * Installation must either return an owned handle or throw before physical registration.
     * Scope one dispatcher per process/classloader and callback phase. */
    @FunctionalInterface public interface Installer<C> {
        SharedHookDispatch.Handle install(Method method,SharedHookDispatch.Invocation<C> callback);
    }
    public record Status(String revision,String phase,long triggers,long effects,long errors,boolean isolated) {}
    public record ProjectAdapter(String project,String process,ClassLoader loader,ApkInventory.Snapshot apk) {
        public ProjectAdapter {
            if(project==null||Api29.blank(project)||process==null||Api29.blank(process))throw new IllegalArgumentException("scope");
            Objects.requireNonNull(apk);
        }
        /** Build the multi-DEX and split APK inventory with explicit bounded limits.
         * Version is cache metadata, never a compatibility gate. */
        public static ProjectAdapter inspect(String project,String process,ClassLoader loader,String pkg,
                String base,String[] splits,long version,long updated,String reset,
                long maxDex,long maxTotal,int maxEntries) throws java.io.IOException {
            return new ProjectAdapter(project,process,loader,ApkInventory.inspect(ApkInventory.paths(base,splits),
                "ydex-v1",pkg,version,updated,reset,maxDex,maxTotal,maxEntries));
        }
        String scope(){return DexCache.fingerprint(project,process);}
    }
    private final ProjectAdapter project;
    private final DexCore.Backend backend;
    private final DexCache cache;
    private final Diagnostic log;
    private final int limit,failures;
    private final Map<String,Slot> slots=new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.atomic.AtomicBoolean changing=new java.util.concurrent.atomic.AtomicBoolean();
    private final List<Slot> retired=new ArrayList<>();
    private final SharedHookDispatch<Method,Slot,C> dispatch;
    private volatile boolean closed;
    private volatile long scanBudgetMillis;
    private volatile java.util.function.Consumer<Runnable> repairScheduler;
    private record RepairKey(String id,String revision){}
    private final Set<RepairKey> repairAttempts=java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final class Slot {
        final Rule<C> rule;
        final FailureFuse fuse=new FailureFuse(failures);
        final AtomicLong triggers=new AtomicLong(),effects=new AtomicLong(),errors=new AtomicLong();
        volatile String phase="DISCOVERY";
        volatile boolean active;
        SharedHookDispatch.Handle handle;
        Slot(Rule<C> rule){this.rule=rule;}
        void call(C context){
            if(!active||fuse.open())return;
            long count=triggers.incrementAndGet();
            if(count==1)event(rule.id(),CommonFeatureDiagnostics.Stage.TRIGGERED,"callback",1);
            Runnable rollback=context instanceof HookMutation mutation?mutation.rollbackPoint():()->{};
            try {
                boolean applied=rule.action().apply(context);
                fuse.success();
                if(applied){
                    long n=effects.incrementAndGet();
                    if(n==1||n%100==0)event(rule.id(),CommonFeatureDiagnostics.Stage.APPLIED,"explicit effect",n);
                }
            }catch(Exception|LinkageError e){
                rollback.run();
                if(e instanceof InterruptedException)Thread.currentThread().interrupt();
                errors.incrementAndGet();
                event(rule.id(),CommonFeatureDiagnostics.Stage.ERROR,e.getClass().getSimpleName(),1);
                if(fuse.failure()){
                    active=false;phase="ISOLATED";
                    event(rule.id(),CommonFeatureDiagnostics.Stage.ISOLATED,"failure fuse open",1);
                    requestRepair(this);
                }
            }
        }
        Status status(){return new Status(rule.revision(),phase,triggers.get(),effects.get(),errors.get(),fuse.open());}
    }
    public YDexEngine(ProjectAdapter project,DexCore.Backend backend,DexCache cache,
                      Installer<C> installer,Diagnostic diagnostic,int candidateLimit,int failureThreshold){
        this.project=Objects.requireNonNull(project);this.backend=Objects.requireNonNull(backend);
        this.cache=Objects.requireNonNull(cache);this.log=Objects.requireNonNull(diagnostic);
        if(candidateLimit<1||candidateLimit>10000||failureThreshold<1)throw new IllegalArgumentException("limits");
        limit=candidateLimit;failures=failureThreshold;
        dispatch=new SharedHookDispatch<>(Objects.requireNonNull(installer)::install,(hooks,context)->{
            for(Slot slot:hooks)slot.call(context);
            return null;
        });
    }
    /** Optional worker scan budget per reload/repair; zero retains the old policy.
     * Changes apply to the next scan. JNI calls may complete after the budget. */
    public void configureScanBudget(long maxMillis){
        if(maxMillis<0||maxMillis>300000)throw new IllegalArgumentException("DEX scan budget");
        scanBudgetMillis=maxMillis;
    }
    /** Opt-in bounded repair; scheduler must enqueue on an owner worker, never invoke inline. */
    public void configureRepair(java.util.function.Consumer<Runnable> scheduler){repairScheduler=scheduler;}
    private void requestRepair(Slot failed){
        var scheduler=repairScheduler;
        if(scheduler==null||closed||!repairAttempts.add(new RepairKey(failed.rule.id(),failed.rule.revision())))return;
        try{scheduler.accept(()->{
            if(!changing.compareAndSet(false,true))return;
            try{
                if(closed||slots.get(failed.rule.id())!=failed||!failed.phase.equals("ISOLATED"))return;
                try(DexCore scan=new DexCore(backend,project.apk(),scanBudgetMillis)){
                    Slot staged=new Slot(failed.rule);
                    if(!prepare(staged,scan,true))return;
                    if(!release(failed)){if(!release(staged))retired.add(staged);return;}
                    slots.put(failed.rule.id(),staged);staged.active=true;
                    event(staged.rule.id(),CommonFeatureDiagnostics.Stage.REGISTERED,"repair registered; effect unverified",1);
                }catch(Exception|LinkageError e){event(failed.rule.id(),CommonFeatureDiagnostics.Stage.ERROR,"repair "+e.getClass().getSimpleName(),1);}
            }finally{changing.set(false);}
        });}catch(RuntimeException|LinkageError e){event(failed.rule.id(),CommonFeatureDiagnostics.Stage.ERROR,"repair scheduling failed",1);}
    }
    public static Diagnostic processLog(CommonProcessLog log){
        return (rule,stage,detail,count)->log.record(1,"YDexEngine "+rule+" "+stage+" "+detail+" count="+count,null);
    }
    private void event(String id,CommonFeatureDiagnostics.Stage stage,String detail,long count){
        CallbackBoundary.run(()->log.record(id,stage,detail,count),ignored->{});
    }
    /** Hot reload: unchanged revisions retain the existing lease. Disabled/removed rules
     * are logically gated before unhook. Failed releases stay owned and block replacement. */
    public Map<String,Status> reload(Collection<Rule<C>> rules,boolean force){
        if(!changing.compareAndSet(false,true))throw new IllegalStateException("rule transition already running");
        try{
            if(closed)throw new IllegalStateException("closed");
            Map<String,Rule<C>> next=new LinkedHashMap<>();
            for(Rule<C> r:rules)if(next.putIfAbsent(r.id(),r)!=null||next.size()>256)throw new IllegalArgumentException("duplicate/too many rules");
            if(force)repairAttempts.clear();
            repairAttempts.removeIf(key->next.values().stream().noneMatch(r->r.enabled()&&key.equals(new RepairKey(r.id(),r.revision()))));
            retired.removeIf(this::release);
            for(var entry:new ArrayList<>(slots.entrySet())){
                Rule<C> desired=next.get(entry.getKey());
                if(desired==null||!desired.enabled()||entry.getValue().phase.equals("RELEASE_FAILED")){
                    if(release(entry.getValue()))slots.remove(entry.getKey(),entry.getValue());
                }
            }
            try(DexCore scan=new DexCore(backend,project.apk(),scanBudgetMillis)){
                for(Rule<C> rule:next.values()){
                    if(!rule.enabled())continue;
                    Slot old=slots.get(rule.id());
                    if(old!=null&&(old.phase.equals("RELEASE_FAILED")||!force&&old.rule.revision().equals(rule.revision())&&(old.phase.equals("REGISTERED")||old.phase.equals("ISOLATED"))))continue;
                    Slot staged=new Slot(rule);
                    if(!prepare(staged,scan,force)){
                        if(old==null)slots.put(rule.id(),staged);
                        else event(rule.id(),CommonFeatureDiagnostics.Stage.BLOCKED,"replacement unavailable; previous revision retained",1);
                        continue;
                    }
                    // Staged callback is inactive. Switch only after old registration is released.
                    if(old!=null&&!release(old)){
                        if(!release(staged))retired.add(staged);
                        continue;
                    }
                    slots.put(rule.id(),staged);staged.active=true;
                    event(rule.id(),CommonFeatureDiagnostics.Stage.REGISTERED,"physical/logical lease",1);
                }
            }catch(Exception|LinkageError e){event("engine",CommonFeatureDiagnostics.Stage.ERROR,"scan close "+e.getClass().getSimpleName(),1);}
            return snapshot();
        }finally{changing.set(false);}
    }
    /** Submit an immutable rule-list snapshot to the owning executor. Cancellation before
     * execution prevents reload; an in-flight native scan cannot be guaranteed interruptible. */
    public java.util.concurrent.Future<Map<String,Status>> reloadAsync(Collection<Rule<C>> rules,boolean force,
            java.util.concurrent.Executor owner){
        List<Rule<C>> copy=Api29.copyList(rules);Objects.requireNonNull(owner);
        var task=new java.util.concurrent.FutureTask<Map<String,Status>>(() -> reload(copy,force));
        try{owner.execute(task);}catch(RuntimeException|LinkageError rejected){task.cancel(false);throw rejected;}
        return task;
    }

    private static final class ResolutionPending extends RuntimeException {
        final CommonFeatureDiagnostics.Stage stage;
        ResolutionPending(CommonFeatureDiagnostics.Stage stage){super(stage.name());this.stage=stage;}
    }
    private boolean prepare(Slot slot,DexCore scan,boolean force){
        Rule<C> rule=slot.rule;
        long start=System.nanoTime();
        event(rule.id(),CommonFeatureDiagnostics.Stage.DISCOVERY,"resolve",1);
        try{
            Method method=null;
            if(rule.universal()!=null){
                try{Method candidate=rule.universal().resolve();if(candidate!=null&&rule.validator().test(candidate))method=candidate;}
                catch(ClassNotFoundException|LinkageError e){
                    event(rule.id(),CommonFeatureDiagnostics.Stage.DEFERRED,"universal class unavailable",1);
                    if(rule.query()==null)throw new ResolutionPending(CommonFeatureDiagnostics.Stage.DEFERRED);
                }catch(Exception e){event(rule.id(),CommonFeatureDiagnostics.Stage.OBSERVED,"universal unavailable "+e.getClass().getSimpleName(),1);}
            }
            if(method==null&&rule.query()!=null)method=dynamic(rule,scan,force);
            if(method==null){slot.phase="MISSING";event(rule.id(),CommonFeatureDiagnostics.Stage.MISSING,"no validated target",1);return false;}
            slot.phase="MATCHED";
            event(rule.id(),CommonFeatureDiagnostics.Stage.MATCHED,"elapsed_us="+(System.nanoTime()-start)/1000,1);
            event(rule.id(),CommonFeatureDiagnostics.Stage.VALIDATED,"live method contract",1);
            slot.handle=dispatch.subscribe(method,rule.priority(),slot);
            slot.phase="REGISTERED";
            return true;
        }catch(DexCore.BudgetExceeded budget){
            slot.phase="DEFERRED";
            event(rule.id(),CommonFeatureDiagnostics.Stage.DEFERRED,"scan budget exhausted",1);
            return false;
        }catch(ResolutionPending pending){
            slot.phase=pending.stage.name();
            event(rule.id(),pending.stage,"candidate not safe to publish",1);
            return false;
        }catch(Exception|LinkageError e){
            if(e instanceof InterruptedException)Thread.currentThread().interrupt();
            slot.phase="ERROR";slot.errors.incrementAndGet();event(rule.id(),CommonFeatureDiagnostics.Stage.ERROR,e.getClass().getSimpleName(),1);return false;
        }
    }
    private Method dynamic(Rule<C> rule,DexCore scan,boolean force) throws Exception {
        String scope=project.scope();
        String identity=DexCache.fingerprint("ydex-v1",project.apk().fingerprint(),backend.identity(),rule.id(),
                rule.revision(),new TreeSet<>(rule.policy().required()).toString(),
                Integer.toString(rule.policy().minScore()),Integer.toString(rule.policy().margin()));
        String cached=force?null:cache.read(scope,rule.id(),identity);
        if(cached!=null){
            try {
                Method method=DexMatcher.resolve(cached,project.loader());
                if(rule.validator().test(method)){
                    event(rule.id(),CommonFeatureDiagnostics.Stage.OBSERVED,"cache hit",1);
                    return method;
                }
            }catch(ClassNotFoundException|LinkageError deferred){
                event(rule.id(),CommonFeatureDiagnostics.Stage.DEFERRED,"cached class unavailable; revalidate",1);
            }catch(NoSuchMethodException ignored){}
            catch(ReflectiveOperationException invalid){throw invalid;}
        }
        cache.erase(scope,rule.id());
        var match=DexMatcher.selectValidated(scan.scan(rule.query(),limit),rule.policy(),descriptor->{
            try{return rule.validator().test(DexMatcher.resolve(descriptor,project.loader()));}
            catch(ClassNotFoundException|LinkageError unresolved){
                // An unresolved qualified candidate may outrank the others. Do not
                // publish a different candidate from an incomplete live validation.
                throw new ResolutionPending(CommonFeatureDiagnostics.Stage.DEFERRED);
            }catch(NoSuchMethodException invalid){return false;}
            catch(ReflectiveOperationException unexpected){throw new IllegalStateException("descriptor validation failed",unexpected);}
        });
        event(rule.id(),CommonFeatureDiagnostics.Stage.OBSERVED,match.outcome()+" candidates="+match.candidates(),1);
        if(match.outcome().startsWith("AMBIGUOUS"))throw new ResolutionPending(CommonFeatureDiagnostics.Stage.AMBIGUOUS);
        if(match.candidate()==null)return null;
        Method method=DexMatcher.resolve(match.candidate().descriptor(),project.loader());
        if(!rule.validator().test(method))return null;
        try{cache.write(scope,rule.id(),identity,match.candidate().descriptor());}
        catch(Exception e){event(rule.id(),CommonFeatureDiagnostics.Stage.OBSERVED,"cache write unavailable",1);}
        return method;
    }
    private boolean release(Slot slot){
        slot.active=false;
        if(slot.handle==null)return true;
        try{
            slot.handle.unhook();slot.handle=null;slot.phase="RELEASED";
            event(slot.rule.id(),CommonFeatureDiagnostics.Stage.RESTORED,"lease released",1);return true;
        }catch(RuntimeException|LinkageError e){
            slot.phase="RELEASE_FAILED";
            event(slot.rule.id(),CommonFeatureDiagnostics.Stage.BLOCKED,"release uncertain",1);return false;
        }
    }
    public Map<String,Status> snapshot(){
        Map<String,Status> result=new LinkedHashMap<>();
        slots.forEach((id,s)->result.put(id,s.status()));
        return Collections.unmodifiableMap(result);
    }
    public SharedHookDispatch.Snapshot registrations(){return dispatch.snapshot();}
    @Override public void close(){
        if(!changing.compareAndSet(false,true))throw new IllegalStateException("rule transition already running");
        try{
            closed=true;slots.values().removeIf(this::release);retired.removeIf(this::release);
            if(!slots.isEmpty()||!retired.isEmpty())
                throw new IllegalStateException("DEX engine release uncertain; retry close or restart process");
        }
        finally{changing.set(false);}
    }
}
