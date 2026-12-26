package com.yagay.common.sdk;

import java.util.*;
import java.util.function.Function;

/** Process-local typed service lookup. Any consumer may call a published contract directly;
 * no project/package allowlist. Services remain owned by the publisher and are not IPC endpoints. */
public final class YServiceDirectory implements AutoCloseable {
    private record Entry(String owner,Object service){}
    private final Map<Class<?>,Entry> services=new HashMap<>();
    private boolean closed;
    public synchronized <T> AutoCloseable publish(String owner,Class<T> contract,T implementation){
        Objects.requireNonNull(owner);Objects.requireNonNull(contract);Objects.requireNonNull(implementation);
        if(closed)throw new IllegalStateException("service directory closed");
        if(!contract.isInterface()||!contract.isInstance(implementation))throw new IllegalArgumentException("service contract");
        if(services.containsKey(contract))throw new IllegalStateException("service already registered: "+contract.getName());
        Entry entry=new Entry(owner,implementation);services.put(contract,entry);
        return ()->{synchronized(this){if(services.get(contract)==entry)services.remove(contract);}};
    }
    /** Lookup by public interface, not by scanning or choosing an app/module list. */
    public synchronized <T> Optional<T> find(Class<T> contract){
        Objects.requireNonNull(contract);Entry entry=services.get(contract);
        return entry==null?Optional.empty():Optional.of(contract.cast(entry.service()));
    }
    public <T> T require(Class<T> contract){return find(contract).orElseThrow(()->new IllegalStateException("service unavailable: "+contract.getName()));}
    /** In-flight calls may finish after unpublication; do not retain a service across owner shutdown. */
    public <T,R> R invoke(Class<T> contract,Function<? super T,? extends R> call){return Objects.requireNonNull(call).apply(require(contract));}
    synchronized void releaseOwner(String owner){services.entrySet().removeIf(e->e.getValue().owner().equals(owner));}
    public synchronized int size(){return services.size();}
    @Override public synchronized void close(){closed=true;services.clear();}
}
