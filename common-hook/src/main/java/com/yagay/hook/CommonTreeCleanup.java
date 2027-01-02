package com.yagay.hook;

import java.util.*;

/** Transactional model-tree planning. Never hides real Views or edits the original
 * model. The adapter must construct new, type-correct parents without side effects.
 * Unknown/protected branches, non-disposable containers and root identity are guarded. */
public final class CommonTreeCleanup {
    private CommonTreeCleanup(){}
    public enum Status { UNCHANGED, CHANGED, EMPTY_GUARD, OVER_LIMIT, INVALID_TREE, ADAPTER_REJECTED }
    public interface Adapter<T> {
        List<T> children(T node);
        /** Return true for unknown identity as well as explicitly protected nodes. */
        boolean protectedNode(T node);
        boolean removable(T node);
        /** Only a verified layout/container that has no independent behavior. */
        boolean disposableContainer(T node);
        T replaceChildren(T original,List<T> children);
    }
    public record Result<T>(T root,Status status,int removed){}
    private static final class Rejected extends RuntimeException {
        final Status status;Rejected(Status status){this.status=status;}
    }
    private record Branch<T>(T original,List<Branch<T>> children,boolean protect,boolean protectedBelow,int size){}
    private record Edit<T>(T value,int removed){}
    public static <T> Result<T> plan(T root,Adapter<T> adapter,int maxNodes,int maxDepth){
        Objects.requireNonNull(root);Objects.requireNonNull(adapter);
        if(maxNodes<1||maxNodes>10000||maxDepth<0||maxDepth>64)throw new IllegalArgumentException("tree bounds");
        try{
            Set<T> seen=Collections.newSetFromMap(new IdentityHashMap<>());
            Branch<T> tree=inspect(root,adapter,seen,maxNodes,maxDepth,0);
            Edit<T> edited=edit(tree,adapter,true);
            return new Result<>(edited.value(),edited.removed()==0?Status.UNCHANGED:Status.CHANGED,edited.removed());
        }catch(Rejected reject){return new Result<>(root,reject.status,0);}
        catch(RuntimeException|LinkageError reject){return new Result<>(root,Status.ADAPTER_REJECTED,0);}
    }
    private static <T> Branch<T> inspect(T node,Adapter<T> adapter,Set<T> seen,int limit,int maxDepth,int depth){
        if(node==null||seen.contains(node))throw new Rejected(Status.INVALID_TREE);
        if(depth>maxDepth||seen.size()>=limit)throw new Rejected(Status.OVER_LIMIT);
        seen.add(node);
        List<T> children=Objects.requireNonNull(adapter.children(node));
        if(children.size()>limit-seen.size())throw new Rejected(Status.OVER_LIMIT);
        boolean protect=adapter.protectedNode(node),protectedBelow=protect;
        List<Branch<T>> sub=new ArrayList<>();int size=1;
        for(T child:children){
            Branch<T> branch=inspect(child,adapter,seen,limit,maxDepth,depth+1);
            sub.add(branch);size+=branch.size();protectedBelow|=branch.protectedBelow();
        }
        return new Branch<>(node,sub,protect,protectedBelow,size);
    }
    private static <T> Edit<T> edit(Branch<T> branch,Adapter<T> adapter,boolean root){
        if(branch.protect())return new Edit<>(branch.original(),0);
        if(!root&&!branch.protectedBelow()&&adapter.removable(branch.original()))
            return new Edit<>(null,branch.size());
        List<T> kids=new ArrayList<>();
        int removed=0;
        for(Branch<T> child:branch.children()){
            Edit<T> edit=edit(child,adapter,false);removed+=edit.removed();
            if(edit.value()!=null)kids.add(edit.value());
        }
        if(removed==0)return new Edit<>(branch.original(),0);
        if(kids.isEmpty()){
            if(root)throw new Rejected(Status.EMPTY_GUARD);
            if(adapter.disposableContainer(branch.original()))return new Edit<>(null,removed+1);
        }
        T replacement=adapter.replaceChildren(branch.original(),Collections.unmodifiableList(kids));
        if(replacement==null||replacement==branch.original()||!branch.original().getClass().isInstance(replacement))throw new Rejected(Status.ADAPTER_REJECTED);
        // Confirm the new parent actually publishes the planned children by identity.
        List<T> actual=adapter.children(replacement);
        if(actual==null||actual.size()!=kids.size())throw new Rejected(Status.ADAPTER_REJECTED);
        for(int i=0;i<kids.size();i++)if(actual.get(i)!=kids.get(i))throw new Rejected(Status.ADAPTER_REJECTED);
        return new Edit<>(replacement,removed);
    }
}
