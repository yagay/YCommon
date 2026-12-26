package com.yagay.hook.log;
import com.yagay.hook.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class YLogEngineTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    public static void main(String[] args)throws Exception {
        Path root=Files.createTempDirectory("ylog-test");
        Thread.UncaughtExceptionHandler initial=Thread.getDefaultUncaughtExceptionHandler();
        AtomicInteger delegated=new AtomicInteger();
        Thread.UncaughtExceptionHandler sentinel=(thread,error)->delegated.incrementAndGet();
        Thread.setDefaultUncaughtExceptionHandler(sentinel);
        try{
            var app=new YLogEngine(root.toFile(),"sample","app",123);
            var host=new YLogEngine(root.toFile(),"sample","host",124);
            try {
                app.setBuildInfo("1.2.3", "abc123", "0.2.32");
                app.lifecycle("activity.created");
                check(app.measure(YLogEngine.Category.TASK,"test.measure",()->42)==42);
                try{app.measure(YLogEngine.Category.TASK,"test.failure",()->{throw new IOException("test");});throw new AssertionError();}
                catch(IOException expected){}
                app.network("request.disabled",200,12);
                app.configure(true,true);
                app.network("request.enabled",200,42);
                app.task("sync",YLogEngine.Outcome.PROGRESS,50,20,null);
                app.privilege("root.check",false,8);
                app.setting("show_controls");
                app.hookDiagnostic().record("feature",CommonFeatureDiagnostics.Stage.MATCHED,"elapsed_us=12000",1);
                app.hookDiagnostic().record("feature",CommonFeatureDiagnostics.Stage.OBSERVED,"cache hit",1);
                app.hookDiagnostic().record("feature",CommonFeatureDiagnostics.Stage.OBSERVED,"MATCHED candidates=7",1);
                boolean invalidName=false;
                try{app.registerSection("x".repeat(97),()->"");}catch(IllegalArgumentException expected){invalidName=true;}
                check(invalidName);
                app.registerSection("feature-status",()->"password=hidden-secret\nstate=ok\nhttps://private.invalid/path");
                app.registerSection("broken",()->{throw new IllegalStateException("hidden-user-content");});
                host.lifecycle("host.started");
                host.close();check(host.awaitClosed(3000));
                app.installCrashCapture();
                Thread.getDefaultUncaughtExceptionHandler().uncaughtException(Thread.currentThread(),new IllegalStateException("hidden-crash-message"));
                check(delegated.get()==1);
                var report=app.snapshot();String all=String.join("\n",report.values());
                check(all.contains("local_flush=true"));
                check(all.contains("app_version=1.2.3")&&all.contains("app_build=abc123")&&all.contains("ycommon_version=0.2.32"));
                check(all.contains("local_queue_rejected_since_start=0")&&all.contains("report_errors=1"));
                check(all.contains("activity.created")&&all.contains("host.started"));
                check(!all.contains("request.disabled")&&all.contains("request.enabled")&&all.contains("duration_ms=42"));
                check(all.contains("value=7")&&all.contains("category=DEX")&&all.contains("cache_hit")&&all.contains("duration_ms=12"));
                check(all.contains("category=CRASH")&&all.contains("event=uncaught"));
                check(!all.contains("hidden-secret")&&!all.contains("private.invalid")&&!all.contains("hidden-crash-message")&&!all.contains("hidden-user-content"));
                check(report.get("timeline.txt").contains("host.started")&&report.get("timeline.txt").contains("activity.created"));
                check(report.containsKey("reports/feature-status.txt"));
                check(report.get("manifest.txt").contains("log_files_included=3"));
                check(report.get("manifest.txt").contains("remote_flush=not_requested"));
                for (int i=0;i<34;i++) {
                    Files.writeString(root.resolve("ylog-v1").resolve("fixture_"+i+".log"),"fixture");
                }
                var limited=app.snapshot();
                check(limited.get("manifest.txt").contains("log_files_eligible=37"));
                check(limited.get("manifest.txt").contains("log_files_included=32"));
                check(limited.get("manifest.txt").contains("log_files_omitted_limit=5"));
                check(app.clearHistory());
                check(!app.snapshot().get("timeline.txt").contains("host.started"));
            }finally{
                app.close();check(app.awaitClosed(3000));host.close();
            }
            check(Thread.getDefaultUncaughtExceptionHandler()==sentinel);
            try(var writer=new CommonProcessLog(new File(root.toFile(),"legacy"),"legacy",123)){
                writer.record(1,"test-before-flush",null);
                check(writer.flush(2000));check(String.join("",CommonProcessLog.collect(new File(root.toFile(),"legacy"),"logs").values()).contains("test-before-flush"));
            }
        }finally{
            Thread.setDefaultUncaughtExceptionHandler(initial);
            try(var paths=Files.walk(root)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
        System.out.println("YLogEngine integration tests passed");
    }
}
