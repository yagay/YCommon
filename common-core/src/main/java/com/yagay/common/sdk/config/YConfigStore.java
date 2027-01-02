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
    // Avoid opening/closing competing lock channels inside the same JVM (some OSes
    // release that process's other locks when a channel closes).
    private static final java.util.concurrent.locks.ReentrantLock WRITER_GATE=new java.util.concurrent.locks.ReentrantLock();
    private final Path file, previous, lockFile;
    private final Map<String,Object> defaults;
    private Snapshot snapshot;
    private final boolean preserveOtherKeys;
    private boolean retired;
    public YConfigStore(File privateFile,Map<String,?> defaultValues)throws IOException {
        this(privateFile,defaultValues,false);
    }

    YConfigStore(File privateFile,Map<String,?> defaultValues,boolean preserveOtherKeys)throws IOException {
        this.preserveOtherKeys=preserveOtherKeys;
        file=privateFile.toPath().toAbsolutePath(); previous=file.resolveSibling(file.getFileName()+".previous");lockFile=file.resolveSibling(file.getFileName()+".lock");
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

    /** Prevent an unloaded owner from changing the configuration of a later generation. */
    public synchronized void retireWriter(){retired=true;}

    private void requireWriter()throws IOException{
        if(retired)throw new IOException("configuration writer retired");
    }
    /** Refresh local view without modifying disk. Refuse rollback or same-revision conflicts. */
    public synchronized Snapshot refresh()throws IOException{
        Snapshot disk=Files.exists(file)?decode(file):new Snapshot(0,new CommonEarlyConfig(defaults));
        if(disk.revision()<snapshot.revision()||disk.revision()==snapshot.revision()&&
            !disk.values().snapshot().equals(snapshot.values().snapshot()))throw new IOException("configuration revision conflict");
        snapshot=disk;return snapshot;
    }
    @FunctionalInterface private interface Locked<T>{T run()throws IOException;}
    private <T> T withWriterLock(T busy,Locked<T> operation)throws IOException{
        if(!WRITER_GATE.tryLock())return busy;
        try{
            Files.createDirectories(file.getParent());
            try(var channel=java.nio.channels.FileChannel.open(lockFile,StandardOpenOption.CREATE,StandardOpenOption.WRITE)){
                java.nio.channels.FileLock lock;
                try{lock=channel.tryLock();}catch(java.nio.channels.OverlappingFileLockException held){return busy;}
                if(lock==null)return busy;
                try(lock){return operation.run();}
            }
        }finally{WRITER_GATE.unlock();}
    }
    /** Patch declared keys using disk revision CAS and a cooperative private-file writer lock.
     * STALE also covers a busy writer; refresh/retry off the UI thread. External legacy writers
     * which bypass this lock still require a single authoritative writer. */
    public synchronized Result patch(long expected,Map<String,?> changes)throws IOException {
        requireWriter();
        return withWriterLock(Result.STALE,()->{
            refresh();
            if(expected!=snapshot.revision())return Result.STALE;
            Map<String,Object> next=new TreeMap<>(snapshot.values().snapshot());next.putAll(validated(changes,defaults));
            if(next.equals(snapshot.values().snapshot()))return Result.UNCHANGED;
            commit(next);return Result.COMMITTED;
        });
    }
    /** Counts only; never exposes legacy values or key names in diagnostics. */
    public record MigrationPreview(int mapped,int ignored){}
    private record LegacyPlan(Map<String,Object> patch,int ignored){}
    private LegacyPlan legacyPlan(Map<String,?> legacy,Map<String,String> mappings){
        Objects.requireNonNull(legacy);Objects.requireNonNull(mappings);
        if(legacy.size()>1024||mappings.size()>MAX_KEYS)throw new IllegalArgumentException("legacy migration limit");
        Set<String> destinations=new HashSet<>();
        Map<String,Object> changes=new TreeMap<>();
        for(var entry:mappings.entrySet()){
            String source=entry.getKey(),target=entry.getValue();
            if(source==null||source.isEmpty()||source.length()>256||target==null||
                !defaults.containsKey(target)||!destinations.add(target))
                throw new IllegalArgumentException("invalid or ambiguous migration mapping");
            if(legacy.containsKey(source))changes.put(target,legacy.get(source));
        }
        return new LegacyPlan(validated(changes,defaults),legacy.size()-changes.size());
    }
    /** Explicit allowlisted import preview, no file writes, no value conversion or guessing. */
    public synchronized MigrationPreview previewLegacy(Map<String,?> legacy,Map<String,String> mappings){
        LegacyPlan plan=legacyPlan(legacy,mappings);
        return new MigrationPreview(plan.patch().size(),plan.ignored());
    }
    /** Import only into a previously uninitialized journal. Even a same-default
     * nonempty import consumes revision zero; repeat and competing writers cannot overwrite it.
     * The caller owns acquisition of the legacy snapshot; source is never modified. */
    public synchronized Result importLegacy(Map<String,?> legacy,Map<String,String> mappings)throws IOException{
        requireWriter();
        LegacyPlan plan=legacyPlan(legacy,mappings);
        return withWriterLock(Result.STALE,()->{
            refresh();
            if(snapshot.revision()!=0)return Result.STALE;
            if(plan.patch().isEmpty())return Result.UNCHANGED;
            Map<String,Object> next=new TreeMap<>(snapshot.values().snapshot());next.putAll(plan.patch());
            commit(next);return Result.COMMITTED;
        });
    }
    public synchronized Result reset(long expected,Collection<String> keys)throws IOException{
        Map<String,Object> values=new TreeMap<>();
        for(String key:keys){if(!defaults.containsKey(key))throw new IllegalArgumentException("unknown key");values.put(key,defaults.get(key));}
        return patch(expected,values);
    }
    /** Explicit recovery, creates a new revision instead of rolling the revision backwards. */
    public synchronized boolean restorePrevious(long expected,boolean confirmed)throws IOException{
        if(!confirmed)return false;
        requireWriter();
        return withWriterLock(false,()->{
            // A live owner can explicitly recover from a corrupt/missing current file using its
            // last known revision, but must never overwrite a newer valid writer revision.
            Snapshot disk=null;
            try{if(Files.exists(file))disk=decode(file);}catch(IOException corrupt){/* explicit recovery below */}
            if(disk!=null){
                if(disk.revision()<snapshot.revision()||disk.revision()==snapshot.revision()&&
                    !disk.values().snapshot().equals(snapshot.values().snapshot()))return false;
                snapshot=disk;
            }
            if(expected!=snapshot.revision()||!Files.isRegularFile(previous))return false;
            Snapshot old=decode(previous);if(old.revision()>=snapshot.revision())return false;
            commit(old.values().snapshot());return true;
        });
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
            Map<String,Object> next=new TreeMap<>(defaults);
            if(preserveOtherKeys){
                for(var entry:validated(values,null).entrySet()){
                    Object defaultValue=defaults.get(entry.getKey());
                    if(defaultValue!=null&&!defaultValue.getClass().equals(entry.getValue().getClass()))
                        throw new IOException("configuration value type changed");
                    next.put(entry.getKey(),entry.getValue());
                }
                if(next.size()>MAX_KEYS)throw new IOException("configuration key limit");
            }else{
                next.putAll(validated(values,defaults));
            }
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
