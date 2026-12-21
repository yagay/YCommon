package com.yagay.hook;

import com.yagay.hook.internal.Api29;
import java.util.*;
/** Read the versioned-by-format feature section only; never infer support from a missing record. */
public final class CommonFeatureReport {
    private CommonFeatureReport(){}
    public record Row(String key,String state,Map<String,Long> counters){}
    public static List<Row> parse(String report,Collection<String> known){
        if(report==null||report.length()>1024*1024)return Api29.list();
        Set<String> allowed=new HashSet<>(known);Map<String,Row> rows=new LinkedHashMap<>();
        boolean active=false;
        for(String line:report.split("\\R")){
            if(line.equals("[features]")){active=true;continue;}
            if(!active)continue;if(line.startsWith("["))break;
            String[] parts=line.split("\\t");if(parts.length<2||!allowed.contains(parts[0])||!parts[1].matches("[A-Z_]{1,80}"))continue;
            Map<String,Long> counts=new LinkedHashMap<>();
            for(int i=2;i<parts.length;i++){String[] pair=parts[i].split("=",2);if(pair.length!=2||!pair[0].matches("[a-z_]{1,40}"))continue;try{long n=Long.parseLong(pair[1]);if(n>=0)counts.put(pair[0],n);}catch(NumberFormatException ignored){}}
            rows.putIfAbsent(parts[0],new Row(parts[0],parts[1],Api29.copyMap(counts)));
        }return Api29.copyList(rows.values());
    }
}
