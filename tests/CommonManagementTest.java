package com.yagay.hook;
import java.util.*;
public final class CommonManagementTest {
    public static void main(String[] args){
        var sync=new CommonSyncQueue();sync.request(false);var a=sync.begin();sync.request(true);sync.request(false);
        if(a.provider()||sync.begin()!=null||!sync.complete(a))throw new AssertionError("sync ownership");
        var b=sync.begin();if(!b.provider()||sync.complete(a)||!sync.complete(b)||sync.pending())throw new AssertionError("provider coalescing");
        var inv=new CommonMenuInventory(4);
        inv.title("b","B",true);var first=List.of(new CommonMenuInventory.Entry("a","A",true,false),new CommonMenuInventory.Entry("b","",false,false));
        if(!inv.observe(first,Set.of())||!inv.entries().get(1).title().equals("B"))throw new AssertionError("early title");
        inv.observe(List.of(first.get(0)),Set.of("b"));if(!inv.entries().get(1).historical())throw new AssertionError("hidden history");
        var restored=new CommonMenuInventory(4);restored.restore(inv.entries(),Set.of("b"));if(!restored.entries().get(1).historical())throw new AssertionError("restore history");
        Object x=new Object(),y=new Object();var reveal=new ScopedReveal<Object>();
        if(!reveal.toggle(x,o->true)||reveal.revealed(y,o->true)||reveal.revealed(x,o->false))throw new AssertionError("scope");
        long rev=reveal.revision();reveal.clearOwner(y);if(reveal.revision()!=rev)throw new AssertionError("wrong owner");
        reveal.clearOwner(x);if(reveal.revealed(x,o->true)||reveal.revision()==rev)throw new AssertionError("clear");
        var pending=CommonMenuInventory.mergeLabels(List.of("一","二"),List.of("二","三","四"),3);
        if(!pending.equals(Set.of("一","二","三"))||!CommonMenuInventory.acknowledgeLabels(pending,Set.of("二")).equals(Set.of("一","三")))throw new AssertionError("label outbox");
        System.out.println("CommonManagementTest passed");
    }
}
