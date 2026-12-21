package com.yagay.hook;
import java.util.*;
public final class FirstFrameGuardTest {
    public static void main(String[] args){
        var b=new CommonFirstFrameBudget();
        assert b.allowDraw(false);
        assert !b.allowDraw(true);
        assert b.allowDraw(true);
        assert !b.allowDraw(true);
        assert b.allowDraw(false);
        b.reset();assert !b.allowDraw(true);
        var values=new HashMap<String,Object>();values.put("active",true);values.put("text","old");values.put("bad",1);
        var config=new CommonEarlyConfig(values);values.put("active",false);values.put("text","new");
        assert config.flag("active",false);
        assert config.text("text","").equals("old");
        assert config.flag("bad",true);
        assert !config.flag("missing",false);
    }
}
