package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.*;

/** Bounded ordered menu inventory. Identity and labels must come from verified menu models;
 * selection, discovery and storage transport remain separate. */
public final class CommonMenuInventory {
    public record Entry(String id,String title,boolean protectedEntry,boolean historical){}
    private final int limit;
    private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
    private final LinkedHashMap<String,String> pendingTitles=new LinkedHashMap<>();
    public CommonMenuInventory(int limit){if(limit<1||limit>1000)throw new IllegalArgumentException("limit");this.limit=limit;}
    public static boolean validId(String id){return id!=null&&id.matches("[A-Za-z0-9_.:-]{1,120}");}
    private static String label(String raw){
        if(raw==null)return "";
        String safe=raw.replaceAll("[\\p{Cntrl}\\u202A-\\u202E\\u2066-\\u2069]"," ").trim();
        return safe.substring(0,Math.min(safe.length(),100));
    }
    public synchronized boolean observe(List<Entry> incoming,Set<String> hidden){
        if(incoming.isEmpty()||incoming.size()>limit||incoming.stream().anyMatch(e->e==null||!validId(e.id())))return false;
        var next=new LinkedHashMap<String,Entry>();
        for(Entry e:incoming){
            Entry old=entries.get(e.id());String title=label(e.title());
            if(Api29.blank(title))title=pendingTitles.getOrDefault(e.id(),"");
            if(Api29.blank(title)&&old!=null)title=old.title();
            next.putIfAbsent(e.id(),new Entry(e.id(),title,e.protectedEntry(),false));
        }
        for(Entry e:entries.values())if(next.size()<limit&&hidden.contains(e.id())&&!next.containsKey(e.id()))
            next.put(e.id(),new Entry(e.id(),e.title(),e.protectedEntry(),true));
        if(new ArrayList<>(entries.values()).equals(new ArrayList<>(next.values())))return false;
        entries.clear();entries.putAll(next);return true;
    }
    public synchronized boolean title(String id,String name,boolean retainEarly){
        if(!validId(id))return false;String title=label(name);if(Api29.blank(title))return false;
        Entry e=entries.get(id);
        if(e==null){if(retainEarly&&(pendingTitles.size()<limit||pendingTitles.containsKey(id)))pendingTitles.put(id,title);return false;}
        if(title.equals(e.title()))return false;
        entries.put(id,new Entry(id,title,e.protectedEntry(),e.historical()));return true;
    }
    public synchronized boolean restore(List<Entry> previous,Set<String> hidden){
        boolean empty=entries.isEmpty(),changed=false;
        for(Entry e:previous){
            if(e==null||!validId(e.id()))continue;Entry old=entries.get(e.id());String title=label(e.title());
            if(old!=null){if(Api29.blank(old.title())&&!Api29.blank(title)){entries.put(e.id(),new Entry(e.id(),title,old.protectedEntry(),old.historical()));changed=true;}}
            else if(entries.size()<limit&&(empty||hidden.contains(e.id()))){entries.put(e.id(),new Entry(e.id(),title,e.protectedEntry(),true));changed=true;}
        }
        return changed;
    }
    public synchronized List<Entry> entries(){return Api29.copyList(entries.values());}

    /** Label-only pending discovery outbox for consumers whose verified menu identity is a label. */
    public static Set<String> mergeLabels(Collection<String> existing,Collection<String> incoming,int limit){
        if(limit<1||limit>1000)throw new IllegalArgumentException("limit");
        LinkedHashSet<String> result=new LinkedHashSet<>();
        for(Collection<String> batch:Api29.list(existing,incoming)){
            for(String label:batch){
                if(result.size()>=limit)break;
                if(label!=null&&!Api29.blank(label))result.add(label);
            }
        }
        return Collections.unmodifiableSet(result);
    }
    public static Set<String> acknowledgeLabels(Collection<String> current,Collection<String> confirmed){
        LinkedHashSet<String> result=new LinkedHashSet<>(current);result.removeAll(confirmed);return Collections.unmodifiableSet(result);
    }
}
