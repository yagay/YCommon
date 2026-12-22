package com.yagay.common.sdk.plugin;

import java.util.*;

/** Pure host-side compatibility planner. Declarations are not authorization; no APK is loaded or started. */
public final class YPluginPlan {
    private YPluginPlan(){}
    public enum Issue { DUPLICATE, MISSING, UNSUPPORTED, SIGNER, SDK, DEPENDENCY, CONFLICT, CYCLE }
    public record Entry(String id,boolean installed,boolean compatible,boolean sameSigner,int minSdk,int maxSdk,
                        Set<String> requires,Set<String> conflicts) {
        public Entry {
            if(!YPluginProtocol.validId(id)||minSdk<1||maxSdk<minSdk||maxSdk>1000)throw new IllegalArgumentException("plugin requirement");
            requires=ids(requires);conflicts=ids(conflicts);
        }
    }
    public record Result(List<String> order,Map<String,Set<Issue>> blocked) {
        public Result {
            order=Collections.unmodifiableList(new ArrayList<>(order));
            Map<String,Set<Issue>> copy=new TreeMap<>();
            blocked.forEach((k,v)->copy.put(k,v.isEmpty()?Collections.emptySet():Collections.unmodifiableSet(EnumSet.copyOf(v))));
            blocked=Collections.unmodifiableMap(copy);
        }
    }
    private static Set<String> ids(Set<String> ids){
        if(ids.size()>64||ids.stream().anyMatch(id->!YPluginProtocol.validId(id)))throw new IllegalArgumentException("plugin IDs");
        return Collections.unmodifiableSet(new TreeSet<>(ids));
    }
    private static void issue(Map<String,Set<Issue>> issues,String id,Issue issue){issues.computeIfAbsent(id,k->EnumSet.noneOf(Issue.class)).add(issue);}
    public static Result resolve(Collection<Entry> catalog,Set<String> enabled,int androidApi){
        if(catalog.size()>512||enabled.size()>512||androidApi<1)throw new IllegalArgumentException("catalog bounds");
        Map<String,Entry> entries=new TreeMap<>();Map<String,Set<Issue>> issues=new TreeMap<>();
        for(Entry e:catalog)if(entries.putIfAbsent(e.id(),e)!=null)issue(issues,e.id(),Issue.DUPLICATE);
        Set<String> selected=new TreeSet<>(enabled);
        for(String id:selected){
            if(!YPluginProtocol.validId(id))throw new IllegalArgumentException("id");
            Entry e=entries.get(id);
            if(e==null||!e.installed()){issue(issues,id,Issue.MISSING);continue;}
            if(!e.compatible())issue(issues,id,Issue.UNSUPPORTED);
            if(!e.sameSigner())issue(issues,id,Issue.SIGNER);
            if(androidApi<e.minSdk()||androidApi>e.maxSdk())issue(issues,id,Issue.SDK);
            for(String r:e.requires())if(!selected.contains(r)||!entries.containsKey(r))issue(issues,id,Issue.DEPENDENCY);
            for(String c:e.conflicts())if(selected.contains(c)){issue(issues,id,Issue.CONFLICT);issue(issues,c,Issue.CONFLICT);}
        }
        propagate(entries,selected,issues);
        List<String> order=new ArrayList<>();Set<String> remaining=new TreeSet<>(selected);remaining.removeAll(issues.keySet());
        boolean changed;
        do{changed=false;for(var it=remaining.iterator();it.hasNext();){String id=it.next();if(order.containsAll(entries.get(id).requires())){order.add(id);it.remove();changed=true;}}}while(changed);
        // Distinguish actual cycles from dependents of a cycle.
        for(String id:remaining)if(reaches(id,id,entries,remaining,new HashSet<>()))issue(issues,id,Issue.CYCLE);
        propagate(entries,selected,issues);
        return new Result(order,issues);
    }
    private static boolean reaches(String current,String target,Map<String,Entry> entries,Set<String> remaining,Set<String> seen){
        if(!seen.add(current))return false;
        for(String next:entries.get(current).requires())if(remaining.contains(next)&&(next.equals(target)||reaches(next,target,entries,remaining,seen)))return true;
        return false;
    }
    private static void propagate(Map<String,Entry> entries,Set<String> selected,Map<String,Set<Issue>> issues){
        boolean changed;
        do{changed=false;for(String id:selected){
            Entry e=entries.get(id);if(e==null||issues.containsKey(id))continue;
            if(e.requires().stream().anyMatch(issues::containsKey)){issue(issues,id,Issue.DEPENDENCY);changed=true;}
        }}while(changed);
    }
}
