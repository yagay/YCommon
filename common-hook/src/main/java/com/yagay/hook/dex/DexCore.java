package com.yagay.hook.dex;

import com.yagay.hook.internal.Api29;

import com.yagay.hook.ApkInventory;
import java.lang.reflect.*;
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
    private final Map<Session,IdentityHashMap<Object,List<String>>> probeCache=new IdentityHashMap<>();
    public DexCore(Backend backend, ApkInventory.Snapshot apk) {
        this.backend = Objects.requireNonNull(backend);
        paths = apk.dex().stream().map(ApkInventory.Dex::path).distinct().collect(java.util.stream.Collectors.toList());
    }
    public List<DexMatcher.Candidate> scan(Query query, int limit) throws Exception {
        if (closed) throw new IllegalStateException("closed");
        if (limit < 1 || limit > 10000) throw new IllegalArgumentException("limit");
        List<DexMatcher.Candidate> out = new ArrayList<>();
        for (String path : paths) {
            if(Thread.currentThread().isInterrupted())throw new InterruptedException("scan interrupted");
            Session session = sessions.get(path);
            if (session == null) {
                session = Objects.requireNonNull(backend.open(path));
                sessions.put(path,session);
            }
            Map<DexMatcher.Feature,Set<String>> evidenceByProbe=new EnumMap<>(DexMatcher.Feature.class);
            for(var probe:query.probes().entrySet()){
                var cached=probeCache.computeIfAbsent(session,k->new IdentityHashMap<>());
                List<String> hits=cached.get(probe.getValue());
                if(hits==null){
                    Set<String> fresh=new LinkedHashSet<>();
                    int seen=0;
                    for(Object data:session.find(probe.getValue())){
                        if(Thread.currentThread().isInterrupted())throw new InterruptedException("probe interrupted");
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
            for (Object data : session.find(query.request())) {
                if(Thread.currentThread().isInterrupted())throw new InterruptedException("scan interrupted");
                if (out.size() >= limit) throw new IllegalStateException("candidate overflow");
                String descriptor=session.descriptor(data);
                Set<DexMatcher.Feature> evidence=EnumSet.noneOf(DexMatcher.Feature.class);
                evidence.addAll(query.evidence().inspect(data));
                evidenceByProbe.forEach((feature,descriptors)->{if(descriptors.contains(descriptor))evidence.add(feature);});
                out.add(new DexMatcher.Candidate(descriptor,evidence));
            }
        }
        return Api29.copyList(out);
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
    /** DexKit 2.x adapter. The consumer supplies the actual FindMethod object and its DexKit
     * classloader, and loads the native library before opening a scan. No mandatory JNI in YCommon. */
    public static Backend dexKit(ClassLoader loader, String dexKitVersion) {
        Objects.requireNonNull(loader);
        if (dexKitVersion == null || Api29.blank(dexKitVersion)) throw new IllegalArgumentException("version");
        return new Backend() {
            public String identity() { return "dexkit-2:"+dexKitVersion; }
            public Session open(String apk) throws Exception {
                Class<?> bridge = Class.forName("org.luckypray.dexkit.DexKitBridge",true,loader);
                Class<?> query = Class.forName("org.luckypray.dexkit.query.FindMethod",false,loader);
                Method create = bridge.getMethod("create",String.class);
                Method find = bridge.getMethod("findMethod",query);
                Method close = bridge.getMethod("close");
                Object handle = invoke(create,null,apk);
                return new Session() {
                    private final Map<Class<?>,Method> descriptors=new HashMap<>();
                    public Iterable<?> find(Object request) throws Exception {
                        return (Iterable<?>) invoke(find,handle,request);
                    }
                    public String descriptor(Object data) throws Exception {
                        Method method=descriptors.get(data.getClass());
                        if(method==null){method=data.getClass().getMethod("getDescriptor");if(descriptors.size()<16)descriptors.put(data.getClass(),method);}
                        return (String) invoke(method,data);
                    }
                    public void close() throws Exception { invoke(close,handle); }
                };
            }
        };
    }
    private static Object invoke(Method method,Object owner,Object... args) throws Exception {
        try { return method.invoke(owner,args); }
        catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) throw ex;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        }
    }
}
