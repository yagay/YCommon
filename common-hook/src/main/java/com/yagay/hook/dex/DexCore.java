package com.yagay.hook.dex;

import com.yagay.hook.internal.Api29;

import com.yagay.hook.ApkInventory;
import java.util.*;

/** A scan session owns one bridge per code-bearing APK, opened lazily and shared across rules. */
public final class DexCore implements AutoCloseable {
    public interface Backend {
        Session open(String apk) throws Exception;
        String identity();
    }
    public interface Session extends AutoCloseable {
        Iterable<?> find(Object query) throws Exception;
        String descriptor(Object data) throws Exception;
        void close() throws Exception;
    }
    @FunctionalInterface public interface Evidence {
        Set<DexMatcher.Feature> inspect(Object data) throws Exception;
    }
    public record Query(Object request, Evidence evidence, Map<DexMatcher.Feature,Object> probes) {
        public Query {
            Objects.requireNonNull(request); Objects.requireNonNull(evidence);
            probes=Api29.copyMap(probes);
        }
        public Query(Object request,Evidence evidence){this(request,evidence,Collections.emptyMap());}
        /** Each probe is an actual independent DexKit FindMethod query. The primary and
         * all probes should be narrowed to the relevant component to bound result sizes. */
        public static Query byFeatures(Object primary,Map<DexMatcher.Feature,Object> probes){
            return new Query(primary,data->Api29.set(),probes);
        }
    }
    private final Backend backend;
    private final List<String> paths;
    private final Map<String,Session> sessions = new LinkedHashMap<>();
    private boolean closed;
    private final java.util.function.LongSupplier clock;
    private final long startedNanos,budgetNanos;
    public static final class BudgetExceeded extends RuntimeException {
        private BudgetExceeded(){super("DEX scan budget exceeded");}
    }
    private final Map<Session,IdentityHashMap<Object,List<String>>> probeCache=new IdentityHashMap<>();
    public DexCore(Backend backend, ApkInventory.Snapshot apk) {this(backend,apk,0);}
    /** A worker-owned wall-clock budget; zero retains the existing unlimited policy.
     * JNI is not forcibly interrupted, but late results never reach materialization. */
    public DexCore(Backend backend,ApkInventory.Snapshot apk,long maxMillis){this(backend,apk,maxMillis,System::nanoTime);}
    DexCore(Backend backend,ApkInventory.Snapshot apk,long maxMillis,java.util.function.LongSupplier clock){
        this.backend=Objects.requireNonNull(backend);
        if(maxMillis<0||maxMillis>300000)throw new IllegalArgumentException("DEX scan budget");
        this.clock=Objects.requireNonNull(clock);this.startedNanos=clock.getAsLong();this.budgetNanos=maxMillis*1_000_000L;
        paths=apk.dex().stream().map(ApkInventory.Dex::path).distinct().collect(java.util.stream.Collectors.toList());
    }
    private void checkBudget()throws InterruptedException{
        if(Thread.currentThread().isInterrupted())throw new InterruptedException("scan interrupted");
        if(budgetNanos>0&&clock.getAsLong()-startedNanos>=budgetNanos)throw new BudgetExceeded();
    }
    private Iterable<?> find(Session session,Object query)throws Exception{
        checkBudget();Iterable<?> data=session.find(query);checkBudget();return data;
    }
    public List<DexMatcher.Candidate> scan(Query query, int limit) throws Exception {
        if (closed) throw new IllegalStateException("closed");
        if (limit < 1 || limit > 10000) throw new IllegalArgumentException("limit");
        checkBudget();
        List<DexMatcher.Candidate> out = new ArrayList<>();
        for (String path : paths) {
            checkBudget();
            Session session = sessions.get(path);
            if (session == null) {
                session = Objects.requireNonNull(backend.open(path));
                sessions.put(path,session);
                checkBudget();
            }
            Map<DexMatcher.Feature,Set<String>> evidenceByProbe=new EnumMap<>(DexMatcher.Feature.class);
            for(var probe:query.probes().entrySet()){
                var cached=probeCache.computeIfAbsent(session,k->new IdentityHashMap<>());
                List<String> hits=cached.get(probe.getValue());
                if(hits==null){
                    Set<String> fresh=new LinkedHashSet<>();
                    int seen=0;
                    for(Object data:find(session,probe.getValue())){
                        checkBudget();
                        if(++seen>limit)throw new IllegalStateException("probe overflow");
                        if(!fresh.add(session.descriptor(data)))throw new IllegalStateException("duplicate probe definition");
                    }
                    hits=Api29.copyList(fresh);
                    if(cached.size()<32&&hits.size()<=1024)cached.put(probe.getValue(),hits);
                }
                if(hits.size()>limit)throw new IllegalStateException("probe overflow");
                Set<String> descriptors=new HashSet<>(hits);
                evidenceByProbe.put(probe.getKey(),descriptors);
            }
            for (Object data : find(session,query.request())) {
                checkBudget();
                if (out.size() >= limit) throw new IllegalStateException("candidate overflow");
                String descriptor=session.descriptor(data);
                Set<DexMatcher.Feature> evidence=EnumSet.noneOf(DexMatcher.Feature.class);
                evidence.addAll(query.evidence().inspect(data));
                evidenceByProbe.forEach((feature,descriptors)->{if(descriptors.contains(descriptor))evidence.add(feature);});
                out.add(new DexMatcher.Candidate(descriptor,evidence));
            }
        }
        checkBudget();
        return Api29.copyList(out);
    }
    public record RoleQuery(String id,Query query,DexMatcher.Policy policy){
        public RoleQuery{
            if(id==null||!id.matches("[A-Za-z0-9_.-]{1,64}"))throw new IllegalArgumentException("role id");
            Objects.requireNonNull(query);Objects.requireNonNull(policy);
        }
    }
    /** All roles share this multi-APK session and one time budget. No partial scan is returned. */
    public DexRoleResolver.Result resolveRoles(List<RoleQuery> roles,int perRoleLimit,int groupMargin,int maxNodes,
            java.util.function.Predicate<Map<String,DexMatcher.Candidate>> relationship)throws Exception{
        if(roles==null||roles.size()<2||roles.size()>16||perRoleLimit<1||perRoleLimit>10000||
            groupMargin<1||maxNodes<1||maxNodes>100000)throw new IllegalArgumentException("role limits");
        Objects.requireNonNull(relationship);
        Set<String> roleIds=new HashSet<>();
        for(RoleQuery role:roles)if(!roleIds.add(role.id()))throw new IllegalArgumentException("duplicate role");
        List<DexRoleResolver.Role> candidates=new ArrayList<>();
        for(RoleQuery role:roles){
            candidates.add(new DexRoleResolver.Role(role.id(),role.policy(),scan(role.query(),perRoleLimit)));
        }
        // Check before each complete relationship evaluation, as well as before returning.
        DexRoleResolver.Result result=DexRoleResolver.resolve(candidates,groupMargin,maxNodes,group->{
            if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("role scan interrupted");
            if(budgetNanos>0&&clock.getAsLong()-startedNanos>=budgetNanos)throw new BudgetExceeded();
            return relationship.test(group);
        });
        checkBudget();
        return result;
    }
    @Override public void close() throws Exception {
        closed = true;
        Exception first = null;
        for (Session session : sessions.values()) {
            try { session.close(); }
            catch (Exception | LinkageError e) {
                if (first == null) first = new Exception("bridge close failed",e);
                else first.addSuppressed(e);
            }
        }
        sessions.clear();probeCache.clear();
        if (first != null) throw first;
    }
    /** Optional backend fallback when a backend cannot open an APK. Both adapters must
     * implement the same query contract; never fall back after an ambiguous/partial result. */
    public static Backend fallback(Backend primary,Backend secondary){
        Objects.requireNonNull(primary);Objects.requireNonNull(secondary);
        return new Backend(){
            public String identity(){return "fallback:"+DexCache.fingerprint(primary.identity(),secondary.identity());}
            public Session open(String apk)throws Exception{
                try{return primary.open(apk);}
                catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw interrupted;}
                catch(Exception|LinkageError first){
                    if(Thread.currentThread().isInterrupted())throw first;
                    try{return secondary.open(apk);}
                    catch(InterruptedException interrupted){Thread.currentThread().interrupt();interrupted.addSuppressed(first);throw interrupted;}
                    catch(Exception|LinkageError second){second.addSuppressed(first);throw second;}
                }
            }
        };
    }
}
