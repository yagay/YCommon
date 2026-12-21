package com.yagay.hook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded asynchronous process log. Consumers supply a private/owned directory and safe messages. */
public final class CommonProcessLog implements AutoCloseable {
    private static final long RETENTION=86_400_000L, MAX_FILE=2*1024*1024L;
    private record Barrier(CountDownLatch done, java.util.concurrent.atomic.AtomicBoolean ok){}
    private final ArrayBlockingQueue<Object> queue=new ArrayBlockingQueue<>(4096);
    private final int maxFiles;
    private final Object admission=new Object();
    private final AtomicLong dropped=new AtomicLong();
    private final AtomicLong queueRejected=new AtomicLong(), writeUnconfirmed=new AtomicLong();
    private final File directory;
    private final String prefix;
    private final Thread worker;
    private volatile boolean closed;
    public enum WriterState { RUNNING, DEGRADED, FAILED, CLOSING, CLOSED }
    private volatile WriterState state=WriterState.RUNNING;
    private volatile String failureType="";
    public WriterState state(){return state;}
    public String failureType(){return failureType;}
    private final long retention;
    private final long maxFileBytes;
    public CommonProcessLog(File directory,String process,int pid){
        this(directory,process,pid,Integer.MAX_VALUE);
    }
    public CommonProcessLog(File directory,String process,int pid,int maxFiles){
        this(directory,process,pid,maxFiles,RETENTION,MAX_FILE);
    }
    public CommonProcessLog(File directory,String process,int pid,int maxFiles,long retention,long maxFileBytes){
        this.directory=Objects.requireNonNull(directory);
        if(retention<60_000||maxFileBytes<64*1024||maxFileBytes>32L*1024*1024)throw new IllegalArgumentException("log bounds");
        this.retention=retention;this.maxFileBytes=maxFileBytes;
        if(maxFiles<2)throw new IllegalArgumentException("maxFiles");
        this.maxFiles=maxFiles;
        String safe=process.replaceAll("[^A-Za-z0-9._-]","_");
        if(safe.length()>48)safe=safe.substring(safe.length()-48);
        prefix=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+"_"+safe+"_"+pid+"_"+Long.toHexString(System.nanoTime());
        worker=new Thread(this::consume,"ycommon-log-writer");worker.setDaemon(true);worker.start();
    }
    public static String redact(String raw){
        if(raw==null)return "";
        return CommonDiagnosticText.redact(raw);
    }
    public void record(int level,String message,Throwable error){
        if(closed){queueRejected.incrementAndGet();return;}
        StringBuilder out=new StringBuilder(java.time.Instant.now()+" ["+level+"] "+redact(message));
        if(error!=null){Throwable cause=error;for(int n=0;cause!=null&&n<4;n++,cause=cause.getCause()){
            out.append("\n").append(cause.getClass().getName());
            int frames=0;for(StackTraceElement frame:cause.getStackTrace()){if(frames++>=80)break;out.append("\n at ").append(frame);}
        }}
        String line=out.length()>16384?out.substring(0,16384):out.toString();
        synchronized(admission){
            if(closed||!queue.offer(line)){
                dropped.incrementAndGet();
                queueRejected.incrementAndGet();
            }
        }
    }
    private void cleanup(){
        File[] files=directory.listFiles();if(files==null)return;
        long now=System.currentTimeMillis();
        for(File f:files)if(f.isFile()&&f.getName().matches("[A-Za-z0-9._-]+\\.log")&&now-f.lastModified()>retention)f.delete();
        if(maxFiles!=Integer.MAX_VALUE){
            var owned=new ArrayList<File>();
            for(File f:files)if(f.isFile()&&f.getName().startsWith(prefix+"_")&&f.getName().endsWith(".log"))owned.add(f);
            owned.sort(Comparator.comparingLong(File::lastModified).reversed());
            for(int i=maxFiles-1;i<owned.size();i++)owned.get(i).delete();
        }
    }
    private void consume(){
        int part=0;
        boolean healthy=true;
        try{
            directory.mkdirs();cleanup();
            File file=new File(directory,prefix+"_"+part+".log");
            var batch=new ArrayList<Object>(128);
            while(!closed||!queue.isEmpty()){
                Object first=queue.poll(200,TimeUnit.MILLISECONDS);if(first==null)continue;
                batch.add(first);queue.drainTo(batch,127);
                var lines=new ArrayList<String>();
                for(Object item:batch){
                    if(item instanceof String line){lines.add(line);continue;}
                    if(!lines.isEmpty()){
                        if(file.length()>=maxFileBytes){file=new File(directory,prefix+"_"+(++part)+".log");cleanup();}
                        healthy=writeBatch(file,lines)&&healthy;lines.clear();
                    }
                    Barrier barrier=(Barrier)item;
                    barrier.ok().set(healthy);barrier.done().countDown();healthy=true;
                }
                if(!lines.isEmpty()){
                    if(file.length()>=maxFileBytes){file=new File(directory,prefix+"_"+(++part)+".log");cleanup();}
                    healthy=writeBatch(file,lines)&&healthy;
                }
                batch.clear();
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();failureType=e.getClass().getSimpleName();state=WriterState.FAILED;}
        catch(RuntimeException|LinkageError e){failureType=e.getClass().getSimpleName();state=WriterState.FAILED;}
        finally{
            synchronized(admission){
                closed=true;
                for(Object item:queue)if(item instanceof Barrier b)b.done().countDown();else writeUnconfirmed.incrementAndGet();
                queue.clear();
                if(state!=WriterState.FAILED)state=WriterState.CLOSED;
            }
        }
    }
    private boolean writeBatch(File file,List<String> lines){
        long lost=0;
        try(var out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file,true),StandardCharsets.UTF_8))){
            lost=dropped.getAndSet(0);if(lost>0){out.write("Dropped="+lost);out.newLine();}
            for(String line:lines){out.write(line);out.newLine();}
            if(state==WriterState.DEGRADED)state=WriterState.RUNNING;
            return true;
        }catch(IOException|SecurityException e){
            failureType=e.getClass().getSimpleName();if(!closed)state=WriterState.DEGRADED;
            dropped.addAndGet(lost+lines.size());
            writeUnconfirmed.addAndGet(lines.size());
            return false;
        }
    }
    /** Cumulative since this writer was created; concurrent writers are not counted. */
    public long queueRejectedCount(){return queueRejected.get();}
    /** Records from failed write batches; some records in a batch may already be on disk. */
    public long writeUnconfirmedCount(){return writeUnconfirmed.get();}
    /** Wait for preceding accepted records to be written, not an fsync guarantee. Worker only. */
    public boolean flush(long timeoutMillis){
        if(timeoutMillis<1||Thread.currentThread()==worker)return false;
        Barrier b=new Barrier(new CountDownLatch(1),new java.util.concurrent.atomic.AtomicBoolean());
        synchronized(admission){if(closed||!queue.offer(b))return false;}
        try{return b.done().await(timeoutMillis,TimeUnit.MILLISECONDS)&&b.ok().get();}
        catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }
    public void close(){synchronized(admission){if(!closed){closed=true;state=WriterState.CLOSING;}}}
    public boolean awaitClosed(long timeoutMillis){
        if(timeoutMillis<1||Thread.currentThread()==worker)return false;
        try{worker.join(timeoutMillis);return !worker.isAlive();}
        catch(InterruptedException e){Thread.currentThread().interrupt();return false;}
    }
    public static Map<String,String> collect(File dir,String prefix){
        Map<String,String> out=new LinkedHashMap<>();File[] files=dir.listFiles();if(files==null)return out;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        long now=System.currentTimeMillis();
        for(File f:files){if(out.size()>=5)break;if(!f.isFile()||!f.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")||now-f.lastModified()>RETENTION)continue;
            try(RandomAccessFile in=new RandomAccessFile(f,"r")){int size=(int)Math.min(260000,in.length());byte[] b=new byte[size];in.seek(in.length()-size);in.readFully(b);out.put(prefix+"/"+f.getName(),redact(new String(b,StandardCharsets.UTF_8)));}catch(IOException|SecurityException ignored){}
        }return out;
    }
}
