package com.yagay.hook;

import com.yagay.hook.internal.Api29;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.zip.ZipFile;

/** Central-directory inventory only; never decompresses or loads DEX.
 * CRC and file metadata detect ordinary package changes, not malicious tampering. */
public final class ApkInventory {
    private ApkInventory() {}
    public record Dex(String path,String name,long size,long crc) {}
    public record Snapshot(List<String> paths,List<Dex> dex,String fingerprint) {}
    public static List<String> paths(String base,String[] splits) {
        if(base==null||Api29.blank(base))throw new IllegalArgumentException("Missing base APK");
        var paths=new LinkedHashSet<String>();paths.add(new File(base).getAbsolutePath());
        if(splits!=null)for(String split:splits){
            if(split==null||Api29.blank(split))throw new IllegalArgumentException("Invalid split APK");
            paths.add(new File(split).getAbsolutePath());
        }
        return Api29.copyList(paths);
    }
    public static boolean dexName(String name){return name.matches("classes[0-9]*\\.dex");}
    public static Snapshot inspect(List<String> input,String schema,String pkg,long version,long updated,String reset,
                                   long maxDex,long maxTotal,int maxEntries)throws IOException {
        if(maxDex<112||maxTotal<112||maxEntries<1)throw new IllegalArgumentException("Invalid inventory limits");
        var ordered=new ArrayList<>(new LinkedHashSet<>(input));
        ordered.sort(Comparator.comparing((String path)->new File(path).getName()).thenComparing(path->path));
        MessageDigest digest;
        try{digest=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        add(digest,schema);add(digest,pkg);add(digest,Long.toString(version));add(digest,Long.toString(updated));add(digest,reset==null?"":reset);
        var entries=new ArrayList<Dex>();long total=0;
        for(String path:ordered){
            File file=new File(path);
            long size=file.length(), modified=file.lastModified();
            if(!file.isFile()||size<=0)throw new IOException("Invalid APK: "+file.getName());
            add(digest,file.getAbsolutePath());add(digest,Long.toString(size));add(digest,Long.toString(modified));
            try(var zip=new ZipFile(file)){
                var dex=zip.stream().filter(e->!e.isDirectory()&&dexName(e.getName())).sorted(Comparator.comparing(e->e.getName())).iterator();
                var names=new java.util.HashSet<String>();
                while(dex.hasNext()){
                    var entry=dex.next();long bytes=entry.getSize();
                    if(bytes<112||bytes>maxDex||entry.getCrc()<0||entries.size()>=maxEntries||bytes>maxTotal-total||!names.add(entry.getName()))
                        throw new IOException("Invalid or oversized DEX inventory");
                    total+=bytes;
                    add(digest,entry.getName());add(digest,Long.toString(bytes));add(digest,Long.toString(entry.getCrc()));
                    entries.add(new Dex(path,entry.getName(),bytes,entry.getCrc()));
                }
            }
            if(file.length()!=size||file.lastModified()!=modified)throw new IOException("APK changed during inventory");
            add(digest,"end-apk");
        }
        if(entries.isEmpty())throw new IOException("No DEX entries");
        var hex=new StringBuilder(64);for(byte b:digest.digest()){int n=b&255;hex.append("0123456789abcdef".charAt(n>>>4)).append("0123456789abcdef".charAt(n&15));}
        return new Snapshot(Api29.copyList(ordered),Api29.copyList(entries),hex.toString());
    }
    private static void add(MessageDigest digest,String value){
        byte[] data=value.getBytes(StandardCharsets.UTF_8);
        int n=data.length;digest.update((byte)(n>>>24));digest.update((byte)(n>>>16));digest.update((byte)(n>>>8));digest.update((byte)n);digest.update(data);
    }
}
