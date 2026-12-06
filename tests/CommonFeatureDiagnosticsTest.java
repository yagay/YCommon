package com.yagay.hook;
import java.util.*;
public final class CommonFeatureDiagnosticsTest {
    static final class Port implements CommonFeatureDiagnostics.EvidencePort {
        public void record(String r,String f,CommonFeatureDiagnostics.Stage s,String d,long n){}
        public void append(String message){} public String evidence(){return "";} public String journal(){return "";} public long dropped(){return 0;} public void clear(){}
    }
    public static void main(String[] args){
        var d=new CommonFeatureDiagnostics("test","enabled",List.of("enabled","feature"),Set.of("enabled"),id->List.of("feature"),id->null,new Port());
        d.declared("route","method");d.registered("route","method",false);
        if(!d.report(k->true,"e","","").contains("feature\tREGISTERED_NOT_TRIGGERED"))throw new AssertionError();
        d.begin("route");d.finish("route",1000,true,true);
        if(!d.report(k->true,"e","","").contains("feature\tMODULE_CHANGE_RECORDED"))throw new AssertionError();
        d.clear();if(!d.report(k->true,"e","","").contains("feature\tREGISTERED_NOT_TRIGGERED"))throw new AssertionError();
        System.out.println("CommonFeatureDiagnosticsTest passed");
    }
}
