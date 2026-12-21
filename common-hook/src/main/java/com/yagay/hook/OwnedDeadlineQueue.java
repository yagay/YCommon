package com.yagay.hook;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
/** Owner-identity scoped main-thread scheduling; same task may belong to multiple owners. */
public final class OwnedDeadlineQueue<O> {
    public static final class Key<O> {
        private final O owner;private final Runnable task;
        Key(O owner,Runnable task){this.owner=owner;this.task=task;}
        @Override public boolean equals(Object other){return other instanceof Key<?> k&&owner==k.owner&&task==k.task;}
        @Override public int hashCode(){return 31*System.identityHashCode(owner)+System.identityHashCode(task);}
    }
    public record Work<O>(O owner,Runnable task){}
    private final DeadlineQueue<Key<O>,Work<O>> queue=new DeadlineQueue<>();
    public void schedule(O owner,Runnable task,long at){
        Objects.requireNonNull(owner);Objects.requireNonNull(task);
        queue.put(new Key<>(owner,task),at,new Work<>(owner,task),DeadlineQueue.Policy.LATEST);
    }
    public AutoCloseable ownerScope(O owner){Objects.requireNonNull(owner);return ()->cancelOwner(owner);}
    public void cancel(Runnable task){queue.cancelIf(w->w.task()==task);}
    public void cancelOwner(O owner){queue.cancelIf(w->w.owner()==owner);}
    public void clear(){queue.clear();}
    public Long nextAt(){return queue.nextAt();}
    public List<DeadlineQueue.Entry<Key<O>,Work<O>>> ready(long now){return queue.ready(now);}
    public boolean claim(DeadlineQueue.Entry<Key<O>,Work<O>> ticket){return queue.claim(ticket);}
}
