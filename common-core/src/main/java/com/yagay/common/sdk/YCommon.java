package com.yagay.common.sdk;

import com.yagay.hook.CommonEarlyConfig;
import com.yagay.hook.CommonProcessLog;
import com.yagay.hook.ConfigDelta;
import com.yagay.hook.internal.Api29;
import java.io.File;
import java.util.*;

/** Process-owned SDK runtime. No automatic permissions, hooks, network or global exception handler. */
public final class YCommon implements AutoCloseable {
    public enum State { STARTING, RUNNING, CLOSING, CLOSED }
    public enum ModuleState { ACTIVE, FAILED, BLOCKED, CLOSED }
    public record Config(long revision, CommonEarlyConfig values) {}
    public record ModuleStatus(ModuleState state, String errorType) {}
    public record Diagnostics(String projectId, String processName, State state, long revision,
            Map<String, ModuleStatus> modules, CommonProcessLog.WriterState logState,
            long rejectedLogs, long unconfirmedLogs) {}

    public interface Module {
        String id();
        default Set<String> dependencies() { return Collections.emptySet(); }
        /** Return ownership of all registrations; on failure the module must undo its partial work. */
        AutoCloseable start(YCommon runtime) throws Exception;
        /** Called serially after a new snapshot is published. Must be nonblocking. */
        default void configChanged(Config config, Set<String> changed) throws Exception {}
    }

    /**
     * Explicit opt-in: start may be called again after successful close. Implementations must
     * release every owned registration and throw if physical release cannot be confirmed.
     */
    public interface ReloadableModule extends Module {}
    public enum RestartResult { RESTARTED, NOT_FOUND, UNSUPPORTED, BLOCKED, RELEASE_UNCERTAIN, START_FAILED }
    private record Entry(String id, Module module, Set<String> dependencies) {}
    private static String id(String value) {
        if (value == null || !value.matches("[A-Za-z0-9_.-]{1,100}")) throw new IllegalArgumentException("invalid id");
        return value;
    }
    public static final class Options {
        private final String projectId;
        private final List<Module> modules = new ArrayList<>();
        private final Set<String> disabled = new HashSet<>();
        private Config config = new Config(0, new CommonEarlyConfig(Collections.emptyMap()));
        public Options(String projectId) { this.projectId = id(projectId); }
        /** Explicit user/owner-selected startup safe mode. Does not infer a crash from process death. */
        public Options disableModule(String moduleId) { disabled.add(id(moduleId)); return this; }
        public Options module(Module module) { modules.add(Objects.requireNonNull(module)); return this; }
        /** Discover providers declared in the consumer APK META-INF/services. No hardcoded module list. */
        public Options discoverModules(ClassLoader loader){
            Objects.requireNonNull(loader);
            List<Module> discovered=new ArrayList<>();
            try{
                for(Module module:ServiceLoader.load(Module.class,loader)){
                    if(discovered.size()>=256)throw new IllegalStateException("module discovery limit");
                    discovered.add(module);
                }
            }catch(ServiceConfigurationError invalid){throw new IllegalStateException("invalid packaged module provider",invalid);}
            modules.addAll(discovered);return this;
        }
        public Options config(long revision, Map<String, ?> values) {
            if (revision < 0) throw new IllegalArgumentException("negative revision");
            config = new Config(revision, new CommonEarlyConfig(values)); return this;
        }
    }

    private final String projectId, processName;
    private final CommonProcessLog log;
    private final YServiceDirectory services=new YServiceDirectory();
    private final File directory;
    private final List<Entry> order;
    private final Set<String> startupDisabled;
    private final Set<String> manualDisabled=new HashSet<>();
    private final Set<String> uncertainStops=new HashSet<>();
    private final Map<String, AutoCloseable> ownership = new LinkedHashMap<>();
    private final Map<String, ModuleStatus> statuses = new LinkedHashMap<>();
    private volatile Config config;
    private volatile State state = State.STARTING;
    private boolean dispatching;

    private YCommon(File directory, String process, int pid, Options options) {
        projectId = options.projectId;
        processName = Objects.requireNonNull(process);
        config = options.config;
        startupDisabled = Api29.copySet(options.disabled);
        order = sorted(options.modules); // validate before allocating a writer
        this.directory = Objects.requireNonNull(directory);
        log = new CommonProcessLog(directory, process, pid, 8);
    }

    public static YCommon init(File privateLogDirectory, String processName, int pid, Options options) {
        var runtime = new YCommon(privateLogDirectory, processName, pid, Objects.requireNonNull(options));
        try { runtime.start(); return runtime; }
        catch (RuntimeException | Error e) { runtime.close(); throw e; }
    }

