package com.yagay.hook;
import java.util.*;
public final class CommonSelectionPlanTest {
    public static void main(String[] args){
        var before=List.of("home","b","fixed","a","hide");
        var result=CommonSelectionPlan.apply(before,s->s,s->s.equals("home")||s.equals("fixed"),Set.of("hide","home"),List.of("a","b"),false);
        if(!result.equals(List.of("home","a","fixed","b")))throw new AssertionError(result);
        var only=List.of("x");if(CommonSelectionPlan.apply(only,s->s,s->false,Set.of("x"),List.of(),false)!=only)throw new AssertionError("empty guard");
        var menu=Arrays.asList("home","new","selected",null,"system");
        var whitelist=CommonSelectionPlan.applyPolicy(menu,s->s,s->"system".equals(s)||"home".equals(s),
            CommonSelectionPlan.Mode.ALLOW_ONLY,Set.of("selected"),List.of(),false,100);
        if(!whitelist.items().equals(Arrays.asList("home","selected",null,"system"))||whitelist.removed()!=1)
            throw new AssertionError("allowlist must preserve unknown and protected rows");
        var capped=CommonSelectionPlan.applyPolicy(menu,s->s,s->false,CommonSelectionPlan.Mode.BLOCK_LIST,Set.of("new"),List.of(),false,2);
        if(capped.status()!=CommonSelectionPlan.Status.OVER_LIMIT||capped.items()!=menu)throw new AssertionError("overflow changed data");
        var calls=new java.util.concurrent.atomic.AtomicInteger();
        CommonSelectionPlan.applyPolicy(menu,s->{calls.incrementAndGet();return s;},s->false,
            CommonSelectionPlan.Mode.BLOCK_LIST,Set.of(),List.of("selected","home"),false,100);
        if(calls.get()!=menu.size())throw new AssertionError("identity looked up repeatedly");
        System.out.println("CommonSelectionPlanTest passed");
    }
}
