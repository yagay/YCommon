package com.yagay.hook.log;

import com.yagay.hook.*;
import com.yagay.hook.dex.YDexEngine;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.function.Supplier;

/** Shared opt-in logging runtime; no Android, LSPosed, root or network dependencies.
 * All event IDs must be code-defined constants; never feed user text, URLs, headers or bodies. */
public final class YLogEngine implements AutoCloseable {
    public enum Level { DEBUG, INFO, WARN, ERROR }
    public enum Category { APP, LIFECYCLE, CRASH, HOOK, DEX, PRIVILEGE, NETWORK, TASK, SETTINGS, CUSTOM }
    public enum Outcome { START, SUCCESS, FAILURE, CANCELLED, PROGRESS, OBSERVED }
    private final File directory;
    private final String project,process;
    private final int pid;
    private final CommonProcessLog writer;
    private final long retention;
    private final Map<String,Supplier<String>> sections=new LinkedHashMap<>();
    private volatile boolean debug,network,closed;
    private record BuildInfo(String appVersion,String appBuild,String libraryVersion){}
    private volatile BuildInfo buildInfo=new BuildInfo("unknown","unknown","unknown");
    private Thread.UncaughtExceptionHandler crashHandler,previousHandler;
    private final ThreadLocal<Boolean> crashing=new ThreadLocal<>();
    public YLogEngine(File privateRoot,String project,String process,int pid){
        this(privateRoot,project,process,pid,8,86_400_000L,2*1024*1024L);
    }
    public YLogEngine(File privateRoot,String project,String process,int pid,int parts,long retention,long partBytes){
        this.project=id(project);this.process=id(process);this.pid=pid;this.retention=retention;
        directory=new File(Objects.requireNonNull(privateRoot),"ylog-v1");
        writer=new CommonProcessLog(directory,process,pid,parts,retention,partBytes);
        event(Level.INFO,Category.APP,"process.start",Outcome.START,0,0,null);
    }
    private static String id(String value){
        if(value==null||!value.matches("[A-Za-z0-9_.:-]{1,100}"))throw new IllegalArgumentException("code-defined identifier required");
        return value;
    }
    public void configure(boolean debug,boolean network){
        this.debug=debug;this.network=network;
        event(Level.INFO,Category.SETTINGS,"logging.config",Outcome.OBSERVED,debug?1:0,network?1:0,null);
    }
    /** Optional compile-time identifiers; do not supply user or device identifiers. */
    public void setBuildInfo(String appVersion,String appBuild,String libraryVersion){
        buildInfo=new BuildInfo(id(appVersion),id(appBuild),id(libraryVersion));
    }
    /** Numeric fields: count/status/progress and duration, not raw content. */
    public void event(Level level,Category category,String event,Outcome outcome,long value,long durationMs,Throwable error){
        Objects.requireNonNull(level);Objects.requireNonNull(category);Objects.requireNonNull(outcome);
        if(closed||(level==Level.DEBUG&&!debug)||(category==Category.NETWORK&&!network))return;
        writer.record(level.ordinal(),"level="+level+" category="+category+" project="+project+" process="+process+
            " pid="+pid+" event="+id(event)+" outcome="+outcome+" value="+value+" duration_ms="+Math.max(0,durationMs),error);
    }
    /** Opaque code-generated correlation token, never a user/account identifier. */
    public static String newTraceId(){return UUID.randomUUID().toString();}
    public void traced(Level level,Category category,String operation,String trace,Outcome outcome,long value,long durationMs){
        Objects.requireNonNull(level);Objects.requireNonNull(category);Objects.requireNonNull(outcome);
        if(closed||(level==Level.DEBUG&&!debug)||(category==Category.NETWORK&&!network))return;
        writer.record(level.ordinal(),"level="+level+" category="+category+" project="+project+" process="+process+
            " pid="+pid+" event="+id(operation)+" trace_id="+id(trace)+" outcome="+outcome+" value="+value+" duration_ms="+Math.max(0,durationMs),null);
    }
    /** Correlate a caller-owned operation with a generated trace and duration. No payload logging. */
    public <T> T measure(Category category,String operation,java.util.concurrent.Callable<T> work)throws Exception{
        Objects.requireNonNull(work);Objects.requireNonNull(category);id(operation);
        String trace=newTraceId();long start=System.nanoTime();
        traced(Level.INFO,category,operation,trace,Outcome.START,0,0);
        Outcome outcome=Outcome.FAILURE;
        try{T value=work.call();outcome=Outcome.SUCCESS;return value;}
        catch(InterruptedException interrupted){outcome=Outcome.CANCELLED;Thread.currentThread().interrupt();throw interrupted;}
        finally{traced(outcome==Outcome.FAILURE?Level.WARN:Level.INFO,category,operation,trace,outcome,0,
            Math.max(0,(System.nanoTime()-start)/1_000_000));}
    }
    public void lifecycle(String event){event(Level.INFO,Category.LIFECYCLE,event,Outcome.OBSERVED,0,0,null);}
    public void network(String operation,int status,long durationMs){
        event(status>=200&&status<400?Level.INFO:Level.WARN,Category.NETWORK,operation,
            status>=200&&status<400?Outcome.SUCCESS:Outcome.FAILURE,status,durationMs,null);
    }
    public void task(String operation,Outcome outcome,long progress,long durationMs,Throwable error){
        event(error==null&&outcome!=Outcome.FAILURE?Level.INFO:Level.ERROR,Category.TASK,operation,outcome,progress,durationMs,error);
    }
    public void privilege(String operation,boolean success,long durationMs){
        event(success?Level.INFO:Level.WARN,Category.PRIVILEGE,operation,success?Outcome.SUCCESS:Outcome.FAILURE,0,durationMs,null);
    }
    public void setting(String key){event(Level.INFO,Category.SETTINGS,key,Outcome.OBSERVED,0,0,null);}
    /** Automatic adapter for YDexEngine stages; detail is not arbitrary text. */
    public YDexEngine.Diagnostic hookDiagnostic(){
        return (rule,stage,detail,count)->{
            Category category=stage==CommonFeatureDiagnostics.Stage.DISCOVERY||stage==CommonFeatureDiagnostics.Stage.MATCHED
                ||stage==CommonFeatureDiagnostics.Stage.OBSERVED?Category.DEX:Category.HOOK;
            Level level=stage==CommonFeatureDiagnostics.Stage.ERROR?Level.ERROR:
                stage==CommonFeatureDiagnostics.Stage.ISOLATED||stage==CommonFeatureDiagnostics.Stage.BLOCKED||stage==CommonFeatureDiagnostics.Stage.MISSING?Level.WARN:Level.INFO;
            String suffix="";
            if(detail!=null){
                if(detail.equals("cache hit"))suffix=".cache_hit";
                else if(detail.startsWith("AMBIGUOUS"))suffix=".ambiguous";
                else if(detail.startsWith("NO_MATCH"))suffix=".no_match";
                else if(detail.startsWith("MATCHED candidates="))suffix=".candidates";
            }
            long duration=0;long value=count;
            if(detail!=null&&detail.matches("elapsed_us=[0-9]{1,16}"))duration=Long.parseLong(detail.substring(11))/1000;
            if(detail!=null&&detail.matches("[A-Z_]+ candidates=[0-9]{1,8}"))value=Long.parseLong(detail.substring(detail.indexOf("candidates=")+11));
            if(rule.length()+stage.name().length()+suffix.length()+1>100)rule=rule.substring(0,Math.min(64,rule.length()));
            event(level,category,rule+"."+stage.name()+suffix,Outcome.OBSERVED,value,duration,null);
        };
    }
    /** Runtime snapshot and feature report providers must return content-free diagnostics.
     * Explicit registration only; never attach clipboard, keystrokes, request bodies or raw databases. */
    public synchronized void registerSection(String name,Supplier<String> source){
        id(name);
        if(name.length()>96||name.contains(":")||name.equals(".")||name.equals("..")||(!sections.containsKey(name)&&sections.size()>=16))
            throw new IllegalArgumentException("invalid section");
        sections.put(name,Objects.requireNonNull(source));
    }
    public synchronized boolean unregisterSection(String name){return sections.remove(name)!=null;}
    public AutoCloseable ownSection(String name,Supplier<String> source){
        registerSection(name,source);
        return ()->{synchronized(this){sections.remove(name,source);}};
    }
    /** Optional, process-local default-handler chaining. Never replace another owner's handler on close. */
    public synchronized void installCrashCapture(){
        if(closed||crashHandler!=null)return;
        previousHandler=Thread.getDefaultUncaughtExceptionHandler();
        Thread.UncaughtExceptionHandler delegate=previousHandler;
        if(delegate==null)return; // preserve platform fallback when no handler is installed
        crashHandler=(thread,error)->{
            try{
                if(!closed&&!Boolean.TRUE.equals(crashing.get())){
                    crashing.set(true);
                    writeCrash(error);
                }
            }catch(Exception|LinkageError ignored){}
            finally{
                crashing.remove();
                delegate.uncaughtException(thread,error);
            }
        };
        Thread.setDefaultUncaughtExceptionHandler(crashHandler);
    }
    private void writeCrash(Throwable error)throws IOException{
        if(!directory.isDirectory()&&!directory.mkdirs())return;
        StringBuilder out=new StringBuilder(Instant.now()+" [3] level=ERROR category=CRASH project="+project+" process="+process+" pid="+pid+" event=uncaught outcome=FAILURE\n");
        for(int depth=0;error!=null&&depth<4;depth++,error=error.getCause()){
            out.append(error.getClass().getName()).append('\n');
            int n=0;for(StackTraceElement frame:error.getStackTrace()){
                if(n++>=64)break;
                out.append(" at ").append(frame.getClassName()).append('.').append(frame.getMethodName()).append(':').append(frame.getLineNumber()).append('\n');
            }
        }
        String safe=CommonDiagnosticText.redact(out.substring(0,Math.min(out.length(),16384)));
        File target=new File(directory,"crash_"+pid+"_"+UUID.randomUUID()+".log");
        File temp=File.createTempFile("crash_",".tmp",directory);
        try{
            try(FileOutputStream stream=new FileOutputStream(temp)){stream.write(safe.getBytes(StandardCharsets.UTF_8));stream.getFD().sync();}
            Files.move(temp.toPath(),target.toPath(),StandardCopyOption.ATOMIC_MOVE);
        }finally{temp.delete();}
    }
    /** Bounded snapshot for a worker thread. Includes same-directory process tails and explicit report sections. */
    public Map<String,String> snapshot(){
        boolean flushed=writer.flush(1500);
        Map<String,String> result=new LinkedHashMap<>();
        result.put("manifest.txt",""); // Replace below without changing report order.
        File[] files=directory.listFiles();
        List<String> timeline=new ArrayList<>();
        int eligible=0,included=0,omittedLimit=0,unreadable=0,tailLimited=0;
        if(files!=null){
            Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
            long now=System.currentTimeMillis();
            for(File file:files){
                if(!file.isFile()||!file.getName().matches("[A-Za-z0-9._-]{1,96}\\.log")||now-file.lastModified()>retention||Files.isSymbolicLink(file.toPath()))continue;
                eligible++;
                if(included>=32){omittedLimit++;continue;}
                try{
                    boolean limited=file.length()>128*1024;
                    String content=CommonDiagnosticText.redact(CommonDiagnosticText.fileTail(file,128*1024));
                    result.put("process/"+file.getName(),content);
                    included++;
                    if(limited)tailLimited++;
                    for(String line:content.split("\\R"))if(line.matches("^\\d{4}-\\d{2}-\\d{2}T.*\\[\\d+\\].*level=.*"))timeline.add(line);
                }catch(IOException|RuntimeException ignored){unreadable++;}
            }
        }
        timeline.sort(Comparator.comparing(YLogEngine::timestamp));
        int timelineOmitted=Math.max(0,timeline.size()-4000);
        String merged=String.join("\n",timeline.subList(timelineOmitted,timeline.size()));
        int timelineTrimmed=Math.max(0,merged.length()-256*1024);
        if(timelineTrimmed>0&&Character.isLowSurrogate(merged.charAt(timelineTrimmed)))timelineTrimmed++;
        result.put("timeline.txt",merged.substring(timelineTrimmed));
        Map<String,Supplier<String>> providers;
        synchronized(this){providers=new LinkedHashMap<>(sections);}
        int reportErrors=0,reportLimited=0;
        for(var entry:providers.entrySet()){
            try{
                String raw=Objects.requireNonNull(entry.getValue().get());
                int take=Math.min(raw.length(),128*1024);
                if(raw.length()>take){
                    reportLimited++;
                    if(Character.isHighSurrogate(raw.charAt(take-1)))take--;
                }
                result.put("reports/"+entry.getKey()+".txt",CommonDiagnosticText.redact(raw.substring(0,take)));
            }catch(Exception|LinkageError error){
                reportErrors++;
                result.put("reports/"+entry.getKey()+".txt","Unavailable: "+error.getClass().getSimpleName());
            }
        }
        BuildInfo build=buildInfo;
        result.put("manifest.txt","YLogEngine v1\nproject="+project+"\nprocess="+process+"\npid="+pid+"\ncreated="+Instant.now()
            +"\napp_version="+build.appVersion()+"\napp_build="+build.appBuild()+"\nycommon_version="+build.libraryVersion()
            +"\nlocal_flush="+flushed+"\nremote_flush=not_requested"
            +"\nwriter_state="+writer.state()+"\nwriter_failure="+writer.failureType()
            +"\nlocal_queue_rejected_since_start="+writer.queueRejectedCount()
            +"\nlocal_write_unconfirmed_since_start="+writer.writeUnconfirmedCount()
            +"\nlog_directory_listed="+(files!=null)
            +"\nlog_files_eligible="+eligible+"\nlog_files_included="+included
            +"\nlog_files_omitted_limit="+omittedLimit+"\nlog_files_unreadable="+unreadable+"\nlog_files_tail_limited="+tailLimited
            +"\ntimeline_lines_omitted_limit="+timelineOmitted+"\ntimeline_chars_trimmed="+timelineTrimmed
            +"\nreport_errors="+reportErrors+"\nreports_truncated="+reportLimited
            +"\nnetwork_enabled="+network+"\ndebug_enabled="+debug
            +"\nLogs are bounded tails; other processes may still have pending writes.\n");
        return Collections.unmodifiableMap(result);
    }
    /** Full retained history export, worker only. Bounded by explicit input/output budgets.
     * Redaction is applied per complete line, with oversized lines omitted. */
    public void exportFull(OutputStream output,long maxBytes)throws IOException{
        if(maxBytes<1024||maxBytes>256L*1024*1024)throw new IllegalArgumentException("export budget");
        Map<String,String> quick=snapshot();
        long remaining=maxBytes;int copied=0,omitted=0;
        try(var zip=new java.util.zip.ZipOutputStream(output)){
            for(var entry:quick.entrySet()){
                if(entry.getKey().startsWith("process/"))continue;
                byte[] data=entry.getValue().getBytes(StandardCharsets.UTF_8);
                if(data.length>remaining){omitted++;continue;}
                zip.putNextEntry(new java.util.zip.ZipEntry(entry.getKey()));zip.write(data);zip.closeEntry();remaining-=data.length;
            }
            File[] files=directory.listFiles();
            if(files!=null){
                Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed().thenComparing(File::getName));
                for(File file:files){
                    if(!file.isFile()||Files.isSymbolicLink(file.toPath())||!file.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")||System.currentTimeMillis()-file.lastModified()>retention)continue;
                    if(file.length()>remaining||remaining<1024||copied>=512){omitted++;continue;}
                    zip.putNextEntry(new java.util.zip.ZipEntry("full/"+file.getName()));copied++;
                    try(var reader=new InputStreamReader(new FileInputStream(file),StandardCharsets.UTF_8)){
                        StringBuilder line=new StringBuilder();boolean oversized=false;
                        long readBudget=remaining;
                        for(int c;readBudget-->0&&(c=reader.read())!=-1;){
                            if(c=='\n'){
                                byte[] data=(oversized?"[oversized line omitted]\n":CommonDiagnosticText.redact(line.toString())+"\n").getBytes(StandardCharsets.UTF_8);
                                if(data.length>remaining){omitted++;break;}
                                zip.write(data);remaining-=data.length;line.setLength(0);oversized=false;
                            }else if(line.length()<16384)line.append((char)c);else oversized=true;
                        }
                        if(line.length()>0||oversized)omitted++; // never export a potentially partial secret
                    }
                    zip.closeEntry();
                }
            }
            zip.putNextEntry(new java.util.zip.ZipEntry("coverage.txt"));
            zip.write(("files_included="+copied+"\nomissions="+omitted+"\nremaining_budget="+remaining+"\n").getBytes(StandardCharsets.UTF_8));zip.closeEntry();
        }
    }
    private static Instant timestamp(String line){
        try{return Instant.parse(line.substring(0,line.indexOf(' ')));}
        catch(RuntimeException ignored){return Instant.EPOCH;}
    }
    /** Clear existing history; simultaneous events in other processes may appear again. */
    public boolean clearHistory(){
        if(!writer.flush(1500))return false;
        boolean ok=true;File[] files=directory.listFiles();
        if(files==null)return !directory.exists();
        if(files!=null)for(File file:files)if(file.isFile()&&file.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")&&!Files.isSymbolicLink(file.toPath()))ok=file.delete()&&ok;
        return ok;
    }
    @Override public synchronized void close(){
        if(closed)return;
        event(Level.INFO,Category.APP,"process.stop",Outcome.OBSERVED,0,0,null);
        closed=true;
        if(crashHandler!=null&&Thread.getDefaultUncaughtExceptionHandler()==crashHandler)
            Thread.setDefaultUncaughtExceptionHandler(previousHandler);
        sections.clear();writer.close();
    }
    public boolean awaitClosed(long timeoutMillis){return writer.awaitClosed(timeoutMillis);}
}