    private static List<Entry> sorted(List<Module> modules) {
        Map<String, Entry> remaining = new LinkedHashMap<>();
        for (Module module : modules) {
            String key = id(module.id());
            Set<String> deps = Api29.copySet(Objects.requireNonNull(module.dependencies()));
            for (String dep : deps) id(dep);
            if (remaining.put(key, new Entry(key, module, deps)) != null) throw new IllegalArgumentException("duplicate module: " + key);
        }
        var result = new ArrayList<Entry>();
        Set<String> resolved = new HashSet<>();
        while (!remaining.isEmpty()) {
            int before = remaining.size();
            for (var it = remaining.values().iterator(); it.hasNext();) {
                Entry entry = it.next();
                if (resolved.containsAll(entry.dependencies())) {
                    result.add(entry); resolved.add(entry.id()); it.remove();
                }
            }
            if (before == remaining.size()) throw new IllegalArgumentException("missing or cyclic dependencies: " + remaining.keySet());
        }
        return Api29.copyList(result);
    }

    private synchronized void start() {
        dispatching = true;
        try {
            for (Entry entry : order) {
                if (startupDisabled.contains(entry.id())) { status(entry, ModuleState.BLOCKED, "safe_mode"); continue; }
                if (!ownership.keySet().containsAll(entry.dependencies())) {
                    status(entry, ModuleState.BLOCKED, "dependency"); continue;
                }
                try {
                    ownership.put(entry.id(), Objects.requireNonNull(entry.module().start(this)));
                    status(entry, ModuleState.ACTIVE, "");
                } catch (Exception | LinkageError failure) {
                    if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                    services.releaseOwner(entry.id());
                    status(entry, ModuleState.FAILED, failure.getClass().getName());
                    log.record(6, "sdk.module.start_failed " + entry.id(), failure);
                }
            }
            state = State.RUNNING;
            log.record(4, "sdk.started " + projectId, null);
        } finally { dispatching = false; }
    }

    private void status(Entry entry, ModuleState status, String error) {
        statuses.put(entry.id(), new ModuleStatus(status, error));
        log.record(4, "sdk.module." + status.name() + " " + entry.id(), null);
    }

    public Config config() { return config; }
    public YServiceDirectory services(){return services;}
    public State state() { return state; }
    public void log(int level, String safeMessage, Throwable error) { log.record(level, safeMessage, error); }
    /** Worker-thread operation; reports whether accepted records before the barrier reached the writer. */
    public boolean flushLogs(long timeoutMillis) { return log.flush(timeoutMillis); }
    /** Worker-only wait after close; does not block Android lifecycle callbacks automatically. */
    public boolean awaitLogClosed(long timeoutMillis) { return log.awaitClosed(timeoutMillis); }

    /** An authoritative complete snapshot, not a patch; stale revisions are ignored. */
    public synchronized boolean updateConfig(long revision, Map<String, ?> values) {
        if (state != State.RUNNING || dispatching) throw new IllegalStateException("SDK not available for update");
        if (revision <= config.revision()) return false;
        var next = new Config(revision, new CommonEarlyConfig(values));
        Set<String> changed = Api29.copySet(ConfigDelta.changed(config.values().snapshot(), next.values().snapshot()));
        config = next;
        dispatching = true;
        try {
            for (Entry entry : order) {
                if (!ownership.containsKey(entry.id()) || changed.isEmpty()) continue;
                try { entry.module().configChanged(next, changed); }
                catch (Exception | LinkageError failure) {
                    if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
                    // Detach the failed module and all transitive dependents, in reverse order.
                    Set<String> disabled = new HashSet<>(); disabled.add(entry.id());
                    for (Entry dependent : order)
                        if (!Collections.disjoint(disabled, dependent.dependencies())) disabled.add(dependent.id());
                    for (int i = order.size()-1; i >= 0; i--) {
                        Entry affected = order.get(i);
                        if (disabled.contains(affected.id()) && ownership.containsKey(affected.id())) {
                            release(affected);
                            status(affected, affected == entry ? ModuleState.FAILED : ModuleState.BLOCKED,
                                affected == entry ? failure.getClass().getName() : "dependency");
                        }
                    }
                    log.record(6, "sdk.module.config_failed " + entry.id(), failure);
                }
            }
            return true;
        } finally { dispatching = false; }
    }

    /** Explicitly disable a running module and its dependents; re-enable requires a fresh SDK instance.
     * Worker/owner thread only, using existing resource release and evidence. */
    public synchronized boolean disableModule(String moduleId) {
        id(moduleId);
        if (state != State.RUNNING || dispatching) throw new IllegalStateException("SDK not available");
        if (!ownership.containsKey(moduleId)) return false;
        manualDisabled.add(moduleId);
        Set<String> disabled = new HashSet<>(); disabled.add(moduleId);
        for (Entry dependent : order)
            if (!Collections.disjoint(disabled, dependent.dependencies())) disabled.add(dependent.id());
        dispatching = true;
        try {
            for (int i=order.size()-1;i>=0;i--) {
                Entry entry=order.get(i);
                if(disabled.contains(entry.id()) && ownership.containsKey(entry.id())) {
                    release(entry); status(entry,ModuleState.BLOCKED,entry.id().equals(moduleId)?"safe_mode":"dependency");
                }
            }
            return true;
        } finally { dispatching=false; }
    }

