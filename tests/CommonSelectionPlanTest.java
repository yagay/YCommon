package com.yagay.hook;
import java.util.*;
public final class CommonSelectionPlanTest {
    public static void main(String[] args){
        var before=List.of("home","b","fixed","a","hide");
        var result=CommonSelectionPlan.apply(before,s->s,s->s.equals("home")||s.equals("fixed"),Set.of("hide","home"),List.of("a","b"),false);
        if(!result.equals(List.of("home","a","fixed","b")))throw new AssertionError(result);
        var only=List.of("x");if(CommonSelectionPlan.apply(only,s->s,s->false,Set.of("x"),List.of(),false)!=only)throw new AssertionError("empty guard");
        System.out.println("CommonSelectionPlanTest passed");
    }
}
