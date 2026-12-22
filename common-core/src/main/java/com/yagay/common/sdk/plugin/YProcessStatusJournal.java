package com.yagay.common.sdk.plugin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Atomic recent-observation journal for cooperating processes of one application.
 * Freshness is not a liveness guarantee; a killed process can remain recent until expiry. */
public final class YProcessStatusJournal {
    private YProcessStatusJournal(){}
    public static final long DEFAULT_FRESHNESS_MILLIS=120_000;
    private static final int MAX_SLOTS=64,MAX_SCAN=256;
    public record Summary(int recent,int expired,int unreadable,boolean truncated,YPluginProtocol.Status aggregate){}
    private static Path root(Path files){return files.resolve("ycommon").resolve("process-status");}
    public static void publish(Path files,String process,YPluginProtocol.Status status,long publishedAt)throws IOException{
        Objects.requireNonNull(status);
        if(process==null||process.isEmpty()||process.length()>255||publishedAt<=0||status.observedAtMillis()>publishedAt||status.registeredHooks()>1024||status.errors()>1024)
            throw new IllegalArgumentException("observation");
        // Android caller verifies process ownership. File name contains no process name or PID.
        Path dir=root(files);Files.createDirectories(dir);
        if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS)||!Files.isDirectory(dir.getParent(),LinkOption.NOFOLLOW_LINKS))
            throw new IOException("invalid journal directory");
        String slot=UUID.nameUUIDFromBytes(process.getBytes(StandardCharsets.UTF_8)).toString();
        Path temp=Files.createTempFile(dir,"pending-",".tmp");
        try{
            String line=publishedAt+" "+status.runtime().name()+" "+status.observedAtMillis()+" "+status.registeredHooks()+" "+status.observedHooks()+" "+status.errors();
            Files.write(temp,line.getBytes(StandardCharsets.US_ASCII));
            Files.move(temp,dir.resolve(slot+".status"),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    public static Summary read(Path files,long now,long freshness)throws IOException {
        if(now<=0||freshness<1000||freshness>86_400_000)throw new IllegalArgumentException("freshness");
        Path dir=root(files);int recent=0,expired=0,unreadable=0,scanned=0;
        boolean truncated=false,ready=false,degraded=false,stopped=true;
        long observed=0;int registered=0,effects=0,errors=0;
        if(Files.isDirectory(dir.getParent(),LinkOption.NOFOLLOW_LINKS)&&Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))
            try(var entries=Files.newDirectoryStream(dir)){
                for(Path p:entries){
                    if(++scanned>MAX_SCAN||recent+expired+unreadable>=MAX_SLOTS){truncated=true;break;}
                    if(!p.getFileName().toString().matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}\\.status")||!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))continue;
                    try(var in=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){
                        byte[] bytes=new byte[257];int n=0,r;
                        while(n<bytes.length&&(r=in.read(bytes,n,bytes.length-n))>0)n+=r;
                        if(n==bytes.length)throw new IOException("status size");
                        String[] v=new String(bytes,0,n,StandardCharsets.US_ASCII).split(" ");
                        if(v.length!=6)throw new IOException("status schema");
                        long written=Long.parseLong(v[0]);
                        var status=new YPluginProtocol.Status(YPluginProtocol.Runtime.valueOf(v[1]),Long.parseLong(v[2]),Integer.parseInt(v[3]),Integer.parseInt(v[4]),Integer.parseInt(v[5]));
                        if(written<=0||status.observedAtMillis()>written)throw new IOException("status time");
                        if(written>now||now-written>freshness){expired++;continue;}
                        if(status.registeredHooks()>1024||status.errors()>1024)throw new IOException("status bounds");
                        recent++;registered+=status.registeredHooks();effects+=status.observedHooks();errors+=status.errors();
                        observed=Math.max(observed,status.observedAtMillis());
                        ready|=status.runtime()==YPluginProtocol.Runtime.READY;degraded|=status.runtime()==YPluginProtocol.Runtime.DEGRADED;
                        stopped&=status.runtime()==YPluginProtocol.Runtime.STOPPED;
                    }catch(IOException|RuntimeException failure){unreadable++;}
                }
            }
        var runtime=recent==0?YPluginProtocol.Runtime.UNKNOWN:degraded||errors>0?YPluginProtocol.Runtime.DEGRADED:
            (truncated||unreadable>0)?YPluginProtocol.Runtime.UNKNOWN:ready?YPluginProtocol.Runtime.READY:stopped?YPluginProtocol.Runtime.STOPPED:YPluginProtocol.Runtime.UNKNOWN;
        return new Summary(recent,expired,unreadable,truncated,new YPluginProtocol.Status(runtime,observed,registered,effects,errors));
    }
}
