package com.yagay.hook;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/** Scan-local tree traversal; no native objects retained after the call.
 * Rejected nodes prune their entire subtree. The limit counts examined nodes. */
public final class BoundedTree {
    private BoundedTree() {}
    public static <T> List<T> breadthFirst(T root,int limit,Function<T,? extends Iterable<T>> children,Predicate<T> accept) {
        List<T> out=new ArrayList<>();
        if(root==null||limit<=0)return out;
        Set<T> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<T> queue=new ArrayDeque<>();
        queue.add(root);seen.add(root);
        int visited=0;
        while(!queue.isEmpty()&&visited<limit){
            T node=queue.removeFirst();visited++;
            if(!accept.test(node))continue;
            out.add(node);
            for(T child:children.apply(node)){
                if(visited+queue.size()>=limit)break;
                if(child!=null&&seen.add(child))queue.addLast(child);
            }
        }
        return out;
    }
    private record Frame<T>(Iterator<T> nodes,int depth) {}
    public static <T> List<T> depthFirst(T root,int limit,int maxDepth,Function<T,? extends Iterable<T>> children,Predicate<T> accept){
        List<T> out=new ArrayList<>();
        if(root==null||limit<=0||maxDepth<0)return out;
        Set<T> seen=Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<Frame<T>> stack=new ArrayDeque<>();
        stack.push(new Frame<>(Collections.singleton(root).iterator(),0));
        int visited=0;
        while(!stack.isEmpty()&&visited<limit){
            Frame<T> frame=stack.peek();
            if(!frame.nodes().hasNext()){stack.pop();continue;}
            T node=frame.nodes().next();visited++;
            if(node==null||!seen.add(node)||!accept.test(node))continue;
            out.add(node);
            if(frame.depth()<maxDepth)stack.push(new Frame<>(children.apply(node).iterator(),frame.depth()+1));
        }
        return out;
    }
    public static <T> T ancestor(T start,int limit,Function<T,T> parent,Predicate<T> match){
        T node=start;
        for(int i=0;node!=null&&i<limit;i++){
            if(match.test(node))return node;
            node=parent.apply(node);
        }
        return null;
    }
}
