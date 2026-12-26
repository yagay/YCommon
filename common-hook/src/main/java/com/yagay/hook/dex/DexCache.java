package com.yagay.hook.dex;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Bounded private per-rule cache. APK, backend, project/process and rule revision are identity.
 * Local cache is not a signature or authorization mechanism. */
public final class DexCache {
    private final Path directory;
    private long lastPrune;
    public DexCache(File privateDirectory) { directory=privateDirectory.toPath(); }
    public static String fingerprint(String... parts) {
        try {
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            for(String part:parts){
                byte[] b=Objects.requireNonNull(part).getBytes(StandardCharsets.UTF_8);
                d.update(java.nio.ByteBuffer.allocate(4).putInt(b.length).array());d.update(b);
            }
            StringBuilder s=new StringBuilder();
            for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));
            return s.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private Path path(String scope,String rule){return directory.resolve(fingerprint(scope,rule)+".ydex");}
    public synchronized String read(String scope,String rule,String identity) {
        try {
            Path p=path(scope,rule);
            if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)||Files.size(p)>4096)return null;
            byte[] bytes;
            try(InputStream in=Files.newInputStream(p,LinkOption.NOFOLLOW_LINKS)){
                ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                byte[] chunk=new byte[512];
                for(int n;(n=in.read(chunk))!=-1;){if(n==0||n>4096-buffer.size())return null;buffer.write(chunk,0,n);}
                bytes=buffer.toByteArray();
            }
            try(BufferedReader reader=new BufferedReader(new StringReader(StandardCharsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(bytes)).toString()))){
                String cachedIdentity=reader.readLine(),descriptor=reader.readLine();
                return identity.equals(cachedIdentity)&&descriptor!=null&&reader.readLine()==null?descriptor:null;
            }
        }catch(IOException|RuntimeException e){return null;}
    }
    public synchronized void erase(String scope,String rule) {
        try{Files.deleteIfExists(path(scope,rule));}catch(IOException|RuntimeException ignored){}
    }
    public synchronized void write(String scope,String rule,String identity,String descriptor) throws IOException {
        if(identity==null||identity.isEmpty()||identity.length()>1024||identity.indexOf('\n')>=0||identity.indexOf('\r')>=0||descriptor.length()>2048 || descriptor.indexOf('\n')>=0 || descriptor.indexOf('\r')>=0)
            throw new IllegalArgumentException("invalid descriptor");
        Files.createDirectories(directory);
        Path temp=Files.createTempFile(directory,"ydex-",".tmp");
        try {
            Files.write(temp,(identity+"\n"+descriptor+"\n").getBytes(StandardCharsets.UTF_8));
            Files.move(temp,path(scope,rule),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            long now=System.currentTimeMillis();if(now-lastPrune>60_000){lastPrune=now;prune(512,30L*24*60*60*1000);}
        }finally{Files.deleteIfExists(temp);}
    }
    /** Best-effort bounded retention; only cache-owned descriptor files are eligible. */
    public synchronized int prune(int maxFiles,long maxAgeMillis){
        if(maxFiles<1||maxAgeMillis<1)throw new IllegalArgumentException("retention");
        int removed=0;
        try(var stream=Files.list(directory)){
            var files=stream.filter(p->p.getFileName().toString().matches("[a-f0-9]{64}\\.ydex")&&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))
                .sorted(Comparator.comparingLong(DexCache::modified).reversed()).collect(java.util.stream.Collectors.toList());
            long cutoff=System.currentTimeMillis()-maxAgeMillis;
            for(int i=0;i<files.size();i++)if(i>=maxFiles||modified(files.get(i))<cutoff)
                if(Files.deleteIfExists(files.get(i)))removed++;
        }catch(IOException|RuntimeException ignored){}
        return removed;
    }
    private static long modified(Path p){try{return Files.getLastModifiedTime(p).toMillis();}catch(IOException e){return 0;}}
}

