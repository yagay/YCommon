package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.util.*;

/** Bounded, content-free runtime evidence. File access and consent remain consumer owned. */
public final class CommonRuntimeSnapshot {
    private CommonRuntimeSnapshot(){}
    public static final int LIMIT=128*1024;
    private static final String MAGIC="YCommon runtime evidence v1";
    private static final List<String> COUNTERS=Api29.list("registered","missing","callbacks","change_evidence","errors","isolated");
    public record Snapshot(String pkg,long build,long time,List<CommonFeatureReport.Row> rows){}
    public static String encode(String pkg,long build,long time,List<CommonFeatureReport.Row> rows){
        if(!CommonRootCommand.validPackage(pkg)||build<=0||time<=0||rows.size()>512)throw new IllegalArgumentException("snapshot identity");
        StringBuilder out=new StringBuilder(MAGIC+"\npackage="+pkg+"\nbuild="+build+"\ntime="+time+"\n[features]\n");
        Set<String> seen=new HashSet<>();
        for(var row:rows){
            if(!row.key().matches("[A-Za-z0-9_]{1,100}")||!row.state().matches("[A-Z_]{1,80}")||!seen.add(row.key()))throw new IllegalArgumentException("invalid feature identity");
            out.append(row.key()).append('\t').append(row.state());
            for(String c:COUNTERS){long n=row.counters().getOrDefault(c,0L);if(n<0)throw new IllegalArgumentException("negative count");out.append('\t').append(c).append('=').append(n);}
            out.append('\n');
        }
        out.append("[end]\n");
        if(out.length()>LIMIT)throw new IllegalArgumentException("snapshot too large");
        return out.toString();
    }
    public static Snapshot parse(String raw,String pkg,long build,Collection<String> known){
        if(raw==null||raw.length()>LIMIT||!raw.endsWith("[end]\n"))return null;
        String prefix=MAGIC+"\npackage="+pkg+"\nbuild="+build+"\ntime=";
        if(!raw.startsWith(prefix))return null;
        int end=raw.indexOf('\n',prefix.length());if(end<0)return null;
        try{
            long time=Long.parseLong(raw.substring(prefix.length(),end));
            if(time<=0||time>System.currentTimeMillis()+300_000)return null;
            var rows=CommonFeatureReport.parse(raw,known);
            return rows.isEmpty()?null:new Snapshot(pkg,build,time,Api29.copyList(rows));
        }catch(IllegalArgumentException invalid){return null;}
    }
    /** Explicit Root fallback, for the current user's known installed host directory. */
    public static Snapshot readRoot(String dataDir,String pkg,long build,Collection<String> keys){
        if(!CommonRootCommand.validPackage(pkg)||dataDir==null||
            !dataDir.matches("/data/(?:data|user/[0-9]+|user_de/[0-9]+)/"+java.util.regex.Pattern.quote(pkg)))return null;
        var result=CommonRootCommand.run("cat "+dataDir+"/files/ycommon-runtime-v1.txt",12,LIMIT,false);
        return result.ok()&&!result.truncated()?parse(result.output(),pkg,build,keys):null;
    }
    /** Explicit current Android user supplied by the authorized consumer. */
    public static Snapshot readRoot(String dataDir,String pkg,long build,Collection<String> keys,int currentUser){
        if(currentUser<0||dataDir==null||!CommonRootCommand.validPackage(pkg))return null;
        if(!(currentUser==0&&dataDir.equals("/data/data/"+pkg))&&!dataDir.equals("/data/user/"+currentUser+"/"+pkg)
            &&!dataDir.equals("/data/user_de/"+currentUser+"/"+pkg))return null;
        return readRoot(dataDir,pkg,build,keys);
    }
    public static String title(String state){
        return switch(state){
            case "DISABLED"->"未启用";case "MASTER_DISABLED"->"总开关关闭";case "POLICY_ENABLED"->"配置已开启";
            case "MODULE_CHANGE_RECORDED"->"已观察模块操作";case "TRIGGERED_NO_CHANGE_EVIDENCE"->"已触发，未记录改变";
            case "REGISTERED_NOT_TRIGGERED"->"已注册，尚未触发";case "UNMATCHED_OR_REGISTRATION_FAILED"->"未匹配或注册失败";
            case "ISOLATED"->"已隔离";case "ERROR_NO_CHANGE_EVIDENCE"->"异常，未记录改变";default->"尚未检测或延迟注册";
        };
    }
    public static String describe(CommonFeatureReport.Row row){
        var n=row.counters();
        return "注册 "+n.getOrDefault("registered",0L)+" · 未匹配 "+n.getOrDefault("missing",0L)+" · 回调 "+n.getOrDefault("callbacks",0L)+" · 操作证据 "+n.getOrDefault("change_evidence",0L)+" · 异常 "+n.getOrDefault("errors",0L)+" · 隔离 "+n.getOrDefault("isolated",0L);
    }
}
