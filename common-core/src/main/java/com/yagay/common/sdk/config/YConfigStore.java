package com.yagay.common.sdk.config;

import com.yagay.hook.CommonEarlyConfig;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Single-writer, bounded typed configuration journal. No credentials or business databases.
 * The owning app supplies the private location and validates its authenticated IPC at the boundary. */
public final class YConfigStore {
    private static final int MAGIC=0x59434631, LIMIT=1024*1024, MAX_KEYS=256;
    public record Snapshot(long revision,CommonEarlyConfig values) {}
    public enum Result { COMMITTED, UNCHANGED, STALE }
    private final Path file, previous;
    private final Map<String,Object> defaults;
    private Snapshot snapshot;
    public YConfigStore(File privateFile,Map<String,?> defaultValues)throws IOException {
        file=privateFile.toPath().toAbsolutePath(); previous=file.resolveSibling(file.getFileName()+".previous");
        defaults=validated(defaultValues,null);
        if(defaults.size()>MAX_KEYS)throw new IllegalArgumentException("key limit");
        snapshot=Files.exists(file)?decode(file):new Snapshot(0,new CommonEarlyConfig(defaults));
    }
    private static Map<String,Object> validated(Map<String,?> values,Map<String,Object> schema) {
        Objects.requireNonNull(values);
        if(values.size()>MAX_KEYS)throw new IllegalArgumentException("key limit");
        Map<String,Object> copy=new TreeMap<>();
        for(var entry:values.entrySet()){
            String key=entry.getKey();Object value=entry.getValue();
            if(key==null||!key.matches("[A-Za-z0-9_.-]{1,100}")||value==null||
                !(value instanceof Boolean||value instanceof Integer||value instanceof Long||
                  value instanceof Float f&&Float.isFinite(f)||value instanceof String s&&s.length()<=8192))
                throw new IllegalArgumentException("invalid configuration");
            if(schema!=null&&(!schema.containsKey(key)||!schema.get(key).getClass().equals(value.getClass())))
                throw new IllegalArgumentException("unknown key or wrong type");
            copy.put(key,value);
        }
        return Collections.unmodifiableMap(copy);
    }
    public synchronized Snapshot snapshot(){return snapshot;}
    /** Patch only declared keys, compare-and-set revision, fsync before publishing. */
    public synchronized Result patch(long expected,Map<String,?> changes)throws IOException {
        if(expected!=snapshot.revision())return Result.STALE;
        Map<String,Object> next=new TreeMap<>(snapshot.values().snapshot());
        next.putAll(validated(changes,defaults));
        if(next.equals(snapshot.values().snapshot()))return Result.UNCHANGED;
        commit(next);return Result.COMMITTED;
    }
    public synchronized Result reset(long expected,Collection<String> keys)throws IOException{
        Map<String,Object> values=new TreeMap<>();
        for(String key:keys){if(!defaults.containsKey(key))throw new IllegalArgumentException("unknown key");values.put(key,defaults.get(key));}
        return patch(expected,values);
    }
    /** Explicit recovery, creates a new revision instead of rolling the revision backwards. */
    public synchronized boolean restorePrevious(long expected,boolean confirmed)throws IOException{
        if(!confirmed||expected!=snapshot.revision()||!Files.isRegularFile(previous))return false;
        Snapshot old=decode(previous);commit(old.values().snapshot());return true;
    }
    private void commit(Map<String,?> values)throws IOException{
        if(snapshot.revision()==Long.MAX_VALUE)throw new IOException("revision exhausted");
        Snapshot next=new Snapshot(snapshot.revision()+1,new CommonEarlyConfig(values));
        byte[] bytes=encode(next);
        if(Files.exists(file))atomic(previous,encode(snapshot));
        atomic(file,bytes);snapshot=next;
    }
    private static byte[] encode(Snapshot s)throws IOException{
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(DataOutputStream out=new DataOutputStream(buffer)){
            out.writeInt(MAGIC);out.writeLong(s.revision());Map<String,Object> values=new TreeMap<>(s.values().snapshot());out.writeInt(values.size());
            for(var entry:values.entrySet()){
                out.writeUTF(entry.getKey());Object v=entry.getValue();
                if(v instanceof Boolean b){out.writeByte(1);out.writeBoolean(b);}
                else if(v instanceof Integer n){out.writeByte(2);out.writeInt(n);}
                else if(v instanceof Long n){out.writeByte(3);out.writeLong(n);}
                else if(v instanceof Float n){out.writeByte(4);out.writeFloat(n);}
                else {out.writeByte(5);out.writeUTF((String)v);}
                if(buffer.size()>LIMIT-32)throw new IOException("configuration too large");
            }
        }
        byte[] payload=buffer.toByteArray();buffer.write(digest(payload));return buffer.toByteArray();
    }
    private Snapshot decode(Path source)throws IOException{
        if(Files.size(source)>LIMIT)throw new IOException("configuration too large");
        // Read through an explicit bound: a file can change between size() and open().
        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
        try(InputStream input=Files.newInputStream(source)){
            byte[] chunk=new byte[8192];
            for(int n;(n=input.read(chunk))!=-1;){
                if(n==0||n>LIMIT-buffer.size())throw new IOException("configuration too large");
                buffer.write(chunk,0,n);
            }
        }
        byte[] bytes=buffer.toByteArray();
        if(bytes.length<48||bytes.length>LIMIT)throw new IOException("invalid configuration size");
        byte[] payload=Arrays.copyOf(bytes,bytes.length-32);
        if(!MessageDigest.isEqual(digest(payload),Arrays.copyOfRange(bytes,bytes.length-32,bytes.length)))throw new IOException("configuration checksum");
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(payload))){
            if(in.readInt()!=MAGIC)throw new IOException("configuration format");
            long rev=in.readLong();int count=in.readInt();
            if(rev<0||count<0||count>MAX_KEYS)throw new IOException("configuration header");
            Map<String,Object> values=new TreeMap<>();
            for(int i=0;i<count;i++){
                String key=in.readUTF();Object value=switch(in.readUnsignedByte()){
                    case 1->in.readBoolean();case 2->in.readInt();case 3->in.readLong();case 4->in.readFloat();case 5->in.readUTF();default->throw new IOException("configuration type");
                };
                if(values.put(key,value)!=null)throw new IOException("duplicate key");
            }
            if(in.read()!=-1)throw new IOException("trailing configuration");
            Map<String,Object> next=new TreeMap<>(defaults);next.putAll(validated(values,defaults));
            return new Snapshot(rev,new CommonEarlyConfig(next));
        }catch(IllegalArgumentException bad){throw new IOException("configuration schema mismatch",bad);}
    }
    private static byte[] digest(byte[] payload)throws IOException{
        try{return MessageDigest.getInstance("SHA-256").digest(payload);}catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private static void atomic(Path target,byte[] bytes)throws IOException{
        Files.createDirectories(target.getParent());Path tmp=Files.createTempFile(target.getParent(),"ycfg-",".tmp");
        try{
            try(FileOutputStream out=new FileOutputStream(tmp.toFile())){out.write(bytes);out.getFD().sync();}
            Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(tmp);}
    }
}
