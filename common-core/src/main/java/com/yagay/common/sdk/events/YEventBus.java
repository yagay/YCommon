package com.yagay.common.sdk.events;

import java.util.*;
import java.util.function.Consumer;

/** Bounded, owner-scoped structured events. No arbitrary payloads, commands, accounts or content.
 * Local bus; an authenticated platform transport must enforce its own publisher/recipient policy. */
public final class YEventBus implements AutoCloseable {
    public record Event(long sequence,String topic,String source,String code,long observedAt){}
    public record Batch(List<Event> events,long newest,boolean gap){}
    private record Subscriber(String topic,Consumer<Event> receiver){}
    private final int capacity;
    private final ArrayDeque<Event> history=new ArrayDeque<>();
    private final Map<Long,Subscriber> subscribers=new LinkedHashMap<>();
    private long sequence,subscription;
    private boolean closed;
    public YEventBus(int capacity){if(capacity<1||capacity>4096)throw new IllegalArgumentException("capacity");this.capacity=capacity;}
    private static String token(String value){
        if(value==null||!value.matches("[A-Za-z0-9_.-]{1,80}"))throw new IllegalArgumentException("event token");return value;
    }
    public AutoCloseable subscribe(String topic,Consumer<Event> receiver){
        Objects.requireNonNull(receiver);token(topic);long id;
        synchronized(this){if(closed||subscribers.size()>=128)throw new IllegalStateException("subscriptions unavailable");id=++subscription;subscribers.put(id,new Subscriber(topic,receiver));}
        return ()->{synchronized(this){subscribers.remove(id);}};
    }
    /** Caller provides a worker/owner loop when ordered callbacks are required; listeners run outside monitor. */
    public Event publish(String source,String topic,String code){
        token(source);token(topic);token(code);Event e;List<Subscriber> delivery;
        synchronized(this){
            if(closed||sequence==Long.MAX_VALUE)throw new IllegalStateException("bus unavailable");
            e=new Event(++sequence,topic,source,code,System.currentTimeMillis());
            history.addLast(e);while(history.size()>capacity)history.removeFirst();
            delivery=new ArrayList<>(subscribers.values());
        }
        for(Subscriber s:delivery)if(s.topic().equals(topic))try{s.receiver().accept(e);}catch(RuntimeException|LinkageError ignored){}
        return e;
    }
    public synchronized Batch since(long cursor){
        if(cursor<0)throw new IllegalArgumentException("cursor");
        List<Event> events=new ArrayList<>();for(Event e:history)if(e.sequence()>cursor)events.add(e);
        boolean gap=cursor>sequence||(!history.isEmpty()&&cursor<history.getFirst().sequence()-1);
        return new Batch(Collections.unmodifiableList(events),sequence,gap);
    }
    @Override public synchronized void close(){closed=true;subscribers.clear();history.clear();}
}
