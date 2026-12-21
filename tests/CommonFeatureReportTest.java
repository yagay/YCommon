package com.yagay.hook;
import java.util.*;
public final class CommonFeatureReportTest {
public static void main(String[] args){
var rows=CommonFeatureReport.parse("prefix\n[features]\na\tREGISTERED_NOT_TRIGGERED\tregistered=2\terrors=-1\nunknown\tDISABLED\n[routes]\nb\tDISABLED\n",Set.of("a","b"));
if(rows.size()!=1||!rows.get(0).state().equals("REGISTERED_NOT_TRIGGERED")||!rows.get(0).counters().equals(Map.of("registered",2L)))throw new AssertionError(rows);
if(!CommonFeatureReport.parse("no section",Set.of("a")).isEmpty())throw new AssertionError("invented evidence");
}
}
