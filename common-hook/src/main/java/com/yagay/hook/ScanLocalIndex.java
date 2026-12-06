package com.yagay.hook;
import java.util.*;
import java.util.function.*;

/** Scan-scoped cache. Callers own node semantics and invalidate after mutation; never retain globally. */
public final class ScanLocalIndex<T,L> {
    private final Function<T,List<T>> children;
    private final Function<T,L> labelReader;
    private final int limit;
    private final IdentityHashMap<T,List<T>> edges=new IdentityHashMap<>(),trees=new IdentityHashMap<>();
    private final IdentityHashMap<T,L> labels=new IdentityHashMap<>();
    private final IdentityHashMap<T,Map<String,Object>> memo=new IdentityHashMap<>();
    public ScanLocalIndex(Function<T,List<T>> children,Function<T,L> labelReader,int limit){
        if(limit<1||limit>100000)throw new IllegalArgumentException("invalid scan limit");this.children=children;this.labelReader=labelReader;this.limit=limit;
    }
    public List<T> direct(T root){
        List<T> live=children.apply(root),old=edges.get(root);
        if(old!=null&&old.size()==live.size()){boolean same=true;for(int i=0;i<old.size();i++)if(old.get(i)!=live.get(i)){same=false;break;}if(same)return old;}
        List<T> copy=Collections.unmodifiableList(new ArrayList<>(live));if(edges.size()<limit||edges.containsKey(root))edges.put(root,copy);return copy;
    }
    public L labels(T node){if(labels.containsKey(node))return labels.get(node);L v=labelReader.apply(node);if(labels.size()<limit)labels.put(node,v);return v;}
    public List<T> walk(T root,int max,Predicate<T> accept){return BoundedTree.breadthFirst(root,Math.min(max,limit),this::direct,accept);}
    public List<T> children(T root){List<T> old=trees.get(root);if(old!=null)return old;List<T> next=Collections.unmodifiableList(walk(root,limit,x->true));if(trees.size()<64)trees.put(root,next);return next;}
    public void nextPhase(){trees.clear();memo.clear();labels.clear();}
    public void labelsChanged(T node){labels.remove(node);memo.clear();}
    public void structureChanged(T parent){if(parent!=null)edges.remove(parent);nextPhase();}
    @SuppressWarnings("unchecked") public <V> V memo(T root,String key,Supplier<V> build){
        Map<String,Object> values=memo.get(root);if(values!=null&&values.containsKey(key))return (V)values.get(key);
        V result=build.get();if(memo.size()<128||values!=null){if(values==null){values=new HashMap<>();memo.put(root,values);}if(values.size()<128)values.put(key,result);}return result;
    }
}
