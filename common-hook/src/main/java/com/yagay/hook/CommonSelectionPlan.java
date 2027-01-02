package com.yagay.hook;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/** Identity-based list filtering and sorting. Unknown and protected rows never
 * become deletion candidates. Callers own stable business IDs and publication. */
public final class CommonSelectionPlan {
    private CommonSelectionPlan(){}
    public enum Mode { BLOCK_LIST, ALLOW_ONLY }
    public enum Status { UNCHANGED, CHANGED, EMPTY_GUARD, OVER_LIMIT }
    public record Result<T>(List<T> items, Status status, int removed) {}
    private record Row<T,K>(T item,K identity) {}

    public static <T,K> List<T> apply(List<T> original,Function<T,K> identity,Predicate<T> protectedItem,Set<K> hidden,List<K> preferred,boolean allowEmpty){
        return evaluate(original,identity,protectedItem,Mode.BLOCK_LIST,hidden,preferred,allowEmpty,Integer.MAX_VALUE).items();
    }

    /** Optional bounded whitelist/blacklist policy for native menu/navigation/model adapters.
     * Never treats a missing identity as an unknown but removable business item. */
    public static <T,K> Result<T> applyPolicy(List<T> original,Function<T,K> identity,Predicate<T> protectedItem,
            Mode mode,Set<K> selected,List<K> preferred,boolean allowEmpty,int maxItems){
        if(maxItems<1||maxItems>10000)throw new IllegalArgumentException("selection limit");
        return evaluate(original,identity,protectedItem,mode,selected,preferred,allowEmpty,maxItems);
    }

    private static <T,K> Result<T> evaluate(List<T> original,Function<T,K> identity,Predicate<T> protectedItem,
            Mode mode,Set<K> selected,List<K> preferred,boolean allowEmpty,int maxItems){
        Objects.requireNonNull(original);Objects.requireNonNull(identity);Objects.requireNonNull(protectedItem);
        Objects.requireNonNull(mode);Objects.requireNonNull(selected);Objects.requireNonNull(preferred);
        if(original.size()>maxItems||selected.size()>maxItems||preferred.size()>maxItems)
            return new Result<>(original,Status.OVER_LIMIT,0);
        ArrayList<T> result=new ArrayList<>();
        ArrayList<Integer> slots=new ArrayList<>();
        ArrayList<Row<T,K>> movable=new ArrayList<>();
        Map<K,Integer> rank=new HashMap<>();
        for(int i=0;i<preferred.size();i++)rank.putIfAbsent(preferred.get(i),i);
        for(T item:original){
            K key=identity.apply(item);
            boolean keep=key==null||protectedItem.test(item);
            if(!keep&&(mode==Mode.BLOCK_LIST?selected.contains(key):!selected.contains(key)))continue;
            if(!keep){slots.add(result.size());movable.add(new Row<>(item,key));}
            result.add(item);
        }
        if(result.isEmpty()&&!original.isEmpty()&&!allowEmpty)return new Result<>(original,Status.EMPTY_GUARD,0);
        movable.sort(Comparator.comparingInt(row->rank.getOrDefault(row.identity(),Integer.MAX_VALUE)));
        for(int i=0;i<slots.size();i++)result.set(slots.get(i),movable.get(i).item());
        boolean same=result.size()==original.size();
        if(same){
            for(int i=0;i<result.size();i++)if(result.get(i)!=original.get(i)){same=false;break;}
        }
        return same?new Result<>(original,Status.UNCHANGED,0):
            new Result<>(Collections.unmodifiableList(result),Status.CHANGED,original.size()-result.size());
    }
}
