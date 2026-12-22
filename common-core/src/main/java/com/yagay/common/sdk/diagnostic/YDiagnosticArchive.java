package com.yagay.common.sdk.diagnostic;

import com.yagay.common.sdk.YCommon;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

/** UI-independent diagnostic export. Run off the main/hook thread; takes ownership of the output stream.
 * Uses the existing bounded/redacted process log collector, never dumps app configuration or files. */
public final class YDiagnosticArchive {
    private YDiagnosticArchive() {}
    public static void write(OutputStream output, YCommon runtime, YPerformance performance, long flushMillis)
        throws IOException {
        write(output,runtime,performance,flushMillis,null);
    }
    /** Optional owner-registered metrics; existing archive format and method remain compatible. */
    public static void write(OutputStream output,YCommon runtime,YPerformance performance,long flushMillis,YDiagnosticContributors contributors)throws IOException {
        write(output,runtime,performance,flushMillis,contributors,null);
    }
    /** App-owned multi-process export; only the caller's current process can be flushed. */
    public static void write(OutputStream output,YCommon runtime,YPerformance performance,long flushMillis,YDiagnosticContributors contributors,java.nio.file.Path appFiles)throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(Objects.requireNonNull(output))) {
            Objects.requireNonNull(runtime);
            if (flushMillis < 0 || flushMillis > 5000) throw new IllegalArgumentException("flush timeout");
            boolean flushed = runtime.flushLogs(flushMillis);
            Map<String,String> status = new TreeMap<>(YDiagnosticSnapshot.collect(runtime, performance));
            status.put("export.localFlushConfirmed", Boolean.toString(flushed));
            if(contributors!=null)status.putAll(contributors.collect(2000));
            YAppProcessDiagnostics.Snapshot app=null;
            if(appFiles!=null){
                try{
                    app=YAppProcessDiagnostics.collect(appFiles);
                    status.put("export.appProcesses",Integer.toString(app.processes()));
                    status.put("export.appUnreadable",Integer.toString(app.unreadable()));
                    status.put("export.appTruncated",Boolean.toString(app.truncated()));
                }catch(IOException|SecurityException failure){status.put("export.appCollection","unavailable");}
                status.put("export.otherProcessFlushConfirmed","false");
            }
            StringBuilder report = new StringBuilder();
            status.forEach((key,value) -> report.append(key).append('=').append(value).append('\n'));
            entry(zip, "status.txt", report.toString());
            if(app!=null)for(var tail:app.tails().entrySet())entry(zip,"app-processes/"+tail.getKey(),tail.getValue());
            int index = 0;
            for (String tail : new TreeMap<>(runtime.collectLogTails()).values()) {
                entry(zip, "logs/process-" + (++index) + ".txt", tail);
            }
        }
    }
    private static void entry(ZipOutputStream zip, String name, String value) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(value.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
