package com.yagay.hook;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

/** Bounded asynchronous process log. Consumers supply a private/owned directory and safe messages. */
public final class CommonProcessLog implements AutoCloseable {
    private static final long RETENTION=86_400_000L, MAX_FILE=2*1024*1024L;
    private final ArrayBlockingQueue<String> queue=new ArrayBlockingQueue<>(4096);
    private final AtomicLong dropped=new AtomicLong();
    private final File directory;
    private final String prefix;
    private final Thread worker;
    private volatile boolean closed;
    public CommonProcessLog(File directory,String process,int pid){
        this.directory=Objects.requireNonNull(directory);
        String safe=process.replaceAll("[^A-Za-z0-9._-]","_");
        if(safe.length()>48)safe=safe.substring(safe.length()-48);
        prefix=new java.text.SimpleDateFormat("yyyyMMdd_HHmmss",Locale.ROOT).format(new Date())+"_"+safe+"_"+pid+"_"+Long.toHexString(System.nanoTime());
        worker=new Thread(this::consume,"ycommon-log-writer");worker.setDaemon(true);worker.start();
    }
    public static String redact(String raw){
        if(raw==null)return "";
        return raw.replaceAll("(?i)(authorization|cookie|password|access[_-]?token|refresh[_-]?token|secret)\\s*[:=]\\s*[^\\r\\n]+","$1=[REDACTED]")
            .replaceAll("(?i)https?://[^\\s\\\"'<>]+","[URL]");
    }
    public void record(int level,String message,Throwable error){
        if(closed)return;
        StringBuilder out=new StringBuilder(java.time.Instant.now()+" ["+level+"] "+redact(message));
        if(error!=null){Throwable cause=error;for(int n=0;cause!=null&&n<4;n++,cause=cause.getCause()){
            out.append("\n").append(cause.getClass().getName());
            int frames=0;for(StackTraceElement frame:cause.getStackTrace()){if(frames++>=80)break;out.append("\n at ").append(frame);}
        }}
        String line=out.length()>16384?out.substring(0,16384):out.toString();
        if(!queue.offer(line))dropped.incrementAndGet();
    }
    private void cleanup(){
        File[] files=directory.listFiles();if(files==null)return;
        long now=System.currentTimeMillis();
        for(File f:files)if(f.isFile()&&f.getName().matches("[A-Za-z0-9._-]+\\.log")&&now-f.lastModified()>RETENTION)f.delete();
    }
    private void consume(){
        int part=0;
        try{
            directory.mkdirs();cleanup();
            File file=new File(directory,prefix+"_"+part+".log");
            var batch=new ArrayList<String>(128);
            while(!closed||!queue.isEmpty()){
                String first=queue.poll(500,TimeUnit.MILLISECONDS);if(first==null)continue;
                batch.add(first);queue.drainTo(batch,127);
                if(file.length()>=MAX_FILE){file=new File(directory,prefix+"_"+(++part)+".log");cleanup();}
                try(var out=new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file,true),StandardCharsets.UTF_8))){
                    long lost=dropped.getAndSet(0);if(lost>0){out.write("Dropped="+lost);out.newLine();}
                    for(String line:batch){out.write(line);out.newLine();}
                }catch(IOException|SecurityException e){dropped.addAndGet(batch.size());}
                batch.clear();
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}catch(RuntimeException ignored){}
    }
    public void close(){closed=true;}
    public static Map<String,String> collect(File dir,String prefix){
        Map<String,String> out=new LinkedHashMap<>();File[] files=dir.listFiles();if(files==null)return out;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified).reversed());
        long now=System.currentTimeMillis();
        for(File f:files){if(out.size()>=5)break;if(!f.isFile()||!f.getName().matches("[A-Za-z0-9._-]{1,100}\\.log")||now-f.lastModified()>RETENTION)continue;
            try(RandomAccessFile in=new RandomAccessFile(f,"r")){int size=(int)Math.min(260000,in.length());byte[] b=new byte[size];in.seek(in.length()-size);in.readFully(b);out.put(prefix+"/"+f.getName(),redact(new String(b,StandardCharsets.UTF_8)));}catch(IOException|SecurityException ignored){}
        }return out;
    }
}