    /** Explicit owner-worker operation. Stop dependents first, then restart in dependency order.
     * Never repeats an uncertain teardown or re-enables a startup safe-mode block. Old Module
     * implementations are not assumed reloadable. No process exit or native recovery is promised. */
    public synchronized RestartResult restartModule(String moduleId,boolean confirmed){
        id(moduleId);
        if(state!=State.RUNNING||dispatching)throw new IllegalStateException("SDK not available");
        if(!confirmed)return RestartResult.BLOCKED;
        Set<String> affected=new HashSet<>();
        for(Entry e:order)if(e.id().equals(moduleId)||!Collections.disjoint(affected,e.dependencies()))affected.add(e.id());
        if(!affected.contains(moduleId))return RestartResult.NOT_FOUND;
        // Exclude explicitly disabled branches unless restarting that actual module.
        Set<String> blocked=new HashSet<>(startupDisabled);blocked.addAll(manualDisabled);blocked.remove(moduleId);
        blocked.addAll(startupDisabled);
        for(Entry e:order)if(!Collections.disjoint(blocked,e.dependencies()))blocked.add(e.id());
        if(blocked.contains(moduleId))return RestartResult.BLOCKED;
        for(String affectedId:affected)if(uncertainStops.contains(affectedId))return RestartResult.RELEASE_UNCERTAIN;
        affected.removeAll(blocked);
        for(Entry e:order)if(affected.contains(e.id())){
            if(uncertainStops.contains(e.id()))return RestartResult.RELEASE_UNCERTAIN;
            if(!(e.module() instanceof ReloadableModule))return RestartResult.UNSUPPORTED;
            for(String dep:e.dependencies())if(!affected.contains(dep)&&!ownership.containsKey(dep))return RestartResult.BLOCKED;
        }
        dispatching=true;
        try{
            boolean released=true;
            for(int i=order.size()-1;i>=0;i--){
                Entry e=order.get(i);
                if(affected.contains(e.id())&&ownership.containsKey(e.id())){
                    release(e);status(e,ModuleState.BLOCKED,"restart_pending");
                    if(uncertainStops.contains(e.id()))released=false;
                }
            }
            if(!released)return RestartResult.RELEASE_UNCERTAIN;
            manualDisabled.remove(moduleId);
            boolean success=true;
            for(Entry e:order)if(affected.contains(e.id())){
                if(!ownership.keySet().containsAll(e.dependencies())){
                    status(e,ModuleState.BLOCKED,"dependency");success=false;continue;
                }
                try{
                    ownership.put(e.id(),Objects.requireNonNull(e.module().start(this)));
                    status(e,ModuleState.ACTIVE,"");
                }catch(Exception|LinkageError failure){
                    if(failure instanceof InterruptedException)Thread.currentThread().interrupt();
                    services.releaseOwner(e.id());status(e,ModuleState.FAILED,failure.getClass().getName());
                    log.record(6,"sdk.module.restart_failed "+e.id(),failure);success=false;
                }
            }
            return success?RestartResult.RESTARTED:RestartResult.START_FAILED;
        }finally{dispatching=false;}
    }
    public synchronized Set<String> uncertainModuleStops(){return Api29.copySet(uncertainStops);}

    public synchronized Diagnostics diagnostics() {
        return new Diagnostics(projectId, processName, state, config.revision(), Api29.copyMap(statuses),
            log.state(), log.queueRejectedCount(), log.writeUnconfirmedCount());
    }

    /** Worker-only, bounded and redacted log tails. Never exports config values or account data automatically. */
    public Map<String, String> collectLogTails() {
        return Api29.copyMap(CommonProcessLog.collect(directory, "process"));
    }

    private void release(Entry entry) {
        services.releaseOwner(entry.id());
        AutoCloseable resource = ownership.remove(entry.id());
        if (resource == null) return;
        try { resource.close(); }
        catch (Exception | LinkageError error) {
            if (error instanceof InterruptedException) Thread.currentThread().interrupt();
            uncertainStops.add(entry.id());
            log.record(6, "sdk.module.close_failed " + entry.id(), error);
        }
    }

    @Override public synchronized void close() {
        if (state == State.CLOSED || state == State.CLOSING) return;
        if (dispatching) throw new IllegalStateException("reentrant SDK shutdown");
        state = State.CLOSING;
        try {
            for (int i = order.size()-1; i >= 0; i--) {
                Entry entry = order.get(i);
                if (ownership.containsKey(entry.id())) {
                    release(entry); status(entry, ModuleState.CLOSED, "");
                }
            }
        } finally {
            services.close();
            log.record(4, "sdk.closed", null);
            log.close(); state = State.CLOSED;
        }
    }
}
