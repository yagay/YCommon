package com.yagay.common.services;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;

/** Private single-owner disk cache, not a database. Scoped opaque names, TTL, atomic writes, byte/entry limits. */
public final class YScopedDiskCache {
    private final Path directory;private final long maxBytes;private final int maxEntries;
    private static final int MAGIC=0x59444331,MAX_ITEM=8*1024*1024;
    public YScopedDiskCache(File directory,long maxBytes,int maxEntries)throws IOException{
        if(maxBytes<1024||maxBytes>512L*1024*1024||maxEntries<1||maxEntries>4096)throw new IllegalArgumentException("cache bounds");
        this.directory=directory.toPath().toAbsolutePath();this.maxBytes=maxBytes;this.maxEntries=maxEntries;Files.createDirectories(this.directory);
    }
    private Path path(String scope,long revision,String key)throws IOException{
        Objects.requireNonNull(scope);Objects.requireNonNull(key);
        if(scope.length()>1024||key.length()>8192||revision<0)throw new IllegalArgumentException("cache key");
        try{
            MessageDigest d=MessageDigest.getInstance("SHA-256");
            byte[] s=scope.getBytes(StandardCharsets.UTF_8),k=key.getBytes(StandardCharsets.UTF_8);
            d.update(java.nio.ByteBuffer.allocate(12).putInt(s.length).putLong(revision).array());d.update(s);d.update(k);
            StringBuilder name=new StringBuilder();for(byte b:d.digest())name.append(String.format(Locale.ROOT,"%02x",b&255));
            return directory.resolve(name+".cache");
        }catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    public synchronized byte[] get(String scope,long revision,String key)throws IOException{
        Path p=path(scope,revision,key);if(!Files.isRegularFile(p))return null;
        try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(p)))){
            if(in.readInt()!=MAGIC||in.readLong()<=System.currentTimeMillis())throw new IOException("expired or invalid");
            int size=in.readInt();if(size<0||size>MAX_ITEM||size>maxBytes||Files.size(p)!=16L+size)throw new IOException("invalid size");
            byte[] bytes=new byte[size];in.readFully(bytes);
            Files.setLastModifiedTime(p,java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()));
            return bytes;
        }catch(IOException invalid){Files.deleteIfExists(p);return null;}
    }
    public synchronized void put(String scope,long revision,String key,byte[] bytes,long ttlMillis)throws IOException{
        Objects.requireNonNull(bytes);
        if(bytes.length>MAX_ITEM||bytes.length+16L>maxBytes||ttlMillis<1||ttlMillis>365L*24*3600*1000)throw new IllegalArgumentException("cache item");
        Path p=path(scope,revision,key),tmp=Files.createTempFile(directory,"yc-",".tmp");
        try{
            try(FileOutputStream stream=new FileOutputStream(tmp.toFile());DataOutputStream out=new DataOutputStream(stream)){
                out.writeInt(MAGIC);out.writeLong(System.currentTimeMillis()+ttlMillis);out.writeInt(bytes.length);out.write(bytes);out.flush();stream.getFD().sync();
            }
            Files.move(tmp,p,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);prune();
        }finally{Files.deleteIfExists(tmp);}
    }
    public synchronized void prune()throws IOException{
        List<Path> entries=new ArrayList<>();long total=0;
        try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.cache")){
            for(Path p:files){
                if(!Files.isRegularFile(p)||!p.getFileName().toString().matches("[a-f0-9]{64}\\.cache"))continue;
                try(DataInputStream in=new DataInputStream(Files.newInputStream(p))){
                    if(in.readInt()!=MAGIC||in.readLong()<=System.currentTimeMillis()){Files.deleteIfExists(p);continue;}
                }catch(IOException invalid){Files.deleteIfExists(p);continue;}
                total+=Files.size(p);entries.add(p);
            }
        }
        entries.sort(Comparator.comparingLong(p->{try{return Files.getLastModifiedTime(p).toMillis();}catch(IOException e){return Long.MIN_VALUE;}}));
        int count=entries.size();for(Path p:entries){if(total<=maxBytes&&count<=maxEntries)break;total-=Files.size(p);Files.deleteIfExists(p);count--;}
    }
    public synchronized void clear()throws IOException{
        try(DirectoryStream<Path> files=Files.newDirectoryStream(directory,"*.cache")){for(Path p:files)if(p.getFileName().toString().matches("[a-f0-9]{64}\\.cache"))Files.deleteIfExists(p);}
    }
}
