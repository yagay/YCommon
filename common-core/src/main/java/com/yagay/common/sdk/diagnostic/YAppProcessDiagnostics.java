package com.yagay.common.sdk.diagnostic;

import com.yagay.hook.CommonProcessLog;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Collects only SDK-owned process directories under the caller's private app files directory. */
public final class YAppProcessDiagnostics {
    private YAppProcessDiagnostics(){}
    private static final int MAX_SCAN=256, MAX_PROCESSES=32, MAX_FILES=5, MAX_TAIL=64*1024, MAX_BYTES=2*1024*1024;
    public record Snapshot(Map<String,String> tails,int processes,int unreadable,boolean truncated){
        public Snapshot{tails=Collections.unmodifiableMap(new LinkedHashMap<>(tails));}
    }
    private static boolean directory(Path p){return Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS);}
    public static Snapshot collect(Path appFiles) throws IOException {
        Path common=appFiles.resolve("ycommon"),root=common.resolve("logs");
        if(!directory(common)||!directory(root))return new Snapshot(Collections.emptyMap(),0,0,false);
        Map<String,String> tails=new LinkedHashMap<>();
        var dirs=new ArrayList<Path>();boolean truncated=false;int scanned=0,unreadable=0,processed=0,bytes=0;
        try(var stream=Files.newDirectoryStream(root)){
            for(Path p:stream){
                if(++scanned>MAX_SCAN){truncated=true;break;}
                if(directory(p)&&p.getFileName().toString().matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))dirs.add(p);
            }
        }
        dirs.sort(Comparator.comparingLong(YAppProcessDiagnostics::modified).reversed());
        for(Path dir:dirs){
            if(processed>=MAX_PROCESSES||bytes>=MAX_BYTES){truncated=true;break;}
            processed++;
            var logs=new ArrayList<Path>();scanned=0;
            try(var files=Files.newDirectoryStream(dir)){
                for(Path f:files){
                    if(++scanned>MAX_SCAN){truncated=true;break;}
                    if(Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)&&f.getFileName().toString().matches("[A-Za-z0-9._-]{1,100}\\.log"))logs.add(f);
                }
            }catch(IOException|SecurityException failure){unreadable++;continue;}
            logs.sort(Comparator.comparingLong(YAppProcessDiagnostics::modified).reversed());
            if(logs.size()>MAX_FILES)truncated=true;
            for(int i=0;i<Math.min(MAX_FILES,logs.size());i++){
                if(bytes>=MAX_BYTES){truncated=true;break;}
                Path file=logs.get(i);
                try(SeekableByteChannel in=Files.newByteChannel(file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
                    int cap=Math.min(MAX_TAIL,MAX_BYTES-bytes);
                    long size=in.size();if(size>cap)truncated=true;
                    ByteBuffer data=ByteBuffer.allocate((int)Math.min(size,cap));
                    in.position(Math.max(0,size-cap));
                    while(data.hasRemaining()&&in.read(data)>0){}
                    bytes+=data.position();
                    tails.put(dir.getFileName()+"/tail-"+(i+1)+".txt",CommonProcessLog.redact(new String(data.array(),0,data.position(),StandardCharsets.UTF_8)));
                }catch(IOException|SecurityException failure){unreadable++;}
            }
        }
        return new Snapshot(tails,processed,unreadable,truncated);
    }
    private static long modified(Path p){
        try{return Files.getLastModifiedTime(p,LinkOption.NOFOLLOW_LINKS).toMillis();}
        catch(IOException|SecurityException failure){return 0;}
    }
}
