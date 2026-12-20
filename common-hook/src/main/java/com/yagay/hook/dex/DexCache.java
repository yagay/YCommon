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
            if(Files.size(p)>4096)return null;
            List<String> lines=Files.readAllLines(p,StandardCharsets.UTF_8);
            return lines.size()==2&&lines.get(0).equals(identity)?lines.get(1):null;
        }catch(IOException|RuntimeException e){return null;}
    }
    public synchronized void erase(String scope,String rule) {
        try{Files.deleteIfExists(path(scope,rule));}catch(IOException|RuntimeException ignored){}
    }
    public synchronized void write(String scope,String rule,String identity,String descriptor) throws IOException {
        if(descriptor.length()>2048 || descriptor.indexOf('\n')>=0 || descriptor.indexOf('\r')>=0)
            throw new IllegalArgumentException("invalid descriptor");
        Files.createDirectories(directory);
        Path temp=Files.createTempFile(directory,"ydex-",".tmp");
        try {
            Files.write(temp,(identity+"\n"+descriptor+"\n").getBytes(StandardCharsets.UTF_8));
            Files.move(temp,path(scope,rule),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        }finally{Files.deleteIfExists(temp);}
    }
}
