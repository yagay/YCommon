package com.yagay.common.sdk.diagnostic;

import com.yagay.common.sdk.YCommon;
import java.util.*;

/** Aggregate, stable report fields; excludes raw logs, configuration and account identifiers. */
public final class YDiagnosticSnapshot {
    private YDiagnosticSnapshot(){}
    public static Map<String,String> collect(YCommon runtime,YPerformance performance){
        YCommon.Diagnostics d=runtime.diagnostics();
        Map<String,String> out=new TreeMap<>();
        out.put("sdk.state",d.state().name());
        out.put("config.revision",Long.toString(d.revision()));
        out.put("log.state",String.valueOf(d.logState()));
        out.put("log.rejected",Long.toString(d.rejectedLogs()));
        out.put("log.unconfirmed",Long.toString(d.unconfirmedLogs()));
        d.modules().forEach((id,status)->out.put("module."+id,status.state().name()));
        if(performance!=null){
            out.put("metric.dropped",Long.toString(performance.dropped()));
            performance.snapshot().forEach((id,m)->{
                out.put("metric."+id+".calls",Long.toString(m.calls()));
                out.put("metric."+id+".errors",Long.toString(m.errors()));
                out.put("metric."+id+".maxNanos",Long.toString(m.maxNanos()));
                out.put("metric."+id+".totalNanos",Long.toString(m.totalNanos()));
            });
        }
        return Collections.unmodifiableMap(out);
    }
}
