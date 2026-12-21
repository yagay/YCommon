package com.yagay.hook;
import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/** Bounded, identity-based list filtering and sorting. No ad, media or host semantics. */
public final class CommonSelectionPlan {
    private CommonSelectionPlan(){}
    public static <T,K> List<T> apply(List<T> original,Function<T,K> identity,Predicate<T> protectedItem,Set<K> hidden,List<K> preferred,boolean allowEmpty){
        Objects.requireNonNull(original);Objects.requireNonNull(identity);Objects.requireNonNull(protectedItem);
        ArrayList<T> result=new ArrayList<>();ArrayList<Integer> slots=new ArrayList<>();ArrayList<T> movable=new ArrayList<>();
        Map<K,Integer> rank=new HashMap<>();for(int i=0;i<preferred.size();i++)rank.putIfAbsent(preferred.get(i),i);
        for(T item:original){K key=identity.apply(item);boolean keep=key==null||protectedItem.test(item);
            if(!keep&&hidden.contains(key))continue;
            if(!keep){slots.add(result.size());movable.add(item);}result.add(item);
        }
        if(result.isEmpty()&&!original.isEmpty()&&!allowEmpty)return original;
        movable.sort(Comparator.comparingInt(item->rank.getOrDefault(identity.apply(item),Integer.MAX_VALUE)));
        for(int i=0;i<slots.size();i++)result.set(slots.get(i),movable.get(i));
        return result.equals(original)?original:Collections.unmodifiableList(result);
    }
}
