package com.yagay.common.sdk.plugin;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import com.yagay.common.sdk.plugin.YCapabilityProtocol.Token;

/**
 * Pure planner for already-authenticated, approved leases. It never authenticates a caller,
 * registers a Hook or executes a Root operation. Resource keys come from the host, not the APK.
 */
public final class YCapabilityRoutePlan {
    public enum Access { OBSERVE, MUTATE }
    public record Adapter(String resource, Access access) {
        public Adapter {
            if (resource == null || resource.isEmpty() || resource.length() > 256) {
                throw new IllegalArgumentException("Invalid host resource key");
            }
            Objects.requireNonNull(access);
        }
    }
    public record Lease(String installation, Token capability) {
        public Lease {
            if (installation == null || installation.isEmpty() || installation.length() > 256)
                throw new IllegalArgumentException("Invalid installation identity");
            Objects.requireNonNull(capability);
        }
    }
    public record Route(List<Lease> observers, Lease writer, List<Lease> blockedWriters) {
        public Route {
            observers = immutable(observers);
            blockedWriters = immutable(blockedWriters);
        }
    }
    public record Plan(Map<String, Route> routes, List<Lease> unsupported) {
        public Plan {
            routes = Collections.unmodifiableMap(new LinkedHashMap<>(routes));
            unsupported = immutable(unsupported);
        }
    }

    private YCapabilityRoutePlan() {}

    public static Plan compile(Map<Token, Adapter> hostAdapters, Collection<Lease> approved) {
        var distinct = new ArrayList<>(new LinkedHashSet<>(approved));
        distinct.sort(Comparator.comparing(Lease::installation).thenComparing(lease -> lease.capability().wire()));
        var grouped = new LinkedHashMap<String, MutableRoute>();
        var unsupported = new ArrayList<Lease>();
        for (Lease lease:distinct) {
            Adapter adapter=hostAdapters.get(lease.capability());
            if(adapter==null) { unsupported.add(lease); continue; }
            var route=grouped.computeIfAbsent(adapter.resource(),ignored->new MutableRoute());
            if(adapter.access()==Access.OBSERVE)route.observers.add(lease);
            else route.writers.add(lease);
        }
        var output=new LinkedHashMap<String,Route>();
        grouped.forEach((key,route)->output.put(key,new Route(route.observers,
                route.writers.size()==1 ? route.writers.get(0) : null,
                route.writers.size()>1 ? route.writers : Collections.emptyList())));
        return new Plan(output,unsupported);
    }

    private static List<Lease> immutable(List<Lease> records) {
        return Collections.unmodifiableList(new ArrayList<>(records));
    }
    private static final class MutableRoute {
        final List<Lease> observers=new ArrayList<>();
        final List<Lease> writers=new ArrayList<>();
    }
}
